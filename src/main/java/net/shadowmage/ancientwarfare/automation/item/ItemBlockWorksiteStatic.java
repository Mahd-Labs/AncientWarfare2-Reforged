package net.shadowmage.ancientwarfare.automation.item;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.shadowmage.ancientwarfare.core.block.BlockRotationHandler;
import net.shadowmage.ancientwarfare.core.block.BlockRotationHandler.IRotatableBlock;
import net.shadowmage.ancientwarfare.core.block.BlockRotationHandler.IRotatableTile;
import net.shadowmage.ancientwarfare.core.interfaces.IBoundedSite;
import net.shadowmage.ancientwarfare.core.item.ItemBlockBase;
import net.shadowmage.ancientwarfare.core.owner.IOwnable;
import net.shadowmage.ancientwarfare.core.util.BlockTools;

public class ItemBlockWorksiteStatic extends ItemBlockBase {

	public ItemBlockWorksiteStatic(Block block) {
		super(block);
	}

	@Override
	protected boolean placeBlock(BlockPlaceContext context, BlockState newState) {
		Player player = context.getPlayer();
		if (player == null) {
			return super.placeBlock(context, newState);
		}
		Level world = context.getLevel();
		BlockPos pos = context.getClickedPos();
		Direction playerFacing = player.getDirection();
		/*
		 * TODO validate that block is not inside work bounds of any other nearby worksites ??
         * TODO validate that worksite does not intersect any others
         */
		boolean val = super.placeBlock(context, newState);
		if (val) {
			BlockEntity worksite = world.getBlockEntity(pos);
			if (worksite instanceof IBoundedSite site) {
				/*
				 * 1.12's area: 1 to 4 ahead, from 2 to the left to 4 to the right, 7 wide. Without a size upgrade the
				 * farms and the warehouse allow 5, so a new one started wider than it could ever be set back to, and
				 * the server refused every move of it (public issue 5). The area is now as wide as the block allows,
				 * up to those 7, from 2 to the left as before (5 wide: 2 to the right; the quarry keeps 7).
				 */
				int width = Math.min(7, site.getBoundsMaxWidth());
				int depth = Math.min(4, site.getBoundsMaxWidth());
				BlockPos pos1 = pos.relative(playerFacing).relative(playerFacing.getCounterClockWise(), 2);
				BlockPos pos2 = pos.relative(playerFacing, depth).relative(playerFacing.getClockWise(), width - 3);
				site.setBounds(pos1, pos2);
			}
			if (worksite instanceof IOwnable) {
				((IOwnable) worksite).setOwner(player);
			}
			if (worksite instanceof IRotatableTile) {
				Direction facing = BlockRotationHandler.getFaceForPlacement(player, (IRotatableBlock) getBlock(), context.getClickedFace());
				((IRotatableTile) worksite).setPrimaryFacing(facing);
			}
			BlockTools.notifyBlockUpdate(world, pos);
		}
		return val;
	}

}
