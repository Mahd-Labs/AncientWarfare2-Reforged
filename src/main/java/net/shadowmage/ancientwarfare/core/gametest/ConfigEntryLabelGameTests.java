package net.shadowmage.ancientwarfare.core.gametest;

import com.electronwill.nightconfig.core.UnmodifiableConfig;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.config.ModConfigs;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.shadowmage.ancientwarfare.AncientWarfare;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/*
 * Inside the mod's settings screens (NeoForge's ConfigurationScreen) every section and every entry has a readable
 * label in English and German: ConfigurationSectionScreen.getTranslationKey names an entry by its own translation key,
 * else a section by the spec's level key, else "<modid>.configuration.<name>". Without a lang entry the screen shows
 * that raw key (cut off at "ancientwarfare.configuratio..."). The tooltips fall back to each entry's comment.
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class ConfigEntryLabelGameTests {
	private static final String TEMPLATE = "core_empty";

	/* the label keys of every section and entry under level, as ConfigurationSectionScreen asks for them */
	private static void walk(ModConfigSpec spec, UnmodifiableConfig level, List<String> path, Set<String> keys) {
		for (UnmodifiableConfig.Entry e : level.entrySet()) {
			List<String> p = new ArrayList<>(path);
			p.add(e.getKey());
			Object v = e.getValue();
			if (v instanceof ModConfigSpec.ValueSpec vs) {
				keys.add(vs.getTranslationKey() != null ? vs.getTranslationKey() : AncientWarfare.MOD_ID + ".configuration." + e.getKey());
			} else if (v instanceof UnmodifiableConfig sub) {
				String k = spec.getLevelTranslationKey(p);
				keys.add(k != null ? k : AncientWarfare.MOD_ID + ".configuration." + e.getKey());
				walk(spec, sub, p, keys);
			}
		}
	}

	public static Set<String> labelKeys() {
		Set<String> keys = new TreeSet<>();
		for (ModConfig config : ModConfigs.getModConfigs(AncientWarfare.MOD_ID)) {
			if (config.getSpec() instanceof ModConfigSpec spec) {
				walk(spec, spec.getSpec(), List.of(), keys);
			}
		}
		return keys;
	}

	private static JsonObject lang(String code) throws Exception {
		try (InputStream in = ConfigEntryLabelGameTests.class.getResourceAsStream("/assets/" + AncientWarfare.MOD_ID + "/lang/" + code + ".json")) {
			if (in == null) {
				throw new IllegalStateException("no " + code + ".json on the class path");
			}
			return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
		}
	}

	@GameTest(template = TEMPLATE)
	public static void configEntriesHaveLabels(GameTestHelper helper) throws Exception {
		Set<String> keys = labelKeys();
		if (keys.size() < 50) {
			helper.fail("expected the sections and entries of all config files, found " + keys.size());
		}
		List<String> problems = new ArrayList<>();
		for (String code : List.of("en_us", "de_de")) {
			JsonObject lang = lang(code);
			for (String key : keys) {
				if (!lang.has(key)) {
					problems.add(code + " missing " + key);
				} else {
					String label = lang.get(key).getAsString();
					if (label.isBlank() || label.equals(key) || label.startsWith(AncientWarfare.MOD_ID + ".")) {
						problems.add(code + " raw " + key);
					}
				}
			}
		}
		if (!problems.isEmpty()) {
			helper.fail(problems.size() + " of " + keys.size() + " labels missing or raw (first 20): " + problems.subList(0, Math.min(20, problems.size())));
		}
		helper.succeed();
	}

	/*
	 * Widths in the vanilla font (assets/minecraft/font, default): glyph advance in GUI px, shadow not counted; the same
	 * table the screen specs are measured with. Characters not listed are 6 px (most letters, digits, umlauts).
	 */
	private static final String W2 = "!,.:;|i'", W3 = "l`", W4 = "It[] ", W5 = "fk<>(){}*\"", W7 = "@~";

	public static int width(String s) {
		int w = 0;
		for (char c : s.toCharArray()) {
			w += c == '\u00b7' ? 2 : c == '\u2026' ? 6 : W2.indexOf(c) >= 0 ? 2 : W3.indexOf(c) >= 0 ? 3 : W4.indexOf(c) >= 0 ? 4 : W5.indexOf(c) >= 0 ? 5 : W7.indexOf(c) >= 0 ? 7 : 6;
		}
		return w;
	}

	/* an entry's label: a StringWidget of Button.DEFAULT_WIDTH, cut with "..." beyond it */
	static final int ROW = 150;
	/*
	 * a section screen's title, "<parent title> > <section>", drawn centred and cut at the screen edge: the width of a
	 * 1280 x 720 window at GUI scale 3
	 */
	static final int SCREEN = 426;

	private static void fit(ModConfigSpec spec, UnmodifiableConfig level, List<String> path, String crumb, JsonObject lang, String code, List<String> problems) {
		for (UnmodifiableConfig.Entry e : level.entrySet()) {
			List<String> p = new ArrayList<>(path);
			p.add(e.getKey());
			Object v = e.getValue();
			String key;
			boolean section = v instanceof UnmodifiableConfig;
			//a list is a row like a section's ("<label>...") and opens its own screen with a breadcrumb title
			boolean list = v instanceof ModConfigSpec.ListValueSpec;
			if (v instanceof ModConfigSpec.ValueSpec vs) {
				key = vs.getTranslationKey() != null ? vs.getTranslationKey() : AncientWarfare.MOD_ID + ".configuration." + e.getKey();
			} else if (section) {
				String k = spec.getLevelTranslationKey(p);
				key = k != null ? k : AncientWarfare.MOD_ID + ".configuration." + e.getKey();
			} else {
				continue;
			}
			if (!lang.has(key)) {
				continue; //configEntriesHaveLabels reports it
			}
			String label = lang.get(key).getAsString();
			//a section's or list's row reads "<label>..." (neoforge.configuration.uitext.section)
			int w = width(section || list ? label + "..." : label);
			if (w > ROW) {
				problems.add(code + " " + key + " \"" + label + "\" " + w + " px > " + ROW);
			}
			if (section || list) {
				//breadcrumb.order "%1$s %2$s %3$s", the separator ">" in bold (1 px wider)
				String title = crumb + " > " + label;
				int tw = width(title) + 1;
				if (tw > SCREEN) {
					problems.add(code + " title \"" + title + "\" " + tw + " px > " + SCREEN);
				}
				if (section) {
					fit(spec, (UnmodifiableConfig) v, p, title, lang, code, problems);
				}
			}
		}
	}

	/* every section and entry label fits its row, and every section screen's title fits the screen, in English and German */
	@GameTest(template = TEMPLATE)
	public static void configLabelsFitTheirRow(GameTestHelper helper) throws Exception {
		List<String> problems = new ArrayList<>();
		int files = 0;
		for (String code : List.of("en_us", "de_de")) {
			JsonObject lang = lang(code);
			for (ModConfig config : ModConfigs.getModConfigs(AncientWarfare.MOD_ID)) {
				if (config.getSpec() instanceof ModConfigSpec spec) {
					String file = config.getFileName().replaceAll("[^a-zA-Z0-9]+", ".").replaceFirst("^\\.", "").replaceFirst("\\.$", "").toLowerCase(java.util.Locale.ENGLISH);
					String titleKey = AncientWarfare.MOD_ID + ".configuration.section." + file + ".title";
					if (!lang.has(titleKey)) {
						problems.add(code + " missing " + titleKey);
						continue;
					}
					files++;
					fit(spec, spec.getSpec(), List.of(), lang.get(titleKey).getAsString(), lang, code, problems);
				}
			}
		}
		if (files < 2) {
			helper.fail("expected the config files in both languages, found " + files);
		}
		if (!problems.isEmpty()) {
			problems.forEach(line -> AncientWarfare.LOG.warn("CONFIG_LABEL_WIDTH {}", line));
			helper.fail(problems.size() + " config labels or titles too wide (all in the log, CONFIG_LABEL_WIDTH; first 10): " + problems.subList(0, Math.min(10, problems.size())));
		}
		helper.succeed();
	}
}
