package net.shadowmage.ancientwarfare.npc.recruit;

import net.minecraft.core.Holder;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.shadowmage.ancientwarfare.npc.config.AWNPCStatics;
import net.shadowmage.ancientwarfare.npc.entity.NpcCombat;
import net.shadowmage.ancientwarfare.npc.entity.RecruitPotion;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/*
 * Wizard: Hex. At a target within 16 blocks in sight, with no ally within 2 blocks of it, the Wizard throws a splash
 * potion as a witch does: Slowness at 8+ blocks unless already slowed, else Poison at 8+ health unless poisoned or
 * immune to poison (the undead), else Weakness. The potion affects only what RecruitFilter allows for the Wizard's
 * side. With or without a bow. The witch's throw (speed 0.75) carries about 9 blocks and overshoots near targets;
 * the Wizard throws at the speed that brings the potion down at the target. A target whose feet are above the throw
 * (a flier, a mob on a ledge) gets a fast, nearly straight throw solved to pass through the middle of its body; if
 * that potion misses the body it bursts where it passes nearest, when that is within a block of it.
 * With one of its own side (RecruitFilter.ownSide: its owner and team, their NPCs, villagers, golems...) in the path of
 * the throw the Wizard does not throw: the ability stays ready and is tried again at the next check.
 */
public final class HexAbility implements RecruitAbility {
	public static final HexAbility INSTANCE = new HexAbility();
	public static final double RANGE = 16D;
	public static final double ALLY_CLEARANCE = 2D;
	/* the spread of a throw (Projectile.shoot's inaccuracy); the witch's 8 lands up to 4 blocks short at 15 */
	public static final float INACCURACY = 4.0F;
	/* the start speed of a throw at a target above (the arc's search tops out at 2) */
	public static final float DIRECT_SPEED = 1.5F;
	/* a projectile hits an entity whose box, grown by this, its path crosses (ProjectileUtil) */
	public static final double PATH_MARGIN = 0.3D;

	private HexAbility() {}

	@Override
	public String id() {
		return "hex";
	}

	@Override
	public boolean enabled() {
		return AWNPCStatics.wizardHexEnabled;
	}

	@Override
	public int cooldownTicks() {
		return AWNPCStatics.wizardHexCooldown * 20;
	}

	@Override
	public double rangedReach() {
		return RANGE;
	}

	@Override
	public boolean canUse(NpcCombat npc, LivingEntity target) {
		//a player while PvP is off would be spared by the filter anyway: keep the cooldown
		if (RecruitFilter.pvpOffFor(target)) {
			return false;
		}
		if (npc.distanceToSqr(target) > RANGE * RANGE) {
			return false;
		}
		if (allyNear(npc, target, ALLY_CLEARANCE)) {
			return false;
		}
		if (!npc.hasLineOfSight(target)) {
			return false;
		}
		//one of its own side in the potion's path: wait, ready, for the next check (not one line spent on a friend)
		return !sideInPath(npc, target);
	}

	/* an ally (ChallengeAbility.isAlly) within this distance of the target */
	public static boolean allyNear(NpcCombat npc, LivingEntity target, double distance) {
		return !npc.level().getEntitiesOfClass(LivingEntity.class, target.getBoundingBox().inflate(distance),
				e -> e.distanceToSqr(target) <= distance * distance && ChallengeAbility.isAlly(npc, e)).isEmpty();
	}

	/* the potion for this target, by its horizontal distance (the priest's order, Weakness last) */
	public static Holder<Potion> choose(LivingEntity target, double horizontal) {
		if (horizontal >= 8D && !target.hasEffect(MobEffects.MOVEMENT_SLOWDOWN)) {
			return Potions.SLOWNESS;
		}
		if (target.getHealth() >= 8F && !target.hasEffect(MobEffects.POISON) && target.canBeAffected(new MobEffectInstance(MobEffects.POISON, 900))) {
			return Potions.POISON;
		}
		return Potions.WEAKNESS;
	}

	/*
	 * The speed for a potion aimed along (horizontal, aimY) from startHeight above the target's feet: of the speeds 0.2
	 * to 2 (steps of 0.01), the one whose potion comes down nearest the target. The witch's fixed 0.75 carries about 9
	 * blocks and overshoots near targets with this arc.
	 * The flight is a thrown potion's: move, then drag 0.99, then gravity 0.05, every tick.
	 */
	public static float throwSpeed(double horizontal, double aimY, double startHeight) {
		double length = Math.sqrt(horizontal * horizontal + aimY * aimY);
		if (length < 1.0E-4D) {
			return 0.75F;
		}
		float best = 0.75F;
		double bestMiss = Double.MAX_VALUE;
		for (int step = 20; step <= 200; step++) {
			float speed = step * 0.01F;
			double miss = Math.abs(landingDistance(horizontal / length * speed, aimY / length * speed, startHeight) - horizontal);
			if (miss < bestMiss) {
				bestMiss = miss;
				best = speed;
			}
		}
		return best;
	}

	/*
	 * how far a thrown potion with this start speed flies before it is back at the target's feet level: the point where
	 * its last step crosses that level (the step itself would put it up to a step beyond, and the potion bursts there)
	 */
	static double landingDistance(double vx, double vy, double height) {
		double x = 0D;
		double y = height;
		for (int tick = 0; tick < 200; tick++) {
			x += vx;
			y += vy;
			if (y <= 0D && vy < 0D) {
				return x - vx * (y / vy);
			}
			vx *= 0.99D;
			vy = vy * 0.99D - 0.05D;
		}
		return x;
	}

	/*
	 * The height to aim at, along a horizontal distance, so that a potion thrown at DIRECT_SPEED passes through height
	 * "bodyY" (relative to the start) when it is that far out: the aim is raised by what the flight drops, a few times.
	 */
	public static double directAimY(double horizontal, double bodyY) {
		if (horizontal < 1.0E-4D) {
			return bodyY;
		}
		double aim = bodyY;
		for (int round = 0; round < 8; round++) {
			double length = Math.sqrt(horizontal * horizontal + aim * aim);
			double reached = heightAt(horizontal / length * DIRECT_SPEED, aim / length * DIRECT_SPEED, horizontal);
			if (Double.isNaN(reached)) {
				break;
			}
			aim += bodyY - reached;
		}
		return aim;
	}

	/* the height of a thrown potion (same steps as landingDistance, from 0) when it is "horizontal" out; NaN if never */
	static double heightAt(double vx, double vy, double horizontal) {
		double x = 0D;
		double y = 0D;
		for (int tick = 0; tick < 200; tick++) {
			if (x + vx >= horizontal) {
				return y + vy * ((horizontal - x) / vx);
			}
			x += vx;
			y += vy;
			vx *= 0.99D;
			vy = vy * 0.99D - 0.05D;
		}
		return Double.NaN;
	}

	@Override
	public void use(NpcCombat npc, LivingEntity target) {
		throwAt(npc, target, INACCURACY);
	}

	/* the aim of a throw from startY (the potion's start height) without spread: direction, speed, and whether it is the throw upwards */
	private record Aim(double x, double y, double z, float speed, boolean above) {}

	private static Aim aim(NpcCombat npc, LivingEntity target, double startY) {
		double dy = target.getY() + target.getEyeHeight() - 1.1D;
		double dx = target.getX() + target.getDeltaMovement().x - npc.getX();
		double dz = target.getZ() + target.getDeltaMovement().z - npc.getZ();
		double horizontal = Math.sqrt(dx * dx + dz * dz);
		double startHeight = startY - target.getY();
		if (startHeight >= 0D) {
			//the target's feet are at or below the throw: the arc that comes down at its feet
			double aimY = dy - npc.getY() + horizontal * 0.2D;
			return new Aim(dx, aimY, dz, throwSpeed(horizontal, aimY, startHeight), false);
		}
		//above: the arc search has no landing to find, so throw straight at the middle of the body
		if (horizontal < 1.0E-4D) {
			return new Aim(0D, 1D, 0D, DIRECT_SPEED, true);
		}
		double up = directAimY(horizontal, target.getY() + target.getBbHeight() / 2D - startY);
		return new Aim(dx, up, dz, DIRECT_SPEED, true);
	}

	/* one Hex throw at the target with this spread (Projectile.shoot's inaccuracy); returns the potion */
	public static RecruitPotion throwAt(NpcCombat npc, LivingEntity target, float inaccuracy) {
		double dx = target.getX() + target.getDeltaMovement().x - npc.getX();
		double dz = target.getZ() + target.getDeltaMovement().z - npc.getZ();
		RecruitPotion potion = new RecruitPotion(npc.level(), npc, PotionContents.createItemStack(Items.SPLASH_POTION, choose(target, Math.sqrt(dx * dx + dz * dz))),
				RecruitFilter.Side.of(npc));
		potion.setXRot(potion.getXRot() + 20F);
		Aim aim = aim(npc, target, potion.getY());
		potion.shoot(aim.x(), aim.y(), aim.z(), aim.speed(), inaccuracy);
		if (aim.above()) {
			potion.burstNear(target);
		}
		npc.level().playSound(null, npc.getX(), npc.getY(), npc.getZ(), SoundEvents.WITCH_THROW, npc.getSoundSource(), 1.0F, 0.8F + npc.getRandom().nextFloat() * 0.4F);
		npc.level().addFreshEntity(potion);
		return potion;
	}

	/*
	 * True when one of the Wizard's own side (RecruitFilter.ownSide) stands in the path of a throw at the target: the
	 * flight without spread (pathPoints) against each such entity's box grown by PATH_MARGIN. The Wizard then waits
	 * instead of throwing the potion into it. Merely not a target (a cow, an armour stand) does not count.
	 */
	public static boolean sideInPath(NpcCombat npc, LivingEntity target) {
		RecruitFilter.Side side = RecruitFilter.Side.of(npc);
		return onPath(npc, target, pathPoints(npc, target), e -> RecruitFilter.ownSide(side, e));
	}

	/*
	 * The flight of a throw at the target without spread, as throwAt starts it (eye less 0.1, the same aim and speed;
	 * move, then drag 0.99, then gravity 0.05 each tick), until it reaches the target's box grown by PATH_MARGIN or the
	 * target's horizontal distance (straight up: the middle of its body). The first point is the start.
	 */
	public static List<Vec3> pathPoints(NpcCombat npc, LivingEntity target) {
		Vec3 start = new Vec3(npc.getX(), npc.getEyeY() - 0.1D, npc.getZ());
		Aim aim = aim(npc, target, start.y);
		Vec3 v = new Vec3(aim.x(), aim.y(), aim.z()).normalize().scale(aim.speed());
		double horizontal = Math.hypot(target.getX() - start.x, target.getZ() - start.z);
		double middle = target.getY() + target.getBbHeight() / 2D;
		AABB body = target.getBoundingBox().inflate(PATH_MARGIN);
		List<Vec3> points = new ArrayList<>();
		points.add(start);
		Vec3 at = start;
		for (int tick = 0; tick < 100; tick++) {
			Vec3 next = at.add(v);
			points.add(next);
			if (body.contains(next) || body.clip(at, next).isPresent()) {
				break;
			}
			double out = Math.hypot(next.x - start.x, next.z - start.z);
			if (horizontal < 1.0E-4D ? next.y >= middle : out >= horizontal) {
				break;
			}
			at = next;
			v = new Vec3(v.x * 0.99D, v.y * 0.99D - 0.05D, v.z * 0.99D);
		}
		return points;
	}

	/*
	 * An entity that a projectile can hit and "blocks" accepts, on the path through these points (boxes grown by
	 * PATH_MARGIN). The target's mount and riders and the Wizard's own never count (a projectile leaves its thrower's
	 * vehicle alone, and a mounted target's mount is where the potion is meant to burst).
	 */
	public static boolean onPath(NpcCombat npc, LivingEntity target, List<Vec3> points, Predicate<Entity> blocks) {
		AABB area = new AABB(points.get(0), points.get(0));
		for (Vec3 point : points) {
			area = area.minmax(new AABB(point, point));
		}
		Entity targetRoot = target.getRootVehicle();
		Entity ownRoot = npc.getRootVehicle();
		List<Entity> near = npc.level().getEntities(npc, area.inflate(PATH_MARGIN + 1D),
				e -> e != target && e.canBeHitByProjectile() && e.getRootVehicle() != targetRoot && e.getRootVehicle() != ownRoot && blocks.test(e));
		for (Entity e : near) {
			AABB box = e.getBoundingBox().inflate(PATH_MARGIN);
			for (int i = 0; i + 1 < points.size(); i++) {
				if (box.contains(points.get(i)) || box.clip(points.get(i), points.get(i + 1)).isPresent()) {
					return true;
				}
			}
		}
		return false;
	}
}
