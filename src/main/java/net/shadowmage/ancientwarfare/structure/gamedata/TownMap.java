package net.shadowmage.ancientwarfare.structure.gamedata;

import net.shadowmage.ancientwarfare.core.gamedata.AWSavedData;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;
import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;
import net.shadowmage.ancientwarfare.core.util.Trig;
import net.shadowmage.ancientwarfare.core.util.Zone;
import net.shadowmage.ancientwarfare.npc.AncientWarfareNPC;
import net.shadowmage.ancientwarfare.structure.config.AWStructureStatics;
import net.shadowmage.ancientwarfare.structure.template.build.StructureBB;
import net.shadowmage.ancientwarfare.structure.util.ConquerHelper;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;

//TODO world capability
public class TownMap extends AWSavedData {
	private static final Cache<Zone, Set<TownEntry>> CHUNK_TOWN_ENTRIES = CacheBuilder.newBuilder().expireAfterAccess(10, TimeUnit.MINUTES).build();

	private Set<TownEntry> townEntries = new HashSet<>();
	private static final String RESERVATIONS_KEY = "capitalReservations";
	/*
	 * guaranteed capitals: squares kept free for a planned region capital, a list of their own, saved under their own key
	 * (old saves have none). Seen only while capital_regions_enabled is on, by intersectsWithTown (ordinary structures are
	 * refused inside) and getClosestTown (the town gap of ordinary town searches). Never seen by the natural spawn check
	 * (shouldPreventSpawnAtPos and its zone cache) or by getTownsIn. Off: every lookup skips them, the squares are free.
	 */
	private final List<CapitalReservation> reservations = new ArrayList<>();

	/* a reserved square (the minSize town area plus the margin, full world height) and the faction it is kept for */
	public record CapitalReservation(StructureBB box, String faction) {
		CompoundTag serializeNBT() {
			CompoundTag tag = new CompoundTag();
			tag.put("bb", box.serializeNBT());
			tag.putString("faction", faction);
			return tag;
		}

		static CapitalReservation deserializeNBT(CompoundTag tag) {
			StructureBB bb = new StructureBB(BlockPos.ZERO, BlockPos.ZERO);
			bb.deserializeNBT(tag.getCompound("bb"));
			return new CapitalReservation(bb, tag.getString("faction"));
		}
	}

	public TownMap(String name) {
		super(name);
	}

	public void setGenerated(TownEntry townEntry) {
		townEntry.setTownMap(this);
		townEntries.add(townEntry);
		CHUNK_TOWN_ENTRIES.invalidateAll(); //the natural spawn check sees the new town at once, not after the cache expires
		markDirty();
	}

	/* removes a town entry (tests) */
	public boolean removeTown(TownEntry townEntry) {
		boolean removed = townEntries.remove(townEntry);
		if (removed) {
			CHUNK_TOWN_ENTRIES.invalidateAll();
			markDirty();
		}
		return removed;
	}

	public void addReservation(CapitalReservation reservation) {
		reservations.add(reservation);
		markDirty();
	}

	public boolean removeReservation(CapitalReservation reservation) {
		boolean removed = reservations.remove(reservation);
		if (removed) {
			markDirty();
		}
		return removed;
	}

	public List<CapitalReservation> getReservations() {
		return Collections.unmodifiableList(reservations);
	}

	private static boolean reservationsSeen() {
		return AWStructureStatics.capitalRegionsEnabled;
	}

	public boolean shouldPreventSpawnAtPos(Level world, BlockPos pos) {
		for (TownEntry entry : getTownsInChunk(pos)) {
			if (entry.getBB().contains(pos) && entry.shouldPreventNaturalHostileSpawns() && !entry.getConquered()) {
				if (ConquerHelper.checkBBNotConquered(world, entry.getBB())) {
					return true;
				} else {
					entry.setConquered();
				}
			}
		}
		return false;
	}

	private Set<TownEntry> getTownsInChunk(BlockPos pos) {
		Set<TownEntry> towns;
		ChunkPos chunkPos = new ChunkPos(pos);
		BlockPos min = new BlockPos(chunkPos.x * 16, 1, chunkPos.z * 16);
		BlockPos max = new BlockPos(chunkPos.x * 16 + 15, 255, chunkPos.z * 16 + 15);
		Zone chunkZone = new Zone(min, max);
		try {
			towns = CHUNK_TOWN_ENTRIES.get(chunkZone, () -> getTownsIn(chunkZone));
		}
		catch (ExecutionException e) {
			AncientWarfareNPC.LOG.error("Error getting structure entries in chunk for hostile entity check: ", e);
			return new HashSet<>();
		}
		return towns;
	}

	private Set<TownEntry> getTownsIn(Zone zone) {
		Set<TownEntry> ret = new HashSet<>();
		for (TownEntry townEntry : townEntries) {
			if (townEntry.getBB().intersects(zone)) {
				ret.add(townEntry);
			}
		}
		return ret;
	}

	/*
	 * return the distance of the closest found town or defaultVal if no town was found closer (reserved squares count,
	 * while seen)
	 */
	public float getClosestTown(int bx, int bz, float defaultVal) {
		return Math.min(getClosestOrdinaryTown(bx, bz, defaultVal), getClosestReservation(bx, bz, defaultVal));
	}

	/*
	 * the distance (centre to centre) of the closest town of the map, reserved squares not counted, or defaultVal. While
	 * reservations are seen, a town that lies inside a reserved square is a built region capital (nothing else can be
	 * built there): it is not counted here, its reservation keeps the faction gap instead.
	 */
	public float getClosestOrdinaryTown(int bx, int bz, float defaultVal) {
		float distance = defaultVal;
		for (TownEntry townEntry : townEntries) {
			StructureBB bb = townEntry.getBB();
			if (insideReservation(bb)) {
				continue;
			}
			float d = Trig.getDistance(bx, 0, bz, bb.getCenterX(), 0, bb.getCenterZ());
			if (d < distance) {
				distance = d;
			}
		}
		return distance;
	}

	/* the box lies inside a reserved square (x and z) while reservations are seen */
	public boolean insideReservation(StructureBB bb) {
		if (reservationsSeen()) {
			for (CapitalReservation reservation : reservations) {
				StructureBB r = reservation.box();
				if (bb.min.getX() >= r.min.getX() && bb.max.getX() <= r.max.getX() && bb.min.getZ() >= r.min.getZ() && bb.max.getZ() <= r.max.getZ()) {
					return true;
				}
			}
		}
		return false;
	}

	/* the distance (centre to centre) of the closest reserved square while reservations are seen, or defaultVal */
	public float getClosestReservation(int bx, int bz, float defaultVal) {
		float distance = defaultVal;
		if (reservationsSeen()) {
			for (CapitalReservation reservation : reservations) {
				float d = Trig.getDistance(bx, 0, bz, reservation.box().getCenterX(), 0, reservation.box().getCenterZ());
				if (d < distance) {
					distance = d;
				}
			}
		}
		return distance;
	}

	/*
	 * an ordinary town of this faction (its template's territory name, empty for none) centred at bx bz keeps the
	 * faction gap to every reserved square while reservations are seen: capital_gap_same_faction from a square kept for
	 * its own faction, capital_gap_other_faction from any other (and always for a town of no faction). Centre to centre.
	 */
	public boolean keepsCapitalGap(int bx, int bz, String faction) {
		if (!reservationsSeen()) {
			return true;
		}
		for (CapitalReservation reservation : reservations) {
			int gap = !faction.isEmpty() && faction.equals(reservation.faction()) ? AWStructureStatics.capitalGapSameFaction : AWStructureStatics.capitalGapOtherFaction;
			if (Trig.getDistance(bx, 0, bz, reservation.box().getCenterX(), 0, reservation.box().getCenterZ()) < gap) {
				return false;
			}
		}
		return true;
	}

	/* the boxes of the towns of the map (reservations not included) */
	public List<StructureBB> getTownBoxes() {
		List<StructureBB> ret = new ArrayList<>();
		for (TownEntry townEntry : townEntries) {
			ret.add(townEntry.getBB());
		}
		return ret;
	}

	/* the reservations a box overlaps while reservations are seen */
	public List<CapitalReservation> reservationsIntersecting(StructureBB bb) {
		List<CapitalReservation> ret = new ArrayList<>();
		if (reservationsSeen()) {
			for (CapitalReservation reservation : reservations) {
				if (reservation.box().intersects(bb)) {
					ret.add(reservation);
				}
			}
		}
		return ret;
	}

	public boolean intersectsWithTown(StructureBB bb) {
		for (TownEntry townEntry : townEntries) {
			if (townEntry.getBB().intersects(bb)) {
				return true;
			}
		}
		if (reservationsSeen()) {
			for (CapitalReservation reservation : reservations) {
				if (reservation.box().intersects(bb)) {
					return true;
				}
			}
		}
		return false;
	}

	@Override
	public void readFromNBT(CompoundTag tag) {
		townEntries.clear();
		legacyDeserialization(tag);

		ListTag list = tag.getList("townEntries", Tag.TAG_COMPOUND);
		for (Tag nbt : list) {
			townEntries.add(TownEntry.deserializeNBT((CompoundTag) nbt).setTownMap(this));
		}
		reservations.clear();
		for (Tag nbt : tag.getList(RESERVATIONS_KEY, Tag.TAG_COMPOUND)) {
			reservations.add(CapitalReservation.deserializeNBT((CompoundTag) nbt));
		}
	}

	//TODO remove in the future
	private void legacyDeserialization(CompoundTag tag) {
		ListTag list = tag.getList("boundingBoxes", Tag.TAG_COMPOUND);
		for (int i = 0; i < list.size(); i++) {
			StructureBB bb = new StructureBB(BlockPos.ZERO, BlockPos.ZERO);
			bb.deserializeNBT(list.getCompound(i));
			townEntries.add(new TownEntry(bb, false).setTownMap(this));
		}
	}

	@Override
	public CompoundTag writeToNBT(CompoundTag tag) {
		ListTag list = new ListTag();
		for (TownEntry townEntry : townEntries) {
			list.add(townEntry.serializeNBT());
		}
		tag.put("townEntries", list);
		if (!reservations.isEmpty()) {
			ListTag reserved = new ListTag();
			reservations.forEach(reservation -> reserved.add(reservation.serializeNBT()));
			tag.put(RESERVATIONS_KEY, reserved);
		}
		return tag;
	}
}
