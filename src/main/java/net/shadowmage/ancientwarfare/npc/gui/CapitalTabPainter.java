package net.shadowmage.ancientwarfare.npc.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.shadowmage.ancientwarfare.core.gui.kit.Kit;
import net.shadowmage.ancientwarfare.core.gui.kit.StripText;
import net.shadowmage.ancientwarfare.core.gui.kit.Tile;
import net.shadowmage.ancientwarfare.core.gui.theme.Theme;
import net.shadowmage.ancientwarfare.npc.gamedata.CapitalClaimButton;
import net.shadowmage.ancientwarfare.npc.gamedata.CapitalTag;

import javax.annotation.Nullable;
import java.util.function.Supplier;

/*
 * The Capital tab's body, shared by the Capital view (anyone who is not the claimer's side) and the town hall screen of
 * a claimed capital: town name, who holds it, what a claim is worth, the title, the Claim button and, while nobody holds
 * the town, the hint what a claim needs. Positions are from the top left of the 192 x 240 panel.
 */
public final class CapitalTabPainter {
	private CapitalTabPainter() {}

	public static final int CLAIM_X = 42, CLAIM_Y = 92, CLAIM_W = 108, CLAIM_H = 18;
	private static final int CLAIMED_GREEN = 0xFF60D060;

	public static void paint(GuiGraphics graphics, int left, int top, @Nullable CapitalTag data) {
		if (data == null) {
			return; //not received yet
		}
		int x = left + 8;
		Kit.text(graphics, townName(data.town()), x, top + 32, 176, Theme.Colour.KIT_HEAD.get(), false);
		if (data.claimed()) {
			Kit.text(graphics, Component.translatable("guistrings.capital.claimed_by", data.owner()), x, top + 46, 176, CLAIMED_GREEN, false);
		} else {
			Kit.text(graphics, Component.translatable("guistrings.capital.unclaimed"), x, top + 46, 176, Theme.Colour.KIT_REFUSE.get(), false);
		}
		boolean worthShown = data.conquestOn() && data.worth() > 0;
		if (worthShown) {
			Component worth = data.worth() == 1 ? Component.translatable("guistrings.capital.worth1") : Component.translatable("guistrings.capital.worth", data.worth());
			Kit.text(graphics, worth, x, top + 62, 176, Theme.Colour.KIT_BODY.get(), false);
		}
		if (!data.title().isEmpty()) {
			//without the worth line (a held town gives nothing more) the title moves up into its place: no gap
			Kit.text(graphics, Component.translatable("guistrings.capital.title", Component.translatable(data.title())), x, top + titleY(worthShown), 176, Theme.Colour.KIT_BODY.get(), false);
		}
		if (!data.claimed()) {
			int sec = Theme.Colour.KIT_SEC.get();
			Kit.text(graphics, Component.translatable("guistrings.capital.hint1"), x, top + 122, 176, sec, false);
			Kit.text(graphics, Component.translatable("guistrings.capital.hint2"), x, top + 132, 176, sec, false);
		}
	}

	/* the Capital view (anyone not of the holder's side): what the town trains, claimed or not; nothing without a unit */
	public static final int RECRUITS_HERE_Y = 146;

	public static void paintRecruitsHere(GuiGraphics graphics, int left, int top, @Nullable CapitalTag data) {
		if (data != null && !data.unit().isEmpty()) {
			Kit.text(graphics, Component.translatable("guistrings.capital.recruits_here", net.shadowmage.ancientwarfare.npc.gamedata.RecruitLines.unitName(data.unit())),
					left + 8, top + RECRUITS_HERE_Y, 176, Theme.Colour.KIT_BODY.get(), false);
		}
	}

	/* the title line's y from the panel top: below the worth line, or in its place when that line is not drawn */
	public static int titleY(boolean worthShown) {
		return worthShown ? 74 : 62;
	}

	/* the town's name: its own key, or the template name for a town without one */
	public static Component townName(String town) {
		String key = "guistrings.capital.town." + town;
		return net.minecraft.client.resources.language.I18n.exists(key) ? Component.translatable(key) : Component.literal(town);
	}

	/* the showcase: draw as for a creative (true) or survival (false) player; null = the real player */
	@Nullable
	public static Boolean creativeForChecks;

	private static boolean creative() {
		if (creativeForChecks != null) {
			return creativeForChecks;
		}
		Minecraft mc = Minecraft.getInstance();
		return mc.player != null && mc.player.isCreative();
	}

	/*
	 * The Claim button: "Claim", or "Claim (creative)" for a creative player (the server decides again for itself);
	 * greyed "Claimed" once the town is held; greyed for CapitalClaimButton.WAIT_MS after a press.
	 */
	public static Tile claimTile(Supplier<CapitalTag> data, Supplier<Long> waitUntil, Runnable claim) {
		return claimTile(data, waitUntil, claim, () -> null);
	}

	/* the same, with the last refusal (null: none showing), which the hovered button says instead of its own text */
	public static Tile claimTile(Supplier<CapitalTag> data, Supplier<Long> waitUntil, Runnable claim, Supplier<StripText> refusal) {
		return new Tile(CLAIM_W, CLAIM_H, Component.empty(), b -> claim.run())
				.text(() -> {
					CapitalTag d = data.get();
					if (d != null && d.claimed()) {
						return Component.translatable("guistrings.capital.claimed");
					}
					return Component.translatable(creative() ? "guistrings.capital.claim_creative" : "guistrings.capital.claim");
				})
				.greyed(() -> {
					StripText r = refusal.get();
					return CapitalClaimButton.greyedReason(data.get(), net.minecraft.Util.getMillis(), waitUntil.get(), r == null ? null : r.line1());
				}, () -> {
					StripText r = refusal.get();
					return r != null && net.minecraft.Util.getMillis() < waitUntil.get() ? r.line2() : null;
				})
				.strip(() -> {
					StripText r = refusal.get();
					if (r != null) {
						return r;
					}
					return creative() ? StripText.of("guistrings.capital.s.creative", "guistrings.capital.s.creative2")
							: StripText.of("guistrings.capital.s.claim", "guistrings.capital.s.claim2");
				});
	}

	/* the strip while nothing is hovered: the claimer's side reads what the hall does, anyone else whose it is */
	public static StripText idleStrip(@Nullable CapitalTag data, boolean ownSide) {
		if (data == null || !data.claimed()) {
			return StripText.of(Component.translatable("guistrings.capital.tab.s"), null);
		}
		if (ownSide) {
			return StripText.of("guistrings.capital.idle", "guistrings.capital.idle2");
		}
		return StripText.of(Component.translatable("guistrings.capital.view", data.owner()), Component.translatable("guistrings.capital.s.tab_off"));
	}
}
