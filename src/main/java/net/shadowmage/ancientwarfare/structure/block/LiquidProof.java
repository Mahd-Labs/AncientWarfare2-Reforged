package net.shadowmage.ancientwarfare.structure.block;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.LiquidBlockContainer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;

import javax.annotation.Nullable;

/*
 * A block that flowing liquids do not replace, as its 1.12 material (wood, rock, iron, ground) did not let them in
 * (1.12 BlockDynamicLiquid.isBlocked: material.blocksMovement()). These blocks have an empty or small collision shape,
 * so 1.21 takes their state as not solid and FlowingFluid.canHoldFluid would let water in and break them. A
 * LiquidBlockContainer that takes no liquid is asked first (FlowingFluid.canHoldFluid) and changes nothing else: unlike
 * forceSolidOn it leaves isSolid / blocksMotion alone (pathfinding, heightmaps, hanging entities, spawn floors).
 */
public interface LiquidProof extends LiquidBlockContainer {
	@Override
	default boolean canPlaceLiquid(@Nullable Player player, BlockGetter level, BlockPos pos, BlockState state, Fluid fluid) {
		return false;
	}

	@Override
	default boolean placeLiquid(LevelAccessor level, BlockPos pos, BlockState state, FluidState fluidState) {
		return false;
	}
}
