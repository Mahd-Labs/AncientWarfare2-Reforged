package net.shadowmage.ancientwarfare.automation.gui;

import net.shadowmage.ancientwarfare.core.block.BlockRotationHandler.RelativeSide;
import net.shadowmage.ancientwarfare.core.gui.kit.StripText;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ItemStack;
import java.util.List;
import net.shadowmage.ancientwarfare.core.container.ContainerBase;

public class GuiWorksiteAnimalFarm extends GuiWorksiteBase {

	public GuiWorksiteAnimalFarm(ContainerBase par1Container) {
		super(par1Container);

	}

	@Override
	public void initElements() {
		if (tabs()) {
			initTabbed();
			return;
		}
		addLabels();
		addSideSelectButton();
		addBoundsAdjustButton();
		addAltControlsButton();
	}

	@Override
	public void setupElements() {
		if (!tabs()) {
			updateStatusLine();
		}

	}


	/* the groups under Output */
	@Override
	protected List<Section> sections() {
		net.shadowmage.ancientwarfare.automation.tile.worksite.WorkSiteAnimalFarm animals = (net.shadowmage.ancientwarfare.automation.tile.worksite.WorkSiteAnimalFarm) getContainer().tileEntity;
		return List.of(section(animals.foodInventory, 8, 80, "guistrings.automation.ws.feed", "guistrings.automation.ws.s.feed", "guistrings.automation.ws.s.feed2", new ItemStack(Items.WHEAT)),
				section(animals.toolInventory, 104, 80, "guistrings.automation.ws.tools", "guistrings.automation.ws.s.tools", "guistrings.automation.ws.s.tools2",
						new ItemStack(Items.BUCKET), new ItemStack(Items.BUCKET), new ItemStack(Items.SHEARS)));
	}
}
