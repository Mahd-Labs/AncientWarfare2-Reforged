package net.shadowmage.ancientwarfare.npc.entity;

import net.minecraft.world.entity.player.Player;
import net.shadowmage.ancientwarfare.core.owner.Owner;
import net.shadowmage.ancientwarfare.npc.config.AWNPCStatics;

import java.util.List;

/*
 * Progression redesign, NPC tiers.
 * Tier 1 is today's NPC and changes nothing: level caps are the 1.0 keys npc_worker_max_level / npc_combat_max_level
 * and the step is exactly 1. Tiers 2 to 4 read a level cap factor (default 2, 3, 4) and one step multiplier
 * (tier_step_multiplier, default 1.25, compounding: 1.25, 1.5625, 1.953) from the "tiers" section of
 * ancientwarfare-npc.toml. Tiers 3 and 4 have one set of values whatever branch they belong to: not built.
 *
 * Promotion (the + button on the NPC inventory screen): offered to a player's own NPC (NpcPlayerOwned) at
 * promotion_offer_level or above, from tier 1 to 2 and from 2 to 3 only; tier 4 belongs to magic and tech, which are
 * not built. "Keep what you earned": promotion banks the levels earned so far and starts the levels again at
 * 0; health, damage and work use banked + current level, times the tier step. So a promoted NPC is never weaker than
 * before; promoting early banks fewer levels. It costs the owner XP levels and items (NpcPromotionCost); any creative
 * player promotes for free. The NPC is healed to its new max health.
 * /awnpctier sets a tier directly (testing aid): it keeps levels and banks nothing.
 */
public final class NpcTiers {
	public static final int MIN_TIER = 1;
	public static final int MAX_TIER = 4;
	/* the highest tier the promote button gives (mundane tier 3); tier 4 comes from magic / tech, not built */
	public static final int MAX_PROMOTION_TIER = 3;

	private NpcTiers() {}

	public static int clamp(int tier) {
		return Math.max(MIN_TIER, Math.min(MAX_TIER, tier));
	}

	/* the level cap of an NPC of this tier: tier 1 is the 1.0 config value, tiers 2-4 that value x the tier factor */
	public static int getLevelCap(boolean combat, int tier) {
		int base = combat ? AWNPCStatics.maxNpcCombatLevel : AWNPCStatics.maxNpcWorkerLevel;
		if (tier <= MIN_TIER) {
			return base;
		}
		long cap = (long) base * valueFor(AWNPCStatics.tierLevelCapFactors, tier, 1);
		return (int) Math.max(Integer.MIN_VALUE, Math.min(Integer.MAX_VALUE, cap));
	}

	/* health, damage and work of this tier are multiplied by tier_step_multiplier ^ (tier - 1) */
	public static double getStepMultiplier(int tier) {
		return Math.pow(AWNPCStatics.tierStepMultiplier, clamp(tier) - MIN_TIER);
	}

	/* the level at which promotion is offered is its own value, separate from the level cap */
	public static boolean isPromotionOffered(NpcBase npc) {
		return npc instanceof NpcPlayerOwned && npc.getTier() < MAX_PROMOTION_TIER && npc.getLevelingStats().getLevel() >= AWNPCStatics.promotionOfferLevel;
	}

	/* the NPC's owner: by UUID, or by name when the owner was stored without one; team mates and creative players are not */
	public static boolean isOwner(NpcBase npc, Player player) {
		Owner owner = npc.getOwner();
		if (owner == null || owner == Owner.EMPTY) {
			return false;
		}
		java.util.UUID ownerId = owner.getUUID();
		if (ownerId != null && !ownerId.equals(new java.util.UUID(0, 0))) {
			return player.getUUID().equals(ownerId);
		}
		return player.getGameProfile().getName().equals(owner.getName()); //owner stored by name only (not online when set)
	}

	/* who may press Promote: the owner, or any creative player (who pays nothing) */
	public static boolean mayPromote(NpcBase npc, Player player) {
		return NpcPromotionCost.mayPromote(npc, player);
	}

	/*
	 * Server side of the + button: promotes when the player may (owner or creative), the offer is still valid and the
	 * cost is paid (NpcPromotionCost.promoteBy). Returns whether it promoted.
	 */
	public static boolean tryPromote(NpcBase npc, Player player) {
		return !npc.level().isClientSide && NpcPromotionCost.promoteBy(npc, player) == NpcPromotionCost.Refusal.NONE;
	}

	/*
	 * The promotion itself, without the offer and owner checks (the button goes through tryPromote; GameTests use this
	 * to reach tier 4): bank the levels, next tier, heal to the new max health.
	 */
	public static void promote(NpcBase npc) {
		if (npc.level().isClientSide || npc.getTier() >= MAX_TIER) {
			return;
		}
		npc.getLevelingStats().bankAndResetLevels();
		npc.setTier(npc.getTier() + 1);
		npc.setHealth(npc.getMaxHealth());
	}

	/* lists hold tiers 2, 3, 4 in that order; a missing entry falls back */
	private static <T> T valueFor(List<T> values, int tier, T fallback) {
		int index = clamp(tier) - 2;
		return index >= 0 && index < values.size() ? values.get(index) : fallback;
	}
}
