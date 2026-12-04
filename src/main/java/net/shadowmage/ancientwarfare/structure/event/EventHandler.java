package net.shadowmage.ancientwarfare.structure.event;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.bus.api.SubscribeEvent;
import net.shadowmage.ancientwarfare.core.gamedata.AWGameData;
import net.shadowmage.ancientwarfare.core.network.NetworkHandler;
import net.shadowmage.ancientwarfare.structure.gamedata.StructureMap;
import net.shadowmage.ancientwarfare.structure.network.PacketStructureEntry;

public class EventHandler {
	private EventHandler() {}

	public static final EventHandler INSTANCE = new EventHandler();

	@SubscribeEvent
	public void onChunkWatch(net.neoforged.neoforge.event.level.ChunkWatchEvent.Sent evt) {
		net.minecraft.world.level.ChunkPos chunk = evt.getPos();
		ServerPlayer player = evt.getPlayer();

		StructureMap.get(player.level()).getStructureAt(player.level(), chunk.x, chunk.z)
				.ifPresent(structureEntry -> NetworkHandler.sendToPlayer(player,
						new PacketStructureEntry(StructureMap.dim(player.level()), chunk.x, chunk.z, structureEntry)
				));
		//the client is told which containers of the chunk a structure generated (they are locked by its protection)
		net.shadowmage.ancientwarfare.structure.network.PacketLockedContainers locked = net.shadowmage.ancientwarfare.structure.network.PacketLockedContainers.of(evt.getChunk());
		if (locked.getPositions().length > 0) {
			NetworkHandler.sendToPlayer(player, locked);
		}
	}

	/*
	 * Chunks whose generated containers changed while players may already watch them (a structure placed there): sent
	 * again to its watchers one tick later, after the new blocks reached them, with the chunk's whole list.
	 */
	private static final java.util.Map<net.minecraft.server.level.ServerLevel, java.util.Map<Long, Integer>> CHANGED = new java.util.WeakHashMap<>();

	public static synchronized void lockedContainersChanged(net.minecraft.server.level.ServerLevel level, net.minecraft.core.BlockPos pos) {
		CHANGED.computeIfAbsent(level, l -> new java.util.HashMap<>()).putIfAbsent(net.minecraft.world.level.ChunkPos.asLong(pos), level.getServer().getTickCount());
	}

	/* GameTests: the chunks waiting to be sent for a level */
	public static synchronized java.util.Set<Long> pendingLockedChunks(net.minecraft.server.level.ServerLevel level) {
		return java.util.Set.copyOf(CHANGED.getOrDefault(level, java.util.Map.of()).keySet());
	}

	@SubscribeEvent
	public void onServerTick(net.neoforged.neoforge.event.tick.ServerTickEvent.Post evt) {
		sendChangedLockedContainers(evt.getServer().getTickCount());
	}

	/* sends the chunks queued before this tick to their watchers; returns the packets made (tests) */
	public static synchronized java.util.List<net.shadowmage.ancientwarfare.structure.network.PacketLockedContainers> sendChangedLockedContainers(int now) {
		java.util.List<net.shadowmage.ancientwarfare.structure.network.PacketLockedContainers> made = new java.util.ArrayList<>();
		for (java.util.Map.Entry<net.minecraft.server.level.ServerLevel, java.util.Map<Long, Integer>> byLevel : CHANGED.entrySet()) {
			net.minecraft.server.level.ServerLevel level = byLevel.getKey();
			java.util.Iterator<java.util.Map.Entry<Long, Integer>> it = byLevel.getValue().entrySet().iterator();
			while (it.hasNext()) {
				java.util.Map.Entry<Long, Integer> e = it.next();
				if (e.getValue() >= now) {
					continue;
				}
				it.remove();
				net.minecraft.world.level.ChunkPos cp = new net.minecraft.world.level.ChunkPos(e.getKey());
				LevelChunk chunk = level.getChunkSource().getChunkNow(cp.x, cp.z);
				if (chunk == null) {
					continue; //not loaded: a player who watches it later gets it on the chunk watch
				}
				net.shadowmage.ancientwarfare.structure.network.PacketLockedContainers pkt = net.shadowmage.ancientwarfare.structure.network.PacketLockedContainers.of(chunk);
				made.add(pkt);
				for (ServerPlayer player : level.getChunkSource().chunkMap.getPlayers(cp, false)) {
					NetworkHandler.sendToPlayer(player, pkt);
				}
			}
		}
		return made;
	}
}
