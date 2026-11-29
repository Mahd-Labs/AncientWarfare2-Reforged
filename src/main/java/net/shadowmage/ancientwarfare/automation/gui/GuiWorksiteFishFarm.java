package net.shadowmage.ancientwarfare.automation.gui;

import net.shadowmage.ancientwarfare.core.container.ContainerBase;

public class GuiWorksiteFishFarm extends GuiWorksiteBase {

	public GuiWorksiteFishFarm(ContainerBase par1Container) {
		super(par1Container);
	}

	@Override
	public void initElements() {
		if (tabs()) {
			initTabbed();
			return;
		}
		addLabels();
		addSideSelectButton();
		addBoundsAdjustButton();
		addAltControlsButton();
	}

	@Override
	public void setupElements() {
		if (!tabs()) {
			updateStatusLine();
		}

	}


	/* no slots under Output: one line pointing to the Catch tab */
	@Override
	protected net.minecraft.network.chat.Component row2Hint() {
		return net.minecraft.network.chat.Component.translatable("guistrings.automation.ws.fish_hint");
	}
}
