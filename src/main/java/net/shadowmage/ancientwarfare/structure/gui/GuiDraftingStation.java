package net.shadowmage.ancientwarfare.structure.gui;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.items.SlotItemHandler;
import net.shadowmage.ancientwarfare.automation.gui.WorksiteTabs;
import net.shadowmage.ancientwarfare.core.container.ContainerBase;
import net.shadowmage.ancientwarfare.core.gui.GuiContainerBase;
import net.shadowmage.ancientwarfare.core.gui.elements.Text;
import net.shadowmage.ancientwarfare.core.gui.kit.ItemGrid;
import net.shadowmage.ancientwarfare.core.gui.kit.Kit;
import net.shadowmage.ancientwarfare.core.gui.kit.Painter;
import net.shadowmage.ancientwarfare.core.gui.kit.RowScroll;
import net.shadowmage.ancientwarfare.core.gui.kit.StatusStrip;
import net.shadowmage.ancientwarfare.core.gui.kit.StripText;
import net.shadowmage.ancientwarfare.core.gui.kit.Tile;
import net.shadowmage.ancientwarfare.core.gui.theme.Theme;
import net.shadowmage.ancientwarfare.structure.container.ContainerDraftingStation;
import net.shadowmage.ancientwarfare.structure.init.AWStructureItems;
import net.shadowmage.ancientwarfare.structure.template.StructureTemplateManager;
import org.lwjgl.glfw.GLFW;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/*
 * The drafting station in the dark set: the crop farm frame (192 x 240) with three client-side tabs.
 * - Draft: the chosen structure, Start / Stop (two clicks: the items used so far are lost), how many items it has used,
 *   Output, the 27 Input slots and the player's inventory.
 * - Needs: what it still has to eat, as a read-only item grid. The slots are hidden.
 * - Structures: the survival templates with a search; a click chooses one and goes back to Draft. The slots are hidden.
 * The separate structure list screen is folded in here. No packet or save change.
 */
public class GuiDraftingStation extends GuiContainerBase<ContainerDraftingStation> {
	private static final int W = WorksiteTabs.W;
	private static final int H = WorksiteTabs.H;
	private static final int STRIP_Y = WorksiteTabs.STRIP_Y;
	private static final int TABS = 3;
	private static final int DRAFT = 0;
	private static final int NEEDS = 1;
	private static final int STRUCTURES = 2;
	private static final long CONFIRM_MS = 3000;
	private static final int BAR_X = 72;
	private static final int BAR_Y = 50;
	private static final int BAR_W = 88;
	private static final int LIST_Y = 48;
	private static final int ROW_H = 16;
	private static final int ROWS = 10;

	private int tab = DRAFT;
	private Tile[] tabs;
	private Tile startStop;
	private long confirmUntil;
	private ItemGrid needs;
	private Text search;
	private RowScroll scroll;
	/* the filtered, sorted template list, rebuilt only when the search text or the template set changes */
	private List<String> filtered = List.of();
	@Nullable
	private String filteredFor;
	private int filteredFrom = -1;

	public GuiDraftingStation(ContainerBase container) {
		super(container, W, H);
	}

	@Override
	protected Theme.Set themeSet() {
		return Theme.relaid();
	}

	@Override
	public Component getTitle() {
		return net.shadowmage.ancientwarfare.structure.init.AWStructureBlocks.DRAFTING_STATION.get().getName();
	}

	@Nullable
	private String structure() {
		String name = getContainer().structureName;
		return name == null || name.isEmpty() ? null : name;
	}

	private boolean started() {
		return getContainer().isStarted;
	}

	/* finished and waiting for Output to be emptied */
	private boolean waiting() {
		return getContainer().isFinished() && !getContainer().getSlot(27).getItem().isEmpty();
	}

	private long needed() {
		long sum = 0;
		for (ItemStack stack : getContainer().neededResources) {
			sum += stack.getCount();
		}
		return sum;
	}

	/* items used = total - still needed (the tile never lowers remainingTime) */
	private long used() {
		return Math.max(0, getContainer().getTotalTime() - needed());
	}

	@Override
	public void initElements() {
		addGuiElement(new Painter(this::paint));
		statusStrip = new StatusStrip(1, STRIP_Y, W - 2).idle(this::idle);
		tabs = new Tile[TABS];
		String[] keys = {"draft", "needs", "structures"};
		ItemStack[] icons = {new ItemStack(net.shadowmage.ancientwarfare.structure.init.AWStructureBlocks.DRAFTING_STATION.get().asItem()),
				new ItemStack(Items.PAPER), new ItemStack(AWStructureItems.STRUCTURE_BUILDER_TICKED.get())};
		for (int t = 0; t < TABS; t++) {
			int index = t;
			tabs[t] = new Tile(WorksiteTabs.tabWidth(TABS), 20, Component.empty(), b -> select(index))
					.text(() -> Component.translatable("guistrings.drafting.tab." + keys[index])).icon(icons[index]).iconOnly().selected(() -> tab == index)
					.strip(() -> StripText.of(Component.translatable("guistrings.drafting.tab.s." + keys[index]),
							tab == index ? Component.translatable("guistrings.automation.tab.s.here") : null));
			addVanillaWidget(tabs[t], WorksiteTabs.tabX(t, TABS), 4);
		}
		startStop = new Tile(60, 16, Component.empty(), b -> {
			if (!started()) {
				getContainer().handleStartInput();
				return;
			}
			long now = net.minecraft.Util.getMillis();
			if (now < confirmUntil) {
				confirmUntil = 0;
				getContainer().handleStopInput();
			} else {
				confirmUntil = now + CONFIRM_MS;
			}
		}).text(() -> !started() ? Component.translatable("guistrings.drafting.start")
				: confirming() ? Component.translatable("guistrings.vehicle.pack_sure").withColor(Theme.Colour.KIT_REFUSE.get())
				: Component.translatable("guistrings.drafting.stop"))
				.greyed(() -> !started() && structure() == null ? Component.translatable("guistrings.drafting.s.start_off") : null)
				.strip(() -> started() ? StripText.of(Component.translatable("guistrings.drafting.s.stop"), Component.translatable("guistrings.drafting.s.stop2"))
						: StripText.of(Component.translatable("guistrings.drafting.s.start"), null));
		addVanillaWidget(startStop, 8, 44);

		needs = new ItemGrid(9, 9, this::needEntries, new ItemGrid.Clicks() {
			@Override
			public void item(ItemGrid.Entry entry, boolean right, boolean shift) {
			}

			@Override
			public void empty(boolean right, boolean shift) {
			}
		}).itemStrip(e -> StripText.of(Component.translatable("guistrings.drafting.s.need", e.count(), e.stack().getHoverName()), null));
		addVanillaWidget(needs, 16, 34);
		addVanillaWidget(needs.scroll(), 180, 33);

		search = new Text(9, 31, 174, "", this) {
			@Override
			public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
				super.render(graphics, mouseX, mouseY, partialTick);
				if (getText().isEmpty() && !selected()) {
					graphics.drawString(font, Component.translatable("guistrings.drafting.search"), renderX + 2, renderY + 2, Theme.Colour.KIT_HINT.get(), false);
				}
			}
		}.markSearch();
		scroll = new RowScroll(ROWS * ROW_H, ROWS, () -> templates().size());
		addVanillaWidget(scroll, 186, LIST_Y);
		applyTab();
	}

	/* one cell per item and components, with the total still needed (the list holds one entry per stack, and part-eaten
	   entries of the same item, so the strip would give one entry's count) */
	private List<ItemGrid.Entry> needEntries() {
		List<ItemStack> kinds = new ArrayList<>();
		List<Long> counts = new ArrayList<>();
		for (ItemStack stack : getContainer().neededResources) {
			int at = -1;
			for (int k = 0; k < kinds.size(); k++) {
				if (ItemStack.isSameItemSameComponents(kinds.get(k), stack)) {
					at = k;
					break;
				}
			}
			if (at < 0) {
				kinds.add(stack);
				counts.add((long) stack.getCount());
			} else {
				counts.set(at, counts.get(at) + stack.getCount());
			}
		}
		List<ItemGrid.Entry> list = new ArrayList<>();
		for (int k = 0; k < kinds.size(); k++) {
			list.add(new ItemGrid.Entry(kinds.get(k), counts.get(k), k));
		}
		return list;
	}

	/* today's filter: the name contains the text, any case; sorted by name, any case */
	private List<String> templates() {
		String text = search.getText().toLowerCase(Locale.ROOT);
		int size = StructureTemplateManager.getSurvivalTemplates().size();
		if (!text.equals(filteredFor) || size != filteredFrom) {
			filteredFor = text;
			filteredFrom = size;
			filtered = StructureTemplateManager.getSurvivalTemplates().stream()
					.filter(name -> name.toLowerCase(Locale.ROOT).contains(text))
					.sorted(Comparator.comparing(name -> name.toLowerCase(Locale.ROOT))).toList();
		}
		return filtered;
	}

	private boolean confirming() {
		return started() && net.minecraft.Util.getMillis() < confirmUntil;
	}

	@Nullable
	private StripText idle() {
		return switch (tab) {
			case NEEDS -> StripText.of(Component.translatable("guistrings.drafting.tab.s.needs"), null);
			case STRUCTURES -> started() ? StripText.refused(Component.translatable("guistrings.drafting.s.locked"), null)
					: StripText.of(Component.translatable("guistrings.drafting.tab.s.structures"), null);
			default -> waiting() ? StripText.refused(Component.translatable("guistrings.drafting.wait_output"), null)
					: started() ? StripText.of(Component.translatable("guistrings.drafting.s.working"), Component.translatable("guistrings.drafting.s.working2"))
					: StripText.of(Component.translatable("guistrings.drafting.tab.s.draft"), null);
		};
	}

	private void select(int index) {
		if (tab != index) {
			tab = index;
			confirmUntil = 0;
			applyTab();
		}
	}

	/* Needs and Structures hide the station's and the player's slots; the search field is on Structures only */
	private void applyTab() {
		if (tab == DRAFT) {
			getContainer().addSlots();
		} else {
			getContainer().removeSlots();
		}
		if (tab != STRUCTURES) {
			if (search.selected()) {
				onWidgetDeselected(search);
			}
			removeGuiElement(search);
		} else if (!getElementsForChecks().contains(search)) {
			search.updateGuiPosition(leftPos, topPos); //placed only in init: added later, it kept the window's corner
			addGuiElement(search);
		}
	}

	@Override
	public void setupElements() {
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTicks) {
		startStop.visible = startStop.active = tab == DRAFT;
		needs.visible = needs.active = tab == NEEDS && !getContainer().neededResources.isEmpty();
		needs.scroll().visible = tab == NEEDS;
		scroll.visible = tab == STRUCTURES;
		super.render(graphics, mouseX, mouseY, partialTicks);
	}

	@Override
	public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
		if (keyCode == GLFW.GLFW_KEY_TAB && Screen.hasControlDown()) {
			select((tab + (Screen.hasShiftDown() ? TABS - 1 : 1)) % TABS);
			return true;
		}
		return super.keyPressed(keyCode, scanCode, modifiers);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		int y = (int) mouseY - topPos;
		if (tab == STRUCTURES && y >= LIST_Y && y < LIST_Y + ROWS * ROW_H && scroll.wheel(scrollY)) {
			return true;
		}
		return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
	}

	@Override
	public boolean mouseClicked(double mouseX, double mouseY, int button) {
		int row = rowAt((int) mouseX - leftPos, (int) mouseY - topPos);
		if (row >= 0 && button == 0) {
			if (!started()) {
				getContainer().handleNameSelection(templates().get(scroll.first() + row));
				net.minecraft.client.Minecraft.getInstance().getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK, 1.0F));
				select(DRAFT);
			}
			return true;
		}
		return super.mouseClicked(mouseX, mouseY, button);
	}

	private int rowAt(int x, int y) {
		if (tab != STRUCTURES || x < 4 || x >= 184 || y < LIST_Y) {
			return -1;
		}
		int row = (y - LIST_Y) / ROW_H;
		return row < ROWS && scroll.first() + row < templates().size() ? row : -1;
	}

	private void paint(GuiGraphics graphics, int left, int top, int mouseX, int mouseY) {
		WorksiteTabs.paintHeader(graphics, left, top, getTitle(), tabs[tab], TABS);
		switch (tab) {
			case DRAFT -> paintDraft(graphics, left, top);
			case NEEDS -> paintNeeds(graphics, left, top);
			default -> paintStructures(graphics, left, top, mouseX, mouseY);
		}
	}

	private void paintDraft(GuiGraphics graphics, int left, int top) {
		String name = structure();
		if (name == null) {
			graphics.drawString(font, Component.translatable("guistrings.drafting.none"), left + 8, top + 30, Theme.Colour.KIT_REFUSE.get(), false);
		} else {
			Kit.text(graphics, Component.literal(name), left + 8, top + 30, 176, Theme.Colour.KIT_BODY.get(), false);
		}
		long total = getContainer().getTotalTime();
		graphics.fill(left + BAR_X, top + BAR_Y, left + BAR_X + BAR_W, top + BAR_Y + 6, Theme.Colour.KIT_RULE.get());
		if (name != null && total > 0) {
			long used = waiting() ? total : used();
			graphics.fill(left + BAR_X, top + BAR_Y, left + BAR_X + (int) (BAR_W * Math.min(1D, used / (double) total)), top + BAR_Y + 6, Theme.Colour.GOOD.get());
			Kit.textRight(graphics, Component.translatable("guistrings.drafting.progress", used, total), left + 160, top + 40, Theme.Colour.KIT_SEC.get(), false);
		}
		Kit.heading(graphics, Component.translatable("guistrings.drafting.input"), left + 8, top + 66, 176);
		Kit.rule(graphics, left + 4, top + 134, 184);
	}

	private void paintNeeds(GuiGraphics graphics, int left, int top) {
		if (getContainer().neededResources.isEmpty()) {
			graphics.drawString(font, Component.translatable("guistrings.drafting.needs_empty"), left + 8, top + 38, Theme.Colour.KIT_HINT.get(), false);
		}
	}

	private void paintStructures(GuiGraphics graphics, int left, int top, int mouseX, int mouseY) {
		Kit.well(graphics, left + 8, top + 30, 176, 14);
		List<String> list = templates();
		if (list.isEmpty()) {
			graphics.drawString(font, Component.translatable("guistrings.drafting.list_empty"), left + 8, top + LIST_Y + 4, Theme.Colour.KIT_HINT.get(), false);
			return;
		}
		int hovered = rowAt(mouseX - left, mouseY - top);
		boolean locked = started();
		for (int r = 0; r < ROWS && scroll.first() + r < list.size(); r++) {
			String name = list.get(scroll.first() + r);
			int y = top + LIST_Y + ROW_H * r;
			if (name.equals(structure())) {
				graphics.fill(left + 4, y, left + 184, y + ROW_H, Theme.Colour.KIT_SEL.get());
			} else if (r == hovered && !locked) {
				graphics.fill(left + 4, y, left + 184, y + ROW_H, Theme.Colour.KIT_ROW_HOVER.get());
			}
			Kit.text(graphics, Component.literal(name), left + 8, y + 4, 172, locked ? Theme.Colour.KIT_OFF_TXT.get() : Theme.Colour.KIT_TXT.get(), false);
		}
	}

	/* the line with the name in it, the name cut so the whole line fits the strip */
	private static Component withName(String key, String name) {
		int left = 184 - Kit.font().width(Component.translatable(key, ""));
		return Component.translatable(key, Kit.cut(Component.literal(name), Math.max(8, left)));
	}

	@Nullable
	@Override
	protected StripText elementStrip(int mouseX, int mouseY) {
		int x = mouseX - leftPos;
		int y = mouseY - topPos;
		int row = rowAt(x, y);
		if (row >= 0) {
			return rowStrip(templates().get(scroll.first() + row));
		}
		if (tab == DRAFT && structure() != null && getContainer().getTotalTime() > 0 && x >= BAR_X && x < BAR_X + BAR_W && y >= 38 && y < 58) {
			long total = getContainer().getTotalTime();
			return StripText.of(Component.translatable("guistrings.drafting.s.bar", waiting() ? total : used(), total), null);
		}
		if (tab == STRUCTURES && x >= 8 && x < 184 && y >= 30 && y < 44) {
			return StripText.of(Component.translatable("guistrings.drafting.search"), null);
		}
		return null;
	}

	private StripText rowStrip(String name) {
		if (started()) {
			return StripText.refused(Component.translatable("guistrings.drafting.s.locked"), null);
		}
		return StripText.of(withName("guistrings.drafting.s.row", name), Component.translatable(scroll.scrolls() ? "guistrings.npc.ord.scroll" : "guistrings.drafting.s.row2"));
	}

	@Nullable
	@Override
	protected StripText slotStrip(Slot slot) {
		if (!(slot instanceof SlotItemHandler)) {
			return null;
		}
		return getContainer().slots.indexOf(slot) == 27 ? StripText.of("guistrings.drafting.s.output", null) : StripText.of("guistrings.drafting.s.input", null);
	}

	/* checks: the strips of an input and the output slot, the bar, and a structure row */
	@Override
	public Map<String, StripText> extraStripsForChecks() {
		Map<String, StripText> strips = new LinkedHashMap<>();
		if (tab == DRAFT) {
			strips.put("Strip input slot", StripText.of("guistrings.drafting.s.input", null));
			strips.put("Strip output slot", StripText.of("guistrings.drafting.s.output", null));
			if (structure() != null && getContainer().getTotalTime() > 0) {
				strips.put("Strip bar", StripText.of(Component.translatable("guistrings.drafting.s.bar", used(), getContainer().getTotalTime()), null));
			}
		} else if (tab == STRUCTURES && !templates().isEmpty()) {
			strips.put("Strip structure row", rowStrip(templates().get(scroll.first())));
		}
		return strips;
	}

	/* for the showcase */
	public void tabForChecks(int index) {
		select(index);
	}

	@Override
	public List<int[]> textFieldsOnEveryTabForChecks() {
		List<int[]> fields = new ArrayList<>();
		int now = tab;
		for (int t = 0; t < TABS; t++) {
			select(t);
			for (Object element : getElementsForChecks()) {
				if (element instanceof Text text && text.isVisibleForChecks()) {
					fields.add(text.getBoundsForChecks());
				}
			}
		}
		select(now);
		return fields;
	}

	/* for the showcase: type into the search field */
	public void searchForChecks(String text) {
		select(STRUCTURES);
		search.setText(text);
	}

	/* for the showcase: how many structures the list shows now */
	public int shownForChecks() {
		return templates().size();
	}

	@Override
	protected boolean onGuiCloseRequested() {
		getContainer().addSlots();
		return super.onGuiCloseRequested();
	}
}
