package net.shadowmage.ancientwarfare.structure.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.structure.config.AWStructureStatics;
import net.shadowmage.ancientwarfare.structure.gamedata.StructureEntry;
import net.shadowmage.ancientwarfare.structure.gamedata.StructureMap;
import net.shadowmage.ancientwarfare.structure.template.StructureTemplate;
import net.shadowmage.ancientwarfare.structure.template.StructureTemplateManager;
import net.shadowmage.ancientwarfare.structure.template.WorldGenStructureManager;
import net.shadowmage.ancientwarfare.structure.template.build.StructureBB;
import net.shadowmage.ancientwarfare.structure.template.build.validation.StructureValidationType;
import net.shadowmage.ancientwarfare.structure.template.build.validation.StructureValidator;
import net.shadowmage.ancientwarfare.structure.template.build.validation.properties.StructureValidationProperties;
import net.shadowmage.ancientwarfare.structure.template.scan.TemplateScanner;
import net.shadowmage.ancientwarfare.structure.town.TownBoundingArea;
import net.shadowmage.ancientwarfare.structure.town.TownEstimatePrefetch;
import net.shadowmage.ancientwarfare.structure.town.TownPlacementValidator;
import net.shadowmage.ancientwarfare.structure.worldgen.AttemptChunkPreparation;
import net.shadowmage.ancientwarfare.structure.worldgen.TerritoryManager;
import net.shadowmage.ancientwarfare.structure.worldgen.WaitingAttemptsData;
import net.shadowmage.ancientwarfare.structure.worldgen.WorldGenTickHandler;
import net.shadowmage.ancientwarfare.structure.worldgen.WorldStructureGenerator;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

/*
 * Improvement (not baseline, background_attempt_chunks). The tests use instances of AttemptChunkPreparation /
 * TownEstimatePrefetch of their own (not the world generator's) and run in a batch of their own: they register a test
 * template as the only world generation template and switch off the world generator's own attempts while they run, so
 * nothing else may generate at the same time. The game test world is flat; the attempts are made 20000 - 44000 blocks
 * away, where no chunk exists yet.
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class AttemptPreparationGameTests {
	private static final String TEMPLATE = "automation_empty";
	//one batch per test: the structure tests change the world generation template tables, the town test the town switch
	private static final String BATCH = "attempt_preparation";
	private static final String NAME = "gametest_attempt_hut";
	private static final int BORDER = 24;
	//chunks around an attempt's chunk that are compared (the hut plus its border spans at most 4 chunks each way)
	private static final int WINDOW = 5;

	private static void check(GameTestHelper helper, boolean condition, String message) {
		if (!condition) {
			helper.fail(message);
		}
	}

	/* a 5 x 4 x 5 hut, scanned from the test area and cleared again */
	private static StructureTemplate scanHut(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		BlockPos min = helper.absolutePos(new BlockPos(2, 2, 2));
		BlockPos max = min.offset(4, 3, 4);
		for (BlockPos p : BlockPos.betweenClosed(min, max)) {
			BlockState state = Blocks.AIR.defaultBlockState();
			boolean corner = (p.getX() == min.getX() || p.getX() == max.getX()) && (p.getZ() == min.getZ() || p.getZ() == max.getZ());
			if (p.getY() == min.getY()) {
				state = Blocks.STONE_BRICKS.defaultBlockState();
			} else if (corner) {
				state = Blocks.LAPIS_BLOCK.defaultBlockState();
			} else if (p.getY() == max.getY() && p.getX() == min.getX() + 2 && p.getZ() == min.getZ() + 2) {
				state = Blocks.GLOWSTONE.defaultBlockState();
			}
			level.setBlock(p, state, 3);
		}
		StructureTemplate template = TemplateScanner.scan(level, Collections.emptySet(), min, max, min.offset(2, 0, 0), 0, NAME);
		for (BlockPos p : BlockPos.betweenClosed(min, max)) {
			level.setBlock(p, Blocks.AIR.defaultBlockState(), 3);
		}
		StructureValidator validator = StructureValidationType.GROUND.getValidator();
		validator.setPropertyValue(StructureValidationProperties.WORLD_GEN, true);
		validator.setPropertyValue(StructureValidationProperties.BIOME_WHITE_LIST, false);
		validator.setPropertyValue(StructureValidationProperties.DIMENSION_WHITE_LIST, true);
		validator.setPropertyValue(StructureValidationProperties.DIMENSION_LIST, new int[] {0});
		validator.setPropertyValue(StructureValidationProperties.MIN_GENERATION_HEIGHT, level.getMinBuildHeight());
		validator.setPropertyValue(StructureValidationProperties.CLUSTER_VALUE, 0);
		validator.setPropertyValue(StructureValidationProperties.BORDER_SIZE, BORDER);
		validator.setPropertyValue(StructureValidationProperties.TERRITORY_NAME, "gametest_attempt");
		template.setValidationSettings(validator);
		return template;
	}

	/* the test template becomes the only world generation template; the world generator's own attempts are off */
	private static final class Setup implements AutoCloseable {
		private final boolean structures = AWStructureStatics.enableStructureGeneration;
		private final boolean towns = AWStructureStatics.enableTownGeneration;
		private boolean closed;

		private Setup(StructureTemplate template) {
			AWStructureStatics.enableStructureGeneration = false;
			AWStructureStatics.enableTownGeneration = false;
			WorldGenStructureManager.INSTANCE.clearCachedTemplates();
			TerritoryManager.clearTerritoryCache();
			WorldGenStructureManager.INSTANCE.loadBiomeList();
			StructureTemplateManager.addTemplate(template);
		}

		@Override
		public void close() {
			if (closed) {
				return;
			}
			closed = true;
			StructureTemplateManager.removeTemplate(NAME);
			WorldGenStructureManager.INSTANCE.rebuild();
			AWStructureStatics.enableStructureGeneration = structures;
			AWStructureStatics.enableTownGeneration = towns;
		}
	}

	/* what generateAt draws first from the chunk's seed: x and z offset in the chunk and the facing */
	private static int[] seedDraws(int chunkX, int chunkZ) {
		Random rng = new Random((((long) chunkX) << 32) | (((long) chunkZ) & 0xffffffffL));
		return new int[] {rng.nextInt(16), rng.nextInt(16), rng.nextInt(4)};
	}

	/* a chunk near (fromX, chunkZ) whose seed gives the same position in the chunk and facing as 'like' */
	private static ChunkPos findTwin(ChunkPos like, int fromX) {
		int[] want = seedDraws(like.x, like.z);
		for (int x = fromX; x < fromX + 200000; x++) {
			int[] got = seedDraws(x, like.z);
			if (got[0] == want[0] && got[1] == want[1] && got[2] == want[2]) {
				return new ChunkPos(x, like.z);
			}
		}
		return null;
	}

	/* chunk offsets (relative to 'center') of the full chunks in the window around it */
	private static Set<String> fullChunks(ServerLevel level, ChunkPos center) {
		Set<String> full = new TreeSet<>();
		for (int dx = -WINDOW; dx <= WINDOW; dx++) {
			for (int dz = -WINDOW; dz <= WINDOW; dz++) {
				if (level.getChunkSource().getChunkNow(center.x + dx, center.z + dz) != null) {
					full.add(dx + "," + dz);
				}
			}
		}
		return full;
	}

	private static Optional<StructureEntry> entry(ServerLevel level, ChunkPos chunk) {
		List<StructureEntry> entries = new ArrayList<>(StructureMap.get(level).getEntriesNear(level, chunk.getMiddleBlockX(), chunk.getMiddleBlockZ(), 1, true, new ArrayList<>()));
		entries.removeIf(e -> !e.getName().equals(NAME));
		return entries.size() == 1 ? Optional.of(entries.get(0)) : Optional.empty();
	}

	private static String relative(StructureBB bb, ChunkPos chunk) {
		return bb.min.offset(-chunk.getMinBlockX(), 0, -chunk.getMinBlockZ()) + " - " + bb.max.offset(-chunk.getMinBlockX(), 0, -chunk.getMinBlockZ());
	}

	/* true when the chunk still has a ticket of AttemptChunkPreparation (the ticket map is read by reflection) */
	@SuppressWarnings("unchecked")
	private static boolean hasAttemptTicket(ServerLevel level, long pos) {
		try {
			java.lang.reflect.Field field = net.minecraft.server.level.DistanceManager.class.getDeclaredField("tickets");
			field.setAccessible(true);
			java.util.Map<Long, ? extends Iterable<net.minecraft.server.level.Ticket<?>>> tickets = (java.util.Map<Long, ? extends Iterable<net.minecraft.server.level.Ticket<?>>>) field.get(level.getChunkSource().chunkMap.getDistanceManager());
			Iterable<net.minecraft.server.level.Ticket<?>> set = tickets.get(pos);
			if (set != null) {
				for (net.minecraft.server.level.Ticket<?> ticket : set) {
					if (ticket.getType() == AttemptChunkPreparation.getTicketType()) {
						return true;
					}
				}
			}
			return false;
		}
		catch (ReflectiveOperationException ex) {
			throw new IllegalStateException("cannot read the chunk tickets", ex);
		}
	}

	/*
	 * An attempt whose border reaches chunks that do not exist yet waits until they are generated (the preparation says
	 * "not ready" and holds tickets), then the attempt gives the same result as the original path (switch off) at a twin
	 * chunk (same position in the chunk, same facing, flat terrain): the same structure map entry relative to the chunk,
	 * the same blocks once built. It makes no chunk full (the original path does); the tickets are gone afterwards.
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = BATCH, timeoutTicks = 1200)
	public static void improvementAttemptWaitsForChunksAndPlacesTheSame(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		Setup setup = new Setup(scanHut(helper));
		AttemptChunkPreparation preparation = new AttemptChunkPreparation();
		Object owner = new Object();
		ChunkPos sync = new ChunkPos(1250, 1250);
		ChunkPos async = findTwin(sync, 1400);
		AtomicInteger phase = new AtomicInteger();
		AtomicInteger ticks = new AtomicInteger();
		AtomicReference<Set<String>> fullSync = new AtomicReference<>();
		AtomicReference<List<Long>> ticketed = new AtomicReference<>();
		AtomicReference<StructureBB[]> bbs = new AtomicReference<>();
		int builtBefore = WorldGenTickHandler.INSTANCE.getStructuresGenerated();
		try {
			check(helper, async != null, "no twin chunk found");
			//synchronous (original) path at the first chunk
			level.getChunk(sync.x, sync.z);
			check(helper, fullChunks(level, sync).size() == 1, "chunks around the first attempt exist already: " + fullChunks(level, sync));
			boolean background = AWStructureStatics.backgroundAttemptChunks;
			AWStructureStatics.backgroundAttemptChunks = false;
			try {
				WorldStructureGenerator.INSTANCE.generateAt(sync.x, sync.z, level);
			}
			finally {
				AWStructureStatics.backgroundAttemptChunks = background;
			}
			fullSync.set(fullChunks(level, sync));
			check(helper, entry(level, sync).isPresent(), "the synchronous attempt generated nothing");
			check(helper, fullSync.get().size() > 4, "the synchronous attempt read too few chunks to test anything: " + fullSync.get());
			//prepared path at the twin
			level.getChunk(async.x, async.z);
			check(helper, !preparation.isReady(owner, level, async.x, async.z, level.getServer().getTickCount()), "the attempt did not wait for its chunks");
			check(helper, preparation.getTicketCount() > 0, "no chunk tickets for the waiting attempt");
		}
		catch (RuntimeException ex) {
			preparation.release();
			setup.close();
			throw ex;
		}
		helper.onEachTick(() -> {
			try {
				ticks.incrementAndGet();
				check(helper, ticks.get() < 1100, "phase " + phase.get() + " not complete after " + ticks.get() + " ticks");
				if (phase.get() == 0) {
					if (!preparation.isReady(owner, level, async.x, async.z, level.getServer().getTickCount())) {
						return;
					}
					check(helper, ticks.get() < AttemptChunkPreparation.ATTEMPT_WAIT_TICKS, "the attempt timed out instead of getting its chunks");
					ticketed.set(preparation.getTicketedChunks());
					Set<String> fullBefore = fullChunks(level, async);
					WorldStructureGenerator.INSTANCE.generateAt(async.x, async.z, level);
					Set<String> fullAsync = fullChunks(level, async);
					preparation.done(owner);
					check(helper, preparation.getTicketCount() == 0, "tickets left after the attempt: " + preparation.getTicketCount());
					check(helper, fullAsync.equals(fullBefore), "the prepared attempt made chunks full: before " + fullBefore + ", after " + fullAsync);
					check(helper, fullAsync.size() < fullSync.get().size(), "as many full chunks as with the synchronous attempt: " + fullAsync);
					Optional<StructureEntry> a = entry(level, sync);
					Optional<StructureEntry> b = entry(level, async);
					check(helper, b.isPresent(), "the prepared attempt generated nothing");
					check(helper, relative(a.get().getBB(), sync).equals(relative(b.get().getBB(), async)), "structure map entries differ: " + relative(a.get().getBB(), sync) + " / " + relative(b.get().getBB(), async));
					bbs.set(new StructureBB[] {a.get().getBB(), b.get().getBB()});
					AncientWarfare.LOG.info("improvementAttemptWaitsForChunksAndPlacesTheSame: waited {} ticks, {} chunk tickets, full chunks {}", ticks.get(), ticketed.get().size(), fullAsync.size());
					phase.set(1);
					ticks.set(0);
					return;
				}
				if (phase.get() == 1) {
					//no ticket of the preparation is left on any of its chunks
					for (long pos : ticketed.get()) {
						check(helper, !hasAttemptTicket(level, pos), "chunk " + new ChunkPos(pos) + " still has an attempt ticket");
					}
					phase.set(2);
					return;
				}
				if (phase.get() == 2) {
					if (WorldGenTickHandler.INSTANCE.getStructuresGenerated() < builtBefore + 2 || !WorldGenTickHandler.INSTANCE.isIdle()) {
						return;
					}
					StructureBB a = bbs.get()[0];
					StructureBB b = bbs.get()[1];
					BlockPos shift = b.min.subtract(a.min);
					int compared = 0;
					for (BlockPos p : BlockPos.betweenClosed(a.min.offset(-BORDER, -2, -BORDER), a.max.offset(BORDER, 2, BORDER))) {
						BlockState sa = level.getBlockState(p);
						BlockState sb = level.getBlockState(p.offset(shift));
						check(helper, sa == sb, "block at " + p + ": synchronous " + sa + ", prepared " + sb);
						compared++;
					}
					check(helper, a.min.getY() == b.min.getY(), "different heights");
					check(helper, level.getBlockState(a.min).is(Blocks.STONE_BRICKS) || count(level, a, Blocks.STONE_BRICKS) == 25, "the structure was not built");
					AncientWarfare.LOG.info("improvementAttemptWaitsForChunksAndPlacesTheSame: {} block states identical", compared);
					phase.set(3);
					preparation.release();
					setup.close();
					helper.succeed();
				}
			}
			catch (RuntimeException ex) {
				preparation.release();
				setup.close();
				throw ex;
			}
		});
	}

	private static int count(ServerLevel level, StructureBB bb, net.minecraft.world.level.block.Block block) {
		int found = 0;
		for (BlockPos p : BlockPos.betweenClosed(bb.min, bb.max)) {
			if (level.getBlockState(p).is(block)) {
				found++;
			}
		}
		return found;
	}

	/*
	 * An attempt whose chunks are not there after ATTEMPT_WAIT_TICKS does not run: its turn is over, its tickets are
	 * removed and no chunk was made full for it. In a later turn it gets its chunks and generates.
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = BATCH + "_timeout", timeoutTicks = 6000)
	public static void improvementAttemptOutOfTimeGetsAnotherTurn(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		Setup setup = new Setup(scanHut(helper));
		AttemptChunkPreparation preparation = new AttemptChunkPreparation();
		Object owner = new Object();
		ChunkPos chunk = new ChunkPos(1250, 2000);
		List<Long> ticketed;
		try {
			level.getChunk(chunk.x, chunk.z);
			Set<String> fullBefore = fullChunks(level, chunk);
			long tick = level.getServer().getTickCount();
			//every ask within one server tick: the chunks cannot get ready meanwhile
			for (int i = 0; i < AttemptChunkPreparation.ATTEMPT_WAIT_TICKS; i++) {
				check(helper, !preparation.isReady(owner, level, chunk.x, chunk.z, tick + i), "the attempt did not wait for its chunks");
				check(helper, !preparation.isOutOfTime(), "the turn is over after " + (i + 1) + " ticks");
			}
			ticketed = preparation.getTicketedChunks();
			check(helper, !preparation.isReady(owner, level, chunk.x, chunk.z, tick + AttemptChunkPreparation.ATTEMPT_WAIT_TICKS), "the attempt runs without its chunks");
			check(helper, preparation.isOutOfTime(), "the turn is not over after " + AttemptChunkPreparation.ATTEMPT_WAIT_TICKS + " ticks");
			preparation.done(owner);
			check(helper, preparation.getTicketCount() == 0 && !preparation.isOutOfTime(), "the next turn does not start afresh");
			check(helper, fullChunks(level, chunk).equals(fullBefore), "chunks were made full for the waiting attempt");
			check(helper, entry(level, chunk).isEmpty(), "a structure without its chunks");
		}
		catch (RuntimeException ex) {
			preparation.release();
			setup.close();
			throw ex;
		}
		List<Long> released = ticketed;
		AtomicInteger ticks = new AtomicInteger();
		AtomicInteger turns = new AtomicInteger(1);
		AtomicInteger phase = new AtomicInteger();
		helper.onEachTick(() -> {
			try {
				int t = ticks.incrementAndGet();
				check(helper, t < 5900, "phase " + phase.get() + " not complete after " + t + " ticks, turn " + turns.get());
				if (phase.get() == 0 && t == 2) {
					for (long pos : released) {
						check(helper, !hasAttemptTicket(level, pos), "chunk " + new ChunkPos(pos) + " still has an attempt ticket");
					}
					phase.set(1);
				} else if (phase.get() == 1) {
					if (!isReadyInTurns(preparation, owner, level, chunk, turns)) {
						return;
					}
					WorldStructureGenerator.INSTANCE.generateAt(chunk.x, chunk.z, level);
					preparation.done(owner);
					check(helper, entry(level, chunk).isPresent(), "the attempt generated nothing in turn " + turns.get());
					phase.set(2);
				} else if (phase.get() == 2 && WorldGenTickHandler.INSTANCE.isIdle()) {
					phase.set(3);
					setup.close();
					helper.succeed();
				}
			}
			catch (RuntimeException ex) {
				preparation.release();
				setup.close();
				throw ex;
			}
		});
	}

	/* isReady the way the world generator asks: a turn that is over is followed by the next one */
	private static boolean isReadyInTurns(AttemptChunkPreparation preparation, Object owner, ServerLevel level, ChunkPos chunk, AtomicInteger turns) {
		if (preparation.isReady(owner, level, chunk.x, chunk.z, level.getServer().getTickCount())) {
			return true;
		}
		if (preparation.isOutOfTime()) {
			preparation.done(owner);
			turns.incrementAndGet();
		}
		return false;
	}

	//wide enough that the first columns and the chunks around them are much less than the whole ring
	private static final int WIDE_BORDER = 160;

	/*
	 * A wide site: one column that is too high refuses it, and an open one is accepted, the same as the original way (switch
	 * off). When one of the columns that are looked at first refuses it, the other chunks are never asked for.
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = BATCH + "_early", timeoutTicks = 12000)
	public static void improvementEarlyRefusalIsTheOriginalResult(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		StructureTemplate template = scanHut(helper);
		template.getValidationSettings().setPropertyValue(StructureValidationProperties.BORDER_SIZE, WIDE_BORDER);
		Setup setup = new Setup(template);
		AttemptChunkPreparation preparation = new AttemptChunkPreparation();
		String[] cases = {"first column", "last sample", "other column", "open"};
		int[] tickets = new int[cases.length];
		AtomicInteger at = new AtomicInteger();
		AtomicInteger ticks = new AtomicInteger();
		AtomicInteger turns = new AtomicInteger();
		AtomicReference<Object> owner = new AtomicReference<>();
		AtomicReference<BlockPos> site = new AtomicReference<>();
		AtomicReference<StructureBB> box = new AtomicReference<>();
		helper.onEachTick(() -> {
			int n = at.get();
			if (n > cases.length) {
				return;
			}
			try {
				check(helper, ticks.incrementAndGet() < 11900, "case " + n + " not complete, turn " + turns.get());
				if (n == cases.length) {
					if (WorldGenTickHandler.INSTANCE.isIdle()) {
						check(helper, tickets[0] * 2 < tickets[3] && tickets[1] < tickets[2] && tickets[1] < tickets[3], "chunk tickets: " + java.util.Arrays.toString(tickets));
						check(helper, preparation.getRefusedEarly() == 2, "refused early: " + preparation.getRefusedEarly());
						AncientWarfare.LOG.info("improvementEarlyRefusalIsTheOriginalResult: chunk tickets {} for {}", java.util.Arrays.toString(tickets), java.util.Arrays.toString(cases));
						at.incrementAndGet();
						setup.close();
						helper.succeed();
					}
					return;
				}
				ChunkPos chunk = new ChunkPos(1250 + n * 60, 2600);
				if (owner.get() == null) {
					level.getChunk(chunk.x, chunk.z);
					int[] draws = seedDraws(chunk.x, chunk.z);
					int x = chunk.getMinBlockX() + draws[0];
					int z = chunk.getMinBlockZ() + draws[1];
					BlockPos pos = new BlockPos(x, WorldStructureGenerator.getTargetY(level, x, z, false) + 1, z);
					StructureBB bb = new StructureBB(pos, net.minecraft.core.Direction.from2DDataValue(draws[2]), template.getSize(), template.getOffset());
					site.set(pos);
					box.set(bb);
					int[][] samples = template.getValidationSettings().getBorderSamples(bb);
					int[] column = n == 0 ? samples[0] : n == 1 ? samples[samples.length - 1] : new int[] {bb.min.getX() - WIDE_BORDER + 20, bb.min.getZ() - WIDE_BORDER};
					if (n < 3) {
						for (int y = pos.getY(); y < pos.getY() + 40; y++) {
							level.setBlock(new BlockPos(column[0], y, column[1]), Blocks.STONE.defaultBlockState(), 2);
						}
					}
					owner.set(new Object());
				}
				boolean ready = isReadyInTurns(preparation, owner.get(), level, chunk, turns);
				tickets[n] = Math.max(tickets[n], preparation.getTicketCount());
				if (!ready) {
					return;
				}
				if (n == 3) {
					//only the checks: a site this wide takes long to prepare (improvementAttemptWaitsForChunksAndPlacesTheSame builds one)
					BlockPos pos = site.get();
					net.minecraft.core.Direction face = net.minecraft.core.Direction.from2DDataValue(seedDraws(chunk.x, chunk.z)[2]);
					check(helper, template.getValidationSettings().validatePlacement(level, net.shadowmage.ancientwarfare.structure.worldgen.PreparedTerrain.of(level), pos.getX(), pos.getY(), pos.getZ(), face, template, box.get()), "the open site is refused");
					preparation.done(owner.get());
					owner.set(null);
					at.incrementAndGet();
					return;
				}
				int loads = WorldGenTickHandler.INSTANCE.getNewChunkLoads();
				WorldStructureGenerator.INSTANCE.generateAt(chunk.x, chunk.z, level);
				preparation.done(owner.get());
				check(helper, WorldGenTickHandler.INSTANCE.getNewChunkLoads() == loads, cases[n] + ": the attempt made chunks full");
				check(helper, entry(level, chunk).isEmpty(), cases[n] + ": generated " + entry(level, chunk).isPresent());
				boolean background = AWStructureStatics.backgroundAttemptChunks;
				AWStructureStatics.backgroundAttemptChunks = false;
				try {
					WorldStructureGenerator.INSTANCE.generateAt(chunk.x, chunk.z, level);
				}
				finally {
					AWStructureStatics.backgroundAttemptChunks = background;
				}
				check(helper, entry(level, chunk).isEmpty(), cases[n] + ": the original way generates here");
				owner.set(null);
				at.incrementAndGet();
			}
			catch (RuntimeException ex) {
				at.set(cases.length + 1);
				preparation.release();
				setup.close();
				throw ex;
			}
		});
	}

	/*
	 * A build holds the chunks of every block its site preparation can change and of the blocks around those that the
	 * change can ask for (NEIGHBOUR_REACH): a chunk that is missing there would be generated on the server thread.
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE)
	public static void improvementBuildHoldsTheNeighbourChunks(GameTestHelper helper) {
		int checked = 0;
		for (StructureTemplate template : StructureTemplateManager.getLoadedTemplates()) {
			int margin = new net.shadowmage.ancientwarfare.structure.template.build.StructureBuilderWorldGen(helper.getLevel(), template, net.minecraft.core.Direction.NORTH, helper.absolutePos(BlockPos.ZERO)).getChunkMargin();
			int reach = Math.max(template.getValidationSettings().getBorderSize(), template.getValidationSettings().getWorldGenReach());
			check(helper, margin >= reach + 3, template.name + ": margin " + margin + ", reach " + reach);
			checked++;
		}
		check(helper, checked > 0, "no templates");
		helper.succeed();
	}

	/*
	 * A structure whose site preparation ends exactly at a chunk border, with a tree that reaches to the last block, far
	 * out where the next chunk does not exist: the build makes no chunk on the server thread. A listener asks for the
	 * redstone signal at every changed block, as other mods do.
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = BATCH + "_edge", timeoutTicks = 6000)
	public static void improvementBuildAtTheChunkEdgeLoadsNothing(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		int reach = 10;
		Setup setup = new Setup(scanHut(helper));
		java.util.function.Consumer<net.neoforged.neoforge.event.level.BlockEvent.NeighborNotifyEvent> signals = e -> {
			if (e.getLevel() == level) {
				level.getBestNeighborSignal(e.getPos());
			}
		};
		AtomicInteger loads = new AtomicInteger(-1);
		AtomicInteger ticks = new AtomicInteger();
		AtomicReference<BlockPos> lastLeaf = new AtomicReference<>();
		Runnable close = () -> {
			net.neoforged.neoforge.common.NeoForge.EVENT_BUS.unregister(signals);
			setup.close();
		};
		net.shadowmage.ancientwarfare.structure.template.build.BudgetedBuild build;
		try {
			StructureTemplate template = StructureTemplateManager.getTemplate(NAME).orElseThrow();
			template.getValidationSettings().setPropertyValue(StructureValidationProperties.BORDER_SIZE, reach);
			BlockPos pos = new BlockPos(1250 * 16, 40, 2600 * 16); //above y 0: the ground smoothing takes a height of 0 or less for "none"
			StructureBB first = new net.shadowmage.ancientwarfare.structure.template.build.StructureBuilderWorldGen(level, template, net.minecraft.core.Direction.NORTH, pos).getBoundingBox();
			pos = pos.offset(15 - (first.max.getX() + reach & 15), 0, 15 - (first.max.getZ() + reach & 15));
			net.shadowmage.ancientwarfare.structure.template.build.StructureBuilderWorldGen builder = new net.shadowmage.ancientwarfare.structure.template.build.StructureBuilderWorldGen(level, template, net.minecraft.core.Direction.NORTH, pos);
			StructureBB bb = builder.getBoundingBox();
			check(helper, (bb.max.getX() + reach & 15) == 15 && (bb.max.getZ() + reach & 15) == 15, "the site does not end at a chunk border: " + bb.max);
			build = new net.shadowmage.ancientwarfare.structure.template.build.BudgetedBuild(builder, () -> {
				//the site's chunks are there: a stone plateau over all of them and the tree, without telling the neighbours
				int ground = bb.min.getY() + template.getOffset().getY() - 1;
				for (BlockPos p : BlockPos.betweenClosed(bb.min.getX() - reach - 16, ground - 4, bb.min.getZ() - reach - 16, bb.max.getX() + reach + 16, ground, bb.max.getZ() + reach + 16)) {
					if (level.getChunkSource().getChunkNow(p.getX() >> 4, p.getZ() >> 4) != null) {
						level.setBlock(p, Blocks.STONE.defaultBlockState(), 18);
					}
				}
				int y = bb.max.getY() + 3;
				for (int i = 0; i <= reach; i++) { //a branch, and the leaves up to 6 blocks away from it that count as its tree
					lastLeaf.set(new BlockPos(bb.max.getX() + i, y, bb.max.getZ()));
					level.setBlock(lastLeaf.get(), (i < reach - 4 ? Blocks.OAK_LOG : Blocks.OAK_LEAVES).defaultBlockState(), 18);
				}
				net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.level.BlockEvent.NeighborNotifyEvent.class, signals);
				loads.set(WorldGenTickHandler.INSTANCE.getNewChunkLoads());
			}, null, false);
		}
		catch (RuntimeException ex) {
			close.run();
			throw ex;
		}
		helper.onEachTick(() -> {
			try {
				if (ticks.get() < 0) {
					return;
				}
				check(helper, ticks.incrementAndGet() < 5000, "the build is not complete after " + ticks.get() + " ticks");
				if (!build.work(System.nanoTime() + 1000000L, false)) {
					if (!build.isStarted()) {
						java.util.concurrent.locks.LockSupport.parkNanos(1000000L); //the game test server does not wait between ticks
					}
					return;
				}
				check(helper, !build.isFailed(), "the build failed");
				check(helper, level.getBlockState(lastLeaf.get()).isAir(), "the last leaf at " + lastLeaf.get() + " was not cleared, the test tests nothing");
				int made = WorldGenTickHandler.INSTANCE.getNewChunkLoads() - loads.get();
				AncientWarfare.LOG.info("improvementBuildAtTheChunkEdgeLoadsNothing: EDGE complete after {} ticks, {} chunks made on the server thread", ticks.get(), made);
				check(helper, made == 0, "the build made " + made + " chunks on the server thread");
				ticks.set(-1);
				close.run();
				helper.succeed();
			}
			catch (RuntimeException ex) {
				ticks.set(-1);
				close.run();
				throw ex;
			}
		});
	}

	/*
	 * A chunk that is needed again by the generation puts its unload task back until the generation is finished. The queue
	 * the server empties at a stop gives each task one try per pass, loses none and keeps the order.
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE)
	public static void improvementClosingWorldDoesNotHang(GameTestHelper helper) {
		try {
			check(helper, java.util.Queue.class.isAssignableFrom(net.shadowmage.ancientwarfare.structure.worldgen.ClosingUnloadQueue.field().getType()), "ChunkMap.unloadQueue is no queue");
		}
		catch (ReflectiveOperationException ex) {
			check(helper, false, "ChunkMap.unloadQueue: " + ex);
		}
		java.util.Queue<Runnable> original = new java.util.concurrent.ConcurrentLinkedQueue<>();
		java.util.Queue<Runnable> queue = new net.shadowmage.ancientwarfare.structure.worldgen.ClosingUnloadQueue(original);
		StringBuilder ran = new StringBuilder();
		boolean[] generated = {false};
		original.add(() -> ran.append('a'));
		Runnable[] waiting = new Runnable[1];
		waiting[0] = () -> {
			ran.append(generated[0] ? 'W' : 'w');
			if (!generated[0]) {
				original.add(waiting[0]); //as ChunkMap.scheduleUnload does
			}
		};
		original.add(waiting[0]);
		queue.add(() -> ran.append('b'));
		for (int pass = 0; pass < 4; pass++) {
			generated[0] = pass == 2;
			Runnable task;
			int guard = 0;
			while ((task = queue.poll()) != null) {
				check(helper, ++guard < 100, "the pass does not end");
				task.run();
			}
			ran.append('|');
		}
		check(helper, ran.toString().equals("awb|w|W||") && queue.isEmpty() && original.isEmpty(), "passes: " + ran);
		helper.succeed();
	}

	/* the attempts that wait at a server stop are in the saved data of their dimension, in order, and taken only once */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE)
	public static void improvementWaitingAttemptsSurviveSaveLoad(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		long[] structures = {ChunkPos.asLong(5, -7), ChunkPos.asLong(-100000, 200000), ChunkPos.asLong(0, 0)};
		long[] towns = {ChunkPos.asLong(-1, -1), ChunkPos.asLong(5, -7)};
		WaitingAttemptsData data = new WaitingAttemptsData("test");
		check(helper, data.takeStructures().length == 0 && data.takeTowns().length == 0 && !data.isDirty(), "empty data is dirty");
		for (long chunk : structures) {
			data.addStructure(chunk);
		}
		for (long chunk : towns) {
			data.addTown(chunk);
		}
		check(helper, data.isDirty(), "waiting attempts are not saved");
		WaitingAttemptsData loaded = new WaitingAttemptsData("test");
		loaded.readFromNBT(data.save(new net.minecraft.nbt.CompoundTag(), level.registryAccess()));
		check(helper, java.util.Arrays.equals(loaded.takeStructures(), structures), "structure attempts changed");
		check(helper, java.util.Arrays.equals(loaded.takeTowns(), towns), "town attempts changed");
		check(helper, loaded.isDirty() && loaded.takeStructures().length == 0 && loaded.takeTowns().length == 0, "taken attempts stay in the file");
		helper.succeed();
	}

	private static String describe(Optional<TownBoundingArea> area) {
		return area.map(a -> a.getChunkMinX() + "," + a.getChunkMinZ() + " - " + a.getChunkMaxX() + "," + a.getChunkMaxZ() + " y " + a.getMinY() + "-" + a.getMaxY() + " surface " + a.getSurfaceY()).orElse("none");
	}

	/*
	 * A town search over chunks that do not exist yet finds the same area when its height estimates are computed on the
	 * background threads (the attempt waits for them, the server thread computes none) as when the server thread
	 * computes them during the search.
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = BATCH + "_town", timeoutTicks = 7000)
	public static void improvementTownSearchSameWithBackgroundEstimates(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		int x = 44000;
		int z = 20000;
		boolean towns = AWStructureStatics.enableTownGeneration;
		float rough = AWStructureStatics.townSearchRoughFraction;
		AWStructureStatics.enableTownGeneration = false;
		//the flat test world is below the town height band everywhere ("too low"); with every such chunk allowed the search
		//grows to its full size over chunks that do not exist, which is what the test needs
		AWStructureStatics.townSearchRoughFraction = 1.0f;
		TownEstimatePrefetch prefetch = new TownEstimatePrefetch();
		//the GameTest server does not pace its ticks: 400 ticks (20 s in a game) can pass before the estimate threads are
		//done, so this test gives the attempt a longer wait limit and checks that it did not reach it
		int waitTicks = 6000;
		TownPlacementValidator.clearEstimates();
		int before = TownPlacementValidator.estimatesComputed;
		String expected = describe(TownPlacementValidator.findGenerationPosition(level, x, z));
		int computedSync = TownPlacementValidator.estimatesComputed - before;
		TownPlacementValidator.clearEstimates();
		Object owner = new Object();
		AtomicReference<String> result = new AtomicReference<>();
		AtomicInteger ticks = new AtomicInteger();
		int computedBefore = TownPlacementValidator.estimatesComputed;
		helper.onEachTick(() -> {
			if (result.get() != null) {
				return;
			}
			try {
				ticks.incrementAndGet();
				if (ticks.get() > 6500) {
					result.set("none (timed out)");
					helper.fail("the town attempt did not run within 6500 ticks");
				}
				if (!prefetch.tryAttempt(owner, level, x, z, level.getServer().getTickCount(), waitTicks,
						() -> result.set(describe(TownPlacementValidator.findGenerationPosition(level, x, z))))) {
					return;
				}
				check(helper, computedSync > 10, "the search used only " + computedSync + " estimates; nothing to test");
				check(helper, expected.equals(result.get()), "town area: synchronous " + expected + ", background " + result.get());
				check(helper, prefetch.getAttemptsWaited() == 1 && ticks.get() < waitTicks, "the attempt did not wait for its estimates, or timed out (" + ticks.get() + " ticks)");
				check(helper, TownPlacementValidator.estimatesComputed == computedBefore, (TownPlacementValidator.estimatesComputed - computedBefore) + " estimates computed on the server thread");
				AncientWarfare.LOG.info("improvementTownSearchSameWithBackgroundEstimates: {} after {} ticks, {} estimates in the background ({} needed synchronously)", result.get(), ticks.get(), prefetch.getEstimatesRequested(), computedSync);
				helper.succeed();
			}
			finally {
				if (result.get() != null) {
					prefetch.shutdown();
					AWStructureStatics.enableTownGeneration = towns;
					AWStructureStatics.townSearchRoughFraction = rough;
				}
			}
		});
	}
}
