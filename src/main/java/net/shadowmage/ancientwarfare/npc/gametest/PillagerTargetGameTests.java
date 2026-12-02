package net.shadowmage.ancientwarfare.npc.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.Pillager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.npc.entity.NpcCombat;
import net.shadowmage.ancientwarfare.npc.entity.NpcRecruits;
import net.shadowmage.ancientwarfare.npc.entity.faction.NpcFaction;
import net.shadowmage.ancientwarfare.npc.gamedata.CapitalRecruit;

import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.shadowmage.ancientwarfare.npc.entity.NpcBase;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/*
 * Pillagers and the other later hostile mobs (ravager, drowned, bogged, zoglin, piglin brute, hoglin, breeze, phantom)
 * are on the "hostile" target list: an owned soldier and a soldier of a faction that uses that list take each of them in
 * range as their target; a faction that uses the "friendly" list instead still leaves them alone. Creeper, enderman,
 * piglin and warden stay off the list on purpose.
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class PillagerTargetGameTests {
	private static final String TEMPLATE = "npc_empty";
	/* every vanilla mob added to the "hostile" list after 1.12 */
	private static final List<String> LISTED = List.of("pillager", "ravager", "drowned", "bogged", "zoglin", "piglin_brute", "hoglin", "breeze",
			"phantom");
	/* left off on purpose */
	private static final List<String> LEFT_OFF = List.of("creeper", "enderman", "piglin", "warden");
	private static final int WAIT_PER_MOB = 100;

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

	/* a pillager that stands still and shoots nobody */
	private static Pillager pillager(GameTestHelper helper, BlockPos at) {
		Pillager pillager = EntityType.PILLAGER.create(helper.getLevel());
		check(pillager != null, "no pillager");
		Vec3 v = Vec3.atBottomCenterOf(helper.absolutePos(at));
		pillager.moveTo(v.x, v.y, v.z, 90, 0);
		pillager.setNoAi(true);
		pillager.setPersistenceRequired();
		helper.getLevel().addFreshEntity(pillager);
		return pillager;
	}

	private static NpcFaction factionSoldier(GameTestHelper helper, String faction, BlockPos at) {
		Entity e = BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.fromNamespaceAndPath(AncientWarfare.MOD_ID, "faction.soldier")).create(helper.getLevel());
		check(e instanceof NpcFaction, "no faction soldier: " + e);
		NpcFaction npc = (NpcFaction) e;
		npc.setFactionNameAndDefaults(faction);
		Vec3 v = Vec3.atBottomCenterOf(helper.absolutePos(at));
		npc.moveTo(v.x, v.y, v.z, 0, 0);
		helper.getLevel().addFreshEntity(npc);
		return npc;
	}

	@GameTest(template = TEMPLATE, timeoutTicks = 200, batch = "pillagerOwned")
	public static void ownedSoldierTargetsAPillager(GameTestHelper helper) {
		floor(helper);
		NpcCombat knight = ownedKnight(helper, "aw_pillager_owned");
		Pillager pillager = pillager(helper, new BlockPos(9, 2, 7));
		check(knight.isHostileTowards(pillager), "an owned Knight is not hostile towards a pillager");
		helper.succeedWhen(() -> {
			check(knight.getTarget() == pillager, "the owned Knight's target is " + knight.getTarget() + ", not the pillager 6 blocks away");
			knight.discard();
			pillager.discard();
		});
	}

	private static NpcCombat ownedKnight(GameTestHelper helper, String name) {
		ServerPlayer p = net.neoforged.neoforge.common.util.FakePlayerFactory.get(helper.getLevel(),
				new com.mojang.authlib.GameProfile(UUID.nameUUIDFromBytes(name.getBytes(StandardCharsets.UTF_8)), name));
		p.getInventory().clearContent();
		p.setGameMode(GameType.SURVIVAL);
		p.getAbilities().instabuild = false;
		Vec3 at = Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(3, 2, 7)));
		p.moveTo(at.x, at.y, at.z, 0, 90);
		p.setXRot(90);
		ItemStack item = CapitalRecruit.recruitItem(helper.getLevel(), NpcRecruits.KNIGHT, 1);
		p.setItemInHand(InteractionHand.MAIN_HAND, item);
		item.use(helper.getLevel(), p, InteractionHand.MAIN_HAND);
		List<NpcCombat> found = helper.getLevel().getEntitiesOfClass(NpcCombat.class, new AABB(helper.absolutePos(BlockPos.ZERO)).inflate(16),
				n -> n.getOwner() != null && p.getUUID().equals(n.getOwner().getUUID()));
		check(found.size() == 1, "the Knight item placed " + found.size() + " NPCs");
		return found.get(0);
	}

	@GameTest(template = TEMPLATE, timeoutTicks = 200, batch = "pillagerFaction")
	public static void hostileListFactionSoldierTargetsAPillager(GameTestHelper helper) {
		floor(helper);
		NpcFaction soldier = factionSoldier(helper, "empire", new BlockPos(3, 2, 7));
		Pillager pillager = pillager(helper, new BlockPos(9, 2, 7));
		check(soldier.isHostileTowards(pillager), "an empire soldier is not hostile towards a pillager");
		helper.succeedWhen(() -> {
			check(soldier.getTarget() == pillager, "the empire soldier's target is " + soldier.getTarget() + ", not the pillager 6 blocks away");
			soldier.discard();
			pillager.discard();
		});
	}

	/* unchanged behaviour: a faction on the "friendly" list never takes a pillager as a target */
	@GameTest(template = TEMPLATE, timeoutTicks = 200, batch = "pillagerFriendlyFaction")
	public static void friendlyListFactionSoldierIgnoresAPillager(GameTestHelper helper) {
		floor(helper);
		NpcFaction soldier = factionSoldier(helper, "xoltec", new BlockPos(3, 2, 7));
		Pillager pillager = pillager(helper, new BlockPos(9, 2, 7));
		check(!soldier.isHostileTowards(pillager), "a xoltec soldier is hostile towards a pillager");
		helper.runAfterDelay(100, () -> {
			check(soldier.getTarget() != pillager, "the xoltec soldier took the pillager as its target");
			soldier.discard();
			pillager.discard();
			helper.succeed();
		});
	}

	private static EntityType<?> type(String id) {
		ResourceLocation key = ResourceLocation.withDefaultNamespace(id);
		check(BuiltInRegistries.ENTITY_TYPE.containsKey(key), "no entity type " + key);
		return BuiltInRegistries.ENTITY_TYPE.get(key);
	}

	/* a mob that stands still, attacks nobody and doesn't burn in daylight; not added to the level when spawn is false */
	private static Mob mob(GameTestHelper helper, String id, BlockPos at, boolean spawn) {
		Entity e = type(id).create(helper.getLevel());
		check(e instanceof Mob, "minecraft:" + id + " made " + e);
		Mob mob = (Mob) e;
		Vec3 v = Vec3.atBottomCenterOf(helper.absolutePos(at));
		mob.moveTo(v.x, v.y, v.z, 90, 0);
		mob.setNoAi(true);
		mob.setPersistenceRequired();
		mob.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, -1, 0, false, false));
		if (spawn) {
			helper.getLevel().addFreshEntity(mob);
		}
		return mob;
	}

	/* the ids of the list for which the NPC's hostility is not the expected answer */
	private static List<String> wrongHostility(GameTestHelper helper, NpcBase npc, List<String> ids, boolean expected) {
		List<String> wrong = new ArrayList<>();
		for (String id : ids) {
			Mob m = mob(helper, id, new BlockPos(9, 2, 7), false);
			if (npc.isHostileTowards(m) != expected) {
				wrong.add("minecraft:" + id);
			}
			m.discard();
		}
		return wrong;
	}

	/*
	 * Each listed mob in turn stands 6 blocks from the NPC; the NPC must take it as its target within WAIT_PER_MOB ticks.
	 * All mobs are tried and every miss is reported together.
	 */
	private static void targetsEachInTurn(GameTestHelper helper, NpcBase npc, String who) {
		List<String> notHostile = wrongHostility(helper, npc, LISTED, true);
		check(notHostile.isEmpty(), who + " is not hostile towards " + notHostile);
		List<String> missed = new ArrayList<>();
		int[] state = {0, 0}; //index, ticks with the current mob
		Mob[] current = {null};
		helper.onEachTick(() -> {
			if (state[0] >= LISTED.size()) {
				return;
			}
			String id = LISTED.get(state[0]);
			if (current[0] == null) {
				current[0] = mob(helper, id, new BlockPos(9, 2, 7), true);
				state[1] = 0;
				return;
			}
			LivingEntity target = npc.getTarget();
			boolean took = target == current[0];
			if (took || ++state[1] > WAIT_PER_MOB) {
				if (!took) {
					missed.add("minecraft:" + id + " (target " + target + ")");
				}
				current[0].discard();
				current[0] = null;
				state[0]++;
				if (state[0] >= LISTED.size()) {
					npc.discard();
					if (missed.isEmpty()) {
						helper.succeed();
					} else {
						helper.fail(who + " did not take as its target: " + missed);
					}
				}
			}
		});
	}

	@GameTest(template = TEMPLATE, timeoutTicks = 1200, batch = "laterHostilesOwned")
	public static void ownedSoldierTargetsEachLaterHostileMob(GameTestHelper helper) {
		floor(helper);
		targetsEachInTurn(helper, ownedKnight(helper, "aw_later_hostiles_owned"), "an owned Knight");
	}

	@GameTest(template = TEMPLATE, timeoutTicks = 1200, batch = "laterHostilesFaction")
	public static void hostileListFactionSoldierTargetsEachLaterHostileMob(GameTestHelper helper) {
		floor(helper);
		targetsEachInTurn(helper, factionSoldier(helper, "empire", new BlockPos(3, 2, 7)), "an empire soldier");
	}

	/* unchanged behaviour: a faction on the "friendly" list takes none of them as a target */
	@GameTest(template = TEMPLATE, timeoutTicks = 200, batch = "laterHostilesFriendlyFaction")
	public static void friendlyListFactionSoldierIgnoresEachLaterHostileMob(GameTestHelper helper) {
		floor(helper);
		NpcFaction soldier = factionSoldier(helper, "xoltec", new BlockPos(3, 2, 7));
		List<String> hostile = wrongHostility(helper, soldier, LISTED, false);
		check(hostile.isEmpty(), "a xoltec soldier is hostile towards " + hostile);
		List<Mob> mobs = new ArrayList<>();
		for (int i = 0; i < LISTED.size(); i++) {
			mobs.add(mob(helper, LISTED.get(i), new BlockPos(9 + (i % 3) * 2, 2, 3 + (i / 3) * 4), true));
		}
		helper.runAfterDelay(100, () -> {
			LivingEntity target = soldier.getTarget();
			check(target == null || !mobs.contains(target), "the xoltec soldier took " + target + " as its target");
			mobs.forEach(Entity::discard);
			soldier.discard();
			helper.succeed();
		});
	}

	/* creeper, enderman, piglin and warden are left off the "hostile" list on purpose */
	@GameTest(template = TEMPLATE, timeoutTicks = 100, batch = "laterHostilesLeftOff")
	public static void leftOffMobsAreNotTargets(GameTestHelper helper) {
		floor(helper);
		NpcCombat knight = ownedKnight(helper, "aw_later_hostiles_left_off");
		NpcFaction soldier = factionSoldier(helper, "empire", new BlockPos(3, 2, 11));
		List<String> wrong = new ArrayList<>();
		wrongHostility(helper, knight, LEFT_OFF, false).forEach(id -> wrong.add("owned Knight: " + id));
		wrongHostility(helper, soldier, LEFT_OFF, false).forEach(id -> wrong.add("empire soldier: " + id));
		knight.discard();
		soldier.discard();
		check(wrong.isEmpty(), "left-off mobs are targets: " + wrong);
		helper.succeed();
	}
}
