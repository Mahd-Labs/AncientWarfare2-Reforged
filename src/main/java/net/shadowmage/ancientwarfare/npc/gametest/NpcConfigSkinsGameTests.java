package net.shadowmage.ancientwarfare.npc.gametest;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.npc.skin.NpcSkinManager;
import net.shadowmage.ancientwarfare.npc.skin.NpcSkinSettings;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/*
 * Skins from config/ancientwarfare/npc/skins, as 1.12 read them: png files of the folder and its sub folders, typed by a
 * skin_pack.meta at its top, untyped ones "custom". Bad files are left out and named. The texture upload is the
 * client's (not run here): the test registers by reading the image with ImageIO.
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class NpcConfigSkinsGameTests {
	private static final String TEMPLATE = "npc_empty";

	private static void check(boolean condition, String message) {
		if (!condition) {
			throw new GameTestAssertException(message);
		}
	}

	private static void png(Path file) throws IOException {
		Files.createDirectories(file.getParent());
		javax.imageio.ImageIO.write(new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB), "png", file.toFile());
	}

	private static ResourceLocation skin(String path) {
		return ResourceLocation.fromNamespaceAndPath(AncientWarfare.MOD_ID, path);
	}

	@GameTest(template = TEMPLATE, timeoutTicks = 20, batch = "npcConfigSkins")
	public static void configFolderSkinsAreAdded(GameTestHelper helper) throws IOException {
		Path folder = Files.createTempDirectory("aw_npc_skins");
		png(folder.resolve("Worker One.png"));
		png(folder.resolve("sub/extra.png"));
		png(folder.resolve("upper.PNG")); //1.12 took only a lower case ".png"
		Files.writeString(folder.resolve("notes.txt"), "not a skin");
		Files.write(folder.resolve("broken.png"), new byte[] {1, 2, 3, 4});
		png(folder.resolve("bad#name.png"));
		Files.writeString(folder.resolve("skin_pack.meta"), "worker=Worker One.png\nworker.farmer=Worker One.png\n", StandardCharsets.UTF_8);
		List<ResourceLocation> registered = new ArrayList<>();
		List<NpcSkinManager.SkinProblem> problems;
		List<ResourceLocation> worker;
		List<ResourceLocation> farmer;
		List<ResourceLocation> custom;
		try {
			problems = NpcSkinManager.loadConfigSkins(folder, (texture, in) -> {
				try {
					if (javax.imageio.ImageIO.read(in) == null) {
						return false;
					}
				}
				catch (IOException e) {
					return false;
				}
				registered.add(texture);
				return true;
			});
			worker = new ArrayList<>(NpcSkinManager.getTypeSkins("worker"));
			farmer = new ArrayList<>(NpcSkinManager.getTypeSkins("worker.farmer"));
			custom = new ArrayList<>(NpcSkinManager.getTypeSkins("custom"));
		}
		finally {
			NpcSkinManager.loadSkins(); //back to the jar's skins
		}
		ResourceLocation one = skin("skin_pack/worker_one.png");
		ResourceLocation extra = skin("skin_pack/sub/extra.png");
		check(registered.equals(List.of(one, extra)), "registered " + registered);
		check(worker.contains(one) && farmer.contains(one) && !custom.contains(one), "typed skin: worker " + worker.contains(one) + ", farmer " + farmer.contains(one) + ", custom " + custom.contains(one));
		check(custom.contains(extra), "an untyped skin should be custom: " + custom);
		List<String> named = problems.stream().map(NpcSkinManager.SkinProblem::file).sorted().toList();
		check(named.equals(List.of("bad#name.png", "broken.png")), "problems: " + problems);
		//a 1.12 NPC saved with this folder's skin finds it
		check(one.toString().equals(NpcSkinSettings.upgradeLegacySkinName("ancientwarfare:skinpack/Worker One.png")), "1.12 name upgrades to "
				+ NpcSkinSettings.upgradeLegacySkinName("ancientwarfare:skinpack/Worker One.png"));
		helper.succeed();
	}

	/* a skin_pack.meta that cannot be read is named, and the folder's skins still load as custom */
	@GameTest(template = TEMPLATE, timeoutTicks = 20, batch = "npcConfigSkins")
	public static void unreadableMetaIsNamed(GameTestHelper helper) throws IOException {
		Path folder = Files.createTempDirectory("aw_npc_skins_meta");
		png(folder.resolve("lone.png"));
		Files.write(folder.resolve("skin_pack.meta"), new byte[] {(byte) 0xC3, (byte) 0x28, '=', 'x'}); //not UTF-8
		List<NpcSkinManager.SkinProblem> problems;
		List<ResourceLocation> custom;
		try {
			problems = NpcSkinManager.loadConfigSkins(folder, (texture, in) -> true);
			custom = new ArrayList<>(NpcSkinManager.getTypeSkins("custom"));
		}
		finally {
			NpcSkinManager.loadSkins();
		}
		check(problems.size() == 1 && problems.get(0).file().equals("skin_pack.meta"), "problems: " + problems);
		check(custom.contains(skin("skin_pack/lone.png")), "custom: " + custom);
		helper.succeed();
	}
}
