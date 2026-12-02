package net.shadowmage.ancientwarfare.structure.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.structure.item.ItemTownBuilder;
import net.shadowmage.ancientwarfare.structure.template.StructureTemplateManager;
import net.shadowmage.ancientwarfare.structure.template.load.TemplateParser;
import net.shadowmage.ancientwarfare.structure.town.TownBoundingArea;
import net.shadowmage.ancientwarfare.structure.town.TownGenerator;
import net.shadowmage.ancientwarfare.structure.town.TownTemplate;
import net.shadowmage.ancientwarfare.structure.town.TownTemplateManager;
import net.shadowmage.ancientwarfare.structure.town.TownTemplateParser;
import net.shadowmage.ancientwarfare.structure.worldgen.WorldGenTickHandler;
import net.shadowmage.ancientwarfare.structure.worldgen.WorldStructureGenerator;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.function.UnaryOperator;

/*
 * The town pieces the lists name again (Empire ballista wall tower, watch commander tower and stock barn; the Smingol
 * invasion force beside Nogg towns; the Norska glass worker with zawa): they are in the lists under names that load, and
 * towns built with them forced really place them. The building tests are slow (whole towns): they run only with
 * -Daw.gametest.capitalTowns=true, like the capital town tests.
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class RestoredTownPiecesGameTests {
	private static final String TOWNS = "/assets/ancientwarfare/template/MohawkyPack1.12.2V72/towns/town_templates/";
	static final String BALLISTA_TOWER = "EmpireCityWallBallistaeWallTower";
	static final String COMMANDER_TOWER = "EmpireCityGenWatchCommanderTower";
	static final String STOCK_BARN = "EmpireTownGenStockBarn";
	static final String SMINGOL_FORCE = "NoggTownGenSmingolLargeInvasionForce";
	static final String GLASS_WORKER = "NorskaTownGenCraftsmanGlassWorker";

	private static void check(boolean condition, String message) {
		if (!condition) {
			throw new GameTestAssertException(message);
		}
	}

	private static TownTemplate town(String name) {
		return TownTemplateManager.INSTANCE.getTemplate(name).orElseThrow(() -> new GameTestAssertException("town " + name + " is not loaded"));
	}

	private static boolean names(Collection<? extends Object> entries, String template) {
		for (Object e : entries) {
			if (e instanceof net.shadowmage.ancientwarfare.structure.town.TownTemplate.TownStructureEntry s && s.getTemplateName().equalsIgnoreCase(template)) {
				return true;
			}
		}
		return false;
	}

	/* the restored entries are in the loaded lists and their templates load (the glass worker only with zawa) */
	@GameTest(template = "core_empty")
	public static void restoredEntriesLoad(GameTestHelper helper) {
		TownTemplate empire = town("EmpireWalledCity");
		check(empire.getWall(10) != null && empire.getWall(10).getTemplateName().equalsIgnoreCase(BALLISTA_TOWER), "Empire wall id 10: " + (empire.getWall(10) == null ? "none" : empire.getWall(10).getTemplateName()));
		check(names(empire.getExteriorStructureEntries(), COMMANDER_TOWER), "Empire exterior has no " + COMMANDER_TOWER);
		check(names(empire.getExteriorStructureEntries(), STOCK_BARN), "Empire exterior has no " + STOCK_BARN);
		check(names(town("NoggWalledTown").getExteriorStructureEntries(), SMINGOL_FORCE), "Nogg walled exterior has no " + SMINGOL_FORCE);
		check(names(town("NoggUnwalledTown").getExteriorStructureEntries(), SMINGOL_FORCE), "Nogg unwalled exterior has no " + SMINGOL_FORCE);
		for (String t : List.of(BALLISTA_TOWER, COMMANDER_TOWER, STOCK_BARN, SMINGOL_FORCE)) {
			check(StructureTemplateManager.getTemplate(t).isPresent(), t + " does not load");
		}
		boolean zawa = net.neoforged.fml.ModList.get().isLoaded("zawa");
		if (zawa) {
			check(names(town("NorskaUnwalledTown").getExteriorStructureEntries(), GLASS_WORKER), "Norska unwalled exterior has no " + GLASS_WORKER);
		} else {
			check(TemplateParser.INSTANCE.skippedForModsNames.contains(GLASS_WORKER), GLASS_WORKER + " is neither loaded nor skipped for its mod");
			check(town("NorskaUnwalledTown").getMissingAtLoad().stream().anyMatch(GLASS_WORKER::equalsIgnoreCase), GLASS_WORKER + " is not in the Norska list");
		}
		//every id the Empire wall patterns use names a wall now: no pattern spot stays empty
		for (int size = 4; size <= 24; size++) {
			int[] pattern = empire.getWallPattern(size);
			if (pattern == null) {
				continue;
			}
			for (int id : pattern) {
				check(empire.getWall(id) != null && StructureTemplateManager.getTemplate(empire.getWall(id).getTemplateName()).isPresent(),
						"Empire wall pattern " + size + " uses id " + id + ", which builds nothing");
			}
		}
		helper.succeed();
	}

	/* slow (a whole town): only with -Daw.gametest.capitalTowns=true, else it passes at once */
	@GameTest(template = "core_empty", batch = "restoredTownEmpire", timeoutTicks = 12000)
	public static void restoredTownEmpire(GameTestHelper helper) {
		if (!Boolean.getBoolean("aw.gametest.capitalTowns")) {
			helper.succeed();
			return;
		}
		forcedEmpire(helper);
	}

	@GameTest(template = "core_empty", batch = "restoredTownNogg", timeoutTicks = 12000)
	public static void restoredTownNogg(GameTestHelper helper) {
		if (!Boolean.getBoolean("aw.gametest.capitalTowns")) {
			helper.succeed();
			return;
		}
		forcedNogg(helper);
	}

	/* the shipped .awt text, renamed, with its building lists cut down and changed by edit */
	private static TownTemplate forced(String file, String name, UnaryOperator<List<String>> edit) {
		List<String> lines = new ArrayList<>();
		try (InputStream in = RestoredTownPiecesGameTests.class.getResourceAsStream(TOWNS + file)) {
			check(in != null, "no resource " + file);
			new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8)).lines().forEach(lines::add);
		}
		catch (java.io.IOException e) {
			throw new GameTestAssertException("could not read " + file + ": " + e);
		}
		List<String> out = new ArrayList<>();
		String section = "";
		for (String line : lines) {
			String l = line.trim().toLowerCase(Locale.ROOT);
			if (l.startsWith("name=")) {
				out.add("name=" + name);
				continue;
			}
			if (l.endsWith(":") && !l.startsWith("#")) {
				section = l;
				out.add(line);
				continue;
			}
			if (l.startsWith(":end")) {
				section = "";
				out.add(line);
				continue;
			}
			//only the walls and the outside: no buildings inside the town
			if (section.equals("uniquestructures:") || section.equals("mainstructures:") || section.equals("housestructures:")
					|| section.equals("cosmeticstructures:") || section.equals("exteriorstructures:")) {
				continue;
			}
			out.add(line);
		}
		return TownTemplateParser.parseTemplate(edit.apply(out)).orElseThrow(() -> new GameTestAssertException("the forced " + file + " does not parse"));
	}

	/* the exterior list holds only these entries */
	private static UnaryOperator<List<String>> exterior(String... entries) {
		return lines -> {
			List<String> out = new ArrayList<>();
			for (String line : lines) {
				out.add(line);
				if (line.trim().equalsIgnoreCase("exteriorStructures:")) {
					for (String e : entries) {
						out.add(e + ":1");
					}
				}
			}
			return out;
		};
	}

	/* every plain wall spot of every pattern (not a corner or a gate) is wall id 10 */
	private static UnaryOperator<List<String>> wallsAllId10(UnaryOperator<List<String>> then) {
		return lines -> {
			List<String> out = new ArrayList<>();
			boolean patterns = false;
			for (String line : lines) {
				String l = line.trim().toLowerCase(Locale.ROOT);
				if (l.equals("wallpatterns:")) {
					patterns = true;
				} else if (l.startsWith(":end")) {
					patterns = false;
				} else if (patterns && l.matches("\\d+:[\\d-]+")) {
					String[] parts = l.split(":");
					String[] ids = parts[1].split("-");
					for (int i = 0; i < ids.length; i++) {
						if (!List.of("0", "2", "3", "4", "8", "9").contains(ids[i])) {
							ids[i] = "10";
						}
					}
					line = parts[0] + ":" + String.join("-", ids);
				}
				out.add(line);
			}
			return then.apply(out);
		};
	}

	private static void forcedEmpire(GameTestHelper helper) {
		TownTemplate template = forced("EmpireWalledCity.awt", "EmpireWalledCityRestoredTest", wallsAllId10(exterior(COMMANDER_TOWER, STOCK_BARN)));
		generate(helper, template, 0, gen -> {
			long ballista = gen.wallPieces.stream().filter(BALLISTA_TOWER::equalsIgnoreCase).count();
			int width = gen.getWallChunkWidth(), length = gen.getWallChunkLength();
			//4 corners and every section between them on the 4 sides, all queued: no empty spot
			int expected = 4 + 2 * (width - 2) + 2 * (length - 2);
			check(gen.wallPieces.size() == expected, "wall sections " + gen.wallPieces.size() + ", expected " + expected + " for a wall of " + width + " x " + length + " chunks: " + gen.wallPieces);
			check(ballista > 0, "no " + BALLISTA_TOWER + " in the walls: " + gen.wallPieces);
			placed(gen, COMMANDER_TOWER);
			placed(gen, STOCK_BARN);
		});
	}

	private static void forcedNogg(GameTestHelper helper) {
		TownTemplate template = forced("NoggWalledTown.awt", "NoggWalledTownRestoredTest", exterior(SMINGOL_FORCE));
		generate(helper, template, 1, gen -> placed(gen, SMINGOL_FORCE));
	}

	/* the piece was queued and something stands in its box now */
	private static void placed(TownGenerator gen, String piece) {
		List<TownGenerator.PlacedPiece> pieces = gen.placedPieces.stream().filter(p -> p.template().equalsIgnoreCase(piece)).toList();
		check(!pieces.isEmpty(), piece + " was not placed; placed: " + gen.placedPieces.stream().map(TownGenerator.PlacedPiece::template).toList());
		ServerLevel level = (ServerLevel) gen.world;
		for (TownGenerator.PlacedPiece p : pieces) {
			int solid = 0;
			for (BlockPos q : BlockPos.betweenClosed(p.bb().min, p.bb().max)) {
				if (!level.getBlockState(q).isAir()) {
					solid++;
				}
			}
			check(solid > 0, piece + " at " + p.bb() + " left its box empty");
		}
		AncientWarfare.LOG.info("GameTest restored town piece: {} placed {} time(s): {}", piece, pieces.size(), pieces.stream().map(p -> p.bb().toString()).toList());
	}

	private static void generate(GameTestHelper helper, TownTemplate template, int index, java.util.function.Consumer<TownGenerator> checks) {
		ServerLevel level = helper.getLevel();
		BlockPos far = helper.absolutePos(BlockPos.ZERO).offset(9000, 0, index * 1000);
		level.getChunk(far.getX() >> 4, far.getZ() >> 4);
		int groundY = WorldStructureGenerator.getTargetY(level, far.getX(), far.getZ(), false);
		int size = template.getMinSize();
		TownBoundingArea area = ItemTownBuilder.getTownArea(level, new BlockPos(far.getX(), groundY, far.getZ()), net.minecraft.core.Direction.SOUTH, size, size);
		TownGenerator gen = new TownGenerator(level, area, template);
		WorldGenTickHandler.INSTANCE.addTownForGeneration(level, area.getChunkMinX(), area.getChunkMinZ(), area.getChunkMaxX(), area.getChunkMaxZ(), gen::generate);
		AncientWarfare.LOG.info("GameTest restored town: queued {} {}", template.getTownTypeName(), area);
		helper.succeedWhen(() -> {
			if (helper.getTick() % 200 == 0) {
				AncientWarfare.LOG.info("GameTest restored town: tick {} idle {} placed {} walls {}", helper.getTick(), WorldGenTickHandler.INSTANCE.isIdle(), gen.placedPieces.size(), gen.wallPieces.size());
			}
			check(WorldGenTickHandler.INSTANCE.isIdle() && !gen.placedPieces.isEmpty(), "town generation is still running: " + template.getTownTypeName() + " " + area);
			checks.accept(gen);
		});
	}
}
