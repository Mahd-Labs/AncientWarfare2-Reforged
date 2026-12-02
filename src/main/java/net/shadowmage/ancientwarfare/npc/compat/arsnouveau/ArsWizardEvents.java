package net.shadowmage.ancientwarfare.npc.compat.arsnouveau;

import com.hollingsworth.arsnouveau.api.event.EffectResolveEvent;
import com.hollingsworth.arsnouveau.api.event.SpellDamageEvent;
import com.hollingsworth.arsnouveau.api.spell.SpellContext;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.bus.api.SubscribeEvent;
import net.shadowmage.ancientwarfare.npc.ai.owned.NpcAIRecruitAbility;
import net.shadowmage.ancientwarfare.npc.entity.NpcCombat;
import net.shadowmage.ancientwarfare.npc.recruit.RecruitFilter;

import javax.annotation.Nullable;

/*
 * The Wizard's Ars spells hurt only what RecruitFilter lets its side hurt, never touch a block, and count as the
 * Wizard's own attack (Ars's damage type, the Wizard as attacker). A spell's effect is stopped where it resolves
 * (stopping the projectile's hit instead lets it fly on through the friend to whatever is behind). A spell from a
 * Wizard that is dead or gone by then does nothing.
 */
public final class ArsWizardEvents {
	/* effects stopped: on any hit, and on a block (tests read them) */
	public static volatile int stopped;
	public static volatile int blockHitsStopped;
	/* the damage type of the last spell damage a Wizard dealt (tests read it) */
	public static volatile String lastDamageType = "";

	private ArsWizardEvents() {}

	/* the Wizard behind this spell, when it is a recruit whose ability is the Ars one; else null */
	@Nullable
	static NpcCombat wizardOf(@Nullable LivingEntity shooter, @Nullable SpellContext context) {
		LivingEntity caster = shooter != null ? shooter : context == null ? null : context.getUnwrappedCaster();
		if (caster instanceof NpcCombat npc && NpcAIRecruitAbility.abilityOf(npc).orElse(null) == ArsWizardAbility.INSTANCE) {
			return npc;
		}
		return null;
	}

	/* whether a spell of this Wizard may act on this hit */
	static boolean allowed(NpcCombat npc, @Nullable HitResult hit) {
		if (npc.isRemoved() || !npc.isAlive()) {
			return false;
		}
		if (hit instanceof EntityHitResult ehr) {
			return allowed(npc, ehr.getEntity());
		}
		//never a block
		return hit != null && !(hit instanceof BlockHitResult) && hit.getType() != HitResult.Type.BLOCK;
	}

	static boolean allowed(NpcCombat npc, @Nullable Entity target) {
		if (npc.isRemoved() || !npc.isAlive() || target == null) {
			return false;
		}
		return target == npc || RecruitFilter.hits(RecruitFilter.Side.of(npc), target);
	}

	@SubscribeEvent
	public static void onEffectResolve(EffectResolveEvent.Pre event) {
		NpcCombat npc = wizardOf(event.shooter, event.context);
		if (npc != null && !allowed(npc, event.rayTraceResult)) {
			event.setCanceled(true);
			stopped++;
			if (event.rayTraceResult != null && event.rayTraceResult.getType() == HitResult.Type.BLOCK) {
				blockHitsStopped++;
			}
		}
	}

	@SubscribeEvent
	public static void onSpellDamage(SpellDamageEvent.Pre event) {
		NpcCombat npc = wizardOf(event.caster, event.context);
		if (npc == null) {
			return;
		}
		if (!allowed(npc, event.target)) {
			event.setCanceled(true);
			stopped++;
			return;
		}
		//Ars's own damage type (magic, armour and dragon rules stay), with the Wizard as the attacker instead of Ars's fake player
		event.damageSource = new DamageSource(event.damageSource.typeHolder(), npc);
		lastDamageType = event.damageSource.typeHolder().unwrapKey().map(k -> k.location().toString()).orElse("");
	}
}
