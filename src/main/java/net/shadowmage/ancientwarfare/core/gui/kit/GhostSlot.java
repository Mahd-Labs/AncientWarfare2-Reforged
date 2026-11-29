package net.shadowmage.ancientwarfare.core.gui.kit;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.shadowmage.ancientwarfare.core.gui.theme.Theme;
import net.shadowmage.ancientwarfare.core.util.InventoryTools;
import org.lwjgl.glfw.GLFW;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

/*
 * A filter slot of a relaid screen (routing and trade orders): it shows an item and a count but holds nothing; the item
 * stays with the player. The click rules of the old order screens:
 * - click with an item in hand: set that item (a copy); the same item again: its count is added (right-click: taken
 *   off, at least 1);
 * - empty hand: clear it;
 * - shift + click / right-click: count + 32 / - 32; ctrl + click / right-click: + 1 / - 1 (at least 1).
 * The screen reads the item through get and stores what set gives it. Its tooltip is the item's own (drawn by the screen,
 * hoveredItem()).
 */
public class GhostSlot extends AbstractWidget implements StripSource, ItemHover {
	private final Supplier<ItemStack> get;
	private final Consumer<ItemStack> set;
	private Supplier<StripText> strip = () -> null;

	public GhostSlot(Supplier<ItemStack> get, Consumer<ItemStack> set) {
		super(0, 0, 18, 18, Component.translatable("gui.ancientwarfare.kit.ghost"));
		this.get = get;
		this.set = set;
	}

	/* a filter of one item, no count (the warehouse filters): a click sets a copy of one, an empty hand clears */
	private boolean single;

	public GhostSlot single() {
		this.single = true;
		return this;
	}

	/* 16 x 16, for lists with rows of 16 */
	public GhostSlot small() {
		this.width = 16;
		this.height = 16;
		return this;
	}

	public GhostSlot strip(Supplier<StripText> strip) {
		this.strip = strip;
		return this;
	}

	@Override
	protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		Kit.well(graphics, getX(), getY(), width, height);
		int in = (width - 16) / 2;
		ItemStack stack = get.get();
		if (!stack.isEmpty()) {
			graphics.renderItem(stack, getX() + in, getY() + in);
			if (!single) {
				graphics.renderItemDecorations(Kit.font(), stack, getX() + in, getY() + in);
			}
		}
		if (isHovered() || isFocused() && Minecraft.getInstance().getLastInputType().isKeyboard()) {
			graphics.fill(getX() + in, getY() + in, getX() + in + 16, getY() + in + 16, 0x40FFFFFF);
			graphics.renderOutline(getX(), getY(), width, height, Theme.Colour.KIT_EDGE.get());
		}
	}

	/* the item to show a tooltip for while the mouse is on this slot, or EMPTY */
	@Override
	public ItemStack hoveredItem() {
		return isHovered() ? get.get() : ItemStack.EMPTY;
	}

	@Override
	protected boolean isValidClickButton(int button) {
		return button == GLFW.GLFW_MOUSE_BUTTON_LEFT || button == GLFW.GLFW_MOUSE_BUTTON_RIGHT;
	}

	@Override
	public boolean mouseClicked(double mouseX, double mouseY, int button) {
		if (!active || !visible || !isValidClickButton(button) || !clicked(mouseX, mouseY)) {
			return false;
		}
		ItemStack held = Minecraft.getInstance().player == null ? ItemStack.EMPTY : Minecraft.getInstance().player.containerMenu.getCarried();
		click(held, button == GLFW.GLFW_MOUSE_BUTTON_RIGHT, Screen.hasShiftDown(), Screen.hasControlDown());
		return true;
	}

	/* the click rules (also for checks) */
	public void click(ItemStack held, boolean right, boolean shift, boolean ctrl) {
		ItemStack now = get.get().copy();
		if (single) {
			set.accept(held.isEmpty() ? ItemStack.EMPTY : held.copyWithCount(1));
		} else if (!now.isEmpty() && (shift || ctrl)) {
			int step = shift ? 32 : 1;
			now.setCount(Math.max(1, now.getCount() + (right ? -step : step)));
			set.accept(now);
		} else if (held.isEmpty()) {
			set.accept(ItemStack.EMPTY);
		} else if (InventoryTools.doItemStacksMatchRelaxed(held, now)) {
			now.setCount(Math.max(1, now.getCount() + (right ? -held.getCount() : held.getCount())));
			set.accept(now);
		} else {
			set.accept(held.copy());
		}
		playDownSound(Minecraft.getInstance().getSoundManager());
	}

	@Nullable
	@Override
	public StripText stripText(double mouseX, double mouseY) {
		StripText own = strip.get();
		return own != null ? own : StripText.of(Component.translatable("gui.ancientwarfare.kit.ghost.s"), Component.translatable("gui.ancientwarfare.kit.ghost.s2"));
	}

	@Override
	public List<StripText> stripTextsForChecks() {
		List<StripText> list = new ArrayList<>();
		list.add(stripText(0, 0));
		return list;
	}

	@Override
	protected void updateWidgetNarration(NarrationElementOutput output) {
		ItemStack stack = get.get();
		output.add(NarratedElementType.TITLE, stack.isEmpty() ? Component.translatable("gui.ancientwarfare.kit.ghost") : stack.getHoverName());
	}
}
