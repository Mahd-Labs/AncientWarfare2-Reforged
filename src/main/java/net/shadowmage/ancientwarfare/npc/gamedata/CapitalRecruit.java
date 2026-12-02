package net.shadowmage.ancientwarfare.npc.gamedata;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import net.shadowmage.ancientwarfare.automation.tile.warehouse2.TileWarehouseBase;
import net.shadowmage.ancientwarfare.npc.block.BlockTownHall;
import net.shadowmage.ancientwarfare.npc.config.AWNPCStatics;
import net.shadowmage.ancientwarfare.npc.entity.ItemPayer;
import net.shadowmage.ancientwarfare.npc.entity.NpcBase;
import net.shadowmage.ancientwarfare.npc.entity.NpcPromotionCost;
import net.shadowmage.ancientwarfare.npc.entity.NpcPromotionCost.CostItem;
import net.shadowmage.ancientwarfare.npc.entity.NpcRecruits;
import net.shadowmage.ancientwarfare.npc.init.AWNPCEntities;
import net.shadowmage.ancientwarfare.npc.item.ItemNpcSpawner;
import net.shadowmage.ancientwarfare.npc.tile.TileCapitalHall;
import net.shadowmage.ancientwarfare.npc.xmod.IStructureHooks.CapitalInfo;
import net.shadowmage.ancientwarfare.npc.xmod.NpcXmod;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/*
 * Capital recruits, the server side: a claimed capital hall makes its town's unit (Knight, Warband, Wizard, Sapper) as a
 * spawner item for a player of the capital's side, paid in items (recruit_costs) from the inventory, then from the
 * nearest warehouse of the player's team whose controller stands inside the town (recruit_pay_from).
 * - Checks, in order (the first that fails is the answer): OFF, NOT_CAPITAL, UNCLAIMED, NO_UNIT, WRONG_UNIT, SIDE, FAR,
 *   POP, then ITEMS at the payment. Side = the capital entry's owner or a teammate (not a friend); the entry is the truth.
 * - Creative: same side rule, no cost, no population cap.
 * - A click is one server call: checks, plan, take (refund if a warehouse gives less), make the item, deliver. No quote
 *   or pending state is kept; the quote is for the screen only.
 * - The item comes from a fresh NPC of the unit's class with its kind (never added to the world): class, kind and tier 1
 *   as any spawner stores them, no gear, no owner (the placer owns it).
 * - Delivery: into the inventory; what does not fit lies at the player's feet, for that player only.
 */
public final class CapitalRecruit {
	private CapitalRecruit() {}

	public static final double REACH = 8D;
	public static final int LOOKUP_TICKS = 20;
	public static final int MAX_CHUNK_LOOKUPS = 4096;
	public static final int MAX_KINDS = 6;

	/* the last warehouse lookup of a player at a hall: when, and what it found (null: none) */
	public record Lookup(long time, @Nullable BlockPos warehouse) {}

	/* what a click did: the refusal (NONE: made), whether the item was dropped, and the item */
	public record Result(RecruitRefusal refusal, boolean dropped, ItemStack item) {}

	/* ---------------------------------------------------------------- costs */

	private static List<String> parsedFrom;
	private static Map<String, List<CostItem>> parsed = Map.of();
	private static Map<String, List<CostItem>> defaults;

	public static synchronized Map<String, List<CostItem>> costs() {
		if (defaults == null) {
			defaults = NpcPromotionCost.parse(AWNPCStatics.RECRUIT_COSTS_DEFAULT, "recruit_costs (default)", NpcRecruits.KINDS::contains, "unit", MAX_KINDS, true);
		}
		List<String> raw = AWNPCStatics.recruitCosts;
		if (raw != parsedFrom) {
			parsed = NpcPromotionCost.parse(raw == null ? List.of() : raw, "recruit_costs", NpcRecruits.KINDS::contains, "unit", MAX_KINDS, true);
			parsedFrom = raw;
		}
		Map<String, List<CostItem>> out = new HashMap<>();
		for (String kind : NpcRecruits.KINDS) {
			List<CostItem> items = parsed.get(kind);
			out.put(kind, items != null ? items : defaults.getOrDefault(kind, List.of()));
		}
		return out;
	}

	/* the cost of one recruit of this kind (its valid config entry, else its default entry; never empty for a kind) */
	public static List<CostItem> costOf(String kind) {
		return costs().getOrDefault(kind, List.of());
	}

	/* ---------------------------------------------------------------- the hall */

	public static Optional<CapitalInfo> entryOf(TileCapitalHall hall) {
		return NpcXmod.structure().capitalAt(hall.getLevel(), hall.getBlockPos());
	}

	/* the unit a capital town trains, "" for none */
	public static String kindOf(@Nullable CapitalInfo info, TileCapitalHall hall) {
		String town = info != null ? info.town() : hall.getCapitalTown();
		return NpcRecruits.parse(NpcXmod.structure().recruitKindOf(town));
	}

	private static boolean far(Player player, BlockPos hall) {
		return player.distanceToSqr(hall.getX() + 0.5, hall.getY() + 0.5, hall.getZ() + 0.5) > REACH * REACH;
	}

	private static boolean free(Player player) {
		return player.isCreative();
	}

	/* checks 1 to 8 for this player and unit word ("" or null: the hall's own unit, for the quote) */
	public static RecruitRefusal check(BlockEntity tile, Player player, @Nullable String word) {
		if (!AWNPCStatics.capitalRecruitsEnabled) {
			return RecruitRefusal.OFF;
		}
		if (!(tile instanceof TileCapitalHall hall)) {
			return RecruitRefusal.NOT_CAPITAL;
		}
		Optional<CapitalInfo> info = entryOf(hall);
		if (info.isEmpty() || info.get().owner().isEmpty()) {
			return RecruitRefusal.UNCLAIMED;
		}
		String kind = kindOf(info.get(), hall);
		if (kind.isEmpty()) {
			return RecruitRefusal.NO_UNIT;
		}
		if (word != null && !word.isEmpty() && !kind.equals(word)) {
			return RecruitRefusal.WRONG_UNIT;
		}
		if (!BlockTownHall.sameSide(hall.getLevel(), info.get(), player)) {
			return RecruitRefusal.SIDE;
		}
		if (far(player, hall.getBlockPos())) {
			return RecruitRefusal.FAR;
		}
		if (!free(player) && PopulationCap.countFor(hall.getLevel(), player.getUUID()) >= PopulationCap.capFor(hall.getLevel(), player.getUUID())) {
			return RecruitRefusal.POP;
		}
		return RecruitRefusal.NONE;
	}

	/* ---------------------------------------------------------------- the warehouse */

	/*
	 * The warehouse that may pay for this player at this hall, or null (recruit_pay_from = inventory, or none). The search
	 * runs at most once per player per hall per LOOKUP_TICKS; inside that window the found position is re-checked (still
	 * a warehouse, not removed, the player may command it) and a failed re-check counts as none.
	 */
	@Nullable
	public static TileWarehouseBase warehouseFor(TileCapitalHall hall, Player player) {
		if (!"inventory_then_warehouse".equals(AWNPCStatics.recruitPayFrom)) {
			return null;
		}
		Level level = hall.getLevel();
		long now = level.getGameTime();
		Lookup last = hall.recruitLookups.get(player.getUUID());
		if (last == null || now - last.time() >= LOOKUP_TICKS || now < last.time()) {
			TileWarehouseBase found = search(hall, player);
			last = new Lookup(now, found == null ? null : found.getBlockPos());
			hall.recruitLookups.put(player.getUUID(), last);
			return found;
		}
		if (last.warehouse() == null) {
			return null;
		}
		BlockEntity be = level.getBlockEntity(last.warehouse());
		return be instanceof TileWarehouseBase w && usable(w, hall, player) ? w : null;
	}

	private static boolean usable(TileWarehouseBase w, TileCapitalHall hall, Player player) {
		BlockPos p = w.getBlockPos();
		BlockPos min = hall.getAreaMin(), max = hall.getAreaMax();
		return !w.isRemoved() && p.getX() >= min.getX() && p.getX() <= max.getX() && p.getZ() >= min.getZ() && p.getZ() <= max.getZ()
				&& w.getOwner() != null && w.getOwner().playerHasCommandPermissions(hall.getLevel(), player.getUUID(), player.getGameProfile().getName());
	}

	/* the walk over the town's loaded chunk columns (never loads one): the usable warehouse nearest the hall */
	@Nullable
	private static TileWarehouseBase search(TileCapitalHall hall, Player player) {
		if (!(hall.getLevel() instanceof ServerLevel level)) {
			return null;
		}
		BlockPos min = hall.getAreaMin(), max = hall.getAreaMax(), at = hall.getBlockPos();
		TileWarehouseBase best = null;
		double bestDist = Double.MAX_VALUE;
		int lookups = 0;
		for (int cx = min.getX() >> 4; cx <= max.getX() >> 4 && lookups < MAX_CHUNK_LOOKUPS; cx++) {
			for (int cz = min.getZ() >> 4; cz <= max.getZ() >> 4 && lookups < MAX_CHUNK_LOOKUPS; cz++) {
				lookups++;
				hall.recruitChunkLookups++;
				LevelChunk chunk = level.getChunkSource().getChunkNow(cx, cz);
				if (chunk == null) {
					continue;
				}
				for (BlockEntity be : chunk.getBlockEntities().values()) {
					if (!(be instanceof TileWarehouseBase w) || !usable(w, hall, player)) {
						continue;
					}
					double d = w.getBlockPos().distSqr(at);
					if (best == null || d < bestDist || d == bestDist && before(w.getBlockPos(), best.getBlockPos())) {
						best = w;
						bestDist = d;
					}
				}
			}
		}
		return best;
	}

	/* the tie rule: lowest x, then z, then y */
	private static boolean before(BlockPos a, BlockPos b) {
		if (a.getX() != b.getX()) {
			return a.getX() < b.getX();
		}
		if (a.getZ() != b.getZ()) {
			return a.getZ() < b.getZ();
		}
		return a.getY() < b.getY();
	}

	/* ---------------------------------------------------------------- the click */

	/* the Recruit click, one server call: checks, pay, make, deliver */
	/*
	 * A Recruit click from the screen. A click by the same player at the same hall less than REPEAT_TICKS after one that
	 * bought is the second click of a double click: ignored (null), nothing is paid. The screen also keeps the button
	 * grey that long after a purchase, but a reply can beat a fast second click, so the server decides.
	 */
	public static final int REPEAT_TICKS = 10;
	private static final java.util.Map<java.util.UUID, long[]> LAST_PURCHASE = new java.util.concurrent.ConcurrentHashMap<>();

	@javax.annotation.Nullable
	public static Result recruitClick(BlockEntity tile, Player player, String word) {
		long now = tile.getLevel().getGameTime();
		long hall = tile.getBlockPos().asLong();
		long[] last = LAST_PURCHASE.get(player.getUUID());
		if (last != null && last[0] == hall && now >= last[1] && now - last[1] < REPEAT_TICKS) {
			return null;
		}
		Result r = recruit(tile, player, word);
		if (r.refusal() == RecruitRefusal.NONE) {
			LAST_PURCHASE.put(player.getUUID(), new long[] {hall, now});
		}
		return r;
	}

	public static Result recruit(BlockEntity tile, Player player, String word) {
		if (tile.getLevel() == null || tile.getLevel().isClientSide) {
			return new Result(RecruitRefusal.NOT_CAPITAL, false, ItemStack.EMPTY);
		}
		RecruitRefusal r = check(tile, player, word == null ? "" : word);
		if (word == null || word.isEmpty()) {
			r = r == RecruitRefusal.NONE ? RecruitRefusal.WRONG_UNIT : r; //a click must name the unit
		}
		if (r != RecruitRefusal.NONE) {
			return new Result(r, false, ItemStack.EMPTY);
		}
		TileCapitalHall hall = (TileCapitalHall) tile;
		String kind = NpcRecruits.parse(word);
		if (!free(player)) {
			List<CostItem> cost = costOf(kind);
			if (cost.isEmpty() || !ItemPayer.pay(player, ItemPayer.of(warehouseFor(hall, player)), cost)) {
				return new Result(RecruitRefusal.ITEMS, false, ItemStack.EMPTY);
			}
		}
		ItemStack item = recruitItem(hall.getLevel(), kind, 1);
		ItemStack shown = item.copy();
		boolean dropped = deliver(player, item);
		return new Result(RecruitRefusal.NONE, dropped, shown);
	}

	/* the spawner of this unit, from a fresh NPC of its class (never added to the world); EMPTY for no kind */
	public static ItemStack recruitItem(Level level, String kind, int count) {
		String k = NpcRecruits.parse(kind);
		if (k.isEmpty()) {
			return ItemStack.EMPTY;
		}
		NpcBase npc = AWNPCEntities.createNpc(level, "combat", NpcRecruits.baseClass(k), "");
		if (npc == null) {
			return ItemStack.EMPTY;
		}
		npc.setRecruitKind(k);
		ItemStack stack = ItemNpcSpawner.getSpawnerItemForNpc(npc);
		npc.discard();
		stack.setCount(Math.max(1, Math.min(count, stack.getMaxStackSize())));
		return stack;
	}

	/* into the inventory; what is left lies at the player's feet for that player only. true: something was dropped */
	public static boolean deliver(Player player, ItemStack stack) {
		player.getInventory().add(stack);
		if (stack.isEmpty()) {
			return false;
		}
		ItemEntity drop = new ItemEntity(player.level(), player.getX(), player.getY(), player.getZ(), stack.copy());
		drop.setNoPickUpDelay();
		drop.setTarget(player.getUUID());
		player.level().addFreshEntity(drop);
		stack.setCount(0);
		return true;
	}

	/* ---------------------------------------------------------------- screen data */

	/*
	 * The quote for the Recruit tab (display only; a click never reads it): unit, refusal, holder, the cost; for a player
	 * of the capital's side also the have-counts (inventory + warehouse), free, warehouse and its owner, payFrom, pop and
	 * cap. A player not on the side (or refused before the side is known) gets only unit, refusal, holder and the cost.
	 */
	public static CompoundTag quote(BlockEntity tile, Player player) {
		CompoundTag tag = new CompoundTag();
		RecruitRefusal r = check(tile, player, null);
		TileCapitalHall hall = tile instanceof TileCapitalHall h ? h : null;
		Optional<CapitalInfo> info = hall == null ? Optional.empty() : entryOf(hall);
		String kind = hall == null ? "" : kindOf(info.orElse(null), hall);
		List<CostItem> cost = kind.isEmpty() ? List.of() : costOf(kind);
		tag.putString("unit", kind);
		tag.putString("holder", info.map(CapitalInfo::ownerName).orElse(""));
		boolean full = r == RecruitRefusal.NONE || r == RecruitRefusal.FAR || r == RecruitRefusal.POP;
		if (!full) {
			tag.putString("refusal", r.name());
			tag.put("items", NpcPromotionCost.itemsTag(cost));
			return tag;
		}
		boolean free = free(player);
		TileWarehouseBase warehouse = free ? null : warehouseFor(hall, player);
		ItemPayer.Stock stock = ItemPayer.of(warehouse);
		if (r == RecruitRefusal.NONE && !free && !ItemPayer.missing(player, stock, cost).isEmpty()) {
			r = RecruitRefusal.ITEMS;
		}
		tag.putString("refusal", r.name());
		ListTag items = NpcPromotionCost.itemsTag(cost);
		for (int i = 0; i < cost.size(); i++) {
			items.getCompound(i).putInt("have", ItemPayer.have(player, stock, cost.get(i)));
		}
		tag.put("items", items);
		tag.putBoolean("free", free);
		if (warehouse != null) {
			BlockPos p = warehouse.getBlockPos();
			tag.putIntArray("warehouse", new int[] {p.getX(), p.getY(), p.getZ()});
			tag.putString("warehouseOwner", warehouse.getOwner() == null ? "" : warehouse.getOwner().getName());
		}
		tag.putString("payFrom", AWNPCStatics.recruitPayFrom);
		tag.putInt("pop", PopulationCap.countFor(hall.getLevel(), player.getUUID()));
		tag.putInt("cap", PopulationCap.capFor(hall.getLevel(), player.getUUID()));
		return tag;
	}
}
