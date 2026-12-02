package net.shadowmage.ancientwarfare.npc.gametest;

import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.core.network.NetworkHandler;
import net.shadowmage.ancientwarfare.core.network.PacketBase;
import net.shadowmage.ancientwarfare.core.owner.Owner;
import net.shadowmage.ancientwarfare.core.util.NBTBuilder;
import net.shadowmage.ancientwarfare.npc.borders.PacketTownBorders;
import net.shadowmage.ancientwarfare.npc.borders.PacketTownBordersRequest;
import net.shadowmage.ancientwarfare.npc.borders.TownBorders;
import net.shadowmage.ancientwarfare.npc.init.AWNPCBlocks;
import net.shadowmage.ancientwarfare.npc.tile.TileTownHall;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/*
 * Town borders, what the server sends: a player whose client asks gets the range boxes of the town halls it may
 * command (its own, its team's) within 200 blocks, and nothing about anyone else's hall. The answer goes to the asking
 * player only.
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class TownBordersGameTests {
	private static final String TEMPLATE = "npc_empty";
	private static final BlockPos HALL = new BlockPos(4, 2, 4);

	private static void check(GameTestHelper helper, boolean condition, String message) {
		if (!condition) {
			helper.fail(message);
		}
	}

	private static ServerPlayer player(ServerLevel level, String name) {
		ServerPlayer p = FakePlayerFactory.get(level, new GameProfile(UUID.nameUUIDFromBytes(name.getBytes()), name));
		return p;
	}

	private static TileTownHall hall(GameTestHelper helper, BlockPos at, String ownerName, int range) {
		helper.setBlock(at, AWNPCBlocks.TOWN_HALL.get());
		TileTownHall hall = helper.getBlockEntity(at);
		hall.setOwner(Owner.deserializeFromNBT(new NBTBuilder().setString("ownerName", ownerName).setUniqueId("ownerId", UUID.nameUUIDFromBytes(ownerName.getBytes())).build()));
		hall.setRange(range);
		return hall;
	}

	private record Sent(ServerPlayer to, PacketBase packet) {}

	/* the viewer asks as its client would (the 20-tick limit forgotten first); returns every packet the server sent */
	private static List<Sent> ask(ServerPlayer viewer) {
		TownBorders.forgetRequestForTests(viewer.getUUID());
		return askNow(viewer);
	}

	/* the viewer asks, with the 20-tick limit as it is */
	private static List<Sent> askNow(ServerPlayer viewer) {
		List<Sent> sent = new ArrayList<>();
		NetworkHandler.sentForTests = (to, pkt) -> sent.add(new Sent(to, pkt));
		try {
			new PacketTownBordersRequest().handleAsReceived(viewer);
		}
		finally {
			NetworkHandler.sentForTests = null;
		}
		return sent;
	}

	/* the boxes the viewer got for halls at the given absolute position */
	private static List<TownBorders.Border> answerAbout(GameTestHelper helper, ServerPlayer viewer, List<Sent> sent, BlockPos absolute) {
		check(helper, sent.size() == 1, "one answer was sent, got " + sent.size());
		check(helper, sent.get(0).to() == viewer, "the answer went to the asking player only");
		check(helper, sent.get(0).packet() instanceof PacketTownBorders, "the answer is the borders packet, got " + sent.get(0).packet().getClass().getSimpleName());
		List<TownBorders.Border> ret = new ArrayList<>();
		for (TownBorders.Border b : ((PacketTownBorders) sent.get(0).packet()).borders()) {
			if (centre(b).equals(absolute)) {
				ret.add(b);
			}
		}
		return ret;
	}

	/* a town hall's box: the hall sits in its middle */
	private static BlockPos centre(TownBorders.Border b) {
		return new BlockPos((b.min().getX() + b.max().getX()) / 2, (b.min().getY() + b.max().getY()) / 2, (b.min().getZ() + b.max().getZ()) / 2);
	}

	private static int range(TownBorders.Border b) {
		return (b.max().getX() - b.min().getX()) / 2;
	}

	private static void stand(ServerPlayer p, BlockPos absolute, double dx, double dz) {
		p.setPos(absolute.getX() + 0.5 + dx, absolute.getY(), absolute.getZ() + 0.5 + dz);
	}

	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE)
	public static void townBordersGoToOwnerAndTeamOnly(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		hall(helper, HALL, "GTBordOwner", 40);
		BlockPos at = helper.absolutePos(HALL);
		ServerPlayer owner = player(level, "GTBordOwner");
		ServerPlayer mate = player(level, "GTBordMate");
		ServerPlayer stranger = player(level, "GTBordStranger");
		Scoreboard scoreboard = level.getScoreboard();
		PlayerTeam team = scoreboard.getPlayerTeam("gt_bord_team");
		if (team == null) {
			team = scoreboard.addPlayerTeam("gt_bord_team");
		}
		scoreboard.addPlayerToTeam("GTBordOwner", team);
		scoreboard.addPlayerToTeam("GTBordMate", team);
		PlayerTeam made = team;
		helper.runAfterDelay(2, () -> {
		try {
			for (ServerPlayer p : List.of(owner, mate, stranger)) {
				stand(p, at, 3, 3);
			}
			List<TownBorders.Border> own = answerAbout(helper, owner, ask(owner), at);
			check(helper, own.size() == 1 && range(own.get(0)) == 40, "the owner gets its hall's box with range 40, got " + own);
			List<TownBorders.Border> mates = answerAbout(helper, mate, ask(mate), at);
			check(helper, mates.size() == 1 && range(mates.get(0)) == 40, "a team mate gets the hall's box, got " + mates);
			List<Sent> toStranger = ask(stranger);
			check(helper, answerAbout(helper, stranger, toStranger, at).isEmpty(), "a stranger standing at the hall gets nothing about it");
			for (TownBorders.Border b : ((PacketTownBorders) toStranger.get(0).packet()).borders()) {
				//capital halls of other tests nearby are shown to everyone: only town hall boxes count here
				check(helper, b.kind() != net.shadowmage.ancientwarfare.npc.borders.BorderKind.HALL, "a stranger gets no town hall box at all here, got " + b);
			}
		}
		finally {
			scoreboard.removePlayerTeam(made);
		}
		helper.succeed();
		});
	}

	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE)
	public static void townBordersOnlyWithin200Blocks(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		hall(helper, HALL, "GTBordFar", 10);
		BlockPos at = helper.absolutePos(HALL);
		ServerPlayer owner = player(level, "GTBordFar");
		helper.runAfterDelay(2, () -> {
			stand(owner, at, 205, 0); //the box ends 11 blocks east of the hall: 194 from its edge
			check(helper, answerAbout(helper, owner, ask(owner), at).size() == 1, "a box whose edge is 194 blocks away is sent");
			stand(owner, at, 0, 250); //240 from the edge
			check(helper, answerAbout(helper, owner, ask(owner), at).isEmpty(), "a box whose edge is 240 blocks away is not sent");
			helper.succeed();
		});
	}

	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE)
	public static void townBordersForgetABrokenHall(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		hall(helper, HALL, "GTBordGone", 20);
		BlockPos at = helper.absolutePos(HALL);
		ServerPlayer owner = player(level, "GTBordGone");
		helper.runAfterDelay(2, () -> {
			stand(owner, at, 2, 2);
			check(helper, answerAbout(helper, owner, ask(owner), at).size() == 1, "the hall is sent while it stands");
			helper.setBlock(HALL, Blocks.AIR);
			check(helper, answerAbout(helper, owner, ask(owner), at).isEmpty(), "a broken hall is no longer sent");
			helper.succeed();
		});
	}

	/* a client that asks more often than every 20 ticks gets no extra answers */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 100)
	public static void townBordersRequestsRateLimited(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		hall(helper, HALL, "GTBordRate", 20);
		BlockPos at = helper.absolutePos(HALL);
		ServerPlayer owner = player(level, "GTBordRate");
		helper.runAfterDelay(2, () -> {
			stand(owner, at, 2, 2);
			check(helper, answerAbout(helper, owner, ask(owner), at).size() == 1, "the first request is answered");
			List<Sent> again = askNow(owner);
			check(helper, again.isEmpty(), "a second request in the same tick gets no answer, got " + again.size());
			helper.runAfterDelay(TownBorders.MIN_REQUEST_TICKS + 1, () -> {
				check(helper, answerAbout(helper, owner, askNow(owner), at).size() == 1, "a request 21 ticks later is answered");
				helper.succeed();
			});
		});
	}
}
