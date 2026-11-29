package net.shadowmage.ancientwarfare.automation.container;

import net.minecraft.world.entity.player.Player;

public class ContainerWorksiteFishFarm extends ContainerWorksiteBase {

	/* the tabbed layout (as the crop farm): Output, the groups under it, the player, 192 x 240 */
	public ContainerWorksiteFishFarm(Player player, int x, int y, int z) {
		super(player, x, y, z, 16, 42);
		addPlayerSlots(16, 138, 4);
		guiHeight = 240;
	}

}
