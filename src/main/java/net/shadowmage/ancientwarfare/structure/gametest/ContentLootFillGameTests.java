package net.shadowmage.ancientwarfare.structure.gametest;

import com.google.gson.JsonParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.TagParser;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.core.util.InventoryTools;
import net.shadowmage.ancientwarfare.structure.api.TemplateRuleBlock;
import net.shadowmage.ancientwarfare.structure.config.AWStructureStatics;
import net.shadowmage.ancientwarfare.structure.registry.ContentMap;
import net.shadowmage.ancientwarfare.structure.template.StructureTemplate;
import net.shadowmage.ancientwarfare.structure.template.build.StructureBuilder;
import net.shadowmage.ancientwarfare.structure.template.build.StructureBuilderTicked;
import net.shadowmage.ancientwarfare.structure.template.build.validation.StructureValidationType;
import net.shadowmage.ancientwarfare.structure.template.plugin.defaultplugins.blockrules.TemplateRuleBlockInventory;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/*
 * Plain template chests: slots whose 1.12 item is from a mod that is not installed and has no renamed id are filled at
 * placement from one seeded loot table roll per chest (content_loot_fill). Real path: a 1.12 chest rule parsed like a
 * template file, placed by a StructureBuilder (or the survival builder).
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class ContentLootFillGameTests {
	private static final String TEMPLATE = "automation_empty";

	private static final String ROWS = "{\"items\": {"
			+ "\"aw_test:lf_blade\": {\"class\": \"item:aw_test_lf_weapon\", \"value\": \"uncommon\"},"
			+ "\"aw_test:lf_renamed\": {\"tier1\": \"minecraft:stick\"}},"
			+ "\"item_classes\": {\"item:aw_test_lf_weapon\": {\"safe_tier3\": true, \"tiers\": [{\"tier\": 3, \"candidates\": ["
			+ "{\"rank\": 1, \"mod\": \"minecraft\", \"mode\": \"one_of\", \"members\": [{\"id\": \"minecraft:iron_sword\", \"value\": \"uncommon\"}, {\"id\": \"minecraft:iron_axe\", \"value\": \"uncommon\"}]}]}]}}}";

	/* missing with a stand-in (slots 1, 11-16), missing with no row (3), renamed (5), vanilla (9) */
	private static final String CHEST_ITEMS = "{Slot:1b,id:\"aw_test:lf_blade\",Count:2b,Damage:0s},{Slot:3b,id:\"aw_test:lf_none\",Count:1b,Damage:0s},"
			+ "{Slot:5b,id:\"aw_test:lf_renamed\",Count:4b,Damage:0s},{Slot:9b,id:\"minecraft:golden_apple\",Count:1b,Damage:0s},"
			+ "{Slot:11b,id:\"aw_test:lf_blade\",Count:1b,Damage:0s},{Slot:12b,id:\"aw_test:lf_blade\",Count:1b,Damage:0s},{Slot:13b,id:\"aw_test:lf_blade\",Count:1b,Damage:0s},"
			+ "{Slot:14b,id:\"aw_test:lf_blade\",Count:1b,Damage:0s},{Slot:15b,id:\"aw_test:lf_blade\",Count:1b,Damage:0s},{Slot:16b,id:\"aw_test:lf_blade\",Count:1b,Damage:0s}";
	private static final int[] MARKER_SLOTS = {1, 3, 11, 12, 13, 14, 15, 16};
	private static final String INVENTORY_DATA = "inventoryData:{length:3,inventoryContents:[{id:\"aw_test:lf_blade\",Count:2b,slot:0,Damage:0s},"
			+ "{id:\"minecraft:golden_apple\",Count:1b,slot:1,Damage:0s},{id:\"aw_test:lf_renamed\",Count:4b,slot:2,Damage:0s}]}";

	private static void check(GameTestHelper helper, boolean condition, String message) {
		if (!condition) {
			helper.fail(message);
		}
	}

	private static TemplateRuleBlockInventory chestRule(String items, String extraTeData) {
		TemplateRuleBlockInventory rule = new TemplateRuleBlockInventory();
		try {
			rule.parseRule(TagParser.parseTag("{blockState:{blockName:\"minecraft:chest\",properties:{facing:\"north\"}},lootLevel:0,teData:{" + extraTeData
					+ "Items:[" + items + "],id:\"minecraft:chest\",Lock:\"\"}," + INVENTORY_DATA + "}"));
		}
		catch (com.mojang.brigadier.exceptions.CommandSyntaxException e) {
			throw new IllegalArgumentException(e);
		}
		return rule;
	}

	/* two chests with air between them: x 0 and x 2 of a 3 x 1 x 1 template */
	private static StructureTemplate twoChests(String name, TemplateRuleBlock rule) {
		StructureTemplate template = new StructureTemplate(name, Collections.emptySet(), new Vec3i(3, 1, 1), Vec3i.ZERO);
		rule.ruleNumber = 1;
		Map<Integer, TemplateRuleBlock> rules = new HashMap<>();
		rules.put(1, rule);
		template.setBlockRules(rules);
		template.setEntityRules(new HashMap<>());
		template.setTemplateData(new short[] {1, 0, 1});
		template.setValidationSettings(StructureValidationType.GROUND.getValidator());
		return template;
	}

	private record Chest(BlockPos pos, List<ItemStack> slots) {
		String describe() {
			StringBuilder b = new StringBuilder(pos.toShortString()).append(':');
			for (int i = 0; i < slots.size(); i++) {
				if (!slots.get(i).isEmpty()) {
					b.append(' ').append(i).append('=').append(slots.get(i).getCount()).append('x').append(slots.get(i).getItem());
				}
			}
			return b.toString();
		}

		boolean sameAs(Chest other) {
			for (int i = 0; i < slots.size(); i++) {
				if (!ItemStack.matches(slots.get(i), other.slots.get(i))) {
					return false;
				}
			}
			return true;
		}
	}

	/* the chests a builder placed, read and then removed */
	private static List<Chest> takeChests(ServerLevel level, StructureBuilder builder) {
		List<Chest> chests = new ArrayList<>();
		for (BlockPos p : BlockPos.betweenClosed(builder.getBoundingBox().min, builder.getBoundingBox().max)) {
			if (level.getBlockEntity(p) instanceof ChestBlockEntity chest) {
				List<ItemStack> slots = new ArrayList<>();
				for (int i = 0; i < chest.getContainerSize(); i++) {
					slots.add(chest.getItem(i).copy());
				}
				chests.add(new Chest(p.immutable(), slots));
				chest.clearContent();
			}
		}
		for (BlockPos p : BlockPos.betweenClosed(builder.getBoundingBox().min, builder.getBoundingBox().max)) {
			level.setBlock(p, Blocks.AIR.defaultBlockState(), 2 | 16);
		}
		chests.sort(java.util.Comparator.comparingLong(c -> c.pos().asLong()));
		return chests;
	}

	private static List<Chest> build(ServerLevel level, StructureTemplate template, BlockPos origin) {
		StructureBuilder builder = new StructureBuilder(level, template, Direction.SOUTH, origin);
		builder.instantConstruction();
		return takeChests(level, builder);
	}

	private static void rows() {
		new ContentMap.Parser().parse(JsonParser.parseString(ROWS).getAsJsonObject());
	}

	/* the same chest of the same structure in the same world twice: the same loot. Kept slots stay exact. */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "content_loot_fill")
	public static void sameChestTwiceSameLoot(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		BlockPos origin = helper.absolutePos(BlockPos.ZERO).offset(0, 40, 0);
		List<Chest> first;
		List<Chest> second;
		try {
			rows();
			StructureTemplate template = twoChests("gametest_loot_fill_same", chestRule(CHEST_ITEMS, ""));
			first = build(level, template, origin);
			second = build(level, template, origin);
		}
		finally {
			ContentMap.resetToBuiltIn();
		}
		check(helper, first.size() == 2 && second.size() == 2, "chests placed: " + first.size() + ", " + second.size());
		for (int c = 0; c < 2; c++) {
			Chest chest = first.get(c);
			check(helper, chest.sameAs(second.get(c)), "same chest, other loot: " + chest.describe() + " | " + second.get(c).describe());
			check(helper, chest.slots().get(9).is(Items.GOLDEN_APPLE) && chest.slots().get(5).is(Items.STICK) && chest.slots().get(5).getCount() == 4,
					"kept slots changed: " + chest.describe());
			int filled = 0;
			for (int slot : MARKER_SLOTS) {
				ItemStack s = chest.slots().get(slot);
				check(helper, !s.is(Items.IRON_SWORD) && !s.is(Items.IRON_AXE), "a plain stand-in in slot " + slot + ": " + chest.describe());
				filled += s.isEmpty() ? 0 : 1;
			}
			check(helper, filled > 0, "no marker slot filled: " + chest.describe());
		}
		helper.succeed();
	}

	/* two chests of one structure roll with other seeds and get other loot; the roll's origin is the chest */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "content_loot_fill")
	public static void otherChestOtherLootAtItsPosition(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		BlockPos origin = helper.absolutePos(BlockPos.ZERO).offset(4, 40, 0);
		List<InventoryTools.LootRoll> rolls = new ArrayList<>();
		List<Chest> chests;
		try {
			rows();
			InventoryTools.lootRollsForTests = rolls::add;
			chests = build(level, twoChests("gametest_loot_fill_other", chestRule(CHEST_ITEMS, "")), origin);
		}
		finally {
			InventoryTools.lootRollsForTests = null;
			ContentMap.resetToBuiltIn();
		}
		check(helper, chests.size() == 2, "chests placed: " + chests.size());
		check(helper, !chests.get(0).sameAs(chests.get(1)), "two chests, the same loot: " + chests.get(0).describe() + " | " + chests.get(1).describe());
		check(helper, rolls.size() == 2 && rolls.get(0).seed() != rolls.get(1).seed(), "rolls: " + rolls);
		for (InventoryTools.LootRoll roll : rolls) {
			boolean atAChest = chests.stream().anyMatch(c -> Vec3.atCenterOf(c.pos()).equals(roll.origin()));
			check(helper, atAChest, "roll origin " + roll.origin() + " is not a chest centre, chests " + chests.stream().map(Chest::pos).toList());
			check(helper, roll.table().equals(ResourceLocation.withDefaultNamespace("chests/simple_dungeon")), "table of a structure with no faction: " + roll.table());
		}
		helper.succeed();
	}

	/* a structure of a faction rolls that faction's table */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "content_loot_fill")
	public static void factionStructureRollsItsTable(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		BlockPos origin = helper.absolutePos(BlockPos.ZERO).offset(8, 40, 0);
		List<InventoryTools.LootRoll> rolls = new ArrayList<>();
		try {
			rows();
			InventoryTools.lootRollsForTests = rolls::add;
			build(level, twoChests("gametest_loot_fill_norska", chestRule(CHEST_ITEMS, "factionName:\"norska\",")), origin);
		}
		finally {
			InventoryTools.lootRollsForTests = null;
			ContentMap.resetToBuiltIn();
		}
		check(helper, !rolls.isEmpty() && rolls.stream().allMatch(r -> r.table().equals(ResourceLocation.fromNamespaceAndPath("ancientwarfare", "chests/norska"))), "rolls: " + rolls);
		helper.succeed();
	}

	/*
	 * the installed pack's loot modifiers join the roll: Ancient Warfare's own inject_simple_dungeon modifier adds its
	 * items to minecraft:chests/simple_dungeon, which has none of them itself
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "content_loot_fill", timeoutTicks = 200)
	public static void lootModifiersJoinTheRoll(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		StringBuilder all = new StringBuilder();
		for (int i = 0; i < 27; i++) {
			all.append(i > 0 ? "," : "").append("{Slot:").append(i).append("b,id:\"aw_test:lf_blade\",Count:1b,Damage:0s}");
		}
		boolean modified = false;
		int chests = 0;
		try {
			rows();
			StructureTemplate template = twoChests("gametest_loot_fill_modifier", chestRule(all.toString(), ""));
			for (int i = 0; i < 16 && !modified; i++) {
				for (Chest chest : build(level, template, helper.absolutePos(BlockPos.ZERO).offset(12, 40 + i * 3, 0))) {
					chests++;
					modified |= chest.slots().stream().anyMatch(s -> !s.isEmpty() && "ancientwarfare".equals(net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(s.getItem()).getNamespace()));
				}
			}
		}
		finally {
			ContentMap.resetToBuiltIn();
		}
		check(helper, modified, "no item of the inject_simple_dungeon modifier in " + chests + " chests");
		helper.succeed();
	}

	/* a survival build leaves the slots empty and does not charge for them */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "content_loot_fill", timeoutTicks = 200)
	public static void survivalBuildLeavesTheSlotsEmpty(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		BlockPos origin = helper.absolutePos(BlockPos.ZERO).offset(0, 50, 4);
		List<Chest> chests;
		List<ItemStack> resources;
		try {
			rows();
			StructureTemplate template = twoChests("gametest_loot_fill_survival", chestRule(CHEST_ITEMS, ""));
			resources = template.getResourceList().stream().map(StructureTemplate.BuildResource::getStackRequired).toList();
			StructureBuilderTicked builder = new StructureBuilderTicked(level, template, Direction.SOUTH, origin);
			int ticks = 0;
			while (!builder.isFinished() && ticks < 400) {
				builder.tick();
				ticks++;
			}
			chests = takeChests(level, builder);
		}
		finally {
			ContentMap.resetToBuiltIn();
		}
		check(helper, resources.stream().noneMatch(s -> s.is(Items.IRON_SWORD) || s.is(Items.IRON_AXE)), "survival cost lists a stand-in: " + resources);
		check(helper, resources.stream().anyMatch(s -> s.is(Items.GOLDEN_APPLE)) && resources.stream().anyMatch(s -> s.is(Items.STICK)), "survival cost lost the kept items: " + resources);
		check(helper, chests.size() == 2, "chests placed: " + chests.size());
		for (Chest chest : chests) {
			for (int slot : MARKER_SLOTS) {
				check(helper, chest.slots().get(slot).isEmpty(), "survival build filled slot " + slot + ": " + chest.describe());
			}
			check(helper, chest.slots().get(9).is(Items.GOLDEN_APPLE) && chest.slots().get(5).is(Items.STICK), "kept slots changed: " + chest.describe());
		}
		helper.succeed();
	}

	/* content_loot_fill off: the plain stand-in as before, in its own slot */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "content_loot_fill_off")
	public static void switchOffGivesThePlainStandIn(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		BlockPos origin = helper.absolutePos(BlockPos.ZERO).offset(4, 50, 4);
		boolean saved = AWStructureStatics.contentLootFill;
		List<Chest> chests;
		try {
			AWStructureStatics.contentLootFill = false;
			rows();
			chests = build(level, twoChests("gametest_loot_fill_off", chestRule(CHEST_ITEMS, "")), origin);
		}
		finally {
			AWStructureStatics.contentLootFill = saved;
			ContentMap.resetToBuiltIn();
		}
		check(helper, chests.size() == 2, "chests placed: " + chests.size());
		for (Chest chest : chests) {
			ItemStack blade = chest.slots().get(1);
			check(helper, blade.is(Items.IRON_SWORD) || blade.is(Items.IRON_AXE), "slot 1 should hold the plain stand-in: " + chest.describe());
			check(helper, chest.slots().get(3).isEmpty(), "slot 3 (no row, no stand-in) should stay empty: " + chest.describe());
			check(helper, chest.slots().get(9).is(Items.GOLDEN_APPLE) && chest.slots().get(5).is(Items.STICK), "kept slots changed: " + chest.describe());
		}
		helper.succeed();
	}
}
