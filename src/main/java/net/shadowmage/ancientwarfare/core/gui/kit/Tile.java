package net.shadowmage.ancientwarfare.core.gui.kit;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.shadowmage.ancientwarfare.core.gui.theme.Theme;
import org.lwjgl.glfw.GLFW;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.IntConsumer;
import java.util.function.Supplier;

/*
 * The button of the relaid screens: an item icon and/or a text, in the states
 * normal / hover or keyboard focus / selected / greyed. A vanilla widget (GuiContainerBase.addVanillaWidget), so Tab and
 * Shift+Tab reach it and Enter or Space press it.
 * - Icon tile: icon at x+1, text from x+20. Icon-only tile (a tab): the icon centred. Text-only tile: the text centred.
 * - Selected (a tab, a toggle that is on): the SEL fill.
 * - Greyed: grey fill and text, the icon at 55 %; it still takes the mouse and focus, so the strip can say why; a click
 *   does nothing and makes no sound.
 * - A text that does not fit (a translation) is cut with "…" and the whole text is the tile's tooltip, the only
 *   tooltip left on these screens.
 * - The strip texts: strip(...) for the normal state, the greyed reason in REFUSE when greyed.
 * onPress gets the mouse button: 0 left, 1 right (only with rightClicks()), 0 for Enter and Space.
 */
public class Tile extends AbstractWidget implements StripSource {
	private Supplier<Component> text;
	@Nullable
	private Supplier<ItemStack> icon;
	private boolean iconOnly;
	private BooleanSupplier selected = () -> false;
	private Supplier<Component> greyedReason = () -> null;
	/* an optional second line under a greyed reason: what to do about it (null: none) */
	private Supplier<Component> greyedLine2 = () -> null;
	private Supplier<StripText> strip = () -> null;
	private final IntConsumer onPress;
	private boolean rightClicks;
	@Nullable
	private String cutFrom;

	public Tile(int width, int height, Component text, IntConsumer onPress) {
		super(0, 0, width, height, text);
		this.text = () -> text;
		this.onPress = onPress;
	}

	public Tile text(Supplier<Component> text) {
		this.text = text;
		return this;
	}

	public Tile icon(ItemStack stack) {
		this.icon = () -> stack;
		return this;
	}

	public Tile icon(Supplier<ItemStack> stack) {
		this.icon = stack;
		return this;
	}

	/* the icon alone, centred (tabs); the text is still its name for the narrator and the strip */
	public Tile iconOnly() {
		this.iconOnly = true;
		return this;
	}

	public Tile selected(BooleanSupplier selected) {
		this.selected = selected;
		return this;
	}

	/* the reason this tile is greyed now, or null when it is not */
	public Tile greyed(Supplier<Component> reason, Supplier<Component> line2) {
		this.greyedLine2 = line2;
		return greyed(reason);
	}

	public Tile greyed(Supplier<Component> reason) {
		this.greyedReason = reason;
		return this;
	}

	public Tile strip(Supplier<StripText> strip) {
		this.strip = strip;
		return this;
	}

	public Tile rightClicks() {
		this.rightClicks = true;
		return this;
	}

	public boolean isGreyed() {
		return greyedReason.get() != null;
	}

	public boolean isSelected() {
		return selected.getAsBoolean();
	}

	public Component text() {
		return text.get();
	}

	@Override
	protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		boolean greyed = isGreyed();
		boolean hot = isHovered() || isFocused() && Minecraft.getInstance().getLastInputType().isKeyboard();
		boolean on = isSelected();
		int x = getX();
		int y = getY();
		if (Kit.dark()) {
			int fill = greyed ? Theme.Colour.KIT_TILE_OFF.get() : hot ? Theme.Colour.KIT_TILE_HOVER.get() : on ? Theme.Colour.KIT_SEL.get() : Theme.Colour.KIT_TILE.get();
			graphics.fill(x, y, x + width, y + height, fill);
			if (hot) {
				graphics.renderOutline(x, y, width, height, greyed ? Theme.Colour.KIT_EDGE_OFF.get() : Theme.Colour.KIT_EDGE.get());
			}
		} else {
			Theme.Sprite sprite = greyed ? Theme.Sprite.BUTTON_OFF : hot || on ? Theme.Sprite.BUTTON_HOVER : Theme.Sprite.BUTTON;
			Theme.blit(graphics, sprite, x, y, width, height);
		}
		ItemStack stack = icon == null ? ItemStack.EMPTY : icon.get();
		Component label = text.get();
		setMessage(label);
		int colour = greyed ? Theme.Colour.KIT_OFF_TXT.get() : Theme.Colour.KIT_TXT.get();
		String cut = null;
		if (!stack.isEmpty() && iconOnly) {
			Kit.icon(graphics, stack, x + (width - 16) / 2, y + (height - 16) / 2, greyed);
		} else if (!stack.isEmpty()) {
			Kit.icon(graphics, stack, x + 1, y + (height - 16) / 2, greyed);
			int room = width - 22;
			if (!Kit.fits(label, room)) {
				cut = label.getString();
			}
			Kit.text(graphics, label, x + 20, y + (height - 8) / 2, room, colour, !greyed);
		} else if (!iconOnly) {
			int room = width - 4;
			if (!Kit.fits(label, room)) {
				cut = label.getString();
				Kit.text(graphics, label, x + 2, y + (height - 8) / 2, room, colour, !greyed);
			} else {
				graphics.drawString(Kit.font(), label, x + (width - Kit.font().width(label)) / 2, y + (height - 8) / 2, colour, !greyed);
			}
		}
		if (!java.util.Objects.equals(cut, cutFrom)) {
			cutFrom = cut;
			setTooltip(cut == null ? null : Tooltip.create(Component.literal(cut)));
		}
	}

	@Override
	protected boolean isValidClickButton(int button) {
		return button == GLFW.GLFW_MOUSE_BUTTON_LEFT || rightClicks && button == GLFW.GLFW_MOUSE_BUTTON_RIGHT;
	}

	@Override
	public boolean mouseClicked(double mouseX, double mouseY, int button) {
		if (!active || !visible || !isValidClickButton(button) || !clicked(mouseX, mouseY)) {
			return false;
		}
		press(button == GLFW.GLFW_MOUSE_BUTTON_RIGHT ? 1 : 0);
		return true;
	}

	@Override
	public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
		if (active && visible && isFocused() && (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_SPACE || keyCode == GLFW.GLFW_KEY_KP_ENTER)) {
			press(0);
			return true;
		}
		return false;
	}

	/* presses the tile as a click would (keyboard shortcuts) */
	public void press(int button) {
		if (isGreyed()) {
			return; //greyed: no sound, nothing happens; the strip says why
		}
		playDownSound(Minecraft.getInstance().getSoundManager());
		pressesForChecks++;
		onPress.accept(button);
	}

	/* checks (showcase GUI pass): how often this tile was pressed */
	public int pressesForChecks;

	/* checks: the text was cut to fit (a translation too long for its room) */
	public boolean isCutForChecks() {
		return cutFrom != null;
	}

	@Nullable
	@Override
	public StripText stripText(double mouseX, double mouseY) {
		Component reason = greyedReason.get();
		if (reason != null) {
			//greyed: the reason, and what to do about it when the tile says; the normal line 2 is about a click that will not happen
			return StripText.refused(reason, greyedLine2.get());
		}
		return strip.get();
	}

	@Override
	public List<StripText> stripTextsForChecks() {
		List<StripText> list = new ArrayList<>();
		StripText now = stripText(0, 0);
		if (now != null) {
			list.add(now);
		}
		return list;
	}

	@Override
	protected void updateWidgetNarration(NarrationElementOutput output) {
		StripText now = stripText(0, 0);
		Component line = now == null || now.line1() == null ? text.get() : Component.translatable("gui.ancientwarfare.kit.narration", text.get(), now.line1());
		output.add(NarratedElementType.TITLE, line);
		if (isFocused() && !isGreyed()) {
			output.add(NarratedElementType.USAGE, Component.translatable("narration.button.usage.focused"));
		}
	}
}
