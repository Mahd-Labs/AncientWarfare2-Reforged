package net.shadowmage.ancientwarfare.npc.recruit;

import net.neoforged.fml.ModList;
import net.shadowmage.ancientwarfare.npc.config.AWNPCStatics;
import net.shadowmage.ancientwarfare.npc.entity.NpcRecruits;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/*
 * Recruit kind -> ability. The base abilities are registered once at common setup (registerBuiltIns). Another mod may
 * put its own ability for a kind with registerOverride; forKind returns it only while that mod is loaded, else the base.
 */
public final class RecruitAbilities {
	private record Replacement(String modId, RecruitAbility ability) {}

	private static final Map<String, RecruitAbility> BASE = new ConcurrentHashMap<>();
	private static final Map<String, List<Replacement>> OVERRIDES = new ConcurrentHashMap<>();

	private RecruitAbilities() {}

	public static void registerBase(String kind, RecruitAbility ability) {
		BASE.put(kind, ability);
	}

	/* a mod's ability for a kind; used only while modId is loaded (none is registered by this mod) */
	public static void registerOverride(String kind, String modId, RecruitAbility ability) {
		OVERRIDES.computeIfAbsent(kind, k -> new ArrayList<>()).add(new Replacement(modId, ability));
	}

	public static Optional<RecruitAbility> forKind(String kind) {
		if (kind == null || kind.isEmpty()) {
			return Optional.empty();
		}
		List<Replacement> overrides = OVERRIDES.get(kind);
		if (overrides != null) {
			for (Replacement o : overrides) {
				if (modLoaded(o.modId())) {
					return Optional.of(o.ability());
				}
			}
		}
		return Optional.ofNullable(BASE.get(kind));
	}

	private static boolean modLoaded(String modId) {
		ModList list = ModList.get();
		return list != null && list.isLoaded(modId);
	}

	/* the base abilities; safe to call again */
	public static void registerBuiltIns() {
		registerBase(NpcRecruits.KNIGHT, ChallengeAbility.INSTANCE);
		registerBase(NpcRecruits.WARBAND, ChargeAbility.INSTANCE);
		registerBase(NpcRecruits.WIZARD, HexAbility.INSTANCE);
		registerBase(NpcRecruits.SAPPER, SatchelAbility.INSTANCE);
	}

	/* the word of a kind's base ability (lang guistrings.recruit.ability.<word>), "" for no kind */
	public static String abilityWord(String kind) {
		return switch (kind == null ? "" : kind) {
			case NpcRecruits.KNIGHT -> "challenge";
			case NpcRecruits.WARBAND -> "charge";
			case NpcRecruits.WIZARD -> "hex";
			case NpcRecruits.SAPPER -> "satchel";
			default -> "";
		};
	}

	/* the global switch and the ability's own key */
	public static boolean switchedOn(RecruitAbility ability) {
		return AWNPCStatics.recruitAbilitiesEnabled && ability.enabled();
	}

	/* the NPC screen's ability line for this NPC (single config: tests and the server side) */
	@javax.annotation.Nullable
	public static net.minecraft.network.chat.Component screenLine(net.shadowmage.ancientwarfare.npc.entity.NpcCombat npc, int ticks, boolean off) {
		return screenLine(net.shadowmage.ancientwarfare.npc.ai.owned.NpcAIRecruitAbility.abilityOf(npc).map(RecruitAbility::id).orElse(""), ticks, off);
	}

	/* the NPC screen's ability line from the ability id the server sent: ready, ready in n s (rounded up), or switched off; null for "" */
	@javax.annotation.Nullable
	public static net.minecraft.network.chat.Component screenLine(String abilityId, int ticks, boolean off) {
		if (abilityId == null || abilityId.isEmpty()) {
			return null;
		}
		net.minecraft.network.chat.Component name = net.minecraft.network.chat.Component.translatable("guistrings.recruit.ability." + abilityId);
		if (off) {
			return net.minecraft.network.chat.Component.translatable("guistrings.npc.inv.s.ability_off", name);
		}
		return ticks <= 0 ? net.minecraft.network.chat.Component.translatable("guistrings.npc.inv.s.ability_ready", name)
				: net.minecraft.network.chat.Component.translatable("guistrings.npc.inv.s.ability_wait", name, (ticks + 19) / 20);
	}
}
