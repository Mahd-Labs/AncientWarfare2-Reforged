package net.shadowmage.ancientwarfare.npc.gametest;

import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.core.container.ContainerBase;
import net.shadowmage.ancientwarfare.core.network.NetworkHandler;
import net.shadowmage.ancientwarfare.gametest.GameTestSupport;
import net.shadowmage.ancientwarfare.npc.entity.NpcTrader;
import net.shadowmage.ancientwarfare.npc.entity.faction.NpcFactionTrader;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/*
 * A right click on a trader that opens nothing tells the player why on the action bar: a player-owned trader that is
 * hungry, or busy with another player; a faction trader busy with another player. A faction trader whose customer is
 * gone (logged out, or without its screen open) opens for the next player instead of staying locked.
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class TraderRefusalGameTests {
	private static final String TEMPLATE = "npc_empty";
	private static final String HUNGRY = "guistrings.trader.hungry";
	private static final String BUSY = "guistrings.trader.busy";

	private static void check(boolean condition, String message) {
		if (!condition) {
			throw new GameTestAssertException(message);
		}
	}

	/* a fake player that keeps the keys of what it is shown on the action bar */
	private static final class Watching extends FakePlayer {
		final List<String> bar = new ArrayList<>();

		Watching(GameTestHelper helper, String name) {
			super(helper.getLevel(), new GameProfile(UUID.nameUUIDFromBytes(name.getBytes(java.nio.charset.StandardCharsets.UTF_8)), name));
			Vec3 at = Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(7, 2, 8)));
			moveTo(at.x, at.y, at.z, 0, 0);
		}

		@Override
		public void displayClientMessage(Component message, boolean overlay) {
			if (overlay) {
				bar.add(message.getContents() instanceof TranslatableContents t ? t.getKey() : message.getString());
			}
		}
	}

	/* a player-owned trader of owner, not in the level (the click needs none), fed or not */
	private static NpcTrader ownedTrader(GameTestHelper helper, Player owner, int food) {
		Entity npc = GameTestSupport.createNpcWithStarterGear(helper.getLevel(), "trader", "", "");
		check(npc instanceof NpcTrader, "no trader NPC: " + npc);
		NpcTrader trader = (NpcTrader) npc;
		trader.setOwner(owner);
		trader.setFoodRemaining(food);
		Vec3 at = Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(8, 2, 8)));
		trader.moveTo(at.x, at.y, at.z, 0, 0);
		return trader;
	}

	/* a faction trader in the level (its screen's container finds it by id), kept without trades */
	private static NpcFactionTrader factionTrader(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		Entity created = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.fromNamespaceAndPath(AncientWarfare.MOD_ID, "faction.trader")).create(level);
		check(created instanceof NpcFactionTrader, "no faction trader: " + created);
		NpcFactionTrader trader = (NpcFactionTrader) created;
		trader.keepWithoutTrades();
		trader.setNoAi(true);
		Vec3 at = Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(8, 2, 8)));
		trader.moveTo(at.x, at.y, at.z, 0, 0);
		check(level.addFreshEntity(trader), "faction trader not added");
		return trader;
	}

	/* a hungry player-owned trader: no trade for a non-owner, as before, and the line says why */
	@GameTest(template = TEMPLATE, timeoutTicks = 20)
	public static void hungryTraderTellsTheCustomerWhy(GameTestHelper helper) {
		Watching owner = new Watching(helper, "aw_trref_owner1");
		Watching customer = new Watching(helper, "aw_trref_cust1");
		NpcTrader trader = ownedTrader(helper, owner, 0);
		customer.interactOn(trader, InteractionHand.MAIN_HAND);
		check(trader.getCustomer() == null, "a hungry trader took a customer: " + trader.getCustomer());
		check(customer.bar.equals(List.of(HUNGRY)), "action bar: " + customer.bar);
		helper.succeed();
	}

	/* a fed player-owned trader busy with one player: the second gets the busy line and the first keeps the trader */
	@GameTest(template = TEMPLATE, timeoutTicks = 20)
	public static void busyTraderTellsTheSecondCustomer(GameTestHelper helper) {
		Watching owner = new Watching(helper, "aw_trref_owner2");
		Watching first = new Watching(helper, "aw_trref_first2");
		Watching second = new Watching(helper, "aw_trref_second2");
		NpcTrader trader = ownedTrader(helper, owner, 6000);
		first.interactOn(trader, InteractionHand.MAIN_HAND);
		check(trader.getCustomer() == first && first.bar.isEmpty(), "first click: customer " + trader.getCustomer() + ", bar " + first.bar);
		second.interactOn(trader, InteractionHand.MAIN_HAND);
		check(trader.getCustomer() == first, "the second player took the trader");
		check(second.bar.equals(List.of(BUSY)), "action bar: " + second.bar);
		helper.succeed();
	}

	/* a faction trader whose customer has its trade screen open: the next player gets the busy line */
	@GameTest(template = TEMPLATE, timeoutTicks = 20, batch = "traderRefusalFaction")
	public static void factionTraderBusyTellsTheNextPlayer(GameTestHelper helper) {
		NpcFactionTrader trader = factionTrader(helper);
		try {
			Watching first = new Watching(helper, "aw_trref_first3");
			Watching second = new Watching(helper, "aw_trref_second3");
			first.interactOn(trader, InteractionHand.MAIN_HAND);
			check(trader.getCustomer() == first, "first click: customer " + trader.getCustomer());
			//the screen a real client would now have open (a fake player gets no menu from openGui)
			ContainerBase view = NetworkHandler.createContainerForTest(NetworkHandler.GUI_NPC_FACTION_TRADE_VIEW, first, trader.getId(), 0, 0);
			check(view != null, "no trade view container");
			first.containerMenu = view;
			second.interactOn(trader, InteractionHand.MAIN_HAND);
			check(trader.getCustomer() == first, "the second player took a trader in use: " + trader.getCustomer());
			check(second.bar.equals(List.of(BUSY)), "action bar: " + second.bar);
		} finally {
			trader.discard();
		}
		helper.succeed();
	}

	/*
	 * a faction trader whose customer is gone: one without the trade screen open (a disconnect leaves the trader set,
	 * since vanilla does not close the menu then), then one that was removed from the level. Each time the next player
	 * gets the trader and no line.
	 */
	@GameTest(template = TEMPLATE, timeoutTicks = 20, batch = "traderRefusalFaction")
	public static void factionTraderOpensWhenItsCustomerIsGone(GameTestHelper helper) {
		NpcFactionTrader trader = factionTrader(helper);
		try {
			Watching first = new Watching(helper, "aw_trref_first4");
			Watching second = new Watching(helper, "aw_trref_second4");
			Watching third = new Watching(helper, "aw_trref_third4");
			first.interactOn(trader, InteractionHand.MAIN_HAND);
			check(trader.getCustomer() == first, "first click: customer " + trader.getCustomer());
			//first's screen is not open (its menu is its own inventory)
			second.interactOn(trader, InteractionHand.MAIN_HAND);
			check(trader.getCustomer() == second, "screen closed: the trader stayed with " + trader.getCustomer());
			check(second.bar.isEmpty(), "screen closed: action bar " + second.bar);
			//second has the screen open but is removed, as a player who logged out
			ContainerBase view = NetworkHandler.createContainerForTest(NetworkHandler.GUI_NPC_FACTION_TRADE_VIEW, second, trader.getId(), 0, 0);
			check(view != null, "no trade view container");
			second.containerMenu = view;
			second.remove(Entity.RemovalReason.UNLOADED_WITH_PLAYER);
			third.interactOn(trader, InteractionHand.MAIN_HAND);
			check(trader.getCustomer() == third, "customer removed: the trader stayed with " + trader.getCustomer());
			check(third.bar.isEmpty(), "customer removed: action bar " + third.bar);
		} finally {
			trader.discard();
		}
		helper.succeed();
	}
}
