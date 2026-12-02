package net.shadowmage.ancientwarfare.automation.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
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
import net.shadowmage.ancientwarfare.npc.npc_command.NpcCommand;

import java.util.UUID;

/*
 * After an armoury trip an NPC goes back: under a Guard or Attack-area order an empty-handed NPC fetches a weapon and
 * returns to what it guards (the order stays); with no order it returns to the spot it left, or to where its finished
 * Move order ended. A Guard order still keeps it from walking for anything but its main hand.
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class GuardReturnGameTests {
	private static final String TEMPLATE = "automation_empty";
	private static final BlockPos CONTROL = new BlockPos(1, 2, 1);
	private static final BlockPos STORAGE = new BlockPos(3, 2, 3);
	private static final BlockPos ARMOURY = new BlockPos(2, 2, 8);

	private static void check(GameTestHelper helper, boolean condition, String message) {
		if (!condition) {
			helper.fail(message);
		}
	}

	private static void floor(GameTestHelper helper) {
		for (int x = 0; x < 16; x++) {
			for (int z = 0; z < 16; z++) {
				helper.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
			}
		}
	}

	private static ServerPlayer player(GameTestHelper helper, String name) {
		return net.neoforged.neoforge.common.util.FakePlayerFactory.get(helper.getLevel(),
				new com.mojang.authlib.GameProfile(UUID.nameUUIDFromBytes(name.getBytes(java.nio.charset.StandardCharsets.UTF_8)), name));
	}

	private record Scene(TileWarehouse warehouse, TileArmoury armoury, ServerPlayer owner) {}

	private static Scene scene(GameTestHelper helper, String owner) {
		floor(helper);
		helper.setBlock(CONTROL, AWAutomationBlocks.WAREHOUSE_CONTROL.get());
		helper.setBlock(STORAGE, AWAutomationBlocks.WAREHOUSE_STORAGE.get().defaultBlockState().setValue(BlockWarehouseStorage.SIZE, BlockWarehouseStorage.Size.SMALL));
		helper.setBlock(ARMOURY, AWAutomationBlocks.ARMOURY.get());
		TileWarehouse warehouse = helper.getBlockEntity(CONTROL);
		warehouse.setBounds(helper.absolutePos(new BlockPos(2, 2, 2)), helper.absolutePos(new BlockPos(9, 2, 9)));
		TileArmoury armoury = helper.getBlockEntity(ARMOURY);
		ServerPlayer player = player(helper, owner);
		armoury.setOwner(player);
		warehouse.setOwner(player);
		return new Scene(warehouse, armoury, player);
	}

	private static boolean ready(Scene s) {
		return s.armoury.isLinked() && s.warehouse.getMaxStorage() > 0;
	}

	private static void stock(Scene s, ItemStack stack) {
		if (!s.warehouse.tryAdd(stack.copy()).isEmpty()) {
			throw new GameTestAssertException("the warehouse did not take " + stack);
		}
	}

	private static NpcPlayerOwned soldier(GameTestHelper helper, ServerPlayer owner, int x, int z) {
		NpcBase created = AWNPCEntities.createNpc(helper.getLevel(), "combat", "soldier", "");
		if (!(created instanceof NpcPlayerOwned npc)) {
			throw new GameTestAssertException("could not create a soldier");
		}
		npc.setOwner(owner);
		npc.setFoodRemaining(6000);
		Vec3 pos = Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(x, 2, z)));
		npc.moveTo(pos.x, pos.y, pos.z, 0, 0);
		helper.getLevel().addFreshEntity(npc);
		return npc;
	}

	/*
	 * takes the idle wander away (a random walk of up to 7 blocks now and then while it has no home): a wander before the trip
	 * moves the spot the trip returns to, and one after it moves the NPC off again before the check passes
	 */
	private static NpcPlayerOwned noWander(NpcPlayerOwned npc) {
		npc.goalSelector.removeAllGoals(g -> g instanceof net.shadowmage.ancientwarfare.npc.ai.NpcAIWander);
		return npc;
	}

	private static double flat(NpcPlayerOwned npc, Vec3 to) {
		double dx = npc.getX() - to.x;
		double dz = npc.getZ() - to.z;
		return Math.sqrt(dx * dx + dz * dz);
	}

	/* Guard: the empty-handed guard fetches a sword at the armoury and goes back beside the guarded NPC; the order stays */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 1200)
	public static void guardFetchesWeaponAndReturns(GameTestHelper helper) {
		Scene s = scene(helper, "aw_guard1");
		NpcPlayerOwned[] guard = {null};
		NpcPlayerOwned[] guarded = {null};
		double[] nearestArmoury = {Double.MAX_VALUE};
		helper.onEachTick(() -> {
			if (guard[0] == null && ready(s)) {
				guarded[0] = soldier(helper, s.owner, 13, 13);
				guarded[0].setNoAi(true);
				guarded[0].setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
				guard[0] = soldier(helper, s.owner, 12, 13);
				guard[0].handlePlayerCommand(new NpcCommand.Command(NpcCommand.CommandType.GUARD, guarded[0].getId()));
				stock(s, new ItemStack(Items.IRON_SWORD));
			}
			if (guard[0] != null) {
				nearestArmoury[0] = Math.min(nearestArmoury[0], Math.sqrt(guard[0].distanceToSqr(s.armoury.getBlockPos().getCenter())));
			}
		});
		helper.succeedWhen(() -> {
			check(helper, guard[0] != null && guard[0].getMainHandItem().is(Items.IRON_SWORD), "the guard holds the sword");
			check(helper, nearestArmoury[0] <= 3, "it went to the armoury (" + nearestArmoury[0] + ")");
			check(helper, guard[0].distanceTo(guarded[0]) <= 4, "it is back beside the guarded NPC (" + guard[0].distanceTo(guarded[0]) + ")");
			check(helper, guard[0].getCurrentCommand().type == NpcCommand.CommandType.GUARD, "the Guard order stays: " + guard[0].getCurrentCommand().type);
		});
	}

	/* no order: after the trip it walks back to where it stood */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 1200)
	public static void noOrderReturnsToItsSpot(GameTestHelper helper) {
		Scene s = scene(helper, "aw_guard2");
		NpcPlayerOwned[] npc = {null};
		Vec3[] start = {null};
		double[] nearestArmoury = {Double.MAX_VALUE};
		helper.onEachTick(() -> {
			if (npc[0] == null && ready(s)) {
				npc[0] = noWander(soldier(helper, s.owner, 13, 13));
				start[0] = npc[0].position();
				stock(s, new ItemStack(Items.IRON_SWORD));
			}
			if (npc[0] != null) {
				nearestArmoury[0] = Math.min(nearestArmoury[0], Math.sqrt(npc[0].distanceToSqr(s.armoury.getBlockPos().getCenter())));
			}
		});
		helper.succeedWhen(() -> {
			check(helper, npc[0] != null && npc[0].getMainHandItem().is(Items.IRON_SWORD), "it holds the sword");
			check(helper, nearestArmoury[0] <= 3, "it went to the armoury (" + nearestArmoury[0] + ")");
			//what ends the walk back early (the trip goal's mayGo) is named in the message: a failure then says which it was
			check(helper, flat(npc[0], start[0]) <= 2, "it is back where it stood (" + flat(npc[0], start[0]) + " blocks off; at " + helper.relativePos(npc[0].blockPosition())
					+ ", armoury " + String.format(java.util.Locale.ROOT, "%.1f", Math.sqrt(npc[0].distanceToSqr(s.armoury.getBlockPos().getCenter())))
					+ " away; target " + npc[0].getTarget() + ", order " + npc[0].getCurrentCommand().type + ", following " + npc[0].getFollowingEntity()
					+ ", sleeping " + npc[0].isSleeping() + ", food " + npc[0].getFoodRemaining() + ", uses armoury " + npc[0].getUseArmoury()
					+ ", nav done " + npc[0].getNavigation().isDone() + ", goals " + npc[0].goalSelector.getAvailableGoals().stream().filter(g -> g.isRunning())
					.map(g -> g.getGoal().getClass().getSimpleName()).toList() + ")");
		});
	}

	/* a Move order (cleared at its first tick; the NPC walks on): a trip made after it comes back to the Move order's spot */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 1600)
	public static void moveOrderTripReturnsToMoveSpot(GameTestHelper helper) {
		Scene s = scene(helper, "aw_guard3");
		NpcPlayerOwned[] npc = {null};
		BlockPos spot = new BlockPos(13, 2, 12);
		Vec3 spotAt = Vec3.atBottomCenterOf(helper.absolutePos(spot));
		boolean[] stocked = {false};
		double[] nearestArmoury = {Double.MAX_VALUE};
		helper.onEachTick(() -> {
			if (npc[0] == null && ready(s)) {
				npc[0] = noWander(soldier(helper, s.owner, 13, 4));
				npc[0].handlePlayerCommand(new NpcCommand.Command(NpcCommand.CommandType.MOVE, helper.absolutePos(spot)));
			}
			if (npc[0] != null && !stocked[0] && npc[0].getCurrentCommand() == NpcCommand.Command.NONE) {
				//the Move order is cleared (it may still be walking): now a sword arrives
				stocked[0] = true;
				stock(s, new ItemStack(Items.IRON_SWORD));
			}
			if (stocked[0]) {
				nearestArmoury[0] = Math.min(nearestArmoury[0], Math.sqrt(npc[0].distanceToSqr(s.armoury.getBlockPos().getCenter())));
			}
		});
		helper.succeedWhen(() -> {
			check(helper, stocked[0], "the Move order cleared");
			check(helper, npc[0].getMainHandItem().is(Items.IRON_SWORD), "it holds the sword");
			check(helper, nearestArmoury[0] <= 3, "it went to the armoury (" + nearestArmoury[0] + ")");
			check(helper, flat(npc[0], spotAt) <= 2, "it is back at the Move order's spot (" + flat(npc[0], spotAt) + " blocks off)");
		});
	}

	/* Guard: only an empty main hand breaks it; a guard with a sword does not walk for a helmet */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 600)
	public static void guardWithWeaponMakesNoTrip(GameTestHelper helper) {
		Scene s = scene(helper, "aw_guard4");
		NpcPlayerOwned[] guard = {null};
		NpcPlayerOwned[] guarded = {null};
		long[] at = {-1};
		helper.onEachTick(() -> {
			if (guard[0] == null && ready(s)) {
				guarded[0] = soldier(helper, s.owner, 13, 13);
				guarded[0].setNoAi(true);
				guard[0] = soldier(helper, s.owner, 12, 13);
				guard[0].setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
				guard[0].handlePlayerCommand(new NpcCommand.Command(NpcCommand.CommandType.GUARD, guarded[0].getId()));
				stock(s, new ItemStack(Items.IRON_HELMET));
				at[0] = helper.getLevel().getGameTime();
			}
			if (guard[0] != null) {
				check(helper, guard[0].distanceTo(guarded[0]) <= 5, "the guard stays beside the guarded NPC (" + guard[0].distanceTo(guarded[0]) + ")");
			}
		});
		helper.succeedWhen(() -> {
			check(helper, at[0] >= 0 && helper.getLevel().getGameTime() - at[0] >= 500, "500 ticks watched");
			check(helper, guard[0].getItemBySlot(EquipmentSlot.HEAD).isEmpty(), "no helmet fetched");
			check(helper, guard[0].getCurrentCommand().type == NpcCommand.CommandType.GUARD, "the Guard order stays");
		});
	}

	/* a Move order's spot is forgotten when a follow starts or a home, upkeep point or order item is set: a later trip returns to where the NPC stood */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 200)
	public static void moveSpotForgottenOnFollowHomeUpkeep(GameTestHelper helper) {
		floor(helper);
		ServerPlayer owner = player(helper, "aw_guard5");
		NpcPlayerOwned npc = soldier(helper, owner, 4, 4);
		BlockPos spot = helper.absolutePos(new BlockPos(12, 2, 12));
		npc.handlePlayerCommand(new NpcCommand.Command(NpcCommand.CommandType.MOVE, spot));
		helper.succeedWhen(() -> {
			check(helper, spot.equals(npc.moveOrderSpot), "the Move order records its spot");
			npc.setFollowingEntity(owner);
			check(helper, npc.moveOrderSpot == null, "a follow forgets the Move spot");
			npc.clearFollowingEntity();
			//the sneak + right-click follow sets the follow itself
			npc.moveOrderSpot = spot;
			owner.setShiftKeyDown(true);
			npc.interact(owner, net.minecraft.world.InteractionHand.MAIN_HAND);
			owner.setShiftKeyDown(false);
			check(helper, "aw_guard5".equals(npc.getFollowingPlayerName()), "sneak + right-click starts the follow: " + npc.getFollowingPlayerName());
			check(helper, npc.moveOrderSpot == null, "a sneak + right-click follow forgets the Move spot");
			npc.clearFollowingEntity();
			npc.moveOrderSpot = spot;
			npc.setHomeSetByPlayer(true);
			check(helper, npc.moveOrderSpot == null, "a home set forgets the Move spot");
			npc.moveOrderSpot = spot;
			npc.setUpkeepAutoPosition(helper.absolutePos(new BlockPos(2, 2, 2)));
			check(helper, npc.moveOrderSpot == null, "an upkeep point set forgets the Move spot");
			npc.moveOrderSpot = spot;
			npc.setUpkeepAutoPosition(helper.absolutePos(new BlockPos(2, 2, 2)));
			check(helper, spot.equals(npc.moveOrderSpot), "the same upkeep point again keeps it");
			npc.setItemStackToSlot(NpcBase.UPKEEP_SLOT, new ItemStack(net.shadowmage.ancientwarfare.npc.init.AWNPCItems.UPKEEP_ORDER.get()));
			check(helper, npc.moveOrderSpot == null, "an upkeep order put in forgets the Move spot");
			npc.moveOrderSpot = spot;
			npc.setItemStackToSlot(NpcBase.ORDER_SLOT, new ItemStack(net.shadowmage.ancientwarfare.npc.init.AWNPCItems.COMBAT_ORDER.get()));
			check(helper, npc.moveOrderSpot == null, "an order item put in forgets the Move spot");
		});
	}
}
