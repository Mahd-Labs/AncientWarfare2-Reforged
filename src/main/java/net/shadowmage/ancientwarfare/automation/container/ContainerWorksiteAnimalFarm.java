package net.shadowmage.ancientwarfare.automation.container;

import net.minecraft.world.entity.player.Player;
import net.shadowmage.ancientwarfare.automation.tile.worksite.WorkSiteAnimalFarm;

public class ContainerWorksiteAnimalFarm extends ContainerWorksiteBase<WorkSiteAnimalFarm> {

	/* the tabbed layout (as the crop farm): Output, the groups under it, the player, 192 x 240 */
	public ContainerWorksiteAnimalFarm(Player player, int x, int y, int z) {
		super(player, x, y, z, 16, 42);
		addSlots(tileEntity.foodInventory, 16, 112);
		addSlots(tileEntity.toolInventory, 108, 112);
		addPlayerSlots(16, 138, 4);
		guiHeight = 240;
	}

}
