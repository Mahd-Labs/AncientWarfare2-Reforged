package net.shadowmage.ancientwarfare.npc.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.automation.block.BlockWarehouseStorage;
import net.shadowmage.ancientwarfare.automation.init.AWAutomationBlocks;
import net.shadowmage.ancientwarfare.automation.tile.warehouse2.TileWarehouse;
import net.shadowmage.ancientwarfare.core.inventory.ItemHashEntry;
import net.shadowmage.ancientwarfare.core.owner.ITeamViewer;
import net.shadowmage.ancientwarfare.core.owner.TeamViewerRegistry;
import net.shadowmage.ancientwarfare.npc.command.CommandRecruit;
import net.shadowmage.ancientwarfare.npc.config.AWNPCStatics;
import net.shadowmage.ancientwarfare.npc.entity.ItemPayer;
import net.shadowmage.ancientwarfare.npc.entity.NpcBase;
import net.shadowmage.ancientwarfare.npc.entity.NpcPlayerOwned;
import net.shadowmage.ancientwarfare.npc.entity.NpcPromotionCost;
import net.shadowmage.ancientwarfare.npc.entity.NpcPromotionCost.CostItem;
import net.shadowmage.ancientwarfare.npc.entity.NpcRecruits;
import net.shadowmage.ancientwarfare.npc.entity.NpcTiers;
import net.shadowmage.ancientwarfare.npc.gamedata.CapitalRecruit;
import net.shadowmage.ancientwarfare.npc.gamedata.PopulationCap;
import net.shadowmage.ancientwarfare.npc.gamedata.RecruitRefusal;
import net.shadowmage.ancientwarfare.npc.init.AWNPCBlocks;
import net.shadowmage.ancientwarfare.npc.item.ItemNpcSpawner;
import net.shadowmage.ancientwarfare.npc.tile.TileCapitalHall;
import net.shadowmage.ancientwarfare.npc.tile.TileTownHall;
import net.shadowmage.ancientwarfare.structure.gamedata.StructureEntry;
import net.shadowmage.ancientwarfare.structure.gamedata.StructureMap;
import net.shadowmage.ancientwarfare.structure.template.build.StructureBB;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/*
 * Capital recruits, the server side: a claimed capital hall's Recruit click (checks in order, payment from inventory and
 * the team's warehouse inside the town, the spawner item, delivery), the quote, the costs config and /awrecruit give.
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class CapitalRecruitGameTests {
	private static final String TEMPLATE = "npc_empty";
	private static final String NORSKA = "NorskaWalledTown";
	private static final BlockPos HALL = new BlockPos(4, 2, 4);
	private static final BlockPos STAND = new BlockPos(6, 2, 6);
	private static final String BATCH = "capitalRecruit";

	private static void check(boolean condition, String message) {
		if (!condition) {
			throw new GameTestAssertException(message);
		}
	}

	private static UUID id(String name) {
		return UUID.nameUUIDFromBytes(name.getBytes(java.nio.charset.StandardCharsets.UTF_8));
	}

	static Item food() {
		return BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath(AncientWarfare.MOD_ID, "food_bundle"));
	}

	/* the Warband's default cost, as stacks */
	static List<ItemStack> warbandCost() {
		return List.of(new ItemStack(Items.IRON_AXE), new ItemStack(Items.GOLD_INGOT, 4), new ItemStack(food()));
	}

	static ServerPlayer player(GameTestHelper helper, String name, GameType mode) {
		ServerPlayer p = net.neoforged.neoforge.common.util.FakePlayerFactory.get(helper.getLevel(), new com.mojang.authlib.GameProfile(id(name), name));
		p.getInventory().clearContent();
		p.setGameMode(mode);
		p.experienceLevel = 0;
		BlockPos at = helper.absolutePos(STAND);
		p.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
		return p;
	}

	static void give(ServerPlayer p, List<ItemStack> stacks) {
		for (ItemStack s : stacks) {
			p.getInventory().add(s.copy());
		}
	}

	static int count(ServerPlayer p, Item item) {
		return p.getInventory().countItem(item);
	}

	static int spawners(ServerPlayer p) {
		int n = 0;
		for (ItemStack s : p.getInventory().items) {
			if (s.getItem() instanceof ItemNpcSpawner) {
				n += s.getCount();
			}
		}
		return n;
	}

	/* a capital town over rel min..max with its hall at HALL; owner null: unclaimed */
	static StructureEntry town(GameTestHelper helper, String townName, BlockPos relMin, BlockPos relMax, ServerPlayer owner) {
		BlockPos min = helper.absolutePos(relMin);
		BlockPos max = helper.absolutePos(relMax);
		StructureEntry e = new StructureEntry(new StructureBB(min, max), townName, 300, min.getX() >> 4, min.getZ() >> 4);
		StructureMap.get(helper.getLevel()).setGeneratedAt(helper.getLevel(), min.getX(), min.getZ(), e, false);
		helper.setBlock(HALL, AWNPCBlocks.CAPITAL_HALL.get());
		TileCapitalHall hall = helper.getBlockEntity(HALL);
		hall.setCapital(townName, min, max);
		e.setCapitalHallPos(helper.absolutePos(HALL));
		if (owner != null) {
			e.setCapitalOwner(owner.getUUID(), owner.getGameProfile().getName());
			hall.setOwner(owner);
		}
		return e;
	}

	static StructureEntry norska(GameTestHelper helper, ServerPlayer owner) {
		return town(helper, NORSKA, new BlockPos(0, 1, 0), new BlockPos(15, 10, 15), owner);
	}

	static TileCapitalHall hall(GameTestHelper helper) {
		return helper.getBlockEntity(HALL);
	}

	private static void floor(GameTestHelper helper) {
		for (int x = 0; x < 16; x++) {
			for (int z = 0; z < 16; z++) {
				helper.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
			}
		}
	}

	/* a warehouse: controller at c, one large storage block at s (its bounds), owned by owner */
	private static TileWarehouse warehouse(GameTestHelper helper, ServerPlayer owner, BlockPos c, BlockPos s) {
		helper.setBlock(c, AWAutomationBlocks.WAREHOUSE_CONTROL.get());
		helper.setBlock(s, AWAutomationBlocks.WAREHOUSE_STORAGE.get().defaultBlockState().setValue(BlockWarehouseStorage.SIZE, BlockWarehouseStorage.Size.LARGE));
		TileWarehouse w = helper.getBlockEntity(c);
		w.setBounds(helper.absolutePos(s), helper.absolutePos(s));
		w.setOwner(owner);
		return w;
	}

	private static void put(TileWarehouse w, ItemStack stack) {
		check(w.tryAdd(stack.copy()).isEmpty(), "the warehouse did not take " + stack);
	}

	private static NpcBase npcOf(GameTestHelper helper, ItemStack spawner) {
		NpcBase npc = ItemNpcSpawner.createNpcFromItem(helper.getLevel(), spawner);
		check(npc != null, "no NPC from " + spawner);
		return npc;
	}

	static void retire(StructureEntry e) {
		CapitalClaimGameTests.retire(e);
	}

	private static void team(GameTestHelper helper, String teamName, String... names) {
		Scoreboard scoreboard = helper.getLevel().getScoreboard();
		PlayerTeam team = scoreboard.getPlayerTeam(teamName);
		if (team == null) {
			team = scoreboard.addPlayerTeam(teamName);
		}
		for (String n : names) {
			scoreboard.addPlayerToTeam(n, team);
		}
	}

	/* G1, G23: the owner with the Warband items gets one spawner, exactly those items are taken; the item is a classed, empty-handed tier 1 recruit */
	@GameTest(template = TEMPLATE, batch = BATCH)
	public static void recruitOwnerGetsSpawner(GameTestHelper helper) {
		ServerPlayer owner = player(helper, "aw_rec_owner1", GameType.SURVIVAL);
		StructureEntry e = norska(helper, owner);
		try {
			give(owner, warbandCost());
			owner.getInventory().add(new ItemStack(Items.GOLD_INGOT, 3)); //3 more: 4 of 7 are taken
			CapitalRecruit.Result r = CapitalRecruit.recruit(hall(helper), owner, NpcRecruits.WARBAND);
			check(r.refusal() == RecruitRefusal.NONE && !r.dropped(), "refused: " + r.refusal());
			check(count(owner, Items.IRON_AXE) == 0 && count(owner, Items.GOLD_INGOT) == 3 && count(owner, food()) == 0, "taken: axe " + count(owner, Items.IRON_AXE)
					+ ", gold left " + count(owner, Items.GOLD_INGOT) + ", food " + count(owner, food()));
			check(spawners(owner) == 1, "spawners: " + spawners(owner));
			NpcBase npc = npcOf(helper, r.item());
			check("soldier".equals(npc.getNpcClass()) && NpcRecruits.WARBAND.equals(npc.getRecruitKind()) && npc.getTier() == 1 && npc.getLevelingStats().getLevel() == 0,
					"stored: class " + npc.getNpcClass() + " kind " + npc.getRecruitKind() + " tier " + npc.getTier() + " level " + npc.getLevelingStats().getLevel());
			for (EquipmentSlot slot : EquipmentSlot.values()) {
				check(npc.getItemBySlot(slot).isEmpty(), "equipment in " + slot + ": " + npc.getItemBySlot(slot));
			}
			//G23: a Knight from the hall's item against a crafted soldier spawner's NPC
			NpcBase knight = npcOf(helper, CapitalRecruit.recruitItem(helper.getLevel(), NpcRecruits.KNIGHT, 1));
			NpcBase plain = npcOf(helper, ItemNpcSpawner.getStackForNpcType("combat", "soldier"));
			check("soldier".equals(knight.getNpcClass()) && NpcRecruits.KNIGHT.equals(knight.getRecruitKind()) && knight.getTier() == 1, "knight: " + knight.getNpcClass() + " " + knight.getRecruitKind());
			double armour = NpcRecruits.profile(NpcRecruits.KNIGHT).get(NpcRecruits.ARMOUR);
			check(Math.abs(knight.getAttributeValue(Attributes.ARMOR) - plain.getAttributeValue(Attributes.ARMOR) - armour) < 1e-6,
					"knight armour " + knight.getAttributeValue(Attributes.ARMOR) + ", plain soldier " + plain.getAttributeValue(Attributes.ARMOR) + " + " + armour);
			check(knight.getMainHandItem().isEmpty() && plain.getMainHandItem().isEmpty(), "hands: knight " + knight.getMainHandItem() + ", crafted soldier " + plain.getMainHandItem());
			helper.succeed();
		}
		finally {
			retire(e);
		}
	}

	/* G2, G19: a scoreboard teammate may recruit; a stranger gets SIDE and keeps everything; the entry's owner wins over the hall's */
	@GameTest(template = TEMPLATE, batch = BATCH)
	public static void recruitSideFromTheEntry(GameTestHelper helper) {
		ServerPlayer owner = player(helper, "aw_rec_owner2", GameType.SURVIVAL);
		ServerPlayer mate = player(helper, "aw_rec_mate2", GameType.SURVIVAL);
		ServerPlayer stranger = player(helper, "aw_rec_stranger2", GameType.SURVIVAL);
		team(helper, "gt_rec_team2", "aw_rec_owner2", "aw_rec_mate2");
		StructureEntry e = norska(helper, owner);
		try {
			give(mate, warbandCost());
			check(CapitalRecruit.recruit(hall(helper), mate, NpcRecruits.WARBAND).refusal() == RecruitRefusal.NONE && spawners(mate) == 1, "the teammate was refused");
			give(stranger, warbandCost());
			RecruitRefusal r = CapitalRecruit.recruit(hall(helper), stranger, NpcRecruits.WARBAND).refusal();
			check(r == RecruitRefusal.SIDE && count(stranger, Items.GOLD_INGOT) == 4 && count(stranger, Items.IRON_AXE) == 1 && spawners(stranger) == 0, "stranger: " + r);
			//G19: the hall's owner says stranger, the entry says owner: the entry wins
			hall(helper).setOwner(stranger);
			check(CapitalRecruit.check(hall(helper), stranger, NpcRecruits.WARBAND) == RecruitRefusal.SIDE, "the hall's owner counted");
			give(owner, warbandCost());
			check(CapitalRecruit.recruit(hall(helper), owner, NpcRecruits.WARBAND).refusal() == RecruitRefusal.NONE, "the entry's owner was refused");
			helper.succeed();
		}
		finally {
			retire(e);
		}
	}

	/* G3, G4: unclaimed, Undead (no unit), a normal town hall, a forged word */
	@GameTest(template = TEMPLATE, batch = BATCH)
	public static void recruitRefusalsInOrder(GameTestHelper helper) {
		ServerPlayer owner = player(helper, "aw_rec_owner3", GameType.SURVIVAL);
		StructureEntry e = norska(helper, null);
		try {
			give(owner, warbandCost());
			check(CapitalRecruit.recruit(hall(helper), owner, NpcRecruits.WARBAND).refusal() == RecruitRefusal.UNCLAIMED, "unclaimed");
			e.setCapitalOwner(owner.getUUID(), owner.getGameProfile().getName());
			RecruitRefusal forged = CapitalRecruit.recruit(hall(helper), owner, NpcRecruits.WIZARD).refusal();
			check(forged == RecruitRefusal.WRONG_UNIT && count(owner, Items.GOLD_INGOT) == 4 && spawners(owner) == 0, "forged wizard at Norska: " + forged);
			e.name = "UndeadWalledGraveyard";
			hall(helper).setCapital("UndeadWalledGraveyard", e.getBB().min, e.getBB().max);
			check(CapitalRecruit.recruit(hall(helper), owner, NpcRecruits.WARBAND).refusal() == RecruitRefusal.NO_UNIT, "undead");
			helper.setBlock(new BlockPos(10, 2, 10), AWNPCBlocks.TOWN_HALL.get());
			TileTownHall normal = helper.getBlockEntity(new BlockPos(10, 2, 10));
			check(CapitalRecruit.recruit(normal, owner, NpcRecruits.WARBAND).refusal() == RecruitRefusal.NOT_CAPITAL, "normal hall");
			check(count(owner, Items.GOLD_INGOT) == 4 && spawners(owner) == 0, "something was taken or given");
			helper.succeed();
		}
		finally {
			retire(e);
		}
	}

	/* G13: recruiting switched off */
	@GameTest(template = TEMPLATE, batch = "capitalRecruitOff")
	public static void recruitOff(GameTestHelper helper) {
		ServerPlayer owner = player(helper, "aw_rec_owner13", GameType.SURVIVAL);
		StructureEntry e = norska(helper, owner);
		boolean was = AWNPCStatics.capitalRecruitsEnabled;
		try {
			give(owner, warbandCost());
			AWNPCStatics.capitalRecruitsEnabled = false;
			RecruitRefusal r = CapitalRecruit.recruit(hall(helper), owner, NpcRecruits.WARBAND).refusal();
			check(r == RecruitRefusal.OFF && spawners(owner) == 0 && count(owner, Items.GOLD_INGOT) == 4, "off: " + r);
			helper.succeed();
		}
		finally {
			AWNPCStatics.capitalRecruitsEnabled = was;
			retire(e);
		}
	}

	/* G5: FAR; one warehouse search per 20 ticks, the second click reuses it; a broken warehouse inside the window: inventory only */
	@GameTest(template = TEMPLATE, batch = BATCH, timeoutTicks = 200)
	public static void recruitFarAndOneSearchPerWindow(GameTestHelper helper) {
		ServerPlayer owner = player(helper, "aw_rec_owner5", GameType.SURVIVAL);
		StructureEntry e = norska(helper, owner);
		TileWarehouse w = warehouse(helper, owner, new BlockPos(10, 2, 10), new BlockPos(12, 2, 12));
		int[] before = new int[1];
		helper.startSequence()
				.thenWaitUntil(() -> check(w.getMaxStorage() > 0, "warehouse storage not ready"))
				.thenExecute(() -> {
					give(owner, warbandCost());
					owner.moveTo(owner.getX() + 9, owner.getY(), owner.getZ());
					check(CapitalRecruit.recruit(hall(helper), owner, NpcRecruits.WARBAND).refusal() == RecruitRefusal.FAR, "9 blocks off was not FAR");
					BlockPos at = helper.absolutePos(STAND);
					owner.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
					owner.getInventory().clearContent();
					for (ItemStack s : warbandCost()) {
						s.setCount(s.getCount() * 2);
						put(w, s);
					}
					hall(helper).recruitLookups.clear();
					check(CapitalRecruit.recruit(hall(helper), owner, NpcRecruits.WARBAND).refusal() == RecruitRefusal.NONE, "first click from the warehouse");
					before[0] = hall(helper).recruitChunkLookups;
				})
				.thenIdle(5)
				.thenExecute(() -> {
					check(CapitalRecruit.recruit(hall(helper), owner, NpcRecruits.WARBAND).refusal() == RecruitRefusal.NONE, "second click 5 ticks later");
					check(hall(helper).recruitChunkLookups == before[0], "the second click searched again: " + (hall(helper).recruitChunkLookups - before[0]) + " chunk lookups");
					check(w.getCountOf(new ItemStack(Items.GOLD_INGOT)) == 0, "both clicks paid from the warehouse");
					put(w, new ItemStack(Items.GOLD_INGOT, 4));
					helper.setBlock(new BlockPos(10, 2, 10), Blocks.AIR);
					give(owner, warbandCost());
					check(CapitalRecruit.recruit(hall(helper), owner, NpcRecruits.WARBAND).refusal() == RecruitRefusal.NONE, "third click, inventory");
					check(count(owner, Items.GOLD_INGOT) == 0 && hall(helper).recruitChunkLookups == before[0], "paid from the inventory without a new search: gold "
							+ count(owner, Items.GOLD_INGOT) + ", lookups +" + (hall(helper).recruitChunkLookups - before[0]));
					retire(e);
				})
				.thenSucceed();
	}

	/* G6: one item short: ITEMS, inventory and warehouse unchanged */
	@GameTest(template = TEMPLATE, batch = BATCH)
	public static void recruitShortByOne(GameTestHelper helper) {
		ServerPlayer owner = player(helper, "aw_rec_owner6", GameType.SURVIVAL);
		StructureEntry e = norska(helper, owner);
		try {
			owner.getInventory().add(new ItemStack(Items.IRON_AXE));
			owner.getInventory().add(new ItemStack(Items.GOLD_INGOT, 3));
			owner.getInventory().add(new ItemStack(food()));
			RecruitRefusal r = CapitalRecruit.recruit(hall(helper), owner, NpcRecruits.WARBAND).refusal();
			check(r == RecruitRefusal.ITEMS && count(owner, Items.GOLD_INGOT) == 3 && count(owner, Items.IRON_AXE) == 1 && count(owner, food()) == 1 && spawners(owner) == 0, "short: " + r);
			CompoundTag q = CapitalRecruit.quote(hall(helper), owner);
			check("ITEMS".equals(q.getString("refusal")), "quote refusal " + q.getString("refusal"));
			helper.succeed();
		}
		finally {
			retire(e);
		}
	}

	/* G7, G18: part from the inventory, the rest from a teammate's warehouse inside the town; the quote's have-counts include the warehouse */
	@GameTest(template = TEMPLATE, batch = BATCH, timeoutTicks = 200)
	public static void recruitInventoryThenTeammateWarehouse(GameTestHelper helper) {
		ServerPlayer owner = player(helper, "aw_rec_owner7", GameType.SURVIVAL);
		ServerPlayer mate = player(helper, "aw_rec_mate7", GameType.SURVIVAL);
		team(helper, "gt_rec_team7", "aw_rec_owner7", "aw_rec_mate7");
		StructureEntry e = norska(helper, owner);
		TileWarehouse w = warehouse(helper, mate, new BlockPos(10, 2, 10), new BlockPos(12, 2, 12));
		helper.startSequence()
				.thenWaitUntil(() -> check(w.getMaxStorage() > 0, "warehouse storage not ready"))
				.thenExecute(() -> {
					put(w, new ItemStack(Items.GOLD_INGOT, 5));
					put(w, new ItemStack(food(), 2));
					owner.getInventory().add(new ItemStack(Items.IRON_AXE));
					owner.getInventory().add(new ItemStack(Items.GOLD_INGOT, 1));
					CompoundTag q = CapitalRecruit.quote(hall(helper), owner);
					ListTag items = q.getList("items", Tag.TAG_COMPOUND);
					Map<String, Integer> have = new HashMap<>();
					for (int i = 0; i < items.size(); i++) {
						have.put(items.getCompound(i).getString("id"), items.getCompound(i).getInt("have"));
					}
					check("NONE".equals(q.getString("refusal")) && q.contains("warehouse") && "aw_rec_mate7".equals(q.getString("warehouseOwner"))
							&& "inventory_then_warehouse".equals(q.getString("payFrom")) && q.contains("pop") && q.contains("cap") && "aw_rec_owner7".equals(q.getString("holder"))
							&& !q.getBoolean("free") && NpcRecruits.WARBAND.equals(q.getString("unit")), "quote: " + q);
					check(have.getOrDefault("#c:ingots/gold", -1) == 6 && have.getOrDefault("minecraft:iron_axe", -1) == 1, "have-counts: " + have);
					RecruitRefusal r = CapitalRecruit.recruit(hall(helper), owner, NpcRecruits.WARBAND).refusal();
					check(r == RecruitRefusal.NONE, "refused " + r);
					check(count(owner, Items.IRON_AXE) == 0 && count(owner, Items.GOLD_INGOT) == 0, "inventory first: axe " + count(owner, Items.IRON_AXE) + " gold " + count(owner, Items.GOLD_INGOT));
					check(w.getCountOf(new ItemStack(Items.GOLD_INGOT)) == 2 && w.getCountOf(new ItemStack(food())) == 1, "warehouse: gold "
							+ w.getCountOf(new ItemStack(Items.GOLD_INGOT)) + " food " + w.getCountOf(new ItemStack(food())));
					retire(e);
				})
				.thenSucceed();
	}

	/*
	 * G8, G25, G26: a controller outside the town is ignored (even with storage inside); a stranger's warehouse nearer the
	 * hall is skipped; of two own ones the nearest pays, a tie goes to the lowest x; a controller inside with storage
	 * outside pays and the quote names its owner.
	 */
	@GameTest(template = TEMPLATE, batch = BATCH, timeoutTicks = 200)
	public static void recruitWarehouseChoice(GameTestHelper helper) {
		ServerPlayer owner = player(helper, "aw_rec_owner8", GameType.SURVIVAL);
		ServerPlayer stranger = player(helper, "aw_rec_stranger8", GameType.SURVIVAL);
		//the town: x 0..9 of the test area
		StructureEntry e = town(helper, NORSKA, new BlockPos(0, 1, 0), new BlockPos(9, 10, 15), owner);
		TileWarehouse outside = warehouse(helper, owner, new BlockPos(12, 2, 4), new BlockPos(5, 2, 1)); //controller outside, storage inside
		TileWarehouse strangers = warehouse(helper, stranger, new BlockPos(4, 2, 6), new BlockPos(1, 2, 13)); //nearest to the hall
		TileWarehouse tieLowX = warehouse(helper, owner, new BlockPos(1, 2, 8), new BlockPos(13, 2, 13)); //storage outside the town
		TileWarehouse tieHighX = warehouse(helper, owner, new BlockPos(7, 2, 8), new BlockPos(13, 2, 1));
		TileWarehouse farOwn = warehouse(helper, owner, new BlockPos(4, 2, 14), new BlockPos(1, 2, 1));
		helper.startSequence()
				.thenWaitUntil(() -> check(outside.getMaxStorage() > 0 && strangers.getMaxStorage() > 0 && tieLowX.getMaxStorage() > 0 && tieHighX.getMaxStorage() > 0
						&& farOwn.getMaxStorage() > 0, "storage not ready"))
				.thenExecute(() -> {
					hall(helper).recruitLookups.clear();
					net.shadowmage.ancientwarfare.automation.tile.warehouse2.TileWarehouseBase chosen = CapitalRecruit.warehouseFor(hall(helper), owner);
					check(chosen == tieLowX, "chosen " + (chosen == null ? "none" : helper.relativePos(chosen.getBlockPos())) + ", expected the tie's lowest x at 1 2 8");
					CompoundTag q = CapitalRecruit.quote(hall(helper), owner);
					check("aw_rec_owner8".equals(q.getString("warehouseOwner")), "quote owner " + q.getString("warehouseOwner"));
					helper.setBlock(new BlockPos(1, 2, 8), Blocks.AIR);
					helper.setBlock(new BlockPos(7, 2, 8), Blocks.AIR);
					hall(helper).recruitLookups.clear();
					chosen = CapitalRecruit.warehouseFor(hall(helper), owner);
					check(chosen == farOwn, "without the tie: chosen " + (chosen == null ? "none" : helper.relativePos(chosen.getBlockPos())) + ", expected 4 2 14");
					helper.setBlock(new BlockPos(4, 2, 14), Blocks.AIR);
					hall(helper).recruitLookups.clear();
					check(CapitalRecruit.warehouseFor(hall(helper), owner) == null, "the outside or the stranger's warehouse was chosen");
					retire(e);
				})
				.thenSucceed();
	}

	/* G9: a warehouse that gives less than it counted: everything goes back, the payment fails (the shared payer recruiting uses) */
	@GameTest(template = TEMPLATE, batch = BATCH)
	public static void recruitShortWarehouseRefunds(GameTestHelper helper) {
		ServerPlayer owner = player(helper, "aw_rec_owner9", GameType.SURVIVAL);
		owner.getInventory().add(new ItemStack(Items.IRON_AXE));
		owner.getInventory().add(new ItemStack(food()));
		ItemStack gold = new ItemStack(Items.GOLD_INGOT);
		int[] stock = {4};
		int[] back = {0};
		ItemPayer.Stock lying = new ItemPayer.Stock() {
			@Override
			public Map<ItemHashEntry, Integer> storedKinds() {
				return Map.of(new ItemHashEntry(gold), 4);
			}

			@Override
			public int decreaseCountOf(ItemStack kind, int n) {
				int given = Math.min(2, n); //says 4, gives 2
				stock[0] -= given;
				return given;
			}

			@Override
			public ItemStack tryAdd(ItemStack s) {
				back[0] += s.getCount();
				stock[0] += s.getCount();
				return ItemStack.EMPTY;
			}
		};
		List<CostItem> cost = CapitalRecruit.costOf(NpcRecruits.WARBAND);
		check(!ItemPayer.pay(owner, lying, cost), "paid with a short warehouse");
		check(count(owner, Items.IRON_AXE) == 1 && count(owner, food()) == 1 && stock[0] == 4 && back[0] == 2, "not all put back: axe " + count(owner, Items.IRON_AXE)
				+ " food " + count(owner, food()) + " stock " + stock[0] + " returned " + back[0]);
		helper.succeed();
	}

	/* G10: recruit_pay_from = inventory: the warehouse is never touched */
	@GameTest(template = TEMPLATE, batch = "capitalRecruitPayFrom", timeoutTicks = 200)
	public static void recruitPayFromInventoryOnly(GameTestHelper helper) {
		ServerPlayer owner = player(helper, "aw_rec_owner10", GameType.SURVIVAL);
		StructureEntry e = norska(helper, owner);
		TileWarehouse w = warehouse(helper, owner, new BlockPos(10, 2, 10), new BlockPos(12, 2, 12));
		helper.startSequence()
				.thenWaitUntil(() -> check(w.getMaxStorage() > 0, "storage not ready"))
				.thenExecute(() -> {
					String was = AWNPCStatics.recruitPayFrom;
					try {
						for (ItemStack s : warbandCost()) {
							put(w, s);
						}
						AWNPCStatics.recruitPayFrom = "inventory";
						hall(helper).recruitLookups.clear();
						RecruitRefusal r = CapitalRecruit.recruit(hall(helper), owner, NpcRecruits.WARBAND).refusal();
						check(r == RecruitRefusal.ITEMS && w.getCountOf(new ItemStack(Items.GOLD_INGOT)) == 4, "inventory only: " + r);
						check(!CapitalRecruit.quote(hall(helper), owner).contains("warehouse"), "the quote names a warehouse");
					}
					finally {
						AWNPCStatics.recruitPayFrom = was;
						retire(e);
					}
				})
				.thenSucceed();
	}

	/* G11: survival at the cap: POP, nothing taken; creative at the cap: allowed, free */
	@GameTest(template = TEMPLATE, batch = "capitalRecruitPop")
	public static void recruitPopulationCap(GameTestHelper helper) {
		ServerPlayer owner = player(helper, "aw_rec_owner11", GameType.SURVIVAL);
		StructureEntry e = norska(helper, owner);
		int base = AWNPCStatics.townNpcCapBase, max = AWNPCStatics.townNpcCapMax, none = AWNPCStatics.noConquestNpcCap, per = AWNPCStatics.conquestNpcPerClaim;
		try {
			AWNPCStatics.townNpcCapBase = 0;
			AWNPCStatics.townNpcCapMax = 0;
			AWNPCStatics.noConquestNpcCap = 0;
			AWNPCStatics.conquestNpcPerClaim = 0;
			check(PopulationCap.capFor(helper.getLevel(), owner.getUUID()) == 0, "cap " + PopulationCap.capFor(helper.getLevel(), owner.getUUID()));
			give(owner, warbandCost());
			RecruitRefusal r = CapitalRecruit.recruit(hall(helper), owner, NpcRecruits.WARBAND).refusal();
			check(r == RecruitRefusal.POP && count(owner, Items.GOLD_INGOT) == 4 && spawners(owner) == 0, "survival at the cap: " + r);
			owner.setGameMode(GameType.CREATIVE);
			r = CapitalRecruit.recruit(hall(helper), owner, NpcRecruits.WARBAND).refusal();
			check(r == RecruitRefusal.NONE && count(owner, Items.GOLD_INGOT) == 4 && spawners(owner) == 1, "creative at the cap: " + r + ", gold " + count(owner, Items.GOLD_INGOT));
			check(CapitalRecruit.quote(hall(helper), owner).getBoolean("free"), "creative quote not free");
			helper.succeed();
		}
		finally {
			AWNPCStatics.townNpcCapBase = base;
			AWNPCStatics.townNpcCapMax = max;
			AWNPCStatics.noConquestNpcCap = none;
			AWNPCStatics.conquestNpcPerClaim = per;
			owner.setGameMode(GameType.SURVIVAL);
			retire(e);
		}
	}

	/* G12: a full inventory: the spawner lies at the player's feet, for that player */
	@GameTest(template = TEMPLATE, batch = BATCH)
	public static void recruitFullInventoryDrops(GameTestHelper helper) {
		ServerPlayer owner = player(helper, "aw_rec_owner12", GameType.SURVIVAL);
		StructureEntry e = norska(helper, owner);
		try {
			give(owner, warbandCost());
			for (int i = 0; i < owner.getInventory().items.size(); i++) {
				if (owner.getInventory().items.get(i).isEmpty()) {
					owner.getInventory().items.set(i, new ItemStack(Items.DIRT, 64));
				}
			}
			//the cost frees slots when taken: fill them again by paying from a full off hand is not possible, so take the cost first
			CapitalRecruit.Result r = CapitalRecruit.recruit(hall(helper), owner, NpcRecruits.WARBAND);
			check(r.refusal() == RecruitRefusal.NONE, "refused " + r.refusal());
			if (!r.dropped()) {
				//the paid slots took the spawner: fill everything and deliver another one directly
				for (int i = 0; i < owner.getInventory().items.size(); i++) {
					if (owner.getInventory().items.get(i).isEmpty() || owner.getInventory().items.get(i).getItem() instanceof ItemNpcSpawner) {
						owner.getInventory().items.set(i, new ItemStack(Items.DIRT, 64));
					}
				}
				check(CapitalRecruit.deliver(owner, CapitalRecruit.recruitItem(helper.getLevel(), NpcRecruits.WARBAND, 1)), "a full inventory took the spawner");
			}
			List<ItemEntity> drops = helper.getLevel().getEntitiesOfClass(ItemEntity.class, owner.getBoundingBox().inflate(1), d -> d.getItem().getItem() instanceof ItemNpcSpawner);
			check(drops.size() == 1 && owner.getUUID().equals(drops.get(0).getTarget()), "drops at the feet: " + drops.size() + (drops.isEmpty() ? "" : ", target " + drops.get(0).getTarget()));
			drops.forEach(net.minecraft.world.entity.Entity::discard);
			helper.succeed();
		}
		finally {
			retire(e);
		}
	}

	/* G14: the costs config */
	@GameTest(template = TEMPLATE, batch = "capitalRecruitCosts")
	public static void recruitCostsParse(GameTestHelper helper) {
		List<String> was = AWNPCStatics.recruitCosts;
		try {
			Map<String, List<CostItem>> defaults = NpcPromotionCost.parse(AWNPCStatics.RECRUIT_COSTS_DEFAULT, "t", NpcRecruits.KINDS::contains, "unit", CapitalRecruit.MAX_KINDS);
			check(defaults.keySet().equals(Set.copyOf(NpcRecruits.KINDS)), "defaults: " + defaults.keySet());
			AWNPCStatics.recruitCosts = List.of(
					"knight=nonsense", //bad: falls back
					"warband=1*minecraft:dirt,1*minecraft:stone,1*minecraft:sand,1*minecraft:gravel,1*minecraft:clay_ball,1*minecraft:flint,1*minecraft:stick", //7 kinds
					"wizard=0*minecraft:dirt", "wizard=65*minecraft:dirt", //counts out of range (both entries dropped)
					"sapper=2*minecraft:dirt", "sapper=3*minecraft:stone", //duplicate: the first counts
					"dragon=1*minecraft:dirt"); //unknown word
			Map<String, List<CostItem>> c = CapitalRecruit.costs();
			for (String kind : List.of(NpcRecruits.KNIGHT, NpcRecruits.WARBAND, NpcRecruits.WIZARD)) {
				check(c.get(kind).equals(defaults.get(kind)), kind + " did not fall back to its default: " + c.get(kind));
			}
			check(c.get(NpcRecruits.SAPPER).size() == 1 && c.get(NpcRecruits.SAPPER).get(0).count() == 2 && c.get(NpcRecruits.SAPPER).get(0).item() == Items.DIRT, "sapper: " + c.get(NpcRecruits.SAPPER));
			AWNPCStatics.recruitCosts = List.of("knight=1*#aw_gametest:no_such_tag");
			List<CostItem> tagged = CapitalRecruit.costOf(NpcRecruits.KNIGHT);
			check(tagged.size() == 1 && tagged.get(0).tag() != null, "unknown tag not kept: " + tagged);
			ServerPlayer p = player(helper, "aw_rec_owner14", GameType.SURVIVAL);
			p.getInventory().add(new ItemStack(Items.DIRT, 64));
			check(!ItemPayer.missing(p, null, tagged).isEmpty(), "an unknown tag was paid");
			AWNPCStatics.recruitCosts = List.of();
			for (String kind : NpcRecruits.KINDS) {
				check(!CapitalRecruit.costOf(kind).isEmpty(), kind + " is free");
			}
			helper.succeed();
		}
		finally {
			AWNPCStatics.recruitCosts = was;
		}
	}

	/* G15: /awrecruit give: equal to the hall's item, 16 in one stack, count 0 refused, an unknown word */
	@GameTest(template = TEMPLATE, batch = BATCH)
	public static void recruitGiveCommand(GameTestHelper helper) throws Exception {
		ServerPlayer owner = player(helper, "aw_rec_owner15", GameType.SURVIVAL);
		StructureEntry e = norska(helper, owner);
		try {
			give(owner, warbandCost());
			ItemStack fromHall = CapitalRecruit.recruit(hall(helper), owner, NpcRecruits.WARBAND).item();
			owner.getInventory().clearContent();
			var source = helper.getLevel().getServer().createCommandSourceStack().withSuppressedOutput();
			check(CommandRecruit.give(source, List.of(owner), "warband", 16) == 1, "give failed");
			ItemStack got = owner.getInventory().items.stream().filter(s -> s.getItem() instanceof ItemNpcSpawner).findFirst().orElse(ItemStack.EMPTY);
			check(got.getCount() == 16 && spawners(owner) == 16 && ItemStack.isSameItemSameComponents(got, fromHall), "16 in one stack, same as the hall's: " + got + " (" + spawners(owner) + ")");
			check(CommandRecruit.give(source, List.of(owner), "dragon", 1) == 0 && spawners(owner) == 16, "an unknown word gave something");
			var dispatcher = helper.getLevel().getServer().getCommands().getDispatcher();
			var parsed = dispatcher.parse("awrecruit give " + owner.getGameProfile().getName() + " warband 0", source);
			boolean refused;
			try {
				dispatcher.execute(parsed);
				refused = false;
			} catch (com.mojang.brigadier.exceptions.CommandSyntaxException ex) {
				refused = true;
			}
			check(refused && spawners(owner) == 16, "count 0 was not refused");
			helper.succeed();
		}
		finally {
			retire(e);
		}
	}

	/* G24: two clicks in the same tick with stock for one: one item, the second ITEMS, nothing below zero */
	@GameTest(template = TEMPLATE, batch = BATCH)
	public static void recruitTwoClicksOneStock(GameTestHelper helper) {
		ServerPlayer owner = player(helper, "aw_rec_owner24", GameType.SURVIVAL);
		StructureEntry e = norska(helper, owner);
		try {
			give(owner, warbandCost());
			RecruitRefusal a = CapitalRecruit.recruit(hall(helper), owner, NpcRecruits.WARBAND).refusal();
			RecruitRefusal b = CapitalRecruit.recruit(hall(helper), owner, NpcRecruits.WARBAND).refusal();
			check(a == RecruitRefusal.NONE && b == RecruitRefusal.ITEMS && spawners(owner) == 1 && count(owner, Items.GOLD_INGOT) == 0, "clicks " + a + ", " + b + ", spawners " + spawners(owner));
			helper.succeed();
		}
		finally {
			retire(e);
		}
	}

	/* G29: a friend who is not a teammate: SIDE, the cost without have-counts, no warehouse, pop or cap; a forged click takes nothing */
	@GameTest(template = TEMPLATE, batch = "capitalRecruitFriend")
	public static void recruitFriendSeesOnlyTheCost(GameTestHelper helper) {
		ServerPlayer owner = player(helper, "aw_rec_owner29", GameType.SURVIVAL);
		ServerPlayer friend = player(helper, "aw_rec_friend29", GameType.SURVIVAL);
		ITeamViewer viewer = CapitalClaimGameTests.stub(Set.of(owner.getUUID()), Set.of(friend.getUUID()));
		TeamViewerRegistry.registerTeamViewer(viewer);
		StructureEntry e = norska(helper, owner);
		try {
			give(friend, warbandCost());
			CompoundTag q = CapitalRecruit.quote(hall(helper), friend);
			ListTag items = q.getList("items", Tag.TAG_COMPOUND);
			boolean anyHave = false;
			for (int i = 0; i < items.size(); i++) {
				anyHave |= items.getCompound(i).contains("have");
			}
			check("SIDE".equals(q.getString("refusal")) && items.size() == 3 && !anyHave && !q.contains("warehouse") && !q.contains("pop") && !q.contains("cap")
					&& "aw_rec_owner29".equals(q.getString("holder")), "friend quote: " + q);
			RecruitRefusal r = CapitalRecruit.recruit(hall(helper), friend, NpcRecruits.WARBAND).refusal();
			check(r == RecruitRefusal.SIDE && count(friend, Items.GOLD_INGOT) == 4 && spawners(friend) == 0, "friend click: " + r);
			helper.succeed();
		}
		finally {
			TeamViewerRegistry.unregisterTeamViewer(viewer);
			retire(e);
		}
	}

	/* G17: a recruit promotes as a soldier: offered at level 10, 1->2 five XP levels and no items, 2->3 the soldier items; the kind stays, also through a save */
	@GameTest(template = TEMPLATE, batch = BATCH)
	public static void recruitPromotesAsItsClass(GameTestHelper helper) {
		floor(helper);
		ServerPlayer owner = player(helper, "aw_rec_owner17", GameType.SURVIVAL);
		NpcBase npc = npcOf(helper, CapitalRecruit.recruitItem(helper.getLevel(), NpcRecruits.WARBAND, 1));
		try {
			npc.setOwner(owner);
			BlockPos at = helper.absolutePos(new BlockPos(10, 2, 10));
			npc.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
			npc.setNoAi(true);
			helper.getLevel().addFreshEntity(npc);
			npc.getLevelingStats().setLevel(9);
			check(!NpcTiers.isPromotionOffered(npc), "offered at level 9");
			npc.getLevelingStats().setLevel(10);
			check(NpcTiers.isPromotionOffered(npc), "not offered at level 10");
			owner.experienceLevel = 5;
			owner.getInventory().add(new ItemStack(Items.GOLD_INGOT, 2));
			check(NpcPromotionCost.promoteBy(npc, owner) == NpcPromotionCost.Refusal.NONE && npc.getTier() == 2 && owner.experienceLevel == 0 && count(owner, Items.GOLD_INGOT) == 2,
					"1->2: tier " + npc.getTier() + ", xp " + owner.experienceLevel + ", gold " + count(owner, Items.GOLD_INGOT));
			List<CostItem> items3 = NpcPromotionCost.itemsFor(npc, 3);
			check(items3.equals(NpcPromotionCost.entries(3).get("soldier")), "2->3 items are not the soldier's: " + items3);
			npc.getLevelingStats().setLevel(10);
			owner.experienceLevel = NpcPromotionCost.levelsFor(3);
			owner.getInventory().add(new ItemStack(Items.IRON_SWORD));
			owner.getInventory().add(new ItemStack(Items.GOLD_INGOT, 2));
			NpcPromotionCost.Refusal r = NpcPromotionCost.promoteBy(npc, owner);
			check(r == NpcPromotionCost.Refusal.NONE && npc.getTier() == 3, "2->3: " + r);
			check(NpcRecruits.WARBAND.equals(npc.getRecruitKind()), "kind after promotions: " + npc.getRecruitKind());
			CompoundTag tag = npc.saveWithoutId(new CompoundTag());
			tag.putString("id", BuiltInRegistries.ENTITY_TYPE.getKey(npc.getType()).toString());
			NpcBase loaded = (NpcBase) net.minecraft.world.entity.EntityType.create(tag, helper.getLevel()).orElseThrow();
			check(NpcRecruits.WARBAND.equals(loaded.getRecruitKind()) && loaded.getTier() == 3 && "soldier".equals(loaded.getNpcClass()), "after a load: " + loaded.getRecruitKind() + " tier " + loaded.getTier());
			helper.succeed();
		}
		finally {
			npc.discard();
		}
	}

	/* G16: placing the spawner (the item's own use): its class, kind, tier 1, level 0 with the profile; the count rises; at the cap it is refused and kept */
	@GameTest(template = TEMPLATE, batch = "capitalRecruitPop")
	public static void recruitPlacedFromItsSpawner(GameTestHelper helper) {
		floor(helper);
		ServerPlayer owner = player(helper, "aw_rec_owner16", GameType.SURVIVAL);
		BlockPos at = helper.absolutePos(STAND);
		owner.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 90); //looking straight down at the floor
		ItemStack stack = CapitalRecruit.recruitItem(helper.getLevel(), NpcRecruits.KNIGHT, 2);
		owner.setItemInHand(InteractionHand.MAIN_HAND, stack);
		int before = PopulationCap.countFor(helper.getLevel(), owner.getUUID());
		int base = AWNPCStatics.townNpcCapBase, max = AWNPCStatics.townNpcCapMax, none = AWNPCStatics.noConquestNpcCap, per = AWNPCStatics.conquestNpcPerClaim;
		List<NpcBase> placed = new ArrayList<>();
		try {
			stack.getItem().use(helper.getLevel(), owner, InteractionHand.MAIN_HAND);
			placed.addAll(helper.getLevel().getEntitiesOfClass(NpcBase.class, owner.getBoundingBox().inflate(6), n -> NpcRecruits.KNIGHT.equals(n.getRecruitKind())));
			check(placed.size() == 1, "placed knights: " + placed.size());
			NpcBase k = placed.get(0);
			check("soldier".equals(k.getNpcClass()) && k.getTier() == 1 && k.getLevelingStats().getLevel() == 0 && k instanceof NpcPlayerOwned o && owner.getUUID().equals(o.getOwner().getUUID()),
					"placed: class " + k.getNpcClass() + " tier " + k.getTier() + " level " + k.getLevelingStats().getLevel());
			check(k.getAttribute(Attributes.ARMOR).getModifier(NpcRecruits.MODIFIER_ID) != null, "no knight profile on the placed NPC");
			check(PopulationCap.countFor(helper.getLevel(), owner.getUUID()) == before + 1, "count " + before + " -> " + PopulationCap.countFor(helper.getLevel(), owner.getUUID()));
			AWNPCStatics.townNpcCapBase = 0;
			AWNPCStatics.townNpcCapMax = 0;
			AWNPCStatics.noConquestNpcCap = 0;
			AWNPCStatics.conquestNpcPerClaim = 0;
			int left = owner.getMainHandItem().getCount();
			stack.getItem().use(helper.getLevel(), owner, InteractionHand.MAIN_HAND);
			check(owner.getMainHandItem().getCount() == left && left == 1, "at the cap the item was used: " + owner.getMainHandItem().getCount() + " of " + left);
			helper.succeed();
		}
		finally {
			AWNPCStatics.townNpcCapBase = base;
			AWNPCStatics.townNpcCapMax = max;
			AWNPCStatics.noConquestNpcCap = none;
			AWNPCStatics.conquestNpcPerClaim = per;
			placed.forEach(net.minecraft.world.entity.Entity::discard);
			helper.getLevel().getEntitiesOfClass(NpcBase.class, owner.getBoundingBox().inflate(6), n -> NpcRecruits.KNIGHT.equals(n.getRecruitKind())).forEach(net.minecraft.world.entity.Entity::discard);
		}
	}
}
