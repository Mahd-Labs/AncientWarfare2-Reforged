package net.shadowmage.ancientwarfare.npc.entity;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.projectile.ThrowableItemProjectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.shadowmage.ancientwarfare.npc.config.AWNPCStatics;
import net.shadowmage.ancientwarfare.npc.init.AWNPCEntities;
import net.shadowmage.ancientwarfare.npc.init.AWNPCItems;
import net.shadowmage.ancientwarfare.npc.recruit.RecruitFilter;
import net.shadowmage.ancientwarfare.npc.recruit.SatchelBlast;

import javax.annotation.Nullable;

/*
 * The Sapper's satchel charge. Thrown like a snowball; where it hits a block or an entity it stops (hurting nothing)
 * and lies for 30 ticks with a hissing fuse, then explodes (SatchelBlast) for the side recorded at the throw, also
 * if the Sapper is gone by then. Never saved: an unloaded satchel is gone without a blast. A satchel still around more
 * than 130 ticks after its throw (its chunk stopped ticking entities for a while) is discarded without a blast.
 */
public class SatchelCharge extends ThrowableItemProjectile {
	public static final int FUSE_TICKS = 30;
	public static final int LIFETIME_TICKS = FUSE_TICKS + 100;
	private static final EntityDataAccessor<Boolean> LYING = SynchedEntityData.defineId(SatchelCharge.class, EntityDataSerializers.BOOLEAN);

	@Nullable
	private RecruitFilter.Side side;
	private long thrownAt;
	private int fuse = -1;

	public SatchelCharge(EntityType<? extends SatchelCharge> type, Level level) {
		super(type, level);
	}

	public SatchelCharge(Level level, NpcCombat sapper) {
		super(AWNPCEntities.SATCHEL_CHARGE.get(), sapper, level);
		side = RecruitFilter.Side.of(sapper);
		thrownAt = level.getGameTime();
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(LYING, false);
	}

	@Override
	protected Item getDefaultItem() {
		return AWNPCItems.SATCHEL_CHARGE.get();
	}

	@Override
	public boolean shouldBeSaved() {
		return false;
	}

	public boolean isLying() {
		return entityData.get(LYING);
	}

	public int fuse() {
		return fuse;
	}

	public long thrownAt() {
		return thrownAt;
	}

	/* tests: as if thrown at this game time */
	public void setThrownAt(long time) {
		thrownAt = time;
	}

	@Nullable
	public RecruitFilter.Side side() {
		return side;
	}

	@Override
	public void tick() {
		if (!level().isClientSide && (side == null || level().getGameTime() > thrownAt + LIFETIME_TICKS)) {
			discard(); //no side (not from a throw) or held back too long: gone without a blast
			return;
		}
		if (!isLying()) {
			super.tick();
			return;
		}
		baseTick();
		if (level() instanceof ServerLevel server) {
			if (fuse % 4 == 0) {
				server.sendParticles(ParticleTypes.SMOKE, getX(), getY() + 0.2D, getZ(), 2, 0.05D, 0.05D, 0.05D, 0.01D);
			}
			if (--fuse <= 0) {
				explode();
				discard();
			}
		}
	}

	@Override
	protected void onHitEntity(EntityHitResult result) {
		//it hurts nothing it hits
	}

	@Override
	protected void onHit(HitResult result) {
		super.onHit(result);
		if (!level().isClientSide && !isLying()) {
			Vec3 at = result.getLocation();
			if (result instanceof BlockHitResult block) {
				at = at.add(Vec3.atLowerCornerOf(block.getDirection().getNormal()).scale(0.1D));
			}
			lie(at);
		}
	}

	/* stops where it is and lights the fuse */
	public void lie(Vec3 at) {
		setPos(at.x, at.y, at.z);
		setDeltaMovement(Vec3.ZERO);
		setNoGravity(true);
		entityData.set(LYING, true);
		fuse = FUSE_TICKS;
		level().playSound(null, getX(), getY(), getZ(), SoundEvents.TNT_PRIMED, SoundSource.NEUTRAL, 0.5F, 1F);
	}

	/* the blast: power, fire and block breaking from the config, entities through the recorded side */
	public void explode() {
		if (side == null) {
			return;
		}
		boolean breaks = AWNPCStatics.sapperChargeBreaksBlocks;
		//fire only where blocks may break, and like a mob's (a ghast's fireball): not with the gamerule mobGriefing off
		boolean fire = AWNPCStatics.sapperChargeFire && breaks && net.neoforged.neoforge.event.EventHooks.canEntityGrief(level(), this);
		level().explode(this, damageSources().explosion(this, getOwner()), new SatchelBlast(side, level(), breaks), getX(), getY(), getZ(),
				(float) AWNPCStatics.sapperChargePower, fire, breaks ? Level.ExplosionInteraction.MOB : Level.ExplosionInteraction.NONE);
	}
}
