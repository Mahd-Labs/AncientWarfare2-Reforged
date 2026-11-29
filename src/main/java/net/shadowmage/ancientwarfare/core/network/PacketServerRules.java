package net.shadowmage.ancientwarfare.core.network;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.entity.player.Player;

import java.util.HashSet;
import java.util.Set;

/*
 * Rule: the server decides, not the client. The server's own values of
 * the common config keys that the client uses to decide what to show, sent at login. The client keeps them in
 * ServerRules and reads them there instead of its own config. Keys: npc repack_creative_only, structure
 * excluded spawner entities.
 */
public class PacketServerRules extends PacketBase {
	private boolean repackCreativeOnly;
	private Set<String> excludedSpawnerEntities = new HashSet<>();

	public PacketServerRules() {
	}

	public static PacketServerRules fromServerConfig() {
		PacketServerRules packet = new PacketServerRules();
		packet.repackCreativeOnly = net.shadowmage.ancientwarfare.npc.config.AWNPCStatics.repackCreativeOnly;
		packet.excludedSpawnerEntities = new HashSet<>(net.shadowmage.ancientwarfare.structure.config.AWStructureStatics.excludedSpawnerEntities);
		return packet;
	}

	@Override
	protected void writeToStream(RegistryFriendlyByteBuf data) {
		data.writeBoolean(repackCreativeOnly);
		data.writeVarInt(excludedSpawnerEntities.size());
		for (String id : excludedSpawnerEntities) {
			data.writeUtf(id);
		}
	}

	@Override
	protected void readFromStream(RegistryFriendlyByteBuf data) {
		repackCreativeOnly = data.readBoolean();
		int count = data.readVarInt();
		excludedSpawnerEntities = new HashSet<>();
		for (int i = 0; i < count; i++) {
			excludedSpawnerEntities.add(data.readUtf());
		}
	}

	@Override
	protected void execute(Player player) {
		ServerRules.received(repackCreativeOnly, excludedSpawnerEntities);
	}
}
