package net.shadowmage.ancientwarfare.structure.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.npc.tile.TileCapitalHall;
import net.shadowmage.ancientwarfare.structure.event.CapitalEvents;
import net.shadowmage.ancientwarfare.structure.gamedata.StructureEntry;
import net.shadowmage.ancientwarfare.structure.init.AWStructureBlocks;
import net.shadowmage.ancientwarfare.structure.tile.TileProtectionFlag;
import net.shadowmage.ancientwarfare.structure.town.CapitalHallPlacer;

import static net.shadowmage.ancientwarfare.structure.gametest.CapitalHallPlacementGameTests.check;
import static net.shadowmage.ancientwarfare.structure.gametest.CapitalHallPlacementGameTests.checkHall;
import static net.shadowmage.ancientwarfare.structure.gametest.CapitalHallPlacementGameTests.clearHall;
import static net.shadowmage.ancientwarfare.structure.gametest.CapitalHallPlacementGameTests.fake;
import static net.shadowmage.ancientwarfare.structure.gametest.CapitalHallPlacementGameTests.floor;
import static net.shadowmage.ancientwarfare.structure.gametest.CapitalHallPlacementGameTests.hallsIn;
import static net.shadowmage.ancientwarfare.structure.gametest.CapitalHallPlacementGameTests.retire;
import static net.shadowmage.ancientwarfare.structure.gametest.CapitalHallPlacementGameTests.town;

/*
 * Capital halls in towns from before capitals: a town conquered back then gets its hall claimed for the side holding its
 * flag (and no hall while no owned flag is found); a missing hall is never set again over something built in its place.
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class CapitalHallOldTownGameTests {
	private static final String TEMPLATE = "npc_empty";

	//sky access: without it the test area gets a barrier roof, which the centre column's top would find
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, skyAccess = true)
	public static void conqueredOldTownHallComesClaimed(GameTestHelper helper) {
		floor(helper);
		StructureEntry e = town(helper);
		try {
			BlockPos flagRel = new BlockPos(3, 2, 12);
			helper.setBlock(flagRel, AWStructureBlocks.PROTECTION_FLAG.get());
			TileProtectionFlag flag = helper.getBlockEntity(flagRel);
			e.setConquered();
			BlockPos inside = helper.absolutePos(new BlockPos(3, 2, 3));
			check(CapitalEvents.checkAround(helper.getLevel(), inside.getX(), inside.getZ()) == 0 && e.getCapitalHallPos() == null && hallsIn(helper) == 0,
					"a conquered town got a hall while no flag is owned");
			FakePlayer settler = fake(helper, "aw_gt_capital_settler", new BlockPos(3, 2, 11));
			flag.onActivatedBy(settler);
			check(flag.isPlayerOwned(), "the flag of a capital without a hall was not claimed");
			net.shadowmage.ancientwarfare.npc.gamedata.PopulationData data = net.shadowmage.ancientwarfare.npc.gamedata.PopulationData.get(helper.getLevel());
			int claimsBefore = data.claims(settler.getUUID()).size();
			int conquestsBefore = data.conquests(settler.getUUID());
			check(CapitalEvents.checkAround(helper.getLevel(), inside.getX(), inside.getZ()) == 1, "no hall once the flag is owned");
			check(data.claims(settler.getUUID()).size() == claimsBefore && data.conquests(settler.getUUID()) == conquestsBefore,
					"the pre-claimed hall changed the record: " + conquestsBefore + " -> " + data.conquests(settler.getUUID()));
			BlockPos centre = helper.absolutePos(new BlockPos(7, 2, 7));
			checkHall(helper, e, centre, "old conquered town");
			TileCapitalHall t = (TileCapitalHall) helper.getLevel().getBlockEntity(centre);
			check(t.isClaimed() && settler.getUUID().equals(t.getOwner().getUUID()), "the hall's owner is " + t.getOwner().getName());
			check(settler.getUUID().equals(e.getCapitalOwner()) && "aw_gt_capital_settler".equals(e.getCapitalOwnerName()), "the town's owner is " + e.getCapitalOwnerName());
		}
		finally {
			clearHall(helper, e);
			retire(e);
		}
		helper.succeed();
	}

	/* a missing hall whose cell is taken now: set again at the nearest free cell within 4, never over the block */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE)
	public static void missingHallNotSetOverABlock(GameTestHelper helper) {
		floor(helper);
		StructureEntry e = town(helper);
		try {
			BlockPos at = helper.absolutePos(new BlockPos(6, 2, 9));
			CapitalHallPlacer.putHall(helper.getLevel(), e, at);
			helper.getLevel().setBlock(at, Blocks.CHEST.defaultBlockState(), 3);
			check(CapitalEvents.checkAround(helper.getLevel(), at.getX(), at.getZ()) == 1, "the missing hall was not set again");
			check(helper.getLevel().getBlockState(at).is(Blocks.CHEST), "the chest is gone: " + helper.getLevel().getBlockState(at));
			BlockPos moved = e.getCapitalHallPos();
			check(moved != null && !moved.equals(at) && Math.max(Math.abs(moved.getX() - at.getX()), Math.abs(moved.getZ() - at.getZ())) <= 4
					&& moved.distSqr(at) <= 2, "the hall is not at the nearest free cell: " + moved + " for " + at);
			checkHall(helper, e, moved, "set again beside the chest");
			check(hallsIn(helper) == 1, "halls: " + hallsIn(helper));
		}
		finally {
			clearHall(helper, e);
			helper.getLevel().setBlock(helper.absolutePos(new BlockPos(6, 2, 9)), Blocks.AIR.defaultBlockState(), 3);
			retire(e);
		}
		helper.succeed();
	}
}
