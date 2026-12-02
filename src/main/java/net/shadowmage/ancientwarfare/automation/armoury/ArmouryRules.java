package net.shadowmage.ancientwarfare.automation.armoury;

import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TieredItem;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.neoforged.neoforge.common.ItemAbilities;
import net.shadowmage.ancientwarfare.automation.tile.warehouse2.TileWarehouseBase;
import net.shadowmage.ancientwarfare.core.inventory.ItemHashEntry;
import net.shadowmage.ancientwarfare.core.item.ItemHammer;
import net.shadowmage.ancientwarfare.npc.entity.ArcherAmmo;
import net.shadowmage.ancientwarfare.npc.entity.NpcClasses;
import net.shadowmage.ancientwarfare.npc.entity.NpcCombat;
import net.shadowmage.ancientwarfare.npc.entity.NpcPlayerOwned;
import net.shadowmage.ancientwarfare.npc.entity.NpcWorker;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/*
 * Who an armoury serves, which of their slots it fills and which stored item is best for a slot ("best weapon no
 * matter what": no durability cut-off). Read only: nothing here takes from the warehouse.
 */
public final class ArmouryRules {
	/* the slots an armoury fills, in the order a trip fills them */
	public static final List<EquipmentSlot> SLOTS = List.of(EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND, EquipmentSlot.HEAD,
			EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET);
	private static final List<String> SHIELD_CLASSES = List.of("soldier", "medic", "commander");

	public enum Status {ARMED, LACKS, UNREACHABLE, NOT_SERVED, OWN_GEAR}

	private ArmouryRules() {
	}

	/*
	 * The class row an NPC is served by: its class, or for a legacy NPC the class its hand gives it. A bare legacy combat
	 * NPC uses the Soldier row; a bare legacy worker has none (nothing says which tool it needs), nor has a legacy
	 * engineer or researcher. null: no row.
	 */
	@Nullable
	public static String rowClass(NpcPlayerOwned npc) {
		if (!(npc instanceof NpcCombat) && !(npc instanceof NpcWorker)) {
			return null;
		}
		String c = npc.getNpcClass();
		if (c.isEmpty()) {
			c = NpcClasses.classOf(npc.getMainHandItem(), npc.getNpcType());
			if (c.isEmpty() && npc instanceof NpcCombat) {
				c = "soldier";
			}
		}
		return NpcClasses.isClass(npc.getNpcType(), c) ? c : null;
	}

	/* an NPC this armoury could arm: its owner's or team's, player-owned combat or worker, any switch */
	public static boolean ownedBy(TileArmoury armoury, NpcPlayerOwned npc) {
		return (npc instanceof NpcCombat || npc instanceof NpcWorker) && armoury.getOwner() != null
				&& armoury.getOwner() != net.shadowmage.ancientwarfare.core.owner.Owner.EMPTY && npc.hasCommandPermissions(armoury.getOwner());
	}

	public static boolean inRange(TileArmoury armoury, NpcPlayerOwned npc) {
		int range = armoury.getSettings().range;
		return npc.level() == armoury.getLevel() && npc.distanceToSqr(armoury.getBlockPos().getCenter()) <= (double) range * range;
	}

	/*
	 * Why the settings do not serve an NPC: a bare legacy worker (nothing says which tool it needs), another NPC without a
	 * class row (a legacy engineer), Hand out off for its group, its class's main gear off, its tier too low.
	 */
	public enum NotServed {NONE, LEGACY_WORKER, NO_ROW, HAND_OUT_OFF, GEAR_OFF, TIER}

	public static NotServed whyNotServed(ArmourySettings settings, NpcPlayerOwned npc) {
		String c = rowClass(npc);
		ArmourySettings.ClassRow row = c == null ? null : settings.row(c);
		if (row == null) {
			return npc instanceof NpcWorker ? NotServed.LEGACY_WORKER : NotServed.NO_ROW;
		}
		ArmourySettings.Group group = npc instanceof NpcCombat ? ArmourySettings.Group.COMBAT : ArmourySettings.Group.WORKERS;
		if (!settings.handOut(group)) {
			return NotServed.HAND_OUT_OFF;
		}
		if (!row.main) {
			return NotServed.GEAR_OFF;
		}
		return npc.getTier() < settings.lowestTier ? NotServed.TIER : NotServed.NONE;
	}

	/* is an owned NPC served by the armoury's settings (tier, hand out, its class row)? Use armoury and range aside */
	public static boolean servedBySettings(ArmourySettings settings, NpcPlayerOwned npc) {
		return whyNotServed(settings, npc) == NotServed.NONE;
	}

	/*
	 * The stock wells of the Combat and Workers tabs: one per gear kind, with the class whose rule picks the kind's best
	 * item, the slot it goes in and the iron item shown when there is none.
	 */
	public enum StockKind {
		MELEE("soldier", EquipmentSlot.MAINHAND), BOW("archer", EquipmentSlot.MAINHAND), AXE("medic", EquipmentSlot.MAINHAND),
		BATON("commander", EquipmentSlot.MAINHAND), SHIELD("soldier", EquipmentSlot.OFFHAND), HELMET("soldier", EquipmentSlot.HEAD),
		CHEST("soldier", EquipmentSlot.CHEST), LEGS("soldier", EquipmentSlot.LEGS), BOOTS("soldier", EquipmentSlot.FEET),
		HOE("farmer", EquipmentSlot.MAINHAND), TOOL_AXE("lumberjack", EquipmentSlot.MAINHAND), PICKAXE("miner", EquipmentSlot.MAINHAND),
		HAMMER("craftsman", EquipmentSlot.MAINHAND);

		public static final List<StockKind> COMBAT_WELLS = List.of(MELEE, BOW, AXE, BATON, SHIELD, HELMET, CHEST, LEGS, BOOTS);
		public static final List<StockKind> WORKER_WELLS = List.of(HOE, TOOL_AXE, PICKAXE, HAMMER, HELMET);
		public final String npcClass;
		public final EquipmentSlot slot;

		StockKind(String npcClass, EquipmentSlot slot) {
			this.npcClass = npcClass;
			this.slot = slot;
		}

		public boolean matches(ItemStack stack) {
			return switch (slot) {
				case MAINHAND -> NpcClasses.classOf(stack, NpcClasses.WORKER_CLASSES.contains(npcClass) ? NpcClasses.WORKER : NpcClasses.COMBAT).equals(npcClass);
				case OFFHAND -> stack.canPerformAction(ItemAbilities.SHIELD_BLOCK);
				default -> stack.getItem() instanceof ArmorItem armour && armour.getEquipmentSlot() == slot;
			};
		}
	}

	/* a well: the best stored item of a kind (count 1; EMPTY when none) and how many of that kind are stored in all */
	public record Stock(StockKind kind, ItemStack best, int count) {}

	public static Stock stock(TileWarehouseBase warehouse, StockKind kind) {
		ItemStack best = ItemStack.EMPTY;
		double[] bestScore = null;
		int count = 0;
		//only gear can match a well (isGear is a superset of every StockKind)
		for (Map.Entry<ItemHashEntry, ItemStack> e : warehouse.gearEntries().entrySet()) {
			ItemStack stack = e.getValue();
			int stored = warehouse.countOf(e.getKey());
			if (stored <= 0 || !kind.matches(stack)) {
				continue;
			}
			count += stored;
			double[] s = score(kind.npcClass, kind.slot, stack);
			if (bestScore == null || compare(s, bestScore) > 0) {
				best = stack.copyWithCount(1);
				bestScore = s;
			}
		}
		return new Stock(kind, best, count);
	}

	/* served now: own, in range, settings, Use armoury on */
	public static boolean serves(TileArmoury armoury, NpcPlayerOwned npc) {
		return npc.getUseArmoury() && ownedBy(armoury, npc) && inRange(armoury, npc) && servedBySettings(armoury.getSettings(), npc);
	}

	/* the empty slots the armoury fills for this NPC (a filled slot is never replaced) */
	public static List<EquipmentSlot> neededSlots(ArmourySettings settings, NpcPlayerOwned npc) {
		List<EquipmentSlot> needed = new ArrayList<>();
		String c = rowClass(npc);
		ArmourySettings.ClassRow row = c == null ? null : settings.row(c);
		if (row == null) {
			return needed;
		}
		for (EquipmentSlot slot : SLOTS) {
			if (!npc.getItemBySlot(slot).isEmpty()) {
				continue;
			}
			boolean wanted = switch (slot) {
				case MAINHAND -> row.main;
				case OFFHAND -> row.shield && SHIELD_CLASSES.contains(c);
				default -> row.armour();
			};
			if (wanted) {
				needed.add(slot);
			}
		}
		return needed;
	}

	/*
	 * Could fits accept this stack for any class, slot or settings? A superset of fits (and of every StockKind): the
	 * warehouse keeps its gear list with it, and the armoury walks only that list. fits still decides; whatever fits can
	 * accept must stay inside this test.
	 */
	public static boolean isGear(ItemStack stack) {
		if (stack.isEmpty()) {
			return false;
		}
		for (StockKind kind : StockKind.values()) {
			if (kind.matches(stack)) {
				return true;
			}
		}
		return !NpcClasses.classOf(stack, NpcClasses.COMBAT).isEmpty() || !NpcClasses.classOf(stack, NpcClasses.WORKER).isEmpty()
				|| stack.getItem() instanceof ArmorItem || stack.canPerformAction(ItemAbilities.SHIELD_BLOCK) || ArcherAmmo.isArrow(stack);
	}

	/* does a stored stack fit this slot of an NPC of class c under these settings? */
	public static boolean fits(ArmourySettings settings, String c, String npcType, EquipmentSlot slot, ItemStack stack) {
		if (stack.isEmpty() || (!settings.handOutRenamed && stack.has(DataComponents.CUSTOM_NAME))) {
			return false;
		}
		ArmourySettings.ClassRow row = settings.row(c);
		if (row == null) {
			return false;
		}
		switch (slot) {
			case MAINHAND:
				if (!NpcClasses.classOf(stack, npcType).equals(c)) {
					return false;
				}
				return row.mainMode == ArmourySettings.FilterMode.ANY || listMatches(row.mainList, stack);
			case OFFHAND:
				return stack.canPerformAction(ItemAbilities.SHIELD_BLOCK);
			default:
				if (!(stack.getItem() instanceof ArmorItem armour) || armour.getEquipmentSlot() != slot) {
					return false;
				}
				return row.armourMode == ArmourySettings.ArmourFilter.ANY
						|| row.armourMode == ArmourySettings.ArmourFilter.THESE && listMatches(row.armourList, stack);
		}
	}

	/* same item and same enchantments; damage and name do not count. An empty list matches nothing */
	private static boolean listMatches(List<ItemStack> list, ItemStack stack) {
		for (ItemStack f : list) {
			if (!f.isEmpty() && f.getItem() == stack.getItem() && enchantments(f).equals(enchantments(stack))) {
				return true;
			}
		}
		return false;
	}

	private static ItemEnchantments enchantments(ItemStack stack) {
		return stack.getOrDefault(DataComponents.ENCHANTMENTS, ItemEnchantments.EMPTY);
	}

	/*
	 * The ranking of a candidate, compared first to last (higher is better): melee, axe and baton by attack damage,
	 * enchantment levels, durability left; bows by enchantment levels, durability left; shields by durability left,
	 * enchantment levels; armour by armour + toughness, enchantment levels, durability left; tools by tier speed,
	 * enchantment levels, durability left.
	 */
	public static double[] score(String c, EquipmentSlot slot, ItemStack stack) {
		double enchant = 0;
		for (var e : enchantments(stack).entrySet()) {
			enchant += e.getIntValue();
		}
		double left = stack.isDamageableItem() ? stack.getMaxDamage() - stack.getDamageValue() : Integer.MAX_VALUE;
		if (slot == EquipmentSlot.OFFHAND) {
			return new double[] {left, enchant, 0};
		}
		if (slot != EquipmentSlot.MAINHAND) {
			return new double[] {attribute(stack, Attributes.ARMOR, slot) + attribute(stack, Attributes.ARMOR_TOUGHNESS, slot), enchant, left};
		}
		if ("archer".equals(c)) {
			return new double[] {enchant, left, 0};
		}
		if (NpcClasses.WORKER_CLASSES.contains(c)) {
			return new double[] {toolSpeed(stack), enchant, left};
		}
		return new double[] {attribute(stack, Attributes.ATTACK_DAMAGE, EquipmentSlot.MAINHAND), enchant, left};
	}

	private static double attribute(ItemStack stack, net.minecraft.core.Holder<Attribute> attribute, EquipmentSlot slot) {
		double sum = 0;
		ItemAttributeModifiers modifiers = stack.getAttributeModifiers();
		for (ItemAttributeModifiers.Entry entry : modifiers.modifiers()) {
			if (entry.attribute().equals(attribute) && entry.slot().test(slot) && entry.modifier().operation() == AttributeModifier.Operation.ADD_VALUE) {
				sum += entry.modifier().amount();
			}
		}
		return sum;
	}

	/* as NpcWorker.getWorkEffectiveness reads a tool */
	private static double toolSpeed(ItemStack stack) {
		if (stack.getItem() instanceof TieredItem tiered) {
			return tiered.getTier().getSpeed();
		}
		if (stack.getItem() instanceof ItemHammer hammer) {
			return hammer.getMaterial().getSpeed();
		}
		return 0;
	}

	private static int compare(double[] a, double[] b) {
		for (int i = 0; i < a.length; i++) {
			int c = Double.compare(a[i], b[i]);
			if (c != 0) {
				return c;
			}
		}
		return 0;
	}

	/* the best stored stack for a slot (the warehouse's own stack: read only), or null when none fits */
	@Nullable
	public static ItemStack best(ArmourySettings settings, TileWarehouseBase warehouse, String c, String npcType, EquipmentSlot slot) {
		return best(settings, warehouse, c, npcType, slot, 0);
	}

	/*
	 * The same, skipping items worn below skipWornAt % (the loop guard: an armoury that would take this NPC's worn gear
	 * would otherwise see it come straight back as "the best"); 0 skips nothing.
	 */
	@Nullable
	public static ItemStack best(ArmourySettings settings, TileWarehouseBase warehouse, String c, String npcType, EquipmentSlot slot, int skipWornAt) {
		ItemStack best = null;
		double[] bestScore = null;
		//the warehouse's gear list: whatever fits can accept is on it
		for (Map.Entry<ItemHashEntry, ItemStack> e : warehouse.gearEntries().entrySet()) {
			ItemStack stack = e.getValue();
			if (!fits(settings, c, npcType, slot, stack) || isWorn(stack, skipWornAt) || warehouse.countOf(e.getKey()) <= 0) {
				continue;
			}
			double[] s = score(c, slot, stack);
			if (best == null || compare(s, bestScore) > 0) {
				best = stack;
				bestScore = s;
			}
		}
		return best;
	}

	/*
	 * The same through the armoury's table: NPCs asking in one tick share the walk; a gear kind gone from (or new in) the
	 * warehouse, another warehouse or the next tick starts the table afresh.
	 */
	@Nullable
	public static ItemStack best(TileArmoury armoury, TileWarehouseBase warehouse, String c, String npcType, EquipmentSlot slot, int skipWornAt) {
		return armoury.best(warehouse, c, npcType, slot, skipWornAt);
	}

	/* ---------------------------------------------------------------- arrows (archers) */

	private static ItemHashEntry plainKey;

	/* the warehouse key of a plain arrow (built once: the key is immutable) */
	private static ItemHashEntry plainKey() {
		if (plainKey == null) {
			plainKey = new ItemHashEntry(new ItemStack(net.minecraft.world.item.Items.ARROW));
		}
		return plainKey;
	}

	/* plain arrows stored (one map read) */
	public static int plainArrows(TileWarehouseBase warehouse) {
		return warehouse.countOf(plainKey());
	}

	/* an archer whose quiver is below half its capacity (it walks for arrows when the stock has plain ones) */
	public static boolean quiverLow(NpcPlayerOwned npc) {
		return ArcherAmmo.isArcher(npc) && npc instanceof NpcCombat archer && archer.getQuiver() < archer.getQuiverCapacity() / 2;
	}

	/* an archer whose off hand is empty (it takes a stack of special arrows when the stock has any) */
	public static boolean offHandFree(NpcPlayerOwned npc) {
		return ArcherAmmo.isArcher(npc) && npc.getOffhandItem().isEmpty();
	}

	/*
	 * The special arrow kind an archer takes: the one with the highest count stored (rare kinds are kept for the
	 * player), from the warehouse's gear list; named ones only with Hand out renamed on. null: none, also always while the
	 * Special arrows switch is off (then no trip starts for an off hand and none is filled; arrows already held stay).
	 */
	@Nullable
	public static ItemStack specialArrow(ArmourySettings settings, TileWarehouseBase warehouse) {
		if (!settings.handOutSpecial) {
			return null;
		}
		ItemStack best = null;
		int bestCount = 0;
		for (Map.Entry<ItemHashEntry, ItemStack> e : warehouse.gearEntries().entrySet()) {
			ItemStack stack = e.getValue();
			if (!ArcherAmmo.isSpecial(stack) || (!settings.handOutRenamed && stack.has(DataComponents.CUSTOM_NAME))) {
				continue;
			}
			int count = warehouse.countOf(e.getKey());
			if (count > bestCount) {
				best = stack;
				bestCount = count;
			}
		}
		return best;
	}

	/* the armoury (serving the NPC) has arrows this archer would take now: plain ones for a low quiver, special ones for a free off hand */
	public static boolean arrowsInStock(TileArmoury armoury, TileWarehouseBase warehouse, NpcPlayerOwned npc) {
		return quiverLow(npc) && plainArrows(warehouse) > 0 || offHandFree(npc) && armoury.specialArrow(warehouse) != null;
	}

	/*
	 * At the armoury, after the gear: the quiver filled with plain arrows up to its capacity, and an empty off hand given a
	 * stack of the special kind with the highest count. Free, no worker energy. Returns the arrows taken.
	 */
	public static int fillArrows(TileArmoury armoury, TileWarehouseBase warehouse, NpcPlayerOwned npc) {
		if (!ArcherAmmo.isArcher(npc) || !(npc instanceof NpcCombat archer)) {
			return 0;
		}
		int taken = 0;
		int room = archer.getQuiverCapacity() - archer.getQuiver();
		if (room > 0) {
			int n = Math.min(room, plainArrows(warehouse));
			if (n > 0) {
				//what the storage blocks really gave
				int given = warehouse.decreaseCountOf(new ItemStack(net.minecraft.world.item.Items.ARROW), n);
				archer.setQuiver(archer.getQuiver() + given);
				taken += given;
			}
		}
		if (npc.getOffhandItem().isEmpty()) {
			armoury.forgetBest(); //the take above may have changed counts in this tick: ask afresh
			ItemStack special = armoury.specialArrow(warehouse);
			if (special != null) {
				int n = Math.min(special.getMaxStackSize(), warehouse.countOf(new ItemHashEntry(special)));
				int given = n > 0 ? warehouse.decreaseCountOf(special, n) : 0;
				if (given > 0) {
					npc.setItemSlot(EquipmentSlot.OFFHAND, special.copyWithCount(given));
					taken += given;
				}
			}
		}
		return taken;
	}

	/* ---------------------------------------------------------------- worn gear */

	/* durability left in percent (rounded down); 100 for an item that does not wear */
	public static int percentLeft(ItemStack stack) {
		if (!stack.isDamageableItem() || stack.getMaxDamage() <= 0) {
			return 100;
		}
		return (stack.getMaxDamage() - stack.getDamageValue()) * 100 / stack.getMaxDamage();
	}

	/* worn: it wears and has less than wornAt % left (wornAt 0: never) */
	public static boolean isWorn(ItemStack stack, int wornAt) {
		return wornAt > 0 && stack.isDamageableItem() && percentLeft(stack) < wornAt;
	}

	/* would the armoury take this NPC's worn gear: Takes worn gear on, linked, own or team, in range, tier (Hand out may be off) */
	public static boolean takesWornFrom(TileArmoury armoury, NpcPlayerOwned npc) {
		return armoury.getSettings().takesWorn && armoury.isLinked() && npc.getUseArmoury() && ownedBy(armoury, npc) && inRange(armoury, npc)
				&& npc.getTier() >= armoury.getSettings().lowestTier;
	}

	/* the loaded armouries of the NPC's level (block entities that are there) */
	public static List<TileArmoury> loadedArmouries(NpcPlayerOwned npc) {
		List<TileArmoury> list = new ArrayList<>();
		for (net.minecraft.core.BlockPos pos : TileArmoury.loadedIn(npc.level())) {
			if (npc.level().isLoaded(pos) && npc.level().getBlockEntity(pos) instanceof TileArmoury armoury && !armoury.isRemoved()) {
				list.add(armoury);
			}
		}
		return list;
	}

	/* the loop guard for an NPC: the highest Worn at of the armouries that would take its worn gear, 0 when none would */
	public static int skipWornAt(NpcPlayerOwned npc) {
		int at = 0;
		for (TileArmoury armoury : loadedArmouries(npc)) {
			if (takesWornFrom(armoury, npc)) {
				at = Math.max(at, armoury.getSettings().wornAt);
			}
		}
		return at;
	}

	/* does the armoury hand this slot out to this NPC (served, and the slot's kind on for its class), filled or not */
	private static boolean handsOut(TileArmoury armoury, NpcPlayerOwned npc, EquipmentSlot slot) {
		if (!armoury.isLinked() || !serves(armoury, npc)) {
			return false;
		}
		String c = rowClass(npc);
		ArmourySettings.ClassRow row = c == null ? null : armoury.getSettings().row(c);
		if (row == null) {
			return false;
		}
		return switch (slot) {
			case MAINHAND -> row.main;
			case OFFHAND -> row.shield && SHIELD_CLASSES.contains(c);
			default -> row.armour();
		};
	}

	/*
	 * The NPC's held items it would leave at this drop-off armoury: worn below its Worn at, and a replacement waits for
	 * it (an armoury that hands that slot out to it has a fitting item not below this Worn at). Without a replacement it
	 * keeps the worn item, so it is never left bare.
	 */
	public static List<EquipmentSlot> wornSlotsFor(TileArmoury dropOff, NpcPlayerOwned npc) {
		List<EquipmentSlot> slots = new ArrayList<>();
		if (!takesWornFrom(dropOff, npc)) {
			return slots;
		}
		int wornAt = dropOff.getSettings().wornAt;
		//the replacement must survive the loop guard of the next fetch: not below any taker's mark, not only this one's
		int replacementAt = skipWornAt(npc);
		String c = rowClass(npc);
		for (EquipmentSlot slot : SLOTS) {
			ItemStack held = npc.getItemBySlot(slot);
			if (held.isEmpty() || !isWorn(held, wornAt) || c == null) {
				continue;
			}
			if (slot == EquipmentSlot.OFFHAND && !held.canPerformAction(ItemAbilities.SHIELD_BLOCK)) {
				continue;
			}
			for (TileArmoury handOut : loadedArmouries(npc)) {
				if (handsOut(handOut, npc, slot) && hasReplacement(handOut, c, npc.getNpcType(), slot, replacementAt)) {
					slots.add(slot);
					break;
				}
			}
		}
		return slots;
	}

	private static boolean hasReplacement(TileArmoury handOut, String c, String npcType, EquipmentSlot slot, int wornAt) {
		TileWarehouseBase warehouse = handOut.warehouse().orElse(null);
		if (warehouse == null) {
			return false;
		}
		for (Map.Entry<ItemHashEntry, ItemStack> e : warehouse.gearEntries().entrySet()) {
			ItemStack stack = e.getValue();
			if (fits(handOut.getSettings(), c, npcType, slot, stack) && !isWorn(stack, wornAt) && warehouse.countOf(e.getKey()) > 0) {
				return true;
			}
		}
		return false;
	}

	/* the nearest armoury this NPC would leave worn gear at now, or null */
	@Nullable
	public static TileArmoury dropOffFor(NpcPlayerOwned npc) {
		TileArmoury nearest = null;
		double best = Double.MAX_VALUE;
		for (TileArmoury armoury : loadedArmouries(npc)) {
			double d = npc.distanceToSqr(armoury.getBlockPos().getCenter());
			if (d < best && !wornSlotsFor(armoury, npc).isEmpty()) {
				best = d;
				nearest = armoury;
			}
		}
		return nearest;
	}

	/* ---------------------------------------------------------------- upgrades */

	/* the score without the durability column: wear never makes an item better, so it cannot restart swaps */
	public static double[] upgradeScore(String c, EquipmentSlot slot, ItemStack stack) {
		double[] full = score(c, slot, stack);
		if (slot == EquipmentSlot.OFFHAND) {
			return new double[] {full[1], 0};
		}
		if (slot == EquipmentSlot.MAINHAND && "archer".equals(c)) {
			return new double[] {full[0], 0};
		}
		return new double[] {full[0], full[1]};
	}

	/* strictly better: the first column greater, or equal with the second greater */
	public static boolean strictlyBetter(double[] candidate, double[] held) {
		return candidate[0] > held[0] || candidate[0] == held[0] && candidate[1] > held[1];
	}

	/* a swap the armoury would make for one of the NPC's filled slots: the stocked item it would take */
	public record Upgrade(EquipmentSlot slot, ItemStack candidate) {}

	/* the swaps this armoury (Upgrades on, serving the NPC) offers for its filled slots, with W3's filters and W4's loop guard */
	public static List<Upgrade> upgradesFor(TileArmoury armoury, NpcPlayerOwned npc) {
		List<Upgrade> upgrades = new ArrayList<>();
		TileWarehouseBase warehouse = armoury.warehouse().orElse(null);
		String c = rowClass(npc);
		if (warehouse == null || c == null || !armoury.getSettings().upgrades || !npc.getUseArmoury()) {
			return upgrades;
		}
		int skip = skipWornAt(npc);
		for (EquipmentSlot slot : SLOTS) {
			ItemStack held = npc.getItemBySlot(slot);
			if (held.isEmpty() || !handsOut(armoury, npc, slot)) {
				continue;
			}
			ItemStack candidate = best(armoury, warehouse, c, npc.getNpcType(), slot, skip);
			if (candidate != null && strictlyBetter(upgradeScore(c, slot, candidate), upgradeScore(c, slot, held))) {
				upgrades.add(new Upgrade(slot, candidate.copyWithCount(1)));
			}
		}
		return upgrades;
	}

	/*
	 * The swaps at the armoury: for each, take the new item, then put the old one in; when the warehouse cannot take the
	 * old one, the new one goes back and the old one stays (nothing lost). Returns how many slots were swapped.
	 */
	public static int performUpgrades(TileArmoury armoury, NpcPlayerOwned npc) {
		TileWarehouseBase warehouse = armoury.warehouse().orElse(null);
		if (warehouse == null) {
			return 0;
		}
		int swapped = 0;
		for (Upgrade upgrade : upgradesFor(armoury, npc)) {
			ItemStack taken = warehouse.takeOne(upgrade.candidate());
			if (taken.isEmpty()) {
				continue;
			}
			ItemStack old = npc.getItemBySlot(upgrade.slot());
			ItemStack rest = warehouse.tryAdd(old.copy());
			if (!rest.isEmpty()) {
				//the old one does not fit: the new one goes back (its room was just freed); should it not, it is dropped, never lost
				ItemStack back = warehouse.tryAdd(taken);
				if (!back.isEmpty()) {
					npc.spawnAtLocation(back);
				}
				continue;
			}
			npc.setItemSlot(upgrade.slot(), taken);
			swapped++;
		}
		return swapped;
	}

	/*
	 * the nearest armoury with Upgrades on that offers this NPC a swap now, or null. The fetch goal asks only when the stock
	 * can fill none of its empty slots: a slot the stock has nothing for does not block an upgrade.
	 */
	@Nullable
	public static TileArmoury upgradeFor(NpcPlayerOwned npc) {
		TileArmoury nearest = null;
		double best = Double.MAX_VALUE;
		for (TileArmoury armoury : loadedArmouries(npc)) {
			double d = npc.distanceToSqr(armoury.getBlockPos().getCenter());
			if (d < best && armoury.getSettings().upgrades && !upgradesFor(armoury, npc).isEmpty()) {
				best = d;
				nearest = armoury;
			}
		}
		return nearest;
	}
}
