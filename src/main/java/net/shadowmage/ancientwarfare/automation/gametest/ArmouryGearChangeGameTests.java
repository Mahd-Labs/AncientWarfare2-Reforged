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
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.automation.armoury.TileArmoury;
import net.shadowmage.ancientwarfare.automation.block.BlockWarehouseStorage;
import net.shadowmage.ancientwarfare.automation.init.AWAutomationBlocks;
import net.shadowmage.ancientwarfare.automation.tile.warehouse2.TileWarehouse;
import net.shadowmage.ancientwarfare.npc.entity.NpcBase;
import net.shadowmage.ancientwarfare.npc.entity.NpcPlayerOwned;
import net.shadowmage.ancientwarfare.npc.init.AWNPCEntities;

import java.util.UUID;

/*
 * A gear change (the screen, a break, a pickup, a hand-out) makes the NPC's next idle check look at once: a fetch past
 * the "no stock" cooldown, an upgrade past the upgrade interval. The soldiers here lack a helmet the stock does not have,
 * so each check sets the 1200-tick "no stock" cooldown, as for most soldiers in a real base.
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class ArmouryGearChangeGameTests {
	private static final String TEMPLATE = "automation_empty";
	private static final BlockPos CONTROL = new BlockPos(1, 2, 1);
	private static final BlockPos STORAGE = new BlockPos(3, 2, 3);
	private static final BlockPos ARMOURY = new BlockPos(7, 2, 7);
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

	private static Scene scene(GameTestHelper helper, String owner, boolean upgrades) {
		return scene(helper, player(helper, owner), upgrades);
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

	/* a soldier with a shield and iron armour but no helmet (the stock has none), holding inHand */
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

	private static String state(GameTestHelper helper, NpcPlayerOwned npc) {
		return npc == null ? " [no npc]" : " [hand " + npc.getMainHandItem() + ", cooldown " + (npc.armouryCooldownUntil - helper.getLevel().getGameTime())
				+ ", unreachable " + npc.armouryUnreachable + ", mark " + npc.gearChanged + ", gear looks " + npc.gearLooks + "]";
	}

	/* the "no stock" cooldown is running with more than SOON ticks left: a fetch now would have to wait for it */
	private static boolean coolingDown(GameTestHelper helper, NpcPlayerOwned npc) {
		//and the NPC is past its first ticks (changes then are its own gear arriving, not a change to look at)
		return npc.tickCount > 40 && !npc.armouryUnreachable && npc.armouryCooldownUntil - helper.getLevel().getGameTime() > SOON;
	}

	/* 1: the sword taken from an idle soldier through its screen (shift-click): it fetches one within a few seconds */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 900)
	public static void gearTakenByTheScreenFetches(GameTestHelper helper) {
		Scene s = scene(helper, "aw_gear1", false);
		NpcPlayerOwned[] npc = {null};
		long[] taken = {-1};
		helper.onEachTick(() -> {
			if (npc[0] == null && s.ready()) {
				s.warehouse.tryAdd(new ItemStack(Items.IRON_SWORD));
				npc[0] = soldier(helper, s.owner, new ItemStack(Items.IRON_SWORD));
			} else if (npc[0] != null && taken[0] < 0 && coolingDown(helper, npc[0])) {
				ServerPlayer player = player(helper, "aw_gear1");
				player.moveTo(npc[0].getX(), npc[0].getY(), npc[0].getZ());
				net.shadowmage.ancientwarfare.core.container.ContainerBase menu = net.shadowmage.ancientwarfare.core.network.NetworkHandler.createContainerForTest(
						net.shadowmage.ancientwarfare.core.network.NetworkHandler.GUI_NPC_INVENTORY, player, npc[0].getId(), 0, 0);
				player.containerMenu = menu;
				menu.clicked(0, 0, ClickType.QUICK_MOVE, player);
				menu.removed(player);
				player.containerMenu = player.inventoryMenu;
				check(helper, npc[0].getMainHandItem().isEmpty(), "the screen took the sword: " + npc[0].getMainHandItem());
				taken[0] = helper.getLevel().getGameTime();
			}
		});
		helper.succeedWhen(() -> {
			check(helper, taken[0] >= 0 && npc[0].getMainHandItem().is(Items.IRON_SWORD), "it fetched a sword");
			check(helper, helper.getLevel().getGameTime() - taken[0] <= SOON, "within " + SOON + " ticks of the take");
		});
	}

	/* 2: the sword breaks (a fight's last hit): it fetches one at its next idle check */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 900)
	public static void gearBrokenSwordFetches(GameTestHelper helper) {
		Scene s = scene(helper, "aw_gear2", false);
		NpcPlayerOwned[] npc = {null};
		long[] broken = {-1};
		helper.onEachTick(() -> {
			if (npc[0] == null && s.ready()) {
				s.warehouse.tryAdd(new ItemStack(Items.IRON_SWORD));
				ItemStack worn = new ItemStack(Items.STONE_SWORD);
				worn.setDamageValue(worn.getMaxDamage() - 1);
				npc[0] = soldier(helper, s.owner, worn);
			} else if (npc[0] != null && broken[0] < 0 && coolingDown(helper, npc[0])) {
				npc[0].getMainHandItem().hurtAndBreak(1, npc[0], EquipmentSlot.MAINHAND);
				check(helper, npc[0].getMainHandItem().isEmpty(), "the sword broke");
				broken[0] = helper.getLevel().getGameTime();
			}
		});
		helper.succeedWhen(() -> {
			check(helper, broken[0] >= 0, "the sword was broken during the no-stock cooldown" + state(helper, npc[0]));
			check(helper, npc[0].getMainHandItem().is(Items.IRON_SWORD), "it fetched a sword" + state(helper, npc[0]));
			check(helper, helper.getLevel().getGameTime() - broken[0] <= SOON, "within " + SOON + " ticks of the break");
		});
	}

	/* 3: Upgrades on, it looked a moment ago: a worse sword put in its hand is swapped for the stocked better one at once */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 900)
	public static void gearWorseSwordUpgradesAtOnce(GameTestHelper helper) {
		Scene s = scene(helper, "aw_gear3", true);
		NpcPlayerOwned[] npc = {null};
		long[] given = {-1};
		helper.onEachTick(() -> {
			if (npc[0] == null && s.ready()) {
				npc[0] = soldier(helper, s.owner, new ItemStack(Items.DIAMOND_SWORD));
				npc[0].lastUpgradeTick = helper.getLevel().getGameTime();
			} else if (npc[0] != null && given[0] < 0 && helper.getTick() > 120) {
				//the player takes the diamond sword for the stock and hands it a stone one
				s.warehouse.tryAdd(npc[0].getMainHandItem().copy());
				npc[0].setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.STONE_SWORD));
				given[0] = helper.getLevel().getGameTime();
			}
		});
		helper.succeedWhen(() -> {
			check(helper, given[0] >= 0 && npc[0].getMainHandItem().is(Items.DIAMOND_SWORD), "it swapped the stone sword for the diamond one");
			check(helper, helper.getLevel().getGameTime() - given[0] <= SOON, "within " + SOON + " ticks, not after the interval");
			check(helper, s.warehouse.getCountOf(new ItemStack(Items.STONE_SWORD)) == 1, "the stone sword is in the warehouse");
		});
	}

	/* 4: the armoury's own hand-out marks the gear once more: one look answers it, then no more gear looks */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 1200)
	public static void gearHandOutCausesNoLookStorm(GameTestHelper helper) {
		Scene s = scene(helper, "aw_gear4", true);
		NpcPlayerOwned[] npc = {null};
		long[] armed = {-1};
		int[] looksAtArming = {0};
		helper.onEachTick(() -> {
			if (npc[0] == null && s.ready()) {
				s.warehouse.tryAdd(new ItemStack(Items.IRON_SWORD));
				npc[0] = soldier(helper, s.owner, ItemStack.EMPTY);
			} else if (npc[0] != null && armed[0] < 0 && npc[0].getMainHandItem().is(Items.IRON_SWORD)) {
				armed[0] = helper.getLevel().getGameTime();
				looksAtArming[0] = npc[0].gearLooks;
			}
		});
		helper.succeedWhen(() -> {
			check(helper, armed[0] >= 0 && helper.getLevel().getGameTime() - armed[0] >= 700, "700 ticks after the hand-out");
			int after = npc[0].gearLooks - looksAtArming[0];
			check(helper, after <= 1 && !npc[0].gearChanged, "at most one look after the hand-out, mark cleared: " + after + " looks, mark " + npc[0].gearChanged);
		});
	}

	/*
	 * a player in the level (an NPC follows only a player in the level's list), standing at x, z; it owns the scene. A fake
	 * player of its own name, added to the level only: the mock players share one name and identity, so tests that run at
	 * the same time would follow each other's
	 */
	private static ServerPlayer leader(GameTestHelper helper, String name, int x, int z) {
		ServerPlayer player = player(helper, name);
		Vec3 at = Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(x, 2, z)));
		player.moveTo(at.x, at.y, at.z, 0, 0);
		helper.getLevel().addNewPlayer(player);
		return player;
	}

	private static void gone(GameTestHelper helper, ServerPlayer leader) {
		if (helper.getLevel().players().contains(leader)) {
			helper.getLevel().removePlayerImmediately(leader, net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);
		}
	}

	private static void done(GameTestHelper helper, ServerPlayer leader) {
		gone(helper, leader);
		helper.succeed();
	}

	/* fails the test, taking its player out of the level first */
	private static void failWith(GameTestHelper helper, ServerPlayer leader, String message) {
		gone(helper, leader);
		helper.fail(message);
	}

	/* 5: a following soldier whose sword is taken beside the armoury fetches one and follows the same player again */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 900, batch = "gearFollow5")
	public static void gearFollowingSoldierFetchesAndFollowsAgain(GameTestHelper helper) {
		ServerPlayer lead = leader(helper, "aw_gear5", 12, 12);
		Scene s = scene(helper, lead, false);
		NpcPlayerOwned[] npc = {null};
		long[] taken = {-1};
		long[] armed = {-1};
		helper.onEachTick(() -> {
			if (helper.getTick() > 880) {
				failWith(helper, lead, "out of time" + state(helper, npc[0]));
			} else if (npc[0] == null && s.ready()) {
				s.warehouse.tryAdd(new ItemStack(Items.IRON_SWORD));
				npc[0] = soldier(helper, lead, new ItemStack(Items.IRON_SWORD));
				npc[0].setFollowingEntity(lead);
				if (npc[0].getFollowingEntity() != lead) {
					failWith(helper, lead, "it follows the player");
				}
			} else if (npc[0] != null && taken[0] < 0 && npc[0].tickCount > 60) {
				npc[0].setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
				taken[0] = helper.getLevel().getGameTime();
			} else if (taken[0] >= 0 && armed[0] < 0 && npc[0].getMainHandItem().is(Items.IRON_SWORD)) {
				armed[0] = helper.getLevel().getGameTime();
				if (armed[0] - taken[0] > SOON) {
					failWith(helper, lead, "it fetched a sword within " + SOON + " ticks while following: " + (armed[0] - taken[0]));
				}
			} else if (armed[0] >= 0 && npc[0].distanceTo(lead) < 5 && npc[0].getFollowingEntity() == lead) {
				done(helper, lead);
			} else if (taken[0] >= 0 && helper.getLevel().getGameTime() - taken[0] > 700) {
				failWith(helper, lead, "fetched and back beside the same player: armed " + armed[0] + ", distance " + npc[0].distanceTo(lead) + state(helper, npc[0]));
			}
		});
	}

	/* 6: out of the armoury's range it keeps following with an empty hand; once in range, it fetches */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 1400, batch = "gearFollow6")
	public static void gearFollowingOutOfRangeFetchesInRange(GameTestHelper helper) {
		ServerPlayer lead = leader(helper, "aw_gear6", 13, 13);
		Scene s = scene(helper, lead, false);
		NpcPlayerOwned[] npc = {null};
		long[] taken = {-1};
		long[] moved = {-1};
		helper.onEachTick(() -> {
			if (helper.getTick() > 1380) {
				failWith(helper, lead, "out of time" + state(helper, npc[0]));
			} else if (npc[0] == null && s.ready()) {
				s.armoury.getSettings().range = 5;
				s.warehouse.tryAdd(new ItemStack(Items.IRON_SWORD));
				npc[0] = soldier(helper, lead, new ItemStack(Items.IRON_SWORD));
				Vec3 near = Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(12, 2, 12)));
				npc[0].moveTo(near.x, near.y, near.z);
				npc[0].setFollowingEntity(lead);
			} else if (npc[0] != null && taken[0] < 0 && npc[0].tickCount > 60) {
				npc[0].setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
				taken[0] = helper.getLevel().getGameTime();
			} else if (taken[0] >= 0 && moved[0] < 0 && helper.getLevel().getGameTime() - taken[0] >= 300) {
				if (!npc[0].isAlive() || !npc[0].getMainHandItem().isEmpty() || npc[0].distanceTo(lead) >= 6) {
					failWith(helper, lead, "out of range it should keep following with an empty hand: hand " + npc[0].getMainHandItem() + ", distance " + npc[0].distanceTo(lead));
					return;
				}
				//it comes into range: the armoury's range grows to reach it where it stands beside the player
				s.armoury.getSettings().range = 32;
				moved[0] = helper.getLevel().getGameTime();
			} else if (moved[0] >= 0 && npc[0].getMainHandItem().is(Items.IRON_SWORD) && npc[0].getFollowingEntity() == lead) {
				done(helper, lead);
			} else if (moved[0] >= 0 && helper.getLevel().getGameTime() - moved[0] > 500) {
				failWith(helper, lead, "in range: it fetched a sword" + state(helper, npc[0]) + " [alive " + npc[0].isAlive() + ", following " + (npc[0].getFollowingEntity() == lead) + "]");
			}
		});
	}

	/* 7: a following soldier with a target does not leave the fight for the armoury */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 600, batch = "gearFollow7")
	public static void gearFollowingInAFightStays(GameTestHelper helper) {
		ServerPlayer lead = leader(helper, "aw_gear7", 12, 12);
		Scene s = scene(helper, lead, false);
		NpcPlayerOwned[] npc = {null};
		net.minecraft.world.entity.monster.Zombie[] enemy = {null};
		long[] taken = {-1};
		helper.onEachTick(() -> {
			if (helper.getTick() > 580) {
				failWith(helper, lead, "out of time" + state(helper, npc[0]));
			} else if (npc[0] == null && s.ready()) {
				s.warehouse.tryAdd(new ItemStack(Items.IRON_SWORD));
				npc[0] = soldier(helper, lead, new ItemStack(Items.IRON_SWORD));
				npc[0].setFollowingEntity(lead);
			} else if (npc[0] != null && taken[0] < 0 && npc[0].tickCount > 60) {
				enemy[0] = helper.spawn(net.minecraft.world.entity.EntityType.ZOMBIE, new BlockPos(12, 2, 10));
				enemy[0].setNoAi(true);
				enemy[0].setInvulnerable(true);
				npc[0].setTarget(enemy[0]);
				npc[0].setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
				taken[0] = helper.getLevel().getGameTime();
			} else if (taken[0] >= 0) {
				if (!npc[0].getMainHandItem().isEmpty()) {
					failWith(helper, lead, "it left the fight for a sword");
					return;
				}
				if (helper.getLevel().getGameTime() - taken[0] >= 400) {
					enemy[0].discard();
					done(helper, lead);
				}
			}
		});
	}

	/* 8: a soldier that cannot move when its trip starts is not marked "can't reach"; able to move, it fetches */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 1000)
	public static void gearHeldStillIsNotUnreachable(GameTestHelper helper) {
		Scene s = scene(helper, "aw_gear8", false);
		NpcPlayerOwned[] npc = {null};
		long[] freed = {-1};
		helper.onEachTick(() -> {
			if (npc[0] == null && s.ready()) {
				s.warehouse.tryAdd(new ItemStack(Items.IRON_SWORD));
				npc[0] = soldier(helper, s.owner, ItemStack.EMPTY);
				npc[0].moveTo(npc[0].getX() + 4, npc[0].getY(), npc[0].getZ() + 4);
				npc[0].addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN, 400, 255));
			} else if (npc[0] != null && freed[0] < 0 && npc[0].tickCount > 420) {
				check(helper, !npc[0].armouryUnreachable, "held still 400 ticks: not marked can't reach" + state(helper, npc[0]));
				npc[0].removeAllEffects();
				freed[0] = helper.getLevel().getGameTime();
			}
		});
		helper.succeedWhen(() -> {
			check(helper, freed[0] >= 0 && npc[0].getMainHandItem().is(Items.IRON_SWORD), "free again, it fetched a sword" + state(helper, npc[0]));
			check(helper, helper.getLevel().getGameTime() - freed[0] <= SOON + 200, "soon after it could move");
		});
	}

	/*
	 * 9: walled in, "can't reach" waits 200 ticks, then 600, then 1200 (2 min is the ceiling); the wall opened and its gear
	 * changed (a helmet put on), it goes at once and fetches
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 3400)
	public static void gearWalledInBacksOff(GameTestHelper helper) {
		Scene s = scene(helper, "aw_gear9", false);
		BlockPos at = new BlockPos(12, 2, 12);
		NpcPlayerOwned[] npc = {null};
		java.util.List<Long> waits = new java.util.ArrayList<>();
		boolean[] was = {false};
		long[] opened = {-1};
		java.util.List<String> after = new java.util.ArrayList<>();
		helper.onEachTick(() -> {
			long now = helper.getLevel().getGameTime();
			if (npc[0] == null && s.ready()) {
				s.warehouse.tryAdd(new ItemStack(Items.IRON_SWORD));
				for (int dx = -1; dx <= 1; dx++) {
					for (int dz = -1; dz <= 1; dz++) {
						if (dx != 0 || dz != 0) {
							helper.setBlock(at.offset(dx, 0, dz), Blocks.STONE);
							helper.setBlock(at.offset(dx, 1, dz), Blocks.STONE);
						}
					}
				}
				npc[0] = soldier(helper, s.owner, ItemStack.EMPTY);
				Vec3 c = Vec3.atBottomCenterOf(helper.absolutePos(at));
				npc[0].moveTo(c.x, c.y, c.z);
			} else if (opened[0] >= 0 && (now - opened[0] == 5 || now - opened[0] == 150 || now - opened[0] == 300)) {
				after.add((now - opened[0]) + ":" + state(helper, npc[0]) + " strikes " + npc[0].unreachableStrikes);
			} else if (npc[0] != null && opened[0] < 0) {
				boolean unreachable = npc[0].armouryUnreachable && npc[0].armouryCooldownUntil > now;
				if (unreachable && !was[0]) {
					waits.add(npc[0].armouryCooldownUntil - now);
				}
				was[0] = unreachable;
				if (waits.size() >= 3) {
					long[] expected = {200, 600, 1200};
					for (int i = 0; i < 3; i++) {
						check(helper, Math.abs(waits.get(i) - expected[i]) <= 5, "the waits grow 200, 600, 1200: " + waits);
					}
					for (int dx = -1; dx <= 1; dx++) {
						for (int dz = -1; dz <= 1; dz++) {
							helper.setBlock(at.offset(dx, 0, dz), Blocks.AIR);
							helper.setBlock(at.offset(dx, 1, dz), Blocks.AIR);
						}
					}
					npc[0].setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.LEATHER_HELMET));
					opened[0] = now;
				}
			}
		});
		helper.succeedWhen(() -> {
			check(helper, opened[0] >= 0 && npc[0].getMainHandItem().is(Items.IRON_SWORD), "opened, it fetched a sword; waits " + waits + state(helper, npc[0]));
			long took = helper.getLevel().getGameTime() - opened[0];
			check(helper, took <= 600, "at once after the wall was opened and its gear changed (not after its 2400-tick wait): " + took + " " + after);
		});
	}

	/*
	 * 10: cost: a following soldier with an empty main hand and nothing in stock looks at the stock at most once per check
	 * interval (here: once, then the "no stock" wait), and never scans for enemies, over 400 ticks
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 700, batch = "gearFollow10")
	public static void gearFollowingWithoutStockLooksRarely(GameTestHelper helper) {
		ServerPlayer lead = leader(helper, "aw_gear10", 12, 12);
		Scene s = scene(helper, lead, false);
		NpcPlayerOwned[] npc = {null};
		long[] taken = {-1};
		int[] looks = {0};
		int[] scans = {0};
		helper.onEachTick(() -> {
			long now = helper.getLevel().getGameTime();
			if (helper.getTick() > 680) {
				failWith(helper, lead, "out of time" + state(helper, npc[0]));
			} else if (npc[0] == null && s.ready()) {
				npc[0] = soldier(helper, lead, new ItemStack(Items.IRON_SWORD));
				npc[0].setFollowingEntity(lead);
			} else if (npc[0] != null && taken[0] < 0 && npc[0].tickCount > 60) {
				npc[0].setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
				taken[0] = now;
				looks[0] = npc[0].followFetchLooks;
				scans[0] = npc[0].enemyScans;
			} else if (taken[0] >= 0 && now - taken[0] >= 400) {
				int l = npc[0].followFetchLooks - looks[0];
				int e = npc[0].enemyScans - scans[0];
				if (l > 400 / net.shadowmage.ancientwarfare.npc.ai.owned.NpcAIPlayerOwnedFetchGear.CHECK_INTERVAL + 1 || e > 0 || !npc[0].getMainHandItem().isEmpty()) {
					failWith(helper, lead, "over 400 ticks: " + l + " stock looks (at most 5), " + e + " enemy scans (none), hand " + npc[0].getMainHandItem());
				} else {
					done(helper, lead);
				}
			}
		});
	}
}
