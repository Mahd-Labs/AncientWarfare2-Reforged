package net.shadowmage.ancientwarfare.npc.compat.epicfight;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ProjectileWeaponItem;
import net.shadowmage.ancientwarfare.npc.config.AWNPCStatics;
import net.shadowmage.ancientwarfare.npc.entity.NpcBase;
import yesman.epicfight.api.animation.Animator;
import yesman.epicfight.api.utils.AttackResult;
import yesman.epicfight.world.capabilities.entitypatch.Factions;
import yesman.epicfight.world.capabilities.entitypatch.HumanoidMobPatch;
import yesman.epicfight.world.damagesource.EpicFightDamageSource;
import yesman.epicfight.world.entity.ai.goal.AnimatedAttackGoal;
import yesman.epicfight.world.entity.ai.goal.CombatBehaviors;

/*
 * Epic Fight patch of a melee combat NPC. Epic Fight's attack goal (priority 0, no goal flags) is the only Epic Fight
 * goal it adds: no TargetChasingGoal, so our melee goal keeps walking to the target within our leash, and our
 * follow, guard, patrol, food and move-home goals keep their priorities. Our melee goal stops at Epic Fight's reach
 * and skips its own swing while this goal is present (NpcBase.externalMeleeSwing).
 * - Bow or crossbow in the main hand: no Epic Fight goal; our ranged goal shoots as before.
 * - Riding (horse or anything else): no Epic Fight goal (setAIAsMounted does nothing); our goals fight as before.
 * - Experience: npc_xp_from_attack for every Epic Fight hit on the NPC's current target (our melee goal granted it
 *   once per swing; an Epic Fight combo with several hits gives it once per hit).
 * - Epic Fight faction NEUTRAL for all: Epic Fight makes patched NEUTRAL mobs other than the current target immune to
 *   the swing (sweeps do not hit bystanders of that faction).
 */
public class EpicFightNpcPatch extends HumanoidMobPatch<NpcBase> {
	public EpicFightNpcPatch(NpcBase npc) {
		super(npc, Factions.NEUTRAL);
	}

	/* Epic Fight re-runs this on joining the world and on every held-item change; it removes its attack goal first */
	@Override
	protected void initAI() {
		this.original.setExternalMeleeSwing(false);
		super.initAI();
	}

	@Override
	public void onMount(boolean isMountOrDismount, Entity ridingEntity) {
		this.original.setExternalMeleeSwing(false);
		super.onMount(isMountOrDismount, ridingEntity);
	}

	@Override
	public void setAIAsInfantry(boolean holdingRangedWeapon) {
		if (holdingRangedWeapon || this.original.getMainHandItem().getItem() instanceof ProjectileWeaponItem || this.original.isBow(this.original.getMainHandItem().getItem())) {
			return;
		}
		CombatBehaviors.Builder<HumanoidMobPatch<?>> builder = this.getHoldingItemWeaponMotionBuilder();
		if (builder != null) {
			this.original.goalSelector.addGoal(0, new AnimatedAttackGoal<>(this, builder.build(this)));
			this.original.setExternalMeleeSwing(true);
		}
	}

	@Override
	public void setAIAsMounted(Entity ridingEntity) {
		//no Epic Fight mounted behaviour: our riding and attack goals stay in charge
	}

	@Override
	public void initAnimator(Animator animator) {
		super.initAnimator(animator);
		this.commonAggresiveMobAnimatorInit(animator);
	}

	@Override
	public void updateMotion(boolean considerInaction) {
		this.commonAggressiveMobUpdateMotion(considerInaction);
	}

	@Override
	public AttackResult attack(EpicFightDamageSource damageSource, Entity target, InteractionHand hand) {
		AttackResult result = super.attack(damageSource, target, hand);
		if (!this.original.level().isClientSide && target != null && target == this.original.getTarget()) {
			this.original.addExperience(AWNPCStatics.npcXpFromAttack);
		}
		return result;
	}
}
