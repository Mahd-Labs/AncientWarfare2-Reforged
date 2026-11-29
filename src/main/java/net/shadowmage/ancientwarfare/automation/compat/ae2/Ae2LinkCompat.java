package net.shadowmage.ancientwarfare.automation.compat.ae2;

import appeng.api.AECapabilities;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.shadowmage.ancientwarfare.automation.init.AWAutomationBlocks;
import net.shadowmage.ancientwarfare.automation.tile.warehouse2.TileWarehouseNetworkLink;

/*
 * AE2 and the network link: the link offers AE2's ME storage on every side (a storage bus asks for it before any item
 * handler). Loaded only when AE2 is.
 */
public final class Ae2LinkCompat {
	private Ae2LinkCompat() {
	}

	public static void register(IEventBus modBus) {
		modBus.addListener(Ae2LinkCompat::capabilities);
	}

	private static void capabilities(RegisterCapabilitiesEvent event) {
		event.registerBlockEntity(AECapabilities.ME_STORAGE, AWAutomationBlocks.WAREHOUSE_NETWORK_LINK_TILE.get(), (link, side) -> storageOf(link));
	}

	static LinkMEStorage storageOf(TileWarehouseNetworkLink link) {
		if (link.ae2Storage instanceof LinkMEStorage storage) {
			return storage;
		}
		LinkMEStorage storage = new LinkMEStorage(link);
		link.ae2Storage = storage;
		return storage;
	}
}
