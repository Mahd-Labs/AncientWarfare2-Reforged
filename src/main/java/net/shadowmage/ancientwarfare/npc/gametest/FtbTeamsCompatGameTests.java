package net.shadowmage.ancientwarfare.npc.gametest;

import com.mojang.authlib.GameProfile;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.core.compat.ftbteams.FtbTeamsTeamViewer;
import net.shadowmage.ancientwarfare.core.owner.TeamViewerRegistry;
import net.shadowmage.ancientwarfare.npc.entity.NpcPlayerOwned;
import net.shadowmage.ancientwarfare.npc.init.AWNPCEntities;

import javax.annotation.Nullable;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/*
 * The optional FTB Teams compat, through a stub of FTB Teams: party members are teammates (command, port, armoury),
 * mutual allies are friends (NPCs leave them alone, screens open, no commands), anyone else is a stranger.
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class FtbTeamsCompatGameTests {
	private static final String TEMPLATE = "npc_empty";

	private static void check(GameTestHelper helper, boolean condition, String message) {
		if (!condition) {
			helper.fail(message);
		}
	}

	/* parties and alliances as the tests set them; "a>b" = a's team lists b as ally */
	private static class StubTeams implements FtbTeamsTeamViewer.Lookup {
		boolean ready = true;
		final Map<UUID, UUID> party = new HashMap<>();
		final Set<String> allies = new HashSet<>();

		@Override
		public boolean ready() {
			return ready;
		}

		@Override
		public boolean sameTeam(UUID player1, UUID player2) {
			if (player1.equals(player2)) {
				return true;
			}
			UUID p1 = party.get(player1);
			return p1 != null && p1.equals(party.get(player2));
		}

		@Override
		public boolean alliesWith(UUID player1, UUID player2) {
			return allies.contains(player1 + ">" + player2);
		}

		@Nullable
		@Override
		public UUID partyId(UUID player) {
			return party.get(player);
		}
	}

	private static ServerPlayer player(GameTestHelper helper, String name) {
		return FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.nameUUIDFromBytes(name.getBytes(StandardCharsets.UTF_8)), name));
	}

	private static NpcPlayerOwned soldierOf(GameTestHelper helper, ServerPlayer owner) {
		NpcPlayerOwned npc = (NpcPlayerOwned) AWNPCEntities.createNpc(helper.getLevel(), "combat", "soldier", "");
		npc.setOwner(owner);
		return npc;
	}

	/* a party member commands the owner's NPCs and is left alone; after leaving the party, at once a stranger again */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE)
	public static void ftbTeamsPartyMembersAreTeammates(GameTestHelper helper) {
		StubTeams teams = new StubTeams();
		FtbTeamsTeamViewer viewer = new FtbTeamsTeamViewer(teams);
		ServerPlayer owner = player(helper, "aw_ftb_owner1");
		ServerPlayer member = player(helper, "aw_ftb_member1");
		ServerPlayer stranger = player(helper, "aw_ftb_stranger1");
		UUID partyId = UUID.nameUUIDFromBytes("aw_ftb_party1".getBytes(StandardCharsets.UTF_8));
		teams.party.put(owner.getUUID(), partyId);
		teams.party.put(member.getUUID(), partyId);
		TeamViewerRegistry.registerTeamViewer(viewer);
		try {
			NpcPlayerOwned npc = soldierOf(helper, owner);
			check(helper, !npc.isHostileTowards(member), "the soldier is not hostile to a party member");
			check(helper, npc.hasCommandPermissions(member.getUUID(), member.getGameProfile().getName()), "a party member may command it");
			check(helper, npc.isOwner(member), "a party member opens its screens");
			check(helper, npc.isHostileTowards(stranger), "the soldier is hostile to a stranger");
			check(helper, !npc.hasCommandPermissions(stranger.getUUID(), stranger.getGameProfile().getName()), "a stranger may not command it");
			teams.party.remove(member.getUUID());
			check(helper, npc.isHostileTowards(member), "after leaving the party the player is a stranger again");
			check(helper, !npc.hasCommandPermissions(member.getUUID(), member.getGameProfile().getName()), "and may no longer command");
		}
		finally {
			TeamViewerRegistry.unregisterTeamViewer(viewer);
		}
		helper.succeed();
	}

	/*
	 * a party member's sneak + right-click follow order takes: its client (which cannot know the party) answers "no" for
	 * the main hand and sends the off hand's interaction too, in the same tick; the second must not undo the first. A
	 * click in a later tick still ends the follow.
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 100)
	public static void ftbTeamsPartyMemberFollowOrderTakes(GameTestHelper helper) {
		StubTeams teams = new StubTeams();
		FtbTeamsTeamViewer viewer = new FtbTeamsTeamViewer(teams);
		ServerPlayer owner = player(helper, "aw_ftb_owner4");
		ServerPlayer member = player(helper, "aw_ftb_member4");
		UUID partyId = UUID.nameUUIDFromBytes("aw_ftb_party4".getBytes(StandardCharsets.UTF_8));
		teams.party.put(owner.getUUID(), partyId);
		teams.party.put(member.getUUID(), partyId);
		TeamViewerRegistry.registerTeamViewer(viewer);
		NpcPlayerOwned npc = soldierOf(helper, owner);
		net.minecraft.core.BlockPos at = helper.absolutePos(new net.minecraft.core.BlockPos(2, 2, 2));
		npc.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
		npc.setNoAi(true);
		helper.getLevel().addFreshEntity(npc);
		member.moveTo(at.getX() + 1.5, at.getY(), at.getZ() + 0.5);
		member.setShiftKeyDown(true);
		long[] clicked = {-1};
		helper.onEachTick(() -> {
			try {
				if (clicked[0] < 0) {
					//the two interactions a dedicated client sends for one click it answered "no" itself
					member.interactOn(npc, net.minecraft.world.InteractionHand.MAIN_HAND);
					member.interactOn(npc, net.minecraft.world.InteractionHand.OFF_HAND);
					check(helper, member.getGameProfile().getName().equals(npc.getFollowingPlayerName()), "the follow order took: following " + npc.getFollowingPlayerName());
					clicked[0] = helper.getTick();
				} else if (helper.getTick() > clicked[0]) {
					member.interactOn(npc, net.minecraft.world.InteractionHand.MAIN_HAND);
					check(helper, npc.getFollowingPlayerName() == null, "a click in a later tick ends the follow: " + npc.getFollowingPlayerName());
					TeamViewerRegistry.unregisterTeamViewer(viewer);
					helper.succeed();
				}
			}
			catch (RuntimeException e) {
				TeamViewerRegistry.unregisterTeamViewer(viewer);
				throw e;
			}
		});
	}

	/* a one-way ally is a stranger; mutual allies are left alone and open screens, but get no command rights */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE)
	public static void ftbTeamsMutualAlliesAreFriends(GameTestHelper helper) {
		StubTeams teams = new StubTeams();
		FtbTeamsTeamViewer viewer = new FtbTeamsTeamViewer(teams);
		ServerPlayer owner = player(helper, "aw_ftb_owner2");
		ServerPlayer ally = player(helper, "aw_ftb_ally2");
		teams.party.put(owner.getUUID(), UUID.nameUUIDFromBytes("aw_ftb_party2a".getBytes(StandardCharsets.UTF_8)));
		teams.party.put(ally.getUUID(), UUID.nameUUIDFromBytes("aw_ftb_party2b".getBytes(StandardCharsets.UTF_8)));
		teams.allies.add(owner.getUUID() + ">" + ally.getUUID());
		TeamViewerRegistry.registerTeamViewer(viewer);
		try {
			NpcPlayerOwned npc = soldierOf(helper, owner);
			check(helper, npc.isHostileTowards(ally), "a one-way ally (only the owner's team lists them) is a stranger");
			check(helper, !npc.isOwner(ally), "and opens no screens");
			teams.allies.add(ally.getUUID() + ">" + owner.getUUID());
			check(helper, !npc.isHostileTowards(ally), "a mutual ally is left alone");
			check(helper, npc.isOwner(ally), "a mutual ally opens the owner's screens");
			check(helper, !npc.hasCommandPermissions(ally.getUUID(), ally.getGameProfile().getName()), "a mutual ally may not command");
			check(helper, !npc.getOwner().playerHasCommandPermissions(helper.getLevel(), ally.getUUID(), ally.getGameProfile().getName()),
					"nor use the port or take from the armoury (the same team-mate check)");
		}
		finally {
			TeamViewerRegistry.unregisterTeamViewer(viewer);
		}
		helper.succeed();
	}

	/* the rank rule, no manager, offline owners, party names for standings, and the compat absent without FTB Teams */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE)
	public static void ftbTeamsRulesAndNames(GameTestHelper helper) {
		check(helper, FtbTeamsTeamViewer.isAllyRank("ally") && FtbTeamsTeamViewer.isAllyRank("member") && FtbTeamsTeamViewer.isAllyRank("officer")
				&& FtbTeamsTeamViewer.isAllyRank("owner"), "ally, member, officer and owner count as allied");
		check(helper, !FtbTeamsTeamViewer.isAllyRank("invited") && !FtbTeamsTeamViewer.isAllyRank("none") && !FtbTeamsTeamViewer.isAllyRank("enemy"),
				"invited (every outsider of a free-to-join party), none and enemy do not");
		StubTeams teams = new StubTeams();
		FtbTeamsTeamViewer viewer = new FtbTeamsTeamViewer(teams);
		UUID a = UUID.nameUUIDFromBytes("aw_ftb_a3".getBytes(StandardCharsets.UTF_8));
		UUID b = UUID.nameUUIDFromBytes("aw_ftb_b3".getBytes(StandardCharsets.UTF_8));
		UUID partyId = UUID.nameUUIDFromBytes("aw_ftb_party3".getBytes(StandardCharsets.UTF_8));
		teams.party.put(a, partyId);
		teams.party.put(b, partyId);
		check(helper, viewer.areTeamMates(helper.getLevel(), a, b, "a", "b") && viewer.areFriendly(helper.getLevel(), a, b, "a", "b"), "party members are teammates and friends");
		check(helper, !viewer.areTeamMates(helper.getLevel(), new UUID(0, 0), b, "a", "b") && !viewer.areFriendly(helper.getLevel(), a, null, "a", "b"),
				"an owner without id (saved offline) or a missing id is nobody's teammate here");
		Set<ResourceLocation> names = viewer.getPlayerTeamNames(helper.getLevel(), a, "a");
		check(helper, names.equals(Set.of(ResourceLocation.fromNamespaceAndPath("ftbteams", partyId.toString()))), "the party shares a standing name: " + names);
		check(helper, viewer.getPlayerTeamNames(helper.getLevel(), UUID.randomUUID(), "c").isEmpty(), "a player in no party has no standing name");
		teams.ready = false;
		check(helper, !viewer.areTeamMates(helper.getLevel(), a, b, "a", "b") && !viewer.areFriendly(helper.getLevel(), a, b, "a", "b")
				&& viewer.getPlayerTeamNames(helper.getLevel(), a, "a").isEmpty(), "without a loaded team manager nothing counts");
		boolean loaded = ModList.get().isLoaded("ftbteams");
		check(helper, TeamViewerRegistry.getRegularlyCheckedViewerNames().contains("ftbteams") == loaded,
				"the FTB Teams viewer is registered exactly when FTB Teams is loaded (" + loaded + ")");
		helper.succeed();
	}
}
