package net.shadowmage.ancientwarfare.npc.glance;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.shadowmage.ancientwarfare.automation.tile.worksite.TileWorksiteBase;
import net.shadowmage.ancientwarfare.npc.entity.NpcPlayerOwned;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;

/*
 * UI prototype: the server side of a look-at request (the server decides what the viewer may see).
 * - refused when the target is farther than MAX_RANGE blocks from the viewer or not loaded;
 * - a viewer's request less than MIN_INTERVAL ticks after the previous one gets no answer (a modified client cannot
 *   spam);
 * - full lines to the owner or team, line 1 to anyone else (GlanceLines), and to anyone else only with a clear line of
 *   sight from the eyes.
 */
public final class GlanceServer {
	public static final double MAX_RANGE = 10D;
	public static final int MIN_INTERVAL = 5;
	private static final Map<UUID, Long> LAST_REQUEST = new ConcurrentHashMap<>();

	private GlanceServer() {}

	public static Optional<PacketGlance> answer(ServerPlayer viewer, boolean entity, int entityId, BlockPos pos, boolean sneaking) {
		long now = viewer.serverLevel().getGameTime();
		Long last = LAST_REQUEST.get(viewer.getUUID());
		if (last != null && now - last < MIN_INTERVAL && now >= last) {
			return Optional.empty();
		}
		LAST_REQUEST.put(viewer.getUUID(), now);
		Object target = null;
		if (entity) {
			Entity e = viewer.serverLevel().getEntity(entityId);
			if (e instanceof NpcPlayerOwned npc && npc.distanceToSqr(viewer) <= MAX_RANGE * MAX_RANGE) {
				target = npc;
			}
		} else if (pos != null && viewer.serverLevel().isLoaded(pos) && viewer.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) <= MAX_RANGE * MAX_RANGE) {
			BlockEntity be = viewer.serverLevel().getBlockEntity(pos);
			if (be instanceof TileWorksiteBase || be instanceof net.shadowmage.ancientwarfare.automation.armoury.TileArmoury) {
				target = be;
			}
		}
		if (target == null) {
			return Optional.empty();
		}
		//a viewer who may not command the target (not the owner, not a team
		//member) gets an answer only with a clear line of sight from the eyes to it, so nobody learns names through walls
		if (!mayCommand(target, viewer) && !inSight(viewer, target)) {
			return Optional.empty();
		}
		GlanceLines.Result result = GlanceLines.build(target, viewer, sneaking);
		return Optional.of(new PacketGlance(entity, entityId, pos == null ? BlockPos.ZERO : pos, result.lines(), result.barLine(), result.bar()));
	}

	static boolean mayCommand(Object target, ServerPlayer viewer) {
		if (target instanceof NpcPlayerOwned npc) {
			return npc.hasCommandPermissions(viewer.getUUID(), viewer.getName().getString());
		}
		if (target instanceof TileWorksiteBase site) {
			net.shadowmage.ancientwarfare.core.owner.Owner owner = site.getOwner();
			return owner != null && owner != net.shadowmage.ancientwarfare.core.owner.Owner.EMPTY
					&& owner.playerHasCommandPermissions(site.getLevel(), viewer.getUUID(), viewer.getName().getString());
		}
		if (target instanceof net.shadowmage.ancientwarfare.automation.armoury.TileArmoury armoury) {
			return armoury.mayCommand(viewer);
		}
		return false;
	}

	/* the eyes see the NPC (vanilla's own test), or the first block hit on the way to the worksite is the worksite */
	public static boolean inSight(ServerPlayer viewer, Object target) {
		if (target instanceof Entity e) {
			return viewer.hasLineOfSight(e);
		}
		if (target instanceof BlockEntity be) {
			net.minecraft.world.phys.Vec3 eyes = viewer.getEyePosition();
			net.minecraft.world.phys.BlockHitResult hit = viewer.level().clip(new net.minecraft.world.level.ClipContext(eyes, net.minecraft.world.phys.Vec3.atCenterOf(be.getBlockPos()),
					net.minecraft.world.level.ClipContext.Block.COLLIDER, net.minecraft.world.level.ClipContext.Fluid.NONE, viewer));
			return hit.getType() == net.minecraft.world.phys.HitResult.Type.BLOCK && hit.getBlockPos().equals(be.getBlockPos());
		}
		return false;
	}

	/* test support: forget the rate limit of a viewer */
	public static void forget(UUID viewer) {
		LAST_REQUEST.remove(viewer);
	}
}
