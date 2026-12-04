package net.shadowmage.ancientwarfare.structure.util;

import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.neoforged.neoforge.server.ServerLifecycleHooks;
import net.shadowmage.ancientwarfare.structure.config.AWStructureStatics;
import net.shadowmage.ancientwarfare.structure.registry.BiomeSubstitutions;

import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/*
 * Port addition. Two things world generation needs that 1.12 had for free:
 *
 * 1. Biome names. The templates (and town templates) list 1.12 biome registry names. translate() maps the 1.12
 *    vanilla names to the 1.21 biome ids that cover the same terrain (a 1.12 biome that was split up maps to all of
 *    its parts, e.g. "minecraft:ocean" -> ocean, cold / lukewarm / warm ocean); names that are biome ids of the
 *    running game pass through. A name that does not exist (biomes of 1.12 mods, mods that are not installed) is
 *    filled by kind from registry/structure/substitutions.json or skipped (BiomeNameResolver, MissingBiomeReport).
 * 2. The biome of a column. 1.12 biomes were 2D and the code asked for the biome at y = 1; 1.21 biomes are 3D and
 *    y = 1 is a cave biome. getSurfaceBiome() samples the biome source at the top of the world, which is the surface
 *    biome of the column, without loading or generating the chunk.
 */
public class LegacyBiomes {
	private LegacyBiomes() {}

	private static final Map<String, String[]> LEGACY = new HashMap<>();
	private static final Map<String, List<String>> LEGACY_VIEW = new HashMap<>();
	//biome id -> the ids of its tags, for the registry it was read from
	private static volatile Map<String, Set<String>> index = Collections.emptyMap();
	private static volatile Registry<Biome> indexRegistry = null;
	private static volatile Map<String, Set<String>> serverStartIndex = null;

	/*
	 * Biomes newer than 1.12 that take the templates and territories of one anchor biome: an extra exact id for the
	 * anchor's 1.12 names and its 1.21 id. Kept apart from the legacy rows so that mod fill uses only the kind of the
	 * anchor itself (BiomeNameResolver), never the newer biome's kind.
	 */
	private static final Map<String, List<String>> NEWER = Map.of(
			"minecraft:plains", List.of("minecraft:meadow"),
			"minecraft:mutated_forest", List.of("minecraft:cherry_grove"),
			"minecraft:flower_forest", List.of("minecraft:cherry_grove"),
			"minecraft:swampland", List.of("minecraft:mangrove_swamp"),
			"minecraft:mutated_swampland", List.of("minecraft:mangrove_swamp"),
			"minecraft:swamp", List.of("minecraft:mangrove_swamp"));

	/* the newer biomes a template biome name also takes (lower-cased name), empty for most names */
	public static List<String> newerFor(String name) {
		return NEWER.getOrDefault(name, List.of());
	}

	private static void map(String legacy, String... current) {
		String[] ids = new String[current.length];
		for (int i = 0; i < current.length; i++) {
			ids[i] = "minecraft:" + current[i];
		}
		LEGACY.put("minecraft:" + legacy, ids);
		LEGACY_VIEW.put("minecraft:" + legacy, List.of(ids));
	}

	static {
		map("ocean", "ocean", "cold_ocean", "lukewarm_ocean", "warm_ocean");
		map("deep_ocean", "deep_ocean", "deep_cold_ocean", "deep_lukewarm_ocean");
		map("frozen_ocean", "frozen_ocean", "deep_frozen_ocean");
		map("plains", "plains");
		map("mutated_plains", "sunflower_plains");
		map("desert", "desert");
		map("desert_hills", "desert");
		map("mutated_desert", "desert");
		map("extreme_hills", "windswept_hills", "stony_peaks");
		map("smaller_extreme_hills", "windswept_hills");
		map("extreme_hills_with_trees", "windswept_forest");
		map("mutated_extreme_hills", "windswept_gravelly_hills");
		map("mutated_extreme_hills_with_trees", "windswept_gravelly_hills");
		map("forest", "forest");
		map("forest_hills", "forest");
		map("mutated_forest", "flower_forest");
		map("taiga", "taiga");
		map("taiga_hills", "taiga");
		map("mutated_taiga", "taiga");
		map("swampland", "swamp");
		map("mutated_swampland", "swamp");
		map("river", "river");
		map("frozen_river", "frozen_river");
		map("hell", "nether_wastes", "soul_sand_valley", "crimson_forest", "warped_forest", "basalt_deltas");
		map("sky", "the_end", "end_highlands", "end_midlands", "small_end_islands", "end_barrens");
		map("void", "the_void");
		map("ice_flats", "snowy_plains");
		map("mutated_ice_flats", "ice_spikes");
		map("ice_mountains", "snowy_slopes", "frozen_peaks", "jagged_peaks", "grove");
		map("mushroom_island", "mushroom_fields");
		map("mushroom_island_shore", "mushroom_fields");
		map("beaches", "beach");
		map("stone_beach", "stony_shore");
		map("cold_beach", "snowy_beach");
		map("jungle", "jungle", "bamboo_jungle");
		map("jungle_hills", "jungle", "bamboo_jungle");
		map("mutated_jungle", "jungle");
		map("jungle_edge", "sparse_jungle");
		map("mutated_jungle_edge", "sparse_jungle");
		map("birch_forest", "birch_forest");
		map("birch_forest_hills", "birch_forest");
		map("mutated_birch_forest", "old_growth_birch_forest");
		map("mutated_birch_forest_hills", "old_growth_birch_forest");
		map("roofed_forest", "dark_forest");
		map("mutated_roofed_forest", "dark_forest");
		map("taiga_cold", "snowy_taiga");
		map("taiga_cold_hills", "snowy_taiga");
		map("mutated_taiga_cold", "snowy_taiga");
		map("redwood_taiga", "old_growth_pine_taiga");
		map("redwood_taiga_hills", "old_growth_pine_taiga");
		map("mutated_redwood_taiga", "old_growth_spruce_taiga");
		map("mutated_redwood_taiga_hills", "old_growth_spruce_taiga");
		map("savanna", "savanna");
		map("savanna_rock", "savanna_plateau");
		map("mutated_savanna", "windswept_savanna");
		map("mutated_savanna_rock", "windswept_savanna");
		map("mesa", "badlands");
		map("mesa_rock", "wooded_badlands");
		map("mesa_clear_rock", "badlands");
		map("mutated_mesa", "eroded_badlands");
		map("mutated_mesa_rock", "wooded_badlands");
		map("mutated_mesa_clear_rock", "badlands");
	}

	/*
	 * the biome registry of the running server, empty while no server runs (the biome registry is world data in 1.21)
	 */
	public static Optional<Registry<Biome>> getRegistry() {
		MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
		return server == null ? Optional.empty() : Optional.of(server.registryAccess().registryOrThrow(Registries.BIOME));
	}

	public static boolean exists(String biomeName) {
		ResourceLocation id = ResourceLocation.tryParse(biomeName);
		return id != null && getRegistry().map(r -> r.containsKey(id)).orElse(false);
	}

	/*
	 * the 1.12 vanilla names and the 1.21 ids each stands for
	 */
	public static Map<String, List<String>> legacyTable() {
		return Collections.unmodifiableMap(LEGACY_VIEW);
	}

	/*
	 * the biomes of the running server with their tags (biome id -> tag ids without '#'), empty while no server runs.
	 * Read again when the server's biome registry is another one or refreshIndex() is called (rebuild).
	 */
	public static Map<String, Set<String>> biomeIndex() {
		Optional<Registry<Biome>> registry = getRegistry();
		if (registry.isEmpty()) {
			return Collections.emptyMap();
		}
		if (registry.get() != indexRegistry) {
			refreshIndex();
		}
		return index;
	}

	public static void refreshIndex() {
		Optional<Registry<Biome>> registry = getRegistry();
		if (registry.isEmpty()) {
			index = Collections.emptyMap();
			indexRegistry = null;
			return;
		}
		Map<String, Set<String>> ret = new HashMap<>();
		registry.get().holders().forEach(holder -> {
			Set<String> tags = new HashSet<>();
			holder.tags().forEach(tag -> tags.add(tag.location().toString()));
			ret.put(holder.key().location().toString(), Collections.unmodifiableSet(tags));
		});
		index = Collections.unmodifiableMap(ret);
		indexRegistry = registry.get();
	}

	/*
	 * kept from the rebuild at ServerAboutToStart (a test checks that biome tags are bound by then)
	 */
	public static void markServerStart() {
		serverStartIndex = biomeIndex();
	}

	public static Map<String, Set<String>> serverStartIndex() {
		return serverStartIndex;
	}

	/*
	 * 1.21 biome ids (that exist in the running server) for a biome name from a template
	 */
	public static Set<String> translate(String biomeName) {
		return resolve(biomeName).ids();
	}

	public static BiomeNameResolver.Result resolve(String biomeName) {
		return BiomeNameResolver.resolve(biomeName, biomeIndex(), BiomeSubstitutions.rows(), AWStructureStatics.structureBiomesModFill);
	}

	public static Set<String> translate(Collection<String> biomeNames) {
		Set<String> ret = new LinkedHashSet<>();
		for (String name : biomeNames) {
			ret.addAll(translate(name));
		}
		return ret;
	}

	/*
	 * as above, and names that do not exist go into the report under the template's name
	 */
	public static Set<String> translate(Collection<String> biomeNames, String templateName) {
		Set<String> ret = new LinkedHashSet<>();
		for (String name : biomeNames) {
			BiomeNameResolver.Result result = resolve(name);
			MissingBiomeReport.INSTANCE.record(name, result, templateName);
			ret.addAll(result.ids());
		}
		return ret;
	}

	public static Holder<Biome> getSurfaceBiome(Level world, int x, int z) {
		int y = world.getMaxBuildHeight() - 1;
		if (world instanceof ServerLevel) {
			return ((ServerLevel) world).getUncachedNoiseBiome(QuartPos.fromBlock(x), QuartPos.fromBlock(y), QuartPos.fromBlock(z));
		}
		return world.getBiome(new net.minecraft.core.BlockPos(x, y, z));
	}

	public static String getSurfaceBiomeName(Level world, int x, int z) {
		return getSurfaceBiome(world, x, z).unwrapKey().map(k -> k.location().toString()).orElse("");
	}
}
