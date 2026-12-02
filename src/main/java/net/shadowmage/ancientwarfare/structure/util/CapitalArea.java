package net.shadowmage.ancientwarfare.structure.util;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.shadowmage.ancientwarfare.structure.gamedata.StructureEntry;
import net.shadowmage.ancientwarfare.structure.gamedata.StructureMap;
import net.shadowmage.ancientwarfare.structure.template.build.StructureBB;
import net.shadowmage.ancientwarfare.structure.town.CapitalTable;

import java.util.ArrayList;
import java.util.Optional;

/*
 * The area of a faction capital: the town's footprint (x and z of its structure entry's box) over the full height of
 * the world. A town's entry box is only a band around the ground (3 below it to 37 above it), while its buildings reach
 * deeper and higher: cellars, catacombs and mines go down to 35 blocks below the ground, the tallest tower stands 108
 * blocks above it, and the capital hall may stand in any of them. Every check of "is this position in this capital"
 * uses this area: finding the town of a hall, the claim and its clear check, the hall's own area, the town hall and
 * flag rules, the borders box and the sound blocks. Ordinary structures keep their boxes; the claim key keeps the
 * entry's box.
 */
public final class CapitalArea {
	private CapitalArea() {}

	/* the capital area of this town entry (inclusive block corners): its footprint from the world's floor to its top */
	public static StructureBB box(Level level, StructureEntry e) {
		BlockPos min = e.getBB().min;
		BlockPos max = e.getBB().max;
		int lo = Math.min(level.getMinBuildHeight(), min.getY());
		int hi = Math.max(level.getMaxBuildHeight() - 1, max.getY());
		return new StructureBB(new BlockPos(min.getX(), lo, min.getZ()), new BlockPos(max.getX(), hi, max.getZ()));
	}

	/* pos lies in the town's footprint (any height) */
	public static boolean inFootprint(StructureEntry e, BlockPos pos) {
		BlockPos min = e.getBB().min;
		BlockPos max = e.getBB().max;
		return pos.getX() >= min.getX() && pos.getX() <= max.getX() && pos.getZ() >= min.getZ() && pos.getZ() <= max.getZ();
	}

	/*
	 * The capital town at pos: the town whose hall stands at pos, else a capital whose footprint holds pos (any
	 * height). Towns that are not capitals are never returned.
	 */
	public static Optional<StructureEntry> entryAt(Level level, BlockPos pos) {
		java.util.Collection<StructureEntry> near = StructureMap.get(level).getEntriesNear(level, pos.getX(), pos.getZ(), 1, true, new ArrayList<>());
		for (StructureEntry e : near) {
			if (pos.equals(e.getCapitalHallPos()) && CapitalTable.row(e.getName()).isPresent()) {
				return Optional.of(e);
			}
		}
		for (StructureEntry e : near) {
			if (CapitalTable.row(e.getName()).isPresent() && inFootprint(e, pos)) {
				return Optional.of(e);
			}
		}
		return Optional.empty();
	}
}
