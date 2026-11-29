package net.shadowmage.ancientwarfare.automation.armoury;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.shadowmage.ancientwarfare.automation.init.AWAutomationBlocks;
import net.shadowmage.ancientwarfare.automation.tile.warehouse2.TileControlled;
import net.shadowmage.ancientwarfare.automation.tile.warehouse2.TileWarehouseBase;
import net.shadowmage.ancientwarfare.core.interfaces.IInteractableTile;
import net.shadowmage.ancientwarfare.core.network.NetworkHandler;
import net.shadowmage.ancientwarfare.core.owner.IOwnable;
import net.shadowmage.ancientwarfare.core.owner.Owner;

import javax.annotation.Nullable;
import java.util.Collections;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.WeakHashMap;

/*
 * The armoury: a warehouse block. Linked to a warehouse (placed in its work area), it hands gear from the warehouse to
 * its owner's NPCs in range, who walk to it and take what their empty slots need (NpcAIPlayerOwnedFetchGear). Taking is
 * free: no worker energy.
 */
public class TileArmoury extends TileControlled implements IOwnable, IInteractableTile {
	private static final String SETTINGS_TAG = "settings";
	/* the loaded armouries of each level (server): the fetch goal reads this instead of scanning blocks */
	private static final Map<Level, Set<BlockPos>> LOADED = new WeakHashMap<>();

	private Owner owner = Owner.EMPTY;
	private final ArmourySettings settings = new ArmourySettings();

	public TileArmoury(BlockPos pos, BlockState state) {
		super(AWAutomationBlocks.ARMOURY_TILE.get(), pos, state);
	}

	/* the positions of the loaded armouries of a level (positions only: check the block entity there) */
	public static synchronized Set<BlockPos> loadedIn(Level level) {
		Set<BlockPos> set = LOADED.get(level);
		return set == null ? Collections.emptySet() : Set.copyOf(set);
	}

	private static synchronized void register(Level level, BlockPos pos, boolean add) {
		if (add) {
			LOADED.computeIfAbsent(level, l -> new HashSet<>()).add(pos.immutable());
		} else {
			Set<BlockPos> set = LOADED.get(level);
			if (set != null) {
				set.remove(pos);
			}
		}
	}

	@Override
	public void onLoad() {
		super.onLoad();
		if (level != null && !level.isClientSide) {
			register(level, worldPosition, true);
			placedOrLinkedAt = level.getGameTime();
		}
	}

	@Override
	protected void onTileRemoved() {
		if (level != null && !level.isClientSide) {
			register(level, worldPosition, false);
		}
	}

	public ArmourySettings getSettings() {
		return settings;
	}

	/*
	 * The best item per (class, NPC type, slot, loop guard), shared by every NPC that asks in one game tick. It lives for
	 * that tick only (the settings' fields are written in many places, so no settings counter could be trusted), and is
	 * started afresh at once when the warehouse's gear list changes (a take that empties a kind, a new kind) or another
	 * warehouse is asked. It holds the warehouse's own stacks: read only, as ArmouryRules.best returns them.
	 */
	private record BestKey(String npcClass, String npcType, net.minecraft.world.entity.EquipmentSlot slot, int skipWornAt) {}

	private final Map<BestKey, Optional<net.minecraft.world.item.ItemStack>> bestTable = new java.util.HashMap<>();
	private long bestTableTick = -1;
	private int bestTableGearVersion;
	@Nullable
	private TileWarehouseBase bestTableWarehouse;
	/* GameTests and the lag scene: walks done for the table (a table hit does none) */
	public int bestWalks;

	/* the table starts afresh at the next ask (a settings change that must be seen in the same tick) */
	public void forgetBest() {
		bestTableTick = -1;
	}

	@Nullable
	public net.minecraft.world.item.ItemStack best(TileWarehouseBase warehouse, String c, String npcType, net.minecraft.world.entity.EquipmentSlot slot, int skipWornAt) {
		if (level == null) {
			return ArmouryRules.best(settings, warehouse, c, npcType, slot, skipWornAt);
		}
		freshTable(warehouse);
		return bestTable.computeIfAbsent(new BestKey(c, npcType, slot, skipWornAt), k -> {
			bestWalks++;
			return Optional.ofNullable(ArmouryRules.best(settings, warehouse, c, npcType, slot, skipWornAt));
		}).orElse(null);
	}

	/* the table (and the special arrow) start afresh in another tick, for another warehouse, or when its gear list changed */
	private void freshTable(TileWarehouseBase warehouse) {
		long now = level.getGameTime();
		if (now != bestTableTick || warehouse != bestTableWarehouse || warehouse.gearVersion() != bestTableGearVersion) {
			bestTable.clear();
			specialArrow = null;
			bestTableTick = now;
			bestTableWarehouse = warehouse;
			bestTableGearVersion = warehouse.gearVersion();
		}
	}

	/* the special arrow kind an archer takes here (ArmouryRules.specialArrow), shared like the table; null: not asked yet */
	@Nullable
	private Optional<net.minecraft.world.item.ItemStack> specialArrow;

	@Nullable
	public net.minecraft.world.item.ItemStack specialArrow(TileWarehouseBase warehouse) {
		if (level == null) {
			return ArmouryRules.specialArrow(settings, warehouse);
		}
		freshTable(warehouse);
		if (specialArrow == null) {
			bestWalks++;
			specialArrow = Optional.ofNullable(ArmouryRules.specialArrow(settings, warehouse));
		}
		return specialArrow.orElse(null);
	}

	/*
	 * Not saved: NPCs that could not reach this armoury from one 16 x 16 column take turns, per column (ChunkPos key): one
	 * tries, the others wait for its answer and take it (NpcAIPlayerOwnedFetchGear.takeTurn).
	 */
	public static final class Turn {
		@Nullable
		public java.util.UUID trier;
		/* the trier's trip runs at most until then */
		public long busyUntil = -1;
		/* when the last trier answered (-1: none yet), whether it got there, and until when it waits if not */
		public long answeredAt = -1;
		public boolean reached;
		public long failedUntil = -1;
	}

	private final Map<Long, Turn> turns = new java.util.HashMap<>();

	public Turn turn(long column) {
		return turns.computeIfAbsent(column, k -> new Turn());
	}

	/* not saved: when this armoury was placed or loaded, or its link came or went (NPCs marked "can't reach" try again) */
	private long placedOrLinkedAt = -1;
	private boolean wasLinked;

	public long placedOrLinkedAt() {
		return placedOrLinkedAt;
	}

	/* not saved: when Upgrades was last switched on (-1: not since loading); NPCs that looked before then look again soon */
	private long upgradesOnAt = -1;

	public long upgradesSwitchedOnAt() {
		return upgradesOnAt;
	}

	public void upgradesSwitchedOn() {
		upgradesOnAt = level == null ? -1 : level.getGameTime();
	}

	/*
	 * the linked warehouse, or empty: an unlinked armoury serves nobody. A warehouse counts only when the armoury's owner
	 * may command the warehouse's owner (the same player or team): another player's armoury placed in your warehouse's
	 * area must not hand your gear to their NPCs.
	 */
	public Optional<TileWarehouseBase> warehouse() {
		return getController().filter(this::mayUse);
	}

	private boolean mayUse(TileWarehouseBase warehouse) {
		Owner warehouseOwner = warehouse.getOwner();
		return owner != Owner.EMPTY && warehouseOwner != null && warehouseOwner != Owner.EMPTY
				&& warehouseOwner.playerHasCommandPermissions(level, owner.getUUID(), owner.getName());
	}

	public boolean isLinked() {
		return warehouse().isPresent();
	}

	@Override
	protected void updateTile() {
		if (level != null && !level.isClientSide && level.getGameTime() % 100 == 0) {
			register(level, worldPosition, true); //back in the set after a chunk unload and reload of this block
			boolean linked = isLinked();
			if (linked != wasLinked) {
				wasLinked = linked;
				placedOrLinkedAt = level.getGameTime();
			}
		}
	}

	@Override
	public boolean onBlockClicked(Player player, @Nullable InteractionHand hand) {
		if (!player.level().isClientSide && isOwner(player)) {
			NetworkHandler.INSTANCE.openGui(player, NetworkHandler.GUI_ARMOURY, worldPosition);
		}
		return true;
	}

	@Override
	public boolean isOwner(Player player) {
		return owner.isOwnerOrSameTeamOrFriend(player);
	}

	/* may this player change the armoury (owner or team, as worksites) */
	public boolean mayCommand(Player player) {
		return owner != Owner.EMPTY && owner.playerHasCommandPermissions(player.level(), player.getUUID(), player.getName().getString());
	}

	@Override
	public void setOwner(Player player) {
		owner = new Owner(player);
	}

	@Override
	public void setOwner(Owner owner) {
		this.owner = owner;
	}

	@Override
	public Owner getOwner() {
		return owner;
	}

	@Override
	public void readFromNBT(CompoundTag tag) {
		super.readFromNBT(tag);
		owner = Owner.deserializeFromNBT(tag);
		settings.load(tag.getCompound(SETTINGS_TAG));
		forgetBest();
	}

	@Override
	public void writeToNBT(CompoundTag tag) {
		super.writeToNBT(tag);
		owner.serializeToNBT(tag);
		tag.put(SETTINGS_TAG, settings.save());
	}
}
