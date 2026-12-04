package net.shadowmage.ancientwarfare.structure.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlockContainer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.shadowmage.ancientwarfare.AncientWarfare;

import java.util.ArrayList;
import java.util.List;

/*
 * The structure blocks of the templates that 1.12 protected from liquids by their material (wood, rock, iron, ground)
 * but whose 1.21 state lets flowing water in (empty or small collision shape, so not solid): a state takes water when it
 * neither blocks motion nor is a LiquidBlockContainer that refuses water (FlowingFluid.canHoldFluid). Then each block,
 * on stone, gets water above and beside it in the test's own ticking area for 60 ticks.
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class LiquidProofBlocksGameTests {
	private static final String[] IDS = {"protection_flag", "decorative_flag", "fire_pit", "statue", "altar_candle", "chair", "stool", "tribal_chair",
			"gibbet", "coin_stack_gold", "coin_stack_silver", "coin_stack_copper", "coin_stack_ancient"};

	private static Block block(String id) {
		return BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath(AncientWarfare.MOD_ID, id));
	}

	private static boolean takesWater(GameTestHelper helper, BlockState state) {
		if (state.blocksMotion()) {
			return false;
		}
		return !(state.getBlock() instanceof LiquidBlockContainer container) || container.canPlaceLiquid(null, helper.getLevel(), BlockPos.ZERO, state, Fluids.WATER);
	}

	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = "automation_empty", batch = "liquid_proof_blocks", timeoutTicks = 200)
	public static void templateBlocksHoldBackWater(GameTestHelper helper) {
		List<String> open = new ArrayList<>();
		for (String id : IDS) {
			Block block = block(id);
			helper.assertTrue(block != Blocks.AIR, "no block " + id);
			long states = block.getStateDefinition().getPossibleStates().stream().filter(s -> takesWater(helper, s)).count();
			if (states > 0) {
				open.add(id + " (" + states + " states)");
			}
		}
		List<BlockPos> cells = new ArrayList<>();
		for (int i = 0; i < IDS.length; i++) {
			BlockPos cell = new BlockPos((i % 5) * 2, 10, (i / 5) * 2);
			cells.add(cell);
			helper.setBlock(cell.below(), Blocks.STONE.defaultBlockState());
			helper.setBlock(cell, block(IDS[i]).defaultBlockState());
		}
		for (BlockPos cell : cells) {
			helper.setBlock(cell.above(), Blocks.WATER.defaultBlockState());
			helper.setBlock(cell.east(), Blocks.WATER.defaultBlockState());
		}
		helper.runAfterDelay(60, () -> {
			List<String> gone = new ArrayList<>();
			for (int i = 0; i < IDS.length; i++) {
				BlockState state = helper.getBlockState(cells.get(i));
				if (!state.is(block(IDS[i]))) {
					gone.add(IDS[i] + " -> " + state.getBlock());
				}
			}
			for (BlockPos cell : cells) {
				for (BlockPos p : BlockPos.betweenClosed(cell.offset(-1, -1, -1), cell.offset(1, 3, 1))) {
					helper.setBlock(p.immutable(), Blocks.AIR.defaultBlockState());
				}
			}
			helper.assertTrue(open.isEmpty() && gone.isEmpty(), "states that take water: " + open + "; washed away after 60 ticks: " + gone);
			helper.succeed();
		});
	}
}
