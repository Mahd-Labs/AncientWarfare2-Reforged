package net.shadowmage.ancientwarfare.core.gui.elements;

import net.shadowmage.ancientwarfare.core.gui.theme.Theme;
import net.minecraft.client.gui.GuiGraphics;

public class ProgressBar extends GuiElement {

	private float progress;
	boolean red;

	public ProgressBar(int topLeftX, int topLeftY, int width, int height) {
		super(topLeftX, topLeftY, width, height);
	}

	public void setRed(boolean red) {
		this.red = red;
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		if (visible) {
			Theme.blit(graphics, Theme.Sprite.BAR_TRACK, renderX, renderY, width, height);
			int width = (int) ((float) (this.width - 6) * progress);
			Theme.blit(graphics, red ? Theme.Sprite.BAR_FILL_LOW : Theme.Sprite.BAR_FILL, renderX + 3, renderY + 3, width, height - 6);
		}
	}

	public void setProgress(float percent) {
		this.progress = percent;
	}

}
