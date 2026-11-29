package net.shadowmage.ancientwarfare.core.gui.kit;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.item.ItemStack;
import net.shadowmage.ancientwarfare.core.gui.theme.Theme;

/*
 * Drawing helpers of the relaid screens: panel, wells, section headings,
 * rules, greyed icons, text cut to its room. Colours come from Theme.Colour KIT_* in the screen's set: dark, or light
 * for the "classic" option, which uses vanilla's sprites instead of the flat fills.
 */
public final class Kit {
	private Kit() {}

	public static Font font() {
		return Minecraft.getInstance().font;
	}

	public static boolean dark() {
		return Theme.current() == Theme.Set.DARK;
	}

	/* the panel: the flat dark fill with its 1 px line, or the vanilla-looking light panel */
	public static void panel(GuiGraphics graphics, int x, int y, int w, int h) {
		if (dark()) {
			graphics.fill(x, y, x + w, y + h, Theme.Colour.PANEL.dark());
			graphics.renderOutline(x, y, w, h, Theme.Colour.PANEL_LINE.dark());
		} else {
			Theme.blit(graphics, Theme.Sprite.PANEL, x, y, w, h);
		}
	}

	/* a well: behind a slot, a text field or a stepper value */
	public static void well(GuiGraphics graphics, int x, int y, int w, int h) {
		if (dark()) {
			graphics.fill(x, y, x + w, y + h, Theme.Colour.KIT_WELL.get());
			graphics.renderOutline(x, y, w, h, Theme.Colour.KIT_WELL_LINE.get());
		} else {
			Theme.blit(graphics, Theme.Sprite.SLOT, x, y, w, h);
		}
	}

	/* a 1 px horizontal rule */
	public static void rule(GuiGraphics graphics, int x, int y, int w) {
		graphics.fill(x, y, x + w, y + 1, Theme.Colour.KIT_RULE.get());
	}

	/* a section heading: bold HEAD text, then a rule to the end of its room */
	public static void heading(GuiGraphics graphics, Component text, int x, int y, int w) {
		Component bold = bold(text);
		String cut = cut(bold, w);
		graphics.drawString(font(), Component.literal(cut).withStyle(s -> s.withBold(true)), x, y, Theme.Colour.KIT_HEAD.get(), false);
		int end = x + font().width(Component.literal(cut).withStyle(s -> s.withBold(true))) + 4;
		if (end < x + w) {
			rule(graphics, end, y + 4, x + w - end);
		}
	}

	/* the small screens' header: an icon at 4, 4, the title at 24, 8 (room = panel width - 30) and a rule at 22 */
	public static void header(GuiGraphics graphics, int left, int top, int width, net.minecraft.world.item.ItemStack icon, Component title) {
		icon(graphics, icon, left + 4, top + 4, false);
		title(graphics, title, left + 24, top + 8, width - 30, Theme.Colour.KIT_TITLE.get(), false);
		rule(graphics, left + 4, top + 22, width - 8);
	}

	public static MutableComponent bold(Component text) {
		return text.copy().withStyle(s -> s.withBold(true));
	}

	/* checks (showcase GUI pass only, null otherwise): every text cut since the last subject, with its room */
	@javax.annotation.Nullable
	public static java.util.Set<String> cutsForChecks;

	/* the text as it fits its room: cut with "…" when it does not */
	public static String cut(Component text, int room) {
		String plain = text.getString();
		Font font = font();
		if (font.width(text) <= room) {
			return plain;
		}
		if (cutsForChecks != null) {
			cutsForChecks.add(plain + " (" + font.width(text) + " in " + room + ")");
		}
		boolean bold = text.getStyle().isBold();
		int ellipsis = font.width("…") + (bold ? 1 : 0);
		//one pass over the text (it ran every frame, one character and one width at a time)
		String part = font.substrByWidth(Component.literal(plain).withStyle(text.getStyle()), Math.max(0, room - ellipsis)).getString();
		return part + "…";
	}

	public static boolean fits(Component text, int room) {
		return font().width(text) <= room;
	}

	/* text in its room, cut with "…" when needed; returns true when it was cut */
	public static boolean text(GuiGraphics graphics, Component text, int x, int y, int room, int colour, boolean shadow) {
		String cut = cut(text, room);
		graphics.drawString(font(), Component.literal(cut).withStyle(text.getStyle()), x, y, colour, shadow);
		return !cut.equals(text.getString());
	}

	/*
	 * a screen title: bold when it fits, else plain, else plain cut with "…"; right-aligned to
	 * x when right is set, else from x
	 */
	public static void title(GuiGraphics graphics, Component text, int x, int y, int room, int colour, boolean right) {
		Component bold = bold(text);
		Component shown;
		if (fits(bold, room)) {
			shown = bold;
		} else {
			Component plain = text.copy().withStyle(st -> st.withBold(false));
			shown = Component.literal(cut(plain, room)).withStyle(st -> st.withBold(false));
		}
		int at = right ? x - font().width(shown) : x;
		graphics.drawString(font(), shown, at, y, colour, false);
	}

	/* text right-aligned to rightEdge */
	public static void textRight(GuiGraphics graphics, Component text, int rightEdge, int y, int colour, boolean shadow) {
		graphics.drawString(font(), text, rightEdge - font().width(text), y, colour, shadow);
	}

	/*
	 * the base line under a row of icon tabs: SEL colour, and the selected tab joined to it by
	 * 2 px of its fill
	 */
	public static void tabBase(GuiGraphics graphics, int x, int y, int w, @javax.annotation.Nullable Tile selected) {
		int colour = dark() ? Theme.Colour.KIT_SEL.get() : Theme.Colour.KIT_RULE.get();
		graphics.fill(x, y, x + w, y + 1, colour);
		if (selected != null && dark()) {
			graphics.fill(selected.getX(), selected.getY() + selected.getHeight(), selected.getX() + selected.getWidth(), y + 1, Theme.Colour.KIT_SEL.get());
		}
	}

	/* an item icon, greyed (55 %) when off: the empty-slot pictures and the icons of greyed tiles */
	public static void icon(GuiGraphics graphics, ItemStack stack, int x, int y, boolean greyed) {
		graphics.renderItem(stack, x, y);
		if (greyed) {
			graphics.pose().pushPose();
			graphics.pose().translate(0, 0, 200);
			graphics.fill(x, y, x + 16, y + 16, Theme.Colour.KIT_GREY_ICON.get());
			graphics.pose().popPose();
		}
	}
}
