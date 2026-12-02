package net.shadowmage.ancientwarfare.npc.compat.arsnouveau;

import net.neoforged.neoforge.common.NeoForge;
import net.shadowmage.ancientwarfare.core.compat.ICompat;
import net.shadowmage.ancientwarfare.npc.entity.NpcRecruits;
import net.shadowmage.ancientwarfare.npc.recruit.RecruitAbilities;

/*
 * Ars Nouveau (optional): with it loaded the Wizard casts Ars spells instead of Hex (ArsWizardAbility). init runs only
 * when Ars Nouveau is loaded, so no Ars class is loaded without it.
 */
public class ArsNouveauCompat implements ICompat {
	public static final String MOD_ID = "ars_nouveau";
	/* init ran (only with Ars Nouveau loaded) */
	public static volatile boolean initialized;

	@Override
	public String getModId() {
		return MOD_ID;
	}

	@Override
	public void init() {
		initialized = true;
		RecruitAbilities.registerOverride(NpcRecruits.WIZARD, MOD_ID, ArsWizardAbility.INSTANCE);
		NeoForge.EVENT_BUS.register(ArsWizardEvents.class);
	}
}
