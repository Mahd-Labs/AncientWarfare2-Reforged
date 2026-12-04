package net.shadowmage.ancientwarfare.structure.gamedata;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.shadowmage.ancientwarfare.structure.template.StructureTemplate;
import net.shadowmage.ancientwarfare.structure.template.build.StructureBB;

public class StructureEntry {
	public String name;
	private int value;
	public final StructureBB bb;
	private BlockPos protectionFlagPos = BlockPos.ZERO;
	private boolean hasProtectionFlag = false;
	private boolean isConquered = false;
	private boolean preventNaturalHostileSpawns = false;
	private int cx;
	private int cz;
	private StructureMap structureMap = null;
	/* a capital town: its hall's position and who claimed it (null = no hall placed yet / unclaimed) */
	@javax.annotation.Nullable
	private BlockPos capitalHallPos;
	@javax.annotation.Nullable
	private java.util.UUID capitalOwner;
	private String capitalOwnerName = "";
	/*
	 * every protection flag of the structure seen so far, with its last known claim (Owner.EMPTY = unclaimed). A flag is
	 * added when its tile loads or is placed, updated when claimed and dropped when its block goes, and it stays while
	 * its chunk is unloaded. Older worlds have none and fill it as their flags load.
	 */
	private final java.util.Map<BlockPos, net.shadowmage.ancientwarfare.core.owner.Owner> flags = new java.util.LinkedHashMap<>();

	public java.util.Collection<net.shadowmage.ancientwarfare.core.owner.Owner> getFlagOwners() {
		return java.util.Collections.unmodifiableCollection(flags.values());
	}

	public boolean hasFlagRecord() {
		return !flags.isEmpty();
	}

	/* true when the record changed */
	public boolean recordFlag(BlockPos pos, net.shadowmage.ancientwarfare.core.owner.Owner owner) {
		net.shadowmage.ancientwarfare.core.owner.Owner old = flags.put(pos.immutable(), owner);
		boolean changed = old == null || !sameOwner(old, owner);
		if (changed) {
			markStructureMapDirty();
		}
		return changed;
	}

	/* true when the record changed */
	public boolean forgetFlag(BlockPos pos) {
		boolean changed = flags.remove(pos) != null;
		if (changed) {
			markStructureMapDirty();
		}
		return changed;
	}

	private static boolean sameOwner(net.shadowmage.ancientwarfare.core.owner.Owner a, net.shadowmage.ancientwarfare.core.owner.Owner b) {
		return a.serializeToNBT(new CompoundTag()).equals(b.serializeToNBT(new CompoundTag()));
	}

	@javax.annotation.Nullable
	public BlockPos getCapitalHallPos() {
		return capitalHallPos;
	}

	public void setCapitalHallPos(@javax.annotation.Nullable BlockPos pos) {
		capitalHallPos = pos == null ? null : pos.immutable();
		markStructureMapDirty();
	}

	@javax.annotation.Nullable
	public java.util.UUID getCapitalOwner() {
		return capitalOwner;
	}

	public String getCapitalOwnerName() {
		return capitalOwnerName;
	}

	public void setCapitalOwner(java.util.UUID owner, String name) {
		capitalOwner = owner;
		capitalOwnerName = name == null ? "" : name;
		markStructureMapDirty();
	}

	public void setProtectionFlagPos(BlockPos protectionFlagPos) {
		this.protectionFlagPos = protectionFlagPos;
		hasProtectionFlag = true;
		markStructureMapDirty();
	}

	public void setStructureMap(StructureMap structureMap) {
		this.structureMap = structureMap;
	}

	public void setConquered() {
		isConquered = true;
		preventNaturalHostileSpawns = false;
		markStructureMapDirty();
	}

	private void markStructureMapDirty() {
		if (structureMap != null) {
			structureMap.setDirty();
		}
	}

	public StructureEntry(int x, int y, int z, Direction face, StructureTemplate template) {
		name = template.name;
		bb = new StructureBB(new BlockPos(x, y, z), face, template.getSize(), template.getOffset());
		cx = x >> 4;
		cz = z >> 4;
		value = template.getValidationSettings().getClusterValue();
		preventNaturalHostileSpawns = template.getValidationSettings().shouldPreventHostileSpawns();
	}

	public StructureEntry(StructureBB bb, String name, int value, int cx, int cz) {
		this.name = name;
		this.bb = bb;
		this.value = value;
		this.cx = cx;
		this.cz = cz;
	}

	public StructureEntry() {
		bb = new StructureBB(BlockPos.ZERO, BlockPos.ZERO);
	}//NBT constructor

	public void writeToNBT(CompoundTag tag) {
		tag.putString("name", name);
		tag.putInt("value", value);
		tag.putIntArray("bb", new int[] {bb.min.getX(), bb.min.getY(), bb.min.getZ(), bb.max.getX(), bb.max.getY(), bb.max.getZ()});
		tag.putLong("protectionFlagPos", protectionFlagPos.asLong());
		tag.putInt("cx", cx);
		tag.putInt("cz", cz);
		tag.putBoolean("preventHostile", preventNaturalHostileSpawns);
		tag.putBoolean("conquered", isConquered);
		if (capitalHallPos != null) {
			tag.putLong("capitalHallPos", capitalHallPos.asLong());
		}
		if (capitalOwner != null) {
			tag.putUUID("capitalOwner", capitalOwner);
			tag.putString("capitalOwnerName", capitalOwnerName);
		}
		if (!flags.isEmpty()) {
			net.minecraft.nbt.ListTag list = new net.minecraft.nbt.ListTag();
			flags.forEach((pos, owner) -> {
				CompoundTag f = new CompoundTag();
				f.putLong("pos", pos.asLong());
				if (owner != net.shadowmage.ancientwarfare.core.owner.Owner.EMPTY) {
					f.put("owner", owner.serializeToNBT(new CompoundTag()));
				}
				list.add(f);
			});
			tag.put("flags", list);
		}
	}

	public void readFromNBT(CompoundTag tag) {
		name = tag.getString("name");
		value = tag.getInt("value");
		int[] datas = tag.getIntArray("bb");
		if (datas.length >= 6) {
			bb.min = new BlockPos(datas[0], datas[1], datas[2]);
			bb.max = new BlockPos(datas[3], datas[4], datas[5]);
		}
		protectionFlagPos = BlockPos.of(tag.getLong("protectionFlagPos"));
		cx = tag.getInt("cx");
		cz = tag.getInt("cz");
		preventNaturalHostileSpawns = tag.getBoolean("preventHostile");
		isConquered = tag.getBoolean("conquered"); //missing (older worlds) = not conquered
		capitalHallPos = tag.contains("capitalHallPos") ? BlockPos.of(tag.getLong("capitalHallPos")) : null; //missing = no hall yet
		capitalOwner = tag.hasUUID("capitalOwner") ? tag.getUUID("capitalOwner") : null; //missing = unclaimed
		capitalOwnerName = tag.getString("capitalOwnerName");
		flags.clear(); //missing (older worlds) = none yet, the flags add themselves as their chunks load
		for (net.minecraft.nbt.Tag t : tag.getList("flags", net.minecraft.nbt.Tag.TAG_COMPOUND)) {
			CompoundTag f = (CompoundTag) t;
			flags.put(BlockPos.of(f.getLong("pos")), f.contains("owner") ? net.shadowmage.ancientwarfare.core.owner.Owner.deserializeFromNBT(f.getCompound("owner"))
					: net.shadowmage.ancientwarfare.core.owner.Owner.EMPTY);
		}
	}

	public String getName() {
		return name;
	}

	public int getValue() {
		return value;
	}

	public StructureBB getBB() {
		return bb;
	}

	public BlockPos getProtectionFlagPos() {
		return protectionFlagPos;
	}

	public int getChunkZ() {
		return cz;
	}

	public int getChunkX() {
		return cx;
	}

	public boolean shouldPreventNaturalHostileSpawns() {
		return preventNaturalHostileSpawns;
	}

	public boolean hasProtectionFlag() {
		return hasProtectionFlag;
	}

	public boolean getConquered() {
		return isConquered;
	}
}
