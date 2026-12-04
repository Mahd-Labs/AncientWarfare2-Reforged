package net.shadowmage.ancientwarfare.structure.town.capital;

import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.level.levelgen.WorldgenRandom;
import net.shadowmage.ancientwarfare.structure.registry.BiomeSubstitutions;

import java.util.ArrayList;
import java.util.List;

/*
 * The region capital planner, pure logic: no world access. Every lookup comes in through Lookups.
 *
 * A region is a square of regionChunks chunks aligned to chunk 0,0. A super-region is 3 x 3 regions. For one
 * super-region the planner gives each faction one capital centre, or a state saying why there is none.
 * - Random source: WorldgenRandom.setLargeFeatureWithSalt(seed, sx, sz, SALT). All random draws are made up front in a
 *   fixed order (faction order, each faction's region order, then per region the candidate offsets and order), so they
 *   depend only on the seed and the super-region.
 * - Candidates per region: an 8 x 8 grid over the window (the middle of the region, centres at least 720 blocks, half
 *   the capital gap rounded up, from every region edge), each moved by up to 4 chunks and kept in the window. A centre
 *   is the middle of its chunk. A gap too large for the region leaves no window: no candidates, every faction failed.
 * - Tiers: home (the walled template's biomes), near (the faction's kind rows), any (land outside the exclusions).
 *   A biome of a lower tier also counts in a higher one. Each faction walks its regions once per tier, up to maxTier,
 *   and takes the first candidate that passes all checks.
 * - Checks, in this order: 1 window, 2 biome at the centre and the four corners of the minSize square, 5 the square
 *   (with the margin) overlaps no capital planned before it in this plan, 6 town gap: capitalGap to every capital
 *   planned in this plan and every region capital or reservation the lookup gives, the faction gap to ordinary towns
 *   (sameFactionGap for a town of the same faction, otherFactionGap for others and for no faction), measured centre to
 *   centre, refused when closer than the gap. Then the injected check 3 (anyChunkExists), and 4 and 7 (groundOk) last,
 *   so a square over existing chunks costs no ground reads.
 * - A region already given to an earlier faction is skipped. Its candidates are still read for check 2 only, so that a
 *   faction whose biome is there counts as failed, not no_biome.
 * - States: existing when a walled capital of the faction (a town the lookup marks as such) has its centre inside the
 *   super-region; planned with a centre; no_biome when check 2 passed nowhere in the nine regions; failed otherwise.
 */
public final class CapitalPlanner {
	private CapitalPlanner() {}

	public static final int SALT = 0x41574341; //"AWCA"
	public static final int REGIONS_PER_SIDE = 3;
	public static final int GRID = 8;
	public static final int MAX_OFFSET_CHUNKS = 4;
	public static final int MARGIN = 25; //the town search's margin around a town area

	public enum Tier { HOME, NEAR, ANY }

	/*
	 * saved by name (CapitalRegionsData); BUILT: a region capital that stands, its reservation kept as its record;
	 * REFUSED: its build was refused and counted, the next candidate is not planned yet (the entry keeps the refused
	 * position, the walk goes on after it); a jar without it reads it as FAILED
	 */
	public enum State { PLANNED, EXISTING, NO_BIOME, FAILED, BUILT, REFUSED }

	/* a faction's capital: its name (territory and CapitalTable faction), walled town template and minSize in chunks */
	public record Faction(String name, String town, int minSizeChunks) {
		/* half the side of the reserved square: half the minSize area plus the margin */
		public int halfSquare() {
			return minSizeChunks * 8 + MARGIN;
		}
	}

	/*
	 * a town the lookup knows: centre, faction ("" for none), walledCapital = an ordinary town whose template is the
	 * faction's walled capital, regionCapital = a region capital or a reservation
	 */
	public record Town(int x, int z, String faction, boolean walledCapital, boolean regionCapital) {}

	public record Settings(long seed, int regionChunks, Tier maxTier, int capitalGap, int sameFactionGap, int otherFactionGap) {}

	/* a candidate centre in block coordinates, with its region (0-8, x major) and its index in the region's order */
	public record Candidate(int x, int z, int region, int index) {}

	/* region and candidate are -1 unless planned; tier is null unless planned */
	public record Entry(Faction faction, State state, int x, int z, Tier tier, int region, int candidate) {
		public int minX() {
			return x - faction.halfSquare();
		}

		public int maxX() {
			return x + faction.halfSquare() - 1;
		}

		public int minZ() {
			return z - faction.halfSquare();
		}

		public int maxZ() {
			return z + faction.halfSquare() - 1;
		}
	}

	public record Plan(int sx, int sz, int regionChunks, List<Entry> entries) {
		public Entry of(String faction) {
			return entries.stream().filter(e -> e.faction().name().equals(faction)).findFirst().orElse(null);
		}
	}

	public interface Lookups {
		CapitalBiomes.BiomeView biomeAt(int x, int z);

		/* the biome is in the faction's walled template list (after the biome resolver) */
		boolean isHome(Faction faction, CapitalBiomes.BiomeView biome);

		CapitalBiomes.FactionBiomes tiersOf(Faction faction);

		BiomeSubstitutions.Row exclude();

		/* the towns whose centre lies in the box (blocks, inclusive) */
		List<Town> townsIn(int minX, int minZ, int maxX, int maxZ);

		/* checks 4 and 7: ground and roughness of the square (later job) */
		default boolean groundOk(Faction faction, int x, int z) {
			return true;
		}

		/* check 3: a chunk of the square exists already (later job) */
		default boolean anyChunkExists(int minX, int minZ, int maxX, int maxZ) {
			return false;
		}

		/*
		 * before groundOk of a candidate: prepares what groundOk reads (chunk height estimates), at least one piece per
		 * call, and stops early when stop says the time is up; true when groundOk can run without more work
		 */
		default boolean groundReady(Faction faction, int x, int z, java.util.function.BooleanSupplier stop) {
			return true;
		}
	}

	/* the super-region of a chunk coordinate */
	public static int superRegionOf(int chunk, int regionChunks) {
		return Math.floorDiv(chunk, regionChunks * REGIONS_PER_SIDE);
	}

	/* the random draws of one super-region */
	public record Draws(int[] factionOrder, int[][] regionOrder, List<List<Candidate>> candidates) {}

	public static Draws draws(Settings settings, int factionCount, int sx, int sz) {
		WorldgenRandom random = new WorldgenRandom(new LegacyRandomSource(0L));
		random.setLargeFeatureWithSalt(settings.seed(), sx, sz, SALT);
		int[] factionOrder = shuffled(random, factionCount);
		int[][] regionOrder = new int[factionCount][];
		for (int i = 0; i < factionCount; i++) {
			regionOrder[i] = shuffled(random, REGIONS_PER_SIDE * REGIONS_PER_SIDE);
		}
		List<List<Candidate>> candidates = new ArrayList<>();
		int regionBlocks = settings.regionChunks() * 16;
		int edge = windowEdge(settings);
		for (int region = 0; region < REGIONS_PER_SIDE * REGIONS_PER_SIDE; region++) {
			int rx = sx * REGIONS_PER_SIDE + region / REGIONS_PER_SIDE;
			int rz = sz * REGIONS_PER_SIDE + region % REGIONS_PER_SIDE;
			//the window's chunks: centres (chunk middle) at least edge blocks from both region edges
			int minChunk = Math.floorDiv(edge - 8 + 15, 16);
			int maxChunk = Math.floorDiv(regionBlocks - edge - 8, 16);
			int span = Math.max(1, maxChunk - minChunk + 1);
			List<Candidate> grid = new ArrayList<>();
			for (int gx = 0; gx < GRID && minChunk <= maxChunk; gx++) {
				for (int gz = 0; gz < GRID; gz++) {
					int cx = minChunk + (2 * gx + 1) * span / (2 * GRID) + random.nextInt(2 * MAX_OFFSET_CHUNKS + 1) - MAX_OFFSET_CHUNKS;
					int cz = minChunk + (2 * gz + 1) * span / (2 * GRID) + random.nextInt(2 * MAX_OFFSET_CHUNKS + 1) - MAX_OFFSET_CHUNKS;
					cx = Math.clamp(cx, minChunk, maxChunk);
					cz = Math.clamp(cz, minChunk, maxChunk);
					grid.add(new Candidate(rx * regionBlocks + cx * 16 + 8, rz * regionBlocks + cz * 16 + 8, region, -1));
				}
			}
			int[] order = shuffled(random, grid.size());
			List<Candidate> ordered = new ArrayList<>();
			for (int i = 0; i < order.length; i++) {
				Candidate c = grid.get(order[i]);
				ordered.add(new Candidate(c.x(), c.z(), region, i));
			}
			candidates.add(ordered);
		}
		return new Draws(factionOrder, regionOrder, candidates);
	}

	private static int[] shuffled(WorldgenRandom random, int n) {
		int[] ret = new int[n];
		for (int i = 0; i < n; i++) {
			ret[i] = i;
		}
		for (int i = n - 1; i > 0; i--) {
			int j = random.nextInt(i + 1);
			int t = ret[i];
			ret[i] = ret[j];
			ret[j] = t;
		}
		return ret;
	}

	/* the candidates of one faction (by its index in factions) in the order it walks them in one tier pass */
	public static List<Candidate> walkOrder(Draws draws, int factionIndex) {
		List<Candidate> ret = new ArrayList<>();
		for (int region : draws.regionOrder()[factionIndex]) {
			ret.addAll(draws.candidates().get(region));
		}
		return ret;
	}

	public static Plan plan(Settings settings, List<Faction> factions, int sx, int sz, Lookups lookups) {
		Run run = new Run(settings, factions, sx, sz, lookups);
		run.step(() -> false);
		return run.plan();
	}

	/*
	 * one plan, made in steps (world generation spreads it over ticks): step evaluates candidates in the same order and
	 * with the same checks as one pass would, until the plan is done or stop says the time is up (checked before each
	 * candidate after the first, and between chunk height estimates). The result does not depend on where it stopped.
	 */
	public static final class Run {
		private final Settings settings;
		private final List<Faction> factions;
		private final int sx;
		private final int sz;
		private final Lookups lookups;
		private final Draws draws;
		private final List<Town> towns;
		private final Entry[] result;
		private final boolean[] regionTaken = new boolean[REGIONS_PER_SIDE * REGIONS_PER_SIDE];
		private final List<Entry> planned = new ArrayList<>();
		//position: the faction (index in the faction order), tier, region (index in its order), candidate
		private int factionStep;
		private int tier;
		private int regionStep;
		private int candidateStep;
		private boolean biomeSeen;
		private Entry found;
		private int candidatesRead;

		public Run(Settings settings, List<Faction> factions, int sx, int sz, Lookups lookups) {
			this.settings = settings;
			this.factions = factions;
			this.sx = sx;
			this.sz = sz;
			this.lookups = lookups;
			draws = draws(settings, factions.size(), sx, sz);
			int regionBlocks = settings.regionChunks() * 16;
			int superMinX = sx * REGIONS_PER_SIDE * regionBlocks;
			int superMinZ = sz * REGIONS_PER_SIDE * regionBlocks;
			int superMaxX = superMinX + REGIONS_PER_SIDE * regionBlocks - 1;
			int superMaxZ = superMinZ + REGIONS_PER_SIDE * regionBlocks - 1;
			int reach = Math.max(settings.capitalGap(), Math.max(settings.sameFactionGap(), settings.otherFactionGap()));
			towns = lookups.townsIn(superMinX - reach, superMinZ - reach, superMaxX + reach, superMaxZ + reach);
			result = new Entry[factions.size()];
			for (int fi = 0; fi < factions.size(); fi++) {
				Faction faction = factions.get(fi);
				for (Town town : towns) {
					if (town.walledCapital() && !town.regionCapital() && town.faction().equals(faction.name())
							&& town.x() >= superMinX && town.x() <= superMaxX && town.z() >= superMinZ && town.z() <= superMaxZ) {
						result[fi] = new Entry(faction, State.EXISTING, town.x(), town.z(), null, -1, -1);
						break;
					}
				}
			}
		}

		/*
		 * a retry of one faction after its build was refused (section 7): the other factions keep their entries (planned
		 * and built ones count as planned squares and take their regions), and the faction's walk starts after the failed
		 * candidate, in the same seeded order, with every check again. Its result is FAILED (never NO_BIOME) when nothing
		 * after it passes.
		 */
		public static Run retry(Settings settings, List<Faction> factions, Plan plan, String faction, Lookups lookups) {
			Run run = new Run(settings, factions, plan.sx(), plan.sz(), lookups);
			int target = -1;
			for (int fi = 0; fi < factions.size(); fi++) {
				Entry e = plan.of(factions.get(fi).name());
				if (factions.get(fi).name().equals(faction)) {
					target = fi;
					run.result[fi] = null;
					if (e != null && e.tier() != null && e.region() >= 0) {
						run.retryFrom(fi, e);
					}
					continue;
				}
				if (e == null) {
					continue;
				}
				run.result[fi] = e;
				if ((e.state() == State.PLANNED || e.state() == State.BUILT) && e.region() >= 0) {
					run.planned.add(e);
					run.regionTaken[e.region()] = true;
				}
			}
			if (target < 0) {
				throw new IllegalArgumentException("no faction " + faction);
			}
			return run;
		}

		private int retryFaction = -1;
		private int retryTier;
		private int retryRegionStep;
		private int retryCandidateStep;

		private void retryFrom(int fi, Entry failed) {
			retryFaction = fi;
			retryTier = failed.tier().ordinal();
			int[] regions = draws.regionOrder()[fi];
			for (int i = 0; i < regions.length; i++) {
				if (regions[i] == failed.region()) {
					retryRegionStep = i;
				}
			}
			retryCandidateStep = failed.candidate() + 1;
		}

		/* candidates evaluated so far (diagnostics) */
		public int candidatesRead() {
			return candidatesRead;
		}

		public boolean done() {
			return factionStep >= draws.factionOrder().length;
		}

		/* the plan; only when done */
		public Plan plan() {
			return new Plan(sx, sz, settings.regionChunks(), List.of(result));
		}

		/* true when the plan is done */
		public boolean step(java.util.function.BooleanSupplier stop) {
			boolean progressed = false;
			while (!done()) {
				int fi = draws.factionOrder()[factionStep];
				if (result[fi] != null) {
					nextFaction();
					continue;
				}
				if (fi == retryFaction) {
					retryFaction = -1;
					tier = retryTier;
					regionStep = retryRegionStep;
					candidateStep = retryCandidateStep;
					biomeSeen = true; //the failed candidate's biome fitted
				}
				if (found != null || tier > settings.maxTier().ordinal() || tier >= Tier.values().length) {
					finishFaction(fi);
					continue;
				}
				int[] regions = draws.regionOrder()[fi];
				if (regionStep >= regions.length) {
					tier++;
					regionStep = 0;
					candidateStep = 0;
					continue;
				}
				int region = regions[regionStep];
				List<Candidate> candidates = draws.candidates().get(region);
				if (candidateStep >= candidates.size()) {
					regionStep++;
					candidateStep = 0;
					continue;
				}
				if (progressed && stop.getAsBoolean()) {
					return false;
				}
				progressed = true;
				Faction faction = factions.get(fi);
				Tier t = Tier.values()[tier];
				Candidate c = candidates.get(candidateStep);
				if (!inWindow(settings, faction, c)) {
					candidateStep++;
					continue;
				}
				candidatesRead++;
				if (regionTaken[region]) {
					if (biomeSeen) {
						regionStep++;
						candidateStep = 0;
						continue;
					}
					biomeSeen = biomeFits(lookups, faction, t, c);
					candidateStep++;
					continue;
				}
				if (!biomeFits(lookups, faction, t, c)) {
					candidateStep++;
					continue;
				}
				biomeSeen = true;
				if (overlapsPlanned(faction, c, planned) || tooClose(settings, faction, c, planned, towns)) {
					candidateStep++;
					continue;
				}
				Entry square = new Entry(faction, State.PLANNED, c.x(), c.z(), t, region, c.index());
				//existence before the ground: a square over saved or loaded chunks costs no chunk height estimates
				if (lookups.anyChunkExists(square.minX(), square.minZ(), square.maxX(), square.maxZ())) {
					candidateStep++;
					continue;
				}
				if (!lookups.groundReady(faction, c.x(), c.z(), stop)) {
					return false; //the same candidate again next step, its estimates kept (existence is checked again then)
				}
				if (!lookups.groundOk(faction, c.x(), c.z())) {
					candidateStep++;
					continue;
				}
				found = square;
			}
			return true;
		}

		private void finishFaction(int fi) {
			if (found != null) {
				regionTaken[found.region()] = true;
				planned.add(found);
				result[fi] = found;
			} else {
				boolean noWindow = draws.candidates().stream().allMatch(List::isEmpty);
				result[fi] = new Entry(factions.get(fi), biomeSeen || noWindow ? State.FAILED : State.NO_BIOME, 0, 0, null, -1, -1);
			}
			nextFaction();
		}

		private void nextFaction() {
			factionStep++;
			tier = 0;
			regionStep = 0;
			candidateStep = 0;
			biomeSeen = false;
			found = null;
		}
	}

	/* check 1: the square lies in its region and the centre keeps half the capital gap from every region edge */
	static boolean inWindow(Settings settings, Faction faction, Candidate c) {
		int regionBlocks = settings.regionChunks() * 16;
		int lx = Math.floorMod(c.x(), regionBlocks);
		int lz = Math.floorMod(c.z(), regionBlocks);
		int edge = Math.max(windowEdge(settings), faction.halfSquare());
		return lx >= edge && lz >= edge && regionBlocks - lx >= edge && regionBlocks - lz >= edge;
	}

	/* half the capital gap, rounded up: two centres each this far from a shared region edge are at least the gap apart */
	static int windowEdge(Settings settings) {
		return (settings.capitalGap() + 1) / 2;
	}

	/* check 2: the centre and the four corners of the minSize square have a biome of the tier (or a lower tier) */
	static boolean biomeFits(Lookups lookups, Faction faction, Tier tier, Candidate c) {
		int half = faction.minSizeChunks() * 8;
		int[][] points = {{c.x(), c.z()}, {c.x() - half, c.z() - half}, {c.x() + half - 1, c.z() - half}, {c.x() - half, c.z() + half - 1}, {c.x() + half - 1, c.z() + half - 1}};
		for (int[] p : points) {
			if (!tierFits(lookups, faction, tier, lookups.biomeAt(p[0], p[1]))) {
				return false;
			}
		}
		return true;
	}

	static boolean tierFits(Lookups lookups, Faction faction, Tier tier, CapitalBiomes.BiomeView biome) {
		if (lookups.isHome(faction, biome)) {
			return true;
		}
		if (tier == Tier.HOME || CapitalBiomes.excluded(lookups.exclude(), biome)) {
			return false;
		}
		CapitalBiomes.FactionBiomes tiers = lookups.tiersOf(faction);
		if (tiers == null) {
			return false;
		}
		if (tiers.near().stream().anyMatch(row -> CapitalBiomes.matches(row, biome))) {
			return true;
		}
		return tier == Tier.ANY && tiers.any();
	}

	/* check 5 */
	static boolean overlapsPlanned(Faction faction, Candidate c, List<Entry> planned) {
		int h = faction.halfSquare();
		for (Entry e : planned) {
			if (c.x() - h <= e.maxX() && c.x() + h - 1 >= e.minX() && c.z() - h <= e.maxZ() && c.z() + h - 1 >= e.minZ()) {
				return true;
			}
		}
		return false;
	}

	/* check 6 */
	static boolean tooClose(Settings settings, Faction faction, Candidate c, List<Entry> planned, List<Town> towns) {
		for (Entry e : planned) {
			if (distance(c.x(), c.z(), e.x(), e.z()) < settings.capitalGap()) {
				return true;
			}
		}
		for (Town town : towns) {
			int gap = town.regionCapital() ? settings.capitalGap() : town.faction().equals(faction.name()) ? settings.sameFactionGap() : settings.otherFactionGap();
			if (distance(c.x(), c.z(), town.x(), town.z()) < gap) {
				return true;
			}
		}
		return false;
	}

	private static double distance(int x1, int z1, int x2, int z2) {
		long dx = x1 - x2;
		long dz = z1 - z2;
		return Math.sqrt(dx * dx + dz * dz);
	}
}
