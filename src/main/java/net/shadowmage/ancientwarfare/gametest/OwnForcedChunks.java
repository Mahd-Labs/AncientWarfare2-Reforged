package net.shadowmage.ancientwarfare.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;

import java.util.LinkedHashSet;
import java.util.Set;

/*
 * Chunks a test forces itself, released again without touching anyone else's. A chunk's forced mark is one flag with
 * no count (ServerLevel.setChunkForced): un-forcing a chunk another test forced (every GameTest box is forced at batch
 * start) drops it out of entity ticking, so that test never starts or its entities freeze. setChunkForced(true) returns
 * true only when this call set the flag; only those chunks are remembered and released.
 */
public final class OwnForcedChunks {
	private final ServerLevel level;
	private final Set<Long> mine = new LinkedHashSet<>();

	public OwnForcedChunks(ServerLevel level) {
		this.level = level;
	}

	/* forces the chunk; true when this call forced it (it was not forced before) */
	public boolean force(int cx, int cz) {
		if (level.setChunkForced(cx, cz, true)) {
			mine.add(ChunkPos.asLong(cx, cz));
			return true;
		}
		return false;
	}

	/* forces every chunk of the block area (corners in any order) */
	public void forceArea(BlockPos a, BlockPos b) {
		for (int cx = Math.min(a.getX(), b.getX()) >> 4; cx <= Math.max(a.getX(), b.getX()) >> 4; cx++) {
			for (int cz = Math.min(a.getZ(), b.getZ()) >> 4; cz <= Math.max(a.getZ(), b.getZ()) >> 4; cz++) {
				force(cx, cz);
			}
		}
	}

	/* un-forces only the chunks this object forced; safe to call more than once */
	public void releaseAll() {
		for (long c : mine) {
			level.setChunkForced(ChunkPos.getX(c), ChunkPos.getZ(c), false);
		}
		mine.clear();
	}

	public Set<Long> owned() {
		return Set.copyOf(mine);
	}
}
