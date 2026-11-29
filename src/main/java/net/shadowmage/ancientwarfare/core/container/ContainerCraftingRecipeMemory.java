package net.shadowmage.ancientwarfare.core.container;

import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.items.SlotItemHandler;
import net.shadowmage.ancientwarfare.core.crafting.AWCraftingManager;
import net.shadowmage.ancientwarfare.core.crafting.ICraftingRecipe;
import net.shadowmage.ancientwarfare.core.crafting.RecipeResourceLocation;
import net.shadowmage.ancientwarfare.core.crafting.wrappers.NoRecipeWrapper;
import net.shadowmage.ancientwarfare.core.inventory.SlotResearchCrafting;
import net.shadowmage.ancientwarfare.core.item.ItemResearchBook;
import net.shadowmage.ancientwarfare.core.network.NetworkHandler;
import net.shadowmage.ancientwarfare.core.network.PacketGui;
import net.shadowmage.ancientwarfare.core.tile.CraftingRecipeMemory;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/*
 * Port notes: Slot.onTake returns nothing in 1.21.1, so OnTakeResult.getStack() is no longer handed back to vanilla.
 * The client side recipe update cooldown runs on game time (1.12: world time).
 */
public class ContainerCraftingRecipeMemory {
	private static final String RECIPE_TAG = "recipe";
	private static final String FORCE_SET_TAG = "forceSet";
	private final SlotResearchCrafting craftingSlot;
	private CraftingRecipeMemory craftingRecipeMemory;
	private boolean updatePending = false;
	private int selectedRecipeIndex = -1;

	/*
	 * Where the crafting block's slots are on its screens (the engineering station, auto crafting, the warehouse crafting
	 * station): the 1.0 block moved by (+8, +22) under a header, the result in a
	 * 22 x 22 well at (150, 48). Slot positions only: the order (result, book, grid) and the logic are unchanged.
	 */
	public static final int BOOK_X = 16;
	public static final int BOOK_Y = 48;
	public static final int GRID_X = 70;
	public static final int GRID_Y = 30;
	public static final int RESULT_X = 153;
	public static final int RESULT_Y = 51;

	/* which of the fitting recipes is shown, -1 for none */
	public int getSelectedRecipeIndex() {
		return selectedRecipeIndex;
	}
	private boolean recipeUpdateCooldown = false;
	private long cooldownTime = 0;
	private boolean isOpening = false;

	public List<Slot> getSlots() {
		return slots;
	}

	public List<Slot> getCraftingMatrixSlots() {
		return slots.subList(2, slots.size());
	}

	public List<ItemStack> getCraftingStacks() {
		List<ItemStack> ret = NonNullList.create();
		getCraftingMatrixSlots().forEach(slot -> ret.add(slot.getItem()));
		return ret;
	}

	public CraftingContainer getCraftMatrix() {
		return craftingRecipeMemory.craftMatrix;
	}

	private List<Slot> slots = new ArrayList<>();
	private List<ICraftingRecipe> recipes = new ArrayList<>();
	private final Level world;

	public ContainerCraftingRecipeMemory(CraftingRecipeMemory craftingRecipeMemory, Player player) {
		this.craftingRecipeMemory = craftingRecipeMemory;
		this.world = player.level();
		CraftingContainer inventory = craftingRecipeMemory.craftMatrix;

		craftingSlot = new SlotResearchCrafting(player, craftingRecipeMemory, inventory, craftingRecipeMemory.outputSlot, 0, RESULT_X, RESULT_Y) {
			@Override
			public boolean mayPickup(Player player) {
				return canTakeStackFromOutput(player);
			}

			@Override
			public void onTake(Player player, ItemStack stack) {
				OnTakeResult result = handleOnTake(player, stack);
				if (result.getResult() != InteractionResult.SUCCESS) {
					super.onTake(player, stack);
				}
				updateRecipes();
				updateSelectedRecipe();
			}
		};
		slots.add(craftingSlot);

		Slot slot = new SlotItemHandler(craftingRecipeMemory.bookSlot, 0, BOOK_X, BOOK_Y) {
			@Override
			public boolean mayPlace(ItemStack par1ItemStack) {
				return ItemResearchBook.getResearcherName(par1ItemStack) != null;
			}

			@Override
			public void setChanged() {
				super.setChanged();
				updateRecipes();
				updateSelectedRecipe();
			}
		};
		slots.add(slot);

		for (int y1 = 0; y1 < 3; y1++) {
			int y2 = y1 * 18 + GRID_Y;
			for (int x1 = 0; x1 < 3; x1++) {
				int x2 = x1 * 18 + GRID_X;
				int slotNum = y1 * 3 + x1;
				slot = new Slot(inventory, slotNum, x2, y2) {
					@Override
					public void setChanged() {
						super.setChanged();
						if (!isOpening) {
							updateRecipes();
							updateSelectedRecipe();
						}
					}
				};
				slots.add(slot);
			}
		}
	}

	protected boolean canTakeStackFromOutput(Player player) {
		return false;
	}

	protected OnTakeResult handleOnTake(Player player, ItemStack stack) {
		return new OnTakeResult(InteractionResult.PASS, stack);
	}

	private void updateRecipes() {
		recipes = AWCraftingManager.findMatchingRecipes(craftingRecipeMemory.craftMatrix, world, craftingRecipeMemory.getCrafterName());
		recipes.sort(Comparator.comparing(r -> r.getRegistryName().toString()));
		updateSelectedIndex();
	}

	private void updateSelectedIndex() {
		if (recipes.stream().anyMatch(r -> r.getRegistryName().equals(craftingRecipeMemory.getRecipe().getRegistryName()))) {
			setSelectedRecipeIndex(recipes.indexOf(recipes.stream().filter(r -> r.getRegistryName().equals(craftingRecipeMemory.getRecipe().getRegistryName())).findFirst().orElseGet(null)));
		} else {
			setSelectedRecipeIndex(recipes.isEmpty() ? -1 : 0);
		}
	}

	public void nextRecipe() {
		if (recipes.size() > 1) {
			setSelectedRecipeIndex(selectedRecipeIndex + 1 < recipes.size() ? selectedRecipeIndex + 1 : 0);
			updateSelectedRecipe();
			updateServer();
		}
	}

	public void previousRecipe() {
		if (recipes.size() > 1) {
			setSelectedRecipeIndex(selectedRecipeIndex - 1 >= 0 ? selectedRecipeIndex - 1 : recipes.size() - 1);
			updateSelectedRecipe();
			updateServer();
		}
	}

	private void setSelectedRecipeIndex(int newIndex) {
		if (selectedRecipeIndex != newIndex) {
			updatePending = true;
		}
		selectedRecipeIndex = newIndex;
	}

	private boolean isUpdatePending() {
		return updatePending;
	}

	private void updateSelectedRecipe() {
		if (isInRecipeUpdateCooldown()) {
			return;
		}

		if (selectedRecipeIndex == -1) {
			craftingRecipeMemory.setRecipe(NoRecipeWrapper.INSTANCE);
		} else {
			craftingRecipeMemory.setRecipe(recipes.get(selectedRecipeIndex));
		}
	}

	private void updateServer() {
		if (isUpdatePending()) {
			updatePending = false;
			CompoundTag data = new CompoundTag();
			data.putString(RECIPE_TAG, craftingRecipeMemory.getRecipe().getRegistryName().toString());
			NetworkHandler.sendToServer(new PacketGui(data));
		}
	}

	public List<ICraftingRecipe> getRecipes() {
		return recipes;
	}

	public void setRecipe(ICraftingRecipe recipe, boolean forceSet) {
		if (forceSet || (!isInRecipeUpdateCooldown() && recipes.stream().anyMatch(r -> r.getRegistryName().equals(recipe.getRegistryName())))) {
			craftingRecipeMemory.setRecipe(recipe);
			updateSelectedIndex();
		}
	}

	private boolean isInRecipeUpdateCooldown() {
		if (!world.isClientSide) {
			return false;
		}

		if (recipeUpdateCooldown && world.getGameTime() > cooldownTime) {
			recipeUpdateCooldown = false;
		}

		return recipeUpdateCooldown;
	}

	public void handleRecipeUpdate(CompoundTag tag) {
		if (tag.contains(RECIPE_TAG)) {
			setRecipe(AWCraftingManager.getRecipe(world, RecipeResourceLocation.deserialize(tag.getString(RECIPE_TAG))), tag.getBoolean(FORCE_SET_TAG));
			updateSelectedIndex();
			if (world.isClientSide && tag.contains(FORCE_SET_TAG)) {
				recipeUpdateCooldown = true;
				cooldownTime = world.getGameTime() + 20;
			} else {
				updateClients(tag.getString(RECIPE_TAG));
			}
		}
	}

	private void updateClients(String recipeRegistryName) {
		updateClients(recipeRegistryName, false);
	}

	private void updateClients(String recipeRegistryName, boolean cooldown) {
		if (!world.isClientSide && isUpdatePending()) {
			CompoundTag data = new CompoundTag();
			data.putString(RECIPE_TAG, recipeRegistryName);
			if (cooldown) {
				data.putBoolean(FORCE_SET_TAG, true);
			}
			NetworkHandler.sendToAllPlayers(new PacketGui(data));
		}
	}

	public void updateClients() {
		updateClients(craftingRecipeMemory.getRecipe().getRegistryName().toString(), true);
	}

	public void setUpdatePending() {
		updatePending = true;
	}

	public void setOpening(boolean opening) {
		isOpening = opening;
	}

	public class OnTakeResult {
		private final InteractionResult result;
		private final ItemStack stack;

		public OnTakeResult(InteractionResult result, ItemStack stack) {
			this.result = result;
			this.stack = stack;
		}

		public InteractionResult getResult() {
			return result;
		}

		public ItemStack getStack() {
			return stack;
		}
	}

	@Nullable
	public String getCrafterName() {
		return craftingRecipeMemory.getCrafterName();
	}
}
