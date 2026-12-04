package net.shadowmage.ancientwarfare.structure.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.structure.config.AWStructureStatics;
import net.shadowmage.ancientwarfare.structure.template.StructureTemplate;
import net.shadowmage.ancientwarfare.structure.template.StructureTemplateManager;
import net.shadowmage.ancientwarfare.structure.template.build.StructureBB;
import net.shadowmage.ancientwarfare.structure.template.build.StructureBuilder;
import net.shadowmage.ancientwarfare.structure.template.build.StructurePlacementQueue;
import net.shadowmage.ancientwarfare.structure.tile.TileAdvancedSpawner;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/*
 * EmpireTownGenCountsCastle built by "/awstructure build" (StructurePlacementQueue, budgeted) has 129 of
 * its 132 advanced spawners left 9 s later with no player near; the three largecroc rules (stand-in minecraft:turtle) are
 * gone. The command's path is run here (the queue, ticked to completion), then every spawner gets its first tick
 * (TileAdvancedSpawner.update) with no player in range, as a ticking chunk would give it.
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class CastleSpawnerTickGameTests {
	private static final String CASTLE = "EmpireTownGenCountsCastle";

	private static String count(ServerLevel level, StructureBB bb, boolean tick) {
		int spawners = 0;
		Map<String, Integer> ids = new TreeMap<>();
		for (BlockPos p : BlockPos.betweenClosed(bb.min, bb.max)) {
			if (level.getBlockEntity(p) instanceof TileAdvancedSpawner te) {
				if (tick) {
					te.update();
					if (!(level.getBlockEntity(p) instanceof TileAdvancedSpawner)) {
						continue;
					}
				}
				spawners++;
				TileAdvancedSpawner copy = new TileAdvancedSpawner(p.immutable(), level.getBlockState(p));
				copy.readFromNBT(te.saveWithoutMetadata(level.registryAccess()));
				copy.getSettings().getSpawnGroups().forEach(g -> g.getEntitiesToSpawn().forEach(e -> ids.merge("reloaded " + e.getId(), 1, Integer::sum)));
				te.getSettings().getSpawnGroups().forEach(g -> g.getEntitiesToSpawn().forEach(e -> ids.merge(e.getId().toString(), 1, Integer::sum)));
			}
		}
		return spawners + " " + ids;
	}

	private static void clear(ServerLevel level, StructureBB bb) {
		for (BlockPos p : BlockPos.betweenClosed(bb.min, bb.max)) {
			level.removeBlockEntity(p);
			level.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
		}
	}

	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = "automation_empty", batch = "castle_spawner_tick", timeoutTicks = 1400)
	public static void castleSpawnersSurviveTheirFirstTick(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		StructureTemplate template = StructureTemplateManager.getTemplate(CASTLE).orElse(null);
		if (template == null) {
			helper.fail(CASTLE + " not loaded");
			return;
		}
		BlockPos origin = helper.absolutePos(BlockPos.ZERO);
		StructureBuilder instant = new StructureBuilder(level, template, Direction.SOUTH, new BlockPos(origin.getX() + 12000, 100, origin.getZ() + 12000));
		instant.instantConstruction();
		String instantBuilt = count(level, instant.getBoundingBox(), false);
		String instantTicked = count(level, instant.getBoundingBox(), true);
		clear(level, instant.getBoundingBox());

		boolean wasBudgeted = AWStructureStatics.budgetedPlacement;
		AWStructureStatics.budgetedPlacement = true;
		boolean[] done = {false};
		StructureBuilder queued = new StructureBuilder(level, template, Direction.SOUTH, new BlockPos(origin.getX() + 12200, 100, origin.getZ() + 12000));
		StructurePlacementQueue.INSTANCE.build(queued, null, () -> done[0] = true);
		AWStructureStatics.budgetedPlacement = wasBudgeted;
		StructurePlacementQueue.INSTANCE.finishAll(); //the queue's own work, to the end now
		{
			helper.assertTrue(done[0], "queued build not complete");
			net.minecraft.nbt.CompoundTag turtleTile = null;
			for (BlockPos p : BlockPos.betweenClosed(queued.getBoundingBox().min, queued.getBoundingBox().max)) {
				if (turtleTile == null && level.getBlockEntity(p) instanceof TileAdvancedSpawner te && te.getSettings().getSpawnGroups().stream().anyMatch(g -> g.getEntitiesToSpawn().stream().anyMatch(e -> e.getId().getPath().equals("turtle")))) {
					turtleTile = te.saveWithoutMetadata(level.registryAccess());
				}
			}
			String built = count(level, queued.getBoundingBox(), false);
			int open = 0;
			for (BlockPos p : BlockPos.betweenClosed(queued.getBoundingBox().min, queued.getBoundingBox().max)) {
				if (level.getBlockEntity(p) instanceof TileAdvancedSpawner && (fluidMayEnter(level, p, net.minecraft.world.level.material.Fluids.WATER) || fluidMayEnter(level, p, net.minecraft.world.level.material.Fluids.LAVA))) {
					open++;
				}
			}
			final int openToWater = open;
			String ticked = count(level, queued.getBoundingBox(), true);
			clear(level, queued.getBoundingBox());
			String all = openToWater + " spawners water or lava can flow into; instant built " + instantBuilt + " / after a tick " + instantTicked + "; queued built " + built + " / after a tick " + ticked;
			helper.assertTrue(openToWater == 0 && ticked.startsWith("132 ") && ticked.contains("minecraft:turtle=3") && ticked.contains("reloaded minecraft:turtle=3") && instantTicked.startsWith("132 "), all);
			helper.assertTrue(turtleTile != null, "no turtle spawner in the queued build");
			//the same tile in the test's own ticking area, water above and beside it, as on a server
			BlockPos cell = new BlockPos(1, 2, 1);
			helper.setBlock(cell, net.shadowmage.ancientwarfare.structure.init.AWStructureBlocks.ADVANCED_SPAWNER.get().defaultBlockState());
			((TileAdvancedSpawner) helper.getBlockEntity(cell)).readFromNBT(turtleTile);
			helper.setBlock(cell.above(), Blocks.WATER.defaultBlockState());
			helper.setBlock(cell.east(), Blocks.WATER.defaultBlockState());
			BlockPos lavaCell = new BlockPos(5, 2, 1);
			helper.setBlock(lavaCell, net.shadowmage.ancientwarfare.structure.init.AWStructureBlocks.ADVANCED_SPAWNER.get().defaultBlockState());
			((TileAdvancedSpawner) helper.getBlockEntity(lavaCell)).readFromNBT(turtleTile);
			helper.setBlock(lavaCell.above(), Blocks.LAVA.defaultBlockState());
			helper.setBlock(lavaCell.east(), Blocks.LAVA.defaultBlockState());
			helper.runAfterDelay(100, () -> {
				net.minecraft.world.level.block.state.BlockState state = helper.getBlockState(cell);
				net.minecraft.world.level.block.state.BlockState lavaState = helper.getBlockState(lavaCell);
				for (BlockPos q : List.of(lavaCell.above(), lavaCell.east(), lavaCell)) {
					helper.setBlock(q, Blocks.AIR.defaultBlockState());
				}
				String groups = helper.getLevel().getBlockEntity(helper.absolutePos(cell)) instanceof TileAdvancedSpawner te2 ? te2.getSettings().getSpawnGroups().size() + " groups" : "no tile";
				helper.setBlock(cell.above(), Blocks.AIR.defaultBlockState());
				helper.setBlock(cell.east(), Blocks.AIR.defaultBlockState());
				helper.setBlock(cell, Blocks.AIR.defaultBlockState());
				helper.assertTrue(state.is(net.shadowmage.ancientwarfare.structure.init.AWStructureBlocks.ADVANCED_SPAWNER.get()), "turtle spawner after 100 ticking ticks under water: " + state + ", " + groups);
				helper.assertTrue(lavaState.is(net.shadowmage.ancientwarfare.structure.init.AWStructureBlocks.ADVANCED_SPAWNER.get()), "turtle spawner after 100 ticking ticks under lava: " + lavaState);
				helper.succeed();
			});
		}
	}

	/*
	 * what FlowingFluid.canHoldFluid answers for this cell (1.21.1): may the fluid flow in and replace the block
	 */
	static boolean fluidMayEnter(net.minecraft.world.level.Level level, BlockPos pos, net.minecraft.world.level.material.Fluid fluid) {
		net.minecraft.world.level.block.state.BlockState state = level.getBlockState(pos);
		net.minecraft.world.level.block.Block block = state.getBlock();
		if (block instanceof net.minecraft.world.level.block.LiquidBlockContainer container) {
			return container.canPlaceLiquid(null, level, pos, state, fluid);
		}
		if (block instanceof net.minecraft.world.level.block.DoorBlock || state.is(net.minecraft.tags.BlockTags.SIGNS) || state.is(Blocks.LADDER) || state.is(Blocks.SUGAR_CANE) || state.is(Blocks.BUBBLE_COLUMN)) {
			return false;
		}
		if (state.is(Blocks.NETHER_PORTAL) || state.is(Blocks.END_PORTAL) || state.is(Blocks.END_GATEWAY) || state.is(Blocks.STRUCTURE_VOID)) {
			return false;
		}
		return !state.blocksMotion();
	}
}
