package net.shadowmage.ancientwarfare.automation.compat.rs2;

import com.refinedmods.refinedstorage.api.core.Action;
import com.refinedmods.refinedstorage.api.resource.ResourceAmount;
import com.refinedmods.refinedstorage.api.resource.ResourceKey;
import com.refinedmods.refinedstorage.api.storage.Actor;
import com.refinedmods.refinedstorage.api.storage.external.ExternalStorageProvider;
import com.refinedmods.refinedstorage.common.api.RefinedStorageApi;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;

import java.util.Collections;
import java.util.Iterator;

/*
 * Refined Storage 2 and the network link: an external storage facing a link sees the link's listing. Its factory is asked
 * for every external storage there is: for anything that is not a link it gives an empty provider (never null). Loaded
 * only when Refined Storage 2 is.
 */
public final class Rs2LinkCompat {
	private Rs2LinkCompat() {
	}

	public static void register(IEventBus modBus) {
		modBus.addListener(Rs2LinkCompat::setup);
	}

	private static void setup(FMLCommonSetupEvent event) {
		event.enqueueWork(() -> RefinedStorageApi.INSTANCE.addExternalStorageProviderFactory((level, pos, direction) ->
				//by the block, not its tile: at a world load the external storage may load before the link's tile does
				level.getBlockState(pos).is(net.shadowmage.ancientwarfare.automation.init.AWAutomationBlocks.WAREHOUSE_NETWORK_LINK.get())
						? new LinkProvider(level, pos) : EMPTY));
	}

	/* the provider for anything that is not a link: lists nothing, moves nothing */
	static final ExternalStorageProvider EMPTY = new ExternalStorageProvider() {
		@Override
		public Iterator<ResourceAmount> iterator() {
			return Collections.emptyIterator();
		}

		@Override
		public long insert(ResourceKey resource, long amount, Action action, Actor actor) {
			return 0;
		}

		@Override
		public long extract(ResourceKey resource, long amount, Action action, Actor actor) {
			return 0;
		}
	};
}
