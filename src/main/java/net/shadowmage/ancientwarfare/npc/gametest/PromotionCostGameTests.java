package net.shadowmage.ancientwarfare.npc.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.automation.armoury.TileArmoury;
import net.shadowmage.ancientwarfare.automation.block.BlockWarehouseStorage;
import net.shadowmage.ancientwarfare.automation.init.AWAutomationBlocks;
import net.shadowmage.ancientwarfare.automation.tile.warehouse2.TileWarehouse;
import net.shadowmage.ancientwarfare.npc.config.AWNPCStatics;
import net.shadowmage.ancientwarfare.npc.entity.NpcBase;
import net.shadowmage.ancientwarfare.npc.entity.NpcPlayerOwned;
import net.shadowmage.ancientwarfare.npc.entity.NpcPromotionCost;
import net.shadowmage.ancientwarfare.npc.entity.NpcPromotionCost.Refusal;
import net.shadowmage.ancientwarfare.npc.entity.NpcTiers;
import net.shadowmage.ancientwarfare.npc.init.AWNPCEntities;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/*
 * Promotion cost (with the default config): tier 2 costs 5 of the owner's XP levels; tier 3 costs 10 levels and the
 * class's iron tool or weapon and 2 gold ingots, from the owner's inventory first, then the warehouse of the nearest
 * armoury that serves the NPC; nothing is taken unless all is paid; any creative player promotes for free; in survival
 * only the owner may promote. Tests that change the config set it, act and restore it within one call.
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class PromotionCostGameTests {
	private static final String TEMPLATE = "automation_empty";

	private static void check(GameTestHelper helper, boolean condition, String message) {
		if (!condition) {
			helper.fail(message);
		}
	}

	private static ServerPlayer player(GameTestHelper helper, String name) {
		ServerPlayer p = net.neoforged.neoforge.common.util.FakePlayerFactory.get(helper.getLevel(),
				new com.mojang.authlib.GameProfile(UUID.nameUUIDFromBytes(name.getBytes(java.nio.charset.StandardCharsets.UTF_8)), name));
		p.getInventory().clearContent();
		p.setGameMode(GameType.SURVIVAL);
		p.experienceLevel = 0;
		return p;
	}

	private static void floor(GameTestHelper helper) {
		for (int x = 0; x < 16; x++) {
			for (int z = 0; z < 16; z++) {
				helper.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
			}
		}
	}

	/* an owned NPC at level 10 (promotion offered) and the given tier */
	private static NpcPlayerOwned npc(GameTestHelper helper, ServerPlayer owner, String type, String cls, int tier, int x, int z) {
		NpcBase created = AWNPCEntities.createNpc(helper.getLevel(), type, cls, "");
		if (!(created instanceof NpcPlayerOwned npc)) {
			throw new GameTestAssertException("could not create " + type + " " + cls);
		}
		npc.setOwner(owner);
		npc.setFoodRemaining(6000);
		Vec3 pos = Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(x, 2, z)));
		npc.moveTo(pos.x, pos.y, pos.z, 0, 0);
		npc.setHomeAreaAtCurrentPosition();
		npc.setHomeSetByPlayer(true);
		helper.getLevel().addFreshEntity(npc);
		while (npc.getTier() < tier) {
			NpcTiers.promote(npc);
		}
		npc.getLevelingStats().setLevel(10);
		return npc;
	}

	private static NpcPlayerOwned soldier(GameTestHelper helper, ServerPlayer owner, int tier) {
		return npc(helper, owner, "combat", "soldier", tier, 12, 12);
	}

	private static int count(ServerPlayer p, net.minecraft.world.item.Item item) {
		return p.getInventory().countItem(item);
	}

	/* a warehouse with an armoury in it: control at c, storage at s, area s..s+3, armoury at a */
	private record Stock(TileWarehouse warehouse, TileArmoury armoury) {
		boolean ready() {
			return armoury.isLinked() && warehouse.getMaxStorage() > 0;
		}
	}

	private static Stock stock(GameTestHelper helper, ServerPlayer owner, BlockPos c, BlockPos s, BlockPos a) {
		helper.setBlock(c, AWAutomationBlocks.WAREHOUSE_CONTROL.get());
		helper.setBlock(s, AWAutomationBlocks.WAREHOUSE_STORAGE.get().defaultBlockState().setValue(BlockWarehouseStorage.SIZE, BlockWarehouseStorage.Size.LARGE));
		helper.setBlock(a, AWAutomationBlocks.ARMOURY.get());
		TileWarehouse warehouse = helper.getBlockEntity(c);
		warehouse.setBounds(helper.absolutePos(s), helper.absolutePos(s.offset(3, 0, 3)));
		TileArmoury armoury = helper.getBlockEntity(a);
		armoury.setOwner(owner);
		warehouse.setOwner(owner);
		return new Stock(warehouse, armoury);
	}

	private static void put(TileWarehouse w, ItemStack stack) {
		if (!w.tryAdd(stack.copy()).isEmpty()) {
			throw new GameTestAssertException("the warehouse did not take " + stack);
		}
	}

	private static final ItemStack GOLD = new ItemStack(Items.GOLD_INGOT);
	private static final ItemStack SWORD = new ItemStack(Items.IRON_SWORD);

	/* 1: tier 1 -> 2 costs 5 XP levels and no items */
	@GameTest(template = TEMPLATE, timeoutTicks = 40)
	public static void promotionTier2TakesFiveLevels(GameTestHelper helper) {
		floor(helper);
		ServerPlayer owner = player(helper, "aw_promo1");
		NpcPlayerOwned npc = soldier(helper, owner, 1);
		owner.experienceLevel = 7;
		owner.getInventory().add(new ItemStack(Items.GOLD_INGOT, 5));
		Refusal r = NpcPromotionCost.promoteBy(npc, owner);
		check(helper, r == Refusal.NONE && npc.getTier() == 2, "promoted to tier 2: " + r + ", tier " + npc.getTier());
		check(helper, owner.experienceLevel == 2, "5 levels taken: " + owner.experienceLevel);
		check(helper, count(owner, Items.GOLD_INGOT) == 5, "no items taken");
		helper.succeed();
	}

	/* 2: too little XP: refused, nothing changes */
	@GameTest(template = TEMPLATE, timeoutTicks = 40)
	public static void promotionTooLittleXpRefused(GameTestHelper helper) {
		floor(helper);
		ServerPlayer owner = player(helper, "aw_promo2");
		NpcPlayerOwned npc = soldier(helper, owner, 1);
		owner.experienceLevel = 3;
		Refusal r = NpcPromotionCost.promoteBy(npc, owner);
		check(helper, r == Refusal.XP, "refused for XP: " + r);
		check(helper, npc.getTier() == 1 && owner.experienceLevel == 3, "tier and XP unchanged: " + npc.getTier() + ", " + owner.experienceLevel);
		helper.succeed();
	}

	/* 3: tier 2 -> 3 with the items in the inventory: an iron sword and 2 gold taken, 10 levels */
	@GameTest(template = TEMPLATE, timeoutTicks = 40)
	public static void promotionTier3FromInventory(GameTestHelper helper) {
		floor(helper);
		ServerPlayer owner = player(helper, "aw_promo3");
		NpcPlayerOwned npc = soldier(helper, owner, 2);
		owner.experienceLevel = 12;
		owner.getInventory().add(SWORD.copy());
		owner.getInventory().add(new ItemStack(Items.GOLD_INGOT, 3));
		Refusal r = NpcPromotionCost.promoteBy(npc, owner);
		check(helper, r == Refusal.NONE && npc.getTier() == 3, "promoted to tier 3: " + r + ", tier " + npc.getTier());
		check(helper, owner.experienceLevel == 2, "10 levels taken: " + owner.experienceLevel);
		check(helper, count(owner, Items.IRON_SWORD) == 0 && count(owner, Items.GOLD_INGOT) == 1, "the sword and 2 gold taken: sword "
				+ count(owner, Items.IRON_SWORD) + ", gold " + count(owner, Items.GOLD_INGOT));
		helper.succeed();
	}

	/* 4: items split: 1 gold in the inventory, the sword and the second gold from the serving armoury's warehouse */
	@GameTest(template = TEMPLATE, timeoutTicks = 200)
	public static void promotionInventoryThenWarehouse(GameTestHelper helper) {
		floor(helper);
		ServerPlayer owner = player(helper, "aw_promo4");
		Stock st = stock(helper, owner, new BlockPos(1, 2, 1), new BlockPos(3, 2, 3), new BlockPos(5, 2, 5));
		NpcPlayerOwned npc = soldier(helper, owner, 2);
		helper.startSequence()
				.thenWaitUntil(() -> check(helper, st.ready(), "the armoury is linked"))
				.thenExecute(() -> {
					put(st.warehouse(), new ItemStack(Items.GOLD_INGOT, 5));
					put(st.warehouse(), SWORD);
					owner.experienceLevel = 10;
					owner.getInventory().add(new ItemStack(Items.GOLD_INGOT, 1));
					Refusal r = NpcPromotionCost.promoteBy(npc, owner);
					check(helper, r == Refusal.NONE && npc.getTier() == 3, "promoted: " + r);
					check(helper, count(owner, Items.GOLD_INGOT) == 0, "the inventory's gold is taken first");
					check(helper, st.warehouse().getCountOf(GOLD) == 4, "then 1 gold from the warehouse: " + st.warehouse().getCountOf(GOLD));
					check(helper, st.warehouse().getCountOf(SWORD) == 0, "and the sword from the warehouse");
					check(helper, owner.experienceLevel == 0, "10 levels taken");
				})
				.thenSucceed();
	}

	/* 5: items missing: refused with the missing list, nothing taken */
	@GameTest(template = TEMPLATE, timeoutTicks = 40)
	public static void promotionItemsMissingNothingTaken(GameTestHelper helper) {
		floor(helper);
		ServerPlayer owner = player(helper, "aw_promo5");
		NpcPlayerOwned npc = soldier(helper, owner, 2);
		owner.experienceLevel = 15;
		owner.getInventory().add(new ItemStack(Items.GOLD_INGOT, 1));
		NpcPromotionCost.Quote q = NpcPromotionCost.quote(npc, owner);
		check(helper, q.refusal() == Refusal.ITEMS, "quoted as items missing: " + q.refusal());
		check(helper, q.missing().size() == 2 && q.missing().get(0).item() == Items.IRON_SWORD && q.missing().get(0).count() == 1
				&& q.missing().get(1).tag() != null && q.missing().get(1).count() == 1, "missing: 1 iron sword, 1 gold: " + q.missing());
		Refusal r = NpcPromotionCost.promoteBy(npc, owner);
		check(helper, r == Refusal.ITEMS && npc.getTier() == 2, "refused: " + r);
		check(helper, owner.experienceLevel == 15 && count(owner, Items.GOLD_INGOT) == 1, "nothing taken");
		helper.succeed();
	}

	/* 6: promotion_pay_from = inventory: the warehouse stock is not used */
	@GameTest(template = TEMPLATE, timeoutTicks = 200, batch = "promotionConfig1")
	public static void promotionPayFromInventoryOnly(GameTestHelper helper) {
		floor(helper);
		ServerPlayer owner = player(helper, "aw_promo6");
		Stock st = stock(helper, owner, new BlockPos(1, 2, 1), new BlockPos(3, 2, 3), new BlockPos(5, 2, 5));
		NpcPlayerOwned npc = soldier(helper, owner, 2);
		helper.startSequence()
				.thenWaitUntil(() -> check(helper, st.ready(), "the armoury is linked"))
				.thenExecute(() -> {
					put(st.warehouse(), new ItemStack(Items.GOLD_INGOT, 5));
					put(st.warehouse(), SWORD);
					owner.experienceLevel = 10;
					String before = AWNPCStatics.promotionPayFrom;
					Refusal r;
					try {
						AWNPCStatics.promotionPayFrom = "inventory";
						r = NpcPromotionCost.promoteBy(npc, owner);
					} finally {
						AWNPCStatics.promotionPayFrom = before;
					}
					check(helper, r == Refusal.ITEMS && npc.getTier() == 2, "refused with inventory only: " + r);
					check(helper, st.warehouse().getCountOf(GOLD) == 5 && st.warehouse().getCountOf(SWORD) == 1, "the warehouse is untouched");
					//with the default, the same stock pays
					check(helper, NpcPromotionCost.promoteBy(npc, owner) == Refusal.NONE && npc.getTier() == 3, "with inventory_then_warehouse it pays");
				})
				.thenSucceed();
	}

	/* 7: no serving armoury (the NPC's Use armoury off): inventory only */
	@GameTest(template = TEMPLATE, timeoutTicks = 200)
	public static void promotionNoServingArmouryInventoryOnly(GameTestHelper helper) {
		floor(helper);
		ServerPlayer owner = player(helper, "aw_promo7");
		Stock st = stock(helper, owner, new BlockPos(1, 2, 1), new BlockPos(3, 2, 3), new BlockPos(5, 2, 5));
		NpcPlayerOwned npc = soldier(helper, owner, 2);
		npc.setUseArmoury(false);
		helper.startSequence()
				.thenWaitUntil(() -> check(helper, st.ready(), "the armoury is linked"))
				.thenExecute(() -> {
					put(st.warehouse(), new ItemStack(Items.GOLD_INGOT, 5));
					put(st.warehouse(), SWORD);
					owner.experienceLevel = 10;
					NpcPromotionCost.Quote q = NpcPromotionCost.quote(npc, owner);
					check(helper, q.warehouse() == null, "no warehouse pays for an NPC its armoury does not serve");
					check(helper, NpcPromotionCost.promoteBy(npc, owner) == Refusal.ITEMS, "refused");
					check(helper, st.warehouse().getCountOf(GOLD) == 5 && st.warehouse().getCountOf(SWORD) == 1, "the warehouse is untouched");
				})
				.thenSucceed();
	}

	/* 8: two serving armouries: the nearest one's warehouse pays */
	@GameTest(template = TEMPLATE, timeoutTicks = 200)
	public static void promotionNearestArmouryPays(GameTestHelper helper) {
		floor(helper);
		ServerPlayer owner = player(helper, "aw_promo8");
		Stock near = stock(helper, owner, new BlockPos(1, 2, 1), new BlockPos(1, 2, 3), new BlockPos(3, 2, 5));
		Stock far = stock(helper, owner, new BlockPos(14, 2, 1), new BlockPos(11, 2, 3), new BlockPos(13, 2, 5));
		NpcPlayerOwned npc = npc(helper, owner, "combat", "soldier", 2, 4, 9);
		helper.startSequence()
				.thenWaitUntil(() -> check(helper, near.ready() && far.ready(), "both armouries are linked"))
				.thenExecute(() -> {
					put(near.warehouse(), new ItemStack(Items.GOLD_INGOT, 5));
					put(near.warehouse(), SWORD);
					put(far.warehouse(), new ItemStack(Items.GOLD_INGOT, 5));
					put(far.warehouse(), SWORD);
					owner.experienceLevel = 10;
					check(helper, NpcPromotionCost.promoteBy(npc, owner) == Refusal.NONE, "promoted");
					check(helper, near.warehouse().getCountOf(GOLD) == 3 && near.warehouse().getCountOf(SWORD) == 0, "the near warehouse paid: gold "
							+ near.warehouse().getCountOf(GOLD) + ", sword " + near.warehouse().getCountOf(SWORD));
					check(helper, far.warehouse().getCountOf(GOLD) == 5 && far.warehouse().getCountOf(SWORD) == 1, "the far one did not");
				})
				.thenSucceed();
	}

	/* 9: a creative player who is not the owner promotes for free, with the banking and healing of promote */
	@GameTest(template = TEMPLATE, timeoutTicks = 40)
	public static void promotionCreativeNonOwnerFree(GameTestHelper helper) {
		floor(helper);
		ServerPlayer owner = player(helper, "aw_promo9");
		ServerPlayer creative = player(helper, "aw_promo9_creative");
		creative.setGameMode(GameType.CREATIVE);
		NpcPlayerOwned npc = soldier(helper, owner, 2);
		npc.setHealth(1F);
		creative.experienceLevel = 0;
		Refusal r = NpcPromotionCost.promoteBy(npc, creative);
		check(helper, r == Refusal.NONE && npc.getTier() == 3, "promoted: " + r + ", tier " + npc.getTier());
		check(helper, creative.experienceLevel == 0 && creative.getInventory().isEmpty(), "nothing taken");
		check(helper, npc.getLevelingStats().getLevel() == 0 && npc.getLevelingStats().getBankedLevel() > 0, "levels banked");
		check(helper, npc.getHealth() == npc.getMaxHealth(), "healed to its new max health");
		helper.succeed();
	}

	/* 10: a survival team mate (scoreboard team) may command the NPC but not promote it */
	@GameTest(template = TEMPLATE, timeoutTicks = 40)
	public static void promotionTeamMateRefused(GameTestHelper helper) {
		floor(helper);
		ServerPlayer owner = player(helper, "aw_promo10");
		ServerPlayer mate = player(helper, "aw_promo10_mate");
		Scoreboard scoreboard = helper.getLevel().getScoreboard();
		PlayerTeam team = scoreboard.getPlayerTeam("gt_promo_team");
		if (team == null) {
			team = scoreboard.addPlayerTeam("gt_promo_team");
		}
		scoreboard.addPlayerToTeam("aw_promo10", team);
		scoreboard.addPlayerToTeam("aw_promo10_mate", team);
		NpcPlayerOwned npc = soldier(helper, owner, 1);
		mate.experienceLevel = 30;
		check(helper, npc.hasCommandPermissions(mate.getUUID(), mate.getName().getString()), "the team mate may command it");
		Refusal r = NpcPromotionCost.promoteBy(npc, mate);
		check(helper, r == Refusal.OWNER && npc.getTier() == 1 && mate.experienceLevel == 30, "refused for the owner rule: " + r);
		helper.succeed();
	}

	/* 11: an enchanted, renamed or damaged iron sword is never used */
	@GameTest(template = TEMPLATE, timeoutTicks = 40)
	public static void promotionOwnGearNotTaken(GameTestHelper helper) {
		floor(helper);
		ServerPlayer owner = player(helper, "aw_promo11");
		ItemStack enchanted = SWORD.copy();
		enchanted.enchant(helper.getLevel().registryAccess().registryOrThrow(Registries.ENCHANTMENT).getHolderOrThrow(Enchantments.SHARPNESS), 1);
		ItemStack renamed = SWORD.copy();
		renamed.set(DataComponents.CUSTOM_NAME, Component.literal("Old Friend"));
		ItemStack damaged = SWORD.copy();
		damaged.setDamageValue(5);
		for (ItemStack sword : List.of(enchanted, renamed, damaged)) {
			NpcPlayerOwned npc = soldier(helper, owner, 2);
			owner.getInventory().clearContent();
			owner.getInventory().add(sword.copy());
			owner.getInventory().add(new ItemStack(Items.GOLD_INGOT, 2));
			owner.experienceLevel = 10;
			Refusal r = NpcPromotionCost.promoteBy(npc, owner);
			check(helper, r == Refusal.ITEMS && npc.getTier() == 2, "refused with only " + sword.getComponentsPatch() + ": " + r);
			check(helper, count(owner, Items.IRON_SWORD) == 1 && count(owner, Items.GOLD_INGOT) == 2 && owner.experienceLevel == 10, "nothing taken");
			npc.discard();
		}
		helper.succeed();
	}

	/* 12: bad entries are skipped and "*" applies; [0,0,0] with empty lists is free */
	@GameTest(template = TEMPLATE, timeoutTicks = 40, batch = "promotionConfig2")
	public static void promotionConfigParseAndFree(GameTestHelper helper) {
		floor(helper);
		Map<String, List<NpcPromotionCost.CostItem>> parsed = NpcPromotionCost.parse(List.of(
				"soldier=1*minecraft:no_such_item,2*#c:ingots/gold", "wizard=1*minecraft:stone", "*=0*minecraft:stone,1*minecraft:dirt",
				"soldier=1*minecraft:stone", "archer=1*minecraft:no_such_item", "garbage"), "gametest");
		check(helper, parsed.get("soldier") != null && parsed.get("soldier").size() == 1 && parsed.get("soldier").get(0).tag() != null
				&& parsed.get("soldier").get(0).count() == 2, "the bad item is skipped, the gold stays, the second soldier entry is skipped: " + parsed.get("soldier"));
		check(helper, !parsed.containsKey("wizard"), "an unknown class is skipped");
		check(helper, parsed.get("*") != null && parsed.get("*").size() == 1 && parsed.get("*").get(0).item() == Items.DIRT, "count 0 is skipped: " + parsed.get("*"));
		check(helper, !parsed.containsKey("archer"), "an entry with no usable item is dropped (so * applies)");
		ServerPlayer owner = player(helper, "aw_promo12");
		NpcPlayerOwned npc = soldier(helper, owner, 1);
		List<Integer> levels = AWNPCStatics.promotionXpLevels;
		List<String> t2 = AWNPCStatics.promotionItemsTier2;
		NpcPromotionCost.Quote q;
		Refusal r;
		try {
			AWNPCStatics.promotionXpLevels = List.of(0, 0, 0);
			AWNPCStatics.promotionItemsTier2 = List.of();
			q = NpcPromotionCost.quote(npc, owner);
			r = NpcPromotionCost.promoteBy(npc, owner);
		} finally {
			AWNPCStatics.promotionXpLevels = levels;
			AWNPCStatics.promotionItemsTier2 = t2;
		}
		check(helper, q.free() && q.levels() == 0 && q.items().isEmpty(), "free tier: " + q);
		check(helper, r == Refusal.NONE && npc.getTier() == 2, "promoted for free with 0 levels: " + r);
		helper.succeed();
	}

	/* 13: a tag cost is paid with any item of the tag (gold ingots) and not with another item */
	@GameTest(template = TEMPLATE, timeoutTicks = 40)
	public static void promotionTagCostPaidByTagItems(GameTestHelper helper) {
		floor(helper);
		ServerPlayer owner = player(helper, "aw_promo13");
		NpcPlayerOwned npc = soldier(helper, owner, 2);
		owner.experienceLevel = 10;
		owner.getInventory().add(SWORD.copy());
		owner.getInventory().add(new ItemStack(Items.IRON_INGOT, 5));
		owner.getInventory().add(new ItemStack(Items.GOLD_INGOT, 1));
		check(helper, NpcPromotionCost.promoteBy(npc, owner) == Refusal.ITEMS, "iron ingots do not count for #c:ingots/gold");
		owner.getInventory().setItem(Inventory.SLOT_OFFHAND, new ItemStack(Items.GOLD_INGOT, 1));
		check(helper, NpcPromotionCost.promoteBy(npc, owner) == Refusal.NONE && npc.getTier() == 3, "gold ingots (one in the off hand) pay");
		check(helper, count(owner, Items.IRON_INGOT) == 5 && count(owner, Items.GOLD_INGOT) == 0, "the iron stays, the gold is taken");
		helper.succeed();
	}

	/* 14: a courier, a bard and a bare legacy combat NPC use the "*" entry */
	@GameTest(template = TEMPLATE, timeoutTicks = 40)
	public static void promotionOtherNpcsUseStar(GameTestHelper helper) {
		floor(helper);
		ServerPlayer owner = player(helper, "aw_promo14");
		List<NpcPromotionCost.CostItem> star = NpcPromotionCost.entries(3).get(NpcPromotionCost.ANY);
		check(helper, star != null && !star.isEmpty(), "the default list has a * entry");
		NpcPlayerOwned courier = npc(helper, owner, "courier", "", 1, 3, 3);
		NpcPlayerOwned bard = npc(helper, owner, "bard", "", 1, 5, 3);
		NpcPlayerOwned legacy = npc(helper, owner, "combat", "", 1, 7, 3);
		for (NpcPlayerOwned n : List.of(courier, bard, legacy)) {
			check(helper, NpcPromotionCost.itemsFor(n, 3).equals(star), n.getNpcFullType() + " (class \"" + NpcPromotionCost.classWord(n) + "\") uses *");
		}
		NpcPlayerOwned soldier = soldier(helper, owner, 1);
		check(helper, !NpcPromotionCost.itemsFor(soldier, 3).equals(star), "a soldier uses its own entry");
		helper.succeed();
	}

	/* like helper.makeMockServerPlayerInLevel (a player that takes packets, so screen data can be sent), but not creative */
	private static ServerPlayer survivalPlayerWithConnection(GameTestHelper helper, String name) {
		net.minecraft.server.MinecraftServer server = helper.getLevel().getServer();
		net.minecraft.server.network.CommonListenerCookie cookie = net.minecraft.server.network.CommonListenerCookie.createInitial(
				new com.mojang.authlib.GameProfile(UUID.randomUUID(), name), false);
		ServerPlayer p = new ServerPlayer(server, helper.getLevel(), cookie.gameProfile(), cookie.clientInformation()) {
			@Override
			public boolean isSpectator() {
				return false;
			}
		};
		net.minecraft.network.Connection connection = new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.SERVERBOUND);
		new io.netty.channel.embedded.EmbeddedChannel(connection);
		server.getPlayerList().placeNewPlayer(connection, p, cookie);
		p.setGameMode(GameType.SURVIVAL);
		return p;
	}

	/*
	 * 15: the Promote tile can't be clicked while greyed, so the open screen gets the quote again when the player gains
	 * the levels: no click and no reopening needed (the container checks about once a second, 20 of its ticks)
	 */
	@GameTest(template = TEMPLATE, timeoutTicks = 40)
	public static void promotionQuoteRefreshesWhileScreenOpen(GameTestHelper helper) {
		if (net.shadowmage.ancientwarfare.gametest.GameTestSupport.skipMockServerPlayerTestWithEpicFight(helper, "promotionQuoteRefreshesWhileScreenOpen")) {
			return;
		}
		floor(helper);
		ServerPlayer owner = survivalPlayerWithConnection(helper, "aw_promo15");
		try {
			owner.setGameMode(GameType.SURVIVAL);
			owner.experienceLevel = 0;
			NpcPlayerOwned npc = soldier(helper, owner, 1);
			var container = (net.shadowmage.ancientwarfare.npc.container.ContainerNpcInventory) net.shadowmage.ancientwarfare.core.network.NetworkHandler
					.createContainerForTest(net.shadowmage.ancientwarfare.core.network.NetworkHandler.GUI_NPC_INVENTORY, owner, npc.getId(), 0, 0);
			check(helper, container != null, "the NPC screen's container was not created");
			container.sendInitData();
			check(helper, container.lastInitSent != null && !container.lastInitSent.getBoolean("promoteCanPay")
					&& "XP".equals(container.lastInitSent.getString("promoteRefusal")), "at 0 levels the sent quote is refused for XP: " + container.lastInitSent);
			owner.experienceLevel = 7;
			for (int tick = 0; tick < 25; tick++) {
				container.detectAndSendChanges();
			}
			check(helper, container.lastInitSent.getBoolean("promoteCanPay"), "after gaining 7 levels the sent quote is still: "
					+ container.lastInitSent.getString("promoteRefusal") + ", " + container.lastInitSent.getInt("promotePlayerLevels") + " levels");
			check(helper, npc.getTier() == 1 && owner.experienceLevel == 7, "nothing was paid or promoted by the refresh");
		}
		finally {
			helper.getLevel().getServer().getPlayerList().remove(owner);
		}
		helper.succeed();
	}
}
