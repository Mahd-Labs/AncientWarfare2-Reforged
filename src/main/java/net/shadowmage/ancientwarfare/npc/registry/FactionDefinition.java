package net.shadowmage.ancientwarfare.npc.registry;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import net.shadowmage.ancientwarfare.npc.AncientWarfareNPC;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

public class FactionDefinition {
	private String name;
	private int color;
	private final Set<String> hostileTowards;
	private final Set<String> targetList;
	/* whether the faction's targets name the shipped "hostile" list: only then does the server's extra_hostile_mobs apply */
	private final boolean usesHostileList;
	private Map<String, CompoundTag> themedBlocksTags = new HashMap<>();
	private StandingSettings standingSettings;

	FactionDefinition(StandingSettings standingSettings, Set<String> hostileTowards, Set<String> targetList, boolean usesHostileList) {
		this.standingSettings = standingSettings;
		this.hostileTowards = hostileTowards;
		this.targetList = targetList;
		this.usesHostileList = usesHostileList;
	}

	private FactionDefinition(String name, int color, StandingSettings standingSettings, Set<String> hostileTowards, Set<String> targetList, boolean usesHostileList, Map<String, CompoundTag> themedBlocksTags) {
		this(standingSettings, hostileTowards, targetList, usesHostileList);
		this.name = name;
		this.color = color;
		this.themedBlocksTags = themedBlocksTags;
	}

	public String getName() {
		return name;
	}

	public int getColor() {
		return color;
	}

	public boolean isHostileTowards(String otherFactionName) {
		return hostileTowards.contains(otherFactionName);
	}

	public CopyBuilder copy(String name, int color) {
		return new CopyBuilder(name, color, standingSettings.copy(), new HashSet<>(hostileTowards), new HashSet<>(targetList), usesHostileList, new HashMap<>(themedBlocksTags));
	}

	public StandingSettings getStandingSettings() {
		return standingSettings;
	}

	public boolean usesHostileList() {
		return usesHostileList;
	}

	public boolean isTarget(Entity entity) {
		if (TargetOverrides.ignored(entity)) {
			return false; //the server's ignored_mobs beat every list
		}
		//noinspection ConstantConditions
		return net.shadowmage.ancientwarfare.core.entity.AWEntityRegistry.idListContains(targetList, BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType())) //old ids too
				|| usesHostileList && TargetOverrides.extraHostile(entity);
	}

	public Map<String, CompoundTag> getThemedBlocksTags() {
		return themedBlocksTags;
	}

	public static class StandingSettings {
		private int playerDefaultStanding;

		private boolean standingCanChange;

		private final Map<String, Integer> standingChanges;

		public StandingSettings(int playerDefaultStanding, boolean standingCanChange, Map<String, Integer> standingChanges) {
			this.playerDefaultStanding = playerDefaultStanding;
			this.standingCanChange = standingCanChange;
			this.standingChanges = standingChanges;
		}

		public StandingSettings copy() {
			return new StandingSettings(playerDefaultStanding, standingCanChange, new HashMap<>(standingChanges));
		}

		public int getPlayerDefaultStanding() {
			return playerDefaultStanding;
		}

		public void setPlayerDefaultStanding(int playerDefaultStanding) {
			this.playerDefaultStanding = playerDefaultStanding;
		}

		public boolean canPlayerStandingChange() {
			return standingCanChange;
		}

		public void setStandingCanChange(boolean standingCanChange) {
			this.standingCanChange = standingCanChange;
		}

		public Integer getStandingChange(String changeName) {
			if (!standingChanges.containsKey(changeName)) {
				AncientWarfareNPC.LOG.error("{} standing change doesn't have value defined, using 0", changeName);
				return 0;
			}
			return standingChanges.get(changeName);
		}

		void overrideStandingChanges(Map<String, Integer> standingChanges) {
			this.standingChanges.putAll(standingChanges);
		}
	}

	public static class CopyBuilder {
		private final String name;
		private final int color;
		private final Set<String> hostileTowards;
		private Set<String> targetList;
		private boolean usesHostileList;
		private Map<String, CompoundTag> themedBlocksTags;
		private final StandingSettings standingSettings;

		private CopyBuilder(String name, int color, StandingSettings standingSettings, Set<String> hostileTowards, Set<String> targetList, boolean usesHostileList, Map<String, CompoundTag> themedBlocksTags) {
			this.usesHostileList = usesHostileList;
			this.name = name;
			this.color = color;
			this.standingSettings = standingSettings;
			this.hostileTowards = hostileTowards;
			this.targetList = targetList;
			this.themedBlocksTags = themedBlocksTags;
		}

		public void setStandingSettings(Consumer<StandingSettings> setValues) {
			setValues.accept(standingSettings);
		}

		void addHostileTowards(String faction) {
			hostileTowards.add(faction);
		}

		void removeHostileTowards(String faction) {
			hostileTowards.remove(faction);
		}

		void overrideTargetList(Set<String> targetList, boolean usesHostileList) {
			this.targetList = targetList;
			this.usesHostileList = usesHostileList;
		}

		void overrideThemedBlocksTags(Map<String, CompoundTag> themedBlocksTags) {
			this.themedBlocksTags = themedBlocksTags;
		}

		public FactionDefinition build() {
			return new FactionDefinition(name, color, standingSettings, hostileTowards, targetList, usesHostileList, themedBlocksTags);
		}
	}
}