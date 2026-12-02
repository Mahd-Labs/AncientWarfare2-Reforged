package net.shadowmage.ancientwarfare.npc.gui;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.shadowmage.ancientwarfare.automation.gui.WorksiteTabs;
import net.shadowmage.ancientwarfare.core.container.ContainerBase;
import net.shadowmage.ancientwarfare.core.gui.GuiContainerBase;
import net.shadowmage.ancientwarfare.core.gui.elements.Stepper;
import net.shadowmage.ancientwarfare.core.gui.elements.Text;
import net.shadowmage.ancientwarfare.core.gui.kit.Kit;
import net.shadowmage.ancientwarfare.core.gui.kit.Painter;
import net.shadowmage.ancientwarfare.core.gui.kit.RowScroll;
import net.shadowmage.ancientwarfare.core.gui.kit.StatusStrip;
import net.shadowmage.ancientwarfare.core.gui.kit.StripText;
import net.shadowmage.ancientwarfare.core.gui.kit.Tile;
import net.shadowmage.ancientwarfare.core.gui.theme.Theme;
import net.shadowmage.ancientwarfare.npc.container.ContainerTownHall;
import net.shadowmage.ancientwarfare.npc.entity.NpcRecruits;
import net.shadowmage.ancientwarfare.npc.gamedata.HallFind;
import net.shadowmage.ancientwarfare.npc.gamedata.RecruitLines;
import net.shadowmage.ancientwarfare.npc.gamedata.RecruitRefusal;
import net.shadowmage.ancientwarfare.npc.gamedata.ScoutReport;
import net.shadowmage.ancientwarfare.npc.item.ItemNpcSpawner;
import net.shadowmage.ancientwarfare.npc.tile.TileTownHall.NpcDeathEntry;
import org.lwjgl.glfw.GLFW;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/*
 * The town hall, relaid in the dark set: the crop farm's frame (192 x 240, icon
 * tabs, player inventory at 138, strip at 216) with three tabs in one screen and one container:
 * - Hall: name, range (stepper up to the server's maximum), "Food stock" with the hall's 27 slots;
 * - Deaths (n): the death list, newest first, rows of 24 with the kit scroll bar, a two-click "Clear list";
 * - Structures (map icon): up to 8 unclaimed structures near the hall (from the server, asked for when the tab is selected), same rows;
 * - Capital (a capital hall only): who holds the town (CapitalTabPainter); no range stepper on a capital, its area is the town;
 * - Recruit (a capital whose town trains a unit): the server's quote for that unit, the Recruit button (RecruitLines writes the
 *   lines from the quote; the hall's slots are hidden, the player's stay);
 * - NPCs (after Structures): this hall's loaded NPCs the player may command (HallFind, asked for when the tab is selected and
 *   after each Find answer), each with a Find button that outlines the NPC on this client for 90 s (FindGlow).
 *   Then this hall's NPCs that are not loaded, at their last seen position ("last seen ..."), with no Find button.
 * The Deaths and structures tabs hide the slots (ContainerBase.removeSlots) instead of opening another screen. Name and range are sent
 * on close, as before.
 */
public class GuiTownHallInventory extends GuiContainerBase<ContainerTownHall> {
	private static final int W = WorksiteTabs.W;
	private static final int H = WorksiteTabs.H;
	private static final int STRIP_Y = WorksiteTabs.STRIP_Y;
	private static final int LIST_Y = 48;
	private static final int ROW_H = 24;
	private static final int ROWS = 6;
	private static final int HALL = 0, DEATHS = 1, SCOUT = 2, CAPITAL = 3, RECRUIT = 4, NPCS = 5;
	/* four tabs; five on a capital hall (the Capital tab), six when its town trains a unit (RecruitLines.tabCount, plus NPCs) */
	private int tabCount = 4;
	/* the NPCs tab: a Find button per shown row, at the right of line 1 */
	private static final int FIND_X = 146, FIND_W = 34;
	private final Tile[] findButtons = new Tile[ROWS];
	private RowScroll npcScroll;
	/* the Recruit tab asks the server for a fresh quote this often while it is open (inventory and stock change) */
	private static final long QUOTE_MS = 2000;
	private long nextQuoteAt;
	private Tile recruitButton;
	private static final long CONFIRM_MS = 3000;

	private int tab = HALL;
	private Text name;
	private Stepper range;
	private int rangeValue;
	/* the range was stepped in this screen: only then is it sent on close (the shown value follows the tile until then,
	 * so a screen opened before the server's last change arrived can't send that change back) */
	private boolean rangeChanged;
	private Tile[] tabs;
	private Tile clear;
	private Tile borders;
	private long confirmUntil;
	private RowScroll scroll;
	private RowScroll scoutScroll;
	private Tile claim;

	public GuiTownHallInventory(ContainerBase container) {
		super(container, W, H);
	}

	@Override
	protected Theme.Set themeSet() {
		return Theme.relaid();
	}

	@Override
	public Component getTitle() {
		String hall = getContainer().tileEntity.name;
		if (unnamed(hall) && capital()) {
			return Component.translatable(getContainer().tileEntity.getBlockState().getBlock().getDescriptionId()); //no item to name it
		}
		return unnamed(hall) ? new ItemStack(getContainer().tileEntity.getBlockState().getBlock().asItem()).getHoverName() : Component.literal(hall);
	}

	/* the field's text: empty while the hall has no name of its own (an empty field saves the default, as before) */
	private String shownName() {
		String hall = getContainer().tileEntity.name;
		return unnamed(hall) ? "" : hall;
	}

	/* no name given: empty, or the tile's default */
	private static boolean unnamed(String hall) {
		return hall == null || hall.isBlank() || hall.equals("Unnamed");
	}

	private boolean capital() {
		return getContainer().isCapital();
	}

	/* the unit this capital trains, from the server's capital data ("" until received, or for none) */
	private String unit() {
		net.shadowmage.ancientwarfare.npc.gamedata.CapitalTag c = getContainer().capital;
		return c == null ? "" : c.unit();
	}

	private int wantedTabCount() {
		return RecruitLines.tabCount(capital(), unit()) + 1;
	}

	/* the tabs in screen order: NPCs right after Structures, then Capital and Recruit when there are */
	private int[] order() {
		int[] all = {HALL, DEATHS, SCOUT, NPCS, CAPITAL, RECRUIT};
		return java.util.Arrays.copyOf(all, tabCount);
	}

	private int positionOf(int index) {
		int[] order = order();
		for (int i = 0; i < order.length; i++) {
			if (order[i] == index) {
				return i;
			}
		}
		return -1;
	}

	private List<NpcDeathEntry> newestFirst() {
		List<NpcDeathEntry> list = new ArrayList<>(getContainer().getDeathList());
		Collections.reverse(list);
		return list;
	}

	/* the idle strip: conquests and the owner's NPCs against the cap; line 2 says when the cap is reached */
	private StripText populationStrip() {
		ContainerTownHall c = getContainer();
		Object count = c.popCap >= 0 ? c.popCount : "-";
		Object cap = c.popCap >= 0 ? c.popCap : "-";
		boolean full = c.popCap >= 0 && c.popCount >= c.popCap;
		Component line1 = c.conquestOn ? Component.translatable("guistrings.npc.th.idle", c.popCap >= 0 ? c.conquests : "-", count, cap)
				: Component.translatable("guistrings.npc.th.idle_fixed", count, cap);
		return StripText.of(line1, Component.translatable(full ? "guistrings.npc.th.idle_full" : "guistrings.npc.th.idle2"));
	}

	/* the stepper's top: the owner's reach from the server, or the hall's stored range when that is higher (only down) */
	private int maxRange() {
		int stored = getContainer().tileEntity.getRange();
		return Math.max(stored, getContainer().maxRange >= 0 ? getContainer().maxRange : Math.max(stored, rangeValue));
	}

	/* why the stepper stops at its top: the reach and whether conquests raise it, or the server's fixed limit */
	private String rangeLimitReason() {
		ContainerTownHall c = getContainer();
		int top = maxRange();
		if (c.maxRange >= 0 && top > c.maxRange) {
			return I18n.get("guistrings.npc.th.s.range_above", c.maxRange);
		}
		return switch (c.reachNote) {
			case 1 -> I18n.get("guistrings.npc.th.s.range_reach", top, c.reachStep);
			case 2 -> I18n.get("guistrings.npc.th.s.range_reach_max", top);
			default -> I18n.get("guistrings.npc.th.s.range_max", top);
		};
	}

	@Override
	public void initElements() {
		addGuiElement(new Painter(this::paint));
		rangeValue = getContainer().tileEntity.getRange();
		tabCount = wantedTabCount();
		statusStrip = new StatusStrip(1, STRIP_Y, W - 2).idle(() -> tab == RECRUIT ? recruitStrip()
				: tab == NPCS ? npcsStrip()
				: tab == CAPITAL ? CapitalTabPainter.idleStrip(getContainer().capital, true)
				: tab == DEATHS
				? StripText.of(Component.translatable("guistrings.npc.th.tab.s.deaths"), null)
				: tab == SCOUT ? StripText.of(Component.translatable("guistrings.npc.th.tab.s.scout"), Component.translatable("guistrings.npc.th.sc.idle2"))
				: populationStrip());
		tabs = new Tile[NPCS + 1];
		for (int t = 0; t < tabs.length; t++) {
			int index = t;
			if (t == NPCS) {
				tabs[t] = new Tile(WorksiteTabs.tabWidth(tabCount), 20, Component.empty(), b -> select(index))
						.text(() -> Component.translatable("guistrings.npc.th.tab_npcs"))
						.icon(ItemNpcSpawner.getStackForNpcType("combat", "medic")).iconOnly().selected(() -> tab == index)
						.strip(() -> StripText.of(Component.translatable("guistrings.npc.th.tab.s.npcs"),
								tab == index ? Component.translatable("guistrings.automation.tab.s.here") : null));
				continue;
			}
			if (t == RECRUIT) {
				tabs[t] = new Tile(WorksiteTabs.tabWidth(5), 20, Component.translatable("guistrings.recruit.tab"), b -> select(index))
						.icon(this::recruitIcon).iconOnly().selected(() -> tab == index)
						//while open, the hovered tab says what the tab's strip says (the status line), not "you are on this tab"
						.strip(() -> tab == index ? recruitStrip() : StripText.of(Component.translatable("guistrings.recruit.tab"), null));
				continue;
			}
			String stripKey = t == CAPITAL ? "guistrings.capital.tab.s" : t == DEATHS ? "guistrings.npc.th.tab.s.deaths" : t == SCOUT ? "guistrings.npc.th.tab.s.scout" : "guistrings.npc.th.tab.s.hall";
			ItemStack icon = capital() ? GuiCapitalView.tabIcon(t) : t == DEATHS ? new ItemStack(Items.SKELETON_SKULL) : t == SCOUT ? new ItemStack(Items.FILLED_MAP)
					: new ItemStack(getContainer().tileEntity.getBlockState().getBlock().asItem());
			tabs[t] = new Tile(WorksiteTabs.tabWidth(tabCount), 20, Component.empty(), b -> select(index))
					.text(() -> index == CAPITAL ? getTitle() : index == DEATHS ? Component.translatable("guistrings.npc.th.tab_deaths", getContainer().getDeathList().size())
							: Component.translatable(index == SCOUT ? "guistrings.npc.th.tab_scout" : "guistrings.npc.th.tab_hall"))
					.icon(icon)
					.iconOnly().selected(() -> tab == index)
					.strip(() -> StripText.of(Component.translatable(stripKey),
							tab == index ? Component.translatable("guistrings.automation.tab.s.here") : null));
		}
		placeTabs();
		//the Capital tab's button: the claimer's side always sees it greyed ("Claimed")
		claim = CapitalTabPainter.claimTile(() -> getContainer().capital, () -> 0L, () -> {});
		addVanillaWidget(claim, CapitalTabPainter.CLAIM_X, CapitalTabPainter.CLAIM_Y);
		recruitButton = new Tile(RECRUIT_BUTTON_W, 16, Component.translatable("guistrings.recruit.button"), b -> {
			String u = getContainer().recruitQuote.getString("unit");
			if (!u.isEmpty() && !getContainer().recruitPending()) {
				getContainer().recruit(u);
				nextQuoteAt = net.minecraft.Util.getMillis() + QUOTE_MS;
			}
		}).greyed(() -> !getContainer().recruitPending() && RecruitLines.refusal(getContainer().recruitQuote) == RecruitRefusal.NONE ? null : recruitStripLine())
				.strip(this::recruitStrip);
		addVanillaWidget(recruitButton, RECRUIT_BUTTON_X, RECRUIT_BUTTON_Y);
		//the name field: the existing old Text, in a well (a vanilla field would change how it is saved)
		name = new Text(44, 28, 96, shownName(), this) {
			@Override
			public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
				super.render(graphics, mouseX, mouseY, partialTick);
				//no name yet: the block's name in hint grey where the name goes
				if (getText().isEmpty() && !selected()) {
					graphics.drawString(font, getTitle(), renderX + 2, renderY + 2, Theme.Colour.KIT_HINT.get(), false);
				}
			}
		};
		addGuiElement(name);
		range = new Stepper(Component.translatable("guistrings.npc.th.range"), 32, 1, maxRange(), rangeValue, value -> {
			rangeValue = value;
			rangeChanged = true;
		})
				.stripMode(16, () -> StripText.of(Component.translatable("guistrings.npc.th.s.range"), Component.translatable("guistrings.npc.th.s.range2", maxRange())))
				.steps(1, 8);
		addVanillaWidget(range, 44, 46);
		//town borders: this player's own switch (the same as its key), right of the name well
		borders = new Tile(20, 16, Component.translatable("keybind.ancientwarfare.town_borders"), b -> net.shadowmage.ancientwarfare.npc.borders.TownBordersClient.toggle())
				.icon(new ItemStack(Items.MAP)).iconOnly().selected(net.shadowmage.ancientwarfare.npc.borders.TownBordersClient::isOn)
				.strip(() -> StripText.of(Component.translatable("guistrings.npc.th.borders.s"), Component.translatable("guistrings.npc.th.borders.s2")));
		addVanillaWidget(borders, 164, 27);
		clear = new Tile(60, 16, Component.empty(), b -> {
			long now = net.minecraft.Util.getMillis();
			if (now < confirmUntil) {
				getContainer().clearList();
				confirmUntil = 0;
			} else {
				confirmUntil = now + CONFIRM_MS;
			}
		}).text(() -> confirming() ? Component.translatable("guistrings.npc.th.dl.clear_confirm").withColor(Theme.Colour.KIT_REFUSE.get())
				: Component.translatable("guistrings.npc.th.dl.clear"))
				.greyed(() -> getContainer().getDeathList().isEmpty() ? Component.translatable("guistrings.npc.th.dl.s.clear_off") : null)
				.strip(() -> StripText.of(Component.translatable("guistrings.npc.th.dl.s.clear"), Component.translatable("guistrings.npc.th.dl.s.clear2")));
		addVanillaWidget(clear, 124, 28);
		scroll = new RowScroll(ROWS * ROW_H, ROWS, () -> getContainer().getDeathList().size());
		addVanillaWidget(scroll, 184, LIST_Y);
		scoutScroll = new RowScroll(ROWS * ROW_H, ROWS, () -> getContainer().scoutRows.size());
		addVanillaWidget(scoutScroll, 184, LIST_Y);
		npcScroll = new RowScroll(ROWS * ROW_H, ROWS, this::npcLines);
		addVanillaWidget(npcScroll, 184, LIST_Y);
		for (int r = 0; r < ROWS; r++) {
			int shown = r;
			findButtons[r] = new Tile(FIND_W, 16, Component.translatable("guistrings.npc.th.np.find"), b -> {
				HallFind.Row row = npcRow(shown);
				if (row != null && row.loaded() && !getContainer().findPending(row.id())) {
					getContainer().findNpc(row.id());
				}
			}).greyed(() -> {
				HallFind.Row row = npcRow(shown);
				return row != null && getContainer().findPending(row.id()) ? Component.translatable("guistrings.npc.th.np.s.wait") : null;
			}).strip(() -> {
				HallFind.Row row = npcRow(shown);
				StripText result = npcResultStrip();
				return result != null ? result : row == null ? null : StripText.of(npcStripWho(row), Component.translatable("guistrings.npc.th.np.s.idle2"));
			});
			addVanillaWidget(findButtons[r], FIND_X, LIST_Y + ROW_H * r + 1);
		}
		applyTab();
	}

	private boolean confirming() {
		return net.minecraft.Util.getMillis() < confirmUntil;
	}

	private void select(int index) {
		if (tab != index) {
			tab = index;
			confirmUntil = 0;
			if (tab == SCOUT) {
				getContainer().requestScout();
			}
			if (tab == RECRUIT) {
				askQuote();
			}
			if (tab == NPCS) {
				getContainer().requestNpcList();
			}
			applyTab();
		}
	}

	/* the tab tiles for the current count (the fifth comes once the server's capital data names a unit) */
	private void placeTabs() {
		for (Tile t : tabs) {
			removeVanillaWidget(t);
		}
		int[] order = order();
		for (int p = 0; p < order.length; p++) {
			tabs[order[p]].setWidth(WorksiteTabs.tabWidth(tabCount));
			addVanillaWidget(tabs[order[p]], WorksiteTabs.tabX(p, tabCount), 4);
		}
	}

	private ItemStack recruitIcon() {
		String u = unit();
		return u.isEmpty() ? new ItemStack(Items.GOLD_INGOT) : ItemNpcSpawner.getStackForNpcType("combat", NpcRecruits.baseClass(u));
	}

	/* the Deaths, structures and Capital tabs hide the hall's and the player's slots; the Recruit tab only the hall's;
	 * the Hall tab shows them again */
	private void applyTab() {
		getContainer().setRecruitTab(tab == RECRUIT);
		if (tab != HALL && tab != RECRUIT) {
			getContainer().removeSlots();
		} else {
			getContainer().addSlots();
		}
		//the old field draws whatever its visible flag says: it leaves the screen on the other tabs instead
		if (tab != HALL) {
			if (name.selected()) {
				onWidgetDeselected(name);
			}
			removeGuiElement(name);
		} else if (!getElementsForChecks().contains(name)) {
			addGuiElement(name);
		}
	}

	private void askQuote() {
		if (!getContainer().recruitForChecks) {
			getContainer().requestRecruitQuote();
		}
		nextQuoteAt = net.minecraft.Util.getMillis() + QUOTE_MS;
	}

	@Override
	public void setupElements() {
		//the server's capital data arrived (or changed): the fifth tab comes or goes
		if (tabs != null && wantedTabCount() != tabCount) {
			tabCount = wantedTabCount();
			if (positionOf(tab) < 0) {
				tab = HALL;
				applyTab();
			}
			placeTabs();
		}
		if (!name.selected()) {
			name.setText(shownName());
		}
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTicks) {
		range.visible = range.active = tab == HALL && !capital(); //a capital's area is its town
		claim.visible = claim.active = tab == CAPITAL;
		recruitButton.visible = recruitButton.active = tab == RECRUIT;
		if (tab == RECRUIT && net.minecraft.Util.getMillis() >= nextQuoteAt) {
			askQuote();
		}
		range.setRange(1, maxRange());
		if (!rangeChanged) {
			rangeValue = getContainer().tileEntity.getRange();
		}
		range.setValue(rangeValue);
		range.setLimitReasons(null, rangeLimitReason());
		clear.visible = clear.active = tab == DEATHS;
		borders.visible = borders.active = tab == HALL;
		scroll.visible = tab == DEATHS;
		scoutScroll.visible = tab == SCOUT;
		npcScroll.visible = tab == NPCS;
		for (int r = 0; r < ROWS; r++) {
			HallFind.Row shownRow = npcRow(r);
			findButtons[r].visible = findButtons[r].active = tab == NPCS && shownRow != null && shownRow.loaded(); //no Find for one not loaded
		}
		super.render(graphics, mouseX, mouseY, partialTicks);
		if (tab == RECRUIT) {
			recruitTooltips(graphics, mouseX, mouseY);
		}
	}

	@Override
	public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
		if (keyCode == GLFW.GLFW_KEY_TAB && Screen.hasControlDown() && !name.selected()) {
			select(order()[Math.floorMod(positionOf(tab) + (Screen.hasShiftDown() ? -1 : 1), tabCount)]);
			return true;
		}
		return super.keyPressed(keyCode, scanCode, modifiers);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		int y = (int) mouseY - topPos;
		RowScroll wheel = tab == DEATHS ? scroll : tab == SCOUT ? scoutScroll : tab == NPCS ? npcScroll : null;
		if (wheel != null && y >= LIST_Y && y < LIST_Y + ROWS * ROW_H && wheel.wheel(scrollY)) {
			return true;
		}
		return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
	}

	private void paint(GuiGraphics graphics, int left, int top, int mouseX, int mouseY) {
		//six tabs leave the title too little room: no title then (four and five tabs keep it)
		WorksiteTabs.paintHeader(graphics, left, top, tabCount >= 6 ? Component.empty() : getTitle(), tabs[tab], tabCount);
		if (tab == CAPITAL) {
			CapitalTabPainter.paint(graphics, left, top, getContainer().capital);
			return;
		}
		if (tab == RECRUIT) {
			paintRecruit(graphics, left, top);
			return;
		}
		if (tab == SCOUT) {
			paintScout(graphics, left, top, mouseX, mouseY);
			return;
		}
		if (tab == NPCS) {
			paintNpcs(graphics, left, top, mouseX, mouseY);
			return;
		}
		if (tab == HALL) {
			int sec = Theme.Colour.KIT_SEC.get();
			graphics.drawString(font, Component.translatable("guistrings.npc.th.name"), left + 8, top + 32, sec, false);
			Kit.well(graphics, left + 43, top + 27, 98, 16);
			if (!capital()) {
				graphics.drawString(font, Component.translatable("guistrings.npc.th.range"), left + 8, top + 50, sec, false);
				Kit.text(graphics, Component.translatable("guistrings.npc.th.blocks_of", maxRange()), left + 104, top + 50, 80, sec, false);
			}
			ContainerTownHall c = getContainer();
			if (c.popCap >= 0) {
				//the owner's NPCs against the population cap, right-aligned on the Food stock row; the rule stops 6 px before it
				Component pop = Component.translatable("guistrings.npc.th.pop", c.popCount, c.popCap);
				int pw = font.width(pop);
				Kit.heading(graphics, Component.translatable("guistrings.npc.th.food"), left + 8, top + 66, 176 - pw - 6);
				graphics.drawString(font, pop, left + 184 - pw, top + 66, c.popCount >= c.popCap ? Theme.Colour.KIT_REFUSE.get() : Theme.Colour.KIT_BODY.get(), false);
			} else {
				Kit.heading(graphics, Component.translatable("guistrings.npc.th.food"), left + 8, top + 66, 176);
			}
			Kit.rule(graphics, left + 4, top + 134, 184);
			return;
		}
		List<NpcDeathEntry> list = newestFirst();
		if (list.isEmpty()) {
			graphics.drawString(font, Component.translatable("guistrings.npc.death_list_empty"), left + 8, top + 52, Theme.Colour.KIT_BODY.get(), false);
			return;
		}
		int hovered = rowAt(mouseX - left, mouseY - top);
		for (int r = 0; r < ROWS && scroll.first() + r < list.size(); r++) {
			NpcDeathEntry entry = list.get(scroll.first() + r);
			int y = top + LIST_Y + ROW_H * r;
			if (r == hovered) {
				graphics.fill(left + 4, y, left + 182, y + ROW_H, Theme.Colour.KIT_ROW_HOVER.get());
			}
			Kit.icon(graphics, icon(entry), left + 8, y + 4, false);
			Component status = status(entry);
			int statusW = font.width(status);
			int statusColour = entry.resurrected ? 0xFF50B050 : Theme.Colour.KIT_SEC.get();
			graphics.drawString(font, status, left + 182 - statusW, y + 3, statusColour, false);
			Component who = who(entry);
			int room = 182 - 4 - statusW - 28;
			boolean cut = Kit.text(graphics, who, left + 28, y + 3, room, Theme.Colour.KIT_BODY.get(), false);
			if (!cut) {
				Kit.text(graphics, job(entry), left + 28 + font.width(who) + 4, y + 3, room - font.width(who) - 4, Theme.Colour.KIT_SEC.get(), false);
			}
			Kit.text(graphics, line2(entry, 154), left + 28, y + 13, 154, Theme.Colour.KIT_SEC.get(), false);
		}
	}

	/* ---------------------------------------------------------------- the Recruit tab (positions from the panel's top left) */

	private static final int RECRUIT_BUTTON_X = RecruitLines.RECRUIT_BUTTON_X, RECRUIT_BUTTON_Y = 118, RECRUIT_BUTTON_W = RecruitLines.RECRUIT_BUTTON_W;
	private static final int RECRUIT_ICONS_Y = 64, RECRUIT_ICON_STEP = 20, RECRUIT_ICONS_MAX = 6;
	private static final int RECRUIT_PAY_Y = 86, RECRUIT_AT_Y = 106;

	private void paintRecruit(GuiGraphics graphics, int left, int top) {
		CompoundTag q = getContainer().recruitQuote;
		String u = q.getString("unit").isEmpty() ? unit() : q.getString("unit");
		if (u.isEmpty()) {
			return; //nothing received yet
		}
		int x = left + 8;
		int head = Theme.Colour.KIT_HEAD.get(), sec = Theme.Colour.KIT_SEC.get(), body = Theme.Colour.KIT_BODY.get();
		Kit.text(graphics, RecruitLines.heading(u), x, top + 28, 176, head, false);
		Kit.text(graphics, RecruitLines.profile(u), x, top + 40, 176, sec, false);
		Kit.text(graphics, Component.translatable("guistrings.recruit.cost"), x, top + 54, 176, sec, false);
		boolean side = RecruitLines.sideData(q);
		if (side && q.getBoolean("free")) {
			Kit.text(graphics, Component.translatable("guistrings.recruit.free"), x, top + RECRUIT_ICONS_Y + 4, 176, body, false);
		} else {
			ListTag items = RecruitLines.items(q);
			for (int i = 0; i < items.size() && i < RECRUIT_ICONS_MAX; i++) {
				CompoundTag t = items.getCompound(i);
				ItemStack stack = RecruitLines.shown(t);
				int ix = x + i * RECRUIT_ICON_STEP, iy = top + RECRUIT_ICONS_Y;
				if (!stack.isEmpty()) {
					graphics.renderItem(stack, ix, iy);
				}
				//the vanilla count, red when the player (inventory + warehouse) is short of it; white without have-counts
				String count = (RecruitLines.shortOf(t) > 0 ? "\u00a7c" : "") + t.getInt("count");
				graphics.renderItemDecorations(font, stack.isEmpty() ? new ItemStack(Items.BARRIER) : stack, ix, iy, count);
			}
		}
		if (side && q.getBoolean("free")) {
			//creative pays nothing: no payment lines
		} else if (!side) {
			if (RecruitLines.refusal(q) == RecruitRefusal.SIDE) {
				Kit.text(graphics, Component.translatable("guistrings.recruit.side_info"), x, top + RECRUIT_PAY_Y, 176, sec, false);
			}
		} else if (!"inventory_then_warehouse".equals(q.getString("payFrom"))) {
			Kit.text(graphics, Component.translatable("guistrings.recruit.pay.inventory"), x, top + RECRUIT_PAY_Y, 176, sec, false);
		} else if (q.contains("warehouse")) {
			int[] p = q.getIntArray("warehouse");
			Kit.text(graphics, Component.translatable("guistrings.recruit.pay.then"), x, top + RECRUIT_PAY_Y, 176, sec, false);
			Kit.text(graphics, Component.translatable("guistrings.recruit.pay.of", q.getString("warehouseOwner")), x, top + RECRUIT_PAY_Y + 10, 176, sec, false);
			if (p.length == 3) {
				Kit.text(graphics, Component.translatable("guistrings.recruit.pay.at", p[0], p[1], p[2]), x, top + RECRUIT_AT_Y, 176, sec, false);
			}
		} else {
			Kit.text(graphics, Component.translatable("guistrings.recruit.pay.inventory"), x, top + RECRUIT_PAY_Y, 176, sec, false);
			Kit.text(graphics, Component.translatable("guistrings.recruit.pay.none"), x, top + RECRUIT_PAY_Y + 10, 176, sec, false);
		}
		if (side) {
			boolean full = q.getInt("pop") >= q.getInt("cap") && !q.getBoolean("free");
			Kit.text(graphics, Component.translatable("guistrings.recruit.pop", q.getInt("pop"), q.getInt("cap")), x, top + RECRUIT_BUTTON_Y + 4, RecruitLines.POP_ROOM,
					full ? Theme.Colour.KIT_REFUSE.get() : body, false);
		}
		Kit.rule(graphics, left + 4, top + 134, 184);
	}

	/* hover: an icon shows its item's tooltip; the warehouse's coordinates say its storage may reach outside the town */
	private void recruitTooltips(GuiGraphics graphics, int mouseX, int mouseY) {
		CompoundTag q = getContainer().recruitQuote;
		int x = mouseX - leftPos, y = mouseY - topPos;
		if (RecruitLines.sideData(q) && "inventory_then_warehouse".equals(q.getString("payFrom")) && q.contains("warehouse")
				&& x >= 8 && x < 184 && y >= RECRUIT_AT_Y - 1 && y < RECRUIT_AT_Y + 10) {
			graphics.renderTooltip(font, Component.translatable("guistrings.recruit.pay.outside"), mouseX, mouseY);
			return;
		}
		if (RecruitLines.sideData(q) && q.getBoolean("free")) {
			return;
		}
		ListTag items = RecruitLines.items(q);
		if (y >= RECRUIT_ICONS_Y && y < RECRUIT_ICONS_Y + 16 && x >= 8) {
			int i = (x - 8) / RECRUIT_ICON_STEP;
			if ((x - 8) % RECRUIT_ICON_STEP < 16 && i < items.size() && i < RECRUIT_ICONS_MAX) {
				ItemStack stack = RecruitLines.shown(items.getCompound(i));
				if (!stack.isEmpty()) {
					graphics.renderTooltip(font, stack, mouseX, mouseY);
				}
			}
		}
	}

	/* the status line: a click's result for a while, else the quote's line (RecruitLines.statusLine) */
	private Component recruitStripLine() {
		ContainerTownHall c = getContainer();
		return RecruitLines.statusLine(c.recruitQuote, c.recruitResult, net.minecraft.Util.getMillis() < c.recruitResultUntil);
	}

	/* the strip on this tab, idle or over its button or tab: the status line */
	private StripText recruitStrip() {
		return StripText.of(recruitStripLine(), null);
	}

	/* ---------------------------------------------------------------- the NPCs tab */

	/* list lines: the rows, plus the "+N not shown" line when the server cut the list */
	private int npcLines() {
		ContainerTownHall c = getContainer();
		return c.npcRows.size() + (c.npcCut > 0 ? 1 : 0);
	}

	/* the row shown on screen line r, or null (past the end, or the "+N not shown" line) */
	@Nullable
	private HallFind.Row npcRow(int r) {
		List<HallFind.Row> rows = getContainer().npcRows;
		int i = npcScroll == null ? r : npcScroll.first() + r;
		return i >= 0 && i < rows.size() ? rows.get(i) : null;
	}

	private static Component npcJob(HallFind.Row row) {
		return Component.translatable("entity.ancientwarfarenpc." + row.fullType() + ".name");
	}

	/* the NPC's name and job, or its job when it has no name */
	private static Component npcWho(HallFind.Row row) {
		return row.name().isEmpty() ? npcJob(row) : Component.literal(row.name() + " ").append(npcJob(row));
	}

	/* name and job for the strip, cut to its room */
	private static Component npcStripWho(HallFind.Row row) {
		return Component.literal(Kit.cut(npcWho(row), W - 6));
	}

	/* "1250 m north-west" from the hall, or "at the hall"; for one not loaded "last seen 1250 m north-west" (0 m at the hall) */
	private Component npcLine2(HallFind.Row row) {
		net.minecraft.core.BlockPos hall = getContainer().tileEntity.getBlockPos();
		int d = HallFind.distance(hall, row.x(), row.z());
		Component dir = Component.translatable("guistrings.npc.th.dir." + HallFind.direction(hall, row.x(), row.z()));
		if (!row.loaded()) {
			return Component.translatable("guistrings.npc.th.np.last", Math.max(0, d), dir);
		}
		return d < 0 ? Component.translatable("guistrings.npc.th.np.here") : Component.translatable("guistrings.npc.th.np.row2", d, dir);
	}

	/* a Find's answer while it is shown (RECRUIT_RESULT_MS), else null; it wins over the hovered row and Find button */
	@Nullable
	private StripText npcResultStrip() {
		ContainerTownHall c = getContainer();
		if (!c.findResult.isEmpty() && net.minecraft.Util.getMillis() < c.findResultUntil) {
			return StripText.of(Component.translatable("guistrings.npc.th.np.s." + c.findResult), null);
		}
		return null;
	}

	/* the strip on this tab: a Find's result for a while, else what the tab does */
	private StripText npcsStrip() {
		StripText result = npcResultStrip();
		if (result != null) {
			return result;
		}
		return StripText.of(Component.translatable("guistrings.npc.th.tab.s.npcs"), Component.translatable("guistrings.npc.th.np.s.idle2"));
	}

	private void paintNpcs(GuiGraphics graphics, int left, int top, int mouseX, int mouseY) {
		ContainerTownHall c = getContainer();
		if (!c.npcListed) {
			return; //not received yet
		}
		int sec = Theme.Colour.KIT_SEC.get(), body = Theme.Colour.KIT_BODY.get();
		if (c.npcRows.isEmpty() && c.npcCut <= 0) {
			Kit.text(graphics, Component.translatable("guistrings.npc.th.np.empty"), left + 8, top + 52, 174, body, false);
			return;
		}
		int hovered = rowAt(mouseX - left, mouseY - top);
		for (int r = 0; r < ROWS && npcScroll.first() + r < npcLines(); r++) {
			int y = top + LIST_Y + ROW_H * r;
			HallFind.Row row = npcRow(r);
			if (row == null) {
				Kit.text(graphics, Component.translatable("guistrings.npc.th.np.cut", c.npcCut), left + 8, y + 8, 174, sec, false);
				continue;
			}
			if (r == hovered) {
				graphics.fill(left + 4, y, left + 182, y + ROW_H, Theme.Colour.KIT_ROW_HOVER.get());
			}
			Kit.icon(graphics, ItemNpcSpawner.getStackForNpcType(row.type(), row.sub(), row.fac()), left + 8, y + 4, false);
			//line 1: name then job, up to the Find button; line 2 under it (left of the button's lower edge). A row not loaded has
			//no button: both lines run to the hover fill's edge
			int room = row.loaded() ? FIND_X - 4 - 28 : 182 - 28;
			if (row.name().isEmpty()) {
				Kit.text(graphics, npcJob(row), left + 28, y + 3, room, body, false);
			} else {
				Component name = Component.literal(row.name());
				boolean cut = Kit.text(graphics, name, left + 28, y + 3, room, body, false);
				if (!cut) {
					Kit.text(graphics, npcJob(row), left + 28 + font.width(name) + 4, y + 3, room - font.width(name) - 4, sec, false);
				}
			}
			Kit.text(graphics, npcLine2(row), left + 28, y + 13, row.loaded() ? FIND_X - 2 - 28 : 182 - 28, sec, false);
		}
	}

	/* the structures tab: header with the radius, then the server's rows (name; direction, distance, worth) */
	private void paintScout(GuiGraphics graphics, int left, int top, int mouseX, int mouseY) {
		ContainerTownHall c = getContainer();
		if (c.scoutRadius < 0) {
			return; //not received yet
		}
		int sec = Theme.Colour.KIT_SEC.get();
		List<ScoutReport.Row> list = c.scoutRows;
		if (list.isEmpty()) {
			int y = top + 52;
			for (String k : ScoutReport.emptyKeys(c.scoutOff)) {
				graphics.drawString(font, Component.translatable(k, c.scoutRadius), left + 8, y, Theme.Colour.KIT_BODY.get(), false);
				y += 10;
			}
			return;
		}
		Kit.text(graphics, Component.translatable("guistrings.npc.th.sc.head", c.scoutRadius), left + 8, top + 32, 176, sec, false);
		int hovered = rowAt(mouseX - left, mouseY - top);
		ItemStack icon = new ItemStack(Items.FILLED_MAP);
		for (int r = 0; r < ROWS && scoutScroll.first() + r < list.size(); r++) {
			ScoutReport.Row row = list.get(scoutScroll.first() + r);
			int y = top + LIST_Y + ROW_H * r;
			if (r == hovered) {
				graphics.fill(left + 4, y, left + 182, y + ROW_H, Theme.Colour.KIT_ROW_HOVER.get());
			}
			Kit.icon(graphics, icon, left + 8, y + 4, false);
			Kit.text(graphics, Component.literal(row.name()), left + 28, y + 3, 154, Theme.Colour.KIT_BODY.get(), false);
			Kit.text(graphics, scoutLine2(row), left + 28, y + 13, 154, sec, false);
		}
	}

	private static Component scoutLine2(ScoutReport.Row row) {
		return Component.translatable("guistrings.npc.th.sc.row2", Component.translatable("guistrings.npc.th.sc.dir." + row.dir()), row.dist(), row.worth());
	}

	private static ItemStack icon(NpcDeathEntry entry) {
		if (entry.stackToSpawn != null && !entry.stackToSpawn.isEmpty()) {
			return entry.stackToSpawn;
		}
		String[] type = entry.npcType.split("\\.", 2);
		return ItemNpcSpawner.getStackForNpcType(type[0], type.length > 1 ? type[1] : "");
	}

	/* the NPC's name, or its job when it had none */
	private static Component who(NpcDeathEntry entry) {
		return entry.npcName == null || entry.npcName.isEmpty() ? Component.translatable("entity.ancientwarfarenpc." + entry.npcType + ".name") : Component.literal(entry.npcName);
	}

	/* the job title, from the full type key the NPC inventory title uses (not the 1.12 "AncientWarfareNpc" form) */
	private static Component job(NpcDeathEntry entry) {
		boolean named = entry.npcName != null && !entry.npcName.isEmpty();
		return named ? Component.translatable("entity.ancientwarfarenpc." + entry.npcType + ".name") : Component.empty();
	}

	private static Component status(NpcDeathEntry entry) {
		return Component.translatable(entry.resurrected ? "guistrings.npc.th.dl.raised" : entry.beingResurrected ? "guistrings.npc.th.dl.raising" : "guistrings.npc.th.dl.dead");
	}

	/* the server stores the damage type's message id ("mob", "arrow", "explosion.player" ...): its words,
	 * or for an id we have no words for (other mods) the id with a capital first letter */
	private static String cause(NpcDeathEntry entry) {
		String id = entry.deathCause == null || entry.deathCause.isEmpty() ? "?" : entry.deathCause;
		String key = "guistrings.npc.th.cause." + id;
		if (net.minecraft.client.resources.language.I18n.exists(key)) {
			return net.minecraft.client.resources.language.I18n.get(key);
		}
		return id.substring(0, 1).toUpperCase(Locale.ROOT) + id.substring(1);
	}

	private static String at(NpcDeathEntry entry) {
		return entry.pos != null && entry.pos.length == 3 ? entry.pos[0] + " " + entry.pos[1] + " " + entry.pos[2] : "";
	}

	/* cause · position, the cause cut first */
	private Component line2(NpcDeathEntry entry, int room) {
		String at = at(entry);
		int causeRoom = room - font.width(Component.translatable("guistrings.npc.th.dl.row2", "", at));
		String cause = Kit.cut(Component.literal(cause(entry)), Math.max(8, causeRoom));
		return Component.translatable("guistrings.npc.th.dl.row2", cause, at);
	}

	private int rowAt(int x, int y) {
		if (tab == HALL || tab == CAPITAL || tab == RECRUIT || x < 4 || x >= 182 || y < LIST_Y) {
			return -1;
		}
		int row = (y - LIST_Y) / ROW_H;
		if (tab == SCOUT) {
			return row < ROWS && scoutScroll.first() + row < getContainer().scoutRows.size() ? row : -1;
		}
		if (tab == NPCS) {
			return row < ROWS && npcRow(row) != null ? row : -1;
		}
		return row < ROWS && scroll.first() + row < getContainer().getDeathList().size() ? row : -1;
	}

	@Nullable
	@Override
	protected StripText elementStrip(int mouseX, int mouseY) {
		int x = mouseX - leftPos;
		int y = mouseY - topPos;
		int row = rowAt(x, y);
		if (row >= 0 && tab == NPCS) {
			StripText result = npcResultStrip();
			if (result != null) {
				return result; //a Find's answer wins over the hovered row for its 4 s
			}
			HallFind.Row entry = npcRow(row);
			return StripText.of(npcStripWho(entry), npcLine2(entry));
		}
		if (row >= 0 && tab == SCOUT) {
			ScoutReport.Row entry = getContainer().scoutRows.get(scoutScroll.first() + row);
			return StripText.of(Component.literal(entry.name()), scoutLine2(entry));
		}
		if (row >= 0) {
			NpcDeathEntry entry = newestFirst().get(scroll.first() + row);
			Component name = entry.npcName == null || entry.npcName.isEmpty() ? Component.translatable("entity.ancientwarfarenpc." + entry.npcType + ".name") : Component.literal(entry.npcName);
			return StripText.of(Component.translatable("guistrings.npc.th.dl.s.row", name, cause(entry)),
					Component.translatable(scroll.scrolls() ? "guistrings.npc.ord.scroll" : entry.resurrected ? "guistrings.npc.th.dl.s.raised2" : "guistrings.npc.th.dl.s.dead2"));
		}
		if (tab == HALL && x >= 43 && x < 141 && y >= 27 && y < 43) {
			return StripText.of(Component.translatable("guistrings.npc.th.s.name"), null);
		}
		return null;
	}

	@Nullable
	@Override
	protected StripText slotStrip(Slot slot) {
		int index = getContainer().slots.indexOf(slot);
		if (tab != HALL || index < 0 || index >= getContainer().tileEntity.getInventory().getSlots()) {
			return null; //not on the Hall tab: the hovered slot can still be a hall slot from before the switch
		}
		return StripText.of("guistrings.npc.th.s.food", "guistrings.npc.th.s.food2");
	}

	/* for the showcase */
	public void deathsForChecks() {
		select(DEATHS);
	}

	/* for the showcase: the Capital tab with these data */
	public void capitalForChecks(net.shadowmage.ancientwarfare.npc.gamedata.CapitalTag data) {
		getContainer().capital = data;
		getContainer().capitalForChecks = true;
		tab = CAPITAL;
		applyTab();
	}

	/* for the showcase: the Recruit tab with this capital data and quote (no request to the server, so its answer can't replace it) */
	public void recruitForChecks(net.shadowmage.ancientwarfare.npc.gamedata.CapitalTag data, CompoundTag quote, String result) {
		getContainer().capital = data;
		getContainer().capitalForChecks = true;
		getContainer().recruitForChecks = true;
		getContainer().recruitQuote = quote;
		getContainer().recruitResult = result;
		getContainer().recruitResultUntil = result.isEmpty() ? 0 : Long.MAX_VALUE;
		tabCount = wantedTabCount();
		placeTabs();
		tab = RECRUIT;
		applyTab();
	}

	/* for the showcase: the NPCs tab with these rows (no request to the server, so its answer can't replace them) */
	public void npcsForChecks(List<HallFind.Row> rows, int cut, String result) {
		getContainer().npcsForChecks = true;
		getContainer().npcRows = new ArrayList<>(rows);
		getContainer().npcCut = cut;
		getContainer().npcListed = true;
		getContainer().findResult = result;
		getContainer().findResultUntil = result.isEmpty() ? 0 : Long.MAX_VALUE;
		tab = NPCS;
		applyTab();
	}

	/* for the showcase: the strip's text with no hover, over the first row, and over the first row's Find button */
	public List<String> npcStripsForChecks() {
		List<String> out = new ArrayList<>();
		StripText idle = npcsStrip();
		StripText row = elementStrip(leftPos + 60, topPos + LIST_Y + 8);
		StripText button = findButtons[0].stripText(leftPos + FIND_X + 2, topPos + LIST_Y + 3);
		for (StripText t : new StripText[] {idle, row, button}) {
			out.add(t == null || t.line1() == null ? "" : t.line1().getString());
		}
		return out;
	}

	/* for the showcase: the structures tab with these rows (no request to the server, so its answer can't replace them) */
	public void scoutForChecks(List<ScoutReport.Row> rows, int radius, boolean off) {
		getContainer().scoutRows = new ArrayList<>(rows);
		getContainer().scoutRadius = radius;
		getContainer().scoutOff = off;
		tab = SCOUT;
		applyTab();
	}

	@Override
	protected boolean onGuiCloseRequested() {
		if (rangeChanged && getContainer().tileEntity.getRange() != rangeValue) {
			getContainer().setRange(rangeValue);
		}
		if (!shownName().equals(name.getText())) {
			getContainer().setName(name.getText());
		}
		getContainer().addSlots();
		return super.onGuiCloseRequested();
	}
}
