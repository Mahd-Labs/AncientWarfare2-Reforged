package net.shadowmage.ancientwarfare.core.gui.kit;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import org.lwjgl.glfw.GLFW;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.function.Supplier;

/*
 * The kit's item grid: cols x rows wells over a list of stored items that is longer than
 * the grid, shown from row scroll().first(). Counts are shortened on the slot (1.2k, 34k, 1.2M) and given in full in the
 * strip. The screen gives the list (already searched and sorted) and what a click does; the grid only draws and hit-tests.
 * Its scroll bar (a RowScroll) is the screen's to place: scroll().
 */
public class ItemGrid extends AbstractWidget implements StripSource, ItemHover {
	public record Entry(ItemStack stack, long count, Object key) {}

	public interface Clicks {
		/* a click on an item: left / right, shift (the cursor may hold an item: the screen's old rules decide) */
		void item(Entry entry, boolean right, boolean shift);

		/* a click on an empty well or after the last item (with an item on the cursor: put it in) */
		void empty(boolean right, boolean shift);
	}

	private final int cols;
	private final int rows;
	private final Supplier<List<Entry>> entries;
	private final Clicks clicks;
	private final RowScroll scroll;
	private Function<Entry, StripText> itemStrip = e -> null;
	private Supplier<StripText> putStrip = () -> null;
	private List<Entry> shown = List.of();
	private int lastMouseX;
	private int lastMouseY;

	public ItemGrid(int cols, int rows, Supplier<List<Entry>> entries, Clicks clicks) {
		super(0, 0, cols * 18, rows * 18, Component.translatable("gui.ancientwarfare.kit.grid"));
		this.cols = cols;
		this.rows = rows;
		this.entries = entries;
		this.clicks = clicks;
		this.scroll = new RowScroll(rows * 18, rows, () -> (shown.size() + cols - 1) / cols);
	}

	public RowScroll scroll() {
		return scroll;
	}

	public ItemGrid itemStrip(Function<Entry, StripText> itemStrip) {
		this.itemStrip = itemStrip;
		return this;
	}

	/* the strip while an item is on the cursor */
	public ItemGrid putStrip(Supplier<StripText> putStrip) {
		this.putStrip = putStrip;
		return this;
	}

	public List<Entry> shown() {
		return shown;
	}

	/* 999, 1.2k, 34k, 1.2M, 34M */
	public static String shortCount(long n) {
		if (n < 1000) {
			return String.valueOf(n);
		}
		if (n < 10_000) {
			return String.format(java.util.Locale.ROOT, "%.1fk", n / 1000.0).replace(".0k", "k");
		}
		if (n < 1_000_000) {
			return n / 1000 + "k";
		}
		if (n < 10_000_000) {
			return String.format(java.util.Locale.ROOT, "%.1fM", n / 1_000_000.0).replace(".0M", "M");
		}
		return n / 1_000_000 + "M";
	}

	@Nullable
	private Entry at(double mouseX, double mouseY) {
		int index = cellAt(mouseX, mouseY);
		return index >= 0 && index < shown.size() ? shown.get(index) : null;
	}

	/* the list index of the well under the mouse, or -1 off the grid */
	private int cellAt(double mouseX, double mouseY) {
		if (mouseX < getX() || mouseY < getY() || mouseX >= getX() + width || mouseY >= getY() + height) {
			return -1;
		}
		int c = (int) (mouseX - getX()) / 18;
		int r = (int) (mouseY - getY()) / 18;
		return (scroll.first() + r) * cols + c;
	}

	@Override
	protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		shown = new ArrayList<>(entries.get());
		lastMouseX = mouseX;
		lastMouseY = mouseY;
		int first = scroll.first();
		int hovered = isHovered() ? cellAt(mouseX, mouseY) : -1;
		for (int r = 0; r < rows; r++) {
			for (int c = 0; c < cols; c++) {
				int x = getX() + c * 18;
				int y = getY() + r * 18;
				Kit.well(graphics, x, y, 18, 18);
				int index = (first + r) * cols + c;
				if (index < shown.size()) {
					Entry entry = shown.get(index);
					graphics.renderItem(entry.stack(), x + 1, y + 1);
					graphics.renderItemDecorations(Kit.font(), entry.stack(), x + 1, y + 1, "");
					if (entry.count() > 1) {
						count(graphics, shortCount(entry.count()), x + 1, y + 1);
					}
				}
				if (index == hovered) {
					graphics.fill(x + 1, y + 1, x + 17, y + 17, 0x40FFFFFF);
				}
			}
		}
	}

	/* the count at the well's bottom right, as vanilla draws it; a text wider than the well at 3/4 size so it stays inside */
	private static void count(GuiGraphics graphics, String text, int x, int y) {
		net.minecraft.client.gui.Font font = Kit.font();
		int w = font.width(text);
		graphics.pose().pushPose();
		graphics.pose().translate(0, 0, 200);
		if (w <= 16) {
			graphics.drawString(font, text, x + 17 - w, y + 9, 0xFFFFFFFF, true);
		} else {
			float scale = 0.75F;
			graphics.pose().translate(x + 17 - w * scale, y + 17 - 8 * scale, 0);
			graphics.pose().scale(scale, scale, 1);
			graphics.drawString(font, text, 0, 0, 0xFFFFFFFF, true);
		}
		graphics.pose().popPose();
	}

	@Override
	public ItemStack hoveredItem() {
		if (!isHovered()) {
			return ItemStack.EMPTY;
		}
		Entry entry = at(lastMouseX, lastMouseY);
		return entry == null ? ItemStack.EMPTY : entry.stack();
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
		boolean right = button == GLFW.GLFW_MOUSE_BUTTON_RIGHT;
		Entry entry = at(mouseX, mouseY);
		//an item's well gets the item click even with an item on the cursor: the screen keeps its old rules for that
		if (entry != null) {
			clicks.item(entry, right, Screen.hasShiftDown());
		} else {
			clicks.empty(right, Screen.hasShiftDown());
		}
		return true;
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		return isMouseOver(mouseX, mouseY) && scroll.wheel(scrollY);
	}

	@Nullable
	@Override
	public StripText stripText(double mouseX, double mouseY) {
		ItemStack carried = Minecraft.getInstance().player == null ? ItemStack.EMPTY : Minecraft.getInstance().player.containerMenu.getCarried();
		if (!carried.isEmpty()) {
			return putStrip.get();
		}
		Entry entry = at(mouseX, mouseY);
		return entry == null ? null : itemStrip.apply(entry);
	}

	@Override
	public List<StripText> stripTextsForChecks() {
		List<StripText> list = new ArrayList<>();
		for (Entry entry : entries.get()) {
			StripText text = itemStrip.apply(entry);
			if (text != null) {
				list.add(text);
			}
		}
		StripText put = putStrip.get();
		if (put != null) {
			list.add(put);
		}
		return list;
	}

	@Override
	protected void updateWidgetNarration(NarrationElementOutput output) {
		output.add(NarratedElementType.TITLE, Component.translatable("gui.ancientwarfare.kit.grid.narration", entries.get().size()));
	}
}
