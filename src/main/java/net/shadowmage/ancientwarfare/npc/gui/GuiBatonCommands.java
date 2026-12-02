package net.shadowmage.ancientwarfare.npc.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.core.gui.theme.Theme;
import net.shadowmage.ancientwarfare.core.input.InputHandler;
import net.shadowmage.ancientwarfare.core.interfaces.IWorkSite;
import net.shadowmage.ancientwarfare.core.interfaces.IWorkSite.WorkType;
import net.shadowmage.ancientwarfare.core.network.NetworkHandler;
import net.shadowmage.ancientwarfare.core.network.PacketBase;
import net.shadowmage.ancientwarfare.core.util.RayTraceUtils;
import net.shadowmage.ancientwarfare.npc.ai.NpcAI;
import net.shadowmage.ancientwarfare.npc.config.AWNPCStatics;
import net.shadowmage.ancientwarfare.npc.entity.NpcBase;
import net.shadowmage.ancientwarfare.npc.entity.NpcWorker;
import net.shadowmage.ancientwarfare.npc.item.BatonCommands;
import net.shadowmage.ancientwarfare.npc.item.BatonCommands.TargetKind;
import net.shadowmage.ancientwarfare.npc.item.ItemCommandBaton;
import net.shadowmage.ancientwarfare.npc.item.ItemCommandBaton.BatonMode;
import net.shadowmage.ancientwarfare.npc.npc_command.NpcCommand.CommandType;
import org.lwjgl.glfw.GLFW;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/*
 * The command wheel. CLIENT ONLY, a plain Screen. "H" below means the key bound to "Command wheel (with the baton)" in
 * Controls (CommandWheelKey), default H; it can be any key or mouse button. Hints show the bound keys.
 * - H down with the baton in the main hand opens it; the aim is the one taken when H went down.
 * - Every pick becomes the baton's mode ("set baton mode"). The "On pick" switch (client config baton_pick_runs,
 *   default on) decides whether the pick also runs at once:
 *   - "Apply and run": the pick runs on the selection now (aim tiles at the opening aim; greyed tiles cannot be picked),
 *     and the run key (Z) repeats it later;
 *   - "Apply": the pick only sets the mode; Z runs it. Nothing is greyed.
 * - Hold H and release over a tile: picks it. Release elsewhere (also over the switch): closes, no change.
 * - Tap H: the wheel stays open; click a tile. H again, the inventory key, right-click and Esc close without a change.
 * - Tab, or a click on a switch row, changes the switch; the wheel stays open and the mode stays.
 * - Tiles follow the mode order (ItemCommandBaton.BatonMode): the aim modes in the top half, the others below, Clear
 *   command in the side panel. The current mode is marked (fill and dot), and named in the centre.
 * Also the two lines under the crosshair while the baton is held: the mode (flashing for 2 s after it changed), and what
 * the run key would do on the current aim, or why not (orange).
 */
public class GuiBatonCommands extends Screen {
	private static final int TAP_MS = 150;
	private static final int BOX_W = 290;
	private static final int BOX_H = 180;
	private static final int SIDE_W = 104;
	private static final int BTN_W = 96;
	private static final int BTN_H = 18;
	private static final int MAX_ROWS = 7;
	private static final int SWITCH_RULE_Y = 110;
	private static final int SWITCH_HEAD_Y = 114;
	private static final int SWITCH_APPLY_Y = 126;
	private static final int SWITCH_RUN_Y = 139;
	private static final int SWITCH_W = 100;
	private static final int SWITCH_H = 12;
	private static final int HEAD = Theme.Colour.HEAD.dark();
	private static final int TXT = Theme.Colour.TXT.dark();
	private static final int SEC = Theme.Colour.HINT.dark();
	private static final int WARN = Theme.Colour.REFUSE.dark();
	private static final int FLASH_MS = 2000;
	/* pictures: -Daw.baton.hover=ASSIGN_WORKSITE draws the screen as if the mouse were over that tile */
	@Nullable
	private static final String HOVER_PROP = System.getProperty("aw.baton.hover");

	private record Slot(BatonMode mode, int dx, int dy, ItemStack icon, boolean cross) {}

	/*
	 * the ring, relative to the box centre, in the mode order: the aim modes above the divider, the others below (2 lower
	 * than the old ring, so the top heading clears Attack). The cursor starts at the screen's centre, 55 left of and 8
	 * below the box centre: no tile may sit there, or a quick hold and release would pick it.
	 */
	private static final List<Slot> RING = List.of(
			new Slot(BatonMode.ATTACK, -52, -70, new ItemStack(Items.IRON_SWORD), false),
			new Slot(BatonMode.HEAL, 52, -70, new ItemStack(Items.GLISTERING_MELON_SLICE), false),
			new Slot(BatonMode.MOVE, -84, -44, new ItemStack(Items.LEATHER_BOOTS), false),
			new Slot(BatonMode.SET_HOME, 84, -44, new ItemStack(Items.RED_BED), false),
			new Slot(BatonMode.SET_UPKEEP, -92, -16, new ItemStack(Items.BREAD), false),
			new Slot(BatonMode.ASSIGN_WORKSITE, 92, -16, new ItemStack(Items.IRON_HOE), false),
			new Slot(BatonMode.FOLLOW_ME, -92, 28, new ItemStack(Items.LEAD), false),
			new Slot(BatonMode.STOP_FOLLOWING, 92, 28, new ItemStack(Items.LEAD), true),
			new Slot(BatonMode.CLEAR_HOME, -84, 54, new ItemStack(Items.RED_BED), true),
			new Slot(BatonMode.CLEAR_UPKEEP, 84, 54, new ItemStack(Items.BREAD), true),
			new Slot(BatonMode.CLEAR_WORKSITE, 0, 76, new ItemStack(Items.IRON_HOE), true));
	private static final Slot CLEAR_SLOT = new Slot(BatonMode.CLEAR_COMMAND, 0, 0, new ItemStack(Items.BARRIER), false);
	private static final int DIVIDER_DY = 15;

	private final ItemStack baton;
	@Nullable
	private final HitResult hit;
	private final TargetKind kind;
	private final boolean targetIsWorksite;
	@Nullable
	private final IWorkSite targetSite;
	private final int selectedCount;
	private final List<Entity> selected;
	private final BatonMode current;
	private final long openedAt = System.currentTimeMillis();
	private boolean tapped;
	/* hideGui was set by this screen for the toast pass of the current frame (see init) */
	private static boolean toastsHidden;

	public GuiBatonCommands(ItemStack baton, @Nullable HitResult hit) {
		this(baton, hit, false);
	}

	/* alreadyReleased: the wheel key was let go before the screen opened (a quick tap): stay open, click to pick */
	public GuiBatonCommands(ItemStack baton, @Nullable HitResult hit, boolean alreadyReleased) {
		super(Component.translatable("guistrings.npc.baton.screen.title"));
		this.baton = baton;
		this.hit = hit;
		this.kind = BatonCommands.kindOf(hit);
		Minecraft mc = Minecraft.getInstance();
		this.targetSite = worksiteAt(mc.level, hit);
		this.targetIsWorksite = targetSite != null;
		this.selectedCount = ItemCommandBaton.selectedCount(baton);
		this.selected = mc.level == null ? List.of() : ItemCommandBaton.getCommandedEntities(mc.level, baton);
		this.current = ItemCommandBaton.getModeOf(baton);
		this.tapped = alreadyReleased;
	}

	@Nullable
	private static IWorkSite worksiteAt(@Nullable Level level, @Nullable HitResult hit) {
		if (level != null && BatonCommands.kindOf(hit) == TargetKind.BLOCK && level.getBlockEntity(((BlockHitResult) hit).getBlockPos()) instanceof IWorkSite s) {
			return s;
		}
		return null;
	}

	public static void init(IEventBus modBus) {
		ItemCommandBaton.openCommandScreen = (stack, hit, released) -> Minecraft.getInstance().setScreen(new GuiBatonCommands(stack, hit, released));
		CommandWheelKey.init(modBus);
		//the selection is drawn once: the hint line gives the count, the screen the list; the old top-left / top-right
		//text of RenderCommandOverlay is off (its boxes around the selected NPCs stay)
		net.shadowmage.ancientwarfare.npc.render.RenderCommandOverlay.drawTextHud = false;
		//chat is a HUD layer drawn under every screen and showed through the gaps; it is skipped while this is open
		net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.RenderGuiLayerEvent.Pre event) -> {
			if (Minecraft.getInstance().screen instanceof GuiBatonCommands && VanillaGuiLayers.CHAT.equals(event.getName())) {
				event.setCanceled(true);
			}
		});
		//toasts (a new player's tutorial hints) are drawn after every screen and covered the wheel's top right tile. They
		//are skipped while the wheel is open: hideGui is set after the wheel is drawn and put back at the end of the frame
		//(the hand and the block outline are drawn earlier in the frame and stay). The toasts show again when it closes.
		net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.ScreenEvent.Render.Post event) -> {
			Minecraft mc = Minecraft.getInstance();
			if (event.getScreen() instanceof GuiBatonCommands && !mc.options.hideGui) {
				mc.options.hideGui = true;
				toastsHidden = true;
			}
		});
		net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.RenderFrameEvent.Post event) -> {
			if (toastsHidden) {
				Minecraft.getInstance().options.hideGui = false;
				toastsHidden = false;
			}
		});
		modBus.addListener((RegisterGuiLayersEvent event) -> event.registerAbove(VanillaGuiLayers.CROSSHAIR,
				ResourceLocation.fromNamespaceAndPath(AncientWarfare.MOD_ID, "baton_hint"), GuiBatonCommands::renderHint));
	}

	/* the crosshair lines: what changed last, and the cached second line (worked out at most once a tick) */
	@Nullable
	private static BatonMode hintMode;
	private static long hintModeChangedAt;
	private static long hintLineTick = Long.MIN_VALUE;
	@Nullable
	private static Component hintLine2;
	private static boolean hintLine2Warn;

	/* the two lines under the crosshair */
	private static void renderHint(GuiGraphics graphics, net.minecraft.client.DeltaTracker delta) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || mc.level == null) {
			return;
		}
		ItemStack stack = mc.player.getMainHandItem();
		if (!(stack.getItem() instanceof ItemCommandBaton baton)) {
			hintMode = null;
			return;
		}
		BatonMode mode = ItemCommandBaton.getModeOf(stack);
		long now = System.currentTimeMillis();
		if (hintMode != null && hintMode != mode) {
			hintModeChangedAt = now;
		}
		hintMode = mode;
		if (mc.screen != null || mc.options.hideGui || mc.getDebugOverlay().showDebugScreen()) {
			return;
		}
		int count = ItemCommandBaton.selectedCount(stack);
		Component line1 = Component.translatable("guistrings.npc.baton.hint2", modeName(mode), count,
				InputHandler.ALT_ITEM_USE_1.getTranslatedKeyMessage(), CommandWheelKey.KEY.getTranslatedKeyMessage());
		long tick = mc.level.getGameTime();
		if (tick != hintLineTick) {
			hintLineTick = tick;
			HitResult aim = RayTraceUtils.getPlayerTarget(mc.player, baton.getRange(), 0);
			TargetKind kind = BatonCommands.kindOf(aim);
			IWorkSite site = worksiteAt(mc.level, aim);
			String reason = BatonCommands.greyReason(mode, kind, site != null, count, aim);
			List<Entity> commanded = ItemCommandBaton.getCommandedEntities(mc.level, stack);
			hintLine2Warn = reason != null || guardsOnlyItself(mode, aim, kind, count, commanded);
			hintLine2 = reason != null ? Component.translatable(reason)
					: preview(mode, aim, kind, site, count, commanded);
		}
		boolean two = hintLine2 != null && !hintLine2.getString().isEmpty();
		int widest = Math.max(mc.font.width(line1), two ? mc.font.width(hintLine2) : 0);
		//above the hotbar; in survival also above the hearts, armour and air rows
		int bottomMargin = mc.player.isCreative() || mc.player.isSpectator() ? 26 : 59;
		int[] place = hintPlace(graphics.guiWidth(), graphics.guiHeight(), bottomMargin, widest + 6, two ? 22 : 11,
				net.shadowmage.ancientwarfare.npc.glance.GlanceClient.panelRect(graphics));
		int room = place[2] - 6;
		lastHintForChecks = new int[] {place[0], place[1], place[2], two ? 22 : 11};
		drawHintLine(graphics, mc, line1, place, 0, room, now - hintModeChangedAt < FLASH_MS ? HEAD : Theme.Colour.BODY.dark());
		if (two) {
			drawHintLine(graphics, mc, hintLine2, place, 11, room, hintLine2Warn ? WARN : Theme.Colour.BODY.dark());
		}
	}

	/* checks (showcase HUD subjects): the hint lines' block in the last frame drawn, x y w h */
	@Nullable
	public static int[] lastHintForChecks;

	/*
	 * Where the hint lines go (x, y, width of their block, GUI coordinates): centred 40 px under the crosshair, unless the
	 * look-at panel (this frame's rectangle) is there. Then, in order: centred under the panel, ending left of the panel,
	 * centred above the panel; each must stay clear of the crosshair, inside the screen and above the hotbar and its
	 * bars (bottomMargin). Last resort: left of the panel, the lines cut to fit there.
	 */
	static int[] hintPlace(int gw, int gh, int bottomMargin, int w, int h, @Nullable int[] panel) {
		int cx = gw / 2;
		int bottom = gh - bottomMargin;
		int[][] tries = panel == null ? new int[][] {{cx - w / 2, gh / 2 + 38}} : new int[][] {
				{cx - w / 2, gh / 2 + 38},
				{cx - w / 2, panel[1] + panel[3] + 4},
				{panel[0] - 4 - w, gh / 2 + 38},
				{cx - w / 2, panel[1] - 4 - h}};
		for (int[] t : tries) {
			if (t[0] >= 2 && t[0] + w <= gw - 2 && t[1] >= 2 && t[1] + h <= bottom && !overlaps(t[0], t[1], w, h, cx - 10, gh / 2 - 10, 20, 20)
					&& (panel == null || !overlaps(t[0], t[1], w, h, panel[0] - 2, panel[1] - 2, panel[2] + 4, panel[3] + 4))) {
				return new int[] {t[0], t[1], w};
			}
		}
		int right = panel[0] - 4;
		return new int[] {2, Math.min(gh / 2 + 38, bottom - h), Math.max(20, right - 2)};
	}

	private static boolean overlaps(int x, int y, int w, int h, int ox, int oy, int ow, int oh) {
		return x < ox + ow && ox < x + w && y < oy + oh && oy < y + h;
	}

	private static void drawHintLine(GuiGraphics graphics, Minecraft mc, Component line, int[] place, int dy, int room, int colour) {
		String text = net.shadowmage.ancientwarfare.core.gui.kit.Kit.cut(line, room);
		int w = mc.font.width(text);
		int x = place[0] + 3 + (room - w) / 2;
		int y = place[1] + 2 + dy;
		graphics.fill(x - 3, y - 2, x + w + 3, y + mc.font.lineHeight, Theme.Colour.HINT_BACK.dark());
		graphics.drawString(mc.font, text, x, y, colour, true);
	}

	private static Component modeName(BatonMode mode) {
		return Component.translatable("guistrings.npc.baton.screen." + mode.name().toLowerCase(java.util.Locale.ROOT));
	}

	private static boolean pickRuns() {
		return AWNPCStatics.batonPickRuns;
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	private int boxLeft() {
		return (width - (SIDE_W + 6 + BOX_W)) / 2 + SIDE_W + 6;
	}

	private int boxTop() {
		return (height - BOX_H) / 2 - 8;
	}

	private int sideLeft() {
		return boxLeft() - 6 - SIDE_W;
	}

	private int[] slotRect(Slot slot) {
		if (slot == CLEAR_SLOT) {
			return new int[] {sideLeft(), boxTop() + BOX_H - BTN_H - 4, SIDE_W - 4, BTN_H};
		}
		int cx = boxLeft() + BOX_W / 2;
		int cy = boxTop() + BOX_H / 2;
		return new int[] {cx + slot.dx() - BTN_W / 2, cy + slot.dy() - BTN_H / 2, BTN_W, BTN_H};
	}

	private List<Slot> slots() {
		List<Slot> all = new ArrayList<>(RING);
		all.add(CLEAR_SLOT);
		return all;
	}

	@Nullable
	private Slot slotAt(double mouseX, double mouseY) {
		if (HOVER_PROP != null) {
			return slots().stream().filter(s -> s.mode().name().equals(HOVER_PROP)).findFirst().orElse(null);
		}
		for (Slot slot : slots()) {
			int[] r = slotRect(slot);
			if (mouseX >= r[0] && mouseX < r[0] + r[2] && mouseY >= r[1] && mouseY < r[1] + r[3]) {
				return slot;
			}
		}
		return null;
	}

	/* the switch row under the mouse: TRUE for "Apply and run", FALSE for "Apply", null for neither */
	@Nullable
	private Boolean switchRowAt(double mouseX, double mouseY) {
		int x = sideLeft() + 2;
		if (mouseX < x || mouseX >= x + SWITCH_W) {
			return null;
		}
		int top = boxTop();
		if (mouseY >= top + SWITCH_APPLY_Y && mouseY < top + SWITCH_APPLY_Y + SWITCH_H) {
			return Boolean.FALSE;
		}
		if (mouseY >= top + SWITCH_RUN_Y && mouseY < top + SWITCH_RUN_Y + SWITCH_H) {
			return Boolean.TRUE;
		}
		return null;
	}

	/* null when the tile can be picked; greying applies only with the switch on "Apply and run" */
	@Nullable
	private String greyReason(BatonMode mode) {
		return pickRuns() ? BatonCommands.greyReason(mode, kind, targetIsWorksite, selectedCount, hit) : null;
	}

	@Override
	public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		//no blur: the player should still see what they aimed at
		graphics.fill(0, 0, width, height, Theme.Colour.SCRIM.dark());
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		super.render(graphics, mouseX, mouseY, partialTick);
		int left = boxLeft();
		int top = boxTop();
		graphics.fill(left, top, left + BOX_W, top + BOX_H, Theme.Colour.PANEL.dark());
		graphics.renderOutline(left, top, BOX_W, BOX_H, Theme.Colour.PANEL_LINE.dark());
		renderSelection(graphics, sideLeft(), top);
		renderSwitch(graphics, sideLeft(), top, mouseX, mouseY);
		renderHeadings(graphics, left, top);
		renderCentre(graphics, left + BOX_W / 2, top + BOX_H / 2);
		Slot hovered = slotAt(mouseX, mouseY);
		for (Slot slot : slots()) {
			renderSlot(graphics, slot, slot == hovered);
		}
		renderStrip(graphics, hovered, top + BOX_H + 4);
	}

	private void renderHeadings(GuiGraphics graphics, int left, int top) {
		Component runKey = InputHandler.ALT_ITEM_USE_1.getTranslatedKeyMessage();
		Component upper = pickRuns() ? Component.translatable("guistrings.npc.baton.screen.head_aimed") : Component.translatable("guistrings.npc.baton.screen.head_aim", runKey);
		Component lower = pickRuns() ? Component.translatable("guistrings.npc.baton.screen.head_now") : Component.translatable("guistrings.npc.baton.screen.head_anywhere", runKey);
		graphics.drawString(font, net.shadowmage.ancientwarfare.core.gui.kit.Kit.cut(upper, BOX_W - 8), left + 4, top + 2, HEAD, false);
		int dividerY = top + BOX_H / 2 + DIVIDER_DY;
		String lowerText = net.shadowmage.ancientwarfare.core.gui.kit.Kit.cut(lower, BOX_W - 16);
		int lowerW = font.width(lowerText);
		graphics.drawString(font, lowerText, left + 8, dividerY - 9, HEAD, false);
		graphics.fill(left + 4, dividerY, left + 6, dividerY + 1, Theme.Colour.PANEL_LINE.dark());
		graphics.fill(left + 10 + lowerW, dividerY, left + BOX_W - 4, dividerY + 1, Theme.Colour.PANEL_LINE.dark());
	}

	private void renderCentre(GuiGraphics graphics, int cx, int cy) {
		//2 px above the lower heading, which starts at cy + 6 (they touched)
		graphics.drawCenteredString(font, Component.translatable("guistrings.npc.baton.screen.mode_now"), cx, cy - 15, SEC);
		graphics.drawCenteredString(font, modeName(current), cx, cy - 4, HEAD);
	}

	private void renderSlot(GuiGraphics graphics, Slot slot, boolean hovered) {
		int[] r = slotRect(slot);
		boolean enabled = greyReason(slot.mode()) == null;
		boolean isCurrent = slot.mode() == current;
		int fillColour = !enabled ? Theme.Colour.TILE_OFF.dark() : hovered ? Theme.Colour.TILE_HOVER.dark() : isCurrent ? Theme.Colour.TILE_CURRENT.dark() : Theme.Colour.TILE.dark();
		graphics.fill(r[0], r[1], r[0] + r[2], r[1] + r[3], fillColour);
		if (hovered) {
			graphics.renderOutline(r[0], r[1], r[2], r[3], enabled ? Theme.Colour.TILE_EDGE.dark() : Theme.Colour.TILE_EDGE_OFF.dark());
		}
		graphics.renderItem(slot.icon(), r[0] + 1, r[1] + 1);
		if (slot.cross()) {
			graphics.pose().pushPose();
			graphics.pose().translate(0, 0, 300);
			graphics.drawString(font, "x", r[0] + 11, r[1] + 9, Theme.Colour.MARK.dark(), true);
			graphics.pose().popPose();
		}
		int textRoom = r[2] - 21 - (isCurrent ? 6 : 0);
		String text = net.shadowmage.ancientwarfare.core.gui.kit.Kit.cut(modeName(slot.mode()), textRoom);
		graphics.drawString(font, text, r[0] + 19, r[1] + (BTN_H - 8) / 2, enabled ? TXT : Theme.Colour.OFF_TXT.dark(), true);
		if (isCurrent) {
			//the current mode's dot
			graphics.fill(r[0] + r[2] - 6, r[1] + 7, r[0] + r[2] - 2, r[1] + 11, HEAD);
		}
	}

	private void renderSelection(GuiGraphics graphics, int x, int y) {
		graphics.fill(x, y, x + SIDE_W, y + BOX_H, Theme.Colour.PANEL.dark());
		graphics.drawString(font, Component.translatable("guistrings.npc.baton.screen.selected", selectedCount), x + 3, y + 3, HEAD, true);
		int row = 0;
		for (Entity e : selected) {
			if (row >= MAX_ROWS) {
				break;
			}
			if (!(e instanceof NpcBase npc)) {
				continue;
			}
			int ly = y + 15 + row * 11;
			Component job = Component.translatable(npc.getJobNameKey());
			String state = Component.translatable(stateKey(npc)).getString();
			int stateW = font.width(state);
			String first = npc.hasCustomName() && npc.getCustomName() != null ? npc.getCustomName().getString() + " " + job.getString() : job.getString();
			graphics.drawString(font, net.shadowmage.ancientwarfare.core.gui.kit.Kit.cut(Component.literal(first), SIDE_W - 10 - stateW), x + 3, ly, TXT, false);
			graphics.drawString(font, state, x + SIDE_W - 3 - stateW, ly, Theme.Colour.SEC.dark(), false);
			row++;
		}
		int more = selectedCount - row;
		if (more > 0) {
			graphics.drawString(font, Component.translatable("guistrings.npc.baton.screen.more", more), x + 3, y + 15 + row * 11, Theme.Colour.SEC.dark(), false);
		}
	}

	/* the "On pick" switch: two radio rows, no tile look, so it cannot be taken for a command */
	private void renderSwitch(GuiGraphics graphics, int x, int y, int mouseX, int mouseY) {
		graphics.fill(x + 3, y + SWITCH_RULE_Y, x + SIDE_W - 3, y + SWITCH_RULE_Y + 1, Theme.Colour.RULE.dark());
		graphics.drawString(font, net.shadowmage.ancientwarfare.core.gui.kit.Kit.cut(Component.translatable("guistrings.npc.baton.screen.on_pick"), SIDE_W - 6), x + 3, y + SWITCH_HEAD_Y, HEAD, false);
		Boolean hoveredRow = switchRowAt(mouseX, mouseY);
		renderSwitchRow(graphics, x + 2, y + SWITCH_APPLY_Y, "guistrings.npc.baton.screen.pick_apply", !pickRuns(), Boolean.FALSE.equals(hoveredRow));
		renderSwitchRow(graphics, x + 2, y + SWITCH_RUN_Y, "guistrings.npc.baton.screen.pick_run", pickRuns(), Boolean.TRUE.equals(hoveredRow));
	}

	private void renderSwitchRow(GuiGraphics graphics, int x, int y, String key, boolean marked, boolean hovered) {
		if (marked || hovered) {
			graphics.fill(x, y, x + SWITCH_W, y + SWITCH_H, marked ? Theme.Colour.SWITCH_ROW.dark() : Theme.Colour.SWITCH_ROW_HOVER.dark());
		}
		graphics.fill(x + 2, y + 2, x + 10, y + 10, Theme.Colour.SWITCH_BOX.dark());
		if (marked) {
			graphics.fill(x + 4, y + 4, x + 8, y + 8, HEAD);
		}
		graphics.drawString(font, net.shadowmage.ancientwarfare.core.gui.kit.Kit.cut(Component.translatable(key), SWITCH_W - 16), x + 14, y + 2, marked ? TXT : SEC, false);
	}

	private void renderStrip(GuiGraphics graphics, @Nullable Slot hovered, int y) {
		int left = sideLeft();
		int w = SIDE_W + 6 + BOX_W;
		graphics.fill(left, y, left + w, y + 32, Theme.Colour.PANEL.dark());
		Component runKey = InputHandler.ALT_ITEM_USE_1.getTranslatedKeyMessage();
		if (hovered != null) {
			Component line1;
			Component line2;
			boolean warn = false;
			if (pickRuns()) {
				String reason = greyReason(hovered.mode());
				warn = reason != null || guardsOnlyItself(hovered.mode(), hit, kind, selectedCount, selected);
				line1 = reason != null ? Component.translatable(reason) : preview(hovered.mode(), hit, kind, targetSite, selectedCount, selected);
				line2 = Component.translatable("guistrings.npc.baton.screen.becomes_mode_run", runKey);
			} else {
				line1 = Component.translatable("guistrings.npc.baton.screen.z." + hovered.mode().name().toLowerCase(java.util.Locale.ROOT), runKey);
				line2 = Component.translatable(selectedCount <= 0 ? "guistrings.npc.baton.screen.hint_none_selected"
						: hovered.mode() == current ? "guistrings.npc.baton.screen.mode_is_now" : "guistrings.npc.baton.screen.becomes_mode_apply");
			}
			graphics.drawString(font, net.shadowmage.ancientwarfare.core.gui.kit.Kit.cut(line1, w - 6), left + 3, y + 2, warn ? WARN : TXT, true);
			graphics.drawString(font, net.shadowmage.ancientwarfare.core.gui.kit.Kit.cut(line2, w - 6), left + 3, y + 12, SEC, false);
		}
		Component wheelKey = CommandWheelKey.KEY.getTranslatedKeyMessage();
		Component help = tapped
				? Component.translatable(pickRuns() ? "guistrings.npc.baton.screen.help_run" : "guistrings.npc.baton.screen.help_apply", wheelKey,
				Minecraft.getInstance().options.keyInventory.getTranslatedKeyMessage())
				: Component.translatable(pickRuns() ? "guistrings.npc.baton.screen.help_hold_run" : "guistrings.npc.baton.screen.help_hold_apply", wheelKey);
		graphics.drawString(font, net.shadowmage.ancientwarfare.core.gui.kit.Kit.cut(help, w - 6), left + 3, y + 22, SEC, false);
	}

	/* what the NPC is doing, from the synced AI task flags only */
	static String stateKey(NpcBase npc) {
		int t = npc.getAITasks();
		String s = (t & NpcAI.TASK_SLEEP) != 0 ? "asleep"
				: (t & NpcAI.TASK_FLEE) != 0 ? "fleeing"
				: (t & NpcAI.TASK_ATTACK) != 0 ? "fighting"
				: (t & NpcAI.TASK_RAIN) != 0 ? "sheltering"
				: (t & NpcAI.TASK_IDLE_HUNGRY) != 0 ? "hungry"
				: (t & NpcAI.TASK_FOLLOW) != 0 ? "following"
				: (t & NpcAI.TASK_WORK) != 0 ? "working"
				: (t & NpcAI.TASK_UPKEEP) != 0 ? "upkeep"
				: (t & NpcAI.TASK_MOVE) != 0 ? "moving"
				: (t & NpcAI.TASK_GUARD) != 0 ? "guarding"
				: (t & NpcAI.TASK_PATROL) != 0 ? "patrolling"
				: (t & NpcAI.TASK_GO_HOME) != 0 ? "going_home"
				: "idle";
		return "guistrings.npc.baton.screen.state." + s;
	}

	private static Component targetName(@Nullable HitResult hit, TargetKind kind) {
		Minecraft mc = Minecraft.getInstance();
		if (kind == TargetKind.ENTITY) {
			Entity e = ((EntityHitResult) hit).getEntity();
			return e instanceof NpcBase npc && npc.hasCustomName() && npc.getCustomName() != null ? npc.getCustomName() : e.getName();
		}
		if (kind == TargetKind.BLOCK && mc.level != null) {
			BlockPos pos = ((BlockHitResult) hit).getBlockPos();
			return Component.translatable("guistrings.npc.baton.screen.block_at", mc.level.getBlockState(pos).getBlock().getName(), pos.getX(), pos.getY(), pos.getZ());
		}
		return Component.translatable("guistrings.npc.baton.screen.nothing");
	}

	/* what the mode would do, to how many, on what (the wheel's strip and the crosshair's second line) */
	private static Component preview(BatonMode mode, @Nullable HitResult hit, TargetKind kind, @Nullable IWorkSite targetSite, int selectedCount, List<Entity> selected) {
		CommandType c = BatonCommands.commandFor(mode, kind);
		if (guardsOnlyItself(mode, hit, kind, selectedCount, selected)) {
			return Component.translatable(BatonCommands.GUARD_SELF);
		}
		int count = BatonCommands.previewCount(mode, kind, selectedCount, targetSelected(hit, kind, selected));
		String key = "guistrings.npc.baton.screen.preview." + (c == null ? "none" : c.name().toLowerCase(java.util.Locale.ROOT));
		MutableComponent line = Component.translatable(key, count, targetName(hit, kind));
		if (mode == BatonMode.HEAL && c != null && selected.size() >= selectedCount) {
			//the whole selection is loaded: only medics take a Heal order, the others are named as left out
			BatonCommands.HealSplit split = BatonCommands.healSplit(selected);
			List<String> notMedics = new ArrayList<>();
			split.leftOut().forEach(npc -> notMedics.add(nameWithJob(npc)));
			int medics = split.medics();
			if (medics == 0) {
				return Component.translatable("guistrings.npc.baton.no_medics");
			}
			//one medic and one left out read in the singular
			MutableComponent out = medics == 1 ? Component.translatable(key + "_one", targetName(hit, kind)) : Component.translatable(key, medics, targetName(hit, kind));
			if (!notMedics.isEmpty()) {
				out.append(" ").append(Component.translatable(notMedics.size() == 1 ? "guistrings.npc.baton.screen.not_medics_one" : "guistrings.npc.baton.screen.not_medics",
						String.join(", ", notMedics)));
			}
			return out;
		}
		if (mode == BatonMode.ASSIGN_WORKSITE && targetSite != null && selected.size() >= selectedCount) {
			//the whole selection is loaded, so the client can count the way the server's chat line does: only workers
			//are assigned; a worker with the wrong tool "cannot work there"; other NPCs are left out
			Minecraft mc = Minecraft.getInstance();
			BlockPos pos = ((BlockHitResult) hit).getBlockPos();
			Component siteName = mc.level == null ? Component.empty() : mc.level.getBlockState(pos).getBlock().getName();
			WorkType type = targetSite.getWorkType();
			List<String> cannot = new ArrayList<>();
			List<String> notWorkers = new ArrayList<>();
			int can = 0;
			for (Entity e : selected) {
				if (!(e instanceof NpcBase npc)) {
					continue;
				}
				if (e instanceof NpcWorker w) {
					if (w.canWorkAt(type)) {
						can++;
					} else {
						cannot.add(nameWithJob(npc));
					}
				} else {
					notWorkers.add(nameWithJob(npc));
				}
			}
			if (can + cannot.size() == 0) {
				return Component.translatable("guistrings.npc.baton.screen.preview.no_workers");
			}
			MutableComponent out = Component.translatable("guistrings.npc.baton.screen.preview.assign_workers", can, siteName, pos.getX(), pos.getY(), pos.getZ());
			if (!cannot.isEmpty()) {
				out.append(" ").append(Component.translatable("guistrings.npc.baton.screen.cannot", String.join(", ", cannot)));
			}
			if (!notWorkers.isEmpty()) {
				out.append(" ").append(Component.translatable("guistrings.npc.baton.screen.not_workers", String.join(", ", notWorkers)));
			}
			return out;
		}
		return line;
	}

	/* the aimed-at entity is one of the selected NPCs (only loaded ones can be seen) */
	private static boolean targetSelected(@Nullable HitResult hit, TargetKind kind, List<Entity> selected) {
		if (kind != TargetKind.ENTITY || !(hit instanceof EntityHitResult eh)) {
			return false;
		}
		int id = eh.getEntity().getId();
		return selected.stream().anyMatch(e -> e.getId() == id);
	}

	/* a Guard at the only selected NPC: nothing would be ordered, so the previews say why (in orange) */
	private static boolean guardsOnlyItself(BatonMode mode, @Nullable HitResult hit, TargetKind kind, int selectedCount, List<Entity> selected) {
		return BatonCommands.commandFor(mode, kind) == CommandType.GUARD
				&& BatonCommands.previewCount(mode, kind, selectedCount, targetSelected(hit, kind, selected)) <= 0;
	}

	private static String nameWithJob(NpcBase npc) {
		String job = Component.translatable(npc.getJobNameKey()).getString();
		return npc.hasCustomName() && npc.getCustomName() != null ? npc.getCustomName().getString() + " (" + job.toLowerCase(java.util.Locale.ROOT) + ")" : job;
	}

	/* a pick: sends the command (switch on "Apply and run") and the new mode; false when the tile cannot be picked */
	private boolean pick(@Nullable Slot slot) {
		Player player = Minecraft.getInstance().player;
		if (slot == null || player == null) {
			return false;
		}
		List<PacketBase> packets = BatonCommands.pickPackets(slot.mode(), pickRuns(), hit, targetIsWorksite, selectedCount, player);
		if (packets == null) {
			return false;
		}
		packets.forEach(NetworkHandler::sendToServer);
		//the held stack shows the new mode at once; the server's copy follows with the next sync
		ItemCommandBaton.setMode(baton, slot.mode());
		return true;
	}

	private void toggleSwitch(boolean runs) {
		AWNPCStatics.setBatonPickRuns(runs);
		triggerImmediateNarration(false);
	}

	@Override
	protected void updateNarrationState(NarrationElementOutput output) {
		super.updateNarrationState(output);
		output.add(NarratedElementType.HINT, Component.translatable("guistrings.npc.baton.screen.on_pick_narration",
				Component.translatable(pickRuns() ? "guistrings.npc.baton.screen.pick_run" : "guistrings.npc.baton.screen.pick_apply")));
	}

	@Override
	public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
		if (keyCode == GLFW.GLFW_KEY_TAB) {
			toggleSwitch(!pickRuns());
			return true;
		}
		Minecraft mc = Minecraft.getInstance();
		if (mc.options.keyInventory.matches(keyCode, scanCode) || tapped && CommandWheelKey.KEY.matches(keyCode, scanCode)) {
			onClose();
			return true;
		}
		return super.keyPressed(keyCode, scanCode, modifiers);
	}

	/* the wheel follows its own key binding (CommandWheelKey), a key or a mouse button */
	@Override
	public boolean keyReleased(int keyCode, int scanCode, int modifiers) {
		if (!tapped && CommandWheelKey.KEY.matches(keyCode, scanCode)) {
			wheelKeyReleased();
			return true;
		}
		return super.keyReleased(keyCode, scanCode, modifiers);
	}

	@Override
	public boolean mouseReleased(double mouseX, double mouseY, int button) {
		if (!tapped && CommandWheelKey.KEY.matchesMouse(button)) {
			wheelKeyReleased();
			return true;
		}
		return super.mouseReleased(mouseX, mouseY, button);
	}

	/* released over a tile: a pick; anywhere else, the switch rows included, the wheel closes without a change */
	private void wheelKeyReleased() {
		if (System.currentTimeMillis() - openedAt < TAP_MS) {
			tapped = true; //a tap: stay open, click to pick
			return;
		}
		Minecraft mc = Minecraft.getInstance();
		double mx = mc.mouseHandler.xpos() * width / mc.getWindow().getScreenWidth();
		double my = mc.mouseHandler.ypos() * height / mc.getWindow().getScreenHeight();
		pick(slotAt(mx, my));
		onClose();
	}

	@Override
	public boolean mouseClicked(double mouseX, double mouseY, int button) {
		if (tapped && CommandWheelKey.KEY.matchesMouse(button)) {
			onClose();
			return true;
		}
		if (button == 1) {
			onClose();
			return true;
		}
		if (button == 0) {
			Boolean row = switchRowAt(mouseX, mouseY);
			if (row != null) {
				toggleSwitch(row);
				return true;
			}
			Slot slot = slotAt(mouseX, mouseY);
			if (slot != null && pick(slot)) {
				onClose();
				return true;
			}
		}
		return super.mouseClicked(mouseX, mouseY, button);
	}
}
