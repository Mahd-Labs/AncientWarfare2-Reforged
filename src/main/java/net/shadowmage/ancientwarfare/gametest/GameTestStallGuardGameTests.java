package net.shadowmage.ancientwarfare.gametest;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestBatchFactory;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestInfo;
import net.minecraft.gametest.framework.GameTestListener;
import net.minecraft.gametest.framework.GameTestRunner;
import net.minecraft.gametest.framework.TestFunction;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.shadowmage.ancientwarfare.AncientWarfare;

import java.util.ArrayList;
import java.util.List;

/*
 * The stall guard: a placed test that has not started after the limit is failed with its name and its listeners are
 * told (so its batch ends); a test that started, one that is done, and a limit of 0 are left alone.
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class GameTestStallGuardGameTests {
	private static void check(boolean condition, String message) {
		if (!condition) {
			throw new GameTestAssertException(message);
		}
	}

	private static GameTestInfo info(GameTestHelper helper, String name, List<String> heard) {
		TestFunction fn = new TestFunction("aw_stall_guard", name, AncientWarfare.MOD_ID + ":npc_empty", 100, 0, true, h -> {});
		GameTestInfo info = GameTestBatchFactory.toGameTestInfo(fn, 0, helper.getLevel());
		info.addListener(new GameTestListener() {
			@Override
			public void testStructureLoaded(GameTestInfo testInfo) {}

			@Override
			public void testPassed(GameTestInfo test, GameTestRunner runner) {
				heard.add("passed " + test.getTestName());
			}

			@Override
			public void testFailed(GameTestInfo test, GameTestRunner runner) {
				heard.add("failed " + test.getTestName());
			}

			@Override
			public void testAddedForRerun(GameTestInfo oldTest, GameTestInfo newTest, GameTestRunner runner) {}
		});
		return info;
	}

	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = "npc_empty", timeoutTicks = 20)
	public static void stallGuardFailsATestThatNeverStarts(GameTestHelper helper) {
		List<String> heard = new ArrayList<>();
		GameTestInfo waiting = info(helper, "aw_stall_waiting", heard);
		GameTestInfo done = info(helper, "aw_stall_done", heard);
		done.fail(new GameTestAssertException("already failed"));
		heard.clear();
		List<GameTestInfo> all = List.of(waiting, done);
		long limit = 60000L;
		check(GameTestStallGuard.check(all, 1000L, limit, null).isEmpty(), "the first sight failed a test");
		check(GameTestStallGuard.check(all, 1000L + limit - 1, limit, null).isEmpty() && !waiting.isDone(), "failed before the limit");
		List<String> failed = GameTestStallGuard.check(all, 1000L + limit, limit, null);
		check(failed.equals(List.of("aw_stall_waiting")), "failed at the limit: " + failed);
		check(waiting.hasFailed() && waiting.getError() != null && waiting.getError().getMessage().startsWith("did not start within 60 s"),
				"the error: " + waiting.getError());
		check(heard.equals(List.of("failed aw_stall_waiting")), "its listeners heard " + heard);
		check(GameTestStallGuard.check(all, 1000L + 2 * limit, limit, null).isEmpty() && heard.size() == 1, "failed twice");
		//limit 0: off
		GameTestInfo other = info(helper, "aw_stall_off", heard);
		check(GameTestStallGuard.check(List.of(other), 0L, 0L, null).isEmpty() && GameTestStallGuard.check(List.of(other), 999999999L, 0L, null).isEmpty()
				&& !other.isDone(), "limit 0 failed a test");
		check(GameTestStallGuard.threadDump().contains("Server thread"), "the thread dump has no server thread");
		//the reflection reads the real ticker: this running test is among its tests
		check(GameTestStallGuard.infos().stream().anyMatch(i -> i.getTestName().toLowerCase(java.util.Locale.ROOT).contains("stallguardfailsatestthatneverstarts")),
				"the guard does not see the running test in GameTestTicker's list: " + GameTestStallGuard.infos().size() + " tests");
		helper.succeed();
	}
}
