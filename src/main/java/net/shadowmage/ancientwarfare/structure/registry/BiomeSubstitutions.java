package net.shadowmage.ancientwarfare.structure.registry;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.util.GsonHelper;
import net.neoforged.fml.ModList;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.core.registry.IRegistryDataParser;
import net.shadowmage.ancientwarfare.structure.AncientWarfareStructure;

import java.io.BufferedReader;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/*
 * Rows for biome names of structure templates that do not exist in the running game, from
 * registry/structure/substitutions.json, section "biomes" (the file leaves room for "blocks" and "items" sections).
 * A row: "ids" (exact biome ids, used when they exist) and a kind as biome tags: "all" (every one), "any" (at least
 * one) and "none" (not one of them). A row without ids and tags means the biome has no successor.
 *
 * The registry loader reads an owner's copy in config/ancientwarfare/registry/structure/substitutions.json instead of
 * the built-in file. Its rows are merged over the built-in rows: a row of the owner's file replaces the built-in row of
 * the same name, every other built-in row stays.
 *
 * Section "biome_extras": a template biome name -> biome ids it also takes, for biomes of other mods that its kind does
 * not reach (BiomeNameResolver adds them after mod fill, and ids not in the game are skipped). An owner's file overrides
 * it the same way: an entry of the owner's file replaces the built-in entry of the same name, an empty list removes it.
 */
public class BiomeSubstitutions {
	private BiomeSubstitutions() {}

	public static final String FILE_NAME = "substitutions";

	public record Row(List<String> ids, List<String> all, List<String> any, List<String> none) {
		public boolean hasKind() {
			return !all.isEmpty() || !any.isEmpty();
		}

		public boolean isEmpty() {
			return ids.isEmpty() && !hasKind();
		}
	}

	public static final String EXTRAS_SECTION = "biome_extras";

	private static final Map<String, Row> ROWS = new HashMap<>();
	private static final Map<String, List<String>> EXTRAS = new HashMap<>();

	public static Map<String, Row> rows() {
		return Collections.unmodifiableMap(ROWS);
	}

	/* the extra biome ids of every template biome name (lower-cased) */
	public static Map<String, List<String>> extras() {
		return Collections.unmodifiableMap(EXTRAS);
	}

	/*
	 * the rows of the built-in file only, as if no owner's file existed
	 */
	public static void resetToBuiltIn() {
		ROWS.clear();
		EXTRAS.clear();
		net.shadowmage.ancientwarfare.structure.town.capital.CapitalBiomes.clear();
		readBuiltIn().ifPresent(BiomeSubstitutions::putRows);
	}

	private static java.util.Optional<JsonObject> readBuiltIn() {
		Path file = ModList.get().getModFileById(AncientWarfare.MOD_ID).getFile().findResource("assets", AncientWarfare.MOD_ID, "registry", "structure", FILE_NAME + ".json");
		if (!Files.exists(file)) {
			return java.util.Optional.empty();
		}
		try (BufferedReader reader = Files.newBufferedReader(file)) {
			return java.util.Optional.of(GsonHelper.parse(reader));
		}
		catch (IOException | RuntimeException e) {
			AncientWarfareStructure.LOG.error("Couldn't read the built-in biome substitutions from {}", file, e);
			return java.util.Optional.empty();
		}
	}

	private static void putRows(JsonObject json) {
		if (json.has(EXTRAS_SECTION)) {
			for (Map.Entry<String, JsonElement> entry : GsonHelper.getAsJsonObject(json, EXTRAS_SECTION).entrySet()) {
				String name = entry.getKey().trim().toLowerCase(Locale.ROOT);
				List<String> ids = new ArrayList<>();
				for (JsonElement element : GsonHelper.convertToJsonArray(entry.getValue(), name)) {
					String id = GsonHelper.convertToString(element, name).trim().toLowerCase(Locale.ROOT);
					if (!id.isEmpty()) {
						ids.add(id);
					}
				}
				EXTRAS.put(name, List.copyOf(ids));
			}
		}
		if (json.has(net.shadowmage.ancientwarfare.structure.town.capital.CapitalBiomes.SECTION)) {
			putCapitalBiomes(GsonHelper.getAsJsonObject(json, net.shadowmage.ancientwarfare.structure.town.capital.CapitalBiomes.SECTION));
		}
		if (!json.has("biomes")) {
			return;
		}
		for (Map.Entry<String, JsonElement> entry : GsonHelper.getAsJsonObject(json, "biomes").entrySet()) {
			String name = entry.getKey().trim().toLowerCase(Locale.ROOT);
			JsonObject row = GsonHelper.convertToJsonObject(entry.getValue(), name);
			ROWS.put(name, row(row));
		}
	}

	private static Row row(JsonObject row) {
		return new Row(strings(row, "ids", false), strings(row, "all", true), strings(row, "any", true), strings(row, "none", true));
	}

	/*
	 * section "capital_biomes": "exclude" is one row, every other key a faction with "near" (a list of rows) and "any"
	 * (true or false). An entry replaces the entry of the same name read before it.
	 */
	private static void putCapitalBiomes(JsonObject section) {
		for (Map.Entry<String, JsonElement> entry : section.entrySet()) {
			String name = entry.getKey().trim().toLowerCase(Locale.ROOT);
			JsonObject value = GsonHelper.convertToJsonObject(entry.getValue(), name);
			if (name.equals(net.shadowmage.ancientwarfare.structure.town.capital.CapitalBiomes.EXCLUDE)) {
				net.shadowmage.ancientwarfare.structure.town.capital.CapitalBiomes.putExclude(row(value));
				continue;
			}
			List<Row> near = new ArrayList<>();
			if (value.has("near")) {
				for (JsonElement element : GsonHelper.getAsJsonArray(value, "near")) {
					near.add(row(GsonHelper.convertToJsonObject(element, name)));
				}
			}
			net.shadowmage.ancientwarfare.structure.town.capital.CapitalBiomes.putFaction(name,
					new net.shadowmage.ancientwarfare.structure.town.capital.CapitalBiomes.FactionBiomes(List.copyOf(near), GsonHelper.getAsBoolean(value, "any", false)));
		}
	}

	private static List<String> strings(JsonObject row, String key, boolean tags) {
		if (!row.has(key)) {
			return List.of();
		}
		JsonArray array = GsonHelper.getAsJsonArray(row, key);
		List<String> ret = new ArrayList<>();
		for (JsonElement element : array) {
			String value = GsonHelper.convertToString(element, key).trim().toLowerCase(Locale.ROOT);
			if (tags && value.startsWith("#")) {
				value = value.substring(1);
			}
			if (!value.isEmpty()) {
				ret.add(value);
			}
		}
		return List.copyOf(ret);
	}

	public static class Parser implements IRegistryDataParser {
		@Override
		public String getName() {
			return FILE_NAME;
		}

		/*
		 * called with the owner's file when there is one (the loader then skips the built-in file), else with the
		 * built-in file: the built-in rows are read first in both cases, then the given file's rows are put over them
		 */
		@Override
		public Runnable saveState() {
			return BiomeSubstitutions::resetToBuiltIn; //parse starts from the built-in rows too
		}

		@Override
		public void parse(JsonObject json) {
			resetToBuiltIn();
			putRows(json);
		}
	}
}
