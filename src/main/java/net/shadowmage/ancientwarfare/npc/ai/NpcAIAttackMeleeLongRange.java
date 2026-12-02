package net.shadowmage.ancientwarfare.npc.ai;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.shadowmage.ancientwarfare.npc.config.AWNPCStatics;
import net.shadowmage.ancientwarfare.npc.entity.NpcBase;
import net.shadowmage.ancientwarfare.npc.item.IExtendedReachWeapon;

public class NpcAIAttackMeleeLongRange extends NpcAIAttack<NpcBase> {
	private float attackReach = 2.5F;
	//optional Epic Fight compat: centre distance at which the NPC stops and lets Epic Fight swing (its humanoid attack
	//animations need the target within 1.8 to 3 blocks)
	private static final double EXTERNAL_SWING_DISTANCE = 1.5D;

	public NpcAIAttackMeleeLongRange(NpcBase npc) {
		super(npc);
		setMutexBits(ATTACK + MOVE);
	}

	public void setAttackReachFromWeapon(ItemStack weapon) {
		float reach = 2.5F;
		if (weapon.getItem() instanceof IExtendedReachWeapon) {
			reach = ((IExtendedReachWeapon) weapon.getItem()).getReach() - 1F;
		}
		attackReach = reach;
	}

	/* the target's feet are within this NPC's own swing reach */
	public boolean withinReach(net.minecraft.world.entity.LivingEntity target) {
		double attackDistance = (npc.getBbWidth() / 2D) + (target.getBbWidth() / 2D) + attackReach;
		return npc.distanceToSqr(target.getX(), target.getBoundingBox().minY, target.getZ()) <= attackDistance * attackDistance;
	}

	@Override
	protected boolean shouldCloseOnTarget(double distanceToEntity) {
		double attackDistance = externalSwing() ? EXTERNAL_SWING_DISTANCE : (npc.getBbWidth() / 2D) + (getTarget().getBbWidth() / 2D) + attackReach;
		return (distanceToEntity > (attackDistance * attackDistance)) || !npc.getSensing().hasLineOfSight(getTarget());
	}

	/*
	 * Optional Epic Fight compat: Epic Fight swings only at the NPC's target (Mob.getTarget). When this goal fights an
	 * attacker that is not the target (only getLastHurtByMob is set), our own swing is used.
	 */
	private boolean externalSwing() {
		return npc.hasExternalMeleeSwing() && npc.getTarget() != null && npc.getTarget() == getTarget();
	}

	@Override
	protected void doAttack(double distanceToEntity) {
		npc.removeAITask(TASK_MOVE);
		if (externalSwing()) {
			return; //optional Epic Fight compat: its attack goal swings (and the compat grants the per-swing experience)
		}
		if (getAttackDelay() <= 0) {
			npc.swing(InteractionHand.MAIN_HAND);
			npc.doHurtTarget(getTarget());
			setAttackDelay(getCoolDown());
			npc.addExperience(AWNPCStatics.npcXpFromAttack);
		}
	}

	@Override
	protected int getCoolDown() {
		int entityAttackCooldown = (int) (1.0D / npc.getAttribute(Attributes.ATTACK_SPEED).getValue() * 20.0D);

		return entityAttackCooldown > 0 ? entityAttackCooldown : 20;
	}
}
