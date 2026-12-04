package net.shadowmage.ancientwarfare.structure.gametest;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.structure.registry.ContentMap;
import net.shadowmage.ancientwarfare.structure.util.ContentReport;
import net.shadowmage.ancientwarfare.structure.util.ModsTemplates;

import static net.shadowmage.ancientwarfare.structure.gametest.ModsTemplateAdmissionGameTests.RUSTIC_FIELD;
import static net.shadowmage.ancientwarfare.structure.gametest.ModsTemplateAdmissionGameTests.bindWith;
import static net.shadowmage.ancientwarfare.structure.gametest.ModsTemplateAdmissionGameTests.loaded;

/*
 * Content mapping P5: why a mods= template stayed out (ModsTemplates status, the INFO line, /awstructure missing
 * templates), pins "as_today", and that a kept-out template leaves no gaps in the content report.
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class ModsTemplateReportGameTests {
	private static final String TEMPLATE = "automation_empty";

	private static void check(GameTestHelper helper, boolean condition, String message) {
		if (!condition) {
			helper.fail(message);
		}
	}

	private static boolean inReport(String name) {
		for (ContentMap.Kind kind : ContentMap.Kind.values()) {
			for (ContentReport.Entry entry : ContentReport.INSTANCE.entries(kind).values()) {
				if (entry.templates().stream().anyMatch(t -> t.equals(name) || t.endsWith(name + ".aws"))) {
					return true;
				}
			}
		}
		return false;
	}

	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "mods_templates_report", timeoutTicks = 200)
	public static void keptOutTemplatesSayWhy(GameTestHelper helper) {
		ModsTemplates.Status shipped;
		ModsTemplates.Status tier3;
		ModsTemplates.Status tier1;
		ModsTemplates.Status pinned;
		boolean shippedInReport;
		boolean tier1InReport;
		boolean pinnedLoaded;
		int held;
		String info;
		ModsTemplates.Status urnMob;
		try {
			bindWith(null);
			held = ModsTemplates.statuses().size();
			shipped = ModsTemplates.status(RUSTIC_FIELD);
			shippedInReport = inReport(RUSTIC_FIELD);
			info = ModsTemplates.infoLine();
			urnMob = ModsTemplates.status("DMOBSCockroacherUmbarHulkNest");
			bindWith(ModsTemplateAdmissionGameTests.TIER3);
			tier3 = ModsTemplates.status(RUSTIC_FIELD);
			bindWith(ModsTemplateAdmissionGameTests.TIER1);
			tier1 = ModsTemplates.status(RUSTIC_FIELD);
			tier1InReport = inReport(RUSTIC_FIELD);
			bindWith(ModsTemplateAdmissionGameTests.TIER1.substring(0, ModsTemplateAdmissionGameTests.TIER1.length() - 1) + ", \"pins\": {\"SarkonidTownGenFill*\": \"as_today\"}}");
			pinned = ModsTemplates.status(RUSTIC_FIELD);
			pinnedLoaded = loaded(RUSTIC_FIELD);
		}
		finally {
			bindWith(null);
		}
		check(helper, held >= 150, "mods= templates held: " + held);
		check(helper, shipped != null && !shipped.admitted() && shipped.why().contains("rustic:aloe_vera") && shipped.absentMods().contains("rustic"), "shipped: " + shipped);
		check(helper, urnMob != null && !urnMob.admitted() && urnMob.why().contains("data dungeonmobs:dmumberhulk"), "urn loot mob: " + urnMob);
		check(helper, !shippedInReport, "a kept-out template is still named in the content report");
		check(helper, info != null && info.contains("of " + held + " admitted"), "info line: " + info);
		check(helper, tier3 != null && !tier3.admitted() && tier3.why().contains("only a vanilla stand-in"), "tier 3: " + tier3);
		check(helper, tier1 != null && tier1.admitted() && tier1.why().startsWith("1 ids mapped"), "tier 1: " + tier1);
		check(helper, tier1InReport, "an admitted template is not in the content report");
		check(helper, pinned != null && !pinned.admitted() && ModsTemplates.PINNED.equals(pinned.why()) && !pinnedLoaded, "pinned: " + pinned + ", loaded " + pinnedLoaded);
		helper.succeed();
	}
}
