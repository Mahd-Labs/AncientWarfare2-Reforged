package net.shadowmage.ancientwarfare.npc.ai;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.shadowmage.ancientwarfare.npc.entity.NpcBase;
import net.shadowmage.ancientwarfare.npc.entity.NpcPlayerOwned;

import javax.annotation.Nullable;

/*
 * A melee NPC lets go of a target it cannot reach: one that has stayed more than 3.5 blocks above the NPC's feet and
 * off the ground for 5 seconds without coming within reach (a phantom circling overhead, a ghast, a vex up high). The
 * NPC then does not pick that same entity by itself for as long as it stays up there out of reach; it picks it again at
 * once when it lands or comes within reach. Being hurt by it still sets it as the target (that goal doesn't look here),
 * and a target its owner ordered it to attack is never let go this way, nor one the NPC's ranged recruit ability (Hex,
 * the Ars spell) reaches from where it stands.
 */
public class UnreachableTarget {
	public static final double HEIGHT_ABOVE_FEET = 3.5D;
	public static final int GIVE_UP_TICKS = 100;

	private int trackedId = -1;
	private int ticks = 0;
	private int ignoredId = -1;

	public static boolean overhead(Entity npc, Entity target) {
		return target.getY() - npc.getY() > HEIGHT_ABOVE_FEET && !target.onGround();
	}

	/* every server tick, for an NPC whose melee goal is its attack (null: not a melee NPC now) */
	public void tick(NpcBase npc, @Nullable NpcAIAttackMeleeLongRange melee) {
		LivingEntity target = npc.getTarget();
		if (melee == null || target == null || !target.isAlive()) {
			trackedId = -1;
			ticks = 0;
			return;
		}
		if (target.getId() != trackedId) {
			trackedId = target.getId();
			ticks = 0;
		}
		if (melee.withinReach(target) || !overhead(npc, target)
				|| npc instanceof NpcPlayerOwned owned && owned.isOrderedTarget(target) || rangedAbilityReaches(npc, target)) {
			ticks = 0;
			return;
		}
		if (++ticks >= GIVE_UP_TICKS) {
			ignoredId = target.getId();
			trackedId = -1;
			ticks = 0;
			npc.setTarget(null);
		}
	}

	/* a recruit whose ability works at range (a Wizard's Hex or Ars spell) can still reach this target: in range and in sight */
	private static boolean rangedAbilityReaches(NpcBase npc, LivingEntity target) {
		if (!(npc instanceof net.shadowmage.ancientwarfare.npc.entity.NpcCombat combat)) {
			return false;
		}
		java.util.Optional<net.shadowmage.ancientwarfare.npc.recruit.RecruitAbility> ability =
				net.shadowmage.ancientwarfare.npc.ai.owned.NpcAIRecruitAbility.abilityOf(combat);
		if (ability.isEmpty() || !net.shadowmage.ancientwarfare.npc.recruit.RecruitAbilities.switchedOn(ability.get())) {
			return false;
		}
		double reach = ability.get().rangedReach();
		return reach > 0D && npc.distanceToSqr(target) <= reach * reach && npc.hasLineOfSight(target);
	}

	/* the NPC's own search skips this entity: given up on, and still overhead out of reach */
	public boolean skips(NpcBase npc, Entity e) {
		if (e.getId() != ignoredId) {
			return false;
		}
		NpcAIAttackMeleeLongRange melee = npc.meleeAttackGoal();
		if (melee != null && overhead(npc, e) && !(e instanceof LivingEntity living && melee.withinReach(living))) {
			return !(e instanceof LivingEntity living && rangedAbilityReaches(npc, living));
		}
		ignoredId = -1; //it came down or within reach: picked as any other target from now on
		return false;
	}
}
