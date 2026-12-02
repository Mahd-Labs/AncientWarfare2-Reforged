package net.shadowmage.ancientwarfare.npc.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.npc.borders.BorderKind;
import net.shadowmage.ancientwarfare.npc.borders.TownBorders;
import net.shadowmage.ancientwarfare.npc.borders.TownBordersView;

import java.util.List;

/*
 * Town borders, the client's side without client classes: a request goes out when the switch is on (at once, then
 * every 40 ticks) and never when it is off; an answer is kept for the world it was asked in and dropped when the
 * switch is off or the world changed.
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class TownBordersViewGameTests {
	private static final String TEMPLATE = "npc_empty";

	private static void check(boolean condition, String message) {
		if (!condition) {
			throw new GameTestAssertException(message);
		}
	}

	private static final List<TownBorders.Border> ONE = List.of(TownBorders.Border.ofRange(new BlockPos(-40, -60, 40), 100, BorderKind.HALL));

	@GameTest(template = TEMPLATE, timeoutTicks = 20)
	public static void bordersViewAsksWhenOn(GameTestHelper helper) {
		Object world = new Object();
		TownBordersView off = new TownBordersView();
		for (int i = 0; i < 100; i++) {
			check(!off.tick(false, world), "switched off: never asks (tick " + i + ")");
		}
		TownBordersView on = new TownBordersView();
		check(on.tick(true, world), "switched on in a world: asks on the first tick");
		int asked = 0;
		for (int i = 0; i < TownBordersView.REQUEST_TICKS * 3; i++) {
			if (on.tick(true, world)) {
				asked++;
			}
		}
		check(asked == 3, "then once every " + TownBordersView.REQUEST_TICKS + " ticks: 3 in 120, got " + asked);
		check(!on.tick(true, null), "not in a world: no request");
		off.switched(true);
		check(off.tick(true, world), "switched on later: asks at once");
		helper.succeed();
	}

	@GameTest(template = TEMPLATE, timeoutTicks = 20)
	public static void bordersViewKeepsTheAnswer(GameTestHelper helper) {
		Object world = new Object();
		TownBordersView view = new TownBordersView();
		view.tick(true, world);
		view.answer(ONE, true, world);
		check(view.borders().equals(ONE), "the answer for this world is kept, got " + view.borders());
		view.tick(true, world);
		check(view.borders().equals(ONE), "and still there on the next tick (drawn every frame), got " + view.borders());
		view.answer(ONE, false, world);
		view.switched(false);
		check(view.borders().isEmpty(), "switched off: nothing kept");

		TownBordersView moved = new TownBordersView();
		moved.tick(true, world);
		Object other = new Object();
		moved.answer(ONE, true, other);
		check(moved.borders().isEmpty(), "an answer arriving in another world is dropped");
		moved.answer(ONE, true, world);
		moved.tick(true, other);
		check(moved.borders().isEmpty(), "entering another world forgets the old boxes");
		helper.succeed();
	}
}
