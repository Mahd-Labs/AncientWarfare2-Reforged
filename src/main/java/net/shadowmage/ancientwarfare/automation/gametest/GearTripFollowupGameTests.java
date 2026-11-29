package net.shadowmage.ancientwarfare.automation.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.automation.armoury.TileArmoury;
import net.shadowmage.ancientwarfare.automation.block.BlockWarehouseStorage;
import net.shadowmage.ancientwarfare.automation.init.AWAutomationBlocks;
import net.shadowmage.ancientwarfare.automation.tile.warehouse2.TileWarehouse;
import net.shadowmage.ancientwarfare.core.container.ContainerBase;
import net.shadowmage.ancientwarfare.core.network.NetworkHandler;
import net.shadowmage.ancientwarfare.gametest.GameTestSupport;
import net.shadowmage.ancientwarfare.npc.entity.NpcBase;
import net.shadowmage.ancientwarfare.npc.entity.NpcPlayerOwned;
import net.shadowmage.ancientwarfare.npc.init.AWNPCEntities;
import net.shadowmage.ancientwarfare.npc.init.AWNPCItems;
import net.shadowmage.ancientwarfare.npc.orders.UpkeepOrder;

import java.util.UUID;

/*
 * Armoury trips: none while a player has the NPC's screen open; Upgrades switched on is looked at within its spread even
 * while the "no stock" cooldown runs; an unfed NPC with no food to get still makes its trip, one with food eats first.
 * The soldiers lack a helmet the stock does not have, so each check sets the 1200-tick "no stock" cooldown.
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class GearTripFollowupGameTests {
	private static final String TEMPLATE = "automation_empty";
	private static final BlockPos CONTROL = new BlockPos(1, 2, 1);
	private static final BlockPos STORAGE = new BlockPos(3, 2, 3);
	private static final BlockPos ARMOURY = new BlockPos(7, 2, 7);
	private static final BlockPos LARDER = new BlockPos(13, 2, 13);
	/* "within a few seconds": two 100-tick checks and the walk */
	private static final int SOON = 300;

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

	private static Scene scene(GameTestHelper helper, ServerPlayer player, boolean upgrades) {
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
		armoury.setOwner(player);
		warehouse.setOwner(player);
		armoury.getSettings().upgrades = upgrades;
		return new Scene(warehouse, armoury, player);
	}

	/* a soldier with a shield and iron armour but no helmet (the stock has none), holding inHand, fed */
	private static NpcPlayerOwned soldier(GameTestHelper helper, ServerPlayer owner, ItemStack inHand) {
		NpcBase created = AWNPCEntities.createNpc(helper.getLevel(), "combat", "soldier", "");
		if (!(created instanceof NpcPlayerOwned npc)) {
			throw new GameTestAssertException("could not create a soldier");
		}
		npc.setOwner(owner);
		npc.setFoodRemaining(6000);
		Vec3 pos = Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(9, 2, 9)));
		npc.moveTo(pos.x, pos.y, pos.z, 0, 0);
		npc.setHomeAreaAtCurrentPosition();
		npc.setHomeSetByPlayer(true);
		npc.setItemSlot(EquipmentSlot.MAINHAND, inHand);
		npc.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.SHIELD));
		npc.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.IRON_CHESTPLATE));
		npc.setItemSlot(EquipmentSlot.LEGS, new ItemStack(Items.IRON_LEGGINGS));
		npc.setItemSlot(EquipmentSlot.FEET, new ItemStack(Items.IRON_BOOTS));
		helper.getLevel().addFreshEntity(npc);
		return npc;
	}

	/* a chest at LARDER as the NPC's upkeep point, holding bread or nothing */
	private static ChestBlockEntity larder(GameTestHelper helper, NpcPlayerOwned npc, boolean bread) {
		helper.setBlock(LARDER, Blocks.CHEST);
		ChestBlockEntity chest = helper.getBlockEntity(LARDER);
		if (bread) {
			chest.setItem(0, new ItemStack(Items.BREAD, 16));
		}
		ItemStack upkeep = new ItemStack(AWNPCItems.UPKEEP_ORDER.get());
		UpkeepOrder order = UpkeepOrder.getUpkeepOrder(upkeep).orElseThrow();
		check(helper, order.addUpkeepPosition(helper.getLevel(), chest.getBlockPos()), "a chest is a valid upkeep position");
		order.write(upkeep);
		npc.setItemStackToSlot(NpcBase.UPKEEP_SLOT, upkeep);
		check(helper, npc.getUpkeepPoint().isPresent(), "the npc knows its upkeep point");
		return chest;
	}

	private static String state(GameTestHelper helper, NpcPlayerOwned npc) {
		return npc == null ? " [no npc]" : " [hand " + npc.getMainHandItem() + ", food " + npc.getFoodRemaining() + ", tasks " + npc.getAITasks()
				+ ", cooldown " + (npc.armouryCooldownUntil - helper.getLevel().getGameTime()) + ", mark " + npc.gearChanged + "]";
	}

	/*
	 * 1: the sword taken through the soldier's screen, the screen kept open 400 ticks: no trip while it is open (the soldier
	 * does not walk off and close it); closed, it fetches a sword at the next check
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 1200, batch = "gearTripScreen")
	public static void gearTripNotWhileScreenOpen(GameTestHelper helper) {
		if (GameTestSupport.skipMockServerPlayerTestWithEpicFight(helper, "gearTripNotWhileScreenOpen")) {
			return;
		}
		ServerPlayer viewer = helper.makeMockServerPlayerInLevel();
		Scene s = scene(helper, player(helper, "aw_trip1"), false);
		NpcPlayerOwned[] npc = {null};
		ContainerBase[] menu = {null};
		long[] taken = {-1};
		long[] closed = {-1};
		helper.onEachTick(() -> {
			long now = helper.getLevel().getGameTime();
			if (npc[0] == null && s.ready()) {
				s.warehouse.tryAdd(new ItemStack(Items.IRON_SWORD));
				npc[0] = soldier(helper, s.owner, new ItemStack(Items.IRON_SWORD));
			} else if (npc[0] != null && taken[0] < 0 && npc[0].tickCount > 40) {
				viewer.moveTo(npc[0].getX(), npc[0].getY(), npc[0].getZ());
				menu[0] = NetworkHandler.createContainerForTest(NetworkHandler.GUI_NPC_INVENTORY, viewer, npc[0].getId(), 0, 0);
				viewer.containerMenu = menu[0];
				menu[0].clicked(0, 0, ClickType.QUICK_MOVE, viewer);
				check(helper, npc[0].getMainHandItem().isEmpty(), "the screen took the sword: " + npc[0].getMainHandItem());
				taken[0] = now;
			} else if (taken[0] >= 0 && closed[0] < 0) {
				check(helper, npc[0].getMainHandItem().isEmpty(),
						"no trip while the screen is open, " + (now - taken[0]) + " ticks after the take" + state(helper, npc[0]));
				if (now - taken[0] >= 400) {
					menu[0].removed(viewer);
					viewer.containerMenu = viewer.inventoryMenu;
					helper.getLevel().getServer().getPlayerList().remove(viewer);
					closed[0] = now;
				}
			}
		});
		helper.succeedWhen(() -> {
			check(helper, closed[0] >= 0 && npc[0].getMainHandItem().is(Items.IRON_SWORD), "it fetched a sword after the screen closed" + state(helper, npc[0]));
			check(helper, helper.getLevel().getGameTime() - closed[0] <= SOON, "within " + SOON + " ticks of the close");
		});
	}

	/*
	 * 2: Upgrades switched on while the soldier's "no stock" cooldown (an empty helmet slot) has most of its 1200 ticks to
	 * run: its look comes within the spread (200) and a check, not after the cooldown
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 1200)
	public static void gearTripUpgradesOnWithinSpread(GameTestHelper helper) {
		Scene s = scene(helper, player(helper, "aw_trip2"), false);
		NpcPlayerOwned[] npc = {null};
		long[] on = {-1};
		long[] cooldownEnd = {-1};
		helper.onEachTick(() -> {
			long now = helper.getLevel().getGameTime();
			if (npc[0] == null && s.ready()) {
				s.warehouse.tryAdd(new ItemStack(Items.IRON_SWORD));
				npc[0] = soldier(helper, s.owner, new ItemStack(Items.WOODEN_SWORD));
			} else if (npc[0] != null && on[0] < 0 && npc[0].tickCount > 40 && !npc[0].armouryUnreachable
					&& npc[0].armouryCooldownUntil - now > 900) {
				s.armoury.getSettings().upgrades = true;
				s.armoury.upgradesSwitchedOn();
				on[0] = now;
				cooldownEnd[0] = npc[0].armouryCooldownUntil;
			}
		});
		helper.succeedWhen(() -> {
			check(helper, on[0] >= 0, "Upgrades was switched on during the no-stock cooldown" + state(helper, npc[0]));
			check(helper, npc[0].getMainHandItem().is(Items.IRON_SWORD), "it swapped for the iron sword" + state(helper, npc[0]));
			long now = helper.getLevel().getGameTime();
			check(helper, now - on[0] <= net.shadowmage.ancientwarfare.npc.ai.owned.NpcAIPlayerOwnedFetchGear.FIRST_LOOK_SPREAD + SOON, "within the spread and a few seconds of the switch: " + (now - on[0]));
			check(helper, now < cooldownEnd[0], "before the no-stock cooldown ran out");
		});
	}

	/* 3: an unfed soldier without an upkeep point fetches its sword (hunger does not hold it when there is nothing to eat) */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 900)
	public static void gearTripUnfedWithoutUpkeep(GameTestHelper helper) {
		Scene s = scene(helper, player(helper, "aw_trip3"), false);
		NpcPlayerOwned[] npc = {null};
		long[] spawned = {-1};
		helper.onEachTick(() -> {
			if (npc[0] == null && s.ready()) {
				s.warehouse.tryAdd(new ItemStack(Items.IRON_SWORD));
				npc[0] = soldier(helper, s.owner, ItemStack.EMPTY);
				npc[0].setFoodRemaining(0);
				spawned[0] = helper.getLevel().getGameTime();
			}
		});
		helper.succeedWhen(() -> {
			check(helper, npc[0] != null && npc[0].getMainHandItem().is(Items.IRON_SWORD), "the unfed soldier fetched a sword" + state(helper, npc[0]));
			check(helper, helper.getLevel().getGameTime() - spawned[0] <= 2 * SOON, "within " + 2 * SOON + " ticks");
		});
	}

	/* 4: an unfed soldier whose upkeep chest holds no food fetches its sword */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 900)
	public static void gearTripUnfedEmptyUpkeep(GameTestHelper helper) {
		Scene s = scene(helper, player(helper, "aw_trip4"), false);
		NpcPlayerOwned[] npc = {null};
		long[] spawned = {-1};
		helper.onEachTick(() -> {
			if (npc[0] == null && s.ready()) {
				s.warehouse.tryAdd(new ItemStack(Items.IRON_SWORD));
				npc[0] = soldier(helper, s.owner, ItemStack.EMPTY);
				larder(helper, npc[0], false);
				npc[0].setFoodRemaining(0);
				spawned[0] = helper.getLevel().getGameTime();
			}
		});
		helper.succeedWhen(() -> {
			check(helper, npc[0] != null && npc[0].getMainHandItem().is(Items.IRON_SWORD), "the soldier with an empty larder fetched a sword" + state(helper, npc[0]));
			check(helper, npc[0].getFoodRemaining() == 0, "it had nothing to eat");
			check(helper, helper.getLevel().getGameTime() - spawned[0] <= 2 * SOON, "within " + 2 * SOON + " ticks");
		});
	}

	/* 5: an unfed soldier whose upkeep chest holds bread eats first, then fetches its sword */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 1200)
	public static void gearTripUnfedEatsFirst(GameTestHelper helper) {
		Scene s = scene(helper, player(helper, "aw_trip5"), false);
		NpcPlayerOwned[] npc = {null};
		long[] fedAt = {-1};
		long[] armedAt = {-1};
		helper.onEachTick(() -> {
			long now = helper.getLevel().getGameTime();
			if (npc[0] == null && s.ready()) {
				s.warehouse.tryAdd(new ItemStack(Items.IRON_SWORD));
				npc[0] = soldier(helper, s.owner, ItemStack.EMPTY);
				larder(helper, npc[0], true);
				npc[0].setFoodRemaining(0);
			} else if (npc[0] != null) {
				if (fedAt[0] < 0 && npc[0].getFoodRemaining() > 0) {
					fedAt[0] = now;
				}
				if (armedAt[0] < 0 && !npc[0].getMainHandItem().isEmpty()) {
					armedAt[0] = now;
				}
			}
		});
		helper.succeedWhen(() -> {
			check(helper, fedAt[0] >= 0 && armedAt[0] >= 0 && npc[0].getMainHandItem().is(Items.IRON_SWORD), "it ate and fetched a sword" + state(helper, npc[0]));
			check(helper, fedAt[0] <= armedAt[0], "it ate first (fed at " + fedAt[0] + ", armed at " + armedAt[0] + ")");
		});
	}
}
