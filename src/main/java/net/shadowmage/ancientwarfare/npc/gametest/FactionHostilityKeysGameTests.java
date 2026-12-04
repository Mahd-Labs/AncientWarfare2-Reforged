package net.shadowmage.ancientwarfare.npc.gametest;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.Level;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.npc.entity.NpcBase;
import net.shadowmage.ancientwarfare.npc.entity.faction.NpcFaction;
import net.shadowmage.ancientwarfare.npc.init.AWNPCEntities;
import net.shadowmage.ancientwarfare.npc.registry.FactionRegistry;

import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;
import java.util.TreeSet;

/*
 * The shipped registry/npc/factions.json names only factions that exist in its hostile_towards_factions
 * lists. 1.12 and beta 2 wrote "lizardmen" for the lizardman faction, so no faction was hostile to lizardmen while they
 * were hostile to 28 factions. Checked three ways: every key of the shipped file is a faction of that file, the loaded
 * table makes the Empire (true in its block) and the Norska (true in their block too) hostile to the lizardman and
 * the Xoltec (false in its block) not, and a Norska soldier takes a lizardman soldier for an enemy.
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class FactionHostilityKeysGameTests {
	private static final String TEMPLATE = "automation_empty";

	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "factionKeys")
	public static void everyHostilityKeyIsAFaction(GameTestHelper helper) throws Exception {
		Path file = ModList.get().getModFileById(AncientWarfare.MOD_ID).getFile().findResource("assets", AncientWarfare.MOD_ID, "registry", "npc", "factions.json");
		JsonObject json;
		try (Reader reader = Files.newBufferedReader(file)) {
			json = JsonParser.parseReader(reader).getAsJsonObject();
		}
		Set<String> names = new HashSet<>();
		json.getAsJsonArray("factions").forEach(e -> names.add(e.getAsJsonObject().get("name").getAsString()));
		Set<String> unknown = new TreeSet<>();
		json.getAsJsonObject("defaults").getAsJsonObject("hostile_towards_factions").keySet().stream().filter(k -> !names.contains(k)).forEach(unknown::add);
		json.getAsJsonArray("factions").forEach(e -> {
			JsonObject f = e.getAsJsonObject();
			if (f.has("hostile_towards_factions")) {
				f.getAsJsonObject("hostile_towards_factions").keySet().stream().filter(k -> !names.contains(k)).forEach(unknown::add);
			}
		});
		helper.assertTrue(unknown.isEmpty(), "hostile_towards_factions names factions that do not exist: " + unknown);

		helper.assertTrue(FactionRegistry.getFaction("empire").isHostileTowards("lizardman"), "the Empire is not hostile to the lizardman");
		helper.assertTrue(FactionRegistry.getFaction("norska").isHostileTowards("lizardman"), "the Norska are not hostile to the lizardman");
		helper.assertTrue(!FactionRegistry.getFaction("xoltec").isHostileTowards("lizardman"), "the Xoltec are hostile to the lizardman");

		Level level = helper.getLevel();
		NpcBase norska = AWNPCEntities.createNpc(level, "faction.soldier", "", "norska");
		NpcBase lizard = AWNPCEntities.createNpc(level, "faction.soldier", "", "lizardman");
		helper.assertTrue(norska instanceof NpcFaction && lizard instanceof NpcFaction, "could not create the soldiers");
		helper.assertTrue(((NpcFaction) norska).isHostileTowards(lizard), "a Norska soldier does not take a lizardman soldier for an enemy");
		norska.discard();
		lizard.discard();
		helper.succeed();
	}
}
