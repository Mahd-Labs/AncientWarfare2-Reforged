package net.shadowmage.ancientwarfare.core.util;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/*
 * Counts of work done by the mod, for the cost GameTests: path searches, pathfinder node checks, entity scans, sight
 * checks, worksite block scans and sync sends, kept per NPC (entity id), per block position (worksites, warehouses,
 * synced tiles) and per chunk (sends to the players tracking a chunk). Tests run side by side, so every count belongs
 * to the thing that did the work, never to one shared total.
 * Nothing is counted until a GameTest switches it on (enabled); until then each hook is one boolean check. Nothing
 * outside the GameTests reads the counts, and they change nothing the mod does.
 */
public final class CostCounters {
	private CostCounters() {}

	public static volatile boolean enabled = false;

	public static final class Counts {
		public long pathSearches;
		public long failedPathSearches;
		public long pathNodes;
		public long entityScans;
		public long entitiesReturned;
		public long sightChecks;
		public long blockScans;
		public long syncSends;

		public Counts copy() {
			Counts c = new Counts();
			c.pathSearches = pathSearches;
			c.failedPathSearches = failedPathSearches;
			c.pathNodes = pathNodes;
			c.entityScans = entityScans;
			c.entitiesReturned = entitiesReturned;
			c.sightChecks = sightChecks;
			c.blockScans = blockScans;
			c.syncSends = syncSends;
			return c;
		}

		/* this minus an earlier copy */
		public Counts since(Counts start) {
			Counts c = new Counts();
			c.pathSearches = pathSearches - start.pathSearches;
			c.failedPathSearches = failedPathSearches - start.failedPathSearches;
			c.pathNodes = pathNodes - start.pathNodes;
			c.entityScans = entityScans - start.entityScans;
			c.entitiesReturned = entitiesReturned - start.entitiesReturned;
			c.sightChecks = sightChecks - start.sightChecks;
			c.blockScans = blockScans - start.blockScans;
			c.syncSends = syncSends - start.syncSends;
			return c;
		}

		public Counts add(Counts other) {
			pathSearches += other.pathSearches;
			failedPathSearches += other.failedPathSearches;
			pathNodes += other.pathNodes;
			entityScans += other.entityScans;
			entitiesReturned += other.entitiesReturned;
			sightChecks += other.sightChecks;
			blockScans += other.blockScans;
			syncSends += other.syncSends;
			return this;
		}
	}

	private static final Map<Integer, Counts> BY_ENTITY = new ConcurrentHashMap<>();
	private static final Map<Long, Counts> BY_POS = new ConcurrentHashMap<>();
	private static final Map<Long, Counts> BY_CHUNK = new ConcurrentHashMap<>();

	/* ---------------- read (GameTests) ---------------- */

	public static Counts ofEntity(Entity entity) {
		Counts c = BY_ENTITY.get(entity.getId());
		return c == null ? new Counts() : c.copy();
	}

	public static Counts ofPos(BlockPos pos) {
		Counts c = BY_POS.get(pos.asLong());
		return c == null ? new Counts() : c.copy();
	}

	public static Counts ofChunk(ChunkPos chunk) {
		Counts c = BY_CHUNK.get(chunk.toLong());
		return c == null ? new Counts() : c.copy();
	}

	/* ---------------- count (the mod's hooks) ---------------- */

	private static Counts entity(Entity entity) {
		return BY_ENTITY.computeIfAbsent(entity.getId(), id -> new Counts());
	}

	private static Counts pos(BlockPos pos) {
		return BY_POS.computeIfAbsent(pos.asLong(), p -> new Counts());
	}

	/* a path search started for this entity; reached = the path reaches its target */
	public static void pathSearch(Entity mob, boolean reached) {
		if (enabled && mob != null) {
			Counts c = entity(mob);
			c.pathSearches++;
			if (!reached) {
				c.failedPathSearches++;
			}
		}
	}

	/* one node the pathfinder looked at for this entity (a path type asked for one block) */
	public static void pathNode(Entity mob) {
		if (enabled && mob != null) {
			entity(mob).pathNodes++;
		}
	}

	/* an entity search (getEntitiesOfClass) by this entity, and how many came back */
	public static void entityScan(Entity scanner, int returned) {
		if (enabled && scanner != null) {
			Counts c = entity(scanner);
			c.entityScans++;
			c.entitiesReturned += returned;
		}
	}

	public static void sightCheck(Entity looker) {
		if (enabled && looker != null) {
			entity(looker).sightChecks++;
		}
	}

	/* block positions a worksite or warehouse at pos examined */
	public static void blockScan(BlockPos site, int blocks) {
		if (enabled && site != null) {
			pos(site).blockScans += blocks;
		}
	}

	/* a sync sent (or tried) for this entity, block position or chunk */
	public static void syncSend(Entity entity) {
		if (enabled && entity != null) {
			entity(entity).syncSends++;
		}
	}

	public static void syncSend(BlockPos pos) {
		if (enabled && pos != null) {
			pos(pos).syncSends++;
		}
	}

	public static void syncSendChunk(int chunkX, int chunkZ) {
		if (enabled) {
			BY_CHUNK.computeIfAbsent(ChunkPos.asLong(chunkX, chunkZ), c -> new Counts()).syncSends++;
		}
	}
}
