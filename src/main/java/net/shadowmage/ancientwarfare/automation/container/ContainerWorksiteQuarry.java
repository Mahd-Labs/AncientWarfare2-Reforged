package net.shadowmage.ancientwarfare.automation.container;

import net.minecraft.world.entity.player.Player;

public class ContainerWorksiteQuarry extends ContainerWorksiteBase {
	public int discardLabel;

	/*
	 * Shift-click from the player inventory goes into Output only, never into the Throw away
	 * slots (which would mark the item for discarding). Slots: Output 0..26, Throw away 27..31, then the player.
	 */
	@Override
	public net.minecraft.world.item.ItemStack transferStackInSlot(net.minecraft.world.entity.player.Player player, int slotClickedIndex) {
		net.minecraft.world.inventory.Slot slot = this.getSlot(slotClickedIndex);
		if (slot == null || !slot.hasItem()) {
			return net.minecraft.world.item.ItemStack.EMPTY;
		}
		int output = ((net.shadowmage.ancientwarfare.automation.tile.worksite.TileWorksiteBoundedInventory) tileEntity).mainInventory.getSlots();
		int tileSlots = output + net.shadowmage.ancientwarfare.automation.tile.worksite.WorkSiteQuarry.DISCARD_SLOTS;
		net.minecraft.world.item.ItemStack stack = slot.getItem();
		if (slotClickedIndex < tileSlots) {
			this.moveItemStackTo(stack, tileSlots, tileSlots + playerSlots, false);
		} else {
			this.moveItemStackTo(stack, 0, output, true);
		}
		if (stack.getCount() == 0) {
			slot.set(net.minecraft.world.item.ItemStack.EMPTY);
		} else {
			slot.setChanged();
		}
		return net.minecraft.world.item.ItemStack.EMPTY;
	}

	/* the tabbed layout (as the crop farm): Output, the groups under it, the player, 192 x 240 */
	public ContainerWorksiteQuarry(Player player, int x, int y, int z) {
		super(player, x, y, z, 16, 42);
		addSlots(((net.shadowmage.ancientwarfare.automation.tile.worksite.WorkSiteQuarry) tileEntity).discardFilter, 16, 112);
		addPlayerSlots(16, 138, 4);
		guiHeight = 240;
	}

}
