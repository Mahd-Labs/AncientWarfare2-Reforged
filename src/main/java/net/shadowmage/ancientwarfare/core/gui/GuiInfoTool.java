package net.shadowmage.ancientwarfare.core.gui;

import net.minecraft.client.resources.language.I18n;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.shadowmage.ancientwarfare.core.container.ContainerBase;
import net.shadowmage.ancientwarfare.core.container.ContainerInfoTool;
import net.shadowmage.ancientwarfare.core.gui.elements.Label;

public class GuiInfoTool extends GuiContainerBase<ContainerInfoTool> {

	/* theme only (dark set, layout and tooltips as before): an admin or creative tool, or a picker the relaid screens open */
	@Override
	protected net.shadowmage.ancientwarfare.core.gui.theme.Theme.Set themeSet() {
		return net.shadowmage.ancientwarfare.core.gui.theme.Theme.relaid();
	}
	public GuiInfoTool(ContainerBase container) {
		super(container, 176, 90);
	}

	@Override
	public void initElements() {
		addGuiElement(new Label(2, -10, I18n.get("guistrings.info_tool.click_to_print_stack_info")));
	}

	@Override
	public void setupElements() {
		//noop
	}

	@Override
	protected void slotClicked(Slot slotIn, int slotId, int mouseButton, ClickType type) {
		getContainer().printItemInfo(slotId);
	}
}
