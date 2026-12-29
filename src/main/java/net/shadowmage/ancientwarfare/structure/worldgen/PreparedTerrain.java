package net.shadowmage.ancientwarfare.structure.worldgen;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.material.FluidState;
import net.shadowmage.ancientwarfare.structure.config.AWStructureStatics;

import javax.annotation.Nullable;

/*
 * Improvement (not baseline, background_attempt_chunks): the blocks a structure attempt reads (spawn height, template
 * selection, placement check). Level.getBlockState makes every chunk it touches a full chunk first, and the server
 * thread waits for that; a refused site did so for nothing, and each new full chunk got world generation attempts of its
 * own. Here a chunk that is not full is read as it is once its blocks are final: it and the eight chunks around it have
 * their features (AttemptChunkPreparation.isGenerated), so nothing writes into it any more. Later steps add light and mobs, not
 * blocks. Any other chunk is read through the level as before (attempts that ran out of waiting time, server stop).
 * The chunks of an accepted site become full in the background when its build asks for them (BudgetedBuild).
 * Server thread only, one instance per attempt.
 */
public final class PreparedTerrain implements BlockGetter {
	private final ServerLevel level;
	private long cachedPos;
	@Nullable
	private ChunkAccess cached;

	/* the only chunks that may be read, null for all */
	@Nullable
	private final java.util.Set<Long> only;

	private PreparedTerrain(ServerLevel level, @Nullable java.util.Set<Long> only) {
		this.level = level;
		this.only = only;
	}

	/* reads only these chunks and only as they are: any other read, or a chunk that is not prepared, throws NotPrepared */
	static PreparedTerrain only(ServerLevel level, java.util.Set<Long> chunks) {
		return new PreparedTerrain(level, chunks);
	}

	/* a check needs terrain it was not given (PreparedTerrain.only) */
	static final class NotPrepared extends RuntimeException {
		private static final NotPrepared INSTANCE = new NotPrepared();

		private NotPrepared() {
			super("chunk not prepared", null, false, false);
		}
	}

	/* the level itself with the switch off (the original reads) */
	public static BlockGetter of(Level level) {
		return AWStructureStatics.backgroundAttemptChunks && level instanceof ServerLevel serverLevel ? new PreparedTerrain(serverLevel, null) : level;
	}

	/* the chunk when it can be read without making it full, else null */
	@Nullable
	private ChunkAccess chunkAt(BlockPos pos) {
		int x = pos.getX() >> 4;
		int z = pos.getZ() >> 4;
		long key = ChunkPos.asLong(x, z);
		if (cached == null || cachedPos != key) {
			cached = only != null && !only.contains(key) ? null : find(x, z);
			cachedPos = key;
		}
		if (cached == null && only != null) {
			throw NotPrepared.INSTANCE;
		}
		return cached;
	}

	@Nullable
	private ChunkAccess find(int x, int z) {
		ChunkAccess full = level.getChunkSource().getChunkNow(x, z);
		if (full != null) {
			return full;
		}
		for (int dx = -1; dx <= 1; dx++) {
			for (int dz = -1; dz <= 1; dz++) {
				if (!AttemptChunkPreparation.isGenerated(level, ChunkPos.asLong(x + dx, z + dz))) {
					return null;
				}
			}
		}
		ChunkHolder holder = level.getChunkSource().chunkMap.getVisibleChunkIfPresent(ChunkPos.asLong(x, z));
		return holder == null ? null : holder.getLatestChunk();
	}

	@Override
	public BlockState getBlockState(BlockPos pos) {
		ChunkAccess chunk = level.isOutsideBuildHeight(pos) ? null : chunkAt(pos);
		return chunk == null ? level.getBlockState(pos) : chunk.getBlockState(pos);
	}

	@Override
	public FluidState getFluidState(BlockPos pos) {
		return getBlockState(pos).getFluidState();
	}

	@Nullable
	@Override
	public BlockEntity getBlockEntity(BlockPos pos) {
		ChunkAccess chunk = level.isOutsideBuildHeight(pos) ? null : chunkAt(pos);
		return chunk == null ? level.getBlockEntity(pos) : chunk.getBlockEntity(pos);
	}

	@Override
	public int getHeight() {
		return level.getHeight();
	}

	@Override
	public int getMinBuildHeight() {
		return level.getMinBuildHeight();
	}
}
