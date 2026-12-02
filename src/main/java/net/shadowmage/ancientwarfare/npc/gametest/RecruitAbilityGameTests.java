package net.shadowmage.ancientwarfare.npc.gametest;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.WrappedGoal;
import net.minecraft.world.entity.animal.horse.Horse;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.core.owner.Owner;
import net.shadowmage.ancientwarfare.npc.AncientWarfareNPC;
import net.shadowmage.ancientwarfare.npc.ai.owned.NpcAIRecruitAbility;
import net.shadowmage.ancientwarfare.npc.config.AWNPCStatics;
import net.shadowmage.ancientwarfare.npc.entity.NpcBase;
import net.shadowmage.ancientwarfare.npc.entity.NpcCombat;
import net.shadowmage.ancientwarfare.npc.entity.NpcRecruits;
import net.shadowmage.ancientwarfare.npc.gamedata.CapitalRecruit;
import net.shadowmage.ancientwarfare.npc.item.ItemNpcSpawner;
import net.shadowmage.ancientwarfare.npc.npc_command.NpcCommand.Command;
import net.shadowmage.ancientwarfare.npc.npc_command.NpcCommand.CommandType;
import net.shadowmage.ancientwarfare.npc.recruit.ChallengeAbility;
import net.shadowmage.ancientwarfare.npc.recruit.ChargeAbility;
import net.shadowmage.ancientwarfare.npc.recruit.RecruitAbilities;
import net.shadowmage.ancientwarfare.npc.recruit.RecruitAbility;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/*
 * Recruit abilities, the frame and the Knight's and Warband's abilities: the goal on every combat NPC, the cooldown,
 * the switches and their ranges, Challenge (who is pulled and who is not), Charge (when it fires, its path budget, its
 * speed and first-hit bonus), orders, the spawner tooltip and the strings.
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class RecruitAbilityGameTests {
	private static final String TEMPLATE = "npc_empty";
	private static final double EPS = 1e-6;

	private static void check(boolean condition, String message) {
		if (!condition) {
			throw new GameTestAssertException(message);
		}
	}

	private static Owner owner(String name) {
		return Owner.of(UUID.nameUUIDFromBytes(("recruit_ability_" + name).getBytes(StandardCharsets.UTF_8)), "ra_" + name);
	}

	private static <T extends Entity> T place(GameTestHelper helper, T e, double x, double y, double z, List<Entity> spawned) {
		Vec3 at = helper.absoluteVec(new Vec3(x, y, z));
		e.moveTo(at.x, at.y, at.z, 0F, 0F);
		helper.getLevel().addFreshEntity(e);
		spawned.add(e);
		return e;
	}

	/* a combat NPC of this class and kind ("" none), owned by owner, standing still unless ai */
	private static NpcCombat npc(GameTestHelper helper, String subType, String kind, Owner owner, double x, double z, boolean ai, List<Entity> spawned) {
		NpcBase made = net.shadowmage.ancientwarfare.gametest.GameTestSupport.createNpcWithStarterGear(helper.getLevel(), "combat", subType, "");
		if (!(made instanceof NpcCombat npc)) {
			throw new GameTestAssertException("could not create combat " + subType);
		}
		npc.setOwner(owner);
		npc.setRecruitKind(kind);
		npc.setNoAi(!ai);
		return place(helper, npc, x, 2, z, spawned);
	}

	/* a husk (no sun burn) that stands still and floats where put, targeting target */
	private static Mob husk(GameTestHelper helper, double x, double y, double z, LivingEntity target, List<Entity> spawned) {
		Mob m = EntityType.HUSK.create(helper.getLevel());
		m.setNoAi(true);
		m.setNoGravity(true);
		place(helper, m, x, y, z, spawned);
		m.setTarget(target);
		return m;
	}

	private static void clear(List<Entity> spawned) {
		for (Entity e : spawned) {
			e.discard();
		}
	}

	private static String key(Component c) {
		return c.getContents() instanceof TranslatableContents t ? t.getKey() : c.getString();
	}

	private static NpcCombat reload(GameTestHelper helper, NpcCombat npc, List<Entity> spawned) {
		CompoundTag tag = npc.saveWithoutId(new CompoundTag());
		tag.putString("id", net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(npc.getType()).toString());
		Entity copy = EntityType.create(tag, helper.getLevel()).orElse(null);
		check(copy instanceof NpcCombat, "the NPC could not be loaded back");
		spawned.add(copy);
		return (NpcCombat) copy;
	}

	/* A1: the goal on every combat NPC at 4 with no flags; no kind never fires; each kind's ability */
	@GameTest(template = TEMPLATE)
	public static void abilityGoalOnEveryCombatNpc(GameTestHelper helper) {
		List<Entity> spawned = new ArrayList<>();
		Owner o = owner("a1");
		for (String sub : List.of("soldier", "archer", "medic")) {
			NpcCombat npc = npc(helper, sub, "", o, 1 + spawned.size(), 1, false, spawned);
			List<WrappedGoal> goals = npc.goalSelector.getAvailableGoals().stream().filter(g -> g.getGoal() instanceof NpcAIRecruitAbility).toList();
			check(goals.size() == 1, sub + ": ability goals " + goals.size());
			check(goals.get(0).getPriority() == 4, sub + ": priority " + goals.get(0).getPriority());
			check(goals.get(0).getFlags().isEmpty(), sub + ": flags " + goals.get(0).getFlags());
		}
		check(RecruitAbilities.forKind(NpcRecruits.KNIGHT).orElse(null) == ChallengeAbility.INSTANCE, "knight -> " + RecruitAbilities.forKind(NpcRecruits.KNIGHT));
		check(RecruitAbilities.forKind(NpcRecruits.WARBAND).orElse(null) == ChargeAbility.INSTANCE, "warband -> " + RecruitAbilities.forKind(NpcRecruits.WARBAND));
		check(RecruitAbilities.forKind("").isEmpty(), "no kind has an ability");
		check(RecruitAbilities.abilityWord(NpcRecruits.KNIGHT).equals("challenge") && RecruitAbilities.abilityWord(NpcRecruits.WARBAND).equals("charge")
				&& RecruitAbilities.abilityWord(NpcRecruits.WIZARD).equals("hex") && RecruitAbilities.abilityWord(NpcRecruits.SAPPER).equals("satchel"), "ability words");
		//an override counts only while its mod is loaded
		RecruitAbilities.registerOverride(NpcRecruits.KNIGHT, "no_such_mod_recruit_test", ChargeAbility.INSTANCE);
		check(RecruitAbilities.forKind(NpcRecruits.KNIGHT).orElse(null) == ChallengeAbility.INSTANCE, "an override of a missing mod is not used");
		//no kind, same fight: never; the Knight: yes
		NpcCombat plain = npc(helper, "soldier", "", o, 8, 8, false, spawned);
		NpcCombat ally = npc(helper, "soldier", "", o, 9, 9, false, spawned);
		Mob a = husk(helper, 5.5, 2, 8.5, ally, spawned);
		husk(helper, 11.5, 2, 8.5, ally, spawned);
		plain.setTarget(a);
		check(plain.recruitAbilityGoal().ready() == null, "an NPC without a kind would fire");
		plain.setRecruitKind(NpcRecruits.KNIGHT);
		check(plain.isHostileTowards(a), "the Knight is not hostile to a husk");
		check(plain.recruitAbilityGoal().ready() == ChallengeAbility.INSTANCE, "the Knight would not fire");
		clear(spawned);
		helper.succeed();
	}

	/* A2: the cooldown counts down, is not saved, and is set when use fails */
	@GameTest(template = TEMPLATE)
	public static void abilityCooldownCountsNotSavedSetOnFailure(GameTestHelper helper) {
		List<Entity> spawned = new ArrayList<>();
		NpcCombat knight = npc(helper, "soldier", NpcRecruits.KNIGHT, owner("a2"), 4, 4, false, spawned);
		knight.recruitAbilityState().cooldown = 100;
		NpcCombat copy = reload(helper, knight, spawned);
		check(copy.recruitAbilityState().cooldown == 0, "a loaded NPC is not ready: " + copy.recruitAbilityState().cooldown);
		RecruitAbility failing = new RecruitAbility() {
			public String id() { return "challenge"; }
			public boolean enabled() { return true; }
			public int cooldownTicks() { return 77; }
			public boolean canUse(NpcCombat npc, LivingEntity target) { return true; }
			public void use(NpcCombat npc, LivingEntity target) { throw new IllegalStateException("could not add the entity"); }
		};
		NpcCombat other = npc(helper, "soldier", NpcRecruits.KNIGHT, owner("a2"), 6, 6, false, spawned);
		Mob target = husk(helper, 8.5, 2, 6.5, other, spawned);
		try {
			NpcAIRecruitAbility.fire(other, failing, target);
			check(false, "the failing use did not throw");
		}
		catch (IllegalStateException expected) {
			//the use failed halfway
		}
		check(other.recruitAbilityState().cooldown == 77, "cooldown after a failed use " + other.recruitAbilityState().cooldown);
		helper.runAfterDelay(10, () -> {
			int left = knight.recruitAbilityState().cooldown;
			check(left >= 85 && left <= 95, "cooldown 100 after 10 ticks: " + left);
			clear(spawned);
			helper.succeed();
		});
	}

	/* A3: the global switch and each ability's key: nothing fires and the screen says off */
	@GameTest(template = TEMPLATE, batch = "recruit_ability_switches")
	public static void abilitySwitchesOff(GameTestHelper helper) {
		List<Entity> spawned = new ArrayList<>();
		Owner o = owner("a3");
		NpcCombat knight = npc(helper, "soldier", NpcRecruits.KNIGHT, o, 8, 8, false, spawned);
		NpcCombat ally = npc(helper, "soldier", "", o, 9, 9, false, spawned);
		Mob a = husk(helper, 5.5, 2, 8.5, ally, spawned);
		husk(helper, 11.5, 2, 8.5, ally, spawned);
		knight.setTarget(a);
		NpcCombat warband = npc(helper, "soldier", NpcRecruits.WARBAND, o, 1, 1, false, spawned);
		Mob far = husk(helper, 9.5, 2, 1.5, ally, spawned);
		warband.setTarget(far);
		boolean global = AWNPCStatics.recruitAbilitiesEnabled, challenge = AWNPCStatics.knightChallengeEnabled, charge = AWNPCStatics.warbandChargeEnabled;
		try {
			check(knight.recruitAbilityGoal().ready() != null, "the Knight does not fire with everything on");
			check(key(RecruitAbilities.screenLine(knight, 0, false)).equals("guistrings.npc.inv.s.ability_ready"), "ready line");
			Component wait = RecruitAbilities.screenLine(knight, 21, false);
			check(key(wait).equals("guistrings.npc.inv.s.ability_wait") && Integer.valueOf(2).equals(((TranslatableContents) wait.getContents()).getArgs()[1]),
					"wait line, 21 ticks = 2 s: " + wait);
			AWNPCStatics.recruitAbilitiesEnabled = false;
			check(knight.recruitAbilityGoal().ready() == null, "the Knight fires with the global switch off");
			warband.setOnGround(true);
			check(warband.recruitAbilityGoal().ready() == null, "the Warband fires with the global switch off");
			check(!RecruitAbilities.switchedOn(ChallengeAbility.INSTANCE) && !RecruitAbilities.switchedOn(ChargeAbility.INSTANCE), "switchedOn with the global off");
			AWNPCStatics.recruitAbilitiesEnabled = true;
			AWNPCStatics.knightChallengeEnabled = false;
			check(knight.recruitAbilityGoal().ready() == null, "the Knight fires with its key off");
			check(!RecruitAbilities.switchedOn(ChallengeAbility.INSTANCE), "Challenge switched on with its key off");
			AWNPCStatics.knightChallengeEnabled = true;
			AWNPCStatics.warbandChargeEnabled = false;
			warband.setOnGround(true);
			check(warband.recruitAbilityGoal().ready() == null, "the Warband fires with its key off");
			check(!RecruitAbilities.switchedOn(ChargeAbility.INSTANCE) && RecruitAbilities.switchedOn(ChallengeAbility.INSTANCE), "only Charge is off");
			Component off = RecruitAbilities.screenLine(warband, 0, true);
			check(key(off).equals("guistrings.npc.inv.s.ability_off"), "off line " + off);
			check(RecruitAbilities.screenLine(ally, 0, false) == null, "an NPC without a kind gets an ability line");
		}
		finally {
			AWNPCStatics.recruitAbilitiesEnabled = global;
			AWNPCStatics.knightChallengeEnabled = challenge;
			AWNPCStatics.warbandChargeEnabled = charge;
		}
		clear(spawned);
		helper.succeed();
	}

	/* A4: the ranges of the cooldowns and the power (NeoForge sets a value outside to the nearer end) */
	@GameTest(template = TEMPLATE)
	public static void abilityConfigRanges(GameTestHelper helper) {
		AWNPCStatics s = AncientWarfareNPC.statics;
		List<net.neoforged.neoforge.common.ModConfigSpec.ConfigValue<?>> cooldowns = List.of(s.knightChallengeCooldownValue, s.warbandChargeCooldownValue,
				s.wizardHexCooldownValue, s.sapperChargeCooldownValue);
		for (net.neoforged.neoforge.common.ModConfigSpec.ConfigValue<?> v : cooldowns) {
			check(!v.getSpec().test(4) && !v.getSpec().test(601) && v.getSpec().test(5) && v.getSpec().test(600), v.getPath() + " range");
			check(Integer.valueOf(5).equals(v.getSpec().correct(4)) && Integer.valueOf(600).equals(v.getSpec().correct(601)),
					v.getPath() + " corrected: 4 -> " + v.getSpec().correct(4) + ", 601 -> " + v.getSpec().correct(601));
		}
		check(s.knightChallengeCooldownValue.getDefault() == 30 && s.warbandChargeCooldownValue.getDefault() == 15
				&& s.wizardHexCooldownValue.getDefault() == 12 && s.sapperChargeCooldownValue.getDefault() == 20, "cooldown defaults");
		var power = s.sapperChargePowerValue.getSpec();
		check(!power.test(0.4D) && !power.test(4.1D) && power.test(0.5D) && power.test(4.0D), "power range");
		check(Double.valueOf(0.5D).equals(power.correct(0.4D)) && Double.valueOf(4.0D).equals(power.correct(4.1D)),
				"power corrected: 0.4 -> " + power.correct(0.4D) + ", 4.1 -> " + power.correct(4.1D));
		check(s.sapperChargePowerValue.getDefault() == 2.0D && !s.sapperChargeBreaksBlocksValue.getDefault() && !s.sapperChargeFireValue.getDefault()
				&& s.recruitAbilitiesEnabledValue.getDefault(), "switch and power defaults");
		check(s.knightChallengeCooldownValue.getPath().equals(List.of("capital_recruits", "knight_challenge_cooldown")), "section " + s.knightChallengeCooldownValue.getPath());
		helper.succeed();
	}

	/* A5 (a): attackers of a same-side soldier switch to the Knight, at most 6, nearest first; Resistance I 200 ticks */
	@GameTest(template = TEMPLATE)
	public static void challengePullsSixNearestAttackers(GameTestHelper helper) {
		List<Entity> spawned = new ArrayList<>();
		Owner o = owner("a5");
		NpcCombat knight = npc(helper, "soldier", NpcRecruits.KNIGHT, o, 8.5, 8.5, false, spawned);
		NpcCombat ally = npc(helper, "soldier", "", o, 9.5, 9.5, false, spawned);
		List<Mob> near = new ArrayList<>();
		double[][] at = {{4.5, 8.5}, {12.5, 8.5}, {8.5, 4.5}, {8.5, 12.5}, {5.5, 5.5}, {11.5, 11.5}};
		for (double[] p : at) {
			near.add(husk(helper, p[0], 2, p[1], ally, spawned));
		}
		Mob seventh = husk(helper, 2.5, 2, 8.5, ally, spawned);
		Mob idle = husk(helper, 12.5, 2, 5.5, null, spawned);
		knight.setTarget(near.get(0));
		check(knight.recruitAbilityGoal().ready() == ChallengeAbility.INSTANCE, "Challenge does not fire with 7 attackers");
		knight.recruitAbilityGoal().start();
		for (Mob m : near) {
			check(m.getTarget() == knight, "an attacker at " + m.blockPosition() + " was not pulled: " + m.getTarget());
		}
		check(seventh.getTarget() == ally, "the 7th (farthest) attacker was pulled");
		check(idle.getTarget() == null, "an idle mob was pulled");
		MobEffectInstance r = knight.getEffect(MobEffects.DAMAGE_RESISTANCE);
		check(r != null && r.getAmplifier() == 0 && r.getDuration() == 200, "Resistance " + r);
		check(knight.recruitAbilityState().cooldown == AWNPCStatics.knightChallengeCooldown * 20, "cooldown " + knight.recruitAbilityState().cooldown);
		clear(spawned);
		helper.succeed();
	}

	/* A5: not through a wall, not 5 blocks up or down, never a boss; one in plain sight is pulled; players are not mobs */
	@GameTest(template = TEMPLATE)
	public static void challengeSkipsHiddenHighAndBosses(GameTestHelper helper) {
		List<Entity> spawned = new ArrayList<>();
		Owner o = owner("a5b");
		NpcCombat knight = npc(helper, "soldier", NpcRecruits.KNIGHT, o, 8.5, 8.5, false, spawned);
		NpcCombat ally = npc(helper, "soldier", "", o, 9.5, 9.5, false, spawned);
		for (int x = 6; x <= 10; x++) {
			for (int y = 2; y <= 5; y++) {
				helper.setBlock(new BlockPos(x, y, 5), Blocks.STONE);
			}
		}
		Mob seen = husk(helper, 4.5, 2, 8.5, ally, spawned);
		Mob walled = husk(helper, 8.5, 2, 3.5, ally, spawned);
		Mob high = husk(helper, 10.5, 7, 8.5, ally, spawned);
		Mob boss = EntityType.WITHER.create(helper.getLevel());
		boss.setNoAi(true);
		boss.setNoGravity(true);
		place(helper, boss, 12.5, 2, 9.5, spawned);
		boss.setTarget(ally);
		check(knight.isHostileTowards(boss), "the Knight is not hostile to a wither, so the boss rule is not proven");
		check(!walled.hasLineOfSight(knight), "the wall does not block the sight");
		knight.setTarget(seen);
		check(knight.recruitAbilityGoal().ready() == ChallengeAbility.INSTANCE, "Challenge does not fire");
		knight.recruitAbilityGoal().start();
		check(seen.getTarget() == knight, "the husk in sight was not pulled");
		check(walled.getTarget() == ally, "the husk behind the wall was pulled");
		check(high.getTarget() == ally, "the husk 5 blocks up was pulled");
		check(boss.getTarget() == ally, "the wither (c:bosses) was pulled");
		check(helper.getLevel().registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.ENTITY_TYPE).getTag(ChallengeAbility.IMMUNE).isPresent(),
				"the tag ancientwarfare:challenge_immune does not exist");
		clear(spawned);
		helper.succeed();
	}

	/* A6: (b) one ally below half health is enough; no ally hurt and one mob is not */
	@GameTest(template = TEMPLATE)
	public static void challengeForAHurtAlly(GameTestHelper helper) {
		List<Entity> spawned = new ArrayList<>();
		Owner o = owner("a6");
		NpcCombat knight = npc(helper, "soldier", NpcRecruits.KNIGHT, o, 8.5, 8.5, false, spawned);
		NpcCombat ally = npc(helper, "soldier", "", o, 10.5, 8.5, false, spawned);
		Mob one = husk(helper, 5.5, 2, 8.5, ally, spawned);
		knight.setTarget(one);
		check(knight.recruitAbilityGoal().ready() == null, "Challenge fires with one mob and nobody hurt");
		ally.setHealth(ally.getMaxHealth() * 0.4F);
		check(knight.recruitAbilityGoal().ready() == ChallengeAbility.INSTANCE, "Challenge does not fire for an ally at 40 % health");
		knight.recruitAbilityGoal().start();
		check(one.getTarget() == knight, "the attacker was not pulled");
		clear(spawned);
		helper.succeed();
	}

	private static boolean hasSpeed(NpcCombat npc) {
		return npc.getAttribute(Attributes.MOVEMENT_SPEED).hasModifier(ChargeAbility.SPEED_ID);
	}

	/* a husk at this distance from the Warband (diagonal, inside the 16 x 16 area) */
	private static Mob huskAt(GameTestHelper helper, NpcCombat warband, double d, List<Entity> spawned) {
		double side = d / Math.sqrt(2D);
		Vec3 w = helper.relativeVec(warband.position());
		return husk(helper, w.x + side, 2, w.z + side, null, spawned);
	}

	/* the Warband walking to the target (as its melee goal would), then the ability's answer */
	private static RecruitAbility readyAt(NpcCombat warband, Mob target) {
		warband.setTarget(target);
		warband.setOnGround(true);
		warband.getNavigation().stop();
		warband.getNavigation().moveTo(target, 1.0D);
		return warband.recruitAbilityGoal().ready();
	}

	private static String walk(NpcCombat warband, Mob target) {
		net.minecraft.world.level.pathfinder.Path p = warband.getNavigation().getPath();
		return "; path " + (p == null ? "none" : p.getEndNode().asBlockPos() + " reached " + p.canReach() + " done " + p.isDone()) + ", target "
				+ target.blockPosition() + ", npc " + warband.blockPosition() + ", ground " + warband.onGround() + ", walksTo " + ChargeAbility.walksTo(warband, target);
	}

	/* A7: Charge at 5 to 14 blocks, not at 4 or 15, not riding, not outside the home range; 60 ticks of speed, not saved */
	@GameTest(template = TEMPLATE, timeoutTicks = 200)
	public static void chargeWhenAndHowLong(GameTestHelper helper) {
		List<Entity> spawned = new ArrayList<>();
		NpcCombat warband = npc(helper, "soldier", NpcRecruits.WARBAND, owner("a7"), 1.5, 1.5, false, spawned);
		for (double d : new double[] {4D, 15D}) {
			Mob m = huskAt(helper, warband, d, spawned);
			check(readyAt(warband, m) == null, "Charge fires at " + d);
			m.discard();
		}
		Mob near = huskAt(helper, warband, 5.2D, spawned);
		check(readyAt(warband, near) == ChargeAbility.INSTANCE, "Charge does not fire at 5.2");
		near.discard();
		Mob target = huskAt(helper, warband, 13.8D, spawned);
		check(readyAt(warband, target) == ChargeAbility.INSTANCE, "Charge does not fire at 13.8");
		Horse horse = EntityType.HORSE.create(helper.getLevel());
		horse.setNoAi(true);
		place(helper, horse, 1.5, 2, 3.5, spawned);
		warband.startRiding(horse, true);
		check(warband.isPassenger(), "the Warband is not riding");
		check(readyAt(warband, target) == null, "Charge fires while riding");
		warband.stopRiding();
		warband.moveTo(helper.absoluteVec(new Vec3(1.5, 2, 1.5)));
		warband.restrictTo(warband.blockPosition().offset(90, 0, 0), 10);
		check(readyAt(warband, target) == null, "Charge fires at a target outside the home range");
		warband.restrictTo(target.blockPosition(), 10);
		check(readyAt(warband, target) == ChargeAbility.INSTANCE, "Charge does not fire inside the home range" + walk(warband, target));
		warband.clearRestriction();
		AttributeInstance speed = warband.getAttribute(Attributes.MOVEMENT_SPEED);
		double base = speed.getBaseValue();
		warband.recruitAbilityGoal().start();
		check(hasSpeed(warband) && warband.recruitAbilityState().chargeHitPending, "no charge after start");
		//A13: 1.50 x base at the defaults (Warband 1.10 and Charge 0.40, both on the base)
		check(Math.abs(speed.getValue() - base * 1.5D) < EPS, "speed " + speed.getValue() + " for base " + base + ", modifiers " + speed.getModifiers());
		check(warband.recruitAbilityState().cooldown == AWNPCStatics.warbandChargeCooldown * 20, "cooldown " + warband.recruitAbilityState().cooldown);
		NpcCombat copy = reload(helper, warband, spawned);
		check(!hasSpeed(copy) && copy.recruitAbilityState().chargeTicks == 0 && !copy.recruitAbilityState().chargeHitPending, "the charge was saved");
		helper.runAfterDelay(55, () -> check(hasSpeed(warband), "the charge ended before 60 ticks"));
		helper.runAfterDelay(62, () -> {
			check(!hasSpeed(warband), "the speed is still there after 60 ticks");
			check(!warband.recruitAbilityState().chargeHitPending, "the first-hit bonus outlived the charge");
			clear(spawned);
			helper.succeed();
		});
	}

	/* A7: Charge only while walking to the target on a full path: not standing, not on a partial path to a walled-in target */
	@GameTest(template = TEMPLATE, timeoutTicks = 200)
	public static void chargePathBudget(GameTestHelper helper) {
		List<Entity> spawned = new ArrayList<>();
		NpcCombat warband = npc(helper, "soldier", NpcRecruits.WARBAND, owner("a12"), 1.5, 1.5, false, spawned);
		for (int x = 9; x <= 11; x++) {
			for (int z = 9; z <= 11; z++) {
				for (int y = 1; y <= 4; y++) {
					if (x != 10 || z != 10 || y == 4) {
						helper.setBlock(new BlockPos(x, y, z), Blocks.STONE);
					}
				}
			}
		}
		Mob shut = husk(helper, 10.5, 2, 10.5, null, spawned);
		net.minecraft.world.level.pathfinder.Path probe = warband.getNavigation().createPath(shut, 1);
		check(readyAt(warband, shut) == null, "Charge fires at a walled-in target; floor under the target "
				+ helper.getBlockState(new BlockPos(10, 1, 10)) + ", a search ends at " + (probe == null ? "none" : helper.relativePos(probe.getEndNode().asBlockPos())
				+ " reached " + probe.canReach()));
		shut.discard();
		Mob open = husk(helper, 1.5, 0, 11.5, null, spawned); //on the walking level, as a target in a fight stands
		warband.setTarget(open);
		warband.setOnGround(true);
		warband.getNavigation().stop();
		check(warband.recruitAbilityGoal().ready() == null, "Charge fires while the Warband stands still");
		check(warband.getNavigation().moveTo(open, 1.0D), "no path to the open target");
		warband.setOnGround(true);
		net.minecraft.world.level.pathfinder.Path melee = warband.getNavigation().getPath();
		check(warband.recruitAbilityGoal().ready() == ChargeAbility.INSTANCE, "Charge does not fire while walking to the target: path "
				+ (melee == null ? "none" : melee.getEndNode().asBlockPos() + " reached " + melee.canReach()) + ", target " + open.blockPosition()
				+ ", distance " + warband.distanceTo(open) + ", on ground " + warband.onGround());
		clear(spawned);
		helper.succeed();
	}

	/* A8 and A13: the first swing x1.30 damage and +1 knockback, the second normal; a missed first swing uses it up */
	@GameTest(template = TEMPLATE)
	public static void chargeFirstHitOnly(GameTestHelper helper) {
		List<Entity> spawned = new ArrayList<>();
		NpcCombat warband = npc(helper, "soldier", NpcRecruits.WARBAND, owner("a8"), 4.5, 4.5, false, spawned);
		Mob target = husk(helper, 5.5, 2, 4.5, null, spawned);
		target.getAttribute(Attributes.ARMOR).setBaseValue(0D);
		target.getAttribute(Attributes.MAX_HEALTH).setBaseValue(400D);
		target.setHealth(400F);
		AttributeInstance damage = warband.getAttribute(Attributes.ATTACK_DAMAGE);
		AttributeInstance knockback = warband.getAttribute(Attributes.ATTACK_KNOCKBACK);
		check(knockback != null, "NPCs have no attack knockback attribute");
		double plainDamage = damage.getValue(), plainKnockback = knockback.getValue();
		//missed first swing: the bonus is on during the swing, then gone and used up
		ChargeAbility.INSTANCE.use(warband, target);
		double[] during = new double[2];
		boolean hit = ChargeAbility.swing(warband, target, e -> {
			during[0] = damage.getValue();
			during[1] = knockback.getValue();
			return false;
		});
		check(!hit && Math.abs(during[0] - plainDamage * 1.3D) < EPS && Math.abs(during[1] - plainKnockback - 1D) < EPS,
				"during the swing: damage " + during[0] + " (plain " + plainDamage + "), knockback " + during[1] + " (plain " + plainKnockback + ")");
		check(!damage.hasModifier(ChargeAbility.HIT_ID) && !knockback.hasModifier(ChargeAbility.HIT_ID) && !warband.recruitAbilityState().chargeHitPending,
				"after a missed swing the bonus is still there");
		//real hits
		ChargeAbility.end(warband);
		ChargeAbility.INSTANCE.use(warband, target);
		target.invulnerableTime = 0;
		float h0 = target.getHealth();
		target.setDeltaMovement(Vec3.ZERO);
		check(warband.doHurtTarget(target), "the first hit missed");
		float first = h0 - target.getHealth();
		double push1 = target.getDeltaMovement().horizontalDistance();
		target.invulnerableTime = 0;
		target.setDeltaMovement(Vec3.ZERO);
		float h1 = target.getHealth();
		check(warband.doHurtTarget(target), "the second hit missed");
		float second = h1 - target.getHealth();
		double push2 = target.getDeltaMovement().horizontalDistance();
		check(second > 0 && Math.abs(first - second * 1.3F) < 0.01F, "first hit " + first + ", second " + second);
		check(push1 > push2, "knockback first " + push1 + ", second " + push2);
		check(!damage.hasModifier(ChargeAbility.HIT_ID) && !knockback.hasModifier(ChargeAbility.HIT_ID), "hit modifiers left after the hits");
		clear(spawned);
		helper.succeed();
	}

	/* A9: under ATTACK the ability fires at the commanded target */
	@GameTest(template = TEMPLATE, timeoutTicks = 200)
	public static void abilityUnderAttackOrder(GameTestHelper helper) {
		List<Entity> spawned = new ArrayList<>();
		NpcCombat warband = npc(helper, "soldier", NpcRecruits.WARBAND, owner("a9"), 1.5, 1.5, true, spawned);
		warband.setHomeAreaAtCurrentPosition(); //placed from a spawner: home where it stands (the melee goal chases within reach of home)
		Mob target = husk(helper, 9.5, 2, 9.5, null, spawned);
		target.setNoGravity(false);
		warband.handlePlayerCommand(new Command(CommandType.ATTACK, target.getId()));
		helper.succeedWhen(() -> {
			check(warband.getTarget() == target, "target " + warband.getTarget());
			check(hasSpeed(warband) || warband.recruitAbilityState().cooldown > 0, "no charge yet");
			clear(spawned);
		});
	}

	/* A9: under MOVE with no target the ability never fires */
	@GameTest(template = TEMPLATE, timeoutTicks = 200)
	public static void abilityNotUnderMoveWithoutTarget(GameTestHelper helper) {
		List<Entity> spawned = new ArrayList<>();
		NpcCombat warband = npc(helper, "soldier", NpcRecruits.WARBAND, owner("a9m"), 1.5, 1.5, true, spawned);
		warband.handlePlayerCommand(new Command(CommandType.MOVE, helper.absolutePos(new BlockPos(12, 2, 12))));
		helper.onEachTick(() -> check(warband.getTarget() != null || (warband.recruitAbilityState().cooldown == 0 && !hasSpeed(warband)),
				"the ability fired without a target"));
		helper.runAfterDelay(80, () -> {
			check(warband.getTarget() == null, "a target appeared: " + warband.getTarget());
			clear(spawned);
			helper.succeed();
		});
	}

	/* A10: the spawner tooltip names the ability and what it does, for each kind */
	@GameTest(template = TEMPLATE)
	public static void abilityTooltipLines(GameTestHelper helper) {
		for (String kind : NpcRecruits.KINDS) {
			ItemStack stack = CapitalRecruit.recruitItem(helper.getLevel(), kind, 1);
			List<Component> lines = new ArrayList<>();
			stack.getItem().appendHoverText(stack, net.minecraft.world.item.Item.TooltipContext.EMPTY, lines, net.minecraft.world.item.TooltipFlag.NORMAL);
			String word = net.shadowmage.ancientwarfare.npc.recruit.RecruitAbilities.forKind(kind).map(net.shadowmage.ancientwarfare.npc.recruit.RecruitAbility::id).orElse("");
			check(lines.size() > 2 && key(lines.get(1)).equals("item.ancientwarfare.npc_spawner.ability"), kind + " line 2 " + lines);
			Object name = ((TranslatableContents) lines.get(1).getContents()).getArgs()[0];
			check(name instanceof Component c && key(c).equals("guistrings.recruit.ability." + word), kind + " ability name " + name);
			check(key(lines.get(2)).equals("guistrings.recruit.ability." + word + ".desc"), kind + " desc " + lines.get(2));
			check(lines.get(1).getStyle().getColor() != null && lines.get(2).getStyle().getColor() != null, kind + " lines not grey");
		}
		check(ItemNpcSpawner.abilityLines("").isEmpty(), "lines for no kind");
		helper.succeed();
	}

	private static JsonObject lang(String code) throws Exception {
		try (InputStream in = RecruitAbilityGameTests.class.getResourceAsStream("/assets/" + AncientWarfare.MOD_ID + "/lang/" + code + ".json")) {
			check(in != null, "no " + code);
			return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
		}
	}

	/* A11: the 24 strings and the 2 satchel names in both languages */
	@GameTest(template = TEMPLATE)
	public static void abilityStringsInBothLanguages(GameTestHelper helper) throws Exception {
		List<String> keys = new ArrayList<>();
		for (String w : List.of("challenge", "charge", "hex", "satchel")) {
			keys.add("guistrings.recruit.ability." + w);
			keys.add("guistrings.recruit.ability." + w + ".desc");
		}
		keys.addAll(List.of("guistrings.npc.inv.s.ability_ready", "guistrings.npc.inv.s.ability_wait", "guistrings.npc.inv.s.ability_off",
				"item.ancientwarfare.npc_spawner.ability", "item.ancientwarfare.satchel_charge", "entity.ancientwarfare.satchel_charge"));
		for (String c : List.of("recruit_abilities_enabled", "knight_challenge_enabled", "knight_challenge_cooldown", "warband_charge_enabled",
				"warband_charge_cooldown", "wizard_hex_enabled", "wizard_hex_cooldown", "sapper_charge_enabled", "sapper_charge_cooldown",
				"sapper_charge_power", "sapper_charge_breaks_blocks", "sapper_charge_fire")) {
			keys.add("ancientwarfare.configuration." + c);
		}
		check(keys.size() == 26, "key count " + keys.size());
		for (String code : List.of("en_us", "de_de")) {
			JsonObject l = lang(code);
			List<String> missing = keys.stream().filter(k -> !l.has(k)).toList();
			check(missing.isEmpty(), code + " missing " + missing);
		}
		helper.succeed();
	}

	/* A14: the target dies between the check and the use: no use, the cooldown is still set */
	@GameTest(template = TEMPLATE)
	public static void abilityTargetDiesBeforeUse(GameTestHelper helper) {
		List<Entity> spawned = new ArrayList<>();
		Owner o = owner("a14");
		NpcCombat knight = npc(helper, "soldier", NpcRecruits.KNIGHT, o, 8.5, 8.5, false, spawned);
		NpcCombat ally = npc(helper, "soldier", "", o, 9.5, 9.5, false, spawned);
		Mob a = husk(helper, 5.5, 2, 8.5, ally, spawned);
		husk(helper, 11.5, 2, 8.5, ally, spawned);
		knight.setTarget(a);
		check(knight.recruitAbilityGoal().ready() == ChallengeAbility.INSTANCE, "Challenge does not fire");
		a.discard();
		knight.recruitAbilityGoal().start();
		check(knight.recruitAbilityState().cooldown == AWNPCStatics.knightChallengeCooldown * 20, "cooldown " + knight.recruitAbilityState().cooldown);
		check(knight.getEffect(MobEffects.DAMAGE_RESISTANCE) == null, "Challenge was used on a dead target");
		clear(spawned);
		helper.succeed();
	}
}
