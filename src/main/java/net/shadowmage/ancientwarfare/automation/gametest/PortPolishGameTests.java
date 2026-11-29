package net.shadowmage.ancientwarfare.automation.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.IItemHandler;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.automation.block.BlockWarehousePort;
import net.shadowmage.ancientwarfare.automation.block.BlockWarehouseStorage;
import net.shadowmage.ancientwarfare.automation.container.ContainerWarehouseStorage;
import net.shadowmage.ancientwarfare.automation.init.AWAutomationBlocks;
import net.shadowmage.ancientwarfare.automation.tile.warehouse2.IWarehouseStorageTile;
import net.shadowmage.ancientwarfare.automation.tile.warehouse2.PortSettings;
import net.shadowmage.ancientwarfare.automation.tile.warehouse2.TileWarehouse;
import net.shadowmage.ancientwarfare.automation.tile.warehouse2.TileWarehousePort;
import net.shadowmage.ancientwarfare.automation.tile.warehouse2.WarehouseStorageFilter;
import net.shadowmage.ancientwarfare.core.inventory.ItemQuantityMap;

import java.util.ArrayList;
import java.util.List;

/*
 * The port polish: an unstackable kind takes one view slot per item (up to 9), the filter ignores wear, a new port
 * starts Out only (saved ports keep their mode), a port placed with a mode takes it and tells the interfaces, and the
 * warehouse's count goes down by what a storage block really gave.
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class PortPolishGameTests {
	private static final String TEMPLATE = "automation_empty";
	private static final BlockPos CONTROL = new BlockPos(1, 2, 1);
	private static final BlockPos PORT = new BlockPos(6, 3, 6);

	private static void check(GameTestHelper helper, boolean condition, String message) {
		if (!condition) {
			helper.fail(message);
		}
	}

	/* a warehouse with storage blocks (large) at y 2 from (x0, z0) and its area around them */
	private static TileWarehouse warehouse(GameTestHelper helper, int x0, int z0, int storages) {
		helper.setBlock(CONTROL, AWAutomationBlocks.WAREHOUSE_CONTROL.get());
		for (int i = 0; i < storages; i++) {
			helper.setBlock(new BlockPos(x0 + i, 2, z0), AWAutomationBlocks.WAREHOUSE_STORAGE.get().defaultBlockState()
					.setValue(BlockWarehouseStorage.SIZE, BlockWarehouseStorage.Size.LARGE));
		}
		TileWarehouse warehouse = helper.getBlockEntity(CONTROL);
		warehouse.setBounds(helper.absolutePos(new BlockPos(x0, 2, z0)), helper.absolutePos(new BlockPos(x0 + 5, 2, z0 + 5)));
		return warehouse;
	}

	private static ItemStack worn(net.minecraft.world.item.Item item, int damage) {
		ItemStack stack = new ItemStack(item);
		stack.setDamageValue(damage);
		return stack;
	}

	private static int slotsOf(IItemHandler h, net.minecraft.world.item.Item item) {
		int n = 0;
		for (int i = 0; i < h.getSlots(); i++) {
			if (h.getStackInSlot(i).is(item)) {
				n++;
			}
		}
		return n;
	}

	private static int firstSlotOf(IItemHandler h, net.minecraft.world.item.Item item) {
		for (int i = 0; i < h.getSlots(); i++) {
			if (h.getStackInSlot(i).is(item)) {
				return i;
			}
		}
		return -1;
	}

	/*
	 * 1: 3 swords show as 3 slots of one sword each, 12 bows as 9; a stackable kind keeps one slot. After a sword is taken,
	 * the slots keep their kind in that tick; the next tick the swords have 2 slots.
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 200)
	public static void portPolishUnstackablesOneSlotEach(GameTestHelper helper) {
		TileWarehouse warehouse = warehouse(helper, 3, 3, 1);
		helper.setBlock(PORT, AWAutomationBlocks.WAREHOUSE_PORT.get());
		TileWarehousePort port = helper.getBlockEntity(PORT);
		port.getSettings().mode = PortSettings.Mode.OUT;
		int[] step = {0};
		long[] takenAt = {-1};
		helper.onEachTick(() -> {
			IItemHandler h = port.handler();
			long now = helper.getLevel().getGameTime();
			if (step[0] == 0 && warehouse.getMaxStorage() > 0 && port.getController().isPresent()) {
				for (int i = 0; i < 3; i++) {
					warehouse.tryAdd(new ItemStack(Items.IRON_SWORD));
				}
				for (int i = 0; i < 12; i++) {
					warehouse.tryAdd(new ItemStack(Items.BOW));
				}
				warehouse.tryAdd(new ItemStack(Items.STONE, 64));
				step[0] = 1;
			} else if (step[0] == 1) {
				check(helper, slotsOf(h, Items.IRON_SWORD) == 3, "3 swords take 3 slots: " + slotsOf(h, Items.IRON_SWORD));
				check(helper, slotsOf(h, Items.BOW) == 9, "12 bows take 9 slots: " + slotsOf(h, Items.BOW));
				check(helper, slotsOf(h, Items.STONE) == 1, "64 stone take 1 slot: " + slotsOf(h, Items.STONE));
				for (int i = 0; i < h.getSlots(); i++) {
					ItemStack s = h.getStackInSlot(i);
					check(helper, !s.is(Items.IRON_SWORD) || s.getCount() == 1, "a sword slot holds one sword: " + s);
				}
				int[] kinds = port.shownAndTotal();
				check(helper, kinds[0] == 3 && kinds[1] == 3, "the idle line counts kinds, not slots: " + kinds[0] + " of " + kinds[1]);
				int slot = firstSlotOf(h, Items.IRON_SWORD);
				List<ItemStack> before = new ArrayList<>();
				for (int i = 0; i < h.getSlots(); i++) {
					before.add(h.getStackInSlot(i));
				}
				ItemStack got = h.extractItem(slot, 64, false);
				check(helper, got.is(Items.IRON_SWORD) && got.getCount() == 1, "a sword slot gives one sword: " + got);
				check(helper, warehouse.getCountOf(new ItemStack(Items.IRON_SWORD)) == 2, "2 swords left");
				for (int i = 0; i < h.getSlots(); i++) {
					ItemStack s = h.getStackInSlot(i);
					check(helper, s.isEmpty() || ItemStack.isSameItem(s, before.get(i)), "slot " + i + " kept its kind in the tick: " + before.get(i) + " -> " + s);
				}
				takenAt[0] = now;
				step[0] = 2;
			} else if (step[0] == 2 && now > takenAt[0]) {
				check(helper, slotsOf(h, Items.IRON_SWORD) == 2, "the next tick 2 swords take 2 slots: " + slotsOf(h, Items.IRON_SWORD));
				helper.succeed();
			}
		});
	}

	/* 2: a worn sword in an Allow filter lets every sword of its kind pass, new or worn; its ghost is drawn unworn; the saved filter keeps it */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 100)
	public static void portPolishFilterIgnoresWear(GameTestHelper helper) {
		PortSettings settings = new PortSettings();
		settings.filterMode = PortSettings.FilterMode.ALLOW;
		ItemStack filterSword = worn(Items.DIAMOND_SWORD, 300);
		settings.filter.set(0, filterSword.copy());
		check(helper, settings.passes(new ItemStack(Items.DIAMOND_SWORD)), "a new diamond sword passes a worn one in the filter");
		check(helper, settings.passes(worn(Items.DIAMOND_SWORD, 17)), "a differently worn one passes");
		check(helper, !settings.passes(new ItemStack(Items.IRON_SWORD)), "an iron sword does not");
		ItemStack named = new ItemStack(Items.DIAMOND_SWORD);
		named.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME, net.minecraft.network.chat.Component.literal("Edge"));
		check(helper, !settings.passes(named), "other components still count (a named sword is another kind)");
		ItemStack ghost = PortSettings.unworn(settings.filter.get(0));
		check(helper, ghost.is(Items.DIAMOND_SWORD) && ghost.getDamageValue() == 0 && !ghost.isDamaged(), "the ghost slot draws it unworn");
		PortSettings loaded = new PortSettings();
		loaded.load(settings.save());
		check(helper, loaded.filter.get(0).getDamageValue() == 300, "the filter keeps the item it was given: " + loaded.filter.get(0));
		settings.filterMode = PortSettings.FilterMode.BLOCK;
		check(helper, !settings.passes(new ItemStack(Items.DIAMOND_SWORD)), "Block with a worn sword blocks a new one too");
		helper.succeed();
	}

	/*
	 * 3: a new port starts Out only and its block shows it; a saved In port and a saved port without a mode load In; a port
	 * placed with "in" in its block state takes In and the warehouse's interfaces know at once
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 100)
	public static void portPolishNewPortStartsOut(GameTestHelper helper) {
		TileWarehouse warehouse = warehouse(helper, 3, 3, 1);
		helper.setBlock(PORT, AWAutomationBlocks.WAREHOUSE_PORT.get());
		TileWarehousePort port = helper.getBlockEntity(PORT);
		check(helper, port.getSettings().mode == PortSettings.Mode.OUT, "a new port is Out: " + port.getSettings().mode);
		PortSettings fromSave = new PortSettings();
		fromSave.load(new CompoundTag());
		check(helper, fromSave.mode == PortSettings.Mode.IN, "a saved port without a mode loads In");
		PortSettings inSaved = new PortSettings();
		inSaved.mode = PortSettings.Mode.IN;
		PortSettings inLoaded = new PortSettings();
		inLoaded.load(inSaved.save());
		check(helper, inLoaded.mode == PortSettings.Mode.IN, "a saved In port loads In");
		BlockPos placedIn = PORT.east(2);
		helper.runAfterDelay(3, () -> {
			check(helper, port.getController().isPresent(), "the port linked");
			check(helper, helper.getBlockState(PORT).getValue(BlockWarehousePort.MODE) == PortSettings.Mode.OUT, "its block shows Out");
			check(helper, !warehouse.hasInPort(), "an Out port leaves the interfaces as they were");
			helper.setBlock(placedIn, AWAutomationBlocks.WAREHOUSE_PORT.get().defaultBlockState().setValue(BlockWarehousePort.MODE, PortSettings.Mode.IN));
			helper.runAfterDelay(3, () -> {
				TileWarehousePort other = helper.getBlockEntity(placedIn);
				check(helper, other.getSettings().mode == PortSettings.Mode.IN, "a port placed as In takes In: " + other.getSettings().mode);
				check(helper, other.getController().isPresent() && warehouse.hasInPort(), "the warehouse knows it has an In port");
				check(helper, other.handler().getSlots() == 1, "its handler is the In slot");
				helper.succeed();
			});
		});
	}

	/* a storage block that reports what it holds but gives at most 4 per take (as a block whose stock changed under it) */
	private static class StingyStorage implements IWarehouseStorageTile {
		final ItemStack kind = new ItemStack(Items.IRON_INGOT);
		int held = 10;

		@Override
		public int getStorageAdditionSize() {
			return 0;
		}

		@Override
		public void onWarehouseInventoryUpdated(net.shadowmage.ancientwarfare.automation.tile.warehouse2.TileWarehouseBase warehouse) {
		}

		@Override
		public List<WarehouseStorageFilter> getFilters() {
			return new ArrayList<>();
		}

		@Override
		public void setFilters(List<WarehouseStorageFilter> filters) {
		}

		@Override
		public void addItems(ItemQuantityMap map) {
			map.addCount(kind, held);
		}

		@Override
		public int getQuantityStored(ItemStack filter) {
			return ItemStack.isSameItemSameComponents(filter, kind) ? held : 0;
		}

		@Override
		public int getAvailableSpaceFor(ItemStack filter) {
			return 0;
		}

		@Override
		public int extractItem(ItemStack filter, int amount) {
			int given = ItemStack.isSameItemSameComponents(filter, kind) ? Math.min(Math.min(amount, 4), held) : 0;
			held -= given;
			return given;
		}

		@Override
		public int insertItem(ItemStack filter, int amount) {
			return 0;
		}

		@Override
		public void addViewer(ContainerWarehouseStorage containerWarehouseStorage) {
		}

		@Override
		public void removeViewer(ContainerWarehouseStorage containerWarehouseStorage) {
		}

		@Override
		public void handleSlotClick(Player player, ItemStack item, boolean isShiftClick, boolean isRightClick) {
		}

		@Override
		public ItemStack tryAdd(ItemStack stack) {
			return stack;
		}
	}

	/* 4: a storage block gives 4 of the 10 it reported: the warehouse's count goes down by 4, not by 10 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 100)
	public static void portPolishCountFollowsWhatWasGiven(GameTestHelper helper) {
		helper.setBlock(CONTROL, AWAutomationBlocks.WAREHOUSE_CONTROL.get());
		TileWarehouse warehouse = helper.getBlockEntity(CONTROL);
		StingyStorage stingy = new StingyStorage();
		warehouse.addStorageTileForTests(stingy);
		ItemStack iron = new ItemStack(Items.IRON_INGOT);
		check(helper, warehouse.getCountOf(iron) == 10, "the warehouse counts the block's 10: " + warehouse.getCountOf(iron));
		int got = warehouse.decreaseCountOf(iron, 10);
		check(helper, got == 4, "the block gave 4: " + got);
		check(helper, warehouse.getCountOf(iron) == stingy.held, "the count follows what is left in the block: " + warehouse.getCountOf(iron) + " vs " + stingy.held);
		helper.succeed();
	}
}
