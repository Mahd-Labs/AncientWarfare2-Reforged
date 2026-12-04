package net.shadowmage.ancientwarfare.structure.gametest;

import com.google.gson.JsonParser;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.nbt.TagParser;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.structure.config.AWStructureStatics;
import net.shadowmage.ancientwarfare.structure.registry.ContentMap;
import net.shadowmage.ancientwarfare.structure.util.ContentReport;
import net.shadowmage.ancientwarfare.structure.util.ContentResolver;
import net.shadowmage.ancientwarfare.structure.util.LegacyItemStacks;

import java.util.List;
import java.util.Set;

/*
 * Content mapping P4: item stacks of mods that are not installed and have no tier 1 id take a plain stack of a stand-in
 * of their item class, never one worth more than the old item, never one of value (ores, ingots, gems, enchanted books,
 * diamond gear, rare finds), and in an entity's armour slot only one worn there. Equipment keeps its slots. A 1.12 spawn
 * egg of a missing mob becomes the egg of the mob's stand-in. Rows here are put over the built-in rows and taken back
 * in the same call.
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class ContentItemStandInGameTests {
	private static final String TEMPLATE = "automation_empty";

	private static String weaponClass(String name) {
		return "\"" + name + "\": {\"safe_tier3\": true, \"tiers\": ["
				+ "{\"tier\": 2, \"candidates\": [{\"rank\": 1, \"mod\": \"aw_test_absent\", \"mode\": \"single\", \"members\": [{\"id\": \"aw_test_absent:blade\", \"value\": \"common\"}]}]},"
				+ "{\"tier\": 3, \"candidates\": ["
				+ "{\"rank\": 1, \"mod\": \"minecraft\", \"mode\": \"single\", \"members\": [{\"id\": \"minecraft:diamond_sword\", \"value\": \"uncommon\"}]},"
				+ "{\"rank\": 2, \"mod\": \"minecraft\", \"mode\": \"single\", \"members\": [{\"id\": \"minecraft:mace\", \"value\": \"uncommon\"}]},"
				+ "{\"rank\": 3, \"mod\": \"minecraft\", \"mode\": \"single\", \"members\": [{\"id\": \"minecraft:bow\", \"value\": \"rare\"}]},"
				+ "{\"rank\": 4, \"mod\": \"minecraft\", \"mode\": \"one_of\", \"members\": [{\"id\": \"minecraft:iron_sword\", \"value\": \"uncommon\"}, {\"id\": \"minecraft:iron_axe\", \"value\": \"uncommon\"}]}]}]}";
	}

	private static final String ITEMS = "{\"items\": {"
			+ "\"aw_test:p4_blade\": {\"class\": \"item:aw_test_weapon\", \"value\": \"uncommon\"},"
			+ "\"aw_test:p4_blade_worn\": {\"class\": \"item:aw_test_weapon\", \"value\": \"uncommon\"},"
			+ "\"aw_test:p4_blade_off\": {\"class\": \"item:aw_test_weapon\", \"value\": \"uncommon\"},"
			+ "\"aw_test:p4_gem\": {\"class\": \"item:aw_test_gem\", \"value\": \"treasure\"},"
			+ "\"aw_test:p4_boots\": {\"class\": \"item:aw_test_armour\", \"value\": \"uncommon\"}},"
			+ "\"item_classes\": {" + weaponClass("item:aw_test_weapon") + ","
			+ "\"item:aw_test_gem\": {\"safe_tier3\": true, \"tiers\": [{\"tier\": 3, \"candidates\": ["
			+ "{\"rank\": 1, \"mod\": \"minecraft\", \"mode\": \"one_of\", \"members\": [{\"id\": \"minecraft:emerald\", \"value\": \"rare\"}, {\"id\": \"minecraft:iron_ingot\", \"value\": \"rare\"},"
			+ "{\"id\": \"minecraft:raw_gold\", \"value\": \"rare\"}, {\"id\": \"minecraft:enchanted_book\", \"value\": \"rare\"}, {\"id\": \"minecraft:heart_of_the_sea\", \"value\": \"rare\"}]}]}]},"
			+ "\"item:aw_test_armour\": {\"safe_tier3\": true, \"tiers\": [{\"tier\": 3, \"candidates\": ["
			+ "{\"rank\": 1, \"mod\": \"minecraft\", \"mode\": \"one_of\", \"members\": [{\"id\": \"minecraft:chainmail_chestplate\", \"value\": \"uncommon\"},"
			+ "{\"id\": \"minecraft:leather_boots\", \"value\": \"uncommon\"}, {\"id\": \"minecraft:leather\", \"value\": \"uncommon\"}]}]}]}},"
			//a missing passive mob with a cow as its stand-in
			+ "\"entities\": {\"aw_test:p4_beast\": {\"class\": \"entit:aw_test_beast\", \"role\": \"passive\", \"strength\": 1, \"size\": \"0.9x1.4\"}},"
			+ "\"entity_classes\": {\"entit:aw_test_beast\": {\"safe_tier3\": true, \"tiers\": [{\"tier\": 3, \"candidates\": ["
			+ "{\"rank\": 1, \"mod\": \"minecraft\", \"mode\": \"single\", \"members\": [{\"id\": \"minecraft:cow\", \"role\": \"passive\", \"strength\": 1, \"size\": \"0.9x1.4\"}]}]}]}}}";

	private static void check(GameTestHelper helper, boolean condition, String message) {
		if (!condition) {
			helper.fail(message);
		}
	}

	private static void rows(String json) {
		new ContentMap.Parser().parse(JsonParser.parseString(json).getAsJsonObject());
	}

	private static CompoundTag nbt(String text) {
		try {
			return TagParser.parseTag(text);
		}
		catch (com.mojang.brigadier.exceptions.CommandSyntaxException e) {
			throw new IllegalArgumentException(text, e);
		}
	}

	//tier 2 not installed; tier 3: diamond gear and the mace are of value, the bow is worth more: an iron sword or axe, one
	//per class, without the old enchantment, damage or name, the count cut to the stack size
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "content_map_p4")
	public static void missingItemTakesAPlainStandIn(GameTestHelper helper) {
		ItemStack stack;
		ItemStack again;
		try {
			rows(ITEMS);
			stack = LegacyItemStacks.read(nbt("{id:\"aw_test:p4_blade\",Count:3b,Damage:5s,tag:{ench:[{id:16s,lvl:3s}],display:{Name:\"Old Blade\"}}}"));
			again = LegacyItemStacks.read(nbt("{id:\"aw_test:p4_blade\",Count:1b,Damage:0s}"));
		}
		finally {
			ContentMap.resetToBuiltIn();
		}
		check(helper, stack.is(Items.IRON_SWORD) || stack.is(Items.IRON_AXE), "stand-in: " + stack);
		check(helper, again.getItem() == stack.getItem(), "two picks in one class: " + stack + ", " + again);
		check(helper, stack.getCount() == 1, "count: " + stack.getCount());
		check(helper, !stack.isEnchanted() && stack.getDamageValue() == 0 && !stack.has(DataComponents.CUSTOM_NAME), "old data carried: " + stack.getComponentsPatch());
		ContentReport.Entry entry = ContentReport.INSTANCE.get(ContentMap.Kind.ITEM, "aw_test:p4_blade");
		check(helper, entry != null && entry.result().source() == ContentResolver.Source.TIER3, "report: " + entry);
		for (String refused : List.of("minecraft:diamond_sword (of value)", "minecraft:mace (of value)", "minecraft:bow (value rare for uncommon)")) {
			check(helper, entry.result().reason().contains(refused), "report does not name " + refused + ": " + entry.result().reason());
		}
		helper.succeed();
	}

	//every candidate is an ore product, a gem, an enchanted book or a rare find: no stand-in, the stack is dropped as before
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "content_map_p4")
	public static void nothingOfValueStandsIn(GameTestHelper helper) {
		ItemStack stack;
		try {
			rows(ITEMS);
			stack = LegacyItemStacks.read(nbt("{id:\"aw_test:p4_gem\",Count:4b,Damage:0s}"));
		}
		finally {
			ContentMap.resetToBuiltIn();
		}
		check(helper, stack.isEmpty(), "stand-in of value: " + stack);
		ContentReport.Entry entry = ContentReport.INSTANCE.get(ContentMap.Kind.ITEM, "aw_test:p4_gem");
		check(helper, entry != null && entry.result().source() == ContentResolver.Source.SKIPPED, "report: " + entry);
		for (String id : List.of("emerald", "iron_ingot", "raw_gold", "enchanted_book", "heart_of_the_sea")) {
			check(helper, entry.result().reason().contains("minecraft:" + id + " (of value)"), "report does not refuse " + id + ": " + entry.result().reason());
		}
		helper.succeed();
	}

	//an NPC's equipment: missing stacks leave their slot empty instead of moving the next stacks into other slots; an armour
	//stand-in is one worn in that slot (boots for boots), a hand stand-in any of its class
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "content_map_p4")
	public static void equipmentKeepsItsSlots(GameTestHelper helper) {
		CompoundTag entity = nbt("{ArmorItems:[{id:\"aw_test:p4_boots\",Count:1b,Damage:0s},{},{id:\"aw_test:p4_no_row_chest\",Count:1b,Damage:0s},{id:\"minecraft:iron_helmet\",Count:1b,Damage:0s}],"
				+ "HandItems:[{id:\"aw_test:p4_no_row_blade\",Count:1b,Damage:0s},{id:\"aw_test:p4_blade_worn\",Count:1b,Damage:0s}]}");
		try {
			rows(ITEMS);
			LegacyItemStacks.upgradeNbt(entity);
		}
		finally {
			ContentMap.resetToBuiltIn();
		}
		ListTag armour = entity.getList("ArmorItems", Tag.TAG_COMPOUND);
		ListTag hands = entity.getList("HandItems", Tag.TAG_COMPOUND);
		check(helper, armour.size() == 4 && hands.size() == 2, "slots: armour " + armour + ", hands " + hands);
		check(helper, armour.getCompound(0).getString("id").equals("minecraft:leather_boots"), "feet: " + armour.getCompound(0));
		check(helper, armour.getCompound(2).isEmpty(), "chest: " + armour.getCompound(2));
		check(helper, armour.getCompound(3).getString("id").equals("minecraft:iron_helmet"), "head: " + armour.getCompound(3));
		check(helper, hands.getCompound(0).isEmpty(), "main hand: " + hands.getCompound(0));
		check(helper, Set.of("minecraft:iron_sword", "minecraft:iron_axe").contains(hands.getCompound(1).getString("id")), "off hand: " + hands.getCompound(1));
		helper.succeed();
	}

	//a spawn egg of a missing mob: the egg of its stand-in (tier 3 cow), count kept; a mob with no row: no egg; a vanilla egg
	//as before
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "content_map_p4")
	public static void spawnEggFollowsTheMob(GameTestHelper helper) {
		ItemStack egg;
		ItemStack noRow;
		ItemStack horse;
		try {
			rows(ITEMS);
			egg = LegacyItemStacks.read(nbt("{id:\"minecraft:spawn_egg\",Count:2b,Damage:0s,tag:{EntityTag:{id:\"aw_test:p4_beast\"}}}"));
			noRow = LegacyItemStacks.read(nbt("{id:\"minecraft:spawn_egg\",Count:1b,Damage:0s,tag:{EntityTag:{id:\"aw_test:p4_no_row_beast\"}}}"));
			horse = LegacyItemStacks.read(nbt("{id:\"minecraft:spawn_egg\",Count:1b,Damage:0s,tag:{EntityTag:{id:\"minecraft:horse\"}}}"));
		}
		finally {
			ContentMap.resetToBuiltIn();
		}
		check(helper, egg.is(Items.COW_SPAWN_EGG) && egg.getCount() == 2, "egg of the stand-in: " + egg);
		check(helper, noRow.isEmpty(), "egg of a mob with no row: " + noRow);
		check(helper, horse.is(Items.HORSE_SPAWN_EGG), "vanilla egg: " + horse);
		ContentReport.Entry entry = ContentReport.INSTANCE.get(ContentMap.Kind.ENTITY, "aw_test:p4_beast");
		check(helper, entry != null && entry.result().source() == ContentResolver.Source.TIER3, "report: " + entry);
		helper.succeed();
	}

	//the shipped rows, vanilla only: an Electroblob's Wizardry scroll (spell loot) is not an enchanted book, experience, a
	//gem or a blaze rod but paper or a book; a bomb is a snowball; a HarvestCraft barley stack (food, its successor not
	//installed) a vanilla food
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "content_map_p4")
	public static void shippedRowsStayHarmless(GameTestHelper helper) {
		ContentMap.resetToBuiltIn();
		ItemStack scroll = LegacyItemStacks.read(nbt("{id:\"ebwizardry:scroll\",Count:1b,Damage:0s}"));
		ItemStack barley = LegacyItemStacks.read(nbt("{id:\"harvestcraft:barleyitem\",Count:2b,Damage:0s}"));
		check(helper, scroll.is(Items.PAPER) || scroll.is(Items.BOOK), "scroll became " + scroll);
		ItemStack bomb = LegacyItemStacks.read(nbt("{id:\"ebwizardry:poison_bomb\",Count:4b,Damage:0s}"));
		check(helper, bomb.is(Items.SNOWBALL) && bomb.getCount() == 4, "bomb became " + bomb);
		//read from the resolution: the shared report lists the scroll as filled from a loot table, it lies in shipped chests
		String reason = net.shadowmage.ancientwarfare.structure.util.ContentItems.resolve("ebwizardry:scroll", null).result().reason();
		for (String id : List.of("enchanted_book", "experience_bottle", "amethyst_shard", "lapis_lazuli")) {
			check(helper, reason.contains("minecraft:" + id + " (of value)"), "report does not refuse " + id + ": " + reason);
		}
		//one of the class's vanilla foods (the candidate is picked per class, any rank of the tier), the count up to its stack size
		check(helper, barley.has(DataComponents.FOOD) && barley.getCount() == Math.min(2, barley.getMaxStackSize()) && !barley.isEnchanted(), "barley became " + barley);
		helper.succeed();
	}

	//an old item whose row has no value counts as common: a rare stand-in is refused, the common one is used
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "content_map_p4")
	public static void unknownOldValueCountsAsCommon(GameTestHelper helper) {
		ItemStack stack;
		try {
			rows("{\"items\": {\"aw_test:p4_no_value\": {\"class\": \"item:aw_test_loot\"}},"
					+ "\"item_classes\": {\"item:aw_test_loot\": {\"safe_tier3\": true, \"tiers\": [{\"tier\": 3, \"candidates\": ["
					+ "{\"rank\": 1, \"mod\": \"minecraft\", \"mode\": \"single\", \"members\": [{\"id\": \"minecraft:phantom_membrane\", \"value\": \"rare\"}]},"
					+ "{\"rank\": 2, \"mod\": \"minecraft\", \"mode\": \"single\", \"members\": [{\"id\": \"minecraft:shulker_shell\", \"value\": \"uncommon\"}]},"
					+ "{\"rank\": 3, \"mod\": \"minecraft\", \"mode\": \"single\", \"members\": [{\"id\": \"minecraft:paper\", \"value\": \"common\"}]}]}]}}}");
			stack = LegacyItemStacks.read(nbt("{id:\"aw_test:p4_no_value\",Count:3b,Damage:0s}"));
		}
		finally {
			ContentMap.resetToBuiltIn();
		}
		check(helper, stack.is(Items.PAPER) && stack.getCount() == 3, "stand-in of an item of unknown value: " + stack);
		String reason = ContentReport.INSTANCE.get(ContentMap.Kind.ITEM, "aw_test:p4_no_value").result().reason();
		check(helper, reason.contains("minecraft:phantom_membrane (value rare for unknown (common))") && reason.contains("minecraft:shulker_shell (value uncommon"), "report: " + reason);
		helper.succeed();
	}

	//content_mapping_enabled off: the stack is dropped as before
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "content_map_p4_off")
	public static void mappingOffDropsTheStack(GameTestHelper helper) {
		ItemStack stack;
		boolean was = AWStructureStatics.contentMappingEnabled;
		try {
			AWStructureStatics.contentMappingEnabled = false;
			rows(ITEMS);
			stack = LegacyItemStacks.read(nbt("{id:\"aw_test:p4_blade_off\",Count:1b,Damage:0s}"));
		}
		finally {
			AWStructureStatics.contentMappingEnabled = was;
			ContentMap.resetToBuiltIn();
		}
		check(helper, stack.isEmpty(), "stand-in with mapping off: " + stack);
		helper.succeed();
	}
}
