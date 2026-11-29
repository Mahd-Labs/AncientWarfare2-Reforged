package net.shadowmage.ancientwarfare.automation.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.automation.block.BlockWarehouseStorage;
import net.shadowmage.ancientwarfare.automation.init.AWAutomationBlocks;
import net.shadowmage.ancientwarfare.automation.tile.warehouse2.PortSettings;
import net.shadowmage.ancientwarfare.automation.tile.warehouse2.TileWarehouse;
import net.shadowmage.ancientwarfare.automation.tile.warehouse2.TileWarehouseInterface;
import net.shadowmage.ancientwarfare.automation.tile.warehouse2.TileWarehousePort;
import net.shadowmage.ancientwarfare.automation.tile.warehouse2.WarehouseInterfaceFilter;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/*
 * The warehouse port (what pipes and hoppers see: a lazily rebuilt view of at most 54 kinds, one stack each; one input
 * slot; free both ways; a recursion guard) and the interface that refuses items not on its list once a port takes
 * items in.
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class WarehousePortGameTests {
	private static final String TEMPLATE = "automation_empty";
	private static final BlockPos CONTROL = new BlockPos(1, 2, 1);
	private static final BlockPos PORT = new BlockPos(6, 3, 6);

	private static void check(GameTestHelper helper, boolean condition, String message) {
		if (!condition) {
			helper.fail(message);
		}
	}

	/* a warehouse with storage blocks (large: 1728 items each) at y 2 and a port at PORT in its area */
	private static TileWarehouse warehouse(GameTestHelper helper, BlockPos control, int x0, int z0, int storages) {
		helper.setBlock(control, AWAutomationBlocks.WAREHOUSE_CONTROL.get());
		for (int i = 0; i < storages; i++) {
			helper.setBlock(new BlockPos(x0 + i, 2, z0), AWAutomationBlocks.WAREHOUSE_STORAGE.get().defaultBlockState()
					.setValue(BlockWarehouseStorage.SIZE, BlockWarehouseStorage.Size.LARGE));
		}
		TileWarehouse warehouse = helper.getBlockEntity(control);
		warehouse.setBounds(helper.absolutePos(new BlockPos(x0, 2, z0)), helper.absolutePos(new BlockPos(x0 + 5, 2, z0 + 5)));
		return warehouse;
	}

	private static TileWarehousePort port(GameTestHelper helper, BlockPos at, PortSettings.Mode mode) {
		helper.setBlock(at, AWAutomationBlocks.WAREHOUSE_PORT.get());
		TileWarehousePort port = helper.getBlockEntity(at);
		port.getSettings().mode = mode;
		return port;
	}

	private static boolean ready(TileWarehouse warehouse, TileWarehousePort port) {
		return warehouse.getMaxStorage() > 0 && port.getController().isPresent();
	}

	/* the first n items that stack to 64 (distinct kinds) */
	private static List<Item> kinds(int n) {
		List<Item> out = new ArrayList<>();
		for (Item item : BuiltInRegistries.ITEM) {
			if (item != Items.AIR && out.size() < n && new ItemStack(item).getMaxStackSize() == 64) {
				out.add(item);
			}
		}
		return out;
	}

	private static ItemStack named(int i) {
		ItemStack stack = new ItemStack(Items.PAPER);
		stack.set(DataComponents.CUSTOM_NAME, Component.literal("k" + i));
		return stack;
	}

	private static int total(TileWarehouse warehouse) {
		int n = 0;
		for (int c : warehouse.storedKinds().values()) {
			n += c;
		}
		return n;
	}

	private static void hopper(GameTestHelper helper, BlockPos at, Direction facing, ItemStack... contents) {
		helper.setBlock(at, Blocks.HOPPER.defaultBlockState().setValue(HopperBlock.FACING, facing));
		HopperBlockEntity hopper = helper.getBlockEntity(at);
		for (int i = 0; i < contents.length; i++) {
			hopper.setItem(i, contents[i].copy());
		}
	}

	private static int hopperCount(GameTestHelper helper, BlockPos at) {
		HopperBlockEntity hopper = helper.getBlockEntity(at);
		int n = 0;
		for (int i = 0; i < hopper.getContainerSize(); i++) {
			n += hopper.getItem(i).getCount();
		}
		return n;
	}

	/* 1: a hopper above an In port fills the warehouse; no worker, no energy */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 600)
	public static void portHopperIntoInPort(GameTestHelper helper) {
		TileWarehouse warehouse = warehouse(helper, CONTROL, 3, 3, 1);
		TileWarehousePort port = port(helper, PORT, PortSettings.Mode.IN);
		boolean[] placed = {false};
		helper.onEachTick(() -> {
			if (!placed[0] && ready(warehouse, port)) {
				placed[0] = true;
				hopper(helper, PORT.above(), Direction.DOWN, new ItemStack(Items.COBBLESTONE, 10));
			}
		});
		helper.succeedWhen(() -> {
			check(helper, placed[0] && warehouse.getCountOf(new ItemStack(Items.COBBLESTONE)) == 10 && hopperCount(helper, PORT.above()) == 0, "the cobblestone went in");
			check(helper, warehouse.getTorqueStored(null) == 0, "no energy");
		});
	}

	/* 2: a hopper below an In port takes nothing */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 300)
	public static void portInPortGivesNothing(GameTestHelper helper) {
		TileWarehouse warehouse = warehouse(helper, CONTROL, 3, 3, 1);
		TileWarehousePort port = port(helper, PORT, PortSettings.Mode.IN);
		long[] start = {-1};
		helper.onEachTick(() -> {
			if (start[0] < 0 && ready(warehouse, port)) {
				warehouse.tryAdd(new ItemStack(Items.COBBLESTONE, 10));
				hopper(helper, PORT.below(), Direction.DOWN);
				start[0] = helper.getTick();
			}
		});
		helper.succeedWhen(() -> {
			check(helper, start[0] >= 0 && helper.getTick() - start[0] > 100, "waiting");
			check(helper, hopperCount(helper, PORT.below()) == 0 && warehouse.getCountOf(new ItemStack(Items.COBBLESTONE)) == 10, "nothing came out");
		});
	}

	/* 3: an Out port with 100 kinds shows 54 slots, one stack at most each; a hopper below takes what the warehouse loses */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 600)
	public static void portOutPortView(GameTestHelper helper) {
		TileWarehouse warehouse = warehouse(helper, CONTROL, 3, 3, 1);
		TileWarehousePort port = port(helper, PORT, PortSettings.Mode.OUT);
		int[] before = {-1};
		helper.onEachTick(() -> {
			if (before[0] < 0 && ready(warehouse, port)) {
				for (Item item : kinds(100)) {
					warehouse.tryAdd(new ItemStack(item, 3));
				}
				before[0] = total(warehouse);
				IItemHandler h = port.handler();
				check(helper, h.getSlots() == 54, "54 slots: " + h.getSlots());
				for (int i = 0; i < h.getSlots(); i++) {
					ItemStack s = h.getStackInSlot(i);
					check(helper, !s.isEmpty() && s.getCount() <= s.getMaxStackSize(), "slot " + i + " holds at most a stack: " + s);
				}
				hopper(helper, PORT.below(), Direction.DOWN);
			}
		});
		helper.succeedWhen(() -> {
			int took = hopperCount(helper, PORT.below());
			check(helper, before[0] > 0 && took >= 5, "the hopper took items: " + took);
			check(helper, total(warehouse) == before[0] - took, "the warehouse lost what the hopper took: " + total(warehouse) + " = " + before[0] + " - " + took);
			check(helper, warehouse.getTorqueStored(null) == 0, "no energy");
		});
	}

	/* 4: filters: Allow [iron ingot] lets only iron in and shows only iron; Block [cobblestone] everything but cobblestone */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 200)
	public static void portFilters(GameTestHelper helper) {
		TileWarehouse warehouse = warehouse(helper, CONTROL, 3, 3, 1);
		TileWarehousePort port = port(helper, PORT, PortSettings.Mode.BOTH);
		boolean[] done = {false};
		helper.onEachTick(() -> {
			if (done[0] || !ready(warehouse, port)) {
				return;
			}
			done[0] = true;
			warehouse.tryAdd(new ItemStack(Items.IRON_INGOT, 5));
			warehouse.tryAdd(new ItemStack(Items.COBBLESTONE, 5));
			port.getSettings().filter.set(0, new ItemStack(Items.IRON_INGOT));
			port.getSettings().filterMode = PortSettings.FilterMode.ALLOW;
			port.onSettingsChanged();
			IItemHandler h = port.handler();
			int input = h.getSlots() - 1;
			check(helper, h.insertItem(input, new ItemStack(Items.COBBLESTONE, 4), false).getCount() == 4, "Allow iron: cobblestone refused");
			check(helper, h.insertItem(input, new ItemStack(Items.IRON_INGOT, 4), false).isEmpty(), "Allow iron: iron taken");
			helper.runAfterDelay(1, () -> {
				Set<Item> shown = new HashSet<>();
				for (int i = 0; i < 54; i++) {
					if (!h.getStackInSlot(i).isEmpty()) {
						shown.add(h.getStackInSlot(i).getItem());
					}
				}
				check(helper, shown.equals(Set.of(Items.IRON_INGOT)), "Allow iron: shows only iron: " + shown);
				port.getSettings().filter.set(0, new ItemStack(Items.COBBLESTONE));
				port.getSettings().filterMode = PortSettings.FilterMode.BLOCK;
				port.onSettingsChanged();
				check(helper, h.insertItem(input, new ItemStack(Items.COBBLESTONE, 4), false).getCount() == 4, "Block cobblestone: refused");
				check(helper, h.insertItem(input, new ItemStack(Items.DIRT, 4), false).isEmpty(), "Block cobblestone: dirt taken");
				helper.runAfterDelay(1, () -> {
					Set<Item> shown2 = new HashSet<>();
					for (int i = 0; i < 54; i++) {
						if (!h.getStackInSlot(i).isEmpty()) {
							shown2.add(h.getStackInSlot(i).getItem());
						}
					}
					check(helper, !shown2.contains(Items.COBBLESTONE) && shown2.contains(Items.IRON_INGOT) && shown2.contains(Items.DIRT), "Block cobblestone: no cobblestone shown: " + shown2);
					helper.succeed();
				});
			});
		});
	}

	/*
	 * 5: the recursion guard: a call into the port from inside its own call returns at once and takes nothing; a hopper
	 * that pulls from one Both port and pushes into another warehouse's Both port moves items without changing the total
	 * (vanilla hoppers cannot close the loop; the nested call stands for a pipe that calls back)
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 500)
	public static void portRecursionGuard(GameTestHelper helper) {
		TileWarehouse a = warehouse(helper, CONTROL, 2, 2, 1);
		TileWarehouse b = warehouse(helper, new BlockPos(14, 2, 14), 8, 2, 1);
		TileWarehousePort portA = port(helper, new BlockPos(7, 3, 5), PortSettings.Mode.BOTH);
		TileWarehousePort portB = port(helper, new BlockPos(8, 2, 5), PortSettings.Mode.BOTH);
		int[] before = {-1};
		long[] start = {-1};
		helper.onEachTick(() -> {
			if (start[0] < 0 && ready(a, portA) && ready(b, portB)) {
				a.tryAdd(new ItemStack(Items.COBBLESTONE, 64));
				b.tryAdd(new ItemStack(Items.DIRT, 64));
				ItemStack[] nested = {null};
				try {
					TileWarehousePort.nestedCallForTests = p -> nested[0] = p.handler().insertItem(p.handler().getSlots() - 1, new ItemStack(Items.STONE, 3), false);
					portA.handler().insertItem(portA.handler().getSlots() - 1, new ItemStack(Items.SAND, 2), false);
				} finally {
					TileWarehousePort.nestedCallForTests = null;
				}
				check(helper, nested[0] != null && nested[0].is(Items.STONE) && nested[0].getCount() == 3 && a.getCountOf(new ItemStack(Items.STONE)) == 0, "the nested call took nothing");
				check(helper, a.getCountOf(new ItemStack(Items.SAND)) == 2, "the outer call went on");
				before[0] = total(a) + total(b);
				hopper(helper, new BlockPos(7, 2, 5), Direction.EAST);
				start[0] = helper.getTick();
			}
		});
		helper.succeedWhen(() -> {
			check(helper, start[0] >= 0 && helper.getTick() - start[0] > 200, "waiting");
			check(helper, b.getCountOf(new ItemStack(Items.COBBLESTONE)) > 0, "items moved from A to B");
			check(helper, total(a) + total(b) + hopperCount(helper, new BlockPos(7, 2, 5)) == before[0], "the total is unchanged: " + (total(a) + total(b)) + " / " + before[0]);
		});
	}

	/* 6 and 9: an interface on a warehouse without a port takes any item, as before, and workers carry it into storage */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 600)
	public static void portInterfaceWithoutPort(GameTestHelper helper) {
		TileWarehouse warehouse = warehouse(helper, CONTROL, 3, 3, 1);
		BlockPos at = new BlockPos(5, 2, 5);
		helper.setBlock(at, AWAutomationBlocks.WAREHOUSE_INTERFACE.get());
		TileWarehouseInterface iface = helper.getBlockEntity(at);
		boolean[] put = {false};
		helper.onEachTick(() -> {
			warehouse.addEnergyFromPlayer(null);
			if (!put[0] && warehouse.getMaxStorage() > 0 && iface.getController().isPresent()) {
				put[0] = true;
				check(helper, !iface.isStrict(), "no port: not strict");
				IItemHandler h = iface.getItemHandler(Direction.UP);
				check(helper, h.isItemValid(0, new ItemStack(Items.IRON_INGOT)) && h.insertItem(0, new ItemStack(Items.IRON_INGOT, 5), false).isEmpty(), "a non-matching item goes in");
			}
		});
		helper.succeedWhen(() -> check(helper, put[0] && warehouse.getCountOf(new ItemStack(Items.IRON_INGOT)) == 5, "the workers carried it into storage"));
	}

	/* 7: with an In port the interface refuses items not on its list and takes those on it */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 200)
	public static void portInterfaceStrictWithInPort(GameTestHelper helper) {
		TileWarehouse warehouse = warehouse(helper, CONTROL, 3, 3, 1);
		TileWarehousePort port = port(helper, PORT, PortSettings.Mode.IN);
		BlockPos at = new BlockPos(5, 2, 5);
		helper.setBlock(at, AWAutomationBlocks.WAREHOUSE_INTERFACE.get());
		TileWarehouseInterface iface = helper.getBlockEntity(at);
		WarehouseInterfaceFilter filter = new WarehouseInterfaceFilter();
		filter.setFilterItem(new ItemStack(Items.COBBLESTONE));
		filter.setFilterQuantity(16);
		iface.setFilters(new ArrayList<>(List.of(filter)));
		boolean[] done = {false};
		helper.onEachTick(() -> {
			if (done[0] || !ready(warehouse, port) || iface.getController().isEmpty()) {
				return;
			}
			done[0] = true;
			check(helper, iface.isStrict(), "strict with an In port");
			IItemHandler h = iface.getItemHandler(Direction.UP);
			check(helper, !h.isItemValid(0, new ItemStack(Items.IRON_INGOT)) && h.insertItem(0, new ItemStack(Items.IRON_INGOT, 5), false).getCount() == 5, "iron is refused");
			check(helper, h.insertItem(0, new ItemStack(Items.COBBLESTONE, 5), false).isEmpty(), "cobblestone is taken");
			port.getSettings().mode = PortSettings.Mode.OUT;
			port.onSettingsChanged();
			check(helper, !iface.isStrict(), "an Out port alone does not make it strict");
			helper.succeed();
		});
	}

	/* 8, 10, 11, 13: the slot table: no rebuild per call; a slot keeps its kind for the tick; an RS2-style loop; slot rules */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 200)
	public static void portSlotTable(GameTestHelper helper) {
		TileWarehouse warehouse = warehouse(helper, CONTROL, 3, 3, 1);
		TileWarehousePort port = port(helper, PORT, PortSettings.Mode.BOTH);
		boolean[] stocked = {false};
		helper.onEachTick(() -> {
			if (stocked[0] || !ready(warehouse, port)) {
				return;
			}
			stocked[0] = true;
			for (Item item : kinds(54)) {
				warehouse.tryAdd(new ItemStack(item, 2));
			}
			warehouse.tryAdd(new ItemStack(Items.ENDER_PEARL, 40));
			helper.runAfterDelay(2, () -> {
				IItemHandler h = port.handler();
				int r0 = port.rebuildsForTests;
				for (int n = 0; n < 200; n++) {
					h.getStackInSlot(n % 54);
				}
				check(helper, port.rebuildsForTests - r0 <= 1, "no rebuild per call: " + (port.rebuildsForTests - r0));
				//13: view slots refuse inserts; the input slot (last) accepts; an ender pearl slot is limited to 16
				int input = h.getSlots() - 1;
				check(helper, h.getSlots() == 55 && h.insertItem(0, new ItemStack(Items.DIRT), false).getCount() == 1 && !h.isItemValid(0, new ItemStack(Items.DIRT)), "view slots refuse inserts");
				check(helper, h.isItemValid(input, new ItemStack(Items.DIRT)) && h.insertItem(input, new ItemStack(Items.DIRT), false).isEmpty(), "the input slot accepts");
				int pearl = -1;
				for (int i = 0; i < 54; i++) {
					if (h.getStackInSlot(i).is(Items.ENDER_PEARL)) {
						pearl = i;
					}
				}
				check(helper, pearl >= 0 && h.getSlotLimit(pearl) == 16 && h.getStackInSlot(pearl).getCount() == 16, "an ender pearl slot: limit 16, shows 16");
				//10 and 11: an RS2-style loop on one slot takes only that slot's kind; the slot never shows another kind this tick
				Item kind = h.getStackInSlot(pearl).getItem();
				int others = total(warehouse) - warehouse.getCountOf(new ItemStack(Items.ENDER_PEARL));
				int taken = 0;
				for (int n = 0; n < 10; n++) {
					ItemStack got = h.extractItem(pearl, 64, false);
					if (got.isEmpty()) {
						break;
					}
					check(helper, got.is(kind) && got.getCount() <= 16, "only ender pearls, one stack at most: " + got);
					taken += got.getCount();
					ItemStack after = h.getStackInSlot(pearl);
					check(helper, after.isEmpty() || after.is(kind), "the slot keeps its kind this tick: " + after);
				}
				check(helper, taken == 40 && warehouse.getCountOf(new ItemStack(Items.ENDER_PEARL)) == 0, "all 40 pearls came out: " + taken);
				check(helper, total(warehouse) - warehouse.getCountOf(new ItemStack(Items.ENDER_PEARL)) == others, "no other kind was lost");
				helper.succeed();
			});
		});
	}

	/* 12: simulate is honest: insert into a nearly full warehouse, extract in the same tick; neither changes a count */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 200)
	public static void portSimulateHonest(GameTestHelper helper) {
		TileWarehouse warehouse = warehouse(helper, CONTROL, 3, 3, 1);
		TileWarehousePort port = port(helper, PORT, PortSettings.Mode.BOTH);
		boolean[] done = {false};
		helper.onEachTick(() -> {
			if (done[0] || !ready(warehouse, port)) {
				return;
			}
			done[0] = true;
			int room = warehouse.getMaxStorage();
			for (int left = room - 10; left > 0; left -= 64) {
				warehouse.tryAdd(new ItemStack(Items.COBBLESTONE, Math.min(64, left)));
			}
			IItemHandler h = port.handler();
			int input = h.getSlots() - 1;
			int before = total(warehouse);
			ItemStack sim = h.insertItem(input, new ItemStack(Items.DIRT, 64), true);
			check(helper, total(warehouse) == before, "a simulated insert changes nothing");
			ItemStack real = h.insertItem(input, new ItemStack(Items.DIRT, 64), false);
			check(helper, sim.getCount() == real.getCount() && real.getCount() == 54, "simulated rest " + sim.getCount() + " = real rest " + real.getCount() + " (10 fit)");
			int slot = -1;
			for (int i = 0; i < 54; i++) {
				if (h.getStackInSlot(i).is(Items.COBBLESTONE)) {
					slot = i;
				}
			}
			int count = warehouse.getCountOf(new ItemStack(Items.COBBLESTONE));
			ItemStack simOut = h.extractItem(slot, 64, true);
			check(helper, warehouse.getCountOf(new ItemStack(Items.COBBLESTONE)) == count, "a simulated extract changes nothing");
			ItemStack realOut = h.extractItem(slot, 64, false);
			check(helper, ItemStack.matches(simOut, realOut), "simulated extract = real extract: " + simOut + " / " + realOut);
			helper.succeed();
		});
	}

	/* 14: 2,000 kinds and 54 extractions in one tick (a pull from every slot): exactly one rebuild that tick */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 300)
	public static void portOneRebuildPerTick(GameTestHelper helper) {
		TileWarehouse warehouse = warehouse(helper, CONTROL, 3, 3, 2);
		TileWarehousePort port = port(helper, PORT, PortSettings.Mode.OUT);
		boolean[] stocked = {false};
		helper.onEachTick(() -> {
			if (stocked[0] || !ready(warehouse, port) || warehouse.getMaxStorage() < 2000) {
				return;
			}
			stocked[0] = true;
			for (int i = 0; i < 2000; i++) {
				warehouse.tryAdd(named(i));
			}
			helper.runAfterDelay(2, () -> {
				int r0 = port.rebuildsForTests;
				IItemHandler h = port.handler();
				int got = 0;
				for (int i = 0; i < 54; i++) {
					got += h.extractItem(i, 64, false).getCount();
				}
				check(helper, got == 54, "54 items came out: " + got);
				check(helper, port.rebuildsForTests - r0 == 1, "exactly one rebuild this tick: " + (port.rebuildsForTests - r0));
				helper.succeed();
			});
		});
	}

	/* 15: stable order: a shown kind keeps its slot while counts change; an emptied slot takes the most-stocked unshown kind */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 300)
	public static void portStableOrder(GameTestHelper helper) {
		TileWarehouse warehouse = warehouse(helper, CONTROL, 3, 3, 1);
		TileWarehousePort port = port(helper, PORT, PortSettings.Mode.OUT);
		boolean[] stocked = {false};
		helper.onEachTick(() -> {
			if (stocked[0] || !ready(warehouse, port)) {
				return;
			}
			stocked[0] = true;
			List<Item> items = kinds(60);
			for (int i = 0; i < 60; i++) {
				warehouse.tryAdd(new ItemStack(items.get(i), 2 + i % 20));
			}
			IItemHandler h = port.handler();
			Item[] first = new Item[54];
			helper.runAfterDelay(2, () -> {
				for (int i = 0; i < 54; i++) {
					first[i] = h.getStackInSlot(i).getItem();
				}
				//counts change: one more of every shown kind
				for (int i = 0; i < 54; i++) {
					warehouse.tryAdd(new ItemStack(first[i]));
				}
				helper.runAfterDelay(2, () -> {
					for (int i = 0; i < 54; i++) {
						check(helper, h.getStackInSlot(i).is(first[i]), "slot " + i + " keeps its kind");
					}
					//the kind in slot 7 runs out; the most-stocked kind not shown takes slot 7 at the next rebuild
					Set<Item> shown = new HashSet<>(List.of(first));
					Item expect = null;
					int most = -1;
					for (Item item : items) {
						int c = warehouse.getCountOf(new ItemStack(item));
						if (!shown.contains(item) && (c > most || c == most && BuiltInRegistries.ITEM.getKey(item).toString().compareTo(BuiltInRegistries.ITEM.getKey(expect).toString()) < 0)) {
							most = c;
							expect = item;
						}
					}
					warehouse.decreaseCountOf(new ItemStack(first[7]), warehouse.getCountOf(new ItemStack(first[7])));
					Item expected = expect;
					helper.runAfterDelay(2, () -> {
						check(helper, h.getStackInSlot(7).is(expected), "slot 7 took the most-stocked unshown kind " + expected + ": " + h.getStackInSlot(7));
						for (int i = 0; i < 54; i++) {
							if (i != 7) {
								check(helper, h.getStackInSlot(i).is(first[i]), "slot " + i + " still keeps its kind");
							}
						}
						helper.succeed();
					});
				});
			});
		});
	}

	/* a real extract returns what the storage blocks gave, even when the warehouse's count says more */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 200)
	public static void portExtractCountsStorage(GameTestHelper helper) {
		TileWarehouse warehouse = warehouse(helper, CONTROL, 3, 3, 1);
		TileWarehousePort port = port(helper, PORT, PortSettings.Mode.OUT);
		boolean[] stocked = {false};
		helper.onEachTick(() -> {
			if (stocked[0] || !ready(warehouse, port)) {
				return;
			}
			stocked[0] = true;
			warehouse.tryAdd(new ItemStack(Items.COBBLESTONE, 3));
			//the count says 8, the storage holds 3
			warehouse.changeCachedQuantity(new ItemStack(Items.COBBLESTONE), 5);
			helper.runAfterDelay(1, () -> {
				ItemStack got = port.handler().extractItem(0, 64, false);
				check(helper, got.is(Items.COBBLESTONE) && got.getCount() == 3, "the pipe gets the 3 the storage gave: " + got);
				helper.succeed();
			});
		});
	}

	/* the port's settings: only the warehouse owner's team may change them; an unlinked port: nobody */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 200)
	public static void portSettingsOwnerTeamOnly(GameTestHelper helper) {
		TileWarehouse warehouse = warehouse(helper, CONTROL, 3, 3, 1);
		TileWarehousePort port = port(helper, PORT, PortSettings.Mode.IN);
		net.minecraft.server.level.ServerPlayer owner = net.neoforged.neoforge.common.util.FakePlayerFactory.get(helper.getLevel(),
				new com.mojang.authlib.GameProfile(java.util.UUID.nameUUIDFromBytes("aw_port_owner".getBytes(java.nio.charset.StandardCharsets.UTF_8)), "aw_port_owner"));
		net.minecraft.server.level.ServerPlayer stranger = net.neoforged.neoforge.common.util.FakePlayerFactory.get(helper.getLevel(),
				new com.mojang.authlib.GameProfile(java.util.UUID.nameUUIDFromBytes("aw_port_other".getBytes(java.nio.charset.StandardCharsets.UTF_8)), "aw_port_other"));
		warehouse.setOwner(owner);
		check(helper, !port.mayChange(owner), "unlinked: nobody may change it");
		boolean[] done = {false};
		helper.onEachTick(() -> {
			if (done[0] || !ready(warehouse, port)) {
				return;
			}
			done[0] = true;
			BlockPos at = port.getBlockPos();
			owner.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 1.5);
			stranger.moveTo(at.getX() + 1.5, at.getY(), at.getZ() + 0.5);
			net.minecraft.nbt.CompoundTag out = new net.minecraft.nbt.CompoundTag();
			out.putString("set", "mode");
			out.putString("value", "OUT");
			try {
				net.shadowmage.ancientwarfare.core.network.NetworkHandler.sentForTests = (p, pkt) -> {};
				net.shadowmage.ancientwarfare.automation.container.ContainerWarehousePort theirs = (net.shadowmage.ancientwarfare.automation.container.ContainerWarehousePort)
						net.shadowmage.ancientwarfare.core.network.NetworkHandler.createContainerForTest(net.shadowmage.ancientwarfare.core.network.NetworkHandler.GUI_WAREHOUSE_PORT, stranger, at.getX(), at.getY(), at.getZ());
				theirs.handlePacketData(out);
				check(helper, port.getSettings().mode == PortSettings.Mode.IN && !port.mayChange(stranger), "a stranger's change is refused");
				net.shadowmage.ancientwarfare.automation.container.ContainerWarehousePort mine = (net.shadowmage.ancientwarfare.automation.container.ContainerWarehousePort)
						net.shadowmage.ancientwarfare.core.network.NetworkHandler.createContainerForTest(net.shadowmage.ancientwarfare.core.network.NetworkHandler.GUI_WAREHOUSE_PORT, owner, at.getX(), at.getY(), at.getZ());
				mine.handlePacketData(out);
				check(helper, port.getSettings().mode == PortSettings.Mode.OUT, "the owner's change is applied");
			} finally {
				net.shadowmage.ancientwarfare.core.network.NetworkHandler.sentForTests = null;
			}
			helper.succeed();
		});
	}
}
