package net.shadowmage.ancientwarfare.automation.tile.worksite.cropfarm;

import net.shadowmage.ancientwarfare.automation.tile.worksite.TileWorksiteFarm;
import net.shadowmage.ancientwarfare.automation.tile.worksite.WorksiteDrops;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.BonemealableBlock;
import net.minecraft.world.level.block.BushBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.NonNullList;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.items.IItemHandler;
import net.shadowmage.ancientwarfare.core.util.BlockTools;
import net.shadowmage.ancientwarfare.core.util.InventoryTools;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class CropDefault implements ICrop {
	@Override
	public List<BlockPos> getPositionsToHarvest(Level level, BlockPos pos, BlockState state) {
		if (state.getBlock() instanceof BonemealableBlock && !((BonemealableBlock) state.getBlock()).isValidBonemealTarget(level, pos, state)) {
			return Collections.singletonList(pos);
		}
		return Collections.emptyList();
	}

	@Override
	public boolean canBeFertilized(BlockState state, Level level, BlockPos pos) {
		if (!(state.getBlock() instanceof BonemealableBlock)) {
			return false;
		}

		BonemealableBlock growable = (BonemealableBlock) state.getBlock();

		return growable.isValidBonemealTarget(level, pos, state) && growable.isBonemealSuccess(level, level.random, pos, state);
	}

	@Override
	public boolean harvest(Level level, BlockState state, BlockPos pos, int fortune, IItemHandler inventory) {
		NonNullList<ItemStack> stacks = NonNullList.create();

		getDrops(stacks, level, pos, state, fortune);

		//the rest of the same plant above (a rice panicle on its rice) can't stand without this block: it is harvested
		//with it, its drops into the farm, instead of breaking off as an item on the ground
		List<BlockPos> plantAbove = getPlantAbove(level, pos, state);
		NonNullList<ItemStack> aboveStacks = NonNullList.create();
		for (BlockPos abovePos : plantAbove) {
			BlockState aboveState = level.getBlockState(abovePos);
			if (!BlockTools.canBreakBlock(level, abovePos, aboveState)) {
				return false;
			}
			WorksiteDrops.getDrops(aboveStacks, level, abovePos, aboveState, fortune);
		}

		NonNullList<ItemStack> allStacks = NonNullList.create();
		allStacks.addAll(stacks);
		allStacks.addAll(aboveStacks);
		if (!InventoryTools.canInventoryHold(inventory, allStacks)) {
			return false;
		}

		List<BlockState> removedAbove = new ArrayList<>();
		for (BlockPos abovePos : plantAbove) {
			removedAbove.add(removeQuietly(level, abovePos));
		}

		if (!breakCrop(level, pos, state)) {
			notifyRemoved(level, plantAbove, removedAbove);
			InventoryTools.insertOrDropItems(inventory, aboveStacks, level, pos);
			return false;
		}
		notifyRemoved(level, plantAbove, removedAbove);

		ItemStack plantable = InventoryTools.removeItem(stacks, TileWorksiteFarm::isPlantableItem, 1);
		stacks.addAll(aboveStacks);

		//the drops go in before the replant (another mod's placement code) runs, so a replant that
		//throws loses at most the one seed, never the harvest
		InventoryTools.insertOrDropItems(inventory, stacks, level, pos);

		if (!plantable.isEmpty() && !BlockTools.placeItemBlock(plantable.copy(), level, pos, Direction.UP)) {
			InventoryTools.insertOrDropItem(inventory, plantable, level, pos); //not planted: the seed is kept
		}
		return true;
	}

	private static final int MAX_PLANT_ABOVE = 8;

	/*
	 * The plant blocks above pos that stand only because of the block below them, top first. Each block up is asked
	 * whether it can still stand in a read-only view where pos and the blocks found so far are already gone; the world
	 * itself is not changed (block entities of crops stay as they are). Nothing is asked when the block above is not a
	 * plant, so a crop with air above is not touched here.
	 */
	protected List<BlockPos> getPlantAbove(Level level, BlockPos pos, BlockState state) {
		if (!isPlant(level.getBlockState(pos.above()))) {
			return Collections.emptyList();
		}
		List<BlockPos> found = new ArrayList<>();
		TakenBlocksView view = new TakenBlocksView(level);
		view.take(pos);
		for (BlockPos p = pos.above(); found.size() < MAX_PLANT_ABOVE; p = p.above()) {
			BlockState s = level.getBlockState(p);
			if (!isPlant(s) || standsIn(view, s, p)) {
				break;
			}
			found.add(p);
			view.take(p);
		}
		Collections.reverse(found);
		return found;
	}

	private static boolean viewRefusedLogged = false;

	/* a block whose canSurvive can't take the view (another mod casting it to Level) is treated as standing on its own */
	private static boolean standsIn(TakenBlocksView view, BlockState state, BlockPos pos) {
		try {
			return state.canSurvive(view, pos);
		}
		catch (RuntimeException e) {
			if (!viewRefusedLogged) {
				viewRefusedLogged = true;
				net.shadowmage.ancientwarfare.automation.AncientWarfareAutomation.LOG.debug("Crop farm: {} could not be asked whether it stands without the crop below; it is left standing: {}", state, e.toString());
			}
			return true;
		}
	}

	private static boolean isPlant(BlockState state) {
		return state.getBlock() instanceof BushBlock || state.getBlock() instanceof BonemealableBlock;
	}

	/* takes a block out without telling its neighbours yet, so the block below it does not react to a half-broken plant */
	private static BlockState removeQuietly(Level level, BlockPos pos) {
		BlockState old = level.getBlockState(pos);
		level.setBlock(pos, level.getFluidState(pos).createLegacyBlock(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
		level.levelEvent(2001, pos, Block.getId(old));
		return old;
	}

	private static void notifyRemoved(Level level, List<BlockPos> positions, List<BlockState> oldStates) {
		for (int i = 0; i < positions.size(); i++) {
			BlockPos p = positions.get(i);
			level.updateNeighborsAt(p, oldStates.get(i).getBlock());
			level.getBlockState(p).updateNeighbourShapes(level, p, Block.UPDATE_ALL);
		}
	}

	protected boolean breakCrop(Level level, BlockPos pos, BlockState state) {
		return BlockTools.breakBlockNoDrops(level, pos, state);
	}

	protected void getDrops(NonNullList<ItemStack> stacks, Level level, BlockPos pos, BlockState state, int fortune) {
		WorksiteDrops.getDrops(stacks, level, pos, state, fortune);
	}

	@Override
	public boolean matches(BlockState state) {
		return true;
	}

	@Override
	public boolean matches(ItemStack stack) {
		return true;
	}

	@Override
	public boolean isPlantable(ItemStack stack) {
		return isPlantableItemBlock(stack); //1.12: item instanceof IPlantable (seeds) or item block of an IPlantable block; seeds are block items now
	}

	private boolean isPlantableItemBlock(ItemStack stack) {
		return TileWorksiteFarm.isPlantableItem(stack);
	}
}
