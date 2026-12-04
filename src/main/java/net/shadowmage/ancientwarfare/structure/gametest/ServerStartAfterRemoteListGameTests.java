package net.shadowmage.ancientwarfare.structure.gametest;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.structure.AncientWarfareStructure;
import net.shadowmage.ancientwarfare.structure.template.StructureTemplateManager;
import net.shadowmage.ancientwarfare.structure.template.WorldGenStructureManager;
import net.shadowmage.ancientwarfare.structure.template.load.TemplateLoader;
import net.shadowmage.ancientwarfare.structure.util.ModsTemplates;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/*
 * a single player world opened after a multiplayer visit would not start. The client still held
 * the dedicated server's template list, and the integrated server's bind pass (ContentBinder.bindAll ->
 * ModsTemplates.admitAll -> getTemplate) asked that server for a held mods= template name with no connection open.
 * The sequence here is the one of a real client: the client handler of the server's list (onTemplateData), naming the held
 * templates, then the server-about-to-start handler of AncientWarfareStructure. No lookup may ask a server for a
 * template, and the remote list must be gone after the start.
 * The game test server is a dedicated server, so the request branch itself cannot run here (getTemplate checked the
 * physical side): the test records what would be asked through StructureTemplateManager.templateRequester.
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class ServerStartAfterRemoteListGameTests {
	private static final String TEMPLATE = "automation_empty";

	private static void check(GameTestHelper helper, boolean condition, String message) {
		if (!condition) {
			helper.fail(message);
		}
	}

	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "remote_template_list_start")
	public static void serverStartAfterRemoteListAsksNoServer(GameTestHelper helper) {
		int before = StructureTemplateManager.getLoadedTemplates().size();
		List<String> heldNames = new ArrayList<>();
		ModsTemplates.held().forEach(h -> heldNames.add(h.template().name));
		Map<String, ModsTemplates.Status> statusesBefore = Map.copyOf(ModsTemplates.statuses());
		List<String> asked = new ArrayList<>();
		java.util.function.Consumer<String> requester = StructureTemplateManager.templateRequester;
		boolean remoteNameLeft;
		boolean heldLookupAsked;
		Map<String, ModsTemplates.Status> statusesAfter;
		try {
			StructureTemplateManager.templateRequester = asked::add;
			//what the client does with a dedicated server's list at log in: it names the held templates (that server
			//admitted them) and one of its own
			CompoundTag list = new CompoundTag();
			ListTag names = new ListTag();
			heldNames.forEach(n -> names.add(StringTag.valueOf(n)));
			names.add(StringTag.valueOf("remote_only_template"));
			list.put("structureList", names);
			list.put("survivalStructures", new ListTag());
			StructureTemplateManager.onTemplateData(list);
			//a server-side lookup while that list is held asks nothing
			StructureTemplateManager.getTemplate("remote_only_template");
			heldLookupAsked = !asked.isEmpty();
			//a single player world opened next: its server starts (bind pass, admission, world gen tables)
			java.lang.reflect.Method start = AncientWarfareStructure.class.getDeclaredMethod("serverAboutToStart", net.neoforged.neoforge.event.server.ServerAboutToStartEvent.class);
			start.setAccessible(true);
			start.invoke(null, (Object) null);
			remoteNameLeft = StructureTemplateManager.getTemplates().contains("remote_only_template");
			statusesAfter = Map.copyOf(ModsTemplates.statuses());
		}
		catch (ReflectiveOperationException e) {
			helper.fail("could not run the server start: " + (e.getCause() != null ? e.getCause() : e));
			return;
		}
		finally {
			StructureTemplateManager.templateRequester = requester;
			StructureTemplateManager.onServerAboutToStart();
			if (StructureTemplateManager.getLoadedTemplates().size() < before) {
				TemplateLoader.INSTANCE.reloadAll();
				WorldGenStructureManager.INSTANCE.rebuild();
			}
		}
		check(helper, !heldNames.isEmpty(), "no held mods= templates in this pack");
		check(helper, !heldLookupAsked, "a lookup on the server asked a remote server: " + asked);
		check(helper, asked.isEmpty(), "the server start asked a remote server for " + asked.size() + " templates: " + asked.subList(0, Math.min(5, asked.size())));
		check(helper, !remoteNameLeft, "the remote server's template list survived the server start");
		check(helper, statusesAfter.keySet().equals(statusesBefore.keySet()), "held templates before " + statusesBefore.size() + ", after " + statusesAfter.size());
		helper.succeed();
	}
}
