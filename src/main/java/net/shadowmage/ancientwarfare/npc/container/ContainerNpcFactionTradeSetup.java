package net.shadowmage.ancientwarfare.npc.container;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.player.Player;
import net.shadowmage.ancientwarfare.npc.entity.faction.NpcFactionTrader;
import net.shadowmage.ancientwarfare.npc.registry.FactionTradeListRegistry;
import net.shadowmage.ancientwarfare.npc.registry.FactionTradeListTemplate;
import net.shadowmage.ancientwarfare.npc.registry.FactionTradeTemplate;
import net.shadowmage.ancientwarfare.npc.trade.FactionTrade;
import net.shadowmage.ancientwarfare.npc.trade.FactionTradeList;

import java.util.ArrayList;
import java.util.List;

public class ContainerNpcFactionTradeSetup extends ContainerNpcBase<NpcFactionTrader> {

	private static final String TEMPLATE_TAG = "applyTemplate";
	private static final String REFUSED_TAG = "templateRefused";
	/* client: the last template the server refused (it has no usable trade here) and when */
	public String refusedTemplate = "";
	public long refusedAt;
	public FactionTradeList tradeList;
	public boolean tradesChanged = false;

	public ContainerNpcFactionTradeSetup(Player player, int x, int y, int z) {
		super(player, x);
		this.tradeList = entity.getTradeList();
		this.entity.startTrade(player);

		addPlayerSlots();
	}

	@Override
	public void sendInitData() {
		tradeList.updateTradesForView();
		CompoundTag packetTag = new CompoundTag();
		packetTag.put("tradeData", tradeList.serializeNBT());
		sendDataToClient(packetTag);
	}

	@Override
	public void handlePacketData(CompoundTag tag) {
		if (!player.level().isClientSide && !player.isCreative()) {
			return; //trade setup is a creative screen
		}
		if (tag.contains(REFUSED_TAG)) {
			if (player.level().isClientSide) {
				refusedTemplate = tag.getString(REFUSED_TAG);
				refusedAt = System.currentTimeMillis();
			}
			return;
		}
		if (tag.contains(TEMPLATE_TAG)) {
			if (!player.level().isClientSide) {
				applyTemplateOnServer(tag.getString(TEMPLATE_TAG));
			}
			return;
		}
		if (tag.contains("tradeData")) {
			tradeList.deserializeNBT(tag.getCompound("tradeData"));
			if (!player.level().isClientSide) {
				//the creative player saved this list: the trader stays also when it is empty
				entity.keepWithoutTrades();
			}
		}
		refreshGui();
	}

	/*
	 * A trade template is applied by the server from its own template registry, and the result is sent back. The client's
	 * copy of the registry is read at start-up, without the registries a server provides, and could build an empty trade
	 * list: a trader whose list became empty that way left the world on its next tick. A template that is unknown changes
	 * nothing; one with no trade the trader could keep (all name items that are not installed) is refused, and the
	 * screen says so.
	 */
	private void applyTemplateOnServer(String templateName) {
		FactionTradeListTemplate template = FactionTradeListRegistry.getDefaults().getOrDefault(templateName,
				FactionTradeListRegistry.getFactionDefaults(entity.getFaction()).get(templateName));
		if (template == null) {
			return;
		}
		//the trades as the trader would keep them (a trade naming an item that is not installed has an empty side and is dropped)
		FactionTradeList usable = new FactionTradeList();
		usable.deserializeNBT(template.toTradeList().serializeNBT());
		if (usable.isEmpty()) {
			CompoundTag refused = new CompoundTag();
			refused.putString(REFUSED_TAG, templateName);
			sendDataToClient(refused);
			return;
		}
		tradeList.deserializeNBT(usable.serializeNBT());
		sendInitData();
	}

	@Override
	public void onContainerClosed(Player p_75134_1_) {
		this.entity.closeTrade();
		super.onContainerClosed(p_75134_1_);
	}

	public void onGuiClosed() {
		if (player.level().isClientSide && tradesChanged) {
			tradeList.removeEmptyTrades();
			sendTradeListToServer();
		}
	}

	private void sendTradeListToServer() {
		CompoundTag packetTag = new CompoundTag();
		packetTag.put("tradeData", tradeList.serializeNBT());
		sendDataToServer(packetTag);
	}

	/* client: asks the server to replace this trader's trades with the named template's */
	public void applyTemplate(String templateName) {
		CompoundTag tag = new CompoundTag();
		tag.putString(TEMPLATE_TAG, templateName);
		sendDataToServer(tag);
	}

	public void saveTradeTemplate(String templateName, boolean factionSpecific) {
		List<FactionTradeTemplate> trades = new ArrayList<>();
		for (FactionTrade trade : tradeList) {
			trades.add(FactionTradeTemplate.fromTrade(trade));
		}

		FactionTradeListTemplate list = new FactionTradeListTemplate(templateName, trades);

		if (factionSpecific) {
			FactionTradeListRegistry.saveFactionTradeList(list, entity.getFaction());
		} else {
			FactionTradeListRegistry.saveTradeList(list);
		}
	}
}
