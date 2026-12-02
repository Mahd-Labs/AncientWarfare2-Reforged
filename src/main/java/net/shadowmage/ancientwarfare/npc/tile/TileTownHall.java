package net.shadowmage.ancientwarfare.npc.tile;

import net.shadowmage.ancientwarfare.core.util.NBTHelper;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.shadowmage.ancientwarfare.core.tile.ITickableTile;
import net.shadowmage.ancientwarfare.core.interfaces.IInteractableTile;
import net.shadowmage.ancientwarfare.core.network.NetworkHandler;
import net.shadowmage.ancientwarfare.core.tile.IBlockBreakHandler;
import net.shadowmage.ancientwarfare.core.tile.TileOwned;
import net.shadowmage.ancientwarfare.core.util.InventoryTools;
import net.shadowmage.ancientwarfare.npc.config.AWNPCStatics;
import net.shadowmage.ancientwarfare.npc.container.ContainerTownHall;
import net.shadowmage.ancientwarfare.npc.entity.NpcPlayerOwned;
import net.shadowmage.ancientwarfare.npc.item.ItemNpcSpawner;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

public class TileTownHall extends TileOwned implements IInteractableTile, ITickableTile, IBlockBreakHandler {

	public boolean alarmActive = false;

	public String name = "Unnamed"; //TODO see if naming town halls is needed for anything
	private int broadcastRange = AWNPCStatics.townMaxRange;
	private int updateDelayTicks = 0;
	private boolean isActive = true;
	private boolean isNeglected = false;

	private String oldOwner = null;

	private final List<NpcDeathEntry> deathNotices = new ArrayList<>();

	private final ItemStackHandler inventory = new ItemStackHandler(27) {
		@Override
		protected void onContentsChanged(int slot) {
			setChanged();
		}
	};

	private final List<ContainerTownHall> viewers = new ArrayList<>();

	/* the structures tab's list, cached (not saved): with the game time, claim stamp and radius it was built at */
	@Nullable
	private List<net.shadowmage.ancientwarfare.npc.gamedata.ScoutReport.Row> scoutCache;
	private long scoutAt;
	private int scoutStamp;
	private int scoutRadius;

	public TileTownHall(net.minecraft.core.BlockPos pos, net.minecraft.world.level.block.state.BlockState state) {
		this(net.shadowmage.ancientwarfare.npc.init.AWNPCBlocks.TOWN_HALL_TILE.get(), pos, state);
	}

	protected TileTownHall(net.minecraft.world.level.block.entity.BlockEntityType<?> type, net.minecraft.core.BlockPos pos, net.minecraft.world.level.block.state.BlockState state) {
		super(type, pos, state);
	}

	public ItemStackHandler getInventory() {
		return inventory;
	}

	@Override
	public void update() {
		if (level == null || level.isClientSide)
			return;

		net.shadowmage.ancientwarfare.npc.borders.TownBorders.track(this); //a set add: also catches halls whose onLoad came first
		updateDelayTicks--;
		if (updateDelayTicks <= 0 && isActive) {
			broadcast();
			updateDelayTicks = AWNPCStatics.townUpdateFreq;
		}
	}

	@Override
	public void onLoad() {
		super.onLoad();
		if (level != null && !level.isClientSide) {
			net.shadowmage.ancientwarfare.npc.borders.TownBorders.track(this);
		}
	}

	@Override
	public void setRemoved() {
		net.shadowmage.ancientwarfare.npc.borders.TownBorders.untrack(this);
		super.setRemoved();
	}

	@Override
	public void onChunkUnloaded() {
		net.shadowmage.ancientwarfare.npc.borders.TownBorders.untrack(this);
		super.onChunkUnloaded();
	}

	public void addViewer(ContainerTownHall viewer) {
		if (!viewers.contains(viewer)) {
			viewers.add(viewer);
		}
	}

	public void removeViewer(ContainerTownHall viewer) {
		while (viewers.contains(viewer)) {
			viewers.remove(viewer);
		}
	}

	/* whether the hall calls the NPCs in its area now (a capital hall: only once claimed) */
	protected boolean broadcasts() {
		return true;
	}

	private void broadcast() {
		if (!broadcasts()) {
			return;
		}
		List<NpcPlayerOwned> entities = level.getEntitiesOfClass(NpcPlayerOwned.class, getAreaBox());
		if (entities.size() > 0) {
			for (Entity entity : entities) {
				if (((NpcPlayerOwned) entity).hasCommandPermissions(getOwner())) {
					((NpcPlayerOwned) entity).handleTownHallBroadcast(worldPosition);
				}
			}
		}
	}

	public void clearDeathNotices() {
		deathNotices.clear();
		informViewers();
	}

	public void informViewers() {
		for (ContainerTownHall cth : viewers) {
			cth.onTownHallDeathListUpdated();
		}
	}

	public void handleNpcDeath(NpcPlayerOwned npc, DamageSource source) {
		boolean canRes = true;//TODO set canRes  based on distance from town-hall?
		NpcDeathEntry entry = new NpcDeathEntry(npc, source, canRes);
		deathNotices.add(entry);
		informViewers();
	}

	@Override
	public void readFromNBT(CompoundTag tag) {
		super.readFromNBT(tag);
		NBTHelper.deserializeHandler(inventory, tag.getCompound("inventory"));
		ListTag entryList = tag.getList("deathNotices", Tag.TAG_COMPOUND);
		NpcDeathEntry entry;
		for (int i = 0; i < entryList.size(); i++) {
			entry = new NpcDeathEntry(entryList.getCompound(i));
			deathNotices.add(entry);
		}
		if (tag.contains("name"))
			name = tag.getString("name");
		if (tag.contains("range"))
			broadcastRange = Math.max(0, Math.min(maxSavedRange(), tag.getInt("range"))); //kept as saved, also above the owner's reach (only stepped down), up to the hard ceiling
		if (tag.contains("alarmActive"))
			alarmActive = (tag.getBoolean("alarmActive"));
		if (tag.contains("isActive"))
			isActive = (tag.getBoolean("isActive"));
		if (tag.contains("isNeglected"))
			isNeglected = (tag.getBoolean("isNeglected"));
		if (tag.contains("oldOwner"))
			oldOwner = (tag.getString("oldOwner"));
	}

	@Override
	public void writeToNBT(CompoundTag tag) {
		super.writeToNBT(tag);
		tag.put("inventory", NBTHelper.serializeHandler(inventory));
		ListTag entryList = new ListTag();
		for (NpcDeathEntry entry : deathNotices) {
			entryList.add(entry.writeToNBT(new CompoundTag()));
		}
		tag.put("deathNotices", entryList);
		tag.putString("name", name);
		tag.putInt("range", broadcastRange);
		tag.putBoolean("alarmActive", alarmActive);
		tag.putBoolean("isActive", isActive);
		tag.putBoolean("isNeglected", isNeglected);
		if (oldOwner != null)
			tag.putString("oldOwner", oldOwner);
	}

	@Override
	public void onBlockBroken(BlockState state) {
		InventoryTools.dropItemsInWorld(level, inventory, worldPosition);
	}

	public static class NpcDeathEntry {
		public ItemStack stackToSpawn;
		public String npcType;
		public String npcName;
		public String deathCause;
		public boolean resurrected;
		public boolean canRes;
		public boolean beingResurrected;
		public int[] pos;

		public NpcDeathEntry(CompoundTag tag) {
			readFromNBT(tag);
		}

		public NpcDeathEntry(NpcPlayerOwned npc, DamageSource source, boolean canRes) {
			this.stackToSpawn = ItemNpcSpawner.getSpawnerItemForNpc(npc);
			this.npcType = npc.getNpcFullType();
			this.npcName = npc.hasCustomName() ? npc.getCustomName().getString() : "";
			this.deathCause = source.getMsgId();
			this.canRes = canRes;
			this.pos = new int[] {Mth.floor(npc.getX()), Mth.floor(npc.getY()), Mth.floor(npc.getZ())};
		}

		public final void readFromNBT(CompoundTag tag) {
			stackToSpawn = NBTHelper.readItemStack(tag.getCompound("spawnerStack"));
			npcType = tag.getString("npcType");
			npcName = tag.getString("npcName");
			deathCause = tag.getString("deathCause");
			resurrected = tag.getBoolean("resurrected");
			canRes = tag.getBoolean("canRes");
			pos = tag.getIntArray("pos");
		}

		public CompoundTag writeToNBT(CompoundTag tag) {
			tag.put("spawnerStack", NBTHelper.writeItemStack(stackToSpawn, new CompoundTag()));
			tag.putString("npcType", npcType);
			tag.putString("npcName", npcName);
			tag.putString("deathCause", deathCause);
			tag.putBoolean("resurrected", resurrected);
			tag.putBoolean("canRes", canRes);
			tag.putIntArray("pos", pos);
			return tag;
		}
	}

	@Override
	public boolean onBlockClicked(Player player, InteractionHand hand) {
		if (!player.level().isClientSide && isOwner(player)) {
			NetworkHandler.INSTANCE.openGui(player, NetworkHandler.GUI_NPC_TOWN_HALL, worldPosition);
		}
		return true;
	}

	/* server: the structures tab's rows, rebuilt after 30 s, after a claim in this dimension, or when the radius changed */
	public List<net.shadowmage.ancientwarfare.npc.gamedata.ScoutReport.Row> scoutRows() {
		long now = level.getGameTime();
		int stamp = net.shadowmage.ancientwarfare.npc.gamedata.ScoutReport.claimStamp(level);
		int radius = AWNPCStatics.scoutReportRadius;
		if (scoutCache == null || stamp != scoutStamp || radius != scoutRadius || now < scoutAt
				|| now - scoutAt >= net.shadowmage.ancientwarfare.npc.gamedata.ScoutReport.CACHE_TICKS) {
			scoutCache = net.shadowmage.ancientwarfare.npc.gamedata.ScoutReport.build(level, worldPosition);
			scoutAt = now;
			scoutStamp = stamp;
			scoutRadius = radius;
		}
		return scoutCache;
	}

	public List<NpcDeathEntry> getDeathList() {
		return deathNotices;
	}

	public int getRange() {
		return broadcastRange;
	}

	/* the hall's area as a box: x and z +- range, y +- range / 2 (the box it calls its NPCs in) */
	public AABB getAreaBox() {
		return new AABB(worldPosition.getX() - broadcastRange, worldPosition.getY() - broadcastRange / 2, worldPosition.getZ() - broadcastRange, worldPosition.getX() + broadcastRange + 1, worldPosition.getY() + broadcastRange / 2 + 1, worldPosition.getZ() + broadcastRange + 1);
	}

	/* a block inside the hall's area (y: range / 2, integer division) */
	public boolean inArea(net.minecraft.core.BlockPos p) {
		int r = broadcastRange;
		return Math.abs(p.getX() - worldPosition.getX()) <= r && Math.abs(p.getZ() - worldPosition.getZ()) <= r && Math.abs(p.getY() - worldPosition.getY()) <= r / 2;
	}

	/* an entity's position inside the hall's area (y: range / 2 as a double) */
	public boolean inArea(double x, double y, double z) {
		int r = broadcastRange;
		return Math.abs(x - worldPosition.getX()) <= r && Math.abs(z - worldPosition.getZ()) <= r && Math.abs(y - worldPosition.getY()) <= r / 2D;
	}

	/* client side: the range the server stored, as it is (no cap from the client's config) */
	public void setRangeFromServer(int val) {
		broadcastRange = val;
	}

	/* the server's town_hall_max_range: the reach every town hall has */
	public static int getMaxRange() {
		return AWNPCStatics.townMaxRange;
	}

	/*
	 * The hard ceiling for a range read from a save or an item: the highest of town_hall_max_range, town_reach_max,
	 * no_conquest_reach and 1000, so old saved values up to 1000 load as they were and a forged value does not.
	 */
	public static int maxSavedRange() {
		return Math.max(Math.max(AWNPCStatics.townMaxRange, AWNPCStatics.townReachMax), Math.max(AWNPCStatics.noConquestReach, 1000));
	}

	/* server: the highest range this hall may be set to, its owner's reach (PopulationCap.reachFor) */
	public int reachLimit() {
		java.util.UUID id = getOwner() == null ? new java.util.UUID(0, 0) : getOwner().getUUID();
		return net.shadowmage.ancientwarfare.npc.gamedata.PopulationCap.reachFor(level, id);
	}

	/*
	 * Server side: the range asked for, capped by the owner's reach. A hall already above the reach (an older world, a
	 * lowered config, fewer conquests) keeps its range and can only be stepped down. The reach is server config the
	 * client never applies (on a 1.0.0 server a maximum of 1000 was cut back to the client's own 100); the client gets
	 * the stored value through setRangeFromServer.
	 */
	public void setRange(int val) {
		val = Math.max(0, val); //note 10: no negative range
		int limit = level == null ? AWNPCStatics.townMaxRange : reachLimit();
		broadcastRange = Math.min(val, Math.max(limit, broadcastRange));
	}

}
