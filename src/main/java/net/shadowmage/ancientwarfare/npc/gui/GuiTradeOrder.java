package net.shadowmage.ancientwarfare.npc.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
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
import net.shadowmage.ancientwarfare.core.gui.theme.Theme;
import net.shadowmage.ancientwarfare.core.input.InputHandler;
import net.shadowmage.ancientwarfare.npc.container.ContainerTradeOrder;
import net.shadowmage.ancientwarfare.npc.init.AWNPCItems;
import net.shadowmage.ancientwarfare.npc.trade.POTradeList;
import net.shadowmage.ancientwarfare.npc.trade.POTradeRestockData;
import net.shadowmage.ancientwarfare.npc.trade.POTradeRoute;
import net.shadowmage.ancientwarfare.npc.trade.POTradeTransferEntry;
import net.shadowmage.ancientwarfare.npc.trade.Trade;
import org.lwjgl.glfw.GLFW;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/*
 * The trade order, relaid in the dark set: 256 x 240, three text tabs (client-side switch,
 * Ctrl+Tab cycles) over one body (y 44 to 140), the strip at 140 and the player's inventory below on every tab.
 * - Trades: 2 rows of 16 (number, first pay icon → first get icon, "a for b", ▲ ▼ ✘), "+ Trade" right of the tabs, and the
 *   selected trade's 3 x 3 Pay and 3 x 3 Get ghost slots.
 * - Route: 5 rows of 16 (number, block, name, "Eats here" bread tile, wait stepper in m:ss, ▲ ▼ ✘).
 * - Restock: "Put away" then "Restock from", each a heading, the place and its side, the entries (ghost slot, kind, ✘) and
 *   "+ Item"; lines of 18, 5 shown, the whole tab scrolls.
 * Changes are sent once, on close, as before (no packet change).
 */
public class GuiTradeOrder extends GuiContainerBase<ContainerTradeOrder> {
	private static final int W = 256;
	private static final int H = 240;
	private static final int BODY_Y = 44;
	private static final int ROW_H = 16;
	private static final int STRIP_Y = 140;
	private static final int TRADE_ROWS = 2;
	private static final int ROUTE_ROWS = 5;
	private static final int LINE_H = 18;
	private static final int LINES = 5;
	private static final int TRADES = 0;
	private static final int ROUTE = 1;
	private static final int RESTOCK = 2;
	private static final String[] TAB_KEYS = {"guistrings.npc.to.tab_trades", "guistrings.npc.to.tab_route", "guistrings.npc.to.tab_restock"};
	private static final String[] DEP_KEYS = {"all_of", "quantity", "excess"};
	private static final String[] WD_KEYS = {"all_of", "fill_to"};

	private int mode = TRADES;
	private int picked = 0;
	private final List<List<AbstractWidget>> modeWidgets = new ArrayList<>();
	private RowScroll tradeScroll;
	private final Tile[][] tradeRows = new Tile[TRADE_ROWS][];
	private final GhostSlot[] pays = new GhostSlot[9];
	private final GhostSlot[] gets = new GhostSlot[9];
	private RowScroll routeScroll;
	private final AbstractWidget[][] routeRows = new AbstractWidget[ROUTE_ROWS][];
	private RowScroll lineScroll;
	/* per shown restock line: side tile, ghost slot, kind tile, remove tile, add tile */
	private final AbstractWidget[][] lineWidgets = new AbstractWidget[LINES][];

	public GuiTradeOrder(ContainerBase container) {
		super(container, W, H);
	}

	@Override
	protected Theme.Set themeSet() {
		return Theme.relaid();
	}

	@Override
	public Component getTitle() {
		return new ItemStack(AWNPCItems.TRADE_ORDER.get()).getHoverName();
	}

	private POTradeList trades() {
		return getContainer().orders.getTradeList();
	}

	private POTradeRoute route() {
		return getContainer().orders.getRoute();
	}

	private POTradeRestockData restock() {
		return getContainer().orders.getRestockData();
	}

	@Nullable
	private Trade trade() {
		return picked >= 0 && picked < trades().size() ? trades().get(picked) : null;
	}

	private <T extends AbstractWidget> T add(int forMode, T widget, int x, int y) {
		addVanillaWidget(widget, x, y);
		modeWidgets.get(forMode).add(widget);
		return widget;
	}

	@Override
	public void initElements() {
		addGuiElement(new Painter(this::paint));
		for (int i = 0; i < 3; i++) {
			modeWidgets.add(new ArrayList<>());
		}
		statusStrip = new StatusStrip(1, STRIP_Y, W - 2).idle(() -> StripText.of(Component.translatable("guistrings.npc.to.idle", trades().size(), route().size()),
				Component.translatable("guistrings.npc.wo.idle2")));
		for (int t = 0; t < 3; t++) {
			int tab = t;
			addVanillaWidget(new Tile(60, 16, Component.translatable(TAB_KEYS[t]), b -> mode = tab).selected(() -> mode == tab)
					.strip(() -> StripText.of(Component.translatable("guistrings.npc.to.s.tab" + tab), Component.translatable("guistrings.npc.to.s.tabs2"))), 4 + 62 * t, 24);
		}
		initTrades();
		initRoute();
		initRestock();
	}

	/* ---------------------------------------------------------------- trades */

	private int tradeIndex(int row) {
		return tradeScroll.first() + row;
	}

	private void initTrades() {
		tradeScroll = add(TRADES, new RowScroll(TRADE_ROWS * ROW_H, TRADE_ROWS, () -> trades().size()), 250, BODY_Y);
		add(TRADES, new Tile(56, 16, Component.translatable("guistrings.npc.to.add_trade"), b -> {
			trades().addNewTrade();
			picked = trades().size() - 1;
			tradeScroll.scrollTo(picked);
		}).strip(() -> StripText.of(Component.translatable("guistrings.npc.to.s.add_trade"), null)), 196, 24);
		for (int r = 0; r < TRADE_ROWS; r++) {
			int row = r;
			int y = BODY_Y + ROW_H * r;
			Tile up = add(TRADES, new Tile(16, 16, Component.literal("▲"), b -> {
				int i = tradeIndex(row);
				trades().increment(i);
				follow(i, i - 1);
			}).greyed(() -> tradeIndex(row) == 0 ? Component.translatable("guistrings.npc.wo.s.first", tradeName(tradeIndex(row))) : null)
					.strip(() -> StripText.of(Component.translatable("guistrings.npc.wo.s.up", tradeName(tradeIndex(row))), Component.translatable("guistrings.npc.wo.s.order2"))), 196, y);
			Tile down = add(TRADES, new Tile(16, 16, Component.literal("▼"), b -> {
				int i = tradeIndex(row);
				trades().decrement(i);
				follow(i, i + 1);
			}).greyed(() -> tradeIndex(row) >= trades().size() - 1 ? Component.translatable("guistrings.npc.wo.s.last", tradeName(tradeIndex(row))) : null)
					.strip(() -> StripText.of(Component.translatable("guistrings.npc.wo.s.down", tradeName(tradeIndex(row))), Component.translatable("guistrings.npc.wo.s.order2"))), 214, y);
			Tile remove = add(TRADES, new Tile(16, 16, Component.literal("✘"), b -> {
				int i = tradeIndex(row);
				if (i < trades().size()) {
					trades().remove(i);
					if (picked > i || picked >= trades().size()) {
						picked = Math.max(0, picked - 1);
					}
				}
			}).strip(() -> StripText.of(Component.translatable("guistrings.npc.wo.s.remove", tradeName(tradeIndex(row))), Component.translatable("guistrings.npc.wo.s.order2"))), 232, y);
			tradeRows[r] = new Tile[] {up, down, remove};
		}
		for (int i = 0; i < 9; i++) {
			int slot = i;
			//item origins at x 16 / 92 + 18k, y 87 + 18r: the slot's frame is one pixel out
			pays[i] = add(TRADES, new GhostSlot(() -> trade() == null ? ItemStack.EMPTY : trade().getInputStack(slot), stack -> {
				if (trade() != null) {
					trade().setInputStack(slot, stack);
				}
			}).strip(() -> StripText.of(Component.translatable("guistrings.npc.to.s.pay"), Component.translatable("guistrings.npc.ro.s.filter2"))), 15 + 18 * (i % 3), 86 + 18 * (i / 3));
			gets[i] = add(TRADES, new GhostSlot(() -> trade() == null ? ItemStack.EMPTY : trade().getOutputStack(slot), stack -> {
				if (trade() != null) {
					trade().setOutputStack(slot, stack);
				}
			}).strip(() -> StripText.of(Component.translatable("guistrings.npc.to.s.get"), Component.translatable("guistrings.npc.ro.s.filter2"))), 91 + 18 * (i % 3), 86 + 18 * (i / 3));
		}
	}

	/* a move keeps the selected trade selected */
	private void follow(int from, int to) {
		if (picked == from) {
			picked = Math.max(0, Math.min(trades().size() - 1, to));
		} else if (picked == to) {
			picked = from;
		}
	}

	private Component tradeName(int index) {
		return Component.translatable("guistrings.npc.to.trade", index + 1);
	}

	private static ItemStack first(List<ItemStack> stacks) {
		for (ItemStack stack : stacks) {
			if (!stack.isEmpty()) {
				return stack;
			}
		}
		return ItemStack.EMPTY;
	}

	private static Component amount(ItemStack stack) {
		return stack.isEmpty() ? Component.translatable("guistrings.npc.to.nothing") : Component.literal(stack.getCount() + " ").append(stack.getHoverName());
	}

	/* "3 Emerald for 1 Diamond": the first pay and get items */
	private Component tradeText(int index) {
		Trade trade = trades().get(index);
		return Component.translatable("guistrings.npc.to.for", amount(first(trade.getInput())), amount(first(trade.getOutput())));
	}

	private int tradeRowAt(int x, int y) {
		if (mode != TRADES || x < 4 || x >= 194 || y < BODY_Y) {
			return -1;
		}
		int row = (y - BODY_Y) / ROW_H;
		return row < TRADE_ROWS && tradeIndex(row) < trades().size() ? row : -1;
	}

	private void paintTrades(GuiGraphics graphics, int left, int top, int mouseX, int mouseY) {
		if (trades().size() == 0) {
			graphics.drawString(font, Component.translatable("guistrings.npc.to.empty"), left + 8, top + BODY_Y + 4, Theme.Colour.KIT_BODY.get(), false);
			Kit.text(graphics, Component.translatable("guistrings.npc.to.empty2"), left + 8, top + BODY_Y + 16, 240, Theme.Colour.KIT_HINT.get(), false);
			return;
		}
		int hovered = tradeRowAt(mouseX - left, mouseY - top);
		for (int r = 0; r < TRADE_ROWS && tradeIndex(r) < trades().size(); r++) {
			int i = tradeIndex(r);
			int y = top + BODY_Y + ROW_H * r;
			if (i == picked) {
				graphics.fill(left + 4, y, left + 194, y + ROW_H, Theme.Colour.KIT_SEL.get());
			} else if (r == hovered) {
				graphics.fill(left + 4, y, left + 194, y + ROW_H, Theme.Colour.KIT_ROW_HOVER.get());
			}
			Trade trade = trades().get(i);
			Kit.textRight(graphics, Component.literal(String.valueOf(i + 1)), left + 20, y + 4, Theme.Colour.KIT_SEC.get(), false);
			ItemStack pay = first(trade.getInput());
			ItemStack get = first(trade.getOutput());
			if (!pay.isEmpty()) {
				Kit.icon(graphics, pay, left + 26, y, false);
			}
			graphics.drawString(font, "→", left + 44, y + 4, Theme.Colour.KIT_HINT.get(), false);
			if (!get.isEmpty()) {
				Kit.icon(graphics, get, left + 54, y, false);
			}
			Kit.text(graphics, tradeText(i), left + 74, y + 4, 118, Theme.Colour.KIT_SEC.get(), false);
		}
		graphics.drawString(font, Component.translatable("guistrings.npc.to.pay"), left + 16, top + 78, Theme.Colour.KIT_HINT.get(), false);
		graphics.drawString(font, Component.translatable("guistrings.npc.to.get"), left + 92, top + 78, Theme.Colour.KIT_HINT.get(), false);
		graphics.drawString(font, "→", left + 76, top + 110, Theme.Colour.KIT_SEC.get(), false);
	}

	/* ---------------------------------------------------------------- route */

	private int stop(int row) {
		return routeScroll.first() + row;
	}

	private void initRoute() {
		routeScroll = add(ROUTE, new RowScroll(ROUTE_ROWS * ROW_H, ROUTE_ROWS, () -> route().size()), 250, BODY_Y);
		for (int r = 0; r < ROUTE_ROWS; r++) {
			int row = r;
			int y = BODY_Y + ROW_H * r;
			Tile eats = add(ROUTE, new Tile(16, 16, Component.translatable("guistrings.npc.to.upkeep"), b -> {
				if (stop(row) < route().size()) {
					route().setUpkeep(stop(row), !route().get(stop(row)).shouldUpkeep());
				}
			}).icon(new ItemStack(Items.BREAD)).iconOnly().selected(() -> stop(row) < route().size() && route().get(stop(row)).shouldUpkeep())
					.strip(() -> StripText.of(Component.translatable("guistrings.npc.to.s.upkeep"), null)), 104, y);
			Stepper wait = add(ROUTE, new Stepper(Component.translatable("guistrings.npc.to.wait"), 40, 0, 60 * 60 * 20, 0, ticks -> {
				if (stop(row) < route().size()) {
					route().setPointDelay(stop(row), ticks);
				}
			}).stripMode(16, () -> StripText.of(Component.translatable("guistrings.npc.to.s.wait", GuiWorkOrder.minutesSeconds(stop(row) < route().size() ? route().get(stop(row)).getDelay() : 0)),
					Component.translatable("guistrings.npc.wo.s.time2"))).steps(300, 1200).format(GuiWorkOrder::minutesSeconds), 124, y);
			Tile up = add(ROUTE, new Tile(16, 16, Component.literal("▲"), b -> route().decrementRoutePoint(stop(row)))
					.greyed(() -> stop(row) == 0 ? Component.translatable("guistrings.npc.wo.s.first", stopName(stop(row))) : null)
					.strip(() -> StripText.of(Component.translatable("guistrings.npc.wo.s.up", stopName(stop(row))), Component.translatable("guistrings.npc.wo.s.order2"))), 196, y);
			Tile down = add(ROUTE, new Tile(16, 16, Component.literal("▼"), b -> route().incrementRoutePoint(stop(row)))
					.greyed(() -> stop(row) >= route().size() - 1 ? Component.translatable("guistrings.npc.wo.s.last", stopName(stop(row))) : null)
					.strip(() -> StripText.of(Component.translatable("guistrings.npc.wo.s.down", stopName(stop(row))), Component.translatable("guistrings.npc.wo.s.order2"))), 214, y);
			Tile remove = add(ROUTE, new Tile(16, 16, Component.literal("✘"), b -> route().deleteRoutePoint(stop(row)))
					.strip(() -> StripText.of(Component.translatable("guistrings.npc.wo.s.remove", stopName(stop(row))), Component.translatable("guistrings.npc.wo.s.order2"))), 232, y);
			routeRows[r] = new AbstractWidget[] {eats, wait, up, down, remove};
		}
	}

	@Nullable
	private Level level() {
		return Minecraft.getInstance().level;
	}

	private boolean loaded(@Nullable BlockPos pos) {
		Level level = level();
		return pos != null && level != null && level.isLoaded(pos);
	}

	private Component blockName(@Nullable BlockPos pos) {
		return loaded(pos) ? level().getBlockState(pos).getBlock().getName() : Component.translatable("guistrings.npc.wo.not_loaded");
	}

	private Component stopName(int index) {
		return index < route().size() ? blockName(route().get(index).blockPosition()) : Component.empty();
	}

	private static String at(BlockPos pos) {
		return pos.getX() + " " + pos.getY() + " " + pos.getZ();
	}

	private int routeRowAt(int x, int y) {
		if (mode != ROUTE || x < 4 || x >= 104 || y < BODY_Y) {
			return -1;
		}
		int row = (y - BODY_Y) / ROW_H;
		return row < ROUTE_ROWS && stop(row) < route().size() ? row : -1;
	}

	private void paintRoute(GuiGraphics graphics, int left, int top, int mouseX, int mouseY) {
		if (route().size() == 0) {
			graphics.drawString(font, Component.translatable("guistrings.npc.ord.empty"), left + 8, top + BODY_Y + 4, Theme.Colour.KIT_BODY.get(), false);
			Kit.text(graphics, Component.translatable("guistrings.npc.ord.empty2", InputHandler.ALT_ITEM_USE_1.getTranslatedKeyMessage()), left + 8, top + BODY_Y + 16, 240,
					Theme.Colour.KIT_HINT.get(), false);
			return;
		}
		int hovered = routeRowAt(mouseX - left, mouseY - top);
		for (int r = 0; r < ROUTE_ROWS && stop(r) < route().size(); r++) {
			int i = stop(r);
			int y = top + BODY_Y + ROW_H * r;
			if (r == hovered) {
				graphics.fill(left + 4, y, left + 102, y + ROW_H, Theme.Colour.KIT_ROW_HOVER.get());
			}
			BlockPos pos = route().get(i).blockPosition();
			Kit.textRight(graphics, Component.literal(String.valueOf(i + 1)), left + 20, y + 4, Theme.Colour.KIT_SEC.get(), false);
			boolean shown = loaded(pos);
			ItemStack icon = shown ? new ItemStack(level().getBlockState(pos).getBlock()) : ItemStack.EMPTY;
			Kit.icon(graphics, icon.isEmpty() ? new ItemStack(AWNPCItems.TRADE_ORDER.get()) : icon, left + 28, y, !shown || icon.isEmpty());
			Kit.text(graphics, blockName(pos), left + 46, y + 4, 56, shown ? Theme.Colour.KIT_BODY.get() : Theme.Colour.KIT_HINT.get(), false);
		}
	}

	/* ---------------------------------------------------------------- restock */

	/* one line of the restock tab: a section's heading, its place, one of its entries or its "+ Item" */
	private record Line(int section, int kind, int entry) {}

	private static final int HEADING = 0;
	private static final int PLACE = 1;
	private static final int ENTRY = 2;
	private static final int ADD = 3;

	private List<Line> lines() {
		List<Line> lines = new ArrayList<>();
		for (int section = 0; section < 2; section++) {
			lines.add(new Line(section, HEADING, -1));
			lines.add(new Line(section, PLACE, -1));
			for (int i = 0; i < entries(section).size(); i++) {
				lines.add(new Line(section, ENTRY, i));
			}
			lines.add(new Line(section, ADD, -1));
		}
		return lines;
	}

	@Nullable
	private Line line(int shown) {
		List<Line> lines = lines();
		int i = lineScroll.first() + shown;
		return i < lines.size() ? lines.get(i) : null;
	}

	@Nullable
	private BlockPos place(int section) {
		return section == 0 ? restock().getDepositPoint() : restock().getWithdrawPoint();
	}

	private Direction face(int section) {
		Direction dir = section == 0 ? restock().getDepositSide() : restock().getWithdrawSide();
		return dir == null ? Direction.DOWN : dir;
	}

	private List<? extends POTradeTransferEntry> entries(int section) {
		return section == 0 ? restock().getDepositList() : restock().getWithdrawList();
	}

	@Nullable
	private POTradeTransferEntry entryAt(int shown) {
		Line line = line(shown);
		return line == null || line.kind() != ENTRY ? null : entries(line.section()).get(line.entry());
	}

	private Component faceName(int section) {
		return Component.translatable("guistrings.inventory.direction." + face(section).getName());
	}

	private static String kindKey(int section, POTradeTransferEntry entry) {
		int ordinal = entry.getType().ordinal();
		return section == 0 ? "dep." + DEP_KEYS[ordinal] : "wd." + WD_KEYS[ordinal];
	}

	private void initRestock() {
		lineScroll = add(RESTOCK, new RowScroll(LINES * LINE_H, LINES, () -> lines().size()), 250, BODY_Y);
		for (int l = 0; l < LINES; l++) {
			int shown = l;
			int y = BODY_Y + LINE_H * l;
			Tile side = add(RESTOCK, new Tile(48, 16, Component.empty(), b -> {
				Line line = line(shown);
				if (line == null || place(line.section()) == null) {
					return;
				}
				Direction next = face(line.section());
				for (int i = 0; i < (b == 1 ? 5 : 1); i++) {
					next = Direction.values()[(next.ordinal() + 1) % Direction.values().length];
				}
				if (line.section() == 0) {
					restock().setDepositPoint(place(0), next);
				} else {
					restock().setWithdrawPoint(place(1), next);
				}
			}).text(() -> line(shown) == null ? Component.empty() : faceName(line(shown).section())).rightClicks()
					.strip(() -> line(shown) == null ? null : StripText.of(Component.translatable("guistrings.npc.ro.s.side", faceName(line(shown).section())),
							Component.translatable("guistrings.npc.uo.s.side2"))), 196, y);
			GhostSlot filter = add(RESTOCK, new GhostSlot(() -> entryAt(shown) == null ? ItemStack.EMPTY : entryAt(shown).getFilter(), stack -> {
				if (entryAt(shown) != null) {
					entryAt(shown).setFilter(stack);
				}
			}).strip(() -> {
				ItemStack stack = entryAt(shown) == null ? ItemStack.EMPTY : entryAt(shown).getFilter();
				return StripText.of(stack.isEmpty() ? Component.translatable("guistrings.npc.ro.s.filter")
						: Component.translatable("guistrings.npc.ro.s.filter_set", stack.getHoverName(), stack.getCount()), Component.translatable("guistrings.npc.ro.s.filter2"));
			}), 15, y - 1);
			Tile kind = add(RESTOCK, new Tile(84, 16, Component.empty(), b -> {
				Line line = line(shown);
				POTradeTransferEntry entry = entryAt(shown);
				if (line != null && entry != null) {
					int kinds = line.section() == 0 ? DEP_KEYS.length : WD_KEYS.length;
					for (int i = 0; i < (b == 1 ? kinds - 1 : 1); i++) {
						entry.toggleType();
					}
				}
			}).text(() -> entryAt(shown) == null ? Component.empty() : Component.translatable("guistrings.npc.to." + kindKey(line(shown).section(), entryAt(shown)))).rightClicks()
					.strip(() -> entryAt(shown) == null ? null : StripText.of(Component.translatable("guistrings.npc.to.s." + kindKey(line(shown).section(), entryAt(shown))),
							Component.translatable("guistrings.npc.wo.s.mode2"))), 36, y);
			Tile remove = add(RESTOCK, new Tile(16, 16, Component.literal("✘"), b -> {
				Line line = line(shown);
				if (line != null && line.kind() == ENTRY) {
					if (line.section() == 0) {
						restock().removeDepositEntry(line.entry());
					} else {
						restock().removeWithdrawEntry(line.entry());
					}
				}
			}).strip(() -> StripText.of(Component.translatable("guistrings.npc.to.s.remove_entry"), null)), 232, y);
			Tile addEntry = add(RESTOCK, new Tile(52, 16, Component.translatable("guistrings.npc.to.add_entry"), b -> {
				Line line = line(shown);
				if (line != null && line.kind() == ADD) {
					if (line.section() == 0) {
						restock().addDepositEntry();
					} else {
						restock().addWithdrawEntry();
					}
				}
			}).strip(() -> StripText.of(Component.translatable(line(shown) != null && line(shown).section() == 0 ? "guistrings.npc.to.s.add_dep" : "guistrings.npc.to.s.add_wd"),
					null)), 16, y);
			lineWidgets[l] = new AbstractWidget[] {side, filter, kind, remove, addEntry};
		}
	}

	private void paintRestock(GuiGraphics graphics, int left, int top) {
		for (int l = 0; l < LINES; l++) {
			Line line = line(l);
			if (line == null) {
				break;
			}
			int y = top + BODY_Y + LINE_H * l;
			if (line.kind() == HEADING) {
				Kit.heading(graphics, Component.translatable(line.section() == 0 ? "guistrings.npc.to.deposit" : "guistrings.npc.to.withdraw"), left + 8, y + 4, 236);
			} else if (line.kind() == PLACE) {
				BlockPos pos = place(line.section());
				if (pos == null) {
					Kit.text(graphics, Component.translatable("guistrings.npc.to.unset", (line.section() == 0 ? InputHandler.ALT_ITEM_USE_2 : InputHandler.ALT_ITEM_USE_3)
							.getTranslatedKeyMessage()), left + 16, y + 4, 228, Theme.Colour.KIT_HINT.get(), false);
				} else {
					Kit.text(graphics, Component.translatable("guistrings.npc.to.at", at(pos), faceName(line.section())), left + 16, y + 4, 176, Theme.Colour.KIT_SEC.get(), false);
				}
			}
		}
	}

	/* ---------------------------------------------------------------- shared */

	@Override
	public void setupElements() {
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTicks) {
		if (picked >= trades().size()) {
			picked = Math.max(0, trades().size() - 1);
		}
		for (int m = 0; m < 3; m++) {
			for (AbstractWidget widget : modeWidgets.get(m)) {
				widget.visible = m == mode;
				widget.active = m == mode;
			}
		}
		if (mode == TRADES) {
			boolean editor = trade() != null;
			for (GhostSlot slot : pays) {
				slot.visible = slot.active = editor;
			}
			for (GhostSlot slot : gets) {
				slot.visible = slot.active = editor;
			}
			for (int r = 0; r < TRADE_ROWS; r++) {
				boolean shown = tradeIndex(r) < trades().size();
				for (Tile tile : tradeRows[r]) {
					tile.visible = tile.active = shown;
				}
			}
		} else if (mode == ROUTE) {
			for (int r = 0; r < ROUTE_ROWS; r++) {
				boolean shown = stop(r) < route().size();
				for (AbstractWidget widget : routeRows[r]) {
					widget.visible = widget.active = shown;
				}
				if (shown) {
					((Stepper) routeRows[r][1]).setValue(route().get(stop(r)).getDelay());
				}
			}
		} else {
			for (int l = 0; l < LINES; l++) {
				Line line = line(l);
				int kind = line == null ? -1 : line.kind();
				boolean placeSet = line != null && place(line.section()) != null;
				boolean[] shown = {kind == PLACE && placeSet, kind == ENTRY, kind == ENTRY, kind == ENTRY, kind == ADD};
				for (int w = 0; w < 5; w++) {
					lineWidgets[l][w].visible = lineWidgets[l][w].active = shown[w];
				}
			}
		}
		super.render(graphics, mouseX, mouseY, partialTicks);
	}

	@Override
	public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
		if (keyCode == GLFW.GLFW_KEY_TAB && Screen.hasControlDown()) {
			mode = (mode + (Screen.hasShiftDown() ? 2 : 1)) % 3;
			return true;
		}
		return super.keyPressed(keyCode, scanCode, modifiers);
	}

	@Override
	public boolean mouseClicked(double mouseX, double mouseY, int button) {
		int row = tradeRowAt((int) mouseX - leftPos, (int) mouseY - topPos);
		if (row >= 0 && button == 0) {
			picked = tradeIndex(row);
			Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
			return true;
		}
		return super.mouseClicked(mouseX, mouseY, button);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		int y = (int) mouseY - topPos;
		if (y >= BODY_Y && y < STRIP_Y) {
			RowScroll scroll = mode == TRADES ? (y < BODY_Y + TRADE_ROWS * ROW_H ? tradeScroll : null) : mode == ROUTE ? routeScroll : lineScroll;
			if (scroll != null && scroll.wheel(scrollY)) {
				return true;
			}
		}
		return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
	}

	private void paint(GuiGraphics graphics, int left, int top, int mouseX, int mouseY) {
		Kit.icon(graphics, new ItemStack(AWNPCItems.TRADE_ORDER.get()), left + 4, top + 4, false);
		Kit.title(graphics, getTitle(), left + 24, top + 8, 140, Theme.Colour.KIT_TITLE.get(), false);
		Kit.textRight(graphics, Component.translatable("guistrings.npc.ord.count", route().size()), left + 248, top + 8, Theme.Colour.KIT_SEC.get(), false);
		if (mode == TRADES) {
			paintTrades(graphics, left, top, mouseX, mouseY);
		} else if (mode == ROUTE) {
			paintRoute(graphics, left, top, mouseX, mouseY);
		} else {
			paintRestock(graphics, left, top);
		}
	}

	@Nullable
	@Override
	protected StripText elementStrip(int mouseX, int mouseY) {
		int x = mouseX - leftPos;
		int y = mouseY - topPos;
		int row = tradeRowAt(x, y);
		if (row >= 0) {
			return StripText.of(Component.translatable("guistrings.npc.to.s.row", tradeIndex(row) + 1, amount(first(trades().get(tradeIndex(row)).getInput())),
					amount(first(trades().get(tradeIndex(row)).getOutput()))), Component.translatable(tradeScroll.scrolls() ? "guistrings.npc.ord.scroll" : "guistrings.npc.to.s.row2"));
		}
		row = routeRowAt(x, y);
		if (row >= 0) {
			BlockPos pos = route().get(stop(row)).blockPosition();
			return StripText.of(loaded(pos) ? Component.translatable("guistrings.npc.wo.s.row", stopName(stop(row)), at(pos)) : Component.translatable("guistrings.npc.wo.s.row_far", at(pos)),
					Component.translatable(routeScroll.scrolls() ? "guistrings.npc.ord.scroll" : "guistrings.npc.wo.s.order2"));
		}
		if (mode == RESTOCK && y >= BODY_Y && y < STRIP_Y && x < 244 && lineScroll.scrolls()) {
			return StripText.of(Component.translatable("guistrings.npc.to.s.tab" + RESTOCK), Component.translatable("guistrings.npc.ord.scroll"));
		}
		return null;
	}

	/* for the showcase */
	public void modeForChecks(int mode) {
		this.mode = mode;
	}

	@Override
	protected boolean onGuiCloseRequested() {
		getContainer().onClose();
		return super.onGuiCloseRequested();
	}
}
