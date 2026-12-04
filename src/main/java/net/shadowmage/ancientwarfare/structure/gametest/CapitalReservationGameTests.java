package net.shadowmage.ancientwarfare.structure.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.core.gamedata.AWGameData;
import net.shadowmage.ancientwarfare.structure.config.AWStructureStatics;
import net.shadowmage.ancientwarfare.structure.gamedata.StructureEntry;
import net.shadowmage.ancientwarfare.structure.gamedata.StructureMap;
import net.shadowmage.ancientwarfare.structure.gamedata.TownEntry;
import net.shadowmage.ancientwarfare.structure.gamedata.TownMap;
import net.shadowmage.ancientwarfare.structure.template.StructureTemplate;
import net.shadowmage.ancientwarfare.structure.template.StructureTemplateManager;
import net.shadowmage.ancientwarfare.structure.template.WorldGenStructureManager;
import net.shadowmage.ancientwarfare.structure.template.build.StructureBB;
import net.shadowmage.ancientwarfare.structure.template.build.validation.StructureValidationType;
import net.shadowmage.ancientwarfare.structure.template.build.validation.StructureValidator;
import net.shadowmage.ancientwarfare.structure.template.build.validation.properties.StructureValidationProperties;
import net.shadowmage.ancientwarfare.structure.template.scan.TemplateScanner;
import net.shadowmage.ancientwarfare.structure.town.TownPlacementValidator;
import net.shadowmage.ancientwarfare.structure.util.LegacyBiomes;
import net.shadowmage.ancientwarfare.structure.worldgen.TerritoryManager;
import net.shadowmage.ancientwarfare.structure.worldgen.WorldStructureGenerator;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/*
 * Guaranteed capitals G1: the reservations of TownMap (squares kept free for a planned region capital), added by the
 * tests as the planner will add them later. While capital_regions_enabled is on they refuse ordinary structures
 * (intersectsWithTown) and keep ordinary town searches away (isTownClose, the smaller faction gap; the full gap after the pick). Off, they are skipped.
 * They never stop natural spawns. setGenerated clears the spawn check's zone cache. Spec tests 6, 7 and 11.
 * Each test removes its reservations in the same tick, so no other test sees them.
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class CapitalReservationGameTests {
	private static final String TEMPLATE = "automation_empty";
	/* the largest square: 14 chunks (EmpireWalledCity minSize) plus the 25-block margin on each side */
	private static final int HALF_SQUARE = 14 * 16 / 2 + 25;

	private static void check(GameTestHelper helper, boolean condition, String message) {
		if (!condition) {
			helper.fail(message);
		}
	}

	private static TownMap townMap(ServerLevel level) {
		return AWGameData.INSTANCE.getPerWorldData(level, TownMap.class);
	}

	/* a reserved square around the centre, over the full world height */
	private static TownMap.CapitalReservation reservation(ServerLevel level, int centreX, int centreZ, String faction) {
		return new TownMap.CapitalReservation(new StructureBB(new BlockPos(centreX - HALF_SQUARE, level.getMinBuildHeight(), centreZ - HALF_SQUARE),
				new BlockPos(centreX + HALF_SQUARE, level.getMaxBuildHeight(), centreZ + HALF_SQUARE)), faction);
	}

	/* a 5 x 4 x 5 hut, as in WorldGenGameTests */
	private static StructureTemplate scanHut(GameTestHelper helper, String name) {
		ServerLevel level = helper.getLevel();
		BlockPos min = helper.absolutePos(new BlockPos(2, 2, 2));
		BlockPos max = min.offset(4, 3, 4);
		for (BlockPos p : BlockPos.betweenClosed(min, max)) {
			BlockState state = Blocks.AIR.defaultBlockState();
			boolean corner = (p.getX() == min.getX() || p.getX() == max.getX()) && (p.getZ() == min.getZ() || p.getZ() == max.getZ());
			if (p.getY() == min.getY()) {
				state = Blocks.STONE_BRICKS.defaultBlockState();
			} else if (corner) {
				state = Blocks.LAPIS_BLOCK.defaultBlockState();
			}
			level.setBlock(p, state, 3);
		}
		return TemplateScanner.scan(level, Collections.emptySet(), min, max, min.offset(2, 0, 0), 0, name);
	}

	/* the world generator's attempt for one chunk with only the test template registered; true when it placed it */
	private static boolean worldGenPlaces(GameTestHelper helper, StructureTemplate template, ChunkPos chunk) {
		ServerLevel level = helper.getLevel();
		level.getChunk(chunk.x, chunk.z);
		String biome = LegacyBiomes.getSurfaceBiomeName(level, chunk.getMiddleBlockX(), chunk.getMiddleBlockZ());
		WorldGenStructureManager manager = WorldGenStructureManager.INSTANCE;
		try {
			manager.clearCachedTemplates();
			TerritoryManager.clearTerritoryCache();
			manager.loadBiomeList();
			StructureTemplateManager.addTemplate(template);
			check(helper, TerritoryManager.getTerritoryChanceInBiome("gametestcapital", biome) == 1, "the test territory is not the only territory of biome " + biome);
			WorldStructureGenerator.INSTANCE.generateAt(chunk.x, chunk.z, level);
		}
		finally {
			StructureTemplateManager.removeTemplate(template.name);
			manager.rebuild();
		}
		List<StructureEntry> entries = new ArrayList<>(StructureMap.get(level).getEntriesNear(level, chunk.getMiddleBlockX(), chunk.getMiddleBlockZ(), 1, true, new ArrayList<>()));
		entries.removeIf(e -> !e.getName().equals(template.name));
		return !entries.isEmpty();
	}

	/* 6 and 11 (structure half): a world-gen structure attempt inside a reserved square is refused while the key is on, and places with the key off */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "capital_reservations", timeoutTicks = 600)
	public static void reservedSquareRefusesStructures(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		StructureTemplate template = scanHut(helper, "gametest_capital_hut");
		StructureValidator validator = StructureValidationType.GROUND.getValidator();
		validator.setPropertyValue(StructureValidationProperties.WORLD_GEN, true);
		validator.setPropertyValue(StructureValidationProperties.BIOME_WHITE_LIST, false);
		validator.setPropertyValue(StructureValidationProperties.DIMENSION_WHITE_LIST, true);
		validator.setPropertyValue(StructureValidationProperties.DIMENSION_LIST, new int[] {0});
		validator.setPropertyValue(StructureValidationProperties.MIN_GENERATION_HEIGHT, level.getMinBuildHeight());
		validator.setPropertyValue(StructureValidationProperties.CLUSTER_VALUE, 0);
		validator.setPropertyValue(StructureValidationProperties.TERRITORY_NAME, "gametestcapital");
		template.setValidationSettings(validator);
		check(helper, AWStructureStatics.capitalRegionsEnabled, "capital_regions_enabled is off");

		TownMap towns = townMap(level);
		ChunkPos reservedOn = new ChunkPos(helper.absolutePos(BlockPos.ZERO).offset(-11000, 0, -11000));
		ChunkPos reservedOff = new ChunkPos(helper.absolutePos(BlockPos.ZERO).offset(-11000, 0, -11600));
		TownMap.CapitalReservation on = reservation(level, reservedOn.getMiddleBlockX(), reservedOn.getMiddleBlockZ(), "norska");
		TownMap.CapitalReservation off = reservation(level, reservedOff.getMiddleBlockX(), reservedOff.getMiddleBlockZ(), "norska");
		boolean placedWhileOn;
		boolean placedWhileOff;
		try {
			towns.addReservation(on);
			placedWhileOn = worldGenPlaces(helper, template, reservedOn);
			towns.removeReservation(on);
			towns.addReservation(off);
			AWStructureStatics.capitalRegionsEnabled = false;
			placedWhileOff = worldGenPlaces(helper, template, reservedOff);
		}
		finally {
			AWStructureStatics.capitalRegionsEnabled = true;
			towns.removeReservation(on);
			towns.removeReservation(off);
		}
		check(helper, !placedWhileOn, "a structure was placed inside a reserved square (" + WorldStructureGenerator.INSTANCE.getLastAttemptInfo() + ")");
		check(helper, placedWhileOff, "with capital_regions_enabled off the structure inside the reserved square was not placed (" + WorldStructureGenerator.INSTANCE.getLastAttemptInfo() + ")");
		helper.succeed();
	}

	/*
	 * 7 and 11 (town half), with the faction gap: the ordinary town search keeps the smaller faction gap (400) from a
	 * reserved centre while the key is on, since the faction is not known yet: 300 blocks is refused, 600 is not (the full
	 * gap is checked after the pick); with the key off 300 passes
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "capital_reservations")
	public static void reservedSquareKeepsTownSearchesAway(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		BlockPos far = helper.absolutePos(BlockPos.ZERO).offset(-11000, 0, -13000);
		ChunkPos chunk = new ChunkPos(far);
		//towns start on ground near or above sea level: a 6 x 6 chunk platform at y 62, as in WorldGenGameTests
		for (int x = (chunk.x - 3) << 4; x < (chunk.x + 3) << 4; x++) {
			for (int z = (chunk.z - 3) << 4; z < (chunk.z + 3) << 4; z++) {
				level.setBlock(new BlockPos(x, 62, z), Blocks.GRASS_BLOCK.defaultBlockState(), 2);
			}
		}
		int x = chunk.getMinBlockX();
		int z = chunk.getMinBlockZ();
		TownMap towns = townMap(level);
		check(helper, towns.getClosestTown(x, z, 10000) > 2000, "there already is a town near the test position");
		TownMap.CapitalReservation at300 = reservation(level, x + 300, z, "empire");
		TownMap.CapitalReservation at600 = reservation(level, x + 600, z, "empire");
		boolean free;
		boolean near300;
		boolean near600;
		boolean near300Off;
		try {
			free = TownPlacementValidator.findGenerationPosition(level, x, z).isPresent();
			towns.addReservation(at600);
			near600 = TownPlacementValidator.findGenerationPosition(level, x, z).isPresent();
			towns.removeReservation(at600);
			towns.addReservation(at300);
			near300 = TownPlacementValidator.findGenerationPosition(level, x, z).isPresent();
			AWStructureStatics.capitalRegionsEnabled = false;
			near300Off = TownPlacementValidator.findGenerationPosition(level, x, z).isPresent();
		}
		finally {
			AWStructureStatics.capitalRegionsEnabled = true;
			towns.removeReservation(at300);
			towns.removeReservation(at600);
		}
		check(helper, free, "the town search found no area without a reservation");
		check(helper, !near300, "a town search 300 blocks from a reserved centre was not refused");
		check(helper, near600, "a town search 600 blocks from a reserved centre was refused (the search keeps only the smaller faction gap)");
		check(helper, near300Off, "with capital_regions_enabled off a town search 300 blocks from a reserved centre was refused");
		helper.succeed();
	}

	/* 11 (spawn half): a reservation never stops natural spawns, with the key on or off */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "capital_reservations")
	public static void reservedSquareNeverStopsSpawns(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		BlockPos pos = helper.absolutePos(BlockPos.ZERO).offset(-11000, 0, -14000);
		TownMap towns = townMap(level);
		TownMap.CapitalReservation reserved = reservation(level, pos.getX(), pos.getZ(), "undead");
		boolean on;
		boolean off;
		try {
			towns.addReservation(reserved);
			on = towns.shouldPreventSpawnAtPos(level, pos);
			AWStructureStatics.capitalRegionsEnabled = false;
			off = towns.shouldPreventSpawnAtPos(level, pos);
		}
		finally {
			AWStructureStatics.capitalRegionsEnabled = true;
			towns.removeReservation(reserved);
		}
		check(helper, !on && !off, "a reservation stops natural spawns (key on " + on + ", off " + off + ")");
		helper.succeed();
	}

	/*
	 * setGenerated clears the spawn check's zone cache: a chunk looked up before a town is added there sees the town at
	 * once. The town's box runs into a chunk that is not loaded, so it counts as not conquered.
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "capital_reservations")
	public static void newTownIsSeenByTheSpawnCheckAtOnce(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		BlockPos pos = helper.absolutePos(BlockPos.ZERO).offset(-13000, 0, -13000);
		pos = new BlockPos(pos.getX(), 70, pos.getZ());
		level.getChunk(pos.getX() >> 4, pos.getZ() >> 4);
		TownMap towns = townMap(level);
		check(helper, !towns.shouldPreventSpawnAtPos(level, pos), "spawns are already stopped at the test position");
		StructureBB bb = new StructureBB(pos.offset(-4000, 0, 0), pos.offset(2, 0, 0)); //centre 2000 blocks west, away from the other tests
		check(helper, !level.isLoaded(bb.min), "the far end of the town box is loaded");
		towns.setGenerated(new TownEntry(bb, true));
		check(helper, towns.shouldPreventSpawnAtPos(level, pos), "the new town does not stop spawns at once (the zone cache kept the old answer)");
		helper.succeed();
	}
}
