package net.shadowmage.ancientwarfare.npc.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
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
import net.shadowmage.ancientwarfare.npc.entity.RecruitPotion;
import net.shadowmage.ancientwarfare.npc.gamedata.CapitalRecruit;
import net.shadowmage.ancientwarfare.npc.entity.NpcRecruits;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/*
 * Hex in a live world: a Wizard placed from its recruit item by its owner throws at a zombie, and the potion's effect
 * reaches the zombie before a second throw could: at 10 blocks, at 15 (beyond the witch's throw) and at 4 (Poison's
 * distance, which the undead ignore). The first potion must be seen at least the placed distance less 2 blocks from the
 * zombie, so the throw is from that distance and not after the Wizard walked in.
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class RecruitHexLiveGameTests {
	private static final String TEMPLATE = "npc_empty";

	private static void check(boolean condition, String message) {
		if (!condition) {
			throw new GameTestAssertException(message);
		}
	}

	@GameTest(template = TEMPLATE, timeoutTicks = 200, batch = "hexLive10")
	public static void placedWizardHexesAZombieAt10(GameTestHelper helper) {
		hexesAZombie(helper, 2, 12, "aw_hex_live10");
	}

	@GameTest(template = TEMPLATE, timeoutTicks = 200, batch = "hexLive15")
	public static void placedWizardHexesAZombieAt15(GameTestHelper helper) {
		hexesAZombie(helper, 0, 15, "aw_hex_live15");
	}

	@GameTest(template = TEMPLATE, timeoutTicks = 200, batch = "hexLive4")
	public static void placedWizardHexesAZombieAt4(GameTestHelper helper) {
		hexesAZombie(helper, 5, 9, "aw_hex_live4");
	}

	/* the timeout (200 ticks) ends the test before the Wizard's second throw (cooldown 240 ticks) */
	private static void hexesAZombie(GameTestHelper helper, int wizardX, int zombieX, String name) {
		for (int x = 0; x < 16; x++) {
			for (int z = 0; z < 16; z++) {
				helper.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
			}
		}
		ServerPlayer p = net.neoforged.neoforge.common.util.FakePlayerFactory.get(helper.getLevel(),
				new com.mojang.authlib.GameProfile(UUID.nameUUIDFromBytes(name.getBytes(java.nio.charset.StandardCharsets.UTF_8)), name));
		p.getInventory().clearContent();
		p.setGameMode(GameType.SURVIVAL);
		p.getAbilities().instabuild = false;
		Vec3 at = Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(wizardX, 2, 7)));
		p.moveTo(at.x, at.y, at.z, 0, 90);
		p.setXRot(90);
		ItemStack item = CapitalRecruit.recruitItem(helper.getLevel(), NpcRecruits.WIZARD, 1);
		p.setItemInHand(InteractionHand.MAIN_HAND, item);
		item.use(helper.getLevel(), p, InteractionHand.MAIN_HAND);
		List<NpcCombat> wizards = helper.getLevel().getEntitiesOfClass(NpcCombat.class, new AABB(helper.absolutePos(BlockPos.ZERO)).inflate(16),
				n -> p.getUUID().equals(n.getOwner().getUUID()));
		check(wizards.size() == 1, "the recruit item placed " + wizards.size() + " NPCs");
		NpcCombat wizard = wizards.get(0);
		Zombie zombie = EntityType.ZOMBIE.create(helper.getLevel());
		check(zombie != null, "no zombie");
		Vec3 zat = Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(zombieX, 2, 7)));
		zombie.moveTo(zat.x, zat.y, zat.z, 90, 0);
		zombie.setNoAi(true);
		zombie.setPersistenceRequired();
		zombie.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 20 * 60, 0, false, false));
		helper.getLevel().addFreshEntity(zombie);
		wizard.setTarget(zombie);
		List<String> flights = new ArrayList<>();
		int distance = zombieX - wizardX;
		//horizontal distance from the zombie of the first potion seen: the throw came from (about) the placed distance
		double[] firstThrow = {-1};
		helper.onEachTick(() -> {
			for (RecruitPotion potion : helper.getLevel().getEntitiesOfClass(RecruitPotion.class, new AABB(helper.absolutePos(BlockPos.ZERO)).inflate(24))) {
				if (firstThrow[0] < 0) {
					firstThrow[0] = Math.hypot(potion.getX() - zombie.getX(), potion.getZ() - zombie.getZ());
				}
				if (flights.size() < 40) {
					flights.add(String.format("t%d %.1f,%.1f,%.1f", helper.getTick(), potion.getX() - zombie.getX(), potion.getY() - zombie.getY(), potion.getZ() - zombie.getZ()));
				}
			}
		});
		helper.succeedWhen(() -> {
			boolean hexed = zombie.hasEffect(MobEffects.MOVEMENT_SLOWDOWN) || zombie.hasEffect(MobEffects.POISON) || zombie.hasEffect(MobEffects.WEAKNESS);
			check(firstThrow[0] < 0 || firstThrow[0] >= distance - 2, name + ": the first potion was seen " + String.format("%.1f", firstThrow[0])
					+ " blocks from the zombie, the Wizard was placed " + distance + " away: it threw from closer; potion flight " + flights);
			check(hexed, name + ": no Hex effect on the zombie; its effects " + zombie.getActiveEffects() + ", wizard at " + wizard.position().subtract(zombie.position())
					+ ", potion flight (relative to the zombie) " + flights);
			AncientWarfare.LOG.info("GameTest hex live {}: zombie effects {}, potion flight {}", name, zombie.getActiveEffects(), flights);
			wizard.discard();
			zombie.discard();
		});
	}
}
