package net.shadowmage.ancientwarfare.automation.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.IItemHandler;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.automation.init.AWAutomationBlocks;
import net.shadowmage.ancientwarfare.automation.tile.worksite.treefarm.WorkSiteTreeFarm;
import net.shadowmage.ancientwarfare.core.config.AWCoreStatics;
import net.shadowmage.ancientwarfare.core.util.InventoryTools;

import java.util.ArrayList;
import java.util.List;

/*
 * Tree farm with shears (issue 10): each sheared leaf gives the leaf block's own item into the farm, for the energy
 * of a leaf chop, and no sapling. Without shears the leaves are chopped as before and give saplings or sticks.
 * Leaves are placed persistent so they do not decay during the test.
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class TreeFarmShearsGameTests {

	private static final String TEMPLATE = "automation_empty";
	private static final BlockState LEAF = Blocks.OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);

	private static void check(GameTestHelper helper, boolean condition, String message) {
		if (!condition) {
			helper.fail(message);
		}
	}

	private static int count(IItemHandler handler, Item item) {
		return InventoryTools.getCountOf(handler, s -> s.getItem() == item);
	}

	private static int countAll(WorkSiteTreeFarm farm, Item item) {
		return count(farm.mainInventory, item) + count(farm.plantableInventory, item) + count(farm.miscInventory, item);
	}

	/* oak trunk at (8, 2..5, 8) on dirt, a leaf canopy of the given radius over y 4..6; returns the leaf positions */
	private static List<BlockPos> oak(GameTestHelper helper, int radius) {
		for (int x = 7; x <= 9; x++) {
			for (int z = 7; z <= 9; z++) {
				helper.setBlock(new BlockPos(x, 1, z), Blocks.DIRT);
			}
		}
		for (int y = 2; y <= 5; y++) {
			helper.setBlock(new BlockPos(8, y, 8), Blocks.OAK_LOG);
		}
		List<BlockPos> leaves = new ArrayList<>();
		for (int x = 8 - radius; x <= 8 + radius; x++) {
			for (int z = 8 - radius; z <= 8 + radius; z++) {
				for (int y = 4; y <= 6; y++) {
					BlockPos p = new BlockPos(x, y, z);
					if (x == 8 && z == 8 && y <= 5) {
						continue;
					}
					helper.setBlock(p, LEAF);
					leaves.add(p);
				}
			}
		}
		return leaves;
	}

	private static WorkSiteTreeFarm farm(GameTestHelper helper, boolean shears) {
		BlockPos pos = new BlockPos(1, 2, 1);
		helper.setBlock(pos, AWAutomationBlocks.TREE_FARM.get());
		WorkSiteTreeFarm farm = helper.getBlockEntity(pos);
		farm.setBounds(helper.absolutePos(new BlockPos(7, 2, 7)), helper.absolutePos(new BlockPos(9, 2, 9)));
		if (shears) {
			farm.miscInventory.setStackInSlot(0, new ItemStack(Items.SHEARS));
		}
		return farm;
	}

	private static boolean allGone(GameTestHelper helper, List<BlockPos> leaves) {
		for (BlockPos p : leaves) {
			if (helper.getBlockState(p).is(Blocks.OAK_LEAVES)) {
				return false;
			}
		}
		return true;
	}

	@GameTest(template = TEMPLATE, timeoutTicks = 1600)
	public static void treeFarmShearsGiveLeafItems(GameTestHelper helper) {
		List<BlockPos> leaves = oak(helper, 2);
		WorkSiteTreeFarm farm = farm(helper, true);
		helper.onEachTick(() -> farm.addEnergyFromPlayer(null));
		helper.succeedWhen(() -> {
			check(helper, allGone(helper, leaves), "leaves left");
			check(helper, !helper.getBlockState(new BlockPos(8, 5, 8)).is(Blocks.OAK_LOG), "trunk left");
			int got = countAll(farm, Items.OAK_LEAVES);
			check(helper, got == leaves.size(), "oak_leaves in the farm: " + got + " of " + leaves.size() + " sheared");
			check(helper, countAll(farm, Items.OAK_SAPLING) == 0, "no sapling from sheared leaves: " + countAll(farm, Items.OAK_SAPLING));
			check(helper, countAll(farm, Items.STICK) == 0 && countAll(farm, Items.APPLE) == 0, "no stick or apple from sheared leaves");
			check(helper, countAll(farm, Items.OAK_LOG) == 4, "the trunk is chopped as before: " + countAll(farm, Items.OAK_LOG) + " logs");
			check(helper, countAll(farm, Items.SHEARS) == 1, "the shears stay in the farm");
		});
	}

	/* energy for three leaf chops and a bit: three leaves are sheared, then the farm waits */
	@GameTest(template = TEMPLATE, timeoutTicks = 600)
	public static void treeFarmShearsAtLeafChopEnergy(GameTestHelper helper) {
		List<BlockPos> leaves = oak(helper, 1);
		WorkSiteTreeFarm farm = farm(helper, true);
		double leafChop = AWCoreStatics.energyPerWorkUnit / 10D;
		farm.addTorque(null, leafChop * 3 + leafChop / 2);
		double start = farm.getTorqueStored(null);
		helper.succeedWhen(() -> {
			int got = countAll(farm, Items.OAK_LEAVES);
			int gone = 0;
			for (BlockPos p : leaves) {
				if (!helper.getBlockState(p).is(Blocks.OAK_LEAVES)) {
					gone++;
				}
			}
			check(helper, start > leafChop * 3, "the farm took the energy: " + start);
			check(helper, gone == 3 && got == 3, "three leaves sheared for " + start + " energy (leaf chop " + leafChop + "): " + gone + " gone, " + got + " oak_leaves");
			check(helper, Math.abs(farm.getTorqueStored(null) - leafChop / 2) < 0.01, "energy left " + farm.getTorqueStored(null) + ", want " + leafChop / 2);
		});
	}

	@GameTest(template = TEMPLATE, timeoutTicks = 2400)
	public static void treeFarmWithoutShearsStillGivesSaplings(GameTestHelper helper) {
		//145 leaves: at about 7 % per leaf for a sapling or sticks, none at all is about 1 in 30000
		List<BlockPos> leaves = oak(helper, 3);
		WorkSiteTreeFarm farm = farm(helper, false);
		helper.onEachTick(() -> farm.addEnergyFromPlayer(null));
		helper.succeedWhen(() -> {
			check(helper, allGone(helper, leaves), "leaves left");
			check(helper, !helper.getBlockState(new BlockPos(8, 5, 8)).is(Blocks.OAK_LOG), "trunk left");
			int planted = 0;
			for (int x = 7; x <= 9; x++) {
				for (int z = 7; z <= 9; z++) {
					if (helper.getBlockState(new BlockPos(x, 2, z)).is(Blocks.OAK_SAPLING)) {
						planted++;
					}
				}
			}
			int saplingsOrSticks = countAll(farm, Items.OAK_SAPLING) + planted + countAll(farm, Items.STICK);
			check(helper, saplingsOrSticks > 0, "chopped leaves gave saplings or sticks");
			check(helper, countAll(farm, Items.OAK_LEAVES) == 0, "no leaf items without shears: " + countAll(farm, Items.OAK_LEAVES));
		});
	}
}
