package net.shadowmage.ancientwarfare.automation.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.automation.armoury.ArmouryRules;
import net.shadowmage.ancientwarfare.automation.armoury.ArmourySettings;
import net.shadowmage.ancientwarfare.automation.armoury.TileArmoury;
import net.shadowmage.ancientwarfare.automation.block.BlockWarehouseStorage;
import net.shadowmage.ancientwarfare.automation.init.AWAutomationBlocks;
import net.shadowmage.ancientwarfare.automation.tile.warehouse2.IWarehouseStorageTile;
import net.shadowmage.ancientwarfare.automation.tile.warehouse2.TileWarehouse;
import net.shadowmage.ancientwarfare.automation.tile.warehouse2.TileWarehouseBase;
import net.shadowmage.ancientwarfare.automation.tile.warehouse2.WarehouseStorageFilter;
import net.shadowmage.ancientwarfare.core.init.AWCoreItems;
import net.shadowmage.ancientwarfare.core.inventory.ItemHashEntry;
import net.shadowmage.ancientwarfare.core.inventory.ItemQuantityMap;
import net.shadowmage.ancientwarfare.npc.ai.owned.NpcAIPlayerOwnedFetchGear;
import net.shadowmage.ancientwarfare.npc.entity.NpcBase;
import net.shadowmage.ancientwarfare.npc.entity.NpcClasses;
import net.shadowmage.ancientwarfare.npc.entity.NpcPlayerOwned;
import net.shadowmage.ancientwarfare.npc.init.AWNPCEntities;
import net.shadowmage.ancientwarfare.npc.init.AWNPCItems;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

/*
 * The armoury's lookups: the warehouse's gear list always equals a full walk of the stored kinds filtered by isGear,
 * with gearVersion moving exactly when that set changes and stockVersion at every change; the armoury's shared table
 * gives the same answer as a full walk of every stored kind; a kind taken empty is never handed out from the table.
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class ArmouryLookupGameTests {
	private static final String TEMPLATE = "automation_empty";
	private static final BlockPos CONTROL = new BlockPos(1, 2, 1);
	private static final BlockPos STORAGE = new BlockPos(3, 2, 3);
	private static final BlockPos STORAGE2 = new BlockPos(5, 2, 3);
	private static final BlockPos ARMOURY = new BlockPos(7, 2, 7);

	private static void check(GameTestHelper helper, boolean condition, String message) {
		if (!condition) {
			helper.fail(message);
		}
	}

	private static ServerPlayer player(GameTestHelper helper, String name) {
		return net.neoforged.neoforge.common.util.FakePlayerFactory.get(helper.getLevel(),
				new com.mojang.authlib.GameProfile(UUID.nameUUIDFromBytes(name.getBytes(java.nio.charset.StandardCharsets.UTF_8)), name));
	}

	private record Scene(TileWarehouse warehouse, TileArmoury armoury, ServerPlayer owner) {
		boolean ready() {
			return armoury.isLinked() && warehouse.getMaxStorage() > 0;
		}
	}

	private static Scene scene(GameTestHelper helper, String owner, boolean upgrades) {
		for (int x = 0; x < 16; x++) {
			for (int z = 0; z < 16; z++) {
				helper.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
			}
		}
		helper.setBlock(CONTROL, AWAutomationBlocks.WAREHOUSE_CONTROL.get());
		helper.setBlock(STORAGE, AWAutomationBlocks.WAREHOUSE_STORAGE.get().defaultBlockState().setValue(BlockWarehouseStorage.SIZE, BlockWarehouseStorage.Size.LARGE));
		helper.setBlock(ARMOURY, AWAutomationBlocks.ARMOURY.get());
		TileWarehouse warehouse = helper.getBlockEntity(CONTROL);
		warehouse.setBounds(helper.absolutePos(new BlockPos(3, 2, 3)), helper.absolutePos(new BlockPos(9, 2, 9)));
		TileArmoury armoury = helper.getBlockEntity(ARMOURY);
		ServerPlayer player = player(helper, owner);
		armoury.setOwner(player);
		warehouse.setOwner(player);
		armoury.getSettings().upgrades = upgrades;
		return new Scene(warehouse, armoury, player);
	}

	private static ItemStack enchanted(GameTestHelper helper, ItemStack stack, int level) {
		stack.enchant(helper.getLevel().registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.SHARPNESS), level);
		return stack;
	}

	private static ItemStack worn(ItemStack stack, int percentLeft) {
		stack.setDamageValue(stack.getMaxDamage() - stack.getMaxDamage() * percentLeft / 100);
		return stack;
	}

	/* gear of every kind and some that is not gear; worn, renamed and enchanted ones among them */
	private static List<ItemStack> pool(GameTestHelper helper) {
		List<ItemStack> pool = new ArrayList<>();
		pool.add(new ItemStack(Items.STONE_SWORD));
		pool.add(new ItemStack(Items.IRON_SWORD));
		pool.add(new ItemStack(Items.DIAMOND_SWORD));
		pool.add(enchanted(helper, new ItemStack(Items.IRON_SWORD), 2));
		pool.add(worn(new ItemStack(Items.DIAMOND_SWORD), 30));
		ItemStack named = new ItemStack(Items.NETHERITE_SWORD);
		named.set(DataComponents.CUSTOM_NAME, Component.literal("Old friend"));
		pool.add(named);
		pool.add(new ItemStack(Items.BOW));
		pool.add(worn(new ItemStack(Items.BOW), 20));
		pool.add(new ItemStack(Items.IRON_AXE));
		pool.add(new ItemStack(Items.DIAMOND_AXE));
		pool.add(new ItemStack(Items.IRON_HOE));
		pool.add(new ItemStack(Items.IRON_PICKAXE));
		pool.add(new ItemStack(Items.SHIELD));
		pool.add(worn(new ItemStack(Items.SHIELD), 10));
		pool.add(new ItemStack(Items.IRON_HELMET));
		pool.add(new ItemStack(Items.DIAMOND_HELMET));
		pool.add(new ItemStack(Items.IRON_CHESTPLATE));
		pool.add(new ItemStack(Items.LEATHER_LEGGINGS));
		pool.add(new ItemStack(Items.GOLDEN_BOOTS));
		pool.add(new ItemStack(AWNPCItems.IRON_COMMAND_BATON.get()));
		pool.add(new ItemStack(AWNPCItems.DIAMOND_COMMAND_BATON.get()));
		pool.add(new ItemStack(AWCoreItems.IRON_HAMMER.get()));
		pool.add(new ItemStack(Items.COBBLESTONE));
		pool.add(new ItemStack(Items.IRON_INGOT));
		pool.add(new ItemStack(Items.BREAD));
		pool.add(new ItemStack(Items.STICK));
		return pool;
	}

	private static Set<ItemHashEntry> expectedGear(TileWarehouseBase w) {
		Set<ItemHashEntry> set = new HashSet<>();
		for (ItemHashEntry k : w.storedCounts().keySet()) {
			if (ArmouryRules.isGear(k.getItemStack())) {
				set.add(k);
			}
		}
		return set;
	}

	/* a stand-in storage block that already holds gear when it is added (a block placed with content) */
	private static class FullStorage implements IWarehouseStorageTile {
		final ItemQuantityMap held = new ItemQuantityMap();

		@Override
		public int getStorageAdditionSize() {
			return 0;
		}

		@Override
		public void onWarehouseInventoryUpdated(TileWarehouseBase warehouse) {
		}

		@Override
		public List<WarehouseStorageFilter> getFilters() {
			return new ArrayList<>();
		}

		@Override
		public void setFilters(List<WarehouseStorageFilter> filters) {
		}

		@Override
		public void addItems(ItemQuantityMap map) {
			map.addAll(held);
		}

		@Override
		public int getQuantityStored(ItemStack filter) {
			return held.getCount(filter);
		}

		@Override
		public int getAvailableSpaceFor(ItemStack filter) {
			return 0;
		}

		@Override
		public int extractItem(ItemStack filter, int amount) {
			int given = Math.min(amount, held.getCount(filter));
			held.decreaseCount(filter, given);
			return given;
		}

		@Override
		public int insertItem(ItemStack filter, int amount) {
			return 0;
		}

		@Override
		public void addViewer(net.shadowmage.ancientwarfare.automation.container.ContainerWarehouseStorage c) {
		}

		@Override
		public void removeViewer(net.shadowmage.ancientwarfare.automation.container.ContainerWarehouseStorage c) {
		}

		@Override
		public void handleSlotClick(net.minecraft.world.entity.player.Player player, ItemStack item, boolean isShiftClick, boolean isRightClick) {
		}

		@Override
		public ItemStack tryAdd(ItemStack stack) {
			return stack;
		}
	}

	/*
	 * 1: 400 scripted changes through every way stock changes (add, take one, take some, a recount, a second storage
	 * block placed and broken, a block added with content); after each one the gear list equals a full walk filtered by
	 * isGear, gearVersion moved exactly when that set changed (a recount empties and refills it: it may move), stockVersion moved whenever a count or kind changed, and
	 * reads move neither
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 400)
	public static void lookupGearListEqualsFullWalk(GameTestHelper helper) {
		Scene s = scene(helper, "aw_lookup1", false);
		List<ItemStack> pool = pool(helper);
		Random random = new Random(90);
		int[] step = {0};
		Set<ItemHashEntry>[] lastGear = new Set[] {null};
		int[] lastGearVersion = {0};
		int[] lastStockVersion = {0};
		Map<ItemHashEntry, Integer>[] lastCounts = new Map[] {null};
		int[] gearMoves = {0};
		helper.onEachTick(() -> {
			if (!s.ready() || step[0] < 0) {
				return;
			}
			TileWarehouseBase w = s.warehouse;
			if (lastGear[0] == null) {
				lastGear[0] = expectedGear(w);
				lastGearVersion[0] = w.gearVersion();
				lastStockVersion[0] = w.stockVersion();
				lastCounts[0] = new HashMap<>(w.storedCounts());
			}
			//ten changes a tick; the second storage block comes and goes on tick boundaries (its tile needs a tick)
			for (int n = 0; n < 10 && step[0] < 400; n++, step[0]++) {
				int i = step[0];
				String what;
				if (i == 100) {
					what = "place a second storage block";
					helper.setBlock(STORAGE2, AWAutomationBlocks.WAREHOUSE_STORAGE.get().defaultBlockState().setValue(BlockWarehouseStorage.SIZE, BlockWarehouseStorage.Size.SMALL));
				} else if (i == 200) {
					what = "break the second storage block";
					helper.destroyBlock(STORAGE2);
				} else if (i == 250) {
					what = "a storage block added with gear in it";
					FullStorage full = new FullStorage();
					full.held.addCount(new ItemStack(Items.NETHERITE_HELMET), 2);
					full.held.addCount(new ItemStack(Items.CROSSBOW), 1);
					full.held.addCount(new ItemStack(Items.IRON_SWORD), 3);
					w.addStorageTileForTests(full);
				} else if (i % 37 == 0) {
					what = "recount";
					ItemQuantityMap all = new ItemQuantityMap();
					w.getItems(all);
					w.clearItemCache();
					w.addItemsToCache(all);
				} else {
					ItemStack pick = pool.get(random.nextInt(pool.size())).copy();
					int op = random.nextInt(5);
					if (op <= 1) {
						what = "add " + pick;
						pick.setCount(1 + random.nextInt(4));
						w.tryAdd(pick);
					} else if (op == 2 || op == 3) {
						what = "take one " + pick;
						w.takeOne(pick);
					} else {
						what = "take some " + pick;
						w.decreaseCountOf(pick, 1 + random.nextInt(3));
					}
				}
				Set<ItemHashEntry> gear = expectedGear(w);
				Set<ItemHashEntry> list = new HashSet<>(w.gearEntries().keySet());
				check(helper, list.equals(gear), "step " + i + " (" + what + "): gear list " + list.size() + " kinds, full walk " + gear.size());
				check(helper, w.gearKinds().size() == gear.size(), "step " + i + ": gearKinds() size");
				boolean gearChanged = !gear.equals(lastGear[0]);
				//a recount is two changes (the list emptied, then filled): the version may move with the set equal at the end
				boolean mayMove = what.equals("recount") && !lastGear[0].isEmpty();
				check(helper, (w.gearVersion() != lastGearVersion[0]) == gearChanged || mayMove && !gearChanged, "step " + i + " (" + what + "): gearVersion moved "
						+ (w.gearVersion() != lastGearVersion[0]) + ", gear set changed " + gearChanged);
				Map<ItemHashEntry, Integer> counts = new HashMap<>(w.storedCounts());
				if (!counts.equals(lastCounts[0])) {
					check(helper, w.stockVersion() != lastStockVersion[0], "step " + i + " (" + what + "): stock changed, stockVersion did not move");
				}
				//reads move nothing
				int sv = w.stockVersion();
				int gv = w.gearVersion();
				for (ItemStack p : pool) {
					w.getCountOf(p);
				}
				ArmouryRules.best(s.armoury.getSettings(), w, "soldier", NpcClasses.COMBAT, EquipmentSlot.MAINHAND, 0);
				s.armoury.best(w, "farmer", NpcClasses.WORKER, EquipmentSlot.MAINHAND, 0);
				ArmouryRules.stock(w, ArmouryRules.StockKind.HELMET);
				check(helper, w.stockVersion() == sv && w.gearVersion() == gv, "step " + i + ": a read moved a version");
				gearMoves[0] += gearChanged ? 1 : 0;
				lastGear[0] = gear;
				lastGearVersion[0] = w.gearVersion();
				lastStockVersion[0] = w.stockVersion();
				lastCounts[0] = counts;
				if (i == 100 || i == 200 || i == 250) {
					step[0]++;
					break;
				}
			}
			if (step[0] >= 400) {
				step[0] = -1;
				check(helper, gearMoves[0] >= 20, "the script changed the gear set often enough: " + gearMoves[0]);
				helper.succeed();
			}
		});
	}

	/* the old answer: a walk of every stored kind (as ArmouryRules.best did before the gear list) */
	@Nullable
	private static ItemStack fullWalkBest(ArmourySettings settings, TileWarehouseBase warehouse, String c, String npcType, EquipmentSlot slot, int skipWornAt) {
		ItemStack best = null;
		double[] bestScore = null;
		for (Map.Entry<ItemHashEntry, Integer> e : warehouse.storedCounts().entrySet()) {
			if (e.getValue() <= 0) {
				continue;
			}
			ItemStack stack = e.getKey().getItemStack();
			if (!ArmouryRules.fits(settings, c, npcType, slot, stack) || ArmouryRules.isWorn(stack, skipWornAt)) {
				continue;
			}
			double[] s = ArmouryRules.score(c, slot, stack);
			if (best == null || compareScores(s, bestScore) > 0) {
				best = stack;
				bestScore = s;
			}
		}
		return best;
	}

	private static int compareScores(double[] a, double[] b) {
		for (int i = 0; i < a.length; i++) {
			int c = Double.compare(a[i], b[i]);
			if (c != 0) {
				return c;
			}
		}
		return 0;
	}

	private static final List<String> CLASSES = List.of("soldier", "archer", "medic", "commander", "farmer", "lumberjack", "miner", "craftsman");

	/* every class, both NPC types, the six slots, loop guards 0 and 50: the armoury's table equals the full walk */
	private static void compareAll(GameTestHelper helper, Scene s, String when) {
		int compared = 0;
		for (String c : CLASSES) {
			for (String type : List.of(NpcClasses.COMBAT, NpcClasses.WORKER)) {
				for (EquipmentSlot slot : ArmouryRules.SLOTS) {
					for (int skip : new int[] {0, 50}) {
						ItemStack table = s.armoury.best(s.warehouse, c, type, slot, skip);
						ItemStack walk = fullWalkBest(s.armoury.getSettings(), s.warehouse, c, type, slot, skip);
						boolean same = table == null ? walk == null : walk != null && ItemStack.isSameItemSameComponents(table, walk);
						check(helper, same, when + ": " + c + "/" + type + "/" + slot + "/skip " + skip + ": table " + table + ", full walk " + walk);
						compared++;
					}
				}
			}
		}
		check(helper, compared == 8 * 2 * 6 * 2, "compared " + compared);
	}

	/*
	 * 2: the table equals a fresh full walk before and after: a better item added, the best item taken (same tick: the
	 * gear list moved), a row's filter switched and Hand out renamed switched (seen at the latest in the next tick)
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 200)
	public static void lookupTableEqualsFreshWalk(GameTestHelper helper) {
		Scene s = scene(helper, "aw_lookup2", true);
		int[] phase = {0};
		ItemStack better = enchanted(helper, new ItemStack(Items.NETHERITE_SWORD), 5);
		helper.onEachTick(() -> {
			if (!s.ready()) {
				return;
			}
			TileWarehouseBase w = s.warehouse;
			switch (phase[0]) {
				case 0 -> {
					for (ItemStack p : pool(helper)) {
						w.tryAdd(p.copyWithCount(2));
					}
					compareAll(helper, s, "stocked");
					int walks = s.armoury.bestWalks;
					compareAll(helper, s, "asked again in the same tick");
					check(helper, s.armoury.bestWalks == walks, "the second round was answered from the table: " + (s.armoury.bestWalks - walks) + " walks");
					w.tryAdd(better.copy());
					compareAll(helper, s, "a better sword added");
					check(helper, ItemStack.isSameItemSameComponents(s.armoury.best(w, "soldier", NpcClasses.COMBAT, EquipmentSlot.MAINHAND, 0), better), "the better sword is the best");
					w.takeOne(better);
					compareAll(helper, s, "the best sword taken");
					w.decreaseCountOf(new ItemStack(Items.DIAMOND_HELMET), 2);
					compareAll(helper, s, "the best helmet taken");
					//settings: switched now, compared in the next tick
					ArmourySettings.ClassRow row = s.armoury.getSettings().row("soldier");
					row.mainMode = ArmourySettings.FilterMode.ONLY;
					row.mainList.add(new ItemStack(Items.STONE_SWORD));
					s.armoury.getSettings().row("soldier").armourMode = ArmourySettings.ArmourFilter.THESE;
					s.armoury.getSettings().row("soldier").armourList.add(new ItemStack(Items.LEATHER_LEGGINGS));
					phase[0] = 1;
				}
				case 1 -> {
					compareAll(helper, s, "a row's filters switched");
					check(helper, s.armoury.best(w, "soldier", NpcClasses.COMBAT, EquipmentSlot.MAINHAND, 0).is(Items.STONE_SWORD), "the list decides");
					s.armoury.getSettings().handOutRenamed = false;
					phase[0] = 2;
				}
				case 2 -> {
					compareAll(helper, s, "Hand out renamed off");
					s.armoury.getSettings().row("soldier").mainMode = ArmourySettings.FilterMode.ANY;
					phase[0] = 3;
				}
				case 3 -> {
					compareAll(helper, s, "filter back to any, renamed off");
					check(helper, !s.armoury.best(w, "soldier", NpcClasses.COMBAT, EquipmentSlot.MAINHAND, 0).has(DataComponents.CUSTOM_NAME), "no renamed sword handed out");
					helper.succeed();
				}
				default -> {
				}
			}
		});
	}

	private static NpcPlayerOwned soldier(GameTestHelper helper, ServerPlayer owner, int x, int z) {
		NpcBase created = AWNPCEntities.createNpc(helper.getLevel(), "combat", "soldier", "");
		if (!(created instanceof NpcPlayerOwned npc)) {
			throw new GameTestAssertException("could not create a soldier");
		}
		npc.setOwner(owner);
		npc.setFoodRemaining(6000);
		Vec3 pos = Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(x, 2, z)));
		npc.moveTo(pos.x, pos.y, pos.z, 0, 0);
		npc.setHomeAreaAtCurrentPosition();
		npc.setHomeSetByPlayer(true);
		npc.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.SHIELD));
		npc.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
		npc.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.IRON_CHESTPLATE));
		npc.setItemSlot(EquipmentSlot.LEGS, new ItemStack(Items.IRON_LEGGINGS));
		npc.setItemSlot(EquipmentSlot.FEET, new ItemStack(Items.IRON_BOOTS));
		npc.setNoAi(true);
		return npc;
	}

	/*
	 * 3: one diamond sword, two empty-handed soldiers due in the same tick: both see it; the first takes it at the
	 * armoury; in that same tick the other's look finds no armoury to visit and the table answers nothing for it
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 200)
	public static void lookupNoStaleAnswerAfterLastTaken(GameTestHelper helper) {
		Scene s = scene(helper, "aw_lookup3", false);
		boolean[] done = {false};
		helper.onEachTick(() -> {
			if (done[0] || !s.ready()) {
				return;
			}
			done[0] = true;
			TileWarehouseBase w = s.warehouse;
			w.tryAdd(new ItemStack(Items.DIAMOND_SWORD));
			NpcPlayerOwned a = soldier(helper, s.owner, 8, 9);
			NpcPlayerOwned b = soldier(helper, s.owner, 9, 8);
			helper.getLevel().addFreshEntity(a);
			helper.getLevel().addFreshEntity(b);
			check(helper, NpcAIPlayerOwnedFetchGear.armouryToVisit(a) == s.armoury && NpcAIPlayerOwnedFetchGear.armouryToVisit(b) == s.armoury, "both see the sword");
			ItemStack best = ArmouryRules.best(s.armoury, w, "soldier", NpcClasses.COMBAT, EquipmentSlot.MAINHAND, 0);
			check(helper, best != null && best.is(Items.DIAMOND_SWORD), "the table answers the sword");
			ItemStack taken = w.takeOne(best);
			check(helper, taken.is(Items.DIAMOND_SWORD), "the first takes it");
			a.setItemSlot(EquipmentSlot.MAINHAND, taken);
			check(helper, ArmouryRules.best(s.armoury, w, "soldier", NpcClasses.COMBAT, EquipmentSlot.MAINHAND, 0) == null, "same tick: the table no longer answers the sword");
			check(helper, NpcAIPlayerOwnedFetchGear.armouryToVisit(b) == null, "same tick: the other starts no trip for it");
			check(helper, w.getCountOf(new ItemStack(Items.DIAMOND_SWORD)) == 0 && b.getMainHandItem().isEmpty(), "one sword, one holder");
			helper.succeed();
		});
	}
}
