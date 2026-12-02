package net.shadowmage.ancientwarfare.npc.recruit;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.pathfinder.Node;
import net.minecraft.world.level.pathfinder.Path;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.npc.config.AWNPCStatics;
import net.shadowmage.ancientwarfare.npc.entity.NpcCombat;

import java.util.function.Predicate;

/*
 * Warband: Charge. Fires at a target 5 to 14 blocks away, on the ground, not riding, the target within the home range,
 * and only while it walks to the target on a full path that ends within 2 blocks of it (walksTo; Charge searches no path
 * and starts no walk). For 60 ticks the Warband runs 40 % faster (the melee goal does the walking) and its first swing,
 * hit or miss, uses up the bonus: damage x1.30 and knockback +1 on that swing only. Nothing of it is saved.
 */
public final class ChargeAbility implements RecruitAbility {
	public static final ChargeAbility INSTANCE = new ChargeAbility();
	public static final ResourceLocation SPEED_ID = ResourceLocation.fromNamespaceAndPath(AncientWarfare.MOD_ID, "recruit_charge");
	public static final ResourceLocation HIT_ID = ResourceLocation.fromNamespaceAndPath(AncientWarfare.MOD_ID, "recruit_charge_hit");
	public static final double MIN_DISTANCE = 5D;
	public static final double MAX_DISTANCE = 14D;
	public static final double SPEED_BONUS = 0.40D;
	public static final double DAMAGE_BONUS = 0.30D;
	public static final double KNOCKBACK_BONUS = 1.0D;
	public static final int CHARGE_TICKS = 60;
	public static final double PATH_END_NEAR = 2D;

	private ChargeAbility() {}

	@Override
	public String id() {
		return "charge";
	}

	@Override
	public boolean enabled() {
		return AWNPCStatics.warbandChargeEnabled;
	}

	@Override
	public int cooldownTicks() {
		return AWNPCStatics.warbandChargeCooldown * 20;
	}

	@Override
	public boolean canUse(NpcCombat npc, LivingEntity target) {
		double distance = npc.distanceTo(target);
		if (distance < MIN_DISTANCE || distance > MAX_DISTANCE) {
			return false;
		}
		if (!npc.onGround() || npc.isPassenger()) {
			return false;
		}
		if (!npc.withinHomeRange(target)) {
			return false;
		}
		return walksTo(npc, target);
	}

	/*
	 * The NPC walks to the target now: its navigation runs a path that reaches its end (not a partial one) and that end is
	 * within 2 blocks of the target. Charge never starts a walk: it only speeds up the walk the combat AI is making.
	 */
	public static boolean walksTo(NpcCombat npc, LivingEntity target) {
		if (npc.getNavigation().isDone()) {
			return false;
		}
		Path path = npc.getNavigation().getPath();
		if (path == null || !path.canReach()) {
			return false;
		}
		Node end = path.getEndNode();
		return end != null && end.asBlockPos().distSqr(target.blockPosition()) <= PATH_END_NEAR * PATH_END_NEAR;
	}

	@Override
	public void use(NpcCombat npc, LivingEntity target) {
		AttributeInstance speed = npc.getAttribute(Attributes.MOVEMENT_SPEED);
		if (speed != null) {
			speed.removeModifier(SPEED_ID);
			speed.addTransientModifier(new AttributeModifier(SPEED_ID, SPEED_BONUS, AttributeModifier.Operation.ADD_MULTIPLIED_BASE));
		}
		RecruitAbilityState state = npc.recruitAbilityState();
		state.chargeTicks = CHARGE_TICKS;
		state.chargeHitPending = true;
		npc.level().playSound(null, npc.getX(), npc.getY(), npc.getZ(), SoundEvents.RAVAGER_ROAR, SoundSource.NEUTRAL, 0.3F, 1F);
	}

	/* server, every tick: counts a running charge down (cloud at the feet) and ends it at 0 */
	public static void tick(NpcCombat npc) {
		RecruitAbilityState state = npc.recruitAbilityState();
		if (state.chargeTicks <= 0) {
			return;
		}
		if (npc.level() instanceof ServerLevel level && state.chargeTicks % 2 == 0) {
			level.sendParticles(ParticleTypes.CLOUD, npc.getX(), npc.getY() + 0.1D, npc.getZ(), 1, 0.2D, 0D, 0.2D, 0D);
		}
		if (--state.chargeTicks <= 0) {
			end(npc);
		}
	}

	/* removes the speed and the pending first-hit bonus (end of the 60 ticks, death) */
	public static void end(NpcCombat npc) {
		RecruitAbilityState state = npc.recruitAbilityState();
		state.chargeTicks = 0;
		state.chargeHitPending = false;
		AttributeInstance speed = npc.getAttribute(Attributes.MOVEMENT_SPEED);
		if (speed != null) {
			speed.removeModifier(SPEED_ID);
		}
	}

	/*
	 * A swing (doHurtTarget): the first one of a charge, hit or miss, carries damage x1.30 and knockback +1 as transient
	 * modifiers put on around the swing and taken off after it; the bonus is then used up.
	 */
	public static boolean swing(NpcCombat npc, Entity target, Predicate<Entity> plainSwing) {
		RecruitAbilityState state = npc.recruitAbilityState();
		if (!state.chargeHitPending) {
			return plainSwing.test(target);
		}
		state.chargeHitPending = false;
		AttributeInstance damage = npc.getAttribute(Attributes.ATTACK_DAMAGE);
		AttributeInstance knockback = npc.getAttribute(Attributes.ATTACK_KNOCKBACK);
		try {
			if (damage != null) {
				damage.removeModifier(HIT_ID);
				damage.addTransientModifier(new AttributeModifier(HIT_ID, DAMAGE_BONUS, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
			}
			if (knockback != null) {
				knockback.removeModifier(HIT_ID);
				knockback.addTransientModifier(new AttributeModifier(HIT_ID, KNOCKBACK_BONUS, AttributeModifier.Operation.ADD_VALUE));
			}
			return plainSwing.test(target);
		}
		finally {
			if (damage != null) {
				damage.removeModifier(HIT_ID);
			}
			if (knockback != null) {
				knockback.removeModifier(HIT_ID);
			}
		}
	}
}
