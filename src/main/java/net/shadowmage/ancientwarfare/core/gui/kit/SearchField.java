package net.shadowmage.ancientwarfare.core.gui.kit;

import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

/*
 * The kit's search field: an EditBox that a right click empties and gives the keyboard to, as the search fields of the
 * common item list mods do. The text is emptied with setValue, so the responder and everything that reads the value see
 * the empty search at once, the same as when it is deleted by hand. Ordinary name and number fields stay plain EditBoxes
 * (or ValueFields) and keep their text on a right click.
 */
public class SearchField extends EditBox {

	public SearchField(int width, int height, Component name) {
		super(Kit.font(), 0, 0, width, height, name);
	}

	@Override
	public boolean mouseClicked(double mouseX, double mouseY, int button) {
		if (button == GLFW.GLFW_MOUSE_BUTTON_RIGHT && active && visible && isMouseOver(mouseX, mouseY)) {
			clearSearch();
			return true; //the screen focuses the widget that took the click
		}
		return super.mouseClicked(mouseX, mouseY, button);
	}

	/* empties the search and takes the keyboard */
	public void clearSearch() {
		setValue("");
		setFocused(true);
	}
}
