package net.shadowmage.ancientwarfare.core.gui.elements;

import net.shadowmage.ancientwarfare.core.gui.theme.Theme;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.item.ItemStack;
import net.shadowmage.ancientwarfare.core.gui.GuiContainerBase;
import net.shadowmage.ancientwarfare.core.gui.Listener;

public abstract class ItemToggleButton extends GuiElement {
	private final ItemStack item;
	private boolean pressed = false;
	private boolean toggled = false;

	public ItemToggleButton(int topLeftX, int topLeftY, ItemStack item) {
		this(topLeftX, topLeftY, item, true);
	}

	public ItemToggleButton(int topLeftX, int topLeftY, ItemStack item, boolean canClickUntoggle) {
		super(topLeftX, topLeftY, 20, 20);
		this.item = item;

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
				if (enabled && visible && isMouseOverElement(evt.mx, evt.my) && (canClickUntoggle || !toggled)) {
					pressed = true;
					toggled = !toggled;
				}
				return true;
			}
		});
	}

	protected abstract void onPressed(int mButton);

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		if (visible) {
			Theme.Sprite sprite = Theme.Sprite.ITEM_TOGGLE;
			if (enabled) {
				if (isMouseOverElement(mouseX, mouseY)) {
					sprite = toggled ? Theme.Sprite.ITEM_TOGGLE_ON_HOVER : Theme.Sprite.ITEM_TOGGLE_HOVER;
				} else {
					sprite = toggled ? Theme.Sprite.ITEM_TOGGLE_ON : Theme.Sprite.ITEM_TOGGLE;
				}
			}
			Theme.blit(graphics, sprite, renderX, renderY, width, height);
			graphics.renderItem(item, renderX + 2, renderY + 2);
		}
	}

	public boolean isToggled() {
		return toggled;
	}

	public void setToggled(boolean toggled) {
		this.toggled = toggled;
	}
}
