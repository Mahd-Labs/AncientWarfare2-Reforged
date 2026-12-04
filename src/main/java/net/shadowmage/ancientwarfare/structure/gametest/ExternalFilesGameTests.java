package net.shadowmage.ancientwarfare.structure.gametest;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.neoforged.fml.ModList;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.core.registry.RegistryLoader;
import net.shadowmage.ancientwarfare.npc.registry.FactionRegistry;
import net.shadowmage.ancientwarfare.structure.template.StructureTemplateManager;
import net.shadowmage.ancientwarfare.structure.template.load.TemplateLoader;
import net.shadowmage.ancientwarfare.structure.town.TownTemplateManager;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.appender.AbstractAppender;
import org.apache.logging.log4j.core.config.Property;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/*
 * Files an owner adds or changes outside the mod (the config folder): a broken one is left out with an error naming it,
 * the rest loads. Real loader paths: /awstructure reload with files in config/ancientwarfare/structures/included, and
 * RegistryLoader.reload with an override in config/ancientwarfare/registry. The log lines are read from the mod's logger.
 * Not covered: the same files at game start (the same loader code runs from commonSetup).
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class ExternalFilesGameTests {
	private static final String TOWN = "assets/ancientwarfare/template/MohawkyPack1.12.2V72/towns/town_templates/NorskaUnwalledTown.awt";
	private static final String STRUCTURE = "assets/ancientwarfare/template/MohawkyPack1.12.2V72/towns/cosmetic/Undead/UndeadCemetaryFill1.aws";

	/*
	 * collects the mod logger's lines while a test runs. addAppender gives the mod's logger a config of its own (not
	 * additive) when it has none: it is made additive so the lines still reach the game log, and taken away again at
	 * close (as RecruitGiveAndCostsGameTests does), else the mod's log stays silent for the rest of the run
	 */
	private static final class Captured extends AbstractAppender implements AutoCloseable {
		final List<String> lines = Collections.synchronizedList(new ArrayList<>());
		private final org.apache.logging.log4j.core.Logger log = (org.apache.logging.log4j.core.Logger) AncientWarfare.LOG;
		private final boolean ownConfigBefore = log.getContext().getConfiguration().getLoggers().containsKey(log.getName());

		Captured() {
			super("aw-external-files-test", null, null, true, Property.EMPTY_ARRAY);
			start();
			log.addAppender(this);
			if (!ownConfigBefore) {
				log.setAdditive(true);
			}
		}

		@Override
		public void append(LogEvent event) {
			lines.add(event.getLevel() + " " + event.getMessage().getFormattedMessage());
		}

		boolean has(String... parts) {
			synchronized (lines) {
				return lines.stream().anyMatch(l -> java.util.Arrays.stream(parts).allMatch(l::contains));
			}
		}

		@Override
		public void close() {
			log.removeAppender(this);
			if (!ownConfigBefore) {
				log.getContext().getConfiguration().removeLogger(log.getName());
				log.getContext().updateLoggers();
			}
			stop();
		}
	}

	private static List<String> builtIn(String path) throws IOException {
		Path file = ModList.get().getModFileById(AncientWarfare.MOD_ID).getFile().findResource(path.split("/"));
		return new ArrayList<>(Files.readAllLines(file, StandardCharsets.ISO_8859_1));
	}

	private static List<String> replaceLine(List<String> lines, String startsWith, String with) {
		for (int i = 0; i < lines.size(); i++) {
			if (lines.get(i).toLowerCase().startsWith(startsWith.toLowerCase())) {
				lines.set(i, with);
				return lines;
			}
		}
		throw new IllegalStateException("no line " + startsWith);
	}

	private static int lineOf(List<String> lines, String startsWith) {
		for (int i = 0; i < lines.size(); i++) {
			if (lines.get(i).startsWith(startsWith)) {
				return i + 1;
			}
		}
		return -1;
	}

	private static void reload(MinecraftServer server) {
		server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), "awstructure reload");
	}

	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = "automation_empty", batch = "external_files_templates", timeoutTicks = 400)
	public static void includedTemplatesBadOnesAreLeftOutReplacementsAreNamed(GameTestHelper helper) throws IOException {
		MinecraftServer server = helper.getLevel().getServer();
		Path dir = Path.of(TemplateLoader.INCLUDE_DIRECTORY, "gametest_external_files");
		int townsBefore = TownTemplateManager.INSTANCE.getTemplates().size();
		int structuresBefore = StructureTemplateManager.getLoadedTemplates().size();
		List<String> bad = replaceLine(replaceLine(builtIn(TOWN), "name=", "name=GameTestBadTown"), "minSize=", "minSize=eight");
		int badLine = lineOf(bad, "minSize=eight");
		List<String> trimmed = replaceLine(replaceLine(builtIn(TOWN), "name=", "name=GameTestSpacedTown "), "minSize=", " minSize = 8  ");
		List<String> shortLine = builtIn(TOWN);
		replaceLine(shortLine, "name=", "name=GameTestShortLineTown");
		int houses = lineOf(shortLine, "houseStructures:");
		shortLine.add(houses, "NorskaHouseWithNoWeight");
		List<String> sameTown = replaceLine(builtIn(TOWN), "selectionWeight=", "selectionWeight=7");
		boolean towns;
		boolean spaced;
		int sameWeight;
		boolean structureKept;
		int townsAfter;
		int structuresAfter;
		try (Captured log = new Captured()) {
			Files.createDirectories(dir);
			Files.write(dir.resolve("BadTown.awt"), bad, StandardCharsets.ISO_8859_1);
			Files.write(dir.resolve("SpacedTown.awt"), trimmed, StandardCharsets.ISO_8859_1);
			Files.write(dir.resolve("ShortLineTown.awt"), shortLine, StandardCharsets.ISO_8859_1);
			Files.write(dir.resolve("NorskaUnwalledTown.awt"), sameTown, StandardCharsets.ISO_8859_1);
			Files.write(dir.resolve("UndeadCemetaryFill1.aws"), builtIn(STRUCTURE), StandardCharsets.ISO_8859_1);
			reload(server);
			townsAfter = TownTemplateManager.INSTANCE.getTemplates().size();
			structuresAfter = StructureTemplateManager.getLoadedTemplates().size();
			towns = TownTemplateManager.INSTANCE.getTemplate("GameTestBadTown").isEmpty() && TownTemplateManager.INSTANCE.getTemplate("GameTestShortLineTown").isEmpty();
			spaced = TownTemplateManager.INSTANCE.getTemplate("GameTestSpacedTown").filter(t -> t.getMinSize() == 8).isPresent();
			sameWeight = TownTemplateManager.INSTANCE.getTemplate("NorskaUnwalledTown").map(t -> t.getSelectionWeight()).orElse(-1);
			structureKept = StructureTemplateManager.getTemplate("UndeadCemetaryFill1").isPresent();
			String counts = "towns " + townsBefore + " -> " + townsAfter + ", structures " + structuresBefore + " -> " + structuresAfter;
			AncientWarfare.LOG.info("GameTest external files: {}, Norska weight {}", counts, sameWeight);
			helper.assertTrue(structuresAfter == structuresBefore, "the reload did not load every structure template: " + counts);
			helper.assertTrue(townsAfter == townsBefore + 1, "town templates: expected the built-in ones plus GameTestSpacedTown: " + counts);
			helper.assertTrue(towns, "a broken town template was loaded");
			helper.assertTrue(spaced, "the town template with spaces around its header values did not load with minsize 8");
			helper.assertTrue(log.has("ERROR", "BadTown.awt", "line " + badLine, "minsize", "eight"), "no error naming BadTown.awt, line " + badLine + " and the value");
			helper.assertTrue(log.has("ERROR", "ShortLineTown.awt", "line " + (houses + 1), "NorskaHouseWithNoWeight"), "no error naming ShortLineTown.awt and line " + (houses + 1));
			helper.assertTrue(sameWeight == 7, "the included NorskaUnwalledTown did not replace the built-in one (weight " + sameWeight + ")");
			helper.assertTrue(log.has("INFO", "NorskaUnwalledTown", "replaces the built-in town template"), "no line saying the included town template replaces the built-in one");
			helper.assertTrue(structureKept && log.has("INFO", "UndeadCemetaryFill1", "replaces the built-in template"), "no line saying the included structure template replaces the built-in one");
		}
		finally {
			try (java.util.stream.Stream<Path> files = Files.list(dir)) {
				for (Path f : files.toList()) {
					Files.delete(f);
				}
			}
			Files.deleteIfExists(dir);
			reload(server);
		}
		helper.succeed();
	}

	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = "automation_empty", batch = "external_files_registry", timeoutTicks = 200)
	public static void registryOverrideThatFailsHalfwayLoadsTheBuiltInFile(GameTestHelper helper) throws IOException {
		Path override = FMLPaths.CONFIGDIR.get().resolve("ancientwarfare").resolve("registry").resolve("npc").resolve("factions.json");
		Path builtIn = ModList.get().getModFileById(AncientWarfare.MOD_ID).getFile().findResource("assets", AncientWarfare.MOD_ID, "registry", "npc", "factions.json");
		int empireBefore = FactionRegistry.getFaction("empire").getColor();
		int countBefore = FactionRegistry.getFactionNames().size();
		com.google.gson.JsonObject json = com.google.gson.JsonParser.parseString(Files.readString(builtIn)).getAsJsonObject();
		com.google.gson.JsonArray factions = json.getAsJsonArray("factions");
		//the first faction is changed, the second has a name of the wrong type: the file fails halfway
		factions.get(0).getAsJsonObject().addProperty("color", "123456");
		factions.get(1).getAsJsonObject().add("name", new com.google.gson.JsonArray());
		helper.assertTrue("empire".equals(factions.get(0).getAsJsonObject().get("name").getAsString()), "the first faction of the built-in file is not empire");
		int empireAfter;
		int countAfter;
		try (Captured log = new Captured()) {
			Files.createDirectories(override.getParent());
			Files.writeString(override, json.toString());
			RegistryLoader.reload("factions");
			empireAfter = FactionRegistry.getFaction("empire").getColor();
			countAfter = FactionRegistry.getFactionNames().size();
			AncientWarfare.LOG.info("GameTest external files: empire colour {} -> {}, factions {} -> {}", Integer.toHexString(empireBefore), Integer.toHexString(empireAfter), countBefore, countAfter);
			helper.assertTrue(empireAfter == empireBefore, "the half-read override stayed: empire colour " + Integer.toHexString(empireAfter) + " instead of the built-in " + Integer.toHexString(empireBefore));
			helper.assertTrue(countAfter == countBefore, "factions " + countBefore + " -> " + countAfter);
			helper.assertTrue(log.has("ERROR", "factions.json", "the built-in", "loaded instead"), "no error naming the override and that the built-in file is loaded instead");
		}
		finally {
			Files.deleteIfExists(override);
			RegistryLoader.reload("factions");
		}
		helper.succeed();
	}
}
