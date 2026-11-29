package net.shadowmage.ancientwarfare.automation.gui;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.shadowmage.ancientwarfare.automation.tile.worksite.WorkSiteAnimalFarm;
import net.shadowmage.ancientwarfare.automation.tile.worksite.WorkSiteFishFarm;
import net.shadowmage.ancientwarfare.automation.tile.worksite.WorkSiteQuarry;
import net.shadowmage.ancientwarfare.automation.tile.worksite.fruitfarm.WorkSiteFruitFarm;
import net.shadowmage.ancientwarfare.automation.tile.worksite.treefarm.WorkSiteTreeFarm;
import net.shadowmage.ancientwarfare.core.gui.kit.Kit;
import net.shadowmage.ancientwarfare.core.gui.kit.StripText;
import net.shadowmage.ancientwarfare.core.gui.kit.Tile;
import net.shadowmage.ancientwarfare.core.gui.theme.Theme;
import net.shadowmage.ancientwarfare.core.interfaces.IWorkSite;
import net.shadowmage.ancientwarfare.core.network.NetworkHandler;
import net.shadowmage.ancientwarfare.npc.item.ItemNpcSpawner;
import org.lwjgl.glfw.GLFW;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/*
 * The icon tabs of a worksite: the worksite's own screen, Workers, Sides, Bounds, and for
 * some worksites one more (the fish and animal farms' Controls, the quarry's Height), one panel size (192 x 240) on the
 * tabbed screens. They stay separate screens and containers: a tab click opens the other screen through the server, as
 * the old buttons did. The extra screens (Controls, Height) are not relaid yet: they open in their old look.
 * The farms after the crop farm follow the crop farm's layout mechanically; their own labels come later.
 */
public final class WorksiteTabs {
	private WorksiteTabs() {}

	public static final int W = 192;
	public static final int H = 240;
	public static final int STRIP_Y = 216;

	public enum Tab {
		FARM, WORKERS, SIDES, BOUNDS, EXTRA
	}

	/* the worksites whose screens have the tabs */
	public static boolean enabled(BlockEntity tile) {
		return net.shadowmage.ancientwarfare.automation.container.ContainerWorksiteBase.hasTabs(tile) || warehouse(tile);
	}

	/* the warehouse control: Stock and Bounds (no workers: its container takes no warehouse) */
	private static boolean warehouse(BlockEntity tile) {
		return tile instanceof net.shadowmage.ancientwarfare.automation.tile.warehouse2.TileWarehouse;
	}

	/* the worksite's own screen */
	private static int mainGui(BlockEntity tile) {
		if (warehouse(tile)) {
			return NetworkHandler.GUI_WAREHOUSE_CONTROL;
		}
		if (tile instanceof WorkSiteTreeFarm) {
			return NetworkHandler.GUI_WORKSITE_TREE_FARM;
		}
		if (tile instanceof WorkSiteFruitFarm) {
			return NetworkHandler.GUI_WORKSITE_FRUIT_FARM;
		}
		if (tile instanceof WorkSiteFishFarm) {
			return NetworkHandler.GUI_WORKSITE_FISH_FARM;
		}
		if (tile instanceof WorkSiteAnimalFarm) {
			return NetworkHandler.GUI_WORKSITE_ANIMAL_FARM;
		}
		if (tile instanceof WorkSiteQuarry) {
			return NetworkHandler.GUI_WORKSITE_QUARRY;
		}
		return NetworkHandler.GUI_WORKSITE_CROP_FARM;
	}

	/* the extra screen of this worksite, or -1 */
	private static int extraGui(BlockEntity tile) {
		if (tile instanceof WorkSiteFishFarm) {
			return NetworkHandler.GUI_WORKSITE_FISH_CONTROL;
		}
		if (tile instanceof WorkSiteAnimalFarm) {
			return NetworkHandler.GUI_WORKSITE_ANIMAL_CONTROL;
		}
		if (tile instanceof WorkSiteQuarry) {
			return NetworkHandler.GUI_WORKSITE_QUARRY_BOUNDS;
		}
		return -1;
	}

	/* the tabs this worksite has, in order */
	public static List<Tab> tabs(BlockEntity tile) {
		//the extra tab (the worksite's own setting) third, right after Workers
		if (warehouse(tile)) {
			return List.of(Tab.FARM, Tab.BOUNDS);
		}
		List<Tab> tabs = new ArrayList<>(List.of(Tab.FARM, Tab.WORKERS));
		if (extraGui(tile) >= 0) {
			tabs.add(Tab.EXTRA);
		}
		tabs.add(Tab.SIDES);
		tabs.add(Tab.BOUNDS);
		return tabs;
	}

	private static int guiId(BlockEntity tile, Tab tab) {
		return switch (tab) {
			case FARM -> mainGui(tile);
			case WORKERS -> NetworkHandler.GUI_WORKSITE_WORKERS;
			case SIDES -> NetworkHandler.GUI_WORKSITE_INVENTORY_SIDE_ADJUST;
			case BOUNDS -> NetworkHandler.GUI_WORKSITE_BOUNDS;
			case EXTRA -> extraGui(tile);
		};
	}

	/* the worker who works this kind of worksite, for the Workers tab's icon */
	private static String workerSubtype(BlockEntity tile) {
		if (tile instanceof IWorkSite site) {
			return switch (site.getWorkType()) {
				case FORESTRY -> "lumberjack";
				case MINING -> "miner";
				case CRAFTING -> "craftsman";
				case RESEARCH -> "researcher";
				default -> "farmer";
			};
		}
		return "farmer";
	}

	private static ItemStack icon(BlockEntity tile, Tab tab) {
		return switch (tab) {
			case FARM -> new ItemStack(tile.getBlockState().getBlock().asItem());
			case WORKERS -> ItemNpcSpawner.getStackForNpcType("worker", workerSubtype(tile));
			case SIDES -> new ItemStack(Items.HOPPER);
			case BOUNDS -> new ItemStack(Items.FILLED_MAP);
			case EXTRA -> new ItemStack(tile instanceof WorkSiteQuarry ? Items.LADDER : tile instanceof WorkSiteAnimalFarm ? Items.COW_SPAWN_EGG : Items.FISHING_ROD);
		};
	}

	/* the tab's key part: farm, quarry, workers, sides, bounds, controls, height */
	private static String key(BlockEntity tile, Tab tab) {
		return switch (tab) {
			case FARM -> tile instanceof WorkSiteQuarry ? "quarry" : "farm";
			case EXTRA -> tile instanceof WorkSiteQuarry ? "depth" : tile instanceof WorkSiteAnimalFarm ? "herd" : "catch";
			default -> tab.name().toLowerCase(java.util.Locale.ROOT);
		};
	}

	/* the name of a tab (strip and narrator); workers: the count when this screen knows it, else -1 */
	public static Component name(BlockEntity tile, Tab tab, int workers) {
		if (tab == Tab.WORKERS) {
			return workers >= 0 ? Component.translatable("guistrings.automation.tab.workers", workers) : Component.translatable("guistrings.automation.workers");
		}
		if (warehouse(tile) && tab == Tab.FARM) {
			return Component.translatable("guistrings.warehouse.tab.stock");
		}
		return Component.translatable("guistrings.automation.tab." + key(tile, tab));
	}

	private static Component stripLine(BlockEntity tile, Tab tab) {
		if (warehouse(tile) && tab == Tab.FARM) {
			return Component.translatable("guistrings.warehouse.tab.s.stock");
		}
		return Component.translatable("guistrings.automation.tab.s." + key(tile, tab));
	}

	/*
	 * the tab tiles for a screen, in tabs(tile) order; beforeSwitch runs before another tab opens (a screen that saves
	 * on close saves there). The screen puts tile i at (tabX(i), 4).
	 */
	public static Tile[] create(Player player, BlockEntity tile, Tab selected, Runnable beforeSwitch, Supplier<Integer> workers) {
		BlockPos pos = tile.getBlockPos();
		List<Tab> tabs = tabs(tile);
		Tile[] tiles = new Tile[tabs.size()];
		for (int i = 0; i < tabs.size(); i++) {
			Tab tab = tabs.get(i);
			tiles[i] = new Tile(tabWidth(tabs.size()), 20, Component.empty(), b -> {
				if (tab != selected) {
					beforeSwitch.run();
					net.shadowmage.ancientwarfare.core.gui.GuiContainerBase.keepCursorForNextScreen();
					NetworkHandler.INSTANCE.openGui(player, guiId(tile, tab), pos);
				}
			}).text(() -> name(tile, tab, workers.get())).icon(icon(tile, tab)).iconOnly().selected(() -> tab == selected)
					.strip(() -> StripText.of(stripLine(tile, tab),
							tab == selected ? Component.translatable("guistrings.automation.tab.s.here") : null));
		}
		return tiles;
	}

	/* the tile of the selected tab */
	@Nullable
	public static Tile selectedTile(BlockEntity tile, Tile[] tiles, Tab selected) {
		int index = tabs(tile).indexOf(selected);
		return index < 0 ? null : tiles[index];
	}

	/* four tabs: 24 wide, 2 apart; five: 22 wide */
	public static int tabWidth(int tabCount) {
		return tabCount > 4 ? 22 : 24;
	}

	public static int tabX(int index, int tabCount) {
		return 4 + (tabWidth(tabCount) + 2) * index;
	}

	/* the title right of the tabs and the tab base line; the title's room shrinks with a fifth tab */
	public static void paintHeader(GuiGraphics graphics, int left, int top, Component title, @Nullable Tile selected, int tabCount) {
		//the room is from the end of the tabs plus 4 to the right edge (76 with four tabs); bold, else plain, else cut
		Kit.title(graphics, title, left + 186, top + 10, 186 - (tabX(tabCount, tabCount) + 2), Theme.Colour.KIT_TITLE.get(), true);
		Kit.tabBase(graphics, left + 4, top + 24, 184, selected);
	}

	/* Ctrl+Tab / Ctrl+Shift+Tab: the next / previous tab; true when the key was used */
	public static boolean key(int keyCode, int modifiers, BlockEntity tile, Tile[] tiles, Tab selected) {
		if (keyCode != GLFW.GLFW_KEY_TAB || (modifiers & GLFW.GLFW_MOD_CONTROL) == 0) {
			return false;
		}
		int step = (modifiers & GLFW.GLFW_MOD_SHIFT) != 0 ? -1 : 1;
		int next = Math.floorMod(tabs(tile).indexOf(selected) + step, tiles.length);
		tiles[next].press(0);
		return true;
	}
}
