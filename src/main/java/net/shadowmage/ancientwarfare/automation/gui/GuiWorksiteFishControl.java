package net.shadowmage.ancientwarfare.automation.gui;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.shadowmage.ancientwarfare.automation.container.ContainerWorksiteFishControl;
import net.shadowmage.ancientwarfare.core.container.ContainerBase;
import net.shadowmage.ancientwarfare.core.gui.GuiContainerBase;
import net.shadowmage.ancientwarfare.core.gui.kit.Kit;
import net.shadowmage.ancientwarfare.core.gui.kit.Painter;
import net.shadowmage.ancientwarfare.core.gui.kit.StatusStrip;
import net.shadowmage.ancientwarfare.core.gui.kit.StripText;
import net.shadowmage.ancientwarfare.core.gui.kit.Tile;
import net.shadowmage.ancientwarfare.core.gui.theme.Theme;

/*
 * The fish farm's Catch tab: fishing loot (the vanilla fishing table) and ink sacs,
 * two toggle tiles; with both on each catch is one or the other; both off catches nothing. Saved at once on each click,
 * as before.
 */
public class GuiWorksiteFishControl extends GuiContainerBase<ContainerWorksiteFishControl> {
	private Tile[] tabTiles;

	public GuiWorksiteFishControl(ContainerBase par1Container) {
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

	private Component line2() {
		ContainerWorksiteFishControl c = getContainer();
		return Component.translatable(c.harvestFish && c.harvestInk ? "guistrings.automation.ct.s.both" : "guistrings.automation.ct.s.saved");
	}

	@Override
	public void initElements() {
		addGuiElement(new Painter(this::paint));
		tabTiles = WorksiteTabs.create(player, getContainer().tileEntity, WorksiteTabs.Tab.EXTRA, () -> getContainer().sendSettingsToServer(), () -> -1);
		for (int i = 0; i < tabTiles.length; i++) {
			addVanillaWidget(tabTiles[i], WorksiteTabs.tabX(i, tabTiles.length), 4);
		}
		ContainerWorksiteFishControl c = getContainer();
		addVanillaWidget(new Tile(176, 16, Component.empty(), b -> {
			c.harvestFish = !c.harvestFish;
			c.sendSettingsToServer();
		}).icon(new ItemStack(Items.FISHING_ROD)).selected(() -> c.harvestFish)
				.text(() -> Component.translatable(c.harvestFish ? "guistrings.automation.ct.fish_on" : "guistrings.automation.ct.fish_off"))
				.strip(() -> StripText.of(Component.translatable("guistrings.automation.ct.s.fish"), line2())), 8, 42);
		addVanillaWidget(new Tile(176, 16, Component.empty(), b -> {
			c.harvestInk = !c.harvestInk;
			c.sendSettingsToServer();
		}).icon(new ItemStack(Items.INK_SAC)).selected(() -> c.harvestInk)
				.text(() -> Component.translatable(c.harvestInk ? "guistrings.automation.ct.ink_on" : "guistrings.automation.ct.ink_off"))
				.strip(() -> StripText.of(Component.translatable("guistrings.automation.ct.s.ink"), line2())), 8, 62);
		statusStrip = new StatusStrip(1, WorksiteTabs.STRIP_Y, imageWidth - 2).idle(() -> StripText.of(
				WorksiteTabs.name(getContainer().tileEntity, WorksiteTabs.Tab.EXTRA, -1), Component.translatable("guistrings.automation.ct.s.saved")));
	}

	@Override
	public void setupElements() {
	}

	private void paint(GuiGraphics graphics, int left, int top, int mouseX, int mouseY) {
		WorksiteTabs.paintHeader(graphics, left, top, getTitle(), WorksiteTabs.selectedTile(getContainer().tileEntity, tabTiles, WorksiteTabs.Tab.EXTRA), tabTiles.length);
		Kit.heading(graphics, Component.translatable("guistrings.automation.ct.heading"), left + 8, top + 30, 176);
		boolean none = !getContainer().harvestFish && !getContainer().harvestInk;
		Kit.text(graphics, Component.translatable(none ? "guistrings.automation.ct.none" : "guistrings.automation.ct.hint"), left + 8, top + 86, 176,
				none ? Theme.Colour.KIT_REFUSE.get() : Theme.Colour.KIT_HINT.get(), false);
	}

	@Override
	public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
		if (tabTiles != null && WorksiteTabs.key(keyCode, modifiers, getContainer().tileEntity, tabTiles, WorksiteTabs.Tab.EXTRA)) {
			return true;
		}
		return super.keyPressed(keyCode, scanCode, modifiers);
	}

	/* E or Esc: saved (it is already), and the whole screen closes */
	@Override
	protected boolean onGuiCloseRequested() {
		getContainer().sendSettingsToServer();
		return super.onGuiCloseRequested();
	}
}
