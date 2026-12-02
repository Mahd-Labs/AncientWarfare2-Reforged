package net.shadowmage.ancientwarfare.npc.gamedata;

import net.minecraft.network.chat.Component;

import javax.annotation.Nullable;

/*
 * When the capital's Claim button is greyed and why, without any client class, so the rule can be checked on a server:
 * greyed "Claimed" once the town is held (or before the hall's data arrived), greyed for WAIT_MS after a press, and
 * while that wait runs the reason is the last refusal's first line when one came back, else "wait".
 * Times are milliseconds on one clock (Util.getMillis on the client).
 */
public final class CapitalClaimButton {
	private CapitalClaimButton() {}

	/* after a press the button rests this long, so a refusal can be read and the button isn't spammed */
	public static final long WAIT_MS = 2000;

	/* the wait's end for a press at now */
	public static long waitAfterPress(long now) {
		return now + WAIT_MS;
	}

	/* the greyed reason now, or null when the button can be pressed */
	@Nullable
	public static Component greyedReason(@Nullable CapitalTag data, long now, long waitUntil, @Nullable Component refusalLine1) {
		if (data == null || data.claimed()) {
			return Component.translatable("guistrings.capital.s.claimed");
		}
		if (now >= waitUntil) {
			return null;
		}
		return refusalLine1 != null ? refusalLine1 : Component.translatable("guistrings.capital.wait");
	}
}
