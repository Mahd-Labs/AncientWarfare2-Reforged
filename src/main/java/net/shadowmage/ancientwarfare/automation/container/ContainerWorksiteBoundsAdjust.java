package net.shadowmage.ancientwarfare.automation.container;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.player.Player;
import net.shadowmage.ancientwarfare.automation.tile.worksite.TileWorksiteFarm;
import net.shadowmage.ancientwarfare.core.container.ContainerTileBase;
import net.shadowmage.ancientwarfare.core.interfaces.IBoundedSite;
import net.shadowmage.ancientwarfare.core.util.BlockTools;

public class ContainerWorksiteBoundsAdjust extends ContainerTileBase {

	public BlockPos min, max;

	public ContainerWorksiteBoundsAdjust(Player player, int x, int y, int z) {
		super(player, x, y, z);
		if (tileEntity instanceof IBoundedSite) {
			min = getWorksite().getWorkBoundsMin();
			max = getWorksite().getWorkBoundsMax();
		} else
			throw new IllegalArgumentException("Couldn't find work site");
	}

	@Override
	public void sendInitData() {
		if (tileEntity instanceof TileWorksiteFarm) {
			TileWorksiteFarm twub = (TileWorksiteFarm) tileEntity;
			CompoundTag tag = new CompoundTag();
			tag.putByteArray("checkedMap", twub.getTargetMap());
			sendDataToGui(tag);
		}
	}

	/*
	 * the bounds a client sends are checked on the server as the GUI limits them on the client: not wider
	 * than the worksite allows, and near the worksite (1.12 relied on Forge's chunk limit per ticket for the rest).
	 */
	public static boolean acceptsBounds(int maxWidth, BlockPos site, BlockPos min, BlockPos max) {
		return acceptsBounds(maxWidth, site, min, max, null, null);
	}

	/*
	 * An area the block already has may be wider than its limit (a worksite placed before 2.0 got 7 wide where the
	 * limit is 5, or one whose size upgrade was taken out): it may still be moved or shrunk, on each axis up to the size
	 * it has now; only growing past the limit is refused.
	 */
	public static boolean acceptsBounds(int maxWidth, BlockPos site, BlockPos min, BlockPos max, @javax.annotation.Nullable BlockPos currentMin, @javax.annotation.Nullable BlockPos currentMax) {
		if (min.getX() > max.getX() || min.getY() > max.getY() || min.getZ() > max.getZ()) {
			return false;
		}
		int allowedX = maxWidth;
		int allowedZ = maxWidth;
		if (currentMin != null && currentMax != null) {
			allowedX = Math.max(maxWidth, Math.abs(currentMax.getX() - currentMin.getX()) + 1);
			allowedZ = Math.max(maxWidth, Math.abs(currentMax.getZ() - currentMin.getZ()) + 1);
		}
		if (max.getX() - min.getX() + 1 > allowedX || max.getZ() - min.getZ() + 1 > allowedZ) {
			return false;
		}
		int reach = Math.max(allowedX, allowedZ) + 16;
		return Math.abs(min.getX() - site.getX()) <= reach && Math.abs(max.getX() - site.getX()) <= reach
				&& Math.abs(min.getZ() - site.getZ()) <= reach && Math.abs(max.getZ() - site.getZ()) <= reach
				&& Math.abs(min.getY() - site.getY()) <= 400 && Math.abs(max.getY() - site.getY()) <= 400;
	}

	/*
	 * The Outline tile: sent at once, not with the bounds on close. Taken from a player who may open this block (its
	 * owner, team or friends, as the block's click), in reach.
	 */
	public static final String SHOW_AREA_TAG = "showArea";

	public void sendShowArea(boolean show) {
		CompoundTag tag = new CompoundTag();
		tag.putBoolean(SHOW_AREA_TAG, show);
		sendDataToServer(tag);
	}

	@Override
	public void handlePacketData(CompoundTag tag) {
		if (tag.contains(SHOW_AREA_TAG)) {
			if (!player.level().isClientSide && tileEntity instanceof net.shadowmage.ancientwarfare.automation.tile.worksite.TileWorksiteBounded site
					&& site.isOwner(player) && canInteractWith(player)) {
				site.setShowArea(tag.getBoolean(SHOW_AREA_TAG));
			}
			return;
		}
		if (tag.contains("guiClosed")) {
			if (tag.contains("min") && tag.contains("max")) {
				BlockPos min = BlockPos.of(tag.getLong("min"));
				BlockPos max = BlockPos.of(tag.getLong("max"));
				if (!player.level().isClientSide && !acceptsBounds(getWorksite().getBoundsMaxWidth(), getBlockPos(), min, max, getWorksite().getWorkBoundsMin(), getWorksite().getWorkBoundsMax())) {
					//refused bounds leave the area as it was; the plots ticked in the same close are still taken below
					net.shadowmage.ancientwarfare.automation.AncientWarfareAutomation.LOG.warn("Refused work bounds {} - {} for the worksite at {} sent by {}", min, max, getBlockPos(), player.getGameProfile().getName());
				} else {
					getWorksite().setWorkBoundsMin(min);
					getWorksite().setWorkBoundsMax(max);
					getWorksite().onBoundsAdjusted();
					getWorksite().onPostBoundsAdjusted();
				}
			}
			if (tag.contains("checkedMap") && tileEntity instanceof TileWorksiteFarm) {
				TileWorksiteFarm twub = (TileWorksiteFarm) tileEntity;
				byte[] map = tag.getByteArray("checkedMap");
				twub.setTargetBlocks(map);
			}
			BlockTools.notifyBlockUpdate(player.level(), getBlockPos());
		}
	}

	public void onClose(boolean boundsAdjusted, boolean targetsAdjusted, byte[] checkedMap) {
		CompoundTag tag = new CompoundTag();
		tag.putBoolean("guiClosed", true);
		if (boundsAdjusted) {
			tag.putLong("min", min.asLong());
			tag.putLong("max", max.asLong());
		}
		if (targetsAdjusted && tileEntity instanceof TileWorksiteFarm) {
			tag.putByteArray("checkedMap", checkedMap);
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
		return (IBoundedSite) tileEntity;
	}
}
