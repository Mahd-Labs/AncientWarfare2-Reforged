package net.shadowmage.ancientwarfare.structure.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.structure.template.build.StructureBB;
import net.shadowmage.ancientwarfare.structure.template.build.validation.TerrainPlan;
import net.shadowmage.ancientwarfare.structure.template.build.validation.border.SmoothingMatrix;
import net.shadowmage.ancientwarfare.structure.template.build.validation.border.SmoothingMatrixBuilder;
import net.shadowmage.ancientwarfare.structure.template.build.validation.border.points.PointType;
import net.shadowmage.ancientwarfare.structure.template.build.validation.border.points.SmoothingPoint;

/*
 * World generation's terrain plan on snowy ground (snow blocks with a snow layer on top, as in snowy slopes): the plan's
 * ground is the block under the snow layer, as for a column the blend border changes (its snow is put back on top), so
 * the step rule compares like with like; a raised column never gets a snow layer as its top block, and every smoothed
 * column ends at its planned ground.
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class TerrainPlanSnowGameTests {
	private static final int GROUND = 70;

	/* a far, flat snowy site: dirt to GROUND - 1, snow blocks at GROUND, a snow layer at GROUND + 1; the box 5 x 4 x 5 */
	private static StructureBB snowySite(GameTestHelper helper, int index, int floorY) {
		ServerLevel level = helper.getLevel();
		BlockPos far = helper.absolutePos(BlockPos.ZERO).offset(9300 + index * 96, 0, 9300);
		for (int cx = (far.getX() - 32) >> 4; cx <= (far.getX() + 32) >> 4; cx++) {
			for (int cz = (far.getZ() - 32) >> 4; cz <= (far.getZ() + 32) >> 4; cz++) {
				level.getChunk(cx, cz);
			}
		}
		for (BlockPos p : BlockPos.betweenClosed(far.getX() - 24, GROUND - 6, far.getZ() - 24, far.getX() + 28, GROUND + 30, far.getZ() + 28)) {
			level.setBlock(p, p.getY() < GROUND ? Blocks.DIRT.defaultBlockState() : p.getY() == GROUND ? Blocks.SNOW_BLOCK.defaultBlockState()
					: p.getY() == GROUND + 1 ? Blocks.SNOW.defaultBlockState() : Blocks.AIR.defaultBlockState(), 2);
		}
		return new StructureBB(far.atY(floorY), far.offset(4, 0, 4).atY(floorY + 3));
	}

	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = "core_empty", batch = "terrain_plan_snow")
	public static void naturalGroundIsUnderTheSnowLayer(GameTestHelper helper) {
		StructureBB bb = snowySite(helper, 0, GROUND + 1);
		TerrainPlan plan = TerrainPlan.of(helper.getLevel(), bb, null, 3, 3, (x, z) -> GROUND);
		for (int d = 1; d <= 3; d++) {
			int x = bb.max.getX() + d;
			int z = bb.min.getZ();
			if (plan.naturalAt(x, z) != GROUND) {
				helper.fail("ring " + d + ": natural ground " + plan.naturalAt(x, z) + ", the snow block under the layer is at " + GROUND);
			}
			if (plan.keepTo(x, z, 0) != GROUND + 1) {
				helper.fail("ring " + d + ": the cut keeps to " + plan.keepTo(x, z, 0) + ", the natural snow layer is at " + (GROUND + 1));
			}
		}
		helper.succeed();
	}

	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = "core_empty", batch = "terrain_plan_snow")
	public static void snowyColumnsEndAtThePlan(GameTestHelper helper) {
		//the structure stands on GROUND + 3: the blend border raises the snowy ring toward it
		StructureBB bb = snowySite(helper, 1, GROUND + 4);
		ServerLevel level = helper.getLevel();
		SmoothingMatrix matrix = new SmoothingMatrixBuilder(level, bb, 4, GROUND + 3, p -> Blocks.STONE_BRICKS.defaultBlockState()).build();
		TerrainPlan plan = TerrainPlan.of(level, bb, matrix, 0, 3, (x, z) -> GROUND + 3);
		int raised = 0;
		for (SmoothingPoint point : matrix.getPointsOfType(PointType.SMOOTHED_BORDER)) {
			int x = point.getWorldPos().getX();
			int z = point.getWorldPos().getZ();
			if (plan.plannedAt(x, z) > plan.naturalAt(x, z)) {
				raised++;
				if (point.getBlockState() != null && point.getBlockState().is(Blocks.SNOW)) {
					helper.fail("the raised column " + x + " " + z + " (" + plan.naturalAt(x, z) + " -> " + plan.plannedAt(x, z) + ") gets " + point.getBlockState() + " as its top block");
				}
			}
		}
		if (raised == 0) {
			helper.fail("no column was raised: the site does not exercise the blend border");
		}
		//applied, every smoothed column ends at its planned ground (the snow layer put back on top is not ground)
		matrix.apply(level, p -> level.setBlock(p, Blocks.AIR.defaultBlockState(), 2));
		for (int x = bb.min.getX() - 4; x <= bb.max.getX() + 4; x++) {
			for (int z = bb.min.getZ() - 4; z <= bb.max.getZ() + 4; z++) {
				if (x >= bb.min.getX() && x <= bb.max.getX() && z >= bb.min.getZ() && z <= bb.max.getZ()) {
					continue;
				}
				int y = GROUND + 12;
				while (y > GROUND - 6 && (level.getBlockState(new BlockPos(x, y, z)).isAir() || level.getBlockState(new BlockPos(x, y, z)).is(Blocks.SNOW))) {
					y--;
				}
				if (y != plan.plannedAt(x, z)) {
					helper.fail("the column " + x + " " + z + " ends at " + y + ", planned " + plan.plannedAt(x, z) + " (natural " + plan.naturalAt(x, z) + ")");
				}
			}
		}
		helper.succeed();
	}

	/* the top of a column with air, snow layers and powder snow skipped */
	private static int groundTop(ServerLevel level, int x, int z) {
		int y = GROUND + 30;
		while (y > GROUND - 6) {
			net.minecraft.world.level.block.state.BlockState state = level.getBlockState(new BlockPos(x, y, z));
			if (!state.isAir() && !state.is(Blocks.SNOW) && !state.is(Blocks.POWDER_SNOW)) {
				return y;
			}
			y--;
		}
		return y;
	}

	/* applies the matrix and checks every column within reach of the box ends at its planned ground */
	private static void applyAndCheck(GameTestHelper helper, SmoothingMatrix matrix, TerrainPlan plan, StructureBB bb, int reach, String site) {
		ServerLevel level = helper.getLevel();
		matrix.apply(level, p -> level.setBlock(p, Blocks.AIR.defaultBlockState(), 2));
		for (int x = bb.min.getX() - reach; x <= bb.max.getX() + reach; x++) {
			for (int z = bb.min.getZ() - reach; z <= bb.max.getZ() + reach; z++) {
				if (x >= bb.min.getX() && x <= bb.max.getX() && z >= bb.min.getZ() && z <= bb.max.getZ()) {
					continue;
				}
				int y = groundTop(level, x, z);
				if (y != plan.plannedAt(x, z)) {
					helper.fail(site + ": the column " + x + " " + z + " ends at " + y + ", planned " + plan.plannedAt(x, z) + " (natural " + plan.naturalAt(x, z) + ")");
				}
			}
		}
	}

	/*
	 * powder snow two deep on the snow blocks: not ground (the plan reads the snow block under it, the cut keeps the
	 * powder snow of a column it does not change), never the top block of a levelled column, and every column ends at the plan
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = "core_empty", batch = "terrain_plan_snow")
	public static void powderSnowIsNotGround(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		StructureBB bb = snowySite(helper, 2, GROUND + 6);
		for (BlockPos p : BlockPos.betweenClosed(bb.min.getX() - 24, GROUND + 1, bb.min.getZ() - 24, bb.max.getX() + 24, GROUND + 2, bb.max.getZ() + 24)) {
			level.setBlock(p, Blocks.POWDER_SNOW.defaultBlockState(), 2);
		}
		int x = bb.max.getX() + 1;
		TerrainPlan probe = TerrainPlan.of(level, bb, null, 0, 3, (a, b) -> GROUND + 5);
		if (probe.naturalAt(x, bb.min.getZ()) != GROUND || probe.keepTo(x, bb.min.getZ(), 0) != GROUND + 2) {
			helper.fail("under powder snow: natural " + probe.naturalAt(x, bb.min.getZ()) + " (the snow block is at " + GROUND + "), the cut keeps to " + probe.keepTo(x, bb.min.getZ(), 0) + " (the powder snow's top is " + (GROUND + 2) + ")");
		}
		SmoothingMatrix matrix = new SmoothingMatrixBuilder(level, bb, 6, GROUND + 5, p -> Blocks.STONE_BRICKS.defaultBlockState()).build();
		TerrainPlan plan = TerrainPlan.of(level, bb, matrix, 0, 3, (a, b) -> GROUND + 5);
		for (SmoothingPoint point : matrix.getPointsOfType(PointType.SMOOTHED_BORDER)) {
			if (point.getBlockState() != null && point.getBlockState().is(Blocks.POWDER_SNOW)) {
				helper.fail("the levelled column " + point.getWorldPos().getX() + " " + point.getWorldPos().getZ() + " gets powder snow as its top block");
			}
		}
		applyAndCheck(helper, matrix, plan, bb, 6, "powder snow");
		helper.succeed();
	}

	/*
	 * rough snowy ground (snow blocks of random height, a snow layer on each), the structure on a raised floor: after the
	 * step rule and the edge pass every column ends at its planned ground (none is planned to the top of its snow layer)
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = "core_empty", batch = "terrain_plan_snow", timeoutTicks = 400)
	public static void roughSnowyGroundEndsAtThePlan(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		for (int site = 0; site < 6; site++) {
			StructureBB bb = snowySite(helper, 3 + site, GROUND + 4 + site);
			java.util.Random random = new java.util.Random(7919L * site + 13);
			for (int x = bb.min.getX() - 24; x <= bb.max.getX() + 24; x++) {
				for (int z = bb.min.getZ() - 24; z <= bb.max.getZ() + 24; z++) {
					int top = GROUND + random.nextInt(6);
					for (int y = GROUND; y <= GROUND + 8; y++) {
						level.setBlock(new BlockPos(x, y, z), y < top ? Blocks.DIRT.defaultBlockState() : y == top ? Blocks.SNOW_BLOCK.defaultBlockState()
								: y == top + 1 ? Blocks.SNOW.defaultBlockState() : Blocks.AIR.defaultBlockState(), 2);
					}
				}
			}
			int floor = bb.min.getY() - 1;
			SmoothingMatrix matrix = new SmoothingMatrixBuilder(level, bb, 8, floor, p -> Blocks.STONE_BRICKS.defaultBlockState()).build();
			TerrainPlan plan = TerrainPlan.of(level, bb, matrix, 0, 3, (a, b) -> floor);
			applyAndCheck(helper, matrix, plan, bb, 8, "rough site " + site);
		}
		helper.succeed();
	}

	/*
	 * the snow rule and the edge pass do not cycle: flat snowy ground, the structure's edge 3 over the snow block, the
	 * matrix wanting no change (ring 1 would be raised exactly to the top of its snow layer every round)
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = "core_empty", batch = "terrain_plan_snow")
	public static void snowAndEdgePassSettle(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		StructureBB bb = snowySite(helper, 9, GROUND + 1);
		SmoothingMatrix matrix = new SmoothingMatrixBuilder(level, bb, 3, GROUND, p -> Blocks.STONE_BRICKS.defaultBlockState()).build();
		TerrainPlan plan = TerrainPlan.of(level, bb, matrix, 0, 3, (a, b) -> GROUND + 3);
		if (plan.rounds() > 8) {
			helper.fail("the plan took " + plan.rounds() + " rounds of step rule, edge pass and snow rule");
		}
		helper.succeed();
	}

	/* a column the matrix changes on snowy ground gets the snow block, its own natural top, not the biome's grass */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = "core_empty", batch = "terrain_plan_snow")
	public static void changedColumnsKeepTheirNaturalTop(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		StructureBB bb = snowySite(helper, 10, GROUND + 5);
		SmoothingMatrix matrix = new SmoothingMatrixBuilder(level, bb, 6, GROUND + 4, p -> Blocks.STONE_BRICKS.defaultBlockState()).build();
		TerrainPlan plan = TerrainPlan.of(level, bb, matrix, 0, 3, (a, b) -> GROUND + 4);
		matrix.apply(level, p -> level.setBlock(p, Blocks.AIR.defaultBlockState(), 2));
		int changed = 0;
		for (int x = bb.min.getX() - 6; x <= bb.max.getX() + 6; x++) {
			for (int z = bb.min.getZ() - 6; z <= bb.max.getZ() + 6; z++) {
				if (x >= bb.min.getX() && x <= bb.max.getX() && z >= bb.min.getZ() && z <= bb.max.getZ() || plan.plannedAt(x, z) == plan.naturalAt(x, z)) {
					continue;
				}
				changed++;
				int y = groundTop(level, x, z);
				net.minecraft.world.level.block.state.BlockState top = level.getBlockState(new BlockPos(x, y, z));
				if (!top.is(Blocks.SNOW_BLOCK)) {
					helper.fail("the changed column " + x + " " + z + " ends with " + top.getBlock() + " on top, its natural top was a snow block");
				}
			}
		}
		if (changed == 0) {
			helper.fail("no column was changed: the site does not exercise the blend border");
		}
		helper.succeed();
	}

	/*
	 * a pond beside the structure, inside the template's border: the blend raises the ground toward the structure, but a
	 * changed column beside water that stays keeps the step rule against the pond's floor (the bank face is seen through it)
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = "core_empty", batch = "terrain_plan_snow")
	public static void pondBankKeepsTheStepRuleToTheFloor(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		StructureBB bb = snowySite(helper, 11, GROUND + 4);
		//plain grass ground at GROUND, a pond 2 deep (floor GROUND - 2) east of the box, 3 to 7 out
		for (BlockPos p : BlockPos.betweenClosed(bb.min.getX() - 24, GROUND, bb.min.getZ() - 24, bb.max.getX() + 24, GROUND + 1, bb.max.getZ() + 24)) {
			level.setBlock(p, p.getY() == GROUND ? Blocks.GRASS_BLOCK.defaultBlockState() : Blocks.AIR.defaultBlockState(), 2);
		}
		for (BlockPos p : BlockPos.betweenClosed(bb.max.getX() + 3, GROUND - 1, bb.min.getZ() - 2, bb.max.getX() + 7, GROUND, bb.max.getZ() + 2)) {
			level.setBlock(p, Blocks.WATER.defaultBlockState(), 2);
		}
		int floor = GROUND - 2;
		SmoothingMatrix matrix = new SmoothingMatrixBuilder(level, bb, 8, GROUND + 3, p -> Blocks.STONE_BRICKS.defaultBlockState()).build();
		TerrainPlan.of(level, bb, matrix, 0, 3, (a, b) -> GROUND + 3, 10);
		matrix.apply(level, p -> level.setBlock(p, Blocks.AIR.defaultBlockState(), 2));
		for (int x = bb.min.getX() - 8; x <= bb.max.getX() + 8; x++) {
			for (int z = bb.min.getZ() - 8; z <= bb.max.getZ() + 8; z++) {
				if (x >= bb.min.getX() && x <= bb.max.getX() && z >= bb.min.getZ() && z <= bb.max.getZ()) {
					continue;
				}
				for (int[] d : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
					BlockPos water = new BlockPos(x + d[0], GROUND, z + d[1]);
					if (!level.getBlockState(water).is(Blocks.WATER) || level.getBlockState(new BlockPos(x, GROUND, z)).is(Blocks.WATER)) {
						continue;
					}
					int top = groundTop(level, x, z);
					//natural: grass at GROUND beside the floor at GROUND - 2, a step of 2
					if (top > GROUND && top - floor > 2) {
						helper.fail("the raised column " + x + " " + z + " ends at " + top + " beside the pond at " + water.getX() + " " + water.getZ() + " (floor " + floor + ")");
					}
				}
			}
		}
		helper.succeed();
	}

	/*
	 * the edge pass measures a water neighbour that stays at its floor, as the step rule does: a levelled bank column
	 * beside the footprint edge, pulled up toward the structure, is not raised over the rule against deep water beside it
	 * (water outside the template's border, which the blend never raises)
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = "core_empty", batch = "terrain_plan_snow")
	public static void edgePassMeasuresWaterAtItsFloor(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		StructureBB bb = snowySite(helper, 12, GROUND + 6);
		//plain grass ground at GROUND, deep water (floor GROUND - 4, surface GROUND) 2 to 4 out east of the box
		for (BlockPos p : BlockPos.betweenClosed(bb.min.getX() - 24, GROUND, bb.min.getZ() - 24, bb.max.getX() + 24, GROUND + 1, bb.max.getZ() + 24)) {
			level.setBlock(p, p.getY() == GROUND ? Blocks.GRASS_BLOCK.defaultBlockState() : Blocks.AIR.defaultBlockState(), 2);
		}
		for (BlockPos p : BlockPos.betweenClosed(bb.max.getX() + 2, GROUND - 3, bb.min.getZ() - 1, bb.max.getX() + 4, GROUND, bb.max.getZ() + 1)) {
			level.setBlock(p, Blocks.WATER.defaultBlockState(), 2);
		}
		int floor = GROUND - 4;
		SmoothingMatrix matrix = new SmoothingMatrixBuilder(level, bb, 3, GROUND + 5, p -> Blocks.STONE_BRICKS.defaultBlockState()).build();
		TerrainPlan plan = TerrainPlan.of(level, bb, matrix, 0, 3, (a, b) -> GROUND + 5, 1);
		int x = bb.max.getX() + 1; //ring 1, its east neighbour is water
		for (int z = bb.min.getZ(); z <= bb.max.getZ(); z++) {
			if (plan.plannedAt(x + 1, z) != plan.naturalAt(x + 1, z)) {
				helper.fail("the water column " + (x + 1) + " " + z + " outside the template's border was changed: " + plan.naturalAt(x + 1, z) + " -> " + plan.plannedAt(x + 1, z));
			}
			int allowed = Math.max(2, GROUND - floor);
			if (plan.plannedAt(x, z) - floor > allowed) {
				helper.fail("the bank column " + x + " " + z + " is planned at " + plan.plannedAt(x, z) + " beside water with its floor at " + floor + ": a step of " + (plan.plannedAt(x, z) - floor)
						+ ", the rule allows " + allowed);
			}
		}
		helper.succeed();
	}
}
