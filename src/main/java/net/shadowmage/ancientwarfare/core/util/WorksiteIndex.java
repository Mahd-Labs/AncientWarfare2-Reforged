package net.shadowmage.ancientwarfare.core.util;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.util.Collections;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/*
 * The positions of the work sites (IWorkSite block entities) that are loaded, per level, server
 * side. Filled by the work sites themselves (onLoad / setRemoved), so the workers' automatic search can cover a whole
 * town hall range without walking chunks: its cost is the number of loaded work sites in the level, not the area.
 */
public final class WorksiteIndex {
	private static final Map<Level, Set<BlockPos>> SITES = new WeakHashMap<>();

	private WorksiteIndex() {}

	public static synchronized void add(BlockEntity tile) {
		Level level = tile.getLevel();
		if (level != null && !level.isClientSide) {
			SITES.computeIfAbsent(level, l -> new HashSet<>()).add(tile.getBlockPos().immutable());
		}
	}

	public static synchronized void remove(BlockEntity tile) {
		Level level = tile.getLevel();
		if (level != null && !level.isClientSide) {
			Set<BlockPos> set = SITES.get(level);
			if (set != null) {
				set.remove(tile.getBlockPos());
			}
		}
	}

	/* a copy: the positions of the loaded work sites of this level */
	public static synchronized Set<BlockPos> get(Level level) {
		Set<BlockPos> set = SITES.get(level);
		return set == null ? Collections.emptySet() : new HashSet<>(set);
	}
}
