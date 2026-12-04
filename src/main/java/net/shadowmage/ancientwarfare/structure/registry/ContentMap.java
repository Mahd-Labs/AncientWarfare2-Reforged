package net.shadowmage.ancientwarfare.structure.registry;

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
import java.util.Collections;
import java.util.EnumMap;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/*
 * Rows for block, item and entity ids of structure templates that do not exist in the running game, from
 * registry/structure/content_map.json, sections "blocks", "items" and "entities". A row names the old id's successor in
 * the same mod: "tier1" (a rename, or the same path in the mod's new namespace), used when it exists. "class" and "src"
 * are notes for people (where the row comes from). A block row's "class" names its entry in "block_classes": the
 * stand-ins of tiers 2 (other current mods) and 3 (vanilla) used when there is no tier 1 id (ContentPicker); entity
 * rows name an entry of "entity_classes" (ContentEntities), item rows one of "item_classes" plus their "value"
 * (ContentItems).
 *
 * The built-in file is generated from the same-mod row table by tools/content_map_from_rows.py. An owner's copy in
 * config/ancientwarfare/registry/structure/content_map.json is merged over it: its rows replace the built-in rows of
 * the same id, every other built-in row stays. A row with no "tier1" switches that built-in row off.
 */
public class ContentMap {
	private ContentMap() {}

	public static final String FILE_NAME = "content_map";

	public enum Kind {
		BLOCK("blocks"), ITEM("items"), ENTITY("entities");

		public final String section;

		Kind(String section) {
			this.section = section;
		}
	}

	public record Row(String tier1, String cls, String src) {}

	/*
	 * a stand-in: one block, or a group of blocks ("mode" blend: mixed per block position by weight; blend_by_id: each
	 * member stands for its own old ids, "for")
	 */
	public record Member(String id, int weight, java.util.Set<String> forIds, EntityFacts facts, String value) {
		public Member(String id, int weight, java.util.Set<String> forIds, EntityFacts facts) {
			this(id, weight, forIds, facts, "");
		}

		public Member(String id, int weight, java.util.Set<String> forIds) {
			this(id, weight, forIds, EntityFacts.UNKNOWN, "");
		}
	}

	/*
	 * an entity's role (boss, hostile, neutral, passive, ambient, misc), strength 0-10 and size (width, height); -1 or ""
	 * when not known. Old ids carry them in their "entities" row, candidates in their member entry.
	 */
	public record EntityFacts(String role, int strength, double width, double height) {
		public static final EntityFacts UNKNOWN = new EntityFacts("", -1, -1, -1);
	}

	public record Candidate(int rank, String mod, String mode, List<Member> members) {}

	public record Tier(int tier, List<Candidate> candidates) {}

	/*
	 * safeTier3: vanilla stand-ins allowed (.1); valueRule: no stand-in that is an ore or a storage block
	 * (treasure piles.2)
	 */
	public record BlockClass(String name, boolean safeTier3, boolean valueRule, List<Tier> tiers) {}

	private static final Map<String, BlockClass> BLOCK_CLASSES = new HashMap<>();
	private static final Map<String, BlockClass> ENTITY_CLASSES = new HashMap<>();
	private static final Map<String, EntityFacts> ENTITY_FACTS = new HashMap<>();
	private static final Map<String, BlockClass> ITEM_CLASSES = new HashMap<>();
	private static final Map<String, String> ITEM_VALUES = new HashMap<>();
	/* P5 pins: a template name, or a name prefix ending in "*", to "as_today" (a mods= template stays out) */
	private static final Map<String, String> PINS = new HashMap<>();

	public static boolean pinnedAsToday(String templateName) {
		for (Map.Entry<String, String> pin : PINS.entrySet()) {
			String key = pin.getKey();
			boolean matches = key.endsWith("*") ? templateName.startsWith(key.substring(0, key.length() - 1)) : templateName.equals(key);
			if (matches && "as_today".equals(pin.getValue())) {
				return true;
			}
		}
		return false;
	}

	/* item classes have the same shape as block classes, each member with its "value" (P4) */
	public static Map<String, BlockClass> itemClasses() {
		return Collections.unmodifiableMap(ITEM_CLASSES);
	}

	/* an old item id's value class (junk, common, uncommon, rare, treasure), "" when not known */
	public static String itemValue(String oldId) {
		return ITEM_VALUES.getOrDefault(oldId, "");
	}

	/* entity classes have the same shape as block classes (P3) */
	public static Map<String, BlockClass> entityClasses() {
		return Collections.unmodifiableMap(ENTITY_CLASSES);
	}

	public static EntityFacts entityFacts(String oldId) {
		return ENTITY_FACTS.getOrDefault(oldId, EntityFacts.UNKNOWN);
	}

	public static Map<String, BlockClass> blockClasses() {
		return Collections.unmodifiableMap(BLOCK_CLASSES);
	}

	private static final Map<Kind, Map<String, Row>> ROWS = new EnumMap<>(Kind.class);

	static {
		for (Kind kind : Kind.values()) {
			ROWS.put(kind, new HashMap<>());
		}
	}

	public static Map<String, Row> rows(Kind kind) {
		return Collections.unmodifiableMap(ROWS.get(kind));
	}

	/*
	 * the rows of the built-in file only, as if no owner's file existed
	 */
	public static void resetToBuiltIn() {
		ROWS.values().forEach(Map::clear);
		BLOCK_CLASSES.clear();
		ENTITY_CLASSES.clear();
		ENTITY_FACTS.clear();
		ITEM_CLASSES.clear();
		ITEM_VALUES.clear();
		PINS.clear();
		readBuiltIn().ifPresent(ContentMap::putRows);
	}

	private static Optional<JsonObject> readBuiltIn() {
		Path file = ModList.get().getModFileById(AncientWarfare.MOD_ID).getFile().findResource("assets", AncientWarfare.MOD_ID, "registry", "structure", FILE_NAME + ".json");
		if (!Files.exists(file)) {
			return Optional.empty();
		}
		try (BufferedReader reader = Files.newBufferedReader(file)) {
			return Optional.of(GsonHelper.parse(reader));
		}
		catch (IOException | RuntimeException e) {
			AncientWarfareStructure.LOG.error("Couldn't read the built-in content map from {}", file, e);
			return Optional.empty();
		}
	}

	private static void putRows(JsonObject json) {
		if (json.has("pins")) {
			for (Map.Entry<String, JsonElement> entry : GsonHelper.getAsJsonObject(json, "pins").entrySet()) {
				PINS.put(entry.getKey(), GsonHelper.convertToString(entry.getValue(), entry.getKey()).trim().toLowerCase(Locale.ROOT));
			}
		}
		if (json.has("block_classes")) {
			for (Map.Entry<String, JsonElement> entry : GsonHelper.getAsJsonObject(json, "block_classes").entrySet()) {
				BLOCK_CLASSES.put(entry.getKey(), readClass(entry.getKey(), GsonHelper.convertToJsonObject(entry.getValue(), entry.getKey())));
			}
		}
		if (json.has("entity_classes")) {
			for (Map.Entry<String, JsonElement> entry : GsonHelper.getAsJsonObject(json, "entity_classes").entrySet()) {
				ENTITY_CLASSES.put(entry.getKey(), readClass(entry.getKey(), GsonHelper.convertToJsonObject(entry.getValue(), entry.getKey())));
			}
		}
		if (json.has("item_classes")) {
			for (Map.Entry<String, JsonElement> entry : GsonHelper.getAsJsonObject(json, "item_classes").entrySet()) {
				ITEM_CLASSES.put(entry.getKey(), readClass(entry.getKey(), GsonHelper.convertToJsonObject(entry.getValue(), entry.getKey())));
			}
		}
		for (Kind kind : Kind.values()) {
			if (!json.has(kind.section)) {
				continue;
			}
			for (Map.Entry<String, JsonElement> entry : GsonHelper.getAsJsonObject(json, kind.section).entrySet()) {
				String id = entry.getKey().trim().toLowerCase(Locale.ROOT);
				JsonObject row = GsonHelper.convertToJsonObject(entry.getValue(), id);
				String tier1 = GsonHelper.getAsString(row, "tier1", "").trim().toLowerCase(Locale.ROOT);
				ROWS.get(kind).put(id, new Row(tier1, GsonHelper.getAsString(row, "class", ""), GsonHelper.getAsString(row, "src", "")));
				if (kind == Kind.ENTITY) {
					ENTITY_FACTS.put(id, readFacts(row));
				}
				if (kind == Kind.ITEM) {
					ITEM_VALUES.put(id, GsonHelper.getAsString(row, "value", "").trim().toLowerCase(Locale.ROOT));
				}
			}
		}
	}

	private static BlockClass readClass(String name, JsonObject json) {
		List<Tier> tiers = new ArrayList<>();
		for (JsonElement tierElement : GsonHelper.getAsJsonArray(json, "tiers", new com.google.gson.JsonArray())) {
			JsonObject tier = tierElement.getAsJsonObject();
			List<Candidate> candidates = new ArrayList<>();
			for (JsonElement candidateElement : GsonHelper.getAsJsonArray(tier, "candidates")) {
				JsonObject candidate = candidateElement.getAsJsonObject();
				List<Member> members = new ArrayList<>();
				for (JsonElement memberElement : GsonHelper.getAsJsonArray(candidate, "members")) {
					JsonObject member = memberElement.getAsJsonObject();
					java.util.Set<String> forIds = new HashSet<>();
					GsonHelper.getAsJsonArray(member, "for", new com.google.gson.JsonArray()).forEach(e -> forIds.add(e.getAsString().trim().toLowerCase(Locale.ROOT)));
					members.add(new Member(GsonHelper.getAsString(member, "id").trim().toLowerCase(Locale.ROOT), Math.max(1, GsonHelper.getAsInt(member, "weight", 1)), forIds, readFacts(member), GsonHelper.getAsString(member, "value", "").trim().toLowerCase(Locale.ROOT)));
				}
				candidates.add(new Candidate(GsonHelper.getAsInt(candidate, "rank", 1), GsonHelper.getAsString(candidate, "mod", ""), GsonHelper.getAsString(candidate, "mode", "single"), members));
			}
			tiers.add(new Tier(GsonHelper.getAsInt(tier, "tier"), candidates));
		}
		return new BlockClass(name, GsonHelper.getAsBoolean(json, "safe_tier3", false), GsonHelper.getAsBoolean(json, "value_rule", false), tiers);
	}

	/* "role", "strength" and "size" ("0.6x1.95", "medium 0.6x2"; "-" unknown) */
	private static EntityFacts readFacts(JsonObject json) {
		double width = -1;
		double height = -1;
		java.util.regex.Matcher size = java.util.regex.Pattern.compile("([0-9.]+)x([0-9.]+)").matcher(GsonHelper.getAsString(json, "size", ""));
		if (size.find()) {
			try {
				width = Double.parseDouble(size.group(1));
				height = Double.parseDouble(size.group(2));
			}
			catch (NumberFormatException e) {
				width = -1;
				height = -1;
			}
		}
		return new EntityFacts(GsonHelper.getAsString(json, "role", "").trim().toLowerCase(Locale.ROOT), GsonHelper.getAsInt(json, "strength", -1), width, height);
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
			return ContentMap::resetToBuiltIn; //parse starts from the built-in rows too
		}

		@Override
		public void parse(JsonObject json) {
			resetToBuiltIn();
			putRows(json);
		}
	}
}
