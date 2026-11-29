package net.shadowmage.ancientwarfare.automation.container;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.SlotItemHandler;
import net.shadowmage.ancientwarfare.automation.tile.warehouse2.TileWarehouseInterface;
import net.shadowmage.ancientwarfare.automation.tile.warehouse2.WarehouseInterfaceFilter;
import net.shadowmage.ancientwarfare.core.container.ContainerTileBase;
import net.shadowmage.ancientwarfare.core.util.NBTHelper;

import java.util.ArrayList;
import java.util.List;

public class ContainerWarehouseInterface extends ContainerTileBase<TileWarehouseInterface> {

	public List<WarehouseInterfaceFilter> filters = new ArrayList<>();
	/* client: the interface refuses items not on its list (its warehouse has a port that takes items in) */
	public boolean strict;

	public ContainerWarehouseInterface(Player player, int x, int y, int z) {
		super(player, x, y, z);
		IItemHandler inventory = tileEntity.getInventory();
		for (int i = 0; i < 9; i++) {
			//relaid screen: the same 9 slots in one row under "Holds"
			addSlotToContainer(new SlotItemHandler(inventory, i, 16 + i * 18, 116));
		}
		tileEntity.addViewer(this);
		filters.addAll(tileEntity.getFilters());
		addPlayerSlots(16, 138, 4);
	}

	@Override
	public void onContainerClosed(Player par1EntityPlayer) {
		tileEntity.removeViewer(this);
		super.onContainerClosed(par1EntityPlayer);
	}

	@Override
	public void sendInitData() {
		sendDataToClient(getTagToSend());
	}

	public void sendFiltersToServer()//should be called whenever filters change, so that the base container/etc can be updated
	{
		sendDataToServer(getTagToSend());
	}

	public CompoundTag getTagToSend() {
		CompoundTag tag = new CompoundTag();
		NBTHelper.writeSerializablesTo(tag, "filterList", filters);
		if (!player.level().isClientSide) {
			tag.putBoolean("strict", tileEntity.isStrict());
		}
		return tag;
	}

	@Override
	public void handlePacketData(CompoundTag tag) {
		if (tag.contains("filterList")) {
			List<WarehouseInterfaceFilter> filters = NBTHelper.deserializeListFrom(tag, "filterList", WarehouseInterfaceFilter::new);
			if (player.level().isClientSide) {
				this.filters = filters;
				strict = tag.getBoolean("strict");
				refreshGui();
			} else {
				tileEntity.setFilters(filters);
			}
		}
	}

	public void onInterfaceFiltersChanged() {
		filters.clear();
		filters.addAll(tileEntity.getFilters());
		sendInitData();
	}

}
