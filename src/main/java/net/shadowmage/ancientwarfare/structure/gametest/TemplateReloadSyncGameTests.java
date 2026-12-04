package net.shadowmage.ancientwarfare.structure.gametest;

import com.mojang.authlib.GameProfile;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.core.network.NetworkHandler;
import net.shadowmage.ancientwarfare.structure.network.PacketStructure;
import net.shadowmage.ancientwarfare.structure.network.PacketStructureRemove;
import net.shadowmage.ancientwarfare.structure.template.StructureTemplateManager;

import java.util.UUID;

/*
 * /awstructure reload with a player online. The reload used to send every player one remove packet and one full
 * template packet per template while it ran (over 1300 of each), all queued at once, and a 2 GB server ran out of
 * memory. Now a reload sends nothing while it runs and one template name list per player at its end. The test runs the
 * real command with a connected player and takes the packets sent to that player (NetworkHandler.sentForTests).
 * Not covered: the network path itself and a real client asking for templates again after the list.
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class TemplateReloadSyncGameTests {

	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = "automation_empty", batch = "template_reload_sync", timeoutTicks = 200)
	public static void reloadSendsOneNameListNotEveryTemplate(GameTestHelper helper) {
		if (net.shadowmage.ancientwarfare.gametest.GameTestSupport.skipMockServerPlayerTestWithEpicFight(helper, "reloadSendsOneNameListNotEveryTemplate")) {
			return;
		}
		ServerLevel level = helper.getLevel();
		MinecraftServer server = level.getServer();
		String name = "AwReloadSync";
		net.minecraft.server.network.CommonListenerCookie cookie = net.minecraft.server.network.CommonListenerCookie.createInitial(new GameProfile(UUID.nameUUIDFromBytes(name.getBytes()), name), false);
		ServerPlayer player = new ServerPlayer(server, level, cookie.gameProfile(), cookie.clientInformation());
		net.minecraft.network.Connection connection = new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.SERVERBOUND);
		new io.netty.channel.embedded.EmbeddedChannel(connection);
		server.getPlayerList().placeNewPlayer(connection, player, cookie);
		int[] full = new int[1];
		int[] removes = new int[1];
		int[] lists = new int[1];
		int[] listedNames = new int[1];
		int[] other = new int[1];
		int before = StructureTemplateManager.getLoadedTemplates().size();
		int after;
		try {
			NetworkHandler.sentForTests = (to, pkt) -> {
				if (to != player) {
					return;
				}
				if (pkt instanceof PacketStructureRemove) {
					removes[0]++;
				} else if (pkt instanceof PacketStructure structure && structure.packetData.contains("singleStructure")) {
					full[0]++;
				} else if (pkt instanceof PacketStructure structure && structure.packetData.contains("structureList")) {
					lists[0]++;
					listedNames[0] = structure.packetData.getList("structureList", Tag.TAG_STRING).size();
				} else {
					other[0]++;
				}
			};
			server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), "awstructure reload");
			after = StructureTemplateManager.getLoadedTemplates().size();
		}
		finally {
			NetworkHandler.sentForTests = null;
			server.getPlayerList().remove(player);
		}
		String counts = "full template packets " + full[0] + ", remove packets " + removes[0] + ", name lists " + lists[0] + " (" + listedNames[0] + " names), other " + other[0] + ", templates " + before + " -> " + after;
		AncientWarfare.LOG.info("GameTest template reload sync: {}", counts);
		helper.assertTrue(before > 1000 && after == before, "templates before and after the reload: " + counts);
		helper.assertTrue(full[0] == 0, "the reload sent full templates to the player: " + counts);
		helper.assertTrue(removes[0] == 0, "the reload sent one remove per template to the player: " + counts);
		helper.assertTrue(lists[0] == 1 && listedNames[0] == after, "the player did not get one name list of every template: " + counts);
		helper.succeed();
	}
}
