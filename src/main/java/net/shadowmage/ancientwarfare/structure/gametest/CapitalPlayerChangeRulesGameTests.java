package net.shadowmage.ancientwarfare.structure.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.BlockSnapshot;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.core.gamedata.AWGameData;
import net.shadowmage.ancientwarfare.structure.config.AWStructureStatics;
import net.shadowmage.ancientwarfare.structure.gamedata.TownEntry;
import net.shadowmage.ancientwarfare.structure.gamedata.TownMap;
import net.shadowmage.ancientwarfare.structure.template.build.StructureBB;
import net.shadowmage.ancientwarfare.structure.town.capital.CapitalBuilds;
import net.shadowmage.ancientwarfare.structure.town.capital.CapitalPlanner;
import net.shadowmage.ancientwarfare.structure.town.capital.CapitalRegions;
import net.shadowmage.ancientwarfare.structure.town.capital.CapitalRegionsData;
import net.shadowmage.ancientwarfare.structure.worldgen.WorldGenTickHandler;

import java.util.Comparator;
import java.util.List;

/*
 * Guaranteed capitals: which player changes refuse a waiting capital's square (the planner square only, not the band of
 * the reservation, and not blocks that break at once or are replaceable, nor a bucket that changes nothing), a town
 * placed in a square while the key was off, and the saved lists at a start with the key off. Each test has its own far
 * super-region and batch.
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class CapitalPlayerChangeRulesGameTests {
	private static final String TEMPLATE = "automation_empty";

	private static TownMap townMap(ServerLevel level) {
		return AWGameData.INSTANCE.getPerWorldData(level, TownMap.class);
	}

	private static int superBlocks(ServerLevel level) {
		return CapitalRegionsData.get(level).regionChunks(AWStructureStatics.capitalRegionSize) * CapitalPlanner.REGIONS_PER_SIDE * 16;
	}

	private static void check(boolean ok, String message) {
		if (!ok) {
			throw new GameTestAssertException(message);
		}
	}

	private static void stop(String[] verdict, String message) {
		verdict[0] = message;
		throw new GameTestAssertException(message);
	}

	/* a saved plan with one PLANNED faction (the first of the list) centred 3000 blocks into the super-region */
	private static CapitalPlanner.Entry putPlanned(ServerLevel level, int sx, int sz) {
		CapitalRegionsData data = CapitalRegionsData.get(level);
		check(data.plan(sx, sz) == null, "the super-region " + sx + " " + sz + " is planned already");
		CapitalPlanner.Faction f = CapitalRegions.factions().stream().filter(x -> x.minSizeChunks() > 0).findFirst().orElseThrow(() -> new GameTestAssertException("no walled template loaded"));
		int b = superBlocks(level);
		CapitalPlanner.Entry e = new CapitalPlanner.Entry(f, CapitalPlanner.State.PLANNED, sx * b + 3000, sz * b + 3000, CapitalPlanner.Tier.HOME, 0, 0);
		data.putPlan(new CapitalPlanner.Plan(sx, sz, data.regionChunks(AWStructureStatics.capitalRegionSize), List.of(e)));
		return e;
	}

	/* M1 (i): a change in the 8-block band of the reservation (outside the planner square) refuses nothing; inside does */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "capital_change_band")
	public static void changeInTheBandRefusesNothing(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		int sx = 86;
		int sz = 40;
		CapitalRegionsData data = CapitalRegionsData.get(level);
		try {
			CapitalPlanner.Entry e = putPlanned(level, sx, sz);
			String f = e.faction().name();
			int band = CapitalRegions.RESERVATION_EXTRA;
			BlockPos[] outside = { new BlockPos(e.minX() - 1, 70, e.z()), new BlockPos(e.maxX() + band, 70, e.z()), new BlockPos(e.x(), 70, e.minZ() - band),
					new BlockPos(e.x(), 70, e.maxZ() + 4) };
			for (BlockPos pos : outside) {
				CapitalBuilds.INSTANCE.playerChanged(level, pos, "test");
				check(CapitalBuilds.INSTANCE.pendingRefusal(sx, sz, f) == null, "a change in the band at " + pos.getX() + " " + pos.getZ() + " (square " + e.minX() + ".." + e.maxX() + ") refused the square: "
						+ CapitalBuilds.INSTANCE.pendingRefusal(sx, sz, f));
			}
			CapitalBuilds.INSTANCE.playerChanged(level, new BlockPos(e.maxX(), 70, e.minZ()), "test");
			check(CapitalBuilds.INSTANCE.pendingRefusal(sx, sz, f) != null, "a change on the square's edge refused nothing");
		}
		finally {
			data.removePlan(sx, sz); //the queued refusal is dropped at the next tick (its entry is gone)
		}
		helper.succeed();
	}

	private static void place(ServerLevel level, ServerPlayer player, BlockPos pos, BlockState state) {
		BlockSnapshot snapshot = BlockSnapshot.create(level.dimension(), level, pos);
		level.setBlock(pos, state, 3);
		NeoForge.EVENT_BUS.post(new BlockEvent.EntityPlaceEvent(snapshot, level.getBlockState(pos.below()), player));
	}

	private static void breakBlock(ServerLevel level, ServerPlayer player, BlockPos pos, BlockState state) {
		NeoForge.EVENT_BUS.post(new BlockEvent.BreakEvent(level, pos, state, player));
		level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
	}

	/*
	 * M1 (iii) and (ii): inside the square, a bucket use that changes no block, placing a torch, short grass or a snow
	 * layer, and breaking a poppy refuse nothing (the build waits for the player standing at the centre all along). A
	 * bucket use that puts water there refuses the square with no try used. A stone broken there is a change too.
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "capital_change_harmless", timeoutTicks = 400)
	public static void harmlessChangesRefuseNothing(GameTestHelper helper) {
		if (net.shadowmage.ancientwarfare.gametest.GameTestSupport.skipMockServerPlayerTestWithEpicFight(helper, "harmlessChangesRefuseNothing")) {
			return;
		}
		ServerLevel level = helper.getLevel();
		int sx = 88;
		int sz = 40;
		CapitalRegionsData data = CapitalRegionsData.get(level);
		CapitalPlanner.Entry e = putPlanned(level, sx, sz);
		String f = e.faction().name();
		ChunkPos centre = new ChunkPos(Math.floorDiv(e.x(), 16), Math.floorDiv(e.z(), 16));
		ServerPlayer player = helper.makeMockServerPlayerInLevel();
		BlockPos floor = new BlockPos(e.x(), 120, e.z());
		long[] since = new long[1];
		int[] phase = new int[1];
		String[] verdict = new String[1];
		boolean[] done = new boolean[1];
		try {
			level.getChunk(centre.x, centre.z); //new: fresh, the build is queued and waits for the player
			level.setBlock(floor, Blocks.STONE.defaultBlockState(), 3);
			player.moveTo(e.x() + 0.5, 121, e.z() + 0.5, 0, 90); //standing on the floor, looking down at it
			player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.WATER_BUCKET));
			NeoForge.EVENT_BUS.post(new PlayerInteractEvent.RightClickItem(player, InteractionHand.MAIN_HAND)); //nothing changes
			since[0] = helper.getTick();
		}
		catch (RuntimeException ex) {
			done[0] = true;
			cleanUp(level, data, sx, sz, centre, player);
			throw ex;
		}
		helper.succeedWhen(() -> {
			if (verdict[0] != null) {
				throw new GameTestAssertException(verdict[0]);
			}
			if (done[0]) {
				return;
			}
			boolean finish = false;
			try {
				CapitalPlanner.Entry now = data.plan(sx, sz) == null ? null : data.plan(sx, sz).of(f);
				if (phase[0] == 0) {
					if (helper.getTick() - since[0] < 5) {
						throw new GameTestAssertException("waiting after the bucket");
					}
					if (now == null || !now.equals(e) || CapitalBuilds.INSTANCE.pendingRefusal(sx, sz, f) != null) {
						finish = true;
						stop(verdict, "a bucket that changed nothing refused the square: " + (now == null ? "no entry" : now.state()) + ", " + CapitalBuilds.INSTANCE.pendingRefusal(sx, sz, f));
					}
					BlockPos at = floor.above().east(2);
					place(level, player, at, Blocks.TORCH.defaultBlockState());
					place(level, player, at.east(), Blocks.SHORT_GRASS.defaultBlockState());
					place(level, player, at.east(2), Blocks.SNOW.defaultBlockState());
					level.setBlock(at.south(), Blocks.POPPY.defaultBlockState(), 3);
					breakBlock(level, player, at.south(), Blocks.POPPY.defaultBlockState());
					if (CapitalBuilds.INSTANCE.pendingRefusal(sx, sz, f) != null) {
						finish = true;
						stop(verdict, "a torch, grass, a snow layer or a poppy refused the square: " + CapitalBuilds.INSTANCE.pendingRefusal(sx, sz, f));
					}
					level.setBlock(at.north(), Blocks.STONE.defaultBlockState(), 3);
					breakBlock(level, player, at.north(), Blocks.STONE.defaultBlockState());
					if (CapitalBuilds.INSTANCE.pendingRefusal(sx, sz, f) == null) {
						finish = true;
						stop(verdict, "a stone broken in the square refused nothing");
					}
					finish = true; //the stone refusal ends this part; the bucket that changes a block is checked in a fresh plan
					return;
				}
			}
			finally {
				if (finish) {
					done[0] = true;
					cleanUp(level, data, sx, sz, centre, player);
				}
			}
		});
	}

	/* M1 (iii), (ii): a bucket use that puts water in the square refuses it at the next tick, with no try used */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "capital_change_bucket", timeoutTicks = 400)
	public static void bucketThatChangesABlockRefusesWithoutATry(GameTestHelper helper) {
		if (net.shadowmage.ancientwarfare.gametest.GameTestSupport.skipMockServerPlayerTestWithEpicFight(helper, "bucketThatChangesABlockRefusesWithoutATry")) {
			return;
		}
		ServerLevel level = helper.getLevel();
		int sx = 88;
		int sz = 42;
		CapitalRegionsData data = CapitalRegionsData.get(level);
		CapitalPlanner.Entry e = putPlanned(level, sx, sz);
		String f = e.faction().name();
		ChunkPos centre = new ChunkPos(Math.floorDiv(e.x(), 16), Math.floorDiv(e.z(), 16));
		ServerPlayer player = helper.makeMockServerPlayerInLevel();
		BlockPos floor = new BlockPos(e.x(), 120, e.z());
		boolean[] done = new boolean[1];
		String[] verdict = new String[1];
		try {
			level.getChunk(centre.x, centre.z);
			level.setBlock(floor, Blocks.STONE.defaultBlockState(), 3);
			player.moveTo(e.x() + 0.5, 121, e.z() + 0.5, 0, 90);
			player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.WATER_BUCKET));
			NeoForge.EVENT_BUS.post(new PlayerInteractEvent.RightClickItem(player, InteractionHand.MAIN_HAND));
			level.setBlock(floor.above(), Blocks.WATER.defaultBlockState(), 3); //what the bucket does
		}
		catch (RuntimeException ex) {
			done[0] = true;
			cleanUp(level, data, sx, sz, centre, player);
			throw ex;
		}
		helper.succeedWhen(() -> {
			if (verdict[0] != null) {
				throw new GameTestAssertException(verdict[0]);
			}
			if (done[0]) {
				return;
			}
			boolean finish = false;
			try {
				CapitalPlanner.Entry now = data.plan(sx, sz).of(f);
				if (now.equals(e)) {
					throw new GameTestAssertException("waiting for the refusal");
				}
				finish = true;
				if (now.state() != CapitalPlanner.State.REFUSED) {
					stop(verdict, "the entry is " + now.state() + ", not REFUSED");
				}
				if (data.tries(sx, sz, f) != 0) {
					stop(verdict, "the bucket cost " + data.tries(sx, sz, f) + " tries, not 0");
				}
			}
			finally {
				if (finish) {
					done[0] = true;
					cleanUp(level, data, sx, sz, centre, player); //before the retry starts (it starts in the next server tick)
				}
			}
		});
	}

	private static void cleanUp(ServerLevel level, CapitalRegionsData data, int sx, int sz, ChunkPos centre, ServerPlayer player) {
		CapitalPlanner.Plan plan = data.plan(sx, sz);
		if (plan != null) {
			for (CapitalPlanner.Entry x : plan.entries()) {
				townMap(level).removeReservation(CapitalRegions.reservation(level, x));
			}
		}
		data.removePlan(sx, sz);
		data.removeFresh(centre.toLong());
		level.getServer().getPlayerList().remove(player);
	}

	/*
	 * S3: a town that came to stand in a PLANNED square while the key was off refuses the square as soon as the key is
	 * seen on again, during the run (no restart), with no try used
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "capital_key_off_town", timeoutTicks = 6000)
	public static void townPlacedWhileOffRefusesTheSquareWhenOn(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		if (!CapitalRegions.applies(level) || !AWStructureStatics.enableWorldGen) {
			helper.fail("the test needs capital regions, town and world generation on, in the overworld");
		}
		int sx = 90;
		int sz = 40;
		CapitalRegionsData data = CapitalRegionsData.get(level);
		check(data.plan(sx, sz) == null, "the super-region is planned already");
		CapitalRegions.INSTANCE.testSuperRegion(sx, sz, true);
		int sc = superBlocks(level) / 16;
		level.getChunk(sx * sc, sz * sc);
		CapitalPlanner.Entry[] target = new CapitalPlanner.Entry[1];
		TownEntry[] town = new TownEntry[1];
		long[] since = new long[1];
		int[] phase = new int[1];
		String[] verdict = new String[1];
		boolean enabled = AWStructureStatics.capitalRegionsEnabled;
		helper.succeedWhen(() -> {
			if (verdict[0] != null) {
				throw new GameTestAssertException(verdict[0]);
			}
			CapitalPlanner.Plan plan = data.plan(sx, sz);
			if (plan == null) {
				throw new GameTestAssertException("the super-region is not planned yet");
			}
			boolean done = false;
			try {
				if (phase[0] == 0) {
					CapitalPlanner.Entry e = plan.entries().stream().filter(x -> x.state() == CapitalPlanner.State.PLANNED).min(Comparator.comparingInt(x -> x.faction().minSizeChunks())).orElse(null);
					if (e == null) {
						done = true;
						stop(verdict, "no faction was planned");
					}
					target[0] = e;
					AWStructureStatics.capitalRegionsEnabled = false; //seen off at the end of this server tick
					town[0] = new TownEntry(new StructureBB(e.x() - 20, 60, e.z() - 20, e.x() + 20, 80, e.z() + 20), false);
					townMap(level).setGenerated(town[0]);
					phase[0] = 1;
					since[0] = helper.getTick();
					throw new GameTestAssertException("the key is off, a town stands in the square");
				}
				if (phase[0] == 1) {
					if (helper.getTick() - since[0] < 3) {
						throw new GameTestAssertException("the key stays off");
					}
					AWStructureStatics.capitalRegionsEnabled = enabled;
					phase[0] = 2;
					since[0] = helper.getTick();
					throw new GameTestAssertException("the key is on again");
				}
				CapitalPlanner.Entry e = target[0];
				String f = e.faction().name();
				CapitalPlanner.Entry now = plan.of(f);
				if (now.equals(e)) {
					if (helper.getTick() - since[0] > 100) {
						done = true;
						stop(verdict, "100 ticks after the key came on the square with a town in it is still PLANNED at " + e.x() + " " + e.z());
					}
					throw new GameTestAssertException("waiting for the refusal");
				}
				done = true;
				if (data.tries(sx, sz, f) != 0) {
					stop(verdict, "the town placed while off cost " + data.tries(sx, sz, f) + " tries, not 0");
				}
				if (now.state() != CapitalPlanner.State.REFUSED && now.state() != CapitalPlanner.State.PLANNED && now.state() != CapitalPlanner.State.FAILED) {
					stop(verdict, "the entry is " + now.state());
				}
			}
			finally {
				if (done) {
					AWStructureStatics.capitalRegionsEnabled = enabled;
					if (town[0] != null) {
						townMap(level).removeTown(town[0]);
					}
					CapitalRegions.INSTANCE.testSuperRegion(sx, sz, false);
					CapitalPlanner.Plan p = data.plan(sx, sz);
					if (p != null) {
						for (CapitalPlanner.Entry x : p.entries()) {
							townMap(level).removeReservation(CapitalRegions.reservation(level, x));
						}
					}
					data.removePlan(sx, sz);
				}
			}
		});
	}

	/*
	 * S1: a start with the key off queues the saved waiting chunks again (their attempts run as with the key off) and
	 * clears the list. The saved fresh chunks are kept.
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "capital_key_off_start")
	public static void startWithTheKeyOffRequeuesWaitingAndKeepsFresh(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		CapitalRegionsData data = CapitalRegionsData.get(level);
		int sc = superBlocks(level) / 16;
		int cx = 92 * sc + 5;
		int cz = 40 * sc + 5;
		long fresh = ChunkPos.asLong(cx + 1, cz);
		boolean enabled = AWStructureStatics.capitalRegionsEnabled;
		try {
			data.addWaiting(cx, cz);
			data.addFresh(fresh);
			AWStructureStatics.capitalRegionsEnabled = false;
			CapitalRegions.INSTANCE.serverStarted(level);
			check(data.waiting().length == 0, "the waiting list kept " + data.waiting().length + " chunks");
			check(WorldGenTickHandler.INSTANCE.isNewChunkQueued(level, cx, cz), "the waiting chunk was not queued again");
			check(data.isFresh(fresh), "the fresh chunk was dropped by a start with the key off");
		}
		finally {
			AWStructureStatics.capitalRegionsEnabled = enabled;
			data.takeWaiting();
			data.removeFresh(fresh);
			CapitalRegions.INSTANCE.serverStarted(level);
		}
		helper.succeed();
	}

	/* a synthetic waiting square with its centre chunk generated new (fresh) and a player standing at its centre */
	private static ServerPlayer waitingSquare(GameTestHelper helper, ServerLevel level, CapitalPlanner.Entry e) {
		level.getChunk(Math.floorDiv(e.x(), 16), Math.floorDiv(e.z(), 16)); //new: fresh, the build is queued
		ServerPlayer player = helper.makeMockServerPlayerInLevel();
		player.moveTo(e.x() + 0.5, 121, e.z() + 0.5, 0, 90); //in the town area: the build waits
		return player;
	}

	/*
	 * the key switched off and on during a run (a config reload) costs a waiting square nothing: its fresh land is kept,
	 * so the check at key-on does not refuse it, and no try is used
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "capital_key_toggle", timeoutTicks = 400)
	public static void keyToggleKeepsAWaitingSquare(GameTestHelper helper) {
		if (net.shadowmage.ancientwarfare.gametest.GameTestSupport.skipMockServerPlayerTestWithEpicFight(helper, "keyToggleKeepsAWaitingSquare")) {
			return;
		}
		ServerLevel level = helper.getLevel();
		int sx = 94;
		int sz = 40;
		CapitalRegionsData data = CapitalRegionsData.get(level);
		boolean enabled = AWStructureStatics.capitalRegionsEnabled;
		check(enabled, "the test needs capital_regions_enabled on");
		CapitalPlanner.Entry e = putPlanned(level, sx, sz);
		ChunkPos centre = new ChunkPos(Math.floorDiv(e.x(), 16), Math.floorDiv(e.z(), 16));
		ServerPlayer player = waitingSquare(helper, level, e);
		check(data.isFresh(centre.toLong()), "the centre chunk is not fresh after its generation");
		AWStructureStatics.capitalRegionsEnabled = false; //seen off at the end of this server tick
		long start = helper.getTick();
		int[] phase = new int[1];
		boolean[] done = new boolean[1];
		String[] verdict = new String[1];
		helper.succeedWhen(() -> {
			if (verdict[0] != null) {
				throw new GameTestAssertException(verdict[0]);
			}
			if (done[0]) {
				return;
			}
			boolean finish = false;
			try {
				if (phase[0] == 0) {
					if (helper.getTick() - start < 3) {
						throw new GameTestAssertException("the key stays off");
					}
					AWStructureStatics.capitalRegionsEnabled = enabled; //seen on again at the end of this server tick
					phase[0] = 1;
					throw new GameTestAssertException("the key is on again");
				}
				if (helper.getTick() - start < 8) {
					throw new GameTestAssertException("waiting after the key came on");
				}
				finish = true;
				CapitalPlanner.Entry now = data.plan(sx, sz).of(e.faction().name());
				if (!now.equals(e) || data.tries(sx, sz, e.faction().name()) != 0) {
					stop(verdict, "after the key went off and on the waiting square is " + now.state() + " at " + now.x() + " " + now.z() + " with " + data.tries(sx, sz, e.faction().name()) + " tries");
				}
				if (!data.isFresh(centre.toLong())) {
					stop(verdict, "the centre chunk is not fresh any more");
				}
			}
			finally {
				if (finish) {
					done[0] = true;
					AWStructureStatics.capitalRegionsEnabled = enabled;
					cleanUp(level, data, sx, sz, centre, player);
				}
			}
		});
	}

	/*
	 * a player's change in a waiting square while the key is off refuses the square at once with no try (so it is never
	 * built over that change when the key is on again)
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "capital_key_off_change", timeoutTicks = 400)
	public static void playerChangeWhileOffRefusesWithoutATry(GameTestHelper helper) {
		if (net.shadowmage.ancientwarfare.gametest.GameTestSupport.skipMockServerPlayerTestWithEpicFight(helper, "playerChangeWhileOffRefusesWithoutATry")) {
			return;
		}
		ServerLevel level = helper.getLevel();
		int sx = 94;
		int sz = 42;
		CapitalRegionsData data = CapitalRegionsData.get(level);
		boolean enabled = AWStructureStatics.capitalRegionsEnabled;
		check(enabled, "the test needs capital_regions_enabled on");
		CapitalPlanner.Entry e = putPlanned(level, sx, sz);
		ChunkPos centre = new ChunkPos(Math.floorDiv(e.x(), 16), Math.floorDiv(e.z(), 16));
		ServerPlayer player = waitingSquare(helper, level, e);
		AWStructureStatics.capitalRegionsEnabled = false;
		long start = helper.getTick();
		boolean[] done = new boolean[1];
		String[] verdict = new String[1];
		helper.succeedWhen(() -> {
			if (verdict[0] != null) {
				throw new GameTestAssertException(verdict[0]);
			}
			if (done[0]) {
				return;
			}
			if (helper.getTick() - start < 3) {
				throw new GameTestAssertException("the key stays off");
			}
			try {
				BlockPos at = new BlockPos(e.x() + 3, 120, e.z());
				level.setBlock(at, Blocks.STONE.defaultBlockState(), 3);
				breakBlock(level, player, at, Blocks.STONE.defaultBlockState());
				CapitalPlanner.Entry now = data.plan(sx, sz).of(e.faction().name());
				if (now.state() != CapitalPlanner.State.REFUSED || data.tries(sx, sz, e.faction().name()) != 0) {
					stop(verdict, "a stone broken in the waiting square while the key was off left it " + now.state() + " with " + data.tries(sx, sz, e.faction().name()) + " tries");
				}
			}
			finally {
				done[0] = true;
				cleanUp(level, data, sx, sz, centre, player); //the plan goes before the key is on again (no retry starts)
				AWStructureStatics.capitalRegionsEnabled = enabled;
			}
		});
	}

	/*
	 * with the key off in a world that never used the feature (no saved region size), a player's block change and a
	 * bucket use read nothing into the capitals file: the region size stays unsaved
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "capital_key_off_no_file")
	public static void keyOffChangeSavesNoRegionSize(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		CapitalRegionsData data = CapitalRegionsData.get(level);
		int saved = data.savedRegionChunks();
		boolean enabled = AWStructureStatics.capitalRegionsEnabled;
		try {
			AWStructureStatics.capitalRegionsEnabled = false;
			data.setSavedRegionChunks(0);
			BlockPos pos = helper.absolutePos(new BlockPos(2, 2, 2));
			CapitalBuilds.INSTANCE.playerChanged(level, pos, "test");
			check(data.savedRegionChunks() == 0, "a block change with the key off saved the region size " + data.savedRegionChunks());
			CapitalBuilds.INSTANCE.bucketAimed(level, pos, pos.above());
			check(data.savedRegionChunks() == 0, "a bucket use with the key off saved the region size " + data.savedRegionChunks());
			CapitalBuilds.INSTANCE.chunkLoaded(level, pos.getX() >> 4, pos.getZ() >> 4, false);
			check(data.savedRegionChunks() == 0, "a chunk load with the key off saved the region size " + data.savedRegionChunks());
		}
		finally {
			data.setSavedRegionChunks(saved);
			AWStructureStatics.capitalRegionsEnabled = enabled;
		}
		helper.succeed();
	}

	/*
	 * a planned square's land generates while the key is off, then the key is on again. The
	 * chunk is fresh, the square is kept and no try is used.
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "capital_key_off_land", timeoutTicks = 400)
	public static void landGeneratedWhileOffCostsNoTry(GameTestHelper helper) {
		if (net.shadowmage.ancientwarfare.gametest.GameTestSupport.skipMockServerPlayerTestWithEpicFight(helper, "landGeneratedWhileOffCostsNoTry")) {
			return;
		}
		ServerLevel level = helper.getLevel();
		int sx = 96;
		int sz = 40;
		CapitalRegionsData data = CapitalRegionsData.get(level);
		boolean enabled = AWStructureStatics.capitalRegionsEnabled;
		check(enabled, "the test needs capital_regions_enabled on");
		CapitalPlanner.Entry e = putPlanned(level, sx, sz);
		ChunkPos centre = new ChunkPos(Math.floorDiv(e.x(), 16), Math.floorDiv(e.z(), 16));
		ServerPlayer player;
		try {
			AWStructureStatics.capitalRegionsEnabled = false;
			level.getChunk(centre.x, centre.z); //generated while the key is off
			player = helper.makeMockServerPlayerInLevel();
			player.moveTo(e.x() + 0.5, 121, e.z() + 0.5, 0, 90); //in the town area: no build when the key is on again
		}
		catch (RuntimeException ex) {
			AWStructureStatics.capitalRegionsEnabled = enabled;
			data.removePlan(sx, sz);
			data.removeFresh(centre.toLong());
			throw ex;
		}
		long start = helper.getTick();
		int[] phase = new int[1];
		boolean[] done = new boolean[1];
		String[] verdict = new String[1];
		helper.succeedWhen(() -> {
			if (verdict[0] != null) {
				throw new GameTestAssertException(verdict[0]);
			}
			if (done[0]) {
				return;
			}
			boolean finish = false;
			try {
				if (phase[0] == 0) {
					if (helper.getTick() - start < 3) {
						throw new GameTestAssertException("the key stays off");
					}
					AWStructureStatics.capitalRegionsEnabled = enabled;
					phase[0] = 1;
					throw new GameTestAssertException("the key is on again");
				}
				if (helper.getTick() - start < 8) {
					throw new GameTestAssertException("waiting after the key came on");
				}
				finish = true;
				CapitalPlanner.Entry now = data.plan(sx, sz).of(e.faction().name());
				if (!now.equals(e) || data.tries(sx, sz, e.faction().name()) != 0) {
					stop(verdict, "land generated while the key was off left the square " + now.state() + " at " + now.x() + " " + now.z() + " with " + data.tries(sx, sz, e.faction().name()) + " tries");
				}
				if (!data.isFresh(centre.toLong())) {
					stop(verdict, "the chunk generated while the key was off is not fresh");
				}
			}
			finally {
				if (finish) {
					done[0] = true;
					AWStructureStatics.capitalRegionsEnabled = enabled;
					cleanUp(level, data, sx, sz, centre, player);
				}
			}
		});
	}
}
