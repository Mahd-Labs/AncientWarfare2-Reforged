package net.shadowmage.ancientwarfare.core.gametest;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.core.compat.ipn.IpnHints;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

/*
 * Inventory Profiles Next hints: which classes they name, and that the file is replaced only while nobody edited it.
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class IpnGameTests {
	private static final String TEMPLATE = "core_empty";

	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE)
	public static void ipnHintsNameOurScreensAndMenus(GameTestHelper helper) {
		Set<String> names = IpnHints.classNames();
		for (String expected : List.of(
				"net.shadowmage.ancientwarfare.npc.container.ContainerNpcInventory",
				"net.shadowmage.ancientwarfare.npc.gui.GuiNpcInventory",
				"net.shadowmage.ancientwarfare.automation.container.ContainerWorksiteCropFarm",
				"net.shadowmage.ancientwarfare.automation.gui.GuiWorksiteCropFarm",
				"net.shadowmage.ancientwarfare.automation.container.ContainerWarehouseControl",
				"net.shadowmage.ancientwarfare.automation.gui.GuiWarehouseControl")) {
			check(names.contains(expected), "the hints name " + expected);
		}
		for (String sortable : List.of("net.shadowmage.ancientwarfare.core.container.ContainerBackpack",
				"net.shadowmage.ancientwarfare.core.gui.GuiBackpack")) {
			check(!names.contains(sortable), "the hints leave out " + sortable);
		}
		check(names.size() > 60, "the hints name every screen and menu (" + names.size() + ")");
		check(!names.contains("net.shadowmage.ancientwarfare.npc.gui.GuiWorkOrder"), "a screen without slots is not named (IPN would show its buttons beside it)");
		check(names.contains("net.shadowmage.ancientwarfare.structure.gui.GuiStructureScanner"), "a screen with slots in one of its uses stays named");
		JsonObject json = JsonParser.parseString(IpnHints.hintsJson(names)).getAsJsonObject();
		check(json.size() == names.size(), "one entry per class");
		check(json.getAsJsonObject("net.shadowmage.ancientwarfare.npc.container.ContainerNpcInventory").get("playerSideOnly").getAsBoolean(),
				"the entries are player side only");
		JsonObject buttons = json.getAsJsonObject("net.shadowmage.ancientwarfare.automation.gui.GuiWarehouseControl").getAsJsonObject("buttonHints");
		check(buttons.getAsJsonObject("SORT").get("horizontalOffset").getAsInt() == -43
				&& buttons.getAsJsonObject("SORT_ROWS").get("bottom").getAsInt() == -24
				&& buttons.has("MOVE_TO_CONTAINER") && buttons.has("CONTINUOUS_CRAFTING"),
				"the buttons are moved beside the panel: " + buttons);
		helper.succeed();
	}

	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE)
	public static void ipnHintsFileReplacedOnlyWhileUnedited(GameTestHelper helper) {
		Path dir = null;
		try {
			dir = Files.createTempDirectory("aw-ipn-hints");
			Path hints = dir.resolve("integrationHints").resolve("ancientwarfare.json");
			Path hash = dir.resolve("ancientwarfare").resolve("ipn-hints.sha256");
			IpnHints.write(hints, hash, "{\"a\": {}}\n");
			check(Files.readString(hints, StandardCharsets.UTF_8).equals("{\"a\": {}}\n"), "a missing file is written");
			IpnHints.write(hints, hash, "{\"b\": {}}\n");
			check(Files.readString(hints, StandardCharsets.UTF_8).equals("{\"b\": {}}\n"), "an unedited file is replaced");
			Files.writeString(hints, "{\"edited\": {}}\n", StandardCharsets.UTF_8);
			IpnHints.write(hints, hash, "{\"c\": {}}\n");
			check(Files.readString(hints, StandardCharsets.UTF_8).equals("{\"edited\": {}}\n"), "an edited file is kept");
			Files.delete(hash);
			Files.delete(hints);
			Files.writeString(hints, "{\"own\": {}}\n", StandardCharsets.UTF_8);
			IpnHints.write(hints, hash, "{\"c\": {}}\n");
			check(Files.readString(hints, StandardCharsets.UTF_8).equals("{\"own\": {}}\n"), "a file this did not write is kept");
			//our config folder reset (the hash gone): a file that holds only our classes, player side only, is still ours
			Files.writeString(hints, "{\"net.shadowmage.ancientwarfare.npc.gui.GuiNpcInventory\": {\"playerSideOnly\": true}}\n", StandardCharsets.UTF_8);
			IpnHints.write(hints, hash, "{\"d\": {}}\n");
			check(Files.readString(hints, StandardCharsets.UTF_8).equals("{\"d\": {}}\n"), "a file plainly ours is replaced without its hash");
			//a crash between the two writes of an update: new hints, old hash. The next start heals the hash, and the
			//update after that still replaces the file (it was not taken for a hand edit)
			Files.writeString(hints, "{\"e\": {}}\n", StandardCharsets.UTF_8);
			IpnHints.write(hints, hash, "{\"e\": {}}\n");
			IpnHints.write(hints, hash, "{\"f\": {}}\n");
			check(Files.readString(hints, StandardCharsets.UTF_8).equals("{\"f\": {}}\n"), "a crash between the two writes is healed");
			check(!Files.exists(hints.resolveSibling("ancientwarfare.json.tmp")), "no temporary file is left");
		}
		catch (IOException e) {
			throw new GameTestAssertException("temporary files: " + e);
		}
		finally {
			if (dir != null) {
				try (Stream<Path> files = Files.walk(dir)) {
					files.sorted(Comparator.reverseOrder()).forEach(p -> p.toFile().delete());
				}
				catch (IOException ignored) {
				}
			}
		}
		helper.succeed();
	}

	private static void check(boolean condition, String message) {
		if (!condition) {
			throw new GameTestAssertException(message);
		}
	}
}
