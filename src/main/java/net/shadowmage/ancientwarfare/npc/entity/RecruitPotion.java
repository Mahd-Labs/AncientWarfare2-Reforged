package net.shadowmage.ancientwarfare.npc.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.shadowmage.ancientwarfare.npc.recruit.RecruitFilter;

/*
 * The Wizard's Hex potion: a splash potion whose effects reach only what RecruitFilter allows for the side recorded at
 * the throw, also after the Wizard died or unloaded. Not saved: on reload it would come back as a plain potion.
 * Thrown at a target above the thrower, a potion that passes the target's box within NEAR_MISS blocks without hitting
 * it bursts at the point of its path nearest the target (with nothing solid between), so a slight miss of a flier
 * still splashes it; the effect is scaled by distance as for any splash that is not a direct hit.
 */
public class RecruitPotion extends NoFriendlyFirePotion {
	public static final double NEAR_MISS = 1.0D;
	private final RecruitFilter.Side side;
	@javax.annotation.Nullable
	private LivingEntity nearTarget;

	public RecruitPotion(Level level, LivingEntity thrower, ItemStack potion, RecruitFilter.Side side) {
		super(level, thrower, potion);
		this.side = side;
	}

	/* burst when passing within NEAR_MISS of this target (a target in the air) */
	public void burstNear(LivingEntity target) {
		nearTarget = target;
	}

	@Override
	public void tick() {
		if (!level().isClientSide && nearTarget != null) {
			if (!nearTarget.isAlive() || nearTarget.level() != level()) {
				nearTarget = null;
			} else {
				Vec3 from = position();
				Vec3 to = from.add(getDeltaMovement());
				AABB body = nearTarget.getBoundingBox();
				AABB near = body.inflate(NEAR_MISS);
				//a direct hit this tick is left to the projectile's own check; burst only as the path leaves the near box
				boolean direct = body.inflate(0.3D).contains(from) || body.inflate(0.3D).clip(from, to).isPresent();
				boolean passes = near.contains(from) || near.clip(from, to).isPresent();
				if (!direct && passes && !near.contains(to)) {
					Vec3 at = nearestOnPath(from, to, body.getCenter());
					if (level().clip(new ClipContext(from, at, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this)).getType() == HitResult.Type.MISS) {
						setPos(at.x, at.y, at.z);
						onHit(BlockHitResult.miss(at, Direction.UP, BlockPos.containing(at)));
						return;
					}
				}
			}
		}
		super.tick();
	}

	private static Vec3 nearestOnPath(Vec3 from, Vec3 to, Vec3 point) {
		Vec3 step = to.subtract(from);
		double length = step.lengthSqr();
		double t = length < 1.0E-9D ? 0D : Math.max(0D, Math.min(1D, point.subtract(from).dot(step) / length));
		return from.add(step.scale(t));
	}

	public RecruitFilter.Side side() {
		return side;
	}

	@Override
	protected boolean canApplyToEntity(LivingEntity entity) {
		return entity.isAffectedByPotions() && RecruitFilter.hits(side, entity);
	}

	@Override
	public boolean shouldBeSaved() {
		return false;
	}
}
