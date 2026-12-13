package net.shadowmage.ancientwarfare.npc.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.shadowmage.ancientwarfare.automation.block.BlockWorksiteBase;
import net.shadowmage.ancientwarfare.core.block.BlockRotationHandler;
import net.shadowmage.ancientwarfare.core.container.ContainerBase;
import net.shadowmage.ancientwarfare.core.gui.GuiContainerBase;
import net.shadowmage.ancientwarfare.core.gui.kit.GhostSlot;
import net.shadowmage.ancientwarfare.core.gui.kit.Kit;
import net.shadowmage.ancientwarfare.core.gui.kit.Painter;
import net.shadowmage.ancientwarfare.core.gui.kit.RowScroll;
import net.shadowmage.ancientwarfare.core.gui.kit.StatusStrip;
import net.shadowmage.ancientwarfare.core.gui.kit.StripText;
import net.shadowmage.ancientwarfare.core.gui.kit.Tile;
import net.shadowmage.ancientwarfare.core.gui.theme.Theme;
import net.shadowmage.ancientwarfare.core.input.InputHandler;
import net.shadowmage.ancientwarfare.npc.container.ContainerRoutingOrder;
import net.shadowmage.ancientwarfare.npc.init.AWNPCItems;
import net.shadowmage.ancientwarfare.npc.orders.RoutingOrder.RoutePoint;

import javax.annotation.Nullable;
import java.util.List;

/*
 * The routing order, relaid in the dark set: 256 x 240, master and detail. Top: the route's
 * points in order, 4 rows of 16 (number, block, name, action, ▲ ▼ ✘) with the kit scroll bar for more. Click a row to
 * select it; below are the selected point's action, side, wear and tag tiles and its 12 filter slots (kit GhostSlot, the
 * old click rules), then the strip, then the player's inventory. Changes are sent once, on close, as before.
 */
public class GuiRoutingOrder extends GuiContainerBase<ContainerRoutingOrder> {
	private static final int W = 256;
	private static final int H = 240;
	private static final int ROW_Y = 34;
	private static final int ROW_H = 16;
	private static final int ROWS = 4;
	private static final int CONTROLS_Y = 102;
	private static final int GHOSTS_Y = 121;
	private static final int STRIP_Y = 140;
	public static final int FILTERS = 12;

	private boolean hasChanged = false;
	private final Tile[][] rowTiles = new Tile[ROWS][];
	private final GhostSlot[] ghosts = new GhostSlot[FILTERS];
	private Tile side;
	private Tile type;
	private Tile damage;
	private Tile tag;
	private RowScroll scroll;
	private int selected = 0;

	public GuiRoutingOrder(ContainerBase container) {
		super(container, W, H);
	}

	@Override
	protected Theme.Set themeSet() {
		return Theme.relaid();
	}

	@Override
	public Component getTitle() {
		return new ItemStack(AWNPCItems.ROUTING_ORDER.get()).getHoverName();
	}

	private List<RoutePoint> points() {
		return getContainer().routingOrder.getEntries();
	}

	private int count() {
		return points().size();
	}

	@Nullable
	private RoutePoint point() {
		return selected >= 0 && selected < count() ? points().get(selected) : null;
	}

	@Override
	public void initElements() {
		addGuiElement(new Painter(this::paint));
		statusStrip = new StatusStrip(1, STRIP_Y, W - 2).idle(() -> courierHint() != null ? StripText.refused(rowText(selected), courierHint())
				: StripText.of(point() == null ? Component.translatable("guistrings.npc.ord.empty") : rowText(selected), Component.translatable("guistrings.npc.wo.idle2")));
		scroll = new RowScroll(ROWS * ROW_H, ROWS, this::count);
		addVanillaWidget(scroll, 250, ROW_Y);
		for (int r = 0; r < ROWS; r++) {
			int row = r;
			int y = ROW_Y + ROW_H * r;
			Tile up = new Tile(16, 16, Component.literal("▲"), b -> {
				int i = index(row);
				getContainer().routingOrder.increment(i);
				follow(i, i - 1);
			}).greyed(() -> index(row) == 0 ? Component.translatable("guistrings.npc.wo.s.first", pointName(index(row))) : null)
					.strip(() -> StripText.of(Component.translatable("guistrings.npc.wo.s.up", pointName(index(row))), Component.translatable("guistrings.npc.wo.s.order2")));
			Tile down = new Tile(16, 16, Component.literal("▼"), b -> {
				int i = index(row);
				getContainer().routingOrder.decrement(i);
				follow(i, i + 1);
			}).greyed(() -> index(row) >= count() - 1 ? Component.translatable("guistrings.npc.wo.s.last", pointName(index(row))) : null)
					.strip(() -> StripText.of(Component.translatable("guistrings.npc.wo.s.down", pointName(index(row))), Component.translatable("guistrings.npc.wo.s.order2")));
			Tile remove = new Tile(16, 16, Component.literal("✘"), b -> {
				int i = index(row);
				if (i < count()) {
					getContainer().routingOrder.remove(i);
					if (selected > i || selected >= count()) {
						selected = Math.max(0, selected - 1);
					}
					hasChanged = true;
				}
			}).strip(() -> StripText.of(Component.translatable("guistrings.npc.wo.s.remove", pointName(index(row))), Component.translatable("guistrings.npc.wo.s.order2")));
			addVanillaWidget(up, 196, y);
			addVanillaWidget(down, 214, y);
			addVanillaWidget(remove, 232, y);
			rowTiles[r] = new Tile[] {up, down, remove};
		}
		side = new Tile(48, 16, Component.empty(), b -> {
			//six faces: five steps forward is one back
			for (int i = 0; i < (b == 1 ? 5 : 1); i++) {
				getContainer().routingOrder.changeBlockSide(selected);
			}
			hasChanged = true;
		}).text(this::sideName).rightClicks().strip(() -> courierHint() == null ? StripText.of(Component.translatable("guistrings.npc.ro.s.side", sideName()), sideLine2())
				: StripText.refused(Component.translatable("guistrings.npc.ro.s.side", sideName()), courierHint()));
		type = new Tile(84, 16, Component.empty(), b -> {
			getContainer().routingOrder.changeRouteType(selected, b == 1);
			hasChanged = true;
		}).text(this::typeName).rightClicks().strip(() -> StripText.of(point() == null ? Component.empty()
				: Component.translatable(point().getRouteType().getTranslationKey().replaceFirst("^route\\.", "route.s.")), Component.translatable("guistrings.npc.ro.s.type2")));
		damage = new Tile(48, 16, Component.translatable("guistrings.npc.ro.match_dmg"), b -> {
			getContainer().routingOrder.toggleIgnoreDamage(selected);
			hasChanged = true;
		}).selected(() -> point() != null && !point().getIgnoreDamage()).strip(() -> StripText.of(Component.translatable("guistrings.npc.ro.s.dmg"), null));
		tag = new Tile(48, 16, Component.translatable("guistrings.npc.ro.match_tag"), b -> {
			getContainer().routingOrder.toggleIgnoreTag(selected);
			hasChanged = true;
		}).selected(() -> point() != null && !point().getIgnoreTag()).strip(() -> StripText.of(Component.translatable("guistrings.npc.ro.s.tag"), null));
		addVanillaWidget(type, 8, CONTROLS_Y);
		addVanillaWidget(side, 96, CONTROLS_Y);
		addVanillaWidget(damage, 148, CONTROLS_Y);
		addVanillaWidget(tag, 200, CONTROLS_Y);
		for (int i = 0; i < FILTERS; i++) {
			int slot = i;
			ghosts[i] = new GhostSlot(() -> point() == null ? ItemStack.EMPTY : point().getFilterInSlot(slot), stack -> {
				if (point() != null) {
					point().setFilter(slot, stack);
					hasChanged = true;
				}
			}).strip(() -> filterStrip(slot));
			//item origins at x 16 + 18k, y 122: the slot's frame is one pixel out
			addVanillaWidget(ghosts[i], 15 + 18 * i, GHOSTS_Y);
		}
	}

	@Override
	public void setupElements() {
	}

	private int index(int row) {
		return scroll.first() + row;
	}

	/* a move keeps the picked point picked */
	private void follow(int from, int to) {
		if (selected == from) {
			selected = Math.max(0, Math.min(count() - 1, to));
		} else if (selected == to) {
			selected = from;
		}
		hasChanged = true;
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTicks) {
		if (selected >= count()) {
			selected = Math.max(0, count() - 1);
		}
		for (int r = 0; r < ROWS; r++) {
			boolean shown = index(r) < count();
			for (Tile tile : rowTiles[r]) {
				tile.visible = shown;
				tile.active = shown;
			}
		}
		boolean detail = point() != null;
		for (Tile tile : new Tile[] {side, type, damage, tag}) {
			tile.visible = detail;
			tile.active = detail;
		}
		for (GhostSlot ghost : ghosts) {
			ghost.visible = detail;
			ghost.active = detail;
		}
		super.render(graphics, mouseX, mouseY, partialTicks);
	}

	@Override
	public boolean mouseClicked(double mouseX, double mouseY, int button) {
		int row = rowAt((int) mouseX - leftPos, (int) mouseY - topPos);
		if (row >= 0 && button == 0) {
			selected = index(row);
			Minecraft.getInstance().getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK, 1.0F));
			return true;
		}
		return super.mouseClicked(mouseX, mouseY, button);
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

	private boolean loaded(BlockPos pos) {
		Level level = level();
		return level != null && level.isLoaded(pos);
	}

	private Component pointName(int index) {
		if (index >= count()) {
			return Component.empty();
		}
		BlockPos pos = points().get(index).getTarget();
		return loaded(pos) ? level().getBlockState(pos).getBlock().getName() : Component.translatable("guistrings.npc.wo.not_loaded");
	}

	private Component sideName() {
		Direction dir = point() == null ? Direction.DOWN : point().getBlockSide();
		return Component.translatable("guistrings.inventory.direction." + dir.getName());
	}

	/* the selected point's courier hint (Out only port, a face with no item slots), or null: display only, read from the client level */
	@Nullable
	private Component courierHint() {
		RoutePoint point = point();
		String key = point == null ? null : net.shadowmage.ancientwarfare.npc.orders.RoutingOrder.courierHintKey(level(), point);
		return key == null ? null : Component.translatable(key);
	}

	/* on a worksite or a mailbox, the face as its Sides screen names it (Front, Back, Left, ...) */
	private Component sideLine2() {
		RoutePoint point = point();
		if (point != null && loaded(point.getTarget())) {
			BlockState state = level().getBlockState(point.getTarget());
			if (state.hasProperty(BlockWorksiteBase.FACING)) {
				BlockRotationHandler.RelativeSide face = BlockRotationHandler.RelativeSide.getSideViewed(BlockRotationHandler.RotationType.FOUR_WAY,
						state.getValue(BlockWorksiteBase.FACING), point.getBlockSide());
				String key = state.getBlock() instanceof BlockWorksiteBase ? "guistrings.npc.ro.s.side_ws" : "guistrings.npc.ro.s.side_block";
				return Component.translatable(key, Component.translatable(face.getTranslationKey()));
			}
		}
		return Component.translatable("guistrings.npc.uo.s.side2");
	}

	private StripText filterStrip(int slot) {
		ItemStack stack = point() == null ? ItemStack.EMPTY : point().getFilterInSlot(slot);
		return StripText.of(stack.isEmpty() ? Component.translatable("guistrings.npc.ro.s.filter")
				: Component.translatable("guistrings.npc.ro.s.filter_set", stack.getHoverName(), stack.getCount()), Component.translatable("guistrings.npc.ro.s.filter2"));
	}

	private Component rowText(int index) {
		BlockPos pos = points().get(index).getTarget();
		return Component.translatable("guistrings.npc.ro.s.row", index + 1, pointName(index), pos.getX() + " " + pos.getY() + " " + pos.getZ());
	}

	private Component typeName() {
		return point() == null ? Component.empty() : Component.translatable(point().getRouteType().getTranslationKey());
	}

	private void paint(GuiGraphics graphics, int left, int top, int mouseX, int mouseY) {
		Kit.icon(graphics, new ItemStack(AWNPCItems.ROUTING_ORDER.get()), left + 4, top + 4, false);
		Kit.title(graphics, getTitle(), left + 24, top + 8, 160, Theme.Colour.KIT_TITLE.get(), false);
		Kit.textRight(graphics, Component.translatable("guistrings.npc.ord.count", count()), left + 248, top + 8, Theme.Colour.KIT_SEC.get(), false);
		if (count() == 0) {
			graphics.drawString(font, Component.translatable("guistrings.npc.ord.empty"), left + 8, top + ROW_Y + 4, Theme.Colour.KIT_BODY.get(), false);
			Kit.text(graphics, Component.translatable("guistrings.npc.ord.empty2", InputHandler.ALT_ITEM_USE_1.getTranslatedKeyMessage()), left + 8, top + ROW_Y + 16, 240,
					Theme.Colour.KIT_HINT.get(), false);
			return;
		}
		graphics.drawString(font, Component.translatable("guistrings.npc.ro.col_point"), left + 28, top + 24, Theme.Colour.KIT_HINT.get(), false);
		graphics.drawString(font, Component.translatable("guistrings.npc.ro.col_does"), left + 140, top + 24, Theme.Colour.KIT_HINT.get(), false);
		int hovered = rowAt(mouseX - left, mouseY - top);
		for (int r = 0; r < ROWS && index(r) < count(); r++) {
			int i = index(r);
			int y = top + ROW_Y + ROW_H * r;
			if (i == selected) {
				graphics.fill(left + 4, y, left + 194, y + ROW_H, Theme.Colour.KIT_SEL.get());
			} else if (r == hovered) {
				graphics.fill(left + 4, y, left + 194, y + ROW_H, Theme.Colour.KIT_ROW_HOVER.get());
			}
			RoutePoint point = points().get(i);
			BlockPos pos = point.getTarget();
			Kit.textRight(graphics, Component.literal(String.valueOf(i + 1)), left + 20, y + 4, Theme.Colour.KIT_SEC.get(), false);
			boolean shown = loaded(pos);
			ItemStack icon = shown ? new ItemStack(level().getBlockState(pos).getBlock()) : ItemStack.EMPTY;
			Kit.icon(graphics, icon.isEmpty() ? new ItemStack(AWNPCItems.ROUTING_ORDER.get()) : icon, left + 28, y, !shown || icon.isEmpty());
			Kit.text(graphics, pointName(i), left + 46, y + 4, 70, shown ? Theme.Colour.KIT_BODY.get() : Theme.Colour.KIT_HINT.get(), false);
			Kit.text(graphics, Component.translatable(point.getRouteType().getTranslationKey()), left + 120, y + 4, 72, Theme.Colour.KIT_SEC.get(), false);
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
		return StripText.of(rowText(index(row)), Component.translatable(scroll.scrolls() ? "guistrings.npc.ord.scroll" : "guistrings.npc.ro.s.row2"));
	}

	/* for the showcase */
	public int selectedForChecks() {
		return selected;
	}

	@Override
	protected boolean onGuiCloseRequested() {
		if (hasChanged) {
			getContainer().onClose();
		}
		return super.onGuiCloseRequested();
	}
}
