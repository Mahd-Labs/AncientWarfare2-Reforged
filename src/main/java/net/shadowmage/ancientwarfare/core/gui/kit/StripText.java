package net.shadowmage.ancientwarfare.core.gui.kit;

import net.minecraft.network.chat.Component;

import javax.annotation.Nullable;

/*
 * What the status strip of a relaid screen shows: line 1 (what a click does, or why not when refuse is set) and line 2
 * (help). Either line may be null.
 */
public record StripText(@Nullable Component line1, @Nullable Component line2, boolean refuse) {
	public static StripText of(@Nullable Component line1, @Nullable Component line2) {
		return new StripText(line1, line2, false);
	}

	public static StripText refused(Component reason, @Nullable Component line2) {
		return new StripText(reason, line2, true);
	}

	public static StripText of(String key1, @Nullable String key2) {
		return of(Component.translatable(key1), key2 == null ? null : Component.translatable(key2));
	}
}
