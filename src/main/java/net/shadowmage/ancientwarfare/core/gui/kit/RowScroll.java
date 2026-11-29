package net.shadowmage.ancientwarfare.core.gui.kit;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.network.chat.Component;
import net.shadowmage.ancientwarfare.core.gui.theme.Theme;
import org.lwjgl.glfw.GLFW;

import javax.annotation.Nullable;
import java.util.List;
import java.util.function.IntSupplier;

/*
 * A 4 px bar (WELL track, TILE thumb) at the list's right. A list longer than its room on a relaid screen: the screen keeps one set of widgets per visible row and shows rows
 * first() .. first() + visible - 1 in them (no scroll area, no clipping). This is the scroll bar beside such a list: a
 * track with a handle, dragged or clicked; the mouse wheel over the list area (wheel(...)) and the arrow, Page and
 * Home / End keys when it has focus move it too. Hidden when everything fits.
 */
public class RowScroll extends AbstractWidget implements StripSource {
	private final int shownRows;
	private final IntSupplier rows;
	private int first;
	private boolean dragging;

	/* height: the list area's height; visible: rows that fit; rows: how many there are now */
	public RowScroll(int height, int visible, IntSupplier rows) {
		super(0, 0, 4, height, Component.translatable("gui.ancientwarfare.kit.scroll"));
		this.shownRows = visible;
		this.rows = rows;
	}

	public int first() {
		clamp();
		return first;
	}

	public int visibleRows() {
		return shownRows;
	}

	/* true when the list is longer than its room (the bar is shown) */
	public boolean scrolls() {
		return maxFirst() > 0;
	}

	private int maxFirst() {
		return Math.max(0, rows.getAsInt() - shownRows);
	}

	private void clamp() {
		first = Math.max(0, Math.min(maxFirst(), first));
	}

	public void scrollTo(int row) {
		first = row;
		clamp();
	}

	/* the wheel over the list area: true when it moved */
	public boolean wheel(double scrollY) {
		if (maxFirst() == 0 || scrollY == 0) {
			return false;
		}
		scrollTo(first + (scrollY > 0 ? -1 : 1));
		return true;
	}

	/* hidden and inert when everything fits (render is final in AbstractWidget) */
	@Override
	public boolean isActive() {
		return super.isActive() && maxFirst() > 0;
	}

	@Override
	public boolean isMouseOver(double mouseX, double mouseY) {
		return maxFirst() > 0 && super.isMouseOver(mouseX, mouseY);
	}

	@Override
	protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		clamp();
		if (maxFirst() == 0) {
			return;
		}
		graphics.fill(getX(), getY(), getX() + width, getY() + height, Theme.Colour.KIT_WELL.get());
		int[] handle = handle();
		boolean hot = isHovered() || dragging || isFocused() && net.minecraft.client.Minecraft.getInstance().getLastInputType().isKeyboard();
		graphics.fill(getX(), handle[0], getX() + width, handle[0] + handle[1], hot ? Theme.Colour.KIT_SCROLL_THUMB_HOVER.get() : Theme.Colour.KIT_SCROLL_THUMB.get());
	}

	/* the handle's top and height */
	private int[] handle() {
		int total = rows.getAsInt();
		int h = Math.max(8, height * shownRows / Math.max(1, total));
		int range = height - h;
		int top = getY() + (maxFirst() == 0 ? 0 : range * first / maxFirst());
		return new int[] {top, h};
	}

	@Override
	public boolean mouseClicked(double mouseX, double mouseY, int button) {
		if (!isActive() || button != 0 || !clicked(mouseX, mouseY)) {
			return false;
		}
		dragging = true;
		dragTo(mouseY);
		return true;
	}

	@Override
	public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
		if (dragging) {
			dragTo(mouseY);
			return true;
		}
		return false;
	}

	@Override
	public boolean mouseReleased(double mouseX, double mouseY, int button) {
		dragging = false;
		return false;
	}

	private void dragTo(double mouseY) {
		int h = handle()[1];
		int range = Math.max(1, height - h);
		double at = (mouseY - getY() - h / 2.0) / range;
		scrollTo((int) Math.round(at * maxFirst()));
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		return isMouseOver(mouseX, mouseY) && wheel(scrollY);
	}

	@Override
	public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
		if (!isFocused()) {
			return false;
		}
		switch (keyCode) {
			case GLFW.GLFW_KEY_UP -> scrollTo(first - 1);
			case GLFW.GLFW_KEY_DOWN -> scrollTo(first + 1);
			case GLFW.GLFW_KEY_PAGE_UP -> scrollTo(first - shownRows);
			case GLFW.GLFW_KEY_PAGE_DOWN -> scrollTo(first + shownRows);
			case GLFW.GLFW_KEY_HOME -> scrollTo(0);
			case GLFW.GLFW_KEY_END -> scrollTo(maxFirst());
			default -> {
				return false;
			}
		}
		return true;
	}

	@Nullable
	@Override
	public StripText stripText(double mouseX, double mouseY) {
		return StripText.of(Component.translatable("gui.ancientwarfare.kit.scroll.s", first + 1, Math.min(rows.getAsInt(), first + shownRows), rows.getAsInt()),
				Component.translatable("gui.ancientwarfare.kit.scroll.s2"));
	}

	@Override
	public List<StripText> stripTextsForChecks() {
		return maxFirst() > 0 ? List.of(stripText(0, 0)) : List.of();
	}

	@Override
	protected void updateWidgetNarration(NarrationElementOutput output) {
		output.add(NarratedElementType.TITLE, Component.translatable("gui.ancientwarfare.kit.scroll.s", first + 1, Math.min(rows.getAsInt(), first + shownRows), rows.getAsInt()));
	}
}
