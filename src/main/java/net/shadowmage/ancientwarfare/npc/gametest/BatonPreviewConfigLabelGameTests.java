package net.shadowmage.ancientwarfare.npc.gametest;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.config.ModConfigs;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.npc.item.BatonCommands;
import net.shadowmage.ancientwarfare.npc.item.BatonCommands.TargetKind;
import net.shadowmage.ancientwarfare.npc.item.ItemCommandBaton.BatonMode;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/*
 * The baton's previews (command wheel strip, hint under the hotbar) do not promise a Guard of an NPC by itself: a Guard
 * aimed at a selected NPC counts only the others, and with that NPC alone selected nobody is ordered. The mod's settings
 * screen (NeoForge's ConfigurationScreen) names each config file: every registered file has its own button label and
 * screen title in English and German instead of the generic "Common settings".
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class BatonPreviewConfigLabelGameTests {
	private static final String TEMPLATE = "npc_empty";

	private static void check(GameTestHelper helper, boolean condition, String message) {
		if (!condition) {
			helper.fail(message);
		}
	}

	@GameTest(template = TEMPLATE, batch = "batonPreviewSelfGuard")
	public static void batonPreviewLeavesOutTheGuardedNpc(GameTestHelper helper) {
		//Move aimed at an entity is a Guard order
		check(helper, BatonCommands.previewCount(BatonMode.MOVE, TargetKind.ENTITY, 1, true) == 0,
				"guard at the only selected NPC orders nobody, preview said " + BatonCommands.previewCount(BatonMode.MOVE, TargetKind.ENTITY, 1, true));
		check(helper, BatonCommands.previewCount(BatonMode.MOVE, TargetKind.ENTITY, 3, true) == 2,
				"guard at one of 3 selected orders the other 2, preview said " + BatonCommands.previewCount(BatonMode.MOVE, TargetKind.ENTITY, 3, true));
		check(helper, BatonCommands.previewCount(BatonMode.MOVE, TargetKind.ENTITY, 1, false) == 1, "guard at an unselected NPC orders the selection");
		check(helper, BatonCommands.previewCount(BatonMode.ATTACK, TargetKind.ENTITY, 2, true) == 2, "other commands count the whole selection");
		check(helper, BatonCommands.previewCount(BatonMode.MOVE, TargetKind.BLOCK, 2, false) == 2, "a Move to a block counts the whole selection");
		helper.succeed();
	}

	/* ConfigurationScreen.translatableConfig: <modid>.configuration.section.<file name, non-alphanumerics as dots, lower case> */
	private static String sectionKey(ModConfig config) {
		return AncientWarfare.MOD_ID + ".configuration.section." + config.getFileName().replaceAll("[^a-zA-Z0-9]+", ".")
				.replaceFirst("^\\.", "").replaceFirst("\\.$", "").toLowerCase(Locale.ENGLISH);
	}

	private static JsonObject lang(String code) throws Exception {
		try (InputStream in = BatonPreviewConfigLabelGameTests.class.getResourceAsStream("/assets/" + AncientWarfare.MOD_ID + "/lang/" + code + ".json")) {
			if (in == null) {
				throw new IllegalStateException("no " + code + ".json on the class path");
			}
			return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
		}
	}

	@GameTest(template = TEMPLATE, batch = "configScreenLabels")
	public static void configScreenNamesEveryFile(GameTestHelper helper) throws Exception {
		List<ModConfig> configs = ModConfigs.getModConfigs(AncientWarfare.MOD_ID);
		check(helper, configs.size() >= 5, "expected at least the 5 common config files, found " + configs.size());
		List<String> missing = new ArrayList<>();
		List<String> labels = new ArrayList<>();
		for (String code : List.of("en_us", "de_de")) {
			JsonObject lang = lang(code);
			for (ModConfig config : configs) {
				String key = sectionKey(config);
				for (String k : List.of(key, key + ".title")) {
					if (!lang.has(k)) {
						missing.add(code + ":" + k);
					}
				}
				if (code.equals("en_us") && lang.has(key)) {
					labels.add(lang.get(key).getAsString());
				}
			}
		}
		check(helper, missing.isEmpty(), "settings screen labels missing: " + missing);
		check(helper, labels.stream().distinct().count() == labels.size(), "two files share a label: " + labels);
		helper.succeed();
	}
}
