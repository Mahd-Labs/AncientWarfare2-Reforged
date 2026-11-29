package net.shadowmage.ancientwarfare.core.gui.elements;

import net.shadowmage.ancientwarfare.core.gui.theme.Theme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.shadowmage.ancientwarfare.core.gui.GuiContainerBase.ActivationEvent;
import net.shadowmage.ancientwarfare.core.gui.Listener;
import net.shadowmage.ancientwarfare.core.interfaces.ITabCallback;

/*
 * tab element for use by CompositeTabbed.  Only has minimal self function
 *
 * @author Shadowmage
 */
public class Tab extends GuiElement {

	ITabCallback parent;
	String label;
	boolean top;

	public Tab(int topLeftX, int topLeftY, boolean top, String label, ITabCallback parentCaller) {
		super(topLeftX, topLeftY);
		this.width = Minecraft.getInstance().font.width(label) + 6;
		this.label = label;
		this.setTooltipIfFound(label);
		this.height = 14;
		this.parent = parentCaller;
		this.top = top;
		this.addNewListener(new Listener(Listener.MOUSE_UP) {
			@Override
			public boolean onEvent(GuiElement widget, ActivationEvent evt) {
				if (visible && enabled && !selected() && isMouseOverElement(evt.mx, evt.my)) {
					setSelected(true);
					playClickSound();
					if (parent != null) {
						parent.onTabSelected(Tab.this);
					}
				}
				return true;
			}
		});
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		if (visible) {
			Theme.Sprite sprite = top ? selected ? Theme.Sprite.TAB_TOP_ON : Theme.Sprite.TAB_TOP : selected ? Theme.Sprite.TAB_BOTTOM_ON : Theme.Sprite.TAB_BOTTOM;
			Theme.blit(graphics, sprite, renderX, renderY, width, 16);
			graphics.drawString(Minecraft.getInstance().font, label, renderX + 3, renderY + 4, Theme.Colour.TAB_TEXT.get(), true);
		}
	}

}
