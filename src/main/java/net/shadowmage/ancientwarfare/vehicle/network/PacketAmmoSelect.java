package net.shadowmage.ancientwarfare.vehicle.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.shadowmage.ancientwarfare.vehicle.entity.VehicleBase;

import java.io.IOException;

public class PacketAmmoSelect extends PacketVehicleBase {
	private String ammoRegistryName;

	public PacketAmmoSelect() {}

	public PacketAmmoSelect(VehicleBase vehicle, String ammoRegistryName) {
		super(vehicle);
		this.ammoRegistryName = ammoRegistryName;
	}

	@Override
	protected void writeToStream(RegistryFriendlyByteBuf data) {
		super.writeToStream(data);
		FriendlyByteBuf pb = new FriendlyByteBuf(data);
		pb.writeUtf(ammoRegistryName);
	}

	@Override
	protected void readFromStream(RegistryFriendlyByteBuf data) throws IOException {
		super.readFromStream(data);
		FriendlyByteBuf pb = new FriendlyByteBuf(data);
		ammoRegistryName = pb.readUtf(64);
	}

	private boolean firesType(String registryName) {
		return vehicle.vehicleType.getValidAmmoTypes().stream().anyMatch(ammo -> ammo.getRegistryName().toString().equals(registryName));
	}

	@Override
	public void execute() {
		//port addition: sender check and name validation (1.12 trusted both). The rider chooses, and so does a player who
		//has this weapon's inventory screen open (its Ammo tab): that player can already load, unload and pack it up.
		//On the server the type must be one this weapon fires.
		if ((senderMayControl() || senderHasInventoryOpen()) && net.minecraft.resources.ResourceLocation.tryParse(ammoRegistryName) != null
				&& (sender.level().isClientSide || firesType(ammoRegistryName))) {
			vehicle.ammoHelper.updateSelectedAmmo(ammoRegistryName);
		}
		super.execute();
	}
}
