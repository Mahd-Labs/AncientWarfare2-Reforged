package net.shadowmage.ancientwarfare.core.gui.kit;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.shadowmage.ancientwarfare.core.gui.theme.Theme;

import javax.annotation.Nullable;
import java.util.List;
import java.util.function.Supplier;

/*
 * The status strip of a relaid screen: the full panel width minus 1 px each side, 20 px
 * tall, a rule on top. Line 1 at +3 (TXT, or REFUSE for a reason), line 2 at +12 (HINT). It shows what the control
 * under the mouse (or with keyboard focus) does, the text of a hovered slot, or the screen's idle text. Element tooltips
 * are off on these screens; the strip replaces them.
 * A refusal from the server (flash) shows in REFUSE for 3 s, or until the mouse goes to another control.
 * A strip tooltip (tooltip(...)) is the one tooltip kept on purpose: long explanations that do not fit (a worksite's
 * status), shown while the mouse is on the strip itself.
 */
public class StatusStrip {
	public static final int HEIGHT = 20;
	private static final long FLASH_MS = 3000;

	private final int x;
	private final int y;
	private final int w;
	private Supplier<StripText> idle = () -> null;
	private Supplier<List<Component>> tooltip = () -> null;
	@Nullable
	private Component flash;
	private long flashUntil;
	@Nullable
	private Object flashOwner;
	@Nullable
	private StripText shown;

	/* x, y, w relative to the panel's top left */
	public StatusStrip(int x, int y, int w) {
		this.x = x;
		this.y = y;
		this.w = w;
	}

	public StatusStrip idle(Supplier<StripText> idle) {
		this.idle = idle;
		return this;
	}

	public StatusStrip tooltip(Supplier<List<Component>> tooltip) {
		this.tooltip = tooltip;
		return this;
	}

	public StripText idleText() {
		return idle.get();
	}

	/* the server refused what owner (the control under the mouse) asked for: show why */
	public void flash(Component reason, @Nullable Object owner) {
		this.flash = reason;
		this.flashOwner = owner;
		this.flashUntil = System.currentTimeMillis() + FLASH_MS;
	}

	public boolean isOver(double mouseX, double mouseY, int left, int top) {
		return mouseX >= left + x && mouseX < left + x + w && mouseY >= top + y && mouseY < top + y + HEIGHT;
	}

	@Nullable
	public List<Component> tooltipLines() {
		return tooltip.get();
	}

	/* hovered: the text of the control or slot under the mouse (null: idle); owner: that control, for the flash */
	public void render(GuiGraphics graphics, int left, int top, @Nullable StripText hovered, @Nullable Object owner) {
		int sx = left + x;
		int sy = top + y;
		graphics.fill(sx, sy, sx + w, sy + HEIGHT, Theme.Colour.KIT_STRIP.get());
		Kit.rule(graphics, sx, sy, w);
		StripText text = hovered != null ? hovered : idle.get();
		if (flash != null && (System.currentTimeMillis() > flashUntil || owner != flashOwner)) {
			flash = null;
		}
		if (flash != null) {
			text = new StripText(flash, text == null ? null : text.line2(), true);
		}
		shown = text;
		if (text == null) {
			return;
		}
		if (text.line1() != null) {
			int colour = text.refuse() ? Theme.Colour.KIT_REFUSE.get() : Kit.dark() ? Theme.Colour.KIT_TXT.get() : Theme.Colour.KIT_BODY.get();
			Kit.text(graphics, text.line1(), sx + 2, sy + 3, w - 4, colour, Kit.dark());
		}
		if (text.line2() != null) {
			Kit.text(graphics, text.line2(), sx + 2, sy + 12, w - 4, Theme.Colour.KIT_HINT.get(), false);
		}
	}

	/* checks (showcase GUI pass): the room of a strip line */
	public int roomForChecks() {
		return w - 4;
	}

	/* checks: what the strip showed last */
	@Nullable
	public StripText shownForChecks() {
		return shown;
	}
}
