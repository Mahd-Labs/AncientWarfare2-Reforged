package net.shadowmage.ancientwarfare.core.gui.kit;

import net.minecraft.world.item.ItemStack;

/* a kit widget that shows items (GhostSlot, ItemGrid): the screen draws the hovered one's vanilla item tooltip */
public interface ItemHover {
	/* the item under the mouse, or EMPTY */
	ItemStack hoveredItem();
}
