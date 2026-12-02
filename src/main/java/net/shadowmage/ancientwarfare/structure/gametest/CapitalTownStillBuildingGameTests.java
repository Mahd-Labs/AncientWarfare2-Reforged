package net.shadowmage.ancientwarfare.structure.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.structure.event.CapitalEvents;
import net.shadowmage.ancientwarfare.structure.gamedata.StructureEntry;
import net.shadowmage.ancientwarfare.structure.town.CapitalHallPlacer;

import static net.shadowmage.ancientwarfare.structure.gametest.CapitalHallPlacementGameTests.check;
import static net.shadowmage.ancientwarfare.structure.gametest.CapitalHallPlacementGameTests.checkHall;
import static net.shadowmage.ancientwarfare.structure.gametest.CapitalHallPlacementGameTests.clearHall;
import static net.shadowmage.ancientwarfare.structure.gametest.CapitalHallPlacementGameTests.floor;
import static net.shadowmage.ancientwarfare.structure.gametest.CapitalHallPlacementGameTests.hallsIn;
import static net.shadowmage.ancientwarfare.structure.gametest.CapitalHallPlacementGameTests.retire;
import static net.shadowmage.ancientwarfare.structure.gametest.CapitalHallPlacementGameTests.town;

/*
 * A capital town is recorded when its generation starts, while its walls and pieces (and their spawners) are still
 * queued. A player walking in then gets no hall (the town could otherwise be claimed "clear" before its spawners
 * exist); once the town is built, the hall comes as for any town without one.
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class CapitalTownStillBuildingGameTests {
	private static final String TEMPLATE = "npc_empty";

	//sky access: without it the test area gets a barrier roof, which the centre column's top would find
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, skyAccess = true)
	public static void noHallWhileTheTownIsStillBuilding(GameTestHelper helper) {
		floor(helper);
		StructureEntry e = town(helper);
		try {
			CapitalHallPlacer.townQueued(e);
			BlockPos inside = helper.absolutePos(new BlockPos(3, 2, 3));
			check(CapitalEvents.checkAround(helper.getLevel(), inside.getX(), inside.getZ()) == 0 && e.getCapitalHallPos() == null && hallsIn(helper) == 0,
					"a hall was placed in a town still building");
			CapitalHallPlacer.townBuilt(helper.absolutePos(new BlockPos(7, 2, 7)));
			check(CapitalEvents.checkAround(helper.getLevel(), inside.getX(), inside.getZ()) == 1, "no hall once the town is built");
			checkHall(helper, e, helper.absolutePos(new BlockPos(7, 2, 7)), "built town");
		}
		finally {
			clearHall(helper, e);
			retire(e);
		}
		helper.succeed();
	}
}
