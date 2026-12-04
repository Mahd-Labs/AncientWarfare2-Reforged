package net.shadowmage.ancientwarfare.structure.gametest;

import com.google.gson.JsonParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.nbt.TagParser;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.npc.trade.FactionTrade;
import net.shadowmage.ancientwarfare.npc.trade.FactionTradeList;
import net.shadowmage.ancientwarfare.structure.api.TemplateRuleBlock;
import net.shadowmage.ancientwarfare.structure.registry.ContentMap;
import net.shadowmage.ancientwarfare.structure.template.StructureTemplate;
import net.shadowmage.ancientwarfare.structure.template.build.StructureBuilder;
import net.shadowmage.ancientwarfare.structure.template.build.validation.StructureValidationType;
import net.shadowmage.ancientwarfare.structure.template.plugin.defaultplugins.blockrules.TemplateRuleBlockTile;
import net.shadowmage.ancientwarfare.structure.tile.TileAdvancedSpawner;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/*
 * A stand-in item in a trader's trade (the spawner entry's custom data, as in the market templates) stays at its place
 * in the trade's inputs and outputs: AW's trade lists keep the place in a lower-case "slot". Real path: a 1.12 advanced
 * spawner rule parsed like a template line, placed by a StructureBuilder, the trade read back from the placed spawner.
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class ContentTradeSlotGameTests {
	private static final String TEMPLATE = "automation_empty";

	private static final String ROWS = "{\"items\": {\"aw_test:ts_blade\": {\"class\": \"item:aw_test_ts_weapon\", \"value\": \"uncommon\"}},"
			+ "\"item_classes\": {\"item:aw_test_ts_weapon\": {\"safe_tier3\": true, \"tiers\": [{\"tier\": 3, \"candidates\": ["
			+ "{\"rank\": 1, \"mod\": \"minecraft\", \"mode\": \"single\", \"members\": [{\"id\": \"minecraft:iron_sword\", \"value\": \"uncommon\"}]}]}]}}}";

	/* one trade: inputs slot 0 emeralds (real), slot 1 a missing-mod item; outputs slot 0 an iron hoe (real), slot 1 the missing item */
	private static final String TRADE = "{refillFrequency:6000,currentAvailable:10,maxAvailable:10,refillTime:-1L,"
			+ "inputItems:[{id:\"minecraft:emerald\",Count:3b,slot:0,Damage:0s},{id:\"aw_test:ts_blade\",Count:1b,slot:1,Damage:0s}],"
			+ "outputItems:[{id:\"minecraft:iron_hoe\",Count:1b,slot:0,Damage:0s},{id:\"aw_test:ts_blade\",Count:1b,slot:1,Damage:0s}]}";

	private static final String RULE = "{blockState:{blockName:\"ancientwarfarestructure:advanced_spawner\",properties:{transparent:\"true\"}},teData:{"
			+ "id:\"ancientwarfarestructure:advanced_spawner_tile\",spawnerSettings:{minDelay:10,spawnDelay:4,lightSensitive:0b,spawnGroups:[{groupWeight:1,settingsList:["
			+ "{remainingSpawnCount:1,hostile:1b,maxToSpawn:1,minToSpawn:1,entityId:\"ancientwarfarenpc:faction.trader\",customTag:{factionName:\"nogg\","
			+ "tradeList:{tradeList:[" + TRADE + "]}}}]}],playerRange:32,inventory:{Size:9,Items:[]},spawnRange:0,transparent:1b,maxDelay:10,"
			+ "spawnYOffset:0,xpToDrop:0,mobRange:0,debugMode:0b,maxNearbyMonsters:0}}}";

	private static void check(GameTestHelper helper, boolean condition, String message) {
		if (!condition) {
			helper.fail(message);
		}
	}

	private static StructureTemplate oneSpawner(TemplateRuleBlock rule) {
		StructureTemplate template = new StructureTemplate("gametest_trade_slot", Collections.emptySet(), new Vec3i(1, 1, 1), Vec3i.ZERO);
		rule.ruleNumber = 1;
		Map<Integer, TemplateRuleBlock> rules = new HashMap<>();
		rules.put(1, rule);
		template.setBlockRules(rules);
		template.setEntityRules(new HashMap<>());
		template.setTemplateData(new short[] {1});
		template.setValidationSettings(StructureValidationType.GROUND.getValidator());
		return template;
	}

	/* the trade list of the placed spawner's first entry, null when no spawner was placed */
	private static CompoundTag placedTradeList(ServerLevel level, BlockPos origin) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
		TemplateRuleBlockTile<?> rule = new TemplateRuleBlockTile<>();
		rule.parseRule(TagParser.parseTag(RULE));
		StructureBuilder builder = new StructureBuilder(level, oneSpawner(rule), Direction.SOUTH, origin);
		builder.instantConstruction();
		CompoundTag trades = null;
		for (BlockPos p : BlockPos.betweenClosed(builder.getBoundingBox().min, builder.getBoundingBox().max)) {
			if (level.getBlockEntity(p) instanceof TileAdvancedSpawner te) {
				CompoundTag data = te.saveWithoutMetadata(level.registryAccess());
				CompoundTag group = data.getCompound("spawnerSettings").getList("spawnGroups", Tag.TAG_COMPOUND).getCompound(0);
				trades = group.getList("settingsList", Tag.TAG_COMPOUND).getCompound(0).getCompound("customTag").getCompound("tradeList");
				level.removeBlockEntity(p);
			}
		}
		for (BlockPos p : BlockPos.betweenClosed(builder.getBoundingBox().min, builder.getBoundingBox().max)) {
			level.setBlock(p, Blocks.AIR.defaultBlockState(), 2 | 16);
		}
		return trades;
	}

	private static String describe(List<ItemStack> stacks) {
		StringBuilder b = new StringBuilder();
		for (int i = 0; i < stacks.size(); i++) {
			if (!stacks.get(i).isEmpty()) {
				b.append(' ').append(i).append('=').append(stacks.get(i).getCount()).append('x').append(stacks.get(i).getItem());
			}
		}
		return b.toString();
	}

	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "content_trade_slot")
	public static void traderTradeKeepsItsPlaces(GameTestHelper helper) {
		CompoundTag trades;
		try {
			new ContentMap.Parser().parse(JsonParser.parseString(ROWS).getAsJsonObject());
			trades = placedTradeList(helper.getLevel(), helper.absolutePos(BlockPos.ZERO).offset(0, 40, 0));
		}
		catch (com.mojang.brigadier.exceptions.CommandSyntaxException e) {
			throw new IllegalArgumentException(e);
		}
		finally {
			ContentMap.resetToBuiltIn();
		}
		check(helper, trades != null, "no spawner placed");
		FactionTradeList list = new FactionTradeList();
		list.deserializeNBT(trades);
		check(helper, list.size() == 1, "trades read back: " + list.size() + " from " + trades);
		FactionTrade trade = list.get(0);
		String all = "in:" + describe(trade.getInput()) + " out:" + describe(trade.getOutput());
		check(helper, trade.getInput().get(0).is(Items.EMERALD) && trade.getInput().get(0).getCount() == 3, "real input in place 0 lost: " + all);
		check(helper, trade.getInput().get(1).is(Items.IRON_SWORD), "stand-in input not in place 1: " + all);
		check(helper, trade.getOutput().get(0).is(Items.IRON_HOE), "real output in place 0 lost: " + all);
		check(helper, trade.getOutput().get(1).is(Items.IRON_SWORD), "stand-in output not in place 1: " + all);
		helper.succeed();
	}
}
