package net.shadowmage.ancientwarfare.automation.gui;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.shadowmage.ancientwarfare.automation.container.ContainerWarehouseStockViewer;
import net.shadowmage.ancientwarfare.automation.tile.warehouse2.TileWarehouseStockViewer.WarehouseStockFilter;
import net.shadowmage.ancientwarfare.core.container.ContainerBase;
import net.shadowmage.ancientwarfare.core.gui.GuiContainerBase;
import net.shadowmage.ancientwarfare.core.gui.kit.GhostSlot;
import net.shadowmage.ancientwarfare.core.gui.kit.Kit;
import net.shadowmage.ancientwarfare.core.gui.kit.Painter;
import net.shadowmage.ancientwarfare.core.gui.kit.StatusStrip;
import net.shadowmage.ancientwarfare.core.gui.kit.StripText;
import net.shadowmage.ancientwarfare.core.gui.kit.Tile;
import net.shadowmage.ancientwarfare.core.gui.theme.Theme;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/*
 * A warehouse stock viewer, relaid in the dark set: "Watched items", up to 4 rows (item,
 * name, the warehouse's count, ✘), "+ Item", the player's inventory and the strip. 192 x 232, not 196: with the
 * player's inventory at 120 its hotbar would reach under a strip at 176. Filter changes are sent at once, as before.
 */
public class GuiWarehouseStockViewer extends GuiContainerBase<ContainerWarehouseStockViewer> {
	private static final int W = 192;
	private static final int H = 232;
	private static final int ROW_Y = 40;
	private static final int ROW_H = 16;
	private static final int ROWS = 4;

	private final List<List<net.minecraft.client.gui.components.AbstractWidget>> rows = new ArrayList<>();

	public GuiWarehouseStockViewer(ContainerBase container) {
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

	@Override
	public void initElements() {
		addGuiElement(new Painter(this::paint));
		statusStrip = new StatusStrip(1, 210, W - 2).idle(() -> StripText.of(Component.translatable("guistrings.warehouse.sv.idle"), null));
		for (int r = 0; r < ROWS; r++) {
			int row = r;
			int y = ROW_Y + ROW_H * r;
			GhostSlot slot = new GhostSlot(() -> filter(row) == null ? ItemStack.EMPTY : filter(row).getFilterItem(), stack -> {
				WarehouseStockFilter filter = filter(row);
				if (filter != null) {
					filter.setItem(stack.isEmpty() ? ItemStack.EMPTY : stack.copyWithCount(1));
					getContainer().sendFiltersToServer();
				}
			}).single().small().strip(() -> filter(row) == null || filter(row).getFilterItem().isEmpty()
					? StripText.of(Component.translatable("guistrings.warehouse.s.filter_empty"), null)
					: StripText.of(Component.translatable("guistrings.warehouse.sv.s.row", filter(row).getFilterItem().getHoverName(), filter(row).getQuantity()), null));
			Tile remove = new Tile(16, 16, Component.literal("✘"), b -> {
				WarehouseStockFilter filter = filter(row);
				if (filter != null) {
					filters().remove(filter);
					getContainer().sendFiltersToServer();
				}
			}).strip(() -> StripText.of(Component.translatable("guistrings.warehouse.s.filter_remove"), null));
			addVanillaWidget(slot, 16, y);
			addVanillaWidget(remove, 168, y);
			rows.add(List.of(slot, remove));
		}
		addVanillaWidget(new Tile(52, 16, Component.translatable("guistrings.warehouse.if.add"), b -> {
			if (filters().size() < ROWS) {
				filters().add(new WarehouseStockFilter(ItemStack.EMPTY, 0));
				getContainer().sendFiltersToServer();
			}
		}).greyed(() -> filters().size() >= ROWS ? Component.translatable("guistrings.warehouse.sv.s.max") : null)
				.strip(() -> StripText.of(Component.translatable("guistrings.warehouse.sv.s.add"), null)), 8, 106);
	}

	@Override
	public void setupElements() {
		//as before: the tile's filters (with their counts) each time the tile sends them
		getContainer().filters.clear();
		getContainer().filters.addAll(getContainer().tileEntity.getFilters());
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTicks) {
		for (int r = 0; r < ROWS; r++) {
			boolean shown = filter(r) != null;
			for (net.minecraft.client.gui.components.AbstractWidget widget : rows.get(r)) {
				widget.visible = widget.active = shown;
			}
		}
		super.render(graphics, mouseX, mouseY, partialTicks);
	}

	private void paint(GuiGraphics graphics, int left, int top, int mouseX, int mouseY) {
		Kit.icon(graphics, new ItemStack(getContainer().tileEntity.getBlockState().getBlock().asItem()), left + 4, top + 4, false);
		Kit.title(graphics, getTitle(), left + 24, top + 8, 160, Theme.Colour.KIT_TITLE.get(), false);
		Kit.heading(graphics, Component.translatable("guistrings.warehouse.sv.heading"), left + 8, top + 28, 176);
		for (int r = 0; r < ROWS && filter(r) != null; r++) {
			WarehouseStockFilter filter = filter(r);
			int y = top + ROW_Y + ROW_H * r + 4;
			boolean empty = filter.getFilterItem().isEmpty();
			Component count = Component.literal(String.valueOf(filter.getQuantity()));
			int countW = font.width(count);
			Kit.text(graphics, empty ? Component.translatable("guistrings.warehouse.filter_any") : filter.getFilterItem().getHoverName(), left + 36, y, 124 - countW,
					empty ? Theme.Colour.KIT_HINT.get() : Theme.Colour.KIT_BODY.get(), false);
			if (!empty) {
				Kit.textRight(graphics, count, left + 164, y, Theme.Colour.KIT_SEC.get(), false);
			}
		}
		Kit.rule(graphics, left + 4, top + 124, 184);
	}
}
