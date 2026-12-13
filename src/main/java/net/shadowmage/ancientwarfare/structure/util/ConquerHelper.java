package net.shadowmage.ancientwarfare.structure.util;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;
import net.shadowmage.ancientwarfare.core.network.NetworkHandler;
import net.shadowmage.ancientwarfare.core.util.TextUtils;
import net.shadowmage.ancientwarfare.core.util.WorldTools;
import net.shadowmage.ancientwarfare.npc.AncientWarfareNPC;
import net.shadowmage.ancientwarfare.npc.entity.faction.NpcFaction;
import net.shadowmage.ancientwarfare.structure.init.AWStructureBlocks;
import net.shadowmage.ancientwarfare.structure.network.PacketHighlightBlock;
import net.shadowmage.ancientwarfare.structure.template.build.StructureBB;
import net.shadowmage.ancientwarfare.structure.tile.SpawnerSettings;
import net.shadowmage.ancientwarfare.structure.tile.TileAdvancedSpawner;

import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

public class ConquerHelper {
	private static final Cache<StructureBB, Boolean> STRUCTURE_BB_CONQUERED = CacheBuilder.newBuilder().expireAfterWrite(10, TimeUnit.SECONDS).build();

	private ConquerHelper() {}

	private static boolean checkBBConquered(Level world, StructureBB bb) {
		return checkBBConquered(world, bb, npc -> {}, pos -> {}, pos -> {});
	}

	public static boolean checkBBConquered(Player player, StructureBB bb) {
		return checkBBConquered(player.level(), bb, npc -> markNpcAndMessagePlayer(player, npc), pos -> markSpawnerAndMessagePlayer(player, pos),
				pos -> player.displayClientMessage(Component.translatableWithFallback("gui.ancientwarfarestructure.structure_not_loaded", "Can't conquer yet: part of this structure is not loaded. Stand nearer its middle and try again."), true));
	}

	private static void markSpawnerAndMessagePlayer(Player player, BlockPos pos) {
		NetworkHandler.sendToPlayer((ServerPlayer) player, new PacketHighlightBlock(new BlockHighlightInfo(pos, player.level().getGameTime() + 200)));
		player.displayClientMessage(Component.translatable("gui.ancientwarfarestructure.structure_spawner_present"), true);
	}

	private static void markNpcAndMessagePlayer(Player player, NpcFaction npc) {
		npc.addEffect(new MobEffectInstance(MobEffects.GLOWING, 200));
		player.displayClientMessage(Component.translatable("gui.ancientwarfarestructure.structure_hostile_alive",
				TextUtils.getSimpleBlockPosString(npc.blockPosition())), true);
	}

	private static boolean checkBBConquered(Level world, StructureBB bb, Consumer<NpcFaction> onHostileNpcFound, Consumer<BlockPos> onHostileSpawnerFound, Consumer<BlockPos> onNotLoaded) {
		AABB boundingBox = bb.getAABB();
		for (NpcFaction factionNpc : world.getEntitiesOfClass(NpcFaction.class, boundingBox)) {
			if (!factionNpc.isPassive()) {
				onHostileNpcFound.accept(factionNpc);
				return false;
			}
		}

		for (BlockPos blockPos : BlockPos.betweenClosed(bb.min, bb.max)) {
			if (!world.isLoaded(blockPos)) {
				//part of the box is in a chunk that is not loaded: refused, and said so instead of nothing
				onNotLoaded.accept(blockPos);
				return false;
			}
			if (world.getBlockState(blockPos).getBlock() == AWStructureBlocks.ADVANCED_SPAWNER.get() &&
					WorldTools.getTile(world, blockPos, TileAdvancedSpawner.class).map(te -> SpawnerSettings.spawnsHostileNpcs(te.getSettings())).orElse(false)) {
				onHostileSpawnerFound.accept(blockPos);
				return false;
			}
		}
		return true;
	}

	/*
	 * What keeps a big box from being clear, without marking or saying anything: a hostile faction NPC (not passive) or
	 * a hostile advanced spawner in the box's loaded chunks; null when clear. The same rule as checkBigBoxConquered.
	 */
	@javax.annotation.Nullable
	public static Object findBigBoxBlocker(Level world, StructureBB bb) {
		for (NpcFaction npc : world.getEntitiesOfClass(NpcFaction.class, bb.getAABB())) {
			if (!npc.isPassive()) {
				return npc;
			}
		}
		for (int cx = bb.min.getX() >> 4; cx <= bb.max.getX() >> 4; cx++) {
			for (int cz = bb.min.getZ() >> 4; cz <= bb.max.getZ() >> 4; cz++) {
				net.minecraft.world.level.chunk.LevelChunk chunk = world.getChunkSource().getChunkNow(cx, cz);
				if (chunk == null) {
					continue;
				}
				for (net.minecraft.world.level.block.entity.BlockEntity te : chunk.getBlockEntities().values()) {
					if (te instanceof TileAdvancedSpawner sp && bb.contains(te.getBlockPos()) && SpawnerSettings.spawnsHostileNpcs(sp.getSettings())) {
						return te.getBlockPos();
					}
				}
			}
		}
		return null;
	}

	/*
	 * A capital's clear check over its whole town box (loaded chunks only; the caller checks they are loaded): any hostile
	 * faction NPC refuses, and the town's leader (an NpcFactionLeader of one of leaderFactions) is the one that glows and
	 * is named, else the nearest; then any hostile advanced spawner, found through the chunks' block entities instead
	 * of a walk over every block. Null when the town is clear, else the refusal (already said on the action bar).
	 */
	@javax.annotation.Nullable
	public static net.shadowmage.ancientwarfare.npc.xmod.IStructureHooks.ClaimResult checkBigBoxConquered(ServerPlayer player, StructureBB bb,
			java.util.function.Predicate<String> leaderFaction) {
		Level world = player.level();
		AABB box = bb.getAABB();
		NpcFaction nearest = null;
		NpcFaction leader = null;
		int count = 0;
		for (NpcFaction npc : world.getEntitiesOfClass(NpcFaction.class, box)) {
			if (npc.isPassive()) {
				continue;
			}
			count++;
			if (nearest == null || npc.distanceToSqr(player) < nearest.distanceToSqr(player)) {
				nearest = npc;
			}
			if (npc instanceof net.shadowmage.ancientwarfare.npc.entity.faction.NpcFactionLeader && leaderFaction.test(npc.getFaction())
					&& (leader == null || npc.distanceToSqr(player) < leader.distanceToSqr(player))) {
				leader = npc;
			}
		}
		Component glow2 = Component.translatable("guistrings.capital.glow2");
		if (leader != null) {
			leader.addEffect(new MobEffectInstance(MobEffects.GLOWING, 200));
			Component who = leader.hasCustomName() ? leader.getCustomName() : Component.translatable("guistrings.capital.leader");
			Component line = Component.translatable("guistrings.capital.boss", who);
			player.displayClientMessage(line, true);
			return net.shadowmage.ancientwarfare.npc.xmod.IStructureHooks.ClaimResult.refused(line, glow2);
		}
		if (nearest != null) {
			nearest.addEffect(new MobEffectInstance(MobEffects.GLOWING, 200));
			Component line = Component.translatable("guistrings.capital.enemies", count);
			player.displayClientMessage(line, true);
			return net.shadowmage.ancientwarfare.npc.xmod.IStructureHooks.ClaimResult.refused(line, glow2);
		}
		BlockPos spawner = null;
		for (int cx = bb.min.getX() >> 4; cx <= bb.max.getX() >> 4; cx++) {
			for (int cz = bb.min.getZ() >> 4; cz <= bb.max.getZ() >> 4; cz++) {
				net.minecraft.world.level.chunk.LevelChunk chunk = world.getChunkSource().getChunkNow(cx, cz);
				if (chunk == null) {
					continue;
				}
				for (net.minecraft.world.level.block.entity.BlockEntity te : chunk.getBlockEntities().values()) {
					if (te instanceof TileAdvancedSpawner sp && bb.contains(te.getBlockPos()) && SpawnerSettings.spawnsHostileNpcs(sp.getSettings())
							&& (spawner == null || te.getBlockPos().distSqr(player.blockPosition()) < spawner.distSqr(player.blockPosition()))) {
						spawner = te.getBlockPos();
					}
				}
			}
		}
		if (spawner != null) {
			if (!(player instanceof net.neoforged.neoforge.common.util.FakePlayer)) {
				NetworkHandler.sendToPlayer(player, new PacketHighlightBlock(new BlockHighlightInfo(spawner, world.getGameTime() + 200)));
			}
			Component line = Component.translatable("guistrings.capital.spawner");
			player.displayClientMessage(line, true);
			return net.shadowmage.ancientwarfare.npc.xmod.IStructureHooks.ClaimResult.refused(line, Component.translatable("guistrings.capital.spawner2"));
		}
		return null;
	}

	public static boolean checkBBNotConquered(Level world, StructureBB bb) {
		try {
			return !STRUCTURE_BB_CONQUERED.get(bb, () -> checkBBConquered(world, bb));
		}
		catch (ExecutionException e) {
			AncientWarfareNPC.LOG.error("Error getting conquered structureBB info ", e);
			return false;
		}
	}
}
