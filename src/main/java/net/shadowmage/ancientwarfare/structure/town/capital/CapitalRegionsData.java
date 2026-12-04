package net.shadowmage.ancientwarfare.structure.town.capital;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.shadowmage.ancientwarfare.core.gamedata.AWGameData;
import net.shadowmage.ancientwarfare.core.gamedata.AWSavedData;
import net.shadowmage.ancientwarfare.structure.AncientWarfareStructure;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/*
 * The saved region capital plans of a world, file ancientwarfare_capital_regions (with the overworld's data).
 * - The region size: the first value a world uses is kept. A later config value is ignored for that world, with one
 *   log line per server start naming the saved and the configured value.
 * - One plan per super-region, saved as planned (faction name, town, minSize, state, centre, tier, region, candidate),
 *   so after a restart the same plan is used, not a new one.
 * - The refused builds per faction and super-region ("sx sz faction"), so capital_region_build_tries holds over restarts.
 */
public class CapitalRegionsData extends AWSavedData {
	public static final String NAME = "ancientwarfare_capital_regions";

	private int regionChunks;
	private final Map<Long, CapitalPlanner.Plan> plans = new HashMap<>();
	private final Map<String, Integer> tries = new HashMap<>();
	/* new chunks that waited for a plan when the server stopped (ChunkPos longs), queued again at the next start */
	private final java.util.LinkedHashSet<Long> waiting = new java.util.LinkedHashSet<>();
	/* chunks of planned squares generated new after their plan (ChunkPos longs): land a build may still use */
	private final java.util.Set<Long> fresh = new java.util.HashSet<>();
	private boolean sizeLogged;
	private String sizeMessage;

	public CapitalRegionsData(String name) {
		super(name);
	}

	public static CapitalRegionsData get(ServerLevel level) {
		return AWGameData.INSTANCE.getNamedData(level, CapitalRegionsData.class, NAME, false);
	}

	/* the region size this world uses: the saved one, or the configured one when nothing is saved yet (it is saved then) */
	public int regionChunks(int configured) {
		if (regionChunks <= 0) {
			regionChunks = configured;
			setDirty();
		} else if (configured != regionChunks && !sizeLogged) {
			sizeLogged = true;
			sizeMessage = "Capital regions: this world keeps the region size " + regionChunks + " chunks from its saved plans. capital_region_size in the config is " + configured + " and is not used here";
			AncientWarfareStructure.LOG.info(sizeMessage);
		}
		return regionChunks;
	}

	/* the saved region size, 0 when the world has none yet; nothing is saved by this read */
	public int savedRegionChunks() {
		return regionChunks;
	}

	/* sets the saved region size (tests: 0 = a world that never used the feature) */
	public void setSavedRegionChunks(int chunks) {
		regionChunks = chunks;
		setDirty();
	}

	/* the log line of regionChunks, or null when none was written */
	public String sizeMessage() {
		return sizeMessage;
	}

	public CapitalPlanner.Plan plan(int sx, int sz) {
		return plans.get(key(sx, sz));
	}

	public void putPlan(CapitalPlanner.Plan plan) {
		plans.put(key(plan.sx(), plan.sz()), plan);
		setDirty();
	}

	/* replaces one faction's entry of a saved plan */
	public void setEntry(int sx, int sz, CapitalPlanner.Entry entry) {
		CapitalPlanner.Plan plan = plan(sx, sz);
		if (plan == null) {
			return;
		}
		List<CapitalPlanner.Entry> entries = new ArrayList<>();
		for (CapitalPlanner.Entry e : plan.entries()) {
			entries.add(e.faction().name().equals(entry.faction().name()) ? entry : e);
		}
		putPlan(new CapitalPlanner.Plan(sx, sz, plan.regionChunks(), List.copyOf(entries)));
	}

	public boolean isFresh(long chunk) {
		return fresh.contains(chunk);
	}

	public void addFresh(long chunk) {
		if (fresh.add(chunk)) {
			setDirty();
		}
	}

	public void removeFresh(long chunk) {
		if (fresh.remove(chunk)) {
			setDirty();
		}
	}

	public long[] freshChunks() {
		return fresh.stream().mapToLong(Long::longValue).toArray();
	}

	public void addWaiting(int cx, int cz) {
		if (waiting.add(net.minecraft.world.level.ChunkPos.asLong(cx, cz))) {
			setDirty();
		}
	}

	public long[] waiting() {
		return waiting.stream().mapToLong(Long::longValue).toArray();
	}

	/* the waiting chunks, removed from the file */
	public long[] takeWaiting() {
		long[] ret = waiting();
		if (ret.length > 0) {
			waiting.clear();
			setDirty();
		}
		return ret;
	}

	/* refused builds of a faction in a super-region (capital_region_build_tries) */
	public int tries(int sx, int sz, String faction) {
		return tries.getOrDefault(sx + " " + sz + " " + faction, 0);
	}

	public void setTries(int sx, int sz, String faction, int count) {
		if (count <= 0) {
			tries.remove(sx + " " + sz + " " + faction);
		} else {
			tries.put(sx + " " + sz + " " + faction, count);
		}
		setDirty();
	}

	public Map<Long, CapitalPlanner.Plan> plans() {
		return Collections.unmodifiableMap(plans);
	}

	private static long key(int sx, int sz) {
		return ((long) sx << 32) | (sz & 0xFFFFFFFFL);
	}

	/* a saved state; a name this version does not know (a newer jar's file) reads as FAILED (nothing is built for it), the file is kept */
	static CapitalPlanner.State state(String name) {
		for (CapitalPlanner.State state : CapitalPlanner.State.values()) {
			if (state.name().equals(name)) {
				return state;
			}
		}
		AncientWarfareStructure.LOG.warn("Capital regions: unknown plan state \"{}\" in {}, read as FAILED", name, NAME);
		return CapitalPlanner.State.FAILED;
	}

	/* drops a super-region's plan (tests) */
	public void removePlan(int sx, int sz) {
		tries.keySet().removeIf(k -> k.startsWith(sx + " " + sz + " "));
		if (plans.remove(key(sx, sz)) != null) {
			setDirty();
		}
	}

	@Override
	public void readFromNBT(CompoundTag tag) {
		regionChunks = tag.getInt("regionChunks");
		plans.clear();
		tries.clear();
		waiting.clear();
		for (long chunk : tag.getLongArray("waiting")) {
			waiting.add(chunk);
		}
		fresh.clear();
		for (long chunk : tag.getLongArray("fresh")) {
			fresh.add(chunk);
		}
		CompoundTag triesTag = tag.getCompound("tries");
		for (String k : triesTag.getAllKeys()) {
			tries.put(k, triesTag.getInt(k));
		}
		for (Tag t : tag.getList("plans", Tag.TAG_COMPOUND)) {
			CompoundTag p = (CompoundTag) t;
			List<CapitalPlanner.Entry> entries = new ArrayList<>();
			for (Tag e : p.getList("entries", Tag.TAG_COMPOUND)) {
				CompoundTag c = (CompoundTag) e;
				CapitalPlanner.Faction faction = new CapitalPlanner.Faction(c.getString("faction"), c.getString("town"), c.getInt("minSize"));
				int tier = c.getInt("tier");
				entries.add(new CapitalPlanner.Entry(faction, state(c.getString("state")), c.getInt("x"), c.getInt("z"),
						tier < 0 || tier >= CapitalPlanner.Tier.values().length ? null : CapitalPlanner.Tier.values()[tier], c.getInt("region"), c.getInt("candidate")));
			}
			CapitalPlanner.Plan plan = new CapitalPlanner.Plan(p.getInt("sx"), p.getInt("sz"), p.getInt("regionChunks"), List.copyOf(entries));
			plans.put(key(plan.sx(), plan.sz()), plan);
		}
	}

	@Override
	public CompoundTag writeToNBT(CompoundTag tag) {
		tag.putInt("regionChunks", regionChunks);
		ListTag list = new ListTag();
		for (CapitalPlanner.Plan plan : plans.values()) {
			CompoundTag p = new CompoundTag();
			p.putInt("sx", plan.sx());
			p.putInt("sz", plan.sz());
			p.putInt("regionChunks", plan.regionChunks());
			ListTag entries = new ListTag();
			for (CapitalPlanner.Entry e : plan.entries()) {
				CompoundTag c = new CompoundTag();
				c.putString("faction", e.faction().name());
				c.putString("town", e.faction().town());
				c.putInt("minSize", e.faction().minSizeChunks());
				c.putString("state", e.state().name());
				c.putInt("x", e.x());
				c.putInt("z", e.z());
				c.putInt("tier", e.tier() == null ? -1 : e.tier().ordinal());
				c.putInt("region", e.region());
				c.putInt("candidate", e.candidate());
				entries.add(c);
			}
			p.put("entries", entries);
			list.add(p);
		}
		tag.put("plans", list);
		CompoundTag triesTag = new CompoundTag();
		tries.forEach(triesTag::putInt);
		tag.put("tries", triesTag);
		tag.putLongArray("waiting", waiting());
		tag.putLongArray("fresh", freshChunks());
		return tag;
	}
}
