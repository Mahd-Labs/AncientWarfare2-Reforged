package net.shadowmage.ancientwarfare.vehicle.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Zombie;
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
 * allow_friendly_fire on: a siege crew's bolt hurts its own side's NPC in its line, as the setting says, and stops
 * there as a normal hit. Before, the NPC turned the damage away (NpcBase.hurt, canBeAttackedBy) and the bolt vanished
 * on it without effect. Real MissileBase flight and the real hurt path, built as in CrewFriendlyFireGameTests:
 * 1. Norska siege engineer: a Norska soldier first, an Empire soldier behind.
 * 2. A player-owned siege engineer: its owner's soldier first, a husk behind.
 * 3. Norska siege engineer: a Norska soldier 0.8 blocks in front of an Empire soldier.
 * Melee from the same crew to the same soldier is still refused (only missile damage changed). The setting is on
 * only from the firing tick to the check (finally), so a failed setup never leaves it on for later tests.
 * Not covered: the owner (a player) in the line, which vanilla Player.hurt already damages with the setting on.
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class FriendlyFireOnGameTests {
	private static final String OWNER = "CrewFfOnOwner";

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

	private static MissileBase fire(ServerLevel level, net.minecraft.world.entity.Entity crew, double x, double y, double z) {
		MissileBase missile = new MissileBase(level);
		missile.setMissileParams2(AmmoRegistry.ammoBallistaBolt, (float) x, (float) y, (float) z, 270, 0, 30); //along +x, 1.5 blocks a tick
		missile.setShooter(crew);
		level.addFreshEntity(missile);
		return missile;
	}

	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = "automation_empty", timeoutTicks = 200, batch = "friendlyFireOn")
	public static void friendlyFireOnHurtsTheOwnSideAndTheBoltStops(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		boolean before = AWVehicleStatics.generalSettings.allowFriendlyFire;
		BlockPos base = helper.absolutePos(new BlockPos(3, 12, 1));
		double x0 = base.getX() + 0.5, y = base.getY(), z0 = base.getZ() + 0.5;

		NpcBase crew1 = hover(level, npc(level, "faction.siege_engineer", "norska"), x0 - 2, y, z0);
		NpcBase friend1 = hover(level, npc(level, "faction.soldier", "norska"), x0 + 4, y, z0);
		NpcBase enemy1 = hover(level, npc(level, "faction.soldier", "empire"), x0 + 9, y, z0);
		NpcBase crew2 = npc(level, "siege_engineer", "");
		crew2.setOwnerName(OWNER);
		hover(level, crew2, x0 - 2, y, z0 + 4);
		NpcBase own2 = npc(level, "combat", "");
		own2.setOwnerName(OWNER);
		hover(level, own2, x0 + 4, y, z0 + 4);
		Zombie husk2 = hover(level, EntityType.HUSK.create(level), x0 + 9, y, z0 + 4);
		NpcBase crew3 = hover(level, npc(level, "faction.siege_engineer", "norska"), x0 - 2, y, z0 + 8);
		NpcBase friend3 = hover(level, npc(level, "faction.soldier", "norska"), x0 + 4, y, z0 + 8);
		NpcBase enemy3 = hover(level, npc(level, "faction.soldier", "empire"), x0 + 4.8, y, z0 + 8);
		List<LivingEntity> all = new ArrayList<>(List.of(crew1, friend1, enemy1, crew2, own2, husk2, crew3, friend3, enemy3));
		float[] full = new float[all.size()];
		for (int i = 0; i < all.size(); i++) {
			full[i] = all.get(i).getHealth();
		}
		List<MissileBase> missiles = new ArrayList<>();

		//the setting is switched on only once the setup is done, and put back in a finally of each step after that
		helper.runAfterDelay(2, () -> {
			AWVehicleStatics.generalSettings.allowFriendlyFire = true;
			try {
				missiles.add(fire(level, crew1, x0, y + 0.9, z0));
				missiles.add(fire(level, crew2, x0, y + 0.9, z0 + 4));
				missiles.add(fire(level, crew3, x0, y + 0.9, z0 + 8));
			}
			catch (RuntimeException e) {
				AWVehicleStatics.generalSettings.allowFriendlyFire = before;
				throw e;
			}
		});
		helper.runAfterDelay(40, () -> {
			boolean[] hurt = new boolean[all.size()];
			boolean consumed;
			boolean meleeRefused;
			try {
				for (int i = 0; i < all.size(); i++) {
					hurt[i] = !all.get(i).isAlive() || all.get(i).getHealth() < full[i];
				}
				consumed = missiles.stream().allMatch(MissileBase::isRemoved);
				//melee from the crew is still refused by the same soldier (only missile damage passes)
				float melee0 = friend3.getHealth();
				meleeRefused = !friend3.hurt(level.damageSources().mobAttack(crew3), 2) && friend3.getHealth() == melee0;
			}
			finally {
				AWVehicleStatics.generalSettings.allowFriendlyFire = before;
			}
			String state = "friend1 " + hurt[1] + ", enemy1 " + hurt[2] + ", own2 " + hurt[4] + ", husk2 " + hurt[5] + ", friend3 " + hurt[7] + ", enemy3 " + hurt[8] + ", bolts consumed " + consumed + ", melee refused " + meleeRefused;
			AncientWarfare.LOG.info("GameTest friendly fire on: {}", state);
			all.forEach(net.minecraft.world.entity.Entity::discard);
			helper.assertTrue(hurt[1] && !hurt[2], "Norska crew, Norska soldier first: the soldier must be hurt and the Empire one behind untouched: " + state);
			helper.assertTrue(hurt[4] && !hurt[5], "player-owned crew, its owner's soldier first: the soldier must be hurt and the husk behind untouched: " + state);
			helper.assertTrue(hurt[7] && !hurt[8], "a friend 0.8 in front of an enemy: the friend must be hurt, the enemy not: " + state);
			helper.assertTrue(consumed, "a bolt was not used up by its hit: " + state);
			helper.assertTrue(meleeRefused, "melee from the crew now hurts its own side: " + state);
			helper.succeed();
		});
	}
}
