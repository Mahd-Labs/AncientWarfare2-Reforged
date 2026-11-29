package net.shadowmage.ancientwarfare.automation.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.automation.armoury.ArmouryRules;
import net.shadowmage.ancientwarfare.automation.armoury.ArmourySettings;
import net.shadowmage.ancientwarfare.automation.armoury.TileArmoury;
import net.shadowmage.ancientwarfare.automation.block.BlockWarehouseStorage;
import net.shadowmage.ancientwarfare.automation.init.AWAutomationBlocks;
import net.shadowmage.ancientwarfare.automation.tile.warehouse2.TileWarehouse;
import net.shadowmage.ancientwarfare.automation.tile.warehouse2.TileWarehouseStorage;
import net.shadowmage.ancientwarfare.automation.tile.warehouse2.WarehouseStorageFilter;
import net.shadowmage.ancientwarfare.npc.entity.NpcBase;
import net.shadowmage.ancientwarfare.npc.entity.NpcPlayerOwned;
import net.shadowmage.ancientwarfare.npc.init.AWNPCEntities;

import java.util.List;
import java.util.UUID;

/*
 * Upgrades (default off): a served NPC with Use armoury on swaps a held item for a stocked one that scores strictly
 * higher (durability aside), at most one trip in 12000 ticks; the old item goes into the warehouse.
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class ArmouryUpgradeGameTests {
	private static final String TEMPLATE = "automation_empty";
	private static final BlockPos CONTROL = new BlockPos(1, 2, 1);
	private static final BlockPos STORAGE = new BlockPos(3, 2, 3);
	private static final BlockPos ARMOURY = new BlockPos(7, 2, 7);

	private static void check(GameTestHelper helper, boolean condition, String message) {
		if (!condition) {
			helper.fail(message);
		}
	}

	private static ServerPlayer player(GameTestHelper helper, String name) {
		return net.neoforged.neoforge.common.util.FakePlayerFactory.get(helper.getLevel(),
				new com.mojang.authlib.GameProfile(UUID.nameUUIDFromBytes(name.getBytes(java.nio.charset.StandardCharsets.UTF_8)), name));
	}

	private record Scene(TileWarehouse warehouse, TileArmoury armoury, ServerPlayer owner) {
		boolean ready() {
			return armoury.isLinked() && warehouse.getMaxStorage() > 0;
		}
	}

	private static Scene scene(GameTestHelper helper, String owner, boolean upgrades) {
		for (int x = 0; x < 16; x++) {
			for (int z = 0; z < 16; z++) {
				helper.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
			}
		}
		helper.setBlock(CONTROL, AWAutomationBlocks.WAREHOUSE_CONTROL.get());
		helper.setBlock(STORAGE, AWAutomationBlocks.WAREHOUSE_STORAGE.get().defaultBlockState().setValue(BlockWarehouseStorage.SIZE, BlockWarehouseStorage.Size.SMALL));
		helper.setBlock(ARMOURY, AWAutomationBlocks.ARMOURY.get());
		TileWarehouse warehouse = helper.getBlockEntity(CONTROL);
		warehouse.setBounds(helper.absolutePos(new BlockPos(3, 2, 3)), helper.absolutePos(new BlockPos(9, 2, 9)));
		TileArmoury armoury = helper.getBlockEntity(ARMOURY);
		ServerPlayer player = player(helper, owner);
		armoury.setOwner(player);
		warehouse.setOwner(player);
		armoury.getSettings().upgrades = upgrades;
		return new Scene(warehouse, armoury, player);
	}

	/* a soldier with everything an armoury would fill (shield, iron armour) and inHand, ready to upgrade now */
	private static NpcPlayerOwned soldier(GameTestHelper helper, ServerPlayer owner, int x, int z, ItemStack inHand, boolean add) {
		NpcBase created = AWNPCEntities.createNpc(helper.getLevel(), "combat", "soldier", "");
		if (!(created instanceof NpcPlayerOwned npc)) {
			throw new GameTestAssertException("could not create a soldier");
		}
		npc.setOwner(owner);
		npc.setFoodRemaining(6000);
		Vec3 pos = Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(x, 2, z)));
		npc.moveTo(pos.x, pos.y, pos.z, 0, 0);
		npc.setHomeAreaAtCurrentPosition();
		npc.setHomeSetByPlayer(true);
		npc.setItemSlot(EquipmentSlot.MAINHAND, inHand);
		npc.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.SHIELD));
		npc.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
		npc.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.IRON_CHESTPLATE));
		npc.setItemSlot(EquipmentSlot.LEGS, new ItemStack(Items.IRON_LEGGINGS));
		npc.setItemSlot(EquipmentSlot.FEET, new ItemStack(Items.IRON_BOOTS));
		if (add) {
			helper.getLevel().addFreshEntity(npc);
		} else {
			npc.setNoAi(true);
		}
		return npc;
	}

	/* 1: Upgrades on: a soldier with an iron sword walks there and swaps it for the stocked diamond sword */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 1200)
	public static void armouryUpgradeSwaps(GameTestHelper helper) {
		Scene s = scene(helper, "aw_upgrade1", true);
		NpcPlayerOwned[] soldier = {null};
		helper.onEachTick(() -> {
			if (soldier[0] == null && s.ready()) {
				s.warehouse.tryAdd(new ItemStack(Items.DIAMOND_SWORD));
				soldier[0] = soldier(helper, s.owner, 12, 13, new ItemStack(Items.IRON_SWORD), true);
			}
		});
		helper.succeedWhen(() -> {
			check(helper, soldier[0] != null && soldier[0].getMainHandItem().is(Items.DIAMOND_SWORD), "it holds the diamond sword");
			check(helper, s.warehouse.getCountOf(new ItemStack(Items.IRON_SWORD)) == 1 && s.warehouse.getCountOf(new ItemStack(Items.DIAMOND_SWORD)) == 0, "the iron sword is in the warehouse");
			long since = helper.getLevel().getGameTime() - soldier[0].lastUpgradeTick;
			check(helper, since >= 0 && since < 200, "the trip set its last upgrade time");
		});
	}

	/* 2 and 3: Use armoury off, or Upgrades off (the default): never swapped */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 600)
	public static void armouryUpgradeNotWhenOff(GameTestHelper helper) {
		Scene s = scene(helper, "aw_upgrade2", true);
		check(helper, !new ArmourySettings().upgrades, "Upgrades are off by default");
		NpcPlayerOwned[] soldier = {null};
		long[] start = {-1};
		helper.onEachTick(() -> {
			if (soldier[0] == null && s.ready()) {
				s.warehouse.tryAdd(new ItemStack(Items.DIAMOND_SWORD));
				soldier[0] = soldier(helper, s.owner, 12, 13, new ItemStack(Items.IRON_SWORD), true);
				soldier[0].setUseArmoury(false);
				start[0] = helper.getTick();
				check(helper, ArmouryRules.upgradeFor(soldier[0]) == null, "Use armoury off: no upgrade");
				soldier[0].setUseArmoury(true);
				s.armoury.getSettings().upgrades = false;
				check(helper, ArmouryRules.upgradeFor(soldier[0]) == null, "Upgrades off: no upgrade");
				soldier[0].setUseArmoury(false);
				s.armoury.getSettings().upgrades = true;
			}
		});
		helper.succeedWhen(() -> {
			check(helper, start[0] >= 0 && helper.getTick() - start[0] > 400, "waiting");
			check(helper, soldier[0].getMainHandItem().is(Items.IRON_SWORD) && s.warehouse.getCountOf(new ItemStack(Items.DIAMOND_SWORD)) == 1, "never swapped with Use armoury off");
		});
	}

	/* 4: two soldiers (iron, stone), one diamond sword: one ends with diamond, one with iron; repeated cycles stop swapping */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 200)
	public static void armouryUpgradeNoLoop(GameTestHelper helper) {
		Scene s = scene(helper, "aw_upgrade4", true);
		boolean[] done = {false};
		helper.onEachTick(() -> {
			if (done[0] || !s.ready()) {
				return;
			}
			done[0] = true;
			s.warehouse.tryAdd(new ItemStack(Items.DIAMOND_SWORD));
			NpcPlayerOwned iron = soldier(helper, s.owner, 9, 10, new ItemStack(Items.IRON_SWORD), true);
			NpcPlayerOwned stone = soldier(helper, s.owner, 10, 9, new ItemStack(Items.STONE_SWORD), true);
			int[] perCycle = new int[4];
			for (int cycle = 0; cycle < 4; cycle++) {
				//the stone one first in even cycles, the iron one first in odd: the order must not matter
				List<NpcPlayerOwned> order = cycle % 2 == 0 ? List.of(stone, iron) : List.of(iron, stone);
				for (NpcPlayerOwned npc : order) {
					perCycle[cycle] += ArmouryRules.performUpgrades(s.armoury, npc);
				}
			}
			check(helper, perCycle[2] == 0 && perCycle[3] == 0, "the swaps stop: " + java.util.Arrays.toString(perCycle));
			boolean diamondIron = iron.getMainHandItem().is(Items.DIAMOND_SWORD) && stone.getMainHandItem().is(Items.IRON_SWORD)
					|| stone.getMainHandItem().is(Items.DIAMOND_SWORD) && iron.getMainHandItem().is(Items.IRON_SWORD);
			check(helper, diamondIron && s.warehouse.getCountOf(new ItemStack(Items.STONE_SWORD)) == 1, "one holds diamond, one iron, stone in stock: "
					+ iron.getMainHandItem() + " / " + stone.getMainHandItem());
			for (NpcPlayerOwned npc : List.of(iron, stone)) {
				npc.lastUpgradeTick = helper.getLevel().getGameTime();
			}
			check(helper, iron.getMainHandItem().getCount() == 1 && stone.getMainHandItem().getCount() == 1, "one sword each");
			helper.succeed();
		});
	}

	/* 5: wear never makes an upgrade; with a drop-off armoury the new diamond beats the worn one */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 200)
	public static void armouryUpgradeDurabilityAside(GameTestHelper helper) {
		Scene s = scene(helper, "aw_upgrade5", true);
		boolean[] done = {false};
		helper.onEachTick(() -> {
			if (done[0] || !s.ready()) {
				return;
			}
			done[0] = true;
			ItemStack half = new ItemStack(Items.DIAMOND_SWORD);
			half.setDamageValue(half.getMaxDamage() / 2);
			NpcPlayerOwned npc = soldier(helper, s.owner, 9, 10, half, false);
			s.warehouse.tryAdd(new ItemStack(Items.DIAMOND_SWORD));
			check(helper, ArmouryRules.upgradesFor(s.armoury, npc).isEmpty(), "a new diamond sword for a half-worn one is no upgrade");
			s.warehouse.takeOne(new ItemStack(Items.DIAMOND_SWORD));
			ItemStack worn = new ItemStack(Items.DIAMOND_SWORD);
			worn.setDamageValue(worn.getMaxDamage() - worn.getMaxDamage() * 5 / 100);
			s.warehouse.tryAdd(worn.copy());
			s.warehouse.tryAdd(new ItemStack(Items.DIAMOND_SWORD));
			s.armoury.getSettings().takesWorn = true;
			NpcPlayerOwned empty = soldier(helper, s.owner, 10, 9, ItemStack.EMPTY, false);
			ItemStack best = ArmouryRules.best(s.armoury.getSettings(), s.warehouse, "soldier", "combat", EquipmentSlot.MAINHAND, ArmouryRules.skipWornAt(empty));
			check(helper, best != null && best.getDamageValue() == 0, "with Takes worn on, the new one is chosen: " + best);
			helper.succeed();
		});
	}

	/* 6: no room for the old item (the only storage takes diamond swords only): no swap, both stay where they were */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 200)
	public static void armouryUpgradeNoRoomNoSwap(GameTestHelper helper) {
		Scene s = scene(helper, "aw_upgrade6", true);
		boolean[] done = {false};
		helper.onEachTick(() -> {
			if (done[0] || !s.ready()) {
				return;
			}
			done[0] = true;
			TileWarehouseStorage storage = helper.getBlockEntity(STORAGE);
			storage.setFilters(new java.util.ArrayList<>(List.of(new WarehouseStorageFilter(new ItemStack(Items.DIAMOND_SWORD)))));
			check(helper, s.warehouse.tryAdd(new ItemStack(Items.DIAMOND_SWORD)).isEmpty(), "the diamond sword is stored");
			check(helper, !s.warehouse.tryAdd(new ItemStack(Items.STONE_SWORD)).isEmpty(), "the storage takes no other sword");
			NpcPlayerOwned npc = soldier(helper, s.owner, 9, 10, new ItemStack(Items.IRON_SWORD), false);
			check(helper, !ArmouryRules.upgradesFor(s.armoury, npc).isEmpty(), "the diamond sword would be an upgrade");
			check(helper, ArmouryRules.performUpgrades(s.armoury, npc) == 0, "no swap");
			check(helper, npc.getMainHandItem().is(Items.IRON_SWORD) && s.warehouse.getCountOf(new ItemStack(Items.DIAMOND_SWORD)) == 1, "both stay where they were");
			helper.succeed();
		});
	}

	/* 7: a special sword handed over by a player that scores below the stocked iron sword is swapped, and kept in the warehouse */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 200)
	public static void armouryUpgradeSpecialSwordKept(GameTestHelper helper) {
		Scene s = scene(helper, "aw_upgrade7", true);
		boolean[] done = {false};
		helper.onEachTick(() -> {
			if (done[0] || !s.ready()) {
				return;
			}
			done[0] = true;
			ItemStack special = new ItemStack(Items.WOODEN_SWORD);
			special.set(DataComponents.CUSTOM_NAME, Component.literal("Grandfather's sword"));
			s.warehouse.tryAdd(new ItemStack(Items.IRON_SWORD));
			NpcPlayerOwned npc = soldier(helper, s.owner, 9, 10, special.copy(), false);
			check(helper, ArmouryRules.performUpgrades(s.armoury, npc) == 1 && npc.getMainHandItem().is(Items.IRON_SWORD), "swapped for the iron sword");
			check(helper, s.warehouse.getCountOf(special) == 1, "the special sword is in the warehouse, not lost");
			helper.succeed();
		});
	}

	/* nothing better in stock: the check sets its look time and swaps nothing */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 400)
	public static void armouryUpgradeWaitsWhenNothingBetter(GameTestHelper helper) {
		Scene s = scene(helper, "aw_upgrade8", true);
		NpcPlayerOwned[] soldier = {null};
		long[] start = {-1};
		helper.onEachTick(() -> {
			if (soldier[0] == null && s.ready()) {
				s.warehouse.tryAdd(new ItemStack(Items.STONE_SWORD));
				soldier[0] = soldier(helper, s.owner, 12, 13, new ItemStack(Items.IRON_SWORD), true);
				start[0] = helper.getLevel().getGameTime();
			}
		});
		helper.succeedWhen(() -> {
			check(helper, soldier[0] != null && soldier[0].lastUpgradeTick >= start[0], "the check found nothing better and set the time: " + (soldier[0] == null ? null : soldier[0].lastUpgradeTick - start[0]));
			check(helper, soldier[0].getMainHandItem().is(Items.IRON_SWORD) && s.warehouse.getCountOf(new ItemStack(Items.STONE_SWORD)) == 1, "no swap");
		});
	}

	/* an empty slot the stock cannot fill does not block an upgrade: a soldier without shield or armour, none in stock, swaps its sword */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 1200)
	public static void armouryUpgradeDespiteUnfillableLack(GameTestHelper helper) {
		Scene s = scene(helper, "aw_upgrade9", true);
		NpcPlayerOwned[] soldier = {null};
		helper.onEachTick(() -> {
			if (soldier[0] == null && s.ready()) {
				s.warehouse.tryAdd(new ItemStack(Items.DIAMOND_SWORD));
				soldier[0] = soldier(helper, s.owner, 12, 13, new ItemStack(Items.IRON_SWORD), true);
				for (EquipmentSlot slot : List.of(EquipmentSlot.OFFHAND, EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET)) {
					soldier[0].setItemSlot(slot, ItemStack.EMPTY);
				}
			}
		});
		helper.succeedWhen(() -> {
			check(helper, soldier[0] != null && soldier[0].getMainHandItem().is(Items.DIAMOND_SWORD), "it swapped to the diamond sword although it lacks shield and armour");
			check(helper, s.warehouse.getCountOf(new ItemStack(Items.IRON_SWORD)) == 1, "the iron sword is in the warehouse");
		});
	}
}
