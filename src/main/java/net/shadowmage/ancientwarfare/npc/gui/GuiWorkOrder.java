package net.shadowmage.ancientwarfare.npc.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.shadowmage.ancientwarfare.core.container.ContainerBase;
import net.shadowmage.ancientwarfare.core.gui.GuiContainerBase;
import net.shadowmage.ancientwarfare.core.gui.elements.Stepper;
import net.shadowmage.ancientwarfare.core.gui.kit.Kit;
import net.shadowmage.ancientwarfare.core.gui.kit.Painter;
import net.shadowmage.ancientwarfare.core.gui.kit.StatusStrip;
import net.shadowmage.ancientwarfare.core.gui.kit.StripText;
import net.shadowmage.ancientwarfare.core.gui.kit.Tile;
import net.shadowmage.ancientwarfare.core.gui.theme.Theme;
import net.shadowmage.ancientwarfare.core.input.InputHandler;
import net.shadowmage.ancientwarfare.npc.container.ContainerWorkOrder;
import net.shadowmage.ancientwarfare.npc.init.AWNPCItems;
import net.shadowmage.ancientwarfare.npc.orders.WorkOrder;
import net.shadowmage.ancientwarfare.npc.orders.WorkOrder.WorkEntry;
import org.lwjgl.glfw.GLFW;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Locale;

/*
 * The work order, relaid in the dark set: panel 256 x 232, no scroll area. Up to 8 points,
 * one row each: number, block, name, the time at the point (a stepper: 15 s, shift 1 min, ctrl to 0:00 / 60:00, live
 * only in "Wait full timer"; double-click the value to type m:ss or minutes), ▲ ▼ ✘. The mode tile goes forward on a
 * click and back on a right-click; the shift tile toggles Day / Night. Changes stay on this copy and are sent once,
 * when the screen closes, as before (ContainerWorkOrder and WorkOrder unchanged).
 */
public class GuiWorkOrder extends GuiContainerBase<ContainerWorkOrder> {
	private static final int W = 256;
	private static final int H = 232;
	private static final int ROW_Y = 56;
	private static final int ROW_H = 20;
	private static final int STRIP_Y = 212;
	private static final int MAX_TICKS = 60 * 60 * 20;

	private boolean hasChanged = false;
	private final Row[] rows = new Row[WorkOrder.maxSize()];
	@Nullable
	private EditBox typing;
	private int typingRow = -1;

	private record Row(Stepper time, Tile up, Tile down, Tile remove) {}

	public GuiWorkOrder(ContainerBase container) {
		super(container);
		this.imageWidth = W;
		this.imageHeight = H;
	}

	@Override
	protected Theme.Set themeSet() {
		return Theme.relaid();
	}

	private WorkOrder order() {
		return getContainer().wo;
	}

	private List<WorkEntry> entries() {
		return order().getEntries();
	}

	private void changed() {
		hasChanged = true;
	}

	@Override
	public void initElements() {
		addGuiElement(new Painter(this::paint));
		statusStrip = new StatusStrip(1, STRIP_Y, W - 2).idle(() -> StripText.of(
				Component.translatable("guistrings.npc.wo.idle", modeName(), Component.translatable(order().isNightShift() ? "guistrings.npc.wo.idle_night" : "guistrings.npc.wo.idle_day")),
				Component.translatable("guistrings.npc.wo.idle2")));

		Tile mode = new Tile(128, 16, Component.empty(), b -> {
			order().togglePriority();
			if (b == 1) {
				order().togglePriority(); //three modes: twice forward is once back
			}
			changed();
		}).text(this::modeName).rightClicks()
				.strip(() -> StripText.of("guistrings.npc.wo.s." + modeKey(), "guistrings.npc.wo.s.mode2"));
		addVanillaWidget(mode, 36, 24);
		Tile shift = new Tile(50, 16, Component.empty(), b -> {
			order().toggleShift();
			changed();
		}).text(() -> Component.translatable(order().isNightShift() ? "guistrings.npc.wo.night" : "guistrings.npc.wo.day"))
				.strip(() -> StripText.of(order().isNightShift() ? "guistrings.npc.wo.s.night" : "guistrings.npc.wo.s.day", null));
		addVanillaWidget(shift, 198, 24);

		for (int i = 0; i < rows.length; i++) {
			int index = i;
			int y = ROW_Y + ROW_H * i;
			Stepper time = new Stepper(Component.translatable("guistrings.npc.wo.col_time"), 40, 0, MAX_TICKS, 0, ticks -> {
				if (index < entries().size()) {
					entries().get(index).setWorkLength(ticks);
					changed();
				}
			}).stripMode(14, () -> timeStrip(index)).steps(300, 1200).format(GuiWorkOrder::minutesSeconds)
					.greyed(() -> order().getPriorityType().isTimed() ? null : Component.translatable("guistrings.npc.wo.s.time_off"))
					.onValueDoubleClicked(() -> startTyping(index))
					.setLimitReasons(null, "guistrings.npc.wo.s.time_max");
			addVanillaWidget(time, 128, y + 1);
			Tile up = new Tile(16, 16, Component.literal("▲"), b -> {
				order().increment(index);
				changed();
			}).greyed(() -> index == 0 ? Component.translatable("guistrings.npc.wo.s.first", pointName(index)) : null)
					.strip(() -> StripText.of(Component.translatable("guistrings.npc.wo.s.up", pointName(index)), Component.translatable("guistrings.npc.wo.s.order2")));
			addVanillaWidget(up, 196, y);
			Tile down = new Tile(16, 16, Component.literal("▼"), b -> {
				order().decrement(index);
				changed();
			}).greyed(() -> index >= entries().size() - 1 ? Component.translatable("guistrings.npc.wo.s.last", pointName(index)) : null)
					.strip(() -> StripText.of(Component.translatable("guistrings.npc.wo.s.down", pointName(index)), Component.translatable("guistrings.npc.wo.s.order2")));
			addVanillaWidget(down, 214, y);
			Tile remove = new Tile(16, 16, Component.literal("✘"), b -> {
				if (index < entries().size()) {
					order().remove(index);
					changed();
				}
			}).strip(() -> StripText.of(Component.translatable("guistrings.npc.wo.s.remove", pointName(index)), Component.translatable("guistrings.npc.wo.s.order2")));
			addVanillaWidget(remove, 236, y);
			rows[i] = new Row(time, up, down, remove);
		}
	}

	@Override
	public void setupElements() {
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTicks) {
		//rows that exist are shown; the steppers show the stored value
		for (int i = 0; i < rows.length; i++) {
			boolean shown = i < entries().size();
			Row row = rows[i];
			//rows that do not exist are neither drawn nor reachable (mouse, Tab)
			row.time().visible = shown && typingRow != i;
			row.time().active = shown;
			row.up().visible = shown;
			row.up().active = shown;
			row.down().visible = shown;
			row.down().active = shown;
			row.remove().visible = shown;
			row.remove().active = shown;
			if (shown) {
				row.time().setValue(entries().get(i).getWorkLength());
			}
		}
		if (typingRow >= entries().size()) {
			stopTyping(false);
		}
		super.render(graphics, mouseX, mouseY, partialTicks);
	}

	/* the panel title, also the narrator's: the item's name */
	@Override
	public Component getTitle() {
		return new ItemStack(AWNPCItems.WORK_ORDER.get()).getHoverName();
	}

	private String modeKey() {
		return switch (order().getPriorityType()) {
			case ROUTE -> "route";
			case SITE_NEED -> "site_need";
			case TIMED -> "timed";
		};
	}

	private Component modeName() {
		return Component.translatable("guistrings.npc.wo.mode." + modeKey());
	}

	@Nullable
	private Level level() {
		return Minecraft.getInstance().level;
	}

	private boolean otherDimension(WorkEntry entry) {
		Level level = level();
		return level == null || entry.getDimension() != null && !entry.getDimension().equals(level.dimension());
	}

	private boolean loaded(WorkEntry entry) {
		Level level = level();
		return level != null && !otherDimension(entry) && level.isLoaded(entry.blockPosition());
	}

	/* the point's name: its block, or why it cannot be shown */
	private Component pointName(int index) {
		if (index >= entries().size()) {
			return Component.empty();
		}
		WorkEntry entry = entries().get(index);
		if (otherDimension(entry)) {
			return Component.translatable("guistrings.npc.wo.other_dim");
		}
		if (!loaded(entry)) {
			return Component.translatable("guistrings.npc.wo.not_loaded");
		}
		return entry.getBlock(level()).getName();
	}

	@Nullable
	private StripText timeStrip(int index) {
		if (index >= entries().size()) {
			return null;
		}
		int ticks = entries().get(index).getWorkLength();
		Component line1 = ticks <= 0 ? Component.translatable("guistrings.npc.wo.s.time0") : Component.translatable("guistrings.npc.wo.s.time", minutesSeconds(ticks));
		return StripText.of(line1, Component.translatable("guistrings.npc.wo.s.time2"));
	}

	private void paint(GuiGraphics graphics, int left, int top, int mouseX, int mouseY) {
		Kit.icon(graphics, new ItemStack(AWNPCItems.WORK_ORDER.get()), left + 4, top + 4, false);
		Kit.title(graphics, getTitle(), left + 24, top + 8, 120, Theme.Colour.KIT_TITLE.get(), false);
		int count = entries().size();
		Component counter = Component.translatable(count >= WorkOrder.maxSize() ? "guistrings.npc.wo.count_full" : "guistrings.npc.wo.count", count, WorkOrder.maxSize());
		Kit.textRight(graphics, counter, left + 250, top + 8, Theme.Colour.KIT_SEC.get(), false);
		graphics.drawString(font, Component.translatable("guistrings.npc.wo.mode"), left + 8, top + 28, Theme.Colour.KIT_SEC.get(), false);
		graphics.drawString(font, Component.translatable("guistrings.npc.wo.shift"), left + 170, top + 28, Theme.Colour.KIT_SEC.get(), false);
		Kit.rule(graphics, left + 4, top + 44, 248);
		graphics.drawString(font, Component.translatable("guistrings.npc.wo.col_place"), left + 36, top + 47, Theme.Colour.KIT_HINT.get(), false);
		graphics.drawString(font, Component.translatable("guistrings.npc.wo.col_time"), left + 128, top + 47, Theme.Colour.KIT_HINT.get(), false);
		if (count == 0) {
			graphics.drawString(font, Component.translatable("guistrings.npc.wo.empty"), left + 8, top + 56, Theme.Colour.KIT_BODY.get(), false);
			Kit.text(graphics, Component.translatable("guistrings.npc.wo.empty2", InputHandler.ALT_ITEM_USE_1.getTranslatedKeyMessage()), left + 8, top + 68, 240, Theme.Colour.KIT_HINT.get(), false);
			return;
		}
		int hovered = rowAt(mouseX - left, mouseY - top);
		for (int i = 0; i < count; i++) {
			int y = top + ROW_Y + ROW_H * i;
			if (i == hovered) {
				graphics.fill(left + 4, y - 2, left + 252, y + 18, Theme.Colour.KIT_ROW_HOVER.get());
			}
			WorkEntry entry = entries().get(i);
			graphics.drawString(font, Kit.bold(Component.literal(String.valueOf(i + 1))), left + 8, y + 4, Theme.Colour.KIT_SEC.get(), false);
			boolean shown = loaded(entry);
			ItemStack icon = shown ? new ItemStack(entry.getBlock(level())) : ItemStack.EMPTY;
			Kit.icon(graphics, icon.isEmpty() ? new ItemStack(AWNPCItems.WORK_ORDER.get()) : icon, left + 16, y, !shown || icon.isEmpty());
			Kit.text(graphics, pointName(i), left + 36, y + 4, 88, shown ? Theme.Colour.KIT_BODY.get() : Theme.Colour.KIT_HINT.get(), false);
		}
	}

	/* the row under the mouse (its number, icon and name), or -1 */
	private int rowAt(int x, int y) {
		if (x < 4 || x >= 124 || y < ROW_Y - 2) {
			return -1;
		}
		int row = (y - ROW_Y + 2) / ROW_H;
		return row < entries().size() && row < rows.length ? row : -1;
	}

	@Nullable
	@Override
	protected StripText elementStrip(int mouseX, int mouseY) {
		if (typing != null) {
			return StripText.of(Component.translatable("guistrings.npc.wo.s.type"), null);
		}
		int row = rowAt(mouseX - leftPos, mouseY - topPos);
		if (row < 0) {
			return null;
		}
		WorkEntry entry = entries().get(row);
		BlockPos pos = entry.blockPosition();
		String at = pos.getX() + " " + pos.getY() + " " + pos.getZ();
		return loaded(entry) ? StripText.of(Component.translatable("guistrings.npc.wo.s.row", pointName(row), at), Component.translatable("guistrings.npc.wo.s.order2"))
				: StripText.of(Component.translatable("guistrings.npc.wo.s.row_far", at), null);
	}

	/* double-click on a time: an inline field takes m:ss or minutes ("1.5"); Enter keeps it, Esc drops it */
	private void startTyping(int index) {
		stopTyping(false);
		typingRow = index;
		typing = new EditBox(font, 0, 0, 40, 14, Component.translatable("guistrings.npc.wo.col_time")) {
			@Override
			public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
				if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) {
					stopTyping(true);
					return true;
				}
				return super.keyPressed(keyCode, scanCode, modifiers);
			}
		};
		//digits, ":" and "." only; filled with a plain m:ss (not the translated format), so its own text reads back
		typing.setFilter(text -> text.chars().allMatch(c -> Character.isDigit(c) || c == ':' || c == '.' || c == ','));
		typing.setMaxLength(9);
		int seconds = Math.max(0, entries().get(index).getWorkLength()) / 20;
		typing.setValue(String.format(Locale.ROOT, "%d:%02d", seconds / 60, seconds % 60));
		addVanillaWidget(typing, 128 + Stepper.BUTTON, ROW_Y + ROW_H * index + 1);
		setFocused(typing);
		typing.setFocused(true);
	}

	private void stopTyping(boolean keep) {
		if (typing == null) {
			typingRow = -1;
			return;
		}
		if (keep && typingRow >= 0 && typingRow < entries().size()) {
			int ticks = parseTicks(typing.getValue());
			if (ticks >= 0) {
				//at most 999:59, the longest time the row's 40 px well shows whole
				entries().get(typingRow).setWorkLength(Math.min(ticks, MAX_TYPED_TICKS));
				changed();
			}
		}
		removeVanillaWidget(typing);
		typing = null;
		typingRow = -1;
	}

	/* "m:ss" or plain minutes ("1.5") to ticks; -1 when it cannot be read. No upper limit. */
	static final int MAX_TYPED_TICKS = (999 * 60 + 59) * 20;

	static int parseTicks(String text) {
		String value = text.trim().replace(',', '.');
		try {
			if (value.contains(":")) {
				String[] parts = value.split(":", 2);
				int minutes = parts[0].isEmpty() ? 0 : Integer.parseInt(parts[0]);
				int seconds = parts[1].isEmpty() ? 0 : Integer.parseInt(parts[1]);
				//the same cap as the minutes form: no int overflow into a negative or wrong time
				return minutes < 0 || seconds < 0 || minutes > 100000 || seconds > 100000 * 60 ? -1 : (int) Math.min(100000L * 60 * 20, ((long) minutes * 60 + seconds) * 20);
			}
			double minutes = Double.parseDouble(value);
			return minutes < 0 || Double.isNaN(minutes) || minutes > 100000 ? -1 : (int) Math.round(minutes * 60) * 20;
		}
		catch (NumberFormatException e) {
			return -1;
		}
	}

	@Override
	public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
		if (typing != null && keyCode == GLFW.GLFW_KEY_ESCAPE) {
			stopTyping(false);
			return true;
		}
		return super.keyPressed(keyCode, scanCode, modifiers);
	}

	/* a length in ticks as m:ss (20 ticks a second), seconds rounded down */
	static String minutesSeconds(int ticks) {
		int seconds = Math.max(0, ticks) / 20;
		return net.minecraft.client.resources.language.I18n.get("guistrings.npc.wo.time", seconds / 60, String.format(Locale.ROOT, "%02d", seconds % 60));
	}

	@Override
	protected boolean onGuiCloseRequested() {
		stopTyping(true);
		if (hasChanged) {
			getContainer().onClose();
		}
		return super.onGuiCloseRequested();
	}
}
