package net.shadowmage.ancientwarfare.npc.gametest;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.npc.gamedata.CapitalClaimButton;
import net.shadowmage.ancientwarfare.npc.gamedata.CapitalTag;

/*
 * The capital's Claim button: greyed for two seconds after a press (with the refusal as its reason once it came back),
 * pressable again after, and always greyed "Claimed" once the town is held. The button's state rule only, no screen.
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class CapitalClaimButtonGameTests {
	private static final String TEMPLATE = "core_empty";
	private static final CapitalTag UNCLAIMED = new CapitalTag("EmpireWalledCity", false, "", 4, "guistrings.capital.title.empire", true);
	private static final CapitalTag CLAIMED = new CapitalTag("EmpireWalledCity", true, "Dev", 0, "guistrings.capital.title.empire", true);

	private static void check(boolean condition, String message) {
		if (!condition) {
			throw new GameTestAssertException(message);
		}
	}

	@GameTest(template = TEMPLATE)
	public static void claimButtonGreyedForTwoSecondsAfterAPress(GameTestHelper helper) {
		long press = 5_000_000L;
		long until = CapitalClaimButton.waitAfterPress(press);
		check(CapitalClaimButton.greyedReason(UNCLAIMED, press - 1, 0L, null) == null, "before any press the button should be pressable");
		for (long after : new long[]{0, 150, 900, 1500, 1999}) {
			Component reason = CapitalClaimButton.greyedReason(UNCLAIMED, press + after, until, null);
			check(reason != null, "the button should be greyed " + after + " ms after the press");
			check(reason.equals(Component.translatable("guistrings.capital.wait")), "before the reply the reason should be the wait text, was " + reason.getString());
		}
		Component refused = Component.literal("Not clear: the leader lives.");
		check(refused.equals(CapitalClaimButton.greyedReason(UNCLAIMED, press + 400, until, refused)), "with the refusal back the reason should be the refusal's first line");
		check(CapitalClaimButton.greyedReason(UNCLAIMED, press + 2000, until, refused) == null, "two seconds after the press the button should be pressable again");
		check(CapitalClaimButton.greyedReason(UNCLAIMED, press + 2300, until, refused) == null, "later than two seconds the button should stay pressable");
		helper.succeed();
	}

	@GameTest(template = TEMPLATE)
	public static void claimButtonGreyedWhileHeldOrUnknown(GameTestHelper helper) {
		Component claimed = Component.translatable("guistrings.capital.s.claimed");
		check(claimed.equals(CapitalClaimButton.greyedReason(CLAIMED, 0L, 0L, null)), "a held capital's button should be greyed \"Claimed\"");
		check(claimed.equals(CapitalClaimButton.greyedReason(CLAIMED, 10L, 5_000L, Component.literal("x"))), "a held capital stays \"Claimed\" during a wait too");
		check(claimed.equals(CapitalClaimButton.greyedReason(null, 0L, 0L, null)), "before the hall's data arrive the button should be greyed");
		helper.succeed();
	}
}
