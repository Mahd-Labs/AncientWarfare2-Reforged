package net.shadowmage.ancientwarfare.npc.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.structure.gamedata.StructureEntry;
import net.shadowmage.ancientwarfare.structure.gamedata.StructureMap;
import net.shadowmage.ancientwarfare.structure.init.AWStructureBlocks;
import net.shadowmage.ancientwarfare.structure.template.build.StructureBB;
import net.shadowmage.ancientwarfare.structure.tile.TileProtectionFlag;
import net.shadowmage.ancientwarfare.structure.town.CapitalHallPlacer;

import java.util.List;

import static net.shadowmage.ancientwarfare.npc.gametest.CapitalClaimGameTests.*;

/*
 * An ordinary structure lying in a capital's footprint but under the town's ground band: its own flag still conquers
 * it (the capital rules don't take the flag over), while a flag inside the town's band follows the capital's claim.
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class CapitalOverlapFlagGameTests {
	private static final String TEMPLATE = "npc_empty";

	@GameTest(template = TEMPLATE, timeoutTicks = 60, batch = "capitalOverlapFlag")
	public static void ordinaryStructureUnderACapitalKeepsItsFlag(GameTestHelper helper) {
		if (net.shadowmage.ancientwarfare.gametest.GameTestSupport.skipMockServerPlayerTestWithEpicFight(helper, "ordinaryStructureUnderACapitalKeepsItsFlag")) {
			return;
		}
		//the capital: the test area's x and z, ground band 6..12, its hall below the band (as in the catacombs)
		BlockPos min = helper.absolutePos(new BlockPos(0, 6, 0));
		BlockPos max = helper.absolutePos(new BlockPos(15, 12, 15));
		StructureEntry town = new StructureEntry(new StructureBB(min, max), "EmpireWalledCity", 300, min.getX() >> 4, min.getZ() >> 4);
		StructureMap map = StructureMap.get(helper.getLevel());
		map.setGeneratedAt(helper.getLevel(), min.getX(), min.getZ(), town, false);
		CapitalHallPlacer.putHall(helper.getLevel(), town, helper.absolutePos(HALL));
		//an ordinary structure under the band, inside the footprint; recorded at a chunk of its own (one entry per chunk)
		BlockPos rMin = helper.absolutePos(new BlockPos(8, 1, 8));
		BlockPos rMax = helper.absolutePos(new BlockPos(14, 4, 14));
		int cx = (min.getX() >> 4) - 1;
		int cz = (min.getZ() >> 4) - 1;
		StructureEntry ruin = new StructureEntry(new StructureBB(rMin, rMax), "aw_gametest_ruin_under_capital", 100, cx, cz);
		map.setGeneratedAt(StructureMap.dim(helper.getLevel()), cx, cz, ruin, false);
		Rec a = connected(helper, "aw_cof_player", GameType.SURVIVAL);
		try {
			BlockPos ruinFlag = new BlockPos(11, 2, 11);
			helper.setBlock(ruinFlag, AWStructureBlocks.PROTECTION_FLAG.get());
			TileProtectionFlag flag = helper.getBlockEntity(ruinFlag);
			flag.onActivatedBy(a.player());
			check(flag.isPlayerOwned() && ruin.getConquered() && !a.barKeys().contains("guistrings.capital.claim_first"),
					"the ruin's own flag under the capital: owned " + flag.isPlayerOwned() + ", conquered " + ruin.getConquered() + ", bar " + a.barKeys());
			//a flag in the town's own band: the capital rule (claim the capital first)
			a.bar().clear();
			BlockPos townFlag = new BlockPos(2, 8, 12);
			helper.setBlock(townFlag, AWStructureBlocks.PROTECTION_FLAG.get());
			TileProtectionFlag inTown = helper.getBlockEntity(townFlag);
			inTown.onActivatedBy(a.player());
			check(!inTown.isPlayerOwned() && a.barKeys().equals(List.of("guistrings.capital.claim_first")), "a flag in the town band: " + a.barKeys());
		}
		finally {
			retire(town);
			retire(ruin);
			remove(helper, a);
		}
		helper.succeed();
	}
}
