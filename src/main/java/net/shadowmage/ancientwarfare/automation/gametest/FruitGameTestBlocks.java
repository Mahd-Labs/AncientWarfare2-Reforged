package net.shadowmage.ancientwarfare.automation.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.BonemealableBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.shadowmage.ancientwarfare.AncientWarfare;

/*
 * Stand-ins for other mods' right-click fruit in the GameTests (AutomationGameTests fruitFarmPicksRightClickFruit).
 * Registered only outside production (AncientWarfareAutomation.init checks FMLEnvironment.production): the released
 * jar has no such blocks. No item, model or loot table.
 */
public final class FruitGameTestBlocks {
	private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(AncientWarfare.MOD_ID);

	/* like Mama's Herbs and Harvest fruit leaves: age 0-2, useWithoutItem throws the fruit out and goes back to age 1 */
	public static final DeferredBlock<Block> LEAF_FRUIT = BLOCKS.register("gametest_leaf_fruit", () -> new LeafFruit(BlockBehaviour.Properties.ofFullCopy(Blocks.OAK_PLANKS)));
	/* like Pam's HarvestCraft 2 fruit, but harder: age 0-7, only a RightClickBlock event handler picks it, and it hands
	 * the fruit straight to the player's inventory */
	public static final DeferredBlock<Block> EVENT_FRUIT = BLOCKS.register("gametest_event_fruit", () -> new EventFruit(BlockBehaviour.Properties.ofFullCopy(Blocks.OAK_PLANKS)));

	private FruitGameTestBlocks() {}

	public static void register(IEventBus modBus) {
		BLOCKS.register(modBus);
		NeoForge.EVENT_BUS.addListener(FruitGameTestBlocks::onRightClick);
	}

	private static void onRightClick(PlayerInteractEvent.RightClickBlock event) {
		BlockState state = event.getLevel().getBlockState(event.getPos());
		if (!state.is(EVENT_FRUIT.get()) || !event.getEntity().getMainHandItem().isEmpty()) {
			return;
		}
		if (state.getValue(EventFruit.AGE) == 7 && !event.getLevel().isClientSide()) {
			event.getEntity().getInventory().add(new ItemStack(Items.SWEET_BERRIES, 3));
			event.getLevel().setBlock(event.getPos(), state.setValue(EventFruit.AGE, 0), Block.UPDATE_ALL);
		}
		event.setCanceled(true);
		event.setCancellationResult(InteractionResult.SUCCESS);
	}

	private static class LeafFruit extends Block implements BonemealableBlock {
		static final IntegerProperty AGE = BlockStateProperties.AGE_2;

		LeafFruit(Properties properties) {
			super(properties);
			registerDefaultState(defaultBlockState().setValue(AGE, 0));
		}

		@Override
		protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
			builder.add(AGE);
		}

		@Override
		protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
			if (state.getValue(AGE) < 2) {
				return InteractionResult.PASS;
			}
			popResource(level, pos, new ItemStack(Items.APPLE, 2));
			level.setBlock(pos, state.setValue(AGE, 1), Block.UPDATE_ALL);
			return InteractionResult.sidedSuccess(level.isClientSide);
		}

		@Override
		public boolean isValidBonemealTarget(LevelReader level, BlockPos pos, BlockState state) {
			return state.getValue(AGE) < 2;
		}

		@Override
		public boolean isBonemealSuccess(Level level, RandomSource random, BlockPos pos, BlockState state) {
			return true;
		}

		@Override
		public void performBonemeal(ServerLevel level, RandomSource random, BlockPos pos, BlockState state) {
			level.setBlock(pos, state.setValue(AGE, Math.min(2, state.getValue(AGE) + 1)), Block.UPDATE_ALL);
		}
	}

	private static class EventFruit extends Block implements BonemealableBlock {
		static final IntegerProperty AGE = BlockStateProperties.AGE_7;

		EventFruit(Properties properties) {
			super(properties);
			registerDefaultState(defaultBlockState().setValue(AGE, 0));
		}

		@Override
		protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
			builder.add(AGE);
		}

		@Override
		public boolean isValidBonemealTarget(LevelReader level, BlockPos pos, BlockState state) {
			return state.getValue(AGE) < 7;
		}

		@Override
		public boolean isBonemealSuccess(Level level, RandomSource random, BlockPos pos, BlockState state) {
			return true;
		}

		@Override
		public void performBonemeal(ServerLevel level, RandomSource random, BlockPos pos, BlockState state) {
			level.setBlock(pos, state.setValue(AGE, Math.min(7, state.getValue(AGE) + 3)), Block.UPDATE_ALL);
		}
	}
}
