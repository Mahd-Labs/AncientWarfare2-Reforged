package net.shadowmage.ancientwarfare.npc.borders;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.entity.player.Player;
import net.shadowmage.ancientwarfare.core.network.PacketBase;

import java.util.ArrayList;
import java.util.List;

/* server -> client: the border boxes this player may see (the answer to PacketTownBordersRequest) */
public class PacketTownBorders extends PacketBase {
	private List<TownBorders.Border> borders = new ArrayList<>();

	public PacketTownBorders() {
	}

	public PacketTownBorders(List<TownBorders.Border> borders) {
		this.borders = new ArrayList<>(borders.subList(0, Math.min(borders.size(), TownBorders.MAX_BOXES)));
	}

	public List<TownBorders.Border> borders() {
		return borders;
	}

	@Override
	protected void writeToStream(RegistryFriendlyByteBuf data) {
		data.writeVarInt(borders.size());
		for (TownBorders.Border b : borders) {
			data.writeLong(b.min().asLong());
			data.writeLong(b.max().asLong());
			data.writeByte(b.kind().ordinal());
		}
	}

	@Override
	protected void readFromStream(RegistryFriendlyByteBuf data) {
		int n = Math.min(data.readVarInt(), TownBorders.MAX_BOXES);
		borders = new ArrayList<>();
		for (int i = 0; i < n; i++) {
			borders.add(new TownBorders.Border(BlockPos.of(data.readLong()), BlockPos.of(data.readLong()), BorderKind.byId(data.readByte())));
		}
	}

	@Override
	protected void execute(Player player) {
		TownBorders.clientAnswer.accept(this);
	}
}
