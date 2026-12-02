package net.shadowmage.ancientwarfare.npc.event;

import net.minecraft.world.entity.Entity;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.shadowmage.ancientwarfare.npc.config.AWNPCStatics;
import net.shadowmage.ancientwarfare.npc.entity.NpcPlayerOwned;
import net.shadowmage.ancientwarfare.npc.gamedata.PopulationCap;
import net.shadowmage.ancientwarfare.npc.gamedata.PopulationData;

/*
 * Keeps the owned-NPC count of the population cap: an owned NPC joining a level (placed, loaded with its chunk,
 * arriving from another dimension, resurrected) is added or refreshed; one killed or discarded is removed; unloading
 * and dimension changes leave it counted and keep where it was last (for the town hall's NPCs tab). Server only.
 */
public final class PopulationEvents {
	public static final PopulationEvents INSTANCE = new PopulationEvents();
	private long nextCheckMillis = 0;

	private PopulationEvents() {}

	@SubscribeEvent(priority = EventPriority.LOWEST)
	public void onJoin(EntityJoinLevelEvent event) {
		if (!event.getLevel().isClientSide && event.getEntity() instanceof NpcPlayerOwned npc) {
			PopulationData.get(event.getLevel()).seen(npc.getUUID(), PopulationData.countKey(event.getLevel(), npc.getOwner()), PopulationCap.now(event.getLevel()));
		}
	}

	@SubscribeEvent
	public void onLeave(EntityLeaveLevelEvent event) {
		if (event.getLevel().isClientSide || !(event.getEntity() instanceof NpcPlayerOwned npc)) {
			return;
		}
		Entity.RemovalReason reason = npc.getRemovalReason();
		PopulationData data = PopulationData.get(event.getLevel());
		if (reason == Entity.RemovalReason.KILLED || reason == Entity.RemovalReason.DISCARDED) {
			data.remove(npc.getUUID());
		} else {
			//unloaded with its chunk (reason null), changed dimension, or the server stopping (MinecraftServer.stopServer drops the
			//chunk tickets before it saves, so loaded NPCs leave as on an unload): keep where it was for the town hall's NPCs tab
			data.left(npc.getUUID(), event.getLevel().dimension().location().toString(), npc.blockPosition(), npc.getTownHallPosition().orElse(null),
					npc.getOwner().getName(), npc.getNpcType(), npc.getNpcSubType(),
					npc.hasCustomName() && npc.getCustomName() != null ? npc.getCustomName().getString() : "", PopulationCap.now(event.getLevel()));
		}
	}

	@SubscribeEvent
	public void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
		if (!event.getEntity().level().isClientSide) {
			PopulationData.get(event.getEntity().level()).moveNameKey(event.getEntity().getGameProfile().getName(), event.getEntity().getUUID());
			if (event.getEntity() instanceof net.minecraft.server.level.ServerPlayer player) {
				PopulationCap.announceAway(player);
			}
		}
	}

	@SubscribeEvent
	public void onServerTick(ServerTickEvent.Post event) {
		long nowMillis = System.currentTimeMillis();
		if (nextCheckMillis == 0) {
			nextCheckMillis = nowMillis + AWNPCStatics.populationCheckMinutes * 60_000L;
			return;
		}
		if (nowMillis >= nextCheckMillis) {
			nextCheckMillis = nowMillis + AWNPCStatics.populationCheckMinutes * 60_000L;
			PopulationCap.selfCheck(event.getServer());
		}
	}
}
