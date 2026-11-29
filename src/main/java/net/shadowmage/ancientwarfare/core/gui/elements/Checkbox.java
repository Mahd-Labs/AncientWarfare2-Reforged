package net.shadowmage.ancientwarfare.core.gui.elements;

import net.shadowmage.ancientwarfare.core.gui.theme.Theme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.language.I18n;
import net.shadowmage.ancientwarfare.core.gui.GuiContainerBase.ActivationEvent;
import net.shadowmage.ancientwarfare.core.gui.Listener;

/*
 * Simple checkbox w/ label;<br><br>
 * <p/>
 * Inner classes can override the onToggled() method instead of adding a mouse-event listener.<br>
 * <p/>
 * Or, you may add listeners.<br>
 * Either onToggled() or listeners will be called _after_ the internal state
 * has been toggled, so when querying toggled/checked state, you will get the NEW state.<br><br>
 * <p/>
 * 12x12 is the minimum supported size.<br>
 * 16x16 is the preferred size.<br>
 * 40x40 is the maximum supported size due to textures/rendering.  Functionality will
 * work at larger sizes, but it will not render properly
 *
 * @author Shadowmage
 */
public class Checkbox extends GuiElement {

	private boolean pressed = false;
	private boolean checked = false;
	protected String label;

	/*
	 * @param label (optional -- use null for none)
	 */
	public Checkbox(int topLeftX, int topLeftY, int width, int height, String label) {
		super(topLeftX, topLeftY, width, height);
		this.label = I18n.get(label);
		this.setTooltipIfFound(label);
		this.addNewListener(new Listener(Listener.MOUSE_UP) {
			@Override
			public boolean onEvent(GuiElement widget, ActivationEvent evt) {
				if (pressed && visible && enabled && isMouseOverElement(evt.mx, evt.my)) {
					playClickSound();
					checked = !checked;
					onToggled();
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

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		if (visible) {
			boolean hovered = enabled && isMouseOverElement(mouseX, mouseY);
			Theme.Sprite sprite = checked ? hovered ? Theme.Sprite.CHECKBOX_ON_HOVER : Theme.Sprite.CHECKBOX_ON : hovered ? Theme.Sprite.CHECKBOX_HOVER : Theme.Sprite.CHECKBOX;
			Theme.blit(graphics, sprite, renderX, renderY, width, height);

			if (label != null) {
				int v = (height - 8) / 2;
				graphics.drawString(Minecraft.getInstance().font, label, renderX + width + 2, renderY + v, (enabled ? Theme.Colour.LABEL : Theme.Colour.BUTTON_TEXT_OFF).get(), false);
			}
		}
	}

	/*
	 * Anonymous classes can override this for an easy-access toggled-listener for this element
	 */
	public void onToggled() {

	}

	public void setChecked(boolean val) {
		this.checked = val;
	}

	public boolean checked() {
		return checked;
	}

}
