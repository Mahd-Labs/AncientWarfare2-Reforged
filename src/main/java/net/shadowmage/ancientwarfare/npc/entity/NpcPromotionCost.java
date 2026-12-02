package net.shadowmage.ancientwarfare.npc.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.automation.armoury.TileArmoury;
import net.shadowmage.ancientwarfare.automation.tile.warehouse2.TileWarehouseBase;
import net.shadowmage.ancientwarfare.core.inventory.ItemHashEntry;
import net.shadowmage.ancientwarfare.npc.config.AWNPCStatics;
import net.shadowmage.ancientwarfare.npc.container.ContainerNpcInventory;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/*
 * What a promotion costs and paying it (the Promote button, server side; NpcTiers.promoteBy).
 * - Tier t costs promotion_xp_levels[t - 2] of the clicking player's XP levels and the items of promotion_items_tier<t>
 *   for the NPC's class (its class word; a legacy NPC's from its hand; else the "*" entry). 0 and no items: free.
 * - Items: undamaged, unenchanted, not renamed (the player's own gear is never taken), from the player's inventory (main,
 *   hotbar, off hand; not armour) first, then, with promotion_pay_from = inventory_then_warehouse, from the warehouse of
 *   the nearest armoury that serves the NPC (ContainerNpcInventory.armouryServing).
 * - Nothing is taken unless everything can be paid; a warehouse that gives less than counted gets everything back.
 * - Any creative player promotes for free; in survival only the owner may promote. Nothing is taken from the NPC.
 * - Entries are parsed when first needed after a config load (item ids need the registries): a bad entry, unknown class,
 *   unknown item id, count out of 1..64 or a second entry for a class is skipped with one WARN line; an unknown tag is
 *   kept (a later mod may fill it) and simply can't be paid.
 */
public final class NpcPromotionCost {
	public static final String ANY = "*";

	private NpcPromotionCost() {}

	/* one cost item: an item or a tag, and how many */
	public record CostItem(int count, @Nullable Item item, @Nullable TagKey<Item> tag) {
		public boolean matches(ItemStack stack) {
			return usable(stack) && (item != null ? stack.is(item) : stack.is(tag));
		}

		/* what the screen names: the item, or the tag's first item; EMPTY for a tag nothing is in */
		public ItemStack shown() {
			if (item != null) {
				return new ItemStack(item, count);
			}
			return BuiltInRegistries.ITEM.getTag(tag).flatMap(set -> set.stream().findFirst()).map(h -> new ItemStack(h.value(), count)).orElse(ItemStack.EMPTY);
		}

		public String id() {
			return item != null ? BuiltInRegistries.ITEM.getKey(item).toString() : "#" + tag.location();
		}
	}

	/* a stack that may be paid with: undamaged, unenchanted, not renamed */
	public static boolean usable(ItemStack stack) {
		return !stack.isEmpty() && stack.getDamageValue() == 0 && !stack.isEnchanted() && !stack.has(DataComponents.CUSTOM_NAME);
	}

	/* ---------------------------------------------------------------- config */

	private static final Map<Integer, Map<String, List<CostItem>>> PARSED = new HashMap<>();
	private static final Map<Integer, List<String>> PARSED_FROM = new HashMap<>();

	/* after a config load or reload */
	public static void forgetParsed() {
		synchronized (PARSED) {
			PARSED.clear();
			PARSED_FROM.clear();
		}
	}

	private static List<String> rawFor(int tier) {
		return switch (tier) {
			case 2 -> AWNPCStatics.promotionItemsTier2;
			case 3 -> AWNPCStatics.promotionItemsTier3;
			case 4 -> AWNPCStatics.promotionItemsTier4;
			default -> List.of();
		};
	}

	/* the item entries of a tier, by class word ("*" for every other NPC) */
	public static Map<String, List<CostItem>> entries(int tier) {
		List<String> raw = rawFor(tier);
		synchronized (PARSED) {
			if (PARSED_FROM.get(tier) != raw) {
				PARSED.put(tier, parse(raw, "promotion_items_tier" + tier));
				PARSED_FROM.put(tier, raw);
			}
			return PARSED.get(tier);
		}
	}

	/* parses one list; skipped parts are logged once each */
	public static Map<String, List<CostItem>> parse(List<String> raw, String key) {
		return parse(raw, key, cls -> ANY.equals(cls) || NpcClasses.COMBAT_CLASSES.contains(cls) || NpcClasses.WORKER_CLASSES.contains(cls), "class", Integer.MAX_VALUE);
	}

	/* parses one list whose entry words (wordName in warnings) pass allowed, with at most maxKinds item kinds per entry; skipped parts are logged once each */
	public static Map<String, List<CostItem>> parse(List<String> raw, String key, java.util.function.Predicate<String> allowed, String wordName, int maxKinds) {
		return parse(raw, key, allowed, wordName, maxKinds, false);
	}

	/*
	 * The same; wholeEntry: an entry with any bad item part is dropped as a whole with one warning (its word then has no
	 * entry, so a caller with defaults uses the default), instead of keeping the good parts
	 */
	public static Map<String, List<CostItem>> parse(List<String> raw, String key, java.util.function.Predicate<String> allowed, String wordName, int maxKinds,
			boolean wholeEntry) {
		Map<String, List<CostItem>> out = new LinkedHashMap<>();
		for (String entry : raw) {
			int eq = entry.indexOf('=');
			if (eq <= 0) {
				warn(key, entry, "not <class>=<items>");
				continue;
			}
			String cls = entry.substring(0, eq).trim();
			if (!allowed.test(cls)) {
				warn(key, entry, "unknown " + wordName + " " + cls);
				continue;
			}
			if (out.containsKey(cls)) {
				warn(key, entry, "a second entry for " + cls);
				continue;
			}
			List<CostItem> items = new ArrayList<>();
			String bad = null;
			for (String part : entry.substring(eq + 1).split(",")) {
				CostItem item = parseItem(part.trim());
				if (item == null) {
					if (wholeEntry) {
						bad = part.trim();
						break;
					}
					warn(key, entry, "skipped item \"" + part.trim() + "\"");
				} else {
					items.add(item);
				}
			}
			if (bad != null) {
				warn(key, entry, "bad item \"" + bad + "\", the entry is dropped");
				continue;
			}
			if (items.isEmpty()) {
				warn(key, entry, "no usable item, the entry is dropped");
				continue;
			}
			if (items.size() > maxKinds) {
				warn(key, entry, "more than " + maxKinds + " item kinds, the entry is dropped");
				continue;
			}
			out.put(cls, List.copyOf(items));
		}
		return out;
	}

	@Nullable
	private static CostItem parseItem(String part) {
		if (part.isEmpty()) {
			return null;
		}
		int count = 1;
		int star = part.indexOf('*');
		String id = part;
		if (star >= 0) {
			try {
				count = Integer.parseInt(part.substring(0, star).trim());
			} catch (NumberFormatException e) {
				return null;
			}
			id = part.substring(star + 1).trim();
		}
		if (count < 1 || count > 64) {
			return null;
		}
		if (id.startsWith("#")) {
			ResourceLocation rl = ResourceLocation.tryParse(id.substring(1));
			return rl == null ? null : new CostItem(count, null, TagKey.create(Registries.ITEM, rl));
		}
		ResourceLocation rl = ResourceLocation.tryParse(id);
		if (rl == null || !BuiltInRegistries.ITEM.containsKey(rl)) {
			return null;
		}
		Item item = BuiltInRegistries.ITEM.get(rl);
		return item == Items.AIR ? null : new CostItem(count, item, null);
	}

	private static void warn(String key, String entry, String why) {
		AncientWarfare.LOG.warn("[{}] config {}: entry \"{}\": {}", AncientWarfare.MOD_ID, key, entry, why);
	}

	public static int levelsFor(int tier) {
		int index = tier - 2;
		List<Integer> levels = AWNPCStatics.promotionXpLevels;
		return index >= 0 && index < levels.size() ? Math.max(0, levels.get(index)) : 0;
	}

	/* the class word an entry is chosen by: its class, or a legacy NPC's from its hand; "" for none */
	public static String classWord(NpcBase npc) {
		String c = npc.getNpcClass();
		return c.isEmpty() ? NpcClasses.classOf(npc.getMainHandItem(), npc.getNpcType()) : c;
	}

	public static List<CostItem> itemsFor(NpcBase npc, int tier) {
		Map<String, List<CostItem>> e = entries(tier);
		List<CostItem> items = e.get(classWord(npc));
		if (items == null) {
			items = e.get(ANY);
		}
		return items == null ? List.of() : items;
	}

	/* ---------------------------------------------------------------- the quote */

	public enum Refusal {NONE, OWNER, MAX, LEVEL, XP, ITEMS}

	/*
	 * What a click would do now. free: a creative player, or a tier with no cost; warehouse: the stock that may pay (null:
	 * inventory only); missing: the items short, as stacks with the missing count (a tag nobody fills: EMPTY with the count
	 * in missingIds)
	 */
	public record Quote(int tier, int levels, List<CostItem> items, boolean free, boolean creative, @Nullable TileWarehouseBase warehouse,
			Refusal refusal, List<CostItem> missing, int playerLevels) {
		public boolean payable() {
			return refusal == Refusal.NONE;
		}
	}

	public static boolean mayPromote(NpcBase npc, Player player) {
		return NpcTiers.isOwner(npc, player) || player.isCreative();
	}

	@Nullable
	public static TileWarehouseBase payingWarehouse(NpcBase npc) {
		if (!"inventory_then_warehouse".equals(AWNPCStatics.promotionPayFrom) || !(npc instanceof NpcPlayerOwned owned)) {
			return null;
		}
		BlockPos at = ContainerNpcInventory.armouryServing(owned);
		if (at != null && npc.level().getBlockEntity(at) instanceof TileArmoury armoury) {
			return armoury.warehouse().orElse(null);
		}
		return null;
	}

	public static Quote quote(NpcBase npc, Player player) {
		int tier = npc.getTier() + 1;
		boolean creative = player.isCreative();
		int levels = levelsFor(tier);
		List<CostItem> items = itemsFor(npc, tier);
		boolean free = creative || levels <= 0 && items.isEmpty();
		TileWarehouseBase warehouse = free ? null : payingWarehouse(npc);
		Refusal refusal;
		List<CostItem> missing = List.of();
		if (!mayPromote(npc, player)) {
			refusal = Refusal.OWNER;
		} else if (npc.getTier() >= NpcTiers.MAX_PROMOTION_TIER) {
			refusal = Refusal.MAX;
		} else if (!NpcTiers.isPromotionOffered(npc)) {
			refusal = Refusal.LEVEL;
		} else if (free) {
			refusal = Refusal.NONE;
		} else if (player.experienceLevel < levels) {
			refusal = Refusal.XP;
		} else {
			missing = ItemPayer.missing(player, ItemPayer.of(warehouse), items);
			refusal = missing.isEmpty() ? Refusal.NONE : Refusal.ITEMS;
		}
		return new Quote(tier, levels, items, free, creative, warehouse, refusal, missing, player.experienceLevel);
	}

	/*
	 * The click: checks, takes the cost (items, then XP) and promotes. Returns the refusal (NONE: promoted). Nothing is
	 * taken unless everything is paid.
	 */
	public static Refusal promoteBy(NpcBase npc, Player player) {
		if (npc.level().isClientSide || !(npc instanceof NpcPlayerOwned)) {
			return Refusal.OWNER;
		}
		Quote q = quote(npc, player);
		if (!q.payable()) {
			return q.refusal();
		}
		if (q.free()) {
			NpcTiers.promote(npc);
			return Refusal.NONE;
		}
		//items through the shared payer (inventory, then the warehouse; nothing half paid)
		if (!ItemPayer.pay(player, ItemPayer.of(q.warehouse()), q.items())) {
			return Refusal.ITEMS;
		}
		if (q.levels() > 0) {
			player.giveExperienceLevels(-q.levels());
		}
		NpcTiers.promote(npc);
		return Refusal.NONE;
	}

	/* ---------------------------------------------------------------- screen data */

	/* the quote for the NPC screen's init data (the client decides nothing: it shows these) */
	public static void write(Quote q, CompoundTag tag) {
		tag.putInt("promoteLevels", q.levels());
		tag.put("promoteItems", itemsTag(q.items()));
		tag.putBoolean("promoteCanPay", q.payable());
		tag.put("promoteMissing", itemsTag(q.missing()));
		tag.putBoolean("promoteFromWarehouse", q.warehouse() != null);
		tag.putBoolean("promoteFree", q.free());
		tag.putBoolean("promoteCreative", q.creative());
		tag.putString("promoteRefusal", q.refusal().name());
		tag.putInt("promotePlayerLevels", q.playerLevels());
	}

	public static ListTag itemsTag(List<CostItem> items) {
		ListTag list = new ListTag();
		for (CostItem item : items) {
			CompoundTag t = new CompoundTag();
			t.putInt("count", item.count());
			ItemStack shown = item.shown();
			t.putString("item", shown.isEmpty() ? "" : BuiltInRegistries.ITEM.getKey(shown.getItem()).toString());
			t.putString("id", item.id());
			list.add(t);
		}
		return list;
	}
}
