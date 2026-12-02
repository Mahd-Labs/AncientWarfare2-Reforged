package net.shadowmage.ancientwarfare.npc.borders;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.shadowmage.ancientwarfare.core.network.NetworkHandler;
import net.shadowmage.ancientwarfare.core.network.PacketBase;

/* client -> server, sent every 2 s while the player has town borders switched on: "which borders may I see?" */
public class PacketTownBordersRequest extends PacketBase {
	public PacketTownBordersRequest() {
	}

	@Override
	protected void writeToStream(RegistryFriendlyByteBuf data) {
	}

	@Override
	protected void readFromStream(RegistryFriendlyByteBuf data) {
	}

	@Override
	protected void execute(Player player) {
		if (player instanceof ServerPlayer viewer && TownBorders.takeRequest(viewer)) {
			NetworkHandler.sendToPlayer(viewer, new PacketTownBorders(TownBorders.bordersFor(viewer)));
		}
	}
}
