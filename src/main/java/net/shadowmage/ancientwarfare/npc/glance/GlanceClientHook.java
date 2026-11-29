package net.shadowmage.ancientwarfare.npc.glance;

import java.util.function.Consumer;

/* common code may not name client classes: the client installs what to do with an answer */
public final class GlanceClientHook {
	private GlanceClientHook() {}

	public static Consumer<PacketGlance> answer = packet -> {};
}
