package net.shadowmage.ancientwarfare.automation.container;

import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.SlotItemHandler;
import com.google.common.collect.Lists;
import net.shadowmage.ancientwarfare.automation.gamedata.MailboxData;
import net.shadowmage.ancientwarfare.automation.tile.TileMailbox;
import net.shadowmage.ancientwarfare.core.block.BlockRotationHandler;
import net.shadowmage.ancientwarfare.core.block.BlockRotationHandler.RelativeSide;
import net.shadowmage.ancientwarfare.core.container.ContainerRefusedException;
import net.shadowmage.ancientwarfare.core.container.ContainerTileBase;
import net.shadowmage.ancientwarfare.core.gamedata.AWGameData;
import org.apache.commons.lang3.StringUtils;

import javax.annotation.Nonnull;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

public class ContainerMailbox extends ContainerTileBase<TileMailbox> {

	public int guiHeight;
	/*
	 * synched stats
	 */
	public String targetName;
	public String mailboxName;
	public boolean autoExport;
	public boolean privateBox;
	/* whether this player may press the Private switch (the owner and operators), set by the server when the screen opens */
	public boolean privateSwitchAllowed = true;
	public List<String> publicBoxNames = Lists.newArrayList();
	public List<String> privateBoxNames = Lists.newArrayList();
	public List<Direction> sendSides = Lists.newArrayList();
	public List<Direction> receivedSides = Lists.newArrayList();

	public ContainerMailbox(Player player, int x, int y, int z) {
		super(player, x, y, z);

		//the dark set's crop farm frame (192 x 240): received at y 42, send at y 94, the player's inventory at 138
		for (int i = 0; i < 18; i++) {
			addSlotToContainer(new SlotItemHandler(tileEntity.receivedInventory, i, 16 + (i % 9) * 18, 42 + (i / 9) * 18) {
				@Override
				public boolean mayPlace(ItemStack stack) {
					return false;
				}
			});
		}
		for (int i = 0; i < 18; i++) {
			addSlotToContainer(new SlotItemHandler(tileEntity.sendInventory, i, 16 + (i % 9) * 18, 94 + (i / 9) * 18));
		}
		addPlayerSlots(16, 138, 4);
		guiHeight = 240;

		if (!player.level().isClientSide) {
			//the server builds no container of a private box for a player who may not open it, whatever asked for it
			if (!tileEntity.mayOpen(player)) {
				throw new ContainerRefusedException("private mailbox at " + tileEntity.getBlockPos().toShortString());
			}
			MailboxData data = AWGameData.INSTANCE.getData(player.level(), MailboxData.class);
			publicBoxNames.addAll(data.getPublicBoxNames());
			privateBoxNames.addAll(data.getPrivateBoxNames(tileEntity.getOwner().getName()));
			privateBox = tileEntity.isPrivateBox();
			privateSwitchAllowed = tileEntity.maySwitchPrivate(player);
			autoExport = tileEntity.isAutoExport();
			mailboxName = tileEntity.getMailboxName();
			targetName = tileEntity.getTargetName();
			sendSides = new ArrayList<>(tileEntity.sendSides);
			receivedSides = new ArrayList<>(tileEntity.receivedSides);
		}
	}

	@Override
	public void sendInitData() {
		CompoundTag tag = new CompoundTag();
		tag.putIntArray("sendSides", tileEntity.sendSides.stream().mapToInt(Enum::ordinal).toArray());
		tag.putIntArray("receivedSides", tileEntity.receivedSides.stream().mapToInt(Enum::ordinal).toArray());
		if (mailboxName != null) {
			tag.putString("mailboxName", mailboxName);
		}
		if (targetName != null) {
			tag.putString("targetName", targetName);
		}

		tag.putBoolean("privateBox", privateBox);
		tag.putBoolean("privateSwitchAllowed", privateSwitchAllowed);
		tag.putBoolean("autoExport", autoExport);

		ListTag nameList = new ListTag();
		for (String boxName : publicBoxNames) {
			nameList.add(StringTag.valueOf(boxName));
		}
		tag.put("publicBoxNames", nameList);

		nameList = new ListTag();
		for (String boxName : privateBoxNames) {
			nameList.add(StringTag.valueOf(boxName));
		}
		tag.put("privateBoxNames", nameList);
		sendDataToClient(tag);
	}

	private static List<Direction> directions(int[] ordinals) {
		Direction[] all = Direction.values();
		return Arrays.stream(ordinals).filter(o -> o >= 0 && o < all.length).mapToObj(o -> all[o]).collect(Collectors.toList());
	}

	/* a box that turns private while another player has it open closes for that player on the next tick */
	@Override
	public boolean canInteractWith(Player player) {
		return super.canInteractWith(player) && (player.level().isClientSide || tileEntity.mayOpen(player));
	}

	@Override
	public void handlePacketData(CompoundTag tag) {
		if (!player.level().isClientSide && !tileEntity.mayOpen(player)) {
			return;
		}
		handleAccessChange(tag);
		//the side lists come only from the server (sendInitData / detectAndSendChanges); the server changes sides through
		//updateSides. A client message carrying them is ignored, and an index out of range is dropped (review)
		if (player.level().isClientSide && tag.contains("sendSides")) {
			tileEntity.sendSides = directions(tag.getIntArray("sendSides"));
			sendSides = new ArrayList<>(tileEntity.sendSides);
			tileEntity.onSidesChanged();
		}
		if (player.level().isClientSide && tag.contains("receivedSides")) {
			tileEntity.receivedSides = directions(tag.getIntArray("receivedSides"));
			receivedSides = new ArrayList<>(tileEntity.receivedSides);
			tileEntity.onSidesChanged();
		}
		if (tag.contains("autoExport")) {
			autoExport = tag.getBoolean("autoExport");
			tileEntity.setAutoExport(autoExport);
		}
		if (player.level().isClientSide && tag.contains("privateSwitchAllowed")) {
			privateSwitchAllowed = tag.getBoolean("privateSwitchAllowed");
		}
		//the switch is the owner's (and an operator's): from anyone else the message changes nothing on the server
		if (tag.contains("privateBox") && (player.level().isClientSide || tileEntity.maySwitchPrivate(player))) {
			privateBox = tag.getBoolean("privateBox");
			tileEntity.setPrivateBox(privateBox);
		}
		if (tag.contains("clearMailbox")) {
			mailboxName = null;
			tileEntity.setMailboxName(null);
		} else if (tag.contains("mailboxName")) {
			mailboxName = tag.getString("mailboxName");
			tileEntity.setMailboxName(mailboxName);
		}
		if (tag.contains("clearTarget")) {
			targetName = null;
			tileEntity.setTargetName(null);
		} else if (tag.contains("targetName")) {
			targetName = tag.getString("targetName");
			tileEntity.setTargetName(targetName);
		}
		if (tag.contains("publicBoxNames")) {
			publicBoxNames.clear();
			ListTag nameList = tag.getList("publicBoxNames", Tag.TAG_STRING);
			for (int i = 0; i < nameList.size(); i++) {
				publicBoxNames.add(nameList.getString(i));
			}
		}
		if (tag.contains("privateBoxNames")) {
			privateBoxNames.clear();
			ListTag nameList = tag.getList("privateBoxNames", Tag.TAG_STRING);
			for (int i = 0; i < nameList.size(); i++) {
				privateBoxNames.add(nameList.getString(i));
			}
		}
		//asked again: the same message may just have turned a public box private, and the names are then the owner's
		if ((tag.contains("addMailbox") || tag.contains("deleteMailbox")) && (player.level().isClientSide || tileEntity.mayOpen(player))) {
			MailboxData data = AWGameData.INSTANCE.getData(player.level(), MailboxData.class);
			String name = tag.getString("addMailbox");
			if (!name.isEmpty())
				data.addMailbox(tileEntity.isPrivateBox() ? tileEntity.getOwner().getName() : null, name);
			name = tag.getString("deleteMailbox");
			if (!name.isEmpty())
				data.deleteMailbox(tileEntity.isPrivateBox() ? tileEntity.getOwner().getName() : null, name);
		}
		refreshGui();
	}

	private void handleAccessChange(CompoundTag tag) {
		if (tag.contains("accessChange")) {
			CompoundTag slotTag = tag.getCompound("accessChange");
			RelativeSide[] all = RelativeSide.values();
			int base = slotTag.getInt("baseSide");
			int access = slotTag.getInt("accessSide");
			//our screen sends one of the six faces as base and TOP (received), BOTTOM (send) or NONE as access; anything
			//else is a message no client of ours sends (ANY_SIDE or NONE as base has no face and put null in a side list)
			if (base < 0 || base > RelativeSide.RIGHT.ordinal() || access < 0 || access >= all.length
					|| all[access] != RelativeSide.TOP && all[access] != RelativeSide.BOTTOM && all[access] != RelativeSide.NONE) {
				return;
			}
			updateSides(all[base], all[access]);
		}
	}

	public void updateSides(RelativeSide base, RelativeSide access) {
		Direction facing = RelativeSide.getMCSideToAccess(BlockRotationHandler.RotationType.FOUR_WAY, tileEntity.getPrimaryFacing(), base);
		if (facing == null) {
			return;
		}
		List<Direction> removeFrom;
		List<Direction> addTo;
		if (access == RelativeSide.TOP || access == RelativeSide.BOTTOM) {
			if (access == RelativeSide.TOP) {
				removeFrom = tileEntity.sendSides;
				addTo = tileEntity.receivedSides;
			} else {
				removeFrom = tileEntity.receivedSides;
				addTo = tileEntity.sendSides;
			}
			removeFrom.remove(facing);
			if (!addTo.contains(facing)) {
				addTo.add(facing);
			}

		} else {
			tileEntity.sendSides.remove(facing);
			tileEntity.receivedSides.remove(facing);
		}
		tileEntity.onSidesChanged();
		//copies: with the tile's own lists detectAndSendChanges compared a list with itself and a second viewer never
		//saw the change
		sendSides = new ArrayList<>(tileEntity.sendSides);
		receivedSides = new ArrayList<>(tileEntity.receivedSides);
	}

	public void sendSlotChange(RelativeSide base, RelativeSide access) {
		CompoundTag tag;
		CompoundTag slotTag;
		tag = new CompoundTag();
		slotTag = new CompoundTag();
		slotTag.putInt("baseSide", base.ordinal());
		slotTag.putInt("accessSide", access.ordinal());
		tag.put("accessChange", slotTag);
		sendDataToServer(tag);
	}

	@Override
	public void detectAndSendChanges() {
		super.detectAndSendChanges();
		CompoundTag tag = null;
		/*
		 * DETECT CHANGES TO NAME AND TARGET AND SEND TO CLIENT
         */
		if (!sendSides.equals(tileEntity.sendSides)) {
			if (tag == null) {
				tag = new CompoundTag();
			}
			sendSides = new ArrayList<>(tileEntity.sendSides);
			tag.putIntArray("sendSides", sendSides.stream().mapToInt(Enum::ordinal).toArray());
		}
		if (!receivedSides.equals(tileEntity.receivedSides)) {
			if (tag == null) {
				tag = new CompoundTag();
			}
			receivedSides = new ArrayList<>(tileEntity.receivedSides);
			tag.putIntArray("receivedSides", receivedSides.stream().mapToInt(Enum::ordinal).toArray());
		}
		String name = tileEntity.getMailboxName();
		if (!StringUtils.equals(name, mailboxName)) {
			if (tag == null) {
				tag = new CompoundTag();
			}
			mailboxName = tileEntity.getMailboxName();
			if (mailboxName == null) {
				tag.putBoolean("clearMailbox", true);
			} else {
				tag.putString("mailboxName", mailboxName);
			}
		}
		name = tileEntity.getTargetName();
		if (!StringUtils.equals(name, targetName)) {
			if (tag == null) {
				tag = new CompoundTag();
			}
			targetName = tileEntity.getTargetName();
			if (targetName == null) {
				tag.putBoolean("clearTarget", true);
			} else {
				tag.putString("targetName", targetName);
			}
		}
		/*
		 * detect changes to auto export and private box setting
         */
		if (autoExport != tileEntity.isAutoExport()) {
			if (tag == null) {
				tag = new CompoundTag();
			}
			autoExport = tileEntity.isAutoExport();
			tag.putBoolean("autoExport", autoExport);
		}
		if (privateBox != tileEntity.isPrivateBox()) {
			if (tag == null) {
				tag = new CompoundTag();
			}
			privateBox = tileEntity.isPrivateBox();
			tag.putBoolean("privateBox", privateBox);
		}
		/*
		 * detect changes to public or private names list
         */
		MailboxData data = AWGameData.INSTANCE.getData(player.level(), MailboxData.class);
		if (!publicBoxNames.equals(data.getPublicBoxNames())) {
			if (tag == null) {
				tag = new CompoundTag();
			}
			publicBoxNames.clear();
			publicBoxNames.addAll(data.getPublicBoxNames());
			ListTag nameList = new ListTag();
			for (String boxName : publicBoxNames) {
				nameList.add(StringTag.valueOf(boxName));
			}
			tag.put("publicBoxNames", nameList);
		}
		if (!privateBoxNames.equals(data.getPrivateBoxNames(tileEntity.getOwner().getName()))) {
			if (tag == null) {
				tag = new CompoundTag();
			}
			privateBoxNames.clear();
			privateBoxNames.addAll(data.getPrivateBoxNames(tileEntity.getOwner().getName()));
			ListTag nameList = new ListTag();
			for (String boxName : privateBoxNames) {
				nameList.add(StringTag.valueOf(boxName));
			}
			tag.put("privateBoxNames", nameList);
		}
		/*
		 * if tag is not null (something has changed), send it to client
         */
		if (tag != null) {
			sendDataToClient(tag);
		}
	}

	/*
	 * client-side input method
	 */
	public void handleNameAdd(String name) {
		CompoundTag tag = new CompoundTag();
		tag.putString("addMailbox", name);
		sendDataToServer(tag);
	}

	/*
	 * client-side input method
	 */
	public void handleNameDelete(String name) {
		CompoundTag tag = new CompoundTag();
		tag.putString("deleteMailbox", name);
		sendDataToServer(tag);
	}

	/*
	 * client-side input method
	 */
	public void handleNameSelection(String name) {
		CompoundTag tag = new CompoundTag();
		if (name == null) {
			tag.putBoolean("clearMailbox", true);
		} else {
			tag.putString("mailboxName", name);
		}
		mailboxName = name;
		sendDataToServer(tag);
	}

	/*
	 * client-side input method
	 */
	public void handleTargetSelection(String name) {
		CompoundTag tag = new CompoundTag();
		if (name == null) {
			tag.putBoolean("clearTarget", true);
		} else {
			tag.putString("targetName", name);
		}
		targetName = name;
		sendDataToServer(tag);
	}

	/*
	 * client-side input method
	 */
	public void handlePrivateBoxToggle(boolean newVal) {
		targetName = null;
		mailboxName = null;
		privateBox = newVal;
		CompoundTag tag = new CompoundTag();
		tag.putBoolean("privateBox", privateBox);
		sendDataToServer(tag);
	}

	public void handleAutoExportToggle(boolean newVal) {
		autoExport = newVal;
		CompoundTag tag = new CompoundTag();
		tag.putBoolean("autoExport", newVal);
		sendDataToServer(tag);
	}

	/*
	 * Shift-click (1.12 had a stub that moved nothing): from the received or the send slots to the player; from the player
	 * into the send slots. Nothing goes into the received slots.
	 */
	@Override
	public ItemStack transferStackInSlot(Player par1EntityPlayer, int slotClickedIndex) {
		int received = tileEntity.receivedInventory.getSlots();
		int boxEnd = received + tileEntity.sendInventory.getSlots();
		int playerEnd = boxEnd + playerSlots;
		Slot theSlot = slotClickedIndex >= 0 && slotClickedIndex < slots.size() ? this.getSlot(slotClickedIndex) : null;
		if (theSlot == null || !theSlot.hasItem()) {
			return ItemStack.EMPTY;
		}
		ItemStack slotStack = theSlot.getItem();
		ItemStack slotStackCopy = slotStack.copy();
		if (slotClickedIndex < boxEnd) {
			if (!this.moveItemStackTo(slotStack, boxEnd, playerEnd, false)) {
				return ItemStack.EMPTY;
			}
		} else if (slotClickedIndex < playerEnd) {
			if (!this.moveItemStackTo(slotStack, received, boxEnd, false)) {
				return ItemStack.EMPTY;
			}
		} else {
			return ItemStack.EMPTY;
		}
		if (slotStack.isEmpty()) {
			theSlot.set(ItemStack.EMPTY);
		} else {
			theSlot.setChanged();
		}
		if (slotStack.getCount() == slotStackCopy.getCount()) {
			return ItemStack.EMPTY;
		}
		//a partial move shrinks or grows a box stack in place, which the handler does not see
		tileEntity.markDirty();
		theSlot.onTake(par1EntityPlayer, slotStack);
		return slotStackCopy;
	}

}
