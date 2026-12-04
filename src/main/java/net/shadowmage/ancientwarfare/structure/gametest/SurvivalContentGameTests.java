package net.shadowmage.ancientwarfare.structure.gametest;

import com.google.gson.JsonParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.TagParser;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.structure.api.TemplateRuleBlock;
import net.shadowmage.ancientwarfare.structure.config.AWStructureStatics;
import net.shadowmage.ancientwarfare.structure.init.AWStructureBlocks;
import net.shadowmage.ancientwarfare.structure.registry.ContentMap;
import net.shadowmage.ancientwarfare.structure.template.StructureTemplate;
import net.shadowmage.ancientwarfare.structure.template.StructureTemplateManager;
import net.shadowmage.ancientwarfare.structure.template.build.StructureBuilderTicked;
import net.shadowmage.ancientwarfare.structure.template.build.validation.StructureValidationType;
import net.shadowmage.ancientwarfare.structure.template.build.validation.properties.StructureValidationProperties;
import net.shadowmage.ancientwarfare.structure.template.plugin.defaultplugins.blockrules.TemplateRuleVanillaBlocks;
import net.shadowmage.ancientwarfare.structure.tile.TileDraftingStation;
import net.shadowmage.ancientwarfare.structure.util.SurvivalContent;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/*
 * Content mapping P6: survival builds store their picks. A template whose one rule
 * is an old block with two tier 3 stand-ins (two "mods"): the drafting station lists the picked stand-in as a resource
 * and stores the pick, the builder takes the pick from the station and places it, and a pack change during the build
 * (content_mod_priority now names the other mod, the builder saved and loaded) does not change the blocks it places.
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class SurvivalContentGameTests {
	private static final String TEMPLATE = "automation_empty";
	private static final String NAME = "gametest_survival_p6";

	private static final String SEATS = "{\"blocks\": {\"aw_test:old_seat\": {\"class\": \"block:aw_test_seat\"}},"
			+ "\"block_classes\": {\"block:aw_test_seat\": {\"safe_tier3\": true, \"tiers\": ["
			+ "{\"tier\": 3, \"candidates\": [{\"rank\": 1, \"mod\": \"mod_a\", \"mode\": \"single\", \"members\": [{\"id\": \"minecraft:oak_planks\"}]},"
			+ "{\"rank\": 2, \"mod\": \"mod_b\", \"mode\": \"single\", \"members\": [{\"id\": \"minecraft:spruce_planks\"}]}]}]}}}";

	private static void check(GameTestHelper helper, boolean condition, String message) {
		if (!condition) {
			helper.fail(message);
		}
	}

	//two old ids of one class: blend_by_id, each with its own member ("for")
	private static final String BEDDING = "{\"blocks\": {\"aw_test:old_red\": {\"class\": \"block:aw_test_bedding\"}, \"aw_test:old_blue\": {\"class\": \"block:aw_test_bedding\"}},"
			+ "\"block_classes\": {\"block:aw_test_bedding\": {\"safe_tier3\": true, \"tiers\": ["
			+ "{\"tier\": 3, \"candidates\": [{\"rank\": 1, \"mod\": \"mod_a\", \"mode\": \"blend_by_id\", \"members\": ["
			+ "{\"id\": \"minecraft:red_wool\", \"for\": [\"aw_test:old_red\"]}, {\"id\": \"minecraft:blue_wool\", \"for\": [\"aw_test:old_blue\"]}]}]}]}}}";

	private static StructureTemplate template() throws com.mojang.brigadier.exceptions.CommandSyntaxException {
		return template(NAME, 3, "aw_test:old_seat");
	}

	//a size x 1 x size template; cell i takes rule (i % ids) + 1, rule n is old id n
	private static StructureTemplate template(String name, int size, String... oldIds) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
		Map<Integer, TemplateRuleBlock> rules = new HashMap<>();
		for (int i = 0; i < oldIds.length; i++) {
			TemplateRuleVanillaBlocks rule = new TemplateRuleVanillaBlocks();
			rule.parseRule(TagParser.parseTag("{blockState:{blockName:\"" + oldIds[i] + "\"}}"));
			rule.bindContent(name);
			rule.ruleNumber = i + 1;
			rules.put(i + 1, rule);
		}
		StructureTemplate template = new StructureTemplate(name, Collections.emptySet(), new Vec3i(size, 1, size), Vec3i.ZERO);
		template.setBlockRules(rules);
		template.setEntityRules(new HashMap<>());
		short[] data = new short[size * size];
		for (int i = 0; i < data.length; i++) {
			data[i] = (short) (i % oldIds.length + 1);
		}
		template.setTemplateData(data);
		template.setValidationSettings(StructureValidationType.GROUND.getValidator());
		template.getValidationSettings().setPropertyValue(StructureValidationProperties.SURVIVAL, true);
		return template;
	}

	private static List<Block> placed(ServerLevel level, StructureBuilderTicked builder) {
		List<Block> blocks = new ArrayList<>();
		for (BlockPos p : BlockPos.betweenClosed(builder.getBoundingBox().min, builder.getBoundingBox().max)) {
			blocks.add(level.getBlockState(p).getBlock());
		}
		return blocks;
	}

	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "content_map_p6", timeoutTicks = 200)
	public static void survivalBuildKeepsItsStandIn(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		List<String> before = AWStructureStatics.contentModPriority;
		List<ItemStack> needed;
		CompoundTag picks;
		Block picked = null;
		Block other = null;
		List<Block> halfway;
		List<Block> finished;
		boolean absentLeftOut;
		BlockState fresh = null;
		BlockPos origin = helper.absolutePos(new BlockPos(1, 30, 1));
		StructureBuilderTicked builder = null;
		try {
			new ContentMap.Parser().parse(JsonParser.parseString(SEATS).getAsJsonObject());
			StructureTemplate template = template();
			check(helper, template.getBlockRules().get(1).getContentChoice() != null, "the old seat has no tier 3 choice");
			StructureTemplateManager.addBoundTemplate(template);

			//the drafting station: picks when the template is chosen, lists the stand-in, stores the pick
			BlockPos stationPos = helper.absolutePos(new BlockPos(1, 2, 1));
			level.setBlock(stationPos, AWStructureBlocks.DRAFTING_STATION.get().defaultBlockState(), 3);
			TileDraftingStation station = (TileDraftingStation) level.getBlockEntity(stationPos);
			station.setTemplate(NAME);
			needed = station.getNeededResources();
			picks = station.getContentPicks().copy();
			BlockState pickedState = SurvivalContent.state(picks, 1, BlockPos.ZERO);
			check(helper, pickedState != null, "the station stored no pick: " + picks);
			picked = pickedState.getBlock();
			other = picked == Blocks.OAK_PLANKS ? Blocks.SPRUCE_PLANKS : Blocks.OAK_PLANKS;

			//the builder item carries the station's pick (ItemBlockStructureBuilder); build part of it
			builder = new StructureBuilderTicked(level, template, Direction.SOUTH, origin);
			builder.setContentPicks(picks);
			int ticks = 0;
			while (!builder.isFinished() && ticks < 400 && placed(level, builder).stream().filter(b -> b != Blocks.AIR).count() < 4) {
				builder.tick();
				ticks++;
			}
			halfway = placed(level, builder);

			//the pack changes: the other mod is now first; the builder is saved and loaded, then finishes
			AWStructureStatics.contentModPriority = List.of(other == Blocks.OAK_PLANKS ? "mod_a" : "mod_b");
			fresh = SurvivalContent.state(SurvivalContent.choose(template, level), 1, BlockPos.ZERO);
			CompoundTag save = new CompoundTag();
			builder.writeToNBT(save);
			StructureBuilderTicked loaded = new StructureBuilderTicked();
			loaded.setWorld(level);
			loaded.readFromNBT(save);
			while (!loaded.isFinished() && ticks < 800) {
				loaded.tick();
				ticks++;
			}
			finished = placed(level, loaded);

			//a stored pick whose block is not installed any more places nothing
			CompoundTag gone = picks.copy();
			gone.getCompound("rules").getCompound("1").getList("members", 10).getCompound(0).putString("id", "aw_test_absent:seat");
			absentLeftOut = SurvivalContent.state(gone, 1, BlockPos.ZERO) == null;
		}
		catch (com.mojang.brigadier.exceptions.CommandSyntaxException e) {
			throw new IllegalStateException(e);
		}
		finally {
			AWStructureStatics.contentModPriority = before;
			ContentMap.resetToBuiltIn();
			StructureTemplateManager.removeTemplate(NAME);
			if (builder != null) {
				for (BlockPos p : BlockPos.betweenClosed(builder.getBoundingBox().min, builder.getBoundingBox().max)) {
					level.setBlock(p, Blocks.AIR.defaultBlockState(), 2 | 16);
				}
			}
		}
		Block pickedBlock = picked;
		int count = needed.stream().filter(s -> s.is(pickedBlock.asItem())).mapToInt(ItemStack::getCount).sum();
		check(helper, count == 9, "drafting station resources: " + needed + " (want 9 x " + picked + ")");
		Block otherBlock = other;
		check(helper, needed.stream().noneMatch(s -> s.is(otherBlock.asItem())), "resources name the other stand-in: " + needed);
		Set<Block> halfwaySet = new HashSet<>(halfway);
		halfwaySet.remove(Blocks.AIR);
		check(helper, halfwaySet.equals(Set.of(picked)), "halfway the builder placed " + halfway + " (want " + picked + ")");
		check(helper, fresh != null && fresh.getBlock() == other, "the pack change does not change a fresh pick: " + fresh);
		check(helper, Collections.frequency(finished, picked) == 9, "the finished build: " + finished + " (want 9 x " + picked + ", no " + other + ")");
		check(helper, absentLeftOut, "a picked block that is not installed is still placed");
		helper.succeed();
	}

	//two old ids of one class whose "for" members differ: each keeps its own stand-in at the station, in the build and as
	//world gen would place it (ContentPicker.pick per rule with the class key)
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "content_map_p6", timeoutTicks = 200)
	public static void twoOldIdsOfOneClassKeepTheirOwnStandIns(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		String name = NAME + "_bedding";
		List<ItemStack> needed;
		List<String> worldGen = new ArrayList<>();
		List<String> survival = new ArrayList<>();
		List<Block> finished;
		StructureBuilderTicked builder = null;
		try {
			new ContentMap.Parser().parse(JsonParser.parseString(BEDDING).getAsJsonObject());
			StructureTemplate template = template(name, 2, "aw_test:old_red", "aw_test:old_blue");
			StructureTemplateManager.addBoundTemplate(template);
			BlockPos stationPos = helper.absolutePos(new BlockPos(1, 2, 1));
			level.setBlock(stationPos, AWStructureBlocks.DRAFTING_STATION.get().defaultBlockState(), 3);
			TileDraftingStation station = (TileDraftingStation) level.getBlockEntity(stationPos);
			station.setTemplate(name);
			needed = station.getNeededResources();
			CompoundTag picks = station.getContentPicks().copy();
			for (int n = 1; n <= 2; n++) {
				TemplateRuleBlock rule = template.getBlockRules().get(n);
				long key = net.shadowmage.ancientwarfare.structure.util.ContentPicker.key(net.shadowmage.ancientwarfare.structure.util.ContentPicker.worldSeed(level), name, BlockPos.ZERO, rule.getContentChoice().cls());
				worldGen.add(net.shadowmage.ancientwarfare.structure.util.ContentPicker.pick(rule.getContentChoice(), key, BlockPos.ZERO, AWStructureStatics.contentModPriority));
				BlockState state = SurvivalContent.state(picks, n, BlockPos.ZERO);
				survival.add(state == null ? "none" : net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString());
			}
			builder = new StructureBuilderTicked(level, template, Direction.SOUTH, helper.absolutePos(new BlockPos(1, 30, 1)));
			builder.setContentPicks(picks);
			int ticks = 0;
			while (!builder.isFinished() && ticks < 400) {
				builder.tick();
				ticks++;
			}
			finished = placed(level, builder);
		}
		catch (com.mojang.brigadier.exceptions.CommandSyntaxException e) {
			throw new IllegalStateException(e);
		}
		finally {
			ContentMap.resetToBuiltIn();
			StructureTemplateManager.removeTemplate(name);
			if (builder != null) {
				for (BlockPos p : BlockPos.betweenClosed(builder.getBoundingBox().min, builder.getBoundingBox().max)) {
					level.setBlock(p, Blocks.AIR.defaultBlockState(), 2 | 16);
				}
			}
		}
		check(helper, worldGen.equals(List.of("minecraft:red_wool", "minecraft:blue_wool")), "world gen picks: " + worldGen);
		check(helper, survival.equals(worldGen), "survival picks " + survival + " differ from world gen " + worldGen);
		int red = needed.stream().filter(s -> s.is(Blocks.RED_WOOL.asItem())).mapToInt(ItemStack::getCount).sum();
		int blue = needed.stream().filter(s -> s.is(Blocks.BLUE_WOOL.asItem())).mapToInt(ItemStack::getCount).sum();
		check(helper, red == 2 && blue == 2, "drafting station resources: " + needed + " (want 2 red wool, 2 blue wool)");
		check(helper, Collections.frequency(finished, Blocks.RED_WOOL) == 2 && Collections.frequency(finished, Blocks.BLUE_WOOL) == 2, "the finished build: " + finished);
		helper.succeed();
	}

	//a template sent to a client (serializeNBT / deserializeNBT, a dedicated server) keeps its rule numbers, so the
	//preview finds the builder item's stored stand-ins
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "content_map_p6")
	public static void templateSentToClientKeepsRuleNumbers(GameTestHelper helper) {
		StructureTemplate copy;
		CompoundTag picks;
		try {
			new ContentMap.Parser().parse(JsonParser.parseString(BEDDING).getAsJsonObject());
			StructureTemplate template = template(NAME + "_sent", 2, "aw_test:old_red", "aw_test:old_blue");
			picks = SurvivalContent.choose(template, helper.getLevel());
			copy = StructureTemplate.deserializeNBT(template.serializeNBT());
		}
		catch (com.mojang.brigadier.exceptions.CommandSyntaxException e) {
			throw new IllegalStateException(e);
		}
		finally {
			ContentMap.resetToBuiltIn();
		}
		List<String> numbers = new ArrayList<>();
		copy.getBlockRules().forEach((n, rule) -> numbers.add(n + "=" + rule.ruleNumber));
		check(helper, copy.getBlockRules().size() == 2 && copy.getBlockRules().entrySet().stream().allMatch(e -> e.getValue().ruleNumber == e.getKey()), "rule numbers after the trip: " + numbers);
		List<String> drawn = new ArrayList<>();
		for (BlockPos pos : List.of(new BlockPos(0, 0, 0), new BlockPos(1, 0, 0))) {
			copy.getRuleAt(pos).ifPresent(rule -> {
				BlockState state = SurvivalContent.state(picks, rule.ruleNumber, pos);
				drawn.add(state == null ? "air" : state.getBlock().toString());
			});
		}
		check(helper, drawn.size() == 2 && !drawn.contains("air"), "the preview would draw: " + drawn);
		helper.succeed();
	}
}
