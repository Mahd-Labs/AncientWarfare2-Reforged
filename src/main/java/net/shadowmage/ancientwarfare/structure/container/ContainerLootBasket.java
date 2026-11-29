package net.shadowmage.ancientwarfare.structure.container;

import net.neoforged.neoforge.capabilities.Capabilities;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.SlotItemHandler;
import net.shadowmage.ancientwarfare.core.container.ContainerTileBase;
import net.shadowmage.ancientwarfare.structure.tile.TileLootBasket;

import java.util.Optional;

public class ContainerLootBasket extends ContainerTileBase<TileLootBasket> {
	public ContainerLootBasket(Player player, int x, int y, int z) {
		super(player, x, y, z);

		getItemHandler().ifPresent(inventory -> {
			//the dark set, as the backpack: rows at 26, the player's inventory at 30 + 18 x rows
			int rows = (inventory.getSlots() + 8) / 9;
			for (int slot = 0; slot < inventory.getSlots(); slot++) {
				addSlotToContainer(new SlotItemHandler(inventory, slot, 16 + (slot % 9) * 18, 26 + (slot / 9) * 18));
			}

			addPlayerSlots(16, 30 + 18 * rows, 4);
		});
	}

	public Optional<IItemHandler> getItemHandler() {
		return Optional.of(new net.neoforged.neoforge.items.wrapper.InvWrapper(tileEntity));
	}

	@Override
	public ItemStack transferStackInSlot(Player playerIn, int slotClickedIndex) {
		return getItemHandler().map(inventory -> {
			int slotNum = inventory.getSlots();
			Slot slot = slots.get(slotClickedIndex);
			ItemStack itemstack = ItemStack.EMPTY;

			if (slot != null && slot.hasItem()) {
				ItemStack itemstack1 = slot.getItem();
				itemstack = itemstack1.copy();

				if (slotClickedIndex < slotNum) {
					if (!moveItemStackTo(itemstack1, slotNum, this.slots.size(), true)) {
						return ItemStack.EMPTY;
					}
				} else if (!this.moveItemStackTo(itemstack1, 0, slotNum, false)) {
					return ItemStack.EMPTY;
				}

				if (itemstack1.isEmpty()) {
					slot.set(ItemStack.EMPTY);
				} else {
					slot.setChanged();
				}
			}

			return itemstack;
		}).orElse(ItemStack.EMPTY);
	}
}
