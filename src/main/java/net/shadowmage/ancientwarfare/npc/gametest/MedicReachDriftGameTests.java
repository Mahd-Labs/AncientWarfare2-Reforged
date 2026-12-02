package net.shadowmage.ancientwarfare.npc.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.gametest.GameTestSupport;
import net.shadowmage.ancientwarfare.npc.ai.NpcAIMedicBase;
import net.shadowmage.ancientwarfare.npc.entity.NpcBase;

/*
 * A tier 4 medic (with its AI) walks up to a hurt NoAI patient, stops inside its reach and heals it from there for
 * 10 s; then the patient is moved 1.5 blocks farther, out of reach. The medic must close in again within 40 ticks
 * and must not step aside (NpcUnjam) on the way. MEDICDRIFT lines log the medic's moves.
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class MedicReachDriftGameTests {
	private static final String OWNER = "aw_medic_drift";

	private static NpcBase spawn(GameTestHelper helper, String type, String sub, double x, double z, boolean noAi) {
		NpcBase npc = GameTestSupport.createNpcWithStarterGear(helper.getLevel(), type, sub, "");
		npc.setOwnerName(OWNER);
		npc.setFoodRemaining(6000);
		npc.setNoAi(noAi);
		Vec3 base = Vec3.atLowerCornerOf(helper.absolutePos(BlockPos.ZERO));
		npc.moveTo(base.x + x, base.y + 2, base.z + z, 0, 0);
		npc.setHomeAreaAtCurrentPosition();
		npc.setHomeSetByPlayer(true);
		helper.getLevel().addFreshEntity(npc);
		return npc;
	}

	@GameTest(template = "npc_empty", timeoutTicks = 700, batch = "medicReachDrift")
	public static void medicClosesInWhenPatientDriftsOutOfReach(GameTestHelper helper) {
		for (int x = 0; x < 16; x++) {
			for (int z = 0; z < 16; z++) {
				helper.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
			}
		}
		NpcBase medic = spawn(helper, "combat", "medic", 2.5, 8.5, false);
		medic.setTier(4);
		medic.setHealth(medic.getMaxHealth());
		NpcBase patient = spawn(helper, "worker", "miner", 10.5, 8.5, true);
		patient.setHealth(2);
		double reach = Math.sqrt(NpcAIMedicBase.touchDistanceSq(medic, patient)) + NpcAIMedicBase.extraReach(medic);
		long[] settledAt = {-1};
		long[] movedAt = {-1};
		long[] closedAt = {-1};
		int[] unjamsAtMove = {0};
		float[] healthAtMove = {0};
		double[] last = {medic.getX(), medic.getZ()};
		helper.onEachTick(() -> {
			long t = helper.getTick();
			double dist = medic.distanceTo(patient);
			double step = Math.hypot(medic.getX() - last[0], medic.getZ() - last[1]);
			last[0] = medic.getX();
			last[1] = medic.getZ();
			if (settledAt[0] < 0 && dist <= reach && t > 20) {
				settledAt[0] = t;
				AncientWarfare.LOG.info("MEDICDRIFT t={} settled at distance {} (reach {}) unjams {}", t, String.format("%.2f", dist), String.format("%.2f", reach),
						medic.getUnjamState().unjams);
			}
			if (settledAt[0] >= 0 && movedAt[0] < 0 && t >= settledAt[0] + 200) {
				healthAtMove[0] = patient.getHealth();
				patient.moveTo(patient.getX() + 1.5, patient.getY(), patient.getZ(), 0, 0);
				movedAt[0] = t;
				unjamsAtMove[0] = medic.getUnjamState().unjams;
				AncientWarfare.LOG.info("MEDICDRIFT t={} healed for 10 s (patient health {}), patient moved 1.5: distance {} unjams {} windowStart {} best {}", t,
						healthAtMove[0], String.format("%.2f", medic.distanceTo(patient)), unjamsAtMove[0], medic.getUnjamState().windowStart,
						String.format("%.2f", medic.getUnjamState().best));
			}
			if (movedAt[0] >= 0 && t > movedAt[0]) {
				long since = t - movedAt[0];
				AncientWarfare.LOG.info("MEDICDRIFT t={} +{} medic x {} step {} distance {} unjams {} stepAsideUntil {} nav {}", t, since,
						String.format("%.2f", medic.getX() - helper.absolutePos(BlockPos.ZERO).getX()), String.format("%.2f", step), String.format("%.2f", dist),
						medic.getUnjamState().unjams, medic.getUnjamState().stepAsideUntil,
						medic.getNavigation().getTargetPos() == null ? null : medic.getNavigation().getTargetPos().subtract(helper.absolutePos(BlockPos.ZERO)));
				//dist was measured before this tick's move of the patient: count from the next tick on
				if (closedAt[0] < 0 && since >= 1 && dist <= reach) {
					closedAt[0] = t;
				}
				if (since >= 60) {
					int unjams = medic.getUnjamState().unjams - unjamsAtMove[0];
					AncientWarfare.LOG.info("MEDICDRIFT END closed in after {} ticks, step-asides {}, patient health {} -> {}",
							closedAt[0] < 0 ? "never" : closedAt[0] - movedAt[0], unjams, healthAtMove[0], patient.getHealth());
					medic.discard();
					patient.discard();
					helper.assertTrue(unjams == 0, "the medic stepped aside " + unjams + " time(s) instead of closing in");
					helper.assertTrue(closedAt[0] >= 0 && closedAt[0] - movedAt[0] <= 40,
							"the medic did not close in within 40 ticks: " + (closedAt[0] < 0 ? "never" : (closedAt[0] - movedAt[0]) + " ticks"));
					helper.succeed();
				}
			}
			if (t > 300 && settledAt[0] < 0) {
				medic.discard();
				patient.discard();
				helper.fail("the medic never came within its reach " + String.format("%.2f", reach) + ": distance " + String.format("%.2f", dist));
			}
		});
	}
}
