package net.shadowmage.ancientwarfare.automation.container;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.shadowmage.ancientwarfare.automation.armoury.ArmourySettings;
import net.minecraft.world.phys.AABB;
import net.shadowmage.ancientwarfare.automation.armoury.ArmouryRules;
import net.shadowmage.ancientwarfare.automation.armoury.ArmouryRules.Status;
import net.shadowmage.ancientwarfare.automation.armoury.TileArmoury;
import net.shadowmage.ancientwarfare.automation.tile.warehouse2.TileWarehouseBase;
import net.shadowmage.ancientwarfare.core.container.ContainerTileBase;
import net.shadowmage.ancientwarfare.npc.entity.NpcPlayerOwned;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/*
 * The armoury screen's Served tab: the owner's NPCs in range and what each lacks. Sent on open and every 40 ticks while
 * open; rowsFor builds the list (GameTests read it).
 */
public class ContainerArmoury extends ContainerTileBase<TileArmoury> {
	public static final int MAX_ROWS = 64;
	private static final int SEND_EVERY = 40;

	public static class Row {
		public int entityId;
		public String customName = "";
		public String typeKey = "";
		public String npcType = "";
		public String npcSubType = "";
		public int tier = 1;
		public Status status = Status.NOT_SERVED;
		public final List<EquipmentSlot> missing = new ArrayList<>();
		public final List<Boolean> inStock = new ArrayList<>();
		/* the class row the armoury serves it by ("" when none): the main hand's singular gear word */
		public String rowClass = "";
		/* NOT_SERVED: why (the hover's line 2) */
		public ArmouryRules.NotServed notServed = ArmouryRules.NotServed.NONE;
		/* an archer: its quiver and capacity (-1: not an archer), below half, and plain arrows in stock */
		public int quiver = -1;
		public int quiverCap;
		public boolean arrowsLow;
		public boolean arrowsInStock;

		public boolean anyInStock() {
			return inStock.contains(true) || arrowsLow && arrowsInStock;
		}

		CompoundTag write() {
			CompoundTag t = new CompoundTag();
			t.putInt("id", entityId);
			t.putString("name", customName);
			t.putString("typeKey", typeKey);
			t.putString("type", npcType);
			t.putString("sub", npcSubType);
			t.putString("class", rowClass);
			t.putInt("tier", tier);
			t.putString("status", status.name());
			t.putString("why", notServed.name());
			ListTag m = new ListTag();
			for (int i = 0; i < missing.size(); i++) {
				CompoundTag e = new CompoundTag();
				e.putString("slot", missing.get(i).getName());
				e.putBoolean("stock", inStock.get(i));
				m.add(e);
			}
			t.put("missing", m);
			if (quiver >= 0) {
				t.putInt("quiver", quiver);
				t.putInt("quiverCap", quiverCap);
				t.putBoolean("arrowsLow", arrowsLow);
				t.putBoolean("arrowsStock", arrowsInStock);
			}
			return t;
		}

		static Row read(CompoundTag t) {
			Row r = new Row();
			r.entityId = t.getInt("id");
			r.customName = t.getString("name");
			r.typeKey = t.getString("typeKey");
			r.npcType = t.getString("type");
			r.npcSubType = t.getString("sub");
			r.rowClass = t.getString("class");
			r.tier = t.getInt("tier");
			try {
				r.status = Status.valueOf(t.getString("status"));
			}
			catch (IllegalArgumentException e) {
				r.status = Status.NOT_SERVED;
			}
			try {
				r.notServed = ArmouryRules.NotServed.valueOf(t.getString("why"));
			}
			catch (IllegalArgumentException e) {
				r.notServed = ArmouryRules.NotServed.NONE;
			}
			ListTag m = t.getList("missing", Tag.TAG_COMPOUND);
			for (int i = 0; i < m.size(); i++) {
				r.missing.add(EquipmentSlot.byName(m.getCompound(i).getString("slot")));
				r.inStock.add(m.getCompound(i).getBoolean("stock"));
			}
			r.quiver = t.contains("quiver") ? t.getInt("quiver") : -1;
			r.quiverCap = t.getInt("quiverCap");
			r.arrowsLow = t.getBoolean("arrowsLow");
			r.arrowsInStock = t.getBoolean("arrowsStock");
			return r;
		}
	}

	/* client: what the server sent */
	public final List<Row> rows = new ArrayList<>();
	public boolean linked;
	public int served;
	public int shortCount;
	/* client: the armoury's settings as the server has them, and the stock wells of each tab */
	public final ArmourySettings settings = new ArmourySettings();
	public final java.util.Map<ArmouryRules.StockKind, ArmouryRules.Stock> stock = new java.util.EnumMap<>(ArmouryRules.StockKind.class);
	private int ticks;

	public ContainerArmoury(Player player, int x, int y, int z) {
		super(player, x, y, z);
		//the player's inventory, shown only in a class's filter view (the screen hides the slots otherwise)
		addPlayerSlots(16, 138, 4);
	}

	/* the order of the list: short first, then armed, not served, own gear; by name within each */
	private static int rank(Status status) {
		return switch (status) {
			case LACKS, UNREACHABLE -> 0;
			case ARMED -> 1;
			case NOT_SERVED -> 2;
			case OWN_GEAR -> 3;
		};
	}

	/* the owner's NPCs in range and their state, at most MAX_ROWS; empty when the armoury is not linked */
	public static List<Row> rowsFor(TileArmoury armoury) {
		List<Row> rows = new ArrayList<>();
		Optional<TileWarehouseBase> warehouse = armoury.warehouse();
		if (warehouse.isEmpty() || armoury.getLevel() == null) {
			return rows;
		}
		int range = armoury.getSettings().range;
		long now = armoury.getLevel().getGameTime();
		List<NpcPlayerOwned> npcs = armoury.getLevel().getEntitiesOfClass(NpcPlayerOwned.class, new AABB(armoury.getBlockPos()).inflate(range),
				n -> n.isAlive() && ArmouryRules.ownedBy(armoury, n) && ArmouryRules.inRange(armoury, n));
		for (NpcPlayerOwned npc : npcs) {
			Row row = new Row();
			row.entityId = npc.getId();
			row.customName = npc.hasCustomName() && npc.getCustomName() != null ? npc.getCustomName().getString() : "";
			row.typeKey = npc.getJobNameKey(); //a recruit shows its kind (Knight), others their class
			row.npcType = npc.getNpcType();
			row.npcSubType = npc.getNpcSubType();
			row.tier = npc.getTier();
			String c = ArmouryRules.rowClass(npc);
			row.rowClass = c == null ? "" : c;
			row.notServed = ArmouryRules.whyNotServed(armoury.getSettings(), npc);
			if (row.notServed != ArmouryRules.NotServed.NONE) {
				row.status = Status.NOT_SERVED;
			} else if (!npc.getUseArmoury()) {
				row.status = Status.OWN_GEAR;
			} else {
				int skip = ArmouryRules.skipWornAt(npc);
				for (EquipmentSlot slot : ArmouryRules.neededSlots(armoury.getSettings(), npc)) {
					row.missing.add(slot);
					row.inStock.add(ArmouryRules.best(armoury, warehouse.get(), c, npc.getNpcType(), slot, skip) != null);
				}
				if (npc instanceof net.shadowmage.ancientwarfare.npc.entity.NpcCombat archer && net.shadowmage.ancientwarfare.npc.entity.ArcherAmmo.isArcher(archer)) {
					row.quiver = archer.getQuiver();
					row.quiverCap = archer.getQuiverCapacity();
					row.arrowsLow = ArmouryRules.quiverLow(npc);
					row.arrowsInStock = ArmouryRules.plainArrows(warehouse.get()) > 0;
				}
				boolean unreachable = npc.armouryUnreachable && npc.armouryCooldownUntil >= 0 && now < npc.armouryCooldownUntil;
				row.status = row.missing.isEmpty() && !row.arrowsLow ? Status.ARMED : unreachable ? Status.UNREACHABLE : Status.LACKS;
			}
			rows.add(row);
		}
		rows.sort(Comparator.comparingInt((Row r) -> rank(r.status)).thenComparing(r -> r.customName.isEmpty() ? r.typeKey : r.customName));
		return rows.size() > MAX_ROWS ? new ArrayList<>(rows.subList(0, MAX_ROWS)) : rows;
	}

	/* the settings and the stock wells (the Combat, Workers and Settings tabs) */
	public static CompoundTag settingsFor(TileArmoury armoury) {
		CompoundTag tag = new CompoundTag();
		tag.put("settings", armoury.getSettings().save());
		ListTag wells = new ListTag();
		armoury.warehouse().ifPresent(w -> {
			for (ArmouryRules.StockKind kind : ArmouryRules.StockKind.values()) {
				ArmouryRules.Stock stock = ArmouryRules.stock(w, kind);
				CompoundTag e = new CompoundTag();
				e.putString("kind", kind.name());
				e.putInt("count", stock.count());
				e.put("item", net.shadowmage.ancientwarfare.core.util.NBTHelper.writeItemStack(stock.best()));
				wells.add(e);
			}
		});
		tag.put("stock", wells);
		return tag;
	}

	public static CompoundTag dataFor(TileArmoury armoury) {
		CompoundTag tag = new CompoundTag();
		tag.putBoolean("linked", armoury.isLinked());
		List<Row> rows = rowsFor(armoury);
		ListTag list = new ListTag();
		int served = 0;
		int lacking = 0;
		for (Row r : rows) {
			list.add(r.write());
			if (r.status == Status.ARMED || r.status == Status.LACKS || r.status == Status.UNREACHABLE) {
				served++;
			}
			if (r.status == Status.LACKS || r.status == Status.UNREACHABLE) {
				lacking++;
			}
		}
		tag.put("rows", list);
		tag.putInt("served", served);
		tag.putInt("short", lacking);
		return tag;
	}

	@Override
	public void sendInitData() {
		CompoundTag tag = dataFor(tileEntity);
		tag.merge(settingsFor(tileEntity));
		sendDataToClient(tag);
	}

	@Override
	public ItemStack transferStackInSlot(Player player, int slotClickedIndex) {
		return ItemStack.EMPTY; //the filter view's slots hold nothing of the armoury: no shift-click target
	}

	@Override
	public void detectAndSendChanges() {
		super.detectAndSendChanges();
		if (!player.level().isClientSide && ++ticks % SEND_EVERY == 0) {
			sendInitData();
		}
	}

	/* client: a settings change to the server (applied here at once; the server's answer replaces it) */
	public void sendSetting(CompoundTag change) {
		applySetting(settings, change);
		sendDataToServer(change);
	}

	/*
	 * One settings change: {set: "handOut", group, value}, {set: "gear", class, kind, value}, {set: "mainMode" /
	 * "armourMode", class, value}, {set: "filterSlot", class, list: "main" | "armour", index, item}, {set: "range" /
	 * "tier", value}, {set: "renamed", value}. Values are clamped; an unknown class or a change the rules forbid (a shield
	 * for an archer or a worker, a non-armour item in an armour list) is refused. true: applied.
	 */
	public static boolean applySetting(ArmourySettings settings, CompoundTag change) {
		String what = change.getString("set");
		ArmourySettings.ClassRow row = change.contains("class") ? settings.row(change.getString("class")) : null;
		switch (what) {
			case "handOut" -> {
				if ("COMBAT".equals(change.getString("group"))) {
					settings.handOutCombat = change.getBoolean("value");
				} else if ("WORKERS".equals(change.getString("group"))) {
					settings.handOutWorkers = change.getBoolean("value");
				} else {
					return false;
				}
			}
			case "gear" -> {
				if (row == null) {
					return false;
				}
				boolean value = change.getBoolean("value");
				switch (change.getString("kind")) {
					case "MAIN" -> row.main = value;
					case "SHIELD" -> {
						String c = change.getString("class");
						if (!java.util.List.of("soldier", "medic", "commander").contains(c)) {
							return false;
						}
						row.shield = value;
					}
					case "ARMOUR" -> row.armourMode = !value ? ArmourySettings.ArmourFilter.NONE
							: row.armourList.stream().anyMatch(st -> !st.isEmpty()) ? ArmourySettings.ArmourFilter.THESE : ArmourySettings.ArmourFilter.ANY;
					default -> {
						return false;
					}
				}
			}
			case "mainMode" -> {
				if (row == null) {
					return false;
				}
				row.mainMode = "ONLY".equals(change.getString("value")) ? ArmourySettings.FilterMode.ONLY : ArmourySettings.FilterMode.ANY;
			}
			case "armourMode" -> {
				if (row == null) {
					return false;
				}
				String v = change.getString("value");
				row.armourMode = "THESE".equals(v) ? ArmourySettings.ArmourFilter.THESE : "NONE".equals(v) ? ArmourySettings.ArmourFilter.NONE : ArmourySettings.ArmourFilter.ANY;
			}
			case "filterSlot" -> {
				int index = change.getInt("index");
				if (row == null || index < 0 || index >= ArmourySettings.FILTER_SLOTS) {
					return false;
				}
				boolean armour = "armour".equals(change.getString("list"));
				ItemStack item = net.shadowmage.ancientwarfare.core.util.NBTHelper.readItemStack(change.getCompound("item"));
				if (armour && !item.isEmpty() && !(item.getItem() instanceof net.minecraft.world.item.ArmorItem)) {
					return false;
				}
				java.util.List<ItemStack> list = armour ? row.armourList : row.mainList;
				while (list.size() < ArmourySettings.FILTER_SLOTS) {
					list.add(ItemStack.EMPTY);
				}
				list.set(index, item.isEmpty() ? ItemStack.EMPTY : item.copyWithCount(1));
			}
			case "range" -> settings.range = ArmourySettings.clampRange(change.getInt("value"));
			case "tier" -> settings.lowestTier = ArmourySettings.clampTier(change.getInt("value"));
			case "renamed" -> settings.handOutRenamed = change.getBoolean("value");
			case "takesWorn" -> settings.takesWorn = change.getBoolean("value");
			case "upgrades" -> settings.upgrades = change.getBoolean("value");
			case "special" -> settings.handOutSpecial = change.getBoolean("value");
			case "wornAt" -> settings.wornAt = ArmourySettings.clampWornAt(change.getInt("value"));
			default -> {
				return false;
			}
		}
		return true;
	}

	@Override
	public void handlePacketData(CompoundTag tag) {
		if (!player.level().isClientSide && tag.contains("set")) {
			//only who may command the armoury (owner or team); the screen gets the server's settings back either way
			boolean upgradesBefore = tileEntity.getSettings().upgrades;
			if (tileEntity.mayCommand(player) && applySetting(tileEntity.getSettings(), tag)) {
				tileEntity.setChanged();
				tileEntity.forgetBest(); //the screen's own lists, sent below in this tick, see the new setting
				if (!upgradesBefore && tileEntity.getSettings().upgrades) {
					tileEntity.upgradesSwitchedOn();
				}
			}
			sendInitData();
			return;
		}
		if (player.level().isClientSide && tag.contains("settings")) {
			settings.load(tag.getCompound("settings"));
			stock.clear();
			ListTag wells = tag.getList("stock", Tag.TAG_COMPOUND);
			for (int i = 0; i < wells.size(); i++) {
				CompoundTag e = wells.getCompound(i);
				try {
					ArmouryRules.StockKind kind = ArmouryRules.StockKind.valueOf(e.getString("kind"));
					stock.put(kind, new ArmouryRules.Stock(kind, net.shadowmage.ancientwarfare.core.util.NBTHelper.readItemStack(e.getCompound("item")), e.getInt("count")));
				}
				catch (IllegalArgumentException ignored) {
					//a kind this client does not know
				}
			}
		}
		if (player.level().isClientSide && tag.contains("rows")) {
			linked = tag.getBoolean("linked");
			served = tag.getInt("served");
			shortCount = tag.getInt("short");
			rows.clear();
			ListTag list = tag.getList("rows", Tag.TAG_COMPOUND);
			for (int i = 0; i < list.size(); i++) {
				rows.add(Row.read(list.getCompound(i)));
			}
			refreshGui();
		}
	}
}
