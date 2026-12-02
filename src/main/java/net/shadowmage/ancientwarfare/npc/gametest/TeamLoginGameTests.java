package net.shadowmage.ancientwarfare.npc.gametest;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.npc.gamedata.TeamData;

import java.util.UUID;

/*
 * The login check of a player's stored teams (FactionTracker.onPlayerLogin -> TeamData.checkAndUpdatePlayerTeamMemberships):
 * a player stored in several teams it no longer belongs to (a team mod removed from the world, a scoreboard team changed
 * while offline) has each of them removed, and the login goes on.
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class TeamLoginGameTests {

	private static void check(boolean condition, String message) {
		if (!condition) {
			throw new GameTestAssertException(message);
		}
	}

	@GameTest(template = "core_empty")
	public static void loginDropsEveryStaleStoredTeam(GameTestHelper helper) {
		String name = "aw_team_login";
		ServerPlayer player = net.neoforged.neoforge.common.util.FakePlayerFactory.get(helper.getLevel(),
				new com.mojang.authlib.GameProfile(UUID.nameUUIDFromBytes(name.getBytes(java.nio.charset.StandardCharsets.UTF_8)), name));
		//a fresh store, not the level's: the player is in none of these teams any more
		TeamData data = new TeamData("AWTeamDataLoginTest");
		for (int i = 0; i < 6; i++) {
			data.addTeamMember(ResourceLocation.fromNamespaceAndPath("ftbteams", "gone_party_" + i), name);
		}
		check(data.getPlayerTeams(name).size() == 6, "setup: stored in " + data.getPlayerTeams(name).size() + " teams");
		try {
			data.checkAndUpdatePlayerTeamMemberships(player);
		} catch (java.util.ConcurrentModificationException e) {
			throw new GameTestAssertException("login check threw " + e);
		}
		check(data.getPlayerTeams(name).isEmpty(), "still in " + data.getPlayerTeams(name).size() + " stored teams after the login check");
		helper.succeed();
	}
}
