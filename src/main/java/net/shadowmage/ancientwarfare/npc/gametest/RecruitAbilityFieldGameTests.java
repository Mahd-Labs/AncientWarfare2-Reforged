package net.shadowmage.ancientwarfare.npc.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.npc.entity.NpcCombat;
import net.shadowmage.ancientwarfare.npc.entity.NpcRecruits;
import net.shadowmage.ancientwarfare.npc.entity.SatchelCharge;
import net.shadowmage.ancientwarfare.npc.recruit.ChargeAbility;
import net.shadowmage.ancientwarfare.npc.recruit.SatchelAbility;

import java.util.ArrayList;
import java.util.List;

import static net.shadowmage.ancientwarfare.npc.gametest.RecruitThrowGameTests.check;
import static net.shadowmage.ancientwarfare.npc.gametest.RecruitThrowGameTests.clear;
import static net.shadowmage.ancientwarfare.npc.gametest.RecruitThrowGameTests.mob;
import static net.shadowmage.ancientwarfare.npc.gametest.RecruitThrowGameTests.npc;
import static net.shadowmage.ancientwarfare.npc.gametest.RecruitThrowGameTests.owner;

/*
 * Recruit abilities in a running fight: Charge with the NPC's own AI walking, and a satchel that comes down at its
 * target.
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class RecruitAbilityFieldGameTests {
	private static final String TEMPLATE = "npc_empty";

	private static boolean charging(NpcCombat npc) {
		return npc.getAttribute(Attributes.MOVEMENT_SPEED).hasModifier(ChargeAbility.SPEED_ID);
	}

	/* a Warband with its AI on and its home where it stands */
	private static NpcCombat liveWarband(GameTestHelper helper, String name, double x, double z, List<Entity> spawned) {
		NpcCombat warband = npc(helper, "soldier", NpcRecruits.WARBAND, owner(name), x, z, spawned);
		warband.setNoAi(false);
		warband.setFoodRemaining(6000);
		warband.setHomeAreaAtCurrentPosition();
		return warband;
	}

	/* a husk that stands still on the walking level, a lot of health and no armour */
	private static Mob dummy(GameTestHelper helper, double x, double z, List<Entity> spawned) {
		Mob m = mob(helper, EntityType.HUSK, x, z, spawned);
		m.getAttribute(Attributes.ARMOR).setBaseValue(0D);
		m.getAttribute(Attributes.MAX_HEALTH).setBaseValue(400D);
		m.setHealth(400F);
		return m;
	}

	/* the Warband's own AI walks at a target 11 blocks away; Charge fires during that walk, it gets closer, and its first hit is x1.30 and pushes */
	@GameTest(template = TEMPLATE, timeoutTicks = 400, batch = "chargeField")
	public static void chargeSpeedsTheWalkAndTheFirstHit(GameTestHelper helper) {
		List<Entity> spawned = new ArrayList<>();
		NpcCombat warband = liveWarband(helper, "f_charge", 1.5, 7.5, spawned);
		Mob target = dummy(helper, 12.5, 7.5, spawned);
		target.setNoAi(false); //a mob without AI is never moved by a push
		target.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0D); //it stays put by itself
		warband.setTarget(target);
		int[] walking = {0};
		double[] startDistance = {-1D};
		float[] lastHealth = {target.getHealth()};
		double[] firstLoss = {-1D};
		double[] secondLoss = {-1D};
		Vec3[] atHit = {null};
		long[] hitTick = {-1};
		double[] pushed = {-1D};
		helper.onEachTick(() -> {
			if (ChargeAbility.walksTo(warband, target)) {
				walking[0]++;
			}
			if (startDistance[0] < 0 && charging(warband)) {
				startDistance[0] = warband.distanceTo(target);
			}
			if (firstLoss[0] > 0 && secondLoss[0] < 0 && target.getHealth() < lastHealth[0]) {
				secondLoss[0] = lastHealth[0] - target.getHealth();
				check(!warband.hasEffect(net.minecraft.world.effect.MobEffects.DAMAGE_BOOST), "scene fault: the Warband had Strength at the second hit (a commander nearby?)");
			}
			if (firstLoss[0] < 0 && target.getHealth() < lastHealth[0]) {
				firstLoss[0] = lastHealth[0] - target.getHealth();
				check(!warband.hasEffect(net.minecraft.world.effect.MobEffects.DAMAGE_BOOST), "scene fault: the Warband had Strength at the first hit (a commander nearby?)");
				atHit[0] = target.position();
				hitTick[0] = helper.getTick();
				check(startDistance[0] > 0, "hit before any charge (loss " + firstLoss[0] + ", ticks walking to it on a full path " + walking[0] + ")");
			}
			lastHealth[0] = target.getHealth();
		});
		helper.succeedWhen(() -> {
			check(startDistance[0] > 0, "no charge: target " + warband.getTarget() + ", distance " + warband.distanceTo(target) + ", ticks walking on a full path " + walking[0]
					+ ", walking " + !warband.getNavigation().isDone() + ", cooldown " + warband.recruitAbilityState().cooldown);
			check(firstLoss[0] > 0, "no hit yet; distance " + warband.distanceTo(target) + " (charge started at " + startDistance[0] + ")");
			if (pushed[0] < 0) {
				check(helper.getTick() >= hitTick[0] + 3, "waiting for the push");
				pushed[0] = target.position().subtract(atHit[0]).horizontalDistance();
			}
			check(secondLoss[0] > 0, "no second hit yet");
			check(Math.abs(firstLoss[0] - secondLoss[0] * 1.3D) < 0.05D, "first hit " + firstLoss[0] + ", second " + secondLoss[0] + ", x1.30 = " + secondLoss[0] * 1.3D);
			check(pushed[0] > 0.3D, "the first hit pushed the target only " + pushed[0]);
			clear(spawned);
		});
	}

	/* a Warband that stands (its AI makes no walk) never charges; walking to the same target, it does */
	@GameTest(template = TEMPLATE)
	public static void noChargeWhileStanding(GameTestHelper helper) {
		List<Entity> spawned = new ArrayList<>();
		NpcCombat warband = npc(helper, "soldier", NpcRecruits.WARBAND, owner("f_stand"), 1.5, 7.5, spawned);
		Mob target = dummy(helper, 9.5, 7.5, spawned);
		warband.setTarget(target);
		warband.setOnGround(true);
		warband.getNavigation().stop();
		check(warband.recruitAbilityGoal().ready() == null, "Charge fires while the Warband stands still");
		check(warband.getNavigation().moveTo(target, 1.0D), "no path to the target");
		warband.setOnGround(true);
		check(warband.recruitAbilityGoal().ready() == ChargeAbility.INSTANCE, "Charge does not fire while walking to the target");
		clear(spawned);
		helper.succeed();
	}

	/* a target shut in a hollow glass box: the Warband has no full path, so no Charge ever fires */
	@GameTest(template = TEMPLATE, timeoutTicks = 200)
	public static void noChargeAtABoxedTarget(GameTestHelper helper) {
		List<Entity> spawned = new ArrayList<>();
		for (int x = 10; x <= 12; x++) {
			for (int z = 6; z <= 8; z++) {
				for (int y = 0; y <= 3; y++) {
					if (x != 11 || z != 7 || y == 3) {
						helper.setBlock(new BlockPos(x, y, z), Blocks.GLASS);
					}
				}
			}
		}
		NpcCombat warband = liveWarband(helper, "f_box", 1.5, 7.5, spawned);
		Mob target = dummy(helper, 11.5, 7.5, spawned);
		warband.setTarget(target);
		helper.onEachTick(() -> {
			if (warband.getTarget() == null && target.isAlive()) {
				warband.setTarget(target); //keep the fight on: the test is about Charge, not about giving up
			}
			check(!charging(warband) && warband.recruitAbilityState().cooldown == 0, "Charge fired at a boxed target; path "
					+ (warband.getNavigation().getPath() == null ? "none" : warband.getNavigation().getPath().getEndNode().asBlockPos()
					+ " reached " + warband.getNavigation().getPath().canReach()));
		});
		helper.runAfterDelay(160, () -> {
			clear(spawned);
			helper.succeed();
		});
	}

	/* thrown three times each at 6, 10 and 15 blocks over flat ground at a small mob, the satchel comes to rest within 2 blocks of the target */
	@GameTest(template = TEMPLATE, timeoutTicks = 400)
	public static void satchelLandsAtTheTarget(GameTestHelper helper) {
		List<Entity> spawned = new ArrayList<>();
		NpcCombat sapper = npc(helper, "soldier", NpcRecruits.SAPPER, owner("f_satchel"), 1.5, 1.5, spawned);
		double[] distances = {6D, 6D, 6D, 10D, 10D, 10D, 15D, 15D, 15D};
		List<String> results = new ArrayList<>();
		int[] index = {0};
		SatchelCharge[] flying = {null};
		Mob[] target = {null};
		int[] waited = {0};
		helper.onEachTick(() -> {
			if (index[0] >= distances.length) {
				return;
			}
			if (flying[0] == null) {
				double side = distances[index[0]] / Math.sqrt(2D);
				target[0] = mob(helper, EntityType.ENDERMITE, 1.5 + side, 1.5 + side, spawned); //small: a throw that misses is not caught by the body
				SatchelAbility.INSTANCE.use(sapper, target[0]);
				List<SatchelCharge> thrown = helper.getLevel().getEntitiesOfClass(SatchelCharge.class, sapper.getBoundingBox().inflate(3D));
				check(thrown.size() == 1, "thrown satchels " + thrown.size());
				flying[0] = thrown.get(0);
				waited[0] = 0;
				return;
			}
			if (flying[0].isLying()) {
				double off = flying[0].position().subtract(target[0].position()).horizontalDistance();
				results.add(distances[index[0]] + ": " + String.format(java.util.Locale.ROOT, "%.2f", off));
				check(off <= 2D, "at " + distances[index[0]] + " blocks the satchel lies " + off + " from the target (" + results + ")");
				flying[0].discard();
				target[0].discard();
				flying[0] = null;
				index[0]++;
				return;
			}
			check(++waited[0] < 60, "the satchel thrown at " + distances[index[0]] + " blocks is still flying at " + flying[0].position());
		});
		helper.succeedWhen(() -> {
			check(index[0] >= distances.length, "throws done " + results);
			clear(spawned);
		});
	}
}
