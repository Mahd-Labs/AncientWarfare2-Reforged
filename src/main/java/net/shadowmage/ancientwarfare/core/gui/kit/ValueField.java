package net.shadowmage.ancientwarfare.core.gui.kit;

import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.util.function.IntConsumer;
import java.util.function.ToIntFunction;

/*
 * The kit's "type a value" field: put over a stepper's value box after a double-click.
 * Digits only (and "-" when the lowest value is below 0, ":" and "." when the parser reads times), a length cap, Enter
 * keeps (the value parsed and clamped to min .. max; a text it can't read keeps the old value), Esc drops. The screen
 * calls drop() on Esc (GuiContainerBase gives Esc to the screen, not to the focused widget) and keep() when it closes.
 */
public class ValueField extends EditBox {
	private final int min;
	private final int max;
	private final ToIntFunction<String> parser;
	private final IntConsumer onKeep;
	private final Runnable onEnd;
	private final boolean times;
	private boolean ended;

	/* parser: the typed text to a value, or Integer.MIN_VALUE when it can't be read */
	public ValueField(int width, int height, Component name, String start, int min, int max, ToIntFunction<String> parser, boolean times, IntConsumer onKeep, Runnable onEnd) {
		super(Kit.font(), 0, 0, width, height, name);
		this.min = min;
		this.max = max;
		this.parser = parser;
		this.onKeep = onKeep;
		this.onEnd = onEnd;
		this.times = times;
		setMaxLength(9);
		setFilter(text -> text.chars().allMatch(c -> Character.isDigit(c) || c == '-' && min < 0 || times && (c == ':' || c == '.' || c == ',')));
		setValue(start);
		moveCursorToEnd(false);
		setHighlightPos(0);
	}

	/* the strip while this field is open: how to type, keep and drop */
	public StripText typingText() {
		return StripText.of(net.minecraft.network.chat.Component.translatable(times ? "guistrings.npc.wo.s.type" : "guistrings.automation.hd.s.type"), null);
	}

	/* plain whole numbers; "-" alone or nothing reads as the lowest value */
	public static int parseInt(String text) {
		String t = text.trim();
		if (t.isEmpty() || t.equals("-")) {
			return Integer.MIN_VALUE + 1;
		}
		try {
			long value = Long.parseLong(t);
			return (int) Math.max(Integer.MIN_VALUE + 2, Math.min(Integer.MAX_VALUE, value));
		}
		catch (NumberFormatException e) {
			return Integer.MIN_VALUE;
		}
	}

	@Override
	public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
		if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) {
			keep();
			return true;
		}
		return super.keyPressed(keyCode, scanCode, modifiers);
	}

	public void keep() {
		if (ended) {
			return;
		}
		int value = parser.applyAsInt(getValue());
		if (value == Integer.MIN_VALUE + 1) {
			value = min;
		}
		if (value != Integer.MIN_VALUE) {
			onKeep.accept(Math.max(min, Math.min(max, value)));
		}
		end();
	}

	public void drop() {
		end();
	}

	private void end() {
		if (!ended) {
			ended = true;
			onEnd.run();
		}
	}
}
