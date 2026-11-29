package net.shadowmage.ancientwarfare.npc.ai;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.shadowmage.ancientwarfare.npc.config.AWNPCStatics;
import net.shadowmage.ancientwarfare.npc.entity.NpcBase;

/*
 * Improvement over 1.12 (config improvements.medic_stays_near; in a play test a tier 4 medic left its
 * wounded and ran about 30 blocks to kill a zombie). In 1.12 a medic is a combat NPC with the normal target goals
 * (nearest hostile within its follow range) and its combat goal (priority 4) comes before its heal goal (8), so any enemy
 * in sight wins over the wounded. With the switch on the heal goal runs at 3 (NpcCombat) and this goal, also at 3,
 * keeps a medic near where it stood:
 * - the place it stood is remembered while it has no target;
 * - a target that is more than 6 blocks away and neither attacks the medic nor an NPC within 2 blocks of it is dropped;
 * - a target that has led it more than 8 blocks from that place is dropped too, and the medic walks back.
 * It takes on what attacks it (NpcAIHurt) or comes close, as before.
 */
public class NpcAIMedicStayNear extends NpcAI<NpcBase> {
	private static final double ENGAGE = 6;
	private static final double LEASH = 8;
	private static final double NEXT_TO = 2;
	private static final int RETURN_TICKS_MAX = 200;

	private final NpcAIMedicBase<?> heal;
	private BlockPos stood;
	private int returnTicks;
	/* walking back (NpcAI's canContinueToUse asks canUse again) */
	private boolean returning;

	public NpcAIMedicStayNear(NpcBase npc, NpcAIMedicBase<?> heal) {
		super(npc);
		this.heal = heal;
		setMutexBits(MOVE | ATTACK);
	}

	private boolean active() {
		return AWNPCStatics.improvedMedicStaysNear && "medic".equals(npc.getNpcSubType());
	}

	@Override
	public boolean canUse() {
		if (!active() || !super.canUse()) {
			return false;
		}
		if (returning) {
			return stood != null && returnTicks < RETURN_TICKS_MAX && npc.blockPosition().distSqr(stood) > 2 * 2 && npc.getTarget() == null;
		}
		//a player's order comes first: an attack order on a far enemy, a move or guard command
		if (npc instanceof net.shadowmage.ancientwarfare.npc.entity.NpcPlayerOwned owned
				&& (owned.isOrderedTarget(npc.getTarget()) || owned.getCurrentCommand() != net.shadowmage.ancientwarfare.npc.npc_command.NpcCommand.Command.NONE)) {
			stood = null;
			return false;
		}
		LivingEntity target = npc.getTarget();
		if (target == null) {
			if (!heal.isHealing()) {
				stood = npc.blockPosition();
			}
			return false;
		}
		if (stood == null) {
			stood = npc.blockPosition();
		}
		boolean tooFarFromPost = npc.blockPosition().distSqr(stood) > LEASH * LEASH;
		boolean notAThreat = npc.distanceToSqr(target) > ENGAGE * ENGAGE && targetOf(target) != npc && npc.getLastHurtByMob() != target && !attacksNeighbour(target);
		return tooFarFromPost || notAThreat;
	}

	@javax.annotation.Nullable
	private static LivingEntity targetOf(LivingEntity entity) {
		return entity instanceof net.minecraft.world.entity.Mob mob ? mob.getTarget() : null;
	}

	/* the target is after an NPC standing next to the medic */
	private boolean attacksNeighbour(LivingEntity target) {
		LivingEntity victim = targetOf(target);
		return victim instanceof NpcBase && victim.distanceToSqr(npc) <= NEXT_TO * NEXT_TO;
	}

	@Override
	public void start() {
		npc.setTarget(null);
		returnTicks = 0;
		returning = true;
	}

	@Override
	public void updateTask() {
		returnTicks++;
		moveToPosition(stood, npc.blockPosition().distSqr(stood));
	}

	@Override
	public void stop() {
		returning = false;
		npc.getNavigation().stop();
	}
}
