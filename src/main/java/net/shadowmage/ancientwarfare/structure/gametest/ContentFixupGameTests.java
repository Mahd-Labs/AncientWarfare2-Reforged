package net.shadowmage.ancientwarfare.structure.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.TagParser;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.structure.item.ItemTownBuilder;
import net.shadowmage.ancientwarfare.structure.registry.ContentMap;
import net.shadowmage.ancientwarfare.structure.template.plugin.defaultplugins.blockrules.TemplateRuleVanillaBlocks;
import net.shadowmage.ancientwarfare.structure.town.TownBoundingArea;
import net.shadowmage.ancientwarfare.structure.town.TownGenerator;
import net.shadowmage.ancientwarfare.structure.town.TownTemplate;
import net.shadowmage.ancientwarfare.structure.town.TownTemplateManager;
import net.shadowmage.ancientwarfare.structure.util.ContentPicker;
import net.shadowmage.ancientwarfare.structure.worldgen.WorldGenTickHandler;
import net.shadowmage.ancientwarfare.structure.worldgen.WorldStructureGenerator;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/*
 * Content mapping fixups (no vanilla stand-in of value: enchanting tables, lodestones, respawn
 * anchors, ores, spawners), the Astikor carts off, every structure of a town (walls and lamps too) keyed on the town
 * centre, hanging lanterns.
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class ContentFixupGameTests {
	private static final String TEMPLATE = "automation_empty";
	private static final Set<String> VALUABLE = Set.of("minecraft:enchanting_table", "minecraft:lodestone", "minecraft:respawn_anchor",
			"minecraft:iron_ore", "minecraft:emerald_ore", "minecraft:spawner");

	private static void check(GameTestHelper helper, boolean condition, String message) {
		if (!condition) {
			helper.fail(message);
		}
	}

	private static TemplateRuleVanillaBlocks boundRule(String blockStateSnbt) {
		TemplateRuleVanillaBlocks rule = new TemplateRuleVanillaBlocks();
		try {
			rule.parseRule(TagParser.parseTag("{blockState:" + blockStateSnbt + "}"));
		}
		catch (com.mojang.brigadier.exceptions.CommandSyntaxException e) {
			throw new IllegalArgumentException(blockStateSnbt, e);
		}
		rule.bindContent("gametest_fixup");
		return rule;
	}

	//the built-in map gives no enchanting table, lodestone, respawn anchor, ore or spawner for the old
	//magic fixtures, gems and the dread spawner; the Astikor carts have no class
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "content_fixup")
	public static void noVanillaStandInOfValue(GameTestHelper helper) {
		ContentMap.resetToBuiltIn();
		Set<String> picked = new HashSet<>();
		for (String old : List.of("ebwizardry:arcane_workbench", "eplus:advanced_table", "ebwizardry:runestone", "waystones:waystone",
				"iceandfire:silver_ore", "iceandfire:sapphire_ore", "gemsplusplus:oreamethyst", "iceandfire:dread_spawner")) {
			ContentPicker.Choice choice = boundRule("{blockName:\"" + old + "\"}").getContentChoice();
			if (choice != null) {
				choice.candidates().forEach(c -> c.members().forEach(m -> picked.add(m.id())));
			}
		}
		Set<String> valuable = new HashSet<>(picked);
		valuable.retainAll(VALUABLE);
		check(helper, valuable.isEmpty(), "stand-ins of value: " + valuable + " (all: " + picked + ")");
		for (String cart : List.of("astikorcarts:cargocart", "astikorcarts:mobcart", "astikorcarts:plowcart")) {
			check(helper, !ContentMap.rows(ContentMap.Kind.ENTITY).containsKey(cart), cart + " still has a row");
		}
		helper.succeed();
	}

	//a 1.12 lantern that hung (facing=down) hangs; one standing on the floor does not
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "content_fixup")
	public static void hangingLanternHangs(GameTestHelper helper) {
		BlockState hung = ContentPicker.state("minecraft:lantern", Map.of("facing", "down"));
		BlockState standing = ContentPicker.state("minecraft:lantern", Map.of("facing", "up"));
		check(helper, hung.getValue(LanternBlock.HANGING), "facing=down: " + hung);
		check(helper, !standing.getValue(LanternBlock.HANGING), "facing=up: " + standing);
		helper.succeed();
	}

	//walls, lamps and pieces of a walled town are all keyed on the town centre
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "content_fixup_town", timeoutTicks = 12000)
	public static void wholeTownKeyedOnItsCentre(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		TownTemplate template = TownTemplateManager.INSTANCE.getTemplate("EmpireWalledCity").orElseThrow(() -> new GameTestAssertException("EmpireWalledCity is not loaded"));
		BlockPos far = helper.absolutePos(BlockPos.ZERO).offset(-9000, 0, 3000);
		level.getChunk(far.getX() >> 4, far.getZ() >> 4);
		int groundY = WorldStructureGenerator.getTargetY(level, far.getX(), far.getZ(), false);
		int size = template.getMinSize();
		TownBoundingArea area = ItemTownBuilder.getTownArea(level, new BlockPos(far.getX(), groundY, far.getZ()), net.minecraft.core.Direction.SOUTH, size, size);
		TownGenerator gen = new TownGenerator(level, area, template);
		WorldGenTickHandler.INSTANCE.addTownForGeneration(level, area.getChunkMinX(), area.getChunkMinZ(), area.getChunkMaxX(), area.getChunkMaxZ(), gen::generate);
		helper.succeedWhen(() -> {
			if (!WorldGenTickHandler.INSTANCE.isIdle() || gen.placedPieces.isEmpty()) {
				throw new GameTestAssertException("town generation is still running");
			}
			int queued = gen.queuedContentOrigins.size();
			if (gen.wallPieces.isEmpty() || queued < gen.placedPieces.size() + gen.wallPieces.size()) {
				throw new GameTestAssertException("queued " + queued + ", pieces " + gen.placedPieces.size() + ", walls " + gen.wallPieces.size());
			}
			Set<BlockPos> origins = new HashSet<>(gen.queuedContentOrigins);
			if (!origins.equals(Set.of(gen.townCentre()))) {
				throw new GameTestAssertException("content origins " + origins + ", centre " + gen.townCentre());
			}
		});
	}
}
