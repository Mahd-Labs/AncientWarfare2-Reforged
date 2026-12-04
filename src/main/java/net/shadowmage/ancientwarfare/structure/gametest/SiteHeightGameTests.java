package net.shadowmage.ancientwarfare.structure.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.structure.config.AWStructureStatics;
import net.shadowmage.ancientwarfare.structure.worldgen.WorldStructureGenerator;

import java.lang.reflect.Field;
import java.util.HashSet;
import java.util.Set;

/*
 * The site height scan (WorldStructureGenerator.getTargetY) passes tree tops: a snow layer lying on leaves or logs is
 * not ground, a snow layer on real ground is, and a leaves block a mod left out of #minecraft:leaves is skipped too.
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class SiteHeightGameTests {
	private static final String TEMPLATE = "automation_empty";

	private static void check(GameTestHelper helper, boolean condition, String message) {
		if (!condition) {
			helper.fail(message);
		}
	}

	private static BlockState leaves(Block block) {
		return block.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
	}

	/* builds ground at relative y 1 and the given blocks above it in one column, returns the absolute ground position */
	private static BlockPos column(GameTestHelper helper, int x, int z, BlockState... above) {
		ServerLevel level = helper.getLevel();
		BlockPos ground = helper.absolutePos(new BlockPos(x, 1, z));
		level.setBlock(ground, Blocks.GRASS_BLOCK.defaultBlockState(), 2);
		for (int i = 0; i < above.length; i++) {
			level.setBlock(ground.above(i + 1), above[i], 2);
		}
		return ground;
	}

	/* the same scan as from the top of the world, started just above the column: the test frame has a roof */
	private static int targetY(GameTestHelper helper, BlockPos pos) {
		return WorldStructureGenerator.getTargetY(helper.getLevel(), pos.getX(), pos.getZ(), false, pos.getY() + 10);
	}

	/* snow on a leaves canopy and on a log top is passed, the scan ends on the ground under the tree */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "site_height")
	public static void snowOnTreeTopsIsNotGround(GameTestHelper helper) {
		BlockState spruce = leaves(Blocks.SPRUCE_LEAVES);
		BlockState snow = Blocks.SNOW.defaultBlockState();
		BlockPos canopy = column(helper, 1, 1, Blocks.SPRUCE_LOG.defaultBlockState(), spruce, spruce, spruce, spruce, snow);
		check(helper, targetY(helper, canopy) == canopy.getY(), "snow on leaves: target " + targetY(helper, canopy) + ", ground " + canopy.getY());
		BlockPos log = column(helper, 3, 1, Blocks.SPRUCE_LOG.defaultBlockState(), Blocks.SPRUCE_LOG.defaultBlockState(), snow);
		check(helper, targetY(helper, log) == log.getY(), "snow on a log: target " + targetY(helper, log) + ", ground " + log.getY());
		helper.succeed();
	}

	/* a snow layer on grass, and a snow block, stay valid targets at their own height */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "site_height")
	public static void snowOnGroundIsGround(GameTestHelper helper) {
		BlockPos layer = column(helper, 1, 3, Blocks.SNOW.defaultBlockState());
		check(helper, targetY(helper, layer) == layer.getY() + 1, "snow on grass: target " + targetY(helper, layer) + ", snow at " + (layer.getY() + 1));
		check(helper, AWStructureStatics.isValidTargetBlock(Blocks.SNOW.defaultBlockState()), "a snow layer is no valid target");
		BlockPos block = column(helper, 3, 3, Blocks.SNOW_BLOCK.defaultBlockState(), Blocks.SNOW.defaultBlockState());
		check(helper, targetY(helper, block) == block.getY() + 2, "snow on a snow block: target " + targetY(helper, block) + ", snow at " + (block.getY() + 2));
		helper.succeed();
	}

	/*
	 * the town scans pass snow on tree tops as well: BlockTools.getTopFilledHeight with skippables (town borders) and
	 * TownPlacementValidator's own scan of a loaded chunk. Built in a far chunk, as both scan from the top of the chunk.
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "site_height")
	public static void townScansPassSnowOnTreeTops(GameTestHelper helper) throws ReflectiveOperationException {
		ServerLevel level = helper.getLevel();
		BlockPos far = helper.absolutePos(BlockPos.ZERO).offset(-7700, 0, -7700);
		net.minecraft.world.level.chunk.LevelChunk chunk = level.getChunk(far.getX() >> 4, far.getZ() >> 4);
		int ground = WorldStructureGenerator.getTargetY(level, far.getX(), far.getZ(), false);
		check(helper, level.getBlockState(new BlockPos(far.getX(), ground, far.getZ())).is(Blocks.GRASS_BLOCK), "no grass at the far ground");
		BlockState spruce = leaves(Blocks.SPRUCE_LEAVES);
		for (int i = 1; i <= 4; i++) {
			level.setBlock(new BlockPos(far.getX(), ground + i, far.getZ()), spruce, 2);
		}
		level.setBlock(new BlockPos(far.getX(), ground + 5, far.getZ()), Blocks.SNOW.defaultBlockState(), 2);
		int borders = net.shadowmage.ancientwarfare.core.util.BlockTools.getTopFilledHeight(level, far.getX(), far.getZ(), true);
		java.lang.reflect.Method scan = net.shadowmage.ancientwarfare.structure.town.TownPlacementValidator.class.getDeclaredMethod("getTopFilledHeight", net.minecraft.world.level.chunk.LevelChunk.class, int.class, int.class);
		scan.setAccessible(true);
		int town = (int) scan.invoke(null, chunk, far.getX(), far.getZ());
		check(helper, borders == ground, "BlockTools.getTopFilledHeight: " + borders + ", ground " + ground);
		check(helper, town == ground, "TownPlacementValidator.getTopFilledHeight: " + town + ", ground " + ground);
		helper.succeed();
	}

	/*
	 * a LeavesBlock outside #minecraft:leaves: every vanilla leaves block is in the tag, so the test takes oak leaves out
	 * of it (and out of #replaceable_by_trees, which holds #leaves) for the length of the test, as a mod's untagged leaves
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "site_height_tags")
	public static void untaggedLeavesAreSkipped(GameTestHelper helper) throws ReflectiveOperationException {
		Holder.Reference<Block> holder = Blocks.OAK_LEAVES.builtInRegistryHolder();
		Field tagsField = Holder.Reference.class.getDeclaredField("tags");
		tagsField.setAccessible(true);
		@SuppressWarnings("unchecked") Set<TagKey<Block>> before = (Set<TagKey<Block>>) tagsField.get(holder);
		BlockState oak = leaves(Blocks.OAK_LEAVES);
		boolean inTag;
		boolean skippable;
		int target;
		BlockPos ground;
		try {
			Set<TagKey<Block>> without = new HashSet<>(before);
			without.remove(BlockTags.LEAVES);
			without.remove(BlockTags.REPLACEABLE_BY_TREES);
			tagsField.set(holder, without);
			inTag = oak.is(BlockTags.LEAVES) || oak.is(BlockTags.REPLACEABLE_BY_TREES);
			skippable = AWStructureStatics.isSkippable(oak);
			ground = column(helper, 2, 2, oak, oak, oak);
			target = targetY(helper, ground);
		}
		finally {
			tagsField.set(holder, before);
		}
		check(helper, !inTag, "oak leaves are still in the leaves tag");
		check(helper, skippable, "untagged oak leaves are not skippable");
		check(helper, target == ground.getY(), "untagged leaves: target " + target + ", ground " + ground.getY());
		check(helper, Blocks.OAK_LEAVES.defaultBlockState().is(BlockTags.LEAVES), "the leaves tag was not restored");
		helper.succeed();
	}
}
