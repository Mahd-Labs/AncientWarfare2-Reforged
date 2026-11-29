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
import net.shadowmage.ancientwarfare.automation.tile.worksite.ForeignBlockGuard;
import net.shadowmage.ancientwarfare.automation.tile.worksite.TileWorksiteBase;
import net.shadowmage.ancientwarfare.automation.tile.worksite.cropfarm.WorkSiteCropFarm;
import net.shadowmage.ancientwarfare.npc.entity.NpcBase;
import net.shadowmage.ancientwarfare.npc.entity.NpcWorker;
import net.shadowmage.ancientwarfare.npc.init.AWNPCEntities;

import java.util.UUID;

/*
 * Worksite waits: a foreign block that throws is skipped 1 min first, longer only while it keeps failing, and at once
 * again when it is replaced; the catch-all rest is 1 min first; a worker that gives a worksite up as unreachable waits
 * 30 s first, and the worksite's Status line and the worker's look-at panel say so.
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class WorksiteWaitGameTests {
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

	private static boolean fail(ForeignBlockGuard guard, GameTestHelper helper, BlockPos abs) {
		return guard.run(helper.getLevel(), abs, "a GameTest", () -> {
			throw new IllegalStateException("GameTest: a broken block of another mod");
		});
	}

	/*
	 * A block that throws: skipped 1200 ticks; failing again right after, the skip doubles (still skipped 1210 ticks later);
	 * replaced by another block, it is worked on again at once
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 2700)
	public static void foreignSkipShortThenLongerUntilReplaced(GameTestHelper helper) {
		floor(helper);
		helper.setBlock(new BlockPos(2, 2, 2), AWAutomationBlocks.CROP_FARM.get());
		TileWorksiteBase farm = helper.getBlockEntity(new BlockPos(2, 2, 2));
		ForeignBlockGuard guard = farm.getForeignBlockGuard();
		BlockPos rel = new BlockPos(6, 2, 6);
		helper.setBlock(rel, Blocks.STONE);
		BlockPos abs = helper.absolutePos(rel);
		fail(guard, helper, abs);
		check(helper, guard.isSkipped(helper.getLevel(), abs), "skipped after it threw");
		helper.startSequence()
				.thenIdle(1210)
				.thenExecute(() -> {
					check(helper, !guard.isSkipped(helper.getLevel(), abs), "the first skip is over after 1210 ticks (1 min)");
					fail(guard, helper, abs);
				})
				.thenIdle(1210)
				.thenExecute(() -> {
					check(helper, guard.isSkipped(helper.getLevel(), abs), "failing again, the skip is longer (still on after 1210 ticks)");
					helper.setBlock(rel, Blocks.DIRT);
					check(helper, !guard.isSkipped(helper.getLevel(), abs), "replaced by another block, it is not skipped any more");
				})
				.thenSucceed();
	}

	/* the catch-all rest after a failed work tick lasts 1200 ticks the first time */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 1500)
	public static void worksiteRestFirstMinute(GameTestHelper helper) {
		floor(helper);
		BlockPos pos = new BlockPos(2, 2, 2);
		helper.setBlock(pos, AWAutomationBlocks.CROP_FARM.get());
		WorkSiteCropFarm farm = helper.getBlockEntity(pos);
		farm.restAfterError(new IllegalStateException("GameTest: a failed work tick"));
		check(helper, farm.isRestingAfterError(), "it rests");
		helper.startSequence()
				.thenIdle(1210)
				.thenExecute(() -> check(helper, !farm.isRestingAfterError(), "the first rest is over after 1210 ticks (1 min)"))
				.thenSucceed();
	}

	/*
	 * A worker sent to a crop farm walled in 4 blocks out gives it up after 10 s without getting closer: it waits 600 ticks (30 s) first,
	 * the farm's Status line says a worker can't get here, and the worker's look-at panel names the farm
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 800)
	public static void workerCantReachShowsAndWaitsShort(GameTestHelper helper) {
		floor(helper);
		BlockPos sitePos = new BlockPos(10, 2, 10);
		helper.setBlock(sitePos, AWAutomationBlocks.CROP_FARM.get());
		//a ring 4 blocks out (and a roof), so the worker stays outside its work range of the farm
		for (int x = 6; x <= 14; x++) {
			for (int z = 6; z <= 14; z++) {
				for (int y = 2; y <= 4; y++) {
					if (x == 6 || x == 14 || z == 6 || z == 14 || y == 4) {
						helper.setBlock(new BlockPos(x, y, z), Blocks.STONE);
					}
				}
			}
		}
		ServerPlayer owner = player(helper, "aw_workwait1");
		NpcBase created = AWNPCEntities.createNpc(helper.getLevel(), "worker", "", "");
		if (!(created instanceof NpcWorker worker)) {
			throw new GameTestAssertException("could not create a worker");
		}
		worker.setOwner(owner);
		worker.setFoodRemaining(6000);
		Vec3 at = Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(2, 2, 2)));
		worker.moveTo(at.x, at.y, at.z, 0, 0);
		helper.getLevel().addFreshEntity(worker);
		BlockPos abs = helper.absolutePos(sitePos);
		worker.autoWorkTarget = abs;
		int[] firstWait = {-1};
		helper.onEachTick(() -> {
			if (firstWait[0] < 0 && abs.equals(worker.unreachableWorkTarget) && worker.tickCount < worker.unreachableWorkTargetUntil) {
				firstWait[0] = worker.unreachableWorkTargetUntil - worker.tickCount;
			}
		});
		helper.succeedWhen(() -> {
			StringBuilder goals = new StringBuilder();
			worker.goalSelector.getAvailableGoals().stream().filter(net.minecraft.world.entity.ai.goal.WrappedGoal::isRunning).forEach(g -> goals.append(g.getGoal().getClass().getSimpleName()).append(' '));
			check(helper, firstWait[0] >= 0, "the worker gave the farm up [target " + worker.autoWorkTarget + ", dist " + (int) Math.sqrt(worker.distanceToSqr(Vec3.atCenterOf(abs)))
					+ ", work range " + (int) Math.sqrt(worker.getWorkRangeSq()) + ", goals " + goals + "]");
			check(helper, firstWait[0] <= 600, "the first wait is 600 ticks: " + firstWait[0]);
			TileWorksiteBase farm = helper.getBlockEntity(sitePos);
			check(helper, farm.getStatusForDisplay().name().equals("WORKER_CANT_REACH"), "the farm's Status line: " + farm.getStatusForDisplay());
			String reason = null;
			for (Component line : net.shadowmage.ancientwarfare.npc.glance.GlanceLines.build(worker, owner, false).lines()) {
				if (line.getContents() instanceof TranslatableContents tc && tc.getKey().equals("glance.npc.wait")
						&& tc.getArgs()[0] instanceof Component c && c.getContents() instanceof TranslatableContents r) {
					reason = r.getKey();
				}
			}
			check(helper, "glance.npc.wait.worksite".equals(reason), "the look-at panel says it can't reach the farm: " + reason);
		});
	}
}
