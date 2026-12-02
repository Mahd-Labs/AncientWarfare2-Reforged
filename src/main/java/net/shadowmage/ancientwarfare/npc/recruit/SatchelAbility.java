package net.shadowmage.ancientwarfare.npc.recruit;

import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.shadowmage.ancientwarfare.npc.config.AWNPCStatics;
import net.shadowmage.ancientwarfare.npc.entity.NpcCombat;
import net.shadowmage.ancientwarfare.npc.entity.SatchelCharge;
import net.shadowmage.ancientwarfare.npc.xmod.NpcXmod;

/*
 * Sapper: Satchel charge. At a target 5 to 16 blocks away with no ally within 4 blocks of it, not while riding an AW
 * vehicle, the Sapper throws a satchel charge (SatchelCharge) in an arc solved to come down at the target's feet.
 */
public final class SatchelAbility implements RecruitAbility {
	public static final SatchelAbility INSTANCE = new SatchelAbility();
	public static final double MIN_DISTANCE = 5D;
	public static final double MAX_DISTANCE = 16D;
	public static final double ALLY_CLEARANCE = 4D;

	private SatchelAbility() {}

	@Override
	public String id() {
		return "satchel";
	}

	@Override
	public boolean enabled() {
		return AWNPCStatics.sapperChargeEnabled;
	}

	@Override
	public int cooldownTicks() {
		return AWNPCStatics.sapperChargeCooldown * 20;
	}

	@Override
	public boolean canUse(NpcCombat npc, LivingEntity target) {
		//a player while PvP is off would be spared by the filter anyway: keep the cooldown
		if (RecruitFilter.pvpOffFor(target)) {
			return false;
		}
		double distance = npc.distanceTo(target);
		if (distance < MIN_DISTANCE || distance > MAX_DISTANCE) {
			return false;
		}
		if (npc.getVehicle() != null && NpcXmod.vehicle().asVehicle(npc.getVehicle()) != null) {
			return false;
		}
		if (HexAbility.allyNear(npc, target, ALLY_CLEARANCE)) {
			return false;
		}
		//a target behind a wall: no throw into the wall
		return npc.getSensing().hasLineOfSight(target);
	}

	@Override
	public void use(NpcCombat npc, LivingEntity target) {
		SatchelCharge satchel = new SatchelCharge(npc.level(), npc);
		Vec3 v = throwVelocity(satchel.position(), target.position(), satchel.getGravity());
		satchel.shoot(v.x, v.y, v.z, (float) v.length(), 0F);
		npc.level().playSound(null, npc.getX(), npc.getY(), npc.getZ(), SoundEvents.SNOWBALL_THROW, SoundSource.NEUTRAL, 1.0F, 0.6F);
		npc.level().addFreshEntity(satchel);
	}

	/*
	 * The start velocity that lands a thrown projectile at "to" (the target's feet) after flightTicks, solved for the
	 * projectile's own steps (each tick: move, then x0.99 drag, then minus gravity), so the satchel comes down at the
	 * target instead of flying on past it.
	 */
	public static Vec3 throwVelocity(Vec3 from, Vec3 to, double gravity) {
		double dx = to.x - from.x, dz = to.z - from.z, dy = to.y - from.y;
		double horizontal = Math.sqrt(dx * dx + dz * dz);
		int ticks = flightTicks(horizontal);
		double sum = 0D, gravitySum = 0D, drag = 1D;
		for (int k = 0; k < ticks; k++) {
			gravitySum += sum; //S(k): the drag sum before step k, for the gravity taken off before that step
			sum += drag;
			drag *= DRAG;
		}
		double h = horizontal / sum;
		double vy = (dy + gravity * gravitySum) / sum;
		return horizontal < 1e-6 ? new Vec3(0D, vy, 0D) : new Vec3(dx / horizontal * h, vy, dz / horizontal * h);
	}

	/* ticks in the air: a high lob near, a flatter one far (6 blocks: 15 ticks, 16 blocks: 27) */
	public static int flightTicks(double horizontal) {
		return 8 + (int) Math.round(horizontal * 1.2D);
	}

	private static final double DRAG = 0.99D;
}
