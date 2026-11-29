package net.shadowmage.ancientwarfare.automation.tile.warehouse2;

import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.entity.BlockEntityType;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.LongTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.items.IItemHandler;
import net.shadowmage.ancientwarfare.automation.container.ContainerWarehouseControl;
import net.shadowmage.ancientwarfare.automation.container.ContainerWarehouseCraftingStation;
import net.shadowmage.ancientwarfare.automation.tile.warehouse2.TileWarehouseInterface.InterfaceEmptyRequest;
import net.shadowmage.ancientwarfare.automation.tile.warehouse2.TileWarehouseInterface.InterfaceFillRequest;
import net.shadowmage.ancientwarfare.automation.tile.worksite.IWorksiteAction;
import net.shadowmage.ancientwarfare.automation.tile.worksite.TileWorksiteBounded;
import net.shadowmage.ancientwarfare.core.inventory.ItemQuantityMap;
import net.shadowmage.ancientwarfare.core.network.NetworkHandler;
import net.shadowmage.ancientwarfare.core.util.BlockTools;
import net.shadowmage.ancientwarfare.core.util.InventoryTools;
import net.shadowmage.ancientwarfare.core.util.NBTHelper;
import net.shadowmage.ancientwarfare.core.util.WorldTools;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

public abstract class TileWarehouseBase extends TileWorksiteBounded implements IControllerTile {

	private boolean init;
	private boolean shouldRecount;

	private final Set<TileWarehouseStockViewer> stockViewers = new HashSet<>();
	private Set<BlockPos> stockLinkerPositions = new HashSet<>();
	private final Set<TileWarehouseInterface> interfaceTiles = new HashSet<>();
	private final Set<IWarehouseStorageTile> storageTiles = new HashSet<>();

	/*
	 * Interfaces that need filling, AND there are items available to fill.
	 * Anytime storage block inventories are updated, this list needs to be rechecked
	 * to make sure items are still available
	 */
	private final Set<TileWarehouseInterface> interfacesToFill = new HashSet<>();

	/*
	 * Interfaces that have an excess of items or non-matching items will be in this set
	 */
	private final Set<TileWarehouseInterface> interfacesToEmpty = new HashSet<>();

	protected WarehouseStorageMap storageMap = new WarehouseStorageMap();
	protected final ItemQuantityMap cachedItemMap = new ItemQuantityMap();

	/*
	 * The stored kinds that are gear (ArmouryRules.isGear), kept by the cache's listener: an armoury walks these instead of
	 * every stored kind. No counts here (a kind in the cache has its count there); gearVersion moves exactly when this set
	 * changes.
	 */
	private final java.util.Map<net.shadowmage.ancientwarfare.core.inventory.ItemHashEntry, ItemStack> gearKinds = new java.util.HashMap<>();
	private final java.util.Map<net.shadowmage.ancientwarfare.core.inventory.ItemHashEntry, ItemStack> gearKindsView = java.util.Collections.unmodifiableMap(gearKinds);
	private int gearVersion;

	{
		cachedItemMap.setKindListener(new ItemQuantityMap.KindListener() {
			@Override
			public void kindAdded(net.shadowmage.ancientwarfare.core.inventory.ItemHashEntry kind) {
				ItemStack stack = kind.getItemStack();
				if (net.shadowmage.ancientwarfare.automation.armoury.ArmouryRules.isGear(stack)) {
					gearKinds.put(kind, stack);
					gearVersion++;
				}
			}

			@Override
			public void kindRemoved(net.shadowmage.ancientwarfare.core.inventory.ItemHashEntry kind) {
				if (gearKinds.remove(kind) != null) {
					gearVersion++;
				}
			}

			@Override
			public void cleared() {
				if (!gearKinds.isEmpty()) {
					gearKinds.clear();
					gearVersion++;
				}
			}
		});
	}

	private final Set<ContainerWarehouseControl> viewers = new HashSet<>();
	private final Set<ContainerWarehouseCraftingStation> craftingViewers = new HashSet<>();

	public TileWarehouseBase(BlockEntityType<?> type, BlockPos pos, BlockState state) {
		super(type, pos, state);

	}

	/*
	 * SERVER ONLY
	 *
	 * @return max allowed storage by item quantity
	 */
	public int getMaxStorage() {
		int max = 0;
		for (IWarehouseStorageTile t : storageTiles) {
			max += t.getStorageAdditionSize();
		}
		return max;
	}

	@Override
	public void onBoundsAdjusted() {
		BlockPos max = getWorkBoundsMax();
		setWorkBoundsMax(max.above(getWorkBoundsMin().getY() + getBoundsMaxHeight() - max.getY()));
		this.interfacesToEmpty.clear();
		this.interfacesToFill.clear();
		for (TileWarehouseInterface i : interfaceTiles) {
			i.setController(null);
		}
		this.interfaceTiles.clear();
		for (TileWarehouseStockViewer i : stockViewers) {
			i.setController(null);
		}
		this.stockViewers.clear();
		for (IWarehouseStorageTile i : storageTiles) {
			if (i instanceof IControlledTile)
				((IControlledTile) i).setController(null);
		}
		this.storageTiles.clear();

		storageMap = new WarehouseStorageMap();
		cachedItemMap.clear();

		scanForInitialTiles();

		WarehouseDebugger.reinitializeItemCounts(level, worldPosition);
	}

	@Override
	public boolean userAdjustableBlocks() {
		return false;
	}

	@Override
	public int getBoundsMaxHeight() {
		return 3;
	}

	public abstract void handleSlotClick(Player player, ItemStack filter, boolean shiftClick, boolean rightClick);

	public void changeCachedQuantity(ItemStack filter, int change) {
		if (change > 0) {
			cachedItemMap.addCount(filter, change);
		} else {
			cachedItemMap.decreaseCount(filter, -change);
		}
		updateViewers();

		WarehouseDebugger.changeItemQuantity(level, worldPosition, filter, change);
	}

	private boolean tryEmptyInterfaces() {
		List<TileWarehouseInterface> toEmpty = new ArrayList<>(interfacesToEmpty);
		for (TileWarehouseInterface tile : toEmpty) {
			if (tryEmptyTile(tile)) {
				tile.recalcRequests();
				return true;
			}
		}
		return false;
	}

	private boolean tryEmptyTile(TileWarehouseInterface tile) {
		List<InterfaceEmptyRequest> reqs = tile.getEmptyRequests();
		for (InterfaceEmptyRequest req : reqs) {
			if (tryRemoveFromRequest(tile, req)) {
				return true;
			}
		}
		return false;
	}

	private boolean tryRemoveFromRequest(TileWarehouseInterface tile, InterfaceEmptyRequest request) {
		IItemHandler inventory = tile.getItemHandler(null);
		ItemStack stack = inventory.getStackInSlot(request.slotNum);
		if (stack.isEmpty()) {
			return false;
		}
		int moved;
		int toMove = request.count;
		int stackMove;
		List<IWarehouseStorageTile> potentialStorage = storageMap.getDestinations(stack);
		for (IWarehouseStorageTile dest : potentialStorage) {
			stackMove = toMove > stack.getCount() ? stack.getCount() : toMove;
			moved = dest.insertItem(stack, stackMove);
			if (moved > 0) {
				ItemStack filter = stack.copy();
				filter.setCount(1);
				changeCachedQuantity(filter, moved);
			}

			toMove -= moved;
			if (!inventory.extractItem(request.slotNum, moved, false).isEmpty()) {
				return true;
			}
			if (toMove <= 0) {
				break;
			}
		}
		return false;
	}

	private boolean tryFillInterfaces() {
		List<TileWarehouseInterface> toFill = new ArrayList<>(interfacesToFill);
		for (TileWarehouseInterface tile : toFill) {
			if (tryFillTile(tile)) {
				tile.recalcRequests();
				return true;
			}
		}
		return false;
	}

	private boolean tryFillTile(TileWarehouseInterface tile) {
		List<InterfaceFillRequest> reqs = tile.getFillRequests();
		for (InterfaceFillRequest req : reqs) {
			if (tryFillFromRequest(tile, req)) {
				return true;
			}
		}
		return false;
	}

	private boolean tryFillFromRequest(TileWarehouseInterface tile, InterfaceFillRequest request) {
		List<IWarehouseStorageTile> potentialStorage = storageMap.getDestinations();
		IItemHandler inventory = tile.getItemHandler(null);
		int remainingToTake = request.requestAmount;
		for (IWarehouseStorageTile source : potentialStorage) {
			int found = source.getQuantityStored(request.requestedItem);
			if (found > 0) {
				ItemStack stack = request.requestedItem.copy();
				int countToTake = Math.min(Math.min(stack.getMaxStackSize(), found), remainingToTake);

				stack.setCount(countToTake);
				stack = InventoryTools.mergeItemStack(inventory, stack);
				if (stack.isEmpty() || stack.getCount() != countToTake) {
					int moved = stack.isEmpty() ? countToTake : countToTake - stack.getCount();
					source.extractItem(request.requestedItem, moved);
					cachedItemMap.decreaseCount(request.requestedItem, moved);
					updateViewers();
					remainingToTake -= moved;
					if (remainingToTake <= 0) {
						return true;
					}
				}
			}
		}
		return remainingToTake != request.requestAmount;
	}

	public final void getItems(ItemQuantityMap map) {
		map.addAll(cachedItemMap);
	}

	public final void clearItemCache() {
		cachedItemMap.clear();
	}

	public final void addItemsToCache(ItemQuantityMap map) {
		cachedItemMap.addAll(map);
	}

	private static final IWorksiteAction EMPTY_ACTION = e -> WorksiteImplementation.getEnergyPerActivation(e) / 4D;
	private static final IWorksiteAction FILL_ACTION = e -> WorksiteImplementation.getEnergyPerActivation(e) / 4D;

	@Override
	protected Optional<IWorksiteAction> getNextAction() {
		if (!interfacesToEmpty.isEmpty()) {
			return Optional.of(EMPTY_ACTION);
		} else if (!interfacesToFill.isEmpty()) {
			return Optional.of(FILL_ACTION);
		}
		return Optional.empty();
	}

	@Override
	protected boolean processAction(IWorksiteAction action) {
		if (action == EMPTY_ACTION) {
			return tryEmptyInterfaces();
		} else if (action == FILL_ACTION) {
			return tryFillInterfaces();
		}
		return false;
	}

	@Override
	protected final void updateWorksite() {
		if (!init) {
			scanForInitialTiles();
		}
		if (shouldRecount) {
			shouldRecount = false;
			recountInventory();
		}
	}

	private void scanForInitialTiles() {
		BlockPos max = getWorkBoundsMax();
		BlockPos min = getWorkBoundsMin();
		List<BlockEntity> tiles = WorldTools.getTileEntitiesInArea(level, min.getX() - 1, min.getY(), min.getZ() - 1, max.getX() + 1, max.getY(), max.getZ() + 1);
		net.shadowmage.ancientwarfare.core.util.CostCounters.blockScan(worldPosition, tiles.size());
		for (BlockEntity te : tiles) {
			//a tile that still points at a controller that is gone (its chunk was unloaded while the tile's chunk stayed)
			//is taken over as well; 1.12 only took tiles without any controller and left those orphaned
			if (te instanceof IControlledTile && !((IControlledTile) te).getController().filter(c -> !c.isRemoved()).isPresent() && ((IControlledTile) te).isValidController(this)) {
				addControlledTile((IControlledTile) te);
			}
		}
		init = true;
	}

	private void recountInventory() {
		cachedItemMap.clear();
		net.shadowmage.ancientwarfare.core.util.CostCounters.blockScan(worldPosition, storageTiles.size());
		for (IWarehouseStorageTile tile : storageTiles) {
			tile.addItems(cachedItemMap);
		}
	}

	public final void addViewer(ContainerWarehouseControl viewer) {
		if (!(level != null) || level.isClientSide) {
			return;
		}
		viewers.add(viewer);
	}

	public final void addCraftingViewer(ContainerWarehouseCraftingStation viewer) {
		if (!(level != null) || level.isClientSide) {
			return;
		}
		craftingViewers.add(viewer);
	}

	public final void removeViewer(ContainerWarehouseControl viewer) {
		viewers.remove(viewer);
	}

	public final void removeCraftingViewer(ContainerWarehouseCraftingStation viewer) {
		craftingViewers.remove(viewer);
	}

	public final void updateViewers() {
		//the ports rebuild their view lazily, at most once a tick (pipes may be mid-loop on a slot now)
		for (TileWarehousePort port : portTiles) {
			port.markViewDirty();
		}
		for (ContainerWarehouseControl viewer : viewers) {
			viewer.onWarehouseInventoryUpdated();
		}
		for (TileWarehouseStockViewer viewer : stockViewers) {
			viewer.onWarehouseInventoryUpdated();
		}
		for (BlockPos linkerPos : stockLinkerPositions) {
			if (level.isLoaded(linkerPos)) {
				WorldTools.getTile(level, linkerPos, TileWarehouseStockLinker.class).ifPresent(TileWarehouseStockLinker::onWarehouseInventoryUpdated);
			}
		}
		for (ContainerWarehouseCraftingStation viewer : craftingViewers) {
			viewer.onWarehouseInventoryUpdated();
		}
	}

	/* GameTests: a stand-in storage block (one that gives less than it reports) */
	public void addStorageTileForTests(IWarehouseStorageTile tile) {
		addStorageTile(tile);
	}

	private void addStorageTile(IWarehouseStorageTile tile) {
		if (level.isClientSide) {
			return;
		}
		if (!storageTiles.contains(tile)) {
			if (tile instanceof IControlledTile) {
				((IControlledTile) tile).setController(this);
			}
			storageTiles.add(tile);
			storageMap.addStorageTile(tile);
			tile.addItems(cachedItemMap);
		}
	}

	private void removeStorageTile(IWarehouseStorageTile tile) {
		ItemQuantityMap iqm = new ItemQuantityMap();
		tile.addItems(iqm);
		this.cachedItemMap.removeAll(iqm);
		storageTiles.remove(tile);
		storageMap.removeStorageTile(tile);
		updateViewers();
	}

	private void addInterfaceTile(TileWarehouseInterface tile) {
		if (level.isClientSide) {
			return;
		}
		if (!interfaceTiles.contains(tile)) {
			interfaceTiles.add(tile);
			tile.setController(this);
			if (!tile.getEmptyRequests().isEmpty()) {
				interfacesToEmpty.add(tile);
			}
			if (!tile.getFillRequests().isEmpty()) {
				interfacesToFill.add(tile);
			}
		}
	}

	private void removeInterfaceTile(TileWarehouseInterface tile) {
		interfaceTiles.remove(tile);
		interfacesToFill.remove(tile);
		interfacesToEmpty.remove(tile);
	}

	public final void onIterfaceInventoryChanged(TileWarehouseInterface tile) {
		if (level.isClientSide) {
			return;
		}
		interfacesToFill.remove(tile);
		interfacesToEmpty.remove(tile);
		if (!tile.getEmptyRequests().isEmpty()) {
			interfacesToEmpty.add(tile);
		}
		if (!tile.getFillRequests().isEmpty()) {
			interfacesToFill.add(tile);
		}
	}

	public final void onStorageFilterChanged(IWarehouseStorageTile tile, List<WarehouseStorageFilter> oldFilters, List<WarehouseStorageFilter> newFilters) {
		if (level.isClientSide) {
			return;
		}
		storageMap.updateTileFilters(tile, oldFilters, newFilters);
	}

	private void addStockViewer(TileWarehouseStockViewer viewer) {
		if (level.isClientSide) {
			return;
		}
		stockViewers.add(viewer);
		viewer.setController(this);
		viewer.onWarehouseInventoryUpdated();
	}

	private void removeStockViewer(TileWarehouseStockViewer tile) {
		stockViewers.remove(tile);
	}

	private void addStockLinker(TileWarehouseStockLinker linker) {
		if (level.isClientSide) {
			return;
		}
		stockLinkerPositions.add(linker.getBlockPos());
		linker.setController(this);
		linker.onWarehouseInventoryUpdated();
	}

	/* ports: other mods' pipes and hoppers reach the store through them; they need nothing from the worker queue */
	private final Set<TileWarehousePort> portTiles = new HashSet<>();

	private void addPort(TileWarehousePort port) {
		if (level.isClientSide) {
			return;
		}
		portTiles.add(port);
		port.setController(this);
		onPortsChanged();
	}

	/* a port in IN or BOTH mode is linked: the interfaces then refuse items not on their lists */
	public boolean hasInPort() {
		for (TileWarehousePort port : portTiles) {
			if (!port.isRemoved() && port.getSettings().mode != PortSettings.Mode.OUT) {
				return true;
			}
		}
		return false;
	}

	/* a port was linked, unlinked or changed its mode: the interface screens show whether they are strict */
	public void onPortsChanged() {
		for (TileWarehouseInterface iface : interfaceTiles) {
			iface.onStrictChanged();
		}
	}

	/* armouries hand out from this warehouse; like the stock viewer they need nothing from the worker queue */
	private final Set<net.shadowmage.ancientwarfare.automation.armoury.TileArmoury> armouryTiles = new HashSet<>();

	private void addArmoury(net.shadowmage.ancientwarfare.automation.armoury.TileArmoury armoury) {
		if (level.isClientSide) {
			return;
		}
		armouryTiles.add(armoury);
		armoury.setController(this);
	}

	public Set<net.shadowmage.ancientwarfare.automation.armoury.TileArmoury> getArmouries() {
		return java.util.Collections.unmodifiableSet(armouryTiles);
	}

	private void removeStockLinker(TileWarehouseStockLinker tile) {
		stockLinkerPositions.remove(tile.getBlockPos());
	}

	@Override
	public final void addControlledTile(IControlledTile tile) {
		if (tile instanceof IWarehouseStorageTile) {
			addStorageTile((IWarehouseStorageTile) tile);
		} else if (tile instanceof TileWarehouseInterface) {
			addInterfaceTile((TileWarehouseInterface) tile);
		} else if (tile instanceof TileWarehouseStockViewer) {
			addStockViewer((TileWarehouseStockViewer) tile);
		} else if (tile instanceof TileWarehouseStockLinker) {
			addStockLinker((TileWarehouseStockLinker) tile);
		} else if (tile instanceof TileWarehousePort port) {
			addPort(port);
		} else if (tile instanceof net.shadowmage.ancientwarfare.automation.armoury.TileArmoury armoury) {
			addArmoury(armoury);
		}
	}

	@Override
	public final void removeControlledTile(IControlledTile tile) {
		if (tile instanceof IWarehouseStorageTile) {
			removeStorageTile((IWarehouseStorageTile) tile);
		} else if (tile instanceof TileWarehouseInterface) {
			removeInterfaceTile((TileWarehouseInterface) tile);
		} else if (tile instanceof TileWarehouseStockViewer) {
			removeStockViewer((TileWarehouseStockViewer) tile);
		} else if (tile instanceof TileWarehouseStockLinker) {
			removeStockLinker((TileWarehouseStockLinker) tile);
		} else if (tile instanceof TileWarehousePort port) {
			portTiles.remove(port);
			onPortsChanged();
		} else if (tile instanceof net.shadowmage.ancientwarfare.automation.armoury.TileArmoury armoury) {
			armouryTiles.remove(armoury);
		}
	}

	@Override
	public BlockPos getPosisition() {
		return getBlockPos();
	}

	@Override
	public final WorkType getWorkType() {
		return WorkType.CRAFTING;
	}

	@Override
	public final boolean onBlockClicked(Player player, @Nullable InteractionHand hand) {
		if (!player.level().isClientSide) {
			NetworkHandler.INSTANCE.openGui(player, NetworkHandler.GUI_WAREHOUSE_CONTROL, worldPosition);
		}
		return true;
	}

	public int getCountOf(ItemStack layoutStack) {
		return cachedItemMap.getCount(layoutStack);
	}

	/* takes up to i of the layout's kind out of the storage blocks; returns how many the storage blocks really gave */
	public int decreaseCountOf(ItemStack layoutStack, int i) {
		if (level.isClientSide) {
			cachedItemMap.decreaseCount(layoutStack, i);
			return i;
		}
		List<IWarehouseStorageTile> dest = storageMap.getDestinations();
		//one key for the whole take: each storage block asked and the count change use it
		net.shadowmage.ancientwarfare.core.inventory.ItemHashEntry kind = new net.shadowmage.ancientwarfare.core.inventory.ItemHashEntry(layoutStack);
		int found = 0;
		int removed = 0;
		for (IWarehouseStorageTile tile : dest) {
			found = tile.getQuantityStored(kind);
			if (found > 0) {
				if (found > i) {
					found = i;
				}
				//the cache goes down by what the block gave, not by what it said it had (else it drifts low)
				int given = tile.extractItem(kind, found);
				i -= given;
				removed += given;
				cachedItemMap.decreaseCount(kind, given);
				if (i <= 0) {
					break;
				}
			}
		}
		updateViewers();
		return removed;
	}

	/* the stored count of one kind (the warehouse's own key: no new key built per call) */
	public int countOf(net.shadowmage.ancientwarfare.core.inventory.ItemHashEntry kind) {
		return cachedItemMap.getCount(kind);
	}

	/* the kinds stored now and their counts, read only (the port builds its view from these) */
	public java.util.Map<net.shadowmage.ancientwarfare.core.inventory.ItemHashEntry, Integer> storedKinds() {
		return java.util.Collections.unmodifiableMap(cachedItemMap.getItemCounts());
	}

	/* how many of stack tryAdd would take now, without adding anything (the port's honest simulate) */
	public int simulateAdd(ItemStack stack) {
		int left = stack.getCount();
		for (IWarehouseStorageTile tile : storageMap.getDestinations(stack)) {
			left -= Math.min(left, Math.max(0, tile.getAvailableSpaceFor(stack)));
			if (left <= 0) {
				break;
			}
		}
		return stack.getCount() - left;
	}

	/* the stored gear kinds (the warehouse's own stacks, count 1: read only); their counts are in storedCounts / countOf */
	public java.util.Collection<ItemStack> gearKinds() {
		return gearKindsView.values();
	}

	/* the same with their keys (for the count of each: countOf), read only */
	public java.util.Map<net.shadowmage.ancientwarfare.core.inventory.ItemHashEntry, ItemStack> gearEntries() {
		return gearKindsView;
	}

	/* moves exactly when the set of stored gear kinds changes */
	public int gearVersion() {
		return gearVersion;
	}

	/* moves at every change of a stored count or kind, never at a read: a full listing can be kept until it moves */
	public int stockVersion() {
		return cachedItemMap.changeCount();
	}

	/* the stored items and their counts, read only (an armoury reads its candidates here; it takes nothing) */
	public java.util.Map<net.shadowmage.ancientwarfare.core.inventory.ItemHashEntry, Integer> storedCounts() {
		return java.util.Collections.unmodifiableMap(cachedItemMap.getItemCounts());
	}

	/*
	 * One item of layout's kind out of the storage blocks, or EMPTY when none is stored any more (another taker was
	 * first, a storage block was broken). Free: no worker energy, as the crafting station takes.
	 */
	public ItemStack takeOne(ItemStack layout) {
		if (level == null || level.isClientSide || layout.isEmpty()) {
			return ItemStack.EMPTY;
		}
		ItemStack one = layout.copyWithCount(1);
		//one key for the whole take (each storage block asked built its own before)
		net.shadowmage.ancientwarfare.core.inventory.ItemHashEntry kind = new net.shadowmage.ancientwarfare.core.inventory.ItemHashEntry(one);
		for (IWarehouseStorageTile tile : storageMap.getDestinations()) {
			if (tile.getQuantityStored(kind) > 0 && tile.extractItem(kind, 1) > 0) {
				cachedItemMap.decreaseCount(kind, 1);
				updateViewers();
				return one;
			}
		}
		return ItemStack.EMPTY;
	}

	public ItemStack tryAdd(ItemStack stack) {
		List<IWarehouseStorageTile> destinations = storageMap.getDestinations(stack);
		for (IWarehouseStorageTile tile : destinations) {
			int moved = tile.insertItem(stack, stack.getCount());
			ItemStack filter = stack.copy();
			filter.setCount(1);
			changeCachedQuantity(filter, moved);
			stack.shrink(moved);
			if (stack.getCount() <= 0) {
				break;
			}
		}
		if (stack.getCount() <= 0) {
			return ItemStack.EMPTY;
		}
		return stack;
	}

	@Override
	public void writeToNBT(CompoundTag tag) {
		super.writeToNBT(tag);
		tag.put("stockLinkerPositions", NBTHelper.getTagList(stockLinkerPositions, p -> LongTag.valueOf(p.asLong())));
	}

	@Override
	public void readFromNBT(CompoundTag tag) {
		super.readFromNBT(tag);
		stockLinkerPositions = NBTHelper.getSet(tag.getList("stockLinkerPositions", Tag.TAG_LONG), n -> BlockPos.of(((LongTag) n).getAsLong()));
	}

	/*
	 * Used by user-set-blocks tile to set all default harvest-checks to true when bounds are FIRST set
	 */
	@Override
	protected void onBoundsSet() {
		setWorkBoundsMax(getWorkBoundsMax().above(getWorkBoundsMin().getY() + getBoundsMaxHeight() - getWorkBoundsMax().getY()));
		BlockTools.notifyBlockUpdate(this);
	}
}
