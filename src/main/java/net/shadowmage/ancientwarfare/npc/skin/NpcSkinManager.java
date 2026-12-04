package net.shadowmage.ancientwarfare.npc.skin;

import net.minecraft.resources.ResourceLocation;
import net.neoforged.fml.ModList;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.npc.config.AWNPCStatics;

import java.io.BufferedReader;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/*
 * Port notes: 1.12 walked assets/ancientwarfare/skin_pack in the mod file (and config/ancientwarfare/npc/skins) and
 * registered every png as a dynamic texture "ancientwarfare:skinpack/<file>". In 1.21.1 the pack files are ordinary
 * resources, so a skin is simply the texture "ancientwarfare:skin_pack/<file>" (file names lower-cased, see
 * skin_pack/_renamed.txt) and no image loading is needed; this class is common code (the type lists are needed by
 * the containers as well). Files are listed in sorted order (1.12: directory order of the jar).
 * Skins from config/ancientwarfare/npc/skins are loaded by each client (loadConfigSkins, as 1.12). Player-name skins are looked up by each client as player
 * heads are (PlayerSkinCache); until a name resolves, or when it never does, a "player" skin falls back to the default
 * as it did in 1.12 when the profile could not be loaded.
 */
public class NpcSkinManager {
	private NpcSkinManager() {}

	private static final HashMap<String, List<ResourceLocation>> npcSkins = new HashMap<>();

	private static final Random rng = new Random();

	private static final String DEFAULT_SKINS = "assets/ancientwarfare/skin_pack";

	/* player-name skins: resolved by each client (PlayerSkinCache, fetch installed by AncientWarfareNPCClient) */
	public static Function<String, Optional<ResourceLocation>> playerSkinLookup = PlayerSkinCache::texture;

	public static Optional<ResourceLocation> getPlayerSkin(String playerName) {
		return playerSkinLookup.apply(playerName);
	}

	public static Optional<ResourceLocation> getNpcTexture(String type, long idlsb) {
		rng.setSeed(idlsb);
		return npcSkins.containsKey(type) ? Optional.of(npcSkins.get(type).get(rng.nextInt(npcSkins.get(type).size()))) : Optional.empty();
	}

	public static void loadSkins() {
		npcSkins.clear();
		if (AWNPCStatics.loadDefaultSkinPack) {
			try {
				Path root = ModList.get().getModFileById(AncientWarfare.MOD_ID).getFile().findResource(DEFAULT_SKINS);
				loadSkinsFromSource(root);
			}
			catch (Exception e) {
				AncientWarfare.LOG.error("Error loading default skin pack: ", e);
			}
		}
	}

	private static void loadSkinsFromSource(Path root) throws IOException {
		if (!Files.exists(root)) {
			return;
		}
		HashMap<String, Set<String>> imageMap = new HashMap<>();
		Path fPath = root.resolve("skin_pack.meta");
		if (Files.exists(fPath)) {
			try (BufferedReader reader = Files.newBufferedReader(fPath)) {
				readImageMap(reader, imageMap);
			}
		}
		List<String> files;
		try (Stream<Path> stream = Files.list(root)) {
			files = stream.map(p -> p.getFileName().toString()).filter(n -> n.endsWith(".png")).sorted().collect(Collectors.toList());
		}
		for (String relative : files) {
			if (!ResourceLocation.isValidPath("skin_pack/" + relative)) {
				continue;
			}
			List<String> skinMappings = imageMap.entrySet().stream().filter(e -> e.getValue().contains(relative))
					.map(Map.Entry::getKey).sorted().collect(Collectors.toList());
			ResourceLocation skinRegistryName = ResourceLocation.fromNamespaceAndPath(AncientWarfare.MOD_ID, "skin_pack/" + relative);
			if (!skinMappings.isEmpty()) {
				skinMappings.forEach(skinMapping -> addNpcSkin(skinMapping, skinRegistryName));
			} else {
				addNpcSkin("custom", skinRegistryName);
			}
		}
	}

	private static void readImageMap(BufferedReader br, HashMap<String, Set<String>> imageMap) throws IOException {
		String line;
		while ((line = br.readLine()) != null) {
			String[] lineBits = line.trim().split("=");
			if (lineBits.length > 1) {
				if (!imageMap.containsKey(lineBits[0])) {
					imageMap.put(lineBits[0], new HashSet<>());
				}
				imageMap.get(lineBits[0]).add(lineBits[1]);
			}
		}
	}

	private static void addNpcSkin(String npcType, ResourceLocation texture) {
		if (!npcSkins.containsKey(npcType)) {
			npcSkins.put(npcType, new ArrayList<>());
		}
		if (!npcSkins.get(npcType).contains(texture)) {
			npcSkins.get(npcType).add(texture);
		}
	}

	/* a file of the skins folder that was not loaded, and why (also logged) */
	public record SkinProblem(String file, String reason) {}

	/*
	 * Client side, as 1.12 (NpcClientProxy.loadSkins): every .png file in the folder and its sub folders becomes a skin.
	 * A skin_pack.meta file at the top of the folder maps types to files, one "type=relative/path.png" per line; a png it
	 * does not name is of type "custom". The texture name is "ancientwarfare:skin_pack/<relative path>" lower-cased with
	 * spaces as '_', the name the 1.12 skin settings of saved NPCs are upgraded to (NpcSkinSettings), so a 1.12 world's
	 * NPCs with a skin of the folder keep it. register uploads the image and says whether it could be read. Files that
	 * cannot be read or named are left out with a log line naming them.
	 */
	public static List<SkinProblem> loadConfigSkins(Path folder, java.util.function.BiPredicate<ResourceLocation, java.io.InputStream> register) {
		List<SkinProblem> problems = new ArrayList<>();
		if (!Files.isDirectory(folder)) {
			return problems;
		}
		HashMap<String, Set<String>> imageMap = new HashMap<>();
		Path meta = folder.resolve("skin_pack.meta");
		if (Files.exists(meta)) {
			try (BufferedReader reader = Files.newBufferedReader(meta)) {
				readImageMap(reader, imageMap);
			}
			catch (IOException | RuntimeException e) {
				problems.add(new SkinProblem("skin_pack.meta", "could not be read, every skin of the folder is of type custom: " + e));
				imageMap.clear();
			}
		}
		List<Path> files;
		try (Stream<Path> walk = Files.walk(folder)) {
			files = walk.filter(Files::isRegularFile).filter(f -> f.getFileName().toString().endsWith(".png")).sorted().collect(Collectors.toList());
		}
		catch (IOException e) {
			problems.add(new SkinProblem(folder.toString(), "the folder could not be listed: " + e));
			files = List.of();
		}
		for (Path file : files) {
			String relative = folder.relativize(file).toString().replace('\\', '/');
			String path = "skin_pack/" + relative.toLowerCase(java.util.Locale.ROOT).replace(' ', '_');
			if (!ResourceLocation.isValidPath(path)) {
				problems.add(new SkinProblem(relative, "the name may only hold letters, digits, spaces and _ - . /"));
				continue;
			}
			ResourceLocation texture = ResourceLocation.fromNamespaceAndPath(AncientWarfare.MOD_ID, path);
			boolean loaded;
			try (java.io.InputStream in = Files.newInputStream(file)) {
				loaded = register.test(texture, in);
			}
			catch (IOException | RuntimeException e) {
				loaded = false;
			}
			if (!loaded) {
				problems.add(new SkinProblem(relative, "not a readable png image"));
				continue;
			}
			List<String> skinMappings = imageMap.entrySet().stream().filter(e -> e.getValue().contains(relative)).map(Map.Entry::getKey).sorted().collect(Collectors.toList());
			if (!skinMappings.isEmpty()) {
				skinMappings.forEach(skinMapping -> addNpcSkin(skinMapping, texture));
			} else {
				addNpcSkin("custom", texture);
			}
		}
		for (SkinProblem problem : problems) {
			AncientWarfare.LOG.error("NPC skin {} in {} was not loaded: {}", problem.file(), folder, problem.reason());
		}
		return problems;
	}

	public static Set<String> getSkinTypes() {
		return npcSkins.keySet();
	}

	public static List<ResourceLocation> getTypeSkins(String typeName) {
		return npcSkins.getOrDefault(typeName, new ArrayList<>());
	}
}
