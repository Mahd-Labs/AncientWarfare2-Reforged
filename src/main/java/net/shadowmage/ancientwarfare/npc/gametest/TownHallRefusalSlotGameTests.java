package net.shadowmage.ancientwarfare.npc.gametest;

import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.npc.init.AWNPCBlocks;
import net.shadowmage.ancientwarfare.structure.gamedata.StructureEntry;

import java.util.ArrayList;
import java.util.List;

import static net.shadowmage.ancientwarfare.npc.gametest.CapitalClaimGameTests.*;

/*
 * A town hall placement refused in an unclaimed capital: the client has already taken the item from its hotbar, so the
 * server sends the held slot back (with the count it still has).
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class TownHallRefusalSlotGameTests {
	private static final String TEMPLATE = "npc_empty";

	@GameTest(template = TEMPLATE, timeoutTicks = 60, batch = "townHallRefusalSlot")
	public static void refusedTownHallResendsTheHeldSlot(GameTestHelper helper) {
		if (net.shadowmage.ancientwarfare.gametest.GameTestSupport.skipMockServerPlayerTestWithEpicFight(helper, "refusedTownHallResendsTheHeldSlot")) {
			return;
		}
		StructureEntry e = town(helper, null);
		MinecraftServer server = helper.getLevel().getServer();
		String name = "aw_thrs_player";
		net.minecraft.server.network.CommonListenerCookie cookie = net.minecraft.server.network.CommonListenerCookie.createInitial(new GameProfile(id(name), name), false);
		List<String> bar = new ArrayList<>();
		ServerPlayer p = new ServerPlayer(server, helper.getLevel(), cookie.gameProfile(), cookie.clientInformation()) {
			@Override
			public boolean isSpectator() {
				return false;
			}

			@Override
			public void sendSystemMessage(net.minecraft.network.chat.Component message, boolean overlay) {
				if (overlay && message.getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents t) {
					bar.add(t.getKey());
				}
			}
		};
		net.minecraft.network.Connection connection = new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.SERVERBOUND);
		io.netty.channel.embedded.EmbeddedChannel channel = new io.netty.channel.embedded.EmbeddedChannel(connection);
		server.getPlayerList().placeNewPlayer(connection, p, cookie);
		try {
			p.setGameMode(GameType.SURVIVAL);
			BlockPos stand = helper.absolutePos(new BlockPos(6, 2, 6));
			p.teleportTo(helper.getLevel(), stand.getX() + 0.5, stand.getY(), stand.getZ() + 0.5, 0, 0);
			p.getInventory().clearContent();
			p.getInventory().selected = 3;
			BlockPos rel = new BlockPos(10, 2, 10);
			helper.setBlock(rel.below(), Blocks.STONE);
			helper.setBlock(rel, Blocks.AIR);
			p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(AWNPCBlocks.TOWN_HALL_ITEM.get(), 2));
			channel.outboundMessages().clear();
			BlockPos floor = helper.absolutePos(rel.below());
			p.getMainHandItem().useOn(new UseOnContext(p, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(floor).add(0, 0.5, 0), Direction.UP, floor, false)));
			check(helper.getBlockState(rel).getBlock() != AWNPCBlocks.TOWN_HALL.get() && bar.contains("guistrings.capital.claim_first"), "not refused: " + bar);
			check(p.getMainHandItem().getCount() == 2, "the server took an item: " + p.getMainHandItem());
			List<String> seen = new ArrayList<>();
			boolean resent = false;
			for (Object m : channel.outboundMessages()) {
				seen.add(m.getClass().getSimpleName());
				if (m instanceof ClientboundContainerSetSlotPacket s && s.getContainerId() == -2 && s.getSlot() == 3
						&& s.getItem().is(AWNPCBlocks.TOWN_HALL_ITEM.get()) && s.getItem().getCount() == 2) {
					resent = true;
				}
			}
			check(resent, "the held slot (3, 2 town halls) was not sent back; sent: " + seen);
		}
		finally {
			retire(e);
			server.getPlayerList().remove(p);
		}
		helper.succeed();
	}
}
