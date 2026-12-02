package net.shadowmage.ancientwarfare.npc.gametest;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.core.gametest.ConfigEntryLabelGameTests;
import net.shadowmage.ancientwarfare.npc.config.AWNPCStatics;
import net.shadowmage.ancientwarfare.npc.container.ContainerTownHall;
import net.shadowmage.ancientwarfare.npc.gamedata.ScoutReport;
import net.shadowmage.ancientwarfare.npc.init.AWNPCBlocks;
import net.shadowmage.ancientwarfare.npc.tile.TileTownHall;
import net.shadowmage.ancientwarfare.structure.gamedata.StructureEntry;
import net.shadowmage.ancientwarfare.structure.gamedata.StructureMap;
import net.shadowmage.ancientwarfare.structure.init.AWStructureBlocks;
import net.shadowmage.ancientwarfare.structure.template.build.StructureBB;
import net.shadowmage.ancientwarfare.structure.tile.TileProtectionFlag;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/*
 * The town hall's structures tab (unclaimed structures near the hall, from the saved structure map) and the action bar line
 * when a town hall is placed inside a structure the placer's side conquered.
 * List tests use their own far-away spot (structure map entries only, no blocks there) so other tests' structures
 * are never near.
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class ScoutReportGameTests {
	private static final String TEMPLATE = "npc_empty";

	private static void check(boolean condition, String message) {
		if (!condition) {
			throw new GameTestAssertException(message);
		}
	}

	/* a structure map entry (box 11 x 11 around x, z), registered at its own chunk; flagged = flag position at its centre */
	private static StructureEntry entry(ServerLevel level, String name, int value, int x, int z, boolean flagged) {
		BlockPos min = new BlockPos(x - 5, 60, z - 5);
		BlockPos max = new BlockPos(x + 5, 70, z + 5);
		StructureEntry e = new StructureEntry(new StructureBB(min, max), name, value, min.getX() >> 4, min.getZ() >> 4);
		StructureMap.get(level).setGeneratedAt(level, min.getX(), min.getZ(), e, false);
		if (flagged) {
			e.setProtectionFlagPos(new BlockPos(x, 64, z));
		}
		return e;
	}

	private static String rows(List<ScoutReport.Row> rows) {
		return rows.toString();
	}

	@GameTest(template = TEMPLATE, timeoutTicks = 20, batch = "scoutReport")
	public static void scoutListsFlaggedUnclaimedOnly(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		BlockPos c = new BlockPos(2_000_000, 64, 2_000_000);
		entry(level, "NorskaRaiderSteading", 100, c.getX() + 212, c.getZ() - 212, true);
		entry(level, "aw_sc_small", 30, c.getX() - 150, c.getZ(), true);
		entry(level, "aw_sc_noflag", 100, c.getX(), c.getZ() + 150, false);
		List<ScoutReport.Row> rows = ScoutReport.build(level, c);
		check(rows.size() == 1, "only the flagged entry worth at least 1 shows, got " + rows(rows));
		ScoutReport.Row r = rows.get(0);
		check(r.name().equals("Norska Raider Steading") && r.dir().equals("ne") && r.dist() == 300 && r.worth() == 2,
				"Norska Raider Steading NE 300 blocks counts 2, got " + r);
		helper.succeed();
	}

	@GameTest(template = TEMPLATE, timeoutTicks = 20, batch = "scoutReport")
	public static void scoutNearestEightWithinRadius(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		BlockPos c = new BlockPos(2_100_000, 64, 2_000_000);
		for (int i = 9; i >= 0; i--) {
			entry(level, "aw_sc_ten" + i, 200, c.getX() + 100 + 20 * i, c.getZ(), true);
		}
		List<ScoutReport.Row> rows = ScoutReport.build(level, c);
		check(rows.size() == 8, "8 of 10 show, got " + rows(rows));
		for (int i = 0; i < 8; i++) {
			check(rows.get(i).dist() == 100 + 20 * i && rows.get(i).dir().equals("e") && rows.get(i).worth() == 3,
					"row " + i + " is the " + (i + 1) + ". nearest (" + (100 + 20 * i) + " E, counts 3), got " + rows(rows));
		}
		BlockPos far = new BlockPos(2_200_000, 64, 2_000_000);
		entry(level, "aw_sc_inside", 100, far.getX() - 990, far.getZ(), true);
		entry(level, "aw_sc_outside", 100, far.getX(), far.getZ() + AWNPCStatics.scoutReportRadius + 10, true);
		List<ScoutReport.Row> farRows = ScoutReport.build(level, far);
		check(farRows.size() == 1 && farRows.get(0).name().equals("aw_sc_inside") && farRows.get(0).dir().equals("w"),
				"990 W shows, radius + 10 doesn't, got " + rows(farRows));
		helper.succeed();
	}

	@GameTest(template = TEMPLATE, timeoutTicks = 20, batch = "scoutReportConfig")
	public static void scoutRadiusConfigShrinksList(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		BlockPos c = new BlockPos(2_300_000, 64, 2_000_000);
		for (int i = 0; i < 10; i++) {
			entry(level, "aw_sc_cfg" + i, 200, c.getX(), c.getZ() + 100 + 20 * i, true);
		}
		int radius = AWNPCStatics.scoutReportRadius;
		List<ScoutReport.Row> rows;
		try {
			AWNPCStatics.scoutReportRadius = 200;
			rows = ScoutReport.build(level, c);
		} finally {
			AWNPCStatics.scoutReportRadius = radius;
		}
		check(rows.size() == 6 && rows.get(5).dist() == 200 && rows.get(0).dir().equals("s"), "radius 200: 100 to 200 S (6), got " + rows(rows));
		helper.succeed();
	}

	static TileTownHall hall(GameTestHelper helper, BlockPos rel) {
		helper.setBlock(rel, AWNPCBlocks.TOWN_HALL.get());
		if (!(helper.getBlockEntity(rel) instanceof TileTownHall tile)) {
			throw new GameTestAssertException("no town hall tile at " + rel);
		}
		return tile;
	}

	static void floor(GameTestHelper helper) {
		for (int x = 0; x < 16; x++) {
			for (int z = 0; z < 16; z++) {
				helper.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
			}
		}
	}

	/* a structure entry over the test area (x 2-13, y 2-topY, z 2-13) in the level's structure map */
	static StructureEntry areaEntry(GameTestHelper helper, String name, int value, int topY) {
		BlockPos min = helper.absolutePos(new BlockPos(2, 2, 2));
		BlockPos max = helper.absolutePos(new BlockPos(13, topY, 13));
		StructureEntry e = new StructureEntry(new StructureBB(min, max), name, value, min.getX() >> 4, min.getZ() >> 4);
		StructureMap.get(helper.getLevel()).setGeneratedAt(helper.getLevel(), min.getX(), min.getZ(), e, false);
		return e;
	}

	static TileProtectionFlag flag(GameTestHelper helper, BlockPos rel) {
		helper.setBlock(rel, AWStructureBlocks.PROTECTION_FLAG.get());
		if (!(helper.getBlockEntity(rel) instanceof TileProtectionFlag tile)) {
			throw new GameTestAssertException("no protection flag tile at " + rel);
		}
		return tile;
	}

	@GameTest(template = TEMPLATE, timeoutTicks = 40, batch = "scoutReportCache")
	public static void scoutClaimDropsAtOnce(GameTestHelper helper) {
		floor(helper);
		ServerLevel level = helper.getLevel();
		BlockPos c = new BlockPos(2_400_000, 64, 2_000_000);
		StructureEntry taken = entry(level, "aw_sc_taken", 100, c.getX() + 100, c.getZ(), true);
		taken.setConquered();
		entry(level, "aw_sc_free", 100, c.getX() - 100, c.getZ(), true);
		List<ScoutReport.Row> rows = ScoutReport.build(level, c);
		check(rows.size() == 1 && rows.get(0).name().equals("aw_sc_free"), "a conquered entry doesn't show, got " + rows(rows));

		TileTownHall hall = hall(helper, new BlockPos(8, 2, 8));
		hall.scoutRows();
		int reads = ScoutReport.mapReadsForTests();
		Watching claimer = new Watching(helper, "aw_sc_claimer");
		areaEntry(helper, "aw_sc_claimed", 120, 6);
		flag(helper, new BlockPos(4, 2, 4)).onActivatedBy(claimer);
		hall.scoutRows();
		check(ScoutReport.mapReadsForTests() == reads + 1, "after a claim in the dimension the next request builds again, reads " + reads + " -> " + ScoutReport.mapReadsForTests());
		helper.succeed();
	}

	@GameTest(template = TEMPLATE, timeoutTicks = 20, batch = "scoutReportCache2")
	public static void scoutListCachedThirtySeconds(GameTestHelper helper) {
		TileTownHall hall = hall(helper, new BlockPos(8, 2, 8));
		List<ScoutReport.Row> first = hall.scoutRows();
		int reads = ScoutReport.mapReadsForTests();
		List<ScoutReport.Row> second = hall.scoutRows();
		check(ScoutReport.mapReadsForTests() == reads && second == first, "a second request within 600 ticks uses the cached list, reads " + reads + " -> " + ScoutReport.mapReadsForTests());
		CompoundTag tag = new CompoundTag();
		ContainerTownHall.writeScout(hall, tag);
		check(ScoutReport.mapReadsForTests() == reads && tag.contains("scoutList") && tag.getInt("scoutRadius") == AWNPCStatics.scoutReportRadius && !tag.getBoolean("scoutOff"),
				"the container reply uses the cache and carries the radius, got " + tag);
		helper.succeed();
	}

	@GameTest(template = TEMPLATE, timeoutTicks = 20, batch = "scoutReport")
	public static void scoutNameSplitDirectionDistance(GameTestHelper helper) {
		check(ScoutReport.splitName("NorskaRaiderSteading").equals("Norska Raider Steading"), "split: " + ScoutReport.splitName("NorskaRaiderSteading"));
		check(ScoutReport.splitName("ELBMinossianWizardsTowerLarge").equals("ELB Minossian Wizards Tower Large"), "split: " + ScoutReport.splitName("ELBMinossianWizardsTowerLarge"));
		check(ScoutReport.splitName("IceAndFireBarbarianDragonWorshippers").equals("Ice And Fire Barbarian Dragon Worshippers"), "split: " + ScoutReport.splitName("IceAndFireBarbarianDragonWorshippers"));
		check(ScoutReport.direction(0, -100).equals("n"), "dz -100 = N, got " + ScoutReport.direction(0, -100));
		check(ScoutReport.direction(100, -100).equals("ne"), "dx +100 dz -100 = NE, got " + ScoutReport.direction(100, -100));
		check(ScoutReport.direction(-100, 0).equals("w"), "dx -100 = W, got " + ScoutReport.direction(-100, 0));
		check(ScoutReport.direction(0, 100).equals("s") && ScoutReport.direction(-100, 100).equals("sw"), "S and SW");
		check(ScoutReport.roundTo10(334) == 330 && ScoutReport.roundTo10(335) == 340 && ScoutReport.roundTo10(299.8) == 300, "rounded to 10");
		helper.succeed();
	}

	@GameTest(template = TEMPLATE, timeoutTicks = 20, batch = "scoutReportOff")
	public static void scoutConquestOffEmpty(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		BlockPos c = new BlockPos(2_500_000, 64, 2_000_000);
		entry(level, "aw_sc_off", 100, c.getX() + 100, c.getZ(), true);
		TileTownHall hall = hall(helper, new BlockPos(8, 2, 8));
		boolean enabled = AWNPCStatics.conquestEnabled;
		List<ScoutReport.Row> rows;
		CompoundTag tag = new CompoundTag();
		int reads = ScoutReport.mapReadsForTests();
		try {
			AWNPCStatics.conquestEnabled = false;
			rows = ScoutReport.build(level, c);
			ContainerTownHall.writeScout(hall, tag);
		} finally {
			AWNPCStatics.conquestEnabled = enabled;
		}
		check(rows.isEmpty(), "conquest off: empty list, got " + rows(rows));
		check(tag.getBoolean("scoutOff") && ScoutReport.listOf(tag, "scoutList").isEmpty(), "conquest off: the off line is set, got " + tag);
		check(ScoutReport.mapReadsForTests() == reads, "conquest off: nothing read from the map");
		helper.succeed();
	}

	/* a fake player that keeps what it is shown on the action bar */
	static final class Watching extends FakePlayer {
		final List<Component> actionBar = new ArrayList<>();

		Watching(GameTestHelper helper, String name) {
			super(helper.getLevel(), new GameProfile(UUID.nameUUIDFromBytes(name.getBytes(StandardCharsets.UTF_8)), name));
			Vec3 at = Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(7, 2, 8)));
			moveTo(at.x, at.y, at.z, 0, 0);
		}

		@Override
		public void displayClientMessage(Component message, boolean overlay) {
			if (overlay) {
				actionBar.add(message);
			}
		}

		boolean saw(String key) {
			return actionBar.stream().anyMatch(c -> c.getContents() instanceof TranslatableContents t && t.getKey().equals(key));
		}
	}

	/* places a town hall as the player would: owner first (ItemBlockOwned), then the block's setPlacedBy */
	static TileTownHall placeHall(GameTestHelper helper, BlockPos rel, Watching player) {
		TileTownHall tile = hall(helper, rel);
		tile.setOwner(player);
		BlockState state = helper.getBlockState(rel);
		player.actionBar.clear();
		state.getBlock().setPlacedBy(helper.getLevel(), helper.absolutePos(rel), state, player, new ItemStack(AWNPCBlocks.TOWN_HALL_ITEM.get()));
		return tile;
	}

	@GameTest(template = TEMPLATE, timeoutTicks = 40, batch = "scoutHall")
	public static void hallInOwnConquestCovers(GameTestHelper helper) {
		floor(helper);
		Watching owner = new Watching(helper, "aw_sch_owner");
		areaEntry(helper, "NorskaRaiderSteading", 120, 6);
		flag(helper, new BlockPos(4, 2, 4)).onActivatedBy(owner);
		TileTownHall t = placeHall(helper, new BlockPos(8, 2, 8), owner);
		check(owner.saw("guistrings.npc.th.covers"), "the covers line, got " + owner.actionBar);
		check(t.getRange() == AWNPCStatics.townMaxRange, "range unchanged " + AWNPCStatics.townMaxRange + ", got " + t.getRange());
		helper.succeed();
	}

	@GameTest(template = TEMPLATE, timeoutTicks = 40, batch = "scoutHall")
	public static void hallInLargerConquestReachesPast(GameTestHelper helper) {
		floor(helper);
		Watching owner = new Watching(helper, "aw_sch_big");
		//60 blocks tall: the range box is +-50 in y at range 100, so the box needs 2 x 58 + 4
		areaEntry(helper, "aw_sch_tall", 120, 60);
		flag(helper, new BlockPos(4, 2, 4)).onActivatedBy(owner);
		TileTownHall t = placeHall(helper, new BlockPos(8, 2, 8), owner);
		check(owner.saw("guistrings.npc.th.reaches_past") && !owner.saw("guistrings.npc.th.covers"), "the reaches-past line, got " + owner.actionBar);
		check(t.getRange() == AWNPCStatics.townMaxRange, "range unchanged, got " + t.getRange());
		helper.succeed();
	}

	@GameTest(template = TEMPLATE, timeoutTicks = 40, batch = "scoutHall")
	public static void hallByStrangerSaysNothing(GameTestHelper helper) {
		floor(helper);
		Watching owner = new Watching(helper, "aw_sch_holder");
		Watching stranger = new Watching(helper, "aw_sch_stranger");
		areaEntry(helper, "aw_sch_held", 120, 6);
		flag(helper, new BlockPos(4, 2, 4)).onActivatedBy(owner);
		TileTownHall t = placeHall(helper, new BlockPos(8, 2, 8), stranger);
		check(!stranger.saw("guistrings.npc.th.covers") && !stranger.saw("guistrings.npc.th.reaches_past"), "a stranger hears nothing, got " + stranger.actionBar);
		check(t.getRange() == AWNPCStatics.townMaxRange, "range unchanged, got " + t.getRange());
		helper.succeed();
	}

	@GameTest(template = TEMPLATE, timeoutTicks = 40, batch = "scoutHall")
	public static void hallInUnconqueredSaysNothing(GameTestHelper helper) {
		floor(helper);
		Watching player = new Watching(helper, "aw_sch_early");
		areaEntry(helper, "aw_sch_wild", 120, 6);
		flag(helper, new BlockPos(4, 2, 4));
		TileTownHall t = placeHall(helper, new BlockPos(8, 2, 8), player);
		check(player.actionBar.isEmpty(), "unconquered: nothing said, got " + player.actionBar);
		check(t.getRange() == AWNPCStatics.townMaxRange, "range unchanged, got " + t.getRange());
		helper.succeed();
	}

	static JsonObject lang(String code) throws Exception {
		try (InputStream in = ScoutReportGameTests.class.getResourceAsStream("/assets/" + AncientWarfare.MOD_ID + "/lang/" + code + ".json")) {
			if (in == null) {
				throw new IllegalStateException("no " + code + ".json on the class path");
			}
			return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
		}
	}

	static String fill(JsonObject lang, String key, Object... args) {
		String s = lang.get(key).getAsString();
		return String.format(java.util.Locale.ROOT, s, args);
	}

	@GameTest(template = TEMPLATE, timeoutTicks = 20, batch = "scoutReport")
	public static void scoutStringsFit(GameTestHelper helper) throws Exception {
		List<String> problems = new ArrayList<>();
		for (String code : new String[] {"en_us", "de_de"}) {
			JsonObject l = lang(code);
			String ne = l.get("guistrings.npc.th.sc.dir.ne").getAsString();
			String[][] lines = {
					{"strip", "184", fill(l, "guistrings.npc.th.tab.s.scout")},
					{"strip", "184", fill(l, "guistrings.npc.th.sc.idle2")},
					{"row", "154", fill(l, "guistrings.npc.th.sc.row2", ne, 1000, 3)},
					{"header", "176", fill(l, "guistrings.npc.th.sc.head", 4000)},
					{"empty", "176", fill(l, "guistrings.npc.th.sc.empty")},
					{"empty", "176", fill(l, "guistrings.npc.th.sc.empty2", 4000)},
					{"empty", "176", fill(l, "guistrings.npc.th.sc.off")},
			};
			for (String[] line : lines) {
				int w = ConfigEntryLabelGameTests.width(line[2]);
				if (w > Integer.parseInt(line[1])) {
					problems.add(code + " " + line[0] + " \"" + line[2] + "\" " + w + " > " + line[1]);
				}
			}
			for (String d : new String[] {"n", "ne", "e", "se", "s", "sw", "w", "nw"}) {
				if (!l.has("guistrings.npc.th.sc.dir." + d)) {
					problems.add(code + " no direction " + d);
				}
			}
			for (String k : new String[] {"guistrings.npc.th.tab_scout", "guistrings.npc.th.covers", "guistrings.npc.th.reaches_past"}) {
				if (!l.has(k)) {
					problems.add(code + " no " + k);
				}
			}
		}
		check(problems.isEmpty(), String.join("; ", problems));
		helper.succeed();
	}
}
