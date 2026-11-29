package net.shadowmage.ancientwarfare.automation.gui;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.shadowmage.ancientwarfare.automation.container.ContainerWorksiteQuarryBounds;
import net.shadowmage.ancientwarfare.core.container.ContainerBase;
import net.shadowmage.ancientwarfare.core.gui.GuiContainerBase;
import net.shadowmage.ancientwarfare.core.gui.elements.Stepper;
import net.shadowmage.ancientwarfare.core.gui.kit.Kit;
import net.shadowmage.ancientwarfare.core.gui.kit.Painter;
import net.shadowmage.ancientwarfare.core.gui.kit.StatusStrip;
import net.shadowmage.ancientwarfare.core.gui.kit.StripText;
import net.shadowmage.ancientwarfare.core.gui.kit.Tile;
import net.shadowmage.ancientwarfare.core.gui.theme.Theme;

/*
 * The quarry's Depth tab: how far below its own y the quarry digs, 1 to the world
 * bottom (1, shift 8, ctrl to the ends, wheel 1). Saved on close, as before, and before a tab switch; the close re-runs
 * the bounds.
 */
public class GuiWorksiteQuarryBounds extends GuiContainerBase<ContainerWorksiteQuarryBounds> {
	private Tile[] tabTiles;
	private Stepper down;
	private boolean boundsAdjusted = false;

	public GuiWorksiteQuarryBounds(ContainerBase par1Container) {
		super(par1Container, WorksiteTabs.W, WorksiteTabs.H);
	}

	@Override
	protected Theme.Set themeSet() {
		return Theme.relaid();
	}

	@Override
	public Component getTitle() {
		return getContainer().tileEntity.getBlockState().getBlock().getName();
	}

	/* the most it can dig: from its y down to one above the world bottom */
	private int bottom() {
		return Math.max(1, getContainer().getY() - 1 - getContainer().tileEntity.getLevel().getMinBuildHeight());
	}

	private void save() {
		getContainer().sendSettingsToServer();
		getContainer().onClose(boundsAdjusted);
		boundsAdjusted = false;
	}

	@Override
	public void initElements() {
		addGuiElement(new Painter(this::paint));
		tabTiles = WorksiteTabs.create(player, getContainer().tileEntity, WorksiteTabs.Tab.EXTRA, this::save, () -> -1);
		for (int i = 0; i < tabTiles.length; i++) {
			addVanillaWidget(tabTiles[i], WorksiteTabs.tabX(i, tabTiles.length), 4);
		}
		down = new Stepper(Component.translatable("guistrings.automation.dp.down"), 40, 1, bottom(), getContainer().maxHeight, v -> {
			getContainer().maxHeight = v;
			boundsAdjusted = true;
		}).stripMode(14, () -> StripText.of(Component.translatable("guistrings.automation.dp.s.down", getContainer().maxHeight),
				Component.translatable("guistrings.automation.dp.s.steps"))).steps(1, 8)
				.setLimitReasons("guistrings.automation.dp.s.min", "guistrings.automation.dp.s.max");
		addVanillaWidget(down, 44, 42);
		statusStrip = new StatusStrip(1, WorksiteTabs.STRIP_Y, imageWidth - 2).idle(() -> StripText.of(
				WorksiteTabs.name(getContainer().tileEntity, WorksiteTabs.Tab.EXTRA, -1), Component.translatable("guistrings.automation.bd.s.saved")));
	}

	@Override
	public void setupElements() {
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTicks) {
		if (down != null) {
			down.setRange(1, bottom());
			down.setValue(getContainer().maxHeight);
		}
		super.render(graphics, mouseX, mouseY, partialTicks);
	}

	private void paint(GuiGraphics graphics, int left, int top, int mouseX, int mouseY) {
		WorksiteTabs.paintHeader(graphics, left, top, getTitle(), WorksiteTabs.selectedTile(getContainer().tileEntity, tabTiles, WorksiteTabs.Tab.EXTRA), tabTiles.length);
		Kit.heading(graphics, Component.translatable("guistrings.automation.dp.heading"), left + 8, top + 30, 176);
		int sec = Theme.Colour.KIT_SEC.get();
		graphics.drawString(font, Component.translatable("guistrings.automation.dp.down"), left + 8, top + 46, sec, false);
		Kit.text(graphics, Component.translatable("guistrings.automation.dp.unit"), left + 116, top + 46, 60, sec, false);
		int y = getContainer().getY();
		Kit.text(graphics, Component.translatable("guistrings.automation.dp.range", y, y - getContainer().maxHeight), left + 8, top + 64, 176, Theme.Colour.KIT_HINT.get(), false);
	}

	@Override
	public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
		if (tabTiles != null && WorksiteTabs.key(keyCode, modifiers, getContainer().tileEntity, tabTiles, WorksiteTabs.Tab.EXTRA)) {
			return true;
		}
		return super.keyPressed(keyCode, scanCode, modifiers);
	}

	/* E or Esc: saved, the bounds re-run, and the whole screen closes */
	@Override
	protected boolean onGuiCloseRequested() {
		save();
		return super.onGuiCloseRequested();
	}
}
