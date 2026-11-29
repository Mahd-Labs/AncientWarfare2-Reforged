package net.shadowmage.ancientwarfare.automation.container;

import net.minecraft.world.entity.player.Player;
import net.shadowmage.ancientwarfare.automation.tile.worksite.fruitfarm.WorkSiteFruitFarm;

public class ContainerWorksiteFruitFarm extends ContainerWorksiteBase<WorkSiteFruitFarm> {

	/* the tabbed layout (as the crop farm): Output, the groups under it, the player, 192 x 240 */
	public ContainerWorksiteFruitFarm(Player player, int x, int y, int z) {
		super(player, x, y, z, 16, 42);
		addSlots(tileEntity.plantableInventory, 16, 112);
		addSlots(tileEntity.miscInventory, 108, 112);
		addPlayerSlots(16, 138, 4);
		guiHeight = 240;
	}

}
