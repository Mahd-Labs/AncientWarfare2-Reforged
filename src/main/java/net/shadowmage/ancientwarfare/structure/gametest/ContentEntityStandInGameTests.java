package net.shadowmage.ancientwarfare.structure.gametest;

import com.google.gson.JsonParser;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.TagParser;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.level.block.entity.SpawnerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.structure.api.IStructureBuilder;
import net.shadowmage.ancientwarfare.structure.registry.ContentMap;
import net.shadowmage.ancientwarfare.structure.template.plugin.defaultplugins.blockrules.TemplateRuleVanillaSpawner;
import net.shadowmage.ancientwarfare.structure.template.plugin.defaultplugins.entityrules.TemplateRuleEntity;
import net.shadowmage.ancientwarfare.structure.util.ContentEntities;
import net.shadowmage.ancientwarfare.structure.util.ContentPicker;
import net.shadowmage.ancientwarfare.structure.util.ContentReport;
import net.shadowmage.ancientwarfare.structure.util.ContentResolver;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/*
 * Content mapping P3: entities of mods that are not installed and have no tier 1 id take a stand-in of their class,
 * tier 2 before tier 3 (tier 3 only for the safe classes), never one on the never list, of another role group, of a
 * strength more than 2 away or of a larger size. One pick per class per structure. The stand-in keeps the old name,
 * persistence, NoAI and equipment, its health up to its own maximum. Spawners take the same stand-ins. Rows here are
 * put over the built-in rows and taken back in the same call.
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class ContentEntityStandInGameTests {
	private static final String TEMPLATE = "automation_empty";

	//an old hostile mob of strength 3, size 0.6x2; five candidates, four refused
	private static final String MOBS = "{\"entities\": {\"aw_test:old_mob\": {\"class\": \"entit:aw_test_mob\", \"role\": \"hostile\", \"strength\": 3, \"size\": \"medium 0.6x2\"},"
			+ "\"aw_test:old_weak_mob\": {\"class\": \"entit:aw_test_mob\", \"role\": \"hostile\", \"strength\": 1, \"size\": \"0.6x2\"}},"
			+ "\"entity_classes\": {\"entit:aw_test_mob\": {\"safe_tier3\": true, \"tiers\": ["
			+ "{\"tier\": 2, \"candidates\": [{\"rank\": 1, \"mod\": \"aw_test_absent\", \"mode\": \"single\", \"members\": [{\"id\": \"aw_test_absent:mob\", \"role\": \"hostile\", \"strength\": 3}]}]},"
			+ "{\"tier\": 3, \"candidates\": ["
			+ "{\"rank\": 1, \"mod\": \"minecraft\", \"mode\": \"single\", \"members\": [{\"id\": \"minecraft:ghast\", \"role\": \"hostile\", \"strength\": 3, \"size\": \"0.5x0.5\"}]},"
			+ "{\"rank\": 2, \"mod\": \"minecraft\", \"mode\": \"single\", \"members\": [{\"id\": \"minecraft:ravager\", \"role\": \"hostile\", \"strength\": 7, \"size\": \"0.5x0.5\"}]},"
			+ "{\"rank\": 3, \"mod\": \"minecraft\", \"mode\": \"single\", \"members\": [{\"id\": \"minecraft:iron_golem\", \"role\": \"misc\", \"strength\": 3, \"size\": \"0.5x0.5\"}]},"
			+ "{\"rank\": 4, \"mod\": \"minecraft\", \"mode\": \"single\", \"members\": [{\"id\": \"minecraft:spider\", \"role\": \"hostile\", \"strength\": 3, \"size\": \"1.4x0.9\"}]},"
			+ "{\"rank\": 5, \"mod\": \"minecraft\", \"mode\": \"one_of\", \"members\": [{\"id\": \"minecraft:zombie\", \"role\": \"hostile\", \"strength\": 3, \"size\": \"0.6x1.95\"},"
			+ "{\"id\": \"minecraft:husk\", \"role\": \"hostile\", \"strength\": 3, \"size\": \"0.6x1.95\"}]}]}]}}}";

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

	private static TemplateRuleEntity<?> entityRule(String mobId, String data, String template) {
		TemplateRuleEntity<?> rule = new TemplateRuleEntity<>();
		rule.parseRule(nbt("{mobID:\"" + mobId + "\",entityData:" + data + "}"));
		rule.bindContent(template);
		return rule;
	}

	//without Ice and Fire a dragon places nothing (its class has no tier 2 and may not use tier 3)
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "content_map_p3")
	public static void dragonPlacesNothing(GameTestHelper helper) {
		ContentMap.resetToBuiltIn();
		TemplateRuleEntity<?> dragon = entityRule("iceandfire:firedragon", "{}", "gametest_dragon");
		ContentReport.Entry entry = ContentReport.INSTANCE.get(ContentMap.Kind.ENTITY, "iceandfire:firedragon");
		check(helper, dragon.getContentBinding() == null && dragon.getBoundEntityId().toString().equals("iceandfire:firedragon"), "dragon bound to " + dragon.getBoundEntityId());
		check(helper, entry != null && entry.result().source() == ContentResolver.Source.SKIPPED, "report: " + entry);
		helper.succeed();
	}

	//the never list, role group, strength and size checks refuse four candidates; the group that passes is used
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "content_map_p3")
	public static void unsafeCandidatesAreRefused(GameTestHelper helper) {
		TemplateRuleEntity<?> rule;
		try {
			rows(MOBS);
			rule = entityRule("aw_test:old_mob", "{}", "gametest_refused");
		}
		finally {
			ContentMap.resetToBuiltIn();
		}
		ContentEntities.Binding binding = rule.getContentBinding();
		check(helper, binding != null && binding.choice().tier() == 3, "binding: " + binding);
		Set<String> ids = new HashSet<>();
		binding.choice().candidates().forEach(c -> c.members().forEach(m -> ids.add(m.id())));
		check(helper, ids.equals(Set.of("minecraft:zombie", "minecraft:husk")), "stand-ins: " + ids);
		String reason = ContentReport.INSTANCE.get(ContentMap.Kind.ENTITY, "aw_test:old_mob").result().reason();
		for (String refused : List.of("minecraft:ghast (never list)", "minecraft:ravager (strength 7 for 3)", "minecraft:iron_golem (role misc for hostile)", "minecraft:spider (size")) {
			check(helper, reason.contains(refused), "report does not name " + refused + ": " + reason);
		}
		helper.succeed();
	}

	//one member of a group per structure: the same key always picks the same mob, other structures may pick the other
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "content_map_p3")
	public static void oneMobPickPerStructure(GameTestHelper helper) {
		TemplateRuleEntity<?> a;
		TemplateRuleEntity<?> b;
		try {
			rows(MOBS);
			a = entityRule("aw_test:old_mob", "{}", "gametest_pick");
			b = entityRule("aw_test:old_mob", "{}", "gametest_pick");
		}
		finally {
			ContentMap.resetToBuiltIn();
		}
		Set<String> seen = new HashSet<>();
		for (int i = 0; i < 32; i++) {
			long key = ContentPicker.key(1234L, "gametest_pick", new BlockPos(i * 64, 64, 0), "entit:aw_test_mob");
			String first = a.getContentBinding().member(key).id();
			check(helper, first.equals(b.getContentBinding().member(key).id()), "two rules of one structure differ at key " + i);
			seen.add(first);
		}
		check(helper, seen.equals(Set.of("minecraft:zombie", "minecraft:husk")), "32 structures picked " + seen);
		helper.succeed();
	}

	//the stand-in keeps name, NoAI and health up to its maximum; another mod's data (ForgeData) is dropped
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "content_map_p3")
	public static void standInCarriesNameAndCapsHealth(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		BlockPos pos = helper.absolutePos(new BlockPos(1, 2, 1));
		try {
			rows(MOBS);
			TemplateRuleEntity<?> rule = entityRule("aw_test:old_mob", "{CustomName:\"Bob\",Health:500.0f,NoAI:1b,ForgeData:{aw_test:1b},PersistenceRequired:1b}", "gametest_carried");
			rule.handlePlacement(level, 0, pos, null);
		}
		finally {
			ContentMap.resetToBuiltIn();
		}
		List<Zombie> zombies = level.getEntitiesOfClass(Zombie.class, new AABB(pos).inflate(2));
		check(helper, zombies.size() == 1, "zombies or husks placed: " + zombies.size());
		Zombie mob = zombies.get(0);
		check(helper, mob.getCustomName() != null && mob.getCustomName().getString().equals("Bob"), "name: " + mob.getCustomName());
		check(helper, mob.isNoAi() && mob.isPersistenceRequired(), "NoAI " + mob.isNoAi() + " persistent " + mob.isPersistenceRequired());
		check(helper, mob.getHealth() <= mob.getMaxHealth() && mob.getHealth() > 0, "health " + mob.getHealth() + " of " + mob.getMaxHealth());
		check(helper, !mob.getPersistentData().contains("aw_test"), "ForgeData carried: " + mob.getPersistentData());
		mob.discard();
		helper.succeed();
	}

	//a 1.12 spawner of a missing mob spawns the stand-in; a stronger stand-in spawns fewer at a time
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "content_map_p3")
	public static void spawnerTakesTheStandIn(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		BlockPos pos = helper.absolutePos(new BlockPos(2, 2, 2));
		TemplateRuleVanillaSpawner rule = new TemplateRuleVanillaSpawner();
		try {
			rows(MOBS);
			rule.parseRule(nbt("{blockState:{blockName:\"minecraft:mob_spawner\"},teData:{id:\"minecraft:mob_spawner\",SpawnCount:4s,MinSpawnDelay:200s,MaxSpawnDelay:800s,SpawnData:{id:\"aw_test:old_weak_mob\"}}}"));
			rule.bindContent("gametest_spawner");
			rule.handlePlacement(level, 0, pos, new IStructureBuilder() {
				@Override
				public boolean placeBlock(BlockPos p, BlockState state, int priority) {
					return level.setBlock(p, state, 2);
				}
			});
		}
		finally {
			ContentMap.resetToBuiltIn();
		}
		check(helper, rule.getMobBindings().containsKey("aw_test:old_weak_mob"), "bindings: " + rule.getMobBindings().keySet());
		check(helper, level.getBlockEntity(pos) instanceof SpawnerBlockEntity, "no spawner at " + pos + ": " + level.getBlockState(pos));
		CompoundTag saved = level.getBlockEntity(pos).saveWithoutMetadata(level.registryAccess());
		String id = saved.getCompound("SpawnData").getCompound("entity").getString("id");
		check(helper, id.equals("minecraft:zombie") || id.equals("minecraft:husk"), "spawner mob: " + saved);
		//old strength 1, stand-in 3: 4 * 1 / 3 = 1
		check(helper, saved.getShort("SpawnCount") == 1, "spawn count: " + saved.getShort("SpawnCount"));
		check(helper, EntityType.byString(id).isPresent(), "unknown id " + id);
		helper.succeed();
	}
}
