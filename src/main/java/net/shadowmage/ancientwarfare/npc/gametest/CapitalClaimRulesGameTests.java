package net.shadowmage.ancientwarfare.npc.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.core.owner.ITeamViewer;
import net.shadowmage.ancientwarfare.core.owner.TeamViewerRegistry;
import net.shadowmage.ancientwarfare.npc.gamedata.PopulationCap;
import net.shadowmage.ancientwarfare.npc.gamedata.PopulationData;
import net.shadowmage.ancientwarfare.npc.init.AWNPCBlocks;
import net.shadowmage.ancientwarfare.npc.tile.TileCapitalHall;
import net.shadowmage.ancientwarfare.npc.xmod.IStructureHooks.ClaimResult;
import net.shadowmage.ancientwarfare.structure.gamedata.StructureEntry;
import net.shadowmage.ancientwarfare.structure.init.AWStructureBlocks;
import net.shadowmage.ancientwarfare.structure.tile.TileProtectionFlag;
import net.shadowmage.ancientwarfare.structure.util.CapitalClaim;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

import static net.shadowmage.ancientwarfare.npc.gametest.CapitalClaimGameTests.check;
import static net.shadowmage.ancientwarfare.npc.gametest.CapitalClaimGameTests.connected;
import static net.shadowmage.ancientwarfare.npc.gametest.CapitalClaimGameTests.hall;
import static net.shadowmage.ancientwarfare.npc.gametest.CapitalClaimGameTests.key;
import static net.shadowmage.ancientwarfare.npc.gametest.CapitalClaimGameTests.npc;
import static net.shadowmage.ancientwarfare.npc.gametest.CapitalClaimGameTests.place;
import static net.shadowmage.ancientwarfare.npc.gametest.CapitalClaimGameTests.press;
import static net.shadowmage.ancientwarfare.npc.gametest.CapitalClaimGameTests.remove;
import static net.shadowmage.ancientwarfare.npc.gametest.CapitalClaimGameTests.retire;
import static net.shadowmage.ancientwarfare.npc.gametest.CapitalClaimGameTests.stub;
import static net.shadowmage.ancientwarfare.npc.gametest.CapitalClaimGameTests.town;
import static net.shadowmage.ancientwarfare.npc.gametest.CapitalClaimGameTests.townKey;

/*
 * The capital claim's rules around the town's own hall: a capital town whose hall is not placed yet (an older town, or
 * capital halls switched off) keeps the town hall and flag rules of any structure; only the town's own hall claims, and
 * only while nobody holds the town; a creative claim of a town that is not clear counts for the claimer alone; the
 * per-player press times are forgotten when the server stops.
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class CapitalClaimRulesGameTests {
	private static final String TEMPLATE = "npc_empty";

	/* no hall placed for the town yet: town halls are placed and flags claimed as in any structure; a hall set by hand claims nothing */
	@GameTest(template = TEMPLATE, timeoutTicks = 60, batch = "capitalClaimPlayers")
	public static void capitalWithoutHallBehavesAsBefore(GameTestHelper helper) {
		if (net.shadowmage.ancientwarfare.gametest.GameTestSupport.skipMockServerPlayerTestWithEpicFight(helper, "capitalWithoutHallBehavesAsBefore")) {
			return;
		}
		StructureEntry e = town(helper, null);
		e.setCapitalHallPos(null);
		CapitalClaimGameTests.Rec a = connected(helper, "aw_ccr_1", GameType.SURVIVAL);
		try {
			check(place(helper, a, new BlockPos(10, 3, 10)), "a town hall was refused in a capital without its hall: " + a.barKeys());
			check(!a.barKeys().contains("guistrings.capital.claim_first"), "claim_first without a hall: " + a.barKeys());
			BlockPos flagRel = new BlockPos(9, 2, 4);
			helper.setBlock(flagRel, AWStructureBlocks.PROTECTION_FLAG.get());
			TileProtectionFlag flag = helper.getBlockEntity(flagRel);
			flag.onActivatedBy(a.player());
			check(flag.isPlayerOwned() && flag.getOwner().getUUID().equals(a.player().getUUID()), "the flag of a clear town was not claimed: " + a.barKeys());
			check(e.getConquered(), "the town is not conquered after its flag");
			check(press(helper, a) == ClaimResult.IGNORED, "a hall that is not the town's hall took a press");
			check(!hall(helper).isClaimed() && e.getCapitalOwner() == null, "claimed through a hall the town does not have");
		}
		finally {
			retire(e);
			remove(helper, a);
		}
		helper.succeed();
	}

	/* a second hall in the town claims nothing; once the town is held, no hall claims it again */
	@GameTest(template = TEMPLATE, timeoutTicks = 60, batch = "capitalClaimPlayers")
	public static void onlyTheTownsHallClaimsOnce(GameTestHelper helper) {
		if (net.shadowmage.ancientwarfare.gametest.GameTestSupport.skipMockServerPlayerTestWithEpicFight(helper, "onlyTheTownsHallClaimsOnce")) {
			return;
		}
		StructureEntry e = town(helper, null);
		BlockPos second = new BlockPos(8, 2, 4);
		helper.setBlock(second, AWNPCBlocks.CAPITAL_HALL.get());
		TileCapitalHall secondHall = helper.getBlockEntity(second);
		secondHall.setCapital(e.getName(), e.getBB().min, e.getBB().max);
		CapitalClaimGameTests.Rec a = connected(helper, "aw_ccr_2a", GameType.SURVIVAL);
		CapitalClaimGameTests.Rec b = connected(helper, "aw_ccr_2b", GameType.SURVIVAL);
		try {
			check(CapitalClaim.tryClaim(a.player(), helper.absolutePos(second)) == ClaimResult.IGNORED, "the second hall took a press");
			check(!secondHall.isClaimed() && e.getCapitalOwner() == null, "claimed through the second hall");
			CapitalClaim.forgetPress(a.player().getUUID());
			check(press(helper, a).claimed(), "the town's hall did not claim");
			//the town is held: even a hall that became the town's hall (moved, placed again) can't take it over
			e.setCapitalHallPos(helper.absolutePos(second));
			secondHall.lastClaimTry = Long.MIN_VALUE / 2; //the first press at this hall started its wait
			ClaimResult r = CapitalClaim.tryClaim(b.player(), helper.absolutePos(second));
			check(!r.claimed() && r.line1() != null && key(r.line1()).equals("guistrings.capital.taken"), "a held town was not refused: " + r);
			check(!secondHall.isClaimed(), "the second hall was claimed");
			check(a.player().getUUID().equals(e.getCapitalOwner()) && "aw_ccr_2a".equals(e.getCapitalOwnerName()), "the owner changed: " + e.getCapitalOwnerName());
		}
		finally {
			retire(e);
			remove(helper, a, b);
		}
		helper.succeed();
	}

	/* a creative claim: a town not clear counts for the claimer alone; a clear town counts for the team as usual */
	@GameTest(template = TEMPLATE, timeoutTicks = 60, batch = "capitalClaimPlayers")
	public static void creativeClaimCreditsTeamOnlyWhenClear(GameTestHelper helper) {
		if (net.shadowmage.ancientwarfare.gametest.GameTestSupport.skipMockServerPlayerTestWithEpicFight(helper, "creativeClaimCreditsTeamOnlyWhenClear")) {
			return;
		}
		UUID mate = UUID.nameUUIDFromBytes("aw_ccr_3m".getBytes(java.nio.charset.StandardCharsets.UTF_8));
		CapitalClaimGameTests.Rec c = connected(helper, "aw_ccr_3c", GameType.CREATIVE);
		ITeamViewer viewer = stub(new HashSet<>(Set.of(c.player().getUUID(), mate)), Set.of());
		TeamViewerRegistry.registerTeamViewer(viewer);
		StructureEntry e = town(helper, null);
		try {
			PopulationData data = PopulationData.get(helper.getLevel());
			String k = townKey(helper, e);
			npc(helper, "faction.soldier", "empire", new BlockPos(12, 2, 12));
			check(press(helper, c).claimed(), "a creative player did not claim");
			check(data.hasClaim(c.player().getUUID(), k) && data.hasClaim(c.player().getUUID(), PopulationCap.CAPITAL_PREFIX + k), "the claimer holds both keys");
			check(!data.hasClaim(mate, k) && !data.hasClaim(mate, PopulationCap.CAPITAL_PREFIX + k) && data.conquests(mate) == 0,
					"the teammate was credited for an uncleared creative claim: " + data.conquests(mate));
			retire(e);
			//a clear town claimed in creative: the team as usual
			CapitalClaim.forgetPress(c.player().getUUID());
			helper.getLevel().getEntitiesOfClass(net.shadowmage.ancientwarfare.npc.entity.faction.NpcFaction.class, new net.minecraft.world.phys.AABB(helper.absolutePos(BlockPos.ZERO)).inflate(20))
					.forEach(n -> n.discard());
			helper.setBlock(CapitalClaimGameTests.HALL, net.minecraft.world.level.block.Blocks.AIR); //a fresh, unclaimed hall
			e = town(helper, null);
			e.getBB().min = e.getBB().min.above(); //another town key than the first claim's (the key is made from the box corner)
			String k2 = townKey(helper, e);
			check(press(helper, c).claimed(), "the clear town was not claimed");
			check(data.hasClaim(mate, k2) && data.hasClaim(mate, PopulationCap.CAPITAL_PREFIX + k2), "the teammate was not credited for a clear town");
		}
		finally {
			TeamViewerRegistry.unregisterTeamViewer(viewer);
			retire(e);
			remove(helper, c);
		}
		helper.succeed();
	}

	/* the per-player press times can be cleared, as the server stop does (its own batch: it clears every player's wait) */
	@GameTest(template = TEMPLATE, timeoutTicks = 40, batch = "capitalClaimPresses")
	public static void pressTimesClearedOnStop(GameTestHelper helper) {
		if (net.shadowmage.ancientwarfare.gametest.GameTestSupport.skipMockServerPlayerTestWithEpicFight(helper, "pressTimesClearedOnStop")) {
			return;
		}
		StructureEntry e = town(helper, null);
		CapitalClaimGameTests.Rec a = connected(helper, "aw_ccr_4", GameType.SURVIVAL);
		try {
			npc(helper, "faction.soldier", "empire", new BlockPos(12, 2, 12));
			press(helper, a);
			check(CapitalClaim.pressesKept() > 0, "no press kept");
			CapitalClaim.clearPresses(); //what the structure module's ServerStoppedEvent handler calls
			check(CapitalClaim.pressesKept() == 0, "presses kept after the server stopped: " + CapitalClaim.pressesKept());
		}
		finally {
			retire(e);
			remove(helper, a);
		}
		helper.succeed();
	}
}
