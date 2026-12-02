package net.shadowmage.ancientwarfare.npc.config;

import net.minecraft.world.level.Level;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.event.config.ModConfigEvent;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.shadowmage.ancientwarfare.core.config.ModConfiguration;
import net.shadowmage.ancientwarfare.npc.AncientWarfareNPC;
import net.shadowmage.ancientwarfare.npc.registry.FactionDefinition;
import net.shadowmage.ancientwarfare.npc.registry.FactionRegistry;

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/*
 * Port notes:
 * - file config/ancientwarfare-npc.toml (COMMON spec) holds the 1.12 "01_shared_settings" and "02_server_settings"
 *   options with the 1.12 names and defaults.
 * - The 1.12 "03_client_settings" options live in a second, CLIENT spec (config/ancientwarfare-npc-client.toml)
 *   registered from this class. They are plain static booleans now (1.12: forge Property objects read by the client
 *   code with getBoolean()); the options GUI changes them through setClientOption(name, value).
 * - 1.12 had two more files whose keys grew at runtime (AncientWarfareNpcFood.cfg: one int per item id,
 *   AncientWarfareNpcFactionStandings.cfg: "<faction>.starting_faction_standing"). A ModConfigSpec cannot grow keys,
 *   so both are string lists in the COMMON spec: "01_food_settings.food_values" = ["<item id>=<ticks>", ...] and
 *   "01_faction_settings.starting_faction_standings" = ["<faction>=<standing>", ...]; a faction that is not listed
 *   uses the default of the faction registry (what 1.12 wrote into the file as the default).
 * - getFoodValue: ItemFood.getHealAmount / getSaturationModifier -> FoodProperties.nutrition() and
 *   saturation() / (nutrition() * 2) (1.21 stores the resulting saturation, not the modifier).
 * - Fields without a config entry in 1.12 (npcDefaultUpkeepWithdraw, npcAIDebugMode) are
 *   kept as they were.
 */
public class AWNPCStatics extends ModConfiguration {

	/* ********************************************SHARED SETTINGS************************************************ */
	public static int npcActionRange = 3;
	public static boolean repackCreativeOnly = false;
	public static boolean persistOrdersOnDeath = true;

	/* ********************************************SERVER SETTINGS************************************************ */
	public static int maxNpcLevel = 10; // Deprecated
	public static int maxNpcWorkerLevel = 10;
	public static int maxNpcCombatLevel = 10;
	public static int npcXpFromWork = 1;
	public static int npcXpFromTrade = 1;
	public static int npcXpFromAttack = 1;
	public static int npcXpFromKill = 5;
	public static int npcXpFromMoveItem = 1;
	public static int npcWorkTicks = 50;
	public static int npcDefaultUpkeepWithdraw = 6000;//5 minutes
	public static boolean npcAllowUpkeepAnyInventory = true;
	//improvements over the 1.12 behaviour (not baseline); each can be switched back to the original behaviour
	public static boolean improvedPathReuse = true;
	public static boolean improvedSkipUnreachableWorksites = true;
	public static boolean improvedMedicTriage = true;
	public static boolean improvedMedicHealScales = true;
	public static boolean improvedMedicStaysNear = true;
	public static boolean improvedUpkeepCounting = true;
	public static boolean improvedNpcLevelEditor = true;
	/* ticks between an owned archer's shots when it has no real arrow (quiver and off hand empty); 35 = the original rate */
	public static int npcUnsuppliedArcherDelay = 50;
	/* the population cap (section "population") */
	public static boolean conquestEnabled = true;
	public static int townNpcCapBase = 50;
	public static int conquestNpcPerClaim = 50;
	public static int townNpcCapMax = 1000;
	public static int noConquestNpcCap = 1000;
	public static List<Integer> conquestValueSteps = List.of(50, 100, 200);
	public static List<Integer> conquestValueWorth = List.of(1, 2, 3);
	public static int populationCheckMinutes = 10;
	public static int populationForgetDays = 0;
	/* reach by conquest: the town hall range's top grows from town_hall_max_range */
	public static int conquestReachPerClaim = 10;
	public static int townReachMax = 300;
	public static int noConquestReach = 100;
	/* the town hall's structures tab lists unclaimed structures within this many blocks */
	public static int scoutReportRadius = 1000;
	public static int capitalBonus = 1;
	public static int townMaxRange = 100;
	public static int townUpdateFreq = 100; //5 second broadcast frequency
	public static boolean npcAIDebugMode = false;
	public static double archerRange = 60.0;
	public static boolean vanillaEquipmentDropRate = true;
	public static double npcLevelDamageMultiplier = 0.05;//damage bonus per npc level.  @ level 10 they do 2x the damage as at lvl 0

	/*
	 * Progression redesign, tiers (see NpcTiers). The cap factor list holds tiers 2, 3 and 4; tier 1 uses the 1.0 keys
	 * and multiplier 1. Level caps x 2, 3, 4; "keep what you earned": one
	 * step multiplier per tier (1.25, compounding) and banked levels. Promotion offered from level 10.
	 */
	public static int promotionOfferLevel = 10;
	public static List<Integer> tierLevelCapFactors = List.of(2, 3, 4);
	public static double tierStepMultiplier = 1.25D;
	/* promotion cost (NpcPromotionCost): player XP levels for tiers 2, 3, 4; item lists per tier; where items may come from */
	public static List<Integer> promotionXpLevels = List.of(5, 10, 0);
	public static List<String> promotionItemsTier2 = List.of();
	public static List<String> promotionItemsTier3 = List.of("soldier=1*minecraft:iron_sword,2*#c:ingots/gold", "archer=1*minecraft:bow,2*#c:ingots/gold",
			"medic=1*minecraft:iron_axe,2*#c:ingots/gold", "commander=1*ancientwarfare:iron_command_baton,2*#c:ingots/gold",
			"farmer=1*minecraft:iron_hoe,2*#c:ingots/gold", "lumberjack=1*minecraft:iron_axe,2*#c:ingots/gold",
			"miner=1*minecraft:iron_pickaxe,2*#c:ingots/gold", "craftsman=1*ancientwarfare:iron_hammer,2*#c:ingots/gold", "*=3*#c:ingots/gold");
	public static List<String> promotionItemsTier4 = List.of();
	public static String promotionPayFrom = "inventory_then_warehouse";
	/* capital recruits (NpcRecruits): on or off, and the four combat profiles (health x, melee damage x, armour +,
	 * speed x, ranged damage x) */
	public static boolean capitalRecruitsEnabled = true;
	public static final List<Double> RECRUIT_KNIGHT_DEFAULT = List.of(1.15D, 1.0D, 4.0D, 1.0D, 1.0D);
	public static final List<Double> RECRUIT_WARBAND_DEFAULT = List.of(1.0D, 1.15D, 0.0D, 1.10D, 1.0D);
	public static final List<Double> RECRUIT_WIZARD_DEFAULT = List.of(1.0D, 1.0D, 0.0D, 1.05D, 1.20D);
	public static final List<Double> RECRUIT_SAPPER_DEFAULT = List.of(1.10D, 1.0D, 3.0D, 1.0D, 1.0D);
	public static List<Double> recruitKnight = RECRUIT_KNIGHT_DEFAULT;
	public static List<Double> recruitWarband = RECRUIT_WARBAND_DEFAULT;
	public static List<Double> recruitWizard = RECRUIT_WIZARD_DEFAULT;
	public static List<Double> recruitSapper = RECRUIT_SAPPER_DEFAULT;
	/* recruit abilities: the global switch, each ability's switch and cooldown (seconds), the Sapper's charge */
	public static boolean recruitAbilitiesEnabled = true;
	public static boolean knightChallengeEnabled = true;
	public static int knightChallengeCooldown = 30;
	public static boolean warbandChargeEnabled = true;
	public static int warbandChargeCooldown = 15;
	public static boolean wizardHexEnabled = true;
	public static int wizardHexCooldown = 12;
	/* the Wizard's Ars Nouveau spell (used only when Ars Nouveau is loaded) */
	public static final List<String> WIZARD_ARS_ATTACK_DEFAULT = List.of("ars_nouveau:glyph_projectile", "ars_nouveau:glyph_harm");
	public static final List<String> WIZARD_ARS_HEAL_DEFAULT = List.of("ars_nouveau:glyph_self", "ars_nouveau:glyph_heal");
	public static boolean wizardArsEnabled = true;
	public static List<String> wizardArsAttackGlyphs = WIZARD_ARS_ATTACK_DEFAULT;
	public static List<String> wizardArsHealGlyphs = WIZARD_ARS_HEAL_DEFAULT;
	public static double wizardArsHealBelow = 0.5D;
	public static int wizardArsCooldownBase = 6;
	public static int wizardArsCooldownPerCost = 1;
	/* counts config loads: the Ars spells are built again after each */
	public static volatile int wizardArsLoads;
	public static boolean sapperChargeEnabled = true;
	public static int sapperChargeCooldown = 20;
	public static double sapperChargePower = 2.0D;
	public static boolean sapperChargeBreaksBlocks = false;
	public static boolean sapperChargeFire = false;
	public static final int ABILITY_COOLDOWN_MIN = 5, ABILITY_COOLDOWN_MAX = 600;
	public static final double SAPPER_POWER_MIN = 0.5D, SAPPER_POWER_MAX = 4.0D;
	/* what a capital hall asks for one recruit spawner, per unit word (promotion item format), and where it may come from */
	public static final List<String> RECRUIT_COSTS_DEFAULT = List.of(
			"knight=1*minecraft:iron_sword,1*minecraft:shield,4*#c:ingots/gold,1*#ancientwarfare:food_bundle",
			"warband=1*minecraft:iron_axe,4*#c:ingots/gold,1*#ancientwarfare:food_bundle",
			"wizard=1*minecraft:bow,8*#c:gems/lapis,4*#c:ingots/gold,1*#ancientwarfare:food_bundle",
			"sapper=1*minecraft:iron_sword,1*minecraft:shield,8*#c:gunpowders,4*#c:ingots/gold,1*#ancientwarfare:food_bundle");
	public static List<String> recruitCosts = RECRUIT_COSTS_DEFAULT;
	public static String recruitPayFrom = "inventory_then_warehouse";
	/* server lists on top of the shipped target lists (TargetOverrides) */
	public static List<String> extraHostileMobs = List.of();
	public static List<String> ignoredMobs = List.of();

	/* ********************************************CLIENT SETTINGS************************************************ */
	public static boolean loadDefaultSkinPack = true;

	public static boolean renderAI = true;
	public static boolean renderWorkPoints = true;
	public static boolean renderFriendlyNames = false;
	public static boolean renderHostileNames = false;
	public static boolean renderFriendlyHealth = true;
	public static boolean renderHostileHealth = true;
	public static boolean renderTeamColors = true;

	/* names of the client options, as used by setClientOption / getClientOption (the 1.12 config keys) */
	public static final String RENDER_AI = "render_npc_ai";
	public static final String RENDER_WORK_POINTS = "render_work_points";
	public static final String RENDER_FRIENDLY_NAMES = "render_friendly_nameplates";
	public static final String GLANCE_OVERLAY = "glance_overlay";
	public static boolean glanceOverlay = true;

	/* the command wheel's "On pick" switch: true = a pick runs at once and becomes the mode; false = it only sets the mode */
	/* the relaid screens in the light, vanilla-like look (core/gui/theme/Theme.classicScreens) */
	public static final String CLASSIC_SCREENS = "classic_screens";
	public static final String BATON_PICK_RUNS = "baton_pick_runs";
	public static boolean batonPickRuns = true;
	/* town borders: this player's switch (town hall screen tile and key), kept in the client config */
	public static final String RENDER_TOWN_BOUNDS = "render_town_bounds";
	public static boolean renderTownBounds = false;

	public static void setRenderTownBounds(boolean on) {
		renderTownBounds = on;
		CLIENT_VALUES.get(RENDER_TOWN_BOUNDS).set(on);
		CLIENT_VALUES.get(RENDER_TOWN_BOUNDS).save(); //set() alone does not write the toml file
	}

	public static void setBatonPickRuns(boolean runs) {
		batonPickRuns = runs;
		CLIENT_VALUES.get(BATON_PICK_RUNS).set(runs);
		CLIENT_VALUES.get(BATON_PICK_RUNS).save(); //set() alone does not write the toml file
	}

	/* UI prototype: the toggle key writes the client config */
	public static void setGlanceOverlay(boolean on) {
		glanceOverlay = on;
		CLIENT_VALUES.get(GLANCE_OVERLAY).set(on);
		CLIENT_VALUES.get(GLANCE_OVERLAY).save(); //set() alone does not write the toml file
	}
	public static final String RENDER_HOSTILE_NAMES = "render_hostile_nameplates";
	public static final String RENDER_FRIENDLY_HEALTH = "render_friendly_health";
	public static final String RENDER_HOSTILE_HEALTH = "render_hostile_health";
	public static final String RENDER_TEAM_COLORS = "render_team_colors";
	public static final String LOAD_DEFAULT_SKIN_PACK = "load_default_skin_pack";

	/* ********************************************FOOD SETTINGS************************************************ */
	private static final String foodSettings = "01_food_settings";
	private static final Map<String, Integer> foodValues = new HashMap<>();
	private static int foodMultiplier = 350;

	static {
		//1.12 defaults, valid until the config file is loaded
		foodValues.put("minecraft:apple", 3000);
		foodValues.put("minecraft:mushroom_stew", 4500);
		foodValues.put("minecraft:rotten_flesh", 0);
		foodValues.put("minecraft:poisonous_potato", 0);
		foodValues.put("minecraft:spider_eye", 0);
	}

	/* ********************************************FACTION STARTING VALUE SETTINGS************************************************ */
	private static final String factionSettings = "01_faction_settings";
	private static final Map<String, Integer> factionStartingStandings = new HashMap<>();

	/*
	 * spec values (no initializers: they are assigned from the super constructor)
	 */
	private ModConfigSpec.IntValue maxNpcLevelValue;
	private ModConfigSpec.IntValue maxNpcWorkerLevelValue;
	private ModConfigSpec.IntValue maxNpcCombatLevelValue;
	private ModConfigSpec.IntValue npcXpFromAttackValue;
	private ModConfigSpec.IntValue npcXpFromKillValue;
	private ModConfigSpec.DoubleValue npcLevelDamageMultiplierValue;
	private ModConfigSpec.IntValue npcXpFromTradeValue;
	private ModConfigSpec.IntValue npcXpFromWorkValue;
	private ModConfigSpec.IntValue npcXpFromMoveItemValue;
	private ModConfigSpec.IntValue npcWorkTicksValue;
	private ModConfigSpec.BooleanValue npcAllowUpkeepAnyInventoryValue;
	private ModConfigSpec.BooleanValue improvedPathReuseValue;
	private ModConfigSpec.BooleanValue improvedSkipUnreachableWorksitesValue;
	private ModConfigSpec.BooleanValue improvedMedicTriageValue;
	private ModConfigSpec.BooleanValue improvedMedicHealScalesValue;
	private ModConfigSpec.BooleanValue improvedMedicStaysNearValue;
	private ModConfigSpec.BooleanValue improvedUpkeepCountingValue;
	private ModConfigSpec.BooleanValue improvedNpcLevelEditorValue;
	private ModConfigSpec.IntValue npcUnsuppliedArcherDelayValue;
	private ModConfigSpec.IntValue promotionOfferLevelValue;
	private ModConfigSpec.ConfigValue<List<? extends Integer>> tierLevelCapFactorsValue;
	private ModConfigSpec.ConfigValue<List<? extends Integer>> promotionXpLevelsValue;
	private ModConfigSpec.ConfigValue<List<? extends String>> promotionItemsTier2Value;
	private ModConfigSpec.ConfigValue<List<? extends String>> promotionItemsTier3Value;
	private ModConfigSpec.ConfigValue<List<? extends String>> promotionItemsTier4Value;
	private ModConfigSpec.ConfigValue<String> promotionPayFromValue;
	private ModConfigSpec.BooleanValue capitalRecruitsEnabledValue;
	private ModConfigSpec.ConfigValue<List<? extends Number>> recruitKnightValue;
	private ModConfigSpec.ConfigValue<List<? extends Number>> recruitWarbandValue;
	private ModConfigSpec.ConfigValue<List<? extends Number>> recruitWizardValue;
	private ModConfigSpec.ConfigValue<List<? extends Number>> recruitSapperValue;
	private ModConfigSpec.ConfigValue<List<? extends String>> recruitCostsValue;
	public ModConfigSpec.BooleanValue recruitAbilitiesEnabledValue;
	public ModConfigSpec.BooleanValue knightChallengeEnabledValue;
	public ModConfigSpec.IntValue knightChallengeCooldownValue;
	public ModConfigSpec.BooleanValue warbandChargeEnabledValue;
	public ModConfigSpec.IntValue warbandChargeCooldownValue;
	public ModConfigSpec.BooleanValue wizardHexEnabledValue;
	public ModConfigSpec.IntValue wizardHexCooldownValue;
	public ModConfigSpec.BooleanValue wizardArsEnabledValue;
	private ModConfigSpec.ConfigValue<List<? extends String>> wizardArsAttackGlyphsValue;
	private ModConfigSpec.ConfigValue<List<? extends String>> wizardArsHealGlyphsValue;
	public ModConfigSpec.DoubleValue wizardArsHealBelowValue;
	public ModConfigSpec.IntValue wizardArsCooldownBaseValue;
	public ModConfigSpec.IntValue wizardArsCooldownPerCostValue;
	public ModConfigSpec.BooleanValue sapperChargeEnabledValue;
	public ModConfigSpec.IntValue sapperChargeCooldownValue;
	public ModConfigSpec.DoubleValue sapperChargePowerValue;
	public ModConfigSpec.BooleanValue sapperChargeBreaksBlocksValue;
	public ModConfigSpec.BooleanValue sapperChargeFireValue;
	private ModConfigSpec.ConfigValue<String> recruitPayFromValue;
	private ModConfigSpec.BooleanValue conquestEnabledValue;
	private ModConfigSpec.IntValue townNpcCapBaseValue;
	private ModConfigSpec.IntValue conquestNpcPerClaimValue;
	private ModConfigSpec.IntValue townNpcCapMaxValue;
	private ModConfigSpec.IntValue noConquestNpcCapValue;
	private ModConfigSpec.ConfigValue<List<? extends Integer>> conquestValueStepsValue;
	private ModConfigSpec.ConfigValue<List<? extends Integer>> conquestValueWorthValue;
	private ModConfigSpec.IntValue populationCheckMinutesValue;
	private ModConfigSpec.IntValue populationForgetDaysValue;
	private ModConfigSpec.IntValue conquestReachPerClaimValue;
	private ModConfigSpec.IntValue capitalBonusValue;
	private ModConfigSpec.ConfigValue<List<? extends String>> extraHostileMobsValue;
	private ModConfigSpec.ConfigValue<List<? extends String>> ignoredMobsValue;
	private ModConfigSpec.IntValue townReachMaxValue;
	private ModConfigSpec.IntValue noConquestReachValue;
	private ModConfigSpec.IntValue scoutReportRadiusValue;
	private ModConfigSpec.DoubleValue tierStepMultiplierValue;
	private ModConfigSpec.IntValue townMaxRangeValue;
	private ModConfigSpec.IntValue townUpdateFreqValue;
	private ModConfigSpec.DoubleValue archerRangeValue;
	private ModConfigSpec.IntValue npcActionRangeValue;
	private ModConfigSpec.BooleanValue vanillaEquipmentDropRateValue;
	private ModConfigSpec.BooleanValue repackCreativeOnlyValue;
	private ModConfigSpec.BooleanValue persistOrdersOnDeathValue;
	private ModConfigSpec.IntValue foodMultiplierValue;
	private ModConfigSpec.ConfigValue<List<? extends String>> foodValuesValue;
	private ModConfigSpec.ConfigValue<List<? extends String>> factionStandingsValue;

	/*
	 * client spec
	 */
	private static final ModConfigSpec CLIENT_SPEC;
	private static final Map<String, ModConfigSpec.BooleanValue> CLIENT_VALUES = new HashMap<>();
	private static final String CLIENT_FILE_NAME = "ancientwarfare-npc-client.toml";

	static {
		ModConfigSpec.Builder client = new ModConfigSpec.Builder();
		client.comment("Client Options\n" + "Affect only client-side operations.  Many of these options can be set from the in-game Options GUI.\n" + "Server admins can ignore these settings.").push(clientOptions);
		CLIENT_VALUES.put(LOAD_DEFAULT_SKIN_PACK, client.comment("Load Default Skin Pack\nDefault=true\n" + "If true, default skin pack will be loaded.\n" + "If false, default skin pack will NOT be loaded -- you will need to supply your own\n" + "skin packs or all npcs will use the default skin.").define(LOAD_DEFAULT_SKIN_PACK, loadDefaultSkinPack));
		CLIENT_VALUES.put(RENDER_AI, client.define(RENDER_AI, true));
		CLIENT_VALUES.put(RENDER_WORK_POINTS, client.define(RENDER_WORK_POINTS, true));
		CLIENT_VALUES.put(RENDER_FRIENDLY_NAMES, client.define(RENDER_FRIENDLY_NAMES, false));
		CLIENT_VALUES.put(RENDER_HOSTILE_NAMES, client.define(RENDER_HOSTILE_NAMES, false));
		CLIENT_VALUES.put(RENDER_FRIENDLY_HEALTH, client.define(RENDER_FRIENDLY_HEALTH, true));
		CLIENT_VALUES.put(RENDER_HOSTILE_HEALTH, client.define(RENDER_HOSTILE_HEALTH, true));
		CLIENT_VALUES.put(RENDER_TEAM_COLORS, client.define(RENDER_TEAM_COLORS, true));
		CLIENT_VALUES.put(GLANCE_OVERLAY, client.comment("The look-at panel: look at your NPC or worksite to see what it is doing; sneak for more").define(GLANCE_OVERLAY, true));
		CLIENT_VALUES.put(CLASSIC_SCREENS, client.comment("Screens with the new layout (NPC inventory, work order, crop farm) in the light, vanilla-like look instead of the dark one").define(CLASSIC_SCREENS, false));
		CLIENT_VALUES.put(BATON_PICK_RUNS, client.comment("Command wheel: true = a pick runs at once and becomes the baton's mode; false = a pick only sets the mode, and the run key runs it.").define(BATON_PICK_RUNS, true));
		CLIENT_VALUES.put(RENDER_TOWN_BOUNDS, client.comment("Town borders: draw the range of the town halls you may command (within 200 blocks). Switched with the tile on the town hall screen or its key.").define(RENDER_TOWN_BOUNDS, false));
		client.pop();
		CLIENT_SPEC = client.build();
	}

	public AWNPCStatics(String mod) {
		super(mod);
	}

	@Override
	public void register(IEventBus modBus, ModContainer container) {
		super.register(modBus, container);
		container.registerConfig(ModConfig.Type.CLIENT, CLIENT_SPEC, CLIENT_FILE_NAME);
		modBus.addListener((ModConfigEvent.Loading evt) -> onClientConfigEvent(evt));
		modBus.addListener((ModConfigEvent.Reloading evt) -> onClientConfigEvent(evt));
	}

	private static void onClientConfigEvent(ModConfigEvent evt) {
		if (evt.getConfig().getSpec() == CLIENT_SPEC) {
			loadClientValues();
		}
	}

	private static void loadClientValues() {
		loadDefaultSkinPack = CLIENT_VALUES.get(LOAD_DEFAULT_SKIN_PACK).get();
		renderAI = CLIENT_VALUES.get(RENDER_AI).get();
		renderWorkPoints = CLIENT_VALUES.get(RENDER_WORK_POINTS).get();
		renderFriendlyNames = CLIENT_VALUES.get(RENDER_FRIENDLY_NAMES).get();
		renderHostileNames = CLIENT_VALUES.get(RENDER_HOSTILE_NAMES).get();
		renderFriendlyHealth = CLIENT_VALUES.get(RENDER_FRIENDLY_HEALTH).get();
		renderHostileHealth = CLIENT_VALUES.get(RENDER_HOSTILE_HEALTH).get();
		renderTeamColors = CLIENT_VALUES.get(RENDER_TEAM_COLORS).get();
		glanceOverlay = CLIENT_VALUES.get(GLANCE_OVERLAY).get();
		batonPickRuns = CLIENT_VALUES.get(BATON_PICK_RUNS).get();
		renderTownBounds = CLIENT_VALUES.get(RENDER_TOWN_BOUNDS).get();
		net.shadowmage.ancientwarfare.core.gui.theme.Theme.classicScreens = CLIENT_VALUES.get(CLASSIC_SCREENS).get();
	}

	public static ModConfigSpec getClientConfig() {
		return CLIENT_SPEC;
	}

	/*
	 * Port addition for the options GUI (1.12: forge config GUI editing the Property objects): sets and saves one of
	 * the client options (names: the RENDER_... / LOAD_DEFAULT_SKIN_PACK constants). Client side only.
	 */
	public static void setClientOption(String name, boolean value) {
		ModConfigSpec.BooleanValue configValue = CLIENT_VALUES.get(name);
		if (configValue == null) {
			AncientWarfareNPC.LOG.error("Unknown npc client option {}", name);
			return;
		}
		configValue.set(value);
		configValue.save();
		loadClientValues();
	}

	public static boolean getClientOption(String name) {
		ModConfigSpec.BooleanValue configValue = CLIENT_VALUES.get(name);
		return configValue != null && configValue.get();
	}

	@Override
	public void initializeCategories() {
		config.comment("General Options\n" + "Affect both client and server.  These configs must match for client and server, or\n" + "strange and probably BAD things WILL happen.").push(generalOptions).pop();

		config.comment("Server Options\n" + "Affect only server-side operations.  Will need to be set for dedicated servers, and single\n" + "player (or LAN worlds).  Clients playing on remote servers can ignore these settings.").push(serverOptions).pop();

		config.comment("Food Value Options\n" + "The value specified is the number of ticks that the item will feed the NPC for.\n" + "Add a new line for each item. The item type is not checked, and the default multiplier is not applied.\n" + "0 or under will make the item unusable as a food.\n" + "Affect only server-side operations.  Will need to be set for dedicated servers, and single\n" + "player (or LAN worlds).  Clients playing on remote servers can ignore these settings.").push(foodSettings).pop();

		config.comment("Faction Options\n" + "Set starting faction values, and alter the amount of standing gained/lost from player actions.\n" + "Affect only server-side operations.  Will need to be set for dedicated servers, and single\n" + "player (or LAN worlds).  Clients playing on remote servers can ignore these settings.").push(factionSettings).pop();
	}

	@Override
	public void initializeValues() {
		config.push(foodSettings);
		foodMultiplierValue = config.comment("Food items which don't have a custom duration time set will have their nourishing amount multiplied by this number, to get the number of ticks feeding the npc.").defineInRange("food_multiplier", 350, 0, Integer.MAX_VALUE / 10);
		foodValuesValue = config.comment("Food tick durations as \"<item id>=<ticks>\". Default food multiplier included.\n" + "Rotten flesh, poisonous potato and spider eye are rejected foods by default.")
				.defineListAllowEmpty("food_values", Arrays.asList("minecraft:apple=3000", "minecraft:mushroom_stew=4500", "minecraft:rotten_flesh=0", "minecraft:poisonous_potato=0", "minecraft:spider_eye=0"), () -> "", AWNPCStatics::isKeyIntPair);
		config.pop();

		config.push(factionSettings);
		factionStandingsValue = config.comment("Default faction standings for new players joining a game as \"<faction>=<standing>\".\n" + "Less than 0 will be hostile, greater than or equal to zero will be neutral/friendly.\n" + "Players will need to trade with faction-owned traders to improve their standing to become friendly.\n" + "Factions that are not listed use the default of the faction registry.")
				.defineListAllowEmpty("starting_faction_standings", List.of(), () -> "", AWNPCStatics::isKeyIntPair);
		config.pop();

		config.push(serverOptions);
		maxNpcLevelValue = config.comment("[DEPRECATED] Max NPC Level\nDefault=" + maxNpcLevel + "\n" + "How high can NPCs level up?  Npcs gain more health, attack damage, and overall\n" + "improved stats with each level.  Levels can go very high, but higher values may\n" + "result in overpowered NPCs once leveled up.").defineInRange("npc_max_level", maxNpcLevel, Integer.MIN_VALUE, Integer.MAX_VALUE);

		maxNpcWorkerLevelValue = config.comment("Max Worker NPC Level\nDefault=" + maxNpcWorkerLevel + "\n" + "How high Worker can NPCs level up?  Npcs gain more health and overall\n" + "improved stats with each level.  Levels can go very high, but higher values may\n" + "result in overpowered NPCs once leveled up.").defineInRange("npc_worker_max_level", maxNpcWorkerLevel, Integer.MIN_VALUE, Integer.MAX_VALUE);

		maxNpcCombatLevelValue = config.comment("Max Combat NPC Level\nDefault=" + maxNpcCombatLevel + "\n" + "How high Combat can NPCs level up?  Npcs gain more health, attack damage, and overall\n" + "improved stats with each level.  Levels can go very high, but higher values may\n" + "result in overpowered NPCs once leveled up.").defineInRange("npc_combat_max_level", maxNpcCombatLevel, Integer.MIN_VALUE, Integer.MAX_VALUE);

		npcXpFromAttackValue = config.comment("XP Per Attack\nDefault=" + npcXpFromAttack + "\n" + "How much xp should an NPC gain each time they damage but do not kill an enemy?\n" + "Higher values will result in faster npc leveling.\n" + "Applies to both player-owned and faction-based NPCs.").defineInRange("npc_xp_per_attack", npcXpFromAttack, Integer.MIN_VALUE, Integer.MAX_VALUE);

		npcXpFromKillValue = config.comment("XP Per Kill\nDefault=" + npcXpFromKill + "\n" + "How much xp should an NPC gain each time they kill an enemy?\n" + "Higher values will result in faster npc leveling.\n" + "Applies to both player-owned and faction-based NPCs.").defineInRange("npc_xp_per_kill", npcXpFromKill, Integer.MIN_VALUE, Integer.MAX_VALUE);

		npcLevelDamageMultiplierValue = config.comment("NPC damage bonus per npc level\nDefault=" + npcLevelDamageMultiplier + "\n" + "By default at level 10 they do 2x the damage as at lvl 0.\n" + "Higher values will result in more damage.\n" + "Applies to player-owned and faction-based NPCs.").defineInRange("npc_level_damage_multiplier", npcLevelDamageMultiplier, -Double.MAX_VALUE, Double.MAX_VALUE);

		npcXpFromTradeValue = config.comment("XP Per Trade\nDefault=" + npcXpFromTrade + "\n" + "How much xp should an NPC gain each time successfully traded with?\n" + "Higher values will result in faster npc leveling and unlock more trade recipes.\n" + "Applies to both player-owned and faction-based NPCs.").defineInRange("npc_xp_per_trade", npcXpFromTrade, Integer.MIN_VALUE, Integer.MAX_VALUE);

		npcXpFromWorkValue = config.comment("XP Per Work\nDefault=" + npcXpFromWork + "\n" + "How much xp should an NPC gain each time it works at a worksite?\n" + "Higher values will result in faster npc leveling.\n" + "Applies to player-owned NPCs only.").defineInRange("npc_xp_per_work", npcXpFromWork, Integer.MIN_VALUE, Integer.MAX_VALUE);

		npcXpFromMoveItemValue = config.comment("XP Per Courier\nDefault=" + npcXpFromMoveItem + "\n" + "How much xp should an NPC gain each time it moves an item?\n" + "Higher values will result in faster npc leveling.\n" + "Applies to player-owned NPCs only.").defineInRange("npc_xp_per_item_moved", npcXpFromMoveItem, Integer.MIN_VALUE, Integer.MAX_VALUE);

		npcWorkTicksValue = config.comment("Time Between Work Ticks\nDefault=" + npcWorkTicks + "\n" + "How many game ticks should pass between workers' processing work at a work-site.\n" + "Lower values result in more work output, higher values result in less work output.").defineInRange("npc_work_ticks", npcWorkTicks, Integer.MIN_VALUE, Integer.MAX_VALUE);

		npcAllowUpkeepAnyInventoryValue = config.comment("Allow NPC upkeep location at any inventory\nDefault=" + npcAllowUpkeepAnyInventory + "\n" + "By default, the Upkeep Order slip can be used to assign upkeep locations to any valid inventory block.\n" + "If set to false, only Town Hall blocks will be allowed as valid upkeep locations.").define("allow_upkeep_any_inventory", npcAllowUpkeepAnyInventory);

		townMaxRangeValue = config.comment("Town Hall Max Activation Range\nDefault=" + townMaxRange + "\n" + "How many blocks can a Town Hall be away from an NPC, while still detecting their death for possible resurrection.\n" + "This is a maximum, for server efficiency sake. Lower individual values can be setup from each block interaction GUI.\n" + "With conquest, an owner's reach grows from this value by conquest_reach_per_claim per conquest up to town_reach_max.\n"
				+ "A range loaded from a saved town hall is kept above the reach (it can only be lowered), up to the highest of this value,\n"
				+ "town_reach_max, no_conquest_reach and 1000.").defineInRange("town_hall_max_range", townMaxRange, Integer.MIN_VALUE, Integer.MAX_VALUE);

		townUpdateFreqValue = config.comment("Default=" + townUpdateFreq + "\n" + "How many game ticks should pass between Town Hall updates." + "This affect how an NPC can change its selected Town Hall by moving to different places.\n" + "Lower values will make an NPC change its Town Hall faster, but is more costly for a server.\n").defineInRange("town_hall_ticks", townUpdateFreq, Integer.MIN_VALUE, Integer.MAX_VALUE);

		archerRangeValue = config.comment("Archer attack range\nDefault=" + archerRange + "\n" + "Attack range of all archers, except mounted archers who are half of this value.").defineInRange("archer_attack_range", archerRange, -Double.MAX_VALUE, Double.MAX_VALUE);
		config.pop();

		config.push("improvements");
		improvedPathReuseValue = config.comment("Reuse paths\nDefault=true\n" + "The original mod calculates a new path on almost every tick while an NPC walks somewhere.\n" + "With this on, an NPC keeps its path while it still leads to the same place (and is at most 2 seconds old, and the NPC is not stuck).\n" + "After a search that could not reach the place, it searches for that place again only after 1, then 2, then 4 seconds,\n" + "and goes on along the part of the way it found meanwhile.\n" + "Set to false for the original behaviour.").define("reuse_paths", improvedPathReuse);
		improvedSkipUnreachableWorksitesValue = config.comment("Skip unreachable worksites\nDefault=true\n" + "The original mod lets a worker without a work order walk towards the closest worksite forever, even if it cannot get there.\n" + "With this on, a worker that has not come closer for 10 seconds gives that worksite up for a minute and looks for another one.\n" + "Set to false for the original behaviour.").define("skip_unreachable_worksites", improvedSkipUnreachableWorksites);
		improvedMedicTriageValue = config.comment("Medics heal the worst wounded first\nDefault=true\n" + "The original mod makes medics and priests heal the nearest injured NPC or player, however light the wound.\n" + "With this on, they pick the one with the least health left (relative to its maximum) among those in range.\n" + "Set to false for the original behaviour.").define("medic_heals_worst_first", improvedMedicTriage);
		improvedMedicHealScalesValue = config.comment("Medics heal more with level, reach farther with tier\nDefault=true\n" + "The original mod makes a medic heal 0.5 health every second, whatever its level, and only from right next to its patient.\n" + "With this on, a medic's healing grows with its level as a soldier's damage does:\n" + "0.5 x (1 + level x npc_level_damage_multiplier), the level counting the levels it kept from earlier tiers.\n" + "Each tier above the first lets it heal its patient from 1 block farther away (tier 4: 3 blocks), if it can see the patient.\n" + "Faction priests are not changed.\n" + "Set to false for the original behaviour.").define("medic_heal_scales", improvedMedicHealScales);
		improvedMedicStaysNearValue = config.comment("Medics heal first and stay near\nDefault=true\n" + "The original mod lets a medic chase any enemy up to 35 blocks away, leaving the wounded behind.\n" + "With this on, a medic with a hurt ally in range heals before it chases enemies, but fights back when attacked, obeys\n" + "attack orders, and still follows you, answers the alarm and eats first; following you, it heals only those near you.\n" + "It picks enemies by itself only within 6 blocks and does not follow one more than 8 blocks from where it stood, then\n" + "goes back there. Needs a restart (the medic's goals are set when it is created).\n" + "Set to false for the original behaviour.").define("medic_stays_near", improvedMedicStaysNear);
		improvedUpkeepCountingValue = config.comment("Upkeep counts only food that was really taken\nDefault=true\n" + "The original mod has a counting error: when an NPC takes its upkeep from a town hall or another mod inventory,\n" + "one single food item fills its whole food bar, because it keeps counting after the slot is empty.\n" + "(Vanilla chests were counted correctly.) With this on, an NPC only gets the food value of the items it removes.\n" + "Set to false for the original behaviour.").define("upkeep_counts_only_taken_food", improvedUpkeepCounting);
		improvedNpcLevelEditorValue = config.comment("NPC level in the screens\nDefault=true\n" + "The original mod shows the level of an NPC nowhere and has no way to change it.\n" + "With this on, the NPC inventory screen shows the level, and the creative controls screen shows level and experience\n" + "and has steppers for level and tier, applied per click (creative mode only; level 0 to the cap, tier 1 to 4).\n" + "Set to false for the original screens; the server then ignores a level sent by a client.").define("npc_level_editor", improvedNpcLevelEditor);
		npcUnsuppliedArcherDelayValue = config.comment("Ticks between free arrows\nDefault=50\n" + "An owned archer with a real arrow (in its quiver, filled at an armoury, or in its off hand) shoots every 35 ticks and\n" + "uses the arrow up. With none it shoots a free plain arrow every this many ticks, and its bow does not wear.\n" + "Set to 35 for the original rate.").defineInRange("npc_unsupplied_archer_delay", npcUnsuppliedArcherDelay, 1, 200);
		config.pop();

		config.push("tiers");
		promotionOfferLevelValue = config.comment("Promotion offer level\nDefault=" + promotionOfferLevel + "\n" + "Level at which a player's NPC is offered promotion to the next tier (the + button on its screen).\n" + "Separate from the level caps, so a world can keep tier 1 NPCs with very high caps.").defineInRange("promotion_offer_level", promotionOfferLevel, 0, Integer.MAX_VALUE);
		tierLevelCapFactorsValue = config.comment("Level cap of tiers 2, 3, 4 as a multiple of the tier 1 cap (npc_worker_max_level / npc_combat_max_level).\nDefault: 2, 3, 4 (caps 20, 30, 40 with a tier 1 cap of 10). The cap limits the current level, not the banked levels.").defineListAllowEmpty("tier_level_cap_factors", tierLevelCapFactors, () -> 1, o -> o instanceof Integer i && i >= 1);
		tierStepMultiplierValue = config.comment("Tier step\nDefault=" + tierStepMultiplier + "\n" + "Each tier above 1 multiplies max health, attack damage and work effectiveness by this value, compounding\n" + "(1.25: tier 2 x1.25, tier 3 x1.5625, tier 4 x1.953). Levels earned before a promotion are kept (banked) and count\n" + "on top of the current level.").defineInRange("tier_step_multiplier", tierStepMultiplier, 1D, 100D);
		promotionXpLevelsValue = config.comment("Promotion cost in player XP levels\nDefault: 5, 10, 0 (tier 2, tier 3, tier 4)\n"
				+ "The XP levels the NPC's owner pays to promote it to tier 2, 3 and 4 (tier 4 is the later portal fee). A missing entry is 0.\n"
				+ "Creative players promote for free.").defineListAllowEmpty("promotion_xp_levels", promotionXpLevels, () -> 0, o -> o instanceof Integer i && i >= 0);
		String itemsHelp = "Entries \"<class>=<count>*<item id or #tag>,...\", for example \"soldier=1*minecraft:iron_sword,2*#c:ingots/gold\".\n"
				+ "<class> is soldier, archer, medic, commander, farmer, lumberjack, miner, craftsman, or * for every other NPC; count 1 to 64.\n"
				+ "Items must be undamaged, unenchanted and not renamed. Empty: no items. A bad entry is skipped with a warning in the log.";
		promotionItemsTier2Value = config.comment("Promotion cost in items, tier 1 to 2\nDefault: none\n" + itemsHelp).defineListAllowEmpty("promotion_items_tier2", promotionItemsTier2, () -> "", o -> o instanceof String);
		promotionItemsTier3Value = config.comment("Promotion cost in items, tier 2 to 3\nDefault: the class's iron tool or weapon (a bow for archers) and 2 gold ingots; others 3 gold ingots\n" + itemsHelp).defineListAllowEmpty("promotion_items_tier3", promotionItemsTier3, () -> "", o -> o instanceof String);
		promotionItemsTier4Value = config.comment("Promotion cost in items, tier 3 to 4 (kept for the later portal fee; the Promote button stops at tier 3)\nDefault: none\n" + itemsHelp).defineListAllowEmpty("promotion_items_tier4", promotionItemsTier4, () -> "", o -> o instanceof String);
		promotionPayFromValue = config.comment("Where promotion items may come from\nDefault=inventory_then_warehouse\n"
				+ "inventory: the owner's inventory only; inventory_then_warehouse: the inventory first, then the warehouse of an armoury that serves the NPC.")
				.define("promotion_pay_from", promotionPayFrom, o -> "inventory".equals(o) || "inventory_then_warehouse".equals(o));
		config.pop();

		config.push("capital_recruits");
		capitalRecruitsEnabledValue = config.comment("Capital recruits\nDefault=" + capitalRecruitsEnabled + "\n"
				+ "Knight, Warband, Wizard and Sapper: combat NPCs from a capital, each with its own profile below from tier 1.\n"
				+ "Off: recruits already placed keep their kind and fight with their class's numbers (soldier or archer).")
				.define("capital_recruits_enabled", capitalRecruitsEnabled);
		String profileHelp = "Five numbers: health x, melee damage x, armour +, speed x, ranged (arrow) damage x, on top of level and tier\n"
				+ "(arrows: times the tier step). Health, damage and ranged 0.1 to 10, armour 0 to 30, speed 0.5 to 2; a list of another\n"
				+ "length uses the default (one warning in the log).";
		recruitKnightValue = config.comment("Knight (soldier)\nDefault: 1.15, 1.0, 4, 1.0, 1.0\n" + profileHelp)
				.<Number>defineListAllowEmpty("recruit_profile_knight", RECRUIT_KNIGHT_DEFAULT, () -> 1.0D, o -> o instanceof Number);
		recruitWarbandValue = config.comment("Warband (soldier)\nDefault: 1.0, 1.15, 0, 1.10, 1.0\n" + profileHelp)
				.<Number>defineListAllowEmpty("recruit_profile_warband", RECRUIT_WARBAND_DEFAULT, () -> 1.0D, o -> o instanceof Number);
		recruitWizardValue = config.comment("Wizard (archer)\nDefault: 1.0, 1.0, 0, 1.05, 1.20\n" + profileHelp)
				.<Number>defineListAllowEmpty("recruit_profile_wizard", RECRUIT_WIZARD_DEFAULT, () -> 1.0D, o -> o instanceof Number);
		recruitSapperValue = config.comment("Sapper (soldier)\nDefault: 1.10, 1.0, 3, 1.0, 1.0\n" + profileHelp)
				.<Number>defineListAllowEmpty("recruit_profile_sapper", RECRUIT_SAPPER_DEFAULT, () -> 1.0D, o -> o instanceof Number);
		recruitCostsValue = config.comment("Recruit costs\nWhat a capital hall asks for one recruit spawner: one entry per unit, <unit>=<count>*<item or #tag>,...\n"
				+ "Units: knight, warband, wizard, sapper. Up to 6 item kinds, counts 1 to 64. A bad entry is skipped with a warning\n"
				+ "and that unit uses its default; a unit is never free. Only undamaged, unenchanted, not renamed items count.\n"
				+ "Default:\n" + String.join("\n", RECRUIT_COSTS_DEFAULT))
				.defineListAllowEmpty("recruit_costs", RECRUIT_COSTS_DEFAULT, () -> "", o -> o instanceof String);
		recruitPayFromValue = config.comment("Where recruit items may come from\nDefault=inventory_then_warehouse\n"
				+ "inventory: the recruiter's inventory only. inventory_then_warehouse: then the nearest warehouse of the recruiter's team\n"
				+ "whose controller stands inside the capital town (its storage may reach outside the town).")
				.define("recruit_pay_from", recruitPayFrom, o -> "inventory".equals(o) || "inventory_then_warehouse".equals(o));
		recruitAbilitiesEnabledValue = config.comment("Recruit abilities\nDefault=" + recruitAbilitiesEnabled + "\n"
				+ "Each recruit kind has one ability it uses in a fight: Knight Challenge, Warband Charge, Wizard Hex, Sapper Satchel charge.\n"
				+ "Off: no recruit uses its ability; the keys below switch single abilities off.").define("recruit_abilities_enabled", recruitAbilitiesEnabled);
		knightChallengeEnabledValue = config.comment("Knight: Challenge\nDefault=" + knightChallengeEnabled + "\n"
				+ "Mobs within 8 blocks that attack the Knight's allies turn on the Knight (at most 6; never bosses or the entity tag\n"
				+ "ancientwarfare:challenge_immune); the Knight gets Resistance I for 10 seconds.").define("knight_challenge_enabled", knightChallengeEnabled);
		knightChallengeCooldownValue = config.comment("Challenge cooldown\nDefault=" + knightChallengeCooldown + "\n" + "Seconds between two uses, " + ABILITY_COOLDOWN_MIN + " to " + ABILITY_COOLDOWN_MAX + " (a value outside is set to the nearer end).")
				.defineInRange("knight_challenge_cooldown", knightChallengeCooldown, ABILITY_COOLDOWN_MIN, ABILITY_COOLDOWN_MAX);
		warbandChargeEnabledValue = config.comment("Warband: Charge\nDefault=" + warbandChargeEnabled + "\n"
				+ "At a foe 5 to 14 blocks away the Warband runs 40 % faster for 3 seconds; its first swing deals 30 % more damage and\n"
				+ "knocks back harder.").define("warband_charge_enabled", warbandChargeEnabled);
		warbandChargeCooldownValue = config.comment("Charge cooldown\nDefault=" + warbandChargeCooldown + "\n" + "Seconds between two uses, " + ABILITY_COOLDOWN_MIN + " to " + ABILITY_COOLDOWN_MAX + " (a value outside is set to the nearer end).")
				.defineInRange("warband_charge_cooldown", warbandChargeCooldown, ABILITY_COOLDOWN_MIN, ABILITY_COOLDOWN_MAX);
		wizardHexEnabledValue = config.comment("Wizard: Hex\nDefault=" + wizardHexEnabled + "\n"
				+ "The Wizard throws a potion (slowness, poison or weakness) that spares its allies.").define("wizard_hex_enabled", wizardHexEnabled);
		wizardHexCooldownValue = config.comment("Hex cooldown\nDefault=" + wizardHexCooldown + "\n" + "Seconds between two uses, " + ABILITY_COOLDOWN_MIN + " to " + ABILITY_COOLDOWN_MAX + " (a value outside is set to the nearer end).")
				.defineInRange("wizard_hex_cooldown", wizardHexCooldown, ABILITY_COOLDOWN_MIN, ABILITY_COOLDOWN_MAX);
		wizardArsEnabledValue = config.comment("Wizard: Ars spells\nDefault=" + wizardArsEnabled + "\n"
				+ "Used only when Ars Nouveau is installed. On: the Wizard casts Ars Nouveau spells instead of Hex (wizard_hex_enabled\n"
				+ "still switches the Wizard's ability off). Off: the Wizard uses Hex.").define("wizard_ars_enabled", wizardArsEnabled);
		wizardArsAttackGlyphsValue = config.comment("Ars attack glyphs\nUsed only when Ars Nouveau is installed. The Wizard's attack spell, glyph ids in order; the first\n"
				+ "must be a cast method (ars_nouveau:glyph_projectile). Only glyphs that hurt or heal living things are allowed: a glyph\n"
				+ "that is unknown, not allowed or disabled in Ars Nouveau's config is dropped with a warning. No usable spell: Hex.\n"
				+ "Default:\n" + String.join("\n", WIZARD_ARS_ATTACK_DEFAULT))
				.defineListAllowEmpty("wizard_ars_attack_glyphs", WIZARD_ARS_ATTACK_DEFAULT, () -> "", o -> o instanceof String);
		wizardArsHealGlyphsValue = config.comment("Ars heal glyphs\nUsed only when Ars Nouveau is installed. The Wizard's self-heal, the same rules (first\n"
				+ "ars_nouveau:glyph_self). Empty: no self-heal.\nDefault:\n" + String.join("\n", WIZARD_ARS_HEAL_DEFAULT))
				.defineListAllowEmpty("wizard_ars_heal_glyphs", WIZARD_ARS_HEAL_DEFAULT, () -> "", o -> o instanceof String);
		wizardArsHealBelowValue = config.comment("Ars heal below\nDefault=" + wizardArsHealBelow + "\n"
				+ "Used only when Ars Nouveau is installed. Below this share of its health the Wizard heals itself instead of\n"
				+ "attacking, 0.1 to 0.9 (a value outside is set to the nearer end).").defineInRange("wizard_ars_heal_below", wizardArsHealBelow, 0.1D, 0.9D);
		wizardArsCooldownBaseValue = config.comment("Ars cooldown base\nDefault=" + wizardArsCooldownBase + "\n"
				+ "Used only when Ars Nouveau is installed. Seconds after each spell, 1 to 600, plus the part per cost below;\n"
				+ "the sum is kept within " + ABILITY_COOLDOWN_MIN + " to " + ABILITY_COOLDOWN_MAX + " seconds.")
				.defineInRange("wizard_ars_cooldown_base", wizardArsCooldownBase, 1, 600);
		wizardArsCooldownPerCostValue = config.comment("Ars cooldown per cost\nDefault=" + wizardArsCooldownPerCost + "\n"
				+ "Used only when Ars Nouveau is installed. Seconds added for each 10 of the spell's cost (rounded up), 0 to 60.")
				.defineInRange("wizard_ars_cooldown_per_cost", wizardArsCooldownPerCost, 0, 60);
		sapperChargeEnabledValue = config.comment("Sapper: Satchel charge\nDefault=" + sapperChargeEnabled + "\n"
				+ "The Sapper throws a charge that goes off after a moment and hurts only its foes.").define("sapper_charge_enabled", sapperChargeEnabled);
		sapperChargeCooldownValue = config.comment("Satchel cooldown\nDefault=" + sapperChargeCooldown + "\n" + "Seconds between two uses, " + ABILITY_COOLDOWN_MIN + " to " + ABILITY_COOLDOWN_MAX + " (a value outside is set to the nearer end).")
				.defineInRange("sapper_charge_cooldown", sapperChargeCooldown, ABILITY_COOLDOWN_MIN, ABILITY_COOLDOWN_MAX);
		sapperChargePowerValue = config.comment("Satchel power\nDefault=" + sapperChargePower + "\n"
				+ "Blast strength, " + SAPPER_POWER_MIN + " to " + SAPPER_POWER_MAX + " (a creeper is 3; a value outside is set to the nearer end).")
				.defineInRange("sapper_charge_power", sapperChargePower, SAPPER_POWER_MIN, SAPPER_POWER_MAX);
		sapperChargeBreaksBlocksValue = config.comment("Satchel breaks blocks\nDefault=" + sapperChargeBreaksBlocks + "\n"
				+ "On: the blast breaks blocks like a mob's (only with the gamerule mobGriefing), never blocks with contents and never\n"
				+ "inside a town hall area, a capital or a structure.").define("sapper_charge_breaks_blocks", sapperChargeBreaksBlocks);
		sapperChargeFireValue = config.comment("Satchel sets fire\nDefault=" + sapperChargeFire + "\n"
				+ "On (with sapper_charge_breaks_blocks): the blast lights fires where it may break blocks.").define("sapper_charge_fire", sapperChargeFire);
		config.pop();

		config.push("population");
		conquestEnabledValue = config.comment("Conquest raises the population cap\nDefault=" + conquestEnabled + "\n"
				+ "Each player may own a limited number of NPCs (the population cap); placing a new one over it is refused (creative players are\n"
				+ "not refused), nothing is removed. With this on, the cap is town_npc_cap_base + conquest_npc_per_claim per conquest, up to\n"
				+ "town_npc_cap_max; a conquest is claiming the protection flag of a generated structure. Off, or with structure and town\n"
				+ "generation both off: the cap is no_conquest_npc_cap.").define("conquest_enabled", conquestEnabled);
		townNpcCapBaseValue = config.comment("Population cap without conquests\nDefault=" + townNpcCapBase).defineInRange("town_npc_cap_base", townNpcCapBase, 0, Integer.MAX_VALUE);
		conquestNpcPerClaimValue = config.comment("Population cap added per conquest\nDefault=" + conquestNpcPerClaim + "\n0: conquest does not raise the cap.").defineInRange("conquest_npc_per_claim", conquestNpcPerClaim, 0, Integer.MAX_VALUE);
		townNpcCapMaxValue = config.comment("Highest population cap by conquest\nDefault=" + townNpcCapMax + "\nIf lower than town_npc_cap_base, the base is used.").defineInRange("town_npc_cap_max", townNpcCapMax, 0, Integer.MAX_VALUE);
		noConquestNpcCapValue = config.comment("Population cap without conquest\nDefault=" + noConquestNpcCap + "\n"
				+ "Used when conquest_enabled is false or no structures or towns generate.").defineInRange("no_conquest_npc_cap", noConquestNpcCap, 0, Integer.MAX_VALUE);
		conquestValueStepsValue = config.comment("Structure value steps for conquests\nDefault: 50, 100, 200\n"
				+ "A claimed structure counts as the conquest_value_worth entry of the highest step its value reaches; below the first step it\n"
				+ "counts nothing. A rising list; an unsorted list is sorted, entries below 0 are skipped, an empty list uses the default.")
				.defineListAllowEmpty("conquest_value_steps", conquestValueSteps, () -> 0, o -> o instanceof Integer);
		conquestValueWorthValue = config.comment("Conquests per value step\nDefault: 1, 2, 3\n"
				+ "One entry per conquest_value_steps entry; with different lengths the shorter length is used.")
				.defineListAllowEmpty("conquest_value_worth", conquestValueWorth, () -> 0, o -> o instanceof Integer);
		populationCheckMinutesValue = config.comment("Minutes between population count checks\nDefault=" + populationCheckMinutes + "\n"
				+ "Real minutes. The check notes every loaded NPC and forgets NPCs not seen for population_forget_days.").defineInRange("population_check_minutes", populationCheckMinutes, 1, 1440);
		populationForgetDaysValue = config.comment("Days before an unseen NPC is forgotten\nDefault=" + populationForgetDays + " (never)\n"
				+ "0: an NPC counts until it dies or is repacked, also while its area is not loaded. Above 0: game days (24000 ticks);\n"
				+ "an NPC whose area was not loaded for this long stops counting until it loads again (only for NPCs deleted outside the game).")
				.defineInRange("population_forget_days", populationForgetDays, 0, Integer.MAX_VALUE);
		conquestReachPerClaimValue = config.comment("Town reach per conquest\nDefault=" + conquestReachPerClaim + "\n"
				+ "Each conquest raises the highest range of the owner's town halls by this many blocks, from town_hall_max_range up to\n"
				+ "town_reach_max. 0: conquest does not raise it.").defineInRange("conquest_reach_per_claim", conquestReachPerClaim, 0, Integer.MAX_VALUE);
		townReachMaxValue = config.comment("Highest town reach by conquest\nDefault=" + townReachMax + "\n"
				+ "If town_hall_max_range is higher, that is the reach.").defineInRange("town_reach_max", townReachMax, 0, Integer.MAX_VALUE);
		noConquestReachValue = config.comment("Town reach without conquest\nDefault=" + noConquestReach + "\n"
				+ "The highest town hall range when conquest_enabled is false or no structures or towns generate; town_hall_max_range\n"
				+ "if that is higher.").defineInRange("no_conquest_reach", noConquestReach, 0, Integer.MAX_VALUE);
		scoutReportRadiusValue = config.comment("Scout report radius\nDefault=" + scoutReportRadius + "\n"
				+ "The town hall's Scout tab lists up to 8 unclaimed structures whose flag is within this many blocks of the hall.")
				.defineInRange("scout_report_radius", scoutReportRadius, 16, 4000);
		capitalBonusValue = config.comment("Extra conquests for a capital\nDefault=" + capitalBonus + "\n"
				+ "Claiming a faction capital at its capital hall counts the town's conquest and this many more, once per capital.\n"
				+ "0: no extra.").defineInRange("capital_bonus", capitalBonus, 0, 10);
		config.pop();

		config.push("npc_targets");
		extraHostileMobsValue = config.comment("Extra hostile mobs\nDefault: none\n"
				+ "Entity ids (minecraft:pillager) or entity type tags (#minecraft:raiders) that your NPCs attack on sight, in addition to\n"
				+ "the built-in hostile list. Also used by factions that hunt hostile mobs. Such a mob that attacks players hunts your\n"
				+ "NPCs in turn. An id without a namespace means minecraft. A mod id that is not installed is skipped.\n"
				+ "Applies when the file is saved.")
				.defineListAllowEmpty("extra_hostile_mobs", List.of(), () -> "", o -> o instanceof String);
		ignoredMobsValue = config.comment("Ignored mobs\nDefault: none\n"
				+ "Entity ids or entity type tags that no NPC picks as a target on sight and that workers do not flee from. NPC potions\n"
				+ "and recruit abilities do not touch them. Your NPCs still fight one that hurts them or you; faction NPCs do not.\n"
				+ "Such a mob no longer goes for NPCs on sight (it still goes for players and villagers). An id without a namespace\n"
				+ "means minecraft. Beats every other list, including extra_hostile_mobs. Applies when the file is saved.")
				.defineListAllowEmpty("ignored_mobs", List.of(), () -> "", o -> o instanceof String);
		config.pop();

		config.push(generalOptions);
		npcActionRangeValue = config.comment("Action Range\nDefault=" + npcActionRange + "\n" + "The range in blocks that an NPC can perform an action on something. The player has an action\n" + "range of 5. Only affects workers, no effect on the attack range of combat units nor medics.\n" + "Minimum value of 3 unless you want NPC's to bug-out and get stuck at random.").defineInRange("npc_action_range", npcActionRange, Integer.MIN_VALUE, Integer.MAX_VALUE);

		vanillaEquipmentDropRateValue = config.comment("Vanilla equipment drop rate for faction NPCs\nMakes Faction NPCs drop their items by the Vanilla Equipment Drop rate (8,5%)\nDefault=" + vanillaEquipmentDropRate + "\n" + "If set to false, the NPCs will ALWAYS drop ALL equipment they have (100%) rate").define("npc_vanilla_equipment_drop_rate", vanillaEquipmentDropRate);

		repackCreativeOnlyValue = config.comment("Repack only available for Creative players?\nDefault=" + repackCreativeOnly + "\n" + "If true, the 'Repack' option for NPC's will be unavailable outside of Creative mode.").define("npc_repack_creative_only", repackCreativeOnly);

		persistOrdersOnDeathValue = config.comment("NPC's will keep orders items on death?\nDefault=" + persistOrdersOnDeath + "\n" + "If true, an NPC who dies and manages to notify a nearby town hall will keep their orders items on their body. So if/when a priest resurrects them, they will have the orders items on them still. If there is no Town Hall nearby to catch the death however, the will drop on the ground as normal.").define("npc_death_keep_orders_items", persistOrdersOnDeath);
		config.pop();
	}

	private static boolean isKeyIntPair(Object o) {
		if (!(o instanceof String)) {
			return false;
		}
		String s = (String) o;
		int index = s.lastIndexOf('=');
		if (index <= 0) {
			return false;
		}
		try {
			Integer.parseInt(s.substring(index + 1).trim());
			return true;
		}
		catch (NumberFormatException e) {
			return false;
		}
	}

	private static void readKeyIntPairs(List<? extends String> list, Map<String, Integer> map) {
		map.clear();
		for (String entry : list) {
			int index = entry.lastIndexOf('=');
			if (index <= 0) {
				continue;
			}
			try {
				map.put(entry.substring(0, index).trim(), Integer.parseInt(entry.substring(index + 1).trim()));
			}
			catch (NumberFormatException e) {
				AncientWarfareNPC.LOG.error("Invalid npc config entry {}", entry);
			}
		}
	}

	@Override
	protected void loadValues() {
		loadFoodValues();

		maxNpcLevel = maxNpcLevelValue.get();
		maxNpcWorkerLevel = maxNpcWorkerLevelValue.get();
		maxNpcCombatLevel = maxNpcCombatLevelValue.get();
		npcXpFromAttack = npcXpFromAttackValue.get();
		npcXpFromKill = npcXpFromKillValue.get();
		npcLevelDamageMultiplier = npcLevelDamageMultiplierValue.get();
		npcXpFromTrade = npcXpFromTradeValue.get();
		npcXpFromWork = npcXpFromWorkValue.get();
		npcXpFromMoveItem = npcXpFromMoveItemValue.get();
		npcWorkTicks = npcWorkTicksValue.get();
		npcAllowUpkeepAnyInventory = npcAllowUpkeepAnyInventoryValue.get();
		improvedPathReuse = improvedPathReuseValue.get();
		improvedSkipUnreachableWorksites = improvedSkipUnreachableWorksitesValue.get();
		improvedMedicTriage = improvedMedicTriageValue.get();
		improvedMedicHealScales = improvedMedicHealScalesValue.get();
		improvedMedicStaysNear = improvedMedicStaysNearValue.get();
		improvedUpkeepCounting = improvedUpkeepCountingValue.get();
		improvedNpcLevelEditor = improvedNpcLevelEditorValue.get();
		npcUnsuppliedArcherDelay = npcUnsuppliedArcherDelayValue.get();
		promotionOfferLevel = promotionOfferLevelValue.get();
		tierLevelCapFactors = List.copyOf(tierLevelCapFactorsValue.get());
		tierStepMultiplier = tierStepMultiplierValue.get();
		promotionXpLevels = List.copyOf(promotionXpLevelsValue.get());
		promotionItemsTier2 = List.copyOf(promotionItemsTier2Value.get());
		promotionItemsTier3 = List.copyOf(promotionItemsTier3Value.get());
		promotionItemsTier4 = List.copyOf(promotionItemsTier4Value.get());
		promotionPayFrom = promotionPayFromValue.get();
		capitalRecruitsEnabled = capitalRecruitsEnabledValue.get();
		recruitKnight = profileList(recruitKnightValue.get(), RECRUIT_KNIGHT_DEFAULT, "recruit_profile_knight");
		recruitWarband = profileList(recruitWarbandValue.get(), RECRUIT_WARBAND_DEFAULT, "recruit_profile_warband");
		recruitWizard = profileList(recruitWizardValue.get(), RECRUIT_WIZARD_DEFAULT, "recruit_profile_wizard");
		recruitSapper = profileList(recruitSapperValue.get(), RECRUIT_SAPPER_DEFAULT, "recruit_profile_sapper");
		recruitCosts = List.copyOf(recruitCostsValue.get());
		recruitPayFrom = recruitPayFromValue.get();
		recruitAbilitiesEnabled = recruitAbilitiesEnabledValue.get();
		knightChallengeEnabled = knightChallengeEnabledValue.get();
		knightChallengeCooldown = knightChallengeCooldownValue.get();
		warbandChargeEnabled = warbandChargeEnabledValue.get();
		warbandChargeCooldown = warbandChargeCooldownValue.get();
		wizardHexEnabled = wizardHexEnabledValue.get();
		wizardHexCooldown = wizardHexCooldownValue.get();
		wizardArsEnabled = wizardArsEnabledValue.get();
		wizardArsAttackGlyphs = List.copyOf(wizardArsAttackGlyphsValue.get());
		wizardArsHealGlyphs = List.copyOf(wizardArsHealGlyphsValue.get());
		wizardArsHealBelow = wizardArsHealBelowValue.get();
		wizardArsCooldownBase = wizardArsCooldownBaseValue.get();
		wizardArsCooldownPerCost = wizardArsCooldownPerCostValue.get();
		wizardArsLoads++;
		sapperChargeEnabled = sapperChargeEnabledValue.get();
		sapperChargeCooldown = sapperChargeCooldownValue.get();
		sapperChargePower = sapperChargePowerValue.get();
		sapperChargeBreaksBlocks = sapperChargeBreaksBlocksValue.get();
		sapperChargeFire = sapperChargeFireValue.get();
		net.shadowmage.ancientwarfare.npc.entity.NpcRecruits.configLoaded(); //a live change refreshes the loaded recruits
		net.shadowmage.ancientwarfare.npc.entity.NpcPromotionCost.forgetParsed();
		conquestEnabled = conquestEnabledValue.get();
		townNpcCapBase = townNpcCapBaseValue.get();
		conquestNpcPerClaim = conquestNpcPerClaimValue.get();
		townNpcCapMax = townNpcCapMaxValue.get();
		noConquestNpcCap = noConquestNpcCapValue.get();
		conquestValueSteps = List.copyOf(conquestValueStepsValue.get());
		conquestValueWorth = List.copyOf(conquestValueWorthValue.get());
		populationCheckMinutes = populationCheckMinutesValue.get();
		populationForgetDays = populationForgetDaysValue.get();
		conquestReachPerClaim = conquestReachPerClaimValue.get();
		townReachMax = townReachMaxValue.get();
		noConquestReach = noConquestReachValue.get();
		scoutReportRadius = scoutReportRadiusValue.get();
		capitalBonus = capitalBonusValue.get();
		extraHostileMobs = List.copyOf(extraHostileMobsValue.get());
		ignoredMobs = List.copyOf(ignoredMobsValue.get());
		net.shadowmage.ancientwarfare.npc.registry.TargetOverrides.configLoaded(); //parsed again on the next check
		net.shadowmage.ancientwarfare.npc.gamedata.PopulationCap.loadConfig(conquestValueSteps, conquestValueWorth);
		townMaxRange = townMaxRangeValue.get();
		townUpdateFreq = townUpdateFreqValue.get();
		archerRange = archerRangeValue.get();
		npcActionRange = npcActionRangeValue.get();
		vanillaEquipmentDropRate = vanillaEquipmentDropRateValue.get();
		repackCreativeOnly = repackCreativeOnlyValue.get();
		persistOrdersOnDeath = persistOrdersOnDeathValue.get();

		readKeyIntPairs(factionStandingsValue.get(), factionStartingStandings);
	}

	public int getPlayerDefaultStanding(String factionName) {
		FactionDefinition.StandingSettings standingSettings = FactionRegistry.getFaction(factionName).getStandingSettings();
		if (!standingSettings.canPlayerStandingChange()) {
			return standingSettings.getPlayerDefaultStanding();
		}
		Integer configured = factionStartingStandings.get(factionName);
		return configured != null ? configured : standingSettings.getPlayerDefaultStanding();
	}

	private void loadFoodValues() {
		foodMultiplier = foodMultiplierValue.get();
		readKeyIntPairs(foodValuesValue.get(), foodValues);
	}

	/*
	 * returns the food value for a single size stack of the input item stack
	 */
	public int getFoodValue(ItemStack stack) {
		if (stack.isEmpty()) {
			return 0;
		}
		String name = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
		if (foodValues.containsKey(name)) {
			return foodValues.get(name);
		}
		FoodProperties food;
		try {
			food = stack.getFoodProperties(null);
		}
		catch (RuntimeException e) {
			//a mod food that does not accept the documented null entity; not food for NPCs
			return 0;
		}
		if (food != null) {
			int healAmount = food.nutrition();
			float saturationModifier = healAmount == 0 ? 0 : food.saturation() / (healAmount * 2F);
			return (healAmount + healAmount * (int) (saturationModifier * 2F)) * foodMultiplier;
		}
		return 0;
	}

	@Override
	public void save() {
		super.save();
	}

	/* a recruit profile from the config: five numbers clamped (health, damage, ranged 0.1 to 10, armour 0 to 30, speed 0.5 to 2); another length: the default */
	public static List<Double> profileList(List<? extends Number> raw, List<Double> fallback, String key) {
		if (raw == null || raw.size() != 5) {
			net.shadowmage.ancientwarfare.npc.AncientWarfareNPC.LOG.warn("Config {} needs 5 numbers (health, melee damage, armour, speed, ranged damage), has {}: the default is used",
					key, raw == null ? 0 : raw.size());
			return fallback;
		}
		java.util.ArrayList<Double> out = new java.util.ArrayList<>(5);
		for (int i = 0; i < 5; i++) {
			double v = raw.get(i).doubleValue();
			out.add(i == 2 ? Math.max(0D, Math.min(30D, v)) : i == 3 ? Math.max(0.5D, Math.min(2D, v)) : Math.max(0.1D, Math.min(10D, v)));
		}
		return List.copyOf(out);
	}
}
