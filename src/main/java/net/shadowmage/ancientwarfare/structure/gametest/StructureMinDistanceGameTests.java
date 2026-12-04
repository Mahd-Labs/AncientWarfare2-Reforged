package net.shadowmage.ancientwarfare.structure.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.structure.command.CommandTown;
import net.shadowmage.ancientwarfare.structure.config.AWStructureStatics;
import net.shadowmage.ancientwarfare.structure.gamedata.StructureEntry;
import net.shadowmage.ancientwarfare.structure.gamedata.StructureMap;
import net.shadowmage.ancientwarfare.structure.gamedata.TownEntry;
import net.shadowmage.ancientwarfare.structure.gamedata.TownMap;
import net.shadowmage.ancientwarfare.core.gamedata.AWGameData;
import net.shadowmage.ancientwarfare.structure.template.StructureTemplate;
import net.shadowmage.ancientwarfare.structure.template.build.StructureBB;
import net.shadowmage.ancientwarfare.structure.template.build.validation.StructureValidationType;
import net.shadowmage.ancientwarfare.structure.template.build.validation.StructureValidator;
import net.shadowmage.ancientwarfare.structure.template.build.validation.properties.StructureValidationProperties;
import net.shadowmage.ancientwarfare.structure.town.TownBoundingArea;
import net.shadowmage.ancientwarfare.structure.worldgen.WorldGenTickHandler;
import net.shadowmage.ancientwarfare.structure.worldgen.WorldStructureGenerator;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

/*
 * structure_min_distance: a single world generation structure keeps that many blocks, edge to edge in x and z at any
 * height, from every existing structure's box. The world generation overlap check (neighbourWithinReach, the one
 * /awstructure worldgenat prints and world generation's attempt runs) sees a structure 30 blocks away at 48, not at
 * 0, and not one 60 blocks away, also edge to edge with a very wide one. A town is not held to it: neither its
 * buildings and walls nor single structures near its area (the town check's reach of 10 stays).
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class StructureMinDistanceGameTests {
	private static final String TEMPLATE = "automation_empty";
	private static final String TOWN = "NorskaWalledTown";
	private static final int DEFAULT = 48;

	private static void check(GameTestHelper helper, boolean condition, String message) {
		if (!condition) {
			helper.fail(message);
		}
	}

	private record Site(ServerLevel level, BlockPos pos, StructureBB bb, StructureTemplate template) {}

	/* a 5 x 5 ground template (border 0) whose footprint's min corner is at y 100 in a far chunk, nothing built */
	private static Site site(GameTestHelper helper, int index) {
		ServerLevel level = helper.getLevel();
		BlockPos far = helper.absolutePos(BlockPos.ZERO).offset(7700, 0, -7700 - index * 256);
		level.getChunk(far.getX() >> 4, far.getZ() >> 4);
		int y = 100; //in the air: nothing is built, the check reads only the structure map
		Vec3i dims = new Vec3i(5, 4, 5);
		StructureTemplate template = new StructureTemplate("gametest_min_distance", Collections.emptySet(), dims, Vec3i.ZERO);
		template.setBlockRules(new java.util.HashMap<>());
		template.setTemplateData(new short[5 * 4 * 5]);
		StructureValidator validator = StructureValidationType.GROUND.getValidator();
		validator.setPropertyValue(StructureValidationProperties.BORDER_SIZE, 0);
		template.setValidationSettings(validator);
		BlockPos pos = new BlockPos(far.getX(), y, far.getZ());
		return new Site(level, pos, new StructureBB(pos, Direction.NORTH, dims, Vec3i.ZERO), template);
	}

	/* a structure entry in the StructureMap at the given box, as world generation writes it */
	private static void addStructure(ServerLevel level, BlockPos min, BlockPos max, String name) {
		StructureEntry entry = new StructureEntry(new StructureBB(min, max), name, 0, min.getX() >> 4, min.getZ() >> 4);
		StructureMap.get(level).setGeneratedAt(level, min.getX(), min.getZ(), entry, false);
	}

	/* the overlap check with structure_min_distance at the given value, set and restored in this call */
	private static boolean seenAt(Site s, int distance) {
		int before = AWStructureStatics.structureMinDistance;
		try {
			AWStructureStatics.structureMinDistance = distance;
			return WorldStructureGenerator.neighbourWithinReach(s.level(), s.pos(), s.bb(), s.template());
		}
		finally {
			AWStructureStatics.structureMinDistance = before;
		}
	}

	/* a structure 30 blocks east of the footprint: refused at 48, placed at 0 (the blend reach of 10 does not see it) */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "structure_min_distance")
	public static void structureThirtyBlocksAwayIsRefusedAt48(GameTestHelper helper) {
		check(helper, AWStructureStatics.structureMinDistance == DEFAULT, "structure_min_distance is " + AWStructureStatics.structureMinDistance + ", not the default " + DEFAULT);
		Site s = site(helper, 0);
		BlockPos min = new BlockPos(s.bb().max.getX() + 30, s.bb().min.getY(), s.bb().min.getZ());
		addStructure(s.level(), min, min.offset(6, 4, 6), "gametest_min_distance_30");
		check(helper, seenAt(s, 48), "a structure 30 blocks east was not seen at structure_min_distance 48");
		check(helper, !seenAt(s, 0), "a structure 30 blocks east was seen at structure_min_distance 0 (the reach is 10)");
		helper.succeed();
	}

	/* a structure 60 blocks east of the footprint: placed at 48 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "structure_min_distance")
	public static void structureSixtyBlocksAwayIsPlacedAt48(GameTestHelper helper) {
		Site s = site(helper, 1);
		BlockPos min = new BlockPos(s.bb().max.getX() + 60, s.bb().min.getY(), s.bb().min.getZ());
		addStructure(s.level(), min, min.offset(6, 4, 6), "gametest_min_distance_60");
		check(helper, !seenAt(s, 48), "a structure 60 blocks east was seen at structure_min_distance 48");
		helper.succeed();
	}

	/* a structure 30 blocks north and wholly below the footprint (in a valley): seen at 48, at any height */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "structure_min_distance")
	public static void structureInAValleyBelowIsSeen(GameTestHelper helper) {
		Site s = site(helper, 2);
		BlockPos min = new BlockPos(s.bb().min.getX(), s.bb().min.getY() - 60, s.bb().min.getZ() - 36);
		addStructure(s.level(), min, min.offset(5, 5, 5), "gametest_min_distance_below");
		check(helper, min.getY() + 5 < s.bb().min.getY() && min.getZ() + 5 == s.bb().min.getZ() - 31, "the neighbour is not 30 north and wholly below");
		check(helper, seenAt(s, 48), "a structure 30 blocks north and 55 below the footprint was not seen at structure_min_distance 48");
		helper.succeed();
	}

	/*
	 * a town (its StructureMap entry and its TownMap box, as WorldTownGenerator writes them) whose area edge is 20 blocks
	 * east: placed at 48. The distance to a town stays the town check's reach (10).
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "structure_min_distance")
	public static void townTwentyBlocksAwayIsNotHeldTo48(GameTestHelper helper) {
		Site s = site(helper, 3);
		BlockPos min = new BlockPos(s.bb().max.getX() + 20, 60, s.bb().min.getZ() - 40);
		StructureBB town = new StructureBB(min, min.offset(95, 60, 95));
		StructureEntry entry = new StructureEntry(town, "gametest_min_distance_town", 0, (min.getX() + 48) >> 4, (min.getZ() + 48) >> 4);
		StructureMap.get(s.level()).setGeneratedAt(s.level(), min.getX() + 48, min.getZ() + 48, entry, false);
		AWGameData.INSTANCE.getPerWorldData(s.level(), TownMap.class).setGenerated(new TownEntry(new StructureBB(town.min, town.max), false));
		check(helper, !seenAt(s, 48), "a town whose area edge is 20 blocks east was seen at structure_min_distance 48");
		helper.succeed();
	}

	/*
	 * a neighbour as wide as the widest island template (382 x 342) whose near edge is 30 blocks east, keyed in the
	 * structure map at its far corner (382 blocks further): seen at 48, edge to edge, not at 0
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "structure_min_distance")
	public static void wideNeighbourKeyedFarAwayIsSeen(GameTestHelper helper) {
		Site s = site(helper, 4);
		BlockPos min = new BlockPos(s.bb().max.getX() + 30, 50, s.bb().min.getZ() - 170);
		BlockPos max = min.offset(381, 20, 341);
		StructureEntry entry = new StructureEntry(new StructureBB(min, max), "gametest_min_distance_wide", 0, max.getX() >> 4, max.getZ() >> 4);
		StructureMap.get(s.level()).setGeneratedAt(s.level(), max.getX(), max.getZ(), entry, false);
		check(helper, seenAt(s, 48), "a 382-wide structure whose edge is 30 blocks east (keyed 411 blocks east) was not seen at structure_min_distance 48");
		check(helper, !seenAt(s, 0), "the wide structure 30 blocks east was seen at structure_min_distance 0");
		helper.succeed();
	}

	/*
	 * /awtown generate with structure_min_distance at 256 and a structure 30 blocks from the town's area: the town and
	 * its capital hall are built. Town generation, its buildings and walls never go through the world generation check.
	 * The key stays 256 until the batch ends (restored in restoreDistance).
	 */
	@GameTest(template = "core_empty", batch = "structure_min_distance_town", timeoutTicks = 12000)
	public static void townBuildingsAreNotHeldToTheDistance(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		BlockPos at = helper.absolutePos(BlockPos.ZERO).offset(-14000, 0, -9000);
		level.getChunk(at.getX() >> 4, at.getZ() >> 4);
		AWStructureStatics.structureMinDistance = 256;
		List<Component> finished = new ArrayList<>();
		CommandTown.Outcome o = CommandTown.generateAt(level, TOWN, at.getX(), at.getZ(), finished::add);
		check(helper, o.ok() && o.area() != null, "the command refused: " + o.line().getString());
		TownBoundingArea area = o.area();
		BlockPos centre = new BlockPos(area.getCenterX(), area.getSurfaceY(), area.getCenterZ());
		BlockPos near = new BlockPos(area.getBlockMaxX() + 30, area.getSurfaceY(), area.getCenterZ());
		addStructure(level, near, near.offset(6, 4, 6), "gametest_min_distance_town_neighbour");
		AncientWarfare.LOG.info("GameTest structure_min_distance 256, /awtown generate: {} -> {}", o.line().getString(), area);
		helper.succeedWhen(() -> {
			check(helper, !finished.isEmpty() && WorldGenTickHandler.INSTANCE.isIdle(), "the town is still generating");
			Optional<StructureEntry> found = StructureMap.get(level).getStructureAt(level, centre).filter(e -> e.getName().equals(TOWN));
			check(helper, found.isPresent(), "no " + TOWN + " structure entry at the centre " + centre);
			BlockPos hall = found.get().getCapitalHallPos();
			check(helper, hall != null && !level.getBlockState(hall).isAir(), "the town's capital hall was not built: " + finished.get(0).getString());
			check(helper, AWStructureStatics.structureMinDistance == 256, "structure_min_distance changed during the build");
			AWStructureStatics.structureMinDistance = DEFAULT;
			helper.succeed();
		});
	}

	@AfterBatch(batch = "structure_min_distance_town")
	public static void restoreDistance(ServerLevel level) {
		AWStructureStatics.structureMinDistance = DEFAULT;
	}
}
