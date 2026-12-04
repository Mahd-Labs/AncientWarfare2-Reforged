package net.shadowmage.ancientwarfare.structure.gametest;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.structure.registry.BiomeSubstitutions;
import net.shadowmage.ancientwarfare.structure.town.capital.CapitalBiomes;
import net.shadowmage.ancientwarfare.structure.town.capital.CapitalPlanner;
import net.shadowmage.ancientwarfare.structure.town.capital.CapitalPlanner.Entry;
import net.shadowmage.ancientwarfare.structure.town.capital.CapitalPlanner.Faction;
import net.shadowmage.ancientwarfare.structure.town.capital.CapitalPlanner.Plan;
import net.shadowmage.ancientwarfare.structure.town.capital.CapitalPlanner.Settings;
import net.shadowmage.ancientwarfare.structure.town.capital.CapitalPlanner.State;
import net.shadowmage.ancientwarfare.structure.town.capital.CapitalPlanner.Tier;
import net.shadowmage.ancientwarfare.structure.town.capital.CapitalPlanner.Town;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiFunction;

/*
 * Guaranteed capitals G2: the planner as pure logic. Every lookup is a function given by the test, so no world is
 * read. The near and any tiers and the exclusions come from the built-in capital_biomes section.
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class CapitalPlannerGameTests {
	private static final String TEMPLATE = "core_empty";
	private static final List<Faction> FACTIONS = List.of(
			new Faction("empire", "EmpireWalledCity", 14),
			new Faction("norska", "NorskaWalledTown", 12),
			new Faction("nogg", "NoggWalledTown", 10),
			new Faction("sarkonid", "SarkonidWalledTown", 10),
			new Faction("undead", "UndeadWalledGraveyard", 6));
	private static final int REGION = 128 * 16;

	private static final CapitalBiomes.BiomeView ALL = new CapitalBiomes.BiomeView("test:all", Set.of());
	private static final CapitalBiomes.BiomeView NONE = new CapitalBiomes.BiomeView("test:none", Set.of());
	private static final CapitalBiomes.BiomeView COLD_TAIGA = new CapitalBiomes.BiomeView("minecraft:taiga", Set.of("c:is_taiga", "c:is_cold/overworld"));
	private static final CapitalBiomes.BiomeView SNOWY_PLAINS = new CapitalBiomes.BiomeView("minecraft:snowy_plains", Set.of("c:is_snowy", "c:is_plains"));
	private static final CapitalBiomes.BiomeView PLAINS = new CapitalBiomes.BiomeView("minecraft:plains", Set.of("c:is_plains"));

	private static void check(GameTestHelper helper, boolean condition, String message) {
		if (!condition) {
			helper.fail(message);
		}
	}

	private static Settings settings(long seed, Tier maxTier) {
		return new Settings(seed, 128, maxTier, 1440, 400, 800);
	}

	/* lookups: the biome function, the home ids per faction, the towns; tiers and exclusions from the built-in data */
	private static CapitalPlanner.Lookups lookups(BiFunction<Integer, Integer, CapitalBiomes.BiomeView> biome, Map<String, Set<String>> home, List<Town> towns) {
		return new CapitalPlanner.Lookups() {
			@Override
			public CapitalBiomes.BiomeView biomeAt(int x, int z) {
				return biome.apply(x, z);
			}

			@Override
			public boolean isHome(Faction faction, CapitalBiomes.BiomeView view) {
				return home.getOrDefault(faction.name(), Set.of()).contains(view.id());
			}

			@Override
			public CapitalBiomes.FactionBiomes tiersOf(Faction faction) {
				return CapitalBiomes.factions().get(faction.name());
			}

			@Override
			public BiomeSubstitutions.Row exclude() {
				return CapitalBiomes.exclude();
			}

			@Override
			public List<Town> townsIn(int minX, int minZ, int maxX, int maxZ) {
				return towns.stream().filter(t -> t.x() >= minX && t.x() <= maxX && t.z() >= minZ && t.z() <= maxZ).toList();
			}
		};
	}

	private static final Map<String, Set<String>> ALL_HOME = Map.of("empire", Set.of("test:all"), "norska", Set.of("test:all"), "nogg", Set.of("test:all"),
			"sarkonid", Set.of("test:all"), "undead", Set.of("test:all"));
	/* the home ids of the walled templates that matter here */
	private static final Map<String, Set<String>> REAL_HOME = Map.of("norska", Set.of("minecraft:snowy_plains", "minecraft:snowy_taiga"), "sarkonid", Set.of("minecraft:desert"),
			"empire", Set.of("minecraft:forest"), "nogg", Set.of("minecraft:birch_forest"), "undead", Set.of("minecraft:swamp"));

	private static void dataLoaded(GameTestHelper helper) {
		check(helper, CapitalBiomes.factions().keySet().containsAll(List.of("empire", "norska", "nogg", "sarkonid", "undead")), "the capital_biomes section is not loaded: " + CapitalBiomes.factions().keySet());
	}

	private static boolean inWindow(Entry e) {
		int lx = Math.floorMod(e.x(), REGION);
		int lz = Math.floorMod(e.z(), REGION);
		return lx >= 720 && lx <= REGION - 720 && lz >= 720 && lz <= REGION - 720;
	}

	/* 1: the same seed and super-region give the same plan twice, another seed other positions */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "capital_planner")
	public static void sameSeedGivesTheSamePlan(GameTestHelper helper) {
		CapitalPlanner.Lookups l = lookups((x, z) -> ALL, ALL_HOME, List.of());
		Plan a = CapitalPlanner.plan(settings(7, Tier.ANY), FACTIONS, 2, -3, l);
		Plan b = CapitalPlanner.plan(settings(7, Tier.ANY), FACTIONS, 2, -3, l);
		Plan c = CapitalPlanner.plan(settings(8, Tier.ANY), FACTIONS, 2, -3, l);
		check(helper, a.equals(b), "two plans of seed 7 differ: " + a + " / " + b);
		boolean differs = false;
		for (Faction f : FACTIONS) {
			differs |= a.of(f.name()).x() != c.of(f.name()).x() || a.of(f.name()).z() != c.of(f.name()).z();
		}
		check(helper, differs, "seed 8 gives the same positions as seed 7");
		helper.succeed();
	}

	/* 2: every faction's biome everywhere: five factions in five regions, each centre in its window */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "capital_planner")
	public static void fiveFactionsTakeFiveRegions(GameTestHelper helper) {
		Plan plan = CapitalPlanner.plan(settings(7, Tier.ANY), FACTIONS, 0, 0, lookups((x, z) -> ALL, ALL_HOME, List.of()));
		Set<Integer> regions = new java.util.HashSet<>();
		for (Entry e : plan.entries()) {
			check(helper, e.state() == State.PLANNED && e.tier() == Tier.HOME, e.faction().name() + " is " + e.state() + " " + e.tier());
			check(helper, inWindow(e), e.faction().name() + " at " + e.x() + " " + e.z() + " is outside its window");
			check(helper, Math.floorDiv(e.x(), REGION) * 3 + Math.floorDiv(e.z(), REGION) == e.region(), e.faction().name() + " is not in its region " + e.region());
			regions.add(e.region());
		}
		check(helper, regions.size() == 5, "the five factions share regions: " + regions);
		helper.succeed();
	}

	/* 3 (home tier only, as rev 2): one faction's biome nowhere: that faction is no_biome, the other four are planned */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "capital_planner")
	public static void missingBiomeIsNoBiome(GameTestHelper helper) {
		Map<String, Set<String>> home = new java.util.HashMap<>(ALL_HOME);
		home.put("norska", Set.of("minecraft:snowy_plains"));
		Plan plan = CapitalPlanner.plan(settings(7, Tier.HOME), FACTIONS, 0, 0, lookups((x, z) -> ALL, home, List.of()));
		for (Entry e : plan.entries()) {
			State expected = e.faction().name().equals("norska") ? State.NO_BIOME : State.PLANNED;
			check(helper, e.state() == expected, e.faction().name() + " is " + e.state() + ", expected " + expected);
		}
		helper.succeed();
	}

	/* 4: all planned centres of a super-region and its eight neighbours are at least 1440 apart */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "capital_planner")
	public static void neighbourPlansKeepTheGap(GameTestHelper helper) {
		CapitalPlanner.Lookups l = lookups((x, z) -> ALL, ALL_HOME, List.of());
		List<Entry> all = new ArrayList<>();
		for (int sx = -1; sx <= 1; sx++) {
			for (int sz = -1; sz <= 1; sz++) {
				all.addAll(CapitalPlanner.plan(settings(7, Tier.ANY), FACTIONS, sx, sz, l).entries());
			}
		}
		check(helper, all.size() == 45 && all.stream().allMatch(e -> e.state() == State.PLANNED), "not every faction is planned in the 3 x 3 super-regions");
		for (int i = 0; i < all.size(); i++) {
			for (int j = i + 1; j < all.size(); j++) {
				Entry a = all.get(i);
				Entry b = all.get(j);
				double d = Math.hypot(a.x() - b.x(), a.z() - b.z());
				check(helper, d >= 1440, a.faction().name() + " at " + a.x() + " " + a.z() + " and " + b.faction().name() + " at " + b.x() + " " + b.z() + " are " + (int) d + " apart");
			}
		}
		helper.succeed();
	}

	/* 5: an ordinary walled Norska capital inside the super-region: Norska is existing and gets no plan */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "capital_planner")
	public static void existingWalledCapitalCounts(GameTestHelper helper) {
		Town norska = new Town(REGION * 2 + 300, REGION + 1000, "norska", true, false);
		Plan plan = CapitalPlanner.plan(settings(7, Tier.ANY), FACTIONS, 0, 0, lookups((x, z) -> ALL, ALL_HOME, List.of(norska)));
		Entry e = plan.of("norska");
		check(helper, e.state() == State.EXISTING && e.x() == norska.x() && e.z() == norska.z(), "Norska is " + e);
		check(helper, plan.entries().stream().filter(x -> x.state() == State.PLANNED).count() == 4, "not four factions planned: " + plan.entries());
		helper.succeed();
	}

	/* 14: only taiga with c:is_cold/overworld in all nine regions: Norska is planned in the near tier */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "capital_planner")
	public static void coldTaigaIsNearForNorska(GameTestHelper helper) {
		dataLoaded(helper);
		Entry e = CapitalPlanner.plan(settings(7, Tier.ANY), FACTIONS, 0, 0, lookups((x, z) -> COLD_TAIGA, REAL_HOME, List.of())).of("norska");
		check(helper, e.state() == State.PLANNED && e.tier() == Tier.NEAR, "Norska in cold taiga is " + e.state() + " " + e.tier());
		helper.succeed();
	}

	/* 15: only plains everywhere: Sarkonid is planned in the any tier */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "capital_planner")
	public static void plainsIsAnyForSarkonid(GameTestHelper helper) {
		dataLoaded(helper);
		Entry e = CapitalPlanner.plan(settings(7, Tier.ANY), FACTIONS, 0, 0, lookups((x, z) -> PLAINS, REAL_HOME, List.of())).of("sarkonid");
		check(helper, e.state() == State.PLANNED && e.tier() == Tier.ANY, "Sarkonid in plains is " + e.state() + " " + e.tier());
		helper.succeed();
	}

	/* 16: only ocean, river and peak biomes: every faction is no_biome in the any tier */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "capital_planner")
	public static void oceanRiverAndPeaksAreExcluded(GameTestHelper helper) {
		dataLoaded(helper);
		CapitalBiomes.BiomeView[] kinds = {
				new CapitalBiomes.BiomeView("minecraft:ocean", Set.of("c:is_ocean")),
				new CapitalBiomes.BiomeView("minecraft:river", Set.of("c:is_river")),
				new CapitalBiomes.BiomeView("minecraft:jagged_peaks", Set.of("c:is_mountain/peak", "c:is_snowy", "c:is_cold/overworld"))};
		Plan plan = CapitalPlanner.plan(settings(7, Tier.ANY), FACTIONS, 0, 0, lookups((x, z) -> kinds[Math.floorMod(x / 64 + z / 64, 3)], REAL_HOME, List.of()));
		for (Entry e : plan.entries()) {
			check(helper, e.state() == State.NO_BIOME, e.faction().name() + " is " + e.state() + " " + e.tier());
		}
		helper.succeed();
	}

	/* 17: a home-tier candidate late in Norska's walk wins over near-tier candidates early in it */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "capital_planner")
	public static void homeTierWinsOverAnEarlierNearOne(GameTestHelper helper) {
		dataLoaded(helper);
		Settings s = settings(7, Tier.NEAR);
		List<CapitalPlanner.Candidate> walk = CapitalPlanner.walkOrder(CapitalPlanner.draws(s, FACTIONS.size(), 0, 0), 1);
		CapitalPlanner.Candidate late = walk.get(walk.size() - 1);
		Plan plan = CapitalPlanner.plan(s, FACTIONS, 0, 0, lookups((x, z) -> Math.abs(x - late.x()) <= 100 && Math.abs(z - late.z()) <= 100 ? SNOWY_PLAINS : COLD_TAIGA, REAL_HOME, List.of()));
		Entry e = plan.of("norska");
		check(helper, e.state() == State.PLANNED && e.tier() == Tier.HOME, "Norska is " + e.state() + " " + e.tier() + ", expected home");
		check(helper, e.x() == late.x() && e.z() == late.z(), "Norska is at " + e.x() + " " + e.z() + ", the home candidate is " + late);
		helper.succeed();
	}

	/* 23: every faction's biome only in the middle region: the first faction to reach it is planned there, the other four failed */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "capital_planner")
	public static void oneRegionHoldsOneCapital(GameTestHelper helper) {
		Plan plan = CapitalPlanner.plan(settings(7, Tier.HOME), FACTIONS, 0, 0,
				lookups((x, z) -> Math.floorDiv(x, REGION) == 1 && Math.floorDiv(z, REGION) == 1 ? ALL : NONE, ALL_HOME, List.of()));
		long planned = plan.entries().stream().filter(e -> e.state() == State.PLANNED).count();
		long failed = plan.entries().stream().filter(e -> e.state() == State.FAILED).count();
		check(helper, planned == 1 && failed == 4, "planned " + planned + ", failed " + failed + ": " + plan.entries());
		check(helper, plan.entries().stream().filter(e -> e.state() == State.PLANNED).allMatch(e -> e.region() == 4), "the capital is not in the middle region");
		helper.succeed();
	}

	/* 30: an ordinary Empire town 600 from Nogg's first candidate refuses it, an ordinary Nogg town 600 away does not */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "capital_planner")
	public static void factionGapToOrdinaryTowns(GameTestHelper helper) {
		Map<String, Set<String>> home = Map.of("nogg", Set.of("test:all"));
		Settings s = settings(7, Tier.HOME);
		Entry free = CapitalPlanner.plan(s, FACTIONS, 0, 0, lookups((x, z) -> ALL, home, List.of())).of("nogg");
		check(helper, free.state() == State.PLANNED, "Nogg is not planned without towns: " + free);
		Entry besideEmpire = CapitalPlanner.plan(s, FACTIONS, 0, 0, lookups((x, z) -> ALL, home, List.of(new Town(free.x() + 600, free.z(), "empire", false, false)))).of("nogg");
		Entry besideNogg = CapitalPlanner.plan(s, FACTIONS, 0, 0, lookups((x, z) -> ALL, home, List.of(new Town(free.x() + 600, free.z(), "nogg", false, false)))).of("nogg");
		check(helper, besideEmpire.state() == State.PLANNED && (besideEmpire.x() != free.x() || besideEmpire.z() != free.z()), "an Empire town 600 away did not refuse the candidate: " + besideEmpire);
		check(helper, Math.hypot(besideEmpire.x() - free.x() - 600, besideEmpire.z() - free.z()) >= 800, "the new centre is closer than 800 to the Empire town");
		check(helper, besideNogg.x() == free.x() && besideNogg.z() == free.z(), "a Nogg town 600 away refused the candidate: " + besideNogg);
		helper.succeed();
	}

	/* an odd capital gap (1457): every candidate keeps half the gap rounded up (729) from its region edges, so two capitals in neighbouring regions are never gap - 1 apart */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "capital_planner")
	public static void oddGapRoundsTheWindowUp(GameTestHelper helper) {
		Settings s = new Settings(7, 128, Tier.ANY, 1457, 400, 800);
		CapitalPlanner.Draws draws = CapitalPlanner.draws(s, FACTIONS.size(), 0, 0);
		int edge = 729;
		for (List<CapitalPlanner.Candidate> region : draws.candidates()) {
			for (CapitalPlanner.Candidate c : region) {
				int lx = Math.floorMod(c.x(), REGION);
				int lz = Math.floorMod(c.z(), REGION);
				check(helper, lx >= edge && lz >= edge && REGION - lx >= edge && REGION - lz >= edge, "candidate " + c.x() + " " + c.z() + " is " + Math.min(Math.min(lx, lz), Math.min(REGION - lx, REGION - lz)) + " from its region edge, under " + edge);
			}
		}
		helper.succeed();
	}

	/* a capital gap too large for the region (2100 at 128 chunks): no window, no exception, every faction failed */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "capital_planner")
	public static void gapLargerThanTheRegionFailsEveryFaction(GameTestHelper helper) {
		Plan plan;
		try {
			plan = CapitalPlanner.plan(new Settings(7, 128, Tier.ANY, 2100, 400, 800), FACTIONS, 0, 0, lookups((x, z) -> ALL, ALL_HOME, List.of()));
		}
		catch (RuntimeException e) {
			helper.fail("planning with a gap of 2100 threw " + e);
			return;
		}
		for (Entry e : plan.entries()) {
			check(helper, e.state() == State.FAILED, e.faction().name() + " is " + e.state());
		}
		helper.succeed();
	}
}
