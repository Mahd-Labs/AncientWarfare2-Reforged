package net.shadowmage.ancientwarfare.npc.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.automation.init.AWAutomationBlocks;
import net.shadowmage.ancientwarfare.core.init.AWCoreItems;
import net.shadowmage.ancientwarfare.core.interfaces.IWorkSite;
import net.shadowmage.ancientwarfare.core.util.CostCounters;
import net.shadowmage.ancientwarfare.npc.entity.NpcBase;
import net.shadowmage.ancientwarfare.npc.entity.NpcCombat;
import net.shadowmage.ancientwarfare.npc.entity.NpcCourier;
import net.shadowmage.ancientwarfare.npc.entity.NpcWorker;
import net.shadowmage.ancientwarfare.npc.init.AWNPCEntities;
import net.shadowmage.ancientwarfare.npc.init.AWNPCItems;
import net.shadowmage.ancientwarfare.npc.orders.RoutingOrder;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/*
 * Cost checks that count work instead of timing it, so they can run side by side with the rest of the battery: path
 * searches, pathfinder node checks, entity scans, sight checks, worksite block scans and sync sends (CostCounters),
 * counted per NPC and per worksite over a fixed stretch after a warm-up. Each test logs one line
 * "COST <test> <count>=<value> ..." and fails when a count is over its budget (BUDGETS). Budgets are set from runs of
 * the last merged build (the highest value seen x 1.3, or +2 for counts near 0) and raised only by a commit that says
 * why; a count without a budget is logged only.
 * What counts cannot see: garbage collection, chunk loading and generation, vanilla's own entity ticking, client
 * cost and the work per call (a search that stays counted the same but visits more nodes per call shows in pathNodes
 * only).
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class CostGameTests {
	private static final String TEMPLATE = "npc_empty";
	private static final String OWNER = "AwTestOwner";

	/*
	 * "<test> <count>" -> the most allowed. Counts per NPC are per 100 ticks (path searches, nodes, sync sends) or per
	 * tick (scans, sight checks); per worksite per tick (block scans) or per 100 ticks (sync sends).
	 */
	static final Map<String, Double> BUDGETS = new LinkedHashMap<>();

	static {
		//the close chase of 52e51ca started about 69 flee path searches per courier per 100 ticks; fleeing now picks a
		//spot at most every 40 ticks (one or two searches) and goes home or to the town hall
		BUDGETS.put("costFleePen pathSearches/npc/100t", 8.0);
		//the rest: the highest value seen in three measuring runs (the flee pen: the
		//the merged design) x 1.3, with small floors for counts near 0
		budget("costFleePen", "failedPathSearches/npc/100t", 5);
		budget("costFleePen", "pathNodes/npc/100t", 7000);
		budget("costFleePen", "entityScans/npc/t", 0.55);
		budget("costFleePen", "sightChecks/npc/t", 3.0);
		budget("costFleePen", "syncSends/npc/100t", 2.0);
		//runs gave 0.75-0.85 with one 1.45 under Epic Fight, so the +2 floor of the other near-zero counts
		budget("costIdleWorkers", "pathSearches/npc/100t", 2.0);
		budget("costIdleWorkers", "failedPathSearches/npc/100t", 0.5);
		//20 runs with the filled floor: the crowd walking to the farm is 33.9 (32.7 to 44.1 with ordinary wanders); one
		//wander to a spot that can't be reached is a full search, +38.2 (1 run in 20, 72.1). 85 = the crowd, one full
		//search and the ordinary wanders seen; two full searches (110) fail
		budget("costIdleWorkers", "pathNodes/npc/100t", 85);
		budget("costIdleWorkers", "entityScans/npc/t", 0.1);
		budget("costIdleWorkers", "sightChecks/npc/t", 0.1);
		budget("costIdleWorkers", "syncSends/npc/100t", 0.5);
		budget("costBusyWorksites", "blockScans/site/t", 0.67);
		budget("costBusyWorksites", "syncSends/site/100t", 0.5);
		budget("costBusyWorksites", "pathSearches/npc/100t", 0.5);
		budget("costBusyWorksites", "pathNodes/npc/100t", 50);
		budget("costBusyWorksites", "entityScans/npc/t", 0.09);
		budget("costGuardsWithTarget", "sightChecks/npc/t", 6.6);
		budget("costGuardsWithTarget", "entityScans/npc/t", 0.65);
		budget("costGuardsWithTarget", "pathSearches/npc/100t", 0.5);
		//20 runs with the filled floor: 0 to 3.4 in 15; a search that does not reach its place costs 41.6 to 44.8 (4 runs),
		//two of them 83.2 (1 run). 135 = three of those; four fail
		budget("costGuardsWithTarget", "pathNodes/npc/100t", 135);
		budget("costCourierLoop", "pathSearches/npc/100t", 0.5);
		budget("costCourierLoop", "pathNodes/npc/100t", 26);
		budget("costCourierLoop", "entityScans/npc/t", 0.09);
		budget("costWarehouse", "blockScans/site/t", 0.1);
		budget("costWarehouse", "syncSends/site/100t", 0.5);
		//a worker walking against a walled-off worksite: 23 searches and 30,000 nodes per 100 ticks before the path
		//back-off (NpcNavigator.waitsAfterFailedSearch), 0.6 and 490-640 with it
		budget("costUnreachableSite", "pathSearches/npc/100t", 2.0);
		budget("costUnreachableSite", "failedPathSearches/npc/100t", 2.0);
		budget("costUnreachableSite", "pathNodes/npc/100t", 1000);
	}

	private static void budget(String test, String count, double most) {
		BUDGETS.put(test + " " + count, most);
	}

	/* ------------------------------------------------------------------ the scenes */

	/* T1: 20 couriers in the closed pen, chased by 3 zombies that cannot hurt them */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 400, batch = "costFleePen")
	public static void costFleePen(GameTestHelper helper) {
		floor(helper);
		List<NpcBase> npcs = new ArrayList<>();
		for (int i = 0; i < 20; i++) {
			npcs.add(owned(helper, "courier", "", 2 + (i % 5) * 3, 2 + (i / 5) * 3));
		}
		for (int i = 0; i < 3; i++) {
			harmlessZombie(helper, 2 + i * 5, 14, false);
		}
		measure(helper, "costFleePen", npcs, List.of(), 40, 200, () -> null);
	}

	/*
	 * T2: 20 farmers assigned to a crop farm that has no work (no farmland, no seeds). The assignment keeps them from
	 * picking up the worksites of tests next to this one (they did, could not reach them and searched paths all along).
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 400, batch = "costIdleWorkers")
	public static void costIdleWorkers(GameTestHelper helper) {
		floor(helper);
		BlockPos farmPos = new BlockPos(8, 2, 14);
		helper.setBlock(farmPos, AWAutomationBlocks.CROP_FARM.get());
		net.shadowmage.ancientwarfare.automation.tile.worksite.cropfarm.WorkSiteCropFarm farm = helper.getBlockEntity(farmPos);
		farm.setBounds(helper.absolutePos(new BlockPos(6, 2, 12)), helper.absolutePos(new BlockPos(10, 2, 13)));
		List<NpcBase> npcs = new ArrayList<>();
		for (int i = 0; i < 20; i++) {
			NpcWorker worker = owned(helper, "worker", "", 2 + (i % 5) * 3, 2 + (i / 5) * 2);
			worker.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_HOE));
			assign(helper, worker, farm, "crop farm without work");
			npcs.add(worker);
		}
		measure(helper, "costIdleWorkers", npcs, List.of(), 40, 200, () -> farm.hasWork() ? "the crop farm has work" : null);
	}

	/*
	 * T7: 4 miners, not assigned, next to a quarry with work that they cannot reach (a closed stone box around it).
	 * They pick it on their own, walk against the box and give it up after 10 seconds without getting closer (then for
	 * a minute). Meanwhile they search for it again only after 1, 2, then 4 seconds (the path back-off).
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 400, batch = "costUnreachableSite")
	public static void costUnreachableSite(GameTestHelper helper) {
		floor(helper);
		for (int x = 9; x <= 15; x++) {
			for (int z = 9; z <= 15; z++) {
				for (int y = 2; y <= 6; y++) {
					boolean wall = x == 9 || z == 9 || y == 6;
					if (wall) {
						helper.setBlock(new BlockPos(x, y, z), Blocks.STONE);
					}
				}
			}
		}
		for (int x = 12; x <= 14; x++) {
			for (int z = 12; z <= 14; z++) {
				helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
			}
		}
		BlockPos quarryPos = new BlockPos(11, 2, 11);
		helper.setBlock(quarryPos, AWAutomationBlocks.QUARRY.get());
		net.shadowmage.ancientwarfare.automation.tile.worksite.WorkSiteQuarry quarry = helper.getBlockEntity(quarryPos);
		quarry.setBounds(helper.absolutePos(new BlockPos(12, 1, 12)), helper.absolutePos(new BlockPos(14, 1, 14)));
		List<NpcBase> npcs = new ArrayList<>();
		for (int i = 0; i < 4; i++) {
			npcs.add(owned(helper, "worker", "miner", 2 + i * 2, 3));
		}
		measure(helper, "costUnreachableSite", npcs, List.of(), 40, 200, () -> quarry.hasWork() ? null : "the quarry has no work");
	}

	/*
	 * The path back-off waits only after a search that really fails. Vanilla moves a target inside a solid block up to the
	 * first air above it; for a block with another block on top (a worksite under a roof, a chest under a shelf) that
	 * spot can't be stood on, so vanilla says "not reached" although the path ends right next to the block. That must not
	 * make the NPC wait. A place inside a closed box still counts as failed.
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 100, batch = "pathBackOffSolid")
	public static void pathBackOffOnlyWhenNotReached(GameTestHelper helper) {
		floor(helper);
		BlockPos solid = new BlockPos(12, 2, 3);
		helper.setBlock(solid, Blocks.CHEST);
		helper.setBlock(solid.above(), Blocks.STONE);
		for (int x = 9; x <= 13; x++) {
			for (int z = 9; z <= 13; z++) {
				for (int y = 2; y <= 4; y++) {
					if (x == 9 || x == 13 || z == 9 || z == 13 || y == 4) {
						helper.setBlock(new BlockPos(x, y, z), Blocks.STONE);
					}
				}
			}
		}
		BlockPos boxed = new BlockPos(11, 2, 11);
		NpcWorker npc = owned(helper, "worker", "miner", 2, 3);
		helper.runAfterDelay(5, () -> {
			if (!(npc.getNavigation() instanceof net.shadowmage.ancientwarfare.npc.ai.NpcNavigator navigator)) {
				throw new GameTestAssertException("the worker has no NpcNavigator");
			}
			navigator.reusePaths = true;
			BlockPos chest = helper.absolutePos(solid);
			net.minecraft.world.level.pathfinder.Path toChest = navigator.createPath(chest, 0);
			check(toChest != null && !toChest.canReach(), "vanilla calls a path to a covered block not reached (canReach " + (toChest == null ? "no path" : toChest.canReach()) + ")");
			navigator.noteSearch(chest, toChest);
			check(!navigator.waitsAfterFailedSearch(chest), "a path that ends next to the covered chest is no failed search: no wait (end " + (toChest.getEndNode() == null ? "none" : toChest.getEndNode().asBlockPos().toShortString()) + ", chest " + chest.toShortString() + ")");
			BlockPos inBox = helper.absolutePos(boxed);
			net.minecraft.world.level.pathfinder.Path toBox = navigator.createPath(inBox, 0);
			navigator.noteSearch(inBox, toBox);
			check(navigator.waitsAfterFailedSearch(inBox), "a path that stops outside the closed box is a failed search: wait");
			helper.succeed();
		});
	}

	/*
	 * T3: a small working base: 2 crop farms (farmland, seeds) and 2 quarries (stone below), each with its own
	 * worker assigned. Counted per worker and per worksite.
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 600, batch = "costBusyWorksites")
	public static void costBusyWorksites(GameTestHelper helper) {
		floor(helper);
		List<NpcBase> npcs = new ArrayList<>();
		List<BlockPos> sites = new ArrayList<>();
		for (int i = 0; i < 2; i++) {
			int x0 = 1 + i * 8;
			for (int x = x0 + 2; x <= x0 + 4; x++) {
				for (int z = 2; z <= 4; z++) {
					helper.setBlock(new BlockPos(x, 1, z), Blocks.FARMLAND);
				}
			}
			BlockPos farmPos = new BlockPos(x0, 2, 2);
			helper.setBlock(farmPos, AWAutomationBlocks.CROP_FARM.get());
			net.shadowmage.ancientwarfare.automation.tile.worksite.cropfarm.WorkSiteCropFarm farm = helper.getBlockEntity(farmPos);
			farm.setBounds(helper.absolutePos(new BlockPos(x0 + 2, 2, 2)), helper.absolutePos(new BlockPos(x0 + 4, 2, 4)));
			farm.plantableInventory.setStackInSlot(0, new ItemStack(Items.WHEAT_SEEDS, 64));
			NpcWorker farmer = owned(helper, "worker", "", x0 + 1, 6);
			farmer.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_HOE));
			assign(helper, farmer, farm, "crop farm " + i);
			npcs.add(farmer);
			sites.add(helper.absolutePos(farmPos));

			for (int x = x0 + 2; x <= x0 + 4; x++) {
				for (int z = 10; z <= 12; z++) {
					helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
				}
			}
			BlockPos quarryPos = new BlockPos(x0, 2, 10);
			helper.setBlock(quarryPos, AWAutomationBlocks.QUARRY.get());
			net.shadowmage.ancientwarfare.automation.tile.worksite.WorkSiteQuarry quarry = helper.getBlockEntity(quarryPos);
			quarry.setBounds(helper.absolutePos(new BlockPos(x0 + 2, 1, 10)), helper.absolutePos(new BlockPos(x0 + 4, 1, 12)));
			NpcWorker miner = owned(helper, "worker", "", x0 + 1, 8);
			miner.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_PICKAXE));
			assign(helper, miner, quarry, "quarry " + i);
			npcs.add(miner);
			sites.add(helper.absolutePos(quarryPos));
		}
		measure(helper, "costBusyWorksites", npcs, sites, 40, 400, () -> {
			int planted = 0;
			int dug = 0;
			for (int i = 0; i < 2; i++) {
				int x0 = 1 + i * 8;
				for (int x = x0 + 2; x <= x0 + 4; x++) {
					for (int z = 2; z <= 4; z++) {
						planted += helper.getBlockState(new BlockPos(x, 2, z)).is(Blocks.WHEAT) ? 1 : 0;
					}
					for (int z = 10; z <= 12; z++) {
						dug += helper.getBlockState(new BlockPos(x, 1, z)).isAir() ? 1 : 0;
					}
				}
			}
			return planted == 0 || dug == 0 ? "the scene did not work: " + planted + " wheat planted, " + dug + " blocks dug" : null;
		});
	}

	/* T4: 10 soldiers with 10 still zombies 12 blocks away behind a wall (the fight does not end) */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 400, batch = "costGuardsWithTarget")
	public static void costGuardsWithTarget(GameTestHelper helper) {
		floor(helper);
		for (int x = 0; x < 16; x++) {
			for (int y = 2; y <= 4; y++) {
				helper.setBlock(new BlockPos(x, y, 8), Blocks.STONE);
			}
		}
		List<NpcBase> npcs = new ArrayList<>();
		for (int i = 0; i < 10; i++) {
			NpcCombat soldier = owned(helper, "combat", "soldier", 1 + (i % 5) * 3, 2 + (i / 5) * 2);
			npcs.add(soldier);
			harmlessZombie(helper, 1 + (i % 5) * 3, 13 + (i / 5) * 2, true);
		}
		measure(helper, "costGuardsWithTarget", npcs, List.of(), 40, 200, () -> null);
	}

	/* T5: 10 couriers each looping 27 stacks between two chests 12 blocks apart */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 800, batch = "costCourierLoop")
	public static void costCourierLoop(GameTestHelper helper) {
		floor(helper);
		List<NpcBase> npcs = new ArrayList<>();
		for (int i = 0; i < 10; i++) {
			int x = 1 + (i % 5) * 3;
			int zA = i < 5 ? 1 : 8;
			ChestBlockEntity a = chest(helper, x, zA);
			ChestBlockEntity b = chest(helper, x, zA + 6);
			for (int slot = 0; slot < 27; slot++) {
				a.setItem(slot, new ItemStack(Items.COBBLESTONE, 64));
			}
			NpcCourier courier = owned(helper, "courier", "", x + 1, zA + 3);
			courier.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(AWCoreItems.BACKPACK.get()));
			ItemStack orders = new ItemStack(AWNPCItems.ROUTING_ORDER.get());
			RoutingOrder order = RoutingOrder.getRoutingOrder(orders);
			order.addRoutePoint(Direction.UP, a.getBlockPos());
			order.addRoutePoint(Direction.UP, b.getBlockPos());
			order.addRoutePoint(Direction.UP, b.getBlockPos());
			order.addRoutePoint(Direction.UP, a.getBlockPos());
			setRouteType(order, 0, RoutingOrder.RouteType.WITHDRAW_ALL_EXCEPT);
			setRouteType(order, 1, RoutingOrder.RouteType.DEPOSIT_ALL_EXCEPT);
			setRouteType(order, 2, RoutingOrder.RouteType.WITHDRAW_ALL_EXCEPT);
			setRouteType(order, 3, RoutingOrder.RouteType.DEPOSIT_ALL_EXCEPT);
			order.write(orders);
			courier.setItemStackToSlot(NpcBase.ORDER_SLOT, orders);
			npcs.add(courier);
		}
		measure(helper, "costCourierLoop", npcs, List.of(), 40, 600, () -> null);
	}

	/* T6: a warehouse (control, 4 storage blocks, 2 interfaces) fed 100 item kinds through an interface */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 400, batch = "costWarehouse")
	public static void costWarehouse(GameTestHelper helper) {
		floor(helper);
		BlockPos control = new BlockPos(1, 2, 1);
		helper.setBlock(control, AWAutomationBlocks.WAREHOUSE_CONTROL.get());
		for (int i = 0; i < 4; i++) {
			helper.setBlock(new BlockPos(3 + i, 2, 3), AWAutomationBlocks.WAREHOUSE_STORAGE.get().defaultBlockState()
					.setValue(net.shadowmage.ancientwarfare.automation.block.BlockWarehouseStorage.SIZE, net.shadowmage.ancientwarfare.automation.block.BlockWarehouseStorage.Size.SMALL));
		}
		helper.setBlock(new BlockPos(3, 2, 5), AWAutomationBlocks.WAREHOUSE_INTERFACE.get());
		helper.setBlock(new BlockPos(4, 2, 5), AWAutomationBlocks.WAREHOUSE_INTERFACE.get());
		net.shadowmage.ancientwarfare.automation.tile.warehouse2.TileWarehouse warehouse = helper.getBlockEntity(control);
		warehouse.setBounds(helper.absolutePos(new BlockPos(3, 2, 3)), helper.absolutePos(new BlockPos(8, 2, 6)));
		List<net.minecraft.world.item.Item> kinds = new ArrayList<>();
		for (net.minecraft.world.item.Item item : net.minecraft.core.registries.BuiltInRegistries.ITEM) {
			if (item != Items.AIR && kinds.size() < 100 && new ItemStack(item).getMaxStackSize() == 64) {
				kinds.add(item);
			}
		}
		net.neoforged.neoforge.items.IItemHandler input = helper.getLevel().getCapability(net.neoforged.neoforge.capabilities.Capabilities.ItemHandler.BLOCK,
				helper.absolutePos(new BlockPos(3, 2, 5)), Direction.UP);
		if (input == null) {
			throw new GameTestAssertException("the warehouse interface has no item handler");
		}
		int[] next = {0};
		helper.onEachTick(() -> {
			warehouse.addEnergyFromPlayer(null);
			//two kinds a tick into the interface (the warehouse takes them in on its own ticks)
			for (int n = 0; n < 2 && next[0] < kinds.size(); n++) {
				ItemStack left = net.neoforged.neoforge.items.ItemHandlerHelper.insertItem(input, new ItemStack(kinds.get(next[0]), 8), false);
				if (left.isEmpty()) {
					next[0]++;
				}
			}
		});
		List<BlockPos> sites = new ArrayList<>();
		sites.add(helper.absolutePos(control));
		sites.add(helper.absolutePos(new BlockPos(3, 2, 5)));
		sites.add(helper.absolutePos(new BlockPos(4, 2, 5)));
		measure(helper, "costWarehouse", List.of(), sites, 40, 200, () -> next[0] < 20 ? "the warehouse took only " + next[0] + " item kinds" : null);
	}

	/* ------------------------------------------------------------------ measuring */

	/* sceneProblem: null when the scene did what it should (checked at the end; a scene that does nothing measures nothing) */
	private static void measure(GameTestHelper helper, String name, List<NpcBase> npcs, List<BlockPos> sites, int warmup, int ticks, java.util.function.Supplier<String> sceneProblem) {
		CostCounters.enabled = true;
		List<CostCounters.Counts> npcStart = new ArrayList<>();
		List<CostCounters.Counts> siteStart = new ArrayList<>();
		long[] start = {-1};
		helper.onEachTick(() -> {
			long t = helper.getTick();
			if (start[0] < 0 && t >= warmup) {
				start[0] = t;
				for (NpcBase npc : npcs) {
					npcStart.add(CostCounters.ofEntity(npc));
				}
				for (BlockPos site : sites) {
					siteStart.add(CostCounters.ofPos(site));
				}
				return;
			}
			if (start[0] < 0 || t - start[0] < ticks) {
				return;
			}
			CostCounters.Counts perNpc = new CostCounters.Counts();
			for (int i = 0; i < npcs.size(); i++) {
				perNpc.add(CostCounters.ofEntity(npcs.get(i)).since(npcStart.get(i)));
			}
			CostCounters.Counts perSite = new CostCounters.Counts();
			for (int i = 0; i < sites.size(); i++) {
				perSite.add(CostCounters.ofPos(sites.get(i)).since(siteStart.get(i)));
			}
			Map<String, Double> values = new LinkedHashMap<>();
			if (!npcs.isEmpty()) {
				double n = npcs.size();
				double hundreds = ticks / 100D;
				values.put("pathSearches/npc/100t", perNpc.pathSearches / n / hundreds);
				values.put("failedPathSearches/npc/100t", perNpc.failedPathSearches / n / hundreds);
				values.put("pathNodes/npc/100t", perNpc.pathNodes / n / hundreds);
				values.put("entityScans/npc/t", perNpc.entityScans / n / ticks);
				values.put("entitiesReturned/npc/t", perNpc.entitiesReturned / n / ticks);
				values.put("sightChecks/npc/t", perNpc.sightChecks / n / ticks);
				values.put("syncSends/npc/100t", perNpc.syncSends / n / hundreds);
			}
			if (!sites.isEmpty()) {
				double s = sites.size();
				values.put("blockScans/site/t", perSite.blockScans / s / ticks);
				values.put("syncSends/site/100t", perSite.syncSends / s / (ticks / 100D));
			}
			StringBuilder line = new StringBuilder("COST " + name);
			List<String> over = new ArrayList<>();
			for (Map.Entry<String, Double> e : values.entrySet()) {
				line.append(' ').append(e.getKey()).append('=').append(String.format(java.util.Locale.ROOT, "%.3f", e.getValue()));
				Double budget = BUDGETS.get(name + " " + e.getKey());
				if (budget != null && e.getValue() > budget) {
					over.add(String.format(java.util.Locale.ROOT, "%s %.3f over the budget %.3f", e.getKey(), e.getValue(), budget));
				}
			}
			AncientWarfare.LOG.info(line.toString());
			String problem = sceneProblem.get();
			if (problem != null) {
				helper.fail(name + ": scene: " + problem);
			} else if (!over.isEmpty()) {
				helper.fail(name + ": " + String.join("; ", over));
			} else {
				helper.succeed();
			}
		});
	}

	/* ------------------------------------------------------------------ helpers */

	private static void check(boolean ok, String what) {
		if (!ok) {
			throw new GameTestAssertException(what);
		}
	}

	private static void floor(GameTestHelper helper) {
		for (int x = 0; x < 16; x++) {
			for (int z = 0; z < 16; z++) {
				helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
				helper.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
			}
		}
	}

	private static <T extends Entity> T place(GameTestHelper helper, T entity, int x, int z) {
		Vec3 pos = Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(x, 2, z)));
		entity.moveTo(pos.x, pos.y, pos.z, 0, 0);
		if (entity instanceof NpcBase npc) {
			npc.setHomeAreaAtCurrentPosition();
			npc.setHomeSetByPlayer(true);
		}
		helper.getLevel().addFreshEntity(entity);
		return entity;
	}

	@SuppressWarnings("unchecked")
	private static <T extends NpcBase> T owned(GameTestHelper helper, String type, String subType, int x, int z) {
		NpcBase npc = net.shadowmage.ancientwarfare.gametest.GameTestSupport.createNpcWithStarterGear(helper.getLevel(), type, subType, "");
		if (npc == null) {
			throw new GameTestAssertException("could not create npc " + type);
		}
		npc.setOwnerName(OWNER);
		npc.setFoodRemaining(6000);
		return (T) place(helper, npc, x, z);
	}

	/* a zombie that cannot hurt anyone (weakness), with a helmet against the sun; still = no AI */
	private static Zombie harmlessZombie(GameTestHelper helper, int x, int z, boolean still) {
		Zombie zombie = place(helper, EntityType.ZOMBIE.create(helper.getLevel()), x, z);
		zombie.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 20000, 10));
		zombie.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
		zombie.setNoAi(still);
		return zombie;
	}

	private static ChestBlockEntity chest(GameTestHelper helper, int x, int z) {
		BlockPos pos = new BlockPos(x, 2, z);
		helper.setBlock(pos, Blocks.CHEST);
		return (ChestBlockEntity) helper.getLevel().getBlockEntity(helper.absolutePos(pos));
	}

	private static void assign(GameTestHelper helper, NpcWorker worker, net.minecraft.world.level.block.entity.BlockEntity site, String what) {
		if (!(site instanceof IWorkSite workSite) || worker.assignWorksite(site.getBlockPos(), workSite) != NpcWorker.AssignResult.ASSIGNED) {
			throw new GameTestAssertException("the worker could not be assigned to the " + what);
		}
	}

	private static void setRouteType(RoutingOrder order, int index, RoutingOrder.RouteType type) {
		for (int i = 0; i < 20 && order.getEntries().get(index).getRouteType() != type; i++) {
			order.changeRouteType(index, false);
		}
	}
}
