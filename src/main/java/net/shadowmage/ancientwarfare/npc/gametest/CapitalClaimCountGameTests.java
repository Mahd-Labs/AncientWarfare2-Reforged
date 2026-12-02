package net.shadowmage.ancientwarfare.npc.gametest;

import com.mojang.authlib.GameProfile;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.core.owner.ITeamViewer;
import net.shadowmage.ancientwarfare.core.owner.TeamViewerRegistry;
import net.shadowmage.ancientwarfare.npc.command.CommandConquest;
import net.shadowmage.ancientwarfare.npc.gamedata.PopulationCap;
import net.shadowmage.ancientwarfare.npc.gamedata.PopulationData;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/*
 * A capital claim records two rows (the town and the capital's bonus) but is one structure: the away line at a
 * teammate's login and the claim count of /awconquest get count it once. The credit itself stays both rows.
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class CapitalClaimCountGameTests {
	private static final String TEMPLATE = "npc_empty";

	private static void check(boolean condition, String message) {
		if (!condition) {
			throw new GameTestAssertException(message);
		}
	}

	private static UUID id(String name) {
		return UUID.nameUUIDFromBytes(name.getBytes(java.nio.charset.StandardCharsets.UTF_8));
	}

	private static ServerPlayer fake(GameTestHelper helper, String name) {
		ServerPlayer p = net.neoforged.neoforge.common.util.FakePlayerFactory.get(helper.getLevel(), new GameProfile(id(name), name));
		Vec3 at = Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(7, 2, 8)));
		p.moveTo(at.x, at.y, at.z, 0, 0);
		return p;
	}

	private static String key(GameTestHelper helper, String name) {
		BlockPos min = helper.absolutePos(new BlockPos(2, 2, 2));
		return PopulationCap.claimKey(helper.getLevel(), min.getX(), min.getY(), min.getZ(), name);
	}

	private static AABB box(GameTestHelper helper) {
		return new AABB(Vec3.atLowerCornerOf(helper.absolutePos(new BlockPos(2, 2, 2))), Vec3.atLowerCornerOf(helper.absolutePos(new BlockPos(13, 6, 13))));
	}

	private static ITeamViewer team(String name, Set<UUID> members) {
		return new ITeamViewer() {
			@Override
			public boolean areTeamMates(Level world, UUID a, UUID b, String n1, String n2) {
				return members.contains(a) && members.contains(b);
			}

			@Override
			public boolean areFriendly(Level world, UUID a, @Nullable UUID b, String n1, String n2) {
				return areTeamMates(world, a, b, n1, n2);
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

	/* what a capital claim records: the town's row, then the capital's row (as the capital hall's claim does) */
	private static void capitalClaim(GameTestHelper helper, ServerPlayer claimer, String town) {
		String townKey = key(helper, town);
		PopulationCap.recordClaim(claimer, townKey, 150, town, "norska", box(helper));
		PopulationCap.recordClaimWorth(claimer, PopulationCap.CAPITAL_PREFIX + townKey, 1, town, "norska");
	}

	private static Object getLineArg(GameTestHelper helper, GameProfile profile, int i) {
		CommandSourceStack source = helper.getLevel().getServer().createCommandSourceStack().withLevel(helper.getLevel()).withSuppressedOutput();
		Component head = CommandConquest.getLines(source, profile).get(0);
		return ((TranslatableContents) head.getContents()).getArgs()[i];
	}

	/* one capital claim: the offline teammate hears "1 structure", and the get line says "from 1 claims"; the credit is both rows */
	@GameTest(template = TEMPLATE, timeoutTicks = 20, batch = "capitalClaimCount")
	public static void capitalClaimCountsOnce(GameTestHelper helper) {
		ServerPlayer a = fake(helper, "aw_cc_a");
		UUID b = id("aw_cc_b");
		ITeamViewer viewer = team("aw_cc_team", Set.of(a.getUUID(), b));
		TeamViewerRegistry.registerTeamViewer(viewer);
		try {
			check(PopulationCap.conquestAvailable(), "conquest is not available in the test server");
			PopulationData data = PopulationData.get(helper.getLevel());
			capitalClaim(helper, a, "aw_cc_town");
			int worth = PopulationCap.worthOf(150) + 1;
			for (UUID m : List.of(a.getUUID(), b)) {
				check(data.claims(m).size() == 2 && data.conquests(m) == worth, m + ": rows " + data.claims(m).size() + ", conquests " + data.conquests(m));
				check(data.claimCount(m) == 1, m + ": one capital claim counted as " + data.claimCount(m) + " claims");
			}
			check(data.awayClaims(b) == 1, "the away count for one capital claim: " + data.awayClaims(b));
			check(data.awayGain(b) == PopulationCap.capFor(helper.getLevel(), b) - PopulationCap.capFor(helper.getLevel(), UUID.randomUUID()),
					"the away gain: " + data.awayGain(b));
			Component away = PopulationCap.awayLine(data.awayClaims(b));
			check(((TranslatableContents) away.getContents()).getKey().equals("guistrings.npc.pop.away_one"), "the away line: " + away);
			check(Integer.valueOf(1).equals(getLineArg(helper, a.getGameProfile(), 3)), "get line claims: " + getLineArg(helper, a.getGameProfile(), 3));
			check(Integer.valueOf(worth).equals(getLineArg(helper, a.getGameProfile(), 2)), "get line worth: " + getLineArg(helper, a.getGameProfile(), 2));
			//a second, plain structure then counts as the second
			PopulationCap.recordClaim(a, key(helper, "aw_cc_fort"), 150, "aw_cc_fort", "", box(helper));
			check(data.claimCount(a.getUUID()) == 2 && data.awayClaims(b) == 2, "after a fort: " + data.claimCount(a.getUUID()) + " / " + data.awayClaims(b));
		}
		finally {
			TeamViewerRegistry.unregisterTeamViewer(viewer);
		}
		helper.succeed();
	}

	/* the town already held by someone else: the capital's row is the only new one and counts as the structure */
	@GameTest(template = TEMPLATE, timeoutTicks = 20, batch = "capitalClaimCount")
	public static void capitalRowAloneCountsOnce(GameTestHelper helper) {
		ServerPlayer a = fake(helper, "aw_cc_c");
		UUID b = id("aw_cc_d");
		ITeamViewer viewer = team("aw_cc_team2", Set.of(a.getUUID(), b));
		TeamViewerRegistry.registerTeamViewer(viewer);
		try {
			PopulationData data = PopulationData.get(helper.getLevel());
			data.addClaim(id("aw_cc_stranger"), new PopulationData.Claim(key(helper, "aw_cc_town2"), 2, "norska", "aw_cc_town2"));
			capitalClaim(helper, a, "aw_cc_town2");
			check(data.claims(a.getUUID()).size() == 1 && data.claimCount(a.getUUID()) == 1, "the claimer: " + data.claims(a.getUUID()).size() + " rows, " + data.claimCount(a.getUUID()));
			check(data.awayClaims(b) == 1 && data.awayGain(b) > 0, "the teammate's away: " + data.awayClaims(b) + " / " + data.awayGain(b));
		}
		finally {
			TeamViewerRegistry.unregisterTeamViewer(viewer);
		}
		helper.succeed();
	}

	/*
	 * The town claimed earlier (a flag, or a world from before capital halls), another structure, then the capital: the
	 * capital adds no structure. The offline teammate gets no away line for it but still the cap notice at login.
	 */
	@GameTest(template = TEMPLATE, timeoutTicks = 20, batch = "capitalClaimCount")
	public static void capitalAfterItsTownCountsNoStructure(GameTestHelper helper) {
		ServerPlayer a = fake(helper, "aw_cc_e");
		UUID b = id("aw_cc_f");
		ITeamViewer viewer = team("aw_cc_team3", Set.of(a.getUUID(), b));
		TeamViewerRegistry.registerTeamViewer(viewer);
		try {
			PopulationData data = PopulationData.get(helper.getLevel());
			String townKey = key(helper, "aw_cc_town3");
			PopulationCap.recordClaim(a, townKey, 150, "aw_cc_town3", "norska", box(helper));
			PopulationCap.recordClaim(a, key(helper, "aw_cc_fort3"), 150, "aw_cc_fort3", "", box(helper));
			check(data.claimCount(a.getUUID()) == 2 && data.awayClaims(b) == 2, "town and fort: " + data.claimCount(a.getUUID()) + " / away " + data.awayClaims(b));
			data.clearAway(b); //b was told at a login
			PopulationCap.recordClaimWorth(a, PopulationCap.CAPITAL_PREFIX + townKey, 1, "aw_cc_town3", "norska");
			check(data.claims(a.getUUID()).size() == 3 && data.claimCount(a.getUUID()) == 2, "town, fort, capital: " + data.claimCount(a.getUUID()) + " claims");
			check(data.claimCount(b) == 2, "the teammate: " + data.claimCount(b) + " claims");
			check(data.awayClaims(b) == 0 && data.awayGain(b) > 0, "the capital alone while away: structures " + data.awayClaims(b) + ", gain " + data.awayGain(b));
			ServerPlayer bOnline = fake(helper, "aw_cc_f");
			PopulationCap.announceAway(bOnline);
			check(data.awayGain(b) == 0, "the cap notice was not given: gain " + data.awayGain(b));
		}
		finally {
			TeamViewerRegistry.unregisterTeamViewer(viewer);
		}
		helper.succeed();
	}

	/* the count survives a save: rows keep their order */
	@GameTest(template = TEMPLATE, timeoutTicks = 20, batch = "capitalClaimCount")
	public static void capitalClaimCountSaved(GameTestHelper helper) {
		UUID p = id("aw_cc_save");
		PopulationData saved = new PopulationData("aw_cc_test");
		saved.addClaim(p, new PopulationData.Claim("t", 2, "norska", "town"));
		saved.addClaim(p, new PopulationData.Claim(PopulationCap.CAPITAL_PREFIX + "t", 1, "norska", "town"));
		saved.addClaim(p, new PopulationData.Claim("f", 1, "", "fort"));
		saved.addClaim(p, new PopulationData.Claim(PopulationCap.CAPITAL_PREFIX + "u", 1, "nogg", "other")); //no row of its town
		UUID q = id("aw_cc_save2");
		saved.addClaim(q, new PopulationData.Claim("t", 2, "norska", "town"));
		saved.addClaim(q, new PopulationData.Claim("f", 1, "", "fort"));
		saved.addClaim(q, new PopulationData.Claim(PopulationCap.CAPITAL_PREFIX + "t", 1, "norska", "town")); //its town two rows before
		PopulationData loaded = new PopulationData("aw_cc_test");
		loaded.readFromNBT(saved.writeToNBT(new CompoundTag()));
		check(saved.claimCount(p) == 3 && loaded.claimCount(p) == 3 && loaded.conquests(p) == 5, "count " + saved.claimCount(p) + " / loaded " + loaded.claimCount(p));
		check(saved.claimCount(q) == 2 && loaded.claimCount(q) == 2 && loaded.conquests(q) == 4, "town, fort, capital: " + saved.claimCount(q) + " / loaded " + loaded.claimCount(q));
		helper.succeed();
	}
}
