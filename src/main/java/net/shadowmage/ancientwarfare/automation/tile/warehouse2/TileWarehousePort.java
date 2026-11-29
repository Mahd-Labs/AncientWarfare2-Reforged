package net.shadowmage.ancientwarfare.automation.tile.warehouse2;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.items.IItemHandler;
import net.shadowmage.ancientwarfare.automation.init.AWAutomationBlocks;
import net.shadowmage.ancientwarfare.core.interfaces.IInteractableTile;
import net.shadowmage.ancientwarfare.core.inventory.ItemHashEntry;
import net.shadowmage.ancientwarfare.core.network.NetworkHandler;
import net.shadowmage.ancientwarfare.automation.tile.ISidedItemHandlerTile;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/*
 * The warehouse port: other mods' pipes and hoppers put items into the warehouse (In), take them out (Out) or both,
 * through one item handler on every side. Free both ways: no worker energy.
 * Out: a view of 54 slots, one stack per kind; a kind that does not stack (swords, tools, armour) takes one slot per item,
 * up to 9. The view is a slot table rebuilt lazily, at most once a tick, after the warehouse changed; within a tick a
 * slot never changes its kind, and a kind keeps its slots while it stays shown (pipe mods record slot indexes and loop
 * on one slot); when its count falls, a kind frees its last slots. In: one input slot, always empty, that takes what passes the
 * filter. A recursion guard stops a call on this port made from inside another call on it (ports joined by pipes).
 */
public class TileWarehousePort extends TileControlled implements ISidedItemHandlerTile, IInteractableTile {
	public static final int VIEW_SLOTS = 54;
	/* view slots one unstackable kind may take, one item each */
	public static final int MAX_SLOTS_PER_KIND = 9;
	protected static final String SETTINGS_TAG = "settings";

	private final PortSettings settings = new PortSettings();
	/* slot -> kind (null: an empty view slot) */
	private final ItemHashEntry[] view = new ItemHashEntry[VIEW_SLOTS];
	private boolean viewDirty = true;
	private long lastRebuild = Long.MIN_VALUE;
	/* GameTests: how often the view was rebuilt */
	public int rebuildsForTests;
	private boolean busy;
	/* GameTests: runs inside this port's insert and extract (a pipe that calls back into the port) */
	@Nullable
	public static java.util.function.Consumer<TileWarehousePort> nestedCallForTests;
	private final PortHandler handler = new PortHandler();

	public TileWarehousePort(BlockPos pos, BlockState state) {
		super(AWAutomationBlocks.WAREHOUSE_PORT_TILE.get(), pos, state);
	}

	/* a block built on the port (the network link): its own tile type */
	protected TileWarehousePort(net.minecraft.world.level.block.entity.BlockEntityType<?> type, BlockPos pos, BlockState state) {
		super(type, pos, state);
	}

	/* the recursion guard: true while a call on this port runs (a nested call is refused) */
	protected boolean isBusy() {
		return busy;
	}

	protected void setBusy(boolean busy) {
		this.busy = busy;
	}

	public PortSettings getSettings() {
		return settings;
	}

	/*
	 * may this player change the port: the linked warehouse's owner or team (one port set to In makes every interface of
	 * the warehouse strict). Unlinked: nobody (it does nothing until it is linked).
	 */
	public boolean mayChange(Player player) {
		return getController().map(w -> w.getOwner() != null && w.getOwner() != net.shadowmage.ancientwarfare.core.owner.Owner.EMPTY
				&& w.getOwner().playerHasCommandPermissions(player.level(), player.getUUID(), player.getName().getString())).orElse(false);
	}

	public void onSettingsChanged() {
		showMode();
		viewDirty = true;
		setChanged();
		getController().ifPresent(TileWarehouseBase::onPortsChanged);
	}

	/* the warehouse changed: rebuild at the next handler call in a later tick */
	void markViewDirty() {
		viewDirty = true;
	}

	@Override
	protected void onControllerChanged() {
		viewDirty = true;
	}

	/*
	 * The block shows the mode (BlockWarehousePort.MODE). At its first server tick a port loaded from a save sets the block
	 * to its saved mode (a port placed before the block had the property loads with the block's default); a new port whose
	 * setting is still the new-port default (Out) takes the mode its block was placed with, else the block shows the
	 * setting. After that every settings change sets it (onSettingsChanged).
	 */
	private boolean loadedFromSave;
	private boolean modeShown;

	public void showMode() {
		if (level == null || level.isClientSide) {
			return;
		}
		BlockState state = getBlockState();
		if (state.hasProperty(net.shadowmage.ancientwarfare.automation.block.BlockWarehousePort.MODE)
				&& state.getValue(net.shadowmage.ancientwarfare.automation.block.BlockWarehousePort.MODE) != settings.mode) {
			level.setBlock(worldPosition, state.setValue(net.shadowmage.ancientwarfare.automation.block.BlockWarehousePort.MODE, settings.mode), 3);
		}
	}

	@Override
	protected void updateTile() {
		//the view is rebuilt when a handler call needs it; only the block's mode is set here, once
		if (!modeShown && level != null && !level.isClientSide) {
			modeShown = true;
			BlockState state = getBlockState();
			//a new port still at the new-port default, on a block placed with another mode (a structure, a command): it takes the block's
			if (!loadedFromSave && settings.mode == PortSettings.NEW_PORT_MODE && state.hasProperty(net.shadowmage.ancientwarfare.automation.block.BlockWarehousePort.MODE)
					&& state.getValue(net.shadowmage.ancientwarfare.automation.block.BlockWarehousePort.MODE) != settings.mode) {
				settings.mode = state.getValue(net.shadowmage.ancientwarfare.automation.block.BlockWarehousePort.MODE);
				//the view, the save mark and the interfaces' strict state follow the new mode
				onSettingsChanged();
			} else {
				showMode();
			}
		}
	}

	@Override
	public boolean onBlockClicked(Player player, @Nullable InteractionHand hand) {
		if (!player.level().isClientSide) {
			NetworkHandler.INSTANCE.openGui(player, NetworkHandler.GUI_WAREHOUSE_PORT, worldPosition);
		}
		return true;
	}

	/*
	 * the view as it is in this tick: only the first handler call of a tick may rebuild it (when the warehouse changed
	 * since), so a slot keeps its kind for the rest of the tick whatever the calls take
	 */
	private void freshView() {
		long now = level == null ? 0 : level.getGameTime();
		if (now == lastRebuild) {
			return;
		}
		lastRebuild = now;
		if (!viewDirty) {
			return;
		}
		viewDirty = false;
		rebuildsForTests++;
		Optional<TileWarehouseBase> warehouse = getController();
		if (warehouse.isEmpty()) {
			java.util.Arrays.fill(view, null);
			return;
		}
		Map<ItemHashEntry, Integer> stored = warehouse.get().storedKinds();
		//a kind still stocked and still passing keeps its slots, as many as it still wants (the first ones); the rest free
		Map<ItemHashEntry, Integer> kept = new java.util.HashMap<>();
		for (int i = 0; i < VIEW_SLOTS; i++) {
			ItemHashEntry kind = view[i];
			if (kind == null) {
				continue;
			}
			int count = stored.getOrDefault(kind, 0);
			int has = kept.getOrDefault(kind, 0);
			if (count > 0 && has < slotsWanted(kind, count) && settings.passes(kind.getItemStack())) {
				kept.put(kind, has + 1);
			} else {
				view[i] = null;
			}
		}
		//free slots: first the shown kinds that want more slots, then the kinds not shown yet; each by count, most first
		//(ties by registry id), all of a kind's slots together
		List<Map.Entry<ItemHashEntry, Integer>> rest = new ArrayList<>();
		for (Map.Entry<ItemHashEntry, Integer> e : stored.entrySet()) {
			ItemHashEntry kind = e.getKey();
			if (e.getValue() > 0 && kept.getOrDefault(kind, 0) < slotsWanted(kind, e.getValue()) && settings.passes(kind.getItemStack())) {
				rest.add(e);
			}
		}
		rest.sort(Comparator.<Map.Entry<ItemHashEntry, Integer>, Boolean>comparing(e -> !kept.containsKey(e.getKey()))
				.thenComparing(Comparator.<Map.Entry<ItemHashEntry, Integer>>comparingInt(Map.Entry::getValue).reversed())
				.thenComparing(e -> BuiltInRegistries.ITEM.getKey(e.getKey().getItemStack().getItem()).toString()));
		int free = 0;
		for (Map.Entry<ItemHashEntry, Integer> e : rest) {
			int more = slotsWanted(e.getKey(), e.getValue()) - kept.getOrDefault(e.getKey(), 0);
			for (; more > 0; more--) {
				while (free < VIEW_SLOTS && view[free] != null) {
					free++;
				}
				if (free >= VIEW_SLOTS) {
					return;
				}
				view[free] = e.getKey();
			}
		}
	}

	/* slots a kind wants: one for a kind that stacks; one per item, up to MAX_SLOTS_PER_KIND, for one that does not */
	private static int slotsWanted(ItemHashEntry kind, int count) {
		return kind.getItemStack().getMaxStackSize() > 1 ? 1 : Math.min(count, MAX_SLOTS_PER_KIND);
	}

	/* the slot's place among its kind's slots (0 for the first): an unstackable kind's slot j shows an item while more than j are stored */
	private int ordinalInKind(int slot) {
		int ordinal = 0;
		for (int i = 0; i < slot; i++) {
			if (view[i] != null && view[i].equals(view[slot])) {
				ordinal++;
			}
		}
		return ordinal;
	}

	/* what one view slot offers now: up to a stack, or for an unstackable kind's slot one item while enough are stored */
	private int offered(int slot, ItemHashEntry kind, TileWarehouseBase warehouse) {
		int count = warehouse.countOf(kind);
		int max = kind.getItemStack().getMaxStackSize();
		if (max > 1) {
			return Math.min(count, max);
		}
		return count > ordinalInKind(slot) ? 1 : 0;
	}

	/* shown kinds and all kinds that pass (the screen's idle line) */
	public int[] shownAndTotal() {
		freshView();
		Set<ItemHashEntry> kinds = new HashSet<>();
		for (ItemHashEntry kind : view) {
			if (kind != null) {
				kinds.add(kind);
			}
		}
		int shown = kinds.size();
		int total = 0;
		Optional<TileWarehouseBase> warehouse = getController();
		if (warehouse.isPresent()) {
			for (Map.Entry<ItemHashEntry, Integer> e : warehouse.get().storedKinds().entrySet()) {
				if (e.getValue() > 0 && settings.passes(e.getKey().getItemStack())) {
					total++;
				}
			}
		}
		return new int[] {shown, total};
	}

	@Nullable
	@Override
	public IItemHandler getItemHandler(@Nullable Direction facing) {
		return handler;
	}

	public IItemHandler handler() {
		return handler;
	}

	/* the slots by mode: In: the input slot; Out: the view; Both: the view, then the input slot */
	private class PortHandler implements IItemHandler {
		private boolean viewMode() {
			return settings.mode != PortSettings.Mode.IN;
		}

		private int inputSlot() {
			return switch (settings.mode) {
				case IN -> 0;
				case OUT -> -1;
				case BOTH -> VIEW_SLOTS;
			};
		}

		private boolean isView(int slot) {
			return viewMode() && slot >= 0 && slot < VIEW_SLOTS;
		}

		@Override
		public int getSlots() {
			return switch (settings.mode) {
				case IN -> 1;
				case OUT -> VIEW_SLOTS;
				case BOTH -> VIEW_SLOTS + 1;
			};
		}

		@Override
		public ItemStack getStackInSlot(int slot) {
			if (!isView(slot)) {
				return ItemStack.EMPTY;
			}
			freshView();
			ItemHashEntry kind = view[slot];
			Optional<TileWarehouseBase> warehouse = getController();
			if (kind == null || warehouse.isEmpty()) {
				return ItemStack.EMPTY;
			}
			int count = offered(slot, kind, warehouse.get());
			return count <= 0 ? ItemStack.EMPTY : kind.getItemStack().copyWithCount(count);
		}

		@Override
		public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
			if (stack.isEmpty() || slot != inputSlot() || busy || !settings.passes(stack)) {
				return stack;
			}
			Optional<TileWarehouseBase> warehouse = getController();
			if (warehouse.isEmpty()) {
				return stack;
			}
			busy = true;
			try {
				if (nestedCallForTests != null) {
					nestedCallForTests.accept(TileWarehousePort.this);
				}
				if (simulate) {
					int taken = warehouse.get().simulateAdd(stack);
					return taken >= stack.getCount() ? ItemStack.EMPTY : stack.copyWithCount(stack.getCount() - taken);
				}
				return warehouse.get().tryAdd(stack.copy());
			}
			finally {
				busy = false;
			}
		}

		@Override
		public ItemStack extractItem(int slot, int amount, boolean simulate) {
			if (amount <= 0 || !isView(slot) || busy) {
				return ItemStack.EMPTY;
			}
			freshView();
			ItemHashEntry kind = view[slot];
			Optional<TileWarehouseBase> warehouse = getController();
			if (kind == null || warehouse.isEmpty()) {
				return ItemStack.EMPTY;
			}
			ItemStack layout = kind.getItemStack();
			int count = Math.min(amount, offered(slot, kind, warehouse.get()));
			if (count <= 0) {
				return ItemStack.EMPTY;
			}
			if (!simulate) {
				busy = true;
				try {
					//what the storage blocks really gave, not what the count said
					count = warehouse.get().decreaseCountOf(layout, count);
				}
				finally {
					busy = false;
				}
			}
			return count <= 0 ? ItemStack.EMPTY : layout.copyWithCount(count);
		}

		@Override
		public int getSlotLimit(int slot) {
			if (isView(slot)) {
				freshView();
				ItemHashEntry kind = view[slot];
				return kind == null ? 64 : kind.getItemStack().getMaxStackSize();
			}
			return 64;
		}

		@Override
		public boolean isItemValid(int slot, ItemStack stack) {
			return slot == inputSlot() && settings.passes(stack);
		}
	}

	@Override
	public void readFromNBT(CompoundTag tag) {
		super.readFromNBT(tag);
		settings.load(tag.getCompound(SETTINGS_TAG));
		loadedFromSave = true;
		viewDirty = true;
	}

	@Override
	public void writeToNBT(CompoundTag tag) {
		super.writeToNBT(tag);
		tag.put(SETTINGS_TAG, settings.save());
	}
}
