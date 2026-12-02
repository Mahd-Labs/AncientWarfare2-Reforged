package net.shadowmage.ancientwarfare.npc.gametest;

import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.entity.animal.horse.Horse;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.Minecart;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.core.owner.Owner;
import net.shadowmage.ancientwarfare.npc.config.AWNPCStatics;
import net.shadowmage.ancientwarfare.npc.entity.NpcBase;
import net.shadowmage.ancientwarfare.npc.entity.NpcCombat;
import net.shadowmage.ancientwarfare.npc.entity.NpcRecruits;
import net.shadowmage.ancientwarfare.npc.entity.RecruitPotion;
import net.shadowmage.ancientwarfare.npc.entity.SatchelCharge;
import net.shadowmage.ancientwarfare.npc.init.AWNPCBlocks;
import net.shadowmage.ancientwarfare.npc.init.AWNPCItems;
import net.shadowmage.ancientwarfare.npc.recruit.HexAbility;
import net.shadowmage.ancientwarfare.npc.recruit.RecruitAbilities;
import net.shadowmage.ancientwarfare.npc.recruit.RecruitFilter;
import net.shadowmage.ancientwarfare.npc.recruit.SatchelAbility;
import net.shadowmage.ancientwarfare.npc.tile.TileTownHall;
import net.shadowmage.ancientwarfare.structure.gamedata.StructureEntry;
import net.shadowmage.ancientwarfare.structure.gamedata.StructureMap;
import net.shadowmage.ancientwarfare.structure.template.build.StructureBB;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/*
 * Recruit abilities that throw: the Wizard's Hex potion and the Sapper's satchel charge. When they throw, who a potion
 * or a blast may touch (the side recorded at the throw, also after the thrower is gone), the satchel's fuse and
 * lifetime, and which blocks a blast may break.
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class RecruitThrowGameTests {
	private static final String TEMPLATE = "npc_empty";

	static void check(boolean condition, String message) {
		if (!condition) {
			throw new GameTestAssertException(message);
		}
	}

	private static UUID id(String name) {
		return UUID.nameUUIDFromBytes(("recruit_throw_" + name).getBytes(StandardCharsets.UTF_8));
	}

	static Owner owner(String name) {
		return Owner.of(id(name), "rt_" + name);
	}

	private static <T extends Entity> T place(GameTestHelper helper, T e, double x, double y, double z, List<Entity> spawned) {
		Vec3 at = helper.absoluteVec(new Vec3(x, y, z));
		e.moveTo(at.x, at.y, at.z, 0F, 0F);
		helper.getLevel().addFreshEntity(e);
		spawned.add(e);
		return e;
	}

	static NpcCombat npc(GameTestHelper helper, String subType, String kind, Owner owner, double x, double z, List<Entity> spawned) {
		NpcBase made = net.shadowmage.ancientwarfare.gametest.GameTestSupport.createNpcWithStarterGear(helper.getLevel(), "combat", subType, "");
		if (!(made instanceof NpcCombat npc)) {
			throw new GameTestAssertException("could not create combat " + subType);
		}
		npc.setOwner(owner);
		npc.setRecruitKind(kind);
		npc.setNoAi(true);
		return place(helper, npc, x, 0, z, spawned);
	}

	/* a still mob on the walking level (y 0) */
	static <T extends Mob> T mob(GameTestHelper helper, EntityType<T> type, double x, double z, List<Entity> spawned) {
		T m = type.create(helper.getLevel());
		m.setNoAi(true);
		return place(helper, m, x, 0, z, spawned);
	}

	static void clear(List<Entity> spawned) {
		for (Entity e : spawned) {
			if (!e.isRemoved()) {
				e.discard();
			}
		}
	}

	private static boolean hurt(LivingEntity e) {
		return e.getHealth() < e.getMaxHealth();
	}

	/* a satchel of this Sapper, lying at rel (not thrown) */
	private static SatchelCharge satchelAt(GameTestHelper helper, NpcCombat sapper, double x, double y, double z) {
		SatchelCharge s = new SatchelCharge(helper.getLevel(), sapper);
		Vec3 at = helper.absoluteVec(new Vec3(x, y, z));
		s.setPos(at.x, at.y, at.z);
		return s;
	}

	/* B1: the potion follows the priest's order, Weakness last */
	@GameTest(template = TEMPLATE)
	public static void hexPotionChoice(GameTestHelper helper) {
		List<Entity> spawned = new ArrayList<>();
		Mob t = mob(helper, EntityType.VINDICATOR, 8, 8, spawned);
		check(HexAbility.choose(t, 9D) == Potions.SLOWNESS, "far: " + HexAbility.choose(t, 9D));
		check(HexAbility.choose(t, 5D) == Potions.POISON, "near: " + HexAbility.choose(t, 5D));
		t.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 200));
		check(HexAbility.choose(t, 9D) == Potions.POISON, "far, slowed: " + HexAbility.choose(t, 9D));
		t.addEffect(new MobEffectInstance(MobEffects.POISON, 200));
		check(HexAbility.choose(t, 9D) == Potions.WEAKNESS, "slowed and poisoned: " + HexAbility.choose(t, 9D));
		t.removeAllEffects();
		t.setHealth(6F);
		check(HexAbility.choose(t, 5D) == Potions.WEAKNESS, "near, low health: " + HexAbility.choose(t, 5D));
		clear(spawned);
		helper.succeed();
	}

	/* B1: when Hex throws: an ally within 2 blocks of the target, no sight: no; a bare-handed Wizard: yes */
	@GameTest(template = TEMPLATE)
	public static void hexWhenItThrows(GameTestHelper helper) {
		List<Entity> spawned = new ArrayList<>();
		Owner o = owner("b1w");
		check(RecruitAbilities.forKind(NpcRecruits.WIZARD).orElse(null) == HexAbility.INSTANCE, "wizard -> " + RecruitAbilities.forKind(NpcRecruits.WIZARD));
		NpcCombat wizard = npc(helper, "archer", NpcRecruits.WIZARD, o, 2.5, 2.5, spawned);
		wizard.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
		Mob target = mob(helper, EntityType.VINDICATOR, 8.5, 2.5, spawned);
		wizard.setTarget(target);
		check(wizard.isHostileTowards(target), "the Wizard is not hostile to a vindicator");
		check(wizard.recruitAbilityGoal().ready() == HexAbility.INSTANCE, "a bare-handed Wizard does not throw");
		NpcCombat ally = npc(helper, "soldier", "", o, 9.5, 3.5, spawned);
		check(wizard.recruitAbilityGoal().ready() == null, "Hex throws with an ally next to the target");
		ally.discard();
		for (int z = 0; z <= 5; z++) {
			for (int y = 0; y <= 3; y++) {
				helper.setBlock(new BlockPos(5, y, z), Blocks.STONE);
			}
		}
		check(wizard.recruitAbilityGoal().ready() == null, "Hex throws through a wall");
		for (int z = 0; z <= 5; z++) {
			for (int y = 0; y <= 3; y++) {
				helper.setBlock(new BlockPos(5, y, z), Blocks.AIR);
			}
		}
		check(wizard.recruitAbilityGoal().ready() == HexAbility.INSTANCE, "Hex does not throw again in the open");
		wizard.recruitAbilityGoal().start();
		List<RecruitPotion> thrown = helper.getLevel().getEntitiesOfClass(RecruitPotion.class, wizard.getBoundingBox().inflate(3D));
		check(thrown.size() == 1 && thrown.get(0).side().owner().getUUID().equals(o.getUUID()), "thrown potions " + thrown);
		check(!thrown.get(0).shouldBeSaved(), "the potion would be saved");
		thrown.forEach(Entity::discard);
		clear(spawned);
		helper.succeed();
	}

	/* B1 (MC1): the Wizard is gone while the potion flies; an ally and a villager next to the target are not affected */
	@GameTest(template = TEMPLATE, timeoutTicks = 100)
	public static void hexSparesAlliesAfterTheWizardIsGone(GameTestHelper helper) {
		List<Entity> spawned = new ArrayList<>();
		Owner o = owner("b1s");
		NpcCombat wizard = npc(helper, "archer", NpcRecruits.WIZARD, o, 2.5, 2.5, spawned);
		Mob target = mob(helper, EntityType.VINDICATOR, 8.5, 8.5, spawned);
		NpcCombat ally = npc(helper, "soldier", "", o, 10.5, 8.5, spawned);
		Mob villager = mob(helper, EntityType.VILLAGER, 6.5, 8.5, spawned);
		RecruitPotion potion = new RecruitPotion(helper.getLevel(), wizard, PotionContents.createItemStack(Items.SPLASH_POTION, Potions.SLOWNESS),
				RecruitFilter.Side.of(wizard));
		Vec3 above = target.position().add(0, 3, 0);
		potion.setPos(above.x, above.y, above.z);
		potion.setDeltaMovement(0, -0.4D, 0);
		helper.getLevel().addFreshEntity(potion);
		wizard.discard();
		helper.succeedWhen(() -> {
			check(potion.isRemoved(), "the potion still flies");
			check(target.hasEffect(MobEffects.MOVEMENT_SLOWDOWN), "the target was not slowed");
			check(!ally.hasEffect(MobEffects.MOVEMENT_SLOWDOWN), "the ally was slowed");
			check(!villager.hasEffect(MobEffects.MOVEMENT_SLOWDOWN), "the villager was slowed");
			clear(spawned);
		});
	}

	/* B2: when the Sapper throws; the satchel lies 30 ticks, then explodes; it is never saved */
	@GameTest(template = TEMPLATE, timeoutTicks = 120)
	public static void satchelThrowAndFuse(GameTestHelper helper) {
		List<Entity> spawned = new ArrayList<>();
		Owner o = owner("b2");
		check(RecruitAbilities.forKind(NpcRecruits.SAPPER).orElse(null) == SatchelAbility.INSTANCE, "sapper -> " + RecruitAbilities.forKind(NpcRecruits.SAPPER));
		NpcCombat sapper = npc(helper, "soldier", NpcRecruits.SAPPER, o, 1.5, 1.5, spawned);
		Mob nearTarget = mob(helper, EntityType.VINDICATOR, 1.5, 5.5, spawned);
		sapper.setTarget(nearTarget);
		check(sapper.recruitAbilityGoal().ready() == null, "the Sapper throws at 4 blocks");
		Mob target = mob(helper, EntityType.VINDICATOR, 1.5, 9.5, spawned);
		sapper.setTarget(target);
		check(sapper.recruitAbilityGoal().ready() == SatchelAbility.INSTANCE, "the Sapper does not throw at 8 blocks");
		NpcCombat ally = npc(helper, "soldier", "", o, 4.5, 9.5, spawned);
		check(sapper.recruitAbilityGoal().ready() == null, "the Sapper throws with an ally 3 blocks from the target");
		ally.discard();
		check(sapper.recruitAbilityGoal().ready() == SatchelAbility.INSTANCE, "the Sapper does not throw once the ally is gone");
		sapper.recruitAbilityGoal().start();
		List<SatchelCharge> thrown = helper.getLevel().getEntitiesOfClass(SatchelCharge.class, sapper.getBoundingBox().inflate(3D));
		check(thrown.size() == 1 && !thrown.get(0).shouldBeSaved(), "thrown satchels " + thrown);
		thrown.get(0).discard();
		//the fuse: a satchel lying beside a hostile mob
		Mob victim = mob(helper, EntityType.VINDICATOR, 12.5, 12.5, spawned);
		SatchelCharge lying = satchelAt(helper, sapper, 12.5, 0.2, 11.5);
		helper.getLevel().addFreshEntity(lying);
		lying.lie(lying.position());
		long start = helper.getTick();
		helper.runAfterDelay(SatchelCharge.FUSE_TICKS - 3, () -> check(!lying.isRemoved() && !hurt(victim), "the satchel went off before 30 ticks"));
		helper.succeedWhen(() -> {
			check(lying.isRemoved(), "the satchel has not gone off");
			check(hurt(victim), "the blast did not hurt the hostile mob");
			check(helper.getTick() - start >= SatchelCharge.FUSE_TICKS - 1, "went off after " + (helper.getTick() - start));
			clear(spawned);
		});
	}

	/* B3 and B8: one blast with a ring around it; the Sapper is gone before the blast */
	@GameTest(template = TEMPLATE)
	public static void satchelFriendlyFilter(GameTestHelper helper) {
		List<Entity> spawned = new ArrayList<>();
		Owner o = owner("b3");
		Owner friend = owner("b3f");
		Scoreboard board = helper.getLevel().getScoreboard();
		PlayerTeam team = board.getPlayerTeam("rt_b3_team") != null ? board.getPlayerTeam("rt_b3_team") : board.addPlayerTeam("rt_b3_team");
		board.addPlayerToTeam(o.getName(), team);
		board.addPlayerToTeam(friend.getName(), team);
		try {
			double cx = 8.5, cz = 8.5;
			NpcCombat sapper = npc(helper, "soldier", NpcRecruits.SAPPER, o, cx, cz + 2.5, spawned);
			Horse horse = mob(helper, EntityType.HORSE, cx, cz + 2.5, spawned);
			sapper.startRiding(horse, true);
			Mob hostile = mob(helper, EntityType.VINDICATOR, cx + 2, cz, spawned);
			NpcCombat enemy = npc(helper, "soldier", "", owner("b3e"), cx - 2, cz, spawned);
			NpcCombat same = npc(helper, "soldier", "", o, cx, cz - 2, spawned);
			NpcCombat friends = npc(helper, "soldier", "", friend, cx + 1.5, cz + 1.5, spawned);
			Mob villager = mob(helper, EntityType.VILLAGER, cx - 1.5, cz - 1.5, spawned);
			Mob golem = mob(helper, EntityType.IRON_GOLEM, cx + 1.5, cz - 1.5, spawned);
			Wolf wolf = mob(helper, EntityType.WOLF, cx - 1.5, cz + 1.5, spawned);
			wolf.setTame(true, false);
			wolf.setOwnerUUID(o.getUUID());
			Entity stand = place(helper, EntityType.ARMOR_STAND.create(helper.getLevel()), cx + 2.5, 0, cz + 1, spawned);
			helper.setBlock(new BlockPos(6, 1, 10), Blocks.STONE);
			ItemFrame frame = new ItemFrame(helper.getLevel(), helper.absolutePos(new BlockPos(6, 1, 9)), Direction.NORTH);
			helper.getLevel().addFreshEntity(frame);
			spawned.add(frame);
			Entity item = place(helper, new ItemEntity(EntityType.ITEM, helper.getLevel()), cx + 1, 0, cz, spawned);
			((ItemEntity) item).setItem(new ItemStack(Items.DIRT));
			Entity cart = place(helper, new Minecart(EntityType.MINECART, helper.getLevel()), cx - 1, 0, cz, spawned);
			List<Entity> vehicles = new ArrayList<>();
			for (int i = 0; i < 2; i++) {
				Entity v = net.shadowmage.ancientwarfare.vehicle.entity.types.VehicleType.getVehicleForType(helper.getLevel(),
						net.shadowmage.ancientwarfare.vehicle.registry.VehicleRegistry.CATAPULT_STAND_FIXED.getGlobalVehicleType(), 0).orElseThrow();
				vehicles.add(place(helper, v, cx + (i == 0 ? -2.5 : 2.5), 0, cz - 2.5, spawned));
			}
			List<Entity> sparedThings = new ArrayList<>(List.of(stand, frame, item, cart));
			sparedThings.addAll(vehicles);
			List<LivingEntity> sparedLiving = List.of(same, friends, villager, golem, wolf, horse);
			check(o.isOwnerOrSameTeamOrFriend(friends), "the friend's NPC is not friendly: the team setup did not work");
			SatchelCharge satchel = satchelAt(helper, sapper, cx, 0.3, cz);
			sapper.discard(); //B8: the Sapper is gone before the blast
			List<Entity> all = new ArrayList<>(sparedThings);
			all.addAll(sparedLiving);
			for (Entity e : all) {
				e.setDeltaMovement(Vec3.ZERO);
			}
			satchel.explode();
			check(hurt(hostile), "the hostile mob was not hurt");
			check(hurt(enemy), "the enemy player's NPC was not hurt");
			for (LivingEntity e : sparedLiving) {
				check(!hurt(e), e.getType().toShortString() + " was hurt: " + e.getHealth() + " / " + e.getMaxHealth());
				check(e.getDeltaMovement().lengthSqr() < 1e-9, e.getType().toShortString() + " was pushed: " + e.getDeltaMovement());
			}
			for (Entity e : sparedThings) {
				check(!e.isRemoved(), e.getType().toShortString() + " was destroyed");
				check(e.getDeltaMovement().lengthSqr() < 1e-9, e.getType().toShortString() + " was pushed: " + e.getDeltaMovement());
			}
			check(!stand.isRemoved() && ((LivingEntity) stand).getHealth() == ((LivingEntity) stand).getMaxHealth(), "the armour stand was hurt");
			//the owner and the players: owner never, any player only where the server allows PvP
			Player ownerPlayer = FakePlayerFactory.get(helper.getLevel(), new GameProfile(o.getUUID(), o.getName()));
			check(!RecruitFilter.hits(satchel.side(), ownerPlayer), "the owner would be hit");
			Player stranger = FakePlayerFactory.get(helper.getLevel(), new GameProfile(id("b3x"), "rt_b3x"));
			check(RecruitFilter.hits(satchel.side(), stranger) == helper.getLevel().getServer().isPvpAllowed(), "a stranger player and PvP "
					+ helper.getLevel().getServer().isPvpAllowed());
		}
		finally {
			board.removePlayerFromTeam(o.getName(), team);
			board.removePlayerFromTeam(friend.getName(), team);
			clear(spawned);
		}
		helper.succeed();
	}

	/* the blocks around rel within radius 5 */
	private static Map<BlockPos, BlockState> snapshot(GameTestHelper helper, BlockPos center) {
		Map<BlockPos, BlockState> m = new HashMap<>();
		for (BlockPos p : BlockPos.betweenClosed(center.offset(-5, -2, -5), center.offset(5, 4, 5))) {
			m.put(p.immutable(), helper.getBlockState(p));
		}
		return m;
	}

	private static List<String> changed(GameTestHelper helper, Map<BlockPos, BlockState> before) {
		List<String> out = new ArrayList<>();
		before.forEach((p, s) -> {
			if (helper.getBlockState(p) != s) {
				out.add(p.toShortString() + " " + s.getBlock() + " -> " + helper.getBlockState(p).getBlock());
			}
		});
		return out;
	}

	/* glass, dirt and a chest around rel (the blast spot is rel + 0.5, 0.3, 0.5) */
	private static void blocksAround(GameTestHelper helper, BlockPos rel) {
		helper.setBlock(rel.east(), Blocks.GLASS);
		helper.setBlock(rel.west(), Blocks.DIRT);
		helper.setBlock(rel.north(), Blocks.CHEST);
		helper.setBlock(rel.south(), Blocks.GLASS);
	}

	/* one blast at rel with the block keys and mobGriefing as given; restored after. Each block test has its own batch:
	 * a town hall's area (range 100) would cover the tests beside it */
	static List<String> blastBlocks(GameTestHelper helper, BlockPos rel, boolean breaks, boolean fire, boolean griefing, List<Entity> spawned) {
		NpcCombat sapper = npc(helper, "soldier", NpcRecruits.SAPPER, owner("blk"), 1.5, 1.5, spawned);
		Map<BlockPos, BlockState> before = snapshot(helper, rel);
		boolean oldBreaks = AWNPCStatics.sapperChargeBreaksBlocks, oldFire = AWNPCStatics.sapperChargeFire;
		GameRules.BooleanValue rule = helper.getLevel().getGameRules().getRule(GameRules.RULE_MOBGRIEFING);
		boolean oldRule = rule.get();
		try {
			AWNPCStatics.sapperChargeBreaksBlocks = breaks;
			AWNPCStatics.sapperChargeFire = fire;
			rule.set(griefing, helper.getLevel().getServer());
			satchelAt(helper, sapper, rel.getX() + 0.5, rel.getY() + 0.3, rel.getZ() + 0.5).explode();
		}
		finally {
			AWNPCStatics.sapperChargeBreaksBlocks = oldBreaks;
			AWNPCStatics.sapperChargeFire = oldFire;
			rule.set(oldRule, helper.getLevel().getServer());
		}
		return changed(helper, before);
	}

	/*
	 * Town halls left loaded by other tests (range 100) can cover this test's spot. For a blast "in the open" they are set
	 * aside (untracked) during the run and put back after; returns them.
	 */
	static List<TileTownHall> setAsideOtherHalls(GameTestHelper helper, BlockPos rel) {
		BlockPos at = helper.absolutePos(rel);
		List<TileTownHall> aside = new ArrayList<>(net.shadowmage.ancientwarfare.npc.borders.TownBorders.trackedForTests().stream()
				.filter(h -> h.getLevel() == helper.getLevel() && h.inArea(at)).toList());
		aside.forEach(net.shadowmage.ancientwarfare.npc.borders.TownBorders::untrack);
		return aside;
	}

	/* B4: blocks, default: nothing changes */
	@GameTest(template = TEMPLATE, batch = "recruit_satchel_satchelBlocksDefault")
	public static void satchelBlocksDefault(GameTestHelper helper) {
		List<Entity> spawned = new ArrayList<>();
		BlockPos at = new BlockPos(8, 0, 8);
		blocksAround(helper, at);
		List<String> changed = blastBlocks(helper, at, net.shadowmage.ancientwarfare.npc.AncientWarfareNPC.statics.sapperChargeBreaksBlocksValue.getDefault(), net.shadowmage.ancientwarfare.npc.AncientWarfareNPC.statics.sapperChargeFireValue.getDefault(), true, spawned);
		check(changed.isEmpty(), "blocks changed with the defaults: " + changed);
		clear(spawned);
		helper.succeed();
	}

	/* B5: blocks, key on, mobGriefing false: nothing changes */
	@GameTest(template = TEMPLATE, batch = "recruit_satchel_satchelBlocksNoGriefing")
	public static void satchelBlocksNoGriefing(GameTestHelper helper) {
		List<Entity> spawned = new ArrayList<>();
		BlockPos at = new BlockPos(8, 0, 8);
		blocksAround(helper, at);
		//in the open (other tests' town halls set aside), or a hall's area would keep the blocks for another reason
		List<TileTownHall> aside = setAsideOtherHalls(helper, at);
		List<String> changed;
		try {
			changed = blastBlocks(helper, at, true, true, false, spawned);
		}
		finally {
			aside.forEach(net.shadowmage.ancientwarfare.npc.borders.TownBorders::track);
		}
		check(changed.isEmpty(), "blocks changed with mobGriefing false: " + changed);
		clear(spawned);
		helper.succeed();
	}

	/* B6: key on, mobGriefing true, in the open: glass and dirt break, the chest stays, the capital hall and flag stay */
	@GameTest(template = TEMPLATE, batch = "recruit_satchel_satchelBlocksInTheOpen")
	public static void satchelBlocksInTheOpen(GameTestHelper helper) {
		List<Entity> spawned = new ArrayList<>();
		BlockPos at = new BlockPos(8, 0, 8);
		blocksAround(helper, at);
		helper.setBlock(at.east().east(), AWNPCBlocks.CAPITAL_HALL.get());
		helper.setBlock(at.west().west(), net.shadowmage.ancientwarfare.structure.init.AWStructureBlocks.PROTECTION_FLAG.get());
		List<TileTownHall> aside = setAsideOtherHalls(helper, at);
		List<String> changed;
		try {
			changed = blastBlocks(helper, at, true, false, true, spawned);
		}
		finally {
			aside.forEach(net.shadowmage.ancientwarfare.npc.borders.TownBorders::track);
		}
		BlockPos glass = helper.absolutePos(at.east());
		net.shadowmage.ancientwarfare.npc.recruit.SatchelBlast probe = new net.shadowmage.ancientwarfare.npc.recruit.SatchelBlast(
				RecruitFilter.Side.of(npc(helper, "soldier", NpcRecruits.SAPPER, owner("blk"), 1.5, 1.5, spawned)), helper.getLevel(), true);
		check(helper.getBlockState(at.east()).isAir() && helper.getBlockState(at.south()).isAir(), "the glass did not break in the open: changed " + changed
				+ "; glass now " + helper.getBlockState(at.east()) + ", mayBreak " + probe.mayBreak(glass, Blocks.GLASS.defaultBlockState())
				+ ", hall area " + net.shadowmage.ancientwarfare.npc.borders.TownBorders.inLoadedHallArea(helper.getLevel(), glass)
				+ ", capital " + net.shadowmage.ancientwarfare.npc.xmod.NpcXmod.structure().capitalAt(helper.getLevel(), glass).isPresent()
				+ ", structure " + net.shadowmage.ancientwarfare.npc.xmod.NpcXmod.structure().getStructureAt(helper.getLevel(), glass).isPresent());
		check(helper.getBlockState(at.north()).is(Blocks.CHEST), "the chest broke");
		check(helper.getBlockState(at.east().east()).is(AWNPCBlocks.CAPITAL_HALL.get()), "the capital hall broke");
		check(helper.getBlockState(at.west().west()).is(net.shadowmage.ancientwarfare.structure.init.AWStructureBlocks.PROTECTION_FLAG.get()), "the protection flag broke");
		clear(spawned);
		helper.succeed();
	}

	/* B6: inside a loaded town hall's area (own side and another side): nothing breaks */
	@GameTest(template = TEMPLATE, batch = "recruit_satchel_satchelBlocksInTownHallAreas")
	public static void satchelBlocksInTownHallAreas(GameTestHelper helper) {
		List<Entity> spawned = new ArrayList<>();
		List<TileTownHall> others = setAsideOtherHalls(helper, new BlockPos(8, 0, 8));
		try {
			for (Owner hallOwner : List.of(owner("blk"), owner("blk_other"))) {
				BlockPos at = new BlockPos(8, 0, 8);
				blocksAround(helper, at);
				helper.setBlock(new BlockPos(2, 0, 13), AWNPCBlocks.TOWN_HALL.get());
				TileTownHall hall = helper.getBlockEntity(new BlockPos(2, 0, 13));
				hall.setOwner(hallOwner);
				net.shadowmage.ancientwarfare.npc.borders.TownBorders.track(hall); //what its onLoad does a tick later
				check(hall.inArea(helper.absolutePos(at.east())), "the test glass is outside the hall's area (range " + hall.getRange() + ")");
				List<String> changed = blastBlocks(helper, at, true, true, true, spawned);
				check(changed.isEmpty(), "blocks changed inside the area of a hall of " + hallOwner.getName() + ": " + changed);
				net.shadowmage.ancientwarfare.npc.borders.TownBorders.untrack(hall);
				helper.setBlock(new BlockPos(2, 0, 13), Blocks.AIR);
			}
		}
		finally {
			others.forEach(net.shadowmage.ancientwarfare.npc.borders.TownBorders::track);
		}
		clear(spawned);
		helper.succeed();
	}

	/* B6: inside a capital and inside a recorded structure box: nothing breaks */
	@GameTest(template = TEMPLATE, batch = "recruit_satchel_satchelBlocksInCapitalAndStructure")
	public static void satchelBlocksInCapitalAndStructure(GameTestHelper helper) {
		List<Entity> spawned = new ArrayList<>();
		List<TileTownHall> others = setAsideOtherHalls(helper, new BlockPos(8, 0, 8));
		try {
			BlockPos at = new BlockPos(10, 0, 10);
			StructureEntry box = new StructureEntry(new StructureBB(helper.absolutePos(new BlockPos(0, -1, 0)), helper.absolutePos(new BlockPos(15, 10, 15))),
					"aw_gametest_satchel_box", 10, helper.absolutePos(BlockPos.ZERO).getX() >> 4, helper.absolutePos(BlockPos.ZERO).getZ() >> 4);
			try {
				StructureMap.get(helper.getLevel()).setGeneratedAt(helper.getLevel(), box.getBB().min.getX(), box.getBB().min.getZ(), box, false);
				blocksAround(helper, at);
				List<String> changed = blastBlocks(helper, at, true, true, true, spawned);
				check(changed.isEmpty(), "blocks changed inside a structure box: " + changed);
			}
			finally {
				CapitalClaimGameTests.retire(box);
			}
			StructureEntry capital = CapitalClaimGameTests.town(helper, null);
			try {
				blocksAround(helper, at);
				List<String> changed = blastBlocks(helper, at, true, true, true, spawned);
				check(changed.isEmpty(), "blocks changed inside a capital: " + changed);
			}
			finally {
				CapitalClaimGameTests.retire(capital);
			}
		}
		finally {
			others.forEach(net.shadowmage.ancientwarfare.npc.borders.TownBorders::track);
		}
		clear(spawned);
		helper.succeed();
	}

	/* B7: fire only with both keys on, and only where blocks may break */
	@GameTest(template = TEMPLATE, batch = "recruit_satchel_satchelFireOnlyWhereBlocksBreak")
	public static void satchelFireOnlyWhereBlocksBreak(GameTestHelper helper) {
		List<Entity> spawned = new ArrayList<>();
		BlockPos at = new BlockPos(8, 0, 8);
		List<String> fireOnly = blastBlocks(helper, at, false, true, true, spawned);
		check(fireOnly.isEmpty(), "fire without the block key: " + fireOnly);
		boolean anyFire = false;
		List<TileTownHall> aside = setAsideOtherHalls(helper, at);
		try {
			for (int i = 0; i < 4 && !anyFire; i++) {
				List<String> both = blastBlocks(helper, at, true, true, true, spawned);
				anyFire = both.stream().anyMatch(s -> s.contains("fire"));
			}
		}
		finally {
			aside.forEach(net.shadowmage.ancientwarfare.npc.borders.TownBorders::track);
		}
		check(anyFire, "no fire in 4 blasts with both keys on");
		clear(spawned);
		helper.succeed();
	}

	/* B9: a satchel held back past throw + 130 ticks is discarded without a blast on its next tick; never saved */
	@GameTest(template = TEMPLATE)
	public static void satchelLifetime(GameTestHelper helper) {
		List<Entity> spawned = new ArrayList<>();
		NpcCombat sapper = npc(helper, "soldier", NpcRecruits.SAPPER, owner("b9"), 1.5, 1.5, spawned);
		Mob victim = mob(helper, EntityType.VINDICATOR, 8.5, 8.5, spawned);
		SatchelCharge s = satchelAt(helper, sapper, 8.5, 0.2, 7.5);
		helper.getLevel().addFreshEntity(s);
		s.lie(s.position());
		check(!s.shouldBeSaved(), "the satchel would be saved");
		s.setThrownAt(helper.getLevel().getGameTime() - SatchelCharge.LIFETIME_TICKS - 1);
		s.tick();
		check(s.isRemoved(), "the satchel is still there after its lifetime");
		check(!hurt(victim), "the satchel went off after its lifetime");
		clear(spawned);
		helper.succeed();
	}

	/* B10: the satchel_charge item does nothing on use and a dispenser just drops it */
	@GameTest(template = TEMPLATE)
	public static void satchelItemDoesNothing(GameTestHelper helper) {
		Player p = FakePlayerFactory.get(helper.getLevel(), new GameProfile(id("b10"), "rt_b10"));
		ItemStack stack = new ItemStack(AWNPCItems.SATCHEL_CHARGE.get());
		p.setItemInHand(InteractionHand.MAIN_HAND, stack);
		InteractionResultHolder<ItemStack> r = stack.getItem().use(helper.getLevel(), p, InteractionHand.MAIN_HAND);
		check(!r.getResult().consumesAction() && r.getObject().getCount() == 1, "use: " + r.getResult());
		check(!net.minecraft.world.level.block.DispenserBlock.DISPENSER_REGISTRY.containsKey(stack.getItem()), "the satchel item has a dispenser behaviour");
		p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
		helper.succeed();
	}
}
