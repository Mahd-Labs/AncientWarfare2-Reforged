package net.shadowmage.ancientwarfare.structure.gametest;

import com.google.gson.JsonParser;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.nbt.TagParser;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.structure.api.IStructureBuilder;
import net.shadowmage.ancientwarfare.structure.registry.ContentMap;
import net.shadowmage.ancientwarfare.structure.template.plugin.defaultplugins.blockrules.TemplateRuleBlockTile;
import net.shadowmage.ancientwarfare.structure.util.ContentPicker;
import net.shadowmage.ancientwarfare.structure.util.ContentReport;
import net.shadowmage.ancientwarfare.structure.util.ContentResolver;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;

/*
 * AW advanced spawners of templates go through the content map like template entities: an entry whose mob does not
 * exist takes its tier 1 id with its own data (the 1.12 Ice and Fire dragon colour upgraded), or a stand-in of its
 * class (the P3 refusals, one pick per class per structure, fewer spawns when stronger); with nothing bound the entry
 * stays as before. The test server has no Ice and Fire: "iceandfire:fire_dragon" is added to what exists for the bind.
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class SpawnerContentMapGameTests {
	private static final String TEMPLATE = "automation_empty";

	private static final String MOBS = "{\"entities\": {\"iceandfire:firedragon\": {\"tier1\": \"iceandfire:fire_dragon\"},"
			+ "\"aw_test:old_spawner_mob\": {\"class\": \"entit:aw_test_spawner\", \"role\": \"hostile\", \"strength\": 1, \"size\": \"0.6x2\"},"
			+ "\"aw_test:old_refused_mob\": {\"class\": \"entit:aw_test_refused\", \"role\": \"hostile\", \"strength\": 1, \"size\": \"0.6x2\"}},"
			+ "\"entity_classes\": {"
			+ "\"entit:aw_test_spawner\": {\"safe_tier3\": true, \"tiers\": [{\"tier\": 3, \"candidates\": [{\"rank\": 1, \"mod\": \"minecraft\", \"mode\": \"one_of\", \"members\": ["
			+ "{\"id\": \"minecraft:zombie\", \"role\": \"hostile\", \"strength\": 3, \"size\": \"0.6x1.95\"}, {\"id\": \"minecraft:husk\", \"role\": \"hostile\", \"strength\": 3, \"size\": \"0.6x1.95\"}]}]}]},"
			+ "\"entit:aw_test_refused\": {\"safe_tier3\": true, \"tiers\": [{\"tier\": 3, \"candidates\": [{\"rank\": 1, \"mod\": \"minecraft\", \"mode\": \"single\", \"members\": ["
			+ "{\"id\": \"minecraft:ravager\", \"role\": \"hostile\", \"strength\": 7, \"size\": \"0.5x0.5\"}]}]}]}}}";

	private static final Predicate<String> WITH_CE = id -> id.equals("iceandfire:fire_dragon") || ContentResolver.existsIn(ContentMap.Kind.ENTITY).test(id);

	private static void check(GameTestHelper helper, boolean condition, String message) {
		if (!condition) {
			helper.fail(message);
		}
	}

	private static String entry(String id, int min, int max, String custom) {
		return "{entityId:\"" + id + "\",hostile:0b,minToSpawn:" + min + ",maxToSpawn:" + max + ",remainingSpawnCount:-1,customTag:" + custom + "}";
	}

	private static TemplateRuleBlockTile<?> spawner(String... entries) {
		TemplateRuleBlockTile<?> rule = new TemplateRuleBlockTile<>();
		try {
			rule.parseRule(TagParser.parseTag("{blockState:{blockName:\"ancientwarfare:advanced_spawner\"},teData:{spawnerSettings:{spawnGroups:[{groupWeight:1,settingsList:["
					+ String.join(",", entries) + "]}]}}}"));
		}
		catch (com.mojang.brigadier.exceptions.CommandSyntaxException e) {
			throw new IllegalArgumentException(String.join(",", entries), e);
		}
		return rule;
	}

	private static List<CompoundTag> entries(CompoundTag data) {
		List<CompoundTag> list = new java.util.ArrayList<>();
		for (Tag group : data.getCompound("spawnerSettings").getList("spawnGroups", Tag.TAG_COMPOUND)) {
			for (Tag e : ((CompoundTag) group).getList("settingsList", Tag.TAG_COMPOUND)) {
				list.add((CompoundTag) e);
			}
		}
		return list;
	}

	private static IStructureBuilder structure(long seed) {
		return new IStructureBuilder() {
			@Override
			public boolean placeBlock(BlockPos pos, BlockState state, int priority) {
				return false;
			}

			@Override
			public long contentKey(String cls) {
				return ContentPicker.key(seed, "gametest_spawner_structure", BlockPos.ZERO, cls);
			}
		};
	}

	//tier 1: the 1.12 dragon entry spawns the CE dragon with its own data, the colour upgraded
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "spawner_content_map")
	public static void dragonEntryKeepsItsDataAndColour(GameTestHelper helper) {
		CompoundTag placed;
		TemplateRuleBlockTile<?> rule = spawner(entry("iceandfire:firedragon", 1, 1, "{Variant:2,ModelDead:1b,DeathStage:9}"));
		try {
			new ContentMap.Parser().parse(JsonParser.parseString(MOBS).getAsJsonObject());
			rule.bindSpawnerContent("gametest_spawner_dragon", WITH_CE);
			placed = rule.dataForPlacement(null);
		}
		finally {
			ContentMap.resetToBuiltIn();
		}
		CompoundTag e = entries(placed).get(0);
		CompoundTag custom = e.getCompound("customTag");
		check(helper, e.getString("entityId").equals("iceandfire:fire_dragon"), "entry: " + e);
		check(helper, custom.getString("Variant").equals("bronze") && custom.getBoolean("ModelDead") && custom.getInt("DeathStage") == 9, "dragon data: " + custom);
		check(helper, entries(rule.tag).get(0).getString("entityId").equals("iceandfire:firedragon"), "the rule's own data changed");
		helper.succeed();
	}

	//a missing mod: one stand-in per class per structure for all its entries, carried data only, fewer spawns (1 -> 3)
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "spawner_content_map")
	public static void missingModEntryTakesTheStandIn(GameTestHelper helper) {
		TemplateRuleBlockTile<?> rule = spawner(entry("aw_test:old_spawner_mob", 2, 4, "{CustomName:'\"Bob\"',ForgeData:{aw_test:1b}}"),
				entry("aw_test:old_spawner_mob", 3, 3, "{}"));
		Set<String> picked = new HashSet<>();
		List<CompoundTag> first;
		try {
			new ContentMap.Parser().parse(JsonParser.parseString(MOBS).getAsJsonObject());
			rule.bindSpawnerContent("gametest_spawner_standin", WITH_CE);
			first = entries(rule.dataForPlacement(structure(1)));
			for (long seed = 0; seed < 32; seed++) {
				List<CompoundTag> es = entries(rule.dataForPlacement(structure(seed)));
				check(helper, es.get(0).getString("entityId").equals(es.get(1).getString("entityId")), "two entries of one structure differ at seed " + seed);
				picked.add(es.get(0).getString("entityId"));
			}
		}
		finally {
			ContentMap.resetToBuiltIn();
		}
		CompoundTag e = first.get(0);
		check(helper, picked.equals(Set.of("minecraft:zombie", "minecraft:husk")), "32 structures picked " + picked);
		check(helper, e.getInt("minToSpawn") == 1 && e.getInt("maxToSpawn") == 1 && first.get(1).getInt("maxToSpawn") == 1, "counts: " + first);
		check(helper, e.getCompound("customTag").contains("CustomName") && !e.getCompound("customTag").contains("ForgeData"), "custom data: " + e.getCompound("customTag"));
		helper.succeed();
	}

	//a refused stand-in (strength 7 for 1): nothing bound, the entry stays as it was and the report says why
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "spawner_content_map")
	public static void refusedStandInLeavesTheEntry(GameTestHelper helper) {
		TemplateRuleBlockTile<?> rule = spawner(entry("aw_test:old_refused_mob", 2, 2, "{}"));
		CompoundTag placed;
		try {
			new ContentMap.Parser().parse(JsonParser.parseString(MOBS).getAsJsonObject());
			rule.bindSpawnerContent("gametest_spawner_refused", WITH_CE);
			placed = rule.dataForPlacement(null);
		}
		finally {
			ContentMap.resetToBuiltIn();
		}
		CompoundTag e = entries(placed).get(0);
		check(helper, e.getString("entityId").equals("aw_test:old_refused_mob") && e.getInt("maxToSpawn") == 2, "entry: " + e);
		ContentReport.Entry report = ContentReport.INSTANCE.get(ContentMap.Kind.ENTITY, "aw_test:old_refused_mob");
		check(helper, report != null && report.result().source() == ContentResolver.Source.SKIPPED && report.result().reason().contains("minecraft:ravager (strength 7 for 1)"), "report: " + report);
		helper.succeed();
	}

	/*
	 * the real path: a shipped template loaded by the template loader, bound by the bind pass of server start
	 * (ContentBinder.bindAll), built, and its spawner tiles read back. GOGMinotaurLair (no mods= line) has advanced
	 * spawner entries of primitivemobs:skeleton_warrior, whose vanilla stand-ins are skeletons or bogged.
	 */
	@net.minecraft.gametest.framework.GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "spawner_content_map_real", timeoutTicks = 400)
	public static void loadedTemplateSpawnersAreMapped(GameTestHelper helper) {
		net.minecraft.server.level.ServerLevel level = helper.getLevel();
		net.shadowmage.ancientwarfare.structure.util.ContentBinder.bindAll();
		net.shadowmage.ancientwarfare.structure.template.StructureTemplate template = net.shadowmage.ancientwarfare.structure.template.StructureTemplateManager.getTemplate("GOGMinotaurLair").orElse(null);
		check(helper, template != null, "GOGMinotaurLair not loaded");
		BlockPos hit = new BlockPos(helper.absolutePos(BlockPos.ZERO).getX() + 7000, 100, helper.absolutePos(BlockPos.ZERO).getZ() - 7000);
		net.shadowmage.ancientwarfare.structure.template.build.StructureBuilder builder = new net.shadowmage.ancientwarfare.structure.template.build.StructureBuilder(level, template, net.minecraft.core.Direction.EAST, hit);
		builder.instantConstruction();
		net.shadowmage.ancientwarfare.structure.template.build.StructureBB bb = builder.getBoundingBox();
		java.util.Map<String, Integer> ids = new java.util.TreeMap<>();
		int spawners = 0;
		for (BlockPos p : BlockPos.betweenClosed(bb.min, bb.max)) {
			if (level.getBlockEntity(p) instanceof net.shadowmage.ancientwarfare.structure.tile.TileAdvancedSpawner te) {
				spawners++;
				collectEntityIds(te.saveWithoutMetadata(level.registryAccess()), ids);
				level.removeBlockEntity(p);
			}
		}
		for (BlockPos p : BlockPos.betweenClosed(bb.min, bb.max)) {
			level.setBlock(p, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 2);
		}
		check(helper, spawners > 0, "no advanced spawner built");
		check(helper, !ids.containsKey("primitivemobs:skeleton_warrior"), "a built spawner still names primitivemobs:skeleton_warrior: " + ids);
		check(helper, ids.getOrDefault("minecraft:skeleton", 0) + ids.getOrDefault("minecraft:bogged", 0) >= 25, "skeleton stand-ins missing: " + ids);
		helper.succeed();
	}

	/*
	 * the real path for peaceful entries: EmpireTownGenCountsCastle (no mods= line) holds three advanced spawners whose
	 * only entry is reptilemod:largecroc, hostile:0b, one spawn; its stand-in is a turtle. Built after the bind pass, all
	 * 132 spawners stand, the three name the turtle, and they still stand 100 ticks later (no player near).
	 */
	@net.minecraft.gametest.framework.GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "spawner_content_map_real", timeoutTicks = 600)
	public static void peacefulStandInKeepsItsSpawner(GameTestHelper helper) {
		net.minecraft.server.level.ServerLevel level = helper.getLevel();
		net.shadowmage.ancientwarfare.structure.util.ContentBinder.bindAll();
		net.shadowmage.ancientwarfare.structure.template.StructureTemplate template = net.shadowmage.ancientwarfare.structure.template.StructureTemplateManager.getTemplate("EmpireTownGenCountsCastle").orElse(null);
		check(helper, template != null, "EmpireTownGenCountsCastle not loaded");
		BlockPos hit = new BlockPos(helper.absolutePos(BlockPos.ZERO).getX() - 9000, 100, helper.absolutePos(BlockPos.ZERO).getZ() + 9000);
		net.shadowmage.ancientwarfare.structure.template.build.StructureBuilder builder = new net.shadowmage.ancientwarfare.structure.template.build.StructureBuilder(level, template, net.minecraft.core.Direction.EAST, hit);
		builder.instantConstruction();
		net.shadowmage.ancientwarfare.structure.template.build.StructureBB bb = builder.getBoundingBox();
		java.util.Map<String, Integer> built = new java.util.TreeMap<>();
		int[] counts = new int[2];
		for (BlockPos p : BlockPos.betweenClosed(bb.min, bb.max)) {
			if (level.getBlockEntity(p) instanceof net.shadowmage.ancientwarfare.structure.tile.TileAdvancedSpawner te) {
				counts[0]++;
				collectEntityIds(te.saveWithoutMetadata(level.registryAccess()), built);
			}
		}
		helper.runAfterDelay(100, () -> {
			java.util.Map<String, Integer> later = new java.util.TreeMap<>();
			for (BlockPos p : BlockPos.betweenClosed(bb.min, bb.max)) {
				if (level.getBlockEntity(p) instanceof net.shadowmage.ancientwarfare.structure.tile.TileAdvancedSpawner te) {
					counts[1]++;
					collectEntityIds(te.saveWithoutMetadata(level.registryAccess()), later);
				}
			}
			for (BlockPos p : BlockPos.betweenClosed(bb.min, bb.max)) {
				level.removeBlockEntity(p);
				level.setBlock(p, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 2);
			}
			check(helper, counts[0] == 132 && built.getOrDefault("minecraft:turtle", 0) == 3, "built: " + counts[0] + " spawners " + built);
			check(helper, counts[1] == 132 && later.getOrDefault("minecraft:turtle", 0) == 3, "after 100 ticks: " + counts[1] + " spawners " + later + " (built " + counts[0] + " " + built + ")");
			helper.succeed();
		});
	}

	/*
	 * the real path for a vanilla mob spawner: ELBNecromancersSkullCrypts (no mods= line) holds a minecraft:mob_spawner of
	 * ebwizardry:shadow_wraith. Its class has no safe vanilla stand-in in the shipped rows, so this test gives it one (a
	 * vex) over the built-in rows, runs the bind pass, builds the template and reads the spawner's mob back. The rows and
	 * the bindings are put back in the same call.
	 */
	@net.minecraft.gametest.framework.GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "spawner_content_map_real_rows", timeoutTicks = 400)
	public static void vanillaSpawnerTakesItsStandIn(GameTestHelper helper) {
		net.minecraft.server.level.ServerLevel level = helper.getLevel();
		java.util.Map<String, Integer> ids = new java.util.TreeMap<>();
		int spawners = 0;
		try {
			new ContentMap.Parser().parse(JsonParser.parseString("{\"entity_classes\": {\"entit:ghost_wraith\": {\"safe_tier3\": true, \"tiers\": [{\"tier\": 3, \"candidates\": ["
					+ "{\"rank\": 1, \"mod\": \"minecraft\", \"mode\": \"single\", \"members\": [{\"id\": \"minecraft:vex\", \"role\": \"hostile\", \"strength\": 4, \"size\": \"0.4x0.8\"}]}]}]}}}").getAsJsonObject());
			net.shadowmage.ancientwarfare.structure.util.ContentBinder.bindAll();
			net.shadowmage.ancientwarfare.structure.template.StructureTemplate template = net.shadowmage.ancientwarfare.structure.template.StructureTemplateManager.getTemplate("ELBNecromancersSkullCrypts").orElse(null);
			check(helper, template != null, "ELBNecromancersSkullCrypts not loaded");
			BlockPos hit = new BlockPos(helper.absolutePos(BlockPos.ZERO).getX() + 8000, 100, helper.absolutePos(BlockPos.ZERO).getZ() + 8000);
			net.shadowmage.ancientwarfare.structure.template.build.StructureBuilder builder = new net.shadowmage.ancientwarfare.structure.template.build.StructureBuilder(level, template, net.minecraft.core.Direction.EAST, hit);
			builder.instantConstruction();
			net.shadowmage.ancientwarfare.structure.template.build.StructureBB bb = builder.getBoundingBox();
			for (BlockPos p : BlockPos.betweenClosed(bb.min, bb.max)) {
				if (level.getBlockEntity(p) instanceof net.minecraft.world.level.block.entity.SpawnerBlockEntity te) {
					spawners++;
					collectStrings(te.saveWithoutMetadata(level.registryAccess()), ids);
				}
			}
			for (BlockPos p : BlockPos.betweenClosed(bb.min, bb.max)) {
				level.removeBlockEntity(p);
				level.setBlock(p, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 2);
			}
		}
		finally {
			ContentMap.resetToBuiltIn();
			net.shadowmage.ancientwarfare.structure.util.ContentBinder.bindAll();
		}
		check(helper, spawners == 6, "vanilla spawners built: " + spawners + " " + ids);
		check(helper, ids.containsKey("minecraft:vex") && !ids.containsKey("ebwizardry:shadow_wraith"), "spawner mobs: " + ids);
		helper.succeed();
	}

	private static void collectStrings(Tag tag, java.util.Map<String, Integer> ids) {
		if (tag instanceof CompoundTag compound) {
			compound.getAllKeys().forEach(k -> collectStrings(compound.get(k), ids));
		} else if (tag instanceof net.minecraft.nbt.ListTag list) {
			list.forEach(t -> collectStrings(t, ids));
		} else if (tag instanceof net.minecraft.nbt.StringTag string && string.getAsString().contains(":")) {
			ids.merge(string.getAsString(), 1, Integer::sum);
		}
	}

	private static void collectEntityIds(Tag tag, java.util.Map<String, Integer> ids) {
		if (tag instanceof CompoundTag compound) {
			if (compound.contains("entityId", Tag.TAG_STRING)) {
				ids.merge(compound.getString("entityId"), 1, Integer::sum);
			}
			compound.getAllKeys().forEach(k -> collectEntityIds(compound.get(k), ids));
		} else if (tag instanceof net.minecraft.nbt.ListTag list) {
			list.forEach(t -> collectEntityIds(t, ids));
		}
	}
}
