package net.shadowmage.ancientwarfare.structure.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.gametest.OwnForcedChunks;
import net.shadowmage.ancientwarfare.structure.template.build.ResumableSteps;
import net.shadowmage.ancientwarfare.structure.template.build.StructureBB;
import net.shadowmage.ancientwarfare.structure.town.TownBoundingArea;
import net.shadowmage.ancientwarfare.structure.town.TownGenerator;
import net.shadowmage.ancientwarfare.structure.town.TownTemplate;
import net.shadowmage.ancientwarfare.structure.town.TownTemplateParser;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

/*
 * Town terrain preparation over water (issue 7): no fluid is left inside the town's exterior bounds from the town
 * floor up. Flat ground with, inside the area: a 2 deep pool standing above the floor (held by a stone rim), a water
 * hole below the floor, a waterlogged slab and a lava source on the floor. Both routes of TownGenerator.generate
 * (world generation and /awtown generate use the same) are run: the instant one (prepareTerrain) and the budgeted
 * steps (prepareTerrainSteps). The check waits until flowing water left by the clearing has drained.
 * Far from the test area (other far tests use 3000 / 6000 on the axes and diagonals), high above the flat world.
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class TownWaterClearingGameTests {
	private static final String TEMPLATE = "automation_empty";
	private static final int BASE_Y = 200;
	private static final int DRAIN_TICKS = 300;

	private static void check(GameTestHelper helper, boolean condition, String message) {
		if (!condition) {
			helper.fail(message);
		}
	}

	private static TownTemplate template(GameTestHelper helper) {
		List<String> lines = Arrays.asList("header:", "name=GameTestWaterTown", "minSize=1", "maxSize=4", "selectionWeight=1", "clusterValue=0", "townBlockSize=20", "townPlotSize=7",
				"wallStyle=0", "wallSize=0", "exteriorSize=0", "exteriorPlotSize=0", "interiorEmptyPlotChance=0", "randomVillagersPerChunk=0",
				"biomeWhiteList=false", "dimensionWhiteList=true", "dimensionList=0", ":endheader");
		TownTemplate town = TownTemplateParser.parseTemplate(lines).orElse(null);
		check(helper, town != null, "the town template was not parsed");
		return town;
	}

	private static TownGenerator generator(GameTestHelper helper, ServerLevel level, int offsetX, int offsetZ) {
		BlockPos far = helper.absolutePos(BlockPos.ZERO).offset(offsetX, 0, offsetZ);
		int cx = far.getX() >> 4;
		int cz = far.getZ() >> 4;
		return new TownGenerator(level, new TownBoundingArea(cx, cz, cx + 3, cz + 3, BASE_Y - 3, BASE_Y + 37), template(helper));
	}

	private static void set(ServerLevel level, BlockPos pos, BlockState state) {
		level.setBlock(pos, state, 2 | 16);
	}

	/* flat ground around and in the town area, with the water cases inside (12+ blocks from the exterior edge) */
	private static void buildTerrain(ServerLevel level, StructureBB ext, int surfaceY) {
		for (int x = ext.min.getX() - 8; x <= ext.max.getX() + 8; x++) {
			for (int z = ext.min.getZ() - 8; z <= ext.max.getZ() + 8; z++) {
				level.getChunk(x >> 4, z >> 4);
				for (int y = surfaceY - 4; y <= surfaceY + 4; y++) {
					set(level, new BlockPos(x, y, z), y > surfaceY ? Blocks.AIR.defaultBlockState() : y == surfaceY ? Blocks.GRASS_BLOCK.defaultBlockState()
							: y >= surfaceY - 2 ? Blocks.DIRT.defaultBlockState() : Blocks.STONE.defaultBlockState());
				}
			}
		}
		int x0 = ext.min.getX() + 14;
		int z0 = ext.min.getZ() + 14;
		//pool: water at floor and floor + 1, a stone rim around it
		for (int x = x0 - 1; x <= x0 + 10; x++) {
			for (int z = z0 - 1; z <= z0 + 10; z++) {
				boolean rim = x == x0 - 1 || x == x0 + 10 || z == z0 - 1 || z == z0 + 10;
				for (int y = surfaceY + 1; y <= surfaceY + 2; y++) {
					set(level, new BlockPos(x, y, z), rim ? Blocks.STONE.defaultBlockState() : Blocks.WATER.defaultBlockState());
				}
			}
		}
		//water below the floor: a 4 x 4 hole down from the ground level
		for (int x = x0 + 20; x <= x0 + 23; x++) {
			for (int z = z0; z <= z0 + 3; z++) {
				for (int y = surfaceY - 2; y <= surfaceY; y++) {
					set(level, new BlockPos(x, y, z), Blocks.WATER.defaultBlockState());
				}
			}
		}
		//a waterlogged slab and a lava source on the floor, apart from each other
		set(level, new BlockPos(x0 + 30, surfaceY + 1, z0 + 20), Blocks.STONE_SLAB.defaultBlockState().setValue(SlabBlock.WATERLOGGED, true));
		set(level, new BlockPos(x0 + 20, surfaceY + 1, z0 + 20), Blocks.LAVA.defaultBlockState());
	}

	private static List<String> fluidsLeft(ServerLevel level, StructureBB ext, int surfaceY) {
		List<String> left = new ArrayList<>();
		for (int x = ext.min.getX(); x <= ext.max.getX(); x++) {
			for (int z = ext.min.getZ(); z <= ext.max.getZ(); z++) {
				for (int y = surfaceY; y <= ext.max.getY() + 50; y++) {
					BlockPos p = new BlockPos(x, y, z);
					BlockState state = level.getBlockState(p);
					if (!state.getFluidState().isEmpty() || (state.hasProperty(BlockStateProperties.WATERLOGGED) && state.getValue(BlockStateProperties.WATERLOGGED))) {
						if (left.size() < 8) {
							left.add(p.getX() - ext.min.getX() + "," + (y - surfaceY) + "," + (p.getZ() - ext.min.getZ()) + " " + state);
						} else {
							left.add("...");
							return left;
						}
					}
				}
			}
		}
		return left;
	}

	private static void checkAfterDrain(GameTestHelper helper, ServerLevel level, StructureBB ext, int surfaceY, String route, OwnForcedChunks forced) {
		helper.runAfterDelay(DRAIN_TICKS, () -> {
			forced.releaseAll();
			List<String> left = fluidsLeft(level, ext, surfaceY);
			check(helper, left.isEmpty(), route + ": fluid inside the town from ground level up (x,dy,z from the exterior corner): " + left);
			int x0 = ext.min.getX() + 14;
			int z0 = ext.min.getZ() + 14;
			check(helper, level.getBlockState(new BlockPos(x0 + 4, surfaceY, z0 + 4)).isSolid(), route + ": the pool column has ground at the town level: " + level.getBlockState(new BlockPos(x0 + 4, surfaceY, z0 + 4)));
			check(helper, level.getBlockState(new BlockPos(x0 + 21, surfaceY, z0 + 1)).isSolid(), route + ": the water hole is filled at the town level: " + level.getBlockState(new BlockPos(x0 + 21, surfaceY, z0 + 1)));
			helper.succeed();
		});
	}

	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 900)
	public static void townPreparationLeavesNoWaterInstant(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		TownGenerator gen = generator(helper, level, -4500, 4500);
		StructureBB ext = gen.getExteriorBounds();
		int surfaceY = ext.min.getY() - 1;
		buildTerrain(level, ext, surfaceY);
		OwnForcedChunks forced = new OwnForcedChunks(level);
		forced.forceArea(ext.min.offset(-8, 0, -8), ext.max.offset(8, 0, 8));
		check(helper, !level.getBlockState(new BlockPos(ext.min.getX() + 18, surfaceY + 2, ext.min.getZ() + 18)).getFluidState().isEmpty(), "the pool is there before");
		gen.prepareTerrain();
		checkAfterDrain(helper, level, ext, surfaceY, "instant", forced);
	}

	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 3000)
	public static void townPreparationLeavesNoWaterBudgeted(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		TownGenerator gen = generator(helper, level, 4500, 4500);
		StructureBB ext = gen.getExteriorBounds();
		int surfaceY = ext.min.getY() - 1;
		buildTerrain(level, ext, surfaceY);
		OwnForcedChunks forced = new OwnForcedChunks(level);
		forced.forceArea(ext.min.offset(-8, 0, -8), ext.max.offset(8, 0, 8));
		ResumableSteps steps = gen.prepareTerrainSteps();
		AtomicBoolean done = new AtomicBoolean();
		AtomicInteger calls = new AtomicInteger();
		helper.onEachTick(() -> {
			if (done.get()) {
				return;
			}
			calls.incrementAndGet();
			if (steps.run(System.nanoTime() + 1000000L, false)) {
				done.set(true);
				check(helper, calls.get() >= 3, "the preparation took only " + calls.get() + " calls at 1 ms; the test needs several");
				checkAfterDrain(helper, level, ext, surfaceY, "budgeted", forced);
			}
		});
	}
}
