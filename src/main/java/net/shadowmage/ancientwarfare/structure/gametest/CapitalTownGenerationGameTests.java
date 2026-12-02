package net.shadowmage.ancientwarfare.structure.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestGenerator;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestFunction;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.npc.init.AWNPCBlocks;
import net.shadowmage.ancientwarfare.structure.gamedata.StructureEntry;
import net.shadowmage.ancientwarfare.structure.gamedata.StructureMap;
import net.shadowmage.ancientwarfare.structure.item.ItemTownBuilder;
import net.shadowmage.ancientwarfare.structure.tile.TileAdvancedSpawner;
import net.shadowmage.ancientwarfare.structure.town.CapitalHallPlacer;
import net.shadowmage.ancientwarfare.structure.town.CapitalTable;
import net.shadowmage.ancientwarfare.structure.town.TownBoundingArea;
import net.shadowmage.ancientwarfare.structure.town.TownTemplate;
import net.shadowmage.ancientwarfare.structure.town.TownTemplateManager;
import net.shadowmage.ancientwarfare.structure.town.WorldTownGenerator;
import net.shadowmage.ancientwarfare.structure.worldgen.WorldGenTickHandler;
import net.shadowmage.ancientwarfare.structure.worldgen.WorldStructureGenerator;

import java.util.ArrayList;
import java.util.List;

/*
 * -Daw.gametest.capitalTowns=true generates each walled town of the pack (the five capitals) far from the tests, at the
 * template's smallest and largest size, one batch each, and checks that the town got its capital hall, that the hall
 * is found as its town's hall and lies in its own area, and that a faction leader spawner of the town's faction stands
 * within 3 blocks of it. The log line "GameTest capital town" names where the hall stands and the leader beside it. Nothing without the property (a town takes minutes).
 */
@GameTestHolder(AncientWarfare.MOD_ID)
public class CapitalTownGenerationGameTests {
	private static final String TEMPLATE = AncientWarfare.MOD_ID + ":automation_empty";

	@GameTestGenerator
	public static java.util.Collection<TestFunction> capitalTowns() {
		List<TestFunction> out = new ArrayList<>();
		if (!Boolean.getBoolean("aw.gametest.capitalTowns")) {
			return out;
		}
		for (int i = 0; i < CapitalTable.ROWS.size(); i++) {
			CapitalTable.Row row = CapitalTable.ROWS.get(i);
			for (boolean largest : new boolean[] {false, true}) {
				int index = i * 2 + (largest ? 1 : 0);
				String size = largest ? "max" : "min";
				out.add(new TestFunction("capitalTown" + row.town() + size, "capitaltown_" + row.town().toLowerCase(java.util.Locale.ROOT) + "_" + size, TEMPLATE, 12000, 0, true,
						helper -> generate(helper, row, index, largest)));
			}
		}
		return out;
	}

	private static void generate(GameTestHelper helper, CapitalTable.Row row, int index, boolean largest) {
		ServerLevel level = helper.getLevel();
		TownTemplate town = TownTemplateManager.INSTANCE.getTemplate(row.town()).orElseThrow(() -> new GameTestAssertException("town template " + row.town() + " is not loaded"));
		BlockPos far = helper.absolutePos(BlockPos.ZERO).offset(-9000, 0, index * 1000);
		level.getChunk(far.getX() >> 4, far.getZ() >> 4);
		//the Undead catacombs reach 12 below the town's ground and the flat test world's floor is 4 deep: that town is
		//built 16 higher (on a raised ground), so its boss room exists as in a normal world
		int raise = row.town().equals("UndeadWalledGraveyard") ? 16 : 0;
		int groundY = WorldStructureGenerator.getTargetY(level, far.getX(), far.getZ(), false) + raise;
		int size = largest ? town.getMaxSize() : town.getMinSize();
		TownBoundingArea area = ItemTownBuilder.getTownArea(level, new BlockPos(far.getX(), groundY, far.getZ()), Direction.SOUTH, size, size);
		WorldTownGenerator.INSTANCE.generate(level, area, town);
		BlockPos centre = new BlockPos(area.getCenterX(), area.getSurfaceY() + 1, area.getCenterZ());
		String info = row.town() + " " + area;
		long start = System.currentTimeMillis();
		helper.succeedWhen(() -> {
			if (!WorldGenTickHandler.INSTANCE.isIdle()) {
				throw new GameTestAssertException("town generation is still running: " + info);
			}
			StructureEntry e = StructureMap.get(level).getStructureAt(level, centre).filter(s -> s.getName().equals(row.town()))
					.orElseThrow(() -> new GameTestAssertException("no structure entry of " + info));
			BlockPos hall = e.getCapitalHallPos();
			if (hall == null || !level.getBlockState(hall).is(AWNPCBlocks.CAPITAL_HALL.get())) {
				throw new GameTestAssertException("no capital hall in " + info + ": entry " + hall + (hall == null ? "" : " holds " + level.getBlockState(hall)));
			}
			//the hall belongs to its town wherever it stands (catacombs below the town box, a tower above it)
			if (!net.shadowmage.ancientwarfare.structure.util.CapitalClaim.capitalEntryAt(level, hall).map(x -> x == e).orElse(false)) {
				throw new GameTestAssertException("the hall at " + hall + " is not found as its town's hall: " + info);
			}
			if (!(level.getBlockEntity(hall) instanceof net.shadowmage.ancientwarfare.npc.tile.TileCapitalHall tile) || !tile.inArea(hall)) {
				throw new GameTestAssertException("the hall at " + hall + " is outside its own area: " + info);
			}
			//the leader of the town stands beside the hall: an (elite) faction leader spawner of the row's faction within 3
			//(the far test town's chunks may have unloaded since it was built: the ones around the hall are loaded for the scan)
			for (int cx = (hall.getX() - 3) >> 4; cx <= (hall.getX() + 3) >> 4; cx++) {
				for (int cz = (hall.getZ() - 3) >> 4; cz <= (hall.getZ() + 3) >> 4; cz++) {
					level.getChunk(cx, cz);
				}
			}
			BlockPos leader = null;
			int leaderRank = 9;
			List<BlockPos> leadersInTown = CapitalHallPlacer.leaderSpawners(level, net.shadowmage.ancientwarfare.structure.util.CapitalArea.box(level, e), row, hall);
			for (BlockPos p : leadersInTown) {
				int r = rankAt(level, p, row);
				if (p.distSqr(hall) <= 9 && (leader == null || r < leaderRank || (r == leaderRank && p.distSqr(hall) < leader.distSqr(hall)))) {
					leader = p;
					leaderRank = r;
				}
			}
			AncientWarfare.LOG.info("GameTest capital town: {} hall at {} (town centre {}), leader spawner within 3: {}{}; leader spawners in the town: {}, {} s", info, hall, centre, leader,
					leader == null ? "" : (leaderRank == 0 ? " elite" : " plain") + " (distance " + String.format(java.util.Locale.ROOT, "%.1f", Math.sqrt(leader.distSqr(hall))) + ")",
					leadersInTown.size(), (System.currentTimeMillis() - start) / 1000);
			if (leader == null && row.town().equals("NoggWalledTown") && !largest && leadersInTown.isEmpty()) {
				//the smallest Nogg town builds neither the University nor its unique building: no leader to stand beside
				AncientWarfare.LOG.info("GameTest capital town: {}: no leader spawner in the town at the smallest size, not asserted", info);
				return;
			}
			if (leader == null) {
				throw new GameTestAssertException("no leader spawner within 3 blocks of the hall at " + hall + " in " + info + "; leader spawners in the town: " + leadersInTown);
			}
		});
	}

	/* the best leader rank among this spawner's entities of the row's faction (0 elite, 1 plain, 9 none) */
	private static int rankAt(ServerLevel level, BlockPos p, CapitalTable.Row row) {
		int best = 9;
		if (level.getBlockEntity(p) instanceof TileAdvancedSpawner sp) {
			for (var g : sp.getSettings().getSpawnGroups()) {
				for (var x : g.getEntitiesToSpawn()) {
					int r = CapitalHallPlacer.leaderRank(x.getId());
					if (r >= 0 && x.getCustomTag() != null && row.leaderFaction(x.getCustomTag().getString("factionName"))) {
						best = Math.min(best, r);
					}
				}
			}
		}
		return best;
	}
}
