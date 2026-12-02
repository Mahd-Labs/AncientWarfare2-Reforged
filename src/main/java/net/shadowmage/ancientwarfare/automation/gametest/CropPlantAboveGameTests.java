package net.shadowmage.ancientwarfare.automation.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.PitcherCropBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.automation.init.AWAutomationBlocks;
import net.shadowmage.ancientwarfare.automation.tile.worksite.cropfarm.WorkSiteCropFarm;
import net.shadowmage.ancientwarfare.core.util.InventoryTools;

import java.util.List;

/*
 * A crop farm harvesting a ripe crop takes the rest of the same plant standing on it (a rice panicle on its rice) into
 * the farm, instead of letting it break off as an item on the ground. Without other mods in the test run, the plant on
 * top is a ripe wheat standing on the ripe wheat: like the panicle, it stays only while nothing around it changes.
 * A vanilla two-block crop (pitcher crop) is harvested as before, with nothing left on the ground.
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class CropPlantAboveGameTests {
	private static final String TEMPLATE = "automation_empty";
	private static final BlockPos CROP = new BlockPos(4, 2, 4);

	private static void check(GameTestHelper helper, boolean condition, String message) {
		if (!condition) {
			helper.fail(message);
		}
	}

	private static int count(WorkSiteCropFarm farm, Item item) {
		return InventoryTools.getCountOf(farm.mainInventory, s -> s.getItem() == item)
				+ InventoryTools.getCountOf(farm.plantableInventory, s -> s.getItem() == item);
	}

	private static List<ItemEntity> itemsOnGround(GameTestHelper helper) {
		return helper.getLevel().getEntitiesOfClass(ItemEntity.class, helper.getBounds().inflate(4));
	}

	/* places without any block update, so the block on top stays as it is until the farm acts */
	private static void placeQuietly(GameTestHelper helper, BlockPos relative, BlockState state) {
		helper.getLevel().setBlock(helper.absolutePos(relative), state, Block.UPDATE_CLIENTS);
	}

	private static WorkSiteCropFarm farmOverCrop(GameTestHelper helper) {
		BlockPos pos = new BlockPos(1, 2, 1);
		helper.setBlock(pos, AWAutomationBlocks.CROP_FARM.get());
		WorkSiteCropFarm farm = helper.getBlockEntity(pos);
		farm.setBounds(helper.absolutePos(CROP), helper.absolutePos(CROP));
		helper.onEachTick(() -> farm.addEnergyFromPlayer(null));
		return farm;
	}

	private static String groundList(GameTestHelper helper) {
		StringBuilder sb = new StringBuilder();
		for (ItemEntity e : itemsOnGround(helper)) {
			sb.append(e.getItem()).append(" at ").append(e.blockPosition()).append("; ");
		}
		return sb.toString();
	}

	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 600)
	public static void cropFarmTakesPlantStandingOnHarvestedCrop(GameTestHelper helper) {
		helper.setBlock(4, 6, 4, Blocks.GLOWSTONE);
		helper.setBlock(CROP.below(), Blocks.FARMLAND);
		BlockState ripe = Blocks.WHEAT.defaultBlockState().setValue(CropBlock.AGE, 7);
		placeQuietly(helper, CROP, ripe);
		placeQuietly(helper, CROP.above(), ripe);
		WorkSiteCropFarm farm = farmOverCrop(helper);
		helper.succeedWhen(() -> {
			check(helper, helper.getBlockState(CROP.above()).isAir(), "the plant on top was harvested, got " + helper.getBlockState(CROP.above()));
			int wheat = count(farm, Items.WHEAT);
			check(helper, wheat == 2, "both wheat (bottom and top) are in the farm, got " + wheat + "; on the ground: " + groundList(helper));
			check(helper, itemsOnGround(helper).isEmpty(), "nothing lies on the ground: " + groundList(helper));
			check(helper, helper.getBlockState(CROP).is(Blocks.WHEAT) && helper.getBlockState(CROP).getValue(CropBlock.AGE) == 0,
					"the bottom is replanted, got " + helper.getBlockState(CROP));
		});
	}

	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 600)
	public static void cropFarmHarvestsPitcherCropWithNothingOnGround(GameTestHelper helper) {
		helper.setBlock(4, 6, 4, Blocks.GLOWSTONE);
		helper.setBlock(CROP.below(), Blocks.FARMLAND);
		BlockState lower = Blocks.PITCHER_CROP.defaultBlockState().setValue(PitcherCropBlock.AGE, 4).setValue(PitcherCropBlock.HALF, DoubleBlockHalf.LOWER);
		placeQuietly(helper, CROP, lower);
		placeQuietly(helper, CROP.above(), lower.setValue(PitcherCropBlock.HALF, DoubleBlockHalf.UPPER));
		WorkSiteCropFarm farm = farmOverCrop(helper);
		helper.succeedWhen(() -> {
			check(helper, !helper.getBlockState(CROP).is(Blocks.PITCHER_CROP), "the pitcher crop was harvested, got " + helper.getBlockState(CROP));
			check(helper, !helper.getBlockState(CROP.above()).is(Blocks.PITCHER_CROP), "its upper half is gone, got " + helper.getBlockState(CROP.above()));
			int plant = count(farm, Items.PITCHER_PLANT);
			boolean planted = helper.getBlockState(CROP).is(Blocks.PITCHER_PLANT);
			check(helper, plant == 1 || planted, "the pitcher plant is in the farm or planted, got " + plant + " and " + helper.getBlockState(CROP));
			check(helper, itemsOnGround(helper).isEmpty(), "nothing lies on the ground: " + groundList(helper));
		});
	}

	/* a full farm refuses the harvest: both blocks stay exactly as they were, nothing is dropped */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 400)
	public static void cropFarmFullInventoryLeavesPlantAboveAlone(GameTestHelper helper) {
		helper.setBlock(4, 6, 4, Blocks.GLOWSTONE);
		helper.setBlock(CROP.below(), Blocks.FARMLAND);
		BlockState ripe = Blocks.WHEAT.defaultBlockState().setValue(CropBlock.AGE, 7);
		placeQuietly(helper, CROP, ripe);
		placeQuietly(helper, CROP.above(), ripe);
		WorkSiteCropFarm farm = farmOverCrop(helper);
		for (int i = 0; i < farm.mainInventory.getSlots(); i++) {
			farm.mainInventory.setStackInSlot(i, new net.minecraft.world.item.ItemStack(Items.COBBLESTONE, 64));
		}
		for (int i = 0; i < farm.plantableInventory.getSlots(); i++) {
			farm.plantableInventory.setStackInSlot(i, new net.minecraft.world.item.ItemStack(Items.COBBLESTONE, 64));
		}
		helper.runAfterDelay(200, () -> {
			check(helper, helper.getBlockState(CROP).equals(ripe), "the bottom stays ripe, got " + helper.getBlockState(CROP));
			check(helper, helper.getBlockState(CROP.above()).equals(ripe), "the plant on top stays, got " + helper.getBlockState(CROP.above()));
			check(helper, itemsOnGround(helper).isEmpty(), "nothing lies on the ground: " + groundList(helper));
			check(helper, count(farm, Items.WHEAT) == 0, "nothing went into the full farm");
			helper.succeed();
		});
	}
}
