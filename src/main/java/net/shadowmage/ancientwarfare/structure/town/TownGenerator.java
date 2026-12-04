package net.shadowmage.ancientwarfare.structure.town;

import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.shadowmage.ancientwarfare.structure.AncientWarfareStructure;
import net.shadowmage.ancientwarfare.structure.template.StructureTemplate;
import net.shadowmage.ancientwarfare.structure.template.StructureTemplateManager;
import net.shadowmage.ancientwarfare.structure.template.build.StructureBB;
import net.shadowmage.ancientwarfare.structure.util.BiomeChanger;

import net.shadowmage.ancientwarfare.structure.town.TownTemplate.TownStructureEntry;
import net.shadowmage.ancientwarfare.structure.worldgen.WorldGenTickHandler;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/*
 * Responsible for constructing the town -- leveling the area, placing the structures, constructing walls
 *
 * @author Shadowmage
 */
public class TownGenerator {

	public final TownTemplate template;
	public final Level world;
	public final Random rng;
	public final PseudoNonRepeatingIntRandom nonRepeatingRng;
	final StructureBB maximalBounds;
	final StructureBB exteriorBounds;//maximal, shrunk by borderSize (16 blocks), maximal area encompassing extents of exterior buffer zone
	final StructureBB wallsBounds;//exterior shrunk by exteriorSize (configurable), maximal area encompassing extents of walls
	final StructureBB townBounds;//walls shrunk by wallSize (configurable), town generation area
	final TownPartQuadrant[] quadrants = new TownPartQuadrant[4];
	final TownPartQuadrant[] externalQuadrants = new TownPartQuadrant[8];//may be null refs if no exterior area is denoted
	final List<StructureTemplate> uniqueTemplatesToGenerate = new ArrayList<>();//depleted as used
	final List<StructureTemplate> mainTemplatesToGenerate = new ArrayList<>();//depleted as used
	final List<StructureTemplate> houseTemplatesToGenerate = new ArrayList<>();//weighted list
	final List<StructureTemplate> cosmeticTemplatesToGenerate = new ArrayList<>();//weighted list
	final List<StructureTemplate> exteriorTemplatesToGenerate = new ArrayList<>();//weighted list
	final List<BlockPos> structureDoors = new ArrayList<>();//list of all positions for generated doors.  used during lamp-post generation to not generate directly in front of a door
	/* every structure queued for this town, in queue order: what the capital hall placement looks up */
	public final List<PlacedPiece> placedPieces = new ArrayList<>();
	/* run after the town's last generation step (TownGeneratorStructures); /awtown generate reports with it */
	@javax.annotation.Nullable
	public Runnable onBuilt;
	/* every wall and corner section queued for this town, by template name, in queue order (a pattern spot whose id names no wall stays empty and is not listed) */
	public final List<String> wallPieces = new ArrayList<>();
	/* the content mapping origin of every structure queued for this town (walls, lamps, pieces): its centre */
	public final List<BlockPos> queuedContentOrigins = new ArrayList<>();

	/* queues one structure of the town; its content mapping picks are keyed on the town centre (one pick per town) */
	void queuePiece(net.shadowmage.ancientwarfare.structure.template.build.StructureBuilder builder) {
		builder.withContentOrigin(townCentre());
		queuedContentOrigins.add(builder.contentOrigin());
		net.shadowmage.ancientwarfare.structure.worldgen.WorldGenTickHandler.INSTANCE.addStructureForGeneration(builder);
	}

	/*
	 * A structure queued for the town: template name, its box and turns exactly as the StructureBuilder gets them,
	 * the template size, its door (the column of its build key, as in structureDoors, at the town's ground level:
	 * a build key lies below ground when the template has a cellar), the face it was built towards and whether it
	 * was the town's unique building.
	 */
	public record PlacedPiece(String template, StructureBB bb, int turns, net.minecraft.core.Vec3i size, BlockPos door, net.minecraft.core.Direction face, boolean unique) {}

	/* the centre of the town area at the town's ground level */
	public BlockPos townCentre() {
		return new BlockPos(townBounds.getCenterX(), townBounds.min.getY(), townBounds.getCenterZ());
	}

	//public for the GameTests (budgeted town preparation)
	public TownGenerator(Level world, TownBoundingArea area, TownTemplate template) {
		this.world = world;
		this.template = template;
		long seed = (area.getCenterX() << 16) | area.getCenterZ();
		rng = new Random(seed);
		nonRepeatingRng = new PseudoNonRepeatingIntRandom(seed);

		int y1 = area.getSurfaceY() + 1;
		int y2 = y1 + 20;

		area.wallSize = template.getWallSize();
		area.exteriorSize = template.getExteriorSize();

		maximalBounds = new StructureBB(area.getBlockMinX(), y1, area.getBlockMinZ(), area.getBlockMaxX(), y2, area.getBlockMaxZ());
		exteriorBounds = new StructureBB(area.getExteriorMinX(), y1, area.getExteriorMinZ(), area.getExteriorMaxX(), y2, area.getExteriorMaxZ());
		wallsBounds = new StructureBB(area.getWallMinX(), y1, area.getWallMinZ(), area.getWallMaxX(), y2, area.getWallMaxZ());
		townBounds = new StructureBB(area.getTownMinX(), y1, area.getTownMinZ(), area.getTownMaxX(), y2, area.getTownMaxZ());
	}

	/*
	 * Call this to initialize and start the generation of the town
	 */
	public void generate() {
		AncientWarfareStructure.LOG.info("Generating town at: {} : {}", townBounds.getCenterX(), townBounds.getCenterZ());
		determineStructuresToGenerate();
		//budgeted_placement (improvement): the terrain preparation is worked off over several ticks, then the rest
		if (WorldGenTickHandler.INSTANCE.isTownPreparationBudgeted(world)) {
			WorldGenTickHandler.INSTANCE.addTownPreparation(world, maximalBounds, template.getTownTypeName(), prepareTerrainSteps().then(this::generateAfterPreparation));
			return;
		}
		changeBiome(exteriorBounds);
		TownGeneratorBorders.generateBorders(world, exteriorBounds);
		TownGeneratorBorders.levelTownArea(world, exteriorBounds);

		generateAfterPreparation();
	}

	/*
	 * Improvement (not baseline, budgeted_placement): the terrain preparation of generate (biome, borders, levelling)
	 * as resumable steps, the same loops in the same order. The original calls in generate are unchanged.
	 */
	public net.shadowmage.ancientwarfare.structure.template.build.ResumableSteps prepareTerrainSteps() {
		return new net.shadowmage.ancientwarfare.structure.template.build.ResumableSteps()
				.thenSteps(this::changeBiomeSteps)
				.thenSteps(() -> TownGeneratorBorders.generateBordersSteps(world, exteriorBounds))
				.thenSteps(() -> TownGeneratorBorders.levelTownAreaSteps(world, exteriorBounds));
	}

	/* the terrain preparation of generate at once (the original calls; for the GameTests) */
	public void prepareTerrain() {
		changeBiome(exteriorBounds);
		TownGeneratorBorders.generateBorders(world, exteriorBounds);
		TownGeneratorBorders.levelTownArea(world, exteriorBounds);
	}

	/* the wall's length in 16-block sections along x and along z, as generateWalls counts them */
	public int getWallChunkWidth() {
		return (wallsBounds.max.getX() - wallsBounds.min.getX() + 1) / 16;
	}

	public int getWallChunkLength() {
		return (wallsBounds.max.getZ() - wallsBounds.min.getZ() + 1) / 16;
	}

	public StructureBB getMaximalBounds() {
		return maximalBounds;
	}

	public StructureBB getExteriorBounds() {
		return exteriorBounds;
	}

	private net.shadowmage.ancientwarfare.structure.template.build.ResumableSteps changeBiomeSteps() {
		java.util.Optional<BiomeChanger> changer = template.getBiomeReplacement().flatMap(biomeRegistryName -> BiomeChanger.create(world, biomeRegistryName));
		if (changer.isEmpty()) {
			return new net.shadowmage.ancientwarfare.structure.template.build.ResumableSteps();
		}
		BlockPos minPos = exteriorBounds.min;
		BlockPos maxPos = new BlockPos(exteriorBounds.max.getX(), exteriorBounds.min.getY(), exteriorBounds.max.getZ());
		return new net.shadowmage.ancientwarfare.structure.template.build.ResumableSteps()
				.thenEach(() -> BlockPos.betweenClosed(minPos, maxPos), pos -> () -> changer.get().addColumn(pos), 256)
				.thenSteps(() -> changer.get().applySteps());
	}

	private void generateAfterPreparation() {
		generateGrid();
		TownGeneratorWalls.generateWalls(world, this, template, rng);
		WorldGenTickHandler.INSTANCE.addStructureGenCallback(new WorldGenTickHandler.StructureTicket() {
			@Override
			public void call() {
				generateRoads();
				TownGeneratorStructures.generateStructures(TownGenerator.this);
			}

			@Override
			public int getBlocksToGenerate() {
				return 100;
			}
		});
	}

	private void changeBiome(StructureBB bb) {
		template.getBiomeReplacement().flatMap(biomeRegistryName -> BiomeChanger.create(world, biomeRegistryName)).ifPresent(changer -> {
			BlockPos minPos = bb.min;
			BlockPos maxPos = new BlockPos(bb.max.getX(), bb.min.getY(), bb.max.getZ());
			BlockPos.betweenClosed(minPos, maxPos).forEach(changer::addColumn);
			changer.apply();
		});
	}

	void generateVillagers() {
		float villagers = template.getRandomVillagersPerChunk();
		if (villagers > 0)//at least a chance to generate a villager per-chunk
		{
			int wholeVillagersPerChunk = 0;
			while (villagers > 1) {
				wholeVillagersPerChunk++;
				villagers--;
			}

			//now, for each chunk within town bounds, attempt to add wholeVillagers + partial chance for additional villager
			int x = townBounds.min.getX();
			int y = townBounds.min.getY();//surface height?
			int z = townBounds.min.getZ();

			for (int bx = x; bx < x + townBounds.getXSize(); bx += 16) {
				for (int bz = z; bz < z + townBounds.getZSize(); bz += 16) {
					for (int i = 0; i < wholeVillagersPerChunk; i++) {
						spawnVillager(bx, y, bz);
					}
					if (rng.nextFloat() < villagers) {
						spawnVillager(bx, y, bz);
					}
				}
			}
		}
	}

	private void spawnVillager(int minX, int y, int minZ) {
		BlockPos pos = new BlockPos(minX, y, minZ);
		if (!(world instanceof ServerLevel)) {
			return;
		}
		Villager villager = EntityType.VILLAGER.create(world);
		if (villager == null) {
			return;
		}
		for (int i = 0; i < 10; i++) {
			int x = minX + rng.nextInt(16);
			int z = minZ + rng.nextInt(16);
			pos = new BlockPos(x, y, z);
			if (world.isEmptyBlock(pos) && world.isEmptyBlock(pos.above()) && world.getBlockState(pos.below()).isFaceSturdy(world, pos.below(), net.minecraft.core.Direction.UP)) {
				villager.setPos(x + 0.5d, y, z + 0.5d);
				villager.finalizeSpawn((ServerLevel) world, world.getCurrentDifficultyAt(pos), MobSpawnType.STRUCTURE, null);
				world.addFreshEntity(villager);
				return;
			}
		}
	}

	/*
	 * add initial generation entries to list of structures to attempt to generate
	 */
	private void determineStructuresToGenerate() {
		for (TownStructureEntry e : template.getUniqueStructureEntries()) {
			StructureTemplateManager.getTemplate(e.templateName).ifPresent(uniqueTemplatesToGenerate::add);
		}

		for (TownStructureEntry e : template.getMainStructureEntries()) {
			StructureTemplateManager.getTemplate(e.templateName).ifPresent(mainTemplatesToGenerate::add);
		}

		for (TownStructureEntry e : template.getHouseStructureEntries()) {
			StructureTemplateManager.getTemplate(e.templateName).ifPresent(t -> {
				for (int i = 0; i < e.min; i++) {
					houseTemplatesToGenerate.add(t);
				}
			});
		}

		for (TownStructureEntry e : template.getCosmeticEntries()) {
			StructureTemplateManager.getTemplate(e.templateName).ifPresent(t -> {
				for (int i = 0; i < e.min; i++) {
					cosmeticTemplatesToGenerate.add(t);
				}
			});
		}

		for (TownStructureEntry e : template.getExteriorStructureEntries()) {
			StructureTemplateManager.getTemplate(e.templateName).ifPresent(t -> {
				for (int i = 0; i < e.min; i++) {
					exteriorTemplatesToGenerate.add(t);
				}
			});
		}
	}

	/*
	 * Splits up the town into four quadrants<br>
	 * quadrants into blocks<br>
	 * and blocks into plots<br>
	 */
	private void generateGrid() {
		final int centerX = maximalBounds.getCenterX();
		final int centerZ = maximalBounds.getCenterZ();
		final int y1 = townBounds.min.getY();
		final int y2 = townBounds.max.getY();

		StructureBB bb;
		TownPartQuadrant tq;
		boolean[] roadBorders;

		//northwest quadrant, pre-shrunk for road borders
		roadBorders = new boolean[] {true, false, false, true};
		bb = new StructureBB(new BlockPos(townBounds.min.getX(), y1, townBounds.min.getZ()), new BlockPos(centerX - 2, y2, centerZ - 2));
		tq = new TownPartQuadrant(Direction.WEST, Direction.NORTH, bb, roadBorders, this);
		tq.subdivide(template.getTownBlockSize(), template.getTownPlotSize(), true);
		quadrants[0] = tq;

		//northeast quadrant
		roadBorders = new boolean[] {true, true, false, false};
		bb = new StructureBB(new BlockPos(centerX + 1, y1, townBounds.min.getZ()), new BlockPos(townBounds.max.getX(), y2, centerZ - 2));
		tq = new TownPartQuadrant(Direction.EAST, Direction.NORTH, bb, roadBorders, this);
		tq.subdivide(template.getTownBlockSize(), template.getTownPlotSize(), true);
		quadrants[1] = tq;

		//southeast quadrant
		roadBorders = new boolean[] {false, true, true, false};
		bb = new StructureBB(new BlockPos(centerX + 1, y1, centerZ + 1), new BlockPos(townBounds.max.getX(), y2, townBounds.max.getZ()));
		tq = new TownPartQuadrant(Direction.EAST, Direction.SOUTH, bb, roadBorders, this);
		tq.subdivide(template.getTownBlockSize(), template.getTownPlotSize(), true);
		quadrants[2] = tq;

		//southwest quadrant
		roadBorders = new boolean[] {false, false, true, true};
		bb = new StructureBB(new BlockPos(townBounds.min.getX(), y1, centerZ + 1), new BlockPos(centerX - 2, y2, townBounds.max.getZ()));
		tq = new TownPartQuadrant(Direction.WEST, Direction.SOUTH, bb, roadBorders, this);
		tq.subdivide(template.getTownBlockSize(), template.getTownPlotSize(), true);
		quadrants[3] = tq;

		if (template.getExteriorSize() > 0) {
			generateExteriorGrid();
		}
	}

	/*
	 * Splits any exterior buffer zone into 8 not-quite-quadrants, and those further down into blocks and plots
	 */
	private void generateExteriorGrid() {
		StructureBB bb;
		boolean[] roadBorders;
		int centerX = maximalBounds.getCenterX();
		int centerZ = maximalBounds.getCenterZ();

		int minX;
		int minY;
		int minZ;
		int maxX;
		int maxY;
		int maxZ;

		int eSize = template.getExteriorSize() * 16;
		int pSize = template.getTownPlotSize();

		minY = maximalBounds.min.getY();
		maxY = maximalBounds.max.getY();

		//1, northwest
		minX = exteriorBounds.min.getX();
		minZ = exteriorBounds.min.getZ();
		maxX = centerX - 3;
		maxZ = wallsBounds.min.getZ() - 1;
		roadBorders = new boolean[] {false, false, false, false};//
		bb = new StructureBB(new BlockPos(minX, minY, minZ), new BlockPos(maxX, maxY, maxZ));
		externalQuadrants[0] = new TownPartQuadrant(Direction.WEST, Direction.NORTH, bb, roadBorders, this);

		//2, northeast
		minX = centerX + 2;
		minZ = exteriorBounds.min.getZ();
		maxX = exteriorBounds.max.getX();
		maxZ = wallsBounds.min.getZ() - 1;
		bb = new StructureBB(new BlockPos(minX, minY, minZ), new BlockPos(maxX, maxY, maxZ));
		externalQuadrants[1] = new TownPartQuadrant(Direction.EAST, Direction.NORTH, bb, roadBorders, this);

		//3 west, north-part
		minX = exteriorBounds.min.getX();
		minZ = wallsBounds.min.getZ();
		maxX = wallsBounds.min.getX() - 1;
		maxZ = centerZ - 3;
		bb = new StructureBB(new BlockPos(minX, minY, minZ), new BlockPos(maxX, maxY, maxZ));
		externalQuadrants[2] = new TownPartQuadrant(Direction.WEST, Direction.NORTH, bb, roadBorders, this);

		//4 east, north-part
		minX = wallsBounds.max.getX() + 1;
		minZ = wallsBounds.min.getZ();
		maxX = exteriorBounds.max.getX();
		maxZ = centerZ - 3;
		bb = new StructureBB(new BlockPos(minX, minY, minZ), new BlockPos(maxX, maxY, maxZ));
		externalQuadrants[3] = new TownPartQuadrant(Direction.EAST, Direction.NORTH, bb, roadBorders, this);

		//5 west, south-part
		minX = exteriorBounds.min.getX();
		minZ = centerZ + 2;
		maxX = wallsBounds.min.getX() - 1;
		maxZ = wallsBounds.max.getZ();
		bb = new StructureBB(new BlockPos(minX, minY, minZ), new BlockPos(maxX, maxY, maxZ));
		externalQuadrants[4] = new TownPartQuadrant(Direction.WEST, Direction.NORTH, bb, roadBorders, this);

		//6 east, south-part
		minX = wallsBounds.max.getX() + 1;
		minZ = centerZ + 2;
		maxX = exteriorBounds.max.getX();
		maxZ = wallsBounds.max.getZ();
		bb = new StructureBB(new BlockPos(minX, minY, minZ), new BlockPos(maxX, maxY, maxZ));
		externalQuadrants[5] = new TownPartQuadrant(Direction.EAST, Direction.NORTH, bb, roadBorders, this);

		//7 southwest
		minX = exteriorBounds.min.getX();
		minZ = wallsBounds.max.getZ() + 1;
		maxX = centerX - 3;
		maxZ = exteriorBounds.max.getZ();
		bb = new StructureBB(new BlockPos(minX, minY, minZ), new BlockPos(maxX, maxY, maxZ));
		externalQuadrants[6] = new TownPartQuadrant(Direction.WEST, Direction.SOUTH, bb, roadBorders, this);

		//8 southeast
		minX = centerX + 2;
		minZ = wallsBounds.max.getZ() + 1;
		maxX = exteriorBounds.max.getX();
		maxZ = exteriorBounds.max.getZ();
		bb = new StructureBB(new BlockPos(minX, minY, minZ), new BlockPos(maxX, maxY, maxZ));
		externalQuadrants[7] = new TownPartQuadrant(Direction.EAST, Direction.SOUTH, bb, roadBorders, this);

		for (TownPartQuadrant tq1 : externalQuadrants) {
			tq1.subdivide(eSize, pSize, false);
		}
	}

	private void generateRoads() {
		for (TownPartQuadrant tq : quadrants) {
			generateRoads(tq);
		}
		generateAdditionalRoads();
	}

	/*
	 * generates roads on the extent of a townquadrant
	 */
	private void generateRoads(TownPartQuadrant tq) {
		int minX = tq.bb.min.getX();
		int maxX = tq.bb.max.getX();
		if (tq.hasRoadBorder(Direction.WEST)) {
			minX--;
		}
		if (tq.hasRoadBorder(Direction.EAST)) {
			maxX++;
		}
		for (int x = minX; x <= maxX; x++) {
			if (tq.hasRoadBorder(Direction.NORTH)) {
				genRoadBlock(x, tq.bb.min.getY() - 1, tq.bb.min.getZ() - 1);
			}//north
			if (tq.hasRoadBorder(Direction.SOUTH)) {
				genRoadBlock(x, tq.bb.min.getY() - 1, tq.bb.max.getZ() + 1);
			}//south
		}
		int minZ = tq.bb.min.getZ();
		int maxZ = tq.bb.max.getZ();
		if (tq.hasRoadBorder(Direction.NORTH)) {
			minZ--;
		}
		if (tq.hasRoadBorder(Direction.SOUTH)) {
			maxZ++;
		}
		for (int z = minZ; z <= maxZ; z++) {
			if (tq.hasRoadBorder(Direction.WEST)) {
				genRoadBlock(tq.bb.min.getX() - 1, tq.bb.min.getY() - 1, z);
			}//west
			if (tq.hasRoadBorder(Direction.EAST)) {
				genRoadBlock(tq.bb.max.getX() + 1, tq.bb.min.getY() - 1, z);
			}//east
		}
		for (TownPartBlock tb : tq.blocks) {
			generateRoads(tb);
		}
	}

	/*
	 * Generates roads on the extends of a townblock
	 */
	private void generateRoads(TownPartBlock tb) {
		int minX = tb.bb.min.getX();
		int maxX = tb.bb.max.getX();
		if (tb.hasRoadBorder(Direction.WEST)) {
			minX--;
		}
		if (tb.hasRoadBorder(Direction.EAST)) {
			maxX++;
		}
		for (int x = minX; x <= maxX; x++) {
			if (tb.hasRoadBorder(Direction.NORTH)) {
				genRoadBlock(x, tb.bb.min.getY() - 1, tb.bb.min.getZ() - 1);
			}//north
			if (tb.hasRoadBorder(Direction.SOUTH)) {
				genRoadBlock(x, tb.bb.min.getY() - 1, tb.bb.max.getZ() + 1);
			}//south
		}
		int minZ = tb.bb.min.getZ();
		int maxZ = tb.bb.max.getZ();
		if (tb.hasRoadBorder(Direction.NORTH)) {
			minZ--;
		}
		if (tb.hasRoadBorder(Direction.SOUTH)) {
			maxZ++;
		}
		for (int z = minZ; z <= maxZ; z++) {
			if (tb.hasRoadBorder(Direction.WEST)) {
				genRoadBlock(tb.bb.min.getX() - 1, tb.bb.min.getY() - 1, z);
			}//west
			if (tb.hasRoadBorder(Direction.EAST)) {
				genRoadBlock(tb.bb.max.getX() + 1, tb.bb.min.getY() - 1, z);
			}//east
		}
	}

	/*
	 * generates roads running from the edges of the 'townBounds' to the edges of the 'wallBounds'
	 */
	private void generateAdditionalRoads() {
		int minX;
		int minZ;
		int maxX;
		int maxZ;
		int y;
		y = maximalBounds.min.getY() - 1;

		//northern road
		minX = maximalBounds.getCenterX() - 2;
		maxX = minX + 3;
		minZ = exteriorBounds.min.getZ();
		maxZ = townBounds.min.getZ() - 1;
		for (int x = minX; x <= maxX; x++) {
			for (int z = minZ; z <= maxZ; z++) {
				genRoadBlock(x, y, z);
			}
		}

		//eastern road
		minX = townBounds.max.getX() + 1;
		minZ = maximalBounds.getCenterZ() - 2;
		maxX = exteriorBounds.max.getX();
		maxZ = minZ + 3;
		for (int x = minX; x <= maxX; x++) {
			for (int z = minZ; z <= maxZ; z++) {
				genRoadBlock(x, y, z);
			}
		}

		//southern road
		minX = maximalBounds.getCenterX() - 2;
		minZ = townBounds.max.getZ() + 1;
		maxX = minX + 3;
		maxZ = exteriorBounds.max.getZ();
		for (int x = minX; x <= maxX; x++) {
			for (int z = minZ; z <= maxZ; z++) {
				genRoadBlock(x, y, z);
			}
		}

		//western road
		minX = exteriorBounds.min.getX();
		minZ = maximalBounds.getCenterZ() - 2;
		maxX = townBounds.min.getX() - 1;
		maxZ = minZ + 3;
		for (int x = minX; x <= maxX; x++) {
			for (int z = minZ; z <= maxZ; z++) {
				genRoadBlock(x, y, z);
			}
		}
	}

	private void genRoadBlock(int x, int y, int z) {
		List<BlockState> roadBlocks = template.getRoadFillBlocks();
		BlockState roadBlock;
		if (roadBlocks.size() == 1) {
			roadBlock = roadBlocks.get(0);
		} else {
			roadBlock = roadBlocks.get(world.random.nextInt(roadBlocks.size()));
		}
		BlockPos pos = new BlockPos(x, y, z);
		world.setBlock(pos, roadBlock, 3);
		world.setBlock(pos.below(), Blocks.COBBLESTONE.defaultBlockState(), 3);
	}

	//introduced to prevent very common repetition of structures next to each other
	private static class PseudoNonRepeatingIntRandom extends Random {
		private int lastInt;

		public PseudoNonRepeatingIntRandom(long seed) {
			super(seed);
			lastInt = -1;
		}

		@Override
		public int nextInt(int bound) {
			int ret = super.nextInt(bound);
			int retries = 0;
			while (bound > 1 && ret == lastInt && retries++ < 10) {
				ret = super.nextInt(bound);
			}
			lastInt = ret;
			return ret;
		}
	}
}
