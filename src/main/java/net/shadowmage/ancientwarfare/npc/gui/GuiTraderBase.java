package net.shadowmage.ancientwarfare.npc.gui;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.item.ItemStack;
import net.shadowmage.ancientwarfare.core.container.ContainerBase;
import net.shadowmage.ancientwarfare.core.gui.GuiContainerBase;
import net.shadowmage.ancientwarfare.core.gui.kit.ItemGrid;
import net.shadowmage.ancientwarfare.core.gui.kit.Kit;
import net.shadowmage.ancientwarfare.core.gui.kit.Painter;
import net.shadowmage.ancientwarfare.core.gui.kit.RowScroll;
import net.shadowmage.ancientwarfare.core.gui.kit.StatusStrip;
import net.shadowmage.ancientwarfare.core.gui.kit.StripText;
import net.shadowmage.ancientwarfare.core.gui.kit.Tile;
import net.shadowmage.ancientwarfare.core.gui.theme.Theme;
import net.shadowmage.ancientwarfare.core.util.InventoryTools;
import net.shadowmage.ancientwarfare.npc.entity.NpcBase;
import net.shadowmage.ancientwarfare.npc.item.ItemNpcSpawner;
import net.shadowmage.ancientwarfare.npc.trade.Trade;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/*
 * The customer's trade screen in the dark set (player-owned and faction traders): 256 x 240, master and detail as the
 * trade order. A header with the trader; a list of its trades (pay icons, an arrow, get icons; faction: how many are
 * left); the chosen trade's pay and get grids with a Trade tile; the strip; the player's inventory (you pay from it).
 * One trade per click, as before. No packet or save change.
 */
public abstract class GuiTraderBase<C extends ContainerBase> extends GuiContainerBase<C> {
	protected static final int W = 256;
	protected static final int H = 240;
	private static final int STRIP_Y = 140;
	private static final int LIST_Y = 26;
	private static final int ROW_H = 16;
	private static final int ROWS = 3;

	private int selected;
	private RowScroll scroll;
	private Tile trade;
	@Nullable
	private Tile headerTile;
	@Nullable
	private Tile secondTile;
	private ItemGrid pay;
	private ItemGrid get;

	protected GuiTraderBase(ContainerBase container) {
		super(container, W, H);
	}

	@Override
	protected Theme.Set themeSet() {
		return Theme.relaid();
	}

	protected abstract NpcBase trader();

	/* the trades shown (an empty list: emptyKey says why) */
	protected abstract List<? extends Trade> trades();

	/* why the list is empty or can't be used (a missing backpack), or null */
	@Nullable
	protected abstract String emptyKey();

	/* why this trade can't be made now for the trader's side (out of stock, sold out), or null */
	@Nullable
	protected abstract Component traderRefusal(Trade trade);

	/* faction: "%s left" or "Sold out" under Trade and in the row; null for a player-owned trader */
	@Nullable
	protected abstract Component leftText(Trade trade);

	/* the header tile (Backpack or Set up), or null */
	@Nullable
	protected abstract Tile createHeaderTile();

	/* a second header tile left of the first (the creative faction trader's Inventory), or null */
	@Nullable
	protected Tile createSecondTile() {
		return null;
	}

	protected abstract void doTrade(Trade trade, int index);

	@Override
	public Component getTitle() {
		NpcBase npc = trader();
		if (npc.hasCustomName() && npc.getCustomName() != null) {
			return npc.getCustomName();
		}
		return Component.translatable("entity.ancientwarfarenpc." + npc.getNpcFullType() + ".name");
	}

	@Override
	public void initElements() {
		addGuiElement(new Painter(this::paint));
		statusStrip = new StatusStrip(1, STRIP_Y, W - 2).idle(() -> StripText.of(Component.translatable("guistrings.trader.idle"), null));
		headerTile = createHeaderTile();
		if (headerTile != null) {
			addVanillaWidget(headerTile, 188, 4);
		}
		secondTile = createSecondTile();
		if (secondTile != null) {
			addVanillaWidget(secondTile, 124, 4);
		}
		scroll = new RowScroll(ROWS * ROW_H, ROWS, () -> trades().size());
		addVanillaWidget(scroll, 250, LIST_Y);
		ItemGrid.Clicks none = new ItemGrid.Clicks() {
			@Override
			public void item(ItemGrid.Entry entry, boolean right, boolean shift) {
			}

			@Override
			public void empty(boolean right, boolean shift) {
			}
		};
		pay = new ItemGrid(3, 3, () -> entries(true), none).itemStrip(e -> StripText.of(Component.translatable("guistrings.trader.pay"), null));
		get = new ItemGrid(3, 3, () -> entries(false), none).itemStrip(e -> StripText.of(Component.translatable("guistrings.trader.get"), null));
		addVanillaWidget(pay, 16, 87);
		addVanillaWidget(get, 92, 87);
		trade = new Tile(52, 20, Component.translatable("guistrings.trader.trade"), b -> {
			Trade t = current();
			if (t != null) {
				doTrade(t, selected);
			}
		}).greyed(() -> {
			Trade t = current();
			return t == null ? Component.translatable("guistrings.trader.idle") : refusal(t);
		}).strip(() -> StripText.of(Component.translatable("guistrings.trader.s.trade"), null));
		addVanillaWidget(trade, 196, 100);
	}

	@Nullable
	protected Trade current() {
		List<? extends Trade> list = trades();
		if (emptyKey() != null || list.isEmpty()) {
			return null;
		}
		if (selected >= list.size()) {
			selected = 0;
		}
		return list.get(selected);
	}

	/* the trader's refusal first, then what the player lacks */
	@Nullable
	private Component refusal(Trade t) {
		Component trader = traderRefusal(t);
		if (trader != null) {
			return trader;
		}
		List<ItemStack> missing = lacking(t);
		return missing.isEmpty() ? null : Component.translatable("guistrings.trader.s.lacks", list(missing, roomFor("guistrings.trader.s.lacks")));
	}

	/* the pay items the player has too few of, with how many are missing */
	private List<ItemStack> lacking(Trade t) {
		List<ItemStack> missing = new ArrayList<>();
		for (ItemStack need : compact(t.getInput())) {
			int have = InventoryTools.getItemHandlerFrom(player, null).map(h -> InventoryTools.getCountOf(h, need)).orElse(0);
			if (have < need.getCount()) {
				missing.add(need.copyWithCount(need.getCount() - have));
			}
		}
		return missing;
	}

	protected static List<ItemStack> compact(List<ItemStack> stacks) {
		net.minecraft.core.NonNullList<ItemStack> list = net.minecraft.core.NonNullList.create();
		for (ItemStack stack : stacks) {
			if (!stack.isEmpty()) {
				list.add(stack.copy());
			}
		}
		List<ItemStack> merged = new ArrayList<>();
		for (ItemStack stack : list) {
			ItemStack same = merged.stream().filter(m -> ItemStack.isSameItemSameComponents(m, stack)).findFirst().orElse(null);
			if (same == null) {
				merged.add(stack.copy());
			} else {
				same.grow(stack.getCount());
			}
		}
		return merged;
	}

	/* the room a list gets in a strip sentence: 248 less the fixed words */
	protected static int roomFor(String key) {
		return 248 - Kit.font().width(Component.translatable(key, "", "", "")); //an empty value for every placeholder
	}

	/* "2 Wheat, 1 Bread", cut with "…" to the room */
	protected static String list(List<ItemStack> stacks, int room) {
		MutableComponent text = Component.empty();
		for (int i = 0; i < stacks.size(); i++) {
			if (i > 0) {
				text.append(", ");
			}
			text.append(stacks.get(i).getCount() + " ").append(stacks.get(i).getHoverName());
		}
		return Kit.cut(text, Math.max(8, room));
	}

	private List<ItemGrid.Entry> entries(boolean input) {
		Trade t = current();
		List<ItemGrid.Entry> list = new ArrayList<>();
		if (t == null) {
			return list;
		}
		List<ItemStack> stacks = input ? t.getInput() : t.getOutput();
		for (int i = 0; i < stacks.size(); i++) {
			if (!stacks.get(i).isEmpty()) {
				list.add(new ItemGrid.Entry(stacks.get(i), stacks.get(i).getCount(), i));
			}
		}
		return list;
	}

	private static List<ItemStack> nonEmpty(List<ItemStack> stacks) {
		List<ItemStack> list = new ArrayList<>();
		for (ItemStack stack : stacks) {
			if (!stack.isEmpty()) {
				list.add(stack);
			}
		}
		return list;
	}

	@Override
	public void setupElements() {
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTicks) {
		boolean any = current() != null;
		trade.visible = trade.active = any;
		pay.visible = pay.active = any;
		get.visible = get.active = any;
		pay.scroll().visible = false;
		get.scroll().visible = false;
		super.render(graphics, mouseX, mouseY, partialTicks);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		int y = (int) mouseY - topPos;
		if (y >= LIST_Y && y < LIST_Y + ROWS * ROW_H && scroll.wheel(scrollY)) {
			return true;
		}
		return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
	}

	@Override
	public boolean mouseClicked(double mouseX, double mouseY, int button) {
		int row = rowAt((int) mouseX - leftPos, (int) mouseY - topPos);
		if (row >= 0 && button == 0) {
			selected = scroll.first() + row;
			net.minecraft.client.Minecraft.getInstance().getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK, 1.0F));
			return true;
		}
		return super.mouseClicked(mouseX, mouseY, button);
	}

	private int rowAt(int x, int y) {
		if (emptyKey() != null || x < 4 || x >= 248 || y < LIST_Y) {
			return -1;
		}
		int row = (y - LIST_Y) / ROW_H;
		return row < ROWS && scroll.first() + row < trades().size() ? row : -1;
	}

	private void paint(GuiGraphics graphics, int left, int top, int mouseX, int mouseY) {
		Kit.icon(graphics, ItemNpcSpawner.getSpawnerItemForNpc(trader()), left + 4, top + 3, false);
		Kit.title(graphics, getTitle(), left + 24, top + 8, secondTile != null ? 96 : headerTile != null ? 160 : 224, Theme.Colour.KIT_TITLE.get(), false);
		Kit.rule(graphics, left + 4, top + 22, W - 8);
		String empty = emptyKey();
		List<? extends Trade> list = trades();
		if (empty != null || list.isEmpty()) {
			Kit.text(graphics, Component.translatable(empty != null ? empty : "guistrings.trader.no_trade"), left + 8, top + LIST_Y + 4, 240,
					Theme.Colour.KIT_HINT.get(), false);
			return;
		}
		int hovered = rowAt(mouseX - left, mouseY - top);
		int sec = Theme.Colour.KIT_SEC.get();
		for (int r = 0; r < ROWS && scroll.first() + r < list.size(); r++) {
			int index = scroll.first() + r;
			Trade t = list.get(index);
			int y = top + LIST_Y + ROW_H * r;
			if (index == selected) {
				graphics.fill(left + 4, y, left + 248, y + ROW_H, Theme.Colour.KIT_SEL.get());
			} else if (r == hovered) {
				graphics.fill(left + 4, y, left + 248, y + ROW_H, Theme.Colour.KIT_ROW_HOVER.get());
			}
			icons(graphics, nonEmpty(t.getInput()), left + 8, y, left + 62);
			graphics.drawString(font, "→", left + 78, y + 4, sec, false);
			icons(graphics, nonEmpty(t.getOutput()), left + 90, y, left + 144);
			Component leftText = leftText(t);
			if (leftText != null) {
				Kit.textRight(graphics, leftText, left + 246, y + 4, traderRefusal(t) != null ? Theme.Colour.KIT_REFUSE.get() : sec, false);
			}
		}
		Trade t = current();
		if (t == null) {
			return;
		}
		int hint = Theme.Colour.KIT_HINT.get();
		graphics.drawString(font, Component.translatable("guistrings.trader.pay"), left + 16, top + 78, hint, false);
		graphics.drawString(font, Component.translatable("guistrings.trader.get"), left + 92, top + 78, hint, false);
		graphics.drawString(font, "→", left + 76, top + 110, sec, false);
		Component leftText = leftText(t);
		if (leftText != null) {
			Kit.text(graphics, leftText, left + 196, top + 124, 52, traderRefusal(t) != null ? Theme.Colour.KIT_REFUSE.get() : sec, false);
		}
	}

	/* up to three icons, then "+n" SEC at moreX */
	private void icons(GuiGraphics graphics, List<ItemStack> stacks, int x, int y, int moreX) {
		for (int i = 0; i < stacks.size() && i < 3; i++) {
			Kit.icon(graphics, stacks.get(i), x + 18 * i, y, false);
		}
		if (stacks.size() > 3) {
			Kit.text(graphics, Component.translatable("guistrings.trader.more", stacks.size() - 3), moreX, y + 4, 14, Theme.Colour.KIT_SEC.get(), false);
		}
	}

	@Nullable
	@Override
	protected StripText elementStrip(int mouseX, int mouseY) {
		int row = rowAt(mouseX - leftPos, mouseY - topPos);
		if (row >= 0) {
			return rowStrip(scroll.first() + row);
		}
		return null;
	}

	private StripText rowStrip(int index) {
		Trade t = trades().get(index);
		List<ItemStack> in = compact(t.getInput());
		List<ItemStack> out = compact(t.getOutput());
		int room = (roomFor("guistrings.trader.s.row") - Kit.font().width(String.valueOf(index + 1))) / 2;
		return StripText.of(Component.translatable("guistrings.trader.s.row", index + 1, list(in, room), list(out, room)),
				scroll.scrolls() ? Component.translatable("guistrings.npc.ord.scroll") : null);
	}

	/* checks: the strip of the first row and the Trade tile's reason or line */
	@Override
	public java.util.Map<String, StripText> extraStripsForChecks() {
		java.util.Map<String, StripText> strips = new java.util.LinkedHashMap<>();
		if (current() != null) {
			strips.put("Strip trade row", rowStrip(0));
		}
		return strips;
	}
}
