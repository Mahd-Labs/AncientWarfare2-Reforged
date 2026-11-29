package net.shadowmage.ancientwarfare.automation.block;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.shadowmage.ancientwarfare.automation.tile.warehouse2.TileWarehouseNetworkLink;

/*
 * The warehouse network link: the port's block (the same MODE marks, all four sides alike, no facing) with the link's
 * tile, which offers storage mods a view of the warehouse and no item handler.
 */
public class BlockWarehouseNetworkLink extends BlockWarehousePort {
	public BlockWarehouseNetworkLink(String regName) {
		super(regName);
	}

	@Override
	public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
		return new TileWarehouseNetworkLink(pos, state);
	}
}
