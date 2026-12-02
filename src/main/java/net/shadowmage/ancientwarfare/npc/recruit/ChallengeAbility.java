package net.shadowmage.ancientwarfare.npc.recruit;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.TagKey;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.common.Tags;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.npc.config.AWNPCStatics;
import net.shadowmage.ancientwarfare.npc.entity.NpcCombat;
import net.shadowmage.ancientwarfare.npc.entity.NpcPlayerOwned;

import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/*
 * Knight: Challenge. Fires when at least 2 hostile mobs are within 8 blocks, or an ally within 8 blocks is below half
 * health. Mobs within 8 blocks that already target an ally switch their target to the Knight (at most 6, nearest
 * first; in sight, at most 4 blocks higher or lower, never bosses or the challenge_immune tag). Idle mobs are never
 * pulled, players never (they are not mobs). The Knight gets Resistance I for 10 seconds.
 */
public final class ChallengeAbility implements RecruitAbility {
	public static final ChallengeAbility INSTANCE = new ChallengeAbility();
	public static final double RANGE = 8D;
	public static final int MAX_PULLED = 6;
	public static final double MAX_HEIGHT_DIFFERENCE = 4D;
	public static final int RESISTANCE_TICKS = 200;
	public static final int MOBS_NEEDED = 2;
	/* entity types a pack wants left alone (empty here) */
	public static final TagKey<EntityType<?>> IMMUNE = TagKey.create(Registries.ENTITY_TYPE,
			ResourceLocation.fromNamespaceAndPath(AncientWarfare.MOD_ID, "challenge_immune"));

	private ChallengeAbility() {}

	@Override
	public String id() {
		return "challenge";
	}

	@Override
	public boolean enabled() {
		return AWNPCStatics.knightChallengeEnabled;
	}

	@Override
	public int cooldownTicks() {
		return AWNPCStatics.knightChallengeCooldown * 20;
	}

	/* the Knight's owner, or an owned NPC of the owner's side or a friend (not the Knight itself) */
	public static boolean isAlly(NpcCombat knight, Entity e) {
		if (e == null || e == knight) {
			return false;
		}
		if (e instanceof Player p) {
			return Objects.equals(p.getUUID(), knight.getOwner().getUUID());
		}
		return e instanceof NpcPlayerOwned && knight.getOwner().isOwnerOrSameTeamOrFriend(e);
	}

	@Override
	public boolean canUse(NpcCombat npc, LivingEntity target) {
		List<LivingEntity> near = npc.level().getEntitiesOfClass(LivingEntity.class, npc.getBoundingBox().inflate(RANGE),
				e -> e != npc && e.isAlive() && e.distanceToSqr(npc) <= RANGE * RANGE);
		int hostileMobs = 0;
		for (LivingEntity e : near) {
			if (e instanceof Mob && npc.isHostileTowards(e) && ++hostileMobs >= MOBS_NEEDED) {
				return true;
			}
		}
		for (LivingEntity e : near) {
			if (isAlly(npc, e) && e.getHealth() < e.getMaxHealth() / 2F) {
				return true;
			}
		}
		return false;
	}

	/* the mobs Challenge pulls now, nearest first, at most MAX_PULLED */
	public static List<Mob> pullable(NpcCombat npc) {
		return npc.level().getEntitiesOfClass(Mob.class, npc.getBoundingBox().inflate(RANGE),
						m -> m != npc && m.isAlive() && m.distanceToSqr(npc) <= RANGE * RANGE
								&& Math.abs(m.getY() - npc.getY()) <= MAX_HEIGHT_DIFFERENCE
								&& !m.getType().is(Tags.EntityTypes.BOSSES) && !m.getType().is(IMMUNE)
								&& isAlly(npc, m.getTarget()) && npc.isHostileTowards(m) && m.hasLineOfSight(npc))
				.stream().sorted(Comparator.comparingDouble(m -> m.distanceToSqr(npc))).limit(MAX_PULLED).toList();
	}

	@Override
	public void use(NpcCombat npc, LivingEntity target) {
		List<Mob> pulled = pullable(npc);
		npc.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, RESISTANCE_TICKS, 0));
		npc.level().playSound(null, npc.getX(), npc.getY(), npc.getZ(), SoundEvents.RAID_HORN, SoundSource.NEUTRAL, 0.3F, 1F);
		ServerLevel level = npc.level() instanceof ServerLevel s ? s : null;
		for (Mob m : pulled) {
			m.setTarget(npc);
			if (level != null) {
				level.sendParticles(ParticleTypes.ANGRY_VILLAGER, m.getX(), m.getEyeY() + 0.5D, m.getZ(), 3, 0.3D, 0.2D, 0.3D, 0D);
			}
		}
	}
}
