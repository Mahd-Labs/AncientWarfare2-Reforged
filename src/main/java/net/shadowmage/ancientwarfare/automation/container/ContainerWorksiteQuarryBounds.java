package net.shadowmage.ancientwarfare.automation.container;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.player.Player;
import net.shadowmage.ancientwarfare.automation.tile.worksite.WorkSiteQuarry;
import net.shadowmage.ancientwarfare.core.container.ContainerTileBase;
import net.shadowmage.ancientwarfare.core.interfaces.IBoundedSite;
import net.shadowmage.ancientwarfare.core.util.BlockTools;

public class ContainerWorksiteQuarryBounds extends ContainerTileBase<WorkSiteQuarry> {

	public int maxHeight;

	public ContainerWorksiteQuarryBounds(Player player, int x, int y, int z) {
		super(player, x, y, z);
		maxHeight = tileEntity.height;
	}

	@Override
	public void sendInitData() {
		CompoundTag tag = new CompoundTag();
		tag.putInt("height", maxHeight);
		sendDataToClient(tag);
	}

	@Override
	public void handlePacketData(CompoundTag tag) {
		//only a message that carries the height sets it: the close message without an edit has none (it read as 0, so
		//closing the old Height screen without a change set the quarry's depth to 0)
		if (!tag.contains("height")) {
			if (tag.contains("guiClosed")) {
				getWorksite().onBoundsAdjusted();
				getWorksite().onPostBoundsAdjusted();
				BlockTools.notifyBlockUpdate(player.level(), getBlockPos());
			}
			refreshGui();
			return;
		}
		maxHeight = tag.getInt("height");
		if (tag.contains("guiClosed")) {
			getWorksite().onBoundsAdjusted();
			getWorksite().onPostBoundsAdjusted();
			BlockTools.notifyBlockUpdate(player.level(), getBlockPos());
		}
		if (!player.level().isClientSide) {
			//the server's own limits (the Depth stepper's): at least 1, at most down to the world bottom
			maxHeight = Math.max(1, Math.min(tileEntity.getBlockPos().getY() - 1 - player.level().getMinBuildHeight(), maxHeight));
			tileEntity.height = maxHeight;
			tileEntity.markDirty();//mark dirty so it get saved to nbt
		}
		refreshGui();
	}

	public void sendSettingsToServer() {
		CompoundTag tag = new CompoundTag();
		tag.putInt("height", maxHeight);
		sendDataToServer(tag);
	}

	@Override
	public void detectAndSendChanges() {
		super.detectAndSendChanges();
		boolean send = false;
		if (maxHeight != tileEntity.height) {
			maxHeight = tileEntity.height;
			send = true;
		}
		if (send) {
			sendInitData();
		}
	}

	public void onClose(boolean boundsAdjusted) {
		CompoundTag tag = new CompoundTag();
		tag.putBoolean("guiClosed", true);
		if (boundsAdjusted) {
			tag.putInt("height", maxHeight);
		}
		sendDataToServer(tag);
	}

	public BlockPos getBlockPos() {
		return tileEntity.getBlockPos();
	}

	public int getX() {
		return tileEntity.getBlockPos().getX();
	}

	public int getY() {
		return tileEntity.getBlockPos().getY();
	}

	public int getZ() {
		return tileEntity.getBlockPos().getZ();
	}

	public IBoundedSite getWorksite() {
		return tileEntity;
	}
}
