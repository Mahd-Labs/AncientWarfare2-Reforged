package net.shadowmage.ancientwarfare.npc.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.core.network.NetworkHandler;
import net.shadowmage.ancientwarfare.npc.container.ContainerNpcInventory;
import net.shadowmage.ancientwarfare.npc.entity.NpcBase;
import net.shadowmage.ancientwarfare.npc.entity.NpcTrader;
import net.shadowmage.ancientwarfare.npc.init.AWNPCEntities;

import java.util.UUID;

/*
 * A creative player who is not a trader's owner or on its team reaches the trader's NPC screen with a sneak click and
 * promotes it for free; a plain click still opens the trade screen, for them and for survival strangers (who also
 * trade on a sneak click).
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class CreativeOpensTraderGameTests {
	private static final String TEMPLATE = "npc_empty";

	private static void check(GameTestHelper helper, boolean condition, String message) {
		if (!condition) {
			throw new GameTestAssertException(message);
		}
	}

	private static void floor(GameTestHelper helper) {
		for (int x = 0; x < 16; x++) {
			for (int z = 0; z < 16; z++) {
				helper.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
			}
		}
	}

	private static ServerPlayer playerWithConnection(GameTestHelper helper, String name, GameType mode) {
		net.minecraft.server.MinecraftServer server = helper.getLevel().getServer();
		net.minecraft.server.network.CommonListenerCookie cookie = net.minecraft.server.network.CommonListenerCookie.createInitial(
				new com.mojang.authlib.GameProfile(UUID.randomUUID(), name), false);
		ServerPlayer p = new ServerPlayer(server, helper.getLevel(), cookie.gameProfile(), cookie.clientInformation()) {
			@Override
			public boolean isSpectator() {
				return false;
			}
		};
		net.minecraft.network.Connection connection = new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.SERVERBOUND);
		new io.netty.channel.embedded.EmbeddedChannel(connection);
		server.getPlayerList().placeNewPlayer(connection, p, cookie);
		p.setGameMode(mode);
		Vec3 at = Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(7, 2, 8)));
		p.teleportTo(helper.getLevel(), at.x, at.y, at.z, 0, 0);
		return p;
	}

	/* a fed trader at level 10 (Promote offered), owned by someone else */
	private static NpcTrader trader(GameTestHelper helper, String ownerName) {
		NpcBase created = AWNPCEntities.createNpc(helper.getLevel(), "trader", "", "");
		if (!(created instanceof NpcTrader npc)) {
			throw new GameTestAssertException("could not create a trader");
		}
		npc.setOwner(net.neoforged.neoforge.common.util.FakePlayerFactory.get(helper.getLevel(),
				new com.mojang.authlib.GameProfile(UUID.nameUUIDFromBytes(ownerName.getBytes(java.nio.charset.StandardCharsets.UTF_8)), ownerName)));
		npc.setFoodRemaining(6000);
		npc.setNoAi(true);
		Vec3 pos = Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(8, 2, 8)));
		npc.moveTo(pos.x, pos.y, pos.z, 0, 0);
		npc.setHomeAreaAtCurrentPosition();
		helper.getLevel().addFreshEntity(npc);
		npc.getLevelingStats().setLevel(10);
		return npc;
	}

	/* the player the trader is trading with (null: none) */
	private static Player tradingWith(NpcTrader npc) throws ReflectiveOperationException {
		java.lang.reflect.Field f = NpcTrader.class.getDeclaredField("trader");
		f.setAccessible(true);
		return (Player) f.get(npc);
	}

	/*
	 * A click on the trader. The test's connection can't carry NeoForge's open-screen packet ("may not be sent to the
	 * client"); that refusal, thrown while a screen opens, is taken as opened. Returns the screen kind that opened
	 * ("npc" for the NPC screen, "trade" when a trade started, "" for none).
	 */
	private static String click(NpcTrader npc, ServerPlayer player, boolean sneak) throws ReflectiveOperationException {
		player.setShiftKeyDown(sneak);
		boolean opened;
		try {
			opened = npc.interact(player, InteractionHand.MAIN_HAND).consumesAction();
		}
		catch (RuntimeException e) {
			if (!String.valueOf(e.getMessage()).contains("advanced_open_screen")) {
				throw e;
			}
			opened = true;
		}
		finally {
			player.setShiftKeyDown(false);
		}
		if (tradingWith(npc) == player) {
			npc.closeTrade();
			return "trade";
		}
		return opened ? "npc" : "";
	}

	/* 1: a creative stranger's sneak click opens the NPC screen (no trade) and Promote there is free */
	@GameTest(template = TEMPLATE, timeoutTicks = 40, batch = "creativeOpensTrader")
	public static void creativeStrangerSneakOpensAndPromotes(GameTestHelper helper) throws ReflectiveOperationException {
		if (net.shadowmage.ancientwarfare.gametest.GameTestSupport.skipMockServerPlayerTestWithEpicFight(helper, "creativeStrangerSneakOpensAndPromotes")) {
			return;
		}
		floor(helper);
		ServerPlayer stranger = playerWithConnection(helper, "aw_ct_open1", GameType.CREATIVE);
		try {
			NpcTrader npc = trader(helper, "aw_ct_owner1");
			stranger.experienceLevel = 0;
			check(helper, "npc".equals(click(npc, stranger, true)), "the creative stranger's sneak click did not open the NPC screen");
			ContainerNpcInventory screen = ContainerNpcInventory.openedToPromote(
					() -> (ContainerNpcInventory) NetworkHandler.createContainerForTest(NetworkHandler.GUI_NPC_INVENTORY, stranger, npc.getId(), 0, 0));
			CompoundTag promote = new CompoundTag();
			promote.putBoolean("promote", true);
			promote.putString("customName", "renamed");
			screen.handlePacketData(promote);
			check(helper, npc.getTier() == 2 && stranger.experienceLevel == 0, "the creative stranger did not promote the trader for free: tier " + npc.getTier());
			screen.sendInitData();
			check(helper, screen.lastInitSent != null && !screen.lastInitSent.getBoolean("mayCommand"), "the stranger's screen may command the trader");
		}
		finally {
			helper.getLevel().getServer().getPlayerList().remove(stranger);
		}
		helper.succeed();
	}

	/* 2: a plain click still trades, for a creative stranger and a survival stranger; a survival stranger's sneak click trades too */
	@GameTest(template = TEMPLATE, timeoutTicks = 40, batch = "creativeOpensTrader")
	public static void plainClickStillTrades(GameTestHelper helper) throws ReflectiveOperationException {
		if (net.shadowmage.ancientwarfare.gametest.GameTestSupport.skipMockServerPlayerTestWithEpicFight(helper, "plainClickStillTrades")) {
			return;
		}
		floor(helper);
		ServerPlayer creative = playerWithConnection(helper, "aw_ct_open2", GameType.CREATIVE);
		ServerPlayer survival = playerWithConnection(helper, "aw_ct_open3", GameType.SURVIVAL);
		try {
			NpcTrader npc = trader(helper, "aw_ct_owner2");
			check(helper, "trade".equals(click(npc, creative, false)), "a creative stranger's plain click did not trade");
			check(helper, "trade".equals(click(npc, survival, false)), "a survival stranger's plain click did not trade");
			check(helper, "trade".equals(click(npc, survival, true)), "a survival stranger's sneak click did not trade");
			check(helper, npc.getTier() == 1, "the trader's tier changed");
		}
		finally {
			helper.getLevel().getServer().getPlayerList().remove(creative);
			helper.getLevel().getServer().getPlayerList().remove(survival);
		}
		helper.succeed();
	}
}
