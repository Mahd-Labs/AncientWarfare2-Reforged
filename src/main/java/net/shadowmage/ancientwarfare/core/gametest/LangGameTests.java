package net.shadowmage.ancientwarfare.core.gametest;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.shadowmage.ancientwarfare.AncientWarfare;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/*
 * Language files: a screen that moves a text to a new key must not lose the translations of the old one.
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class LangGameTests {
	private static final String TEMPLATE = "core_empty";

	private static final String[] LANGUAGES = {"de_de", "fr_fr", "ja_jp", "nl_nl", "ru_ru", "zh_cn", "zh_tw"};

	/*
	 * New key, the old key it replaces, and the text added to the old translation ("" for none). Only keys whose meaning
	 * stayed the same. Not here because the meaning changed (they stay English until translated):
	 * guistrings.npc.alt_gui_tunes / alt_gui_trades ("Adv. Gui" became "Tunes..." / "Trades..."), and the new texts
	 * guistrings.npc.unit_ticks, guistrings.refill_frequency_unit. guistrings.npc.tier_label replaces guistrings.npc.tier,
	 * which no language had translated.
	 */
	static final String[][] RENAMED = {
			{"guistrings.npc.creative_screen", "guistrings.npc.creative_gui", "..."},
			{"guistrings.npc.work_length_min", "guistrings.npc.work_length", " (min)"},
			{"guistrings.npc.upkeep_time_min", "guistrings.npc.upkeep_time", " (min)"},
			{"guistrings.npc.bard_length_seconds", "guistrings.length", " (s)"},
			{"guistrings.npc.follow_toggle", "guistrings.npc.togglefollow", ""},
			{"guistrings.npc.bard_min_delay", "guistrings.min_delay", ""},
			{"guistrings.npc.bard_max_delay", "guistrings.max_delay", ""},
			{"guistrings.npc.bard_volume_percent", "guistrings.volume", " (%%)"},
	};

	/*
	 * Every language that translated an old key (its text differs from the English one) has the new key, with the old
	 * translation plus the same added text.
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE)
	public static void renamedKeysKeepTheirTranslations(GameTestHelper helper) {
		JsonObject english = read("en_us");
		List<String> problems = new ArrayList<>();
		for (String[] renamed : RENAMED) {
			if (!english.has(renamed[0])) {
				problems.add("en_us has no " + renamed[0]);
			}
		}
		for (String language : LANGUAGES) {
			JsonObject lang = read(language);
			for (String[] renamed : RENAMED) {
				if (!lang.has(renamed[1]) || lang.get(renamed[1]).getAsString().equals(english.get(renamed[1]).getAsString())) {
					continue;
				}
				String expected = lang.get(renamed[1]).getAsString() + renamed[2];
				if (!lang.has(renamed[0])) {
					problems.add(language + " has " + renamed[1] + " translated but no " + renamed[0]);
				} else if (!lang.get(renamed[0]).getAsString().equals(expected)) {
					problems.add(language + " " + renamed[0] + " is \"" + lang.get(renamed[0]).getAsString() + "\", expected \"" + expected + "\"");
				}
			}
		}
		if (!problems.isEmpty()) {
			helper.fail(String.join("; ", problems));
		}
		helper.succeed();
	}

	/*
	 * Every block of the mod has an English name, so no block shows its raw description id (for example in a mod
	 * that lists the block looked at). Skips the gametest_ stand-in blocks, which exist only outside production.
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE)
	public static void everyBlockHasAnEnglishName(GameTestHelper helper) {
		JsonObject english = read("en_us");
		List<String> problems = new ArrayList<>();
		for (Block block : BuiltInRegistries.BLOCK) {
			ResourceLocation id = BuiltInRegistries.BLOCK.getKey(block);
			if (id.getNamespace().equals(AncientWarfare.MOD_ID) && !id.getPath().startsWith("gametest_") && !english.has(block.getDescriptionId())) {
				problems.add(id.getPath() + " (" + block.getDescriptionId() + ")");
			}
		}
		if (!problems.isEmpty()) {
			helper.fail("blocks without an en_us name: " + String.join(", ", problems));
		}
		helper.succeed();
	}

	private static JsonObject read(String language) {
		String path = "/assets/" + AncientWarfare.MOD_ID + "/lang/" + language + ".json";
		try (InputStream input = LangGameTests.class.getResourceAsStream(path)) {
			if (input == null) {
				throw new IllegalStateException("missing " + path);
			}
			return JsonParser.parseReader(new InputStreamReader(input, StandardCharsets.UTF_8)).getAsJsonObject();
		}
		catch (java.io.IOException e) {
			throw new IllegalStateException(path + ": " + e);
		}
	}
}
