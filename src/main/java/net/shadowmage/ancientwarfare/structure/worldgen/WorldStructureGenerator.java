package net.shadowmage.ancientwarfare.structure.worldgen;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.Fluids;
import net.shadowmage.ancientwarfare.structure.config.AWStructureStatics;
import net.shadowmage.ancientwarfare.core.gamedata.AWGameData;
import net.shadowmage.ancientwarfare.structure.AncientWarfareStructure;
import net.shadowmage.ancientwarfare.structure.gamedata.StructureEntry;
import net.shadowmage.ancientwarfare.structure.gamedata.StructureMap;
import net.shadowmage.ancientwarfare.structure.gamedata.TownMap;
import net.shadowmage.ancientwarfare.structure.registry.TerritorySettingRegistry;
import net.shadowmage.ancientwarfare.structure.template.StructureTemplate;
import net.shadowmage.ancientwarfare.structure.template.WorldGenStructureManager;
import net.shadowmage.ancientwarfare.structure.template.build.StructureBB;
import net.shadowmage.ancientwarfare.structure.template.build.StructureBuilderWorldGen;
import net.shadowmage.ancientwarfare.structure.worldgen.stats.PlacementRejectionReason;
import net.shadowmage.ancientwarfare.structure.worldgen.stats.WorldGenStatistics;

import java.util.ArrayList;
import java.util.List;
import java.util.Collection;
import java.util.Optional;
import java.util.Random;

/*
 * Port notes: 1.12 IWorldGenerator. generate() is called by WorldGenTickHandler for every newly generated chunk
 * (ChunkEvent.Load with isNewChunk, one tick later) instead of by the chunk generator; generateAt and the rest are
 * the 1.12 code. Static helpers: getTargetY (the 1.12 scan started at world.getActualHeight() and stopped above y 0;
 * it covers the whole build height now), sprinkleSnow and getStepNumber.
 */
public class WorldStructureGenerator {

	public static final WorldStructureGenerator INSTANCE = new WorldStructureGenerator();

	private static final int MAX_DISTANCE_WITHIN_CLUSTER = 150;

	private final Random rng;
	private boolean debugTerritoryBorders = false;
	//diagnostics (debug log of slow attempts): the template and result of the last attempt
	private String lastAttemptInfo = "";

	private WorldStructureGenerator() {
		rng = new Random();
	}

	public void generate(Random random, int chunkX, int chunkZ, Level world) {
		TerritoryManager.getTerritory(chunkX, chunkZ, world).ifPresent(territory -> {
			if (debugTerritoryBorders) {
				generateTerritoryBorders(chunkX, chunkZ, world, territory.getTerritoryId());
			}
			BlockPos cc = world.getSharedSpawnPos();
			double distSq = cc.distToCenterSqr((double) chunkX * 16, cc.getY(), (double) chunkZ * 16);
			if (AWStructureStatics.withinProtectionRange(distSq)) {
				return;
			}
			if (rng.nextFloat() < (AWStructureStatics.randomGenerationChance
					* TerritorySettingRegistry.getTerritorySettings(territory.getTerritoryName()).getStructureGenerationChanceMultiplier())) {
				WorldGenTickHandler.INSTANCE.addChunkForGeneration(world, chunkX, chunkZ);
			}
		});
	}

	/*
	 * 1.12 package private; public for the GameTests (the world generator entry point for one chunk)
	 */
	public String getLastAttemptInfo() {
		return lastAttemptInfo;
	}

	public void generateAt(int chunkX, int chunkZ, Level world) {
		lastAttemptInfo = "no template";
		long t1 = System.currentTimeMillis();
		long seed = (((long) chunkX) << 32) | (((long) chunkZ) & 0xffffffffL);
		rng.setSeed(seed);
		int x = chunkX * 16 + rng.nextInt(16);
		int z = chunkZ * 16 + rng.nextInt(16);
		BlockGetter terrain = PreparedTerrain.of(world);
		int y = getTargetY(terrain, x, z, false) + 1;
		if (y <= world.getMinBuildHeight()) { //1.12: y <= 0
			return;
		}

		TerritoryManager.getTerritory(chunkX, chunkZ, world).ifPresent(territory -> {
			Direction face = Direction.from2DDataValue(rng.nextInt(4));
			Optional<StructureTemplate> t = WorldGenStructureManager.INSTANCE.selectTemplateForGeneration(world, terrain, rng, x, y, z, face, territory);
			AncientWarfareStructure.LOG.debug("Template selection took: {} ms.", System.currentTimeMillis() - t1);
			if (!t.isPresent()) {
				return;
			}
			StructureTemplate template = t.get();
			lastAttemptInfo = template.name + " (selection " + (System.currentTimeMillis() - t1) + " ms)";
			StructureMap map = AWGameData.INSTANCE.getPerWorldData(world, StructureMap.class);

			if (attemptStructureGenerationAt(world, terrain, new BlockPos(x, y, z), face, template, map)) {
				lastAttemptInfo += " generated";
				territory.addClusterValue(template.getValidationSettings().getClusterValue());
				AncientWarfareStructure.LOG.info("Generated structure: {} at {}, {}, {}, time: {}ms", template.name, x, y, z, System.currentTimeMillis() - t1);
			}
		});
	}

	/*
	 * Improvement (not baseline, background_attempt_chunks): the chunks the first half of generateAt (spawn column, template
	 * selection) reads: the attempt's own chunk and, when harbor templates exist, the chunks within their reach (a harbor
	 * template's selection test reads a column in front of the position). Chunk positions as ChunkPos.toLong.
	 */
	public java.util.Set<Long> getSelectionChunks(int chunkX, int chunkZ) {
		java.util.Set<Long> chunks = new java.util.LinkedHashSet<>();
		int reach = WorldGenStructureManager.INSTANCE.getMaxHarborReach();
		addChunks(chunks, chunkX * 16 - reach, chunkZ * 16 - reach, chunkX * 16 + 15 + reach, chunkZ * 16 + 15 + reach);
		return chunks;
	}

	/*
	 * Improvement (not baseline, background_attempt_chunks): a dry run of the first half of generateAt (the same seed,
	 * position, facing and template selection, with an rng of its own and the statistics switched off, so nothing
	 * changes) that returns the chunks the whole attempt will read: the selection chunks, the spawn column and, when a
	 * template is selected, the area getAdjustedSpawnY and validatePlacement read (bounding box plus border; only the
	 * border ring for validators that read nothing else). The selection chunks must be loaded (or prepared) before this
	 * is called, as it reads them.
	 * A large site first asks for the chunks of a few border columns only; when these refuse it, that is all it needs.
	 */
	public java.util.Set<Long> planAttemptChunks(int chunkX, int chunkZ, Level world, AttemptChunkPreparation preparation) {
		java.util.Set<Long> chunks = getSelectionChunks(chunkX, chunkZ);
		long seed = (((long) chunkX) << 32) | (((long) chunkZ) & 0xffffffffL);
		Random dry = new Random(seed);
		int x = chunkX * 16 + dry.nextInt(16);
		int z = chunkZ * 16 + dry.nextInt(16);
		BlockGetter terrain = PreparedTerrain.of(world);
		int y = getTargetY(terrain, x, z, false) + 1;
		if (y <= world.getMinBuildHeight()) {
			return chunks;
		}
		Optional<Territory> territory = TerritoryManager.getTerritory(chunkX, chunkZ, world);
		if (territory.isEmpty()) {
			return chunks;
		}
		Direction face = Direction.from2DDataValue(dry.nextInt(4));
		Optional<StructureTemplate> t;
		WorldGenStatistics.setSuppressed(true);
		try {
			t = WorldGenStructureManager.INSTANCE.selectTemplateForGeneration(world, terrain, dry, x, y, z, face, territory.get());
		}
		finally {
			WorldGenStatistics.setSuppressed(false);
		}
		if (t.isEmpty()) {
			return chunks;
		}
		StructureTemplate template = t.get();
		StructureBB bb = new StructureBB(new BlockPos(x, y, z), face, template.getSize(), template.getOffset());
		int border = Math.max(0, template.getValidationSettings().getBorderSize());
		int minX = bb.min.getX() - border;
		int minZ = bb.min.getZ() - border;
		int maxX = bb.max.getX() + border;
		int maxZ = bb.max.getZ() + border;
		if (template.getValidationSettings().readsBorderRingOnly()) {
			addChunks(chunks, minX, minZ, maxX, minZ);
			addChunks(chunks, minX, maxZ, maxX, maxZ);
			addChunks(chunks, minX, minZ, minX, maxZ);
			addChunks(chunks, maxX, minZ, maxX, maxZ);
		} else {
			addChunks(chunks, minX, minZ, maxX, maxZ);
		}
		//getAdjustedSpawnY reads the spawn column (underground, underwater) or the column in front of it (harbor)
		BlockPos front = new BlockPos(x, y, z).relative(face, template.getOffset().getZ());
		addChunks(chunks, front.getX(), front.getZ(), front.getX(), front.getZ());
		if (template.getValidationSettings().canRefuseEarly() && world instanceof net.minecraft.server.level.ServerLevel level && !AttemptChunkPreparation.areGenerated(level, chunks)) {
			java.util.Set<Long> first = getSelectionChunks(chunkX, chunkZ);
			addChunks(first, front.getX(), front.getZ(), front.getX(), front.getZ());
			return firstChunks(level, chunks, first, new BlockPos(x, y, z), face, template, bb, preparation);
		}
		return chunks;
	}

	/*
	 * The checks of the attempt, run as far as the chunks of the border samples allow (StructureValidator.getBorderSamples,
	 * the columns validateBorderBlocks reads first). Refused there: the attempt runs with what is there and is refused at
	 * the same column. Not refused: all chunks are needed. A site of few chunks asks for all of them at once.
	 */
	private java.util.Set<Long> firstChunks(net.minecraft.server.level.ServerLevel level, java.util.Set<Long> all, java.util.Set<Long> first, BlockPos pos, Direction face, StructureTemplate template, StructureBB bb,
			AttemptChunkPreparation preparation) {
		java.util.Set<Long> samples = new java.util.LinkedHashSet<>(first);
		for (int[] column : template.getValidationSettings().getBorderSamples(bb)) {
			addChunks(samples, column[0], column[1], column[0], column[1]);
		}
		if (samples.size() * 2 > all.size()) {
			return all;
		}
		WorldGenStatistics.setSuppressed(true);
		try {
			BlockGetter prepared = PreparedTerrain.only(level, samples);
			int y = template.getValidationSettings().getAdjustedSpawnY(level, prepared, pos.getX(), pos.getY(), pos.getZ(), face, template, bb);
			BlockPos adjusted = new BlockPos(pos.getX(), y, pos.getZ());
			StructureBB box = new StructureBB(bb.min.above(y - pos.getY()), bb.max.above(y - pos.getY()));
			if (neighbourWithinReach(level, adjusted, box, template)
					|| !template.getValidationSettings().validatePlacement(level, prepared, adjusted.getX(), y, adjusted.getZ(), face, template, box)) {
				preparation.refusedEarly();
				return first;
			}
			return all;
		}
		catch (PreparedTerrain.NotPrepared missing) {
			//the samples are generated and pass: the rest is needed
			return AttemptChunkPreparation.areGenerated(level, samples) ? all : samples;
		}
		finally {
			WorldGenStatistics.setSuppressed(false);
		}
	}

	private static void addChunks(java.util.Set<Long> chunks, int minX, int minZ, int maxX, int maxZ) {
		for (int cx = minX >> 4; cx <= maxX >> 4; cx++) {
			for (int cz = minZ >> 4; cz <= maxZ >> 4; cz++) {
				chunks.add(net.minecraft.world.level.ChunkPos.asLong(cx, cz));
			}
		}
	}

	private void generateTerritoryBorders(int chunkX, int chunkZ, Level world, String territoryId) {
		ITerritoryData territoryData = TerritoryData.get(world);
		if (territoryData.isDifferentTerritory(territoryId, chunkX - 1, chunkZ)) {
			for (int z = chunkZ * 16 + 1; z < (chunkZ * 16 + 15); z++) {
				int x = chunkX * 16 + 1;
				world.setBlock(new BlockPos(x, WorldStructureGenerator.getTargetY(world, x, z, false), z), Blocks.WHITE_CONCRETE.defaultBlockState(), 2);
			}
		}

		if (territoryData.isDifferentTerritory(territoryId, chunkX + 1, chunkZ)) {
			for (int z = chunkZ * 16 + 1; z < (chunkZ * 16 + 15); z++) {
				int x = chunkX * 16 + 14;
				world.setBlock(new BlockPos(x, WorldStructureGenerator.getTargetY(world, x, z, false), z), Blocks.WHITE_CONCRETE.defaultBlockState(), 2);
			}
		}

		if (territoryData.isDifferentTerritory(territoryId, chunkX, chunkZ - 1)) {
			for (int x = chunkX * 16 + 1; x < (chunkX * 16 + 15); x++) {
				int z = chunkZ * 16 + 1;
				world.setBlock(new BlockPos(x, WorldStructureGenerator.getTargetY(world, x, z, false), z), Blocks.WHITE_CONCRETE.defaultBlockState(), 2);
			}
		}

		if (territoryData.isDifferentTerritory(territoryId, chunkX, chunkZ + 1)) {
			for (int x = chunkX * 16 + 1; x < (chunkX * 16 + 15); x++) {
				int z = chunkZ * 16 + 14;
				world.setBlock(new BlockPos(x, WorldStructureGenerator.getTargetY(world, x, z, false), z), Blocks.WHITE_CONCRETE.defaultBlockState(), 2);
			}
		}
	}

	public static int getTargetY(BlockGetter world, int x, int z, boolean skipWater) {
		return getTargetY(world, x, z, skipWater, world.getMaxBuildHeight());
	}

	public static int getTargetY(BlockGetter world, int x, int z, boolean skipWater, int startAtY) {
		for (int y = startAtY; y > world.getMinBuildHeight(); y--) {
			BlockState state = world.getBlockState(new BlockPos(x, y, z));
			if (AWStructureStatics.isSkippable(state) || AWStructureStatics.isSnowOnSkippable(state, world.getBlockState(new BlockPos(x, y - 1, z))) || skipWater && (state.is(Blocks.WATER) || state.getFluidState().is(Fluids.FLOWING_WATER))) {
				continue;
			}
			return y;
		}
		return -1;
	}

	public static void sprinkleSnow(Level world, StructureBB bb, int border) {
		BlockPos p1 = bb.min.offset(-border, 0, -border);
		BlockPos p2 = bb.max.offset(border, 0, border);
		for (int x = p1.getX(); x <= p2.getX(); x++) {
			for (int z = p1.getZ(); z <= p2.getZ(); z++) {
				int y = world.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, new BlockPos(x, 1, z)).getY() - 1;
				BlockPos pos = new BlockPos(x, y, z);
				if (p2.getY() >= y && y > world.getMinBuildHeight() && world.getBiome(pos.above()).value().shouldSnow(world, pos.above())) {
					BlockState state = world.getBlockState(pos);
					if (!state.isAir() && state.isFaceSturdy(world, pos, Direction.UP)) {
						world.setBlockAndUpdate(pos.above(), Blocks.SNOW.defaultBlockState());
					}
				}
			}
		}
	}

	/*
	 * Improvement (not baseline, budgeted_placement): sprinkleSnow above as units, one per column in the same order.
	 * sprinkleSnow is unchanged and stays the 1.12 path.
	 */
	public static java.util.List<Runnable> sprinkleSnowUnits(Level world, StructureBB bb, int border) {
		BlockPos p1 = bb.min.offset(-border, 0, -border);
		BlockPos p2 = bb.max.offset(border, 0, border);
		java.util.List<Runnable> units = new java.util.ArrayList<>();
		for (int x = p1.getX(); x <= p2.getX(); x++) {
			for (int z = p1.getZ(); z <= p2.getZ(); z++) {
				int cx = x;
				int cz = z;
				units.add(() -> {
					int y = world.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, new BlockPos(cx, 1, cz)).getY() - 1;
					BlockPos pos = new BlockPos(cx, y, cz);
					if (p2.getY() >= y && y > world.getMinBuildHeight() && world.getBiome(pos.above()).value().shouldSnow(world, pos.above())) {
						BlockState state = world.getBlockState(pos);
						if (!state.isAir() && state.isFaceSturdy(world, pos, Direction.UP)) {
							world.setBlockAndUpdate(pos.above(), Blocks.SNOW.defaultBlockState());
						}
					}
				});
			}
		}
		return units;
	}

	public static int getStepNumber(int x, int z, int minX, int maxX, int minZ, int maxZ) {
		int steps = 0;
		if (x < minX - 1) {
			steps += (minX - 1) - x;
		} else if (x > maxX + 1) {
			steps += x - (maxX + 1);
		}
		if (z < minZ - 1) {
			steps += (minZ - 1) - z;
		} else if (z > maxZ + 1) {
			steps += z - (maxZ + 1);
		}
		return steps;
	}

	private boolean attemptStructureGenerationAt(Level world, BlockGetter terrain, BlockPos pos, Direction face, StructureTemplate template, StructureMap map) {
		long t1 = System.currentTimeMillis();
		int prevY = pos.getY();
		StructureBB bb = new StructureBB(pos, face, template.getSize(), template.getOffset());
		int y = template.getValidationSettings().getAdjustedSpawnY(world, terrain, pos.getX(), pos.getY(), pos.getZ(), face, template, bb);
		pos = new BlockPos(pos.getX(), y, pos.getZ());
		bb.min = bb.min.above(y - prevY);
		bb.max = bb.max.above(y - prevY);
		int xs = bb.getXSize();
		int zs = bb.getZSize();
		int size = ((Math.max(xs, zs)) / 16) + 3;
		if (structureWithinMinDistance(world, pos, bb)) {
			WorldGenStatistics.addStructurePlacementRejection(template.name, PlacementRejectionReason.STRUCTURE_MIN_DISTANCE);
			WorldGenDetailedLogHelper.log("Structure \"{}\" failed placement, because a structure lies within structure_min_distance of its bounding box {}", () -> template.name, () -> bb);
			return false;
		}
		if (!checkOtherStructureCrossAndCloseness(world, pos, map, bb, size, structureCheckBox(world, bb, template))) {
			WorldGenStatistics.addStructurePlacementRejection(template.name, PlacementRejectionReason.STRUCTURE_BB_OVERLAP);
			WorldGenDetailedLogHelper.log("Structure \"{}\" failed placement, because its bounding box {} intersects an existing structure", () -> template.name, () -> bb);
			return false;
		}

		TownMap townMap = AWGameData.INSTANCE.getPerWorldData(world, TownMap.class);
		if (townMap.intersectsWithTown(townCheckBox(world, bb, template))) {
			WorldGenStatistics.addStructurePlacementRejection(template.name, PlacementRejectionReason.TOWN_BB_OVERLAP);
			WorldGenDetailedLogHelper.log("Structure \"{}\" failed placement, because its bounding box {} intersects an existing town", () -> template.name, () -> bb);
			return false;
		}
		if (template.getValidationSettings().validatePlacement(world, terrain, pos.getX(), pos.getY(), pos.getZ(), face, template, bb)) {
			WorldGenStatistics.addStructureGeneratedInfo(template.name, world, pos);
			AncientWarfareStructure.LOG.debug("Validation took: {} ms", System.currentTimeMillis() - t1);
			generateStructureAt(world, pos, face, template, map);
			return true;
		}
		return false;
	}

	/* a copy of bb grown by reach on each side (x and z); bb itself for 0 */
	public static StructureBB grown(StructureBB bb, int reach) {
		return reach <= 0 ? bb : new StructureBB(bb.min, bb.max).expand(reach, 0, reach);
	}

	/*
	 * the box the structure overlap check uses: bb grown by the reach in x and z. When the site's preparation reaches
	 * above and below its own box (StructureValidator.worldGenReachIsFullHeight: the blend fills from the ground up and
	 * the cut clears up to 50 over the top), it also spans the full build height, so a neighbour in the valley below or
	 * on the bank above is seen. Otherwise the old box (bb grown by the template border).
	 */
	public static StructureBB structureCheckBox(Level world, StructureBB bb, StructureTemplate template) {
		return fullHeight(world, grown(bb, template.getValidationSettings().getWorldGenReach()), template);
	}

	/* the box the town check uses, the same way (the bare bb when both new world-gen keys are off) */
	public static StructureBB townCheckBox(Level world, StructureBB bb, StructureTemplate template) {
		return fullHeight(world, grown(bb, template.getValidationSettings().getWorldGenTownReach()), template);
	}

	private static StructureBB fullHeight(Level world, StructureBB box, StructureTemplate template) {
		if (!template.getValidationSettings().worldGenReachIsFullHeight()) {
			return box;
		}
		return new StructureBB(new BlockPos(box.min.getX(), world.getMinBuildHeight(), box.min.getZ()), new BlockPos(box.max.getX(), world.getMaxBuildHeight(), box.max.getZ()));
	}

	/*
	 * world generation: true when an existing structure lies within reach of bb, or a town within townReach. The reach is
	 * how far the site's preparation changes the world (StructureValidator.getWorldGenReach), so it never writes into a
	 * neighbour.
	 */
	public static boolean neighbourWithinReach(Level world, BlockPos pos, StructureBB bb, StructureTemplate template) {
		if (structureWithinMinDistance(world, pos, bb)) {
			return true;
		}
		int size = ((Math.max(bb.getXSize(), bb.getZSize())) / 16) + 3;
		StructureBB checked = structureCheckBox(world, bb, template);
		for (StructureEntry entry : StructureMap.get(world).getEntriesNear(world, pos.getX(), pos.getZ(), size, true, new ArrayList<>())) {
			if (checked.intersects(entry.getBB())) {
				return true;
			}
		}
		return AWGameData.INSTANCE.getPerWorldData(world, TownMap.class).intersectsWithTown(townCheckBox(world, bb, template));
	}

	/*
	 * world generation of single structures (structure_min_distance > 0): true when an existing structure's box lies
	 * within that many blocks of bb in x or z, at any height. The search covers bb plus the distance, and getEntriesNear
	 * adds the largest generated structure's size, so a wide neighbour keyed far away is found edge to edge. A town or
	 * capital is one structure entry with its town area's box (WorldTownGenerator.generate), and the same box is in the
	 * TownMap: such entries are skipped, the distance to a town stays the town check's reach. Separate from the overlap
	 * and cluster check, which stay as they are. With 0 it returns at once.
	 */
	public static boolean structureWithinMinDistance(Level world, BlockPos pos, StructureBB bb) {
		int distance = AWStructureStatics.structureMinDistance;
		if (distance <= 0) {
			return false;
		}
		StructureBB grown = grown(bb, distance);
		StructureBB box = new StructureBB(new BlockPos(grown.min.getX(), world.getMinBuildHeight(), grown.min.getZ()), new BlockPos(grown.max.getX(), world.getMaxBuildHeight(), grown.max.getZ()));
		int radius = (Math.max(bb.getXSize(), bb.getZSize()) + distance) / 16 + 3;
		List<StructureBB> towns = null;
		for (StructureEntry entry : StructureMap.get(world).getEntriesNear(world, pos.getX(), pos.getZ(), radius, true, new ArrayList<>())) {
			if (box.intersects(entry.getBB())) {
				if (towns == null) {
					towns = AWGameData.INSTANCE.getPerWorldData(world, TownMap.class).getTownBoxes();
				}
				if (!isTownEntry(entry, towns)) {
					return true;
				}
			}
		}
		return false;
	}

	/* the structure entry of a town or capital: its box is a town area box of the TownMap */
	private static boolean isTownEntry(StructureEntry entry, List<StructureBB> towns) {
		for (StructureBB town : towns) {
			if (town.equals(entry.getBB().min, entry.getBB().max)) {
				return true;
			}
		}
		return false;
	}

	private boolean checkOtherStructureCrossAndCloseness(Level world, BlockPos pos, StructureMap map, StructureBB bb, int size, StructureBB bbWithBorder) {
		Collection<StructureEntry> bbCheckList = map.getEntriesNear(world, pos.getX(), pos.getZ(), size, true, new ArrayList<>());
		double maxDistance = 0;
		for (StructureEntry entry : bbCheckList) {
			if (bbWithBorder.intersects(entry.getBB())) {
				return false;
			}
			double distance = bb.getDistanceTo(entry.getBB());
			if (distance < MAX_DISTANCE_WITHIN_CLUSTER && distance > maxDistance) {
				maxDistance = distance;
			}
		}
		return !(maxDistance > 30 && world.random.nextFloat() * (MAX_DISTANCE_WITHIN_CLUSTER - maxDistance) > 30);
	}

	private void generateStructureAt(Level world, BlockPos pos, Direction face, StructureTemplate template, StructureMap map) {
		map.setGeneratedAt(world, pos.getX(), pos.getZ(), new StructureEntry(pos.getX(), pos.getY(), pos.getZ(), face, template), template.getValidationSettings().isUnique());
		WorldGenTickHandler.INSTANCE.addStructureForGeneration(new StructureBuilderWorldGen(world, template, face, pos));
	}

}
