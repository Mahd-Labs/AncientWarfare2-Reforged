package net.shadowmage.ancientwarfare.automation.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.automation.block.BlockTorqueBase;
import net.shadowmage.ancientwarfare.automation.block.TorqueTier;
import net.shadowmage.ancientwarfare.automation.init.AWAutomationBlocks;
import net.shadowmage.ancientwarfare.automation.render.property.AutomationProperties;
import net.shadowmage.ancientwarfare.automation.tile.torque.TileTorqueShaft;
import net.shadowmage.ancientwarfare.core.util.CostCounters;

/*
 * The torque shaft's block model input (issue 9): the joined look is read while a chunk section is meshed, which can
 * run on a worker thread (Sodium). The read must not send a block update or change the shaft. A block update is seen
 * through CostCounters.syncSend, which BlockTools.notifyBlockUpdate calls. The counters are switched on and restored
 * inside one call, so nothing else runs in between.
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class TorqueShaftModelGameTests {

	private static void check(GameTestHelper helper, boolean condition, String message) {
		if (!condition) {
			helper.fail(message);
		}
	}

	private static BlockState shaft(TorqueTier tier, Direction facing) {
		return AWAutomationBlocks.TORQUE_SHAFT.get().defaultBlockState().setValue(AutomationProperties.TIER, tier).setValue(BlockTorqueBase.FACING, facing);
	}

	/* three shafts joined in a row (the reported trigger): reading the look sends no block update */
	@GameTest(template = "automation_empty")
	public static void shaftModelReadSendsNoBlockUpdate(GameTestHelper helper) {
		BlockPos a = new BlockPos(3, 2, 5), b = new BlockPos(4, 2, 5), c = new BlockPos(5, 2, 5);
		helper.setBlock(a, shaft(TorqueTier.LIGHT, Direction.EAST));
		helper.setBlock(b, shaft(TorqueTier.LIGHT, Direction.EAST));
		helper.setBlock(c, shaft(TorqueTier.LIGHT, Direction.EAST));
		TileTorqueShaft sa = helper.getBlockEntity(a), sb = helper.getBlockEntity(b), sc = helper.getBlockEntity(c);
		BlockPos[] abs = {helper.absolutePos(a), helper.absolutePos(b), helper.absolutePos(c)};
		boolean wasEnabled = CostCounters.enabled;
		long[] before = new long[3];
		long[] after = new long[3];
		boolean ra, rb, rc;
		try {
			CostCounters.enabled = true;
			for (int i = 0; i < 3; i++) {
				before[i] = CostCounters.ofPos(abs[i]).syncSends;
			}
			ra = sa.hasPreviousShaftIn(helper.getLevel());
			rb = sb.hasPreviousShaftIn(helper.getLevel());
			rc = sc.hasPreviousShaftIn(helper.getLevel());
			for (int i = 0; i < 3; i++) {
				after[i] = CostCounters.ofPos(abs[i]).syncSends;
			}
		}
		finally {
			CostCounters.enabled = wasEnabled;
		}
		for (int i = 0; i < 3; i++) {
			check(helper, after[i] == before[i], "the model read sent " + (after[i] - before[i]) + " block update(s) for shaft " + i + " at " + abs[i]);
		}
		check(helper, !ra && rb && rc, "joined look: first " + ra + ", second " + rb + ", third " + rc + " (want false, true, true)");
		helper.succeed();
	}

	/* the look follows the neighbours: removed, other tier, other direction (air first, so a new tile is made each time) */
	@GameTest(template = "automation_empty")
	public static void shaftModelLookFollowsNeighbours(GameTestHelper helper) {
		BlockPos a = new BlockPos(3, 2, 5), b = new BlockPos(4, 2, 5);
		helper.setBlock(a, shaft(TorqueTier.LIGHT, Direction.EAST));
		helper.setBlock(b, shaft(TorqueTier.LIGHT, Direction.EAST));
		TileTorqueShaft sb = helper.getBlockEntity(b);
		check(helper, sb.hasPreviousShaftIn(helper.getLevel()), "joined to the shaft behind it");
		helper.setBlock(a, Blocks.AIR);
		check(helper, !sb.hasPreviousShaftIn(helper.getLevel()), "the shaft behind was removed: not joined");
		helper.setBlock(a, Blocks.AIR);
		helper.setBlock(a, shaft(TorqueTier.MEDIUM, Direction.EAST));
		check(helper, !sb.hasPreviousShaftIn(helper.getLevel()), "a shaft of another tier behind: not joined");
		helper.setBlock(a, Blocks.AIR);
		helper.setBlock(a, shaft(TorqueTier.LIGHT, Direction.WEST));
		check(helper, !sb.hasPreviousShaftIn(helper.getLevel()), "a shaft behind facing away: not joined");
		helper.setBlock(a, shaft(TorqueTier.LIGHT, Direction.EAST));
		check(helper, sb.hasPreviousShaftIn(helper.getLevel()), "placed again: joined");
		helper.succeed();
	}
}
