package net.shadowmage.ancientwarfare.core.gametest;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.core.container.ContainerBase;
import net.shadowmage.ancientwarfare.core.network.NetworkHandler;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/*
 * The menu a client uses when it cannot build an Ancient Warfare container (no block entity or entity there yet): it has
 * no slots, and the server's contents, slot and data updates for that window must be ignored, not thrown on (a packet that
 * throws disconnects the client). Its screen then closes itself.
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class GuiPlaceholderGameTests {

	private static void check(boolean condition, String message) {
		if (!condition) {
			throw new GameTestAssertException(message);
		}
	}

	@GameTest(template = "core_empty")
	public static void placeholderMenuIgnoresServerSlotUpdates(GameTestHelper helper) {
		var player = net.neoforged.neoforge.common.util.FakePlayerFactory.get(helper.getLevel(),
				new com.mojang.authlib.GameProfile(UUID.nameUUIDFromBytes("aw_gui_placeholder".getBytes()), "aw_gui_placeholder"));
		ContainerBase menu = ContainerBase.createPlaceholder(player, NetworkHandler.getMenuType(NetworkHandler.GUI_NPC_TOWN_HALL), 7);
		check(menu.isPlaceholder() && menu.slots.isEmpty(), "placeholder: " + menu.isPlaceholder() + ", slots " + menu.slots.size());
		List<ItemStack> stacks = new ArrayList<>();
		for (int i = 0; i < 40; i++) {
			stacks.add(i % 2 == 0 ? new ItemStack(Items.BREAD, i + 1) : ItemStack.EMPTY);
		}
		List<String> thrown = new ArrayList<>();
		try {
			menu.initializeContents(3, stacks, ItemStack.EMPTY);
		} catch (RuntimeException e) {
			thrown.add("initializeContents: " + e);
		}
		try {
			menu.setItem(5, 4, new ItemStack(Items.BREAD));
		} catch (RuntimeException e) {
			thrown.add("setItem: " + e);
		}
		try {
			menu.setData(0, 1);
		} catch (RuntimeException e) {
			thrown.add("setData: " + e);
		}
		check(thrown.isEmpty(), "the placeholder threw on server updates: " + thrown);
		check(menu.slots.isEmpty(), "the placeholder gained slots: " + menu.slots.size());
		helper.succeed();
	}
}
