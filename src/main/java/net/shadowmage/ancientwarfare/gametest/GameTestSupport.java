package net.shadowmage.ancientwarfare.gametest;

import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.fml.ModList;
import net.shadowmage.ancientwarfare.AncientWarfare;

/*
 * Shared GameTest helpers.
 * Tests that need GameTestHelper.makeMockServerPlayerInLevel() cannot run with Epic Fight installed: Epic Fight sends
 * its own data packet when the mock player is placed, and NeoForge refuses it on the mock connection, which never
 * negotiated Epic Fight's channel. Such a test is skipped (passed, with a log line) when Epic Fight
 * is loaded; without Epic Fight nothing changes.
 */
public final class GameTestSupport {
	private GameTestSupport() {}

	/*
	 * Time and weather on the GameTest server (the flaky worker tests). The failing workers stood
	 * still because it was night: dayTime 13301-18618 in the failure messages, shouldBeAtHome true, only NpcAIMoveHome
	 * running. The day cycle ran on across batches, so whether the default batches reached dusk depended on how long the
	 * batches before them took; owned workers rightly go home at night. On a GameTest server the day and weather cycles
	 * are now off, the time is noon (6000) and the sky clear. The night and rain batches set their own time and weather
	 * in @BeforeBatch and put noon / clear back in @AfterBatch, as before.
	 * -Daw.gametest.world=natural keeps the vanilla cycles; =rain starts with rain (to see which tests need dry weather).
	 */
	public static void init() {
		GameTestStallGuard.init(); //a test that never starts fails the run instead of hanging it
		net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.server.ServerStartedEvent event) -> {
			if (!(event.getServer() instanceof net.minecraft.gametest.framework.GameTestServer)) {
				return;
			}
			String mode = System.getProperty("aw.gametest.world", "noon");
			if ("natural".equals(mode)) {
				return;
			}
			event.getServer().getGameRules().getRule(net.minecraft.world.level.GameRules.RULE_WEATHER_CYCLE).set(false, event.getServer());
			event.getServer().getGameRules().getRule(net.minecraft.world.level.GameRules.RULE_DAYLIGHT).set(false, event.getServer());
			for (net.minecraft.server.level.ServerLevel level : event.getServer().getAllLevels()) {
				level.setDayTime(6000);
				if ("rain".equals(mode)) {
					level.setWeatherParameters(0, 1000000, true, false);
					level.setRainLevel(1F);
				} else {
					level.setWeatherParameters(1000000, 0, false, false);
					level.setRainLevel(0F);
				}
			}
			AncientWarfare.LOG.info("GameTest server: day and weather cycles off, noon, weather {}", "rain".equals(mode) ? "rain" : "clear");
		});
	}

	public static boolean skipMockServerPlayerTestWithEpicFight(GameTestHelper helper, String testName) {
		if (ModList.get().isLoaded("epicfight")) {
			AncientWarfare.LOG.warn("GameTest {} SKIPPED: it needs a mock server player, which cannot be placed while Epic Fight is installed", testName);
			helper.succeed();
			return true;
		}
		return false;
	}

	/*
	 * A screen the client closes as it sends a packet (Repack, the structure builder's Done): the menu is open on the
	 * server, its slot updates are dropped by the client, and the stacks the client accepts through the player's own
	 * inventory menu are recorded in the returned list.
	 */
	public static java.util.List<net.minecraft.world.item.ItemStack> openForClientClose(net.minecraft.server.level.ServerPlayer player, net.minecraft.world.inventory.AbstractContainerMenu menu) {
		java.util.List<net.minecraft.world.item.ItemStack> accepted = new java.util.ArrayList<>();
		menu.setSynchronizer(new SlotRecorder(new java.util.ArrayList<>()));
		player.containerMenu = menu;
		player.inventoryMenu.setSynchronizer(new SlotRecorder(accepted));
		accepted.clear();
		return accepted;
	}

	/*
	 * The server after the client closed the screen: two player ticks as ServerPlayer.tick runs them (the open menu sends
	 * its changes, a menu that is no longer valid is closed), the client's close packet (handleContainerClose) between
	 * them, and the inventory menu's changes.
	 */
	public static void runAfterClientClose(net.minecraft.server.level.ServerPlayer player) {
		for (int tick = 0; tick < 2; tick++) {
			player.containerMenu.broadcastChanges();
			if (!player.containerMenu.stillValid(player)) {
				player.closeContainer();
			}
			if (player.containerMenu != player.inventoryMenu) {
				player.doCloseContainer();
			}
		}
		player.inventoryMenu.broadcastChanges();
	}

	public record SlotRecorder(java.util.List<net.minecraft.world.item.ItemStack> sent) implements net.minecraft.world.inventory.ContainerSynchronizer {
		@Override
		public void sendInitialData(net.minecraft.world.inventory.AbstractContainerMenu menu, net.minecraft.core.NonNullList<net.minecraft.world.item.ItemStack> items, net.minecraft.world.item.ItemStack carried, int[] data) {
		}

		@Override
		public void sendSlotChange(net.minecraft.world.inventory.AbstractContainerMenu menu, int slot, net.minecraft.world.item.ItemStack stack) {
			sent.add(stack.copy());
		}

		@Override
		public void sendCarriedChange(net.minecraft.world.inventory.AbstractContainerMenu menu, net.minecraft.world.item.ItemStack stack) {
		}

		@Override
		public void sendDataChange(net.minecraft.world.inventory.AbstractContainerMenu menu, int id, int value) {
		}
	}

	/*
	 * An NPC of the subtype with the subtype's iron item in hand ("soldier": an iron sword), as the older tests expect.
	 * No spawner does this any more: every spawned NPC arrives empty-handed.
	 */
	public static net.shadowmage.ancientwarfare.npc.entity.NpcBase createNpcWithStarterGear(net.minecraft.world.level.Level level, String type, String subType, String faction) {
		net.shadowmage.ancientwarfare.npc.entity.NpcBase npc = net.shadowmage.ancientwarfare.npc.init.AWNPCEntities.createNpc(level, type, subType, faction);
		net.shadowmage.ancientwarfare.npc.init.AWNPCEntities.NpcDeclaration dec = net.shadowmage.ancientwarfare.npc.init.AWNPCEntities.getNpcDeclaration(type);
		if (npc != null && dec != null && !subType.isEmpty()) {
			net.minecraft.world.item.ItemStack gear = dec.getSubtypeEquipment(subType);
			if (!gear.isEmpty()) {
				npc.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND, gear);
			}
		}
		return npc;
	}
}
