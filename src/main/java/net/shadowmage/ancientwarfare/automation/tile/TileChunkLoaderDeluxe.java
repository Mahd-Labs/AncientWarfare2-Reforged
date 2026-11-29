package net.shadowmage.ancientwarfare.automation.tile;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.shadowmage.ancientwarfare.automation.init.AWAutomationBlocks;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.shadowmage.ancientwarfare.automation.chunkloader.AWChunkLoader;
import net.shadowmage.ancientwarfare.automation.container.ContainerChunkLoaderDeluxe;
import net.shadowmage.ancientwarfare.core.interfaces.IInteractableTile;
import net.shadowmage.ancientwarfare.core.network.NetworkHandler;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class TileChunkLoaderDeluxe extends TileChunkLoaderSimple implements IInteractableTile {

	private final Set<ChunkPos> ccipSet = new HashSet<>();

	private final List<ContainerChunkLoaderDeluxe> viewers = new ArrayList<>();

	public TileChunkLoaderDeluxe(BlockPos pos, BlockState state) {
		super(AWAutomationBlocks.CHUNK_LOADER_DELUXE_TILE.get(), pos, state);

	}

	@Override
	public boolean onBlockClicked(Player player, @Nullable InteractionHand hand) {
		if (!player.level().isClientSide) {
			NetworkHandler.INSTANCE.openGui(player, NetworkHandler.GUI_CHUNK_LOADER_DELUXE, worldPosition);
		}
		return true;
	}

	public void addViewer(ContainerChunkLoaderDeluxe viewer) {
		viewers.add(viewer);
	}

	public void removeViewer(ContainerChunkLoaderDeluxe viewer) {
		viewers.remove(viewer);
	}

	/* the chunks the screen offers: the 5 x 5 around the loader's own chunk */
	public static final int REACH = 2;

	public static boolean inReach(BlockPos loader, ChunkPos chunk) {
		ChunkPos own = new ChunkPos(loader);
		return Math.abs(chunk.x - own.x) <= REACH && Math.abs(chunk.z - own.z) <= REACH;
	}

	/*
	 * Anyone may change a loader's chunks (as in 1.12), but only within its reach: 1.12 took any coordinate a client
	 * sent, so a forged client could force-load and generate chunks anywhere through any loader.
	 */
	public void addOrRemoveChunk(ChunkPos ccip) {
		if (!inReach(worldPosition, ccip)) {
			return;
		}
		if (ccipSet.contains(ccip)) {
			ccipSet.remove(ccip);
			AWChunkLoader.unforceChunk(chunkTicket, ccip);
		} else {
			ccipSet.add(ccip);
			AWChunkLoader.forceChunk(chunkTicket, ccip);
		}
		markDirty();
		informViewers();
	}

	private void informViewers() {
		for (ContainerChunkLoaderDeluxe viewer : viewers) {
			viewer.onChunkLoaderSetUpdated(ccipSet);
		}
	}

	public Set<ChunkPos> getForcedChunks() {
		return new HashSet<>(ccipSet);
	}

	@Override
	protected void forceTicketChunks() {
		ChunkPos ccip1 = new ChunkPos(worldPosition);
		//the ticket comes back from the world with the chunks forced before the restart: a chunk that is neither the
		//loader's own nor in its list (one a forged client forced out of reach before the range check) is let go
		if (this.chunkTicket != null) {
			for (ChunkPos stale : new java.util.ArrayList<>(this.chunkTicket.getChunkList())) {
				if (!stale.equals(ccip1) && !ccipSet.contains(stale)) {
					AWChunkLoader.unforceChunk(this.chunkTicket, stale);
				}
			}
		}
		AWChunkLoader.forceChunk(this.chunkTicket, ccip1);
		for (ChunkPos ccip : ccipSet) {
			AWChunkLoader.forceChunk(this.chunkTicket, ccip);
		}
	}

	@Override
	public void readFromNBT(CompoundTag tag) {
		super.readFromNBT(tag);
		ListTag list = tag.getList("chunkList", Tag.TAG_COMPOUND);
		CompoundTag ccipTag;
		ChunkPos ccip;
		ccipSet.clear();
		for (int i = 0; i < list.size(); i++) {
			ccipTag = list.getCompound(i);
			ccip = new ChunkPos(ccipTag.getInt("x"), ccipTag.getInt("z"));
			if (inReach(worldPosition, ccip)) { //entries a forged client added out of reach are dropped
				ccipSet.add(ccip);
			}
		}
	}

	@Override
	public void writeToNBT(CompoundTag tag) {
		super.writeToNBT(tag);
		ListTag list = new ListTag();
		CompoundTag ccipTag;
		for (ChunkPos chunkPos : this.ccipSet) {
			ccipTag = new CompoundTag();
			ccipTag.putInt("x", chunkPos.x);
			ccipTag.putInt("z", chunkPos.z);
			list.add(ccipTag);
		}
		tag.put("chunkList", list);
	}
}
