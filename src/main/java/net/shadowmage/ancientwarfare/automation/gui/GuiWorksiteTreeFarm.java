package net.shadowmage.ancientwarfare.automation.gui;

import net.shadowmage.ancientwarfare.core.block.BlockRotationHandler.RelativeSide;
import net.shadowmage.ancientwarfare.core.gui.kit.StripText;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ItemStack;
import java.util.List;
import net.shadowmage.ancientwarfare.core.container.ContainerBase;

public class GuiWorksiteTreeFarm extends GuiWorksiteBase {

	public GuiWorksiteTreeFarm(ContainerBase par1Container) {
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
	}

	@Override
	public void setupElements() {
		if (!tabs()) {
			updateStatusLine();
		}

	}


	private net.shadowmage.ancientwarfare.automation.tile.worksite.TileWorksiteFarm farm() {
		return (net.shadowmage.ancientwarfare.automation.tile.worksite.TileWorksiteFarm) getContainer().tileEntity;
	}

	/* the groups under Output */
	@Override
	protected List<Section> sections() {
		return List.of(section(farm().plantableInventory, 8, 80, "guistrings.automation.ws.saplings", "guistrings.automation.ws.s.saplings", "guistrings.automation.ws.s.saplings2", new ItemStack(Items.OAK_SAPLING)),
				section(farm().miscInventory, 104, 80, "guistrings.automation.cf.bone_meal", "guistrings.automation.ws.s.tree_misc", "guistrings.automation.ws.s.tree_misc2",
						new ItemStack(Items.BONE_MEAL), new ItemStack(Items.BONE_MEAL), new ItemStack(Items.SHEARS)));
	}

	@Override
	protected String noPlantablesKey() {
		return "guistrings.automation.st.no_plantables_saplings";
	}
}
