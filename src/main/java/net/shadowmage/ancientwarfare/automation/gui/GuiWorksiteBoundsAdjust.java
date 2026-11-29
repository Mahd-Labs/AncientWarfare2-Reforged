package net.shadowmage.ancientwarfare.automation.gui;

import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.shadowmage.ancientwarfare.automation.container.ContainerWorksiteBoundsAdjust;
import net.shadowmage.ancientwarfare.core.container.ContainerBase;
import net.shadowmage.ancientwarfare.core.gui.GuiContainerBase;
import net.shadowmage.ancientwarfare.core.gui.Listener;
import net.shadowmage.ancientwarfare.core.gui.elements.Button;
import net.shadowmage.ancientwarfare.core.gui.elements.GuiElement;
import net.shadowmage.ancientwarfare.core.gui.elements.Rectangle;

public class GuiWorksiteBoundsAdjust extends GuiContainerBase<ContainerWorksiteBoundsAdjust> {

	private final boolean targetMode;

	private boolean boundsAdjusted = false, targetsAdjusted = false;
	private byte[] checkedMap = new byte[16 * 16];

	public GuiWorksiteBoundsAdjust(ContainerBase container) {
		super(container);
		targetMode = this.getContainer().getWorksite().userAdjustableBlocks();
		tabs = getContainer().getWorksite() instanceof net.minecraft.world.level.block.entity.BlockEntity be && WorksiteTabs.enabled(be);
		if (tabs) {
			imageWidth = WorksiteTabs.W;
			imageHeight = WorksiteTabs.H;
		}
	}

	/*
	 * On a worksite with tabs (the crop farm): the Bounds tab in the dark set: ▲ ▼ ◀ ▶ move the
	 * area (greyed when the area would leave the block), Width and Depth steppers, the area drawn below. Same calls and the
	 * same write on close as the old buttons.
	 */
	private final boolean tabs;
	private net.shadowmage.ancientwarfare.core.gui.kit.Tile[] tabTiles;

	@Override
	protected net.shadowmage.ancientwarfare.core.gui.theme.Theme.Set themeSet() {
		return tabs ? net.shadowmage.ancientwarfare.core.gui.theme.Theme.relaid() : super.themeSet();
	}

	/* on a tabbed worksite: the block's name, the panel title and the narrator's */
	@Override
	public net.minecraft.network.chat.Component getTitle() {
		return tabs ? ((net.minecraft.world.level.block.entity.BlockEntity) c().getWorksite()).getBlockState().getBlock().getName() : super.getTitle();
	}

	private ContainerWorksiteBoundsAdjust c() {
		return getContainer();
	}

	/* the area may move this way: the same conditions as the old buttons */
	private boolean canMove(Direction dir) {
		ContainerWorksiteBoundsAdjust c = c();
		return switch (dir) {
			case NORTH -> c.max.getZ() >= c.getZ() && (c.min.getX() > c.getX() || c.max.getX() < c.getX());
			case SOUTH -> c.min.getZ() <= c.getZ() && (c.min.getX() > c.getX() || c.max.getX() < c.getX());
			case WEST -> c.max.getX() >= c.getX() && (c.min.getZ() > c.getZ() || c.max.getZ() < c.getZ());
			case EAST -> c.min.getX() <= c.getX() && (c.min.getZ() > c.getZ() || c.max.getZ() < c.getZ());
			default -> false;
		};
	}

	private void move(Direction dir) {
		if (canMove(dir)) {
			c().min = c().min.relative(dir);
			c().max = c().max.relative(dir);
			boundsAdjusted = true;
		}
	}

	private int width() {
		return c().max.getX() - c().min.getX() + 1;
	}

	private int depth() {
		return c().max.getZ() - c().min.getZ() + 1;
	}

	/* one block wider or narrower on the side away from the block, as XSIZE+ / XSIZE- did (z: ZSIZE) */
	private void resize(boolean xAxis, int wanted) {
		int max = c().getWorksite().getBoundsMaxWidth();
		wanted = Math.max(1, Math.min(max, wanted));
		for (int guard = 0; guard < 64 && (xAxis ? width() : depth()) != wanted; guard++) {
			boolean grow = (xAxis ? width() : depth()) < wanted;
			if (xAxis) {
				boolean minSide = c().min.getX() < c().getX();
				if (minSide) {
					c().min = c().min.relative(grow ? Direction.WEST : Direction.EAST);
				} else {
					c().max = c().max.relative(grow ? Direction.EAST : Direction.WEST);
				}
			} else {
				boolean minSide = c().min.getZ() < c().getZ();
				if (minSide) {
					c().min = c().min.relative(grow ? Direction.NORTH : Direction.SOUTH);
				} else {
					c().max = c().max.relative(grow ? Direction.SOUTH : Direction.NORTH);
				}
			}
			boundsAdjusted = true;
		}
	}

	private net.shadowmage.ancientwarfare.core.gui.elements.Stepper widthStepper;
	private net.shadowmage.ancientwarfare.core.gui.elements.Stepper depthStepper;

	private void initTabs() {
		addGuiElement(new net.shadowmage.ancientwarfare.core.gui.kit.Painter(this::paintTabs));
		tabTiles = WorksiteTabs.create(player, (net.minecraft.world.level.block.entity.BlockEntity) c().getWorksite(), WorksiteTabs.Tab.BOUNDS, () -> c().onClose(boundsAdjusted, targetsAdjusted && targetMode, checkedMap), () -> -1);
		for (int i = 0; i < tabTiles.length; i++) {
			addVanillaWidget(tabTiles[i], WorksiteTabs.tabX(i, tabTiles.length), 4);
		}
		Object[][] arrows = {{"\u25B2", Direction.NORTH}, {"\u25BC", Direction.SOUTH}, {"\u25C0", Direction.WEST}, {"\u25B6", Direction.EAST}};
		for (int i = 0; i < arrows.length; i++) {
			Direction dir = (Direction) arrows[i][1];
			net.minecraft.network.chat.Component dirName = net.minecraft.network.chat.Component.translatable("guistrings.inventory.direction." + dir.getName());
			addVanillaWidget(new net.shadowmage.ancientwarfare.core.gui.kit.Tile(20, 16, net.minecraft.network.chat.Component.literal((String) arrows[i][0]), b -> move(dir))
					.greyed(() -> canMove(dir) ? null : net.minecraft.network.chat.Component.translatable("guistrings.automation.bd.s.move_off"))
					.strip(() -> net.shadowmage.ancientwarfare.core.gui.kit.StripText.of(net.minecraft.network.chat.Component.translatable("guistrings.automation.bd.s.move", dirName),
							net.minecraft.network.chat.Component.translatable("guistrings.automation.bd.s.saved"))), 44 + 22 * i, 30);
		}
		int max = c().getWorksite().getBoundsMaxWidth();
		widthStepper = new net.shadowmage.ancientwarfare.core.gui.elements.Stepper(net.minecraft.network.chat.Component.translatable("guistrings.automation.bd.width"), 28, 1, max, width(), v -> resize(true, v))
				.stripMode(14, () -> net.shadowmage.ancientwarfare.core.gui.kit.StripText.of(net.minecraft.network.chat.Component.translatable("guistrings.automation.bd.s.size",
						net.minecraft.network.chat.Component.translatable("guistrings.automation.bd.width"), width()), net.minecraft.network.chat.Component.translatable("guistrings.automation.bd.s.saved")))
				.setLimitReasons("guistrings.automation.bd.s.size_off", "guistrings.automation.bd.s.size_off");
		addVanillaWidget(widthStepper, 44, 50);
		depthStepper = new net.shadowmage.ancientwarfare.core.gui.elements.Stepper(net.minecraft.network.chat.Component.translatable("guistrings.automation.bd.depth"), 28, 1, max, depth(), v -> resize(false, v))
				.stripMode(14, () -> net.shadowmage.ancientwarfare.core.gui.kit.StripText.of(net.minecraft.network.chat.Component.translatable("guistrings.automation.bd.s.size",
						net.minecraft.network.chat.Component.translatable("guistrings.automation.bd.depth"), depth()), net.minecraft.network.chat.Component.translatable("guistrings.automation.bd.s.saved")))
				.setLimitReasons("guistrings.automation.bd.s.size_off", "guistrings.automation.bd.s.size_off");
		addVanillaWidget(depthStepper, 44, 70);
		//the area outline in the world, for everyone; F8 (Controls) hides all of them for this player only
		addVanillaWidget(new net.shadowmage.ancientwarfare.core.gui.kit.Tile(80, 14, net.minecraft.network.chat.Component.empty(), b -> c().sendShowArea(!c().getWorksite().showArea()))
				.text(() -> net.minecraft.network.chat.Component.translatable(c().getWorksite().showArea() ? "guistrings.automation.bd.area_on" : "guistrings.automation.bd.area_off"))
				.selected(() -> c().getWorksite().showArea())
				.strip(() -> net.shadowmage.ancientwarfare.core.gui.kit.StripText.of(
						net.minecraft.network.chat.Component.translatable(c().getWorksite().showArea() ? "guistrings.automation.bd.s.area_on" : "guistrings.automation.bd.s.area_off"),
						net.minecraft.network.chat.Component.translatable("guistrings.automation.bd.s.area2"))), 104, 49);
		statusStrip = new net.shadowmage.ancientwarfare.core.gui.kit.StatusStrip(1, WorksiteTabs.STRIP_Y, imageWidth - 2)
				.idle(() -> net.shadowmage.ancientwarfare.core.gui.kit.StripText.of(WorksiteTabs.name((net.minecraft.world.level.block.entity.BlockEntity) c().getWorksite(), WorksiteTabs.Tab.BOUNDS, -1),
						net.minecraft.network.chat.Component.translatable("guistrings.automation.bd.s.saved")));
	}

	@Override
	public void render(net.minecraft.client.gui.GuiGraphics graphics, int mouseX, int mouseY, float partialTicks) {
		if (tabs && widthStepper != null) {
			widthStepper.setValue(width());
			depthStepper.setValue(depth());
		}
		super.render(graphics, mouseX, mouseY, partialTicks);
	}

	@Override
	public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
		if (tabTiles != null && WorksiteTabs.key(keyCode, modifiers, (net.minecraft.world.level.block.entity.BlockEntity) c().getWorksite(), tabTiles, WorksiteTabs.Tab.BOUNDS)) {
			return true;
		}
		return super.keyPressed(keyCode, scanCode, modifiers);
	}

	/* header, labels and the area: the work area red, the worksite block blue, scaled into 160 x 116 at (16, 92) */
	private void paintTabs(net.minecraft.client.gui.GuiGraphics graphics, int left, int top, int mouseX, int mouseY) {
		WorksiteTabs.paintHeader(graphics, left, top, getTitle(), WorksiteTabs.selectedTile((net.minecraft.world.level.block.entity.BlockEntity) c().getWorksite(), tabTiles, WorksiteTabs.Tab.BOUNDS), tabTiles.length);
		int sec = net.shadowmage.ancientwarfare.core.gui.theme.Theme.Colour.KIT_SEC.get();
		graphics.drawString(font, net.minecraft.network.chat.Component.translatable("guistrings.automation.bd.move"), left + 8, top + 34, sec, false);
		graphics.drawString(font, net.minecraft.network.chat.Component.translatable("guistrings.automation.bd.width"), left + 8, top + 54, sec, false);
		graphics.drawString(font, net.minecraft.network.chat.Component.translatable("guistrings.automation.bd.depth"), left + 8, top + 74, sec, false);
		//the area and the worksite block, one cell per block, scaled to fit 160 x 116 (at least 6 px a cell)
		int[] g = grid();
		int cell = g[2];
		int gx = left + g[0];
		int gy = top + g[1];
		int[] hovered = cellAt(mouseX - left, mouseY - top);
		if (!targetMode) {
			//no picked blocks (animal, fish farm, quarry): one solid red area, scaled to fit, at least 1 px a block
			int ax = gx + (c().min.getX() - g[3]) * cell;
			int az = gy + (c().min.getZ() - g[4]) * cell;
			graphics.fill(ax, az, ax + width() * cell, az + depth() * cell, 0xFFC04040);
			int bx = gx + (c().getX() - g[3]) * cell;
			int bz = gy + (c().getZ() - g[4]) * cell;
			graphics.fill(bx, bz, bx + Math.max(1, cell - 1), bz + Math.max(1, cell - 1), 0xFF4060E0);
			return;
		}
		for (int x = c().min.getX(); x <= c().max.getX(); x++) {
			for (int z = c().min.getZ(); z <= c().max.getZ(); z++) {
				int cx = gx + (x - g[3]) * cell;
				int cy = gy + (z - g[4]) * cell;
				boolean worked = !targetMode || isChecked(x - c().min.getX(), z - c().min.getZ());
				graphics.fill(cx, cy, cx + cell - 1, cy + cell - 1, worked ? 0xFFC04040 : net.shadowmage.ancientwarfare.core.gui.theme.Theme.Colour.KIT_WELL.get());
				if (targetMode && hovered != null && hovered[0] == x && hovered[1] == z) {
					graphics.renderOutline(cx, cy, cell - 1, cell - 1, net.shadowmage.ancientwarfare.core.gui.theme.Theme.Colour.KIT_EDGE.get());
				}
			}
		}
		int sx = gx + (c().getX() - g[3]) * cell;
		int sy = gy + (c().getZ() - g[4]) * cell;
		graphics.fill(sx, sy, sx + cell - 1, sy + cell - 1, 0xFF4060E0);
	}

	/* the drawing's grid: left, top (panel), cell size, and the block x, z of its first cell */
	private int[] grid() {
		int bx0 = Math.min(c().min.getX(), c().getX());
		int bx1 = Math.max(c().max.getX(), c().getX());
		int bz0 = Math.min(c().min.getZ(), c().getZ());
		int bz1 = Math.max(c().max.getZ(), c().getZ());
		int cols = bx1 - bx0 + 1;
		int rows = bz1 - bz0 + 1;
		int cell = Math.max(targetMode ? 6 : 1, Math.min(160 / cols, 116 / rows));
		return new int[] {16 + (160 - cell * cols) / 2, 92 + (116 - cell * rows) / 2, cell, bx0, bz0};
	}

	/* the block x, z of the cell under (x, y) relative to the panel, inside the drawing, or null */
	@javax.annotation.Nullable
	private int[] cellAt(int x, int y) {
		int[] g = grid();
		if (x < g[0] || y < g[1]) {
			return null;
		}
		int bx = g[3] + (x - g[0]) / g[2];
		int bz = g[4] + (y - g[1]) / g[2];
		boolean inArea = bx >= c().min.getX() && bx <= c().max.getX() && bz >= c().min.getZ() && bz <= c().max.getZ();
		boolean site = bx == c().getX() && bz == c().getZ();
		return inArea || site ? new int[] {bx, bz} : null;
	}

	@javax.annotation.Nullable
	@Override
	protected net.shadowmage.ancientwarfare.core.gui.kit.StripText elementStrip(int mouseX, int mouseY) {
		if (!tabs) {
			return null;
		}
		int[] at = cellAt(mouseX - leftPos, mouseY - topPos);
		if (at == null) {
			return null;
		}
		net.minecraft.network.chat.Component saved = net.minecraft.network.chat.Component.translatable("guistrings.automation.bd.s.saved");
		if (at[0] == c().getX() && at[1] == c().getZ()) {
			return net.shadowmage.ancientwarfare.core.gui.kit.StripText.of(net.minecraft.network.chat.Component.translatable("guistrings.automation.bd.s.site"), null);
		}
		if (!targetMode) {
			//the solid area: its size per axis
			return net.shadowmage.ancientwarfare.core.gui.kit.StripText.of(
					net.minecraft.network.chat.Component.translatable("guistrings.automation.bd.s.size", net.minecraft.network.chat.Component.translatable("guistrings.automation.bd.width"), width()),
					net.minecraft.network.chat.Component.translatable("guistrings.automation.bd.s.size", net.minecraft.network.chat.Component.translatable("guistrings.automation.bd.depth"), depth()));
		}
		boolean worked = isChecked(at[0] - c().min.getX(), at[1] - c().min.getZ());
		return net.shadowmage.ancientwarfare.core.gui.kit.StripText.of(net.minecraft.network.chat.Component.translatable(worked ? "guistrings.automation.bd.s.cell_on" : "guistrings.automation.bd.s.cell_off"), saved);
	}


	@Override
	public boolean mouseClicked(double mouseX, double mouseY, int button) {
		if (tabs && targetMode && button == 0) {
			int[] at = cellAt((int) mouseX - leftPos, (int) mouseY - topPos);
			if (at != null && !(at[0] == c().getX() && at[1] == c().getZ())) {
				int x = at[0] - c().min.getX();
				int z = at[1] - c().min.getZ();
				if (x < 16 && z < 16) {
					setChecked(x, z, !isChecked(x, z));
					targetsAdjusted = true;
					return true;
				}
			}
		}
		return super.mouseClicked(mouseX, mouseY, button);
	}
	private void setChecked(int x, int y, boolean checked) {
		if (targetMode) {
			checkedMap[y * 16 + x] = checked ? (byte) 1 : (byte) 0;
		}
	}

	private boolean isChecked(int x, int y) {
		return targetMode && checkedMap[y * 16 + x] == 1;
	}

	@Override
	public void initElements() {
		//read initial checked-map from container
		if (tabs) {
			initTabs();
		}
	}

	@Override
	public void setupElements() {
		if (tabs) {
			return;
		}
		this.clearElements();
		Button b = new Button(48, 12, 40, 12, "guistrings.inventory.direction.north") {
			@Override
			protected void onPressed() {
				if (getContainer().max.getZ() >= getContainer().getZ() && (getContainer().min.getX() > getContainer().getX() || getContainer().max.getX() < getContainer().getX())) {
					getContainer().min = getContainer().min.relative(Direction.NORTH);
					getContainer().max = getContainer().max.relative(Direction.NORTH);
					boundsAdjusted = true;
					refreshGui();
				}
			}
		};
		addGuiElement(b);

		b = new Button(48 + 40, 12, 40, 12, "guistrings.inventory.direction.south") {
			@Override
			protected void onPressed() {
				if (getContainer().min.getZ() <= getContainer().getZ() && (getContainer().min.getX() > getContainer().getX() || getContainer().max.getX() < getContainer().getX())) {
					getContainer().min = getContainer().min.relative(Direction.SOUTH);
					getContainer().max = getContainer().max.relative(Direction.SOUTH);
					boundsAdjusted = true;
					refreshGui();
				}
			}
		};
		addGuiElement(b);

		b = new Button(48 + 80, 12, 40, 12, "guistrings.inventory.direction.west") {
			@Override
			protected void onPressed() {
				if (getContainer().max.getX() >= getContainer().getX() && (getContainer().min.getZ() > getContainer().getZ() || getContainer().max.getZ() < getContainer().getZ())) {
					getContainer().min = getContainer().min.relative(Direction.WEST);
					getContainer().max = getContainer().max.relative(Direction.WEST);
					boundsAdjusted = true;
					refreshGui();
				}
			}
		};
		addGuiElement(b);

		b = new Button(48 + 120, 12, 40, 12, "guistrings.inventory.direction.east") {
			@Override
			protected void onPressed() {
				if (getContainer().min.getX() <= getContainer().getX() && (getContainer().min.getZ() > getContainer().getZ() || getContainer().max.getZ() < getContainer().getZ())) {
					getContainer().min = getContainer().min.relative(Direction.EAST);
					getContainer().max = getContainer().max.relative(Direction.EAST);
					boundsAdjusted = true;
					refreshGui();
				}
			}
		};
		addGuiElement(b);

		b = new Button(48, 24, 40, 12, "XSIZE-") {
			@Override
			protected void onPressed() {
				if (getContainer().max.getX() <= getContainer().min.getX()) {
					return;
				}
				if (getContainer().min.getX() < getContainer().getX()) {
					getContainer().min = getContainer().min.relative(Direction.EAST);
					boundsAdjusted = true;
					refreshGui();
				} else {
					getContainer().max = getContainer().max.relative(Direction.WEST);
					boundsAdjusted = true;
					refreshGui();
				}
			}
		};
		addGuiElement(b);

		b = new Button(48 + 40, 24, 40, 12, "XSIZE+") {
			@Override
			protected void onPressed() {
				int offset = getContainer().getWorksite().getBoundsMaxWidth() - getContainer().max.getX() + getContainer().min.getX() - 1;
				if (0 >= offset) {
					return;
				}
				if (!Screen.hasShiftDown()) {
					offset = 1;
				}
				if (getContainer().min.getX() < getContainer().getX()) {
					getContainer().min = getContainer().min.relative(Direction.WEST, offset);
					boundsAdjusted = true;
					refreshGui();
				} else {
					getContainer().max = getContainer().max.relative(Direction.EAST, offset);
					boundsAdjusted = true;
					refreshGui();
				}
			}
		};
		addGuiElement(b);

		b = new Button(48 + 80, 24, 40, 12, "ZSIZE-") {
			@Override
			protected void onPressed() {
				if (getContainer().max.getZ() <= getContainer().min.getZ()) {
					return;
				}
				if (getContainer().min.getZ() < getContainer().getZ()) {
					getContainer().min = getContainer().min.relative(Direction.SOUTH);
					boundsAdjusted = true;
					refreshGui();
				} else {
					getContainer().max = getContainer().max.relative(Direction.NORTH);
					boundsAdjusted = true;
					refreshGui();
				}
			}
		};
		addGuiElement(b);

		b = new Button(48 + 120, 24, 40, 12, "ZSIZE+") {
			@Override
			protected void onPressed() {
				int offset = getContainer().getWorksite().getBoundsMaxWidth() - getContainer().max.getZ() + getContainer().min.getZ() - 1;
				if (0 >= offset) {
					return;
				}
				if (!Screen.hasShiftDown()) {
					offset = 1;
				}
				if (getContainer().min.getZ() < getContainer().getZ()) {
					getContainer().min = getContainer().min.relative(Direction.NORTH, offset);
					boundsAdjusted = true;
					refreshGui();
				} else {
					getContainer().max = getContainer().max.relative(Direction.SOUTH, offset);
					boundsAdjusted = true;
					refreshGui();
				}
			}
		};
		addGuiElement(b);

		addLayout();
	}

	private void addLayout() {
		int bits = (getContainer().getWorksite().getBoundsMaxWidth() + 2);
		int size = 184 / bits;

		int tlx = (256 - (size * bits)) / 2 + size;
		int tly = 44 + size;

		int a = getContainer().getX() - getContainer().min.getX();
		int b = getContainer().getZ() - getContainer().min.getZ();

		Rectangle r = new Rectangle(tlx + a * size, tly + b * size, size, size, 0x0000ffff, 0x0000ffff);
		addGuiElement(r);

		int w = getContainer().max.getX() - getContainer().min.getX();
		int l = getContainer().max.getZ() - getContainer().min.getZ();
		for (int x = 0; x <= w; x++) {
			final int x1 = x;
			for (int y = 0; y <= l; y++) {
				final int y1 = y;
				r = new ToggledRectangle(tlx + x * size, tly + y * size, size, isChecked(x, y)) {
					@Override
					public void clicked(ActivationEvent evt) {
						if (targetMode) {
							super.clicked(evt);
							setChecked(x1, y1, checked);
							targetsAdjusted = true;
						}
					}
				};
				addGuiElement(r);
			}
		}
	}

	@Override
	public void handlePacketData(CompoundTag data) {
		if (data.contains("checkedMap")) {
			checkedMap = data.getByteArray("checkedMap");
			refreshGui();
		}
	}

	@Override
	protected boolean onGuiCloseRequested() {
		getContainer().onClose(boundsAdjusted, targetsAdjusted && targetMode, checkedMap);
		return super.onGuiCloseRequested();
	}

	private class ToggledRectangle extends Rectangle {
		boolean checked;
		private final int checkedColor = 0xff0000ff;
		private final int hoverCheckedColor = 0xff8080ff;

		public ToggledRectangle(int topLeftX, int topLeftY, int size, boolean checked) {
			super(topLeftX, topLeftY, size, size, 0x000000ff, 0x808080ff);
			this.checked = checked;
			addNewListener(new Listener(Listener.MOUSE_DOWN) {
				@Override
				public boolean onEvent(GuiElement widget, ActivationEvent evt) {
					if (widget.isMouseOverElement(evt.mx, evt.my)) {
						clicked(evt);
					}
					return true;
				}
			});
		}

		public void clicked(ActivationEvent evt) {
			checked = !checked;
		}

		@Override
		protected final int getColor(int mouseX, int mouseY) {
			if (checked) {
				return isMouseOverElement(mouseX, mouseY) ? hoverCheckedColor : checkedColor;
			}
			return super.getColor(mouseX, mouseY);
		}

	}

}
