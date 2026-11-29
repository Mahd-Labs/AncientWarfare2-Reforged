package net.shadowmage.ancientwarfare.core.gui.kit;

import net.minecraft.client.gui.GuiGraphics;
import net.shadowmage.ancientwarfare.core.gui.elements.GuiElement;

/*
 * The fixed drawing of a relaid screen (headings, rules, text lines, empty-slot pictures): one element that calls the
 * screen back with the panel's top left. It has no size, so the overlap check ignores it; the screen's texts that the
 * mouse can point at give their strip text through GuiContainerBase.elementStrip.
 */
public class Painter extends GuiElement {
	@FunctionalInterface
	public interface Paint {
		void paint(GuiGraphics graphics, int left, int top, int mouseX, int mouseY);
	}

	private final Paint paint;

	public Painter(Paint paint) {
		super(0, 0, 0, 0);
		this.paint = paint;
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		if (visible) {
			paint.paint(graphics, renderX, renderY, mouseX, mouseY);
		}
	}
}
