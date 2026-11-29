package net.shadowmage.ancientwarfare.automation.gui;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.shadowmage.ancientwarfare.automation.container.ContainerWorksiteWorkers;
import net.shadowmage.ancientwarfare.core.container.ContainerBase;
import net.shadowmage.ancientwarfare.core.gui.GuiContainerBase;
import net.shadowmage.ancientwarfare.core.gui.elements.Button;
import net.shadowmage.ancientwarfare.core.gui.elements.Label;
import net.shadowmage.ancientwarfare.core.gui.kit.Kit;
import net.shadowmage.ancientwarfare.core.gui.kit.Painter;
import net.shadowmage.ancientwarfare.core.gui.kit.StatusStrip;
import net.shadowmage.ancientwarfare.core.gui.kit.StripText;
import net.shadowmage.ancientwarfare.core.gui.kit.Tile;
import net.shadowmage.ancientwarfare.core.gui.theme.Theme;
import net.shadowmage.ancientwarfare.npc.item.ItemNpcSpawner;

import javax.annotation.Nullable;

/*
 * The workers assigned to a worksite, with an ✘ to un-assign each. On a worksite with tabs (the crop farm) it is the
 * Workers tab in the dark set: icon, name, "Lv 20 T2" and ✘ per row, the strip for what
 * each does. Other worksites keep the old screen.
 */
public class GuiWorksiteWorkers extends GuiContainerBase<ContainerWorksiteWorkers> {
	private static final int ROWS = 10;
	private static final int ROW_Y = 42;
	private static final int ROW_H = 16;
	private final boolean tabs;
	private Tile[] tabTiles;
	private final Tile[] unassign = new Tile[ROWS];

	public GuiWorksiteWorkers(ContainerBase container) {
		super(container, 178, 30 + ROWS * 12 + 8);
		tabs = WorksiteTabs.enabled(getContainer().tileEntity);
		if (tabs) {
			imageWidth = WorksiteTabs.W;
			imageHeight = WorksiteTabs.H;
		}
	}

	@Override
	protected Theme.Set themeSet() {
		return tabs ? Theme.relaid() : super.themeSet();
	}

	@Override
	public void initElements() {
		if (!tabs) {
			return;
		}
		addGuiElement(new Painter(this::paint));
		tabTiles = WorksiteTabs.create(player, getContainer().tileEntity, WorksiteTabs.Tab.WORKERS, () -> {}, () -> getContainer().workers.size());
		for (int i = 0; i < tabTiles.length; i++) {
			addVanillaWidget(tabTiles[i], WorksiteTabs.tabX(i, tabTiles.length), 4);
		}
		for (int i = 0; i < ROWS; i++) {
			int row = i;
			unassign[i] = new Tile(14, 14, Component.literal("✘"), b -> {
				ContainerWorksiteWorkers.Entry entry = entry(row);
				if (entry != null) {
					getContainer().unassign(entry.entityId);
				}
			}).greyed(() -> {
				//a friend may open the block, but only the worker's owner or team may command it (the server ignores others)
				ContainerWorksiteWorkers.Entry entry = entry(row);
				return entry != null && !entry.mayUnassign ? Component.translatable("guistrings.automation.wk.s.unassign_off") : null;
			}).strip(() -> {
				ContainerWorksiteWorkers.Entry entry = entry(row);
				return entry == null ? null : StripText.of(Component.translatable("guistrings.automation.wk.s.unassign", name(entry)),
						Component.translatable("guistrings.automation.wk.s.unassign2", name(entry)));
			});
			addVanillaWidget(unassign[i], 174, ROW_Y + ROW_H * i + 1);
		}
		statusStrip = new StatusStrip(1, WorksiteTabs.STRIP_Y, imageWidth - 2).idle(() -> StripText.of(
				WorksiteTabs.name(getContainer().tileEntity, WorksiteTabs.Tab.WORKERS, getContainer().workers.size()), Component.translatable("guistrings.automation.wk.idle2")));
	}

	/*
	 * The rows under "Assigned workers": the assigned workers (or "None" when only self-chosen ones exist), then the
	 * heading "Working here on their own" and those workers. At most ROWS rows, headings included; when more, the last
	 * row is "and N more". kind: ASSIGNED, NONE, HEADING, AUTO, MORE.
	 */
	private record Row(int kind, @Nullable ContainerWorksiteWorkers.Entry entry, int more) {}

	private static final int ASSIGNED = 0, NONE = 1, HEADING = 2, AUTO = 3, MORE = 4;

	private java.util.List<Row> rows() {
		java.util.List<Row> all = new java.util.ArrayList<>();
		java.util.List<ContainerWorksiteWorkers.Entry> assigned = getContainer().workers;
		java.util.List<ContainerWorksiteWorkers.Entry> auto = getContainer().autoWorkers;
		if (assigned.isEmpty() && auto.isEmpty()) {
			return all;
		}
		if (assigned.isEmpty()) {
			all.add(new Row(NONE, null, 0));
		}
		assigned.forEach(e -> all.add(new Row(ASSIGNED, e, 0)));
		if (!auto.isEmpty()) {
			all.add(new Row(HEADING, null, 0));
			auto.forEach(e -> all.add(new Row(AUTO, e, 0)));
		}
		if (all.size() <= ROWS) {
			return all;
		}
		java.util.List<Row> shown = new java.util.ArrayList<>(all.subList(0, ROWS - 1));
		long hidden = all.subList(ROWS - 1, all.size()).stream().filter(r -> r.kind() == ASSIGNED || r.kind() == AUTO).count();
		shown.add(new Row(MORE, null, (int) hidden));
		return shown;
	}

	/* the assigned worker on a row (the one its ✘ un-assigns), or null */
	@Nullable
	private ContainerWorksiteWorkers.Entry entry(int row) {
		java.util.List<Row> rows = rows();
		return row >= 0 && row < rows.size() && rows.get(row).kind() == ASSIGNED ? rows.get(row).entry() : null;
	}

	private static Component name(ContainerWorksiteWorkers.Entry entry) {
		return entry.customName.isEmpty() ? Component.translatable(entry.typeKey) : Component.literal(entry.customName);
	}

	@Override
	protected boolean onGuiCloseRequested() {
		if (tabs) {
			return super.onGuiCloseRequested(); //E or Esc closes the whole screen; the first tab is the way back
		}
		getContainer().close();
		return false;
	}

	@Override
	public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
		if (tabTiles != null && WorksiteTabs.key(keyCode, modifiers, getContainer().tileEntity, tabTiles, WorksiteTabs.Tab.WORKERS)) {
			return true;
		}
		return super.keyPressed(keyCode, scanCode, modifiers);
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTicks) {
		if (tabs) {
			for (int i = 0; i < ROWS; i++) {
				unassign[i].visible = entry(i) != null;
			}
		}
		super.render(graphics, mouseX, mouseY, partialTicks);
	}

	private void paint(GuiGraphics graphics, int left, int top, int mouseX, int mouseY) {
		WorksiteTabs.paintHeader(graphics, left, top, getTitle(), WorksiteTabs.selectedTile(getContainer().tileEntity, tabTiles, WorksiteTabs.Tab.WORKERS), tabTiles.length);
		Kit.heading(graphics, Component.translatable("guistrings.automation.workers_title"), left + 8, top + 30, 176);
		java.util.List<Row> list = rows();
		if (list.isEmpty()) {
			java.util.List<net.minecraft.util.FormattedCharSequence> lines = font.split(Component.translatable("guistrings.automation.workers_none"), 176);
			for (int i = 0; i < Math.min(3, lines.size()); i++) {
				graphics.drawString(font, lines.get(i), left + 8, top + ROW_Y + 4 + i * 10, Theme.Colour.KIT_HINT.get(), false);
			}
			return;
		}
		int hovered = rowAt(mouseX - left, mouseY - top);
		int rows = list.size();
		for (int i = 0; i < rows; i++) {
			int y = top + ROW_Y + ROW_H * i;
			Row row = list.get(i);
			if (row.kind() == MORE) {
				Kit.text(graphics, Component.translatable("guistrings.automation.workers_more", row.more()), left + 8, y + 4, 176, Theme.Colour.KIT_SEC.get(), false);
				break;
			}
			if (row.kind() == NONE) {
				Kit.text(graphics, Component.translatable("guistrings.automation.workers_none_short"), left + 8, y + 4, 176, Theme.Colour.KIT_HINT.get(), false);
				continue;
			}
			if (row.kind() == HEADING) {
				Kit.heading(graphics, Component.translatable("guistrings.automation.workers_auto"), left + 8, y + 4, 176);
				continue;
			}
			ContainerWorksiteWorkers.Entry entry = row.entry();
			if (i == hovered) {
				graphics.fill(left + 4, y, left + 188, y + ROW_H, Theme.Colour.KIT_ROW_HOVER.get());
			}
			if (!entry.npcType.isEmpty()) {
				Kit.icon(graphics, ItemNpcSpawner.getStackForNpcType(entry.npcType, entry.npcSubType), left + 8, y, false);
			}
			Kit.text(graphics, name(entry), left + 28, y + 4, 64, Theme.Colour.KIT_BODY.get(), false);
			graphics.drawString(font, Component.translatable("guistrings.automation.wk.level", entry.level, entry.tier), left + 96, y + 4, Theme.Colour.KIT_SEC.get(), false);
		}
		Kit.text(graphics, Component.translatable("guistrings.automation.workers_nearby_only"), left + 8, top + ROW_Y + ROW_H * rows + 2, 176, Theme.Colour.KIT_HINT.get(), false);
	}

	/* the row of a worker (assigned or self-chosen) under the mouse, or -1 */
	private int rowAt(int x, int y) {
		if (x < 4 || x >= 172 || y < ROW_Y) {
			return -1;
		}
		int row = (y - ROW_Y) / ROW_H;
		java.util.List<Row> rows = rows();
		return row < rows.size() && (rows.get(row).kind() == ASSIGNED || rows.get(row).kind() == AUTO) ? row : -1;
	}

	@Nullable
	@Override
	protected StripText elementStrip(int mouseX, int mouseY) {
		if (!tabs) {
			return null;
		}
		int row = rowAt(mouseX - leftPos, mouseY - topPos);
		Row hovered = row < 0 ? null : rows().get(row);
		ContainerWorksiteWorkers.Entry entry = hovered == null ? null : hovered.entry();
		return entry == null ? null : StripText.of(Component.translatable("guistrings.automation.wk.s.row", name(entry), entry.level, entry.tier),
				hovered.kind() == AUTO ? Component.translatable("guistrings.automation.wk.s.row_auto") : null);
	}

	@Override
	public void setupElements() {
		if (tabs) {
			return;
		}
		clearElements();
		addGuiElement(new Label(8, 6, "guistrings.automation.workers_title"));
		addGuiElement(new Label(8, 30 + ROWS * 12 - 4, "guistrings.automation.workers_nearby_only"));
		if (getContainer().workers.isEmpty()) {
			addGuiElement(new Label(8, 22, "guistrings.automation.workers_none"));
			return;
		}
		int y = 22;
		int shown = 0;
		for (ContainerWorksiteWorkers.Entry entry : getContainer().workers) {
			if (shown == ROWS - 1 && getContainer().workers.size() > ROWS) {
				addGuiElement(Label.literal(8, y, I18n.get("guistrings.automation.workers_more", getContainer().workers.size() - shown)));
				break;
			}
			String name = entry.customName.isEmpty() ? I18n.get(entry.typeKey) : entry.customName + " (" + I18n.get(entry.typeKey) + ")";
			addGuiElement(Label.literal(8, y, name));
			addGuiElement(Label.literal(118, y, I18n.get("guistrings.automation.workers_level", entry.level, entry.tier)));
			int id = entry.entityId;
			if (!entry.mayUnassign) { //the server would ignore it: only the worker's owner or team may
				y += 12;
				shown++;
				continue;
			}
			Button clear = new Button(160, y - 1, 10, 10, "x") {
				@Override
				protected void onPressed() {
					getContainer().unassign(id);
				}
			};
			clear.addTooltip("guistrings.automation.workers_unassign");
			addGuiElement(clear);
			y += 12;
			shown++;
		}
	}

	/* on a tabbed worksite: the block's name, the panel title and the narrator's */
	@Override
	public net.minecraft.network.chat.Component getTitle() {
		return tabs ? getContainer().tileEntity.getBlockState().getBlock().getName() : super.getTitle();
	}
}
