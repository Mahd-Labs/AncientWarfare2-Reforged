package net.shadowmage.ancientwarfare.structure.util;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import net.shadowmage.ancientwarfare.core.util.WorldTools;
import net.shadowmage.ancientwarfare.npc.gamedata.PopulationCap;
import net.shadowmage.ancientwarfare.npc.gamedata.ScoutReport;
import net.shadowmage.ancientwarfare.npc.config.AWNPCStatics;
import net.shadowmage.ancientwarfare.npc.tile.TileCapitalHall;
import net.shadowmage.ancientwarfare.npc.xmod.IStructureHooks.ClaimResult;
import net.shadowmage.ancientwarfare.structure.gamedata.StructureEntry;
import net.shadowmage.ancientwarfare.structure.init.AWStructureSounds;
import net.shadowmage.ancientwarfare.structure.tile.TileSoundBlock;
import net.shadowmage.ancientwarfare.structure.town.CapitalTable;

import java.util.Optional;

/*
 * The Claim button of a capital hall. A survival player claims a capital only when the whole town is loaded and clear
 * (no hostile faction NPC, no hostile spawner, in the capital area of CapitalArea: catacombs and towers count); a creative player claims at once. The claim makes the hall the claimer's
 * town hall, marks the town conquered and claimed on its structure entry, and counts the town's conquest plus the
 * capital bonus for the claimer and the team.
 */
public final class CapitalClaim {
	private CapitalClaim() {}

	/* presses on the same hall closer than this many ticks are turned away */
	public static final int WAIT_TICKS = 40;
	/* the container's reach: a press from farther away is ignored */
	private static final double REACH_SQ = 8 * 8;

	/* the game time of each player's last press that was looked at (any hall): one player's presses also wait 40 ticks */
	private static final java.util.Map<java.util.UUID, Long> LAST_PRESS = new java.util.HashMap<>();

	/* forget a player's last press (one number per player who ever pressed; kept for the server's run, not saved) */
	public static void forgetPress(java.util.UUID player) {
		LAST_PRESS.remove(player);
	}

	/* the server stopped: every player's last press is forgotten */
	public static void clearPresses() {
		LAST_PRESS.clear();
	}

	/* how many players' last presses are kept */
	public static int pressesKept() {
		return LAST_PRESS.size();
	}

	/* the capital town at pos: the town whose hall stands there, else the capital whose area holds pos (CapitalArea) */
	public static Optional<StructureEntry> capitalEntryAt(Level level, BlockPos pos) {
		return CapitalArea.entryAt(level, pos);
	}

	public static ClaimResult tryClaim(ServerPlayer player, BlockPos hallPos) {
		Level level = player.level();
		Optional<TileCapitalHall> tile = WorldTools.getTile(level, hallPos, TileCapitalHall.class);
		if (tile.isEmpty() || tile.get().isClaimed() || player.distanceToSqr(hallPos.getX() + 0.5, hallPos.getY() + 0.5, hallPos.getZ() + 0.5) > REACH_SQ) {
			return ClaimResult.IGNORED;
		}
		TileCapitalHall hall = tile.get();
		long now = level.getGameTime();
		Long playerLast = LAST_PRESS.get(player.getUUID());
		if (now - hall.lastClaimTry < WAIT_TICKS || (playerLast != null && now - playerLast < WAIT_TICKS && now >= playerLast)) {
			return ClaimResult.refused(Component.translatable("guistrings.capital.wait"), null);
		}
		hall.lastClaimTry = now;
		LAST_PRESS.put(player.getUUID(), now);
		Optional<StructureEntry> found = capitalEntryAt(level, hallPos);
		if (found.isEmpty()) {
			return ClaimResult.IGNORED; //a hall outside any capital town (placed by hand): nothing to claim
		}
		StructureEntry entry = found.get();
		if (!hallPos.equals(entry.getCapitalHallPos())) {
			return ClaimResult.IGNORED; //not the town's own hall (a second hall set by hand): only the town's hall claims
		}
		if (entry.getCapitalOwner() != null) {
			Component line = Component.translatable("guistrings.capital.taken", entry.getCapitalOwnerName());
			player.displayClientMessage(line, true);
			return ClaimResult.refused(line, null);
		}
		CapitalTable.Row row = CapitalTable.row(entry.getName()).orElseThrow();
		boolean creative = player.isCreative();
		if (!creative) {
			if (!allLoaded(level, entry)) {
				Component line = Component.translatable("guistrings.capital.no_load");
				player.displayClientMessage(line, true);
				return ClaimResult.refused(line, null);
			}
			ClaimResult refused = ConquerHelper.checkBigBoxConquered(player, CapitalArea.box(level, entry), row::leaderFaction);
			if (refused != null) {
				return refused;
			}
		}
		//a creative claim of a town that is not clear counts for the claimer alone, not for the team
		boolean withTeam = !creative || (allLoaded(level, entry) && ConquerHelper.findBigBoxBlocker(level, CapitalArea.box(level, entry)) == null);
		claim(player, hall, entry, row, creative, withTeam);
		return new ClaimResult(true, null, null);
	}

	private static boolean allLoaded(Level level, StructureEntry entry) {
		BlockPos min = entry.getBB().min;
		BlockPos max = entry.getBB().max;
		for (int cx = min.getX() >> 4; cx <= max.getX() >> 4; cx++) {
			for (int cz = min.getZ() >> 4; cz <= max.getZ() >> 4; cz++) {
				if (!level.hasChunk(cx, cz)) {
					return false;
				}
			}
		}
		return true;
	}

	private static void claim(ServerPlayer player, TileCapitalHall hall, StructureEntry entry, CapitalTable.Row row, boolean creative, boolean withTeam) {
		Level level = player.level();
		hall.setOwner(player);
		hall.setChanged();
		level.invalidateCapabilities(hall.getBlockPos()); //the item handler exists from now on (hoppers, cached lookups)
		entry.setCapitalOwner(player.getUUID(), player.getGameProfile().getName());
		entry.setConquered();
		//clients read the hall holder from the entry for the chest lock and the dig slow-down
		net.shadowmage.ancientwarfare.core.network.NetworkHandler.sendToAllPlayers(new net.shadowmage.ancientwarfare.structure.network.PacketStructureEntry(
				net.shadowmage.ancientwarfare.structure.gamedata.StructureMap.dim(level), entry.getChunkX(), entry.getChunkZ(), entry));
		ScoutReport.claimed(level);
		turnOffSoundBlocks(level, entry);
		level.playSound(null, hall.getBlockPos(), AWStructureSounds.PROTECTION_FLAG_CLAIM.get(), SoundSource.BLOCKS, 1, 1);
		Component town = Component.translatable("guistrings.capital.town." + entry.getName());
		Component line = Component.translatable("guistrings.capital.chat.claimed", town);
		if (creative) {
			line = line.copy().append(Component.translatable("guistrings.capital.chat.creative"));
		}
		player.sendSystemMessage(line);
		if (!PopulationCap.conquestAvailable()) {
			return;
		}
		BlockPos min = entry.getBB().min;
		String townKey = PopulationCap.claimKey(level, min.getX(), min.getY(), min.getZ(), entry.getName());
		PopulationCap.recordClaim(player, townKey, entry.getValue(), entry.getName(), row.faction(), CapitalArea.box(level, entry).getAABB(), withTeam);
		if (AWNPCStatics.capitalBonus > 0) {
			PopulationCap.recordClaimWorth(player, PopulationCap.CAPITAL_PREFIX + townKey, AWNPCStatics.capitalBonus, entry.getName(), row.faction(), withTeam);
		}
		player.sendSystemMessage(Component.translatable("guistrings.capital.chat.title", Component.translatable("guistrings.capital.title." + row.titleKey())));
	}

	/* the town's sound blocks go quiet, found through the loaded chunks' block entities */
	private static void turnOffSoundBlocks(Level level, StructureEntry entry) {
		net.shadowmage.ancientwarfare.structure.template.build.StructureBB area = CapitalArea.box(level, entry);
		BlockPos min = area.min;
		BlockPos max = area.max;
		for (int cx = min.getX() >> 4; cx <= max.getX() >> 4; cx++) {
			for (int cz = min.getZ() >> 4; cz <= max.getZ() >> 4; cz++) {
				LevelChunk chunk = level.getChunkSource().getChunkNow(cx, cz);
				if (chunk == null) {
					continue;
				}
				for (BlockEntity te : chunk.getBlockEntities().values()) {
					if (te instanceof TileSoundBlock sound && area.contains(te.getBlockPos())) {
						sound.turnOffByProtectionFlag();
					}
				}
			}
		}
	}
}
