package net.shadowmage.ancientwarfare.npc.gui;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.settings.IKeyConflictContext;
import net.neoforged.neoforge.common.NeoForge;
import net.shadowmage.ancientwarfare.core.input.InputHandler;
import net.shadowmage.ancientwarfare.npc.AncientWarfareNPC;
import net.shadowmage.ancientwarfare.npc.glance.GlanceClient;
import net.shadowmage.ancientwarfare.npc.item.ItemCommandBaton;
import org.lwjgl.glfw.GLFW;

/*
 * CLIENT ONLY. the command wheel (GuiBatonCommands) has its own key binding, "Command wheel (with the
 * baton)" in Controls, in the mod's key category, default H. (On X it was red in Controls next to vanilla
 * Load Hotbar Activator, Alt. Item Function 2 and Turret Right. NeoForge's Controls screen marks any two bindings on one
 * key red whatever their conflict contexts, so no context can keep X clear. H has no other binding in our game:
 * the AW_KEYS log line lists what shares each candidate key.) Any key or mouse button can be bound: the wheel opens
 * on its press and runs the button under the cursor on its release (GuiBatonCommands.keyReleased / mouseReleased).
 *
 * Clash with an alt item function (the wheel was on X like Alt. Item Function 2): the baton no longer reacts to alt function 2, and a wheel
 * key bound to the key of any alt item function takes that key over while the baton is in the main hand
 * (ItemCommandBaton.claimsKeyClient), so one press never does two things. The conflict context is active only with the
 * baton in the main hand and no screen open; it conflicts only with itself (this decides which mapping receives a
 * press, not the red marking in Controls).
 */
public final class CommandWheelKey {
	public static final IKeyConflictContext BATON_IN_HAND = new IKeyConflictContext() {
		@Override
		public boolean isActive() {
			Minecraft mc = Minecraft.getInstance();
			return mc.screen == null && mc.player != null && mc.level != null && mc.player.getMainHandItem().getItem() instanceof ItemCommandBaton;
		}

		@Override
		public boolean conflicts(IKeyConflictContext other) {
			return this == other;
		}
	};

	public static final KeyMapping KEY = new KeyMapping("key.ancientwarfare.command_wheel", BATON_IN_HAND, InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_H, "keybind.category.awCore");

	private static boolean logged;

	private CommandWheelKey() {}

	public static void init(IEventBus modBus) {
		modBus.addListener((RegisterKeyMappingsEvent event) -> event.register(KEY));
		ItemCommandBaton.wheelKeyName = KEY::getTranslatedKeyMessage;
		ItemCommandBaton.wheelKeyIs = f -> !KEY.isUnbound() && KEY.getKey().equals(InputHandler.keyFor(f).getKey());
		//the press is seen in the input events (no tick of delay, so a quick tap is still seen as a tap) and once a
		//tick as a fallback; consumeClick makes sure one press opens the wheel once
		NeoForge.EVENT_BUS.addListener((InputEvent.Key event) -> poll());
		NeoForge.EVENT_BUS.addListener((InputEvent.MouseButton.Post event) -> poll());
		NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post event) -> {
			poll();
			logOnce();
		});
	}

	private static void poll() {
		boolean clicked = false;
		while (KEY.consumeClick()) {
			clicked = true;
		}
		Minecraft mc = Minecraft.getInstance();
		if (!clicked || mc.screen != null || mc.player == null) {
			return;
		}
		ItemStack stack = mc.player.getMainHandItem();
		if (stack.getItem() instanceof ItemCommandBaton baton) {
			baton.openCommandScreenClient(mc.player, stack, !KEY.isDown());
		}
	}

	private static String sharing(InputConstants.Key key) {
		java.util.List<String> names = new java.util.ArrayList<>();
		for (KeyMapping other : Minecraft.getInstance().options.keyMappings) {
			if (other != KEY && other.getKey().equals(key)) {
				names.add(I18n.get(other.getName()));
			}
		}
		return names.isEmpty() ? "nothing" : String.join(", ", names);
	}

	/* for a test script: both keys are registered, with their names and bound keys */
	private static void logOnce() {
		if (logged || Minecraft.getInstance().player == null) {
			return;
		}
		logged = true;
		AncientWarfareNPC.LOG.info("AW_KEYS command_wheel=\"{}\" [{}] in \"{}\"; glance_toggle=\"{}\" [{}] in \"{}\"; the wheel's key is shared with: {}",
				I18n.get(KEY.getName()), KEY.getTranslatedKeyMessage().getString(), I18n.get(KEY.getCategory()),
				I18n.get(GlanceClient.TOGGLE.getName()), GlanceClient.TOGGLE.getTranslatedKeyMessage().getString(), I18n.get(GlanceClient.TOGGLE.getCategory()),
				sharing(KEY.getKey()));
		//follow-up: which free keys exist in this game; the Controls screen marks any two bindings on
		//one key red, whatever their conflict contexts (NeoForge KeyMapping.same falls back to key.equals)
		StringBuilder free = new StringBuilder();
		for (String name : new String[] {"key.keyboard.g", "key.keyboard.h", "key.keyboard.j", "key.keyboard.k", "key.keyboard.n", "key.keyboard.m",
				"key.keyboard.r", "key.keyboard.u", "key.keyboard.y", "key.keyboard.i", "key.keyboard.o", "key.keyboard.left.alt", "key.mouse.4", "key.mouse.5"}) {
			free.append(name).append("=").append(sharing(InputConstants.getKey(name))).append("; ");
		}
		AncientWarfareNPC.LOG.info("AW_KEYS candidates (bindings on each key): {}", free);
	}
}
