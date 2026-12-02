package net.shadowmage.ancientwarfare.npc.ai;

import net.minecraft.core.BlockPos;
import net.shadowmage.ancientwarfare.npc.config.AWNPCStatics;
import net.shadowmage.ancientwarfare.npc.entity.NpcBase;

public class NpcAIMoveHome extends NpcAI<NpcBase> {
	private static final int TICKER_MAX = 10;

	private final float dayRange;
	private final float nightRange;
	private final float dayLeash;
	private final float nightLeash;

	private int ticker = 0;
	private boolean goneHome = false;
	/* ticks spent walking to tonight's town hall bed; given up after TOWN_HALL_BED_WALK_TICKS */
	static final int TOWN_HALL_BED_WALK_TICKS = 1200;
	private int bedWalkTicks = 0;

	public NpcAIMoveHome(NpcBase npc, float dayRange, float nightRange, float dayLeash, float nightLeash) {
		super(npc);
		setMutexBits(MOVE + ATTACK);
		this.dayRange = dayRange;
		this.nightRange = nightRange;
		this.dayLeash = dayLeash;
		this.nightLeash = nightLeash;
	}

	@Override
	public boolean canUse() {
		if (!super.canUse() || !npc.hasRestriction()) {
			return false;
		}
		BlockPos cc = npc.getRestrictCenter();
		float distSq = (float) npc.distanceToSqr(cc.getX() + 0.5d, cc.getY(), cc.getZ() + 0.5d);
		return npc.shouldBeAtHome() || exceedsRange(distSq);
	}

	protected boolean exceedsRange(float distSq) {
		float range = getRange() * getRange();
		return distSq > range;
	}

	protected float getLeashRange() {
		return !npc.shouldSleep() ? dayLeash : nightLeash;
	}

	/* how far from home this NPC may be before it walks back (day or night range) */
	public float homeRange() {
		return getRange();
	}

	protected float getRange() {
		return !npc.shouldSleep() ? dayRange : nightRange;
	}

	@Override
	public void start() {
		npc.addAITask(TASK_GO_HOME);
		updateTasks();
		goneHome = false;
	}

	@Override
	public void updateTask() {
		ticker++;
		if (ticker >= TICKER_MAX && npc.isSleeping()) {
			if (npc.isBedCacheValid()) {
				npc.setPositionToBed();
			} else {
				npc.wakeUp();
			}
			return;
		}
		if (!npc.isSleeping() && npc.shouldSleep() && npc.getOwner() != null && !npc.getOwner().getName().isEmpty() && moveToTownHallBed()) {
			if (ticker >= TICKER_MAX) {
				updateTasks();
				ticker = 0;
			}
			return;
		}
		BlockPos cc = npc.getRestrictCenter();
		double dist = npc.distanceToSqr(cc.getX() + 0.5d, cc.getY(), cc.getZ() + 0.5d);
		double leash = getLeashRange() * getLeashRange();
		if ((dist > leash) && (!goneHome) && (!npc.isSleeping())) {
			npc.addAITask(TASK_MOVE);
			moveToPosition(cc, dist);
		} else {
			stopMovingOrSleepAtHome();
		}
		if (ticker >= TICKER_MAX) {
			updateTasks();
			ticker = 0;
		}
	}

	private void stopMovingOrSleepAtHome() {
		npc.removeAITask(TASK_MOVE);
		goneHome = true;
		if (npc.getOwner().getName().isEmpty()) {
			stopMovement();
		} else {
			if ((ticker >= TICKER_MAX) && (npc.shouldSleep())) {
				layInBed();
			}
		}
	}

	private void layInBed() {
		BlockPos pos = npc.findBed();
		if (pos != null) {
			double dist = npc.distanceToSqr(pos);
			if (dist > AWNPCStatics.npcActionRange * AWNPCStatics.npcActionRange) {
				forceMoveToPosition(pos, dist);
			} else {
				if (npc.lieDown(pos)) {
					npc.setPositionToBed();
					stopMovement();
				}
			}
		}
	}

	/*
	 * A default-home NPC with a town hall goes to the free bed nearest the town hall instead of its home.
	 * Returns false (the 1.0 way: home, then a bed near it) when there is no such bed or it was not reached in time.
	 */
	private boolean moveToTownHallBed() {
		BlockPos bed = npc.getTownHallBedForTonight();
		if (bed == null) {
			return false;
		}
		double dist = npc.getDistanceSq(bed);
		double range = AWNPCStatics.npcActionRange;
		if (dist > range * range) {
			if (++bedWalkTicks > TOWN_HALL_BED_WALK_TICKS) {
				npc.giveUpTownHallBed();
				bedWalkTicks = 0;
				return false;
			}
			npc.addAITask(TASK_MOVE);
			moveToPosition(bed, dist);
			return true;
		}
		npc.removeAITask(TASK_MOVE);
		goneHome = true;
		if (ticker >= TICKER_MAX) {
			if (npc.lieDownInTownHallBed(bed)) {
				stopMovement();
				bedWalkTicks = 0;
			}
		}
		return true;
	}

	private void updateTasks() {
		if (npc.shouldSleep()) {
			npc.addAITask(TASK_SLEEP);
		} else {
			npc.removeAITask(TASK_SLEEP);
		}
		if (!npc.worksInRain() && npc.level().isRaining()) {
			npc.addAITask(TASK_RAIN);
		} else {
			npc.removeAITask(TASK_RAIN);
		}
	}

	private void stopMovement() {
		npc.removeAITask(TASK_MOVE);
		npc.getNavigation().stop();
	}

	@Override
	public void stop() {
		stopMovement();
		npc.removeAITask(TASK_GO_HOME + TASK_RAIN + TASK_SLEEP);
		bedWalkTicks = 0;
		if (npc.isSleeping()) {
			npc.wakeUp();
		}
	}
}
