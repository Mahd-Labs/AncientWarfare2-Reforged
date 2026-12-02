package net.shadowmage.ancientwarfare.npc.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.core.network.NetworkHandler;
import net.shadowmage.ancientwarfare.npc.container.ContainerNpcInventory;
import net.shadowmage.ancientwarfare.npc.entity.NpcBase;
import net.shadowmage.ancientwarfare.npc.entity.NpcPlayerOwned;
import net.shadowmage.ancientwarfare.npc.init.AWNPCEntities;

import java.util.UUID;

/*
 * On the NPC screen a creative stranger opened to promote, a packet that carries Promote together with other keys is
 * taken as Promote alone: no other key of it (name, repack, Stand ground) is processed.
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class PromoteOnlyPacketGameTests {
	private static final String TEMPLATE = "npc_empty";

	private static void check(GameTestHelper helper, boolean condition, String message) {
		if (!condition) {
			helper.fail(message);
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

	private static String screenName(ContainerNpcInventory screen) throws ReflectiveOperationException {
		java.lang.reflect.Field f = ContainerNpcInventory.class.getDeclaredField("name");
		f.setAccessible(true);
		return (String) f.get(screen);
	}

	@GameTest(template = TEMPLATE, timeoutTicks = 40, batch = "promoteOnlyPacket")
	public static void promoteWithOtherKeysTakesOnlyPromote(GameTestHelper helper) throws ReflectiveOperationException {
		if (net.shadowmage.ancientwarfare.gametest.GameTestSupport.skipMockServerPlayerTestWithEpicFight(helper, "promoteWithOtherKeysTakesOnlyPromote")) {
			return;
		}
		for (int x = 0; x < 16; x++) {
			for (int z = 0; z < 16; z++) {
				helper.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
			}
		}
		ServerPlayer stranger = playerWithConnection(helper, "aw_po_stranger", GameType.CREATIVE);
		try {
			String ownerName = "aw_po_owner";
			ServerPlayer owner = net.neoforged.neoforge.common.util.FakePlayerFactory.get(helper.getLevel(),
					new com.mojang.authlib.GameProfile(UUID.nameUUIDFromBytes(ownerName.getBytes(java.nio.charset.StandardCharsets.UTF_8)), ownerName));
			NpcBase created = AWNPCEntities.createNpc(helper.getLevel(), "combat", "soldier", "");
			if (!(created instanceof NpcPlayerOwned npc)) {
				throw new GameTestAssertException("could not create a soldier");
			}
			npc.setOwner(owner);
			npc.setFoodRemaining(6000);
			npc.setNoAi(true);
			Vec3 pos = Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(8, 2, 8)));
			npc.moveTo(pos.x, pos.y, pos.z, 0, 0);
			npc.setHomeAreaAtCurrentPosition();
			helper.getLevel().addFreshEntity(npc);
			npc.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
			npc.getLevelingStats().setLevel(10);
			boolean pursueBefore = npc.getDoNotPursue();

			ContainerNpcInventory screen = ContainerNpcInventory.openedToPromote(
					() -> (ContainerNpcInventory) NetworkHandler.createContainerForTest(NetworkHandler.GUI_NPC_INVENTORY, stranger, npc.getId(), 0, 0));
			String nameBefore = screenName(screen);
			CompoundTag packet = new CompoundTag();
			packet.putBoolean("promote", true);
			packet.putString("customName", "renamed by a stranger");
			packet.putBoolean("donotpursue", !pursueBefore);
			packet.putBoolean("repack", true);
			screen.handlePacketData(packet);
			check(helper, npc.getTier() == 2, "Promote in the mixed packet was not taken: tier " + npc.getTier());
			check(helper, nameBefore.equals(screenName(screen)), "the name in the same packet was taken: \"" + screenName(screen) + "\"");
			check(helper, !npc.isRemoved(), "the repack in the same packet was taken");
			check(helper, npc.getDoNotPursue() == pursueBefore, "Stand ground in the same packet was taken");
			npc.discard();
		}
		finally {
			helper.getLevel().getServer().getPlayerList().remove(stranger);
		}
		helper.succeed();
	}
}
