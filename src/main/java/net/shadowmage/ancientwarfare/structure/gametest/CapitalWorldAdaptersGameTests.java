package net.shadowmage.ancientwarfare.structure.gametest;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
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
import net.shadowmage.ancientwarfare.structure.town.capital.CapitalPlanner.Tier;
import net.shadowmage.ancientwarfare.structure.town.capital.CapitalRegionsData;
import net.shadowmage.ancientwarfare.structure.town.capital.CapitalWorld;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/*
 * Guaranteed capitals G3: the world adapters of the planner. The roughness check over chunk heights, the region file
 * existence check over a test folder of region files, and the saved plans file (its region size and a plan through a
 * save and reload).
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class CapitalWorldAdaptersGameTests {
	private static final String TEMPLATE = "core_empty";
	private static final Faction NOGG = new Faction("nogg", "NoggWalledTown", 10);
	private static final List<Faction> FACTIONS = List.of(
			new Faction("empire", "EmpireWalledCity", 14),
			new Faction("norska", "NorskaWalledTown", 12),
			NOGG,
			new Faction("sarkonid", "SarkonidWalledTown", 10),
			new Faction("undead", "UndeadWalledGraveyard", 6));
	private static final CapitalBiomes.BiomeView ALL = new CapitalBiomes.BiomeView("test:all", Set.of());

	private static void check(GameTestHelper helper, boolean condition, String message) {
		if (!condition) {
			helper.fail(message);
		}
	}

	/* only Nogg has a biome (everywhere); existence from the given region folder */
	private static CapitalPlanner.Lookups noggOnly(Path regionFolder) {
		java.util.Map<Long, int[]> headers = new HashMap<>();
		return new CapitalPlanner.Lookups() {
			@Override
			public CapitalBiomes.BiomeView biomeAt(int x, int z) {
				return ALL;
			}

			@Override
			public boolean isHome(Faction faction, CapitalBiomes.BiomeView biome) {
				return faction.name().equals("nogg");
			}

			@Override
			public CapitalBiomes.FactionBiomes tiersOf(Faction faction) {
				return null;
			}

			@Override
			public BiomeSubstitutions.Row exclude() {
				return CapitalBiomes.exclude();
			}

			@Override
			public List<CapitalPlanner.Town> townsIn(int minX, int minZ, int maxX, int maxZ) {
				return List.of();
			}

			@Override
			public boolean anyChunkExists(int minX, int minZ, int maxX, int maxZ) {
				return regionFolder != null && CapitalWorld.anyChunkSaved(regionFolder, Math.floorDiv(minX, 16), Math.floorDiv(minZ, 16), Math.floorDiv(maxX, 16), Math.floorDiv(maxZ, 16), headers);
			}
		};
	}

	private static Settings settings() {
		return new Settings(7, 128, Tier.HOME, 1440, 400, 800);
	}

	/* 25: a Nogg square with 30 % of its chunks more than 28 above the centre's ground band start is refused, with 20 % it passes */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "capital_world")
	public static void roughSquareIsRefused(GameTestHelper helper) {
		int x = 1000 * 16 + 8;
		int z = 900 * 16 + 8;
		int[] sq = CapitalWorld.areaChunks(NOGG, x, z);
		int total = (sq[2] - sq[0] + 1) * (sq[3] - sq[1] + 1);
		int centreCx = Math.floorDiv(x, 16);
		int centreCz = Math.floorDiv(z, 16);
		int h = 70;
		for (int[] share : new int[][] {{30, 0}, {20, 1}}) {
			int high = total * share[0] / 100;
			Set<Long> raised = new java.util.HashSet<>();
			for (int cx = sq[0]; cx <= sq[2] && raised.size() < high; cx++) {
				for (int cz = sq[1]; cz <= sq[3] && raised.size() < high; cz++) {
					if (cx != centreCx || cz != centreCz) {
						raised.add(((long) cx << 32) | (cz & 0xFFFFFFFFL));
					}
				}
			}
			boolean ok = CapitalWorld.groundOk(NOGG, x, z, (cx, cz) -> raised.contains(((long) cx << 32) | (cz & 0xFFFFFFFFL)) ? h + 29 : h, 12, 0.25f);
			check(helper, ok == (share[1] == 1), share[0] + " % of " + total + " chunks 29 above the centre: ground check " + (ok ? "passed" : "refused"));
		}
		check(helper, !CapitalWorld.groundOk(NOGG, x, z, (cx, cz) -> cx == centreCx && cz == centreCz ? CapitalWorld.ROUGH : h, 12, 0.25f), "a centre chunk under deep water passed");
		helper.succeed();
	}

	/* a region file with only its offset table, the given chunks marked saved */
	private static void writeRegionFile(Path folder, int rx, int rz, int[][] chunks) throws IOException {
		ByteBuffer table = ByteBuffer.allocate(8192);
		for (int[] c : chunks) {
			table.putInt(4 * ((c[0] & 31) + (c[1] & 31) * 32), (2 << 8) | 1);
		}
		Files.write(folder.resolve("r." + rx + "." + rz + ".mca"), table.array());
	}

	private static Set<String> files(Path folder) throws IOException {
		try (Stream<Path> s = Files.list(folder)) {
			return s.map(p -> p.getFileName().toString()).collect(Collectors.toSet());
		}
	}

	/* 26: Nogg's free pick has one saved chunk under its square in an existing region file: the pick is skipped, and the check creates no file */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "capital_world")
	public static void squareOverASavedChunkIsSkipped(GameTestHelper helper) throws IOException {
		Path folder = Files.createTempDirectory("aw_capital_regions");
		try {
			Entry free = CapitalPlanner.plan(settings(), FACTIONS, 0, 0, noggOnly(folder)).of("nogg");
			check(helper, free.state() == CapitalPlanner.State.PLANNED, "Nogg is not planned in an empty folder: " + free);
			int cx = Math.floorDiv(free.x(), 16);
			int cz = Math.floorDiv(free.z(), 16);
			writeRegionFile(folder, Math.floorDiv(cx, 32), Math.floorDiv(cz, 32), new int[][] {{cx, cz}});
			Set<String> before = files(folder);
			int[] sq = CapitalWorld.squareChunks(NOGG, free.x(), free.z());
			check(helper, CapitalWorld.anyChunkSaved(folder, sq[0], sq[1], sq[2], sq[3], new HashMap<>()), "the saved chunk under the square was not found");
			check(helper, !CapitalWorld.anyChunkSaved(folder, cx + 40, cz + 40, cx + 45, cz + 45, new HashMap<>()), "chunks with no region file counted as saved");
			Entry moved = CapitalPlanner.plan(settings(), FACTIONS, 0, 0, noggOnly(folder)).of("nogg");
			check(helper, moved.state() == CapitalPlanner.State.PLANNED && (moved.x() != free.x() || moved.z() != free.z()), "the square over the saved chunk was not skipped: " + moved);
			check(helper, files(folder).equals(before), "the check changed the region folder: " + before + " -> " + files(folder));
			helper.succeed();
		}
		finally {
			try (Stream<Path> s = Files.list(folder)) {
				for (Path p : s.toList()) {
					Files.deleteIfExists(p);
				}
			}
			Files.deleteIfExists(folder);
		}
	}

	private static CapitalRegionsData reload(CapitalRegionsData data) throws IOException {
		ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		NbtIo.write(data.writeToNBT(new CompoundTag()), new DataOutputStream(bytes));
		CompoundTag tag = NbtIo.read(new DataInputStream(new ByteArrayInputStream(bytes.toByteArray())), NbtAccounter.unlimitedHeap());
		CapitalRegionsData ret = new CapitalRegionsData(CapitalRegionsData.NAME);
		ret.readFromNBT(tag);
		return ret;
	}

	/* 27: the first region size a world uses is kept: a later configured size is ignored, through a reload too, and the log line names both */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "capital_world")
	public static void savedRegionSizeWins(GameTestHelper helper) throws IOException {
		CapitalRegionsData data = new CapitalRegionsData(CapitalRegionsData.NAME);
		check(helper, data.regionChunks(128) == 128, "a new world does not take the configured size");
		check(helper, data.regionChunks(160) == 128, "a changed config size replaced the saved one");
		String line = data.sizeMessage();
		check(helper, line != null && line.contains("128") && line.contains("160"), "the log line does not name both sizes: " + line);
		CapitalRegionsData reloaded = reload(data);
		check(helper, reloaded.regionChunks(160) == 128, "after a reload the configured size replaced the saved one");
		helper.succeed();
	}

	/* 13: a plan survives a save and reload unchanged */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "capital_world")
	public static void planSurvivesSaveAndReload(GameTestHelper helper) throws IOException {
		CapitalPlanner.Lookups all = new CapitalPlanner.Lookups() {
			@Override
			public CapitalBiomes.BiomeView biomeAt(int x, int z) {
				return ALL;
			}

			@Override
			public boolean isHome(Faction faction, CapitalBiomes.BiomeView biome) {
				return biome.id().equals("test:all") && !faction.name().equals("undead");
			}

			@Override
			public CapitalBiomes.FactionBiomes tiersOf(Faction faction) {
				return null;
			}

			@Override
			public BiomeSubstitutions.Row exclude() {
				return CapitalBiomes.exclude();
			}

			@Override
			public List<CapitalPlanner.Town> townsIn(int minX, int minZ, int maxX, int maxZ) {
				return List.of(new CapitalPlanner.Town(500, 500, "norska", true, false));
			}
		};
		CapitalRegionsData data = new CapitalRegionsData(CapitalRegionsData.NAME);
		Plan a = CapitalPlanner.plan(settings(), FACTIONS, 0, 0, all);
		check(helper, a.entries().stream().map(Entry::state).collect(Collectors.toSet()).equals(Set.of(CapitalPlanner.State.PLANNED, CapitalPlanner.State.EXISTING, CapitalPlanner.State.NO_BIOME)),
				"the plan does not hold planned, existing and no_biome entries: " + a);
		data.putPlan(a);
		data.putPlan(CapitalPlanner.plan(settings(), FACTIONS, -1, 2, all));
		CapitalRegionsData reloaded = reload(data);
		check(helper, reloaded.plans().equals(data.plans()), "the plans changed through a save and reload: " + data.plans() + " / " + reloaded.plans());
		check(helper, a.equals(reloaded.plan(0, 0)), "plan 0 0 changed: " + reloaded.plan(0, 0));
		helper.succeed();
	}
}
