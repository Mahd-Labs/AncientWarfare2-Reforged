package net.shadowmage.ancientwarfare.automation.container;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.shadowmage.ancientwarfare.automation.tile.worksite.TileWorksiteBoundedInventory;
import net.shadowmage.ancientwarfare.core.container.ContainerTileBase;
import net.shadowmage.ancientwarfare.npc.entity.NpcWorker;

import java.util.ArrayList;
import java.util.List;

/*
 * The workers assigned to this worksite (baton or pointer),
 * with name, job, level and tier, and an x to un-assign. The list is built on the server when the screen opens and after
 * each change: one pass over the level's loaded entities, on open only. Workers in unloaded chunks are not listed.
 */
public class ContainerWorksiteWorkers extends ContainerTileBase<TileWorksiteBoundedInventory> {
	public static final class Entry {
		public final int entityId;
		public final String customName;
		public final String typeKey;
		public final int level;
		public final int tier;
		public final String npcType;
		public final String npcSubType;
		/* the server would take this viewer's un-assign: its owner or the owner's team (a friend may open the block) */
		public final boolean mayUnassign;
		/* works here without an assignment (it chose the site itself) */
		public final boolean auto;

		Entry(CompoundTag tag) {
			entityId = tag.getInt("id");
			customName = tag.getString("custom");
			typeKey = tag.getString("type");
			level = tag.getInt("level");
			tier = tag.getInt("tier");
			npcType = tag.getString("npcType");
			npcSubType = tag.getString("npcSubType");
			mayUnassign = tag.getBoolean("may");
			auto = tag.getBoolean("auto");
		}
	}

	/* client: the list from the server: the workers assigned here */
	public final List<Entry> workers = new ArrayList<>();
	/* client: unassigned workers that chose this site themselves (listed under their own heading, nothing to un-assign) */
	public final List<Entry> autoWorkers = new ArrayList<>();

	public ContainerWorksiteWorkers(Player player, int x, int y, int z) {
		super(player, x, y, z);
	}

	public static List<NpcWorker> findAssigned(ServerLevel level, BlockPos site) {
		List<NpcWorker> found = new ArrayList<>();
		for (Entity e : level.getAllEntities()) {
			if (e instanceof NpcWorker worker && site.equals(worker.getAssignedWorksite())) {
				found.add(worker);
			}
		}
		return found;
	}

	/* workers with no assigned site that picked this one themselves (NpcWorker.autoWorkTarget) */
	public static List<NpcWorker> findSelfChosen(ServerLevel level, BlockPos site) {
		List<NpcWorker> found = new ArrayList<>();
		for (Entity e : level.getAllEntities()) {
			if (e instanceof NpcWorker worker && worker.getAssignedWorksite() == null && site.equals(worker.autoWorkTarget)) {
				found.add(worker);
			}
		}
		return found;
	}

	@Override
	public void sendInitData() {
		if (!(player.level() instanceof ServerLevel level)) {
			return;
		}
		CompoundTag data = new CompoundTag();
		data.put("workers", listFor(level));
		sendDataToClient(data);
	}

	/* the list this viewer is sent: one entry per assigned worker, then the self-chosen ones ("auto") */
	public ListTag listFor(ServerLevel level) {
		ListTag list = new ListTag();
		List<NpcWorker> assigned = findAssigned(level, tileEntity.getBlockPos());
		List<NpcWorker> all = new ArrayList<>(assigned);
		all.addAll(findSelfChosen(level, tileEntity.getBlockPos()));
		for (NpcWorker worker : all) {
			CompoundTag tag = new CompoundTag();
			tag.putBoolean("auto", !assigned.contains(worker));
			tag.putInt("id", worker.getId());
			tag.putString("custom", worker.hasCustomName() && worker.getCustomName() != null ? worker.getCustomName().getString() : "");
			tag.putString("type", "entity.ancientwarfarenpc." + worker.getNpcFullType() + ".name");
			tag.putInt("level", worker.getLevelingStats().getLevel());
			tag.putInt("tier", worker.getTier());
			tag.putString("npcType", worker.getNpcType());
			tag.putString("npcSubType", worker.getNpcSubType());
			tag.putBoolean("may", worker.hasCommandPermissions(player.getUUID(), player.getName().getString()));
			list.add(tag);
		}
		return list;
	}

	@Override
	public void handlePacketData(CompoundTag tag) {
		if (player.level().isClientSide) {
			if (tag.contains("workers")) {
				workers.clear();
				autoWorkers.clear();
				ListTag list = tag.getList("workers", Tag.TAG_COMPOUND);
				for (int i = 0; i < list.size(); i++) {
					Entry entry = new Entry(list.getCompound(i));
					(entry.auto ? autoWorkers : workers).add(entry);
				}
				refreshGui();
			}
			return;
		}
		if (tag.contains("unassign")) {
			Entity e = player.level().getEntity(tag.getInt("unassign"));
			if (e instanceof NpcWorker worker && tileEntity.getBlockPos().equals(worker.getAssignedWorksite()) && worker.hasCommandPermissions(player.getUUID(), player.getName().getString())) {
				worker.clearAssignedWorksite();
			}
			sendInitData();
		}
		if (tag.contains("closeGUI")) {
			tileEntity.onBlockClicked(player, null);//back to the worksite's own screen
		}
	}

	public void unassign(int entityId) {
		CompoundTag tag = new CompoundTag();
		tag.putInt("unassign", entityId);
		sendDataToServer(tag);
	}

	public void close() {
		CompoundTag tag = new CompoundTag();
		tag.putBoolean("closeGUI", true);
		sendDataToServer(tag);
	}
}
