package net.shadowmage.ancientwarfare.automation.gui;

import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.shadowmage.ancientwarfare.automation.tile.worksite.TileWorksiteFarm;
import net.shadowmage.ancientwarfare.core.container.ContainerBase;
import net.shadowmage.ancientwarfare.core.gui.kit.StripText;

import java.util.List;

/*
 * The crop farm, relaid in the dark set with icon tabs: 192 x 240, Output 3 x 9, Seeds 3
 * and Bone meal 3 under headings, the player's inventory, and the strip, whose idle text is the farm's status (orange when
 * it is a problem; the long explanation is the strip's tooltip). The Workers, Sides and Bounds buttons are tabs now.
 * The body is GuiWorksiteBase's tabbed one; this screen gives it its own labels.
 */
public class GuiWorksiteCropFarm extends GuiWorksiteBase {

	public GuiWorksiteCropFarm(ContainerBase par1Container) {
		super(par1Container);
	}

	@Override
	public void initElements() {
		if (!tabs()) {
			addLabels();
			addSideSelectButton();
			addBoundsAdjustButton();
			return;
		}
		initTabbed();
	}

	@Override
	public void setupElements() {
		if (!tabs()) {
			updateStatusLine();
		}
	}

	private TileWorksiteFarm farm() {
		return (TileWorksiteFarm) getContainer().tileEntity;
	}

	@Override
	protected List<Section> sections() {
		return List.of(
				section(farm().plantableInventory, 8, 80, "guistrings.automation.cf.seeds", "guistrings.automation.cf.s.seeds", "guistrings.automation.cf.s.seeds2", new ItemStack(Items.WHEAT_SEEDS)),
				section(farm().miscInventory, 104, 80, "guistrings.automation.cf.bone_meal", "guistrings.automation.cf.s.bone_meal", "guistrings.automation.cf.s.bone_meal2", new ItemStack(Items.BONE_MEAL)));
	}
}
