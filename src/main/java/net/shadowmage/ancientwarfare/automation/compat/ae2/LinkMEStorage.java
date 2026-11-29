package net.shadowmage.ancientwarfare.automation.compat.ae2;

import appeng.api.config.Actionable;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.KeyCounter;
import appeng.api.storage.MEStorage;
import net.minecraft.network.chat.Component;
import net.shadowmage.ancientwarfare.automation.tile.warehouse2.TileWarehouseNetworkLink;
import net.shadowmage.ancientwarfare.automation.tile.warehouse2.WarehouseLinkStorage;

import java.util.ArrayList;
import java.util.List;

/*
 * The network link as AE2 storage: the kinds the link lists with their true counts, inserts and extracts through the
 * link's core (mode, filter, guard). AE2 lists every tick while anything watches, so the item keys are kept for the
 * core's listing and built again only when that listing is a new one (the warehouse or the link changed).
 */
final class LinkMEStorage implements MEStorage {
	private final TileWarehouseNetworkLink link;
	private List<WarehouseLinkStorage.Entry> keyedFor;
	private final List<AEItemKey> keys = new ArrayList<>();

	LinkMEStorage(TileWarehouseNetworkLink link) {
		this.link = link;
	}

	@Override
	public void getAvailableStacks(KeyCounter out) {
		List<WarehouseLinkStorage.Entry> listing = link.storage().listing();
		if (listing != keyedFor) {
			keys.clear();
			for (WarehouseLinkStorage.Entry e : listing) {
				keys.add(AEItemKey.of(e.stack()));
			}
			keyedFor = listing;
		}
		for (int i = 0; i < listing.size(); i++) {
			AEItemKey key = keys.get(i);
			if (key != null) {
				out.add(key, listing.get(i).count());
			}
		}
	}

	@Override
	public long insert(AEKey what, long amount, Actionable mode, IActionSource source) {
		if (!(what instanceof AEItemKey item)) {
			return 0;
		}
		return link.storage().insert(item.toStack(), amount, mode == Actionable.SIMULATE);
	}

	@Override
	public long extract(AEKey what, long amount, Actionable mode, IActionSource source) {
		if (!(what instanceof AEItemKey item)) {
			return 0;
		}
		return link.storage().extract(item.toStack(), amount, mode == Actionable.SIMULATE);
	}

	@Override
	public Component getDescription() {
		return link.getBlockState().getBlock().getName();
	}
}
