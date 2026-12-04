package net.shadowmage.ancientwarfare.structure.town.capital;

import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.storage.LevelResource;
import net.shadowmage.ancientwarfare.structure.registry.BiomeSubstitutions;
import net.shadowmage.ancientwarfare.structure.town.CapitalTable;
import net.shadowmage.ancientwarfare.structure.town.TownPlacementValidator;
import net.shadowmage.ancientwarfare.structure.util.LegacyBiomes;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiPredicate;
import java.util.function.IntBinaryOperator;
import java.util.function.ToIntFunction;
import java.util.stream.Collectors;

/*
 * World adapters of the region capital planner. Nothing here loads or generates a chunk or writes a file.
 * - Existence (planner check 3): a chunk of the square is saved (the region file's offset table, read-only) or held in
 *   memory by the chunk map.
 * - Ground (checks 4 and 7): the centre chunk's height is not deep liquid, and at most town_search_rough_fraction of the
 *   chunks of the minSize area are rough (deep liquid, no ground, below h - town_search_height_drop or above that + 40), from the
 *   town search's chunk heights (a loaded chunk's own, else the generator estimate).
 * - Lookups: the planner's lookups for one plan, with every biome and chunk height read once (memoised).
 */
public final class CapitalWorld {
	private CapitalWorld() {}

	public static final int ROUGH = Integer.MIN_VALUE;
	private static final int[] NO_FILE = new int[0];
	/* the band a town area is built in above its lowest allowed chunk (TownPlacementValidator.commandArea) */
	public static final int HEIGHT_BAND = 40;

	/* the factions in CapitalTable's fixed order (the plan's draws follow the list order); minSize from the caller */
	public static List<CapitalPlanner.Faction> factions(ToIntFunction<String> minSizeOfTown) {
		List<CapitalPlanner.Faction> ret = new ArrayList<>();
		for (CapitalTable.Row row : CapitalTable.ROWS) {
			ret.add(new CapitalPlanner.Faction(row.faction(), row.town(), minSizeOfTown.applyAsInt(row.town())));
		}
		return List.copyOf(ret);
	}

	/* the folder of the dimension's region files */
	public static Path regionFolder(ServerLevel level) {
		return DimensionType.getStorageFolder(level.dimension(), level.getServer().getWorldPath(LevelResource.ROOT)).resolve("region");
	}

	/* the chunks (x, z) the square of a centre covers: the minSize area plus the margin */
	public static int[] squareChunks(CapitalPlanner.Faction faction, int x, int z) {
		int h = faction.halfSquare();
		return new int[] {Math.floorDiv(x - h, 16), Math.floorDiv(z - h, 16), Math.floorDiv(x + h - 1, 16), Math.floorDiv(z + h - 1, 16)};
	}

	/* the chunks (x, z) of the minSize area alone (the town area the roughness check reads) */
	public static int[] areaChunks(CapitalPlanner.Faction faction, int x, int z) {
		int h = faction.minSizeChunks() * 8;
		return new int[] {Math.floorDiv(x - h, 16), Math.floorDiv(z - h, 16), Math.floorDiv(x + h - 1, 16), Math.floorDiv(z + h - 1, 16)};
	}

	/*
	 * true when a chunk in minCx..maxCx, minCz..maxCz is saved in the region files of the folder: a missing
	 * r.<x>.<z>.mca means none of its 32 x 32 chunks is saved, else its 4 KB offset table is read once (headers caches
	 * it per plan) and an entry that is not 0 is a saved chunk (as RegionFile.hasChunk). A file that cannot be read
	 * counts as saved, so the square is skipped. Nothing is created.
	 */
	public static boolean anyChunkSaved(Path regionFolder, int minCx, int minCz, int maxCx, int maxCz, Map<Long, int[]> headers) {
		for (int rx = Math.floorDiv(minCx, 32); rx <= Math.floorDiv(maxCx, 32); rx++) {
			for (int rz = Math.floorDiv(minCz, 32); rz <= Math.floorDiv(maxCz, 32); rz++) {
				int fileX = rx;
				int fileZ = rz;
				int[] offsets = headers.computeIfAbsent(((long) rx << 32) | (rz & 0xFFFFFFFFL), k -> readOffsets(regionFolder.resolve("r." + fileX + "." + fileZ + ".mca")));
				if (offsets == NO_FILE) {
					continue;
				}
				if (offsets == null) {
					return true;
				}
				for (int cx = Math.max(minCx, rx * 32); cx <= Math.min(maxCx, rx * 32 + 31); cx++) {
					for (int cz = Math.max(minCz, rz * 32); cz <= Math.min(maxCz, rz * 32 + 31); cz++) {
						if (offsets[(cx & 31) + (cz & 31) * 32] != 0) {
							return true;
						}
					}
				}
			}
		}
		return false;
	}

	/* the chunks in minCx..maxCx, minCz..maxCz saved in the region files (offset entry not 0), as ChunkPos longs */
	public static List<Long> savedChunks(Path regionFolder, int minCx, int minCz, int maxCx, int maxCz, Map<Long, int[]> headers) {
		List<Long> ret = new ArrayList<>();
		for (int rx = Math.floorDiv(minCx, 32); rx <= Math.floorDiv(maxCx, 32); rx++) {
			for (int rz = Math.floorDiv(minCz, 32); rz <= Math.floorDiv(maxCz, 32); rz++) {
				int fileX = rx;
				int fileZ = rz;
				int[] offsets = headers.computeIfAbsent(((long) rx << 32) | (rz & 0xFFFFFFFFL), k -> readOffsets(regionFolder.resolve("r." + fileX + "." + fileZ + ".mca")));
				if (offsets == NO_FILE) {
					continue;
				}
				for (int cx = Math.max(minCx, rx * 32); cx <= Math.min(maxCx, rx * 32 + 31); cx++) {
					for (int cz = Math.max(minCz, rz * 32); cz <= Math.min(maxCz, rz * 32 + 31); cz++) {
						if (offsets == null || offsets[(cx & 31) + (cz & 31) * 32] != 0) {
							ret.add(net.minecraft.world.level.ChunkPos.asLong(cx, cz));
						}
					}
				}
			}
		}
		return ret;
	}

	/* the offset table of a region file, NO_FILE when it does not exist, null when it cannot be read */
	private static int[] readOffsets(Path file) {
		if (!Files.exists(file)) {
			return NO_FILE;
		}
		try (FileChannel channel = FileChannel.open(file, StandardOpenOption.READ)) {
			ByteBuffer buffer = ByteBuffer.allocate(4096);
			while (buffer.hasRemaining() && channel.read(buffer) > 0) {
				//read the whole table
			}
			buffer.flip();
			int[] offsets = new int[1024];
			for (int i = 0; i < 1024 && buffer.remaining() >= 4; i++) {
				offsets[i] = buffer.getInt();
			}
			return offsets;
		}
		catch (IOException e) {
			return null;
		}
	}

	/*
	 * true when the chunk map holds a chunk of the range at any status (generated but maybe not saved yet): a chunk
	 * holder in ChunkMap's visible map (getVisibleChunkIfPresent, public through NeoForge's access transformer). A pure
	 * map lookup: it never waits for a chunk to load or generate.
	 */
	public static boolean anyChunkInMemory(ServerLevel level, int minCx, int minCz, int maxCx, int maxCz) {
		net.minecraft.server.level.ChunkMap chunkMap = level.getChunkSource().chunkMap;
		for (int cx = minCx; cx <= maxCx; cx++) {
			for (int cz = minCz; cz <= maxCz; cz++) {
				if (chunkMap.getVisibleChunkIfPresent(net.minecraft.world.level.ChunkPos.asLong(cx, cz)) != null) {
					return true;
				}
			}
		}
		return false;
	}

	/*
	 * checks 4 and 7 for a square from chunk heights (ROUGH for deep liquid or no ground): false when the centre chunk is
	 * ROUGH or more than roughFraction of the square's chunks are rough
	 */
	public static boolean groundOk(CapitalPlanner.Faction faction, int x, int z, IntBinaryOperator chunkHeight, int heightDrop, float roughFraction) {
		int h = chunkHeight.applyAsInt(Math.floorDiv(x, 16), Math.floorDiv(z, 16));
		if (h == ROUGH) {
			return false;
		}
		int[] square = areaChunks(faction, x, z);
		int total = 0;
		int rough = 0;
		for (int cx = square[0]; cx <= square[2]; cx++) {
			for (int cz = square[1]; cz <= square[3]; cz++) {
				int height = chunkHeight.applyAsInt(cx, cz);
				total++;
				if (height == ROUGH || height < h - heightDrop || height > h - heightDrop + HEIGHT_BAND) {
					rough++;
				}
			}
		}
		return rough <= total * roughFraction;
	}

	/* the planner's lookups for one plan of one world; biomes and chunk heights read once, region headers once */
	public static final class Lookups implements CapitalPlanner.Lookups {
		private final ServerLevel level;
		private final BiPredicate<CapitalPlanner.Faction, CapitalBiomes.BiomeView> isHome;
		private final TownLookup towns;
		private final Map<Long, CapitalBiomes.BiomeView> biomes = new HashMap<>();
		private final Map<Long, Integer> heights = new HashMap<>();
		private final Map<Long, int[]> headers = new HashMap<>();
		private final Path regionFolder;
		public int biomeReads;
		public int heightReads;
		//diagnostics: time per kind of lookup (server thread)
		public long biomeNanos;
		public long heightNanos;
		public long headerNanos;
		public long memoryNanos;
		public int headerChecks;
		/*
		 * background: the chunk height estimates of a candidate are computed on ESTIMATE_THREADS of their own (the server
		 * thread only collects them); off: computed on the calling thread (one-pass plans, GameTest expectations)
		 */
		private boolean background;
		private volatile boolean cancelled;
		private final Map<Long, int[]> done = new java.util.concurrent.ConcurrentHashMap<>();
		private final java.util.Set<Long> requested = new java.util.HashSet<>();
		public final java.util.concurrent.atomic.AtomicLong backgroundNanos = new java.util.concurrent.atomic.AtomicLong();
		public final java.util.concurrent.atomic.AtomicInteger backgroundEstimates = new java.util.concurrent.atomic.AtomicInteger();
		public int cachedEstimates;

		public interface TownLookup {
			List<CapitalPlanner.Town> townsIn(int minX, int minZ, int maxX, int maxZ);
		}

		public Lookups(ServerLevel level, BiPredicate<CapitalPlanner.Faction, CapitalBiomes.BiomeView> isHome, TownLookup towns) {
			this.level = level;
			this.isHome = isHome;
			this.towns = towns;
			this.regionFolder = regionFolder(level);
		}

		@Override
		public CapitalBiomes.BiomeView biomeAt(int x, int z) {
			return biomes.computeIfAbsent(((long) x << 32) | (z & 0xFFFFFFFFL), k -> {
				biomeReads++;
				long t = System.nanoTime();
				CapitalBiomes.BiomeView v = view(LegacyBiomes.getSurfaceBiome(level, x, z));
				biomeNanos += System.nanoTime() - t;
				return v;
			});
		}

		@Override
		public boolean isHome(CapitalPlanner.Faction faction, CapitalBiomes.BiomeView biome) {
			return isHome.test(faction, biome);
		}

		@Override
		public CapitalBiomes.FactionBiomes tiersOf(CapitalPlanner.Faction faction) {
			return CapitalBiomes.factions().get(faction.name());
		}

		@Override
		public BiomeSubstitutions.Row exclude() {
			return CapitalBiomes.exclude();
		}

		@Override
		public List<CapitalPlanner.Town> townsIn(int minX, int minZ, int maxX, int maxZ) {
			return towns.townsIn(minX, minZ, maxX, maxZ);
		}

		/* world generation's plans: estimates in the background */
		public Lookups background() {
			background = true;
			return this;
		}

		/* the plan was dropped: estimates not started yet are skipped */
		public void cancel() {
			cancelled = true;
		}

		/*
		 * background: moves finished estimates in, asks for the missing ones of the candidate's area (the centre first) and
		 * says true when all are there, or when the centre is rough (groundOk reads only the centre then). Never computes
		 * an estimate on the calling thread (one in the town search's cache is taken as it is).
		 * Otherwise: computes the chunk heights the ground check reads, one at a time, until stop (after at least one).
		 */
		@Override
		public boolean groundReady(CapitalPlanner.Faction faction, int x, int z, java.util.function.BooleanSupplier stop) {
			if (background) {
				return groundReadyInBackground(faction, x, z);
			}
			int[] square = areaChunks(faction, x, z);
			boolean computed = false;
			for (int cx = square[0]; cx <= square[2]; cx++) {
				for (int cz = square[1]; cz <= square[3]; cz++) {
					long key = ((long) cx << 32) | (cz & 0xFFFFFFFFL);
					if (!heights.containsKey(key)) {
						if (computed && stop.getAsBoolean()) {
							return false;
						}
						long t = System.nanoTime();
						heights.put(key, TownPlacementValidator.capitalChunkHeight(level, cx, cz));
						heightNanos += System.nanoTime() - t;
						heightReads++;
						computed = true;
					}
				}
			}
			return true;
		}

		private boolean groundReadyInBackground(CapitalPlanner.Faction faction, int x, int z) {
			collect();
			long centre = ((long) Math.floorDiv(x, 16) << 32) | (Math.floorDiv(z, 16) & 0xFFFFFFFFL);
			ask(centre);
			Integer centreHeight = heights.get(centre);
			if (centreHeight != null && centreHeight == ROUGH) {
				return true;
			}
			int[] square = areaChunks(faction, x, z);
			boolean missing = centreHeight == null;
			for (int cx = square[0]; cx <= square[2]; cx++) {
				for (int cz = square[1]; cz <= square[3]; cz++) {
					long key = ((long) cx << 32) | (cz & 0xFFFFFFFFL);
					if (!heights.containsKey(key)) {
						missing |= !ask(key);
					}
				}
			}
			return !missing;
		}

		/* true when the key's height is there now (cached estimate), else it is asked for in the background */
		private boolean ask(long key) {
			if (heights.containsKey(key)) {
				return true;
			}
			int cx = (int) (key >> 32);
			int cz = (int) key;
			long chunk = net.minecraft.world.level.ChunkPos.asLong(cx, cz);
			if (TownPlacementValidator.hasEstimate(level, chunk)) {
				heights.put(key, TownPlacementValidator.capitalChunkHeight(level, cx, cz));
				cachedEstimates++;
				return true;
			}
			if (requested.add(key)) {
				net.minecraft.world.level.chunk.ChunkGenerator generator = level.getChunkSource().getGenerator();
				net.minecraft.world.level.levelgen.RandomState randomState = level.getChunkSource().randomState();
				net.minecraft.world.level.LevelHeightAccessor heightAccessor = net.minecraft.world.level.LevelHeightAccessor.create(level.getMinBuildHeight(), level.getHeight());
				executor().execute(() -> {
					if (cancelled) {
						return;
					}
					long t = System.nanoTime();
					int[] estimate;
					try {
						estimate = TownPlacementValidator.computeChunkEstimate(generator, randomState, heightAccessor, cx, cz);
					}
					catch (Throwable e) {
						estimate = FAILED_ESTIMATE;
					}
					backgroundNanos.addAndGet(System.nanoTime() - t);
					backgroundEstimates.incrementAndGet();
					done.put(key, estimate);
				});
			}
			return false;
		}

		/* the finished estimates into the plan's heights (and the town search's cache); server thread */
		private void collect() {
			if (done.isEmpty()) {
				return;
			}
			java.util.Iterator<Map.Entry<Long, int[]>> it = done.entrySet().iterator();
			while (it.hasNext()) {
				Map.Entry<Long, int[]> e = it.next();
				it.remove();
				int cx = (int) (e.getKey() >> 32);
				int cz = (int) (long) e.getKey();
				if (e.getValue() == FAILED_ESTIMATE) {
					heights.put(e.getKey(), TownPlacementValidator.capitalChunkHeight(level, cx, cz)); //the background thread failed: the old way
					heightReads++;
					continue;
				}
				TownPlacementValidator.putEstimate(level, net.minecraft.world.level.ChunkPos.asLong(cx, cz), e.getValue());
				heights.put(e.getKey(), TownPlacementValidator.capitalHeightOfEstimate(e.getValue()));
			}
		}

		@Override
		public boolean groundOk(CapitalPlanner.Faction faction, int x, int z) {
			return CapitalWorld.groundOk(faction, x, z, (cx, cz) -> heights.computeIfAbsent(((long) cx << 32) | (cz & 0xFFFFFFFFL), k -> TownPlacementValidator.capitalChunkHeight(level, cx, cz)),
					net.shadowmage.ancientwarfare.structure.config.AWStructureStatics.townSearchHeightDrop, net.shadowmage.ancientwarfare.structure.config.AWStructureStatics.townSearchRoughFraction);
		}

		@Override
		public boolean anyChunkExists(int minX, int minZ, int maxX, int maxZ) {
			int minCx = Math.floorDiv(minX, 16);
			int minCz = Math.floorDiv(minZ, 16);
			int maxCx = Math.floorDiv(maxX, 16);
			int maxCz = Math.floorDiv(maxZ, 16);
			headerChecks++;
			long t = System.nanoTime();
			boolean saved = anyChunkSaved(regionFolder, minCx, minCz, maxCx, maxCz, headers);
			long t2 = System.nanoTime();
			headerNanos += t2 - t;
			if (saved) {
				return true;
			}
			boolean held = anyChunkInMemory(level, minCx, minCz, maxCx, maxCz);
			memoryNanos += System.nanoTime() - t2;
			return held;
		}
	}

	private static final int[] FAILED_ESTIMATE = new int[0];
	/* the threads of the plans' height estimates: daemon, lowest priority, used by nothing else */
	public static final int ESTIMATE_THREADS = 2;
	private static java.util.concurrent.ExecutorService executor;

	private static synchronized java.util.concurrent.ExecutorService executor() {
		if (executor == null) {
			java.util.concurrent.atomic.AtomicInteger n = new java.util.concurrent.atomic.AtomicInteger();
			java.util.concurrent.ThreadPoolExecutor pool = new java.util.concurrent.ThreadPoolExecutor(ESTIMATE_THREADS, ESTIMATE_THREADS, 30, java.util.concurrent.TimeUnit.SECONDS,
					new java.util.concurrent.LinkedBlockingQueue<>(), runnable -> {
						Thread thread = new Thread(runnable, "AncientWarfare capital height estimates #" + n.incrementAndGet());
						thread.setDaemon(true);
						thread.setPriority(Thread.MIN_PRIORITY);
						return thread;
					});
			pool.allowCoreThreadTimeOut(true);
			executor = pool;
		}
		return executor;
	}

	/* server stop: the threads are stopped without waiting, queued estimates dropped */
	public static synchronized void shutdownEstimates() {
		if (executor != null) {
			executor.shutdownNow();
			executor = null;
		}
	}

	/* a biome holder as the planner sees it: its id and its tag ids */
	public static CapitalBiomes.BiomeView view(Holder<Biome> biome) {
		String id = biome.unwrapKey().map(k -> k.location().toString()).orElse("");
		Set<String> tags = biome.tags().map(t -> t.location().toString()).collect(Collectors.toUnmodifiableSet());
		return new CapitalBiomes.BiomeView(id, tags);
	}
}
