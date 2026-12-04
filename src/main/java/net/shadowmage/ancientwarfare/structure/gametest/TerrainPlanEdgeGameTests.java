package net.shadowmage.ancientwarfare.structure.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.structure.config.AWStructureStatics;
import net.shadowmage.ancientwarfare.structure.template.StructureTemplate;
import net.shadowmage.ancientwarfare.structure.template.build.StructureBB;
import net.shadowmage.ancientwarfare.structure.template.build.validation.StructureValidationType;
import net.shadowmage.ancientwarfare.structure.template.build.validation.StructureValidator;
import net.shadowmage.ancientwarfare.structure.template.build.validation.TerrainPlan;
import net.shadowmage.ancientwarfare.structure.template.build.validation.border.SmoothingMatrixBuilder;
import net.shadowmage.ancientwarfare.structure.template.build.validation.properties.StructureValidationProperties;
import net.shadowmage.ancientwarfare.structure.template.scan.TemplateScanner;

import java.util.Collections;

/*
 * World generation's site preparation beside a bank 15 blocks over the structure's top: the straight steps between
 * columns outside the footprint stay within 2 (or the natural step), what cannot be stepped down within the rings stands
 * at the footprint edge against the structure, and with the slope cut's 8 rings that remainder is smaller than with 5.
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class TerrainPlanEdgeGameTests {
	private static final int GROUND = 70;
	private static final int BANK = 15;

	/* a 5 x 4 x 5 hut (stone brick floor, lapis corner posts) scanned in the test area, ground validation with border 3 */
	private static StructureTemplate hut(GameTestHelper helper) {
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
		StructureTemplate template = TemplateScanner.scan(level, Collections.emptySet(), min, max, min.offset(2, 0, 0), 0, "gametest_terrain_plan_edge");
		StructureValidator validator = StructureValidationType.GROUND.getValidator();
		validator.setPropertyValue(StructureValidationProperties.BORDER_SIZE, 3);
		validator.setPropertyValue(StructureValidationProperties.MAX_FILL, 20);
		validator.setPropertyValue(StructureValidationProperties.MAX_LEVELING, 0);
		validator.setPropertyValue(StructureValidationProperties.BIOME_WHITE_LIST, false);
		template.setValidationSettings(validator);
		return template;
	}

	/* flat dirt to GROUND on a far site, the hut's floor at GROUND + 1, a bank BANK over its top north of the footprint */
	private static StructureBB site(GameTestHelper helper, StructureTemplate template, int index, BlockPos[] keyOut) {
		ServerLevel level = helper.getLevel();
		BlockPos far = helper.absolutePos(BlockPos.ZERO).offset(-9300 - index * 96, 0, 9300);
		for (int cx = (far.getX() - 32) >> 4; cx <= (far.getX() + 32) >> 4; cx++) {
			for (int cz = (far.getZ() - 32) >> 4; cz <= (far.getZ() + 32) >> 4; cz++) {
				level.getChunk(cx, cz);
			}
		}
		StructureBB probe = new StructureBB(far, Direction.SOUTH, template.getSize(), template.getOffset());
		BlockPos key = far.offset(0, GROUND + 1 - probe.min.getY(), 0);
		StructureBB bb = new StructureBB(key, Direction.SOUTH, template.getSize(), template.getOffset());
		int bankTop = bb.max.getY() + BANK;
		for (BlockPos p : BlockPos.betweenClosed(bb.min.getX() - 24, GROUND - 6, bb.min.getZ() - 24, bb.max.getX() + 24, bankTop + 20, bb.max.getZ() + 24)) {
			boolean bank = p.getZ() < bb.min.getZ() && p.getY() <= bankTop;
			level.setBlock(p, p.getY() <= GROUND || bank ? Blocks.DIRT.defaultBlockState() : Blocks.AIR.defaultBlockState(), 2);
		}
		keyOut[0] = key;
		return bb;
	}

	private static int top(ServerLevel level, int x, int z, int from) {
		int y = from;
		while (y > GROUND - 6 && level.getBlockState(new BlockPos(x, y, z)).isAir()) {
			y--;
		}
		return y;
	}

	private static int ring(StructureBB bb, int x, int z) {
		return Math.max(0, Math.max(Math.max(bb.min.getX() - x, x - bb.max.getX()), Math.max(bb.min.getZ() - z, z - bb.max.getZ())));
	}

	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = "core_empty", batch = "terrain_plan_edge")
	public static void bankRemainderStandsAtTheEdge(GameTestHelper helper) {
		if (AWStructureStatics.structureMaxOverhead <= 0 || !AWStructureStatics.structureMinBlendBorder) {
			helper.fail("the world-gen blend and overhead keys are not on");
		}
		ServerLevel level = helper.getLevel();
		StructureTemplate template = hut(helper);
		BlockPos[] key = new BlockPos[1];
		//the reference: the same site, the same blend border, the plan with the slope cut's former 5 rings
		StructureBB ref = site(helper, template, 0, key);
		int groundY = ref.min.getY() + template.getOffset().getY() - 1;
		TerrainPlan five = TerrainPlan.of(level, ref, new SmoothingMatrixBuilder(level, ref, 8, groundY, p -> Blocks.STONE_BRICKS.defaultBlockState()).build(), 5, 3,
				(x, z) -> ring(ref, x, z) == 0 ? ref.min.getY() : ref.min.getY() - 1);
		int midX = ref.min.getX() + 2;
		int edgeTop = ref.min.getY(); //the hut's floor: the template's top at the middle of its north edge
		int remainderFive = five.plannedAt(midX, ref.min.getZ() - 1) - edgeTop;

		StructureBB bb = site(helper, template, 1, key);
		int from = bb.max.getY() + BANK + 10;
		int reach = 11;
		int size = bb.getXSize() + 2 * reach;
		int sizeZ = bb.getZSize() + 2 * reach;
		int[] natural = new int[size * sizeZ];
		for (int i = 0; i < natural.length; i++) {
			natural[i] = top(level, bb.min.getX() - reach + i / sizeZ, bb.min.getZ() - reach + i % sizeZ, from);
		}
		template.getValidationSettings().preGenerationWorldGen(level, key[0], Direction.SOUTH, template, bb);
		int[] now = new int[natural.length];
		for (int i = 0; i < now.length; i++) {
			now[i] = top(level, bb.min.getX() - reach + i / sizeZ, bb.min.getZ() - reach + i % sizeZ, from);
		}
		for (int i = 0; i < now.length; i++) {
			int x = bb.min.getX() - reach + i / sizeZ;
			int z = bb.min.getZ() - reach + i % sizeZ;
			if (ring(bb, x, z) == 0) {
				continue;
			}
			for (int j : new int[]{i + sizeZ, i + 1}) {
				if (j >= now.length || (j == i + 1 && (i + 1) % sizeZ == 0)) {
					continue;
				}
				int xj = bb.min.getX() - reach + j / sizeZ;
				int zj = bb.min.getZ() - reach + j % sizeZ;
				if (ring(bb, xj, zj) == 0 || ring(bb, x, z) > 10 || ring(bb, xj, zj) > 10 || now[i] == natural[i] && now[j] == natural[j]) {
					continue;
				}
				int step = Math.abs(now[i] - now[j]);
				if (step > Math.max(2, Math.abs(natural[i] - natural[j]))) {
					helper.fail("a step of " + step + " (natural " + Math.abs(natural[i] - natural[j]) + ") between " + x + " " + z + " and " + xj + " " + zj + " (" + now[i] + " / " + now[j] + ")");
				}
			}
		}
		int remainder = top(level, bb.min.getX() + 2, bb.min.getZ() - 1, from) - bb.min.getY(); //against the hut's floor at the edge
		net.shadowmage.ancientwarfare.structure.AncientWarfareStructure.LOG.info("GameTest bank remainder at the edge: {}, with 5 rings {}", remainder, remainderFive);
		if (remainder <= 2) {
			helper.fail("no remainder at the edge (" + remainder + "): the test bank does not exercise it");
		}
		if (remainder >= remainderFive) {
			helper.fail("the remainder at the edge is " + remainder + ", with 5 rings it is " + remainderFive);
		}
		helper.succeed();
	}
}
