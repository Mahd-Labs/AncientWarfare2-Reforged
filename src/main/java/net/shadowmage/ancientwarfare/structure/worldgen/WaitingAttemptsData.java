package net.shadowmage.ancientwarfare.structure.worldgen;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.shadowmage.ancientwarfare.core.gamedata.AWGameData;
import net.shadowmage.ancientwarfare.core.gamedata.AWSavedData;

import java.util.LinkedHashSet;
import java.util.Set;

/*
 * Improvement (not baseline, background_attempt_chunks): the structure and town attempts of a dimension that still
 * waited when the server stopped (chunk positions as ChunkPos.toLong, in queue order). They are queued again at the
 * next start. Running them during the stop generated their chunks one attempt after the other on the server thread:
 * leaving a world took 10 to 20 seconds.
 */
public class WaitingAttemptsData extends AWSavedData {
	private final Set<Long> structures = new LinkedHashSet<>();
	private final Set<Long> towns = new LinkedHashSet<>();

	public WaitingAttemptsData(String name) {
		super(name);
	}

	public static WaitingAttemptsData get(ServerLevel level) {
		return AWGameData.INSTANCE.getPerWorldData(level, WaitingAttemptsData.class);
	}

	public void addStructure(long chunk) {
		structures.add(chunk);
		setDirty();
	}

	public void addTown(long chunk) {
		towns.add(chunk);
		setDirty();
	}

	/* the waiting structure attempts, removed from the file */
	public long[] takeStructures() {
		return take(structures);
	}

	/* the waiting town attempts, removed from the file */
	public long[] takeTowns() {
		return take(towns);
	}

	private long[] take(Set<Long> chunks) {
		long[] ret = toArray(chunks);
		if (ret.length > 0) {
			chunks.clear();
			setDirty();
		}
		return ret;
	}

	private static long[] toArray(Set<Long> chunks) {
		return chunks.stream().mapToLong(Long::longValue).toArray();
	}

	@Override
	public void readFromNBT(CompoundTag tag) {
		structures.clear();
		towns.clear();
		for (long chunk : tag.getLongArray("structures")) {
			structures.add(chunk);
		}
		for (long chunk : tag.getLongArray("towns")) {
			towns.add(chunk);
		}
	}

	@Override
	public CompoundTag writeToNBT(CompoundTag tag) {
		tag.putLongArray("structures", toArray(structures));
		tag.putLongArray("towns", toArray(towns));
		return tag;
	}
}
