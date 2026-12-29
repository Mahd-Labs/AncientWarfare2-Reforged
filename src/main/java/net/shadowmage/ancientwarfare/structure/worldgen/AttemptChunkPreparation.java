package net.shadowmage.ancientwarfare.structure.worldgen;

import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ChunkLevel;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.shadowmage.ancientwarfare.structure.AncientWarfareStructure;

import java.util.Comparator;
import java.util.HashSet;
import java.util.Set;

/*
 * Improvement (not baseline, background_attempt_chunks). Prepares the chunks of the structure attempt at the head of
 * WorldGenTickHandler's attempt queue before the attempt runs.
 *
 * The checks of the attempt are not changed. What changes is the state the chunks it reads are in: a chunk that does not
 * exist yet costs the whole terrain generation (noise, surface, features, light) on the server thread when the attempt
 * reads it. Here the chunks the attempt will read (found by
 * WorldStructureGenerator.planAttemptChunks) plus one chunk around them get a ticket of this mod at the ticket level of
 * the status INITIALIZE_LIGHT (level 34, below FULL) and, once the ticket is in effect, a generation request up to
 * that status (ChunkHolder.scheduleChunkGenerationTask; a ticket below FULL alone generates nothing): Minecraft's chunk
 * workers generate them up to and including their features in the background, and the attempt waits in the queue
 * until all of them are there. When it then runs, it reads them as they are (PreparedTerrain): neither the ticket nor the
 * attempt makes them FULL, so a refused site leaves no new full chunks behind (each would get world generation attempts
 * of its own) and the server thread does not wait for light and the last steps.
 *
 * Bounds: one attempt (the queue head) holds tickets at a time, for at most ATTEMPT_WAIT_TICKS ticks in which the queue
 * ran. Then its turn is over (isOutOfTime) and WorldGenTickHandler puts it at the back of the queue; what was generated
 * for it so far stays in the world, so its next turn continues there. It never runs without its chunks: that generated
 * up to 200 chunks in one tick (8 to 11 seconds).
 * Tickets are removed when the attempt has run, when its turn is over, when a different attempt becomes the head, at
 * server stop and when the level unloads; they also expire on their own after TICKET_LIFESPAN ticks (Minecraft removes
 * them) in case anything is missed. Nothing ever waits on a chunk future: readiness is polled once per tick.
 */
public final class AttemptChunkPreparation {
	public static final AttemptChunkPreparation INSTANCE = new AttemptChunkPreparation();
	/* how long one turn of an attempt lasts (ticks in which the queue ran) */
	public static final int ATTEMPT_WAIT_TICKS = 400;
	private static final int TICKET_LIFESPAN = 1200;
	private static final TicketType<ChunkPos> TICKET = TicketType.create("ancientwarfare_attempt", Comparator.comparingLong(ChunkPos::toLong), TICKET_LIFESPAN);
	//ticket level 34: generation up to INITIALIZE_LIGHT, the chunk is not made FULL
	private static final int TICKET_LEVEL = ChunkLevel.byStatus(ChunkStatus.INITIALIZE_LIGHT);

	private Object owner;
	private ServerLevel level;
	private long startTick;
	private int polls;
	private long ticketsSince;
	private boolean outOfTime;
	private final Set<Long> ticketed = new HashSet<>();
	//statistics for the log line at server stop
	private int attemptsWaited;
	private int turnsOver;
	private int refusedEarly;
	private Object lastRefusedEarly;
	private long longestWaitTicks;
	private int chunksRequested;

	/* public for the GameTests, which use an instance of their own; the world generator uses INSTANCE */
	public AttemptChunkPreparation() {
	}

	/*
	 * true when the attempt 'owner' (the queue ticket) may run now: its chunks are ready. Otherwise the missing chunks get
	 * tickets and false is returned; the caller keeps the attempt at the head of its queue and asks again next tick, or
	 * ends its turn when isOutOfTime.
	 */
	public boolean isReady(Object owner, ServerLevel level, int chunkX, int chunkZ, long tick) {
		if (owner != this.owner || level != this.level) {
			release();
			this.owner = owner;
			this.level = level;
			this.startTick = tick;
			this.ticketsSince = tick;
			this.polls = 0;
			this.outOfTime = false;
		}
		long waited = tick - startTick;
		if (tick - ticketsSince > TICKET_LIFESPAN - 200) {
			//the queue stood still for long (town attempts go first): the tickets are about to expire, they are asked for again
			removeTickets();
			ticketsSince = tick;
		}
		polls++;
		try {
			if (!prepare(WorldStructureGenerator.INSTANCE.getSelectionChunks(chunkX, chunkZ))
					|| !prepare(WorldStructureGenerator.INSTANCE.planAttemptChunks(chunkX, chunkZ, level, this))) {
				if (polls > ATTEMPT_WAIT_TICKS && !outOfTime) {
					outOfTime = true;
					turnsOver++;
					finish(waited);
					AncientWarfareStructure.LOG.debug("Structure attempt at chunk {} {} waited {} ticks (since tick {}) for its chunks, its turn is over; {} chunk tickets, not ready: {}", chunkX, chunkZ, waited, startTick, ticketed.size(), describeMissing());
				}
				return false;
			}
		}
		catch (RuntimeException ex) {
			//the plan could not be made: the attempt runs the original way at once
			AncientWarfareStructure.LOG.warn("Could not plan the chunks of the structure attempt at chunk {} {}, it runs without waiting", chunkX, chunkZ, ex);
		}
		return finish(waited);
	}

	private boolean finish(long waited) {
		if (waited > 0) {
			attemptsWaited++;
			longestWaitTicks = Math.max(longestWaitTicks, waited);
		}
		return true;
	}

	/* after isReady returned false: the attempt has used up its turn; the caller calls done and lets others go first */
	public boolean isOutOfTime() {
		return outOfTime;
	}

	/* the first few border columns refuse the site already, the attempt needs no other chunk (counted once per turn) */
	void refusedEarly() {
		if (owner != lastRefusedEarly) {
			lastRefusedEarly = owner;
			refusedEarly++;
		}
	}

	public int getRefusedEarly() {
		return refusedEarly;
	}

	/* true when every chunk of the set and the chunks around them are full or generated to at least INITIALIZE_LIGHT */
	static boolean areGenerated(ServerLevel level, Set<Long> chunks) {
		for (long pos : chunks) {
			for (int dx = -1; dx <= 1; dx++) {
				for (int dz = -1; dz <= 1; dz++) {
					if (!isGenerated(level, ChunkPos.asLong(ChunkPos.getX(pos) + dx, ChunkPos.getZ(pos) + dz))) {
						return false;
					}
				}
			}
		}
		return true;
	}

	/* the attempt has run or its turn is over: its tickets are released */
	public void done(Object owner) {
		if (owner == this.owner) {
			release();
		}
	}

	public void onLevelUnload(Level unloaded) {
		if (unloaded == level) {
			release();
		}
	}

	/* removes every ticket of this class (server stop, level unload, a new head, the attempt has run) */
	public void release() {
		removeTickets();
		owner = null;
		level = null;
		outOfTime = false;
		lastRefusedEarly = null;
	}

	private void removeTickets() {
		if (level != null) {
			for (long pos : ticketed) {
				ChunkPos chunkPos = new ChunkPos(pos);
				level.getChunkSource().chunkMap.getDistanceManager().removeTicket(TICKET, chunkPos, TICKET_LEVEL, chunkPos);
			}
		}
		ticketed.clear();
	}

	/* GameTests: the ticket type (to look for left-over tickets) */
	public static TicketType<ChunkPos> getTicketType() {
		return TICKET;
	}

	/* GameTests: the chunks that have a ticket of this instance */
	public java.util.List<Long> getTicketedChunks() {
		return new java.util.ArrayList<>(ticketed);
	}

	public int getTicketCount() {
		return ticketed.size();
	}

	public String getSummary() {
		return attemptsWaited + " structure attempts waited for chunks (longest " + longestWaitTicks + " ticks, " + turnsOver + " turns ended without all of them), " + refusedEarly + " refused early, " + chunksRequested + " chunk tickets";
	}

	/*
	 * true when every chunk of the set and the chunks around them are full or generated to at least INITIALIZE_LIGHT;
	 * adds tickets for the others
	 */
	private boolean prepare(Set<Long> chunks) {
		Set<Long> withMargin = new HashSet<>();
		for (long pos : chunks) {
			int x = ChunkPos.getX(pos);
			int z = ChunkPos.getZ(pos);
			for (int dx = -1; dx <= 1; dx++) {
				for (int dz = -1; dz <= 1; dz++) {
					withMargin.add(ChunkPos.asLong(x + dx, z + dz));
				}
			}
		}
		boolean ready = true;
		for (long pos : withMargin) {
			if (isGenerated(level, pos)) {
				continue;
			}
			ready = false;
			if (ticketed.add(pos)) {
				ChunkPos chunkPos = new ChunkPos(pos);
				level.getChunkSource().chunkMap.getDistanceManager().addTicket(TICKET, chunkPos, TICKET_LEVEL, chunkPos);
				chunksRequested++;
			} else {
				//a ticket below FULL only keeps a chunk loaded; generation up to INITIALIZE_LIGHT is requested here once the
				//ticket has taken effect (the returned future is not waited on, readiness is polled next tick)
				ChunkHolder holder = level.getChunkSource().chunkMap.getVisibleChunkIfPresent(pos);
				if (holder != null && holder.getTicketLevel() <= TICKET_LEVEL) {
					holder.scheduleChunkGenerationTask(ChunkStatus.INITIALIZE_LIGHT, level.getChunkSource().chunkMap);
				}
			}
		}
		return ready;
	}

	/* diagnostics: the first chunks with a ticket that are not ready, with their state */
	private String describeMissing() {
		StringBuilder text = new StringBuilder();
		int n = 0;
		for (long pos : ticketed) {
			if (isGenerated(level, pos)) {
				continue;
			}
			if (++n > 5) {
				text.append(" ...");
				break;
			}
			ChunkHolder holder = level.getChunkSource().chunkMap.getVisibleChunkIfPresent(pos);
			text.append(' ').append(new ChunkPos(pos)).append(holder == null ? " no holder" : " level " + holder.getTicketLevel() + " status " + holder.getLatestStatus());
		}
		return text.toString();
	}

	/* the chunk is full or generated to at least INITIALIZE_LIGHT (its own features are placed) */
	static boolean isGenerated(ServerLevel level, long pos) {
		if (level.getChunkSource().getChunkNow(ChunkPos.getX(pos), ChunkPos.getZ(pos)) != null) {
			return true;
		}
		ChunkHolder holder = level.getChunkSource().chunkMap.getVisibleChunkIfPresent(pos);
		if (holder == null) {
			return false;
		}
		ChunkStatus status = holder.getLatestStatus();
		return status != null && status.isOrAfter(ChunkStatus.INITIALIZE_LIGHT);
	}
}
