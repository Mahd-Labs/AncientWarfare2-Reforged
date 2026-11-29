package net.shadowmage.ancientwarfare.npc.ai.owned;

import net.minecraft.core.BlockPos;
import net.shadowmage.ancientwarfare.core.util.WorldTools;
import net.shadowmage.ancientwarfare.npc.ai.NpcAI;
import net.shadowmage.ancientwarfare.npc.config.AWNPCStatics;
import net.shadowmage.ancientwarfare.npc.entity.NpcPlayerOwned;

public class NpcAIPlayerOwnedGetFood extends NpcAI<NpcPlayerOwned> {
	public NpcAIPlayerOwnedGetFood(NpcPlayerOwned npc) {
		super(npc);
		setMutexBits(MOVE + ATTACK + HUNGRY);
	}

	@Override
	public boolean canUse() {
		if (!super.canUse()) {
			return false;
		}
		return npc.requiresUpkeep() && npc.getUpkeepPoint().isPresent()
				&& (npc.getFoodRemaining() == 0 || (isGettingFood() && npc.getFoodRemaining() < npc.getUpkeepAmount()))
				&& npc.getUpkeepDimensionId() == npc.level().dimension()
				//an unfed NPC whose upkeep point holds no food makes its armoury trip instead of standing there
				&& (npc.fetchGearAI == null || !npc.fetchGearAI.tripInsteadOfHunger());
	}

	private boolean isGettingFood() {
		return (npc.getAITasks() & TASK_UPKEEP) != 0;
	}

	/*
	 * Execute a one shot task or start executing a continuous task
	 */
	@Override
	public void start() {
		npc.addAITask(TASK_UPKEEP);
	}

	/*
	 * Updates the task
	 */
	@Override
	public void updateTask() {
		npc.getUpkeepPoint().ifPresent(pos -> {
			double dist = npc.distanceToSqr(pos.getX() + 0.5d, pos.getY(), pos.getZ() + 0.5d);
			if (dist > AWNPCStatics.npcActionRange * AWNPCStatics.npcActionRange) {
				npc.addAITask(TASK_MOVE);
				moveToPosition(pos, dist);
			} else {
				npc.removeAITask(TASK_MOVE);
				tryUpkeep(pos);
			}
		});
	}

	/*
	 * Resets the task
	 */
	@Override
	public void stop() {
		moveRetryDelay = 0;
		npc.removeAITask(TASK_UPKEEP + TASK_MOVE);
	}

	private void tryUpkeep(BlockPos pos) {
		WorldTools.getItemHandlerFromTile(npc.level(), pos, npc.getUpkeepBlockSide()).ifPresent(h -> npc.withdrawFood(h));
	}
}