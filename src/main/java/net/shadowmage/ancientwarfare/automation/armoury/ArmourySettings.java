package net.shadowmage.ancientwarfare.automation.armoury;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;
import net.shadowmage.ancientwarfare.npc.entity.NpcClasses;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/*
 * What an armoury hands out (saved as "settings", version 1). Every field has a default, so an armoury saved by an
 * older build loads with the defaults it had. The armoury screen edits these.
 */
public class ArmourySettings {
	public static final int VERSION = 1;
	public static final int MIN_RANGE = 8;
	public static final int MAX_RANGE = 64;
	public static final int DEFAULT_RANGE = 32;
	public static final int MAX_TIER = 4;
	public static final int FILTER_SLOTS = 9;
	public static final int MIN_WORN_AT = 5;
	public static final int MAX_WORN_AT = 50;
	public static final int DEFAULT_WORN_AT = 10;

	public enum Group {COMBAT, WORKERS}

	/* the gear kinds a class row hands out; ARMOUR is the armour filter's "not NONE" */
	public enum Kind {MAIN, SHIELD, ARMOUR}

	public enum FilterMode {ANY, ONLY}

	public enum ArmourFilter {ANY, THESE, NONE}

	public static class ClassRow {
		public boolean main = true;
		public boolean shield;
		public FilterMode mainMode = FilterMode.ANY;
		public final List<ItemStack> mainList = new ArrayList<>();
		public ArmourFilter armourMode;
		public final List<ItemStack> armourList = new ArrayList<>();

		ClassRow(String npcClass) {
			boolean combat = NpcClasses.COMBAT_CLASSES.contains(npcClass);
			shield = combat && !"archer".equals(npcClass);
			armourMode = combat ? ArmourFilter.ANY : ArmourFilter.NONE;
		}

		public boolean armour() {
			return armourMode != ArmourFilter.NONE;
		}
	}

	public boolean handOutCombat = true;
	public boolean handOutWorkers = true;
	public int range = DEFAULT_RANGE;
	public int lowestTier = 1;
	public boolean handOutRenamed = true;
	/* worn gear: NPCs leave gear worn below wornAt % here (when a replacement waits for them) */
	public boolean takesWorn = false;
	/* upgrades: served NPCs swap a held item for a stocked one that scores strictly higher (durability aside) */
	public boolean upgrades = false;
	/* special arrows (tipped, spectral, other mods' arrows) for archers' off hands; off: plain arrows only. Off in saves without it */
	public boolean handOutSpecial = false;
	public int wornAt = DEFAULT_WORN_AT;
	private final Map<String, ClassRow> rows = new LinkedHashMap<>();

	public ArmourySettings() {
		for (String c : NpcClasses.COMBAT_CLASSES) {
			rows.put(c, new ClassRow(c));
		}
		for (String c : NpcClasses.WORKER_CLASSES) {
			rows.put(c, new ClassRow(c));
		}
	}

	/* the row of a class word, or null for a word that has no row (a legacy-only subtype such as "engineer") */
	@javax.annotation.Nullable
	public ClassRow row(String npcClass) {
		return rows.get(npcClass);
	}

	public boolean handOut(Group group) {
		return group == Group.COMBAT ? handOutCombat : handOutWorkers;
	}

	public CompoundTag save() {
		CompoundTag tag = new CompoundTag();
		tag.putInt("version", VERSION);
		tag.putBoolean("handOutCombat", handOutCombat);
		tag.putBoolean("handOutWorkers", handOutWorkers);
		tag.putInt("range", range);
		tag.putInt("lowestTier", lowestTier);
		tag.putBoolean("handOutRenamed", handOutRenamed);
		tag.putBoolean("takesWorn", takesWorn);
		tag.putBoolean("upgrades", upgrades);
		tag.putBoolean("handOutSpecial", handOutSpecial);
		tag.putInt("wornAt", wornAt);
		CompoundTag classes = new CompoundTag();
		rows.forEach((name, row) -> {
			CompoundTag r = new CompoundTag();
			r.putBoolean("main", row.main);
			r.putBoolean("shield", row.shield);
			r.putString("mainMode", row.mainMode.name());
			r.put("mainList", saveList(row.mainList));
			r.putString("armourMode", row.armourMode.name());
			r.put("armourList", saveList(row.armourList));
			classes.put(name, r);
		});
		tag.put("classes", classes);
		return tag;
	}

	public void load(CompoundTag tag) {
		ArmourySettings defaults = new ArmourySettings();
		handOutCombat = !tag.contains("handOutCombat") || tag.getBoolean("handOutCombat");
		handOutWorkers = !tag.contains("handOutWorkers") || tag.getBoolean("handOutWorkers");
		range = tag.contains("range") ? clampRange(tag.getInt("range")) : DEFAULT_RANGE;
		lowestTier = tag.contains("lowestTier") ? clampTier(tag.getInt("lowestTier")) : 1;
		handOutRenamed = !tag.contains("handOutRenamed") || tag.getBoolean("handOutRenamed");
		takesWorn = tag.getBoolean("takesWorn");
		upgrades = tag.getBoolean("upgrades");
		handOutSpecial = tag.getBoolean("handOutSpecial");
		wornAt = tag.contains("wornAt") ? clampWornAt(tag.getInt("wornAt")) : DEFAULT_WORN_AT;
		CompoundTag classes = tag.getCompound("classes");
		rows.forEach((name, row) -> {
			ClassRow def = defaults.row(name);
			CompoundTag r = classes.getCompound(name);
			row.main = r.contains("main") ? r.getBoolean("main") : def.main;
			row.shield = r.contains("shield") ? r.getBoolean("shield") && def.shield : def.shield; //never on for archers and workers
			row.mainMode = parse(FilterMode.class, r.getString("mainMode"), def.mainMode);
			row.armourMode = parse(ArmourFilter.class, r.getString("armourMode"), def.armourMode);
			loadList(row.mainList, r.getList("mainList", Tag.TAG_COMPOUND));
			loadList(row.armourList, r.getList("armourList", Tag.TAG_COMPOUND));
		});
	}

	public static int clampRange(int range) {
		return Math.max(MIN_RANGE, Math.min(MAX_RANGE, range));
	}

	/* 5 to 50, in steps of 5 */
	public static int clampWornAt(int percent) {
		int stepped = Math.round(percent / 5f) * 5;
		return Math.max(MIN_WORN_AT, Math.min(MAX_WORN_AT, stepped));
	}

	public static int clampTier(int tier) {
		return Math.max(1, Math.min(MAX_TIER, tier));
	}

	private static <E extends Enum<E>> E parse(Class<E> type, String name, E fallback) {
		for (E e : type.getEnumConstants()) {
			if (e.name().equals(name)) {
				return e;
			}
		}
		return fallback;
	}

	private static ListTag saveList(List<ItemStack> list) {
		ListTag out = new ListTag();
		for (int i = 0; i < list.size() && i < FILTER_SLOTS; i++) {
			if (!list.get(i).isEmpty()) {
				CompoundTag entry = new CompoundTag();
				entry.putInt("index", i);
				entry.put("item", net.shadowmage.ancientwarfare.core.util.NBTHelper.writeItemStack(list.get(i).copyWithCount(1)));
				out.add(entry);
			}
		}
		return out;
	}

	private static void loadList(List<ItemStack> list, ListTag tags) {
		list.clear();
		for (int i = 0; i < FILTER_SLOTS; i++) {
			list.add(ItemStack.EMPTY);
		}
		for (int i = 0; i < tags.size(); i++) {
			CompoundTag entry = tags.getCompound(i);
			int index = entry.getInt("index");
			if (index >= 0 && index < FILTER_SLOTS) {
				list.set(index, net.shadowmage.ancientwarfare.core.util.NBTHelper.readItemStack(entry.getCompound("item")));
			}
		}
	}
}
