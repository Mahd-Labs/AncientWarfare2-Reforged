package net.shadowmage.ancientwarfare.npc.ai.faction;

import net.shadowmage.ancientwarfare.npc.ai.NpcAIMedicBase;
import net.shadowmage.ancientwarfare.npc.entity.faction.NpcFaction;
import net.shadowmage.ancientwarfare.npc.entity.faction.attributes.AdditionalAttributes;

public class NpcAIFactionPriest extends NpcAIMedicBase<NpcFaction> {

	public NpcAIFactionPriest(NpcFaction npc) {
		super(npc);
	}

	@Override
	protected boolean isProperSubtype() {
		return true;
	}

	/* faction priests heal by touch only, as in 1.12 (the tier reach is for the player's medics) */
	@Override
	protected double extraReach() {
		return 0;
	}

	@Override
	protected float getAmountToHealEachTry() {
		return npc.getAdditionalAttributeValue(AdditionalAttributes.HEAL_PER_TRY).orElse(0f);
	}
}
