package net.shadowmage.ancientwarfare.core.gui.elements;

import net.minecraft.client.gui.GuiGraphics;

import java.util.ArrayList;
import java.util.List;

/*
 * Port note: renderTooltip takes the GuiGraphics as first parameter. The tooltip is drawn at z + 400 (the offset
 * vanilla tooltips use) so that it stays above item models, which 1.12 achieved by disabling the depth test.
 */
public class Tooltip {

	private List<GuiElement> children = new ArrayList<>();
	int width, height;

	/*
	 * actual size of the tooltip is width+8, height+8 (it draws some borders around the internals)
	 */
	public Tooltip(int width, int height) {
		this.width = width;
		this.height = height;
	}

	/* checks (showcase GUI pass): the text of the tooltip's label lines */
	public List<String> getTextLinesForChecks() {
		List<String> lines = new ArrayList<>();
		for (GuiElement child : children) {
			if (child instanceof Label label) {
				lines.add(label.getText());
			}
		}
		return lines;
	}

	public void renderTooltip(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		//kept inside the screen, in gui units (1.12 compared against the window size in real pixels, so above gui scale 1
		//a tooltip near the right edge ran off the screen): right of the cursor, else left of it, else at the left edge
		int screenWidth = graphics.guiWidth();
		int screenHeight = graphics.guiHeight();
		if (mouseX + 12 + this.width + 4 > screenWidth) {
			mouseX = mouseX - 16 - this.width;
		} else {
			mouseX += 12;
		}
		mouseX = Math.max(4, mouseX);
		if (mouseY + this.height + 6 > screenHeight) {
			mouseY = screenHeight - this.height - 6;
		}
		mouseY = Math.max(4, mouseY);

		graphics.enableScissor(mouseX - 4, mouseY - 4, mouseX - 4 + this.width + 8, mouseY - 4 + this.height + 8);

		for (GuiElement element : this.children) {
			element.updateGuiPosition(mouseX, mouseY);
		}

		graphics.pose().pushPose();
		graphics.pose().translate(0, 0, 400);
		drawBackground(graphics, mouseX, mouseY);

		//the tooltip is dark in both sprite sets: its lines are light, not the panel's label colour
		boolean labelsBefore = net.shadowmage.ancientwarfare.core.gui.theme.Theme.setLabelsOverDark(true);
		for (GuiElement element : this.children) {
			element.render(graphics, -1000, -1000, partialTick);
		}
		net.shadowmage.ancientwarfare.core.gui.theme.Theme.setLabelsOverDark(labelsBefore);
		graphics.pose().popPose();
		graphics.disableScissor();
	}

	public final void addTooltipElement(GuiElement element) {
		if (this.width < element.width) {
			this.width = element.width + 2;
		}
		if (this.height < element.height) {
			this.height = element.height + 2;
		}
		this.children.add(element);
	}

	private void drawBackground(GuiGraphics graphics, int mouseX, int mouseY) {
		int color1 = -267386864;
		this.drawGradientRect(graphics, mouseX - 3, mouseY - 4, mouseX + this.width + 3, mouseY - 3, color1, color1);
		this.drawGradientRect(graphics, mouseX - 3, mouseY + this.height + 3, mouseX + this.width + 3, mouseY + this.height + 4, color1, color1);
		this.drawGradientRect(graphics, mouseX - 3, mouseY - 3, mouseX + this.width + 3, mouseY + this.height + 3, color1, color1);
		this.drawGradientRect(graphics, mouseX - 4, mouseY - 3, mouseX - 3, mouseY + this.height + 3, color1, color1);
		this.drawGradientRect(graphics, mouseX + this.width + 3, mouseY - 3, mouseX + this.width + 4, mouseY + this.height + 3, color1, color1);
		int color2 = 1347420415;
		int color3 = (color2 & 16711422) >> 1 | color2 & -16777216;
		this.drawGradientRect(graphics, mouseX - 3, mouseY - 3 + 1, mouseX - 3 + 1, mouseY + this.height + 3 - 1, color2, color3);
		this.drawGradientRect(graphics, mouseX + this.width + 2, mouseY - 3 + 1, mouseX + this.width + 3, mouseY + this.height + 3 - 1, color2, color3);
		this.drawGradientRect(graphics, mouseX - 3, mouseY - 3, mouseX + this.width + 3, mouseY - 3 + 1, color2, color2);
		this.drawGradientRect(graphics, mouseX - 3, mouseY + this.height + 2, mouseX + this.width + 3, mouseY + this.height + 3, color3, color3);
	}

	private void drawGradientRect(GuiGraphics graphics, int par1, int par2, int par3, int par4, int par5, int par6) {
		graphics.fillGradient(par1, par2, par3, par4, par5, par6);
	}

}
