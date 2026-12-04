package net.shadowmage.ancientwarfare.structure.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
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
import net.shadowmage.ancientwarfare.structure.template.build.validation.properties.StructureValidationProperties;
import net.shadowmage.ancientwarfare.structure.worldgen.WorldStructureGenerator;

import java.util.Collections;

/*
 * World generation refuses a ground structure where the underfill below its footprint would be deeper than
 * structure_max_underfill_depth (default 8, 0 = no limit). The site: a stone block 20 high covering the footprint and its
 * border, its top as the ground of the footprint, with a hole (air or water) under part of the footprint. The border
 * ring stands on the stone, so only the depth check can refuse the site.
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class UnderfillDepthGameTests {
	private static final String TEMPLATE = "automation_empty";
	private static final int HEIGHT = 20;

	private static void check(GameTestHelper helper, boolean condition, String message) {
		if (!condition) {
			helper.fail(message);
		}
	}

	/* the hole under the footprint, relative to bb.min: x and z from..to (inclusive), depth blocks down from the stone top */
	private record Hole(int fromX, int toX, int fromZ, int toZ, int depth, boolean water) {}

	/* builds the site in a far chunk with the footprint at x and z offset inChunk inside its chunk, returns whether world generation's validation accepts it */
	private static boolean validates(GameTestHelper helper, int index, int size, int border, int inChunk, Hole hole) {
		ServerLevel level = helper.getLevel();
		BlockPos far = helper.absolutePos(BlockPos.ZERO).offset(-7300, 0, 7300 + index * 64);
		far = new BlockPos((far.getX() & ~15) + inChunk, far.getY(), (far.getZ() & ~15) + inChunk);
		level.getChunk(far.getX() >> 4, far.getZ() >> 4);
		int flat = WorldStructureGenerator.getTargetY(level, far.getX(), far.getZ(), false);
		int top = flat + HEIGHT;
		Vec3i dims = new Vec3i(size, 3, size);
		StructureTemplate template = new StructureTemplate("gametest_underfill_depth", Collections.emptySet(), dims, Vec3i.ZERO);
		StructureValidator validator = StructureValidationType.GROUND.getValidator();
		validator.setPropertyValue(StructureValidationProperties.BORDER_SIZE, border);
		validator.setPropertyValue(StructureValidationProperties.MAX_FILL, 0);
		validator.setPropertyValue(StructureValidationProperties.MAX_LEVELING, 0);
		validator.setPropertyValue(StructureValidationProperties.BIOME_WHITE_LIST, false);
		validator.setPropertyValue(StructureValidationProperties.MIN_GENERATION_HEIGHT, level.getMinBuildHeight());
		validator.setPropertyValue(StructureValidationProperties.MAX_GENERATION_HEIGHT, level.getMaxBuildHeight());
		template.setValidationSettings(validator);
		StructureBB probe = new StructureBB(new BlockPos(far.getX(), top + 1, far.getZ()), Direction.NORTH, dims, Vec3i.ZERO);
		//shift the site so the footprint's min corner is the chosen spot (the spawn column stays in the footprint)
		BlockPos site = new BlockPos(far.getX() + far.getX() - probe.min.getX(), top + 1, far.getZ() + far.getZ() - probe.min.getZ());
		StructureBB bb = new StructureBB(site, Direction.NORTH, dims, Vec3i.ZERO);
		check(helper, bb.min.getX() == far.getX() && bb.min.getZ() == far.getZ() && bb.min.getY() == top + 1, "the footprint starts at " + bb.min + ", not " + far.atY(top + 1));
		int pad = border + 1;
		for (int x = bb.min.getX() - pad; x <= bb.max.getX() + pad; x++) {
			for (int z = bb.min.getZ() - pad; z <= bb.max.getZ() + pad; z++) {
				int rx = x - bb.min.getX();
				int rz = z - bb.min.getZ();
				boolean inHole = hole != null && rx >= hole.fromX() && rx <= hole.toX() && rz >= hole.fromZ() && rz <= hole.toZ();
				for (int y = flat + 1; y <= top; y++) {
					BlockState state = Blocks.STONE.defaultBlockState();
					if (inHole && y > top - hole.depth()) {
						state = hole.water() ? Blocks.WATER.defaultBlockState() : Blocks.AIR.defaultBlockState();
					}
					level.setBlock(new BlockPos(x, y, z), state, 2);
				}
			}
		}
		return validator.validatePlacement(level, site.getX(), site.getY(), site.getZ(), Direction.NORTH, template, bb);
	}

	/* a 19-deep drop under the middle of a 9x9 footprint (the pillar found: 19 blocks of fill): refused at the default limit, accepted with the limit off; flat ground is accepted */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "underfill_depth")
	public static void deepDropIsRefusedAtTheDefault(GameTestHelper helper) {
		int before = AWStructureStatics.structureMaxUnderfillDepth;
		check(helper, before == 8, "the limit is " + before + ", not the default 8");
		Hole deep = new Hole(3, 5, 3, 5, 19, false);
		boolean flat = validates(helper, 0, 9, 0, 2, null);
		boolean deepAtDefault = validates(helper, 1, 9, 0, 2, deep);
		boolean deepWithoutLimit;
		try {
			AWStructureStatics.structureMaxUnderfillDepth = 0;
			deepWithoutLimit = validates(helper, 2, 9, 0, 2, deep);
		}
		finally {
			AWStructureStatics.structureMaxUnderfillDepth = before;
		}
		check(helper, flat, "flat ground was refused");
		check(helper, !deepAtDefault, "a 19-deep drop was accepted at the default limit");
		check(helper, deepWithoutLimit, "a 19-deep drop was refused with the limit off");
		helper.succeed();
	}

	/* a 5-deep drop is within the default limit */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "underfill_depth")
	public static void shallowDropIsAccepted(GameTestHelper helper) {
		check(helper, validates(helper, 3, 9, 0, 2, new Hole(3, 5, 3, 5, 5, false)), "a 5-deep drop was refused");
		helper.succeed();
	}

	/* a 7x7 footprint with border 6 inside one chunk (its ring reaches the chunks on both sides) over a 20-deep drop is refused */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "underfill_depth")
	public static void footprintInsideOneChunkIsChecked(GameTestHelper helper) {
		check(helper, validates(helper, 4, 7, 6, 4, new Hole(1, 5, 1, 5, 20, false)) == false, "a 7x7 footprint with border 6 inside one chunk was accepted over a 20-deep drop");
		helper.succeed();
	}

	/* half of the footprint over 15-deep water, flat land beside it: the depth counts from the water surface, accepted at the default */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "underfill_depth")
	public static void deepWaterCountsFromItsSurface(GameTestHelper helper) {
		check(helper, validates(helper, 5, 9, 0, 2, new Hole(5, 8, 0, 8, 15, true)), "a footprint half over 15-deep water was refused");
		helper.succeed();
	}
}
