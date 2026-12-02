package net.shadowmage.ancientwarfare.gametest;

import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestInfo;
import net.minecraft.gametest.framework.GameTestRunner;
import net.minecraft.gametest.framework.GameTestServer;
import net.minecraft.gametest.framework.GameTestTicker;
import net.minecraft.gametest.framework.StructureUtils;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.shadowmage.ancientwarfare.AncientWarfare;

import javax.annotation.Nullable;
import java.lang.management.ManagementFactory;
import java.lang.management.ThreadInfo;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/*
 * GameTest server only: a run never hangs on a test that does not start.
 * - Vanilla starts a placed test only once every chunk of its structure is entity-ticking (GameTestInfo.tick), and its
 *   timeout counts only after the start. A test whose chunks never get there waits forever while the server ticks.
 *   The guard fails such a test after -Daw.gametest.startStallMinutes (default 5, 0 = off) of wall time, naming it, with
 *   the state of each of its chunks and a dump of all threads in the log; the batch then goes on and the run ends red.
 * - A server thread that stops ticking for the same time (a real hang): a watcher thread logs a dump of all threads and
 *   ends the JVM with exit code 3, so the run fails instead of waiting for the wrapper's timeout.
 */
public final class GameTestStallGuard {
	private GameTestStallGuard() {}

	private static final Map<GameTestInfo, Long> FIRST_SEEN = new WeakHashMap<>();
	private static long lastCheck;
	private static volatile long lastTick;

	public static long limitMillis() {
		double minutes;
		try {
			minutes = Double.parseDouble(System.getProperty("aw.gametest.startStallMinutes", "5"));
		}
		catch (NumberFormatException e) {
			minutes = 5;
		}
		return (long) (minutes * 60000D);
	}

	static void init() {
		net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.tick.ServerTickEvent.Post event) -> {
			if (event.getServer() instanceof GameTestServer) {
				lastTick = System.currentTimeMillis();
				tick();
			}
		});
		net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.server.ServerStartedEvent event) -> {
			if (event.getServer() instanceof GameTestServer server && limitMillis() > 0) {
				startWatcher(server);
			}
		});
	}

	private static void tick() {
		long now = System.currentTimeMillis();
		if (now - lastCheck < 1000L) {
			return;
		}
		lastCheck = now;
		check(infos(), now, limitMillis(), runner());
	}

	/*
	 * Fails every test in infos that has been placed but not started for limit ms (wall time from the first check that
	 * saw it), and tells its listeners (the batch's tracker and the reporter), as a failure in the test itself would.
	 * Returns the names of the tests it failed.
	 */
	public static List<String> check(Collection<GameTestInfo> infos, long now, long limit, @Nullable GameTestRunner runner) {
		List<GameTestInfo> stalled = new ArrayList<>();
		for (GameTestInfo info : infos) {
			if (info.isDone() || info.hasStarted()) {
				FIRST_SEEN.remove(info);
				continue;
			}
			Long first = FIRST_SEEN.putIfAbsent(info, now);
			if (first != null && limit > 0 && now - first >= limit) {
				stalled.add(info);
			}
		}
		List<String> names = new ArrayList<>();
		if (stalled.isEmpty()) {
			return names;
		}
		AncientWarfare.LOG.error("GameTest stall guard: {} test(s) placed but not started after {} s; threads:\n{}", stalled.size(), limit / 1000, threadDump());
		for (GameTestInfo info : stalled) {
			String chunks = chunkReport(info);
			AncientWarfare.LOG.error("GameTest stall guard: {} did not start; its chunks: {}", info.getTestName(), chunks);
			FIRST_SEEN.remove(info);
			info.fail(new GameTestAssertException("did not start within " + limit / 1000 + " s: its chunks were never all entity-ticking (" + chunks + ")"));
			info.getListeners().toList().forEach(l -> l.testFailed(info, runner));
			names.add(info.getTestName());
		}
		return names;
	}

	/* per chunk of the test's structure: forced, entities loaded, entity-ticking, and the chunk map's own line */
	public static String chunkReport(GameTestInfo info) {
		net.minecraft.world.level.block.entity.StructureBlockEntity structure;
		try {
			structure = info.getStructureBlockEntity(); //throws when the test has none
		}
		catch (IllegalStateException e) {
			return "no structure block";
		}
		ServerLevel level = info.getLevel();
		StringBuilder sb = new StringBuilder();
		StructureUtils.getStructureBoundingBox(structure).intersectingChunks().forEach(c -> {
			if (sb.length() > 0) {
				sb.append("; ");
			}
			sb.append(c.x).append(',').append(c.z)
					.append(" forced=").append(level.getForcedChunks().contains(c.toLong()))
					.append(" entitiesLoaded=").append(level.areEntitiesLoaded(c.toLong()))
					.append(" entityTicking=").append(level.isPositionEntityTicking(c.getWorldPosition()))
					.append(" [").append(level.getChunkSource().getChunkDebugData(c)).append(']');
		});
		return sb.toString();
	}

	public static String threadDump() {
		StringBuilder sb = new StringBuilder();
		for (ThreadInfo t : ManagementFactory.getThreadMXBean().dumpAllThreads(true, true)) {
			sb.append('"').append(t.getThreadName()).append("\" ").append(t.getThreadState());
			if (t.getLockName() != null) {
				sb.append(" on ").append(t.getLockName());
			}
			if (t.getLockOwnerName() != null) {
				sb.append(" owned by \"").append(t.getLockOwnerName()).append('"');
			}
			sb.append('\n');
			for (StackTraceElement e : t.getStackTrace()) {
				sb.append("\tat ").append(e).append('\n');
			}
		}
		return sb.toString();
	}

	//one ERROR line per field when the reflection fails: without it the guard would silently watch nothing
	private static final java.util.Set<String> REFLECTION_FAILED = java.util.concurrent.ConcurrentHashMap.newKeySet();

	private static void reflectionFailed(String field, Exception e) {
		if (REFLECTION_FAILED.add(field)) {
			AncientWarfare.LOG.error("GameTest stall guard: cannot read GameTestTicker.{} ({}); the guard cannot see tests and does nothing", field, e.toString());
		}
	}

	/* the tests the vanilla ticker holds now (the current batch); empty, with one ERROR line, if the field cannot be read */
	@SuppressWarnings("unchecked")
	public static Collection<GameTestInfo> infos() {
		try {
			java.lang.reflect.Field f = GameTestTicker.class.getDeclaredField("testInfos");
			f.setAccessible(true);
			return (Collection<GameTestInfo>) f.get(GameTestTicker.SINGLETON);
		}
		catch (ReflectiveOperationException | RuntimeException e) {
			reflectionFailed("testInfos", e);
			return List.of();
		}
	}

	@Nullable
	private static GameTestRunner runner() {
		try {
			java.lang.reflect.Field f = GameTestTicker.class.getDeclaredField("runner");
			f.setAccessible(true);
			return (GameTestRunner) f.get(GameTestTicker.SINGLETON);
		}
		catch (ReflectiveOperationException | RuntimeException e) {
			reflectionFailed("runner", e);
			return null;
		}
	}

	/* the server thread stopped ticking for the limit: dump the threads and end the JVM so the run fails */
	private static void startWatcher(MinecraftServer server) {
		lastTick = System.currentTimeMillis();
		Thread watcher = new Thread(() -> {
			while (server.isRunning()) {
				try {
					Thread.sleep(10000L);
				}
				catch (InterruptedException e) {
					return;
				}
				long limit = limitMillis();
				if (limit > 0 && System.currentTimeMillis() - lastTick > limit) {
					AncientWarfare.LOG.error("GameTest stall guard: the server thread has not ticked for {} s; threads:\n{}", limit / 1000, threadDump());
					org.apache.logging.log4j.LogManager.shutdown();
					Runtime.getRuntime().halt(3);
				}
			}
		}, "AW GameTest stall watcher");
		watcher.setDaemon(true);
		watcher.start();
	}
}
