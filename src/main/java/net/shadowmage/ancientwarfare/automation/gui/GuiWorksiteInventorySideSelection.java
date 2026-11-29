package net.shadowmage.ancientwarfare.automation.gui;

import net.shadowmage.ancientwarfare.automation.container.ContainerWorksiteInventorySideSelection;
import net.shadowmage.ancientwarfare.core.block.BlockRotationHandler.RelativeSide;
import net.shadowmage.ancientwarfare.core.block.BlockRotationHandler.RotationType;
import net.shadowmage.ancientwarfare.core.block.Direction;
import net.shadowmage.ancientwarfare.core.container.ContainerBase;
import net.shadowmage.ancientwarfare.core.gui.GuiContainerBase;
import net.shadowmage.ancientwarfare.core.gui.elements.Button;
import net.shadowmage.ancientwarfare.core.gui.elements.Label;

import java.util.Set;

public class GuiWorksiteInventorySideSelection extends GuiContainerBase<ContainerWorksiteInventorySideSelection> {

	/* on a worksite with tabs (the crop farm): the Sides tab, the same table 28 lower, in the dark set */
	private final boolean tabs;
	private net.shadowmage.ancientwarfare.core.gui.kit.Tile[] tabTiles;

	public GuiWorksiteInventorySideSelection(ContainerBase par1Container) {
		super(par1Container, 128 + 55 + 8, 106);
		tabs = WorksiteTabs.enabled(getContainer().tileEntity);
		if (tabs) {
			imageWidth = WorksiteTabs.W;
			imageHeight = WorksiteTabs.H;
		}
	}

	@Override
	protected net.shadowmage.ancientwarfare.core.gui.theme.Theme.Set themeSet() {
		return tabs ? net.shadowmage.ancientwarfare.core.gui.theme.Theme.relaid() : super.themeSet();
	}

	@Override
	public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
		if (tabTiles != null && WorksiteTabs.key(keyCode, modifiers, getContainer().tileEntity, tabTiles, WorksiteTabs.Tab.SIDES)) {
			return true;
		}
		return super.keyPressed(keyCode, scanCode, modifiers);
	}

	@Override
	public void initElements() {
		if (!tabs) {
			return;
		}
		tabTiles = WorksiteTabs.create(player, getContainer().tileEntity, WorksiteTabs.Tab.SIDES, () -> {}, () -> -1);
		for (int i = 0; i < tabTiles.length; i++) {
			addVanillaWidget(tabTiles[i], WorksiteTabs.tabX(i, tabTiles.length), 4);
		}
		statusStrip = new net.shadowmage.ancientwarfare.core.gui.kit.StatusStrip(1, WorksiteTabs.STRIP_Y, imageWidth - 2)
				.idle(() -> net.shadowmage.ancientwarfare.core.gui.kit.StripText.of(WorksiteTabs.name(getContainer().tileEntity, WorksiteTabs.Tab.SIDES, -1),
						net.minecraft.network.chat.Component.translatable("guistrings.automation.tab.s.sides")));
		keepElementTooltips = true;
	}

	@Override
	protected boolean onGuiCloseRequested() {
		if (tabs) {
			return super.onGuiCloseRequested(); //E or Esc closes the whole screen; the first tab is the way back
		}
		getContainer().close();
		return false;
	}

	/*
	 * One row per face of the block, always in this
	 * order (the rows came from a HashMap before and changed order between runs). Each row: the face
	 * relative to the block's front, the compass direction it points to after rotation (the same map the item handler
	 * lookup uses, TileWorksiteBoundedInventory.getInventoryMappedToFacing), and the inventory it gives, by name.
	 */
	private static final RelativeSide[] ROW_ORDER = {RelativeSide.FRONT, RelativeSide.REAR, RelativeSide.LEFT, RelativeSide.RIGHT, RelativeSide.TOP, RelativeSide.BOTTOM};

	@Override
	public void setupElements() {
		this.clearElements();
		int dy = tabs ? 28 : 0;
		if (tabs) {
			addGuiElement(new net.shadowmage.ancientwarfare.core.gui.kit.Painter((graphics, left, top, mx, my) ->
					WorksiteTabs.paintHeader(graphics, left, top, getTitle(), WorksiteTabs.selectedTile(getContainer().tileEntity, tabTiles, WorksiteTabs.Tab.SIDES), tabTiles.length)));
		}

		//another language: the first two columns are cut with "…" at their width (the whole text in the tooltip)
		Label label = new Label(8, 6 + dy, "guistrings.automation.block_side");
		label.setMaxWidth(40);
		addGuiElement(label);
		label = new Label(50, 6 + dy, "guistrings.automation.direction");
		label.setMaxWidth(48);
		addGuiElement(label);
		label = new Label(100, 6 + dy, "guistrings.automation.inventory_accessed");
		addGuiElement(label);

		int height = 18 + dy;

		SideButton sideButton;
		RelativeSide accessed;
		net.minecraft.core.Direction dir;
		for (RelativeSide side : ROW_ORDER) {
			if (!getContainer().sideMap.containsKey(side)) {
				continue;
			}
			label = new Label(8, height, side.getTranslationKey());
			label.setMaxWidth(40);
			addGuiElement(label);

			dir = RelativeSide.getMCSideToAccess(RotationType.FOUR_WAY, getContainer().tileEntity.getPrimaryFacing(), side);
			label = new Label(50, height, Direction.getDirectionFor(dir).getTranslationKey());
			label.setMaxWidth(48);
			addGuiElement(label);

			accessed = getContainer().sideMap.get(side);
			sideButton = new SideButton(100, height, side, accessed);
			addGuiElement(sideButton);

			height += 14;
		}
	}

	private class SideButton extends Button {
		final RelativeSide side;//base side
		RelativeSide selection;//accessed side

		public SideButton(int topLeftX, int topLeftY, RelativeSide side, RelativeSide selection) {
			super(topLeftX, topLeftY, 83, 12, getContainer().tileEntity.getInventoryNameKey(selection));
			addTooltip("guistrings.automation.inventory_button.tooltip");
			if (side == null) {
				throw new IllegalArgumentException("access side may not be null..");
			}
			this.side = side;
			this.selection = selection;
		}

		@Override
		protected void onPressed() {
			int ordinal = selection.ordinal();
			RelativeSide next;
			Set<RelativeSide> validSides = getContainer().tileEntity.getSideInventories().keySet();
			for (int i = 0; i < RelativeSide.values().length; i++) {
				ordinal++;
				if (ordinal >= RelativeSide.values().length) {
					ordinal = 0;
				}
				next = RelativeSide.values()[ordinal];
				if (validSides.contains(next) || next == RelativeSide.NONE) {
					selection = next;
					break;
				}
			}
			getContainer().sideMap.put(side, selection);
			setText(getContainer().tileEntity.getInventoryNameKey(selection));
			getContainer().sendSlotChange(side, selection);
		}

	}


	/* on a tabbed worksite: the block's name, the panel title and the narrator's */
	@Override
	public net.minecraft.network.chat.Component getTitle() {
		return tabs ? getContainer().tileEntity.getBlockState().getBlock().getName() : super.getTitle();
	}
}
