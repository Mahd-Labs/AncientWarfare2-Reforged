package net.shadowmage.ancientwarfare.core.gui.elements;

import net.shadowmage.ancientwarfare.core.gui.theme.Theme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.FormattedText;

public class Label extends GuiElement {

	private String text;
	private boolean renderCentered = false;
	//null: the theme's label colour (dark on the light panel, light on the dark one)
	private Integer color = null;
	private boolean renderShadow;

	public Label(int topLeftX, int topLeftY, String text) {
		super(topLeftX, topLeftY);
		setText(text);
	}

	/*
	 * Progression redesign fix: a label that shows the text exactly as given: no translation, no tooltip
	 * lookup. Used for tooltip lines, which are translated text already (and may hold "%").
	 */
	public static Label literal(int topLeftX, int topLeftY, String text) {
		Label label = new Label(topLeftX, topLeftY, "");
		label.text = text == null ? "" : text;
		label.width = Minecraft.getInstance().font.width(label.text);
		return label;
	}

	public Label setRenderCentered() {
		this.renderCentered = true;
		return this;
	}

	public Label setColor(int color) {
		this.color = color;
		return this;
	}

	public Label setShadow(boolean renderShadow) {
		this.renderShadow = renderShadow;
		return this;
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		if (visible) {
			if (renderCentered) {
				drawText(graphics, width / 2);
			} else {
				drawText(graphics, 0);
			}
		}
	}

	private void drawText(GuiGraphics graphics, int offset) {
		if (width < Minecraft.getInstance().font.width(text)) {
			graphics.drawWordWrap(Minecraft.getInstance().font, FormattedText.of(text), renderX - offset, renderY, width, colour());
		} else {
			graphics.drawString(Minecraft.getInstance().font, text, renderX - offset, renderY, colour(), renderShadow);
		}
	}

	/*
	 * Keeps the label within maxWidth: a longer text (another language) is cut with "…" and the whole text is added to
	 * the tooltip. Call after the text is set.
	 */
	public Label setMaxWidth(int maxWidth) {
		String cut = fitWithEllipsis(text, maxWidth);
		if (!cut.equals(text)) {
			String full = text;
			this.text = cut;
			this.width = Minecraft.getInstance().font.width(cut);
			addTooltip(full);
		}
		return this;
	}

	private int colour() {
		return color != null ? color : Theme.Colour.LABEL.get();
	}

	public void setText(String text) {
		if (text == null)
			text = "";
		//a lang key is translated; any other text is shown as it is (I18n.get on text holding "%" gives "Format error")
		this.text = I18n.exists(text) ? I18n.get(text) : text;
		this.setTooltipIfFound(text);
		this.width = Minecraft.getInstance().font.width(this.text);
		this.height = 8;
	}

	public String getText() {
		return text;
	}

}
