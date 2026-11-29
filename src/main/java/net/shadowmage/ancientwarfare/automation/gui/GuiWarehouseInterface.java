package net.shadowmage.ancientwarfare.automation.gui;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.shadowmage.ancientwarfare.automation.container.ContainerWarehouseInterface;
import net.shadowmage.ancientwarfare.automation.tile.warehouse2.WarehouseInterfaceFilter;
import net.shadowmage.ancientwarfare.core.container.ContainerBase;
import net.shadowmage.ancientwarfare.core.gui.GuiContainerBase;
import net.shadowmage.ancientwarfare.core.gui.elements.Stepper;
import net.shadowmage.ancientwarfare.core.gui.kit.GhostSlot;
import net.shadowmage.ancientwarfare.core.gui.kit.Kit;
import net.shadowmage.ancientwarfare.core.gui.kit.Painter;
import net.shadowmage.ancientwarfare.core.gui.kit.RowScroll;
import net.shadowmage.ancientwarfare.core.gui.kit.StatusStrip;
import net.shadowmage.ancientwarfare.core.gui.kit.StripText;
import net.shadowmage.ancientwarfare.core.gui.kit.Tile;
import net.shadowmage.ancientwarfare.core.gui.kit.ValueField;
import net.shadowmage.ancientwarfare.core.gui.theme.Theme;
import org.lwjgl.glfw.GLFW;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/*
 * A warehouse interface, relaid in the dark set: 192 x 240, no tabs. "Keep here": up to 9
 * requests (item, how many to keep, ✘; 3 rows, scrolls), "+ Item", then "Holds" with the interface's 9 slots in one row,
 * the player's inventory and the strip. Every change is sent at once, as before.
 */
public class GuiWarehouseInterface extends GuiContainerBase<ContainerWarehouseInterface> {
	private static final int W = 192;
	private static final int H = 240;
	private static final int ROW_Y = 40;
	private static final int ROW_H = 16;
	private static final int ROWS = 3;
	private static final int MAX_REQUESTS = 9;
	private static final int MAX_KEEP = 576;

	private RowScroll scroll;
	private final List<List<net.minecraft.client.gui.components.AbstractWidget>> rows = new ArrayList<>();
	private final Stepper[] steppers = new Stepper[ROWS];
	@Nullable
	private ValueField typing;
	private int typingRow = -1;

	public GuiWarehouseInterface(ContainerBase container) {
		super(container, W, H);
	}

	@Override
	protected Theme.Set themeSet() {
		return Theme.relaid();
	}

	@Override
	public Component getTitle() {
		return getContainer().tileEntity.getBlockState().getBlock().getName();
	}

	private List<WarehouseInterfaceFilter> filters() {
		return getContainer().filters;
	}

	@Nullable
	private WarehouseInterfaceFilter filter(int row) {
		int i = scroll.first() + row;
		return i < filters().size() ? filters().get(i) : null;
	}

	@Override
	public void initElements() {
		addGuiElement(new Painter(this::paint));
		statusStrip = new StatusStrip(1, 216, W - 2).idle(() -> getContainer().strict
				? StripText.of(Component.translatable("guistrings.warehouse.interface.s.strict"), Component.translatable("guistrings.warehouse.interface.s.strict2"))
				: StripText.of(Component.translatable("guistrings.warehouse.if.idle"), Component.translatable("guistrings.warehouse.if.idle2")));
		scroll = new RowScroll(ROWS * ROW_H, ROWS, () -> filters().size());
		addVanillaWidget(scroll, 184, ROW_Y);
		for (int r = 0; r < ROWS; r++) {
			int row = r;
			int y = ROW_Y + ROW_H * r;
			GhostSlot slot = new GhostSlot(() -> filter(row) == null ? ItemStack.EMPTY : filter(row).getFilterItem(), stack -> {
				WarehouseInterfaceFilter filter = filter(row);
				if (filter != null) {
					//as before: a new item starts at 0
					filter.setFilterQuantity(0);
					filter.setFilterItem(stack.isEmpty() ? ItemStack.EMPTY : stack.copyWithCount(1));
					getContainer().sendFiltersToServer();
				}
			}).single().small().strip(() -> StripText.of(Component.translatable("guistrings.warehouse.s.filter_empty"), null));
			steppers[r] = new Stepper(Component.translatable("guistrings.warehouse.if.requests"), 36, 0, MAX_KEEP, 0, v -> setKeep(row, v))
					.stripMode(16, () -> filter(row) == null ? null : StripText.of(Component.translatable("guistrings.warehouse.if.s.row", filter(row).getFilterQuantity(), itemName(row)),
							Component.translatable("guistrings.warehouse.if.s.row2")))
					.steps(1, 16).onValueDoubleClicked(() -> startTyping(row));
			//the stepper at 104 and ✘ at 166 (116 and 172 would overlap each other and the bar at 184)
			Tile remove = new Tile(16, 16, Component.literal("✘"), b -> {
				WarehouseInterfaceFilter filter = filter(row);
				if (filter != null) {
					filters().remove(filter);
					getContainer().sendFiltersToServer();
				}
			}).strip(() -> StripText.of(Component.translatable("guistrings.warehouse.s.filter_remove"), null));
			addVanillaWidget(slot, 16, y);
			addVanillaWidget(steppers[r], 104, y);
			addVanillaWidget(remove, 166, y);
			rows.add(List.of(slot, steppers[r], remove));
		}
		addVanillaWidget(new Tile(52, 14, Component.translatable("guistrings.warehouse.if.add"), b -> {
			if (filters().size() < MAX_REQUESTS) {
				WarehouseInterfaceFilter filter = new WarehouseInterfaceFilter();
				filter.setFilterQuantity(64);
				filters().add(filter);
				getContainer().sendFiltersToServer();
				scroll.scrollTo(filters().size());
			}
		}).greyed(() -> filters().size() >= MAX_REQUESTS ? Component.translatable("guistrings.warehouse.if.s.max") : null)
				.strip(() -> StripText.of(Component.translatable("guistrings.warehouse.if.s.add"), null)), 8, 88);
	}

	private Component itemName(int row) {
		WarehouseInterfaceFilter filter = filter(row);
		return filter == null || filter.getFilterItem().isEmpty() ? Component.translatable("guistrings.warehouse.filter_any") : filter.getFilterItem().getHoverName();
	}

	private void setKeep(int row, int value) {
		WarehouseInterfaceFilter filter = filter(row);
		if (filter != null) {
			filter.setFilterQuantity(value);
			getContainer().sendFiltersToServer();
		}
	}

	private void startTyping(int row) {
		stopTyping(false);
		WarehouseInterfaceFilter filter = filter(row);
		if (filter == null) {
			return;
		}
		typingRow = row;
		typing = new ValueField(60, 16, Component.translatable("guistrings.warehouse.if.requests"), String.valueOf(filter.getFilterQuantity()), 0, MAX_KEEP,
				ValueField::parseInt, false, v -> setKeep(row, v), () -> stopTyping(false));
		addVanillaWidget(typing, 104, ROW_Y + ROW_H * row);
		setFocused(typing);
		typing.setFocused(true);
	}

	private void stopTyping(boolean keep) {
		ValueField field = typing;
		if (field == null) {
			return;
		}
		typing = null;
		typingRow = -1;
		if (keep) {
			field.keep();
		}
		removeVanillaWidget(field);
	}

	@Override
	public void setupElements() {
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTicks) {
		for (int r = 0; r < ROWS; r++) {
			WarehouseInterfaceFilter filter = filter(r);
			for (net.minecraft.client.gui.components.AbstractWidget widget : rows.get(r)) {
				widget.visible = widget.active = filter != null;
			}
			if (filter != null) {
				steppers[r].setValue(filter.getFilterQuantity());
			}
			steppers[r].visible &= r != typingRow;
		}
		super.render(graphics, mouseX, mouseY, partialTicks);
	}

	private void paint(GuiGraphics graphics, int left, int top, int mouseX, int mouseY) {
		Kit.icon(graphics, new ItemStack(getContainer().tileEntity.getBlockState().getBlock().asItem()), left + 4, top + 4, false);
		Kit.title(graphics, getTitle(), left + 24, top + 8, 160, Theme.Colour.KIT_TITLE.get(), false);
		Kit.heading(graphics, Component.translatable("guistrings.warehouse.if.requests"), left + 8, top + 28, 176);
		for (int r = 0; r < ROWS && filter(r) != null; r++) {
			WarehouseInterfaceFilter filter = filter(r);
			Kit.text(graphics, itemName(r), left + 36, top + ROW_Y + ROW_H * r + 4, 64, filter.getFilterItem().isEmpty() ? Theme.Colour.KIT_HINT.get() : Theme.Colour.KIT_BODY.get(), false);
		}
		Kit.heading(graphics, Component.translatable("guistrings.warehouse.if.holds"), left + 8, top + 105, 176);
		Kit.rule(graphics, left + 4, top + 134, 184);
	}

	@Nullable
	@Override
	protected StripText slotStrip(Slot slot) {
		int index = getContainer().slots.indexOf(slot);
		return index >= 0 && index < 9 ? StripText.of(Component.translatable("guistrings.warehouse.if.s.slots"), null) : null;
	}

	@Override
	public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
		if (typing != null && keyCode == GLFW.GLFW_KEY_ESCAPE) {
			stopTyping(false);
			return true;
		}
		return super.keyPressed(keyCode, scanCode, modifiers);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		int y = (int) mouseY - topPos;
		if (y >= ROW_Y && y < ROW_Y + ROWS * ROW_H && scroll.wheel(scrollY)) {
			return true;
		}
		return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
	}

	@Override
	protected boolean onGuiCloseRequested() {
		stopTyping(true);
		return super.onGuiCloseRequested();
	}
}
