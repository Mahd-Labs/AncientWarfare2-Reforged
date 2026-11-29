package net.shadowmage.ancientwarfare.core.gui.elements;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.shadowmage.ancientwarfare.core.gui.theme.Theme;
import org.lwjgl.glfw.GLFW;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.IntConsumer;

/*
 * A number changed in steps: [-] n [+]. A click changes it by 1, with shift by 5, with ctrl to the lowest or highest
 * value; the mouse wheel over it changes it by 1. With the keyboard (Tab to it): the arrow keys step, Home and End go
 * to the ends. At a limit the button is greyed and its tooltip says why.
 * It sends nothing and does not change its value itself: it asks for a new value (onValueRequested), and the screen
 * shows the value it gets back (setValue), so what is shown is always what is stored.
 * A vanilla widget: put it on a screen with GuiContainerBase.addVanillaWidget. The narrator reads its name, value and
 * range.
 */
public class Stepper extends AbstractWidget implements net.shadowmage.ancientwarfare.core.gui.kit.StripSource {
	public static final int BUTTON = 12;

	private enum Part {
		MINUS, VALUE, PLUS
	}

	private final IntConsumer onValueRequested;
	private final int valueWidth;
	private int min;
	private int max;
	private int value;
	@Nullable
	private String atMinReason;
	@Nullable
	private String atMaxReason;
	@Nullable
	private String valueTooltip;
	@Nullable
	private String shownTooltip;
	//the relaid screens (core/gui/kit): texts go to the status strip, the value sits in a well, steps are the screen's
	private boolean stripMode;
	private int step = 1;
	private int shiftStep = 5;
	private java.util.function.IntFunction<String> format = String::valueOf;
	private java.util.function.Supplier<net.shadowmage.ancientwarfare.core.gui.kit.StripText> stripText = () -> null;
	private java.util.function.Supplier<Component> greyedReason = () -> null;
	@Nullable
	private Runnable onValueDoubleClicked;
	private long lastValueClick;

	/* name: what the number is (for the narrator); valueWidth: room for the number between the two buttons */
	public Stepper(Component name, int valueWidth, int min, int max, int value, IntConsumer onValueRequested) {
		super(0, 0, BUTTON + valueWidth + BUTTON, BUTTON, name);
		this.valueWidth = valueWidth;
		this.onValueRequested = onValueRequested;
		this.min = min;
		this.max = max;
		this.value = value;
	}

	/*
	 * the look and rules of the relaid screens: the value in a well, buttons and value box this tall, greyed reasons and
	 * texts in the status strip (stripText for the normal state), no tooltips
	 */
	public Stepper stripMode(int height, java.util.function.Supplier<net.shadowmage.ancientwarfare.core.gui.kit.StripText> stripText) {
		this.stripMode = true;
		this.height = height;
		this.stripText = stripText;
		return this;
	}

	/* a click steps by step, with shift by shiftStep (the wheel by step) */
	public Stepper steps(int step, int shiftStep) {
		this.step = step;
		this.shiftStep = shiftStep;
		return this;
	}

	/* how the value is shown (for example m:ss) */
	public Stepper format(java.util.function.IntFunction<String> format) {
		this.format = format;
		return this;
	}

	/* the whole stepper greyed: the reason now, or null when it is live */
	/* while greyed, line 2 of the strip (default none) */
	private java.util.function.Supplier<Component> greyedLine2 = () -> null;

	public Stepper greyedLine2(java.util.function.Supplier<Component> line2) {
		this.greyedLine2 = line2;
		return this;
	}

	public Stepper greyed(java.util.function.Supplier<Component> reason) {
		this.greyedReason = reason;
		return this;
	}

	/* a double-click on the value (to type a value in) */
	public Stepper onValueDoubleClicked(Runnable action) {
		this.onValueDoubleClicked = action;
		return this;
	}

	public boolean isGreyedWhole() {
		return greyedReason.get() != null;
	}

	/* the reasons shown on a greyed button (translated text or a lang key) */
	public Stepper setLimitReasons(@Nullable String atMin, @Nullable String atMax) {
		this.atMinReason = atMin;
		this.atMaxReason = atMax;
		return this;
	}

	/* a tooltip for the number itself (translated text or a lang key); null for none */
	public Stepper setValueTooltip(@Nullable String tooltip) {
		this.valueTooltip = tooltip;
		return this;
	}

	public void setRange(int min, int max) {
		this.min = min;
		this.max = max;
	}

	/* the value the screen got back */
	public void setValue(int value) {
		this.value = value;
	}

	public int getValue() {
		return value;
	}

	public boolean canStepDown() {
		return active && !isGreyedWhole() && value > min;
	}

	public boolean canStepUp() {
		return active && !isGreyedWhole() && value < max;
	}

	@Nullable
	private Part partAt(double mouseX, double mouseY) {
		if (mouseY < getY() || mouseY >= getY() + height || mouseX < getX() || mouseX >= getX() + width) {
			return null;
		}
		int x = (int) mouseX - getX();
		return x < BUTTON ? Part.MINUS : x >= BUTTON + valueWidth ? Part.PLUS : Part.VALUE;
	}

	@Override
	protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		Font font = Minecraft.getInstance().font;
		Part hovered = isHovered() ? partAt(mouseX, mouseY) : null;
		if (stripMode) {
			renderKit(graphics, font, hovered);
			return;
		}
		renderButton(graphics, font, getX(), "-", canStepDown(), hovered == Part.MINUS);
		renderButton(graphics, font, getX() + BUTTON + valueWidth, "+", canStepUp(), hovered == Part.PLUS);
		graphics.drawString(font, String.valueOf(value), getX() + BUTTON + 3, getY() + 2, Theme.Colour.LABEL.get(), false);
		if (isFocused() && Minecraft.getInstance().getLastInputType().isKeyboard()) {
			graphics.renderOutline(getX() - 1, getY() - 1, width + 2, height + 2, Theme.Colour.TILE_EDGE.get());
		}
		updateTooltip(hovered);
	}

	/* the relaid look: [−] value [+] with flat tiles and a well; the greyed reasons go to the strip */
	private void renderKit(GuiGraphics graphics, Font font, @Nullable Part hovered) {
		boolean whole = isGreyedWhole();
		renderKitButton(graphics, font, getX(), "\u2212", canStepDown(), hovered == Part.MINUS);
		renderKitButton(graphics, font, getX() + BUTTON + valueWidth, "+", canStepUp(), hovered == Part.PLUS);
		net.shadowmage.ancientwarfare.core.gui.kit.Kit.well(graphics, getX() + BUTTON, getY(), valueWidth, height);
		String shown = format.apply(value);
		int colour = whole ? Theme.Colour.KIT_OFF_TXT.get() : Theme.Colour.KIT_BODY.get();
		graphics.drawString(font, shown, getX() + BUTTON + (valueWidth - font.width(shown)) / 2, getY() + (height - 8) / 2, colour, false);
		if (isFocused() && Minecraft.getInstance().getLastInputType().isKeyboard()) {
			graphics.renderOutline(getX() - 1, getY() - 1, width + 2, height + 2, Theme.Colour.KIT_EDGE.get());
		}
	}

	private void renderKitButton(GuiGraphics graphics, Font font, int x, String sign, boolean enabled, boolean hovered) {
		if (net.shadowmage.ancientwarfare.core.gui.kit.Kit.dark()) {
			int fill = !enabled ? Theme.Colour.KIT_TILE_OFF.get() : hovered ? Theme.Colour.KIT_TILE_HOVER.get() : Theme.Colour.KIT_TILE.get();
			graphics.fill(x, getY(), x + BUTTON, getY() + height, fill);
			if (hovered) {
				graphics.renderOutline(x, getY(), BUTTON, height, enabled ? Theme.Colour.KIT_EDGE.get() : Theme.Colour.KIT_EDGE_OFF.get());
			}
		} else {
			Theme.Sprite sprite = !enabled ? Theme.Sprite.BUTTON_OFF : hovered ? Theme.Sprite.BUTTON_HOVER : Theme.Sprite.BUTTON;
			Theme.blit(graphics, sprite, x, getY(), BUTTON, height);
		}
		int colour = enabled ? Theme.Colour.KIT_TXT.get() : Theme.Colour.KIT_OFF_TXT.get();
		graphics.drawString(font, sign, x + (BUTTON - font.width(sign)) / 2 + 1, getY() + (height - 8) / 2, colour, enabled);
	}

	@Nullable
	@Override
	public net.shadowmage.ancientwarfare.core.gui.kit.StripText stripText(double mouseX, double mouseY) {
		net.shadowmage.ancientwarfare.core.gui.kit.StripText normal = stripText.get();
		Component whole = greyedReason.get();
		if (whole != null) {
			return net.shadowmage.ancientwarfare.core.gui.kit.StripText.refused(whole, greyedLine2.get());
		}
		Part part = partAt(mouseX, mouseY);
		if (part == Part.MINUS && !canStepDown() && atMinReason != null) {
			return net.shadowmage.ancientwarfare.core.gui.kit.StripText.refused(Component.literal(translate(atMinReason)), null);
		}
		if (part == Part.PLUS && !canStepUp() && atMaxReason != null) {
			return net.shadowmage.ancientwarfare.core.gui.kit.StripText.refused(Component.literal(translate(atMaxReason)), null);
		}
		return normal;
	}

	@Override
	public List<net.shadowmage.ancientwarfare.core.gui.kit.StripText> stripTextsForChecks() {
		List<net.shadowmage.ancientwarfare.core.gui.kit.StripText> list = new ArrayList<>();
		if (stripText.get() != null) {
			list.add(stripText.get());
		}
		if (greyedReason.get() != null) {
			list.add(net.shadowmage.ancientwarfare.core.gui.kit.StripText.refused(greyedReason.get(), greyedLine2.get()));
		}
		if (!canStepDown() && atMinReason != null) {
			list.add(net.shadowmage.ancientwarfare.core.gui.kit.StripText.refused(Component.literal(translate(atMinReason)), null));
		}
		if (!canStepUp() && atMaxReason != null) {
			list.add(net.shadowmage.ancientwarfare.core.gui.kit.StripText.refused(Component.literal(translate(atMaxReason)), null));
		}
		return list;
	}

	private void renderButton(GuiGraphics graphics, Font font, int x, String sign, boolean enabled, boolean hovered) {
		Theme.Sprite sprite = !enabled ? Theme.Sprite.BUTTON_OFF : hovered ? Theme.Sprite.BUTTON_HOVER : Theme.Sprite.BUTTON;
		Theme.blit(graphics, sprite, x, getY(), BUTTON, BUTTON);
		Theme.Colour colour = !enabled ? Theme.Colour.BUTTON_TEXT_OFF : hovered ? Theme.Colour.BUTTON_TEXT_HOVER : Theme.Colour.BUTTON_TEXT;
		graphics.drawString(font, sign, x + (BUTTON - font.width(sign)) / 2, getY() + (BUTTON - 8) / 2, colour.get(), true);
	}

	/* the tooltip of the part under the mouse: why a greyed button is greyed, or the tooltip of the number */
	private void updateTooltip(@Nullable Part hovered) {
		String text = null;
		if (hovered == Part.MINUS && !canStepDown()) {
			text = atMinReason;
		} else if (hovered == Part.PLUS && !canStepUp()) {
			text = atMaxReason;
		} else if (hovered == Part.VALUE) {
			text = valueTooltip;
		}
		if (!Objects.equals(text, shownTooltip)) {
			shownTooltip = text;
			setTooltip(text == null ? null : Tooltip.create(Component.literal(translate(text))));
		}
	}

	private static String translate(String text) {
		return I18n.exists(text) ? I18n.get(text) : text;
	}

	@Override
	public boolean mouseClicked(double mouseX, double mouseY, int button) {
		if (!active || !visible || button != GLFW.GLFW_MOUSE_BUTTON_LEFT) {
			return false;
		}
		Part part = partAt(mouseX, mouseY);
		if (part == null) {
			return false;
		}
		if (part == Part.VALUE && onValueDoubleClicked != null && !isGreyedWhole()) {
			long now = System.currentTimeMillis();
			if (now - lastValueClick < 400) {
				lastValueClick = 0;
				//after this click is done: the screen gives the focus to the clicked widget (this stepper) when
				//mouseClicked returns, which took it from the typing field the action opens (F2)
				Runnable action = onValueDoubleClicked;
				net.minecraft.client.Minecraft.getInstance().tell(action);
			} else {
				lastValueClick = now;
			}
			return true;
		}
		if (part == Part.MINUS && canStepDown() || part == Part.PLUS && canStepUp()) {
			playDownSound(Minecraft.getInstance().getSoundManager());
			step(part == Part.MINUS ? -1 : 1);
		}
		return true;
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		if (active && visible && !isGreyedWhole() && isMouseOver(mouseX, mouseY) && scrollY != 0) {
			request(value + (scrollY > 0 ? step : -step));
			return true;
		}
		return false;
	}

	@Override
	public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
		if (!active || !visible || isGreyedWhole()) {
			return false;
		}
		switch (keyCode) {
			case GLFW.GLFW_KEY_LEFT, GLFW.GLFW_KEY_DOWN, GLFW.GLFW_KEY_MINUS, GLFW.GLFW_KEY_KP_SUBTRACT -> step(-1);
			case GLFW.GLFW_KEY_RIGHT, GLFW.GLFW_KEY_UP, GLFW.GLFW_KEY_EQUAL, GLFW.GLFW_KEY_KP_ADD -> step(1);
			case GLFW.GLFW_KEY_HOME -> request(min);
			case GLFW.GLFW_KEY_END -> request(Math.max(max, value));
			default -> {
				return false;
			}
		}
		return true;
	}

	/* ctrl + either button goes to this value (the creative overrides: back to Default) instead of the ends */
	@Nullable
	private Integer ctrlTarget;

	public Stepper ctrlTo(int value) {
		this.ctrlTarget = value;
		return this;
	}

	private void step(int direction) {
		if (Screen.hasControlDown() && ctrlTarget != null) {
			request(ctrlTarget);
		} else if (Screen.hasControlDown()) {
			//a stored value above max (typed in) stays where it is on ctrl + up
			request(direction < 0 ? min : Math.max(max, value));
		} else {
			request(value + direction * (Screen.hasShiftDown() ? shiftStep : step));
		}
	}

	private void request(int wanted) {
		//a stored value above max (typed in) is kept: stepping down from it goes on from it, never jumps to max
		int clamped = Math.max(min, Math.min(Math.max(max, value), wanted));
		if (clamped != value) {
			requestsForChecks++;
			onValueRequested.accept(clamped);
		}
	}

	/* checks (showcase GUI pass): how many values this widget has asked for */
	public int requestsForChecks;

	@Override
	protected void updateWidgetNarration(NarrationElementOutput output) {
		//the numbers as the screen shows them (a time as m:ss, not ticks)
		output.add(NarratedElementType.TITLE, Component.translatable("gui.ancientwarfare.stepper.narration", getMessage(), format.apply(value), format.apply(min), format.apply(max)));
		Component reason = greyedReason.get();
		if (reason != null) {
			output.add(NarratedElementType.HINT, reason);
		} else if (isFocused()) {
			output.add(NarratedElementType.USAGE, Component.translatable("gui.ancientwarfare.stepper.usage"));
		}
	}

	/* checks (showcase GUI pass): the texts this widget can show */
	public List<String> getTextsForChecks() {
		List<String> lines = new ArrayList<>();
		lines.add("Stepper " + getMessage().getString() + ": " + value + " (" + min + " to " + max + ")");
		if (stripMode) {
			return lines; //its texts are in the strip (StripSource), not tooltips
		}
		if (valueTooltip != null) {
			lines.add("Stepper value tooltip: " + translate(valueTooltip));
		}
		if (!canStepDown() && atMinReason != null) {
			lines.add("Stepper [-] tooltip: " + translate(atMinReason));
		}
		if (!canStepUp() && atMaxReason != null) {
			lines.add("Stepper [+] tooltip: " + translate(atMaxReason));
		}
		return lines;
	}
}
