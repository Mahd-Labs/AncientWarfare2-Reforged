package net.shadowmage.ancientwarfare.vehicle.inventory;

import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.shadowmage.ancientwarfare.vehicle.entity.VehicleBase;
import net.shadowmage.ancientwarfare.vehicle.registry.AmmoRegistry;

public class AmmoStackHandler extends ItemStackHandler {
	private VehicleBase vehicle;

	public AmmoStackHandler(VehicleBase vehicle, int size) {
		super(size);
		this.vehicle = vehicle;
	}

	@Override
	protected void onContentsChanged(int slot) {
		if (!vehicle.level().isClientSide) {
			vehicle.ammoHelper.updateAmmoCounts();
		}
	}

	@Override
	public boolean isItemValid(int slot, ItemStack stack) {
		//the filter for every way in: slot clicks and drags (Slot.mayPlace), shift-click, hoppers and pipes
		return isValidAmmo(stack);
	}

	private boolean isValidAmmo(ItemStack stack) {
		return AmmoRegistry.getAmmoForStack(stack).map(ammo -> vehicle.vehicleType.isAmmoValidForInventory(ammo)).orElse(false);
	}
}
