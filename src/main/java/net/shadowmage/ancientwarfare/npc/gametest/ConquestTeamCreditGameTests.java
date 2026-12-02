package net.shadowmage.ancientwarfare.npc.gametest;

import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.core.compat.ftbteams.FtbTeamsTeamViewer;
import net.shadowmage.ancientwarfare.core.owner.ITeamViewer;
import net.shadowmage.ancientwarfare.core.owner.ScoreboardTeamViewer;
import net.shadowmage.ancientwarfare.core.owner.TeamViewerRegistry;
import net.shadowmage.ancientwarfare.npc.gamedata.PopulationCap;
import net.shadowmage.ancientwarfare.npc.gamedata.PopulationData;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/*
 * Conquest credit by team: a flag claim counts for every member of the claimer's team (vanilla team, FTB party),
 * online or not, anywhere; friends and allies don't share; joining later gives nothing, leaving takes nothing away.
 * Members who were offline hear about it once at their next login.
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class ConquestTeamCreditGameTests {
	private static final String TEMPLATE = "npc_empty";

	private static void check(boolean condition, String message) {
		if (!condition) {
			throw new GameTestAssertException(message);
		}
	}

	private static UUID id(String name) {
		return UUID.nameUUIDFromBytes(name.getBytes(java.nio.charset.StandardCharsets.UTF_8));
	}

	/* a player in the level's player list that records its chat lines (the login lines too) */
	private record Recording(ServerPlayer player, List<Component> chat) {
		List<String> keys() {
			List<String> ret = new ArrayList<>();
			for (Component c : chat) {
				ret.add(c.getContents() instanceof TranslatableContents t ? t.getKey() : c.getString());
			}
			return ret;
		}
	}

	private static Recording connected(GameTestHelper helper, String name, ServerLevel level, BlockPos absolute) {
		MinecraftServer server = helper.getLevel().getServer();
		net.minecraft.server.network.CommonListenerCookie cookie = net.minecraft.server.network.CommonListenerCookie.createInitial(new GameProfile(id(name), name), false);
		List<Component> chat = new ArrayList<>();
		ServerPlayer p = new ServerPlayer(server, level, cookie.gameProfile(), cookie.clientInformation()) {
			@Override
			public boolean isSpectator() {
				return false;
			}

			@Override
			public void sendSystemMessage(Component message) {
				chat.add(message);
			}
		};
		net.minecraft.network.Connection connection = new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.SERVERBOUND);
		new io.netty.channel.embedded.EmbeddedChannel(connection);
		server.getPlayerList().placeNewPlayer(connection, p, cookie);
		p.setGameMode(GameType.SURVIVAL);
		p.teleportTo(level, absolute.getX() + 0.5, absolute.getY(), absolute.getZ() + 0.5, 0, 0);
		return new Recording(p, chat);
	}

	private static void remove(GameTestHelper helper, Recording r) {
		helper.getLevel().getServer().getPlayerList().remove(r.player);
	}

	/* a stub team: members by id; friends are friendly but not members */
	private static ITeamViewer stub(String name, Set<UUID> members, Set<UUID> friends) {
		return new ITeamViewer() {
			@Override
			public boolean areTeamMates(Level world, UUID a, UUID b, String n1, String n2) {
				return members.contains(a) && members.contains(b);
			}

			@Override
			public boolean areFriendly(Level world, UUID a, @Nullable UUID b, String n1, String n2) {
				return areTeamMates(world, a, b, n1, n2) || (members.contains(a) && friends.contains(b)) || (friends.contains(a) && members.contains(b));
			}

			@Override
			public Set<ResourceLocation> getPlayerTeamNames(Level world, UUID playerId, String playerName) {
				return Set.of();
			}

			@Override
			public Set<UUID> getTeamMembers(Level world, UUID player, String playerName) {
				return members.contains(player) ? Set.copyOf(members) : Set.of();
			}

			@Override
			public String getName() {
				return name;
			}
		};
	}

	private static String key(GameTestHelper helper, String name) {
		BlockPos min = helper.absolutePos(new BlockPos(2, 2, 2));
		return PopulationCap.claimKey(helper.getLevel(), min.getX(), min.getY(), min.getZ(), name);
	}

	private static AABB box(GameTestHelper helper) {
		return new AABB(Vec3.atLowerCornerOf(helper.absolutePos(new BlockPos(2, 2, 2))), Vec3.atLowerCornerOf(helper.absolutePos(new BlockPos(13, 6, 13))));
	}

	/* 1-6: A claims; B offline, C online in the Nether 500 blocks away, F only a friend; then C's second flag, D joins, B leaves, B logs in */
	@GameTest(template = TEMPLATE, timeoutTicks = 60, batch = "conquestRecordPlayers")
	public static void wholeTeamCreditedOnlineOrNot(GameTestHelper helper) {
		if (net.shadowmage.ancientwarfare.gametest.GameTestSupport.skipMockServerPlayerTestWithEpicFight(helper, "wholeTeamCreditedOnlineOrNot")) {
			return;
		}
		ServerLevel nether = helper.getLevel().getServer().getLevel(Level.NETHER);
		check(nether != null, "no Nether in the test server");
		Recording a = connected(helper, "aw_ct_a", helper.getLevel(), helper.absolutePos(new BlockPos(7, 2, 8)));
		Recording c = connected(helper, "aw_ct_c", nether, new BlockPos(500, 120, 500));
		UUID b = id("aw_ct_b");
		UUID d = id("aw_ct_d");
		UUID f = id("aw_ct_f");
		Set<UUID> members = new HashSet<>(Set.of(a.player.getUUID(), b, c.player.getUUID()));
		ITeamViewer viewer = stub("aw_ct_stub", members, Set.of(f));
		TeamViewerRegistry.registerTeamViewer(viewer);
		Recording bOnline = null;
		try {
			PopulationData data = PopulationData.get(helper.getLevel());
			String k = key(helper, "aw_ct_struct");
			a.chat.clear();
			c.chat.clear();
			List<UUID> credited = PopulationCap.recordClaim(a.player, k, 150, "aw_ct_struct", "norska", box(helper));
			//1: all three, same worth
			check(credited.size() == 3 && credited.containsAll(Set.of(a.player.getUUID(), b, c.player.getUUID())), "credited: " + credited);
			for (UUID m : List.of(a.player.getUUID(), b, c.player.getUUID())) {
				check(data.hasClaim(m, k) && data.conquests(m) == 2, m + " holds " + data.conquests(m));
			}
			check(a.keys().contains("guistrings.npc.pop.team_credited"), "the claimer hears who was credited: " + a.keys());
			Component credLine = a.chat.stream().filter(x -> x.getContents() instanceof TranslatableContents t && t.getKey().equals("guistrings.npc.pop.team_credited")).findFirst().orElseThrow();
			Object[] args = ((TranslatableContents) credLine.getContents()).getArgs();
			check(Integer.valueOf(2).equals(args[0]) && Integer.valueOf(1).equals(args[1]), "2 members, 1 offline: " + java.util.Arrays.toString(args));
			check(c.keys().equals(List.of("guistrings.npc.pop.team_claim", "guistrings.npc.pop.claim_n")), "the online member far away hears: " + c.keys());
			check(data.awayClaims(b) == 1 && data.awayGain(b) == 100, "the offline member's notice: " + data.awayClaims(b) + " / " + data.awayGain(b));
			//2: a friend gets nothing
			check(!data.hasClaim(f, k) && data.conquests(f) == 0, "a friend was credited");
			//3: a second flag of the same entry, claimed by C: nobody gains; online members hear "counted" (as before team credit)
			a.chat.clear();
			c.chat.clear();
			check(PopulationCap.recordClaim(c.player, k, 150, "aw_ct_struct", "norska", box(helper)).isEmpty(), "a second flag credited someone");
			check(c.keys().equals(List.of("guistrings.npc.pop.counted")), "C hears: " + c.keys());
			check(a.keys().equals(List.of("guistrings.npc.pop.counted")), "A hears: " + a.keys());
			check(data.conquests(c.player.getUUID()) == 2 && data.awayClaims(b) == 1, "the second flag changed the record");
			//4: D joins after the claim: nothing
			members.add(d);
			check(!data.hasClaim(d, k) && data.conquests(d) == 0, "a later member got the claim");
			//5: B leaves: keeps it
			members.remove(b);
			check(data.hasClaim(b, k) && PopulationCap.capFor(helper.getLevel(), b) == 150, "B lost the claim or cap: " + PopulationCap.capFor(helper.getLevel(), b));
			//6: B logs in: the away line and its claim line, once
			bOnline = connected(helper, "aw_ct_b", helper.getLevel(), helper.absolutePos(new BlockPos(9, 2, 8)));
			List<String> heard = bOnline.keys();
			//one structure while away: the singular line
			check(heard.indexOf("guistrings.npc.pop.away_one") >= 0 && heard.indexOf("guistrings.npc.pop.claim") == heard.indexOf("guistrings.npc.pop.away_one") + 1
					&& heard.stream().filter("guistrings.npc.pop.away_one"::equals).count() == 1, "B at login hears: " + heard);
			check(data.awayClaims(b) == 0 && data.awayGain(b) == 0, "the notice was not cleared");
			bOnline.chat.clear();
			PopulationCap.announceAway(bOnline.player);
			check(bOnline.chat.isEmpty(), "the notice came twice: " + bOnline.keys());
		}
		finally {
			TeamViewerRegistry.unregisterTeamViewer(viewer);
			remove(helper, a);
			remove(helper, c);
			if (bOnline != null) {
				remove(helper, bOnline);
			}
		}
		helper.succeed();
	}

	/* 7: a vanilla team's members by name: online players found, a name that never played here skipped, another team not */
	@GameTest(template = TEMPLATE, timeoutTicks = 40, batch = "conquestRecordPlayers")
	public static void scoreboardTeamMembers(GameTestHelper helper) {
		if (net.shadowmage.ancientwarfare.gametest.GameTestSupport.skipMockServerPlayerTestWithEpicFight(helper, "scoreboardTeamMembers")) {
			return;
		}
		Recording x = connected(helper, "aw_ct_x", helper.getLevel(), helper.absolutePos(new BlockPos(7, 2, 8)));
		Recording y = connected(helper, "aw_ct_y", helper.getLevel(), helper.absolutePos(new BlockPos(8, 2, 8)));
		Recording z = connected(helper, "aw_ct_z", helper.getLevel(), helper.absolutePos(new BlockPos(9, 2, 8)));
		Scoreboard sb = helper.getLevel().getScoreboard();
		PlayerTeam team = sb.addPlayerTeam("aw_ct_team");
		PlayerTeam other = sb.addPlayerTeam("aw_ct_other");
		try {
			sb.addPlayerToTeam("aw_ct_x", team);
			sb.addPlayerToTeam("aw_ct_y", team);
			sb.addPlayerToTeam("aw_ct_ghost_never_joined", team);
			sb.addPlayerToTeam("aw_ct_z", other);
			Set<UUID> got = new ScoreboardTeamViewer().getTeamMembers(helper.getLevel(), x.player.getUUID(), "aw_ct_x");
			check(got.equals(Set.of(x.player.getUUID(), y.player.getUUID())), "members: " + got);
			check(new ScoreboardTeamViewer().getTeamMembers(helper.getLevel(), id("aw_ct_none"), "aw_ct_none").isEmpty(), "a player in no team has members");
		}
		finally {
			sb.removePlayerTeam(team);
			sb.removePlayerTeam(other);
			remove(helper, x);
			remove(helper, y);
			remove(helper, z);
		}
		helper.succeed();
	}

	/* 8: FTB parties through the lookup: the party's members; zero id or a manager not ready gives none */
	@GameTest(template = TEMPLATE, timeoutTicks = 20, batch = "conquestRecord")
	public static void ftbPartyMembers(GameTestHelper helper) {
		UUID p1 = id("aw_ct_ftb1");
		UUID p2 = id("aw_ct_ftb2");
		boolean[] ready = {true};
		FtbTeamsTeamViewer.Lookup lookup = new FtbTeamsTeamViewer.Lookup() {
			@Override
			public boolean ready() {
				return ready[0];
			}

			@Override
			public boolean sameTeam(UUID a, UUID b) {
				return true;
			}

			@Override
			public boolean alliesWith(UUID a, UUID b) {
				return false;
			}

			@Nullable
			@Override
			public UUID partyId(UUID player) {
				return null;
			}

			@Override
			public Set<UUID> partyMembers(UUID player) {
				return Set.of(p1, p2);
			}
		};
		FtbTeamsTeamViewer viewer = new FtbTeamsTeamViewer(lookup);
		check(viewer.getTeamMembers(helper.getLevel(), p1, "aw_ct_ftb1").equals(Set.of(p1, p2)), "the party's members");
		check(viewer.getTeamMembers(helper.getLevel(), new UUID(0, 0), "x").isEmpty(), "the zero id has members");
		ready[0] = false;
		check(viewer.getTeamMembers(helper.getLevel(), p1, "aw_ct_ftb1").isEmpty(), "members while the manager is not ready");
		helper.succeed();
	}

	/* 9: the offline notice is saved; a file without it loads as 0 */
	@GameTest(template = TEMPLATE, timeoutTicks = 20, batch = "conquestRecord")
	public static void awayNoticeSaved(GameTestHelper helper) {
		UUID p = id("aw_ct_save");
		PopulationData saved = new PopulationData("aw_ct_test");
		saved.addClaim(p, new PopulationData.Claim("k", 2, "norska", "n"));
		saved.addAway(p, 100, true);
		saved.addAway(p, 50, true);
		CompoundTag tag = saved.writeToNBT(new CompoundTag());
		PopulationData loaded = new PopulationData("aw_ct_test");
		loaded.readFromNBT(tag);
		check(loaded.awayClaims(p) == 2 && loaded.awayGain(p) == 150 && loaded.conquests(p) == 2, "round trip: " + loaded.awayClaims(p) + " / " + loaded.awayGain(p));
		CompoundTag old = tag.copy();
		old.getList("conquests", 10).getCompound(0).remove("awayClaims");
		old.getList("conquests", 10).getCompound(0).remove("awayGain");
		PopulationData fromOld = new PopulationData("aw_ct_test");
		fromOld.readFromNBT(old);
		check(fromOld.awayClaims(p) == 0 && fromOld.awayGain(p) == 0 && fromOld.conquests(p) == 2, "an old file: " + fromOld.awayClaims(p));
		helper.succeed();
	}
}
