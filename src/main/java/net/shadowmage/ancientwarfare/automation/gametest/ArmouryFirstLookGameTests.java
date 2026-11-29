package net.shadowmage.ancientwarfare.automation.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.automation.armoury.ArmouryRules;
import net.shadowmage.ancientwarfare.automation.armoury.TileArmoury;
import net.shadowmage.ancientwarfare.automation.block.BlockWarehouseStorage;
import net.shadowmage.ancientwarfare.automation.init.AWAutomationBlocks;
import net.shadowmage.ancientwarfare.automation.tile.warehouse2.TileWarehouse;
import net.shadowmage.ancientwarfare.npc.ai.owned.NpcAIPlayerOwnedFetchGear;
import net.shadowmage.ancientwarfare.npc.entity.NpcBase;
import net.shadowmage.ancientwarfare.npc.entity.NpcPlayerOwned;
import net.shadowmage.ancientwarfare.npc.init.AWNPCEntities;
import net.shadowmage.ancientwarfare.npc.init.AWNPCItems;

import java.util.UUID;

/*
 * The upgrade look: a served NPC with Upgrades on looks at every idle check with nothing to fetch, so soon after it is
 * spawned or loaded and again soon after a better item arrives; the time of its last look is saved with it; Upgrades
 * switched on looks past the "no stock" wait, spread by an offset of up to 200 ticks from the NPC's UUID.
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class ArmouryFirstLookGameTests {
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

	/* a commander as spawned: an iron baton, everything else an armoury fills already worn, no upgrade time yet */
	private static NpcPlayerOwned commander(GameTestHelper helper, ServerPlayer owner, int x, int z) {
		NpcBase created = AWNPCEntities.createNpc(helper.getLevel(), "combat", "commander", "");
		if (!(created instanceof NpcPlayerOwned npc)) {
			throw new GameTestAssertException("could not create a commander");
		}
		npc.setOwner(owner);
		npc.setFoodRemaining(6000);
		Vec3 pos = Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(x, 2, z)));
		npc.moveTo(pos.x, pos.y, pos.z, 0, 0);
		npc.setHomeAreaAtCurrentPosition();
		npc.setHomeSetByPlayer(true);
		npc.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(AWNPCItems.IRON_COMMAND_BATON.get()));
		npc.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.SHIELD));
		npc.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
		npc.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.IRON_CHESTPLATE));
		npc.setItemSlot(EquipmentSlot.LEGS, new ItemStack(Items.IRON_LEGGINGS));
		npc.setItemSlot(EquipmentSlot.FEET, new ItemStack(Items.IRON_BOOTS));
		return npc;
	}

	private static boolean holdsDiamond(NpcPlayerOwned npc) {
		return npc != null && npc.isAlive() && npc.getMainHandItem().is(AWNPCItems.DIAMOND_COMMAND_BATON.get());
	}

	/* the iron command baton (4 + 2 attack) scores strictly below the diamond one (4 + 3) */
	private static void checkDiamondIsBetter(GameTestHelper helper) {
		double[] iron = ArmouryRules.upgradeScore("commander", EquipmentSlot.MAINHAND, new ItemStack(AWNPCItems.IRON_COMMAND_BATON.get()));
		double[] diamond = ArmouryRules.upgradeScore("commander", EquipmentSlot.MAINHAND, new ItemStack(AWNPCItems.DIAMOND_COMMAND_BATON.get()));
		check(helper, ArmouryRules.strictlyBetter(diamond, iron), "diamond baton strictly better than iron: " + java.util.Arrays.toString(diamond) + " / " + java.util.Arrays.toString(iron));
	}

	/* 1: a commander spawned with an iron baton, a diamond one in stock: it has swapped within a minute */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 1300)
	public static void firstLookSwapsSoonAfterSpawn(GameTestHelper helper) {
		Scene s = scene(helper, "aw_firstlook1", true);
		checkDiamondIsBetter(helper);
		NpcPlayerOwned[] npc = {null};
		long[] spawned = {-1};
		helper.onEachTick(() -> {
			if (npc[0] == null && s.ready()) {
				s.warehouse.tryAdd(new ItemStack(AWNPCItems.DIAMOND_COMMAND_BATON.get()));
				npc[0] = commander(helper, s.owner, 12, 13);
				check(helper, npc[0].lastUpgradeTick < 0, "a new commander has no upgrade time yet");
				helper.getLevel().addFreshEntity(npc[0]);
				spawned[0] = helper.getLevel().getGameTime();
			}
		});
		helper.succeedWhen(() -> {
			check(helper, holdsDiamond(npc[0]), "holds the diamond baton");
			check(helper, helper.getLevel().getGameTime() - spawned[0] <= 1200, "within a minute of spawning");
			check(helper, s.warehouse.getCountOf(new ItemStack(AWNPCItems.IRON_COMMAND_BATON.get())) == 1, "the iron baton is in the warehouse");
		});
	}

	/*
	 * 2: the upgrade time is saved: a commander that looked keeps its time through a save and reload; one saved before
	 * its first look looks soon after loading and swaps within a minute
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 1400)
	public static void firstLookAfterSaveAndReload(GameTestHelper helper) {
		Scene s = scene(helper, "aw_firstlook2", true);
		NpcPlayerOwned[] npc = {null};
		CompoundTag[] saved = {null};
		long[] loadedAt = {-1};
		helper.onEachTick(() -> {
			if (saved[0] == null && npc[0] == null && s.ready()) {
				//a time survives a reload unchanged
				NpcPlayerOwned looked = commander(helper, s.owner, 11, 13);
				looked.lastUpgradeTick = helper.getLevel().getGameTime() - 345;
				CompoundTag tag = new CompoundTag();
				check(helper, looked.saveAsPassenger(tag), "saved");
				Entity back = EntityType.loadEntityRecursive(tag, helper.getLevel(), e -> e);
				check(helper, back instanceof NpcPlayerOwned o && o.lastUpgradeTick == looked.lastUpgradeTick,
						"the upgrade time came back from the save: " + (back instanceof NpcPlayerOwned o ? o.lastUpgradeTick : null) + " / " + looked.lastUpgradeTick);
				//a commander saved before its first look
				s.warehouse.tryAdd(new ItemStack(AWNPCItems.DIAMOND_COMMAND_BATON.get()));
				NpcPlayerOwned first = commander(helper, s.owner, 12, 13);
				helper.getLevel().addFreshEntity(first);
				saved[0] = new CompoundTag();
				check(helper, first.saveAsPassenger(saved[0]), "saved");
				first.discard();
			} else if (saved[0] != null && npc[0] == null) {
				Entity loaded = EntityType.loadEntityRecursive(saved[0], helper.getLevel(), e -> e);
				if (!(loaded instanceof NpcPlayerOwned o)) {
					helper.fail("the commander did not load");
					return;
				}
				npc[0] = o;
				helper.getLevel().addFreshEntity(o);
				loadedAt[0] = helper.getLevel().getGameTime();
			}
		});
		helper.succeedWhen(() -> {
			check(helper, holdsDiamond(npc[0]), "the reloaded commander holds the diamond baton");
			check(helper, helper.getLevel().getGameTime() - loadedAt[0] <= 1200, "within a minute of loading");
		});
	}

	/* 3: after an upgrade trip, a better baton arriving in stock is fetched at the next checks, not 12000 ticks later */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 2600)
	public static void firstLookLaterBetterFetchedSoon(GameTestHelper helper) {
		Scene s = scene(helper, "aw_firstlook3", true);
		NpcPlayerOwned[] npc = {null};
		long[] swappedAt = {-1};
		long[] stockedAt = {-1};
		ItemStack sharp = new ItemStack(AWNPCItems.DIAMOND_COMMAND_BATON.get());
		sharp.enchant(helper.getLevel().registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.SHARPNESS), 3);
		helper.onEachTick(() -> {
			if (npc[0] == null && s.ready()) {
				s.warehouse.tryAdd(new ItemStack(AWNPCItems.DIAMOND_COMMAND_BATON.get()));
				npc[0] = commander(helper, s.owner, 12, 13);
				helper.getLevel().addFreshEntity(npc[0]);
			} else if (swappedAt[0] < 0 && holdsDiamond(npc[0])) {
				swappedAt[0] = helper.getLevel().getGameTime();
				check(helper, ArmouryRules.strictlyBetter(ArmouryRules.upgradeScore("commander", EquipmentSlot.MAINHAND, sharp),
						ArmouryRules.upgradeScore("commander", EquipmentSlot.MAINHAND, npc[0].getMainHandItem())), "the enchanted baton is strictly better");
			} else if (swappedAt[0] >= 0 && helper.getLevel().getGameTime() - swappedAt[0] == 250) {
				//stocked after the look that answered the swap's own gear change: only the 100-tick check decides now
				s.warehouse.tryAdd(sharp.copy());
				stockedAt[0] = helper.getLevel().getGameTime();
			}
			if (swappedAt[0] < 0 && helper.getTick() > 1300) {
				helper.fail("no first swap within 1300 ticks");
			}
		});
		helper.succeedWhen(() -> {
			check(helper, stockedAt[0] >= 0, "the enchanted baton is stocked");
			check(helper, !npc[0].getMainHandItem().getEnchantments().isEmpty() && s.warehouse.getCountOf(sharp) == 0,
					"the second trip fetched the enchanted baton: holds " + npc[0].getMainHandItem());
			check(helper, helper.getLevel().getGameTime() - stockedAt[0] <= 400, "within 400 ticks of stocking: " + (helper.getLevel().getGameTime() - stockedAt[0]));
		});
	}

	/* 4: Upgrades switched on after the commander looked: it looks again soon (spread by its offset), not 12000 ticks later */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 1300)
	public static void firstLookAfterUpgradesSwitchedOn(GameTestHelper helper) {
		Scene s = scene(helper, "aw_firstlook4", false);
		NpcPlayerOwned[] npc = {null};
		boolean[] switched = {false};
		helper.onEachTick(() -> {
			if (npc[0] == null && s.ready()) {
				s.warehouse.tryAdd(new ItemStack(AWNPCItems.DIAMOND_COMMAND_BATON.get()));
				npc[0] = commander(helper, s.owner, 12, 13);
				npc[0].lastUpgradeTick = helper.getLevel().getGameTime() - 10; //it looked just now (Upgrades off)
				helper.getLevel().addFreshEntity(npc[0]);
			} else if (npc[0] != null && !switched[0] && helper.getTick() > 150) {
				check(helper, !holdsDiamond(npc[0]), "no swap while Upgrades is off");
				switched[0] = true;
				s.armoury.getSettings().upgrades = true;
				s.armoury.upgradesSwitchedOn();
				check(helper, NpcAIPlayerOwnedFetchGear.lookOffset(npc[0]) < NpcAIPlayerOwnedFetchGear.FIRST_LOOK_SPREAD, "offset inside the spread");
			}
		});
		helper.succeedWhen(() -> {
			check(helper, switched[0] && holdsDiamond(npc[0]), "swapped after Upgrades was switched on");
		});
	}
}
