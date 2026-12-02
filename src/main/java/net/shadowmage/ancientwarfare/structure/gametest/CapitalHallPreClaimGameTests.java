package net.shadowmage.ancientwarfare.structure.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.npc.gamedata.PopulationCap;
import net.shadowmage.ancientwarfare.npc.gamedata.PopulationData;
import net.shadowmage.ancientwarfare.npc.tile.TileCapitalHall;
import net.shadowmage.ancientwarfare.structure.event.CapitalEvents;
import net.shadowmage.ancientwarfare.structure.gamedata.StructureEntry;
import net.shadowmage.ancientwarfare.structure.init.AWStructureBlocks;
import net.shadowmage.ancientwarfare.structure.tile.TileProtectionFlag;

import java.util.UUID;

import static net.shadowmage.ancientwarfare.structure.gametest.CapitalHallPlacementGameTests.check;
import static net.shadowmage.ancientwarfare.structure.gametest.CapitalHallPlacementGameTests.clearHall;
import static net.shadowmage.ancientwarfare.structure.gametest.CapitalHallPlacementGameTests.fake;
import static net.shadowmage.ancientwarfare.structure.gametest.CapitalHallPlacementGameTests.floor;
import static net.shadowmage.ancientwarfare.structure.gametest.CapitalHallPlacementGameTests.retire;
import static net.shadowmage.ancientwarfare.structure.gametest.CapitalHallPlacementGameTests.town;

/*
 * An old conquered town's hall comes claimed for the earliest holder of the town's conquest, not for whoever owns the
 * town's recorded flag now: a stranger who takes that flag later does not receive the capital.
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class CapitalHallPreClaimGameTests {
	private static final String TEMPLATE = "npc_empty";

	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, skyAccess = true)
	public static void preClaimGoesToTheConquestHolder(GameTestHelper helper) {
		floor(helper);
		StructureEntry e = town(helper);
		try {
			PopulationData data = PopulationData.get(helper.getLevel());
			BlockPos min = e.getBB().min;
			String key = PopulationCap.claimKey(helper.getLevel(), min.getX(), min.getY(), min.getZ(), e.getName());
			//the settler conquered the town through another flag: holds its conquest (a teammate credited in the same claim too)
			UUID settler = UUID.nameUUIDFromBytes("aw_gt_preclaim_settler".getBytes(java.nio.charset.StandardCharsets.UTF_8));
			UUID mate = new UUID(0, 1); //lower id than the settler: the record, not the id, decides
			data.addClaim(settler, new PopulationData.Claim(key, 3, "empire", e.getName()));
			data.addClaim(mate, new PopulationData.Claim(key, 3, "empire", e.getName()));
			e.setConquered();
			check(data.earliestHolder(key).map(settler::equals).orElse(false), "earliest holder: " + data.earliestHolder(key));
			//saved and loaded: the first holder is kept
			PopulationData back = new PopulationData("aw_gt_preclaim");
			back.readFromNBT(data.writeToNBT(new CompoundTag()));
			check(back.earliestHolder(key).map(settler::equals).orElse(false), "earliest holder after load: " + back.earliestHolder(key));
			//a stranger takes the town's still-unowned recorded flag later
			BlockPos flagRel = new BlockPos(3, 2, 12);
			helper.setBlock(flagRel, AWStructureBlocks.PROTECTION_FLAG.get());
			TileProtectionFlag flag = helper.getBlockEntity(flagRel);
			FakePlayer stranger = fake(helper, "aw_gt_preclaim_stranger", new BlockPos(3, 2, 11));
			flag.onActivatedBy(stranger);
			check(flag.isPlayerOwned() && stranger.getUUID().equals(flag.getOwner().getUUID()), "the stranger did not get the flag (test setup)");
			BlockPos inside = helper.absolutePos(new BlockPos(3, 2, 3));
			check(CapitalEvents.checkAround(helper.getLevel(), inside.getX(), inside.getZ()) == 1, "no hall placed");
			check(settler.equals(e.getCapitalOwner()), "the capital went to " + e.getCapitalOwner() + " (" + e.getCapitalOwnerName() + "), not the settler " + settler);
			TileCapitalHall t = (TileCapitalHall) helper.getLevel().getBlockEntity(e.getCapitalHallPos());
			check(t != null && t.isClaimed() && settler.equals(t.getOwner().getUUID()), "the hall's owner: " + (t == null ? null : t.getOwner().getName()));
		}
		finally {
			clearHall(helper, e);
			retire(e);
		}
		helper.succeed();
	}
}
