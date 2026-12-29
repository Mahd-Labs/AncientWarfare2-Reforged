package net.shadowmage.ancientwarfare.structure.worldgen;

import java.lang.reflect.Field;
import java.util.AbstractQueue;
import java.util.Iterator;
import java.util.Queue;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerLevel;
import net.shadowmage.ancientwarfare.structure.AncientWarfareStructure;

/*
 * A world that closes while terrain is still being generated can hang for ever (Minecraft 1.21.1): a chunk that was about
 * to unload and is needed again by the generation is not ready for saving, so its unload task puts itself back in the
 * queue (ChunkMap.scheduleUnload), and at a server stop ChunkMap.processUnloads empties that queue without a time limit.
 * The generation the chunk waits for needs the same thread and never gets its turn. In the original way the attempts
 * that waited were completed at the stop, which gave the generation the seconds it needed. With background_attempt_chunks
 * they are saved instead, so at the stop the queue is wrapped: each task gets one try per pass, then the server goes on.
 */
public final class ClosingUnloadQueue extends AbstractQueue<Runnable> {
	private final Queue<Runnable> queue;
	private int left = -1;

	public ClosingUnloadQueue(Queue<Runnable> queue) {
		this.queue = queue;
	}

	/* null when every task that was in the queue at the start of the pass had its try; the next call starts a new pass */
	@Override
	public Runnable poll() {
		if (left < 0) {
			left = queue.size();
		}
		if (left-- == 0) {
			return null;
		}
		Runnable task = queue.poll();
		if (task == null) {
			left = -1;
		}
		return task;
	}

	@Override
	public boolean offer(Runnable task) {
		return queue.offer(task);
	}

	@Override
	public Runnable peek() {
		return queue.peek();
	}

	@Override
	public boolean isEmpty() {
		return queue.isEmpty();
	}

	@Override
	public int size() {
		return queue.size();
	}

	@Override
	public Iterator<Runnable> iterator() {
		return queue.iterator();
	}

	/* the queue field; throws when Minecraft or another mod changed it */
	public static Field field() throws ReflectiveOperationException {
		Field field = ChunkMap.class.getDeclaredField("unloadQueue");
		field.setAccessible(true);
		return field;
	}

	@SuppressWarnings("unchecked")
	static void install(MinecraftServer server) {
		try {
			Field field = field();
			for (ServerLevel level : server.getAllLevels()) {
				ChunkMap map = level.getChunkSource().chunkMap;
				Queue<Runnable> queue = (Queue<Runnable>) field.get(map);
				if (!(queue instanceof ClosingUnloadQueue)) {
					field.set(map, new ClosingUnloadQueue(queue));
				}
			}
		}
		catch (ReflectiveOperationException | RuntimeException ex) {
			AncientWarfareStructure.LOG.warn("World generation: the chunk unload queue could not be prepared for the server stop, the world closes the usual way", ex);
		}
	}
}
