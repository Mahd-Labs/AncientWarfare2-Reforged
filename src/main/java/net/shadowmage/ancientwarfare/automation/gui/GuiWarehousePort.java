package net.shadowmage.ancientwarfare.automation.gui;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.shadowmage.ancientwarfare.automation.container.ContainerWarehousePort;
import net.shadowmage.ancientwarfare.automation.init.AWAutomationBlocks;
import net.shadowmage.ancientwarfare.automation.tile.warehouse2.PortSettings;
import net.shadowmage.ancientwarfare.core.container.ContainerBase;
import net.shadowmage.ancientwarfare.core.gui.GuiContainerBase;
import net.shadowmage.ancientwarfare.core.gui.kit.GhostSlot;
import net.shadowmage.ancientwarfare.core.gui.kit.Kit;
import net.shadowmage.ancientwarfare.core.gui.kit.Painter;
import net.shadowmage.ancientwarfare.core.gui.kit.StatusStrip;
import net.shadowmage.ancientwarfare.core.gui.kit.StripText;
import net.shadowmage.ancientwarfare.core.gui.kit.Tile;
import net.shadowmage.ancientwarfare.core.gui.theme.Theme;
import net.shadowmage.ancientwarfare.core.util.NBTHelper;

/*
 * The warehouse port (crop farm frame, 192 x 240, one tab): its mode (In only, Out only, In and out), its filter (Allow
 * or Block these items; empty lets everything pass) and the player's inventory to pick filter items from.
 */
public class GuiWarehousePort extends GuiContainerBase<ContainerWarehousePort> {
	private static final int W = 192;
	private static final int H = 240;
	private Tile tab;

	public GuiWarehousePort(ContainerBase container) {
		super(container);
		this.imageWidth = W;
		this.imageHeight = H;
	}

	@Override
	protected Theme.Set themeSet() {
		return Theme.relaid();
	}

	private PortSettings settings() {
		return getContainer().settings;
	}

	private static CompoundTag change(String what, String value) {
		CompoundTag t = new CompoundTag();
		t.putString("set", what);
		t.putString("value", value);
		return t;
	}

	/* the network link uses this screen with its own title, icon and mode and idle texts */
	private boolean link() {
		return getContainer().isLink;
	}

	private Component title() {
		return Component.translatable(link() ? "gui.ancientwarfare.title.warehouse_network_link" : "gui.ancientwarfare.title.warehouse_port");
	}

	@Override
	public void initElements() {
		addGuiElement(new Painter(this::paint));
		tab = new Tile(24, 20, title(), b -> {})
				.icon(new ItemStack(link() ? AWAutomationBlocks.WAREHOUSE_NETWORK_LINK_ITEM.get() : AWAutomationBlocks.WAREHOUSE_PORT_ITEM.get())).iconOnly().selected(() -> true);
		addVanillaWidget(tab, 4, 4);
		String p = link() ? "guistrings.link.s." : "guistrings.port.s.";
		modeTile(56, "guistrings.port.in", PortSettings.Mode.IN, p + "in", p + "in2", 8);
		modeTile(58, "guistrings.port.out", PortSettings.Mode.OUT, p + "out", p + "out2", 66);
		modeTile(58, "guistrings.port.both", PortSettings.Mode.BOTH, p + "both", link() ? p + "in2" : p + "out2", 126);
		filterTile("guistrings.port.allow", PortSettings.FilterMode.ALLOW, "guistrings.port.s.allow", 64);
		filterTile("guistrings.port.block", PortSettings.FilterMode.BLOCK, "guistrings.port.s.block", 126);
		for (int k = 0; k < PortSettings.FILTER_SLOTS; k++) {
			int index = k;
			addVanillaWidget(new GhostSlot(() -> PortSettings.unworn(settings().filter.get(index)), stack -> {
				CompoundTag t = new CompoundTag();
				t.putString("set", "filterSlot");
				t.putInt("index", index);
				t.put("item", NBTHelper.writeItemStack(stack.isEmpty() ? ItemStack.EMPTY : stack.copyWithCount(1)));
				getContainer().sendSetting(t);
			}).single().strip(() -> notYours() != null ? StripText.refused(notYours(), null)
					: StripText.of(Component.translatable(settings().filterMode == PortSettings.FilterMode.ALLOW ? "guistrings.port.s.allow" : "guistrings.port.s.block"),
					Component.translatable("guistrings.port.s.filter2"))), 16 + 18 * k, 84);
		}
		statusStrip = new StatusStrip(1, 216, W - 2).idle(() -> !getContainer().linked ? StripText.refused(Component.translatable("guistrings.port.s.nolink"), null)
				: !link() ? StripText.of(Component.translatable("guistrings.port.s.idle", getContainer().shown, getContainer().total), Component.translatable("guistrings.port.s.idle2"))
				: !getContainer().modLoaded ? StripText.refused(Component.translatable("guistrings.link.s.nomod"), Component.translatable("guistrings.link.s.nomod2"))
				: StripText.of(ContainerWarehousePort.linkIdleText(getContainer().total), Component.translatable("guistrings.link.s.idle2")));
	}

	/* why this player cannot change the port (another team's warehouse, or not linked), or null */
	@javax.annotation.Nullable
	private Component notYours() {
		return getContainer().mayChange ? null : Component.translatable(getContainer().linked ? "guistrings.port.s.not_owner" : "guistrings.port.s.nolink");
	}

	private void modeTile(int w, String key, PortSettings.Mode mode, String strip1, String strip2, int x) {
		addVanillaWidget(new Tile(w, 14, Component.translatable(key), b -> getContainer().sendSetting(change("mode", mode.name())))
				.selected(() -> settings().mode == mode).greyed(this::notYours)
				.strip(() -> StripText.of(Component.translatable(strip1), Component.translatable(strip2))), x, 44);
	}

	private void filterTile(String key, PortSettings.FilterMode mode, String strip1, int x) {
		addVanillaWidget(new Tile(58, 14, Component.translatable(key), b -> getContainer().sendSetting(change("filterMode", mode.name())))
				.selected(() -> settings().filterMode == mode).greyed(this::notYours)
				.strip(() -> StripText.of(Component.translatable(strip1), Component.translatable("guistrings.port.s.filter2"))), x, 64);
	}

	private void paint(GuiGraphics graphics, int left, int top, int mouseX, int mouseY) {
		Kit.title(graphics, title(), left + 186, top + 10, 130, Theme.Colour.KIT_TITLE.get(), true);
		Kit.tabBase(graphics, left + 4, top + 24, 184, tab);
		Kit.text(graphics, Component.translatable("guistrings.port.mode"), left + 8, top + 33, 56, Theme.Colour.KIT_BODY.get(), false);
		Kit.text(graphics, Component.translatable("guistrings.port.filter"), left + 8, top + 67, 56, Theme.Colour.KIT_BODY.get(), false);
		graphics.fill(left + 4, top + 134, left + 188, top + 135, Theme.Colour.KIT_RULE.get());
	}

	@Override
	public void setupElements() {
	}

	@Override
	public Component getTitle() {
		return title();
	}
}
