package net.shadowmage.ancientwarfare.npc.gui;

import net.minecraft.network.chat.Component;
import net.shadowmage.ancientwarfare.core.container.ContainerBase;
import net.shadowmage.ancientwarfare.core.gui.kit.StripText;
import net.shadowmage.ancientwarfare.core.gui.kit.Tile;
import net.shadowmage.ancientwarfare.core.network.NetworkHandler;
import net.shadowmage.ancientwarfare.npc.container.ContainerNpcFactionTradeView;
import net.shadowmage.ancientwarfare.npc.entity.NpcBase;
import net.shadowmage.ancientwarfare.npc.trade.FactionTrade;
import net.shadowmage.ancientwarfare.npc.trade.Trade;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/* a faction trader: each trade has a stock that refills over time; creative players get a Set up tile */
public class GuiNpcFactionTradeView extends GuiTraderBase<ContainerNpcFactionTradeView> {

	public GuiNpcFactionTradeView(ContainerBase container) {
		super(container);
	}

	@Override
	protected NpcBase trader() {
		return getContainer().entity;
	}

	@Override
	protected List<? extends Trade> trades() {
		List<FactionTrade> list = new ArrayList<>();
		getContainer().tradeList.forEach(list::add);
		return list;
	}

	@Nullable
	@Override
	protected String emptyKey() {
		return null;
	}

	@Nullable
	@Override
	protected Component traderRefusal(Trade trade) {
		if (!(trade instanceof FactionTrade faction) || faction.getCurrentAvailable() > 0) {
			return null;
		}
		long refillsIn = faction.getRefillTime() - getContainer().getWorld().getGameTime();
		//never refills, or the client's copy has no time after buying the last one with the screen open
		if (faction.getRefillFrequency() < 0 || refillsIn <= 0) {
			return Component.translatable("guistrings.trader.sold_out");
		}
		long seconds = (refillsIn / 20) % 60;
		long minutes = (refillsIn / (60 * 20)) % 60;
		long hours = (refillsIn / (60 * 60 * 20)) % 24;
		long days = refillsIn / (24 * 60 * 60 * 20);
		return Component.translatable("guistrings.trader.s.refills", Component.translatable("guistrings.trade_refill_time", days, hours, minutes, seconds));
	}

	@Nullable
	@Override
	protected Component leftText(Trade trade) {
		if (!(trade instanceof FactionTrade faction)) {
			return null;
		}
		return faction.getCurrentAvailable() > 0 ? Component.translatable("guistrings.trader.available", faction.getCurrentAvailable())
				: Component.translatable("guistrings.trader.sold_out");
	}

	@Nullable
	@Override
	protected Tile createHeaderTile() {
		if (!player.isCreative()) {
			return null;
		}
		return new Tile(60, 14, Component.translatable("guistrings.trader.setup"),
				b -> NetworkHandler.INSTANCE.openGui(player, NetworkHandler.GUI_NPC_FACTION_TRADE_SETUP, getContainer().entity.getId(), 0, 0))
				.strip(() -> StripText.of(Component.translatable("guistrings.trader.s.setup"), null));
	}

	/* creative: the trader's NPC inventory (a right-click always opens this screen, so it is the only way in) */
	@Nullable
	@Override
	protected Tile createSecondTile() {
		if (!player.isCreative()) {
			return null;
		}
		return new Tile(60, 14, Component.translatable("guistrings.inventory"),
				b -> NetworkHandler.INSTANCE.openGui(player, NetworkHandler.GUI_NPC_INVENTORY, getContainer().entity.getId(), 0, 0))
				.strip(() -> StripText.of(Component.translatable("guistrings.trader.s.npc_inv"), null));
	}

	@Override
	protected void doTrade(Trade trade, int index) {
		trade.performTrade(player, null);
		getContainer().doTrade(index);
	}
}
