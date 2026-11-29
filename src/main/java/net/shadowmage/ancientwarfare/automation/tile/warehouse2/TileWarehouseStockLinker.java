package net.shadowmage.ancientwarfare.automation.tile.warehouse2;

import net.shadowmage.ancientwarfare.automation.init.AWAutomationBlocks;

import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.shadowmage.ancientwarfare.core.util.INBTSerializable;
import net.shadowmage.ancientwarfare.automation.block.BlockWarehouseStockLinker;
import net.shadowmage.ancientwarfare.automation.container.ContainerWarehouseStockLinker;
import net.shadowmage.ancientwarfare.core.interfaces.IInteractableTile;
import net.shadowmage.ancientwarfare.core.network.NetworkHandler;
import net.shadowmage.ancientwarfare.core.owner.IOwnable;
import net.shadowmage.ancientwarfare.core.owner.Owner;
import net.shadowmage.ancientwarfare.core.util.BlockTools;
import net.shadowmage.ancientwarfare.core.util.NBTHelper;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

public class TileWarehouseStockLinker extends TileControlled implements IOwnable, IInteractableTile {

	public TileWarehouseStockLinker(BlockPos pos, BlockState state) {
		super(AWAutomationBlocks.WAREHOUSE_STOCK_LINKER_TILE.get(), pos, state);
	}


	private static final String FILTER_LIST_TAG = "filterList";
	private final List<WarehouseStockFilter> filters = new ArrayList<>();
	private Owner owner = Owner.EMPTY;
	private BlockPos warehouseBlockPos;

	private final Set<ContainerWarehouseStockLinker> viewers = new HashSet<>();
	private int searchCooldown = 0;
	private int blockUpdateCooldown = 0;
	private boolean currentEquality;

	private void updateViewers() {
		for (ContainerWarehouseStockLinker viewer : viewers) {
			viewer.onFiltersChanged();
		}
	}

	public void addViewer(ContainerWarehouseStockLinker viewer) {
		viewers.add(viewer);
	}

	public void removeViewer(ContainerWarehouseStockLinker viewer) {
		viewers.remove(viewer);
	}

	public void setWarehousePos(BlockPos pos) {
		this.warehouseBlockPos = pos;
	}

	public List<WarehouseStockFilter> getFilters() {
		return filters;
	}

	public void setFilters(List<WarehouseStockFilter> filters) {
		this.filters.clear();
		this.filters.addAll(filters);
		BlockTools.notifyBlockUpdate(this);
		recountFilters();
		BlockTools.notifyNeighbors(this);
	}

	public boolean getEqualityHandle() {
		//no warehouse, or one not loaded: no signal whatever the rules say, as storage mods' level emitters do (1.0 gave
		//one when a rule held for a count of 0, e.g. "< 5"). The rules themselves are kept.
		if (getController().isEmpty()) {
			return false;
		}
		if (!filters.isEmpty()) {
			for (WarehouseStockFilter stockFilter : filters) {
				if (handleEqualitySign(stockFilter, stockFilter.getCompareValue(), stockFilter.getQuantity())) {
					return true;
				}
			}
		}
		return false;
	}

	/*
	 * should be called whenever controller tile is set or warehouse inventory updated
	 */
	private void recountFilters() {
		Optional<TileWarehouseBase> controller = getController();
		if (!controller.isPresent()) {
			//no warehouse (unloaded or briefly gone): only the shown count goes to 0; the player's sign and value stay
			for (WarehouseStockFilter filter : this.filters) {
				filter.setQuantity(0);
			}
		} else {
			if (controller.get().isActive()) {
				for (WarehouseStockFilter filter : this.filters) {
					filter.setQuantity(filter.getFilterItem().isEmpty() ? 0 : controller.get().getCountOf(filter.getFilterItem()));
					filter.setEqualitySignType((byte) filter.getEqualitySignType().ordinal());
					filter.setCompareValue(filter.getCompareValue());
				}
			}
		}
	}

	@Override
	public void searchForController() {
		linkToWarehouse();
	}

	private void linkToWarehouse() {
		if (warehouseBlockPos != null && level.isLoaded(warehouseBlockPos)) {
			BlockEntity te = level.getBlockEntity(warehouseBlockPos);
			if (te instanceof TileWarehouseBase && isValidController((IControllerTile) te)) {
				TileWarehouseBase warehouse = (TileWarehouseBase) te;
				warehouse.addControlledTile(this);
				setController(warehouse);
			}
		}
	}

	@Override
	public boolean isValidController(IControllerTile tile) {
		return tile instanceof TileWarehouseBase warehouse && !warehouse.isRemoved();
	}

	@Override
	protected void onControllerChanged() {
		onWarehouseInventoryUpdated();
	}

	@Override
	public boolean isOwner(Player player) {
		return owner.isOwnerOrSameTeamOrFriend(player);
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
	public boolean onBlockClicked(Player player, @Nullable InteractionHand hand) {
		if (!player.level().isClientSide && isOwner(player)) {
			NetworkHandler.INSTANCE.openGui(player, NetworkHandler.GUI_WAREHOUSE_STOCK_LINKER, worldPosition);
		}
		return true;
	}

	@Override
	protected void updateTile() {
		if (searchCooldown > 0) {
			searchCooldown--;
		}
		if (!getController().isPresent() && canSearchForWarehouseAgain()) {
			linkToWarehouse();
			searchCooldown = 40;
		}
		if (blockUpdateCooldown > 0){
			blockUpdateCooldown--;
		}
		if (canDoBlockUpdateAgain()){
			BlockWarehouseStockLinker.setActiveState(getEqualityHandle(), level, worldPosition);
			blockUpdateCooldown = 60;
			currentEquality = getEqualityHandle();
		}
	}

	private boolean canSearchForWarehouseAgain() {
		return searchCooldown <= 0;
	}

	private boolean canDoBlockUpdateAgain() {
		return blockUpdateCooldown <= 0 && currentEquality != getEqualityHandle();
	}

	/*
	 * should be called on SERVER whenever warehouse inventory changes
	 */
	void onWarehouseInventoryUpdated() {
		if (!level.isClientSide) {
			recountFilters();
			BlockTools.notifyNeighbors(this);
			BlockTools.notifyBlockUpdate(this);
		}
	}

	@Override
	protected void writeUpdateNBT(CompoundTag tag) {
		super.writeUpdateNBT(tag);
		NBTHelper.writeSerializablesTo(tag, FILTER_LIST_TAG, filters);
	}

	@Override
	protected void handleUpdateNBT(CompoundTag tag) {
		super.handleUpdateNBT(tag);
		filters.clear();
		filters.addAll(NBTHelper.deserializeListFrom(tag, TileWarehouseStockLinker.FILTER_LIST_TAG, WarehouseStockFilter::new));
		BlockTools.notifyBlockUpdate(this);
		updateViewers();
	}

	@Override
	public void readFromNBT(CompoundTag tag) {
		super.readFromNBT(tag);
		filters.addAll(NBTHelper.deserializeListFrom(tag, TileWarehouseStockLinker.FILTER_LIST_TAG, WarehouseStockFilter::new));
		owner = Owner.deserializeFromNBT(tag);
	}

	@Override
	public void writeToNBT(CompoundTag tag) {
		super.writeToNBT(tag);
		NBTHelper.writeSerializablesTo(tag, FILTER_LIST_TAG, filters);
		owner.serializeToNBT(tag);
	}

	public static class WarehouseStockFilter implements INBTSerializable<CompoundTag> {
		private static final String ITEM_TAG = "item";
		private static final String QUANTITY_TAG = "quantity";
		private static final String EQUALITY_TAG = "equality_sign";
		private static final String COMPARE_VALUE_TAG = "compare_value";
		private ItemStack item = ItemStack.EMPTY;
		public EqualitySignType equalitySignType = EqualitySignType.EQUAL_TO;
		public int compareValue;
		public int quantity;

		public WarehouseStockFilter() {}

		public WarehouseStockFilter(ItemStack item, int equalitySign, int qty, int compareValue) {
			setItem(item);
			setEqualitySignType((byte) equalitySign);
			setQuantity(qty);
			setCompareValue(compareValue);
		}

		public void setItem(ItemStack item) {
			this.item = item;
		}

		private void setEqualitySignType(byte equalitySignType) {
			this.equalitySignType = EqualitySignType.values()[equalitySignType];
		}

		private void setQuantity(int quantity) {
			this.quantity = quantity;
		}

		public void setCompareValue(int compareValue) {
			this.compareValue = compareValue;
		}

		public ItemStack getFilterItem() {
			return item;
		}

		private EqualitySignType getEqualitySignType() {
			return equalitySignType;
		}

		private int getCompareValue() {
			return compareValue;
		}

		public int getQuantity() {
			return quantity;
		}

		public void changeEqualitySign(boolean isRmb) {
			equalitySignType = isRmb ? equalitySignType.previous() : equalitySignType.next();
		}

		private boolean equalToTarget(int compareValue, int quantity) {
			if (compareValue != 0) {
				return quantity == compareValue;
			} else {
				return false;
			}
		}

		private boolean greaterThanTarget(int compareValue, int quantity) {
			if (compareValue != 0) {
				return quantity > compareValue;
			} else {
				return false;
			}
		}

		private boolean lessThanTarget(int compareValue, int quantity) {
			if (compareValue != 0) {
				return quantity < compareValue;
			} else {
				return false;
			}
		}

		private boolean greaterThanOrEqualToTarget(int compareValue, int quantity) {
			if (compareValue != 0) {
				return quantity >= compareValue;
			} else {
				return false;
			}
		}

		private boolean lessThanOrEqualToTarget(int compareValue, int quantity) {
			if (compareValue != 0) {
				return quantity <= compareValue;
			} else {
				return false;
			}
		}

		@Override
		public CompoundTag serializeNBT() {
			CompoundTag tag = new CompoundTag();
			if (!item.isEmpty()) {
				tag.put(ITEM_TAG, NBTHelper.writeItemStack(item));
			}
			tag.putByte(EQUALITY_TAG, (byte) equalitySignType.ordinal());
			tag.putInt(QUANTITY_TAG, quantity);
			tag.putInt(COMPARE_VALUE_TAG, compareValue);
			return tag;
		}

		@Override
		public void deserializeNBT(CompoundTag tag) {
			setItem(tag.contains(ITEM_TAG) ? NBTHelper.readItemStack(tag.getCompound(ITEM_TAG)) : ItemStack.EMPTY);
			setEqualitySignType(tag.getByte(EQUALITY_TAG));
			setQuantity(tag.getInt(QUANTITY_TAG));
			setCompareValue(tag.getInt(COMPARE_VALUE_TAG));
		}
	}

	public enum EqualitySignType {
		EQUAL_TO("equality.equal"),

		GREATER_THAN("equality.greaterthan"),

		LESS_THAN("equality.lessthan"),

		GREATER_THAN_OR_EQUAL_TO("equality.greaterthanorequalto"),

		LESS_THAN_OR_EQUAL_TO("equality.lessthanorequalto");

		final String key;

		EqualitySignType(String key) {
			this.key = key;
		}

		public String getTranslationKey() {
			return key;
		}

		public EqualitySignType next() {
			int ordinal = ordinal() + 1;
			if (ordinal >= EqualitySignType.values().length) {
				ordinal = 0;
			}
			return EqualitySignType.values()[ordinal];
		}

		public EqualitySignType previous() {
			int ordinal = ordinal() - 1;
			if (ordinal < 0) {
				ordinal = EqualitySignType.values().length - 1;
			}
			return EqualitySignType.values()[ordinal];
		}
	}

	private boolean handleEqualitySign(WarehouseStockFilter w, int compareValue, int quantity) {
		switch (w.equalitySignType) {
			case EQUAL_TO:
				return w.equalToTarget(compareValue, quantity);

			case GREATER_THAN:
				return w.greaterThanTarget(compareValue, quantity);

			case LESS_THAN:
				return w.lessThanTarget(compareValue, quantity);

			case GREATER_THAN_OR_EQUAL_TO:
				return w.greaterThanOrEqualToTarget(compareValue, quantity);

			case LESS_THAN_OR_EQUAL_TO:
				return w.lessThanOrEqualToTarget(compareValue, quantity);

			default:
				return false;
		}
	}
}
