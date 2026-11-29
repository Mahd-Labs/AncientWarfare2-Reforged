package net.shadowmage.ancientwarfare.npc.network;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.shadowmage.ancientwarfare.core.network.PacketBase;
import net.shadowmage.ancientwarfare.npc.item.ItemCommandBaton;
import net.shadowmage.ancientwarfare.npc.item.ItemCommandBaton.BatonMode;

/*
 * client to server: set the mode of the baton in the main hand (a pick in the command wheel). Sneak + scroll keeps its
 * own one-step packet. An unknown mode name, or no baton in the main hand, changes nothing.
 */
public class PacketBatonMode extends PacketBase {
	private String mode = "";

	public PacketBatonMode() {}

	public PacketBatonMode(BatonMode mode) {
		this.mode = mode.getName();
	}

	@Override
	protected void writeToStream(RegistryFriendlyByteBuf data) {
		data.writeUtf(mode, 64);
	}

	@Override
	protected void readFromStream(RegistryFriendlyByteBuf data) {
		mode = data.readUtf(64);
	}

	@Override
	protected void execute(Player player) {
		ItemStack stack = player.getMainHandItem();
		BatonMode chosen = BatonMode.byName(mode);
		if (chosen != null && stack.getItem() instanceof ItemCommandBaton) {
			ItemCommandBaton.setMode(stack, chosen);
		}
	}
}
