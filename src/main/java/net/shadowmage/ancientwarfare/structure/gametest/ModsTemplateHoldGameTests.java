package net.shadowmage.ancientwarfare.structure.gametest;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.structure.config.AWStructureStatics;
import net.shadowmage.ancientwarfare.structure.template.StructureTemplate;
import net.shadowmage.ancientwarfare.structure.template.StructureTemplateManager;
import net.shadowmage.ancientwarfare.structure.template.load.TemplateParser;
import net.shadowmage.ancientwarfare.structure.util.ContentBinder;
import net.shadowmage.ancientwarfare.structure.util.ModsTemplates;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.stream.Collectors;

/*
 * Held templates: (1) a held template must never replace a loaded one of the same name
 * (MountainGiant.aws, loaded, and MountainGiantBopMountains.aws, mods=biomesoplenty, both say
 * name=MountainGiantBopMountains); (2) with content mapping off nothing is held (beta 2), and with it on a held template
 * keeps no block grid, while an admitted one is read again in full.
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class ModsTemplateHoldGameTests {
	private static final String TEMPLATE = "automation_empty";
	private static final String GIANT = "MountainGiantBopMountains";
	private static final String BOP_GIANT_FILE = "/assets/ancientwarfare/template/MohawkyPack1.12.2V72/normal/AWTribalGiant/MountainGiantBopMountains.aws";

	private static void check(GameTestHelper helper, boolean condition, String message) {
		if (!condition) {
			helper.fail(message);
		}
	}

	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "mods_templates_hold", timeoutTicks = 200)
	public static void loadedTemplateKeepsItsName(GameTestHelper helper) {
		ContentBinder.bindAll(); //a second bind pass must not change it either
		StructureTemplate giant = StructureTemplateManager.getTemplate(GIANT).orElse(null);
		check(helper, giant != null, GIANT + " not loaded");
		java.util.Set<String> biomes = giant.getValidationSettings().getBiomeList();
		check(helper, !biomes.contains("biomesoplenty:mountain"), GIANT + " is the held biomesoplenty copy, biomes " + biomes);
		ModsTemplates.Status status = ModsTemplates.status(GIANT);
		check(helper, status != null && !status.admitted() && ModsTemplates.NAME_TAKEN.equals(status.why()), "held " + GIANT + ": " + status);
		helper.succeed();
	}

	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "mods_templates_hold", timeoutTicks = 200)
	public static void nothingHeldWithMappingOff(GameTestHelper helper) throws Exception {
		List<String> lines;
		try (BufferedReader reader = new BufferedReader(new InputStreamReader(ModsTemplateHoldGameTests.class.getResourceAsStream(BOP_GIANT_FILE), StandardCharsets.ISO_8859_1))) {
			lines = reader.lines().filter(l -> !l.startsWith("#")).collect(Collectors.toList());
		}
		int heldBefore = ModsTemplates.held().size();
		boolean was = AWStructureStatics.contentMappingEnabled;
		int heldOff;
		int heldOn;
		short[] grid;
		try {
			AWStructureStatics.contentMappingEnabled = false;
			TemplateParser.INSTANCE.parseTemplate("test-off/" + GIANT + ".aws", lines);
			heldOff = ModsTemplates.held().size();
			AWStructureStatics.contentMappingEnabled = true;
			TemplateParser.INSTANCE.parseTemplate("test-on/" + GIANT + ".aws", lines);
			heldOn = ModsTemplates.held().size();
			grid = ModsTemplates.held().get(heldOn - 1).template().getTemplateData();
		}
		finally {
			AWStructureStatics.contentMappingEnabled = was;
			ContentBinder.bindAll();
		}
		check(helper, heldOff == heldBefore, "content mapping off: held " + heldBefore + " -> " + heldOff);
		check(helper, heldOn == heldBefore + 1, "content mapping on: held " + heldBefore + " -> " + heldOn);
		check(helper, grid != null && grid.length == 0, "a held template keeps its block grid (" + (grid == null ? -1 : grid.length) + " cells)");
		long withGrid = ModsTemplates.held().stream().filter(h -> h.template().getTemplateData().length > 0).count();
		check(helper, withGrid == 0, withGrid + " held templates keep their block grid");
		StructureTemplate admitted = StructureTemplateManager.getTemplate("IslandsIceDragonSmallTall").orElse(null);
		check(helper, admitted != null && admitted.getTemplateData() != null && admitted.getTemplateData().length > 0, "admitted IslandsIceDragonSmallTall has no block grid");
		helper.succeed();
	}
}
