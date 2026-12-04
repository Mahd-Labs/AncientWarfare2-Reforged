package net.shadowmage.ancientwarfare.structure.gametest;

import com.google.gson.JsonParser;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.TagParser;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.core.Direction;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.structure.config.AWStructureStatics;
import net.shadowmage.ancientwarfare.structure.registry.BiomeSubstitutions;
import net.shadowmage.ancientwarfare.structure.registry.ContentMap;
import net.shadowmage.ancientwarfare.structure.template.plugin.defaultplugins.blockrules.TemplateRuleVanillaBlocks;
import net.shadowmage.ancientwarfare.structure.template.plugin.defaultplugins.entityrules.TemplateRuleEntity;
import net.shadowmage.ancientwarfare.structure.util.BiomeNameResolver;
import net.shadowmage.ancientwarfare.structure.util.ContentReport;
import net.shadowmage.ancientwarfare.structure.util.ContentResolver;
import net.shadowmage.ancientwarfare.structure.util.LegacyBiomes;
import net.shadowmage.ancientwarfare.structure.util.LegacyItemStacks;
import net.shadowmage.ancientwarfare.structure.util.MissingBiomeReport;

import java.util.Map;

/*
 * Block, item and entity ids of templates that do not exist in the game take the same mod's renamed or successor id
 * from registry/structure/content_map.json (tier 1). Rows used here are put over the built-in rows and taken back in
 * the same call. The test server has none of the mods of the built-in rows, so the rows here map test ids to vanilla
 * ids.
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class ContentMappingGameTests {
	private static final String TEMPLATE = "automation_empty";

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

	//a rule of a 1.12 template (no data version) with the given block state data
	private static TemplateRuleVanillaBlocks blockRule(String blockStateSnbt) {
		TemplateRuleVanillaBlocks rule = new TemplateRuleVanillaBlocks();
		rule.parseRule(nbt("{blockState:" + blockStateSnbt + "}"));
		return rule;
	}

	private static TemplateRuleEntity<?> entityRule(String mobId) {
		TemplateRuleEntity<?> rule = new TemplateRuleEntity<>();
		rule.parseRule(nbt("{mobID:\"" + mobId + "\",entityData:{}}"));
		return rule;
	}

	//a same-mod row fills a block (with the 1.12 properties the new block has), an item stack and an entity
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "content_map")
	public static void sameModRowFillsBlockItemAndEntity(GameTestHelper helper) {
		BlockState before;
		BlockState after;
		ItemStack stack;
		String entity;
		try {
			rows("{\"blocks\": {\"aw_test:old_stairs\": {\"tier1\": \"minecraft:oak_stairs\"}},"
					+ "\"items\": {\"aw_test:old_gem\": {\"tier1\": \"minecraft:emerald\"}},"
					+ "\"entities\": {\"aw_test:old_pig\": {\"tier1\": \"minecraft:pig\"}}}");
			TemplateRuleVanillaBlocks rule = blockRule("{blockName:\"aw_test:old_stairs\",properties:{facing:\"east\",half:\"top\"}}");
			before = rule.getState(0);
			rule.bindContent("gametest_content");
			after = rule.getState(0);
			stack = LegacyItemStacks.read(nbt("{id:\"aw_test:old_gem\",Count:3b,Damage:0s}"));
			TemplateRuleEntity<?> mob = entityRule("aw_test:old_pig");
			mob.bindContent("gametest_content");
			entity = mob.getBoundEntityId().toString();
		}
		finally {
			ContentMap.resetToBuiltIn();
		}
		check(helper, before.is(Blocks.AIR), "before the bind pass the rule is " + before);
		check(helper, after.is(Blocks.OAK_STAIRS) && after.getValue(StairBlock.FACING) == Direction.EAST && after.getValue(StairBlock.HALF) == net.minecraft.world.level.block.state.properties.Half.TOP,
				"block after the bind pass: " + after);
		check(helper, stack.is(Items.EMERALD) && stack.getCount() == 3, "item: " + stack);
		check(helper, entity.equals("minecraft:pig"), "entity: " + entity);
		ContentReport.Entry block = ContentReport.INSTANCE.get(ContentMap.Kind.BLOCK, "aw_test:old_stairs");
		check(helper, block != null && block.result().source() == ContentResolver.Source.TIER1 && block.templates().contains("gametest_content"), "block report: " + block);
		helper.succeed();
	}

	//an id with no row stays as before (air, an empty stack, the old entity id that creates nothing) and is reported
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "content_map")
	public static void noRowStaysAsTodayAndIsCounted(GameTestHelper helper) {
		TemplateRuleVanillaBlocks rule = blockRule("{blockName:\"aw_test:no_row_block\"}");
		rule.bindContent("gametest_content_none");
		ItemStack stack = LegacyItemStacks.read(nbt("{id:\"aw_test:no_row_item\",Count:1b,Damage:0s}"));
		TemplateRuleEntity<?> mob = entityRule("aw_test:no_row_mob");
		mob.bindContent("gametest_content_none");
		check(helper, rule.getState(0).is(Blocks.AIR), "block: " + rule.getState(0));
		check(helper, stack.isEmpty(), "item: " + stack);
		check(helper, mob.getBoundEntityId().toString().equals("aw_test:no_row_mob"), "entity: " + mob.getBoundEntityId());
		for (ContentMap.Kind kind : ContentMap.Kind.values()) {
			String id = "aw_test:no_row_" + (kind == ContentMap.Kind.BLOCK ? "block" : kind == ContentMap.Kind.ITEM ? "item" : "mob");
			ContentReport.Entry entry = ContentReport.INSTANCE.get(kind, id);
			check(helper, entry != null && ContentResolver.NO_ROW.equals(entry.result().reason()), kind + " report: " + entry);
		}
		helper.succeed();
	}

	//rows for ids that exist are never used
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "content_map")
	public static void existingIdNeverSubstituted(GameTestHelper helper) {
		BlockState block;
		ItemStack stack;
		String entity;
		try {
			rows("{\"blocks\": {\"minecraft:stone\": {\"tier1\": \"minecraft:dirt\"}},"
					+ "\"items\": {\"minecraft:stick\": {\"tier1\": \"minecraft:diamond\"}},"
					+ "\"entities\": {\"minecraft:pig\": {\"tier1\": \"minecraft:cow\"}}}");
			TemplateRuleVanillaBlocks rule = blockRule("{blockName:\"minecraft:stone\"}");
			rule.bindContent("gametest_content_exact");
			block = rule.getState(0);
			stack = LegacyItemStacks.read(nbt("{id:\"minecraft:stick\",Count:2b,Damage:0s}"));
			TemplateRuleEntity<?> mob = entityRule("minecraft:pig");
			mob.bindContent("gametest_content_exact");
			entity = mob.getBoundEntityId().toString();
		}
		finally {
			ContentMap.resetToBuiltIn();
		}
		check(helper, block.is(Blocks.STONE), "block: " + block);
		check(helper, stack.is(Items.STICK) && stack.getCount() == 2, "item: " + stack);
		check(helper, entity.equals("minecraft:pig"), "entity: " + entity);
		check(helper, ContentReport.INSTANCE.get(ContentMap.Kind.BLOCK, "minecraft:stone") == null, "minecraft:stone is in the report");
		helper.succeed();
	}

	//an owner's content_map.json is merged over the built-in rows: its rows replace those of the same id, the rest stay
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "content_map")
	public static void overrideRowsMergeOverBuiltIn(GameTestHelper helper) {
		ContentMap.Row goldpile;
		ContentMap.Row silverpile;
		ContentMap.Row added;
		ContentResolver.Result resolved;
		try {
			rows("{\"blocks\": {\"iceandfire:goldpile\": {\"tier1\": \"minecraft:gold_block\"}, \"aw_test:owner_row\": {\"tier1\": \"minecraft:stone\"}}}");
			goldpile = ContentMap.rows(ContentMap.Kind.BLOCK).get("iceandfire:goldpile");
			silverpile = ContentMap.rows(ContentMap.Kind.BLOCK).get("iceandfire:silverpile");
			added = ContentMap.rows(ContentMap.Kind.BLOCK).get("aw_test:owner_row");
			resolved = ContentResolver.resolve(ContentMap.Kind.BLOCK, "iceandfire:goldpile");
		}
		finally {
			ContentMap.resetToBuiltIn();
		}
		check(helper, goldpile != null && goldpile.tier1().equals("minecraft:gold_block"), "owner's goldpile row: " + goldpile);
		check(helper, silverpile != null && silverpile.tier1().equals("iceandfire:silver_pile"), "built-in silverpile row: " + silverpile);
		check(helper, added != null && added.tier1().equals("minecraft:stone"), "owner's new row: " + added);
		check(helper, resolved.source() == ContentResolver.Source.TIER1 && resolved.id().equals("minecraft:gold_block"), "goldpile resolves to " + resolved);
		ContentResolver.Result restored = ContentResolver.resolve(ContentMap.Kind.BLOCK, "iceandfire:goldpile");
		check(helper, restored.source() == ContentResolver.Source.SKIPPED && restored.reason().startsWith(ContentResolver.TIER1_MISSING), "after the reset goldpile gives " + restored);
		helper.succeed();
	}

	//1.12 properties the new block lacks, or values it does not accept, are dropped instead of throwing
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "content_map")
	public static void propertyMismatchDoesNotThrow(GameTestHelper helper) {
		BlockState wheat;
		try {
			rows("{\"blocks\": {\"aw_test:old_crop\": {\"tier1\": \"minecraft:wheat\"}}}");
			TemplateRuleVanillaBlocks rule = blockRule("{blockName:\"aw_test:old_crop\",properties:{age:\"9\",variant:\"barley\",facing:\"up\"}}");
			rule.bindContent("gametest_content_props");
			wheat = rule.getState(0);
		}
		catch (RuntimeException e) {
			helper.fail("the bind pass threw: " + e);
			return;
		}
		finally {
			ContentMap.resetToBuiltIn();
		}
		check(helper, wheat.is(Blocks.WHEAT) && wheat.getValue(CropBlock.AGE) == 0, "block: " + wheat);
		ContentReport.Entry entry = ContentReport.INSTANCE.get(ContentMap.Kind.BLOCK, "aw_test:old_crop");
		check(helper, entry != null && entry.droppedProperties().containsAll(java.util.List.of("age=9", "variant=barley", "facing=up")), "dropped: " + (entry == null ? "no entry" : entry.droppedProperties()));
		helper.succeed();
	}

	//the start-up line counts distinct missing biome names, blocks, items and entities of a known set
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "content_map")
	public static void startLineCountsAllKinds(GameTestHelper helper) {
		MissingBiomeReport biomes = new MissingBiomeReport();
		biomes.record("biomesoplenty:mangrove", BiomeNameResolver.resolve("biomesoplenty:mangrove", LegacyBiomes.biomeIndex(), BiomeSubstitutions.rows(), true), "t1");
		ContentReport content = new ContentReport();
		ContentResolver.Result t1 = new ContentResolver.Result("minecraft:stone", ContentResolver.Source.TIER1, "");
		ContentResolver.Result none = new ContentResolver.Result("aw_test:x", ContentResolver.Source.SKIPPED, ContentResolver.NO_ROW);
		ContentResolver.Result exact = new ContentResolver.Result("minecraft:dirt", ContentResolver.Source.EXACT, "");
		for (String template : java.util.List.of("t1", "t2")) {
			content.record(ContentMap.Kind.BLOCK, "aw_test:block_a", t1, template);
			content.record(ContentMap.Kind.BLOCK, "aw_test:block_b", none, template);
			content.record(ContentMap.Kind.BLOCK, "minecraft:dirt", exact, template);
			content.record(ContentMap.Kind.ITEM, "aw_test:item_a", t1, template);
			content.record(ContentMap.Kind.ENTITY, "aw_test:mob_a", none, template);
		}
		String line = ContentReport.infoLine(biomes, content);
		check(helper, ("Structure templates: 1 biome names, 2 blocks, 1 items and 1 entities do not exist in this game; 3 were substituted, 2 were skipped; "
				+ "see logs/debug.log or /awstructure missing").equals(line), "line: " + line);
		check(helper, ContentReport.infoLine(new MissingBiomeReport(), new ContentReport()) == null, "an empty report gives a line");
		helper.succeed();
	}

	//content_mapping_enabled = false: rows are not used
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "content_map")
	public static void switchOffKeepsToday(GameTestHelper helper) {
		boolean saved = AWStructureStatics.contentMappingEnabled;
		ContentResolver.Result result;
		BlockState state;
		try {
			AWStructureStatics.contentMappingEnabled = false;
			rows("{\"blocks\": {\"aw_test:old_off\": {\"tier1\": \"minecraft:stone\"}}}");
			result = ContentResolver.resolve(ContentMap.Kind.BLOCK, "aw_test:old_off");
			TemplateRuleVanillaBlocks rule = blockRule("{blockName:\"aw_test:old_off\"}");
			rule.bindContent("gametest_content_off");
			state = rule.getState(0);
		}
		finally {
			AWStructureStatics.contentMappingEnabled = saved;
			ContentMap.resetToBuiltIn();
		}
		check(helper, result.source() == ContentResolver.Source.SKIPPED && ContentResolver.MAPPING_OFF.equals(result.reason()), "result: " + result);
		check(helper, state.is(Blocks.AIR), "block: " + state);
		helper.succeed();
	}

	//the shipped rows hold the Ice and Fire Community Edition renames
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "content_map")
	public static void builtInRowsHoldIceAndFireRenames(GameTestHelper helper) {
		Map<String, String> blocks = Map.of("iceandfire:goldpile", "iceandfire:gold_pile", "iceandfire:silverpile", "iceandfire:silver_pile");
		Map<String, String> entities = Map.of("iceandfire:firedragon", "iceandfire:fire_dragon", "iceandfire:icedragon", "iceandfire:ice_dragon",
				"iceandfire:seaserpent", "iceandfire:sea_serpent", "iceandfire:dragonskull", "iceandfire:dragon_skull", "iceandfire:if_troll", "iceandfire:troll",
				"iceandfire:if_hydra", "iceandfire:hydra", "iceandfire:if_pixie", "iceandfire:pixie", "iceandfire:if_mob_skull", "iceandfire:mob_skull");
		blocks.forEach((old, now) -> {
			ContentMap.Row row = ContentMap.rows(ContentMap.Kind.BLOCK).get(old);
			check(helper, row != null && row.tier1().equals(now), old + ": " + row);
		});
		entities.forEach((old, now) -> {
			ContentMap.Row row = ContentMap.rows(ContentMap.Kind.ENTITY).get(old);
			check(helper, row != null && row.tier1().equals(now), old + ": " + row);
		});
		helper.succeed();
	}
}
