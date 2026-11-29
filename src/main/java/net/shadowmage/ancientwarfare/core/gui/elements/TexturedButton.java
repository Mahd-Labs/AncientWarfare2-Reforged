package net.shadowmage.ancientwarfare.core.gui.elements;

import net.shadowmage.ancientwarfare.core.gui.theme.Theme;
import net.minecraft.client.gui.GuiGraphics;
import net.shadowmage.ancientwarfare.core.gui.GuiContainerBase;
import net.shadowmage.ancientwarfare.core.gui.Listener;

public class TexturedButton extends GuiElement {
	private final TextureSet textureSet;
	private boolean pressed = false;

	public TexturedButton(int topLeftX, int topLeftY, TextureSet textureSet) {
		super(topLeftX, topLeftY, textureSet.getWidth(), textureSet.getHeight());
		this.textureSet = textureSet;
		this.addNewListener(new Listener(Listener.MOUSE_UP) {
			@Override
			public boolean onEvent(GuiElement widget, GuiContainerBase.ActivationEvent evt) {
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
			public boolean onEvent(GuiElement widget, GuiContainerBase.ActivationEvent evt) {
				if (enabled && visible && isMouseOverElement(evt.mx, evt.my)) {
					pressed = true;
				}
				return true;
			}
		});
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		if (visible) {
			boolean mouseOver = isMouseOverElement(mouseX, mouseY);
			Theme.Sprite sprite = enabled ? mouseOver ? textureSet.getHighlighted() : textureSet.getEnabled() : textureSet.getDisabled();
			Theme.blit(graphics, sprite, renderX, renderY, width, height);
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

	public enum TextureSet {
		LEFT_ARROW(Theme.Sprite.ARROW_LEFT_OFF, Theme.Sprite.ARROW_LEFT, Theme.Sprite.ARROW_LEFT_HOVER, 10, 16),
		RIGHT_ARROW(Theme.Sprite.ARROW_RIGHT_OFF, Theme.Sprite.ARROW_RIGHT, Theme.Sprite.ARROW_RIGHT_HOVER, 10, 16);

		public Theme.Sprite getDisabled() {
			return disabled;
		}

		public Theme.Sprite getEnabled() {
			return enabled;
		}

		public Theme.Sprite getHighlighted() {
			return highlighted;
		}

		private final Theme.Sprite disabled;
		private final Theme.Sprite enabled;
		private final Theme.Sprite highlighted;

		public int getWidth() {
			return width;
		}

		public int getHeight() {
			return height;
		}

		private final int width;
		private final int height;

		TextureSet(Theme.Sprite disabled, Theme.Sprite enabled, Theme.Sprite highlighted, int width, int height) {
			this.disabled = disabled;
			this.enabled = enabled;
			this.highlighted = highlighted;
			this.width = width;
			this.height = height;
		}
	}
}
