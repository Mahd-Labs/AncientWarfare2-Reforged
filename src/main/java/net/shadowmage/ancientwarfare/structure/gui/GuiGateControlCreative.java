package net.shadowmage.ancientwarfare.structure.gui;

import net.shadowmage.ancientwarfare.core.container.ContainerBase;
import net.shadowmage.ancientwarfare.core.gui.elements.Label;
import net.shadowmage.ancientwarfare.core.gui.elements.Text;

/* the creative gate screen: theme only (the survival screen was relaid on its own) */
public class GuiGateControlCreative extends net.shadowmage.ancientwarfare.core.gui.GuiContainerBase<net.shadowmage.ancientwarfare.structure.container.ContainerGateControl> {

	/* theme only (dark set, layout and tooltips as before): an admin or creative tool, or a picker the relaid screens open */
	@Override
	protected net.shadowmage.ancientwarfare.core.gui.theme.Theme.Set themeSet() {
		return net.shadowmage.ancientwarfare.core.gui.theme.Theme.relaid();
	}

	public GuiGateControlCreative(ContainerBase container) {
		super(container, 55 + 8 + 8, 12 + 8 + 8 + 16 + 16);
	}

	@Override
	public void initElements() {
		addGuiElement(new net.shadowmage.ancientwarfare.core.gui.elements.Button(8, 8, 55, 12, "guistrings.gate.repack") {
			@Override
			protected void onPressed() {
				getContainer().repackGate();
				closeGui();
			}
		});
		addGuiElement(new Label(8, 24, "guistrings.gate.gate_owner"));
	}

	@Override
	public void setupElements() {
		Text owner = new Text(8, 40, 55, getContainer().entity.getOwner().getName(), this) {
			@Override
			public void onTextUpdated(String oldText, String newText) {
				getContainer().updateOwner(newText);
			}
		};
		addGuiElement(owner);
	}

}
