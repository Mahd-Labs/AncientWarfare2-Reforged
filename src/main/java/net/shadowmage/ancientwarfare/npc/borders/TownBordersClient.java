package net.shadowmage.ancientwarfare.npc.borders;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import net.neoforged.neoforge.common.NeoForge;
import net.shadowmage.ancientwarfare.core.network.NetworkHandler;
import net.shadowmage.ancientwarfare.npc.config.AWNPCStatics;

import java.util.List;

/*
 * Town borders, client side: the switch (tile on the town hall screen, and an unbound key), asking the server every
 * 2 s while it is on, and drawing the boxes it answered with as line outlines (like the worksite boxes), within
 * 200 blocks. Off: nothing is asked and nothing is drawn.
 */
public final class TownBordersClient {
	private TownBordersClient() {}

	public static final KeyMapping KEY = new KeyMapping("keybind.ancientwarfare.town_borders", KeyConflictContext.IN_GAME, InputConstants.UNKNOWN, "keybind.category.awCore");
	private static final TownBordersView VIEW = new TownBordersView();
	/* edges are drawn up to this share of the far plane's distance (a sphere inside it), and from this far in front */
	private static final double FAR_SHARE = 0.9;
	private static final double NEAR = 0.1;

	public static void init(IEventBus modBus) {
		TownBorders.clientAnswer = TownBordersClient::onAnswer;
		modBus.addListener((RegisterKeyMappingsEvent event) -> event.register(KEY));
		NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post event) -> tick());
		NeoForge.EVENT_BUS.addListener(TownBordersClient::render);
	}

	public static boolean isOn() {
		return AWNPCStatics.renderTownBounds;
	}

	public static void toggle() {
		AWNPCStatics.setRenderTownBounds(!AWNPCStatics.renderTownBounds);
		VIEW.switched(AWNPCStatics.renderTownBounds);
	}

	private static void tick() {
		while (KEY.consumeClick()) {
			toggle();
		}
		Minecraft mc = Minecraft.getInstance();
		if (VIEW.tick(isOn(), mc.player == null ? null : mc.level)) {
			NetworkHandler.sendToServer(new PacketTownBordersRequest());
		}
	}

	private static void onAnswer(PacketTownBorders answer) {
		VIEW.answer(answer.borders(), isOn(), Minecraft.getInstance().level);
	}

	private static void render(RenderLevelStageEvent evt) {
		List<TownBorders.Border> borders = VIEW.borders();
		if (evt.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS || !isOn() || borders.isEmpty()) {
			return;
		}
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) {
			return;
		}
		//a box is 200 blocks across: with the world's fog the line shader fades every edge beyond the render distance
		//(at 4 chunks nothing of a 100-range box is left), so the outlines are drawn without fog
		float fogStart = RenderSystem.getShaderFogStart();
		float fogEnd = RenderSystem.getShaderFogEnd();
		RenderSystem.setShaderFogStart(Float.MAX_VALUE);
		RenderSystem.setShaderFogEnd(Float.MAX_VALUE);
		try {
			PoseStack pose = evt.getPoseStack();
			MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
			Vec3 camera = evt.getCamera().getPosition();
			//each edge is cut to the part in front of the camera and inside the far plane (BorderEdges): at a low render
			//distance an edge then ends at the view distance instead of dropping out whole. Vertices are camera-relative.
			Vec3 look = new Vec3(evt.getCamera().getLookVector());
			double far = mc.gameRenderer.getDepthFar() * FAR_SHARE;
			PoseStack.Pose last = pose.last();
			VertexConsumer lines = buffers.getBuffer(RenderType.lines());
			for (TownBorders.Border b : borders) {
				if (TownBorders.horizontalDistance(mc.player, b.min(), b.max()) > TownBorders.DRAW_RANGE) {
					continue;
				}
				int rgb = b.kind().rgb();
				float r = ((rgb >> 16) & 0xFF) / 255f;
				float g = ((rgb >> 8) & 0xFF) / 255f;
				float bl = (rgb & 0xFF) / 255f;
				for (BorderEdges.Segment seg : BorderEdges.visible(box(b), camera, look, NEAR, far)) {
					Vec3 from = seg.from().subtract(camera);
					Vec3 to = seg.to().subtract(camera);
					Vec3 dir = to.subtract(from);
					if (dir.lengthSqr() < 1e-8) {
						continue;
					}
					dir = dir.normalize();
					lines.addVertex(last, (float) from.x, (float) from.y, (float) from.z).setColor(r, g, bl, 1f).setNormal(last, (float) dir.x, (float) dir.y, (float) dir.z);
					lines.addVertex(last, (float) to.x, (float) to.y, (float) to.z).setColor(r, g, bl, 1f).setNormal(last, (float) dir.x, (float) dir.y, (float) dir.z);
				}
			}
			buffers.endBatch(RenderType.lines());
		} finally {
			//restored whatever happens above, or every later draw this frame would run without fog
			RenderSystem.setShaderFogStart(fogStart);
			RenderSystem.setShaderFogEnd(fogEnd);
		}
	}

	/* the border's blocks, inclusive corners: for a town hall x and z +- range, y +- range / 2 (as its broadcast) */
	static AABB box(TownBorders.Border b) {
		return new AABB(b.min().getX(), b.min().getY(), b.min().getZ(), b.max().getX() + 1, b.max().getY() + 1, b.max().getZ() + 1);
	}
}
