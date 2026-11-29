package net.shadowmage.ancientwarfare.npc.gui;

import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.shadowmage.ancientwarfare.core.container.ContainerBase;
import net.shadowmage.ancientwarfare.core.gui.kit.StripText;
import net.shadowmage.ancientwarfare.core.gui.kit.Tile;
import net.shadowmage.ancientwarfare.core.network.NetworkHandler;
import net.shadowmage.ancientwarfare.core.util.InventoryTools;
import net.shadowmage.ancientwarfare.npc.container.ContainerNpcPlayerOwnedTrade;
import net.shadowmage.ancientwarfare.npc.entity.NpcBase;
import net.shadowmage.ancientwarfare.npc.trade.POTrade;
import net.shadowmage.ancientwarfare.npc.trade.Trade;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/* a player-owned trader: it pays out of its backpack; its owner gets a Backpack tile */
public class GuiNpcPlayerOwnedTrade extends GuiTraderBase<ContainerNpcPlayerOwnedTrade> {

	public GuiNpcPlayerOwnedTrade(ContainerBase container) {
		super(container);
	}

	@Override
	protected NpcBase trader() {
		return getContainer().entity;
	}

	@Override
	protected List<? extends Trade> trades() {
		List<Trade> list = new ArrayList<>();
		if (getContainer().tradeList != null) {
			getContainer().tradeList.forEach(list::add);
		}
		return list;
	}

	@Nullable
	@Override
	protected String emptyKey() {
		return getContainer().storage == null ? "guistrings.trader.missing_backpack" : null;
	}

	@Nullable
	@Override
	protected Component traderRefusal(Trade trade) {
		if (!(trade instanceof POTrade po) || getContainer().storage == null || po.isAvailable(getContainer().storage)) {
			return null;
		}
		List<ItemStack> missing = new ArrayList<>();
		for (ItemStack need : compact(trade.getOutput())) {
			int have = InventoryTools.getCountOf(getContainer().storage, need);
			if (have < need.getCount()) {
				missing.add(need.copyWithCount(need.getCount() - have));
			}
		}
		if (missing.isEmpty()) {
			return Component.translatable("guistrings.trader.s.full"); //it has the goods but no room for the pay
		}
		return Component.translatable("guistrings.trader.s.no_stock", list(missing, roomFor("guistrings.trader.s.no_stock")));
	}

	@Nullable
	@Override
	protected Component leftText(Trade trade) {
		return null;
	}

	@Nullable
	@Override
	protected Tile createHeaderTile() {
		if (!getContainer().entity.isOwner(player)) {
			return null;
		}
		return new Tile(60, 14, Component.translatable("guistrings.inventory"),
				b -> NetworkHandler.INSTANCE.openGui(player, NetworkHandler.GUI_NPC_INVENTORY, getContainer().entity.getId(), 0, 0))
				.strip(() -> StripText.of(Component.translatable("guistrings.trader.s.inventory"), null));
	}

	@Override
	protected void doTrade(Trade trade, int index) {
		trade.performTrade(player, getContainer().storage);
		getContainer().doTrade(index);
	}
}
