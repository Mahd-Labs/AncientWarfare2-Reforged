package net.shadowmage.ancientwarfare.core.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.core.compat.servercore.ServerCoreFullTicks;
import net.shadowmage.ancientwarfare.core.config.AWCoreStatics;
import net.shadowmage.ancientwarfare.core.init.AWCoreItems;
import net.shadowmage.ancientwarfare.gametest.GameTestSupport;
import net.shadowmage.ancientwarfare.npc.entity.NpcBase;
import net.shadowmage.ancientwarfare.npc.entity.NpcCourier;
import net.shadowmage.ancientwarfare.npc.entity.NpcWorker;
import net.shadowmage.ancientwarfare.npc.gametest.NpcGameTests;
import net.shadowmage.ancientwarfare.npc.init.AWNPCItems;
import net.shadowmage.ancientwarfare.npc.orders.RoutingOrder;
import net.shadowmage.ancientwarfare.npc.orders.WorkOrder;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/*
 * ServerCore's "exclude_ear" tag on our NPCs, vehicles and missiles (servercore_full_ticks). The tests hold both with
 * and without ServerCore: expected = tag present and full rate whenever ServerCore is absent or the switch is on;
 * slowed only with ServerCore and the switch off. With ServerCore (dev run -Pwith_servercore=true) the lanes measure
 * its activation range: no player is in the level, so every entity is out of range after its first 200 ticks.
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class ServerCoreFullTicksGameTests {
	private static final String OWNER = "aw_servercore_ticks";

	private static boolean present() {
		return ServerCoreFullTicks.serverCorePresent();
	}

	/* ServerCore's own per-entity flag (a method its mixin adds to Entity); null without ServerCore */
	private static Boolean excludedByServerCore(Entity e) {
		try {
			Method m = Entity.class.getMethod("servercore$isExcluded");
			return (Boolean) m.invoke(e);
		}
		catch (ReflectiveOperationException ex) {
			return null;
		}
	}

	/* run with the switch set to the given value, restored at once (config statics leak into other tests) */
	private static <T> T withSwitch(boolean on, Supplier<T> action) {
		boolean old = AWCoreStatics.serverCoreFullTicks;
		AWCoreStatics.serverCoreFullTicks = on;
		try {
			return action.get();
		}
		finally {
			AWCoreStatics.serverCoreFullTicks = old;
		}
	}

	/* every AW entity type that is tagged, created straight from its type (constructor only, not added to the level) */
	@GameTest(template = "core_empty", batch = "serverCoreTagCreated")
	public static void everyNpcVehicleAndMissileIsTaggedWhenCreated(GameTestHelper helper) {
		List<String> wrong = new ArrayList<>();
		List<String> notTagged = new ArrayList<>();
		int checked = withSwitch(true, () -> {
			int n = 0;
			for (ResourceLocation id : BuiltInRegistries.ENTITY_TYPE.keySet()) {
				if (!AncientWarfare.MOD_ID.equals(id.getNamespace())) {
					continue;
				}
				Entity e = BuiltInRegistries.ENTITY_TYPE.get(id).create(helper.getLevel());
				if (e == null) {
					continue;
				}
				boolean shouldTag = e instanceof NpcBase || e instanceof net.shadowmage.ancientwarfare.vehicle.entity.VehicleBase
						|| e instanceof net.shadowmage.ancientwarfare.vehicle.missiles.MissileBase;
				boolean tagged = e.getTags().contains(ServerCoreFullTicks.TAG);
				Boolean excluded = excludedByServerCore(e);
				AncientWarfare.LOG.info("SCFACT created {} tag {} servercore excluded {} tickCount {}", id, tagged, excluded, e.tickCount);
				if (shouldTag) {
					n++;
					if (tagged != present()) {
						wrong.add(id + " tag " + tagged);
					}
					if (present() && !Boolean.TRUE.equals(excluded)) {
						wrong.add(id + " ServerCore flag " + excluded);
					}
				}
				else {
					notTagged.add(id.getPath() + "=" + tagged);
					if (tagged) {
						wrong.add(id + " tagged but should not be");
					}
				}
				e.discard();
			}
			return n;
		});
		AncientWarfare.LOG.info("SCFACT servercore present {} checked {} not tagged {}", present(), checked, notTagged);
		helper.assertTrue(checked >= 24, "expected 22 NPC types + vehicle + missile, checked " + checked);
		helper.assertTrue(wrong.isEmpty(), "wrong: " + wrong);
		helper.succeed();
	}

	/* the switch off: a newly created NPC has no tag */
	@GameTest(template = "core_empty", batch = "serverCoreTagCreated")
	public static void switchOffCreatesNoTag(GameTestHelper helper) {
		NpcBase npc = withSwitch(false, () -> GameTestSupport.createNpcWithStarterGear(helper.getLevel(), "courier", "", ""));
		boolean tagged = npc.getTags().contains(ServerCoreFullTicks.TAG);
		Boolean excluded = excludedByServerCore(npc);
		npc.discard();
		helper.assertFalse(tagged, "switch off: created NPC has the tag");
		helper.assertTrue(excluded == null || !excluded, "switch off: ServerCore excludes it anyway");
		helper.succeed();
	}

	/* an NPC saved without the tag (an older world) gets it when it loads; one saved with it loses it with the switch off */
	@GameTest(template = "core_empty", batch = "serverCoreTagLoaded")
	public static void loadAddsOrRemovesTheTag(GameTestHelper helper) {
		NpcBase old = withSwitch(false, () -> GameTestSupport.createNpcWithStarterGear(helper.getLevel(), "worker", "miner", ""));
		CompoundTag untagged = new CompoundTag();
		old.saveWithoutId(untagged);
		untagged.putString("id", BuiltInRegistries.ENTITY_TYPE.getKey(old.getType()).toString());
		old.addTag(ServerCoreFullTicks.TAG);
		CompoundTag tagged = new CompoundTag();
		old.saveWithoutId(tagged);
		tagged.putString("id", untagged.getString("id"));
		old.discard();
		helper.assertTrue(!untagged.getList("Tags", 8).toString().contains(ServerCoreFullTicks.TAG), "first save already has the tag");
		helper.assertTrue(tagged.getList("Tags", 8).toString().contains(ServerCoreFullTicks.TAG), "second save lacks the tag");

		Entity loadedOn = withSwitch(true, () -> EntityType.loadEntityRecursive(untagged, helper.getLevel(), e -> e));
		Entity loadedOff = withSwitch(false, () -> EntityType.loadEntityRecursive(tagged, helper.getLevel(), e -> e));
		Entity loadedOffNoTag = withSwitch(false, () -> EntityType.loadEntityRecursive(untagged, helper.getLevel(), e -> e));
		boolean on = loadedOn.getTags().contains(ServerCoreFullTicks.TAG);
		boolean off = loadedOff.getTags().contains(ServerCoreFullTicks.TAG);
		boolean offNoTag = loadedOffNoTag.getTags().contains(ServerCoreFullTicks.TAG);
		AncientWarfare.LOG.info("SCFACT loaded: old save + switch on -> tag {} servercore excluded {}; tagged save + switch off -> tag {} servercore excluded {}",
				on, excludedByServerCore(loadedOn), off, excludedByServerCore(loadedOff));
		Boolean exOn = excludedByServerCore(loadedOn);
		Boolean exOff = excludedByServerCore(loadedOff);
		loadedOn.discard();
		loadedOff.discard();
		loadedOffNoTag.discard();
		helper.assertTrue(on == present(), "switch on: loaded old NPC tag " + on + ", ServerCore present " + present());
		helper.assertFalse(off, "switch off: the saved tag was kept");
		helper.assertFalse(offNoTag, "switch off: a tag appeared");
		if (present()) {
			helper.assertTrue(Boolean.TRUE.equals(exOn), "switch on: ServerCore does not exclude the loaded old NPC");
			helper.assertTrue(Boolean.FALSE.equals(exOff), "switch off: ServerCore still excludes the NPC whose tag was removed");
		}
		helper.succeed();
	}

	/* how a lane's courier or worker comes into the world */
	private enum Make {
		NEW_ON, NEW_OFF, SAVED_UNTAGGED_LOADED_ON, SAVED_TAGGED_LOADED_OFF;

		boolean fullRateExpected() {
			return !present() || this == NEW_ON || this == SAVED_UNTAGGED_LOADED_ON;
		}
	}

	private static NpcBase make(GameTestHelper helper, Make how, String type, String subType) {
		boolean createOn = how == Make.NEW_ON || how == Make.SAVED_TAGGED_LOADED_OFF;
		NpcBase npc = withSwitch(createOn, () -> GameTestSupport.createNpcWithStarterGear(helper.getLevel(), type, subType, ""));
		if (how == Make.NEW_ON || how == Make.NEW_OFF) {
			return npc;
		}
		npc.setOwnerName(OWNER);
		CompoundTag saved = new CompoundTag();
		npc.saveWithoutId(saved);
		saved.putString("id", BuiltInRegistries.ENTITY_TYPE.getKey(npc.getType()).toString());
		npc.discard();
		boolean loadOn = how == Make.SAVED_UNTAGGED_LOADED_ON;
		return (NpcBase) withSwitch(loadOn, () -> EntityType.loadEntityRecursive(saved, helper.getLevel(), e -> e));
	}

	/* courier on a 62-block route inside the courier_long box; chest count at t=600 and moving ticks after its first 200 */
	private static void courierLane(GameTestHelper helper, Make how) {
		int length = 72;
		for (int x = 0; x < 16; x++) {
			for (int z = 0; z < length; z++) {
				helper.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
			}
		}
		helper.setBlock(new BlockPos(7, 2, 4), Blocks.CHEST);
		helper.setBlock(new BlockPos(7, 2, length - 6), Blocks.CHEST);
		ChestBlockEntity source = (ChestBlockEntity) helper.getLevel().getBlockEntity(helper.absolutePos(new BlockPos(7, 2, 4)));
		ChestBlockEntity target = (ChestBlockEntity) helper.getLevel().getBlockEntity(helper.absolutePos(new BlockPos(7, 2, length - 6)));
		source.setItem(0, new ItemStack(Items.COBBLESTONE, 64));
		NpcCourier npc = (NpcCourier) make(helper, how, "courier", "");
		npc.setOwnerName(OWNER);
		npc.setFoodRemaining(6000);
		Vec3 v = Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(7, 2, 6)));
		npc.moveTo(v.x, v.y, v.z, 0, 0);
		helper.getLevel().addFreshEntity(npc);
		npc.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(AWCoreItems.BACKPACK.get()));
		ItemStack orders = new ItemStack(AWNPCItems.ROUTING_ORDER.get());
		RoutingOrder order = RoutingOrder.getRoutingOrder(orders);
		order.addRoutePoint(Direction.UP, source.getBlockPos());
		order.addRoutePoint(Direction.UP, target.getBlockPos());
		for (int i = 0; i < 20 && order.getEntries().get(0).getRouteType() != RoutingOrder.RouteType.WITHDRAW_ALL_EXCEPT; i++) {
			order.changeRouteType(0, false);
		}
		for (int i = 0; i < 20 && order.getEntries().get(1).getRouteType() != RoutingOrder.RouteType.DEPOSIT_ALL_EXCEPT; i++) {
			order.changeRouteType(1, false);
		}
		order.write(orders);
		npc.setItemStackToSlot(NpcBase.ORDER_SLOT, orders);
		boolean tag = npc.getTags().contains(ServerCoreFullTicks.TAG);
		double[] last = {npc.getX(), npc.getZ()};
		int[] moving = {0, 0};
		helper.onEachTick(() -> {
			long t = helper.getTick();
			double dx = npc.getX() - last[0];
			double dz = npc.getZ() - last[1];
			last[0] = npc.getX();
			last[1] = npc.getZ();
			if (t > 220 && Math.sqrt(dx * dx + dz * dz) > 0.01) {
				moving[0]++;
			}
			if (t > 220 && t <= 240 && Math.sqrt(dx * dx + dz * dz) > 0.01) {
				moving[1]++;
			}
			if (t == 240) {
				AncientWarfare.LOG.info("SCLANE courier {} t=240 moving {}/20 ticks", how, moving[1]);
			}
			if (t >= 600) {
				int delivered = target.countItem(Items.COBBLESTONE);
				AncientWarfare.LOG.info("SCLANE courier {} servercore {} tag {} END moving ticks t 221-600: {}/380, target chest {}", how, present(), tag, moving[0], delivered);
				npc.discard();
				if (how.fullRateExpected()) {
					helper.assertTrue(delivered == 64 && moving[0] > 190, how + ": expected full rate, chest " + delivered + " moving " + moving[0] + "/380");
				}
				else {
					helper.assertTrue(delivered == 0 && moving[0] < 60, how + ": expected ServerCore's slowed rate, chest " + delivered + " moving " + moving[0] + "/380");
				}
				helper.succeed();
			}
		});
	}

	@GameTest(template = "courier_long", timeoutTicks = 640, batch = "serverCoreCourier")
	public static void courierNewSwitchOn(GameTestHelper helper) {
		courierLane(helper, Make.NEW_ON);
	}

	@GameTest(template = "courier_long", timeoutTicks = 640, batch = "serverCoreCourier")
	public static void courierNewSwitchOff(GameTestHelper helper) {
		courierLane(helper, Make.NEW_OFF);
	}

	@GameTest(template = "courier_long", timeoutTicks = 640, batch = "serverCoreCourier")
	public static void courierSavedWithoutTagLoadedSwitchOn(GameTestHelper helper) {
		courierLane(helper, Make.SAVED_UNTAGGED_LOADED_ON);
	}

	@GameTest(template = "courier_long", timeoutTicks = 640, batch = "serverCoreCourier")
	public static void courierSavedWithTagLoadedSwitchOff(GameTestHelper helper) {
		courierLane(helper, Make.SAVED_TAGGED_LOADED_OFF);
	}

	/* a miner 2 blocks from a test worksite: work added in 60 s (t 300-1500), after ServerCore's first 200 ticks */
	private static void workerLane(GameTestHelper helper, Make how) {
		for (int x = 0; x < 16; x++) {
			for (int z = 0; z < 16; z++) {
				helper.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
			}
		}
		BlockPos sitePos = new BlockPos(8, 2, 8);
		helper.setBlock(sitePos, Blocks.BARREL);
		BlockPos absSite = helper.absolutePos(sitePos);
		NpcGameTests.TestWorkSite site = new NpcGameTests.TestWorkSite(absSite, helper.getLevel().getBlockState(absSite));
		helper.getLevel().setBlockEntity(site);
		NpcWorker npc = (NpcWorker) make(helper, how, "worker", "miner");
		npc.setOwnerName(OWNER);
		npc.setFoodRemaining(6000);
		Vec3 v = Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(8, 2, 6)));
		npc.moveTo(v.x, v.y, v.z, 0, 0);
		helper.getLevel().addFreshEntity(npc);
		ItemStack orders = new ItemStack(AWNPCItems.WORK_ORDER.get());
		WorkOrder order = WorkOrder.getWorkOrder(orders);
		order.addWorkPosition(helper.getLevel(), absSite);
		order.write(orders);
		npc.setItemStackToSlot(NpcBase.ORDER_SLOT, orders);
		boolean tag = npc.getTags().contains(ServerCoreFullTicks.TAG);
		double[] at300 = {-1};
		helper.onEachTick(() -> {
			long t = helper.getTick();
			if (t == 300) {
				at300[0] = site.workDone;
			}
			if (t >= 1500) {
				double work = site.workDone - at300[0];
				AncientWarfare.LOG.info("SCLANE worker {} servercore {} tag {} END work in 60 s (t 300-1500): {}", how, present(), tag, String.format("%.2f", work));
				npc.discard();
				if (how.fullRateExpected()) {
					helper.assertTrue(work > 25, how + ": expected full rate, work " + work);
				}
				else {
					helper.assertTrue(work < 12, how + ": expected ServerCore's slowed rate, work " + work);
				}
				helper.succeed();
			}
		});
	}

	@GameTest(template = "npc_empty", timeoutTicks = 1700, batch = "serverCoreWorker")
	public static void workerNewSwitchOn(GameTestHelper helper) {
		workerLane(helper, Make.NEW_ON);
	}

	@GameTest(template = "npc_empty", timeoutTicks = 1700, batch = "serverCoreWorker")
	public static void workerNewSwitchOff(GameTestHelper helper) {
		workerLane(helper, Make.NEW_OFF);
	}

	@GameTest(template = "npc_empty", timeoutTicks = 1700, batch = "serverCoreWorker")
	public static void workerSavedWithoutTagLoadedSwitchOn(GameTestHelper helper) {
		workerLane(helper, Make.SAVED_UNTAGGED_LOADED_ON);
	}
}
