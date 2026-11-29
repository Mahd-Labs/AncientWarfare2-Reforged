package net.shadowmage.ancientwarfare.automation.container;

import net.minecraft.world.entity.player.Player;
import net.shadowmage.ancientwarfare.automation.tile.worksite.cropfarm.WorkSiteCropFarm;

public class ContainerWorksiteCropFarm extends ContainerWorksiteBase<WorkSiteCropFarm> {

	/* the relaid crop farm: output, seeds and bone meal, the player's inventory, 192 x 240 */
	public ContainerWorksiteCropFarm(Player player, int x, int y, int z) {
		super(player, x, y, z, 16, 42);
		addSlots(tileEntity.plantableInventory, 16, 112);
		addSlots(tileEntity.miscInventory, 108, 112);
		addPlayerSlots(16, 138, 4);
		guiHeight = 240;
	}

}
