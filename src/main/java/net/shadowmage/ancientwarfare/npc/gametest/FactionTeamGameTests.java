package net.shadowmage.ancientwarfare.npc.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.npc.AncientWarfareNPC;
import net.shadowmage.ancientwarfare.npc.entity.NpcBase;
import net.shadowmage.ancientwarfare.npc.gamedata.FactionData;
import net.shadowmage.ancientwarfare.npc.gamedata.TeamData;
import net.shadowmage.ancientwarfare.npc.init.AWNPCEntities;
import net.shadowmage.ancientwarfare.npc.registry.FactionRegistry;

import java.util.UUID;

/*
 * Faction standing for a player who has no faction entry (it never logged in on this world: a fake player, or the owner
 * of an NPC placed from elsewhere) and who is on a scoreboard team. A faction NPC asking whether it is hostile to such a
 * player's NPC must not crash the server.
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class FactionTeamGameTests {
	private static final String TEMPLATE = "npc_empty";

	private static void check(GameTestHelper helper, boolean condition, String message) {
		if (!condition) {
			helper.fail(message);
		}
	}

	private static ServerPlayer fakePlayer(GameTestHelper helper, String name) {
		return net.neoforged.neoforge.common.util.FakePlayerFactory.get(helper.getLevel(),
				new com.mojang.authlib.GameProfile(UUID.nameUUIDFromBytes(name.getBytes(java.nio.charset.StandardCharsets.UTF_8)), name));
	}

	private static NpcBase place(GameTestHelper helper, NpcBase npc, int x, int z) {
		Vec3 pos = Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(x, 2, z)));
		npc.moveTo(pos.x, pos.y, pos.z, 0, 0);
		npc.setHomeAreaAtCurrentPosition();
		npc.setHomeSetByPlayer(true);
		helper.getLevel().addFreshEntity(npc);
		return npc;
	}

	/* the team membership check runs at most once in 5 seconds for the whole world; let the next call run it */
	private static void membershipCheckDue(TeamData teamData) {
		try {
			java.lang.reflect.Field next = TeamData.class.getDeclaredField("nextMembershipCheck");
			next.setAccessible(true);
			next.setLong(teamData, Long.MIN_VALUE);
		} catch (ReflectiveOperationException e) {
			throw new GameTestAssertException("cannot reach TeamData.nextMembershipCheck: " + e);
		}
	}

	/*
	 * A faction soldier and an NPC owned by a fake player on a scoreboard team: the hostility check runs the team
	 * membership check, which used to read the missing faction entry. No entry is made for the fake player; it takes
	 * the team's standing (a team of entry-less players keeps the factions' default standings). An entry-less player on
	 * no team stays at 0, not hostile.
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 40)
	public static void factionNpcMeetsTeamedFakePlayer(GameTestHelper helper) {
		String faction = FactionRegistry.getFactionNames().stream().filter(f -> AncientWarfareNPC.statics.getPlayerDefaultStanding(f) < 0).findFirst().orElse(null);
		check(helper, faction != null, "a faction with a negative default standing exists");
		ServerPlayer teamed = fakePlayer(helper, "aw_factionteam1");
		ServerPlayer alone = fakePlayer(helper, "aw_factionteam2");
		Scoreboard board = helper.getLevel().getScoreboard();
		PlayerTeam team = board.getPlayerTeam("aw_factionteam") != null ? board.getPlayerTeam("aw_factionteam") : board.addPlayerTeam("aw_factionteam");
		board.addPlayerToTeam(teamed.getScoreboardName(), team);
		try {
			NpcBase soldier = place(helper, AWNPCEntities.createNpc(helper.getLevel(), "faction.soldier", "", faction), 3, 3);
			NpcBase teamedNpc = AWNPCEntities.createNpc(helper.getLevel(), "combat", "soldier", "");
			teamedNpc.setOwner(teamed);
			place(helper, teamedNpc, 6, 3);
			NpcBase aloneNpc = AWNPCEntities.createNpc(helper.getLevel(), "combat", "soldier", "");
			aloneNpc.setOwner(alone);
			place(helper, aloneNpc, 3, 6);
			TeamData teamData = TeamData.get(helper.getLevel());
			membershipCheckDue(teamData);
			boolean hostile = soldier.isHostileTowards(teamedNpc);
			FactionData factionData = FactionData.get(helper.getLevel());
			check(helper, factionData.getEntryFor("aw_factionteam1") == null, "no faction entry was made for the fake player");
			check(helper, hostile, faction + " (default " + AncientWarfareNPC.statics.getPlayerDefaultStanding(faction) + ") is hostile to the teamed fake player's NPC (team standing "
					+ teamData.getWorstStandingFor("aw_factionteam1", faction, helper.getLevel().getGameTime()) + ")");
			membershipCheckDue(teamData);
			check(helper, !soldier.isHostileTowards(aloneNpc), "a fake player on no team stays at 0 and is not attacked");
		} finally {
			board.removePlayerFromTeam(teamed.getScoreboardName(), team);
		}
		helper.succeed();
	}
}
