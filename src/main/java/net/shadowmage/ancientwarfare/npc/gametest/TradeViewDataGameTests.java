package net.shadowmage.ancientwarfare.npc.gametest;

import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.core.container.ContainerBase;
import net.shadowmage.ancientwarfare.core.network.NetworkHandler;
import net.shadowmage.ancientwarfare.npc.entity.faction.NpcFactionTrader;
import net.shadowmage.ancientwarfare.npc.trade.FactionTradeList;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickType;
import net.neoforged.neoforge.items.IItemHandler;
import net.shadowmage.ancientwarfare.core.init.AWCoreItems;
import net.shadowmage.ancientwarfare.core.util.InventoryTools;
import net.shadowmage.ancientwarfare.gametest.GameTestSupport;
import net.shadowmage.ancientwarfare.npc.entity.NpcBase;
import net.shadowmage.ancientwarfare.npc.entity.NpcTrader;
import net.shadowmage.ancientwarfare.npc.init.AWNPCItems;
import net.shadowmage.ancientwarfare.npc.orders.TradeOrder;
import net.shadowmage.ancientwarfare.npc.trade.POTradeList;

import java.util.UUID;

/*
 * A trade view's trade list travels from the server to the client only. Faction trader: on the server the view's list
 * is the trader's own, so trade data arriving there from a client is ignored. Player-owned trader: the server trades by
 * the trader's own list, never by one a client sent.
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class TradeViewDataGameTests {
	private static final String TEMPLATE = "npc_empty";

	private static void check(boolean condition, String message) {
		if (!condition) {
			throw new GameTestAssertException(message);
		}
	}

	@GameTest(template = TEMPLATE, timeoutTicks = 20, batch = "tradeViewData")
	public static void serverViewIgnoresTradeDataFromTheClient(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		Entity created = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.fromNamespaceAndPath(AncientWarfare.MOD_ID, "faction.trader")).create(level);
		check(created instanceof NpcFactionTrader, "no faction trader: " + created);
		NpcFactionTrader trader = (NpcFactionTrader) created;
		trader.keepWithoutTrades();
		trader.setNoAi(true);
		trader.getTradeList().addNewTrade();
		trader.getTradeList().get(0).setInputStack(0, new ItemStack(Items.GOLD_INGOT, 3));
		trader.getTradeList().get(0).setOutputStack(0, new ItemStack(Items.BREAD));
		Vec3 at = Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(8, 2, 8)));
		trader.moveTo(at.x, at.y, at.z, 0, 0);
		check(level.addFreshEntity(trader), "faction trader not added");
		try {
			FakePlayer player = new FakePlayer(level, new GameProfile(UUID.nameUUIDFromBytes("aw_tvdata".getBytes(java.nio.charset.StandardCharsets.UTF_8)), "aw_tvdata"));
			ContainerBase view = NetworkHandler.createContainerForTest(NetworkHandler.GUI_NPC_FACTION_TRADE_VIEW, player, trader.getId(), 0, 0);
			check(view != null && !view.player.level().isClientSide, "no server-side trade view container: " + view);
			CompoundTag before = trader.getTradeList().serializeNBT();

			//a different list, as a client could send it
			FactionTradeList other = new FactionTradeList();
			other.addNewTrade();
			other.get(0).setInputStack(0, new ItemStack(Items.DIRT));
			other.get(0).setOutputStack(0, new ItemStack(Items.DIAMOND, 64));
			other.addNewTrade();
			CompoundTag packet = new CompoundTag();
			packet.put("tradeData", other.serializeNBT());
			view.onPacketData(packet);

			CompoundTag after = trader.getTradeList().serializeNBT();
			check(before.equals(after), "the trader's trades changed: " + before + " -> " + after);
			check(trader.getTradeList().size() == 1 && trader.getTradeList().get(0).getOutputStack(0).is(Items.BREAD),
					"trader's list: " + trader.getTradeList().size() + " trades, first output " + trader.getTradeList().get(0).getOutputStack(0));
		} finally {
			trader.discard();
		}
		helper.succeed();
	}

	/* a survival player with a connection that takes the mod's packets (the trade view re-sends its trades to it) */
	private static net.minecraft.server.level.ServerPlayer connectedPlayer(GameTestHelper helper, String name) {
		net.minecraft.server.MinecraftServer server = helper.getLevel().getServer();
		net.minecraft.server.network.CommonListenerCookie cookie = net.minecraft.server.network.CommonListenerCookie.createInitial(
				new GameProfile(UUID.randomUUID(), name), false);
		net.minecraft.server.level.ServerPlayer p = new net.minecraft.server.level.ServerPlayer(server, helper.getLevel(), cookie.gameProfile(), cookie.clientInformation());
		net.minecraft.network.Connection connection = new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.SERVERBOUND);
		new io.netty.channel.embedded.EmbeddedChannel(connection);
		server.getPlayerList().placeNewPlayer(connection, p, cookie);
		p.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
		Vec3 at = Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(7, 2, 8)));
		p.teleportTo(helper.getLevel(), at.x, at.y, at.z, 0, 0);
		return p;
	}

	private static FakePlayer fake(ServerLevel level, String name) {
		return new FakePlayer(level, new GameProfile(UUID.nameUUIDFromBytes(name.getBytes(java.nio.charset.StandardCharsets.UTF_8)), name));
	}

	/* a fed player-owned trader of owner, in the level, holding an empty backpack in its main hand */
	private static NpcTrader ownedTrader(GameTestHelper helper, Player owner) {
		ServerLevel level = helper.getLevel();
		Entity npc = GameTestSupport.createNpcWithStarterGear(level, "trader", "", "");
		check(npc instanceof NpcTrader, "no trader NPC: " + npc);
		NpcTrader trader = (NpcTrader) npc;
		trader.setOwner(owner);
		trader.setFoodRemaining(6000);
		trader.setNoAi(true);
		trader.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(AWCoreItems.BACKPACK.get()));
		Vec3 at = Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(8, 2, 8)));
		trader.moveTo(at.x, at.y, at.z, 0, 0);
		check(level.addFreshEntity(trader), "trader not added");
		return trader;
	}

	/* a fresh handler on the trader's backpack each time (no handler object kept across a trade) */
	private static IItemHandler stock(NpcTrader trader) {
		IItemHandler stock = InventoryTools.getItemHandlerFrom(trader.getItemInHand(InteractionHand.MAIN_HAND)).orElse(null);
		check(stock != null, "the backpack has no item handler");
		return stock;
	}

	private static int stockOf(NpcTrader trader, net.minecraft.world.item.Item item) {
		return InventoryTools.getCountOf(stock(trader), new ItemStack(item));
	}

	/* a trade order item with one trade: pay -> get */
	private static ItemStack order(ItemStack pay, ItemStack get) {
		ItemStack stack = new ItemStack(AWNPCItems.TRADE_ORDER.get());
		TradeOrder order = new TradeOrder();
		order.getTradeList().addNewTrade();
		order.getTradeList().get(0).setInputStack(0, pay);
		order.getTradeList().get(0).setOutputStack(0, get);
		order.write(stack);
		return stack;
	}

	private static void send(ContainerBase view, String key, int value) {
		CompoundTag tag = new CompoundTag();
		tag.putInt(key, value);
		view.onPacketData(tag);
	}

	private static ContainerBase serverView(int gui, Player player, Entity trader) {
		ContainerBase view = NetworkHandler.createContainerForTest(gui, player, trader.getId(), 0, 0);
		check(view != null && !view.player.level().isClientSide, "no server-side trade view container: " + view);
		return view;
	}

	/*
	 * a player-owned trader without a trade order (no trades of its own) holding a backpack with 64 diamonds; a list naming
	 * dirt -> 64 diamonds sent to the server's view, then a trade of its first row: nothing is traded
	 */
	@GameTest(template = TEMPLATE, timeoutTicks = 20, batch = "tradeViewData")
	public static void serverOwnedTradeViewTradesOnlyTheTradersList(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		FakePlayer player = fake(level, "aw_tvdata_po");
		player.getInventory().clearContent();
		player.getInventory().add(new ItemStack(Items.DIRT, 8));
		NpcTrader trader = ownedTrader(helper, fake(level, "aw_tvdata_owner"));
		try {
			check(stock(trader).insertItem(0, new ItemStack(Items.DIAMOND, 64), false).isEmpty(), "diamonds not stored in the backpack");
			check(stockOf(trader, Items.DIAMOND) == 64, "stock not kept on the backpack: " + stockOf(trader, Items.DIAMOND));
			check(trader.getTradeList() == null || trader.getTradeList().isEmpty(), "the trader has trades: " + trader.getTradeList().size());
			ContainerBase view = serverView(NetworkHandler.GUI_NPC_PLAYER_OWNED_TRADE, player, trader);

			POTradeList forged = new POTradeList();
			forged.addNewTrade();
			forged.get(0).setInputStack(0, new ItemStack(Items.DIRT));
			forged.get(0).setOutputStack(0, new ItemStack(Items.DIAMOND, 64));
			CompoundTag data = new CompoundTag();
			data.put("tradeData", forged.serializeNBT());
			view.onPacketData(data);
			send(view, "doTrade", 0);

			int diamondsHeld = player.getInventory().countItem(Items.DIAMOND);
			int dirtHeld = player.getInventory().countItem(Items.DIRT);
			int diamondsStocked = stockOf(trader, Items.DIAMOND);
			check(diamondsHeld == 0 && dirtHeld == 8 && diamondsStocked == 64,
					"traded by the sent list: player diamonds " + diamondsHeld + ", dirt " + dirtHeld + "; backpack diamonds " + diamondsStocked);
		} finally {
			trader.discard();
		}
		helper.succeed();
	}

	/*
	 * the trader's stock slots in a customer's trade view (synced for the screen): a click that would pick up, throw,
	 * swap with the hotbar or place into them changes nothing
	 */
	@GameTest(template = TEMPLATE, timeoutTicks = 20, batch = "tradeViewData")
	public static void ownedTradeViewStockSlotsAreReadOnly(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		FakePlayer player = fake(level, "aw_tvdata_slots");
		player.getInventory().clearContent();
		player.getInventory().setItem(0, new ItemStack(Items.DIRT, 8));
		NpcTrader trader = ownedTrader(helper, fake(level, "aw_tvdata_owner2"));
		try {
			check(stock(trader).insertItem(0, new ItemStack(Items.DIAMOND, 64), false).isEmpty(), "diamonds not stored in the backpack");
			ContainerBase view = serverView(NetworkHandler.GUI_NPC_PLAYER_OWNED_TRADE, player, trader);
			int first = -1;
			for (int i = 0; i < view.slots.size(); i++) {
				if (!(view.slots.get(i).container instanceof net.minecraft.world.entity.player.Inventory)) {
					first = i;
					break;
				}
			}
			check(first >= 0 && view.slots.get(first).getItem().is(Items.DIAMOND), "no stock slot with the diamonds (first " + first + ")");
			String[] names = {"PICKUP", "THROW", "SWAP with hotbar 0", "QUICK_MOVE"};
			ClickType[] types = {ClickType.PICKUP, ClickType.THROW, ClickType.SWAP, ClickType.QUICK_MOVE};
			for (int k = 0; k < types.length; k++) {
				view.clicked(first, 0, types[k], player);
				check(view.getCarried().isEmpty(), names[k] + ": carried " + view.getCarried());
				check(stockOf(trader, Items.DIAMOND) == 64, names[k] + ": stock diamonds " + stockOf(trader, Items.DIAMOND));
				check(player.getInventory().countItem(Items.DIAMOND) == 0 && player.getInventory().getItem(0).is(Items.DIRT),
						names[k] + ": player has " + player.getInventory().countItem(Items.DIAMOND) + " diamonds, hotbar 0 " + player.getInventory().getItem(0));
			}
			//placing: dirt on the cursor, click an empty stock slot
			view.setCarried(new ItemStack(Items.DIRT, 4));
			view.clicked(first + 1, 0, ClickType.PICKUP, player);
			check(view.getCarried().getCount() == 4 && stockOf(trader, Items.DIRT) == 0, "PICKUP to place: carried " + view.getCarried() + ", stock dirt " + stockOf(trader, Items.DIRT));
			view.setCarried(ItemStack.EMPTY);
		} finally {
			trader.discard();
		}
		helper.succeed();
	}

	/*
	 * the owner swaps the trade order while a customer's view is open: the customer's next trade (made against the list
	 * the screen showed) trades nothing; after the server re-sent the new list, a trade goes by it
	 */
	@GameTest(template = TEMPLATE, timeoutTicks = 20, batch = "tradeViewData")
	public static void ownedTradeViewTradesNothingAfterTheOrdersChanged(GameTestHelper helper) {
		if (GameTestSupport.skipMockServerPlayerTestWithEpicFight(helper, "ownedTradeViewTradesNothingAfterTheOrdersChanged")) {
			return;
		}
		ServerLevel level = helper.getLevel();
		net.minecraft.server.level.ServerPlayer player = connectedPlayer(helper, "aw_tvdata_swap");
		player.getInventory().clearContent();
		player.getInventory().add(new ItemStack(Items.DIRT, 8));
		NpcTrader trader = ownedTrader(helper, fake(level, "aw_tvdata_owner3"));
		try {
			check(stock(trader).insertItem(0, new ItemStack(Items.DIAMOND, 4), false).isEmpty(), "diamonds not stored");
			check(stock(trader).insertItem(1, new ItemStack(Items.EMERALD, 4), false).isEmpty(), "emeralds not stored");
			trader.setItemStackToSlot(NpcBase.ORDER_SLOT, order(new ItemStack(Items.DIRT), new ItemStack(Items.DIAMOND)));
			check(trader.getTradeList() != null && trader.getTradeList().size() == 1, "order A not read: " + trader.getTradeList());
			ContainerBase view = serverView(NetworkHandler.GUI_NPC_PLAYER_OWNED_TRADE, player, trader);

			trader.setItemStackToSlot(NpcBase.ORDER_SLOT, order(new ItemStack(Items.DIRT), new ItemStack(Items.EMERALD)));
			send(view, "doTrade", 0);
			check(player.getInventory().countItem(Items.DIRT) == 8 && player.getInventory().countItem(Items.EMERALD) == 0
					&& player.getInventory().countItem(Items.DIAMOND) == 0,
					"traded after the order changed: dirt " + player.getInventory().countItem(Items.DIRT) + ", emeralds "
							+ player.getInventory().countItem(Items.EMERALD) + ", diamonds " + player.getInventory().countItem(Items.DIAMOND));
			check(stockOf(trader, Items.EMERALD) == 4 && stockOf(trader, Items.DIAMOND) == 4, "stock changed: emeralds " + stockOf(trader, Items.EMERALD) + ", diamonds " + stockOf(trader, Items.DIAMOND));

			//the screen now has the new list: the same trade goes by it
			send(view, "doTrade", 0);
			check(player.getInventory().countItem(Items.EMERALD) == 1 && player.getInventory().countItem(Items.DIRT) == 7,
					"second trade: emeralds " + player.getInventory().countItem(Items.EMERALD) + ", dirt " + player.getInventory().countItem(Items.DIRT));
		} finally {
			trader.discard();
			level.getServer().getPlayerList().remove(player);
		}
		helper.succeed();
	}

	/* a faction trade view handed a trade number outside the trader's list: no trade, no exception */
	@GameTest(template = TEMPLATE, timeoutTicks = 20, batch = "tradeViewData")
	public static void factionTradeViewIgnoresATradeNumberOutsideItsList(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		NpcFactionTrader trader = factionTrader(helper);
		try {
			FakePlayer player = fake(level, "aw_tvdata_index");
			player.getInventory().clearContent();
			player.getInventory().add(new ItemStack(Items.GOLD_INGOT, 3));
			ContainerBase view = serverView(NetworkHandler.GUI_NPC_FACTION_TRADE_VIEW, player, trader);
			for (int index : new int[] {1, 5, -1}) {
				try {
					send(view, "doTrade", index);
				} catch (RuntimeException e) {
					throw new GameTestAssertException("doTrade " + index + " threw " + e);
				}
			}
			check(player.getInventory().countItem(Items.GOLD_INGOT) == 3 && player.getInventory().countItem(Items.BREAD) == 0,
					"traded: gold " + player.getInventory().countItem(Items.GOLD_INGOT) + ", bread " + player.getInventory().countItem(Items.BREAD));
		} finally {
			trader.discard();
		}
		helper.succeed();
	}

	/* a faction trader in the level with one trade, 3 gold -> bread */
	private static NpcFactionTrader factionTrader(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		Entity created = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.fromNamespaceAndPath(AncientWarfare.MOD_ID, "faction.trader")).create(level);
		check(created instanceof NpcFactionTrader, "no faction trader: " + created);
		NpcFactionTrader trader = (NpcFactionTrader) created;
		trader.keepWithoutTrades();
		trader.setNoAi(true);
		trader.getTradeList().addNewTrade();
		trader.getTradeList().get(0).setInputStack(0, new ItemStack(Items.GOLD_INGOT, 3));
		trader.getTradeList().get(0).setOutputStack(0, new ItemStack(Items.BREAD));
		Vec3 at = Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(8, 2, 8)));
		trader.moveTo(at.x, at.y, at.z, 0, 0);
		check(level.addFreshEntity(trader), "faction trader not added");
		return trader;
	}
}
