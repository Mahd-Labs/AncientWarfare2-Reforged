package net.shadowmage.ancientwarfare.structure.api;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

public interface IStructureBuilder {

	boolean placeBlock(BlockPos pos, BlockState state, int priority);

	/*
	 * the content mapping key of a class in this structure (one pick per class per structure, ContentPicker.key)
	 */
	default long contentKey(String cls) {
		return net.shadowmage.ancientwarfare.structure.util.ContentPicker.key(0L, "", BlockPos.ZERO, cls);
	}
}
