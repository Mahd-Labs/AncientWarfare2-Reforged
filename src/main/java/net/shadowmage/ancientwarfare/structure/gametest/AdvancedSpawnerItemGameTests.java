package net.shadowmage.ancientwarfare.structure.gametest;

import net.minecraft.core.NonNullList;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.items.IItemHandlerModifiable;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.core.container.ContainerBase;
import net.shadowmage.ancientwarfare.core.network.NetworkHandler;
import net.shadowmage.ancientwarfare.core.util.ItemTools;
import net.shadowmage.ancientwarfare.structure.AWStructureTab;
import net.shadowmage.ancientwarfare.structure.container.ContainerSpawnerAdvanced;
import net.shadowmage.ancientwarfare.structure.container.ContainerSpawnerAdvancedInventoryBase;
import net.shadowmage.ancientwarfare.structure.container.ContainerSpawnerAdvancedInventoryItem;
import net.shadowmage.ancientwarfare.structure.init.AWStructureBlocks;
import net.shadowmage.ancientwarfare.structure.init.AWStructureItems;
import net.shadowmage.ancientwarfare.structure.item.ItemSpawnerPlacer;
import net.shadowmage.ancientwarfare.structure.tile.SpawnerSettings;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

/*
 * An advanced spawner item from a plain /give carries no spawner settings. Its item key (and shift + key) built a
 * container that threw "stack must have correct data!!", so nothing opened and the server logged an error. The item
 * now opens with the default settings, the same ones placing it or the creative tab item gives.
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class AdvancedSpawnerItemGameTests {

	private static ServerPlayer player(GameTestHelper helper, String name) {
		return net.neoforged.neoforge.common.util.FakePlayerFactory.get(helper.getLevel(),
				new com.mojang.authlib.GameProfile(UUID.nameUUIDFromBytes(name.getBytes(StandardCharsets.UTF_8)), name));
	}

	private static boolean hasSettings(ItemStack stack) {
		//noinspection ConstantConditions
		return ItemTools.hasTag(stack) && ItemTools.getTag(stack).contains("spawnerSettings");
	}

	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = "automation_empty")
	public static void givenAdvancedSpawnerOpensWithDefaultSettings(GameTestHelper helper) {
		ServerPlayer player = player(helper, "aw2_spawner_give");
		try {
			ItemStack given = new ItemStack(AWStructureBlocks.ADVANCED_SPAWNER_ITEM.get());
			player.setItemInHand(InteractionHand.MAIN_HAND, given);
			helper.assertFalse(hasSettings(given), "a fresh stack already carries spawner settings, the test proves nothing");
			ContainerBase c = NetworkHandler.createContainerForTest(NetworkHandler.GUI_SPAWNER_ADVANCED, player, 0, 0, 0);
			helper.assertTrue(c instanceof ContainerSpawnerAdvanced, "the item key GUI did not open for a given advanced spawner: " + c);
			ContainerSpawnerAdvanced settingsGui = (ContainerSpawnerAdvanced) c;
			helper.assertTrue(settingsGui.settings != null && settingsGui.settings.getSpawnGroups().size() == 1,
					"the GUI does not hold the default settings (one spawn group)");
			helper.assertTrue(hasSettings(player.getMainHandItem()), "the held stack did not get the default settings");

			ItemStack givenToo = new ItemStack(AWStructureBlocks.ADVANCED_SPAWNER_ITEM.get());
			player.setItemInHand(InteractionHand.MAIN_HAND, givenToo);
			c = NetworkHandler.createContainerForTest(NetworkHandler.GUI_SPAWNER_ADVANCED_INVENTORY, player, 0, 0, 0);
			helper.assertTrue(c instanceof ContainerSpawnerAdvancedInventoryItem, "the shift + key GUI did not open for a given advanced spawner: " + c);

			NonNullList<ItemStack> tab = NonNullList.create();
			AWStructureTab.getSubBlocks(AWStructureBlocks.ADVANCED_SPAWNER.get(), tab);
			helper.assertTrue(tab.size() == 1 && hasSettings(tab.get(0)), "the creative tab spawner has no settings");
			ItemStack creative = tab.get(0);
			CompoundTag before = ItemTools.getTag(creative).getCompound("spawnerSettings").copy();
			CompoundTag custom = before.copy();
			custom.putInt("playerRange", 5);
			ItemTools.setTagInfo(creative, "spawnerSettings", custom);
			player.setItemInHand(InteractionHand.MAIN_HAND, creative);
			c = NetworkHandler.createContainerForTest(NetworkHandler.GUI_SPAWNER_ADVANCED, player, 0, 0, 0);
			helper.assertTrue(c instanceof ContainerSpawnerAdvanced, "the GUI did not open for a spawner with settings");
			helper.assertTrue(ItemTools.getTag(player.getMainHandItem()).getCompound("spawnerSettings").equals(custom),
					"opening the GUI changed the settings a stack already had");
			helper.succeed();
		}
		finally {
			player.containerMenu = player.inventoryMenu;
		}
	}

	/*
	 * The shift + key screen of a spawner placer read the placer's settings only when the placer had none, so a
	 * configured placer opened with empty settings and closing the screen wrote those empty settings over its data.
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = "automation_empty")
	public static void configuredSpawnerPlacerKeepsSettingsThroughShiftScreen(GameTestHelper helper) {
		ServerPlayer player = player(helper, "aw2_spawner_placer");
		try {
			SpawnerSettings configured = SpawnerSettings.getDefaultSettings();
			configured.setPlayerRange(5);
			configured.setSpawnRange(3);
			((IItemHandlerModifiable) configured.getInventory()).setStackInSlot(0, new ItemStack(Items.DIAMOND, 7));
			CompoundTag data = configured.writeToNBT(new CompoundTag());
			ItemStack placer = new ItemStack(AWStructureItems.SPAWNER_PLACER.get());
			ItemSpawnerPlacer.setSpawnerData(placer, data.copy());
			player.setItemInHand(InteractionHand.MAIN_HAND, placer);

			ContainerBase c = NetworkHandler.createContainerForTest(NetworkHandler.GUI_SPAWNER_ADVANCED_INVENTORY, player, 0, 0, 0);
			helper.assertTrue(c instanceof ContainerSpawnerAdvancedInventoryItem, "the shift + key GUI did not open for a spawner placer: " + c);
			ItemStack slot0 = c.getSlot(0).getItem();
			helper.assertTrue(slot0.getItem() == Items.DIAMOND && slot0.getCount() == 7,
					"the shift + key GUI did not show the placer's settings inventory, slot 0 holds " + slot0);

			// closing the screen sends the screen's settings back to the server
			SpawnerSettings shown = screenSettings(c);
			CompoundTag packet = new CompoundTag();
			packet.put("spawnerSettings", shown.writeToNBT(new CompoundTag()));
			c.handlePacketData(packet);

			CompoundTag after = ItemSpawnerPlacer.getSpawnerData(player.getMainHandItem());
			SpawnerSettings kept = new SpawnerSettings();
			kept.readFromNBT(after);
			helper.assertTrue(kept.getPlayerRange() == 5 && kept.getSpawnRange() == 3 && kept.getSpawnGroups().size() == 1,
					"closing the shift + key GUI changed the placer's settings: " + after);
			helper.assertTrue(after.equals(data), "the placer's settings after close differ from before: " + after + " vs " + data);
			helper.succeed();
		}
		finally {
			player.containerMenu = player.inventoryMenu;
		}
	}

	private static SpawnerSettings screenSettings(ContainerBase c) {
		try {
			java.lang.reflect.Field f = ContainerSpawnerAdvancedInventoryBase.class.getDeclaredField("settings");
			f.setAccessible(true);
			return (SpawnerSettings) f.get(c);
		}
		catch (ReflectiveOperationException e) {
			throw new IllegalStateException(e);
		}
	}
}
