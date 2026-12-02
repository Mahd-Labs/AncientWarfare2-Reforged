package net.shadowmage.ancientwarfare.npc.gui;

import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.shadowmage.ancientwarfare.automation.gui.WorksiteTabs;
import net.shadowmage.ancientwarfare.core.container.ContainerBase;
import net.shadowmage.ancientwarfare.core.gui.GuiContainerBase;
import net.shadowmage.ancientwarfare.core.gui.kit.Painter;
import net.shadowmage.ancientwarfare.core.gui.kit.StatusStrip;
import net.shadowmage.ancientwarfare.core.gui.kit.StripText;
import net.shadowmage.ancientwarfare.core.gui.kit.Tile;
import net.shadowmage.ancientwarfare.core.gui.theme.Theme;
import net.shadowmage.ancientwarfare.npc.container.ContainerCapitalView;
import net.shadowmage.ancientwarfare.npc.gamedata.CapitalTag;
import net.shadowmage.ancientwarfare.npc.init.AWNPCBlocks;

/*
 * The Capital view: the town hall's frame with its four tabs, of which only the Capital tab is open here (the other
 * three are greyed: only the claimer's side opens them, through the town hall screen).
 */
public class GuiCapitalView extends GuiContainerBase<ContainerCapitalView> {
	static final int TABS = 4;
	static final int CAPITAL = 3;

	private Tile[] tabs;
	private long waitUntil;

	public GuiCapitalView(ContainerBase container) {
		super(container, WorksiteTabs.W, WorksiteTabs.H);
	}

	@Override
	protected Theme.Set themeSet() {
		return Theme.relaid();
	}

	@Override
	public Component getTitle() {
		return Component.translatable(AWNPCBlocks.CAPITAL_HALL.get().getDescriptionId());
	}

	/* the icons of the town hall screen's tabs: hall, deaths, structures, capital */
	static ItemStack tabIcon(int index) {
		return switch (index) {
			case 0 -> new ItemStack(AWNPCBlocks.TOWN_HALL_ITEM.get());
			case 1 -> new ItemStack(Items.SKELETON_SKULL);
			case 2 -> new ItemStack(Items.FILLED_MAP);
			default -> new ItemStack(Items.GOLD_INGOT);
		};
	}

	@Override
	public void initElements() {
		addGuiElement(new Painter((graphics, left, top, mouseX, mouseY) -> {
			WorksiteTabs.paintHeader(graphics, left, top, getTitle(), tabs[CAPITAL], TABS);
			CapitalTabPainter.paint(graphics, left, top, getContainer().data);
			CapitalTabPainter.paintRecruitsHere(graphics, left, top, getContainer().data);
		}));
		statusStrip = new StatusStrip(1, WorksiteTabs.STRIP_Y, WorksiteTabs.W - 2).idle(() -> {
			//a refusal of the last press stays on the strip for a while (cut to the strip's room with "...")
			StripText r = refusalShowing();
			return r != null ? r : CapitalTabPainter.idleStrip(getContainer().data, false);
		});
		tabs = new Tile[TABS];
		for (int t = 0; t < TABS; t++) {
			int index = t;
			Tile tile = new Tile(WorksiteTabs.tabWidth(TABS), 20, Component.empty(), b -> {})
					.icon(tabIcon(t)).iconOnly().selected(() -> index == CAPITAL);
			if (t == CAPITAL) {
				tile.strip(() -> StripText.of(Component.translatable("guistrings.capital.tab.s"), Component.translatable("guistrings.automation.tab.s.here")));
			} else {
				tile.greyed(() -> Component.translatable("guistrings.capital.s.tab_off"));
			}
			tabs[t] = tile;
			addVanillaWidget(tile, WorksiteTabs.tabX(t, TABS), 4);
		}
		addVanillaWidget(CapitalTabPainter.claimTile(() -> getContainer().data, () -> waitUntil, () -> {
			waitUntil = net.shadowmage.ancientwarfare.npc.gamedata.CapitalClaimButton.waitAfterPress(net.minecraft.Util.getMillis());
			getContainer().refusal = null;
			getContainer().claim();
		}, this::refusalShowing), CapitalTabPainter.CLAIM_X, CapitalTabPainter.CLAIM_Y);
	}

	/* the last press's refusal while it still shows, else null */
	@javax.annotation.Nullable
	private StripText refusalShowing() {
		ContainerCapitalView c = getContainer();
		return c.refusal != null && net.minecraft.Util.getMillis() < c.refusalUntil ? c.refusal : null;
	}

	@Override
	public void setupElements() {
	}

	/* for the showcase: these data instead of the server's */
	public void capitalForChecks(CapitalTag data) {
		getContainer().data = data;
		getContainer().dataForChecks = true;
	}
}
