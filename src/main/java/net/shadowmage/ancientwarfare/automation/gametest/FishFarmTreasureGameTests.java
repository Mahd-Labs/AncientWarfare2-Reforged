package net.shadowmage.ancientwarfare.automation.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;
import net.minecraft.world.level.storage.loot.LootTable;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.automation.tile.worksite.WorkSiteFishFarm;

/*
 * The fish farm picks junk, treasure or fish with the 1.12 weights (junk 10 - 2 luck, treasure 5 + 2 luck,
 * fish 85 - luck) and rolls that vanilla sub-table, so it gives fishing treasure again.
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class FishFarmTreasureGameTests {
	private static final int PICKS = 40000;
	private static final int CATCHES = 2000;

	private static double[] shares(RandomSource random, int luck) {
		int junk = 0, treasure = 0, fish = 0;
		for (int i = 0; i < PICKS; i++) {
			ResourceKey<LootTable> table = WorkSiteFishFarm.pickFishingTable(random, luck);
			if (table == BuiltInLootTables.FISHING_JUNK) {
				junk++;
			} else if (table == BuiltInLootTables.FISHING_TREASURE) {
				treasure++;
			} else if (table == BuiltInLootTables.FISHING_FISH) {
				fish++;
			}
		}
		return new double[] {junk / (double) PICKS, treasure / (double) PICKS, fish / (double) PICKS};
	}

	private static boolean near(double got, double want) {
		return Math.abs(got - want) <= 0.015;
	}

	@GameTest(template = "automation_empty")
	public static void fishFarmSharesFollowTheOldWeights(GameTestHelper helper) {
		RandomSource random = RandomSource.create(225L);
		double[] l0 = shares(random, 0);
		if (!near(l0[0], 10 / 100.0) || !near(l0[1], 5 / 100.0) || !near(l0[2], 85 / 100.0)) {
			helper.fail("luck 0 shares junk/treasure/fish " + java.util.Arrays.toString(l0) + ", want 0.10/0.05/0.85");
		}
		double[] l2 = shares(random, 2);
		if (!near(l2[0], 6 / 98.0) || !near(l2[1], 9 / 98.0) || !near(l2[2], 83 / 98.0)) {
			helper.fail("luck 2 shares junk/treasure/fish " + java.util.Arrays.toString(l2) + ", want 0.061/0.092/0.847");
		}
		helper.succeed();
	}

	@GameTest(template = "automation_empty")
	public static void fishFarmCatchesTreasure(GameTestHelper helper) {
		RandomSource random = RandomSource.create(226L);
		BlockPos pos = helper.absolutePos(new BlockPos(1, 2, 1));
		int treasure = 0, items = 0;
		for (int i = 0; i < CATCHES; i++) {
			ResourceKey<LootTable> table = WorkSiteFishFarm.pickFishingTable(random, 0);
			for (ItemStack stack : WorkSiteFishFarm.rollFishingTable(helper.getLevel(), pos, table, 0)) {
				items++;
				//items only the treasure table gives (junk also has fishing rods)
				if (stack.is(Items.NAME_TAG) || stack.is(Items.SADDLE) || stack.is(Items.BOW) || stack.is(Items.ENCHANTED_BOOK) || stack.is(Items.NAUTILUS_SHELL)) {
					treasure++;
				}
			}
		}
		if (items < CATCHES) {
			helper.fail("only " + items + " items from " + CATCHES + " catches");
		}
		if (treasure == 0) {
			helper.fail("no treasure in " + CATCHES + " catches");
		}
		helper.succeed();
	}
}
