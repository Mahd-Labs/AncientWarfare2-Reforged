package net.shadowmage.ancientwarfare.npc.gametest;

import net.shadowmage.ancientwarfare.npc.item.BatonCommands;
import net.shadowmage.ancientwarfare.npc.item.BatonCommands.TargetKind;
import net.shadowmage.ancientwarfare.npc.item.ItemCommandBaton;
import net.shadowmage.ancientwarfare.npc.item.ItemCommandBaton.BatonMode;
import net.shadowmage.ancientwarfare.npc.npc_command.NpcCommand.CommandType;
import net.minecraft.network.chat.Component;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.scores.Team;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.core.init.AWCoreItems;
import net.shadowmage.ancientwarfare.core.interfaces.IWorkSite;
import net.shadowmage.ancientwarfare.core.interfaces.IWorker;
import net.shadowmage.ancientwarfare.core.owner.Owner;
import net.shadowmage.ancientwarfare.core.upgrade.WorksiteUpgrade;
import net.shadowmage.ancientwarfare.npc.ai.NpcAI;
import net.shadowmage.ancientwarfare.npc.entity.NpcBase;
import net.shadowmage.ancientwarfare.npc.entity.NpcCombat;
import net.shadowmage.ancientwarfare.npc.entity.NpcCourier;
import net.shadowmage.ancientwarfare.npc.config.AWNPCStatics;
import net.shadowmage.ancientwarfare.npc.entity.NpcPlayerOwned;
import net.shadowmage.ancientwarfare.npc.entity.NpcWorker;
import net.shadowmage.ancientwarfare.npc.entity.NpcTiers;
import net.shadowmage.ancientwarfare.npc.entity.faction.NpcFaction;
import net.shadowmage.ancientwarfare.npc.init.AWNPCEntities;
import net.shadowmage.ancientwarfare.npc.init.AWNPCItems;
import net.shadowmage.ancientwarfare.npc.orders.CombatOrder;
import net.shadowmage.ancientwarfare.npc.orders.RoutingOrder;
import net.shadowmage.ancientwarfare.npc.orders.UpkeepOrder;
import net.shadowmage.ancientwarfare.npc.orders.WorkOrder;
import net.shadowmage.ancientwarfare.npc.registry.FactionRegistry;
import net.shadowmage.ancientwarfare.npc.registry.NpcDefaultsRegistry;

import javax.annotation.Nullable;
import java.util.Collections;
import java.util.List;
import java.util.Set;

/*
 * Headless checks of the NPC module (run with ./gradlew runGameTestServer). The template is an empty 16x16x16 space;
 * every test lays its own stone floor at y = 1 and works at y = 2.
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class NpcGameTests {
	private static final String TEMPLATE = "npc_empty";
	private static final String OWNER = "AwTestOwner";

	/*
	 * -Daw.gametest.refugeRepeat=N runs the two refuge reaction tests N more times each (each copy in a batch of
	 * its own, one after the other: copies side by side saw each other's zombies and shared the static trace hook); nothing without the property
	 */
	@net.minecraft.gametest.framework.GameTestGenerator
	public static java.util.Collection<net.minecraft.gametest.framework.TestFunction> refugeRepeats() {
		int n = Integer.getInteger("aw.gametest.refugeRepeat", 0);
		List<net.minecraft.gametest.framework.TestFunction> out = new java.util.ArrayList<>();
		for (int i = 0; i < n; i++) {
			out.add(new net.minecraft.gametest.framework.TestFunction("refugeRepeatSees" + i, "refugerepeat_seesnewthreat_" + i, AncientWarfare.MOD_ID + ":" + TEMPLATE, 1800, 0, true, NpcGameTests::fleeRefugeSeesNewThreat));
			out.add(new net.minecraft.gametest.framework.TestFunction("refugeRepeatWait" + i, "refugerepeat_waitsaway_" + i, AncientWarfare.MOD_ID + ":" + TEMPLATE, 1800, 0, true, NpcGameTests::fleeWaitsAwayWhileThreatAtRefuge));
			out.add(new net.minecraft.gametest.framework.TestFunction("refugeRepeatLiveStill" + i, "refugerepeat_livestill_" + i, AncientWarfare.MOD_ID + ":" + TEMPLATE, 3600, 0, true, NpcGameTests::fleeLiveStillZombieAtHall));
			out.add(new net.minecraft.gametest.framework.TestFunction("refugeRepeatLiveAttack" + i, "refugerepeat_liveattack_" + i, AncientWarfare.MOD_ID + ":" + TEMPLATE, 3600, 0, true, NpcGameTests::fleeLiveAttackingZombieAtHall));
			out.add(new net.minecraft.gametest.framework.TestFunction("refugeRepeatUnreachable" + i, "refugerepeat_unreachable_" + i, AncientWarfare.MOD_ID + ":" + TEMPLATE, 400, 0, true, NpcGameTests::fleeDropsUnreachableSpot));
		}
		return out;
	}

	private static void check(GameTestHelper helper, boolean condition, String message) {
		if (!condition) {
			helper.fail(message);
		}
	}

	/* what an NPC that does not move is doing, for the failure message (flaky worker tests) */
	private static String state(NpcBase npc) {
		net.minecraft.world.level.Level level = npc.level();
		StringBuilder goals = new StringBuilder();
		npc.goalSelector.getAvailableGoals().stream().filter(net.minecraft.world.entity.ai.goal.WrappedGoal::isRunning)
				.forEach(g -> goals.append(g.getGoal().getClass().getSimpleName()).append(' '));
		return " [state: dayTime " + level.getDayTime() % 24000 + ", isDay " + level.isDay() + ", raining " + level.isRaining()
				+ ", shouldBeAtHome " + npc.shouldBeAtHome() + ", food " + npc.getFoodRemaining() + ", pos " + npc.blockPosition().toShortString()
				+ ", home distance^2 " + (int) npc.getDistanceSqFromHome() + ", pathing " + npc.getNavigation().isInProgress()
				+ ", goals " + goals.toString().trim() + "]";
	}

	private static void require(boolean condition, String message) {
		if (!condition) {
			throw new GameTestAssertException(message);
		}
	}

	private static void floor(GameTestHelper helper) {
		for (int x = 0; x < 16; x++) {
			for (int z = 0; z < 16; z++) {
				helper.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
			}
		}
	}

	private static <T extends Entity> T place(GameTestHelper helper, T entity, int x, int z) {
		Vec3 pos = Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(x, 2, z)));
		entity.moveTo(pos.x, pos.y, pos.z, 0, 0);
		if (entity instanceof NpcBase) {
			//what ItemNpcSpawner does; without a home the 1.12 attack range formula measures from the world origin
			((NpcBase) entity).setHomeAreaAtCurrentPosition();
			//a default home moves to any town hall within its range, and the GameTest world has stray town
			//halls (other tests, generated towns); test NPCs keep the home the test gives them unless a test says otherwise
			((NpcBase) entity).setHomeSetByPlayer(true);
		}
		helper.getLevel().addFreshEntity(entity);
		return entity;
	}

	@SuppressWarnings("unchecked")
	/* a bed of another mod built on BedBlock without FACING is not a bed for NPCs (it threw) */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE)
	public static void npcIgnoresBedWithoutFacing(GameTestHelper helper) {
		floor(helper);
		helper.setBlock(new BlockPos(6, 2, 4), net.shadowmage.ancientwarfare.automation.gametest.GameTestBlocks.ODD_BED.get());
		NpcWorker npc = owned(helper, "worker", "miner", 4, 4);
		check(helper, npc.findBed() == null, "the odd bed is not taken as a bed");
		helper.succeed();
	}

	/* a food item of another mod that throws for the null entity counts as no food */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE)
	public static void npcFoodValueSurvivesThrowingFood(GameTestHelper helper) {
		ItemStack odd = new ItemStack(net.shadowmage.ancientwarfare.automation.gametest.GameTestBlocks.THROWING_FOOD.get());
		check(helper, net.shadowmage.ancientwarfare.npc.AncientWarfareNPC.statics.getFoodValue(odd) == 0, "the throwing food counts as no food");
		check(helper, net.shadowmage.ancientwarfare.npc.AncientWarfareNPC.statics.getFoodValue(new ItemStack(Items.BREAD)) > 0, "bread still counts");
		helper.succeed();
	}

	private static <T extends NpcBase> T owned(GameTestHelper helper, String type, String subType, int x, int z) {
		NpcBase npc = net.shadowmage.ancientwarfare.gametest.GameTestSupport.createNpcWithStarterGear(helper.getLevel(), type, subType, "");
		if (npc == null) {
			throw new GameTestAssertException("could not create npc " + type);
		}
		npc.setOwnerName(OWNER);
		npc.setFoodRemaining(6000);
		return (T) place(helper, npc, x, z);
	}

	private static ChestBlockEntity chest(GameTestHelper helper, int x, int z) {
		BlockPos pos = new BlockPos(x, 2, z);
		helper.setBlock(pos, Blocks.CHEST);
		return (ChestBlockEntity) helper.getLevel().getBlockEntity(helper.absolutePos(pos));
	}

	/* every registered npc type can be created from its entity type alone (what "/summon" does) */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE)
	public static void everyNpcTypeCanBeCreated(GameTestHelper helper) {
		floor(helper);
		int i = 0;
		for (AWNPCEntities.NpcDeclaration declaration : AWNPCEntities.getNpcMap().values()) {
			NpcBase npc = declaration.getEntityType().create(helper.getLevel());
			check(helper, npc != null, "entity of " + declaration.name() + " is created");
			place(helper, npc, 1 + (i % 7) * 2, 1 + (i / 7) * 2);
			check(helper, npc.getNpcFullType() != null && !npc.getNpcFullType().isEmpty(), declaration.name() + " has a full type");
			if (npc instanceof NpcFaction) {
				check(helper, FactionRegistry.getFactionNames().contains(((NpcFaction) npc).getFaction()), declaration.name() + " has a registered default faction");
			}
			CompoundTag tag = new CompoundTag();
			check(helper, npc.saveWithoutId(tag).contains("levelingStats"), declaration.name() + " saves its data");
			i++;
		}
		check(helper, i == 22, "22 npc entity types are registered, found " + i);
		helper.succeed();
	}

	/* experience raises the level and with it the attack damage (combat) */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE)
	public static void experienceRaisesLevelAndDamage(GameTestHelper helper) {
		floor(helper);
		NpcCombat npc = owned(helper, "combat", "soldier", 4, 4);
		check(helper, npc.getMainHandItem().is(Items.IRON_SWORD), "soldier sub type spawns with an iron sword");
		int levelBefore = npc.getLevelingStats().getLevel();
		double damageBefore = npc.getAttribute(Attributes.ATTACK_DAMAGE).getBaseValue();
		npc.addExperience(100000);
		int levelAfter = npc.getLevelingStats().getLevel();
		double damageAfter = npc.getAttribute(Attributes.ATTACK_DAMAGE).getBaseValue();
		check(helper, levelBefore == 0, "a new npc is level 0");
		check(helper, levelAfter > levelBefore, "experience raises the level (now " + levelAfter + ")");
		check(helper, damageAfter > damageBefore, "attack damage grows with the level: " + damageBefore + " -> " + damageAfter);
		helper.succeed();
	}

	/* inventory, orders, level and owner survive writing to and reading from NBT */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE)
	public static void npcSurvivesSaveAndLoad(GameTestHelper helper) {
		floor(helper);
		NpcCombat npc = owned(helper, "combat", "soldier", 4, 4);
		//an enchanted weapon: enchantments are registry backed components, they only survive with a real registry access
		ItemStack sword = new ItemStack(Items.IRON_SWORD);
		sword.enchant(helper.getLevel().registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT).getOrThrow(net.minecraft.world.item.enchantment.Enchantments.SHARPNESS), 3);
		npc.setItemSlot(EquipmentSlot.MAINHAND, sword);
		ItemStack orders = new ItemStack(AWNPCItems.COMBAT_ORDER.get());
		CombatOrder order = CombatOrder.getCombatOrder(orders);
		order.addPatrolPoint(helper.getLevel(), helper.absolutePos(new BlockPos(2, 2, 2)));
		order.addPatrolPoint(helper.getLevel(), helper.absolutePos(new BlockPos(8, 2, 8)));
		order.write(orders);
		npc.setItemStackToSlot(NpcBase.ORDER_SLOT, orders);
		npc.setItemStackToSlot(NpcBase.UPKEEP_SLOT, new ItemStack(AWNPCItems.UPKEEP_ORDER.get()));
		npc.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
		npc.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(AWNPCItems.WOODEN_SHIELD.get()));
		npc.addExperience(100000);
		npc.setFoodRemaining(1234);
		int level = npc.getLevelingStats().getLevel();

		CompoundTag tag = new CompoundTag();
		check(helper, npc.save(tag), "npc can be saved");
		Entity loadedEntity = EntityType.loadEntityRecursive(tag, helper.getLevel(), e -> e);
		check(helper, loadedEntity instanceof NpcCombat, "saved npc loads as NpcCombat");
		NpcCombat loaded = (NpcCombat) loadedEntity;
		check(helper, loaded.getMainHandItem().is(Items.IRON_SWORD), "main hand item is kept");
		check(helper, net.shadowmage.ancientwarfare.npc.entity.RangeAttackHelper.getEnchantmentLevel(loaded, net.minecraft.world.item.enchantment.Enchantments.SHARPNESS, loaded.getMainHandItem()) == 3, "the enchantment of the weapon is kept");
		//the same through the item form (NBTHelper item stack round trip inside the spawner item)
		NpcBase respawned = net.shadowmage.ancientwarfare.npc.item.ItemNpcSpawner.createNpcFromItem(helper.getLevel(), net.shadowmage.ancientwarfare.npc.item.ItemNpcSpawner.getSpawnerItemForNpc(npc));
		check(helper, respawned instanceof NpcCombat && net.shadowmage.ancientwarfare.npc.entity.RangeAttackHelper.getEnchantmentLevel(respawned, net.minecraft.world.item.enchantment.Enchantments.SHARPNESS, respawned.getMainHandItem()) == 3, "the enchantment survives repacking into a spawner item");
		check(helper, respawned.getLevelingStats().getLevel() == level, "the level survives repacking into a spawner item");
		check(helper, loaded.getOffhandItem().is(AWNPCItems.WOODEN_SHIELD.get()), "shield is kept");
		check(helper, loaded.getItemBySlot(EquipmentSlot.HEAD).is(Items.IRON_HELMET), "helmet is kept");
		check(helper, loaded.ordersStack.is(AWNPCItems.COMBAT_ORDER.get()), "orders item is kept");
		check(helper, CombatOrder.getCombatOrder(loaded.ordersStack).size() == 2, "the orders keep their two patrol points: " + CombatOrder.getCombatOrder(loaded.ordersStack).size() + " before " + CombatOrder.getCombatOrder(npc.ordersStack).size() + " tag " + tag.get("ordersStack"));
		check(helper, loaded.upkeepStack.is(AWNPCItems.UPKEEP_ORDER.get()), "upkeep order is kept");
		check(helper, loaded.getLevelingStats().getLevel() == level && level > 0, "level is kept (" + level + ")");
		check(helper, OWNER.equals(loaded.getOwner().getName()), "owner is kept");
		check(helper, loaded.getFoodRemaining() == 1234, "food value is kept");
		check(helper, "soldier".equals(loaded.getNpcSubType()), "sub type follows the weapon");
		helper.succeed();
	}

	/* two soldiers of factions that are hostile towards each other fight */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 600)
	public static void hostileFactionSoldiersFight(GameTestHelper helper) {
		floor(helper);
		String factionA = null;
		String factionB = null;
		for (String a : FactionRegistry.getFactionNames()) {
			for (String b : FactionRegistry.getFactionNames()) {
				if (!a.equals(b) && FactionRegistry.getFaction(a).isHostileTowards(b) && FactionRegistry.getFaction(b).isHostileTowards(a)
						&& NpcDefaultsRegistry.getFactionNpcDefault(a, "soldier").isEnabled() && NpcDefaultsRegistry.getFactionNpcDefault(b, "soldier").isEnabled()) {
					factionA = a;
					factionB = b;
					break;
				}
			}
			if (factionA != null) {
				break;
			}
		}
		check(helper, factionA != null, "two mutually hostile factions exist");
		NpcBase first = place(helper, AWNPCEntities.createNpc(helper.getLevel(), "faction.soldier", "", factionA), 5, 7);
		NpcBase second = place(helper, AWNPCEntities.createNpc(helper.getLevel(), "faction.soldier", "", factionB), 10, 7);
		check(helper, first.isHostileTowards(second) && second.isHostileTowards(first), factionA + " and " + factionB + " soldiers are hostile");
		helper.succeedWhen(() -> {
			require(first.getTarget() == second || second.getTarget() == first, "a soldier targets the other");
			require(!first.isAlive() || !second.isAlive() || first.getHealth() < first.getMaxHealth() || second.getHealth() < second.getMaxHealth(), "a soldier was damaged: dist " + first.distanceTo(second) + " targets " + first.getTarget() + " / " + second.getTarget() + " dmg " + first.getAttributeValue(Attributes.ATTACK_DAMAGE) + " tasks " + first.getAITasks() + " alive " + first.isAlive() + second.isAlive());
		});
	}

	/* an owned combat npc attacks a hostile mob */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 600)
	public static void ownedSoldierAttacksZombie(GameTestHelper helper) {
		floor(helper);
		for (int x = 0; x < 16; x++) {
			for (int z = 0; z < 16; z++) {
				helper.setBlock(new BlockPos(x, 6, z), Blocks.STONE); //roof: no sunlight on the zombie
			}
		}
		NpcCombat npc = owned(helper, "combat", "soldier", 4, 7);
		Zombie zombie = place(helper, EntityType.ZOMBIE.create(helper.getLevel()), 10, 7);
		zombie.setNoAi(true);
		check(helper, npc.isHostileTowards(zombie), "owned npcs are hostile towards zombies");
		helper.succeedWhen(() -> {
			require(npc.getTarget() == zombie || !zombie.isAlive(), "the soldier targets the zombie");
			require(!zombie.isAlive() || zombie.getHealth() < zombie.getMaxHealth(), "the zombie was damaged");
		});
	}

	/* an owned combat npc with a combat order walks its patrol route */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 800)
	public static void ownedSoldierPatrols(GameTestHelper helper) {
		floor(helper);
		NpcCombat npc = owned(helper, "combat", "soldier", 2, 2);
		BlockPos far = helper.absolutePos(new BlockPos(12, 2, 12));
		ItemStack orders = new ItemStack(AWNPCItems.COMBAT_ORDER.get());
		CombatOrder order = CombatOrder.getCombatOrder(orders);
		order.addPatrolPoint(helper.getLevel(), far);
		order.addPatrolPoint(helper.getLevel(), helper.absolutePos(new BlockPos(2, 2, 2)));
		order.write(orders);
		npc.setItemStackToSlot(NpcBase.ORDER_SLOT, orders);
		helper.succeedWhen(() -> require(npc.getDistanceSq(far) < 9, "the soldier reaches the far patrol point, distance^2 " + npc.getDistanceSq(far)));
	}

	/* a worker with a work order walks to the work site and works there */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 800)
	public static void workerWorksAtWorksite(GameTestHelper helper) {
		floor(helper);
		BlockPos sitePos = new BlockPos(12, 2, 12);
		helper.setBlock(sitePos, Blocks.BARREL);
		BlockPos absSite = helper.absolutePos(sitePos);
		ServerLevel level = helper.getLevel();
		TestWorkSite site = new TestWorkSite(absSite, level.getBlockState(absSite));
		level.setBlockEntity(site);

		NpcWorker npc = owned(helper, "worker", "miner", 2, 2);
		check(helper, npc.getMainHandItem().is(Items.IRON_PICKAXE), "miner sub type spawns with an iron pickaxe");
		check(helper, npc.canWorkAt(IWorkSite.WorkType.MINING), "a miner can work at mining sites");
		ItemStack orders = new ItemStack(AWNPCItems.WORK_ORDER.get());
		WorkOrder order = WorkOrder.getWorkOrder(orders);
		check(helper, order.addWorkPosition(level, absSite), "work position is added");
		order.write(orders);
		npc.setItemStackToSlot(NpcBase.ORDER_SLOT, orders);
		helper.succeedWhen(() -> {
			require(npc.getDistanceSq(absSite) < 25, "the worker walks to the site, distance^2 " + npc.getDistanceSq(absSite) + state(npc));
			require(site.workDone > 0, "the worker added energy to the site");
		});
	}

	/* a courier moves the content of one chest to another */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 1200)
	public static void courierExecutesRoutingOrder(GameTestHelper helper) {
		floor(helper);
		ChestBlockEntity source = chest(helper, 2, 12);
		ChestBlockEntity target = chest(helper, 12, 12);
		source.setItem(0, new ItemStack(Items.COBBLESTONE, 32));

		NpcCourier npc = owned(helper, "courier", "", 7, 4);
		npc.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(AWCoreItems.BACKPACK.get()));
		check(helper, npc.backpackInventory != null, "a courier holding a backpack has a backpack inventory");

		ItemStack orders = new ItemStack(AWNPCItems.ROUTING_ORDER.get());
		RoutingOrder order = RoutingOrder.getRoutingOrder(orders);
		order.addRoutePoint(Direction.UP, source.getBlockPos());
		order.addRoutePoint(Direction.UP, target.getBlockPos());
		setRouteType(order, 0, RoutingOrder.RouteType.WITHDRAW_ALL_EXCEPT);
		setRouteType(order, 1, RoutingOrder.RouteType.DEPOSIT_ALL_EXCEPT);
		check(helper, order.getEntries().get(0).getRouteType() == RoutingOrder.RouteType.WITHDRAW_ALL_EXCEPT, "first point withdraws");
		check(helper, order.getEntries().get(1).getRouteType() == RoutingOrder.RouteType.DEPOSIT_ALL_EXCEPT, "second point deposits");
		order.write(orders);
		npc.setItemStackToSlot(NpcBase.ORDER_SLOT, orders);
		helper.succeedWhen(() -> require(target.countItem(Items.COBBLESTONE) == 32 && source.countItem(Items.COBBLESTONE) == 0,
				"the cobblestone arrives in the target chest, there: " + target.countItem(Items.COBBLESTONE)));
	}

	private static void setRouteType(RoutingOrder order, int index, RoutingOrder.RouteType type) {
		for (int i = 0; i < 20 && order.getEntries().get(index).getRouteType() != type; i++) {
			order.changeRouteType(index, false);
		}
	}

	/* a hungry npc with an upkeep order walks to the chest and eats */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 800)
	public static void hungryNpcWithdrawsUpkeep(GameTestHelper helper) {
		floor(helper);
		ChestBlockEntity larder = chest(helper, 12, 12);
		larder.setItem(0, new ItemStack(Items.BREAD, 16));

		NpcWorker npc = owned(helper, "worker", "miner", 2, 2);
		npc.setFoodRemaining(0);
		ItemStack upkeep = new ItemStack(AWNPCItems.UPKEEP_ORDER.get());
		UpkeepOrder order = UpkeepOrder.getUpkeepOrder(upkeep).orElse(null);
		check(helper, order != null, "upkeep order reads from its item");
		check(helper, order.addUpkeepPosition(helper.getLevel(), larder.getBlockPos()), "a chest is a valid upkeep position");
		order.write(upkeep);
		npc.setItemStackToSlot(NpcBase.UPKEEP_SLOT, upkeep);
		check(helper, npc.getUpkeepPoint().isPresent(), "the npc knows its upkeep point");
		helper.succeedWhen(() -> {
			require(npc.getFoodRemaining() > 0, "the npc has eaten, food " + npc.getFoodRemaining());
			require(larder.countItem(Items.BREAD) < 16, "bread was taken from the chest");
		});
	}

	/* a civilian npc flees from a hostile mob */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 400)
	public static void workerFleesFromZombie(GameTestHelper helper) {
		floor(helper);
		for (int x = 0; x < 16; x++) {
			for (int z = 0; z < 16; z++) {
				helper.setBlock(new BlockPos(x, 6, z), Blocks.STONE);
			}
		}
		NpcWorker npc = owned(helper, "worker", "miner", 5, 7);
		//an npc with a home flees towards it (1.12 NpcAIFleeHostiles), so the home is put away from the zombie
		npc.restrictTo(helper.absolutePos(new BlockPos(1, 2, 7)), 2);
		Zombie zombie = place(helper, EntityType.ZOMBIE.create(helper.getLevel()), 8, 7);
		zombie.setNoAi(true);
		double startDistance = npc.distanceToSqr(zombie);
		helper.succeedWhen(() -> {
			require((npc.getAITasks() & NpcAI.TASK_FLEE) != 0 || npc.distanceToSqr(zombie) > startDistance + 16, "the worker flees, tasks " + npc.getAITasks());
			require(npc.distanceToSqr(zombie) > startDistance, "the worker moved away from the zombie");
		});
	}

	/* a worker already at its home point runs from a zombie instead of standing with the flag up */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 400)
	public static void workerFleesEvenAtHome(GameTestHelper helper) {
		fleeArena(helper);
		NpcWorker npc = owned(helper, "worker", "miner", 7, 7); //home = where it stands
		Zombie zombie = place(helper, EntityType.ZOMBIE.create(helper.getLevel()), 9, 7);
		zombie.setNoAi(true);
		double start = npc.distanceToSqr(zombie);
		helper.succeedWhen(() -> require(npc.distanceToSqr(zombie) > start + 16, "the worker at its home runs away, distance^2 " + npc.distanceToSqr(zombie) + " from " + start + ", tasks " + npc.getAITasks()));
	}

	/* without any home it runs away too */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 400)
	public static void workerWithoutHomeFlees(GameTestHelper helper) {
		fleeArena(helper);
		NpcWorker npc = owned(helper, "worker", "miner", 7, 7);
		npc.clearRestriction();
		Zombie zombie = place(helper, EntityType.ZOMBIE.create(helper.getLevel()), 9, 7);
		zombie.setNoAi(true);
		double start = npc.distanceToSqr(zombie);
		helper.succeedWhen(() -> require(npc.distanceToSqr(zombie) > start + 16, "the worker without a home runs away, distance^2 " + npc.distanceToSqr(zombie)));
	}

	private static void fleeArena(GameTestHelper helper) {
		floor(helper);
		for (int x = 0; x < 16; x++) {
			for (int z = 0; z < 16; z++) {
				helper.setBlock(new BlockPos(x, 6, z), Blocks.STONE);
			}
		}
	}

	/*
	 * Four workers cross one 1-wide doorway from both sides (two each way) to reach worksites on the far
	 * side. All four must work their sites within the time limit. Numbers in the log ("UNJAM").
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 1600)
	public static void workersCrossOneDoorway(GameTestHelper helper) {
		floor(helper);
		for (int z = 0; z < 16; z++) {
			if (z != 8) {
				helper.setBlock(new BlockPos(8, 2, z), Blocks.STONE);
				helper.setBlock(new BlockPos(8, 3, z), Blocks.STONE);
			}
		}
		TestWorkSite east1 = assignSite(helper, 14, 6);
		TestWorkSite east2 = assignSite(helper, 14, 10);
		TestWorkSite west1 = assignSite(helper, 1, 6);
		TestWorkSite west2 = assignSite(helper, 1, 10);
		NpcWorker[] workers = {owned(helper, "worker", "miner", 5, 7), owned(helper, "worker", "miner", 5, 9), owned(helper, "worker", "miner", 11, 7), owned(helper, "worker", "miner", 11, 9)};
		TestWorkSite[] sites = {east1, east2, west1, west2};
		for (int i = 0; i < 4; i++) {
			check(helper, workers[i].assignWorksite(sites[i].getBlockPos(), sites[i]) == NpcWorker.AssignResult.ASSIGNED, "assigned " + i);
		}
		long start = helper.getTick();
		helper.succeedWhen(() -> {
			for (int i = 0; i < 4; i++) {
				require(sites[i].workDone > 0, "worker " + i + " has not reached its site through the doorway yet");
			}
			int unjams = 0;
			for (NpcWorker w : workers) {
				unjams += w.getUnjamState().unjams;
			}
			AncientWarfare.LOG.info("UNJAM four workers through one doorway: all working after {} ticks, {} step-asides", helper.getTick() - start, unjams);
		});
	}

	/* a worker standing at its site to work does not wander off */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 600)
	public static void workerAtSiteDoesNotUnjam(GameTestHelper helper) {
		floor(helper);
		TestWorkSite site = assignSite(helper, 8, 8);
		NpcWorker npc = owned(helper, "worker", "miner", 8, 6);
		npc.assignWorksite(site.getBlockPos(), site);
		helper.runAfterDelay(400, () -> {
			check(helper, site.workDone > 0, "the worker works" + state(npc));
			check(helper, npc.getDistanceSq(site.getBlockPos()) <= npc.getWorkRangeSq() && npc.getUnjamState().unjams == 0, "it stays at its site: distance^2 " + npc.getDistanceSq(site.getBlockPos()) + ", step-asides " + npc.getUnjamState().unjams);
			helper.succeed();
		});
	}

	/*
	 * (H1): a courier at home flees from a zombie to its town hall, out of the zombie's sight,
	 * and must stay there while the threat is still at its home, not go back and forth between home and hall. A wall
	 * hides the zombie from the hall (in a live world the hall was simply too far away to see it). Own batch: the
	 * town hall binds the NPCs it reaches.
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 1400, batch = "fleeToTownHall")
	public static void fleeToTownHallAndStay(GameTestHelper helper) {
		fleeArena(helper);
		for (int z = 0; z < 16; z++) {
			if (z != 14) { //the way through, far from the line between zombie and hall
				helper.setBlock(new BlockPos(9, 2, z), Blocks.STONE);
				helper.setBlock(new BlockPos(9, 3, z), Blocks.STONE);
				helper.setBlock(new BlockPos(9, 4, z), Blocks.STONE);
			}
		}
		helper.setBlock(new BlockPos(14, 2, 8), net.shadowmage.ancientwarfare.npc.init.AWNPCBlocks.TOWN_HALL.get());
		BlockPos hall = helper.absolutePos(new BlockPos(14, 2, 8));
		NpcCourier courier = owned(helper, "courier", "", 6, 8); //home = where it stands
		courier.handleTownHallBroadcast(hall);
		Zombie zombie = place(helper, EntityType.ZOMBIE.create(helper.getLevel()), 1, 8);
		zombie.setNoAi(true);
		long[] reached = {-1};
		int[] away = {0};
		helper.onEachTick(() -> {
			boolean atHall = courier.getDistanceSq(hall) <= 16;
			if (reached[0] < 0 && atHall) {
				reached[0] = helper.getTick();
			}
			if (reached[0] >= 0 && !atHall) {
				away[0]++;
			}
			if (reached[0] >= 0 && helper.getTick() - reached[0] >= 400) {
				AncientWarfare.LOG.info("FLEE_HALL reached the town hall after {} ticks, then {} of 400 ticks away from it", reached[0], away[0]);
				if (away[0] > 40) {
					helper.fail("the courier left its refuge at the town hall while the zombie was still at its home: " + away[0] + " of 400 ticks away, now " + courier.blockPosition());
				}
				helper.succeed();
			}
		});
	}

	/*
	 * While the courier holds the town hall it must keep looking. Same arena as
	 * fleeToTownHallAndStay; once it has held the hall for 60 ticks a second zombie appears 5 blocks from the hall, in
	 * sight. The courier must move away from it (before the fix it stood still until the refuge ran out, 600 ticks).
	 */
	/*
	 * a run-away spot the NPC cannot walk to (here: forced onto the arena's roof, 5 blocks up, as vanilla's random
	 * search did in the refuge GameTests) must not freeze it next to the threat; it picks another spot and runs.
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 400, batch = "fleeUnreachableSpot")
	public static void fleeDropsUnreachableSpot(GameTestHelper helper) {
		fleeArena(helper);
		NpcWorker npc = owned(helper, "worker", "miner", 7, 7); //home = where it stands
		Zombie zombie = place(helper, EntityType.ZOMBIE.create(helper.getLevel()), 9, 7);
		zombie.setNoAi(true);
		int[] forced = {0};
		net.shadowmage.ancientwarfare.npc.ai.NpcAIFleeHostiles.spotOverrideForTest = (who, threat) -> {
			if (who != npc || forced[0] >= 3) {
				return null;
			}
			forced[0]++;
			return Vec3.atBottomCenterOf(who.blockPosition().above(5)); //on top of the roof at y 6, straight above it
		};
		double start = npc.distanceTo(zombie);
		helper.onEachTick(() -> {
			if (npc.distanceTo(zombie) >= start + 4) {
				net.shadowmage.ancientwarfare.npc.ai.NpcAIFleeHostiles.spotOverrideForTest = null;
				helper.succeed();
			} else if (helper.getTick() > 300) {
				net.shadowmage.ancientwarfare.npc.ai.NpcAIFleeHostiles.spotOverrideForTest = null;
				helper.fail("the worker froze next to the zombie with an unreachable run-away spot: " + String.format("%.1f -> %.1f", start, npc.distanceTo(zombie)) + " blocks, unreachable spots handed out " + forced[0]);
			}
		});
	}

	/*
	 * a courier that ran from a zombie at its refuge (the town hall) waits
	 * where it ran to while the zombie stays there; it does not walk back into it (it used to loop: back to the hall,
	 * see the zombie, run off again). Checked over 300 ticks: never back within 6 blocks. Once the zombie is gone it
	 * leaves its waiting spot.
	 */
	/*
	 * A live refuge scene as a GameTest: four couriers, each with a home and its own town hall 20 blocks away; a still
	 * zombie next to each home sends them to their halls as a refuge. Once all are there, a zombie (iron helmet, so the
	 * noon sun does not burn it) appears 5 blocks from each hall. Measured over 60 seconds after it appears.
	 * still zombie: after its first escape (10 blocks), a courier never comes back within 8 blocks of it;
	 * The timeout (3600 ticks) leaves room for loading the scene's chunks and the walk to the halls (up to 600 ticks)
	 * before the 1200 measured ticks; with 20 copies at once (refugeRepeat) one copy ran out at 2400.
	 * attacking zombie: every courier gets 10 blocks away from its zombie at least once; survival is logged, not asked for.
	 * Both: no new path ends within 9 blocks of a zombie in sight (within 20 blocks) and nearer to it than the courier is
	 * (FLEE_LIVE in the log).
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 3600, batch = "fleeLiveStill")
	public static void fleeLiveStillZombieAtHall(GameTestHelper helper) {
		fleeLive(helper, false);
	}

	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 3600, batch = "fleeLiveAttack")
	public static void fleeLiveAttackingZombieAtHall(GameTestHelper helper) {
		fleeLive(helper, true);
	}

	private static String fleeUpdateAgo(NpcBase npc, long now) {
		for (net.minecraft.world.entity.ai.goal.WrappedGoal g : npc.goalSelector.getAvailableGoals()) {
			if (g.getGoal() instanceof net.shadowmage.ancientwarfare.npc.ai.NpcAIFleeHostiles flee) {
				return String.valueOf(now - flee.lastUpdateTime);
			}
		}
		return "-";
	}

	private static final java.util.concurrent.atomic.AtomicInteger LIVE_SCENES = new java.util.concurrent.atomic.AtomicInteger();
	private static BlockPos liveSceneBase;

	private static void fleeLive(GameTestHelper helper, boolean attacking) {
		int lanes = 4;
		int spacing = 24; //lanes far enough apart that a courier does not see the next lane's zombies
		//the scene is larger than the test structure and lies outside it (the structure is walled in with barriers).
		//All scenes share one area 2000 blocks behind the first one's test, each in a strip of its own, so neither
		//other tests nor copies running at the same time (about 20 blocks apart, scenes 44 wide) are touched. Its chunks
		//are force-loaded (entities in chunks that are not entity-ticking stand still, and an entity added to a chunk
		//that is not loaded yet is lost) and released at the end.
		ServerLevel level = helper.getLevel();
		BlockPos origin = helper.absolutePos(BlockPos.ZERO);
		BlockPos base;
		int strip;
		synchronized (LIVE_SCENES) {
			if (liveSceneBase == null) {
				liveSceneBase = origin.offset(0, 0, -2000);
			}
			base = liveSceneBase;
			strip = LIVE_SCENES.getAndIncrement();
		}
		int x0 = base.getX() - origin.getX();
		//strips 300 apart and a 48-block margin of force-loaded chunks around the platform: a forced chunk ticks its
		//entities only inside itself, and couriers that ran off the platform out of the forced area froze there (no entity
		//tick at all) while a zombie still inside reached and killed them. With strips 150 apart one copy's release also
		//unforced chunks another copy still used
		int z0 = base.getZ() - origin.getZ() - 300 * strip;
		//the forced area reaches two whole chunks past the barrier ring on every side: a chunk ticks its entities only when
		//the chunks up to two away are complete, and past the forced area those are generated in the background, which
		//can take hundreds of ticks on a GameTest server. With an 8-block margin the ring's outermost chunks depended on
		//that (a courier that ran to the east wall stood in a chunk that did not tick yet, 1 battery in 24)
		BlockPos lo = helper.absolutePos(new BlockPos(x0 - 44 - 40, 0, z0 - 46 - 40));
		BlockPos hi = helper.absolutePos(new BlockPos(x0 + 80 + 40, 0, z0 + lanes * spacing + 44 + 40));
		for (int cx = Math.min(lo.getX(), hi.getX()) >> 4; cx <= Math.max(lo.getX(), hi.getX()) >> 4; cx++) {
			for (int cz = Math.min(lo.getZ(), hi.getZ()) >> 4; cz <= Math.max(lo.getZ(), hi.getZ()) >> 4; cz++) {
				level.setChunkForced(cx, cz, true);
			}
		}
		//the chunks are loaded here, at once (the server thread waits for their generation): the GameTest server runs its
		//ticks as fast as it can, so waiting for the generation threads in ticks used up the whole timeout when they were
		//slow (with Epic Fight, 1 run in 2: "did not succeed or fail within 3600 ticks" before the scene was built)
		for (int cx = Math.min(lo.getX(), hi.getX()) >> 4; cx <= Math.max(lo.getX(), hi.getX()) >> 4; cx++) {
			for (int cz = Math.min(lo.getZ(), hi.getZ()) >> 4; cz <= Math.max(lo.getZ(), hi.getZ()) >> 4; cz++) {
				level.getChunk(cx, cz);
			}
		}
		Runnable release = () -> {
			for (int cx = Math.min(lo.getX(), hi.getX()) >> 4; cx <= Math.max(lo.getX(), hi.getX()) >> 4; cx++) {
				for (int cz = Math.min(lo.getZ(), hi.getZ()) >> 4; cz <= Math.max(lo.getZ(), hi.getZ()) >> 4; cz++) {
					level.setChunkForced(cx, cz, false);
				}
			}
		};
		NpcCourier[] couriers = new NpcCourier[lanes];
		BlockPos[] halls = new BlockPos[lanes];
		Zombie[] threats = new Zombie[lanes];
		Zombie[] homeZombies = new Zombie[lanes];
		double[] closest = new double[lanes];
		boolean[] escaped = new boolean[lanes];
		net.minecraft.world.level.pathfinder.Path[] lastPath = new net.minecraft.world.level.pathfinder.Path[lanes];
		StringBuilder towards = new StringBuilder();
		int[] towardsCount = {0};
		boolean[] built = {false};
		long[] builtAt = {-1};
		Runnable build = () -> {
			for (int x = x0 - 2; x < x0 + 38; x++) {
				for (int z = z0 - 4; z < z0 + lanes * spacing + 2; z++) {
					helper.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
				}
			}
			//a barrier ring 40 blocks out, inside the force-loaded area: chased couriers ran on until they left the
			//loaded chunks and stopped ticking there
			for (int x = x0 - 44; x <= x0 + 80; x++) {
				for (int y = 0; y <= 3; y++) {
					helper.setBlock(new BlockPos(x, y, z0 - 46), Blocks.BARRIER);
					helper.setBlock(new BlockPos(x, y, z0 + lanes * spacing + 44), Blocks.BARRIER);
				}
			}
			for (int z = z0 - 46; z <= z0 + lanes * spacing + 44; z++) {
				for (int y = 0; y <= 3; y++) {
					helper.setBlock(new BlockPos(x0 - 44, y, z), Blocks.BARRIER);
					helper.setBlock(new BlockPos(x0 + 80, y, z), Blocks.BARRIER);
				}
			}
			for (int i = 0; i < lanes; i++) {
				int z = z0 + 4 + i * spacing;
				helper.setBlock(new BlockPos(x0 + 26, 2, z), net.shadowmage.ancientwarfare.npc.init.AWNPCBlocks.TOWN_HALL.get());
				halls[i] = helper.absolutePos(new BlockPos(x0 + 26, 2, z));
				couriers[i] = owned(helper, "courier", "", x0 + 6, z); //home 20 blocks from the hall
				couriers[i].handleTownHallBroadcast(halls[i]);
				Zombie atHome = place(helper, EntityType.ZOMBIE.create(helper.getLevel()), x0 + 3, z);
				atHome.setNoAi(true);
				homeZombies[i] = atHome;
				atHome.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
				closest[i] = Double.MAX_VALUE;
			}
		};
		long[] spawned = {-1};
		if (Boolean.getBoolean("aw.gametest.fleeTrace" + (attacking ? "Attack" : ""))) {
			net.shadowmage.ancientwarfare.npc.ai.NpcAIFleeHostiles.addTrace(line -> AncientWarfare.LOG.info("LIVE_TRACE {}", line));
		}
		helper.onEachTick(() -> {
			if (!built[0]) {
				//the whole walled area (barrier ring included) must be entity-ticking before anything is built: every chunk
				//the ring touches (steps of 8 blocks from one corner missed the last chunk column when the far wall stood in
				//the first blocks of a chunk)
				BlockPos ringA = helper.absolutePos(new BlockPos(x0 - 44, 2, z0 - 46));
				BlockPos ringB = helper.absolutePos(new BlockPos(x0 + 80, 2, z0 + lanes * spacing + 44));
				for (int cx = Math.min(ringA.getX(), ringB.getX()) >> 4; cx <= Math.max(ringA.getX(), ringB.getX()) >> 4; cx++) {
					for (int cz = Math.min(ringA.getZ(), ringB.getZ()) >> 4; cz <= Math.max(ringA.getZ(), ringB.getZ()) >> 4; cz++) {
						if (!level.isPositionEntityTicking(new net.minecraft.world.level.ChunkPos(cx, cz).getWorldPosition())) {
							return; //the forced chunks are still loading
						}
					}
				}
				build.run();
				built[0] = true;
				builtAt[0] = helper.getTick();
				return;
			}
			if (spawned[0] < 0) {
				boolean all = true;
				for (int i = 0; i < lanes; i++) {
					all &= couriers[i].getDistanceSq(halls[i]) <= 36;
				}
				if (all) {
					for (int i = 0; i < lanes; i++) {
						Zombie zombie = EntityType.ZOMBIE.create(helper.getLevel());
						zombie.moveTo(halls[i].getX() + 5.5D, halls[i].getY(), halls[i].getZ() + 0.5D, 0, 0); //5 blocks from the hall, on its far side
						zombie.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
						zombie.setNoAi(!attacking);
						helper.getLevel().addFreshEntity(zombie);
						threats[i] = zombie;
					}
					spawned[0] = helper.getTick();
					for (int i = 0; i < lanes; i++) {
						lastPath[i] = couriers[i].getNavigation().getPath(); //chosen before the zombies came
					}
				} else if (helper.getTick() - builtAt[0] > 600) {
					StringBuilder where = new StringBuilder();
					for (int i = 0; i < lanes; i++) {
						where.append(String.format(" C%d %.1f from its hall, %.1f from home, target %s, tasks %d, home zombie %s %.1f away, entity ticking %s, zombie added %s", i, Math.sqrt(couriers[i].getDistanceSq(halls[i])), Math.sqrt(couriers[i].getDistanceSqFromHome()),
								couriers[i].getTarget() == null ? "none" : couriers[i].getTarget().getType().toShortString(), couriers[i].getAITasks(),
								homeZombies[i].isAlive() ? "alive" : "dead", couriers[i].distanceTo(homeZombies[i]), level.isPositionEntityTicking(couriers[i].blockPosition()), level.getEntity(homeZombies[i].getId()) != null));
					}
					{ release.run(); helper.fail("not all couriers reached their town halls:" + where); }
				}
				return;
			}
			if (Boolean.getBoolean("aw.gametest.fleeTrace" + (attacking ? "Attack" : "")) && (helper.getTick() - spawned[0]) % 5 == 0) {
				//a probe for the trace: where each courier is, its health, what last hurt it and how many ticks ago its
				//goals were last run (a mod can skip the AI step of a stunned mob)
				for (int i = 0; i < lanes; i++) {
					NpcCourier c = couriers[i];
					double other = Double.MAX_VALUE;
					for (int j = 0; j < lanes; j++) {
						if (j != i && threats[j].isAlive()) {
							other = Math.min(other, c.distanceTo(threats[j]));
						}
					}
					AncientWarfare.LOG.info("LIVE_PROBE t{} npc {} C{} at {} moving {} alive {} health {} own zombie {} (speed {}) other zombie {} entity tick {} ago, ai step {} ago, flee update {} ago, hurt by {} {} ticks ago",
							helper.getTick() - spawned[0], c.getId(), i, c.blockPosition().toShortString(), String.format("%.2f", c.getDeltaMovement().horizontalDistance()), c.isAlive(), String.format("%.1f", c.getHealth()), String.format("%.1f", c.distanceTo(threats[i])), String.format("%.2f", threats[i].getDeltaMovement().horizontalDistance()),
							String.format("%.1f", other), level.getGameTime() - c.lastTickTime, level.getGameTime() - c.lastAiStepTime, fleeUpdateAgo(c, level.getGameTime()), c.getLastHurtByMob() == null ? "-" : "#" + c.getLastHurtByMob().getId(),
							c.tickCount - c.getLastHurtByMobTimestamp());
					StringBuilder goals = new StringBuilder();
					c.goalSelector.getAvailableGoals().forEach(g -> {
						if (g.isRunning()) {
							goals.append(' ').append(g.getPriority()).append(':').append(g.getGoal().getClass().getSimpleName());
						}
					});
					c.targetSelector.getAvailableGoals().forEach(g -> {
						if (g.isRunning()) {
							goals.append(" target ").append(g.getPriority()).append(':').append(g.getGoal().getClass().getSimpleName());
						}
					});
					AncientWarfare.LOG.info("LIVE_PROBE t{} npc {} running goals:{}; goals {}, target {}", helper.getTick() - spawned[0], c.getId(), goals,
							c.goalSelector.getAvailableGoals().size(), c.getTarget() == null ? "none" : "#" + c.getTarget().getId());
				}
			}
			for (int i = 0; i < lanes; i++) {
				if (!couriers[i].isAlive()) {
					continue;
				}
				if (!level.isPositionEntityTicking(couriers[i].blockPosition())) {
					{ release.run(); helper.fail("scene: courier C" + i + " left the force-loaded area (it stops ticking there), at " + couriers[i].blockPosition().toShortString()); }
				}
				double d = couriers[i].distanceTo(threats[i]);
				if (d >= 10) {
					escaped[i] = true;
				}
				//a new path must not lead towards a zombie: its end within 9 blocks of a zombie and nearer to it than
				//the courier is now
				net.minecraft.world.level.pathfinder.Path path = couriers[i].getNavigation().getPath();
				if (path != null && path != lastPath[i]) {
					lastPath[i] = path;
					BlockPos end = path.getTarget();
					for (Zombie z : threats) {
						double toEnd = Math.sqrt(z.distanceToSqr(end.getX() + 0.5D, end.getY(), end.getZ() + 0.5D));
						//only a zombie the courier can know of: in sight now and within 20 blocks (it looks every 5 ticks up
						//to 24 blocks). A spot is chosen at least 10 blocks from every known threat; 1 block is allowed for
						//a zombie that moved between the pick and this check
						if (z.isAlive() && couriers[i].distanceTo(z) < 20 && couriers[i].hasLineOfSight(z) && toEnd < 9 && toEnd < couriers[i].distanceTo(z) - 0.5D) {
							towardsCount[0]++;
							if (towardsCount[0] <= 5) {
								towards.append(String.format(" C%d t%d path to %s, %.1f from zombie #%d (courier %.1f)", i, helper.getTick() - spawned[0], end.toShortString(), toEnd, z.getId(), couriers[i].distanceTo(z)));
							}
						}
					}
				}
				if (escaped[i]) {
					closest[i] = Math.min(closest[i], d);
				}
			}
			if (helper.getTick() - spawned[0] >= 1200) {
				int alive = 0;
				StringBuilder report = new StringBuilder();
				for (int i = 0; i < lanes; i++) {
					alive += couriers[i].isAlive() ? 1 : 0;
					report.append(String.format(" C%d %s closest %.1f", i, couriers[i].isAlive() ? "alive" : "dead", closest[i] == Double.MAX_VALUE ? -1 : closest[i]));
				}
				AncientWarfare.LOG.info("FLEE_LIVE {}: {}/{} alive; paths towards a zombie {};{}", attacking ? "attacking" : "still", alive, lanes, towardsCount[0], report);
				if (towardsCount[0] > 0) {
					{ release.run(); helper.fail((attacking ? "attacking" : "still") + " zombie at the halls: " + towardsCount[0] + " paths led towards a zombie:" + towards + ";" + report); }
				}
				if (attacking) {
					//survival is not asked for (a monster that chases them can catch them); every
					//courier must have got away from its zombie at least once
					for (int i = 0; i < lanes; i++) {
						if (!escaped[i]) {
							{ release.run(); helper.fail("attacking zombie at the halls: a courier never got 10 blocks away from its zombie;" + report); }
						}
					}
				} else {
					for (int i = 0; i < lanes; i++) {
						if (!escaped[i] || closest[i] < 8) {
							{ release.run(); helper.fail("still zombie at the halls: a courier came back within 8 blocks after its escape (or never escaped);" + report); }
						}
					}
				}
				release.run();
				helper.succeed();
			}
		});
	}

	/*
	 * Cost check, counted rather than timed: 16 couriers without home or town hall in a closed 16x16 pen, chased for 600
	 * ticks by 4 zombies that cannot hurt them (weakness). Counted per courier: the path searches the flee goal started
	 * and all its path searches. Budget: FLEE_PATH_BUDGET flee path searches per courier per 100 ticks on average. The
	 * close chase of 52e51ca (a new straight-away spot every 10 ticks, up to 15 path searches each) went far over it;
	 * now a run-away spot is picked at most every 40 ticks with one or two path searches. Numbers in the log
	 * (FLEE_COST).
	 */
	static final double FLEE_PATH_BUDGET = 6;

	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 900, batch = "fleeCost")
	public static void fleeChaseCostIsBounded(GameTestHelper helper) {
		floor(helper);
		int couriers = 16;
		NpcCourier[] npcs = new NpcCourier[couriers];
		for (int i = 0; i < couriers; i++) {
			npcs[i] = owned(helper, "courier", "", 2 + (i % 4) * 4, 2 + (i / 4) * 4);
		}
		for (int i = 0; i < 4; i++) {
			Zombie zombie = place(helper, EntityType.ZOMBIE.create(helper.getLevel()), 1 + i * 4, 14);
			zombie.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.WEAKNESS, 20000, 10));
			zombie.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
		}
		int[] fleeStart = new int[couriers];
		int[] allStart = new int[couriers];
		long[] start = {-1};
		helper.onEachTick(() -> {
			if (start[0] < 0) {
				start[0] = helper.getTick();
				for (int i = 0; i < couriers; i++) {
					net.shadowmage.ancientwarfare.npc.ai.NpcNavigator nav = (net.shadowmage.ancientwarfare.npc.ai.NpcNavigator) npcs[i].getNavigation();
					fleeStart[i] = nav.fleePathsCalculated;
					allStart[i] = nav.pathsCalculated;
				}
				return;
			}
			if (helper.getTick() - start[0] < 600) {
				return;
			}
			int flee = 0;
			int all = 0;
			int fleeing = 0;
			for (int i = 0; i < couriers; i++) {
				net.shadowmage.ancientwarfare.npc.ai.NpcNavigator nav = (net.shadowmage.ancientwarfare.npc.ai.NpcNavigator) npcs[i].getNavigation();
				flee += nav.fleePathsCalculated - fleeStart[i];
				all += nav.pathsCalculated - allStart[i];
				fleeing += nav.fleePathsCalculated > fleeStart[i] ? 1 : 0;
			}
			double perHundred = flee / (double) couriers / 6D;
			AncientWarfare.LOG.info("FLEE_COST {} couriers, 600 ticks: flee path searches {} ({} per courier per 100 ticks, budget {}), all path searches {} ({} per courier per 100 ticks), couriers that fled {}",
					couriers, flee, String.format("%.1f", perHundred), FLEE_PATH_BUDGET, all, String.format("%.1f", all / (double) couriers / 6D), fleeing);
			if (fleeing < couriers / 2) {
				helper.fail("only " + fleeing + " of " + couriers + " couriers fled: the scene does not test the chase");
			} else if (perHundred > FLEE_PATH_BUDGET) {
				helper.fail(String.format("fleeing costs %.1f path searches per courier per 100 ticks, budget %.1f", perHundred, FLEE_PATH_BUDGET));
			} else {
				helper.succeed();
			}
		});
	}

	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 1800, batch = "fleeRefugeWait")
	public static void fleeWaitsAwayWhileThreatAtRefuge(GameTestHelper helper) {
		fleeArena(helper); //no inner wall: open ground beyond the arena's east side, so the courier can run its 16 blocks
		helper.setBlock(new BlockPos(14, 2, 8), net.shadowmage.ancientwarfare.npc.init.AWNPCBlocks.TOWN_HALL.get());
		BlockPos hall = helper.absolutePos(new BlockPos(14, 2, 8));
		NpcCourier courier = owned(helper, "courier", "", 6, 8);
		courier.handleTownHallBroadcast(hall);
		Zombie zombie = place(helper, EntityType.ZOMBIE.create(helper.getLevel()), 1, 8);
		zombie.setNoAi(true);
		boolean[] released = {false};
		java.util.function.Consumer<String> listener = net.shadowmage.ancientwarfare.npc.ai.NpcAIFleeHostiles.addTrace(line -> {
			AncientWarfare.LOG.info("FLEE36 {} pos {}", line, courier.blockPosition().toShortString());
			//part two: it no longer waits (back to the hall, or the refuge ended and the flee goal let go)
			if (line.startsWith("npc " + courier.getId() + " ") && (line.contains("return to the town hall") || line.contains("hold the town hall")
					|| line.contains("refuge ended") || line.contains("flee goal stopped"))) {
				released[0] = true;
			}
		});
		long[] reached = {-1};
		long[] ranAt = {-1};
		long[] removedAt = {-1};
		double[] closest = {Double.MAX_VALUE};
		double[] waitDist = {0};
		Zombie[] second = {null};
		helper.onEachTick(() -> {
			if (reached[0] < 0 && courier.getDistanceSq(hall) <= 16) {
				reached[0] = helper.getTick();
			}
			if (reached[0] >= 0 && second[0] == null && helper.getTick() - reached[0] >= 60) {
				//4 blocks north of the courier at the hall, on open floor in plain sight (a zombie behind the hall block is
				//out of sight, and an unseen threat rightly does not drive it out of its refuge)
				second[0] = EntityType.ZOMBIE.create(helper.getLevel());
				second[0].moveTo(courier.getX(), courier.getY(), courier.getZ() - 4, 0, 0);
				helper.getLevel().addFreshEntity(second[0]);
				second[0].setNoAi(true);
				zombie.discard(); //the first one only had to drive the courier to the hall; with both it is cornered between them
			}
			if (second[0] == null) {
				return;
			}
			double d = courier.distanceTo(second[0]);
			if (ranAt[0] < 0) {
				if (d >= 7) {
					ranAt[0] = helper.getTick(); //it ran off from the zombie 4 blocks away at the hall
				} else if (helper.getTick() - reached[0] > 700) {
					failFlee36(helper, listener, "courier #" + courier.getId() + " did not run from the zombie at its refuge, distance " + String.format("%.1f", d) + ", sight " + courier.hasLineOfSight(second[0]) + ", target " + (courier.getTarget() == null ? "none" : "#" + courier.getTarget().getId()) + ", zombie #" + second[0].getId());
				}
				return;
			}
			if (removedAt[0] < 0) {
				closest[0] = Math.min(closest[0], d);
				if (closest[0] < 6) {
					failFlee36(helper, listener, "the courier walked back towards the zombie at its refuge: " + String.format("%.1f", closest[0]) + " blocks, " + (helper.getTick() - ranAt[0]) + " ticks after it ran");
				}
				if (helper.getTick() - ranAt[0] >= 300) {
					second[0].discard(); //part two: the threat leaves; the courier stops waiting there
					zombie.discard();
					removedAt[0] = helper.getTick();
					waitDist[0] = Math.sqrt(courier.getDistanceSq(hall));
					released[0] = false;
				}
				return;
			}
			double toHall = Math.sqrt(courier.getDistanceSq(hall));
			if (released[0] || toHall <= Math.max(5, waitDist[0] - 4)) {
				net.shadowmage.ancientwarfare.npc.ai.NpcAIFleeHostiles.removeTrace(listener);
				helper.succeed(); //at the hall, or it left its waiting spot towards the hall
			} else if (helper.getTick() - removedAt[0] > 600) {
 				failFlee36(helper, listener, "with the zombie gone the courier still waited: " + String.format("%.1f", toHall) + " blocks from the hall (was " + String.format("%.1f", waitDist[0]) + ")");
			}
		});
	}

	private static void failFlee36(GameTestHelper helper, java.util.function.Consumer<String> listener, String message) {
		net.shadowmage.ancientwarfare.npc.ai.NpcAIFleeHostiles.removeTrace(listener);
		helper.fail(message);
	}

	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 1800, batch = "fleeRefugeRescan")
	public static void fleeRefugeSeesNewThreat(GameTestHelper helper) {
		fleeArena(helper);
		for (int z = 0; z < 16; z++) {
			if (z != 14) {
				helper.setBlock(new BlockPos(9, 2, z), Blocks.STONE);
				helper.setBlock(new BlockPos(9, 3, z), Blocks.STONE);
				helper.setBlock(new BlockPos(9, 4, z), Blocks.STONE);
			}
		}
		helper.setBlock(new BlockPos(14, 2, 8), net.shadowmage.ancientwarfare.npc.init.AWNPCBlocks.TOWN_HALL.get());
		BlockPos hall = helper.absolutePos(new BlockPos(14, 2, 8));
		NpcCourier courier = owned(helper, "courier", "", 6, 8);
		courier.handleTownHallBroadcast(hall);
		Zombie zombie = place(helper, EntityType.ZOMBIE.create(helper.getLevel()), 1, 8);
		zombie.setNoAi(true);
		boolean[] ended = {false};
		java.util.function.Consumer<String> listener = net.shadowmage.ancientwarfare.npc.ai.NpcAIFleeHostiles.addTrace(line -> {
			AncientWarfare.LOG.info("FLEE_TRACE {}", line);
			if (line.contains("refuge ended") || line.contains("flee goal stopped")) {
				ended[0] = true;
			}
		});
		long[] reached = {-1};
		long[] spawned = {-1};
		long[] reacted = {-1};
		Zombie[] second = {null};
		double[] startDist = {0};
		Runnable done = () -> net.shadowmage.ancientwarfare.npc.ai.NpcAIFleeHostiles.removeTrace(listener);
		helper.onEachTick(() -> {
			if (reached[0] < 0 && courier.getDistanceSq(hall) <= 16) {
				reached[0] = helper.getTick();
			}
			if (reached[0] >= 0 && second[0] == null && helper.getTick() - reached[0] >= 60) {
				second[0] = place(helper, EntityType.ZOMBIE.create(helper.getLevel()), 14, 3);
				second[0].setNoAi(true);
				spawned[0] = helper.getTick();
				startDist[0] = courier.distanceTo(second[0]);
				AncientWarfare.LOG.info("FLEE_TRACE second zombie #{} placed {} blocks from the courier", second[0].getId(), String.format("%.1f", startDist[0]));
			}
			if (second[0] != null && reacted[0] < 0) {
				double d = courier.distanceTo(second[0]);
				//2 blocks: the run-away spot is picked at least 10 blocks from the threat and counts as reached within 1.5
				//blocks, so from 7.5 blocks the courier can end up at about 9.8 (it failed the 3 blocks asked before once in
				//about 80 runs)
				if (d >= startDist[0] + 2) {
					reacted[0] = helper.getTick();
					AncientWarfare.LOG.info("FLEE_RESCAN moved away from the new zombie {} ticks after it appeared ({} -> {} blocks)", reacted[0] - spawned[0], String.format("%.1f", startDist[0]), String.format("%.1f", d));
					//part two: with both threats gone the refuge must run out and the goal end
					second[0].discard();
					zombie.discard();
					ended[0] = false;
				} else if (helper.getTick() - spawned[0] >= 200) {
					done.run();
					helper.fail("courier #" + courier.getId() + " did not react to a zombie 5 blocks from its refuge: " + String.format("%.1f", startDist[0]) + " -> " + String.format("%.1f", d) + " blocks after 200 ticks, flee flag " + ((courier.getAITasks() & NpcAI.TASK_FLEE) != 0) + " (see FLEE_TRACE lines)");
				}
			}
			if (reacted[0] >= 0) {
				if (ended[0]) {
					AncientWarfare.LOG.info("FLEE_RESCAN the refuge ended {} ticks after the threats were removed", helper.getTick() - reacted[0]);
					done.run();
					helper.succeed();
				} else if (helper.getTick() - reacted[0] >= net.shadowmage.ancientwarfare.npc.ai.NpcAIFleeHostiles.REFUGE_TICKS_PUBLIC + 100) {
					done.run();
					helper.fail("the refuge did not end within " + (net.shadowmage.ancientwarfare.npc.ai.NpcAIFleeHostiles.REFUGE_TICKS_PUBLIC + 100) + " ticks after the threats were removed");
				}
			}
		});
	}

	/* the time of day is a property of the whole test level: the night test runs in its own batch */
	@net.minecraft.gametest.framework.BeforeBatch(batch = "npcNight")
	public static void beforeNight(ServerLevel level) {
		level.setDayTime(18000);
	}

	@net.minecraft.gametest.framework.AfterBatch(batch = "npcNight")
	public static void afterNight(ServerLevel level) {
		level.setDayTime(6000);
	}

	/* an npc outside its home range walks back home at night */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 800, batch = "npcNight")
	public static void npcReturnsHomeAtNight(GameTestHelper helper) {
		floor(helper);
		NpcWorker npc = owned(helper, "worker", "miner", 13, 13);
		BlockPos home = helper.absolutePos(new BlockPos(3, 2, 3));
		npc.restrictTo(home, 3);

		helper.succeedWhen(() -> require(npc.getDistanceSq(home) <= 16, "the npc walks home, distance^2 " + npc.getDistanceSq(home)));
	}

	/*
	 * Workers keep working in rain under cover. Rain is a property of the whole test level,
	 * so these tests run in their own batch with rain on and turn it off again afterwards.
	 */
	@net.minecraft.gametest.framework.BeforeBatch(batch = "npcRain")
	public static void beforeRain(ServerLevel level) {
		level.setDayTime(6000); //day: the night batches' time must not leak in (workers go home at night too)
		level.setWeatherParameters(0, 120000, true, false);
		level.setRainLevel(1F);
	}

	@net.minecraft.gametest.framework.AfterBatch(batch = "npcRain")
	public static void afterRain(ServerLevel level) {
		level.setWeatherParameters(120000, 0, false, false);
		level.setRainLevel(0F);
	}

	private static TestWorkSite rainSite(GameTestHelper helper, BlockPos sitePos, boolean bounded) {
		helper.setBlock(sitePos, Blocks.BARREL);
		BlockPos absSite = helper.absolutePos(sitePos);
		ServerLevel level = helper.getLevel();
		TestWorkSite site = bounded ? new TestBoundedWorkSite(absSite, level.getBlockState(absSite)) : new TestWorkSite(absSite, level.getBlockState(absSite));
		level.setBlockEntity(site);
		return site;
	}

	private static NpcWorker rainWorker(GameTestHelper helper, BlockPos absSite, int x, int z) {
		NpcWorker npc = owned(helper, "worker", "miner", x, z);
		ItemStack orders = new ItemStack(AWNPCItems.WORK_ORDER.get());
		WorkOrder order = WorkOrder.getWorkOrder(orders);
		check(helper, order.addWorkPosition(helper.getLevel(), absSite), "work position is added");
		order.write(orders);
		npc.setItemStackToSlot(NpcBase.ORDER_SLOT, orders);
		return npc;
	}

	private static void roof(GameTestHelper helper, int x0, int x1, int z0, int z1) {
		for (int x = x0; x <= x1; x++) {
			for (int z = z0; z <= z1; z++) {
				helper.setBlock(new BlockPos(x, 4, z), Blocks.OAK_PLANKS);
			}
		}
	}

	/*
	 * The GameTest framework encases every test area in barriers, with a barrier ceiling at the top of the area
	 * (StructureUtils.encaseStructure), and rain does not fall through barriers. The rain tests take their own ceiling
	 * away; the framework clears the barriers of the area when the test ends anyway.
	 */
	private static void openSky(GameTestHelper helper) {
		net.minecraft.world.phys.AABB box = helper.getBounds();
		ServerLevel level = helper.getLevel();
		for (int x = (int) Math.floor(box.minX) - 1; x <= (int) Math.ceil(box.maxX); x++) {
			for (int z = (int) Math.floor(box.minZ) - 1; z <= (int) Math.ceil(box.maxZ); z++) {
				for (int y = (int) Math.floor(box.minY) + 3; y <= (int) Math.ceil(box.maxY) + 1; y++) {
					BlockPos p = new BlockPos(x, y, z);
					if (level.getBlockState(p).is(Blocks.BARRIER)) {
						level.setBlockAndUpdate(p, Blocks.AIR.defaultBlockState());
					}
				}
			}
		}
	}

	/* rain tests wait until it rains on the open floor (sky light settles a few ticks after the ceiling is gone) */
	private static void requireRainOnOpenFloor(GameTestHelper helper, BlockPos open) {
		ServerLevel level = helper.getLevel();
		BlockPos abs = helper.absolutePos(open);
		require(level.isRainingAt(abs), "rain on the open floor at " + abs + ": raining " + level.isRaining() + ", sky light " + level.getBrightness(net.minecraft.world.level.LightLayer.SKY, abs) + ", heightmap y " + level.getHeightmapPos(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, abs).getY() + ", biome " + level.getBiome(abs).unwrapKey().map(Object::toString).orElse("?"));
	}

	/* a worker under a roof keeps working in rain */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 600, batch = "npcRain")
	public static void rainRoofedWorkerKeepsWorking(GameTestHelper helper) {
		floor(helper);
		openSky(helper);
		roof(helper, 4, 12, 4, 12);
		TestWorkSite site = rainSite(helper, new BlockPos(8, 2, 8), false);
		ServerLevel level = helper.getLevel();
		NpcWorker[] npc = new NpcWorker[1];
		helper.startSequence()
				.thenWaitUntil(() -> requireRainOnOpenFloor(helper, new BlockPos(1, 2, 1)))
				.thenExecute(() -> npc[0] = rainWorker(helper, site.getBlockPos(), 8, 6))
				.thenExecuteAfter(200, () -> {
					check(helper, !level.isRainingAt(npc[0].blockPosition()), "no rain under the roof");
					check(helper, !npc[0].isWaitingOutRain() && !npc[0].shouldBeAtHome(), "the roofed worker is not sent home");
					check(helper, site.workDone > 0, "the roofed worker works in rain, work " + site.workDone);
				})
				.thenSucceed();
	}

	/* a worker in the open stops and waits at home, as in 1.0 (after RAIN_HOLD_TICKS of rain) */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 600, batch = "npcRain")
	public static void rainUnroofedWorkerStops(GameTestHelper helper) {
		floor(helper);
		openSky(helper);
		TestWorkSite site = rainSite(helper, new BlockPos(8, 2, 8), false);
		ServerLevel level = helper.getLevel();
		NpcWorker[] npc = new NpcWorker[1];
		double[] work = new double[1];
		helper.startSequence()
				.thenWaitUntil(() -> requireRainOnOpenFloor(helper, new BlockPos(1, 2, 1)))
				.thenExecute(() -> npc[0] = rainWorker(helper, site.getBlockPos(), 8, 6))
				.thenWaitUntil(() -> require(npc[0].isWaitingOutRain() && npc[0].shouldBeAtHome(), "the worker in the rain waits at home"))
				.thenExecute(() -> {
					check(helper, level.isRainingAt(npc[0].blockPosition()), "it rains where the worker stands");
					check(helper, npc[0].getWorkAI().getShelterSpot() == null, "no covered spot near this site");
					work[0] = site.workDone;
				})
				.thenExecuteAfter(100, () -> check(helper, site.workDone == work[0], "no work while waiting out the rain: " + work[0] + " -> " + site.workDone))
				.thenSucceed();
	}

	/*
	 * A covered spot within reach of the site, not on the side facing the work area. The site's
	 * work area lies east (x 11-15); there are roofs on both sides of the site, so the west one must be taken.
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 800, batch = "npcRain")
	public static void rainWorkerUsesShelterBehindSite(GameTestHelper helper) {
		floor(helper);
		openSky(helper);
		roof(helper, 6, 7, 7, 9); //west of the site: behind it
		roof(helper, 9, 10, 7, 9); //east of the site: the side facing the work area
		TestBoundedWorkSite site = (TestBoundedWorkSite) rainSite(helper, new BlockPos(8, 2, 8), true);
		site.setBounds(helper.absolutePos(new BlockPos(11, 1, 5)), helper.absolutePos(new BlockPos(15, 1, 11)));
		ServerLevel level = helper.getLevel();
		BlockPos absSite = site.getBlockPos();
		NpcWorker[] npc = new NpcWorker[1];
		helper.startSequence()
				.thenWaitUntil(() -> requireRainOnOpenFloor(helper, new BlockPos(8, 2, 3)))
				.thenExecute(() -> npc[0] = rainWorker(helper, absSite, 8, 3))
				.thenWaitUntil(() -> {
					BlockPos spot = npc[0].getWorkAI().getShelterSpot();
					require(!npc[0].isWaitingOutRain(), "the worker is not sent home");
					require(spot != null, "a covered spot is found");
					require(spot.getX() < absSite.getX(), "the spot is behind the site (west), not on the work-area side: " + spot + " site " + absSite);
					require(!level.isRainingAt(npc[0].blockPosition()), "the worker stands under the roof, at " + npc[0].blockPosition());
					require(npc[0].getDistanceSq(absSite) <= npc[0].getWorkRangeSq(), "the worker is within work range of the site");
					require(site.workDone > 0, "the worker works from the covered spot, work " + site.workDone);
				})
				.thenSucceed();
	}

	/* a courier keeps its route in the open rain (the worker beside it goes home, rainUnroofedWorkerStops) */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 1200, batch = "npcRain")
	public static void rainCourierKeepsItsRoute(GameTestHelper helper) {
		floor(helper);
		openSky(helper);
		ChestBlockEntity source = chest(helper, 2, 12);
		ChestBlockEntity target = chest(helper, 12, 12);
		source.setItem(0, new ItemStack(Items.COBBLESTONE, 32));
		NpcCourier[] npc = new NpcCourier[1];
		helper.startSequence()
				.thenWaitUntil(() -> requireRainOnOpenFloor(helper, new BlockPos(7, 2, 4)))
				.thenExecute(() -> {
					npc[0] = owned(helper, "courier", "", 7, 4);
					npc[0].setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(AWCoreItems.BACKPACK.get()));
					ItemStack orders = new ItemStack(AWNPCItems.ROUTING_ORDER.get());
					RoutingOrder order = RoutingOrder.getRoutingOrder(orders);
					order.addRoutePoint(Direction.UP, source.getBlockPos());
					order.addRoutePoint(Direction.UP, target.getBlockPos());
					setRouteType(order, 0, RoutingOrder.RouteType.WITHDRAW_ALL_EXCEPT);
					setRouteType(order, 1, RoutingOrder.RouteType.DEPOSIT_ALL_EXCEPT);
					order.write(orders);
					npc[0].setItemStackToSlot(NpcBase.ORDER_SLOT, orders);
				})
				.thenWaitUntil(() -> {
					require(!npc[0].isWaitingOutRain() && !npc[0].shouldBeAtHome(), "the courier is not sent home by the rain");
					require(target.countItem(Items.COBBLESTONE) == 32, "the courier moves the items in the rain, there: " + target.countItem(Items.COBBLESTONE));
				})
				.thenSucceed();
	}

	/* a worker assigned to its site (no work order) uses the covered spot too */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 800, batch = "npcRain")
	public static void rainAssignedWorkerUsesShelter(GameTestHelper helper) {
		floor(helper);
		openSky(helper);
		roof(helper, 6, 7, 7, 9);
		TestBoundedWorkSite site = (TestBoundedWorkSite) rainSite(helper, new BlockPos(8, 2, 8), true);
		site.setBounds(helper.absolutePos(new BlockPos(11, 1, 5)), helper.absolutePos(new BlockPos(15, 1, 11)));
		ServerLevel level = helper.getLevel();
		BlockPos absSite = site.getBlockPos();
		NpcWorker[] npc = new NpcWorker[1];
		helper.startSequence()
				.thenWaitUntil(() -> requireRainOnOpenFloor(helper, new BlockPos(8, 2, 3)))
				.thenExecute(() -> {
					npc[0] = owned(helper, "worker", "miner", 8, 3);
					npc[0].assignWorksite(absSite, site);
				})
				.thenWaitUntil(() -> {
					require(!npc[0].isWaitingOutRain(), "the assigned worker is not sent home");
					require(!level.isRainingAt(npc[0].blockPosition()), "it stands under the roof, at " + npc[0].blockPosition());
					require(site.workDone > 0, "and works from there, work " + site.workDone);
				})
				.thenSucceed();
	}

	/* night is unchanged: a worker under a roof still goes home to sleep */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 400, batch = "npcNight")
	public static void roofedWorkerStillSleepsAtNight(GameTestHelper helper) {
		floor(helper);
		roof(helper, 4, 12, 4, 12);
		TestWorkSite site = rainSite(helper, new BlockPos(8, 2, 8), false);
		NpcWorker npc = rainWorker(helper, site.getBlockPos(), 8, 6);
		helper.runAfterDelay(40, () -> {
			check(helper, npc.shouldSleep() && npc.shouldBeAtHome(), "at night the roofed worker goes home (shouldSleep)");
			helper.succeed();
		});
	}

	/* TestWorkSite with work bounds (IBoundedSite), for the covered-spot side rule */
	public static class TestBoundedWorkSite extends TestWorkSite implements net.shadowmage.ancientwarfare.core.interfaces.IBoundedSite {
		private BlockPos boundsMin;
		private BlockPos boundsMax;

		public TestBoundedWorkSite(BlockPos pos, BlockState state) {
			super(pos, state);
		}

		@Override
		public BlockPos getWorkBoundsMin() {
			return boundsMin;
		}

		@Override
		public BlockPos getWorkBoundsMax() {
			return boundsMax;
		}

		@Override
		public boolean userAdjustableBlocks() {
			return false;
		}

		@Override
		public boolean hasWorkBounds() {
			return boundsMin != null && boundsMax != null;
		}

		@Override
		public int getBoundsMaxWidth() {
			return 16;
		}

		@Override
		public int getBoundsMaxHeight() {
			return 1;
		}

		@Override
		public void setBounds(BlockPos p1, BlockPos p2) {
			boundsMin = p1;
			boundsMax = p2;
		}

		@Override
		public void setWorkBoundsMax(BlockPos max) {
			boundsMax = max;
		}

		@Override
		public void setWorkBoundsMin(BlockPos min) {
			boundsMin = min;
		}

		@Override
		public void onBoundsAdjusted() {
		}

		@Override
		public void onPostBoundsAdjusted() {
		}
	}

	/*
	 * At night an NPC with only the default home takes the free bed nearest its town hall;
	 * a home set by the player, or no town hall, keeps the 1.0 behaviour (a bed near home). Layout: town hall at (1, 1),
	 * a bed by the town hall (foot 2, 4) and a bed by the worker's home (foot 12, 12); the worker starts at (13, 10).
	 * A town hall binds every NPC within its range (100) that it broadcasts to, including those of other tests in the
	 * same batch, so the town hall tests and the no-town-hall test run in batches of their own.
	 */
	@net.minecraft.gametest.framework.BeforeBatch(batch = "npcNightTownHall")
	public static void beforeNightTownHall(ServerLevel level) {
		level.setDayTime(18000);
	}

	@net.minecraft.gametest.framework.AfterBatch(batch = "npcNightTownHall")
	public static void afterNightTownHall(ServerLevel level) {
		level.setDayTime(6000);
	}

	@net.minecraft.gametest.framework.BeforeBatch(batch = "npcNightNoTownHall")
	public static void beforeNightNoTownHall(ServerLevel level) {
		level.setDayTime(18000);
	}

	@net.minecraft.gametest.framework.AfterBatch(batch = "npcNightNoTownHall")
	public static void afterNightNoTownHall(ServerLevel level) {
		level.setDayTime(6000);
	}
	private static BlockPos testBed(GameTestHelper helper, int x, int z) {
		BlockPos foot = new BlockPos(x, 2, z);
		BlockState footState = Blocks.RED_BED.defaultBlockState().setValue(net.minecraft.world.level.block.BedBlock.FACING, Direction.EAST).setValue(net.minecraft.world.level.block.BedBlock.PART, net.minecraft.world.level.block.state.properties.BedPart.FOOT);
		helper.setBlock(foot, footState);
		helper.setBlock(foot.east(), footState.setValue(net.minecraft.world.level.block.BedBlock.PART, net.minecraft.world.level.block.state.properties.BedPart.HEAD));
		return helper.absolutePos(foot);
	}

	/*
	 * A scene that needs "no town hall": town halls that earlier batches left standing next to this test are removed.
	 * A finished test's blocks stay in the world, and the chunks around a running test still tick, so such a town
	 * hall (townHallRangeUsesServerMaximum leaves one 21 blocks away with range 700) keeps broadcasting every 100
	 * ticks and takes in any NPC in range. When a broadcast fell into this test's first ticks, the worker got a town
	 * hall and slept in the bed nearest to it (1 run in about 60).
	 * Call it only from a test that runs alone in its batch: in a shared batch it could remove a running neighbour's
	 * town hall.
	 */
	private static void removeLeftoverTownHalls(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		BlockPos origin = helper.absolutePos(BlockPos.ZERO);
		List<BlockPos> halls = new java.util.ArrayList<>();
		for (int cx = (origin.getX() >> 4) - 3; cx <= (origin.getX() >> 4) + 4; cx++) {
			for (int cz = (origin.getZ() >> 4) - 3; cz <= (origin.getZ() >> 4) + 4; cz++) {
				net.minecraft.world.level.chunk.LevelChunk chunk = level.getChunkSource().getChunkNow(cx, cz);
				if (chunk == null) {
					continue;
				}
				for (net.minecraft.world.level.block.entity.BlockEntity tile : chunk.getBlockEntities().values()) {
					if (tile instanceof net.shadowmage.ancientwarfare.npc.tile.TileTownHall) {
						halls.add(tile.getBlockPos());
					}
				}
			}
		}
		for (BlockPos pos : halls) {
			level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
		}
	}

	private static NpcWorker bedTestWorker(GameTestHelper helper, boolean townHall, boolean homeSetByPlayer) {
		floor(helper);
		if (townHall) {
			helper.setBlock(new BlockPos(1, 2, 1), net.shadowmage.ancientwarfare.npc.init.AWNPCBlocks.TOWN_HALL.get());
		}
		NpcWorker npc = owned(helper, "worker", "miner", 13, 10);
		npc.setHomeSetByPlayer(homeSetByPlayer); //before the town hall: a default home moves to it
		if (townHall) {
			npc.handleTownHallBroadcast(helper.absolutePos(new BlockPos(1, 2, 1)));
		}
		return npc;
	}

	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 1000, batch = "npcNightTownHall")
	public static void defaultHomeSleepsByTownHall(GameTestHelper helper) {
		BlockPos townHallBed = testBed(helper, 2, 4);
		BlockPos homeBed = testBed(helper, 12, 12);
		NpcWorker npc = bedTestWorker(helper, true, false);
		check(helper, npc.getTownHallPosition().isPresent() && !npc.isHomeSetByPlayer(), "bound to the town hall, default home");
		helper.succeedWhen(() -> {
			require(npc.isSleeping(), "the worker sleeps, at " + npc.blockPosition());
			require(townHallBed.equals(npc.getBedPosition()), "in the bed by the town hall " + townHallBed + ", not by its home " + homeBed + ": " + npc.getBedPosition());
		});
	}

	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 1000, batch = "npcNightTownHall")
	public static void playerSetHomeSleepsByHome(GameTestHelper helper) {
		testBed(helper, 2, 4);
		BlockPos homeBed = testBed(helper, 12, 12);
		NpcWorker npc = bedTestWorker(helper, true, true);
		helper.succeedWhen(() -> {
			require(npc.isSleeping(), "the worker sleeps");
			require(homeBed.equals(npc.getBedPosition()) && npc.getTownHallBedForTonight() == null, "a home set by the player: the bed by its home " + homeBed + ", got " + npc.getBedPosition());
		});
	}

	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 1000, batch = "npcNightNoTownHall")
	public static void noTownHallSleepsByHome(GameTestHelper helper) {
		removeLeftoverTownHalls(helper);
		testBed(helper, 2, 4);
		BlockPos homeBed = testBed(helper, 12, 12);
		NpcWorker npc = bedTestWorker(helper, false, false);
		helper.succeedWhen(() -> {
			require(npc.isSleeping(), "the worker sleeps");
			require(homeBed.equals(npc.getBedPosition()), "no town hall: the bed by its home " + homeBed + ", got " + npc.getBedPosition());
		});
	}

	/*
	 * A default home moves to the town hall the NPC learns of; a player-set home stays; Clear Home gives
	 * the default home at once (the town hall, or where it stands without one) instead of no home until the next save.
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "defaultHome")
	public static void defaultHomeIsTheTownHall(GameTestHelper helper) {
		floor(helper);
		helper.setBlock(new BlockPos(1, 2, 1), net.shadowmage.ancientwarfare.npc.init.AWNPCBlocks.TOWN_HALL.get());
		BlockPos townHall = helper.absolutePos(new BlockPos(1, 2, 1));
		NpcWorker worker = owned(helper, "worker", "miner", 12, 12);
		worker.setHomeSetByPlayer(false); //a default home, as placed from a spawner
		BlockPos placedWorker = worker.getRestrictCenter();
		NpcWorker posted = owned(helper, "worker", "miner", 12, 6);
		posted.setHomeSetByPlayer(true);
		BlockPos post = posted.getRestrictCenter();
		NpcCombat soldier = owned(helper, "combat", "soldier", 6, 6);
		soldier.setHomeSetByPlayer(false);
		BlockPos placedSoldier = soldier.getRestrictCenter();
		worker.handleTownHallBroadcast(townHall);
		posted.handleTownHallBroadcast(townHall);
		soldier.handleTownHallBroadcast(townHall);
		check(helper, townHall.equals(worker.getRestrictCenter()), "a worker's default home moves to the town hall: " + placedWorker + " -> " + worker.getRestrictCenter());
		check(helper, post.equals(posted.getRestrictCenter()), "a home set by the player stays: " + posted.getRestrictCenter());
		check(helper, placedSoldier.equals(soldier.getRestrictCenter()), "design Q2 reversed: a soldier keeps the spot where it was placed: " + soldier.getRestrictCenter());
		posted.resetToDefaultHome();
		check(helper, posted.hasRestriction() && townHall.equals(posted.getRestrictCenter()) && !posted.isHomeSetByPlayer(), "Clear Home: the town hall at once, default again");
		soldier.setHomeSetByPlayer(true);
		soldier.resetToDefaultHome();
		check(helper, soldier.getRestrictCenter().equals(soldier.blockPosition()), "Clear Home on a soldier: where it stands, not the town hall");
		NpcWorker loner = owned(helper, "worker", "miner", 6, 12);
		loner.setHomeSetByPlayer(true);
		loner.resetToDefaultHome();
		check(helper, loner.hasRestriction() && loner.getRestrictCenter().equals(loner.blockPosition()), "Clear Home without a town hall: where it stands, at once");
		helper.succeed();
	}


	/* saves: a new NPC has a default home; a save without the key (1.0) counts as set by the player */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE)
	public static void homeSetByPlayerSaveKey(GameTestHelper helper) {
		floor(helper);
		NpcWorker npc = owned(helper, "worker", "miner", 4, 4);
		npc.setHomeSetByPlayer(false); //as ItemNpcSpawner places it (the test helper marks homes as set)
		check(helper, !npc.isHomeSetByPlayer(), "a placed NPC has a default home");
		CompoundTag tag = new CompoundTag();
		npc.saveWithoutId(tag);
		tag.remove("UUID");
		check(helper, tag.contains("homeSetByPlayer") && !tag.getBoolean("homeSetByPlayer"), "saved as homeSetByPlayer false");
		NpcWorker loaded = owned(helper, "worker", "miner", 6, 4);
		loaded.load(tag);
		check(helper, !loaded.isHomeSetByPlayer(), "loads as a default home");
		tag.remove("homeSetByPlayer");
		NpcWorker old = owned(helper, "worker", "miner", 8, 4);
		old.load(tag);
		check(helper, old.isHomeSetByPlayer(), "a save without the key (1.0) counts as a home set by the player");
		helper.succeed();
	}

	/*
	 * The town hall range is capped by the server's town_hall_max_range only. The server
	 * stores what the client asked for, up to its maximum, and sends back what it stored plus the maximum.
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "townHallRange")
	public static void townHallRangeUsesServerMaximum(GameTestHelper helper) {
		if (net.shadowmage.ancientwarfare.gametest.GameTestSupport.skipMockServerPlayerTestWithEpicFight(helper, "townHallRangeUsesServerMaximum")) {
			return;
		}
		floor(helper);
		BlockPos rel = new BlockPos(4, 2, 4);
		helper.setBlock(rel, net.shadowmage.ancientwarfare.npc.init.AWNPCBlocks.TOWN_HALL.get());
		BlockPos abs = helper.absolutePos(rel);
		net.shadowmage.ancientwarfare.npc.tile.TileTownHall townHall = (net.shadowmage.ancientwarfare.npc.tile.TileTownHall) helper.getLevel().getBlockEntity(abs);
		int savedMax = AWNPCStatics.townMaxRange;
		net.minecraft.server.level.ServerPlayer player = helper.makeMockServerPlayerInLevel();
		try {
			AWNPCStatics.townMaxRange = 1000;
			net.shadowmage.ancientwarfare.core.container.ContainerBase base = net.shadowmage.ancientwarfare.core.network.NetworkHandler.createContainerForTest(net.shadowmage.ancientwarfare.core.network.NetworkHandler.GUI_NPC_TOWN_HALL, player, abs.getX(), abs.getY(), abs.getZ());
			check(helper, base instanceof net.shadowmage.ancientwarfare.npc.container.ContainerTownHall, "town hall container created");
			net.shadowmage.ancientwarfare.npc.container.ContainerTownHall container = (net.shadowmage.ancientwarfare.npc.container.ContainerTownHall) base;
			CompoundTag ask = new CompoundTag();
			ask.putInt("range", 500);
			container.handlePacketData(ask);
			check(helper, townHall.getRange() == 500, "server maximum 1000: range 500 is kept, got " + townHall.getRange());
			ask.putInt("range", 2500);
			container.handlePacketData(ask);
			check(helper, townHall.getRange() == 1000, "range 2500 is capped at the server maximum 1000, got " + townHall.getRange());
			check(helper, net.shadowmage.ancientwarfare.npc.tile.TileTownHall.getMaxRange() == 1000, "the maximum sent to the client is the server's");
			townHall.setRangeFromServer(700);
			check(helper, townHall.getRange() == 700, "the client side setter keeps the server's value as it is");
			container.removed(player);
			helper.succeed();
		}
		finally {
			AWNPCStatics.townMaxRange = savedMax;
			helper.getLevel().getServer().getPlayerList().remove(player);
		}
	}

	/*
	 * Workers assigned to a worksite with the command baton, no work order item. The
	 * assignment beats the automatic search (near site A is ignored for the assigned far site B), a real work order in
	 * the slot beats the assignment, a worker that cannot work the site is refused.
	 */
	private static TestWorkSite assignSite(GameTestHelper helper, int x, int z) {
		BlockPos rel = new BlockPos(x, 2, z);
		helper.setBlock(rel, Blocks.BARREL);
		BlockPos abs = helper.absolutePos(rel);
		TestWorkSite site = new TestWorkSite(abs, helper.getLevel().getBlockState(abs));
		helper.getLevel().setBlockEntity(site);
		return site;
	}

	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 800)
	public static void assignedWorkerIgnoresNearerSite(GameTestHelper helper) {
		floor(helper);
		TestWorkSite near = assignSite(helper, 4, 4);
		TestWorkSite far = assignSite(helper, 13, 13);
		NpcWorker npc = owned(helper, "worker", "miner", 2, 2);
		check(helper, npc.assignWorksite(far.getBlockPos(), far) == NpcWorker.AssignResult.ASSIGNED, "assigned");
		helper.succeedWhen(() -> {
			require(far.workDone > 0, "the worker works at its assigned site, work " + far.workDone + state(npc));
			require(near.workDone == 0, "not at the nearer site, work " + near.workDone);
		});
	}

	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 800)
	public static void workOrderComesBeforeAssignment(GameTestHelper helper) {
		floor(helper);
		TestWorkSite ordered = assignSite(helper, 4, 12);
		TestWorkSite assigned = assignSite(helper, 12, 4);
		NpcWorker npc = owned(helper, "worker", "miner", 8, 8);
		ItemStack orders = new ItemStack(AWNPCItems.WORK_ORDER.get());
		WorkOrder order = WorkOrder.getWorkOrder(orders);
		order.addWorkPosition(helper.getLevel(), ordered.getBlockPos());
		order.write(orders);
		npc.setItemStackToSlot(NpcBase.ORDER_SLOT, orders);
		check(helper, npc.assignWorksite(assigned.getBlockPos(), assigned) == NpcWorker.AssignResult.ASSIGNED_ORDER_FIRST, "assigned, but the order comes first");
		helper.succeedWhen(() -> {
			require(ordered.workDone > 0, "the worker follows its work order, work " + ordered.workDone + state(npc));
			require(assigned.workDone == 0, "not the assigned site while it has an order, work " + assigned.workDone);
		});
	}

	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE)
	public static void assignWorksiteRulesAndSaves(GameTestHelper helper) {
		floor(helper);
		TestWorkSite site = assignSite(helper, 8, 8);
		NpcWorker farmer = owned(helper, "worker", "", 2, 2);
		farmer.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_HOE));
		check(helper, farmer.assignWorksite(site.getBlockPos(), site) == NpcWorker.AssignResult.CANNOT_WORK && farmer.getAssignedWorksite() == null, "a farmer cannot be assigned to a mining site");
		NpcWorker miner = owned(helper, "worker", "miner", 4, 2);
		miner.assignWorksite(site.getBlockPos(), site);
		CompoundTag tag = new CompoundTag();
		miner.saveWithoutId(tag);
		tag.remove("UUID");
		check(helper, tag.contains("assignedWorksite"), "the assignment is saved");
		NpcWorker loaded = owned(helper, "worker", "miner", 6, 2);
		loaded.load(tag);
		check(helper, site.getBlockPos().equals(loaded.getAssignedWorksite()), "the assignment survives save and load");
		NpcBase unpacked = net.shadowmage.ancientwarfare.npc.item.ItemNpcSpawner.createNpcFromItem(helper.getLevel(), net.shadowmage.ancientwarfare.npc.item.ItemNpcSpawner.getSpawnerItemForNpc(miner));
		check(helper, unpacked instanceof NpcWorker w && site.getBlockPos().equals(w.getAssignedWorksite()), "the assignment survives repacking (brief point 24)");
		tag.remove("assignedWorksite");
		NpcWorker old = owned(helper, "worker", "miner", 8, 2);
		old.load(tag);
		check(helper, old.getAssignedWorksite() == null, "a 1.0 save has no assignment");
		miner.clearAssignedWorksite();
		check(helper, miner.getAssignedWorksite() == null, "cleared");
		helper.succeed();
	}

	/*
	 * The automatic search covers the town hall's range. The worker's own search box is shrunk to
	 * 2 blocks for the test; the site 10 blocks away is found only through the town hall next to it.
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 800, batch = "npcSearchTownHall")
	public static void autoSearchCoversTownHallRange(GameTestHelper helper) {
		floor(helper);
		helper.setBlock(new BlockPos(12, 2, 10), net.shadowmage.ancientwarfare.npc.init.AWNPCBlocks.TOWN_HALL.get());
		TestWorkSite site = assignSite(helper, 13, 13);
		net.shadowmage.ancientwarfare.core.util.WorksiteIndex.add(site); //the test site is a barrel, not one of our worksite tiles
		int saved = net.shadowmage.ancientwarfare.npc.ai.owned.NpcAIPlayerOwnedFindWorksite.workerSearchRange;
		net.shadowmage.ancientwarfare.npc.ai.owned.NpcAIPlayerOwnedFindWorksite.workerSearchRange = 2;
		NpcWorker npc = owned(helper, "worker", "miner", 2, 2);
		npc.handleTownHallBroadcast(helper.absolutePos(new BlockPos(12, 2, 10)));
		helper.startSequence()
				.thenWaitUntil(() -> require(site.workDone > 0, "the worker found the site through its town hall's range, work " + site.workDone))
				.thenExecute(() -> net.shadowmage.ancientwarfare.npc.ai.owned.NpcAIPlayerOwnedFindWorksite.workerSearchRange = saved)
				.thenSucceed();
	}

	/* (W2): the work pointer: bound to one worker and one player, used up when it assigns */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE)
	public static void workPointerAssignsOnce(GameTestHelper helper) {
		if (net.shadowmage.ancientwarfare.gametest.GameTestSupport.skipMockServerPlayerTestWithEpicFight(helper, "workPointerAssignsOnce")) {
			return;
		}
		floor(helper);
		TestWorkSite site = assignSite(helper, 8, 8);
		net.minecraft.server.level.ServerPlayer player = helper.makeMockServerPlayerInLevel();
		Player stranger = helper.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
		try {
			NpcWorker miner = owned(helper, "worker", "miner", 2, 2);
			miner.setOwnerName(player.getGameProfile().getName());
			ItemStack pointer = net.shadowmage.ancientwarfare.npc.item.ItemWorkPointer.create(miner, player);
			net.minecraft.world.phys.BlockHitResult hit = new net.minecraft.world.phys.BlockHitResult(Vec3.atCenterOf(site.getBlockPos()), Direction.UP, site.getBlockPos(), false);
			//someone else: nothing happens
			stranger.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, pointer);
			pointer.useOn(new net.minecraft.world.item.context.UseOnContext(stranger, net.minecraft.world.InteractionHand.MAIN_HAND, hit));
			check(helper, miner.getAssignedWorksite() == null && pointer.getCount() == 1, "another player cannot use the pointer");
			//its player, on a block that is not a worksite: nothing, pointer kept
			player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, pointer);
			BlockPos floorPos = helper.absolutePos(new BlockPos(3, 1, 3));
			pointer.useOn(new net.minecraft.world.item.context.UseOnContext(player, net.minecraft.world.InteractionHand.MAIN_HAND, new net.minecraft.world.phys.BlockHitResult(Vec3.atCenterOf(floorPos), Direction.UP, floorPos, false)));
			check(helper, miner.getAssignedWorksite() == null && pointer.getCount() == 1, "not a worksite: no assignment, pointer kept");
			check(helper, net.shadowmage.ancientwarfare.npc.item.ItemWorkPointer.carriesPointerFor(player, miner.getUUID()), "the player carries the pointer (the button gives no second one)");
			//its player on the worksite: assigned, pointer used up
			pointer.useOn(new net.minecraft.world.item.context.UseOnContext(player, net.minecraft.world.InteractionHand.MAIN_HAND, hit));
			check(helper, site.getBlockPos().equals(miner.getAssignedWorksite()), "the pointer assigns its worker");
			check(helper, pointer.isEmpty(), "and is used up");
			helper.succeed();
		}
		finally {
			helper.getLevel().getServer().getPlayerList().remove(player);
		}
	}

	/* the baton's selection follows the player, or stops */
	//own batch: its mock player lives for many ticks, and mock players share one name, so setOwnerName in other tests
	//could resolve to it
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 400, batch = "batonFollow")
	public static void batonFollowMe(GameTestHelper helper) {
		if (net.shadowmage.ancientwarfare.gametest.GameTestSupport.skipMockServerPlayerTestWithEpicFight(helper, "batonFollowMe")) {
			return;
		}
		floor(helper);
		net.minecraft.server.level.ServerPlayer player = helper.makeMockServerPlayerInLevel();
		Vec3 at = Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(2, 2, 2)));
		player.moveTo(at.x, at.y, at.z);
		NpcWorker worker = owned(helper, "worker", "miner", 13, 13);
		worker.setOwnerName(player.getGameProfile().getName());
		NpcCombat soldier = owned(helper, "combat", "soldier", 13, 2);
		soldier.setOwnerName(player.getGameProfile().getName());
		List<Entity> selected = List.of(worker, soldier);
		net.shadowmage.ancientwarfare.npc.npc_command.NpcCommand.handleFollowCommand(player, net.shadowmage.ancientwarfare.npc.npc_command.NpcCommand.CommandType.FOLLOW_ME, List.of());
		check(helper, worker.getFollowingEntity() == null, "nothing selected: nothing happens");
		net.shadowmage.ancientwarfare.npc.npc_command.NpcCommand.handleFollowCommand(player, net.shadowmage.ancientwarfare.npc.npc_command.NpcCommand.CommandType.FOLLOW_ME, selected);
		check(helper, worker.getFollowingEntity() == player && soldier.getFollowingEntity() == player, "the selection follows the player");
		helper.startSequence()
				.thenWaitUntil(() -> require(worker.distanceToSqr(player) < 36 && soldier.distanceToSqr(player) < 36, "they walk to the player: " + worker.distanceToSqr(player) + ", " + soldier.distanceToSqr(player)))
				.thenExecute(() -> {
					net.shadowmage.ancientwarfare.npc.npc_command.NpcCommand.handleFollowCommand(player, net.shadowmage.ancientwarfare.npc.npc_command.NpcCommand.CommandType.STOP_FOLLOWING, selected);
					check(helper, worker.getFollowingEntity() == null && soldier.getFollowingEntity() == null, "stop following");
					helper.getLevel().getServer().getPlayerList().remove(player);
				})
				.thenSucceed();
	}

	/*
	 * The command wheel's picks, through the packets the wheel sends, handled as the server receives them:
	 * - "Apply": the pick only sets the baton's mode; nothing runs;
	 * - "Apply and run": the pick runs on the selection and sets the mode;
	 * - a tile greyed for the opening aim cannot be picked with "Apply and run"; with "Apply" it can.
	 * Also the mode list: one order, aim modes first, Clear command last; scrolling wraps; stored names still read.
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 100, batch = "batonWheel")
	public static void batonWheelPicks(GameTestHelper helper) {
		if (net.shadowmage.ancientwarfare.gametest.GameTestSupport.skipMockServerPlayerTestWithEpicFight(helper, "batonWheelPicks")) {
			return;
		}
		floor(helper);
		net.minecraft.server.level.ServerPlayer player = helper.makeMockServerPlayerInLevel();
		Vec3 at = Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(2, 2, 2)));
		player.moveTo(at.x, at.y, at.z);
		try {
			NpcCombat soldier = owned(helper, "combat", "soldier", 6, 2);
			soldier.setOwnerName(player.getGameProfile().getName());
			ItemStack baton = new ItemStack(net.shadowmage.ancientwarfare.npc.init.AWNPCItems.WOODEN_COMMAND_BATON.get());
			ItemCommandBaton.setMode(baton, BatonMode.MOVE);
			ItemCommandBaton.selectForDemo(baton, List.of(soldier));
			player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, baton);
			ItemStack held = player.getMainHandItem();

			//Apply: the mode changes, the NPC does not follow
			List<net.shadowmage.ancientwarfare.core.network.PacketBase> apply = BatonCommands.pickPackets(BatonMode.FOLLOW_ME, false, null, false, 1, player);
			check(helper, apply != null && apply.size() == 1 && apply.get(0) instanceof net.shadowmage.ancientwarfare.npc.network.PacketBatonMode, "Apply sends only the mode: " + apply);
			apply.forEach(p -> p.handleAsReceived(player));
			check(helper, ItemCommandBaton.getModeOf(held) == BatonMode.FOLLOW_ME, "Apply sets the mode: " + ItemCommandBaton.getModeOf(held));
			check(helper, soldier.getFollowingEntity() == null, "Apply runs nothing");

			//Apply and run: the mode changes and the command runs
			ItemCommandBaton.setMode(held, BatonMode.MOVE);
			List<net.shadowmage.ancientwarfare.core.network.PacketBase> run = BatonCommands.pickPackets(BatonMode.FOLLOW_ME, true, null, false, 1, player);
			check(helper, run != null && run.size() == 2 && run.get(0) instanceof net.shadowmage.ancientwarfare.npc.network.PacketNpcCommand
					&& run.get(1) instanceof net.shadowmage.ancientwarfare.npc.network.PacketBatonMode, "Apply and run sends the command, then the mode: " + run);
			run.forEach(p -> p.handleAsReceived(player));
			check(helper, ItemCommandBaton.getModeOf(held) == BatonMode.FOLLOW_ME, "Apply and run sets the mode");
			check(helper, soldier.getFollowingEntity() == player, "Apply and run runs it: the soldier follows");

			//greying: Set home with nothing aimed at
			check(helper, BatonCommands.pickPackets(BatonMode.SET_HOME, true, null, false, 1, player) == null, "a greyed tile cannot be picked with Apply and run");
			List<net.shadowmage.ancientwarfare.core.network.PacketBase> greyApply = BatonCommands.pickPackets(BatonMode.SET_HOME, false, null, false, 1, player);
			check(helper, greyApply != null && greyApply.size() == 1, "with Apply nothing is greyed");
			greyApply.forEach(p -> p.handleAsReceived(player));
			check(helper, ItemCommandBaton.getModeOf(held) == BatonMode.SET_HOME, "Apply chose Set home");
			check(helper, BatonCommands.pickPackets(BatonMode.FOLLOW_ME, true, null, false, 0, player) == null, "nothing selected: Apply and run cannot pick");

			//Clear home and Clear upkeep need no aim now
			check(helper, BatonCommands.commandFor(BatonMode.CLEAR_HOME, TargetKind.NONE) == CommandType.CLEAR_HOME
					&& BatonCommands.commandFor(BatonMode.CLEAR_UPKEEP, TargetKind.NONE) == CommandType.CLEAR_UPKEEP, "Clear home / upkeep run with no aim");

			//an unknown mode name and a non-baton hand change nothing
			ItemCommandBaton.setMode(held, BatonMode.MOVE);
			player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(Items.STICK));
			new net.shadowmage.ancientwarfare.npc.network.PacketBatonMode(BatonMode.ATTACK).handleAsReceived(player);
			check(helper, ItemCommandBaton.getModeOf(held) == BatonMode.MOVE, "no baton in hand: no change");

			//one list, one order
			List<BatonMode> order = List.of(BatonMode.ATTACK, BatonMode.MOVE, BatonMode.SET_HOME, BatonMode.SET_UPKEEP, BatonMode.ASSIGN_WORKSITE,
					BatonMode.FOLLOW_ME, BatonMode.STOP_FOLLOWING, BatonMode.CLEAR_HOME, BatonMode.CLEAR_UPKEEP, BatonMode.CLEAR_WORKSITE, BatonMode.CLEAR_COMMAND);
			check(helper, List.of(BatonMode.values()).equals(order), "the mode order: " + List.of(BatonMode.values()));
			for (BatonMode mode : order) {
				check(helper, BatonCommands.needsAim(mode) == (order.indexOf(mode) < 5), mode + ": aim modes first");
			}
			check(helper, BatonMode.CLEAR_COMMAND.next() == BatonMode.ATTACK && BatonMode.ATTACK.previous() == BatonMode.CLEAR_COMMAND, "scrolling wraps");
			check(helper, BatonMode.fromName("clear") == BatonMode.CLEAR_COMMAND && BatonMode.fromName("followMe") == BatonMode.FOLLOW_ME
					&& BatonMode.fromName("assignWorksite") == BatonMode.ASSIGN_WORKSITE, "stored names read as before");
			helper.succeed();
		}
		finally {
			helper.getLevel().getServer().getPlayerList().remove(player);
		}
	}

	/*
	 * The Work Pointer works with a plain right-click on a real worksite block
	 * (the block would open its screen; the pointer acts first in onItemUseFirst). Used up in survival; an expired pointer
	 * assigns nothing and is gone; a dropped pointer vanishes. Own batch (mock player name).
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 200, batch = "workPointerUse")
	public static void workPointerPlainRightClick(GameTestHelper helper) {
		if (net.shadowmage.ancientwarfare.gametest.GameTestSupport.skipMockServerPlayerTestWithEpicFight(helper, "workPointerPlainRightClick")) {
			return;
		}
		floor(helper);
		BlockPos rel = new BlockPos(8, 2, 8);
		helper.setBlock(rel, net.shadowmage.ancientwarfare.automation.init.AWAutomationBlocks.CROP_FARM.get());
		BlockPos abs = helper.absolutePos(rel);
		net.minecraft.server.level.ServerPlayer player = helper.makeMockServerPlayerInLevel();
		try {
			player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
			if (helper.getLevel().getBlockEntity(abs) instanceof net.shadowmage.ancientwarfare.automation.tile.worksite.TileWorksiteBase site) {
				site.setOwner(player);
			}
			NpcWorker farmer = owned(helper, "worker", "", 3, 3);
			farmer.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_HOE));
			farmer.setOwnerName(player.getGameProfile().getName());
			net.minecraft.world.phys.BlockHitResult hit = new net.minecraft.world.phys.BlockHitResult(Vec3.atCenterOf(abs), Direction.UP, abs, false);
			//the real right-click path: ServerPlayerGameMode.useItemOn (onItemUseFirst, then the block)
			ItemStack pointer = net.shadowmage.ancientwarfare.npc.item.ItemWorkPointer.create(farmer, player);
			player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, pointer);
			player.gameMode.useItemOn(player, helper.getLevel(), pointer, net.minecraft.world.InteractionHand.MAIN_HAND, hit);
			check(helper, abs.equals(farmer.getAssignedWorksite()), "a plain right-click with the pointer on the crop farm assigns the farmer, got " + farmer.getAssignedWorksite());
			check(helper, player.getItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND).isEmpty(), "the pointer is used up in survival");
			//an expired pointer: nothing happens, it is gone
			farmer.clearAssignedWorksite();
			ItemStack old = net.shadowmage.ancientwarfare.npc.item.ItemWorkPointer.create(farmer, player);
			CompoundTag data = net.shadowmage.ancientwarfare.core.util.ItemTools.getTag(old).getCompound("pointer");
			data.putLong("pointerCreated", helper.getLevel().getGameTime() - net.shadowmage.ancientwarfare.npc.item.ItemWorkPointer.LIFETIME_TICKS - 20);
			net.shadowmage.ancientwarfare.core.util.ItemTools.setTagInfo(old, "pointer", data);
			player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, old);
			player.gameMode.useItemOn(player, helper.getLevel(), old, net.minecraft.world.InteractionHand.MAIN_HAND, hit);
			check(helper, farmer.getAssignedWorksite() == null && player.getItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND).isEmpty(), "an expired pointer assigns nothing and is gone");
			//dropped: the item entity removes itself
			net.minecraft.world.entity.item.ItemEntity dropped = new net.minecraft.world.entity.item.ItemEntity(helper.getLevel(), abs.getX() - 4, abs.getY() + 1, abs.getZ(), net.shadowmage.ancientwarfare.npc.item.ItemWorkPointer.create(farmer, player));
			helper.getLevel().addFreshEntity(dropped);
			helper.getLevel().getServer().getPlayerList().remove(player);
			helper.runAfterDelay(10, () -> {
				check(helper, dropped.isRemoved(), "a dropped pointer vanishes");
				helper.succeed();
			});
		}
		catch (RuntimeException e) {
			helper.getLevel().getServer().getPlayerList().remove(player);
			throw e;
		}
	}

	/* owner and dimension rules of an assignment */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 600)
	public static void assignmentOwnerAndDimension(GameTestHelper helper) {
		floor(helper);
		TestWorkSite site = assignSite(helper, 8, 8);
		NpcWorker miner = owned(helper, "worker", "miner", 2, 2);
		miner.assignWorksite(site.getBlockPos(), site);
		check(helper, miner.isAssignmentInThisDimension(), "assigned in this dimension");
		CompoundTag tag = new CompoundTag();
		miner.saveWithoutId(tag);
		tag.remove("UUID");
		check(helper, tag.getString("assignedWorksiteDim").equals(helper.getLevel().dimension().location().toString()), "the dimension is saved with the assignment");
		tag.putString("assignedWorksiteDim", "minecraft:the_nether");
		NpcWorker elsewhere = owned(helper, "worker", "miner", 4, 2);
		elsewhere.load(tag);
		check(helper, site.getBlockPos().equals(elsewhere.getAssignedWorksite()) && !elsewhere.isAssignmentInThisDimension(), "an assignment from another dimension is kept but not used here");
		//the site now belongs to someone this worker may not work for: the assignment is dropped
		//an owner with a real UUID of its own (a name-only owner has UUID 0, like the test worker's, and would count as the same)
		io.netty.buffer.ByteBuf ownerBuf = io.netty.buffer.Unpooled.buffer();
		java.util.UUID otherId = java.util.UUID.randomUUID();
		ownerBuf.writeLong(otherId.getMostSignificantBits());
		ownerBuf.writeLong(otherId.getLeastSignificantBits());
		net.minecraft.network.Utf8String.write(ownerBuf, "someone_else", 32767);
		site.setOwner(new Owner(ownerBuf));
		helper.succeedWhen(() -> require(miner.getAssignedWorksite() == null, "the assignment to someone else's site is dropped"));
	}

	/* max health from tier and levels on load (2.0 saves); a 1.0 save keeps its saved value when no modifier is involved */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE)
	public static void maxHealthWorkedOutOnLoad(GameTestHelper helper) {
		floor(helper);
		double savedStep = AWNPCStatics.tierStepMultiplier;
		try {
			AWNPCStatics.tierStepMultiplier = 1.25D;
			NpcCombat soldier = owned(helper, "combat", "soldier", 2, 2);
			soldier.setTier(2);
			soldier.getLevelingStats().setLevel(4);
			soldier.setHealth(soldier.getMaxHealth());
			double before = soldier.getMaxHealth();
			CompoundTag tag = new CompoundTag();
			soldier.saveWithoutId(tag);
			tag.remove("UUID");
			AWNPCStatics.tierStepMultiplier = 1.5D;
			NpcCombat loaded = owned(helper, "combat", "soldier", 4, 2);
			loaded.load(tag);
			check(helper, Math.abs(loaded.getMaxHealth() - before / 1.25D * 1.5D) < 1e-3, "after the step changed, max health follows on load: " + before + " -> " + loaded.getMaxHealth());
			check(helper, Math.abs(loaded.getHealth() - loaded.getMaxHealth()) < 1e-3, "full health stays full");
			//a lower multiplier keeps a hurt NPC's health as it was, up to the new max
			CompoundTag weak = tag.copy();
			weak.putFloat("health", 5F);
			AWNPCStatics.tierStepMultiplier = 1.0D;
			NpcCombat lowered = owned(helper, "combat", "soldier", 8, 2);
			lowered.load(weak);
			check(helper, Math.abs(lowered.getHealth() - 5F) < 1e-3, "health kept after the multiplier was lowered: " + lowered.getHealth());
			AWNPCStatics.tierStepMultiplier = 1.5D;
			tag.remove("maxHealthOverride");
			NpcCombat old = owned(helper, "combat", "soldier", 6, 2);
			old.load(tag);
			check(helper, Math.abs(old.getMaxHealth() - before) < 1e-3, "a save without the key (1.0) keeps its saved max health: " + old.getMaxHealth());
			helper.succeed();
		}
		finally {
			AWNPCStatics.tierStepMultiplier = savedStep;
		}
	}

	/*
	 * The player's slots on our screens are vanilla slots on the player's Inventory (inventory mods such as Inventory
	 * Profiles Next tell the player's side from ours by that), and shift-clicking from them still works.
	 */
	/*
	 * An unnamed NPC stays unnamed when its inventory screen closes (it got the custom name "", which blanked its titles),
	 * and an NPC saved with an empty custom name loads with none.
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE)
	public static void npcEmptyNameIsNoName(GameTestHelper helper) {
		if (net.shadowmage.ancientwarfare.gametest.GameTestSupport.skipMockServerPlayerTestWithEpicFight(helper, "npcEmptyNameIsNoName")) {
			return;
		}
		floor(helper);
		NpcCombat npc = owned(helper, "combat", "soldier", 4, 4);
		npc.setNoAi(true);
		net.minecraft.server.level.ServerPlayer player = helper.makeMockServerPlayerInLevel();
		player.setPos(npc.getX() + 1, npc.getY(), npc.getZ());
		NpcCombat loaded = null;
		try {
			check(helper, !npc.hasCustomName(), "a new NPC has no name");
			net.shadowmage.ancientwarfare.core.container.ContainerBase container = net.shadowmage.ancientwarfare.core.network.NetworkHandler
					.createContainerForTest(net.shadowmage.ancientwarfare.core.network.NetworkHandler.GUI_NPC_INVENTORY, player, npc.getId(), 0, 0);
			container.removed(player);
			check(helper, !npc.hasCustomName(), "closing its inventory gave the NPC the name \"" + (npc.getCustomName() == null ? "" : npc.getCustomName().getString()) + "\"");
			CompoundTag saved = new CompoundTag();
			npc.saveWithoutId(saved);
			saved.putString("CustomName", "\"\"");
			saved.putString("name", "");
			saved.remove("UUID"); //the copy keeps its own id
			loaded = owned(helper, "combat", "soldier", 6, 4);
			loaded.load(saved);
			check(helper, !loaded.hasCustomName(), "an NPC saved with an empty name loaded with a custom name");
		}
		finally {
			npc.discard();
			if (loaded != null) {
				loaded.discard();
			}
			helper.getLevel().getServer().getPlayerList().remove(player);
		}
		helper.succeed();
	}

	/*
	 * "A player" skins: the NPC shows the named player's skin once the client has it (and that skin's arm shape), the
	 * fallback skin until then and for a name that never resolves. A name is fetched once: not every frame, not letter by
	 * letter while it is typed, and a name that did not resolve only again after the retry time. The client's fetch
	 * (vanilla's player-head lookup) is replaced here by a stub, so nothing goes over the network.
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE)
	public static void npcPlayerSkinIsLookedUp(GameTestHelper helper) {
		floor(helper);
		NpcCombat npc = owned(helper, "combat", "soldier", 4, 4);
		npc.setNoAi(true);
		var savedFetcher = net.shadowmage.ancientwarfare.npc.skin.PlayerSkinCache.fetcher;
		var savedClock = net.shadowmage.ancientwarfare.npc.skin.PlayerSkinCache.clock;
		long[] now = {1_000_000};
		java.util.Map<String, Integer> fetched = new java.util.HashMap<>();
		java.util.Map<String, java.util.concurrent.CompletableFuture<java.util.Optional<net.shadowmage.ancientwarfare.npc.skin.PlayerSkinCache.Skin>>> pending = new java.util.HashMap<>();
		net.minecraft.resources.ResourceLocation real = net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(AncientWarfare.MOD_ID, "skin_pack/fetched_for_test.png");
		try {
			net.shadowmage.ancientwarfare.npc.skin.PlayerSkinCache.clear();
			net.shadowmage.ancientwarfare.npc.skin.PlayerSkinCache.clock = () -> now[0];
			net.shadowmage.ancientwarfare.npc.skin.PlayerSkinCache.fetcher = name -> {
				fetched.merge(name, 1, Integer::sum);
				return pending.computeIfAbsent(name, n -> new java.util.concurrent.CompletableFuture<>());
			};
			net.shadowmage.ancientwarfare.npc.skin.NpcSkinSettings skin = new net.shadowmage.ancientwarfare.npc.skin.NpcSkinSettings();
			skin.setSkinType(net.shadowmage.ancientwarfare.npc.skin.NpcSkinSettings.SkinType.PLAYER);
			net.minecraft.resources.ResourceLocation fallback = skin.getTexture(npc); //no name yet
			//typed letter by letter, a few frames per letter: only the finished name is fetched, once
			String typed = "Skin_Tester";
			for (int i = 1; i <= typed.length(); i++) {
				skin.setPlayerName(typed.substring(0, i));
				int frames = i == typed.length() ? 120 : 8;
				for (int f = 0; f < frames; f++) {
					skin.getTexture(npc);
					now[0] += 16;
				}
			}
			check(helper, fetched.keySet().equals(java.util.Set.of(typed)) && fetched.get(typed) == 1, "fetched while typing: " + fetched);
			check(helper, fallback.equals(skin.getTexture(npc)), "while the skin loads the NPC keeps the fallback skin");
			pending.get(typed).complete(java.util.Optional.of(new net.shadowmage.ancientwarfare.npc.skin.PlayerSkinCache.Skin(real, true)));
			check(helper, real.equals(skin.getTexture(npc)), "the NPC does not show the fetched player skin: " + skin.getTexture(npc));
			check(helper, skin.renderFemaleModel(npc), "a slim player skin is drawn with slim arms");
			//the loaded skin keeps its arm shape: drawing it asks nothing of the cache any more
			net.shadowmage.ancientwarfare.npc.skin.PlayerSkinCache.clear();
			check(helper, skin.renderFemaleModel(npc) && real.equals(skin.getTexture(npc)), "a loaded player skin lost its slim arms when the cache was emptied");
			//a name that does not resolve: the fallback, fetched once, and once more only after the retry time
			skin.setPlayerName("No_Such_Player");
			for (int f = 0; f < 4000; f++) { //a minute of frames
				check(helper, fallback.equals(skin.getTexture(npc)), "an unresolved name shows the fallback skin");
				if (pending.containsKey("No_Such_Player") && !pending.get("No_Such_Player").isDone()) {
					pending.get("No_Such_Player").complete(java.util.Optional.empty());
				}
				now[0] += 16;
			}
			check(helper, fetched.get("No_Such_Player") == 1, "an unresolved name was fetched " + fetched.get("No_Such_Player") + " times in a minute");
			now[0] += net.shadowmage.ancientwarfare.npc.skin.PlayerSkinCache.RETRY_MS;
			pending.remove("No_Such_Player");
			for (int f = 0; f < 120; f++) {
				skin.getTexture(npc);
				now[0] += 16;
			}
			check(helper, fetched.get("No_Such_Player") == 2, "an unresolved name is tried again after the retry time: " + fetched.get("No_Such_Player"));
			//what is no account name is never fetched
			for (String bad : new String[]{"", "ab", "two words", "a_name_far_too_long_for_mc"}) {
				skin.setPlayerName(bad);
				for (int f = 0; f < 120; f++) {
					skin.getTexture(npc);
					now[0] += 16;
				}
				check(helper, !fetched.containsKey(bad), "fetched a name no account can have: \"" + bad + "\"");
			}
		}
		finally {
			net.shadowmage.ancientwarfare.npc.skin.PlayerSkinCache.fetcher = savedFetcher;
			net.shadowmage.ancientwarfare.npc.skin.PlayerSkinCache.clock = savedClock;
			net.shadowmage.ancientwarfare.npc.skin.PlayerSkinCache.clear();
			npc.discard();
		}
		helper.succeed();
	}

	/*
	 * A skin chosen in the NPC's screen reaches every client already watching the NPC, not only the one that chose it
	 * (another client kept the old skin until it loaded the NPC again). An unchanged skin sends nothing.
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE)
	public static void npcSkinChangeReachesWatchingClients(GameTestHelper helper) {
		if (net.shadowmage.ancientwarfare.gametest.GameTestSupport.skipMockServerPlayerTestWithEpicFight(helper, "npcSkinChangeReachesWatchingClients")) {
			return;
		}
		floor(helper);
		NpcCombat npc = owned(helper, "combat", "soldier", 4, 4);
		npc.setNoAi(true);
		net.minecraft.server.level.ServerPlayer player = helper.makeMockServerPlayerInLevel();
		npc.setOwnerName(player.getGameProfile().getName());
		player.setPos(npc.getX() + 1, npc.getY(), npc.getZ());
		java.util.List<CompoundTag> sent = new java.util.ArrayList<>();
		try {
			net.shadowmage.ancientwarfare.core.network.NetworkHandler.trackingSentForTests = (e, pkt) -> {
				if (e == npc && pkt instanceof net.shadowmage.ancientwarfare.core.network.PacketEntity entityPacket) {
					sent.add(entityPacket.packetData.copy());
				}
			};
			net.shadowmage.ancientwarfare.core.container.ContainerBase container = net.shadowmage.ancientwarfare.core.network.NetworkHandler
					.createContainerForTest(net.shadowmage.ancientwarfare.core.network.NetworkHandler.GUI_NPC_INVENTORY, player, npc.getId(), 0, 0);
			CompoundTag skin = new CompoundTag();
			skin.putString("skinTypeSelected", "player");
			skin.putString("playerName", "Skin_Tester");
			CompoundTag chosen = new CompoundTag();
			chosen.put("skinSettings", skin);
			container.handlePacketData(chosen);
			java.util.List<CompoundTag> skinPackets = sent.stream().filter(t -> t.contains(net.shadowmage.ancientwarfare.npc.skin.NpcSkinSettings.PACKET_TAG_NAME)).toList();
			check(helper, skinPackets.size() == 1, "the clients watching the NPC were sent " + skinPackets.size() + " skin updates");
			//a watching client's copy of the NPC takes it
			NpcCombat watched = (NpcCombat) npc.getType().create(helper.getLevel());
			watched.handlePacketData(skinPackets.get(0));
			check(helper, watched.getSkinSettings().getSkinType() == net.shadowmage.ancientwarfare.npc.skin.NpcSkinSettings.SkinType.PLAYER
					&& "Skin_Tester".equals(watched.getSkinSettings().getPlayerName()), "a watching client's NPC kept its old skin");
			//closing the screen with the skin unchanged sends nothing more
			sent.clear();
			container.removed(player);
			check(helper, sent.stream().noneMatch(t -> t.contains(net.shadowmage.ancientwarfare.npc.skin.NpcSkinSettings.PACKET_TAG_NAME)), "an unchanged skin was sent again");
		}
		finally {
			net.shadowmage.ancientwarfare.core.network.NetworkHandler.trackingSentForTests = null;
			npc.discard();
			helper.getLevel().getServer().getPlayerList().remove(player);
		}
		helper.succeed();
	}

	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 100)
	public static void npcInventoryPlayerSlotsAreVanilla(GameTestHelper helper) {
		if (net.shadowmage.ancientwarfare.gametest.GameTestSupport.skipMockServerPlayerTestWithEpicFight(helper, "npcInventoryPlayerSlotsAreVanilla")) {
			return;
		}
		floor(helper);
		NpcCombat npc = owned(helper, "combat", "soldier", 4, 4);
		npc.setNoAi(true);
		net.minecraft.server.level.ServerPlayer player = helper.makeMockServerPlayerInLevel();
		player.setPos(npc.getX() + 1, npc.getY(), npc.getZ());
		try {
			net.shadowmage.ancientwarfare.core.container.ContainerBase container = net.shadowmage.ancientwarfare.core.network.NetworkHandler.createContainerForTest(net.shadowmage.ancientwarfare.core.network.NetworkHandler.GUI_NPC_INVENTORY, player, npc.getId(), 0, 0);
			check(helper, container != null && container.playerSlots == 36, "the NPC inventory has the player's 36 slots");
			int first = container.slots.size() - 36;
			for (int i = first; i < container.slots.size(); i++) {
				net.minecraft.world.inventory.Slot slot = container.slots.get(i);
				check(helper, slot.getClass() == net.minecraft.world.inventory.Slot.class && slot.container == player.getInventory(),
						"slot " + i + " is a vanilla slot on the player's inventory: " + slot.getClass().getSimpleName());
			}
			check(helper, container.slots.get(first).getContainerSlot() == 0 && container.slots.get(first + 9).getContainerSlot() == 9,
					"the hotbar comes first, then the main inventory");
			player.getInventory().setItem(9, new ItemStack(Items.IRON_HELMET));
			container.quickMoveStack(player, first + 9);
			check(helper, player.getInventory().countItem(Items.IRON_HELMET) + (npc.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD).is(Items.IRON_HELMET) ? 1 : 0) == 1,
					"a shift-clicked helmet is neither lost nor copied");
			container.removed(player);
		}
		finally {
			npc.discard();
			helper.getLevel().getServer().getPlayerList().remove(player);
		}
		helper.succeed();
	}

	/*
	 * Repack puts the NPC's item into the player's inventory and the client sees it at once. The screen closes on the
	 * client as Repack is clicked, so a slot update sent through the NPC screen is dropped there; it must come through
	 * the player's own inventory menu. It goes to the first free slot (the off-hand counts); with no room it lands at
	 * the player's feet.
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 100)
	public static void npcRepackItemReachesClient(GameTestHelper helper) {
		if (net.shadowmage.ancientwarfare.gametest.GameTestSupport.skipMockServerPlayerTestWithEpicFight(helper, "npcRepackItemReachesClient")) {
			return;
		}
		floor(helper);
		net.minecraft.server.level.ServerPlayer player = helper.makeMockServerPlayerInLevel();
		NpcCombat npc = owned(helper, "combat", "soldier", 4, 4);
		NpcCombat second = owned(helper, "combat", "soldier", 6, 4);
		try {
			//1. empty inventory: the hand slot reaches the client through the inventory menu
			java.util.List<ItemStack> sent = repackAndTick(player, npc);
			check(helper, player.getInventory().getItem(0).getItem() instanceof net.shadowmage.ancientwarfare.npc.item.ItemNpcSpawner, "the NPC item is in the hand slot on the server");
			check(helper, sent.stream().anyMatch(s -> s.getItem() instanceof net.shadowmage.ancientwarfare.npc.item.ItemNpcSpawner),
					"the client was never sent the NPC item through the menu it has open (the player's inventory)");
			//2. full inventory: dropped at the player's feet, nothing in the inventory changed
			player.getInventory().clearContent();
			for (int i = 0; i < 36; i++) {
				player.getInventory().setItem(i, new ItemStack(Items.DIRT, 64));
			}
			player.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND, new ItemStack(Items.DIRT, 64)); //the item also goes to a free off-hand
			repackAndTick(player, second);
			check(helper, player.getInventory().countItem(Items.DIRT) == 37 * 64, "a full inventory kept its items");
			java.util.List<net.minecraft.world.entity.item.ItemEntity> dropped = helper.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
					player.getBoundingBox().inflate(3), e -> e.getItem().getItem() instanceof net.shadowmage.ancientwarfare.npc.item.ItemNpcSpawner);
			check(helper, dropped.size() == 1, "with a full inventory the NPC item lies at the player's feet: " + dropped.size());
			dropped.forEach(net.minecraft.world.entity.Entity::discard);
		}
		finally {
			npc.discard();
			second.discard();
			helper.getLevel().getServer().getPlayerList().remove(player);
		}
		helper.succeed();
	}

	/*
	 * Opens the NPC's inventory screen and clicks Repack; the client closes the screen as it does. Returns the stacks the
	 * client accepted through the player's inventory menu.
	 */
	private static java.util.List<ItemStack> repackAndTick(net.minecraft.server.level.ServerPlayer player, NpcBase npc) {
		npc.setNoAi(true);
		player.setPos(npc.getX() + 1, npc.getY(), npc.getZ());
		net.shadowmage.ancientwarfare.core.container.ContainerBase container = net.shadowmage.ancientwarfare.core.network.NetworkHandler
				.createContainerForTest(net.shadowmage.ancientwarfare.core.network.NetworkHandler.GUI_NPC_INVENTORY, player, npc.getId(), 0, 0);
		java.util.List<ItemStack> accepted = net.shadowmage.ancientwarfare.gametest.GameTestSupport.openForClientClose(player, container);
		CompoundTag repack = new CompoundTag();
		repack.putBoolean("repack", true);
		container.handlePacketData(repack);
		net.shadowmage.ancientwarfare.gametest.GameTestSupport.runAfterClientClose(player);
		return accepted;
	}

	/*
	 * The NPC's equipment slots follow one rule on every way in: a plain click, a right-click (one item, as Mouse
	 * Tweaks' drag sends), shift-click and the handler's insertItem (other mods). Armour slots take only armour for that
	 * slot; the hands take anything (as in 1.12). A Mouse Tweaks drag put one dirt into the off-hand where a plain click
	 * seemed refused; this records what each path does with the same items.
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 100, batch = "npcEquipmentRule")
	public static void npcEquipmentSlotsOneRule(GameTestHelper helper) {
		if (net.shadowmage.ancientwarfare.gametest.GameTestSupport.skipMockServerPlayerTestWithEpicFight(helper, "npcEquipmentSlotsOneRule")) {
			return;
		}
		floor(helper);
		NpcCombat npc = owned(helper, "combat", "soldier", 4, 4);
		npc.setNoAi(true);
		net.minecraft.server.level.ServerPlayer player = helper.makeMockServerPlayerInLevel();
		player.setPos(npc.getX() + 1, npc.getY(), npc.getZ());
		npc.setOwnerName(player.getGameProfile().getName());
		try {
			net.shadowmage.ancientwarfare.core.container.ContainerBase container = net.shadowmage.ancientwarfare.core.network.NetworkHandler.createContainerForTest(net.shadowmage.ancientwarfare.core.network.NetworkHandler.GUI_NPC_INVENTORY, player, npc.getId(), 0, 0);
			player.containerMenu = container;
			//the helmet slot (screen slot 5) refuses dirt on every path
			container.setCarried(new ItemStack(Items.DIRT, 5));
			container.clicked(5, 0, net.minecraft.world.inventory.ClickType.PICKUP, player);
			container.clicked(5, 1, net.minecraft.world.inventory.ClickType.PICKUP, player);
			check(helper, npc.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD).isEmpty() && container.getCarried().getCount() == 5, "the helmet slot refuses dirt by click and right-click");
			container.setCarried(ItemStack.EMPTY);
			net.shadowmage.ancientwarfare.npc.inventory.NpcEquipmentHandler handler = new net.shadowmage.ancientwarfare.npc.inventory.NpcEquipmentHandler(npc);
			check(helper, handler.insertItem(5, new ItemStack(Items.DIRT), false).getCount() == 1 && npc.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD).isEmpty(), "insertItem refuses dirt in the helmet slot too");
			check(helper, handler.insertItem(5, new ItemStack(Items.LEATHER_HELMET), false).isEmpty() && npc.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD).is(Items.LEATHER_HELMET), "and takes a helmet");
			//the off-hand: a plain click and a right-click do the same
			container.setCarried(new ItemStack(Items.DIRT, 5));
			container.clicked(1, 1, net.minecraft.world.inventory.ClickType.PICKUP, player);
			int afterRight = npc.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.OFFHAND).getCount();
			npc.setItemSlot(net.minecraft.world.entity.EquipmentSlot.OFFHAND, ItemStack.EMPTY);
			container.setCarried(new ItemStack(Items.DIRT, 5));
			container.clicked(1, 0, net.minecraft.world.inventory.ClickType.PICKUP, player);
			int afterPlain = npc.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.OFFHAND).getCount();
			net.shadowmage.ancientwarfare.AncientWarfare.LOG.info("NPC_OFFHAND_RULE right-click put {} dirt, a plain click put {} dirt (carried left {})", afterRight, afterPlain, container.getCarried().getCount());
			check(helper, afterRight == 1 && afterPlain == 5, "the off-hand takes dirt by a right-click (1) and by a plain click (5): " + afterRight + " / " + afterPlain);
			container.setCarried(ItemStack.EMPTY);
			container.removed(player);
		}
		finally {
			player.containerMenu = player.inventoryMenu;
			npc.discard();
			helper.getLevel().getServer().getPlayerList().remove(player);
		}
		helper.succeed();
	}

	/* with two town halls the first one learned stays the default home while it stands */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "twoTownHalls")
	public static void firstTownHallStaysHome(GameTestHelper helper) {
		floor(helper);
		helper.setBlock(new BlockPos(1, 2, 1), net.shadowmage.ancientwarfare.npc.init.AWNPCBlocks.TOWN_HALL.get());
		helper.setBlock(new BlockPos(12, 2, 12), net.shadowmage.ancientwarfare.npc.init.AWNPCBlocks.TOWN_HALL.get());
		BlockPos first = helper.absolutePos(new BlockPos(1, 2, 1));
		BlockPos nearer = helper.absolutePos(new BlockPos(12, 2, 12));
		NpcWorker npc = owned(helper, "worker", "miner", 11, 11);
		npc.setHomeSetByPlayer(false);
		npc.handleTownHallBroadcast(first);
		check(helper, first.equals(npc.getRestrictCenter()), "the first town hall learned is the default home");
		npc.handleTownHallBroadcast(nearer);
		check(helper, first.equals(npc.getRestrictCenter()), "a nearer town hall does not move the home: " + npc.getRestrictCenter());
		//addition: the first hall's range no longer reaches the NPC (as if repacked into another town)
		if (helper.getLevel().getBlockEntity(first) instanceof net.shadowmage.ancientwarfare.npc.tile.TileTownHall firstHall) {
			firstHall.setRange(2);
		}
		npc.handleTownHallBroadcast(nearer);
		check(helper, nearer.equals(npc.getRestrictCenter()), "the first hall's range no longer reaches it: the other town hall becomes home: " + npc.getRestrictCenter());
		helper.succeed();
	}

	/* after a promotion the look-at panel shows the kept levels ("Lv 0/20 (+10 kept)") */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "glance")
	public static void glanceShowsKeptLevels(GameTestHelper helper) {
		if (net.shadowmage.ancientwarfare.gametest.GameTestSupport.skipMockServerPlayerTestWithEpicFight(helper, "glanceShowsKeptLevels")) {
			return;
		}
		floor(helper);
		net.minecraft.server.level.ServerPlayer player = helper.makeMockServerPlayerInLevel();
		try {
			NpcWorker npc = owned(helper, "worker", "miner", 4, 4);
			npc.setOwner(player);
			java.util.function.Function<Component, String> key = c -> c.getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents t ? t.getKey() : "";
			check(helper, key.apply(net.shadowmage.ancientwarfare.npc.glance.GlanceLines.build(npc, player, false).lines().get(0)).equals("glance.npc.title"), "before a promotion: the plain title");
			npc.getLevelingStats().setLevel(npc.getLevelingStats().getMaxLevel());
			int before = npc.getLevelingStats().getLevel();
			net.shadowmage.ancientwarfare.npc.entity.NpcTiers.promote(npc);
			Component title = net.shadowmage.ancientwarfare.npc.glance.GlanceLines.build(npc, player, false).lines().get(0);
			check(helper, key.apply(title).equals("glance.npc.title_kept"), "after a promotion: the title with the kept levels, got " + key.apply(title));
			Object[] args = ((net.minecraft.network.chat.contents.TranslatableContents) title.getContents()).getArgs();
			check(helper, args[2].equals(0) && args[4].equals(npc.getLevelingStats().getBankedLevel()) && npc.getLevelingStats().getBankedLevel() >= before,
					"level 0 and the kept levels (" + before + " before promotion): args " + java.util.Arrays.toString(args));
			helper.succeed();
		}
		finally {
			helper.getLevel().getServer().getPlayerList().remove(player);
		}
	}

	/* the look-at panel answers someone who may not command the target only with a clear line of sight */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "glance")
	public static void glanceNeedsSightForStrangers(GameTestHelper helper) {
		if (net.shadowmage.ancientwarfare.gametest.GameTestSupport.skipMockServerPlayerTestWithEpicFight(helper, "glanceNeedsSightForStrangers")) {
			return;
		}
		floor(helper);
		net.minecraft.server.level.ServerPlayer player = helper.makeMockServerPlayerInLevel();
		try {
			Vec3 at = Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(2, 2, 8)));
			player.moveTo(at.x, at.y, at.z);
			NpcWorker strangers = owned(helper, "worker", "miner", 7, 8);
			strangers.setOwnerName("nobody_here_" + helper.getTick()); //not the viewer (mock players share one name)
			NpcWorker mine = owned(helper, "worker", "miner", 7, 10);
			mine.setOwner(player);
			java.util.function.Supplier<Boolean> askStranger = () -> {
				net.shadowmage.ancientwarfare.npc.glance.GlanceServer.forget(player.getUUID());
				return net.shadowmage.ancientwarfare.npc.glance.GlanceServer.answer(player, true, strangers.getId(), null, false).isPresent();
			};
			java.util.function.Supplier<Boolean> askMine = () -> {
				net.shadowmage.ancientwarfare.npc.glance.GlanceServer.forget(player.getUUID());
				return net.shadowmage.ancientwarfare.npc.glance.GlanceServer.answer(player, true, mine.getId(), null, false).isPresent();
			};
			check(helper, askStranger.get(), "a stranger's NPC in plain sight is answered (line 1 only)");
			check(helper, askMine.get(), "my NPC in plain sight is answered");
			for (int y = 2; y <= 5; y++) {
				for (int z = 6; z <= 12; z++) {
					helper.setBlock(new BlockPos(5, y, z), Blocks.STONE); //a wall between the viewer and both NPCs
				}
			}
			check(helper, !askStranger.get(), "a stranger's NPC behind a wall gets no answer");
			check(helper, askMine.get(), "my own NPC behind a wall is still answered (owners and team as before)");
			helper.succeed();
		}
		finally {
			helper.getLevel().getServer().getPlayerList().remove(player);
		}
	}

	/* the look-at panel names what a worksite skips because another mod's code threw */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "glance")
	public static void glanceShowsSkipNotice(GameTestHelper helper) {
		if (net.shadowmage.ancientwarfare.gametest.GameTestSupport.skipMockServerPlayerTestWithEpicFight(helper, "glanceShowsSkipNotice")) {
			return;
		}
		floor(helper);
		net.minecraft.server.level.ServerPlayer player = helper.makeMockServerPlayerInLevel();
		try {
			BlockPos sitePos = new BlockPos(2, 2, 2);
			helper.setBlock(sitePos, net.shadowmage.ancientwarfare.automation.init.AWAutomationBlocks.CROP_FARM.get());
			net.shadowmage.ancientwarfare.automation.tile.worksite.cropfarm.WorkSiteCropFarm farm = helper.getBlockEntity(sitePos);
			farm.setOwner(player);
			BlockPos crop = helper.absolutePos(new BlockPos(5, 2, 5));
			helper.getLevel().setBlockAndUpdate(crop, Blocks.WHEAT.defaultBlockState());
			farm.getForeignBlockGuard().run(helper.getLevel(), crop, "a GameTest", () -> {
				throw new IllegalStateException("GameTest: a stand-in for another mod's broken crop");
			});
			java.util.function.Function<Component, String> key = c -> c.getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents t ? t.getKey() : "";
			java.util.function.Function<Component, String> argKey = c -> c.getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents t && t.getArgs().length > 0 && t.getArgs()[0] instanceof Component a0 ? key.apply(a0) : "";
			java.util.List<Component> shortView = net.shadowmage.ancientwarfare.npc.glance.GlanceLines.build(farm, player, false).lines();
			java.util.List<Component> detail = net.shadowmage.ancientwarfare.npc.glance.GlanceLines.build(farm, player, true).lines();
			check(helper, shortView.size() > 1 && argKey.apply(shortView.get(1)).equals("guistrings.automation.status.skipping_foreign.block"), "the Status line says skipping: " + (shortView.size() > 1 ? shortView.get(1).getString() : "-"));
			check(helper, detail.stream().anyMatch(l -> key.apply(l).equals("glance.site.skipping")), "the detail view has the skipping line: " + detail.stream().map(Component::getString).toList());
			check(helper, shortView.stream().noneMatch(l -> key.apply(l).equals("glance.site.skipping")), "the short view has no extra line");
			helper.succeed();
		}
		finally {
			helper.getLevel().getServer().getPlayerList().remove(player);
		}
	}

	/* UI prototype (ui-explore): the look-at panel's server rules and the idle-reason order */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "glance")
	public static void glanceServerRules(GameTestHelper helper) {
		if (net.shadowmage.ancientwarfare.gametest.GameTestSupport.skipMockServerPlayerTestWithEpicFight(helper, "glanceServerRules")) {
			return;
		}
		floor(helper);
		net.minecraft.server.level.ServerPlayer player = helper.makeMockServerPlayerInLevel();
		try {
			Vec3 at = Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(2, 2, 2)));
			player.moveTo(at.x, at.y, at.z);
			NpcWorker mine = owned(helper, "worker", "miner", 4, 2);
			mine.setOwner(player);
			NpcWorker strangers = owned(helper, "worker", "miner", 6, 2);
			strangers.setOwnerName("nobody_here_" + helper.getTick()); //not the viewer (mock players share one name)
			net.shadowmage.ancientwarfare.npc.glance.GlanceServer.forget(player.getUUID());
			var full = net.shadowmage.ancientwarfare.npc.glance.GlanceServer.answer(player, true, mine.getId(), BlockPos.ZERO, true);
			check(helper, full.isPresent() && full.get().getLines().size() >= 3, "the owner gets the full panel: " + full.map(p -> p.getLines().size()).orElse(-1));
			check(helper, net.shadowmage.ancientwarfare.npc.glance.GlanceServer.answer(player, true, strangers.getId(), BlockPos.ZERO, true).isEmpty(), "a second request within 5 ticks gets no answer");
			net.shadowmage.ancientwarfare.npc.glance.GlanceServer.forget(player.getUUID());
			var stranger = net.shadowmage.ancientwarfare.npc.glance.GlanceServer.answer(player, true, strangers.getId(), BlockPos.ZERO, true);
			check(helper, stranger.isPresent() && stranger.get().getLines().size() == 1, "a stranger's NPC: line 1 only, got " + stranger.map(p -> p.getLines().size()).orElse(-1));
			NpcWorker far = owned(helper, "worker", "miner", 14, 14);
			far.setOwner(player);
			far.moveTo(far.getX() + 20, far.getY(), far.getZ());
			net.shadowmage.ancientwarfare.npc.glance.GlanceServer.forget(player.getUUID());
			check(helper, net.shadowmage.ancientwarfare.npc.glance.GlanceServer.answer(player, true, far.getId(), BlockPos.ZERO, false).isEmpty(), "a target 20 blocks away is refused");
			//idle reasons, in a fixed order
			check(helper, net.shadowmage.ancientwarfare.npc.glance.GlanceLines.doingKey(new net.shadowmage.ancientwarfare.npc.glance.GlanceLines.Flags(true, true, true, true, true, true, true, true, true, true, true)).equals("glance.npc.asleep"), "asleep comes first");
			check(helper, net.shadowmage.ancientwarfare.npc.glance.GlanceLines.doingKey(new net.shadowmage.ancientwarfare.npc.glance.GlanceLines.Flags(false, false, false, true, true, true, false, false, false, true, false)).equals("glance.npc.hungry"), "hungry before following and working");
			check(helper, net.shadowmage.ancientwarfare.npc.glance.GlanceLines.doingKey(new net.shadowmage.ancientwarfare.npc.glance.GlanceLines.Flags(false, false, false, false, false, false, true, false, true, true, false)).equals("glance.npc.site_idle"), "assigned site not working");
			check(helper, net.shadowmage.ancientwarfare.npc.glance.GlanceLines.doingKey(new net.shadowmage.ancientwarfare.npc.glance.GlanceLines.Flags(false, false, false, false, false, false, true, true, true, true, false)).equals("glance.npc.site_idle"), "site status before another dimension");
			check(helper, net.shadowmage.ancientwarfare.npc.glance.GlanceLines.doingKey(new net.shadowmage.ancientwarfare.npc.glance.GlanceLines.Flags(false, false, false, false, false, false, true, true, false, true, false)).equals("glance.npc.site_elsewhere"), "another dimension before no worksite");
			check(helper, net.shadowmage.ancientwarfare.npc.glance.GlanceLines.doingKey(new net.shadowmage.ancientwarfare.npc.glance.GlanceLines.Flags(false, false, false, false, false, false, false, false, false, true, false)).equals("glance.npc.no_worksite"), "a worker with nothing: no worksite in range");
			//combat NPCs: fighting first, then a combat order, going back, guarding a home, no orders
			check(helper, net.shadowmage.ancientwarfare.npc.glance.GlanceLines.combatKey(true, true, true, true, true).equals("glance.npc.combat.fighting"), "fighting comes first");
			check(helper, net.shadowmage.ancientwarfare.npc.glance.GlanceLines.combatKey(false, false, true, true, true).equals("glance.npc.combat.patrolling"), "a combat order before going home");
			check(helper, net.shadowmage.ancientwarfare.npc.glance.GlanceLines.combatKey(false, false, true, false, true).equals("glance.npc.combat.returning"), "going back to its post");
			check(helper, net.shadowmage.ancientwarfare.npc.glance.GlanceLines.combatKey(false, false, false, false, true, true).equals("glance.npc.combat.away"), "far from its home and not walking back: away from its post");
			check(helper, net.shadowmage.ancientwarfare.npc.glance.GlanceLines.combatKey(false, false, true, false, true, true).equals("glance.npc.combat.returning"), "far and walking back: going back to its post");
			check(helper, net.shadowmage.ancientwarfare.npc.glance.GlanceLines.combatKey(false, false, false, false, true).equals("glance.npc.combat.guarding"), "a home: guarding its post");
			check(helper, net.shadowmage.ancientwarfare.npc.glance.GlanceLines.combatKey(false, false, false, false, false).equals("glance.npc.combat.no_orders"), "no home, no order: no orders");
			helper.succeed();
		}
		finally {
			helper.getLevel().getServer().getPlayerList().remove(player);
		}
	}

	/*
	 * UI prototype (ui-explore), the X command screen: the greying rule (every mode x target kind x worksite or not x
	 * selection empty or not), and each mode sends the same command the Z switch sent before it was moved into
	 * BatonCommands (the table below is the old switch, ItemCommandBaton before ui-explore).
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE)
	public static void batonScreenRules(GameTestHelper helper) {
		BatonMode[] modes = BatonMode.values();
		TargetKind[] kinds = TargetKind.values();
		int checked = 0;
		for (BatonMode mode : modes) {
			for (TargetKind kind : kinds) {
				//the old Z switch, written out
				CommandType old = switch (mode) {
					case CLEAR_COMMAND -> CommandType.CLEAR_COMMAND;
					case ATTACK -> kind == TargetKind.NONE ? null : kind == TargetKind.ENTITY ? CommandType.ATTACK : CommandType.ATTACK_AREA;
					case MOVE -> kind == TargetKind.NONE ? null : kind == TargetKind.ENTITY ? CommandType.GUARD : CommandType.MOVE;
					case SET_HOME -> kind == TargetKind.BLOCK ? CommandType.SET_HOME : null;
					//changed on purpose: they need no aim any more (the server never used the target), like Follow me
					case CLEAR_HOME -> CommandType.CLEAR_HOME;
					case SET_UPKEEP -> kind == TargetKind.BLOCK ? CommandType.SET_UPKEEP : null;
					case CLEAR_UPKEEP -> CommandType.CLEAR_UPKEEP;
					case ASSIGN_WORKSITE -> kind == TargetKind.BLOCK ? CommandType.ASSIGN_WORKSITE : null;
					case CLEAR_WORKSITE -> CommandType.CLEAR_WORKSITE;
					case FOLLOW_ME -> CommandType.FOLLOW_ME;
					case STOP_FOLLOWING -> CommandType.STOP_FOLLOWING;
				};
				check(helper, BatonCommands.commandFor(mode, kind) == old, mode + " on " + kind + ": " + BatonCommands.commandFor(mode, kind) + ", the Z switch sent " + old);
				for (boolean worksite : new boolean[] {false, true}) {
					if (worksite && kind != TargetKind.BLOCK) {
						continue;
					}
					check(helper, "guistrings.npc.baton.screen.grey.select_first".equals(BatonCommands.greyReason(mode, kind, worksite, 0)), mode + " with nothing selected is greyed");
					String reason = BatonCommands.greyReason(mode, kind, worksite, 4);
					boolean expectEnabled = old != null && (mode != BatonMode.ASSIGN_WORKSITE || worksite);
					check(helper, (reason == null) == expectEnabled, mode + " on " + kind + (worksite ? " (worksite)" : "") + ": " + reason);
					checked++;
				}
			}
		}
		check(helper, "guistrings.npc.baton.screen.grey.aim_worksite".equals(BatonCommands.greyReason(BatonMode.ASSIGN_WORKSITE, TargetKind.BLOCK, false, 3)), "assign on a plain block: aim at a worksite");
		check(helper, "guistrings.npc.baton.screen.grey.aim_block".equals(BatonCommands.greyReason(BatonMode.SET_HOME, TargetKind.NONE, false, 3)), "set home with nothing aimed at: aim at a block");
		check(helper, "guistrings.npc.baton.screen.grey.block_only".equals(BatonCommands.greyReason(BatonMode.SET_UPKEEP, TargetKind.ENTITY, false, 3)), "set upkeep on a creature: aim at a block");
		check(helper, "guistrings.npc.baton.screen.grey.aim_any".equals(BatonCommands.greyReason(BatonMode.ATTACK, TargetKind.NONE, false, 3)), "attack with nothing aimed at: aim at something");
		net.shadowmage.ancientwarfare.AncientWarfare.LOG.info("BATON_SCREEN_RULES: {} mode/target/worksite cases checked", checked);
		helper.succeed();
	}

	/* the baton command path on the server (the player's selection, the chat line) */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE)
	public static void batonAssignCommand(GameTestHelper helper) {
		if (net.shadowmage.ancientwarfare.gametest.GameTestSupport.skipMockServerPlayerTestWithEpicFight(helper, "batonAssignCommand")) {
			return;
		}
		floor(helper);
		TestWorkSite site = assignSite(helper, 8, 8);
		net.minecraft.server.level.ServerPlayer player = helper.makeMockServerPlayerInLevel();
		try {
			NpcWorker miner = owned(helper, "worker", "miner", 2, 2);
			miner.setOwnerName(player.getGameProfile().getName());
			List<Entity> selected = List.of(miner);
			net.shadowmage.ancientwarfare.npc.npc_command.NpcCommand.handleWorksiteCommand(player, net.shadowmage.ancientwarfare.npc.npc_command.NpcCommand.CommandType.ASSIGN_WORKSITE, helper.absolutePos(new BlockPos(3, 2, 3)), selected);
			check(helper, miner.getAssignedWorksite() == null, "a block that is not a worksite assigns nothing");
			net.shadowmage.ancientwarfare.npc.npc_command.NpcCommand.handleWorksiteCommand(player, net.shadowmage.ancientwarfare.npc.npc_command.NpcCommand.CommandType.ASSIGN_WORKSITE, site.getBlockPos(), selected);
			check(helper, site.getBlockPos().equals(miner.getAssignedWorksite()), "the baton assigns the selected worker");
			net.shadowmage.ancientwarfare.npc.npc_command.NpcCommand.handleWorksiteCommand(player, net.shadowmage.ancientwarfare.npc.npc_command.NpcCommand.CommandType.CLEAR_WORKSITE, BlockPos.ZERO, selected);
			check(helper, miner.getAssignedWorksite() == null, "the baton clears it");
			helper.succeed();
		}
		finally {
			helper.getLevel().getServer().getPlayerList().remove(player);
		}
	}

	/*
	 * Minimal work site (the automation module is not part of this checkout): always has work, counts the energy
	 * workers add. Placed as the block entity of a barrel.
	 */
	public static class TestWorkSite extends BarrelBlockEntity implements IWorkSite {
		public double workDone = 0;
		private Owner owner = Owner.EMPTY;

		public TestWorkSite(BlockPos pos, BlockState state) {
			super(pos, state);
		}

		@Override
		public boolean hasWork() {
			return true;
		}

		@Override
		public void addEnergyFromWorker(IWorker worker) {
			workDone += worker.getWorkEffectiveness(getWorkType());
		}

		@Override
		public void addEnergyFromPlayer(Player player) {
			workDone += 1;
		}

		@Override
		public WorkType getWorkType() {
			return WorkType.MINING;
		}

		@Nullable
		@Override
		public Team getTeam() {
			return null;
		}

		@Override
		public Set<WorksiteUpgrade> getUpgrades() {
			return Collections.emptySet();
		}

		@Override
		public Set<WorksiteUpgrade> getValidUpgrades() {
			return Collections.emptySet();
		}

		@Override
		public void addUpgrade(WorksiteUpgrade upgrade) {
		}

		@Override
		public void removeUpgrade(WorksiteUpgrade upgrade) {
		}

		@Override
		public double getMaxTorque(@Nullable Direction from) {
			return 1000;
		}

		@Override
		public double getTorqueStored(@Nullable Direction from) {
			return workDone;
		}

		@Override
		public double addTorque(@Nullable Direction from, double energy) {
			workDone += energy;
			return energy;
		}

		@Override
		public double drainTorque(Direction from, double energy) {
			return 0;
		}

		@Override
		public double getMaxTorqueOutput(Direction from) {
			return 0;
		}

		@Override
		public double getMaxTorqueInput(@Nullable Direction from) {
			return 1000;
		}

		@Override
		public boolean canOutputTorque(Direction from) {
			return false;
		}

		@Override
		public boolean canInputTorque(Direction from) {
			return true;
		}

		@Override
		public boolean useOutputRotation(@Nullable Direction from) {
			return false;
		}

		@Override
		public float getClientOutputRotation(Direction from, float delta) {
			return 0;
		}

		@Override
		public void onBlockBroken(BlockState state) {
		}

		@Override
		public void setOwner(Player player) {
			owner = new Owner(player);
		}

		@Override
		public void setOwner(Owner owner) {
			this.owner = owner;
		}

		@Override
		public Owner getOwner() {
			return owner;
		}

		@Override
		public boolean isOwner(Player player) {
			return owner.isOwnerOrSameTeamOrFriend(player);
		}
	}

	/* 1.12 ids / stack NBT in the shipped faction trade lists become real 1.21.1 stacks */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE)
	public static void factionTradeListsUseComponents(GameTestHelper helper) {
		java.util.Map<String, net.shadowmage.ancientwarfare.npc.registry.FactionTradeListTemplate> defaults = net.shadowmage.ancientwarfare.npc.registry.FactionTradeListRegistry.getDefaults();
		if (defaults.isEmpty()) {
			helper.fail("no faction trade lists loaded");
		}
		StringBuilder all = new StringBuilder();
		int trades = 0;
		for (net.shadowmage.ancientwarfare.npc.registry.FactionTradeListTemplate template : defaults.values()) {
			trades += template.getTrades().size();
			all.append(template.toTradeList().serializeNBT());
		}
		String data = all.toString();
		if (trades < 100) {
			helper.fail("only " + trades + " faction trades loaded");
		}
		if (!data.contains("_spawn_egg")) {
			helper.fail("no spawn egg outputs in the trade lists");
		}
		if (!data.contains("minecraft:enchantments")) {
			helper.fail("no enchanted outputs in the trade lists");
		}
		if (!data.contains("minecraft:custom_name") || !data.contains("minecraft:potion_contents")) {
			helper.fail("custom names / potions were not translated");
		}
		if (!data.contains("minecraft:dyed_color") || !data.contains("minecraft:banner_patterns")) {
			helper.fail("leather dye colour / banner patterns were not translated");
		}
		if (data.contains(net.shadowmage.ancientwarfare.core.util.parsing.LegacyStackNbt.LEGACY_ENCH_KEY) || data.contains("ench:[")) {
			helper.fail("untranslated legacy enchantment data left in the trade lists");
		}
		helper.succeed();
	}

	/*
	 * a running npc task must not be updated on a tick where its continue condition fails
	 * (1.12 checked the condition every tick; vanilla 1.21.1 only every second tick). The condition is dropped on an
	 * odd and on an even game tick so that one of the two falls on a tick without a vanilla check.
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE)
	public static void runningTaskIsNotUpdatedAfterItsConditionFails(GameTestHelper helper) {
		floor(helper);
		boolean[] valid = {true};
		int[] updates = {0};
		int[] updatesWhileInvalid = {0};
		NpcBase npc = owned(helper, "worker", "farmer", 4, 4);
		npc.goalSelector.addGoal(0, new net.shadowmage.ancientwarfare.npc.ai.NpcAI<NpcBase>(npc) {
			@Override
			public boolean canUse() {
				return valid[0];
			}

			@Override
			public void updateTask() {
				updates[0]++;
				if (!valid[0]) {
					updatesWhileInvalid[0]++;
				}
			}
		});
		helper.runAtTickTime(21, () -> valid[0] = false);
		helper.runAtTickTime(25, () -> valid[0] = true);
		helper.runAtTickTime(34, () -> valid[0] = false);
		helper.runAtTickTime(45, () -> {
			check(helper, updates[0] > 10, "test task never ran (" + updates[0] + " updates)");
			check(helper, updatesWhileInvalid[0] == 0, "task was updated " + updatesWhileInvalid[0] + " time(s) after its condition failed");
			helper.succeed();
		});
	}

	/*
	 * Improvement over 1.12 (config improvements.reuse_paths): two workers walk to a work site each, one with the
	 * original behaviour and one that keeps its path. Both must arrive and work; the improved one must have searched
	 * far fewer paths.
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 600)
	public static void improvementWalkingNpcKeepsItsPath(GameTestHelper helper) {
		floor(helper);
		ServerLevel level = helper.getLevel();
		NpcWorker[] npcs = new NpcWorker[2];
		TestWorkSite[] sites = new TestWorkSite[2];
		for (int i = 0; i < 2; i++) {
			BlockPos sitePos = new BlockPos(14, 2, 3 + i * 9);
			helper.setBlock(sitePos, Blocks.BARREL);
			BlockPos absSite = helper.absolutePos(sitePos);
			sites[i] = new TestWorkSite(absSite, level.getBlockState(absSite));
			level.setBlockEntity(sites[i]);
			npcs[i] = owned(helper, "worker", "miner", 1, 3 + i * 9);
			((net.shadowmage.ancientwarfare.npc.ai.NpcNavigator) npcs[i].getNavigation()).reusePaths = i == 1;
			ItemStack orders = new ItemStack(AWNPCItems.WORK_ORDER.get());
			WorkOrder order = WorkOrder.getWorkOrder(orders);
			check(helper, order.addWorkPosition(level, absSite), "work position is added");
			order.write(orders);
			npcs[i].setItemStackToSlot(NpcBase.ORDER_SLOT, orders);
		}
		helper.succeedWhen(() -> {
			require(sites[0].workDone > 0 && sites[1].workDone > 0, "both workers reached their site and worked");
			int original = ((net.shadowmage.ancientwarfare.npc.ai.NpcNavigator) npcs[0].getNavigation()).pathsCalculated;
			int improved = ((net.shadowmage.ancientwarfare.npc.ai.NpcNavigator) npcs[1].getNavigation()).pathsCalculated;
			check(helper, improved * 4 < original, "the path keeping worker searched " + improved + " paths, the original one " + original);
		});
	}

	/*
	 * Improvement over 1.12 (config improvements.skip_unreachable_worksites): the closest worksite sits on a pillar
	 * out of reach, a second one stands on the ground a little further away. The worker gives the first one up and
	 * works at the second (1.12: it stands below the pillar forever).
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 1200)
	public static void improvementWorkerSkipsUnreachableWorksite(GameTestHelper helper) {
		floor(helper);
		ServerLevel level = helper.getLevel();
		TestWorkSite[] sites = new TestWorkSite[2];
		BlockPos[] positions = {new BlockPos(4, 11, 8), new BlockPos(13, 2, 8)};
		for (int y = 2; y < 11; y++) {
			helper.setBlock(new BlockPos(4, y, 8), Blocks.STONE);
		}
		for (int i = 0; i < 2; i++) {
			helper.setBlock(positions[i], Blocks.BARREL);
			BlockPos abs = helper.absolutePos(positions[i]);
			sites[i] = new TestWorkSite(abs, level.getBlockState(abs));
			level.setBlockEntity(sites[i]);
		}
		NpcWorker npc = owned(helper, "worker", "miner", 2, 8);
		helper.succeedWhen(() -> {
			require(sites[1].workDone > 0, "the worker reached the second worksite and worked (work target " + npc.autoWorkTarget + ")");
			check(helper, sites[0].workDone == 0, "the worksite on the pillar cannot have been worked");
		});
	}

	/*
	 * Improvement over 1.12 (config improvements.medic_heals_worst_first): a lightly wounded soldier stands next to
	 * the medic, a badly wounded one further away. The badly wounded one is healed first (1.12: the nearest one).
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 400)
	public static void improvementMedicHealsWorstWoundedFirst(GameTestHelper helper) {
		floor(helper);
		NpcCombat near = owned(helper, "combat", "soldier", 10, 8);
		NpcCombat far = owned(helper, "combat", "soldier", 3, 8);
		near.setNoAi(true);
		far.setNoAi(true);
		float nearHealth = near.getMaxHealth() * 0.75f;
		float farHealth = far.getMaxHealth() * 0.2f;
		near.setHealth(nearHealth);
		far.setHealth(farHealth);
		NpcCombat medic = owned(helper, "combat", "medic", 8, 8);
		check(helper, "medic".equals(medic.getNpcSubType()), "the medic sub type was created");
		helper.succeedWhen(() -> {
			require(far.getHealth() > farHealth, "the badly wounded soldier was healed");
			check(helper, near.getHealth() <= nearHealth, "the lightly wounded soldier next to the medic was healed first (" + near.getHealth() + ")");
		});
	}

	/*
	 * Improvement over 1.12 (config improvements.medic_heal_scales): a medic heals 0.5 per try at tier 1 level 0, and
	 * more with level and tier exactly as damage grows (1 + level x npc_level_damage_multiplier, tier step); off: 0.5.
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 100)
	public static void improvementMedicHealScalesWithLevelAndTier(GameTestHelper helper) {
		floor(helper);
		NpcCombat medic = owned(helper, "combat", "medic", 8, 8);
		medic.setNoAi(true);
		boolean saved = AWNPCStatics.improvedMedicHealScales;
		try {
			AWNPCStatics.improvedMedicHealScales = true;
			float base = net.shadowmage.ancientwarfare.npc.ai.NpcAIMedicBase.healPerTry(medic);
			check(helper, Math.abs(base - 0.5f) < 1e-4, "tier 1 level 0 heals 0.5 per try (" + base + ")");
			medic.setTier(4);
			medic.getLevelingStats().setLevel(10);
			int level = medic.getLevelingStats().getEffectiveLevel();
			double expected = 0.5 * (1 + level * AWNPCStatics.npcLevelDamageMultiplier) * net.shadowmage.ancientwarfare.npc.entity.NpcTiers.getStepMultiplier(4);
			float scaled = net.shadowmage.ancientwarfare.npc.ai.NpcAIMedicBase.healPerTry(medic);
			check(helper, Math.abs(scaled - expected) < 1e-3 && scaled > base, "tier 4 level " + level + " heals " + scaled + " per try (expected " + expected + ")");
			AWNPCStatics.improvedMedicHealScales = false;
			check(helper, net.shadowmage.ancientwarfare.npc.ai.NpcAIMedicBase.healPerTry(medic) == 0.5f, "with the switch off a medic heals 0.5, as in 1.12");
		}
		finally {
			AWNPCStatics.improvedMedicHealScales = saved;
		}
		helper.succeed();
	}

	/*
	 * Improvement over 1.12 (config improvements.medic_stays_near; in a play test a medic left its wounded to chase a
	 * zombie 30 blocks away): a wounded soldier stands next to the medic (which holds an axe, as in that play test), a
	 * zombie 12 blocks away is given to it as its target (as an alarm, its owner's attacker or a call for help would).
	 * The soldier is healed and the medic does not leave. With the switch off the medic runs to the zombie (checked once
	 * with the default turned off).
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 400)
	public static void improvementMedicStaysWithTheWounded(GameTestHelper helper) {
		floor(helper);
		for (int x = 6; x <= 10; x++) {
			for (int z = 16; z <= 22; z++) {
				helper.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
			}
		}
		NpcCombat wounded = owned(helper, "combat", "soldier", 9, 8);
		wounded.setNoAi(true);
		float hurt = wounded.getMaxHealth() * 0.2f;
		wounded.setHealth(hurt);
		net.minecraft.world.entity.monster.Zombie zombie = net.minecraft.world.entity.EntityType.ZOMBIE.create(helper.getLevel());
		zombie.setNoAi(true);
		zombie.setPersistenceRequired();
		place(helper, zombie, 8, 20);
		NpcCombat medic = owned(helper, "combat", "medic", 8, 8);
		medic.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_AXE));
		check(helper, "medic".equals(medic.getNpcSubType()), "the medic sub type was created");
		Vec3 start = medic.position();
		double[] farthest = {0};
		helper.onEachTick(() -> farthest[0] = Math.max(farthest[0], medic.position().distanceTo(start)));
		helper.runAfterDelay(5, () -> medic.setTarget(zombie));
		helper.runAfterDelay(300, () -> {
			check(helper, wounded.getHealth() > hurt, "the wounded soldier was healed (" + wounded.getHealth() + " > " + hurt + ")");
			check(helper, farthest[0] < 5, "the medic stayed with the wounded (went at most " + farthest[0] + " blocks)");
			helper.succeed();
		});
	}

	/*
	 * Medic fix: a medic healing a patient still fights back. A zombie next to it
	 * hits it while it heals; the medic hits the zombie.
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 400)
	public static void improvementMedicFightsBackWhileHealing(GameTestHelper helper) {
		floor(helper);
		NpcCombat wounded = owned(helper, "combat", "soldier", 9, 8);
		wounded.setNoAi(true);
		wounded.setHealth(wounded.getMaxHealth() * 0.2f);
		net.minecraft.world.entity.monster.Zombie zombie = net.minecraft.world.entity.EntityType.ZOMBIE.create(helper.getLevel());
		zombie.setNoAi(true);
		zombie.setPersistenceRequired();
		place(helper, zombie, 7, 8);
		float zombieFull = zombie.getHealth();
		NpcCombat medic = owned(helper, "combat", "medic", 8, 8);
		medic.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_AXE));
		//hit it only once it is healing (before that its combat goal would answer anyway)
		boolean[] attacked = {false};
		helper.onEachTick(() -> {
			if (!attacked[0] && wounded.getHealth() > wounded.getMaxHealth() * 0.2f + 0.4f) {
				attacked[0] = true;
				medic.setTarget(zombie);
				medic.hurt(helper.getLevel().damageSources().mobAttack(zombie), 1);
			} else if (attacked[0] && medic.tickCount % 40 == 0) {
				medic.hurt(helper.getLevel().damageSources().mobAttack(zombie), 1);
			}
		});
		helper.succeedWhen(() -> {
			require(attacked[0], "the medic started healing");
			require(zombie.getHealth() < zombieFull, "the medic hit the zombie that hits it while it was healing (zombie " + zombie.getHealth() + ")");
		});
	}

	/*
	 * Medic fix: "follow me" comes before healing. A medic following its leader does
	 * not walk off to a wounded ally far from the leader.
	 */
	//its own batch: its mock player lives 300 ticks and the baton tests find players by the same mock name
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 400, batch = "medicLeader")
	public static void improvementMedicStaysWithItsLeader(GameTestHelper helper) {
		if (net.shadowmage.ancientwarfare.gametest.GameTestSupport.skipMockServerPlayerTestWithEpicFight(helper, "improvementMedicStaysWithItsLeader")) {
			return;
		}
		floor(helper);
		//a medic follows only a player who may command it (NpcBase.setFollowingEntity)
		net.minecraft.server.level.ServerPlayer leader = helper.makeMockServerPlayerInLevel();
		Vec3 at = Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(3, 2, 3)));
		leader.moveTo(at.x, at.y, at.z, 0, 0);
		NpcCombat wounded = owned(helper, "combat", "soldier", 13, 13);
		wounded.setNoAi(true);
		wounded.setHealth(wounded.getMaxHealth() * 0.2f);
		NpcCombat medic = owned(helper, "combat", "medic", 4, 3);
		medic.setOwnerName(leader.getName().getString());
		medic.setFollowingEntity(leader);
		check(helper, medic.getFollowingEntity() == leader, "the medic follows the player");
		double[] farthest = {0};
		helper.onEachTick(() -> farthest[0] = Math.max(farthest[0], medic.distanceTo(leader)));
		helper.runAfterDelay(300, () -> {
			helper.getLevel().getServer().getPlayerList().remove(leader);
			check(helper, farthest[0] < 5, "the following medic stayed by its leader (at most " + farthest[0] + " blocks away)");
			helper.succeed();
		});
	}

	/*
	 * Improvement (config improvements.medic_stays_near): a following medic heals a
	 * patient next to its player; when the player walks away, the medic leaves that patient and comes along.
	 * Without the leader check in NpcAIMedicBase.canUse a patient once chosen stayed the patient until healed.
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 400, batch = "medicLeaderMoves")
	public static void improvementMedicLeavesPatientWhenLeaderMoves(GameTestHelper helper) {
		if (net.shadowmage.ancientwarfare.gametest.GameTestSupport.skipMockServerPlayerTestWithEpicFight(helper, "improvementMedicLeavesPatientWhenLeaderMoves")) {
			return;
		}
		floor(helper);
		net.minecraft.server.level.ServerPlayer leader = helper.makeMockServerPlayerInLevel();
		Vec3 at = Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(2, 2, 2)));
		leader.moveTo(at.x, at.y, at.z, 0, 0);
		NpcCombat wounded = owned(helper, "combat", "soldier", 3, 2);
		wounded.setOwnerName(leader.getName().getString()); //the medic's own side, not an enemy to it
		wounded.setNoAi(true);
		wounded.setHealth(wounded.getMaxHealth() * 0.2f);
		float startHealth = wounded.getHealth();
		NpcCombat medic = owned(helper, "combat", "medic", 2, 4);
		medic.setOwnerName(leader.getName().getString());
		medic.setFollowingEntity(leader);
		check(helper, medic.getFollowingEntity() == leader, "the medic follows the player");
		helper.runAfterDelay(80, () -> {
			//a failed check ends the test here: the mock player must not outlive it (the baton tests look players up by name)
			boolean healing = wounded.getHealth() > startHealth;
			boolean stillHurt = wounded.getHealth() < wounded.getMaxHealth() * 0.6f;
			if (!healing || !stillHurt) {
				helper.getLevel().getServer().getPlayerList().remove(leader);
			}
			check(helper, healing, "the medic heals the patient next to its player (health " + startHealth + " -> " + wounded.getHealth() + ")");
			check(helper, stillHurt, "the patient still needs healing when the player leaves (health " + wounded.getHealth() + ")");
			Vec3 away = Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(14, 2, 14)));
			leader.moveTo(away.x, away.y, away.z, 0, 0);
		});
		helper.runAfterDelay(260, () -> {
			double toLeader = medic.distanceTo(leader);
			helper.getLevel().getServer().getPlayerList().remove(leader);
			check(helper, toLeader < 6, "the medic left the patient and came after its player (" + toLeader + " blocks from it, patient health " + wounded.getHealth() + ")");
			helper.succeed();
		});
	}

	/*
	 * Improvement over 1.12 (config improvements.npc_level_editor): the creative controls screen sets the level of an
	 * npc. The data the screen sends goes to the server container of a creative player; level, attack damage and health
	 * follow. The same data from a survival player, or with the switch off, changes nothing.
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 100)
	public static void improvementCreativeLevelEditor(GameTestHelper helper) {
		if (net.shadowmage.ancientwarfare.gametest.GameTestSupport.skipMockServerPlayerTestWithEpicFight(helper, "improvementCreativeLevelEditor")) {
			return;
		}
		floor(helper);
		NpcCombat npc = owned(helper, "combat", "soldier", 4, 4);
		npc.setNoAi(true);
		net.minecraft.server.level.ServerPlayer player = helper.makeMockServerPlayerInLevel();
		player.setPos(npc.getX() + 1, npc.getY(), npc.getZ());
		Player survival = helper.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
		boolean saved = AWNPCStatics.improvedNpcLevelEditor;
		try {
			AWNPCStatics.improvedNpcLevelEditor = true;
			check(helper, player.isCreative() && !survival.isCreative(), "one creative and one survival player");
			double damage = npc.getAttribute(Attributes.ATTACK_DAMAGE).getBaseValue();
			double health = npc.getAttribute(Attributes.MAX_HEALTH).getBaseValue();
			check(helper, npc.getLevelingStats().getLevel() == 0 && damage > 0, "a new soldier is level 0 and has attack damage");

			//the data the screen sends when its level field holds 4
			net.shadowmage.ancientwarfare.npc.container.ContainerNpcCreativeControls container = openCreativeControls(player, npc);
			check(helper, container.level == 0 && container.maxLevel == AWNPCStatics.maxNpcCombatLevel && "combat.soldier".equals(container.levelType), "the container knows level, maximum and type");
			check(helper, !container.changesTag().contains("setLevel"), "an untouched level field sends no level");
			container.levelToSet = 4;
			CompoundTag tag = container.changesTag();
			check(helper, tag.getInt("setLevel") == 4, "the changed level field sends the level");

			//survival: the container of a survival player, and the application itself
			container.removed(player);
			container = openCreativeControls(survival, npc);
			container.handlePacketData(tag.copy());
			container.removed(survival);
			check(helper, !net.shadowmage.ancientwarfare.npc.container.ContainerNpcCreativeControls.applyLevel(survival, npc, tag), "a survival player cannot apply a level");
			check(helper, npc.getLevelingStats().getLevel() == 0, "data of a survival player changes no level");
			check(helper, npc.getAttribute(Attributes.ATTACK_DAMAGE).getBaseValue() == damage && npc.getAttribute(Attributes.MAX_HEALTH).getBaseValue() == health, "data of a survival player changes no attribute");

			//switch off: the server ignores the level, and sends none
			AWNPCStatics.improvedNpcLevelEditor = false;
			container = openCreativeControls(player, npc);
			check(helper, container.level == -1, "switch off: the container has no level for the screen");
			container.handlePacketData(tag.copy());
			container.removed(player);
			check(helper, npc.getLevelingStats().getLevel() == 0 && npc.getAttribute(Attributes.MAX_HEALTH).getBaseValue() == health, "switch off: level and health stay");
			AWNPCStatics.improvedNpcLevelEditor = true;

			//creative, switch on
			container = openCreativeControls(player, npc);
			container.handlePacketData(tag.copy());
			check(helper, npc.getLevelingStats().getLevel() == 0, "the level is applied when the screen closes, like the other values");
			container.removed(player);
			check(helper, npc.getLevelingStats().getLevel() == 4 && npc.getLevelingStats().getBaseLevel() == 4, "the level is 4 (" + npc.getLevelingStats().getLevel() + ")");
			check(helper, npc.getLevelingStats().getExperience() == 0, "no experience towards the next level");
			double leveled = damage * (1 + 4 * AWNPCStatics.npcLevelDamageMultiplier);
			double now = npc.getAttribute(Attributes.ATTACK_DAMAGE).getBaseValue();
			check(helper, Math.abs(now - leveled) < 1.0e-6, "attack damage is that of level 4: " + now + ", expected " + leveled);
			check(helper, npc.getAttribute(Attributes.MAX_HEALTH).getBaseValue() == health + 4, "health grew by 4");
			check(helper, openCreativeControls(player, npc).level == 4, "a newly opened screen gets level 4");

			//limits: above the maximum, and back down to 0
			tag.putInt("setLevel", 9999);
			container = openCreativeControls(player, npc);
			container.handlePacketData(tag.copy());
			container.removed(player);
			check(helper, npc.getLevelingStats().getLevel() == AWNPCStatics.maxNpcCombatLevel, "the level stops at the configured maximum");
			tag.putInt("setLevel", -3);
			container = openCreativeControls(player, npc);
			container.handlePacketData(tag.copy());
			container.removed(player);
			check(helper, npc.getLevelingStats().getLevel() == 0, "the level does not go below 0");
			check(helper, Math.abs(npc.getAttribute(Attributes.ATTACK_DAMAGE).getBaseValue() - damage) < 1.0e-6 && npc.getAttribute(Attributes.MAX_HEALTH).getBaseValue() == health, "level 0 gives the first damage and health again");
		} finally {
			AWNPCStatics.improvedNpcLevelEditor = saved;
			npc.discard();
			helper.getLevel().getServer().getPlayerList().remove(player);
		}
		helper.succeed();
	}

	/*
	 * The level and tier steppers of the creative controls: each click is a message with only the level or the tier,
	 * applied by the server at once. Checked: a level click and a tier click, the clamps (level to the cap, tier to
	 * 1..4, the level brought down to a lower tier's cap), a survival player refused, and that closing the screen after
	 * clicks leaves owner name, overrides and wander as they were (a click is no change of the other values).
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 100)
	public static void creativeStepperAppliesPerClick(GameTestHelper helper) {
		if (net.shadowmage.ancientwarfare.gametest.GameTestSupport.skipMockServerPlayerTestWithEpicFight(helper, "creativeStepperAppliesPerClick")) {
			return;
		}
		floor(helper);
		NpcCombat npc = owned(helper, "combat", "soldier", 4, 4);
		npc.setNoAi(true);
		npc.setMaxHealthOverride(30); //player-owned NPCs read -1 for the attack and armour overrides; health is kept
		npc.setIsAIEnabled(false);
		String owner = npc.getOwner().getName();
		net.minecraft.server.level.ServerPlayer player = helper.makeMockServerPlayerInLevel();
		player.setPos(npc.getX() + 1, npc.getY(), npc.getZ());
		Player survival = helper.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
		boolean saved = AWNPCStatics.improvedNpcLevelEditor;
		try {
			AWNPCStatics.improvedNpcLevelEditor = true;
			net.shadowmage.ancientwarfare.npc.container.ContainerNpcCreativeControls container = openCreativeControls(player, npc);
			CompoundTag click = new CompoundTag();
			click.putInt(net.shadowmage.ancientwarfare.npc.container.ContainerNpcCreativeControls.STEP_LEVEL_TAG, 3);
			container.handlePacketData(click);
			check(helper, npc.getLevelingStats().getLevel() == 3, "a level click is applied at once: level " + npc.getLevelingStats().getLevel());
			check(helper, container.level == 3, "the container holds the stored level for the answer");

			click = new CompoundTag();
			click.putInt(net.shadowmage.ancientwarfare.npc.container.ContainerNpcCreativeControls.STEP_LEVEL_TAG, 9999);
			container.handlePacketData(click);
			check(helper, npc.getLevelingStats().getLevel() == npc.getLevelingStats().getMaxLevel(), "the level is clamped to the cap");

			click = new CompoundTag();
			click.putInt(net.shadowmage.ancientwarfare.npc.container.ContainerNpcCreativeControls.STEP_TIER_TAG, 3);
			container.handlePacketData(click);
			check(helper, npc.getTier() == 3 && container.tier == 3, "a tier click is applied at once: tier " + npc.getTier());
			click = new CompoundTag();
			click.putInt(net.shadowmage.ancientwarfare.npc.container.ContainerNpcCreativeControls.STEP_TIER_TAG, 9);
			container.handlePacketData(click);
			check(helper, npc.getTier() == net.shadowmage.ancientwarfare.npc.entity.NpcTiers.MAX_TIER, "the tier is clamped to 4");
			click = new CompoundTag();
			click.putInt(net.shadowmage.ancientwarfare.npc.container.ContainerNpcCreativeControls.STEP_LEVEL_TAG, 9999);
			container.handlePacketData(click);
			int capTier4 = npc.getLevelingStats().getMaxLevel();
			check(helper, npc.getLevelingStats().getLevel() == capTier4, "level at the tier 4 cap " + capTier4);
			int banked = npc.getLevelingStats().getBankedLevel();
			click = new CompoundTag();
			click.putInt(net.shadowmage.ancientwarfare.npc.container.ContainerNpcCreativeControls.STEP_TIER_TAG, 1);
			container.handlePacketData(click);
			check(helper, npc.getTier() == 1 && npc.getLevelingStats().getLevel() == npc.getLevelingStats().getMaxLevel() && npc.getLevelingStats().getMaxLevel() < capTier4,
					"down to tier 1, the level is brought down to the tier 1 cap: level " + npc.getLevelingStats().getLevel() + ", cap " + npc.getLevelingStats().getMaxLevel());
			check(helper, npc.getLevelingStats().getExperienceForNextLevel() == -1 || npc.getLevelingStats().getLevel() < npc.getLevelingStats().getMaxLevel(), "experience to the next level is consistent with the cap");
			check(helper, npc.getLevelingStats().getBankedLevel() == banked, "kept levels are not changed by the tier stepper");

			//closing after clicks: owner name, overrides and wander as they were
			container.removed(player);
			check(helper, owner.equals(npc.getOwner().getName()), "owner name kept: '" + npc.getOwner().getName() + "'");
			check(helper, npc.getMaxHealthOverride() == 30, "health override kept: " + npc.getMaxHealthOverride());
			check(helper, !npc.getIsAIEnabled(), "wander kept (off)");

			//survival: refused
			int levelBefore = npc.getLevelingStats().getLevel();
			container = openCreativeControls(survival, npc);
			click = new CompoundTag();
			click.putInt(net.shadowmage.ancientwarfare.npc.container.ContainerNpcCreativeControls.STEP_LEVEL_TAG, 0);
			container.handlePacketData(click);
			click = new CompoundTag();
			click.putInt(net.shadowmage.ancientwarfare.npc.container.ContainerNpcCreativeControls.STEP_TIER_TAG, 2);
			container.handlePacketData(click);
			container.removed(survival);
			check(helper, npc.getLevelingStats().getLevel() == levelBefore && npc.getTier() == 1, "a survival player's clicks change nothing");

			//switch off: refused as well
			AWNPCStatics.improvedNpcLevelEditor = false;
			container = openCreativeControls(player, npc);
			click = new CompoundTag();
			click.putInt(net.shadowmage.ancientwarfare.npc.container.ContainerNpcCreativeControls.STEP_TIER_TAG, 2);
			container.handlePacketData(click);
			container.removed(player);
			check(helper, npc.getTier() == 1, "with the level editor off a click changes nothing");
		}
		finally {
			AWNPCStatics.improvedNpcLevelEditor = saved;
			npc.discard();
			helper.getLevel().getServer().getPlayerList().remove(player);
		}
		helper.succeed();
	}

	/*
	 * Opening and closing the creative controls changes nothing the player did not change. Player-owned NPCs report -1
	 * for the damage and armour overrides (those are for faction NPCs), so the screen shows -1; closing it used to store
	 * that -1 over the saved values. The client sends back what it was given (the server's own values) plus one changed
	 * health override; only the health override may change.
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 100)
	public static void creativeControlsCloseKeepsUnchangedValues(GameTestHelper helper) {
		if (net.shadowmage.ancientwarfare.gametest.GameTestSupport.skipMockServerPlayerTestWithEpicFight(helper, "creativeControlsCloseKeepsUnchangedValues")) {
			return;
		}
		floor(helper);
		NpcCombat npc = owned(helper, "combat", "soldier", 4, 4);
		npc.setNoAi(true);
		npc.setMaxHealthOverride(30);
		npc.setAttackDamageOverride(5);
		npc.setArmorValueOverride(3);
		npc.setIsAIEnabled(false);
		String owner = npc.getOwner().getName();
		net.minecraft.server.level.ServerPlayer player = helper.makeMockServerPlayerInLevel();
		player.setPos(npc.getX() + 1, npc.getY(), npc.getZ());
		try {
			//open and close, sending back exactly what the screen was given
			net.shadowmage.ancientwarfare.npc.container.ContainerNpcCreativeControls container = openCreativeControls(player, npc);
			container.handlePacketData(container.changesTag());
			container.removed(player);
			CompoundTag saved = npc.saveWithoutId(new CompoundTag());
			check(helper, saved.getInt("attackDamageOverride") == 5, "damage override kept: " + saved.getInt("attackDamageOverride"));
			check(helper, saved.getInt("armorValueOverride") == 3, "armour override kept: " + saved.getInt("armorValueOverride"));
			check(helper, npc.getMaxHealthOverride() == 30, "health override kept: " + npc.getMaxHealthOverride());
			check(helper, owner.equals(npc.getOwner().getName()), "owner name kept: '" + npc.getOwner().getName() + "'");
			check(helper, !npc.getIsAIEnabled(), "wander kept (off)");

			//one value changed: only that one is written
			container = openCreativeControls(player, npc);
			container.maxHealth = 40;
			container.handlePacketData(container.changesTag());
			container.removed(player);
			saved = npc.saveWithoutId(new CompoundTag());
			check(helper, npc.getMaxHealthOverride() == 40, "the changed health override is written: " + npc.getMaxHealthOverride());
			check(helper, saved.getInt("attackDamageOverride") == 5 && saved.getInt("armorValueOverride") == 3, "the other overrides kept: " + saved.getInt("attackDamageOverride") + " / " + saved.getInt("armorValueOverride"));
			check(helper, owner.equals(npc.getOwner().getName()) && !npc.getIsAIEnabled(), "owner and wander kept");

			//the skin screen sends the skin alone: nothing else may change (it used to clear the owner, wander and overrides)
			container = openCreativeControls(player, npc);
			CompoundTag skinOnly = new CompoundTag();
			skinOnly.put("skinSettings", npc.getSkinSettings().serializeNBT());
			container.handlePacketData(skinOnly);
			container.removed(player);
			saved = npc.saveWithoutId(new CompoundTag());
			check(helper, owner.equals(npc.getOwner().getName()), "a skin-only message keeps the owner: '" + npc.getOwner().getName() + "'");
			check(helper, !npc.getIsAIEnabled(), "a skin-only message keeps wander (off)");
			check(helper, npc.getMaxHealthOverride() == 40 && saved.getInt("attackDamageOverride") == 5 && saved.getInt("armorValueOverride") == 3,
					"a skin-only message keeps the overrides: " + npc.getMaxHealthOverride() + " / " + saved.getInt("attackDamageOverride") + " / " + saved.getInt("armorValueOverride"));
		}
		finally {
			npc.discard();
			helper.getLevel().getServer().getPlayerList().remove(player);
		}
		helper.succeed();
	}

	/*
	 * Max health across save and load with a lasting modifier from another mod (+150 %, as some packs give every mob):
	 * 1.0 grew the base 2.5x per load (the save held the total and the load took it as the base); 2.0 before the fix
	 * kept the base but shrank the current health 0.4x per load. Now the base and the health stay as they are. An NPC
	 * saved by 1.0 with a grown base gets the base its rules give, its health at most the new max; a 1.0 NPC with a
	 * custom max health and no modifiers keeps it.
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 100)
	public static void maxHealthStableWithForeignModifier(GameTestHelper helper) {
		floor(helper);
		NpcCombat modified = owned(helper, "combat", "soldier", 3, 3);
		NpcCombat control = owned(helper, "combat", "soldier", 5, 5);
		for (NpcCombat npc : List.of(modified, control)) {
			npc.setNoAi(true);
			npc.getLevelingStats().setLevel(5);
		}
		modified.getAttribute(Attributes.MAX_HEALTH).addPermanentModifier(new net.minecraft.world.entity.ai.attributes.AttributeModifier(
				net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("aw_gametest", "foreign_scale"), 1.5,
				net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
		List<NpcBase> spawned = new java.util.ArrayList<>(List.of(modified, control));
		try {
			NpcBase m = reload(helper, modified, spawned);
			NpcBase c = reload(helper, control, spawned);
			double base = c.getAttribute(Attributes.MAX_HEALTH).getBaseValue();
			check(helper, base > 0 && base < 100, "a sane base: " + base);
			check(helper, Math.abs(m.getAttribute(Attributes.MAX_HEALTH).getBaseValue() - base) < 0.001,
					"the modifier does not reach the base: " + m.getAttribute(Attributes.MAX_HEALTH).getBaseValue() + " vs " + base);
			check(helper, Math.abs(m.getMaxHealth() - base * 2.5) < 0.01, "the modifier still applies: " + m.getMaxHealth());
			m.setHealth(30);
			for (int round = 1; round <= 4; round++) {
				m = reload(helper, m, spawned);
				check(helper, Math.abs(m.getAttribute(Attributes.MAX_HEALTH).getBaseValue() - base) < 0.001,
						"round " + round + ": base " + m.getAttribute(Attributes.MAX_HEALTH).getBaseValue() + ", not " + base);
				check(helper, Math.abs(m.getHealth() - 30) < 0.001, "round " + round + ": health " + m.getHealth() + ", not 30");
			}

			//a 1.0 save of the modified NPC after three loads: no override key, base and "maxHealth" grown to 30 x 2.5^4
			for (float health : new float[] {30, 147}) {
				CompoundTag old = asOldSave(m, 1171.875F);
				old.putFloat("Health", health);
				old.putFloat("health", health);
				NpcBase repaired = load(helper, old, spawned);
				check(helper, Math.abs(repaired.getAttribute(Attributes.MAX_HEALTH).getBaseValue() - base) < 0.001,
						"a grown 1.0 base is repaired: " + repaired.getAttribute(Attributes.MAX_HEALTH).getBaseValue() + ", not " + base);
				check(helper, Math.abs(repaired.getHealth() - Math.min(health, base * 2.5)) < 0.01,
						"a grown 1.0 NPC keeps its health up to the real max: " + repaired.getHealth() + " (saved " + health + ")");
			}

			//the test server's case: grown in 1.0.x, then saved once by a 2.0 build before this fix (the key is there, the
			//vanilla base is still the grown 484.375, health 147)
			CompoundTag carried = asOldSave(m, 484.375F);
			carried.putInt("maxHealthOverride", -1);
			carried.putFloat("maxHealth", 484.375F * 2.5F);
			carried.putFloat("Health", 147);
			carried.putFloat("health", 147);
			NpcBase carriedNpc = load(helper, carried, spawned);
			check(helper, Math.abs(carriedNpc.getAttribute(Attributes.MAX_HEALTH).getBaseValue() - base) < 0.001,
					"a grown base carried into 2.0 is repaired: " + carriedNpc.getAttribute(Attributes.MAX_HEALTH).getBaseValue());
			check(helper, Math.abs(carriedNpc.getHealth() - base * 2.5) < 0.01, "its health is the real max: " + carriedNpc.getHealth());

			//a 1.0 save with a custom max health of 50 and no modifiers keeps it
			CompoundTag custom = asOldSave(c, 50F);
			custom.putFloat("Health", 40);
			custom.putFloat("health", 40);
			NpcBase kept = load(helper, custom, spawned);
			check(helper, Math.abs(kept.getAttribute(Attributes.MAX_HEALTH).getBaseValue() - 50) < 0.001,
					"a 1.0 custom max health is kept: " + kept.getAttribute(Attributes.MAX_HEALTH).getBaseValue());
			check(helper, Math.abs(kept.getHealth() - 40) < 0.001, "and its health: " + kept.getHealth());

			//clearing a creative override gives the rules' base back at once, and the health at most the new max
			NpcBase overridden = reload(helper, c, spawned);
			overridden.setMaxHealthOverride(200);
			check(helper, Math.abs(overridden.getMaxHealth() - 200) < 0.001, "the override applies: " + overridden.getMaxHealth());
			overridden.setMaxHealthOverride(-1);
			check(helper, Math.abs(overridden.getAttribute(Attributes.MAX_HEALTH).getBaseValue() - base) < 0.001 && overridden.getHealth() <= overridden.getMaxHealth(),
					"clearing it gives the rules' base back: " + overridden.getAttribute(Attributes.MAX_HEALTH).getBaseValue() + ", health " + overridden.getHealth());

			//what is saved now is the base, which 1.0 reads correctly
			CompoundTag saved = m.saveWithoutId(new CompoundTag());
			check(helper, Math.abs(saved.getFloat("maxHealth") - base) < 0.001, "\"maxHealth\" holds the base: " + saved.getFloat("maxHealth"));
		}
		finally {
			spawned.forEach(NpcBase::discard);
		}
		helper.succeed();
	}

	/* a copy of the NPC through a full save and load, as a chunk reload does */
	private static NpcBase reload(GameTestHelper helper, NpcBase npc, List<NpcBase> spawned) {
		CompoundTag tag = npc.saveWithoutId(new CompoundTag());
		tag.putString("id", net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(npc.getType()).toString());
		return load(helper, tag, spawned);
	}

	private static NpcBase load(GameTestHelper helper, CompoundTag tag, List<NpcBase> spawned) {
		net.minecraft.world.entity.Entity entity = net.minecraft.world.entity.EntityType.create(tag, helper.getLevel()).orElse(null);
		if (!(entity instanceof NpcBase copy)) {
			throw new GameTestAssertException("the NPC could not be loaded back");
		}
		spawned.add(copy);
		return copy;
	}

	/* the NPC's save as 1.0 would have written it: no "maxHealthOverride", the base and "maxHealth" both at the value */
	private static CompoundTag asOldSave(NpcBase npc, float maxHealth) {
		CompoundTag tag = npc.saveWithoutId(new CompoundTag());
		tag.putString("id", net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(npc.getType()).toString());
		tag.remove("maxHealthOverride");
		tag.putFloat("maxHealth", maxHealth);
		net.minecraft.nbt.ListTag attributes = tag.getList("attributes", net.minecraft.nbt.Tag.TAG_COMPOUND);
		for (int i = 0; i < attributes.size(); i++) {
			CompoundTag attribute = attributes.getCompound(i);
			if (attribute.getString("id").endsWith("max_health")) {
				attribute.putDouble("base", maxHealth);
			}
		}
		return tag;
	}

	private static net.shadowmage.ancientwarfare.npc.container.ContainerNpcCreativeControls openCreativeControls(Player player, NpcBase npc) {
		net.shadowmage.ancientwarfare.core.container.ContainerBase container = net.shadowmage.ancientwarfare.core.network.NetworkHandler.createContainerForTest(net.shadowmage.ancientwarfare.core.network.NetworkHandler.GUI_NPC_CREATIVE, player, npc.getId(), 0, 0);
		if (!(container instanceof net.shadowmage.ancientwarfare.npc.container.ContainerNpcCreativeControls)) {
			throw new GameTestAssertException("the creative controls container was not created");
		}
		return (net.shadowmage.ancientwarfare.npc.container.ContainerNpcCreativeControls) container;
	}

	/*
	 * Improvement over 1.12 (config improvements.upkeep_counts_only_taken_food): one bread in a town hall style
	 * inventory (ItemStackHandler) gives the food value of one bread, and the rest of a full larder stays in it.
	 * With the switch off the 1.12 counting error is back: one bread fills the whole food bar.
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 100)
	public static void improvementUpkeepCountsOnlyTakenFood(GameTestHelper helper) {
		floor(helper);
		NpcPlayerOwned npc = owned(helper, "worker", "", 8, 8);
		npc.setNoAi(true);
		int bread = net.shadowmage.ancientwarfare.npc.AncientWarfareNPC.statics.getFoodValue(new ItemStack(net.minecraft.world.item.Items.BREAD));
		check(helper, bread > 0 && bread < npc.getUpkeepAmount(), "one bread is less than an upkeep ration (" + bread + " of " + npc.getUpkeepAmount() + ")");
		boolean saved = AWNPCStatics.improvedUpkeepCounting;
		try {
			AWNPCStatics.improvedUpkeepCounting = true;
			net.neoforged.neoforge.items.ItemStackHandler larder = new net.neoforged.neoforge.items.ItemStackHandler(3);
			larder.setStackInSlot(1, new ItemStack(net.minecraft.world.item.Items.BREAD));
			npc.setFoodRemaining(0);
			check(helper, !npc.withdrawFood(larder), "one bread does not fill the npc");
			check(helper, npc.getFoodRemaining() == bread, "one bread gives the food value of one bread (" + npc.getFoodRemaining() + ")");
			check(helper, larder.getStackInSlot(1).isEmpty(), "the bread was taken");

			larder.setStackInSlot(0, new ItemStack(net.minecraft.world.item.Items.BREAD, 64));
			larder.setStackInSlot(2, new ItemStack(net.minecraft.world.item.Items.BREAD, 64));
			npc.setFoodRemaining(0);
			check(helper, npc.withdrawFood(larder), "a full larder fills the npc");
			int taken = 128 - larder.getStackInSlot(0).getCount() - larder.getStackInSlot(2).getCount();
			check(helper, taken == (npc.getUpkeepAmount() + bread - 1) / bread, "exactly the needed bread was taken (" + taken + ")");
			check(helper, npc.getFoodRemaining() == taken * bread, "the food bar matches the bread taken");

			AWNPCStatics.improvedUpkeepCounting = false;
			larder = new net.neoforged.neoforge.items.ItemStackHandler(3);
			larder.setStackInSlot(1, new ItemStack(net.minecraft.world.item.Items.BREAD));
			npc.setFoodRemaining(0);
			check(helper, npc.withdrawFood(larder), "switch off: 1.12 counting, one bread fills the npc");
		} finally {
			AWNPCStatics.improvedUpkeepCounting = saved;
		}
		helper.succeed();
	}

	/*
	 * Torque shafts are obstacles for NPC path finding, as in 1.12 (Block.isPassable of a rock block), although their
	 * collision shape is thin. A row of shafts lies on a ledge between the NPC and its target, one block above the
	 * lower ground behind it; the path has to go around the row, not through a shaft. (1.21 alone would call the
	 * shafts open space; NPCs then walked into them and bunched up there.)
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 100)
	public static void npcPathGoesAroundTorqueShafts(GameTestHelper helper) {
		floor(helper);
		//upper level: one more layer of stone for z <= 8, so z = 9.. is one block down
		for (int x = 0; x < 16; x++) {
			for (int z = 0; z <= 8; z++) {
				helper.setBlock(new BlockPos(x, 2, z), Blocks.STONE);
			}
		}
		net.minecraft.world.level.block.Block shaft = net.shadowmage.ancientwarfare.automation.init.AWAutomationBlocks.TORQUE_SHAFT.get();
		for (int x = 3; x <= 12; x++) {
			helper.setBlock(new BlockPos(x, 3, 8), shaft);
		}
		for (net.minecraft.world.level.block.Block block : new net.minecraft.world.level.block.Block[] {shaft,
				net.shadowmage.ancientwarfare.automation.init.AWAutomationBlocks.TORQUE_JUNCTION.get(), net.shadowmage.ancientwarfare.automation.init.AWAutomationBlocks.TORQUE_DISTRIBUTOR.get(),
				net.shadowmage.ancientwarfare.automation.init.AWAutomationBlocks.HAND_CRANKED_GENERATOR.get(), net.shadowmage.ancientwarfare.automation.init.AWAutomationBlocks.FLYWHEEL_CONTROLLER.get(),
				net.shadowmage.ancientwarfare.automation.init.AWAutomationBlocks.FLYWHEEL_STORAGE.get()}) {
			check(helper, !block.defaultBlockState().isPathfindable(net.minecraft.world.level.pathfinder.PathComputationType.LAND), block + " counts as open space for path finding");
		}
		NpcBase npc = AWNPCEntities.createNpc(helper.getLevel(), "worker", "", "");
		npc.setOwnerName(OWNER);
		npc.setFoodRemaining(6000);
		BlockPos start = helper.absolutePos(new BlockPos(8, 3, 4));
		npc.moveTo(start.getX() + 0.5, start.getY(), start.getZ() + 0.5, 0, 0);
		helper.getLevel().addFreshEntity(npc);
		BlockPos target = helper.absolutePos(new BlockPos(8, 2, 12));
		//the path is asked for once the NPC stands on the ground (a path needs that)
		helper.runAfterDelay(10, () -> {
			net.minecraft.world.level.pathfinder.Path path = npc.getNavigation().createPath(target, 1);
			check(helper, path != null && path.getNodeCount() > 1, "no path from the ledge (npc at " + npc.blockPosition() + ", on ground " + npc.onGround() + ")");
			BlockPos end = path.getEndNode().asBlockPos();
			check(helper, end.distManhattan(target) <= 2, "the path ends at " + end + ", not at the target " + target + " behind the shafts");
			for (int i = 0; i < path.getNodeCount(); i++) {
				BlockPos node = path.getNode(i).asBlockPos();
				check(helper, !helper.getLevel().getBlockState(node).is(shaft) && !helper.getLevel().getBlockState(node.above()).is(shaft), "the path goes through a torque shaft at " + node);
			}
			npc.discard();
			helper.succeed();
		});
	}


	/*
	 * Big modpack audit: 1.12 TileTownHall.getCapability gave the 27 slot inventory on every face and without a face
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "townHallRange")
	public static void townHallExposesItsInventory(GameTestHelper helper) {
		BlockPos pos = new BlockPos(2, 2, 2);
		helper.setBlock(pos, net.shadowmage.ancientwarfare.npc.init.AWNPCBlocks.TOWN_HALL.get());
		net.shadowmage.ancientwarfare.npc.tile.TileTownHall townHall = helper.getBlockEntity(pos);
		for (Direction side : Direction.values()) {
			check(helper, helper.getLevel().getCapability(net.neoforged.neoforge.capabilities.Capabilities.ItemHandler.BLOCK, helper.absolutePos(pos), side) == townHall.getInventory(), "town hall inventory on face " + side);
		}
		net.neoforged.neoforge.items.IItemHandler handler = helper.getLevel().getCapability(net.neoforged.neoforge.capabilities.Capabilities.ItemHandler.BLOCK, helper.absolutePos(pos), null);
		check(helper, handler == townHall.getInventory() && handler.getSlots() == 27, "town hall inventory without a face, 27 slots");
		check(helper, handler.insertItem(3, new ItemStack(Items.BREAD, 7), true).isEmpty() && handler.getStackInSlot(3).isEmpty(), "a simulated insert changes nothing");
		check(helper, handler.insertItem(3, new ItemStack(Items.BREAD, 7), false).isEmpty() && handler.extractItem(3, 2, true).getCount() == 2 && handler.getStackInSlot(3).getCount() == 7, "insert, then a simulated extract of 2 leaves 7");
		check(helper, handler.extractItem(3, 64, false).getCount() == 7, "an extract of more than is there gives the 7");
		helper.succeed();
	}

	/*
	 * Mounted NPCs sit where 1.12 put them (getYOffset -0.35 for every NPC = the 1.21 player vehicle attachment 0.6).
	 * Faction NPCs always carry a size override from the faction table; the override lost the attachment and they sat
	 * 0.6 above the saddle. Checked for a faction cavalry with a size override, an owned combat NPC, and the cavalry
	 * after a save and reload of the horse with its passenger (what a world reload or a structure's saved horse does).
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 200)
	public static void mountedNpcsSitOnTheSaddle(GameTestHelper helper) {
		floor(helper);
		String faction = null;
		for (String f : FactionRegistry.getFactionNames()) {
			if (NpcDefaultsRegistry.getFactionNpcDefault(f, "cavalry").isEnabled()) {
				faction = f;
				break;
			}
		}
		check(helper, faction != null, "a faction has cavalry");
		NpcBase cavalry = place(helper, AWNPCEntities.createNpc(helper.getLevel(), "faction.cavalry", "", faction), 3, 3);
		NpcBase owned = owned(helper, "combat", "soldier", 12, 12);
		net.minecraft.world.entity.animal.horse.Horse horseA = place(helper, EntityType.HORSE.create(helper.getLevel()), 3, 3);
		net.minecraft.world.entity.animal.horse.Horse horseB = place(helper, EntityType.HORSE.create(helper.getLevel()), 12, 12);
		//tamed like the horses of structures and of NpcAIFactionRideHorse (an untamed horse's RunAroundLikeCrazyGoal throws off any rider)
		horseA.setTamed(true);
		horseB.setTamed(true);
		check(helper, cavalry.startRiding(horseA, true) && owned.startRiding(horseB, true), "both npcs mount");
		float height = cavalry.getBbHeight();
		check(helper, cavalry.getVehicleAttachmentPoint(horseA).y == Player.DEFAULT_VEHICLE_ATTACHMENT.y, "faction npc with the size override (height " + height + ") has the 0.6 vehicle attachment, got " + cavalry.getVehicleAttachmentPoint(horseA).y);
		check(helper, owned.getVehicleAttachmentPoint(horseB).y == Player.DEFAULT_VEHICLE_ATTACHMENT.y, "owned npc has the 0.6 vehicle attachment");
		helper.runAfterDelay(5, () -> {
			requireSeated(cavalry, horseA, "faction cavalry");
			requireSeated(owned, horseB, "owned combat npc");
			//save the horse with its rider and load both again
			CompoundTag tag = new CompoundTag();
			check(helper, horseA.save(tag) && tag.contains("Passengers"), "the horse saves its rider");
			cavalry.discard();
			horseA.discard();
			Entity loaded = EntityType.loadEntityRecursive(tag, helper.getLevel(), e -> e);
			check(helper, loaded != null && helper.getLevel().tryAddFreshEntityWithPassengers(loaded), "horse and rider load again");
			check(helper, loaded.getFirstPassenger() instanceof NpcFaction, "the loaded horse carries the faction npc");
			NpcBase reloaded = (NpcBase) loaded.getFirstPassenger();
			check(helper, Math.abs(reloaded.getBbHeight() - height) < 1e-4, "reloaded size " + reloaded.getBbHeight() + " = saved " + height);
			helper.runAfterDelay(5, () -> {
				requireSeated(reloaded, loaded, "reloaded faction cavalry");
				helper.succeed();
			});
		});
	}

	private static void requireSeated(NpcBase npc, Entity horse, String what) {
		require(npc.getVehicle() == horse, what + " still rides its horse");
		double expected = horse.getPassengerRidingPosition(npc).y - Player.DEFAULT_VEHICLE_ATTACHMENT.y;
		require(Math.abs(npc.getY() - expected) < 1e-3, what + " sits at y " + npc.getY() + ", expected " + expected + " (saddle point - 0.6)");
	}

	/*
	 * Progression redesign: the food bundle is any four food items (item tag c:foods without
	 * ancientwarfare:food_bundle_excluded = c:foods/food_poisoning + ominous bottle), duplicates allowed; the worker
	 * spawner takes one gold ingot, the food bundle and a wooden pickaxe. Checked in a normal crafting grid. Fails on
	 * 1.0 data (food bundle needed six fixed items, worker two gold).
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE)
	public static void foodBundleAndWorkerRecipes(GameTestHelper helper) {
		net.minecraft.server.level.ServerLevel level = helper.getLevel();
		java.util.function.BiFunction<Integer, List<ItemStack>, ItemStack> craft = (width, items) -> {
			net.minecraft.world.item.crafting.CraftingInput input = net.minecraft.world.item.crafting.CraftingInput.of(width, items.size() / width, items);
			return level.getRecipeManager().getRecipeFor(net.minecraft.world.item.crafting.RecipeType.CRAFTING, input, level)
					.map(h -> h.value().assemble(input, level.registryAccess())).orElse(ItemStack.EMPTY);
		};
		ItemStack none = ItemStack.EMPTY;
		ItemStack bread = new ItemStack(Items.BREAD);
		ItemStack result = craft.apply(2, List.of(bread, bread.copy(), bread.copy(), bread.copy()));
		check(helper, result.is(AWNPCItems.FOOD_BUNDLE.get()) && result.getCount() == 1, "four bread make one food bundle, got " + result);
		result = craft.apply(3, List.of(new ItemStack(Items.APPLE), none, new ItemStack(Items.COOKED_BEEF), none, new ItemStack(Items.CARROT), none, new ItemStack(Items.COOKIE), none, none));
		check(helper, result.is(AWNPCItems.FOOD_BUNDLE.get()), "apple, cooked beef, carrot and cookie anywhere in the grid make a food bundle, got " + result);
		result = craft.apply(3, List.of(bread.copy(), bread.copy(), bread.copy(), none, none, none, none, none, none));
		check(helper, result.isEmpty(), "three food items are not enough, got " + result);
		result = craft.apply(2, List.of(bread.copy(), bread.copy(), bread.copy(), new ItemStack(Items.ROTTEN_FLESH)));
		check(helper, result.isEmpty(), "rotten flesh does not count, got " + result);
		result = craft.apply(2, List.of(bread.copy(), bread.copy(), bread.copy(), new ItemStack(Items.STICK)));
		check(helper, result.isEmpty(), "a stick is no food, got " + result);
		//raw meat and raw fish do not count; cooked ones do
		for (net.minecraft.world.item.Item raw : List.of(Items.BEEF, Items.PORKCHOP, Items.MUTTON, Items.CHICKEN, Items.RABBIT, Items.COD, Items.SALMON, Items.TROPICAL_FISH)) {
			result = craft.apply(2, List.of(bread.copy(), bread.copy(), bread.copy(), new ItemStack(raw)));
			check(helper, result.isEmpty(), "raw " + raw + " does not count, got " + result);
		}
		result = craft.apply(2, List.of(new ItemStack(Items.COOKED_BEEF), new ItemStack(Items.COOKED_PORKCHOP), new ItemStack(Items.COOKED_COD), new ItemStack(Items.CARROT)));
		check(helper, result.is(AWNPCItems.FOOD_BUNDLE.get()), "cooked beef, cooked porkchop, cooked cod and a carrot make a food bundle, got " + result);

		ItemStack worker = craft.apply(2, List.of(new ItemStack(Items.GOLD_INGOT), new ItemStack(AWNPCItems.FOOD_BUNDLE.get()), none, new ItemStack(Items.WOODEN_PICKAXE)));
		check(helper, worker.getItem() instanceof net.shadowmage.ancientwarfare.npc.item.ItemNpcSpawner && "worker".equals(net.shadowmage.ancientwarfare.npc.item.ItemNpcSpawner.getNpcType(worker)),
				"one gold, food bundle and wooden pickaxe make a worker spawner, got " + worker);
		helper.succeed();
	}

	/*
	 * A loaded or unpacked NPC keeps its level-based attack damage. 1.12 and 1.0 set the
	 * base value to the "no override" -1 on load. Fails on the old code ("after load: -1.0").
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE)
	public static void loadedNpcKeepsAttackDamage(GameTestHelper helper) {
		floor(helper);
		NpcCombat soldier = owned(helper, "combat", "soldier", 4, 4);
		soldier.setNoAi(true);
		soldier.getLevelingStats().setLevel(5);
		double damage = soldier.getAttribute(Attributes.ATTACK_DAMAGE).getBaseValue();
		check(helper, damage > 0, "a level-5 soldier has attack damage, got " + damage);

		CompoundTag saved = new CompoundTag();
		soldier.saveWithoutId(saved);
		saved.remove("UUID");
		NpcCombat loaded = owned(helper, "combat", "soldier", 6, 4);
		loaded.load(saved);
		check(helper, loaded.getAttribute(Attributes.ATTACK_DAMAGE).getBaseValue() == damage, "after load: " + loaded.getAttribute(Attributes.ATTACK_DAMAGE).getBaseValue() + ", expected " + damage);

		NpcBase unpacked = net.shadowmage.ancientwarfare.npc.item.ItemNpcSpawner.createNpcFromItem(helper.getLevel(), net.shadowmage.ancientwarfare.npc.item.ItemNpcSpawner.getSpawnerItemForNpc(soldier));
		check(helper, unpacked != null && unpacked.getAttribute(Attributes.ATTACK_DAMAGE).getBaseValue() == damage, "after unpacking: " + (unpacked == null ? "null" : unpacked.getAttribute(Attributes.ATTACK_DAMAGE).getBaseValue()));

		//an override still wins, and clearing it gives the level damage back
		soldier.setAttackDamageOverride(7);
		check(helper, soldier.getAttribute(Attributes.ATTACK_DAMAGE).getBaseValue() == 7, "an override of 7 sets 7");
		soldier.setAttackDamageOverride(-1);
		check(helper, soldier.getAttribute(Attributes.ATTACK_DAMAGE).getBaseValue() == damage, "clearing the override gives the level damage back");
		helper.succeed();
	}

	/*
	 * Progression redesign, tier groundwork (branch "tiers", not merged): tier 1 by default and for NPCs saved without
	 * the "tier" key (1.0.0 saves, spawner items), saved and repacked with the NPC, kept when the job changes, tier 1
	 * stats exactly as before, tier 2 stats and level cap from the config, the promotion offer level
	 * separate from the cap, and the /awnpctier command.
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE)
	public static void tierGroundwork(GameTestHelper helper) {
		floor(helper);
		net.minecraft.server.level.ServerLevel level = helper.getLevel();
		NpcCombat soldier = owned(helper, "combat", "soldier", 4, 4);
		soldier.setNoAi(true);
		check(helper, soldier.getTier() == 1, "a new NPC is tier 1");
		soldier.getLevelingStats().setLevel(5);
		double health1 = soldier.getAttribute(Attributes.MAX_HEALTH).getBaseValue();
		double damage1 = soldier.getAttribute(Attributes.ATTACK_DAMAGE).getBaseValue();
		check(helper, soldier.getLevelingStats().getMaxLevel() == AWNPCStatics.maxNpcCombatLevel, "tier 1 keeps the 1.0 combat level cap");

		//a 1.0.0 save has no "tier": it loads as tier 1 with level, health and damage unchanged
		CompoundTag saved = new CompoundTag();
		soldier.saveWithoutId(saved);
		check(helper, saved.getInt("tier") == 1, "the tier is saved");
		CompoundTag old = saved.copy();
		old.remove("tier");
		old.remove("UUID");
		NpcCombat loaded = owned(helper, "combat", "soldier", 6, 4);
		loaded.load(old);
		check(helper, loaded.getTier() == 1 && loaded.getLevelingStats().getLevel() == 5, "a save without tier loads as tier 1, level kept");
		//the same save with the tier key loads exactly the same (inherited from 1.12: loading sets the attack damage base to
		//the override value, -1 when there is none, until the next level-up; so both are compared with each other)
		NpcCombat loadedWithTier = owned(helper, "combat", "soldier", 6, 6);
		CompoundTag withTier = saved.copy();
		withTier.remove("UUID");
		loadedWithTier.load(withTier);
		check(helper, loaded.getAttribute(Attributes.MAX_HEALTH).getBaseValue() == health1 && loadedWithTier.getAttribute(Attributes.MAX_HEALTH).getBaseValue() == health1, "health kept on load: " + loaded.getAttribute(Attributes.MAX_HEALTH).getBaseValue() + "/" + health1);
		check(helper, loaded.getAttribute(Attributes.ATTACK_DAMAGE).getBaseValue() == loadedWithTier.getAttribute(Attributes.ATTACK_DAMAGE).getBaseValue(), "a save without tier and one with tier 1 load the same attack damage");

		//tier 2: cap from the config list (first entry = tier 2), health / damage / work x the tier step
		soldier.setTier(2);
		check(helper, soldier.getTier() == 2 && soldier.getLevelingStats().getLevel() == 5, "tier 2, level kept");
		check(helper, soldier.getLevelingStats().getMaxLevel() == AWNPCStatics.maxNpcCombatLevel * AWNPCStatics.tierLevelCapFactors.get(0), "tier 2 level cap = tier 1 cap x tier_level_cap_factors: " + soldier.getLevelingStats().getMaxLevel());
		check(helper, Math.abs(soldier.getAttribute(Attributes.MAX_HEALTH).getBaseValue() - health1 * NpcTiers.getStepMultiplier(2)) < 1e-6, "tier 2 health = tier 1 health x step: " + soldier.getAttribute(Attributes.MAX_HEALTH).getBaseValue());
		check(helper, Math.abs(soldier.getAttribute(Attributes.ATTACK_DAMAGE).getBaseValue() - damage1 * NpcTiers.getStepMultiplier(2)) < 1e-6, "tier 2 damage = tier 1 damage x step");
		soldier.setTier(9);
		check(helper, soldier.getTier() == 4, "the tier is clamped to 4");
		soldier.setTier(1);
		check(helper, soldier.getAttribute(Attributes.MAX_HEALTH).getBaseValue() == health1 && soldier.getAttribute(Attributes.ATTACK_DAMAGE).getBaseValue() == damage1, "back to tier 1: the tier 1 values again");

		//repack: the tier travels in the spawner item; an item without it (1.0.0) gives tier 1
		soldier.setTier(3);
		ItemStack item = net.shadowmage.ancientwarfare.npc.item.ItemNpcSpawner.getSpawnerItemForNpc(soldier);
		NpcBase unpacked = net.shadowmage.ancientwarfare.npc.item.ItemNpcSpawner.createNpcFromItem(level, item);
		check(helper, unpacked != null && unpacked.getTier() == 3 && unpacked.getLevelingStats().getLevel() == 5, "a repacked NPC keeps tier 3 and its level");
		CompoundTag itemTag = net.shadowmage.ancientwarfare.core.util.ItemTools.getTag(item);
		itemTag.getCompound("npcStoredData").remove("tier");
		net.shadowmage.ancientwarfare.core.util.ItemTools.setTag(item, itemTag);
		unpacked = net.shadowmage.ancientwarfare.npc.item.ItemNpcSpawner.createNpcFromItem(level, item);
		check(helper, unpacked != null && unpacked.getTier() == 1, "a spawner item without tier gives tier 1");

		//job change: a worker's job follows its tool; the tier stays, the level is per job as before
		NpcWorker worker = owned(helper, "worker", "", 8, 4);
		worker.setNoAi(true);
		worker.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_HOE));
		String job1 = worker.getNpcSubType();
		float work1 = worker.getWorkEffectiveness(net.shadowmage.ancientwarfare.core.interfaces.IWorkSite.WorkType.FARMING);
		worker.setTier(2);
		check(helper, work1 > 0 && Math.abs(worker.getWorkEffectiveness(net.shadowmage.ancientwarfare.core.interfaces.IWorkSite.WorkType.FARMING) - work1 * NpcTiers.getStepMultiplier(2)) < 1e-4, "tier 2 work effectiveness = tier 1 x step");
		worker.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_PICKAXE));
		check(helper, !job1.equals(worker.getNpcSubType()) && worker.getTier() == 2, "after the job change (" + job1 + " -> " + worker.getNpcSubType() + ") the NPC is still tier 2");
		check(helper, worker.getLevelingStats().getMaxLevel() == AWNPCStatics.maxNpcWorkerLevel * AWNPCStatics.tierLevelCapFactors.get(0), "worker tier 2 cap = tier 1 cap x factor");

		//promotion offer level: its own value, not the cap
		int savedOffer = AWNPCStatics.promotionOfferLevel;
		try {
			AWNPCStatics.promotionOfferLevel = 3;
			soldier.setTier(1);
			check(helper, NpcTiers.isPromotionOffered(soldier), "level 5 >= offer level 3: promotion offered");
			AWNPCStatics.promotionOfferLevel = 6;
			check(helper, !NpcTiers.isPromotionOffered(soldier), "level 5 < offer level 6: not offered");
			AWNPCStatics.promotionOfferLevel = 0;
			soldier.setTier(4);
			check(helper, !NpcTiers.isPromotionOffered(soldier), "never offered at tier 4");
		}
		finally {
			AWNPCStatics.promotionOfferLevel = savedOffer;
		}

		//the command sets and tells the tier
		net.minecraft.commands.CommandSourceStack source = level.getServer().createCommandSourceStack().withSuppressedOutput().withPermission(2);
		level.getServer().getCommands().performPrefixedCommand(source, "awnpctier " + soldier.getStringUUID() + " 2");
		check(helper, soldier.getTier() == 2, "/awnpctier <uuid> 2 sets tier 2, got " + soldier.getTier());
		helper.succeed();
	}

	/*
	 * Promotion: the + button of the NPC inventory screen. Offered to the
	 * owner of a player's NPC at promotion_offer_level, tier 1 -> 2 and 2 -> 3 only, checked on the server; the levels are
	 * banked and start again at 0, the tier step applies; healed to the new max health.
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE)
	public static void promotionButton(GameTestHelper helper) {
		if (net.shadowmage.ancientwarfare.gametest.GameTestSupport.skipMockServerPlayerTestWithEpicFight(helper, "promotionButton")) {
			return;
		}
		floor(helper);
		//the defaults (2, 3, 4); a config file of an older build can hold other values, so set them for the test
		List<Integer> savedCaps = AWNPCStatics.tierLevelCapFactors;
		double savedStep = AWNPCStatics.tierStepMultiplier;
		AWNPCStatics.tierLevelCapFactors = List.of(2, 3, 4);
		AWNPCStatics.tierStepMultiplier = 1.25D;
		net.minecraft.server.level.ServerPlayer owner = helper.makeMockServerPlayerInLevel();
		try {
			promotionButtonChecks(helper, owner);
		}
		finally {
			AWNPCStatics.tierLevelCapFactors = savedCaps;
			AWNPCStatics.tierStepMultiplier = savedStep;
			//the mock player must not stay in the level (other tests' zombies and missiles would go for it)
			helper.getLevel().getServer().getPlayerList().remove(owner);
		}
	}

	private static void promotionButtonChecks(GameTestHelper helper, net.minecraft.server.level.ServerPlayer owner) {
		Player stranger = helper.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
		NpcCombat soldier = owned(helper, "combat", "soldier", 4, 4);
		soldier.setNoAi(true);
		soldier.setOwnerName(owner.getGameProfile().getName());
		int offer = AWNPCStatics.promotionOfferLevel;
		soldier.getLevelingStats().setLevel(offer - 1);
		check(helper, !NpcTiers.isPromotionOffered(soldier), "below the offer level: no promotion");

		soldier.getLevelingStats().setLevel(AWNPCStatics.maxNpcCombatLevel);
		double health1 = soldier.getAttribute(Attributes.MAX_HEALTH).getBaseValue();
		check(helper, NpcTiers.isPromotionOffered(soldier), "at the offer level: promotion offered");
		check(helper, !NpcTiers.tryPromote(soldier, stranger) && soldier.getTier() == 1, "someone else cannot promote");

		//the click: what the + button sends, handled by the server container
		net.shadowmage.ancientwarfare.npc.container.ContainerNpcInventory container = openInventory(owner, soldier);
		soldier.setHealth(1F);
		CompoundTag click = new CompoundTag();
		click.putBoolean("promote", true);
		container.handlePacketData(click);
		container.removed(owner);
		check(helper, soldier.getTier() == 2, "promoted to tier 2, got " + soldier.getTier());
		check(helper, soldier.getLevelingStats().getLevel() == 0 && soldier.getLevelingStats().getExperience() == 0, "levels reset on promotion");
		int cap1 = AWNPCStatics.maxNpcCombatLevel;
		check(helper, soldier.getLevelingStats().getBankedLevel() == cap1 && soldier.getLevelingStats().getEffectiveLevel() == cap1, "the levels are banked: " + soldier.getLevelingStats().getBankedLevel());
		double base = NpcDefaultsRegistry.getOwnedNpcDefault(soldier).getBaseHealth();
		check(helper, Math.abs(soldier.getAttribute(Attributes.MAX_HEALTH).getBaseValue() - (base + cap1) * 1.25D) < 1e-6, "tier 2 level 0 health = (base + banked) x 1.25: " + soldier.getAttribute(Attributes.MAX_HEALTH).getBaseValue() + " (tier 1 at its cap: " + health1 + ")");
		check(helper, soldier.getLevelingStats().getMaxLevel() == cap1 * 2, "tier 2 cap is 2x");
		check(helper, soldier.getHealth() == soldier.getMaxHealth() && soldier.getMaxHealth() > health1, "healed to the new max health on promotion: " + soldier.getHealth() + "/" + soldier.getMaxHealth());

		//a second click with no offer (level 0) does nothing
		container = openInventory(owner, soldier);
		container.handlePacketData(click.copy());
		container.removed(owner);
		check(helper, soldier.getTier() == 2, "no offer, no promotion");

		//tier 2 -> 3 at half the cap: half the bonus, added; never to tier 4
		soldier.getLevelingStats().setLevel(Math.max(offer, soldier.getLevelingStats().getMaxLevel() / 2));
		int levelReached = soldier.getLevelingStats().getLevel();
		int cap2 = soldier.getLevelingStats().getMaxLevel();
		soldier.setHealth(1F);
		check(helper, NpcTiers.tryPromote(soldier, owner) && soldier.getTier() == 3, "tier 2 -> 3");
		check(helper, soldier.getHealth() == soldier.getMaxHealth(), "tier 3: healed to the new max health: " + soldier.getHealth() + "/" + soldier.getMaxHealth());
		check(helper, soldier.getLevelingStats().getMaxLevel() == AWNPCStatics.maxNpcCombatLevel * 3, "tier 3 cap is 3x");
		check(helper, soldier.getLevelingStats().getBankedLevel() == cap1 + levelReached, "banked levels add up: " + soldier.getLevelingStats().getBankedLevel() + ", expected " + (cap1 + levelReached) + " (tier 2 cap " + cap2 + ")");
		soldier.getLevelingStats().setLevel(soldier.getLevelingStats().getMaxLevel());
		check(helper, !NpcTiers.isPromotionOffered(soldier) && !NpcTiers.tryPromote(soldier, owner) && soldier.getTier() == 3, "no promotion beyond tier 3 (tier 4 is magic / tech)");

		//faction NPCs are not offered promotion
		String faction = net.shadowmage.ancientwarfare.npc.registry.FactionRegistry.getFactionNames().iterator().next();
		NpcBase factionSoldier = AWNPCEntities.createNpc(helper.getLevel(), "faction.soldier", "", faction);
		check(helper, factionSoldier != null, "faction soldier created");
		place(helper, factionSoldier, 8, 8);
		factionSoldier.getLevelingStats().setLevel(AWNPCStatics.maxNpcCombatLevel);
		check(helper, !NpcTiers.isPromotionOffered(factionSoldier), "faction NPCs are not offered promotion");

		//saved and loaded: tier and bonus stay
		CompoundTag saved = new CompoundTag();
		soldier.saveWithoutId(saved);
		saved.remove("UUID");
		NpcCombat loaded = owned(helper, "combat", "soldier", 6, 6);
		loaded.load(saved);
		check(helper, loaded.getTier() == 3 && loaded.getLevelingStats().getBankedLevel() == soldier.getLevelingStats().getBankedLevel() && loaded.getLevelingStats().getBankedBaseLevel() == soldier.getLevelingStats().getBankedBaseLevel(), "tier and banked levels survive save and load");
		helper.succeed();
	}

	/*
	 * "Keep what you earned": promotion banks the levels earned so far (per job, and the
	 * general level that health follows) and starts the levels again at 0; health, damage and work use banked + current
	 * level, times tier_step_multiplier per tier above 1 (1.25, compounding). Checked here, without a mock player (so it
	 * also runs with Epic Fight installed):
	 * numbers for a soldier promoted at full cap each time (tier 1 cap 10), "TIER_KEEP" in the log;
	 * - a promoted NPC is never weaker than the moment before, at every level of tiers 1 to 3 (hard assertion);
	 * - early promotion banks fewer levels;
	 * - banked levels survive save, repack and a job change; a 1.0 save loads as tier 1 with nothing banked;
	 * - experience per level follows the current level, not the banked one.
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 800)
	public static void promotionKeepsLevels(GameTestHelper helper) {
		floor(helper);
		int savedCombatCap = AWNPCStatics.maxNpcCombatLevel;
		int savedWorkerCap = AWNPCStatics.maxNpcWorkerLevel;
		List<Integer> savedCaps = AWNPCStatics.tierLevelCapFactors;
		double savedStep = AWNPCStatics.tierStepMultiplier;
		try {
			AWNPCStatics.maxNpcCombatLevel = 10;
			AWNPCStatics.maxNpcWorkerLevel = 10;
			AWNPCStatics.tierLevelCapFactors = List.of(2, 3, 4);
			AWNPCStatics.tierStepMultiplier = 1.25D;
			promotionKeepsLevelsChecks(helper);
			helper.succeed();
		}
		finally {
			AWNPCStatics.maxNpcCombatLevel = savedCombatCap;
			AWNPCStatics.maxNpcWorkerLevel = savedWorkerCap;
			AWNPCStatics.tierLevelCapFactors = savedCaps;
			AWNPCStatics.tierStepMultiplier = savedStep;
		}
	}

	private static void promotionKeepsLevelsChecks(GameTestHelper helper) {
		//1. table: {tier, fresh/max, health, damage}
		NpcCombat soldier = owned(helper, "combat", "soldier", 2, 2);
		soldier.setNoAi(true);
		soldier.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
		double baseHealth = NpcDefaultsRegistry.getOwnedNpcDefault(soldier).getBaseHealth();
		double baseAttack = NpcDefaultsRegistry.getOwnedNpcDefault(soldier).getBaseAttack();
		double[][] expected = {{40, 1.5}, {50, 1.875}, {75, 3.125}, {93.75, 3.906}, {140.6, 6.25}, {175.8, 7.81}, {253.9, 11.72}};
		int row = 0;
		int banked = 0;
		StringBuilder log = new StringBuilder();
		for (int tier = 1; tier <= 4; tier++) {
			check(helper, soldier.getTier() == tier, "tier " + tier + ", got " + soldier.getTier());
			int cap = soldier.getLevelingStats().getMaxLevel();
			check(helper, cap == 10 * tier, "tier " + tier + " cap " + (10 * tier) + ", got " + cap);
			if (tier > 1) {
				checkKeep(helper, soldier, baseHealth, baseAttack, banked, tier, expected[row++], "tier " + tier + " fresh", log);
			}
			soldier.getLevelingStats().setLevel(cap);
			checkKeep(helper, soldier, baseHealth, baseAttack, banked + cap, tier, expected[row++], "tier " + tier + " max", log);
			if (tier < 4) {
				NpcTiers.promote(soldier); //tier 3 -> 4 is not offered by the button (magic / tech); promote() reaches it for the table
				banked += cap;
				check(helper, soldier.getLevelingStats().getBankedLevel() == banked && soldier.getLevelingStats().getBankedBaseLevel() == banked, "banked " + banked + ", got " + soldier.getLevelingStats().getBankedLevel() + " / " + soldier.getLevelingStats().getBankedBaseLevel());
				check(helper, soldier.getHealth() == soldier.getMaxHealth(), "healed to the new max health at tier " + soldier.getTier());
			}
		}
		AncientWarfare.LOG.info("TIER_KEEP soldier (base health {}, base attack {}): {}", baseHealth, baseAttack, log);

		//2. never weaker than the moment before: every level of tiers 1 to 3, earlier promotions at varied levels
		int combos = 0;
		for (int tier = 1; tier <= 3; tier++) {
			for (int level = 0; level <= 10 * tier; level++) {
				NpcCombat s = owned(helper, "combat", "soldier", 6, 2);
				s.setNoAi(true);
				s.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
				NpcWorker w = owned(helper, "worker", "", 8, 2);
				w.setNoAi(true);
				w.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_HOE));
				for (int t = 1; t < tier; t++) {
					int earlier = (level * 7 + t * 3) % (10 * t + 1); //some level 0..cap of tier t
					s.getLevelingStats().setLevel(earlier);
					w.getLevelingStats().setLevel(earlier);
					NpcTiers.promote(s);
					NpcTiers.promote(w);
				}
				s.getLevelingStats().setLevel(level);
				w.getLevelingStats().setLevel(level);
				double h0 = s.getMaxHealth(), d0 = s.getAttribute(Attributes.ATTACK_DAMAGE).getBaseValue();
				double wh0 = w.getMaxHealth();
				float e0 = w.getWorkEffectiveness(IWorkSite.WorkType.FARMING);
				NpcTiers.promote(s);
				NpcTiers.promote(w);
				double h1 = s.getMaxHealth(), d1 = s.getAttribute(Attributes.ATTACK_DAMAGE).getBaseValue();
				double wh1 = w.getMaxHealth();
				float e1 = w.getWorkEffectiveness(IWorkSite.WorkType.FARMING);
				check(helper, h1 >= h0 && d1 >= d0 && wh1 >= wh0 && e1 >= e0, "promoted at tier " + tier + " level " + level + " is weaker: soldier health " + h0 + " -> " + h1 + ", damage " + d0 + " -> " + d1 + "; worker health " + wh0 + " -> " + wh1 + ", work " + e0 + " -> " + e1);
				s.discard();
				w.discard();
				combos++;
			}
		}
		AncientWarfare.LOG.info("TIER_KEEP never weaker: {} promotions checked (tiers 1-3, every level), soldier and worker", combos);

		//3. early promotion banks fewer levels
		NpcCombat early = owned(helper, "combat", "soldier", 2, 4);
		early.setNoAi(true);
		early.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
		NpcCombat late = owned(helper, "combat", "", 4, 4); //legacy: its hand decides its job (the job change below)
		late.setNoAi(true);
		late.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
		early.getLevelingStats().setLevel(5);
		late.getLevelingStats().setLevel(10);
		NpcTiers.promote(early);
		NpcTiers.promote(late);
		check(helper, early.getLevelingStats().getBankedLevel() == 5 && late.getLevelingStats().getBankedLevel() == 10, "banked 5 and 10, got " + early.getLevelingStats().getBankedLevel() + " and " + late.getLevelingStats().getBankedLevel());
		check(helper, early.getMaxHealth() < late.getMaxHealth() && early.getAttribute(Attributes.ATTACK_DAMAGE).getBaseValue() < late.getAttribute(Attributes.ATTACK_DAMAGE).getBaseValue(), "early promotion: less health and damage (" + early.getMaxHealth() + " < " + late.getMaxHealth() + ")");

		//4. experience per level follows the current level: level 0 -> 1 needs (1 + 3)^2 = 16 whatever is banked
		check(helper, late.getLevelingStats().getLevel() == 0 && late.getLevelingStats().getExperienceForNextLevel() == 16, "after promotion the next level needs 16 xp (level 1), got " + late.getLevelingStats().getExperienceForNextLevel());
		late.getLevelingStats().addExperience(16);
		check(helper, late.getLevelingStats().getLevel() == 1 && late.getLevelingStats().getEffectiveLevel() == 11, "16 xp: level 1, effective 11, got " + late.getLevelingStats().getLevel() + " / " + late.getLevelingStats().getEffectiveLevel());

		//5. banked levels survive save, repack and a job change
		late.getLevelingStats().setLevel(4);
		double lateHealth = late.getMaxHealth();
		double lateDamage = late.getAttribute(Attributes.ATTACK_DAMAGE).getBaseValue();
		CompoundTag saved = new CompoundTag();
		late.saveWithoutId(saved);
		saved.remove("UUID");
		NpcCombat loaded = owned(helper, "combat", "soldier", 6, 4);
		loaded.load(saved);
		check(helper, loaded.getTier() == 2 && loaded.getLevelingStats().getBankedLevel() == 10 && loaded.getLevelingStats().getBankedBaseLevel() == 10 && loaded.getLevelingStats().getLevel() == 4, "save and load keep tier 2, banked 10, level 4");
		check(helper, Math.abs(loaded.getMaxHealth() - lateHealth) < 1e-6 && Math.abs(loaded.getAttribute(Attributes.ATTACK_DAMAGE).getBaseValue() - lateDamage) < 1e-6, "save and load keep health and damage: " + loaded.getMaxHealth() + "/" + lateHealth + ", " + loaded.getAttribute(Attributes.ATTACK_DAMAGE).getBaseValue() + "/" + lateDamage);
		NpcBase unpacked = net.shadowmage.ancientwarfare.npc.item.ItemNpcSpawner.createNpcFromItem(helper.getLevel(), net.shadowmage.ancientwarfare.npc.item.ItemNpcSpawner.getSpawnerItemForNpc(late));
		check(helper, unpacked != null && unpacked.getTier() == 2 && unpacked.getLevelingStats().getBankedBaseLevel() == 10, "repack keeps tier 2 and the banked levels");
		place(helper, unpacked, 8, 4);
		unpacked.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
		check(helper, unpacked.getLevelingStats().getBankedLevel() == 10 && Math.abs(unpacked.getAttribute(Attributes.ATTACK_DAMAGE).getBaseValue() - lateDamage) < 1e-6, "repack keeps the soldier's banked levels and damage: " + unpacked.getLevelingStats().getBankedLevel() + ", " + unpacked.getAttribute(Attributes.ATTACK_DAMAGE).getBaseValue() + "/" + lateDamage);
		//job change: a bow makes it an archer (its own levels, nothing banked for archer); back to the sword, the soldier's are there
		late.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.BOW));
		check(helper, "combat.archer".equals(late.getNpcFullType()) && late.getLevelingStats().getBankedLevel() == 0 && late.getLevelingStats().getBankedBaseLevel() == 10, "as an archer: nothing banked for the archer job, general banked 10 (health) kept; type " + late.getNpcFullType());
		late.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
		check(helper, "combat.soldier".equals(late.getNpcFullType()) && late.getLevelingStats().getBankedLevel() == 10 && late.getLevelingStats().getEffectiveLevel() == 14, "back to soldier: banked 10, effective 14, got " + late.getLevelingStats().getBankedLevel() + " / " + late.getLevelingStats().getEffectiveLevel());

		//6. a 1.0 save (no tier, no banked keys) and a save with the never-released promotionBonus key
		CompoundTag old = new CompoundTag();
		late.saveWithoutId(old);
		old.remove("UUID");
		old.remove("tier");
		CompoundTag stats = old.getCompound("levelingStats");
		check(helper, stats.contains("bankedLevel") && stats.contains("bankedList"), "the banked keys are written (levelingStats." + stats.getAllKeys() + ")");
		stats.remove("bankedLevel");
		stats.remove("bankedList");
		old.putDouble("promotionBonus", 0.25D);
		NpcCombat oldNpc = owned(helper, "combat", "soldier", 2, 6);
		oldNpc.load(old);
		check(helper, oldNpc.getTier() == 1 && oldNpc.getLevelingStats().getBankedLevel() == 0 && oldNpc.getLevelingStats().getBankedBaseLevel() == 0, "a 1.0 save: tier 1, nothing banked");
		NpcCombat never = owned(helper, "combat", "soldier", 4, 6);
		CompoundTag neverTag = new CompoundTag();
		never.saveWithoutId(neverTag);
		check(helper, !neverTag.getCompound("levelingStats").contains("bankedLevel") && !neverTag.getCompound("levelingStats").contains("bankedList") && !neverTag.contains("promotionBonus"), "an NPC never promoted writes no banked keys and no promotionBonus");
	}

	private static void checkKeep(GameTestHelper helper, NpcCombat soldier, double baseHealth, double baseAttack, int effective, int tier, double[] expected, String what, StringBuilder log) {
		double step = Math.pow(1.25D, tier - 1);
		double health = soldier.getAttribute(Attributes.MAX_HEALTH).getBaseValue();
		double damage = soldier.getAttribute(Attributes.ATTACK_DAMAGE).getBaseValue();
		check(helper, soldier.getLevelingStats().getEffectiveLevel() == effective && soldier.getLevelingStats().getEffectiveBaseLevel() == effective, what + ": effective level " + effective + ", got " + soldier.getLevelingStats().getEffectiveLevel() + " / " + soldier.getLevelingStats().getEffectiveBaseLevel());
		check(helper, Math.abs(health - (baseHealth + effective) * step) < 1e-6, what + ": health (base + effective level) x step = " + (baseHealth + effective) * step + ", got " + health);
		check(helper, Math.abs(damage - baseAttack * (1 + effective * AWNPCStatics.npcLevelDamageMultiplier) * step) < 1e-6, what + ": damage formula, got " + damage);
		boolean match = Math.abs(health - expected[0]) <= 0.06D && Math.abs(damage - expected[1]) <= 0.006D;
		log.append(String.format("%s %.3f / %.4f (expected %s / %s%s); ", what, health, damage, expected[0], expected[1], match ? "" : " DIFFERENT"));
	}

	private static net.shadowmage.ancientwarfare.npc.container.ContainerNpcInventory openInventory(Player player, NpcBase npc) {
		net.shadowmage.ancientwarfare.core.container.ContainerBase container = net.shadowmage.ancientwarfare.core.network.NetworkHandler.createContainerForTest(net.shadowmage.ancientwarfare.core.network.NetworkHandler.GUI_NPC_INVENTORY, player, npc.getId(), 0, 0);
		if (!(container instanceof net.shadowmage.ancientwarfare.npc.container.ContainerNpcInventory inventory)) {
			throw new GameTestAssertException("the npc inventory container was not created");
		}
		return inventory;
	}

	/*
	 * the faction trader's setup screen: a creative player's template pick (GuiNpcFactionTradeSetup.templateSelectScreen)
	 * names the template, and the server applies it from its own registry. The trader keeps the template's trades and
	 * stays in the world; it is loaded from save data, as every trader in a world is after one save, so it despawns
	 * when its list is empty. An unknown name changes nothing. A survival player's pick changes nothing either; that
	 * part uses a fake player, since the mock server player is creative whatever its game mode.
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 100, batch = "factionTradeTemplatePick")
	public static void factionTradeTemplatePickKeepsTrader(GameTestHelper helper) {
		if (net.shadowmage.ancientwarfare.gametest.GameTestSupport.skipMockServerPlayerTestWithEpicFight(helper, "factionTradeTemplatePickKeepsTrader")) {
			return;
		}
		ServerLevel level = helper.getLevel();
		net.minecraft.world.entity.EntityType<?> type = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.get(
				net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(AncientWarfare.MOD_ID, "faction.trader"));
		Entity created = type.create(level);
		check(helper, created instanceof net.shadowmage.ancientwarfare.npc.entity.faction.NpcFactionTrader, "no faction trader: " + created);
		net.shadowmage.ancientwarfare.npc.entity.faction.NpcFactionTrader trader = (net.shadowmage.ancientwarfare.npc.entity.faction.NpcFactionTrader) created;
		trader.load(trader.saveWithoutId(new CompoundTag()));
		trader.getTradeList().addNewTrade();
		trader.getTradeList().get(0).setInputStack(0, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.GOLD_INGOT, 3));
		trader.getTradeList().get(0).setOutputStack(0, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.BREAD));
		BlockPos at = helper.absolutePos(new BlockPos(2, 2, 2));
		trader.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0F, 0F);
		trader.setNoAi(true);
		level.addFreshEntity(trader);

		net.shadowmage.ancientwarfare.npc.registry.FactionTradeListTemplate template = net.shadowmage.ancientwarfare.npc.registry.FactionTradeListRegistry.getDefaults().get("Librarian");
		check(helper, template != null, "no Librarian trade template");
		int expected = template.toTradeList().size();
		check(helper, expected > 1, "the Librarian template has " + expected + " trades");

		net.minecraft.server.level.ServerPlayer player = helper.makeMockServerPlayerInLevel();
		player.moveTo(at.getX() + 1.5, at.getY(), at.getZ() + 0.5);
		net.shadowmage.ancientwarfare.core.container.ContainerBase c = net.shadowmage.ancientwarfare.core.network.NetworkHandler.createContainerForTest(
				net.shadowmage.ancientwarfare.core.network.NetworkHandler.GUI_NPC_FACTION_TRADE_SETUP, player, trader.getId(), 0, 0);
		CompoundTag pick = new CompoundTag();
		pick.putString("applyTemplate", "Librarian");
		CompoundTag unknown = new CompoundTag();
		unknown.putString("applyTemplate", "no such template");
		try {
			net.minecraft.server.level.ServerPlayer survivor = net.neoforged.neoforge.common.util.FakePlayerFactory.get(level,
					new com.mojang.authlib.GameProfile(java.util.UUID.nameUUIDFromBytes("aw-template-survivor".getBytes(java.nio.charset.StandardCharsets.UTF_8)), "aw-template-survivor"));
			survivor.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
			survivor.moveTo(at.getX() + 1.5, at.getY(), at.getZ() + 0.5);
			check(helper, !survivor.isCreative(), "the fake player is creative");
			net.shadowmage.ancientwarfare.core.container.ContainerBase survival = net.shadowmage.ancientwarfare.core.network.NetworkHandler.createContainerForTest(
					net.shadowmage.ancientwarfare.core.network.NetworkHandler.GUI_NPC_FACTION_TRADE_SETUP, survivor, trader.getId(), 0, 0);
			survival.handlePacketData(pick);
			check(helper, trader.getTradeList().size() == 1, "a survival player's pick changed the trades to " + trader.getTradeList().size());
			c.handlePacketData(unknown);
			check(helper, trader.getTradeList().size() == 1, "an unknown template changed the trades to " + trader.getTradeList().size());
			c.handlePacketData(pick);
			check(helper, trader.getTradeList().size() == expected, "the trader has " + trader.getTradeList().size() + " trades after the pick, the template " + expected);
		}
		catch (RuntimeException e) {
			level.getServer().getPlayerList().remove(player);
			trader.discard();
			throw e;
		}
		helper.runAfterDelay(20, () -> {
			try {
				check(helper, trader.isAlive() && !trader.isRemoved(), "the trader left the world after the template pick (" + trader.getRemovalReason() + ")");
				check(helper, trader.getTradeList().size() == expected, "20 ticks after the pick the trader has " + trader.getTradeList().size() + " trades, the template " + expected);
			}
			finally {
				level.getServer().getPlayerList().remove(player);
				trader.discard();
			}
			helper.succeed();
		});
	}
	/* a faction trader as every trader in a world is after one save: loaded from save data, with one trade */
	private static net.shadowmage.ancientwarfare.npc.entity.faction.NpcFactionTrader loadedTrader(GameTestHelper helper, BlockPos rel) {
		ServerLevel level = helper.getLevel();
		net.minecraft.world.entity.EntityType<?> type = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.get(
				net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(AncientWarfare.MOD_ID, "faction.trader"));
		Entity created = type.create(level);
		check(helper, created instanceof net.shadowmage.ancientwarfare.npc.entity.faction.NpcFactionTrader, "no faction trader: " + created);
		net.shadowmage.ancientwarfare.npc.entity.faction.NpcFactionTrader trader = (net.shadowmage.ancientwarfare.npc.entity.faction.NpcFactionTrader) created;
		trader.load(trader.saveWithoutId(new CompoundTag()));
		trader.getTradeList().addNewTrade();
		trader.getTradeList().get(0).setInputStack(0, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.GOLD_INGOT, 3));
		trader.getTradeList().get(0).setOutputStack(0, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.BREAD));
		BlockPos at = helper.absolutePos(rel);
		trader.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0F, 0F);
		trader.setNoAi(true);
		level.addFreshEntity(trader);
		return trader;
	}

	/*
	 * a template none of whose trades the trader could keep (all name items of mods that are not installed, as the
	 * shipped "Bar drinks") is refused: the trader keeps its trades and stays in the world
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 100, batch = "factionTradeTemplateRefused")
	public static void factionTradeTemplateWithoutUsableTradesIsRefused(GameTestHelper helper) {
		if (net.shadowmage.ancientwarfare.gametest.GameTestSupport.skipMockServerPlayerTestWithEpicFight(helper, "factionTradeTemplateWithoutUsableTradesIsRefused")) {
			return;
		}
		net.shadowmage.ancientwarfare.npc.registry.FactionTradeListTemplate template = net.shadowmage.ancientwarfare.npc.registry.FactionTradeListRegistry.getDefaults().get("Bar drinks");
		check(helper, template != null && template.toTradeList().size() > 0, "no \"Bar drinks\" template with trades");
		net.shadowmage.ancientwarfare.npc.trade.FactionTradeList usable = new net.shadowmage.ancientwarfare.npc.trade.FactionTradeList();
		usable.deserializeNBT(template.toTradeList().serializeNBT());
		check(helper, usable.isEmpty(), "\"Bar drinks\" has " + usable.size() + " usable trades here; the test needs a template without one");
		ServerLevel level = helper.getLevel();
		net.shadowmage.ancientwarfare.npc.entity.faction.NpcFactionTrader trader = loadedTrader(helper, new BlockPos(2, 2, 2));
		net.minecraft.server.level.ServerPlayer player = helper.makeMockServerPlayerInLevel();
		player.moveTo(trader.getX() + 1, trader.getY(), trader.getZ());
		try {
			net.shadowmage.ancientwarfare.core.container.ContainerBase c = net.shadowmage.ancientwarfare.core.network.NetworkHandler.createContainerForTest(
					net.shadowmage.ancientwarfare.core.network.NetworkHandler.GUI_NPC_FACTION_TRADE_SETUP, player, trader.getId(), 0, 0);
			CompoundTag pick = new CompoundTag();
			pick.putString("applyTemplate", "Bar drinks");
			c.handlePacketData(pick);
		}
		catch (RuntimeException e) {
			level.getServer().getPlayerList().remove(player);
			trader.discard();
			throw e;
		}
		helper.runAfterDelay(20, () -> {
			try {
				check(helper, trader.isAlive() && !trader.isRemoved(), "the trader left the world after a pick of a template without usable trades (" + trader.getRemovalReason() + ")");
				check(helper, trader.getTradeList().size() == 1, "the trader has " + trader.getTradeList().size() + " trades, it had 1");
			}
			finally {
				level.getServer().getPlayerList().remove(player);
				trader.discard();
			}
			helper.succeed();
		});
	}

	/*
	 * the setup screen saved with every trade deleted: the trader stays (with no trades), also after a save and load. A
	 * trader loaded with an empty list that nobody saved that way still leaves the world, as in 1.12.
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 100, batch = "factionTradeSetupEmptied")
	public static void factionTradeSetupSavedEmptyKeepsTrader(GameTestHelper helper) {
		if (net.shadowmage.ancientwarfare.gametest.GameTestSupport.skipMockServerPlayerTestWithEpicFight(helper, "factionTradeSetupSavedEmptyKeepsTrader")) {
			return;
		}
		ServerLevel level = helper.getLevel();
		net.shadowmage.ancientwarfare.npc.entity.faction.NpcFactionTrader trader = loadedTrader(helper, new BlockPos(2, 2, 2));
		net.shadowmage.ancientwarfare.npc.entity.faction.NpcFactionTrader stray = loadedTrader(helper, new BlockPos(6, 2, 6));
		stray.getTradeList().clear();
		net.minecraft.server.level.ServerPlayer player = helper.makeMockServerPlayerInLevel();
		player.moveTo(trader.getX() + 1, trader.getY(), trader.getZ());
		net.shadowmage.ancientwarfare.npc.entity.faction.NpcFactionTrader[] reloaded = new net.shadowmage.ancientwarfare.npc.entity.faction.NpcFactionTrader[1];
		try {
			net.shadowmage.ancientwarfare.core.container.ContainerBase c = net.shadowmage.ancientwarfare.core.network.NetworkHandler.createContainerForTest(
					net.shadowmage.ancientwarfare.core.network.NetworkHandler.GUI_NPC_FACTION_TRADE_SETUP, player, trader.getId(), 0, 0);
			CompoundTag saved = new CompoundTag();
			saved.put("tradeData", new net.shadowmage.ancientwarfare.npc.trade.FactionTradeList().serializeNBT());
			c.handlePacketData(saved);
		}
		catch (RuntimeException e) {
			level.getServer().getPlayerList().remove(player);
			trader.discard();
			stray.discard();
			throw e;
		}
		helper.runAfterDelay(20, () -> {
			try {
				check(helper, trader.isAlive() && !trader.isRemoved(), "the trader left the world after its setup was saved with no trades (" + trader.getRemovalReason() + ")");
				check(helper, trader.getTradeList().isEmpty(), "the trader has " + trader.getTradeList().size() + " trades, the setup saved none");
				check(helper, stray.isRemoved(), "a loaded trader with no trades that nobody set up stayed in the world");
				//a save and load of the emptied trader: it stays
				Entity copy = trader.getType().create(level);
				check(helper, copy instanceof net.shadowmage.ancientwarfare.npc.entity.faction.NpcFactionTrader, "no copy");
				copy.load(trader.saveWithoutId(new CompoundTag()));
				copy.setUUID(java.util.UUID.randomUUID());
				reloaded[0] = (net.shadowmage.ancientwarfare.npc.entity.faction.NpcFactionTrader) copy;
				level.addFreshEntity(copy);
				trader.discard();
			}
			catch (RuntimeException e) {
				level.getServer().getPlayerList().remove(player);
				trader.discard();
				throw e;
			}
		});
		helper.runAfterDelay(40, () -> {
			try {
				check(helper, reloaded[0].isAlive() && !reloaded[0].isRemoved(), "after a save and load the emptied trader left the world (" + reloaded[0].getRemovalReason() + ")");
			}
			finally {
				level.getServer().getPlayerList().remove(player);
				reloaded[0].discard();
			}
			helper.succeed();
		});
	}

	/*
	 * A forged skin setting with an over-long player name or type name is cut to what the clients' spawn data reader
	 * takes; before, every client that loaded the NPC failed to read it.
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE)
	public static void npcForgedSkinTextReachesClients(GameTestHelper helper) {
		if (net.shadowmage.ancientwarfare.gametest.GameTestSupport.skipMockServerPlayerTestWithEpicFight(helper, "npcForgedSkinTextReachesClients")) {
			return;
		}
		floor(helper);
		NpcCombat npc = owned(helper, "combat", "soldier", 4, 4);
		npc.setNoAi(true);
		net.minecraft.server.level.ServerPlayer player = helper.makeMockServerPlayerInLevel();
		npc.setOwnerName(player.getGameProfile().getName());
		player.setPos(npc.getX() + 1, npc.getY(), npc.getZ());
		NpcCombat copy = null;
		try {
			net.shadowmage.ancientwarfare.core.container.ContainerBase container = net.shadowmage.ancientwarfare.core.network.NetworkHandler
					.createContainerForTest(net.shadowmage.ancientwarfare.core.network.NetworkHandler.GUI_NPC_INVENTORY, player, npc.getId(), 0, 0);
			for (String type : new String[]{"player", "npc_type"}) {
				CompoundTag skin = new CompoundTag();
				skin.putString("skinTypeSelected", type);
				skin.putString("playerName", "n".repeat(200));
				skin.putString("npcTypeName", "t".repeat(200));
				skin.putBoolean("random", true);
				CompoundTag forged = new CompoundTag();
				forged.put("skinSettings", skin);
				container.handlePacketData(forged);
				net.minecraft.network.RegistryFriendlyByteBuf buffer = new net.minecraft.network.RegistryFriendlyByteBuf(io.netty.buffer.Unpooled.buffer(), helper.getLevel().registryAccess());
				npc.writeSpawnData(buffer);
				copy = (NpcCombat) npc.getType().create(helper.getLevel());
				try {
					copy.readSpawnData(buffer);
				}
				catch (RuntimeException e) {
					throw new GameTestAssertException("a client cannot read the NPC with a forged " + type + " skin: " + e);
				}
				check(helper, copy.getSkinSettings().getPlayerName().length() <= 40 && copy.getSkinSettings().getNpcTypeName().length() <= 30,
						"a forged skin text reached the client uncut");
			}
			container.removed(player);
		}
		finally {
			npc.discard();
			helper.getLevel().getServer().getPlayerList().remove(player);
		}
		helper.succeed();
	}

	/*
	 * A baton's ordinary commands go only to NPCs the player may still command: an NPC that changed owner (or whose owner
	 * the player no longer shares a team with) ignores an old baton, as worksite and follow commands already did.
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE)
	public static void batonSkipsNpcsNoLongerCommanded(GameTestHelper helper) {
		if (net.shadowmage.ancientwarfare.gametest.GameTestSupport.skipMockServerPlayerTestWithEpicFight(helper, "batonSkipsNpcsNoLongerCommanded")) {
			return;
		}
		floor(helper);
		net.minecraft.server.level.ServerPlayer player = helper.makeMockServerPlayerInLevel();
		NpcCombat own = owned(helper, "combat", "soldier", 4, 4);
		NpcCombat given = owned(helper, "combat", "soldier", 6, 4);
		own.setNoAi(true);
		given.setNoAi(true);
		try {
			own.setOwnerName(player.getGameProfile().getName());
			given.setOwnerName(player.getGameProfile().getName());
			ItemStack baton = new ItemStack(net.shadowmage.ancientwarfare.npc.init.AWNPCItems.WOODEN_COMMAND_BATON.get());
			net.shadowmage.ancientwarfare.npc.item.ItemCommandBaton.selectForDemo(baton, List.of(own, given));
			player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, baton);
			given.setOwnerName("Someone_Else"); //handed to another player after the baton picked it
			BlockPos target = helper.absolutePos(new BlockPos(5, 2, 7));
			net.shadowmage.ancientwarfare.npc.npc_command.NpcCommand.handleServerCommand(player, net.shadowmage.ancientwarfare.npc.npc_command.NpcCommand.CommandType.MOVE, true, target, 0);
			check(helper, own.getCurrentCommand().type == net.shadowmage.ancientwarfare.npc.npc_command.NpcCommand.CommandType.MOVE, "the player's own NPC did not take the move");
			check(helper, given.getCurrentCommand().type != net.shadowmage.ancientwarfare.npc.npc_command.NpcCommand.CommandType.MOVE, "an NPC that now belongs to someone else obeyed the old baton");
		}
		finally {
			own.discard();
			given.discard();
			helper.getLevel().getServer().getPlayerList().remove(player);
		}
		helper.succeed();
	}
}
