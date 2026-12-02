package net.shadowmage.ancientwarfare.npc.gamedata;

import javax.annotation.Nullable;
import java.util.UUID;

/*
 * The town hall's Find: the one NPC this client outlines, and until which game tick (the client level's game time, which
 * the server syncs, so a paused singleplayer game keeps the rest). Only the asker's client sets it, so only the asker sees
 * the outline; NpcBase.isCurrentlyGlowing asks it on the client side only. A common class with no client imports, since
 * NpcBase loads on the server too. One NPC at a time: a second Find replaces the first, a Find on the same NPC restarts it.
 */
public final class FindGlow {
	/* how long a Find outlines its NPC: 90 s */
	public static final int FIND_TICKS = 1800;

	@Nullable
	private static volatile UUID id;
	private static volatile long untilTick;

	private FindGlow() {}

	public static void set(UUID npc, long until) {
		untilTick = until;
		id = npc;
	}

	public static boolean glows(UUID npc, long gameTime) {
		UUID current = id;
		return current != null && current.equals(npc) && gameTime < untilTick;
	}

	/* logout */
	public static void clear() {
		id = null;
		untilTick = 0;
	}
}
