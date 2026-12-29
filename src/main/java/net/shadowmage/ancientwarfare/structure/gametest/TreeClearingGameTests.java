package net.shadowmage.ancientwarfare.structure.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.structure.template.StructureTemplate;
import net.shadowmage.ancientwarfare.structure.template.build.ResumableSteps;
import net.shadowmage.ancientwarfare.structure.template.build.StructureBB;
import net.shadowmage.ancientwarfare.structure.template.build.validation.StructureValidationType;
import net.shadowmage.ancientwarfare.structure.template.build.validation.StructureValidator;
import net.shadowmage.ancientwarfare.structure.template.build.validation.TreeClearing;
import net.shadowmage.ancientwarfare.structure.template.build.validation.properties.StructureValidationProperties;
import net.shadowmage.ancientwarfare.structure.worldgen.WorldStructureGenerator;

import java.util.Collections;

/*
 * Improvement (not baseline, budgeted_placement): the trees on a structure's site are cleared in slices. In a wood whose
 * trees all touch, the slices leave exactly the blocks the undivided clearing leaves.
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class TreeClearingGameTests {
	private static final String TEMPLATE = "automation_empty";
	private static final int SIZE = 9;
	private static final int GROUND = 40;
	private static final int HILL = 45;
	private static final int AROUND = 16;
	private static final int TOP = 70;

	private static void check(GameTestHelper helper, boolean condition, String message) {
		if (!condition) {
			helper.fail(message);
		}
	}

	private record Site(ServerLevel level, BlockPos pos, StructureBB bb, StructureTemplate template, StructureValidator validator) {
		int trees() {
			int found = 0;
			for (BlockPos p : BlockPos.betweenClosed(bb.min.getX() - AROUND, GROUND, bb.min.getZ() - AROUND, bb.max.getX() + AROUND, TOP, bb.max.getZ() + AROUND)) {
				BlockState state = level.getBlockState(p);
				if (state.is(BlockTags.LOGS) || state.is(BlockTags.LEAVES)) {
					found++;
				}
			}
			return found;
		}
	}

	/* stone at GROUND, a hill at HILL on the east side, and a tree every 4 blocks with touching crowns */
	private static Site site(GameTestHelper helper, int index) {
		ServerLevel level = helper.getLevel();
		BlockPos far = helper.absolutePos(BlockPos.ZERO).offset(-12300, 0, 12300 + index * 128);
		for (int cx = (far.getX() - 32) >> 4; cx <= (far.getX() + SIZE + 32) >> 4; cx++) {
			for (int cz = (far.getZ() - 32) >> 4; cz <= (far.getZ() + SIZE + 32) >> 4; cz++) {
				level.getChunk(cx, cz);
			}
		}
		int flat = WorldStructureGenerator.getTargetY(level, far.getX(), far.getZ(), false);
		Vec3i dims = new Vec3i(SIZE, 4, SIZE);
		StructureTemplate template = new StructureTemplate("gametest_tree_clearing", Collections.emptySet(), dims, Vec3i.ZERO);
		template.setBlockRules(new java.util.HashMap<>());
		template.setTemplateData(new short[SIZE * 4 * SIZE]);
		StructureValidator validator = StructureValidationType.GROUND.getValidator();
		validator.setPropertyValue(StructureValidationProperties.BORDER_SIZE, 4);
		validator.setPropertyValue(StructureValidationProperties.MAX_FILL, 0);
		validator.setPropertyValue(StructureValidationProperties.MAX_LEVELING, 0);
		validator.setPropertyValue(StructureValidationProperties.BIOME_WHITE_LIST, false);
		validator.setPropertyValue(StructureValidationProperties.MIN_GENERATION_HEIGHT, level.getMinBuildHeight());
		validator.setPropertyValue(StructureValidationProperties.MAX_GENERATION_HEIGHT, level.getMaxBuildHeight());
		template.setValidationSettings(validator);
		BlockPos pos = new BlockPos(far.getX(), GROUND + 1, far.getZ());
		StructureBB bb = new StructureBB(pos, Direction.NORTH, dims, Vec3i.ZERO);
		check(helper, bb.min.equals(pos), "the footprint starts at " + bb.min + ", not " + pos);
		int minX = bb.min.getX() - AROUND;
		int minZ = bb.min.getZ() - AROUND;
		int maxX = bb.max.getX() + AROUND;
		int maxZ = bb.max.getZ() + AROUND;
		//the same place is used again: what the run before left goes first
		for (BlockPos p : BlockPos.betweenClosed(minX, GROUND + 1, minZ, maxX, TOP, maxZ)) {
			if (!level.getBlockState(p).isAir()) {
				level.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
			}
		}
		for (int x = minX; x <= maxX; x++) {
			int top = x > bb.max.getX() - 2 ? HILL : GROUND;
			for (int z = minZ; z <= maxZ; z++) {
				//also the upper layers of the ground, which the run before may have changed
				for (int y = Math.min(flat + 1, GROUND - 5); y <= top; y++) {
					level.setBlock(new BlockPos(x, y, z), Blocks.STONE.defaultBlockState(), 2);
				}
			}
		}
		BlockState leaves = Blocks.OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
		for (int x = minX + 2; x <= maxX - 2; x += 4) {
			int ground = x > bb.max.getX() - 2 ? HILL : GROUND;
			for (int z = minZ + 2; z <= maxZ - 2; z += 4) {
				for (BlockPos p : BlockPos.betweenClosed(x - 2, HILL + 5, z - 2, x + 2, HILL + 7, z + 2)) {
					level.setBlock(p, leaves, 2);
				}
				for (int y = ground + 1; y <= HILL + 6; y++) {
					level.setBlock(new BlockPos(x, y, z), Blocks.OAK_LOG.defaultBlockState(), 2);
				}
			}
		}
		return new Site(level, pos, bb, template, validator);
	}

	private static java.util.Map<BlockPos, BlockState> blocks(Site s) {
		java.util.Map<BlockPos, BlockState> ret = new java.util.HashMap<>();
		for (BlockPos p : BlockPos.betweenClosed(s.bb().min.getX() - AROUND, GROUND - 5, s.bb().min.getZ() - AROUND, s.bb().max.getX() + AROUND, TOP, s.bb().max.getZ() + AROUND)) {
			ret.put(p.immutable(), s.level().getBlockState(p));
		}
		return ret;
	}

	private static String difference(java.util.Map<BlockPos, BlockState> undivided, java.util.Map<BlockPos, BlockState> sliced) {
		int n = 0;
		String first = "";
		for (java.util.Map.Entry<BlockPos, BlockState> e : undivided.entrySet()) {
			if (e.getValue() != sliced.get(e.getKey())) {
				if (n++ == 0) {
					first = " blocks, for example " + e.getKey() + ": undivided " + e.getValue() + ", in slices " + sliced.get(e.getKey());
				}
			}
		}
		return n == 0 ? null : n + first;
	}

	/* one log of the wood: TreeClearing worked with no time left in any call against clearNow */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "tree_clearing", timeoutTicks = 400)
	public static void improvementTreeClearedInSlicesIsTheSameTree(GameTestHelper helper) {
		Site whole = site(helper, 0);
		int before = whole.trees();
		BlockPos log = new BlockPos(whole.bb().min.getX() - AROUND + 2 + 16, GROUND + 3, whole.bb().min.getZ() - AROUND + 2 + 16);
		check(helper, whole.level().getBlockState(log).is(BlockTags.LOGS), "no log at " + log);
		TreeClearing.clearNow(whole.level(), log, whole.bb());
		int cleared = before - whole.trees();
		var undivided = blocks(whole);
		Site sliced = site(helper, 0);
		TreeClearing clearing = new TreeClearing(sliced.level(), sliced.bb());
		clearing.add(log);
		int slices = 1;
		while (!clearing.work(System.nanoTime(), false)) {
			slices++;
			check(helper, slices < 100000, "the clearing does not end");
		}
		check(helper, clearing.isEmpty(), "work is left after the last slice");
		check(helper, cleared > 300, "only " + cleared + " tree blocks were cleared, too few to test anything");
		check(helper, slices > 10, "the tree was cleared in " + slices + " slices");
		String different = difference(undivided, blocks(sliced));
		check(helper, different == null, "in slices it differs in " + different);
		AncientWarfare.LOG.info("tree clearing: {} tree blocks, {} slices, same blocks", cleared, slices);
		helper.succeed();
	}

	/* the whole preparation of a site (blend border, slope cut, underfill) in slices against the undivided one */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "tree_clearing", timeoutTicks = 400)
	public static void improvementWoodedSitePreparedInSlicesIsTheSame(GameTestHelper helper) {
		Site whole = site(helper, 1);
		int before = whole.trees();
		whole.validator().preGenerationWorldGen(whole.level(), whole.pos(), Direction.NORTH, whole.template(), whole.bb());
		int cleared = before - whole.trees();
		var undivided = blocks(whole);
		//control: the undivided preparation gives the same twice
		Site again = site(helper, 1);
		again.validator().preGenerationWorldGen(again.level(), again.pos(), Direction.NORTH, again.template(), again.bb());
		String control = difference(undivided, blocks(again));
		check(helper, control == null, "two undivided preparations differ in " + control);
		Site sliced = site(helper, 1);
		ResumableSteps steps = sliced.validator().preGenerationSteps(sliced.level(), sliced.pos(), Direction.NORTH, sliced.template(), sliced.bb());
		int slices = 1;
		while (!steps.run(System.nanoTime(), false)) {
			slices++;
			check(helper, slices < 1000000, "the preparation does not end");
		}
		check(helper, cleared > 300, "only " + cleared + " tree blocks were cleared, too few to test anything");
		check(helper, slices > 10, "the site was prepared in " + slices + " slices");
		String different = difference(undivided, blocks(sliced));
		check(helper, different == null, "in slices it differs in " + different);
		AncientWarfare.LOG.info("tree clearing: {} tree blocks, {} slices, same blocks", cleared, slices);
		helper.succeed();
	}
}
