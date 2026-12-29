package net.shadowmage.ancientwarfare.structure.template.build.validation;

import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.shadowmage.ancientwarfare.automation.tile.worksite.treefarm.DefaultTreeScanner;
import net.shadowmage.ancientwarfare.automation.tile.worksite.treefarm.ITree;
import net.shadowmage.ancientwarfare.structure.AncientWarfareStructure;
import net.shadowmage.ancientwarfare.structure.template.build.ResumableSteps;
import net.shadowmage.ancientwarfare.structure.template.build.StructureBB;

import java.util.ArrayDeque;
import java.util.Deque;

/*
 * Clears the tree a log belongs to when a structure's site is prepared: every connected log and the leaves near them,
 * up to CLEAR_TREE_MAX_BORDER_DISTANCE outside the structure.
 * Improvement (not baseline, budgeted_placement): in a dense forest or jungle one log can stand for 1000 to 2000 blocks,
 * which used to be cleared as one unit, with up to 32 units between two looks at the clock. A budgeted build hands its
 * logs to an instance of this class, and its ResumableSteps work it off under the tick's deadline before the next unit
 * runs, so the site changes in the same order as with clearNow (the path without a budget).
 * A block that is no longer a log or a leaf when its turn comes (something changed it between two ticks) is left alone.
 */
public final class TreeClearing implements ResumableSteps.PendingWork {
	private static final DefaultTreeScanner SCANNER = new DefaultTreeScanner(st -> st.is(BlockTags.LOGS), sl -> sl.is(BlockTags.LEAVES), DefaultTreeScanner.ALL_AROUND, 6);
	/* scan steps (up to 26 neighbours each) or removed blocks between two looks at the clock */
	private static final int CHECK_EVERY = 16;
	private static final long LOG_NANOS = 50000000L;

	private final Level world;
	private final BlockPos min;
	private final BlockPos max;
	private final Deque<BlockPos> logs = new ArrayDeque<>();
	private DefaultTreeScanner.Scan scan;
	private final Deque<BlockPos> toRemove = new ArrayDeque<>();
	//diagnostics (debug log) of the tree in progress
	private BlockPos start;
	private int slices;
	private int blocks;
	private long nanos;

	public TreeClearing(Level world, StructureBB bb) {
		this.world = world;
		min = min(bb);
		max = max(bb);
	}

	private static BlockPos min(StructureBB bb) {
		return bb.min.offset(-StructureValidator.CLEAR_TREE_MAX_BORDER_DISTANCE, 0, -StructureValidator.CLEAR_TREE_MAX_BORDER_DISTANCE);
	}

	private static BlockPos max(StructureBB bb) {
		return bb.max.offset(StructureValidator.CLEAR_TREE_MAX_BORDER_DISTANCE, 0, StructureValidator.CLEAR_TREE_MAX_BORDER_DISTANCE);
	}

	/* the whole tree at once */
	public static void clearNow(Level world, BlockPos log, StructureBB bb) {
		ITree tree = SCANNER.scanTree(world, log, min(bb), max(bb));
		tree.getLeafPositions().forEach(p -> world.removeBlock(p, false));
		tree.getTrunkPositions().forEach(p -> world.removeBlock(p, false));
	}

	/* the tree of this log is cleared before the next unit of the build */
	public void add(BlockPos log) {
		logs.add(log.immutable());
	}

	@Override
	public boolean isEmpty() {
		return logs.isEmpty() && scan == null && toRemove.isEmpty();
	}

	@Override
	public boolean work(long deadlineNanos, boolean unlimited) {
		long sliceStart = System.nanoTime();
		slices++;
		int count = 0;
		while (!isEmpty()) {
			if (!unlimited && count > 0 && count % CHECK_EVERY == 0) {
				long now = System.nanoTime();
				if (now - deadlineNanos >= 0) {
					nanos += now - sliceStart;
					return false;
				}
			}
			count++;
			if (!toRemove.isEmpty()) {
				remove(toRemove.poll());
				if (toRemove.isEmpty()) {
					nanos += System.nanoTime() - sliceStart;
					sliceStart = System.nanoTime();
					treeDone();
				}
			} else if (scan != null) {
				if (!scan.step()) {
					ITree tree = scan.getTree();
					scan = null;
					toRemove.addAll(tree.getLeafPositions());
					toRemove.addAll(tree.getTrunkPositions());
					blocks = toRemove.size();
				}
			} else {
				start = logs.poll();
				scan = SCANNER.startScan(world, start, min, max);
			}
		}
		return true;
	}

	private void remove(BlockPos pos) {
		BlockState state = world.getBlockState(pos);
		if (state.is(BlockTags.LOGS) || state.is(BlockTags.LEAVES)) {
			world.removeBlock(pos, false);
		}
	}

	private void treeDone() {
		if (nanos > LOG_NANOS) {
			AncientWarfareStructure.LOG.debug("Cleared the tree at {}: {} blocks in {} ms over {} slices", start, blocks, nanos / 1000000, slices);
		}
		nanos = 0;
		slices = logs.isEmpty() ? 0 : 1; //the slice in progress belongs to the next tree too
	}
}
