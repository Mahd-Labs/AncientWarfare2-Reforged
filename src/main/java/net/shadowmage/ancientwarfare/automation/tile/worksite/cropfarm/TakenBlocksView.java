package net.shadowmage.ancientwarfare.automation.tile.worksite.cropfarm;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.flag.FeatureFlagSet;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.border.WorldBorder;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;

import javax.annotation.Nullable;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/*
 * A read-only view of a level in which some positions are already taken out: they read as the block their fluid leaves
 * behind (air, or water for a waterlogged crop) and have no block entity. Everything else is the level as it is. Used
 * to ask a block whether it could still stand without the one below, without changing the world.
 */
final class TakenBlocksView implements LevelReader {
	private final Level level;
	private final Set<BlockPos> taken = new HashSet<>();

	TakenBlocksView(Level level) {
		this.level = level;
	}

	void take(BlockPos pos) {
		taken.add(pos.immutable());
	}

	@Override
	public BlockState getBlockState(BlockPos pos) {
		return taken.contains(pos) ? level.getFluidState(pos).createLegacyBlock() : level.getBlockState(pos);
	}

	@Override
	public FluidState getFluidState(BlockPos pos) {
		return level.getFluidState(pos);
	}

	@Nullable
	@Override
	public BlockEntity getBlockEntity(BlockPos pos) {
		return taken.contains(pos) ? null : level.getBlockEntity(pos);
	}

	@Nullable
	@Override
	public ChunkAccess getChunk(int x, int z, ChunkStatus status, boolean require) {
		return level.getChunk(x, z, status, require);
	}

	@Override
	@Deprecated
	public boolean hasChunk(int x, int z) {
		return level.hasChunk(x, z);
	}

	@Override
	public int getHeight(Heightmap.Types type, int x, int z) {
		return level.getHeight(type, x, z);
	}

	@Override
	public int getSkyDarken() {
		return level.getSkyDarken();
	}

	@Override
	public BiomeManager getBiomeManager() {
		return level.getBiomeManager();
	}

	@Override
	public Holder<Biome> getUncachedNoiseBiome(int x, int y, int z) {
		return level.getUncachedNoiseBiome(x, y, z);
	}

	@Override
	public boolean isClientSide() {
		return level.isClientSide();
	}

	@Override
	@Deprecated
	public int getSeaLevel() {
		return level.getSeaLevel();
	}

	@Override
	public DimensionType dimensionType() {
		return level.dimensionType();
	}

	@Override
	public RegistryAccess registryAccess() {
		return level.registryAccess();
	}

	@Override
	public FeatureFlagSet enabledFeatures() {
		return level.enabledFeatures();
	}

	@Override
	public float getShade(Direction direction, boolean shade) {
		return level.getShade(direction, shade);
	}

	@Override
	public LevelLightEngine getLightEngine() {
		return level.getLightEngine();
	}

	@Override
	public WorldBorder getWorldBorder() {
		return level.getWorldBorder();
	}

	@Override
	public List<VoxelShape> getEntityCollisions(@Nullable Entity entity, AABB area) {
		return level.getEntityCollisions(entity, area);
	}
}
