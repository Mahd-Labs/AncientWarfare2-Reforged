package net.shadowmage.ancientwarfare.automation.tile.worksite.fruitfarm;

import net.minecraft.world.level.block.BonemealableBlock;
import net.shadowmage.ancientwarfare.automation.init.AWAutomationBlocks;

import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.items.wrapper.CombinedInvWrapper;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.items.IItemHandler;
import net.shadowmage.ancientwarfare.automation.registry.FruitFarmRegistry;
import net.shadowmage.ancientwarfare.automation.tile.worksite.IWorksiteAction;
import net.shadowmage.ancientwarfare.automation.tile.worksite.TileWorksiteFarm;
import net.shadowmage.ancientwarfare.core.network.NetworkHandler;
import net.shadowmage.ancientwarfare.core.util.InventoryTools;

import javax.annotation.Nullable;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.Optional;
import java.util.Set;

public class WorkSiteFruitFarm extends TileWorksiteFarm {
	private static final int MAX_HEIGHT_SEARCH = 7;

	private Set<BlockPos> blocksToPick = new LinkedHashSet<>();
	private Set<BlockPos> blocksToPlant = new LinkedHashSet<>();
	private Set<BlockPos> blocksToBoneMeal = new LinkedHashSet<>();

	private final IItemHandler inventoryForDrops;

	public WorkSiteFruitFarm(BlockPos pos, BlockState state) {
		super(AWAutomationBlocks.FRUIT_FARM_TILE.get(), pos, state);
		inventoryForDrops = new CombinedInvWrapper(plantableInventory, mainInventory);
	}

	@Override
	public void onBoundsAdjusted() {
		super.onBoundsAdjusted();

		validateCollection(blocksToPick);
		validateCollection(blocksToPlant);
	}

	@Override
	public boolean onBlockClicked(Player player, @Nullable InteractionHand hand) {
		if (!player.level().isClientSide) {
			NetworkHandler.INSTANCE.openGui(player, NetworkHandler.GUI_WORKSITE_FRUIT_FARM, worldPosition);
		}
		return true;
	}

	@Override
	public WorkType getWorkType() {
		return WorkType.FARMING;
	}

	@Override
	protected boolean isPlantable(ItemStack stack) {
		return FruitFarmRegistry.isPlantable(stack);
	}

	@Override
	protected void scanBlockPosition(BlockPos pos) {
		for (BlockPos currentPos = pos; currentPos.getY() < pos.getY() + MAX_HEIGHT_SEARCH; currentPos = currentPos.above()) {
			BlockState state = level.getBlockState(currentPos);
			IFruit known = FruitFarmRegistry.getPickable(state);
			//fruit the registry does not know, picked by a right-click (Pam's HarvestCraft 2, Mama's Herbs and Harvest...)
			if (known.matches(state) ? known.isRipe(state) : RightClickHarvest.isRipe(state)) {
				blocksToPick.add(currentPos);
			}

			BlockPos curPos = currentPos; // because streams need effectively final vars
			InventoryTools.stream(plantableInventory).filter(s -> FruitFarmRegistry.getPlantable(s).canPlant(level, curPos, state))
					.forEach(s -> blocksToPlant.add(curPos));

			if (canBoneMeal(level, currentPos, state)) {
				blocksToBoneMeal.add(currentPos);
			}
		}
	}

	private boolean canBoneMeal(Level level, BlockPos currentPos, BlockState state) {
		return state.getBlock() instanceof BonemealableBlock && ((BonemealableBlock) state.getBlock()).isValidBonemealTarget(level, currentPos, state);
	}

	private boolean boneMeal() {
		if (blocksToBoneMeal.isEmpty()) {
			return false;
		}

		Iterator<BlockPos> it = blocksToBoneMeal.iterator();
		BlockPos pos = it.next();
		it.remove();

		//guarded calls into the fruit block's own code
		return foreignBlocks.run(level, pos, "fertilizing", () -> level.getBlockState(pos).getBlock() instanceof BonemealableBlock && fertilize(pos));
	}

	private boolean plantFruits() {
		if (blocksToPlant.isEmpty()) {
			return false;
		}

		Iterator<BlockPos> it = blocksToPlant.iterator();
		BlockPos plantPos = it.next();
		it.remove();
		return foreignBlocks.run(level, plantPos, "planting", () -> {
			Optional<IFruit> plantableFruit = InventoryTools.stream(plantableInventory).map(FruitFarmRegistry::getPlantable)
					.filter(p -> p.canPlant(level, plantPos, level.getBlockState(plantPos))).findFirst();
			return plantableFruit.isPresent() && plantableFruit.get().plant(level, plantPos);
		});
	}

	private boolean pickFruits() {
		if (blocksToPick.isEmpty()) {
			return false;
		}

		Iterator<BlockPos> it = blocksToPick.iterator();
		BlockPos pickPos = it.next();
		it.remove();
		//fruit the registry does not know is picked by a right-click; the mod's own code runs inside the guard
		return foreignBlocks.run(level, pickPos, "picking", () -> {
			BlockState state = level.getBlockState(pickPos);
			IFruit pickable = FruitFarmRegistry.getPickable(state);
			if (!pickable.matches(state)) {
				return pickByRightClick(pickPos, state);
			}
			return pickable.pick(level, state, pickPos, getFortune(), inventoryForDrops);
		});
	}

	/* a right-click with an empty hand; the fruit thrown out or handed to the fake player goes into the farm */
	private boolean pickByRightClick(BlockPos pickPos, BlockState state) {
		if (!(level instanceof net.minecraft.server.level.ServerLevel serverLevel) || !RightClickHarvest.isRipe(state)) {
			return false;
		}
		//the output itself needs an empty slot; the seed slots take only plantable items, so they do not count
		//(a full farm used to pick on and drop the fruit on the ground)
		if (!hasEmptySlot(mainInventory)) {
			reportStatus(net.shadowmage.ancientwarfare.automation.tile.worksite.WorksiteStatus.OUTPUT_FULL);
			return false;
		}
		java.util.List<ItemStack> picked = new java.util.ArrayList<>();
		try {
			return RightClickHarvest.pick(serverLevel, pickPos, picked) == RightClickHarvest.Result.PICKED;
		}
		finally {
			//what was picked goes into the farm also when the block's code threw afterwards;
			//what does not fit makes the farm say "output full"
			storePicked(picked);
		}
	}

	/*
	 * a click can hand out more than the last free slot takes (several kinds of fruit, or a
	 * big stack). What does not fit is dropped on the farm block itself and the farm says "output full"; with no free
	 * output slot the next pick does not happen (pickByRightClick), so it stops picking until the output is emptied.
	 */
	private void storePicked(java.util.List<ItemStack> picked) {
		java.util.List<ItemStack> left = InventoryTools.insertItems(inventoryForDrops, picked, false);
		if (!left.isEmpty()) {
			InventoryTools.insertOrDropItems(inventoryForDrops, left, level, worldPosition);
			reportStatus(net.shadowmage.ancientwarfare.automation.tile.worksite.WorksiteStatus.OUTPUT_FULL);
		}
	}

	private static boolean hasEmptySlot(IItemHandler handler) {
		for (int i = 0; i < handler.getSlots(); i++) {
			if (handler.getStackInSlot(i).isEmpty()) {
				return true;
			}
		}
		return false;
	}

	private static final IWorksiteAction PICK_ACTION = WorksiteImplementation::getEnergyPerActivation;
	private static final IWorksiteAction PLANT_ACTION = WorksiteImplementation::getEnergyPerActivation;
	private static final IWorksiteAction BONEMEAL_ACTION = WorksiteImplementation::getEnergyPerActivation;

	@Override
	protected Optional<IWorksiteAction> getNextAction() {
		if (!blocksToPick.isEmpty()) {
			return Optional.of(PICK_ACTION);
		} else if (!blocksToPlant.isEmpty()) {
			return Optional.of(PLANT_ACTION);
		} else if (!blocksToBoneMeal.isEmpty()) {
			return Optional.of(BONEMEAL_ACTION);
		}

		return Optional.empty();
	}

	@Override
	protected boolean processAction(IWorksiteAction action) {
		if (action == PICK_ACTION) {
			return pickFruits();
		} else if (action == PLANT_ACTION) {
			return plantFruits();
		} else if (action == BONEMEAL_ACTION) {
			return boneMeal();
		}
		return false;
	}
}
