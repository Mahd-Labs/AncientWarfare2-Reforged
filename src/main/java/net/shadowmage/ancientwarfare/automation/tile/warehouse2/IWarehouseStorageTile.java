package net.shadowmage.ancientwarfare.automation.tile.warehouse2;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.shadowmage.ancientwarfare.automation.container.ContainerWarehouseStorage;
import net.shadowmage.ancientwarfare.core.inventory.ItemQuantityMap;

import java.util.List;

public interface IWarehouseStorageTile {

	int getStorageAdditionSize();

	void onWarehouseInventoryUpdated(TileWarehouseBase warehouse);

	List<WarehouseStorageFilter> getFilters();

	void setFilters(List<WarehouseStorageFilter> filters);

	void addItems(ItemQuantityMap map);

	int getQuantityStored(ItemStack filter);

	int getAvailableSpaceFor(ItemStack filter);

	int extractItem(ItemStack filter, int amount);

	/* by the warehouse's key: the default builds a stack from it; a storage block answers from its own map */
	default int getQuantityStored(net.shadowmage.ancientwarfare.core.inventory.ItemHashEntry kind) {
		return getQuantityStored(kind.getItemStack());
	}

	default int extractItem(net.shadowmage.ancientwarfare.core.inventory.ItemHashEntry kind, int amount) {
		return extractItem(kind.getItemStack(), amount);
	}

	int insertItem(ItemStack filter, int amount);

	void addViewer(ContainerWarehouseStorage containerWarehouseStorage);

	void removeViewer(ContainerWarehouseStorage containerWarehouseStorage);

	void handleSlotClick(Player player, ItemStack item, boolean isShiftClick, boolean isRightClick);

	ItemStack tryAdd(ItemStack stack);

}
