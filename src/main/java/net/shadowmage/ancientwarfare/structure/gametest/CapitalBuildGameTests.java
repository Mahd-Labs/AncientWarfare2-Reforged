package net.shadowmage.ancientwarfare.structure.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.core.gamedata.AWGameData;
import net.shadowmage.ancientwarfare.npc.init.AWNPCBlocks;
import net.shadowmage.ancientwarfare.structure.config.AWStructureStatics;
import net.shadowmage.ancientwarfare.structure.town.capital.CapitalBuilds;
import net.shadowmage.ancientwarfare.structure.gamedata.StructureEntry;
import net.shadowmage.ancientwarfare.structure.gamedata.StructureMap;
import net.shadowmage.ancientwarfare.structure.gamedata.TownMap;
import net.shadowmage.ancientwarfare.structure.template.build.StructureBB;
import net.shadowmage.ancientwarfare.structure.town.capital.CapitalPlanner;
import net.shadowmage.ancientwarfare.structure.town.capital.CapitalRegions;
import net.shadowmage.ancientwarfare.structure.town.capital.CapitalRegionsData;

import java.util.Comparator;
import java.util.Optional;

/*
 * Guaranteed capitals: the build of a planned region capital (triggers, area check, retries, failed). Each test plans its
 * own far super-region (CapitalRegions.testSuperRegion), in its own batch, and removes its plan and reservations after.
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class CapitalBuildGameTests {
	private static final String TEMPLATE = "automation_empty";

	private static TownMap townMap(ServerLevel level) {
		return AWGameData.INSTANCE.getPerWorldData(level, TownMap.class);
	}

	private static int superChunks(ServerLevel level) {
		return CapitalRegionsData.get(level).regionChunks(AWStructureStatics.capitalRegionSize) * CapitalPlanner.REGIONS_PER_SIDE;
	}

	/* starts the plan of the super-region (its corner chunk, outside every window) */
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

	/* the planned entry with the smallest square (the quickest town) */
	private static CapitalPlanner.Entry smallestPlanned(CapitalPlanner.Plan plan) {
		return plan.entries().stream().filter(e -> e.state() == CapitalPlanner.State.PLANNED).min(Comparator.comparingInt(e -> e.faction().minSizeChunks())).orElse(null);
	}

	/* succeedWhen runs the check again after a failure: the first failure is kept and thrown on every later call */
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

	/*
	 * 8: generating a planned centre chunk builds the faction's walled template there with its capital hall; the entry
	 * becomes BUILT and the reservation stays as its record
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "capital_build", timeoutTicks = 12000)
	public static void centreChunkBuildsTheCapital(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		int sx = 56;
		int sz = 40;
		startPlan(helper, level, sx, sz);
		CapitalPlanner.Entry[] target = new CapitalPlanner.Entry[1];
		String[] verdict = new String[1];
		int[] heights = new int[1];
		helper.succeedWhen(() -> {
			if (verdict[0] != null) {
				throw new GameTestAssertException(verdict[0]);
			}
			CapitalPlanner.Plan plan = planOrWait(level, sx, sz);
			boolean done = false;
			try {
				if (target[0] == null) {
					target[0] = smallestPlanned(plan);
					if (target[0] == null) {
						done = true;
						stop(verdict, "no faction was planned");
					}
					net.shadowmage.ancientwarfare.structure.town.TownPlacementValidator.clearEstimates(); //none is known by chance
					heights[0] = CapitalBuilds.INSTANCE.heightsAtStart;
					level.getChunk(Math.floorDiv(target[0].x(), 16), Math.floorDiv(target[0].z(), 16)); //the centre chunk, new
					throw new GameTestAssertException("the centre chunk was generated, the build waits");
				}
				CapitalPlanner.Entry e = target[0];
				CapitalPlanner.Entry now = plan.of(e.faction().name());
				if (now.state() == CapitalPlanner.State.PLANNED) {
					throw new GameTestAssertException("the " + e.faction().name() + " capital has not started");
				}
				done = true;
				//Improvement (background_attempt_chunks): the heights around the town area come from the background threads
				if (AWStructureStatics.backgroundAttemptChunks && CapitalBuilds.INSTANCE.heightsAtStart != heights[0]) {
					stop(verdict, (CapitalBuilds.INSTANCE.heightsAtStart - heights[0]) + " ground heights were computed on the server thread at the start");
				}
				if (now.state() != CapitalPlanner.State.BUILT || now.x() != e.x() || now.z() != e.z()) {
					stop(verdict, "the " + e.faction().name() + " entry is " + now.state() + " at " + now.x() + " " + now.z() + ", not BUILT at " + e.x() + " " + e.z());
				}
				Optional<StructureEntry> town = StructureMap.get(level).getEntriesNear(level, e.x(), e.z(), 4, true, new java.util.ArrayList<>()).stream()
						.filter(s -> s.getName().equals(e.faction().town())).findFirst();
				if (town.isEmpty() || town.get().getCapitalHallPos() == null) {
					done = false;
					throw new GameTestAssertException("the " + e.faction().town() + " at the centre has no capital hall yet");
				}
				BlockPos hall = town.get().getCapitalHallPos();
				if (!level.getBlockState(hall).is(AWNPCBlocks.CAPITAL_HALL.get())) {
					done = false;
					throw new GameTestAssertException("no capital hall block at " + hall + " yet");
				}
				if (!townMap(level).getReservations().contains(CapitalRegions.reservation(level, now))) {
					stop(verdict, "the built capital lost its reservation");
				}
				//the capital's own town entry (not counted as an ordinary town while its reservation stands)
				boolean entry = townMap(level).getTownBoxes().stream().anyMatch(b -> Math.abs(b.getCenterX() - e.x()) < 16 && Math.abs(b.getCenterZ() - e.z()) < 16);
				if (!entry) {
					stop(verdict, "no town entry at the centre");
				}
			}
			finally {
				if (done) {
					cleanUp(level, sx, sz);
				}
			}
		});
	}

	/*
	 * 10: a build refused by the area check drops its reservation and plans the next candidate (one try used); with the
	 * tries used up the faction is FAILED and its reservation is dropped
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "capital_build_refused", timeoutTicks = 6000)
	public static void refusedBuildTriesTheNextCandidateThenFails(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		int sx = 58;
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
					//a structure at the centre: the area check refuses (occupied)
					StructureBB bb = new StructureBB(new BlockPos(e.x() - 4, 60, e.z() - 4), new BlockPos(e.x() + 4, 70, e.z() + 4));
					StructureMap.get(level).setGeneratedAt(level, e.x(), e.z(), new StructureEntry(bb, "capital_build_test_blocker", 0, e.x() >> 4, e.z() >> 4), false);
					level.getChunk(Math.floorDiv(e.x(), 16), Math.floorDiv(e.z(), 16));
					throw new GameTestAssertException("the centre chunk was generated, the build waits");
				}
				CapitalPlanner.Entry e = target[0];
				String faction = e.faction().name();
				CapitalPlanner.Entry now = plan.of(faction);
				if (now.equals(e)) {
					throw new GameTestAssertException("the " + faction + " build was not refused yet");
				}
				if (now.state() == CapitalPlanner.State.BUILT) {
					done = true;
					stop(verdict, "the " + faction + " capital was built over a structure");
				}
				if (now.state() == CapitalPlanner.State.REFUSED || (now.state() == CapitalPlanner.State.PLANNED && now.x() == e.x() && now.z() == e.z())) {
					throw new GameTestAssertException("waiting for the next candidate");
				}
				done = true;
				if (data.tries(sx, sz, faction) != 1) {
					stop(verdict, "the refused build counted " + data.tries(sx, sz, faction) + " tries, not 1");
				}
				if (townMap(level).getReservations().contains(CapitalRegions.reservation(level, e))) {
					stop(verdict, "the refused square at " + e.x() + " " + e.z() + " is still reserved");
				}
				if (now.state() != CapitalPlanner.State.PLANNED) {
					stop(verdict, "no next candidate was planned after one refusal: " + now.state());
				}
				if (!townMap(level).getReservations().contains(CapitalRegions.reservation(level, now))) {
					stop(verdict, "the next candidate at " + now.x() + " " + now.z() + " is not reserved");
				}
				//the tries used up: one more refusal fails the faction and drops the reservation
				data.setTries(sx, sz, faction, AWStructureStatics.capitalRegionBuildTries - 1);
				CapitalRegions.INSTANCE.buildRefused(level, sx, sz, faction, "test");
				CapitalPlanner.Entry last = data.plan(sx, sz).of(faction);
				if (last.state() != CapitalPlanner.State.FAILED) {
					stop(verdict, "after the last try the " + faction + " entry is " + last.state() + ", not FAILED");
				}
				if (townMap(level).getReservations().contains(CapitalRegions.reservation(level, now))) {
					stop(verdict, "the failed faction's square at " + now.x() + " " + now.z() + " is still reserved");
				}
			}
			finally {
				if (done) {
					cleanUp(level, sx, sz);
				}
			}
		});
	}

	/*
	 * 24: a planned centre chunk generated where this jar did not note it fresh (a jar without guaranteed capitals, or one
	 * that did not watch the land while the feature was off); at the next start (the plan read) that faction moves to its
	 * next candidate and the old reservation is gone. Land generated by this jar with the feature off stays fresh
	 * (CapitalPlayerChangeRulesGameTests.landGeneratedWhileOffCostsNoTry).
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "capital_build_restart", timeoutTicks = 6000)
	public static void centreMadeWithTheFeatureOffMovesOnAtStart(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		int sx = 62;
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
					boolean was = AWStructureStatics.capitalRegionsEnabled;
					try {
						AWStructureStatics.capitalRegionsEnabled = false;
						level.getChunk(Math.floorDiv(e.x(), 16), Math.floorDiv(e.z(), 16));
						//as if a jar that does not note fresh land had generated it
						data.removeFresh(net.minecraft.world.level.ChunkPos.asLong(Math.floorDiv(e.x(), 16), Math.floorDiv(e.z(), 16)));
					}
					finally {
						AWStructureStatics.capitalRegionsEnabled = was;
					}
					//the next server start
					CapitalRegions.INSTANCE.serverStarted(level);
					if (data.plan(sx, sz).of(e.faction().name()).equals(e) && data.tries(sx, sz, e.faction().name()) == 0) {
						done = true;
						stop(verdict, "the plan read at the start kept the " + e.faction().name() + " square whose centre was generated with the feature off");
					}
					throw new GameTestAssertException("waiting for the next candidate");
				}
				CapitalPlanner.Entry e = target[0];
				String faction = e.faction().name();
				CapitalPlanner.Entry now = plan.of(faction);
				if (now.state() == CapitalPlanner.State.REFUSED || (now.state() == CapitalPlanner.State.PLANNED && now.x() == e.x() && now.z() == e.z())) {
					throw new GameTestAssertException("waiting for the next candidate");
				}
				done = true;
				if (townMap(level).getReservations().contains(CapitalRegions.reservation(level, e))) {
					stop(verdict, "the old square at " + e.x() + " " + e.z() + " is still reserved");
				}
				if (data.tries(sx, sz, faction) != 1) {
					stop(verdict, "the plan read counted " + data.tries(sx, sz, faction) + " tries, not 1");
				}
				if (now.state() == CapitalPlanner.State.PLANNED && !townMap(level).getReservations().contains(CapitalRegions.reservation(level, now))) {
					stop(verdict, "the next candidate at " + now.x() + " " + now.z() + " is not reserved");
				}
				if (now.state() == CapitalPlanner.State.BUILT) {
					stop(verdict, "the capital was built over the centre generated with the feature off");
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
