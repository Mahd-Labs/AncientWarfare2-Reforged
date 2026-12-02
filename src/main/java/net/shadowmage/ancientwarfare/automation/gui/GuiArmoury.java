package net.shadowmage.ancientwarfare.automation.gui;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.shadowmage.ancientwarfare.automation.armoury.ArmouryRules;
import net.shadowmage.ancientwarfare.automation.armoury.ArmouryRules.Status;
import net.shadowmage.ancientwarfare.automation.armoury.ArmourySettings;
import net.shadowmage.ancientwarfare.automation.container.ContainerArmoury;
import net.shadowmage.ancientwarfare.core.container.ContainerBase;
import net.shadowmage.ancientwarfare.core.gui.GuiContainerBase;
import net.shadowmage.ancientwarfare.core.gui.elements.Stepper;
import net.shadowmage.ancientwarfare.core.gui.kit.GhostSlot;
import net.shadowmage.ancientwarfare.core.gui.kit.Kit;
import net.shadowmage.ancientwarfare.core.gui.kit.Painter;
import net.shadowmage.ancientwarfare.core.gui.kit.RowScroll;
import net.shadowmage.ancientwarfare.core.gui.kit.StatusStrip;
import net.shadowmage.ancientwarfare.core.gui.kit.StripText;
import net.shadowmage.ancientwarfare.core.gui.kit.Tile;
import net.shadowmage.ancientwarfare.core.gui.theme.Theme;
import net.shadowmage.ancientwarfare.core.init.AWCoreItems;
import net.shadowmage.ancientwarfare.npc.entity.NpcClasses;
import net.shadowmage.ancientwarfare.npc.init.AWNPCItems;
import net.shadowmage.ancientwarfare.npc.item.ItemNpcSpawner;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/*
 * The armoury screen (crop farm frame, 192 x 240) with four tabs: Combat and Workers (Hand out, Armour, one row per class
 * with its gear tiles and filter, the stock wells), Served (W2's list), Settings (range, lowest tier, renamed items). A
 * class's Filter tile opens its filter view in place of the tab, with the player's inventory to pick items from.
 */
public class GuiArmoury extends GuiContainerBase<ContainerArmoury> {
	private static final int W = 192;
	private static final int H = 240;
	private static final int STRIP_Y = 216;
	private static final int ROW_Y = 30;
	private static final int ROW_H = 16;
	private static final int ROWS = 11;

	enum Tab {COMBAT, WORKERS, SERVED, SETTINGS}

	private Tab tab = Tab.COMBAT;
	/* the showcase (GUI pass) opens a given tab or filter view once: set before the screen opens */
	public static String showcaseView = "";
	/* the class whose filter view is open, or null */
	@Nullable
	private String filterClass;
	private final Tile[] tabs = new Tile[4];
	/* the rows' shield tiles: not drawn on the Workers tab */
	private final Tile[] shieldTiles = new Tile[4];
	private RowScroll scroll;
	/* the widgets of each view, shown only while it is open */
	private final List<AbstractWidget> classWidgets = new ArrayList<>();
	private final List<AbstractWidget> filterWidgets = new ArrayList<>();
	private final List<AbstractWidget> settingsWidgets = new ArrayList<>();
	private final List<AbstractWidget> servedWidgets = new ArrayList<>();

	public GuiArmoury(ContainerBase container) {
		super(container);
		this.imageWidth = W;
		this.imageHeight = H;
	}

	@Override
	protected Theme.Set themeSet() {
		return Theme.relaid();
	}

	private ArmourySettings settings() {
		return getContainer().settings;
	}

	private List<String> classes() {
		return tab == Tab.WORKERS ? NpcClasses.WORKER_CLASSES : NpcClasses.COMBAT_CLASSES;
	}

	private String npcType() {
		return tab == Tab.WORKERS ? NpcClasses.WORKER : NpcClasses.COMBAT;
	}

	private static String typeOf(String npcClass) {
		return NpcClasses.WORKER_CLASSES.contains(npcClass) ? NpcClasses.WORKER : NpcClasses.COMBAT;
	}

	private ArmourySettings.Group group() {
		return tab == Tab.WORKERS ? ArmourySettings.Group.WORKERS : ArmourySettings.Group.COMBAT;
	}

	@Nullable
	private ArmourySettings.ClassRow row(int i) {
		List<String> c = classes();
		return i < c.size() ? settings().row(c.get(i)) : null;
	}

	private void send(CompoundTag change) {
		getContainer().sendSetting(change);
	}

	private static CompoundTag change(String what) {
		CompoundTag t = new CompoundTag();
		t.putString("set", what);
		return t;
	}

	/* the class gear's iron item (the gear tile's icon and the filter view's main row) */
	private static ItemStack gearIcon(String npcClass) {
		return switch (npcClass) {
			case "archer" -> new ItemStack(Items.BOW);
			case "medic", "lumberjack" -> new ItemStack(Items.IRON_AXE);
			case "commander" -> new ItemStack(AWNPCItems.IRON_COMMAND_BATON.get());
			case "farmer" -> new ItemStack(Items.IRON_HOE);
			case "miner" -> new ItemStack(Items.IRON_PICKAXE);
			case "craftsman" -> new ItemStack(AWCoreItems.IRON_HAMMER.get());
			default -> new ItemStack(Items.IRON_SWORD);
		};
	}

	private static ItemStack kindIcon(ArmouryRules.StockKind kind) {
		return switch (kind) {
			case SHIELD -> new ItemStack(Items.SHIELD);
			case HELMET -> new ItemStack(Items.IRON_HELMET);
			case CHEST -> new ItemStack(Items.IRON_CHESTPLATE);
			case LEGS -> new ItemStack(Items.IRON_LEGGINGS);
			case BOOTS -> new ItemStack(Items.IRON_BOOTS);
			default -> gearIcon(kind.npcClass);
		};
	}

	private static Component className(String npcClass) {
		return Component.translatable(NpcClasses.nameKey(typeOf(npcClass), npcClass));
	}

	private <T extends AbstractWidget> T add(List<AbstractWidget> view, T widget, int x, int y) {
		addVanillaWidget(widget, x, y);
		view.add(widget);
		return widget;
	}

	@Override
	public void initElements() {
		addGuiElement(new Painter(this::paint));
		ItemStack[] icons = {new ItemStack(Items.IRON_SWORD), new ItemStack(Items.IRON_PICKAXE), ItemNpcSpawner.getStackForNpcType("combat", "soldier"),
				new ItemStack(Items.WRITABLE_BOOK)};
		String[] strips = {"guistrings.armoury.tab.combat", "guistrings.armoury.tab.workers", "guistrings.armoury.tab.served", "guistrings.armoury.tab.settings"};
		for (int i = 0; i < 4; i++) {
			Tab t = Tab.values()[i];
			tabs[i] = new Tile(WorksiteTabs.tabWidth(4), 20, Component.translatable(strips[i]), b -> open(t, null))
					.icon(icons[i]).iconOnly().selected(() -> tab == t)
					.strip(() -> StripText.of(Component.translatable(strips[t.ordinal()]), null));
			addVanillaWidget(tabs[i], WorksiteTabs.tabX(i, 4), 4);
		}
		initClassView();
		initFilterView();
		initSettingsView();
		scroll = add(servedWidgets, new RowScroll(ROWS * ROW_H, ROWS, () -> getContainer().rows.size()), 186, ROW_Y);
		statusStrip = new StatusStrip(1, STRIP_Y, W - 2).idle(this::idleStrip);
		if (!showcaseView.isEmpty()) {
			String view = showcaseView;
			showcaseView = "";
			if (view.startsWith("filter:")) {
				String c = view.substring("filter:".length());
				tab = NpcClasses.WORKER_CLASSES.contains(c) ? Tab.WORKERS : Tab.COMBAT;
				filterClass = c;
			} else {
				tab = Tab.valueOf(view);
			}
		}
		open(tab, filterClass);
	}

	/* the Combat or Workers tab: Hand out, Armour, four class rows (gear tiles and Filter) */
	private void initClassView() {
		add(classWidgets, new Tile(76, 14, Component.empty(), b -> {
			CompoundTag c = change("handOut");
			c.putString("group", group().name());
			c.putBoolean("value", !settings().handOut(group()));
			send(c);
		}).text(() -> Component.translatable(settings().handOut(group()) ? "guistrings.armoury.hand_on" : "guistrings.armoury.hand_off"))
				.selected(() -> settings().handOut(group()))
				.strip(() -> StripText.of(Component.translatable(settings().handOut(group()) ? "guistrings.armoury.s.hand_on" : "guistrings.armoury.s.hand_off"),
						Component.translatable("guistrings.armoury.s.hand2"))), 8, 30);
		add(classWidgets, new Tile(96, 14, Component.empty(), b -> {
			boolean anyOff = classes().stream().anyMatch(c -> !settings().row(c).armour());
			for (String c : classes()) {
				CompoundTag t = change("gear");
				t.putString("class", c);
				t.putString("kind", "ARMOUR");
				t.putBoolean("value", anyOff);
				send(t);
			}
		}).text(() -> Component.translatable(allArmour() ? "guistrings.armoury.armour_on"
				: classes().stream().noneMatch(c -> settings().row(c).armour()) ? "guistrings.armoury.armour_off" : "guistrings.armoury.armour_mixed"))
				.selected(this::allArmour)
				.strip(() -> StripText.of(Component.translatable("guistrings.armoury.s.armour"), Component.translatable("guistrings.armoury.s.gear2"))), 88, 30);
		for (int i = 0; i < 4; i++) {
			int index = i;
			int y = 60 + 20 * i;
			String[] kinds = {"MAIN", "SHIELD", "ARMOUR"};
			int[] xs = {104, 123, 142};
			for (int k = 0; k < 3; k++) {
				String kind = kinds[k];
				Tile gear = new Tile(18, 18, Component.empty(), b -> {
					String c = classes().get(index);
					if (!editable(c, kind)) {
						return;
					}
					CompoundTag t = change("gear");
					t.putString("class", c);
					t.putString("kind", kind);
					t.putBoolean("value", !gearOn(c, kind));
					send(t);
				}).icon(() -> kindIconFor(classes().get(index), kind)).iconOnly()
						.selected(() -> gearOn(classes().get(index), kind))
						.greyed(() -> "SHIELD".equals(kind) && "archer".equals(classes().get(index)) ? Component.translatable("guistrings.armoury.s.gear_shield_bow") : null)
						.strip(() -> gearStrip(classes().get(index), kind));
				add(classWidgets, gear, xs[k], y);
				if (k == 1) {
					shieldTiles[i] = gear;
				}
			}
			add(classWidgets, new Tile(20, 18, Component.translatable("guistrings.armoury.s.filter", Component.empty()), b -> open(tab, classes().get(index)))
					.icon(new ItemStack(Items.HOPPER)).iconOnly()
					.strip(() -> StripText.of(Component.translatable("guistrings.armoury.s.filter", className(classes().get(index))), Component.translatable("guistrings.armoury.s.filter2"))), 164, y);
		}
	}

	private boolean allArmour() {
		return classes().stream().allMatch(c -> settings().row(c).armour());
	}

	/* the archer's shield tile is drawn off and not clickable; workers have no shield tile */
	private boolean editable(String c, String kind) {
		return !"SHIELD".equals(kind) || List.of("soldier", "medic", "commander").contains(c);
	}

	private boolean gearOn(String c, String kind) {
		ArmourySettings.ClassRow row = settings().row(c);
		return switch (kind) {
			case "MAIN" -> row.main;
			case "SHIELD" -> row.shield;
			default -> row.armour();
		};
	}

	private ItemStack kindIconFor(String c, String kind) {
		return switch (kind) {
			case "MAIN" -> gearIcon(c);
			case "SHIELD" -> new ItemStack(Items.SHIELD);
			default -> new ItemStack(Items.IRON_HELMET);
		};
	}

	private StripText gearStrip(String c, String kind) {
		if ("SHIELD".equals(kind) && "archer".equals(c)) {
			return StripText.refused(Component.translatable("guistrings.armoury.s.gear_shield_bow"), null);
		}
		String word = switch (kind) {
			case "MAIN" -> NpcClasses.gear1Key(c);
			case "SHIELD" -> "guistrings.npc.gear1.shield";
			default -> "guistrings.npc.gear1.armour";
		};
		//with Hand out off the tile keeps its own state; line 2 says nothing is given now
		Component line2 = settings().handOut(group()) ? Component.translatable("guistrings.armoury.s.gear2")
				: Component.translatable("guistrings.armoury.s.gear_handoff").withColor(Theme.Colour.KIT_REFUSE.get() & 0xFFFFFF);
		return StripText.of(Component.translatable(gearOn(c, kind) ? "guistrings.armoury.s.gear_on" : "guistrings.armoury.s.gear_off", Component.translatable(word)), line2);
	}

	/* the filter view of filterClass: Back, the main row (Any / Only these and 9 slots), the armour row and its 9 slots */
	private void initFilterView() {
		add(filterWidgets, new Tile(60, 14, Component.translatable("guistrings.armoury.back"), b -> open(tab, null)), 8, 30);
		add(filterWidgets, modeTile(56, "guistrings.armoury.f_any", "mainMode", "ANY"), 64, 49);
		add(filterWidgets, modeTile(60, "guistrings.armoury.f_only", "mainMode", "ONLY"), 124, 49);
		add(filterWidgets, modeTile(34, "guistrings.armoury.f_any", "armourMode", "ANY"), 64, 91);
		add(filterWidgets, modeTile(44, "guistrings.armoury.f_these", "armourMode", "THESE"), 100, 91);
		add(filterWidgets, modeTile(38, "guistrings.armoury.f_none", "armourMode", "NONE"), 146, 91);
		for (int k = 0; k < ArmourySettings.FILTER_SLOTS; k++) {
			add(filterWidgets, ghost("main", k), 16 + 18 * k, 68);
			add(filterWidgets, ghost("armour", k), 16 + 18 * k, 110);
		}
	}

	private Tile modeTile(int w, String key, String what, String value) {
		return new Tile(w, 14, Component.translatable(key), b -> {
			if (filterClass != null) {
				CompoundTag t = change(what);
				t.putString("class", filterClass);
				t.putString("value", value);
				send(t);
			}
		}).selected(() -> value.equals(mode(what))).strip(() -> modeStrip(value));
	}

	@Nullable
	private String mode(String what) {
		ArmourySettings.ClassRow row = filterClass == null ? null : settings().row(filterClass);
		if (row == null) {
			return null;
		}
		return "mainMode".equals(what) ? row.mainMode.name() : row.armourMode.name();
	}

	private StripText modeStrip(String value) {
		return switch (value) {
			case "ANY" -> StripText.of(Component.translatable("guistrings.armoury.s.f_any", filterClass == null ? Component.empty()
					: Component.translatable(NpcClasses.gearKey(filterClass))), null);
			case "NONE" -> StripText.of(Component.translatable("guistrings.armoury.s.f_none"), null);
			default -> StripText.of(Component.translatable("guistrings.armoury.s.f_only"), Component.translatable("guistrings.armoury.s.f_only2"));
		};
	}

	private GhostSlot ghost(String list, int index) {
		return new GhostSlot(() -> {
			ArmourySettings.ClassRow row = filterClass == null ? null : settings().row(filterClass);
			List<ItemStack> l = row == null ? List.of() : "armour".equals(list) ? row.armourList : row.mainList;
			return index < l.size() ? l.get(index) : ItemStack.EMPTY;
		}, stack -> {
			if (filterClass == null) {
				return;
			}
			if ("armour".equals(list) && !stack.isEmpty() && !(stack.getItem() instanceof net.minecraft.world.item.ArmorItem)) {
				return; //the armour slots take armour only
			}
			CompoundTag t = change("filterSlot");
			t.putString("class", filterClass);
			t.putString("list", list);
			t.putInt("index", index);
			t.put("item", net.shadowmage.ancientwarfare.core.util.NBTHelper.writeItemStack(stack.isEmpty() ? ItemStack.EMPTY : stack.copyWithCount(1)));
			send(t);
		}).single().strip(() -> "armour".equals(list) ? modeStrip(mode("armourMode") == null ? "ANY" : mode("armourMode")) : modeStrip(mode("mainMode") == null ? "ANY" : mode("mainMode")));
	}

	/* the Settings tab: Range, Lowest tier, Renamed items (the Refill tiles wait for the per-NPC Refill switch) */
	private void initSettingsView() {
		add(settingsWidgets, new Stepper(Component.translatable("guistrings.armoury.range"), 36, ArmourySettings.MIN_RANGE, ArmourySettings.MAX_RANGE, settings().range, v -> {
			CompoundTag t = change("range");
			t.putInt("value", v);
			send(t);
		}).steps(1, 8).stripMode(16, () -> StripText.of(Component.translatable("guistrings.armoury.s.range", settings().range), Component.translatable("guistrings.armoury.s.range2"))), 124, 30);
		for (int k = 0; k < ArmourySettings.MAX_TIER; k++) {
			int tier = k + 1;
			add(settingsWidgets, new Tile(16, 14, Component.literal(String.valueOf(tier)), b -> {
				CompoundTag t = change("tier");
				t.putInt("value", tier);
				send(t);
			}).selected(() -> settings().lowestTier == tier).strip(() -> StripText.of(Component.translatable("guistrings.armoury.s.tier", tier), null)), 112 + 18 * k, 48);
		}
		add(settingsWidgets, new Tile(176, 14, Component.empty(), b -> {
			CompoundTag t = change("renamed");
			t.putBoolean("value", !settings().handOutRenamed);
			send(t);
		}).text(() -> Component.translatable(settings().handOutRenamed ? "guistrings.armoury.renamed_on" : "guistrings.armoury.renamed_off"))
				.selected(() -> settings().handOutRenamed)
				.strip(() -> StripText.of(Component.translatable(settings().handOutRenamed ? "guistrings.armoury.s.renamed_on" : "guistrings.armoury.s.renamed_off"),
						Component.translatable(settings().handOutRenamed ? "guistrings.armoury.s.renamed_off" : "guistrings.armoury.s.renamed_on"))), 8, 98);
		//Upgrades (in the Hand-out section)
		add(settingsWidgets, new Tile(176, 14, Component.empty(), b -> {
			CompoundTag t = change("upgrades");
			t.putBoolean("value", !settings().upgrades);
			send(t);
		}).text(() -> Component.translatable(settings().upgrades ? "guistrings.armoury.upgrade_on" : "guistrings.armoury.upgrade_off"))
				.selected(() -> settings().upgrades)
				.strip(() -> StripText.of(Component.translatable(settings().upgrades ? "guistrings.armoury.s.upgrade_on" : "guistrings.armoury.s.upgrade_off"),
						Component.translatable(settings().upgrades ? "guistrings.armoury.s.upgrade2" : "guistrings.armoury.s.hand2"))), 8, 114);
		//Special arrows (in the Hand-out section): off = plain arrows only
		add(settingsWidgets, new Tile(176, 14, Component.empty(), b -> {
			CompoundTag t = change("special");
			t.putBoolean("value", !settings().handOutSpecial);
			send(t);
		}).text(() -> Component.translatable(settings().handOutSpecial ? "guistrings.armoury.special_on" : "guistrings.armoury.special_off"))
				.selected(() -> settings().handOutSpecial)
				.strip(() -> StripText.of(Component.translatable(settings().handOutSpecial ? "guistrings.armoury.s.special_on" : "guistrings.armoury.s.special_off"),
						Component.translatable("guistrings.armoury.s.hand2"))), 8, 130);
		//worn gear: Takes worn gear and Worn at (greyed while it takes none)
		add(settingsWidgets, new Tile(176, 14, Component.empty(), b -> {
			CompoundTag t = change("takesWorn");
			t.putBoolean("value", !settings().takesWorn);
			send(t);
		}).text(() -> Component.translatable(settings().takesWorn ? "guistrings.armoury.worn_on" : "guistrings.armoury.worn_off"))
				.selected(() -> settings().takesWorn)
				.strip(() -> StripText.of(Component.translatable(settings().takesWorn ? "guistrings.armoury.s.worn_on" : "guistrings.armoury.s.worn_off"),
						Component.translatable("guistrings.armoury.s.worn2"))), 8, WORN_Y + 12);
		wornAt = add(settingsWidgets, new Stepper(Component.translatable("guistrings.armoury.worn_at"), 36, ArmourySettings.MIN_WORN_AT, ArmourySettings.MAX_WORN_AT, settings().wornAt, v -> {
			CompoundTag t = change("wornAt");
			t.putInt("value", v);
			send(t);
		}).steps(5, 10).format(v -> v + " %").greyed(() -> settings().takesWorn ? null : Component.translatable("guistrings.armoury.s.worn_at_off"))
				.greyedLine2(() -> Component.translatable("guistrings.armoury.s.worn_at", settings().wornAt))
				.stripMode(16, () -> settings().takesWorn ? StripText.of(Component.translatable("guistrings.armoury.s.worn_at", settings().wornAt), null)
						: StripText.refused(Component.translatable("guistrings.armoury.s.worn_at_off"), null)), 124, WORN_Y + 30);
	}

	/* the Worn gear heading's y (its rows follow) */
	private static final int WORN_Y = 150;
	private Stepper wornAt;

	/* show one view: a tab, or (filter != null) that class's filter view in its place */
	private void open(Tab t, @Nullable String filter) {
		tab = t;
		filterClass = filter;
		boolean classView = (t == Tab.COMBAT || t == Tab.WORKERS) && filter == null;
		classWidgets.forEach(w -> w.visible = classView);
		filterWidgets.forEach(w -> w.visible = filter != null);
		settingsWidgets.forEach(w -> w.visible = t == Tab.SETTINGS);
		servedWidgets.forEach(w -> w.visible = t == Tab.SERVED);
		for (Tile shield : shieldTiles) {
			shield.visible = classView && t == Tab.COMBAT; //workers have no shield: not drawn
		}
		if (filter != null) {
			getContainer().addSlots();
		} else {
			getContainer().removeSlots();
		}
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTicks) {
		for (AbstractWidget w : settingsWidgets) {
			if (w instanceof Stepper stepper) {
				int value = stepper == wornAt ? settings().wornAt : settings().range;
				if (stepper.getValue() != value) {
					stepper.setValue(value);
				}
			}
		}
		super.render(graphics, mouseX, mouseY, partialTicks);
	}

	private StripText idleStrip() {
		ContainerArmoury c = getContainer();
		if (c.linked && settings().takesWorn && !settings().handOutCombat && !settings().handOutWorkers) {
			//drop-off only: both groups' Hand out off, Takes worn gear on
			return StripText.of(Component.translatable("guistrings.armoury.s.dropoff"), Component.translatable("guistrings.armoury.s.dropoff2"));
		}
		if (tab == Tab.SETTINGS) {
			return StripText.of(Component.translatable("guistrings.armoury.s.idle_settings"), Component.translatable("guistrings.armoury.s.idle_settings2"));
		}
		if (!c.linked) {
			return StripText.refused(Component.translatable("guistrings.armoury.s.nolink"), Component.translatable("guistrings.armoury.s.nolink2"));
		}
		if (c.rows.isEmpty()) {
			return StripText.of(Component.translatable("guistrings.armoury.s.none"), null);
		}
		return StripText.of(Component.translatable("guistrings.armoury.s.idle", c.served, c.shortCount), Component.translatable("guistrings.armoury.s.idle2"));
	}

	private static Component name(ContainerArmoury.Row row) {
		return row.customName.isEmpty() ? Component.translatable(row.typeKey) : Component.literal(row.customName);
	}

	private static Component word(ContainerArmoury.Row row, EquipmentSlot slot) {
		return Component.translatable(NpcClasses.slotWordKey(row.rowClass, slot));
	}

	private static Component missingWords(ContainerArmoury.Row row) {
		MutableComponent words = Component.empty();
		for (int i = 0; i < row.missing.size(); i++) {
			if (i > 0) {
				words.append(", ");
			}
			words.append(word(row, row.missing.get(i)));
		}
		if (row.arrowsLow) {
			if (!row.missing.isEmpty()) {
				words.append(", ");
			}
			words.append(Component.translatable("guistrings.npc.gear1.arrows"));
		}
		return words;
	}

	/* an archer's hover line 2: its quiver */
	@Nullable
	private static Component quiverLine(ContainerArmoury.Row row) {
		return row.quiver < 0 ? null : Component.translatable("guistrings.armoury.s.row_quiver", row.quiver, row.quiverCap);
	}

	private static Component statusText(ContainerArmoury.Row row) {
		return switch (row.status) {
			case ARMED -> Component.translatable("guistrings.armoury.armed");
			//an armour slot first: "no armour" (the hover lists each piece)
			case LACKS -> Component.translatable("guistrings.armoury.lacks", row.missing.isEmpty() ? (row.arrowsLow ? Component.translatable("guistrings.npc.gear1.arrows") : Component.empty())
					: row.missing.get(0).getType() == EquipmentSlot.Type.HUMANOID_ARMOR ? Component.translatable("guistrings.npc.gear1.armour") : word(row, row.missing.get(0)));
			case UNREACHABLE -> Component.translatable("guistrings.armoury.unreachable");
			case NOT_SERVED -> Component.translatable("guistrings.armoury.not_served");
			case OWN_GEAR -> Component.translatable("guistrings.armoury.own_gear");
		};
	}

	private static int statusColour(Status status) {
		return switch (status) {
			case ARMED -> Theme.Colour.GOOD.get();
			case OWN_GEAR -> Theme.Colour.KIT_SEC.get();
			default -> Theme.Colour.KIT_REFUSE.get();
		};
	}

	private void paint(GuiGraphics graphics, int left, int top, int mouseX, int mouseY) {
		Kit.title(graphics, Component.translatable("gui.ancientwarfare.title.armoury"), left + 186, top + 10, 186 - (WorksiteTabs.tabX(4, 4) + 2), Theme.Colour.KIT_TITLE.get(), true);
		Kit.tabBase(graphics, left + 4, top + 24, 184, tabs[tab.ordinal()]);
		if (filterClass != null) {
			paintFilter(graphics, left, top);
		} else if (tab == Tab.SERVED) {
			paintServed(graphics, left, top, mouseX, mouseY);
		} else if (tab == Tab.SETTINGS) {
			Kit.text(graphics, Component.translatable("guistrings.armoury.range"), left + 8, top + 33, 100, Theme.Colour.KIT_BODY.get(), false);
			Kit.text(graphics, Component.translatable("guistrings.armoury.tier"), left + 8, top + 51, 100, Theme.Colour.KIT_BODY.get(), false);
			Kit.heading(graphics, Component.translatable("guistrings.armoury.h_handout"), left + 8, top + 86, 176);
			Kit.heading(graphics, Component.translatable("guistrings.armoury.h_worn"), left + 8, top + WORN_Y, 176);
			Kit.text(graphics, Component.translatable("guistrings.armoury.worn_at"), left + 8, top + WORN_Y + 33, 100,
					settings().takesWorn ? Theme.Colour.KIT_BODY.get() : Theme.Colour.KIT_OFF_TXT.get(), false);
		} else {
			paintClasses(graphics, left, top);
		}
	}

	private void paintClasses(GuiGraphics graphics, int left, int top) {
		Kit.text(graphics, Component.translatable("guistrings.armoury.gear"), left + 104, top + 50, 58, Theme.Colour.KIT_SEC.get(), false);
		List<String> c = classes();
		for (int i = 0; i < c.size(); i++) {
			int y = top + 60 + 20 * i;
			Kit.icon(graphics, ItemNpcSpawner.getStackForNpcType(npcType(), c.get(i)), left + 8, y + 1, false);
			Kit.text(graphics, className(c.get(i)), left + 28, y + 6, 72, Theme.Colour.KIT_BODY.get(), false);
			String[] kinds = {"MAIN", "SHIELD", "ARMOUR"};
			int[] xs = {104, 123, 142};
			for (int k = 0; k < 3; k++) {
				boolean drawn = !(tab == Tab.WORKERS && "SHIELD".equals(kinds[k]));
				if (drawn && !gearOn(c.get(i), kinds[k])) {
					//off: a ✘ at the tile's corner
					graphics.drawString(font, "✘", left + xs[k] + 11, y + 10, Theme.Colour.KIT_MARK.get(), false);
				}
			}
		}
		graphics.fill(left + 4, top + 144, left + 188, top + 145, Theme.Colour.KIT_RULE.get());
		Kit.heading(graphics, Kit.bold(Component.translatable("guistrings.armoury.in_stock")), left + 8, top + 150, 176);
		List<ArmouryRules.StockKind> wells = tab == Tab.WORKERS ? ArmouryRules.StockKind.WORKER_WELLS : ArmouryRules.StockKind.COMBAT_WELLS;
		for (int k = 0; k < wells.size(); k++) {
			int x = left + 16 + 18 * k;
			int y = top + 162;
			Kit.well(graphics, x - 1, y - 1, 18, 18);
			ArmouryRules.Stock stock = getContainer().stock.get(wells.get(k));
			boolean none = stock == null || stock.count() == 0;
			Kit.icon(graphics, none ? kindIcon(wells.get(k)) : stock.best(), x, y, none);
			String count = none ? "0" : String.valueOf(stock.count());
			graphics.pose().pushPose();
			graphics.pose().translate(0, 0, 200);
			graphics.drawString(font, count, x + 17 - font.width(count), y + 9, none ? Theme.Colour.KIT_REFUSE.get() : Theme.Colour.KIT_TXT.get(), true);
			graphics.pose().popPose();
		}
	}

	private void paintFilter(GuiGraphics graphics, int left, int top) {
		Kit.icon(graphics, ItemNpcSpawner.getStackForNpcType(typeOf(filterClass), filterClass), left + 76, top + 29, false);
		Kit.text(graphics, Component.translatable("guistrings.armoury.filter_title", className(filterClass)), left + 96, top + 33, 88, Theme.Colour.KIT_HEAD.get(), false);
		Kit.icon(graphics, gearIcon(filterClass), left + 8, top + 48, false);
		Kit.text(graphics, Component.translatable("guistrings.armoury.f_armour"), left + 8, top + 94, 52, Theme.Colour.KIT_BODY.get(), false);
		graphics.fill(left + 4, top + 134, left + 188, top + 135, Theme.Colour.KIT_RULE.get());
	}

	private void paintServed(GuiGraphics graphics, int left, int top, int mouseX, int mouseY) {
		ContainerArmoury c = getContainer();
		if (!c.linked) {
			Kit.text(graphics, Component.translatable("guistrings.armoury.s.nolink"), left + 8, top + ROW_Y + 4, 176, Theme.Colour.KIT_REFUSE.get(), false);
			return;
		}
		List<ContainerArmoury.Row> rows = c.rows;
		int hovered = rowAt(mouseX - left, mouseY - top);
		int first = scroll.first();
		for (int r = 0; r < ROWS && first + r < rows.size(); r++) {
			ContainerArmoury.Row row = rows.get(first + r);
			int y = top + ROW_Y + ROW_H * r;
			if (first + r == hovered) {
				graphics.fill(left + 4, y, left + 188, y + ROW_H, Theme.Colour.KIT_SEL.get());
			}
			if (!row.npcType.isEmpty()) {
				Kit.icon(graphics, ItemNpcSpawner.getStackForNpcType(row.npcType, row.npcSubType), left + 8, y, false);
			}
			//status right-aligned at 184 (room 88), the tier right of the name and left of the status, the name in what is left
			Component status = Component.literal(Kit.cut(statusText(row), 88));
			int statusWidth = font.width(status);
			Kit.textRight(graphics, status, left + 184, y + 4, statusColour(row.status), false);
			String tier = "T" + row.tier;
			int tierX = 184 - statusWidth - 4 - font.width(tier);
			graphics.drawString(font, tier, left + tierX, y + 4, Theme.Colour.KIT_SEC.get(), false);
			Kit.text(graphics, name(row), left + 28, y + 4, Math.max(0, tierX - 2 - 28), Theme.Colour.KIT_BODY.get(), false);
		}
	}

	/* the list index of the Served row under the mouse, or -1 */
	private int rowAt(int x, int y) {
		if (tab != Tab.SERVED || filterClass != null || !getContainer().linked || x < 4 || x >= 186 || y < ROW_Y || y >= ROW_Y + ROWS * ROW_H) {
			return -1;
		}
		int index = scroll.first() + (y - ROW_Y) / ROW_H;
		return index < getContainer().rows.size() ? index : -1;
	}

	/* the stock well under the mouse (Combat and Workers tabs), or null */
	@Nullable
	private ArmouryRules.StockKind wellAt(int x, int y) {
		if (filterClass != null || (tab != Tab.COMBAT && tab != Tab.WORKERS) || y < 162 || y >= 180 || x < 15) {
			return null;
		}
		List<ArmouryRules.StockKind> wells = tab == Tab.WORKERS ? ArmouryRules.StockKind.WORKER_WELLS : ArmouryRules.StockKind.COMBAT_WELLS;
		int k = (x - 15) / 18;
		return k < wells.size() ? wells.get(k) : null;
	}

	@Nullable
	@Override
	protected StripText elementStrip(int mouseX, int mouseY) {
		ArmouryRules.StockKind well = wellAt(mouseX - leftPos, mouseY - topPos);
		if (well != null) {
			ArmouryRules.Stock stock = getContainer().stock.get(well);
			ItemStack shown = stock == null || stock.count() == 0 ? kindIcon(well) : stock.best();
			return StripText.of(Component.translatable("guistrings.armoury.s.stock", stock == null ? 0 : stock.count(), shown.getHoverName()), null);
		}
		int index = rowAt(mouseX - leftPos, mouseY - topPos);
		if (index < 0) {
			return null;
		}
		ContainerArmoury.Row row = getContainer().rows.get(index);
		return switch (row.status) {
			case ARMED -> StripText.of(Component.translatable("guistrings.armoury.s.row_armed", name(row)), quiverLine(row));
			//an archer short of arrows only: line 2 is its quiver
			case LACKS -> StripText.of(Component.translatable("guistrings.armoury.s.row", name(row), missingWords(row)),
					row.missing.isEmpty() && row.quiver >= 0 ? quiverLine(row)
							: Component.translatable(row.anyInStock() ? "guistrings.armoury.s.row_fetch" : "guistrings.armoury.s.row_stock"));
			case UNREACHABLE -> StripText.of(Component.translatable("guistrings.armoury.s.row", name(row), missingWords(row)),
					Component.translatable("guistrings.armoury.s.row_path"));
			case OWN_GEAR -> StripText.of(Component.translatable("guistrings.armoury.s.row_own"), Component.translatable("guistrings.armoury.s.row_own2"));
			case NOT_SERVED -> notServedStrip(row);
		};
	}

	/* a row not served: "%s is not served." and the reason, in the matching switch's own text */
	@Nullable
	private StripText notServedStrip(ContainerArmoury.Row row) {
		Component reason = switch (row.notServed) {
			case LEGACY_WORKER -> Component.translatable("guistrings.armoury.s.row_legacy");
			case HAND_OUT_OFF -> Component.translatable("guistrings.armoury.s.hand_off");
			case GEAR_OFF -> Component.translatable("guistrings.armoury.s.gear_off", Component.translatable(NpcClasses.slotWordKey(row.rowClass, EquipmentSlot.MAINHAND)));
			case TIER -> Component.translatable("guistrings.armoury.s.tier", settings().lowestTier);
			default -> null;
		};
		return StripText.of(Component.translatable("guistrings.armoury.s.row_not", name(row)), reason);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		double y = mouseY - topPos;
		if (tab == Tab.SERVED && filterClass == null && y >= ROW_Y && y < ROW_Y + ROWS * ROW_H && scroll.wheel(scrollY)) {
			return true;
		}
		return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
	}

	@Override
	public void setupElements() {
	}

	@Override
	public Component getTitle() {
		return Component.translatable("gui.ancientwarfare.title.armoury");
	}
}
