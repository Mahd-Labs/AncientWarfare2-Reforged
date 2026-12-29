package net.shadowmage.ancientwarfare.structure.town.capital;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.shadowmage.ancientwarfare.structure.AncientWarfareStructure;
import net.shadowmage.ancientwarfare.structure.gamedata.StructureEntry;
import net.shadowmage.ancientwarfare.structure.gamedata.StructureMap;
import net.shadowmage.ancientwarfare.structure.template.build.StructureBB;
import net.shadowmage.ancientwarfare.structure.template.build.StructurePlacementQueue;
import net.shadowmage.ancientwarfare.structure.town.TownEstimatePrefetch;
import net.shadowmage.ancientwarfare.structure.town.TownPlacementValidator;
import net.shadowmage.ancientwarfare.structure.town.TownTemplate;
import net.shadowmage.ancientwarfare.structure.town.TownTemplateManager;
import net.shadowmage.ancientwarfare.structure.town.WorldTownGenerator;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/*
 * The build of the region capitals (section 5 of the plan: triggers, area check, retries, at most 2 at once).
 * - Fresh land only. A planned square is built only while every chunk of it that exists was generated new in this server
 *   run after the plan (the plan's check 3 kept the square free of existing chunks when it was made):
 *   - a chunk of a planned square that loads as new is noted fresh and queues the build of that square;
 *   - a chunk of a planned square that loads from disk without being fresh (made while the feature was off, or
 *     before the plan) refuses the square;
 *   - at server start (and on the first use of the plan step) a planned square with a full chunk, in memory or saved
 *     (the chunk's own status read from its region file), refuses the square;
 *   - at the start every full chunk of the square in memory must be fresh.
 *   The fresh chunks are saved with the plans (CapitalRegionsData), so a stop or restart with builds still queued
 *   costs nothing: the next start queues those builds again.
 *   A refused square (land no longer fresh, or the area check) counts as one of capital_region_build_tries: its
 *   reservation is dropped and the next candidate of the faction is planned (CapitalRegions.buildRefused).
 * - A block a player places or breaks, or a bucket a player uses that changes a block, inside the planner's square of a
 *   PLANNED entry that has not started (not the 8-block band of the reservation around it, which may hold land that
 *   existed before the plan) makes that land not fresh: the square is refused and the next candidate is planned, and
 *   this uses no try (capital_region_build_tries counts the area check and land found generated). The land stays as
 *   the player left it. Ignored (ordinary play near a waiting capital): a block that breaks at once (destroy speed 0)
 *   or is replaceable (BlockState.canBeReplaced, the block property, e.g. grass, flowers, snow layers, torches), placed
 *   or broken, and a bucket use after which neither block it aimed at changed. Not covered: explosions, pistons and
 *   fluids flowing in from outside, and changes by other entities.
 * - While the step does not apply (key off) the saved fresh chunks are kept, and new chunks of planned squares are
 *   still added to them (no build is queued). A player's change in a waiting square is still looked at while the key is
 *   off (same rules as above): it refuses the square at once, with no try, and the next candidate is planned when the
 *   key is on again. So switching the key off and on costs a waiting square nothing, also when its land generated
 *   meanwhile. None of this creates the capitals file or fixes the region size: it reads only a saved size.
 * - A player's presence never costs a try: while a player stands inside the town area (the commandArea chunks, x and z, any
 *   height) the build waits, and it starts as soon as nobody is inside. Among the waiting builds, the one nearest to
 *   any player of the level takes the next free slot (in queue order when no player is there).
 * - The build goes through the /awtown generate path at the faction's walled template and its minSize: the centre chunk
 *   is loaded with one ticket of its own if needed, TownPlacementValidator.commandArea checks the ground and the
 *   25-block margin from structures (a refusal there is a refused try too), then WorldTownGenerator.generateCommanded
 *   builds it: the town's chunks with the town's own tickets, budgeted placement, the capital hall (CapitalHallPlacer).
 *   The reservation is not checked there, so the capital's own square never refuses it.
 * - A started capital's entry is BUILT and its reservation stays as its record, so the capital gap and the faction
 *   gap keep holding.
 * - At most MAX_BUILDS capitals build at once (from the start until the town's last generation step); others wait in
 *   order with their reservations.
 * - Nothing runs while the step does not apply (key off, towns off, not the overworld).
 */
public final class CapitalBuilds {
	public static final CapitalBuilds INSTANCE = new CapitalBuilds();
	public static final int MAX_BUILDS = 2;
	/* a build slot is given back after this long even when the town never reports its last step */
	public static final int SLOT_TIMEOUT_TICKS = 24000;
	private static final TicketType<ChunkPos> CENTRE_TICKET = TicketType.create("ancientwarfare_capital", Comparator.comparingLong(ChunkPos::toLong));

	private final Map<String, Pending> queue = new LinkedHashMap<>();
	private final Map<String, Building> building = new LinkedHashMap<>();
	//background_attempt_chunks: the ground heights just outside the town area, before a build starts
	private final TownEstimatePrefetch borderHeights = new TownEstimatePrefetch();
	private long ticks;
	//diagnostics
	public int buildsStarted;
	/* ground heights computed on the server thread while a build started */
	public int heightsAtStart;
	public int buildsFinished;
	public final List<String> refusals = new ArrayList<>();

	private static final class Pending {
		final ServerLevel level;
		final int sx;
		final int sz;
		final CapitalPlanner.Entry entry;
		final long queuedTick;
		ChunkPos ticket;
		String refusal;
		boolean refusalCounts;
		boolean delayLogged;

		Pending(ServerLevel level, int sx, int sz, CapitalPlanner.Entry entry, long queuedTick) {
			this.level = level;
			this.sx = sx;
			this.sz = sz;
			this.entry = entry;
			this.queuedTick = queuedTick;
		}
	}

	private record Building(CapitalPlanner.Entry entry, int sx, int sz, long startTick, long startNanos) {}

	/* a bucket used at two blocks: whether either changed is looked at in the next tick */
	private record BucketUse(ServerLevel level, BlockPos hit, net.minecraft.world.level.block.state.BlockState hitState, BlockPos front,
			net.minecraft.world.level.block.state.BlockState frontState) {}

	private final List<BucketUse> buckets = new ArrayList<>();

	private CapitalBuilds() {}

	private static String key(int sx, int sz, String faction) {
		return sx + " " + sz + " " + faction;
	}

	private static long chunkKey(int cx, int cz) {
		return ChunkPos.asLong(cx, cz);
	}

	public boolean isIdle() {
		return queue.isEmpty() && building.isEmpty() && buckets.isEmpty();
	}

	/* the refusal waiting for the next tick of a queued build, or null (tests) */
	public String pendingRefusal(int sx, int sz, String faction) {
		Pending p = queue.get(key(sx, sz, faction));
		return p == null ? null : p.refusal;
	}

	public int buildingCount() {
		return building.size();
	}

	public boolean isQueued(int sx, int sz, String faction) {
		return queue.containsKey(key(sx, sz, faction));
	}

	public boolean isBuilding(int sx, int sz, String faction) {
		return building.containsKey(key(sx, sz, faction));
	}

	/* server stop */
	public void reset() {
		queue.clear();
		building.clear();
		buckets.clear();
		refusals.clear();
		borderHeights.shutdown();
	}

	/* the planned entry whose square holds the chunk, or null */
	private static CapitalPlanner.Entry plannedSquareOf(CapitalPlanner.Plan plan, int cx, int cz) {
		for (CapitalPlanner.Entry e : plan.entries()) {
			if (e.state() == CapitalPlanner.State.PLANNED) {
				int[] sq = CapitalWorld.squareChunks(e.faction(), e.x(), e.z());
				if (cx >= sq[0] && cx <= sq[2] && cz >= sq[1] && cz <= sq[3]) {
					return e;
				}
			}
		}
		return null;
	}

	/*
	 * ChunkEvent.Load (new or from disk): notes fresh chunks of planned squares and queues their build; a chunk of a
	 * planned square from disk that is not fresh refuses the square. Only reads the maps (the chunk may not be full yet).
	 * While the key is off new chunks are still noted fresh (nothing is queued or refused then).
	 */
	public void chunkLoaded(Level world, int cx, int cz, boolean isNew) {
		if (!watched(world)) {
			return;
		}
		ServerLevel level = (ServerLevel) world;
		CapitalRegionsData data = CapitalRegionsData.get(level);
		int regionChunks = data.savedRegionChunks(); //read only: no saved size means no plan
		if (regionChunks <= 0) {
			return;
		}
		boolean on = CapitalRegions.applies(world);
		int sx = CapitalPlanner.superRegionOf(cx, regionChunks);
		int sz = CapitalPlanner.superRegionOf(cz, regionChunks);
		CapitalPlanner.Plan plan = data.plan(sx, sz);
		if (plan == null) {
			return;
		}
		CapitalPlanner.Entry e = plannedSquareOf(plan, cx, cz);
		if (e == null || building.containsKey(key(sx, sz, e.faction().name()))) {
			return;
		}
		long k = chunkKey(cx, cz);
		if (isNew) {
			data.addFresh(k); //also while the key is off: player changes are watched then too, so the land stays trusted
			if (on) {
				queue(level, sx, sz, e);
			}
		} else if (on && !data.isFresh(k)) {
			Pending p = queue(level, sx, sz, e);
			if (p.refusal == null) {
				p.refusal = "a chunk of the square generated before was loaded (" + cx + " " + cz + ")";
				p.refusalCounts = true;
			}
		}
	}

	/*
	 * a block that ordinary play changes without changing the land: it breaks at once (destroy speed 0) or is replaceable
	 * (the block property canBeReplaced). A player's change of such a block never refuses a square.
	 */
	public static boolean ignoredBlock(net.minecraft.world.level.BlockGetter level, BlockPos pos, net.minecraft.world.level.block.state.BlockState state) {
		return state.isAir() || state.canBeReplaced() || state.getDestroySpeed(level, pos) == 0;
	}

	/* the PLANNED entry not started whose planner square (not the reservation band) holds pos, or null */
	private CapitalPlanner.Entry waitingSquareAt(ServerLevel level, BlockPos pos, int[] superRegion) {
		CapitalRegionsData data = CapitalRegionsData.get(level);
		int regionChunks = data.savedRegionChunks(); //read only: a world without plans gets no file and no region size here
		if (regionChunks <= 0) {
			return null;
		}
		int sx = CapitalPlanner.superRegionOf(pos.getX() >> 4, regionChunks);
		int sz = CapitalPlanner.superRegionOf(pos.getZ() >> 4, regionChunks);
		CapitalPlanner.Plan plan = data.plan(sx, sz);
		if (plan == null) {
			return null;
		}
		for (CapitalPlanner.Entry e : plan.entries()) {
			if (e.state() != CapitalPlanner.State.PLANNED || building.containsKey(key(sx, sz, e.faction().name()))) {
				continue;
			}
			if (pos.getX() >= e.minX() && pos.getX() <= e.maxX() && pos.getZ() >= e.minZ() && pos.getZ() <= e.maxZ()) {
				superRegion[0] = sx;
				superRegion[1] = sz;
				return e;
			}
		}
		return null;
	}

	/*
	 * a player changed the land at pos (a block placed or broken that is not ignoredBlock, or a bucket that changed a
	 * block): inside the planner square of a PLANNED entry that has not started, that land is not fresh any more and the
	 * square is refused at the next tick, with no try used. Returns at once when the step does not apply or the
	 * super-region has no plan.
	 */
	public void playerChanged(Level world, BlockPos pos, String what) {
		if (!watched(world)) {
			return;
		}
		ServerLevel level = (ServerLevel) world;
		int[] sr = new int[2];
		CapitalPlanner.Entry e = waitingSquareAt(level, pos, sr);
		if (e == null) {
			return;
		}
		if (!CapitalRegions.applies(world)) {
			//key off: nothing ticks, the square is refused now (no try), its next candidate is planned when the key is on
			Pending queued = queue.get(key(sr[0], sr[1], e.faction().name()));
			if (queued != null) {
				drop(queued);
			}
			refuse(level, sr[0], sr[1], e, "a player changed the land of the square while capital regions were off (" + what + " at " + pos.getX() + " " + pos.getY() + " " + pos.getZ() + ")", false);
			return;
		}
		Pending p = queue(level, sr[0], sr[1], e);
		if (p.refusal == null) {
			p.refusal = "a player changed the land of the square (" + what + " at " + pos.getX() + " " + pos.getY() + " " + pos.getZ() + ")";
			p.refusalCounts = false;
		}
	}

	/*
	 * a player is about to use a bucket aimed at hit (front = the block before the hit face): inside a waiting square the
	 * two blocks are noted, and the next tick refuses the square only if either changed
	 */
	public void bucketAimed(Level world, BlockPos hit, BlockPos front) {
		if (!watched(world)) {
			return;
		}
		ServerLevel level = (ServerLevel) world;
		int[] sr = new int[2];
		if (waitingSquareAt(level, hit, sr) == null && waitingSquareAt(level, front, sr) == null) {
			return;
		}
		buckets.add(new BucketUse(level, hit.immutable(), level.getBlockState(hit), front.immutable(), level.getBlockState(front)));
	}

	/* player changes are looked at in the overworld whether the key is on or off (a saved plan may wait there) */
	private static boolean watched(Level world) {
		return world instanceof ServerLevel && world.dimension() == Level.OVERWORLD;
	}

	private void checkBuckets() {
		if (buckets.isEmpty()) {
			return;
		}
		List<BucketUse> uses = new ArrayList<>(buckets);
		buckets.clear();
		for (BucketUse u : uses) {
			if (u.level().getChunkSource().getChunkNow(u.hit().getX() >> 4, u.hit().getZ() >> 4) != null && u.level().getBlockState(u.hit()) != u.hitState()) {
				playerChanged(u.level(), u.hit(), "bucket used");
			} else if (u.level().getChunkSource().getChunkNow(u.front().getX() >> 4, u.front().getZ() >> 4) != null && u.level().getBlockState(u.front()) != u.frontState()) {
				playerChanged(u.level(), u.front(), "bucket used");
			}
		}
	}

	private Pending queue(ServerLevel level, int sx, int sz, CapitalPlanner.Entry e) {
		return queue.computeIfAbsent(key(sx, sz, e.faction().name()), k -> new Pending(level, sx, sz, e, ticks));
	}

	/*
	 * server start or first use: every planned square of the level with a full chunk that is not fresh (in memory, or
	 * saved with status full) is refused. Returns the number refused.
	 */
	public int checkPlans(ServerLevel level) {
		if (!CapitalRegions.applies(level)) {
			return 0;
		}
		CapitalRegionsData data = CapitalRegionsData.get(level);
		int refused = 0;
		Map<Long, int[]> headers = new HashMap<>();
		for (CapitalPlanner.Plan plan : List.copyOf(data.plans().values())) {
			for (CapitalPlanner.Entry e : plan.entries()) {
				if (e.state() != CapitalPlanner.State.PLANNED || building.containsKey(key(plan.sx(), plan.sz(), e.faction().name()))) {
					continue;
				}
				StructureBB town = townInSquare(level, e);
				if (town != null) {
					Pending queued = queue.get(key(plan.sx(), plan.sz(), e.faction().name()));
					if (queued != null) {
						drop(queued);
					}
					refuse(level, plan.sx(), plan.sz(), e, "a town came to stand in the square while the feature was off (" + town.getCenterX() + " " + town.getCenterZ() + ")", false);
					refused++;
					continue;
				}
				ChunkPos old = oldFullChunk(level, e, headers);
				if (old != null) {
					Pending queued = queue.get(key(plan.sx(), plan.sz(), e.faction().name()));
					if (queued != null) {
						drop(queued);
					}
					refuse(level, plan.sx(), plan.sz(), e, "a chunk of the square was generated without the capital (" + old.x + " " + old.z + ")");
					refused++;
				}
			}
		}
		return refused;
	}

	/*
	 * a town of TownMap whose box meets the planner square, or null. With the key on the plan keeps squares 400 blocks or
	 * more from towns and their queued entries, so such a town was placed while the key was off (reservations unseen).
	 */
	private static StructureBB townInSquare(ServerLevel level, CapitalPlanner.Entry e) {
		for (StructureBB bb : net.shadowmage.ancientwarfare.core.gamedata.AWGameData.INSTANCE.getPerWorldData(level, net.shadowmage.ancientwarfare.structure.gamedata.TownMap.class).getTownBoxes()) {
			if (bb.max.getX() >= e.minX() && bb.min.getX() <= e.maxX() && bb.max.getZ() >= e.minZ() && bb.min.getZ() <= e.maxZ()) {
				return bb;
			}
		}
		return null;
	}

	/* server start: a planned square with fresh chunks saved (its build was queued at the stop) is queued again */
	public int queueFresh(ServerLevel level) {
		if (!CapitalRegions.applies(level)) {
			return 0;
		}
		CapitalRegionsData data = CapitalRegionsData.get(level);
		int queued = 0;
		for (CapitalPlanner.Plan plan : List.copyOf(data.plans().values())) {
			for (CapitalPlanner.Entry e : plan.entries()) {
				if (e.state() != CapitalPlanner.State.PLANNED || queue.containsKey(key(plan.sx(), plan.sz(), e.faction().name()))) {
					continue;
				}
				int[] sq = CapitalWorld.squareChunks(e.faction(), e.x(), e.z());
				search:
				for (int cx = sq[0]; cx <= sq[2]; cx++) {
					for (int cz = sq[1]; cz <= sq[3]; cz++) {
						if (data.isFresh(chunkKey(cx, cz))) {
							queue(level, plan.sx(), plan.sz(), e);
							queued++;
							break search;
						}
					}
				}
			}
		}
		return queued;
	}

	/* a full chunk of the square that is not fresh: in memory, or saved with status full; null when none */
	private ChunkPos oldFullChunk(ServerLevel level, CapitalPlanner.Entry e, Map<Long, int[]> headers) {
		int[] sq = CapitalWorld.squareChunks(e.faction(), e.x(), e.z());
		CapitalRegionsData data = CapitalRegionsData.get(level);
		for (int cx = sq[0]; cx <= sq[2]; cx++) {
			for (int cz = sq[1]; cz <= sq[3]; cz++) {
				if (!data.isFresh(chunkKey(cx, cz)) && level.getChunkSource().getChunkNow(cx, cz) != null) {
					return new ChunkPos(cx, cz);
				}
			}
		}
		for (long saved : CapitalWorld.savedChunks(CapitalWorld.regionFolder(level), sq[0], sq[1], sq[2], sq[3], headers)) {
			if (data.isFresh(saved)) {
				continue;
			}
			ChunkPos pos = new ChunkPos(saved);
			if (savedFull(level, pos)) {
				return pos;
			}
		}
		return null;
	}

	/* the saved chunk's own status is full (an unreadable chunk counts as full: the square is not built over it) */
	private static boolean savedFull(ServerLevel level, ChunkPos pos) {
		try {
			Optional<CompoundTag> tag = level.getChunkSource().chunkMap.read(pos).join();
			return tag.map(t -> t.getString("Status").endsWith("full")).orElse(false);
		}
		catch (RuntimeException ex) {
			return true;
		}
	}

	/* one server tick (world generation tick): player check, refusals, and the start of waiting builds */
	public void tick() {
		ticks++;
		checkBuckets();
		if (!building.isEmpty()) {
			building.entrySet().removeIf(b -> {
				if (ticks - b.getValue().startTick() > SLOT_TIMEOUT_TICKS) {
					AncientWarfareStructure.LOG.warn("Capital regions: the {} capital at {} {} did not report its last step after {} ticks, its build slot is given back", b.getValue().entry().faction().name(),
							b.getValue().entry().x(), b.getValue().entry().z(), SLOT_TIMEOUT_TICKS);
					return true;
				}
				return false;
			});
		}
		if (queue.isEmpty()) {
			return;
		}
		List<Pending> order = new ArrayList<>(queue.values());
		order.sort(Comparator.comparingDouble(CapitalBuilds::nearestPlayerSq)); //stable: queue order among equals
		for (Pending p : order) {
			if (!CapitalRegions.applies(p.level)) {
				continue; //nothing runs while the step does not apply; the build waits
			}
			CapitalPlanner.Plan plan = CapitalRegionsData.get(p.level).plan(p.sx, p.sz);
			CapitalPlanner.Entry now = plan == null ? null : plan.of(p.entry.faction().name());
			if (now == null || !now.equals(p.entry)) {
				drop(p); //the entry changed (built, refused or re-planned)
				continue;
			}
			if (p.refusal != null) {
				drop(p);
				refuse(p.level, p.sx, p.sz, p.entry, p.refusal, p.refusalCounts);
				continue;
			}
			if (building.size() >= MAX_BUILDS) {
				continue;
			}
			String inside = playerInArea(p);
			if (inside != null) {
				if (!p.delayLogged) {
					p.delayLogged = true;
					AncientWarfareStructure.LOG.info("Capital regions: the {} capital at {} {} waits while {}", p.entry.faction().name(), p.entry.x(), p.entry.z(), inside);
				}
				continue; //presence only delays the build
			}
			int ccx = Math.floorDiv(p.entry.x(), 16);
			int ccz = Math.floorDiv(p.entry.z(), 16);
			if (p.level.getChunkSource().getChunkNow(ccx, ccz) == null) {
				if (p.ticket == null) {
					p.ticket = new ChunkPos(ccx, ccz);
					p.level.getChunkSource().addRegionTicket(CENTRE_TICKET, p.ticket, 0, p.ticket);
				}
				continue;
			}
			if (net.shadowmage.ancientwarfare.structure.config.AWStructureStatics.backgroundAttemptChunks) {
				int[] a = townArea(p.entry);
				if (!borderHeights.borderReady(p.level, a[0] >> 4, a[1] >> 4, (a[2] >> 4) - 1, (a[3] >> 4) - 1)) {
					continue; //commandArea reads these heights, up to 0.6 s of work on the server thread in a large mod pack
				}
			}
			int before = TownPlacementValidator.estimatesComputed;
			start(p);
			heightsAtStart += TownPlacementValidator.estimatesComputed - before;
		}
	}

	/*
	 * the town area the build would take (TownPlacementValidator.commandArea at the faction's minSize: chunk aligned
	 * around the centre's chunk), in blocks: minX, minZ, maxX (exclusive), maxZ (exclusive)
	 */
	public static int[] townArea(CapitalPlanner.Entry e) {
		int size = e.faction().minSizeChunks();
		int minCx = (e.x() >> 4) - size / 2;
		int minCz = (e.z() >> 4) - size / 2;
		return new int[] {minCx * 16, minCz * 16, (minCx + size) * 16, (minCz + size) * 16};
	}

	/* a player inside the town area (x and z): the line for the log, else null */
	private static String playerInArea(Pending p) {
		int[] a = townArea(p.entry);
		for (ServerPlayer player : p.level.players()) {
			double x = player.getX();
			double z = player.getZ();
			if (x >= a[0] && x < a[2] && z >= a[1] && z < a[3]) {
				return "a player is in its town area (" + player.getGameProfile().getName() + " at " + (int) x + " " + (int) z + ")";
			}
		}
		return null;
	}

	/* the squared distance from the build's centre to the nearest player of its level (MAX_VALUE when none) */
	private static double nearestPlayerSq(Pending p) {
		double best = Double.MAX_VALUE;
		for (ServerPlayer player : p.level.players()) {
			double dx = player.getX() - p.entry.x();
			double dz = player.getZ() - p.entry.z();
			best = Math.min(best, dx * dx + dz * dz);
		}
		return best;
	}

	private void drop(Pending p) {
		queue.remove(key(p.sx, p.sz, p.entry.faction().name()));
		if (p.ticket != null) {
			p.level.getChunkSource().removeRegionTicket(CENTRE_TICKET, p.ticket, 0, p.ticket);
			p.ticket = null;
		}
	}

	private static void forget(ServerLevel level, CapitalPlanner.Entry e) {
		CapitalRegionsData data = CapitalRegionsData.get(level);
		int[] sq = CapitalWorld.squareChunks(e.faction(), e.x(), e.z());
		for (int cx = sq[0]; cx <= sq[2]; cx++) {
			for (int cz = sq[1]; cz <= sq[3]; cz++) {
				data.removeFresh(chunkKey(cx, cz));
			}
		}
	}

	private void refuse(ServerLevel level, int sx, int sz, CapitalPlanner.Entry e, String reason) {
		refuse(level, sx, sz, e, reason, true);
	}

	/* counts: the refusal uses one of capital_region_build_tries (false: re-planned without a try) */
	private void refuse(ServerLevel level, int sx, int sz, CapitalPlanner.Entry e, String reason, boolean counts) {
		forget(level, e);
		refusals.add(e.faction().name() + " " + e.x() + " " + e.z() + ": " + reason);
		CapitalRegions.INSTANCE.buildRefused(level, sx, sz, e.faction().name(), reason, counts);
	}

	private void start(Pending p) {
		drop(p);
		CapitalPlanner.Entry e = p.entry;
		int[] sq = CapitalWorld.squareChunks(e.faction(), e.x(), e.z());
		CapitalRegionsData data = CapitalRegionsData.get(p.level);
		for (int cx = sq[0]; cx <= sq[2]; cx++) {
			for (int cz = sq[1]; cz <= sq[3]; cz++) {
				if (!data.isFresh(chunkKey(cx, cz)) && p.level.getChunkSource().getChunkNow(cx, cz) != null) {
					refuse(p.level, p.sx, p.sz, e, "a full chunk of the square is not fresh (" + cx + " " + cz + ")");
					return;
				}
			}
		}
		Optional<TownTemplate> found = TownTemplateManager.INSTANCE.getTemplate(e.faction().town());
		if (found.isEmpty()) {
			refuse(p.level, p.sx, p.sz, e, "the walled template " + e.faction().town() + " is not loaded");
			return;
		}
		TownTemplate template = found.get();
		TownPlacementValidator.CommandArea result = TownPlacementValidator.commandArea(p.level, e.x(), e.z(), template.getMinSize());
		if (result.area() == null) {
			refuse(p.level, p.sx, p.sz, e, "the area check refused it (" + result.refusal() + ")");
			return;
		}
		String k = key(p.sx, p.sz, e.faction().name());
		building.put(k, new Building(e, p.sx, p.sz, ticks, System.nanoTime()));
		forget(p.level, e);
		CapitalPlanner.Entry built = new CapitalPlanner.Entry(e.faction(), CapitalPlanner.State.BUILT, e.x(), e.z(), e.tier(), e.region(), e.candidate());
		CapitalRegionsData.get(p.level).setEntry(p.sx, p.sz, built);
		buildsStarted++;
		int margin = StructurePlacementQueue.isBudgeted() ? 2 : 1;
		int side = template.getMinSize() + 2 * margin;
		AncientWarfareStructure.LOG.info("Capital regions: building the {} capital ({}) at {} {} in super-region {} {}, waited {} ticks, {} builds running, town chunk tickets {}", e.faction().name(),
				template.getTownTypeName(), e.x(), e.z(), p.sx, p.sz, ticks - p.queuedTick, building.size(), side * side);
		ServerLevel level = p.level;
		WorldTownGenerator.INSTANCE.generateCommanded(level, result.area(), template, gen -> {
			Building b = building.remove(k);
			buildsFinished++;
			BlockPos hall = StructureMap.get(level).getStructureAt(level, gen.townCentre()).filter(s -> s.getName().equals(template.getTownTypeName())).map(StructureEntry::getCapitalHallPos)
					.orElse(null);
			AncientWarfareStructure.LOG.info("Capital regions: the {} capital at {} {} is built in {} ticks, {} s, capital hall {}", e.faction().name(), e.x(), e.z(), b == null ? -1 : ticks - b.startTick(),
					b == null ? -1 : (System.nanoTime() - b.startNanos()) / 1000000000L, hall == null ? "none" : hall.getX() + " " + hall.getY() + " " + hall.getZ());
		});
	}
}
