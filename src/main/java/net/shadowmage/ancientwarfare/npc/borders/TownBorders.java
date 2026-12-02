package net.shadowmage.ancientwarfare.npc.borders;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.shadowmage.ancientwarfare.npc.tile.TileTownHall;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/*
 * Town borders, server side: the loaded town halls, and the list a player gets when its client asks (borders switched
 * on). Only halls the player may command (owner, team or friend: the same check that opens the hall's screen) whose
 * range box comes within 200 blocks of the player are sent. Nothing about any other hall leaves the server, except
 * capital halls: every player sees a capital's town box, gold when nobody or the player's side holds it, red otherwise.
 */
public final class TownBorders {
	private TownBorders() {}

	/* how far from the player a border is drawn (horizontal distance to the nearest edge of the box) */
	public static final int DRAW_RANGE = 200;
	/* at most this many boxes per answer, nearest first */
	public static final int MAX_BOXES = 64;

	private static final Set<TileTownHall> HALLS = ConcurrentHashMap.newKeySet();

	/* common code may not name client classes: the client installs what to do with an answer */
	public static Consumer<PacketTownBorders> clientAnswer = packet -> {};

	/* requests closer together than this (per player) are ignored; the client asks every 40 ticks */
	public static final int MIN_REQUEST_TICKS = 20;
	private static final Map<UUID, Integer> LAST_REQUEST = new ConcurrentHashMap<>();

	/* true when this player may be answered now (and notes the time); false for a request too soon after the last */
	public static boolean takeRequest(ServerPlayer player) {
		int now = player.getServer() != null ? player.getServer().getTickCount() : 0;
		Integer last = LAST_REQUEST.get(player.getUUID());
		if (last != null && now - last < MIN_REQUEST_TICKS && now >= last) {
			return false;
		}
		LAST_REQUEST.put(player.getUUID(), now);
		return true;
	}

	/* the server stopped: forget its halls (and with them its levels) and the request times */
	public static void clear() {
		HALLS.clear();
		LAST_REQUEST.clear();
	}

	/* test support: the next request of this player is answered at once */
	public static void forgetRequestForTests(UUID player) {
		LAST_REQUEST.remove(player);
	}

	public static void track(TileTownHall hall) {
		HALLS.add(hall);
	}

	public static void untrack(TileTownHall hall) {
		HALLS.remove(hall);
	}

	/* the position is inside the area of a loaded town hall of this level, any owner (capital halls: their town box) */
	public static boolean inLoadedHallArea(net.minecraft.world.level.Level level, BlockPos pos) {
		for (TileTownHall hall : HALLS) {
			if (hall.getLevel() == level && !hall.isRemoved() && hall.inArea(pos)) {
				return true;
			}
		}
		return false;
	}

	/* one box, inclusive block corners, and how it is drawn */
	public record Border(BlockPos min, BlockPos max, BorderKind kind) {
		/* a town hall's range box: x and z +- range, y +- range / 2 */
		public static Border ofRange(BlockPos pos, int range, BorderKind kind) {
			return new Border(pos.offset(-range, -(range / 2), -range).immutable(), pos.offset(range, range / 2, range).immutable(), kind);
		}
	}

	/* the box a viewer gets for this hall, or null: normal halls only for their owner's side, capitals for everyone */
	@javax.annotation.Nullable
	public static Border borderFor(TileTownHall hall, ServerPlayer player) {
		if (hall instanceof net.shadowmage.ancientwarfare.npc.tile.TileCapitalHall capital) {
			BorderKind kind = !capital.isClaimed() || capital.isOwner(player) ? BorderKind.CAPITAL : BorderKind.CAPITAL_OTHER;
			return new Border(capital.getBorderMin(), capital.getBorderMax(), kind); //the town's x and z, its ground band stretched to the hall
		}
		return hall.isOwner(player) ? Border.ofRange(hall.getBlockPos().immutable(), hall.getRange(), BorderKind.HALL) : null;
	}

	public static List<Border> bordersFor(ServerPlayer player) {
		List<Border> ret = new ArrayList<>();
		for (TileTownHall hall : HALLS) {
			if (hall.isRemoved() || hall.getLevel() != player.level()) {
				continue;
			}
			//never loads a chunk: a hall whose chunk is gone is skipped
			if (!player.level().isLoaded(hall.getBlockPos()) || player.level().getBlockEntity(hall.getBlockPos()) != hall) {
				continue;
			}
			Border b = borderFor(hall, player);
			if (b != null && horizontalDistance(player, b.min(), b.max()) <= DRAW_RANGE) {
				ret.add(b);
			}
		}
		if (ret.size() > MAX_BOXES) {
			ret.sort(Comparator.comparingDouble(b -> horizontalDistance(player, b.min(), b.max())));
			return new ArrayList<>(ret.subList(0, MAX_BOXES));
		}
		return ret;
	}

	/* from the player to the nearest point of the box (inclusive block corners) in x and z; 0 inside it */
	public static double horizontalDistance(net.minecraft.world.entity.Entity player, BlockPos min, BlockPos max) {
		double dx = Math.max(0, Math.max(min.getX() - player.getX(), player.getX() - (max.getX() + 1)));
		double dz = Math.max(0, Math.max(min.getZ() - player.getZ(), player.getZ() - (max.getZ() + 1)));
		return Math.sqrt(dx * dx + dz * dz);
	}

	/* test support */
	public static List<TileTownHall> trackedForTests() {
		return Collections.unmodifiableList(new ArrayList<>(HALLS));
	}
}
