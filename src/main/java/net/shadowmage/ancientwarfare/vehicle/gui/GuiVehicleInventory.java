package net.shadowmage.ancientwarfare.vehicle.gui;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.shadowmage.ancientwarfare.automation.gui.WorksiteTabs;
import net.shadowmage.ancientwarfare.core.container.ContainerBase;
import net.shadowmage.ancientwarfare.core.gui.GuiContainerBase;
import net.shadowmage.ancientwarfare.core.gui.kit.Kit;
import net.shadowmage.ancientwarfare.core.gui.kit.Painter;
import net.shadowmage.ancientwarfare.core.gui.kit.RowScroll;
import net.shadowmage.ancientwarfare.core.gui.kit.StatusStrip;
import net.shadowmage.ancientwarfare.core.gui.kit.StripText;
import net.shadowmage.ancientwarfare.core.gui.kit.Tile;
import net.shadowmage.ancientwarfare.core.gui.theme.Theme;
import net.shadowmage.ancientwarfare.core.network.NetworkHandler;
import net.shadowmage.ancientwarfare.vehicle.container.ContainerVehicleInventory;
import net.shadowmage.ancientwarfare.vehicle.entity.VehicleBase;
import net.shadowmage.ancientwarfare.vehicle.missiles.IAmmo;
import net.shadowmage.ancientwarfare.vehicle.network.PacketPackCommand;
import net.shadowmage.ancientwarfare.vehicle.registry.AmmoRegistry;
import org.lwjgl.glfw.GLFW;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Locale;

/*
 * A siege weapon's screen, relaid in the dark set: the crop farm frame (192 x 240) with
 * three client-side tabs.
 * - Load: the six ammo slots, what it fires, Pack up (two clicks), the player's inventory.
 * - Stats: what the weapon can do, 20 rows read from the client entity every frame; the slots are hidden.
 * - Ammo: every ammo type the weapon takes, with how many are loaded; a click selects one (today's ammo message).
 * The separate stats screen and the "Done" list of 1.12 are folded in here. No packet or save change.
 */
public class GuiVehicleInventory extends GuiContainerBase<ContainerVehicleInventory> {
	private static final int W = WorksiteTabs.W;
	private static final int H = WorksiteTabs.H;
	private static final int STRIP_Y = WorksiteTabs.STRIP_Y;
	private static final int TABS = 3;
	private static final int LOAD = 0;
	private static final int STATS = 1;
	private static final int AMMO = 2;
	private static final long CONFIRM_MS = 3000;
	private static final int STAT_Y = 30;
	private static final int STAT_PITCH = 9;
	private static final int LIST_Y = 30;
	private static final int ROW_H = 20;
	private static final int ROWS = 9;

	private int tab = LOAD;
	private Tile[] tabs;
	private Tile pack;
	private long confirmUntil;
	private RowScroll scroll;

	public GuiVehicleInventory(ContainerBase container) {
		super(container, W, H);
	}

	@Override
	protected Theme.Set themeSet() {
		return Theme.relaid();
	}

	@Nullable
	private VehicleBase vehicle() {
		return getContainer().vehicle;
	}

	@Override
	public Component getTitle() {
		VehicleBase vehicle = vehicle();
		return vehicle == null ? super.getTitle() : typeName(vehicle);
	}

	private static Component typeName(VehicleBase vehicle) {
		return Component.translatable(vehicle.vehicleType.getDisplayName() + ".name");
	}

	private List<IAmmo> ammoTypes() {
		VehicleBase vehicle = vehicle();
		return vehicle == null ? List.of() : vehicle.vehicleType.getValidAmmoTypes();
	}

	private static ItemStack ammoStack(@Nullable IAmmo ammo) {
		if (ammo == null || AmmoRegistry.getItemForAmmo(ammo) == null) {
			return new ItemStack(Items.ARROW);
		}
		return new ItemStack(AmmoRegistry.getItemForAmmo(ammo));
	}

	private static Component ammoName(IAmmo ammo) {
		return ammoStack(ammo).getHoverName();
	}

	@Override
	public void initElements() {
		addGuiElement(new Painter(this::paint));
		statusStrip = new StatusStrip(1, STRIP_Y, W - 2).idle(this::idle);
		tabs = new Tile[TABS];
		String[] keys = {"load", "stats", "ammo"};
		for (int t = 0; t < TABS; t++) {
			int index = t;
			tabs[t] = new Tile(WorksiteTabs.tabWidth(TABS), 20, Component.empty(), b -> select(index))
					.text(() -> Component.translatable("guistrings.vehicle.tab." + keys[index]))
					.icon(() -> tabIcon(index)).iconOnly().selected(() -> tab == index)
					.strip(() -> StripText.of(Component.translatable("guistrings.vehicle.tab.s." + keys[index]),
							tab == index ? Component.translatable("guistrings.automation.tab.s.here") : null));
			addVanillaWidget(tabs[t], WorksiteTabs.tabX(t, TABS), 4);
		}
		pack = new Tile(60, 16, Component.empty(), b -> {
			long now = net.minecraft.Util.getMillis();
			if (now < confirmUntil) {
				confirmUntil = 0;
				if (vehicle() != null) {
					NetworkHandler.sendToServer(new PacketPackCommand(vehicle()));
				}
				closeGui();
			} else {
				confirmUntil = now + CONFIRM_MS;
			}
		}).text(() -> confirming() ? Component.translatable("guistrings.vehicle.pack_sure").withColor(Theme.Colour.KIT_REFUSE.get())
				: Component.translatable("guistrings.vehicle.pack"))
				.strip(() -> StripText.of(Component.translatable("guistrings.vehicle.s.pack"), Component.translatable("guistrings.vehicle.s.pack2")));
		addVanillaWidget(pack, 124, 84);
		scroll = new RowScroll(ROWS * ROW_H, ROWS, () -> ammoTypes().size());
		addVanillaWidget(scroll, 186, LIST_Y);
		applyTab();
	}

	private ItemStack tabIcon(int index) {
		VehicleBase vehicle = vehicle();
		return switch (index) {
			case LOAD -> vehicle == null ? ItemStack.EMPTY : vehicle.vehicleType.getStackForLevel(vehicle.vehicleMaterialLevel);
			case STATS -> new ItemStack(Items.BOOK);
			default -> ammoStack(vehicle == null ? null : vehicle.ammoHelper.getCurrentAmmoType());
		};
	}

	@Nullable
	private StripText idle() {
		VehicleBase vehicle = vehicle();
		if (vehicle == null) {
			return null;
		}
		return StripText.of(Component.translatable("guistrings.vehicle.idle", Mth.ceil(vehicle.getHealth()), Mth.ceil(vehicle.baseHealth)), null);
	}

	private boolean confirming() {
		return net.minecraft.Util.getMillis() < confirmUntil;
	}

	private void select(int index) {
		if (tab != index) {
			tab = index;
			confirmUntil = 0;
			applyTab();
		}
	}

	/* Stats and Ammo hide the six ammo slots and the player's (as the old stats screen did); Load shows them again */
	private void applyTab() {
		if (tab == LOAD) {
			getContainer().addSlots();
		} else {
			getContainer().removeSlots();
		}
	}

	@Override
	public void setupElements() {
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTicks) {
		pack.visible = pack.active = tab == LOAD;
		scroll.visible = tab == AMMO;
		super.render(graphics, mouseX, mouseY, partialTicks);
	}

	@Override
	public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
		if (keyCode == GLFW.GLFW_KEY_TAB && Screen.hasControlDown()) {
			select((tab + (Screen.hasShiftDown() ? TABS - 1 : 1)) % TABS);
			return true;
		}
		return super.keyPressed(keyCode, scanCode, modifiers);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		int y = (int) mouseY - topPos;
		if (tab == AMMO && y >= LIST_Y && y < LIST_Y + ROWS * ROW_H && scroll.wheel(scrollY)) {
			return true;
		}
		return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
	}

	@Override
	public boolean mouseClicked(double mouseX, double mouseY, int button) {
		int row = rowAt((int) mouseX - leftPos, (int) mouseY - topPos);
		if (row >= 0 && button == 0 && vehicle() != null) {
			IAmmo ammo = ammoTypes().get(scroll.first() + row);
			vehicle().ammoHelper.handleClientAmmoSelection(ammo.getRegistryName());
			net.minecraft.client.Minecraft.getInstance().getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK, 1.0F));
			return true;
		}
		return super.mouseClicked(mouseX, mouseY, button);
	}

	private int rowAt(int x, int y) {
		if (tab != AMMO || x < 4 || x >= 184 || y < LIST_Y) {
			return -1;
		}
		int row = (y - LIST_Y) / ROW_H;
		return row < ROWS && scroll.first() + row < ammoTypes().size() ? row : -1;
	}

	private void paint(GuiGraphics graphics, int left, int top, int mouseX, int mouseY) {
		WorksiteTabs.paintHeader(graphics, left, top, getTitle(), tabs[tab], TABS);
		VehicleBase vehicle = vehicle();
		if (vehicle == null) {
			return;
		}
		switch (tab) {
			case LOAD -> paintLoad(graphics, left, top, vehicle);
			case STATS -> paintStats(graphics, left, top, vehicle);
			default -> paintAmmo(graphics, left, top, mouseX, mouseY, vehicle);
		}
	}

	private void paintLoad(GuiGraphics graphics, int left, int top, VehicleBase vehicle) {
		Kit.heading(graphics, Component.translatable("guistrings.vehicle.ammo"), left + 8, top + 30, 176);
		IAmmo current = vehicle.ammoHelper.getCurrentAmmoType();
		boolean loaded = current != null && vehicle.ammoHelper.getCountOf(current) > 0;
		Component fires = loaded ? Component.translatable("guistrings.vehicle.firing", ammoName(current)) : Component.translatable("guistrings.vehicle.firing_none");
		Kit.text(graphics, fires, left + 8, top + 66, 176, loaded ? Theme.Colour.KIT_BODY.get() : Theme.Colour.KIT_REFUSE.get(), false);
		Kit.rule(graphics, left + 4, top + 134, 184);
	}

	/* label and value of each stats row, in order (20 rows) */
	private static Component[][] stats(VehicleBase vehicle) {
		Component yes = Component.translatable("guistrings.vehicle.st.yes");
		Component no = Component.translatable("guistrings.vehicle.st.no");
		float yawMin = vehicle.localTurretRotationHome - vehicle.currentTurretRotationMax;
		float yawMax = vehicle.localTurretRotationHome + vehicle.currentTurretRotationMax;
		return new Component[][] {
				{label("type"), typeName(vehicle)},
				{label("material"), Component.literal(String.valueOf(vehicle.vehicleMaterialLevel))},
				{label("health"), Component.translatable("guistrings.vehicle.st.of", Mth.ceil(vehicle.getHealth()), Mth.ceil(vehicle.baseHealth))},
				{label("weight"), Component.literal(String.valueOf(Math.round(vehicle.baseWeight)))},
				{label("speed"), Component.literal(oneDecimal(vehicle.currentForwardSpeedMax * 20))},
				{label("launch"), Component.translatable("guistrings.vehicle.st.of", oneDecimal(vehicle.localLaunchPower), oneDecimal(vehicle.currentLaunchSpeedPowerMax))},
				{label("res_fire"), Component.literal(number(vehicle.currentFireResist))},
				{label("res_expl"), Component.literal(number(vehicle.currentExplosionResist))},
				{label("res_other"), Component.literal(number(vehicle.currentGenericResist))},
				{label("mountable"), vehicle.isMountable() ? yes : no},
				{label("drivable"), vehicle.isDrivable() ? yes : no},
				{label("aimable"), vehicle.isAimable() ? yes : no},
				{label("rider_sits"), vehicle.shouldRiderSit() ? yes : no},
				{label("rider_turret"), vehicle.vehicleType.moveRiderWithTurret() ? yes : no},
				{label("aim_yaw"), vehicle.canAimRotate() ? yes : no},
				{label("aim_pitch"), vehicle.canAimPitch() ? yes : no},
				{label("aim_power"), vehicle.canAimPower() ? yes : no},
				{label("pitch"), Component.translatable("guistrings.vehicle.st.range", number(vehicle.currentTurretPitchMin), number(vehicle.currentTurretPitchMax))},
				{label("yaw"), Component.translatable("guistrings.vehicle.st.range", number(yawMin), number(yawMax))},
				{label("team"), vehicle.getTeam() == null ? Component.translatable("guistrings.vehicle.st.no_team") : Component.literal(vehicle.getTeam().getName())}
		};
	}

	private static Component label(String key) {
		return Component.translatable("guistrings.vehicle.st." + key);
	}

	private static String oneDecimal(float value) {
		return String.format(Locale.ROOT, "%.1f", value);
	}

	/* whole numbers without ".0", others with one decimal */
	private static String number(float value) {
		return value == Math.round(value) ? String.valueOf(Math.round(value)) : oneDecimal(value);
	}

	private void paintStats(GuiGraphics graphics, int left, int top, VehicleBase vehicle) {
		Component[][] rows = stats(vehicle);
		for (int r = 0; r < rows.length; r++) {
			int y = top + STAT_Y + STAT_PITCH * r;
			graphics.drawString(font, rows[r][0], left + 8, y, Theme.Colour.KIT_SEC.get(), false);
			int room = 176 - font.width(rows[r][0]) - 6;
			String value = Kit.cut(rows[r][1], room);
			graphics.drawString(font, value, left + 184 - font.width(value), y, Theme.Colour.KIT_BODY.get(), false);
		}
	}

	private void paintAmmo(GuiGraphics graphics, int left, int top, int mouseX, int mouseY, VehicleBase vehicle) {
		List<IAmmo> types = ammoTypes();
		IAmmo current = vehicle.ammoHelper.getCurrentAmmoType();
		int hovered = rowAt(mouseX - left, mouseY - top);
		for (int r = 0; r < ROWS && scroll.first() + r < types.size(); r++) {
			IAmmo ammo = types.get(scroll.first() + r);
			int y = top + LIST_Y + ROW_H * r;
			if (ammo == current) {
				graphics.fill(left + 4, y, left + 184, y + ROW_H, Theme.Colour.KIT_SEL.get());
			} else if (r == hovered) {
				graphics.fill(left + 4, y, left + 184, y + ROW_H, Theme.Colour.KIT_ROW_HOVER.get());
			}
			Kit.icon(graphics, ammoStack(ammo), left + 8, y + 2, false);
			Kit.text(graphics, ammoName(ammo), left + 28, y + 2, 156, Theme.Colour.KIT_TXT.get(), false);
			Kit.text(graphics, Component.translatable("guistrings.vehicle.am.in_hold", vehicle.ammoHelper.getCountOf(ammo)), left + 28, y + 11, 156,
					Theme.Colour.KIT_SEC.get(), false);
		}
	}

	@Nullable
	@Override
	protected StripText elementStrip(int mouseX, int mouseY) {
		int x = mouseX - leftPos;
		int y = mouseY - topPos;
		int row = rowAt(x, y);
		VehicleBase vehicle = vehicle();
		if (row >= 0 && vehicle != null) {
			return rowStrip(vehicle, ammoTypes().get(scroll.first() + row));
		}
		if (tab == AMMO && x >= 4 && x < 184 && y >= LIST_Y && y < LIST_Y + ROWS * ROW_H && scroll.scrolls()) {
			StripText idle = idle();
			return StripText.of(idle == null ? null : idle.line1(), Component.translatable("guistrings.npc.ord.scroll"));
		}
		return null;
	}

	@Nullable
	@Override
	protected StripText slotStrip(Slot slot) {
		int index = getContainer().slots.indexOf(slot);
		if (index < 36) {
			return null;
		}
		return StripText.of("guistrings.vehicle.s.slot", "guistrings.vehicle.s.slot2");
	}

	/* checks: on the Ammo tab, the strip of the first loaded row and of the first row with none loaded */
	@Override
	public java.util.Map<String, StripText> extraStripsForChecks() {
		java.util.Map<String, StripText> strips = new java.util.LinkedHashMap<>();
		VehicleBase vehicle = vehicle();
		if (tab != AMMO || vehicle == null) {
			return strips;
		}
		for (IAmmo ammo : ammoTypes()) {
			boolean empty = vehicle.ammoHelper.getCountOf(ammo) == 0;
			String key = empty ? "Strip ammo row (none loaded)" : "Strip ammo row (loaded)";
			if (!strips.containsKey(key)) {
				strips.put(key, rowStrip(vehicle, ammo));
			}
		}
		return strips;
	}

	private static StripText rowStrip(VehicleBase vehicle, IAmmo ammo) {
		if (vehicle.ammoHelper.getCountOf(ammo) == 0) {
			return new StripText(Component.translatable("guistrings.vehicle.am.s.empty"), null, true);
		}
		return StripText.of(Component.translatable("guistrings.vehicle.am.s.row", ammoName(ammo)), Component.translatable("guistrings.vehicle.am.s.row2"));
	}

	/* for the showcase */
	public void tabForChecks(int index) {
		select(index);
	}

	@Override
	protected boolean onGuiCloseRequested() {
		getContainer().addSlots();
		return super.onGuiCloseRequested();
	}
}
