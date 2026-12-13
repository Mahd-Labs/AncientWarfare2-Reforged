package net.shadowmage.ancientwarfare.npc.trade;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;

import java.util.Iterator;

public final class FactionTradeList extends TradeList<FactionTrade> {

	private long totalWorldTime = 0;

	@Override
	protected FactionTrade getNewTrade() {
		return new FactionTrade();
	}

	/*
	 * MUST be called from owning entity once per update tick.
	 */
	public void tick(Level world) {
		totalWorldTime = world.getGameTime();
	}

	/*
	 * Should be called on server PRIOR to opening the trades GUI/container.<br>
	 * Will use the internal stored tick number value for updating the trades list.<br>
	 */
	public void updateTradesForView() {
		for (FactionTrade aTrade : points) {
			aTrade.updateTrade(totalWorldTime);
		}
	}

	/*
	 * removes any trades that have no input or output items.<br>
	 * should be called before the changed list is sent from client->server from setup GUI.
	 */
	public void removeEmptyTrades() {
		Iterator<FactionTrade> it = points.iterator();
		FactionTrade t;
		while (it.hasNext() && (t = it.next()) != null) {
			if (!t.hasItems()) {
				it.remove();
			}
		}
	}

	/*
	 * removes every trade that has this item among its outputs, returns how many were removed.
	 */
	public int removeTradesWithOutput(Item item) {
		int before = points.size();
		points.removeIf(t -> t.getOutput().stream().anyMatch(s -> s.is(item)));
		return before - points.size();
	}

	public boolean performTrade(Player player, int tradeNum) {
		return get(tradeNum).performTrade(player, null);
	}
}
