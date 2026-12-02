package net.shadowmage.ancientwarfare.automation.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.automation.init.AWAutomationBlocks;
import net.shadowmage.ancientwarfare.automation.tile.worksite.TileWorksiteBase;
import net.shadowmage.ancientwarfare.npc.entity.NpcBase;
import net.shadowmage.ancientwarfare.npc.entity.NpcWorker;

import java.util.UUID;

/*
 * A worker the player assigned to a worksite it cannot reach keeps the assignment and keeps trying, but its look-at
 * panel says it can't reach the site and the worksite's Status line says a worker can't get here, instead of
 * "Working at <site>". Once the way is clear it gets there and both are back to working.
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class AssignedCantReachGameTests {
	private static final String TEMPLATE = "automation_empty";

	private static void check(GameTestHelper helper, boolean condition, String message) {
		if (!condition) {
			helper.fail(message);
		}
	}

	private static ServerPlayer player(GameTestHelper helper, String name) {
		return net.neoforged.neoforge.common.util.FakePlayerFactory.get(helper.getLevel(),
				new com.mojang.authlib.GameProfile(UUID.nameUUIDFromBytes(name.getBytes(java.nio.charset.StandardCharsets.UTF_8)), name));
	}

	/* a floor, and a wall round the 16 x 16 test area so the worker stays in it */
	private static void floor(GameTestHelper helper) {
		for (int x = 0; x < 16; x++) {
			for (int z = 0; z < 16; z++) {
				helper.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
				if (x == 0 || x == 15 || z == 0 || z == 15) {
					helper.setBlock(new BlockPos(x, 2, z), Blocks.STONE);
					helper.setBlock(new BlockPos(x, 3, z), Blocks.STONE);
				}
			}
		}
	}

	/* a ring 4 blocks out round the farm at (10, 2, 10), with a roof: stone to wall it in, air to open it */
	private static void ring(GameTestHelper helper, net.minecraft.world.level.block.Block block) {
		for (int x = 6; x <= 14; x++) {
			for (int z = 6; z <= 14; z++) {
				for (int y = 2; y <= 4; y++) {
					if (x == 6 || x == 14 || z == 6 || z == 14 || y == 4) {
						helper.setBlock(new BlockPos(x, y, z), block);
					}
				}
			}
		}
	}

	/* the key of the look-at panel's "what it is doing" line for these two cases, or null */
	private static String doingKey(NpcWorker worker, ServerPlayer owner) {
		for (Component line : net.shadowmage.ancientwarfare.npc.glance.GlanceLines.build(worker, owner, false).lines()) {
			if (line.getContents() instanceof TranslatableContents tc
					&& (tc.getKey().equals("glance.npc.working") || tc.getKey().equals("glance.npc.cant_reach_assigned"))) {
				return tc.getKey();
			}
		}
		return null;
	}

	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 2000)
	public static void assignedWorkerCantReachShowsThenWorks(GameTestHelper helper) {
		floor(helper);
		BlockPos sitePos = new BlockPos(10, 2, 10);
		helper.setBlock(sitePos, AWAutomationBlocks.CROP_FARM.get());
		ring(helper, Blocks.STONE);
		ServerPlayer owner = player(helper, "aw_assignreach1");
		NpcBase created = net.shadowmage.ancientwarfare.gametest.GameTestSupport.createNpcWithStarterGear(helper.getLevel(), "worker", "farmer", "");
		if (!(created instanceof NpcWorker worker)) {
			throw new GameTestAssertException("could not create a farmer");
		}
		worker.setOwner(owner);
		worker.setFoodRemaining(24000);
		Vec3 at = Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(2, 2, 2)));
		worker.moveTo(at.x, at.y, at.z, 0, 0);
		helper.getLevel().addFreshEntity(worker);
		BlockPos abs = helper.absolutePos(sitePos);
		TileWorksiteBase farm = helper.getBlockEntity(sitePos);
		NpcWorker.AssignResult result = worker.assignWorksite(abs, farm);
		check(helper, result == NpcWorker.AssignResult.ASSIGNED, "the farmer is assigned: " + result);
		helper.startSequence()
				.thenWaitUntil(() -> {
					check(helper, abs.equals(worker.getAssignedWorksite()), "the assignment is kept");
					check(helper, farm.getStatusForDisplay().name().equals("WORKER_CANT_REACH"), "walled in: the farm's Status line says a worker can't get here: "
							+ farm.getStatusForDisplay() + " [target " + worker.autoWorkTarget + ", dist " + (int) Math.sqrt(worker.distanceToSqr(Vec3.atCenterOf(abs))) + "]");
					String key = doingKey(worker, owner);
					check(helper, "glance.npc.cant_reach_assigned".equals(key), "walled in: the look-at panel says it can't reach the farm: " + key);
				})
				.thenExecute(() -> {
					check(helper, abs.equals(worker.getAssignedWorksite()) && abs.equals(worker.autoWorkTarget), "the assigned farm is not given up or skipped: target " + worker.autoWorkTarget);
					ring(helper, Blocks.AIR);
				})
				.thenWaitUntil(() -> {
					check(helper, abs.equals(worker.getAssignedWorksite()), "the assignment is kept");
					check(helper, !farm.getStatusForDisplay().name().equals("WORKER_CANT_REACH"), "the way is clear: the farm's Status line: " + farm.getStatusForDisplay());
					String key = doingKey(worker, owner);
					check(helper, "glance.npc.working".equals(key), "the way is clear: the look-at panel says it is working at the farm: " + key
							+ " [dist " + (int) Math.sqrt(worker.distanceToSqr(Vec3.atCenterOf(abs))) + ", target " + worker.autoWorkTarget + "]");
				})
				.thenSucceed();
	}
}
