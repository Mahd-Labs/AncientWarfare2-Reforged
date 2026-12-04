package net.shadowmage.ancientwarfare.structure.gametest;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.structure.registry.BiomeSubstitutions;
import net.shadowmage.ancientwarfare.structure.template.WorldGenStructureManager;
import net.shadowmage.ancientwarfare.structure.util.BiomeNameResolver;
import net.shadowmage.ancientwarfare.structure.util.LegacyBiomes;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/*
 * Newer vanilla biomes take the templates of one anchor biome: meadow of plains, cherry grove of flower forest, mangrove
 * swamp of swamp, for the 1.12 names and the 1.21 ids. The newer biome's kind does not widen mod fill.
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class NewerVanillaBiomesGameTests {
	private static final String TEMPLATE = "automation_empty";

	private static void check(GameTestHelper helper, boolean condition, String message) {
		if (!condition) {
			helper.fail(message);
		}
	}

	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "newer_biomes")
	public static void anchorsTakeTheNewerBiome(GameTestHelper helper) {
		Map<String, Set<String>> index = LegacyBiomes.biomeIndex();
		Map<String, BiomeSubstitutions.Row> rows = BiomeSubstitutions.rows();
		Map<String, String> expected = new java.util.LinkedHashMap<>();
		expected.put("minecraft:plains", "minecraft:meadow");
		expected.put("minecraft:mutated_forest", "minecraft:cherry_grove");
		expected.put("minecraft:flower_forest", "minecraft:cherry_grove");
		expected.put("minecraft:swampland", "minecraft:mangrove_swamp");
		expected.put("minecraft:mutated_swampland", "minecraft:mangrove_swamp");
		expected.put("minecraft:swamp", "minecraft:mangrove_swamp");
		for (Map.Entry<String, String> e : expected.entrySet()) {
			Set<String> got = BiomeNameResolver.resolve(e.getKey(), index, rows, true).ids();
			check(helper, got.contains(e.getValue()), e.getKey() + " gives " + got + ", without " + e.getValue());
		}
		//the rest stays: grove keeps ice_mountains only, a cave biome is reached by no name
		check(helper, !BiomeNameResolver.resolve("minecraft:forest", index, rows, true).ids().contains("minecraft:cherry_grove"), "forest took cherry grove");
		check(helper, !BiomeNameResolver.resolve("minecraft:plains", index, rows, true).ids().contains("minecraft:sunflower_plains"), "plains took sunflower plains");
		helper.succeed();
	}

	/* a modded slope or plateau biome (the newer biomes' kind) does not join plains, flower forest or swamp by mod fill */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "newer_biomes")
	public static void modFillKeepsTheAnchorKind(GameTestHelper helper) {
		Map<String, Set<String>> index = new HashMap<>(LegacyBiomes.biomeIndex());
		check(helper, index.containsKey("minecraft:meadow") && index.containsKey("minecraft:mangrove_swamp"), "no meadow or mangrove swamp in the index");
		index.put("aw_test:alpine_meadow", new HashSet<>(index.get("minecraft:meadow")));
		index.put("aw_test:blossom_slope", new HashSet<>(index.get("minecraft:cherry_grove")));
		index.put("aw_test:mangrove_marsh", new HashSet<>(index.get("minecraft:mangrove_swamp")));
		index.put("aw_test:prairie", new HashSet<>(index.get("minecraft:plains")));
		Map<String, BiomeSubstitutions.Row> rows = BiomeSubstitutions.rows();
		Set<String> plains = modded(BiomeNameResolver.resolve("minecraft:plains", index, rows, true).ids());
		Set<String> flower = modded(BiomeNameResolver.resolve("minecraft:flower_forest", index, rows, true).ids());
		Set<String> swamp = modded(BiomeNameResolver.resolve("minecraft:swamp", index, rows, true).ids());
		check(helper, plains.equals(Set.of("aw_test:prairie")), "plains mod fill: " + plains);
		check(helper, !flower.contains("aw_test:blossom_slope") && !flower.contains("aw_test:alpine_meadow"), "flower forest mod fill: " + flower);
		//mangrove swamp's kind is swamp + temperate, the same as swamp's: the modded mangrove marsh is the anchor's kind
		check(helper, !swamp.contains("aw_test:alpine_meadow") && !swamp.contains("aw_test:blossom_slope"), "swamp mod fill: " + swamp);
		helper.succeed();
	}

	private static Set<String> modded(Set<String> ids) {
		Set<String> ret = new TreeSet<>(ids);
		ret.removeIf(id -> id.startsWith("minecraft:"));
		return ret;
	}

	/*
	 * registrations of the running game, AW alone (before the newer biomes: meadow 35, cherry grove 35, mangrove swamp
	 * 116); the anchors plains, swamp and flower forest are unchanged
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "newer_biomes")
	public static void registrationCounts(GameTestHelper helper) {
		int meadow = WorldGenStructureManager.INSTANCE.templateCount("minecraft:meadow");
		int cherry = WorldGenStructureManager.INSTANCE.templateCount("minecraft:cherry_grove");
		int mangrove = WorldGenStructureManager.INSTANCE.templateCount("minecraft:mangrove_swamp");
		check(helper, meadow == 62 && cherry == 36 && mangrove == 138, "meadow " + meadow + " (62), cherry_grove " + cherry + " (36), mangrove_swamp " + mangrove + " (138); anchors plains "
				+ WorldGenStructureManager.INSTANCE.templateCount("minecraft:plains") + ", swamp " + WorldGenStructureManager.INSTANCE.templateCount("minecraft:swamp") + ", flower_forest "
				+ WorldGenStructureManager.INSTANCE.templateCount("minecraft:flower_forest"));
		//every template of the anchor swamp also generates in mangrove swamp
		check(helper, WorldGenStructureManager.INSTANCE.templatesFor("minecraft:mangrove_swamp").containsAll(WorldGenStructureManager.INSTANCE.templatesFor("minecraft:swamp")),
				"a swamp template is missing from mangrove swamp");
		helper.succeed();
	}
}
