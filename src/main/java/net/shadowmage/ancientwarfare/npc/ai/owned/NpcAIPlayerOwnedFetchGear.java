package net.shadowmage.ancientwarfare.npc.ai.owned;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.shadowmage.ancientwarfare.automation.armoury.ArmouryRules;
import net.shadowmage.ancientwarfare.automation.armoury.TileArmoury;
import net.shadowmage.ancientwarfare.automation.tile.warehouse2.TileWarehouseBase;
import net.shadowmage.ancientwarfare.npc.ai.NpcAI;
import net.shadowmage.ancientwarfare.npc.entity.NpcPlayerOwned;
import net.shadowmage.ancientwarfare.npc.npc_command.NpcCommand;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Optional;

/*
 * An idle NPC with an empty slot its armoury fills walks to the nearest armoury that serves it and takes the best
 * stored item for each empty slot from the linked warehouse (free: no worker energy). It never replaces a filled slot.
 * Checked every 100 ticks; a check with nothing to fetch looks for an upgrade (Upgrades on) as well. A trip gives up
 * after 3 failed paths (then it waits 200, 600, 1200 and at most 2400 ticks while it stays unreachable, and the armoury screen
 * says it can't reach; carried or teleported more than 4 blocks (its own wandering does not count), given a new order, or an armoury placed or linked, it tries again at once;
 * NPCs that cannot reach an armoury from one 16 x 16 column take turns trying) or after 600 ticks on a good path (it tries
 * again at the next check); a trip that leaves something missing waits 1200 ticks before the next.
 * No trip starts while a player has the NPC's screen open. An unfed NPC with no food to get (no upkeep point, or one that
 * holds no food) still makes its trips; with food to get it eats first.
 */
public class NpcAIPlayerOwnedFetchGear extends NpcAI<NpcPlayerOwned> {
	public static final int CHECK_INTERVAL = 100;
	public static final int GIVE_UP_TICKS = 600;
	public static final int FAILED_PATHS = 3;
	/* "can't reach the armoury": 10 s, then 30 s, 1 min and 2 min as the ceiling while it stays unreachable */
	public static final int[] UNREACHABLE_WAITS = {200, 600, 1200, 2400};
	/* moved farther than this (blocks) from where it was marked "can't reach" by anything but its own steps, it tries again */
	public static final double UNREACHABLE_MOVED = 4D;
	public static final int LACKS_COOLDOWN = 1200;
	/* failed turn answers of another NPC taken in a row before it tries itself (its own path may be fine: one column can hold
	 * a walled-in NPC and one on open ground) */
	public static final int COPIED_FAILURES_THEN_TRY = 2;
	/* "within 2.5 blocks" of the armoury block's centre */
	public static final double REACH = 2.5D;
	/* a path that brings the NPC no closer than this in PATH_CHECK ticks counts as failed */
	private static final int PATH_CHECK = 40;
	private static final double PROGRESS = 0.5D;

	private boolean running;
	/* the armoury turn this trip holds (it tries for the NPCs that wait in its column), or null */
	@Nullable
	private TileArmoury.Turn turn;
	/* between start() and stop() (running ends earlier, when the trip finishes) */
	private boolean active;
	/* this trip leaves worn gear at the armoury (Takes worn gear) instead of fetching */
	private boolean dropOff;
	/* this trip swaps held items for strictly better ones (Upgrades) */
	private boolean upgrade;
	/* this trip breaks a follow, or a Guard or Attack-area order, for an empty main hand */
	private boolean followTrip;
	/* after a trip made without an order: where it walks back to (the spot it left, or its finished Move order's spot) */
	@Nullable
	private BlockPos returnTo;
	/* the trip is over and it walks back to returnTo */
	private boolean returning;
	/* within this distance of returnTo it is back */
	public static final double BACK = 1.5D;
	@Nullable
	private BlockPos target;
	/* where it walks: a free spot beside the armoury (a path to the solid block itself counts as a failed search) */
	@Nullable
	private BlockPos walkTo;
	private long nextCheck;
	/* the first check comes at a random tick of the first CHECK_INTERVAL, so NPCs spawned or loaded together look apart */
	private boolean spread;
	/* GameTests: the tick of the first 100-tick check (-1: none yet) */
	public long firstCheckAt = -1;
	private int ticks;
	private int failedPaths;
	/* the navigator's search count at the last path check (-1: not an NpcNavigator, every check counts) */
	private int searchesAtCheck;
	private double bestDistance;
	/* a trip decided while the hunger goals held the NPC (tripInsteadOfHunger): canUse starts it within PENDING_TICKS */
	private boolean pending;
	private long pendingAt;
	private static final int PENDING_TICKS = 20;

	public NpcAIPlayerOwnedFetchGear(NpcPlayerOwned npc) {
		super(npc);
		setMutexBits(MOVE);
	}

	/* nothing stops the NPC from going now: idle, owned, switch on, fed or nothing to eat (the 100-tick rhythm and cooldown aside) */
	public static boolean mayGo(NpcPlayerOwned npc) {
		return npc.getUseArmoury() && npc.getOwner() != net.shadowmage.ancientwarfare.core.owner.Owner.EMPTY && !npc.isPassenger() && !npc.isSleeping() && npc.getTarget() == null
				&& npc.getFollowingEntity() == null && npc.getCurrentCommand() == NpcCommand.Command.NONE && fedOrNoFood(npc);
	}

	/* hunger holds a trip back only while there is food to get: then the NPC eats first */
	private static boolean fedOrNoFood(NpcPlayerOwned npc) {
		return npc.getFoodRemaining() > 0 || !foodWithinReach(npc);
	}

	/*
	 * food the NPC could get now: its upkeep point is in this dimension and holds food, or is not loaded (then it cannot be
	 * known, and the NPC goes to eat first, as before). No upkeep point, or one without food: false.
	 */
	public static boolean foodWithinReach(NpcPlayerOwned npc) {
		Optional<BlockPos> point = npc.getUpkeepPoint();
		if (!npc.requiresUpkeep() || point.isEmpty() || npc.getUpkeepDimensionId() != npc.level().dimension()) {
			return false;
		}
		if (!npc.level().isLoaded(point.get())) {
			return true;
		}
		return net.shadowmage.ancientwarfare.core.util.WorldTools.getItemHandlerFromTile(npc.level(), point.get(), npc.getUpkeepBlockSide()).map(h -> {
			for (int slot = 0; slot < h.getSlots(); slot++) {
				if (net.shadowmage.ancientwarfare.npc.AncientWarfareNPC.statics.getFoodValue(h.getStackInSlot(slot)) > 0) {
					return true;
				}
			}
			return false;
		}).orElse(false);
	}

	/* a player has this NPC's screen open (any of its containers); no trip starts then, the next check after closing looks */
	public static boolean screenOpen(NpcPlayerOwned npc) {
		for (net.minecraft.world.entity.player.Player player : npc.level().players()) {
			if (player.containerMenu instanceof net.shadowmage.ancientwarfare.core.container.ContainerEntityBase<?> menu && menu.entity == npc) {
				return true;
			}
		}
		return false;
	}

	/* the nearest loaded, linked armoury that serves this NPC and has stock for one of its empty slots, or null */
	@Nullable
	public static TileArmoury armouryToVisit(NpcPlayerOwned npc) {
		Level level = npc.level();
		TileArmoury nearest = null;
		double nearestSq = Double.MAX_VALUE;
		for (BlockPos pos : TileArmoury.loadedIn(level)) {
			if (!level.isLoaded(pos) || !(level.getBlockEntity(pos) instanceof TileArmoury armoury) || armoury.isRemoved()) {
				continue;
			}
			Optional<TileWarehouseBase> warehouse = armoury.warehouse();
			if (warehouse.isEmpty() || !ArmouryRules.serves(armoury, npc)) {
				continue;
			}
			double d = npc.distanceToSqr(pos.getCenter());
			if (d < nearestSq && hasStockFor(armoury, warehouse.get(), npc)) {
				nearest = armoury;
				nearestSq = d;
			}
		}
		return nearest;
	}

	/* a linked armoury serves the NPC and would fill one of its slots (or an archer's low quiver) */
	private static boolean lacksWithoutStock(NpcPlayerOwned npc) {
		Level level = npc.level();
		for (BlockPos pos : TileArmoury.loadedIn(level)) {
			if (level.isLoaded(pos) && level.getBlockEntity(pos) instanceof TileArmoury armoury && armoury.isLinked() && ArmouryRules.serves(armoury, npc)
					&& (!ArmouryRules.neededSlots(armoury.getSettings(), npc).isEmpty() || ArmouryRules.quiverLow(npc))) {
				return true;
			}
		}
		return false;
	}

	/* the gear lists of the warehouses behind every armoury serving this NPC: moves when a gear kind appears or disappears */
	public static long stockStamp(NpcPlayerOwned npc) {
		long stamp = 17;
		for (TileArmoury armoury : ArmouryRules.loadedArmouries(npc)) {
			if (armoury.isLinked() && ArmouryRules.serves(armoury, npc) && armoury.warehouse().isPresent()) {
				TileWarehouseBase warehouse = armoury.warehouse().get();
				stamp = stamp * 31 + warehouse.getBlockPos().asLong();
				stamp = stamp * 31 + warehouse.gearVersion();
			}
		}
		return stamp;
	}

	/*
	 * nothing in stock for an empty slot: wait LACKS_COOLDOWN, or until the stock's gear list changes. This wait is not a
	 * "can't reach" (an old mark would keep the stock change from waking it and show "can't reach"); its strikes stay for
	 * the turns
	 */
	private static void waitForStock(NpcPlayerOwned npc, long now) {
		npc.armouryUnreachable = false;
		npc.armouryCooldownUntil = now + LACKS_COOLDOWN;
		npc.stockWaitStamp = stockStamp(npc);
	}

	private static boolean hasStockFor(TileArmoury armoury, TileWarehouseBase warehouse, NpcPlayerOwned npc) {
		String c = ArmouryRules.rowClass(npc);
		if (c == null) {
			return false;
		}
		//an archer: plain arrows for a quiver below half, special ones for an empty off hand (one trip takes them with the gear)
		if (ArmouryRules.arrowsInStock(armoury, warehouse, npc)) {
			return true;
		}
		int skip = ArmouryRules.skipWornAt(npc);
		for (EquipmentSlot slot : ArmouryRules.neededSlots(armoury.getSettings(), npc)) {
			if (ArmouryRules.best(armoury, warehouse, c, npc.getNpcType(), slot, skip) != null) {
				return true;
			}
		}
		return false;
	}

	/* how far around a following NPC an enemy keeps it from leaving for the armoury */
	public static final double FOLLOW_ENEMY_RANGE = 16D;

	/* a Guard or Attack-area order: it holds the NPC to a place or an entity until the player ends it */
	public static boolean pinnedByOrder(NpcPlayerOwned npc) {
		NpcCommand.CommandType type = npc.getCurrentCommand().type;
		return type == NpcCommand.CommandType.GUARD || type == NpcCommand.CommandType.ATTACK_AREA;
	}

	/* following a player, or held by a Guard or Attack-area order: only an empty main hand takes it to the armoury */
	public static boolean heldByOrder(NpcPlayerOwned npc) {
		return npc.getFollowingEntity() != null || pinnedByOrder(npc);
	}

	/*
	 * A following NPC, or one under a Guard or Attack-area order, breaks the follow or the order for one thing only: its
	 * main hand is empty (no weapon, no tool). Then it walks to the nearest serving armoury (in that armoury's range) that
	 * has a main-hand item for it, takes it, and follows again or goes back to what it guards; only while it has no
	 * target, no enemy is near, no other baton order is set, and it is not waiting out "can't reach". Everything else
	 * (armour, shield, upgrades, worn gear) still waits for idle.
	 */
	public static boolean followFetchAllowed(NpcPlayerOwned npc) {
		//cheap checks only; the enemy scan is enemyNear, run last and only when a trip would start
		boolean pinned = pinnedByOrder(npc);
		if (npc.getFollowingEntity() == null && !pinned || !npc.getMainHandItem().isEmpty() || !npc.getUseArmoury() || npc.isPassenger() || npc.isSleeping()
				|| npc.getTarget() != null || !pinned && npc.getCurrentCommand() != NpcCommand.Command.NONE || !fedOrNoFood(npc)
				|| npc.getOwner() == net.shadowmage.ancientwarfare.core.owner.Owner.EMPTY || ArmouryRules.rowClass(npc) == null) {
			return false;
		}
		return !(npc.armouryUnreachable && npc.armouryCooldownUntil >= 0 && npc.level().getGameTime() < npc.armouryCooldownUntil);
	}

	/* an enemy near that is hunting (has a target: the NPC, its player, anyone); one standing idle does not hold it back */
	public static boolean enemyNear(NpcPlayerOwned npc) {
		npc.enemyScans++;
		return !npc.level().getEntitiesOfClass(net.minecraft.world.entity.Mob.class, npc.getBoundingBox().inflate(FOLLOW_ENEMY_RANGE),
				e -> e.isAlive() && e instanceof net.minecraft.world.entity.monster.Enemy && e.getTarget() != null).isEmpty();
	}

	/*
	 * the armoury a following NPC would fetch its main-hand item from now, or null. The stock is looked at in the idle
	 * path's rhythm: at most once per CHECK_INTERVAL, after a look that found nothing not before LACKS_COOLDOWN, and at the
	 * next call after a gear change (that look clears the mark). The enemy scan comes last, only when a trip would start.
	 */
	@Nullable
	public static BlockPos followFetchArmoury(NpcPlayerOwned npc) {
		if (!followFetchAllowed(npc)) {
			npc.followFetchAt = null;
			return null;
		}
		if (screenOpen(npc)) {
			//no trip while its screen is open; the gear-change mark stays for the look after it closes
			return null;
		}
		long now = npc.level().getGameTime();
		if (now >= npc.followFetchNextLook || npc.gearChanged) {
			npc.gearChanged = false;
			npc.followFetchLooks++;
			npc.followFetchAt = null;
			double nearestSq = Double.MAX_VALUE;
			String c = ArmouryRules.rowClass(npc);
			boolean served = false;
			for (TileArmoury armoury : ArmouryRules.loadedArmouries(npc)) {
				Optional<TileWarehouseBase> warehouse = armoury.warehouse();
				double d = npc.distanceToSqr(armoury.getBlockPos().getCenter());
				boolean serves = warehouse.isPresent() && ArmouryRules.serves(armoury, npc);
				served |= serves;
				if (d < nearestSq && serves
						&& ArmouryRules.neededSlots(armoury.getSettings(), npc).contains(EquipmentSlot.MAINHAND)
						&& ArmouryRules.best(armoury, warehouse.get(), c, npc.getNpcType(), EquipmentSlot.MAINHAND, ArmouryRules.skipWornAt(npc)) != null) {
					npc.followFetchAt = armoury.getBlockPos();
					nearestSq = d;
				}
			}
			//an armoury serves it here but has nothing for it: the same wait as the idle path's "no stock"; none serves it
			//here (out of range as it walks with its player): look again at the next check
			npc.followFetchNextLook = now + (npc.followFetchAt == null && served ? LACKS_COOLDOWN : CHECK_INTERVAL);
		}
		if (npc.followFetchAt == null || enemyNear(npc)) {
			return null;
		}
		return npc.followFetchAt;
	}

	/* ticks after spawn or load in which equipment changes are the NPC's own gear arriving, not a change to look at */
	public static final int GEAR_WATCH_AFTER = 5;

	/*
	 * The one place every equipment change passes: vanilla compares each slot with the last tick's stack in
	 * LivingEntity.detectEquipmentUpdates (server, every tick) and NeoForge fires LivingEquipmentChangeEvent for each slot
	 * that differs, whatever changed it (a slot set, a stack shrunk to nothing by a break, a stack changed in place by a
	 * screen). The first ticks after spawn or load are skipped, so NPCs loaded together keep the spread first look.
	 */
	public static void onEquipmentChange(net.neoforged.neoforge.event.entity.living.LivingEquipmentChangeEvent event) {
		//wear alone (every hit in a fight) is no change to look at: only another item, an emptied slot or other enchantments
		ItemStack from = event.getFrom();
		ItemStack to = event.getTo();
		boolean changed = from.isEmpty() != to.isEmpty() || !ItemStack.isSameItem(from, to) || !from.getEnchantments().equals(to.getEnchantments());
		if (changed && event.getEntity() instanceof NpcPlayerOwned npc && !npc.level().isClientSide && npc.tickCount > GEAR_WATCH_AFTER) {
			npc.gearChanged = true;
			clearUnreachable(npc);
		}
	}

	/* "can't reach" is about the path: a gear change, or an armoury placed or linked since, lets it try again */
	public static void clearUnreachable(NpcPlayerOwned npc) {
		npc.unreachableStrikes = 0;
		npc.turnFailuresCopied = 0;
		npc.unreachableFrom = null;
		if (npc.armouryUnreachable) {
			npc.armouryUnreachable = false;
			npc.armouryCooldownUntil = -1;
		}
	}

	/* an armoury in range of the NPC was placed, loaded or linked after it was marked "can't reach" */
	private static boolean armouryChangedSinceUnreachable(NpcPlayerOwned npc) {
		for (TileArmoury armoury : ArmouryRules.loadedArmouries(npc)) {
			if (armoury.placedOrLinkedAt() > npc.armouryUnreachableSince && ArmouryRules.inRange(armoury, npc)) {
				return true;
			}
		}
		return false;
	}

	/* NPCs told by Upgrades switched on look past their "no stock" wait spread over this many ticks */
	public static final int FIRST_LOOK_SPREAD = 200;

	/* this NPC's place in the spread, from its UUID: the same on every check and after a reload */
	public static int lookOffset(NpcPlayerOwned npc) {
		return Math.floorMod(npc.getUUID().hashCode(), FIRST_LOOK_SPREAD);
	}

	/*
	 * a loaded armoury had Upgrades switched on since the NPC's last upgrade look (or in the same tick: that look may have
	 * come before the switch; a second look then costs little), and its place in the spread has come
	 */
	public static boolean upgradesSwitchedOn(NpcPlayerOwned npc, long now) {
		for (TileArmoury armoury : ArmouryRules.loadedArmouries(npc)) {
			long on = armoury.upgradesSwitchedOnAt();
			if (on >= 0 && on >= npc.lastUpgradeTick && armoury.getSettings().upgrades && now >= on + lookOffset(npc)) {
				return true;
			}
		}
		return false;
	}

	/*
	 * Asked by the hunger goals (get food, idle when hungry), which hold the NPC while it is unfed: true when an unfed NPC
	 * with no food to get has a trip to make (then they step aside and this goal starts it) and while that trip runs.
	 * Looks at most once per CHECK_INTERVAL.
	 */
	public boolean tripInsteadOfHunger() {
		if (npc.getFoodRemaining() > 0) {
			return false;
		}
		if (running || pending) {
			return true;
		}
		long now = npc.level().getGameTime();
		if (spreadFirstCheck(now) || now < nextCheck) {
			return false;
		}
		if (foodWithinReach(npc) || !look(now)) {
			nextCheck = Math.max(nextCheck, now + CHECK_INTERVAL);
			return false;
		}
		pending = true;
		pendingAt = now;
		return true;
	}

	@Override
	public boolean canUse() {
		if (!super.canUse()) {
			return false;
		}
		if (running && returning) {
			//walking back after the trip: an order, a follow, a target or the switch off ends it
			return returnTo != null && mayGo(npc);
		}
		if (running) {
			//on a follow trip: the cheap checks every tick, the enemy scan every 20 ticks
			return target != null && (followTrip ? followFetchAllowed(npc) && (npc.tickCount % 20 != 0 || !enemyNear(npc)) : mayGo(npc));
		}
		if (active) {
			//the trip just ended (finish) but the goal still runs: let it stop, so the next trip starts with start() and
			//fresh counters (a new trip picked up here kept the last one's failed paths and was marked "can't reach" at once)
			return false;
		}
		long now = npc.level().getGameTime();
		if (spreadFirstCheck(now)) {
			return false;
		}
		if (pending) {
			pending = false;
			if (target != null && now - pendingAt <= PENDING_TICKS) {
				return true;
			}
		}
		return look(now);
	}

	/*
	 * Once, at the goal's first evaluation: the first check (and a follower's first look) is put at a random tick of the
	 * next CHECK_INTERVAL. True on that call, which then looks no further.
	 */
	private boolean spreadFirstCheck(long now) {
		if (spread) {
			return false;
		}
		spread = true;
		nextCheck = now + npc.getRandom().nextInt(CHECK_INTERVAL);
		npc.followFetchNextLook = Math.max(npc.followFetchNextLook, nextCheck);
		return true;
	}

	/* the look for a trip; true with target, dropOff, upgrade and followTrip set for start() */
	private boolean look(long now) {
		if (npc.armouryUnreachable && npc.armouryCooldownUntil >= 0 && now < npc.armouryCooldownUntil
				&& armouryChangedSinceUnreachable(npc)) {
			clearUnreachable(npc);
		}
		if (heldByOrder(npc)) {
			//following or guarding: only an empty main hand takes it to the armoury (the follow or command goal steps aside for it)
			BlockPos at = followFetchArmoury(npc);
			if (at == null) {
				return false;
			}
			if (!takeTurn(at, now)) {
				return false;
			}
			npc.gearChanged = false;
			followTrip = true;
			dropOff = false;
			upgrade = false;
			target = at;
			return true;
		}
		if (now < nextCheck) {
			return false;
		}
		nextCheck = now + CHECK_INTERVAL;
		if (firstCheckAt < 0) {
			firstCheckAt = now;
		}
		if (!mayGo(npc) || screenOpen(npc)) {
			//a screen open: the gear-change mark stays, so the first check after it closes looks
			return false;
		}
		//a gear change, or Upgrades switched on at an armoury, looks past the "no stock" cooldown; "cannot reach the
		//armoury" still holds (it is about the path)
		boolean gear = npc.gearChanged;
		boolean switchedOn = upgradesSwitchedOn(npc, now);
		//a wait for stock also ends when the stock's gear list changed (a kind arrived or went)
		boolean stockMoved = !npc.armouryUnreachable && npc.stockWaitStamp != NpcPlayerOwned.NO_STOCK_WAIT && npc.armouryCooldownUntil >= 0
				&& now < npc.armouryCooldownUntil && stockStamp(npc) != npc.stockWaitStamp;
		if (npc.armouryCooldownUntil >= 0 && now < npc.armouryCooldownUntil && (!(gear || switchedOn || stockMoved) || npc.armouryUnreachable)) {
			return false;
		}
		npc.stockWaitStamp = NpcPlayerOwned.NO_STOCK_WAIT;
		//this look answers the change; a change it causes (a hand-out, a swap) marks again, and the look after that finds nothing
		npc.gearChanged = false;
		if (gear) {
			npc.gearLooks++;
		}
		//worn gear first: once it is left, the emptied slots are fetched at the next check
		TileArmoury drop = ArmouryRules.dropOffFor(npc);
		TileArmoury armoury = drop != null ? drop : armouryToVisit(npc);
		if (armoury == null) {
			//nothing the stock can fill now (an empty slot it has nothing for does not block it): an upgrade, looked for at
			//every check (the warehouse's gear list and the armoury's shared table keep that cheap)
			armoury = ArmouryRules.upgradeFor(npc);
			if (armoury == null) {
				npc.lastUpgradeTick = now;
			}
			if (armoury == null) {
				//an empty slot that no serving armoury has stock for: look again after LACKS_COOLDOWN, not every check
				if (lacksWithoutStock(npc)) {
					waitForStock(npc, now);
				}
				return false;
			}
			upgrade = true;
		}
		if (!takeTurn(armoury.getBlockPos(), now)) {
			return false;
		}
		dropOff = drop != null;
		target = armoury.getBlockPos();
		return true;
	}

	/*
	 * An NPC that could not reach an armoury before takes turns with the others that could not reach it from the same
	 * 16 x 16 column: while one of them tries, the rest wait for its answer; a failed answer is taken as their own (they
	 * wait as long as the trier), a good one lets them go. False: wait now (the cooldown says until when).
	 */
	private boolean takeTurn(BlockPos armouryPos, long now) {
		turn = null;
		if (npc.unreachableStrikes == 0 || !(npc.level().getBlockEntity(armouryPos) instanceof TileArmoury armoury)) {
			return true;
		}
		TileArmoury.Turn t = armoury.turn(net.minecraft.world.level.ChunkPos.asLong(npc.blockPosition()));
		if (t.answeredAt > npc.armouryUnreachableSince && t.reached) {
			return true; //another NPC from here got there since: go
		}
		if (t.trier != null && !t.trier.equals(npc.getUUID()) && now < t.busyUntil) {
			waitOnTurn(t.busyUntil, now);
			return false;
		}
		if (t.answeredAt > npc.armouryUnreachableSince && now < t.failedUntil && npc.turnFailuresCopied < COPIED_FAILURES_THEN_TRY) {
			npc.turnFailuresCopied++;
			waitOnTurn(t.failedUntil, now);
			return false;
		}
		//its own try (also after taking COPIED_FAILURES_THEN_TRY failed answers in a row, so one walled-in trier cannot hold it)
		npc.turnFailuresCopied = 0;
		t.trier = npc.getUUID();
		t.busyUntil = now + GIVE_UP_TICKS + PATH_CHECK;
		turn = t;
		return true;
	}

	private void waitOnTurn(long until, long now) {
		npc.armouryUnreachable = true;
		npc.armouryUnreachableSince = now;
		npc.armouryCooldownUntil = until;
		if (npc.unreachableFrom == null) {
			npc.unreachableFrom = npc.blockPosition();
		}
		npc.stockWaitStamp = NpcPlayerOwned.NO_STOCK_WAIT;
	}

	/* the trip that held the turn ends: it answers for its column (reached, or failed and waits until), or just lets go */
	private void answerTurn(long now, boolean answered, boolean reached) {
		if (turn != null && npc.getUUID().equals(turn.trier)) {
			turn.busyUntil = now;
			if (answered) {
				turn.answeredAt = now;
				turn.reached = reached;
				turn.failedUntil = reached ? -1 : npc.armouryCooldownUntil;
			}
		}
		turn = null;
	}

	/* a follow or Guard / Attack-area trip is under way (the command goal keeps stepping aside until it ends) */
	public boolean onHeldTrip() {
		return running && followTrip;
	}

	@Override
	public void start() {
		active = true;
		running = true;
		ticks = 0;
		failedPaths = 0;
		searchesAtCheck = searches();
		bestDistance = target == null ? 0 : Math.sqrt(npc.distanceToSqr(target.getCenter()));
		walkTo = target == null ? null : besideBlock(target);
		returning = false;
		//a trip without an order ends where it began: at its finished Move order's spot, else where it stood
		returnTo = followTrip || npc.getCurrentCommand() != NpcCommand.Command.NONE ? null
				: npc.moveOrderSpot != null ? npc.moveOrderSpot : npc.blockPosition();
		npc.addAITask(TASK_MOVE);
	}

	@Override
	public void updateTask() {
		if (returning) {
			walkBack();
			return;
		}
		if (target == null) {
			return;
		}
		ticks++;
		double distSq = npc.distanceToSqr(target.getCenter());
		if (distSq <= REACH * REACH) {
			npc.unreachableStrikes = 0; //it got there: the next "can't reach" starts at 10 s again
			npc.turnFailuresCopied = 0;
			npc.unreachableFrom = null;
			answerTurn(npc.level().getGameTime(), true, true);
			if (dropOff) {
				leaveWorn(target);
			} else if (upgrade) {
				npc.armouryUnreachable = false;
				if (npc.level().getBlockEntity(target) instanceof TileArmoury armoury) {
					ArmouryRules.performUpgrades(armoury, npc);
				}
				npc.lastUpgradeTick = npc.level().getGameTime();
			} else {
				arrive(target);
			}
			finish();
			return;
		}
		moveToPosition(walkTo != null ? walkTo : target, distSq);
		if (ticks % PATH_CHECK == 0) {
			double dist = Math.sqrt(distSq);
			//a failed path: no progress AND the pathfinder has no path that reaches the armoury; a slowed or crowded NPC
			//on a good path is only slow
			net.minecraft.world.level.pathfinder.Path path = npc.getNavigation().getPath();
			int searched = searches();
			if (dist > bestDistance - PROGRESS && (path == null || !path.canReach())) {
				if (searched >= 0 && searched == searchesAtCheck) {
					//no search since the last check: this is still the old failed path (the navigator holds off new searches
					//to a place its last search did not reach); search now and judge that at the next check
					searchNow(walkTo != null ? walkTo : target);
				} else {
					failedPaths++;
				}
			}
			searchesAtCheck = searched;
			bestDistance = Math.min(bestDistance, dist);
		}
		if (failedPaths >= FAILED_PATHS || ticks >= GIVE_UP_TICKS) {
			long now = npc.level().getGameTime();
			if (upgrade) {
				npc.lastUpgradeTick = now;
			}
			if (failedPaths >= FAILED_PATHS) {
				npc.armouryUnreachable = true;
				npc.armouryUnreachableSince = now;
				npc.armouryCooldownUntil = now + UNREACHABLE_WAITS[Math.min(npc.unreachableStrikes, UNREACHABLE_WAITS.length - 1)];
				npc.unreachableStrikes++;
				npc.unreachableFrom = npc.blockPosition();
				npc.stockWaitStamp = NpcPlayerOwned.NO_STOCK_WAIT;
				answerTurn(now, true, false);
			} else {
				//out of time on a good path (slowed, crowded): try again at the next check, not after the long wait; an old
				//"can't reach" mark ends with it (its strikes stay for the turns)
				npc.armouryUnreachable = false;
				npc.armouryCooldownUntil = -1;
			}
			finish();
		}
	}

	/* the free spot beside the block nearest to the NPC (air for feet and head, something solid below), or the block itself */
	private int searches() {
		return npc.getNavigation() instanceof net.shadowmage.ancientwarfare.npc.ai.NpcNavigator navigator ? navigator.pathsCalculated : -1;
	}

	private BlockPos besideBlock(BlockPos block) {
		Level level = npc.level();
		BlockPos best = block;
		double bestSq = Double.MAX_VALUE;
		for (net.minecraft.core.Direction d : net.minecraft.core.Direction.Plane.HORIZONTAL) {
			for (int dy = -1; dy <= 0; dy++) {
				BlockPos feet = block.relative(d).above(dy);
				if (level.getBlockState(feet).getCollisionShape(level, feet).isEmpty() && level.getBlockState(feet.above()).getCollisionShape(level, feet.above()).isEmpty()
						&& !level.getBlockState(feet.below()).getCollisionShape(level, feet.below()).isEmpty()) {
					double sq = npc.distanceToSqr(feet.getBottomCenter());
					if (sq < bestSq) {
						bestSq = sq;
						best = feet;
					}
				}
			}
		}
		return best;
	}

	/* at the armoury: the best stored item for each empty slot, chosen again now (another NPC may have taken one) */
	private void arrive(BlockPos pos) {
		npc.armouryUnreachable = false;
		if (!(npc.level().getBlockEntity(pos) instanceof TileArmoury armoury) || armoury.warehouse().isEmpty() || !ArmouryRules.serves(armoury, npc)) {
			npc.armouryCooldownUntil = npc.level().getGameTime() + LACKS_COOLDOWN;
			npc.stockWaitStamp = NpcPlayerOwned.NO_STOCK_WAIT;
			return;
		}
		TileWarehouseBase warehouse = armoury.warehouse().get();
		String c = ArmouryRules.rowClass(npc);
		List<EquipmentSlot> needed = ArmouryRules.neededSlots(armoury.getSettings(), npc);
		int skip = ArmouryRules.skipWornAt(npc);
		for (EquipmentSlot slot : needed) {
			ItemStack best = ArmouryRules.best(armoury, warehouse, c, npc.getNpcType(), slot, skip);
			if (best != null) {
				ItemStack taken = warehouse.takeOne(best);
				if (!taken.isEmpty()) {
					npc.setItemSlot(slot, taken);
				}
			}
		}
		ArmouryRules.fillArrows(armoury, warehouse, npc);
		//a quiver the stock could not fill to half is a lack like an unfilled slot (it does not block an upgrade)
		boolean lacks = !ArmouryRules.neededSlots(armoury.getSettings(), npc).isEmpty() || ArmouryRules.quiverLow(npc);
		if (lacks) {
			waitForStock(npc, npc.level().getGameTime());
		} else {
			npc.armouryCooldownUntil = -1;
		}
	}

	/*
	 * at a drop-off armoury: each worn item that still has a replacement waiting goes into its warehouse; a rest that does
	 * not fit stays in the slot, and then the NPC waits LACKS_COOLDOWN before it walks again
	 */
	private void leaveWorn(BlockPos pos) {
		npc.armouryUnreachable = false;
		if (!(npc.level().getBlockEntity(pos) instanceof TileArmoury armoury) || armoury.warehouse().isEmpty()) {
			npc.armouryCooldownUntil = npc.level().getGameTime() + LACKS_COOLDOWN;
			npc.stockWaitStamp = NpcPlayerOwned.NO_STOCK_WAIT;
			return;
		}
		TileWarehouseBase warehouse = armoury.warehouse().get();
		boolean kept = false;
		for (EquipmentSlot slot : ArmouryRules.wornSlotsFor(armoury, npc)) {
			ItemStack rest = warehouse.tryAdd(npc.getItemBySlot(slot).copy());
			npc.setItemSlot(slot, rest);
			kept |= !rest.isEmpty();
		}
		npc.armouryCooldownUntil = kept ? npc.level().getGameTime() + LACKS_COOLDOWN : -1;
		npc.stockWaitStamp = NpcPlayerOwned.NO_STOCK_WAIT;
	}

	private void finish() {
		answerTurn(npc.level().getGameTime(), false, false);
		followTrip = false;
		dropOff = false;
		upgrade = false;
		target = null;
		walkTo = null;
		running = false;
		if (returnTo != null && npc.distanceToSqr(returnTo.getBottomCenter()) > BACK * BACK) {
			//the walk back is part of the trip: same goal, same give-up time
			returning = true;
			running = true;
			ticks = 0;
		} else {
			returnTo = null;
		}
	}

	/* back at returnTo, or out of time: the trip is over */
	private void walkBack() {
		ticks++;
		double distSq = npc.distanceToSqr(returnTo.getBottomCenter());
		if (distSq <= BACK * BACK || ticks >= GIVE_UP_TICKS) {
			returning = false;
			returnTo = null;
			running = false;
			npc.getNavigation().stop();
			return;
		}
		moveToPosition(returnTo, distSq);
	}

	@Override
	public void stop() {
		answerTurn(npc.level().getGameTime(), false, false);
		active = false;
		running = false;
		returning = false;
		returnTo = null;
		followTrip = false;
		target = null;
		walkTo = null;
		moveRetryDelay = 0;
		npc.removeAITask(TASK_MOVE);
	}
}
