package net.shadowmage.ancientwarfare.npc.gui;

import net.minecraft.client.Minecraft;
import net.shadowmage.ancientwarfare.core.gui.GuiContainerBase;
import net.shadowmage.ancientwarfare.core.gui.elements.Button;
import net.shadowmage.ancientwarfare.core.gui.elements.Checkbox;
import net.shadowmage.ancientwarfare.core.gui.elements.Label;
import net.shadowmage.ancientwarfare.core.gui.elements.Text;

public class GuiTradeTemplateSave extends GuiContainerBase {

	/* theme only (dark set, layout and tooltips as before): an admin or creative tool, or a picker the relaid screens open */
	@Override
	protected net.shadowmage.ancientwarfare.core.gui.theme.Theme.Set themeSet() {
		return net.shadowmage.ancientwarfare.core.gui.theme.Theme.relaid();
	}
	private final GuiNpcFactionTradeSetup parent;
	private Label statusMessage;
	private int statusTicks = 0;

	public GuiTradeTemplateSave(GuiNpcFactionTradeSetup parent) {
		super(parent.getContainer(), 320, 240);
		this.parent = parent;
	}

	@Override
	public void initElements() {
		addGuiElement(new Label(6, 6, "guistrings.template_name"));
		Text templateName = new Text(80, 4, 60, "", this);
		addGuiElement(templateName);
		Checkbox factionSpecific = new Checkbox(145, 4, 12, 12, "guistrings.template_faction_specific");
		addGuiElement(factionSpecific);
		addGuiElement(new Button(6, 18, 100, 12, "guistrings.save_template") {
			@Override
			protected void onPressed() {
				parent.getContainer().saveTradeTemplate(templateName.getText(), factionSpecific.checked());
				statusMessage.setText("Template Saved");
				statusTicks = 60;
				super.onPressed();
			}
		});
		statusMessage = new Label(110, 18, "");
		addGuiElement(statusMessage);
	}

	@Override
	protected void containerTick() {
		super.containerTick();
		if (statusTicks > 0) {
			statusTicks--;
		}
		statusMessage.setVisible(statusTicks > 0);
	}

	@Override
	public void setupElements() {
		//noop
	}

	@Override
	protected boolean onGuiCloseRequested() {
		Minecraft.getInstance().setScreen(parent);
		return false;
	}
}
