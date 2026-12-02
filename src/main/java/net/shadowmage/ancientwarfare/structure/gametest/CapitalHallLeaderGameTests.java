package net.shadowmage.ancientwarfare.structure.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.structure.gamedata.StructureEntry;
import net.shadowmage.ancientwarfare.structure.init.AWStructureBlocks;
import net.shadowmage.ancientwarfare.structure.template.build.StructureBB;
import net.shadowmage.ancientwarfare.structure.tile.SpawnerSettings;
import net.shadowmage.ancientwarfare.structure.tile.TileAdvancedSpawner;
import net.shadowmage.ancientwarfare.structure.town.CapitalHallPlacer;
import net.shadowmage.ancientwarfare.structure.town.CapitalTable;
import net.shadowmage.ancientwarfare.structure.town.TownGenerator;

import java.util.List;

import static net.shadowmage.ancientwarfare.structure.gametest.CapitalHallPlacementGameTests.*;

/*
 * The capital hall goes beside the town's leader: the spawner in the row's piece whose entity is a faction leader of
 * the row's faction (an elite leader before a plain one), on the nearest free cell within 4 of it; the table's spot
 * only when no leader spawner has a free cell beside it.
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class CapitalHallLeaderGameTests {
	private static final String TEMPLATE = "npc_empty";

	/* an advanced spawner at rel spawning one entity of this id with this faction name */
	static void spawner(GameTestHelper helper, BlockPos rel, String entityId, String faction) {
		helper.setBlock(rel, AWStructureBlocks.ADVANCED_SPAWNER.get());
		TileAdvancedSpawner tile = helper.getBlockEntity(rel);
		SpawnerSettings settings = new SpawnerSettings();
		CompoundTag tag = new CompoundTag();
		SpawnerSettings.getDefaultSettings().writeToNBT(tag);
		settings.readFromNBT(tag);
		settings.getSpawnGroups().clear();
		SpawnerSettings.EntitySpawnGroup group = new SpawnerSettings.EntitySpawnGroup(settings);
		SpawnerSettings.EntitySpawnSettings entity = new SpawnerSettings.EntitySpawnSettings(group);
		entity.setEntityToSpawn(ResourceLocation.parse(entityId));
		CompoundTag custom = new CompoundTag();
		custom.putString("factionName", faction);
		entity.setCustomSpawnTag(custom);
		group.addSpawnSetting(entity);
		settings.addSpawnGroup(group);
		tile.setSettings(settings);
	}

	/* the row's piece as built over the whole test area (y 1 to 10, not turned); its spot lies outside the area */
	private static List<TownGenerator.PlacedPiece> piece(GameTestHelper helper, CapitalTable.Row row) {
		BlockPos min = helper.absolutePos(new BlockPos(0, 1, 0));
		BlockPos max = helper.absolutePos(new BlockPos(15, 10, 15));
		return List.of(new TownGenerator.PlacedPiece(row.piece(), new StructureBB(min, max), 0, new Vec3i(16, 10, 16), min, Direction.NORTH, false));
	}

	private static final String ELITE = AncientWarfare.MOD_ID + ":faction.leader.elite";
	private static final String PLAIN = AncientWarfare.MOD_ID + ":faction.leader";

	/* an elite leader, a plain leader nearer the spot, a soldier and another faction's elite leader: the hall goes beside the elite leader of the town's faction */
	@GameTest(template = TEMPLATE, timeoutTicks = 40, batch = "capitalHallLeader")
	public static void hallGoesBesideTheEliteLeader(GameTestHelper helper) {
		floor(helper);
		CapitalTable.Row row = CapitalTable.row("NoggWalledTown").orElseThrow();
		StructureEntry e = town(helper);
		try {
			spawner(helper, new BlockPos(12, 2, 12), ELITE, "wizardly"); //the row's second faction counts
			spawner(helper, new BlockPos(3, 2, 3), PLAIN, "nogg");
			spawner(helper, new BlockPos(8, 2, 8), AncientWarfare.MOD_ID + ":faction.soldier", "nogg");
			spawner(helper, new BlockPos(2, 2, 13), ELITE, "norska"); //not the town's faction
			List<BlockPos> leaders = CapitalHallPlacer.leaderSpawners(helper.getLevel(), piece(helper, row).get(0).bb(), row, helper.absolutePos(new BlockPos(15, 10, 15)));
			check(leaders.size() == 2 && leaders.get(0).equals(helper.absolutePos(new BlockPos(12, 2, 12))), "leaders found, elite first: " + leaders);
			CapitalHallPlacer.Result r = CapitalHallPlacer.place(helper.getLevel(), e, row, piece(helper, row));
			check(r.where() == CapitalHallPlacer.Where.LEADER, "placed by " + r.where() + " at " + r.pos());
			BlockPos elite = helper.absolutePos(new BlockPos(12, 2, 12));
			check(r.pos().distSqr(elite) <= 9, "the hall " + r.pos() + " is not within 3 of the elite leader " + elite);
			checkHall(helper, e, r.pos(), "beside the leader");
		}
		finally {
			clearHall(helper, e);
			retire(e);
		}
		helper.succeed();
	}

	/* no elite leader: a plain leader of the town's faction is used */
	@GameTest(template = TEMPLATE, timeoutTicks = 40, batch = "capitalHallLeader")
	public static void plainLeaderWhenNoElite(GameTestHelper helper) {
		floor(helper);
		CapitalTable.Row row = CapitalTable.row("UndeadWalledGraveyard").orElseThrow();
		StructureEntry e = town(helper);
		try {
			e.name = row.town();
			spawner(helper, new BlockPos(5, 2, 11), PLAIN, "undead");
			CapitalHallPlacer.Result r = CapitalHallPlacer.place(helper.getLevel(), e, row, piece(helper, row));
			BlockPos leader = helper.absolutePos(new BlockPos(5, 2, 11));
			check(r.where() == CapitalHallPlacer.Where.LEADER && r.pos().distSqr(leader) <= 9, "placed by " + r.where() + " at " + r.pos() + ", leader " + leader);
		}
		finally {
			clearHall(helper, e);
			retire(e);
		}
		helper.succeed();
	}

	/* the leader walled in (no free cell within 4): the table's spot rules follow (here the spot is outside, so a fallback) */
	@GameTest(template = TEMPLATE, timeoutTicks = 40, batch = "capitalHallLeader")
	public static void walledInLeaderFallsBack(GameTestHelper helper) {
		floor(helper);
		CapitalTable.Row row = CapitalTable.row("EmpireWalledCity").orElseThrow();
		StructureEntry e = town(helper);
		try {
			for (BlockPos p : BlockPos.betweenClosed(new BlockPos(0, 2, 0), new BlockPos(15, 8, 15))) {
				helper.setBlock(p, net.minecraft.world.level.block.Blocks.STONE);
			}
			spawner(helper, new BlockPos(7, 4, 7), ELITE, "empire");
			CapitalHallPlacer.Result r = CapitalHallPlacer.place(helper.getLevel(), e, row, piece(helper, row));
			check(r.where() != CapitalHallPlacer.Where.LEADER, "a walled-in leader got the hall at " + r.pos());
		}
		finally {
			for (BlockPos p : BlockPos.betweenClosed(new BlockPos(0, 2, 0), new BlockPos(15, 10, 15))) {
				helper.setBlock(p, net.minecraft.world.level.block.Blocks.AIR);
			}
			clearHall(helper, e);
			retire(e);
		}
		helper.succeed();
	}
}
