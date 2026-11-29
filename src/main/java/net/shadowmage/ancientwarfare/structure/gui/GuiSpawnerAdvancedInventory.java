package net.shadowmage.ancientwarfare.structure.gui;

import net.shadowmage.ancientwarfare.core.container.ContainerBase;
import net.shadowmage.ancientwarfare.core.gui.GuiContainerBase;
import net.shadowmage.ancientwarfare.structure.container.ContainerSpawnerAdvancedInventoryBase;

public class GuiSpawnerAdvancedInventory extends GuiContainerBase {

	/* theme only (dark set, layout and tooltips as before): an admin or creative tool, or a picker the relaid screens open */
	@Override
	protected net.shadowmage.ancientwarfare.core.gui.theme.Theme.Set themeSet() {
		return net.shadowmage.ancientwarfare.core.gui.theme.Theme.relaid();
	}

	public GuiSpawnerAdvancedInventory(ContainerBase par1Container) {
		super(par1Container);
	}

	@Override
	public void initElements() {

	}

	@Override
	public void setupElements() {

	}

	@Override
	protected boolean onGuiCloseRequested() {
		((ContainerSpawnerAdvancedInventoryBase) menu).sendSettingsToServer();
		return true;
	}

}
