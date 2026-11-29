package net.shadowmage.ancientwarfare.structure.gui;

import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.shadowmage.ancientwarfare.core.container.ContainerBase;
import net.shadowmage.ancientwarfare.core.gui.GuiContainerBase;
import net.shadowmage.ancientwarfare.core.gui.kit.Kit;
import net.shadowmage.ancientwarfare.core.gui.kit.Painter;
import net.shadowmage.ancientwarfare.core.gui.kit.StatusStrip;
import net.shadowmage.ancientwarfare.core.gui.kit.StripText;
import net.shadowmage.ancientwarfare.core.gui.theme.Theme;
import net.shadowmage.ancientwarfare.structure.container.ContainerLootBasket;

/* the loot basket in the dark set, as the backpack: 3 rows 192 x 186, 6 rows 192 x 240; "Basket" is the title */
public class GuiLootBasket extends GuiContainerBase<ContainerLootBasket> {
	private final int slots;
	private final int rows;

	public GuiLootBasket(ContainerBase container) {
		super(container, 192, 186);
		slots = getContainer().getItemHandler().map(net.neoforged.neoforge.items.IItemHandler::getSlots).orElse(27);
		rows = (slots + 8) / 9;
		imageHeight = 18 * rows + 132;
	}

	@Override
	protected Theme.Set themeSet() {
		return Theme.relaid();
	}

	@Override
	public Component getTitle() {
		return Component.translatable("guistrings.loot_basket.top_inventory");
	}

	@Override
	public void initElements() {
		addGuiElement(new Painter((graphics, left, top, mx, my) -> {
			Kit.header(graphics, left, top, imageWidth, new ItemStack(getContainer().tileEntity.getBlockState().getBlock().asItem()), getTitle());
			Kit.rule(graphics, left + 4, top + 26 + 18 * rows, 184);
		}));
		statusStrip = new StatusStrip(1, 108 + 18 * rows, imageWidth - 2).idle(() -> StripText.of(Component.translatable("guistrings.backpack.idle", slots), null));
	}

	@Override
	public void setupElements() {
		//noop
	}
}
