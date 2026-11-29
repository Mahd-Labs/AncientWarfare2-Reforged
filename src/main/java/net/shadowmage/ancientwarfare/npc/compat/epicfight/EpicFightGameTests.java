package net.shadowmage.ancientwarfare.npc.compat.epicfight;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.npc.ai.NpcAIAttackMeleeLongRange;
import net.shadowmage.ancientwarfare.npc.ai.owned.NpcAIPlayerOwnedAttackRanged;
import net.shadowmage.ancientwarfare.npc.config.AWNPCStatics;
import net.shadowmage.ancientwarfare.npc.entity.NpcBase;
import net.shadowmage.ancientwarfare.npc.entity.NpcCombat;
import net.shadowmage.ancientwarfare.npc.init.AWNPCEntities;
import net.shadowmage.ancientwarfare.npc.init.AWNPCItems;
import net.shadowmage.ancientwarfare.npc.orders.CombatOrder;
import yesman.epicfight.world.capabilities.EpicFightCapabilities;
import yesman.epicfight.world.entity.ai.goal.AnimatedAttackGoal;
import yesman.epicfight.world.entity.ai.goal.TargetChasingGoal;

/*
 * Headless checks of the optional Epic Fight compat. Registered by EpicFightCompat only when Epic Fight is installed
 * (RegisterGameTestsEvent), so the normal battery without Epic Fight does not contain them. Run with
 * ./gradlew runGameTestServer -Pwith_epicfight=true. They switch the compat on (or off) themselves.
 */
@PrefixGameTestTemplate(false)
public class EpicFightGameTests {
	private static final String TEMPLATE = "npc_empty";

	private static void require(boolean condition, String message) {
		if (!condition) {
			throw new GameTestAssertException(message);
		}
	}

	private static void floor(GameTestHelper helper) {
		for (int x = 0; x < 16; x++) {
			for (int z = 0; z < 16; z++) {
				helper.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
				helper.setBlock(new BlockPos(x, 6, z), Blocks.STONE); //roof: no sunlight on zombies
			}
		}
	}

	private static <T extends Entity> T place(GameTestHelper helper, T entity, int x, int z) {
		Vec3 pos = Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(x, 2, z)));
		entity.moveTo(pos.x, pos.y, pos.z, 0, 0);
		helper.getLevel().addFreshEntity(entity);
		return entity;
	}

	/*
	 * key = the npc_combat_animations value while the NPC is created and joins the level (the patch is chosen then);
	 * the value found is put back afterwards, also when something fails
	 */
	private static <T extends NpcBase> T npc(GameTestHelper helper, boolean key, String type, String subType, String faction, int x, int z, ItemStack mainHand) {
		boolean found = EpicFightCompat.enabled;
		EpicFightCompat.enabled = key;
		try {
			NpcBase npc = net.shadowmage.ancientwarfare.gametest.GameTestSupport.createNpcWithStarterGear(helper.getLevel(), type, subType, faction);
			require(npc != null, "could not create " + type);
			if (faction.isEmpty()) {
				npc.setOwnerName("AwTestOwner");
				npc.setFoodRemaining(6000);
			}
			if (!mainHand.isEmpty()) {
				npc.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND, mainHand);
			}
			@SuppressWarnings("unchecked") T t = (T) place(helper, npc, x, z);
			//a new NPC gets its home (and with it our attack leash) when it is first saved; set it now as that save would
			t.setHomeAreaAtCurrentPosition();
			return t;
		}
		finally {
			EpicFightCompat.enabled = found;
		}
	}

	private static boolean hasGoal(NpcBase npc, Class<? extends Goal> type) {
		return npc.goalSelector.getAvailableGoals().stream().anyMatch(g -> type.isInstance(g.getGoal()));
	}

	private static boolean patched(NpcBase npc) {
		return EpicFightCapabilities.getEntityPatch(npc, EpicFightNpcPatch.class) != null;
	}

	/* a patched owned soldier: Epic Fight swings (no Epic Fight chase goal), our melee goal stays, per-hit experience */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 600)
	public static void epicFightSoldierSwingsAndGainsExperience(GameTestHelper helper) {
		floor(helper);
		NpcCombat soldier = npc(helper, true, "combat", "soldier", "", 4, 7, new ItemStack(Items.IRON_SWORD));
		Zombie zombie = place(helper, EntityType.ZOMBIE.create(helper.getLevel()), 10, 7);
		zombie.setNoAi(true);
		helper.runAfterDelay(2, () -> {
			require(patched(soldier), "the soldier has the Epic Fight patch");
			require(hasGoal(soldier, AnimatedAttackGoal.class), "Epic Fight's attack goal is added");
			require(!hasGoal(soldier, TargetChasingGoal.class), "Epic Fight's chase goal is not added");
			require(hasGoal(soldier, NpcAIAttackMeleeLongRange.class), "our melee goal (chase, leash) stays");
			require(soldier.hasExternalMeleeSwing(), "our melee goal leaves the swing at its target to Epic Fight");
		});
		helper.succeedWhen(() -> {
			require(zombie.isAlive() && zombie.getHealth() < zombie.getMaxHealth(), "the zombie was hit and is still alive, health " + zombie.getHealth()
					+ "; target " + soldier.getTarget() + ", distance " + soldier.distanceTo(zombie));
			require(soldier.getLevelingStats().getExperience() >= AWNPCStatics.npcXpFromAttack || soldier.getLevelingStats().getLevel() > 0, "at least one swing's experience: " + soldier.getLevelingStats().getExperience());
		});
	}

	/*
	 * a patched NPC whose attacker is not its target (only getLastHurtByMob set; Epic Fight
	 * swings only at Mob.getTarget) fights back with our own swing. A pig no target goal picks stands in for the attacker.
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 600)
	public static void epicFightSoldierFightsBackAtAttackerThatIsNotItsTarget(GameTestHelper helper) {
		floor(helper);
		String faction = net.shadowmage.ancientwarfare.npc.registry.FactionRegistry.getFactionNames().iterator().next();
		NpcBase soldier = npc(helper, true, "faction.soldier", "", faction, 4, 7, new ItemStack(Items.IRON_SWORD));
		net.minecraft.world.entity.animal.Pig pig = place(helper, EntityType.PIG.create(helper.getLevel()), 7, 7);
		pig.setNoAi(true);
		for (int t = 1; t < 600; t += 20) {
			helper.runAfterDelay(t, () -> {
				if (soldier.getTarget() == null) {
					soldier.setLastHurtByMob(pig); //renewed: the vanilla memory of the attacker lasts 100 ticks
				}
			});
		}
		helper.succeedWhen(() -> {
			require(patched(soldier) && soldier.hasExternalMeleeSwing(), "the faction soldier is patched");
			require(soldier.getTarget() == null || soldier.getTarget() != pig, "the pig is not its target, so Epic Fight does not swing at it (target " + soldier.getTarget() + ")");
			require(pig.getHealth() < pig.getMaxHealth() || !pig.isAlive(), "the attacker was hit back, pig health " + pig.getHealth() + ", distance " + soldier.distanceTo(pig));
		});
	}

	/* a patched owned soldier still follows its combat order (patrol) */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 800)
	public static void epicFightSoldierStillPatrols(GameTestHelper helper) {
		floor(helper);
		NpcCombat soldier = npc(helper, true, "combat", "soldier", "", 2, 2, new ItemStack(Items.IRON_SWORD));
		BlockPos far = helper.absolutePos(new BlockPos(12, 2, 12));
		ItemStack orders = new ItemStack(AWNPCItems.COMBAT_ORDER.get());
		CombatOrder order = CombatOrder.getCombatOrder(orders);
		order.addPatrolPoint(helper.getLevel(), far);
		order.addPatrolPoint(helper.getLevel(), helper.absolutePos(new BlockPos(2, 2, 2)));
		order.write(orders);
		soldier.setItemStackToSlot(NpcBase.ORDER_SLOT, orders);
		helper.succeedWhen(() -> {
			require(patched(soldier) && hasGoal(soldier, AnimatedAttackGoal.class), "the soldier is patched");
			require(soldier.getDistanceSq(far) < 9, "the patched soldier reaches the far patrol point, distance^2 " + soldier.getDistanceSq(far));
		});
	}

	/* bows, siege engineers and the faction archer type are left to our own AI */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 100)
	public static void epicFightLeavesArchersAndSiegeEngineers(GameTestHelper helper) {
		floor(helper);
		NpcCombat archer = npc(helper, true, "combat", "archer", "", 3, 3, new ItemStack(Items.BOW));
		NpcBase engineer = npc(helper, true, "siege_engineer", "", "", 6, 3, ItemStack.EMPTY);
		String faction = net.shadowmage.ancientwarfare.npc.registry.FactionRegistry.getFactionNames().iterator().next();
		NpcBase factionArcher = npc(helper, true, "faction.archer", "", faction, 9, 3, new ItemStack(Items.BOW));
		helper.runAfterDelay(2, () -> {
			require(!hasGoal(archer, AnimatedAttackGoal.class) && hasGoal(archer, NpcAIPlayerOwnedAttackRanged.class), "the owned archer keeps our ranged goal and gets no Epic Fight attack");
			require(!archer.hasExternalMeleeSwing(), "the archer's own goals swing");
			require(!patched(engineer) && !hasGoal(engineer, AnimatedAttackGoal.class), "the siege engineer is not patched");
			require(!patched(factionArcher) && !hasGoal(factionArcher, AnimatedAttackGoal.class), "the faction archer is not patched");
			helper.succeed();
		});
	}

	/* key off: no patch, our NPC as without the compat; and the tests leave the key as they found it */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 100)
	public static void epicFightKeyOffLeavesNpcsAlone(GameTestHelper helper) {
		floor(helper);
		boolean found = EpicFightCompat.enabled;
		NpcCombat soldier = npc(helper, false, "combat", "soldier", "", 3, 3, new ItemStack(Items.IRON_SWORD));
		require(EpicFightCompat.enabled == found, "the key is restored after creating an NPC");
		helper.runAfterDelay(2, () -> {
			require(!patched(soldier), "no Epic Fight patch with the key off");
			require(!hasGoal(soldier, AnimatedAttackGoal.class) && !soldier.hasExternalMeleeSwing(), "no Epic Fight goal, our own swing");
			helper.succeed();
		});
	}
}
