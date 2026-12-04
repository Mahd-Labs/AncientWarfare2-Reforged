package net.shadowmage.ancientwarfare.structure.gametest;

import com.google.gson.JsonParser;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.structure.registry.ContentMap;
import net.shadowmage.ancientwarfare.structure.template.StructureTemplate;
import net.shadowmage.ancientwarfare.structure.template.StructureTemplateManager;
import net.shadowmage.ancientwarfare.structure.util.ContentBinder;

/*
 * Content mapping P5 on the real path: a shipped template whose mods= line names an absent mod
 * (SarkonidTownGenFillField5RUSTIC, mods=rustic, one foreign id: rustic:aloe_vera, one rule placed at 80 cells) loads only when that id
 * resolves at tier 1 or tier 2. The rows are changed, the bind pass (ContentBinder.bindAll) is run as at server start,
 * and the template is looked up in the loaded templates and built.
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class ModsTemplateAdmissionGameTests {
	private static final String TEMPLATE = "automation_empty";
	static final String RUSTIC_FIELD = "SarkonidTownGenFillField5RUSTIC";
	static final String TIER1 = "{\"blocks\": {\"rustic:aloe_vera\": {\"tier1\": \"minecraft:sponge\", \"src\": \"test\"}}}";
	static final String TIER3 = "{\"blocks\": {\"rustic:aloe_vera\": {\"class\": \"block:test_herb\", \"src\": \"test\"}}, \"block_classes\": {\"block:test_herb\": {\"safe_tier3\": true, \"value_rule\": false, \"tiers\": ["
			+ "{\"tier\": 3, \"candidates\": [{\"rank\": 1, \"mod\": \"minecraft\", \"mode\": \"single\", \"members\": [{\"id\": \"minecraft:dandelion\", \"weight\": 1, \"for\": []}]}]}]}}}";
	static final String TIER2 = "{\"blocks\": {\"rustic:aloe_vera\": {\"class\": \"block:test_herb\", \"src\": \"test\"}}, \"block_classes\": {\"block:test_herb\": {\"safe_tier3\": true, \"value_rule\": false, \"tiers\": ["
			+ "{\"tier\": 2, \"candidates\": [{\"rank\": 1, \"mod\": \"minecraft\", \"mode\": \"single\", \"members\": [{\"id\": \"minecraft:wet_sponge\", \"weight\": 1, \"for\": []}]}]}]}}}";

	private static void check(GameTestHelper helper, boolean condition, String message) {
		if (!condition) {
			helper.fail(message);
		}
	}

	static void bindWith(String json) {
		ContentMap.resetToBuiltIn();
		if (json != null) {
			new ContentMap.Parser().parse(JsonParser.parseString(json).getAsJsonObject());
		}
		ContentBinder.bindAll();
	}

	static boolean loaded(String name) {
		return StructureTemplateManager.getTemplate(name).isPresent();
	}

	private static int countBuilt(ServerLevel level, StructureTemplate template, BlockPos hit, net.minecraft.world.level.block.Block block) {
		net.shadowmage.ancientwarfare.structure.template.build.StructureBuilder builder = new net.shadowmage.ancientwarfare.structure.template.build.StructureBuilder(level, template, net.minecraft.core.Direction.EAST, hit);
		builder.instantConstruction();
		net.shadowmage.ancientwarfare.structure.template.build.StructureBB bb = builder.getBoundingBox();
		int count = 0;
		for (BlockPos p : BlockPos.betweenClosed(bb.min, bb.max)) {
			if (level.getBlockState(p).is(block)) {
				count++;
			}
		}
		for (BlockPos p : BlockPos.betweenClosed(bb.min, bb.max)) {
			level.removeBlockEntity(p);
			level.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
		}
		return count;
	}

	/*
	 * shipped rows: aloe_vera has a tier 2 candidate of an absent mod and no vanilla one, so the template stays out;
	 * a tier 3 (vanilla) stand-in alone keeps it out; a tier 1 row or an installed tier 2 member lets it in, and it builds
	 * with that block
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "mods_templates_admission", timeoutTicks = 400)
	public static void modsTemplateLoadsOnlyAtTier1Or2(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		boolean shipped;
		boolean tier3;
		boolean tier1;
		boolean tier2;
		int sponges = -1;
		int wetSponges = -1;
		boolean afterReset;
		try {
			bindWith(null);
			shipped = loaded(RUSTIC_FIELD);
			bindWith(TIER3);
			tier3 = loaded(RUSTIC_FIELD);
			bindWith(TIER1);
			tier1 = loaded(RUSTIC_FIELD);
			BlockPos hit = new BlockPos(helper.absolutePos(BlockPos.ZERO).getX() + 9000, 100, helper.absolutePos(BlockPos.ZERO).getZ() + 9000);
			if (tier1) {
				sponges = countBuilt(level, StructureTemplateManager.getTemplate(RUSTIC_FIELD).get(), hit, Blocks.SPONGE);
			}
			bindWith(TIER2);
			tier2 = loaded(RUSTIC_FIELD);
			if (tier2) {
				wetSponges = countBuilt(level, StructureTemplateManager.getTemplate(RUSTIC_FIELD).get(), hit, Blocks.WET_SPONGE);
			}
		}
		finally {
			bindWith(null);
		}
		afterReset = loaded(RUSTIC_FIELD);
		check(helper, !shipped, RUSTIC_FIELD + " loaded with the shipped rows (aloe_vera has no stand-in here)");
		check(helper, !tier3, RUSTIC_FIELD + " loaded with only a tier 3 stand-in");
		check(helper, tier1, RUSTIC_FIELD + " not loaded with a tier 1 row for its one gap");
		check(helper, sponges > 0, "tier 1 build: " + sponges + " sponges");
		check(helper, tier2, RUSTIC_FIELD + " not loaded with an installed tier 2 stand-in");
		check(helper, wetSponges == sponges, "tier 2 build: " + wetSponges + " wet sponges, tier 1 build " + sponges + " sponges");
		check(helper, !afterReset, RUSTIC_FIELD + " still loaded after the rows went back to the shipped ones");
		helper.succeed();
	}
}
