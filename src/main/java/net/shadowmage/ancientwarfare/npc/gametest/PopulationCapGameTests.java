package net.shadowmage.ancientwarfare.npc.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.npc.config.AWNPCStatics;
import net.shadowmage.ancientwarfare.npc.entity.NpcBase;
import net.shadowmage.ancientwarfare.npc.entity.NpcPlayerOwned;
import net.shadowmage.ancientwarfare.npc.gamedata.PopulationCap;
import net.shadowmage.ancientwarfare.npc.gamedata.PopulationData;
import net.shadowmage.ancientwarfare.npc.init.AWNPCEntities;
import net.shadowmage.ancientwarfare.npc.item.ItemNpcSpawner;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/*
 * The population cap's count of owned NPCs per owner (one saved map of NPC UUIDs for the server) and the refusal of a
 * survival player's spawner placement at the cap.
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class PopulationCapGameTests {
	private static final String TEMPLATE = "npc_empty";

	private static void check(GameTestHelper helper, boolean condition, String message) {
		if (!condition) {
			throw new GameTestAssertException(message);
		}
	}

	private static void floor(GameTestHelper helper) {
		for (int x = 0; x < 16; x++) {
			for (int z = 0; z < 16; z++) {
				helper.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
			}
		}
	}

	/* a fake player of its own (unique name), survival, empty inventory, standing at (7, 2, 8) and looking straight down */
	private static ServerPlayer player(GameTestHelper helper, String name) {
		ServerPlayer p = net.neoforged.neoforge.common.util.FakePlayerFactory.get(helper.getLevel(),
				new com.mojang.authlib.GameProfile(UUID.nameUUIDFromBytes(name.getBytes(java.nio.charset.StandardCharsets.UTF_8)), name));
		p.getInventory().clearContent();
		p.setGameMode(GameType.SURVIVAL);
		p.getAbilities().instabuild = false;
		Vec3 at = Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(7, 2, 8)));
		p.moveTo(at.x, at.y, at.z, 0, 90);
		p.setXRot(90);
		return p;
	}

	private static NpcPlayerOwned owned(GameTestHelper helper, ServerPlayer owner, BlockPos rel) {
		NpcBase created = AWNPCEntities.createNpc(helper.getLevel(), "worker", "farmer", "");
		if (!(created instanceof NpcPlayerOwned npc)) {
			throw new GameTestAssertException("could not create a worker");
		}
		npc.setOwner(owner);
		npc.setFoodRemaining(6000);
		npc.setNoAi(true);
		Vec3 pos = Vec3.atBottomCenterOf(helper.absolutePos(rel));
		npc.moveTo(pos.x, pos.y, pos.z, 0, 0);
		npc.setHomeAreaAtCurrentPosition();
		helper.getLevel().addFreshEntity(npc);
		return npc;
	}

	private static PopulationData data(GameTestHelper helper) {
		return PopulationData.get(helper.getLevel());
	}

	private static int count(GameTestHelper helper, ServerPlayer p) {
		return data(helper).count(p.getUUID().toString());
	}

	/* fills the owner's count with stand-in UUIDs up to n; returns them for removal */
	private static List<UUID> fill(GameTestHelper helper, ServerPlayer p, int n) {
		List<UUID> ids = new ArrayList<>();
		long now = PopulationCap.now(helper.getLevel());
		while (count(helper, p) < n) {
			UUID id = UUID.randomUUID();
			data(helper).seen(id, p.getUUID().toString(), now);
			ids.add(id);
		}
		return ids;
	}

	private static void unfill(GameTestHelper helper, List<UUID> ids) {
		for (UUID id : ids) {
			data(helper).remove(id);
		}
	}

	private static List<NpcPlayerOwned> npcsAround(GameTestHelper helper) {
		return helper.getLevel().getEntitiesOfClass(NpcPlayerOwned.class, new AABB(helper.absolutePos(BlockPos.ZERO)).inflate(16));
	}

	/* 1: a spawner placement adds 1 to the owner's count; repacking removes 1; death removes 1 */
	@GameTest(template = TEMPLATE, timeoutTicks = 100, batch = "populationCap")
	public static void spawnerRepackAndDeathCount(GameTestHelper helper) {
		floor(helper);
		ServerPlayer p = player(helper, "aw_pop_t1");
		p.getAbilities().instabuild = true; //repack is creative only by default; creative placements count too
		ItemStack spawner = ItemNpcSpawner.getStackForNpcType("worker", "farmer");
		p.setItemInHand(InteractionHand.MAIN_HAND, spawner);
		spawner.use(helper.getLevel(), p, InteractionHand.MAIN_HAND);
		List<NpcPlayerOwned> placed = npcsAround(helper).stream().filter(n -> p.getUUID().equals(n.getOwner().getUUID())).toList();
		check(helper, placed.size() == 1, "the spawner placed " + placed.size() + " NPCs");
		check(helper, count(helper, p) == 1, "after a placement the count is " + count(helper, p));
		placed.get(0).repackEntity(p);
		check(helper, count(helper, p) == 0, "after a repack the count is " + count(helper, p));
		NpcPlayerOwned second = owned(helper, p, new BlockPos(9, 2, 9));
		check(helper, count(helper, p) == 1, "after a second NPC joined the count is " + count(helper, p));
		second.kill();
		helper.succeedWhen(() -> check(helper, second.isRemoved() && count(helper, p) == 0, "after a death the count is " + count(helper, p)));
	}

	/* 2: unloading the NPC's chunk and loading it again (the same UUID) leaves the count unchanged */
	@GameTest(template = TEMPLATE, timeoutTicks = 40, batch = "populationCap")
	public static void unloadAndReloadKeepsCount(GameTestHelper helper) {
		floor(helper);
		ServerPlayer p = player(helper, "aw_pop_t2");
		NpcPlayerOwned npc = owned(helper, p, new BlockPos(8, 2, 8));
		CompoundTag saved = new CompoundTag();
		npc.save(saved);
		npc.remove(Entity.RemovalReason.UNLOADED_TO_CHUNK);
		check(helper, count(helper, p) == 1, "an unloaded NPC stopped counting: " + count(helper, p));
		Entity back = net.minecraft.world.entity.EntityType.create(saved, helper.getLevel()).orElseThrow();
		check(helper, back.getUUID().equals(npc.getUUID()), "the reloaded NPC has another UUID");
		helper.getLevel().addFreshEntity(back);
		check(helper, count(helper, p) == 1, "the reloaded NPC counted twice: " + count(helper, p));
		back.discard();
		check(helper, count(helper, p) == 0, "after discarding the count is " + count(helper, p));
		helper.succeed();
	}

	/* 3: the same UUID joining twice counts once */
	@GameTest(template = TEMPLATE, timeoutTicks = 20, batch = "populationCap")
	public static void sameUuidCountsOnce(GameTestHelper helper) {
		ServerPlayer p = player(helper, "aw_pop_t3");
		UUID id = UUID.randomUUID();
		data(helper).seen(id, p.getUUID().toString(), 1);
		data(helper).seen(id, p.getUUID().toString(), 2);
		check(helper, count(helper, p) == 1, "the same NPC joining twice counted " + count(helper, p));
		data(helper).remove(id);
		check(helper, count(helper, p) == 0, "after removal the count is " + count(helper, p));
		helper.succeed();
	}

	/* 4: a creative owner change (setOwnerName) moves the count from A to B */
	@GameTest(template = TEMPLATE, timeoutTicks = 20, batch = "populationCap")
	public static void ownerChangeMovesCount(GameTestHelper helper) {
		floor(helper);
		ServerPlayer a = player(helper, "aw_pop_t4a");
		ServerPlayer b = player(helper, "aw_pop_t4b");
		NpcPlayerOwned npc = owned(helper, a, new BlockPos(8, 2, 8));
		check(helper, count(helper, a) == 1 && count(helper, b) == 0, "before: A " + count(helper, a) + ", B " + count(helper, b));
		npc.setOwner(b); //as the creative controls' owner field does with an online player (setOwnerName looks the name up)
		check(helper, count(helper, a) == 0 && count(helper, b) == 1, "after setOwner: A " + count(helper, a) + ", B " + count(helper, b));
		npc.setOwnerName("aw_pop_t4_offline");
		String offline = PopulationData.nameKey("aw_pop_t4_offline");
		check(helper, count(helper, b) == 0 && data(helper).count(offline) == 1, "after setOwnerName: B " + count(helper, b) + ", by name " + data(helper).count(offline));
		npc.discard();
		helper.succeed();
	}

	/* 5: at the cap (50, no conquests) a survival placement is refused and the item kept; a creative one is not, and counts */
	@GameTest(template = TEMPLATE, timeoutTicks = 40, batch = "populationCapConfig")
	public static void survivalRefusedAtCapCreativeCounted(GameTestHelper helper) {
		floor(helper);
		ServerPlayer p = player(helper, "aw_pop_t5");
		boolean enabled = AWNPCStatics.conquestEnabled;
		int base = AWNPCStatics.townNpcCapBase;
		List<UUID> ids = new ArrayList<>();
		try {
			AWNPCStatics.conquestEnabled = true;
			AWNPCStatics.townNpcCapBase = 50;
			check(helper, PopulationCap.conquestAvailable(), "conquest is not available in the test world (structure generation off?)");
			check(helper, PopulationCap.capFor(helper.getLevel(), p.getUUID()) == 50, "the cap with no conquests is " + PopulationCap.capFor(helper.getLevel(), p.getUUID()));
			ids.addAll(fill(helper, p, 50));
			ItemStack spawner = ItemNpcSpawner.getStackForNpcType("worker", "farmer");
			p.setItemInHand(InteractionHand.MAIN_HAND, spawner);
			spawner.use(helper.getLevel(), p, InteractionHand.MAIN_HAND);
			check(helper, spawner.getCount() == 1, "the refused placement used the item up");
			check(helper, npcsAround(helper).isEmpty(), "an NPC appeared over the cap");
			check(helper, count(helper, p) == 50, "the count changed on a refusal: " + count(helper, p));
			p.setGameMode(GameType.CREATIVE);
			p.getAbilities().instabuild = true;
			spawner.use(helper.getLevel(), p, InteractionHand.MAIN_HAND);
			check(helper, npcsAround(helper).size() == 1, "the creative placement was refused");
			check(helper, count(helper, p) == 51, "the creative placement did not count: " + count(helper, p));
			npcsAround(helper).forEach(Entity::discard);
		}
		finally {
			unfill(helper, ids);
			AWNPCStatics.conquestEnabled = enabled;
			AWNPCStatics.townNpcCapBase = base;
			p.setGameMode(GameType.SURVIVAL);
			p.getAbilities().instabuild = false;
		}
		helper.succeed();
	}

	/* 6: an NPC joining over the cap the way a priest's resurrection adds it (addFreshEntity) is not refused, and counts */
	@GameTest(template = TEMPLATE, timeoutTicks = 20, batch = "populationCap")
	public static void resurrectionOverCapCounted(GameTestHelper helper) {
		floor(helper);
		ServerPlayer p = player(helper, "aw_pop_t6");
		List<UUID> ids = fill(helper, p, PopulationCap.capFor(helper.getLevel(), p.getUUID()));
		try {
			int before = count(helper, p);
			NpcPlayerOwned npc = owned(helper, p, new BlockPos(8, 2, 8));
			check(helper, npc.isAddedToLevel() && !npc.isRemoved(), "the NPC over the cap did not join");
			check(helper, count(helper, p) == before + 1, "the NPC over the cap did not count: " + count(helper, p) + " (before " + before + ")");
			npc.discard();
		}
		finally {
			unfill(helper, ids);
		}
		helper.succeed();
	}

	/* 13 (fixed cap): with conquest off the cap is no_conquest_npc_cap */
	@GameTest(template = TEMPLATE, timeoutTicks = 20, batch = "populationCapConfig2")
	public static void conquestOffUsesFixedCap(GameTestHelper helper) {
		ServerPlayer p = player(helper, "aw_pop_t13");
		boolean enabled = AWNPCStatics.conquestEnabled;
		int fixed = AWNPCStatics.noConquestNpcCap;
		try {
			AWNPCStatics.conquestEnabled = false;
			AWNPCStatics.noConquestNpcCap = 321;
			check(helper, !PopulationCap.conquestAvailable(), "conquest available with conquest_enabled=false");
			check(helper, PopulationCap.capFor(helper.getLevel(), p.getUUID()) == 321, "the cap with conquest off is " + PopulationCap.capFor(helper.getLevel(), p.getUUID()));
		}
		finally {
			AWNPCStatics.conquestEnabled = enabled;
			AWNPCStatics.noConquestNpcCap = fixed;
		}
		helper.succeed();
	}

	/* 15: the data round-trips through NBT; no data loads as empty */
	@GameTest(template = TEMPLATE, timeoutTicks = 20, batch = "populationCap")
	public static void dataRoundTrips(GameTestHelper helper) {
		PopulationData d = new PopulationData("test");
		UUID a = UUID.randomUUID(), b = UUID.randomUUID(), c = UUID.randomUUID();
		d.seen(a, "owner-1", 10);
		d.seen(b, "owner-1", 20);
		d.seen(c, PopulationData.nameKey("Someone"), 30);
		PopulationData back = new PopulationData("test");
		back.readFromNBT(d.writeToNBT(new CompoundTag()));
		check(helper, back.count("owner-1") == 2 && back.count(PopulationData.nameKey("someone")) == 1 && back.contains(a) && back.contains(c),
				"the round trip lost entries: owner-1 " + back.count("owner-1"));
		PopulationData empty = new PopulationData("test");
		empty.readFromNBT(new CompoundTag());
		check(helper, empty.count("owner-1") == 0, "empty data counts something");
		//the login merge: entries kept under the name move to the UUID
		UUID player = UUID.randomUUID();
		back.moveNameKey("SOMEONE", player);
		check(helper, back.count(player.toString()) == 1 && back.count(PopulationData.nameKey("someone")) == 0, "the name entries did not move at login");
		helper.succeed();
	}

	/* 16: the self-check drops an entry older than population_forget_days; the NPC re-adds itself on its next join */
	@GameTest(template = TEMPLATE, timeoutTicks = 20, batch = "populationCap")
	public static void forgetsOldEntriesAndReadds(GameTestHelper helper) {
		floor(helper);
		ServerPlayer p = player(helper, "aw_pop_t16");
		NpcPlayerOwned npc = owned(helper, p, new BlockPos(8, 2, 8));
		CompoundTag saved = new CompoundTag();
		npc.save(saved);
		npc.remove(Entity.RemovalReason.UNLOADED_TO_CHUNK);
		long now = PopulationCap.now(helper.getLevel());
		long days = AWNPCStatics.populationForgetDays;
		data(helper).forgetOlderThan(now + days * 24000L + 1, days * 24000L);
		check(helper, count(helper, p) == 0 && !data(helper).contains(npc.getUUID()), "the old entry was not forgotten: " + count(helper, p));
		Entity back = net.minecraft.world.entity.EntityType.create(saved, helper.getLevel()).orElseThrow();
		helper.getLevel().addFreshEntity(back);
		check(helper, count(helper, p) == 1, "the NPC did not re-add itself: " + count(helper, p));
		back.discard();
		helper.succeed();
	}

	/* the worth lists: unsorted and mismatched lists load by the rule (sorted, shorter length) */
	@GameTest(template = TEMPLATE, timeoutTicks = 20, batch = "populationCapConfig3")
	public static void worthListsLoadByRule(GameTestHelper helper) {
		try {
			PopulationCap.loadConfig(List.of(200, 50, 100), List.of(3, 1, 2));
			check(helper, PopulationCap.worthOf(30) == 0 && PopulationCap.worthOf(50) == 1 && PopulationCap.worthOf(150) == 2 && PopulationCap.worthOf(250) == 3,
					"unsorted steps: " + PopulationCap.worthOf(50) + " " + PopulationCap.worthOf(150) + " " + PopulationCap.worthOf(250));
			PopulationCap.loadConfig(List.of(10, 20), List.of(1));
			check(helper, PopulationCap.worthOf(30) == 1, "mismatched lists: value 30 is worth " + PopulationCap.worthOf(30));
			PopulationCap.loadConfig(List.of(), List.of());
			check(helper, PopulationCap.worthOf(100) == 2, "empty steps did not fall back to the default");
		}
		finally {
			PopulationCap.loadConfig(AWNPCStatics.conquestValueSteps, AWNPCStatics.conquestValueWorth);
		}
		helper.succeed();
	}
}
