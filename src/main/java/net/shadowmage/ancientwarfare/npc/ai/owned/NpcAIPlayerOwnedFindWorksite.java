package net.shadowmage.ancientwarfare.npc.ai.owned;

import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.shadowmage.ancientwarfare.core.interfaces.IWorkSite;
import net.shadowmage.ancientwarfare.core.owner.Owner;
import net.shadowmage.ancientwarfare.core.util.WorldTools;
import net.shadowmage.ancientwarfare.npc.ai.NpcAI;
import net.shadowmage.ancientwarfare.npc.entity.NpcWorker;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Optional;

public class NpcAIPlayerOwnedFindWorksite extends NpcAI<NpcWorker> {

	private int lastExecuted = -1;//set to -1 default to trigger should execute lookup on first run
	private static final int CHECK_FREQUENCY = 200;//how often to recheck if orders and work target are both null
	private static final int RANGE = 40;
	/* the box around the worker (RANGE); GameTests shrink it to show the town hall range at work in a small test area */
	public static int workerSearchRange = RANGE;

	public NpcAIPlayerOwnedFindWorksite(NpcWorker npc) {
		super(npc);
	}

	@Override
	public boolean canUse() {
		if (!super.canUse()) {
			return false;
		}
		return (lastExecuted == -1 || npc.tickCount - lastExecuted > CHECK_FREQUENCY) && npc.ordersStack.isEmpty() && npc.autoWorkTarget == null;
	}

	@Override
	public void start() {
		lastExecuted = npc.tickCount;
		if (npc.autoWorkTarget != null)//validate existing position
		{
			BlockPos pos = npc.autoWorkTarget;
			Optional<IWorkSite> te = WorldTools.getTile(npc.level(), pos, IWorkSite.class);
			if (te.isPresent()) {
				IWorkSite site = te.get();
				if (!npc.canWorkAt(site.getWorkType()) || npc.hasCommandPermissions(site.getOwner()) || !site.hasWork()) {
					npc.autoWorkTarget = null;
				}
			} else {
				npc.autoWorkTarget = null;
			}
		}
		if (npc.autoWorkTarget == null && !useAssignedWorksite()) {
			findWorkTarget();
		}
	}

	/*
	 * A worker assigned with the baton works its assigned site and does not search: it goes there when the site
	 * has work and otherwise waits. The assignment is dropped when the worksite block is gone. Returns true when the
	 * worker has an assignment (so no search runs).
	 */
	private boolean useAssignedWorksite() {
		BlockPos assigned = npc.getAssignedWorksite();
		if (assigned == null || !npc.isAssignmentInThisDimension()) {
			return false; //an assignment from another dimension is ignored here (kept for that dimension)
		}
		if (!npc.level().isLoaded(assigned)) {
			return true; //not loaded: keep it, wait
		}
		Optional<IWorkSite> te = WorldTools.getTile(npc.level(), assigned, IWorkSite.class);
		if (te.isEmpty()) {
			npc.clearAssignedWorksite();
			//a removed worksite frees its workers, with one chat line to the owner if online
			net.minecraft.server.level.ServerPlayer owner = npc.getOwner().getUUID() == null ? null : npc.level().getServer() == null ? null : npc.level().getServer().getPlayerList().getPlayer(npc.getOwner().getUUID());
			if (owner != null) {
				owner.sendSystemMessage(net.minecraft.network.chat.Component.translatable("guistrings.npc.worksite_gone", npc.getName(), assigned.getX() + " " + assigned.getY() + " " + assigned.getZ()));
			}
			return false;
		}
		//a worker that may no longer work for the site's owner (repacked and given away)
		//drops the assignment
		net.shadowmage.ancientwarfare.core.owner.Owner siteOwner = te.get().getOwner();
		if (siteOwner != null && siteOwner != net.shadowmage.ancientwarfare.core.owner.Owner.EMPTY && !npc.hasCommandPermissions(siteOwner)) {
			npc.clearAssignedWorksite();
			return false;
		}
		//the worker goes to its site and waits there, also when it has no work
		if (npc.canWorkAt(te.get().getWorkType())) {
			npc.autoWorkTarget = assigned;
		}
		return true;
	}

	/*
	 * The search covers the 40-block box around the worker, as in 1.0 (block
	 * entities of the loaded chunks in that box), and, when the worker knows its town hall, the town hall's whole range
	 * around the town hall (the box the town hall broadcasts in: range sideways, range / 2 up and down). The town hall
	 * part takes its candidates from WorksiteIndex (the loaded work sites of the level) instead of walking the chunks of
	 * a range that may be 1000 blocks, so it costs one pass over the loaded work sites. Both run every CHECK_FREQUENCY
	 * (200) ticks per idle worker that has no order and no assignment. The nearest site to the worker wins, as before.
	 */
	private void findWorkTarget() {
		int x = Mth.floor(npc.getX());
		int y = Mth.floor(npc.getY());
		int z = Mth.floor(npc.getZ());
		int r = workerSearchRange;
		List<BlockEntity> tiles = new java.util.ArrayList<>(WorldTools.getTileEntitiesInArea(npc.level(), x - r, y - r / 2, z - r, x + r, y + r / 2, z + r));
		BlockPos townHall = npc.getTownHallPosition().orElse(null);
		if (townHall != null) {
			int townRange = npc.getTownHall().map(net.shadowmage.ancientwarfare.npc.tile.TileTownHall::getRange).orElse(0);
			for (BlockPos pos : net.shadowmage.ancientwarfare.core.util.WorksiteIndex.get(npc.level())) {
				if (Math.abs(pos.getX() - townHall.getX()) <= townRange && Math.abs(pos.getY() - townHall.getY()) <= townRange / 2 && Math.abs(pos.getZ() - townHall.getZ()) <= townRange && npc.level().isLoaded(pos)) {
					BlockEntity te = npc.level().getBlockEntity(pos);
					if (te instanceof IWorkSite && !te.isRemoved() && !tiles.contains(te)) {
						tiles.add(te);
					}
				}
			}
		}
		if (tiles.isEmpty()) {
			return;
		}
		npc.autoWorkTarget = getClosestWorksitePos(tiles);
	}

	private BlockPos getClosestWorksitePos(List<BlockEntity> tiles) {
		BlockPos closestPos = null;
		double closestDist = -1;
		for (BlockEntity te : tiles) {
			if (te instanceof IWorkSite) {
				IWorkSite site = (IWorkSite) te;
				if (site.getOwner() != Owner.EMPTY && !npc.hasCommandPermissions(site.getOwner())) {
					continue;
				}
				if (te.getBlockPos().equals(npc.unreachableWorkTarget) && npc.tickCount < npc.unreachableWorkTargetUntil) {
					continue; //improvement over 1.12: given up as unreachable a moment ago (NpcAIPlayerOwnedWorkRandom)
				}
				if (npc.canWorkAt(site.getWorkType()) && site.hasWork()) {
					double dist = npc.distanceToSqr(te.getBlockPos().getX() + 0.5d, te.getBlockPos().getY(), te.getBlockPos().getZ() + 0.5d);
					if (closestDist == -1 || dist < closestDist) {
						closestDist = dist;
						closestPos = te.getBlockPos();
					}
				}
			}
		}
		return closestPos;
	}

}
