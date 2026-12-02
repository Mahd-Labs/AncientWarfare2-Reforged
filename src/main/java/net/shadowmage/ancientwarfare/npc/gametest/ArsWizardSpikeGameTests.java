package net.shadowmage.ancientwarfare.npc.gametest;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.shadowmage.ancientwarfare.AncientWarfare;

/*
 * Trial of a recruit casting Ars Nouveau spells (a Wizard with Ars's own entity caster), before any ability is built on
 * it. Without Ars Nouveau it succeeds at once and loads no Ars class; with it (dev run -Pwith_arsnouveau=true) the
 * compat package runs the trial and logs one line per fact.
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class ArsWizardSpikeGameTests {
	@GameTest(template = "npc_empty", timeoutTicks = 400, batch = "arsWizardSpike")
	public static void arsWizardSpike(GameTestHelper helper) {
		if (!ModList.get().isLoaded("ars_nouveau")) {
			AncientWarfare.LOG.info("GameTest arsWizardSpike skipped: no Ars Nouveau");
			helper.succeed();
			return;
		}
		net.shadowmage.ancientwarfare.npc.compat.arsnouveau.ArsSpike.run(helper);
	}
}
