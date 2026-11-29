package net.shadowmage.ancientwarfare.core.network;

import java.util.Collections;
import java.util.Set;

/*
 * Client side: the server's rules (PacketServerRules). Until they arrive (or on the server itself) the local config
 * is used, which in single player is the same server's config.
 */
public final class ServerRules {
	private static Boolean repackCreativeOnly;
	private static Set<String> excludedSpawnerEntities;

	private ServerRules() {}

	static void received(boolean repack, Set<String> excluded) {
		repackCreativeOnly = repack;
		excludedSpawnerEntities = Collections.unmodifiableSet(excluded);
	}

	/* on logout: back to "not received" */
	public static void clear() {
		repackCreativeOnly = null;
		excludedSpawnerEntities = null;
	}

	public static boolean repackCreativeOnly() {
		return repackCreativeOnly != null ? repackCreativeOnly : net.shadowmage.ancientwarfare.npc.config.AWNPCStatics.repackCreativeOnly;
	}

	public static Set<String> excludedSpawnerEntities() {
		return excludedSpawnerEntities != null ? excludedSpawnerEntities : net.shadowmage.ancientwarfare.structure.config.AWStructureStatics.excludedSpawnerEntities;
	}
}
