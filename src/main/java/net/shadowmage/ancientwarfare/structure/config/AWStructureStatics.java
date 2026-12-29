package net.shadowmage.ancientwarfare.structure.config;

import net.minecraft.world.entity.Mob;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BushBlock;
import net.minecraft.world.level.block.CactusBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.VineBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.shadowmage.ancientwarfare.core.config.ModConfiguration;
import net.shadowmage.ancientwarfare.structure.AncientWarfareStructure;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/*
 * Port notes: file is config/ancientwarfare-structure.toml, same categories, keys and scalar defaults as the 1.12
 * AncientWarfareStructures.cfg.
 * - The 1.12 Material tests (isSkippableMaterial / isValidTargetMaterial) are block tag / block class tests now
 *   (materials are gone): skippable = air, plants, vines, leaves, wood (logs, planks and other wooden blocks that
 *   burn), gourds, cactus; valid target = grass, dirt, stone, snow, ice, sand, water.
 * - The four 1.12 default lists (world gen skippable blocks, world gen target blocks, scanner skipped blocks,
 *   excluded spawner entities, excluded loot tables) were several hundred 1.12 ids of 1.12 mods (BiomesOPlenty,
 *   Natura, Thaumcraft ...). They are NOT carried over: the lists are still read from the config, with an empty
 *   default. The vanilla 1.12 entries of the skippable / target lists are covered by the tag tests above.
 * - The world generation options are kept (and read), world generation itself is not ported yet.
 */
public class AWStructureStatics extends ModConfiguration {

	public static Set<String> lootTableExclusions = new HashSet<>();

	/*
	 * client: how strongly the structure builder's preview is tinted and faded (0 = drawn as solid blocks, as before;
	 * 1 = the strongest tint), so it cannot be taken for real buildings
	 */
	public static double previewTint = 0.7;
	private static final ModConfigSpec.DoubleValue PREVIEW_TINT_VALUE;
	private static final ModConfigSpec CLIENT_SPEC;
	private static final String CLIENT_FILE_NAME = "ancientwarfare-structure-client.toml";

	static {
		ModConfigSpec.Builder client = new ModConfigSpec.Builder();
		client.comment("Affect only client-side operations. Server admins can ignore these settings.").push("client_side_settings");
		PREVIEW_TINT_VALUE = client.comment("Default=" + previewTint + "\n" + "How strongly the structure builder's preview is tinted blue and made see-through, so it is not taken for\n"
				+ "real buildings. 0 = solid blocks as before, 1 = the strongest tint.").defineInRange("preview_tint", previewTint, 0.0, 1.0);
		client.pop();
		CLIENT_SPEC = client.build();
	}

	@Override
	public void register(net.neoforged.bus.api.IEventBus modBus, net.neoforged.fml.ModContainer container) {
		super.register(modBus, container);
		container.registerConfig(net.neoforged.fml.config.ModConfig.Type.CLIENT, CLIENT_SPEC, CLIENT_FILE_NAME);
		modBus.addListener((net.neoforged.fml.event.config.ModConfigEvent.Loading evt) -> onClientConfigEvent(evt));
		modBus.addListener((net.neoforged.fml.event.config.ModConfigEvent.Reloading evt) -> onClientConfigEvent(evt));
	}

	private static void onClientConfigEvent(net.neoforged.fml.event.config.ModConfigEvent evt) {
		if (evt.getConfig().getSpec() == CLIENT_SPEC) {
			previewTint = PREVIEW_TINT_VALUE.get();
		}
	}

	public AWStructureStatics(String mod) {
		super(mod);
	}

	public static float chunkClusterValue = 1f;
	public static String templateExtension = "aws";
	public static String townTemplateExtension = "awt";
	public static boolean enableWorldGen = true;
	public static boolean enableTownGeneration = true;
	public static boolean capitalHallsEnabled = true;
	public static boolean structureBiomesModFill = true;
	public static boolean contentMappingEnabled = true;
	public static boolean contentLootFill = true;
	public static java.util.List<String> contentModPriority = java.util.List.of();
	/* how much wider or taller (blocks) a creature stand-in may be than the old creature; 0 = strict */
	public static double contentSizeMargin = 0.2;
	public static boolean enableStructureGeneration = true;
	public static boolean loadDefaultPack = true;
	public static float randomGenerationChance = 0.04f;
	/* world generation: deepest underfill below a ground structure's footprint; deeper sites are refused, 0 = no limit */
	public static int structureMaxUnderfillDepth = 8;
	/* world generation: most solid terrain above a ground structure's top; higher sites are refused, 0 = the old box clear */
	public static int structureMaxOverhead = 8;
	/* world generation: ground structures get a smoothing border of at least 3, wider with the edge's height difference (up to 8) */
	public static boolean structureMinBlendBorder = true;
	/* world generation of single structures: blocks kept free between a new structure's footprint and any existing structure's box, 0 = off */
	public static int structureMinDistance = 48;
	/* guaranteed capitals (town.capital): the off switch, region size, build tries and the ordinary town gaps */
	public static boolean capitalRegionsEnabled = true;
	public static int capitalRegionSize = 128;
	public static int capitalRegionBuildTries = 3;
	public static int capitalGapSameFaction = 400;
	public static int capitalGapOtherFaction = 800;
	public static int spawnProtectionRange = 400;
	public static int townClosestDistance = 90 * 16;
	public static float townGenerationChance = 0.125f;
	public static int townSearchHeightDrop = 12;
	public static float townSearchWaterFraction = 0.25f;
	public static float townSearchRoughFraction = 0.25f;
	public static Set<String> excludedSpawnerEntities = new HashSet<>();
	private static HashSet<String> skippableWorldGenBlocks = new HashSet<>();
	private static HashSet<String> worldGenTargetBlocks = new HashSet<>();
	private static HashSet<String> scannerSkippedBlocks = new HashSet<>();
	public static boolean collectWorldGenStatistics = true;
	//improvements over the 1.12 behaviour (not baseline); each can be switched back to the original behaviour
	public static boolean budgetedPlacement = true;
	public static int placementMsPerTick = 10;
	public static boolean backgroundAttemptChunks = true;

	public static int gateVerticalWoodenMaxHealth = 80;
	public static int gateVerticalIronMaxHealth = 80;
	public static int gateSingleWoodMaxHealth = 80;
	public static int gateSingleIronMaxHealth = 80;
	public static int gateDoubleWoodMaxHealth = 80;
	public static int gateDoubleIronMaxHealth = 80;
	public static int drawbridgeMaxHealth = 80;

	private static final String worldGenCategory = "a_world-gen_settings";
	private static final String villageGenCategory = "b_village-gen_settings";
	private static final String excludedEntitiesCategory = "c_excluded_spawner_entities";
	private static final String worldGenBlocks = "d_world_gen_skippable_blocks";
	private static final String targetBlocks = "e_world_gen_target_blocks";
	private static final String scanSkippedBlocks = "f_scanner_skipped_blocks";
	private static final String excludedLootTables = "g_excluded_loot_tables";

	//no initialisers: assigned from the super constructor (initializeValues)
	private ModConfigSpec.ConfigValue<String> templateExtensionValue;
	private ModConfigSpec.BooleanValue enableStructureGenerationValue;
	private ModConfigSpec.BooleanValue enableTownGenerationValue;
	private ModConfigSpec.BooleanValue capitalHallsEnabledValue;
	private ModConfigSpec.BooleanValue structureBiomesModFillValue;
	private ModConfigSpec.BooleanValue contentMappingEnabledValue;
	private ModConfigSpec.BooleanValue contentLootFillValue;
	private ModConfigSpec.ConfigValue<java.util.List<? extends String>> contentModPriorityValue;
	private ModConfigSpec.DoubleValue contentSizeMarginValue;
	private ModConfigSpec.BooleanValue loadDefaultPackValue;
	private ModConfigSpec.DoubleValue randomGenerationChanceValue;
	private ModConfigSpec.IntValue structureMaxUnderfillDepthValue;
	private ModConfigSpec.IntValue structureMaxOverheadValue;
	private ModConfigSpec.BooleanValue structureMinBlendBorderValue;
	private ModConfigSpec.IntValue structureMinDistanceValue;
	private ModConfigSpec.BooleanValue capitalRegionsEnabledValue;
	private ModConfigSpec.IntValue capitalRegionSizeValue;
	private ModConfigSpec.IntValue capitalRegionBuildTriesValue;
	private ModConfigSpec.IntValue capitalGapSameFactionValue;
	private ModConfigSpec.IntValue capitalGapOtherFactionValue;
	private ModConfigSpec.DoubleValue chunkClusterValueValue;
	private ModConfigSpec.IntValue spawnProtectionRangeValue;
	private ModConfigSpec.BooleanValue enableWorldGenValue;
	private ModConfigSpec.IntValue townClosestDistanceValue;
	private ModConfigSpec.DoubleValue townGenerationChanceValue;
	private ModConfigSpec.IntValue townSearchHeightDropValue;
	private ModConfigSpec.DoubleValue townSearchWaterFractionValue;
	private ModConfigSpec.DoubleValue townSearchRoughFractionValue;
	private ModConfigSpec.IntValue gateVerticalWoodenMaxHealthValue;
	private ModConfigSpec.IntValue gateVerticalIronMaxHealthValue;
	private ModConfigSpec.IntValue gateSingleWoodMaxHealthValue;
	private ModConfigSpec.IntValue gateSingleIronMaxHealthValue;
	private ModConfigSpec.IntValue gateDoubleWoodMaxHealthValue;
	private ModConfigSpec.IntValue gateDoubleIronMaxHealthValue;
	private ModConfigSpec.IntValue drawbridgeMaxHealthValue;
	private ModConfigSpec.BooleanValue collectWorldGenStatisticsValue;
	private ModConfigSpec.BooleanValue budgetedPlacementValue;
	private ModConfigSpec.IntValue placementMsPerTickValue;
	private ModConfigSpec.BooleanValue backgroundAttemptChunksValue;
	private ModConfigSpec.ConfigValue<List<? extends String>> lootTableExclusionsValue;
	private ModConfigSpec.ConfigValue<List<? extends String>> skippableBlocksValue;
	private ModConfigSpec.ConfigValue<List<? extends String>> targetBlocksValue;
	private ModConfigSpec.ConfigValue<List<? extends String>> scannerSkippedBlocksValue;
	private ModConfigSpec.ConfigValue<List<? extends String>> excludedEntitiesValue;

	@Override
	public void initializeCategories() {
		//the category comments are written together with the values (a ModConfigSpec category is created by push)
	}

	private ModConfigSpec.IntValue integer(String name, int def, String comment) {
		return config.comment(comment).defineInRange(name, def, Integer.MIN_VALUE, Integer.MAX_VALUE);
	}

	private ModConfigSpec.DoubleValue dbl(String name, double def, String comment) {
		return config.comment(comment).defineInRange(name, def, -Double.MAX_VALUE, Double.MAX_VALUE);
	}

	private ModConfigSpec.ConfigValue<List<? extends String>> list(String name, String comment) {
		return config.comment(comment).defineListAllowEmpty(name, new ArrayList<String>(), () -> "", o -> o instanceof String);
	}

	@Override
	public void initializeValues() {
		config.comment("Settings that effect all world-structure-generation.").push(worldGenCategory);
		templateExtensionValue = config.comment("Default=" + templateExtension + "\n" + "The template extension used when looking for and exporting templates.\n" + "Only files matching this extension will be examined.").define("template_extension", "aws");
		enableStructureGenerationValue = config.comment("Default=" + enableStructureGeneration + "\n" + "Enable or disable structure generation entirely.\n" + "If disabled, no structures will be generated.").define("enable_structure_generation", enableStructureGeneration);
		enableTownGenerationValue = config.comment("Default=" + enableTownGeneration + "\n" + "Enable or disable town generation entirely.\n" + "If disabled, no towns will be generated.").define("enable_town_generation", enableTownGeneration);
		loadDefaultPackValue = config.comment("If true the default structure pack will be loaded and enabled for world-gen.").define("load_default_structure_pack", loadDefaultPack);
		randomGenerationChanceValue = dbl("random_generation_chance", randomGenerationChance, "Default=" + randomGenerationChance + "\n" + "Accepts values between 0 and 1.\n" + "Determines the chance that a structure will be attempted to be generated in any given chunk.");
		structureMaxUnderfillDepthValue = config.comment("Default=" + structureMaxUnderfillDepth + "\n" + "World generation only: a ground structure is not placed where the ground under a sampled column of its footprint\n" + "(a 4-block grid and the spawn column) lies more than this many blocks below the structure, so it does not stand on\n" + "a pillar or cliff of fill. Water counts from its surface, not its floor. 0 = no limit (as in 1.12).\n" + "Commands, the drafting station and the builders are not limited.").defineInRange("structure_max_underfill_depth", structureMaxUnderfillDepth, 0, 4096);
		structureMaxOverheadValue = config.comment("Default=" + structureMaxOverhead + "\n" + "World generation only: a ground structure is not placed where sampled columns of its footprint have solid terrain\n" + "more than this many blocks above the structure's top. Above the structure the terrain is cut as a slope: clear to 3\n" + "blocks over the top, then one block higher per block outward. 0 = no limit and the old straight 50-block clear.\n" + "Commands, the drafting station and the builders are not changed.").defineInRange("structure_max_overhead", structureMaxOverhead, 0, 64);
		structureMinBlendBorderValue = config.comment("Default=" + structureMinBlendBorder + "\n" + "World generation only: ground structures get a smoothing border of at least 3 blocks, wider with the height\n" + "difference at their edge (up to 8), so the edge steps into the terrain. A template's own larger border wins.\n" + "false = the template's border only.").define("structure_min_blend_border", structureMinBlendBorder);
		structureMinDistanceValue = config.comment("Default=" + structureMinDistance + "\n" + "World generation of single structures only: a structure is not placed where an existing structure lies within\n" + "this many blocks of its footprint, edge to edge in x and z, at any height. Towns, capitals, the buildings of a town,\n" + "commands, the drafting station and the builders are not held to it, and the distance to a town stays the town\n" + "check's reach. 0 = off.").defineInRange("structure_min_distance", structureMinDistance, 0, 256);
		capitalRegionsEnabledValue = config.comment("Default=" + capitalRegionsEnabled + "\n" + "Guaranteed capitals: one capital of every faction in each 3 x 3 block of capital regions. Off: no plans, no builds,\n" + "and reserved squares stop blocking structures and towns.").define("capital_regions_enabled", capitalRegionsEnabled);
		capitalRegionSizeValue = config.comment("Default=" + capitalRegionSize + "\n" + "Guaranteed capitals: the side of a capital region in chunks. A world keeps the first value it used.").defineInRange("capital_region_size", capitalRegionSize, 96, 512);
		capitalRegionBuildTriesValue = config.comment("Default=" + capitalRegionBuildTries + "\n" + "Guaranteed capitals: build attempts per faction and 3 x 3 block of regions before it gives up there.").defineInRange("capital_region_build_tries", capitalRegionBuildTries, 1, 10);
		capitalGapSameFactionValue = config.comment("Default=" + capitalGapSameFaction + "\n" + "Guaranteed capitals: blocks between a region capital and an ordinary town of the same faction.").defineInRange("capital_gap_same_faction", capitalGapSameFaction, 0, 1440);
		capitalGapOtherFactionValue = config.comment("Default=" + capitalGapOtherFaction + "\n" + "Guaranteed capitals: blocks between a region capital and an ordinary town of another faction or of none.").defineInRange("capital_gap_other_faction", capitalGapOtherFaction, 0, 1440);
		chunkClusterValueValue = dbl("chunk_cluster_value", chunkClusterValue, "Default=" + chunkClusterValue + "\n" + "Accepts values greater than 0.\n" + "Determines how many cluster value points a chunk can hold.");
		spawnProtectionRangeValue = integer("spawn_protection_radius", spawnProtectionRange, "Default=" + spawnProtectionRange + "\n" + "Determines the area around the central spawn coordinate that will be excluded from random structure generation.");
		townClosestDistanceValue = integer("town_min_distance", townClosestDistance, "Default=" + townClosestDistance + "\n" + "Minimum distance between towns.");
		townGenerationChanceValue = dbl("town_generation_chance", townGenerationChance, "Default=" + townGenerationChance + "\n" + "Accepts values between 0 and 1.\n" + "Determines the chance that a town will be attempted to be generated in any given chunk.");
		townSearchHeightDropValue = integer("town_search_height_drop", townSearchHeightDrop, "Default=" + townSearchHeightDrop + "\n" + "How many blocks a chunk may lie below the spot a town search starts from and still become part of the town area (the area is levelled when the town is built).\n" + "The original mod used 3; modern terrain is rougher, with 3 towns almost never find room.");
		townSearchWaterFractionValue = dbl("town_search_water_fraction", townSearchWaterFraction, "Default=" + townSearchWaterFraction + "\n" + "Accepts values between 0 and 1.\n" + "Share of a chunk that may be deep water (rivers, ponds) and still become part of a town area; the water is filled in when the town is built.\n" + "The original mod used 0.");
		townSearchRoughFractionValue = dbl("town_search_rough_fraction", townSearchRoughFraction, "Default=" + townSearchRoughFraction + "\n" + "Accepts values between 0 and 1.\n" + "Share of the chunks of a town area that may be too low, too high or under water; they are cut down or filled in when the town is built.\n" + "The original mod used 0 (every chunk had to fit). Lower values give fewer towns on flatter ground.");
		gateVerticalWoodenMaxHealthValue = integer("gate_vertical_wooden_max_health", gateVerticalWoodenMaxHealth, "Default=" + gateVerticalWoodenMaxHealth + "\n" + "Determines the max health of vertical wooden gates.");
		gateVerticalIronMaxHealthValue = integer("gate_vertical_iron_max_health", gateVerticalIronMaxHealth, "Default=" + gateVerticalIronMaxHealth + "\n" + "Determines the max health of vertical iron gates.");
		gateSingleWoodMaxHealthValue = integer("gate_single_wood_max_health", gateSingleWoodMaxHealth, "Default=" + gateSingleWoodMaxHealth + "\n" + "Determines the max health of single slide wooden gates.");
		gateSingleIronMaxHealthValue = integer("gate_single_iron_max_health", gateSingleIronMaxHealth, "Default=" + gateSingleIronMaxHealth + "\n" + "Determines the max health of single slide iron gates.");
		gateDoubleWoodMaxHealthValue = integer("gate_double_wood_max_health", gateDoubleWoodMaxHealth, "Default=" + gateDoubleWoodMaxHealth + "\n" + "Determines the max health of double slide wooden gates.");
		gateDoubleIronMaxHealthValue = integer("gate_double_iron_max_health", gateDoubleIronMaxHealth, "Default=" + gateDoubleIronMaxHealth + "\n" + "Determines the max health of double slide iron gates.");
		drawbridgeMaxHealthValue = integer("drawbridge_max_health", drawbridgeMaxHealth, "Default=" + drawbridgeMaxHealth + "\n" + "Determines the max health of drawbridges.");
		collectWorldGenStatisticsValue = config.comment("If true worldgen statistics are collected.").define("collect_worldgen_statistics", collectWorldGenStatistics);
		capitalHallsEnabledValue = config.comment("Default=" + capitalHallsEnabled + "\n" + "Walled faction towns (the capitals) get a capital hall: when the town generates, and in towns generated before\n" + "(placed at the town centre when a player first walks in).\n" + "If disabled, no capital hall is placed; halls already standing stay.").define("capital_halls_enabled", capitalHallsEnabled);
		structureBiomesModFillValue = config.comment("Default=" + structureBiomesModFill + "\n" + "A structure template that lists vanilla biomes may also generate in biomes of other mods of the same kind\n" + "(the same category and climate biome tags, for example c:is_swamp). Vanilla biomes are never added.\n" + "Biome names that do not exist in the game are filled by kind from registry/structure/substitutions.json either way.\n" + "Read when the server starts and on /awstructure reload.").define("structure_biomes_mod_fill", structureBiomesModFill);
		contentMappingEnabledValue = config.comment("Default=" + contentMappingEnabled + "\n" + "Blocks, items and entities of structure templates that do not exist in the game take the same mod's renamed or\n" + "successor id from registry/structure/content_map.json, when that id exists. Ids that exist are never changed.\n" + "If disabled, they are skipped as before (air, an empty stack, no entity).\n" + "Blocks and entities: read when the server starts and on /awstructure reload. Items: read when the templates load (restart).").define("content_mapping_enabled", contentMappingEnabled);
		contentLootFillValue = config.comment("Default=" + contentLootFill + "\n" + "Chest slots of structure templates whose item is from a mod that is not installed (and has no renamed id) are\n" + "filled when the chest is placed, from one roll of a loot table: the faction table of the structure's faction\n" + "(ancientwarfare:chests/<faction>), else minecraft:chests/simple_dungeon. The roll goes through the loot modifiers\n" + "of the installed pack and can give anything of value. Survival builds leave these slots empty.\n" + "If disabled, such a slot takes a plain stand-in of the item's kind as before. Read when a chest is placed.").define("content_loot_fill", contentLootFill);
		contentModPriorityValue = config.comment("Default=[] (a seeded pick)\n" + "Blocks of structure templates whose mod is not installed and that have no tier 1 id take a stand-in of another\n" + "current mod (tier 2) or a vanilla one (tier 3) from registry/structure/content_map.json, picked once per structure\n" + "(once per town). When several mods could fill a block, the first mod of this list that is installed wins;\n" + "with none listed, the pick is seeded from the world seed and the structure's position.\n" + "For example [\"supplementaries\", \"quark\"]. Read when a structure is placed.").defineListAllowEmpty("content_mod_priority", java.util.List.of(), () -> "", o -> o instanceof String);
		contentSizeMarginValue = config.comment("Default=" + contentSizeMargin + "\n" + "Creatures of structure templates whose mod is not installed take a stand-in only when it is no larger than the old\n" + "creature: this many blocks wider or taller are still allowed. 0 = the strict check (never larger).\n" + "Read when the server starts and on /awstructure reload.").defineInRange("content_size_margin", contentSizeMargin, 0.0, 2.0);
		config.pop();

		config.push("improvements");
		budgetedPlacementValue = config.comment("Budgeted structure placement\nDefault=" + budgetedPlacement + "\n" + "The original mod places a whole structure in one server tick (world generation, towns, the creative structure builder,\n" + "the build command); a large template stops the server for several seconds.\n" + "With this on, those structures are placed over several ticks, at most placement_ms_per_tick milliseconds per tick,\n" + "in the same order and with the same result; so are the terrain preparation of a town (biome, borders, levelling)\n" + "and the clearing / levelling / filling of a world generation structure's validator. Structures appear over a few seconds.\n" + "Set to false for the original behaviour.").define("budgeted_placement", budgetedPlacement);
		placementMsPerTickValue = config.comment("Milliseconds per tick for budgeted placement\nDefault=" + placementMsPerTick + "\n" + "Server tick time spent on placing queued structures per tick, shared by all structures waiting to be built\n" + "(a tick is 50 ms). Only used with budgeted_placement on.").defineInRange("placement_ms_per_tick", placementMsPerTick, 1, 1000);
		backgroundAttemptChunksValue = config.comment("Background chunk preparation for world generation attempts\nDefault=" + backgroundAttemptChunks + "\n" + "The original mod reads the terrain of a structure attempt (spawn height, the border of the structure) and of a town\n" + "search at once, so chunks that do not exist yet are generated on the server thread inside the attempt: single ticks\n" + "of up to several seconds. With this on, an attempt waits until Minecraft's\n" + "chunk workers have generated the terrain it will read, and town searches get the heights of chunks that are not\n" + "generated yet from a background thread; then the attempt reads that terrain as it\n" + "is, without loading the chunks fully first. An attempt that has waited 20 s lets the others go first, and after five\n" + "such turns it is given up. Attempts that still wait when the server stops continue at the next start.\n" + "Set to false for the original behaviour.").define("background_attempt_chunks", backgroundAttemptChunks);
		config.pop();

		config.push(serverOptions);
		enableWorldGenValue = config.comment("Default=" + enableWorldGen + "\n" + "Enable or disable world generation entirely.").define("enable_world_generation", enableWorldGen);
		config.pop();

		config.comment("Settings that effect the generation of vanilla villages.\nCurrently there are no village-generation options.").push(villageGenCategory).pop();
		config.comment("Entities that will not show up in the Mob Spawner Placer entity selection list.\nAdd any mobs here that will crash if spawned via the vanilla mob-spawner (usually complex NBT-defined entities).").push(excludedEntitiesCategory);
		excludedEntitiesValue = list("excluded_entities", "entity ids");
		config.pop();
		config.comment("Blocks that should be skipped/ignored during world gen -- should list all plant blocks/logs/foliage").push(worldGenBlocks);
		skippableBlocksValue = list("skippable_blocks", "block ids");
		config.pop();
		config.comment("List of target blocks that structures and towns can spawn on in addition to materials that are automatically valid.").push(targetBlocks);
		targetBlocksValue = list("target_blocks", "List of blocks that are valid");
		config.pop();
		config.comment("List of blocks that the structure scanner will completely ignore.\nWhenever these blocks are encountered the template will instead be filled with a hard-air rule.").push(scanSkippedBlocks);
		scannerSkippedBlocksValue = list("scanner_skipped_blocks", "Blocks TO be skipped by structure scanner");
		config.pop();
		config.comment("List of loot tables that should be excluded from loot chest placer GUI.\nLoot table names must be specified as fully-qualified name.").push(excludedLootTables);
		lootTableExclusionsValue = list("excluded_loot_tables", "loot table ids");
		config.pop();
	}

	@Override
	protected void loadValues() {
		templateExtension = templateExtensionValue.get();
		enableStructureGeneration = enableStructureGenerationValue.get();
		enableTownGeneration = enableTownGenerationValue.get();
		capitalHallsEnabled = capitalHallsEnabledValue.get();
		structureBiomesModFill = structureBiomesModFillValue.get();
		contentMappingEnabled = contentMappingEnabledValue.get();
		contentLootFill = contentLootFillValue.get();
		contentModPriority = java.util.List.copyOf(contentModPriorityValue.get());
		contentSizeMargin = contentSizeMarginValue.get();
		loadDefaultPack = loadDefaultPackValue.get();
		randomGenerationChance = (float) (double) randomGenerationChanceValue.get();
		structureMaxUnderfillDepth = structureMaxUnderfillDepthValue.get();
		structureMaxOverhead = structureMaxOverheadValue.get();
		structureMinBlendBorder = structureMinBlendBorderValue.get();
		structureMinDistance = structureMinDistanceValue.get();
		capitalRegionsEnabled = capitalRegionsEnabledValue.get();
		capitalRegionSize = capitalRegionSizeValue.get();
		capitalRegionBuildTries = capitalRegionBuildTriesValue.get();
		capitalGapSameFaction = capitalGapSameFactionValue.get();
		capitalGapOtherFaction = capitalGapOtherFactionValue.get();
		chunkClusterValue = (float) (double) chunkClusterValueValue.get();
		spawnProtectionRange = spawnProtectionRangeValue.get();
		enableWorldGen = enableWorldGenValue.get();
		townClosestDistance = townClosestDistanceValue.get();
		townGenerationChance = (float) (double) townGenerationChanceValue.get();
		townSearchHeightDrop = townSearchHeightDropValue.get();
		townSearchWaterFraction = (float) (double) townSearchWaterFractionValue.get();
		townSearchRoughFraction = (float) (double) townSearchRoughFractionValue.get();
		gateVerticalWoodenMaxHealth = gateVerticalWoodenMaxHealthValue.get();
		gateVerticalIronMaxHealth = gateVerticalIronMaxHealthValue.get();
		gateSingleWoodMaxHealth = gateSingleWoodMaxHealthValue.get();
		gateSingleIronMaxHealth = gateSingleIronMaxHealthValue.get();
		gateDoubleWoodMaxHealth = gateDoubleWoodMaxHealthValue.get();
		gateDoubleIronMaxHealth = gateDoubleIronMaxHealthValue.get();
		drawbridgeMaxHealth = drawbridgeMaxHealthValue.get();
		collectWorldGenStatistics = collectWorldGenStatisticsValue.get();
		budgetedPlacement = budgetedPlacementValue.get();
		placementMsPerTick = placementMsPerTickValue.get();
		backgroundAttemptChunks = backgroundAttemptChunksValue.get();
		lootTableExclusions = new HashSet<>(lootTableExclusionsValue.get());
		skippableWorldGenBlocks = new HashSet<>(skippableBlocksValue.get());
		worldGenTargetBlocks = new HashSet<>(targetBlocksValue.get());
		scannerSkippedBlocks = new HashSet<>(scannerSkippedBlocksValue.get());
		excludedSpawnerEntities = new HashSet<>(excludedEntitiesValue.get());
	}

	public static void logSkippableBlocksCoveredByMaterial() {
		skippableWorldGenBlocks.stream().filter(b -> BuiltInRegistries.BLOCK.getOptional(net.minecraft.resources.ResourceLocation.tryParse(b))
						.map(block -> isSkippableMaterial(block.defaultBlockState())).orElse(false))
				.forEach(b -> AncientWarfareStructure.LOG.info("Skippable block already covered by material: {}", b));
	}

	public static boolean isValidTargetBlock(BlockState state) {
		//noinspection ConstantConditions
		return isValidTargetMaterial(state) || worldGenTargetBlocks.contains(BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString());
	}

	/* 1.12 Material GRASS, GROUND, ROCK, SNOW, ICE, PACKED_ICE, SAND, WATER */
	public static boolean isValidTargetMaterial(BlockState state) {
		return state.is(BlockTags.DIRT) || state.is(Blocks.FARMLAND) || state.is(Blocks.DIRT_PATH) || state.is(Blocks.CLAY) || state.is(Blocks.GRAVEL)
				|| state.is(BlockTags.BASE_STONE_OVERWORLD) || state.is(BlockTags.BASE_STONE_NETHER) || state.is(BlockTags.STONE_ORE_REPLACEABLES)
				|| state.is(BlockTags.DEEPSLATE_ORE_REPLACEABLES) || state.is(BlockTags.MINEABLE_WITH_PICKAXE) && state.isCollisionShapeFullBlock(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, net.minecraft.core.BlockPos.ZERO) && !state.is(BlockTags.ICE)
				|| state.is(BlockTags.SNOW) || state.is(BlockTags.ICE) || state.is(BlockTags.SAND) || state.getFluidState().is(FluidTags.WATER) && state.liquid();
	}

	/* a snow layer on leaves, logs or other skippable blocks (vanilla snows on tree tops) is not ground, on real ground it is */
	public static boolean isSnowOnSkippable(BlockState state, BlockState below) {
		return state.is(Blocks.SNOW) && isSkippable(below);
	}

	public static boolean isSkippable(BlockState state) {
		//noinspection ConstantConditions
		return isSkippableMaterial(state) || skippableWorldGenBlocks.contains(BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString());
	}

	/* 1.12 Material AIR, PLANTS, VINE, LEAVES, WOOD, GOURD, CACTUS (leaves: the tag, or any LeavesBlock a mod left out of it) */
	public static boolean isSkippableMaterial(BlockState state) {
		Block block = state.getBlock();
		return state.isAir() || block instanceof BushBlock || state.is(BlockTags.REPLACEABLE_BY_TREES) && !state.liquid() || state.is(BlockTags.FLOWERS) || state.is(BlockTags.SAPLINGS) || state.is(BlockTags.CROPS)
				|| block instanceof VineBlock || state.is(BlockTags.CAVE_VINES) || state.is(BlockTags.LEAVES) || block instanceof LeavesBlock
				|| state.is(BlockTags.LOGS) || state.is(BlockTags.PLANKS) || state.is(BlockTags.MINEABLE_WITH_AXE) && state.ignitedByLava()
				|| state.is(Blocks.PUMPKIN) || state.is(Blocks.CARVED_PUMPKIN) || state.is(Blocks.JACK_O_LANTERN) || state.is(Blocks.MELON)
				|| block instanceof CactusBlock || state.is(Blocks.SUGAR_CANE) || state.is(Blocks.BAMBOO);
	}

	public static boolean shouldSkipScan(Block block) {
		return scannerSkippedBlocks.contains(BuiltInRegistries.BLOCK.getKey(block).toString());
	}

	public static boolean withinProtectionRange(double dist) {
		return dist < spawnProtectionRange * spawnProtectionRange;
	}
}
