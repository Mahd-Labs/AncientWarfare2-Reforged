package net.shadowmage.ancientwarfare.npc.gui;

import net.minecraft.client.gui.GuiGraphics;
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
 * tabs, player inventory at 138, strip at 216) with two tabs in one screen and one container:
 * - Hall: name, range (stepper up to the server's maximum), "Food stock" with the hall's 27 slots;
 * - Deaths (n): the death list, newest first, rows of 24 with the kit scroll bar, a two-click "Clear list".
 * The Deaths tab hides the slots (ContainerBase.removeSlots) instead of opening another screen. Name and range are sent
 * on close, as before.
 */
public class GuiTownHallInventory extends GuiContainerBase<ContainerTownHall> {
	private static final int W = WorksiteTabs.W;
	private static final int H = WorksiteTabs.H;
	private static final int STRIP_Y = WorksiteTabs.STRIP_Y;
	private static final int LIST_Y = 48;
	private static final int ROW_H = 24;
	private static final int ROWS = 6;
	private static final int TABS = 2;
	private static final long CONFIRM_MS = 3000;

	private boolean deaths = false;
	private Text name;
	private Stepper range;
	private int rangeValue;
	/* the range was stepped in this screen: only then is it sent on close (the shown value follows the tile until then,
	 * so a screen opened before the server's last change arrived can't send that change back) */
	private boolean rangeChanged;
	private Tile[] tabs;
	private Tile clear;
	private long confirmUntil;
	private RowScroll scroll;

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

	private List<NpcDeathEntry> newestFirst() {
		List<NpcDeathEntry> list = new ArrayList<>(getContainer().getDeathList());
		Collections.reverse(list);
		return list;
	}

	private int maxRange() {
		return Math.max(rangeValue, getContainer().maxRange >= 0 ? getContainer().maxRange : rangeValue);
	}

	@Override
	public void initElements() {
		addGuiElement(new Painter(this::paint));
		rangeValue = getContainer().tileEntity.getRange();
		statusStrip = new StatusStrip(1, STRIP_Y, W - 2).idle(() -> deaths
				? StripText.of(Component.translatable("guistrings.npc.th.tab.s.deaths"), null)
				: StripText.of(Component.translatable("guistrings.npc.th.idle"), Component.translatable("guistrings.npc.th.idle2")));
		tabs = new Tile[TABS];
		for (int t = 0; t < TABS; t++) {
			boolean deathTab = t == 1;
			tabs[t] = new Tile(WorksiteTabs.tabWidth(TABS), 20, Component.empty(), b -> select(deathTab))
					.text(() -> deathTab ? Component.translatable("guistrings.npc.th.tab_deaths", getContainer().getDeathList().size())
							: Component.translatable("guistrings.npc.th.tab_hall"))
					.icon(deathTab ? new ItemStack(Items.SKELETON_SKULL) : new ItemStack(getContainer().tileEntity.getBlockState().getBlock().asItem()))
					.iconOnly().selected(() -> deaths == deathTab)
					.strip(() -> StripText.of(Component.translatable(deathTab ? "guistrings.npc.th.tab.s.deaths" : "guistrings.npc.th.tab.s.hall"),
							deaths == deathTab ? Component.translatable("guistrings.automation.tab.s.here") : null));
			addVanillaWidget(tabs[t], WorksiteTabs.tabX(t, TABS), 4);
		}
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
		applyTab();
	}

	private boolean confirming() {
		return net.minecraft.Util.getMillis() < confirmUntil;
	}

	private void select(boolean deathTab) {
		if (deaths != deathTab) {
			deaths = deathTab;
			confirmUntil = 0;
			applyTab();
		}
	}

	/* the Deaths tab hides the hall's and the player's slots; the Hall tab shows them again */
	private void applyTab() {
		if (deaths) {
			getContainer().removeSlots();
		} else {
			getContainer().addSlots();
		}
		//the old field draws whatever its visible flag says: it leaves the screen on the Deaths tab instead
		if (deaths) {
			if (name.selected()) {
				onWidgetDeselected(name);
			}
			removeGuiElement(name);
		} else if (!getElementsForChecks().contains(name)) {
			addGuiElement(name);
		}
	}

	@Override
	public void setupElements() {
		if (!name.selected()) {
			name.setText(shownName());
		}
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTicks) {
		range.visible = range.active = !deaths;
		range.setRange(1, maxRange());
		if (!rangeChanged) {
			rangeValue = getContainer().tileEntity.getRange();
		}
		range.setValue(rangeValue);
		range.setLimitReasons(null, I18n.get("guistrings.npc.th.s.range_max", maxRange()));
		clear.visible = clear.active = deaths;
		scroll.visible = deaths;
		super.render(graphics, mouseX, mouseY, partialTicks);
	}

	@Override
	public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
		if (keyCode == GLFW.GLFW_KEY_TAB && Screen.hasControlDown() && !name.selected()) {
			select(!deaths);
			return true;
		}
		return super.keyPressed(keyCode, scanCode, modifiers);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		int y = (int) mouseY - topPos;
		if (deaths && y >= LIST_Y && y < LIST_Y + ROWS * ROW_H && scroll.wheel(scrollY)) {
			return true;
		}
		return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
	}

	private void paint(GuiGraphics graphics, int left, int top, int mouseX, int mouseY) {
		WorksiteTabs.paintHeader(graphics, left, top, getTitle(), tabs[deaths ? 1 : 0], TABS);
		if (!deaths) {
			int sec = Theme.Colour.KIT_SEC.get();
			graphics.drawString(font, Component.translatable("guistrings.npc.th.name"), left + 8, top + 32, sec, false);
			Kit.well(graphics, left + 43, top + 27, 98, 16);
			graphics.drawString(font, Component.translatable("guistrings.npc.th.range"), left + 8, top + 50, sec, false);
			Kit.text(graphics, Component.translatable("guistrings.npc.th.blocks"), left + 104, top + 50, 80, sec, false);
			Kit.heading(graphics, Component.translatable("guistrings.npc.th.food"), left + 8, top + 66, 176);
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
		if (!deaths || x < 4 || x >= 182 || y < LIST_Y) {
			return -1;
		}
		int row = (y - LIST_Y) / ROW_H;
		return row < ROWS && scroll.first() + row < getContainer().getDeathList().size() ? row : -1;
	}

	@Nullable
	@Override
	protected StripText elementStrip(int mouseX, int mouseY) {
		int x = mouseX - leftPos;
		int y = mouseY - topPos;
		int row = rowAt(x, y);
		if (row >= 0) {
			NpcDeathEntry entry = newestFirst().get(scroll.first() + row);
			Component name = entry.npcName == null || entry.npcName.isEmpty() ? Component.translatable("entity.ancientwarfarenpc." + entry.npcType + ".name") : Component.literal(entry.npcName);
			return StripText.of(Component.translatable("guistrings.npc.th.dl.s.row", name, cause(entry)),
					Component.translatable(scroll.scrolls() ? "guistrings.npc.ord.scroll" : entry.resurrected ? "guistrings.npc.th.dl.s.raised2" : "guistrings.npc.th.dl.s.dead2"));
		}
		if (!deaths && x >= 43 && x < 141 && y >= 27 && y < 43) {
			return StripText.of(Component.translatable("guistrings.npc.th.s.name"), null);
		}
		return null;
	}

	@Nullable
	@Override
	protected StripText slotStrip(Slot slot) {
		int index = getContainer().slots.indexOf(slot);
		if (index < 0 || index >= getContainer().tileEntity.getInventory().getSlots()) {
			return null;
		}
		return StripText.of("guistrings.npc.th.s.food", "guistrings.npc.th.s.food2");
	}

	/* for the showcase */
	public void deathsForChecks() {
		select(true);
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
