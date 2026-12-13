package net.shadowmage.ancientwarfare.npc.gametest;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.core.init.AWCoreItems;
import net.shadowmage.ancientwarfare.npc.entity.faction.NpcFactionTrader;
import net.shadowmage.ancientwarfare.npc.trade.FactionTrade;
import net.shadowmage.ancientwarfare.npc.trade.FactionTradeList;

/*
 * Research has no function in this version. A faction trader keeps its trades in its own data, so traders placed by
 * structure templates and traders saved in old worlds could still offer the research book. Loading a trader drops
 * every trade whose output is the book or a quill and keeps the rest.
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class ResearchBookTradeGameTests {

	private static NpcFactionTrader newTrader(GameTestHelper helper) {
		Entity created = BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.fromNamespaceAndPath(AncientWarfare.MOD_ID, "faction.trader")).create(helper.getLevel());
		if (!(created instanceof NpcFactionTrader trader)) {
			throw new net.minecraft.gametest.framework.GameTestAssertException("no faction trader: " + created);
		}
		return trader;
	}

	private static FactionTrade trade(ItemStack in, ItemStack out) {
		FactionTrade t = new FactionTrade();
		t.setInputStack(0, in);
		t.setOutputStack(0, out);
		t.setMaxAvailable(6);
		t.setRefillFrequency(6000);
		return t;
	}

	@GameTest(template = "npc_empty", timeoutTicks = 20)
	public static void traderLoadedWithBookTradeOffersOnlyTheOther(GameTestHelper helper) {
		NpcFactionTrader source = newTrader(helper);
		source.keepWithoutTrades();
		FactionTradeList list = source.getTradeList();
		list.add(trade(new ItemStack(Items.EMERALD, 13), new ItemStack(AWCoreItems.RESEARCH_BOOK.get())));
		list.add(trade(new ItemStack(Items.EMERALD, 4), new ItemStack(Items.BOOK, 16)));
		CompoundTag saved = source.saveWithoutId(new CompoundTag());
		if (saved.getCompound("tradeList").getList("tradeList", net.minecraft.nbt.Tag.TAG_COMPOUND).size() != 2) {
			helper.fail("the saved data should hold both trades: " + saved.getCompound("tradeList"));
		}

		NpcFactionTrader loaded = newTrader(helper);
		loaded.load(saved);
		FactionTradeList trades = loaded.getTradeList();
		if (trades.size() != 1) {
			helper.fail("expected 1 trade after loading, found " + trades.size());
		}
		ItemStack out = trades.get(0).getOutputStack(0);
		if (!out.is(Items.BOOK) || out.getCount() != 16) {
			helper.fail("the kept trade should sell 16 books, sells " + out);
		}
		for (int i = 0; i < trades.size(); i++) {
			for (ItemStack s : trades.get(i).getOutput()) {
				if (s.is(AWCoreItems.RESEARCH_BOOK.get())) {
					helper.fail("the loaded trader still offers the research book");
				}
			}
		}
		helper.succeed();
	}

	@GameTest(template = "npc_empty", timeoutTicks = 20)
	public static void traderLoadedWithQuillTradesOffersOnlyTheOther(GameTestHelper helper) {
		NpcFactionTrader source = newTrader(helper);
		source.keepWithoutTrades();
		FactionTradeList list = source.getTradeList();
		net.minecraft.world.item.Item[] quills = {AWCoreItems.WOODEN_QUILL.get(), AWCoreItems.STONE_QUILL.get(), AWCoreItems.IRON_QUILL.get(),
				AWCoreItems.GOLD_QUILL.get(), AWCoreItems.DIAMOND_QUILL.get()};
		for (net.minecraft.world.item.Item quill : quills) {
			list.add(trade(new ItemStack(Items.EMERALD, 4), new ItemStack(quill)));
		}
		list.add(trade(new ItemStack(Items.EMERALD, 4), new ItemStack(Items.PAPER, 32)));
		CompoundTag saved = source.saveWithoutId(new CompoundTag());
		if (saved.getCompound("tradeList").getList("tradeList", net.minecraft.nbt.Tag.TAG_COMPOUND).size() != 6) {
			helper.fail("the saved data should hold all six trades: " + saved.getCompound("tradeList"));
		}

		NpcFactionTrader loaded = newTrader(helper);
		loaded.load(saved);
		FactionTradeList trades = loaded.getTradeList();
		if (trades.size() != 1) {
			helper.fail("expected 1 trade after loading, found " + trades.size());
		}
		ItemStack out = trades.get(0).getOutputStack(0);
		if (!out.is(Items.PAPER) || out.getCount() != 32) {
			helper.fail("the kept trade should sell 32 paper, sells " + out);
		}
		helper.succeed();
	}
}
