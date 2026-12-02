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
import net.minecraft.world.entity.Mob;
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
 * Hex at a target above or below the Wizard: a Wizard placed from its recruit item throws 10 potions, one at a time, at
 * a NoAI blaze 10 blocks above it (straight up, and 6 and 12 blocks off to the side) and at a zombie 5 blocks below it,
 * 8 blocks off. Every throw must leave a Hex effect on the target within 20 ticks of the burst. Each throw is logged:
 * start speed, launch vector, where the potion burst (relative to the target's feet) and the effect.
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class RecruitHexAimGameTests {
	private static final String TEMPLATE = "npc_empty";
	private static final int THROWS = 10;

	@GameTest(template = TEMPLATE, timeoutTicks = 1600, batch = "hexAimUp0")
	public static void hexReachesABlazeStraightAbove(GameTestHelper helper) {
		throwsAt(helper, EntityType.BLAZE, 0, 10, "aw_hex_aim_up0", THROWS, true);
	}

	@GameTest(template = TEMPLATE, timeoutTicks = 1600, batch = "hexAimUp6")
	public static void hexReachesABlazeAbove6Off(GameTestHelper helper) {
		throwsAt(helper, EntityType.BLAZE, 6, 10, "aw_hex_aim_up6", THROWS, true);
	}

	@GameTest(template = TEMPLATE, timeoutTicks = 1600, batch = "hexAimUp12")
	public static void hexReachesABlazeAbove12Off(GameTestHelper helper) {
		throwsAt(helper, EntityType.BLAZE, 12, 10, "aw_hex_aim_up12", THROWS, true);
	}

	@GameTest(template = TEMPLATE, timeoutTicks = 1600, batch = "hexAimDown8")
	public static void hexReachesAZombieBelow8Off(GameTestHelper helper) {
		throwsAt(helper, EntityType.ZOMBIE, 8, -5, "aw_hex_aim_down8", THROWS, true);
	}

	/*
	 * The Wizard stands at x 1 (on a pillar when the target is below), the target h blocks along x and up blocks higher
	 * (a NoAI mob in the air above, or on the floor below).
	 */
	static void throwsAt(GameTestHelper helper, EntityType<? extends Mob> type, int h, int up, String name, int throwCount, boolean mustHit) {
		ServerLevel level = helper.getLevel();
		for (int x = 0; x <= h + 2; x++) {
			for (int z = 3; z <= 11; z++) {
				level.setBlock(helper.absolutePos(new BlockPos(x, 1, z)), Blocks.STONE.defaultBlockState(), 2);
			}
		}
		int wizardY = 2;
		if (up < 0) {
			for (int y = 2; y < 2 - up; y++) {
				level.setBlock(helper.absolutePos(new BlockPos(1, y, 7)), Blocks.STONE.defaultBlockState(), 2);
			}
			wizardY = 2 - up;
		}
		ServerPlayer p = net.neoforged.neoforge.common.util.FakePlayerFactory.get(level,
				new com.mojang.authlib.GameProfile(UUID.nameUUIDFromBytes(name.getBytes(java.nio.charset.StandardCharsets.UTF_8)), name));
		p.getInventory().clearContent();
		p.setGameMode(GameType.SURVIVAL);
		p.getAbilities().instabuild = false;
		Vec3 at = Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(1, wizardY, 7)));
		p.moveTo(at.x, at.y, at.z, 0, 90);
		p.setXRot(90);
		ItemStack item = CapitalRecruit.recruitItem(level, NpcRecruits.WIZARD, 1);
		p.setItemInHand(InteractionHand.MAIN_HAND, item);
		item.use(level, p, InteractionHand.MAIN_HAND);
		List<NpcCombat> wizards = level.getEntitiesOfClass(NpcCombat.class, new AABB(helper.absolutePos(new BlockPos(1, wizardY, 7))).inflate(1.5),
				n -> p.getUUID().equals(n.getOwner().getUUID()));
		check(wizards.size() == 1, "the recruit item placed " + wizards.size() + " NPCs");
		NpcCombat wizard = wizards.get(0);
		//held in place: the throws are made by the test, one at a time
		wizard.setNoAi(true);
		Mob target = type.create(level);
		check(target != null, "no target");
		Vec3 tat = Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(1 + h, up > 0 ? 2 + up : 2, 7)));
		target.moveTo(tat.x, tat.y, tat.z, 90, 0);
		target.setNoAi(true);
		target.setPersistenceRequired();
		level.addFreshEntity(target);
		RecruitPotion[] flying = new RecruitPotion[1];
		Vec3[] last = new Vec3[1];
		int[] state = {0, 0, 0, 0}; //throws made, effects, ticks flying, ticks since the burst (-1: flying)
		List<String> log = new ArrayList<>();
		String[] launch = new String[1];
		helper.onEachTick(() -> {
			if (state[0] > throwCount) {
				return;
			}
			RecruitPotion potion = flying[0];
			if (potion != null) {
				if (potion.isAlive() && state[2]++ < 200) {
					last[0] = potion.position();
					return;
				}
				boolean hexed = hexed(target);
				if (!hexed && state[3]++ < 20) {
					return;
				}
				int ticks = 0;
				for (MobEffectInstance e : target.getActiveEffects()) {
					if (e.getEffect() != MobEffects.FIRE_RESISTANCE) {
						ticks = Math.max(ticks, e.getDuration());
					}
				}
				Vec3 end = last[0];
				log.add(String.format("%d: %s burst %.2f,%.2f,%.2f %s", state[0], launch[0], end.x - target.getX(), end.y - target.getY(), end.z - target.getZ(),
						hexed ? "effect " + ticks + "t" : "NO EFFECT"));
				if (hexed) {
					state[1]++;
				}
				potion.discard();
				flying[0] = null;
				if (state[0] == throwCount) {
					state[0]++;
					AncientWarfare.LOG.info("GameTest hex aim {} h {} up {}: {} of {} took effect; throws (speed, launch vector, burst x,y,z from the target's feet) {}",
							name, h, up, state[1], throwCount, log);
					System.err.println("HEXAIM " + name + " h " + h + " up " + up + ": " + state[1] + " of " + throwCount + " " + log);
					wizard.discard();
					target.discard();
					if (!mustHit || state[1] == throwCount) {
						helper.succeed();
					} else {
						helper.fail(name + ": " + state[1] + " of " + throwCount + " throws at h " + h + " up " + up + " took effect; " + log);
					}
				}
				return;
			}
			//next throw
			target.removeAllEffects();
			target.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 20 * 120, 0, false, false));
			target.setHealth(target.getMaxHealth());
			state[0]++;
			state[2] = 0;
			state[3] = 0;
			flying[0] = HexAbility.throwAt(wizard, target, HexAbility.INACCURACY);
			Vec3 v = flying[0].getDeltaMovement();
			launch[0] = String.format("speed %.2f v %.3f,%.3f,%.3f", v.length(), v.x, v.y, v.z);
			last[0] = flying[0].position();
		});
	}

	static boolean hexed(Mob target) {
		return target.hasEffect(MobEffects.MOVEMENT_SLOWDOWN) || target.hasEffect(MobEffects.POISON) || target.hasEffect(MobEffects.WEAKNESS);
	}

	private static void check(boolean condition, String message) {
		if (!condition) {
			throw new GameTestAssertException(message);
		}
	}
}
