package net.shadowmage.ancientwarfare.npc.block;

import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.NoteBlockInstrument;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.shadowmage.ancientwarfare.npc.tile.TileCapitalHall;

import javax.annotation.Nullable;

/*
 * The capital hall: the town hall of a faction capital. Unbreakable in survival, explosion-proof and immovable. It has
 * no item: it is placed with its town (or by an operator command), never by hand, so no player owns one by placing it.
 */
public class BlockCapitalHall extends BlockTownHall {

	public BlockCapitalHall() {
		super(baseProperties().mapColor(MapColor.GOLD).instrument(NoteBlockInstrument.BASEDRUM).noOcclusion()
				.strength(-1.0F, 3600000.0F).pushReaction(PushReaction.BLOCK), "capital_hall");
	}

	@Override
	public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
		return new TileCapitalHall(pos, state);
	}

	/* never placed by a player: no structures-tab note, no owner from the placer */
	@Override
	public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
	}

	/* no entity breaks it either (the Wither, the ender dragon) */
	@Override
	public boolean canEntityDestroy(BlockState state, net.minecraft.world.level.BlockGetter level, BlockPos pos, net.minecraft.world.entity.Entity entity) {
		return false;
	}

	/* pick-block gives nothing: there is no item */
	@Override
	public ItemStack getCloneItemStack(LevelReader level, BlockPos pos, BlockState state) {
		return ItemStack.EMPTY;
	}
}
