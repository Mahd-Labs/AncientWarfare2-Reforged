package net.shadowmage.ancientwarfare.vehicle.gametest;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.core.BlockPos;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.npc.entity.NpcBase;
import net.shadowmage.ancientwarfare.npc.init.AWNPCEntities;
import net.shadowmage.ancientwarfare.vehicle.config.AWVehicleStatics;
import net.shadowmage.ancientwarfare.vehicle.missiles.MissileBase;
import net.shadowmage.ancientwarfare.vehicle.registry.AmmoRegistry;

import java.util.ArrayList;
import java.util.List;

/*
 * The friendly fire guard of a siege crew (allow_friendly_fire off) and what a spared entity does to the
 * bolt. A ballista bolt (MissileBase with the crew as its shooter, as VehicleFiringHelper.getMissile2 makes it) flies
 * along each lane through two targets that hover in the air:
 * 1. Norska siege engineer: a Norska soldier first (same faction: spared, the bolt flies on), then an Empire soldier
 *    (factions.json: Norska is hostile to the Empire: hit). Before, every faction NPC was the crew's "friend" (empty
 *    owner name "" equals "") and the bolt vanished at the first one.
 * 2. Norska siege engineer, an Empire soldier first: hit, and the bolt stops there (a hit is an impact, as before).
 * 3. A player-owned siege engineer: its owner's own soldier first (spared as before, the bolt flies on), then a husk (hit).
 * 4. Norska siege engineer: a Norska soldier with an Empire soldier directly behind it (0.8 blocks, inside one step of
 *    the bolt): the Norska one is spared and left out of the search, the Empire one behind it is hit.
 * 5. Norska siege engineer, a Buffloka soldier first, an Empire soldier behind: factions.json has the Norska at peace
 *    with the Buffloka, so it is spared (NpcFaction.isHostileTowards) and the bolt flies on to the Empire soldier.
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class CrewFriendlyFireGameTests {
	private static final String TEMPLATE = "automation_empty";
	private static final String OWNER = "CrewFfOwner";

	private static <T extends LivingEntity> T hover(ServerLevel level, T e, double x, double y, double z) {
		e.moveTo(x, y, z, 270, 0);
		e.setNoGravity(true);
		if (e instanceof net.minecraft.world.entity.Mob mob) {
			mob.setNoAi(true);
			mob.setPersistenceRequired();
		}
		e.setSilent(true);
		level.addFreshEntity(e);
		return e;
	}

	private static NpcBase npc(ServerLevel level, String type, String faction) {
		NpcBase npc = AWNPCEntities.createNpc(level, type, "", faction);
		if (npc == null) {
			throw new IllegalStateException("no npc " + type + " " + faction);
		}
		return npc;
	}

	private static void fire(ServerLevel level, net.minecraft.world.entity.Entity crew, double x, double y, double z) {
		MissileBase missile = new MissileBase(level);
		missile.setMissileParams2(AmmoRegistry.ammoBallistaBolt, (float) x, (float) y, (float) z, 270, 0, 30); //along +x, 1.5 blocks a tick
		missile.setShooter(crew);
		level.addFreshEntity(missile);
	}

	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 200, batch = "crewFriendlyFire")
	public static void crewSparesItsOwnSideAndTheBoltFliesOn(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		boolean before = AWVehicleStatics.generalSettings.allowFriendlyFire;
		AWVehicleStatics.generalSettings.allowFriendlyFire = false;
		//all lanes inside the test structure's footprint (x 1..12, z 1..11): entities in chunks away from a game test may
		//not tick, so a bolt there would never fly
		BlockPos base = helper.absolutePos(new BlockPos(3, 12, 1));
		double x0 = base.getX() + 0.5, y = base.getY(), z0 = base.getZ() + 0.5;
		List<LivingEntity> all = new ArrayList<>();

		//1: same faction first, an enemy faction behind
		NpcBase crew1 = hover(level, npc(level, "faction.siege_engineer", "norska"), x0 - 2, y, z0);
		NpcBase friend1 = hover(level, npc(level, "faction.soldier", "norska"), x0 + 4, y, z0);
		NpcBase enemy1 = hover(level, npc(level, "faction.soldier", "empire"), x0 + 9, y, z0);
		//2: an enemy faction first, another enemy behind
		NpcBase crew2 = hover(level, npc(level, "faction.siege_engineer", "norska"), x0 - 2, y, z0 + 2.5);
		NpcBase enemy2 = hover(level, npc(level, "faction.soldier", "empire"), x0 + 4, y, z0 + 2.5);
		NpcBase behind2 = hover(level, npc(level, "faction.soldier", "empire"), x0 + 9, y, z0 + 2.5);
		//3: player-owned crew, its owner's soldier first, a husk behind
		NpcBase crew3 = npc(level, "siege_engineer", "");
		crew3.setOwnerName(OWNER);
		hover(level, crew3, x0 - 2, y, z0 + 5);
		NpcBase own3 = npc(level, "combat", "");
		own3.setOwnerName(OWNER);
		hover(level, own3, x0 + 4, y, z0 + 5);
		Zombie husk3 = hover(level, EntityType.HUSK.create(level), x0 + 9, y, z0 + 5);
		//4: a friend directly in front of an enemy
		NpcBase crew4 = hover(level, npc(level, "faction.siege_engineer", "norska"), x0 - 2, y, z0 + 7.5);
		NpcBase friend4 = hover(level, npc(level, "faction.soldier", "norska"), x0 + 4, y, z0 + 7.5);
		NpcBase enemy4 = hover(level, npc(level, "faction.soldier", "empire"), x0 + 4.8, y, z0 + 7.5);
		//5: a faction at peace with the crew's faction
		NpcBase crew5 = hover(level, npc(level, "faction.siege_engineer", "norska"), x0 - 2, y, z0 + 10);
		NpcBase peace5 = hover(level, npc(level, "faction.soldier", "buffloka"), x0 + 4, y, z0 + 10);
		NpcBase behind5 = hover(level, npc(level, "faction.soldier", "empire"), x0 + 9, y, z0 + 10);
		all.addAll(List.of(crew1, friend1, enemy1, crew2, enemy2, behind2, crew3, own3, husk3, crew4, friend4, enemy4, crew5, peace5, behind5));
		float[] full = new float[all.size()];
		for (int i = 0; i < all.size(); i++) {
			full[i] = all.get(i).getHealth();
		}

		helper.runAfterDelay(2, () -> {
			fire(level, crew1, x0, y + 0.9, z0);
			fire(level, crew2, x0, y + 0.9, z0 + 2.5);
			fire(level, crew3, x0, y + 0.9, z0 + 5);
			fire(level, crew4, x0, y + 0.9, z0 + 7.5);
			fire(level, crew5, x0, y + 0.9, z0 + 10);
		});
		helper.runAfterDelay(40, () -> {
			AWVehicleStatics.generalSettings.allowFriendlyFire = before;
			boolean[] hurt = new boolean[all.size()];
			for (int i = 0; i < all.size(); i++) {
				hurt[i] = !all.get(i).isAlive() || all.get(i).getHealth() < full[i];
			}
			String state = "friend1 " + hurt[1] + ", enemy1 " + hurt[2] + ", enemy2 " + hurt[4] + ", behind2 " + hurt[5] + ", own3 " + hurt[7] + ", husk3 " + hurt[8] + ", friend4 " + hurt[10] + ", enemy4 " + hurt[11] + ", peace5 " + hurt[13] + ", behind5 " + hurt[14];
			all.forEach(net.minecraft.world.entity.Entity::discard);
			helper.assertTrue(!hurt[1], "a Norska crew hurt a Norska soldier: " + state);
			helper.assertTrue(hurt[2], "a Norska crew's bolt did not reach the Empire soldier behind a Norska one: " + state);
			helper.assertTrue(hurt[4] && !hurt[5], "an Empire soldier was not hit, or the bolt went on after the hit: " + state);
			helper.assertTrue(!hurt[7], "a player-owned crew hurt its owner's own soldier: " + state);
			helper.assertTrue(hurt[8], "the player-owned crew's bolt did not fly on past the owner's soldier to the husk: " + state);
			helper.assertTrue(!hurt[10] && hurt[11], "a friend directly in front of an enemy: " + state);
			helper.assertTrue(!hurt[13] && hurt[14], "a Norska crew hurt a Buffloka soldier (at peace), or its bolt did not fly on to the Empire one: " + state);
			helper.succeed();
		});
	}
}
