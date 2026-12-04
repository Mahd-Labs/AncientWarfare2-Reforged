package net.shadowmage.ancientwarfare.structure.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.structure.config.AWStructureStatics;
import net.shadowmage.ancientwarfare.structure.template.StructureTemplate;
import net.shadowmage.ancientwarfare.structure.template.build.StructureBB;
import net.shadowmage.ancientwarfare.structure.template.build.validation.StructureValidationType;
import net.shadowmage.ancientwarfare.structure.template.build.validation.StructureValidator;
import net.shadowmage.ancientwarfare.structure.template.build.validation.properties.StructureValidationProperties;
import net.shadowmage.ancientwarfare.structure.worldgen.WorldStructureGenerator;

import java.util.Collections;

/*
 * World-gen ground structures blend into the terrain: a site under more than structure_max_overhead of terrain is
 * refused, the terrain above a structure is cut as a slope (one block higher per block outward, from 3 over the top)
 * instead of a straight box, and a template with border 0 gets a smoothing border scaled to the height step at its edge.
 * Each site is built on the flat ground of a far chunk.
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class StructureBlendingGameTests {
	private static final String TEMPLATE = "automation_empty";

	private static void check(GameTestHelper helper, boolean condition, String message) {
		if (!condition) {
			helper.fail(message);
		}
	}

	private record Site(ServerLevel level, int flat, BlockPos pos, StructureBB bb, StructureTemplate template, StructureValidator validator) {
		int top(int x, int z) {
			return WorldStructureGenerator.getTargetY(level, x, z, false, bb.max.getY() + 60);
		}

		void fill(int minX, int maxX, int minZ, int maxZ, int fromY, int toY) {
			for (int x = minX; x <= maxX; x++) {
				for (int z = minZ; z <= maxZ; z++) {
					for (int y = fromY; y <= toY; y++) {
						level.setBlock(new BlockPos(x, y, z), Blocks.STONE.defaultBlockState(), 2);
					}
				}
			}
		}
	}

	/* a ground template of the given size (border 0, no fill or leveling) with its footprint's min corner at a far spot on the flat ground */
	private static Site site(GameTestHelper helper, int index, int size, int raiseTo) {
		ServerLevel level = helper.getLevel();
		BlockPos far = helper.absolutePos(BlockPos.ZERO).offset(7700, 0, -7700 - index * 96);
		level.getChunk(far.getX() >> 4, far.getZ() >> 4);
		int flat = WorldStructureGenerator.getTargetY(level, far.getX(), far.getZ(), false);
		if (raiseTo > flat) { //a stone plateau as the ground, for a site above y 0
			for (int x = far.getX() - 16; x <= far.getX() + size + 16; x++) {
				for (int z = far.getZ() - 16; z <= far.getZ() + size + 16; z++) {
					for (int y = flat + 1; y <= raiseTo; y++) {
						level.setBlock(new BlockPos(x, y, z), Blocks.STONE.defaultBlockState(), 2);
					}
				}
			}
			flat = raiseTo;
		}
		Vec3i dims = new Vec3i(size, 4, size);
		StructureTemplate template = new StructureTemplate("gametest_blending", Collections.emptySet(), dims, Vec3i.ZERO);
		template.setBlockRules(new java.util.HashMap<>());
		template.setTemplateData(new short[size * 4 * size]);
		StructureValidator validator = StructureValidationType.GROUND.getValidator();
		validator.setPropertyValue(StructureValidationProperties.BORDER_SIZE, 0);
		validator.setPropertyValue(StructureValidationProperties.MAX_FILL, 0);
		validator.setPropertyValue(StructureValidationProperties.MAX_LEVELING, 0);
		validator.setPropertyValue(StructureValidationProperties.BIOME_WHITE_LIST, false);
		validator.setPropertyValue(StructureValidationProperties.MIN_GENERATION_HEIGHT, level.getMinBuildHeight());
		validator.setPropertyValue(StructureValidationProperties.MAX_GENERATION_HEIGHT, level.getMaxBuildHeight());
		template.setValidationSettings(validator);
		BlockPos pos = new BlockPos(far.getX(), flat + 1, far.getZ());
		StructureBB bb = new StructureBB(pos, Direction.NORTH, dims, Vec3i.ZERO);
		check(helper, bb.min.equals(pos), "the footprint starts at " + bb.min + ", not " + pos);
		return new Site(level, flat, pos, bb, template, validator);
	}

	private static boolean validates(Site s) {
		return s.validator().validatePlacement(s.level(), s.pos().getX(), s.pos().getY(), s.pos().getZ(), Direction.NORTH, s.template(), s.bb());
	}

	/* a 5x5 rock overhang 20 above the top of a 9x9 footprint: refused at the default limit, accepted with the limit off (0) */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "structure_blending")
	public static void overhangIsRefusedAtTheDefault(GameTestHelper helper) {
		int before = AWStructureStatics.structureMaxOverhead;
		check(helper, before == 8, "the overhead limit is " + before + ", not the default 8");
		Site s = site(helper, 0, 9, 0);
		int overhang = s.bb().max.getY() + 20;
		s.fill(s.bb().min.getX() + 2, s.bb().min.getX() + 6, s.bb().min.getZ() + 2, s.bb().min.getZ() + 6, overhang, overhang);
		check(helper, s.top(s.bb().min.getX() + 4, s.bb().min.getZ() + 4) == overhang, "the overhang is not the top of the middle column");
		boolean atDefault = validates(s);
		boolean withoutLimit;
		try {
			AWStructureStatics.structureMaxOverhead = 0;
			withoutLimit = validates(s);
		}
		finally {
			AWStructureStatics.structureMaxOverhead = before;
		}
		check(helper, !atDefault, "a site under a 20-high overhang was accepted at the default limit");
		check(helper, withoutLimit, "a site under a 20-high overhang was refused with the limit off");
		helper.succeed();
	}

	/* a bank 5 over the top of a 5x5 structure: the footprint is cleared, ring 1 keeps 4 over the top, ring 2 keeps the bank's 5 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "structure_blending")
	public static void bankIsCutAsASlope(GameTestHelper helper) {
		Site s = site(helper, 1, 5, 0);
		StructureBB bb = s.bb();
		int top = bb.max.getY();
		s.fill(bb.min.getX() - 7, bb.max.getX() + 7, bb.min.getZ() - 7, bb.max.getZ() + 7, s.flat() + 1, top + 5);
		boolean blendBefore = AWStructureStatics.structureMinBlendBorder;
		try {
			AWStructureStatics.structureMinBlendBorder = false; //the cut only, no smoothing border
			s.validator().preGenerationWorldGen(s.level(), s.pos(), Direction.NORTH, s.template(), bb);
		}
		finally {
			AWStructureStatics.structureMinBlendBorder = blendBefore;
		}
		int midZ = bb.min.getZ() + 2;
		int footprint = s.top(bb.min.getX() + 2, midZ);
		int ring1 = s.top(bb.min.getX() - 1, midZ);
		int ring2 = s.top(bb.min.getX() - 2, midZ);
		int ring1East = s.top(bb.max.getX() + 1, midZ);
		check(helper, footprint == top, "footprint column top " + footprint + ", expected the structure top " + top);
		check(helper, ring1 == top + 4 && ring1East == top + 4, "ring 1 tops " + ring1 + " and " + ring1East + ", expected " + (top + 4));
		check(helper, ring2 == top + 5, "ring 2 top " + ring2 + ", expected " + (top + 5));
		helper.succeed();
	}

	/* a border-0 template beside a 4-high step, on a plateau above y 0: the blend border smooths the step, the ring next to the structure comes down */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "structure_blending")
	public static void stepBesideBorderZeroTemplateIsSmoothed(GameTestHelper helper) {
		Site s = site(helper, 2, 5, 20);
		StructureBB bb = s.bb();
		int ground = s.flat();
		s.fill(bb.max.getX() + 1, bb.max.getX() + 12, bb.min.getZ() - 12, bb.max.getZ() + 12, ground + 1, ground + 4);
		int midZ = bb.min.getZ() + 2;
		check(helper, s.top(bb.max.getX() + 1, midZ) == ground + 4, "the step is not 4 high");
		check(helper, AWStructureStatics.structureMinBlendBorder, "structure_min_blend_border is off");
		s.validator().preGenerationWorldGen(s.level(), s.pos(), Direction.NORTH, s.template(), bb);
		int ring1 = s.top(bb.max.getX() + 1, midZ);
		int ring6 = s.top(bb.max.getX() + 6, midZ);
		check(helper, ring1 < ground + 4, "ring 1 beside the step is still " + (ring1 - ground) + " over the structure's ground");
		check(helper, ring6 == ground + 4, "ring 6, outside the blend border, changed to " + (ring6 - ground));
		helper.succeed();
	}
}
