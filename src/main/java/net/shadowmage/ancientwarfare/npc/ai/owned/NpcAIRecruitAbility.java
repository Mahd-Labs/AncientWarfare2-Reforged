package net.shadowmage.ancientwarfare.npc.ai.owned;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.shadowmage.ancientwarfare.npc.entity.NpcCombat;
import net.shadowmage.ancientwarfare.npc.entity.NpcRecruits;
import net.shadowmage.ancientwarfare.npc.recruit.RecruitAbilities;
import net.shadowmage.ancientwarfare.npc.recruit.RecruitAbility;
import net.shadowmage.ancientwarfare.npc.recruit.RecruitAbilityState;

import java.util.EnumSet;
import java.util.Optional;

/*
 * A capital recruit's ability (RecruitAbilities). Priority 4 beside the melee and ranged goals, with no goal flags, so it
 * never blocks another goal and none blocks it. One shot: it fires once and sets the cooldown. Abilities never pick a
 * target: they need the one the targeting goals gave. Checked every 10 ticks, cheapest first: cooldown, the NPC's own
 * fields (kind, switches, target, item use, sleep), then the ability's own checks.
 */
public class NpcAIRecruitAbility extends Goal {
	public static final int PRIORITY = 4;
	public static final int CHECK_TICKS = 10;

	private final NpcCombat npc;
	private RecruitAbility chosen;

	public NpcAIRecruitAbility(NpcCombat npc) {
		this.npc = npc;
		setFlags(EnumSet.noneOf(Goal.Flag.class));
	}

	/*
	 * the ability this NPC has now (its kind, fitting its class, while capital recruits are enabled), the ability's own
	 * switch on or not; with recruits switched off a recruit has no profile and no ability
	 */
	public static Optional<RecruitAbility> abilityOf(NpcCombat npc) {
		String kind = NpcRecruits.activeKind(npc);
		if (kind.isEmpty()) {
			return Optional.empty();
		}
		return RecruitAbilities.forKind(kind);
	}

	@Override
	public boolean canUse() {
		if (npc.level().isClientSide) {
			return false;
		}
		RecruitAbilityState state = npc.recruitAbilityState();
		if (state.cooldown > 0) {
			return false;
		}
		long now = npc.level().getGameTime();
		if (now < state.nextCheck) {
			return false;
		}
		state.nextCheck = now + CHECK_TICKS;
		return ready() != null;
	}

	/* the ability when everything but the cooldown and the 10-tick gate allows it now, else null (tests call it) */
	public RecruitAbility ready() {
		chosen = null;
		//AW's AI switch (wander off, npc_ai_debug_mode), as every NpcAI goal checks it; no goal flags, so no flag stop
		if (!npc.getIsAIEnabled()) {
			return null;
		}
		Optional<RecruitAbility> ability = abilityOf(npc);
		if (ability.isEmpty() || !RecruitAbilities.switchedOn(ability.get())) {
			return null;
		}
		LivingEntity target = npc.getTarget();
		if (target == null || !target.isAlive() || !npc.isHostileTowards(target)) {
			return null;
		}
		if (npc.isUsingItem() || npc.isSleeping() || !npc.isAlive()) {
			return null;
		}
		if (!ability.get().canUse(npc, target)) {
			return null;
		}
		chosen = ability.get();
		return chosen;
	}

	@Override
	public boolean canContinueToUse() {
		return false;
	}

	@Override
	public void start() {
		RecruitAbility ability = chosen;
		chosen = null;
		if (ability != null) {
			fire(npc, ability, npc.getTarget());
		}
	}

	/* use, and the cooldown even when use fails or the target is gone by now */
	public static void fire(NpcCombat npc, RecruitAbility ability, LivingEntity target) {
		try {
			if (target != null && target.isAlive()) {
				ability.use(npc, target);
			}
		}
		finally {
			npc.recruitAbilityState().cooldown = ability.cooldownTicks();
		}
	}
}
