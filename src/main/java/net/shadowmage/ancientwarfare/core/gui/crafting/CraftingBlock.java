package net.shadowmage.ancientwarfare.core.gui.crafting;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.shadowmage.ancientwarfare.core.container.ContainerCraftingRecipeMemory;
import net.shadowmage.ancientwarfare.core.gui.kit.Kit;
import net.shadowmage.ancientwarfare.core.gui.kit.StripText;
import net.shadowmage.ancientwarfare.core.gui.kit.Tile;
import net.shadowmage.ancientwarfare.core.gui.theme.Theme;
import net.shadowmage.ancientwarfare.core.init.AWCoreItems;

import javax.annotation.Nullable;

/*
 * The shared crafting block of the relaid screens: "Book" over the book slot (a
 * greyed book when it is empty), the 3 x 3 grid, "→", the result in a 22 x 22 well, and ◀ ▶ tiles with "i / n" when
 * several recipes fit. The slots are ContainerCraftingRecipeMemory's (moved there); this draws around them, makes the
 * two tiles and gives the slots' strip texts. Replaces ResearchCraftingElement on these screens.
 */
public final class CraftingBlock {
	private CraftingBlock() {}

	public static final int RESULT_WELL_X = 150;
	public static final int RESULT_WELL_Y = 48;
	public static final int ARROWS_Y = 72;

	/* the ◀ ▶ tiles; the screen puts them at (138, ARROWS_Y) and (174, ARROWS_Y) and hides them with arrowsShown */
	public static Tile[] arrows(ContainerCraftingRecipeMemory container) {
		Tile previous = new Tile(12, 14, Component.literal("◀"), b -> container.previousRecipe())
				.strip(() -> StripText.of(Component.translatable("guistrings.craft.s.recipe"), null));
		Tile next = new Tile(12, 14, Component.literal("▶"), b -> container.nextRecipe())
				.strip(() -> StripText.of(Component.translatable("guistrings.craft.s.recipe"), null));
		return new Tile[] {previous, next};
	}

	public static boolean arrowsShown(ContainerCraftingRecipeMemory container) {
		return container.getRecipes().size() > 1;
	}

	public static void paint(GuiGraphics graphics, int left, int top, ContainerCraftingRecipeMemory container) {
		Font font = Kit.font();
		int bx = left + ContainerCraftingRecipeMemory.BOOK_X;
		int by = top + ContainerCraftingRecipeMemory.BOOK_Y;
		graphics.drawString(font, Component.translatable("guistrings.craft.book"), bx, top + 26, Theme.Colour.KIT_HINT.get(), false);
		if (container.getSlots().get(1).getItem().isEmpty()) {
			Kit.icon(graphics, new ItemStack(AWCoreItems.RESEARCH_BOOK.get()), bx, by, true);
		}
		graphics.drawString(font, "→", left + 130, top + 52, Theme.Colour.KIT_SEC.get(), false);
		Kit.well(graphics, left + RESULT_WELL_X, top + RESULT_WELL_Y, 22, 22);
		if (arrowsShown(container)) {
			Component n = Component.translatable("guistrings.craft.recipe_n", container.getSelectedRecipeIndex() + 1, container.getRecipes().size());
			graphics.drawString(font, n, left + RESULT_WELL_X + 11 - font.width(n) / 2, top + ARROWS_Y + 3, Theme.Colour.KIT_SEC.get(), false);
		}
	}

	/* the strip of one of the block's slots, or null for another slot */
	@Nullable
	public static StripText slotStrip(ContainerCraftingRecipeMemory container, Slot slot) {
		int index = container.getSlots().indexOf(slot);
		if (index < 0) {
			return null;
		}
		return switch (index) {
			case 0 -> StripText.of(Component.translatable("guistrings.craft.s.result"), null);
			case 1 -> StripText.of(Component.translatable("guistrings.craft.s.book"), Component.translatable("guistrings.craft.s.book2"));
			default -> StripText.of(Component.translatable("guistrings.craft.s.grid"), null);
		};
	}
}
