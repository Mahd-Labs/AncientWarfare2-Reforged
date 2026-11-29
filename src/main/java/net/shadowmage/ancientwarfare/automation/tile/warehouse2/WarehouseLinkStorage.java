package net.shadowmage.ancientwarfare.automation.tile.warehouse2;

import net.minecraft.world.item.ItemStack;
import net.shadowmage.ancientwarfare.core.inventory.ItemHashEntry;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/*
 * What a storage network sees through a network link, with no storage mod's types: the kinds the link's filter passes
 * with their true counts, an honest insert (mode In or In and out) and an honest extract (mode Out or In and out), each
 * with a simulate that equals the execute when nothing else moved. The warehouse is looked up at every call: unlinked,
 * or its controller unloaded or broken, it lists nothing and moves nothing, and never throws. The listing is rebuilt
 * only when the warehouse's stock, the link's settings or its warehouse changed (storage mods ask every tick).
 */
public class WarehouseLinkStorage {
	/* one listed kind: the warehouse's own stack (count 1, read only), its key and its count */
	public record Entry(ItemHashEntry key, ItemStack stack, int count) {}

	private final TileWarehouseNetworkLink link;
	private int settingsVersion;
	private List<Entry> listing = Collections.emptyList();
	private boolean listed;
	private int listedStock;
	private int listedSettings;
	private TileWarehouseBase listedWarehouse;
	/* GameTests and the lag check: how often the listing was rebuilt */
	public int rebuilds;

	WarehouseLinkStorage(TileWarehouseNetworkLink link) {
		this.link = link;
	}

	void settingsChanged() {
		settingsVersion++;
	}

	private Optional<TileWarehouseBase> warehouse() {
		return link.getController().filter(w -> !w.isRemoved() && w.getLevel() != null && !w.getLevel().isClientSide);
	}

	/*
	 * the kinds that pass the filter with a count above 0, read only. The same list object until something changed, so an
	 * adapter can keep its own keys for it (compare by identity).
	 */
	public List<Entry> listing() {
		Optional<TileWarehouseBase> found = warehouse();
		if (found.isEmpty()) {
			if (listedWarehouse != null || !listed) {
				listing = Collections.emptyList();
				listedWarehouse = null;
				listed = true;
			}
			return listing;
		}
		TileWarehouseBase w = found.get();
		if (listed && w == listedWarehouse && w.stockVersion() == listedStock && settingsVersion == listedSettings) {
			return listing;
		}
		List<Entry> list = new ArrayList<>();
		PortSettings settings = link.getSettings();
		for (Map.Entry<ItemHashEntry, Integer> e : w.storedKinds().entrySet()) {
			ItemStack stack = e.getKey().getItemStack();
			if (e.getValue() > 0 && settings.passes(stack)) {
				list.add(new Entry(e.getKey(), stack, e.getValue()));
			}
		}
		listing = Collections.unmodifiableList(list);
		listed = true;
		listedWarehouse = w;
		listedStock = w.stockVersion();
		listedSettings = settingsVersion;
		rebuilds++;
		return listing;
	}

	private boolean mayInsert() {
		return link.getSettings().mode != PortSettings.Mode.OUT;
	}

	private boolean mayExtract() {
		return link.getSettings().mode != PortSettings.Mode.IN;
	}

	/* how many of kind the warehouse takes (simulate: would take); 0 when the mode or filter refuses it, unlinked, or nested */
	public long insert(ItemStack kind, long amount, boolean simulate) {
		if (kind.isEmpty() || amount <= 0 || !mayInsert() || !link.getSettings().passes(kind) || link.guardBusy()) {
			return 0;
		}
		Optional<TileWarehouseBase> found = warehouse();
		if (found.isEmpty()) {
			return 0;
		}
		int n = (int) Math.min(amount, Math.min(Integer.MAX_VALUE, (long) kind.getMaxStackSize() * 64));
		ItemStack stack = kind.copyWithCount(n);
		if (simulate) {
			return found.get().simulateAdd(stack);
		}
		link.guardSet(true);
		try {
			return n - found.get().tryAdd(stack).getCount();
		}
		finally {
			link.guardSet(false);
		}
	}

	/* how many of kind the warehouse gives (simulate: would give); 0 when the mode or filter refuses it, unlinked, or nested */
	public long extract(ItemStack kind, long amount, boolean simulate) {
		if (kind.isEmpty() || amount <= 0 || !mayExtract() || !link.getSettings().passes(kind) || link.guardBusy()) {
			return 0;
		}
		Optional<TileWarehouseBase> found = warehouse();
		if (found.isEmpty()) {
			return 0;
		}
		int n = (int) Math.min(amount, Integer.MAX_VALUE);
		if (simulate) {
			return Math.min(n, found.get().getCountOf(kind));
		}
		link.guardSet(true);
		try {
			//what the storage blocks really gave
			return found.get().decreaseCountOf(kind, n);
		}
		finally {
			link.guardSet(false);
		}
	}
}
