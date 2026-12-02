package net.shadowmage.ancientwarfare.npc.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.npc.borders.TownBorders;
import net.shadowmage.ancientwarfare.npc.entity.faction.NpcFaction;
import net.shadowmage.ancientwarfare.npc.init.AWNPCBlocks;
import net.shadowmage.ancientwarfare.npc.tile.TileCapitalHall;
import net.shadowmage.ancientwarfare.npc.xmod.IStructureHooks.ClaimResult;
import net.shadowmage.ancientwarfare.npc.xmod.NpcXmod;
import net.shadowmage.ancientwarfare.structure.gamedata.StructureEntry;
import net.shadowmage.ancientwarfare.structure.gamedata.StructureMap;
import net.shadowmage.ancientwarfare.structure.init.AWStructureBlocks;
import net.shadowmage.ancientwarfare.structure.template.build.StructureBB;
import net.shadowmage.ancientwarfare.structure.tile.TileProtectionFlag;
import net.shadowmage.ancientwarfare.structure.town.CapitalHallPlacer;
import net.shadowmage.ancientwarfare.structure.util.CapitalArea;
import net.shadowmage.ancientwarfare.structure.util.CapitalClaim;

import java.util.List;

import static net.shadowmage.ancientwarfare.npc.gametest.CapitalClaimGameTests.*;

/*
 * A capital hall that stands below or above its town's box (the Undead hall in the catacombs under the graveyard, a
 * hall in a tower): the hall is still its town's hall and inside its own area, the claim works there, hostile NPCs and
 * spawners next to it (outside the old town box) keep the town from being clear, and the town hall rule, the flag rule
 * and the borders box all reach it: a capital is its town's footprint over the world's full height.
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class CapitalAreaGameTests {
	private static final String TEMPLATE = "npc_empty";
	private static final String TOWN = "EmpireWalledCity";

	/* a capital entry over the test area's x and z with the given y range (relative), its hall at HALL set as generation does */
	private static StructureEntry townWithBox(GameTestHelper helper, int relMinY, int relMaxY) {
		BlockPos min = helper.absolutePos(new BlockPos(0, relMinY, 0));
		BlockPos max = helper.absolutePos(new BlockPos(15, relMaxY, 15));
		StructureEntry e = new StructureEntry(new StructureBB(min, max), TOWN, 300, min.getX() >> 4, min.getZ() >> 4);
		StructureMap.get(helper.getLevel()).setGeneratedAt(helper.getLevel(), min.getX(), min.getZ(), e, false);
		CapitalHallPlacer.putHall(helper.getLevel(), e, helper.absolutePos(HALL));
		return e;
	}

	private static void reset(GameTestHelper helper, Rec r) {
		hall(helper).lastClaimTry = Long.MIN_VALUE / 2;
		CapitalClaim.forgetPress(r.player().getUUID());
		r.bar().clear();
	}

	/* the hall is found as its town's hall, lies in its own area, and the borders box holds it */
	private static void hallBelongs(GameTestHelper helper, StructureEntry e, String what) {
		BlockPos abs = helper.absolutePos(HALL);
		check(helper.getLevel().getBlockState(abs).is(AWNPCBlocks.CAPITAL_HALL.get()), what + ": no hall");
		check(CapitalClaim.capitalEntryAt(helper.getLevel(), abs).map(x -> x == e).orElse(false), what + ": the hall's town is not found at the hall");
		check(NpcXmod.structure().capitalAt(helper.getLevel(), abs).isPresent(), what + ": capitalAt at the hall is empty");
		TileCapitalHall t = hall(helper);
		check(t.inArea(abs) && t.getAreaBox().contains(abs.getX() + 0.5, abs.getY() + 0.5, abs.getZ() + 0.5), what + ": the hall is outside its own area " + t.getAreaMin() + " " + t.getAreaMax());
		StructureBB area = CapitalArea.box(helper.getLevel(), e);
		check(area.min.getY() <= helper.getLevel().getMinBuildHeight() && area.max.getY() >= helper.getLevel().getMaxBuildHeight() - 1 && area.contains(abs),
				what + ": the area " + area.min + " " + area.max + " is not the footprint over the world's height");
		check(t.getAreaMin().equals(area.min) && t.getAreaMax().equals(area.max), what + ": the tile's area is not the capital area");
	}

	/*
	 * The hall 4 blocks below the town box (the Undead catacombs): the hall is the town's; an NPC and a spawner beside
	 * the hall, both under the old box, keep the town from being clear; with them gone the survival claim works.
	 */
	@GameTest(template = TEMPLATE, timeoutTicks = 60, batch = "capitalArea")
	public static void hallBelowTheBoxClaimsAndScansBelow(GameTestHelper helper) {
		if (net.shadowmage.ancientwarfare.gametest.GameTestSupport.skipMockServerPlayerTestWithEpicFight(helper, "hallBelowTheBoxClaimsAndScansBelow")) {
			return;
		}
		StructureEntry e = townWithBox(helper, 6, 12);
		Rec a = connected(helper, "aw_ca_below", GameType.SURVIVAL);
		NpcFaction soldier = null;
		try {
			check(!e.getBB().contains(helper.absolutePos(HALL)), "the test hall is inside the town box");
			hallBelongs(helper, e, "below");
			soldier = npc(helper, "faction.soldier", "empire", new BlockPos(12, 2, 12));
			ClaimResult r = press(helper, a);
			check(!r.claimed() && r.line1() != null && key(r.line1()).equals("guistrings.capital.enemies"), "an NPC under the old box did not refuse: " + r);
			soldier.discard();
			soldier = null;
			spawner(helper, new BlockPos(12, 2, 2), AncientWarfare.MOD_ID + ":faction.soldier");
			reset(helper, a);
			r = press(helper, a);
			check(!r.claimed() && r.line1() != null && key(r.line1()).equals("guistrings.capital.spawner"), "a spawner under the old box did not refuse: " + r);
			spawner(helper, new BlockPos(12, 2, 2), "minecraft:pig");
			reset(helper, a);
			r = press(helper, a);
			check(r.claimed() && hall(helper).isClaimed() && a.player().getUUID().equals(e.getCapitalOwner()), "the claim below the box: " + r);
		}
		finally {
			if (soldier != null) {
				soldier.discard();
			}
			retire(e);
			remove(helper, a);
		}
		helper.succeed();
	}

	/*
	 * The hall far above the town box (a tower; 30 blocks over its top): the hall is the town's and in its area; an NPC
	 * beside the hall refuses; the claim works.
	 */
	@GameTest(template = TEMPLATE, timeoutTicks = 60, batch = "capitalArea")
	public static void hallAboveTheBoxClaims(GameTestHelper helper) {
		if (net.shadowmage.ancientwarfare.gametest.GameTestSupport.skipMockServerPlayerTestWithEpicFight(helper, "hallAboveTheBoxClaims")) {
			return;
		}
		StructureEntry e = townWithBox(helper, -40, -28);
		Rec a = connected(helper, "aw_ca_above", GameType.SURVIVAL);
		NpcFaction soldier = null;
		try {
			check(e.getBB().max.getY() < helper.absolutePos(HALL).getY(), "the test hall is not above the box");
			hallBelongs(helper, e, "above");
			soldier = npc(helper, "faction.soldier", "empire", new BlockPos(12, 2, 12));
			ClaimResult r = press(helper, a);
			check(!r.claimed() && r.line1() != null && key(r.line1()).equals("guistrings.capital.enemies"), "an NPC beside the hall did not refuse: " + r);
			soldier.discard();
			soldier = null;
			spawner(helper, new BlockPos(12, 3, 2), AncientWarfare.MOD_ID + ":faction.soldier");
			reset(helper, a);
			r = press(helper, a);
			check(!r.claimed() && r.line1() != null && key(r.line1()).equals("guistrings.capital.spawner"), "a spawner above the band did not refuse: " + r);
			spawner(helper, new BlockPos(12, 3, 2), "minecraft:pig");
			reset(helper, a);
			r = press(helper, a);
			check(r.claimed() && hall(helper).isClaimed(), "the claim above the box: " + r);
			TownBorders.Border b = TownBorders.borderFor(hall(helper), a.player());
			BlockPos abs = helper.absolutePos(HALL);
			check(b != null && b.min().equals(e.getBB().min) && b.max().equals(new BlockPos(e.getBB().max.getX(), abs.getY() + 2, e.getBB().max.getZ())),
					"the borders box is not the town band stretched up to the hall and its head room: " + b);
		}
		finally {
			if (soldier != null) {
				soldier.discard();
			}
			retire(e);
			remove(helper, a);
		}
		helper.succeed();
	}

	/*
	 * The hall below the town box: the town hall rule and the flag rule hold next to the hall (outside the old box), and
	 * the borders box sent for the hall holds it. One block outside the area, the rules don't hold.
	 */
	@GameTest(template = TEMPLATE, timeoutTicks = 60, batch = "capitalArea")
	public static void rulesAndBordersReachTheHallBelow(GameTestHelper helper) {
		if (net.shadowmage.ancientwarfare.gametest.GameTestSupport.skipMockServerPlayerTestWithEpicFight(helper, "rulesAndBordersReachTheHallBelow")) {
			return;
		}
		StructureEntry e = townWithBox(helper, 6, 12);
		Rec owner = connected(helper, "aw_ca_rules_o", GameType.SURVIVAL);
		Rec other = connected(helper, "aw_ca_rules_x", GameType.SURVIVAL);
		try {
			//before the claim: a town hall next to the hall is refused (claim first), a flag there too
			BlockPos spot = new BlockPos(10, 3, 10);
			check(!place(helper, owner, spot) && owner.barKeys().contains("guistrings.capital.claim_first"), "a town hall under the box in an unclaimed capital: " + owner.barKeys());
			BlockPos flagRel = new BlockPos(9, 2, 4);
			helper.setBlock(flagRel, AWStructureBlocks.PROTECTION_FLAG.get());
			TileProtectionFlag flag = helper.getBlockEntity(flagRel);
			owner.bar().clear();
			flag.onActivatedBy(owner.player());
			check(!flag.isPlayerOwned() && owner.barKeys().equals(List.of("guistrings.capital.claim_first")), "a flag under the box in an unclaimed capital: " + owner.barKeys());
			check(press(helper, owner).claimed(), "not claimed");
			flag.onActivatedBy(other.player());
			check(!flag.isPlayerOwned() && other.barKeys().contains("guistrings.capital.taken"), "another side took the flag under the box: " + other.barKeys());
			flag.onActivatedBy(owner.player());
			check(flag.isPlayerOwned() && flag.getOwner().getUUID().equals(owner.player().getUUID()), "the claimer's side did not get the flag under the box");
			check(!place(helper, other, spot) && other.barKeys().contains("guistrings.capital.taken"), "another side placed a town hall under the box: " + other.barKeys());
			//the borders box of the hall holds the hall
			//the borders box: the town's x and z, its ground band stretched down to the hall (not the world's whole height)
			TownBorders.Border b = TownBorders.borderFor(hall(helper), owner.player());
			BlockPos abs = helper.absolutePos(HALL);
			check(b != null && b.min().equals(new BlockPos(e.getBB().min.getX(), abs.getY(), e.getBB().min.getZ())) && b.max().equals(e.getBB().max),
					"the borders box is not the town band stretched to the hall: " + b + ", town " + e.getBB().min + " " + e.getBB().max + ", hall " + abs);
			//beside the footprint the rules are those of any place
			check(!CapitalClaim.capitalEntryAt(helper.getLevel(), helper.absolutePos(new BlockPos(-1, 2, 4))).map(x -> x == e).orElse(false), "a block beside the footprint is in the capital");
		}
		finally {
			retire(e);
			remove(helper, owner, other);
		}
		helper.succeed();
	}
}
