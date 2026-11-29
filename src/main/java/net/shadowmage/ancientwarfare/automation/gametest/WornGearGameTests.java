package net.shadowmage.ancientwarfare.automation.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.automation.armoury.ArmouryRules;
import net.shadowmage.ancientwarfare.automation.armoury.ArmourySettings;
import net.shadowmage.ancientwarfare.automation.armoury.TileArmoury;
import net.shadowmage.ancientwarfare.automation.block.BlockWarehouseStorage;
import net.shadowmage.ancientwarfare.automation.container.ContainerArmoury;
import net.shadowmage.ancientwarfare.automation.init.AWAutomationBlocks;
import net.shadowmage.ancientwarfare.automation.tile.warehouse2.TileWarehouse;
import net.shadowmage.ancientwarfare.npc.entity.NpcBase;
import net.shadowmage.ancientwarfare.npc.entity.NpcPlayerOwned;
import net.shadowmage.ancientwarfare.npc.init.AWNPCEntities;

import java.util.UUID;

/*
 * Worn gear: an armoury with "Takes worn gear" on takes NPCs' gear worn below its "Worn at" when a replacement waits for
 * them; the loop guard keeps such gear from coming straight back.
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class WornGearGameTests {
	private static final String TEMPLATE = "automation_empty";

	private static void check(GameTestHelper helper, boolean condition, String message) {
		if (!condition) {
			helper.fail(message);
		}
	}

	private static ServerPlayer player(GameTestHelper helper, String name) {
		return net.neoforged.neoforge.common.util.FakePlayerFactory.get(helper.getLevel(),
				new com.mojang.authlib.GameProfile(UUID.nameUUIDFromBytes(name.getBytes(java.nio.charset.StandardCharsets.UTF_8)), name));
	}

	private static void floor(GameTestHelper helper) {
		for (int x = 0; x < 16; x++) {
			for (int z = 0; z < 16; z++) {
				helper.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
			}
		}
	}

	private record Site(TileWarehouse warehouse, TileArmoury armoury) {
		boolean ready(boolean storage) {
			return armoury.isLinked() && (!storage || warehouse.getMaxStorage() > 0);
		}
	}

	/* a warehouse at control, with a storage block (or none: always full) and an armoury in its area x0..x0+2, z0..z0+2 */
	private static Site site(GameTestHelper helper, ServerPlayer owner, BlockPos control, int x0, int z0, boolean storage) {
		helper.setBlock(control, AWAutomationBlocks.WAREHOUSE_CONTROL.get());
		if (storage) {
			helper.setBlock(new BlockPos(x0, 2, z0), AWAutomationBlocks.WAREHOUSE_STORAGE.get().defaultBlockState().setValue(BlockWarehouseStorage.SIZE, BlockWarehouseStorage.Size.SMALL));
		}
		BlockPos at = new BlockPos(x0 + 2, 2, z0 + 2);
		helper.setBlock(at, AWAutomationBlocks.ARMOURY.get());
		TileWarehouse warehouse = helper.getBlockEntity(control);
		warehouse.setBounds(helper.absolutePos(new BlockPos(x0, 2, z0)), helper.absolutePos(new BlockPos(x0 + 2, 2, z0 + 2)));
		TileArmoury armoury = helper.getBlockEntity(at);
		armoury.setOwner(owner);
		warehouse.setOwner(owner);
		return new Site(warehouse, armoury);
	}

	/* drop-off only: Hand out off for both groups, Takes worn gear on, Worn at 10 % */
	private static void dropOffOnly(TileArmoury armoury) {
		armoury.getSettings().handOutCombat = false;
		armoury.getSettings().handOutWorkers = false;
		armoury.getSettings().takesWorn = true;
		armoury.getSettings().wornAt = 10;
	}

	private static ItemStack worn(net.minecraft.world.item.Item item, int percentLeft) {
		ItemStack stack = new ItemStack(item);
		stack.setDamageValue(stack.getMaxDamage() - stack.getMaxDamage() * percentLeft / 100);
		return stack;
	}

	private static NpcPlayerOwned soldier(GameTestHelper helper, ServerPlayer owner, int x, int z, ItemStack inHand) {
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
		helper.getLevel().addFreshEntity(npc);
		return npc;
	}

	/* 1: a soldier with a sword at 5 % leaves it at the drop-off armoury B, then fetches A's new sword */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 2000)
	public static void wornGearLeftAtDropOffThenReplaced(GameTestHelper helper) {
		floor(helper);
		ServerPlayer owner = player(helper, "aw_worn1");
		Site a = site(helper, owner, new BlockPos(1, 2, 1), 3, 3, true);
		Site b = site(helper, owner, new BlockPos(1, 2, 14), 3, 10, true);
		dropOffOnly(b.armoury);
		ItemStack wornSword = worn(Items.IRON_SWORD, 5);
		NpcPlayerOwned[] soldier = {null};
		helper.onEachTick(() -> {
			if (soldier[0] == null && a.ready(true) && b.ready(true)) {
				a.warehouse.tryAdd(new ItemStack(Items.IRON_SWORD));
				soldier[0] = soldier(helper, owner, 11, 8, wornSword.copy());
			}
		});
		helper.succeedWhen(() -> {
			check(helper, soldier[0] != null && b.warehouse.getCountOf(wornSword) == 1, "the worn sword is in B");
			ItemStack hand = soldier[0].getMainHandItem();
			check(helper, hand.is(Items.IRON_SWORD) && hand.getDamageValue() == 0, "it holds A's new sword: " + hand);
			check(helper, a.warehouse.getCountOf(new ItemStack(Items.IRON_SWORD)) == 0, "A's sword was taken");
		});
	}

	/* 2: the same, but A has no sword: it keeps its worn sword */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 600)
	public static void wornGearKeptWithoutReplacement(GameTestHelper helper) {
		floor(helper);
		ServerPlayer owner = player(helper, "aw_worn2");
		Site a = site(helper, owner, new BlockPos(1, 2, 1), 3, 3, true);
		Site b = site(helper, owner, new BlockPos(1, 2, 14), 3, 10, true);
		dropOffOnly(b.armoury);
		ItemStack wornSword = worn(Items.IRON_SWORD, 5);
		NpcPlayerOwned[] soldier = {null};
		long[] start = {-1};
		helper.onEachTick(() -> {
			if (soldier[0] == null && a.ready(true) && b.ready(true)) {
				soldier[0] = soldier(helper, owner, 11, 8, wornSword.copy());
				start[0] = helper.getTick();
				check(helper, ArmouryRules.wornSlotsFor(b.armoury, soldier[0]).isEmpty(), "no replacement: nothing to leave");
			}
		});
		helper.succeedWhen(() -> {
			check(helper, start[0] >= 0 && helper.getTick() - start[0] > 400, "waiting");
			check(helper, ItemStack.isSameItemSameComponents(soldier[0].getMainHandItem(), wornSword), "it keeps its worn sword");
			check(helper, b.warehouse.getCountOf(wornSword) == 0, "B got nothing");
		});
	}

	/* 3: the loop guard: one armoury takes worn gear and hands out; its only sword is at 5 %: not handed, the row lacks it */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 300)
	public static void wornGearLoopGuard(GameTestHelper helper) {
		floor(helper);
		ServerPlayer owner = player(helper, "aw_worn3");
		Site a = site(helper, owner, new BlockPos(1, 2, 1), 3, 3, true);
		a.armoury.getSettings().takesWorn = true;
		boolean[] done = {false};
		helper.onEachTick(() -> {
			if (done[0] || !a.ready(true)) {
				return;
			}
			done[0] = true;
			a.warehouse.tryAdd(worn(Items.IRON_SWORD, 5));
			NpcPlayerOwned soldier = soldier(helper, owner, 11, 8, ItemStack.EMPTY);
			soldier.setNoAi(true);
			check(helper, ArmouryRules.skipWornAt(soldier) == 10, "the guard is 10 %");
			check(helper, ArmouryRules.best(a.armoury.getSettings(), a.warehouse, "soldier", "combat", EquipmentSlot.MAINHAND, ArmouryRules.skipWornAt(soldier)) == null,
					"the worn sword is not handed out");
			ContainerArmoury.Row row = ContainerArmoury.rowsFor(a.armoury).stream().filter(r -> r.entityId == soldier.getId()).findFirst().orElse(null);
			int hand = row == null ? -1 : row.missing.indexOf(EquipmentSlot.MAINHAND);
			check(helper, row != null && row.status == ArmouryRules.Status.LACKS && hand >= 0 && !row.inStock.get(hand),
					"its row lacks a weapon, none in stock: " + (row == null ? null : row.status + " " + row.inStock));
			helper.succeed();
		});
	}

	/* 4: Takes worn off everywhere: the 5 % Sharpness V sword beats a new plain one ("best no matter what") */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 300)
	public static void wornGearBestNoMatterWhat(GameTestHelper helper) {
		floor(helper);
		ServerPlayer owner = player(helper, "aw_worn4");
		Site a = site(helper, owner, new BlockPos(1, 2, 1), 3, 3, true);
		boolean[] done = {false};
		helper.onEachTick(() -> {
			if (done[0] || !a.ready(true)) {
				return;
			}
			done[0] = true;
			ItemStack sharp = worn(Items.IRON_SWORD, 5);
			Holder<Enchantment> sharpness = helper.getLevel().registryAccess().registryOrThrow(Registries.ENCHANTMENT).getHolderOrThrow(Enchantments.SHARPNESS);
			sharp.enchant(sharpness, 5);
			a.warehouse.tryAdd(sharp.copy());
			a.warehouse.tryAdd(new ItemStack(Items.IRON_SWORD));
			NpcPlayerOwned soldier = soldier(helper, owner, 11, 8, ItemStack.EMPTY);
			soldier.setNoAi(true);
			check(helper, ArmouryRules.skipWornAt(soldier) == 0, "no armoury takes worn gear: no guard");
			ItemStack best = ArmouryRules.best(a.armoury.getSettings(), a.warehouse, "soldier", "combat", EquipmentSlot.MAINHAND, ArmouryRules.skipWornAt(soldier));
			check(helper, best != null && ItemStack.isSameItemSameComponents(best, sharp), "the worn Sharpness V sword: " + best);
			helper.succeed();
		});
	}

	/* 5: Worn at 50 %: a sword at 40 % is worn, at 60 % it is not; Worn at is clamped to 5..50 in steps of 5 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 100)
	public static void wornGearThreshold(GameTestHelper helper) {
		check(helper, ArmouryRules.isWorn(worn(Items.IRON_SWORD, 40), 50), "40 % is worn at 50");
		check(helper, !ArmouryRules.isWorn(worn(Items.IRON_SWORD, 60), 50), "60 % is not worn at 50");
		check(helper, !ArmouryRules.isWorn(new ItemStack(Items.STICK), 50), "a stick never wears");
		check(helper, ArmourySettings.clampWornAt(200) == 50 && ArmourySettings.clampWornAt(1) == 5 && ArmourySettings.clampWornAt(23) == 25, "clamped and stepped");
		ArmourySettings old = new ArmourySettings();
		old.load(new net.minecraft.nbt.CompoundTag());
		check(helper, !old.takesWorn && old.wornAt == 10, "an older armoury: takes no worn gear, 10 %");
		helper.succeed();
	}

	/* 6: B full (no storage): the sword stays in hand and it does not walk again for 1200 ticks */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 1600)
	public static void wornGearDropOffFull(GameTestHelper helper) {
		floor(helper);
		ServerPlayer owner = player(helper, "aw_worn6");
		Site a = site(helper, owner, new BlockPos(1, 2, 1), 3, 3, true);
		Site b = site(helper, owner, new BlockPos(1, 2, 14), 3, 10, false);
		dropOffOnly(b.armoury);
		ItemStack wornSword = worn(Items.IRON_SWORD, 5);
		NpcPlayerOwned[] soldier = {null};
		helper.onEachTick(() -> {
			if (soldier[0] == null && a.ready(true) && b.ready(false)) {
				a.warehouse.tryAdd(new ItemStack(Items.IRON_SWORD));
				soldier[0] = soldier(helper, owner, 11, 8, wornSword.copy());
			}
		});
		helper.succeedWhen(() -> {
			check(helper, soldier[0] != null && soldier[0].armouryCooldownUntil > 0, "the trip to B ended");
			long left = soldier[0].armouryCooldownUntil - helper.getLevel().getGameTime();
			check(helper, left > 1100 && left <= 1200, "it waits 1200 ticks: " + left);
			check(helper, ItemStack.isSameItemSameComponents(soldier[0].getMainHandItem(), wornSword), "the worn sword stays in its hand");
			check(helper, !soldier[0].armouryUnreachable, "it reached B");
		});
	}

	/* 7: Use armoury off: a soldier with a 5 % sword in range of B never walks there */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 600)
	public static void wornGearNotWithUseArmouryOff(GameTestHelper helper) {
		floor(helper);
		ServerPlayer owner = player(helper, "aw_worn7");
		Site a = site(helper, owner, new BlockPos(1, 2, 1), 3, 3, true);
		Site b = site(helper, owner, new BlockPos(1, 2, 14), 3, 10, true);
		dropOffOnly(b.armoury);
		ItemStack wornSword = worn(Items.IRON_SWORD, 5);
		NpcPlayerOwned[] soldier = {null};
		long[] start = {-1};
		helper.onEachTick(() -> {
			if (soldier[0] == null && a.ready(true) && b.ready(true)) {
				a.warehouse.tryAdd(new ItemStack(Items.IRON_SWORD));
				soldier[0] = soldier(helper, owner, 11, 8, wornSword.copy());
				soldier[0].setUseArmoury(false);
				start[0] = helper.getTick();
				check(helper, ArmouryRules.dropOffFor(soldier[0]) == null, "no drop-off for it");
			}
		});
		helper.succeedWhen(() -> {
			check(helper, start[0] >= 0 && helper.getTick() - start[0] > 400, "waiting");
			check(helper, ItemStack.isSameItemSameComponents(soldier[0].getMainHandItem(), wornSword) && b.warehouse.getCountOf(wornSword) == 0, "it keeps its worn sword");
		});
	}

	/* two takers, 10 % and 30 %: a spare at 20 % is no replacement (the next fetch would skip it), so the 5 % sword stays */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 300)
	public static void wornGearReplacementSurvivesGuard(GameTestHelper helper) {
		floor(helper);
		ServerPlayer owner = player(helper, "aw_worn8");
		Site a = site(helper, owner, new BlockPos(1, 2, 1), 3, 3, true);
		Site b = site(helper, owner, new BlockPos(1, 2, 14), 3, 10, true);
		a.armoury.getSettings().takesWorn = true;
		a.armoury.getSettings().wornAt = 10;
		dropOffOnly(b.armoury);
		b.armoury.getSettings().wornAt = 30;
		boolean[] done = {false};
		helper.onEachTick(() -> {
			if (done[0] || !a.ready(true) || !b.ready(true)) {
				return;
			}
			done[0] = true;
			a.warehouse.tryAdd(worn(Items.IRON_SWORD, 20));
			NpcPlayerOwned soldier = soldier(helper, owner, 11, 8, worn(Items.IRON_SWORD, 5));
			soldier.setNoAi(true);
			check(helper, ArmouryRules.skipWornAt(soldier) == 30, "the guard is the higher mark, 30 %");
			check(helper, ArmouryRules.wornSlotsFor(a.armoury, soldier).isEmpty() && ArmouryRules.wornSlotsFor(b.armoury, soldier).isEmpty(),
					"the 20 % spare is no replacement: the sword stays");
			a.warehouse.tryAdd(new ItemStack(Items.IRON_SWORD));
			check(helper, ArmouryRules.wornSlotsFor(a.armoury, soldier).contains(EquipmentSlot.MAINHAND), "a new sword is a replacement");
			helper.succeed();
		});
	}
}
