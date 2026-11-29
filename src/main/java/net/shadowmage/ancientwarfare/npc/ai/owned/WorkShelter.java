package net.shadowmage.ancientwarfare.npc.ai.owned;

import net.minecraft.core.BlockPos;
import net.shadowmage.ancientwarfare.npc.ai.NpcAI;
import net.shadowmage.ancientwarfare.npc.entity.NpcBase;

import javax.annotation.Nullable;
import java.util.function.BiConsumer;

/*
 * In rain a worker first looks for a covered spot from which it can still work its
 * site (within the work range of the site block), not on the side of the site that faces its work area. Found once
 * per site per rain (ShelterSpots.find, a few hundred block reads) and kept; the worker walks there with
 * SHELTER_WALK_TICKS of grace from the rain-goes-home rule. No spot, or not reached in time: home, as in 1.0.
 * Used by both work goals: work orders (NpcAIPlayerOwnedWork) and the worker's own or assigned site
 * (NpcAIPlayerOwnedWorkRandom). Only near the site (SEARCH_REACH) and only when the site's
 * chunk is loaded, so a far work-order entry never loads a chunk (finding 1).
 */
final class WorkShelter {
	static final int SHELTER_WALK_TICKS = 200;
	static final int SHELTER_RESEARCH_TICKS = 100;
	static final double SEARCH_REACH_SQ = 16 * 16;
	@Nullable
	private BlockPos site;
	@Nullable
	private BlockPos spot;
	private boolean searched = false;
	private int searchTick = 0;
	private int walkTicks = 0;

	/* returns true while the worker walks to its covered spot (the caller does nothing else this tick) */
	boolean step(NpcBase npc, BlockPos workSite, BiConsumer<BlockPos, Double> mover) {
		if (!npc.level().isRaining() || npc.worksInRain()) {
			clear();
			return false;
		}
		if (!workSite.equals(site)) {
			clear();
			site = workSite;
		}
		boolean wet = npc.level().isRainingAt(npc.blockPosition());
		if (!wet && spot == null) {
			return false;
		}
		if (walkTicks >= SHELTER_WALK_TICKS) {
			spot = null; //not reached in time: the 1.0 rule (home) takes over for this rain
			return false;
		}
		if (spot != null && npc.level().isRainingAt(spot)) {
			spot = null; //no longer covered (roof broken): may search again below
		}
		if (spot == null && npc.getDistanceSq(workSite) <= SEARCH_REACH_SQ && npc.level().isLoaded(workSite)
				&& (!searched || npc.tickCount - searchTick >= SHELTER_RESEARCH_TICKS)) {
			searched = true; //at most one search per SHELTER_RESEARCH_TICKS
			searchTick = npc.tickCount;
			spot = ShelterSpots.find(npc.level(), workSite, npc);
		}
		if (spot == null) {
			return false; //no covered spot: the 1.0 rule (home after RAIN_HOLD_TICKS of rain)
		}
		double distSpot = npc.getDistanceSq(spot);
		if (distSpot <= 0.35D) {
			return false; //there: work from here (the spot is within the site's work range)
		}
		walkTicks++;
		npc.allowRainWhileSeekingShelter(10);
		npc.addAITask(NpcAI.TASK_MOVE);
		mover.accept(spot, distSpot);
		return true;
	}

	void clear() {
		site = null;
		spot = null;
		searched = false;
		walkTicks = 0;
	}

	@Nullable
	BlockPos getSpot() {
		return spot;
	}
}
