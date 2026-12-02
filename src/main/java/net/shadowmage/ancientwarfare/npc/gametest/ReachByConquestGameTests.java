package net.shadowmage.ancientwarfare.npc.gametest;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.core.gametest.ConfigEntryLabelGameTests;
import net.shadowmage.ancientwarfare.npc.config.AWNPCStatics;
import net.shadowmage.ancientwarfare.npc.gamedata.PopulationCap;
import net.shadowmage.ancientwarfare.npc.gamedata.PopulationData;
import net.shadowmage.ancientwarfare.npc.init.AWNPCBlocks;
import net.shadowmage.ancientwarfare.npc.tile.TileTownHall;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/*
 * Town hall reach by conquest: the range stepper's top is the owner's reach, town_hall_max_range plus
 * conquest_reach_per_claim per conquest up to town_reach_max; without conquest no_conquest_reach. A hall already
 * above its owner's reach keeps its range and can only go down.
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class ReachByConquestGameTests {
	private static final String TEMPLATE = "npc_empty";

	private static void check(boolean condition, String message) {
		if (!condition) {
			throw new GameTestAssertException(message);
		}
	}

	private static UUID id(String name) {
		return UUID.nameUUIDFromBytes(name.getBytes(StandardCharsets.UTF_8));
	}

	private static int reachAt(ServerLevel level, UUID owner, int conquests) {
		PopulationData.get(level).setGranted(owner, conquests);
		return PopulationCap.reachFor(level, owner);
	}

	@GameTest(template = TEMPLATE, timeoutTicks = 20, batch = "reachConquest")
	public static void reachGrowsTenPerConquestToThreeHundred(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		UUID owner = id("aw_reach_grow");
		check(reachAt(level, owner, 0) == 100, "no conquests: 100, got " + PopulationCap.reachFor(level, owner));
		check(reachAt(level, owner, 5) == 150, "5 conquests: 150, got " + PopulationCap.reachFor(level, owner));
		check(PopulationCap.reachNote(level, owner) == 1, "below the top conquests raise it (note 1)");
		check(reachAt(level, owner, 20) == 300, "20 conquests: 300, got " + PopulationCap.reachFor(level, owner));
		check(reachAt(level, owner, 30) == 300, "30 conquests: still 300, got " + PopulationCap.reachFor(level, owner));
		check(PopulationCap.reachNote(level, owner) == 2, "at 300 the note says highest (2)");
		helper.succeed();
	}

	@GameTest(template = TEMPLATE, timeoutTicks = 20, batch = "reachConquestConfig")
	public static void reachFollowsTheConfig(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		UUID owner = id("aw_reach_cfg");
		int per = AWNPCStatics.conquestReachPerClaim, max = AWNPCStatics.townReachMax, base = AWNPCStatics.townMaxRange;
		List<String> wrong = new ArrayList<>();
		try {
			AWNPCStatics.conquestReachPerClaim = 20;
			AWNPCStatics.townReachMax = 250;
			if (reachAt(level, owner, 5) != 200) wrong.add("20 per claim, 5 conquests: 200, got " + PopulationCap.reachFor(level, owner));
			if (reachAt(level, owner, 20) != 250) wrong.add("max 250: 250, got " + PopulationCap.reachFor(level, owner));
			AWNPCStatics.conquestReachPerClaim = 10;
			AWNPCStatics.townReachMax = 300;
			AWNPCStatics.townMaxRange = 50;
			if (reachAt(level, owner, 5) != 100) wrong.add("town_hall_max_range 50: 50 + 50 = 100, got " + PopulationCap.reachFor(level, owner));
			AWNPCStatics.townMaxRange = 400;
			if (reachAt(level, owner, 5) != 400) wrong.add("town_hall_max_range 400 above town_reach_max: 400, got " + PopulationCap.reachFor(level, owner));
			if (PopulationCap.reachNote(level, owner) != 0) wrong.add("town_hall_max_range above the max: note 0 (fixed)");
			AWNPCStatics.townMaxRange = 100;
			AWNPCStatics.conquestReachPerClaim = 0;
			if (reachAt(level, owner, 5) != 100) wrong.add("0 per claim: 100, got " + PopulationCap.reachFor(level, owner));
		} finally {
			AWNPCStatics.conquestReachPerClaim = per;
			AWNPCStatics.townReachMax = max;
			AWNPCStatics.townMaxRange = base;
		}
		check(wrong.isEmpty(), String.join("; ", wrong));
		helper.succeed();
	}

	@GameTest(template = TEMPLATE, timeoutTicks = 20, batch = "reachConquestOff")
	public static void reachWithoutConquestFromConfig(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		UUID owner = id("aw_reach_off");
		boolean enabled = AWNPCStatics.conquestEnabled;
		int fixed = AWNPCStatics.noConquestReach, base = AWNPCStatics.townMaxRange;
		List<String> wrong = new ArrayList<>();
		try {
			AWNPCStatics.conquestEnabled = false;
			if (reachAt(level, owner, 10) != 100) wrong.add("conquest off: no_conquest_reach 100 whatever the conquests, got " + PopulationCap.reachFor(level, owner));
			if (PopulationCap.reachNote(level, owner) != 0) wrong.add("conquest off: note 0");
			AWNPCStatics.noConquestReach = 180;
			if (PopulationCap.reachFor(level, owner) != 180) wrong.add("no_conquest_reach 180, got " + PopulationCap.reachFor(level, owner));
			AWNPCStatics.townMaxRange = 250;
			if (PopulationCap.reachFor(level, owner) != 250) wrong.add("town_hall_max_range 250 above it: 250, got " + PopulationCap.reachFor(level, owner));
		} finally {
			AWNPCStatics.conquestEnabled = enabled;
			AWNPCStatics.noConquestReach = fixed;
			AWNPCStatics.townMaxRange = base;
		}
		check(wrong.isEmpty(), String.join("; ", wrong));
		helper.succeed();
	}

	private static TileTownHall ownedHall(GameTestHelper helper, String ownerName) {
		BlockPos rel = new BlockPos(8, 2, 8);
		helper.setBlock(rel, AWNPCBlocks.TOWN_HALL.get());
		if (!(helper.getBlockEntity(rel) instanceof TileTownHall hall)) {
			throw new GameTestAssertException("no town hall tile");
		}
		hall.setOwner(new FakePlayer(helper.getLevel(), new GameProfile(id(ownerName), ownerName)));
		return hall;
	}

	@GameTest(template = TEMPLATE, timeoutTicks = 20, batch = "reachConquest")
	public static void hallRangeStopsAtOwnersReach(GameTestHelper helper) {
		TileTownHall hall = ownedHall(helper, "aw_reach_hall");
		PopulationData.get(helper.getLevel()).setGranted(id("aw_reach_hall"), 5);
		check(hall.getRange() == 100, "a new hall starts at 100, got " + hall.getRange());
		check(hall.reachLimit() == 150, "the owner's reach with 5 conquests: 150, got " + hall.reachLimit());
		hall.setRange(300);
		check(hall.getRange() == 150, "asked 300: capped at the reach 150, got " + hall.getRange());
		hall.setRange(120);
		check(hall.getRange() == 120, "asked 120: 120, got " + hall.getRange());
		helper.succeed();
	}

	@GameTest(template = TEMPLATE, timeoutTicks = 20, batch = "reachConquest")
	public static void hallAboveReachKeepsAndOnlyGoesDown(GameTestHelper helper) {
		TileTownHall hall = ownedHall(helper, "aw_reach_old");
		PopulationData.get(helper.getLevel()).setGranted(id("aw_reach_old"), 0);
		CompoundTag saved = new CompoundTag();
		hall.writeToNBT(saved);
		saved.putInt("range", 500);
		hall.readFromNBT(saved);
		check(hall.getRange() == 500, "a saved range of 500 above the reach loads as 500, got " + hall.getRange());
		hall.setRange(600);
		check(hall.getRange() == 500, "asked 600: stays 500 (above the reach, no higher), got " + hall.getRange());
		hall.setRange(400);
		check(hall.getRange() == 400, "asked 400: 400, got " + hall.getRange());
		hall.setRange(450);
		check(hall.getRange() == 400, "asked 450 after 400: stays 400 (the reach is 100), got " + hall.getRange());
		hall.setRange(80);
		check(hall.getRange() == 80, "asked 80: 80, got " + hall.getRange());
		hall.setRange(100);
		check(hall.getRange() == 100, "back up to the reach 100, got " + hall.getRange());
		helper.succeed();
	}

	@GameTest(template = TEMPLATE, timeoutTicks = 20, batch = "reachConquest")
	public static void hallLoadedRangeHasACeiling(GameTestHelper helper) {
		TileTownHall hall = ownedHall(helper, "aw_reach_forged");
		CompoundTag saved = new CompoundTag();
		hall.writeToNBT(saved);
		saved.putInt("range", 1000);
		hall.readFromNBT(saved);
		check(hall.getRange() == 1000, "a saved range of 1000 loads as 1000, got " + hall.getRange());
		saved.putInt("range", 1_000_000);
		hall.readFromNBT(saved);
		check(hall.getRange() == TileTownHall.maxSavedRange() && hall.getRange() == 1000,
				"a range of 1,000,000 loads at the ceiling 1000 (defaults), got " + hall.getRange());
		helper.succeed();
	}

	private static JsonObject lang(String code) throws Exception {
		try (InputStream in = ReachByConquestGameTests.class.getResourceAsStream("/assets/" + AncientWarfare.MOD_ID + "/lang/" + code + ".json")) {
			if (in == null) {
				throw new IllegalStateException("no " + code + ".json on the class path");
			}
			return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
		}
	}

	@GameTest(template = TEMPLATE, timeoutTicks = 20, batch = "reachConquest")
	public static void reachStringsFitAndLabelsFinal(GameTestHelper helper) throws Exception {
		List<String> problems = new ArrayList<>();
		for (String code : new String[] {"en_us", "de_de"}) {
			JsonObject l = lang(code);
			String[][] lines = {
					{"guistrings.npc.th.s.range_reach", "184", "300", "10"},
					{"guistrings.npc.th.s.range_reach_max", "184", "300"},
					{"guistrings.npc.th.s.range_above", "184", "300"},
					{"guistrings.npc.th.blocks_of", "80", "300"},
			};
			for (String[] line : lines) {
				if (!l.has(line[0])) {
					problems.add(code + " no " + line[0]);
					continue;
				}
				Object[] args = java.util.Arrays.copyOfRange(line, 2, line.length);
				String text = String.format(java.util.Locale.ROOT, l.get(line[0]).getAsString(), args);
				int w = ConfigEntryLabelGameTests.width(text);
				if (w > Integer.parseInt(line[1])) {
					problems.add(code + " \"" + text + "\" " + w + " > " + line[1]);
				}
			}
			for (String key : new String[] {"conquest_reach_per_claim", "town_reach_max", "no_conquest_reach"}) {
				String label = l.get("ancientwarfare.configuration." + key).getAsString();
				if (label.contains("not yet") || label.contains("später")) {
					problems.add(code + " " + key + " still says \"" + label + "\"");
				}
			}
		}
		check(problems.isEmpty(), String.join("; ", problems));
		helper.succeed();
	}
}
