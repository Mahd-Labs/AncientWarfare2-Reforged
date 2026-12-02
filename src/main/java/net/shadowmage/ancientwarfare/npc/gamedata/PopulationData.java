package net.shadowmage.ancientwarfare.npc.gamedata;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.Level;
import net.shadowmage.ancientwarfare.core.gamedata.AWGameData;
import net.shadowmage.ancientwarfare.core.gamedata.AWSavedData;
import net.shadowmage.ancientwarfare.core.owner.Owner;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/*
 * The owned NPCs of every owner, for the population cap: one file for the whole server (overworld storage,
 * data/AWPopulationData.dat). Kept as a set of NPC UUIDs with their owner key and the game time they were last seen
 * (overworld time), so an NPC that joins twice is counted once and a missing one re-adds itself when it loads. The
 * count per owner is derived from that map. Also each player's conquests (claimed structure entries with their worth,
 * and what an operator granted). Server only.
 */
public class PopulationData extends AWSavedData {
	/*
	 * one counted NPC: its owner key and the overworld game time it was last seen loaded; and, once it has left a level
	 * other than by death or discard (unloaded with its chunk, changed dimension, server stop), where it was then: dimension
	 * (null = never left since this was kept), block position, town hall (null = none), the owner's name and the NPC's type,
	 * subtype and custom name, so the town hall can show it while it is not loaded
	 */
	private static final class Seen {
		String owner;
		long lastSeen;
		@Nullable
		String dim;
		int x, y, z;
		@Nullable
		Long hall;
		String ownerName = "";
		String type = "";
		String sub = "";
		String name = "";

		Seen(String owner, long lastSeen) {
			this.owner = owner;
			this.lastSeen = lastSeen;
		}
	}

	/* an NPC that is not loaded, as last seen: for the town hall's NPCs tab */
	public record LastSeen(UUID id, String owner, String ownerName, String dim, BlockPos pos, @Nullable BlockPos hall, long lastSeen,
			String type, String sub, String name) {}

	private final Map<UUID, Seen> npcs = new HashMap<>();
	private final Map<String, Integer> counts = new HashMap<>();

	/* one counted conquest: the structure entry's key, its worth at the claim, the structure's faction and name */
	public record Claim(String key, int worth, String faction, String name) {}

	/* a player's conquests: the claims in the order made, and what an operator granted (may be negative) */
	private static final class Conquests {
		final List<Claim> claims = new ArrayList<>();
		int granted;
		/* credited by the team while offline, not told yet: how many claims and the cap they added */
		int awayClaims;
		int awayGain;
	}

	/* structure: false for a capital's row recorded right after its town's row, which the town's row already counted */
	public void addAway(UUID player, int gain, boolean structure) {
		Conquests c = conquests.computeIfAbsent(player, p -> new Conquests());
		if (structure) {
			c.awayClaims++;
		}
		c.awayGain += gain;
		setDirty();
	}

	public int awayClaims(UUID player) {
		Conquests c = conquests.get(player);
		return c == null ? 0 : c.awayClaims;
	}

	public int awayGain(UUID player) {
		Conquests c = conquests.get(player);
		return c == null ? 0 : c.awayGain;
	}

	public void clearAway(UUID player) {
		Conquests c = conquests.get(player);
		if (c != null && (c.awayClaims != 0 || c.awayGain != 0)) {
			c.awayClaims = 0;
			c.awayGain = 0;
			setDirty();
		}
	}

	private final Map<UUID, Conquests> conquests = new HashMap<>();
	/* each conquest key's first holder: the player whose claim recorded it (a team credited with it got it in the same claim) */
	private final Map<String, UUID> firstHolder = new HashMap<>();

	public PopulationData(String name) {
		super(name);
	}

	public static PopulationData get(Level level) {
		return AWGameData.INSTANCE.getData(level, PopulationData.class);
	}

	/* the owner key: the owner's UUID, or "name:" + the name in lower case when the owner has no UUID; null = not counted */
	@Nullable
	public static String ownerKey(@Nullable Owner owner) {
		if (owner == null || owner == Owner.EMPTY) {
			return null;
		}
		UUID id = owner.getUUID();
		if (id != null && (id.getMostSignificantBits() != 0 || id.getLeastSignificantBits() != 0)) {
			return id.toString();
		}
		String name = owner.getName();
		return name == null || name.isEmpty() ? null : nameKey(name);
	}

	/*
	 * the key an NPC is counted under: ownerKey, except that an owner known only by name whose player is online now
	 * counts under that player's UUID (the same move as at login)
	 */
	@Nullable
	public static String countKey(Level level, @Nullable Owner owner) {
		String key = ownerKey(owner);
		if (key != null && key.startsWith("name:") && level.getServer() != null) {
			net.minecraft.server.level.ServerPlayer online = level.getServer().getPlayerList().getPlayerByName(owner.getName());
			if (online != null) {
				return online.getUUID().toString();
			}
		}
		return key;
	}

	public static String nameKey(String playerName) {
		return "name:" + playerName.toLowerCase(Locale.ROOT);
	}

	/* an NPC was seen loaded under this owner: added, moved from another owner, or its time refreshed */
	public void seen(UUID npc, @Nullable String ownerKey, long time) {
		if (ownerKey == null) {
			remove(npc);
			return;
		}
		Seen s = npcs.get(npc);
		if (s == null) {
			npcs.put(npc, new Seen(ownerKey, time));
			counts.merge(ownerKey, 1, Integer::sum);
		} else {
			if (!s.owner.equals(ownerKey)) {
				decrement(s.owner);
				s.owner = ownerKey;
				counts.merge(ownerKey, 1, Integer::sum);
			}
			s.lastSeen = Math.max(s.lastSeen, time);
		}
		setDirty();
	}

	/* the NPC's owner changed while it is in a level */
	public void setOwner(UUID npc, @Nullable String ownerKey, long time) {
		seen(npc, ownerKey, time);
	}

	/*
	 * the NPC left a level for a reason other than death or discard: keep where it was, for the town hall's NPCs tab.
	 * Only for an NPC already counted (an owned NPC that joined a level); its owner key is not changed here.
	 */
	public void left(UUID npc, String dim, BlockPos pos, @Nullable BlockPos hall, String ownerName, String type, String sub, String name, long time) {
		Seen s = npcs.get(npc);
		if (s == null) {
			return;
		}
		s.dim = dim;
		s.x = pos.getX();
		s.y = pos.getY();
		s.z = pos.getZ();
		s.hall = hall == null ? null : hall.asLong();
		s.ownerName = ownerName == null ? "" : ownerName;
		s.type = type == null ? "" : type;
		s.sub = sub == null ? "" : sub;
		s.name = name == null ? "" : name;
		s.lastSeen = Math.max(s.lastSeen, time);
		setDirty();
	}

	/* the entries with a last position whose town hall is this one, in this dimension */
	public List<LastSeen> lastSeenOfHall(String dim, BlockPos hall) {
		long h = hall.asLong();
		List<LastSeen> out = new ArrayList<>();
		for (Map.Entry<UUID, Seen> e : npcs.entrySet()) {
			Seen s = e.getValue();
			if (s.dim != null && s.hall != null && s.hall == h && s.dim.equals(dim)) {
				out.add(new LastSeen(e.getKey(), s.owner, s.ownerName, s.dim, new BlockPos(s.x, s.y, s.z), hall, s.lastSeen, s.type, s.sub, s.name));
			}
		}
		return out;
	}

	/* for tests: the entry as it is saved, or null */
	@Nullable
	public CompoundTag entryForTests(UUID npc) {
		Seen s = npcs.get(npc);
		return s == null ? null : write(npc, s);
	}

	/* the NPC is gone for good (killed, repacked, discarded) */
	public void remove(UUID npc) {
		Seen s = npcs.remove(npc);
		if (s != null) {
			decrement(s.owner);
			setDirty();
		}
	}

	private void decrement(String key) {
		counts.computeIfPresent(key, (k, v) -> v <= 1 ? null : v - 1);
	}

	public int count(@Nullable String ownerKey) {
		return ownerKey == null ? 0 : counts.getOrDefault(ownerKey, 0);
	}

	public boolean contains(UUID npc) {
		return npcs.containsKey(npc);
	}

	/* at login: entries kept under the player's name (owner without a UUID) move to the player's UUID */
	public void moveNameKey(String playerName, UUID player) {
		String from = nameKey(playerName);
		String to = player.toString();
		boolean changed = false;
		for (Seen s : npcs.values()) {
			if (s.owner.equals(from)) {
				s.owner = to;
				changed = true;
			}
		}
		if (changed) {
			rebuildCounts();
			setDirty();
		}
	}

	/* drops every entry last seen more than maxAge ticks before now; returns how many were dropped */
	public int forgetOlderThan(long now, long maxAge) {
		int dropped = 0;
		for (Iterator<Seen> it = npcs.values().iterator(); it.hasNext(); ) {
			if (now - it.next().lastSeen > maxAge) {
				it.remove();
				dropped++;
			}
		}
		if (dropped > 0) {
			rebuildCounts();
			setDirty();
		}
		return dropped;
	}

	/* drops every entry of this owner that is not in loaded; then adds loaded */
	public void recount(String ownerKey, java.util.Collection<UUID> loaded, long now) {
		npcs.entrySet().removeIf(e -> e.getValue().owner.equals(ownerKey) && !loaded.contains(e.getKey()));
		rebuildCounts();
		for (UUID id : loaded) {
			seen(id, ownerKey, now);
		}
		setDirty();
	}

	private void rebuildCounts() {
		counts.clear();
		for (Seen s : npcs.values()) {
			counts.merge(s.owner, 1, Integer::sum);
		}
	}

	public boolean hasClaim(UUID player, String key) {
		Conquests c = conquests.get(player);
		return c != null && c.claims.stream().anyMatch(cl -> cl.key().equals(key));
	}

	/* any player holds this structure entry's conquest */
	public boolean anyHolds(String key) {
		for (Conquests c : conquests.values()) {
			for (Claim cl : c.claims) {
				if (cl.key().equals(key)) {
					return true;
				}
			}
		}
		return false;
	}

	public void addClaim(UUID player, Claim claim) {
		conquests.computeIfAbsent(player, p -> new Conquests()).claims.add(claim);
		firstHolder.putIfAbsent(claim.key(), player);
		setDirty();
	}

	/*
	 * The earliest holder of this conquest key: the player whose claim recorded it while that player still holds it.
	 * Without that record (data saved before it was kept) every holder got the key in the same claim (a key counts
	 * once), the claimer and the team: then the holder with the lowest id, so the answer stays the same.
	 */
	public java.util.Optional<UUID> earliestHolder(String key) {
		UUID first = firstHolder.get(key);
		if (first != null && hasClaim(first, key)) {
			return java.util.Optional.of(first);
		}
		UUID best = null;
		for (Map.Entry<UUID, Conquests> e : conquests.entrySet()) {
			if (e.getValue().claims.stream().anyMatch(cl -> cl.key().equals(key)) && (best == null || e.getKey().compareTo(best) < 0)) {
				best = e.getKey();
			}
		}
		return java.util.Optional.ofNullable(best);
	}

	/* the sum of the stored worths */
	public int claimedWorth(UUID player) {
		Conquests c = conquests.get(player);
		return c == null ? 0 : c.claims.stream().mapToInt(Claim::worth).sum();
	}

	/* the structures claimed: one capital claim (its town's row and the capital's row) counts as one */
	public int claimCount(UUID player) {
		Conquests c = conquests.get(player);
		if (c == null) {
			return 0;
		}
		int n = 0;
		for (int i = 0; i < c.claims.size(); i++) {
			if (!joinsTown(c.claims, i)) {
				n++;
			}
		}
		return n;
	}

	/*
	 * The claim at i is a capital's row and an earlier row of the same player is that capital's town: the town is
	 * already counted, so the capital adds no structure (in the same claim, or a town claimed before its capital)
	 */
	public static boolean joinsTown(List<Claim> claims, int i) {
		String key = claims.get(i).key();
		if (!key.startsWith(PopulationCap.CAPITAL_PREFIX)) {
			return false;
		}
		String town = key.substring(PopulationCap.CAPITAL_PREFIX.length());
		for (int j = 0; j < i; j++) {
			if (claims.get(j).key().equals(town)) {
				return true;
			}
		}
		return false;
	}

	/* whether the last claim recorded for this player was a capital's row that joins its town's row */
	public boolean lastJoinsTown(UUID player) {
		Conquests c = conquests.get(player);
		return c != null && !c.claims.isEmpty() && joinsTown(c.claims, c.claims.size() - 1);
	}

	public int granted(UUID player) {
		Conquests c = conquests.get(player);
		return c == null ? 0 : c.granted;
	}

	public void setGranted(UUID player, int granted) {
		conquests.computeIfAbsent(player, p -> new Conquests()).granted = granted;
		setDirty();
	}

	/* conquests = the stored worths + granted, never below 0 */
	public int conquests(UUID player) {
		return (int) Math.min(Integer.MAX_VALUE, Math.max(0L, (long) claimedWorth(player) + granted(player)));
	}

	/* all claims, oldest first */
	public List<Claim> claims(UUID player) {
		Conquests c = conquests.get(player);
		return c == null ? List.of() : List.copyOf(c.claims);
	}

	/* the last n claims, oldest first */
	public List<Claim> lastClaims(UUID player, int n) {
		Conquests c = conquests.get(player);
		if (c == null) {
			return List.of();
		}
		return List.copyOf(c.claims.subList(Math.max(0, c.claims.size() - n), c.claims.size()));
	}

	@Override
	public void readFromNBT(CompoundTag tag) {
		npcs.clear();
		ListTag list = tag.getList("npcs", Tag.TAG_COMPOUND);
		for (int i = 0; i < list.size(); i++) {
			CompoundTag t = list.getCompound(i);
			if (t.hasUUID("id") && !t.getString("owner").isEmpty()) {
				Seen s = new Seen(t.getString("owner"), t.getLong("lastSeen"));
				if (t.contains("dim", Tag.TAG_STRING)) { //absent in data saved before last positions were kept, and until the NPC first leaves
					s.dim = t.getString("dim");
					s.x = t.getInt("x");
					s.y = t.getInt("y");
					s.z = t.getInt("z");
					s.hall = t.contains("hall", Tag.TAG_LONG) ? t.getLong("hall") : null;
					s.ownerName = t.getString("ownerName");
					s.type = t.getString("type");
					s.sub = t.getString("sub");
					s.name = t.getString("name");
				}
				npcs.put(t.getUUID("id"), s);
			}
		}
		rebuildCounts();
		conquests.clear();
		firstHolder.clear();
		ListTag fh = tag.getList("firstHolders", Tag.TAG_COMPOUND);
		for (int i = 0; i < fh.size(); i++) {
			CompoundTag t = fh.getCompound(i);
			if (t.hasUUID("player") && !t.getString("key").isEmpty()) {
				firstHolder.put(t.getString("key"), t.getUUID("player"));
			}
		}
		ListTag cl = tag.getList("conquests", Tag.TAG_COMPOUND);
		for (int i = 0; i < cl.size(); i++) {
			CompoundTag t = cl.getCompound(i);
			if (!t.hasUUID("player")) {
				continue;
			}
			Conquests c = new Conquests();
			c.granted = t.getInt("granted");
			c.awayClaims = t.getInt("awayClaims");
			c.awayGain = t.getInt("awayGain");
			ListTag entries = t.getList("entries", Tag.TAG_COMPOUND);
			for (int j = 0; j < entries.size(); j++) {
				CompoundTag e = entries.getCompound(j);
				c.claims.add(new Claim(e.getString("key"), e.getInt("worth"), e.getString("faction"), e.getString("name")));
			}
			conquests.put(t.getUUID("player"), c);
		}
	}

	private static CompoundTag write(UUID id, Seen s) {
		CompoundTag t = new CompoundTag();
		t.putUUID("id", id);
		t.putString("owner", s.owner);
		t.putLong("lastSeen", s.lastSeen);
		if (s.dim != null) {
			t.putString("dim", s.dim);
			t.putInt("x", s.x);
			t.putInt("y", s.y);
			t.putInt("z", s.z);
			if (s.hall != null) {
				t.putLong("hall", s.hall);
			}
			t.putString("ownerName", s.ownerName);
			t.putString("type", s.type);
			if (!s.sub.isEmpty()) {
				t.putString("sub", s.sub);
			}
			if (!s.name.isEmpty()) {
				t.putString("name", s.name);
			}
		}
		return t;
	}

	@Override
	public CompoundTag writeToNBT(CompoundTag tag) {
		ListTag list = new ListTag();
		List<Map.Entry<UUID, Seen>> entries = new ArrayList<>(npcs.entrySet());
		for (Map.Entry<UUID, Seen> e : entries) {
			list.add(write(e.getKey(), e.getValue()));
		}
		tag.put("npcs", list);
		ListTag fh = new ListTag();
		for (Map.Entry<String, UUID> e : firstHolder.entrySet()) {
			CompoundTag t = new CompoundTag();
			t.putString("key", e.getKey());
			t.putUUID("player", e.getValue());
			fh.add(t);
		}
		tag.put("firstHolders", fh);
		ListTag cl = new ListTag();
		for (Map.Entry<UUID, Conquests> e : conquests.entrySet()) {
			CompoundTag t = new CompoundTag();
			t.putUUID("player", e.getKey());
			t.putInt("granted", e.getValue().granted);
			if (e.getValue().awayClaims != 0 || e.getValue().awayGain != 0) {
				t.putInt("awayClaims", e.getValue().awayClaims);
				t.putInt("awayGain", e.getValue().awayGain);
			}
			ListTag claimList = new ListTag();
			for (Claim c : e.getValue().claims) {
				CompoundTag ct = new CompoundTag();
				ct.putString("key", c.key());
				ct.putInt("worth", c.worth());
				ct.putString("faction", c.faction());
				ct.putString("name", c.name());
				claimList.add(ct);
			}
			t.put("entries", claimList);
			cl.add(t);
		}
		tag.put("conquests", cl);
		return tag;
	}
}
