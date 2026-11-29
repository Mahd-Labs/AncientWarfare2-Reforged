package net.shadowmage.ancientwarfare.automation.gui;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.shadowmage.ancientwarfare.automation.container.ContainerWarehouseCraftingStation;
import net.shadowmage.ancientwarfare.core.container.ContainerBase;
import net.shadowmage.ancientwarfare.core.gui.GuiContainerBase;
import net.shadowmage.ancientwarfare.core.gui.crafting.CraftingBlock;
import net.shadowmage.ancientwarfare.core.gui.kit.Kit;
import net.shadowmage.ancientwarfare.core.gui.kit.Painter;
import net.shadowmage.ancientwarfare.core.gui.kit.StatusStrip;
import net.shadowmage.ancientwarfare.core.gui.kit.StripText;
import net.shadowmage.ancientwarfare.core.gui.kit.Tile;
import net.shadowmage.ancientwarfare.core.gui.theme.Theme;

import javax.annotation.Nullable;

/*
 * The warehouse crafting station, relaid in the dark set (with the shared crafting block):
 * 192 x 196, header, the crafting block, the player's inventory, the strip. The untranslated
 * "Missing Warehouse below" goes: the strip says it (orange) when no warehouse is below.
 */
public class GuiWarehouseCraftingStation extends GuiContainerBase<ContainerWarehouseCraftingStation> {
	private Tile[] arrows;

	public GuiWarehouseCraftingStation(ContainerBase container) {
		super(container, 192, 196);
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
		statusStrip = new StatusStrip(1, 176, 190).idle(() -> getContainer().tileEntity.getWarehouse() == null
				? StripText.refused(Component.translatable("guistrings.warehouse.cs.missing"), null)
				: StripText.of(Component.translatable("guistrings.warehouse.cs.idle"), null));
		arrows = CraftingBlock.arrows(getContainer().containerCrafting);
		addVanillaWidget(arrows[0], 138, CraftingBlock.ARROWS_Y);
		addVanillaWidget(arrows[1], 174, CraftingBlock.ARROWS_Y);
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
		Kit.title(graphics, getTitle(), left + 24, top + 8, 160, Theme.Colour.KIT_TITLE.get(), false);
		CraftingBlock.paint(graphics, left, top, getContainer().containerCrafting);
		Kit.rule(graphics, left + 4, top + 96, 184);
	}

	@Nullable
	@Override
	protected StripText slotStrip(Slot slot) {
		return CraftingBlock.slotStrip(getContainer().containerCrafting, slot);
	}
}
