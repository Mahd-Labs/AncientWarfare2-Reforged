package net.shadowmage.ancientwarfare.automation.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.shadowmage.ancientwarfare.automation.container.ContainerWarehouseStorage;
import net.shadowmage.ancientwarfare.automation.tile.warehouse2.WarehouseStorageFilter;
import net.shadowmage.ancientwarfare.core.container.ContainerBase;
import net.shadowmage.ancientwarfare.core.gui.GuiContainerBase;
import net.shadowmage.ancientwarfare.core.gui.kit.GhostSlot;
import net.shadowmage.ancientwarfare.core.gui.kit.ItemGrid;
import net.shadowmage.ancientwarfare.core.gui.kit.Kit;
import net.shadowmage.ancientwarfare.core.gui.kit.Painter;
import net.shadowmage.ancientwarfare.core.gui.kit.RowScroll;
import net.shadowmage.ancientwarfare.core.gui.kit.StatusStrip;
import net.shadowmage.ancientwarfare.core.gui.kit.StripText;
import net.shadowmage.ancientwarfare.core.gui.kit.Tile;
import net.shadowmage.ancientwarfare.core.gui.theme.Theme;
import net.shadowmage.ancientwarfare.core.inventory.ItemHashEntry;
import org.lwjgl.glfw.GLFW;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/*
 * A warehouse storage block, relaid in the dark set: the crop farm frame with Contents and
 * Filters tabs, a client-side switch in one screen and one container.
 * - Contents: the kit item grid over this block's items (the old clicks: a click takes a stack, right-click half,
 *   shift-click into the player's inventory; with the same item on the cursor a click puts it in, shift-right-click one
 *   more), "Holds n / max".
 * - Filters: up to 10 filter rows (one item each, no count) with ✘, "+ Filter". A storage with filters takes only those
 *   items, and takes them before the blocks without filters (WarehouseStorageMap.getDestinations); one without takes any.
 * Filter changes are sent at once, as before.
 */
public class GuiWarehouseStorage extends GuiContainerBase<ContainerWarehouseStorage> {
	private static final int W = WorksiteTabs.W;
	private static final int H = WorksiteTabs.H;
	private static final int TABS = 2;
	private static final int MAX_FILTERS = 10;
	private static final int ROW_Y = 28;
	private static final int ROW_H = 16;
	private static final int ROWS = 5;

	private boolean filtersTab = false;
	private Tile[] tabs;
	private ItemGrid grid;
	private RowScroll filterScroll;
	private final List<List<net.minecraft.client.gui.components.AbstractWidget>> rowWidgets = new ArrayList<>();
	private Tile addFilter;

	public GuiWarehouseStorage(ContainerBase container) {
		super(container, W, H);
	}

	@Override
	protected Theme.Set themeSet() {
		return Theme.relaid();
	}

	@Override
	public Component getTitle() {
		//the size's own name (the block's description key is the 1.12 "tile." form, kept per size by its item)
		net.minecraft.world.level.block.state.BlockState state = getContainer().tileEntity.getBlockState();
		if (state.hasProperty(net.shadowmage.ancientwarfare.automation.block.BlockWarehouseStorage.SIZE)) {
			return Component.translatable("tile.warehouse_storage." + state.getValue(net.shadowmage.ancientwarfare.automation.block.BlockWarehouseStorage.SIZE).getMeta() + ".name");
		}
		return state.getBlock().getName();
	}

	private List<WarehouseStorageFilter> filters() {
		return getContainer().filters;
	}

	@Override
	public void initElements() {
		addGuiElement(new Painter(this::paint));
		statusStrip = new StatusStrip(1, WorksiteTabs.STRIP_Y, W - 2).idle(() -> filtersTab
				//what its filters (or none) mean, from WarehouseStorageMap.getDestinations
				? StripText.of(Component.translatable("guistrings.warehouse.tab.s.filters"),
						Component.translatable(filters().isEmpty() ? "guistrings.warehouse.filters_none" : "guistrings.warehouse.filters_some"))
				: StripText.of(Component.translatable("guistrings.warehouse.tab.s.contents"), Component.translatable("guistrings.warehouse.idle2")));
		tabs = new Tile[TABS];
		for (int t = 0; t < TABS; t++) {
			boolean filterTab = t == 1;
			tabs[t] = new Tile(WorksiteTabs.tabWidth(TABS), 20, Component.translatable(filterTab ? "guistrings.warehouse.tab.filters" : "guistrings.warehouse.tab.contents"),
					b -> filtersTab = filterTab)
					.icon(filterTab ? new ItemStack(net.minecraft.world.item.Items.HOPPER) : new ItemStack(getContainer().tileEntity.getBlockState().getBlock().asItem()))
					.iconOnly().selected(() -> filtersTab == filterTab)
					.strip(() -> StripText.of(Component.translatable(filterTab ? "guistrings.warehouse.tab.s.filters" : "guistrings.warehouse.tab.s.contents"),
							filtersTab == filterTab ? Component.translatable("guistrings.automation.tab.s.here") : null));
			addVanillaWidget(tabs[t], WorksiteTabs.tabX(t, TABS), 4);
		}
		grid = new ItemGrid(9, 4, this::entries, new ItemGrid.Clicks() {
			@Override
			public void item(ItemGrid.Entry entry, boolean right, boolean shift) {
				//the old rule: with the same item on the cursor a click puts it in, except shift-right-click (one more)
				ItemStack request = entry.stack().copyWithCount((int) Math.min(Integer.MAX_VALUE, entry.count()));
				ItemStack carried = Minecraft.getInstance().player.containerMenu.getCarried();
				if (!(right && shift) && !carried.isEmpty() && ItemStack.isSameItemSameComponents(carried, request)) {
					request = ItemStack.EMPTY;
				}
				getContainer().handleClientRequestSpecific(request, shift, right);
			}

			@Override
			public void empty(boolean right, boolean shift) {
				if (!right) {
					getContainer().handleClientRequestSpecific(ItemStack.EMPTY, shift, false);
				}
			}
		}).itemStrip(e -> StripText.of(Component.translatable("guistrings.warehouse.s.item", e.stack().getHoverName(), e.count()), Component.translatable("guistrings.warehouse.s.item2")))
				.putStrip(() -> StripText.of(Component.translatable("guistrings.warehouse.s.put"), null));
		addVanillaWidget(grid, 15, 47);
		addVanillaWidget(grid.scroll(), 180, 47);

		filterScroll = new RowScroll(ROWS * ROW_H, ROWS, () -> filters().size());
		addVanillaWidget(filterScroll, 184, ROW_Y);
		for (int r = 0; r < ROWS; r++) {
			int row = r;
			int y = ROW_Y + ROW_H * r;
			GhostSlot slot = new GhostSlot(() -> filter(row) == null ? ItemStack.EMPTY : filter(row).getFilterItem(), stack -> {
				WarehouseStorageFilter filter = filter(row);
				if (filter != null) {
					filter.setFilterItem(stack.isEmpty() ? ItemStack.EMPTY : stack.copyWithCount(1));
					getContainer().sendFiltersToServer();
				}
			}).single().small().strip(() -> filter(row) == null || filter(row).getFilterItem().isEmpty()
					? StripText.of(Component.translatable("guistrings.warehouse.s.filter_empty"), null)
					: StripText.of(Component.translatable("guistrings.warehouse.s.filter", filter(row).getFilterItem().getHoverName()), null));
			//✘ at 164, not 172: the scroll bar is at 184
			Tile remove = new Tile(16, 16, Component.literal("✘"), b -> {
				WarehouseStorageFilter filter = filter(row);
				if (filter != null) {
					filters().remove(filter);
					getContainer().sendFiltersToServer();
				}
			}).strip(() -> StripText.of(Component.translatable("guistrings.warehouse.s.filter_remove"), null));
			addVanillaWidget(slot, 16, y);
			addVanillaWidget(remove, 164, y);
			rowWidgets.add(List.of(slot, remove));
		}
		addFilter = new Tile(60, 16, Component.translatable("guistrings.warehouse.add_filter"), b -> {
			if (filters().size() < MAX_FILTERS) {
				filters().add(new WarehouseStorageFilter(ItemStack.EMPTY));
				getContainer().sendFiltersToServer();
				filterScroll.scrollTo(filters().size());
			}
		}).greyed(() -> filters().size() >= MAX_FILTERS ? Component.translatable("guistrings.warehouse.filters_hint") : null)
				.strip(() -> StripText.of(Component.translatable("guistrings.warehouse.s.add_filter"), null));
		addVanillaWidget(addFilter, 8, 112);
	}

	@Nullable
	private WarehouseStorageFilter filter(int row) {
		int i = filterScroll.first() + row;
		return i < filters().size() ? filters().get(i) : null;
	}

	/* built once per stock update (setupElements clears it), not every frame */
	@Nullable
	private List<ItemGrid.Entry> entries;

	private List<ItemGrid.Entry> entries() {
		if (entries == null) {
			List<ItemGrid.Entry> list = new ArrayList<>();
			for (ItemHashEntry entry : getContainer().itemMap.keySet()) {
				list.add(new ItemGrid.Entry(entry.getItemStack().copyWithCount(1), getContainer().itemMap.getCount(entry), entry));
			}
			entries = list;
		}
		return entries;
	}

	private long held() {
		long total = 0;
		for (ItemHashEntry entry : getContainer().itemMap.keySet()) {
			total += getContainer().itemMap.getCount(entry);
		}
		return total;
	}

	@Override
	public void setupElements() {
		entries = null; //the stock changed
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTicks) {
		grid.visible = grid.active = !filtersTab;
		grid.scroll().visible = !filtersTab;
		filterScroll.visible = filtersTab;
		for (int r = 0; r < ROWS; r++) {
			boolean shown = filtersTab && filter(r) != null;
			for (net.minecraft.client.gui.components.AbstractWidget widget : rowWidgets.get(r)) {
				widget.visible = widget.active = shown;
			}
		}
		addFilter.visible = addFilter.active = filtersTab;
		super.render(graphics, mouseX, mouseY, partialTicks);
	}

	private void paint(GuiGraphics graphics, int left, int top, int mouseX, int mouseY) {
		WorksiteTabs.paintHeader(graphics, left, top, getTitle(), tabs[filtersTab ? 1 : 0], TABS);
		Kit.rule(graphics, left + 4, top + 134, 184);
		if (!filtersTab) {
			if (getContainer().itemMap.keySet().isEmpty()) {
				Kit.text(graphics, Component.translatable("guistrings.warehouse.empty"), left + 18, top + 52, 156, Theme.Colour.KIT_HINT.get(), false);
			}
			Kit.text(graphics, Component.translatable("guistrings.warehouse.holds", held(), getContainer().tileEntity.getStorageAdditionSize()), left + 8, top + 124, 176,
					Theme.Colour.KIT_SEC.get(), false);
			return;
		}
		for (int r = 0; r < ROWS && filter(r) != null; r++) {
			ItemStack item = filter(r).getFilterItem();
			Kit.text(graphics, item.isEmpty() ? Component.translatable("guistrings.warehouse.filter_any") : item.getHoverName(), left + 36, top + ROW_Y + ROW_H * r + 4, 124,
					item.isEmpty() ? Theme.Colour.KIT_HINT.get() : Theme.Colour.KIT_BODY.get(), false);
		}
		Kit.text(graphics, Component.translatable("guistrings.warehouse.filters_hint"), left + 72, top + 116, 112, Theme.Colour.KIT_HINT.get(), false);
	}

	@Override
	public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
		if (keyCode == GLFW.GLFW_KEY_TAB && Screen.hasControlDown()) {
			filtersTab = !filtersTab;
			return true;
		}
		return super.keyPressed(keyCode, scanCode, modifiers);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		int y = (int) mouseY - topPos;
		if (filtersTab && y >= ROW_Y && y < ROW_Y + ROWS * ROW_H && filterScroll.wheel(scrollY)) {
			return true;
		}
		if (!filtersTab && y >= 47 && y < 119 && grid.scroll().wheel(scrollY)) {
			return true;
		}
		return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
	}

	/* for the showcase */
	public void filtersForChecks() {
		filtersTab = true;
	}
}
