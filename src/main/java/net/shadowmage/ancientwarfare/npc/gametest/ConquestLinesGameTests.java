package net.shadowmage.ancientwarfare.npc.gametest;

import com.google.gson.JsonObject;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.core.gametest.ConfigEntryLabelGameTests;
import net.shadowmage.ancientwarfare.npc.gamedata.PopulationCap;
import net.shadowmage.ancientwarfare.npc.gamedata.ScoutReport;
import net.shadowmage.ancientwarfare.structure.gamedata.StructureEntry;
import net.shadowmage.ancientwarfare.structure.tile.TileProtectionFlag;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/*
 * Conquest lines: singular forms of the team credit and away lines (and that they fit a chat line), the structures tab
 * with conquest off (the off line alone), and the town hall line in a structure held through any of its flags.
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class ConquestLinesGameTests {
	private static final String TEMPLATE = "npc_empty";
	/* the chat box's default width in GUI pixels */
	private static final int CHAT_WIDTH = 320;

	private static void check(boolean condition, String message) {
		if (!condition) {
			throw new GameTestAssertException(message);
		}
	}

	private static String key(Component c) {
		return c.getContents() instanceof TranslatableContents t ? t.getKey() : c.getString();
	}

	private static Object[] args(Component c) {
		return c.getContents() instanceof TranslatableContents t ? t.getArgs() : new Object[0];
	}

	@GameTest(template = TEMPLATE, timeoutTicks = 20, batch = "conquestLines")
	public static void singularCreditAndAwayLines(GameTestHelper helper) throws Exception {
		Component one = PopulationCap.teamCreditedLine(1, 1);
		check(key(one).equals("guistrings.npc.pop.team_credited_one") && Arrays.equals(args(one), new Object[] {1, 1}), "1 member, 1 offline: " + key(one) + " " + Arrays.toString(args(one)));
		Component oneAll = PopulationCap.teamCreditedLine(1, 0);
		check(key(oneAll).equals("guistrings.npc.pop.team_credited_all_one"), "1 member online: " + key(oneAll));
		check(key(PopulationCap.teamCreditedLine(2, 1)).equals("guistrings.npc.pop.team_credited"), "2 members: " + key(PopulationCap.teamCreditedLine(2, 1)));
		check(key(PopulationCap.teamCreditedLine(2, 0)).equals("guistrings.npc.pop.team_credited_all"), "2 members online");
		check(key(PopulationCap.awayLine(1)).equals("guistrings.npc.pop.away_one"), "away 1: " + key(PopulationCap.awayLine(1)));
		check(key(PopulationCap.awayLine(3)).equals("guistrings.npc.pop.away"), "away 3: " + key(PopulationCap.awayLine(3)));
		JsonObject en = ScoutReportGameTests.lang("en_us");
		JsonObject de = ScoutReportGameTests.lang("de_de");
		String enOne = ScoutReportGameTests.fill(en, "guistrings.npc.pop.team_credited_one", 1, 1);
		check(enOne.equals("Credited to 1 team member (1 offline)."), "EN: " + enOne);
		String deAway = ScoutReportGameTests.fill(de, "guistrings.npc.pop.away_one", 1);
		check(deAway.equals("Während du weg warst, hat dein Team 1 Bauwerk erobert."), "DE: " + deAway);
		List<String> problems = new ArrayList<>();
		for (JsonObject l : new JsonObject[] {en, de}) {
			String[] lines = {
					ScoutReportGameTests.fill(l, "guistrings.npc.pop.team_credited_one", 1, 1),
					ScoutReportGameTests.fill(l, "guistrings.npc.pop.team_credited_all_one", 1),
					ScoutReportGameTests.fill(l, "guistrings.npc.pop.away_one", 1),
			};
			for (String line : lines) {
				int w = ConfigEntryLabelGameTests.width(line);
				if (w > CHAT_WIDTH) {
					problems.add("\"" + line + "\" " + w + " > " + CHAT_WIDTH);
				}
			}
		}
		check(problems.isEmpty(), String.join("; ", problems));
		helper.succeed();
	}

	@GameTest(template = TEMPLATE, timeoutTicks = 20, batch = "conquestLines")
	public static void scoutTabOffShowsOffLineOnly(GameTestHelper helper) {
		check(ScoutReport.emptyKeys(true).equals(List.of("guistrings.npc.th.sc.off")), "conquest off: " + ScoutReport.emptyKeys(true));
		check(ScoutReport.emptyKeys(false).equals(List.of("guistrings.npc.th.sc.empty", "guistrings.npc.th.sc.empty2")), "empty list: " + ScoutReport.emptyKeys(false));
		helper.succeed();
	}

	/* a structure with two flags, conquered through the flag the map does not record: the placer still hears the line */
	@GameTest(template = TEMPLATE, timeoutTicks = 40, batch = "scoutHall")
	public static void hallInStructureHeldThroughOtherFlag(GameTestHelper helper) {
		ScoutReportGameTests.floor(helper);
		ScoutReportGameTests.Watching owner = new ScoutReportGameTests.Watching(helper, "aw_cl_owner");
		ScoutReportGameTests.Watching stranger = new ScoutReportGameTests.Watching(helper, "aw_cl_stranger");
		StructureEntry e = ScoutReportGameTests.areaEntry(helper, "aw_cl_twoflags", 120, 6);
		TileProtectionFlag first = ScoutReportGameTests.flag(helper, new BlockPos(4, 2, 4));
		ScoutReportGameTests.flag(helper, new BlockPos(11, 2, 11));
		check(helper.absolutePos(new BlockPos(11, 2, 11)).equals(e.getProtectionFlagPos()), "the map records the second flag: " + e.getProtectionFlagPos());
		first.onActivatedBy(owner);
		check(first.isPlayerOwned() && e.getConquered(), "the first flag did not conquer the structure");
		ScoutReportGameTests.placeHall(helper, new BlockPos(8, 2, 8), owner);
		check(owner.saw("guistrings.npc.th.covers"), "held through the first flag: no covers line, got " + owner.actionBar);
		ScoutReportGameTests.placeHall(helper, new BlockPos(9, 2, 8), stranger);
		check(!stranger.saw("guistrings.npc.th.covers") && !stranger.saw("guistrings.npc.th.reaches_past"), "a stranger heard " + stranger.actionBar);
		helper.succeed();
	}
}
