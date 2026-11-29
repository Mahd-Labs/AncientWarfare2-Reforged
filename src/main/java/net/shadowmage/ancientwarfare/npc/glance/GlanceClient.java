package net.shadowmage.ancientwarfare.npc.glance;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.common.NeoForge;
import net.shadowmage.ancientwarfare.core.gui.theme.Theme;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.automation.tile.worksite.TileWorksiteBase;
import net.shadowmage.ancientwarfare.core.network.NetworkHandler;
import net.shadowmage.ancientwarfare.core.util.RayTraceUtils;
import net.shadowmage.ancientwarfare.npc.config.AWNPCStatics;
import net.shadowmage.ancientwarfare.npc.entity.NpcPlayerOwned;

import java.util.ArrayList;
import java.util.List;

/*
 * UI prototype (branch ui-explore): the look-at panel, client side.
 * - Each client tick with no screen open: ray cast 8 blocks (the baton's helper); a target is any owned NPC or a
 *   worksite block. On a target change the shown lines are cleared at once; a request goes out on a change, when
 *   sneaking changes, and every 10 ticks while the target stays.
 * - The panel is a GUI layer above the crosshair layer ("ancientwarfare:glance"): F1 hides it; hidden with the debug
 *   screen or a screen open, and 2 s after the last answer.
 * - Client config glance_overlay (ancientwarfare-npc-client.toml, default on) and one key, unbound by default.
 * - Screenshot support: with -Daw.glance.keep=true the last answer stays (no 2 s timeout), for pictures.
 */
public final class GlanceClient {
	private static final int REQUEST_TICKS = 10;
	private static final int SHOW_TICKS = 40;
	private static final int WIDTH = 160; //the base width; the panel grows to its widest line, at most MAX_WIDTH
	private static final int MAX_WIDTH = 260;
	private static final boolean KEEP = Boolean.getBoolean("aw.glance.keep");
	/* pictures: -Daw.glance.detail=true asks for the detailed (sneaking) panel without sneaking */
	private static final boolean DETAIL = Boolean.getBoolean("aw.glance.detail");
	public static final KeyMapping TOGGLE = new KeyMapping("key.ancientwarfare.glance_toggle", InputConstants.UNKNOWN.getValue(), "keybind.category.awCore");

	private static Object target; //Integer entity id or BlockPos
	private static boolean lastSneaking;
	private static int ticksSinceRequest;
	private static int ticksSinceAnswer = Integer.MAX_VALUE / 2;
	private static List<Component> lines = new ArrayList<>();
	private static int barLine = -1;
	private static float bar;
	/* checks (showcase HUD subjects): the panel's rectangle in the last frame drawn, x y w h, or null */
	@javax.annotation.Nullable
	public static int[] lastPanelForChecks;

	/* where the panel goes this frame and what it shows; null when it is not shown */
	private record Layout(int x, int y, int width, int height, List<net.minecraft.util.FormattedCharSequence> rows, List<Integer> rowOf) {}
	/* the target is nearer than NEAR blocks: the panel moves to the screen's right edge so it does not cover it */
	private static final double NEAR = 4D;
	private static boolean near;
	private static final int NEAR_WIDTH = 140;

	private GlanceClient() {}

	private static java.lang.reflect.Field toastSlots;
	private static boolean toastSlotsFailed;

	/* the lowest pixel row taken by toasts (32 per slot, from the top), 0 when none; read from ToastComponent's slots */
	private static int toastsBottom() {
		if (toastSlotsFailed) {
			return 0;
		}
		try {
			if (toastSlots == null) {
				toastSlots = net.minecraft.client.gui.components.toasts.ToastComponent.class.getDeclaredField("occupiedSlots");
				toastSlots.setAccessible(true);
			}
			java.util.BitSet slots = (java.util.BitSet) toastSlots.get(Minecraft.getInstance().getToasts());
			return slots.isEmpty() ? 0 : slots.length() * 32;
		}
		catch (ReflectiveOperationException | RuntimeException e) {
			toastSlotsFailed = true; //the panel then just stays where it is
			return 0;
		}
	}

	public static void init(IEventBus modBus) {
		GlanceClientHook.answer = GlanceClient::onAnswer;
		modBus.addListener((RegisterGuiLayersEvent event) -> event.registerAbove(VanillaGuiLayers.CROSSHAIR, ResourceLocation.fromNamespaceAndPath(AncientWarfare.MOD_ID, "glance"), GlanceClient::render));
		modBus.addListener((RegisterKeyMappingsEvent event) -> event.register(TOGGLE));
		NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post event) -> tick());
	}

	private static void tick() {
		Minecraft mc = Minecraft.getInstance();
		while (TOGGLE.consumeClick()) {
			AWNPCStatics.setGlanceOverlay(!AWNPCStatics.glanceOverlay);
		}
		ticksSinceAnswer++;
		if (mc.player == null || mc.level == null || mc.screen != null || mc.player.isSpectator() || !AWNPCStatics.glanceOverlay) {
			return;
		}
		Object now = null;
		HitResult hit = RayTraceUtils.getPlayerTarget(mc.player, 8, 0);
		if (hit instanceof EntityHitResult entityHit && entityHit.getEntity() instanceof NpcPlayerOwned) {
			now = entityHit.getEntity().getId();
		} else if (hit instanceof BlockHitResult blockHit && hit.getType() == HitResult.Type.BLOCK && (mc.level.getBlockEntity(blockHit.getBlockPos()) instanceof TileWorksiteBase
				|| mc.level.getBlockEntity(blockHit.getBlockPos()) instanceof net.shadowmage.ancientwarfare.automation.armoury.TileArmoury)) {
			now = blockHit.getBlockPos().immutable();
		}
		boolean sneaking = DETAIL || mc.player.isShiftKeyDown();
		if (now == null) {
			//looking at nothing (or at something without a panel) clears it at once, also with aw.glance.keep
			target = null;
			lines = new ArrayList<>();
			barLine = -1;
			return;
		}
		near = hit.getLocation().distanceTo(mc.player.getEyePosition()) < NEAR;
		boolean changed = !now.equals(target);
		if (changed) {
			lines = new ArrayList<>(); //never show the old target's lines on the new one
			barLine = -1;
		}
		ticksSinceRequest++;
		if (changed || sneaking != lastSneaking || ticksSinceRequest >= REQUEST_TICKS) {
			target = now;
			lastSneaking = sneaking;
			ticksSinceRequest = 0;
			NetworkHandler.sendToServer(now instanceof Integer id ? new PacketGlanceRequest(true, id, BlockPos.ZERO, sneaking) : new PacketGlanceRequest(false, 0, (BlockPos) now, sneaking));
		}
	}

	private static void onAnswer(PacketGlance answer) {
		Object about = answer.entity ? (Object) answer.entityId : answer.pos;
		if (!about.equals(target)) {
			return; //an answer about something no longer looked at
		}
		lines = answer.lines;
		barLine = answer.barLine;
		bar = answer.bar;
		ticksSinceAnswer = 0;
	}

	/*
	 * The panel's rectangle in this frame (x, y, width, height in GUI coordinates), or null when it is not shown. Worked
	 * out from the same state as the drawing, so another HUD layer (the baton's hint line) can keep clear of it in the
	 * same frame, whichever layer is drawn first.
	 */
	@javax.annotation.Nullable
	public static int[] panelRect(GuiGraphics graphics) {
		Layout l = layout(graphics);
		return l == null ? null : new int[] {l.x(), l.y(), l.width(), l.height()};
	}

	private static void render(GuiGraphics graphics, DeltaTracker delta) {
		Layout l = layout(graphics);
		lastPanelForChecks = l == null ? null : new int[] {l.x(), l.y(), l.width(), l.height()};
		if (l == null) {
			return;
		}
		Minecraft mc = Minecraft.getInstance();
		Font font = mc.font;
		int x = l.x();
		int y = l.y();
		int width = l.width();
		int height = l.height();
		List<net.minecraft.util.FormattedCharSequence> rows = l.rows();
		List<Integer> rowOf = l.rowOf();
		int lineHeight = font.lineHeight + 2;
		graphics.fill(x, y, x + width, y + height, Theme.Colour.HUD.dark());
		graphics.renderOutline(x, y, width, height, Theme.Colour.HUD_LINE.dark());
		for (int r = 0; r < rows.size(); r++) {
			int ly = y + 4 + r * lineHeight;
			int i = rowOf.get(r);
			net.minecraft.util.FormattedCharSequence row = rows.get(r);
			graphics.drawString(font, row, x + 4, ly, i == 0 ? Theme.Colour.TITLE.dark() : Theme.Colour.BODY.dark(), false);
			if (i == barLine) {
				int barX = x + 4 + font.width(row) + 6;
				int barW = x + width - 6 - barX;
				if (barW > 10) {
					graphics.fill(barX, ly + 1, barX + barW, ly + font.lineHeight - 1, Theme.Colour.TRACK.dark());
					graphics.fill(barX, ly + 1, barX + (int) (barW * Math.max(0F, Math.min(1F, bar))), ly + font.lineHeight - 1, bar < 0.25F ? Theme.Colour.LOW.dark() : Theme.Colour.GOOD.dark());
				}
			}
		}
	}

	@javax.annotation.Nullable
	private static Layout layout(GuiGraphics graphics) {
		Minecraft mc = Minecraft.getInstance();
		if (lines.isEmpty() || mc.screen != null || mc.getDebugOverlay().showDebugScreen() || !AWNPCStatics.glanceOverlay
				|| (!KEEP && (ticksSinceAnswer > SHOW_TICKS || target == null))) {
			return null;
		}
		Font font = mc.font;
		//when the target is close it fills the middle of the screen; a narrow panel at the right edge keeps clear
		//of it (an NPC 1.5 to 3 blocks away covers about 35 px either side of the crosshair at GUI scale 3)
		int maxWidth = near ? NEAR_WIDTH : Math.min(MAX_WIDTH, graphics.guiWidth() - (graphics.guiWidth() / 2 + 12) - 4);
		int width = Math.min(WIDTH, maxWidth);
		for (Component line : lines) {
			width = Math.max(width, Math.min(maxWidth, font.width(line) + 8 + 50)); //room for a bar after the widest line
		}
		int x = near ? graphics.guiWidth() - width - 4 : graphics.guiWidth() / 2 + 12;
		//long lines wrap inside the panel instead of running off the screen; a bar line is never wrapped
		List<net.minecraft.util.FormattedCharSequence> rows = new ArrayList<>();
		List<Integer> rowOf = new ArrayList<>();
		for (int i = 0; i < lines.size(); i++) {
			if (i == barLine) {
				rows.add(lines.get(i).getVisualOrderText());
				rowOf.add(i);
				continue;
			}
			for (net.minecraft.util.FormattedCharSequence part : font.split(lines.get(i), width - 8)) {
				rows.add(part);
				rowOf.add(i);
			}
		}
		int lineHeight = font.lineHeight + 2;
		int height = rows.size() * lineHeight + 6;
		int y = graphics.guiHeight() / 2 - height / 2;
		//toasts (a new player's tutorial hints) are drawn after the HUD and covered the panel's right
		//half; while toasts occupy the top right and the panel reaches into it, the panel moves down below them
		int toastsBottom = toastsBottom();
		if (toastsBottom > 0 && x + width > graphics.guiWidth() - 160 && y < toastsBottom + 2 && toastsBottom + 2 + height <= graphics.guiHeight()) {
			y = toastsBottom + 2;
		}
		return new Layout(x, y, width, height, rows, rowOf);
	}
}
