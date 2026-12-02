package net.shadowmage.ancientwarfare.npc.tile;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.shadowmage.ancientwarfare.core.network.NetworkHandler;
import net.shadowmage.ancientwarfare.core.owner.Owner;
import net.shadowmage.ancientwarfare.npc.init.AWNPCBlocks;

/*
 * The town hall of a faction capital. Its area is the whole town (the town's box, stored when the hall is placed), not
 * a range around the hall. Nobody owns it until it is claimed: then it serves the claimer's side as a town hall, and
 * everyone else sees a read-only Capital screen.
 */
public class TileCapitalHall extends TileTownHall {
	/* the town's template name, e.g. EmpireWalledCity; empty until the hall is placed for a town */
	private String capitalTown = "";
	/* the town's box, inclusive block corners (the hall itself until a town is set) */
	private BlockPos areaMin;
	private BlockPos areaMax;
	/* the y band the borders box is drawn in (the town's ground band, stretched to hold the hall); the area's y by default */
	private int borderLoY;
	private int borderHiY;
	/* the game time of the last claim press that was looked at (not saved): presses closer than 40 ticks are turned away */
	public long lastClaimTry = Long.MIN_VALUE / 2;
	//recruiting: the last warehouse lookup per player (game time and the warehouse found, null for none); not saved
	public final java.util.Map<java.util.UUID, net.shadowmage.ancientwarfare.npc.gamedata.CapitalRecruit.Lookup> recruitLookups = new java.util.HashMap<>();
	//GameTest hook: chunk columns this hall's warehouse searches have looked at; not saved
	public int recruitChunkLookups;

	public TileCapitalHall(BlockPos pos, BlockState state) {
		super(AWNPCBlocks.CAPITAL_HALL_TILE.get(), pos, state);
		areaMin = pos.immutable();
		areaMax = pos.immutable();
		borderLoY = pos.getY();
		borderHiY = pos.getY();
	}

	public String getCapitalTown() {
		return capitalTown;
	}

	public BlockPos getAreaMin() {
		return areaMin;
	}

	public BlockPos getAreaMax() {
		return areaMax;
	}

	/* set by whoever places the hall for a town: the template name and the town's box (inclusive block corners) */
	public void setCapital(String town, BlockPos min, BlockPos max) {
		capitalTown = town == null ? "" : town;
		setArea(min, max);
		setChanged();
	}

	/*
	 * the y band of the borders box (the area itself may run the world's whole height; a box from floor to sky shows
	 * no top or bottom): set after setCapital, which resets it to the area's y
	 */
	public void setBorderBand(int loY, int hiY) {
		borderLoY = Math.min(loY, hiY);
		borderHiY = Math.max(loY, hiY);
		setChanged();
	}

	/* the borders box: the area's x and z, the border band's y */
	public BlockPos getBorderMin() {
		return new BlockPos(areaMin.getX(), borderLoY, areaMin.getZ());
	}

	public BlockPos getBorderMax() {
		return new BlockPos(areaMax.getX(), borderHiY, areaMax.getZ());
	}

	/* a town is at most this many blocks along each axis: a larger saved box is cut to it (from its low corner) */
	public static final int MAX_SIDE = 1024;

	private void setArea(BlockPos a, BlockPos b) {
		BlockPos lo = new BlockPos(Math.min(a.getX(), b.getX()), Math.min(a.getY(), b.getY()), Math.min(a.getZ(), b.getZ()));
		BlockPos hi = new BlockPos(Math.max(a.getX(), b.getX()), Math.max(a.getY(), b.getY()), Math.max(a.getZ(), b.getZ()));
		areaMin = lo;
		areaMax = new BlockPos(Math.min(hi.getX(), lo.getX() + MAX_SIDE - 1), Math.min(hi.getY(), lo.getY() + MAX_SIDE - 1), Math.min(hi.getZ(), lo.getZ() + MAX_SIDE - 1));
		borderLoY = areaMin.getY();
		borderHiY = areaMax.getY();
	}

	public boolean isClaimed() {
		return getOwner() != null && getOwner() != Owner.EMPTY;
	}

	@Override
	protected boolean broadcasts() {
		return isClaimed();
	}

	@Override
	public AABB getAreaBox() {
		return new AABB(areaMin.getX(), areaMin.getY(), areaMin.getZ(), areaMax.getX() + 1, areaMax.getY() + 1, areaMax.getZ() + 1);
	}

	@Override
	public boolean inArea(BlockPos p) {
		return p.getX() >= areaMin.getX() && p.getX() <= areaMax.getX() && p.getY() >= areaMin.getY() && p.getY() <= areaMax.getY()
				&& p.getZ() >= areaMin.getZ() && p.getZ() <= areaMax.getZ();
	}

	@Override
	public boolean inArea(double x, double y, double z) {
		return x >= areaMin.getX() && x < areaMax.getX() + 1 && y >= areaMin.getY() && y < areaMax.getY() + 1 && z >= areaMin.getZ() && z < areaMax.getZ() + 1;
	}

	/* the area is the town: a range asked for is ignored */
	@Override
	public void setRange(int val) {
	}

	/* the screen this player gets: the town hall screen for the claimer's side, the Capital view for everyone else */
	public int guiFor(Player player) {
		return isClaimed() && isOwner(player) ? NetworkHandler.GUI_NPC_TOWN_HALL : NetworkHandler.GUI_NPC_CAPITAL_VIEW;
	}

	@Override
	public boolean onBlockClicked(Player player, InteractionHand hand) {
		if (!player.level().isClientSide) {
			NetworkHandler.INSTANCE.openGui(player, guiFor(player), worldPosition);
		}
		return true;
	}

	@Override
	public void readFromNBT(CompoundTag tag) {
		super.readFromNBT(tag);
		capitalTown = tag.getString("capitalTown");
		if (tag.contains("areaMin") && tag.contains("areaMax")) {
			setArea(BlockPos.of(tag.getLong("areaMin")), BlockPos.of(tag.getLong("areaMax")));
		}
		if (tag.contains("borderLoY") && tag.contains("borderHiY")) {
			borderLoY = tag.getInt("borderLoY");
			borderHiY = tag.getInt("borderHiY");
		}
	}

	@Override
	public void writeToNBT(CompoundTag tag) {
		super.writeToNBT(tag);
		tag.putString("capitalTown", capitalTown);
		tag.putLong("areaMin", areaMin.asLong());
		tag.putLong("areaMax", areaMax.asLong());
		tag.putInt("borderLoY", borderLoY);
		tag.putInt("borderHiY", borderHiY);
	}
}
