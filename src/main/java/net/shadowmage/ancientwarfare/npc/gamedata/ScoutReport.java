package net.shadowmage.ancientwarfare.npc.gamedata;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.shadowmage.ancientwarfare.npc.config.AWNPCStatics;
import net.shadowmage.ancientwarfare.npc.xmod.IStructureHooks.StructureInfo;
import net.shadowmage.ancientwarfare.npc.xmod.NpcXmod;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/*
 * The town hall's structures tab (server): the unclaimed structures near a hall, read from the saved structure map only
 * (no chunk is loaded): flagged, not conquered, worth at least 1 by the conquest worth rule, flag within
 * scout_report_radius blocks; nearest first, at most 8. A hall caches its list for 30 s; a claim in the dimension
 * makes every hall there build it again on the next request.
 * Also the action bar line when a town hall is placed inside a structure the placer (or their team) conquered.
 */
public final class ScoutReport {
	private ScoutReport() {}

	public static final int MAX_ROWS = 8;
	public static final int CACHE_TICKS = 600;
	private static final String[] DIRS = {"n", "ne", "e", "se", "s", "sw", "w", "nw"};

	/* claims per dimension: a hall's cached list is stale when this differs from the value it was built at */
	private static final Map<String, Integer> CLAIMS = new ConcurrentHashMap<>();
	/* for tests: how many times the structure map was read for a list */
	private static int mapReads;

	/* one row: name split at capitals, 8-way direction key (n, ne, ...), distance rounded to 10, worth */
	public record Row(String name, String dir, int dist, int worth) {
		public CompoundTag toTag() {
			CompoundTag tag = new CompoundTag();
			tag.putString("name", name);
			tag.putString("dir", dir);
			tag.putInt("dist", dist);
			tag.putInt("worth", worth);
			return tag;
		}

		public static Row fromTag(CompoundTag tag) {
			return new Row(tag.getString("name"), tag.getString("dir"), tag.getInt("dist"), tag.getInt("worth"));
		}
	}

	public static ListTag toTag(List<Row> rows) {
		ListTag list = new ListTag();
		for (Row row : rows) {
			list.add(row.toTag());
		}
		return list;
	}

	public static List<Row> fromTag(ListTag list) {
		List<Row> rows = new ArrayList<>();
		for (int i = 0; i < list.size() && i < MAX_ROWS; i++) {
			rows.add(Row.fromTag(list.getCompound(i)));
		}
		return rows;
	}

	public static ListTag listOf(CompoundTag tag, String key) {
		return tag.getList(key, Tag.TAG_COMPOUND);
	}

	/* a structure was claimed in this level's dimension */
	public static void claimed(Level level) {
		if (level != null && !level.isClientSide) {
			CLAIMS.merge(level.dimension().location().toString(), 1, Integer::sum);
		}
	}

	public static int claimStamp(Level level) {
		return CLAIMS.getOrDefault(level.dimension().location().toString(), 0);
	}

	public static int mapReadsForTests() {
		return mapReads;
	}

	/* the list for a hall at this position; empty (and nothing read) while conquest is not available */
	public static List<Row> build(Level level, BlockPos center) {
		List<Row> rows = new ArrayList<>();
		if (!PopulationCap.conquestAvailable()) {
			return rows;
		}
		mapReads++;
		int radius = AWNPCStatics.scoutReportRadius;
		record Found(StructureInfo info, int dx, int dz, double dist) {}
		List<Found> found = new ArrayList<>();
		for (StructureInfo s : NpcXmod.structure().structuresNear(level, center.getX(), center.getZ(), (radius + 15) / 16)) {
			if (s.flagPos().equals(BlockPos.ZERO) || s.conquered() || PopulationCap.worthOf(s.value()) < 1) {
				continue;
			}
			int dx = s.flagPos().getX() - center.getX();
			int dz = s.flagPos().getZ() - center.getZ();
			double dist = Math.sqrt((double) dx * dx + (double) dz * dz);
			if (dist <= radius) {
				found.add(new Found(s, dx, dz, dist));
			}
		}
		found.sort(Comparator.comparingDouble(Found::dist));
		for (int i = 0; i < found.size() && i < MAX_ROWS; i++) {
			Found f = found.get(i);
			rows.add(new Row(splitName(f.info().name()), direction(f.dx(), f.dz()), roundTo10(f.dist()), PopulationCap.worthOf(f.info().value())));
		}
		return rows;
	}

	/*
	 * "NorskaRaiderSteading" -> "Norska Raider Steading": a space between a lower-case letter and an upper-case letter or
	 * digit, and between two upper-case letters when the second is followed by a lower-case one.
	 */
	public static String splitName(String name) {
		if (name == null) {
			return "";
		}
		return name.replaceAll("(?<=\\p{Ll})(?=[\\p{Lu}\\p{Nd}])", " ").replaceAll("(?<=\\p{Lu})(?=\\p{Lu}\\p{Ll})", " ");
	}

	/* the 8-way direction from the hall to (dx, dz): 45 degree sectors centred on each direction, north = -z */
	public static String direction(int dx, int dz) {
		double angle = Math.toDegrees(Math.atan2(dx, -dz));
		return DIRS[Math.floorMod((int) Math.round(angle / 45.0), 8)];
	}

	public static int roundTo10(double dist) {
		return (int) Math.round(dist / 10.0) * 10;
	}

	/* the lines of the structures tab with no rows: the off line alone when conquest is off, else the empty list's two */
	public static java.util.List<String> emptyKeys(boolean conquestOff) {
		return conquestOff ? java.util.List.of("guistrings.npc.th.sc.off") : java.util.List.of("guistrings.npc.th.sc.empty", "guistrings.npc.th.sc.empty2");
	}

	/*
	 * A town hall just placed by this player: inside a conquered structure with a flag (any of its flags) the player or
	 * their team owns,
	 * the action bar says whether the hall's range covers the structure. The range is never changed.
	 */
	public static void hallPlaced(Level level, BlockPos pos, int range, Player player) {
		if (level.isClientSide) {
			return;
		}
		Optional<StructureInfo> found = NpcXmod.structure().structureInfoAt(level, pos);
		if (found.isEmpty() || !found.get().conquered()) {
			return;
		}
		StructureInfo s = found.get();
		String playerName = player.getGameProfile().getName();
		if (!NpcXmod.structure().flagOwnerCommands(level, s.flagPos(), player.getUUID(), playerName)
				&& !NpcXmod.structure().anyFlagCommands(level, s.min(), s.max(), player.getUUID(), playerName)) {
			return;
		}
		String name = splitName(s.name());
		player.displayClientMessage(Component.translatable(neededRange(pos, s.min(), s.max()) <= range
				? "guistrings.npc.th.covers" : "guistrings.npc.th.reaches_past", name), true);
	}

	/*
	 * The range a hall at pos needs to hold the box: the range box is +-range in x and z and +-range/2 in y, so the
	 * farthest box corner on either horizontal axis, or twice the farthest y; plus 4.
	 */
	public static int neededRange(BlockPos pos, BlockPos min, BlockPos max) {
		int horizontal = Math.max(Math.max(Math.abs(min.getX() - pos.getX()), Math.abs(max.getX() - pos.getX())),
				Math.max(Math.abs(min.getZ() - pos.getZ()), Math.abs(max.getZ() - pos.getZ())));
		int vertical = 2 * Math.max(Math.abs(min.getY() - pos.getY()), Math.abs(max.getY() - pos.getY()));
		return Math.max(horizontal, vertical) + 4;
	}
}
