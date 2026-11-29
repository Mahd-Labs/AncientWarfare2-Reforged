package net.shadowmage.ancientwarfare.core.gui.kit;

import javax.annotation.Nullable;
import java.util.List;

/*
 * A control of a relaid screen that has texts for the status strip while the mouse is on it or it has keyboard focus.
 */
public interface StripSource {
	/* the strip text for the mouse at this position (a control may have parts), or null for none */
	@Nullable
	StripText stripText(double mouseX, double mouseY);

	/* checks (showcase GUI pass): every strip text this control can show now, for the format and width checks */
	List<StripText> stripTextsForChecks();
}
