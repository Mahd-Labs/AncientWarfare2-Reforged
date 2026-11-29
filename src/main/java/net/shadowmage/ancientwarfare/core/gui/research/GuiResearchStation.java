package net.shadowmage.ancientwarfare.core.gui.research;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.shadowmage.ancientwarfare.core.container.ContainerBase;
import net.shadowmage.ancientwarfare.core.container.ContainerResearchStation;
import net.shadowmage.ancientwarfare.core.gui.GuiContainerBase;
import net.shadowmage.ancientwarfare.core.gui.GuiResearchBook;
import net.shadowmage.ancientwarfare.core.gui.kit.Kit;
import net.shadowmage.ancientwarfare.core.gui.kit.Painter;
import net.shadowmage.ancientwarfare.core.gui.kit.RowScroll;
import net.shadowmage.ancientwarfare.core.gui.kit.StatusStrip;
import net.shadowmage.ancientwarfare.core.gui.kit.StripText;
import net.shadowmage.ancientwarfare.core.gui.kit.Tile;
import net.shadowmage.ancientwarfare.core.gui.theme.Theme;
import net.shadowmage.ancientwarfare.core.init.AWCoreItems;
import net.shadowmage.ancientwarfare.core.network.NetworkHandler;
import net.shadowmage.ancientwarfare.core.network.PacketResearchUpdate;
import net.shadowmage.ancientwarfare.core.registry.ResearchRegistry;
import net.shadowmage.ancientwarfare.core.research.ResearchGoal;
import net.shadowmage.ancientwarfare.core.research.ResearchTracker;
import org.lwjgl.glfw.GLFW;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/*
 * The research station, relaid lightly in the dark set (research has no use in this
 * beta, so no polish): 256 x 240, Station and Queue (n) tabs in one screen and one container (the 400-wide selection
 * screen goes; the Queue tab hides the slots as the town hall's Deaths tab does).
 * - Station: researcher and book, goal with a progress bar, Resources 3 x 3 beside Needed 3 x 3 (display), Next chest
 *   on/off with its direction and side, the player's inventory, the strip.
 * - Queue: "Queued" (the current goal first, SEL) and "Can learn", rows of 16 with ✘ / +, each list with the kit scroll bar.
 * The book's own screen opens from the book tile right of the title, as the old Open button did.
 */
public class GuiResearchStation extends GuiContainerBase<ContainerResearchStation> {
	private static final int W = 256;
	private static final int H = 240;
	private static final int Q_Y = 40;
	private static final int Q_ROWS = 3;
	private static final int L_Y = 112;
	private static final int L_ROWS = 5;
	private static final int ROW_H = 16;

	private boolean queueTab = false;
	private Tile[] tabs;
	private final List<AbstractWidget> stationWidgets = new ArrayList<>();
	private final List<AbstractWidget> queueWidgets = new ArrayList<>();
	private RowScroll queuedScroll;
	private RowScroll learnScroll;
	private final Tile[] queuedRemove = new Tile[Q_ROWS];
	private final Tile[] learnAdd = new Tile[L_ROWS];
	private Tile info;

	public GuiResearchStation(ContainerBase container) {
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

	@Nullable
	private static ResearchGoal goal(String name) {
		return name == null || name.isEmpty() ? null : ResearchRegistry.getResearch(name);
	}

	private static Component goalName(String name) {
		ResearchGoal g = goal(name);
		return g == null ? Component.translatable("guistrings.research.no_research") : Component.translatable(g.getUnlocalizedName());
	}

	/* the current goal first, then the queue */
	private List<String> queued() {
		List<String> list = new ArrayList<>();
		if (!getContainer().currentGoal.isEmpty()) {
			list.add(getContainer().currentGoal);
		}
		list.addAll(getContainer().queuedResearch);
		return list;
	}

	private List<String> learnable() {
		List<String> list = new ArrayList<>();
		if (getContainer().researcherName != null && player != null) {
			list.addAll(ResearchTracker.INSTANCE.getResearchableGoals(player.level(), getContainer().researcherName));
		}
		return list;
	}

	private void send(String goal, boolean add) {
		NetworkHandler.sendToServer(new PacketResearchUpdate(getContainer().researcherName, goal, add, false));
	}

	private <T extends AbstractWidget> T station(T widget, int x, int y) {
		addVanillaWidget(widget, x, y);
		stationWidgets.add(widget);
		return widget;
	}

	private <T extends AbstractWidget> T queue(T widget, int x, int y) {
		addVanillaWidget(widget, x, y);
		queueWidgets.add(widget);
		return widget;
	}

	@Override
	public void initElements() {
		addGuiElement(new Painter(this::paint));
		statusStrip = new StatusStrip(1, 220, W - 2).idle(() -> StripText.of(Component.translatable("guistrings.research.beta_no_use"), null));
		tabs = new Tile[2];
		for (int t = 0; t < 2; t++) {
			boolean q = t == 1;
			tabs[t] = new Tile(24, 20, Component.empty(), b -> select(q))
					.text(() -> q ? Component.translatable("guistrings.research.tab_queue", queued().size()) : Component.translatable("guistrings.research.tab_station"))
					.icon(q ? new ItemStack(Items.WRITABLE_BOOK) : new ItemStack(getContainer().tileEntity.getBlockState().getBlock().asItem())).iconOnly()
					.selected(() -> queueTab == q).strip(() -> StripText.of(q ? Component.translatable("guistrings.research.tab_queue", queued().size())
							: Component.translatable("guistrings.research.tab_station"), queueTab == q ? Component.translatable("guistrings.automation.tab.s.here") : null));
			addVanillaWidget(tabs[t], 4 + 26 * t, 4);
		}
		info = new Tile(16, 16, Component.translatable("guistrings.research.info"), b -> {
			//as before: the book's screen runs on this station's container with its slots hidden
			getContainer().removeSlots();
			Minecraft.getInstance().setScreen(new GuiResearchBook(getContainer(), this));
		}).icon(new ItemStack(AWCoreItems.RESEARCH_BOOK.get())).iconOnly()
				.greyed(() -> getContainer().researcherName == null ? Component.translatable("guistrings.research.no_researcher") : null)
				.strip(() -> StripText.of(Component.translatable("guistrings.research.s.info"), null));
		addVanillaWidget(info, 234, 6);
		station(new Tile(88, 16, Component.empty(), b -> getContainer().toggleUseAdjacentInventory())
				.text(() -> Component.translatable(getContainer().useAdjacentInventory ? "guistrings.research.adjacent_on" : "guistrings.research.adjacent_off"))
				.selected(() -> getContainer().useAdjacentInventory)
				.strip(() -> StripText.of(Component.translatable("guistrings.research.s.adjacent"), null)), 160, 82);
		station(new Tile(48, 16, Component.empty(), b -> {
			for (int i = 0; i < (b == 1 ? 5 : 1); i++) {
				getContainer().onDirPressed();
			}
		}).text(() -> dirName(getContainer().tileEntity.inventoryDirection)).rightClicks()
				.strip(() -> StripText.of(Component.translatable("guistrings.research.s.dir", dirName(getContainer().tileEntity.inventoryDirection)),
						Component.translatable("guistrings.npc.uo.s.side2"))), 160, 102);
		station(new Tile(36, 16, Component.empty(), b -> {
			for (int i = 0; i < (b == 1 ? 5 : 1); i++) {
				getContainer().onSidePressed();
			}
		}).text(() -> dirName(getContainer().tileEntity.inventorySide)).rightClicks()
				.strip(() -> StripText.of(Component.translatable("guistrings.research.s.side", dirName(getContainer().tileEntity.inventorySide)),
						Component.translatable("guistrings.npc.uo.s.side2"))), 212, 102);
		queuedScroll = queue(new RowScroll(Q_ROWS * ROW_H, Q_ROWS, () -> queued().size()), 250, Q_Y);
		learnScroll = queue(new RowScroll(L_ROWS * ROW_H, L_ROWS, () -> learnable().size()), 250, L_Y);
		for (int r = 0; r < Q_ROWS; r++) {
			int row = r;
			queuedRemove[r] = queue(new Tile(16, 16, Component.literal("✘"), b -> {
				String g = queuedAt(row);
				if (g != null) {
					send(g, false);
				}
			}).strip(() -> StripText.of(Component.translatable("guistrings.research.s.remove"), null)), 230, Q_Y + ROW_H * r);
		}
		for (int r = 0; r < L_ROWS; r++) {
			int row = r;
			learnAdd[r] = queue(new Tile(16, 16, Component.literal("+"), b -> {
				String g = learnAt(row);
				if (g != null) {
					send(g, true);
				}
			}).strip(() -> StripText.of(Component.translatable("guistrings.research.s.add"), null)), 230, L_Y + ROW_H * r);
		}
		applyTab();
	}

	private static Component dirName(@Nullable Direction dir) {
		return Component.translatable("guistrings.inventory.direction." + (dir == null ? "down" : dir.getName()));
	}

	@Nullable
	private String queuedAt(int row) {
		List<String> q = queued();
		int i = queuedScroll.first() + row;
		return i < q.size() ? q.get(i) : null;
	}

	@Nullable
	private String learnAt(int row) {
		List<String> l = learnable();
		int i = learnScroll.first() + row;
		return i < l.size() ? l.get(i) : null;
	}

	private void select(boolean queue) {
		if (queueTab != queue) {
			queueTab = queue;
			applyTab();
		}
	}

	private void applyTab() {
		if (queueTab) {
			getContainer().removeSlots();
		} else {
			getContainer().addSlots();
		}
	}

	@Override
	public void setupElements() {
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTicks) {
		for (AbstractWidget widget : stationWidgets) {
			widget.visible = widget.active = !queueTab;
		}
		for (AbstractWidget widget : queueWidgets) {
			widget.visible = widget.active = queueTab;
		}
		if (queueTab) {
			boolean hasCurrent = !getContainer().currentGoal.isEmpty();
			for (int r = 0; r < Q_ROWS; r++) {
				//the current goal is shown, not removed here (as in the old queue list)
				boolean shown = queuedAt(r) != null && !(hasCurrent && queuedScroll.first() + r == 0);
				queuedRemove[r].visible = queuedRemove[r].active = shown;
			}
			for (int r = 0; r < L_ROWS; r++) {
				learnAdd[r].visible = learnAdd[r].active = learnAt(r) != null;
			}
		}
		super.render(graphics, mouseX, mouseY, partialTicks);
	}

	private void paint(GuiGraphics graphics, int left, int top, int mouseX, int mouseY) {
		Kit.title(graphics, getTitle(), left + 230, top + 10, 170, Theme.Colour.KIT_TITLE.get(), true);
		Kit.tabBase(graphics, left + 4, top + 24, 248, tabs[queueTab ? 1 : 0]);
		int sec = Theme.Colour.KIT_SEC.get();
		int body = Theme.Colour.KIT_BODY.get();
		if (queueTab) {
			Kit.heading(graphics, Component.translatable("guistrings.research.queued"), left + 8, top + 28, 240);
			List<String> q = queued();
			for (int r = 0; r < Q_ROWS && queuedScroll.first() + r < q.size(); r++) {
				int i = queuedScroll.first() + r;
				int y = top + Q_Y + ROW_H * r;
				if (i == 0 && !getContainer().currentGoal.isEmpty()) {
					graphics.fill(left + 4, y, left + 228, y + ROW_H, Theme.Colour.KIT_SEL.get());
				}
				Kit.text(graphics, goalName(q.get(i)), left + 8, y + 4, 218, body, false);
			}
			if (q.isEmpty()) {
				Kit.text(graphics, Component.translatable("guistrings.research.queue_empty"), left + 8, top + Q_Y + 4, 218, Theme.Colour.KIT_HINT.get(), false);
			}
			Kit.heading(graphics, Component.translatable("guistrings.research.can_learn"), left + 8, top + 100, 240);
			List<String> l = learnable();
			if (l.isEmpty()) {
				Kit.text(graphics, Component.translatable("guistrings.research.learn_empty"), left + 8, top + L_Y + 4, 218, Theme.Colour.KIT_HINT.get(), false);
			}
			for (int r = 0; r < L_ROWS && learnScroll.first() + r < l.size(); r++) {
				Kit.text(graphics, goalName(l.get(learnScroll.first() + r)), left + 8, top + L_Y + ROW_H * r + 4, 218, body, false);
			}
			return;
		}
		String researcher = getContainer().researcherName;
		Kit.text(graphics, researcher == null ? Component.translatable("guistrings.research.no_researcher") : Component.translatable("guistrings.research.researcher", researcher),
				left + 8, top + 30, 190, body, false);
		graphics.drawString(font, Component.translatable("guistrings.craft.book"), left + 208, top + 30, Theme.Colour.KIT_HINT.get(), false);
		if (getContainer().getSlot(0).getItem().isEmpty()) {
			Kit.icon(graphics, new ItemStack(AWCoreItems.RESEARCH_BOOK.get()), left + 234, top + 26, true);
		}
		graphics.drawString(font, Component.translatable("guistrings.research.goal"), left + 8, top + 48, sec, false);
		String current = getContainer().currentGoal;
		String shownGoal = current.isEmpty() && !getContainer().queuedResearch.isEmpty() ? getContainer().queuedResearch.get(0) : current;
		Kit.text(graphics, goalName(shownGoal), left + 36, top + 48, 170, body, false);
		float progress = 0;
		ResearchGoal g = goal(current);
		if (g != null) {
			float total = g.getTotalResearchTime();
			progress = total <= 0 ? 1 : Math.min(1, getContainer().progress / total);
		}
		Kit.textRight(graphics, Component.literal(Math.round(progress * 100) + " %"), left + 248, top + 48, sec, false);
		Kit.well(graphics, left + 8, top + 58, 240, 6);
		graphics.fill(left + 9, top + 59, left + 9 + Math.round(238 * progress), top + 63, 0xFF50B050);
		Kit.heading(graphics, Component.translatable("guistrings.research.resources"), left + 8, top + 70, 64);
		Kit.heading(graphics, Component.translatable("guistrings.research.needed_h"), left + 88, top + 70, 64);
		ResearchGoal needed = goal(shownGoal);
		List<ItemStack> stacks = needed == null || !current.isEmpty() ? List.of() : needed.getResourcesForDisplay();
		for (int i = 0; i < 9; i++) {
			int x = left + 87 + 18 * (i % 3);
			int y = top + 81 + 18 * (i / 3);
			Kit.well(graphics, x, y, 18, 18);
			if (i < stacks.size() && !stacks.get(i).isEmpty()) {
				graphics.renderItem(stacks.get(i), x + 1, y + 1);
				graphics.renderItemDecorations(font, stacks.get(i), x + 1, y + 1);
			}
		}
		Kit.rule(graphics, left + 4, top + 140, 248);
	}

	@Nullable
	@Override
	protected StripText elementStrip(int mouseX, int mouseY) {
		int x = mouseX - leftPos;
		int y = mouseY - topPos;
		if (!queueTab || x < 4 || x >= 228) {
			return null;
		}
		String g = null;
		if (y >= Q_Y && y < Q_Y + Q_ROWS * ROW_H) {
			g = queuedAt((y - Q_Y) / ROW_H);
		} else if (y >= L_Y && y < L_Y + L_ROWS * ROW_H) {
			g = learnAt((y - L_Y) / ROW_H);
		}
		ResearchGoal goal = goal(g);
		if (goal == null) {
			return null;
		}
		//the needed items by name (small icons do not fit the kit's strip)
		StringBuilder needs = new StringBuilder();
		for (ItemStack stack : goal.getResourcesForDisplay()) {
			if (!stack.isEmpty()) {
				needs.append(needs.isEmpty() ? "" : ", ").append(stack.getCount()).append(' ').append(stack.getHoverName().getString());
			}
		}
		return StripText.of(Component.translatable("guistrings.research.s.goal", goalName(g), goal.getTotalResearchTime()),
				Component.translatable("guistrings.research.s.needs", needs.toString()));
	}

	@Nullable
	@Override
	protected StripText slotStrip(Slot slot) {
		int index = getContainer().slots.indexOf(slot);
		if (index == 0) {
			return StripText.of(Component.translatable("guistrings.craft.s.book"), null);
		}
		return index >= 1 && index < 10 ? StripText.of(Component.translatable("guistrings.research.s.resources"), null) : null;
	}

	@Override
	public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
		if (keyCode == GLFW.GLFW_KEY_TAB && Screen.hasControlDown()) {
			select(!queueTab);
			return true;
		}
		return super.keyPressed(keyCode, scanCode, modifiers);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		int y = (int) mouseY - topPos;
		if (queueTab && y >= Q_Y && y < Q_Y + Q_ROWS * ROW_H && queuedScroll.wheel(scrollY)) {
			return true;
		}
		if (queueTab && y >= L_Y && y < L_Y + L_ROWS * ROW_H && learnScroll.wheel(scrollY)) {
			return true;
		}
		return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
	}

	/* for the showcase */
	public void queueForChecks() {
		select(true);
	}

	@Override
	protected boolean onGuiCloseRequested() {
		getContainer().addSlots();
		return super.onGuiCloseRequested();
	}
}
