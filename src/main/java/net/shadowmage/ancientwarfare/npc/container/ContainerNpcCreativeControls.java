package net.shadowmage.ancientwarfare.npc.container;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.entity.player.Player;
import net.shadowmage.ancientwarfare.npc.config.AWNPCStatics;
import net.shadowmage.ancientwarfare.npc.entity.NpcBase;
import net.shadowmage.ancientwarfare.npc.entity.NpcLevelingStats;
import net.shadowmage.ancientwarfare.npc.entity.faction.NpcFaction;
import net.shadowmage.ancientwarfare.npc.skin.NpcSkinSettings;

public class ContainerNpcCreativeControls extends ContainerNpcBase<NpcBase> implements ISkinSettingsContainer {

	public String ownerName;//allow for editing owner name for player-owned, no effect on faction-owned
	public boolean wander;//temp flag in all npcs
	public boolean hasCustomEquipment;//faction based only
	public int maxHealth;
	public int attackDamage;//faction based only
	public int armorValue;//faction based only
	public NpcSkinSettings skinSettings;

	//improvement (not baseline, config improvements.npc_level_editor): level of the type the npc has now; -1 = not shown (1.12 screen)
	public static final String LEVEL_INFO_TAG = "levelInfo";
	public static final String SET_LEVEL_TAG = "setLevel";
	/* the steppers: one click asks for this level or tier, applied at once (not on close) */
	public static final String STEP_LEVEL_TAG = "stepLevel";
	public static final String STEP_TIER_TAG = "stepTier";
	public int level = -1;
	public int levelExperience;
	public int levelExperienceNeeded = -1;//-1 at the highest level
	public int maxLevel;
	public String levelType = "";
	public int tier = 1;//progression redesign: shown and changed with the tier stepper (also /awnpctier)
	public int levelToSet = -1;//what the level field of the screen holds
	private CompoundTag pendingLevel;//the data that asks for a level, applied on container close like every other value

	private boolean hasChanged;//if set to true, will set all flags to entity on container close
	/*
	 * Server: the values the screen was opened with. On close only the values that differ are written, so a value the
	 * screen cannot show is not overwritten with what it shows instead: player-owned NPCs report -1 for the damage and
	 * armour overrides (those are for faction NPCs), and closing the screen used to store that -1 over the saved value.
	 */
	private CompoundTag opened;

	public ContainerNpcCreativeControls(Player player, int x, int y, int z) {
		super(player, x);
		ownerName = entity.getOwner().getName();
		skinSettings = entity.getSkinSettings();
		wander = entity.getIsAIEnabled();
		maxHealth = entity.getMaxHealthOverride();
		attackDamage = entity.getAttackDamageOverride();
		armorValue = entity.getArmorValueOverride();
		hasCustomEquipment = entity.getCustomEquipmentOverride();
		if (!player.level().isClientSide && AWNPCStatics.improvedNpcLevelEditor) {
			NpcLevelingStats stats = entity.getLevelingStats();
			level = levelToSet = stats.getLevel();
			levelExperience = stats.getExperience();
			levelExperienceNeeded = stats.getExperienceForNextLevel();
			maxLevel = stats.getMaxLevel();
			levelType = entity.getNpcFullType();
			tier = entity.getTier();
		}
		if (!player.level().isClientSide) {
			opened = serializeContainerData();
		}
	}

	/* client: a stepper click; the screen shows the server's answer (LEVEL_INFO), not a guess */
	public void requestLevel(int newLevel) {
		CompoundTag tag = new CompoundTag();
		tag.putInt(STEP_LEVEL_TAG, newLevel);
		sendDataToServer(tag);
	}

	public void requestTier(int newTier) {
		CompoundTag tag = new CompoundTag();
		tag.putInt(STEP_TIER_TAG, newTier);
		sendDataToServer(tag);
	}

	/*
	 * Server side of a stepper click. It carries only the level or the tier, so it is handled here and nothing else
	 * of the screen is touched: the owner name, overrides and wander are written only when the screen closes with
	 * changes, as before. Creative players only, with the level editor on, while the container is valid. The level is
	 * clamped to the cap (setLevel), the tier to 1..MAX_TIER, and setTier clamps the level to the new tier's cap; kept
	 * levels are not changed. The answer is the stored level data, sent back whether the click was applied or not.
	 */
	private void applyStep(CompoundTag tag) {
		if (player.isCreative() && AWNPCStatics.improvedNpcLevelEditor && stillValid(player) && entity.isAlive()) {
			if (tag.contains(STEP_TIER_TAG, Tag.TAG_INT)) {
				entity.setTier(tag.getInt(STEP_TIER_TAG));
			}
			if (tag.contains(STEP_LEVEL_TAG, Tag.TAG_INT)) {
				entity.getLevelingStats().setLevel(tag.getInt(STEP_LEVEL_TAG));
			}
			if (entity.getAttackDamageOverride() >= 0) {
				entity.setAttackDamageOverride(entity.getAttackDamageOverride()); //an override set stays in force
			}
		}
		if (AWNPCStatics.improvedNpcLevelEditor && player instanceof net.minecraft.server.level.ServerPlayer) {
			NpcLevelingStats stats = entity.getLevelingStats();
			level = levelToSet = stats.getLevel();
			levelExperience = stats.getExperience();
			levelExperienceNeeded = stats.getExperienceForNextLevel();
			maxLevel = stats.getMaxLevel();
			levelType = entity.getNpcFullType();
			tier = entity.getTier();
			CompoundTag reply = new CompoundTag();
			reply.put(LEVEL_INFO_TAG, levelInfo());
			sendDataToClient(reply);
		}
	}

	private CompoundTag levelInfo() {
		CompoundTag info = new CompoundTag();
		info.putInt("level", level);
		info.putInt("xp", levelExperience);
		info.putInt("xpNeeded", levelExperienceNeeded);
		info.putInt("maxLevel", maxLevel);
		info.putString("type", levelType);
		info.putInt("tier", tier);
		return info;
	}

	private void readLevelInfo(CompoundTag info) {
		level = levelToSet = info.getInt("level");
		levelExperience = info.getInt("xp");
		levelExperienceNeeded = info.getInt("xpNeeded");
		maxLevel = info.getInt("maxLevel");
		levelType = info.getString("type");
		tier = info.contains("tier") ? info.getInt("tier") : 1;
	}

	public void sendChangesToServer() {
		sendDataToServer(changesTag());
	}

	/* what the screen sends when it closes: the 1.12 values, and the level only when the level field was changed */
	public CompoundTag changesTag() {
		CompoundTag tag = serializeContainerData();
		if (level >= 0 && levelToSet != level) {
			tag.putInt(SET_LEVEL_TAG, Math.max(0, Math.min(levelToSet, maxLevel)));
		}
		return tag;
	}

	/*
	 * Server side of the level field. Only for a creative player and only with the option on; anything else changes
	 * nothing. The level is set the way a level-up sets it (NpcLevelingStats.setLevel); an attack damage override
	 * that is set stays in force afterwards.
	 */
	public static boolean applyLevel(Player player, NpcBase npc, CompoundTag tag) {
		if (!AWNPCStatics.improvedNpcLevelEditor || player.level().isClientSide || !player.isCreative() || !tag.contains(SET_LEVEL_TAG, Tag.TAG_INT)) {
			return false;
		}
		npc.getLevelingStats().setLevel(tag.getInt(SET_LEVEL_TAG));
		if (npc.getAttackDamageOverride() >= 0) {
			npc.setAttackDamageOverride(npc.getAttackDamageOverride());
		}
		return true;
	}

	private CompoundTag serializeContainerData() {
		CompoundTag tag = new CompoundTag();
		tag.putString("ownerName", ownerName);
		tag.put("skinSettings", skinSettings.serializeNBT());
		tag.putBoolean("wander", wander);
		tag.putInt("maxHealth", maxHealth);
		tag.putInt("attackDamage", attackDamage);
		tag.putInt("armorValue", armorValue);
		tag.putBoolean("hasCustomEquipment", hasCustomEquipment);
		return tag;
	}

	@Override
	public void sendInitData() {
		CompoundTag tag = serializeContainerData();
		if (level >= 0) {
			tag.put(LEVEL_INFO_TAG, levelInfo());
		}
		sendDataToClient(tag);
	}

	@Override
	public void handlePacketData(CompoundTag tag) {
		//a stepper click, before the 1.12 fields: it must not count as a change of the other values (closing the screen
		//would then write the defaults of a message that does not carry them)
		if (!player.level().isClientSide && (tag.contains(STEP_LEVEL_TAG, Tag.TAG_INT) || tag.contains(STEP_TIER_TAG, Tag.TAG_INT))) {
			applyStep(tag);
			return;
		}
		if (player.level().isClientSide && tag.contains(LEVEL_INFO_TAG, Tag.TAG_COMPOUND) && !tag.contains("ownerName")) {
			readLevelInfo(tag.getCompound(LEVEL_INFO_TAG)); //the answer to a stepper click
			refreshGui();
			return;
		}
		if (!player.level().isClientSide && !player.isCreative()) {
			return; //creative controls
		}
		//only the fields the message carries: the skin screen sends the skin alone (1.12 read every field, so a skin-only
		//message set the owner to "", wander off and the overrides to 0, and closing the screen wrote them)
		if (tag.contains("ownerName")) {
			ownerName = tag.getString("ownerName");
		}
		if (tag.contains("wander")) {
			wander = tag.getBoolean("wander");
		}
		if (tag.contains("hasCustomEquipment")) {
			hasCustomEquipment = tag.getBoolean("hasCustomEquipment");
		}
		if (tag.contains("attackDamage")) {
			attackDamage = tag.getInt("attackDamage");
		}
		if (tag.contains("armorValue")) {
			armorValue = tag.getInt("armorValue");
		}
		if (tag.contains("maxHealth")) {
			maxHealth = tag.getInt("maxHealth");
		}
		if (tag.contains("skinSettings")) {
			skinSettings = NpcSkinSettings.deserializeNBT(tag.getCompound("skinSettings"));
			entity.setSkinSettings(skinSettings);
		}
		if (player.level().isClientSide) {
			if (tag.contains(LEVEL_INFO_TAG, Tag.TAG_COMPOUND)) {
				readLevelInfo(tag.getCompound(LEVEL_INFO_TAG));
			}
		} else if (tag.contains(SET_LEVEL_TAG, Tag.TAG_INT)) {
			pendingLevel = tag;
		}
		hasChanged = true;
		refreshGui();
	}

	@Override
	public void onContainerClosed(Player par1EntityPlayer) {
		if (hasChanged && !player.level().isClientSide) {
			hasChanged = false;
			CompoundTag now = serializeContainerData();
			if (changed(now, "ownerName")) {
				entity.setOwnerName(ownerName);
			}
			if (changed(now, "skinSettings")) {
				entity.setSkinSettings(skinSettings.minimizeData());
			}
			if (changed(now, "attackDamage")) {
				entity.setAttackDamageOverride(attackDamage);
			}
			if (changed(now, "armorValue")) {
				entity.setArmorValueOverride(armorValue);
			}
			if (changed(now, "wander")) {
				entity.setIsAIEnabled(wander);
			}
			if (changed(now, "maxHealth")) {
				entity.setMaxHealthOverride(maxHealth);
			}
			if (changed(now, "hasCustomEquipment")) {
				entity.setCustomEquipmentOverride(hasCustomEquipment);
			}
			if (pendingLevel != null) {
				applyLevel(player, entity, pendingLevel);
				pendingLevel = null;
			}
		}
		super.onContainerClosed(par1EntityPlayer);
	}

	private boolean changed(CompoundTag now, String key) {
		return opened == null || !java.util.Objects.equals(opened.get(key), now.get(key));
	}

	@Override
	public void handleNpcSkinUpdate() {
		sendDataToServer("skinSettings", skinSettings.serializeNBT());
	}

	@Override
	public NpcSkinSettings getSkinSettings() {
		return skinSettings;
	}

	public boolean isFactionNpc() {
		return entity instanceof NpcFaction;
	}

	@Override
	public void setSkinSettings(NpcSkinSettings skinSettings) {
		this.skinSettings = skinSettings;
	}
}
