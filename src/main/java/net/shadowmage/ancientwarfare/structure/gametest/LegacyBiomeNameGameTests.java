package net.shadowmage.ancientwarfare.structure.gametest;

import com.google.gson.JsonParser;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.structure.config.AWStructureStatics;
import net.shadowmage.ancientwarfare.structure.registry.BiomeSubstitutions;
import net.shadowmage.ancientwarfare.structure.template.StructureTemplate;
import net.shadowmage.ancientwarfare.structure.template.StructureTemplateManager;
import net.shadowmage.ancientwarfare.structure.template.WorldGenStructureManager;
import net.shadowmage.ancientwarfare.structure.template.build.validation.StructureValidationType;
import net.shadowmage.ancientwarfare.structure.template.build.validation.StructureValidator;
import net.shadowmage.ancientwarfare.structure.template.build.validation.properties.StructureValidationProperties;
import net.shadowmage.ancientwarfare.structure.template.scan.TemplateScanner;
import net.shadowmage.ancientwarfare.structure.util.BiomeNameResolver;
import net.shadowmage.ancientwarfare.structure.util.LegacyBiomes;
import net.shadowmage.ancientwarfare.structure.util.MissingBiomeReport;
import net.shadowmage.ancientwarfare.structure.worldgen.TerritoryManager;

import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/*
 * Biome names in template biome lists that do not exist in the running game are filled by kind (biome tags) from
 * registry/structure/substitutions.json; names that exist stay exact. The game test server has no biome mod, so every
 * biome is a minecraft: biome here; a modded biome is simulated in the matcher test (a test cannot add a biome to the
 * running server's registry).
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class LegacyBiomeNameGameTests {
	private static final String TEMPLATE = "automation_empty";

	private static void check(GameTestHelper helper, boolean condition, String message) {
		if (!condition) {
			helper.fail(message);
		}
	}

	private static Set<String> ids(String... ids) {
		return new TreeSet<>(List.of(ids));
	}

	//the biome ids the original code gave for a name: its LEGACY row (ids that exist) plus the name itself if it exists
	private static Set<String> before(String name, Map<String, Set<String>> index) {
		Set<String> ret = new TreeSet<>();
		for (String id : LegacyBiomes.legacyTable().getOrDefault(name, List.of())) {
			if (index.containsKey(id)) {
				ret.add(id);
			}
		}
		if (index.containsKey(name)) {
			ret.add(name);
		}
		//plus the newer biomes that take an anchor's templates (meadow, cherry grove, mangrove swamp), added on purpose
		if (!ret.isEmpty()) {
			for (String id : LegacyBiomes.newerFor(name)) {
				if (index.containsKey(id)) {
					ret.add(id);
				}
			}
		}
		return ret;
	}

	/*
	 * 1: every name the original code knew (the 1.12 vanilla rows and every biome id of the game) gives the same biomes,
	 * with the mod fill switch on. Without biome mods this is the whole set, else its minecraft: part.
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "legacy_biomes_exact")
	public static void existingNamesStayExact(GameTestHelper helper) {
		boolean saved = AWStructureStatics.structureBiomesModFill;
		try {
			AWStructureStatics.structureBiomesModFill = true;
			Map<String, Set<String>> index = LegacyBiomes.biomeIndex();
			boolean onlyVanilla = index.keySet().stream().allMatch(id -> id.startsWith("minecraft:"));
			Set<String> names = new TreeSet<>(LegacyBiomes.legacyTable().keySet());
			names.addAll(index.keySet());
			check(helper, names.size() > 100, "too few names to check: " + names.size());
			for (String name : names) {
				Set<String> expected = before(name, index);
				Set<String> now = new TreeSet<>(LegacyBiomes.translate(name));
				Set<String> nowVanilla = new TreeSet<>(now);
				nowVanilla.removeIf(id -> !id.startsWith("minecraft:"));
				check(helper, nowVanilla.equals(expected), name + " gives " + now + ", before " + expected);
				if (onlyVanilla) {
					check(helper, now.equals(expected), name + " gives " + now + ", before " + expected);
				}
			}
		}
		finally {
			AWStructureStatics.structureBiomesModFill = saved;
		}
		helper.succeed();
	}

	//2: old Biomes O' Plenty names without the mod find the vanilla biomes of their kind
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "legacy_biomes_read")
	public static void oldBopNameFallsToKind(GameTestHelper helper) {
		check(helper, !LegacyBiomes.exists("biomesoplenty:mangrove"), "Biomes O' Plenty is installed, the test needs a game without it");
		Set<String> mangrove = new TreeSet<>(LegacyBiomes.translate("biomesoplenty:mangrove"));
		Set<String> deadSwamp = new TreeSet<>(LegacyBiomes.translate("biomesoplenty:dead_swamp"));
		Set<String> alps = new TreeSet<>(LegacyBiomes.translate("biomesoplenty:alps"));
		check(helper, mangrove.equals(ids("minecraft:mangrove_swamp")), "biomesoplenty:mangrove gives " + mangrove);
		check(helper, deadSwamp.equals(ids("minecraft:swamp", "minecraft:mangrove_swamp")), "biomesoplenty:dead_swamp gives " + deadSwamp);
		check(helper, alps.equals(ids("minecraft:jagged_peaks", "minecraft:frozen_peaks")), "biomesoplenty:alps gives " + alps);
		helper.succeed();
	}

	//3: a kind that matches no biome of this game is skipped with that reason, in the server start report too
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "legacy_biomes_read")
	public static void kindWithNoMatchIsReported(GameTestHelper helper) {
		MissingBiomeReport report = new MissingBiomeReport();
		report.record("biomesoplenty:wasteland", BiomeNameResolver.resolve("biomesoplenty:wasteland", LegacyBiomes.biomeIndex(), BiomeSubstitutions.rows(), true), "gametest_wasteland");
		MissingBiomeReport.Entry entry = report.get("biomesoplenty:wasteland");
		check(helper, entry != null, "biomesoplenty:wasteland is not in the report");
		check(helper, entry.result().ids().isEmpty(), "biomesoplenty:wasteland gives " + entry.result().ids());
		check(helper, "kind matched nothing".equals(entry.result().reason()), "reason: " + entry.result().reason());
		check(helper, entry.templates().contains("gametest_wasteland"), "templates: " + entry.templates());
		//the shipped templates name it, so the report filled when the server started has it as well
		MissingBiomeReport.Entry started = MissingBiomeReport.INSTANCE.get("biomesoplenty:wasteland");
		check(helper, started != null && "kind matched nothing".equals(started.result().reason()) && !started.templates().isEmpty(),
				"server report: " + (started == null ? "no entry" : started.result().reason() + " " + started.templates().size() + " templates"));
		helper.succeed();
	}

	private static StructureTemplate template(GameTestHelper helper, String name, boolean whiteList, String... biomes) {
		ServerLevel level = helper.getLevel();
		BlockPos pos = helper.absolutePos(new BlockPos(2, 2, 2));
		level.setBlock(pos, Blocks.STONE_BRICKS.defaultBlockState(), 3);
		StructureTemplate template = TemplateScanner.scan(level, Collections.emptySet(), pos, pos, pos, 0, name);
		StructureValidator validator = StructureValidationType.GROUND.getValidator();
		validator.setPropertyValue(StructureValidationProperties.WORLD_GEN, true);
		validator.setPropertyValue(StructureValidationProperties.BIOME_WHITE_LIST, whiteList);
		validator.setPropertyValue(StructureValidationProperties.BIOME_LIST, new HashSet<>(List.of(biomes)));
		validator.setPropertyValue(StructureValidationProperties.DIMENSION_WHITE_LIST, true);
		validator.setPropertyValue(StructureValidationProperties.DIMENSION_LIST, new int[] {0});
		validator.setPropertyValue(StructureValidationProperties.TERRITORY_NAME, name);
		template.setValidationSettings(validator);
		return template;
	}

	private static Set<String> biomesOfTerritory(String territory) {
		Set<String> ret = new TreeSet<>();
		for (String biome : LegacyBiomes.biomeIndex().keySet()) {
			if (TerritoryManager.getTerritoryChanceInBiome(territory, biome) > 0) {
				ret.add(biome);
			}
		}
		return ret;
	}

	//4: a #tag in biomeList registers the template in every biome of the tag
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "legacy_biomes_tag")
	public static void hashTagInBiomeList(GameTestHelper helper) {
		String name = "gametest_biome_tag";
		Set<String> registered;
		try {
			StructureTemplateManager.addTemplate(template(helper, name, true, "#c:is_swamp"));
			registered = biomesOfTerritory(name);
		}
		finally {
			StructureTemplateManager.removeTemplate(name);
			WorldGenStructureManager.INSTANCE.rebuild();
		}
		check(helper, registered.equals(ids("minecraft:swamp", "minecraft:mangrove_swamp")), "#c:is_swamp registered in " + registered);
		helper.succeed();
	}

	//5: a row's "ids" that exist come first, plus the biomes of its kind; ids that do not exist add nothing
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "legacy_biomes_read")
	public static void idsRowWinsWhenItExists(GameTestHelper helper) {
		Map<String, Set<String>> index = LegacyBiomes.biomeIndex();
		Map<String, BiomeSubstitutions.Row> rows = new HashMap<>();
		rows.put("aw_test:with_id", new BiomeSubstitutions.Row(List.of("minecraft:desert"), List.of("c:is_swamp"), List.of(), List.of()));
		rows.put("aw_test:missing_id", new BiomeSubstitutions.Row(List.of("aw_test:not_a_biome"), List.of("c:is_swamp"), List.of(), List.of()));
		Set<String> withId = new TreeSet<>(BiomeNameResolver.resolve("aw_test:with_id", index, rows, false).ids());
		Set<String> missingId = new TreeSet<>(BiomeNameResolver.resolve("aw_test:missing_id", index, rows, false).ids());
		check(helper, withId.equals(ids("minecraft:desert", "minecraft:swamp", "minecraft:mangrove_swamp")), "existing id row gives " + withId);
		check(helper, missingId.equals(ids("minecraft:swamp", "minecraft:mangrove_swamp")), "missing id row gives " + missingId);
		helper.succeed();
	}

	/*
	 * 6: an owner's substitutions file (config/ancientwarfare/registry/structure/substitutions.json) is read through the
	 * same parser: its rows replace the built-in rows of the same name, the other built-in rows stay
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "legacy_biomes_override")
	public static void overrideRowsMergeOverBuiltIn(GameTestHelper helper) {
		Set<String> mangrove;
		Set<String> deadSwamp;
		Set<String> added;
		try {
			new BiomeSubstitutions.Parser().parse(JsonParser.parseString("{\"biomes\": {"
					+ "\"biomesoplenty:mangrove\": {\"ids\": [\"minecraft:desert\"]},"
					+ "\"aw_test:owner_row\": {\"all\": [\"c:is_desert\"]}}}").getAsJsonObject());
			mangrove = new TreeSet<>(LegacyBiomes.translate("biomesoplenty:mangrove"));
			deadSwamp = new TreeSet<>(LegacyBiomes.translate("biomesoplenty:dead_swamp"));
			added = new TreeSet<>(LegacyBiomes.translate("aw_test:owner_row"));
		}
		finally {
			BiomeSubstitutions.resetToBuiltIn();
		}
		check(helper, mangrove.equals(ids("minecraft:desert")), "the owner's mangrove row gives " + mangrove);
		check(helper, deadSwamp.equals(ids("minecraft:swamp", "minecraft:mangrove_swamp")), "the built-in dead_swamp row gives " + deadSwamp);
		check(helper, added.equals(ids("minecraft:desert")), "the owner's new row gives " + added);
		Set<String> restored = new TreeSet<>(LegacyBiomes.translate("biomesoplenty:mangrove"));
		check(helper, restored.equals(ids("minecraft:mangrove_swamp")), "after the reset mangrove gives " + restored);
		helper.succeed();
	}

	/*
	 * 7 (matcher unit test): a test cannot add a biome to the running server, so a modded biome is added to a copy of
	 * the biome index. With mod fill on, a template listing minecraft:swamp also takes a modded biome carrying swamp's
	 * kind, never another vanilla biome, and never a modded biome of another kind. With it off, only swamp.
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "legacy_biomes_read")
	public static void modFillAddsOnlyNonVanilla(GameTestHelper helper) {
		Map<String, Set<String>> index = new HashMap<>(LegacyBiomes.biomeIndex());
		check(helper, index.containsKey("minecraft:swamp") && index.containsKey("minecraft:desert"), "no swamp or desert in the biome index");
		index.put("aw_test:fen", new HashSet<>(index.get("minecraft:swamp")));
		index.put("aw_test:dune", new HashSet<>(index.get("minecraft:desert")));
		Set<String> underground = new HashSet<>(index.get("minecraft:swamp"));
		underground.add("c:is_underground");
		index.put("aw_test:swamp_cave", underground);
		Map<String, BiomeSubstitutions.Row> rows = BiomeSubstitutions.rows();
		Set<String> on = new TreeSet<>(BiomeNameResolver.resolve("minecraft:swamp", index, rows, true).ids());
		Set<String> off = new TreeSet<>(BiomeNameResolver.resolve("minecraft:swamp", index, rows, false).ids());
		//mangrove swamp takes the templates of swamp (an anchor row), the modded fen joins by the kind of swamp
		check(helper, on.equals(ids("minecraft:swamp", "minecraft:mangrove_swamp", "aw_test:fen")), "mod fill on: " + on);
		check(helper, off.equals(ids("minecraft:swamp", "minecraft:mangrove_swamp")), "mod fill off: " + off);
		//a 1.12 vanilla row that maps to several biomes: the vanilla part is unchanged, the modded desert joins
		Set<String> desertHills = new TreeSet<>(BiomeNameResolver.resolve("minecraft:desert_hills", index, rows, true).ids());
		check(helper, desertHills.equals(ids("minecraft:desert", "aw_test:dune")), "minecraft:desert_hills with mod fill: " + desertHills);
		helper.succeed();
	}

	//8: the start-up line counts distinct missing names (a name in two templates counts once), substituted and skipped
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "legacy_biomes_read")
	public static void oneInfoLineCountsDistinctNames(GameTestHelper helper) {
		Map<String, Set<String>> index = LegacyBiomes.biomeIndex();
		Map<String, BiomeSubstitutions.Row> rows = BiomeSubstitutions.rows();
		MissingBiomeReport report = new MissingBiomeReport();
		for (String template : List.of("gametest_a", "gametest_b")) {
			for (String name : List.of("biomesoplenty:mangrove", "biomesoplenty:wasteland", "aw_test:unknown", "minecraft:plains")) {
				report.record(name, BiomeNameResolver.resolve(name, index, rows, true), template);
			}
		}
		String line = report.infoLine();
		check(helper, ("Structure templates: 3 biome names, 0 blocks, 0 items and 0 entities do not exist in this game; 1 were substituted, 2 were skipped; "
				+ "see logs/debug.log or /awstructure missing").equals(line), "line: " + line);
		check(helper, new MissingBiomeReport().infoLine() == null, "a report with nothing missing gives a line");
		helper.succeed();
	}

	//9: the server start rebuild sees bound biome tags (the tag expansion relies on it)
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "legacy_biomes_read")
	public static void tagsBoundAtRebuild(GameTestHelper helper) {
		Map<String, Set<String>> atStart = LegacyBiomes.serverStartIndex();
		check(helper, atStart != null, "no biome index was taken at server start");
		Set<String> swamps = new LinkedHashSet<>();
		atStart.forEach((id, tags) -> {
			if (tags.contains("c:is_swamp")) {
				swamps.add(id);
			}
		});
		check(helper, swamps.contains("minecraft:swamp") && swamps.contains("minecraft:mangrove_swamp"), "c:is_swamp at server start: " + swamps);
		helper.succeed();
	}

	//10: a blacklist template excludes the whole expanded set of a name
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "legacy_biomes_blacklist")
	public static void blacklistExcludesExpandedSet(GameTestHelper helper) {
		String name = "gametest_biome_blacklist";
		Set<String> registered;
		try {
			StructureTemplateManager.addTemplate(template(helper, name, false, "biomesoplenty:dead_swamp"));
			registered = biomesOfTerritory(name);
		}
		finally {
			StructureTemplateManager.removeTemplate(name);
			WorldGenStructureManager.INSTANCE.rebuild();
		}
		check(helper, !registered.contains("minecraft:swamp") && !registered.contains("minecraft:mangrove_swamp"), "registered in a swamp: " + registered);
		check(helper, registered.contains("minecraft:plains") && registered.contains("minecraft:desert"), "not registered in plains / desert: " + registered.size() + " biomes");
		helper.succeed();
	}
	/*
	 * Biomes O' Plenty 21.1.0.14 tags (from its jar, with the vanilla and NeoForge tag files they include), for the
	 * matcher tests below: a test cannot add these biomes to the running server
	 */
	private static final Map<String, List<String>> BOP_TAGS = Map.of(
			"biomesoplenty:marsh", List.of("c:is_overworld", "c:is_sparse_vegetation", "c:is_sparse_vegetation/overworld", "c:is_swamp", "c:is_wet", "c:is_wet/overworld", "minecraft:is_overworld"),
			"biomesoplenty:bayou", List.of("c:is_hot", "c:is_hot/overworld", "c:is_overworld", "c:is_swamp", "c:is_wet", "c:is_wet/overworld", "minecraft:is_overworld"),
			"biomesoplenty:bog", List.of("c:is_cold", "c:is_cold/overworld", "c:is_overworld", "c:is_sparse_vegetation", "c:is_sparse_vegetation/overworld", "c:is_swamp", "c:is_taiga", "c:is_tree/coniferous", "c:is_wet", "c:is_wet/overworld", "minecraft:is_overworld", "minecraft:is_taiga"),
			"biomesoplenty:grassland", List.of("c:is_overworld", "c:is_plains", "c:is_sparse_vegetation", "c:is_sparse_vegetation/overworld", "c:is_wet", "c:is_wet/overworld", "minecraft:is_overworld"),
			"biomesoplenty:tundra", List.of("c:is_cold", "c:is_cold/overworld", "c:is_overworld", "c:is_plains", "c:is_sparse_vegetation", "c:is_sparse_vegetation/overworld", "c:is_taiga", "c:is_tree/coniferous", "minecraft:is_overworld", "minecraft:is_taiga"),
			"biomesoplenty:woodland", List.of("c:is_forest", "c:is_overworld", "minecraft:is_forest", "minecraft:is_overworld"),
			"biomesoplenty:dune_beach", List.of("c:is_beach", "c:is_lush", "c:is_overworld", "c:is_sandy", "minecraft:is_beach", "minecraft:is_overworld"),
			"biomesoplenty:lavender_field", List.of("c:is_lush", "c:is_overworld", "c:is_plains", "minecraft:is_overworld"),
			"biomesoplenty:tropics", List.of("c:is_hot", "c:is_hot/overworld", "c:is_lush", "c:is_overworld", "c:is_rare", "c:is_wet", "c:is_wet/overworld", "minecraft:is_overworld"));

	private static Map<String, Set<String>> indexWithBop() {
		Map<String, Set<String>> index = new HashMap<>(LegacyBiomes.biomeIndex());
		BOP_TAGS.forEach((id, tags) -> index.put(id, new HashSet<>(tags)));
		return index;
	}

	private static Set<String> modded(Set<String> ids) {
		Set<String> ret = new TreeSet<>(ids);
		ret.removeIf(id -> id.startsWith("minecraft:"));
		return ret;
	}

	//the two old BOP names that BOP renamed keep their new id through the built-in rows, beside the biomes of their kind
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "legacy_biomes_read")
	public static void renamedBopNamesKeepTheirNewIds(GameTestHelper helper) {
		Map<String, Set<String>> index = indexWithBop();
		Map<String, BiomeSubstitutions.Row> rows = BiomeSubstitutions.rows();
		Set<String> lavender = new TreeSet<>(BiomeNameResolver.resolve("biomesoplenty:lavender_fields", index, rows, false).ids());
		Set<String> tropical = new TreeSet<>(BiomeNameResolver.resolve("biomesoplenty:tropical_island", index, rows, false).ids());
		check(helper, lavender.contains("biomesoplenty:lavender_field") && lavender.containsAll(ids("minecraft:cherry_grove", "minecraft:meadow", "minecraft:sunflower_plains")),
				"biomesoplenty:lavender_fields gives " + lavender);
		check(helper, tropical.contains("biomesoplenty:tropics") && tropical.containsAll(ids("minecraft:bamboo_jungle", "minecraft:jungle", "minecraft:sparse_jungle")),
				"biomesoplenty:tropical_island gives " + tropical);
		helper.succeed();
	}

	/*
	 * mod fill for the vanilla biomes NeoForge lists as temperate: BOP puts none of its biomes in c:is_temperate/overworld,
	 * so temperate means "not cold, hot, snowy or icy". A vanilla swamp list takes BOP's marsh, not the hot bayou or the
	 * cold bog. Taiga (cold) is unchanged.
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "legacy_biomes_read")
	public static void modFillTakesBopBiomesOfTemperateKinds(GameTestHelper helper) {
		Map<String, Set<String>> index = indexWithBop();
		Map<String, BiomeSubstitutions.Row> rows = BiomeSubstitutions.rows();
		Map<String, Set<String>> expected = new HashMap<>();
		expected.put("minecraft:swamp", ids("biomesoplenty:marsh"));
		expected.put("minecraft:plains", ids("biomesoplenty:grassland", "biomesoplenty:lavender_field"));
		expected.put("minecraft:forest", ids("biomesoplenty:woodland"));
		expected.put("minecraft:beach", ids("biomesoplenty:dune_beach"));
		expected.put("minecraft:taiga", ids("biomesoplenty:bog", "biomesoplenty:tundra"));
		for (Map.Entry<String, Set<String>> e : expected.entrySet()) {
			Set<String> got = modded(BiomeNameResolver.resolve(e.getKey(), index, rows, true).ids());
			check(helper, got.equals(e.getValue()), e.getKey() + " with mod fill takes " + got + ", expected " + e.getValue());
		}
		helper.succeed();
	}
}
