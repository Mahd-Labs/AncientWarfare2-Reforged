package net.shadowmage.ancientwarfare.npc.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.npc.entity.NpcBase;
import net.shadowmage.ancientwarfare.npc.entity.NpcCombat;
import net.shadowmage.ancientwarfare.npc.init.AWNPCEntities;
import net.shadowmage.ancientwarfare.npc.item.BatonCommands;
import net.shadowmage.ancientwarfare.npc.npc_command.NpcCommand;
import net.shadowmage.ancientwarfare.npc.npc_command.NpcCommand.CommandType;
import net.shadowmage.ancientwarfare.npc.registry.FactionRegistry;

import java.util.List;
import java.util.UUID;

/*
 * A medic's "Heals all" switch: off (the default, also for medics saved before it) it heals players and NPCs only; on it
 * also heals the other creatures it is not hostile towards. The command baton's Heal order makes the selected medics heal
 * the aimed-at target whatever the switch says, anywhere, until it is healed or a new order comes. Faction priests are
 * unchanged.
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class MedicHealToggleGameTests {
	private static final String TEMPLATE = "npc_empty";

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
		return p;
	}

	/* a player that takes packets (screen data), in survival */
	private static ServerPlayer playerWithConnection(GameTestHelper helper, String name) {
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

	private static void floor(GameTestHelper helper) {
		for (int x = 0; x < 16; x++) {
			for (int z = 0; z < 16; z++) {
				helper.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
			}
		}
	}

	private static <T extends Entity> T place(GameTestHelper helper, T entity, int x, int z) {
		Vec3 pos = Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(x, 2, z)));
		entity.moveTo(pos.x, pos.y, pos.z, 0, 0);
		if (entity instanceof NpcBase npc) {
			npc.setHomeAreaAtCurrentPosition();
			npc.setHomeSetByPlayer(true);
		}
		helper.getLevel().addFreshEntity(entity);
		return entity;
	}

	@SuppressWarnings("unchecked")
	private static <T extends NpcBase> T owned(GameTestHelper helper, ServerPlayer owner, String subType, int x, int z) {
		NpcBase npc = net.shadowmage.ancientwarfare.gametest.GameTestSupport.createNpcWithStarterGear(helper.getLevel(), "combat", subType, "");
		if (npc == null) {
			throw new GameTestAssertException("could not create " + subType);
		}
		npc.setOwner(owner);
		npc.setFoodRemaining(6000);
		return (T) place(helper, npc, x, z);
	}

	private static NpcCombat medic(GameTestHelper helper, ServerPlayer owner, int x, int z) {
		NpcCombat medic = owned(helper, owner, "medic", x, z);
		if (!"medic".equals(medic.getNpcSubType())) {
			throw new GameTestAssertException("the medic sub type was not created: " + medic.getNpcSubType());
		}
		return medic;
	}

	/* a creature that stays put, at the given health */
	private static <T extends Mob> T hurt(GameTestHelper helper, T mob, int x, int z, float health) {
		mob.setNoAi(true);
		place(helper, mob, x, z);
		mob.setHealth(health);
		return mob;
	}

	private static net.minecraft.world.entity.animal.Cow cow(GameTestHelper helper, int x, int z) {
		return hurt(helper, EntityType.COW.create(helper.getLevel()), x, z, 4);
	}

	private static NpcCommand.Command healAt(Entity target) {
		return new NpcCommand.Command(CommandType.HEAL, target.getId());
	}

	/* 1: off, a hurt cow and no hurt NPC in range: the cow is not healed */
	@GameTest(template = TEMPLATE, timeoutTicks = 200)
	public static void medicOffLeavesHurtCow(GameTestHelper helper) {
		floor(helper);
		NpcCombat medic = medic(helper, player(helper, "aw_medic1"), 4, 8);
		var cow = cow(helper, 8, 8);
		check(helper, !medic.healsAll(), "a new medic starts with Heals all off");
		helper.runAfterDelay(160, () -> {
			check(helper, cow.getHealth() == 4, "the cow was healed by a medic with Heals all off: " + cow.getHealth());
			helper.succeed();
		});
	}

	/* 2: off, a hurt cow (nearer) and a hurt soldier: the soldier is healed, the cow is not */
	@GameTest(template = TEMPLATE, timeoutTicks = 400)
	public static void medicOffHealsSoldierNotCow(GameTestHelper helper) {
		floor(helper);
		ServerPlayer owner = player(helper, "aw_medic2");
		NpcCombat medic = medic(helper, owner, 4, 8);
		var cow = cow(helper, 6, 8);
		NpcCombat soldier = owned(helper, owner, "soldier", 11, 8);
		soldier.setNoAi(true);
		float start = soldier.getMaxHealth() * 0.4f;
		soldier.setHealth(start);
		helper.succeedWhen(() -> {
			check(helper, soldier.getHealth() > start, "the soldier was not healed");
			check(helper, cow.getHealth() == 4, "the cow was healed: " + cow.getHealth());
			check(helper, !medic.healsAll(), "Heals all stayed off");
		});
	}

	/* 3: on, a hurt cow only: the cow is healed (as before the switch) */
	@GameTest(template = TEMPLATE, timeoutTicks = 400)
	public static void medicOnHealsCow(GameTestHelper helper) {
		floor(helper);
		NpcCombat medic = medic(helper, player(helper, "aw_medic3"), 4, 8);
		medic.setHealsAll(true);
		var cow = cow(helper, 8, 8);
		helper.succeedWhen(() -> check(helper, cow.getHealth() > 4, "the cow was not healed by a medic with Heals all on"));
	}

	/*
	 * 4: off, a hurt NPC of a faction friendly to the owner is healed; a hostile one is not. The owner has no standing
	 * entry (0: friendly); the hostile one turned hostile to the owner when the owner hit it (its revenge list).
	 */
	@GameTest(template = TEMPLATE, timeoutTicks = 400)
	public static void medicOffFactionNpcs(GameTestHelper helper) {
		floor(helper);
		String friendly = FactionRegistry.getFactionNames().stream().sorted().findFirst().orElse(null);
		check(helper, friendly != null, "a faction exists");
		String hostile = friendly;
		ServerPlayer owner = player(helper, "aw_medic4");
		NpcCombat medic = medic(helper, owner, 8, 8);
		NpcBase friend = AWNPCEntities.createNpc(helper.getLevel(), "faction.soldier", "", friendly);
		NpcBase enemy = AWNPCEntities.createNpc(helper.getLevel(), "faction.soldier", "", hostile);
		check(helper, friend != null && enemy != null, "faction soldiers created");
		friend.setNoAi(true);
		enemy.setNoAi(true);
		place(helper, friend, 4, 8);
		place(helper, enemy, 12, 8);
		enemy.hurt(helper.getLevel().damageSources().playerAttack(owner), 1);
		float friendStart = friend.getMaxHealth() * 0.4f;
		float enemyStart = enemy.getMaxHealth() * 0.4f;
		friend.setHealth(friendStart);
		enemy.setHealth(enemyStart);
		check(helper, !medic.isHostileTowards(friend) && medic.isHostileTowards(enemy), "set-up: a " + friendly + " soldier friendly, one hit by the owner hostile");
		helper.succeedWhen(() -> {
			check(helper, friend.getHealth() > friendStart, "the friendly-faction soldier was not healed");
			check(helper, enemy.getHealth() <= enemyStart, "the hostile-faction soldier was healed: " + enemy.getHealth());
		});
	}

	/* 5: off, another owner's hurt NPC (not team or friend) is not healed (unchanged) */
	@GameTest(template = TEMPLATE, timeoutTicks = 200)
	public static void medicOffSkipsOtherOwnersNpc(GameTestHelper helper) {
		floor(helper);
		medic(helper, player(helper, "aw_medic5"), 4, 8);
		NpcCombat stranger = owned(helper, player(helper, "aw_medic5_other"), "soldier", 8, 8);
		stranger.setNoAi(true);
		float start = stranger.getMaxHealth() * 0.4f;
		stranger.setHealth(start);
		helper.runAfterDelay(160, () -> {
			check(helper, stranger.getHealth() <= start, "another owner's soldier was healed: " + stranger.getHealth());
			helper.succeed();
		});
	}

	/* 6: a medic saved before the switch (no "healsAll") loads with it off; a saved "on" comes back on */
	@GameTest(template = TEMPLATE, timeoutTicks = 40)
	public static void medicHealsAllSaveAndOldSave(GameTestHelper helper) {
		floor(helper);
		ServerPlayer owner = player(helper, "aw_medic6");
		NpcCombat medic = medic(helper, owner, 4, 8);
		medic.setNoAi(true);
		medic.setHealsAll(true);
		CompoundTag saved = medic.saveWithoutId(new CompoundTag());
		saved.remove("UUID"); //the copies keep their own
		NpcCombat copy = medic(helper, owner, 8, 8);
		copy.setNoAi(true);
		copy.load(saved);
		check(helper, copy.healsAll(), "a saved Heals all on loads on");
		CompoundTag old = saved.copy();
		old.remove("healsAll");
		NpcCombat oldMedic = medic(helper, owner, 10, 8);
		oldMedic.setNoAi(true);
		oldMedic.setHealsAll(true);
		oldMedic.load(old);
		check(helper, !oldMedic.healsAll(), "an old save without healsAll loads off");
		helper.succeed();
	}

	/* 7: the switch sent from the screen by a player who is not the owner or on its team is refused; the owner's is taken */
	@GameTest(template = TEMPLATE, timeoutTicks = 40, batch = "medicHealToggleScreen")
	public static void medicHealsAllToggleOwnerOnly(GameTestHelper helper) {
		if (net.shadowmage.ancientwarfare.gametest.GameTestSupport.skipMockServerPlayerTestWithEpicFight(helper, "medicHealsAllToggleOwnerOnly")) {
			return;
		}
		floor(helper);
		ServerPlayer owner = playerWithConnection(helper, "aw_medic7");
		ServerPlayer stranger = playerWithConnection(helper, "aw_medic7_other");
		try {
			NpcCombat medic = medic(helper, owner, 8, 8);
			medic.setNoAi(true);
			CompoundTag on = new CompoundTag();
			on.putString("set", "healsAll");
			on.putBoolean("value", true);
			var strangers = (net.shadowmage.ancientwarfare.npc.container.ContainerNpcInventory) net.shadowmage.ancientwarfare.core.network.NetworkHandler
					.createContainerForTest(net.shadowmage.ancientwarfare.core.network.NetworkHandler.GUI_NPC_INVENTORY, stranger, medic.getId(), 0, 0);
			strangers.handlePacketData(on.copy());
			check(helper, !medic.healsAll(), "a stranger switched Heals all on");
			var owners = (net.shadowmage.ancientwarfare.npc.container.ContainerNpcInventory) net.shadowmage.ancientwarfare.core.network.NetworkHandler
					.createContainerForTest(net.shadowmage.ancientwarfare.core.network.NetworkHandler.GUI_NPC_INVENTORY, owner, medic.getId(), 0, 0);
			owners.handlePacketData(on.copy());
			check(helper, medic.healsAll(), "the owner could not switch Heals all on");
		}
		finally {
			helper.getLevel().getServer().getPlayerList().remove(owner);
			helper.getLevel().getServer().getPlayerList().remove(stranger);
		}
		helper.succeed();
	}

	/* 8: baton Heal on a hurt cow with the switch off: the medic heals it to full, then the order ends */
	@GameTest(template = TEMPLATE, timeoutTicks = 700)
	public static void batonHealCowToFull(GameTestHelper helper) {
		floor(helper);
		ServerPlayer owner = player(helper, "aw_medic8");
		NpcCombat medic = medic(helper, owner, 4, 8);
		var cow = cow(helper, 8, 8);
		cow.setHealth(cow.getMaxHealth() - 2);
		int ordered = NpcCommand.handleHealCommand(owner, healAt(cow), List.of(medic));
		check(helper, ordered == 1 && medic.forcedHealTarget() == cow, "the medic took the Heal order: " + ordered);
		helper.succeedWhen(() -> {
			check(helper, cow.getHealth() >= cow.getMaxHealth(), "the cow is not at full health: " + cow.getHealth());
			check(helper, medic.forcedHealTarget() == null, "the Heal order did not end at full health");
			check(helper, !medic.healsAll(), "Heals all stayed off");
		});
	}

	/* 9: baton Heal on a target 30 blocks away: the medic walks there and heals it. The template is 16 x 42, so the walk is
	 * inside the test's own area: the test framework force-loads all of it and no other test is placed on it. */
	@GameTest(template = "npc_long_walk", timeoutTicks = 900, batch = "medicHealFar")
	public static void batonHealFarTarget(GameTestHelper helper) {
		floor(helper);
		ServerPlayer owner = player(helper, "aw_medic9");
		NpcCombat medic = medic(helper, owner, 8, 8);
		//a walled-in stone walk to z 38, the cow at its end
		for (int z = 16; z <= 40; z++) {
			for (int x = 6; x <= 10; x++) {
				helper.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
				helper.setBlock(new BlockPos(x, 2, z), x == 6 || x == 10 || z == 40 ? Blocks.STONE_BRICK_WALL : Blocks.AIR);
				helper.setBlock(new BlockPos(x, 3, z), Blocks.AIR);
			}
		}
		net.minecraft.world.entity.animal.Cow cow = hurt(helper, EntityType.COW.create(helper.getLevel()), 8, 38, 4);
		check(helper, medic.distanceTo(cow) > 25, "set-up: the cow is far away (" + medic.distanceTo(cow) + ")");
		check(helper, NpcCommand.handleHealCommand(owner, healAt(cow), List.of(medic)) == 1, "the medic took the Heal order");
		helper.succeedWhen(() -> {
			check(helper, cow.getHealth() > 4, "the far cow was not healed (medic " + medic.distanceTo(cow) + " blocks away at " + helper.relativePos(medic.blockPosition())
					+ ", cow at " + helper.relativePos(cow.blockPosition()) + ", order " + (medic.forcedHealTarget() != null) + ", target " + medic.getTarget()
					+ ", goals " + medic.goalSelector.getAvailableGoals().stream().filter(g -> g.isRunning()).map(g -> g.getGoal().getClass().getSimpleName()).toList()
					+ ", nav done " + medic.getNavigation().isDone() + ")");
			AncientWarfare.LOG.info("MEDIC_HEAL_FAR: healed at tick {}, speed {}", helper.getTick(), medic.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED));
			cow.discard();
			medic.discard();
		});
	}

	/* 10: baton Heal on a zombie: refused, no order */
	@GameTest(template = TEMPLATE, timeoutTicks = 40)
	public static void batonHealRefusesZombie(GameTestHelper helper) {
		floor(helper);
		ServerPlayer owner = player(helper, "aw_medic10");
		NpcCombat medic = medic(helper, owner, 4, 8);
		medic.setNoAi(true);
		var zombie = hurt(helper, EntityType.ZOMBIE.create(helper.getLevel()), 8, 8, 5);
		check(helper, NpcCommand.handleHealCommand(owner, healAt(zombie), List.of(medic)) == 0, "a Heal order at a zombie was taken");
		check(helper, medic.forcedHealTarget() == null, "the medic has a Heal order at the zombie");
		check(helper, BatonCommands.healGreyReason(new net.minecraft.world.phys.EntityHitResult(zombie)) != null, "the Heal tile is not greyed at a zombie");
		zombie.discard();
		helper.succeed();
	}

	/* 11: Heal with a soldier and a medic selected: only the medic takes it; the preview leaves the soldier out */
	@GameTest(template = TEMPLATE, timeoutTicks = 40)
	public static void batonHealOnlyMedics(GameTestHelper helper) {
		floor(helper);
		ServerPlayer owner = player(helper, "aw_medic11");
		NpcCombat medic = medic(helper, owner, 4, 8);
		NpcCombat soldier = owned(helper, owner, "soldier", 6, 8);
		medic.setNoAi(true);
		soldier.setNoAi(true);
		var cow = cow(helper, 10, 8);
		check(helper, NpcCommand.handleHealCommand(owner, healAt(cow), List.of(soldier, medic)) == 1, "not exactly one NPC took the Heal order");
		check(helper, medic.forcedHealTarget() == cow && soldier.forcedHealTarget() == null, "the medic, not the soldier, took the order");
		BatonCommands.HealSplit split = BatonCommands.healSplit(List.of(soldier, medic));
		check(helper, split.medics() == 1 && split.leftOut().equals(List.of(soldier)), "the preview counts 1 medic and leaves the soldier out: " + split);
		helper.succeed();
	}

	/* 12: a new baton order during a Heal ends the Heal */
	@GameTest(template = TEMPLATE, timeoutTicks = 40)
	public static void batonNewOrderEndsHeal(GameTestHelper helper) {
		floor(helper);
		ServerPlayer owner = player(helper, "aw_medic12");
		NpcCombat medic = medic(helper, owner, 4, 8);
		medic.setNoAi(true);
		var cow = cow(helper, 10, 8);
		check(helper, NpcCommand.handleHealCommand(owner, healAt(cow), List.of(medic)) == 1 && medic.forcedHealTarget() == cow, "the medic took the Heal order");
		medic.handlePlayerCommand(new NpcCommand.Command(CommandType.MOVE, helper.absolutePos(new BlockPos(4, 2, 4))));
		check(helper, medic.forcedHealTarget() == null, "a Move order did not end the Heal");
		check(helper, NpcCommand.handleHealCommand(owner, healAt(cow), List.of(medic)) == 1, "the medic took a second Heal order");
		medic.handlePlayerCommand(new NpcCommand.Command(CommandType.CLEAR_COMMAND, medic.blockPosition()));
		check(helper, medic.forcedHealTarget() == null, "Clear command did not end the Heal");
		helper.succeed();
	}

	/* 13: a faction priest still heals a hurt cow (it has no switch) */
	@GameTest(template = TEMPLATE, timeoutTicks = 400)
	public static void factionPriestStillHealsCow(GameTestHelper helper) {
		floor(helper);
		String faction = FactionRegistry.getFactionNames().stream().sorted().findFirst().orElse(null);
		check(helper, faction != null, "a faction exists");
		NpcBase priest = AWNPCEntities.createNpc(helper.getLevel(), "faction.priest", "", faction);
		check(helper, priest != null, "a faction priest was created");
		place(helper, priest, 4, 8);
		LivingEntity cow = cow(helper, 7, 8);
		helper.succeedWhen(() -> check(helper, cow.getHealth() > 4, "the faction priest did not heal the cow"));
	}

	/* 14: a repack keeps the Heals all switch (the spawner item); an item from before the switch spawns it off */
	@GameTest(template = TEMPLATE, timeoutTicks = 40)
	public static void medicHealsAllKeptByRepack(GameTestHelper helper) {
		floor(helper);
		NpcCombat medic = medic(helper, player(helper, "aw_medic14"), 4, 8);
		medic.setNoAi(true);
		medic.setHealsAll(true);
		net.minecraft.world.item.ItemStack item = net.shadowmage.ancientwarfare.npc.item.ItemNpcSpawner.getSpawnerItemForNpc(medic);
		NpcBase back = net.shadowmage.ancientwarfare.npc.item.ItemNpcSpawner.createNpcFromItem(helper.getLevel(), item);
		check(helper, back instanceof NpcCombat c && c.isMedic() && c.healsAll(), "a repacked medic with Heals all on comes back on");
		medic.setHealsAll(false);
		NpcBase off = net.shadowmage.ancientwarfare.npc.item.ItemNpcSpawner.createNpcFromItem(helper.getLevel(),
				net.shadowmage.ancientwarfare.npc.item.ItemNpcSpawner.getSpawnerItemForNpc(medic));
		check(helper, off instanceof NpcCombat c && !c.healsAll(), "a repacked medic with Heals all off comes back off");
		helper.succeed();
	}
}
