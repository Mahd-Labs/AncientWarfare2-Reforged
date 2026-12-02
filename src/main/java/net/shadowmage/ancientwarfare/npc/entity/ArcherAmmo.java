package net.shadowmage.ancientwarfare.npc.entity;

import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.item.ArrowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ProjectileWeaponItem;
import net.minecraft.world.item.alchemy.PotionContents;
import net.shadowmage.ancientwarfare.npc.config.AWNPCStatics;

import java.util.ArrayList;
import java.util.List;

/*
 * Owned archers' arrows: a counter of plain arrows (the quiver, filled at an armoury) and real arrows in the off hand.
 * A shot with a real arrow uses it up, wears the bow and comes 35 ticks after the last; with none the archer shoots a
 * free plain arrow, the bow does not wear, and the next shot waits npc_unsupplied_archer_delay ticks. Faction archers
 * keep RangeAttackHelper.
 */
public final class ArcherAmmo {
	public static final int ARROW_SHOT_DELAY = 35;
	public static final int QUIVER_PER_TIER = 64;

	private ArcherAmmo() {
	}

	/* quiver capacity at a tier: 64 / 128 / 192 / 256 */
	public static int capacity(int tier) {
		return QUIVER_PER_TIER * Math.max(1, Math.min(4, tier));
	}

	/* an owned archer: the arrows, the quiver and the restock are about these */
	public static boolean isArcher(NpcBase npc) {
		return npc instanceof NpcCombat && "archer".equals(npc.getNpcSubType());
	}

	/* a plain arrow: Items.ARROW with no components of its own (the only kind the quiver holds) */
	public static boolean isPlain(ItemStack stack) {
		return stack.is(Items.ARROW) && stack.getComponentsPatch().isEmpty();
	}

	/* a special arrow: an ArrowItem in #minecraft:arrows that is not Items.ARROW */
	public static boolean isSpecial(ItemStack stack) {
		return !stack.isEmpty() && !stack.is(Items.ARROW) && stack.getItem() instanceof ArrowItem && stack.is(ItemTags.ARROWS);
	}

	/* any arrow an archer can shoot from its off hand (plain arrows too) */
	public static boolean isArrow(ItemStack stack) {
		return !stack.isEmpty() && stack.getItem() instanceof ArrowItem && stack.is(ItemTags.ARROWS);
	}

	/* the effects an arrow gives its target (tipped: its potion's; spectral: Glowing); empty for others */
	public static List<Holder<MobEffect>> effectsOf(ItemStack arrow) {
		List<Holder<MobEffect>> effects = new ArrayList<>();
		if (arrow.is(Items.SPECTRAL_ARROW)) {
			effects.add(MobEffects.GLOWING);
		}
		PotionContents potion = arrow.get(DataComponents.POTION_CONTENTS);
		if (potion != null) {
			potion.getAllEffects().forEach(e -> effects.add(e.getEffect()));
		}
		return effects;
	}

	/* the target has every effect this arrow would give (an arrow without effects: never) */
	static boolean targetHasEffect(LivingEntity target, ItemStack arrow) {
		List<Holder<MobEffect>> effects = effectsOf(arrow);
		if (effects.isEmpty()) {
			return false;
		}
		for (Holder<MobEffect> effect : effects) {
			if (!target.hasEffect(effect)) {
				return false;
			}
		}
		return true;
	}

	public enum Source {OFF_HAND, QUIVER, FREE}

	/*
	 * What the next shot at this target uses: a special arrow from the off hand when the target does not already have its
	 * effect; else a plain arrow from the quiver; else a plain arrow from the off hand; else a free shot.
	 */
	public static Source next(NpcCombat npc, LivingEntity target) {
		ItemStack off = npc.getOffhandItem();
		if (isSpecial(off) && !targetHasEffect(target, off)) {
			return Source.OFF_HAND;
		}
		if (npc.getQuiver() > 0) {
			return Source.QUIVER;
		}
		if (isArrow(off) && off.is(Items.ARROW)) {
			return Source.OFF_HAND;
		}
		return Source.FREE;
	}

	/* the delay after a shot from this source */
	public static int delayAfter(Source source) {
		return source == Source.FREE ? AWNPCStatics.npcUnsuppliedArcherDelay : ARROW_SHOT_DELAY;
	}

	/*
	 * One shot (RangeAttackHelper's aim, speed and inaccuracy). Returns what it used; the caller sets the delay from it.
	 */
	public static Source shoot(NpcCombat npc, LivingEntity target, float force, float inaccuracy) {
		Source source = next(npc, target);
		ItemStack weapon = npc.getMainHandItem();
		ItemStack ammo;
		if (source == Source.OFF_HAND) {
			//a mod that supplies ammo for a shooter may answer here (LivingGetProjectileEvent); its answer only picks what is
			//fired: the off hand is what the shot uses up, so a mod that hands back a copy cannot make the arrows endless
			ItemStack offered = net.neoforged.neoforge.common.CommonHooks.getProjectile(npc, weapon, npc.getOffhandItem());
			ammo = isArrow(offered) ? offered : npc.getOffhandItem();
		} else {
			ammo = new ItemStack(Items.ARROW);
		}
		AbstractArrow arrow;
		if (source == Source.FREE) {
			arrow = new Arrow(npc.level(), npc, new ItemStack(Items.ARROW), weapon.isEmpty() ? null : weapon);
		} else {
			ArrowItem item = ammo.getItem() instanceof ArrowItem a ? a : (ArrowItem) Items.ARROW;
			arrow = item.createArrow(npc.level(), ammo.copyWithCount(1), npc, weapon.isEmpty() ? null : weapon);
			if (weapon.getItem() instanceof ProjectileWeaponItem bow) {
				arrow = bow.customArrow(arrow, ammo, weapon);
			}
		}
		double tx = target.getX() + (target.getX() - target.xOld);
		double ty = target.getBoundingBox().minY;
		double tz = target.getZ() + (target.getZ() - target.zOld);
		double targetDist = Math.sqrt(npc.distanceToSqr(tx, ty, tz));
		float speedFactor = (float) ((0.00013 * (targetDist) * (targetDist)) + (0.02 * targetDist) + 1.25);
		arrow.pickup = AbstractArrow.Pickup.DISALLOWED;
		double d0 = target.getX() - npc.getX();
		double d1 = target.getBoundingBox().minY + (double) (target.getBbHeight() / 3.0F) - arrow.getY();
		double d2 = target.getZ() - npc.getZ();
		double d3 = Math.sqrt(d0 * d0 + d2 * d2);
		arrow.shoot(d0, d1 + d3 * 0.20000000298023224D, d2, speedFactor, inaccuracy);
		//today's force * 2, times the arrow's own base damage / 2 (vanilla arrows: 2, so unchanged; heavier modded ones keep their extra)
		double own = source == Source.FREE ? 2.0D : arrow.getBaseDamage();
		//a recruit kind's ranged factor (Wizard), 1 for every other NPC
		arrow.setBaseDamage((force * 2.0D * own / 2.0D + npc.getRandom().nextGaussian() * 0.25D) * NpcRecruits.ranged(npc));
		npc.playSound(SoundEvents.ARROW_SHOOT, 1.0F, 1.0F / (npc.getRandom().nextFloat() * 0.4F + 0.8F));
		npc.level().addFreshEntity(arrow);
		//used up, and the bow wears by one (arrow shots only)
		if (source == Source.QUIVER) {
			npc.setQuiver(npc.getQuiver() - 1);
		} else if (source == Source.OFF_HAND) {
			npc.getOffhandItem().shrink(1);
		}
		if (source != Source.FREE && !weapon.isEmpty() && weapon.isDamageableItem()) {
			weapon.hurtAndBreak(1, npc, EquipmentSlot.MAINHAND);
		}
		return source;
	}
}
