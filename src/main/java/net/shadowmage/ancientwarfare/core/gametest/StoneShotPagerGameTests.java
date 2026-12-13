package net.shadowmage.ancientwarfare.core.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.core.crafting.AWCraftingManager;
import net.shadowmage.ancientwarfare.core.crafting.ICraftingRecipe;
import net.shadowmage.ancientwarfare.core.init.AWCoreBlocks;
import net.shadowmage.ancientwarfare.core.tile.TileEngineeringStation;

import java.util.Comparator;
import java.util.List;

/*
 * The heavier stone shots in the Engineering Bench. Clay casings stacked in one square match the 10 kg recipe (one plain
 * casing) and every counted recipe the stack is big enough for. The bench lists the matches sorted by recipe id
 * (ContainerCraftingRecipeMemory.updateRecipes), so the 10 kg shot is page 1 and the ▶ pager reaches the others:
 * 2 casings: 15 kg on page 2 of 2. 4 casings: 30 kg on page 3 of 3. 6 casings: 45 kg on page 4 of 4.
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class StoneShotPagerGameTests {
	private static final String TEMPLATE = "core_empty";

	private static void check(GameTestHelper helper, boolean condition, String message) {
		if (!condition) {
			helper.fail(message);
		}
	}

	private static Item item(String id) {
		return BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath(AncientWarfare.MOD_ID, id));
	}

	/* casings stacked in one square of a bench: the shot on the given 1-based page of pages, 10 per craft */
	private static void reach(GameTestHelper helper, int casings, String shot, int page, int pages) {
		BlockPos pos = new BlockPos(1, 1, 1);
		helper.setBlock(pos, AWCoreBlocks.ENGINEERING_STATION.get());
		TileEngineeringStation tile = helper.getBlockEntity(pos);
		CraftingContainer matrix = tile.craftingRecipeMemory.craftMatrix;
		matrix.setItem(4, new ItemStack(item("clay_casing"), casings));
		List<ICraftingRecipe> recipes = AWCraftingManager.findMatchingRecipes(matrix, helper.getLevel(), null);
		recipes.sort(Comparator.comparing(r -> r.getRegistryName().toString())); //the bench's own order
		List<String> ids = recipes.stream().map(r -> r.getRegistryName().toString()).toList();
		check(helper, recipes.size() == pages, casings + " casings: " + pages + " pages, got " + ids);
		check(helper, ids.get(0).endsWith("ammo_stone_shot_10"), "page 1 is the 10 kg shot: " + ids);
		ICraftingRecipe target = recipes.get(page - 1);
		check(helper, target.getRegistryName().toString().endsWith(shot), "page " + page + " is " + shot + ": " + ids);
		tile.craftingRecipeMemory.setRecipe(target);
		ItemStack out = tile.craftingRecipeMemory.outputSlot.getItem(0);
		check(helper, out.is(item(shot)) && out.getCount() == 10, "the bench shows 10 x " + shot + ", got " + out);
		helper.succeed();
	}

	@GameTest(template = TEMPLATE)
	public static void stoneShot15OnPageTwo(GameTestHelper helper) {
		reach(helper, 2, "ammo_stone_shot_15", 2, 2);
	}

	@GameTest(template = TEMPLATE)
	public static void stoneShot30OnPageThree(GameTestHelper helper) {
		reach(helper, 4, "ammo_stone_shot_30", 3, 3);
	}

	@GameTest(template = TEMPLATE)
	public static void stoneShot45OnPageFour(GameTestHelper helper) {
		reach(helper, 6, "ammo_stone_shot_45", 4, 4);
	}
}
