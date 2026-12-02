package net.shadowmage.ancientwarfare.npc.container;

import net.shadowmage.ancientwarfare.core.util.InventoryTools;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.SlotItemHandler;
import net.shadowmage.ancientwarfare.core.init.AWCoreItems;
import net.shadowmage.ancientwarfare.core.util.EntityTools;
import net.shadowmage.ancientwarfare.npc.entity.NpcTrader;
import net.shadowmage.ancientwarfare.npc.trade.POTradeList;

public class ContainerNpcPlayerOwnedTrade extends ContainerNpcBase<NpcTrader> {

	private InteractionHand hand;
	public POTradeList tradeList;
	/* server: the trader's list this screen shows; a trade runs only while the trader still has this list */
	private POTradeList shownList;
	public final IItemHandler storage;

	public ContainerNpcPlayerOwnedTrade(Player player, int x, int y, int z) {
		super(player, x);
		this.tradeList = entity.getTradeList();
		this.shownList = tradeList;
		this.entity.startTrade(player);

		addPlayerSlots(48, 164, 0); //the dark set: under the strip at 140, hotbar at 218
		this.hand = EntityTools.getHandHoldingItem(entity, AWCoreItems.BACKPACK.get());
		storage = hand != null ? InventoryTools.getItemHandlerFrom(entity.getItemInHand(hand)).orElse(null) : null;
		if (storage != null) {
			for (int i = 0; i < storage.getSlots(); i++) {
				//the trader's stock, synced to the client so the screen can show what is in stock; never taken or filled
				//through the screen (no pickup, place, throw or swap): only a trade moves it
				addSlotToContainer(new StockSlot(storage, i));
			}
		}
	}

	@Override
	public void sendInitData() {
		if (tradeList != null) {
			CompoundTag packetTag = new CompoundTag();
			packetTag.put("tradeData", tradeList.serializeNBT());
			sendDataToClient(packetTag);
		}
	}

	@Override
	public void handlePacketData(CompoundTag tag) {
		if (tag.contains("tradeData")) {
			//the trades travel from the server to the client only; the server trades by the trader's own list
			if (player.level().isClientSide) {
				tradeList = new POTradeList();
				tradeList.deserializeNBT(tag.getCompound("tradeData"));
			}
		} else if (tag.contains("doTrade")) {
			int index = tag.getInt("doTrade");
			if (player.level().isClientSide) {
				if (tradeList != null && index >= 0 && index < tradeList.size()) {
					tradeList.performTrade(player, storage, index);
				}
			} else {
				POTradeList trades = entity.getTradeList();
				if (trades != shownList) {
					//the trader's orders changed since this screen got its trades: trade nothing and show the new ones
					shownList = trades;
					tradeList = trades;
					sendInitData();
				} else if (trades != null && index >= 0 && index < trades.size()) {
					trades.performTrade(player, storage, index);
				}
			}
		}
		refreshGui();
	}

	@Override
	public void onContainerClosed(Player player) {
		this.entity.closeTrade();
		super.onContainerClosed(player);
	}

	private static final class StockSlot extends SlotItemHandler {
		StockSlot(IItemHandler handler, int index) {
			super(handler, index, 100000, 100000);
		}

		@Override
		public boolean mayPickup(Player player) {
			return false;
		}

		@Override
		public boolean mayPlace(net.minecraft.world.item.ItemStack stack) {
			return false;
		}
	}

	public void doTrade(int tradeIndex) {
		CompoundTag tag = new CompoundTag();
		tag.putInt("doTrade", tradeIndex);
		sendDataToServer(tag);
	}
}
