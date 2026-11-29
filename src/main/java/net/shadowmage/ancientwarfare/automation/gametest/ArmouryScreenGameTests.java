package net.shadowmage.ancientwarfare.automation.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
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
import net.shadowmage.ancientwarfare.automation.container.ContainerArmoury;
import net.shadowmage.ancientwarfare.automation.init.AWAutomationBlocks;
import net.shadowmage.ancientwarfare.automation.tile.warehouse2.TileWarehouse;
import net.shadowmage.ancientwarfare.core.network.NetworkHandler;
import net.shadowmage.ancientwarfare.core.util.NBTHelper;
import net.shadowmage.ancientwarfare.npc.ai.owned.NpcAIPlayerOwnedFetchGear;
import net.shadowmage.ancientwarfare.npc.entity.NpcBase;
import net.shadowmage.ancientwarfare.npc.entity.NpcPlayerOwned;
import net.shadowmage.ancientwarfare.npc.init.AWNPCEntities;
import net.shadowmage.ancientwarfare.npc.init.AWNPCItems;

import java.util.UUID;

/*
 * The armoury screen's settings: what each switch, filter and value does to who is served and what is handed out, and
 * the settings packets (who may send them, clamping, the filter slots leave the cursor alone).
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class ArmouryScreenGameTests {
	private static final String TEMPLATE = "automation_empty";
	private static final BlockPos CONTROL = new BlockPos(1, 2, 1);
	private static final BlockPos STORAGE = new BlockPos(3, 2, 3);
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

	private record Scene(TileWarehouse warehouse, TileArmoury armoury, ServerPlayer owner) {}

	private static Scene scene(GameTestHelper helper, String owner) {
		for (int x = 0; x < 16; x++) {
			for (int z = 0; z < 16; z++) {
				helper.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
			}
		}
		helper.setBlock(CONTROL, AWAutomationBlocks.WAREHOUSE_CONTROL.get());
		helper.setBlock(STORAGE, AWAutomationBlocks.WAREHOUSE_STORAGE.get().defaultBlockState().setValue(BlockWarehouseStorage.SIZE, BlockWarehouseStorage.Size.SMALL));
		helper.setBlock(ARMOURY, AWAutomationBlocks.ARMOURY.get());
		TileWarehouse warehouse = helper.getBlockEntity(CONTROL);
		warehouse.setBounds(helper.absolutePos(new BlockPos(3, 2, 3)), helper.absolutePos(new BlockPos(9, 2, 9)));
		TileArmoury armoury = helper.getBlockEntity(ARMOURY);
		ServerPlayer player = player(helper, owner);
		armoury.setOwner(player);
		warehouse.setOwner(player);
		return new Scene(warehouse, armoury, player);
	}

	/* run once the armoury is linked and the storage block registered */
	private static void whenReady(GameTestHelper helper, Scene s, Runnable body) {
		boolean[] done = {false};
		helper.onEachTick(() -> {
			if (!done[0] && s.armoury.isLinked() && s.warehouse.getMaxStorage() > 0) {
				done[0] = true;
				body.run();
				helper.succeed();
			}
		});
	}

	private static void stock(Scene s, ItemStack... stacks) {
		for (ItemStack stack : stacks) {
			if (!s.warehouse.tryAdd(stack.copy()).isEmpty()) {
				throw new GameTestAssertException("the warehouse did not take " + stack);
			}
		}
	}

	private static NpcPlayerOwned npc(GameTestHelper helper, String type, String sub, ServerPlayer owner, int x, int z) {
		NpcBase created = AWNPCEntities.createNpc(helper.getLevel(), type, sub, "");
		if (!(created instanceof NpcPlayerOwned npc)) {
			throw new GameTestAssertException("could not create " + type + " " + sub);
		}
		npc.setOwner(owner);
		npc.setFoodRemaining(6000);
		Vec3 pos = Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(x, 2, z)));
		npc.moveTo(pos.x, pos.y, pos.z, 0, 0);
		npc.setNoAi(true);
		helper.getLevel().addFreshEntity(npc);
		return npc;
	}

	private static ItemStack enchanted(GameTestHelper helper, net.minecraft.world.item.Item item, net.minecraft.resources.ResourceKey<Enchantment> key, int level) {
		ItemStack stack = new ItemStack(item);
		Holder<Enchantment> holder = helper.getLevel().registryAccess().registryOrThrow(Registries.ENCHANTMENT).getHolderOrThrow(key);
		stack.enchant(holder, level);
		return stack;
	}

	private static ContainerArmoury.Row row(TileArmoury armoury, NpcBase npc) {
		return ContainerArmoury.rowsFor(armoury).stream().filter(r -> r.entityId == npc.getId()).findFirst().orElse(null);
	}

	private static CompoundTag set(String what) {
		CompoundTag t = new CompoundTag();
		t.putString("set", what);
		return t;
	}

	/* Workers "Hand out: off": a miner with an empty hand is not served and does not walk */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 200)
	public static void armouryScreenWorkersHandOutOff(GameTestHelper helper) {
		Scene s = scene(helper, "aw_armscreen1");
		whenReady(helper, s, () -> {
			stock(s, new ItemStack(Items.IRON_PICKAXE));
			NpcPlayerOwned miner = npc(helper, "worker", "miner", s.owner, 12, 12);
			check(helper, NpcAIPlayerOwnedFetchGear.armouryToVisit(miner) != null, "with Hand out on, the miner would go");
			CompoundTag off = set("handOut");
			off.putString("group", "WORKERS");
			off.putBoolean("value", false);
			check(helper, ContainerArmoury.applySetting(s.armoury.getSettings(), off), "the switch is applied");
			check(helper, NpcAIPlayerOwnedFetchGear.armouryToVisit(miner) == null, "with Hand out off, it does not go");
			ContainerArmoury.Row row = row(s.armoury, miner);
			check(helper, row != null && row.status == ArmouryRules.Status.NOT_SERVED && row.notServed == ArmouryRules.NotServed.HAND_OUT_OFF,
					"its row is not served, because of Hand out: " + (row == null ? null : row.status + " " + row.notServed));
		});
	}

	/* the archer filter ONLY [Power bow]: the Power bow over a plain one; with only the plain one, nothing */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 200)
	public static void armouryScreenArcherFilterOnly(GameTestHelper helper) {
		Scene s = scene(helper, "aw_armscreen2");
		whenReady(helper, s, () -> {
			ItemStack power = enchanted(helper, Items.BOW, Enchantments.POWER, 1);
			CompoundTag only = set("mainMode");
			only.putString("class", "archer");
			only.putString("value", "ONLY");
			CompoundTag slot = set("filterSlot");
			slot.putString("class", "archer");
			slot.putString("list", "main");
			slot.putInt("index", 0);
			slot.put("item", NBTHelper.writeItemStack(enchanted(helper, Items.BOW, Enchantments.POWER, 1)));
			check(helper, ContainerArmoury.applySetting(s.armoury.getSettings(), only) && ContainerArmoury.applySetting(s.armoury.getSettings(), slot), "the filter is set");
			stock(s, new ItemStack(Items.BOW), power);
			ItemStack best = ArmouryRules.best(s.armoury.getSettings(), s.warehouse, "archer", "combat", EquipmentSlot.MAINHAND);
			check(helper, best != null && ItemStack.isSameItemSameComponents(best, power), "the Power bow is taken: " + best);
			s.warehouse.takeOne(power);
			check(helper, ArmouryRules.best(s.armoury.getSettings(), s.warehouse, "archer", "combat", EquipmentSlot.MAINHAND) == null, "with only a plain bow, nothing");
		});
	}

	/* commander armour NONE: the baton, no armour */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 200)
	public static void armouryScreenCommanderNoArmour(GameTestHelper helper) {
		Scene s = scene(helper, "aw_armscreen3");
		whenReady(helper, s, () -> {
			stock(s, new ItemStack(AWNPCItems.IRON_COMMAND_BATON.get()), new ItemStack(Items.IRON_HELMET));
			CompoundTag none = set("armourMode");
			none.putString("class", "commander");
			none.putString("value", "NONE");
			check(helper, ContainerArmoury.applySetting(s.armoury.getSettings(), none), "armour NONE is applied");
			NpcPlayerOwned commander = npc(helper, "combat", "commander", s.owner, 12, 12);
			java.util.List<EquipmentSlot> needed = ArmouryRules.neededSlots(s.armoury.getSettings(), commander);
			check(helper, needed.contains(EquipmentSlot.MAINHAND) && !needed.contains(EquipmentSlot.HEAD) && !needed.contains(EquipmentSlot.CHEST), "the hand, no armour: " + needed);
			ItemStack best = ArmouryRules.best(s.armoury.getSettings(), s.warehouse, "commander", "combat", EquipmentSlot.MAINHAND);
			check(helper, best != null && best.is(AWNPCItems.IRON_COMMAND_BATON.get()), "the baton: " + best);
			check(helper, !s.armoury.getSettings().row("commander").armour(), "the commander's Armour tile reads off");
		});
	}

	/* renamed items: off, a renamed diamond sword stays and the iron sword is taken; on, the renamed sword is */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 200)
	public static void armouryScreenRenamedItems(GameTestHelper helper) {
		Scene s = scene(helper, "aw_armscreen4");
		whenReady(helper, s, () -> {
			ItemStack named = new ItemStack(Items.DIAMOND_SWORD);
			named.set(DataComponents.CUSTOM_NAME, Component.literal("Oathkeeper"));
			stock(s, new ItemStack(Items.IRON_SWORD), named);
			CompoundTag off = set("renamed");
			off.putBoolean("value", false);
			ContainerArmoury.applySetting(s.armoury.getSettings(), off);
			ItemStack best = ArmouryRules.best(s.armoury.getSettings(), s.warehouse, "soldier", "combat", EquipmentSlot.MAINHAND);
			check(helper, best != null && best.is(Items.IRON_SWORD), "renamed off: the iron sword: " + best);
			CompoundTag on = set("renamed");
			on.putBoolean("value", true);
			ContainerArmoury.applySetting(s.armoury.getSettings(), on);
			best = ArmouryRules.best(s.armoury.getSettings(), s.warehouse, "soldier", "combat", EquipmentSlot.MAINHAND);
			check(helper, best != null && best.is(Items.DIAMOND_SWORD), "renamed on: the renamed diamond sword: " + best);
		});
	}

	/* lowest tier 2: a tier-1 soldier is not served; range 8: an NPC 12 blocks away is not served */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 200)
	public static void armouryScreenTierAndRange(GameTestHelper helper) {
		Scene s = scene(helper, "aw_armscreen5");
		whenReady(helper, s, () -> {
			NpcPlayerOwned soldier = npc(helper, "combat", "soldier", s.owner, 9, 9);
			check(helper, ArmouryRules.serves(s.armoury, soldier), "served at first");
			CompoundTag tier = set("tier");
			tier.putInt("value", 2);
			ContainerArmoury.applySetting(s.armoury.getSettings(), tier);
			ContainerArmoury.Row row = row(s.armoury, soldier);
			check(helper, !ArmouryRules.serves(s.armoury, soldier) && row != null && row.status == ArmouryRules.Status.NOT_SERVED && row.notServed == ArmouryRules.NotServed.TIER,
					"lowest tier 2: the tier-1 soldier is not served: " + (row == null ? null : row.status + " " + row.notServed));
			tier.putInt("value", 1);
			ContainerArmoury.applySetting(s.armoury.getSettings(), tier);
			CompoundTag range = set("range");
			range.putInt("value", 8);
			ContainerArmoury.applySetting(s.armoury.getSettings(), range);
			NpcPlayerOwned far = npc(helper, "combat", "soldier", s.owner, 7 + 12, 7);
			check(helper, ArmouryRules.serves(s.armoury, soldier) && !ArmouryRules.serves(s.armoury, far), "range 8: 3 blocks served, 12 blocks not");
		});
	}

	/* packets: a stranger's change is refused; range 200 is clamped to 64; a filter slot leaves the cursor's item alone */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 200)
	public static void armouryScreenPackets(GameTestHelper helper) {
		Scene s = scene(helper, "aw_armscreen6");
		whenReady(helper, s, () -> {
			ServerPlayer stranger = player(helper, "aw_armscreen6_other");
			BlockPos at = s.armoury.getBlockPos();
			stranger.moveTo(at.getX() + 1.5, at.getY(), at.getZ() + 0.5);
			s.owner.moveTo(at.getX() - 0.5, at.getY(), at.getZ() + 0.5);
			try {
				NetworkHandler.sentForTests = (p, pkt) -> {};
				ContainerArmoury theirs = (ContainerArmoury) NetworkHandler.createContainerForTest(NetworkHandler.GUI_ARMOURY, stranger, at.getX(), at.getY(), at.getZ());
				CompoundTag range = set("range");
				range.putInt("value", 200);
				theirs.handlePacketData(range);
				check(helper, s.armoury.getSettings().range == ArmourySettings.DEFAULT_RANGE, "a stranger's change is refused: " + s.armoury.getSettings().range);
				ContainerArmoury mine = (ContainerArmoury) NetworkHandler.createContainerForTest(NetworkHandler.GUI_ARMOURY, s.owner, at.getX(), at.getY(), at.getZ());
				mine.handlePacketData(range);
				check(helper, s.armoury.getSettings().range == 64, "range 200 is clamped to 64: " + s.armoury.getSettings().range);
				mine.setCarried(new ItemStack(Items.IRON_HELMET, 3));
				CompoundTag slot = set("filterSlot");
				slot.putString("class", "soldier");
				slot.putString("list", "armour");
				slot.putInt("index", 2);
				slot.put("item", NBTHelper.writeItemStack(mine.getCarried()));
				mine.handlePacketData(slot);
				check(helper, mine.getCarried().is(Items.IRON_HELMET) && mine.getCarried().getCount() == 3, "the cursor keeps its helmets");
				ItemStack kept = s.armoury.getSettings().row("soldier").armourList.get(2);
				check(helper, kept.is(Items.IRON_HELMET) && kept.getCount() == 1, "the filter holds a copy of one: " + kept);
				CompoundTag wrong = slot.copy();
				wrong.put("item", NBTHelper.writeItemStack(new ItemStack(Items.IRON_SWORD)));
				wrong.putInt("index", 3);
				mine.handlePacketData(wrong);
				check(helper, s.armoury.getSettings().row("soldier").armourList.get(3).isEmpty(), "a sword is refused in the armour list");
				CompoundTag unknown = set("gear");
				unknown.putString("class", "wizard");
				unknown.putString("kind", "MAIN");
				check(helper, !ContainerArmoury.applySetting(s.armoury.getSettings(), unknown), "an unknown class is refused");
				CompoundTag archerShield = set("gear");
				archerShield.putString("class", "archer");
				archerShield.putString("kind", "SHIELD");
				archerShield.putBoolean("value", true);
				check(helper, !ContainerArmoury.applySetting(s.armoury.getSettings(), archerShield) && !s.armoury.getSettings().row("archer").shield, "an archer's shield cannot be switched on");
				mine.setCarried(ItemStack.EMPTY);
			} finally {
				NetworkHandler.sentForTests = null;
			}
		});
	}

	/* the settings survive a save and load; an armoury saved without settings loads with the defaults */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 200)
	public static void armouryScreenSettingsSaved(GameTestHelper helper) {
		ArmourySettings changed = new ArmourySettings();
		changed.range = 12;
		changed.lowestTier = 3;
		changed.handOutRenamed = false;
		changed.handOutWorkers = false;
		changed.row("medic").shield = false;
		changed.row("archer").mainMode = ArmourySettings.FilterMode.ONLY;
		changed.row("archer").mainList.add(new ItemStack(Items.BOW));
		ArmourySettings loaded = new ArmourySettings();
		loaded.load(changed.save());
		check(helper, loaded.range == 12 && loaded.lowestTier == 3 && !loaded.handOutRenamed && !loaded.handOutWorkers && loaded.handOutCombat, "the values are kept");
		check(helper, !loaded.row("medic").shield && loaded.row("archer").mainMode == ArmourySettings.FilterMode.ONLY && loaded.row("archer").mainList.get(0).is(Items.BOW),
				"the class rows are kept");
		ArmourySettings old = new ArmourySettings();
		old.load(new CompoundTag());
		check(helper, old.range == 32 && old.lowestTier == 1 && old.handOutRenamed && old.row("soldier").shield && old.row("soldier").armour()
				&& !old.row("miner").armour() && !old.row("archer").shield, "no settings tag: the defaults");
		helper.succeed();
	}

	/* a fetch under way when Lowest tier is raised: the NPC checks again on arrival and takes nothing; its row reads not served */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 1200)
	public static void armouryScreenTierRaisedMidTrip(GameTestHelper helper) {
		Scene s = scene(helper, "aw_armscreen8");
		NpcPlayerOwned[] worker = {null};
		boolean[] raised = {false};
		String[] atRaise = {""};
		//for a failure message only: the test's first tick and the tick the scene became ready
		long[] startAt = {-1};
		long[] readyAt = {-1};
		helper.onEachTick(() -> {
			long now = helper.getLevel().getGameTime();
			if (startAt[0] < 0) {
				startAt[0] = now;
			}
			if (worker[0] == null && s.armoury.isLinked() && s.warehouse.getMaxStorage() > 0) {
				stock(s, new ItemStack(Items.IRON_AXE));
				worker[0] = npc(helper, "worker", "lumberjack", s.owner, 13, 14);
				worker[0].setNoAi(false);
				readyAt[0] = now;
				if (now - startAt[0] > 100) {
					AncientWarfare.LOG.warn("armouryScreenTierRaisedMidTrip: ready late: {}", diag(worker[0], s, now, startAt[0], readyAt[0]));
				}
			} else if (worker[0] != null && !raised[0] && fetching(worker[0])) {
				//the fetch trip itself is under way (not another goal that moves it, such as a wander)
				raised[0] = true;
				atRaise[0] = state(worker[0]);
				CompoundTag tier = set("tier");
				tier.putInt("value", 2);
				ContainerArmoury.applySetting(s.armoury.getSettings(), tier);
			}
		});
		helper.succeedWhen(() -> {
			if (!raised[0]) {
				helper.fail("the fetch trip started; " + diag(worker[0], s, helper.getLevel().getGameTime(), startAt[0], readyAt[0]));
			}
			//on a failure, what held the NPC: when the tier was raised and now
			if (worker[0].armouryCooldownUntil <= helper.getLevel().getGameTime()) {
				helper.fail("the trip ended (at the raise: " + atRaise[0] + "; now: " + diag(worker[0], s, helper.getLevel().getGameTime(), startAt[0], readyAt[0]) + ")");
			}
			check(helper, worker[0].getMainHandItem().isEmpty() && s.warehouse.getCountOf(new ItemStack(Items.IRON_AXE)) == 1, "it took nothing; the axe stays");
			ContainerArmoury.Row row = row(s.armoury, worker[0]);
			check(helper, row != null && row.status == ArmouryRules.Status.NOT_SERVED && row.notServed == ArmouryRules.NotServed.TIER, "its row reads not served (tier)");
		});
	}

	private static boolean fetching(NpcPlayerOwned npc) {
		return npc.goalSelector.getAvailableGoals().stream().anyMatch(g -> g.isRunning() && g.getGoal() instanceof net.shadowmage.ancientwarfare.npc.ai.owned.NpcAIPlayerOwnedFetchGear);
	}

	/* tick, position, running goals and the armoury cooldown, for a failure message */
	private static String state(NpcPlayerOwned npc) {
		return "t" + npc.tickCount + " at " + npc.blockPosition().toShortString() + " goals " + npc.goalSelector.getAvailableGoals().stream()
				.filter(g -> g.isRunning()).map(g -> g.getGoal().getClass().getSimpleName()).toList() + " cooldown " + npc.armouryCooldownUntil
				+ " unreachable " + npc.armouryUnreachable;
	}

	/*
	 * For a failure message: the NPC's state, each part of FetchGear.mayGo, the armoury it would visit, its waits, and
	 * when the scene became ready and the armoury noted its link
	 */
	private static String diag(@javax.annotation.Nullable NpcPlayerOwned npc, Scene s, long now, long startAt, long readyAt) {
		String scene = "test start " + startAt + ", ready " + (readyAt < 0 ? "never" : readyAt + " (+" + (readyAt - startAt) + ")") + ", now " + now
				+ ", armoury linked " + s.armoury.isLinked() + " (link noted at " + s.armoury.placedOrLinkedAt() + "), warehouse storage " + s.warehouse.getMaxStorage();
		if (npc == null) {
			return scene + ", no worker";
		}
		TileArmoury visit = net.shadowmage.ancientwarfare.npc.ai.owned.NpcAIPlayerOwnedFetchGear.armouryToVisit(npc);
		return scene + " | " + state(npc) + " alive " + npc.isAlive() + " | mayGo " + net.shadowmage.ancientwarfare.npc.ai.owned.NpcAIPlayerOwnedFetchGear.mayGo(npc)
				+ ": useArmoury " + npc.getUseArmoury() + ", owner " + npc.getOwner().getName() + ", passenger " + npc.isPassenger() + ", sleeping " + npc.isSleeping()
				+ ", target " + npc.getTarget() + ", following " + npc.getFollowingEntity() + ", command " + npc.getCurrentCommand().type + ", food " + npc.getFoodRemaining()
				+ " | would visit " + (visit == null ? "none" : visit.getBlockPos().toShortString()) + " (test armoury " + s.armoury.getBlockPos().toShortString()
				+ ", serves " + ArmouryRules.serves(s.armoury, npc) + ") | cooldown left " + (npc.armouryCooldownUntil < 0 ? -1 : npc.armouryCooldownUntil - now)
				+ ", stock wait " + (npc.stockWaitStamp != NpcPlayerOwned.NO_STOCK_WAIT) + ", strikes " + npc.unreachableStrikes + ", first check "
				+ (npc.fetchGearAI == null ? "none" : npc.fetchGearAI.firstCheckAt) + ", ai tasks " + npc.getAITasks() + ", noAi " + npc.isNoAi()
				+ " | town hall " + npc.getTownHallPosition().map(BlockPos::toShortString).orElse("none") + ", home " + npc.getRestrictCenter().toShortString();
	}
}
