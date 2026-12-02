package net.shadowmage.ancientwarfare.npc.gamedata;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntArrayTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.shadowmage.ancientwarfare.npc.entity.NpcBase;
import net.shadowmage.ancientwarfare.npc.entity.NpcPlayerOwned;
import net.shadowmage.ancientwarfare.npc.tile.TileTownHall;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/*
 * The town hall's NPCs tab, the server side.
 * - list: this hall's loaded NPCs that the asker may command, sorted by full type (all medics together), then by distance
 *   from the hall; at most CAP rows, the rest counted. A row carries the NPC's id, custom name, type, subtype, faction and
 *   block position, no item data (the client builds the icon from the type).
 *   After them, this hall's NPCs that are not loaded, at their last seen position (PopulationData), each marked "loaded"
 *   false with "seen" (overworld game time): only for an asker whose own key is the stored owner's, or who is the stored
 *   owner's teammate (the loaded rows' command rule, run on the stored owner). The cap counts both kinds.
 * - find: the Find click. Each answer checks everything again (a dropped team member with the screen open is refused).
 *   The server stores nothing and changes nothing on the NPC: the outline is drawn on the asker's client only (FindGlow).
 */
public final class HallFind {
	/* one list answer per screen this often; more requests are dropped */
	public static final int LIST_REPEAT_TICKS = 20;
	/* one Find per player this often; a faster one is answered "wait" */
	public static final int FIND_REPEAT_TICKS = CapitalRecruit.REPEAT_TICKS;
	public static final int CAP = 200;
	private static int cap = CAP;
	private static final Map<UUID, Long> LAST_FIND = new ConcurrentHashMap<>();

	public static final String FOUND = "found", GONE = "gone", DENIED = "denied", WAIT = "wait";

	private HallFind() {}

	/* per open screen (container): when its last list was answered */
	public static final class Asks {
		long lastList = Long.MIN_VALUE;
	}

	/* a row as the client keeps it */
	public record Row(UUID id, String name, String type, String sub, String fac, int x, int y, int z, boolean loaded, long seen) {
		public Row(UUID id, String name, String type, String sub, String fac, int x, int y, int z) {
			this(id, name, type, sub, fac, x, y, z, true, 0);
		}

		public String fullType() {
			return sub.isEmpty() ? type : type + "." + sub;
		}

		static Row read(CompoundTag t) {
			return new Row(NbtUtils.loadUUID(t.get("id")), t.getString("name"), t.getString("type"), t.getString("sub"), t.getString("fac"),
					t.getInt("x"), t.getInt("y"), t.getInt("z"), !t.contains("loaded") || t.getBoolean("loaded"), t.getLong("seen"));
		}
	}

	/* for tests: a smaller cap; returns the old one */
	public static int capForTests(int value) {
		int old = cap;
		cap = value;
		return old;
	}

	/* the "npcList" request: the reply ("npcRows", "npcCut"), or null when dropped (too soon after the last, or no server level) */
	@Nullable
	public static CompoundTag list(Asks asks, TileTownHall hall, Player player) {
		if (!(hall.getLevel() instanceof ServerLevel level)) {
			return null;
		}
		long now = level.getGameTime();
		if (asks.lastList != Long.MIN_VALUE && now >= asks.lastList && now - asks.lastList < LIST_REPEAT_TICKS) {
			return null;
		}
		asks.lastList = now;
		BlockPos hallPos = hall.getBlockPos();
		UUID askerId = player.getUUID();
		String askerName = player.getName().getString();
		List<NpcPlayerOwned> npcs = new ArrayList<>(level.getEntities(EntityTypeTest.forClass(NpcPlayerOwned.class),
				npc -> npc.isAlive() && hallPos.equals(npc.getTownHallPosition().orElse(null)) && npc.hasCommandPermissions(askerId, askerName)));
		npcs.sort(Comparator.comparing(NpcBase::getNpcFullType).thenComparingLong(npc -> flatDistSq(hallPos, npc.blockPosition())));
		List<PopulationData.LastSeen> away = unloaded(level, hallPos, player);
		ListTag rows = new ListTag();
		for (int i = 0; i < npcs.size() && rows.size() < cap; i++) {
			rows.add(row(npcs.get(i)));
		}
		for (int i = 0; i < away.size() && rows.size() < cap; i++) {
			rows.add(row(away.get(i)));
		}
		CompoundTag reply = new CompoundTag();
		reply.put("npcRows", rows);
		reply.putInt("npcCut", Math.max(0, npcs.size() + away.size() - cap));
		return reply;
	}

	/*
	 * this hall's NPCs that are not loaded, at their last seen position, that the asker may see: the asker's own key is the
	 * stored owner key, or the asker is the stored owner's teammate (an owner known only by name: UUID 0-0 and the name).
	 * Sorted as the loaded rows.
	 */
	private static List<PopulationData.LastSeen> unloaded(ServerLevel level, BlockPos hallPos, Player player) {
		String askerKey = PopulationData.ownerKey(new net.shadowmage.ancientwarfare.core.owner.Owner(player));
		String askerName = player.getName().getString();
		List<PopulationData.LastSeen> out = new ArrayList<>();
		for (PopulationData.LastSeen s : PopulationData.get(level).lastSeenOfHall(level.dimension().location().toString(), hallPos)) {
			if (level.getEntity(s.id()) != null) {
				continue; //loaded: a loaded row if the asker may command it
			}
			if (s.owner().equals(askerKey) || net.shadowmage.ancientwarfare.core.owner.TeamViewerRegistry.areTeamMates(level, ownerId(s.owner()),
					player.getUUID(), s.ownerName(), askerName)) {
				out.add(s);
			}
		}
		out.sort(Comparator.comparing((PopulationData.LastSeen s) -> s.sub().isEmpty() ? s.type() : s.type() + "." + s.sub())
				.thenComparingLong(s -> flatDistSq(hallPos, s.pos())));
		return out;
	}

	/* the UUID of an owner key, or UUID 0-0 for a "name:" key */
	private static UUID ownerId(String key) {
		if (!key.startsWith("name:")) {
			try {
				return UUID.fromString(key);
			} catch (IllegalArgumentException ignored) {
				//not a UUID: as a name key
			}
		}
		return new UUID(0, 0);
	}

	private static CompoundTag row(PopulationData.LastSeen s) {
		CompoundTag t = new CompoundTag();
		t.put("id", NbtUtils.createUUID(s.id()));
		t.putString("name", s.name());
		t.putString("type", s.type());
		t.putString("sub", s.sub());
		t.putString("fac", "");
		t.putInt("x", s.pos().getX());
		t.putInt("y", s.pos().getY());
		t.putInt("z", s.pos().getZ());
		t.putBoolean("loaded", false);
		t.putLong("seen", s.lastSeen());
		return t;
	}

	private static long flatDistSq(BlockPos a, BlockPos b) {
		long dx = b.getX() - a.getX();
		long dz = b.getZ() - a.getZ();
		return dx * dx + dz * dz;
	}

	private static CompoundTag row(NpcPlayerOwned npc) {
		CompoundTag t = new CompoundTag();
		t.put("id", NbtUtils.createUUID(npc.getUUID()));
		t.putString("name", npc.hasCustomName() && npc.getCustomName() != null ? npc.getCustomName().getString() : "");
		t.putString("type", npc.getNpcType());
		t.putString("sub", npc.getNpcSubType());
		t.putString("fac", ""); //player-owned NPCs have no faction
		BlockPos p = npc.blockPosition();
		t.putInt("x", p.getX());
		t.putInt("y", p.getY());
		t.putInt("z", p.getZ());
		return t;
	}

	public static List<Row> readRows(CompoundTag reply) {
		List<Row> rows = new ArrayList<>();
		ListTag list = reply.getList("npcRows", Tag.TAG_COMPOUND);
		for (int i = 0; i < list.size(); i++) {
			CompoundTag t = list.getCompound(i);
			if (t.get("id") instanceof IntArrayTag a && a.getAsIntArray().length == 4) {
				rows.add(Row.read(t));
			}
		}
		return rows;
	}

	/*
	 * the "npcFind" request (the value: the NPC's UUID as an int array): the reply ("npcFound": id, result and for "found" the
	 * NPC's block position), or null for a value that is not a UUID (dropped with no answer, and it does not count as a Find)
	 */
	@Nullable
	public static CompoundTag find(TileTownHall hall, Player player, @Nullable Tag value) {
		if (!(hall.getLevel() instanceof ServerLevel level) || !(value instanceof IntArrayTag a) || a.getAsIntArray().length != 4) {
			return null;
		}
		UUID id = NbtUtils.loadUUID(a);
		long now = level.getGameTime();
		Long last = LAST_FIND.get(player.getUUID());
		if (last != null && now >= last && now - last < FIND_REPEAT_TICKS) {
			return answer(id, WAIT, null);
		}
		LAST_FIND.put(player.getUUID(), now);
		Entity e = level.getEntity(id);
		if (!(e instanceof NpcPlayerOwned npc) || !npc.isAlive() || npc.isRemoved()) {
			return answer(id, GONE, null);
		}
		if (!hall.getBlockPos().equals(npc.getTownHallPosition().orElse(null))
				|| !npc.hasCommandPermissions(player.getUUID(), player.getName().getString())) {
			return answer(id, DENIED, null);
		}
		return answer(id, FOUND, npc.blockPosition());
	}

	private static CompoundTag answer(UUID id, String result, @Nullable BlockPos at) {
		CompoundTag t = new CompoundTag();
		t.put("id", NbtUtils.createUUID(id));
		t.putString("result", result);
		if (at != null) {
			t.putInt("x", at.getX());
			t.putInt("y", at.getY());
			t.putInt("z", at.getZ());
		}
		CompoundTag reply = new CompoundTag();
		reply.put("npcFound", t);
		return reply;
	}

	/* the client's words for a row's position: whole blocks from the hall (flat) and one of 8 directions, north = -Z;
	 * -1 for "at the hall" (under 2 blocks) */
	public static int distance(BlockPos hall, int x, int z) {
		double d = Math.sqrt(flatDistSq(hall, new BlockPos(x, 0, z)));
		return d < 2 ? -1 : (int) Math.round(d);
	}

	/* 0 north, 1 north-east ... 7 north-west */
	public static int direction(BlockPos hall, int x, int z) {
		double angle = Math.toDegrees(Math.atan2(x - hall.getX(), -(z - hall.getZ())));
		return Math.floorMod((int) Math.round(angle / 45.0), 8);
	}
}
