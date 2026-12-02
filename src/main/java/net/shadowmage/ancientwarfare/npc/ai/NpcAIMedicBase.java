package net.shadowmage.ancientwarfare.npc.ai;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import com.google.common.base.Predicate;
import net.shadowmage.ancientwarfare.npc.entity.NpcBase;

import java.util.List;
import java.util.stream.Collectors;

public class NpcAIMedicBase<T extends NpcBase> extends NpcAI<T> {
	private static final int HEAL_DELAY_MAX = 20;
	private static final int INJURED_RECHECK_DELAY_MAX = 20;
	private static final float AMOUNT_TO_HEAL_EACH_TRY = 0.5f;

	private int injuredRecheckDelay = 0;
	private int healDelay = 0;

	private LivingEntity targetToHeal = null;

	private final Sorter sorter;
	@SuppressWarnings({"java:S4738", "Guava"}) //need to use this because it's what vanilla uses
	private final Predicate<LivingEntity> selector;

	public NpcAIMedicBase(T npc) {
		super(npc);
		sorter = new Sorter(npc);
		selector = entity -> entity != null && entity.isAlive() && entity.getHealth() < entity.getMaxHealth() && !NpcAIMedicBase.this.npc.isHostileTowards(entity)
				&& healsOnItsOwn(entity);
		setMutexBits(MOVE | ATTACK);
	}

	@Override
	public boolean canUse() {
		if (!super.canUse()) {
			return false;
		}

		if (!isProperSubtype()) {
			return false;
		}

		if (yieldsToOtherWork()) {
			return false;
		}

		//a baton Heal order comes first and goes anywhere: no scan range, no leader, and the Heals all switch doesn't matter
		LivingEntity ordered = orderedPatient();
		if (ordered != null) {
			targetToHeal = ordered;
			return true;
		}

		LivingEntity leader = npc.getFollowingEntity();
		if (staysNear() && leader != null && targetToHeal != null
				&& targetToHeal.distanceToSqr(leader) > LEAVE_PATIENT * LEAVE_PATIENT) {
			//the leader moved on: a patient chosen near it is left behind with it (follow me comes before healing)
			targetToHeal = null;
			return false;
		}

		if (validateTarget()) {
			return true;
		}

		if (injuredRecheckDelay-- > 0) {
			return false;
		}
		injuredRecheckDelay = INJURED_RECHECK_DELAY_MAX;
		double dist = npc.getAttribute(Attributes.FOLLOW_RANGE).getValue();
		AABB bb = npc.getBoundingBox().inflate(dist, dist / 2, dist);
		List<LivingEntity> potentialTargets = npc.level().getEntitiesOfClass(LivingEntity.class, bb, selector);
		net.shadowmage.ancientwarfare.core.util.CostCounters.entityScan(npc, potentialTargets.size());
		if (potentialTargets.isEmpty()) {
			return false;
		}
		if (staysNear() && leader != null) {
			//following a player: only the wounded near that player (follow me comes before healing)
			potentialTargets.removeIf(e -> e.distanceToSqr(leader) > NEAR_LEADER * NEAR_LEADER);
			if (potentialTargets.isEmpty()) {
				return false;
			}
		}
		potentialTargets.sort(sorter);
		List<LivingEntity> sub = potentialTargets.stream().filter(input -> input instanceof NpcBase || input instanceof Player).collect(Collectors.toList());
		if (net.shadowmage.ancientwarfare.npc.config.AWNPCStatics.improvedMedicTriage) {
			//improvement over 1.12 (not baseline, config improvements.medic_heals_worst_first): least health left first,
			//the nearest one among equals (the list is sorted by distance, the sort is stable)
			sub.sort(java.util.Comparator.comparingDouble(e -> e.getHealth() / e.getMaxHealth()));
		}
		for (LivingEntity base : sub) {
			targetToHeal = base;
			if (validateTarget()) {
				return true;
			}
		}
		targetToHeal = potentialTargets.get(0);
		if (!validateTarget()) {
			targetToHeal = null;
			return false;
		}
		return true;
	}

	private static final double NEAR_LEADER = 6;
	/** A patient this much farther than NEAR_LEADER from the leader is dropped, so a step aside does not end a heal. */
	private static final double LEAVE_PATIENT = NEAR_LEADER + 2;
	private static final double NEXT_TO = 2;
	private static final int HURT_RECENT_TICKS = 100;

	private boolean staysNear() {
		return net.shadowmage.ancientwarfare.npc.config.AWNPCStatics.improvedMedicStaysNear && "medic".equals(npc.getNpcSubType());
	}

	/*
	 * Improvement (config improvements.medic_stays_near; the heal goal then runs before the combat task):
	 * healing comes after fighting back, an attack order, the alarm and hunger. So the medic
	 * leaves its patient while its target hit it lately, stands next to it or is after an NPC next to it, while its
	 * target is one the player ordered it to attack, while the alarm is on, and while it is hungry.
	 */
	private boolean yieldsToOtherWork() {
		if (!staysNear()) {
			return false;
		}
		LivingEntity target = npc.getTarget();
		if (target != null && target.isAlive()) {
			boolean hitMe = npc.getLastHurtByMob() == target && npc.tickCount - npc.getLastHurtByMobTimestamp() < HURT_RECENT_TICKS;
			boolean close = npc.distanceToSqr(target) <= NEXT_TO * NEXT_TO;
			LivingEntity victim = target instanceof net.minecraft.world.entity.Mob mob ? mob.getTarget() : null;
			boolean afterNeighbour = victim instanceof NpcBase && victim != npc && victim.distanceToSqr(npc) <= NEXT_TO * NEXT_TO;
			boolean ordered = npc instanceof net.shadowmage.ancientwarfare.npc.entity.NpcPlayerOwned owned && owned.isOrderedTarget(target);
			if (hitMe || close || afterNeighbour || ordered) {
				return true;
			}
		}
		if (npc instanceof net.shadowmage.ancientwarfare.npc.entity.NpcPlayerOwned owned && owned.isAlarmed) {
			return true;
		}
		return npc.requiresUpkeep() && npc.getFoodRemaining() == 0;
	}

	private boolean validateTarget() {
		return targetToHeal != null && targetToHeal.isAlive() && targetToHeal.getHealth() < targetToHeal.getMaxHealth() && healsOnItsOwn(targetToHeal);
	}

	/*
	 * Who an owned medic picks by itself: players and NPCs, and with its Heals all switch on also the other creatures it
	 * is not hostile towards. Other medics (faction priests) keep picking all of them.
	 */
	private boolean healsOnItsOwn(LivingEntity entity) {
		return !(npc instanceof net.shadowmage.ancientwarfare.npc.entity.NpcCombat combat) || combat.healsAll()
				|| entity instanceof NpcBase || entity instanceof Player || entity == combat.forcedHealTarget();
	}

	@javax.annotation.Nullable
	private LivingEntity orderedPatient() {
		return npc instanceof net.shadowmage.ancientwarfare.npc.entity.NpcCombat combat ? combat.forcedHealTarget() : null;
	}

	protected boolean isProperSubtype() {
		return "medic".equals(npc.getNpcSubType());
	}

	@Override
	public void start() {
		npc.addAITask(TASK_GUARD);
	}

	@Override
	public void updateTask() {
		double dist = npc.distanceToSqr(targetToHeal);
		double attackDistance = touchDistanceSq(npc, targetToHeal);
		boolean inReach = dist <= attackDistance;
		boolean fromAfar = false;
		double extra = extraReach();
		if (!inReach && extra > 0) {
			double reach = Math.sqrt(attackDistance) + extra;
			fromAfar = dist <= reach * reach && npc.hasLineOfSight(targetToHeal);
			inReach = fromAfar;
		}
		if (!inReach) {
			npc.addAITask(TASK_MOVE);
			moveToEntity(targetToHeal, dist);
			healDelay = HEAL_DELAY_MAX;
		} else {
			npc.removeAITask(TASK_MOVE);
			if (fromAfar) {
				//inside its reach but not next to the patient: stand and face it
				npc.getNavigation().stop();
				npc.getLookControl().setLookAt(targetToHeal, 30, 30);
				NpcUnjam.progressInPlace(npc, this);
			}
			healDelay--;
			if (healDelay < 0) {
				healDelay = HEAL_DELAY_MAX;
				npc.swing(InteractionHand.MAIN_HAND);
				targetToHeal.heal(getAmountToHealEachTry());
			}
		}
	}

	/* the 1.12 touch distance (squared, centre to centre): both widths, as for a melee hit */
	public static double touchDistanceSq(LivingEntity medic, LivingEntity patient) {
		return (medic.getBbWidth() * medic.getBbWidth() * 2.0F * 2.0F) + (patient.getBbWidth() * patient.getBbWidth() * 2.0F * 2.0F);
	}

	/*
	 * Blocks a medic may heal from beyond the touch distance, the patient in sight (improvement, config
	 * improvements.medic_heal_scales): 1 per tier above the first. Off: 0, touch only as in 1.12.
	 */
	protected double extraReach() {
		return extraReach(npc);
	}

	public static double extraReach(NpcBase npc) {
		if (!net.shadowmage.ancientwarfare.npc.config.AWNPCStatics.improvedMedicHealScales) {
			return 0;
		}
		return Math.max(0, npc.getTier() - 1);
	}

	protected float getAmountToHealEachTry() {
		return healPerTry(npc);
	}

	/*
	 * Health per heal (one every HEAL_DELAY_MAX ticks). Improvement over 1.12 (config improvements.medic_heal_scales):
	 * the 1.12 constant grows with the level as a soldier's damage does (NpcBase.getLeveledAttack: banked + current
	 * level). The tier does not raise the amount; it gives reach instead (extraReach).
	 */
	public static float healPerTry(NpcBase npc) {
		if (!net.shadowmage.ancientwarfare.npc.config.AWNPCStatics.improvedMedicHealScales) {
			return AMOUNT_TO_HEAL_EACH_TRY;
		}
		int level = npc.getLevelingStats().getEffectiveLevel();
		double scale = 1 + level * net.shadowmage.ancientwarfare.npc.config.AWNPCStatics.npcLevelDamageMultiplier;
		return (float) Math.max(0, AMOUNT_TO_HEAL_EACH_TRY * scale);
	}

	/* the medic is healing someone now (its leash leaves it alone then) */
	public boolean isHealing() {
		return targetToHeal != null;
	}

	@Override
	public void stop() {
		npc.removeAITask(TASK_MOVE + TASK_GUARD);
		targetToHeal = null;
	}

}
