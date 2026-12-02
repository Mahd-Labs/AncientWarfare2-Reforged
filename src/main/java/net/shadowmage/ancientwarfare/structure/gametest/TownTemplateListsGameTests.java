package net.shadowmage.ancientwarfare.structure.gametest;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.structure.template.load.TemplateParser;
import net.shadowmage.ancientwarfare.structure.town.TownTemplate;
import net.shadowmage.ancientwarfare.structure.town.TownTemplateManager;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/*
 * Every town list names only pieces that load: an entry whose template is missing is allowed only when that template
 * exists but needs a mod that is not loaded (its mods= line). Reads what the loader recorded at server start.
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class TownTemplateListsGameTests {
	private static final String TEMPLATE = "core_empty";

	@GameTest(template = TEMPLATE)
	public static void townListsNameOnlyLoadedOrModGatedPieces(GameTestHelper helper) {
		Set<String> gated = TemplateParser.INSTANCE.skippedForModsNames;
		List<String> wrong = new ArrayList<>();
		int towns = 0;
		for (TownTemplate town : TownTemplateManager.INSTANCE.getTemplates()) {
			towns++;
			for (String name : town.getMissingAtLoad()) {
				if (!gated.contains(name)) {
					wrong.add(name + " in " + town.getTownTypeName());
				}
			}
		}
		if (towns < 10) {
			throw new GameTestAssertException("expected the shipped town templates to be loaded, found " + towns);
		}
		if (!wrong.isEmpty()) {
			throw new GameTestAssertException(wrong.size() + " town list entries name no template (not mod-gated): " + String.join(", ", wrong));
		}
		helper.succeed();
	}
}
