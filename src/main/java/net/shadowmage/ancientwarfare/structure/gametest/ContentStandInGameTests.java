package net.shadowmage.ancientwarfare.structure.gametest;

import com.google.gson.JsonParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.TagParser;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.structure.api.TemplateRuleBlock;
import net.shadowmage.ancientwarfare.structure.config.AWStructureStatics;
import net.shadowmage.ancientwarfare.structure.registry.ContentMap;
import net.shadowmage.ancientwarfare.structure.template.StructureTemplate;
import net.shadowmage.ancientwarfare.structure.template.build.StructureBuilder;
import net.shadowmage.ancientwarfare.structure.template.build.validation.StructureValidationType;
import net.shadowmage.ancientwarfare.structure.template.plugin.defaultplugins.blockrules.TemplateRuleVanillaBlocks;
import net.shadowmage.ancientwarfare.structure.util.ContentPicker;
import net.shadowmage.ancientwarfare.structure.util.ContentReport;
import net.shadowmage.ancientwarfare.structure.util.ContentResolver;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/*
 * Content mapping P2: blocks of mods that are not installed and have no tier 1 id take a stand-in of their class, tier 2
 * (another current mod) before tier 3 (vanilla), picked once per structure (per town) from the world seed and the
 * origin, blends per block position. Rows here are put over the built-in rows and taken back in the same call.
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class ContentStandInGameTests {
	private static final String TEMPLATE = "automation_empty";

	//tier 2: a block of a mod that is not installed, then tuff; tier 3: a blackstone, smooth basalt and magma blend
	private static final String LAIR = "{\"blocks\": {\"aw_test:old_ground\": {\"class\": \"block:aw_test_ground\"}},"
			+ "\"block_classes\": {\"block:aw_test_ground\": {\"safe_tier3\": true, \"tiers\": ["
			+ "{\"tier\": 2, \"candidates\": [{\"rank\": 1, \"mod\": \"aw_test_absent\", \"mode\": \"single\", \"members\": [{\"id\": \"aw_test_absent:ash\"}]}]},"
			+ "{\"tier\": 3, \"candidates\": [{\"rank\": 1, \"mod\": \"minecraft\", \"mode\": \"blend\", \"members\": ["
			+ "{\"id\": \"minecraft:blackstone\", \"weight\": 60}, {\"id\": \"minecraft:smooth_basalt\", \"weight\": 32}, {\"id\": \"minecraft:magma_block\", \"weight\": 8}]}]}]}}}";

	//two single stand-ins of two "mods" in one tier: the structure takes one of them
	private static final String FURNITURE = "{\"blocks\": {\"aw_test:old_table\": {\"class\": \"block:aw_test_table\"}},"
			+ "\"block_classes\": {\"block:aw_test_table\": {\"safe_tier3\": true, \"tiers\": ["
			+ "{\"tier\": 3, \"candidates\": [{\"rank\": 1, \"mod\": \"mod_a\", \"mode\": \"single\", \"members\": [{\"id\": \"minecraft:oak_planks\"}]},"
			+ "{\"rank\": 2, \"mod\": \"mod_b\", \"mode\": \"single\", \"members\": [{\"id\": \"minecraft:spruce_planks\"}]}]}]}}}";

	private static void check(GameTestHelper helper, boolean condition, String message) {
		if (!condition) {
			helper.fail(message);
		}
	}

	private static void rows(String json) {
		new ContentMap.Parser().parse(JsonParser.parseString(json).getAsJsonObject());
	}

	private static TemplateRuleVanillaBlocks boundRule(String blockStateSnbt, String template) {
		TemplateRuleVanillaBlocks rule = new TemplateRuleVanillaBlocks();
		try {
			rule.parseRule(TagParser.parseTag("{blockState:" + blockStateSnbt + "}"));
		}
		catch (com.mojang.brigadier.exceptions.CommandSyntaxException e) {
			throw new IllegalArgumentException(blockStateSnbt, e);
		}
		rule.bindContent(template);
		return rule;
	}

	//a flat template of size x 1 x size whose every cell is the given rule
	private static StructureTemplate flat(String name, TemplateRuleBlock rule, int size) {
		StructureTemplate template = new StructureTemplate(name, Collections.emptySet(), new Vec3i(size, 1, size), Vec3i.ZERO);
		rule.ruleNumber = 1;
		Map<Integer, TemplateRuleBlock> rules = new HashMap<>();
		rules.put(1, rule);
		template.setBlockRules(rules);
		template.setEntityRules(new HashMap<>());
		short[] data = new short[size * size];
		java.util.Arrays.fill(data, (short) 1);
		template.setTemplateData(data);
		template.setValidationSettings(StructureValidationType.GROUND.getValidator());
		return template;
	}

	private static List<BlockState> build(ServerLevel level, StructureTemplate template, BlockPos origin, BlockPos contentOrigin) {
		StructureBuilder builder = new StructureBuilder(level, template, Direction.SOUTH, origin);
		if (contentOrigin != null) {
			builder.withContentOrigin(contentOrigin);
		}
		builder.instantConstruction();
		List<BlockState> states = new ArrayList<>();
		for (BlockPos p : BlockPos.betweenClosed(builder.getBoundingBox().min, builder.getBoundingBox().min.offset(template.getSize().getX() - 1, 0, template.getSize().getZ() - 1))) {
			states.add(level.getBlockState(p));
			level.setBlock(p, Blocks.AIR.defaultBlockState(), 2 | 16);
		}
		return states;
	}

	//tier 2 is not installed: tier 3 wins; the same lair at the same origin twice gives the same blocks, a blend of all three
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "content_map_p2")
	public static void sameLairTwiceSameLook(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		BlockPos origin = helper.absolutePos(BlockPos.ZERO).offset(0, 40, 0);
		List<BlockState> first;
		List<BlockState> second;
		TemplateRuleVanillaBlocks rule;
		try {
			rows(LAIR);
			rule = boundRule("{blockName:\"aw_test:old_ground\"}", "gametest_lair");
			StructureTemplate template = flat("gametest_lair", rule, 12);
			first = build(level, template, origin, null);
			second = build(level, template, origin, null);
		}
		finally {
			ContentMap.resetToBuiltIn();
		}
		check(helper, rule.getContentChoice() != null && rule.getContentChoice().tier() == 3, "choice: " + rule.getContentChoice());
		check(helper, first.equals(second), "the same lair twice differs: " + first + " / " + second);
		Set<net.minecraft.world.level.block.Block> blocks = new HashSet<>();
		first.forEach(s -> blocks.add(s.getBlock()));
		check(helper, blocks.equals(Set.of(Blocks.BLACKSTONE, Blocks.SMOOTH_BASALT, Blocks.MAGMA_BLOCK)), "blend blocks: " + blocks);
		ContentReport.Entry entry = ContentReport.INSTANCE.get(ContentMap.Kind.BLOCK, "aw_test:old_ground");
		check(helper, entry != null && entry.result().source() == ContentResolver.Source.TIER3, "report: " + entry);
		helper.succeed();
	}

	//an installed tier 2 candidate wins over tier 3
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "content_map_p2")
	public static void tierTwoBeforeTierThree(GameTestHelper helper) {
		TemplateRuleVanillaBlocks rule;
		try {
			rows(LAIR.replace("aw_test_absent:ash", "minecraft:tuff").replace("aw_test:old_ground", "aw_test:old_ground_t2"));
			rule = boundRule("{blockName:\"aw_test:old_ground_t2\"}", "gametest_tier2");
		}
		finally {
			ContentMap.resetToBuiltIn();
		}
		ContentPicker.Choice choice = rule.getContentChoice();
		check(helper, choice != null && choice.tier() == 2 && ContentPicker.pick(choice, 1L, BlockPos.ZERO, List.of()).equals("minecraft:tuff"), "choice: " + choice);
		helper.succeed();
	}

	//one pick per structure: every piece of a town (same content origin) takes the same candidate; other origins vary;
	//a mod of content_mod_priority wins over the seeded pick
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "content_map_p2")
	public static void oneFurnitureModPerTown(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		BlockPos base = helper.absolutePos(BlockPos.ZERO).offset(0, 44, 0);
		BlockPos town = base.offset(500, 0, 500);
		Set<net.minecraft.world.level.block.Block> inTown = new HashSet<>();
		Set<net.minecraft.world.level.block.Block> perOrigin = new HashSet<>();
		Set<net.minecraft.world.level.block.Block> priority = new HashSet<>();
		List<String> before = AWStructureStatics.contentModPriority;
		try {
			rows(FURNITURE);
			TemplateRuleVanillaBlocks rule = boundRule("{blockName:\"aw_test:old_table\"}", "gametest_house");
			StructureTemplate template = flat("gametest_house", rule, 2);
			for (int i = 0; i < 8; i++) {
				build(level, template, base.offset(i * 3, 0, 0), town).forEach(s -> inTown.add(s.getBlock()));
			}
			for (int i = 0; i < 16; i++) {
				perOrigin.add(build(level, template, base.offset(i * 3, 0, 0), null).get(0).getBlock());
			}
			AWStructureStatics.contentModPriority = List.of("mod_b");
			for (int i = 0; i < 8; i++) {
				build(level, template, base.offset(i * 3, 0, 0), null).forEach(s -> priority.add(s.getBlock()));
			}
		}
		finally {
			AWStructureStatics.contentModPriority = before;
			ContentMap.resetToBuiltIn();
		}
		check(helper, inTown.size() == 1, "one town, several furniture mods: " + inTown);
		check(helper, perOrigin.size() == 2, "16 structures all took one candidate: " + perOrigin);
		check(helper, priority.equals(Set.of(Blocks.SPRUCE_PLANKS)), "priority mod_b: " + priority);
		helper.succeed();
	}

	//the treasure value rule: a gold pile without its mod is decorative carpet, never gold or raw gold blocks
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "content_map_p2")
	public static void treasurePileIsDecorative(GameTestHelper helper) {
		ContentMap.resetToBuiltIn();
		TemplateRuleVanillaBlocks gold = boundRule("{blockName:\"iceandfire:goldpile\",properties:{layers:\"8\"}}", "gametest_treasure");
		TemplateRuleVanillaBlocks silver = boundRule("{blockName:\"iceandfire:silverpile\"}", "gametest_treasure");
		Set<String> goldIds = new HashSet<>();
		Set<String> silverIds = new HashSet<>();
		for (long key = 0; key < 64; key++) {
			goldIds.add(ContentPicker.pick(gold.getContentChoice(), key, new BlockPos((int) key, 0, 0), List.of()));
			silverIds.add(ContentPicker.pick(silver.getContentChoice(), key, new BlockPos((int) key, 0, 0), List.of()));
		}
		check(helper, goldIds.equals(Set.of("minecraft:yellow_carpet")), "gold pile: " + goldIds);
		check(helper, silverIds.equals(Set.of("minecraft:light_gray_carpet")), "silver pile: " + silverIds);
		helper.succeed();
	}

	//shared properties are copied by name, age is scaled from the 1.12 range (0-7) to the stand-in's, others dropped
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "content_map_p2")
	public static void propertiesCopiedAndAgeScaled(GameTestHelper helper) {
		BlockState stairs = ContentPicker.state("minecraft:oak_stairs", Map.of("facing", "west", "half", "top", "part", "head", "variant", "x"));
		BlockState ripe = ContentPicker.state("minecraft:beetroots", Map.of("age", "7"));
		BlockState half = ContentPicker.state("minecraft:wheat", Map.of("age", "4"));
		BlockState log = ContentPicker.state("minecraft:stripped_oak_log", Map.of("axis", "x"));
		check(helper, stairs.getValue(StairBlock.FACING) == Direction.WEST && stairs.getValue(StairBlock.HALF) == net.minecraft.world.level.block.state.properties.Half.TOP, "stairs: " + stairs);
		check(helper, ripe.getValue(BlockStateProperties.AGE_3) == 3, "beetroots: " + ripe);
		check(helper, half.getValue(CropBlock.AGE) == 4, "wheat: " + half);
		check(helper, log.getValue(BlockStateProperties.AXIS) == Direction.Axis.X, "log: " + log);
		helper.succeed();
	}
}
