package net.shadowmage.ancientwarfare.automation.gui;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.NonNullList;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.neoforged.neoforge.items.wrapper.CombinedInvWrapper;
import net.shadowmage.ancientwarfare.automation.container.ContainerWorksiteAutoCrafting;
import net.shadowmage.ancientwarfare.automation.tile.worksite.TileAutoCrafting;
import net.shadowmage.ancientwarfare.core.container.ContainerBase;
import net.shadowmage.ancientwarfare.core.crafting.AWCraftingManager;
import net.shadowmage.ancientwarfare.core.gui.GuiContainerBase;
import net.shadowmage.ancientwarfare.core.gui.crafting.CraftingBlock;
import net.shadowmage.ancientwarfare.core.gui.kit.Kit;
import net.shadowmage.ancientwarfare.core.gui.kit.Painter;
import net.shadowmage.ancientwarfare.core.gui.kit.StatusStrip;
import net.shadowmage.ancientwarfare.core.gui.kit.StripText;
import net.shadowmage.ancientwarfare.core.gui.kit.Tile;
import net.shadowmage.ancientwarfare.core.gui.theme.Theme;
import net.shadowmage.ancientwarfare.core.util.InventoryTools;

import javax.annotation.Nullable;

/*
 * Auto crafting, relaid in the dark set: 256 x 240, no tabs. Header and the shared
 * crafting block on the left, "Output" as a 3 x 3 on the right with "Craft one" under it, "Resources" in 2 rows, the
 * player's inventory and the strip. "Craft one" is greyed when the resources can't make the recipe (the same check as
 * the tile's tryCraftItem, on the client's copy of the slots).
 */
public class GuiWorksiteAutoCrafting extends GuiContainerBase<ContainerWorksiteAutoCrafting> {
	private Tile[] arrows;
	private boolean canCraft;
	private int checkedAt = -100;

	public GuiWorksiteAutoCrafting(ContainerBase container) {
		super(container, 256, 240);
	}

	@Override
	protected Theme.Set themeSet() {
		return Theme.relaid();
	}

	@Override
	public Component getTitle() {
		return getContainer().tileEntity.getBlockState().getBlock().getName();
	}

	@Override
	public void initElements() {
		addGuiElement(new Painter(this::paint));
		statusStrip = new StatusStrip(1, 220, 254).idle(() -> StripText.of(Component.translatable("guistrings.automation.cf.idle_help"), null));
		arrows = CraftingBlock.arrows(getContainer().containerCrafting);
		addVanillaWidget(arrows[0], 138, CraftingBlock.ARROWS_Y);
		addVanillaWidget(arrows[1], 174, CraftingBlock.ARROWS_Y);
		addVanillaWidget(new Tile(60, 16, Component.translatable("guistrings.craft.ac.craft"), b -> getContainer().craft())
				.greyed(() -> canCraft() ? null : Component.translatable("guistrings.craft.ac.s.craft_off"))
				.strip(() -> StripText.of(Component.translatable("guistrings.craft.ac.s.craft"), null)), 192, 90);
	}

	/* the tile's own test: a recipe, and the resources (with the grid's reusable items) hold what it needs */
	private boolean canCraft() {
		if (minecraft != null && minecraft.player != null && minecraft.player.tickCount - checkedAt < 10 && checkedAt >= 0) {
			return canCraft;
		}
		checkedAt = minecraft == null || minecraft.player == null ? -100 : minecraft.player.tickCount;
		TileAutoCrafting tile = getContainer().tileEntity;
		try {
			var recipe = tile.craftingRecipeMemory.getRecipe();
			if (recipe == null || tile.craftingRecipeMemory.outputSlot.getItem(0).isEmpty()) {
				canCraft = false;
			} else {
				NonNullList<ItemStack> reusable = AWCraftingManager.getReusableStacks(recipe, tile.craftingRecipeMemory.craftMatrix);
				canCraft = !InventoryTools.removeItems(AWCraftingManager.getRecipeInventoryMatch(recipe, tile.craftingRecipeMemory.getCraftingStacks(),
						new CombinedInvWrapper(tile.resourceInventory, new ItemStackHandler(reusable))), reusable).isEmpty();
			}
		}
		catch (RuntimeException e) {
			canCraft = true; //a recipe of another mod that can't be checked here: let the server decide, as before
		}
		return canCraft;
	}

	@Override
	public void setupElements() {
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTicks) {
		boolean shown = CraftingBlock.arrowsShown(getContainer().containerCrafting);
		for (Tile tile : arrows) {
			tile.visible = tile.active = shown;
		}
		super.render(graphics, mouseX, mouseY, partialTicks);
	}

	private void paint(GuiGraphics graphics, int left, int top, int mouseX, int mouseY) {
		Kit.icon(graphics, new ItemStack(getContainer().tileEntity.getBlockState().getBlock().asItem()), left + 4, top + 4, false);
		Kit.title(graphics, getTitle(), left + 24, top + 8, 220, Theme.Colour.KIT_TITLE.get(), false);
		CraftingBlock.paint(graphics, left, top, getContainer().containerCrafting);
		Kit.heading(graphics, Component.translatable("guistrings.craft.ac.output"), left + 192, top + 22, 60);
		Kit.heading(graphics, Component.translatable("guistrings.craft.ac.resources"), left + 8, top + 92, 176);
		Kit.rule(graphics, left + 4, top + 141, 248);
	}

	@Nullable
	@Override
	protected StripText slotStrip(Slot slot) {
		StripText block = CraftingBlock.slotStrip(getContainer().containerCrafting, slot);
		if (block != null) {
			return block;
		}
		int index = getContainer().slots.indexOf(slot);
		int first = getContainer().containerCrafting.getSlots().size();
		if (index >= first && index < first + 18) {
			return StripText.of(Component.translatable("guistrings.craft.ac.s.resources"), null);
		}
		if (index >= first + 18 && index < first + 27) {
			return StripText.of(Component.translatable("guistrings.craft.ac.s.output"), null);
		}
		return null;
	}
}
