package net.shadowmage.ancientwarfare.structure.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.BlockSnapshot;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.core.gamedata.AWGameData;
import net.shadowmage.ancientwarfare.structure.config.AWStructureStatics;
import net.shadowmage.ancientwarfare.structure.gamedata.TownMap;
import net.shadowmage.ancientwarfare.structure.town.capital.CapitalPlanner;
import net.shadowmage.ancientwarfare.structure.town.capital.CapitalRegions;
import net.shadowmage.ancientwarfare.structure.town.capital.CapitalRegionsData;

import java.util.Comparator;

/*
 * Guaranteed capitals: a block a player places inside a waiting capital's square makes that land not fresh. The build is
 * refused and the next candidate is planned with no try used, and the land stays as the player left it. The block placement goes through the
 * event the game fires for it (BlockEvent.EntityPlaceEvent), posted here as the placement path does.
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class CapitalPlayerChangeGameTests {
	private static TownMap townMap(ServerLevel level) {
		return AWGameData.INSTANCE.getPerWorldData(level, TownMap.class);
	}

	private static void stop(String[] verdict, String message) {
		verdict[0] = message;
		throw new GameTestAssertException(message);
	}

	private static void cleanUp(ServerLevel level, int sx, int sz) {
		CapitalRegions.INSTANCE.testSuperRegion(sx, sz, false);
		CapitalRegionsData data = CapitalRegionsData.get(level);
		CapitalPlanner.Plan plan = data.plan(sx, sz);
		if (plan != null) {
			for (CapitalPlanner.Entry e : plan.entries()) {
				if (e.state() == CapitalPlanner.State.PLANNED || e.state() == CapitalPlanner.State.BUILT) {
					townMap(level).removeReservation(CapitalRegions.reservation(level, e));
				}
			}
			data.removePlan(sx, sz);
		}
	}

	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = "automation_empty", batch = "capital_player_change", timeoutTicks = 12000)
	public static void playerBlockInTheSquareRefusesTheBuild(GameTestHelper helper) {
		if (net.shadowmage.ancientwarfare.gametest.GameTestSupport.skipMockServerPlayerTestWithEpicFight(helper, "playerBlockInTheSquareRefusesTheBuild")) {
			return;
		}
		ServerLevel level = helper.getLevel();
		if (!CapitalRegions.applies(level) || !AWStructureStatics.enableWorldGen) {
			helper.fail("the test needs capital regions, town and world generation on, in the overworld");
		}
		int sx = 72;
		int sz = 40;
		CapitalRegionsData data = CapitalRegionsData.get(level);
		int superChunks = data.regionChunks(AWStructureStatics.capitalRegionSize) * CapitalPlanner.REGIONS_PER_SIDE;
		if (data.plan(sx, sz) != null) {
			helper.fail("the super-region is planned already");
		}
		CapitalRegions.INSTANCE.testSuperRegion(sx, sz, true);
		level.getChunk(sx * superChunks, sz * superChunks);
		CapitalPlanner.Entry[] target = new CapitalPlanner.Entry[1];
		ServerPlayer[] player = new ServerPlayer[1];
		BlockPos[] placed = new BlockPos[1];
		long[] since = new long[1];
		String[] verdict = new String[1];
		helper.succeedWhen(() -> {
			if (verdict[0] != null) {
				throw new GameTestAssertException(verdict[0]);
			}
			CapitalPlanner.Plan plan = data.plan(sx, sz);
			if (plan == null) {
				throw new GameTestAssertException("the super-region is not planned yet");
			}
			boolean done = false;
			try {
				if (target[0] == null) {
					CapitalPlanner.Entry e = plan.entries().stream().filter(x -> x.state() == CapitalPlanner.State.PLANNED).min(Comparator.comparingInt(x -> x.faction().minSizeChunks())).orElse(null);
					target[0] = e;
					if (e == null) {
						done = true;
						stop(verdict, "no faction was planned");
					}
					player[0] = helper.makeMockServerPlayerInLevel();
					player[0].moveTo(e.x() + 0.5, 100, e.z() + 0.5); //in the town area: the build waits
					level.getChunk(Math.floorDiv(e.x(), 16), Math.floorDiv(e.z(), 16));
					since[0] = helper.getTick();
					throw new GameTestAssertException("the build waits");
				}
				CapitalPlanner.Entry e = target[0];
				String faction = e.faction().name();
				CapitalPlanner.Entry now = plan.of(faction);
				if (player[0] != null) {
					if (helper.getTick() - since[0] < 20) {
						throw new GameTestAssertException("the player waits");
					}
					//the player places one block on the ground at the centre, then leaves
					BlockPos pos = level.getHeightmapPos(Heightmap.Types.WORLD_SURFACE, new BlockPos(e.x(), 0, e.z()));
					BlockSnapshot snapshot = BlockSnapshot.create(level.dimension(), level, pos);
					level.setBlock(pos, Blocks.COBBLESTONE.defaultBlockState(), 3);
					NeoForge.EVENT_BUS.post(new BlockEvent.EntityPlaceEvent(snapshot, level.getBlockState(pos.below()), player[0]));
					placed[0] = pos;
					level.getServer().getPlayerList().remove(player[0]);
					player[0] = null;
					throw new GameTestAssertException("the player left");
				}
				if (now.state() == CapitalPlanner.State.BUILT) {
					done = true;
					stop(verdict, "the capital was built over the player's block at " + placed[0]);
				}
				if (now.state() == CapitalPlanner.State.REFUSED || (now.state() == CapitalPlanner.State.PLANNED && now.x() == e.x() && now.z() == e.z())) {
					throw new GameTestAssertException("waiting for the refusal and the next candidate: " + now.state());
				}
				done = true;
				if (data.tries(sx, sz, faction) != 0) {
					stop(verdict, "the player's block cost " + data.tries(sx, sz, faction) + " tries, not 0");
				}
				if (now.state() != CapitalPlanner.State.PLANNED) {
					stop(verdict, "no next candidate was planned: " + now.state());
				}
				if (!level.getBlockState(placed[0]).is(Blocks.COBBLESTONE)) {
					stop(verdict, "the player's block at " + placed[0] + " is gone: " + level.getBlockState(placed[0]));
				}
				if (townMap(level).getReservations().contains(CapitalRegions.reservation(level, e))) {
					stop(verdict, "the refused square is still reserved");
				}
			}
			finally {
				if (done) {
					if (player[0] != null) {
						level.getServer().getPlayerList().remove(player[0]);
					}
					cleanUp(level, sx, sz);
				}
			}
		});
	}
}
