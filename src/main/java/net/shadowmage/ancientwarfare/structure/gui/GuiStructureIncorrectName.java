package net.shadowmage.ancientwarfare.structure.gui;

import net.minecraft.client.Minecraft;
import net.shadowmage.ancientwarfare.core.gui.GuiContainerBase;
import net.shadowmage.ancientwarfare.core.gui.Listener;
import net.shadowmage.ancientwarfare.core.gui.elements.Button;
import net.shadowmage.ancientwarfare.core.gui.elements.GuiElement;
import net.shadowmage.ancientwarfare.core.gui.elements.Label;

public class GuiStructureIncorrectName extends GuiContainerBase {

	/* theme only (dark set, layout and tooltips as before): an admin or creative tool, or a picker the relaid screens open */
	@Override
	protected net.shadowmage.ancientwarfare.core.gui.theme.Theme.Set themeSet() {
		return net.shadowmage.ancientwarfare.core.gui.theme.Theme.relaid();
	}

	private final GuiStructureScanner parent;

	public GuiStructureIncorrectName(GuiStructureScanner parent) {
		super(parent.getContainer(), 256, 60);
		this.parent = parent;
	}

	@Override
	public void initElements() {
		Label label = new Label(8, 8, "guistrings.invalid_name");
		addGuiElement(label);
		label = new Label(8, 18, "guistrings.please_select_valid_name");
		addGuiElement(label);

		Button button = new Button((256 - 55) / 2, 28, 55, 12, "guistrings.done");
		button.addNewListener(new Listener(Listener.MOUSE_UP) {
			@Override
			public boolean onEvent(GuiElement widget, ActivationEvent evt) {
				Minecraft.getInstance().setScreen(parent);
				return true;
			}
		});
		addGuiElement(button);
	}

	@Override
	public void setupElements() {

	}


	/* a dialog of the scanner: Escape and the inventory key go back to it, as Done does */
	@Override
	protected boolean onGuiCloseRequested() {
		Minecraft.getInstance().setScreen(parent);
		return false;
	}
}
