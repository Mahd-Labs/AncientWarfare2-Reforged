package net.shadowmage.ancientwarfare.structure.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.core.gamedata.AWGameData;
import net.shadowmage.ancientwarfare.structure.command.CommandTown;
import net.shadowmage.ancientwarfare.structure.config.AWStructureStatics;
import net.shadowmage.ancientwarfare.structure.gamedata.TownMap;
import net.shadowmage.ancientwarfare.structure.template.build.StructureBB;
import net.shadowmage.ancientwarfare.structure.town.capital.CapitalPlanner;
import net.shadowmage.ancientwarfare.structure.town.capital.CapitalRegions;
import net.shadowmage.ancientwarfare.structure.town.capital.CapitalRegionsData;

/*
 * Guaranteed capitals G4: the plan step of world generation (CapitalRegions, called by WorldGenTickHandler before the
 * structure and town calls of a new chunk). In a GameTest world the step plans only the super-regions a test asks for
 * (CapitalRegions.testSuperRegion). Each test uses its own far super-region and removes its plan and reservations when
 * it is done, so no other test sees them.
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class CapitalPlanStepGameTests {
	private static final String TEMPLATE = "automation_empty";
	/* far super-regions, one per test (a super-region is 3 x capital_region_size chunks) */
	private static final int FAR_SX = 40;

	private static void check(GameTestHelper helper, boolean condition, String message) {
		if (!condition) {
			helper.fail(message);
		}
	}

	private static TownMap townMap(ServerLevel level) {
		return AWGameData.INSTANCE.getPerWorldData(level, TownMap.class);
	}

	private static int superChunks(ServerLevel level) {
		return CapitalRegionsData.get(level).regionChunks(AWStructureStatics.capitalRegionSize) * CapitalPlanner.REGIONS_PER_SIDE;
	}

	/* the plan of the super-region as the planner makes it from the world now (reads only) */
	private static CapitalPlanner.Plan expected(ServerLevel level, int sx, int sz) {
		int regionChunks = CapitalRegionsData.get(level).regionChunks(AWStructureStatics.capitalRegionSize);
		return CapitalPlanner.plan(CapitalRegions.settings(level, regionChunks), CapitalRegions.factions(), sx, sz, CapitalRegions.plannerLookups(CapitalRegions.lookups(level)));
	}

	private static void cleanUp(ServerLevel level, int sx, int sz) {
		CapitalRegions.INSTANCE.testSuperRegion(sx, sz, false);
		CapitalRegionsData data = CapitalRegionsData.get(level);
		CapitalPlanner.Plan plan = data.plan(sx, sz);
		if (plan != null) {
			for (CapitalPlanner.Entry e : plan.entries()) {
				if (e.state() == CapitalPlanner.State.PLANNED) {
					townMap(level).removeReservation(CapitalRegions.reservation(level, e));
				}
			}
			data.removePlan(sx, sz);
		}
	}

	private static String describe(CapitalPlanner.Plan plan) {
		StringBuilder sb = new StringBuilder();
		for (CapitalPlanner.Entry e : plan.entries()) {
			sb.append(e.faction().name()).append(' ').append(e.state()).append(' ').append(e.x()).append(' ').append(e.z()).append("; ");
		}
		return sb.toString();
	}

	/* the plan step: the first new chunk of a super-region plans it, the plan is the planner's, each planned square is reserved */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "capital_plan_step", timeoutTicks = 1200)
	public static void firstChunkPlansTheSuperRegion(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		check(helper, level.dimension() == Level.OVERWORLD && AWStructureStatics.capitalRegionsEnabled && AWStructureStatics.enableTownGeneration && AWStructureStatics.enableWorldGen,
				"the test needs the overworld with capital regions, town and world generation on");
		int sx = FAR_SX;
		int sz = FAR_SX;
		check(helper, CapitalRegionsData.get(level).plan(sx, sz) == null, "the super-region is planned already");
		CapitalPlanner.Plan expected = expected(level, sx, sz);
		//the super-region's corner chunk: outside every window, so it is in no square
		int cx = sx * superChunks(level);
		int cz = sz * superChunks(level);
		CapitalRegions.INSTANCE.testSuperRegion(sx, sz, true);
		level.getChunk(cx, cz);
		helper.succeedWhen(() -> {
			CapitalPlanner.Plan plan = CapitalRegionsData.get(level).plan(sx, sz);
			if (plan == null) {
				throw new GameTestAssertException("the super-region is not planned yet");
			}
			try {
				if (!plan.equals(expected)) {
					helper.fail("the saved plan " + describe(plan) + "is not the planner's " + describe(expected));
				}
				for (CapitalPlanner.Entry e : plan.entries()) {
					if (e.state() == CapitalPlanner.State.PLANNED && !townMap(level).getReservations().contains(CapitalRegions.reservation(level, e))) {
						helper.fail("the planned " + e.faction().name() + " square at " + e.x() + " " + e.z() + " is not reserved");
					}
				}
				if (plan.entries().stream().noneMatch(e -> e.state() == CapitalPlanner.State.PLANNED)) {
					helper.fail("no faction was planned: " + describe(plan));
				}
			}
			finally {
				cleanUp(level, sx, sz);
			}
		});
	}

	/* 9: a candidate whose square touches an existing chunk is skipped (the chunk generated first, at a planned centre) */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "capital_plan_step", timeoutTicks = 1200)
	public static void squareOverAnExistingChunkIsSkipped(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		int sx = FAR_SX + 2;
		int sz = FAR_SX;
		check(helper, CapitalRegionsData.get(level).plan(sx, sz) == null, "the super-region is planned already");
		CapitalPlanner.Plan before = expected(level, sx, sz);
		CapitalPlanner.Entry target = before.entries().stream().filter(e -> e.state() == CapitalPlanner.State.PLANNED).findFirst().orElse(null);
		check(helper, target != null, "no faction can be planned in the test super-region: " + describe(before));
		int centreCx = Math.floorDiv(target.x(), 16);
		int centreCz = Math.floorDiv(target.z(), 16);
		CapitalRegions.INSTANCE.testSuperRegion(sx, sz, true);
		level.getChunk(centreCx, centreCz); //the first chunk of the super-region, at the planned centre
		helper.succeedWhen(() -> {
			CapitalPlanner.Plan plan = CapitalRegionsData.get(level).plan(sx, sz);
			if (plan == null) {
				throw new GameTestAssertException("the super-region is not planned yet");
			}
			try {
				CapitalPlanner.Entry now = plan.of(target.faction().name());
				if (now.state() == CapitalPlanner.State.PLANNED && now.x() == target.x() && now.z() == target.z()) {
					helper.fail("the " + target.faction().name() + " square at " + target.x() + " " + target.z() + " was planned over the generated chunk " + centreCx + " " + centreCz);
				}
				for (CapitalPlanner.Entry e : plan.entries()) {
					if (e.state() == CapitalPlanner.State.PLANNED && centreCx * 16 + 15 >= e.minX() && centreCx * 16 <= e.maxX() && centreCz * 16 + 15 >= e.minZ() && centreCz * 16 <= e.maxZ()) {
						helper.fail("the " + e.faction().name() + " square at " + e.x() + " " + e.z() + " covers the generated chunk");
					}
				}
			}
			finally {
				cleanUp(level, sx, sz);
			}
		});
	}

	/* a saved plan with a state this version does not know is read (as failed) and the other plans are kept */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "capital_plan_step")
	public static void unknownSavedStateKeepsTheFile(GameTestHelper helper) {
		CapitalRegionsData data = new CapitalRegionsData(CapitalRegionsData.NAME);
		CompoundTag tag = new CompoundTag();
		tag.putInt("regionChunks", 128);
		ListTag plans = new ListTag();
		for (int i = 0; i < 2; i++) {
			CompoundTag p = new CompoundTag();
			p.putInt("sx", i);
			p.putInt("sz", 0);
			p.putInt("regionChunks", 128);
			ListTag entries = new ListTag();
			CompoundTag c = new CompoundTag();
			c.putString("faction", "norska");
			c.putString("town", "NorskaWalledTown");
			c.putInt("minSize", 12);
			c.putString("state", i == 0 ? "SOMETHING_NEWER" : "PLANNED");
			c.putInt("x", 1000);
			c.putInt("z", 1000);
			c.putInt("tier", 0);
			c.putInt("region", 0);
			c.putInt("candidate", 3);
			entries.add(c);
			p.put("entries", entries);
			plans.add(p);
		}
		tag.put("plans", plans);
		try {
			data.readFromNBT(tag);
		}
		catch (RuntimeException e) {
			helper.fail("reading a plan with an unknown state threw " + e);
		}
		check(helper, data.plan(0, 0) != null && data.plan(0, 0).entries().get(0).state() == CapitalPlanner.State.FAILED, "the plan with the unknown state was not read as failed");
		check(helper, data.plan(1, 0) != null && data.plan(1, 0).entries().get(0).state() == CapitalPlanner.State.PLANNED, "the other plan was lost");
		helper.succeed();
	}

	/* /awtown generate is refused, with a line naming the faction, where the town would cover a reserved square */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "capital_plan_step")
	public static void commandedTownRefusedOverAReservation(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		BlockPos at = helper.absolutePos(BlockPos.ZERO);
		TownMap.CapitalReservation reserved = new TownMap.CapitalReservation(new StructureBB(new BlockPos(at.getX() + 40, level.getMinBuildHeight(), at.getZ() - 100),
				new BlockPos(at.getX() + 300, level.getMaxBuildHeight(), at.getZ() + 100)), "sarkonid");
		CommandTown.Outcome outcome;
		try {
			townMap(level).addReservation(reserved);
			outcome = CommandTown.generateAt(level, "NorskaWalledTown", at.getX(), at.getZ(), line -> {});
		}
		finally {
			townMap(level).removeReservation(reserved);
		}
		check(helper, !outcome.ok(), "a town was started over a reserved square");
		String line = outcome.line().getString();
		check(helper, outcome.line().getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents t && t.getKey().equals("guistrings.town.cmd.reserved"),
				"the refusal is not the reserved-square line: " + line);
		helper.succeed();
	}
}
