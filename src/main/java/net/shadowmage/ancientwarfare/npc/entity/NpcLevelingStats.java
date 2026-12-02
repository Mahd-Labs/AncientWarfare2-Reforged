package net.shadowmage.ancientwarfare.npc.entity;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.shadowmage.ancientwarfare.npc.entity.faction.NpcFaction;
import net.shadowmage.ancientwarfare.npc.registry.NpcDefaultsRegistry;

import java.util.HashMap;

public class NpcLevelingStats {

	private final HashMap<String, ExperienceEntry> experienceMap = new HashMap<>();
	private int xp;//'generic' xp, always incremented for all xp-types
	private int level;
	/*
	 * Progression redesign, "keep what you earned": levels banked at each promotion. Per job like the levels
	 * themselves (key: the npc full type), and the general level that health follows. Absent in 1.0 saves: 0.
	 */
	private final HashMap<String, Integer> bankedLevels = new HashMap<>();
	private int bankedBaseLevel;
	private final NpcBase npc;

	public NpcLevelingStats(NpcBase npc) {
		this.npc = npc;
	}

	public int getExperience() {
		String type = npc.getNpcFullType();
		if (experienceMap.containsKey(type)) {
			return experienceMap.get(type).xp;
		}
		return 0;
	}

	public int getLevel() {
		String type = npc.getNpcFullType();
		if (experienceMap.containsKey(type)) {
			return experienceMap.get(type).level;
		}
		return 0;
	}

	/* levels banked by promotions for the current job */
	public int getBankedLevel() {
		return bankedLevels.getOrDefault(npc.getNpcFullType(), 0);
	}

	/* banked + current level of the current job; damage and work follow this */
	public int getEffectiveLevel() {
		return getBankedLevel() + getLevel();
	}

	public int getBankedBaseLevel() {
		return bankedBaseLevel;
	}

	/* banked + current general level; max health follows this */
	public int getEffectiveBaseLevel() {
		return bankedBaseLevel + level;
	}

	public int getBaseExperience() {
		return xp;
	}

	public int getBaseLevel() {
		return level;
	}

	public void addExperience(int xpGained) {
		if (npc.level().isClientSide) {
			return;
		}
		String type = npc.getNpcFullType();
		if (!experienceMap.containsKey(type)) {
			experienceMap.put(type, new ExperienceEntry());
		}
		ExperienceEntry entry = experienceMap.get(type);
		entry.xp += xpGained;
		while (entry.level < getMaxLevel() && entry.xp >= getXPToLevel(entry.level + 1)) {
			entry.xp -= getXPToLevel(entry.level + 1);
			entry.level++;
			onSubLevelGained(entry.level);
		}
		this.xp += xpGained;
		while (level < getMaxLevel() && this.xp >= getXPToLevel(level)) {
			this.xp -= getXPToLevel(level);
			onBaseLevelGained(level + 1);
		}
	}

	/* the highest level this npc can reach (config: combat or worker maximum; per tier since the tier groundwork) */
	public int getMaxLevel() {
		return NpcTiers.getLevelCap(npc instanceof NpcCombat, npc.getTier());
	}

	/*
	 * Promotion: every job's level is added to that job's banked levels and the general level to the banked
	 * general level; then levels and experience start again at 0. Effective levels do not change, so health, damage and
	 * work are the same before the new tier's step is applied.
	 */
	void bankAndResetLevels() {
		for (java.util.Map.Entry<String, ExperienceEntry> e : experienceMap.entrySet()) {
			if (e.getValue().level > 0) {
				bankedLevels.merge(e.getKey(), e.getValue().level, Integer::sum);
			}
		}
		bankedBaseLevel += level;
		experienceMap.clear();
		xp = 0;
		onBaseLevelGained(0);
	}

	/* tier groundwork: health and attack damage again for the current level, after the tier changed */
	void refreshTierStats() {
		onBaseLevelGained(level);
		NpcRecruits.applyModifiers(npc); //the recruit kind's armour and speed
	}

	/* experience needed for the next level of the current type, -1 at the highest level */
	public int getExperienceForNextLevel() {
		int current = getLevel();
		return current < getMaxLevel() ? getXPToLevel(current + 1) : -1;
	}

	/*
	 * Improvement (not baseline, config improvements.npc_level_editor): sets the level directly. The level of the
	 * current type and the general level both become newLevel (0 .. configured maximum) with no experience towards
	 * the next one, and the two methods a natural level-up runs are called, so health and attack damage follow.
	 */
	public void setLevel(int newLevel) {
		if (npc.level().isClientSide) {
			return;
		}
		newLevel = Math.max(0, Math.min(newLevel, getMaxLevel()));
		ExperienceEntry entry = experienceMap.computeIfAbsent(npc.getNpcFullType(), type -> new ExperienceEntry());
		entry.level = newLevel;
		entry.xp = 0;
		onSubLevelGained(newLevel);
		xp = 0;
		onBaseLevelGained(newLevel);
	}

	private void onBaseLevelGained(int newLevel) {
		level = newLevel;
		if (newLevel <= getMaxLevel()) {
			if (npc.getMaxHealthOverride() <= 0) {
				//TODO get rid of instanceof check once player owned attributes are migrated to similar structure to faction npcs
				double health;
				if (npc instanceof NpcFaction) {
					health = NpcDefaultsRegistry.getFactionNpcDefault((NpcFaction) npc).getBaseHealth() + newLevel;
				} else {
					health = NpcDefaultsRegistry.getOwnedNpcDefault((NpcPlayerOwned) npc).getBaseHealth() + newLevel;
				}
				health += bankedBaseLevel; //base + effective general level
				npc.getAttribute(Attributes.MAX_HEALTH).setBaseValue(health * NpcTiers.getStepMultiplier(npc.getTier()) * NpcRecruits.health(npc));
			}
			npc.updateDamageFromLevel();
		}
	}

	private void onSubLevelGained(int newLevel) {
		npc.updateDamageFromLevel();
	}

	private int getXPToLevel(int level) {
		return (level + 3) * (level + 3);
	}

	public CompoundTag writeToNBT(CompoundTag tag) {
		tag.putInt("xp", xp);
		tag.putInt("level", level);
		ListTag entryList = new ListTag();
		CompoundTag xpTag;
		for (String key : this.experienceMap.keySet()) {
			xpTag = new CompoundTag();
			xpTag.putString("type", key);
			xpTag.putInt("xp", experienceMap.get(key).xp);
			xpTag.putInt("level", experienceMap.get(key).level);
			entryList.add(xpTag);
		}
		tag.put("entryList", entryList);
		//written only when something is banked, so an NPC that was never promoted saves as in 1.0
		if (bankedBaseLevel > 0) {
			tag.putInt("bankedLevel", bankedBaseLevel);
		}
		if (!bankedLevels.isEmpty()) {
			ListTag bankedList = new ListTag();
			for (java.util.Map.Entry<String, Integer> e : bankedLevels.entrySet()) {
				CompoundTag bankedTag = new CompoundTag();
				bankedTag.putString("type", e.getKey());
				bankedTag.putInt("level", e.getValue());
				bankedList.add(bankedTag);
			}
			tag.put("bankedList", bankedList);
		}
		return tag;
	}

	public void readFromNBT(CompoundTag tag) {
		experienceMap.clear();
		bankedLevels.clear();
		bankedBaseLevel = Math.max(0, tag.getInt("bankedLevel"));
		ListTag bankedList = tag.getList("bankedList", Tag.TAG_COMPOUND);
		for (int i = 0; i < bankedList.size(); i++) {
			CompoundTag bankedTag = bankedList.getCompound(i);
			if (bankedTag.getInt("level") > 0) {
				bankedLevels.put(bankedTag.getString("type"), bankedTag.getInt("level"));
			}
		}
		xp = tag.getInt("xp");
		level = tag.getInt("level");
		ListTag entryList = tag.getList("entryList", Tag.TAG_COMPOUND);
		CompoundTag xpTag;
		ExperienceEntry entry;
		for (int i = 0; i < entryList.size(); i++) {
			xpTag = entryList.getCompound(i);
			entry = new ExperienceEntry();
			entry.xp = xpTag.getInt("xp");
			entry.level = xpTag.getInt("level");
			experienceMap.put(xpTag.getString("type"), entry);
		}
	}

	private class ExperienceEntry {
		int xp;
		int level;
	}

}
