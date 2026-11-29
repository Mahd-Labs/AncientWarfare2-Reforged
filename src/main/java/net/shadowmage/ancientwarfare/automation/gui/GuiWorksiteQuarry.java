package net.shadowmage.ancientwarfare.automation.gui;

import net.shadowmage.ancientwarfare.core.block.BlockRotationHandler.RelativeSide;
import net.shadowmage.ancientwarfare.core.gui.kit.StripText;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ItemStack;
import java.util.List;
import net.shadowmage.ancientwarfare.core.container.ContainerBase;
import net.shadowmage.ancientwarfare.core.gui.elements.Button;
import net.shadowmage.ancientwarfare.core.network.NetworkHandler;

public class GuiWorksiteQuarry extends GuiWorksiteBase {

	public GuiWorksiteQuarry(ContainerBase par1Container) {
		super(par1Container);
	}

	protected void addQuarryHeightButton() {
		Button height = new Button(108, imageHeight - 8 - 12, 50, 12, "guistrings.automation.height_bounds") {
			@Override
			protected void onPressed() {
				NetworkHandler.INSTANCE.openGui(player, NetworkHandler.GUI_WORKSITE_QUARRY_BOUNDS, getContainer().tileEntity.getBlockPos());
			}
		};
		addGuiElement(height);
	}
	@Override
	public void initElements() {
		if (tabs()) {
			initTabbed();
			return;
		}
		addLabels();

		net.shadowmage.ancientwarfare.core.gui.elements.Label discard = new net.shadowmage.ancientwarfare.core.gui.elements.Label(8, ((net.shadowmage.ancientwarfare.automation.container.ContainerWorksiteQuarry) getContainer()).discardLabel, "guistrings.automation.quarry_discard");
		addGuiElement(discard);
		addSideSelectButton();
		addBoundsAdjustButton();
		addQuarryHeightButton();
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
		net.shadowmage.ancientwarfare.automation.tile.worksite.WorkSiteQuarry quarry = (net.shadowmage.ancientwarfare.automation.tile.worksite.WorkSiteQuarry) getContainer().tileEntity;
		return List.of(section(quarry.discardFilter, 8, 176, "guistrings.automation.ws.throw_away", "guistrings.automation.ws.s.throw_away", "guistrings.automation.ws.s.throw_away2"));
	}
}
