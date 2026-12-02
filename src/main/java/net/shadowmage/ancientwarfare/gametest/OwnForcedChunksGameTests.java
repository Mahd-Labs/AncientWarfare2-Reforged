package net.shadowmage.ancientwarfare.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.shadowmage.ancientwarfare.AncientWarfare;

/*
 * A test that forces chunks releases only the ones it forced itself: the test's own box chunk (forced by the framework
 * for this test) stays forced after a release, a far chunk nobody had forced is un-forced again.
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class OwnForcedChunksGameTests {

	private static void check(boolean condition, String message) {
		if (!condition) {
			throw new GameTestAssertException(message);
		}
	}

	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = "core_empty")
	public static void releaseLeavesOtherForcedChunks(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		ChunkPos box = new ChunkPos(helper.absolutePos(BlockPos.ZERO));
		//far from every test box (the grid grows +x/+z from its origin)
		ChunkPos far = new ChunkPos(helper.absolutePos(new BlockPos(0, 0, -4000)));
		check(level.getForcedChunks().contains(box.toLong()), "the test's own box chunk is not forced to begin with");
		check(!level.getForcedChunks().contains(far.toLong()), "the far chunk is forced to begin with");
		OwnForcedChunks forced = new OwnForcedChunks(level);
		boolean boxHere = forced.force(box.x, box.z);
		boolean farHere = forced.force(far.x, far.z);
		forced.releaseAll();
		check(level.getForcedChunks().contains(box.toLong()), "the release un-forced the box chunk another owner forced");
		check(!level.getForcedChunks().contains(far.toLong()), "the release left the far chunk forced");
		check(!boxHere && farHere, "forced here: box " + boxHere + " (should be false), far " + farHere + " (should be true)");
		forced.releaseAll();
		check(level.getForcedChunks().contains(box.toLong()), "a second release un-forced the box chunk");
		helper.succeed();
	}
}
