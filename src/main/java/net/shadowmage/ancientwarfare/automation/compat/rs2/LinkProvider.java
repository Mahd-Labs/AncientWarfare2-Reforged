package net.shadowmage.ancientwarfare.automation.compat.rs2;

import com.refinedmods.refinedstorage.api.core.Action;
import com.refinedmods.refinedstorage.api.resource.ResourceAmount;
import com.refinedmods.refinedstorage.api.resource.ResourceKey;
import com.refinedmods.refinedstorage.api.storage.Actor;
import com.refinedmods.refinedstorage.api.storage.external.ExternalStorageProvider;
import com.refinedmods.refinedstorage.common.support.resource.ItemResource;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.shadowmage.ancientwarfare.automation.tile.warehouse2.TileWarehouseNetworkLink;
import net.shadowmage.ancientwarfare.automation.tile.warehouse2.WarehouseLinkStorage;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;

/*
 * The link as Refined Storage 2 external storage. Refined Storage builds the provider once when the external storage
 * loads, so the link (and through it the warehouse) is looked up at every call: a link broken or unloaded since lists
 * nothing and moves nothing. The resources are kept for the core's listing and built again only for a new listing.
 */
final class LinkProvider implements ExternalStorageProvider {
	private final ServerLevel level;
	private final BlockPos pos;
	private List<WarehouseLinkStorage.Entry> builtFor;
	private List<ResourceAmount> amounts = Collections.emptyList();

	LinkProvider(ServerLevel level, BlockPos pos) {
		this.level = level;
		this.pos = pos.immutable();
	}

	@Nullable
	private TileWarehouseNetworkLink link() {
		return level.isLoaded(pos) && level.getBlockEntity(pos) instanceof TileWarehouseNetworkLink link && !link.isRemoved() ? link : null;
	}

	@Override
	public Iterator<ResourceAmount> iterator() {
		TileWarehouseNetworkLink link = link();
		if (link == null) {
			return Collections.emptyIterator();
		}
		List<WarehouseLinkStorage.Entry> listing = link.storage().listing();
		if (listing != builtFor) {
			List<ResourceAmount> list = new ArrayList<>(listing.size());
			for (WarehouseLinkStorage.Entry e : listing) {
				list.add(new ResourceAmount(ItemResource.ofItemStack(e.stack()), e.count()));
			}
			amounts = Collections.unmodifiableList(list);
			builtFor = listing;
		}
		return amounts.iterator();
	}

	@Override
	public long insert(ResourceKey resource, long amount, Action action, Actor actor) {
		TileWarehouseNetworkLink link = link();
		if (link == null || !(resource instanceof ItemResource item)) {
			return 0;
		}
		return link.storage().insert(item.toItemStack(), amount, action == Action.SIMULATE);
	}

	@Override
	public long extract(ResourceKey resource, long amount, Action action, Actor actor) {
		TileWarehouseNetworkLink link = link();
		if (link == null || !(resource instanceof ItemResource item)) {
			return 0;
		}
		return link.storage().extract(item.toItemStack(), amount, action == Action.SIMULATE);
	}
}
