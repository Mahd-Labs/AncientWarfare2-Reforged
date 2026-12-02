package net.shadowmage.ancientwarfare.automation.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.automation.armoury.ArmouryRules;
import net.shadowmage.ancientwarfare.automation.armoury.TileArmoury;
import net.shadowmage.ancientwarfare.automation.block.BlockWarehouseStorage;
import net.shadowmage.ancientwarfare.automation.container.ContainerArmoury;
import net.shadowmage.ancientwarfare.automation.init.AWAutomationBlocks;
import net.shadowmage.ancientwarfare.automation.tile.warehouse2.TileWarehouse;
import net.shadowmage.ancientwarfare.npc.config.AWNPCStatics;
import net.shadowmage.ancientwarfare.npc.entity.ArcherAmmo;
import net.shadowmage.ancientwarfare.npc.entity.NpcBase;
import net.shadowmage.ancientwarfare.npc.entity.NpcCombat;
import net.shadowmage.ancientwarfare.npc.init.AWNPCEntities;
import net.shadowmage.ancientwarfare.npc.item.ItemNpcSpawner;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/*
 * Each test whose archer holds a bow runs in a batch of its own: an archer shoots at any enemy another test placed in
 * range, which would spend its arrows and wear its bow. Owned archers' arrows: a real arrow (quiver or off hand) is a 35-tick shot that is used up and wears the bow, a free
 * arrow a slower shot that does neither; special arrows from the off hand first at targets without their effect; the
 * quiver filled with plain arrows from the warehouse on the armoury trip; saves, repack and death.
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class ArcherQuiverGameTests {
	private static final String TEMPLATE = "automation_empty";
	private static final BlockPos CONTROL = new BlockPos(1, 2, 1);
	private static final BlockPos STORAGE = new BlockPos(3, 2, 3);
	private static final BlockPos ARMOURY = new BlockPos(7, 2, 7);

	private static void check(GameTestHelper helper, boolean condition, String message) {
		if (!condition) {
			helper.fail(message);
		}
	}

	private static void floor(GameTestHelper helper) {
		for (int x = 0; x < 16; x++) {
			for (int z = 0; z < 16; z++) {
				helper.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
			}
		}
	}

	private static ServerPlayer player(GameTestHelper helper, String name) {
		return net.neoforged.neoforge.common.util.FakePlayerFactory.get(helper.getLevel(),
				new com.mojang.authlib.GameProfile(UUID.nameUUIDFromBytes(name.getBytes(java.nio.charset.StandardCharsets.UTF_8)), name));
	}

	private record Scene(TileWarehouse warehouse, TileArmoury armoury, ServerPlayer owner) {}

	/* a warehouse (control, one large storage block) with an armoury in its work area, all owned by owner */
	private static Scene scene(GameTestHelper helper, String owner) {
		floor(helper);
		helper.setBlock(CONTROL, AWAutomationBlocks.WAREHOUSE_CONTROL.get());
		helper.setBlock(STORAGE, AWAutomationBlocks.WAREHOUSE_STORAGE.get().defaultBlockState().setValue(BlockWarehouseStorage.SIZE, BlockWarehouseStorage.Size.LARGE));
		helper.setBlock(ARMOURY, AWAutomationBlocks.ARMOURY.get());
		TileWarehouse warehouse = helper.getBlockEntity(CONTROL);
		warehouse.setBounds(helper.absolutePos(new BlockPos(3, 2, 3)), helper.absolutePos(new BlockPos(9, 2, 9)));
		TileArmoury armoury = helper.getBlockEntity(ARMOURY);
		ServerPlayer player = player(helper, owner);
		armoury.setOwner(player);
		warehouse.setOwner(player);
		return new Scene(warehouse, armoury, player);
	}

	private static boolean ready(Scene s) {
		return s.armoury.isLinked() && s.warehouse.getMaxStorage() > 0;
	}

	private static void stock(Scene s, ItemStack... stacks) {
		for (ItemStack stack : stacks) {
			ItemStack left = s.warehouse.tryAdd(stack.copy());
			if (!left.isEmpty()) {
				throw new GameTestAssertException("the warehouse did not take " + stack);
			}
		}
	}

	private static void stockArrows(Scene s, int n) {
		while (n > 0) {
			int c = Math.min(64, n);
			stock(s, new ItemStack(Items.ARROW, c));
			n -= c;
		}
	}

	private static NpcCombat archer(GameTestHelper helper, ServerPlayer owner, int x, int z, boolean bow) {
		NpcBase created = AWNPCEntities.createNpc(helper.getLevel(), "combat", "archer", "");
		if (!(created instanceof NpcCombat npc)) {
			throw new GameTestAssertException("could not create an archer");
		}
		npc.setOwner(owner);
		npc.setFoodRemaining(6000);
		Vec3 pos = Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(x, 2, z)));
		npc.moveTo(pos.x, pos.y, pos.z, 0, 0);
		npc.setHomeAreaAtCurrentPosition();
		npc.setHomeSetByPlayer(true);
		helper.getLevel().addFreshEntity(npc);
		if (bow) {
			npc.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.BOW));
		}
		return npc;
	}

	/* an archer that hits: highest level (no inaccuracy), standing its ground */
	private static NpcCombat shooter(GameTestHelper helper, String owner, int x, int z) {
		floor(helper);
		NpcCombat archer = archer(helper, player(helper, owner), x, z, true);
		archer.getLevelingStats().setLevel(archer.getLevelingStats().getMaxLevel());
		archer.setDoNotPursue(true);
		archer.setUseArmoury(false);
		return archer;
	}

	/*
	 * a target that does not move or die soon, is not undead (poison works on it) and is no enemy: NPCs of tests running
	 * beside this one never pick it by themselves (a hostile target drew their archers and soldiers away)
	 */
	private static Cow target(GameTestHelper helper, int x, int z) {
		Cow husk = EntityType.COW.create(helper.getLevel());
		Vec3 pos = Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(x, 2, z)));
		husk.moveTo(pos.x, pos.y, pos.z, 0, 0);
		husk.setNoAi(true);
		husk.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1000);
		husk.setHealth(1000);
		helper.getLevel().addFreshEntity(husk);
		return husk;
	}

	/* each new arrow the archer shot: the game tick it appeared and the arrow */
	private record Shot(long tick, AbstractArrow arrow) {}

	private static void watchShots(GameTestHelper helper, NpcCombat archer, List<Shot> shots) {
		watchShots(helper, () -> archer, shots);
	}

	/* registered at the test's start (a hook added from inside another tick hook breaks the framework's loop) */
	private static void watchShots(GameTestHelper helper, java.util.function.Supplier<NpcCombat> who, List<Shot> shots) {
		Set<UUID> seen = new HashSet<>();
		helper.onEachTick(() -> {
			NpcCombat archer = who.get();
			if (archer == null) {
				return;
			}
			for (AbstractArrow a : helper.getLevel().getEntitiesOfClass(AbstractArrow.class, new AABB(archer.blockPosition()).inflate(24), a -> a.getOwner() == archer)) {
				if (seen.add(a.getUUID())) {
					shots.add(new Shot(helper.getLevel().getGameTime(), a));
				}
			}
		});
	}

	private static List<Long> gaps(List<Shot> shots) {
		List<Long> gaps = new ArrayList<>();
		for (int i = 1; i < shots.size(); i++) {
			gaps.add(shots.get(i).tick - shots.get(i - 1).tick);
		}
		return gaps;
	}

	/* the gap after a shot: the delay, give or take the tick the goal needs */
	private static boolean about(long gap, int delay) {
		return gap >= delay && gap <= delay + 2;
	}

	/*
	 * 1 + 3: no arrows: shots 50 apart, the bow does not wear; 3 in the quiver: those shots are 35 apart, each takes one and
	 * wears the bow by one; at 0 the shots are free and 50 apart again
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 800, batch = "archerShots1")
	public static void archerFreeAndQuiverShots(GameTestHelper helper) {
		NpcCombat archer = shooter(helper, "aw_quiver1", 2, 2);
		Cow husk = target(helper, 2, 8);
		archer.setTarget(husk);
		List<Shot> shots = new ArrayList<>();
		List<Integer> quiverAt = new ArrayList<>();
		List<Integer> wearAt = new ArrayList<>();
		watchShots(helper, archer, shots);
		helper.onEachTick(() -> {
			archer.setTarget(husk);
			while (quiverAt.size() < shots.size()) {
				quiverAt.add(archer.getQuiver());
				wearAt.add(archer.getMainHandItem().getDamageValue());
				if (shots.size() == 3) {
					archer.setQuiver(3); //after 3 free shots
				}
			}
		});
		helper.succeedWhen(() -> {
			check(helper, shots.size() >= 8 && quiverAt.size() >= 8, "8 shots (" + shots.size() + ")");
			List<Long> g = gaps(shots);
			//shots 1-3 free (gaps 50), the 4th is the first quiver shot (gap after a free shot: 50), 5 and 6 quiver (35 after a
			//quiver shot), 7 free (35 after the last quiver shot), 8 free (50)
			int free = AWNPCStatics.npcUnsuppliedArcherDelay;
			int[] want = {free, free, free, 35, 35, 35, free};
			for (int i = 0; i < want.length; i++) {
				check(helper, about(g.get(i), want[i]), "gap " + (i + 1) + " is about " + want[i] + ": gaps " + g);
			}
			//quiver after each shot: 0 0 0 (then set to 3) 2 1 0 0 0
			check(helper, quiverAt.subList(3, 8).equals(List.of(2, 1, 0, 0, 0)), "one arrow per quiver shot: " + quiverAt);
			//wear: none for free shots, one per quiver shot
			check(helper, wearAt.subList(0, 3).equals(List.of(0, 0, 0)) && wearAt.subList(3, 8).equals(List.of(1, 2, 3, 3, 3)), "the bow wears by one per arrow shot only: " + wearAt);
		});
	}

	/* 2: a tipped Poison arrow in the off hand goes first and poisons; the next shot at the poisoned target is a quiver arrow */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 400, batch = "archerShots2")
	public static void archerTippedArrowFirst(GameTestHelper helper) {
		NpcCombat archer = shooter(helper, "aw_quiver2", 2, 2);
		Cow husk = target(helper, 2, 6);
		ItemStack poison = PotionContents.createItemStack(Items.TIPPED_ARROW, Potions.POISON);
		poison.setCount(2);
		archer.setItemSlot(EquipmentSlot.OFFHAND, poison);
		archer.setQuiver(5);
		archer.setTarget(husk);
		List<Shot> shots = new ArrayList<>();
		List<String> after = new ArrayList<>();
		watchShots(helper, archer, shots);
		helper.onEachTick(() -> {
			archer.setTarget(husk);
			while (after.size() < shots.size()) {
				after.add("off " + archer.getOffhandItem().getCount() + " quiver " + archer.getQuiver() + " poisoned " + husk.hasEffect(MobEffects.POISON));
			}
		});
		helper.succeedWhen(() -> {
			check(helper, shots.size() >= 2 && after.size() >= 2, "2 shots");
			check(helper, after.get(0).startsWith("off 1 quiver 5"), "the first shot is the tipped arrow: " + after);
			check(helper, shots.get(0).arrow.getPickupItemStackOrigin().has(DataComponents.POTION_CONTENTS), "the first arrow carries the potion");
			check(helper, husk.hasEffect(MobEffects.POISON), "the target is poisoned");
			check(helper, after.get(1).startsWith("off 1 quiver 4"), "the next shot at the poisoned target is a quiver arrow: " + after);
		});
	}

	/* 2 + 8: a spectral arrow from the off hand: the target is hit by a spectral arrow entity and glows */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 300, batch = "archerShots3")
	public static void archerSpectralArrow(GameTestHelper helper) {
		NpcCombat archer = shooter(helper, "aw_quiver3", 2, 2);
		Cow husk = target(helper, 2, 6);
		archer.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.SPECTRAL_ARROW, 3));
		archer.setTarget(husk);
		List<Shot> shots = new ArrayList<>();
		watchShots(helper, archer, shots);
		helper.onEachTick(() -> archer.setTarget(husk));
		helper.succeedWhen(() -> {
			check(helper, !shots.isEmpty() && shots.get(0).arrow.getType() == EntityType.SPECTRAL_ARROW, "a spectral arrow entity was shot");
			check(helper, husk.hasEffect(MobEffects.GLOWING), "the target glows");
			check(helper, archer.getOffhandItem().getCount() == 2, "one spectral arrow used: " + archer.getOffhandItem());
		});
	}

	/* 4: a served archer at 40 / 192 walks to the armoury and comes back with 192; the warehouse has 152 fewer; no energy */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 1200, batch = "archerArmoury1")
	public static void archerFillsQuiverAtArmoury(GameTestHelper helper) {
		Scene s = scene(helper, "aw_quiver4");
		NpcCombat[] archer = {null};
		double[] energy = {0};
		helper.onEachTick(() -> {
			if (archer[0] == null && ready(s)) {
				stockArrows(s, 500);
				energy[0] = s.warehouse.getTorqueStored(null);
				archer[0] = archer(helper, s.owner, 13, 13, true);
				archer[0].setTier(3);
				archer[0].setQuiver(40);
			}
		});
		helper.succeedWhen(() -> {
			check(helper, archer[0] != null && archer[0].getQuiverCapacity() == 192, "tier 3: capacity 192");
			check(helper, archer[0].getQuiver() == 192, "quiver 192 (" + archer[0].getQuiver() + ")");
			check(helper, s.warehouse.getCountOf(new ItemStack(Items.ARROW)) == 500 - 152, "152 taken: " + s.warehouse.getCountOf(new ItemStack(Items.ARROW)));
			check(helper, s.warehouse.getTorqueStored(null) == energy[0], "no worker energy used");
			check(helper, archer[0].getOffhandItem().isEmpty(), "no special arrows stocked: off hand stays empty");
		});
	}

	/* 4: with Special arrows on, an empty off hand takes up to a stack of the special kind with the highest count (30 poison over 10 spectral) */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 1200, batch = "archerArmoury2")
	public static void archerTakesMostStockedSpecialArrow(GameTestHelper helper) {
		Scene s = scene(helper, "aw_quiver5");
		NpcCombat[] archer = {null};
		ItemStack poison = PotionContents.createItemStack(Items.TIPPED_ARROW, Potions.POISON);
		helper.onEachTick(() -> {
			if (archer[0] == null && ready(s)) {
				s.armoury.getSettings().handOutSpecial = true; //the Special arrows switch is off by default
				stock(s, new ItemStack(Items.SPECTRAL_ARROW, 10), poison.copyWithCount(30));
				archer[0] = archer(helper, s.owner, 13, 13, true);
				archer[0].setQuiver(64); //full: only the off hand takes it there
			}
		});
		helper.succeedWhen(() -> {
			check(helper, archer[0] != null && ItemStack.isSameItemSameComponents(archer[0].getOffhandItem(), poison) && archer[0].getOffhandItem().getCount() == 30,
					"the off hand holds the 30 poison arrows: " + (archer[0] == null ? "-" : archer[0].getOffhandItem()));
			check(helper, s.warehouse.getCountOf(new ItemStack(Items.SPECTRAL_ARROW)) == 10, "the 10 spectral arrows stay");
			check(helper, archer[0].getQuiver() == 64, "the full quiver takes nothing");
		});
	}

	/* 5: with the archer row's main gear off, the archer walks for neither a bow nor arrows */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 500)
	public static void archerRowOffNoArrowTrip(GameTestHelper helper) {
		Scene s = scene(helper, "aw_quiver6");
		NpcCombat[] archer = {null};
		Vec3[] start = {null};
		long[] at = {-1};
		helper.onEachTick(() -> {
			if (archer[0] == null && ready(s)) {
				s.armoury.getSettings().row("archer").main = false;
				stock(s, new ItemStack(Items.BOW));
				stockArrows(s, 200);
				archer[0] = archer(helper, s.owner, 13, 13, false);
				start[0] = archer[0].position();
				at[0] = helper.getLevel().getGameTime();
			}
			//the armoury trip goal never starts (its position is not checked: an idle archer with AI may wander a little)
			if (archer[0] != null) {
				boolean trip = archer[0].goalSelector.getAvailableGoals().stream()
						.anyMatch(g -> g.isRunning() && g.getGoal() instanceof net.shadowmage.ancientwarfare.npc.ai.owned.NpcAIPlayerOwnedFetchGear);
				check(helper, !trip, "no armoury trip starts (moved " + archer[0].position().distanceTo(start[0]) + ")");
			}
		});
		helper.succeedWhen(() -> {
			check(helper, at[0] >= 0 && helper.getLevel().getGameTime() - at[0] >= 400, "400 ticks watched");
			check(helper, archer[0].getQuiver() == 0 && archer[0].getMainHandItem().isEmpty(), "no bow, no arrows");
			check(helper, !ArmouryRules.serves(s.armoury, archer[0]), "not served with the row's main gear off");
			check(helper, s.warehouse.getCountOf(new ItemStack(Items.ARROW)) == 200, "the arrows stay");
		});
	}

	/* 6: Use armoury off: 64 arrows in its off hand are arrow shots (35 apart), it never walks to the armoury */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 600, batch = "archerShots4")
	public static void archerOwnArrowsUseArmouryOff(GameTestHelper helper) {
		Scene s = scene(helper, "aw_quiver7");
		NpcCombat[] archer = {null};
		Cow[] husk = {null};
		Vec3[] start = {null};
		List<Shot> shots = new ArrayList<>();
		watchShots(helper, () -> archer[0], shots);
		helper.onEachTick(() -> {
			if (archer[0] == null && ready(s)) {
				stockArrows(s, 200);
				archer[0] = archer(helper, s.owner, 13, 4, true);
				archer[0].setUseArmoury(false);
				archer[0].setDoNotPursue(true);
				archer[0].getLevelingStats().setLevel(archer[0].getLevelingStats().getMaxLevel());
				archer[0].setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.ARROW, 64));
				husk[0] = target(helper, 13, 10);
				start[0] = archer[0].position();
			}
			if (archer[0] != null) {
				archer[0].setTarget(husk[0]);
				check(helper, archer[0].position().distanceTo(start[0]) < 2, "the archer stays");
			}
		});
		helper.succeedWhen(() -> {
			check(helper, shots.size() >= 4 && shots.size() <= 64, "4 shots");
			for (long g : gaps(shots).subList(0, 3)) {
				check(helper, about(g, 35), "arrow shots 35 apart: " + gaps(shots));
			}
			check(helper, archer[0].getOffhandItem().getCount() == 64 - shots.size(), "one off-hand arrow per shot: " + archer[0].getOffhandItem().getCount() + " after " + shots.size());
			check(helper, archer[0].getQuiver() == 0 && s.warehouse.getCountOf(new ItemStack(Items.ARROW)) == 200, "the armoury gave nothing");
		});
	}

	/* 7: a worn bow (5 % left) with Takes worn gear on and a new bow stocked goes to the warehouse (W4 with a bow) */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 1200, batch = "archerArmoury3")
	public static void archerWornBowHandedIn(GameTestHelper helper) {
		Scene s = scene(helper, "aw_quiver8");
		NpcCombat[] archer = {null};
		helper.onEachTick(() -> {
			if (archer[0] == null && ready(s)) {
				s.armoury.getSettings().takesWorn = true;
				stock(s, new ItemStack(Items.BOW));
				archer[0] = archer(helper, s.owner, 13, 13, true);
				ItemStack bow = archer[0].getMainHandItem();
				bow.setDamageValue(bow.getMaxDamage() * 95 / 100);
			}
		});
		helper.succeedWhen(() -> {
			check(helper, archer[0] != null && archer[0].getMainHandItem().is(Items.BOW) && archer[0].getMainHandItem().getDamageValue() == 0, "the archer holds the new bow");
			check(helper, s.warehouse.getCountOf(new ItemStack(Items.BOW)) == 0, "the new bow was taken");
			check(helper, s.warehouse.storedCounts().keySet().stream().anyMatch(k -> k.getItemStack().is(Items.BOW) && k.getItemStack().getDamageValue() > 0),
					"the worn bow is in the warehouse");
		});
	}

	/* 9 + saves: the quiver is saved (absent = 0), kept by a repack, and drops as 64 + 36 plain arrows at death */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 100)
	public static void archerQuiverSavedRepackedDropped(GameTestHelper helper) {
		floor(helper);
		ServerPlayer owner = player(helper, "aw_quiver9");
		NpcCombat archer = archer(helper, owner, 8, 8, true);
		archer.setQuiver(100);
		//save and load
		CompoundTag tag = new CompoundTag();
		archer.saveWithoutId(tag);
		check(helper, tag.getInt("quiver") == 100, "saved as quiver 100");
		NpcCombat loaded = (NpcCombat) AWNPCEntities.createNpc(helper.getLevel(), "combat", "archer", "");
		loaded.load(tag);
		check(helper, loaded.getQuiver() == 100, "loaded 100");
		tag.remove("quiver");
		NpcCombat old = (NpcCombat) AWNPCEntities.createNpc(helper.getLevel(), "combat", "archer", "");
		old.load(tag);
		check(helper, old.getQuiver() == 0, "an old save without quiver loads 0");
		//repack: the spawner item keeps it
		ItemStack item = ItemNpcSpawner.getSpawnerItemForNpc(archer);
		NpcBase back = ItemNpcSpawner.createNpcFromItem(helper.getLevel(), item);
		check(helper, back instanceof NpcCombat c && c.getQuiver() == 100, "repack keeps the quiver");
		//death
		archer.kill();
		helper.runAfterDelay(2, () -> {
			List<Integer> counts = new ArrayList<>();
			for (ItemEntity e : helper.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(archer.blockPosition()).inflate(4))) {
				if (e.getItem().is(Items.ARROW)) {
					counts.add(e.getItem().getCount());
				}
			}
			counts.sort(null);
			check(helper, counts.equals(List.of(36, 64)), "dropped 64 + 36 arrows: " + counts);
			helper.succeed();
		});
	}

	/* the Served tab: an archer below half with no arrows in stock lacks "arrows"; at half or more it is armed; the counts */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 200)
	public static void archerServedRowArrows(GameTestHelper helper) {
		Scene s = scene(helper, "aw_quiver10");
		NpcCombat[] archer = {null};
		helper.onEachTick(() -> {
			if (archer[0] == null && ready(s)) {
				s.armoury.getSettings().row("archer").armourMode = net.shadowmage.ancientwarfare.automation.armoury.ArmourySettings.ArmourFilter.NONE; //only arrows can be short
				archer[0] = archer(helper, s.owner, 9, 12, true);
				archer[0].setQuiver(10);
			}
		});
		helper.succeedWhen(() -> {
			check(helper, archer[0] != null, "archer placed");
			archer[0].setQuiver(10); //a retry after a failed second half starts again from 10
			ContainerArmoury.Row row = ContainerArmoury.rowsFor(s.armoury).stream().filter(r -> r.entityId == archer[0].getId()).findFirst().orElse(null);
			check(helper, row != null && row.status == ArmouryRules.Status.LACKS && row.missing.isEmpty() && row.arrowsLow && !row.arrowsInStock && row.quiver == 10 && row.quiverCap == 64,
					"lacks arrows, none in stock, 10 / 64: " + (row == null ? "no row" : row.status + " low " + row.arrowsLow + " stock " + row.arrowsInStock + " " + row.quiver + " / " + row.quiverCap
							+ " missing " + row.missing + " why " + row.notServed + " class " + row.rowClass));
			archer[0].setQuiver(32);
			ContainerArmoury.Row full = ContainerArmoury.rowsFor(s.armoury).stream().filter(r -> r.entityId == archer[0].getId()).findFirst().orElse(null);
			check(helper, full != null && full.status == ArmouryRules.Status.ARMED && !full.arrowsLow, "at half: armed");
			check(helper, ArcherAmmo.capacity(1) == 64 && ArcherAmmo.capacity(4) == 256, "capacities 64 .. 256");
		});
	}

	/* a priest's resurrection: the town hall's death entry is made before the quiver drops; the raised archer has an empty quiver */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 100)
	public static void archerResurrectedWithoutQuiver(GameTestHelper helper) {
		floor(helper);
		ServerPlayer owner = player(helper, "aw_quiver11");
		NpcCombat archer = archer(helper, owner, 8, 8, false);
		archer.setQuiver(100);
		//NpcPlayerOwned.die: the town hall's entry first, then the drops
		net.shadowmage.ancientwarfare.npc.tile.TileTownHall.NpcDeathEntry entry = new net.shadowmage.ancientwarfare.npc.tile.TileTownHall.NpcDeathEntry(archer, helper.getLevel().damageSources().genericKill(), true);
		archer.kill();
		helper.runAfterDelay(2, () -> {
			int dropped = 0;
			for (ItemEntity e : helper.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(archer.blockPosition()).inflate(4))) {
				if (e.getItem().is(Items.ARROW)) {
					dropped += e.getItem().getCount();
				}
			}
			check(helper, dropped == 100, "the quiver dropped at death: " + dropped);
			NpcBase raised = net.shadowmage.ancientwarfare.npc.ai.owned.NpcAIPlayerOwnedPriest.raisedFrom(helper.getLevel(), entry.stackToSpawn);
			check(helper, raised instanceof NpcCombat, "the entry raises an archer");
			check(helper, ((NpcCombat) raised).getQuiver() == 0, "the raised archer's quiver is empty, not " + ((NpcCombat) raised).getQuiver());
			helper.succeed();
		});
	}

	/* a mod answering LivingGetProjectileEvent with a copy: the shot fires the mod's arrow and still uses one from the off hand */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 100, batch = "archerShots5")
	public static void archerOffhandUsedWhenModOffersCopy(GameTestHelper helper) {
		NpcCombat archer = shooter(helper, "aw_quiver12", 3, 3);
		ItemStack tipped = PotionContents.createItemStack(Items.TIPPED_ARROW, Potions.POISON);
		tipped.setCount(2);
		archer.setItemSlot(EquipmentSlot.OFFHAND, tipped);
		Cow cow = target(helper, 3, 10);
		java.util.function.Consumer<net.neoforged.neoforge.event.entity.living.LivingGetProjectileEvent> copier = e -> {
			if (e.getEntity() == archer) {
				e.setProjectileItemStack(new ItemStack(Items.SPECTRAL_ARROW, 64));
			}
		};
		net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(copier);
		ArcherAmmo.Source source;
		try {
			source = ArcherAmmo.shoot(archer, cow, 1.0F, 0.0F);
		} finally {
			net.neoforged.neoforge.common.NeoForge.EVENT_BUS.unregister(copier);
		}
		check(helper, source == ArcherAmmo.Source.OFF_HAND, "it shot from the off hand: " + source);
		check(helper, archer.getOffhandItem().getCount() == 1, "one off-hand arrow used up, " + archer.getOffhandItem().getCount() + " left of 2");
		boolean spectral = !helper.getLevel().getEntitiesOfClass(net.minecraft.world.entity.projectile.SpectralArrow.class, new AABB(archer.blockPosition()).inflate(8)).isEmpty();
		check(helper, spectral, "the mod's arrow (spectral) was fired");
		helper.succeed();
	}
}
