package net.shadowmage.ancientwarfare.structure.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.wrapper.InvWrapper;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.core.owner.Owner;
import net.shadowmage.ancientwarfare.core.tile.ITickableTile;
import net.shadowmage.ancientwarfare.core.util.InventoryTools;
import net.shadowmage.ancientwarfare.npc.entity.NpcBase;
import net.shadowmage.ancientwarfare.npc.xmod.IStructureHooks;
import net.shadowmage.ancientwarfare.npc.xmod.NpcXmod;
import net.shadowmage.ancientwarfare.structure.block.BlockBaseStructure;
import net.shadowmage.ancientwarfare.structure.block.BlockCoffin;
import net.shadowmage.ancientwarfare.structure.block.BlockStake;
import net.shadowmage.ancientwarfare.structure.entity.EntityGate;
import net.shadowmage.ancientwarfare.structure.gamedata.StructureEntry;
import net.shadowmage.ancientwarfare.structure.gamedata.StructureMap;
import net.shadowmage.ancientwarfare.structure.gates.types.Gate;
import net.shadowmage.ancientwarfare.structure.init.AWStructureBlocks;
import net.shadowmage.ancientwarfare.structure.template.StructureTemplate;
import net.shadowmage.ancientwarfare.structure.template.build.StructureBB;
import net.shadowmage.ancientwarfare.structure.template.build.StructureBuilder;
import net.shadowmage.ancientwarfare.structure.template.load.TemplateParser;
import net.shadowmage.ancientwarfare.structure.template.save.TemplateExporter;
import net.shadowmage.ancientwarfare.structure.template.scan.TemplateScanner;
import net.shadowmage.ancientwarfare.structure.tile.LootSettings;
import net.shadowmage.ancientwarfare.structure.tile.SpawnerSettings;
import net.shadowmage.ancientwarfare.structure.tile.TileAdvancedLootChest;
import net.shadowmage.ancientwarfare.structure.tile.TileAdvancedSpawner;
import net.shadowmage.ancientwarfare.structure.tile.TileDraftingStation;
import net.shadowmage.ancientwarfare.structure.tile.TileLootBasket;
import net.shadowmage.ancientwarfare.structure.tile.TileSoundBlock;
import net.shadowmage.ancientwarfare.structure.tile.TileStake;
import net.shadowmage.ancientwarfare.structure.tile.TileStatue;
import net.shadowmage.ancientwarfare.structure.tile.TileWoodenCoffin;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

/*
 * Headless checks of the structure module (run with ./gradlew runGameTestServer). The template is the empty
 * 14x14x14 space the automation tests use.
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class StructureGameTests {
	private static final String TEMPLATE = "automation_empty";

	private static void check(GameTestHelper helper, boolean condition, String message) {
		if (!condition) {
			helper.fail(message);
		}
	}

	private static LootSettings loot(String table) {
		LootSettings settings = new LootSettings();
		settings.setHasLoot(true);
		settings.setLootTableName(ResourceLocation.parse(table));
		settings.setLootRolls(3);
		return settings;
	}

	/*
	 * The structure builder's Done writes the chosen structure into the builder in the player's hand while the client
	 * closes the screen; the client must be told (else it keeps the old choice, and a creative player moving the item
	 * sends the stale copy back).
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE)
	public static void structureBuilderDoneReachesClient(GameTestHelper helper) {
		if (net.shadowmage.ancientwarfare.gametest.GameTestSupport.skipMockServerPlayerTestWithEpicFight(helper, "structureBuilderDoneReachesClient")) {
			return;
		}
		net.minecraft.server.level.ServerPlayer player = helper.makeMockServerPlayerInLevel();
		try {
			player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(net.shadowmage.ancientwarfare.structure.init.AWStructureItems.STRUCTURE_BUILDER.get()));
			net.shadowmage.ancientwarfare.core.container.ContainerBase container = net.shadowmage.ancientwarfare.core.network.NetworkHandler
					.createContainerForTest(net.shadowmage.ancientwarfare.core.network.NetworkHandler.GUI_BUILDER, player, 0, 0, 0);
			java.util.List<ItemStack> accepted = net.shadowmage.ancientwarfare.gametest.GameTestSupport.openForClientClose(player, container);
			CompoundTag done = new CompoundTag();
			done.putString("structName", "chosen_for_test");
			container.handlePacketData(done);
			net.shadowmage.ancientwarfare.gametest.GameTestSupport.runAfterClientClose(player);
			net.shadowmage.ancientwarfare.structure.item.ItemStructureSettings held = net.shadowmage.ancientwarfare.structure.item.ItemStructureSettings.getSettingsFor(player.getMainHandItem());
			check(helper, held.hasName() && "chosen_for_test".equals(held.name()), "the builder in the hand does not carry the choice on the server");
			check(helper, accepted.stream().anyMatch(s -> s.getItem() instanceof net.shadowmage.ancientwarfare.structure.item.ItemStructureBuilder
							&& net.shadowmage.ancientwarfare.structure.item.ItemStructureSettings.getSettingsFor(s).hasName()
							&& "chosen_for_test".equals(net.shadowmage.ancientwarfare.structure.item.ItemStructureSettings.getSettingsFor(s).name())),
					"the client was never sent the builder with the chosen structure");
			helper.succeed();
		}
		finally {
			player.containerMenu = player.inventoryMenu;
			helper.getLevel().getServer().getPlayerList().remove(player);
		}
	}

	/*
	 * A client's template request is answered to that client only (1.12 sent the template to every player), and a
	 * player not in creative gets only templates of the survival list.
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE)
	public static void templateRequestAnsweredToAskerOnly(GameTestHelper helper) {
		if (net.shadowmage.ancientwarfare.gametest.GameTestSupport.skipMockServerPlayerTestWithEpicFight(helper, "templateRequestAnsweredToAskerOnly")) {
			return;
		}
		java.util.Collection<net.shadowmage.ancientwarfare.structure.template.StructureTemplate> templates = net.shadowmage.ancientwarfare.structure.template.StructureTemplateManager.getLoadedTemplates();
		var creativeOnly = templates.stream().filter(t -> !t.getValidationSettings().isSurvival()).findFirst();
		var survival = templates.stream().filter(t -> t.getValidationSettings().isSurvival()).findFirst();
		check(helper, creativeOnly.isPresent() && survival.isPresent(), "no survival and creative-only templates loaded to test with");
		net.minecraft.server.level.ServerPlayer asker = helper.makeMockServerPlayerInLevel();
		net.minecraft.server.level.ServerPlayer other = helper.makeMockServerPlayerInLevel();
		net.minecraft.server.level.ServerPlayer survivalAsker = net.neoforged.neoforge.common.util.FakePlayerFactory.get(helper.getLevel(),
				new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "aw_template_asker"));
		java.util.List<String> sent = new java.util.ArrayList<>();
		try {
			survivalAsker.setGameMode(GameType.SURVIVAL);
			net.shadowmage.ancientwarfare.core.network.NetworkHandler.sentForTests = (p, pkt) -> {
				if (pkt instanceof net.shadowmage.ancientwarfare.structure.network.PacketStructure) {
					sent.add(p == asker ? "asker" : p == other ? "other" : p == survivalAsker ? "survival" : "someone");
				}
			};
			net.shadowmage.ancientwarfare.structure.template.StructureTemplateManager.onTemplateRequest(asker, creativeOnly.get().name);
			check(helper, sent.equals(List.of("asker")), "a creative player's request went to " + sent);
			sent.clear();
			net.shadowmage.ancientwarfare.structure.template.StructureTemplateManager.onTemplateRequest(survivalAsker, creativeOnly.get().name);
			check(helper, sent.isEmpty(), "a survival player fetched a template outside the survival list: " + sent);
			net.shadowmage.ancientwarfare.structure.template.StructureTemplateManager.onTemplateRequest(survivalAsker, survival.get().name);
			check(helper, sent.equals(List.of("survival")), "a survival player's request for a survival template went to " + sent);
			helper.succeed();
		}
		finally {
			net.shadowmage.ancientwarfare.core.network.NetworkHandler.sentForTests = null;
			helper.getLevel().getServer().getPlayerList().remove(asker);
			helper.getLevel().getServer().getPlayerList().remove(other);
		}
	}

	/*
	 * every state of every structure block: place it (as /setblock does, nothing configured), tick the block entity,
	 * random tick the block, ask for its shapes and drops, remove it
	 */
	/*
	 * The faction NPC entity ids have no dots any more (LambDynamicLights crash); the dotted 1.0 ids and the 1.12
	 * ids of the original templates still give the same kinds: as a saved entity, in an advanced spawner, in a template
	 * entity rule. And no entity id of ours is a dotted prefix of another (no dots at all).
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE)
	public static void oldFactionNpcIdsStillLoad(GameTestHelper helper) {
		for (ResourceLocation id : BuiltInRegistries.ENTITY_TYPE.keySet()) {
			if (id.getNamespace().equals(AncientWarfare.MOD_ID)) {
				check(helper, !id.getPath().contains("."), "no dots in our entity ids: " + id);
			}
		}
		String[][] pairs = {{"faction.soldier", "faction_soldier"}, {"faction.soldier.elite", "faction_soldier_elite"}, {"faction.archer.elite", "faction_archer_elite"},
				{"faction.leader", "faction_leader"}, {"faction.leader.elite", "faction_leader_elite"}, {"faction.civilian.female", "faction_civilian_female"}};
		for (String[] pair : pairs) {
			ResourceLocation newId = ResourceLocation.fromNamespaceAndPath(AncientWarfare.MOD_ID, pair[1]);
			EntityType<?> expected = BuiltInRegistries.ENTITY_TYPE.getOptional(newId).orElse(null);
			check(helper, expected != null, "registered: " + newId);
			//a 1.0 save: the entity tag names the dotted id
			CompoundTag saved = new CompoundTag();
			saved.putString("id", AncientWarfare.MOD_ID + ":" + pair[0]);
			check(helper, EntityType.by(saved).orElse(null) == expected, "a 1.0 saved " + pair[0] + " loads as " + pair[1]);
			//an advanced spawner saved with the dotted id, and one from a 1.12 template (ancientwarfarenpc namespace)
			for (String spawnerId : new String[] {AncientWarfare.MOD_ID + ":" + pair[0], "ancientwarfarenpc:" + pair[0]}) {
				net.shadowmage.ancientwarfare.structure.tile.SpawnerSettings.EntitySpawnSettings spawn = new net.shadowmage.ancientwarfare.structure.tile.SpawnerSettings.EntitySpawnSettings(null);
				CompoundTag tag = new CompoundTag();
				tag.putString("entityId", spawnerId);
				spawn.readFromNBT(tag);
				CompoundTag written = new CompoundTag();
				spawn.writeToNBT(written);
				check(helper, written.getString("entityId").equals(newId.toString()), "a spawner with " + spawnerId + " spawns " + newId + ", got " + written.getString("entityId"));
			}
			//a template entity rule naming the 1.12 id
			net.minecraft.world.entity.Entity made = net.shadowmage.ancientwarfare.structure.util.EntityHelper.createEntity(ResourceLocation.parse("ancientwarfarenpc:" + pair[0]), helper.getLevel());
			check(helper, made != null && made.getType() == expected, "a template rule with ancientwarfarenpc:" + pair[0] + " makes " + pair[1]);
			if (made != null) {
				made.discard();
			}
			//the faction NPC name in spawner screens and tooltips is built from the dotted id
			net.shadowmage.ancientwarfare.structure.tile.SpawnerSettings.EntitySpawnSettings named = new net.shadowmage.ancientwarfare.structure.tile.SpawnerSettings.EntitySpawnSettings(null);
			CompoundTag namedTag = new CompoundTag();
			namedTag.putString("entityId", newId.toString());
			CompoundTag custom = new CompoundTag();
			custom.putString("factionName", "bandit");
			namedTag.put("customTag", custom);
			named.readFromNBT(namedTag);
			String expectedKey = ("entity.ancientwarfarenpc." + pair[0]).replace("faction", "bandit") + ".name";
			check(helper, named.getEntityName().equals(expectedKey), "spawner name key " + named.getEntityName() + ", expected " + expectedKey);
			//text lists (configs, data) that name the old id still match
			check(helper, net.shadowmage.ancientwarfare.core.entity.AWEntityRegistry.idListContains(java.util.Set.of(AncientWarfare.MOD_ID + ":" + pair[0]), newId), "an id list with the old " + pair[0] + " matches");
		}
		helper.succeed();
	}

	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE)
	public static void everyBlockStateTicks(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		BlockPos rel = new BlockPos(6, 2, 6);
		BlockPos pos = helper.absolutePos(rel);
		int states = 0;
		for (Block block : BuiltInRegistries.BLOCK) {
			String cls = block.getClass().getName();
			if (!cls.startsWith("net.shadowmage.ancientwarfare.structure.")) {
				continue;
			}
			for (BlockState state : block.getStateDefinition().getPossibleStates()) {
				level.setBlock(pos, state, 3);
				BlockState placed = level.getBlockState(pos);
				BlockEntity be = level.getBlockEntity(pos);
				for (int i = 0; i < 3; i++) {
					if (be instanceof ITickableTile && !be.isRemoved()) {
						((ITickableTile) be).update();
					}
				}
				if (placed.getBlock() == block) {
					placed.randomTick(level, pos, level.random);
					placed.getShape(level, pos, CollisionContext.empty());
					placed.getCollisionShape(level, pos, CollisionContext.empty());
					Block.getDrops(placed, level, pos, level.getBlockEntity(pos));
					if (be != null && !be.isRemoved()) {
						CompoundTag tag = be.saveWithFullMetadata(level.registryAccess());
						be.loadWithComponents(tag, level.registryAccess());
					}
				}
				level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
				for (BlockPos p : BlockPos.betweenClosed(pos.offset(-4, -1, -4), pos.offset(4, 5, 4))) {
					if (!level.getBlockState(p).isAir() && level.getBlockState(p).getBlock() instanceof BlockBaseStructure) {
						level.setBlock(p, Blocks.AIR.defaultBlockState(), 3);
					}
				}
				states++;
			}
		}
		level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(8)).forEach(Entity::discard);
		check(helper, states > 300, "only " + states + " structure block states found");
		helper.succeed();
	}

	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE)
	public static void lootBasketAndChestGiveLoot(GameTestHelper helper) {
		BlockPos basketPos = new BlockPos(2, 2, 2);
		BlockPos chestPos = new BlockPos(6, 2, 2);
		helper.setBlock(basketPos, AWStructureBlocks.LOOT_BASKET.get());
		helper.setBlock(chestPos, AWStructureBlocks.ADVANCED_LOOT_CHEST.get());
		TileLootBasket basket = helper.getBlockEntity(basketPos);
		TileAdvancedLootChest chest = helper.getBlockEntity(chestPos);
		basket.setLootSettings(loot("minecraft:chests/simple_dungeon"));
		chest.setLootSettings(loot("minecraft:chests/simple_dungeon"));
		Player player = helper.makeMockPlayer(GameType.SURVIVAL);
		check(helper, basket.fillWithLootAndCheckIfGoodToOpen(player), "basket not good to open");
		check(helper, chest.fillWithLootAndCheckIfGoodToOpen(player), "chest not good to open");
		check(helper, !InventoryTools.getItems(new InvWrapper(basket)).isEmpty(), "loot basket stayed empty");
		check(helper, !InventoryTools.getItems(new InvWrapper(chest)).isEmpty(), "advanced loot chest stayed empty");
		check(helper, !basket.getLootSettings().hasLoot(), "basket loot settings still flag loot");
		//settings survive save / load
		chest.setLootSettings(loot("minecraft:chests/village/village_weaponsmith"));
		CompoundTag tag = chest.saveWithFullMetadata(helper.getLevel().registryAccess());
		helper.setBlock(chestPos.above(2), AWStructureBlocks.ADVANCED_LOOT_CHEST.get());
		TileAdvancedLootChest copy = helper.getBlockEntity(chestPos.above(2));
		copy.loadWithComponents(tag, helper.getLevel().registryAccess());
		check(helper, copy.getLootSettings().getLootTableName().map(rl -> rl.getPath().equals("chests/village/village_weaponsmith")).orElse(false), "loot table name lost in save / load");
		helper.succeed();
	}

	private static void spawner(GameTestHelper helper, BlockPos pos, String entityId) {
		helper.setBlock(pos, AWStructureBlocks.ADVANCED_SPAWNER.get());
		TileAdvancedSpawner tile = helper.getBlockEntity(pos);
		SpawnerSettings settings = new SpawnerSettings();
		CompoundTag tag = new CompoundTag();
		SpawnerSettings.getDefaultSettings().writeToNBT(tag);
		settings.readFromNBT(tag);
		settings.getSpawnGroups().clear();
		SpawnerSettings.EntitySpawnGroup group = new SpawnerSettings.EntitySpawnGroup(settings);
		SpawnerSettings.EntitySpawnSettings entity = new SpawnerSettings.EntitySpawnSettings(group);
		entity.setEntityToSpawn(ResourceLocation.parse(entityId));
		entity.setSpawnCountMin(1);
		entity.setSpawnCountMax(1);
		entity.setSpawnLimitTotal(1);
		group.addSpawnSetting(entity);
		settings.addSpawnGroup(group);
		settings.setSpawnDelay(5);
		settings.setMinDelay(5);
		settings.setMaxDelay(5);
		tile.setSettings(settings);
		//1.12 rule: a spawner only runs with a (non creative) player inside its player range. A GameTest has no real
		//player (a mock server player can not receive the mod packets), so the spawn group is run directly.
		try {
			java.lang.reflect.Method spawn = SpawnerSettings.EntitySpawnGroup.class.getDeclaredMethod("spawnEntities", net.minecraft.world.level.Level.class, BlockPos.class, int.class, int.class, int.class);
			spawn.setAccessible(true);
			spawn.invoke(group, helper.getLevel(), helper.absolutePos(pos), 0, 0, 2);
		}
		catch (ReflectiveOperationException e) {
			throw new IllegalStateException(e);
		}
	}

	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 200)
	public static void advancedSpawnerSpawnsZombieAndNpc(GameTestHelper helper) {
		spawner(helper, new BlockPos(3, 2, 3), "minecraft:zombie");
		spawner(helper, new BlockPos(10, 2, 10), "ancientwarfare:aw_npc_worker");
		helper.succeedWhen(() -> {
			AABB box = new AABB(helper.absolutePos(new BlockPos(0, 0, 0))).inflate(16);
			check(helper, !helper.getLevel().getEntitiesOfClass(Zombie.class, box).isEmpty(), "no zombie spawned yet");
			check(helper, !helper.getLevel().getEntitiesOfClass(NpcBase.class, box).isEmpty(), "no npc spawned yet");
		});
	}

	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE)
	public static void structureMapThroughNpcHook(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		BlockPos min = helper.absolutePos(new BlockPos(1, 1, 1));
		BlockPos max = helper.absolutePos(new BlockPos(9, 6, 9));
		BlockPos flagPos = helper.absolutePos(new BlockPos(5, 2, 5));
		StructureEntry entry = new StructureEntry(new StructureBB(min, max), "gametest_structure", 1, min.getX() >> 4, min.getZ() >> 4);
		StructureMap.get(level).setGeneratedAt(level, min.getX(), min.getZ(), entry, false);
		IStructureHooks hooks = NpcXmod.structure();
		check(helper, hooks != IStructureHooks.NONE, "structure hooks are not installed");
		IStructureHooks.IStructureEntry found = hooks.getStructureAt(level, flagPos).orElse(null);
		check(helper, found != null, "structure not found through the npc hook");
		check(helper, !found.hasProtectionFlag(level), "flag reported before it was placed");
		helper.setBlock(new BlockPos(5, 2, 5), AWStructureBlocks.PROTECTION_FLAG.get());
		check(helper, StructureMap.get(level).getStructureAt(level, flagPos).map(e -> flagPos.equals(e.getProtectionFlagPos())).orElse(false), "flag position not recorded in the structure entry");
		check(helper, found.hasProtectionFlag(level), "placed protection flag not seen through the hook");
		Player player = helper.makeMockPlayer(GameType.SURVIVAL);
		check(helper, found.flagProtectsAgainst(level, player), "an unowned flag should protect against any player");
		check(helper, hooks.isAdvancedSpawner(AWStructureBlocks.ADVANCED_SPAWNER.get()), "isAdvancedSpawner");
		check(helper, hooks.getCoinStackBlock("gold") == AWStructureBlocks.COIN_STACK_GOLD.get(), "coin stack block");
		check(helper, hooks.getCoinStackInteractSound() != null, "coin stack sound");
		helper.setBlock(new BlockPos(7, 2, 7), AWStructureBlocks.URN.get());
		check(helper, hooks.isSpecialLootContainer(helper.getBlockEntity(new BlockPos(7, 2, 7))), "urn is a special loot container");
		helper.succeed();
	}

	/* a gate's owner is changed only by a creative player; a survival player with the gate screen open cannot */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE)
	public static void gateOwnerChangeOnlyFromCreative(GameTestHelper helper) {
		if (net.shadowmage.ancientwarfare.gametest.GameTestSupport.skipMockServerPlayerTestWithEpicFight(helper, "gateOwnerChangeOnlyFromCreative")) {
			return;
		}
		ServerLevel level = helper.getLevel();
		BlockPos p1 = helper.absolutePos(new BlockPos(3, 2, 6));
		BlockPos p2 = helper.absolutePos(new BlockPos(5, 4, 6));
		EntityGate gate = Gate.constructGate(level, p1, p2, Gate.getGateByID(0), Direction.SOUTH, Owner.EMPTY).orElse(null);
		check(helper, gate != null, "gate was not constructed");
		level.addFreshEntity(gate);
		net.minecraft.server.level.ServerPlayer player = helper.makeMockServerPlayerInLevel();
		try {
			player.setGameMode(GameType.SURVIVAL);
			net.shadowmage.ancientwarfare.core.container.ContainerBase c = net.shadowmage.ancientwarfare.core.network.NetworkHandler.createContainerForTest(
					net.shadowmage.ancientwarfare.core.network.NetworkHandler.GUI_GATE_CONTROL, player, gate.getId(), 0, 0);
			CompoundTag forged = new CompoundTag();
			forged.putString("owner", "SomeFriend");
			c.handlePacketData(forged);
			check(helper, !"SomeFriend".equals(gate.getOwner().getName()), "a survival player changed the gate's owner to " + gate.getOwner().getName());
			player.setGameMode(GameType.CREATIVE);
			c.handlePacketData(forged);
			check(helper, "SomeFriend".equals(gate.getOwner().getName()), "a creative player could not change the owner: " + gate.getOwner().getName());
		}
		finally {
			level.getServer().getPlayerList().remove(player);
			gate.discard();
		}
		helper.succeed();
	}

	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 400)
	public static void gateOpensAndCloses(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		BlockPos p1 = helper.absolutePos(new BlockPos(3, 2, 6));
		BlockPos p2 = helper.absolutePos(new BlockPos(7, 4, 6));
		EntityGate gate = Gate.constructGate(level, p1, p2, Gate.getGateByID(0), Direction.SOUTH, Owner.EMPTY).orElse(null);
		check(helper, gate != null, "gate was not constructed");
		level.addFreshEntity(gate);
		boolean[] opened = new boolean[1];
		helper.runAfterDelay(5, () -> {
			check(helper, level.getBlockState(p1).getBlock() == AWStructureBlocks.GATE_PROXY.get(), "closed gate has no proxy block at " + p1 + ": " + level.getBlockState(p1));
			gate.activateGate();
		});
		helper.succeedWhen(() -> {
			if (!opened[0]) {
				check(helper, gate.edgePosition >= gate.edgeMax && gate.getOpeningStatus() == 0, "gate not open yet: " + gate.edgePosition + " / " + gate.edgeMax);
				opened[0] = true;
				gate.activateGate();
			}
			check(helper, gate.isClosed(), "gate not closed again yet: " + gate.edgePosition);
			check(helper, level.getBlockState(p1).getBlock() == AWStructureBlocks.GATE_PROXY.get(), "no proxy block after closing");
		});
	}

	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 100)
	public static void soundBlockTicksAndKeepsDisguise(GameTestHelper helper) {
		BlockPos pos = new BlockPos(4, 2, 4);
		helper.setBlock(pos, AWStructureBlocks.SOUND_BLOCK.get());
		TileSoundBlock tile = helper.getBlockEntity(pos);
		tile.setDisguiseState(new ItemStack(Blocks.STONE_BRICKS));
		check(helper, tile.getDisguiseState() != null && tile.getDisguiseState().is(Blocks.STONE_BRICKS), "disguise not set from a full block item");
		CompoundTag tag = tile.saveWithFullMetadata(helper.getLevel().registryAccess());
		helper.setBlock(pos.above(3), AWStructureBlocks.SOUND_BLOCK.get());
		TileSoundBlock copy = helper.getBlockEntity(pos.above(3));
		copy.loadWithComponents(tag, helper.getLevel().registryAccess());
		check(helper, copy.getDisguiseState() != null && copy.getDisguiseState().is(Blocks.STONE_BRICKS), "disguise lost in save / load");
		tile.turnOffByProtectionFlag();
		helper.runAfterDelay(40, helper::succeed);
	}

	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 300)
	public static void coffinOpensAndDropsLoot(GameTestHelper helper) {
		BlockPos pos = new BlockPos(6, 2, 6);
		helper.setBlock(pos, AWStructureBlocks.WOODEN_COFFIN.get());
		TileWoodenCoffin coffin = helper.getBlockEntity(pos);
		coffin.setLootSettings(loot("minecraft:chests/simple_dungeon"));
		helper.makeMockPlayer(GameType.SURVIVAL);
		coffin.open();
		helper.succeedWhen(() -> {
			check(helper, coffin.getLidAngle() > 14.9F, "coffin lid not open yet: " + coffin.getLidAngle());
			AABB box = new AABB(helper.absolutePos(pos)).inflate(4);
			check(helper, !helper.getLevel().getEntitiesOfClass(ItemEntity.class, box).isEmpty(), "open coffin dropped no loot");
		});
	}

	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE)
	public static void statueAndStakeKeepTheirData(GameTestHelper helper) {
		BlockPos statuePos = new BlockPos(3, 2, 3);
		BlockPos stakePos = new BlockPos(8, 2, 8);
		helper.setBlock(statuePos, AWStructureBlocks.STATUE.get());
		helper.setBlock(stakePos, AWStructureBlocks.STAKE.get().defaultBlockState().setValue(net.shadowmage.ancientwarfare.structure.util.StructureProperties.TOP_BOTTOM_PART, net.shadowmage.ancientwarfare.structure.util.TopBottomPart.BOTTOM));
		TileStatue statue = helper.getBlockEntity(statuePos);
		TileStake stake = helper.getBlockEntity(stakePos);
		CompoundTag statueTag = statue.saveWithFullMetadata(helper.getLevel().registryAccess());
		statue.loadWithComponents(statueTag, helper.getLevel().registryAccess());
		check(helper, statue.getPrimaryFacing() != null, "statue has no facing");
		CompoundTag stakeTag = stake.saveWithFullMetadata(helper.getLevel().registryAccess());
		stake.loadWithComponents(stakeTag, helper.getLevel().registryAccess());
		check(helper, !helper.getBlockState(stakePos).getValue(BlockStake.ON_FIRE), "a fresh stake burns");
		check(helper, BlockCoffin.CoffinDirection.fromYaw(0) != null, "coffin direction");
		helper.succeed();
	}

	/*
	 * scan a small build into a template, export it to the original text format, parse that file again, build it
	 * somewhere else (rotated by a quarter turn and back) and compare the blocks
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE)
	public static void scanExportParseBuild(GameTestHelper helper) throws Exception {
		ServerLevel level = helper.getLevel();
		BlockPos min = helper.absolutePos(new BlockPos(1, 2, 1));
		BlockPos max = min.offset(3, 2, 3);
		for (BlockPos p : BlockPos.betweenClosed(min, max)) {
			level.setBlock(p, p.getY() == min.getY() ? Blocks.STONE_BRICKS.defaultBlockState() : Blocks.AIR.defaultBlockState(), 3);
		}
		level.setBlock(min.offset(0, 1, 0), Blocks.OAK_STAIRS.defaultBlockState().setValue(net.minecraft.world.level.block.StairBlock.FACING, Direction.EAST), 3);
		level.setBlock(min.offset(3, 1, 3), Blocks.OAK_LOG.defaultBlockState().setValue(net.minecraft.world.level.block.RotatedPillarBlock.AXIS, Direction.Axis.X), 3);
		level.setBlock(min.offset(1, 1, 2), AWStructureBlocks.STOOL.get().defaultBlockState(), 3);
		level.setBlock(min.offset(2, 2, 1), Blocks.GLOWSTONE.defaultBlockState(), 3);

		//the build key of a scan sits one block above the template origin (TemplateScanner): key = min.below() -> offset 0
		StructureTemplate scanned = TemplateScanner.scan(level, Collections.emptySet(), min, max, min.below(), 0, "gametest_scan");
		File dir = Files.createTempDirectory("aw_template_test").toFile();
		check(helper, TemplateExporter.exportTo(scanned, dir), "template export failed");
		File[] files = dir.listFiles();
		check(helper, files != null && files.length == 1, "expected one exported template file");
		List<String> lines = Files.readAllLines(files[0].toPath(), StandardCharsets.ISO_8859_1).stream().filter(l -> !l.startsWith("#")).collect(Collectors.toList());
		StructureTemplate parsed = TemplateParser.INSTANCE.parseTemplate(files[0].getPath(), lines).map(r -> r.getData()).orElse(null);
		check(helper, parsed != null, "exported template could not be parsed again");

		BlockPos target = helper.absolutePos(new BlockPos(8, 2, 8));
		//turns = (face + 2) % 4: building towards north is the unrotated template
		StructureBuilder builder = new StructureBuilder(level, parsed, Direction.NORTH, target);
		String info = " [size " + parsed.getSize() + " offset " + parsed.getOffset() + " bb " + builder.getBoundingBox() + " rule0 parsed " + parsed.getRuleAt(net.minecraft.core.Vec3i.ZERO).isPresent() + " scanned " + scanned.getRuleAt(net.minecraft.core.Vec3i.ZERO).isPresent() + " target " + target + "]";
		builder.instantConstruction();
		for (BlockPos p : BlockPos.betweenClosed(min, max)) {
			BlockPos q = target.offset(p.getX() - min.getX(), p.getY() - min.getY(), p.getZ() - min.getZ());
			BlockState expected = level.getBlockState(p);
			BlockState actual = level.getBlockState(q);
			check(helper, expected.equals(actual), "block mismatch at offset " + p.subtract(min) + ": scanned " + expected + ", built " + actual + info);
		}
		helper.succeed();
	}

	/* a drafting station that has a structure with this needed list (as a save would hold it) */
	private static TileDraftingStation draftingStation(GameTestHelper helper, BlockPos pos, ItemStack... needed) {
		helper.setBlock(pos, AWStructureBlocks.DRAFTING_STATION.get());
		TileDraftingStation station = helper.getBlockEntity(pos);
		CompoundTag tag = station.saveWithFullMetadata(helper.getLevel().registryAccess());
		tag.putString("structureName", "test_structure");
		tag.putInt("totalTime", 64);
		net.minecraft.nbt.ListTag list = new net.minecraft.nbt.ListTag();
		for (ItemStack stack : needed) {
			CompoundTag entry = new CompoundTag();
			entry.put("stackRequired", net.shadowmage.ancientwarfare.core.util.NBTHelper.writeItemStack(stack));
			list.add(entry);
		}
		tag.put("buildResources", list);
		station.loadWithComponents(tag, helper.getLevel().registryAccess());
		return station;
	}

	private static net.shadowmage.ancientwarfare.structure.container.ContainerDraftingStation draftingContainer(GameTestHelper helper, BlockPos pos,
			net.minecraft.server.level.ServerPlayer player) {
		BlockPos at = helper.absolutePos(pos);
		return (net.shadowmage.ancientwarfare.structure.container.ContainerDraftingStation) net.shadowmage.ancientwarfare.core.network.NetworkHandler
				.createContainerForTest(net.shadowmage.ancientwarfare.core.network.NetworkHandler.GUI_DRAFTING_STATION, player, at.getX(), at.getY(), at.getZ());
	}

	/*
	 * The still-needed list goes to the client only when it changes. It is compared entry by entry: the container keeps
	 * copies, and ItemStack has no equals, so a plain list compare never matched and the list was resent every tick.
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "draftingContainer")
	public static void draftingNeededListSentOnlyOnChange(GameTestHelper helper) {
		if (net.shadowmage.ancientwarfare.gametest.GameTestSupport.skipMockServerPlayerTestWithEpicFight(helper, "draftingNeededListSentOnlyOnChange")) {
			return;
		}
		BlockPos pos = new BlockPos(4, 2, 4);
		TileDraftingStation station = draftingStation(helper, pos, new ItemStack(Items.OAK_PLANKS, 40), new ItemStack(Items.COBBLESTONE, 24));
		net.minecraft.server.level.ServerPlayer player = helper.makeMockServerPlayerInLevel();
		try {
			var container = draftingContainer(helper, pos, player);
			container.detectAndSendChanges();
			ItemStack first = container.neededResources.get(0);
			container.detectAndSendChanges();
			check(helper, container.neededResources.get(0) == first, "an unchanged needed list was replaced (and sent) again");
			station.getNeededResources().get(0).shrink(1); //the tile ate one plank
			container.detectAndSendChanges();
			check(helper, container.neededResources.get(0).getCount() == 39, "a changed needed list was not taken: " + container.neededResources);
		}
		finally {
			helper.getLevel().getServer().getPlayerList().remove(player);
		}
		helper.succeed();
	}

	/* the still-needed list survives the way to the client: each entry is written as the item, not as an empty tag (a
	   template's list holds one entry per full stack, so one item can have several) */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "draftingContainer")
	public static void draftingNeededListReachesTheClient(GameTestHelper helper) throws ReflectiveOperationException {
		if (net.shadowmage.ancientwarfare.gametest.GameTestSupport.skipMockServerPlayerTestWithEpicFight(helper, "draftingNeededListReachesTheClient")) {
			return;
		}
		BlockPos pos = new BlockPos(4, 2, 4);
		draftingStation(helper, pos, new ItemStack(Items.OAK_PLANKS, 40), new ItemStack(Items.COBBLESTONE, 64), new ItemStack(Items.COBBLESTONE, 52));
		net.minecraft.server.level.ServerPlayer player = helper.makeMockServerPlayerInLevel();
		try {
			var container = draftingContainer(helper, pos, player);
			java.lang.reflect.Method write = container.getClass().getDeclaredMethod("getResourceListTag", net.minecraft.core.NonNullList.class);
			java.lang.reflect.Method read = container.getClass().getDeclaredMethod("readResourceList", net.minecraft.nbt.ListTag.class, net.minecraft.core.NonNullList.class);
			write.setAccessible(true);
			read.setAccessible(true);
			net.minecraft.nbt.ListTag sent = (net.minecraft.nbt.ListTag) write.invoke(container, container.neededResources);
			net.minecraft.core.NonNullList<ItemStack> received = net.minecraft.core.NonNullList.create();
			read.invoke(container, sent, received);
			check(helper, received.size() == 3 && ItemStack.matches(received.get(0), new ItemStack(Items.OAK_PLANKS, 40))
					&& ItemStack.matches(received.get(1), new ItemStack(Items.COBBLESTONE, 64)) && ItemStack.matches(received.get(2), new ItemStack(Items.COBBLESTONE, 52)), "the client would get " + received + " from " + sent);
		}
		finally {
			helper.getLevel().getServer().getPlayerList().remove(player);
		}
		helper.succeed();
	}

	/* shift-click on Output moves the finished item to the player, not into Input; shift-click on the last player slot works */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "draftingContainer")
	public static void draftingOutputShiftClickGoesToPlayer(GameTestHelper helper) {
		if (net.shadowmage.ancientwarfare.gametest.GameTestSupport.skipMockServerPlayerTestWithEpicFight(helper, "draftingOutputShiftClickGoesToPlayer")) {
			return;
		}
		BlockPos pos = new BlockPos(4, 2, 4);
		TileDraftingStation station = draftingStation(helper, pos);
		net.minecraft.server.level.ServerPlayer player = helper.makeMockServerPlayerInLevel();
		try {
			var container = draftingContainer(helper, pos, player);
			station.outputSlot.setStackInSlot(0, new ItemStack(Items.PAPER));
			container.quickMoveStack(player, 27);
			check(helper, station.outputSlot.getStackInSlot(0).isEmpty(), "Output still holds " + station.outputSlot.getStackInSlot(0));
			check(helper, station.inputSlots.getStackInSlot(0).isEmpty(), "the finished item went into Input: " + station.inputSlots.getStackInSlot(0));
			check(helper, player.getInventory().countItem(Items.PAPER) == 1, "the player did not get the finished item");
			int last = container.slots.size() - 1;
			container.getSlot(last).set(new ItemStack(Items.COBBLESTONE, 5));
			container.quickMoveStack(player, last);
			check(helper, station.inputSlots.getStackInSlot(0).getCount() == 5, "the last player slot did not move into Input: " + station.inputSlots.getStackInSlot(0));
		}
		finally {
			helper.getLevel().getServer().getPlayerList().remove(player);
		}
		helper.succeed();
	}

	/* the structure scanner block marks its chunk changed when the scanner item is put in (it only sent a block update) */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "slotMarks")
	public static void scannerItemMarksTheChunk(GameTestHelper helper) {
		BlockPos pos = new BlockPos(4, 2, 4);
		helper.setBlock(pos, AWStructureBlocks.STRUCTURE_SCANNER_BLOCK.get());
		net.shadowmage.ancientwarfare.structure.tile.TileStructureScanner scanner = helper.getBlockEntity(pos);
		net.minecraft.world.level.chunk.LevelChunk chunk = helper.getLevel().getChunkAt(helper.absolutePos(pos));
		chunk.setUnsaved(false);
		ItemStack left = scanner.getScannerInventory().insertItem(0, new ItemStack(net.shadowmage.ancientwarfare.structure.init.AWStructureItems.STRUCTURE_SCANNER.get()), false);
		check(helper, left.isEmpty(), "the scanner block did not take the scanner: " + left);
		check(helper, chunk.isUnsaved(), "the scanner item put in did not mark the chunk changed");
		helper.succeed();
	}

	/* a shift-click that merges into an input stack of the drafting station marks the chunk (its screen is no ContainerTileBase) */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "slotMarks")
	public static void draftingShiftClickMergeMarksTheChunk(GameTestHelper helper) {
		if (net.shadowmage.ancientwarfare.gametest.GameTestSupport.skipMockServerPlayerTestWithEpicFight(helper, "draftingShiftClickMergeMarksTheChunk")) {
			return;
		}
		BlockPos pos = new BlockPos(4, 2, 4);
		helper.setBlock(pos, AWStructureBlocks.DRAFTING_STATION.get());
		BlockPos at = helper.absolutePos(pos);
		TileDraftingStation station = helper.getBlockEntity(pos);
		station.inputSlots.setStackInSlot(0, new ItemStack(Items.COBBLESTONE, 10));
		net.minecraft.server.level.ServerPlayer player = helper.makeMockServerPlayerInLevel();
		try {
			net.shadowmage.ancientwarfare.core.container.ContainerBase c = net.shadowmage.ancientwarfare.core.network.NetworkHandler.createContainerForTest(
					net.shadowmage.ancientwarfare.core.network.NetworkHandler.GUI_DRAFTING_STATION, player, at.getX(), at.getY(), at.getZ());
			player.getInventory().setItem(0, new ItemStack(Items.COBBLESTONE, 5));
			int hotbar0 = -1;
			for (int i = 0; i < c.slots.size(); i++) {
				if (c.getSlot(i).container == player.getInventory() && c.getSlot(i).getContainerSlot() == 0) {
					hotbar0 = i;
				}
			}
			net.minecraft.world.level.chunk.LevelChunk chunk = helper.getLevel().getChunkAt(at);
			chunk.setUnsaved(false);
			c.clicked(hotbar0, 0, net.minecraft.world.inventory.ClickType.QUICK_MOVE, player);
			check(helper, station.inputSlots.getStackInSlot(0).getCount() == 15, "the shift-click did not merge into Input: " + station.inputSlots.getStackInSlot(0));
			check(helper, chunk.isUnsaved(), "a shift-click merged into Input but the chunk is not marked changed");
		}
		finally {
			helper.getLevel().getServer().getPlayerList().remove(player);
		}
		helper.succeed();
	}

	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE)
	public static void enchantedItemSurvivesTileSaveLoad(GameTestHelper helper) {
		BlockPos pos = new BlockPos(4, 2, 4);
		helper.setBlock(pos, AWStructureBlocks.DRAFTING_STATION.get());
		TileDraftingStation station = helper.getBlockEntity(pos);
		ItemStack sword = new ItemStack(Items.DIAMOND_SWORD);
		sword.enchant(helper.getLevel().registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.SHARPNESS), 4);
		station.inputSlots.setStackInSlot(3, sword.copy());
		CompoundTag tag = station.saveWithFullMetadata(helper.getLevel().registryAccess());
		helper.setBlock(pos.above(2), AWStructureBlocks.DRAFTING_STATION.get());
		TileDraftingStation copy = helper.getBlockEntity(pos.above(2));
		copy.loadWithComponents(tag, helper.getLevel().registryAccess());
		check(helper, ItemStack.matches(sword, copy.inputSlots.getStackInSlot(3)), "enchanted sword changed in save / load: " + copy.inputSlots.getStackInSlot(3));
		helper.succeed();
	}

	/*
	 * an original 1.12 template file (shipped in the default pack under assets/ancientwarfare/template) is loaded at
	 * startup, its 1.12 block states are upgraded and it builds real blocks
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE)
	public static void originalTemplateBuilds(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		StructureTemplate template = net.shadowmage.ancientwarfare.structure.template.StructureTemplateManager.getTemplate("wall_bandit_straight").orElse(null);
		check(helper, template != null, "the original sample template wall_bandit_straight was not loaded");
		BlockPos target = helper.absolutePos(new BlockPos(1, 3, 6));
		StructureBuilder builder = new StructureBuilder(level, template, Direction.NORTH, target);
		builder.instantConstruction();
		StructureBB bb = builder.getBoundingBox();
		int grass = 0;
		int stairs = 0;
		int other = 0;
		for (BlockPos p : BlockPos.betweenClosed(bb.min, bb.max)) {
			BlockState state = level.getBlockState(p);
			if (state.is(Blocks.GRASS_BLOCK)) {
				grass++;
			} else if (state.getBlock() instanceof net.minecraft.world.level.block.StairBlock) {
				stairs++;
			} else if (!state.isAir()) {
				other++;
			}
		}
		for (BlockPos p : BlockPos.betweenClosed(bb.min, bb.max)) {
			level.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
		}
		level.getEntitiesOfClass(Entity.class, bb.getAABB().inflate(2), e -> !(e instanceof Player)).forEach(Entity::discard);
		check(helper, grass > 0, "no grass block built from the 1.12 state minecraft:grass[snowy=false] (stairs " + stairs + ", other " + other + ")");
		check(helper, stairs > 0, "no stairs built (grass " + grass + ", other " + other + ")");
		check(helper, other > 0, "nothing else built (grass " + grass + ", stairs " + stairs + ")");
		helper.succeed();
	}


	/*
	 * Big modpack audit: 1.12 loot chest and loot basket were TileEntityChest subclasses with the vanilla item handler
	 * capability on every face. An empty chest without loot settings is a plain 27 slot inventory for a pipe.
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE)
	public static void lootChestAndBasketExposeTheirInventory(GameTestHelper helper) {
		BlockPos[] positions = {new BlockPos(2, 2, 2), new BlockPos(6, 2, 2)};
		helper.setBlock(positions[0], AWStructureBlocks.ADVANCED_LOOT_CHEST.get());
		helper.setBlock(positions[1], AWStructureBlocks.LOOT_BASKET.get());
		for (BlockPos pos : positions) {
			for (Direction side : new Direction[] {Direction.UP, Direction.DOWN, Direction.NORTH, null}) {
				net.neoforged.neoforge.items.IItemHandler handler = helper.getLevel().getCapability(net.neoforged.neoforge.capabilities.Capabilities.ItemHandler.BLOCK, helper.absolutePos(pos), side);
				check(helper, handler != null && handler.getSlots() == 27, "27 slot item handler at " + pos + " face " + side);
				check(helper, handler.insertItem(5, new ItemStack(Items.GOLD_INGOT, 4), true).isEmpty() && handler.getStackInSlot(5).isEmpty(), "a simulated insert changes nothing");
				check(helper, handler.insertItem(5, new ItemStack(Items.GOLD_INGOT, 4), false).isEmpty() && handler.extractItem(5, 1, true).getCount() == 1 && handler.getStackInSlot(5).getCount() == 4, "insert, then a simulated extract leaves 4");
				check(helper, handler.extractItem(5, 64, false).getCount() == 4 && handler.getStackInSlot(5).isEmpty(), "an extract of more than is there gives the 4");
			}
		}
		helper.succeed();
	}
}
