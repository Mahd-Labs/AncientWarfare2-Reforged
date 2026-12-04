package net.shadowmage.ancientwarfare.structure.gametest;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.core.gamedata.AWGameData;
import net.shadowmage.ancientwarfare.structure.config.AWStructureStatics;
import net.shadowmage.ancientwarfare.structure.gamedata.TownMap;
import net.shadowmage.ancientwarfare.structure.town.capital.CapitalBuilds;
import net.shadowmage.ancientwarfare.structure.town.capital.CapitalPlanner;
import net.shadowmage.ancientwarfare.structure.town.capital.CapitalRegions;
import net.shadowmage.ancientwarfare.structure.town.capital.CapitalRegionsData;

import java.util.Comparator;

/*
 * Guaranteed capitals: what never costs a build try. A player inside the town area only delays the build; a stop with a
 * build still queued, or between a refusal and the next candidate's plan, is not counted again. Each test plans its own
 * far super-region in its own batch and removes its plan and reservations after.
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class CapitalBuildWaitGameTests {
	private static final String TEMPLATE = "automation_empty";

	private static TownMap townMap(ServerLevel level) {
		return AWGameData.INSTANCE.getPerWorldData(level, TownMap.class);
	}

	private static int superChunks(ServerLevel level) {
		return CapitalRegionsData.get(level).regionChunks(AWStructureStatics.capitalRegionSize) * CapitalPlanner.REGIONS_PER_SIDE;
	}

	private static void startPlan(GameTestHelper helper, ServerLevel level, int sx, int sz) {
		if (!CapitalRegions.applies(level) || !AWStructureStatics.enableWorldGen) {
			helper.fail("the test needs capital regions, town and world generation on, in the overworld");
		}
		if (CapitalRegionsData.get(level).plan(sx, sz) != null) {
			helper.fail("the super-region " + sx + " " + sz + " is planned already");
		}
		CapitalRegions.INSTANCE.testSuperRegion(sx, sz, true);
		level.getChunk(sx * superChunks(level), sz * superChunks(level));
	}

	private static CapitalPlanner.Plan planOrWait(ServerLevel level, int sx, int sz) {
		CapitalPlanner.Plan plan = CapitalRegionsData.get(level).plan(sx, sz);
		if (plan == null) {
			throw new GameTestAssertException("the super-region is not planned yet");
		}
		return plan;
	}

	private static CapitalPlanner.Entry smallestPlanned(CapitalPlanner.Plan plan) {
		return plan.entries().stream().filter(e -> e.state() == CapitalPlanner.State.PLANNED).min(Comparator.comparingInt(e -> e.faction().minSizeChunks())).orElse(null);
	}

	private static void stop(String[] verdict, String message) {
		verdict[0] = message;
		throw new GameTestAssertException(message);
	}

	private static void cleanUp(ServerLevel level, int sx, int sz) {
		CapitalRegions.INSTANCE.testSuperRegion(sx, sz, false);
		CapitalRegionsData data = CapitalRegionsData.get(level);
		CapitalPlanner.Plan plan = data.plan(sx, sz);
		if (plan != null) {
			for (CapitalPlanner.Entry e : plan.entries()) {
				if (e.state() == CapitalPlanner.State.PLANNED || e.state() == CapitalPlanner.State.BUILT) {
					townMap(level).removeReservation(CapitalRegions.reservation(level, e));
				}
			}
			data.removePlan(sx, sz);
		}
	}

	/* the server stops and starts again (the in-memory state of the plan step and the builds is lost) */
	private static void restart(ServerLevel level, int sx, int sz) {
		CapitalRegions.INSTANCE.reset();
		CapitalBuilds.INSTANCE.reset();
		CapitalRegions.INSTANCE.testSuperRegion(sx, sz, true);
		CapitalRegions.INSTANCE.serverStarted(level);
	}

	/* M1: a player inside the town area delays the build, never costs a try; the build starts when the player has left */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "capital_build_player", timeoutTicks = 12000)
	public static void playerInTheAreaOnlyDelaysTheBuild(GameTestHelper helper) {
		if (net.shadowmage.ancientwarfare.gametest.GameTestSupport.skipMockServerPlayerTestWithEpicFight(helper, "playerInTheAreaOnlyDelaysTheBuild")) {
			return;
		}
		ServerLevel level = helper.getLevel();
		int sx = 66;
		int sz = 40;
		startPlan(helper, level, sx, sz);
		CapitalPlanner.Entry[] target = new CapitalPlanner.Entry[1];
		ServerPlayer[] player = new ServerPlayer[1];
		long[] since = new long[1];
		String[] verdict = new String[1];
		helper.succeedWhen(() -> {
			if (verdict[0] != null) {
				throw new GameTestAssertException(verdict[0]);
			}
			CapitalPlanner.Plan plan = planOrWait(level, sx, sz);
			CapitalRegionsData data = CapitalRegionsData.get(level);
			boolean done = false;
			try {
				if (target[0] == null) {
					CapitalPlanner.Entry e = smallestPlanned(plan);
					target[0] = e;
					if (e == null) {
						done = true;
						stop(verdict, "no faction was planned");
					}
					player[0] = helper.makeMockServerPlayerInLevel();
					player[0].moveTo(e.x() + 0.5, 100, e.z() + 0.5); //inside the town area, above the ground
					level.getChunk(Math.floorDiv(e.x(), 16), Math.floorDiv(e.z(), 16)); //the centre chunk, new: the build is queued
					since[0] = helper.getTick();
					throw new GameTestAssertException("the build waits");
				}
				CapitalPlanner.Entry e = target[0];
				String faction = e.faction().name();
				CapitalPlanner.Entry now = plan.of(faction);
				if (data.tries(sx, sz, faction) != 0) {
					done = true;
					stop(verdict, "the player in the town area cost a try (" + data.tries(sx, sz, faction) + "), entry " + now.state());
				}
				if (player[0] != null) {
					if (now.state() != CapitalPlanner.State.PLANNED || !now.equals(e)) {
						done = true;
						stop(verdict, "the build did not wait for the player in its town area: " + now.state());
					}
					if (helper.getTick() - since[0] < 100) {
						throw new GameTestAssertException("the player stays in the area");
					}
					if (!CapitalBuilds.INSTANCE.isQueued(sx, sz, faction)) {
						done = true;
						stop(verdict, "the build is not queued any more while the player is in its town area");
					}
					level.getServer().getPlayerList().remove(player[0]); //the player leaves
					player[0] = null;
					throw new GameTestAssertException("the player left");
				}
				if (now.state() != CapitalPlanner.State.BUILT) {
					throw new GameTestAssertException("the capital has not started after the player left: " + now.state());
				}
				done = true;
				if (now.x() != e.x() || now.z() != e.z()) {
					stop(verdict, "the capital was built at " + now.x() + " " + now.z() + ", not at its planned centre");
				}
			}
			finally {
				if (done) {
					if (player[0] != null) {
						level.getServer().getPlayerList().remove(player[0]);
					}
					cleanUp(level, sx, sz);
				}
			}
		});
	}

	/* S1: a refusal is saved before the next candidate is planned: a stop in between does not count it again */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "capital_build_refusal_stop", timeoutTicks = 6000)
	public static void stopBetweenRefusalAndRetryCountsOneTry(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		int sx = 68;
		int sz = 40;
		startPlan(helper, level, sx, sz);
		CapitalPlanner.Entry[] target = new CapitalPlanner.Entry[1];
		String[] verdict = new String[1];
		helper.succeedWhen(() -> {
			if (verdict[0] != null) {
				throw new GameTestAssertException(verdict[0]);
			}
			CapitalPlanner.Plan plan = planOrWait(level, sx, sz);
			CapitalRegionsData data = CapitalRegionsData.get(level);
			boolean done = false;
			try {
				if (target[0] == null) {
					CapitalPlanner.Entry e = smallestPlanned(plan);
					target[0] = e;
					if (e == null) {
						done = true;
						stop(verdict, "no faction was planned");
					}
					String faction = e.faction().name();
					CapitalRegions.INSTANCE.buildRefused(level, sx, sz, faction, "test");
					//the refused square's land exists (generated while the feature was off), then the server stops before the retry
					boolean was = AWStructureStatics.capitalRegionsEnabled;
					try {
						AWStructureStatics.capitalRegionsEnabled = false;
						level.getChunk(Math.floorDiv(e.x(), 16), Math.floorDiv(e.z(), 16));
					}
					finally {
						AWStructureStatics.capitalRegionsEnabled = was;
					}
					restart(level, sx, sz);
					if (data.tries(sx, sz, faction) != 1) {
						done = true;
						stop(verdict, "after the stop the refusal counts " + data.tries(sx, sz, faction) + " tries, not 1");
					}
					throw new GameTestAssertException("waiting for the next candidate");
				}
				CapitalPlanner.Entry e = target[0];
				String faction = e.faction().name();
				CapitalPlanner.Entry now = plan.of(faction);
				if (now.state() != CapitalPlanner.State.PLANNED && now.state() != CapitalPlanner.State.FAILED) {
					throw new GameTestAssertException("the next candidate is not planned yet: " + now.state());
				}
				if (now.state() == CapitalPlanner.State.PLANNED && now.x() == e.x() && now.z() == e.z()) {
					done = true;
					stop(verdict, "the refused square is planned again");
				}
				done = true;
				if (data.tries(sx, sz, faction) != 1) {
					stop(verdict, "the faction counts " + data.tries(sx, sz, faction) + " tries, not 1");
				}
				if (townMap(level).getReservations().contains(CapitalRegions.reservation(level, e))) {
					stop(verdict, "the refused square is reserved again");
				}
				if (now.state() == CapitalPlanner.State.PLANNED && !townMap(level).getReservations().contains(CapitalRegions.reservation(level, now))) {
					stop(verdict, "the next candidate is not reserved");
				}
			}
			finally {
				if (done) {
					cleanUp(level, sx, sz);
				}
			}
		});
	}

	/* S2: a build still queued at a stop is queued again at the start and costs no try */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "capital_build_queued_stop", timeoutTicks = 12000)
	public static void buildQueuedAtStopCostsNoTry(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		int sx = 70;
		int sz = 42;
		startPlan(helper, level, sx, sz);
		CapitalPlanner.Entry[] target = new CapitalPlanner.Entry[1];
		String[] verdict = new String[1];
		helper.succeedWhen(() -> {
			if (verdict[0] != null) {
				throw new GameTestAssertException(verdict[0]);
			}
			CapitalPlanner.Plan plan = planOrWait(level, sx, sz);
			CapitalRegionsData data = CapitalRegionsData.get(level);
			boolean done = false;
			try {
				if (target[0] == null) {
					CapitalPlanner.Entry e = smallestPlanned(plan);
					target[0] = e;
					if (e == null) {
						done = true;
						stop(verdict, "no faction was planned");
					}
					String faction = e.faction().name();
					level.getChunk(Math.floorDiv(e.x(), 16), Math.floorDiv(e.z(), 16)); //new: the build is queued
					restart(level, sx, sz); //the stop comes before the build starts
					if (data.tries(sx, sz, faction) != 0 || data.plan(sx, sz).of(faction).state() != CapitalPlanner.State.PLANNED) {
						done = true;
						stop(verdict, "after the stop the queued build counts " + data.tries(sx, sz, faction) + " tries, entry " + data.plan(sx, sz).of(faction).state());
					}
					throw new GameTestAssertException("waiting for the build");
				}
				CapitalPlanner.Entry e = target[0];
				String faction = e.faction().name();
				CapitalPlanner.Entry now = plan.of(faction);
				if (now.state() == CapitalPlanner.State.PLANNED && data.tries(sx, sz, faction) == 0) {
					throw new GameTestAssertException("the build has not started");
				}
				done = true;
				if (now.state() != CapitalPlanner.State.BUILT || now.x() != e.x() || now.z() != e.z()) {
					stop(verdict, "the queued build did not start after the restart: " + now.state() + " at " + now.x() + " " + now.z() + ", tries " + data.tries(sx, sz, faction));
				}
				if (data.tries(sx, sz, faction) != 0) {
					stop(verdict, "the build counts " + data.tries(sx, sz, faction) + " tries");
				}
			}
			finally {
				if (done) {
					cleanUp(level, sx, sz);
				}
			}
		});
	}
}
