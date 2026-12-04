package net.shadowmage.ancientwarfare.structure.util;

import net.shadowmage.ancientwarfare.structure.registry.BiomeSubstitutions;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/*
 * Turns one biome name of a template into the biome ids of the running game. The game's biomes come in as an index
 * (biome id -> the ids of the tags it carries, without '#'), so the rules can be checked without a server.
 *
 * 1. A name that exists (itself, or through a 1.12 vanilla row of LegacyBiomes) is used exactly. With mod fill on, the
 *    non-minecraft biomes of the same kind (kindOf) as a listed minecraft: biome are added; minecraft: biomes are never added.
 *    After that the name's newer vanilla biomes (LegacyBiomes.newerFor) and its biome_extras ids (BiomeSubstitutions) that
 *    exist are added, without their kind.
 * 2. A name starting with '#' is a biome tag: every biome in it.
 * 3. A name with a substitutions row: its "ids" that exist, plus every biome matching its kind.
 * 4. Anything else, or a rule that gave nothing, is skipped with a reason.
 * c:is_underground biomes never match a kind: a template's biome is the surface biome of a column.
 */
public class BiomeNameResolver {
	private BiomeNameResolver() {}

	public enum Source {EXACT, TAG, ROW, SKIPPED}

	public static final String UNKNOWN = "unknown";
	public static final String NO_SUCCESSOR = "no successor";
	public static final String KIND_MATCHED_NOTHING = "kind matched nothing";
	public static final String TAG_MATCHED_NOTHING = "tag matched nothing";

	public record Result(Set<String> ids, Source source, String reason) {
		//a name that does not exist in the game as it is (rules 2 and 3 count only when they fill a gap)
		public boolean isMissing() {
			return source == Source.ROW || source == Source.SKIPPED;
		}
	}

	private static final String UNDERGROUND = "c:is_underground";
	//the kind of a vanilla biome: its category tags and its climate tags (the most specific forest category only)
	private static final List<String> CATEGORY_TAGS = List.of("c:is_swamp", "c:is_birch_forest", "c:is_flower_forest", "c:is_forest", "c:is_plains",
			"c:is_snowy_plains", "c:is_desert", "c:is_taiga", "c:is_jungle", "c:is_savanna", "c:is_badlands", "c:is_mountain/peak", "c:is_mountain/slope",
			"c:is_deep_ocean", "c:is_shallow_ocean", "c:is_beach", "c:is_stony_shores", "c:is_river", "c:is_mushroom", "c:is_windswept", "c:is_hill",
			"c:is_cave", "c:is_nether", "c:is_end", "c:is_plateau", "c:is_old_growth", "c:is_dark_forest");
	private static final List<String> CLIMATE_TAGS = List.of("c:is_cold/overworld", "c:is_hot/overworld", "c:is_temperate/overworld", "c:is_snowy", "c:is_icy");

	public static Result resolve(String biomeName, Map<String, Set<String>> index, Map<String, BiomeSubstitutions.Row> rows, boolean modFill) {
		return resolve(biomeName, index, rows, BiomeSubstitutions.extras(), modFill);
	}

	public static Result resolve(String biomeName, Map<String, Set<String>> index, Map<String, BiomeSubstitutions.Row> rows, Map<String, List<String>> extras, boolean modFill) {
		String name = biomeName.trim().toLowerCase(Locale.ROOT);
		if (name.isEmpty()) {
			return new Result(Collections.emptySet(), Source.SKIPPED, UNKNOWN);
		}
		Set<String> exact = new LinkedHashSet<>();
		for (String id : LegacyBiomes.legacyTable().getOrDefault(name, List.of())) {
			if (index.containsKey(id)) {
				exact.add(id);
			}
		}
		if (index.containsKey(name)) {
			exact.add(name);
		}
		if (!exact.isEmpty()) {
			Set<String> ret = new LinkedHashSet<>(exact);
			if (modFill) {
				for (String id : exact) {
					if (id.startsWith("minecraft:")) {
						Kind kind = kindOf(index.get(id));
						if (!kind.all().isEmpty()) {
							index.forEach((other, tags) -> {
								if (!other.startsWith("minecraft:") && !tags.contains(UNDERGROUND) && tags.containsAll(kind.all()) && kind.none().stream().noneMatch(tags::contains)) {
									ret.add(other);
								}
							});
						}
					}
				}
			}
			for (String id : LegacyBiomes.newerFor(name)) {
				if (index.containsKey(id)) {
					ret.add(id); //added after mod fill: the newer biome's kind does not widen it
				}
			}
			for (String id : extras.getOrDefault(name, List.of())) {
				if (index.containsKey(id)) {
					ret.add(id); //the same for a substitutions file's biome_extras, and an id not in the game is skipped
				}
			}
			return new Result(ret, Source.EXACT, "");
		}
		if (name.startsWith("#")) {
			String tag = name.substring(1);
			Set<String> ret = new TreeSet<>();
			index.forEach((id, tags) -> {
				if (tags.contains(tag)) {
					ret.add(id);
				}
			});
			return ret.isEmpty() ? new Result(ret, Source.SKIPPED, TAG_MATCHED_NOTHING) : new Result(ret, Source.TAG, "");
		}
		BiomeSubstitutions.Row row = rows.get(name);
		if (row == null) {
			return new Result(Collections.emptySet(), Source.SKIPPED, UNKNOWN);
		}
		if (row.isEmpty()) {
			return new Result(Collections.emptySet(), Source.SKIPPED, NO_SUCCESSOR);
		}
		Set<String> ret = new LinkedHashSet<>();
		for (String id : row.ids()) {
			if (index.containsKey(id)) {
				ret.add(id);
			}
		}
		if (row.hasKind()) {
			new TreeMap<>(index).forEach((id, tags) -> {
				if (matches(tags, row)) {
					ret.add(id);
				}
			});
		}
		return ret.isEmpty() ? new Result(ret, Source.SKIPPED, KIND_MATCHED_NOTHING) : new Result(ret, Source.ROW, "");
	}

	static boolean matches(Set<String> tags, BiomeSubstitutions.Row row) {
		if (tags.contains(UNDERGROUND) || !tags.containsAll(row.all())) {
			return false;
		}
		if (!row.any().isEmpty() && row.any().stream().noneMatch(tags::contains)) {
			return false;
		}
		return row.none().stream().noneMatch(tags::contains);
	}

	/*
	 * the kind of a vanilla biome for mod fill: its category tags and its climate tags (the most specific forest
	 * category only). c:is_temperate/overworld is NeoForge's list of vanilla biomes, which biome mods need not join
	 * (Biomes O' Plenty 21.1.0.14 puts none of its biomes in it), so "temperate" is read as none of the other climates.
	 */
	public record Kind(Set<String> all, Set<String> none) {}

	private static final String TEMPERATE = "c:is_temperate/overworld";
	private static final List<String> NOT_TEMPERATE = List.of("c:is_cold/overworld", "c:is_hot/overworld", "c:is_snowy", "c:is_icy");

	static Kind kindOf(Set<String> tags) {
		Set<String> kind = new LinkedHashSet<>();
		if (tags == null) {
			return new Kind(kind, Set.of());
		}
		for (String tag : CATEGORY_TAGS) {
			if (tags.contains(tag)) {
				kind.add(tag);
			}
		}
		if (kind.contains("c:is_birch_forest") || kind.contains("c:is_flower_forest")) {
			kind.remove("c:is_forest");
		}
		for (String tag : CLIMATE_TAGS) {
			if (tags.contains(tag)) {
				kind.add(tag);
			}
		}
		if (kind.remove(TEMPERATE)) {
			return new Kind(kind, new LinkedHashSet<>(NOT_TEMPERATE));
		}
		return new Kind(kind, Set.of());
	}
}
