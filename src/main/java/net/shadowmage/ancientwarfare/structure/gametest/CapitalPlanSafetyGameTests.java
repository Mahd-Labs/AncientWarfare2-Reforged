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
import net.shadowmage.ancientwarfare.structure.config.AWStructureStatics;
import net.shadowmage.ancientwarfare.structure.gamedata.TownMap;
import net.shadowmage.ancientwarfare.structure.registry.BiomeSubstitutions;
import net.shadowmage.ancientwarfare.structure.template.build.StructureBB;
import net.shadowmage.ancientwarfare.structure.town.capital.CapitalBiomes;
import net.shadowmage.ancientwarfare.structure.town.capital.CapitalPlanner;
import net.shadowmage.ancientwarfare.structure.town.capital.CapitalRegions;
import net.shadowmage.ancientwarfare.structure.town.capital.CapitalRegionsData;
import net.shadowmage.ancientwarfare.structure.worldgen.WorldGenTickHandler;

import java.util.List;
import java.util.Set;
import java.util.function.BooleanSupplier;

/*
 * Guaranteed capitals: the plan step stays cheap and safe on old worlds and across stops.
 * - A candidate over existing chunks is refused before any chunk height estimate is made.
 * - The saved plans and the reservations are made to agree (a stop between the two saves, a jar without reservations).
 * - At server stop no plan is made: a waiting chunk is saved and queued again at the next start.
 * - The plan step's chunk height estimates run in the background, and its plan is the one-pass plan.
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class CapitalPlanSafetyGameTests {
	private static final String TEMPLATE = "automation_empty";

	private static void check(GameTestHelper helper, boolean condition, String message) {
		if (!condition) {
			helper.fail(message);
		}
	}

	private static TownMap townMap(ServerLevel level) {
		return AWGameData.INSTANCE.getPerWorldData(level, TownMap.class);
	}

	/* planner lookups where every biome is home and every square has an existing chunk when exists is true */
	private static final class CountingLookups implements CapitalPlanner.Lookups {
		private final boolean exists;
		int existenceChecks;
		int groundReadyCalls;
		int groundOkCalls;

		CountingLookups(boolean exists) {
			this.exists = exists;
		}

		@Override
		public CapitalBiomes.BiomeView biomeAt(int x, int z) {
			return new CapitalBiomes.BiomeView("minecraft:plains", Set.of());
		}

		@Override
		public boolean isHome(CapitalPlanner.Faction faction, CapitalBiomes.BiomeView biome) {
			return true;
		}

		@Override
		public CapitalBiomes.FactionBiomes tiersOf(CapitalPlanner.Faction faction) {
			return null;
		}

		@Override
		public BiomeSubstitutions.Row exclude() {
			return null;
		}

		@Override
		public List<CapitalPlanner.Town> townsIn(int minX, int minZ, int maxX, int maxZ) {
			return List.of();
		}

		@Override
		public boolean groundReady(CapitalPlanner.Faction faction, int x, int z, BooleanSupplier stop) {
			groundReadyCalls++;
			return true;
		}

		@Override
		public boolean groundOk(CapitalPlanner.Faction faction, int x, int z) {
			groundOkCalls++;
			return true;
		}

		@Override
		public boolean anyChunkExists(int minX, int minZ, int maxX, int maxZ) {
			existenceChecks++;
			return exists;
		}
	}

	private static CapitalPlanner.Plan plan(CountingLookups lookups) {
		CapitalPlanner.Settings settings = new CapitalPlanner.Settings(12345L, 128, CapitalPlanner.Tier.HOME, 400, 400, 800);
		List<CapitalPlanner.Faction> factions = List.of(new CapitalPlanner.Faction("empire", "EmpireWalledTown", 12), new CapitalPlanner.Faction("norska", "NorskaWalledTown", 10));
		return CapitalPlanner.plan(settings, factions, 3, -2, lookups);
	}

	/* a candidate whose square has an existing chunk costs no chunk height estimates (existence is checked first) */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "capital_plan_safety")
	public static void existingChunksCostNoEstimates(GameTestHelper helper) {
		CountingLookups existing = new CountingLookups(true);
		CapitalPlanner.Plan plan = plan(existing);
		check(helper, plan.entries().stream().noneMatch(e -> e.state() == CapitalPlanner.State.PLANNED), "a square was planned over existing chunks");
		check(helper, existing.existenceChecks > 0, "no candidate reached the existence check");
		check(helper, existing.groundReadyCalls == 0 && existing.groundOkCalls == 0,
				existing.existenceChecks + " candidates over existing chunks made " + existing.groundReadyCalls + " ground preparations (estimates) and " + existing.groundOkCalls + " ground checks");
		//the ground is still read where nothing exists
		CountingLookups fresh = new CountingLookups(false);
		CapitalPlanner.Plan freshPlan = plan(fresh);
		check(helper, freshPlan.entries().stream().allMatch(e -> e.state() == CapitalPlanner.State.PLANNED), "a faction was not planned on new land");
		check(helper, fresh.groundReadyCalls >= 2 && fresh.groundOkCalls == fresh.groundReadyCalls, "new land: " + fresh.groundReadyCalls + " ground preparations, " + fresh.groundOkCalls + " ground checks");
		helper.succeed();
	}

	/* a planned entry without its reservation gets it back, a built one keeps its own, a reservation without a plan is removed */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "capital_plan_agree")
	public static void plansAndReservationsAgree(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		CapitalRegionsData data = CapitalRegionsData.get(level);
		int regionChunks = data.regionChunks(AWStructureStatics.capitalRegionSize);
		int sx = 60;
		int sz = 40;
		int base = sx * regionChunks * CapitalPlanner.REGIONS_PER_SIDE * 16;
		int baseZ = sz * regionChunks * CapitalPlanner.REGIONS_PER_SIDE * 16;
		CapitalPlanner.Entry planned = new CapitalPlanner.Entry(new CapitalPlanner.Faction("empire", "EmpireWalledTown", 12), CapitalPlanner.State.PLANNED, base + 1000, baseZ + 1000,
				CapitalPlanner.Tier.HOME, 0, 1);
		CapitalPlanner.Entry built = new CapitalPlanner.Entry(new CapitalPlanner.Faction("norska", "NorskaWalledTown", 10), CapitalPlanner.State.BUILT, base + 4000, baseZ + 1000,
				CapitalPlanner.Tier.HOME, 6, 2);
		CapitalPlanner.Entry failed = new CapitalPlanner.Entry(new CapitalPlanner.Faction("nogg", "NoggWalledTown", 8), CapitalPlanner.State.FAILED, 0, 0, null, -1, -1);
		check(helper, data.plan(sx, sz) == null, "the super-region is planned already");
		TownMap.CapitalReservation plannedReservation = CapitalRegions.reservation(level, planned);
		TownMap.CapitalReservation builtReservation = CapitalRegions.reservation(level, built);
		TownMap.CapitalReservation orphan = new TownMap.CapitalReservation(new StructureBB(new BlockPos(base + 2000, level.getMinBuildHeight(), baseZ + 3000),
				new BlockPos(base + 2273, level.getMaxBuildHeight(), baseZ + 3273)), "sarkonid");
		int[] counts;
		try {
			//the plans file was saved, the reservations were not (or were dropped by a jar without them); an old square stays reserved
			data.putPlan(new CapitalPlanner.Plan(sx, sz, regionChunks, List.of(planned, built, failed)));
			townMap(level).addReservation(builtReservation);
			townMap(level).addReservation(orphan);
			counts = CapitalRegions.agree(level);
			check(helper, townMap(level).getReservations().contains(plannedReservation), "the planned empire square has no reservation after the repair");
			check(helper, townMap(level).getReservations().stream().filter(builtReservation::equals).count() == 1, "the built norska square does not have exactly one reservation");
			check(helper, !townMap(level).getReservations().contains(orphan), "the reservation without a plan entry is still there");
			check(helper, counts[0] >= 1 && counts[1] >= 1, "the repair counted " + counts[0] + " added, " + counts[1] + " removed");
			int[] again = CapitalRegions.agree(level);
			check(helper, again[0] == 0 && again[1] == 0, "a second repair still changed " + again[0] + " added, " + again[1] + " removed");
		}
		finally {
			townMap(level).removeReservation(plannedReservation);
			townMap(level).removeReservation(builtReservation);
			townMap(level).removeReservation(orphan);
			data.removePlan(sx, sz);
		}
		helper.succeed();
	}

	/*
	 * server stop: no plan is made or finished then; a chunk that waits for a plan is saved with the plans and queued
	 * again as a new chunk at the next start, where its super-region is planned and the chunk goes on
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "capital_plan_stop", timeoutTicks = 2400)
	public static void chunkWaitingAtStopIsQueuedAgainAtStart(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		check(helper, CapitalRegions.applies(level), "the test needs capital regions and town generation on, in the overworld");
		check(helper, !CapitalRegions.INSTANCE.isPlanning(), "a plan is running already");
		CapitalRegionsData data = CapitalRegionsData.get(level);
		int superChunks = data.regionChunks(AWStructureStatics.capitalRegionSize) * CapitalPlanner.REGIONS_PER_SIDE;
		int ax = 48;
		int bx = 50;
		int sz = 40;
		int bcx = bx * superChunks;
		int bcz = sz * superChunks;
		check(helper, data.plan(ax, sz) == null && data.plan(bx, sz) == null, "a test super-region is planned already");
		CapitalRegions.INSTANCE.testSuperRegion(ax, sz, true);
		CapitalRegions.INSTANCE.testSuperRegion(bx, sz, true);
		boolean[] restarted = new boolean[1];
		String[] verdict = new String[1];
		try {
			boolean firstWaits = !CapitalRegions.INSTANCE.readyFor(level, ax * superChunks, sz * superChunks, false);
			check(helper, firstWaits && CapitalRegions.INSTANCE.isPlanning(), "the first super-region's plan did not start");
			long t = System.nanoTime();
			boolean goesOn = CapitalRegions.INSTANCE.readyFor(level, bcx, bcz, true);
			long ms = (System.nanoTime() - t) / 1000000;
			check(helper, !goesOn, "the chunk of the unplanned super-region went on at the stop without a plan");
			check(helper, data.plan(ax, sz) == null && data.plan(bx, sz) == null, "a plan was made at the stop");
			check(helper, java.util.Arrays.stream(data.waiting()).anyMatch(c -> c == net.minecraft.world.level.ChunkPos.asLong(bcx, bcz)), "the waiting chunk was not saved with the plans");
			check(helper, ms < 50, "the stop took " + ms + " ms for the waiting chunk");
			//the stop drops the plan in progress; the next start queues the saved chunk again
			CapitalRegions.INSTANCE.clear();
			CapitalRegions.INSTANCE.serverStarted(level);
			restarted[0] = true;
			check(helper, data.waiting().length == 0, "the waiting chunks were not taken at the start");
			check(helper, WorldGenTickHandler.INSTANCE.isNewChunkQueued(level, bcx, bcz), "the saved chunk was not queued again at the start");
		}
		catch (RuntimeException e) {
			CapitalRegions.INSTANCE.clear();
			cleanUp(level, ax, sz);
			cleanUp(level, bx, sz);
			throw e;
		}
		helper.succeedWhen(() -> {
			if (verdict[0] != null) {
				throw new GameTestAssertException(verdict[0]);
			}
			if (data.plan(bx, sz) == null || WorldGenTickHandler.INSTANCE.isNewChunkQueued(level, bcx, bcz)) {
				throw new GameTestAssertException("the queued chunk's super-region is not planned yet or the chunk still waits");
			}
			CapitalRegions.INSTANCE.clear();
			cleanUp(level, ax, sz);
			cleanUp(level, bx, sz);
		});
	}

	/*
	 * the plan step computes no chunk height estimate on the server thread (they run on threads of their own) and its
	 * plan is the one-pass plan
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "capital_plan_background", timeoutTicks = 2400)
	public static void planEstimatesRunInTheBackground(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		check(helper, CapitalRegions.applies(level), "the test needs capital regions and town generation on, in the overworld");
		CapitalRegionsData data = CapitalRegionsData.get(level);
		int regionChunks = data.regionChunks(AWStructureStatics.capitalRegionSize);
		int sx = 64;
		int sz = 40;
		check(helper, data.plan(sx, sz) == null, "the super-region is planned already");
		CapitalPlanner.Plan expected = CapitalPlanner.plan(CapitalRegions.settings(level, regionChunks), CapitalRegions.factions(), sx, sz, CapitalRegions.plannerLookups(CapitalRegions.lookups(level)));
		int made = CapitalRegions.INSTANCE.plansMade;
		CapitalRegions.INSTANCE.testSuperRegion(sx, sz, true);
		level.getChunk(sx * regionChunks * CapitalPlanner.REGIONS_PER_SIDE, sz * regionChunks * CapitalPlanner.REGIONS_PER_SIDE);
		String[] verdict = new String[1];
		helper.succeedWhen(() -> {
			if (verdict[0] != null) {
				throw new GameTestAssertException(verdict[0]);
			}
			CapitalPlanner.Plan plan = data.plan(sx, sz);
			if (plan == null || CapitalRegions.INSTANCE.plansMade == made) {
				throw new GameTestAssertException("the super-region is not planned yet");
			}
			String failure = null;
			if (!plan.equals(expected)) {
				failure = "the plan made with background estimates is not the one-pass plan";
			} else if (CapitalRegions.INSTANCE.lastPlanServerHeights != 0) {
				failure = CapitalRegions.INSTANCE.lastPlanServerHeights + " chunk heights were computed on the server thread";
			} else if (CapitalRegions.INSTANCE.lastPlanBackgroundEstimates + CapitalRegions.INSTANCE.lastPlanCachedEstimates <= 0) {
				failure = "the plan read no chunk height (none in the background, none from the town search's cache)";
			} else if (CapitalRegions.INSTANCE.lastPlanLongestNanos > 10_000_000L) {
				failure = "a plan tick took " + CapitalRegions.INSTANCE.lastPlanLongestNanos / 1000000 + " ms";
			}
			cleanUp(level, sx, sz);
			if (failure != null) {
				verdict[0] = failure;
				throw new GameTestAssertException(failure);
			}
		});
	}

	private static void cleanUp(ServerLevel level, int sx, int sz) {
		CapitalRegions.INSTANCE.testSuperRegion(sx, sz, false);
		CapitalRegionsData data = CapitalRegionsData.get(level);
		CapitalPlanner.Plan plan = data.plan(sx, sz);
		if (plan != null) {
			for (CapitalPlanner.Entry e : plan.entries()) {
				if (e.state() == CapitalPlanner.State.PLANNED) {
					townMap(level).removeReservation(CapitalRegions.reservation(level, e));
				}
			}
			data.removePlan(sx, sz);
		}
	}
}
