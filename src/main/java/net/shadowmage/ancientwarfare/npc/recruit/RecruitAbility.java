package net.shadowmage.ancientwarfare.npc.recruit;

import net.minecraft.world.entity.LivingEntity;
import net.shadowmage.ancientwarfare.npc.entity.NpcCombat;

/*
 * One active ability of a capital recruit kind (Knight, Warband, Wizard, Sapper). The goal NpcAIRecruitAbility asks
 * canUse every 10 ticks while the NPC has a target it is hostile to and its cooldown is 0, then calls use once and sets
 * the cooldown. canUse checks in cost order: its own fields and distances first, entity scans next, path work last.
 * use runs only on the server.
 */
public interface RecruitAbility {
	/* the ability's word, as in the lang keys guistrings.recruit.ability.<id> and <id>.desc */
	String id();

	/* the ability's own config key (the global switch recruit_abilities_enabled is checked by the goal) */
	boolean enabled();

	int cooldownTicks();

	boolean canUse(NpcCombat npc, LivingEntity target);

	void use(NpcCombat npc, LivingEntity target);

	/* how far a ranged ability reaches a target in sight (Hex, the Ars spell); 0 for an ability used at close range */
	default double rangedReach() {
		return 0D;
	}
}
