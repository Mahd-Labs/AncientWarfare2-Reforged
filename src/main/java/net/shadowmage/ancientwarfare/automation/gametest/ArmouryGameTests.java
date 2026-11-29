package net.shadowmage.ancientwarfare.automation.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.scores.PlayerTeam;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.automation.armoury.ArmouryRules;
import net.shadowmage.ancientwarfare.automation.armoury.TileArmoury;
import net.shadowmage.ancientwarfare.automation.block.BlockWarehouseStorage;
import net.shadowmage.ancientwarfare.automation.container.ContainerArmoury;
import net.shadowmage.ancientwarfare.automation.init.AWAutomationBlocks;
import net.shadowmage.ancientwarfare.automation.tile.warehouse2.TileWarehouse;
import net.shadowmage.ancientwarfare.core.network.NetworkHandler;
import net.shadowmage.ancientwarfare.npc.ai.owned.NpcAIPlayerOwnedFetchGear;
import net.shadowmage.ancientwarfare.npc.container.ContainerNpcInventory;
import net.shadowmage.ancientwarfare.npc.entity.NpcBase;
import net.shadowmage.ancientwarfare.npc.entity.NpcPlayerOwned;
import net.shadowmage.ancientwarfare.npc.init.AWNPCEntities;

import java.util.List;
import java.util.UUID;

/*
 * The armoury block: linked to a warehouse, it hands gear to its owner's NPCs in range, who walk there and take the
 * best stored item for each empty slot (free: no worker energy); the per-NPC "Use armoury" switch.
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class ArmouryGameTests {
	private static final String TEMPLATE = "automation_empty";
	private static final BlockPos CONTROL = new BlockPos(1, 2, 1);
	private static final BlockPos STORAGE = new BlockPos(3, 2, 3);
	private static final BlockPos ARMOURY = new BlockPos(7, 2, 7);

	private static void check(GameTestHelper helper, boolean condition, String message) {
		if (!condition) {
			helper.fail(message);
		}
	}

	private static void floor(GameTestHelper helper) {
		for (int x = 0; x < 16; x++) {
			for (int z = 0; z < 16; z++) {
				helper.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
				//a rim two blocks high on the edge: an NPC that wanders off the raised floor cannot climb back
				if (x == 0 || x == 15 || z == 0 || z == 15) {
					helper.setBlock(new BlockPos(x, 2, z), Blocks.STONE);
					helper.setBlock(new BlockPos(x, 3, z), Blocks.STONE);
				}
			}
		}
	}

	private static ServerPlayer player(GameTestHelper helper, String name) {
		return net.neoforged.neoforge.common.util.FakePlayerFactory.get(helper.getLevel(),
				new com.mojang.authlib.GameProfile(UUID.nameUUIDFromBytes(name.getBytes(java.nio.charset.StandardCharsets.UTF_8)), name));
	}

	private record Scene(TileWarehouse warehouse, TileArmoury armoury, ServerPlayer owner) {}

	/* a warehouse (control, one storage block) with an armoury in its work area, all owned by owner */
	private static Scene scene(GameTestHelper helper, String owner) {
		floor(helper);
		helper.setBlock(CONTROL, AWAutomationBlocks.WAREHOUSE_CONTROL.get());
		helper.setBlock(STORAGE, AWAutomationBlocks.WAREHOUSE_STORAGE.get().defaultBlockState().setValue(BlockWarehouseStorage.SIZE, BlockWarehouseStorage.Size.SMALL));
		helper.setBlock(ARMOURY, AWAutomationBlocks.ARMOURY.get());
		TileWarehouse warehouse = helper.getBlockEntity(CONTROL);
		warehouse.setBounds(helper.absolutePos(new BlockPos(3, 2, 3)), helper.absolutePos(new BlockPos(9, 2, 9)));
		TileArmoury armoury = helper.getBlockEntity(ARMOURY);
		ServerPlayer player = player(helper, owner);
		armoury.setOwner(player);
		warehouse.setOwner(player);
		return new Scene(warehouse, armoury, player);
	}

	private static boolean ready(Scene s) {
		return s.armoury.isLinked() && s.warehouse.getMaxStorage() > 0;
	}

	private static void stock(Scene s, ItemStack... stacks) {
		for (ItemStack stack : stacks) {
			ItemStack left = s.warehouse.tryAdd(stack.copy());
			if (!left.isEmpty()) {
				throw new GameTestAssertException("the warehouse did not take " + stack);
			}
		}
	}

	private static <T extends NpcPlayerOwned> T npc(GameTestHelper helper, String type, String sub, ServerPlayer owner, int x, int z, boolean add) {
		NpcBase created = AWNPCEntities.createNpc(helper.getLevel(), type, sub, "");
		if (!(created instanceof NpcPlayerOwned npc)) {
			throw new GameTestAssertException("could not create " + type + " " + sub);
		}
		npc.setOwner(owner);
		npc.setFoodRemaining(6000);
		Vec3 pos = Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(x, 2, z)));
		npc.moveTo(pos.x, pos.y, pos.z, 0, 0);
		npc.setHomeAreaAtCurrentPosition();
		npc.setHomeSetByPlayer(true);
		if (add) {
			helper.getLevel().addFreshEntity(npc);
		}
		@SuppressWarnings("unchecked")
		T t = (T) npc;
		return t;
	}

	private static ItemStack enchanted(GameTestHelper helper, net.minecraft.world.item.Item item, net.minecraft.resources.ResourceKey<Enchantment> key, int level) {
		ItemStack stack = new ItemStack(item);
		Holder<Enchantment> holder = helper.getLevel().registryAccess().registryOrThrow(Registries.ENCHANTMENT).getHolderOrThrow(key);
		stack.enchant(holder, level);
		return stack;
	}

	private static ContainerArmoury.Row row(TileArmoury armoury, NpcBase npc) {
		return ContainerArmoury.rowsFor(armoury).stream().filter(r -> r.entityId == npc.getId()).findFirst().orElse(null);
	}

	/* what an NPC that did not fetch is doing, for the failure message */
	private static String state(GameTestHelper helper, NpcPlayerOwned npc, Scene s) {
		StringBuilder goals = new StringBuilder();
		npc.goalSelector.getAvailableGoals().stream().filter(net.minecraft.world.entity.ai.goal.WrappedGoal::isRunning)
				.forEach(g -> goals.append(g.getGoal().getClass().getSimpleName()).append(' '));
		return " [use " + npc.getUseArmoury() + ", mayGo " + NpcAIPlayerOwnedFetchGear.mayGo(npc) + ", cooldown " + (npc.armouryCooldownUntil < 0 ? -1 : npc.armouryCooldownUntil - helper.getLevel().getGameTime())
				+ ", unreachable " + npc.armouryUnreachable + ", serves " + ArmouryRules.serves(s.armoury, npc) + ", toVisit " + (NpcAIPlayerOwnedFetchGear.armouryToVisit(npc) != null)
				+ ", distance " + (int) Math.sqrt(npc.distanceToSqr(s.armoury.getBlockPos().getCenter())) + ", stock " + s.warehouse.getCountOf(new ItemStack(Items.BOW))
				+ ", at " + helper.relativePos(npc.blockPosition()).toShortString() + ", goals " + goals.toString().trim() + "]";
	}

	/* 1: an archer with an empty hand walks to the armoury and holds the bow; the stock drops by 1, no energy is used */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 1200)
	public static void armouryArcherFetchesBow(GameTestHelper helper) {
		Scene s = scene(helper, "aw_armoury1");
		NpcPlayerOwned[] archer = {null};
		double[] energy = {0};
		helper.onEachTick(() -> {
			if (archer[0] == null && ready(s)) {
				stock(s, new ItemStack(Items.BOW));
				energy[0] = s.warehouse.getTorqueStored(null);
				archer[0] = npc(helper, "combat", "archer", s.owner, 12, 13, true);
			}
		});
		helper.succeedWhen(() -> {
			check(helper, archer[0] != null && archer[0].getMainHandItem().is(Items.BOW), "the archer holds the bow");
			check(helper, s.warehouse.getCountOf(new ItemStack(Items.BOW)) == 0, "the warehouse has one bow less");
			check(helper, s.warehouse.getTorqueStored(null) == energy[0], "no worker energy used");
		});
	}

	/* 2: the best bow: Power III over plain; a damaged Power III still over a new plain one */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 200)
	public static void armouryBestBowNoMatterWhat(GameTestHelper helper) {
		Scene s = scene(helper, "aw_armoury2");
		boolean[] done = {false};
		helper.onEachTick(() -> {
			if (done[0] || !ready(s)) {
				return;
			}
			done[0] = true;
			ItemStack power = enchanted(helper, Items.BOW, Enchantments.POWER, 3);
			stock(s, new ItemStack(Items.BOW), power);
			ItemStack best = ArmouryRules.best(s.armoury.getSettings(), s.warehouse, "archer", "combat", EquipmentSlot.MAINHAND);
			check(helper, best != null && ItemStack.isSameItemSameComponents(best, power), "Power III is chosen: " + best);
			s.warehouse.takeOne(power);
			ItemStack worn = power.copy();
			worn.setDamageValue(worn.getMaxDamage() - 5);
			stock(s, worn);
			best = ArmouryRules.best(s.armoury.getSettings(), s.warehouse, "archer", "combat", EquipmentSlot.MAINHAND);
			check(helper, best != null && ItemStack.isSameItemSameComponents(best, worn), "the worn Power III beats a new plain bow: " + best);
			helper.succeed();
		});
	}

	/* 3: a soldier takes a sword, a shield and the best chestplate; an archer never takes a shield */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 1200)
	public static void armourySoldierTakesSwordShieldBestChest(GameTestHelper helper) {
		Scene s = scene(helper, "aw_armoury3");
		NpcPlayerOwned[] soldier = {null};
		helper.onEachTick(() -> {
			if (soldier[0] == null && ready(s)) {
				stock(s, new ItemStack(Items.IRON_SWORD), new ItemStack(Items.SHIELD), new ItemStack(Items.IRON_CHESTPLATE), new ItemStack(Items.DIAMOND_CHESTPLATE));
				soldier[0] = npc(helper, "combat", "soldier", s.owner, 12, 13, true);
				NpcPlayerOwned archer = npc(helper, "combat", "archer", s.owner, 13, 13, false);
				check(helper, !ArmouryRules.neededSlots(s.armoury.getSettings(), archer).contains(EquipmentSlot.OFFHAND), "an archer never needs a shield");
				check(helper, ArmouryRules.neededSlots(s.armoury.getSettings(), soldier[0]).contains(EquipmentSlot.OFFHAND), "a soldier needs a shield");
			}
		});
		helper.succeedWhen(() -> {
			check(helper, soldier[0] != null && soldier[0].getMainHandItem().is(Items.IRON_SWORD), "the soldier holds the sword");
			check(helper, soldier[0].getOffhandItem().is(Items.SHIELD), "and the shield");
			check(helper, soldier[0].getItemBySlot(EquipmentSlot.CHEST).is(Items.DIAMOND_CHESTPLATE), "and the diamond chestplate");
			check(helper, s.warehouse.getCountOf(new ItemStack(Items.IRON_CHESTPLATE)) == 1, "the iron chestplate stays");
		});
	}

	/* 4: a filled slot is never replaced, even by a better item */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 600)
	public static void armouryNeverReplacesFilledSlot(GameTestHelper helper) {
		Scene s = scene(helper, "aw_armoury4");
		NpcPlayerOwned[] archer = {null};
		long[] start = {-1};
		helper.onEachTick(() -> {
			if (archer[0] == null && ready(s)) {
				stock(s, enchanted(helper, Items.BOW, Enchantments.POWER, 5));
				archer[0] = npc(helper, "combat", "archer", s.owner, 12, 13, true);
				archer[0].setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.BOW));
				start[0] = helper.getTick();
				check(helper, ArmouryRules.neededSlots(s.armoury.getSettings(), archer[0]).stream().noneMatch(sl -> sl == EquipmentSlot.MAINHAND), "a filled hand is not needed");
			}
		});
		helper.succeedWhen(() -> {
			check(helper, start[0] >= 0 && helper.getTick() - start[0] > 400, "waiting");
			check(helper, archer[0].getMainHandItem().is(Items.BOW) && archer[0].getMainHandItem().getEnchantments().isEmpty(), "the plain bow stays in its hand");
			check(helper, s.warehouse.getCountOf(enchanted(helper, Items.BOW, Enchantments.POWER, 5)) == 1, "the Power V bow stays in stock");
		});
	}

	/* 5: who is served: not 40 blocks away, not another owner's NPC; a team member's NPC is */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 200)
	public static void armouryServesOwnTeamInRange(GameTestHelper helper) {
		Scene s = scene(helper, "aw_armoury5");
		boolean[] done = {false};
		helper.onEachTick(() -> {
			if (done[0] || !ready(s)) {
				return;
			}
			done[0] = true;
			NpcPlayerOwned far = npc(helper, "combat", "soldier", s.owner, 47, 7, false);
			check(helper, !ArmouryRules.serves(s.armoury, far), "a tier-1 soldier 40 blocks away is not served");
			NpcPlayerOwned near = npc(helper, "combat", "soldier", s.owner, 12, 7, false);
			check(helper, ArmouryRules.serves(s.armoury, near), "a soldier 5 blocks away is served");
			ServerPlayer stranger = player(helper, "aw_armoury5_other");
			NpcPlayerOwned other = npc(helper, "combat", "soldier", stranger, 12, 8, false);
			check(helper, !ArmouryRules.serves(s.armoury, other), "another owner's NPC is not served");
			ServerPlayer mate = player(helper, "aw_armoury5_mate");
			net.minecraft.world.scores.Scoreboard board = helper.getLevel().getScoreboard();
			PlayerTeam team = board.getPlayerTeam("aw_armoury5") != null ? board.getPlayerTeam("aw_armoury5") : board.addPlayerTeam("aw_armoury5");
			board.addPlayerToTeam(s.owner.getScoreboardName(), team);
			board.addPlayerToTeam(mate.getScoreboardName(), team);
			try {
				NpcPlayerOwned mates = npc(helper, "combat", "soldier", mate, 12, 9, false);
				check(helper, ArmouryRules.serves(s.armoury, mates), "a team member's NPC is served");
			} finally {
				board.removePlayerTeam(team);
			}
			helper.succeed();
		});
	}

	/* 6: an NPC fighting, following or hungry does not go */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 200, batch = "armouryNotWhileBusy")
	public static void armouryNotWhileBusy(GameTestHelper helper) {
		if (net.shadowmage.ancientwarfare.gametest.GameTestSupport.skipMockServerPlayerTestWithEpicFight(helper, "armouryNotWhileBusy")) {
			return;
		}
		Scene s = scene(helper, "aw_armoury6");
		//following needs a player in the level (an NPC follows a player it can find); a mock player owns this NPC
		@SuppressWarnings("removal")
		ServerPlayer present = helper.makeMockServerPlayerInLevel();
		NpcPlayerOwned npc = npc(helper, "combat", "soldier", present, 12, 7, true);
		npc.setNoAi(true);
		check(helper, NpcAIPlayerOwnedFetchGear.mayGo(npc), "idle, it may go");
		Zombie zombie = new Zombie(EntityType.ZOMBIE, helper.getLevel());
		npc.setTarget(zombie);
		check(helper, !NpcAIPlayerOwnedFetchGear.mayGo(npc), "fighting, it does not go");
		npc.setTarget(null);
		try {
			npc.setFollowingEntity(present);
			check(helper, !NpcAIPlayerOwnedFetchGear.mayGo(npc), "following, it does not go");
			npc.clearFollowingEntity();
			npc.setFoodRemaining(0);
			check(helper, NpcAIPlayerOwnedFetchGear.mayGo(npc), "hungry with nothing to eat (no upkeep point), it goes");
			BlockPos larderPos = new BlockPos(13, 2, 13);
			helper.setBlock(larderPos, Blocks.CHEST);
			net.minecraft.world.level.block.entity.ChestBlockEntity larder = helper.getBlockEntity(larderPos);
			larder.setItem(0, new ItemStack(Items.BREAD, 4));
			ItemStack upkeep = new ItemStack(net.shadowmage.ancientwarfare.npc.init.AWNPCItems.UPKEEP_ORDER.get());
			net.shadowmage.ancientwarfare.npc.orders.UpkeepOrder order = net.shadowmage.ancientwarfare.npc.orders.UpkeepOrder.getUpkeepOrder(upkeep).orElseThrow();
			check(helper, order.addUpkeepPosition(helper.getLevel(), larder.getBlockPos()), "a chest is a valid upkeep position");
			order.write(upkeep);
			npc.setItemStackToSlot(net.shadowmage.ancientwarfare.npc.entity.NpcBase.UPKEEP_SLOT, upkeep);
			check(helper, !NpcAIPlayerOwnedFetchGear.mayGo(npc), "hungry with food at its upkeep point, it eats first and does not go");
		} finally {
			//mock players share one name: one left in the list breaks later tests that look a player up by name
			helper.getLevel().getServer().getPlayerList().remove(present);
		}
		helper.succeed();
	}

	/* 7: a walled-in armoury: after 3 failed paths the NPC stops trying for a while (200 ticks, growing to 2400); its row says unreachable */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 1400)
	public static void armouryUnreachableWaits(GameTestHelper helper) {
		Scene s = scene(helper, "aw_armoury7");
		for (int x = 5; x <= 9; x++) {
			for (int z = 5; z <= 9; z++) {
				for (int y = 2; y <= 3; y++) {
					if (x != ARMOURY.getX() || z != ARMOURY.getZ() || y != 2) {
						helper.setBlock(new BlockPos(x, y, z), Blocks.STONE);
					}
				}
			}
		}
		NpcPlayerOwned[] archer = {null};
		helper.onEachTick(() -> {
			if (archer[0] == null && ready(s)) {
				stock(s, new ItemStack(Items.BOW));
				archer[0] = npc(helper, "combat", "archer", s.owner, 2, 13, true);
			}
		});
		helper.succeedWhen(() -> {
			check(helper, archer[0] != null && archer[0].armouryUnreachable, "the archer gave up");
			long left = archer[0].armouryCooldownUntil - helper.getLevel().getGameTime();
			check(helper, left > 0 && left <= 2400, "it waits (200 ticks at first, growing to 2400): " + left);
			ContainerArmoury.Row row = row(s.armoury, archer[0]);
			check(helper, row != null && row.status == ArmouryRules.Status.UNREACHABLE, "its row says unreachable: " + (row == null ? null : row.status));
			check(helper, archer[0].getMainHandItem().isEmpty(), "no bow");
		});
	}

	/* 8: an armoury not linked to a warehouse serves nobody */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 200)
	public static void armouryUnlinkedServesNobody(GameTestHelper helper) {
		floor(helper);
		helper.setBlock(ARMOURY, AWAutomationBlocks.ARMOURY.get());
		TileArmoury armoury = helper.getBlockEntity(ARMOURY);
		ServerPlayer owner = player(helper, "aw_armoury8");
		armoury.setOwner(owner);
		NpcPlayerOwned archer = npc(helper, "combat", "archer", owner, 10, 10, true);
		helper.runAfterDelay(60, () -> {
			check(helper, !armoury.isLinked(), "not linked");
			check(helper, NpcAIPlayerOwnedFetchGear.armouryToVisit(archer) == null, "no armoury to visit");
			CompoundTag data = ContainerArmoury.dataFor(armoury);
			check(helper, !data.getBoolean("linked") && data.getList("rows", 10).isEmpty(), "the screen says not linked, no rows");
			helper.succeed();
		});
	}

	/* 9: a storage block broken while the NPC walks: takeOne finds nothing, the slot stays empty, the status is LACKS */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 1200)
	public static void armouryStockGoneOnArrival(GameTestHelper helper) {
		Scene s = scene(helper, "aw_armoury9");
		NpcPlayerOwned[] archer = {null};
		boolean[] broken = {false};
		helper.onEachTick(() -> {
			if (archer[0] == null && ready(s)) {
				stock(s, new ItemStack(Items.BOW));
				archer[0] = npc(helper, "combat", "archer", s.owner, 13, 14, true);
			} else if (archer[0] != null && !broken[0] && (archer[0].getAITasks() & net.shadowmage.ancientwarfare.npc.ai.NpcAI.TASK_MOVE) != 0) {
				//on its way: the storage block goes
				helper.setBlock(STORAGE, Blocks.AIR);
				broken[0] = true;
				check(helper, s.warehouse.takeOne(new ItemStack(Items.BOW)).isEmpty(), "takeOne finds no bow");
			}
		});
		helper.succeedWhen(() -> {
			check(helper, broken[0], "the storage block was broken while it walked");
			check(helper, archer[0].armouryCooldownUntil > helper.getLevel().getGameTime(), "the trip ended");
			check(helper, archer[0].getMainHandItem().isEmpty(), "its hand stays empty");
			ContainerArmoury.Row row = row(s.armoury, archer[0]);
			check(helper, row != null && row.status == ArmouryRules.Status.LACKS, "it lacks a bow: " + (row == null ? null : row.status));
		});
	}

	/* 10: two archers, one bow: one gets it, the other lacks it and none is in stock */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 1200)
	public static void armouryTwoArchersOneBow(GameTestHelper helper) {
		Scene s = scene(helper, "aw_armoury10");
		NpcPlayerOwned[] a = {null, null};
		helper.onEachTick(() -> {
			if (a[0] == null && ready(s)) {
				stock(s, new ItemStack(Items.BOW));
				a[0] = npc(helper, "combat", "archer", s.owner, 12, 13, true);
				a[1] = npc(helper, "combat", "archer", s.owner, 13, 12, true);
			}
		});
		helper.succeedWhen(() -> {
			check(helper, a[0] != null && (a[0].getMainHandItem().is(Items.BOW) ^ a[1].getMainHandItem().is(Items.BOW)), "one archer has the bow");
			NpcPlayerOwned without = a[0].getMainHandItem().isEmpty() ? a[0] : a[1];
			ContainerArmoury.Row row = row(s.armoury, without);
			int hand = row == null ? -1 : row.missing.indexOf(EquipmentSlot.MAINHAND);
			check(helper, row != null && row.status == ArmouryRules.Status.LACKS && hand >= 0 && !row.inStock.get(hand),
					"the other lacks a bow, none in stock: " + (row == null ? null : row.status + " " + row.missing + " " + row.inStock));
		});
	}

	/* 11: Use armoury off: no trip, its row is own gear and not short; switched on, it fetches the bow */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 1600)
	public static void armouryUseArmouryOff(GameTestHelper helper) {
		Scene s = scene(helper, "aw_armoury11");
		NpcPlayerOwned[] archer = {null};
		long[] start = {-1};
		helper.onEachTick(() -> {
			if (archer[0] == null && ready(s)) {
				stock(s, new ItemStack(Items.BOW));
				archer[0] = npc(helper, "combat", "archer", s.owner, 12, 13, true);
				archer[0].setUseArmoury(false);
				//no AI while it idles: an AI archer left the rimmed floor in that time (the idle part checks only the switch)
				archer[0].setNoAi(true);
				start[0] = helper.getTick();
			} else if (start[0] >= 0 && helper.getTick() - start[0] == 300) {
				check(helper, archer[0].getMainHandItem().isEmpty() && s.warehouse.getCountOf(new ItemStack(Items.BOW)) == 1, "with the switch off it did not fetch the bow");
				ContainerArmoury.Row row = row(s.armoury, archer[0]);
				check(helper, row != null && row.status == ArmouryRules.Status.OWN_GEAR, "its row is own gear: " + (row == null ? null : row.status));
				CompoundTag data = ContainerArmoury.dataFor(s.armoury);
				check(helper, data.getInt("short") == 0 && data.getInt("served") == 0, "not counted served or short: " + data.getInt("served") + "/" + data.getInt("short"));
				archer[0].setNoAi(false);
				archer[0].setUseArmoury(true);
			}
		});
		helper.succeedWhen(() -> {
			check(helper, start[0] >= 0 && helper.getTick() - start[0] > 300, "waiting");
			check(helper, archer[0].getMainHandItem().is(Items.BOW), "switched on, it fetched the bow" + state(helper, archer[0], s));
		});
	}

	/* 12: the Use armoury switch from a player who may not command the NPC is refused */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 200)
	public static void armourySwitchNeedsCommand(GameTestHelper helper) {
		floor(helper);
		ServerPlayer owner = player(helper, "aw_armoury12");
		ServerPlayer stranger = player(helper, "aw_armoury12_other");
		NpcPlayerOwned npc = npc(helper, "combat", "soldier", owner, 4, 4, true);
		npc.setNoAi(true);
		stranger.moveTo(npc.getX() + 1, npc.getY(), npc.getZ());
		owner.moveTo(npc.getX() - 1, npc.getY(), npc.getZ());
		CompoundTag off = new CompoundTag();
		off.putString("set", "useArmoury");
		off.putBoolean("value", false);
		try {
			NetworkHandler.sentForTests = (p, pkt) -> {};
			ContainerNpcInventory theirs = (ContainerNpcInventory) NetworkHandler.createContainerForTest(NetworkHandler.GUI_NPC_INVENTORY, stranger, npc.getId(), 0, 0);
			theirs.handlePacketData(off);
			check(helper, npc.getUseArmoury(), "a stranger cannot switch it off");
			ContainerNpcInventory mine = (ContainerNpcInventory) NetworkHandler.createContainerForTest(NetworkHandler.GUI_NPC_INVENTORY, owner, npc.getId(), 0, 0);
			mine.handlePacketData(off);
			check(helper, !npc.getUseArmoury(), "the owner can");
		} finally {
			NetworkHandler.sentForTests = null;
		}
		helper.succeed();
	}

	/* 13: an NPC saved before the switch existed loads with Use armoury on */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 200)
	public static void armouryOldSaveUsesArmoury(GameTestHelper helper) {
		floor(helper);
		ServerPlayer owner = player(helper, "aw_armoury13");
		NpcPlayerOwned npc = npc(helper, "combat", "soldier", owner, 4, 4, false);
		npc.setUseArmoury(false);
		CompoundTag saved = new CompoundTag();
		npc.saveWithoutId(saved);
		check(helper, saved.contains("useArmoury") && !saved.getBoolean("useArmoury"), "the switch is saved");
		NpcPlayerOwned again = npc(helper, "combat", "soldier", owner, 5, 4, false);
		again.load(saved);
		check(helper, !again.getUseArmoury(), "off loads off");
		saved.remove("useArmoury");
		NpcPlayerOwned old = npc(helper, "combat", "soldier", owner, 6, 4, false);
		old.load(saved);
		check(helper, old.getUseArmoury(), "a save without the switch loads on");
		//a repack keeps it off (the spawner's stored data)
		ItemStack spawner = net.shadowmage.ancientwarfare.npc.item.ItemNpcSpawner.getSpawnerItemForNpc(npc);
		NpcBase back = net.shadowmage.ancientwarfare.npc.item.ItemNpcSpawner.createNpcFromItem(helper.getLevel(), spawner);
		check(helper, back instanceof NpcPlayerOwned o && !o.getUseArmoury(), "repacked, it keeps Use armoury off");
		helper.succeed();
	}

	/* 14: a bare legacy worker is not served (nothing says which tool it needs); its row is not served */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 200)
	public static void armouryBareWorkerNotServed(GameTestHelper helper) {
		Scene s = scene(helper, "aw_armoury14");
		boolean[] done = {false};
		helper.onEachTick(() -> {
			if (done[0] || !ready(s)) {
				return;
			}
			done[0] = true;
			NpcPlayerOwned worker = npc(helper, "worker", "", s.owner, 12, 7, true);
			worker.setNoAi(true);
			check(helper, ArmouryRules.rowClass(worker) == null && !ArmouryRules.serves(s.armoury, worker), "a bare worker is not served");
			ContainerArmoury.Row row = row(s.armoury, worker);
			check(helper, row != null && row.status == ArmouryRules.Status.NOT_SERVED && row.notServed == ArmouryRules.NotServed.LEGACY_WORKER,
					"its row is not served, as a legacy worker: " + (row == null ? null : row.status + " " + row.notServed));
			NpcPlayerOwned bare = npc(helper, "combat", "", s.owner, 12, 8, false);
			check(helper, "soldier".equals(ArmouryRules.rowClass(bare)), "a bare combat NPC uses the Soldier row");
			helper.succeed();
		});
	}

	/* another player's armoury placed in your warehouse's area is not linked: their NPCs take none of your gear */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 200)
	public static void armouryForeignNotLinked(GameTestHelper helper) {
		Scene s = scene(helper, "aw_armoury15");
		ServerPlayer other = player(helper, "aw_armoury15_other");
		s.armoury.setOwner(other);
		boolean[] done = {false};
		helper.onEachTick(() -> {
			if (done[0] || s.warehouse.getMaxStorage() <= 0 || s.armoury.getController().isEmpty()) {
				return;
			}
			done[0] = true;
			stock(s, new ItemStack(Items.BOW));
			NpcPlayerOwned archer = npc(helper, "combat", "archer", other, 12, 13, true);
			archer.setNoAi(true);
			check(helper, !s.armoury.isLinked() && s.armoury.warehouse().isEmpty(), "the other player's armoury is not linked to this warehouse");
			check(helper, NpcAIPlayerOwnedFetchGear.armouryToVisit(archer) == null, "their archer has no armoury to visit");
			check(helper, !ContainerArmoury.dataFor(s.armoury).getBoolean("linked"), "its screen says not linked");
			helper.succeed();
		});
	}

	/* an empty slot with nothing in stock: the NPC looks again only after 1200 ticks */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 400)
	public static void armouryNoStockWaits(GameTestHelper helper) {
		Scene s = scene(helper, "aw_armoury16");
		NpcPlayerOwned[] archer = {null};
		helper.onEachTick(() -> {
			if (archer[0] == null && ready(s)) {
				archer[0] = npc(helper, "combat", "archer", s.owner, 12, 13, true);
			}
		});
		helper.succeedWhen(() -> {
			check(helper, archer[0] != null && archer[0].armouryCooldownUntil > 0, "the check found no stock");
			long left = archer[0].armouryCooldownUntil - helper.getLevel().getGameTime();
			check(helper, left > 1000 && left <= 1200, "it waits 1200 ticks: " + left);
			check(helper, !archer[0].armouryUnreachable && archer[0].getMainHandItem().isEmpty(), "no trip");
		});
	}
}
