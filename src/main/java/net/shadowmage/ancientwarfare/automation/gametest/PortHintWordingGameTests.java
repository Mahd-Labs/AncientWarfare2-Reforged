package net.shadowmage.ancientwarfare.automation.gametest;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.shadowmage.ancientwarfare.AncientWarfare;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Map;

/*
 * The Warehouse Port's AE2 hints say what happens: an In port on a high-priority storage bus gets what the network
 * takes in, and an import bus on an Out port takes only what its network can hold (it loses nothing).
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class PortHintWordingGameTests {
	private static final Map<String, Map<String, String>> EXPECTED = Map.of(
			"en_us", Map.of(
					"guistrings.port.book.priority", "An In port on a high-priority storage bus gets everything the network takes in. Use the filter or a low priority.",
					"guistrings.port.book.giveback", "An import bus on an Out port takes only what its network can hold."),
			"de_de", Map.of(
					"guistrings.port.book.priority", "Ein Rein-Anschluss an einem Speicherbus mit hoher Priorität nimmt alles, was neu ins Netz kommt. Filter oder niedrige Priorität nutzen.",
					"guistrings.port.book.giveback", "Ein Importbus an einem Raus-Anschluss nimmt nur, was sein Netz fassen kann."));

	@GameTest(template = "core_empty")
	public static void portHintsSayWhatHappens(GameTestHelper helper) throws Exception {
		for (Map.Entry<String, Map<String, String>> lang : EXPECTED.entrySet()) {
			JsonObject json;
			try (InputStream in = PortHintWordingGameTests.class.getResourceAsStream("/assets/" + AncientWarfare.MOD_ID + "/lang/" + lang.getKey() + ".json")) {
				if (in == null) {
					helper.fail("no " + lang.getKey() + ".json on the class path");
					return;
				}
				json = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
			}
			for (Map.Entry<String, String> e : lang.getValue().entrySet()) {
				String now = json.has(e.getKey()) ? json.get(e.getKey()).getAsString() : null;
				if (!e.getValue().equals(now)) {
					helper.fail(lang.getKey() + " " + e.getKey() + " reads: " + now);
				}
			}
		}
		helper.succeed();
	}
}
