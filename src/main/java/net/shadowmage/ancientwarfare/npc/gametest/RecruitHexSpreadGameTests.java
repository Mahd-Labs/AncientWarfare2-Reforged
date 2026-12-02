package net.shadowmage.ancientwarfare.npc.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.Zombie;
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
import net.shadowmage.ancientwarfare.npc.entity.RecruitPotion;
import net.shadowmage.ancientwarfare.npc.gamedata.CapitalRecruit;
import net.shadowmage.ancientwarfare.npc.recruit.HexAbility;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/*
 * Hex at long range, throw after throw: a Wizard placed from its recruit item throws 20 potions, one at a time, at a
 * zombie 15 (and 16) blocks away on flat ground, and every one must leave its effect on the zombie. Each landing point
 * is logged (relative to the zombie; where the potion's last step meets the ground).
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class RecruitHexSpreadGameTests {
	private static final String TEMPLATE = "npc_empty";
	private static final int THROWS = 20;

	@GameTest(template = TEMPLATE, timeoutTicks = 1400, batch = "hexSpread15")
	public static void hexTwentyThrowsAt15AllTakeEffect(GameTestHelper helper) {
		throwsAt(helper, 15, false, HexAbility.INACCURACY, "aw_hex_spread15", true);
	}

	@GameTest(template = TEMPLATE, timeoutTicks = 1400, batch = "hexSpread16")
	public static void hexTwentyThrowsAt16AllTakeEffect(GameTestHelper helper) {
		throwsAt(helper, 16, false, HexAbility.INACCURACY, "aw_hex_spread16", true);
	}

	static void throwsAt(GameTestHelper helper, int distance, boolean fencePen, float inaccuracy, String name, boolean mustHit) {
		ServerLevel level = helper.getLevel();
		for (int x = -1; x <= distance + 1; x++) {
			for (int z = 3; z <= 11; z++) {
				level.setBlock(helper.absolutePos(new BlockPos(x, 1, z)), Blocks.STONE.defaultBlockState(), 2);
			}
		}
		if (fencePen) {
			for (int[] d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}, {1, 1}, {1, -1}, {-1, 1}, {-1, -1}}) {
				level.setBlock(helper.absolutePos(new BlockPos(d[0], 2, 7 + d[1])), Blocks.OAK_FENCE.defaultBlockState(), 3);
			}
		}
		ServerPlayer p = net.neoforged.neoforge.common.util.FakePlayerFactory.get(level,
				new com.mojang.authlib.GameProfile(UUID.nameUUIDFromBytes(name.getBytes(java.nio.charset.StandardCharsets.UTF_8)), name));
		p.getInventory().clearContent();
		p.setGameMode(GameType.SURVIVAL);
		p.getAbilities().instabuild = false;
		Vec3 at = Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(0, 2, 7)));
		p.moveTo(at.x, at.y, at.z, 0, 90);
		p.setXRot(90);
		ItemStack item = CapitalRecruit.recruitItem(level, NpcRecruits.WIZARD, 1);
		p.setItemInHand(InteractionHand.MAIN_HAND, item);
		item.use(level, p, InteractionHand.MAIN_HAND);
		List<NpcCombat> wizards = level.getEntitiesOfClass(NpcCombat.class, new AABB(helper.absolutePos(new BlockPos(0, 2, 7))).inflate(1.5),
				n -> p.getUUID().equals(n.getOwner().getUUID()));
		check(wizards.size() == 1, "the recruit item placed " + wizards.size() + " NPCs");
		NpcCombat wizard = wizards.get(0);
		//held in place: the throws are made by the test, one at a time
		wizard.setNoAi(true);
		Zombie zombie = EntityType.ZOMBIE.create(level);
		check(zombie != null, "no zombie");
		Vec3 zat = Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(distance, 2, 7)));
		zombie.moveTo(zat.x, zat.y, zat.z, 90, 0);
		zombie.setNoAi(true);
		zombie.setPersistenceRequired();
		level.addFreshEntity(zombie);
		RecruitPotion[] flying = new RecruitPotion[1];
		Vec3[] last = new Vec3[1];
		Vec3[] motion = new Vec3[1];
		int[] state = {0, 0, 0}; //throws made, effects, ticks waited
		List<String> landings = new ArrayList<>();
		List<Double> shortBy = new ArrayList<>();
		helper.onEachTick(() -> {
			if (state[0] > THROWS) {
				return;
			}
			RecruitPotion potion = flying[0];
			if (potion != null) {
				if (potion.isAlive() && state[2]++ < 200) {
					last[0] = potion.position();
					motion[0] = potion.getDeltaMovement();
					return;
				}
				boolean hexed = zombie.hasEffect(MobEffects.MOVEMENT_SLOWDOWN) || zombie.hasEffect(MobEffects.POISON) || zombie.hasEffect(MobEffects.WEAKNESS);
				//the potion bursts before it moves on its last tick: where its last step crosses the zombie's feet level
				Vec3 end = last[0];
				if (motion[0] != null && motion[0].y < 0 && end.y + motion[0].y <= zombie.getY()) {
					end = end.add(motion[0].scale(Math.max(0D, Math.min(1D, (end.y - zombie.getY()) / -motion[0].y))));
				}
				double dx = end.x - zombie.getX();
				double dz = end.z - zombie.getZ();
				int ticks = 0;
				for (MobEffectInstance e : zombie.getActiveEffects()) {
					if (e.getEffect() != MobEffects.FIRE_RESISTANCE) {
						ticks = Math.max(ticks, e.getDuration());
					}
				}
				//the effect's length tells how near the burst was: full for a direct hit, less with distance (none from 4)
				landings.add(String.format("%d:%.2f,%.2f,%.2f %s", state[0], dx, end.y - zombie.getY(), dz, hexed ? ticks + "t" : "NO EFFECT"));
				shortBy.add(dx);
				if (hexed) {
					state[1]++;
				}
				potion.discard();
				flying[0] = null;
				if (state[0] == THROWS) {
					state[0]++;
					double min = shortBy.stream().mapToDouble(Double::doubleValue).min().orElse(0);
					double max = shortBy.stream().mapToDouble(Double::doubleValue).max().orElse(0);
					double mean = shortBy.stream().mapToDouble(Double::doubleValue).average().orElse(0);
					AncientWarfare.LOG.info("GameTest hex spread {} distance {} fence {} inaccuracy {}: {} of {} took effect; landing x from the zombie min {} max {} mean {}; landings (x,y,z from the zombie) {}",
							name, distance, fencePen, inaccuracy, state[1], THROWS, String.format("%.2f", min), String.format("%.2f", max), String.format("%.2f", mean), landings);
					wizard.discard();
					zombie.discard();
					if (!mustHit || state[1] == THROWS) {
						helper.succeed();
					} else {
						helper.fail(name + ": " + state[1] + " of " + THROWS + " throws at " + distance + " took effect; landings (x,y,z from the zombie) " + landings);
					}
				}
				return;
			}
			//next throw
			zombie.removeAllEffects();
			zombie.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 20 * 60, 0, false, false));
			zombie.setHealth(zombie.getMaxHealth());
			state[0]++;
			state[2] = 0;
			flying[0] = HexAbility.throwAt(wizard, zombie, inaccuracy);
			last[0] = flying[0].position();
			motion[0] = flying[0].getDeltaMovement();
		});
	}

	private static void check(boolean condition, String message) {
		if (!condition) {
			throw new GameTestAssertException(message);
		}
	}
}
