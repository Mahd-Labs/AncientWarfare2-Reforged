package net.shadowmage.ancientwarfare.core.gui.elements;

import net.shadowmage.ancientwarfare.core.gui.theme.Theme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.language.I18n;
import net.shadowmage.ancientwarfare.core.gui.GuiContainerBase.ActivationEvent;
import net.shadowmage.ancientwarfare.core.gui.Listener;

public class Button extends GuiElement {

	private boolean pressed = false;
	protected String text;
	protected int textX;
	protected int textY;

	public Button(int topLeftX, int topLeftY, int width, int height, String text) {
		super(topLeftX, topLeftY, width, height);
		this.setText(text);
		this.setTooltipIfFound(text);
		this.addNewListener(new Listener(Listener.MOUSE_UP) {
			@Override
			public boolean onEvent(GuiElement widget, ActivationEvent evt) {
				if (pressed && enabled && visible && isMouseOverElement(evt.mx, evt.my)) {
					playClickSound();
					onPressed(evt.mButton);
				}
				pressed = false;
				return true;
			}
		});
		this.addNewListener(new Listener(Listener.MOUSE_DOWN) {
			@Override
			public boolean onEvent(GuiElement widget, ActivationEvent evt) {
				if (enabled && visible && isMouseOverElement(evt.mx, evt.my)) {
					pressed = true;
				}
				return true;
			}
		});
	}

	/*
	 * Keeps the button at this width: a longer text (another language) is cut with "…" and the whole text is added to
	 * the tooltip, instead of the button growing over its neighbours. Call after the text is set.
	 */
	public Button setMaxWidth(int maxWidth) {
		width = maxWidth;
		String cut = fitWithEllipsis(text, maxWidth - 4);
		if (!cut.equals(text)) {
			String full = text;
			this.text = cut;
			addTooltip(full);
		}
		textX = (width - Minecraft.getInstance().font.width(this.text)) / 2;
		return this;
	}

	public final void setText(String text) {
		this.text = I18n.get(text);
		int tw = Minecraft.getInstance().font.width(this.text);
		if (tw > width) {
			width = tw;
		}
		textX = (width - tw) / 2;
		textY = (height - 8) / 2;
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		if (visible) {
			boolean hovered = enabled && isMouseOverElement(mouseX, mouseY);
			Theme.Sprite sprite = !enabled ? Theme.Sprite.BUTTON_OFF : hovered ? Theme.Sprite.BUTTON_HOVER : Theme.Sprite.BUTTON;
			Theme.Colour textColour = !enabled ? Theme.Colour.BUTTON_TEXT_OFF : hovered ? Theme.Colour.BUTTON_TEXT_HOVER : Theme.Colour.BUTTON_TEXT;
			Theme.blit(graphics, sprite, renderX, renderY, width, height);
			graphics.drawString(Minecraft.getInstance().font, text, renderX + textX, renderY + textY, textColour.get(), true);
			graphics.setColor(1.f, 1.f, 1.f, 1.f);
		}
	}

	/*
	 * sub-classes may override this as an on-pressed callback
	 * method is called whenever the 'pressed' sound is played.
	 * uses built-in click listener for sound to trigger method
	 */
	protected void onPressed() {

	}

	/*
	 * Button-sensitive version of onPressed. 0 = LMB, 1 = RMB
	 * @param mButton
	 */
	protected void onPressed(int mButton) {
		onPressed(); // backwards compatibility
	}

}
