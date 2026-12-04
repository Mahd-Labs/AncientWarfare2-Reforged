package net.shadowmage.ancientwarfare.structure.gametest;

import com.google.gson.JsonParser;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.structure.registry.BiomeSubstitutions;
import net.shadowmage.ancientwarfare.structure.town.TownTemplate;
import net.shadowmage.ancientwarfare.structure.town.TownTemplateManager;
import net.shadowmage.ancientwarfare.structure.util.BiomeNameResolver;
import net.shadowmage.ancientwarfare.structure.util.LegacyBiomes;
import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.appender.AbstractAppender;
import org.apache.logging.log4j.core.config.Property;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/*
 * The biome_extras section of substitutions.json: biomes of Biomes O' Plenty that no template biome name reached take the
 * templates and towns of one anchor name, for the 1.12 and the 1.21 spelling. The game test server has no biome mod, so
 * the Biomes O' Plenty biomes are stand-ins added to a copy of the biome index, carrying the real ids.
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class BiomeExtrasGameTests {
	private static final String TEMPLATE = "automation_empty";

	private static final List<String> SNOWY_FORESTS = List.of("biomesoplenty:snowy_coniferous_forest", "biomesoplenty:snowy_fir_clearing", "biomesoplenty:snowy_maple_woods");
	private static final List<String> TAIGA_FORESTS = List.of("biomesoplenty:coniferous_forest", "biomesoplenty:fir_clearing", "biomesoplenty:field");

	/* the six rows, written out here so the test does not read them from the file it checks */
	private static Map<String, List<String>> sixRows() {
		Map<String, List<String>> ret = new LinkedHashMap<>();
		for (String name : List.of("taiga_cold", "taiga_cold_hills", "mutated_taiga_cold", "snowy_taiga")) {
			ret.put("minecraft:" + name, SNOWY_FORESTS);
		}
		for (String name : List.of("taiga", "taiga_hills", "mutated_taiga")) {
			ret.put("minecraft:" + name, TAIGA_FORESTS);
		}
		for (String name : List.of("jungle", "jungle_hills", "mutated_jungle", "jungle_edge", "mutated_jungle_edge", "sparse_jungle")) {
			ret.put("minecraft:" + name, List.of("biomesoplenty:tropics"));
		}
		ret.put("biomesoplenty:wasteland", List.of("biomesoplenty:wasteland_steppe"));
		ret.put("minecraft:stone_beach", List.of("biomesoplenty:crag"));
		ret.put("minecraft:stony_shore", List.of("biomesoplenty:crag"));
		ret.put("minecraft:frozen_ocean", List.of("biomesoplenty:auroral_garden"));
		ret.put("minecraft:frozen_river", List.of("biomesoplenty:auroral_garden"));
		return ret;
	}

	/* stand-ins with the tags that keep them out of mod fill in the real game (no c:is_taiga with cold, no jungle, ocean or stony shores tag) */
	private static Map<String, Set<String>> standInIndex() {
		Map<String, Set<String>> index = new HashMap<>(LegacyBiomes.biomeIndex());
		for (String id : SNOWY_FORESTS) {
			index.put(id, new HashSet<>(Set.of("c:is_snowy", "c:is_cold/overworld", "c:is_coniferous_tree", "c:is_forest")));
		}
		for (String id : TAIGA_FORESTS) {
			index.put(id, new HashSet<>(Set.of("c:is_taiga", "c:is_coniferous_tree")));
		}
		index.put("biomesoplenty:tropics", new HashSet<>(Set.of("c:is_hot/overworld", "c:is_tropical")));
		index.put("biomesoplenty:wasteland", new HashSet<>(Set.of("c:is_wasteland", "c:is_dry/overworld")));
		index.put("biomesoplenty:wasteland_steppe", new HashSet<>(Set.of("c:is_wasteland", "c:is_dry/overworld", "c:is_sparse_vegetation")));
		index.put("biomesoplenty:crag", new HashSet<>(Set.of("c:is_mountain/peak", "c:is_rocky")));
		index.put("biomesoplenty:auroral_garden", new HashSet<>(Set.of("c:is_snowy", "c:is_icy", "c:is_floral")));
		return index;
	}

	private static void check(GameTestHelper helper, boolean condition, String message) {
		if (!condition) {
			helper.fail(message);
		}
	}

	private static Set<String> resolve(String name, Map<String, Set<String>> index, Map<String, List<String>> extras, boolean modFill) {
		return new TreeSet<>(BiomeNameResolver.resolve(name, index, BiomeSubstitutions.rows(), extras, modFill).ids());
	}

	/* (a) each of the six rows, both spellings, mod fill on and off; the names of rows 7 to 10 take none of these biomes */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "biome_extras")
	public static void sixRowsTakeTheirBiomes(GameTestHelper helper) {
		Map<String, List<String>> rows = sixRows();
		check(helper, BiomeSubstitutions.extras().equals(rows), "the built-in biome_extras are " + new java.util.TreeMap<>(BiomeSubstitutions.extras()));
		Map<String, Set<String>> index = standInIndex();
		for (Map.Entry<String, List<String>> row : rows.entrySet()) {
			for (boolean modFill : new boolean[] {true, false}) {
				Set<String> got = BiomeNameResolver.resolve(row.getKey(), index, BiomeSubstitutions.rows(), modFill).ids();
				check(helper, got.containsAll(row.getValue()), row.getKey() + " (mod fill " + modFill + ") gives " + got + ", without " + row.getValue());
			}
		}
		Set<String> added = new HashSet<>();
		rows.values().forEach(added::addAll);
		for (String name : List.of("minecraft:plains", "minecraft:forest", "minecraft:ice_flats", "minecraft:snowy_plains", "minecraft:ocean", "minecraft:extreme_hills",
				"minecraft:windswept_hills", "minecraft:mesa", "minecraft:badlands", "minecraft:swampland", "minecraft:desert", "minecraft:beaches", "minecraft:river")) {
			Set<String> got = new TreeSet<>(BiomeNameResolver.resolve(name, index, BiomeSubstitutions.rows(), true).ids());
			got.retainAll(added);
			check(helper, got.isEmpty(), name + " took " + got);
		}
		helper.succeed();
	}

	/* (b) the added ids come on top of mod fill and never widen it: a modded twin of each added biome stays out */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "biome_extras")
	public static void extrasDoNotWidenModFill(GameTestHelper helper) {
		Map<String, Set<String>> index = standInIndex();
		for (String id : List.copyOf(index.keySet())) {
			if (id.startsWith("biomesoplenty:")) {
				index.put("aw_test:twin_" + id.substring("biomesoplenty:".length()), new HashSet<>(index.get(id)));
			}
		}
		Map<String, List<String>> extras = BiomeSubstitutions.extras();
		Set<String> names = new TreeSet<>(LegacyBiomes.legacyTable().keySet());
		names.addAll(extras.keySet());
		names.addAll(index.keySet());
		for (String name : names) {
			for (boolean modFill : new boolean[] {true, false}) {
				Set<String> without = resolve(name, index, Map.of(), modFill);
				Set<String> with = resolve(name, index, extras, modFill);
				Set<String> expected = new TreeSet<>(without);
				expected.addAll(extras.getOrDefault(name, List.of()));
				check(helper, with.equals(expected), name + " (mod fill " + modFill + ") gives " + with + ", expected " + expected);
				for (String id : extras.getOrDefault(name, List.of())) {
					check(helper, !without.contains(id), name + " already reached " + id + " without the extras: the stand-in tags are wrong");
				}
			}
		}
		helper.succeed();
	}

	/* (c) without Biomes O' Plenty every added id is missing: it is skipped, the result is the one without extras, nothing is logged */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "biome_extras")
	public static void missingIdsAreSkippedQuietly(GameTestHelper helper) {
		Map<String, Set<String>> index = LegacyBiomes.biomeIndex();
		check(helper, index.keySet().stream().noneMatch(id -> id.startsWith("biomesoplenty:")), "the test server has Biomes O' Plenty biomes");
		Map<String, List<String>> extras = BiomeSubstitutions.extras();
		check(helper, !extras.isEmpty(), "no built-in biome_extras");
		List<String> lines;
		try (Captured log = new Captured()) {
			for (String name : extras.keySet()) {
				for (boolean modFill : new boolean[] {true, false}) {
					Set<String> with = resolve(name, index, extras, modFill);
					Set<String> without = resolve(name, index, Map.of(), modFill);
					check(helper, with.equals(without), name + " (mod fill " + modFill + ") gives " + with + " with the extras, " + without + " without");
				}
				LegacyBiomes.translate(List.of(name), "aw_test_biome_extras");
			}
			lines = log.lines();
		}
		check(helper, lines.isEmpty(), "logged while resolving: " + lines);
		helper.succeed();
	}

	/* towns go through the same resolver: both Norska towns list taiga_cold and so take the three snowy forests */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "biome_extras")
	public static void norskaTownsTakeTheSnowyForests(GameTestHelper helper) {
		Map<String, Set<String>> index = standInIndex();
		for (String town : List.of("NorskaWalledTown", "NorskaUnwalledTown")) {
			TownTemplate template = TownTemplateManager.INSTANCE.getTemplates().stream().filter(t -> t.getTownTypeName().equalsIgnoreCase(town)).findFirst().orElse(null);
			check(helper, template != null, "no town " + town);
			Set<String> got = new TreeSet<>();
			template.getBiomeList().forEach(name -> got.addAll(BiomeNameResolver.resolve(name, index, BiomeSubstitutions.rows(), true).ids()));
			check(helper, got.containsAll(SNOWY_FORESTS), town + " gives " + got);
			check(helper, !got.contains("biomesoplenty:coniferous_forest"), town + " took coniferous_forest");
		}
		helper.succeed();
	}

	/* an owner's substitutions file overrides biome_extras by name: an entry replaces the built-in one, an empty list removes it */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "biome_extras_override")
	public static void ownerFileOverridesExtras(GameTestHelper helper) {
		Map<String, List<String>> after;
		try {
			new BiomeSubstitutions.Parser().parse(JsonParser.parseString("{\"biome_extras\": {"
					+ "\"minecraft:jungle\": [],"
					+ "\"Minecraft:Taiga\": [\"aw_test:owner_forest\"],"
					+ "\"aw_test:owner_name\": [\"minecraft:desert\"]}}").getAsJsonObject());
			after = new HashMap<>(BiomeSubstitutions.extras());
		}
		finally {
			BiomeSubstitutions.resetToBuiltIn();
		}
		check(helper, after.get("minecraft:jungle").isEmpty(), "jungle after the owner's file: " + after.get("minecraft:jungle"));
		check(helper, after.get("minecraft:taiga").equals(List.of("aw_test:owner_forest")), "taiga after the owner's file: " + after.get("minecraft:taiga"));
		check(helper, after.get("minecraft:snowy_taiga").equals(SNOWY_FORESTS), "snowy_taiga after the owner's file: " + after.get("minecraft:snowy_taiga"));
		check(helper, after.get("aw_test:owner_name").equals(List.of("minecraft:desert")), "the owner's new name: " + after.get("aw_test:owner_name"));
		check(helper, BiomeSubstitutions.extras().equals(sixRows()), "after the reset: " + BiomeSubstitutions.extras());
		helper.succeed();
	}

	/* collects the mod logger's WARN and ERROR lines (made additive while attached, as in ExternalFilesGameTests) */
	private static final class Captured extends AbstractAppender implements AutoCloseable {
		private final List<String> lines = Collections.synchronizedList(new ArrayList<>());
		private final org.apache.logging.log4j.core.Logger log = (org.apache.logging.log4j.core.Logger) AncientWarfare.LOG;
		private final boolean ownConfigBefore = log.getContext().getConfiguration().getLoggers().containsKey(log.getName());

		Captured() {
			super("aw-biome-extras-test", null, null, true, Property.EMPTY_ARRAY);
			start();
			log.addAppender(this);
			if (!ownConfigBefore) {
				log.setAdditive(true);
			}
		}

		@Override
		public void append(LogEvent event) {
			if (event.getLevel().isMoreSpecificThan(Level.WARN)) {
				lines.add(event.getLevel() + " " + event.getMessage().getFormattedMessage());
			}
		}

		List<String> lines() {
			synchronized (lines) {
				return new ArrayList<>(lines);
			}
		}

		@Override
		public void close() {
			log.removeAppender(this);
			if (!ownConfigBefore) {
				log.getContext().getConfiguration().removeLogger(log.getName());
				log.getContext().updateLoggers();
			}
			stop();
		}
	}
}
