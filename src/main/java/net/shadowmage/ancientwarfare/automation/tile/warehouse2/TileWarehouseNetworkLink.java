package net.shadowmage.ancientwarfare.automation.tile.warehouse2;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.items.IItemHandler;
import net.shadowmage.ancientwarfare.automation.init.AWAutomationBlocks;

import javax.annotation.Nullable;

/*
 * The warehouse network link: a storage bus (AE2) or an external storage (Refined Storage 2) placed against it sees every
 * kind its filter passes with its true count, and takes or puts items as its mode allows (a new link is Out: the network
 * only takes). It has no item handler, so pipes and hoppers do not attach (they use the port), and a storage mod never
 * counts the warehouse twice. Settings, filter, saving, the link to the warehouse and the recursion guard are the
 * port's; anyone on the attached network uses it, only the warehouse owner's team changes it (as the port).
 */
public class TileWarehouseNetworkLink extends TileWarehousePort {
	private final WarehouseLinkStorage storage = new WarehouseLinkStorage(this);
	/* the AE2 adapter's object for this link (set and read only by the AE2 compat, so no AE2 type is named here) */
	@Nullable
	public Object ae2Storage;

	public TileWarehouseNetworkLink(BlockPos pos, BlockState state) {
		super(AWAutomationBlocks.WAREHOUSE_NETWORK_LINK_TILE.get(), pos, state);
	}

	/* AE2 or Refined Storage 2 is loaded: the link has someone to talk to */
	public static boolean storageModLoaded() {
		ModList mods = ModList.get();
		return mods != null && (mods.isLoaded("ae2") || mods.isLoaded("refinedstorage"));
	}

	public WarehouseLinkStorage storage() {
		return storage;
	}

	/* the mod-free storage core calls back here for the port's guard */
	boolean guardBusy() {
		return isBusy();
	}

	void guardSet(boolean busy) {
		setBusy(busy);
	}

	/* no item handler on any side: pipes and hoppers use the port, and a storage mod never sees the warehouse twice */
	@Nullable
	@Override
	public IItemHandler getItemHandler(@Nullable Direction facing) {
		return null;
	}

	@Override
	public void onSettingsChanged() {
		storage.settingsChanged();
		super.onSettingsChanged();
		invalidateNetworkCapabilities();
	}

	@Override
	protected void onControllerChanged() {
		super.onControllerChanged();
		storage.settingsChanged();
		invalidateNetworkCapabilities();
	}

	@Override
	public void onLoad() {
		super.onLoad();
		invalidateNetworkCapabilities();
	}

	/* AE2 drops and asks again at once; Refined Storage 2 resolves the link at every call and needs nothing */
	private void invalidateNetworkCapabilities() {
		if (level != null && !level.isClientSide) {
			level.invalidateCapabilities(worldPosition);
		}
	}

	@Override
	public void readFromNBT(CompoundTag tag) {
		super.readFromNBT(tag);
		//a saved link without a mode is Out (the port's old saves without one were In)
		if (!tag.getCompound(SETTINGS_TAG).contains("mode")) {
			getSettings().mode = PortSettings.Mode.OUT;
		}
		storage.settingsChanged();
	}
}
