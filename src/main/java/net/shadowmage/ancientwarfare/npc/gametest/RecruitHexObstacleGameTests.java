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
 * Hex at a blaze 10 blocks above with something in the way. Measurements: each test throws 10 potions and logs where
 * each one burst (on the roof, on the Knight, at the blaze) and whether the blaze took an effect. They pass whatever
 * the counts are, as long as all throws were made; the counts are in the log ("HEXOBST").
 * Overhang: a row of 3 stone blocks one block in front of the Wizard (towards the blaze), at its head block + 3.
 * Knight: see hexWaitsWhileOwnKnightIsOnTheLine (an assertion, not a measurement).
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class RecruitHexObstacleGameTests {
	private static final String TEMPLATE = "npc_empty";
	private static final int THROWS = 10;

	@GameTest(template = TEMPLATE, timeoutTicks = 1600, batch = "hexOverhang0")
	public static void hexPastAnOverhangBlazeStraightAbove(GameTestHelper helper) {
		run(helper, 0, false, "aw_hex_obst_o0");
	}

	@GameTest(template = TEMPLATE, timeoutTicks = 1600, batch = "hexOverhang1")
	public static void hexPastAnOverhangBlaze1Off(GameTestHelper helper) {
		run(helper, 1, false, "aw_hex_obst_o1");
	}

	@GameTest(template = TEMPLATE, timeoutTicks = 1600, batch = "hexOverhang7")
	public static void hexPastAnOverhangBlaze7Off(GameTestHelper helper) {
		run(helper, 7, false, "aw_hex_obst_o7");
	}

	@GameTest(template = TEMPLATE, timeoutTicks = 1600, batch = "hexOverhang8")
	public static void hexPastAnOverhangBlaze8Off(GameTestHelper helper) {
		run(helper, 8, false, "aw_hex_obst_o8");
	}

	/*
	 * The Wizard's own Knight stands on the line to a blaze 10 above and 8 off: driven by its ability goal (canUse every
	 * tick, start when it may), the Wizard throws nothing for 10 s and its cooldown stays 0. Then the Knight steps
	 * aside (onto the floor 4 blocks to the side): within 5 s it throws and the blaze takes a Hex effect.
	 */
	@GameTest(template = TEMPLATE, timeoutTicks = 400, batch = "hexKnightOnLine")
	public static void hexWaitsWhileOwnKnightIsOnTheLine(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		for (int x = 0; x <= 10; x++) {
			for (int z = 3; z <= 12; z++) {
				level.setBlock(helper.absolutePos(new BlockPos(x, 1, z)), Blocks.STONE.defaultBlockState(), 2);
			}
		}
		String name = "aw_hex_knight_line";
		ServerPlayer p = net.neoforged.neoforge.common.util.FakePlayerFactory.get(level,
				new com.mojang.authlib.GameProfile(UUID.nameUUIDFromBytes(name.getBytes(java.nio.charset.StandardCharsets.UTF_8)), name));
		p.getInventory().clearContent();
		p.setGameMode(GameType.SURVIVAL);
		p.getAbilities().instabuild = false;
		NpcCombat wizard = place(level, p, NpcRecruits.WIZARD, helper.absolutePos(new BlockPos(1, 2, 7)));
		for (int y = 2; y <= 6; y++) {
			level.setBlock(helper.absolutePos(new BlockPos(5, y, 7)), Blocks.STONE.defaultBlockState(), 2);
		}
		NpcCombat knight = place(level, p, NpcRecruits.KNIGHT, helper.absolutePos(new BlockPos(5, 7, 7)));
		Mob blaze = EntityType.BLAZE.create(level);
		check(blaze != null, "no blaze");
		Vec3 tat = Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(9, 12, 7)));
		blaze.moveTo(tat.x, tat.y, tat.z, 90, 0);
		blaze.setNoAi(true);
		blaze.setPersistenceRequired();
		blaze.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 20 * 60, 0, false, false));
		level.addFreshEntity(blaze);
		wizard.setTarget(blaze);
		wizard.recruitAbilityState().cooldown = 0;
		AABB area = new AABB(helper.absolutePos(BlockPos.ZERO)).inflate(24);
		int[] seen = {0, -1}; //potions seen while the Knight stood on the line, tick of the Knight's step aside
		helper.onEachTick(() -> {
			if (wizard.recruitAbilityGoal().canUse()) {
				wizard.recruitAbilityGoal().start();
			}
			long tick = helper.getTick();
			if (seen[1] < 0) {
				seen[0] += level.getEntitiesOfClass(RecruitPotion.class, area).size();
				if (seen[0] > 0) {
					helper.fail("the Wizard threw with its own Knight on the line (tick " + tick + ", cooldown " + wizard.recruitAbilityState().cooldown + ")");
					return;
				}
				if (tick >= 200) {
					check(wizard.recruitAbilityState().cooldown == 0, "the cooldown was spent with no throw: " + wizard.recruitAbilityState().cooldown);
					Vec3 aside = Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(5, 2, 11)));
					knight.teleportTo(aside.x, aside.y, aside.z);
					seen[1] = (int) tick;
				}
				return;
			}
			if (RecruitHexAimGameTests.hexed(blaze)) {
				//the cost of the path check: the direct throw (the blaze) and an arc (the Knight on the floor as a stand-in target)
				long t0 = System.nanoTime();
				for (int i = 0; i < 1000; i++) {
					HexAbility.sideInPath(wizard, blaze);
				}
				long t1 = System.nanoTime();
				for (int i = 0; i < 1000; i++) {
					HexAbility.sideInPath(wizard, knight);
				}
				long t2 = System.nanoTime();
				AncientWarfare.LOG.info("GameTest hex knight on line: no throw in {} ticks with the Knight on the line; hexed {} ticks after it stepped aside;"
						+ " path check {} us direct, {} us arc (mean of 1000)", seen[1], tick - seen[1], (t1 - t0) / 1000 / 1000.0, (t2 - t1) / 1000 / 1000.0);
				System.err.println("HEXPATHCOST direct " + (t1 - t0) / 1000 / 1000.0 + " us, arc " + (t2 - t1) / 1000 / 1000.0 + " us");
				wizard.discard();
				knight.discard();
				blaze.discard();
				helper.succeed();
			} else if (tick - seen[1] > 100) {
				helper.fail("the Knight stepped aside at tick " + seen[1] + " but the blaze has no Hex effect 100 ticks later (cooldown "
						+ wizard.recruitAbilityState().cooldown + ", knight at " + knight.position().subtract(wizard.position()) + ")");
			}
		});
	}

	/* stone floor x 0..12, z 3..12 at y 1; the owner and the Wizard at x 1, z 7 */
	private static NpcCombat levelWizard(GameTestHelper helper, String name, ServerPlayer[] owner) {
		ServerLevel level = helper.getLevel();
		for (int x = 0; x <= 12; x++) {
			for (int z = 3; z <= 12; z++) {
				level.setBlock(helper.absolutePos(new BlockPos(x, 1, z)), Blocks.STONE.defaultBlockState(), 2);
			}
		}
		ServerPlayer p = net.neoforged.neoforge.common.util.FakePlayerFactory.get(level,
				new com.mojang.authlib.GameProfile(UUID.nameUUIDFromBytes(name.getBytes(java.nio.charset.StandardCharsets.UTF_8)), name));
		p.getInventory().clearContent();
		p.setGameMode(GameType.SURVIVAL);
		p.getAbilities().instabuild = false;
		owner[0] = p;
		return place(level, p, NpcRecruits.WIZARD, helper.absolutePos(new BlockPos(1, 2, 7)));
	}

	private static <T extends Mob> T mob(GameTestHelper helper, EntityType<T> type, BlockPos at) {
		T mob = type.create(helper.getLevel());
		check(mob != null, "no " + type);
		Vec3 v = Vec3.atBottomCenterOf(helper.absolutePos(at));
		mob.moveTo(v.x, v.y, v.z, 90, 0);
		mob.setNoAi(true);
		mob.setPersistenceRequired();
		mob.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 20 * 60, 0, false, false));
		helper.getLevel().addFreshEntity(mob);
		return mob;
	}

	/* the box (grown by the projectile margin) crosses the path's points */
	private static boolean crosses(AABB box, List<Vec3> points) {
		AABB grown = box.inflate(HexAbility.PATH_MARGIN);
		for (int i = 0; i + 1 < points.size(); i++) {
			if (grown.contains(points.get(i)) || grown.clip(points.get(i), points.get(i + 1)).isPresent()) {
				return true;
			}
		}
		return false;
	}

	/* the height of the path where it passes this x (absolute), interpolated; NaN if it never does */
	private static double heightAtX(List<Vec3> points, double x) {
		for (int i = 0; i + 1 < points.size(); i++) {
			Vec3 a = points.get(i);
			Vec3 b = points.get(i + 1);
			if ((a.x - x) * (b.x - x) <= 0 && a.x != b.x) {
				return a.y + (b.y - a.y) * (x - a.x) / (b.x - a.x);
			}
		}
		return Double.NaN;
	}

	/*
	 * The Wizard's own Knight on level ground 5 out, between it and a zombie 10 out (the arc): driven by its ability goal
	 * for 10 s, the Wizard throws nothing.
	 */
	@GameTest(template = TEMPLATE, timeoutTicks = 300, batch = "hexKnightInTheArc")
	public static void hexWaitsWhileOwnKnightStandsInTheArc(GameTestHelper helper) {
		ServerPlayer[] p = new ServerPlayer[1];
		NpcCombat wizard = levelWizard(helper, "aw_hex_knight_arc", p);
		NpcCombat knight = place(helper.getLevel(), p[0], NpcRecruits.KNIGHT, helper.absolutePos(new BlockPos(6, 2, 7)));
		Mob zombie = mob(helper, EntityType.ZOMBIE, new BlockPos(11, 2, 7));
		wizard.setTarget(zombie);
		wizard.recruitAbilityState().cooldown = 0;
		List<Vec3> path = HexAbility.pathPoints(wizard, zombie);
		AABB area = new AABB(helper.absolutePos(BlockPos.ZERO)).inflate(24);
		helper.onEachTick(() -> {
			if (wizard.recruitAbilityGoal().canUse()) {
				wizard.recruitAbilityGoal().start();
			}
			if (!helper.getLevel().getEntitiesOfClass(RecruitPotion.class, area).isEmpty()) {
				helper.fail("the Wizard threw with its own Knight 5 out in the arc (path height there " + String.format("%.2f", heightAtX(path, knight.getX()) - knight.getY())
						+ " above its feet, box top " + String.format("%.2f", knight.getBbHeight()) + ")");
			} else if (helper.getTick() >= 200) {
				check(wizard.recruitAbilityState().cooldown == 0, "the cooldown was spent with no throw");
				wizard.discard();
				knight.discard();
				zombie.discard();
				helper.succeed();
			}
		});
	}

	/*
	 * A zombie riding a horse 8 out: the horse is on the arc's path (checked), yet its mount does not keep the Wizard from
	 * throwing; driven by its goal the Wizard throws and the zombie takes a Hex effect within 5 s.
	 */
	@GameTest(template = TEMPLATE, timeoutTicks = 200, batch = "hexMountedTarget")
	public static void hexReachesAZombieOnAHorse(GameTestHelper helper) {
		ServerPlayer[] p = new ServerPlayer[1];
		NpcCombat wizard = levelWizard(helper, "aw_hex_mounted", p);
		Mob horse = mob(helper, EntityType.HORSE, new BlockPos(9, 2, 7));
		Mob zombie = mob(helper, EntityType.ZOMBIE, new BlockPos(9, 2, 7));
		check(zombie.startRiding(horse, true), "the zombie did not mount the horse");
		wizard.setTarget(zombie);
		wizard.recruitAbilityState().cooldown = 0;
		List<Vec3> path = HexAbility.pathPoints(wizard, zombie);
		check(crosses(horse.getBoundingBox(), path), "scene: the horse is not on the throw's path");
		check(!HexAbility.onPath(wizard, zombie, path, e -> true), "the target's own mount counts as in the way");
		helper.onEachTick(() -> {
			if (wizard.recruitAbilityGoal().canUse()) {
				wizard.recruitAbilityGoal().start();
			}
			if (RecruitHexAimGameTests.hexed(zombie)) {
				wizard.discard();
				zombie.discard();
				horse.discard();
				helper.succeed();
			} else if (helper.getTick() >= 100) {
				helper.fail("no Hex effect on the mounted zombie in 100 ticks (cooldown " + wizard.recruitAbilityState().cooldown + ")");
			}
		});
	}

	/*
	 * The Wizard on a horse throws down at a zombie 2 out and 3 below (in a pit): the path crosses its own horse
	 * (checked), which does not count as in the way; Hex may be used.
	 */
	@GameTest(template = TEMPLATE, batch = "hexFromHorseback")
	public static void hexFromHorsebackIgnoresOwnMount(GameTestHelper helper) {
		ServerPlayer[] p = new ServerPlayer[1];
		NpcCombat wizard = levelWizard(helper, "aw_hex_horseback", p);
		for (int y = 1; y >= -1; y--) {
			helper.getLevel().setBlock(helper.absolutePos(new BlockPos(3, y, 7)), Blocks.AIR.defaultBlockState(), 2);
		}
		helper.getLevel().setBlock(helper.absolutePos(new BlockPos(3, -2, 7)), Blocks.STONE.defaultBlockState(), 2);
		Mob horse = mob(helper, EntityType.HORSE, new BlockPos(1, 2, 7));
		check(wizard.startRiding(horse, true), "the Wizard did not mount the horse");
		Mob zombie = mob(helper, EntityType.ZOMBIE, new BlockPos(3, -1, 7));
		List<Vec3> path = HexAbility.pathPoints(wizard, zombie);
		check(crosses(horse.getBoundingBox(), path), "scene: the Wizard's horse is not on the throw's path " + path);
		check(!HexAbility.onPath(wizard, zombie, path, e -> true), "the Wizard's own mount counts as in the way");
		check(!HexAbility.sideInPath(wizard, zombie), "own side in the path from horseback");
		wizard.discard();
		zombie.discard();
		horse.discard();
		helper.succeed();
	}

	/*
	 * Only the Wizard's own side keeps it from throwing: a cow and an armour stand on the straight line to a blaze 10 up
	 * and 8 off (where the Knight stands in hexWaitsWhileOwnKnightIsOnTheLine) are on the path (checked) but do not count.
	 */
	@GameTest(template = TEMPLATE, batch = "hexNotOwnSideOnLine")
	public static void hexIgnoresACowAndAnArmourStandOnTheLine(GameTestHelper helper) {
		ServerPlayer[] p = new ServerPlayer[1];
		NpcCombat wizard = levelWizard(helper, "aw_hex_cow_line", p);
		for (int y = 2; y <= 6; y++) {
			helper.getLevel().setBlock(helper.absolutePos(new BlockPos(5, y, 7)), Blocks.STONE.defaultBlockState(), 2);
		}
		Mob blaze = mob(helper, EntityType.BLAZE, new BlockPos(9, 12, 7));
		Mob cow = mob(helper, EntityType.COW, new BlockPos(5, 7, 7));
		List<Vec3> path = HexAbility.pathPoints(wizard, blaze);
		check(crosses(cow.getBoundingBox(), path), "scene: the cow is not on the throw's path");
		check(!HexAbility.sideInPath(wizard, blaze), "a cow on the line keeps the Wizard from throwing");
		check(HexAbility.INSTANCE.canUse(wizard, blaze), "no throw with a cow on the line");
		cow.discard();
		net.minecraft.world.entity.decoration.ArmorStand stand = EntityType.ARMOR_STAND.create(helper.getLevel());
		check(stand != null, "no armour stand");
		Vec3 at = Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(5, 7, 7)));
		stand.moveTo(at.x, at.y, at.z, 0, 0);
		helper.getLevel().addFreshEntity(stand);
		check(crosses(stand.getBoundingBox(), path), "scene: the armour stand is not on the throw's path");
		check(!HexAbility.sideInPath(wizard, blaze), "an armour stand on the line keeps the Wizard from throwing");
		wizard.discard();
		blaze.discard();
		stand.discard();
		helper.succeed();
	}

	/*
	 * Measurement: a NoAI cow 5 out between the Wizard and a zombie 10 out on level ground. Logs ("HEXCOW") the model
	 * path's height over the cow, then for throws with no spread and with Hex's spread what each potion hit (cow or
	 * zombie) and its height where it passed the cow's x. Passes whatever the counts are.
	 */
	@GameTest(template = TEMPLATE, timeoutTicks = 1200, batch = "hexCowMeasure")
	public static void hexArcOverACowMeasured(GameTestHelper helper) {
		ServerPlayer[] p = new ServerPlayer[1];
		NpcCombat wizard = levelWizard(helper, "aw_hex_cow", p);
		wizard.setNoAi(true);
		Mob cow = mob(helper, EntityType.COW, new BlockPos(6, 2, 7));
		Mob zombie = mob(helper, EntityType.ZOMBIE, new BlockPos(11, 2, 7));
		List<Vec3> model = HexAbility.pathPoints(wizard, zombie);
		double cowTop = cow.getY() + cow.getBbHeight() + HexAbility.PATH_MARGIN;
		List<String> log = new ArrayList<>();
		log.add(String.format("model over cow centre %.2f, near edge %.2f, far edge %.2f; cow top+0.3 %.2f; start y %.2f (wizard feet %.2f)",
				heightAtX(model, cow.getX()) - cow.getY(), heightAtX(model, cow.getX() - 0.75) - cow.getY(), heightAtX(model, cow.getX() + 0.75) - cow.getY(),
				cowTop - cow.getY(), model.get(0).y - wizard.getY(), wizard.getY() - cow.getY()));
		RecruitPotion[] flying = new RecruitPotion[1];
		List<Vec3> flight = new ArrayList<>();
		int[] n = {0, 0, 0}; //throws, cow hits, zombie hexed
		int total = 13;
		helper.onEachTick(() -> {
			RecruitPotion potion = flying[0];
			if (potion != null) {
				if (potion.isAlive() && flight.size() < 80) {
					flight.add(potion.position());
					return;
				}
				Vec3 last = flight.get(flight.size() - 1);
				boolean onCow = Math.abs(last.x - cow.getX()) < 1.5D;
				boolean hexed = RecruitHexAimGameTests.hexed(zombie);
				if (onCow) {
					n[1]++;
				}
				if (hexed) {
					n[2]++;
				}
				log.add(String.format("%d (%s): over cow %.2f, last seen x %+.2f y %.2f from cow%s", n[0], n[0] <= 3 ? "no spread" : "spread 4",
						heightAtX(flight, cow.getX()) - cow.getY(), last.x - cow.getX(), last.y - cow.getY(), onCow ? " COW" : (hexed ? " zombie hexed" : "")));
				potion.discard();
				flying[0] = null;
				zombie.removeAllEffects();
				zombie.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 20 * 60, 0, false, false));
				if (n[0] == total) {
					String line = "cow at 5, zombie at 10: hit the cow " + n[1] + " of " + total + ", zombie hexed " + n[2] + " " + log;
					AncientWarfare.LOG.info("GameTest HEXCOW {}", line);
					System.err.println("HEXCOW " + line);
					wizard.discard();
					cow.discard();
					zombie.discard();
					helper.succeed();
				}
				return;
			}
			n[0]++;
			flight.clear();
			flying[0] = HexAbility.throwAt(wizard, zombie, n[0] <= 3 ? 0F : HexAbility.INACCURACY);
			flight.add(flying[0].position());
		});
	}

	private static NpcCombat place(ServerLevel level, ServerPlayer p, String kind, BlockPos at) {
		Vec3 v = Vec3.atBottomCenterOf(at);
		p.moveTo(v.x, v.y, v.z, 0, 90);
		p.setXRot(90);
		ItemStack item = CapitalRecruit.recruitItem(level, kind, 1);
		p.setItemInHand(InteractionHand.MAIN_HAND, item);
		item.use(level, p, InteractionHand.MAIN_HAND);
		List<NpcCombat> found = level.getEntitiesOfClass(NpcCombat.class, new AABB(at).inflate(1.5), n -> p.getUUID().equals(n.getOwner().getUUID()));
		check(found.size() == 1, "the " + kind + " item placed " + found.size() + " NPCs");
		NpcCombat npc = found.get(0);
		npc.setNoAi(true);
		return npc;
	}

	/* Wizard at x 1 on the floor (y 2), blaze feet 10 above it, h along x; overhang or a Knight on the line */
	static void run(GameTestHelper helper, int h, boolean knightOnLine, String name) {
		ServerLevel level = helper.getLevel();
		for (int x = 0; x <= h + 2; x++) {
			for (int z = 3; z <= 11; z++) {
				level.setBlock(helper.absolutePos(new BlockPos(x, 1, z)), Blocks.STONE.defaultBlockState(), 2);
			}
		}
		ServerPlayer p = net.neoforged.neoforge.common.util.FakePlayerFactory.get(level,
				new com.mojang.authlib.GameProfile(UUID.nameUUIDFromBytes(name.getBytes(java.nio.charset.StandardCharsets.UTF_8)), name));
		p.getInventory().clearContent();
		p.setGameMode(GameType.SURVIVAL);
		p.getAbilities().instabuild = false;
		NpcCombat wizard = place(level, p, NpcRecruits.WIZARD, helper.absolutePos(new BlockPos(1, 2, 7)));
		AABB roof = null;
		NpcCombat knight = null;
		if (!knightOnLine) {
			//head block y 3, + 3 = y 6; one block in front (x 2), 3 wide (z 6 to 8)
			for (int z = 6; z <= 8; z++) {
				level.setBlock(helper.absolutePos(new BlockPos(2, 6, z)), Blocks.STONE.defaultBlockState(), 2);
			}
			roof = new AABB(helper.absolutePos(new BlockPos(2, 6, 6))).minmax(new AABB(helper.absolutePos(new BlockPos(2, 6, 8))));
		} else {
			//knight 4 out (x 5) on a pillar: feet at y 7, body 7 to 8.95, around the line's 8.2 there
			for (int y = 2; y <= 6; y++) {
				level.setBlock(helper.absolutePos(new BlockPos(5, y, 7)), Blocks.STONE.defaultBlockState(), 2);
			}
			knight = place(level, p, NpcRecruits.KNIGHT, helper.absolutePos(new BlockPos(5, 7, 7)));
		}
		Mob target = EntityType.BLAZE.create(level);
		check(target != null, "no target");
		Vec3 tat = Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(1 + h, 12, 7)));
		target.moveTo(tat.x, tat.y, tat.z, 90, 0);
		target.setNoAi(true);
		target.setPersistenceRequired();
		level.addFreshEntity(target);
		final AABB roofBox = roof;
		final NpcCombat knightNpc = knight;
		RecruitPotion[] flying = new RecruitPotion[1];
		Vec3[] last = new Vec3[2]; //position and motion at the start of the last tick seen
		int[] state = {0, 0, 0, 0, 0, 0, 0}; //throws, blaze effects, ticks flying, ticks after burst, on roof, on knight, knight effects
		List<String> log = new ArrayList<>();
		boolean[] sight = new boolean[1];
		helper.onEachTick(() -> {
			if (state[0] > THROWS) {
				return;
			}
			RecruitPotion potion = flying[0];
			if (potion != null) {
				if (potion.isAlive() && state[2]++ < 200) {
					last[0] = potion.position();
					last[1] = potion.getDeltaMovement();
					return;
				}
				boolean hexed = RecruitHexAimGameTests.hexed(target);
				if (!hexed && state[3]++ < 20) {
					return;
				}
				Vec3 from = last[0];
				Vec3 to = from.add(last[1]);
				String where;
				if (knightNpc != null && (knightNpc.getBoundingBox().inflate(0.3D).contains(from) || knightNpc.getBoundingBox().inflate(0.3D).clip(from, to).isPresent())) {
					where = "KNIGHT";
					state[5]++;
				} else if (roofBox != null && (roofBox.inflate(0.25D).contains(from) || roofBox.inflate(0.25D).clip(from, to).isPresent())) {
					where = "ROOF";
					state[4]++;
				} else {
					where = String.format("at %.2f,%.2f,%.2f from blaze feet", from.x - target.getX(), from.y - target.getY(), from.z - target.getZ());
				}
				if (knightNpc != null && !knightNpc.getActiveEffects().isEmpty()) {
					state[6]++;
				}
				log.add(state[0] + ": " + where + (hexed ? " blaze hexed" : " blaze NOT hexed"));
				if (hexed) {
					state[1]++;
				}
				potion.discard();
				flying[0] = null;
				if (state[0] == THROWS) {
					state[0]++;
					String line = name + " h " + h + (knightOnLine ? " knight on line" : " overhang") + " sight " + sight[0] + ": blaze hexed " + state[1] + " of " + THROWS
							+ ", burst on roof " + state[4] + ", on knight " + state[5] + ", knight with an effect after " + state[6] + " " + log;
					AncientWarfare.LOG.info("GameTest HEXOBST {}", line);
					System.err.println("HEXOBST " + line);
					wizard.discard();
					target.discard();
					if (knightNpc != null) {
						knightNpc.discard();
					}
					helper.succeed();
				}
				return;
			}
			target.removeAllEffects();
			target.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 20 * 120, 0, false, false));
			target.setHealth(target.getMaxHealth());
			if (knightNpc != null) {
				knightNpc.removeAllEffects();
			}
			sight[0] = wizard.hasLineOfSight(target);
			state[0]++;
			state[2] = 0;
			state[3] = 0;
			flying[0] = HexAbility.throwAt(wizard, target, HexAbility.INACCURACY);
			last[0] = flying[0].position();
			last[1] = flying[0].getDeltaMovement();
		});
	}

	private static void check(boolean condition, String message) {
		if (!condition) {
			throw new GameTestAssertException(message);
		}
	}
}
