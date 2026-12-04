package net.shadowmage.ancientwarfare.structure.town.capital;

import net.shadowmage.ancientwarfare.structure.registry.BiomeSubstitutions;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/*
 * The biome tiers of the region capitals, from the section "capital_biomes" of registry/structure/substitutions.json.
 * - "exclude": one row (ids, all, any, none as in the "biomes" section). A biome it matches is never a near or any
 *   biome: oceans, rivers, beaches, stony shores, peaks, mushroom fields, caves, nether, end and the void.
 * - one entry per faction (empire, norska, nogg, sarkonid, undead): "near", a list of kind rows, and "any", true when
 *   every land biome outside the exclusions is the third tier.
 * The home tier is the walled template's own biome list, resolved outside (CapitalPlanner.Lookups.isHome).
 * An owner's copy of the file replaces the built-in entry of the same name, faction by faction (and "exclude").
 */
public final class CapitalBiomes {
	private CapitalBiomes() {}

	public static final String SECTION = "capital_biomes";
	public static final String EXCLUDE = "exclude";

	public record FactionBiomes(List<BiomeSubstitutions.Row> near, boolean any) {}

	/* a biome as the planner sees it: its id and its tags (without #) */
	public record BiomeView(String id, Set<String> tags) {}

	private static final Map<String, FactionBiomes> FACTIONS = new HashMap<>();
	private static BiomeSubstitutions.Row exclude = new BiomeSubstitutions.Row(List.of(), List.of(), List.of(), List.of());

	public static Map<String, FactionBiomes> factions() {
		return Collections.unmodifiableMap(FACTIONS);
	}

	public static BiomeSubstitutions.Row exclude() {
		return exclude;
	}

	/* called by BiomeSubstitutions when it clears its rows */
	public static void clear() {
		FACTIONS.clear();
		exclude = new BiomeSubstitutions.Row(List.of(), List.of(), List.of(), List.of());
	}

	public static void putFaction(String faction, FactionBiomes biomes) {
		FACTIONS.put(faction, biomes);
	}

	public static void putExclude(BiomeSubstitutions.Row row) {
		exclude = row;
	}

	/*
	 * a row matches a biome when the biome is one of its ids, or when the row has a kind and the biome has every "all"
	 * tag, at least one "any" tag (if it lists any) and no "none" tag
	 */
	public static boolean matches(BiomeSubstitutions.Row row, BiomeView biome) {
		if (row.ids().contains(biome.id())) {
			return true;
		}
		if (!row.hasKind()) {
			return false;
		}
		for (String tag : row.all()) {
			if (!biome.tags().contains(tag)) {
				return false;
			}
		}
		if (!row.any().isEmpty() && row.any().stream().noneMatch(biome.tags()::contains)) {
			return false;
		}
		return row.none().stream().noneMatch(biome.tags()::contains);
	}

	/* an excluded biome: matched by the exclude row's ids or by any of its "any" tags (the exclude row lists alternatives) */
	public static boolean excluded(BiomeSubstitutions.Row row, BiomeView biome) {
		return row.ids().contains(biome.id()) || row.any().stream().anyMatch(biome.tags()::contains) || (!row.all().isEmpty() && matches(row, biome));
	}
}
