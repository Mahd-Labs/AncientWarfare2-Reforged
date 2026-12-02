package net.shadowmage.ancientwarfare.npc.entity;

import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.shadowmage.ancientwarfare.automation.tile.warehouse2.TileWarehouseBase;
import net.shadowmage.ancientwarfare.core.inventory.ItemHashEntry;
import net.shadowmage.ancientwarfare.npc.entity.NpcPromotionCost.CostItem;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/*
 * Pays an item cost from a player: the inventory first (main, hotbar, off hand; not armour), then one warehouse. Only
 * usable items count (CostItem.matches). Nothing is taken unless everything can be paid; a warehouse that gives less
 * than it counted gets everything of this payment back. Used by promotion (NpcPromotionCost) and capital recruits.
 */
public final class ItemPayer {
	private ItemPayer() {}

	/* the warehouse side of a payment: what it holds, take, put back (a TileWarehouseBase; tests may give their own) */
	public interface Stock {
		Map<ItemHashEntry, Integer> storedKinds();

		/* takes up to count of this kind; returns how many were given */
		int decreaseCountOf(ItemStack kind, int count);

		/* puts the stack back; returns what did not fit */
		ItemStack tryAdd(ItemStack stack);
	}

	@Nullable
	public static Stock of(@Nullable TileWarehouseBase warehouse) {
		if (warehouse == null) {
			return null;
		}
		return new Stock() {
			@Override
			public Map<ItemHashEntry, Integer> storedKinds() {
				return warehouse.storedKinds();
			}

			@Override
			public int decreaseCountOf(ItemStack kind, int count) {
				return warehouse.decreaseCountOf(kind, count);
			}

			@Override
			public ItemStack tryAdd(ItemStack stack) {
				return warehouse.tryAdd(stack);
			}
		};
	}

	/* one planned take: an inventory slot (slot >= 0) or a warehouse kind (kind != null), and how many */
	private record Take(int slot, @Nullable ItemStack kind, int count) {}

	/* the inventory slots that may pay: main and hotbar, and the off hand; not armour */
	private static List<Integer> paySlots(Inventory inv) {
		List<Integer> slots = new ArrayList<>();
		for (int i = 0; i < inv.items.size(); i++) {
			slots.add(i);
		}
		slots.add(Inventory.SLOT_OFFHAND);
		return slots;
	}

	/* what is short when paying these items now (empty: all can be paid); nothing is taken */
	public static List<CostItem> missing(Player player, @Nullable Stock stock, List<CostItem> items) {
		return plan(player, stock, items, null);
	}

	/* how many usable items of this cost item the inventory and the stock hold together */
	public static int have(Player player, @Nullable Stock stock, CostItem item) {
		int n = 0;
		Inventory inv = player.getInventory();
		for (int slot : paySlots(inv)) {
			ItemStack stack = inv.getItem(slot);
			if (item.matches(stack)) {
				n += stack.getCount();
			}
		}
		if (stock != null) {
			for (Map.Entry<ItemHashEntry, Integer> e : stock.storedKinds().entrySet()) {
				if (item.matches(e.getKey().getItemStack())) {
					n += e.getValue();
				}
			}
		}
		return n;
	}

	/*
	 * Plans the takes for every item, inventory first, then the warehouse; what is short is returned (empty: all can be
	 * paid). takes, when not null, receives the plan.
	 */
	private static List<CostItem> plan(Player player, @Nullable Stock warehouse, List<CostItem> items, @Nullable List<Take> takes) {
		Inventory inv = player.getInventory();
		Map<Integer, Integer> usedSlot = new HashMap<>();
		Map<ItemHashEntry, Integer> usedKind = new HashMap<>();
		List<CostItem> missing = new ArrayList<>();
		for (CostItem item : items) {
			int need = item.count();
			for (int slot : paySlots(inv)) {
				if (need <= 0) {
					break;
				}
				ItemStack stack = inv.getItem(slot);
				if (!item.matches(stack)) {
					continue;
				}
				int free = stack.getCount() - usedSlot.getOrDefault(slot, 0);
				int n = Math.min(free, need);
				if (n > 0) {
					usedSlot.merge(slot, n, Integer::sum);
					need -= n;
					if (takes != null) {
						takes.add(new Take(slot, null, n));
					}
				}
			}
			if (need > 0 && warehouse != null) {
				for (Map.Entry<ItemHashEntry, Integer> e : warehouse.storedKinds().entrySet()) {
					if (need <= 0) {
						break;
					}
					ItemStack kind = e.getKey().getItemStack();
					if (!item.matches(kind)) {
						continue;
					}
					int free = e.getValue() - usedKind.getOrDefault(e.getKey(), 0);
					int n = Math.min(free, need);
					if (n > 0) {
						usedKind.merge(e.getKey(), n, Integer::sum);
						need -= n;
						if (takes != null) {
							takes.add(new Take(-1, kind.copyWithCount(1), n));
						}
					}
				}
			}
			if (need > 0) {
				missing.add(new CostItem(need, item.item(), item.tag()));
			}
		}
		return missing;
	}

	/*
	 * Takes the items: true when all were paid. false: something was short (at the plan, or a warehouse gave less than
	 * it counted); then everything taken in this call went back (to the inventory, else dropped at the player; to the
	 * warehouse, else dropped).
	 */
	public static boolean pay(Player player, @Nullable Stock warehouse, List<CostItem> items) {
		List<Take> takes = new ArrayList<>();
		if (!plan(player, warehouse, items, takes).isEmpty()) {
			return false;
		}
		Inventory inv = player.getInventory();
		List<ItemStack> fromInventory = new ArrayList<>();
		List<ItemStack> fromWarehouse = new ArrayList<>();
		boolean short_ = false;
		for (Take t : takes) {
			if (t.slot() >= 0) {
				ItemStack taken = inv.removeItem(t.slot(), t.count());
				fromInventory.add(taken);
				if (taken.getCount() < t.count()) {
					short_ = true;
					break;
				}
			} else {
				int given = warehouse.decreaseCountOf(t.kind(), t.count());
				if (given > 0) {
					fromWarehouse.add(t.kind().copyWithCount(given));
				}
				if (given < t.count()) {
					short_ = true;
					break;
				}
			}
		}
		if (short_) {
			//nothing half paid: everything taken in this call goes back
			for (ItemStack s : fromInventory) {
				if (!inv.add(s)) {
					player.drop(s, false);
				}
			}
			for (ItemStack s : fromWarehouse) {
				ItemStack left = warehouse.tryAdd(s);
				if (!left.isEmpty()) {
					player.drop(left, false);
				}
			}
			return false;
		}
		inv.setChanged();
		return true;
	}
}
