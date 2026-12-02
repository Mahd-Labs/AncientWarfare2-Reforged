package net.shadowmage.ancientwarfare.npc.ai.owned;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;
import net.shadowmage.ancientwarfare.core.interfaces.IWorkSite;
import net.shadowmage.ancientwarfare.core.util.WorldTools;
import net.shadowmage.ancientwarfare.npc.ai.NpcAI;
import net.shadowmage.ancientwarfare.npc.config.AWNPCStatics;
import net.shadowmage.ancientwarfare.npc.entity.NpcWorker;

import java.util.Optional;

public class NpcAIPlayerOwnedWorkRandom extends NpcAI<NpcWorker> {
	private int ticksAtSite = 0;
	//improvement over 1.12 (config improvements.skip_unreachable_worksites), see giveUpIfUnreachable
	private static final int NO_PROGRESS_TICKS = 200;
	/* given up as unreachable: 30 s, then 1 and 2 min while the same site stays out of reach */
	public static final int[] UNREACHABLE_WAITS = {600, 1200, 2400};
	/* how long the worksite's status keeps "a worker can't get here" after the last stuck tick of an assigned worker */
	public static final int ASSIGNED_CANT_REACH_SHOWN = 40;
	private double closestDistSq = Double.MAX_VALUE;
	private int ticksWithoutProgress = 0;

	public NpcAIPlayerOwnedWorkRandom(NpcWorker npc) {
		super(npc);
		setMutexBits(ATTACK + MOVE);
	}

	@Override
	public boolean canUse() {
		if (!super.canUse()) {
			return false;
		}
		if (npc.getFoodRemaining() <= 0 || npc.shouldBeAtHome()) {
			return false;
		}
		return npc.ordersStack.isEmpty() && npc.autoWorkTarget != null;
	}

	@Override
	public void start() {
		npc.addAITask(TASK_WORK);
		ticksAtSite = 0;
		closestDistSq = Double.MAX_VALUE;
		ticksWithoutProgress = 0;
	}

	/*
	 * Improvement over 1.12 (not baseline): a worker that has not come at least one block closer to its automatically
	 * chosen worksite for 10 seconds gives it up for a minute, so that NpcAIPlayerOwnedFindWorksite picks another one.
	 * 1.12 keeps walking against the obstacle forever.
	 */
	private boolean giveUpIfUnreachable(BlockPos pos, double dist) {
		boolean assigned = pos.equals(npc.getAssignedWorksite());
		if (!assigned && !AWNPCStatics.improvedSkipUnreachableWorksites) {
			return false;
		}
		if (Math.sqrt(dist) < Math.sqrt(closestDistSq) - 1) {
			closestDistSq = dist;
			ticksWithoutProgress = 0;
			if (assigned) {
				clearAssignedCantReach(); //it gets closer again
			}
			return false;
		}
		if (++ticksWithoutProgress < NO_PROGRESS_TICKS) {
			return false;
		}
		if (assigned) {
			//a site assigned by the player is never given up or skipped: the worker keeps trying, and only the status says
			//it can't get there (the same no-progress count, no extra path search); refreshed while it stays stuck
			npc.assignedCantReach = pos;
			if (npc.level().getBlockEntity(pos) instanceof net.shadowmage.ancientwarfare.automation.tile.worksite.TileWorksiteBase site) {
				site.workerCantReach(npc.level().getGameTime() + ASSIGNED_CANT_REACH_SHOWN);
			}
			return false;
		}
		npc.unreachableWorkStrikes = pos.equals(npc.unreachableWorkTarget) ? Math.min(npc.unreachableWorkStrikes + 1, UNREACHABLE_WAITS.length - 1) : 0;
		int wait = UNREACHABLE_WAITS[npc.unreachableWorkStrikes];
		npc.unreachableWorkTarget = pos;
		npc.unreachableWorkTargetUntil = npc.tickCount + wait;
		if (npc.level().getBlockEntity(pos) instanceof net.shadowmage.ancientwarfare.automation.tile.worksite.TileWorksiteBase site) {
			site.workerCantReach(npc.level().getGameTime() + wait);
		}
		npc.autoWorkTarget = null;
		npc.getNavigation().stop();
		return true;
	}

	/* for the worker's own or assigned site too */
	private final WorkShelter shelter = new WorkShelter();

	@Override
	public void updateTask() {
		BlockPos pos = npc.autoWorkTarget;
		if (shelter.step(npc, pos, (spot, d) -> moveToPosition(spot, d))) {
			ticksAtSite = 0;
			return;
		}
		double dist = npc.distanceToSqr(pos);
		if (dist > npc.getWorkRangeSq()) {
			if (giveUpIfUnreachable(pos, dist)) {
				return;
			}
			npc.addAITask(TASK_MOVE);
			ticksAtSite = 0;
			moveToPosition(pos, dist);
		} else {
			if (pos.equals(npc.assignedCantReach)) {
				clearAssignedCantReach();
			}
			if (pos.equals(npc.unreachableWorkTarget)) {
				//got there after all: the steps start again
				npc.unreachableWorkTarget = null;
				npc.unreachableWorkStrikes = 0;
				if (npc.level().getBlockEntity(pos) instanceof net.shadowmage.ancientwarfare.automation.tile.worksite.TileWorksiteBase site) {
					site.workerReached();
				}
			}
			npc.getNavigation().stop();
			npc.removeAITask(TASK_MOVE);
			workAtSite();
		}
	}

	/* an assigned worker that was stuck got closer or arrived: the status is true again at once */
	private void clearAssignedCantReach() {
		BlockPos was = npc.assignedCantReach;
		if (was == null) {
			return;
		}
		npc.assignedCantReach = null;
		if (npc.level().getBlockEntity(was) instanceof net.shadowmage.ancientwarfare.automation.tile.worksite.TileWorksiteBase site) {
			site.workerReached();
		}
	}

	@Override
	public void stop() {
		npc.removeAITask(TASK_WORK + TASK_MOVE);
	}

	private void workAtSite() {
		ticksAtSite++;
		if (npc.tickCount % 10 == 0) {
			npc.swing(InteractionHand.MAIN_HAND);
		}
		if (ticksAtSite >= AWNPCStatics.npcWorkTicks) {
			ticksAtSite = 0;
			Optional<IWorkSite> te = WorldTools.getTile(npc.level(), npc.autoWorkTarget, IWorkSite.class);
			if (te.isPresent()) {
				IWorkSite site = te.get();
				//a site whose owner this worker may not work for (it changed hands, or the worker did)
				net.shadowmage.ancientwarfare.core.owner.Owner siteOwner = site.getOwner();
				if (siteOwner != null && siteOwner != net.shadowmage.ancientwarfare.core.owner.Owner.EMPTY && !npc.hasCommandPermissions(siteOwner)) {
					if (npc.autoWorkTarget.equals(npc.getAssignedWorksite())) {
						npc.clearAssignedWorksite();
					}
					npc.autoWorkTarget = null;
					return;
				}
				if (npc.canWorkAt(site.getWorkType()) && site.hasWork()) {
					npc.addExperience(AWNPCStatics.npcXpFromWork);
					site.addEnergyFromWorker(npc);
					return;
				}
			}
			npc.autoWorkTarget = null;
		}
	}

	public void readFromNBT(CompoundTag tag) {
		ticksAtSite = tag.getInt("ticksAtSite");
	}

	public CompoundTag writeToNBT(CompoundTag tag) {
		tag.putInt("ticksAtSite", ticksAtSite);
		return tag;
	}

}
