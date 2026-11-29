package net.shadowmage.ancientwarfare.core.container;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.level.block.entity.BlockEntity;

/*
 * Created by Olivier on 05/02/2015.
 */
public class ContainerTileBase<T extends BlockEntity> extends ContainerBase {

	public final T tileEntity;

	@SuppressWarnings("unchecked")
	public ContainerTileBase(Player player, int x, int y, int z) {
		super(player);
		tileEntity = (T) player.level().getBlockEntity(new BlockPos(x, y, z));
		if (tileEntity == null) {
			throw new IllegalArgumentException("Tile is null");
		}
	}

	/*
	 * Every click, drag and shift-click marks the tile changed on the server. A slot of ours is a NeoForge SlotItemHandler,
	 * whose setChanged goes nowhere, and a shift-click merges into a stack or moves part of one in place, which the item
	 * handler never sees: without the mark the chunk could be saved with the old slots while the player's side was saved
	 * with the new ones (items lost or doubled on a reload).
	 */
	@Override
	public void clicked(int slotId, int button, ClickType clickType, Player player) {
		super.clicked(slotId, button, clickType, player);
		if (!player.level().isClientSide) {
			tileEntity.setChanged();
		}
	}

	@Override
	public boolean canInteractWith(Player player) {
		return !tileEntity.isRemoved() && tileEntity.getBlockPos().distToCenterSqr(player.getX(), player.getY(), player.getZ()) <= 64D;
	}

	@Override
	public final boolean equals(Object o) {
		return this == o || o instanceof ContainerTileBase && tileEntity.equals(((ContainerTileBase<?>) o).tileEntity);
	}

	@Override
	public final int hashCode() {
		return tileEntity.hashCode();
	}
}
