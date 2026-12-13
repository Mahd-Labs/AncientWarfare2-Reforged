package net.shadowmage.ancientwarfare.automation.gametest;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.ForcedChunksSavedData;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.IItemHandler;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.automation.block.BlockTorqueBase;
import net.shadowmage.ancientwarfare.automation.block.BlockWarehouseStorage;
import net.shadowmage.ancientwarfare.automation.block.BlockWorksiteBase;
import net.shadowmage.ancientwarfare.automation.block.TorqueTier;
import net.shadowmage.ancientwarfare.automation.config.AWAutomationStatics;
import net.shadowmage.ancientwarfare.automation.gamedata.MailboxData;
import net.shadowmage.ancientwarfare.automation.init.AWAutomationBlocks;
import net.shadowmage.ancientwarfare.automation.render.property.AutomationProperties;
import net.shadowmage.ancientwarfare.automation.tile.TileMailbox;
import net.shadowmage.ancientwarfare.automation.tile.torque.TileFlywheelController;
import net.shadowmage.ancientwarfare.automation.tile.torque.TileHandCrankedGenerator;
import net.shadowmage.ancientwarfare.automation.tile.torque.TileStirlingGenerator;
import net.shadowmage.ancientwarfare.automation.tile.torque.TileTorqueShaft;
import net.shadowmage.ancientwarfare.automation.tile.torque.TileTorqueSidedCell;
import net.shadowmage.ancientwarfare.automation.tile.torque.multiblock.TileFlywheelStorage;
import net.shadowmage.ancientwarfare.automation.tile.warehouse2.TileWarehouse;
import net.shadowmage.ancientwarfare.automation.tile.warehouse2.TileWarehouseCraftingStation;
import net.shadowmage.ancientwarfare.automation.tile.warehouse2.TileWarehouseInterface;
import net.shadowmage.ancientwarfare.automation.tile.warehouse2.WarehouseInterfaceFilter;
import net.shadowmage.ancientwarfare.automation.tile.worksite.TileAutoCrafting;
import net.shadowmage.ancientwarfare.automation.tile.worksite.TileWorksiteBase;
import net.shadowmage.ancientwarfare.automation.tile.worksite.WorkSiteAnimalFarm;
import net.shadowmage.ancientwarfare.automation.tile.worksite.WorkSiteFishFarm;
import net.shadowmage.ancientwarfare.automation.tile.worksite.WorkSiteQuarry;
import net.shadowmage.ancientwarfare.automation.tile.worksite.cropfarm.WorkSiteCropFarm;
import net.shadowmage.ancientwarfare.automation.tile.worksite.treefarm.WorkSiteTreeFarm;
import net.shadowmage.ancientwarfare.core.config.AWCoreStatics;
import net.shadowmage.ancientwarfare.core.crafting.AWCraftingManager;
import net.shadowmage.ancientwarfare.core.crafting.ICraftingRecipe;
import net.shadowmage.ancientwarfare.core.gamedata.AWGameData;
import net.shadowmage.ancientwarfare.core.util.InventoryTools;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/*
 * Headless checks of the automation module (run with ./gradlew runGameTestServer). The template is an empty
 * 14x14x14 space. Worksites are worked through IWorkSite.addEnergyFromPlayer (the hammer / hand work path; it adds
 * torque exactly like a worker does) unless a test says otherwise.
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class AutomationGameTests {
	private static final String TEMPLATE = "automation_empty";

	private static void check(GameTestHelper helper, boolean condition, String message) {
		if (!condition) {
			helper.fail(message);
		}
	}

	private static int count(IItemHandler handler, Item item) {
		return InventoryTools.getCountOf(handler, s -> s.getItem() == item);
	}

	private static void work(GameTestHelper helper, TileWorksiteBase tile) {
		helper.onEachTick(() -> tile.addEnergyFromPlayer(null));
	}

	private static void fill(GameTestHelper helper, int x1, int y1, int z1, int x2, int y2, int z2, Block block) {
		for (int x = x1; x <= x2; x++) {
			for (int y = y1; y <= y2; y++) {
				for (int z = z1; z <= z2; z++) {
					helper.setBlock(x, y, z, block);
				}
			}
		}
	}

	//************************************** TORQUE ***************************************//

	/*
	 * 1.12 TileTorqueBase.applyPowerDrain: every tick the stored energy is multiplied by the efficiency factor
	 */
	/* a stock linker without its warehouse keeps each line's sign and value; only the shown count is 0, and it gives no
	 * signal even for a rule that 0 meets (as storage mods' level emitters do; 1.0 gave one) */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE)
	public static void stockLinkerKeepsSettingsWithoutWarehouse(GameTestHelper helper) {
		BlockPos pos = new BlockPos(2, 2, 2);
		helper.setBlock(pos, net.shadowmage.ancientwarfare.automation.init.AWAutomationBlocks.WAREHOUSE_STOCK_LINKER.get().defaultBlockState());
		if (!(helper.getBlockEntity(pos) instanceof net.shadowmage.ancientwarfare.automation.tile.warehouse2.TileWarehouseStockLinker linker)) {
			throw new net.minecraft.gametest.framework.GameTestAssertException("no stock linker tile");
		}
		java.util.List<net.shadowmage.ancientwarfare.automation.tile.warehouse2.TileWarehouseStockLinker.WarehouseStockFilter> lines = new java.util.ArrayList<>();
		lines.add(new net.shadowmage.ancientwarfare.automation.tile.warehouse2.TileWarehouseStockLinker.WarehouseStockFilter(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.WHEAT), 1, 7, 32));
		linker.setFilters(lines);
		var line = linker.getFilters().get(0);
		helper.assertTrue(line.equalitySignType == net.shadowmage.ancientwarfare.automation.tile.warehouse2.TileWarehouseStockLinker.EqualitySignType.GREATER_THAN,
				"the sign is kept (was reset to = without a warehouse)");
		helper.assertTrue(line.compareValue == 32, "the value is kept (was reset to 0 without a warehouse)");
		helper.assertTrue(line.getQuantity() == 0, "the shown count is 0 without a warehouse");
		//"wheat < 5" holds for a count of 0, but without a warehouse there is no signal
		lines.add(new net.shadowmage.ancientwarfare.automation.tile.warehouse2.TileWarehouseStockLinker.WarehouseStockFilter(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.WHEAT), 2, 0, 5));
		linker.setFilters(lines);
		helper.assertTrue(linker.getFilters().get(1).equalitySignType == net.shadowmage.ancientwarfare.automation.tile.warehouse2.TileWarehouseStockLinker.EqualitySignType.LESS_THAN, "the second line is wheat < 5");
		helper.assertFalse(linker.getEqualityHandle(), "no signal without a warehouse, though 0 < 5");
		helper.succeed();
	}

	/* the warehouse control's search: name, @mod, #tag, $tooltip; space = and, | = or */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE)
	public static void warehouseSearchSyntax(GameTestHelper helper) {
		net.minecraft.world.item.ItemStack iron = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_INGOT);
		java.util.function.Supplier<String> tip = () -> "a shiny bar";
		java.util.function.BiConsumer<String, Boolean> expect = (query, match) -> check(helper,
				new net.shadowmage.ancientwarfare.automation.gui.WarehouseSearch(query).matches(iron, tip) == match,
				"search \"" + query + "\" should " + (match ? "" : "not ") + "match an iron ingot");
		expect.accept("", true);
		expect.accept("IRON", true);
		expect.accept("shiny", false); //plain words look at the name only
		expect.accept("$shiny", true);
		expect.accept("@minecraft", true);
		expect.accept("@ancientwarfare", false);
		expect.accept("#ingots", true);
		expect.accept("#logs", false);
		expect.accept("iron @minecraft", true);
		expect.accept("iron gold", false);
		expect.accept("gold | iron", true);
		expect.accept("gold|@ancientwarfare", false);
		helper.succeed();
	}

	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE)
	public static void torqueLossMaths(GameTestHelper helper) {
		BlockPos pos = new BlockPos(2, 2, 2);
		helper.setBlock(pos, AWAutomationBlocks.TORQUE_SHAFT.get().defaultBlockState().setValue(AutomationProperties.TIER, TorqueTier.LIGHT).setValue(BlockTorqueBase.FACING, Direction.EAST));
		TileTorqueShaft shaft = helper.getBlockEntity(pos);
		check(helper, shaft.getMaxTorque(Direction.EAST) == AWAutomationStatics.low_transfer_max, "light shaft stores " + shaft.getMaxTorque(Direction.EAST));
		check(helper, shaft.getPrimaryFacing() == Direction.EAST, "the shaft faces east like its block state");
		check(helper, shaft.canOutputTorque(Direction.EAST) && shaft.canInputTorque(Direction.WEST) && !shaft.canInputTorque(Direction.EAST), "shaft: in at the back, out at the front");
		double added = shaft.addTorque(Direction.WEST, 20);
		check(helper, added == 20, "20 torque accepted, got " + added);
		double start = shaft.getTorqueStored(Direction.EAST);
		helper.runAfterDelay(10, () -> {
			double expected = start;
			long ticks = 0;
			//the tile ticked 10 times (or 9/11 depending on the tick order of the test and the tile)
			double stored = shaft.getTorqueStored(Direction.EAST);
			boolean match = false;
			for (int i = 0; i <= 12; i++) {
				if (Math.abs(expected - stored) < 1e-12) {
					match = true;
					ticks = i;
					break;
				}
				expected *= AWAutomationStatics.low_efficiency_factor;
			}
			check(helper, match && ticks >= 9 && ticks <= 11, "energy after 10 ticks is 20 * 0.9999^10, got " + stored + " (matched " + ticks + " ticks)");
			helper.succeed();
		});
	}

	/*
	 * stirling generator -> shaft line -> junction -> flywheel controller on top of a flywheel storage block
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 400)
	public static void torqueGeneratorConduitFlywheel(GameTestHelper helper) {
		BlockState shaftState = AWAutomationBlocks.TORQUE_SHAFT.get().defaultBlockState().setValue(BlockTorqueBase.FACING, Direction.EAST);
		helper.setBlock(new BlockPos(1, 3, 2), AWAutomationBlocks.STIRLING_GENERATOR.get().defaultBlockState().setValue(BlockTorqueBase.FACING, Direction.EAST));
		helper.setBlock(new BlockPos(2, 3, 2), shaftState);
		helper.setBlock(new BlockPos(3, 3, 2), shaftState);
		helper.setBlock(new BlockPos(4, 3, 2), AWAutomationBlocks.TORQUE_JUNCTION.get().defaultBlockState().setValue(BlockTorqueBase.FACING, Direction.EAST));
		helper.setBlock(new BlockPos(5, 2, 2), AWAutomationBlocks.FLYWHEEL_STORAGE.get());
		helper.setBlock(new BlockPos(5, 3, 2), AWAutomationBlocks.FLYWHEEL_CONTROLLER.get().defaultBlockState().setValue(BlockTorqueBase.FACING, Direction.EAST));
		TileStirlingGenerator generator = helper.getBlockEntity(new BlockPos(1, 3, 2));
		TileTorqueShaft shaft = helper.getBlockEntity(new BlockPos(3, 3, 2));
		TileTorqueSidedCell junction = helper.getBlockEntity(new BlockPos(4, 3, 2));
		TileFlywheelController controller = helper.getBlockEntity(new BlockPos(5, 3, 2));
		TileFlywheelStorage storage = helper.getBlockEntity(new BlockPos(5, 2, 2));
		storage.blockPlaced();
		check(helper, storage.isControl && storage.maxEnergyStored == AWAutomationStatics.low_storage_energy_max, "single light flywheel storage block is its own controller, max " + storage.maxEnergyStored);

		IItemHandler fuel = helper.getLevel().getCapability(Capabilities.ItemHandler.BLOCK, helper.absolutePos(new BlockPos(1, 3, 2)), Direction.UP);
		check(helper, fuel != null, "the stirling generator exposes its fuel slot");
		check(helper, !fuel.insertItem(0, new ItemStack(Items.STONE), true).isEmpty(), "stone is no fuel");
		check(helper, fuel.insertItem(0, new ItemStack(Items.COAL, 2), false).isEmpty(), "coal is fuel");

		helper.runAfterDelay(200, () -> {
			check(helper, generator.getBurnTime() > 0 && generator.getBurnTimeBase() == 1600, "one coal burns for 1600 ticks, base " + generator.getBurnTimeBase());
			check(helper, count(fuel, Items.COAL) == 1, "one coal was consumed");
			check(helper, junction.getConnections()[Direction.WEST.ordinal()] && junction.getConnections()[Direction.EAST.ordinal()], "the junction is connected to the shaft and the flywheel controller: " + java.util.Arrays.toString(junction.getConnections()) + " facing " + junction.getPrimaryFacing() + " cache " + java.util.Arrays.toString(junction.getTorqueCache()));
			double total = generator.getTorqueStored(Direction.EAST) + ((TileTorqueShaft) helper.getBlockEntity(new BlockPos(2, 3, 2))).getTorqueStored(Direction.EAST) + shaft.getTorqueStored(Direction.EAST);
			for (Direction d : Direction.values()) {
				total += junction.getTorqueStored(d);
			}
			total += controller.getTorqueStored(Direction.EAST) + controller.getTorqueStored(Direction.WEST) + storage.storedEnergy;
			//the generator adds stirling_generator_output (1.0) per burn tick; everything else only loses energy
			check(helper, storage.storedEnergy > 50, "energy arrived in the flywheel storage: " + storage.storedEnergy);
			check(helper, total > 150 && total <= 200.0001, "about 200 torque generated in 200 ticks, minus transmission loss; in the network: " + total);
			helper.succeed();
		});
	}

	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE)
	public static void handCrankedGeneratorWorkedByHand(GameTestHelper helper) {
		helper.setBlock(new BlockPos(2, 2, 2), AWAutomationBlocks.HAND_CRANKED_GENERATOR.get().defaultBlockState().setValue(BlockTorqueBase.FACING, Direction.EAST));
		helper.setBlock(new BlockPos(3, 2, 2), AWAutomationBlocks.TORQUE_SHAFT.get().defaultBlockState().setValue(BlockTorqueBase.FACING, Direction.EAST));
		TileHandCrankedGenerator crank = helper.getBlockEntity(new BlockPos(2, 2, 2));
		TileTorqueShaft shaft = helper.getBlockEntity(new BlockPos(3, 2, 2));
		check(helper, crank.hasWork(), "an empty hand crank has work");
		crank.addEnergyFromPlayer(null);
		check(helper, Math.abs(crank.getTorqueStored(null) - AWCoreStatics.energyPerWorkUnit) < 1e-9, "one work unit adds energyPerWorkUnit, got " + crank.getTorqueStored(null));
		helper.runAfterDelay(20, () -> {
			check(helper, shaft.getTorqueStored(Direction.EAST) > 1, "the crank feeds the shaft in front of it: " + shaft.getTorqueStored(Direction.EAST));
			helper.succeed();
		});
	}

	//************************************** WORKSITES ***************************************//

	/*
	 * The worksite status line. A land claim is played by a listener that cancels the place event of
	 * our fake player inside protectedArea, as FTB Chunks does for unclaimed-by-the-owner land.
	 */
	private static volatile net.minecraft.world.phys.AABB protectedArea;

	static {
		net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.HIGH, net.neoforged.neoforge.event.level.BlockEvent.EntityPlaceEvent.class, event -> {
			net.minecraft.world.phys.AABB area = protectedArea;
			if (area != null && event.getEntity() instanceof net.neoforged.neoforge.common.util.FakePlayer && area.contains(net.minecraft.world.phys.Vec3.atCenterOf(event.getPos()))) {
				event.setCanceled(true);
			}
		});
	}

	/*
	 * Which vanilla items each farm's input slots take (the same rule for clicks, shift-click, hoppers and pipes).
	 * Cocoa beans are the fruit farm's (they grow on jungle logs, not farmland); golden carrots are no
	 * animal farm feed (it breeds with wheat, seeds, carrots, potatoes and beetroot only).
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE)
	public static void farmInputSlotsItemTable(GameTestHelper helper) {
		helper.setBlock(new BlockPos(1, 2, 1), AWAutomationBlocks.CROP_FARM.get());
		helper.setBlock(new BlockPos(3, 2, 1), AWAutomationBlocks.TREE_FARM.get());
		helper.setBlock(new BlockPos(5, 2, 1), AWAutomationBlocks.ANIMAL_FARM.get());
		helper.setBlock(new BlockPos(7, 2, 1), AWAutomationBlocks.FRUIT_FARM.get());
		net.shadowmage.ancientwarfare.automation.tile.worksite.TileWorksiteFarm crop = helper.getBlockEntity(new BlockPos(1, 2, 1));
		net.shadowmage.ancientwarfare.automation.tile.worksite.TileWorksiteFarm tree = helper.getBlockEntity(new BlockPos(3, 2, 1));
		WorkSiteAnimalFarm animal = helper.getBlockEntity(new BlockPos(5, 2, 1));
		net.shadowmage.ancientwarfare.automation.tile.worksite.TileWorksiteFarm fruit = helper.getBlockEntity(new BlockPos(7, 2, 1));
		java.util.List<String> wrong = new java.util.ArrayList<>();
		java.util.function.BiConsumer<String, Object[]> table = (farm, rows) -> {
			net.neoforged.neoforge.items.IItemHandler handler = switch (farm) {
				case "crop" -> crop.plantableInventory;
				case "tree" -> tree.plantableInventory;
				case "fruit" -> fruit.plantableInventory;
				default -> animal.foodInventory;
			};
			for (int i = 0; i < rows.length; i += 2) {
				net.minecraft.world.item.Item item = (net.minecraft.world.item.Item) rows[i];
				boolean expected = (Boolean) rows[i + 1];
				if (handler.isItemValid(0, new ItemStack(item)) != expected) {
					wrong.add(farm + " " + net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(item).getPath() + (expected ? " refused" : " taken"));
				}
			}
		};
		table.accept("crop", new Object[] {Items.CARROT, true, Items.POTATO, true, Items.WHEAT_SEEDS, true, Items.BEETROOT_SEEDS, true,
				Items.MELON_SEEDS, true, Items.PUMPKIN_SEEDS, true, Items.NETHER_WART, true, Items.SWEET_BERRIES, true, Items.SUGAR_CANE, true,
				Items.TORCHFLOWER_SEEDS, true, Items.PITCHER_POD, true, Items.COCOA_BEANS, false, Items.DIRT, false, Items.BONE_MEAL, false});
		table.accept("tree", new Object[] {Items.OAK_SAPLING, true, Items.SPRUCE_SAPLING, true, Items.BIRCH_SAPLING, true, Items.JUNGLE_SAPLING, true,
				Items.CHERRY_SAPLING, true, Items.MANGROVE_PROPAGULE, true, Items.DIRT, false});
		table.accept("animal", new Object[] {Items.WHEAT, true, Items.CARROT, true, Items.WHEAT_SEEDS, true, Items.POTATO, true, Items.BEETROOT, true,
				Items.GOLDEN_CARROT, false, Items.DIRT, false});
		table.accept("fruit", new Object[] {Items.COCOA_BEANS, true});
		check(helper, wrong.isEmpty(), "farm input slots: " + wrong);
		//a crop entry without an item matcher (the built-in gourd) matches no item and never throws
		check(helper, !new net.shadowmage.ancientwarfare.automation.tile.worksite.cropfarm.CropBreakOnly(
				new net.shadowmage.ancientwarfare.core.util.parsing.BlockStateMatcher(Blocks.MELON), null).matches(new ItemStack(Items.CARROT)),
				"a crop entry without an item matcher matches nothing");
		helper.succeed();
	}

	/* shift-click from the player into a crop farm whose Seeds slots are full: the item stays with the player, it does
	 * not land in the farm's output */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "farmShiftClick")
	public static void farmShiftClickNeverIntoOutput(GameTestHelper helper) {
		if (net.shadowmage.ancientwarfare.gametest.GameTestSupport.skipMockServerPlayerTestWithEpicFight(helper, "farmShiftClickNeverIntoOutput")) {
			return;
		}
		BlockPos pos = new BlockPos(1, 2, 1);
		helper.setBlock(pos, AWAutomationBlocks.CROP_FARM.get());
		WorkSiteCropFarm farm = helper.getBlockEntity(pos);
		for (int i = 0; i < farm.plantableInventory.getSlots(); i++) {
			farm.plantableInventory.setStackInSlot(i, new ItemStack(Items.WHEAT_SEEDS, 64));
		}
		net.minecraft.server.level.ServerPlayer player = helper.makeMockServerPlayerInLevel();
		try {
			player.getInventory().setItem(9, new ItemStack(Items.CARROT, 4));
			BlockPos at = helper.absolutePos(pos);
			net.shadowmage.ancientwarfare.core.container.ContainerBase menu = net.shadowmage.ancientwarfare.core.network.NetworkHandler.createContainerForTest(
					net.shadowmage.ancientwarfare.core.network.NetworkHandler.GUI_WORKSITE_CROP_FARM, player, at.getX(), at.getY(), at.getZ());
			check(helper, menu instanceof net.shadowmage.ancientwarfare.automation.container.ContainerWorksiteCropFarm, "the crop farm's container was created");
			int carrotSlot = -1;
			for (int i = 0; i < menu.slots.size(); i++) {
				if (menu.slots.get(i).container == player.getInventory() && menu.slots.get(i).getContainerSlot() == 9) {
					carrotSlot = i;
				}
			}
			check(helper, carrotSlot >= 0, "the player's slot is in the farm's menu");
			menu.quickMoveStack(player, carrotSlot);
			int inOutput = 0;
			for (int i = 0; i < farm.mainInventory.getSlots(); i++) {
				inOutput += farm.mainInventory.getStackInSlot(i).is(Items.CARROT) ? farm.mainInventory.getStackInSlot(i).getCount() : 0;
			}
			check(helper, inOutput == 0, "no carrots in the farm's output (" + inOutput + ")");
			check(helper, player.getInventory().getItem(9).is(Items.CARROT) && player.getInventory().getItem(9).getCount() == 4, "the carrots stay with the player");
		}
		finally {
			helper.getLevel().getServer().getPlayerList().remove(player);
		}
		helper.succeed();
	}

	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 600)
	public static void cropFarmStatusNothingToPlant(GameTestHelper helper) {
		fill(helper, 3, 1, 3, 5, 1, 5, Blocks.FARMLAND);
		helper.setBlock(4, 5, 4, Blocks.GLOWSTONE);
		BlockPos pos = new BlockPos(1, 2, 1);
		helper.setBlock(pos, AWAutomationBlocks.CROP_FARM.get());
		WorkSiteCropFarm farm = helper.getBlockEntity(pos);
		farm.setBounds(helper.absolutePos(new BlockPos(3, 2, 3)), helper.absolutePos(new BlockPos(5, 2, 5)));
		work(helper, farm);
		helper.succeedWhen(() -> check(helper, farm.getStatus() == net.shadowmage.ancientwarfare.automation.tile.worksite.WorksiteStatus.NO_PLANTABLES, "empty farmland and no seeds: status nothing to plant, got " + farm.getStatus()));
	}

	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 600)
	public static void cropFarmStatusBlockedByProtection(GameTestHelper helper) {
		fill(helper, 3, 1, 3, 5, 1, 5, Blocks.FARMLAND);
		helper.setBlock(4, 5, 4, Blocks.GLOWSTONE);
		BlockPos pos = new BlockPos(1, 2, 1);
		helper.setBlock(pos, AWAutomationBlocks.CROP_FARM.get());
		WorkSiteCropFarm farm = helper.getBlockEntity(pos);
		farm.setBounds(helper.absolutePos(new BlockPos(3, 2, 3)), helper.absolutePos(new BlockPos(5, 2, 5)));
		farm.plantableInventory.setStackInSlot(0, new ItemStack(Items.WHEAT_SEEDS, 16));
		protectedArea = new net.minecraft.world.phys.AABB(helper.absolutePos(new BlockPos(3, 2, 3))).minmax(new net.minecraft.world.phys.AABB(helper.absolutePos(new BlockPos(5, 2, 5))));
		work(helper, farm);
		helper.startSequence()
				.thenWaitUntil(() -> {
					check(helper, farm.getStatus() == net.shadowmage.ancientwarfare.automation.tile.worksite.WorksiteStatus.REFUSED, "planting refused by protection: status blocked, got " + farm.getStatus());
					check(helper, !helper.getBlockState(new BlockPos(4, 2, 4)).is(Blocks.WHEAT), "nothing was planted");
				})
				.thenExecute(() -> protectedArea = null)
				.thenSucceed();
	}

	private static int fruitCount(net.shadowmage.ancientwarfare.automation.tile.worksite.fruitfarm.WorkSiteFruitFarm farm, Item item) {
		return count(farm.mainInventory, item) + count(farm.plantableInventory, item);
	}

	/*
	 * (issue 4, part b): fruit the registry does not know, picked by a right-click: a leaf fruit that throws its
	 * fruit out (Mama's Herbs and Harvest style) and an event-picked fruit that hands it to the player's inventory
	 * (Pam's HarvestCraft 2 style, worse). Both end up in the farm; ripe wheat (a right-click does nothing) is left alone.
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 600)
	public static void fruitFarmPicksRightClickFruit(GameTestHelper helper) {
		helper.setBlock(new BlockPos(4, 1, 4), Blocks.FARMLAND);
		helper.setBlock(new BlockPos(4, 2, 4), Blocks.WHEAT.defaultBlockState().setValue(CropBlock.AGE, 7));
		helper.setBlock(new BlockPos(3, 3, 3), FruitGameTestBlocks.LEAF_FRUIT.get().defaultBlockState().setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.AGE_2, 2));
		helper.setBlock(new BlockPos(5, 4, 5), FruitGameTestBlocks.EVENT_FRUIT.get().defaultBlockState().setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.AGE_7, 7));
		BlockPos pos = new BlockPos(1, 2, 1);
		helper.setBlock(pos, AWAutomationBlocks.FRUIT_FARM.get());
		net.shadowmage.ancientwarfare.automation.tile.worksite.fruitfarm.WorkSiteFruitFarm farm = helper.getBlockEntity(pos);
		farm.setBounds(helper.absolutePos(new BlockPos(3, 2, 3)), helper.absolutePos(new BlockPos(5, 2, 5)));
		work(helper, farm);
		helper.succeedWhen(() -> {
			check(helper, helper.getBlockState(new BlockPos(3, 3, 3)).getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.AGE_2) < 2, "the leaf fruit was picked");
			check(helper, helper.getBlockState(new BlockPos(5, 4, 5)).getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.AGE_7) < 7, "the event fruit was picked");
			check(helper, fruitCount(farm, Items.APPLE) >= 2, "the apples thrown out are in the farm: " + fruitCount(farm, Items.APPLE));
			check(helper, fruitCount(farm, Items.SWEET_BERRIES) >= 3, "the berries handed to the fake player are in the farm: " + fruitCount(farm, Items.SWEET_BERRIES));
			check(helper, helper.getBlockState(new BlockPos(4, 2, 4)).is(Blocks.WHEAT) && helper.getBlockState(new BlockPos(4, 2, 4)).getValue(CropBlock.AGE) == 7, "the ripe wheat is left alone");
			check(helper, helper.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new net.minecraft.world.phys.AABB(helper.absolutePos(new BlockPos(0, 0, 0))).inflate(10)).isEmpty(), "no fruit left lying on the ground");
		});
	}

	/* a fruit farm whose output is full picks nothing (the empty seed slots do not count) and says so */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 300)
	public static void fullFruitFarmPicksNothing(GameTestHelper helper) {
		helper.setBlock(new BlockPos(3, 3, 3), FruitGameTestBlocks.LEAF_FRUIT.get().defaultBlockState().setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.AGE_2, 2));
		BlockPos pos = new BlockPos(1, 2, 1);
		helper.setBlock(pos, AWAutomationBlocks.FRUIT_FARM.get());
		net.shadowmage.ancientwarfare.automation.tile.worksite.fruitfarm.WorkSiteFruitFarm farm = helper.getBlockEntity(pos);
		for (int i = 0; i < farm.mainInventory.getSlots(); i++) {
			farm.mainInventory.setStackInSlot(i, new ItemStack(Items.DIRT, 64));
		}
		farm.setBounds(helper.absolutePos(new BlockPos(3, 2, 3)), helper.absolutePos(new BlockPos(5, 2, 5)));
		work(helper, farm);
		helper.runAfterDelay(200, () -> {
			check(helper, helper.getBlockState(new BlockPos(3, 3, 3)).getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.AGE_2) == 2, "the fruit stays on the block while the output is full");
			check(helper, helper.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new net.minecraft.world.phys.AABB(helper.absolutePos(new BlockPos(0, 0, 0))).inflate(10)).isEmpty(), "nothing dropped on the ground");
			check(helper, farm.getStatus() == net.shadowmage.ancientwarfare.automation.tile.worksite.WorksiteStatus.OUTPUT_FULL, "status output full, got " + farm.getStatus());
			helper.succeed();
		});
	}

	/* the last free output slot fills during a click; what does not fit is not lost
	 * silently: the farm says "output full" and picks nothing more */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 400)
	public static void fruitFarmStopsWhenOutputFillsDuringPick(GameTestHelper helper) {
		helper.setBlock(new BlockPos(3, 3, 3), FruitGameTestBlocks.LEAF_FRUIT.get().defaultBlockState().setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.AGE_2, 2));
		helper.setBlock(new BlockPos(5, 3, 5), FruitGameTestBlocks.LEAF_FRUIT.get().defaultBlockState().setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.AGE_2, 2));
		BlockPos pos = new BlockPos(1, 2, 1);
		helper.setBlock(pos, AWAutomationBlocks.FRUIT_FARM.get());
		net.shadowmage.ancientwarfare.automation.tile.worksite.fruitfarm.WorkSiteFruitFarm farm = helper.getBlockEntity(pos);
		//one free output slot: the first pick fills it, so the second fruit must stay on its block
		for (int i = 0; i < farm.mainInventory.getSlots(); i++) {
			farm.mainInventory.setStackInSlot(i, i == 2 ? ItemStack.EMPTY : new ItemStack(Items.DIRT, 64));
		}
		farm.setBounds(helper.absolutePos(new BlockPos(3, 2, 3)), helper.absolutePos(new BlockPos(5, 2, 5)));
		work(helper, farm);
		helper.runAfterDelay(300, () -> {
			int ripe = 0;
			for (BlockPos p : new BlockPos[] {new BlockPos(3, 3, 3), new BlockPos(5, 3, 5)}) {
				if (helper.getBlockState(p).getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.AGE_2) == 2) {
					ripe++;
				}
			}
			check(helper, ripe == 1, "one fruit picked into the last free slot, the other left on its block: still ripe " + ripe);
			check(helper, farm.getStatus() == net.shadowmage.ancientwarfare.automation.tile.worksite.WorksiteStatus.OUTPUT_FULL, "status output full, got " + farm.getStatus());
			helper.succeed();
		});
	}

	/* with the real mods: runs only when pamhc2trees and/or herbsandharvest are loaded (copy the jars from
	 * the NeoForge 1.21.1 jars of those mods into run/mods); without them the test passes at once and says so in the log */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 600)
	public static void realModFruitIsPicked(GameTestHelper helper) {
		boolean pam = net.neoforged.fml.ModList.get().isLoaded("pamhc2trees");
		boolean mama = net.neoforged.fml.ModList.get().isLoaded("herbsandharvest");
		boolean fd = net.neoforged.fml.ModList.get().isLoaded("farmersdelight");
		if (!pam && !mama && !fd) {
			AncientWarfare.LOG.info("GameTest realModFruitIsPicked: neither pamhc2trees nor herbsandharvest loaded, nothing checked");
			helper.succeed();
			return;
		}
		BlockPos pos = new BlockPos(1, 2, 1);
		helper.setBlock(pos, AWAutomationBlocks.FRUIT_FARM.get());
		net.shadowmage.ancientwarfare.automation.tile.worksite.fruitfarm.WorkSiteFruitFarm farm = helper.getBlockEntity(pos);
		BlockPos pamPos = new BlockPos(3, 4, 3);
		BlockPos mamaPos = new BlockPos(5, 4, 5);
		Block pamApple = net.minecraft.core.registries.BuiltInRegistries.BLOCK.get(net.minecraft.resources.ResourceLocation.parse("pamhc2trees:pamapple"));
		Block mamaOrange = net.minecraft.core.registries.BuiltInRegistries.BLOCK.get(net.minecraft.resources.ResourceLocation.parse("herbsandharvest:orange_fruit_leaves"));
		Item orange = net.minecraft.core.registries.BuiltInRegistries.ITEM.get(net.minecraft.resources.ResourceLocation.parse("herbsandharvest:orange"));
		if (pam) {
			helper.setBlock(pamPos.above(), Blocks.OAK_LEAVES.defaultBlockState().setValue(net.minecraft.world.level.block.LeavesBlock.PERSISTENT, true));
			helper.setBlock(pamPos, pamApple.defaultBlockState().setValue(CropBlock.AGE, 7));
		}
		BlockPos fdPos = new BlockPos(4, 2, 4);
		Block fdTomatoes = net.minecraft.core.registries.BuiltInRegistries.BLOCK.get(net.minecraft.resources.ResourceLocation.parse("farmersdelight:tomatoes"));
		Item tomato = net.minecraft.core.registries.BuiltInRegistries.ITEM.get(net.minecraft.resources.ResourceLocation.parse("farmersdelight:tomato"));
		if (fd) {
			helper.setBlock(fdPos.below(), Blocks.FARMLAND);
			helper.setBlock(4, 7, 4, Blocks.GLOWSTONE);
			helper.setBlock(fdPos, fdTomatoes.defaultBlockState().setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.AGE_3, 3));
		}
		if (mama) {
			helper.setBlock(mamaPos, mamaOrange.defaultBlockState().setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.AGE_2, 2).setValue(net.minecraft.world.level.block.LeavesBlock.PERSISTENT, true));
		}
		farm.setBounds(helper.absolutePos(new BlockPos(3, 2, 3)), helper.absolutePos(new BlockPos(5, 2, 5)));
		work(helper, farm);
		helper.succeedWhen(() -> {
			if (pam) {
				check(helper, helper.getBlockState(pamPos).is(pamApple) && helper.getBlockState(pamPos).getValue(CropBlock.AGE) < 7, "the Pam's apple was picked: " + helper.getBlockState(pamPos));
				check(helper, fruitCount(farm, Items.APPLE) >= 1, "the apple is in the farm");
			}
			if (mama) {
				check(helper, helper.getBlockState(mamaPos).is(mamaOrange) && helper.getBlockState(mamaPos).getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.AGE_2) < 2, "the Mama's orange was picked: " + helper.getBlockState(mamaPos));
				check(helper, fruitCount(farm, orange) >= 1, "the orange is in the farm: " + fruitCount(farm, orange));
			}
			if (fd) {
				check(helper, helper.getBlockState(fdPos).is(fdTomatoes) && helper.getBlockState(fdPos).getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.AGE_3) < 3, "the Farmer's Delight tomatoes were picked, vine kept: " + helper.getBlockState(fdPos));
				check(helper, fruitCount(farm, tomato) >= 1, "the tomatoes are in the farm: " + fruitCount(farm, tomato));
			}
			AncientWarfare.LOG.info("GameTest realModFruitIsPicked: pam {} mama {} fd {}; farm holds apples {}, oranges {}, tomatoes {}", pam, mama, fd, fruitCount(farm, Items.APPLE), fruitCount(farm, orange), fruitCount(farm, tomato));
		});
	}

	/*
	 * a report and not a check: Farmer's Delight crops in the crop farm (cabbages, rice in water, tomatoes on a
	 * rope). Runs only with farmersdelight loaded; logs what the farm did after 400 ticks ("GameTest fdCropFarmReport").
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 600)
	public static void fdCropFarmReport(GameTestHelper helper) {
		if (!net.neoforged.fml.ModList.get().isLoaded("farmersdelight")) {
			helper.succeed();
			return;
		}
		java.util.function.Function<String, Block> block = id -> net.minecraft.core.registries.BuiltInRegistries.BLOCK.get(net.minecraft.resources.ResourceLocation.parse("farmersdelight:" + id));
		java.util.function.Function<String, Item> item = id -> net.minecraft.core.registries.BuiltInRegistries.ITEM.get(net.minecraft.resources.ResourceLocation.parse("farmersdelight:" + id));
		net.minecraft.world.level.block.state.properties.IntegerProperty age3 = net.minecraft.world.level.block.state.properties.BlockStateProperties.AGE_3;
		fill(helper, 3, 1, 3, 5, 1, 5, Blocks.FARMLAND);
		helper.setBlock(4, 7, 4, Blocks.GLOWSTONE);
		//cabbages (a plain CropBlock), ripe
		helper.setBlock(new BlockPos(3, 2, 3), block.apply("cabbages").defaultBlockState().setValue(CropBlock.AGE, 7));
		//rice: dirt under water, ripe base with ripe panicles above
		helper.setBlock(new BlockPos(5, 1, 3), Blocks.DIRT);
		helper.setBlock(new BlockPos(5, 2, 3), block.apply("rice").defaultBlockState().setValue(age3, 3));
		helper.setBlock(new BlockPos(5, 3, 3), block.apply("rice_panicles").defaultBlockState().setValue(age3, 3));
		//empty water over dirt, rice in the seeds slot: does the farm plant rice?
		helper.setBlock(new BlockPos(5, 1, 4), Blocks.DIRT);
		helper.setBlock(new BlockPos(5, 2, 4), Blocks.WATER);
		//tomatoes: ripe vine on farmland, a rope above with a ripe vine on it
		helper.setBlock(new BlockPos(3, 2, 5), block.apply("tomatoes").defaultBlockState().setValue(age3, 3));
		helper.setBlock(new BlockPos(3, 3, 5), block.apply("tomatoes_on_rope").defaultBlockState().setValue(age3, 3));
		helper.setBlock(new BlockPos(3, 4, 5), block.apply("rope"));
		BlockPos pos = new BlockPos(1, 2, 1);
		helper.setBlock(pos, AWAutomationBlocks.CROP_FARM.get());
		WorkSiteCropFarm farm = helper.getBlockEntity(pos);
		farm.setBounds(helper.absolutePos(new BlockPos(3, 2, 3)), helper.absolutePos(new BlockPos(5, 2, 5)));
		farm.plantableInventory.setStackInSlot(0, new ItemStack(item.apply("rice"), 4));
		work(helper, farm);
		helper.runAfterDelay(400, () -> {
			StringBuilder out = new StringBuilder();
			for (BlockPos p : new BlockPos[] {new BlockPos(3, 2, 3), new BlockPos(5, 2, 3), new BlockPos(5, 3, 3), new BlockPos(5, 2, 4), new BlockPos(3, 2, 5), new BlockPos(3, 3, 5), new BlockPos(3, 4, 5)}) {
				out.append(" ").append(p.toShortString()).append("=").append(helper.getBlockState(p));
			}
			StringBuilder inv = new StringBuilder();
			for (IItemHandler h : new IItemHandler[] {farm.mainInventory, farm.plantableInventory}) {
				for (int i = 0; i < h.getSlots(); i++) {
					if (!h.getStackInSlot(i).isEmpty()) {
						inv.append(" ").append(h.getStackInSlot(i));
					}
				}
			}
			AncientWarfare.LOG.info("GameTest fdCropFarmReport: blocks{}; farm holds{}; status {}", out, inv, farm.getStatus());
			helper.succeed();
		});
	}

	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 600)
	public static void cropFarmHarvestsAndReplantsWheat(GameTestHelper helper) {
		fill(helper, 3, 1, 3, 5, 1, 5, Blocks.FARMLAND);
		helper.setBlock(4, 5, 4, Blocks.GLOWSTONE);
		for (int x = 3; x <= 5; x++) {
			for (int z = 3; z <= 5; z++) {
				helper.setBlock(x, 2, z, Blocks.WHEAT.defaultBlockState().setValue(CropBlock.AGE, 7));
			}
		}
		BlockPos pos = new BlockPos(1, 2, 1);
		helper.setBlock(pos, AWAutomationBlocks.CROP_FARM.get());
		WorkSiteCropFarm farm = helper.getBlockEntity(pos);
		farm.setBounds(helper.absolutePos(new BlockPos(3, 2, 3)), helper.absolutePos(new BlockPos(5, 2, 5)));
		work(helper, farm);
		helper.succeedWhen(() -> {
			int replanted = 0;
			for (int x = 3; x <= 5; x++) {
				for (int z = 3; z <= 5; z++) {
					BlockState state = helper.getBlockState(new BlockPos(x, 2, z));
					if (state.is(Blocks.WHEAT) && state.getValue(CropBlock.AGE) < 7) {
						replanted++;
					}
				}
			}
			check(helper, replanted == 9, "all 9 wheat plants were harvested and replanted, replanted: " + replanted);
			check(helper, count(farm.mainInventory, Items.WHEAT) >= 9, "the wheat is in the farm inventory: " + count(farm.mainInventory, Items.WHEAT));
		});
	}

	/* (GitHub issue 4): a crop of another mod that throws while fertilized or harvested must not take the server
	 * down; the farm skips that block (ForeignBlockGuard) and keeps working the rest */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 600)
	public static void cropFarmSurvivesThrowingCrop(GameTestHelper helper) {
		fill(helper, 3, 1, 3, 5, 1, 5, Blocks.FARMLAND);
		helper.setBlock(4, 5, 4, Blocks.GLOWSTONE);
		for (int x = 3; x <= 5; x++) {
			for (int z = 3; z <= 5; z++) {
				helper.setBlock(x, 2, z, Blocks.WHEAT.defaultBlockState().setValue(CropBlock.AGE, 7));
			}
		}
		//one young throwing crop (fertilize path) and one ripe one (harvest path)
		helper.setBlock(new BlockPos(3, 2, 3), GameTestBlocks.THROWING_CROP.get().defaultBlockState());
		helper.setBlock(new BlockPos(5, 2, 5), GameTestBlocks.THROWING_CROP.get().defaultBlockState().setValue(CropBlock.AGE, 7));
		BlockPos pos = new BlockPos(1, 2, 1);
		helper.setBlock(pos, AWAutomationBlocks.CROP_FARM.get());
		WorkSiteCropFarm farm = helper.getBlockEntity(pos);
		farm.setBounds(helper.absolutePos(new BlockPos(3, 2, 3)), helper.absolutePos(new BlockPos(5, 2, 5)));
		farm.miscInventory.setStackInSlot(0, new ItemStack(Items.BONE_MEAL, 16));
		work(helper, farm);
		helper.succeedWhen(() -> {
			check(helper, farm.getForeignBlockGuard().skippedCount() >= 2, "both throwing crops are skipped, skipped: " + farm.getForeignBlockGuard().skippedCount());
			//the Status line names the skipped block (low priority: the farm has nothing more important to say)
			net.shadowmage.ancientwarfare.automation.tile.worksite.ForeignBlockGuard.Notice notice = farm.getForeignNotice();
			check(helper, notice != null && notice.kind() == net.shadowmage.ancientwarfare.automation.tile.worksite.ForeignBlockGuard.Kind.BLOCK
					&& notice.id().equals("ancientwarfare:gametest_throwing_crop") && notice.count() >= 2, "the skip notice names the block: " + notice);
			check(helper, farm.getStatusForDisplay() == net.shadowmage.ancientwarfare.automation.tile.worksite.WorksiteStatus.SKIPPING_FOREIGN, "status skipping, got " + farm.getStatusForDisplay());
			check(helper, count(farm.mainInventory, Items.WHEAT) >= 7, "the 7 wheat plants were still harvested: " + count(farm.mainInventory, Items.WHEAT));
			check(helper, helper.getBlockState(new BlockPos(3, 2, 3)).is(GameTestBlocks.THROWING_CROP.get()) && helper.getBlockState(new BlockPos(5, 2, 5)).is(GameTestBlocks.THROWING_CROP.get()), "the throwing crops are left alone");
		});
	}

	/*
	 * issue 4 with the real mod: runs only when Farmer's Delight is loaded (copy the jar from
	 * the NeoForge 1.21.1 jars of those mods into run/mods); without it the test passes at once and says so in the log.
	 * Budding tomatoes on farmland, bone meal in the crop farm: they grow into the tomato vine, and nothing throws.
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 600)
	public static void realFarmersDelightTomatoes(GameTestHelper helper) {
		if (!net.neoforged.fml.ModList.get().isLoaded("farmersdelight")) {
			AncientWarfare.LOG.info("GameTest realFarmersDelightTomatoes: farmersdelight not loaded, nothing checked");
			helper.succeed();
			return;
		}
		Block budding = net.minecraft.core.registries.BuiltInRegistries.BLOCK.get(net.minecraft.resources.ResourceLocation.parse("farmersdelight:budding_tomatoes"));
		Block vine = net.minecraft.core.registries.BuiltInRegistries.BLOCK.get(net.minecraft.resources.ResourceLocation.parse("farmersdelight:tomatoes"));
		fill(helper, 3, 1, 3, 5, 1, 5, Blocks.FARMLAND);
		helper.setBlock(4, 5, 4, Blocks.GLOWSTONE);
		helper.setBlock(new BlockPos(4, 2, 4), budding);
		BlockPos pos = new BlockPos(1, 2, 1);
		helper.setBlock(pos, AWAutomationBlocks.CROP_FARM.get());
		WorkSiteCropFarm farm = helper.getBlockEntity(pos);
		farm.setBounds(helper.absolutePos(new BlockPos(3, 2, 3)), helper.absolutePos(new BlockPos(5, 2, 5)));
		farm.miscInventory.setStackInSlot(0, new ItemStack(Items.BONE_MEAL, 64));
		work(helper, farm);
		helper.startSequence()
				.thenWaitUntil(() -> check(helper, helper.getBlockState(new BlockPos(4, 2, 4)).is(vine), "bone meal grew the budding tomatoes into the vine, now " + helper.getBlockState(new BlockPos(4, 2, 4))))
				.thenIdle(100)
				.thenExecute(() -> {
					AncientWarfare.LOG.info("GameTest realFarmersDelightTomatoes: vine reached; skipped {}, notice {}, resting {}, block now {}",
							farm.getForeignBlockGuard().skippedCount(), farm.getForeignNotice(), farm.isRestingAfterError(), helper.getBlockState(new BlockPos(4, 2, 4)));
					check(helper, farm.getForeignBlockGuard().skippedCount() == 0 && farm.getForeignNotice() == null && !farm.isRestingAfterError(), "nothing threw: skipped " + farm.getForeignBlockGuard().skippedCount() + ", notice " + farm.getForeignNotice());
				})
				.thenSucceed();
	}

	/* whatever still throws in a worksite tick is caught in TileWorksiteBase.update; the site rests,
	 * the server lives on, the Status line says it rests after an error */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 400)
	public static void worksiteRestsAfterError(GameTestHelper helper) {
		fill(helper, 3, 1, 3, 5, 1, 5, Blocks.FARMLAND);
		helper.setBlock(4, 5, 4, Blocks.GLOWSTONE);
		helper.setBlock(4, 2, 4, Blocks.WHEAT.defaultBlockState().setValue(CropBlock.AGE, 7));
		BlockPos pos = new BlockPos(1, 2, 1);
		helper.setBlock(pos, AWAutomationBlocks.CROP_FARM.get());
		BlockPos abs = helper.absolutePos(pos);
		int[] calls = {0};
		//a stand-in: the crop farm's own block entity type with an action that throws (not through any guard)
		WorkSiteCropFarm farm = new WorkSiteCropFarm(abs, helper.getLevel().getBlockState(abs)) {
			@Override
			protected boolean processAction(net.shadowmage.ancientwarfare.automation.tile.worksite.IWorksiteAction action) {
				calls[0]++;
				throw new IllegalStateException("GameTest: an action that fails outside every guard");
			}
		};
		helper.getLevel().setBlockEntity(farm);
		farm.setBounds(helper.absolutePos(new BlockPos(3, 2, 3)), helper.absolutePos(new BlockPos(5, 2, 5)));
		work(helper, farm);
		helper.startSequence()
				.thenWaitUntil(() -> check(helper, calls[0] >= 1 && farm.isRestingAfterError(), "the action ran, threw and the site rests"))
				.thenIdle(60)
				.thenExecute(() -> {
					check(helper, calls[0] == 1, "the site rests: no second try, calls " + calls[0]);
					check(helper, farm.getStatusForDisplay() == net.shadowmage.ancientwarfare.automation.tile.worksite.WorksiteStatus.RESTING_AFTER_ERROR, "status resting, got " + farm.getStatusForDisplay());
				})
				.thenSucceed();
	}

	/* (GitHub issue 4, the cause): bone meal turned Farmer's Delight's budding tomatoes into the tomato vine, and the
	 * farm asked the vine about the budding state (IllegalArgumentException, server down). It must ask with the new state */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 400)
	public static void cropFarmFertilizesCropThatTurnsIntoAnotherBlock(GameTestHelper helper) {
		fill(helper, 3, 1, 3, 5, 1, 5, Blocks.FARMLAND);
		helper.setBlock(4, 5, 4, Blocks.GLOWSTONE);
		helper.setBlock(new BlockPos(4, 2, 4), GameTestBlocks.BUDDING_CROP.get().defaultBlockState());
		BlockPos pos = new BlockPos(1, 2, 1);
		helper.setBlock(pos, AWAutomationBlocks.CROP_FARM.get());
		WorkSiteCropFarm farm = helper.getBlockEntity(pos);
		farm.setBounds(helper.absolutePos(new BlockPos(3, 2, 3)), helper.absolutePos(new BlockPos(5, 2, 5)));
		farm.miscInventory.setStackInSlot(0, new ItemStack(Items.BONE_MEAL, 16));
		work(helper, farm);
		helper.succeedWhen(() -> {
			check(helper, helper.getBlockState(new BlockPos(4, 2, 4)).is(GameTestBlocks.VINE_CROP.get()), "bone meal turned the budding crop into the vine");
			check(helper, count(farm.miscInventory, Items.BONE_MEAL) < 16, "bone meal was used");
			check(helper, farm.getForeignBlockGuard().skippedCount() == 0, "nothing threw (the vine was asked with its own state), skipped: " + farm.getForeignBlockGuard().skippedCount());
		});
	}

	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 800)
	public static void treeFarmChopsAndReplants(GameTestHelper helper) {
		fill(helper, 3, 1, 3, 5, 1, 5, Blocks.DIRT);
		fill(helper, 4, 2, 4, 4, 5, 4, Blocks.OAK_LOG);
		BlockPos pos = new BlockPos(1, 2, 1);
		helper.setBlock(pos, AWAutomationBlocks.TREE_FARM.get());
		WorkSiteTreeFarm farm = helper.getBlockEntity(pos);
		farm.setBounds(helper.absolutePos(new BlockPos(3, 2, 3)), helper.absolutePos(new BlockPos(5, 2, 5)));
		farm.plantableInventory.setStackInSlot(0, new ItemStack(Items.OAK_SAPLING, 1));
		work(helper, farm);
		helper.succeedWhen(() -> {
			for (int y = 2; y <= 5; y++) {
				check(helper, !helper.getBlockState(new BlockPos(4, y, 4)).is(Blocks.OAK_LOG), "the trunk is chopped at y=" + y);
			}
			check(helper, count(farm.mainInventory, Items.OAK_LOG) == 4, "4 logs are in the farm inventory: " + count(farm.mainInventory, Items.OAK_LOG));
			int saplings = 0;
			for (int x = 3; x <= 5; x++) {
				for (int z = 3; z <= 5; z++) {
					if (helper.getBlockState(new BlockPos(x, 2, z)).is(Blocks.OAK_SAPLING)) {
						saplings++;
					}
				}
			}
			check(helper, saplings == 1, "the sapling was planted inside the bounds: " + saplings);
		});
	}

	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 800)
	public static void quarryDigsLayerByLayer(GameTestHelper helper) {
		fill(helper, 3, 2, 3, 5, 4, 5, Blocks.STONE);
		BlockPos pos = new BlockPos(1, 5, 1);
		helper.setBlock(pos, AWAutomationBlocks.QUARRY.get());
		WorkSiteQuarry quarry = helper.getBlockEntity(pos);
		quarry.setBounds(helper.absolutePos(new BlockPos(3, 5, 3)), helper.absolutePos(new BlockPos(5, 5, 5)));
		check(helper, quarry.getWorkBoundsMax().getY() == helper.absolutePos(pos).getY() - 1, "the quarry bounds start one below the quarry: " + quarry.getWorkBoundsMax());
		work(helper, quarry);
		boolean[] done = new boolean[1];
		helper.onEachTick(() -> {
			if (done[0]) {
				return;
			}
			//the quarry works chunk by chunk and, inside a chunk, layer by layer from the top
			java.util.Map<Long, int[]> perChunk = new java.util.HashMap<>();
			int left = 0;
			for (int x = 3; x <= 5; x++) {
				for (int z = 3; z <= 5; z++) {
					BlockPos abs = helper.absolutePos(new BlockPos(x, 2, z));
					int[] counts = perChunk.computeIfAbsent(new ChunkPos(abs).toLong(), k -> new int[4]);
					counts[3]++;
					for (int y = 2; y <= 4; y++) {
						if (helper.getBlockState(new BlockPos(x, y, z)).is(Blocks.STONE)) {
							counts[y - 2]++;
							left++;
						}
					}
				}
			}
			for (int[] counts : perChunk.values()) {
				if (counts[2] > 0) {
					check(helper, counts[1] == counts[3] && counts[0] == counts[3], "the top layer is finished before the next one is started (" + counts[2] + "/" + counts[1] + "/" + counts[0] + ")");
				} else if (counts[1] > 0) {
					check(helper, counts[0] == counts[3], "the middle layer is finished before the bottom one is started (" + counts[1] + "/" + counts[0] + ")");
				}
			}
			if (left == 0) {
				done[0] = true;
				check(helper, quarry.getWorkBoundsMin().getY() == helper.getLevel().getMinBuildHeight() + 1, "the quarry bounds reach down to the bottom of the world: " + quarry.getWorkBoundsMin());
				check(helper, count(quarry.mainInventory, Items.COBBLESTONE) >= 27, "the cobblestone is in the quarry inventory: " + count(quarry.mainInventory, Items.COBBLESTONE));
				helper.succeed();
			}
		});
	}

	/* a block of another mod that throws while dug must not take the server down; the quarry digs past it */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 800)
	public static void quarrySurvivesThrowingBlock(GameTestHelper helper) {
		fill(helper, 3, 4, 3, 5, 4, 5, Blocks.STONE);
		helper.setBlock(new BlockPos(4, 4, 4), GameTestBlocks.THROWING_BLOCK.get());
		BlockPos pos = new BlockPos(1, 5, 1);
		helper.setBlock(pos, AWAutomationBlocks.QUARRY.get());
		WorkSiteQuarry quarry = helper.getBlockEntity(pos);
		quarry.setBounds(helper.absolutePos(new BlockPos(3, 5, 3)), helper.absolutePos(new BlockPos(5, 5, 5)));
		work(helper, quarry);
		helper.succeedWhen(() -> {
			for (int x = 3; x <= 5; x++) {
				for (int z = 3; z <= 5; z++) {
					if (x != 4 || z != 4) {
						check(helper, helper.getBlockState(new BlockPos(x, 4, z)).isAir(), "the stone around the throwing block is dug at " + x + "," + z);
					}
				}
			}
			check(helper, helper.getBlockState(new BlockPos(4, 4, 4)).is(GameTestBlocks.THROWING_BLOCK.get()), "the throwing block is left alone");
			check(helper, quarry.getForeignBlockGuard().skippedCount() >= 1, "the throwing block is skipped");
		});
	}

	/* cobblestone on the discard list is thrown away, the iron ore's raw iron is kept */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 800)
	public static void quarryThrowsAwayDiscardedItems(GameTestHelper helper) {
		fill(helper, 3, 4, 3, 5, 4, 5, Blocks.STONE);
		helper.setBlock(4, 4, 4, Blocks.IRON_ORE);
		BlockPos pos = new BlockPos(1, 5, 1);
		helper.setBlock(pos, AWAutomationBlocks.QUARRY.get());
		WorkSiteQuarry quarry = helper.getBlockEntity(pos);
		quarry.setBounds(helper.absolutePos(new BlockPos(3, 5, 3)), helper.absolutePos(new BlockPos(5, 5, 5)));
		quarry.discardFilter.setStackInSlot(0, new ItemStack(Items.COBBLESTONE));
		work(helper, quarry);
		helper.succeedWhen(() -> {
			for (int x = 3; x <= 5; x++) {
				for (int z = 3; z <= 5; z++) {
					check(helper, helper.getBlockState(new BlockPos(x, 4, z)).isAir(), "the top layer is dug at " + x + "," + z);
				}
			}
			check(helper, count(quarry.mainInventory, Items.RAW_IRON) >= 1, "the raw iron (not on the list) is kept");
			check(helper, count(quarry.mainInventory, Items.COBBLESTONE) == 0, "no cobblestone kept: " + count(quarry.mainInventory, Items.COBBLESTONE));
			check(helper, helper.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new net.minecraft.world.phys.AABB(helper.absolutePos(new BlockPos(0, 0, 0))).inflate(12), e -> e.getItem().is(Items.COBBLESTONE)).isEmpty(), "no cobblestone dropped on the ground");
		});
	}

	/* the list is saved; a quarry saved before it (no key) loads with an empty list */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE)
	public static void quarryDiscardListSaves(GameTestHelper helper) {
		BlockPos pos = new BlockPos(1, 5, 1);
		helper.setBlock(pos, AWAutomationBlocks.QUARRY.get());
		WorkSiteQuarry quarry = helper.getBlockEntity(pos);
		quarry.discardFilter.setStackInSlot(2, new ItemStack(Items.DIRT));
		net.minecraft.nbt.CompoundTag tag = new net.minecraft.nbt.CompoundTag();
		quarry.writeToNBT(tag);
		quarry.discardFilter.setStackInSlot(2, ItemStack.EMPTY);
		quarry.readFromNBT(tag);
		check(helper, quarry.discardFilter.getStackInSlot(2).is(Items.DIRT), "the list is saved and loaded");
		tag.remove("discardFilter");
		quarry.readFromNBT(tag);
		check(helper, quarry.discardFilter.getStackInSlot(2).isEmpty() && !quarry.isDiscarded(new ItemStack(Items.DIRT)), "a quarry saved without the list keeps everything");
		helper.succeed();
	}

	/* shift-click from the player inventory puts items into Output, never into Throw away */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "quarryShiftClick")
	public static void quarryShiftClickGoesToOutput(GameTestHelper helper) {
		if (net.shadowmage.ancientwarfare.gametest.GameTestSupport.skipMockServerPlayerTestWithEpicFight(helper, "quarryShiftClickGoesToOutput")) {
			return;
		}
		BlockPos pos = new BlockPos(1, 5, 1);
		helper.setBlock(pos, AWAutomationBlocks.QUARRY.get());
		WorkSiteQuarry quarry = helper.getBlockEntity(pos);
		net.minecraft.server.level.ServerPlayer player = helper.makeMockServerPlayerInLevel();
		try {
			BlockPos abs = helper.absolutePos(pos);
			net.shadowmage.ancientwarfare.core.container.ContainerBase container = net.shadowmage.ancientwarfare.core.network.NetworkHandler.createContainerForTest(net.shadowmage.ancientwarfare.core.network.NetworkHandler.GUI_WORKSITE_QUARRY, player, abs.getX(), abs.getY(), abs.getZ());
			int playerSlot = container.slots.size() - container.playerSlots; //the player's slots come last (addPlayerSlots)
			check(helper, container.playerSlots == 36 && playerSlot > 27, "the quarry screen has player slots after its own: " + container.slots.size() + " / " + container.playerSlots);
			container.slots.get(playerSlot).set(new ItemStack(Items.DIAMOND, 5));
			container.transferStackInSlot(player, playerSlot);
			check(helper, count(quarry.mainInventory, Items.DIAMOND) == 5, "the diamonds went into Output: " + count(quarry.mainInventory, Items.DIAMOND));
			for (int i = 0; i < quarry.discardFilter.getSlots(); i++) {
				check(helper, quarry.discardFilter.getStackInSlot(i).isEmpty(), "nothing went into Throw away");
			}
			helper.succeed();
		}
		finally {
			helper.getLevel().getServer().getPlayerList().remove(player);
		}
	}

	/*
	 * The Bounds tab's Outline switch: saved on the block (an old save without it shows the outline), sent to every
	 * viewer with the block's update, and taken only from a player who may open the block.
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "worksiteOutline")
	public static void worksiteOutlineSwitch(GameTestHelper helper) {
		if (net.shadowmage.ancientwarfare.gametest.GameTestSupport.skipMockServerPlayerTestWithEpicFight(helper, "worksiteOutlineSwitch")) {
			return;
		}
		BlockPos cropPos = new BlockPos(1, 2, 1);
		helper.setBlock(cropPos, AWAutomationBlocks.CROP_FARM.get());
		net.shadowmage.ancientwarfare.automation.tile.worksite.TileWorksiteFarm crop = helper.getBlockEntity(cropPos);
		net.minecraft.server.level.ServerPlayer player = helper.makeMockServerPlayerInLevel();
		try {
			check(helper, crop.showArea(), "a new worksite shows its outline");
			BlockPos abs = helper.absolutePos(cropPos);
			player.setPos(abs.getX() + 1, abs.getY(), abs.getZ());
			crop.setOwner(new net.shadowmage.ancientwarfare.core.owner.Owner(helper.getLevel(), "Someone_Else"));
			var container = (net.shadowmage.ancientwarfare.automation.container.ContainerWorksiteBoundsAdjust) net.shadowmage.ancientwarfare.core.network.NetworkHandler
					.createContainerForTest(net.shadowmage.ancientwarfare.core.network.NetworkHandler.GUI_WORKSITE_BOUNDS, player, abs.getX(), abs.getY(), abs.getZ());
			net.minecraft.nbt.CompoundTag off = new net.minecraft.nbt.CompoundTag();
			off.putBoolean(net.shadowmage.ancientwarfare.automation.container.ContainerWorksiteBoundsAdjust.SHOW_AREA_TAG, false);
			container.handlePacketData(off);
			check(helper, crop.showArea(), "a player who may not open the worksite switched its outline off");
			crop.setOwner(player);
			container.handlePacketData(off);
			check(helper, !crop.showArea(), "the owner's Outline: off was not taken");
			net.minecraft.nbt.CompoundTag update = crop.getUpdateTag(helper.getLevel().registryAccess());
			check(helper, update.contains("showArea") && !update.getBoolean("showArea"), "the block's update does not tell viewers the outline is off: " + update);
			net.minecraft.nbt.CompoundTag saved = new net.minecraft.nbt.CompoundTag();
			crop.writeToNBT(saved);
			crop.setShowArea(true);
			crop.readFromNBT(saved);
			check(helper, !crop.showArea(), "Outline: off did not survive saving and loading");
			saved.remove("showArea"); //a save from before the switch
			crop.readFromNBT(saved);
			check(helper, crop.showArea(), "an old save without the switch hides the outline");
			container.removed(player);
			helper.succeed();
		}
		finally {
			helper.getLevel().getServer().getPlayerList().remove(player);
		}
	}

	/*
	 * Public issue 5: a new crop farm got a 7 wide area where it allows 5 without a size upgrade, so it could not be set
	 * back to its own default, and the server refused every move of it. A new worksite's area now fits its limit (the
	 * quarry keeps 7 x 4); an area already wider than the limit can be moved and shrunk, and still not grown.
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "worksiteDefaultArea")
	public static void worksiteDefaultAreaFitsAndOversizedAreaMoves(GameTestHelper helper) {
		if (net.shadowmage.ancientwarfare.gametest.GameTestSupport.skipMockServerPlayerTestWithEpicFight(helper, "worksiteDefaultAreaFitsAndOversizedAreaMoves")) {
			return;
		}
		for (int x = 0; x < 9; x++) {
			for (int z = 0; z < 9; z++) {
				helper.setBlock(new BlockPos(x, 1, z), net.minecraft.world.level.block.Blocks.STONE);
			}
		}
		net.minecraft.server.level.ServerPlayer player = helper.makeMockServerPlayerInLevel();
		try {
			//placed by a player facing south: as wide as the limit allows, 4 deep
			BlockPos cropPos = new BlockPos(1, 2, 1);
			net.shadowmage.ancientwarfare.automation.tile.worksite.TileWorksiteBounded crop = placeByPlayer(helper, player, cropPos, AWAutomationBlocks.CROP_FARM_ITEM.get());
			int width = crop.getWorkBoundsMax().getX() - crop.getWorkBoundsMin().getX() + 1;
			int depth = crop.getWorkBoundsMax().getZ() - crop.getWorkBoundsMin().getZ() + 1;
			check(helper, width == 5 && depth == 4 && width <= crop.getBoundsMaxWidth(), "a new crop farm's area is " + width + " x " + depth + " where it allows " + crop.getBoundsMaxWidth());
			helper.setBlock(cropPos, net.minecraft.world.level.block.Blocks.AIR);
			BlockPos quarryPos = new BlockPos(5, 2, 1);
			net.shadowmage.ancientwarfare.automation.tile.worksite.TileWorksiteBounded quarry = placeByPlayer(helper, player, quarryPos, AWAutomationBlocks.QUARRY_ITEM.get());
			int quarryWidth = quarry.getWorkBoundsMax().getX() - quarry.getWorkBoundsMin().getX() + 1;
			check(helper, quarryWidth == 7, "a new quarry's area is no longer 7 wide: " + quarryWidth);
			helper.setBlock(quarryPos, net.minecraft.world.level.block.Blocks.AIR);

			//an area from before (7 x 4, limit 5): moved east by one is taken, grown to 8 is not
			helper.setBlock(cropPos, AWAutomationBlocks.CROP_FARM.get());
			net.shadowmage.ancientwarfare.automation.tile.worksite.TileWorksiteFarm old = helper.getBlockEntity(cropPos);
			old.setOwner(player);
			BlockPos abs = helper.absolutePos(cropPos);
			old.setBounds(abs.offset(-4, 0, 1), abs.offset(2, 0, 4));
			player.setPos(abs.getX() + 1, abs.getY(), abs.getZ());
			var container = (net.shadowmage.ancientwarfare.automation.container.ContainerWorksiteBoundsAdjust) net.shadowmage.ancientwarfare.core.network.NetworkHandler
					.createContainerForTest(net.shadowmage.ancientwarfare.core.network.NetworkHandler.GUI_WORKSITE_BOUNDS, player, abs.getX(), abs.getY(), abs.getZ());
			sendBounds(container, abs.offset(-3, 0, 1), abs.offset(3, 0, 4));
			check(helper, old.getWorkBoundsMin().equals(abs.offset(-3, 0, 1)) && old.getWorkBoundsMax().equals(abs.offset(3, 0, 4)),
					"a 7 wide area from before was not moved east: " + old.getWorkBoundsMin() + " - " + old.getWorkBoundsMax());
			sendBounds(container, abs.offset(-4, 0, 1), abs.offset(3, 0, 4));
			check(helper, old.getWorkBoundsMax().getX() - old.getWorkBoundsMin().getX() + 1 == 7, "a 7 wide area grew past the limit to 8");
			sendBounds(container, abs.offset(-1, 0, 1), abs.offset(3, 0, 4));
			check(helper, old.getWorkBoundsMax().getX() - old.getWorkBoundsMin().getX() + 1 == 5, "a 7 wide area was not shrunk to 5");
			sendBounds(container, abs.offset(-2, 0, 1), abs.offset(3, 0, 4));
			check(helper, old.getWorkBoundsMax().getX() - old.getWorkBoundsMin().getX() + 1 == 5, "a 5 wide area grew back past the limit");

			//an area made with the large size upgrade, the upgrade then taken out: moved and shrunk on both axes, not grown
			old.addUpgrade(net.shadowmage.ancientwarfare.core.upgrade.WorksiteUpgrade.SIZE_LARGE);
			sendBounds(container, abs.offset(-6, 0, 1), abs.offset(5, 0, 12));
			check(helper, old.getWorkBoundsMax().getX() - old.getWorkBoundsMin().getX() + 1 == 12, "with the large size upgrade a 12 x 12 area was refused");
			old.removeUpgrade(net.shadowmage.ancientwarfare.core.upgrade.WorksiteUpgrade.SIZE_LARGE);
			sendBounds(container, abs.offset(-5, 0, 1), abs.offset(6, 0, 12));
			check(helper, old.getWorkBoundsMin().equals(abs.offset(-5, 0, 1)), "a 12 x 12 area whose size upgrade was taken out was not moved");
			sendBounds(container, abs.offset(-5, 0, 1), abs.offset(6, 0, 13));
			check(helper, old.getWorkBoundsMax().getZ() == abs.getZ() + 12, "a 12 x 12 area without its upgrade grew to 13 deep");
			sendBounds(container, abs.offset(-2, 0, 1), abs.offset(6, 0, 9));
			check(helper, old.getWorkBoundsMax().getX() - old.getWorkBoundsMin().getX() + 1 == 9 && old.getWorkBoundsMax().getZ() == abs.getZ() + 9,
					"a 12 x 12 area without its upgrade was not shrunk to 9 x 9");

			//refused bounds keep the area, and the plots ticked in the same close are still taken
			byte[] map = new byte[16 * 16];
			map[0] = 1;
			net.minecraft.nbt.CompoundTag both = new net.minecraft.nbt.CompoundTag();
			both.putBoolean("guiClosed", true);
			both.putLong("min", abs.offset(-20, 0, 1).asLong());
			both.putLong("max", abs.offset(6, 0, 9).asLong());
			both.putByteArray("checkedMap", map);
			BlockPos minBefore = old.getWorkBoundsMin();
			container.handlePacketData(both);
			check(helper, old.getWorkBoundsMin().equals(minBefore), "an area grown past the limit was taken");
			check(helper, java.util.Arrays.equals(old.getTargetMap(), map), "the plots ticked were thrown away with refused bounds");
			container.removed(player);
			helper.setBlock(cropPos, net.minecraft.world.level.block.Blocks.AIR);
			helper.succeed();
		}
		finally {
			player.containerMenu = player.inventoryMenu;
			helper.getLevel().getServer().getPlayerList().remove(player);
		}
	}

	private static net.shadowmage.ancientwarfare.automation.tile.worksite.TileWorksiteBounded placeByPlayer(GameTestHelper helper, net.minecraft.server.level.ServerPlayer player,
			BlockPos rel, net.minecraft.world.item.BlockItem item) {
		BlockPos abs = helper.absolutePos(rel);
		player.setYRot(0F); //facing south
		player.setXRot(0F);
		player.setPos(abs.getX() + 0.5, abs.getY(), abs.getZ() - 2.5);
		ItemStack stack = new ItemStack(item);
		player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, stack);
		BlockPos ground = abs.below();
		net.minecraft.world.phys.BlockHitResult hit = new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(ground).add(0, 0.5, 0), net.minecraft.core.Direction.UP, ground, false);
		item.place(new net.minecraft.world.item.context.BlockPlaceContext(new net.minecraft.world.item.context.UseOnContext(player, net.minecraft.world.InteractionHand.MAIN_HAND, hit)));
		return (net.shadowmage.ancientwarfare.automation.tile.worksite.TileWorksiteBounded) helper.getLevel().getBlockEntity(abs);
	}

	private static void sendBounds(net.shadowmage.ancientwarfare.automation.container.ContainerWorksiteBoundsAdjust container, BlockPos min, BlockPos max) {
		net.minecraft.nbt.CompoundTag tag = new net.minecraft.nbt.CompoundTag();
		tag.putBoolean("guiClosed", true);
		tag.putLong("min", min.asLong());
		tag.putLong("max", max.asLong());
		container.handlePacketData(tag);
	}

	/*
	 * The Workers tab tells each viewer which workers it may un-assign (the server only takes the worker's owner or team;
	 * a friend may open the block), so the screen greys the others' ✘ with the reason instead of a click that does nothing.
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "worksiteWorkersMay")
	public static void worksiteWorkersTellWhoMayUnassign(GameTestHelper helper) {
		if (net.shadowmage.ancientwarfare.gametest.GameTestSupport.skipMockServerPlayerTestWithEpicFight(helper, "worksiteWorkersTellWhoMayUnassign")) {
			return;
		}
		BlockPos cropPos = new BlockPos(1, 2, 1);
		helper.setBlock(cropPos, AWAutomationBlocks.CROP_FARM.get());
		net.shadowmage.ancientwarfare.automation.tile.worksite.TileWorksiteFarm crop = helper.getBlockEntity(cropPos);
		net.minecraft.server.level.ServerPlayer player = helper.makeMockServerPlayerInLevel();
		crop.setOwner(player);
		BlockPos abs = helper.absolutePos(cropPos);
		player.setPos(abs.getX() + 1, abs.getY(), abs.getZ());
		java.util.List<net.shadowmage.ancientwarfare.npc.entity.NpcWorker> workers = new java.util.ArrayList<>();
		try {
			for (int i = 0; i < 2; i++) {
				net.shadowmage.ancientwarfare.npc.entity.NpcBase npc = net.shadowmage.ancientwarfare.gametest.GameTestSupport.createNpcWithStarterGear(helper.getLevel(), "worker", "farmer", "");
				npc.moveTo(abs.getX() + 2 + i, abs.getY(), abs.getZ() + 2, 0, 0);
				npc.setNoAi(true);
				npc.setOwnerName(player.getGameProfile().getName());
				helper.getLevel().addFreshEntity(npc);
				net.shadowmage.ancientwarfare.npc.entity.NpcWorker worker = (net.shadowmage.ancientwarfare.npc.entity.NpcWorker) npc;
				worker.assignWorksite(abs, crop);
				workers.add(worker);
			}
			workers.get(1).setOwnerName("Someone_Else"); //handed to another player after it was assigned
			var container = (net.shadowmage.ancientwarfare.automation.container.ContainerWorksiteWorkers) net.shadowmage.ancientwarfare.core.network.NetworkHandler
					.createContainerForTest(net.shadowmage.ancientwarfare.core.network.NetworkHandler.GUI_WORKSITE_WORKERS, player, abs.getX(), abs.getY(), abs.getZ());
			net.minecraft.nbt.ListTag list = container.listFor(helper.getLevel());
			java.util.Map<Integer, Boolean> may = new java.util.HashMap<>();
			for (int i = 0; i < list.size(); i++) {
				may.put(list.getCompound(i).getInt("id"), list.getCompound(i).getBoolean("may"));
			}
			check(helper, Boolean.TRUE.equals(may.get(workers.get(0).getId())), "the viewer's own worker is not marked as one it may un-assign: " + may);
			check(helper, Boolean.FALSE.equals(may.get(workers.get(1).getId())), "another player's worker is marked as one the viewer may un-assign: " + may);
			container.removed(player);
			helper.succeed();
		}
		finally {
			workers.forEach(net.minecraft.world.entity.Entity::discard);
			helper.getLevel().getServer().getPlayerList().remove(player);
		}
	}

	/*
	 * Worksite slots with a filter (crop farm Seeds and Bone meal, animal farm food and tools) refuse other items on every
	 * way in: a plain click and a right-click (one item, as Mouse Tweaks' drag sends), shift-click from the player
	 * inventory, and a hopper or pipe (the handler's insertItem). The client and the server use the same rule, so they
	 * cannot disagree. A plain click used to store an iron helmet in Seeds and dirt in Bone meal.
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "worksiteSlotFilters")
	public static void worksiteSlotsKeepTheirFilter(GameTestHelper helper) {
		if (net.shadowmage.ancientwarfare.gametest.GameTestSupport.skipMockServerPlayerTestWithEpicFight(helper, "worksiteSlotsKeepTheirFilter")) {
			return;
		}
		BlockPos cropPos = new BlockPos(1, 2, 1);
		helper.setBlock(cropPos, AWAutomationBlocks.CROP_FARM.get());
		net.shadowmage.ancientwarfare.automation.tile.worksite.TileWorksiteFarm crop = helper.getBlockEntity(cropPos);
		BlockPos animalPos = new BlockPos(5, 2, 1);
		helper.setBlock(animalPos, AWAutomationBlocks.ANIMAL_FARM.get());
		WorkSiteAnimalFarm animal = helper.getBlockEntity(animalPos);
		net.minecraft.server.level.ServerPlayer player = helper.makeMockServerPlayerInLevel();
		try {
			//crop farm: Seeds and Bone meal
			BlockPos abs = helper.absolutePos(cropPos);
			net.shadowmage.ancientwarfare.core.container.ContainerBase container = net.shadowmage.ancientwarfare.core.network.NetworkHandler.createContainerForTest(net.shadowmage.ancientwarfare.core.network.NetworkHandler.GUI_WORKSITE_CROP_FARM, player, abs.getX(), abs.getY(), abs.getZ());
			player.containerMenu = container;
			int seeds = slotOf(container, crop.plantableInventory);
			int bonemeal = slotOf(container, crop.miscInventory);
			check(helper, seeds >= 0 && bonemeal >= 0, "the crop farm screen has Seeds and Bone meal slots");
			refusedEverywhere(helper, container, player, seeds, crop.plantableInventory, new ItemStack(Items.IRON_HELMET), "Seeds");
			refusedEverywhere(helper, container, player, bonemeal, crop.miscInventory, new ItemStack(Items.DIRT, 5), "Bone meal");
			//the right items still go in, by a click and by a hopper
			container.setCarried(new ItemStack(Items.WHEAT_SEEDS, 8));
			container.clicked(seeds, 0, net.minecraft.world.inventory.ClickType.PICKUP, player);
			check(helper, count(crop.plantableInventory, Items.WHEAT_SEEDS) == 8, "seeds go into Seeds by a click");
			check(helper, crop.miscInventory.insertItem(0, new ItemStack(Items.BONE_MEAL, 4), false).isEmpty(), "a hopper puts bone meal into Bone meal");
			container.setCarried(ItemStack.EMPTY);
			container.removed(player);

			//animal farm: food and tools
			abs = helper.absolutePos(animalPos);
			container = net.shadowmage.ancientwarfare.core.network.NetworkHandler.createContainerForTest(net.shadowmage.ancientwarfare.core.network.NetworkHandler.GUI_WORKSITE_ANIMAL_FARM, player, abs.getX(), abs.getY(), abs.getZ());
			player.containerMenu = container;
			int food = slotOf(container, animal.foodInventory);
			int tool = slotOf(container, animal.toolInventory);
			check(helper, food >= 0 && tool >= 0, "the animal farm screen has food and tool slots");
			refusedEverywhere(helper, container, player, food, animal.foodInventory, new ItemStack(Items.DIRT, 5), "animal food");
			refusedEverywhere(helper, container, player, tool, animal.toolInventory, new ItemStack(Items.DIRT, 5), "animal tools");
			container.removed(player);
			helper.succeed();
		}
		finally {
			player.containerMenu = player.inventoryMenu;
			helper.getLevel().getServer().getPlayerList().remove(player);
		}
	}

	/* the first slot of the screen that shows this handler, or -1 */
	private static int slotOf(net.shadowmage.ancientwarfare.core.container.ContainerBase container, net.neoforged.neoforge.items.IItemHandler handler) {
		for (int i = 0; i < container.slots.size(); i++) {
			if (container.slots.get(i) instanceof net.neoforged.neoforge.items.SlotItemHandler s && s.getItemHandler() == handler) {
				return i;
			}
		}
		return -1;
	}

	private static void refusedEverywhere(GameTestHelper helper, net.shadowmage.ancientwarfare.core.container.ContainerBase container, net.minecraft.server.level.ServerPlayer player,
			int slot, net.neoforged.neoforge.items.IItemHandler handler, ItemStack wrong, String what) {
		check(helper, !container.slots.get(slot).mayPlace(wrong), what + ": the slot refuses " + wrong.getItem());
		container.setCarried(wrong.copy());
		container.clicked(slot, 0, net.minecraft.world.inventory.ClickType.PICKUP, player);
		container.clicked(slot, 1, net.minecraft.world.inventory.ClickType.PICKUP, player);
		check(helper, count(handler, wrong.getItem()) == 0 && container.getCarried().getCount() == wrong.getCount(), what + ": a click or right-click leaves " + wrong.getItem() + " with the player");
		container.setCarried(ItemStack.EMPTY);
		int playerSlot = container.slots.size() - container.playerSlots;
		container.slots.get(playerSlot).set(wrong.copy());
		container.transferStackInSlot(player, playerSlot);
		check(helper, count(handler, wrong.getItem()) == 0, what + ": shift-click does not put " + wrong.getItem() + " there");
		container.slots.get(playerSlot).set(ItemStack.EMPTY);
		check(helper, ItemStack.matches(handler.insertItem(0, wrong.copy(), false), wrong), what + ": a hopper or pipe cannot put " + wrong.getItem() + " there");
	}

	private static void pen(GameTestHelper helper) {
		fill(helper, 2, 1, 2, 8, 1, 8, Blocks.GRASS_BLOCK);
		for (int i = 2; i <= 8; i++) {
			helper.setBlock(i, 2, 2, Blocks.OAK_FENCE);
			helper.setBlock(i, 2, 8, Blocks.OAK_FENCE);
			helper.setBlock(2, 2, i, Blocks.OAK_FENCE);
			helper.setBlock(8, 2, i, Blocks.OAK_FENCE);
		}
	}

	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 1200)
	public static void animalFarmCullsSurplusCows(GameTestHelper helper) {
		pen(helper);
		BlockPos pos = new BlockPos(1, 2, 1);
		helper.setBlock(pos, AWAutomationBlocks.ANIMAL_FARM.get());
		WorkSiteAnimalFarm farm = helper.getBlockEntity(pos);
		farm.setBounds(helper.absolutePos(new BlockPos(3, 2, 3)), helper.absolutePos(new BlockPos(7, 2, 7)));
		for (int i = 0; i < 8; i++) {
			helper.spawnWithNoFreeWill(EntityType.COW, 3.5F + (i % 4), 2, 3.5F + (i / 4) * 2);
		}
		work(helper, farm);
		AABB area = new AABB(helper.absolutePos(new BlockPos(2, 1, 2))).minmax(new AABB(helper.absolutePos(new BlockPos(8, 4, 8))));
		helper.succeedWhen(() -> {
			int cows = helper.getLevel().getEntitiesOfClass(Cow.class, area, Cow::isAlive).size();
			check(helper, cows == farm.maxCowCount, "the farm culls down to maxCowCount (6), alive: " + cows);
			check(helper, count(farm.mainInventory, Items.BEEF) >= 2, "the drops of the culled cows are in the farm inventory, beef: " + count(farm.mainInventory, Items.BEEF));
		});
	}

	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 1200)
	public static void animalFarmBreedsCows(GameTestHelper helper) {
		pen(helper);
		BlockPos pos = new BlockPos(1, 2, 1);
		helper.setBlock(pos, AWAutomationBlocks.ANIMAL_FARM.get());
		WorkSiteAnimalFarm farm = helper.getBlockEntity(pos);
		farm.setBounds(helper.absolutePos(new BlockPos(3, 2, 3)), helper.absolutePos(new BlockPos(7, 2, 7)));
		helper.spawn(EntityType.COW, 4, 2, 4);
		helper.spawn(EntityType.COW, 6, 2, 6);
		farm.foodInventory.setStackInSlot(0, new ItemStack(Items.WHEAT, 8));
		work(helper, farm);
		AABB area = new AABB(helper.absolutePos(new BlockPos(2, 1, 2))).minmax(new AABB(helper.absolutePos(new BlockPos(8, 4, 8))));
		helper.succeedWhen(() -> {
			List<Cow> cows = helper.getLevel().getEntitiesOfClass(Cow.class, area, Cow::isAlive);
			check(helper, cows.stream().anyMatch(Cow::isBaby), "a calf was born, cows: " + cows.size());
			check(helper, count(farm.foodInventory, Items.WHEAT) == 6, "breeding one pair used 2 wheat, left: " + count(farm.foodInventory, Items.WHEAT));
		});
	}

	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 2400)
	public static void fishFarmCatchesFish(GameTestHelper helper) {
		//a 5x5 basin, 5 deep, below the farm level (glass walls keep the water in)
		fill(helper, 2, 1, 2, 8, 6, 8, Blocks.GLASS);
		fill(helper, 3, 2, 3, 7, 6, 7, Blocks.WATER);
		BlockPos pos = new BlockPos(1, 7, 1);
		helper.setBlock(pos, AWAutomationBlocks.FISH_FARM.get());
		WorkSiteFishFarm farm = helper.getBlockEntity(pos);
		farm.setBounds(helper.absolutePos(new BlockPos(3, 7, 3)), helper.absolutePos(new BlockPos(7, 7, 7)));
		check(helper, farm.getWorkBoundsMax().getY() == helper.absolutePos(pos).getY() - 1 && farm.getWorkBoundsMin().getY() == helper.absolutePos(pos).getY() - 5,
				"the fish farm works the 5 layers below it: " + farm.getWorkBoundsMin() + " " + farm.getWorkBoundsMax());
		work(helper, farm);
		helper.succeedWhen(() -> check(helper, InventoryTools.stream(farm.mainInventory).anyMatch(s -> !s.isEmpty()), "something was fished"));
	}

	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 200)
	public static void autoCraftingCraftsRecipe(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		BlockPos pos = new BlockPos(2, 2, 2);
		helper.setBlock(pos, AWAutomationBlocks.AUTO_CRAFTING.get());
		TileAutoCrafting tile = helper.getBlockEntity(pos);
		CraftingContainer matrix = tile.craftingRecipeMemory.craftMatrix;
		matrix.setItem(0, new ItemStack(Items.OAK_LOG));
		List<ICraftingRecipe> recipes = AWCraftingManager.findMatchingRecipes(matrix, level, null);
		check(helper, !recipes.isEmpty(), "the planks recipe is found");
		tile.craftingRecipeMemory.setRecipe(recipes.get(0));
		tile.resourceInventory.setStackInSlot(0, new ItemStack(Items.OAK_LOG, 3));
		IItemHandler down = level.getCapability(Capabilities.ItemHandler.BLOCK, helper.absolutePos(pos), Direction.DOWN);
		IItemHandler side = level.getCapability(Capabilities.ItemHandler.BLOCK, helper.absolutePos(pos), Direction.NORTH);
		check(helper, down == tile.outputInventory && side == tile.resourceInventory, "bottom side = output inventory, other sides = resource inventory");
		work(helper, tile);
		helper.succeedWhen(() -> {
			check(helper, count(tile.outputInventory, Items.OAK_PLANKS) == 12, "3 logs were crafted into 12 planks: " + count(tile.outputInventory, Items.OAK_PLANKS));
			check(helper, count(tile.resourceInventory, Items.OAK_LOG) == 0, "the logs were used");
		});
	}

	/*
	 * item stacks with components (an enchanted sword) survive saving and loading of a worksite
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE)
	public static void worksiteInventoryKeepsEnchantments(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		BlockPos pos = new BlockPos(2, 2, 2);
		helper.setBlock(pos, AWAutomationBlocks.CROP_FARM.get());
		WorkSiteCropFarm farm = helper.getBlockEntity(pos);
		ItemStack sword = new ItemStack(Items.DIAMOND_SWORD);
		net.minecraft.core.Holder<net.minecraft.world.item.enchantment.Enchantment> sharpness = level.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT).getOrThrow(net.minecraft.world.item.enchantment.Enchantments.SHARPNESS);
		sword.enchant(sharpness, 4);
		sword.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME, net.minecraft.network.chat.Component.literal("GT blade"));
		farm.mainInventory.setStackInSlot(3, sword.copy());
		net.minecraft.nbt.CompoundTag saved = farm.saveWithoutMetadata(level.registryAccess());
		farm.mainInventory.setStackInSlot(3, ItemStack.EMPTY);
		farm.loadWithComponents(saved, level.registryAccess());
		ItemStack loaded = farm.mainInventory.getStackInSlot(3);
		check(helper, loaded.is(Items.DIAMOND_SWORD), "the sword is back after loading: " + loaded);
		check(helper, loaded.getEnchantments().getLevel(sharpness) == 4, "sharpness 4 survived: " + loaded.getEnchantments());
		check(helper, ItemStack.isSameItemSameComponents(sword, loaded), "all components survived");
		helper.succeed();
	}

	//************************************** WAREHOUSE ***************************************//

	private static TileWarehouse warehouse(GameTestHelper helper) {
		BlockPos pos = new BlockPos(1, 2, 1);
		helper.setBlock(pos, AWAutomationBlocks.WAREHOUSE_CONTROL.get());
		helper.setBlock(new BlockPos(3, 2, 3), AWAutomationBlocks.WAREHOUSE_STORAGE.get().defaultBlockState().setValue(BlockWarehouseStorage.SIZE, BlockWarehouseStorage.Size.SMALL));
		helper.setBlock(new BlockPos(4, 2, 3), AWAutomationBlocks.WAREHOUSE_INTERFACE.get());
		helper.setBlock(new BlockPos(1, 3, 1), AWAutomationBlocks.WAREHOUSE_CRAFTING.get());//the crafting station sits on top of the control block
		TileWarehouse warehouse = helper.getBlockEntity(pos);
		warehouse.setBounds(helper.absolutePos(new BlockPos(3, 2, 3)), helper.absolutePos(new BlockPos(5, 2, 5)));
		return warehouse;
	}

	/* a stock linker whose warehouse unloads (the linker's own chunk stays loaded) gives no signal at once, not its last one */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 200)
	public static void stockLinkerNoSignalWhenWarehouseUnloads(GameTestHelper helper) {
		TileWarehouse warehouse = warehouse(helper);
		BlockPos at = new BlockPos(5, 2, 5);
		helper.setBlock(at, AWAutomationBlocks.WAREHOUSE_STOCK_LINKER.get().defaultBlockState());
		net.shadowmage.ancientwarfare.automation.tile.warehouse2.TileWarehouseStockLinker linker = helper.getBlockEntity(at);
		List<net.shadowmage.ancientwarfare.automation.tile.warehouse2.TileWarehouseStockLinker.WarehouseStockFilter> lines = new ArrayList<>();
		lines.add(new net.shadowmage.ancientwarfare.automation.tile.warehouse2.TileWarehouseStockLinker.WarehouseStockFilter(new ItemStack(Items.WHEAT), 2, 0, 5));
		linker.setFilters(lines);
		boolean[] unloaded = new boolean[1];
		helper.onEachTick(() -> {
			if (!unloaded[0]) {
				if (linker.getController().isPresent() && linker.getEqualityHandle()) {
					//linked, and "wheat < 5" holds for its empty warehouse: the signal is on. Now the warehouse's chunk unloads
					warehouse.onChunkUnloaded();
					warehouse.setRemoved();
					unloaded[0] = true;
					//at once, in the same tick: no controller, no signal
					boolean linked = linker.getController().isPresent();
					boolean signal = linker.getEqualityHandle();
					check(helper, !linked, "the linker let go of the unloaded warehouse");
					check(helper, !signal, "no signal once the warehouse is unloaded");
				}
			} else {
				//a tick later the linker's update has dropped the removed object. (In this test the warehouse block stays in a
				//loaded chunk, so the game may make a new block entity there and the linker may link to that one: allowed.)
				check(helper, linker.getController().map(c -> c != warehouse).orElse(true), "the linker never links to the removed warehouse again");
				warehouse.clearRemoved();
				helper.succeed();
			}
		});
	}

	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 600)
	public static void warehouseStoresIndexesAndReturnsItems(GameTestHelper helper) {
		TileWarehouse warehouse = warehouse(helper);
		TileWarehouseInterface iface = helper.getBlockEntity(new BlockPos(4, 2, 3));
		IItemHandler inventory = helper.getLevel().getCapability(Capabilities.ItemHandler.BLOCK, helper.absolutePos(new BlockPos(4, 2, 3)), Direction.UP);
		check(helper, inventory != null && inventory == iface.getItemHandler(null), "the interface exposes its inventory");
		inventory.insertItem(0, new ItemStack(Items.COBBLESTONE, 64), false);
		inventory.insertItem(1, new ItemStack(Items.IRON_INGOT, 10), false);
		work(helper, warehouse);
		boolean[] stored = new boolean[1];
		helper.succeedWhen(() -> {
			if (!stored[0]) {
				check(helper, warehouse.getMaxStorage() > 0, "the storage block registered with the controller, capacity " + warehouse.getMaxStorage());
				check(helper, warehouse.getCountOf(new ItemStack(Items.COBBLESTONE)) == 64 && warehouse.getCountOf(new ItemStack(Items.IRON_INGOT)) == 10,
						"the items moved from the interface into the warehouse: " + warehouse.getCountOf(new ItemStack(Items.COBBLESTONE)) + " / " + warehouse.getCountOf(new ItemStack(Items.IRON_INGOT)));
				check(helper, count(inventory, Items.COBBLESTONE) == 0, "the interface was emptied");
				//now ask for 16 cobblestone through an interface filter
				stored[0] = true;
				WarehouseInterfaceFilter filter = new WarehouseInterfaceFilter();
				filter.setFilterItem(new ItemStack(Items.COBBLESTONE));
				filter.setFilterQuantity(16);
				List<WarehouseInterfaceFilter> filters = new ArrayList<>(Collections.singletonList(filter));
				iface.setFilters(filters);
			}
			check(helper, count(inventory, Items.COBBLESTONE) == 16, "the interface was filled with the 16 requested cobblestone: " + count(inventory, Items.COBBLESTONE));
			check(helper, warehouse.getCountOf(new ItemStack(Items.COBBLESTONE)) == 48, "48 cobblestone stay in the warehouse: " + warehouse.getCountOf(new ItemStack(Items.COBBLESTONE)));
			check(helper, warehouse.getCountOf(new ItemStack(Items.IRON_INGOT)) == 10, "the iron stays in the warehouse");
		});
	}

	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 600)
	public static void warehouseCraftingStationCraftsFromStock(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		TileWarehouse warehouse = warehouse(helper);
		BlockPos stationPos = new BlockPos(1, 3, 1);
		TileWarehouseCraftingStation station = helper.getBlockEntity(stationPos);
		IItemHandler inventory = level.getCapability(Capabilities.ItemHandler.BLOCK, helper.absolutePos(new BlockPos(4, 2, 3)), Direction.UP);
		inventory.insertItem(0, new ItemStack(Items.OAK_LOG, 5), false);
		work(helper, warehouse);
		boolean[] crafted = new boolean[1];
		helper.succeedWhen(() -> {
			check(helper, warehouse.getCountOf(new ItemStack(Items.OAK_LOG)) == (crafted[0] ? 4 : 5), "the logs are in the warehouse: " + warehouse.getCountOf(new ItemStack(Items.OAK_LOG)));
			if (!crafted[0]) {
				check(helper, station.getWarehouse() == warehouse, "the crafting station found its warehouse");
				//what ContainerWarehouseCraftingStation.handleOnTake does when the result is taken (the container itself can only
				//be created through NetworkHandler.openGui for a real player, so its logic is replayed here)
				CraftingContainer matrix = station.craftingRecipeMemory.craftMatrix;
				matrix.setItem(0, new ItemStack(Items.OAK_LOG));
				List<ICraftingRecipe> recipes = AWCraftingManager.findMatchingRecipes(matrix, level, null);
				check(helper, !recipes.isEmpty(), "the planks recipe is found");
				ICraftingRecipe recipe = recipes.get(0);
				station.craftingRecipeMemory.setRecipe(recipe);
				check(helper, station.craftingRecipeMemory.outputSlot.getItem(0).is(Items.OAK_PLANKS), "the output slot shows planks");
				IItemHandler stock = warehouse.getItemHandler();
				net.minecraft.core.NonNullList<ItemStack> resources = AWCraftingManager.getRecipeInventoryMatch(recipe, station.craftingRecipeMemory.getCraftingStacks(), s -> warehouse.getCountOf(s) >= s.getCount(), stock);
				check(helper, !resources.isEmpty() && resources.get(0).is(Items.OAK_LOG), "the ingredients are found in the warehouse stock: " + resources);
				InventoryTools.removeItems(stock, resources);
				check(helper, warehouse.getCountOf(new ItemStack(Items.OAK_LOG)) == 4, "one log was taken from the warehouse stock: " + warehouse.getCountOf(new ItemStack(Items.OAK_LOG)));
				crafted[0] = true;
			}
		});
	}

	//************************************** MAILBOX ***************************************//

	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 200)
	public static void mailboxDeliversWithDelay(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		BlockPos posA = new BlockPos(2, 2, 2);
		BlockPos posB = new BlockPos(6, 2, 2);
		helper.setBlock(posA, AWAutomationBlocks.MAILBOX.get());
		helper.setBlock(posB, AWAutomationBlocks.MAILBOX.get());
		TileMailbox boxA = helper.getBlockEntity(posA);
		TileMailbox boxB = helper.getBlockEntity(posB);
		String nameA = "gt_a_" + helper.absolutePos(posA).asLong();
		String nameB = "gt_b_" + helper.absolutePos(posB).asLong();
		MailboxData data = AWGameData.INSTANCE.getData(level, MailboxData.class);
		data.addMailbox(null, nameA);
		data.addMailbox(null, nameB);
		boxA.setMailboxName(nameA);
		boxB.setMailboxName(nameB);
		boxA.setTargetName(nameB);
		IItemHandler top = level.getCapability(Capabilities.ItemHandler.BLOCK, helper.absolutePos(posA), Direction.UP);
		IItemHandler bottom = level.getCapability(Capabilities.ItemHandler.BLOCK, helper.absolutePos(posA), Direction.DOWN);
		check(helper, top == boxA.sendInventory && bottom == boxA.receivedInventory, "top side = send inventory, bottom side = received inventory");
		boxA.sendInventory.setStackInSlot(0, new ItemStack(Items.DIAMOND, 3));
		//4 blocks apart, mailboxTimePerBlock = 10 -> 40 ticks of travel
		long start = helper.getTick();
		long[] arrived = new long[] {-1};
		helper.onEachTick(() -> {
			if (arrived[0] < 0 && count(boxB.receivedInventory, Items.DIAMOND) == 3) {
				arrived[0] = helper.getTick() - start;
				check(helper, count(boxA.sendInventory, Items.DIAMOND) == 0, "the diamonds left the sender");
				check(helper, arrived[0] >= 4 * AWAutomationStatics.mailboxTimePerBlock && arrived[0] <= 4 * AWAutomationStatics.mailboxTimePerBlock + 5,
						"delivery takes distance * mailboxTimePerBlock = 40 ticks, took " + arrived[0]);
				helper.succeed();
			}
		});
	}

	//************************************** CHUNK LOADER ***************************************//

	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE)
	public static void chunkLoaderForcesChunks(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		BlockPos pos = new BlockPos(2, 2, 2);
		helper.setBlock(pos, AWAutomationBlocks.CHUNK_LOADER_SIMPLE.get());
		BlockPos abs = helper.absolutePos(pos);
		helper.runAfterDelay(2, () -> {
			ForcedChunksSavedData saved = level.getDataStorage().computeIfAbsent(ForcedChunksSavedData.factory(), "chunks");
			int forced = saved.getBlockForcedChunks().getTickingChunks().values().stream().mapToInt(set -> set.contains(new ChunkPos(abs).toLong()) ? set.size() : 0).sum();
			check(helper, forced == 9, "the simple chunk loader forces the 3x3 chunks around it, forced: " + forced);
			helper.setBlock(pos, Blocks.AIR);
			long left = saved.getBlockForcedChunks().getTickingChunks().values().stream().filter(set -> set.contains(new ChunkPos(abs).toLong())).count();
			check(helper, left == 0, "breaking the block releases the chunks");
			helper.succeed();
		});
	}

	/*
	 * A mailbox's side lists come only from the server: a message from a client that carries them is ignored, so a
	 * second viewer of the same box can't hit a half-built update (review: a forged "receivedSides" changed the tile's
	 * list for one container, and the other container's detectAndSendChanges then wrote into a null tag).
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "mailboxSides")
	public static void mailboxSidesOnlyFromServer(GameTestHelper helper) {
		if (net.shadowmage.ancientwarfare.gametest.GameTestSupport.skipMockServerPlayerTestWithEpicFight(helper, "mailboxSidesOnlyFromServer")) {
			return;
		}
		BlockPos pos = new BlockPos(1, 2, 1);
		helper.setBlock(pos, AWAutomationBlocks.MAILBOX.get());
		BlockPos at = helper.absolutePos(pos);
		net.shadowmage.ancientwarfare.automation.tile.TileMailbox box = helper.getBlockEntity(pos);
		java.util.List<Direction> before = new ArrayList<>(box.receivedSides);
		net.minecraft.server.level.ServerPlayer first = helper.makeMockServerPlayerInLevel();
		net.minecraft.server.level.ServerPlayer second = helper.makeMockServerPlayerInLevel();
		try {
			net.shadowmage.ancientwarfare.core.container.ContainerBase a = net.shadowmage.ancientwarfare.core.network.NetworkHandler.createContainerForTest(
					net.shadowmage.ancientwarfare.core.network.NetworkHandler.GUI_MAILBOX_INVENTORY, first, at.getX(), at.getY(), at.getZ());
			net.shadowmage.ancientwarfare.core.container.ContainerBase b = net.shadowmage.ancientwarfare.core.network.NetworkHandler.createContainerForTest(
					net.shadowmage.ancientwarfare.core.network.NetworkHandler.GUI_MAILBOX_INVENTORY, second, at.getX(), at.getY(), at.getZ());
			net.minecraft.nbt.CompoundTag forged = new net.minecraft.nbt.CompoundTag();
			forged.putIntArray("receivedSides", new int[] {2, 99});
			a.handlePacketData(forged);
			check(helper, box.receivedSides.equals(before), "a client's side list is ignored on the server: " + box.receivedSides);
			b.detectAndSendChanges(); //threw a NullPointerException before
			a.detectAndSendChanges();
		}
		finally {
			helper.getLevel().getServer().getPlayerList().remove(first);
			helper.getLevel().getServer().getPlayerList().remove(second);
		}
		helper.succeed();
	}

	/*
	 * A side message with a base that has no face (ANY_SIDE, NONE) or an access the screen never sends is refused: it put
	 * null in a side list and every later save of the chunk threw. A face is in a list at most once, and a second viewer
	 * gets a side change (the container compared the tile's list with itself).
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "mailboxSides")
	public static void mailboxSideMessagesKeepListsSound(GameTestHelper helper) {
		if (net.shadowmage.ancientwarfare.gametest.GameTestSupport.skipMockServerPlayerTestWithEpicFight(helper, "mailboxSideMessagesKeepListsSound")) {
			return;
		}
		BlockPos pos = new BlockPos(1, 2, 1);
		helper.setBlock(pos, AWAutomationBlocks.MAILBOX.get());
		BlockPos at = helper.absolutePos(pos);
		net.shadowmage.ancientwarfare.automation.tile.TileMailbox box = helper.getBlockEntity(pos);
		net.minecraft.server.level.ServerPlayer first = helper.makeMockServerPlayerInLevel();
		net.minecraft.server.level.ServerPlayer second = helper.makeMockServerPlayerInLevel();
		try {
			var a = (net.shadowmage.ancientwarfare.automation.container.ContainerMailbox) net.shadowmage.ancientwarfare.core.network.NetworkHandler.createContainerForTest(
					net.shadowmage.ancientwarfare.core.network.NetworkHandler.GUI_MAILBOX_INVENTORY, first, at.getX(), at.getY(), at.getZ());
			var b = (net.shadowmage.ancientwarfare.automation.container.ContainerMailbox) net.shadowmage.ancientwarfare.core.network.NetworkHandler.createContainerForTest(
					net.shadowmage.ancientwarfare.core.network.NetworkHandler.GUI_MAILBOX_INVENTORY, second, at.getX(), at.getY(), at.getZ());
			for (int base : new int[] {6, 7}) {
				net.minecraft.nbt.CompoundTag forged = new net.minecraft.nbt.CompoundTag();
				net.minecraft.nbt.CompoundTag change = new net.minecraft.nbt.CompoundTag();
				change.putInt("baseSide", base);
				change.putInt("accessSide", 0);
				forged.put("accessChange", change);
				a.handlePacketData(forged);
			}
			check(helper, !box.receivedSides.contains(null) && !box.sendSides.contains(null), "a side list holds null: " + box.receivedSides + " " + box.sendSides);
			box.saveWithFullMetadata(helper.getLevel().registryAccess()); //threw a NullPointerException with null in a list
			b.detectAndSendChanges();
			int before = b.receivedSides.size();
			for (int i = 0; i < 2; i++) { //the front to the received slots, twice (a stale second screen)
				net.minecraft.nbt.CompoundTag msg = new net.minecraft.nbt.CompoundTag();
				net.minecraft.nbt.CompoundTag change = new net.minecraft.nbt.CompoundTag();
				change.putInt("baseSide", net.shadowmage.ancientwarfare.core.block.BlockRotationHandler.RelativeSide.FRONT.ordinal());
				change.putInt("accessSide", net.shadowmage.ancientwarfare.core.block.BlockRotationHandler.RelativeSide.TOP.ordinal());
				msg.put("accessChange", change);
				a.handlePacketData(msg);
			}
			check(helper, box.receivedSides.size() == before + 1, "the front is in the received list " + (box.receivedSides.size() - before) + " times: " + box.receivedSides);
			b.detectAndSendChanges();
			check(helper, b.receivedSides.size() == before + 1, "the second viewer's container did not take the change: " + b.receivedSides);
			check(helper, b.receivedSides != box.receivedSides, "the container holds the tile's own list, so it can never see a change");
		}
		finally {
			helper.getLevel().getServer().getPlayerList().remove(first);
			helper.getLevel().getServer().getPlayerList().remove(second);
		}
		helper.succeed();
	}

	//private mailbox: who may open it (owner and server operators only; 1.12 let everyone in)

	private static final int MAILBOX_GUI = net.shadowmage.ancientwarfare.core.network.NetworkHandler.GUI_MAILBOX_INVENTORY;

	private static TileMailbox privateBoxOf(GameTestHelper helper, BlockPos pos, net.minecraft.world.entity.player.Player owner, boolean privateBox) {
		helper.setBlock(pos, AWAutomationBlocks.MAILBOX.get());
		TileMailbox box = helper.getBlockEntity(pos);
		box.setOwner(owner);
		box.setPrivateBox(privateBox);
		return box;
	}

	private static net.minecraft.world.InteractionResult clickMailbox(GameTestHelper helper, BlockPos pos, net.minecraft.world.entity.player.Player player) {
		BlockPos at = helper.absolutePos(pos);
		return helper.getLevel().getBlockState(at).useWithoutItem(helper.getLevel(), player,
				new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(at), Direction.UP, at, false));
	}

	/*
	 * The container the server builds when the mailbox opens for an allowed player. The block click itself is not run
	 * for them: it ends in the open-screen payload, which a mock player's connection cannot take.
	 */
	private static net.shadowmage.ancientwarfare.automation.container.ContainerMailbox openMailbox(GameTestHelper helper, BlockPos pos, net.minecraft.world.entity.player.Player player) {
		BlockPos at = helper.absolutePos(pos);
		return (net.shadowmage.ancientwarfare.automation.container.ContainerMailbox) net.shadowmage.ancientwarfare.core.network.NetworkHandler.createContainerForTest(MAILBOX_GUI, player, at.getX(), at.getY(), at.getZ());
	}

	/* the owner of a private mailbox gets its container and edits their private names */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "mailboxSides")
	public static void privateMailboxOpensForOwner(GameTestHelper helper) {
		if (net.shadowmage.ancientwarfare.gametest.GameTestSupport.skipMockServerPlayerTestWithEpicFight(helper, "privateMailboxOpensForOwner")) {
			return;
		}
		BlockPos pos = new BlockPos(1, 2, 1);
		BlockPos at = helper.absolutePos(pos);
		net.minecraft.server.level.ServerPlayer owner = helper.makeMockServerPlayerInLevel();
		try {
			owner.moveTo(at.getX() + 0.5, at.getY() + 1, at.getZ() + 0.5);
			TileMailbox box = privateBoxOf(helper, pos, owner, true);
			check(helper, box.mayOpen(owner), "the owner may open their private box");
			var c = openMailbox(helper, pos, owner);
			check(helper, c != null && c.stillValid(owner), "the mailbox opens for its owner and stays valid");
			net.minecraft.nbt.CompoundTag add = new net.minecraft.nbt.CompoundTag();
			add.putString("addMailbox", "owner-name-235");
			c.handlePacketData(add);
			MailboxData data = AWGameData.INSTANCE.getData(helper.getLevel(), MailboxData.class);
			check(helper, data.getPrivateBoxNames(box.getOwner().getName()).contains("owner-name-235"), "the owner adds a private name");
			data.deleteMailbox(box.getOwner().getName(), "owner-name-235");
		}
		finally {
			helper.getLevel().getServer().getPlayerList().remove(owner);
		}
		helper.succeed();
	}

	/*
	 * Another player (no operator) is refused at a private mailbox: the block click opens nothing, the server builds
	 * no container for a request that did not come from the click, a container held from before the box turned private
	 * is no longer valid and its messages change nothing, and one message cannot turn a public box private and edit
	 * the owner's private names in the same step.
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "mailboxSides")
	public static void privateMailboxRefusesOtherPlayer(GameTestHelper helper) {
		if (net.shadowmage.ancientwarfare.gametest.GameTestSupport.skipMockServerPlayerTestWithEpicFight(helper, "privateMailboxRefusesOtherPlayer")) {
			return;
		}
		BlockPos pos = new BlockPos(1, 2, 1);
		BlockPos at = helper.absolutePos(pos);
		net.minecraft.server.level.ServerPlayer owner = helper.makeMockServerPlayerInLevel();
		net.minecraft.server.level.ServerPlayer other = helper.makeMockServerPlayerInLevel();
		try {
			other.moveTo(at.getX() + 0.5, at.getY() + 1, at.getZ() + 0.5);
			check(helper, !other.hasPermissions(2), "the mock player is no operator");
			TileMailbox box = privateBoxOf(helper, pos, owner, false);
			MailboxData data = AWGameData.INSTANCE.getData(helper.getLevel(), MailboxData.class);
			String ownerName = box.getOwner().getName();
			//a container the other player got while the box was public
			var held = openMailbox(helper, pos, other);
			check(helper, held != null && held.stillValid(other), "a public box opens for another player");
			//one message that turns the box private and adds a name: the name is not added to the owner's private names
			net.minecraft.nbt.CompoundTag both = new net.minecraft.nbt.CompoundTag();
			both.putBoolean("privateBox", true);
			both.putString("addMailbox", "forged-235-a");
			held.handlePacketData(both);
			check(helper, !box.isPrivateBox(), "the switch does nothing for another player");
			check(helper, !data.getPrivateBoxNames(ownerName).contains("forged-235-a"), "a name sent together with the private switch is not added to the owner's private names");
			data.deleteMailbox(null, "forged-235-a"); //it went to the public names, as any name added at a public box
			box.setPrivateBox(true); //the owner switches
			check(helper, !box.mayOpen(other), "another player may not open a private box");
			check(helper, !held.stillValid(other), "the held container is no longer valid for the other player");
			net.minecraft.nbt.CompoundTag add = new net.minecraft.nbt.CompoundTag();
			add.putString("addMailbox", "forged-235-b");
			add.putBoolean("privateBox", false);
			add.putBoolean("autoExport", true);
			held.handlePacketData(add);
			check(helper, box.isPrivateBox() && !box.isAutoExport(), "a message from the held container changes nothing on the box");
			check(helper, !data.getPrivateBoxNames(ownerName).contains("forged-235-b"), "a message from the held container adds no private name");
			//the block click
			clickMailbox(helper, pos, other);
			check(helper, !(other.containerMenu instanceof net.shadowmage.ancientwarfare.core.container.ContainerBase),
					"the block click opens nothing for another player, open is " + other.containerMenu.getClass().getSimpleName());
			//a request that does not come from the block click (the path a GUI packet takes)
			check(helper, openMailbox(helper, pos, other) == null,
					"the server builds no container of a private box for another player");
			net.shadowmage.ancientwarfare.core.network.NetworkHandler.INSTANCE.openGui(other, MAILBOX_GUI, at.getX(), at.getY(), at.getZ());
			check(helper, !(other.containerMenu instanceof net.shadowmage.ancientwarfare.core.container.ContainerBase),
					"openGui opens nothing for another player, open is " + other.containerMenu.getClass().getSimpleName());
		}
		finally {
			helper.getLevel().getServer().getPlayerList().remove(owner);
			helper.getLevel().getServer().getPlayerList().remove(other);
		}
		helper.succeed();
	}

	/*
	 * The Private switch is the owner's and an operator's. Another player at a public box sends the switch message: the box
	 * stays public and keeps its name and target, and the rest of the public box still works for them. The owner's own
	 * message switches it.
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "mailboxSides")
	public static void publicMailboxSwitchOnlyForOwner(GameTestHelper helper) {
		if (net.shadowmage.ancientwarfare.gametest.GameTestSupport.skipMockServerPlayerTestWithEpicFight(helper, "publicMailboxSwitchOnlyForOwner")) {
			return;
		}
		BlockPos pos = new BlockPos(1, 2, 1);
		BlockPos at = helper.absolutePos(pos);
		BlockPos unowned = new BlockPos(3, 2, 1);
		net.minecraft.server.level.ServerPlayer owner = helper.makeMockServerPlayerInLevel();
		net.minecraft.server.level.ServerPlayer other = helper.makeMockServerPlayerInLevel();
		try {
			owner.moveTo(at.getX() + 0.5, at.getY() + 1, at.getZ() + 0.5);
			other.moveTo(at.getX() + 0.5, at.getY() + 1, at.getZ() + 0.5);
			TileMailbox box = privateBoxOf(helper, pos, owner, false);
			box.setMailboxName("switch-235-name");
			box.setTargetName("switch-235-target");
			var c = openMailbox(helper, pos, other);
			check(helper, c != null && !c.privateSwitchAllowed, "the screen of another player is told the switch is not theirs");
			net.minecraft.nbt.CompoundTag flip = new net.minecraft.nbt.CompoundTag();
			flip.putBoolean("privateBox", true);
			c.handlePacketData(flip);
			check(helper, !box.isPrivateBox(), "the box stays public");
			check(helper, "switch-235-name".equals(box.getMailboxName()) && "switch-235-target".equals(box.getTargetName()),
					"the box keeps its name and target: " + box.getMailboxName() + " / " + box.getTargetName());
			check(helper, c.stillValid(other), "the public box stays open for the other player");
			net.minecraft.nbt.CompoundTag export = new net.minecraft.nbt.CompoundTag();
			export.putBoolean("autoExport", true);
			c.handlePacketData(export);
			check(helper, box.isAutoExport(), "the rest of a public box still works for another player");

			var mine = openMailbox(helper, pos, owner);
			check(helper, mine != null && mine.privateSwitchAllowed, "the owner's screen has the switch");
			mine.handlePacketData(flip);
			check(helper, box.isPrivateBox() && box.getMailboxName() == null, "the owner's message switches the box to private");
			net.minecraft.nbt.CompoundTag back = new net.minecraft.nbt.CompoundTag();
			back.putBoolean("privateBox", false);
			c.handlePacketData(back);
			check(helper, box.isPrivateBox(), "another player cannot switch it back either");

			helper.setBlock(unowned, AWAutomationBlocks.MAILBOX.get());
			TileMailbox noOwner = helper.getBlockEntity(unowned);
			check(helper, noOwner.maySwitchPrivate(other), "a box without an owner is switched by everyone, as before");
		}
		finally {
			helper.getLevel().getServer().getPlayerList().remove(owner);
			helper.getLevel().getServer().getPlayerList().remove(other);
		}
		helper.succeed();
	}

	/* a server operator opens another player's private mailbox */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "mailboxSides")
	public static void privateMailboxOpensForOperator(GameTestHelper helper) {
		if (net.shadowmage.ancientwarfare.gametest.GameTestSupport.skipMockServerPlayerTestWithEpicFight(helper, "privateMailboxOpensForOperator")) {
			return;
		}
		BlockPos pos = new BlockPos(1, 2, 1);
		BlockPos at = helper.absolutePos(pos);
		net.minecraft.server.level.ServerPlayer owner = helper.makeMockServerPlayerInLevel();
		net.minecraft.server.level.ServerPlayer operator = helper.makeMockServerPlayerInLevel();
		net.minecraft.server.players.PlayerList players = helper.getLevel().getServer().getPlayerList();
		try {
			operator.moveTo(at.getX() + 0.5, at.getY() + 1, at.getZ() + 0.5);
			TileMailbox box = privateBoxOf(helper, pos, owner, true);
			check(helper, !box.mayOpen(operator), "before being made operator the player is refused");
			//PlayerList.op would give the level of GameTestServer.getOperatorUserPermissionLevel, which is 0
			players.getOps().add(new net.minecraft.server.players.ServerOpListEntry(operator.getGameProfile(), 2, false));
			check(helper, operator.hasPermissions(2), "the player is an operator now");
			check(helper, box.mayOpen(operator), "an operator may open a private box");
			var c = openMailbox(helper, pos, operator);
			check(helper, c != null && c.stillValid(operator), "the mailbox opens for an operator and stays valid");
		}
		finally {
			players.getOps().remove(operator.getGameProfile());
			players.remove(owner);
			players.remove(operator);
		}
		helper.succeed();
	}

	private static net.minecraft.server.level.ServerPlayer namedPlayerAt(GameTestHelper helper, BlockPos pos, String name) {
		BlockPos at = helper.absolutePos(pos);
		net.minecraft.server.level.ServerPlayer p = net.neoforged.neoforge.common.util.FakePlayerFactory.get(helper.getLevel(),
				new com.mojang.authlib.GameProfile(java.util.UUID.nameUUIDFromBytes(name.getBytes(java.nio.charset.StandardCharsets.UTF_8)), name));
		p.moveTo(at.getX() + 0.5, at.getY() + 1, at.getZ() + 0.5);
		return p;
	}

	/*
	 * A scoreboard team mate of the owner is refused at a private mailbox like any other player: no container, the block
	 * click opens nothing, no Private switch. The same player opens the box while it is public, so the refusal comes from
	 * the private rule.
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "mailboxSides")
	public static void privateMailboxRefusesTeamMate(GameTestHelper helper) {
		BlockPos pos = new BlockPos(1, 2, 1);
		net.minecraft.world.scores.Scoreboard board = helper.getLevel().getScoreboard();
		net.minecraft.world.scores.PlayerTeam team = board.getPlayerTeam("aw_mail_team") != null ? board.getPlayerTeam("aw_mail_team") : board.addPlayerTeam("aw_mail_team");
		try {
			net.minecraft.server.level.ServerPlayer mate = namedPlayerAt(helper, pos, "GTMailMate");
			java.util.UUID ownerId = java.util.UUID.nameUUIDFromBytes("GTMailOwner".getBytes(java.nio.charset.StandardCharsets.UTF_8));
			board.addPlayerToTeam("GTMailOwner", team);
			board.addPlayerToTeam("GTMailMate", team);
			check(helper, net.shadowmage.ancientwarfare.core.owner.TeamViewerRegistry.areTeamMates(helper.getLevel(), ownerId, mate.getUUID(), "GTMailOwner", "GTMailMate"),
					"the two players are team mates");
			check(helper, !mate.hasPermissions(2), "the team mate is no operator");
			helper.setBlock(pos, AWAutomationBlocks.MAILBOX.get());
			TileMailbox box = helper.getBlockEntity(pos);
			box.setOwner(net.shadowmage.ancientwarfare.core.owner.Owner.of(ownerId, "GTMailOwner"));
			box.setPrivateBox(false);
			check(helper, box.mayOpen(mate) && openMailbox(helper, pos, mate) != null, "the public box opens for the team mate");
			box.setPrivateBox(true);
			check(helper, !box.mayOpen(mate), "a team mate may not open a private box");
			check(helper, openMailbox(helper, pos, mate) == null, "the server builds no container of a private box for a team mate");
			clickMailbox(helper, pos, mate);
			check(helper, !(mate.containerMenu instanceof net.shadowmage.ancientwarfare.core.container.ContainerBase),
					"the block click opens nothing for a team mate, open is " + mate.containerMenu.getClass().getSimpleName());
			check(helper, !box.maySwitchPrivate(mate), "a team mate may not flip the Private switch");
		}
		finally {
			board.removePlayerTeam(team);
		}
		helper.succeed();
	}

	/* a private mailbox that no player owns opens for any player */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "mailboxSides")
	public static void ownerlessPrivateMailboxOpensForAll(GameTestHelper helper) {
		if (net.shadowmage.ancientwarfare.gametest.GameTestSupport.skipMockServerPlayerTestWithEpicFight(helper, "ownerlessPrivateMailboxOpensForAll")) {
			return;
		}
		BlockPos pos = new BlockPos(1, 2, 1);
		BlockPos at = helper.absolutePos(pos);
		net.minecraft.server.level.ServerPlayer anyone = helper.makeMockServerPlayerInLevel();
		try {
			anyone.moveTo(at.getX() + 0.5, at.getY() + 1, at.getZ() + 0.5);
			check(helper, !anyone.hasPermissions(2), "the mock player is no operator");
			helper.setBlock(pos, AWAutomationBlocks.MAILBOX.get());
			TileMailbox box = helper.getBlockEntity(pos);
			box.setPrivateBox(true);
			check(helper, box.isPrivateBox() && box.getOwner() == net.shadowmage.ancientwarfare.core.owner.Owner.EMPTY, "the box is private and has no owner");
			check(helper, box.mayOpen(anyone), "any player may open a private box with no owner");
			var c = openMailbox(helper, pos, anyone);
			check(helper, c != null && c.stillValid(anyone), "the ownerless private box opens and stays valid");
		}
		finally {
			helper.getLevel().getServer().getPlayerList().remove(anyone);
		}
		helper.succeed();
	}

	/*
	 * An owner known by name only (an owner tag with a name and no id) is matched by the player's name: the player with
	 * that name opens the private box, a player with another name does not.
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "mailboxSides")
	public static void privateMailboxOwnerByNameOnly(GameTestHelper helper) {
		BlockPos pos = new BlockPos(1, 2, 1);
		net.minecraft.server.level.ServerPlayer named = namedPlayerAt(helper, pos, "GTMailByName");
		net.minecraft.server.level.ServerPlayer other = namedPlayerAt(helper, pos, "GTMailNotIt");
		helper.setBlock(pos, AWAutomationBlocks.MAILBOX.get());
		TileMailbox box = helper.getBlockEntity(pos);
		net.minecraft.nbt.CompoundTag ownerTag = new net.minecraft.nbt.CompoundTag();
		ownerTag.putString("ownerName", "GTMailByName");
		net.shadowmage.ancientwarfare.core.owner.Owner byName = net.shadowmage.ancientwarfare.core.owner.Owner.deserializeFromNBT(ownerTag);
		check(helper, byName != net.shadowmage.ancientwarfare.core.owner.Owner.EMPTY && byName.getUUID().getMostSignificantBits() == 0L
				&& byName.getUUID().getLeastSignificantBits() == 0L && "GTMailByName".equals(byName.getName()), "an owner tag with a name and no id reads as a name-only owner");
		box.setOwner(byName);
		box.setPrivateBox(true);
		check(helper, !other.hasPermissions(2) && !named.hasPermissions(2), "neither player is an operator");
		check(helper, box.mayOpen(named), "the player with the owner's name may open the box");
		var c = openMailbox(helper, pos, named);
		check(helper, c != null && c.stillValid(named), "the box opens for the player with the owner's name");
		check(helper, !box.mayOpen(other), "a player with another name may not open the box");
		check(helper, openMailbox(helper, pos, other) == null, "the server builds no container for a player with another name");
		helper.succeed();
	}

	/* a public mailbox opens for everyone, as before; so does a private box that no player owns (placed by a structure) */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "mailboxSides")
	public static void publicMailboxOpensForAll(GameTestHelper helper) {
		if (net.shadowmage.ancientwarfare.gametest.GameTestSupport.skipMockServerPlayerTestWithEpicFight(helper, "publicMailboxOpensForAll")) {
			return;
		}
		BlockPos pos = new BlockPos(1, 2, 1);
		BlockPos at = helper.absolutePos(pos);
		BlockPos unowned = new BlockPos(3, 2, 1);
		net.minecraft.server.level.ServerPlayer owner = helper.makeMockServerPlayerInLevel();
		net.minecraft.server.level.ServerPlayer other = helper.makeMockServerPlayerInLevel();
		try {
			other.moveTo(at.getX() + 0.5, at.getY() + 1, at.getZ() + 0.5);
			TileMailbox box = privateBoxOf(helper, pos, owner, false);
			check(helper, box.mayOpen(other) && box.mayOpen(owner), "a public box is open to all");
			var c = openMailbox(helper, pos, other);
			check(helper, c != null && c.stillValid(other), "a public mailbox opens for another player and stays valid");
			net.minecraft.nbt.CompoundTag add = new net.minecraft.nbt.CompoundTag();
			add.putString("addMailbox", "public-name-235");
			c.handlePacketData(add);
			MailboxData data = AWGameData.INSTANCE.getData(helper.getLevel(), MailboxData.class);
			check(helper, data.getPublicBoxNames().contains("public-name-235"), "another player adds a public name at a public box");
			data.deleteMailbox(null, "public-name-235");

			helper.setBlock(unowned, AWAutomationBlocks.MAILBOX.get());
			TileMailbox noOwner = helper.getBlockEntity(unowned);
			noOwner.setPrivateBox(true);
			check(helper, noOwner.mayOpen(other), "a private box without an owner is open to all");
		}
		finally {
			helper.getLevel().getServer().getPlayerList().remove(owner);
			helper.getLevel().getServer().getPlayerList().remove(other);
		}
		helper.succeed();
	}

	/* shift-click in the mailbox: player -> send slots, received -> player, send -> player; never into the received slots */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "mailboxSides")
	public static void mailboxShiftClickMovesItems(GameTestHelper helper) {
		if (net.shadowmage.ancientwarfare.gametest.GameTestSupport.skipMockServerPlayerTestWithEpicFight(helper, "mailboxShiftClickMovesItems")) {
			return;
		}
		BlockPos pos = new BlockPos(1, 2, 1);
		helper.setBlock(pos, AWAutomationBlocks.MAILBOX.get());
		BlockPos at = helper.absolutePos(pos);
		net.shadowmage.ancientwarfare.automation.tile.TileMailbox box = helper.getBlockEntity(pos);
		net.minecraft.server.level.ServerPlayer player = helper.makeMockServerPlayerInLevel();
		try {
			var c = (net.shadowmage.ancientwarfare.automation.container.ContainerMailbox) net.shadowmage.ancientwarfare.core.network.NetworkHandler.createContainerForTest(
					net.shadowmage.ancientwarfare.core.network.NetworkHandler.GUI_MAILBOX_INVENTORY, player, at.getX(), at.getY(), at.getZ());
			int last = c.slots.size() - 1;
			c.getSlot(last).set(new ItemStack(Items.WHEAT, 10));
			c.quickMoveStack(player, last);
			check(helper, box.sendInventory.getStackInSlot(0).is(Items.WHEAT) && box.sendInventory.getStackInSlot(0).getCount() == 10,
					"player -> send: send slot 0 holds " + box.sendInventory.getStackInSlot(0));
			for (int i = 0; i < box.receivedInventory.getSlots(); i++) {
				check(helper, box.receivedInventory.getStackInSlot(i).isEmpty(), "something went into the received slots: " + box.receivedInventory.getStackInSlot(i));
			}
			c.quickMoveStack(player, 18);
			check(helper, box.sendInventory.getStackInSlot(0).isEmpty() && player.getInventory().countItem(Items.WHEAT) == 10,
					"send -> player: send slot 0 holds " + box.sendInventory.getStackInSlot(0) + ", player has " + player.getInventory().countItem(Items.WHEAT));
			box.receivedInventory.setStackInSlot(3, new ItemStack(Items.PAPER, 4));
			c.quickMoveStack(player, 3);
			check(helper, box.receivedInventory.getStackInSlot(3).isEmpty() && player.getInventory().countItem(Items.PAPER) == 4,
					"received -> player: received slot 3 holds " + box.receivedInventory.getStackInSlot(3));
		}
		finally {
			helper.getLevel().getServer().getPlayerList().remove(player);
		}
		helper.succeed();
	}

	/*
	 * A mailbox marks its chunk changed when mail leaves its send slots, when a shift-click moves part of a stack, and when
	 * mail is delivered into its received slots: a chunk saved without the mark kept the old slots, so sent mail came back
	 * after a reload and delivered mail was lost.
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "mailboxSides", timeoutTicks = 200)
	public static void mailboxSlotChangesMarkTheChunk(GameTestHelper helper) {
		if (net.shadowmage.ancientwarfare.gametest.GameTestSupport.skipMockServerPlayerTestWithEpicFight(helper, "mailboxSlotChangesMarkTheChunk")) {
			return;
		}
		BlockPos posA = new BlockPos(1, 2, 1);
		BlockPos posB = new BlockPos(3, 2, 1);
		BlockPos posC = new BlockPos(1, 2, 3);
		helper.setBlock(posA, AWAutomationBlocks.MAILBOX.get());
		helper.setBlock(posB, AWAutomationBlocks.MAILBOX.get());
		helper.setBlock(posC, AWAutomationBlocks.MAILBOX.get());
		net.shadowmage.ancientwarfare.automation.tile.TileMailbox boxA = helper.getBlockEntity(posA);
		net.shadowmage.ancientwarfare.automation.tile.TileMailbox boxB = helper.getBlockEntity(posB);
		net.shadowmage.ancientwarfare.automation.tile.TileMailbox boxC = helper.getBlockEntity(posC);
		String nameA = "mark_a_" + helper.absolutePos(posA).asLong();
		String nameB = "mark_b_" + helper.absolutePos(posB).asLong();
		MailboxData data = AWGameData.INSTANCE.getData(helper.getLevel(), MailboxData.class);
		data.addMailbox(null, nameA);
		data.addMailbox(null, nameB);
		net.minecraft.world.level.chunk.LevelChunk chunk = helper.getLevel().getChunkAt(helper.absolutePos(posA));
		//1. sending
		boxA.setMailboxName(nameA);
		boxA.setTargetName(nameB);
		boxA.sendInventory.setStackInSlot(0, new ItemStack(Items.WHEAT, 5));
		chunk.setUnsaved(false);
		boxA.update();
		check(helper, boxA.sendInventory.getStackInSlot(0).isEmpty(), "the box did not send: " + boxA.sendInventory.getStackInSlot(0));
		check(helper, chunk.isUnsaved(), "mail left the send slots but the chunk is not marked changed");
		//2. a partial shift-click on a box with no name (it sends nothing)
		BlockPos at = helper.absolutePos(posC);
		net.minecraft.server.level.ServerPlayer player = helper.makeMockServerPlayerInLevel();
		try {
			var c = (net.shadowmage.ancientwarfare.automation.container.ContainerMailbox) net.shadowmage.ancientwarfare.core.network.NetworkHandler.createContainerForTest(
					net.shadowmage.ancientwarfare.core.network.NetworkHandler.GUI_MAILBOX_INVENTORY, player, at.getX(), at.getY(), at.getZ());
			for (int i = 0; i < 36; i++) {
				player.getInventory().setItem(i, new ItemStack(Items.STONE, 64));
			}
			player.getInventory().setItem(0, new ItemStack(Items.WHEAT, 54));
			boxC.sendInventory.setStackInSlot(0, new ItemStack(Items.WHEAT, 64));
			//C's own chunk: the test can stand across a chunk border, and A's chunk then says nothing about C
			net.minecraft.world.level.chunk.LevelChunk chunkC = helper.getLevel().getChunkAt(at);
			chunkC.setUnsaved(false);
			c.quickMoveStack(player, 18); //only 10 fit: the box keeps 54 in the same stack
			check(helper, boxC.sendInventory.getStackInSlot(0).getCount() == 54, "partial move: send slot holds " + boxC.sendInventory.getStackInSlot(0));
			check(helper, chunkC.isUnsaved(), "a partial shift-click changed the box but the chunk is not marked changed");
		}
		finally {
			helper.getLevel().getServer().getPlayerList().remove(player);
		}
		//3. the delivery into B (2 blocks: 20 ticks of travel)
		boxB.setMailboxName(nameB);
		net.minecraft.world.level.chunk.LevelChunk chunkB = helper.getLevel().getChunkAt(helper.absolutePos(posB));
		chunkB.setUnsaved(false);
		helper.onEachTick(() -> {
			if (count(boxB.receivedInventory, Items.WHEAT) == 5) {
				check(helper, chunkB.isUnsaved(), "mail delivered into the received slots but the chunk is not marked changed");
				helper.succeed();
			}
		});
	}

	/* a box whose target name was deleted holds its items; when the name is back, they go */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "mailboxSides")
	public static void mailboxHoldsItemsForDeletedTarget(GameTestHelper helper) {
		BlockPos pos = new BlockPos(1, 2, 1);
		helper.setBlock(pos, AWAutomationBlocks.MAILBOX.get());
		net.shadowmage.ancientwarfare.automation.tile.TileMailbox box = helper.getBlockEntity(pos);
		String name = "hold_a_" + helper.absolutePos(pos).asLong();
		String target = "hold_b_" + helper.absolutePos(pos).asLong();
		MailboxData data = AWGameData.INSTANCE.getData(helper.getLevel(), MailboxData.class);
		data.addMailbox(null, name);
		data.addMailbox(null, target);
		data.deleteMailbox(null, target);
		box.setMailboxName(name);
		box.setTargetName(target);
		box.sendInventory.setStackInSlot(0, new ItemStack(Items.WHEAT, 5));
		box.update();
		check(helper, box.sendInventory.getStackInSlot(0).getCount() == 5, "items went to a deleted name: " + box.sendInventory.getStackInSlot(0));
		check(helper, !data.getPublicBoxNames().contains(target), "sending made the deleted name again");
		data.addMailbox(null, target);
		box.update();
		check(helper, box.sendInventory.getStackInSlot(0).isEmpty(), "the name is back but the items stayed: " + box.sendInventory.getStackInSlot(0));
		helper.succeed();
	}

	//********************************* SLOT CHANGES MARK THE CHUNK *********************************//
	/*
	 * In 1.21 a chunk is written only after something marks it changed. A slot change that marks nothing (a hopper taking
	 * output, a courier bringing seeds, a shift-click merging into a stack) was lost or doubled when the chunk was saved
	 * later with the old slots while the other side kept the new ones. Each test: the chunk marked saved, one move, the
	 * chunk must be unsaved again.
	 */
	private static net.minecraft.world.level.chunk.LevelChunk savedChunk(GameTestHelper helper, BlockPos pos) {
		net.minecraft.world.level.chunk.LevelChunk chunk = helper.getLevel().getChunkAt(helper.absolutePos(pos));
		chunk.setUnsaved(false);
		return chunk;
	}

	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "slotMarks")
	public static void worksiteOutputTakenMarksTheChunk(GameTestHelper helper) {
		BlockPos pos = new BlockPos(1, 2, 1);
		helper.setBlock(pos, AWAutomationBlocks.CROP_FARM.get());
		net.shadowmage.ancientwarfare.automation.tile.worksite.TileWorksiteBoundedInventory site = helper.getBlockEntity(pos);
		site.mainInventory.setStackInSlot(0, new ItemStack(Items.WHEAT, 20));
		net.minecraft.world.level.chunk.LevelChunk chunk = savedChunk(helper, pos);
		ItemStack taken = site.mainInventory.extractItem(0, 20, false); //as a hopper or courier takes output
		check(helper, taken.getCount() == 20, "took " + taken);
		check(helper, chunk.isUnsaved(), "output taken from an idle worksite did not mark the chunk changed");
		helper.succeed();
	}

	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "slotMarks")
	public static void farmSeedsDeliveredMarkTheChunk(GameTestHelper helper) {
		BlockPos pos = new BlockPos(1, 2, 1);
		helper.setBlock(pos, AWAutomationBlocks.CROP_FARM.get());
		net.shadowmage.ancientwarfare.automation.tile.worksite.TileWorksiteFarm farm = helper.getBlockEntity(pos);
		net.minecraft.world.level.chunk.LevelChunk chunk = savedChunk(helper, pos);
		ItemStack left = farm.plantableInventory.insertItem(0, new ItemStack(Items.WHEAT_SEEDS, 16), false);
		check(helper, left.isEmpty(), "the farm did not take seeds: " + left);
		check(helper, chunk.isUnsaved(), "seeds put into the farm did not mark the chunk changed");
		chunk.setUnsaved(false);
		farm.miscInventory.insertItem(0, new ItemStack(Items.BONE_MEAL, 8), false);
		check(helper, chunk.isUnsaved(), "bone meal put into the farm did not mark the chunk changed");
		helper.succeed();
	}

	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "slotMarks")
	public static void stirlingFuelMarksTheChunk(GameTestHelper helper) {
		BlockPos pos = new BlockPos(1, 2, 1);
		helper.setBlock(pos, AWAutomationBlocks.STIRLING_GENERATOR.get());
		net.shadowmage.ancientwarfare.automation.tile.torque.TileStirlingGenerator generator = helper.getBlockEntity(pos);
		net.minecraft.world.level.chunk.LevelChunk chunk = savedChunk(helper, pos);
		ItemStack left = generator.getItemHandler(null).insertItem(0, new ItemStack(Items.COAL, 4), false); //a hopper's fuel
		check(helper, left.isEmpty(), "the generator did not take coal: " + left);
		check(helper, chunk.isUnsaved(), "fuel put into the generator did not mark the chunk changed");
		helper.succeed();
	}

	/* a shift-click that merges into a stack already in a tile slot grows it in place: the screen marks the tile */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "slotMarks")
	public static void shiftClickMergeMarksTheChunk(GameTestHelper helper) {
		if (net.shadowmage.ancientwarfare.gametest.GameTestSupport.skipMockServerPlayerTestWithEpicFight(helper, "shiftClickMergeMarksTheChunk")) {
			return;
		}
		BlockPos pos = new BlockPos(1, 2, 1);
		helper.setBlock(pos, AWAutomationBlocks.STIRLING_GENERATOR.get());
		BlockPos at = helper.absolutePos(pos);
		net.shadowmage.ancientwarfare.automation.tile.torque.TileStirlingGenerator generator = helper.getBlockEntity(pos);
		generator.getItemHandler(null).insertItem(0, new ItemStack(Items.COAL, 10), false);
		net.minecraft.server.level.ServerPlayer player = helper.makeMockServerPlayerInLevel();
		try {
			net.shadowmage.ancientwarfare.core.container.ContainerBase c = net.shadowmage.ancientwarfare.core.network.NetworkHandler.createContainerForTest(
					net.shadowmage.ancientwarfare.core.network.NetworkHandler.GUI_STIRLING_GENERATOR, player, at.getX(), at.getY(), at.getZ());
			player.getInventory().setItem(0, new ItemStack(Items.COAL, 5));
			int hotbar0 = -1;
			for (int i = 0; i < c.slots.size(); i++) {
				if (c.getSlot(i).container == player.getInventory() && c.getSlot(i).getContainerSlot() == 0) {
					hotbar0 = i;
				}
			}
			net.minecraft.world.level.chunk.LevelChunk chunk = savedChunk(helper, pos);
			c.clicked(hotbar0, 0, net.minecraft.world.inventory.ClickType.QUICK_MOVE, player);
			ItemStack fuel = generator.getItemHandler(null).getStackInSlot(0);
			check(helper, fuel.is(Items.COAL) && fuel.getCount() == 15, "the shift-click did not merge into the fuel slot: " + fuel);
			check(helper, chunk.isUnsaved(), "a shift-click merged coal into the fuel slot but the chunk is not marked changed");
		}
		finally {
			helper.getLevel().getServer().getPlayerList().remove(player);
		}
		helper.succeed();
	}

	//************************************** COMMANDS FILE ***************************************//

	/*
	 * Runs the development checkout's automation command list (setblock of every automation block and variant, data
	 * get, destroy) through the command dispatcher; a command that fails or throws fails the test. (The dev server
	 * started by Gradle does not read console input, so the list cannot be fed through its console.)
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 400)
	public static void commandsFile(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		Path file = Paths.get("..", "testing", "automation.commands");
		if (!Files.exists(file)) {
			AncientWarfare.LOG.warn("testing/automation.commands not found from {}, commandsFile test skipped", Paths.get("").toAbsolutePath());
			helper.succeed();
			return;
		}
		List<String> lines;
		try {
			lines = Files.readAllLines(file);
		}
		catch (Exception e) {
			helper.fail("cannot read " + file + ": " + e);
			return;
		}
		List<String> failed = new ArrayList<>();
		List<String> first = new ArrayList<>();
		List<String> second = new ArrayList<>();
		boolean afterSleep = false;
		for (String line : lines) {
			if (line.startsWith("#sleep")) {
				afterSleep = true;
			} else if (!line.isEmpty() && !line.startsWith("#") && !line.startsWith("give ")) {
				(afterSleep ? second : first).add(line);
			}
		}
		run(level, first, failed);
		helper.runAfterDelay(40, () -> {
			run(level, second, failed);
			check(helper, failed.isEmpty(), failed.size() + " commands failed: " + failed);
			AncientWarfare.LOG.info("automation commands file: {} commands ran", first.size() + second.size());
			helper.succeed();
		});
	}

	private static void run(ServerLevel level, List<String> commands, List<String> failed) {
		for (String command : commands) {
			boolean[] ok = new boolean[1];
			CommandSourceStack source = level.getServer().createCommandSourceStack().withSuppressedOutput().withCallback((success, result) -> ok[0] = success);
			try {
				level.getServer().getCommands().performPrefixedCommand(source, command);
			}
			catch (Exception e) {
				failed.add(command + " -> " + e);
				continue;
			}
			if (!ok[0]) {
				failed.add(command);
			}
		}
	}

	/*
	 * a ticket holds at most 25 forced chunks and drops the oldest beyond that (Forge 1.12
	 * maximumChunksPerTicket; NeoForge has no limit), and work bounds sent by a client are refused when they are
	 * wider than the worksite allows or far away from it.
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 100)
	public static void chunkTicketIsCappedAndBoundsAreChecked(GameTestHelper helper) {
		BlockPos owner = helper.absolutePos(new BlockPos(1, 2, 1));
		net.shadowmage.ancientwarfare.automation.chunkloader.AWChunkLoader.Ticket ticket = net.shadowmage.ancientwarfare.automation.chunkloader.AWChunkLoader.requestTicket(helper.getLevel(), owner);
		net.minecraft.world.level.ChunkPos base = new net.minecraft.world.level.ChunkPos(owner);
		try {
			for (int i = 0; i < 40; i++) {
				net.shadowmage.ancientwarfare.automation.chunkloader.AWChunkLoader.forceChunk(ticket, new net.minecraft.world.level.ChunkPos(base.x + i, base.z));
			}
			check(helper, ticket.getChunkList().size() == 25, "the ticket holds " + ticket.getChunkList().size() + " chunks");
			check(helper, !ticket.getChunkList().contains(base) && ticket.getChunkList().contains(new net.minecraft.world.level.ChunkPos(base.x + 39, base.z)), "the oldest chunks were not the ones dropped");
			check(helper, !forcedFor(helper, owner).contains(base.toLong()), "a dropped chunk is still forced");
			check(helper, forcedFor(helper, owner).contains(net.minecraft.world.level.ChunkPos.asLong(base.x + 39, base.z)) && forcedFor(helper, owner).contains(net.minecraft.world.level.ChunkPos.asLong(base.x + 15, base.z)), "the 25 newest chunks are not forced");
			check(helper, !forcedFor(helper, owner).contains(net.minecraft.world.level.ChunkPos.asLong(base.x + 14, base.z)), "chunk 15 of 40 is still forced");
		}
		finally {
			net.shadowmage.ancientwarfare.automation.chunkloader.AWChunkLoader.releaseTicket(ticket);
		}
		check(helper, !forcedFor(helper, owner).contains(net.minecraft.world.level.ChunkPos.asLong(base.x + 39, base.z)), "the released ticket still forces chunks");
		BlockPos site = new BlockPos(100, 64, 100);
		check(helper, net.shadowmage.ancientwarfare.automation.container.ContainerWorksiteBoundsAdjust.acceptsBounds(16, site, new BlockPos(101, 64, 101), new BlockPos(116, 64, 116)), "bounds of the allowed size next to the worksite are refused");
		check(helper, net.shadowmage.ancientwarfare.automation.container.ContainerWorksiteBoundsAdjust.acceptsBounds(64, site, new BlockPos(101, -60, 101), new BlockPos(164, 64, 164)), "quarry bounds down to the bottom of the world are refused");
		check(helper, !net.shadowmage.ancientwarfare.automation.container.ContainerWorksiteBoundsAdjust.acceptsBounds(16, site, new BlockPos(0, 64, 0), new BlockPos(2000, 64, 2000)), "bounds of 2000 x 2000 blocks are accepted");
		check(helper, !net.shadowmage.ancientwarfare.automation.container.ContainerWorksiteBoundsAdjust.acceptsBounds(16, site, new BlockPos(29999000, 64, 100), new BlockPos(29999010, 64, 110)), "bounds far away from the worksite are accepted");
		helper.succeed();
	}

	/*
	 * A warehouse storage block with items survives the unloading of its chunk (1.21 calls setRemoved for
	 * every block entity of an unloading chunk; the storage tile then left its controller as if it had been broken and
	 * a NullPointerException in ItemQuantityMap.removeAll kept the chunk from being saved). The unload is replayed the
	 * way LevelChunk does it - save, onChunkUnloaded, setRemoved - for the storage block alone, for the controller
	 * alone and for both; the reload is a new block entity from the saved data, which is also what a server restart
	 * does. Nothing may throw, the contents stay, and the storage block is attached to its controller again.
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 600)
	public static void warehouseStorageSurvivesChunkUnload(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		TileWarehouse[] warehouse = {warehouse(helper)};
		BlockPos controlPos = helper.absolutePos(new BlockPos(1, 2, 1));
		BlockPos storagePos = helper.absolutePos(new BlockPos(3, 2, 3));
		IItemHandler inventory = level.getCapability(Capabilities.ItemHandler.BLOCK, helper.absolutePos(new BlockPos(4, 2, 3)), Direction.UP);
		inventory.insertItem(0, new ItemStack(Items.COBBLESTONE, 64), false);
		inventory.insertItem(1, new ItemStack(Items.IRON_INGOT, 10), false);
		work(helper, warehouse[0]);
		//0: wait for the items; 1..3: unload variants, each followed by a reload and a check
		int[] step = {0, 0};
		//an item map without the entries being removed (the state that threw)
		net.shadowmage.ancientwarfare.core.inventory.ItemQuantityMap empty = new net.shadowmage.ancientwarfare.core.inventory.ItemQuantityMap();
		net.shadowmage.ancientwarfare.core.inventory.ItemQuantityMap some = new net.shadowmage.ancientwarfare.core.inventory.ItemQuantityMap();
		some.addCount(new ItemStack(Items.COBBLESTONE), 5);
		empty.removeAll(some);
		helper.onEachTick(() -> {
			step[1]++;
			TileWarehouse control = (TileWarehouse) level.getBlockEntity(controlPos);
			boolean stocked = control != null && control.getCountOf(new ItemStack(Items.COBBLESTONE)) == 64 && control.getCountOf(new ItemStack(Items.IRON_INGOT)) == 10;
			net.minecraft.world.level.block.entity.BlockEntity storage = level.getBlockEntity(storagePos);
			boolean attached = storage instanceof net.shadowmage.ancientwarfare.automation.tile.warehouse2.TileControlled c && c.getController().orElse(null) == control;
			if (step[0] > 3) {
				return;
			}
			if (!(stocked && attached && control.getMaxStorage() > 0)) {
				if (step[1] > 150) {
					helper.fail("step " + step[0] + ": the warehouse does not hold 64 cobblestone and 10 iron in an attached storage block after " + (step[0] == 0 ? "storing" : "the reload")
							+ " (cobblestone " + (control == null ? "no controller" : control.getCountOf(new ItemStack(Items.COBBLESTONE))) + ", attached " + attached + ")");
				}
				return;
			}
			step[0]++;
			step[1] = 0;
			if (step[0] > 3) {
				helper.succeed();
				return;
			}
			boolean unloadStorage = step[0] == 1 || step[0] == 3;
			boolean unloadControl = step[0] == 2 || step[0] == 3;
			List<BlockPos> unload = new ArrayList<>();
			//the controller first in the "both" case: the storage tile then holds a controller that is already gone
			if (unloadControl) {
				unload.add(controlPos);
			}
			if (unloadStorage) {
				unload.add(storagePos);
			}
			List<net.minecraft.nbt.CompoundTag> saved = new ArrayList<>();
			for (BlockPos pos : unload) {
				saved.add(level.getBlockEntity(pos).saveWithFullMetadata(level.registryAccess()));
			}
			for (BlockPos pos : unload) {
				net.minecraft.world.level.block.entity.BlockEntity tile = level.getBlockEntity(pos);
				tile.onChunkUnloaded();
				tile.setRemoved();
			}
			if (unloadStorage && !unloadControl) {
				check(helper, control.getCountOf(new ItemStack(Items.COBBLESTONE)) == 0, "a controller still counts the items of a storage block whose chunk is unloaded");
			}
			for (int i = 0; i < unload.size(); i++) {
				BlockPos pos = unload.get(i);
				net.minecraft.world.level.block.entity.BlockEntity fresh = net.minecraft.world.level.block.entity.BlockEntity.loadStatic(pos, level.getBlockState(pos), saved.get(i), level.registryAccess());
				check(helper, fresh != null, "the saved block entity at " + pos + " does not load");
				//what a chunk does with the block entities it loads: add and start ticking
				level.getChunkAt(pos).addAndRegisterBlockEntity(fresh);
			}
		});
	}

	/*
	 * Crops, seeds and saplings of other mods: 1.12 recognised them through IPlantable, which 1.21 does not have; the
	 * port recognises the vanilla classes and the tags other mods put their crops in. Every block in minecraft:crops
	 * and minecraft:saplings is farmable / plantable, every block item in c:seeds, minecraft:villager_plantable_seeds
	 * and minecraft:saplings can be planted, and the tree farm takes every sapling item. (Vanilla's tagged blocks also
	 * extend the vanilla classes, so this test cannot fail on the old code; it guards that tagged content of other
	 * mods is accepted.)
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 20)
	public static void taggedCropsSeedsAndSaplingsAreAccepted(GameTestHelper helper) {
		List<String> problems = new ArrayList<>();
		for (net.minecraft.core.Holder<net.minecraft.world.level.block.Block> b : net.minecraft.core.registries.BuiltInRegistries.BLOCK.getTagOrEmpty(net.minecraft.tags.BlockTags.CROPS)) {
			if (!net.shadowmage.ancientwarfare.automation.tile.worksite.TileWorksiteFarm.isPlantableBlock(b.value())) {
				problems.add("crop block " + b.getRegisteredName());
			}
		}
		for (net.minecraft.core.Holder<net.minecraft.world.level.block.Block> b : net.minecraft.core.registries.BuiltInRegistries.BLOCK.getTagOrEmpty(net.minecraft.tags.BlockTags.SAPLINGS)) {
			if (!net.shadowmage.ancientwarfare.automation.tile.worksite.TileWorksiteFarm.isPlantableBlock(b.value())) {
				problems.add("sapling block " + b.getRegisteredName());
			}
		}
		for (net.minecraft.tags.TagKey<net.minecraft.world.item.Item> tag : List.of(net.neoforged.neoforge.common.Tags.Items.SEEDS, net.minecraft.tags.ItemTags.VILLAGER_PLANTABLE_SEEDS, net.minecraft.tags.ItemTags.SAPLINGS)) {
			for (net.minecraft.core.Holder<net.minecraft.world.item.Item> i : net.minecraft.core.registries.BuiltInRegistries.ITEM.getTagOrEmpty(tag)) {
				ItemStack stack = new ItemStack(i.value());
				if (stack.getItem() instanceof net.minecraft.world.item.BlockItem && !net.shadowmage.ancientwarfare.automation.tile.worksite.TileWorksiteFarm.isPlantableItem(stack)) {
					problems.add("seed item " + i.getRegisteredName() + " (" + tag.location() + ")");
				}
			}
		}
		for (net.minecraft.core.Holder<net.minecraft.world.item.Item> i : net.minecraft.core.registries.BuiltInRegistries.ITEM.getTagOrEmpty(net.minecraft.tags.ItemTags.SAPLINGS)) {
			if (!net.shadowmage.ancientwarfare.automation.registry.TreeFarmRegistry.getSapling(new ItemStack(i.value())).isPresent()) {
				problems.add("sapling item for the tree farm " + i.getRegisteredName());
			}
		}
		check(helper, problems.isEmpty(), "not accepted: " + problems);
		helper.succeed();
	}

	/* every chunk NeoForge keeps forced for block owners in the test level (the mod's chunk tickets) */
	private static it.unimi.dsi.fastutil.longs.LongSet forcedFor(GameTestHelper helper, BlockPos owner) {
		net.minecraft.world.level.ForcedChunksSavedData data = helper.getLevel().getDataStorage().computeIfAbsent(net.minecraft.world.level.ForcedChunksSavedData.factory(), "chunks");
		it.unimi.dsi.fastutil.longs.LongSet all = new it.unimi.dsi.fastutil.longs.LongOpenHashSet();
		data.getBlockForcedChunks().getTickingChunks().values().forEach(all::addAll);
		return all;
	}


	/*
	 * Big modpack audit: what a pipe or a polling reader of another mod (AE2 storage bus, Mekanism transporter) does with
	 * an exposed item handler. Simulated calls change nothing, a call never moves more than asked, the slot count is
	 * stable, the returned stacks are not the stored instance.
	 */
	private static void checkHandlerContract(GameTestHelper helper, IItemHandler handler, int slot, ItemStack sample, String name) {
		int slots = handler.getSlots();
		check(helper, slots > slot, name + ": slot count " + slots);
		check(helper, handler.getSlotLimit(slot) > 0, name + ": slot limit " + handler.getSlotLimit(slot));
		check(helper, handler.getStackInSlot(slot).isEmpty(), name + ": the slot starts empty");
		ItemStack offered = sample.copyWithCount(20);
		ItemStack remainder = handler.insertItem(slot, offered, true);
		check(helper, offered.getCount() == 20, name + ": a simulated insert must not change the offered stack");
		check(helper, handler.getStackInSlot(slot).isEmpty(), name + ": a simulated insert must not change the slot");
		check(helper, remainder.isEmpty(), name + ": the simulated insert accepts the stack");
		check(helper, handler.isItemValid(slot, sample), name + ": isItemValid agrees with the insert");
		remainder = handler.insertItem(slot, offered, false);
		check(helper, remainder.isEmpty() && offered.getCount() == 20, name + ": the insert takes all 20 and leaves the offered stack alone");
		check(helper, handler.getStackInSlot(slot).getCount() == 20, name + ": the slot holds the 20 items");
		ItemStack simulated = handler.extractItem(slot, 5, true);
		check(helper, simulated.getCount() == 5 && handler.getStackInSlot(slot).getCount() == 20, name + ": a simulated extract returns 5 and changes nothing");
		check(helper, handler.extractItem(slot, 0, false).isEmpty() && handler.getStackInSlot(slot).getCount() == 20, name + ": extracting 0 returns nothing");
		ItemStack extracted = handler.extractItem(slot, 5, false);
		check(helper, extracted.getCount() == 5 && ItemStack.isSameItemSameComponents(extracted, sample), name + ": the extract returns the 5 items asked for");
		extracted.setCount(1);
		check(helper, handler.getStackInSlot(slot).getCount() == 15, name + ": the returned stack is not the stored one");
		check(helper, handler.extractItem(slot, 64, false).getCount() == 15 && handler.getStackInSlot(slot).isEmpty(), name + ": an extract of more than is there returns the rest");
		check(helper, handler.getSlots() == slots, name + ": the slot count is stable");
	}

	/*
	 * the way AE2's storage bus reads an inventory (ExternalStorageFacade.getAvailableStacks behind a BlockCapabilityCache,
	 * with its "extractable only" filter): every non empty slot counts when one item can be extracted in simulation
	 */
	private static java.util.Map<Item, Integer> pollLikeStorageBus(GameTestHelper helper, BlockPos pos, Direction side, String name) {
		net.neoforged.neoforge.capabilities.BlockCapabilityCache<IItemHandler, Direction> cache = net.neoforged.neoforge.capabilities.BlockCapabilityCache.create(
				Capabilities.ItemHandler.BLOCK, helper.getLevel(), helper.absolutePos(pos), side);
		IItemHandler handler = cache.getCapability();
		check(helper, handler != null, name + ": no item handler on side " + side);
		java.util.Map<Item, Integer> seen = new java.util.HashMap<>();
		for (int i = 0; i < handler.getSlots(); i++) {
			ItemStack stack = handler.getStackInSlot(i);
			if (stack.isEmpty()) {
				continue;
			}
			check(helper, !handler.extractItem(i, 1, true).isEmpty(), name + ": slot " + i + " shows " + stack + " but nothing can be extracted");
			seen.merge(stack.getItem(), stack.getCount(), Integer::sum);
		}
		return seen;
	}

	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE)
	public static void warehouseInterfaceIsReadableByPollingReaders(GameTestHelper helper) {
		BlockPos pos = new BlockPos(2, 2, 2);
		helper.setBlock(pos, AWAutomationBlocks.WAREHOUSE_INTERFACE.get());
		TileWarehouseInterface iface = helper.getBlockEntity(pos);
		checkHandlerContract(helper, helper.getLevel().getCapability(Capabilities.ItemHandler.BLOCK, helper.absolutePos(pos), Direction.NORTH), 4, new ItemStack(Items.COBBLESTONE), "warehouse interface");
		//what the warehouse puts into the buffer for a filter
		InventoryTools.insertItem(iface.getItemHandler(null), new ItemStack(Items.COBBLESTONE, 20));
		InventoryTools.insertItem(iface.getItemHandler(null), new ItemStack(Items.IRON_INGOT, 5));
		for (Direction side : Direction.values()) {
			java.util.Map<Item, Integer> seen = pollLikeStorageBus(helper, pos, side, "warehouse interface");
			check(helper, seen.getOrDefault(Items.COBBLESTONE, 0) == 20 && seen.getOrDefault(Items.IRON_INGOT, 0) == 5 && seen.size() == 2,
					"a reader on side " + side + " sees the buffer of the interface: " + seen);
		}
		check(helper, helper.getLevel().getCapability(Capabilities.ItemHandler.BLOCK, helper.absolutePos(pos), null) == iface.getItemHandler(null), "the interface answers without a side too (1.12: any facing)");
		helper.succeed();
	}

	/*
	 * 1.12 TileWorksiteBoundedInventory.getCapability: the face decides the inventory through the "Sides" mapping, a
	 * face mapped to nothing has no handler. A reader that cached the answer (BlockCapabilityCache) must see a changed
	 * mapping.
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE)
	public static void worksiteFacesFollowTheSideMapping(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		BlockPos quarryPos = new BlockPos(2, 2, 2);
		helper.setBlock(quarryPos, AWAutomationBlocks.QUARRY.get());
		WorkSiteQuarry quarry = helper.getBlockEntity(quarryPos);
		for (Direction side : Direction.values()) {
			IItemHandler handler = level.getCapability(Capabilities.ItemHandler.BLOCK, helper.absolutePos(quarryPos), side);
			check(helper, side == Direction.DOWN ? handler == quarry.mainInventory : handler == null, "quarry, default mapping: only the bottom face gives the main inventory, " + side + " gave " + handler);
		}
		check(helper, level.getCapability(Capabilities.ItemHandler.BLOCK, helper.absolutePos(quarryPos), null) == null, "quarry: no handler without a face (1.12 the same)");
		checkHandlerContract(helper, level.getCapability(Capabilities.ItemHandler.BLOCK, helper.absolutePos(quarryPos), Direction.DOWN), 0, new ItemStack(Items.COBBLESTONE), "quarry main inventory");
		net.neoforged.neoforge.capabilities.BlockCapabilityCache<IItemHandler, Direction> top = net.neoforged.neoforge.capabilities.BlockCapabilityCache.create(
				Capabilities.ItemHandler.BLOCK, level, helper.absolutePos(quarryPos), Direction.UP);
		check(helper, top.getCapability() == null, "quarry: nothing on the top face by default");
		quarry.setInventorySideMappings(net.shadowmage.ancientwarfare.core.block.BlockRotationHandler.RelativeSide.TOP, net.shadowmage.ancientwarfare.core.block.BlockRotationHandler.RelativeSide.TOP);
		check(helper, top.getCapability() == quarry.mainInventory, "quarry: a cached reader sees the main inventory on the top face after the mapping changed");

		BlockPos farmPos = new BlockPos(6, 2, 6);
		helper.setBlock(farmPos, AWAutomationBlocks.CROP_FARM.get());
		WorkSiteCropFarm farm = helper.getBlockEntity(farmPos);
		Direction front = net.shadowmage.ancientwarfare.core.block.BlockRotationHandler.RelativeSide.getMCSideToAccess(
				net.shadowmage.ancientwarfare.core.block.BlockRotationHandler.RotationType.FOUR_WAY, farm.getPrimaryFacing(), net.shadowmage.ancientwarfare.core.block.BlockRotationHandler.RelativeSide.FRONT);
		check(helper, front != null && front.getAxis().isHorizontal(), "crop farm: the front is a horizontal face: " + front);
		for (Direction side : Direction.values()) {
			IItemHandler handler = level.getCapability(Capabilities.ItemHandler.BLOCK, helper.absolutePos(farmPos), side);
			IItemHandler expected = side == Direction.DOWN ? farm.mainInventory : side == Direction.UP ? farm.miscInventory : side == front ? farm.plantableInventory : null;
			check(helper, handler == expected, "crop farm, default mapping (bottom = main, top = bonemeal, front = seeds): face " + side + " gave " + handler);
		}
		checkHandlerContract(helper, farm.mainInventory, 0, new ItemStack(Items.WHEAT), "crop farm main inventory");
		helper.succeed();
	}

	/*
	 * A deluxe chunk loader forces only chunks within 2 of its own (its screen's 5 x 5), whoever asks; a forged far chunk
	 * is refused, and one saved by an older build is dropped when the loader loads.
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "chunkLoaderReach")
	public static void chunkLoaderDeluxeOnlyNearChunks(GameTestHelper helper) {
		if (net.shadowmage.ancientwarfare.gametest.GameTestSupport.skipMockServerPlayerTestWithEpicFight(helper, "chunkLoaderDeluxeOnlyNearChunks")) {
			return;
		}
		BlockPos pos = new BlockPos(2, 2, 2);
		helper.setBlock(pos, AWAutomationBlocks.CHUNK_LOADER_DELUXE.get());
		net.shadowmage.ancientwarfare.automation.tile.TileChunkLoaderDeluxe loader = helper.getBlockEntity(pos);
		net.minecraft.server.level.ServerPlayer player = helper.makeMockServerPlayerInLevel();
		BlockPos abs = helper.absolutePos(pos);
		player.setPos(abs.getX() + 1, abs.getY(), abs.getZ());
		net.minecraft.world.level.ChunkPos own = new net.minecraft.world.level.ChunkPos(abs);
		net.minecraft.world.level.ChunkPos near = new net.minecraft.world.level.ChunkPos(own.x + 2, own.z - 2);
		net.minecraft.world.level.ChunkPos far = new net.minecraft.world.level.ChunkPos(own.x + 40, own.z);
		try {
			net.shadowmage.ancientwarfare.core.container.ContainerBase container = net.shadowmage.ancientwarfare.core.network.NetworkHandler
					.createContainerForTest(net.shadowmage.ancientwarfare.core.network.NetworkHandler.GUI_CHUNK_LOADER_DELUXE, player, abs.getX(), abs.getY(), abs.getZ());
			for (net.minecraft.world.level.ChunkPos chunk : new net.minecraft.world.level.ChunkPos[]{near, far}) {
				net.minecraft.nbt.CompoundTag tag = new net.minecraft.nbt.CompoundTag();
				tag.putBoolean("forced", true);
				tag.putInt("x", chunk.x);
				tag.putInt("z", chunk.z);
				container.handlePacketData(tag);
			}
			check(helper, loader.getForcedChunks().contains(near), "a chunk the screen offers was not forced");
			check(helper, !loader.getForcedChunks().contains(far), "a chunk 40 chunks away was forced");
			//a far entry saved by an older build is dropped on load
			net.minecraft.nbt.CompoundTag saved = new net.minecraft.nbt.CompoundTag();
			loader.writeToNBT(saved);
			net.minecraft.nbt.CompoundTag farTag = new net.minecraft.nbt.CompoundTag();
			farTag.putInt("x", far.x);
			farTag.putInt("z", far.z);
			saved.getList("chunkList", net.minecraft.nbt.Tag.TAG_COMPOUND).add(farTag);
			loader.readFromNBT(saved);
			check(helper, loader.getForcedChunks().contains(near) && !loader.getForcedChunks().contains(far), "a saved far chunk survived loading: " + loader.getForcedChunks());
			net.minecraft.nbt.CompoundTag off = new net.minecraft.nbt.CompoundTag();
			off.putBoolean("forced", true);
			off.putInt("x", near.x);
			off.putInt("z", near.z);
			container.handlePacketData(off);
			container.removed(player);
			//after a restart the ticket comes back with what was forced before: a chunk a forged client forced before
			//the range check is let go when the loader takes the ticket; its own chunk stays forced
			net.shadowmage.ancientwarfare.automation.chunkloader.AWChunkLoader.Ticket reloaded = net.shadowmage.ancientwarfare.automation.chunkloader.AWChunkLoader.requestTicket(helper.getLevel(), abs);
			net.shadowmage.ancientwarfare.automation.chunkloader.AWChunkLoader.forceChunk(reloaded, far);
			loader.setTicket(reloaded);
			check(helper, !reloaded.getChunkList().contains(far), "a chunk forced out of reach before the fix stayed forced after a reload: " + reloaded.getChunkList());
			check(helper, reloaded.getChunkList().contains(own), "the loader's own chunk is not forced after a reload");
			loader.releaseTicket();
			helper.setBlock(pos, net.minecraft.world.level.block.Blocks.AIR);
			helper.succeed();
		}
		finally {
			helper.getLevel().getServer().getPlayerList().remove(player);
		}
	}

	//************************************** WORKER NEEDS A TOOL ***************************************//

	/* a player of its own (mock players share one name, so an owner looked up by name can be another test's) */
	private static net.minecraft.server.level.ServerPlayer toolTestOwner(GameTestHelper helper) {
		return net.neoforged.neoforge.common.util.FakePlayerFactory.get(helper.getLevel(), new com.mojang.authlib.GameProfile(java.util.UUID.nameUUIDFromBytes("aw_tool_owner".getBytes()), "aw_tool_owner"));
	}

	private static net.shadowmage.ancientwarfare.npc.entity.NpcWorker toolTestWorker(GameTestHelper helper, int x, int z, net.shadowmage.ancientwarfare.core.owner.Owner owner) {
		net.shadowmage.ancientwarfare.npc.entity.NpcBase npc = net.shadowmage.ancientwarfare.npc.init.AWNPCEntities.createNpc(helper.getLevel(), "worker", "", "");
		BlockPos at = helper.absolutePos(new BlockPos(x, 2, z));
		npc.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
		npc.setNoAi(true);
		npc.setOwner(owner);
		npc.setFoodRemaining(6000);
		helper.getLevel().addFreshEntity(npc);
		return (net.shadowmage.ancientwarfare.npc.entity.NpcWorker) npc;
	}

	private static WorkSiteCropFarm toolTestCropFarm(GameTestHelper helper, net.minecraft.server.level.ServerPlayer owner) {
		fill(helper, 3, 1, 3, 5, 1, 5, Blocks.FARMLAND);
		helper.setBlock(4, 5, 4, Blocks.GLOWSTONE);
		BlockPos pos = new BlockPos(1, 2, 1);
		helper.setBlock(pos, AWAutomationBlocks.CROP_FARM.get());
		WorkSiteCropFarm farm = helper.getBlockEntity(pos);
		farm.setOwner(owner);
		farm.setBounds(helper.absolutePos(new BlockPos(3, 2, 3)), helper.absolutePos(new BlockPos(5, 2, 5)));
		farm.plantableInventory.setStackInSlot(0, new ItemStack(Items.WHEAT_SEEDS, 16));
		return farm;
	}

	/*
	 * A crop farm whose assigned worker holds no hoe (a crafted worker starts with empty hands) says "tool needed: hoe"
	 * instead of "waiting for a worker"; with a hoe in that worker's hand and energy it works.
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 600, batch = "workerNeedsTool")
	public static void worksiteSaysToolNeeded(GameTestHelper helper) {
		net.minecraft.server.level.ServerPlayer player = toolTestOwner(helper);
		WorkSiteCropFarm farm = toolTestCropFarm(helper, player);
		net.shadowmage.ancientwarfare.npc.entity.NpcWorker worker = toolTestWorker(helper, 7, 1, new net.shadowmage.ancientwarfare.core.owner.Owner(player));
		worker.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND, new ItemStack(Items.WOODEN_HOE));
		BlockPos farmPos = helper.absolutePos(new BlockPos(1, 2, 1));
		check(helper, worker.assignWorksite(farmPos, farm).ordinal() <= 1, "the farmer was not assigned");
		worker.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND, ItemStack.EMPTY); //its hoe taken away again
		boolean[] energy = {false};
		helper.onEachTick(() -> {
			if (energy[0]) {
				farm.addEnergyFromPlayer(null);
			}
		});
		helper.startSequence()
				.thenWaitUntil(() -> check(helper, farm.getStatus() == net.shadowmage.ancientwarfare.automation.tile.worksite.WorksiteStatus.NO_TOOL, "an assigned worker without a hoe: status tool needed, got " + farm.getStatus()))
				.thenExecute(() -> {
					worker.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND, new ItemStack(Items.WOODEN_HOE));
					energy[0] = true;
				})
				.thenWaitUntil(() -> check(helper, farm.getStatus() == net.shadowmage.ancientwarfare.automation.tile.worksite.WorksiteStatus.WORKING, "with a hoe in hand and energy: working, got " + farm.getStatus()))
				.thenExecute(worker::discard)
				.thenSucceed();
	}

	/*
	 * The status decision: a farmer (hoe) near a tree farm makes it say a tool is needed, and the word is the tree farm's
	 * (axe); no worker near, or only another player's worker, is "waiting for a worker" as before.
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "workerNeedsTool2")
	public static void worksiteToolNeededOnlyForItsWorkers(GameTestHelper helper) {
		net.minecraft.server.level.ServerPlayer player = toolTestOwner(helper);
		java.util.List<net.shadowmage.ancientwarfare.npc.entity.NpcWorker> workers = new java.util.ArrayList<>();
		try {
			//no worker near: waiting for a worker
			WorkSiteCropFarm crop = toolTestCropFarm(helper, player);
			check(helper, crop.noPowerStatus() == net.shadowmage.ancientwarfare.automation.tile.worksite.WorksiteStatus.NO_POWER, "no worker near: not waiting for a worker, got " + crop.noPowerStatus());
			helper.setBlock(new BlockPos(1, 2, 1), Blocks.AIR);
			//only another player's empty-handed worker near: not a candidate
			WorkSiteCropFarm crop2 = toolTestCropFarm(helper, player);
			workers.add(toolTestWorker(helper, 7, 1, new net.shadowmage.ancientwarfare.core.owner.Owner(net.neoforged.neoforge.common.util.FakePlayerFactory.get(helper.getLevel(), new com.mojang.authlib.GameProfile(java.util.UUID.nameUUIDFromBytes("aw_someone_else".getBytes()), "aw_someone_else")))));
			check(helper, crop2.noPowerStatus() == net.shadowmage.ancientwarfare.automation.tile.worksite.WorksiteStatus.NO_POWER, "another player's worker made the farm ask for a tool, got " + crop2.noPowerStatus());
			helper.setBlock(new BlockPos(1, 2, 1), Blocks.AIR);
			//a tree farm with the player's farmer near: tool needed, and the tool is an axe
			BlockPos treePos = new BlockPos(1, 2, 7);
			helper.setBlock(treePos, AWAutomationBlocks.TREE_FARM.get());
			TileWorksiteBase tree = helper.getBlockEntity(treePos);
			tree.setOwner(player);
			net.shadowmage.ancientwarfare.npc.entity.NpcWorker farmer = toolTestWorker(helper, 4, 7, new net.shadowmage.ancientwarfare.core.owner.Owner(player));
			farmer.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_HOE));
			workers.add(farmer);
			check(helper, tree.noPowerStatus() == net.shadowmage.ancientwarfare.automation.tile.worksite.WorksiteStatus.NO_TOOL, "a farmer at a tree farm: not tool needed, got " + tree.noPowerStatus());
			check(helper, "guistrings.npc.tool.axe".equals(net.shadowmage.ancientwarfare.npc.entity.NpcWorker.toolKey(tree.getWorkType())), "the tree farm's tool word is not axe: " + net.shadowmage.ancientwarfare.npc.entity.NpcWorker.toolKey(tree.getWorkType()));
			helper.succeed();
		}
		finally {
			workers.forEach(net.minecraft.world.entity.Entity::discard);
		}
	}

	/*
	 * The worker's screen asks the main-hand rule on the client (workTypeOf, the same rule the worker works by), and the
	 * container sends the assigned site's work type so the screen can say which tool it needs.
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "workerNeedsTool3")
	public static void workerToolRuleForTheScreen(GameTestHelper helper) {
		net.minecraft.server.level.ServerPlayer player = toolTestOwner(helper);
		net.shadowmage.ancientwarfare.npc.entity.NpcWorker worker = toolTestWorker(helper, 7, 1, new net.shadowmage.ancientwarfare.core.owner.Owner(player));
		try {
			Object[][] cases = {{new ItemStack(Items.WOODEN_HOE), net.shadowmage.ancientwarfare.core.interfaces.IWorkSite.WorkType.FARMING},
					{new ItemStack(Items.STONE_AXE), net.shadowmage.ancientwarfare.core.interfaces.IWorkSite.WorkType.FORESTRY},
					{new ItemStack(Items.IRON_PICKAXE), net.shadowmage.ancientwarfare.core.interfaces.IWorkSite.WorkType.MINING},
					{new ItemStack(net.shadowmage.ancientwarfare.core.init.AWCoreItems.WOODEN_HAMMER.get()), net.shadowmage.ancientwarfare.core.interfaces.IWorkSite.WorkType.CRAFTING},
					{new ItemStack(Items.IRON_SWORD), net.shadowmage.ancientwarfare.core.interfaces.IWorkSite.WorkType.NONE},
					{ItemStack.EMPTY, net.shadowmage.ancientwarfare.core.interfaces.IWorkSite.WorkType.NONE}};
			for (Object[] c : cases) {
				ItemStack stack = (ItemStack) c[0];
				var expected = (net.shadowmage.ancientwarfare.core.interfaces.IWorkSite.WorkType) c[1];
				worker.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND, stack.copy());
				check(helper, net.shadowmage.ancientwarfare.npc.entity.NpcWorker.workTypeOf(stack) == expected && worker.canWorkAt(expected),
						stack + ": the screen's rule says " + net.shadowmage.ancientwarfare.npc.entity.NpcWorker.workTypeOf(stack) + ", the worker works as " + expected);
			}
			check(helper, net.shadowmage.ancientwarfare.npc.container.ContainerNpcInventory.worksAtTypeOf(worker) == -1, "a worker with no site sends a work type");
			WorkSiteCropFarm farm = toolTestCropFarm(helper, player);
			worker.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND, new ItemStack(Items.WOODEN_HOE));
			worker.assignWorksite(helper.absolutePos(new BlockPos(1, 2, 1)), farm);
			check(helper, net.shadowmage.ancientwarfare.npc.container.ContainerNpcInventory.worksAtTypeOf(worker) == net.shadowmage.ancientwarfare.core.interfaces.IWorkSite.WorkType.FARMING.ordinal(),
					"the crop farm's work type is not sent: " + net.shadowmage.ancientwarfare.npc.container.ContainerNpcInventory.worksAtTypeOf(worker));
			helper.succeed();
		}
		finally {
			worker.discard();
		}
	}

	/*
	 * The Workers tab also lists workers that chose this site themselves (no assignment, autoWorkTarget = the site), marked
	 * "auto" for their own heading; an assigned worker is not auto, and a worker assigned elsewhere is not listed.
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "workersSelfChosen")
	public static void worksiteWorkersListSelfChosen(GameTestHelper helper) {
		net.minecraft.server.level.ServerPlayer player = toolTestOwner(helper);
		net.shadowmage.ancientwarfare.core.owner.Owner owner = new net.shadowmage.ancientwarfare.core.owner.Owner(player);
		java.util.List<net.shadowmage.ancientwarfare.npc.entity.NpcWorker> workers = new java.util.ArrayList<>();
		try {
			WorkSiteCropFarm farm = toolTestCropFarm(helper, player);
			BlockPos farmPos = helper.absolutePos(new BlockPos(1, 2, 1));
			BlockPos otherPos = new BlockPos(1, 2, 7);
			helper.setBlock(otherPos, AWAutomationBlocks.CROP_FARM.get());
			WorkSiteCropFarm other = helper.getBlockEntity(otherPos);
			other.setOwner(player);
			net.shadowmage.ancientwarfare.npc.entity.NpcWorker assigned = toolTestWorker(helper, 7, 1, owner);
			net.shadowmage.ancientwarfare.npc.entity.NpcWorker chose = toolTestWorker(helper, 7, 2, owner);
			net.shadowmage.ancientwarfare.npc.entity.NpcWorker elsewhere = toolTestWorker(helper, 7, 3, owner);
			workers.addAll(java.util.List.of(assigned, chose, elsewhere));
			for (net.shadowmage.ancientwarfare.npc.entity.NpcWorker w : workers) {
				w.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND, new ItemStack(Items.WOODEN_HOE));
			}
			assigned.assignWorksite(farmPos, farm);
			chose.autoWorkTarget = farmPos; //found the farm on its own
			elsewhere.assignWorksite(helper.absolutePos(otherPos), other);
			elsewhere.autoWorkTarget = farmPos; //works here now, but belongs to the other farm
			var container = (net.shadowmage.ancientwarfare.automation.container.ContainerWorksiteWorkers) net.shadowmage.ancientwarfare.core.network.NetworkHandler
					.createContainerForTest(net.shadowmage.ancientwarfare.core.network.NetworkHandler.GUI_WORKSITE_WORKERS, player, farmPos.getX(), farmPos.getY(), farmPos.getZ());
			net.minecraft.nbt.ListTag list = container.listFor(helper.getLevel());
			java.util.Map<Integer, Boolean> auto = new java.util.HashMap<>();
			for (int i = 0; i < list.size(); i++) {
				auto.put(list.getCompound(i).getInt("id"), list.getCompound(i).getBoolean("auto"));
			}
			check(helper, Boolean.FALSE.equals(auto.get(assigned.getId())), "the assigned worker is not listed as assigned: " + auto);
			check(helper, Boolean.TRUE.equals(auto.get(chose.getId())), "the worker that chose this farm is not listed as working here on its own: " + auto);
			check(helper, !auto.containsKey(elsewhere.getId()), "a worker assigned to another farm is listed: " + auto);
			helper.succeed();
		}
		finally {
			workers.forEach(net.minecraft.world.entity.Entity::discard);
		}
	}
}
