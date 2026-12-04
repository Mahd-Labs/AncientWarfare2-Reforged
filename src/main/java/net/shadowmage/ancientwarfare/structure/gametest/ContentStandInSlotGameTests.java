package net.shadowmage.ancientwarfare.structure.gametest;

import com.google.gson.JsonParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.TagParser;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.structure.api.TemplateRuleBlock;
import net.shadowmage.ancientwarfare.structure.registry.ContentMap;
import net.shadowmage.ancientwarfare.structure.template.StructureTemplate;
import net.shadowmage.ancientwarfare.structure.template.build.StructureBuilder;
import net.shadowmage.ancientwarfare.structure.template.build.validation.StructureValidationType;
import net.shadowmage.ancientwarfare.structure.template.plugin.defaultplugins.blockrules.TemplateRuleBlockInventory;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/*
 * A stand-in (an item of a missing mod, the egg of a missing mob) stays in its chest slot: it never lands in slot 0 over
 * a real item. Real path: a 1.12 chest rule parsed like a template file and placed by a StructureBuilder. Covers the
 * chests with loot settings (no loot fill there) and spawn eggs (never filled from loot).
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class ContentStandInSlotGameTests {
	private static final String TEMPLATE = "automation_empty";

	private static final String ROWS = "{\"items\": {\"aw_test:ss_blade\": {\"class\": \"item:aw_test_ss_weapon\", \"value\": \"uncommon\"}},"
			+ "\"item_classes\": {\"item:aw_test_ss_weapon\": {\"safe_tier3\": true, \"tiers\": [{\"tier\": 3, \"candidates\": ["
			+ "{\"rank\": 1, \"mod\": \"minecraft\", \"mode\": \"single\", \"members\": [{\"id\": \"minecraft:iron_sword\", \"value\": \"uncommon\"}]}]}]}},"
			+ "\"entities\": {\"aw_test:ss_beast\": {\"class\": \"entit:aw_test_ss_beast\", \"role\": \"passive\", \"strength\": 1, \"size\": \"0.9x1.4\"}},"
			+ "\"entity_classes\": {\"entit:aw_test_ss_beast\": {\"safe_tier3\": true, \"tiers\": [{\"tier\": 3, \"candidates\": ["
			+ "{\"rank\": 1, \"mod\": \"minecraft\", \"mode\": \"single\", \"members\": [{\"id\": \"minecraft:cow\", \"role\": \"passive\", \"strength\": 1, \"size\": \"0.9x1.4\"}]}]}]}}}";

	/* the shipped shape of an advanced loot chest with loot settings (as in the barbarian temple) */
	private static final String LOOT_SETTINGS = "lootSettings:{lootRolls:0,splashPotion:0b,hasMessage:0b,hasLoot:0b,lootTableName:\"minecraft:\",spawnEntity:0b,entity:\"minecraft:\"},";

	private static void check(GameTestHelper helper, boolean condition, String message) {
		if (!condition) {
			helper.fail(message);
		}
	}

	private static TemplateRuleBlockInventory chestRule(String block, String tileId, String extraTeData, String items) {
		TemplateRuleBlockInventory rule = new TemplateRuleBlockInventory();
		try {
			rule.parseRule(TagParser.parseTag("{blockState:{blockName:\"" + block + "\",properties:{facing:\"north\"}},teData:{" + extraTeData
					+ "Items:[" + items + "],id:\"" + tileId + "\",Lock:\"\"}}"));
		}
		catch (com.mojang.brigadier.exceptions.CommandSyntaxException e) {
			throw new IllegalArgumentException(e);
		}
		return rule;
	}

	private static StructureTemplate oneChest(String name, TemplateRuleBlock rule) {
		StructureTemplate template = new StructureTemplate(name, Collections.emptySet(), new Vec3i(1, 1, 1), Vec3i.ZERO);
		rule.ruleNumber = 1;
		Map<Integer, TemplateRuleBlock> rules = new HashMap<>();
		rules.put(1, rule);
		template.setBlockRules(rules);
		template.setEntityRules(new HashMap<>());
		template.setTemplateData(new short[] {1});
		template.setValidationSettings(StructureValidationType.GROUND.getValidator());
		return template;
	}

	/* the slots of the one chest the builder placed, then the area is cleared; null when no chest was placed */
	private static List<ItemStack> build(ServerLevel level, StructureTemplate template, BlockPos origin) {
		StructureBuilder builder = new StructureBuilder(level, template, Direction.SOUTH, origin);
		builder.instantConstruction();
		List<ItemStack> slots = null;
		for (BlockPos p : BlockPos.betweenClosed(builder.getBoundingBox().min, builder.getBoundingBox().max)) {
			if (level.getBlockEntity(p) instanceof ChestBlockEntity chest) {
				slots = new ArrayList<>();
				for (int i = 0; i < chest.getContainerSize(); i++) {
					slots.add(chest.getItem(i).copy());
				}
				chest.clearContent();
			}
		}
		for (BlockPos p : BlockPos.betweenClosed(builder.getBoundingBox().min, builder.getBoundingBox().max)) {
			level.setBlock(p, Blocks.AIR.defaultBlockState(), 2 | 16);
		}
		return slots;
	}

	private static String describe(List<ItemStack> slots) {
		StringBuilder b = new StringBuilder();
		for (int i = 0; i < slots.size(); i++) {
			if (!slots.get(i).isEmpty()) {
				b.append(' ').append(i).append('=').append(slots.get(i).getCount()).append('x').append(slots.get(i).getItem());
			}
		}
		return b.toString();
	}

	private static List<ItemStack> place(GameTestHelper helper, String name, TemplateRuleBlockInventory rule, int x) {
		try {
			new ContentMap.Parser().parse(JsonParser.parseString(ROWS).getAsJsonObject());
			return build(helper.getLevel(), oneChest(name, rule), helper.absolutePos(BlockPos.ZERO).offset(x, 40, 0));
		}
		finally {
			ContentMap.resetToBuiltIn();
		}
	}

	/* a chest with loot settings: the real slot 0 item stays, the stand-in of the missing-mod item is in its own slot */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "content_stand_in_slot")
	public static void lootSettingsChestKeepsSlots(GameTestHelper helper) {
		List<ItemStack> slots = place(helper, "gametest_stand_in_slot_loot_settings", chestRule("ancientwarfarestructure:advanced_loot_chest",
				"ancientwarfarestructure:advanced_loot_chest_tile", LOOT_SETTINGS,
				"{Slot:0b,id:\"minecraft:beetroot_seeds\",Count:2b,Damage:0s},{Slot:4b,id:\"minecraft:golden_apple\",Count:1b,Damage:0s},"
						+ "{Slot:9b,id:\"aw_test:ss_blade\",Count:1b,Damage:0s}"), 0);
		check(helper, slots != null, "no chest placed");
		String all = describe(slots);
		check(helper, slots.get(0).is(Items.BEETROOT_SEEDS) && slots.get(0).getCount() == 2, "real slot 0 item lost:" + all);
		check(helper, slots.get(4).is(Items.GOLDEN_APPLE), "real slot 4 item lost:" + all);
		check(helper, slots.get(9).is(Items.IRON_SWORD), "stand-in not in its slot 9:" + all);
		helper.succeed();
	}

	/* a chest holding the egg of a missing mob: the stand-in mob's egg is in the egg's slot, slot 0 keeps its real item */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "content_stand_in_slot")
	public static void missingMobEggKeepsItsSlot(GameTestHelper helper) {
		List<ItemStack> slots = place(helper, "gametest_stand_in_slot_egg", chestRule("minecraft:chest", "minecraft:chest", "",
				"{Slot:0b,id:\"minecraft:beetroot_seeds\",Count:2b,Damage:0s},"
						+ "{Slot:5b,id:\"minecraft:spawn_egg\",Count:2b,Damage:0s,tag:{EntityTag:{id:\"aw_test:ss_beast\"}}}"), 4);
		check(helper, slots != null, "no chest placed");
		String all = describe(slots);
		check(helper, slots.get(0).is(Items.BEETROOT_SEEDS) && slots.get(0).getCount() == 2, "real slot 0 item lost:" + all);
		check(helper, slots.get(5).is(Items.COW_SPAWN_EGG) && slots.get(5).getCount() == 2, "egg not in its slot 5:" + all);
		helper.succeed();
	}
}
