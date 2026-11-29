package net.shadowmage.ancientwarfare.npc.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.npc.entity.NpcBase;
import net.shadowmage.ancientwarfare.npc.entity.NpcWorker;
import net.shadowmage.ancientwarfare.npc.init.AWNPCEntities;

import java.util.UUID;

/*
 * The town hall bed that could not be reached: the NPC looks again after 1 minute (2 minutes if it fails again), and its
 * look-at panel says it has no bed it can reach meanwhile.
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class BedWaitGameTests {
	private static final String TEMPLATE = "npc_empty";

	private static void check(GameTestHelper helper, boolean condition, String message) {
		if (!condition) {
			helper.fail(message);
		}
	}

	/*
	 * A worker bound to a town hall with a free bed beside it, no AI (so only the bed search is watched). It gives the bed
	 * up: no bed for now and a Waiting line; 1210 ticks later it finds the bed again.
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 1400)
	public static void bedGivenUpLooksAgainAfterAMinute(GameTestHelper helper) {
		for (int x = 0; x < 16; x++) {
			for (int z = 0; z < 16; z++) {
				helper.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
			}
		}
		BlockPos hall = new BlockPos(1, 2, 1);
		helper.setBlock(hall, net.shadowmage.ancientwarfare.npc.init.AWNPCBlocks.TOWN_HALL.get());
		BlockState foot = Blocks.RED_BED.defaultBlockState().setValue(BedBlock.FACING, Direction.EAST).setValue(BedBlock.PART, BedPart.FOOT);
		helper.setBlock(new BlockPos(2, 2, 4), foot);
		helper.setBlock(new BlockPos(3, 2, 4), foot.setValue(BedBlock.PART, BedPart.HEAD));
		ServerPlayer owner = net.neoforged.neoforge.common.util.FakePlayerFactory.get(helper.getLevel(),
				new com.mojang.authlib.GameProfile(UUID.nameUUIDFromBytes("aw_bedwait1".getBytes(java.nio.charset.StandardCharsets.UTF_8)), "aw_bedwait1"));
		NpcBase created = AWNPCEntities.createNpc(helper.getLevel(), "worker", "miner", "");
		if (!(created instanceof NpcWorker npc)) {
			throw new GameTestAssertException("could not create a worker");
		}
		npc.setOwner(owner);
		npc.setFoodRemaining(6000);
		npc.setNoAi(true);
		Vec3 at = Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(13, 2, 10)));
		npc.moveTo(at.x, at.y, at.z, 0, 0);
		helper.getLevel().addFreshEntity(npc);
		npc.setHomeSetByPlayer(false);
		npc.handleTownHallBroadcast(helper.absolutePos(hall));
		check(helper, npc.getTownHallBedForTonight() != null, "the bed by the town hall is found");
		npc.giveUpTownHallBed();
		check(helper, npc.getTownHallBedForTonight() == null, "given up: no bed for now");
		String reason = null;
		for (Component line : net.shadowmage.ancientwarfare.npc.glance.GlanceLines.build(npc, owner, false).lines()) {
			if (line.getContents() instanceof TranslatableContents tc && tc.getKey().equals("glance.npc.wait")
					&& tc.getArgs()[0] instanceof Component c && c.getContents() instanceof TranslatableContents r) {
				reason = r.getKey();
			}
		}
		check(helper, "glance.npc.wait.bed".equals(reason), "the look-at panel says no bed it can reach: " + reason);
		helper.startSequence()
				.thenIdle(1210)
				.thenExecute(() -> check(helper, npc.getTownHallBedForTonight() != null, "1210 ticks (1 min) later it finds the bed again"))
				.thenSucceed();
	}
}
