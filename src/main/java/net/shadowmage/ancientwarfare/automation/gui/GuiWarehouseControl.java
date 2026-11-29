package net.shadowmage.ancientwarfare.automation.gui;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.shadowmage.ancientwarfare.automation.AncientWarfareAutomation;
import net.shadowmage.ancientwarfare.automation.container.ContainerWarehouseControl;
import net.shadowmage.ancientwarfare.core.container.ContainerBase;
import net.shadowmage.ancientwarfare.core.gui.GuiContainerBase;
import net.shadowmage.ancientwarfare.core.gui.kit.ItemGrid;
import net.shadowmage.ancientwarfare.core.gui.kit.Kit;
import net.shadowmage.ancientwarfare.core.gui.kit.Painter;
import net.shadowmage.ancientwarfare.core.gui.kit.StatusStrip;
import net.shadowmage.ancientwarfare.core.gui.kit.SearchField;
import net.shadowmage.ancientwarfare.core.gui.kit.StripText;
import net.shadowmage.ancientwarfare.core.gui.kit.Tile;
import net.shadowmage.ancientwarfare.core.gui.theme.Theme;
import net.shadowmage.ancientwarfare.core.inventory.ItemHashEntry;
import net.shadowmage.ancientwarfare.core.util.InventoryTools.ComparatorItemHashEntry;
import net.shadowmage.ancientwarfare.core.util.InventoryTools.ComparatorItemHashEntry.SortOrder;
import net.shadowmage.ancientwarfare.core.util.InventoryTools.ComparatorItemHashEntry.SortType;
import org.lwjgl.glfw.GLFW;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/*
 * The warehouse control, relaid in the dark set: the crop farm frame with Stock and
 * Bounds tabs. Stock: search field, sort and order tiles, the kit item grid (9 x 4, scrolls), the stored line, the
 * player's inventory, the strip. The clicks are the old ones (TileWarehouse.handleSlotClick): with an item on the cursor
 * a click puts it in; a click takes a stack, right-click half, shift-click straight into the player's inventory.
 */
public class GuiWarehouseControl extends GuiContainerBase<ContainerWarehouseControl> {
	private static final int W = WorksiteTabs.W;
	private static final int H = WorksiteTabs.H;
	private static final SortType[] SORTS = {SortType.NAME, SortType.QUANTITY, SortType.DAMAGE};

	private final ComparatorItemHashEntry sorter;
	private SearchField search;
	private ItemGrid grid;
	private Tile[] tabs;
	/* the shown list, rebuilt when the stock, the search or the sort changes */
	private List<ItemGrid.Entry> entries = new ArrayList<>();
	private String builtFor = null;
	private boolean stockChanged;

	public GuiWarehouseControl(ContainerBase container) {
		super(container, W, H);
		sorter = new ComparatorItemHashEntry(getContainer().itemMap, getContainer().getSortType(), getContainer().getSortOrder());
	}

	@Override
	protected Theme.Set themeSet() {
		return Theme.relaid();
	}

	@Override
	public Component getTitle() {
		return getContainer().tileEntity.getBlockState().getBlock().getName();
	}

	@Override
	public void initElements() {
		addGuiElement(new Painter(this::paint));
		statusStrip = new StatusStrip(1, WorksiteTabs.STRIP_Y, W - 2).idle(() -> getContainer().isWarehouseFull()
				? StripText.refused(Component.translatable("guistrings.warehouse.s.full"), Component.translatable("guistrings.warehouse.idle2"))
				: StripText.of(Component.translatable("guistrings.warehouse.tab.s.stock"), Component.translatable("guistrings.warehouse.idle2")));
		tabs = WorksiteTabs.create(player, getContainer().tileEntity, WorksiteTabs.Tab.FARM, () -> {}, () -> -1);
		for (int i = 0; i < tabs.length; i++) {
			addVanillaWidget(tabs[i], WorksiteTabs.tabX(i, tabs.length), 4);
		}
		search = new SearchField(108, 12, Component.translatable("guistrings.warehouse.search"));
		search.setBordered(false);
		search.setMaxLength(64);
		search.setHint(Component.translatable("guistrings.warehouse.search").withColor(Theme.Colour.KIT_HINT.get()));
		search.setResponder(text -> grid.scroll().scrollTo(0));
		addVanillaWidget(search, 10, 31);
		addVanillaWidget(new Tile(44, 14, Component.empty(), b -> {
			int i = Arrays.asList(SORTS).indexOf(getContainer().getSortType());
			getContainer().setSortType(SORTS[Math.floorMod(i + (b == 1 ? -1 : 1), SORTS.length)]);
		}).text(this::sortName).rightClicks().strip(() -> StripText.of(Component.translatable("guistrings.warehouse.s.sort", sortName()), null)), 124, 28);
		addVanillaWidget(new Tile(16, 14, Component.empty(), b -> getContainer().setSortOrder(highestFirst() ? SortOrder.DESCENDING : SortOrder.ASCENDING))
				.text(() -> Component.literal(highestFirst() ? "▼" : "▲"))
				.strip(() -> StripText.of(Component.translatable("guistrings.warehouse.s.order",
						Component.translatable(highestFirst() ? "guistrings.warehouse.highest" : "guistrings.warehouse.lowest")), null)), 172, 28);
		grid = new ItemGrid(9, 4, this::entries, new ItemGrid.Clicks() {
			@Override
			public void item(ItemGrid.Entry entry, boolean right, boolean shift) {
				ItemHashEntry key = (ItemHashEntry) entry.key();
				getContainer().handleClientRequestSpecific(key.writeToNBT(), (int) Math.min(Integer.MAX_VALUE, entry.count()), shift, right);
			}

			@Override
			public void empty(boolean right, boolean shift) {
				if (!right) {
					getContainer().handleClientRequestSpecific(null, 0, shift, false);
				}
			}
		}).itemStrip(e -> StripText.of(Component.translatable("guistrings.warehouse.s.item", e.stack().getHoverName(), e.count()), Component.translatable("guistrings.warehouse.s.item2")))
				.putStrip(() -> StripText.of(Component.translatable("guistrings.warehouse.s.put"), null));
		addVanillaWidget(grid, 15, 47);
		addVanillaWidget(grid.scroll(), 180, 47);
	}

	private Component sortName() {
		SortType type = getContainer().getSortType();
		return Component.translatable(type == SortType.NAME ? "guistrings.warehouse.sort.name" : type == SortType.QUANTITY ? "guistrings.warehouse.sort.count" : "guistrings.warehouse.sort.wear");
	}

	/* ComparatorItemHashEntry turns its result over for ASCENDING (mult -1): that order puts the highest first */
	private boolean highestFirst() {
		return getContainer().getSortOrder() == SortOrder.ASCENDING;
	}

	/* the items in the order last shown: kept while Shift is held, so shift-clicking items out does not move the rest */
	private List<ItemHashEntry> lastOrder = new ArrayList<>();

	private List<ItemGrid.Entry> entries() {
		String key = search.getValue() + "|" + getContainer().getSortType() + "|" + getContainer().getSortOrder();
		if (stockChanged || !key.equals(builtFor)) {
			boolean freeze = key.equals(builtFor) && net.minecraft.client.gui.screens.Screen.hasShiftDown();
			builtFor = key;
			stockChanged = false;
			WarehouseSearch query = new WarehouseSearch(search.getValue());
			List<ItemHashEntry> shown = new ArrayList<>();
			for (ItemHashEntry entry : getContainer().itemMap.keySet()) {
				if (query.matches(entry.getItemStack(), entry::getNameAndTooltip)) {
					shown.add(entry);
				}
			}
			if (freeze) {
				//Shift held: the order stays as shown; new kinds go to the end
				List<ItemHashEntry> before = lastOrder;
				shown.sort(java.util.Comparator.comparingInt(e -> {
					int i = before.indexOf(e);
					return i < 0 ? Integer.MAX_VALUE : i;
				}));
			} else {
				sorter.setSortType(getContainer().getSortType());
				sorter.setSortOrder(getContainer().getSortOrder());
				try {
					shown.sort(sorter);
				}
				catch (IllegalArgumentException ex) {
					AncientWarfareAutomation.LOG.error("Error sorting warehouse items: ", ex);
				}
			}
			lastOrder = shown;
			entries = new ArrayList<>();
			for (ItemHashEntry entry : shown) {
				entries.add(new ItemGrid.Entry(entry.getItemStack().copyWithCount(1), getContainer().itemMap.getCount(entry), entry));
			}
		}
		return entries;
	}

	@Override
	public void setupElements() {
		stockChanged = true; //rebuild; with the same search and sort, Shift keeps the order
	}

	private void paint(GuiGraphics graphics, int left, int top, int mouseX, int mouseY) {
		WorksiteTabs.paintHeader(graphics, left, top, getTitle(), tabs[0], tabs.length);
		Kit.well(graphics, left + 8, top + 28, 112, 14);
		List<ItemGrid.Entry> shown = entries();
		if (shown.isEmpty()) {
			Component empty = search.getValue().isEmpty() ? Component.translatable("guistrings.warehouse.empty")
					: Component.translatable("guistrings.warehouse.no_match", search.getValue());
			Kit.text(graphics, empty, left + 18, top + 52, 156, Theme.Colour.KIT_HINT.get(), false);
		}
		boolean full = getContainer().isWarehouseFull();
		Kit.text(graphics, Component.translatable("guistrings.warehouse.stored", getContainer().currentStored, getContainer().maxStorage), left + 8, top + 124, 176,
				full ? Theme.Colour.KIT_REFUSE.get() : Theme.Colour.KIT_SEC.get(), false);
		Kit.rule(graphics, left + 4, top + 134, 184);
	}

	@Nullable
	@Override
	protected StripText elementStrip(int mouseX, int mouseY) {
		int x = mouseX - leftPos;
		int y = mouseY - topPos;
		if (x >= 8 && x < 120 && y >= 28 && y < 42) {
			return StripText.of(Component.translatable("guistrings.warehouse.s.search"), Component.translatable("guistrings.warehouse.s.search2"));
		}
		if (getContainer().isWarehouseFull() && x >= 8 && x < 184 && y >= 122 && y < 134) {
			return StripText.refused(Component.translatable("guistrings.warehouse.s.full"), null);
		}
		return null;
	}

	@Override
	public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
		//typing stays in the search field: Esc and Enter end it there, E is a letter (the field takes it)
		if (search.isFocused() && (keyCode == GLFW.GLFW_KEY_ESCAPE || keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER)) {
			search.setFocused(false);
			setFocused(null);
			return true;
		}
		if (!search.isFocused() && WorksiteTabs.key(keyCode, modifiers, getContainer().tileEntity, tabs, WorksiteTabs.Tab.FARM)) {
			return true;
		}
		return super.keyPressed(keyCode, scanCode, modifiers);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		int x = (int) mouseX - leftPos;
		int y = (int) mouseY - topPos;
		if (x >= 8 && x < 186 && y >= 47 && y < 119 && grid.scroll().wheel(scrollY)) {
			return true;
		}
		return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
	}

	/* for the showcase */
	public void searchForChecks(String text) {
		search.setValue(text);
	}

	/* checks: the search field, and how many kinds the grid shows now */
	public SearchField searchFieldForChecks() {
		return search;
	}

	public int shownForChecks() {
		return entries().size();
	}
}
