package net.shadowmage.ancientwarfare.npc.ai;

import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.phys.Vec3;
import net.shadowmage.ancientwarfare.npc.entity.NpcBase;
import net.shadowmage.ancientwarfare.npc.entity.NpcCombat;

/*
 * Request: "npcs that try to exit a single door at the same time can become stuck due to
 * pushing each other out of the doorway. maybe after not moving anywhere closer to a destination, a random number of
 * seconds between 5-8 seconds causes them to move around a bit."
 *
 * Runs inside NpcAI.moveToPosition, which every NPC move goal uses (work, courier routes, home, upkeep, flee, follow
 * commands), so it applies only while a goal is actually walking somewhere: a worker standing at its site, a guard,
 * a sleeping or riding NPC does not call it. Progress is measured over the whole window: the window restarts each time
 * the NPC gets at least one block closer than its best distance so far, so slow progress on stairs or in water counts.
 * When a window of 100 to 160 ticks (drawn anew each time, per NPC) passes without that, the NPC walks to a random
 * reachable spot within 4 blocks for up to UNJAM_TICKS, then the goal resumes. Not while a combat NPC is in melee reach
 * of its target. Cost: a few arithmetic checks per moveToPosition call; one random-position search per unjam.
 */
public final class NpcUnjam {
	static final int MIN_WINDOW = 100;
	static final int MAX_WINDOW = 160;
	static final int UNJAM_TICKS = 40;

	private NpcUnjam() {}

	/*
	 * The goal is doing its job without walking (a medic healing its patient from a distance): that counts as progress,
	 * so the no-progress window starts again and the next walk of the same goal does not begin with a step aside.
	 */
	static void progressInPlace(NpcBase npc, Object goal) {
		NpcBase.UnjamState s = npc.getUnjamState();
		if (s.goal == goal) {
			s.windowStart = npc.tickCount;
		}
	}

	/* returns true while the NPC is stepping aside (the caller does not path this tick) */
	static boolean update(NpcBase npc, Object goal, double x, double y, double z) {
		NpcBase.UnjamState s = npc.getUnjamState();
		int now = npc.tickCount;
		if (s.goal != goal) {
			//a step-aside belongs to the goal that started it; another goal (flee) starts fresh at once
			s.goal = goal;
			s.stepAsideUntil = 0;
			s.reset(now, npc);
		}
		if (now < s.stepAsideUntil) {
			if (!npc.getNavigation().isDone()) {
				return true;
			}
			s.stepAsideUntil = 0; //arrived at the side spot early
		}
		//not while fleeing: a step aside in a chase can lead into the threat
		if (npc.isSleeping() || npc.isPassenger() || goal instanceof NpcAIFleeHostiles || (npc instanceof NpcCombat && npc.getTarget() != null && npc.distanceToSqr(npc.getTarget()) < 9)) {
			s.reset(now, npc);
			return false;
		}
		double dist = Math.sqrt(npc.distanceToSqr(x, y, z));
		boolean newTarget = s.targetX != x || s.targetY != y || s.targetZ != z;
		if (newTarget && (Math.abs(s.targetX - x) > 2 || Math.abs(s.targetY - y) > 2 || Math.abs(s.targetZ - z) > 2)) {
			s.targetX = x;
			s.targetY = y;
			s.targetZ = z;
			s.best = dist;
			s.windowStart = now;
			s.window = MIN_WINDOW + npc.getRandom().nextInt(MAX_WINDOW - MIN_WINDOW + 1);
			return false;
		}
		s.targetX = x;
		s.targetY = y;
		s.targetZ = z;
		if (dist <= s.best - 1 || dist < 2) {
			s.best = Math.min(s.best, dist);
			s.windowStart = now;
			return false;
		}
		if (now - s.windowStart < s.window) {
			return false;
		}
		//stuck: step aside to a random reachable spot, then carry on with a fresh, differently long window
		Vec3 side = DefaultRandomPos.getPos(npc, 4, 2);
		s.windowStart = now + UNJAM_TICKS;
		s.window = MIN_WINDOW + npc.getRandom().nextInt(MAX_WINDOW - MIN_WINDOW + 1);
		s.best = Double.MAX_VALUE;
		s.unjams++;
		if (side != null && npc.getNavigation().moveTo(side.x, side.y, side.z, 1.0D)) {
			s.stepAsideUntil = now + UNJAM_TICKS;
			return true;
		}
		return false;
	}
}
