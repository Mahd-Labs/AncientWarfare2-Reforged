package net.shadowmage.ancientwarfare.automation.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.automation.armoury.ArmourySettings;
import net.shadowmage.ancientwarfare.automation.armoury.TileArmoury;
import net.shadowmage.ancientwarfare.automation.block.BlockWarehouseStorage;
import net.shadowmage.ancientwarfare.automation.container.ContainerArmoury;
import net.shadowmage.ancientwarfare.automation.init.AWAutomationBlocks;
import net.shadowmage.ancientwarfare.automation.tile.warehouse2.TileWarehouse;
import net.shadowmage.ancientwarfare.npc.entity.NpcBase;
import net.shadowmage.ancientwarfare.npc.entity.NpcCombat;
import net.shadowmage.ancientwarfare.npc.init.AWNPCEntities;

import java.util.UUID;

/*
 * The Warehouse Armoury's Special arrows switch (off by default): off, archers get plain arrows only, no trip starts for
 * an off hand alone, and special arrows an archer already holds stay with it; an old save without the key loads as off;
 * only the owner's team can change it. (On: ArcherQuiverGameTests.archerTakesMostStockedSpecialArrow.)
 * Each archer runs in a batch of its own (an archer shoots at anything another test put in range).
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class SpecialArrowsSwitchGameTests {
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

	private record Scene(TileWarehouse warehouse, TileArmoury armoury, ServerPlayer owner) {}

	private static Scene scene(GameTestHelper helper, String owner) {
		for (int x = 0; x < 16; x++) {
			for (int z = 0; z < 16; z++) {
				helper.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
			}
		}
		helper.setBlock(CONTROL, AWAutomationBlocks.WAREHOUSE_CONTROL.get());
		helper.setBlock(STORAGE, AWAutomationBlocks.WAREHOUSE_STORAGE.get().defaultBlockState().setValue(BlockWarehouseStorage.SIZE, BlockWarehouseStorage.Size.LARGE));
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

	private static NpcCombat archer(GameTestHelper helper, ServerPlayer owner, int x, int z) {
		NpcBase created = AWNPCEntities.createNpc(helper.getLevel(), "combat", "archer", "");
		if (!(created instanceof NpcCombat npc)) {
			throw new GameTestAssertException("could not create an archer");
		}
		npc.setOwner(owner);
		npc.setFoodRemaining(6000);
		Vec3 pos = Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(x, 2, z)));
		npc.moveTo(pos.x, pos.y, pos.z, 0, 0);
		npc.setHomeAreaAtCurrentPosition();
		npc.setHomeSetByPlayer(true);
		helper.getLevel().addFreshEntity(npc);
		npc.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.BOW));
		return npc;
	}

	private static boolean onTrip(NpcCombat archer) {
		return archer.goalSelector.getAvailableGoals().stream()
				.anyMatch(g -> g.isRunning() && g.getGoal() instanceof net.shadowmage.ancientwarfare.npc.ai.owned.NpcAIPlayerOwnedFetchGear);
	}

	/* (a) default off: the trip fills the quiver with plain arrows; the stocked poison arrows stay and the off hand stays empty */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 1200, batch = "specialArrowsOff1")
	public static void specialArrowsOffPlainOnly(GameTestHelper helper) {
		Scene s = scene(helper, "aw_special1");
		check(helper, !s.armoury.getSettings().handOutSpecial, "a new armoury starts with Special arrows off");
		NpcCombat[] archer = {null};
		ItemStack poison = PotionContents.createItemStack(Items.TIPPED_ARROW, Potions.POISON);
		helper.onEachTick(() -> {
			if (archer[0] == null && ready(s)) {
				stock(s, poison.copyWithCount(30), new ItemStack(Items.ARROW, 64), new ItemStack(Items.ARROW, 64));
				archer[0] = archer(helper, s.owner, 13, 13);
			}
		});
		helper.succeedWhen(() -> {
			check(helper, archer[0] != null && archer[0].getQuiver() == archer[0].getQuiverCapacity(), "the quiver is filled with plain arrows: "
					+ (archer[0] == null ? "-" : archer[0].getQuiver()));
			check(helper, archer[0].getOffhandItem().isEmpty(), "the off hand stays empty: " + archer[0].getOffhandItem());
			check(helper, s.warehouse.getCountOf(poison) == 30, "the 30 poison arrows stay: " + s.warehouse.getCountOf(poison));
		});
	}

	/* (a) default off: a full quiver and a free off hand with poison arrows stocked start no trip in 400 ticks */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 600, batch = "specialArrowsOff2")
	public static void specialArrowsOffNoTripForOffHand(GameTestHelper helper) {
		Scene s = scene(helper, "aw_special2");
		NpcCombat[] archer = {null};
		long[] at = {-1};
		ItemStack poison = PotionContents.createItemStack(Items.TIPPED_ARROW, Potions.POISON);
		helper.onEachTick(() -> {
			if (archer[0] == null && ready(s)) {
				stock(s, poison.copyWithCount(30));
				archer[0] = archer(helper, s.owner, 13, 13);
				archer[0].setQuiver(archer[0].getQuiverCapacity());
				at[0] = helper.getLevel().getGameTime();
			}
			if (archer[0] != null) {
				check(helper, !onTrip(archer[0]), "no armoury trip starts for the off hand alone");
			}
		});
		helper.succeedWhen(() -> {
			check(helper, at[0] >= 0 && helper.getLevel().getGameTime() - at[0] >= 400, "400 ticks watched");
			check(helper, archer[0].getOffhandItem().isEmpty(), "the off hand stays empty");
			check(helper, s.warehouse.getCountOf(poison) == 30, "the poison arrows stay");
		});
	}

	/* (c) off, with spectral arrows already in the off hand: the trip for plain arrows leaves them there and takes nothing back */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 1200, batch = "specialArrowsOff3")
	public static void specialArrowsOffKeepsHeldArrows(GameTestHelper helper) {
		Scene s = scene(helper, "aw_special3");
		NpcCombat[] archer = {null};
		ItemStack poison = PotionContents.createItemStack(Items.TIPPED_ARROW, Potions.POISON);
		helper.onEachTick(() -> {
			if (archer[0] == null && ready(s)) {
				stock(s, poison.copyWithCount(30), new ItemStack(Items.ARROW, 64), new ItemStack(Items.ARROW, 64));
				archer[0] = archer(helper, s.owner, 13, 13);
				archer[0].setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.SPECTRAL_ARROW, 20));
			}
		});
		helper.succeedWhen(() -> {
			check(helper, archer[0] != null && archer[0].getQuiver() == archer[0].getQuiverCapacity(), "the quiver is filled: " + (archer[0] == null ? "-" : archer[0].getQuiver()));
			check(helper, archer[0].getOffhandItem().is(Items.SPECTRAL_ARROW) && archer[0].getOffhandItem().getCount() == 20, "the 20 spectral arrows stay in its off hand: " + archer[0].getOffhandItem());
			check(helper, s.warehouse.getCountOf(new ItemStack(Items.SPECTRAL_ARROW)) == 0, "nothing is taken back into the warehouse");
			check(helper, s.warehouse.getCountOf(poison) == 30, "the poison arrows stay");
		});
	}

	/* (d) the setting is saved; a save from before the switch (no key) loads as off */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 20)
	public static void specialArrowsSavedOldSaveOff(GameTestHelper helper) {
		ArmourySettings on = new ArmourySettings();
		on.handOutSpecial = true;
		ArmourySettings back = new ArmourySettings();
		back.load(on.save());
		check(helper, back.handOutSpecial, "on is saved and loaded");
		CompoundTag old = on.save();
		old.remove("handOutSpecial");
		ArmourySettings loaded = new ArmourySettings();
		loaded.handOutSpecial = true;
		loaded.load(old);
		check(helper, !loaded.handOutSpecial, "a save without the key loads as off");
		helper.succeed();
	}

	/*
	 * (e) the change from the screen: ContainerArmoury.handlePacketData applies a change only when the player may command
	 * the armoury (owner or team) and applySetting accepts it; the "special" change is accepted and sets the switch
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 200)
	public static void specialArrowsChangeOwnerOnly(GameTestHelper helper) {
		Scene s = scene(helper, "aw_special5");
		ServerPlayer stranger = player(helper, "aw_special5_other");
		check(helper, !s.armoury.mayCommand(stranger), "a player outside the owner's team may not change the armoury");
		check(helper, s.armoury.mayCommand(s.owner), "the owner may");
		CompoundTag on = new CompoundTag();
		on.putString("set", "special");
		on.putBoolean("value", true);
		check(helper, ContainerArmoury.applySetting(s.armoury.getSettings(), on), "the Special arrows change is accepted");
		check(helper, s.armoury.getSettings().handOutSpecial, "and switches it on");
		CompoundTag off = on.copy();
		off.putBoolean("value", false);
		check(helper, ContainerArmoury.applySetting(s.armoury.getSettings(), off) && !s.armoury.getSettings().handOutSpecial, "and off again");
		helper.succeed();
	}
}
