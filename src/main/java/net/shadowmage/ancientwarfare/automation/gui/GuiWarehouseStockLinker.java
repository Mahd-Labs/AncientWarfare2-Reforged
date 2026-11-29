package net.shadowmage.ancientwarfare.automation.gui;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.shadowmage.ancientwarfare.automation.container.ContainerWarehouseStockLinker;
import net.shadowmage.ancientwarfare.automation.tile.warehouse2.TileWarehouseStockLinker.WarehouseStockFilter;
import net.shadowmage.ancientwarfare.core.container.ContainerBase;
import net.shadowmage.ancientwarfare.core.gui.GuiContainerBase;
import net.shadowmage.ancientwarfare.core.gui.elements.Stepper;
import net.shadowmage.ancientwarfare.core.gui.kit.GhostSlot;
import net.shadowmage.ancientwarfare.core.gui.kit.Kit;
import net.shadowmage.ancientwarfare.core.gui.kit.Painter;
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
 * A warehouse stock linker, relaid in the dark set: "Redstone when", up to 4 lines (item,
 * name, the warehouse's count now, sign, value, ✘); the block gives a signal when any line is true
 * (TileWarehouseStockLinker.getEqualityHandle). The five signs of the code stay (= > < ≥ ≤; click next, right-click
 * previous). 256 x 232, not 196 (the hotbar would reach under the strip). Changes are sent at once, as before.
 */
public class GuiWarehouseStockLinker extends GuiContainerBase<ContainerWarehouseStockLinker> {
	private static final int W = 256;
	private static final int H = 232;
	private static final int ROW_Y = 40;
	private static final int ROW_H = 16;
	private static final int ROWS = 4;
	private static final int MAX_VALUE = 1_000_000;

	private final List<List<net.minecraft.client.gui.components.AbstractWidget>> rows = new ArrayList<>();
	private final Stepper[] steppers = new Stepper[ROWS];
	@Nullable
	private ValueField typing;
	private int typingRow = -1;

	public GuiWarehouseStockLinker(ContainerBase container) {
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

	private List<WarehouseStockFilter> filters() {
		return getContainer().filters;
	}

	@Nullable
	private WarehouseStockFilter filter(int row) {
		return row < filters().size() ? filters().get(row) : null;
	}

	/* the warehouse's count now: from the tile's own filters, which the server keeps counted */
	private int now(int row) {
		List<WarehouseStockFilter> counted = getContainer().tileEntity.getFilters();
		return row < counted.size() ? counted.get(row).getQuantity() : 0;
	}

	private Component sign(WarehouseStockFilter filter) {
		return Component.translatable(filter.equalitySignType.getTranslationKey());
	}

	private Component itemName(WarehouseStockFilter filter) {
		return filter.getFilterItem().isEmpty() ? Component.translatable("guistrings.warehouse.filter_any") : filter.getFilterItem().getHoverName();
	}

	@Override
	public void initElements() {
		addGuiElement(new Painter(this::paint));
		statusStrip = new StatusStrip(1, 210, W - 2).idle(() -> StripText.of(Component.translatable(getContainer().tileEntity.getEqualityHandle()
				? "guistrings.warehouse.sl.idle_on" : "guistrings.warehouse.sl.idle_off"), Component.translatable("guistrings.warehouse.sl.s.row2")));
		for (int r = 0; r < ROWS; r++) {
			int row = r;
			int y = ROW_Y + ROW_H * r;
			GhostSlot slot = new GhostSlot(() -> filter(row) == null ? ItemStack.EMPTY : filter(row).getFilterItem(), stack -> {
				WarehouseStockFilter filter = filter(row);
				if (filter != null) {
					filter.setItem(stack.isEmpty() ? ItemStack.EMPTY : stack.copyWithCount(1));
					getContainer().sendFiltersToServer();
				}
			}).single().small().strip(() -> StripText.of(Component.translatable("guistrings.warehouse.s.filter_empty"), null));
			Tile signTile = new Tile(16, 16, Component.empty(), b -> {
				WarehouseStockFilter filter = filter(row);
				if (filter != null) {
					filter.changeEqualitySign(b == 1);
					getContainer().sendFiltersToServer();
				}
			}).text(() -> filter(row) == null ? Component.empty() : sign(filter(row))).rightClicks()
					.strip(() -> StripText.of(Component.translatable("guistrings.warehouse.sl.s.sign5"), null));
			steppers[r] = new Stepper(Component.translatable("guistrings.warehouse.sl.heading"), 32, 0, MAX_VALUE, 0, v -> setValue(row, v))
					.stripMode(16, () -> filter(row) == null ? null : StripText.of(Component.translatable("guistrings.warehouse.sl.s.row", itemName(filter(row)), sign(filter(row)),
							filter(row).compareValue), Component.translatable("guistrings.warehouse.sl.s.value2")))
					.steps(1, 64).ctrlTo(0).onValueDoubleClicked(() -> startTyping(row));
			Tile remove = new Tile(16, 16, Component.literal("✘"), b -> {
				WarehouseStockFilter filter = filter(row);
				if (filter != null) {
					filters().remove(filter);
					getContainer().sendFiltersToServer();
				}
			}).strip(() -> StripText.of(Component.translatable("guistrings.warehouse.s.filter_remove"), null));
			addVanillaWidget(slot, 16, y);
			addVanillaWidget(signTile, 156, y);
			addVanillaWidget(steppers[r], 174, y);
			addVanillaWidget(remove, 232, y);
			rows.add(List.of(slot, signTile, steppers[r], remove));
		}
		addVanillaWidget(new Tile(52, 16, Component.translatable("guistrings.warehouse.if.add"), b -> {
			if (filters().size() < ROWS) {
				filters().add(new WarehouseStockFilter(ItemStack.EMPTY, 0, 0, 0));
				getContainer().sendFiltersToServer();
			}
		}).greyed(() -> filters().size() >= ROWS ? Component.translatable("guistrings.warehouse.sv.s.max") : null)
				.strip(() -> StripText.of(Component.translatable("guistrings.warehouse.sl.s.add"), null)), 8, 106);
	}

	private void setValue(int row, int value) {
		WarehouseStockFilter filter = filter(row);
		if (filter != null) {
			filter.setCompareValue(value);
			getContainer().sendFiltersToServer();
		}
	}

	private void startTyping(int row) {
		stopTyping(false);
		WarehouseStockFilter filter = filter(row);
		if (filter == null) {
			return;
		}
		typingRow = row;
		typing = new ValueField(56, 16, Component.translatable("guistrings.warehouse.sl.heading"), String.valueOf(filter.compareValue), 0, MAX_VALUE,
				ValueField::parseInt, false, v -> setValue(row, v), () -> stopTyping(false));
		addVanillaWidget(typing, 174, ROW_Y + ROW_H * row);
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
			WarehouseStockFilter filter = filter(r);
			for (net.minecraft.client.gui.components.AbstractWidget widget : rows.get(r)) {
				widget.visible = widget.active = filter != null;
			}
			if (filter != null) {
				steppers[r].setValue(filter.compareValue);
			}
			steppers[r].visible &= r != typingRow;
		}
		super.render(graphics, mouseX, mouseY, partialTicks);
	}

	private void paint(GuiGraphics graphics, int left, int top, int mouseX, int mouseY) {
		Kit.icon(graphics, new ItemStack(getContainer().tileEntity.getBlockState().getBlock().asItem()), left + 4, top + 4, false);
		Kit.title(graphics, getTitle(), left + 24, top + 8, 160, Theme.Colour.KIT_TITLE.get(), false);
		boolean on = getContainer().tileEntity.getEqualityHandle();
		Kit.textRight(graphics, Component.translatable(on ? "guistrings.warehouse.sl.idle_on" : "guistrings.warehouse.sl.idle_off"), left + 248, top + 8,
				on ? 0xFF50B050 : Theme.Colour.KIT_SEC.get(), false);
		Kit.heading(graphics, Component.translatable("guistrings.warehouse.sl.heading"), left + 8, top + 28, 240);
		for (int r = 0; r < ROWS && filter(r) != null; r++) {
			WarehouseStockFilter filter = filter(r);
			int y = top + ROW_Y + ROW_H * r + 4;
			Kit.text(graphics, itemName(filter), left + 36, y, 76, filter.getFilterItem().isEmpty() ? Theme.Colour.KIT_HINT.get() : Theme.Colour.KIT_BODY.get(), false);
			Kit.text(graphics, Component.translatable("guistrings.warehouse.sl.now", now(r)), left + 116, y, 38, Theme.Colour.KIT_SEC.get(), false);
		}
		Kit.rule(graphics, left + 4, top + 124, 248);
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
	protected boolean onGuiCloseRequested() {
		stopTyping(true);
		return super.onGuiCloseRequested();
	}
}
