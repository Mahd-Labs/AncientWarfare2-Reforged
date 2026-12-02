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
import net.shadowmage.ancientwarfare.npc.config.AWNPCStatics;
import net.shadowmage.ancientwarfare.npc.entity.NpcBase;

/*
 * Medic reach by tier (improvements.medic_heal_scales): it heals its one patient from the touch distance plus 1 block
 * per tier above the first, with the patient in sight; the amount grows with the level only. Medic and patient are
 * NoAI and the medic's heal goal is driven directly (updateTask 100 times = 100 ticks of standing still), so neither moves.
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class MedicTierReachGameTests {
	private static final String OWNER = "aw_medic_reach";
	private static final double GAP = 3.0;

	private record Scene(NpcBase medic, NpcBase patient, NpcAIMedicBase<?> goal) {
		void discard() {
			medic.discard();
			patient.discard();
		}
	}

	private static NpcBase spawn(GameTestHelper helper, String type, String sub, double x, double z) {
		NpcBase npc = GameTestSupport.createNpcWithStarterGear(helper.getLevel(), type, sub, "");
		npc.setOwnerName(OWNER);
		npc.setFoodRemaining(6000);
		npc.setNoAi(true);
		Vec3 base = Vec3.atLowerCornerOf(helper.absolutePos(BlockPos.ZERO));
		npc.moveTo(base.x + x, base.y + 2, base.z + z, 0, 0);
		npc.setHomeAreaAtCurrentPosition();
		npc.setHomeSetByPlayer(true);
		helper.getLevel().addFreshEntity(npc);
		return npc;
	}

	private static Scene scene(GameTestHelper helper, int tier, int level, boolean wall) {
		for (int x = 0; x < 16; x++) {
			for (int z = 0; z < 16; z++) {
				helper.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
			}
		}
		if (wall) {
			for (int z = 5; z <= 11; z++) {
				for (int y = 2; y <= 5; y++) {
					helper.setBlock(new BlockPos(6, y, z), Blocks.STONE);
				}
			}
		}
		NpcBase medic = spawn(helper, "combat", "medic", 4.5, 8.5);
		medic.setTier(tier);
		medic.getLevelingStats().setLevel(level);
		//a higher tier or level raises the medic's max health: top it up, or it is its own worst wounded patient
		medic.setHealth(medic.getMaxHealth());
		NpcBase patient = spawn(helper, "worker", "miner", 4.5 + GAP, 8.5);
		patient.setHealth(patient.getMaxHealth() - 8);
		NpcAIMedicBase<?> goal = medic.goalSelector.getAvailableGoals().stream().map(g -> g.getGoal())
				.filter(g -> g instanceof NpcAIMedicBase<?>).map(g -> (NpcAIMedicBase<?>) g).findFirst().orElseThrow();
		return new Scene(medic, patient, goal);
	}

	/* health the patient gained in 100 ticks of the medic standing where it is */
	private static float healIn100Ticks(GameTestHelper helper, Scene s) {
		helper.assertTrue(s.goal().canUse(), "the medic does not pick the hurt patient");
		float before = s.patient().getHealth();
		for (int i = 0; i < 100; i++) {
			s.goal().updateTask();
		}
		return s.patient().getHealth() - before;
	}

	/* whole heals of exactly perTry in the gain; -1 when the gain is not a whole number of them */
	private static int heals(float gained, float perTry) {
		float n = gained / perTry;
		return Math.abs(n - Math.round(n)) < 1e-3 ? Math.round(n) : -1;
	}

	private static void log(String label, Scene s, float gained) {
		double touch = Math.sqrt(NpcAIMedicBase.touchDistanceSq(s.medic(), s.patient()));
		AncientWarfare.LOG.info("MEDICREACH {} tier {} level {} distance {} touch {} reach {} sight {} healed {} perTry {}", label, s.medic().getTier(),
				s.medic().getLevelingStats().getEffectiveLevel(), String.format("%.2f", s.medic().distanceTo(s.patient())), String.format("%.2f", touch),
				String.format("%.2f", touch + NpcAIMedicBase.extraReach(s.medic())), s.medic().hasLineOfSight(s.patient()), gained, NpcAIMedicBase.healPerTry(s.medic()));
	}

	@GameTest(template = "npc_empty", batch = "medicTierReach")
	public static void tierOneDoesNotHealThreeBlocksOff(GameTestHelper helper) {
		Scene s = scene(helper, 1, 0, false);
		float gained = healIn100Ticks(helper, s);
		log("tier1", s, gained);
		s.discard();
		helper.assertTrue(gained == 0, "tier 1 healed a patient " + GAP + " blocks off: +" + gained);
		helper.succeed();
	}

	@GameTest(template = "npc_empty", batch = "medicTierReach")
	public static void tierFourHealsThreeBlocksOffAtLevelAmount(GameTestHelper helper) {
		Scene s = scene(helper, 4, 0, false);
		float gained = healIn100Ticks(helper, s);
		log("tier4", s, gained);
		s.discard();
		//one heal every 21 ticks: 4 or 5 in 100, exactly 0.5 each at level 0 (the tier adds no amount)
		helper.assertTrue(heals(gained, 0.5f) >= 4, "tier 4 level 0 at " + GAP + " blocks: expected 4 or more heals of 0.5, got +" + gained);
		helper.succeed();
	}

	@GameTest(template = "npc_empty", batch = "medicTierReach")
	public static void tierFourDoesNotHealThroughAWall(GameTestHelper helper) {
		Scene s = scene(helper, 4, 0, true);
		float gained = healIn100Ticks(helper, s);
		log("tier4wall", s, gained);
		s.discard();
		helper.assertTrue(gained == 0, "tier 4 healed through a wall: +" + gained);
		helper.succeed();
	}

	/* the amount: 0.5 x (1 + level x npc_level_damage_multiplier), the tier step left out */
	@GameTest(template = "npc_empty", batch = "medicTierReach")
	public static void amountGrowsWithLevelNotTier(GameTestHelper helper) {
		Scene s = scene(helper, 1, 10, false);
		int level = s.medic().getLevelingStats().getEffectiveLevel();
		float t1l10 = NpcAIMedicBase.healPerTry(s.medic());
		s.medic().getLevelingStats().setLevel(0);
		s.medic().setTier(4);
		s.medic().setHealth(s.medic().getMaxHealth());
		int level4 = s.medic().getLevelingStats().getEffectiveLevel();
		float t4l0 = NpcAIMedicBase.healPerTry(s.medic());
		AncientWarfare.LOG.info("MEDICREACH amount tier1 level {} -> {}, tier4 effective level {} -> {}", level, t1l10, level4, t4l0);
		s.discard();
		double expected1 = 0.5 * (1 + level * AWNPCStatics.npcLevelDamageMultiplier);
		double expected4 = 0.5 * (1 + level4 * AWNPCStatics.npcLevelDamageMultiplier);
		helper.assertTrue(level == 10, "tier 1 effective level " + level);
		helper.assertTrue(Math.abs(t1l10 - expected1) < 1e-4, "tier 1 level 10 heals " + t1l10 + ", expected " + expected1);
		helper.assertTrue(Math.abs(t4l0 - expected4) < 1e-4, "tier 4 effective level " + level4 + " heals " + t4l0 + ", expected " + expected4);
		helper.succeed();
	}

	/* switch off: touch only and 0.5, as in the original (set, act and restore inside this one call) */
	@GameTest(template = "npc_empty", batch = "medicTierReachOff")
	public static void switchOffTouchOnlyAndHalf(GameTestHelper helper) {
		Scene s = scene(helper, 4, 10, false);
		boolean saved = AWNPCStatics.improvedMedicHealScales;
		float gained;
		float perTry;
		double extra;
		try {
			AWNPCStatics.improvedMedicHealScales = false;
			gained = healIn100Ticks(helper, s);
			perTry = NpcAIMedicBase.healPerTry(s.medic());
			extra = NpcAIMedicBase.extraReach(s.medic());
			//moved next to the patient: inside the touch distance it heals 0.5 a time
			s.medic().moveTo(s.patient().getX() - 1.0, s.patient().getY(), s.patient().getZ(), 0, 0);
			float before = s.patient().getHealth();
			for (int i = 0; i < 100; i++) {
				s.goal().updateTask();
			}
			float touchGained = s.patient().getHealth() - before;
			log("off", s, touchGained);
			helper.assertTrue(heals(touchGained, 0.5f) >= 4, "switch off, touching: expected 4 or more heals of 0.5, got +" + touchGained);
		}
		finally {
			AWNPCStatics.improvedMedicHealScales = saved;
			s.discard();
		}
		helper.assertTrue(gained == 0, "switch off: tier 4 healed " + GAP + " blocks off: +" + gained);
		helper.assertTrue(perTry == 0.5f && extra == 0, "switch off: perTry " + perTry + " extra reach " + extra);
		helper.succeed();
	}

	/* faction priests keep touch only: the priest goal's reach is 0 whatever the tier */
	@GameTest(template = "npc_empty", batch = "medicTierReach")
	public static void factionPriestTouchOnly(GameTestHelper helper) {
		for (int x = 0; x < 16; x++) {
			for (int z = 0; z < 16; z++) {
				helper.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
			}
		}
		NpcBase priest = (NpcBase) net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE
				.get(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(AncientWarfare.MOD_ID, "faction_priest")).create(helper.getLevel());
		boolean found = priest.goalSelector.getAvailableGoals().stream()
				.anyMatch(g -> g.getGoal() instanceof net.shadowmage.ancientwarfare.npc.ai.faction.NpcAIFactionPriest);
		priest.setTier(4);
		double extra = -1;
		try {
			java.lang.reflect.Method m = NpcAIMedicBase.class.getDeclaredMethod("extraReach");
			m.setAccessible(true);
			for (var g : priest.goalSelector.getAvailableGoals()) {
				if (g.getGoal() instanceof net.shadowmage.ancientwarfare.npc.ai.faction.NpcAIFactionPriest p) {
					extra = (double) m.invoke(p);
				}
			}
		}
		catch (ReflectiveOperationException e) {
			throw new IllegalStateException(e);
		}
		priest.discard();
		helper.assertTrue(found, "no faction priest heal goal on " + priest.getClass().getSimpleName());
		helper.assertTrue(extra == 0, "faction priest extra reach " + extra);
		helper.succeed();
	}
}
