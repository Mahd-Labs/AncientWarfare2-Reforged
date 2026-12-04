package net.shadowmage.ancientwarfare.structure.gametest;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.structure.network.PacketStructureRemove;
import net.shadowmage.ancientwarfare.structure.template.StructureTemplate;
import net.shadowmage.ancientwarfare.structure.template.StructureTemplateManager;
import net.shadowmage.ancientwarfare.structure.template.WorldGenStructureManager;
import net.shadowmage.ancientwarfare.structure.template.load.TemplateLoader;
import net.shadowmage.ancientwarfare.structure.worldgen.TerritoryManager;

/*
 * A client and the integrated server of one game share the template store. The packets a multiplayer server sends to
 * the client (the template list at log in, a removed template) must not change the store the integrated server of a
 * single player world uses later in the same game. The game test server cannot run a real client and integrated server,
 * so the test calls the client handlers the packets call (StructureTemplateManager.onTemplateData with the list tag,
 * PacketStructureRemove.execute) in the server's game and checks the server's store and world generation tables after.
 * Not covered: the packets' network path and a real logout / world switch.
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class RemoteTemplateListGameTests {
	private static final String TEMPLATE = "automation_empty";

	private static void check(GameTestHelper helper, boolean condition, String message) {
		if (!condition) {
			helper.fail(message);
		}
	}

	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "remote_template_list")
	public static void remoteTemplateListKeepsTheLocalStore(GameTestHelper helper) {
		int before = StructureTemplateManager.getLoadedTemplates().size();
		String kept = StructureTemplateManager.getLoadedTemplates().stream().map(t -> t.name).sorted().findFirst().orElse("");
		int afterList;
		boolean keptAfterRemove;
		int registered;
		boolean clientSeesRemote;
		try {
			//what a client does with the list a dedicated server sends at log in
			CompoundTag list = new CompoundTag();
			ListTag names = new ListTag();
			names.add(StringTag.valueOf("remote_only_template"));
			list.put("structureList", names);
			list.put("survivalStructures", new ListTag());
			StructureTemplateManager.onTemplateData(list);
			afterList = StructureTemplateManager.getLoadedTemplates().size();
			//what a client does when that server removes a template
			PacketStructureRemove remove = new PacketStructureRemove(kept);
			java.lang.reflect.Method execute = PacketStructureRemove.class.getDeclaredMethod("execute");
			execute.setAccessible(true);
			execute.invoke(remove);
			keptAfterRemove = StructureTemplateManager.getLoadedTemplates().stream().anyMatch(t -> t.name.equals(kept));
			//a server runs in this game (the game test server), so its lookups read its own store even while a remote
			//list is held (a server-side lookup never reads or asks the remote server). A client connected to a
			//remote server has no server running and reads what that server sent; that path needs a real client.
			clientSeesRemote = StructureTemplateManager.getTemplate(kept).isPresent();
			//a single player world opened next in the same game: its server starts and registers world generation
			StructureTemplateManager.onServerAboutToStart();
			WorldGenStructureManager.INSTANCE.rebuild();
			registered = TerritoryManager.getTerritoryNames().size();
		}
		catch (ReflectiveOperationException e) {
			helper.fail("could not call PacketStructureRemove.execute: " + e);
			return;
		}
		finally {
			StructureTemplateManager.onServerAboutToStart();
			if (StructureTemplateManager.getLoadedTemplates().size() < before) {
				//the old behaviour emptied the store: load it again so the other tests keep their templates
				TemplateLoader.INSTANCE.reloadAll();
				WorldGenStructureManager.INSTANCE.rebuild();
			}
		}
		check(helper, before > 1000, "templates before: " + before);
		check(helper, afterList == before, "templates of this game after a server's template list: " + afterList + " of " + before);
		check(helper, keptAfterRemove, "the server's remove packet took " + kept + " out of this game's store");
		check(helper, clientSeesRemote, "with a server running, a lookup of " + kept + " did not read that server's own store");
		check(helper, registered > 10, "territories registered by the next world's start: " + registered);
		check(helper, StructureTemplateManager.getTemplate(kept).isPresent(), "after the next server start " + kept + " is not found");
		helper.succeed();
	}
}
