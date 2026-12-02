package net.shadowmage.ancientwarfare.core.compat.ipn;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import net.neoforged.fml.ModList;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforgespi.language.ModFileScanData;
import net.shadowmage.ancientwarfare.AncientWarfare;
import org.objectweb.asm.Type;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HashMap;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/*
 * Inventory Profiles Next (client-only, optional) sorts and moves items on every container screen. On our screens the
 * other side is not a chest: an NPC's equipment, a worksite's input and output. IPN's own sort put the player's items
 * there. IPN reads per-class "integration hints" from JSON files in its config folder when the player joins a world;
 * this writes one for our screens and menus, so IPN only works on the player's side of them, with its buttons beside
 * the panel (see BUTTONS). No code dependency on IPN: without it, nothing is written.
 *
 * The file is ours only while it is unchanged: IPN's own hint editor saves edits for our screens into the same file,
 * so it is rewritten only when it is missing or still holds exactly what this wrote last time.
 */
public final class IpnHints {
	public static final String IPN_MOD_ID = "inventoryprofilesnext";
	private static final String SCREEN_ROOT = "net.shadowmage.ancientwarfare.core.gui.GuiContainerBase";
	private static final String MENU_ROOT = "net.shadowmage.ancientwarfare.core.container.ContainerBase";
	//plain storage, where sorting both sides is what a player wants
	private static final Set<String> SORTABLE = Set.of(
			"net.shadowmage.ancientwarfare.core.gui.GuiBackpack",
			"net.shadowmage.ancientwarfare.core.container.ContainerBackpack",
			"net.shadowmage.ancientwarfare.structure.gui.GuiLootBasket",
			"net.shadowmage.ancientwarfare.structure.container.ContainerLootBasket");
	/*
	 * screens whose menu has no slots at all (order items, settings screens). A player-side-only hint would make IPN add
	 * its buttons beside them, where there is nothing to sort, so they are not named. The GUI pass checks this list
	 * against every screen it opens (ShowcaseGuis), so it cannot go stale.
	 */
	public static final Set<String> NO_SLOT_SCREENS = Set.of(
			"net.shadowmage.ancientwarfare.automation.gui.GuiChunkLoaderDeluxe",
			"net.shadowmage.ancientwarfare.automation.gui.GuiWorksiteAnimalControl",
			"net.shadowmage.ancientwarfare.automation.gui.GuiWorksiteBoundsAdjust",
			"net.shadowmage.ancientwarfare.automation.gui.GuiWorksiteFishControl",
			"net.shadowmage.ancientwarfare.automation.gui.GuiWorksiteInventorySideSelection",
			"net.shadowmage.ancientwarfare.automation.gui.GuiWorksiteQuarryBounds",
			"net.shadowmage.ancientwarfare.automation.gui.GuiWorksiteWorkers",
			"net.shadowmage.ancientwarfare.core.gui.manual.GuiManual",
			"net.shadowmage.ancientwarfare.npc.gui.GuiCapitalView",
			"net.shadowmage.ancientwarfare.npc.gui.GuiNpcBard",
			"net.shadowmage.ancientwarfare.npc.gui.GuiNpcCreativeControls",
			"net.shadowmage.ancientwarfare.npc.gui.GuiNpcFactionBard",
			"net.shadowmage.ancientwarfare.npc.gui.GuiWorkOrder",
			"net.shadowmage.ancientwarfare.structure.gui.GuiDimensionSelection",
			"net.shadowmage.ancientwarfare.structure.gui.GuiGateControl",
			"net.shadowmage.ancientwarfare.structure.gui.GuiGateControlCreative",
			"net.shadowmage.ancientwarfare.structure.gui.GuiLootChestPlacer",
			"net.shadowmage.ancientwarfare.structure.gui.GuiModSelection",
			"net.shadowmage.ancientwarfare.structure.gui.GuiSoundBlock",
			"net.shadowmage.ancientwarfare.structure.gui.GuiSoundSelect",
			"net.shadowmage.ancientwarfare.structure.gui.GuiSpawnerAdvanced",
			"net.shadowmage.ancientwarfare.structure.gui.GuiSpawnerAdvancedAddEntity",
			"net.shadowmage.ancientwarfare.structure.gui.GuiSpawnerAdvancedEntitySelection",
			"net.shadowmage.ancientwarfare.structure.gui.GuiStake",
			"net.shadowmage.ancientwarfare.structure.gui.GuiStatue",
			"net.shadowmage.ancientwarfare.structure.gui.GuiStructureBiomeSelection",
			"net.shadowmage.ancientwarfare.structure.gui.GuiStructureIncorrectName",
			"net.shadowmage.ancientwarfare.structure.gui.GuiStructureValidationSettings",
			"net.shadowmage.ancientwarfare.structure.gui.GuiTownSelection",
			"net.shadowmage.ancientwarfare.vehicle.gui.GuiVehicleAmmoSelection");
	/*
	 * screens that have slots in one use and none in another: kept named. The scanner (on its block, or from the item);
	 * the list picker (it holds its parent screen's container, or a detached one without slots).
	 */
	public static final Set<String> SLOTS_VARY = Set.of("net.shadowmage.ancientwarfare.structure.gui.GuiStructureScanner",
			"net.shadowmage.ancientwarfare.core.gui.GuiSelectFromList");

	private IpnHints() {}

	public static void writeIfIpnPresent() {
		if (!ModList.get().isLoaded(IPN_MOD_ID)) {
			return;
		}
		try {
			Path config = FMLPaths.CONFIGDIR.get();
			write(config.resolve(IPN_MOD_ID).resolve("integrationHints").resolve(AncientWarfare.MOD_ID + ".json"),
					config.resolve(AncientWarfare.MOD_ID).resolve("ipn-hints.sha256"), hintsJson(classNames()));
		}
		catch (IOException | RuntimeException e) {
			AncientWarfare.LOG.warn("Could not write the Inventory Profiles Next hints for Ancient Warfare screens", e);
		}
	}

	/*
	 * every class of this mod that extends GuiContainerBase or ContainerBase, from the mod file's scan data (no class
	 * is loaded), minus the plain storage ones
	 */
	public static Set<String> classNames() {
		Map<String, String> parents = new HashMap<>();
		for (ModFileScanData.ClassData data : ModList.get().getModFileById(AncientWarfare.MOD_ID).getFile().getScanResult().getClasses()) {
			parents.put(data.clazz().getClassName(), data.parent() == null ? null : data.parent().getClassName());
		}
		Set<String> names = new TreeSet<>();
		for (String name : parents.keySet()) {
			if (!SORTABLE.contains(name) && !NO_SLOT_SCREENS.contains(name) && extendsRoot(name, parents)) {
				names.add(name);
			}
		}
		return names;
	}

	private static boolean extendsRoot(String name, Map<String, String> parents) {
		Set<String> seen = new HashSet<>();
		String current = name;
		while (current != null && seen.add(current)) {
			if (current.equals(SCREEN_ROOT) || current.equals(MENU_ROOT)) {
				return true;
			}
			current = parents.get(current);
		}
		return false;
	}

	/*
	 * IPN puts its buttons at fixed distances from the panel's bottom-right corner, made for vanilla layouts (the player
	 * inventory at the bottom). Our panels have rows under or beside it, so the buttons covered our fields and slots.
	 * These move them into one column just outside the panel's right edge, whatever the layout. IPN's defaults for a
	 * player-side-only screen: the move arrow at bottom 97 / right 7, the sort buttons at bottom 85 / right 7, 19, 31
	 * (rows, columns, sort; fewer when the player hides some), the checkbox at bottom 113 / right 31. Each offset brings
	 * its button to right -12 (2 to 12 pixels right of the panel), and the sort buttons are stacked 12 pixels apart.
	 * A hidden button only moves the ones after it further right, still outside.
	 */
	private static final String[][] BUTTONS = {
			//button, horizontalOffset, bottom
			{"CONTINUOUS_CRAFTING", "-43", "0"},
			{"MOVE_TO_CONTAINER", "-19", "0"},
			{"SORT", "-43", "0"},
			{"SORT_COLUMNS", "-31", "-12"},
			{"SORT_ROWS", "-19", "-24"},
	};

	public static String hintsJson(Set<String> names) {
		JsonObject root = new JsonObject();
		for (String name : names) {
			JsonObject hint = new JsonObject();
			hint.addProperty("playerSideOnly", true);
			JsonObject buttons = new JsonObject();
			for (String[] button : BUTTONS) {
				JsonObject position = new JsonObject();
				position.addProperty("horizontalOffset", Integer.parseInt(button[1]));
				position.addProperty("top", 0);
				position.addProperty("bottom", Integer.parseInt(button[2]));
				buttons.add(button[0], position);
			}
			hint.add("buttonHints", buttons);
			root.add(name, hint);
		}
		return new GsonBuilder().setPrettyPrinting().create().toJson(root) + "\n";
	}

	public static void write(Path hintsFile, Path hashFile, String content) throws IOException {
		if (Files.exists(hintsFile)) {
			String current = Files.readString(hintsFile, StandardCharsets.UTF_8);
			if (current.equals(content)) {
				//up to date; heal a hash that a crash between the two writes left behind (hints written, hash not yet)
				String hash = Files.exists(hashFile) ? Files.readString(hashFile, StandardCharsets.UTF_8).trim() : "";
				if (!hash.isEmpty() && !hash.equals(sha256(content))) {
					writeAtomically(hashFile, sha256(content) + "\n");
				}
				return;
			}
			String written = Files.exists(hashFile) ? Files.readString(hashFile, StandardCharsets.UTF_8).trim() : "";
			//without the hash file (a reset of our config folder) a file that is plainly ours is still ours
			boolean ours = written.isEmpty() ? looksLikeOurs(current) : sha256(current).equals(written);
			if (!ours) {
				AncientWarfare.LOG.info("{} was changed by hand or by IPN's hint editor; leaving it as it is", hintsFile);
				return;
			}
		}
		Files.createDirectories(hintsFile.getParent());
		Files.createDirectories(hashFile.getParent());
		//the hints first, then the hash, each written whole and moved into place: a crash in between leaves the new
		//hints with the old hash, which the next start sees as up to date and heals (above); a hand-edited file
		//(hash = what we wrote, file different) is still left alone
		writeAtomically(hintsFile, content);
		writeAtomically(hashFile, sha256(content) + "\n");
	}

	private static void writeAtomically(Path file, String text) throws IOException {
		Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
		Files.writeString(tmp, text, StandardCharsets.UTF_8);
		try {
			Files.move(tmp, file, java.nio.file.StandardCopyOption.REPLACE_EXISTING, java.nio.file.StandardCopyOption.ATOMIC_MOVE);
		}
		catch (java.nio.file.AtomicMoveNotSupportedException e) {
			Files.move(tmp, file, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
		}
	}

	/* a hints file with only our classes, each player-side only: what this writes (any version of it) */
	static boolean looksLikeOurs(String text) {
		try {
			com.google.gson.JsonElement root = com.google.gson.JsonParser.parseString(text);
			if (!root.isJsonObject() || root.getAsJsonObject().isEmpty()) {
				return false;
			}
			for (java.util.Map.Entry<String, com.google.gson.JsonElement> entry : root.getAsJsonObject().entrySet()) {
				if (!entry.getKey().startsWith("net.shadowmage.ancientwarfare.") || !entry.getValue().isJsonObject()) {
					return false;
				}
				com.google.gson.JsonElement side = entry.getValue().getAsJsonObject().get("playerSideOnly");
				if (side == null || !side.isJsonPrimitive() || !side.getAsBoolean()) {
					return false;
				}
			}
			return true;
		}
		catch (RuntimeException e) {
			return false;
		}
	}

	private static String sha256(String text) {
		try {
			return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8)));
		}
		catch (NoSuchAlgorithmException e) {
			throw new IllegalStateException(e);
		}
	}
}
