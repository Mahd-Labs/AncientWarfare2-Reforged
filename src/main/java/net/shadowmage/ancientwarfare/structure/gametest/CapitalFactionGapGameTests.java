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
import net.shadowmage.ancientwarfare.structure.gamedata.TownMap;
import net.shadowmage.ancientwarfare.structure.template.build.StructureBB;
import net.shadowmage.ancientwarfare.structure.town.TownBoundingArea;
import net.shadowmage.ancientwarfare.structure.town.TownTemplate;
import net.shadowmage.ancientwarfare.structure.town.WorldTownGenerator;

import java.util.List;
import java.util.Optional;

/*
 * Guaranteed capitals: the faction gap between an ordinary town and a reserved capital square, checked after the town
 * template is picked and the area cut to its max size (WorldTownGenerator.pickKeepingCapitalGap): 400 blocks
 * (capital_gap_same_faction) for a town of the square's faction, 800 (capital_gap_other_faction) for any other faction
 * or none, centre to centre. A pick that is too close is taken out and the selection runs again on the rest. The
 * selection here takes the first candidate, so the order of the list decides what is picked first.
 * Each test removes its reservations in the same tick, so no other test sees them.
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class CapitalFactionGapGameTests {
	private static final String TEMPLATE = "automation_empty";
	private static final int HALF_SQUARE = 14 * 16 / 2 + 25;
	/* the attempt's area before the cut: 10 x 10 chunks; the test towns' max size 4 cuts it to 5 x 5 chunks */
	private static final int AREA_CHUNKS = 10;
	private static final int TOWN_MAX = 4;

	private static void check(GameTestHelper helper, boolean condition, String message) {
		if (!condition) {
			helper.fail(message);
		}
	}

	private static TownMap townMap(ServerLevel level) {
		return AWGameData.INSTANCE.getPerWorldData(level, TownMap.class);
	}

	private static TownTemplate town(String name, String faction) {
		TownTemplate template = new TownTemplate();
		template.setTownTypeName(name);
		template.setTerritoryName(faction);
		template.setMinSize(3);
		template.setMaxSize(TOWN_MAX);
		template.setSelectionWeight(1);
		return template;
	}

	/* an attempt area on a far spot, chunk aligned */
	private static TownBoundingArea area(GameTestHelper helper, int index) {
		BlockPos far = helper.absolutePos(BlockPos.ZERO).offset(-15000, 0, -15000 - index * 3000);
		int cx = far.getX() >> 4;
		int cz = far.getZ() >> 4;
		return new TownBoundingArea(cx, cz, cx + AREA_CHUNKS - 1, cz + AREA_CHUNKS - 1, 60, 80);
	}

	/* the centre the area will have after the cut to TOWN_MAX */
	private static int[] cutCentre(TownBoundingArea area) {
		int minX = area.getChunkMinX() << 4;
		int minZ = area.getChunkMinZ() << 4;
		int maxX = ((area.getChunkMinX() + TOWN_MAX) << 4) + 15;
		int maxZ = ((area.getChunkMinZ() + TOWN_MAX) << 4) + 15;
		return new int[] {(minX + maxX) / 2, (minZ + maxZ) / 2};
	}

	private static TownMap.CapitalReservation reservation(ServerLevel level, int centreX, int centreZ, String faction) {
		return new TownMap.CapitalReservation(new StructureBB(new BlockPos(centreX - HALF_SQUARE, level.getMinBuildHeight(), centreZ - HALF_SQUARE),
				new BlockPos(centreX + HALF_SQUARE, level.getMaxBuildHeight(), centreZ + HALF_SQUARE)), faction);
	}

	/* the attempt's pick with a reservation of this faction at this distance east of the cut centre, the reservation removed after */
	private static Optional<TownTemplate> pickNear(GameTestHelper helper, int index, int distance, String faction, List<TownTemplate> templates) {
		ServerLevel level = helper.getLevel();
		TownBoundingArea area = area(helper, index);
		int[] centre = cutCentre(area);
		TownMap.CapitalReservation reserved = reservation(level, centre[0] + distance, centre[1], faction);
		TownMap towns = townMap(level);
		try {
			towns.addReservation(reserved);
			return WorldTownGenerator.pickKeepingCapitalGap(level, area, templates, candidates -> candidates.isEmpty() ? Optional.empty() : Optional.of(candidates.get(0)));
		}
		finally {
			towns.removeReservation(reserved);
		}
	}

	private static String name(Optional<TownTemplate> t) {
		return t.map(TownTemplate::getTownTypeName).orElse("nothing");
	}

	/* 28: a Norska town 600 blocks from a Norska reservation is picked; an Empire town at 600 is refused, at 900 picked */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "capital_faction_gap")
	public static void sameFactionKeeps400OtherFactions800(GameTestHelper helper) {
		check(helper, AWStructureStatics.capitalRegionsEnabled && AWStructureStatics.capitalGapSameFaction == 400 && AWStructureStatics.capitalGapOtherFaction == 800,
				"the capital keys are not at their defaults (on, 400, 800)");
		TownTemplate norska = town("gametest_gap_norska", "norska");
		TownTemplate empire = town("gametest_gap_empire", "empire");
		Optional<TownTemplate> norskaAt600 = pickNear(helper, 0, 600, "norska", List.of(norska));
		Optional<TownTemplate> empireAt600 = pickNear(helper, 1, 600, "norska", List.of(empire));
		Optional<TownTemplate> empireAt900 = pickNear(helper, 2, 900, "norska", List.of(empire));
		check(helper, norskaAt600.isPresent(), "a Norska town 600 blocks from a Norska reservation was refused");
		check(helper, empireAt600.isEmpty(), "an Empire town 600 blocks from a Norska reservation was picked");
		check(helper, empireAt900.isPresent(), "an Empire town 900 blocks from a Norska reservation was refused");
		helper.succeed();
	}

	/* 29: re-pick: at 600 blocks from a Norska reservation, with the Empire town picked first, the Norska town is placed */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "capital_faction_gap")
	public static void tooCloseTemplateIsPickedAgain(GameTestHelper helper) {
		TownTemplate empire = town("gametest_gap_empire", "empire");
		TownTemplate norska = town("gametest_gap_norska", "norska");
		Optional<TownTemplate> picked = pickNear(helper, 3, 600, "norska", List.of(empire, norska));
		check(helper, picked.isPresent() && picked.get() == norska, "the attempt picked " + name(picked) + ", not the Norska town");
		Optional<TownTemplate> none = pickNear(helper, 4, 600, "norska", List.of(empire, town("gametest_gap_nogg", "nogg")));
		check(helper, none.isEmpty(), "with no Norska town left the attempt picked " + name(none));
		helper.succeed();
	}

	/* 31: a town of no faction (empty territory name) keeps the other-faction gap: refused at 600, picked at 900 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "capital_faction_gap")
	public static void noFactionKeepsTheOtherFactionGap(GameTestHelper helper) {
		TownTemplate plain = town("gametest_gap_plain", "");
		Optional<TownTemplate> at600 = pickNear(helper, 5, 600, "norska", List.of(plain));
		Optional<TownTemplate> at900 = pickNear(helper, 6, 900, "norska", List.of(plain));
		check(helper, at600.isEmpty(), "a town of no faction 600 blocks from a reservation was picked");
		check(helper, at900.isPresent(), "a town of no faction 900 blocks from a reservation was refused");
		helper.succeed();
	}

	/*
	 * 32: with capital_gap_same_faction 0 a Norska town stands right beside a Norska square (its centre 300 blocks from
	 * the square's, the areas touching); the square still refuses a structure box that overlaps it
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "capital_faction_gap_keys")
	public static void sameFactionGapZeroStillKeepsTheSquare(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		int saved = AWStructureStatics.capitalGapSameFaction;
		Optional<TownTemplate> beside;
		boolean overlapRefused;
		try {
			AWStructureStatics.capitalGapSameFaction = 0;
			TownTemplate norska = town("gametest_gap_norska", "norska");
			int halfTown = (TOWN_MAX + 1) * 16 / 2;
			beside = pickNear(helper, 7, HALF_SQUARE + halfTown + 1, "norska", List.of(norska));
			TownBoundingArea area = area(helper, 8);
			int[] centre = cutCentre(area);
			TownMap.CapitalReservation reserved = reservation(level, centre[0], centre[1], "norska");
			TownMap towns = townMap(level);
			try {
				towns.addReservation(reserved);
				overlapRefused = towns.intersectsWithTown(new StructureBB(new BlockPos(centre[0] + HALF_SQUARE - 3, 60, centre[1]), new BlockPos(centre[0] + HALF_SQUARE + 3, 70, centre[1] + 6)));
			}
			finally {
				towns.removeReservation(reserved);
			}
		}
		finally {
			AWStructureStatics.capitalGapSameFaction = saved;
		}
		check(helper, beside.isPresent(), "with capital_gap_same_faction 0 a Norska town beside a Norska square was refused");
		check(helper, overlapRefused, "a structure box overlapping the reserved square was not refused (intersectsWithTown)");
		helper.succeed();
	}
}
