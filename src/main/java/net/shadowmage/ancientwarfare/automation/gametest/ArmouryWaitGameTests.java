package net.shadowmage.ancientwarfare.automation.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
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

import java.util.List;
import java.util.UUID;

/*
 * The armoury waits an owner can see: "nothing in stock" ends when the stock's gear list changes, and the look-at panel
 * says which wait is on and how long it still runs.
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class ArmouryWaitGameTests {
	private static final String TEMPLATE = "automation_empty";
	private static final BlockPos CONTROL = new BlockPos(1, 2, 1);
	private static final BlockPos STORAGE = new BlockPos(3, 2, 3);
	private static final BlockPos ARMOURY = new BlockPos(7, 2, 7);

	private static void check(GameTestHelper helper, boolean condition, String message) {
		if (!condition) {
			helper.fail(message);
		}
	}

	/* a raised stone floor with a rim two blocks high, so nothing walks off it */
	private static void floor(GameTestHelper helper) {
		for (int x = 0; x < 16; x++) {
			for (int z = 0; z < 16; z++) {
				helper.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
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

	private static NpcPlayerOwned archer(GameTestHelper helper, ServerPlayer owner, int x, int z) {
		NpcBase created = AWNPCEntities.createNpc(helper.getLevel(), "combat", "archer", "");
		if (!(created instanceof NpcPlayerOwned npc)) {
			throw new GameTestAssertException("could not create an archer");
		}
		npc.setOwner(owner);
		npc.setFoodRemaining(6000);
		Vec3 pos = Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(x, 2, z)));
		npc.moveTo(pos.x, pos.y, pos.z, 0, 0);
		npc.setHomeAreaAtCurrentPosition();
		npc.setHomeSetByPlayer(true);
		helper.getLevel().addFreshEntity(npc);
		return npc;
	}

	/* the key and arguments of a "Waiting" line on the owner's look-at panel, or null */
	private static net.minecraft.network.chat.contents.TranslatableContents waitLine(NpcPlayerOwned npc, ServerPlayer owner) {
		List<net.minecraft.network.chat.Component> lines = net.shadowmage.ancientwarfare.npc.glance.GlanceLines.build(npc, owner, false).lines();
		for (net.minecraft.network.chat.Component line : lines) {
			if (line.getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents tc && tc.getKey().equals("glance.npc.wait")) {
				return tc;
			}
		}
		return null;
	}

	private static String reasonKey(net.minecraft.network.chat.contents.TranslatableContents wait) {
		return wait.getArgs()[0] instanceof net.minecraft.network.chat.Component c && c.getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents r ? r.getKey() : "?";
	}

	/* an archer waits for a bow nobody has; a bow put in the warehouse ends the wait at its next check, not after a minute */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 800)
	public static void stockWaitEndsWhenBowArrives(GameTestHelper helper) {
		Scene s = scene(helper, "aw_armourywait1");
		NpcPlayerOwned[] archer = {null};
		long[] stocked = {-1};
		helper.onEachTick(() -> {
			if (archer[0] == null && ready(s)) {
				archer[0] = archer(helper, s.owner, 7, 13);
			}
			long now = helper.getLevel().getGameTime();
			if (archer[0] != null && stocked[0] < 0 && archer[0].armouryCooldownUntil > now + 600) {
				//it looked, found nothing and waits: now the bow arrives
				if (!s.warehouse.tryAdd(new ItemStack(Items.BOW)).isEmpty()) {
					throw new GameTestAssertException("the warehouse did not take the bow");
				}
				stocked[0] = now;
			}
			if (stocked[0] >= 0 && archer[0].getMainHandItem().isEmpty()) {
				check(helper, now - stocked[0] <= 400, "still waiting " + (now - stocked[0]) + " ticks after the bow arrived (wait ends at " + archer[0].armouryCooldownUntil + ", now " + now + ")");
			}
		});
		helper.succeedWhen(() -> {
			check(helper, stocked[0] >= 0, "the archer started its wait for stock");
			check(helper, archer[0].getMainHandItem().is(Items.BOW), "it fetched the bow");
		});
	}

	/* the owner's look-at panel says why it waits and how long: nothing in stock, then can't reach */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 400)
	public static void glanceShowsArmouryWait(GameTestHelper helper) {
		Scene s = scene(helper, "aw_armourywait2");
		NpcPlayerOwned[] archer = {null};
		helper.onEachTick(() -> {
			if (archer[0] == null && ready(s)) {
				archer[0] = archer(helper, s.owner, 7, 13);
			}
		});
		helper.succeedWhen(() -> {
			check(helper, archer[0] != null && archer[0].armouryCooldownUntil > helper.getLevel().getGameTime(), "the archer waits");
			net.minecraft.network.chat.contents.TranslatableContents stock = waitLine(archer[0], s.owner);
			check(helper, stock != null, "a Waiting line while it waits for stock");
			check(helper, reasonKey(stock).equals("glance.npc.wait.armoury_stock"), "the reason is no stock: " + reasonKey(stock));
			int secs = (Integer) stock.getArgs()[1];
			check(helper, secs > 0 && secs <= 60, "seconds left " + secs);
			archer[0].armouryUnreachable = true;
			net.minecraft.network.chat.contents.TranslatableContents reach = waitLine(archer[0], s.owner);
			archer[0].armouryUnreachable = false;
			check(helper, reach != null && reasonKey(reach).equals("glance.npc.wait.armoury_reach"), "the reason is can't reach: " + (reach == null ? null : reasonKey(reach)));
			archer[0].armouryCooldownUntil = -1;
			check(helper, waitLine(archer[0], s.owner) == null, "no Waiting line without a wait");
		});
	}
}
