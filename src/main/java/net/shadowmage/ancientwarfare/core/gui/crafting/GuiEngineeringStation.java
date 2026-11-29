package net.shadowmage.ancientwarfare.core.gui.crafting;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.shadowmage.ancientwarfare.core.container.ContainerBase;
import net.shadowmage.ancientwarfare.core.container.ContainerEngineeringStation;
import net.shadowmage.ancientwarfare.core.gui.GuiContainerBase;
import net.shadowmage.ancientwarfare.core.gui.kit.Kit;
import net.shadowmage.ancientwarfare.core.gui.kit.Painter;
import net.shadowmage.ancientwarfare.core.gui.kit.StatusStrip;
import net.shadowmage.ancientwarfare.core.gui.kit.StripText;
import net.shadowmage.ancientwarfare.core.gui.kit.Tile;
import net.shadowmage.ancientwarfare.core.gui.theme.Theme;

import javax.annotation.Nullable;

/*
 * The engineering station, relaid in the dark set: 192 x 240, header, the shared
 * crafting block, "Materials" (the 18 slots crafting takes from first), the player's inventory and the strip.
 */
public class GuiEngineeringStation extends GuiContainerBase<ContainerEngineeringStation> {
	private Tile[] arrows;

	public GuiEngineeringStation(ContainerBase container) {
		super(container, 192, 240);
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
		statusStrip = new StatusStrip(1, 220, 190).idle(() -> StripText.of(Component.translatable("guistrings.automation.cf.idle_help"), null));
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
		Kit.heading(graphics, Component.translatable("guistrings.craft.materials"), left + 8, top + 92, 176);
		Kit.rule(graphics, left + 4, top + 141, 184);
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
		return index >= first && index < first + 18 ? StripText.of(Component.translatable("guistrings.craft.s.materials"), null) : null;
	}
}
