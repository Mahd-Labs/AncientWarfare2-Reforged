package net.shadowmage.ancientwarfare.npc.gametest;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.core.owner.Owner;
import net.shadowmage.ancientwarfare.gametest.GameTestSupport;
import net.shadowmage.ancientwarfare.npc.entity.NpcBase;
import net.shadowmage.ancientwarfare.npc.entity.NpcCombat;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/* A melee soldier lets go of a flying target it cannot reach, and still takes and hits one that comes within reach */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class UnreachableTargetGameTests {
	private static void check(boolean condition, String message) {
		if (!condition) {
			throw new GameTestAssertException(message);
		}
	}

	private static NpcCombat soldier(GameTestHelper helper, String name, List<Entity> spawned) {
		NpcBase made = GameTestSupport.createNpcWithStarterGear(helper.getLevel(), "combat", "soldier", "");
		if (!(made instanceof NpcCombat npc)) {
			throw new GameTestAssertException("could not create a soldier");
		}
		npc.setOwner(Owner.of(UUID.nameUUIDFromBytes(("unreachable_" + name).getBytes(StandardCharsets.UTF_8)), "ur_" + name));
		npc.setNoAi(false);
		npc.setFoodRemaining(6000);
		Vec3 at = helper.absoluteVec(new Vec3(7.5, 0, 7.5));
		npc.moveTo(at.x, at.y, at.z, 0F, 0F);
		helper.getLevel().addFreshEntity(npc);
		npc.setHomeAreaAtCurrentPosition();
		spawned.add(npc);
		return npc;
	}

	/* a blaze (a flying hostile on the built-in list) that hangs still (no AI), dy above the soldier's feet and 1 block to the side, with a lot of health */
	private static Mob flier(GameTestHelper helper, double dy, List<Entity> spawned) {
		Mob p = EntityType.BLAZE.create(helper.getLevel());
		p.setNoAi(true);
		p.getAttribute(Attributes.MAX_HEALTH).setBaseValue(200D);
		p.setHealth(200F);
		p.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 20 * 60));
		Vec3 at = helper.absoluteVec(new Vec3(8.5, dy, 7.5));
		p.moveTo(at.x, at.y, at.z, 0F, 0F);
		helper.getLevel().addFreshEntity(p);
		spawned.add(p);
		return p;
	}

	/* a flying mob 10 above: the soldier takes it, lets go of it within 8 s and does not take it again */
	@GameTest(template = "npc_empty", timeoutTicks = 360, batch = "unreachableTarget")
	public static void soldierDropsAFlyingMobOverhead(GameTestHelper helper) {
		List<Entity> spawned = new ArrayList<>();
		NpcCombat soldier = soldier(helper, "high", spawned);
		Mob phantom = flier(helper, 10, spawned);
		long[] taken = {-1};
		long[] dropped = {-1};
		boolean[] retaken = {false};
		helper.onEachTick(() -> {
			long t = helper.getTick();
			if (soldier.getTarget() == phantom) {
				if (taken[0] < 0) {
					taken[0] = t;
				} else if (dropped[0] >= 0) {
					retaken[0] = true;
				}
			} else if (taken[0] >= 0 && dropped[0] < 0) {
				dropped[0] = t;
			}
		});
		helper.succeedWhen(() -> {
			check(taken[0] >= 0, "the soldier never took the blaze 10 above as its target (follow range "
					+ soldier.getAttributeValue(Attributes.FOLLOW_RANGE) + ")");
			check(dropped[0] >= 0 || helper.getTick() - taken[0] <= 160, "the soldier still targets the blaze 10 above "
					+ (helper.getTick() - taken[0]) + " ticks after taking it; blaze health " + phantom.getHealth());
			check(dropped[0] >= 0, "waiting for the soldier to let go");
			check(dropped[0] - taken[0] <= 160, "let go only after " + (dropped[0] - taken[0]) + " ticks");
			check(!retaken[0], "the soldier took the same blaze again within 10 s");
			check(helper.getTick() >= dropped[0] + 60, "watching for a re-take");
			check(soldier.getTarget() == null, "the soldier has a target again: " + soldier.getTarget());
			for (Entity e : spawned) {
				e.discard();
			}
		});
	}

	/* a flying mob 2 above, within reach: the soldier takes it and hits it */
	@GameTest(template = "npc_empty", timeoutTicks = 300, batch = "unreachableTargetLow")
	public static void soldierHitsAFlyingMobWithinReach(GameTestHelper helper) {
		List<Entity> spawned = new ArrayList<>();
		NpcCombat soldier = soldier(helper, "low", spawned);
		Mob phantom = flier(helper, 2, spawned);
		helper.succeedWhen(() -> {
			check(soldier.getTarget() == phantom || phantom.getHealth() < 200F, "the soldier has not taken the blaze 2 above; target " + soldier.getTarget());
			check(phantom.getHealth() < 200F, "the soldier has not hit the blaze 2 above yet");
			for (Entity e : spawned) {
				e.discard();
			}
		});
	}

	/* a flying mob 10 above for 40 s: the soldier takes it once, lets go and never takes it again while it stays up there */
	@GameTest(template = "npc_empty", timeoutTicks = 900, batch = "unreachableTargetOnce")
	public static void soldierTakesAFlyingMobOverheadOnceOnly(GameTestHelper helper) {
		List<Entity> spawned = new ArrayList<>();
		NpcCombat soldier = soldier(helper, "once", spawned);
		Mob blaze = flier(helper, 10, spawned);
		int[] takes = {0};
		boolean[] held = {false};
		helper.onEachTick(() -> {
			boolean now = soldier.getTarget() == blaze;
			if (now && !held[0]) {
				takes[0]++;
			}
			held[0] = now;
		});
		helper.succeedWhen(() -> {
			check(takes[0] <= 1, "the soldier took the blaze 10 above " + takes[0] + " times by tick " + helper.getTick());
			check(helper.getTick() >= 800, "watching for 40 s");
			check(takes[0] == 1, "the soldier never took the blaze 10 above");
			check(soldier.getTarget() == null, "the soldier still holds the blaze after 40 s");
			for (Entity e : spawned) {
				e.discard();
			}
		});
	}

	/* a flying mob 10 above that the owner ordered the soldier to attack is never let go as unreachable */
	@GameTest(template = "npc_empty", timeoutTicks = 400, batch = "unreachableTargetOrdered")
	public static void orderedFlyingTargetIsKept(GameTestHelper helper) {
		List<Entity> spawned = new ArrayList<>();
		NpcCombat soldier = soldier(helper, "ordered", spawned);
		Mob blaze = flier(helper, 10, spawned);
		soldier.handlePlayerCommand(new net.shadowmage.ancientwarfare.npc.npc_command.NpcCommand.Command(
				net.shadowmage.ancientwarfare.npc.npc_command.NpcCommand.CommandType.ATTACK, blaze.getId()));
		check(soldier.getTarget() == blaze && soldier.isOrderedTarget(blaze), "the attack order did not set the blaze as the ordered target: " + soldier.getTarget());
		boolean[] lost = {false};
		helper.onEachTick(() -> {
			if (soldier.getTarget() != blaze) {
				lost[0] = true;
			}
		});
		helper.succeedWhen(() -> {
			check(!lost[0], "the soldier let go of the ordered blaze 10 above at tick " + helper.getTick());
			check(helper.getTick() >= 300, "watching for 15 s");
			for (Entity e : spawned) {
				e.discard();
			}
		});
	}

	/* a phantom that hangs still (no AI) 10 above the recruit's feet, 1 block to the side; it doesn't burn and has a lot of health */
	private static Mob phantomOverhead(GameTestHelper helper, List<Entity> spawned) {
		Mob p = EntityType.PHANTOM.create(helper.getLevel());
		p.setNoAi(true);
		p.getAttribute(Attributes.MAX_HEALTH).setBaseValue(200D);
		p.setHealth(200F);
		p.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 20 * 120));
		Vec3 at = helper.absoluteVec(new Vec3(8.5, 10, 7.5));
		p.moveTo(at.x, at.y, at.z, 0F, 0F);
		helper.getLevel().addFreshEntity(p);
		spawned.add(p);
		return p;
	}

	private static NpcCombat recruit(GameTestHelper helper, String subType, String kind, String name, List<Entity> spawned) {
		NpcCombat npc = RecruitThrowGameTests.npc(helper, subType, kind, RecruitThrowGameTests.owner(name), 7.5, 7.5, spawned);
		npc.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND, net.minecraft.world.item.ItemStack.EMPTY); //recruits carry no gear
		npc.setNoAi(false);
		npc.setFoodRemaining(6000);
		npc.setHomeAreaAtCurrentPosition();
		return npc;
	}

	/* a bare-handed Wizard under a phantom 10 above keeps it as its target for 40 s and throws Hex at it more than once */
	@GameTest(template = "npc_empty", timeoutTicks = 900, batch = "unreachableTargetWizard")
	public static void wizardKeepsAPhantomItsHexReaches(GameTestHelper helper) {
		List<Entity> spawned = new ArrayList<>();
		NpcCombat wizard = recruit(helper, "archer", net.shadowmage.ancientwarfare.npc.entity.NpcRecruits.WIZARD, "ut_wizard", spawned);
		Mob phantom = phantomOverhead(helper, spawned);
		long[] taken = {-1};
		boolean[] lost = {false};
		int[] throwsSeen = {0};
		int[] lastCooldown = {0};
		int[] hexes = {0};
		helper.onEachTick(() -> {
			if (wizard.getTarget() == phantom) {
				if (taken[0] < 0) {
					taken[0] = helper.getTick();
				}
			} else if (taken[0] >= 0) {
				lost[0] = true;
			}
			int cooldown = wizard.recruitAbilityState().cooldown;
			if (cooldown > lastCooldown[0]) {
				throwsSeen[0]++;
			}
			lastCooldown[0] = cooldown;
			//a Hex that reached the phantom: counted, then taken off so the next one counts too
			if (phantom.hasEffect(MobEffects.MOVEMENT_SLOWDOWN) || phantom.hasEffect(MobEffects.POISON) || phantom.hasEffect(MobEffects.WEAKNESS)) {
				hexes[0]++;
				phantom.removeEffect(MobEffects.MOVEMENT_SLOWDOWN);
				phantom.removeEffect(MobEffects.POISON);
				phantom.removeEffect(MobEffects.WEAKNESS);
			}
		});
		helper.succeedWhen(() -> {
			check(!lost[0], "the Wizard let go of the phantom 10 above (taken at tick " + taken[0] + "), Hex uses so far " + throwsSeen[0]);
			check(helper.getTick() >= 800, "watching for 40 s");
			check(taken[0] >= 0, "the Wizard never took the phantom 10 above");
			check(hexes[0] > 1, "Hex reached the phantom " + hexes[0] + " times in 40 s (" + throwsSeen[0] + " throws)");
			for (Entity e : spawned) {
				e.discard();
			}
		});
	}

	/* a bare-handed Knight in the same spot still lets go of the phantom (its ability doesn't reach) */
	@GameTest(template = "npc_empty", timeoutTicks = 400, batch = "unreachableTargetKnight")
	public static void knightStillDropsAPhantomOverhead(GameTestHelper helper) {
		List<Entity> spawned = new ArrayList<>();
		NpcCombat knight = recruit(helper, "soldier", net.shadowmage.ancientwarfare.npc.entity.NpcRecruits.KNIGHT, "ut_knight", spawned);
		Mob phantom = phantomOverhead(helper, spawned);
		long[] taken = {-1};
		long[] dropped = {-1};
		helper.onEachTick(() -> {
			if (knight.getTarget() == phantom) {
				if (taken[0] < 0) {
					taken[0] = helper.getTick();
				}
			} else if (taken[0] >= 0 && dropped[0] < 0) {
				dropped[0] = helper.getTick();
			}
		});
		helper.succeedWhen(() -> {
			check(taken[0] >= 0, "the Knight never took the phantom 10 above");
			check(dropped[0] >= 0, "the Knight still holds the phantom 10 above");
			check(dropped[0] - taken[0] <= 160, "the Knight let go only after " + (dropped[0] - taken[0]) + " ticks");
			for (Entity e : spawned) {
				e.discard();
			}
		});
	}
}
