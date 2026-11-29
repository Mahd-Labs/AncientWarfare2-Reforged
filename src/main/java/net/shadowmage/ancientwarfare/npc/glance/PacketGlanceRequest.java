package net.shadowmage.ancientwarfare.npc.glance;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.shadowmage.ancientwarfare.core.network.NetworkHandler;
import net.shadowmage.ancientwarfare.core.network.PacketBase;

/* UI prototype: client -> server, "what is this?" for an entity id or a block position */
public class PacketGlanceRequest extends PacketBase {
	private boolean entity;
	private int entityId;
	private BlockPos pos = BlockPos.ZERO;
	private boolean sneaking;

	public PacketGlanceRequest() {
	}

	public PacketGlanceRequest(boolean entity, int entityId, BlockPos pos, boolean sneaking) {
		this.entity = entity;
		this.entityId = entityId;
		this.pos = pos;
		this.sneaking = sneaking;
	}

	@Override
	protected void writeToStream(RegistryFriendlyByteBuf data) {
		data.writeBoolean(entity);
		data.writeInt(entityId);
		data.writeLong(pos.asLong());
		data.writeBoolean(sneaking);
	}

	@Override
	protected void readFromStream(RegistryFriendlyByteBuf data) {
		entity = data.readBoolean();
		entityId = data.readInt();
		pos = BlockPos.of(data.readLong());
		sneaking = data.readBoolean();
	}

	@Override
	protected void execute(Player player) {
		if (player instanceof ServerPlayer viewer) {
			GlanceServer.answer(viewer, entity, entityId, pos, sneaking).ifPresent(answer -> NetworkHandler.sendToPlayer(viewer, answer));
		}
	}
}
