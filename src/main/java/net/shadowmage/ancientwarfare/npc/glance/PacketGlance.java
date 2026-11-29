package net.shadowmage.ancientwarfare.npc.glance;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.world.entity.player.Player;
import net.shadowmage.ancientwarfare.core.network.PacketBase;

import java.util.ArrayList;
import java.util.List;

/* UI prototype: server -> client, the panel lines for one target (at most MAX_LINES), with one bar */
public class PacketGlance extends PacketBase {
	public static final int MAX_LINES = 6;
	boolean entity;
	int entityId;
	BlockPos pos = BlockPos.ZERO;
	List<Component> lines = new ArrayList<>();
	int barLine = -1;
	float bar;

	public PacketGlance() {
	}

	public PacketGlance(boolean entity, int entityId, BlockPos pos, List<Component> lines, int barLine, float bar) {
		this.entity = entity;
		this.entityId = entityId;
		this.pos = pos;
		this.lines = lines.size() > MAX_LINES ? lines.subList(0, MAX_LINES) : lines;
		this.barLine = barLine;
		this.bar = bar;
	}

	public List<Component> getLines() {
		return lines;
	}

	@Override
	protected void writeToStream(RegistryFriendlyByteBuf data) {
		data.writeBoolean(entity);
		data.writeInt(entityId);
		data.writeLong(pos.asLong());
		data.writeVarInt(lines.size());
		for (Component line : lines) {
			ComponentSerialization.TRUSTED_STREAM_CODEC.encode(data, line);
		}
		data.writeVarInt(barLine + 1);
		data.writeFloat(bar);
	}

	@Override
	protected void readFromStream(RegistryFriendlyByteBuf data) {
		entity = data.readBoolean();
		entityId = data.readInt();
		pos = BlockPos.of(data.readLong());
		int count = Math.min(MAX_LINES, data.readVarInt());
		lines = new ArrayList<>();
		for (int i = 0; i < count; i++) {
			lines.add(ComponentSerialization.TRUSTED_STREAM_CODEC.decode(data));
		}
		barLine = data.readVarInt() - 1;
		bar = data.readFloat();
	}

	@Override
	protected void execute(Player player) {
		GlanceClientHook.answer.accept(this);
	}
}
