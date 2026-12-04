package net.shadowmage.ancientwarfare.structure.town.capital;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.shadowmage.ancientwarfare.core.gamedata.AWGameData;
import net.shadowmage.ancientwarfare.structure.AncientWarfareStructure;
import net.shadowmage.ancientwarfare.structure.config.AWStructureStatics;
import net.shadowmage.ancientwarfare.structure.gamedata.StructureEntry;
import net.shadowmage.ancientwarfare.structure.gamedata.StructureMap;
import net.shadowmage.ancientwarfare.structure.gamedata.TownMap;
import net.shadowmage.ancientwarfare.structure.registry.BiomeSubstitutions;
import net.shadowmage.ancientwarfare.structure.template.build.StructureBB;
import net.shadowmage.ancientwarfare.structure.town.CapitalTable;
import net.shadowmage.ancientwarfare.structure.town.TownTemplate;
import net.shadowmage.ancientwarfare.structure.town.TownTemplateManager;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.function.BooleanSupplier;

/*
 * The plan step of world generation (WorldGenTickHandler, before the structure and town calls of a new chunk).
 * - Applies only while capital_regions_enabled and enable_town_generation are on, in the overworld. Otherwise every
 *   chunk goes on as before and nothing is read or saved (not even the region size).
 * - A new chunk whose super-region has a saved plan goes on. Otherwise the super-region is planned first: the chunk
 *   waits in the new-chunk queue (as chunks under a structure being placed do) until the plan is done and its
 *   reservations are written, so no structure or town attempt of that super-region runs before them.
 * - One plan is made at a time, spread over ticks: at most PLAN_BUDGET_NANOS of planning per server tick, checked
 *   before each candidate after the first and between chunk height estimates (one estimate is about 0.2 ms), so a tick
 *   goes over the budget by at most one candidate's biome reads or one estimate. Chunks of other unplanned super-regions
 *   wait their turn. The chunk height estimates of a candidate are computed on threads of their own
 *   (CapitalWorld.Lookups.background); the server thread asks for them and collects them, and the candidate waits.
 * - When the plan is done it is saved (CapitalRegionsData) and each planned square becomes a reservation in TownMap
 *   (the minSize area plus the margin, full world height, the faction's name).
 * - Lookups: biomes through the walled template's biome list (TownTemplateManager, the beta 3 resolver's names);
 *   towns from TownMap with the faction of their template, found by the StructureMap entry with the same box (N7), and
 *   the reservations as region capitals; all sorted by x, z so the plan never depends on map order. A faction whose
 *   walled template is not loaded is never planned (failed or no_biome).
 * - The plans file and the reservations (TownMap) are two files. At server start (and on the first use of the step)
 *   they are made to agree: a planned or built entry without its reservation gets it back, a reservation without such
 *   an entry is removed. That covers a stop between the two saves and a jar without reservations that dropped them.
 * - At server stop no plan is made or finished: the plan in progress is dropped (made again from the start), and a
 *   chunk that waits for a plan is saved with the plans (CapitalRegionsData waiting) and queued again as a new chunk at
 *   the next start, so its structure and town attempts still run, after its super-region's plan.
 * - Built capitals (G5): a region capital that is built keeps its reservation as its record, its plan entry BUILT, so
 *   the capital gap and the faction gap keep holding after the build.
 */
public final class CapitalRegions {
	public static final CapitalRegions INSTANCE = new CapitalRegions();
	public static final long PLAN_BUDGET_NANOS = 5_000_000L;

	private CapitalPlanner.Run running;
	private CapitalWorld.Lookups runningLookups;
	private ServerLevel runningLevel;
	private int runningSx;
	private int runningSz;
	private int runningTicks;
	private long runningNanos;
	private long runningLongestNanos;
	private long runningStartNanos;
	private long runningWallStart;
	private String runningLongestBreakdown = "";
	private long runningGcMillis;
	private int runningChunkLoads;
	private ServerLevel agreedLevel;
	/* builds refused: the next candidate of the faction is planned (one at a time, after the plan in progress) */
	private record Retry(ServerLevel level, int sx, int sz, String faction) {}

	private final List<Retry> retries = new ArrayList<>();
	private String runningRetry;
	//diagnostics
	public int plansMade;
	public long longestPlanTickNanos;
	//the last plan made by the plan step: chunk heights computed on the server thread, in the background, longest tick
	public int lastPlanServerHeights = -1;
	public int lastPlanBackgroundEstimates = -1;
	public int lastPlanCachedEstimates = -1;
	public long lastPlanLongestNanos = -1;

	/* GameTest server only: the super-regions the plan step plans there (testSuperRegion) */
	private final java.util.Set<Long> testSuperRegions = new java.util.HashSet<>();

	private CapitalRegions() {}

	/* GameTests: lets the plan step plan this super-region in a GameTest world (true), or not any more (false) */
	public void testSuperRegion(int sx, int sz, boolean planned) {
		if (planned) {
			testSuperRegions.add(key(sx, sz));
		} else {
			testSuperRegions.remove(key(sx, sz));
		}
	}

	private static long key(int sx, int sz) {
		return ((long) sx << 32) | (sz & 0xFFFFFFFFL);
	}

	/* the plan step applies to this level now */
	public static boolean applies(Level level) {
		return AWStructureStatics.capitalRegionsEnabled && AWStructureStatics.enableTownGeneration && level instanceof ServerLevel && level.dimension() == Level.OVERWORLD;
	}

	/*
	 * true when the new chunk may go on to its structure and town attempts: the step does not apply, or the chunk's
	 * super-region has a plan. Otherwise a plan of it is started (or continued; finishing: the chunk is saved to wait for
	 * the next start) and false.
	 */
	public boolean readyFor(Level world, int chunkX, int chunkZ, boolean finishing) {
		if (!applies(world)) {
			return true;
		}
		ServerLevel level = (ServerLevel) world;
		CapitalRegionsData data = CapitalRegionsData.get(level);
		int regionChunks = data.regionChunks(AWStructureStatics.capitalRegionSize);
		int sx = CapitalPlanner.superRegionOf(chunkX, regionChunks);
		int sz = CapitalPlanner.superRegionOf(chunkZ, regionChunks);
		if (level.getServer() instanceof net.minecraft.gametest.framework.GameTestServer && !testSuperRegions.contains(key(sx, sz))) {
			return true; //GameTest worlds: only the super-regions a test asks for are planned, so no reservation lands on other tests' sites
		}
		if (agreedLevel != level) {
			agreedLevel = level;
			agree(level);
			CapitalBuilds.INSTANCE.checkPlans(level);
			CapitalBuilds.INSTANCE.queueFresh(level);
			queueRefused(level);
		}
		if (data.plan(sx, sz) != null) {
			return true;
		}
		if (finishing) {
			//server stop: no plan is made now (the one in progress is dropped); the chunk is saved with the plans and queued
			//again at the next start, so its structure and town attempts run after its super-region's plan
			data.addWaiting(chunkX, chunkZ);
			return false;
		}
		if (running == null) {
			start(level, sx, sz, regionChunks);
		}
		return false;
	}

	/* one tick of planning, at most PLAN_BUDGET_NANOS; a waiting retry starts when no plan runs */
	public void tick() {
		if (running == null) {
			while (!retries.isEmpty() && running == null) {
				Retry r = retries.remove(0);
				if (applies(r.level())) {
					startRetry(r);
				}
			}
			if (running == null) {
				return;
			}
		}
		if (!applies(runningLevel)) {
			running = null; //switched off while planning: nothing is saved
			return;
		}
		long deadline = System.nanoTime() + PLAN_BUDGET_NANOS;
		step(() -> System.nanoTime() > deadline);
	}

	public boolean isPlanning() {
		return running != null;
	}

	/* a plan or a retry runs or waits */
	public boolean hasWork() {
		return running != null || !retries.isEmpty();
	}

	/* server stop: a plan in progress is dropped (made again from the start next time) */
	public void clear() {
		if (runningLookups != null) {
			runningLookups.cancel();
		}
		running = null;
		runningRetry = null;
		runningLevel = null;
		runningLookups = null;
	}

	/* server stop */
	public void reset() {
		clear();
		testSuperRegions.clear();
		agreedLevel = null;
		keySeenOn = null;
		retries.clear();
		CapitalWorld.shutdownEstimates();
	}

	/* server start: the plans and the reservations of the overworld are made to agree (key on only) */
	public void serverStarted(ServerLevel overworld) {
		agreedLevel = null;
		keySeenOn = overworld == null ? null : applies(overworld);
		if (overworld != null && !applies(overworld)) {
			//key off: the chunks that waited for a plan run their attempts now, as with the key off (the fresh chunks are kept)
			CapitalRegionsData data = CapitalRegionsData.get(overworld);
			long[] waiting = data.takeWaiting();
			for (long chunk : waiting) {
				net.shadowmage.ancientwarfare.structure.worldgen.WorldGenTickHandler.INSTANCE.requeueNewChunk(overworld, net.minecraft.world.level.ChunkPos.getX(chunk),
						net.minecraft.world.level.ChunkPos.getZ(chunk));
			}
			if (waiting.length > 0) {
				AncientWarfareStructure.LOG.info("Capital regions are off: {} chunks that waited for a plan at the last stop are queued again without one", waiting.length);
			}
			return;
		}
		if (overworld != null && AWStructureStatics.capitalRegionsEnabled) {
			agreedLevel = overworld;
			agree(overworld);
			CapitalBuilds.INSTANCE.checkPlans(overworld);
			CapitalBuilds.INSTANCE.queueFresh(overworld);
			queueRefused(overworld);
			//chunks that waited for a plan when the server stopped: queued again as new chunks
			long[] waiting = CapitalRegionsData.get(overworld).takeWaiting();
			for (long chunk : waiting) {
				net.shadowmage.ancientwarfare.structure.worldgen.WorldGenTickHandler.INSTANCE.requeueNewChunk(overworld, net.minecraft.world.level.ChunkPos.getX(chunk),
						net.minecraft.world.level.ChunkPos.getZ(chunk));
			}
			if (waiting.length > 0) {
				AncientWarfareStructure.LOG.info("Capital regions: {} chunks that waited for a plan at the last stop are queued again", waiting.length);
			}
		}
	}

	/* whether the step applied at the last look (null before the server started) */
	private Boolean keySeenOn;

	/*
	 * every server tick: the key (capital_regions_enabled, enable_town_generation) switched during the run. Off: nothing
	 * to do (the fresh chunks are kept, player changes still refuse squares, CapitalBuilds). On again: the plans and
	 * reservations are made to agree and the squares are checked as at a start (checkPlans, also a town placed in a
	 * square meanwhile), with no restart.
	 */
	public void watchKey(ServerLevel overworld) {
		if (overworld == null) {
			return;
		}
		boolean on = applies(overworld);
		if (keySeenOn == null) {
			keySeenOn = on; //the start did this (serverStarted); here only when it was not seen
			return;
		}
		if (on == keySeenOn) {
			return;
		}
		keySeenOn = on;
		if (!on) {
			AncientWarfareStructure.LOG.info("Capital regions switched off: no plans or builds until they are on again");
			return;
		}
		agreedLevel = overworld;
		agree(overworld);
		int refused = CapitalBuilds.INSTANCE.checkPlans(overworld);
		CapitalBuilds.INSTANCE.queueFresh(overworld);
		queueRefused(overworld);
		AncientWarfareStructure.LOG.info("Capital regions switched on: plans checked, {} squares refused", refused);
	}

	/*
	 * a build of a planned square was refused (section 7): one more of the faction's capital_region_build_tries, the
	 * square's reservation is dropped, and either the next candidate is planned (a retry, after the plan in progress) or,
	 * with the tries used up, the faction is FAILED in that super-region
	 */
	public void buildRefused(ServerLevel level, int sx, int sz, String faction, String reason) {
		buildRefused(level, sx, sz, faction, reason, true);
	}

	/* counts false: the square is refused and the next candidate planned without using a try (a player's change) */
	public void buildRefused(ServerLevel level, int sx, int sz, String faction, String reason, boolean counts) {
		CapitalRegionsData data = CapitalRegionsData.get(level);
		CapitalPlanner.Plan plan = data.plan(sx, sz);
		CapitalPlanner.Entry e = plan == null ? null : plan.of(faction);
		if (e == null || e.state() != CapitalPlanner.State.PLANNED) {
			return;
		}
		int tries = data.tries(sx, sz, faction) + (counts ? 1 : 0);
		data.setTries(sx, sz, faction, tries);
		AWGameData.INSTANCE.getPerWorldData(level, TownMap.class).removeReservation(reservation(level, e));
		//the refusal is saved with its try before the next candidate is planned, so a stop in between never counts it again
		data.setEntry(sx, sz, new CapitalPlanner.Entry(e.faction(), CapitalPlanner.State.REFUSED, e.x(), e.z(), e.tier(), e.region(), e.candidate()));
		if (counts && tries >= AWStructureStatics.capitalRegionBuildTries) {
			data.setEntry(sx, sz, new CapitalPlanner.Entry(e.faction(), CapitalPlanner.State.FAILED, 0, 0, null, -1, -1));
			AncientWarfareStructure.LOG.info("Capital regions: the {} capital of super-region {} {} failed after {} refused builds (last at {} {}: {}), its reservation is dropped", faction, sx, sz, tries, e.x(),
					e.z(), reason);
			return;
		}
		if (counts) {
			AncientWarfareStructure.LOG.info("Capital regions: the {} capital at {} {} in super-region {} {} was refused ({}), try {} of {}: the next candidate is planned", faction, e.x(), e.z(), sx, sz, reason, tries,
					AWStructureStatics.capitalRegionBuildTries);
		} else {
			AncientWarfareStructure.LOG.info("Capital regions: the {} capital at {} {} in super-region {} {} was refused ({}), no try used ({} of {}): the next candidate is planned", faction, e.x(), e.z(), sx, sz,
					reason, tries, AWStructureStatics.capitalRegionBuildTries);
		}
		retries.add(new Retry(level, sx, sz, faction));
	}

	/* the refused entries whose next candidate was not planned yet (a stop came between): their retry, no new try */
	private void queueRefused(ServerLevel level) {
		for (CapitalPlanner.Plan plan : CapitalRegionsData.get(level).plans().values()) {
			for (CapitalPlanner.Entry e : plan.entries()) {
				if (e.state() == CapitalPlanner.State.REFUSED && retries.stream().noneMatch(r -> r.sx() == plan.sx() && r.sz() == plan.sz() && r.faction().equals(e.faction().name()))) {
					retries.add(new Retry(level, plan.sx(), plan.sz(), e.faction().name()));
				}
			}
		}
	}

	/* a retry is waiting or running for the faction (tests) */
	public boolean retryPending(int sx, int sz, String faction) {
		return (runningRetry != null && runningRetry.equals(faction) && runningSx == sx && runningSz == sz)
				|| retries.stream().anyMatch(r -> r.sx() == sx && r.sz() == sz && r.faction().equals(faction));
	}

	private void startRetry(Retry r) {
		CapitalPlanner.Plan plan = CapitalRegionsData.get(r.level()).plan(r.sx(), r.sz());
		if (plan == null || plan.of(r.faction()) == null || plan.of(r.faction()).state() != CapitalPlanner.State.REFUSED) {
			return;
		}
		long start = System.nanoTime();
		runningLookups = lookups(r.level()).background();
		running = CapitalPlanner.Run.retry(settings(r.level(), plan.regionChunks()), factions(), plan, r.faction(), plannerLookups(runningLookups));
		runningRetry = r.faction();
		runningLevel = r.level();
		runningSx = r.sx();
		runningSz = r.sz();
		runningTicks = 0;
		runningNanos = 0;
		runningLongestNanos = 0;
		runningLongestBreakdown = "";
		runningGcMillis = 0;
		runningChunkLoads = 0;
		runningStartNanos = System.nanoTime() - start;
		runningWallStart = start;
	}

	/*
	 * makes the saved plans and the TownMap reservations agree: every planned or built entry gets its reservation (added
	 * when missing), every reservation that is no such entry's is removed. Returns {added, removed}; one log line when
	 * either is not 0.
	 */
	public static int[] agree(ServerLevel level) {
		CapitalRegionsData data = CapitalRegionsData.get(level);
		TownMap towns = AWGameData.INSTANCE.getPerWorldData(level, TownMap.class);
		java.util.Set<TownMap.CapitalReservation> wanted = new java.util.LinkedHashSet<>();
		for (CapitalPlanner.Plan plan : data.plans().values()) {
			for (CapitalPlanner.Entry e : plan.entries()) {
				if (e.state() == CapitalPlanner.State.PLANNED || e.state() == CapitalPlanner.State.BUILT) {
					wanted.add(reservation(level, e));
				}
			}
		}
		int removed = 0;
		for (TownMap.CapitalReservation reservation : List.copyOf(towns.getReservations())) {
			if (!wanted.contains(reservation)) {
				towns.removeReservation(reservation);
				removed++;
			}
		}
		int added = 0;
		for (TownMap.CapitalReservation reservation : wanted) {
			if (!towns.getReservations().contains(reservation)) {
				towns.addReservation(reservation);
				added++;
			}
		}
		if (added > 0 || removed > 0) {
			AncientWarfareStructure.LOG.info("Capital regions: {} reservations added for saved plans, {} reservations without a plan removed", added, removed);
		}
		return new int[] {added, removed};
	}

	private void start(ServerLevel level, int sx, int sz, int regionChunks) {
		long start = System.nanoTime();
		runningLookups = lookups(level).background();
		running = new CapitalPlanner.Run(settings(level, regionChunks), factions(), sx, sz, plannerLookups(runningLookups));
		runningLevel = level;
		runningSx = sx;
		runningSz = sz;
		runningTicks = 0;
		runningNanos = 0;
		runningLongestNanos = 0;
		runningLongestBreakdown = "";
		runningGcMillis = 0;
		runningChunkLoads = 0;
		runningStartNanos = System.nanoTime() - start;
		runningWallStart = start;
	}

	private static long gcMillis() {
		long total = 0;
		for (java.lang.management.GarbageCollectorMXBean gc : java.lang.management.ManagementFactory.getGarbageCollectorMXBeans()) {
			total += Math.max(0, gc.getCollectionTime());
		}
		return total;
	}

	private void step(BooleanSupplier stop) {
		CapitalWorld.Lookups l = runningLookups;
		long b0 = l.biomeNanos, h0 = l.heightNanos, r0 = l.headerNanos, m0 = l.memoryNanos;
		int bn0 = l.biomeReads, hn0 = l.heightReads, rn0 = l.headerChecks;
		long gc0 = gcMillis();
		int loads0 = net.shadowmage.ancientwarfare.structure.worldgen.WorldGenTickHandler.INSTANCE.getNewChunkLoads();
		long start = System.nanoTime();
		boolean done = running.step(stop);
		long time = System.nanoTime() - start;
		long gc = gcMillis() - gc0;
		int loads = net.shadowmage.ancientwarfare.structure.worldgen.WorldGenTickHandler.INSTANCE.getNewChunkLoads() - loads0;
		runningGcMillis += gc;
		runningChunkLoads += loads;
		runningNanos += time;
		runningTicks++;
		if (time > runningLongestNanos) {
			runningLongestBreakdown = String.format(java.util.Locale.ROOT, "biomes %.1f ms/%d, heights %.1f ms/%d, headers %.1f ms/%d, chunk map %.1f ms, gc %d ms, new chunks %d", (l.biomeNanos - b0) / 1e6,
					l.biomeReads - bn0, (l.heightNanos - h0) / 1e6, l.heightReads - hn0, (l.headerNanos - r0) / 1e6, l.headerChecks - rn0, (l.memoryNanos - m0) / 1e6, gc, loads);
		}
		runningLongestNanos = Math.max(runningLongestNanos, time);
		longestPlanTickNanos = Math.max(longestPlanTickNanos, time);
		if (done) {
			finish();
		}
	}

	private void finish() {
		if (runningRetry != null) {
			finishRetry();
			return;
		}
		CapitalPlanner.Plan plan = running.plan();
		ServerLevel level = runningLevel;
		CapitalRegionsData.get(level).putPlan(plan);
		TownMap towns = AWGameData.INSTANCE.getPerWorldData(level, TownMap.class);
		StringBuilder line = new StringBuilder();
		for (CapitalPlanner.Entry e : plan.entries()) {
			line.append(", ").append(e.faction().name()).append(' ').append(e.state().name().toLowerCase(java.util.Locale.ROOT));
			if (e.state() == CapitalPlanner.State.PLANNED || e.state() == CapitalPlanner.State.EXISTING) {
				line.append(" at ").append(e.x()).append(' ').append(e.z());
			}
			if (e.state() == CapitalPlanner.State.PLANNED) {
				TownMap.CapitalReservation reservation = reservation(level, e);
				if (!towns.getReservations().contains(reservation)) {
					towns.addReservation(reservation);
				}
			}
		}
		plansMade++;
		lastPlanServerHeights = runningLookups.heightReads;
		lastPlanBackgroundEstimates = runningLookups.backgroundEstimates.get();
		lastPlanCachedEstimates = runningLookups.cachedEstimates;
		lastPlanLongestNanos = runningLongestNanos;
		AncientWarfareStructure.LOG.info("Capital regions: planned super-region {} {} in {} ticks, {} ms, longest tick {} ms [{}], start {} ms ({} candidates; {}){}", runningSx, runningSz,
				runningTicks, runningNanos / 1000000, String.format(java.util.Locale.ROOT, "%.1f", runningLongestNanos / 1e6), runningLongestBreakdown,
				String.format(java.util.Locale.ROOT, "%.1f", runningStartNanos / 1e6), running.candidatesRead(), totals(), line);
		clear();
	}

	/* the plan's totals per kind of lookup (diagnostics) */
	private String totals() {
		CapitalWorld.Lookups l = runningLookups;
		return String.format(java.util.Locale.ROOT,
				"biomes %.0f ms/%d, heights on the server thread %.0f ms/%d, in the background %.0f ms/%d, cached %d, headers %.0f ms/%d, chunk map %.0f ms, gc %d ms, new chunks %d, wall %d ms",
				l.biomeNanos / 1e6, l.biomeReads, l.heightNanos / 1e6, l.heightReads, l.backgroundNanos.get() / 1e6, l.backgroundEstimates.get(), l.cachedEstimates, l.headerNanos / 1e6, l.headerChecks,
				l.memoryNanos / 1e6, runningGcMillis, runningChunkLoads, (System.nanoTime() - runningWallStart) / 1000000);
	}

	private void finishRetry() {
		ServerLevel level = runningLevel;
		CapitalPlanner.Entry e = running.plan().of(runningRetry);
		CapitalRegionsData data = CapitalRegionsData.get(level);
		data.setEntry(runningSx, runningSz, e);
		if (e.state() == CapitalPlanner.State.PLANNED) {
			TownMap towns = AWGameData.INSTANCE.getPerWorldData(level, TownMap.class);
			TownMap.CapitalReservation reservation = reservation(level, e);
			if (!towns.getReservations().contains(reservation)) {
				towns.addReservation(reservation);
			}
		}
		plansMade++;
		AncientWarfareStructure.LOG.info("Capital regions: next candidate of the {} capital in super-region {} {}: {}{} in {} ticks, {} ms ({} candidates, {} chunk heights)", runningRetry, runningSx, runningSz,
				e.state().name().toLowerCase(java.util.Locale.ROOT), e.state() == CapitalPlanner.State.PLANNED ? " at " + e.x() + " " + e.z() : "", runningTicks, runningNanos / 1000000,
				running.candidatesRead(), runningLookups.heightReads);
		clear();
	}

	/*
	 * the reservation's extra blocks on each side beyond the square: the built town area is chunk aligned and lies 8
	 * blocks off the square's middle (centres are at 8 in their chunk), so the build's 25-block structure margin
	 * (TownPlacementValidator.commandArea) reaches 8 blocks past the square on the low x and z sides
	 */
	public static final int RESERVATION_EXTRA = 8;

	/* the reservation of a planned entry: its square (minSize area plus the margin) grown by RESERVATION_EXTRA, full world height */
	public static TownMap.CapitalReservation reservation(ServerLevel level, CapitalPlanner.Entry e) {
		return new TownMap.CapitalReservation(new StructureBB(new BlockPos(e.minX() - RESERVATION_EXTRA, level.getMinBuildHeight(), e.minZ() - RESERVATION_EXTRA),
				new BlockPos(e.maxX() + RESERVATION_EXTRA, level.getMaxBuildHeight(), e.maxZ() + RESERVATION_EXTRA)), e.faction().name());
	}

	public static CapitalPlanner.Settings settings(ServerLevel level, int regionChunks) {
		return new CapitalPlanner.Settings(level.getSeed(), regionChunks, CapitalPlanner.Tier.ANY, AWStructureStatics.townClosestDistance, AWStructureStatics.capitalGapSameFaction,
				AWStructureStatics.capitalGapOtherFaction);
	}

	/* the five factions in CapitalTable order, minSize from the loaded walled template (0 when it is not loaded) */
	public static List<CapitalPlanner.Faction> factions() {
		return CapitalWorld.factions(town -> template(town).map(TownTemplate::getMinSize).orElse(0));
	}

	private static Optional<TownTemplate> template(String name) {
		return TownTemplateManager.INSTANCE.getTemplate(name);
	}

	/* the world lookups of one plan */
	public static CapitalWorld.Lookups lookups(ServerLevel level) {
		return new CapitalWorld.Lookups(level, (faction, biome) -> template(faction.town()).map(t -> TownTemplateManager.INSTANCE.isBiomeValidFor(biome.id(), t)).orElse(false),
				(minX, minZ, maxX, maxZ) -> towns(level, minX, minZ, maxX, maxZ));
	}

	/* the lookups as the planner gets them: a faction without its walled template loaded never passes the ground check */
	public static CapitalPlanner.Lookups plannerLookups(CapitalWorld.Lookups world) {
		return new CapitalPlanner.Lookups() {
			@Override
			public CapitalBiomes.BiomeView biomeAt(int x, int z) {
				return world.biomeAt(x, z);
			}

			@Override
			public boolean isHome(CapitalPlanner.Faction faction, CapitalBiomes.BiomeView biome) {
				return world.isHome(faction, biome);
			}

			@Override
			public CapitalBiomes.FactionBiomes tiersOf(CapitalPlanner.Faction faction) {
				return world.tiersOf(faction);
			}

			@Override
			public BiomeSubstitutions.Row exclude() {
				return world.exclude();
			}

			@Override
			public List<CapitalPlanner.Town> townsIn(int minX, int minZ, int maxX, int maxZ) {
				return world.townsIn(minX, minZ, maxX, maxZ);
			}

			@Override
			public boolean groundReady(CapitalPlanner.Faction faction, int x, int z, BooleanSupplier stop) {
				return faction.minSizeChunks() <= 0 || world.groundReady(faction, x, z, stop);
			}

			@Override
			public boolean groundOk(CapitalPlanner.Faction faction, int x, int z) {
				return faction.minSizeChunks() > 0 && world.groundOk(faction, x, z);
			}

			@Override
			public boolean anyChunkExists(int minX, int minZ, int maxX, int maxZ) {
				return world.anyChunkExists(minX, minZ, maxX, maxZ);
			}
		};
	}

	/*
	 * the towns whose centre lies in the box: TownMap's towns (faction: the territory name of the template named by the
	 * StructureMap entry with the same box, N7; walled capital: that name is in CapitalTable) and the reservations as
	 * region capitals; sorted by x, then z, then reservations last
	 */
	static List<CapitalPlanner.Town> towns(ServerLevel level, int minX, int minZ, int maxX, int maxZ) {
		TownMap townMap = AWGameData.INSTANCE.getPerWorldData(level, TownMap.class);
		StructureMap structures = StructureMap.get(level);
		List<CapitalPlanner.Town> ret = new ArrayList<>();
		for (StructureBB box : townMap.getTownBoxes()) {
			int x = box.getCenterX();
			int z = box.getCenterZ();
			if (x < minX || x > maxX || z < minZ || z > maxZ) {
				continue;
			}
			String name = "";
			for (StructureEntry entry : structures.getEntriesNear(level, x, z, 1, false, new ArrayList<>())) {
				if (entry.getBB().equals(box)) {
					name = entry.getName();
					break;
				}
			}
			String faction = template(name).map(TownTemplate::getTerritoryName).orElse("");
			ret.add(new CapitalPlanner.Town(x, z, faction, CapitalTable.row(name).isPresent(), false));
		}
		for (TownMap.CapitalReservation reservation : townMap.getReservations()) {
			int x = reservation.box().getCenterX();
			int z = reservation.box().getCenterZ();
			if (x >= minX && x <= maxX && z >= minZ && z <= maxZ) {
				ret.add(new CapitalPlanner.Town(x, z, reservation.faction(), false, true));
			}
		}
		ret.sort(Comparator.comparingInt(CapitalPlanner.Town::x).thenComparingInt(CapitalPlanner.Town::z).thenComparing(CapitalPlanner.Town::regionCapital)
				.thenComparing(CapitalPlanner.Town::faction));
		return ret;
	}
}
