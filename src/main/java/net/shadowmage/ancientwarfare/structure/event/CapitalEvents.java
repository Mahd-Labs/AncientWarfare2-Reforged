package net.shadowmage.ancientwarfare.structure.event;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.shadowmage.ancientwarfare.structure.config.AWStructureStatics;
import net.shadowmage.ancientwarfare.structure.gamedata.StructureEntry;
import net.shadowmage.ancientwarfare.structure.gamedata.StructureMap;
import net.shadowmage.ancientwarfare.structure.town.CapitalHallPlacer;
import net.shadowmage.ancientwarfare.structure.town.CapitalTable;

import java.util.ArrayList;

/*
 * Capital towns generated before capital halls existed get their hall when a player is inside the town: at the town
 * centre. A hall whose block went missing is set again at its position. Checked every 100 ticks per player.
 */
public final class CapitalEvents {
	private CapitalEvents() {}

	public static final int CHECK_TICKS = 100;

	public static void onPlayerTick(PlayerTickEvent.Post evt) {
		if (!(evt.getEntity() instanceof ServerPlayer player) || player.tickCount % CHECK_TICKS != 0 || !AWStructureStatics.capitalHallsEnabled) {
			return;
		}
		checkAround(player.level(), player.getBlockX(), player.getBlockZ());
	}

	/* the capital towns whose area holds this column get a hall if they lack one; the number of halls placed */
	public static int checkAround(Level level, int x, int z) {
		java.util.Collection<StructureEntry> near = StructureMap.get(level).getEntriesNear(level, x, z, 1, true, new ArrayList<>());
		int placed = 0;
		for (StructureEntry e : near) {
			if (CapitalTable.row(e.getName()).isEmpty()) {
				continue;
			}
			if (x < e.getBB().min.getX() || x > e.getBB().max.getX() || z < e.getBB().min.getZ() || z > e.getBB().max.getZ()) {
				continue;
			}
			if (CapitalHallPlacer.ensureHall(level, e)) {
				placed++;
			}
		}
		return placed;
	}
}
