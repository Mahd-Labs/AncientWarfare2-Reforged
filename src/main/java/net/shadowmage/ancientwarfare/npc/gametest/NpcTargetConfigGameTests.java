package net.shadowmage.ancientwarfare.npc.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.WrappedGoal;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.npc.ai.NpcAIAttackNearest;
import net.shadowmage.ancientwarfare.npc.ai.NpcAIFleeHostiles;
import net.shadowmage.ancientwarfare.npc.ai.NpcAIHurt;
import net.shadowmage.ancientwarfare.npc.ai.owned.NpcAIOwnerHurtByTarget;
import net.shadowmage.ancientwarfare.npc.config.AWNPCStatics;
import net.shadowmage.ancientwarfare.npc.init.AWNPCEntities;
import net.shadowmage.ancientwarfare.npc.entity.NoFriendlyFirePotion;
import net.shadowmage.ancientwarfare.npc.entity.NpcBase;
import net.shadowmage.ancientwarfare.npc.entity.NpcPlayerOwned;
import net.shadowmage.ancientwarfare.npc.entity.faction.NpcFaction;
import net.shadowmage.ancientwarfare.npc.registry.TargetOverrides;
import net.shadowmage.ancientwarfare.npc.registry.TargetRegistry;

import javax.annotation.Nullable;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/*
 * The server's target lists (ancientwarfare-npc.toml, npc_targets): extra_hostile_mobs are attacked on sight,
 * ignored_mobs never, and the ignore list beats every other list. Owned NPCs still fight an ignored mob that hurts them
 * or their owner. GameTest batches overlap in time, so each test sets the lists, checks and puts the old lists back in one
 * call: it asks the NPC's own target and flee goals directly instead of waiting for ticks.
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class NpcTargetConfigGameTests {
	private static final String TEMPLATE = "npc_empty";

	private static void check(boolean condition, String message) {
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

	/* sets both lists and returns what puts the old ones back */
	private static Runnable lists(List<String> extra, List<String> ignored) {
		List<String> oldExtra = AWNPCStatics.extraHostileMobs;
		List<String> oldIgnored = AWNPCStatics.ignoredMobs;
		AWNPCStatics.extraHostileMobs = extra;
		AWNPCStatics.ignoredMobs = ignored;
		TargetOverrides.configLoaded();
		return () -> {
			AWNPCStatics.extraHostileMobs = oldExtra;
			AWNPCStatics.ignoredMobs = oldIgnored;
			TargetOverrides.configLoaded();
		};
	}

	private static ServerPlayer fakeOwner(GameTestHelper helper, String name) {
		return net.neoforged.neoforge.common.util.FakePlayerFactory.get(helper.getLevel(),
				new com.mojang.authlib.GameProfile(UUID.nameUUIDFromBytes(name.getBytes(StandardCharsets.UTF_8)), name));
	}

	private static NpcPlayerOwned owned(GameTestHelper helper, String type, String subType, ServerPlayer owner, BlockPos at) {
		NpcBase created = AWNPCEntities.createNpc(helper.getLevel(), type, subType, "");
		check(created instanceof NpcPlayerOwned, "could not create an owned " + type);
		NpcPlayerOwned npc = (NpcPlayerOwned) created;
		npc.setOwner(owner);
		npc.setFoodRemaining(6000);
		if ("combat".equals(type)) {
			npc.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
		}
		Vec3 v = Vec3.atBottomCenterOf(helper.absolutePos(at));
		npc.moveTo(v.x, v.y, v.z, 0, 0);
		helper.getLevel().addFreshEntity(npc);
		return npc;
	}

	private static NpcPlayerOwned soldier(GameTestHelper helper, String ownerName) {
		return owned(helper, "combat", "soldier", fakeOwner(helper, ownerName), new BlockPos(3, 2, 7));
	}

	private static NpcFaction factionSoldier(GameTestHelper helper, String faction) {
		Entity e = BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.fromNamespaceAndPath(AncientWarfare.MOD_ID, "faction.soldier")).create(helper.getLevel());
		check(e instanceof NpcFaction, "no faction soldier: " + e);
		NpcFaction npc = (NpcFaction) e;
		npc.setFactionNameAndDefaults(faction);
		Vec3 v = Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(3, 2, 7)));
		npc.moveTo(v.x, v.y, v.z, 0, 0);
		helper.getLevel().addFreshEntity(npc);
		return npc;
	}

	/* a mob that stands still, attacks nobody and doesn't burn; 6 blocks from the NPC unless placed elsewhere */
	private static Mob mob(GameTestHelper helper, EntityType<? extends Mob> type, BlockPos at) {
		Mob mob = type.create(helper.getLevel());
		check(mob != null, "no " + type);
		Vec3 v = Vec3.atBottomCenterOf(helper.absolutePos(at));
		mob.moveTo(v.x, v.y, v.z, 90, 0);
		mob.setNoAi(true);
		mob.setPersistenceRequired();
		mob.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, -1, 0, false, false));
		helper.getLevel().addFreshEntity(mob);
		return mob;
	}

	private static Mob mob(GameTestHelper helper, EntityType<? extends Mob> type) {
		return mob(helper, type, new BlockPos(9, 2, 7));
	}

	/*
	 * Runs one check with the lists set and puts the old lists back in the same call, then removes the entities.
	 * GameTest batches overlap in time, so the lists are never left set across a tick another test could see.
	 */
	private static void withLists(GameTestHelper helper, List<String> extra, List<String> ignored, Runnable test, Entity... cleanup) {
		Runnable restore = lists(extra, ignored);
		try {
			test.run();
		}
		finally {
			restore.run();
			for (Entity e : cleanup) {
				e.discard();
			}
		}
		helper.succeed();
	}

	/* the first target goal of the NPC of the given class */
	private static Goal targetGoal(Mob npc, Class<? extends Goal> goalClass) {
		for (WrappedGoal g : npc.targetSelector.getAvailableGoals()) {
			if (goalClass.isInstance(g.getGoal())) {
				return g.getGoal();
			}
		}
		throw new GameTestAssertException(npc + " has no " + goalClass.getSimpleName());
	}

	/* what the goal picks now: its canUse and, if it may run, its start (which sets the target); then it is stopped again */
	@Nullable
	private static LivingEntity picks(Mob npc, Class<? extends Goal> goalClass) {
		Goal goal = targetGoal(npc, goalClass);
		npc.setTarget(null);
		if (!goal.canUse()) {
			return null;
		}
		goal.start();
		LivingEntity target = npc.getTarget();
		goal.stop();
		return target;
	}

	private static void picksOnSight(Mob npc, Mob mob, String what) {
		LivingEntity target = picks(npc, NpcAIAttackNearest.class);
		check(target == mob, what + " picks " + target + " on sight, not " + mob.getType().getDescriptionId() + " 6 blocks away");
	}

	private static void leavesOnSight(Mob npc, Mob mob, String what) {
		LivingEntity target = picks(npc, NpcAIAttackNearest.class);
		check(target != mob, what + " picks " + mob.getType().getDescriptionId() + " on sight");
	}

	/* T1: a mob on extra_hostile_mobs is attacked on sight */
	@GameTest(template = TEMPLATE, timeoutTicks = 100, batch = "npcTargetsT1")
	public static void extraHostileMobIsTargeted(GameTestHelper helper) {
		floor(helper);
		NpcPlayerOwned npc = soldier(helper, "aw_targets_t1");
		Mob sheep = mob(helper, EntityType.SHEEP);
		withLists(helper, List.of("minecraft:sheep"), List.of(), () -> {
			check(npc.isHostileTowards(sheep), "an owned soldier is not hostile towards a sheep on extra_hostile_mobs");
			picksOnSight(npc, sheep, "the owned soldier");
		}, npc, sheep);
	}

	/* T2: ignored_mobs beats the shipped hostile list */
	@GameTest(template = TEMPLATE, timeoutTicks = 100, batch = "npcTargetsT2")
	public static void ignoredMobBeatsTheShippedList(GameTestHelper helper) {
		floor(helper);
		NpcPlayerOwned npc = soldier(helper, "aw_targets_t2");
		Mob zombie = mob(helper, EntityType.ZOMBIE);
		picksOnSight(npc, zombie, "control, empty lists: the owned soldier");
		withLists(helper, List.of(), List.of("minecraft:zombie"), () -> {
			check(!npc.isHostileTowards(zombie), "an owned soldier is hostile towards a zombie on ignored_mobs");
			leavesOnSight(npc, zombie, "the owned soldier");
		}, npc, zombie);
	}

	/* T3: ignored_mobs beats extra_hostile_mobs */
	@GameTest(template = TEMPLATE, timeoutTicks = 100, batch = "npcTargetsT3")
	public static void ignoredMobBeatsExtraHostile(GameTestHelper helper) {
		floor(helper);
		NpcPlayerOwned npc = soldier(helper, "aw_targets_t3");
		Mob sheep = mob(helper, EntityType.SHEEP);
		withLists(helper, List.of("minecraft:sheep"), List.of("minecraft:sheep"), () -> {
			check(!npc.isHostileTowards(sheep), "an owned soldier is hostile towards a sheep on both lists");
			leavesOnSight(npc, sheep, "the owned soldier");
		}, npc, sheep);
	}

	/* T4 (guard): an owned soldier hurt by an ignored mob fights it */
	@GameTest(template = TEMPLATE, timeoutTicks = 100, batch = "npcTargetsT4")
	public static void ignoredMobThatHurtsIsFought(GameTestHelper helper) {
		floor(helper);
		NpcPlayerOwned npc = soldier(helper, "aw_targets_t4");
		Mob zombie = mob(helper, EntityType.ZOMBIE);
		withLists(helper, List.of(), List.of("minecraft:zombie"), () -> {
			leavesOnSight(npc, zombie, "the owned soldier");
			npc.tickCount = 10; //the goal compares the hurt time with its last one (0)
			npc.hurt(npc.damageSources().mobAttack(zombie), 1F);
			check(npc.getLastHurtByMob() == zombie, "the hit did not register: last hurt by " + npc.getLastHurtByMob());
			LivingEntity target = picks(npc, NpcAIHurt.class);
			check(target == zombie, "the owned soldier hurt by an ignored zombie answers " + target + ", not the zombie");
		}, npc, zombie);
	}

	/* T5 (guard): an owned soldier fights an ignored mob that hurt its owner */
	@GameTest(template = TEMPLATE, timeoutTicks = 100, batch = "npcTargetsT5")
	public static void ignoredMobThatHurtTheOwnerIsFought(GameTestHelper helper) {
		if (net.shadowmage.ancientwarfare.gametest.GameTestSupport.skipMockServerPlayerTestWithEpicFight(helper, "ignoredMobThatHurtTheOwnerIsFought")) {
			return;
		}
		floor(helper);
		ServerPlayer owner = helper.makeMockServerPlayerInLevel();
		Vec3 at = Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(3, 2, 3)));
		owner.moveTo(at.x, at.y, at.z, 0, 0);
		NpcPlayerOwned npc = owned(helper, "combat", "soldier", owner, new BlockPos(3, 2, 7));
		Mob zombie = mob(helper, EntityType.ZOMBIE);
		try {
			withLists(helper, List.of(), List.of("minecraft:zombie"), () -> {
				owner.tickCount = 5; //the goal compares the hurt time with its last one (0)
				owner.setLastHurtByMob(zombie);
				LivingEntity target = picks(npc, NpcAIOwnerHurtByTarget.class);
				check(target == zombie, "the owned soldier whose owner an ignored zombie hurt answers " + target + ", not the zombie");
			}, npc, zombie);
		}
		finally {
			helper.getLevel().getServer().getPlayerList().remove(owner); //a mock player left in the level disturbs other tests
		}
	}

	/* T6: an owned worker does not count an ignored mob as a hostile to flee from (its scan runs every 5th evaluation) */
	@GameTest(template = TEMPLATE, timeoutTicks = 100, batch = "npcTargetsT6")
	public static void workerDoesNotFleeAnIgnoredMob(GameTestHelper helper) {
		floor(helper);
		NpcPlayerOwned worker = owned(helper, "worker", "miner", fakeOwner(helper, "aw_targets_t6"), new BlockPos(3, 2, 7));
		Mob zombie = mob(helper, EntityType.ZOMBIE, new BlockPos(7, 2, 7));
		Goal flee = null;
		for (WrappedGoal g : worker.goalSelector.getAvailableGoals()) {
			if (g.getGoal() instanceof NpcAIFleeHostiles) {
				flee = g.getGoal();
			}
		}
		check(flee != null, "the worker has no flee goal");
		Goal fleeGoal = flee;
		withLists(helper, List.of(), List.of("minecraft:zombie"), () -> {
			for (int i = 0; i < 30; i++) {
				worker.tickCount += 3; //a new evaluation window each time
				fleeGoal.canUse();
				check(!worker.nearbyHostiles.contains(zombie), "the worker counts the ignored zombie as a hostile to flee from (evaluation " + i + ")");
				check(worker.getTarget() != zombie, "the worker flees from the ignored zombie");
			}
		}, worker, zombie);
	}

	/* T7: an NPC's splash potion leaves an ignored mob alone; a listed mob (husk) is the control */
	@GameTest(template = TEMPLATE, timeoutTicks = 100, batch = "npcTargetsT7")
	public static void npcPotionSparesAnIgnoredMob(GameTestHelper helper) {
		floor(helper);
		NpcPlayerOwned thrower = soldier(helper, "aw_targets_t7");
		Mob zombie = mob(helper, EntityType.ZOMBIE, new BlockPos(3, 2, 13));
		Mob husk = mob(helper, EntityType.HUSK, new BlockPos(12, 2, 13));
		withLists(helper, List.of(), List.of("minecraft:zombie"), () -> {
			for (Mob m : List.of(zombie, husk)) {
				NoFriendlyFirePotion potion = new NoFriendlyFirePotion(helper.getLevel(), thrower, PotionContents.createItemStack(Items.SPLASH_POTION, Potions.WEAKNESS));
				potion.setPos(m.getX(), m.getY() + 2.5, m.getZ());
				potion.setDeltaMovement(0, -0.6, 0);
				helper.getLevel().addFreshEntity(potion);
				for (int i = 0; i < 20 && !potion.isRemoved(); i++) {
					potion.tick();
				}
				check(potion.isRemoved(), "the potion over " + m.getType().getDescriptionId() + " did not land");
			}
			check(husk.hasEffect(MobEffects.WEAKNESS), "control: the potion did not affect the listed husk");
			check(!zombie.hasEffect(MobEffects.WEAKNESS), "the NPC's potion affected the ignored zombie");
		}, thrower, zombie, husk);
	}

	/* T8a: a faction on the hostile list leaves an ignored mob alone */
	@GameTest(template = TEMPLATE, timeoutTicks = 100, batch = "npcTargetsT8a")
	public static void hostileListFactionIgnoresAnIgnoredMob(GameTestHelper helper) {
		floor(helper);
		NpcFaction npc = factionSoldier(helper, "empire");
		Mob zombie = mob(helper, EntityType.ZOMBIE);
		withLists(helper, List.of(), List.of("minecraft:zombie"), () -> {
			check(!npc.isHostileTowards(zombie), "an empire soldier is hostile towards an ignored zombie");
			leavesOnSight(npc, zombie, "the empire soldier");
		}, npc, zombie);
	}

	/* T8b: a faction on the hostile list attacks an extra hostile mob */
	@GameTest(template = TEMPLATE, timeoutTicks = 100, batch = "npcTargetsT8b")
	public static void hostileListFactionTargetsAnExtraHostileMob(GameTestHelper helper) {
		floor(helper);
		NpcFaction npc = factionSoldier(helper, "empire");
		Mob sheep = mob(helper, EntityType.SHEEP);
		withLists(helper, List.of("minecraft:sheep"), List.of(), () -> {
			check(npc.isHostileTowards(sheep), "an empire soldier is not hostile towards a sheep on extra_hostile_mobs");
			picksOnSight(npc, sheep, "the empire soldier");
		}, npc, sheep);
	}

	/* T8c: a faction on the friendly list does not take up the extra hostile list */
	@GameTest(template = TEMPLATE, timeoutTicks = 100, batch = "npcTargetsT8c")
	public static void friendlyListFactionLeavesAnExtraHostileMob(GameTestHelper helper) {
		floor(helper);
		NpcFaction npc = factionSoldier(helper, "undead");
		Mob sheep = mob(helper, EntityType.SHEEP);
		withLists(helper, List.of("minecraft:sheep"), List.of(), () -> {
			check(!npc.isHostileTowards(sheep), "an undead soldier is hostile towards a sheep on extra_hostile_mobs");
			leavesOnSight(npc, sheep, "the undead soldier");
		}, npc, sheep);
	}

	/* T9: an entity type tag on ignored_mobs */
	@GameTest(template = TEMPLATE, timeoutTicks = 100, batch = "npcTargetsT9")
	public static void ignoredTagCoversItsMobs(GameTestHelper helper) {
		floor(helper);
		NpcPlayerOwned npc = soldier(helper, "aw_targets_t9");
		Mob vindicator = mob(helper, EntityType.VINDICATOR);
		picksOnSight(npc, vindicator, "control, empty lists: the owned soldier");
		withLists(helper, List.of(), List.of("#minecraft:raiders"), () -> {
			check(!npc.isHostileTowards(vindicator), "an owned soldier is hostile towards a vindicator with #minecraft:raiders ignored");
			leavesOnSight(npc, vindicator, "the owned soldier");
		}, npc, vindicator);
	}

	/* T10: bad entries are skipped (a warning for a malformed one and an unknown mob of a loaded mod, none for a missing mod) */
	@GameTest(template = TEMPLATE, timeoutTicks = 100, batch = "npcTargetsT10")
	public static void badEntriesAreSkipped(GameTestHelper helper) {
		floor(helper);
		NpcPlayerOwned npc = soldier(helper, "aw_targets_t10");
		Mob sheep = mob(helper, EntityType.SHEEP);
		Runnable restore = null;
		try {
			restore = lists(List.of("not an id!", "nosuchmod:thing", "minecraft:no_such_mob", "minecraft:sheep"), List.of());
			boolean hostile = npc.isHostileTowards(sheep);
			List<String> warnings = TargetOverrides.lastWarnings();
			List<String> wrong = new ArrayList<>();
			if (!hostile) {
				wrong.add("the valid entry minecraft:sheep is not used");
			}
			if (warnings.size() != 2) {
				wrong.add("expected 2 warnings, got " + warnings);
			}
			if (warnings.stream().noneMatch(w -> w.contains("\"not an id!\""))) {
				wrong.add("no warning for \"not an id!\"");
			}
			if (warnings.stream().noneMatch(w -> w.contains("minecraft:no_such_mob"))) {
				wrong.add("no warning for minecraft:no_such_mob");
			}
			if (warnings.stream().anyMatch(w -> w.contains("nosuchmod"))) {
				wrong.add("a warning for the missing mod nosuchmod");
			}
			check(wrong.isEmpty(), String.join("; ", wrong));
		}
		finally {
			if (restore != null) {
				restore.run();
			}
			npc.discard();
			sheep.discard();
		}
		helper.succeed();
	}

	/* T11: a reload takes effect at once, also after the lists were already read */
	@GameTest(template = TEMPLATE, timeoutTicks = 100, batch = "npcTargetsT11")
	public static void reloadAppliesWithoutRestart(GameTestHelper helper) {
		floor(helper);
		NpcPlayerOwned npc = soldier(helper, "aw_targets_t11");
		Mob zombie = mob(helper, EntityType.ZOMBIE);
		Runnable restore = null;
		try {
			restore = lists(List.of(), List.of());
			check(npc.isHostileTowards(zombie), "with empty lists an owned soldier is not hostile towards a zombie");
			lists(List.of(), List.of("minecraft:zombie")); //what a saved file does: new values, then the reload call
			check(!npc.isHostileTowards(zombie), "after the reload the owned soldier is still hostile towards the now ignored zombie");
			lists(List.of(), List.of());
			check(npc.isHostileTowards(zombie), "after a second reload with empty lists the zombie is not hostile again");
		}
		finally {
			if (restore != null) {
				restore.run();
			}
			npc.discard();
			zombie.discard();
		}
		helper.succeed();
	}

	/* T12: the later hostile vanilla mobs are on the shipped "hostile" list under ids the game knows */
	@GameTest(template = TEMPLATE, timeoutTicks = 100, batch = "npcTargetsT12")
	public static void shippedHostileListHasTheLaterMobs(GameTestHelper helper) {
		List<String> wrong = new ArrayList<>();
		for (String id : List.of("ravager", "drowned", "bogged", "zoglin", "piglin_brute", "hoglin", "breeze", "phantom")) {
			ResourceLocation key = ResourceLocation.withDefaultNamespace(id);
			if (!TargetRegistry.list("hostile").contains(key.toString())) {
				wrong.add(key + " not on the list");
			}
			if (!BuiltInRegistries.ENTITY_TYPE.containsKey(key)) {
				wrong.add(key + " is no entity type");
			}
		}
		check(wrong.isEmpty(), String.join("; ", wrong));
		helper.succeed();
	}

	/* what the mob's own hunt-the-NPCs goal (added to every mob that attacks players) picks now; it is stopped again */
	@Nullable
	private static LivingEntity mobPicksNpc(Mob mob) {
		for (WrappedGoal g : mob.targetSelector.getAvailableGoals()) {
			if (g.getGoal() instanceof net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal<?> goal) {
				mob.setTarget(null);
				if (goal.canUse()) {
					goal.start();
					LivingEntity target = mob.getTarget();
					goal.stop();
					if (target instanceof NpcBase) {
						return target;
					}
				}
			}
		}
		return null;
	}

	/* T14: a target already held when it becomes ignored is let go once on the reload; taken again afterwards (a hit back), it is kept */
	@GameTest(template = TEMPLATE, timeoutTicks = 100, batch = "npcTargetsT14")
	public static void heldTargetIsLetGoWhenIgnored(GameTestHelper helper) {
		floor(helper);
		NpcPlayerOwned npc = soldier(helper, "aw_targets_t14");
		Mob zombie = mob(helper, EntityType.ZOMBIE);
		Runnable restore = null;
		try {
			restore = lists(List.of(), List.of());
			npc.aiStep(); //the NPC has seen this load
			npc.setTarget(zombie);
			npc.aiStep();
			check(npc.getTarget() == zombie, "control: the owned soldier does not keep a zombie it holds, target " + npc.getTarget());
			lists(List.of(), List.of("minecraft:zombie")); //what a saved file does
			npc.aiStep();
			check(npc.getTarget() == null, "after the zombie became ignored the owned soldier still holds it as its target");
			npc.setTarget(zombie); //as the hurt goal does when the zombie hits it
			npc.aiStep();
			check(npc.getTarget() == zombie, "the owned soldier let go of the ignored zombie again without a new reload, target " + npc.getTarget());
		}
		finally {
			if (restore != null) {
				restore.run();
			}
			npc.discard();
			zombie.discard();
		}
		helper.succeed();
	}

	/* T15: a mob on ignored_mobs no longer hunts NPCs on sight (its own goal asks the same lists) */
	@GameTest(template = TEMPLATE, timeoutTicks = 100, batch = "npcTargetsT15")
	public static void ignoredMobNoLongerHuntsNpcs(GameTestHelper helper) {
		floor(helper);
		NpcPlayerOwned npc = soldier(helper, "aw_targets_t15");
		Mob zombie = mob(helper, EntityType.ZOMBIE);
		LivingEntity control = mobPicksNpc(zombie);
		check(control == npc, "control, empty lists: the zombie picks " + control + ", not the owned soldier");
		withLists(helper, List.of(), List.of("minecraft:zombie"), () -> {
			LivingEntity picked = mobPicksNpc(zombie);
			check(picked == null, "an ignored zombie still picks " + picked + " on sight");
		}, npc, zombie);
	}

	/* T16: a mob that attacks players and is on extra_hostile_mobs hunts NPCs on sight */
	@GameTest(template = TEMPLATE, timeoutTicks = 100, batch = "npcTargetsT16")
	public static void extraHostileMobHuntsNpcs(GameTestHelper helper) {
		floor(helper);
		NpcPlayerOwned npc = soldier(helper, "aw_targets_t16");
		Mob enderman = mob(helper, EntityType.ENDERMAN);
		LivingEntity control = mobPicksNpc(enderman);
		check(control == null, "control, empty lists: the enderman picks " + control);
		withLists(helper, List.of("minecraft:enderman"), List.of(), () -> {
			LivingEntity picked = mobPicksNpc(enderman);
			check(picked == npc, "an enderman on extra_hostile_mobs picks " + picked + ", not the owned soldier");
		}, npc, enderman);
	}

	/* T17: an entity type tag on extra_hostile_mobs */
	@GameTest(template = TEMPLATE, timeoutTicks = 100, batch = "npcTargetsT17")
	public static void extraHostileTagCoversItsMobs(GameTestHelper helper) {
		floor(helper);
		NpcPlayerOwned npc = soldier(helper, "aw_targets_t17");
		Mob cod = mob(helper, EntityType.COD);
		check(!npc.isHostileTowards(cod), "control, empty lists: an owned soldier is hostile towards a cod");
		withLists(helper, List.of("#minecraft:axolotl_hunt_targets"), List.of(), () -> {
			check(npc.isHostileTowards(cod), "an owned soldier is not hostile towards a cod with #minecraft:axolotl_hunt_targets extra hostile");
			picksOnSight(npc, cod, "the owned soldier");
		}, npc, cod);
	}

	/* T18: an NPC made after the lists were loaded doesn't treat that load as new: a target it takes later (a hit back) is kept */
	@GameTest(template = TEMPLATE, timeoutTicks = 100, batch = "npcTargetsT18")
	public static void npcMadeAfterALoadKeepsItsTarget(GameTestHelper helper) {
		floor(helper);
		Mob zombie = mob(helper, EntityType.ZOMBIE);
		Runnable restore = null;
		NpcPlayerOwned npc = null;
		try {
			restore = lists(List.of(), List.of("minecraft:zombie"));
			npc = soldier(helper, "aw_targets_t18");
			npc.setTarget(zombie); //as the hurt goal does when the zombie hits it
			npc.aiStep();
			check(npc.getTarget() == zombie, "an owned soldier made after the lists were loaded let go of the ignored zombie that hit it, target " + npc.getTarget());
		}
		finally {
			if (restore != null) {
				restore.run();
			}
			if (npc != null) {
				npc.discard();
			}
			zombie.discard();
		}
		helper.succeed();
	}

	/* T19: a target the owner ordered the NPC to attack is kept when it becomes ignored */
	@GameTest(template = TEMPLATE, timeoutTicks = 100, batch = "npcTargetsT19")
	public static void orderedTargetIsKeptWhenIgnored(GameTestHelper helper) {
		floor(helper);
		NpcPlayerOwned npc = soldier(helper, "aw_targets_t19");
		Mob zombie = mob(helper, EntityType.ZOMBIE);
		Runnable restore = null;
		try {
			restore = lists(List.of(), List.of());
			npc.aiStep();
			npc.handlePlayerCommand(new net.shadowmage.ancientwarfare.npc.npc_command.NpcCommand.Command(
					net.shadowmage.ancientwarfare.npc.npc_command.NpcCommand.CommandType.ATTACK, zombie.getId()));
			check(npc.getTarget() == zombie && npc.isOrderedTarget(zombie), "the attack order did not set the zombie, target " + npc.getTarget());
			lists(List.of(), List.of("minecraft:zombie"));
			npc.aiStep();
			check(npc.getTarget() == zombie, "the owned soldier let go of the zombie it was ordered to attack when it became ignored, target " + npc.getTarget());
		}
		finally {
			if (restore != null) {
				restore.run();
			}
			npc.discard();
			zombie.discard();
		}
		helper.succeed();
	}
}
