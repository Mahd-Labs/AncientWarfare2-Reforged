package net.shadowmage.ancientwarfare.automation.container;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.SlotItemHandler;
import net.shadowmage.ancientwarfare.automation.tile.worksite.TileWorksiteBoundedInventory;
import net.shadowmage.ancientwarfare.core.container.ContainerTileBase;

public class ContainerWorksiteBase<T extends TileWorksiteBoundedInventory> extends ContainerTileBase<T> {
	public int guiHeight, topLabel, frontLabel, bottomLabel, rearLabel, leftLabel, rightLabel, playerLabel;
	private int tileEntitySlots = 0;
	protected static final int LABEL_GAP = 12;
	/* the worksite's status line; client: last received, server: last sent */
	public net.shadowmage.ancientwarfare.automation.tile.worksite.WorksiteStatus status = net.shadowmage.ancientwarfare.automation.tile.worksite.WorksiteStatus.NONE;
	@javax.annotation.Nullable
	private net.shadowmage.ancientwarfare.automation.tile.worksite.WorksiteStatus sentStatus;
	/* what is skipped because another mod's code threw; client: last received, server: last sent */
	@javax.annotation.Nullable
	public net.shadowmage.ancientwarfare.automation.tile.worksite.ForeignBlockGuard.Notice notice;
	private boolean noticeSent;

	public ContainerWorksiteBase(Player player, int x, int y, int z) {
		this(player, x, y, z, 8, 8 + LABEL_GAP);
	}

	/* mainX, mainY: where the main grid (the output) starts; the relaid screens put it elsewhere */
	protected ContainerWorksiteBase(Player player, int x, int y, int z, int mainX, int mainY) {
		super(player, x, y, z);
		topLabel = mainY - LABEL_GAP;
		addSlots(tileEntity.mainInventory, mainX, mainY);
	}

	/* the worksites whose screens have icon tabs: the farms (crop, tree, fruit), the fish and animal farms, the quarry */
	public static boolean hasTabs(net.minecraft.world.level.block.entity.BlockEntity tile) {
		return tile instanceof net.shadowmage.ancientwarfare.automation.tile.worksite.TileWorksiteFarm
				|| tile instanceof net.shadowmage.ancientwarfare.automation.tile.worksite.WorkSiteFishFarm
				|| tile instanceof net.shadowmage.ancientwarfare.automation.tile.worksite.WorkSiteAnimalFarm
				|| tile instanceof net.shadowmage.ancientwarfare.automation.tile.worksite.WorkSiteQuarry;
	}

	/* client: the workers assigned here (the Workers tab's name), -1 when not sent */
	public int workerCount = -1;

	@Override
	public void sendInitData() {
		super.sendInitData();
		detectAndSendChanges(); //the status line from the first frame
		if (hasTabs(tileEntity) && player.level() instanceof net.minecraft.server.level.ServerLevel level) {
			//one pass over the loaded entities, on open only (as the Workers screen does)
			net.minecraft.nbt.CompoundTag tag = new net.minecraft.nbt.CompoundTag();
			tag.putInt("workerCount", ContainerWorksiteWorkers.findAssigned(level, tileEntity.getBlockPos()).size());
			sendDataToClient(tag);
		}
	}

	@Override
	public void detectAndSendChanges() {
		super.detectAndSendChanges();
		if (player.level().isClientSide) {
			return;
		}
		net.shadowmage.ancientwarfare.automation.tile.worksite.ForeignBlockGuard.Notice now = tileEntity.getForeignNotice();
		if (tileEntity.getStatusForDisplay() != sentStatus || !noticeSent || !java.util.Objects.equals(now, notice)) {
			sentStatus = tileEntity.getStatusForDisplay();
			notice = now;
			noticeSent = true;
			net.minecraft.nbt.CompoundTag tag = new net.minecraft.nbt.CompoundTag();
			tag.putInt("worksiteStatus", sentStatus.ordinal());
			if (now != null) {
				tag.putInt("skipCount", now.count());
				tag.putInt("skipKind", now.kind().ordinal());
				tag.putString("skipId", now.id());
			}
			sendDataToClient(tag);
		}
	}

	@Override
	public void handlePacketData(net.minecraft.nbt.CompoundTag tag) {
		super.handlePacketData(tag);
		if (player.level().isClientSide && tag.contains("workerCount")) {
			workerCount = tag.getInt("workerCount");
		}
		if (player.level().isClientSide && tag.contains("worksiteStatus")) {
			status = net.shadowmage.ancientwarfare.automation.tile.worksite.WorksiteStatus.byOrdinal(tag.getInt("worksiteStatus"));
			net.shadowmage.ancientwarfare.automation.tile.worksite.ForeignBlockGuard.Kind[] kinds = net.shadowmage.ancientwarfare.automation.tile.worksite.ForeignBlockGuard.Kind.values();
			int kind = tag.getInt("skipKind");
			notice = tag.contains("skipId") && kind >= 0 && kind < kinds.length
					? new net.shadowmage.ancientwarfare.automation.tile.worksite.ForeignBlockGuard.Notice(tag.getInt("skipCount"), kinds[kind], tag.getString("skipId")) : null;
			refreshGui();
		}
	}

	protected int addSlots(IItemHandler inventory, int xPosStart, int yPosStart) {
		int x1, y1, xPos, yPos;
		int maxY = 0;
		for (int i = 0, slotNum = 0; i < inventory.getSlots(); i++, slotNum++) {
			x1 = i % 9;
			y1 = i / 9;
			xPos = xPosStart + x1 * 18;
			yPos = yPosStart + y1 * 18;
			if (yPos + 18 > maxY) {
				maxY = yPos + 18;
			}
			SlotItemHandler slot = new SlotItemHandler(inventory, slotNum, xPos, yPos);
			addSlotToContainer(slot);
			tileEntitySlots++;
		}
		return maxY;
	}

	/*
	 * @return should always return null for normal implementation, not sure wtf the rest of the code is about
	 */
	@Override
	public ItemStack transferStackInSlot(Player par1EntityPlayer, int slotClickedIndex) {
		Slot slot = this.getSlot(slotClickedIndex);
		if (slot == null || !slot.hasItem()) {
			return ItemStack.EMPTY;
		}

		ItemStack stackFromSlot = slot.getItem();
		if (slotClickedIndex < tileEntitySlots) {
			this.moveItemStackTo(stackFromSlot, tileEntitySlots, tileEntitySlots + playerSlots, false);
		} else {
			//from the player: into the worksite's input slots only (seeds, bone meal, food, tools ...), never into its
			//output, the first block of slots. With the inputs full the item stays with the player; it went into the
			//output before, where it looked as if the farm had refused it
			this.moveItemStackTo(stackFromSlot, tileEntity.mainInventory.getSlots(), tileEntitySlots, true);
		}
		if (stackFromSlot.getCount() == 0) {
			slot.set(ItemStack.EMPTY);
		} else {
			slot.setChanged();
		}
		return ItemStack.EMPTY;
	}

}
