package net.shadowmage.ancientwarfare.structure.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.core.gamedata.AWGameData;
import net.shadowmage.ancientwarfare.structure.config.AWStructureStatics;
import net.shadowmage.ancientwarfare.structure.gamedata.TownEntry;
import net.shadowmage.ancientwarfare.structure.gamedata.TownMap;
import net.shadowmage.ancientwarfare.structure.template.build.StructureBB;
import net.shadowmage.ancientwarfare.structure.town.TownPlacementValidator;

/*
 * Guaranteed capitals: a built region capital keeps the faction gap to ordinary towns (400 for its own faction, 800 for
 * others) through its reservation; its own town entry, which lies inside the reservation, is not an ordinary town for
 * the town gap (town_min_distance).
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class CapitalBuiltGapGameTests {
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = "automation_empty", batch = "capital_built_gap")
	public static void builtCapitalKeepsTheFactionGap(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		helper.assertTrue(AWStructureStatics.capitalRegionsEnabled, "the test needs capital_regions_enabled on");
		helper.assertTrue(AWStructureStatics.capitalGapSameFaction == 400 && AWStructureStatics.capitalGapOtherFaction == 800 && AWStructureStatics.townClosestDistance == 1440,
				"the test needs the default gaps (400, 800, town_min_distance 1440)");
		TownMap towns = AWGameData.INSTANCE.getPerWorldData(level, TownMap.class);
		BlockPos base = helper.absolutePos(BlockPos.ZERO);
		int x = base.getX() + 320000;
		int z = base.getZ();
		int minY = level.getMinBuildHeight();
		int maxY = level.getMaxBuildHeight();
		//a built Norska capital: a reserved square and the capital's town entry inside it
		TownMap.CapitalReservation reserved = new TownMap.CapitalReservation(new StructureBB(new BlockPos(x - 113, minY, z - 113), new BlockPos(x + 112, maxY, z + 112)), "norska");
		towns.addReservation(reserved);
		towns.setGenerated(new TownEntry(new StructureBB(new BlockPos(x - 88, 60, z - 88), new BlockPos(x + 71, 100, z + 71)), false));
		boolean close600;
		boolean close300;
		boolean same600;
		boolean other600;
		float capitalReach;
		try {
			close600 = TownPlacementValidator.isTownClose(level, x + 600, z);
			close300 = TownPlacementValidator.isTownClose(level, x + 300, z);
			same600 = towns.keepsCapitalGap(x + 600, z, "norska");
			other600 = towns.keepsCapitalGap(x + 600, z, "empire");
			capitalReach = towns.getClosestReservation(x + 1000, z, 2000);
		}
		finally {
			towns.removeReservation(reserved);
		}
		helper.assertTrue(!close600 && same600, "an ordinary Norska town 600 blocks from a built Norska capital was refused (town gap " + close600 + ", faction gap kept " + same600 + ")");
		helper.assertTrue(close300, "an ordinary town 300 blocks from a built capital was allowed");
		helper.assertTrue(!other600, "an ordinary Empire town 600 blocks from a built Norska capital was allowed");
		helper.assertTrue(capitalReach < 1440, "the built capital's reservation is not seen by the capital gap (" + capitalReach + ")");
		helper.succeed();
	}
}
