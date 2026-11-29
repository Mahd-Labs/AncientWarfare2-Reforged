package net.shadowmage.ancientwarfare.npc.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.shadowmage.ancientwarfare.core.container.ContainerBase;
import net.shadowmage.ancientwarfare.core.gui.GuiContainerBase;
import net.shadowmage.ancientwarfare.core.gui.kit.Kit;
import net.shadowmage.ancientwarfare.core.gui.kit.Painter;
import net.shadowmage.ancientwarfare.core.gui.kit.RowScroll;
import net.shadowmage.ancientwarfare.core.gui.kit.StatusStrip;
import net.shadowmage.ancientwarfare.core.gui.kit.StripText;
import net.shadowmage.ancientwarfare.core.gui.kit.Tile;
import net.shadowmage.ancientwarfare.core.gui.theme.Theme;
import net.shadowmage.ancientwarfare.core.input.InputHandler;
import net.shadowmage.ancientwarfare.npc.container.ContainerCombatOrder;
import net.shadowmage.ancientwarfare.npc.init.AWNPCItems;

import javax.annotation.Nullable;

/*
 * The combat order, relaid in the dark set: 256 x 200, no player inventory. The patrol
 * points in order, 9 rows of 16 (number, position, distance, ▲ ▼ ✘) with the kit scroll bar for more (a combat order
 * has no limit). Changes are sent once, on close, as before.
 */
public class GuiCombatOrder extends GuiContainerBase<ContainerCombatOrder> {
	private static final int W = 256;
	private static final int H = 200;
	private static final int ROW_Y = 24;
	private static final int ROW_H = 16;
	private static final int ROWS = 9;
	private static final int STRIP_Y = 176;

	private boolean hasChanged = false;
	private final Tile[][] rowTiles = new Tile[ROWS][];
	private RowScroll scroll;

	public GuiCombatOrder(ContainerBase container) {
		super(container, W, H);
	}

	@Override
	protected Theme.Set themeSet() {
		return Theme.relaid();
	}

	@Override
	public Component getTitle() {
		return new ItemStack(AWNPCItems.COMBAT_ORDER.get()).getHoverName();
	}

	private int count() {
		return getContainer().combatOrder.size();
	}

	@Override
	public void initElements() {
		addGuiElement(new Painter(this::paint));
		statusStrip = new StatusStrip(1, STRIP_Y, W - 2).idle(() -> StripText.of(count() == 0 ? Component.translatable("guistrings.npc.ord.empty")
				: Component.translatable("guistrings.npc.co.idle"), Component.translatable("guistrings.npc.wo.idle2")));
		scroll = new RowScroll(ROWS * ROW_H, ROWS, this::count);
		addVanillaWidget(scroll, 250, ROW_Y);
		for (int r = 0; r < ROWS; r++) {
			int row = r;
			int y = ROW_Y + ROW_H * r;
			Tile up = new Tile(16, 16, Component.literal("▲"), b -> {
				getContainer().combatOrder.increment(index(row));
				hasChanged = true;
			}).greyed(() -> index(row) == 0 ? Component.translatable("guistrings.npc.wo.s.first", pointName(index(row))) : null)
					.strip(() -> StripText.of(Component.translatable("guistrings.npc.wo.s.up", pointName(index(row))), Component.translatable("guistrings.npc.wo.s.order2")));
			Tile down = new Tile(16, 16, Component.literal("▼"), b -> {
				getContainer().combatOrder.decrement(index(row));
				hasChanged = true;
			}).greyed(() -> index(row) >= count() - 1 ? Component.translatable("guistrings.npc.wo.s.last", pointName(index(row))) : null)
					.strip(() -> StripText.of(Component.translatable("guistrings.npc.wo.s.down", pointName(index(row))), Component.translatable("guistrings.npc.wo.s.order2")));
			Tile remove = new Tile(16, 16, Component.literal("✘"), b -> {
				if (index(row) < count()) {
					getContainer().combatOrder.remove(index(row));
					hasChanged = true;
				}
			}).strip(() -> StripText.of(Component.translatable("guistrings.npc.wo.s.remove", pointName(index(row))), Component.translatable("guistrings.npc.wo.s.order2")));
			//232, not the work order's 236: the scroll bar sits at 248
			addVanillaWidget(up, 196, y);
			addVanillaWidget(down, 214, y);
			addVanillaWidget(remove, 232, y);
			rowTiles[r] = new Tile[] {up, down, remove};
		}
	}

	@Override
	public void setupElements() {
	}

	private int index(int row) {
		return scroll.first() + row;
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTicks) {
		for (int r = 0; r < ROWS; r++) {
			boolean shown = index(r) < count();
			for (Tile tile : rowTiles[r]) {
				tile.visible = shown;
				tile.active = shown;
			}
		}
		super.render(graphics, mouseX, mouseY, partialTicks);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		if (mouseY >= topPos + ROW_Y && mouseY < topPos + ROW_Y + ROWS * ROW_H && scroll.wheel(scrollY)) {
			return true;
		}
		return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
	}

	@Nullable
	private Level level() {
		return Minecraft.getInstance().level;
	}

	private boolean otherDimension() {
		Level level = level();
		return level == null || getContainer().combatOrder.getPatrolDimension() != null && !getContainer().combatOrder.getPatrolDimension().equals(level.dimension());
	}

	private static String at(BlockPos pos) {
		return pos.getX() + " " + pos.getY() + " " + pos.getZ();
	}

	/* a point is a place, not a block: named by its number */
	private Component pointName(int index) {
		return index < count() ? Component.translatable("guistrings.npc.co.point", index + 1) : Component.empty();
	}

	/* blocks from the player, or null in another dimension */
	@Nullable
	private Integer distance(BlockPos pos) {
		if (otherDimension() || Minecraft.getInstance().player == null) {
			return null;
		}
		return (int) Math.round(Math.sqrt(Minecraft.getInstance().player.blockPosition().distSqr(pos)));
	}

	private void paint(GuiGraphics graphics, int left, int top, int mouseX, int mouseY) {
		Kit.icon(graphics, new ItemStack(AWNPCItems.COMBAT_ORDER.get()), left + 4, top + 4, false);
		Kit.title(graphics, getTitle(), left + 24, top + 8, 120, Theme.Colour.KIT_TITLE.get(), false);
		Kit.textRight(graphics, Component.translatable("guistrings.npc.ord.count", count()), left + 248, top + 8, Theme.Colour.KIT_SEC.get(), false);
		if (count() == 0) {
			graphics.drawString(font, Component.translatable("guistrings.npc.ord.empty"), left + 8, top + ROW_Y + 4, Theme.Colour.KIT_BODY.get(), false);
			Kit.text(graphics, Component.translatable("guistrings.npc.ord.empty2", InputHandler.ALT_ITEM_USE_1.getTranslatedKeyMessage()), left + 8, top + ROW_Y + 16, 240,
					Theme.Colour.KIT_HINT.get(), false);
			return;
		}
		int hovered = rowAt(mouseX - left, mouseY - top);
		for (int r = 0; r < ROWS && index(r) < count(); r++) {
			int i = index(r);
			int y = top + ROW_Y + ROW_H * r;
			if (r == hovered) {
				graphics.fill(left + 4, y, left + 194, y + ROW_H, Theme.Colour.KIT_ROW_HOVER.get());
			}
			BlockPos pos = getContainer().combatOrder.get(i);
			Kit.textRight(graphics, Component.literal(String.valueOf(i + 1)), left + 20, y + 4, Theme.Colour.KIT_SEC.get(), false);
			Kit.text(graphics, Component.literal(at(pos)), left + 28, y + 4, 96, Theme.Colour.KIT_BODY.get(), false);
			Integer distance = distance(pos);
			Kit.text(graphics, distance == null ? Component.translatable("guistrings.npc.wo.other_dim") : Component.translatable("guistrings.npc.co.dist", distance),
					left + 128, y + 4, 64, Theme.Colour.KIT_SEC.get(), false);
		}
	}

	private int rowAt(int x, int y) {
		if (x < 4 || x >= 194 || y < ROW_Y) {
			return -1;
		}
		int row = (y - ROW_Y) / ROW_H;
		return row < ROWS && index(row) < count() ? row : -1;
	}

	@Nullable
	@Override
	protected StripText elementStrip(int mouseX, int mouseY) {
		int row = rowAt(mouseX - leftPos, mouseY - topPos);
		if (row < 0) {
			return null;
		}
		BlockPos pos = getContainer().combatOrder.get(index(row));
		Integer distance = distance(pos);
		Component line1 = distance == null ? Component.translatable("guistrings.npc.wo.s.row", pointName(index(row)), Component.translatable("guistrings.npc.wo.other_dim"))
				: Component.translatable("guistrings.npc.co.s.row", index(row) + 1, at(pos), distance);
		return StripText.of(line1, Component.translatable(scroll.scrolls() ? "guistrings.npc.ord.scroll" : "guistrings.npc.wo.s.order2"));
	}

	@Override
	protected boolean onGuiCloseRequested() {
		if (hasChanged) {
			getContainer().close();
		}
		return super.onGuiCloseRequested();
	}
}
