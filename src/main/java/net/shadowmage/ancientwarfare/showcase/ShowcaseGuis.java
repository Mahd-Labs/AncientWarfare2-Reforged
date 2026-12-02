package net.shadowmage.ancientwarfare.showcase;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.automation.gui.GuiChunkLoaderDeluxe;
import net.shadowmage.ancientwarfare.automation.gui.GuiMailboxInventory;
import net.shadowmage.ancientwarfare.automation.gui.GuiStirlingGenerator;
import net.shadowmage.ancientwarfare.automation.gui.GuiWarehouseControl;
import net.shadowmage.ancientwarfare.automation.gui.GuiWarehouseCraftingStation;
import net.shadowmage.ancientwarfare.automation.gui.GuiWarehouseInterface;
import net.shadowmage.ancientwarfare.automation.gui.GuiWarehouseStockLinker;
import net.shadowmage.ancientwarfare.automation.gui.GuiWarehouseStockViewer;
import net.shadowmage.ancientwarfare.automation.gui.GuiWarehouseStorage;
import net.shadowmage.ancientwarfare.automation.gui.GuiWorksiteAnimalControl;
import net.shadowmage.ancientwarfare.automation.gui.GuiWorksiteAnimalFarm;
import net.shadowmage.ancientwarfare.automation.gui.GuiWorksiteAutoCrafting;
import net.shadowmage.ancientwarfare.automation.gui.GuiWorksiteBoundsAdjust;
import net.shadowmage.ancientwarfare.automation.gui.GuiWorksiteCropFarm;
import net.shadowmage.ancientwarfare.automation.gui.GuiWorksiteFishControl;
import net.shadowmage.ancientwarfare.automation.gui.GuiWorksiteFishFarm;
import net.shadowmage.ancientwarfare.automation.gui.GuiWorksiteFruitFarm;
import net.shadowmage.ancientwarfare.automation.gui.GuiWorksiteInventorySideSelection;
import net.shadowmage.ancientwarfare.automation.gui.GuiWorksiteQuarry;
import net.shadowmage.ancientwarfare.automation.gui.GuiWorksiteQuarryBounds;
import net.shadowmage.ancientwarfare.automation.gui.GuiWorksiteTreeFarm;
import net.shadowmage.ancientwarfare.automation.tile.worksite.TileWorksiteBase;
import net.shadowmage.ancientwarfare.core.gui.GuiBackpack;
import net.shadowmage.ancientwarfare.core.gui.GuiInfoTool;
import net.shadowmage.ancientwarfare.core.gui.GuiResearchBook;
import net.shadowmage.ancientwarfare.core.gui.crafting.GuiEngineeringStation;
import net.shadowmage.ancientwarfare.core.gui.manual.GuiManual;
import net.shadowmage.ancientwarfare.core.gui.research.GuiResearchStation;
import net.shadowmage.ancientwarfare.core.interfaces.IBoundedSite;
import net.shadowmage.ancientwarfare.core.network.NetworkHandler;
import net.shadowmage.ancientwarfare.core.tile.TileOwned;
import net.shadowmage.ancientwarfare.npc.entity.NpcBase;
import net.shadowmage.ancientwarfare.npc.entity.NpcTrader;
import net.shadowmage.ancientwarfare.npc.entity.faction.NpcFactionTrader;
import net.shadowmage.ancientwarfare.npc.gui.GuiCombatOrder;
import net.shadowmage.ancientwarfare.npc.gui.GuiNpcBard;
import net.shadowmage.ancientwarfare.npc.gui.GuiNpcCreativeControls;
import net.shadowmage.ancientwarfare.npc.gui.GuiNpcFactionBard;
import net.shadowmage.ancientwarfare.npc.gui.GuiNpcFactionTradeSetup;
import net.shadowmage.ancientwarfare.npc.gui.GuiNpcFactionTradeView;
import net.shadowmage.ancientwarfare.npc.gui.GuiNpcInventory;
import net.shadowmage.ancientwarfare.npc.gui.GuiNpcPlayerOwnedTrade;
import net.shadowmage.ancientwarfare.npc.gui.GuiRoutingOrder;
import net.shadowmage.ancientwarfare.npc.gui.GuiSkinSelection;
import net.shadowmage.ancientwarfare.npc.gui.GuiTownHallInventory;
import net.shadowmage.ancientwarfare.npc.gui.GuiTradeOrder;
import net.shadowmage.ancientwarfare.npc.gui.GuiTradeTemplateSave;
import net.shadowmage.ancientwarfare.npc.gui.GuiUpkeepOrder;
import net.shadowmage.ancientwarfare.npc.gui.GuiWorkOrder;
import net.shadowmage.ancientwarfare.npc.orders.CombatOrder;
import net.shadowmage.ancientwarfare.npc.orders.RoutingOrder;
import net.shadowmage.ancientwarfare.npc.orders.TradeOrder;
import net.shadowmage.ancientwarfare.npc.orders.UpkeepOrder;
import net.shadowmage.ancientwarfare.npc.orders.WorkOrder;
import net.shadowmage.ancientwarfare.npc.registry.FactionRegistry;
import net.shadowmage.ancientwarfare.npc.trade.FactionTrade;
import net.shadowmage.ancientwarfare.structure.gui.GuiDimensionSelection;
import net.shadowmage.ancientwarfare.structure.gui.GuiDraftingStation;
import net.shadowmage.ancientwarfare.structure.gui.GuiGateControl;
import net.shadowmage.ancientwarfare.structure.gui.GuiGateControlCreative;
import net.shadowmage.ancientwarfare.structure.gui.GuiLootBasket;
import net.shadowmage.ancientwarfare.structure.gui.GuiLootChestPlacer;
import net.shadowmage.ancientwarfare.structure.gui.GuiModSelection;
import net.shadowmage.ancientwarfare.structure.gui.GuiSoundBlock;
import net.shadowmage.ancientwarfare.structure.gui.GuiSoundSelect;
import net.shadowmage.ancientwarfare.structure.gui.GuiSpawnerAdvanced;
import net.shadowmage.ancientwarfare.structure.gui.GuiSpawnerAdvancedAddEntity;
import net.shadowmage.ancientwarfare.structure.gui.GuiSpawnerAdvancedEntitySelection;
import net.shadowmage.ancientwarfare.structure.gui.GuiSpawnerAdvancedInventory;
import net.shadowmage.ancientwarfare.structure.gui.GuiStake;
import net.shadowmage.ancientwarfare.structure.gui.GuiStatue;
import net.shadowmage.ancientwarfare.structure.gui.GuiStructureBiomeSelection;
import net.shadowmage.ancientwarfare.structure.gui.GuiStructureIncorrectName;
import net.shadowmage.ancientwarfare.structure.gui.GuiStructureScanner;
import net.shadowmage.ancientwarfare.structure.gui.GuiStructureSelection;
import net.shadowmage.ancientwarfare.structure.gui.GuiStructureValidationSettings;
import net.shadowmage.ancientwarfare.structure.tile.SpawnerSettings;

import javax.annotation.Nullable;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;
import java.util.function.Function;
import java.util.regex.Pattern;

/*
 * GUI pass of the dev showcase harness (client only, reached from ShowcaseHarness after the entity subjects).
 * For every entry the integrated server places the needed block / spawns the needed NPC next to the player, hands
 * over the needed item, then opens the gui through NetworkHandler.openGui exactly like the game does. The client
 * waits for the expected screen, optionally swaps in a sub screen (the ones the game opens from a button), saves
 * showcase/gui__<name>.png and closes the screen. Entries are selected by the harness filter against "gui/<name>".
 */
public final class ShowcaseGuis {
	private ShowcaseGuis() {}

	private interface Setup {
		int[] run(ServerLevel level, ServerPlayer player) throws Exception;
	}

	private record Entry(String name, int guiId, Class<?> screen, Setup setup, @Nullable Function<Screen, Screen> sub) {}

	private enum State {NEXT, SETUP, OPENING, SHOWN, KEY_CLOSING, CLOSING}

	/* the screen the inventory key was pressed on (KEY_CLOSING waits for it to go) */
	@Nullable
	private static Screen keyClosed;

	private static final BlockPos POS = new BlockPos(0, 100, 0);
	private static final int OPEN_TIMEOUT = 60;

	private static final List<Entry> entries = new ArrayList<>();
	private static State state = State.NEXT;
	private static int index = -1;
	private static int ticks = 0;
	private static int frames = 0;
	private static boolean subDone = false;
	private static boolean cursorWarned = false;
	private static volatile int[] args;
	private static volatile String setupError;
	private static File outDir;
	private static List<String> failures;

	public static int count() {
		return entries.size();
	}

	/* @return false when the filter selects no gui entry (the harness then finishes right away) */
	static boolean start(Minecraft mc, File out, List<String> fails) {
		outDir = out;
		//every text a kit screen cuts with "…" goes into the subject's texts file as "Cut:" (a translation too long for
		//its room shows only there: painted text has no element to check)
		net.shadowmage.ancientwarfare.core.gui.kit.Kit.cutsForChecks = new java.util.LinkedHashSet<>();
		failures = fails;
		String filter = System.getProperty("aw.showcase.filter", "");
		//pictures of every screen in the dark sprite set (AW_SHOWCASE_THEME=dark); the default is each screen's own set
		net.shadowmage.ancientwarfare.core.gui.theme.Theme.force("dark".equals(System.getProperty("aw.showcase.theme", "")) ? net.shadowmage.ancientwarfare.core.gui.theme.Theme.Set.DARK : null);
		Pattern pattern = filter.isEmpty() ? null : Pattern.compile(filter);
		List<Entry> all = new ArrayList<>();
		collect(all);
		for (Entry e : all) {
			if (pattern == null || pattern.matcher("gui/" + e.name()).find()) {
				entries.add(e);
			}
		}
		if (entries.isEmpty()) {
			return false;
		}
		NeoForge.EVENT_BUS.addListener((RenderFrameEvent.Post evt) -> frames++);
		//gui scale 2 (640x360 gui units at 1280x720) so the tall worksite screens fit
		mc.options.guiScale().set(2);
		mc.resizeDisplay();
		IntegratedServer server = mc.getSingleplayerServer();
		if (server != null) {
			server.execute(() -> {
				ServerLevel level = server.overworld();
				for (BlockPos pos : BlockPos.betweenClosed(POS.getX() - 6, POS.getY() - 1, POS.getZ() - 6, POS.getX() + 6, POS.getY() - 1, POS.getZ() + 6)) {
					level.setBlock(pos, Blocks.SMOOTH_STONE.defaultBlockState(), 2);
				}
				for (ServerPlayer player : server.getPlayerList().getPlayers()) {
					//held items do not exist in spectator mode
					player.setGameMode(GameType.CREATIVE);
					player.getAbilities().flying = true;
					player.onUpdateAbilities();
					player.teleportTo(level, POS.getX() + 0.5, POS.getY(), POS.getZ() + 3.5, 180F, 20F);
				}
			});
		}
		AncientWarfare.LOG.info("[showcase] gui pass, {} screens", entries.size());
		return true;
	}

	/* @return true when the pass is finished */
	static boolean tick(Minecraft mc) {
		IntegratedServer server = mc.getSingleplayerServer();
		if (server == null) {
			failures.add("gui pass: server gone");
			return true;
		}
		switch (state) {
			case NEXT -> {
				index++;
				if (index >= entries.size()) {
					return true;
				}
				Entry entry = entries.get(index);
				args = null;
				setupError = null;
				subDone = false;
				ticks = 0;
				state = State.SETUP;
				server.execute(() -> {
					try {
						ServerLevel level = server.overworld();
						ServerPlayer player = server.getPlayerList().getPlayers().get(0);
						clearStage(level, player);
						args = entry.setup().run(level, player);
					}
					catch (Throwable t) {
						AncientWarfare.LOG.error("[showcase] gui setup failed for {}", entry.name(), t);
						setupError = String.valueOf(t);
					}
				});
			}
			case SETUP -> {
				if (setupError != null) {
					fail("setup: " + setupError);
					state = State.NEXT;
				} else if (args != null && ++ticks >= 10) {
					//the held item / block entity / NPC must have reached the client before its container is built there
					Entry entry = entries.get(index);
					int[] a = args;
					ticks = 0;
					state = State.OPENING;
					server.execute(() -> {
						try {
							NetworkHandler.INSTANCE.openGui(server.getPlayerList().getPlayers().get(0), entry.guiId(), a[0], a[1], a[2]);
						}
						catch (Throwable t) {
							AncientWarfare.LOG.error("[showcase] openGui failed for {}", entry.name(), t);
							setupError = String.valueOf(t);
						}
					});
				}
			}
			case OPENING -> {
				Entry entry = entries.get(index);
				if (entry.screen().isInstance(mc.screen)) {
					if (entry.sub() != null && !subDone) {
						subDone = true;
						try {
							mc.setScreen(entry.sub().apply(mc.screen));
						}
						catch (Throwable t) {
							//a child screen that cannot be built is the fault a player meets as a crash on the click
							AncientWarfare.LOG.error("[showcase] sub screen failed for {}", entry.name(), t);
							fail("sub screen threw " + t);
							close(mc);
							break;
						}
					}
					parkCursor(mc);
					ticks = 0;
					frames = 0;
					state = State.SHOWN;
				} else if (++ticks > OPEN_TIMEOUT || setupError != null) {
					fail("screen did not open within " + OPEN_TIMEOUT + " ticks (mc.screen = " + (mc.screen == null ? "null" : mc.screen.getClass().getSimpleName())
							+ (setupError == null ? "" : ", " + setupError) + ")");
					close(mc);
				}
			}
			case SHOWN -> {
				if (++ticks >= 10 && frames >= 3) {
					Entry entry = entries.get(index);
					File file = new File(outDir, "gui__" + entry.name() + ".png");
					try (NativeImage image = Screenshot.takeScreenshot(mc.getMainRenderTarget())) {
						image.writeToFile(file);
					}
					catch (IOException e) {
						fail("screenshot " + e);
					}
					AncientWarfare.LOG.info("[showcase] gui {} -> {}", entry.name(), mc.screen == null ? "null" : mc.screen.getClass().getSimpleName());
					checkTexts(entry, mc.screen, new File(outDir, "gui__" + entry.name() + ".texts.txt"));
					checkRightClick(entry, mc.screen);
					checkIpnHint(mc.screen);
					checkScrollDrag(mc.screen);
					Screen shown = mc.screen;
					if (checkInventoryKey(mc)) {
						keyClosed = shown;
						ticks = 0;
						state = State.KEY_CLOSING;
					} else {
						close(mc);
					}
				}
			}
			case KEY_CLOSING -> {
				//a screen may go back to another one through the server (the creative controls to the NPC's inventory,
				//a worksite's sub-screen to the worksite): the key counts once the screen it was pressed on is gone
				if (mc.screen != keyClosed) {
					close(mc);
				} else if (++ticks > 40) {
					fail("the inventory key did not close the screen");
					close(mc);
				}
			}
			case CLOSING -> {
				if (++ticks >= 4) {
					if (mc.screen != null) {
						mc.setScreen(null);
					}
					state = State.NEXT;
				}
			}
		}
		return false;
	}

	/*
	 * Moves the cursor position the screens read to the top left corner, so no button or tooltip is in its hover state.
	 * The headless window gets no cursor events and glfwSetCursorPos has no effect on it, hence the (dev only) reflection.
	 */
	private static void parkCursor(Minecraft mc) {
		try {
			for (String name : new String[] {"xpos", "ypos"}) {
				java.lang.reflect.Field field = net.minecraft.client.MouseHandler.class.getDeclaredField(name);
				field.setAccessible(true);
				field.setDouble(mc.mouseHandler, 1.0);
			}
		}
		catch (ReflectiveOperationException | RuntimeException e) {
			if (!cursorWarned) {
				cursorWarned = true;
				AncientWarfare.LOG.warn("[showcase] could not park the cursor: {}", e.toString());
			}
		}
	}

	/*
	 * Reads every label text and every tooltip line of the screen (Composite children included), writes them to
	 * gui__<name>.texts.txt and fails on "Format error" (a translated line went through I18n.get again).
	 * The promote entry must show a visible element whose tooltip starts with the "Promote" line.
	 */
	private static void checkTexts(Entry entry, @Nullable Screen screen, File out) {
		if (!(screen instanceof net.shadowmage.ancientwarfare.core.gui.GuiContainerBase gui)) {
			//a screen without a container (the command wheel): the texts it cut to fit; English must fit
			if (screen != null && net.shadowmage.ancientwarfare.core.gui.kit.Kit.cutsForChecks != null) {
				List<String> lines = new ArrayList<>();
				lines.add("Screen: " + screen.getClass().getSimpleName());
				for (String cut : net.shadowmage.ancientwarfare.core.gui.kit.Kit.cutsForChecks) {
					lines.add("Cut: " + cut);
					if (english()) {
						fail("text cut to fit: " + cut);
					}
				}
				net.shadowmage.ancientwarfare.core.gui.kit.Kit.cutsForChecks.clear();
				try {
					java.nio.file.Files.write(out.toPath(), lines);
				}
				catch (IOException e) {
					fail("texts " + e);
				}
			}
			return;
		}
		List<String> lines = new ArrayList<>();
		boolean promoteTile = false;
		//the title the narrator reads
		String titleKey = "gui.ancientwarfare.title." + net.shadowmage.ancientwarfare.core.gui.GuiContainerBase.titleName(gui.getClass());
		lines.add("Title: " + gui.getTitle().getString());
		if (!net.minecraft.client.resources.language.I18n.exists(titleKey)) {
			fail("no title: " + titleKey + " is not translated");
		}
		for (net.minecraft.client.gui.components.AbstractWidget widget : ((net.shadowmage.ancientwarfare.core.gui.GuiContainerBase<?>) gui).getVanillaWidgetsForChecks()) {
			if (widget instanceof net.shadowmage.ancientwarfare.core.gui.elements.Stepper stepper) {
				lines.addAll(stepper.getTextsForChecks());
			} else {
				lines.add(widget.getClass().getSimpleName() + ": " + widget.getMessage().getString());
			}
			//relaid screens: the strip texts of each control; English must fit its room (translations are cut with "…")
			if (widget instanceof net.shadowmage.ancientwarfare.core.gui.kit.StripSource source && widget.visible) {
				for (net.shadowmage.ancientwarfare.core.gui.kit.StripText text : source.stripTextsForChecks()) {
					stripLines(widget.getClass().getSimpleName() + " \"" + widget.getMessage().getString() + "\"", text, gui, lines);
				}
			}
			//the Promote tile, shown and clickable, reading one of its labels (the showcase player is creative: "Promote · free")
			if (widget instanceof net.shadowmage.ancientwarfare.core.gui.kit.Tile tile && widget.visible && !tile.isGreyed()
					&& gui instanceof GuiNpcInventory npcGui && npcGui.promoteTileForChecks() == tile
					&& java.util.List.of(net.minecraft.client.resources.language.I18n.get("guistrings.npc.promote"),
							net.minecraft.client.resources.language.I18n.get("guistrings.npc.promote_creative"),
							net.minecraft.client.resources.language.I18n.get("guistrings.npc.promote_cost", npcGui.getContainer().promoteLevels)).contains(tile.text().getString())) {
				promoteTile = true;
			}
			if (widget instanceof net.shadowmage.ancientwarfare.core.gui.kit.Tile tile && widget.visible && tile.isCutForChecks() && english()) {
				fail("text cut to fit: Tile \"" + tile.text().getString() + "\" " + widget.getWidth() + "x" + widget.getHeight());
			}
		}
		net.shadowmage.ancientwarfare.core.gui.kit.StatusStrip strip = gui.getStatusStripForChecks();
		if (strip != null && strip.idleText() != null) {
			stripLines("Strip idle", strip.idleText(), gui, lines);
		}
		for (java.util.Map.Entry<String, net.shadowmage.ancientwarfare.core.gui.kit.StripText> extra : ((net.shadowmage.ancientwarfare.core.gui.GuiContainerBase<?>) gui).extraStripsForChecks().entrySet()) {
			stripLines(extra.getKey(), extra.getValue(), gui, lines);
		}
		java.util.Deque<net.shadowmage.ancientwarfare.core.gui.elements.GuiElement> todo = new java.util.ArrayDeque<>(gui.getElementsForChecks());
		boolean promoteShown = false;
		String promote = net.minecraft.client.resources.language.I18n.get("guistrings.npc.promote");
		while (!todo.isEmpty()) {
			net.shadowmage.ancientwarfare.core.gui.elements.GuiElement element = todo.poll();
			if (element instanceof net.shadowmage.ancientwarfare.core.gui.elements.Composite composite) {
				todo.addAll(composite.getElementsForChecks());
			}
			Class<?> type = element.getClass().isAnonymousClass() ? element.getClass().getSuperclass() : element.getClass();
			String kind = type.getSimpleName() + (element.isVisibleForChecks() ? "" : " (hidden)");
			if (element instanceof net.shadowmage.ancientwarfare.core.gui.elements.Label label) {
				lines.add(kind + ": " + label.getText());
			}
			net.shadowmage.ancientwarfare.core.gui.elements.Tooltip tooltip = element.getTooltipForChecks();
			if (tooltip != null) {
				List<String> tip = tooltip.getTextLinesForChecks();
				lines.add(kind + " tooltip: " + String.join(" | ", tip));
				if (element.isVisibleForChecks() && !tip.isEmpty() && tip.get(0).equals(promote)) {
					promoteShown = true;
				}
			}
		}
		if (net.shadowmage.ancientwarfare.core.gui.kit.Kit.cutsForChecks != null) {
			for (String cut : net.shadowmage.ancientwarfare.core.gui.kit.Kit.cutsForChecks) {
				lines.add("Cut: " + cut);
			}
			net.shadowmage.ancientwarfare.core.gui.kit.Kit.cutsForChecks.clear();
		}
		try {
			java.nio.file.Files.write(out.toPath(), lines);
		}
		catch (IOException e) {
			fail("texts " + e);
		}
		for (String line : lines) {
			if (line.contains("Format error")) {
				fail("text with a format error: " + line);
			}
		}
		if ((entry.name().equals("npc_inventory_promote") || entry.name().equals("npc_inventory_promote_archer") || entry.name().equals("npc_inventory_promote_worker_assigned")) && !promoteShown && !promoteTile) {
			fail("no visible Promote button with its tooltip for an NPC at the offer level");
		}
		//every text field lies inside its screen's panel (a field added on a tab switch kept the position it had before the
		//screen was placed: it was drawn and clicked at the window's top-left corner)
		List<int[]> fields = new ArrayList<>(gui.textFieldsOnEveryTabForChecks());
		for (Object o : gui.getElementsForChecks()) {
			if (o instanceof net.shadowmage.ancientwarfare.core.gui.elements.Text element && element.isVisibleForChecks()) {
				fields.add(element.getBoundsForChecks());
			}
		}
		for (int[] b : fields) {
			if (b[0] < gui.getGuiLeft() || b[1] < gui.getGuiTop() || b[0] + b[2] > gui.getGuiLeft() + gui.getXSize() || b[1] + b[3] > gui.getGuiTop() + gui.getYSize()) {
				fail("text field outside the panel: " + b[2] + "x" + b[3] + " at " + b[0] + "," + b[1] + ", panel " + gui.getGuiLeft() + "," + gui.getGuiTop()
						+ " " + gui.getXSize() + "x" + gui.getYSize());
			}
		}
		if (entry.name().equals("automation_mailbox_names_delete") && gui instanceof GuiMailboxInventory mailbox) {
			String problem = mailbox.twoClickDeleteProblemForChecks();
			if (problem != null) {
				fail("mailbox ✘: " + problem);
			}
		}
		List<String> overlaps = new ArrayList<>();
		findOverlaps(gui.getElementsForChecks(), overlaps);
		findWidgetOverlaps(gui, overlaps);
		//keyboard: a focused stepper on our screen steps with the arrow keys (the screen passes the key on)
		if (entry.name().equals("npc_creative")) {
			net.shadowmage.ancientwarfare.core.gui.elements.Stepper stepper = null;
			for (net.minecraft.client.gui.components.AbstractWidget widget : ((net.shadowmage.ancientwarfare.core.gui.GuiContainerBase<?>) gui).getVanillaWidgetsForChecks()) {
				if (widget instanceof net.shadowmage.ancientwarfare.core.gui.elements.Stepper s && s.canStepUp()) {
					stepper = s;
					break;
				}
			}
			if (stepper == null) {
				fail("no stepper that can step up");
			} else {
				int before = stepper.requestsForChecks;
				gui.setFocused(stepper);
				gui.keyPressed(org.lwjgl.glfw.GLFW.GLFW_KEY_RIGHT, 0, 0);
				if (stepper.requestsForChecks != before + 1) {
					fail("the arrow key did not reach the focused stepper");
				}
				//once an old text field is selected, its keys are its own: End / - / Space typed there must not
				//press the stepper that had the focus before
				net.shadowmage.ancientwarfare.core.gui.elements.Text field = null;
				for (net.shadowmage.ancientwarfare.core.gui.elements.GuiElement element : ((net.shadowmage.ancientwarfare.core.gui.GuiContainerBase<?>) gui).getElementsForChecks()) {
					if (element instanceof net.shadowmage.ancientwarfare.core.gui.elements.Text t) {
						field = t;
						break;
					}
				}
				if (field == null) {
					fail("no text field for the focus check");
				} else {
					int afterArrow = stepper.requestsForChecks;
					((net.shadowmage.ancientwarfare.core.gui.GuiContainerBase<?>) gui).onWidgetSelected(field);
					gui.keyPressed(org.lwjgl.glfw.GLFW.GLFW_KEY_END, 0, 0);
					gui.keyPressed(org.lwjgl.glfw.GLFW.GLFW_KEY_MINUS, 0, 0);
					gui.charTyped('-', 0);
					gui.keyPressed(org.lwjgl.glfw.GLFW.GLFW_KEY_SPACE, 0, 0);
					if (stepper.requestsForChecks != afterArrow) {
						fail("keys typed into a selected text field also pressed the focused stepper (#340 M1)");
					}
					if (gui.getFocused() != null) {
						fail("a vanilla widget keeps the focus while a text field is selected (#340 M1)");
					}
					((net.shadowmage.ancientwarfare.core.gui.GuiContainerBase<?>) gui).onWidgetDeselected(field);
				}
				if (gui.getNarrationMessage().getString().isEmpty()) {
					fail("the screen has no narrated title");
				}
			}
		}
		for (String overlap : overlaps) {
			if (!OVERLAP_ALLOWED.contains(entry.name() + " " + overlap)) {
				fail("elements drawn over each other: " + overlap);
			}
		}
	}

	private static boolean english() {
		return Minecraft.getInstance().options.languageCode.startsWith("en");
	}

	/* a strip text for the texts file; in English each line must fit the strip */
	private static void stripLines(String what, net.shadowmage.ancientwarfare.core.gui.kit.StripText text, net.shadowmage.ancientwarfare.core.gui.GuiContainerBase<?> gui, List<String> lines) {
		net.shadowmage.ancientwarfare.core.gui.kit.StatusStrip strip = gui.getStatusStripForChecks();
		int room = strip == null ? Integer.MAX_VALUE : strip.roomForChecks();
		for (net.minecraft.network.chat.Component line : new net.minecraft.network.chat.Component[] {text.line1(), text.line2()}) {
			if (line == null) {
				continue;
			}
			//only line 1 is drawn orange (StatusStrip draws line 2 in hint grey always), so only line 1 is marked
			lines.add(what + " strip" + (text.refuse() && line == text.line1() ? " (refuse)" : "") + ": " + line.getString());
			//a lang key shown as it is (no translation): one word of lower case and dots
			if (line.getString().matches("[a-z0-9_]+(\\.[a-z0-9_]+)+")) {
				fail("strip text is an untranslated key: " + line.getString());
			}
			if (english() && Minecraft.getInstance().font.width(line) > room) {
				fail("strip text wider than the strip (" + Minecraft.getInstance().font.width(line) + " > " + room + "): " + line.getString());
			}
		}
	}

	/*
	 * Overlaps that are part of the design, as "<entry> <first> / <second>" exactly as reported. Each needs a reason.
	 */
	private static final java.util.Set<String> OVERLAP_ALLOWED = java.util.Set.of(
			//the stored energy is written on its bar on purpose
			"automation_stirling_generator ProgressBar 162x10 / Label \"Energy Stored: 0.00\" 100x8",
			//known defects outside the NPC screens, left for their own fix: a label without its translation (too long for
			//its row), the owner field added again on every refresh, and the search field reaching into the list below it
			"structure_scanner_validation Label \"structure.validation.territoryName\" 171x8 / PropertyText 132x12",
			"structure_gate_control_creative Text 55x12 / Text 55x12",
			"structure_sound_select Text 240x12 / CompositeScrolled 256x200");

	/*
	 * Visible elements of one list (the screen, or the children of one Composite) whose rectangles intersect.
	 * A Composite is checked against its siblings as a whole and its children among themselves.
	 */
	private static void findOverlaps(List<net.shadowmage.ancientwarfare.core.gui.elements.GuiElement> elements, List<String> out) {
		List<net.shadowmage.ancientwarfare.core.gui.elements.GuiElement> shown = new ArrayList<>();
		for (net.shadowmage.ancientwarfare.core.gui.elements.GuiElement element : elements) {
			if (!element.isVisibleForChecks()) {
				continue;
			}
			if (element instanceof net.shadowmage.ancientwarfare.core.gui.elements.Composite composite) {
				findOverlaps(composite.getElementsForChecks(), out);
			}
			int[] b = element.getBoundsForChecks();
			if (b[2] > 0 && b[3] > 0) {
				shown.add(element);
			}
		}
		for (int i = 0; i < shown.size(); i++) {
			int[] a = shown.get(i).getBoundsForChecks();
			for (int j = i + 1; j < shown.size(); j++) {
				int[] b = shown.get(j).getBoundsForChecks();
				if (a[0] < b[0] + b[2] && b[0] < a[0] + a[2] && a[1] < b[1] + b[3] && b[1] < a[1] + a[3]) {
					out.add(describe(shown.get(i)) + " / " + describe(shown.get(j)));
				}
			}
		}
	}

	/* the screen's vanilla widgets against each other and against the screen's own visible elements */
	private static void findWidgetOverlaps(net.shadowmage.ancientwarfare.core.gui.GuiContainerBase<?> gui, List<String> out) {
		List<net.minecraft.client.gui.components.AbstractWidget> widgets = new ArrayList<>();
		for (net.minecraft.client.gui.components.AbstractWidget widget : ((net.shadowmage.ancientwarfare.core.gui.GuiContainerBase<?>) gui).getVanillaWidgetsForChecks()) {
			if (widget.visible) {
				widgets.add(widget);
			}
		}
		for (int i = 0; i < widgets.size(); i++) {
			net.minecraft.client.gui.components.AbstractWidget a = widgets.get(i);
			for (int j = i + 1; j < widgets.size(); j++) {
				net.minecraft.client.gui.components.AbstractWidget b = widgets.get(j);
				if (intersects(a.getX(), a.getY(), a.getWidth(), a.getHeight(), new int[] {b.getX(), b.getY(), b.getWidth(), b.getHeight()})) {
					out.add(describe(a) + " / " + describe(b));
				}
			}
			for (net.shadowmage.ancientwarfare.core.gui.elements.GuiElement element : gui.getElementsForChecks()) {
				int[] b = element.getBoundsForChecks();
				if (element.isVisibleForChecks() && b[2] > 0 && b[3] > 0 && intersects(a.getX(), a.getY(), a.getWidth(), a.getHeight(), b)) {
					out.add(describe(a) + " / " + describe(element));
				}
			}
		}
	}

	private static boolean intersects(int x, int y, int w, int h, int[] b) {
		return x < b[0] + b[2] && b[0] < x + w && y < b[1] + b[3] && b[1] < y + h;
	}

	private static String describe(net.minecraft.client.gui.components.AbstractWidget widget) {
		return widget.getClass().getSimpleName() + " \"" + widget.getMessage().getString() + "\" " + widget.getWidth() + "x" + widget.getHeight();
	}

	private static String describe(net.shadowmage.ancientwarfare.core.gui.elements.GuiElement element) {
		Class<?> type = element.getClass().isAnonymousClass() ? element.getClass().getSuperclass() : element.getClass();
		int[] b = element.getBoundsForChecks();
		String text = element instanceof net.shadowmage.ancientwarfare.core.gui.elements.Label label ? " \"" + label.getText() + "\"" : "";
		return type.getSimpleName() + text + " " + b[2] + "x" + b[3];
	}

	/*
	 * Right click on a text field: a search field empties, takes the keyboard and its list shows everything again at once
	 * (the warehouse stock searched for "ingot", the drafting station's structures searched for "farm"); an ordinary
	 * text box keeps its text. The click goes through the screen as a player's would.
	 */
	private static void checkRightClick(Entry entry, @Nullable Screen screen) {
		if (!(screen instanceof net.shadowmage.ancientwarfare.core.gui.GuiContainerBase<?> gui)) {
			return;
		}
		if (entry.name().equals("automation_warehouse_control_search") && gui instanceof GuiWarehouseControl warehouse) {
			net.minecraft.client.gui.components.EditBox box = null;
			for (net.minecraft.client.gui.components.AbstractWidget widget : gui.getVanillaWidgetsForChecks()) {
				if (widget instanceof net.minecraft.client.gui.components.EditBox b && b.getValue().equals("ingot")) {
					box = b;
				}
			}
			if (box == null) {
				fail("right click: no search field holding the search");
				return;
			}
			int narrowed = warehouse.shownForChecks();
			rightClick(gui, box.getX() + box.getWidth() / 2, box.getY() + box.getHeight() / 2);
			int all = warehouse.shownForChecks();
			if (!box.getValue().isEmpty()) {
				fail("right click on the warehouse search did not empty it (\"" + box.getValue() + "\")");
			} else if (!box.isFocused() || gui.getFocused() != box) {
				fail("right click on the warehouse search did not give it the keyboard");
			} else if (all <= narrowed) {
				fail("the emptied warehouse search did not show the whole stock (" + narrowed + " kinds before, " + all + " after)");
			}
			box.setFocused(false);
			gui.setFocused(null);
		}
		if (entry.name().equals("structure_drafting_station_structures") && gui instanceof GuiDraftingStation drafting) {
			net.shadowmage.ancientwarfare.core.gui.elements.Text field = null;
			for (net.shadowmage.ancientwarfare.core.gui.elements.GuiElement element : gui.getElementsForChecks()) {
				if (element instanceof net.shadowmage.ancientwarfare.core.gui.elements.Text t && t.getText().equals("farm")) {
					field = t;
				}
			}
			if (field == null) {
				fail("right click: no structure search holding the search");
				return;
			}
			int narrowed = drafting.shownForChecks();
			int[] b = field.getBoundsForChecks();
			rightClick(gui, b[0] + b[2] / 2, b[1] + b[3] / 2);
			int all = drafting.shownForChecks();
			if (!field.getText().isEmpty()) {
				fail("right click on the structure search did not empty it (\"" + field.getText() + "\")");
			} else if (!field.selected()) {
				fail("right click on the structure search did not select it");
			} else if (all <= narrowed) {
				fail("the emptied structure search did not show every structure (" + narrowed + " before, " + all + " after)");
			}
			gui.onWidgetDeselected(field);
		}
		//ordinary old text fields (names, numbers) keep their text on a right click, selected or not, twice
		for (net.shadowmage.ancientwarfare.core.gui.elements.GuiElement element : new ArrayList<>(gui.getElementsForChecks())) {
			if (element instanceof net.shadowmage.ancientwarfare.core.gui.elements.Text field && !field.isSearch() && field.isVisibleForChecks()) {
				String before = field.getText();
				field.setText(before.isEmpty() ? "7" : before);
				String probe = field.getText(); //as the field holds it (a number field formats it)
				int[] b = field.getBoundsForChecks();
				gui.onWidgetSelected(field);
				rightClick(gui, b[0] + b[2] / 2, b[1] + b[3] / 2);
				rightClick(gui, b[0] + b[2] / 2, b[1] + b[3] / 2);
				if (!field.getText().equals(probe)) {
					String kind = field instanceof net.shadowmage.ancientwarfare.core.gui.elements.NumberInput ? "number" : "text";
					fail("a right click emptied an ordinary " + kind + " field: " + describe(field));
				}
				field.setText(before);
				gui.onWidgetDeselected(field);
			}
		}
		//ordinary text boxes (names, numbers) keep their text on a right click
		for (net.minecraft.client.gui.components.AbstractWidget widget : gui.getVanillaWidgetsForChecks()) {
			if (widget instanceof net.minecraft.client.gui.components.EditBox box && box.isVisible() && box.isActive()
					&& !(box instanceof net.shadowmage.ancientwarfare.core.gui.kit.SearchField)) {
				String before = box.getValue();
				String probe = before.isEmpty() ? "7" : before;
				box.setValue(probe);
				if (box.getValue().equals(probe)) {
					rightClick(gui, box.getX() + box.getWidth() / 2, box.getY() + box.getHeight() / 2);
					if (!box.getValue().equals(probe)) {
						fail("a right click emptied an ordinary text box: " + describe(box));
					}
				}
				box.setValue(before);
				box.setFocused(false);
				gui.setFocused(null);
			}
		}
	}

	private static void rightClick(Screen screen, int x, int y) {
		screen.mouseClicked(x, y, org.lwjgl.glfw.GLFW.GLFW_MOUSE_BUTTON_RIGHT);
		screen.mouseReleased(x, y, org.lwjgl.glfw.GLFW.GLFW_MOUSE_BUTTON_RIGHT);
	}

	/*
	 * The inventory key closes every screen like Escape, except while a text field has the keyboard:
	 * with the screen's first old text field selected the key must leave the screen open; then, with nothing selected, it
	 * must close it (or, for a dialog of another screen, go back to that one).
	 */
	/* true when the key was pressed with nothing selected (KEY_CLOSING then waits for the screen to go) */
	private static boolean checkInventoryKey(Minecraft mc) {
		if (!(mc.screen instanceof net.shadowmage.ancientwarfare.core.gui.GuiContainerBase<?> gui)) {
			return false;
		}
		int key = mc.options.keyInventory.getKey().getValue();
		net.shadowmage.ancientwarfare.core.gui.elements.Text field = null;
		for (net.shadowmage.ancientwarfare.core.gui.elements.GuiElement element : gui.getElementsForChecks()) {
			if (element instanceof net.shadowmage.ancientwarfare.core.gui.elements.Text text) {
				field = text;
				break;
			}
		}
		if (field != null) {
			gui.onWidgetSelected(field);
			gui.keyPressed(key, 0, 0);
			if (mc.screen != gui) {
				fail("the inventory key closed the screen while a text field had the keyboard");
				return false;
			}
			//Tab leaves the field: it is no longer selected, and Esc then does not close the screen
			gui.keyPressed(org.lwjgl.glfw.GLFW.GLFW_KEY_TAB, 0, 0);
			if (field.selected()) {
				fail("Tab did not leave the selected text field");
				gui.onWidgetDeselected(field);
			}
			gui.onWidgetSelected(field);
			gui.keyPressed(org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE, 0, 0);
			if (mc.screen != gui) {
				fail("Esc in a selected text field closed the screen (it should only leave the field)");
				return false;
			}
			if (field.selected()) {
				fail("Esc did not leave the selected text field");
				gui.onWidgetDeselected(field);
			}
		}
		//the same for a vanilla EditBox that takes text, not a value field
		for (net.minecraft.client.gui.components.events.GuiEventListener child : gui.children()) {
			if (child instanceof net.minecraft.client.gui.components.EditBox box && box.isVisible()
					&& !(box instanceof net.shadowmage.ancientwarfare.core.gui.kit.ValueField)) {
				gui.setFocused(box);
				box.setFocused(true);
				if (!box.canConsumeInput()) {
					box.setFocused(false);
					gui.setFocused(null);
					continue; //not editable: no text goes in
				}
				gui.keyPressed(org.lwjgl.glfw.GLFW.GLFW_KEY_TAB, 0, 0);
				if (box.isFocused()) {
					fail("Tab did not leave the text box");
				}
				gui.setFocused(box);
				box.setFocused(true);
				gui.keyPressed(org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE, 0, 0);
				if (mc.screen != gui) {
					fail("Esc in a text box closed the screen (it should only leave the box)");
					return false;
				}
				if (box.isFocused()) {
					fail("Esc did not leave the text box");
				}
				gui.setFocused(null);
				box.setFocused(false);
				break;
			}
		}
		gui.keyPressed(key, 0, 0);
		return true;
	}

	private static void close(Minecraft mc) {
		if (mc.player != null) {
			mc.player.closeContainer();
		}
		ticks = 0;
		state = State.CLOSING;
	}

	/*
	 * Inventory Profiles Next hints (IpnHints): a screen whose menu has no slots must be in NO_SLOT_SCREENS (else IPN
	 * shows its buttons beside it), and a screen in that list must have no slots (else IPN would sort our side).
	 */
	private static void checkIpnHint(@Nullable Screen screen) {
		if (!(screen instanceof net.shadowmage.ancientwarfare.core.gui.GuiContainerBase<?> gui)) {
			return;
		}
		if (net.shadowmage.ancientwarfare.core.compat.ipn.IpnHints.SLOTS_VARY.contains(screen.getClass().getName())) {
			return;
		}
		boolean noSlots = gui.getContainer().slots.isEmpty();
		boolean listed = net.shadowmage.ancientwarfare.core.compat.ipn.IpnHints.NO_SLOT_SCREENS.contains(screen.getClass().getName());
		if (noSlots != listed) {
			fail("IPN hints: " + screen.getClass().getName() + (noSlots ? " has no slots but is not in" : " has slots but is in") + " IpnHints.NO_SLOT_SCREENS");
		}
	}

	/*
	 * Every shown scroll bar of a list longer than its room: a left click on the thumb (at the top), a drag to the
	 * track's bottom and a release, all through the screen's own mouse methods, must move the list; afterwards the
	 * screen must not be left dragging (a later drag on a slot must stay the slots'). The list goes back to the top.
	 */
	private static void checkScrollDrag(@Nullable Screen screen) {
		if (!(screen instanceof net.shadowmage.ancientwarfare.core.gui.GuiContainerBase<?> gui)) {
			return;
		}
		for (net.minecraft.client.gui.components.events.GuiEventListener child : new ArrayList<>(gui.children())) {
			if (!(child instanceof net.shadowmage.ancientwarfare.core.gui.kit.RowScroll scroll) || !scroll.visible || !scroll.scrolls()) {
				continue;
			}
			scroll.scrollTo(0);
			double x = scroll.getX() + 2;
			double y = scroll.getY() + 2;
			double bottom = scroll.getY() + scroll.getHeight() - 1;
			gui.mouseClicked(x, y, 0);
			int afterClick = scroll.first();
			gui.mouseDragged(x, (y + bottom) / 2, 0, 0, (bottom - y) / 2);
			gui.mouseDragged(x, bottom, 0, 0, (bottom - y) / 2);
			int afterDrag = scroll.first();
			gui.mouseReleased(x, bottom, 0);
			AncientWarfare.LOG.info("[showcase] scroll drag {}: first row {} after the click, {} after the drag", entries.get(index).name(), afterClick, afterDrag);
			if (afterDrag <= afterClick) {
				fail("dragging the scroll thumb did not move the list (first row " + afterClick + " after the click, " + afterDrag + " after the drag)");
			}
			if (gui.isDragging()) {
				fail("the screen is still dragging after the scroll thumb was released");
			}
			scroll.scrollTo(0);
		}
	}

	private static void fail(String what) {
		synchronized (failures) {
			failures.add("gui__" + entries.get(index).name() + ": " + what);
		}
	}

	/* ---------------------------------------- server side helpers ---------------------------------------- */

	private static void clearStage(ServerLevel level, ServerPlayer player) {
		for (Entity e : level.getEntities((Entity) null, new AABB(POS).inflate(12), e -> !(e instanceof Player))) {
			e.discard();
		}
		for (BlockPos pos : BlockPos.betweenClosed(POS.getX() - 2, POS.getY(), POS.getZ() - 2, POS.getX() + 2, POS.getY() + 2, POS.getZ() + 2)) {
			if (!level.getBlockState(pos).isAir()) {
				level.removeBlockEntity(pos);
				level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2 | 16);
			}
		}
		player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
	}

	private static ResourceLocation rl(String path) {
		return ResourceLocation.fromNamespaceAndPath(AncientWarfare.MOD_ID, path);
	}

	private static int[] at(BlockPos pos) {
		return new int[] {pos.getX(), pos.getY(), pos.getZ()};
	}

	/* a mailbox with this name and target; its name list (public, or the owner's when priv) holds exactly names; sides
	   1 = front reaches the received slots, back the send slots, the bottom the received slots. A box with mail to send
	   really sends it, and a name with mail on the way cannot be deleted: such a subject uses a private box, so the
	   public list of the next subjects stays as they set it */
	private static int[] mailbox(ServerLevel level, ServerPlayer player, @Nullable String name, @Nullable String target, String[] names,
			boolean mail, int sides, boolean priv) {
		int[] at = place(level, player, "mailbox");
		net.shadowmage.ancientwarfare.automation.gamedata.MailboxData data =
				net.shadowmage.ancientwarfare.core.gamedata.AWGameData.INSTANCE.getData(level, net.shadowmage.ancientwarfare.automation.gamedata.MailboxData.class);
		String owner = level.getBlockEntity(POS) instanceof net.shadowmage.ancientwarfare.automation.tile.TileMailbox placed ? placed.getOwner().getName() : player.getName().getString();
		for (String old : data.getPublicBoxNames()) {
			data.deleteMailbox(null, old);
		}
		for (String old : data.getPrivateBoxNames(owner)) {
			data.deleteMailbox(owner, old);
		}
		for (String n : names) {
			data.addMailbox(priv ? owner : null, n);
		}
		if (level.getBlockEntity(POS) instanceof net.shadowmage.ancientwarfare.automation.tile.TileMailbox box) {
			box.setPrivateBox(priv);
			box.setMailboxName(name);
			box.setTargetName(target);
			for (int i = 0; i < 18; i++) {
				box.receivedInventory.setStackInSlot(i, ItemStack.EMPTY);
				box.sendInventory.setStackInSlot(i, ItemStack.EMPTY);
			}
			if (mail) {
				box.receivedInventory.setStackInSlot(0, new ItemStack(Items.PAPER, 3));
				box.sendInventory.setStackInSlot(1, new ItemStack(Items.WHEAT, 64));
			}
			box.receivedSides.clear();
			box.sendSides.clear();
			if (sides == 1) {
				net.minecraft.core.Direction facing = box.getPrimaryFacing();
				box.receivedSides.add(facing);
				box.sendSides.add(facing.getOpposite());
				box.receivedSides.add(net.minecraft.core.Direction.DOWN);
			}
			box.onSidesChanged();
		}
		return at;
	}

	private static Screen mailboxTab(Screen screen, int tab) {
		((GuiMailboxInventory) screen).tabForChecks(tab);
		return screen;
	}

	/* a drafting station with this structure (null: none), started or not, finished with a full Output, and a needed list
	   of 15 entries (one item can have several full stacks) of which percentUsed are used; the state is loaded as a save would hold it */
	private static int[] drafting(ServerLevel level, ServerPlayer player, @Nullable String name, boolean started, boolean finished, int percentUsed) {
		int[] at = place(level, player, "drafting_station");
		if (level.getBlockEntity(POS) instanceof net.shadowmage.ancientwarfare.structure.tile.TileDraftingStation station) {
			CompoundTag tag = station.saveWithFullMetadata(level.registryAccess());
			tag.remove("structureName");
			net.minecraft.nbt.ListTag list = new net.minecraft.nbt.ListTag();
			int total = 0;
			if (name != null) {
				tag.putString("structureName", name);
				//a template's list holds one entry per full stack (at most 64), so one item can have several
				net.minecraft.world.item.Item[] items = {Items.OAK_PLANKS, Items.OAK_PLANKS, Items.OAK_PLANKS, Items.COBBLESTONE, Items.COBBLESTONE, Items.OAK_LOG,
						Items.GLASS_PANE, Items.OAK_STAIRS, Items.OAK_SLAB, Items.TORCH, Items.OAK_DOOR, Items.OAK_FENCE, Items.HAY_BLOCK, Items.STONE_BRICKS,
						Items.WHITE_WOOL};
				int[] counts = {64, 64, 52, 64, 32, 40, 24, 22, 16, 8, 2, 30, 6, 64, 12};
				for (int c : counts) {
					total += c;
				}
				int left = finished ? 0 : total - total * percentUsed / 100;
				for (int i = 0; i < items.length && left > 0; i++) {
					//the used part is taken from the first kinds
					int need = Math.max(0, counts[i] - Math.max(0, (total - left) - sum(counts, i)));
					need = Math.min(need, counts[i]);
					if (need <= 0) {
						continue;
					}
					CompoundTag entry = new CompoundTag();
					entry.put("stackRequired", net.shadowmage.ancientwarfare.core.util.NBTHelper.writeItemStack(new ItemStack(items[i], need)));
					list.add(entry);
				}
			}
			tag.put("buildResources", list);
			tag.putInt("totalTime", total);
			tag.putInt("remainingTime", total);
			tag.putBoolean("isStarted", started);
			tag.putBoolean("isFinished", finished);
			station.loadWithComponents(tag, level.registryAccess());
			for (int i = 0; i < 27; i++) {
				station.inputSlots.setStackInSlot(i, ItemStack.EMPTY);
			}
			station.outputSlot.setStackInSlot(0, finished ? new ItemStack(net.shadowmage.ancientwarfare.structure.init.AWStructureBlocks.STRUCTURE_BUILDER_TICKED.get()) : ItemStack.EMPTY);
			if (started && !finished) {
				station.inputSlots.setStackInSlot(0, new ItemStack(Items.DIRT, 64)); //nothing it needs: the picture stays at 40 %
			}
		}
		return at;
	}

	private static int sum(int[] counts, int before) {
		int s = 0;
		for (int i = 0; i < before; i++) {
			s += counts[i];
		}
		return s;
	}

	/* the Served list: Edda (archer, no bow in stock), Bram (soldier T2, no helmet), Oswin (medic, armed), Tove (archer, own gear), Hartwig (soldier, can't reach), Ilse (miner, armed) */
	private static int[] armouryServed(ServerLevel l, ServerPlayer p) {
		BlockPos control = POS.offset(-4, 0, 0);
		BlockPos storage = POS.offset(-2, 0, 0);
		l.setBlock(control, net.shadowmage.ancientwarfare.automation.init.AWAutomationBlocks.WAREHOUSE_CONTROL.get().defaultBlockState(), 3);
		l.setBlock(storage, net.shadowmage.ancientwarfare.automation.init.AWAutomationBlocks.WAREHOUSE_STORAGE.get().defaultBlockState(), 3);
		int[] at = place(l, p, "armoury");
		net.shadowmage.ancientwarfare.automation.tile.warehouse2.TileWarehouse warehouse = (net.shadowmage.ancientwarfare.automation.tile.warehouse2.TileWarehouse) l.getBlockEntity(control);
		net.shadowmage.ancientwarfare.automation.armoury.TileArmoury armoury = (net.shadowmage.ancientwarfare.automation.armoury.TileArmoury) l.getBlockEntity(POS);
		armoury.setOwner(p);
		warehouse.setOwner(p);
		warehouse.setBounds(storage, POS.offset(2, 0, 2));
		warehouse.addControlledTile((net.shadowmage.ancientwarfare.automation.tile.warehouse2.IControlledTile) l.getBlockEntity(storage));
		warehouse.addControlledTile(armoury);
		warehouse.tryAdd(new ItemStack(net.minecraft.world.item.Items.IRON_HELMET));
		Object[][] npcs = {{"Edda", "aw_npc_combat", "archer", 1}, {"Bram", "aw_npc_combat", "soldier", 2}, {"Oswin", "aw_npc_combat", "medic", 1},
				{"Tove", "aw_npc_combat", "archer", 3}, {"Hartwig Ironside", "aw_npc_combat", "soldier", 2}, {"Ilse", "aw_npc_worker", "miner", 1}};
		for (int i = 0; i < npcs.length; i++) {
			Entity e = spawn(l, p, (String) npcs[i][1], null);
			if (!(e instanceof net.shadowmage.ancientwarfare.npc.entity.NpcPlayerOwned npc)) {
				continue;
			}
			npc.moveTo(POS.getX() + 0.5 + i, POS.getY(), POS.getZ() + 3.5, 0F, 0F);
			npc.setCustomName(net.minecraft.network.chat.Component.literal((String) npcs[i][0]));
			npc.setNpcClass((String) npcs[i][2]);
			npc.setTier((Integer) npcs[i][3]);
			net.minecraft.world.entity.EquipmentSlot[] armour = {net.minecraft.world.entity.EquipmentSlot.HEAD, net.minecraft.world.entity.EquipmentSlot.CHEST,
					net.minecraft.world.entity.EquipmentSlot.LEGS, net.minecraft.world.entity.EquipmentSlot.FEET};
			net.minecraft.world.item.Item[] iron = {net.minecraft.world.item.Items.IRON_HELMET, net.minecraft.world.item.Items.IRON_CHESTPLATE,
					net.minecraft.world.item.Items.IRON_LEGGINGS, net.minecraft.world.item.Items.IRON_BOOTS};
			switch (i) {
				case 1, 4 -> {
					npc.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND, new ItemStack(net.minecraft.world.item.Items.IRON_SWORD));
					npc.setItemSlot(net.minecraft.world.entity.EquipmentSlot.OFFHAND, new ItemStack(net.minecraft.world.item.Items.SHIELD));
					for (int k = 1; k < 4; k++) {
						npc.setItemSlot(armour[k], new ItemStack(iron[k]));
					}
					if (i == 4) {
						npc.armouryUnreachable = true;
						npc.armouryCooldownUntil = l.getGameTime() + 6000;
					}
				}
				case 2 -> {
					npc.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND, new ItemStack(net.minecraft.world.item.Items.IRON_AXE));
					npc.setItemSlot(net.minecraft.world.entity.EquipmentSlot.OFFHAND, new ItemStack(net.minecraft.world.item.Items.SHIELD));
					for (int k = 0; k < 4; k++) {
						npc.setItemSlot(armour[k], new ItemStack(iron[k]));
					}
				}
				case 3 -> npc.setUseArmoury(false);
				case 5 -> npc.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND, new ItemStack(net.minecraft.world.item.Items.IRON_PICKAXE));
				default -> {
				}
			}
		}
		return at;
	}

	/* a warehouse around POS (control, one storage block) for the port and interface subjects */
	private static net.shadowmage.ancientwarfare.automation.tile.warehouse2.TileWarehouse portWarehouse(ServerLevel l, ServerPlayer p) {
		BlockPos control = POS.offset(-4, 0, 0);
		BlockPos storage = POS.offset(-2, 0, 0);
		l.setBlock(control, net.shadowmage.ancientwarfare.automation.init.AWAutomationBlocks.WAREHOUSE_CONTROL.get().defaultBlockState(), 3);
		l.setBlock(storage, net.shadowmage.ancientwarfare.automation.init.AWAutomationBlocks.WAREHOUSE_STORAGE.get().defaultBlockState(), 3);
		net.shadowmage.ancientwarfare.automation.tile.warehouse2.TileWarehouse warehouse = (net.shadowmage.ancientwarfare.automation.tile.warehouse2.TileWarehouse) l.getBlockEntity(control);
		warehouse.setOwner(p);
		warehouse.setBounds(storage, POS.offset(2, 0, 2));
		warehouse.addControlledTile((net.shadowmage.ancientwarfare.automation.tile.warehouse2.IControlledTile) l.getBlockEntity(storage));
		return warehouse;
	}

	/* a capital hall of a 160 x 40 x 160 Empire town; owner null = unclaimed */
	private static int[] capitalHall(ServerLevel level, ServerPlayer player, @Nullable String owner) {
		int[] at = place(level, player, "capital_hall");
		if (level.getBlockEntity(POS) instanceof net.shadowmage.ancientwarfare.npc.tile.TileCapitalHall hall) {
			hall.setCapital("EmpireWalledCity", POS.offset(-80, -10, -80), POS.offset(79, 29, 79));
			hall.setOwner(owner == null ? net.shadowmage.ancientwarfare.core.owner.Owner.EMPTY
					: owner.equals(player.getGameProfile().getName()) ? new net.shadowmage.ancientwarfare.core.owner.Owner(player)
					: new net.shadowmage.ancientwarfare.core.owner.Owner(level, owner));
		}
		return at;
	}

	/*
	 * the Recruit tab of a Norska capital with a made-up quote: refusal, the holder's side (have-counts, warehouse, pop) or
	 * not, creative (free), a warehouse of another team member or none, and a click's result ("" none)
	 */
	private static Screen recruitTab(Screen s, String refusal, boolean side, boolean free, boolean warehouse, String result) {
		net.minecraft.nbt.CompoundTag q = new net.minecraft.nbt.CompoundTag();
		q.putString("unit", "warband");
		q.putString("refusal", refusal);
		q.putString("holder", "Steve_the_Long16");
		net.minecraft.nbt.ListTag items = new net.minecraft.nbt.ListTag();
		String[][] cost = {{"minecraft:iron_axe", "1", "1"}, {"minecraft:gold_ingot", "4", "2"}, {"ancientwarfare:food_bundle", "1", "1"}};
		for (String[] c : cost) {
			net.minecraft.nbt.CompoundTag t = new net.minecraft.nbt.CompoundTag();
			t.putString("item", c[0]);
			t.putString("id", c[0]);
			t.putInt("count", Integer.parseInt(c[1]));
			if (side) {
				t.putInt("have", "ITEMS".equals(refusal) ? Integer.parseInt(c[2]) : Integer.parseInt(c[1]));
			}
			items.add(t);
		}
		q.put("items", items);
		if (side) {
			q.putBoolean("free", free);
			if (warehouse) {
				q.putIntArray("warehouse", new int[] {-31234, -64, -31234});
				q.putString("warehouseOwner", "Steve_the_Long16");
			}
			q.putString("payFrom", "inventory_then_warehouse");
			q.putInt("pop", 41);
			q.putInt("cap", 250);
		}
		((GuiTownHallInventory) s).recruitForChecks(new net.shadowmage.ancientwarfare.npc.gamedata.CapitalTag("NorskaWalledTown", true, "Steve_the_Long16", 0,
				"guistrings.capital.title.norska", true, "warband"), q, result);
		return s;
	}

	/* the NPCs tab with n sample rows around the hall (medics together, a long name, one at the hall), cut rows left out */
	private static Screen npcsTab(Screen s, int n, int cut, String result) {
		GuiTownHallInventory g = (GuiTownHallInventory) s;
		BlockPos h = g.getContainer().tileEntity.getBlockPos();
		Object[][] sample = {
				{"", "combat", "medic", 1, 0}, {"Sister Hildegard", "combat", "medic", 40, -30}, {"", "combat", "medic", -900, -900},
				{"Bartholomew the Unwavering Shieldbearer", "combat", "soldier", 12, 5}, {"", "combat", "soldier", 0, 29999},
				{"", "worker", "miner", -250, 60}, {"Jo", "courier", "", 300, 300}};
		List<net.shadowmage.ancientwarfare.npc.gamedata.HallFind.Row> rows = new java.util.ArrayList<>();
		for (int i = 0; i < n && i < sample.length; i++) {
			Object[] r = sample[i];
			rows.add(new net.shadowmage.ancientwarfare.npc.gamedata.HallFind.Row(java.util.UUID.nameUUIDFromBytes(("npc" + i).getBytes()), (String) r[0], (String) r[1],
					(String) r[2], "", h.getX() + (int) r[3], h.getY(), h.getZ() + (int) r[4]));
		}
		g.npcsForChecks(rows, cut, result);
		return s;
	}

	/* the NPCs tab with 2 loaded rows, then 4 not loaded ("last seen": a medic far off, a long name, one at the hall, the longest distance) */
	private static Screen npcsLastSeen(Screen s) {
		GuiTownHallInventory g = (GuiTownHallInventory) s;
		BlockPos h = g.getContainer().tileEntity.getBlockPos();
		Object[][] sample = {
				{"", "combat", "medic", 1, 0, true}, {"Sister Hildegard", "combat", "medic", 40, -30, true},
				{"", "combat", "medic", -300, 20, false}, {"Bartholomew the Unwavering Shieldbearer", "combat", "medic", 250, 260, false},
				{"", "worker", "miner", 0, 1, false}, {"Jo", "combat", "soldier", -29999, -29999, false}};
		List<net.shadowmage.ancientwarfare.npc.gamedata.HallFind.Row> rows = new java.util.ArrayList<>();
		for (int i = 0; i < sample.length; i++) {
			Object[] r = sample[i];
			rows.add(new net.shadowmage.ancientwarfare.npc.gamedata.HallFind.Row(java.util.UUID.nameUUIDFromBytes(("npc" + i).getBytes()), (String) r[0], (String) r[1],
					(String) r[2], "", h.getX() + (int) r[3], h.getY(), h.getZ() + (int) r[4], (boolean) r[5], 1000));
		}
		g.npcsForChecks(rows, 0, "");
		return s;
	}

	/* a Find answer "found" for the first row, delivered as the server sends it, then the server's list refresh */
	private static Screen npcsFoundAnswer(Screen s) {
		GuiTownHallInventory g = (GuiTownHallInventory) s;
		net.shadowmage.ancientwarfare.npc.container.ContainerTownHall c = g.getContainer();
		c.npcsForChecks = false;
		net.shadowmage.ancientwarfare.npc.gamedata.HallFind.Row row = c.npcRows.get(0);
		net.minecraft.nbt.CompoundTag answer = new net.minecraft.nbt.CompoundTag();
		answer.put("id", net.minecraft.nbt.NbtUtils.createUUID(row.id()));
		answer.putString("result", "found");
		answer.putInt("x", row.x());
		answer.putInt("y", row.y());
		answer.putInt("z", row.z());
		net.minecraft.nbt.CompoundTag reply = new net.minecraft.nbt.CompoundTag();
		reply.put("npcFound", answer);
		c.handlePacketData(reply);
		//the answer must be on the strip for its 4 s whether the cursor is away, on a row or on a Find button
		String want = net.minecraft.client.resources.language.I18n.get("guistrings.npc.th.np.s.found");
		List<String> strips = g.npcStripsForChecks();
		if (!strips.stream().allMatch(want::equals)) {
			fail("Find result not on the strip (idle, row, Find button): " + strips);
		}
		return s;
	}

	private static Screen capitalView(Screen s, boolean creative, boolean claimed) {
		net.shadowmage.ancientwarfare.npc.gui.CapitalTabPainter.creativeForChecks = creative;
		((net.shadowmage.ancientwarfare.npc.gui.GuiCapitalView) s).capitalForChecks(new net.shadowmage.ancientwarfare.npc.gamedata.CapitalTag("EmpireWalledCity", claimed,
				claimed ? "Steve_the_Long16" : "", 4, "guistrings.capital.title.empire", true));
		return s;
	}

	private static int[] place(ServerLevel level, ServerPlayer player, String path) {
		return place(level, player, BuiltInRegistries.BLOCK.get(rl(path)).defaultBlockState());
	}

	private static int[] place(ServerLevel level, ServerPlayer player, BlockState state) {
		if (state.isAir()) {
			throw new IllegalStateException("block not registered");
		}
		level.setBlock(POS, state, 3);
		BlockEntity te = level.getBlockEntity(POS);
		if (te instanceof TileOwned owned) {
			owned.setOwner(player);
		} else if (te instanceof TileWorksiteBase worksite) {
			worksite.setOwner(player);
		}
		if (te instanceof IBoundedSite site && !site.hasWorkBounds()) {
			site.setBounds(POS.offset(-2, 0, -5), POS.offset(2, 0, -1));
		}
		return at(POS);
	}

	private static ItemStack held(ServerPlayer player, String path) {
		ItemStack stack = new ItemStack(BuiltInRegistries.ITEM.get(rl(path)));
		if (stack.isEmpty()) {
			throw new IllegalStateException("item not registered: " + path);
		}
		player.setItemInHand(InteractionHand.MAIN_HAND, stack);
		return stack;
	}

	private static Entity spawn(ServerLevel level, ServerPlayer player, String path, @Nullable CompoundTag extra) {
		EntityType<?> type = BuiltInRegistries.ENTITY_TYPE.getOptional(rl(path)).orElseThrow(() -> new IllegalStateException("entity not registered: " + path));
		Entity entity = type.create(level);
		if (entity == null) {
			throw new IllegalStateException("EntityType.create returned null");
		}
		if (extra != null) {
			CompoundTag merged = entity.saveWithoutId(new CompoundTag());
			merged.merge(extra);
			entity.load(merged);
		}
		entity.moveTo(POS.getX() + 0.5, POS.getY(), POS.getZ() + 0.5, 0F, 0F);
		if (entity instanceof Mob mob) {
			mob.setNoAi(true);
			mob.setPersistenceRequired();
		}
		entity.setSilent(true);
		if (entity instanceof NpcBase npc && extra == null) {
			npc.setOwner(player);
		}
		level.addFreshEntity(entity);
		return entity;
	}

	/* a siege weapon beside the player; with ammo: two of the types it fires loaded (the rest show 0 on the Ammo tab) */
	private static int[] vehicle(ServerLevel level, ServerPlayer player, net.shadowmage.ancientwarfare.vehicle.entity.IVehicleType type, boolean ammo) {
		net.shadowmage.ancientwarfare.vehicle.entity.VehicleBase vehicle = net.shadowmage.ancientwarfare.vehicle.entity.types.VehicleType
				.getVehicleForType(level, type.getGlobalVehicleType(), 0).orElseThrow(() -> new IllegalStateException("no vehicle of type " + type));
		vehicle.moveTo(POS.getX() + 0.5, POS.getY(), POS.getZ() + 0.5, 0F, 0F);
		level.addFreshEntity(vehicle);
		if (ammo) {
			List<net.shadowmage.ancientwarfare.vehicle.missiles.IAmmo> types = vehicle.vehicleType.getValidAmmoTypes();
			for (int i = 0; i < Math.min(2, types.size()); i++) {
				net.minecraft.world.item.Item item = net.shadowmage.ancientwarfare.vehicle.registry.AmmoRegistry.getItemForAmmo(types.get(i));
				if (item != null) {
					vehicle.inventory.ammoInventory.insertItem(i, new ItemStack(item, 16 * (i + 1)), false);
				}
			}
			vehicle.ammoHelper.updateAmmoCounts();
		}
		return new int[] {vehicle.getId(), 0, 0};
	}

	private static int[] npc(ServerLevel level, ServerPlayer player, String path) {
		return new int[] {spawn(level, player, path, null).getId(), 0, 0};
	}

	private static CompoundTag faction() {
		CompoundTag nbt = new CompoundTag();
		nbt.putString("factionName", new TreeSet<>(FactionRegistry.getFactionNames()).first());
		return nbt;
	}

	/* an advanced spawner without spawn groups removes itself on its first update: give it the default settings of the item */
	/* a work order in the hand with points: the crop farm, then other blocks beside it; far: the last point far away */
	private static int[] workOrder(ServerLevel level, ServerPlayer player, int points, boolean timed, int ticks, boolean far) {
		place(level, player, "crop_farm");
		ItemStack stack = held(player, "work_order");
		WorkOrder order = WorkOrder.getWorkOrder(stack);
		net.minecraft.world.level.block.Block[] blocks = {net.minecraft.world.level.block.Blocks.CHEST, net.minecraft.world.level.block.Blocks.BARREL,
				net.minecraft.world.level.block.Blocks.FURNACE, net.minecraft.world.level.block.Blocks.CRAFTING_TABLE, net.minecraft.world.level.block.Blocks.HAY_BLOCK,
				net.minecraft.world.level.block.Blocks.COMPOSTER, net.minecraft.world.level.block.Blocks.BOOKSHELF};
		for (int i = 0; i < points; i++) {
			net.minecraft.core.BlockPos at = i == 0 ? POS : POS.offset(2 + i, 0, 0);
			if (far && i == points - 1) {
				at = POS.offset(20000, 0, 20000);
			} else if (i > 0) {
				level.setBlockAndUpdate(at, blocks[(i - 1) % blocks.length].defaultBlockState());
			}
			order.addWorkPosition(level, at);
			order.getEntries().get(i).setWorkLength(ticks + i * 600);
		}
		if (timed) {
			order.togglePriority(); //route -> timed
		}
		order.write(stack);
		player.setItemInHand(InteractionHand.MAIN_HAND, stack);
		return new int[3];
	}

	/* a trade order: trades (the first full), stops (the last far away), a deposit place and entries in both lists */
	private static int[] tradeOrder(ServerLevel level, ServerPlayer player, int tradeCount, int stops, int entries) {
		chest(level);
		ItemStack stack = held(player, "trade_order");
		TradeOrder order = TradeOrder.getTradeOrder(stack);
		net.minecraft.world.item.Item[] items = {Items.EMERALD, Items.BREAD, Items.IRON_INGOT, Items.WHEAT, Items.COAL, Items.APPLE, Items.LEATHER, Items.PAPER, Items.STICK};
		for (int t = 0; t < tradeCount; t++) {
			order.getTradeList().addNewTrade();
			for (int i = 0; i < (t == 0 ? 9 : t == 4 ? 0 : 1); i++) {
				order.getTradeList().get(t).setInputStack(i, new ItemStack(items[(i + t) % items.length], 1 + i));
				order.getTradeList().get(t).setOutputStack(i, new ItemStack(items[(i + t + 3) % items.length], 2 + i));
			}
		}
		for (int i = 0; i < stops; i++) {
			order.getRoute().addRoutePoint(i == 0 ? POS : POS.offset(4 * i, 0, i == stops - 1 ? 20000 : 0));
		}
		order.getRoute().setUpkeep(1, true);
		order.getRoute().setPointDelay(2, 90 * 20);
		order.getRestockData().setDepositPoint(POS, Direction.UP);
		for (int i = 0; i < entries; i++) {
			order.getRestockData().addDepositEntry();
			order.getRestockData().getDepositList().get(i).setFilter(new ItemStack(items[i], 16));
			for (int k = 0; k < i % 3; k++) {
				order.getRestockData().getDepositList().get(i).toggleType();
			}
		}
		for (int i = 0; i < entries; i++) {
			order.getRestockData().addWithdrawEntry();
			order.getRestockData().getWithdrawList().get(i).setFilter(new ItemStack(items[i + 4], 32));
			if (i % 2 == 1) {
				order.getRestockData().getWithdrawList().get(i).toggleType();
			}
		}
		order.write(stack);
		player.setItemInHand(InteractionHand.MAIN_HAND, stack);
		return new int[3];
	}

	/* a town hall with n death notices, oldest first as the tile keeps them; every third one raised, one unnamed */
	private static int[] townHallDeaths(ServerLevel level, ServerPlayer player, int n) {
		int[] at = place(level, player, "town_hall");
		if (level.getBlockEntity(POS) instanceof net.shadowmage.ancientwarfare.npc.tile.TileTownHall townHall) {
			String[][] npcs = {{"worker.farmer", "Ada"}, {"combat.soldier", ""}, {"courier", "Bertram of the Long Road"}, {"combat.archer", "Cy"}};
			String[] causes = {"mob", "arrow", "fall", "outOfWorld", "explosion.player"};
			for (int i = 0; i < n; i++) {
				CompoundTag tag = new CompoundTag();
				tag.put("spawnerStack", new CompoundTag());
				tag.putString("npcType", npcs[i % npcs.length][0]);
				tag.putString("npcName", npcs[i % npcs.length][1]);
				tag.putString("deathCause", causes[i % causes.length]);
				tag.putBoolean("resurrected", i % 3 == 2);
				tag.putBoolean("canRes", true);
				tag.putIntArray("pos", new int[] {10 * i - 1200, 64, -30000 + i});
				townHall.getDeathList().add(new net.shadowmage.ancientwarfare.npc.tile.TileTownHall.NpcDeathEntry(tag));
			}
		}
		return at;
	}

	/* 40 kinds of plain items, the same every run */
	private static List<net.minecraft.world.item.Item> stockItems() {
		List<net.minecraft.world.item.Item> items = new ArrayList<>();
		for (net.minecraft.world.item.Item item : List.of(Items.COBBLESTONE, Items.DIRT, Items.OAK_LOG, Items.OAK_PLANKS, Items.STICK, Items.IRON_INGOT, Items.GOLD_INGOT,
				Items.COPPER_INGOT, Items.COAL, Items.CHARCOAL, Items.WHEAT, Items.WHEAT_SEEDS, Items.BREAD, Items.APPLE, Items.CARROT, Items.POTATO, Items.BEETROOT,
				Items.LEATHER, Items.STRING, Items.FEATHER, Items.FLINT, Items.GRAVEL, Items.SAND, Items.GLASS, Items.CLAY_BALL, Items.BRICK, Items.REDSTONE, Items.LAPIS_LAZULI,
				Items.DIAMOND, Items.EMERALD, Items.BONE, Items.ROTTEN_FLESH, Items.ARROW, Items.PAPER, Items.BOOK, Items.SUGAR_CANE, Items.EGG, Items.WHITE_WOOL,
				Items.TORCH, Items.IRON_SWORD)) {
			items.add(item);
		}
		return items;
	}

	/* a large storage block at pos with the 40 kinds, some in big numbers (1.2k, 34k on the slots) */
	private static int[] storageWithItems(ServerLevel level, ServerPlayer player, BlockPos pos) {
		level.setBlock(pos, BuiltInRegistries.BLOCK.get(rl("warehouse_storage")).defaultBlockState()
				.setValue(net.shadowmage.ancientwarfare.automation.block.BlockWarehouseStorage.SIZE, net.shadowmage.ancientwarfare.automation.block.BlockWarehouseStorage.Size.LARGE), 3);
		if (level.getBlockEntity(pos) instanceof net.shadowmage.ancientwarfare.automation.tile.warehouse2.TileWarehouseStorage storage) {
			List<net.minecraft.world.item.Item> items = stockItems();
			for (int i = 0; i < items.size(); i++) {
				//1234 and 640 for the shortened counts; the rest small, so 40 kinds fit a large block (1728)
				int count = i == 0 ? 1234 : i == 1 ? 64 : 1 + i % 12;
				for (int left = count; left > 0; left -= 64) {
					storage.tryAdd(new ItemStack(items.get(i), Math.min(64, Math.min(left, items.get(i).getDefaultMaxStackSize()))));
				}
			}
		}
		return at(pos);
	}

	/* a warehouse control at POS with a filled large storage block inside its area */
	private static int[] warehouseWithStock(ServerLevel level, ServerPlayer player) {
		storageWithItems(level, player, POS.offset(0, 0, -3));
		return place(level, player, "warehouse_control");
	}

	private static int[] spawner(ServerLevel level, ServerPlayer player) {
		int[] at = place(level, player, "advanced_spawner");
		if (level.getBlockEntity(POS) instanceof net.shadowmage.ancientwarfare.structure.tile.TileAdvancedSpawner te) {
			SpawnerSettings settings = SpawnerSettings.getDefaultSettings();
			te.setSettings(settings);
		}
		return at;
	}

	private static void chest(ServerLevel level) {
		level.setBlock(POS, Blocks.CHEST.defaultBlockState(), 3);
	}

	/* ---------------------------------------- the screens ---------------------------------------- */

	private static void add(List<Entry> list, String name, int guiId, Class<?> screen, Setup setup) {
		list.add(new Entry(name, guiId, screen, setup, null));
	}

	private static void collect(List<Entry> list) {
		//core
		add(list, "core_crafting", NetworkHandler.GUI_CRAFTING, GuiEngineeringStation.class, (l, p) -> place(l, p, "engineering_station"));
		add(list, "core_research_station", NetworkHandler.GUI_RESEARCH_STATION, GuiResearchStation.class, (l, p) -> place(l, p, "research_station"));
		list.add(new Entry("core_research_station_queue", NetworkHandler.GUI_RESEARCH_STATION, GuiResearchStation.class, (l, p) -> place(l, p, "research_station"), s -> {
			((GuiResearchStation) s).queueForChecks();
			return s;
		}));
		add(list, "core_backpack", NetworkHandler.GUI_BACKPACK, GuiBackpack.class, (l, p) -> {
			held(p, "backpack_0");
			return new int[3];
		});
		//the largest backpack (4 rows)
		add(list, "core_backpack_large", NetworkHandler.GUI_BACKPACK, GuiBackpack.class, (l, p) -> {
			held(p, "backpack_3");
			return new int[3];
		});
		add(list, "core_research_book", NetworkHandler.GUI_RESEARCH_BOOK, GuiResearchBook.class, (l, p) -> {
			held(p, "research_book");
			return new int[3];
		});
		add(list, "core_manual", NetworkHandler.GUI_MANUAL, GuiManual.class, (l, p) -> {
			held(p, "manual");
			return new int[3];
		});
		add(list, "core_info_tool", NetworkHandler.GUI_INFO_TOOL, GuiInfoTool.class, (l, p) -> {
			held(p, "info_tool");
			return new int[3];
		});

		//npc
		add(list, "npc_inventory", NetworkHandler.GUI_NPC_INVENTORY, GuiNpcInventory.class, (l, p) -> npc(l, p, "aw_npc_worker"));
		add(list, "npc_inventory_combat", NetworkHandler.GUI_NPC_INVENTORY, GuiNpcInventory.class, (l, p) -> npc(l, p, "aw_npc_combat"));
		//progression redesign: the player's own soldier at the promotion offer level, so the + (Promote) button is offered
		//a worker assigned to a crop farm: the "Works at" line and the Work pointer button
		add(list, "npc_inventory_worker_assigned", NetworkHandler.GUI_NPC_INVENTORY, GuiNpcInventory.class, (l, p) -> {
			place(l, p, "crop_farm");
			Entity e = spawn(l, p, "aw_npc_worker", null);
			if (e instanceof net.shadowmage.ancientwarfare.npc.entity.NpcWorker worker) {
				worker.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND, new ItemStack(net.minecraft.world.item.Items.IRON_HOE));
				if (l.getBlockEntity(POS) instanceof net.shadowmage.ancientwarfare.core.interfaces.IWorkSite site) {
					worker.assignWorksite(POS, site);
				}
			}
			return new int[] {e.getId(), 0, 0};
		});
		//the same worker after its hoe was taken away: the site needs a tool it does not hold
		add(list, "npc_inventory_worker_no_tool", NetworkHandler.GUI_NPC_INVENTORY, GuiNpcInventory.class, (l, p) -> {
			place(l, p, "crop_farm");
			Entity e = spawn(l, p, "aw_npc_worker", null);
			if (e instanceof net.shadowmage.ancientwarfare.npc.entity.NpcWorker worker) {
				worker.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND, new ItemStack(net.minecraft.world.item.Items.IRON_HOE));
				if (l.getBlockEntity(POS) instanceof net.shadowmage.ancientwarfare.core.interfaces.IWorkSite site) {
					worker.assignWorksite(POS, site);
				}
				worker.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND, ItemStack.EMPTY);
			}
			return new int[] {e.getId(), 0, 0};
		});
		//a crop farm with work to do and the player's empty-handed worker beside it: "Tool needed: hoe"
		add(list, "automation_crop_farm_no_tool", NetworkHandler.GUI_WORKSITE_CROP_FARM, GuiWorksiteCropFarm.class, (l, p) -> {
			int[] at = place(l, p, "crop_farm");
			for (int x = -2; x <= 2; x++) {
				for (int z = -5; z <= -1; z++) {
					l.setBlock(POS.offset(x, -1, z), net.minecraft.world.level.block.Blocks.FARMLAND.defaultBlockState(), 3);
					l.setBlock(POS.offset(x, 0, z), net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 3);
				}
			}
			if (l.getBlockEntity(POS) instanceof net.shadowmage.ancientwarfare.automation.tile.worksite.TileWorksiteFarm farm) {
				farm.plantableInventory.setStackInSlot(0, new ItemStack(net.minecraft.world.item.Items.WHEAT_SEEDS, 16));
			}
			spawn(l, p, "aw_npc_worker", null);
			return at;
		});
		//the armoury alone: not linked to a warehouse
		add(list, "automation_armoury_nolink", NetworkHandler.GUI_ARMOURY, net.shadowmage.ancientwarfare.automation.gui.GuiArmoury.class, (l, p) -> {
			int[] at = place(l, p, "armoury");
			if (l.getBlockEntity(POS) instanceof net.shadowmage.ancientwarfare.automation.armoury.TileArmoury armoury) {
				armoury.setOwner(p);
			}
			return at;
		});
		//the armoury's Served list: a warehouse with some stock, six NPCs in every state
		add(list, "automation_armoury_served", NetworkHandler.GUI_ARMOURY, net.shadowmage.ancientwarfare.automation.gui.GuiArmoury.class, (l, p) -> {
			net.shadowmage.ancientwarfare.automation.gui.GuiArmoury.showcaseView = "SERVED";
			return armouryServed(l, p);
		});
		//a drop-off only armoury: both Hand out tiles off, Takes worn gear on (its Settings tab)
		add(list, "automation_armoury_dropoff", NetworkHandler.GUI_ARMOURY, net.shadowmage.ancientwarfare.automation.gui.GuiArmoury.class, (l, p) -> {
			net.shadowmage.ancientwarfare.automation.gui.GuiArmoury.showcaseView = "SETTINGS";
			int[] at = armouryServed(l, p);
			if (l.getBlockEntity(POS) instanceof net.shadowmage.ancientwarfare.automation.armoury.TileArmoury armoury) {
				armoury.getSettings().handOutCombat = false;
				armoury.getSettings().handOutWorkers = false;
				armoury.getSettings().takesWorn = true;
			}
			return at;
		});
		//the other tabs and a class's filter view (with the player's inventory), with the same stock and NPCs
		for (String view : new String[] {"COMBAT", "WORKERS", "SETTINGS", "filter:commander"}) {
			add(list, "automation_armoury_" + view.toLowerCase(java.util.Locale.ROOT).replace("filter:", "filter_"), NetworkHandler.GUI_ARMOURY,
					net.shadowmage.ancientwarfare.automation.gui.GuiArmoury.class, (l, p) -> {
						net.shadowmage.ancientwarfare.automation.gui.GuiArmoury.showcaseView = view;
						int[] at = armouryServed(l, p);
						if (l.getBlockEntity(POS) instanceof net.shadowmage.ancientwarfare.automation.armoury.TileArmoury armoury) {
							armoury.getSettings().row("commander").armourMode = net.shadowmage.ancientwarfare.automation.armoury.ArmourySettings.ArmourFilter.NONE;
							armoury.getSettings().row("archer").main = false;
							armoury.warehouse().ifPresent(w -> {
								w.tryAdd(new ItemStack(net.minecraft.world.item.Items.IRON_SWORD, 6));
								w.tryAdd(new ItemStack(net.minecraft.world.item.Items.SHIELD, 3));
								w.tryAdd(new ItemStack(net.minecraft.world.item.Items.IRON_PICKAXE, 2));
							});
						}
						return at;
					});
		}
		//the Workers screen with none assigned and one farmer that chose the farm itself (its own heading, no ✘)
		add(list, "automation_worksite_workers_auto", NetworkHandler.GUI_WORKSITE_WORKERS, net.shadowmage.ancientwarfare.automation.gui.GuiWorksiteWorkers.class, (l, p) -> {
			int[] at = place(l, p, "crop_farm");
			Entity e = spawn(l, p, "aw_npc_worker", null);
			if (e instanceof net.shadowmage.ancientwarfare.npc.entity.NpcWorker worker) {
				worker.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND, new ItemStack(net.minecraft.world.item.Items.IRON_HOE));
				worker.setNoAi(true); //its AI would choose again
				worker.autoWorkTarget = POS;
			}
			return at;
		});
		//the worksite's Workers screen with that worker listed
		add(list, "automation_worksite_workers", NetworkHandler.GUI_WORKSITE_WORKERS, net.shadowmage.ancientwarfare.automation.gui.GuiWorksiteWorkers.class, (l, p) -> {
			int[] at = place(l, p, "crop_farm");
			Entity e = spawn(l, p, "aw_npc_worker", null);
			if (e instanceof net.shadowmage.ancientwarfare.npc.entity.NpcWorker worker) {
				worker.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND, new ItemStack(net.minecraft.world.item.Items.IRON_HOE));
				if (l.getBlockEntity(POS) instanceof net.shadowmage.ancientwarfare.core.interfaces.IWorkSite site) {
					worker.assignWorksite(POS, site);
				}
			}
			return at;
		});
		//the same with a worker the viewer may not command (another player's): its ✘ is greyed with the reason
		add(list, "automation_worksite_workers_foreign", NetworkHandler.GUI_WORKSITE_WORKERS, net.shadowmage.ancientwarfare.automation.gui.GuiWorksiteWorkers.class, (l, p) -> {
			int[] at = place(l, p, "crop_farm");
			Entity e = spawn(l, p, "aw_npc_worker", null);
			if (e instanceof net.shadowmage.ancientwarfare.npc.entity.NpcWorker worker) {
				worker.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND, new ItemStack(net.minecraft.world.item.Items.IRON_HOE));
				if (l.getBlockEntity(POS) instanceof net.shadowmage.ancientwarfare.core.interfaces.IWorkSite site) {
					worker.assignWorksite(POS, site);
				}
				worker.setOwnerName("Someone_Else"); //assigned by its owner, who is not the viewer
			}
			return at;
		});
		add(list, "npc_inventory_promote", NetworkHandler.GUI_NPC_INVENTORY, GuiNpcInventory.class, (l, p) -> {
			Entity e = spawn(l, p, "aw_npc_combat", null);
			if (e instanceof net.shadowmage.ancientwarfare.npc.entity.NpcBase npc) {
				npc.getLevelingStats().setLevel(Math.max(net.shadowmage.ancientwarfare.npc.config.AWNPCStatics.promotionOfferLevel, npc.getLevelingStats().getMaxLevel()));
			}
			return new int[] {e.getId(), 0, 0};
		});
		//the player's own archer at the offer level: Stand Ground and the Promote button both shown
		add(list, "npc_inventory_promote_archer", NetworkHandler.GUI_NPC_INVENTORY, GuiNpcInventory.class, (l, p) -> {
			Entity e = spawn(l, p, "aw_npc_combat", null);
			if (e instanceof net.shadowmage.ancientwarfare.npc.entity.NpcBase npc) {
				npc.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND, new ItemStack(Items.BOW));
				npc.getLevelingStats().setLevel(Math.max(net.shadowmage.ancientwarfare.npc.config.AWNPCStatics.promotionOfferLevel, npc.getLevelingStats().getMaxLevel()));
			}
			return new int[] {e.getId(), 0, 0};
		});
		//an archer at tier 3 with 41 arrows in its quiver: the Combat heading's counter "41 / 192"
		add(list, "npc_inventory_archer_quiver", NetworkHandler.GUI_NPC_INVENTORY, GuiNpcInventory.class, (l, p) -> {
			Entity e = spawn(l, p, "aw_npc_combat", null);
			if (e instanceof net.shadowmage.ancientwarfare.npc.entity.NpcCombat npc) {
				npc.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND, new ItemStack(Items.BOW));
				npc.setTier(3);
				npc.setQuiver(41);
			}
			return new int[] {e.getId(), 0, 0};
		});
		//a worker assigned to a crop farm at the offer level: "Works at", its x and the Promote button all shown
		add(list, "npc_inventory_promote_worker_assigned", NetworkHandler.GUI_NPC_INVENTORY, GuiNpcInventory.class, (l, p) -> {
			place(l, p, "crop_farm");
			Entity e = spawn(l, p, "aw_npc_worker", null);
			if (e instanceof net.shadowmage.ancientwarfare.npc.entity.NpcWorker worker) {
				worker.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_HOE));
				if (l.getBlockEntity(POS) instanceof net.shadowmage.ancientwarfare.core.interfaces.IWorkSite site) {
					worker.assignWorksite(POS, site);
				}
				worker.getLevelingStats().setLevel(Math.max(net.shadowmage.ancientwarfare.npc.config.AWNPCStatics.promotionOfferLevel, worker.getLevelingStats().getMaxLevel()));
			}
			return new int[] {e.getId(), 0, 0};
		});
		//a promoted NPC shows its kept levels ("Level +10" and the tooltip)
		add(list, "npc_inventory_promoted", NetworkHandler.GUI_NPC_INVENTORY, GuiNpcInventory.class, (l, p) -> {
			Entity e = spawn(l, p, "aw_npc_combat", null);
			if (e instanceof net.shadowmage.ancientwarfare.npc.entity.NpcBase npc) {
				npc.getLevelingStats().setLevel(Math.max(net.shadowmage.ancientwarfare.npc.config.AWNPCStatics.promotionOfferLevel, npc.getLevelingStats().getMaxLevel()));
				net.shadowmage.ancientwarfare.npc.entity.NpcTiers.promote(npc);
			}
			return new int[] {e.getId(), 0, 0};
		});
		list.add(new Entry("npc_skin_selection", NetworkHandler.GUI_NPC_INVENTORY, GuiNpcInventory.class, (l, p) -> npc(l, p, "aw_npc_worker"),
				s -> new GuiSkinSelection((GuiNpcInventory) s, ((GuiNpcInventory) s).getContainer())));
		//the skin from a player and from an NPC type
		list.add(new Entry("npc_skin_selection_player", NetworkHandler.GUI_NPC_INVENTORY, GuiNpcInventory.class, (l, p) -> npc(l, p, "aw_npc_worker"), s -> {
			GuiSkinSelection skin = new GuiSkinSelection((GuiNpcInventory) s, ((GuiNpcInventory) s).getContainer());
			skin.sourceForChecks(net.shadowmage.ancientwarfare.npc.skin.NpcSkinSettings.SkinType.PLAYER);
			return skin;
		}));
		list.add(new Entry("npc_skin_selection_long_type", NetworkHandler.GUI_NPC_INVENTORY, GuiNpcInventory.class, (l, p) -> npc(l, p, "aw_npc_worker"), s -> {
			GuiSkinSelection skin = new GuiSkinSelection((GuiNpcInventory) s, ((GuiNpcInventory) s).getContainer());
			skin.typeNameForChecks("custom_monty_python_cardinal_fang_spanish_inquisition");
			return skin;
		}));
		list.add(new Entry("npc_skin_selection_npc_type", NetworkHandler.GUI_NPC_INVENTORY, GuiNpcInventory.class, (l, p) -> npc(l, p, "aw_npc_worker"), s -> {
			GuiSkinSelection skin = new GuiSkinSelection((GuiNpcInventory) s, ((GuiNpcInventory) s).getContainer());
			skin.sourceForChecks(net.shadowmage.ancientwarfare.npc.skin.NpcSkinSettings.SkinType.NPC_TYPE);
			return skin;
		}));
		add(list, "npc_creative", NetworkHandler.GUI_NPC_CREATIVE, GuiNpcCreativeControls.class, (l, p) -> npc(l, p, "aw_npc_worker"));
		//the command wheel (H with the baton), opened over an NPC's screen with nothing aimed at: its labels and their rooms
		list.add(new Entry("npc_command_wheel", NetworkHandler.GUI_NPC_INVENTORY, GuiNpcInventory.class, (l, p) -> npc(l, p, "aw_npc_worker"),
				s -> new net.shadowmage.ancientwarfare.npc.gui.GuiBatonCommands(new ItemStack(net.shadowmage.ancientwarfare.npc.init.AWNPCItems.WOODEN_COMMAND_BATON.get()), null, true)));
		//the steppers at their tops: tier 4 (with its tooltip) and the level at that tier's cap
		add(list, "npc_creative_tier4", NetworkHandler.GUI_NPC_CREATIVE, GuiNpcCreativeControls.class, (l, p) -> {
			Entity e = spawn(l, p, "aw_npc_combat", null);
			if (e instanceof NpcBase npc) {
				npc.setTier(4);
				npc.getLevelingStats().setLevel(npc.getLevelingStats().getMaxLevel());
			}
			return new int[] {e.getId(), 0, 0};
		});
		//creative controls: a faction NPC (Own equipment, owner greyed) with one override
		//set; an owned soldier (damage and armour greyed) typing its health
		add(list, "npc_creative_faction", NetworkHandler.GUI_NPC_CREATIVE, GuiNpcCreativeControls.class, (l, p) -> {
			Entity e = spawn(l, p, "faction.bard", faction());
			if (e instanceof NpcBase npc) {
				npc.setMaxHealthOverride(40);
				npc.setAttackDamageOverride(6);
			}
			return new int[] {e.getId(), 0, 0};
		});
		list.add(new Entry("npc_creative_typing", NetworkHandler.GUI_NPC_CREATIVE, GuiNpcCreativeControls.class, (l, p) -> npc(l, p, "aw_npc_combat"), s -> {
			((GuiNpcCreativeControls) s).typeForChecks(0);
			return s;
		}));
		//a soldier part of the way to its next level: the experience bar under the level
		add(list, "npc_inventory_experience", NetworkHandler.GUI_NPC_INVENTORY, GuiNpcInventory.class, (l, p) -> {
			Entity e = spawn(l, p, "aw_npc_combat", null);
			if (e instanceof NpcBase npc) {
				npc.getLevelingStats().setLevel(3);
				npc.addExperience(Math.max(1, npc.getLevelingStats().getExperienceForNextLevel() * 2 / 5));
			}
			return new int[] {e.getId(), 0, 0};
		});
		//the relaid NPC inventory: a courier (no Work / Combat section), a bard (Tunes), a faction NPC (no Promote)
		add(list, "npc_inventory_courier", NetworkHandler.GUI_NPC_INVENTORY, GuiNpcInventory.class, (l, p) -> npc(l, p, "aw_npc_courier"));
		add(list, "npc_inventory_bard", NetworkHandler.GUI_NPC_INVENTORY, GuiNpcInventory.class, (l, p) -> npc(l, p, "aw_npc_bard"));
		add(list, "npc_inventory_faction", NetworkHandler.GUI_NPC_INVENTORY, GuiNpcInventory.class, (l, p) -> {
			Entity e = spawn(l, p, "faction.soldier", faction());
			return new int[] {e.getId(), 0, 0};
		});
		add(list, "npc_bard", NetworkHandler.GUI_NPC_BARD, GuiNpcBard.class, (l, p) -> npc(l, p, "aw_npc_bard"));
		//a bard with 3 tunes, the third typed with an id that is no sound
		list.add(new Entry("npc_bard_tunes", NetworkHandler.GUI_NPC_BARD, GuiNpcBard.class, (l, p) -> {
			int[] at = npc(l, p, "aw_npc_bard");
			if (l.getEntity(at[0]) instanceof net.shadowmage.ancientwarfare.npc.entity.NpcBard bard) {
				net.shadowmage.ancientwarfare.core.util.SongPlayData songs = bard.getSongs();
				while (songs.size() > 0) {
					songs.deleteEntry(0);
				}
				for (int i = 0; i < 3; i++) {
					songs.addNewEntry();
				}
				songs.get(0).setSound(net.minecraft.sounds.SoundEvents.MUSIC_DISC_CAT.value());
				songs.get(1).setSound(net.minecraft.sounds.SoundEvents.NOTE_BLOCK_HARP.value());
			}
			return at;
		}, s -> {
			((GuiNpcBard) s).typeSoundForChecks(2, "minecraft:not_a_sound");
			return s;
		}));
		add(list, "npc_player_owned_trade", NetworkHandler.GUI_NPC_PLAYER_OWNED_TRADE, GuiNpcPlayerOwnedTrade.class, (l, p) -> {
			Entity e = spawn(l, p, "aw_npc_trader", null);
			if (e instanceof NpcTrader trader) {
				ItemStack orders = new ItemStack(BuiltInRegistries.ITEM.get(rl("trade_order")));
				TradeOrder order = TradeOrder.getTradeOrder(orders);
				order.getTradeList().addNewTrade();
				order.getTradeList().get(0).setInputStack(0, new ItemStack(Items.EMERALD, 2));
				order.getTradeList().get(0).setOutputStack(0, new ItemStack(Items.BREAD, 6));
				order.write(orders);
				ItemStack backpack = new ItemStack(BuiltInRegistries.ITEM.get(rl("backpack_0")));
				//the trader has the bread, so the Trade tile is greyed only by what the customer lacks (2 emeralds)
				net.shadowmage.ancientwarfare.core.util.InventoryTools.getItemHandlerFrom(backpack)
						.ifPresent(h -> h.insertItem(0, new ItemStack(Items.BREAD, 12), false));
				trader.setItemInHand(InteractionHand.OFF_HAND, backpack);
				trader.ordersStack = orders;
				trader.onOrdersInventoryChanged();
			}
			return new int[] {e.getId(), 0, 0};
		});
		add(list, "npc_faction_trade_view", NetworkHandler.GUI_NPC_FACTION_TRADE_VIEW, GuiNpcFactionTradeView.class, (l, p) -> factionTrader(l, p));
		//a faction trader with a long name, a sold-out trade and one with more than three items a side
		add(list, "npc_faction_trade_view_sold_out", NetworkHandler.GUI_NPC_FACTION_TRADE_VIEW, GuiNpcFactionTradeView.class, (l, p) -> {
			int[] at = factionTrader(l, p);
			if (l.getEntity(at[0]) instanceof NpcFactionTrader trader) {
				trader.setCustomName(net.minecraft.network.chat.Component.literal("Merchant of the Western Hills"));
				trader.getTradeList().addNewTrade();
				FactionTrade soldOut = trader.getTradeList().get(1);
				soldOut.setInputStack(0, new ItemStack(Items.EMERALD, 4));
				soldOut.setOutputStack(0, new ItemStack(Items.DIAMOND));
				CompoundTag tag = soldOut.writeToNBT(new CompoundTag());
				tag.putInt("refillFrequency", 24000);
				tag.putInt("maxAvailable", 2);
				tag.putInt("currentAvailable", 0);
				tag.putLong("refillTime", l.getGameTime() + 30000);
				soldOut.readFromNBT(tag);
				trader.getTradeList().addNewTrade();
				FactionTrade many = trader.getTradeList().get(2);
				net.minecraft.world.item.Item[] pay = {Items.WHEAT, Items.CARROT, Items.POTATO, Items.BEETROOT, Items.APPLE};
				for (int i = 0; i < pay.length; i++) {
					many.setInputStack(i, new ItemStack(pay[i], 8));
				}
				many.setOutputStack(0, new ItemStack(Items.EMERALD));
				many.setMaxAvailable(3);
			}
			return at;
		});
		add(list, "npc_faction_trade_setup", NetworkHandler.GUI_NPC_FACTION_TRADE_SETUP, GuiNpcFactionTradeSetup.class, (l, p) -> factionTrader(l, p));
		list.add(new Entry("npc_trade_template_save", NetworkHandler.GUI_NPC_FACTION_TRADE_SETUP, GuiNpcFactionTradeSetup.class, (l, p) -> factionTrader(l, p),
				s -> new GuiTradeTemplateSave((GuiNpcFactionTradeSetup) s)));
		//the setup screen's "Select Trade Template" button, built by the button's own code
		list.add(new Entry("npc_trade_template_select", NetworkHandler.GUI_NPC_FACTION_TRADE_SETUP, GuiNpcFactionTradeSetup.class, (l, p) -> factionTrader(l, p),
				s -> ((GuiNpcFactionTradeSetup) s).templateSelectScreen()));
		add(list, "npc_faction_bard", NetworkHandler.GUI_NPC_FACTION_BARD, GuiNpcFactionBard.class, (l, p) -> new int[] {spawn(l, p, "faction.bard", faction()).getId(), 0, 0});
		add(list, "npc_work_order", NetworkHandler.GUI_NPC_WORK_ORDER, GuiWorkOrder.class, (l, p) -> {
			place(l, p, "crop_farm");
			ItemStack stack = held(p, "work_order");
			WorkOrder order = WorkOrder.getWorkOrder(stack);
			order.addWorkPosition(l, POS);
			//a shift of 90 seconds: the field shows 1.50 (minutes) and 1:30 beside it
			order.getEntries().get(0).setWorkLength(1800);
			order.write(stack);
			p.setItemInHand(InteractionHand.MAIN_HAND, stack);
			return new int[3];
		});
		//the relaid work order: empty, 3 points timed and route, full, a point far away, a time over 60:00
		add(list, "npc_work_order_empty", NetworkHandler.GUI_NPC_WORK_ORDER, GuiWorkOrder.class, (l, p) -> workOrder(l, p, 0, true, 0, false));
		add(list, "npc_work_order_timed", NetworkHandler.GUI_NPC_WORK_ORDER, GuiWorkOrder.class, (l, p) -> workOrder(l, p, 3, true, 1800, false));
		add(list, "npc_work_order_route", NetworkHandler.GUI_NPC_WORK_ORDER, GuiWorkOrder.class, (l, p) -> workOrder(l, p, 3, false, 1800, false));
		add(list, "npc_work_order_full", NetworkHandler.GUI_NPC_WORK_ORDER, GuiWorkOrder.class, (l, p) -> workOrder(l, p, 8, true, 0, false));
		add(list, "npc_work_order_far", NetworkHandler.GUI_NPC_WORK_ORDER, GuiWorkOrder.class, (l, p) -> workOrder(l, p, 2, true, 1800, true));
		add(list, "npc_work_order_long", NetworkHandler.GUI_NPC_WORK_ORDER, GuiWorkOrder.class, (l, p) -> workOrder(l, p, 1, true, 90000, false));
		add(list, "npc_upkeep_order", NetworkHandler.GUI_NPC_UPKEEP_ORDER, GuiUpkeepOrder.class, (l, p) -> {
			chest(l);
			ItemStack stack = held(p, "upkeep_order");
			UpkeepOrder order = UpkeepOrder.getUpkeepOrder(stack).orElseThrow();
			order.addUpkeepPosition(l, POS);
			order.write(stack);
			p.setItemInHand(InteractionHand.MAIN_HAND, stack);
			return new int[3];
		});
		add(list, "npc_combat_order", NetworkHandler.GUI_NPC_COMBAT_ORDER, GuiCombatOrder.class, (l, p) -> {
			ItemStack stack = held(p, "combat_order");
			CombatOrder order = CombatOrder.getCombatOrder(stack);
			order.addPatrolPoint(l, POS);
			order.addPatrolPoint(l, POS.offset(5, 0, 5));
			order.write(stack);
			p.setItemInHand(InteractionHand.MAIN_HAND, stack);
			return new int[3];
		});
		add(list, "npc_routing_order", NetworkHandler.GUI_NPC_ROUTING_ORDER, GuiRoutingOrder.class, (l, p) -> {
			chest(l);
			ItemStack stack = held(p, "routing_order");
			RoutingOrder order = RoutingOrder.getRoutingOrder(stack);
			order.addRoutePoint(Direction.UP, POS);
			order.addRoutePoint(Direction.NORTH, POS);
			order.write(stack);
			p.setItemInHand(InteractionHand.MAIN_HAND, stack);
			return new int[3];
		});
		//a stop on a worksite (crop farm, facing north): the side button names the worksite's face too
		add(list, "npc_routing_order_worksite", NetworkHandler.GUI_NPC_ROUTING_ORDER, GuiRoutingOrder.class, (l, p) -> {
			place(l, p, "crop_farm");
			ItemStack stack = held(p, "routing_order");
			RoutingOrder order = RoutingOrder.getRoutingOrder(stack);
			order.addRoutePoint(Direction.NORTH, POS);
			order.addRoutePoint(Direction.UP, POS);
			order.write(stack);
			p.setItemInHand(InteractionHand.MAIN_HAND, stack);
			return new int[3];
		});
		add(list, "npc_trade_order", NetworkHandler.GUI_NPC_TRADE_ORDER, GuiTradeOrder.class, (l, p) -> {
			chest(l);
			ItemStack stack = held(p, "trade_order");
			TradeOrder order = TradeOrder.getTradeOrder(stack);
			order.getTradeList().addNewTrade();
			order.getTradeList().get(0).setInputStack(0, new ItemStack(Items.EMERALD, 2));
			order.getTradeList().get(0).setOutputStack(0, new ItemStack(Items.BREAD, 6));
			order.getRoute().addRoutePoint(POS);
			order.write(stack);
			p.setItemInHand(InteractionHand.MAIN_HAND, stack);
			return new int[3];
		});
		//the relaid order screens: empty, long lists (scroll), filters, every trade order tab
		add(list, "npc_combat_order_empty", NetworkHandler.GUI_NPC_COMBAT_ORDER, GuiCombatOrder.class, (l, p) -> {
			held(p, "combat_order");
			return new int[3];
		});
		add(list, "npc_combat_order_many", NetworkHandler.GUI_NPC_COMBAT_ORDER, GuiCombatOrder.class, (l, p) -> {
			chest(l);
			ItemStack stack = held(p, "combat_order");
			CombatOrder order = CombatOrder.getCombatOrder(stack);
			for (int i = 0; i < 30; i++) {
				order.addPatrolPoint(l, i == 0 ? POS : POS.offset(3 * i, 0, i == 29 ? 20000 : 0));
			}
			order.write(stack);
			p.setItemInHand(InteractionHand.MAIN_HAND, stack);
			return new int[3];
		});
		add(list, "npc_upkeep_order_empty", NetworkHandler.GUI_NPC_UPKEEP_ORDER, GuiUpkeepOrder.class, (l, p) -> {
			held(p, "upkeep_order");
			return new int[3];
		});
		add(list, "npc_routing_order_empty", NetworkHandler.GUI_NPC_ROUTING_ORDER, GuiRoutingOrder.class, (l, p) -> {
			held(p, "routing_order");
			return new int[3];
		});
		add(list, "npc_routing_order_many", NetworkHandler.GUI_NPC_ROUTING_ORDER, GuiRoutingOrder.class, (l, p) -> {
			chest(l);
			ItemStack stack = held(p, "routing_order");
			RoutingOrder order = RoutingOrder.getRoutingOrder(stack);
			for (int i = 0; i < 6; i++) {
				order.addRoutePoint(Direction.values()[i], i == 0 ? POS : POS.offset(4 * i, 0, 0));
				order.changeRouteType(i, i % 2 == 1);
			}
			order.getEntries().get(0).setFilter(0, new ItemStack(Items.WHEAT, 64));
			order.getEntries().get(0).setFilter(1, new ItemStack(Items.IRON_SWORD));
			order.getEntries().get(0).setFilter(11, new ItemStack(Items.BREAD, 96));
			order.toggleIgnoreDamage(0);
			order.write(stack);
			p.setItemInHand(InteractionHand.MAIN_HAND, stack);
			return new int[3];
		});
		add(list, "npc_trade_order_empty", NetworkHandler.GUI_NPC_TRADE_ORDER, GuiTradeOrder.class, (l, p) -> {
			held(p, "trade_order");
			return new int[3];
		});
		add(list, "npc_trade_order_trades", NetworkHandler.GUI_NPC_TRADE_ORDER, GuiTradeOrder.class, (l, p) -> tradeOrder(l, p, 2, 3, 2));
		add(list, "npc_trade_order_many", NetworkHandler.GUI_NPC_TRADE_ORDER, GuiTradeOrder.class, (l, p) -> tradeOrder(l, p, 5, 7, 4));
		list.add(new Entry("npc_trade_order_route", NetworkHandler.GUI_NPC_TRADE_ORDER, GuiTradeOrder.class, (l, p) -> tradeOrder(l, p, 2, 3, 2), s -> {
			((GuiTradeOrder) s).modeForChecks(1);
			return s;
		}));
		list.add(new Entry("npc_trade_order_route_many", NetworkHandler.GUI_NPC_TRADE_ORDER, GuiTradeOrder.class, (l, p) -> tradeOrder(l, p, 5, 7, 4), s -> {
			((GuiTradeOrder) s).modeForChecks(1);
			return s;
		}));
		list.add(new Entry("npc_trade_order_restock", NetworkHandler.GUI_NPC_TRADE_ORDER, GuiTradeOrder.class, (l, p) -> tradeOrder(l, p, 2, 3, 2), s -> {
			((GuiTradeOrder) s).modeForChecks(2);
			return s;
		}));
		list.add(new Entry("npc_trade_order_restock_empty", NetworkHandler.GUI_NPC_TRADE_ORDER, GuiTradeOrder.class, (l, p) -> {
			held(p, "trade_order");
			return new int[3];
		}, s -> {
			((GuiTradeOrder) s).modeForChecks(2);
			return s;
		}));
		add(list, "npc_town_hall", NetworkHandler.GUI_NPC_TOWN_HALL, GuiTownHallInventory.class, (l, p) -> place(l, p, "town_hall"));
		//siege weapons: Load with ammo and empty, Stats of the longest name, Ammo of a catapult
		add(list, "vehicle_load", NetworkHandler.GUI_VEHICLE_INVENTORY, net.shadowmage.ancientwarfare.vehicle.gui.GuiVehicleInventory.class,
				(l, p) -> vehicle(l, p, net.shadowmage.ancientwarfare.vehicle.registry.VehicleRegistry.CATAPULT_STAND_TURRET, true));
		add(list, "vehicle_load_empty", NetworkHandler.GUI_VEHICLE_INVENTORY, net.shadowmage.ancientwarfare.vehicle.gui.GuiVehicleInventory.class,
				(l, p) -> vehicle(l, p, net.shadowmage.ancientwarfare.vehicle.registry.VehicleRegistry.CATAPULT_STAND_TURRET, false));
		list.add(new Entry("vehicle_stats", NetworkHandler.GUI_VEHICLE_INVENTORY, net.shadowmage.ancientwarfare.vehicle.gui.GuiVehicleInventory.class,
				(l, p) -> vehicle(l, p, net.shadowmage.ancientwarfare.vehicle.registry.VehicleRegistry.TREBUCHET_STAND_TURRET, true), s -> {
			((net.shadowmage.ancientwarfare.vehicle.gui.GuiVehicleInventory) s).tabForChecks(1);
			return s;
		}));
		//theme-only screens without a subject before: the riding key's ammo picker, the town builder's selection, a list picker
		add(list, "vehicle_ammo_key", NetworkHandler.GUI_VEHICLE_AMMO_SELECTION, net.shadowmage.ancientwarfare.vehicle.gui.GuiVehicleAmmoSelection.class,
				(l, p) -> vehicle(l, p, net.shadowmage.ancientwarfare.vehicle.registry.VehicleRegistry.CATAPULT_STAND_TURRET, true));
		add(list, "structure_town_selection", NetworkHandler.GUI_TOWN_BUILDER, net.shadowmage.ancientwarfare.structure.gui.GuiTownSelection.class, (l, p) -> {
			held(p, "town_builder");
			return new int[3];
		});
		list.add(new Entry("core_select_from_list", NetworkHandler.GUI_NPC_INVENTORY, GuiNpcInventory.class, (l, p) -> npc(l, p, "aw_npc_worker"), s -> {
			GuiSkinSelection skin = new GuiSkinSelection((GuiNpcInventory) s, ((GuiNpcInventory) s).getContainer());
			return new net.shadowmage.ancientwarfare.core.gui.GuiSelectFromList<String>(skin, "custom", t -> t, () -> List.of("custom", "empire", "bandit", "pirate"), t -> {});
		}));
		list.add(new Entry("vehicle_ammo", NetworkHandler.GUI_VEHICLE_INVENTORY, net.shadowmage.ancientwarfare.vehicle.gui.GuiVehicleInventory.class,
				(l, p) -> vehicle(l, p, net.shadowmage.ancientwarfare.vehicle.registry.VehicleRegistry.CATAPULT_STAND_TURRET, true), s -> {
			((net.shadowmage.ancientwarfare.vehicle.gui.GuiVehicleInventory) s).tabForChecks(2);
			return s;
		}));
		//the server holds 500 (as if its town_hall_max_range were 1000) while the config here says 100; the box
		//must show 500, the client must not cut it back to its own maximum
		add(list, "npc_town_hall_range_500", NetworkHandler.GUI_NPC_TOWN_HALL, GuiTownHallInventory.class, (l, p) -> {
			int[] at = place(l, p, "town_hall");
			if (l.getBlockEntity(POS) instanceof net.shadowmage.ancientwarfare.npc.tile.TileTownHall townHall) {
				townHall.setRangeFromServer(500);
			}
			return at;
		});
		//the Deaths tab: empty, 3 entries (one raised), 30 (scrolls)
		list.add(new Entry("npc_town_hall_death_list", NetworkHandler.GUI_NPC_TOWN_HALL, GuiTownHallInventory.class, (l, p) -> place(l, p, "town_hall"),
				s -> {
					((GuiTownHallInventory) s).deathsForChecks();
					return s;
				}));
		list.add(new Entry("npc_town_hall_deaths_3", NetworkHandler.GUI_NPC_TOWN_HALL, GuiTownHallInventory.class, (l, p) -> townHallDeaths(l, p, 3),
				s -> {
					((GuiTownHallInventory) s).deathsForChecks();
					return s;
				}));
		list.add(new Entry("npc_town_hall_deaths_30", NetworkHandler.GUI_NPC_TOWN_HALL, GuiTownHallInventory.class, (l, p) -> townHallDeaths(l, p, 30),
				s -> {
					((GuiTownHallInventory) s).deathsForChecks();
					return s;
				}));
		//the structures tab: 8 rows (a long name cut, scrolls), empty, conquest off
		list.add(new Entry("npc_town_hall_scout", NetworkHandler.GUI_NPC_TOWN_HALL, GuiTownHallInventory.class, (l, p) -> place(l, p, "town_hall"),
				s -> {
					((GuiTownHallInventory) s).scoutForChecks(List.of(
							new net.shadowmage.ancientwarfare.npc.gamedata.ScoutReport.Row("Norska Raider Steading", "ne", 340, 2),
							new net.shadowmage.ancientwarfare.npc.gamedata.ScoutReport.Row("Ice And Fire Barbarian Dragon Worshippers", "w", 780, 3),
							new net.shadowmage.ancientwarfare.npc.gamedata.ScoutReport.Row("ELB Minossian Wizards Tower Large", "se", 810, 3),
							new net.shadowmage.ancientwarfare.npc.gamedata.ScoutReport.Row("Norska Unwalled Town", "s", 850, 3),
							new net.shadowmage.ancientwarfare.npc.gamedata.ScoutReport.Row("Bandit Camp", "nw", 900, 1),
							new net.shadowmage.ancientwarfare.npc.gamedata.ScoutReport.Row("Pirate Cove", "e", 930, 2),
							new net.shadowmage.ancientwarfare.npc.gamedata.ScoutReport.Row("Desert Outpost", "sw", 960, 1),
							new net.shadowmage.ancientwarfare.npc.gamedata.ScoutReport.Row("Viking Hall", "n", 1000, 2)), 1000, false);
					return s;
				}));
		list.add(new Entry("npc_town_hall_scout_empty", NetworkHandler.GUI_NPC_TOWN_HALL, GuiTownHallInventory.class, (l, p) -> place(l, p, "town_hall"),
				s -> {
					((GuiTownHallInventory) s).scoutForChecks(List.of(), 1000, false);
					return s;
				}));
		list.add(new Entry("npc_town_hall_scout_off", NetworkHandler.GUI_NPC_TOWN_HALL, GuiTownHallInventory.class, (l, p) -> place(l, p, "town_hall"),
				s -> {
					((GuiTownHallInventory) s).scoutForChecks(List.of(), 1000, true);
					return s;
				}));
		add(list, "npc_town_hall_food", NetworkHandler.GUI_NPC_TOWN_HALL, GuiTownHallInventory.class, (l, p) -> {
			int[] at = place(l, p, "town_hall");
			if (l.getBlockEntity(POS) instanceof net.shadowmage.ancientwarfare.npc.tile.TileTownHall townHall) {
				townHall.getInventory().insertItem(0, new ItemStack(Items.BREAD, 64), false);
				townHall.getInventory().insertItem(1, new ItemStack(Items.COOKED_BEEF, 20), false);
				townHall.getInventory().insertItem(9, new ItemStack(Items.ROTTEN_FLESH, 5), false);
				townHall.name = "Riverside";
			}
			return at;
		});
		//capital hall: unclaimed (survival and creative label), claimed as the owner sees it (four tabs), claimed as anyone else sees it
		list.add(new Entry("capital_hall_unclaimed", NetworkHandler.GUI_NPC_CAPITAL_VIEW, net.shadowmage.ancientwarfare.npc.gui.GuiCapitalView.class,
				(l, p) -> capitalHall(l, p, null), s -> capitalView(s, false, false)));
		list.add(new Entry("capital_hall_creative", NetworkHandler.GUI_NPC_CAPITAL_VIEW, net.shadowmage.ancientwarfare.npc.gui.GuiCapitalView.class,
				(l, p) -> capitalHall(l, p, null), s -> capitalView(s, true, false)));
		list.add(new Entry("capital_hall_claimed_owner", NetworkHandler.GUI_NPC_TOWN_HALL, GuiTownHallInventory.class,
				(l, p) -> capitalHall(l, p, p.getGameProfile().getName()), s -> {
					net.shadowmage.ancientwarfare.npc.gui.CapitalTabPainter.creativeForChecks = false;
					((GuiTownHallInventory) s).capitalForChecks(new net.shadowmage.ancientwarfare.npc.gamedata.CapitalTag("EmpireWalledCity", true, "Steve_the_Long16", 4, "guistrings.capital.title.empire", true));
					return s;
				}));
		//capital recruits: the Recruit tab (fifth) as the holder, a friend and a creative player see it; the Capital view's line
		list.add(new Entry("capital_hall_recruit_ready", NetworkHandler.GUI_NPC_TOWN_HALL, GuiTownHallInventory.class,
				(l, p) -> capitalHall(l, p, p.getGameProfile().getName()), s -> recruitTab(s, "NONE", true, false, true, "")));
		list.add(new Entry("capital_hall_recruit_short", NetworkHandler.GUI_NPC_TOWN_HALL, GuiTownHallInventory.class,
				(l, p) -> capitalHall(l, p, p.getGameProfile().getName()), s -> recruitTab(s, "ITEMS", true, false, false, "")));
		list.add(new Entry("capital_hall_recruit_done", NetworkHandler.GUI_NPC_TOWN_HALL, GuiTownHallInventory.class,
				(l, p) -> capitalHall(l, p, p.getGameProfile().getName()), s -> recruitTab(s, "NONE", true, false, true, "done")));
		list.add(new Entry("capital_hall_recruit_friend", NetworkHandler.GUI_NPC_TOWN_HALL, GuiTownHallInventory.class,
				(l, p) -> capitalHall(l, p, p.getGameProfile().getName()), s -> recruitTab(s, "SIDE", false, false, false, "")));
		list.add(new Entry("capital_hall_recruit_creative", NetworkHandler.GUI_NPC_TOWN_HALL, GuiTownHallInventory.class,
				(l, p) -> capitalHall(l, p, p.getGameProfile().getName()), s -> recruitTab(s, "NONE", true, true, false, "")));
		//the NPCs tab: six tabs (a capital with Recruit, plus NPCs) for the title's room; a normal hall's rows, empty, cut list, a Find result
		list.add(new Entry("capital_hall_npcs_six_tabs", NetworkHandler.GUI_NPC_TOWN_HALL, GuiTownHallInventory.class,
				(l, p) -> capitalHall(l, p, p.getGameProfile().getName()), s -> npcsTab(recruitTab(s, "NONE", true, false, true, ""), 7, 0, "")));
		list.add(new Entry("npc_town_hall_npcs", NetworkHandler.GUI_NPC_TOWN_HALL, GuiTownHallInventory.class, (l, p) -> place(l, p, "town_hall"),
				s -> npcsTab(s, 5, 0, "")));
		//the NPCs tab after a Find answer that came through the client container (the real path), then the list refresh
		list.add(new Entry("npc_town_hall_npcs_found_answer", NetworkHandler.GUI_NPC_TOWN_HALL, GuiTownHallInventory.class, (l, p) -> place(l, p, "town_hall"),
				s -> npcsFoundAnswer(npcsTab(s, 5, 0, ""))));
		list.add(new Entry("npc_town_hall_npcs_last_seen", NetworkHandler.GUI_NPC_TOWN_HALL, GuiTownHallInventory.class, (l, p) -> place(l, p, "town_hall"),
				ShowcaseGuis::npcsLastSeen));
		list.add(new Entry("npc_town_hall_npcs_empty", NetworkHandler.GUI_NPC_TOWN_HALL, GuiTownHallInventory.class, (l, p) -> place(l, p, "town_hall"),
				s -> npcsTab(s, 0, 0, "")));
		list.add(new Entry("npc_town_hall_npcs_cut", NetworkHandler.GUI_NPC_TOWN_HALL, GuiTownHallInventory.class, (l, p) -> place(l, p, "town_hall"),
				s -> npcsTab(s, 5, 1234, "found")));
		list.add(new Entry("capital_hall_recruits_here", NetworkHandler.GUI_NPC_CAPITAL_VIEW, net.shadowmage.ancientwarfare.npc.gui.GuiCapitalView.class,
				(l, p) -> capitalHall(l, p, "Steve_the_Long16"), s -> {
					net.shadowmage.ancientwarfare.npc.gui.CapitalTabPainter.creativeForChecks = false;
					((net.shadowmage.ancientwarfare.npc.gui.GuiCapitalView) s).capitalForChecks(new net.shadowmage.ancientwarfare.npc.gamedata.CapitalTag("NorskaWalledTown", true,
							"Steve_the_Long16", 0, "guistrings.capital.title.norska", true, "warband"));
					return s;
				}));
		list.add(new Entry("capital_hall_claimed_stranger", NetworkHandler.GUI_NPC_CAPITAL_VIEW, net.shadowmage.ancientwarfare.npc.gui.GuiCapitalView.class,
				(l, p) -> capitalHall(l, p, "Steve_the_Long16"), s -> capitalView(s, false, true)));
		//the town borders tile switched on, then off again (only the field: the client config file is not written)
		list.add(new Entry("npc_town_hall_borders_on", NetworkHandler.GUI_NPC_TOWN_HALL, GuiTownHallInventory.class, (l, p) -> place(l, p, "town_hall"),
				s -> {
					net.shadowmage.ancientwarfare.npc.config.AWNPCStatics.renderTownBounds = true;
					return s;
				}));
		list.add(new Entry("npc_town_hall_borders_off", NetworkHandler.GUI_NPC_TOWN_HALL, GuiTownHallInventory.class, (l, p) -> place(l, p, "town_hall"),
				s -> {
					net.shadowmage.ancientwarfare.npc.config.AWNPCStatics.renderTownBounds = false;
					return s;
				}));

		//automation
		add(list, "automation_quarry", NetworkHandler.GUI_WORKSITE_QUARRY, GuiWorksiteQuarry.class, (l, p) -> place(l, p, "quarry"));
		add(list, "automation_quarry_bounds", NetworkHandler.GUI_WORKSITE_QUARRY_BOUNDS, GuiWorksiteQuarryBounds.class, (l, p) -> place(l, p, "quarry"));
		add(list, "automation_tree_farm", NetworkHandler.GUI_WORKSITE_TREE_FARM, GuiWorksiteTreeFarm.class, (l, p) -> place(l, p, "tree_farm"));
		add(list, "automation_crop_farm", NetworkHandler.GUI_WORKSITE_CROP_FARM, GuiWorksiteCropFarm.class, (l, p) -> place(l, p, "crop_farm"));
		//the Status line while a block of another mod is skipped (here wheat stands in), and while resting
		add(list, "automation_crop_farm_skipping", NetworkHandler.GUI_WORKSITE_CROP_FARM, GuiWorksiteCropFarm.class, (l, p) -> {
			int[] at = place(l, p, "crop_farm");
			BlockPos crop = POS.offset(0, 0, -3);
			l.setBlock(crop, net.minecraft.world.level.block.Blocks.WHEAT.defaultBlockState(), 3);
			if (l.getBlockEntity(POS) instanceof TileWorksiteBase site) {
				site.getForeignBlockGuard().run(l, crop, "showcase", () -> {
					throw new IllegalStateException("showcase: a stand-in for another mod's broken crop");
				});
			}
			return at;
		});
		add(list, "automation_crop_farm_resting", NetworkHandler.GUI_WORKSITE_CROP_FARM, GuiWorksiteCropFarm.class, (l, p) -> {
			int[] at = place(l, p, "crop_farm");
			if (l.getBlockEntity(POS) instanceof TileWorksiteBase site) {
				site.restAfterError(new IllegalStateException("showcase: a stand-in for an error in another mod"));
			}
			return at;
		});
		add(list, "automation_fruit_farm", NetworkHandler.GUI_WORKSITE_FRUIT_FARM, GuiWorksiteFruitFarm.class, (l, p) -> place(l, p, "fruit_farm"));
		add(list, "automation_animal_farm", NetworkHandler.GUI_WORKSITE_ANIMAL_FARM, GuiWorksiteAnimalFarm.class, (l, p) -> place(l, p, "animal_farm"));
		add(list, "automation_animal_control", NetworkHandler.GUI_WORKSITE_ANIMAL_CONTROL, GuiWorksiteAnimalControl.class, (l, p) -> place(l, p, "animal_farm"));
		add(list, "automation_fish_farm", NetworkHandler.GUI_WORKSITE_FISH_FARM, GuiWorksiteFishFarm.class, (l, p) -> place(l, p, "fish_farm"));
		add(list, "automation_fish_control", NetworkHandler.GUI_WORKSITE_FISH_CONTROL, GuiWorksiteFishControl.class, (l, p) -> place(l, p, "fish_farm"));
		//the worksite family: a tree farm with items in row 2, Herd with one row at 64, Catch with
		//both off, a tree farm's Bounds (cells)
		add(list, "automation_tree_farm_items", NetworkHandler.GUI_WORKSITE_TREE_FARM, GuiWorksiteTreeFarm.class, (l, p) -> {
			int[] at = place(l, p, "tree_farm");
			if (l.getBlockEntity(POS) instanceof net.shadowmage.ancientwarfare.automation.tile.worksite.TileWorksiteFarm farm) {
				farm.plantableInventory.insertItem(0, new ItemStack(Items.OAK_SAPLING, 7), false);
				farm.miscInventory.insertItem(2, new ItemStack(Items.SHEARS), false);
			}
			return at;
		});
		add(list, "automation_animal_control_64", NetworkHandler.GUI_WORKSITE_ANIMAL_CONTROL, GuiWorksiteAnimalControl.class, (l, p) -> {
			int[] at = place(l, p, "animal_farm");
			if (l.getBlockEntity(POS) instanceof net.shadowmage.ancientwarfare.automation.tile.worksite.WorkSiteAnimalFarm farm) {
				farm.maxCowCount = 64;
			}
			return at;
		});
		add(list, "automation_fish_control_off", NetworkHandler.GUI_WORKSITE_FISH_CONTROL, GuiWorksiteFishControl.class, (l, p) -> {
			int[] at = place(l, p, "fish_farm");
			if (l.getBlockEntity(POS) instanceof net.shadowmage.ancientwarfare.automation.tile.worksite.WorkSiteFishFarm farm) {
				farm.setHarvest(false, false);
			}
			return at;
		});
		add(list, "automation_tree_bounds", NetworkHandler.GUI_WORKSITE_BOUNDS, GuiWorksiteBoundsAdjust.class, (l, p) -> place(l, p, "tree_farm"));
		add(list, "automation_quarry_area", NetworkHandler.GUI_WORKSITE_BOUNDS, GuiWorksiteBoundsAdjust.class, (l, p) -> place(l, p, "quarry"));
		//the relaid crop farm: with seeds in it, and its Workers tab with no worker and with 11
		add(list, "automation_crop_farm_seeds", NetworkHandler.GUI_WORKSITE_CROP_FARM, GuiWorksiteCropFarm.class, (l, p) -> {
			int[] at = place(l, p, "crop_farm");
			if (l.getBlockEntity(POS) instanceof net.shadowmage.ancientwarfare.automation.tile.worksite.TileWorksiteFarm farm) {
				farm.plantableInventory.insertItem(0, new ItemStack(Items.WHEAT_SEEDS, 12), false);
				farm.miscInventory.insertItem(0, new ItemStack(Items.BONE_MEAL, 5), false);
			}
			return at;
		});
		add(list, "automation_worksite_workers_none", NetworkHandler.GUI_WORKSITE_WORKERS, net.shadowmage.ancientwarfare.automation.gui.GuiWorksiteWorkers.class, (l, p) -> place(l, p, "crop_farm"));
		add(list, "automation_worksite_workers_many", NetworkHandler.GUI_WORKSITE_WORKERS, net.shadowmage.ancientwarfare.automation.gui.GuiWorksiteWorkers.class, (l, p) -> {
			int[] at = place(l, p, "crop_farm");
			for (int i = 0; i < 11; i++) {
				Entity e = spawn(l, p, "aw_npc_worker", null);
				if (e instanceof net.shadowmage.ancientwarfare.npc.entity.NpcWorker worker) {
					worker.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_HOE));
					if (i == 1) {
						worker.setCustomName(net.minecraft.network.chat.Component.literal("Ann"));
					}
					if (l.getBlockEntity(POS) instanceof net.shadowmage.ancientwarfare.core.interfaces.IWorkSite site) {
						worker.assignWorksite(POS, site);
					}
				}
			}
			return at;
		});
		add(list, "automation_inventory_side_adjust", NetworkHandler.GUI_WORKSITE_INVENTORY_SIDE_ADJUST, GuiWorksiteInventorySideSelection.class, (l, p) -> place(l, p, "crop_farm"));
		add(list, "automation_bounds_adjust", NetworkHandler.GUI_WORKSITE_BOUNDS, GuiWorksiteBoundsAdjust.class, (l, p) -> place(l, p, "crop_farm"));
		//the Outline switch off, and the warehouse control's Bounds tab
		add(list, "automation_bounds_outline_off", NetworkHandler.GUI_WORKSITE_BOUNDS, GuiWorksiteBoundsAdjust.class, (l, p) -> {
			int[] at = place(l, p, "crop_farm");
			if (l.getBlockEntity(POS) instanceof net.shadowmage.ancientwarfare.automation.tile.worksite.TileWorksiteBounded site) {
				site.setShowArea(false);
			}
			return at;
		});
		add(list, "automation_warehouse_bounds", NetworkHandler.GUI_WORKSITE_BOUNDS, GuiWorksiteBoundsAdjust.class, (l, p) -> place(l, p, "warehouse_control"));
		add(list, "automation_auto_crafting", NetworkHandler.GUI_WORKSITE_AUTO_CRAFT, GuiWorksiteAutoCrafting.class, (l, p) -> place(l, p, "auto_crafting"));
		add(list, "automation_warehouse_control", NetworkHandler.GUI_WAREHOUSE_CONTROL, GuiWarehouseControl.class, (l, p) -> place(l, p, "warehouse_control"));
		add(list, "automation_warehouse_storage", NetworkHandler.GUI_WAREHOUSE_STORAGE, GuiWarehouseStorage.class, (l, p) -> place(l, p, "warehouse_storage"));
		add(list, "automation_warehouse_interface", NetworkHandler.GUI_WAREHOUSE_OUTPUT, GuiWarehouseInterface.class, (l, p) -> place(l, p, "warehouse_interface"));
		//the port alone (not linked), and in a warehouse with stock and a filter
		add(list, "automation_warehouse_port", NetworkHandler.GUI_WAREHOUSE_PORT, net.shadowmage.ancientwarfare.automation.gui.GuiWarehousePort.class, (l, p) -> place(l, p, "warehouse_port"));
		add(list, "automation_warehouse_port_linked", NetworkHandler.GUI_WAREHOUSE_PORT, net.shadowmage.ancientwarfare.automation.gui.GuiWarehousePort.class, (l, p) -> {
			int[] at = place(l, p, "warehouse_port");
			net.shadowmage.ancientwarfare.automation.tile.warehouse2.TileWarehouse warehouse = portWarehouse(l, p);
			for (net.minecraft.world.item.Item item : new net.minecraft.world.item.Item[] {net.minecraft.world.item.Items.IRON_INGOT, net.minecraft.world.item.Items.COBBLESTONE,
					net.minecraft.world.item.Items.OAK_LOG, net.minecraft.world.item.Items.WHEAT}) {
				warehouse.tryAdd(new ItemStack(item, 32));
			}
			if (l.getBlockEntity(POS) instanceof net.shadowmage.ancientwarfare.automation.tile.warehouse2.TileWarehousePort port) {
				port.getSettings().mode = net.shadowmage.ancientwarfare.automation.tile.warehouse2.PortSettings.Mode.BOTH;
				port.getSettings().filterMode = net.shadowmage.ancientwarfare.automation.tile.warehouse2.PortSettings.FilterMode.BLOCK;
				port.getSettings().filter.set(0, new ItemStack(net.minecraft.world.item.Items.COBBLESTONE));
				warehouse.addControlledTile(port);
			}
			return at;
		});
		//a port in another player's warehouse: read-only, the tiles greyed with the reason
		add(list, "automation_warehouse_port_foreign", NetworkHandler.GUI_WAREHOUSE_PORT, net.shadowmage.ancientwarfare.automation.gui.GuiWarehousePort.class, (l, p) -> {
			int[] at = place(l, p, "warehouse_port");
			net.shadowmage.ancientwarfare.automation.tile.warehouse2.TileWarehouse warehouse = portWarehouse(l, p);
			warehouse.setOwner(new net.shadowmage.ancientwarfare.core.owner.Owner(l, "aw_showcase_other"));
			warehouse.addControlledTile((net.shadowmage.ancientwarfare.automation.tile.warehouse2.IControlledTile) l.getBlockEntity(POS));
			return at;
		});
		//the network link alone (not linked), linked (Out, 3 kinds; without AE2 or Refined Storage the idle line says so),
		//and in another player's warehouse (read-only)
		add(list, "automation_warehouse_network_link", NetworkHandler.GUI_WAREHOUSE_PORT, net.shadowmage.ancientwarfare.automation.gui.GuiWarehousePort.class, (l, p) -> place(l, p, "warehouse_network_link"));
		add(list, "automation_warehouse_network_link_linked", NetworkHandler.GUI_WAREHOUSE_PORT, net.shadowmage.ancientwarfare.automation.gui.GuiWarehousePort.class, (l, p) -> {
			int[] at = place(l, p, "warehouse_network_link");
			net.shadowmage.ancientwarfare.automation.tile.warehouse2.TileWarehouse warehouse = portWarehouse(l, p);
			for (net.minecraft.world.item.Item item : new net.minecraft.world.item.Item[] {net.minecraft.world.item.Items.IRON_INGOT, net.minecraft.world.item.Items.COBBLESTONE,
					net.minecraft.world.item.Items.DIAMOND_SWORD}) {
				warehouse.tryAdd(new ItemStack(item, item == net.minecraft.world.item.Items.DIAMOND_SWORD ? 3 : 32));
			}
			warehouse.addControlledTile((net.shadowmage.ancientwarfare.automation.tile.warehouse2.IControlledTile) l.getBlockEntity(POS));
			return at;
		});
		add(list, "automation_warehouse_network_link_foreign", NetworkHandler.GUI_WAREHOUSE_PORT, net.shadowmage.ancientwarfare.automation.gui.GuiWarehousePort.class, (l, p) -> {
			int[] at = place(l, p, "warehouse_network_link");
			net.shadowmage.ancientwarfare.automation.tile.warehouse2.TileWarehouse warehouse = portWarehouse(l, p);
			warehouse.setOwner(new net.shadowmage.ancientwarfare.core.owner.Owner(l, "aw_showcase_other"));
			warehouse.addControlledTile((net.shadowmage.ancientwarfare.automation.tile.warehouse2.IControlledTile) l.getBlockEntity(POS));
			return at;
		});
		//an interface in a warehouse with an In port: it takes only items on its list (the idle line says so)
		add(list, "automation_warehouse_interface_strict", NetworkHandler.GUI_WAREHOUSE_OUTPUT, GuiWarehouseInterface.class, (l, p) -> {
			int[] at = place(l, p, "warehouse_interface");
			net.shadowmage.ancientwarfare.automation.tile.warehouse2.TileWarehouse warehouse = portWarehouse(l, p);
			BlockPos portAt = POS.offset(1, 0, 0);
			l.setBlock(portAt, net.shadowmage.ancientwarfare.automation.init.AWAutomationBlocks.WAREHOUSE_PORT.get().defaultBlockState(), 3);
			warehouse.addControlledTile((net.shadowmage.ancientwarfare.automation.tile.warehouse2.IControlledTile) l.getBlockEntity(portAt));
			warehouse.addControlledTile((net.shadowmage.ancientwarfare.automation.tile.warehouse2.IControlledTile) l.getBlockEntity(POS));
			return at;
		});
		add(list, "automation_warehouse_crafting", NetworkHandler.GUI_WAREHOUSE_CRAFTING, GuiWarehouseCraftingStation.class, (l, p) -> place(l, p, "warehouse_crafting"));
		//the crafting station on a warehouse control block (linked: the strip's idle line is not orange)
		add(list, "automation_warehouse_crafting_linked", NetworkHandler.GUI_WAREHOUSE_CRAFTING, GuiWarehouseCraftingStation.class, (l, p) -> {
			l.setBlock(POS.below(), BuiltInRegistries.BLOCK.get(rl("warehouse_control")).defaultBlockState(), 3);
			return place(l, p, "warehouse_crafting");
		});
		add(list, "automation_warehouse_stock_viewer", NetworkHandler.GUI_WAREHOUSE_STOCK, GuiWarehouseStockViewer.class, (l, p) -> place(l, p, "warehouse_stock_viewer"));
		add(list, "automation_warehouse_stock_linker", NetworkHandler.GUI_WAREHOUSE_STOCK_LINKER, GuiWarehouseStockLinker.class, (l, p) -> place(l, p, "warehouse_stock_linker"));
		//the relaid warehouse family: stock with 40 kinds (scrolls), a search with and without hits, a
		//storage's contents and its 10 filters, an interface with 3 requests, a viewer with 4 rows, a linker with 2 lines
		add(list, "automation_warehouse_control_stock", NetworkHandler.GUI_WAREHOUSE_CONTROL, GuiWarehouseControl.class, (l, p) -> warehouseWithStock(l, p));
		list.add(new Entry("automation_warehouse_control_search", NetworkHandler.GUI_WAREHOUSE_CONTROL, GuiWarehouseControl.class, (l, p) -> warehouseWithStock(l, p), s -> {
			((GuiWarehouseControl) s).searchForChecks("ingot");
			return s;
		}));
		list.add(new Entry("automation_warehouse_control_no_match", NetworkHandler.GUI_WAREHOUSE_CONTROL, GuiWarehouseControl.class, (l, p) -> warehouseWithStock(l, p), s -> {
			((GuiWarehouseControl) s).searchForChecks("zzzz");
			return s;
		}));
		add(list, "automation_warehouse_storage_items", NetworkHandler.GUI_WAREHOUSE_STORAGE, GuiWarehouseStorage.class, (l, p) -> storageWithItems(l, p, POS));
		list.add(new Entry("automation_warehouse_storage_filters", NetworkHandler.GUI_WAREHOUSE_STORAGE, GuiWarehouseStorage.class, (l, p) -> {
			int[] at = storageWithItems(l, p, POS);
			if (l.getBlockEntity(POS) instanceof net.shadowmage.ancientwarfare.automation.tile.warehouse2.TileWarehouseStorage storage) {
				List<net.shadowmage.ancientwarfare.automation.tile.warehouse2.WarehouseStorageFilter> filters = new ArrayList<>();
				for (int i = 0; i < 10; i++) {
					filters.add(new net.shadowmage.ancientwarfare.automation.tile.warehouse2.WarehouseStorageFilter(i == 3 ? ItemStack.EMPTY : new ItemStack(stockItems().get(i))));
				}
				storage.setFilters(filters);
			}
			return at;
		}, s -> {
			((GuiWarehouseStorage) s).filtersForChecks();
			return s;
		}));
		add(list, "automation_warehouse_interface_requests", NetworkHandler.GUI_WAREHOUSE_OUTPUT, GuiWarehouseInterface.class, (l, p) -> {
			int[] at = place(l, p, "warehouse_interface");
			if (l.getBlockEntity(POS) instanceof net.shadowmage.ancientwarfare.automation.tile.warehouse2.TileWarehouseInterface iface) {
				List<net.shadowmage.ancientwarfare.automation.tile.warehouse2.WarehouseInterfaceFilter> filters = new ArrayList<>();
				int[] keep = {64, 576, 0, 12};
				for (int i = 0; i < 4; i++) {
					var filter = new net.shadowmage.ancientwarfare.automation.tile.warehouse2.WarehouseInterfaceFilter();
					filter.setFilterItem(i == 2 ? ItemStack.EMPTY : new ItemStack(stockItems().get(i * 5)));
					filter.setFilterQuantity(keep[i]);
					filters.add(filter);
				}
				iface.setFilters(filters);
			}
			return at;
		});
		add(list, "automation_warehouse_stock_viewer_rows", NetworkHandler.GUI_WAREHOUSE_STOCK, GuiWarehouseStockViewer.class, (l, p) -> {
			int[] at = place(l, p, "warehouse_stock_viewer");
			if (l.getBlockEntity(POS) instanceof net.shadowmage.ancientwarfare.automation.tile.warehouse2.TileWarehouseStockViewer viewer) {
				List<net.shadowmage.ancientwarfare.automation.tile.warehouse2.TileWarehouseStockViewer.WarehouseStockFilter> filters = new ArrayList<>();
				for (int i = 0; i < 4; i++) {
					filters.add(new net.shadowmage.ancientwarfare.automation.tile.warehouse2.TileWarehouseStockViewer.WarehouseStockFilter(
							i == 3 ? ItemStack.EMPTY : new ItemStack(stockItems().get(i)), 1234 * i));
				}
				viewer.setFilters(filters);
			}
			return at;
		});
		add(list, "automation_warehouse_stock_linker_lines", NetworkHandler.GUI_WAREHOUSE_STOCK_LINKER, GuiWarehouseStockLinker.class, (l, p) -> {
			int[] at = place(l, p, "warehouse_stock_linker");
			if (l.getBlockEntity(POS) instanceof net.shadowmage.ancientwarfare.automation.tile.warehouse2.TileWarehouseStockLinker linker) {
				List<net.shadowmage.ancientwarfare.automation.tile.warehouse2.TileWarehouseStockLinker.WarehouseStockFilter> lines = new ArrayList<>();
				lines.add(new net.shadowmage.ancientwarfare.automation.tile.warehouse2.TileWarehouseStockLinker.WarehouseStockFilter(new ItemStack(Items.WHEAT), 1, 0, 128));
				lines.add(new net.shadowmage.ancientwarfare.automation.tile.warehouse2.TileWarehouseStockLinker.WarehouseStockFilter(new ItemStack(Items.IRON_INGOT), 4, 0, 16));
				linker.setFilters(lines);
			}
			return at;
		});
		//the mailbox: Mail with mail in both and a long target name, Mail with no name and no target,
		//Names with 4 names (one Is, one To), with 12 (scrolls) and empty, Sides
		String[] four = {"Home", "Southern Farm Storehouse", "Mine", "Tower"};
		String[] twelve = {"Home", "Southern Farm Storehouse", "Mine", "Tower", "Northern Warehouse", "Bakery", "Smithy", "Barracks",
				"Docks", "Quarry", "Lumber Camp", "Stables"};
		add(list, "automation_mailbox", NetworkHandler.GUI_MAILBOX_INVENTORY, GuiMailboxInventory.class,
				(l, p) -> mailbox(l, p, "Northern Warehouse", "Southern Farm Storehouse", twelve, true, 0, true));
		add(list, "automation_mailbox_unnamed", NetworkHandler.GUI_MAILBOX_INVENTORY, GuiMailboxInventory.class,
				(l, p) -> mailbox(l, p, null, null, four, false, 0, false));
		list.add(new Entry("automation_mailbox_names", NetworkHandler.GUI_MAILBOX_INVENTORY, GuiMailboxInventory.class,
				(l, p) -> mailbox(l, p, "Home", "Southern Farm Storehouse", four, false, 0, false), s -> mailboxTab(s, 1)));
		list.add(new Entry("automation_mailbox_names_12", NetworkHandler.GUI_MAILBOX_INVENTORY, GuiMailboxInventory.class,
				(l, p) -> mailbox(l, p, "Home", "Stables", twelve, false, 0, false), s -> mailboxTab(s, 1)));
		list.add(new Entry("automation_mailbox_names_empty", NetworkHandler.GUI_MAILBOX_INVENTORY, GuiMailboxInventory.class,
				(l, p) -> mailbox(l, p, null, null, new String[0], false, 0, false), s -> mailboxTab(s, 1)));
		//the two-click delete: the check presses the first row's ✘ twice (deleted) and the second row's after the window (armed again)
		list.add(new Entry("automation_mailbox_names_delete", NetworkHandler.GUI_MAILBOX_INVENTORY, GuiMailboxInventory.class,
				(l, p) -> mailbox(l, p, "Home", "Mine", four, false, 0, false), s -> mailboxTab(s, 1)));
		//the target name was deleted: the box holds its items (strip REFUSE)
		add(list, "automation_mailbox_target_gone", NetworkHandler.GUI_MAILBOX_INVENTORY, GuiMailboxInventory.class,
				(l, p) -> mailbox(l, p, "Home", "Southern Farm Storehouse", new String[] {"Home", "Mine", "Tower"}, false, 0, false));
		list.add(new Entry("automation_mailbox_sides", NetworkHandler.GUI_MAILBOX_INVENTORY, GuiMailboxInventory.class,
				(l, p) -> mailbox(l, p, "Home", "Mine", four, false, 1, false), s -> mailboxTab(s, 2)));
		add(list, "automation_stirling_generator", NetworkHandler.GUI_STIRLING_GENERATOR, GuiStirlingGenerator.class, (l, p) -> place(l, p, "stirling_generator"));
		add(list, "automation_chunk_loader_deluxe", NetworkHandler.GUI_CHUNK_LOADER_DELUXE, GuiChunkLoaderDeluxe.class, (l, p) -> place(l, p, "chunk_loader_deluxe"));
		//a burning generator, and a chunk loader keeping 5 chunks (its own and 4 more)
		add(list, "automation_stirling_generator_burning", NetworkHandler.GUI_STIRLING_GENERATOR, GuiStirlingGenerator.class, (l, p) -> {
			int[] at = place(l, p, "stirling_generator");
			if (l.getBlockEntity(POS) instanceof net.shadowmage.ancientwarfare.automation.tile.torque.TileStirlingGenerator generator) {
				generator.getItemHandler(null).insertItem(0, new ItemStack(Items.COAL, 8), false);
			}
			return at;
		});
		add(list, "automation_chunk_loader_deluxe_5", NetworkHandler.GUI_CHUNK_LOADER_DELUXE, GuiChunkLoaderDeluxe.class, (l, p) -> {
			int[] at = place(l, p, "chunk_loader_deluxe");
			if (l.getBlockEntity(POS) instanceof net.shadowmage.ancientwarfare.automation.tile.TileChunkLoaderDeluxe loader) {
				int cx = POS.getX() >> 4;
				int cz = POS.getZ() >> 4;
				for (int[] d : new int[][] {{1, 0}, {-1, 0}, {0, 2}, {-2, -2}}) {
					net.minecraft.world.level.ChunkPos pos = new net.minecraft.world.level.ChunkPos(cx + d[0], cz + d[1]);
					if (!loader.getForcedChunks().contains(pos)) {
						loader.addOrRemoveChunk(pos);
					}
				}
			}
			return at;
		});

		//structure
		Setup scannerItem = (l, p) -> {
			held(p, "structure_scanner");
			return new int[3];
		};
		add(list, "structure_scanner", NetworkHandler.GUI_SCANNER, GuiStructureScanner.class, scannerItem);
		add(list, "structure_scanner_block", NetworkHandler.GUI_SCANNER, GuiStructureScanner.class, (l, p) -> place(l, p, "structure_scanner_block"));
		list.add(new Entry("structure_scanner_validation", NetworkHandler.GUI_SCANNER, GuiStructureScanner.class, scannerItem, s -> new GuiStructureValidationSettings((GuiStructureScanner) s)));
		list.add(new Entry("structure_scanner_biomes", NetworkHandler.GUI_SCANNER, GuiStructureScanner.class, scannerItem, s -> new GuiStructureBiomeSelection((GuiStructureScanner) s)));
		list.add(new Entry("structure_scanner_dimensions", NetworkHandler.GUI_SCANNER, GuiStructureScanner.class, scannerItem, s -> new GuiDimensionSelection((GuiStructureScanner) s)));
		list.add(new Entry("structure_scanner_mods", NetworkHandler.GUI_SCANNER, GuiStructureScanner.class, scannerItem, s -> new GuiModSelection((GuiStructureScanner) s)));
		list.add(new Entry("structure_scanner_incorrect_name", NetworkHandler.GUI_SCANNER, GuiStructureScanner.class, scannerItem, s -> new GuiStructureIncorrectName((GuiStructureScanner) s)));
		add(list, "structure_builder_selection", NetworkHandler.GUI_BUILDER, GuiStructureSelection.class, (l, p) -> {
			held(p, "structure_builder");
			return new int[3];
		});
		//the drafting station: none chosen, started at 40 % with the longest loaded name, finished with
		//Output full, Needs, Structures with a search hit and with no match
		//the longest survival template loaded here (the tile drops a structure it cannot find)
		java.util.function.Supplier<String> longest = () -> net.shadowmage.ancientwarfare.structure.template.StructureTemplateManager.getSurvivalTemplates()
				.stream().max(java.util.Comparator.comparingInt(String::length).thenComparing(java.util.Comparator.reverseOrder())).orElse(null);
		add(list, "structure_drafting_station", NetworkHandler.GUI_DRAFTING_STATION, GuiDraftingStation.class,
				(l, p) -> drafting(l, p, null, false, false, 0));
		add(list, "structure_drafting_station_started", NetworkHandler.GUI_DRAFTING_STATION, GuiDraftingStation.class,
				(l, p) -> drafting(l, p, longest.get(), true, false, 40));
		add(list, "structure_drafting_station_finished", NetworkHandler.GUI_DRAFTING_STATION, GuiDraftingStation.class,
				(l, p) -> drafting(l, p, longest.get(), true, true, 0));
		list.add(new Entry("structure_drafting_station_needs", NetworkHandler.GUI_DRAFTING_STATION, GuiDraftingStation.class,
				(l, p) -> drafting(l, p, longest.get(), true, false, 40), s -> {
			((GuiDraftingStation) s).tabForChecks(1);
			return s;
		}));
		list.add(new Entry("structure_drafting_station_structures", NetworkHandler.GUI_DRAFTING_STATION, GuiDraftingStation.class,
				(l, p) -> drafting(l, p, null, false, false, 0), s -> {
			((GuiDraftingStation) s).searchForChecks("farm");
			return s;
		}));
		list.add(new Entry("structure_drafting_station_no_match", NetworkHandler.GUI_DRAFTING_STATION, GuiDraftingStation.class,
				(l, p) -> drafting(l, p, null, false, false, 0), s -> {
			((GuiDraftingStation) s).searchForChecks("zzqx");
			return s;
		}));
		add(list, "structure_spawner_advanced_block", NetworkHandler.GUI_SPAWNER_ADVANCED_BLOCK, GuiSpawnerAdvanced.class, (l, p) -> spawner(l, p));
		add(list, "structure_spawner_advanced_item", NetworkHandler.GUI_SPAWNER_ADVANCED, GuiSpawnerAdvanced.class, (l, p) -> {
			ItemStack stack = held(p, "advanced_spawner");
			CompoundTag settings = new CompoundTag();
			SpawnerSettings.getDefaultSettings().writeToNBT(settings);
			net.shadowmage.ancientwarfare.core.util.ItemTools.setTagInfo(stack, "spawnerSettings", settings);
			return new int[3];
		});
		add(list, "structure_spawner_inventory", NetworkHandler.GUI_SPAWNER_ADVANCED_BLOCK_INVENTORY, GuiSpawnerAdvancedInventory.class, (l, p) -> spawner(l, p));
		list.add(new Entry("structure_spawner_add_entity", NetworkHandler.GUI_SPAWNER_ADVANCED_BLOCK, GuiSpawnerAdvanced.class, (l, p) -> spawner(l, p),
				s -> {
					SpawnerSettings.EntitySpawnGroup group = SpawnerSettings.getDefaultSettings().getSpawnGroups().get(0);
					return new GuiSpawnerAdvancedAddEntity((GuiSpawnerAdvanced) s, group, group.getEntitiesToSpawn().get(0));
				}));
		list.add(new Entry("structure_spawner_entity_selection", NetworkHandler.GUI_SPAWNER_ADVANCED_BLOCK, GuiSpawnerAdvanced.class, (l, p) -> spawner(l, p),
				s -> new GuiSpawnerAdvancedEntitySelection((GuiSpawnerAdvanced) s, SpawnerSettings.getDefaultSettings().getSpawnGroups().get(0).getEntitiesToSpawn().get(0))));
		Setup gate = (l, p) -> {
			CompoundTag nbt = new CompoundTag();
			nbt.putLong("pos1", POS.offset(-1, 0, 0).asLong());
			nbt.putLong("pos2", POS.offset(1, 2, 0).asLong());
			nbt.putInt("type", 0);
			nbt.putFloat("edgeMax", 3);
			nbt.putInt("health", 100);
			nbt.putByte("orient", (byte) net.minecraft.core.Direction.SOUTH.ordinal());
			return new int[] {spawn(l, p, "aw_gate", nbt).getId(), 0, 0};
		};
		add(list, "structure_gate_control", NetworkHandler.GUI_GATE_CONTROL, GuiGateControl.class, gate);
		//the pack-up tile after its first click: "Sure?"
		list.add(new Entry("structure_gate_control_armed", NetworkHandler.GUI_GATE_CONTROL, GuiGateControl.class, gate, s -> {
			((GuiGateControl) s).armForChecks();
			return s;
		}));
		add(list, "structure_gate_control_creative", NetworkHandler.GUI_GATE_CONTROL_CREATIVE, GuiGateControlCreative.class, gate);
		add(list, "structure_sound_block", NetworkHandler.GUI_SOUND_BLOCK, GuiSoundBlock.class, (l, p) -> place(l, p, "sound_block"));
		list.add(new Entry("structure_sound_select", NetworkHandler.GUI_SOUND_BLOCK, GuiSoundBlock.class, (l, p) -> place(l, p, "sound_block"),
				s -> {
					((GuiSoundBlock) s).getContainer().data.addNewEntry();
					return new GuiSoundSelect((GuiSoundBlock) s, ((GuiSoundBlock) s).getContainer().data.get(((GuiSoundBlock) s).getContainer().data.size() - 1));
				}));
		add(list, "structure_loot_chest_placer", NetworkHandler.GUI_LOOT_CHEST_PLACER, GuiLootChestPlacer.class, (l, p) -> {
			held(p, "loot_chest_placer");
			return new int[3];
		});
		add(list, "structure_loot_basket", NetworkHandler.GUI_LOOT_BASKET, GuiLootBasket.class, (l, p) -> place(l, p, "loot_basket"));
		add(list, "structure_stake", NetworkHandler.GUI_STAKE, GuiStake.class, (l, p) -> place(l, p, BuiltInRegistries.BLOCK.get(rl("stake")).defaultBlockState()
				.setValue(net.shadowmage.ancientwarfare.structure.util.StructureProperties.TOP_BOTTOM_PART, net.shadowmage.ancientwarfare.structure.util.TopBottomPart.BOTTOM)));
		add(list, "structure_statue", NetworkHandler.GUI_STATUE, GuiStatue.class, (l, p) -> place(l, p, "statue"));
	}

	private static int[] factionTrader(ServerLevel level, ServerPlayer player) {
		Entity e = spawn(level, player, "faction.trader", faction());
		if (e instanceof NpcFactionTrader trader) {
			trader.getTradeList().addNewTrade();
			FactionTrade trade = trader.getTradeList().get(0);
			trade.setInputStack(0, new ItemStack(Items.GOLD_INGOT, 3));
			trade.setOutputStack(0, new ItemStack(Items.IRON_SWORD));
			trade.setMaxAvailable(5);
		}
		return new int[] {e.getId(), 0, 0};
	}
}
