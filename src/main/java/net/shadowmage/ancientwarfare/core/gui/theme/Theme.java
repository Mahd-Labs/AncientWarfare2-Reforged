package net.shadowmage.ancientwarfare.core.gui.theme;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;

/*
 * The look of the mod's screens: one colour table and two sets of GUI sprites, LIGHT and DARK.
 *
 * Every texture the screen toolkit draws is a GUI sprite (assets/<ns>/textures/gui/sprites/<name>.png, with an optional
 * .png.mcmeta "gui.scaling" entry: nine_slice, stretch or tile), drawn with GuiGraphics.blitSprite. Resource packs can
 * replace any of them, and the colours of the text that goes with them are in Colour below.
 *
 * Standard controls (button, checkbox, text field, slot) use vanilla's own sprite names in the light set, so High
 * Contrast and dark GUI packs reach them as they reach vanilla screens. The dark set has its own flat sprites (the
 * command wheel's look); with High Contrast on it falls back to the vanilla ones too.
 *
 * A screen picks its set (GuiContainerBase.themeSet()); while it draws, current() is that set.
 * Drawing happens on the render thread only.
 */
public final class Theme {
	private Theme() {}

	public enum Set {
		LIGHT, DARK
	}

	/*
	 * The colour table: one row per use, the light and the dark value (ARGB). The wheel, the look-at panel and the other
	 * flat panels draw with the dark values (they have no light version).
	 */
	public enum Colour {
		//text on the screen panel: labels, checkbox labels, wrapped text
		LABEL(0xFF404040, 0xFFE0E0E0),
		//text on a button / tile
		BUTTON_TEXT(0xFFFFFFFF, 0xFFFFFFFF),
		BUTTON_TEXT_HOVER(0xFFFFFFFF, 0xFFFFFFFF),
		BUTTON_TEXT_OFF(0xFFA0A0A0, 0xFF808080),
		TAB_TEXT(0xFFFFFFFF, 0xFFFFFFFF),
		//text fields
		FIELD_TEXT(0xFFFFFFFF, 0xFFE0E0E0),
		FIELD_TEXT_OFF(0xFFA9A9A9, 0xFF808080),
		FIELD_CARET(0xFFFF0000, 0xFFFFE080),
		//bars (the experience bar of the NPC inventory)
		BAR_TRACK(0xFF373737, 0xFF303030),
		BAR_FILL(0xFF80FF20, 0xFF50B050),

		//the flat panels (command wheel, look-at panel, hints): the rule sheet of the wheel language
		SCRIM(0x40000000, 0x40000000),
		PANEL(0xF0101010, 0xF0101010),
		PANEL_LINE(0xFF707070, 0xFF707070),
		HUD(0xB0101010, 0xB0101010),
		HUD_LINE(0xFF606060, 0xFF606060),
		HINT_BACK(0x80101010, 0x80101010),
		TILE(0xFF283848, 0xFF283848),
		TILE_HOVER(0xFF406080, 0xFF406080),
		TILE_OFF(0xFF262626, 0xFF262626),
		TILE_EDGE(0xFFFFFFFF, 0xFFFFFFFF),
		TILE_EDGE_OFF(0xFF909090, 0xFF909090),
		TILE_CURRENT(0xFF3C5A78, 0xFF3C5A78),
		RULE(0xFF505050, 0xFF505050),
		SWITCH_ROW(0xFF1C2430, 0xFF1C2430),
		SWITCH_ROW_HOVER(0xFF181C22, 0xFF181C22),
		SWITCH_BOX(0xFF3A3A3A, 0xFF3A3A3A),
		TRACK(0xFF303030, 0xFF303030),
		TXT(0xFFFFFFFF, 0xFFFFFFFF),
		BODY(0xFFE0E0E0, 0xFFE0E0E0),
		SEC(0xFFA0A0A0, 0xFFA0A0A0),
		HINT(0xFF909090, 0xFF909090),
		OFF_TXT(0xFF808080, 0xFF808080),
		HEAD(0xFFFFFF80, 0xFFFFFF80),
		TITLE(0xFFFFE080, 0xFFFFE080),
		REFUSE(0xFFFF9060, 0xFFFF9060),
		MARK(0xFFFF3030, 0xFFFF3030),
		GOOD(0xFF50B050, 0xFF50B050),
		LOW(0xFFC04040, 0xFFC04040),

		//the relaid screens (core/gui/kit): dark is their look, light the "classic" option (client config classic_screens)
		KIT_TXT(0xFFFFFFFF, 0xFFFFFFFF),
		KIT_BODY(0xFF404040, 0xFFE0E0E0),
		KIT_SEC(0xFF404040, 0xFFA0A0A0),
		KIT_HINT(0xFF606060, 0xFF909090),
		KIT_HEAD(0xFF404040, 0xFFFFFF80),
		KIT_TITLE(0xFF404040, 0xFFFFE080),
		KIT_REFUSE(0xFFA03000, 0xFFFF9060),
		KIT_OFF_TXT(0xFFA0A0A0, 0xFF808080),
		KIT_RULE(0xFF8B8B8B, 0xFF303030),
		KIT_STRIP(0xFFB4B4B4, 0xFF0A0A0A),
		KIT_TILE(0xFF283848, 0xFF283848),
		KIT_TILE_HOVER(0xFF406080, 0xFF406080),
		KIT_SEL(0xFF406080, 0xFF406080),
		KIT_TILE_OFF(0xFF262626, 0xFF262626),
		KIT_EDGE(0xFFFFFFFF, 0xFFFFFFFF),
		KIT_EDGE_OFF(0xFF909090, 0xFF909090),
		KIT_WELL(0xFF8B8B8B, 0xFF1C1C1C),
		KIT_WELL_LINE(0xFF373737, 0xFF4A4A4A),
		//list scroll bars: a grey thumb on the well, lighter when hovered
		KIT_SCROLL_THUMB(0xFF373737, 0xFF707070),
		KIT_SCROLL_THUMB_HOVER(0xFF5A5A5A, 0xFFA0A0A0),
		KIT_ROW_HOVER(0xFFB0B8C4, 0xFF1C2430),
		KIT_GREY_ICON(0x8C8B8B8B, 0x8C262626),
		KIT_MARK(0xFFFF3030, 0xFFFF3030);

		private final int light;
		private final int dark;

		Colour(int light, int dark) {
			this.light = light;
			this.dark = dark;
		}

		public int of(Set set) {
			return set == Set.DARK ? dark : light;
		}

		/* the value in the set of the screen being drawn */
		public int get() {
			if (this == LABEL && labelsOverWorld) {
				return LABEL_OVER_WORLD;
			}
			return of(current());
		}

		/* the dark value: the flat panels (wheel, look-at panel) */
		public int dark() {
			return dark;
		}
	}

	/*
	 * The sprites. light / dark: the sprite name in each set; standard: true for controls that have a vanilla sprite,
	 * used instead of the set's own one while High Contrast is on.
	 */
	public enum Sprite {
		PANEL("light/panel", "dark/panel", false),
		BUTTON("minecraft:widget/button", "dark/tile", true),
		BUTTON_HOVER("minecraft:widget/button_highlighted", "dark/tile_hover", true),
		BUTTON_OFF("minecraft:widget/button_disabled", "dark/tile_off", true),
		CHECKBOX("minecraft:widget/checkbox", "dark/checkbox", true),
		CHECKBOX_HOVER("minecraft:widget/checkbox_highlighted", "dark/checkbox_hover", true),
		CHECKBOX_ON("minecraft:widget/checkbox_selected", "dark/checkbox_on", true),
		CHECKBOX_ON_HOVER("minecraft:widget/checkbox_selected_highlighted", "dark/checkbox_on_hover", true),
		FIELD("minecraft:widget/text_field", "dark/field", true),
		SLOT("minecraft:container/slot", "dark/slot", true),
		TAB_TOP("light/tab_top", "minecraft:widget/tab", false),
		TAB_TOP_ON("light/tab_top_on", "minecraft:widget/tab_selected", false),
		TAB_BOTTOM("light/tab_bottom", "dark/tab_bottom", false),
		TAB_BOTTOM_ON("light/tab_bottom_on", "dark/tab_bottom_on", false),
		SCROLL_TRACK("light/scroll_track", "minecraft:widget/scroller_background", false),
		SCROLL_HANDLE("light/scroll_handle", "minecraft:widget/scroller", false),
		BAR_TRACK("light/bar_track", "dark/bar_track", false),
		BAR_FILL("light/bar_fill", "dark/bar_fill", false),
		BAR_FILL_LOW("light/bar_fill_low", "dark/bar_fill_low", false),
		ITEM_TOGGLE("light/item_toggle", "dark/tile", false),
		ITEM_TOGGLE_HOVER("light/item_toggle_hover", "dark/tile_hover", false),
		ITEM_TOGGLE_ON("light/item_toggle_on", "dark/tile_on", false),
		ITEM_TOGGLE_ON_HOVER("light/item_toggle_on_hover", "dark/tile_on_hover", false),
		ARROW_LEFT("light/arrow_left", "dark/arrow_left", false),
		ARROW_LEFT_HOVER("light/arrow_left_hover", "dark/arrow_left_hover", false),
		ARROW_LEFT_OFF("light/arrow_left_off", "dark/arrow_left_off", false),
		ARROW_RIGHT("light/arrow_right", "dark/arrow_right", false),
		ARROW_RIGHT_HOVER("light/arrow_right_hover", "dark/arrow_right_hover", false),
		ARROW_RIGHT_OFF("light/arrow_right_off", "dark/arrow_right_off", false);

		private final ResourceLocation light;
		private final ResourceLocation dark;
		private final boolean standard;

		Sprite(String light, String dark, boolean standard) {
			this.light = name(light);
			this.dark = name(dark);
			this.standard = standard;
		}

		private static ResourceLocation name(String path) {
			return path.contains(":") ? ResourceLocation.parse(path) : ResourceLocation.fromNamespaceAndPath("ancientwarfare", path);
		}

		public ResourceLocation of(Set set) {
			if (set == Set.DARK) {
				return standard && highContrast() ? light : dark;
			}
			return light;
		}

		public ResourceLocation get() {
			return of(current());
		}
	}

	/* draws a sprite of the current set; nothing for an empty size */
	public static void blit(GuiGraphics graphics, Sprite sprite, int x, int y, int width, int height) {
		if (width > 0 && height > 0) {
			graphics.blitSprite(sprite.get(), x, y, width, height);
		}
	}

	/* labels of a screen without a panel, drawn straight over the world (the statue screen): white, as before */
	private static final int LABEL_OVER_WORLD = 0xFFFFFFFF;
	private static boolean labelsOverWorld;

	/*
	 * client config classic_screens: the relaid screens keep their layout but draw with the light set (vanilla panel,
	 * button and slot sprites, dark text). Set by the npc module's client config.
	 */
	public static boolean classicScreens = false;

	/* the set a relaid screen draws with: dark, or light with the classic option */
	public static Set relaid() {
		return classicScreens ? Set.LIGHT : Set.DARK;
	}

	private static Set current = Set.LIGHT;
	@Nullable
	private static Set forced;

	public static Set current() {
		return current;
	}

	/* called by a screen around its drawing; returns the set that was current before */
	public static Set begin(Set set) {
		return begin(set, false);
	}

	/* overWorld: the screen has no panel, its labels are drawn over the world */
	public static Set begin(Set set, boolean overWorld) {
		Set before = current;
		current = forced != null ? forced : set;
		labelsOverWorld = overWorld;
		return before;
	}

	/* labels drawn on something dark that is not a panel (a tooltip): light, as before; returns the previous setting */
	public static boolean setLabelsOverDark(boolean on) {
		boolean before = labelsOverWorld;
		labelsOverWorld = on;
		return before;
	}

	public static void end(Set before) {
		current = before;
		labelsOverWorld = false;
	}

	/* checks and pictures only (the showcase GUI pass): draw every screen in this set; null for each screen's own */
	public static void force(@Nullable Set set) {
		forced = set;
	}

	@Nullable
	public static Set forced() {
		return forced;
	}

	private static boolean highContrast() {
		Minecraft mc = Minecraft.getInstance();
		return mc != null && mc.options != null && mc.options.highContrast().get();
	}
}
