package net.shadowmage.ancientwarfare.automation.tile.worksite;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.shadowmage.ancientwarfare.AncientWarfare;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BooleanSupplier;

/*
 * (GitHub issue 4 on 1.0.0): a worksite calls into other mods' code when it scans, fertilizes, harvests, picks,
 * plants, digs, shears, breeds, culls and fishes. An exception thrown by that code used to escape the block entity tick
 * and take the server down. Every such call goes through run / runEntity / runOther: the exception is caught, that block
 * position (or entity type, or action) is skipped for SKIP_TICKS, and the problem is logged once per block or entity
 * type for the whole game session, worded for a bug report.
 * while something is skipped the worksite's Status line says so at low
 * priority (notice(), shown through TileWorksiteBase.getStatusForDisplay and the worksite screen).
 * Only RuntimeExceptions are caught; Errors (out of memory, stack overflow) still end the tick as before.
 * Not saved: after a reload the block is tried again (and skipped again if it still throws).
 */
public final class ForeignBlockGuard {
	/* the longest skip (5 min); the first is FIRST_SKIP_TICKS (1 min), doubling while the same thing keeps failing */
	public static final int SKIP_TICKS = 20 * 60 * 5;
	public static final int FIRST_SKIP_TICKS = 20 * 60;

	/* the skip after this many failures in a row of one thing: 1200, 2400, 4800, then 6000 */
	public static int skipTicks(int strikes) {
		return (int) Math.min(SKIP_TICKS, (long) FIRST_SKIP_TICKS << Math.min(strikes, 3));
	}
	private static final Set<String> LOGGED = ConcurrentHashMap.newKeySet();

	public enum Kind {BLOCK, ENTITY, OTHER}

	/* what the Status line shows: how many things are skipped, and the first one (a registry id, or a loot table id) */
	public record Notice(int count, Kind kind, String id) {}

	private final TileWorksiteBase worksite;
	private final Map<BlockPos, Long> skipUntil = new HashMap<>();
	private final Map<BlockPos, String> skippedBlockIds = new HashMap<>();
	/* the block that threw, as it was: a different block there ends the skip and its strikes */
	private final Map<BlockPos, net.minecraft.world.level.block.state.BlockState> skippedStates = new HashMap<>();
	/* failures in a row of one position, entity type or action (they make the next skip longer); forgotten with the block */
	private final Map<Object, Integer> strikes = new HashMap<>();
	/* entity types and other actions that threw, for the notice only (the entity itself is not remembered) */
	private final Map<String, Long> otherUntil = new LinkedHashMap<>();

	public ForeignBlockGuard(TileWorksiteBase worksite) {
		this.worksite = worksite;
	}

	public boolean isSkipped(Level level, BlockPos pos) {
		Long until = skipUntil.get(pos);
		if (until == null) {
			return false;
		}
		net.minecraft.world.level.block.state.BlockState was = skippedStates.get(pos);
		if (was != null && level.isLoaded(pos) && level.getBlockState(pos) != was) {
			//the faulty block is gone or replaced: work on it again at once, with a fresh count
			skipUntil.remove(pos);
			skippedBlockIds.remove(pos);
			skippedStates.remove(pos);
			strikes.remove(pos);
			return false;
		}
		if (level.getGameTime() >= until) {
			skipUntil.remove(pos);
			skippedBlockIds.remove(pos);
			return false;
		}
		return true;
	}

	/* ticks left of the skip of pos (0: not skipped) */
	public long skipLeft(Level level, BlockPos pos) {
		Long until = skipUntil.get(pos);
		return until == null ? 0 : Math.max(0, until - level.getGameTime());
	}

	private int nextSkip(Object key) {
		int n = strikes.getOrDefault(key, 0);
		strikes.put(key, n + 1);
		return skipTicks(n);
	}

	/* runs a call into block code for pos; false when the position is skipped or the call threw */
	public boolean run(Level level, BlockPos pos, String doing, BooleanSupplier call) {
		if (isSkipped(level, pos)) {
			return false;
		}
		try {
			return call.getAsBoolean();
		}
		catch (RuntimeException e) {
			failed(level, pos, doing, e);
			return false;
		}
	}

	/*
	 * runs a call into an entity's code (shearing, breeding, culling a possibly modded animal); an exception is caught
	 * and logged once per entity type; the entity is not remembered (the worksite's next scan finds it again, and
	 * the work lists already dropped it), only shown on the Status line for SKIP_TICKS
	 */
	public boolean runEntity(Entity entity, String doing, BooleanSupplier call) {
		try {
			return call.getAsBoolean();
		}
		catch (RuntimeException e) {
			String typeId;
			try {
				typeId = BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).toString();
			}
			catch (RuntimeException ignored) {
				typeId = "unknown:entity";
			}
			otherUntil.put("E" + typeId, entity.level().getGameTime() + nextSkip("E" + typeId));
			if (LOGGED.add("entity " + typeId)) {
				AncientWarfare.LOG.warn(reportLine("the entity " + typeId, modOf(typeId), entity.blockPosition(), doing, "it is left alone"), e);
			}
			return false;
		}
	}

	/* runs a call into loot or other shared code that has no block or entity of its own (fishing loot); id is a registry-style id */
	public boolean runOther(Level level, String id, String doing, BooleanSupplier call) {
		try {
			return call.getAsBoolean();
		}
		catch (RuntimeException e) {
			otherUntil.put("O" + id, level.getGameTime() + nextSkip("O" + id));
			if (LOGGED.add("other " + id)) {
				AncientWarfare.LOG.warn(reportLine(id, "a mod that adds to it (see the trace)", worksite.getBlockPos(), doing, "that attempt is skipped"), e);
			}
			return false;
		}
	}

	/* TileWorksiteBase.update's catch-all: logged once per worksite type */
	static void worksiteFailed(TileWorksiteBase worksite, RuntimeException e) {
		if (LOGGED.add("worksite " + worksite.getClass().getName() + " " + e.getClass().getName())) { //per exception class too
			AncientWarfare.LOG.error("[" + AncientWarfare.MOD_ID + "] " + worksiteName(worksite) + " at " + worksite.getBlockPos().toShortString()
					+ " failed in its work tick (" + e + "); it rests " + worksite.restTicks() + " ticks and tries again. The mod at fault is named in the trace below."
					+ " Reported once per worksite type; please report this line", e);
		}
	}

	/* blocks still skipped (expired ones are dropped) */
	public int skippedCount() {
		return skipUntil.size();
	}

	/* the Status line's notice, or null when nothing is skipped now */
	@Nullable
	public Notice notice(Level level) {
		long now = level.getGameTime();
		skipUntil.entrySet().removeIf(en -> {
			if (now >= en.getValue()) {
				skippedBlockIds.remove(en.getKey());
				return true;
			}
			return false;
		});
		otherUntil.entrySet().removeIf(en -> now >= en.getValue());
		if (!skippedBlockIds.isEmpty()) {
			return new Notice(skippedBlockIds.size(), Kind.BLOCK, skippedBlockIds.values().iterator().next());
		}
		if (!otherUntil.isEmpty()) {
			Iterator<String> it = otherUntil.keySet().iterator();
			String first = it.next();
			return new Notice(otherUntil.size(), first.charAt(0) == 'E' ? Kind.ENTITY : Kind.OTHER, first.substring(1));
		}
		return null;
	}

	private void failed(Level level, BlockPos pos, String doing, RuntimeException e) {
		BlockPos key = pos.immutable();
		int skip = nextSkip(key);
		skipUntil.put(key, level.getGameTime() + skip);
		skippedStates.put(key, level.getBlockState(key));
		String blockId;
		try {
			blockId = BuiltInRegistries.BLOCK.getKey(level.getBlockState(key).getBlock()).toString();
		}
		catch (RuntimeException ignored) {
			blockId = "unknown:block";
		}
		skippedBlockIds.put(key, blockId);
		if (LOGGED.add(blockId)) {
			AncientWarfare.LOG.warn(reportLine("the block " + blockId, modOf(blockId), key, doing, "that block is skipped for " + skip + " ticks (longer if it fails again, at once again if it is replaced)"), e);
		}
	}

	/* one line for a bug report: both mods, what threw, where, doing what; ends "please report this line" */
	private String reportLine(String what, String otherMod, BlockPos where, String doing, String consequence) {
		return "[" + AncientWarfare.MOD_ID + " + " + otherMod + "] " + worksiteName(worksite) + " at " + worksite.getBlockPos().toShortString()
				+ ": " + what + " at " + where.toShortString() + " threw an exception while " + doing + "; " + consequence
				+ ". The fault is in " + otherMod + " (stack trace below). Reported once per type; please report this line";
	}

	private static String modOf(String id) {
		ResourceLocation rl = ResourceLocation.tryParse(id);
		return rl == null ? "unknown mod" : rl.getNamespace();
	}

	private static String worksiteName(TileWorksiteBase worksite) {
		ResourceLocation id = BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(worksite.getType());
		return id == null ? worksite.getClass().getSimpleName() : id.toString();
	}
}
