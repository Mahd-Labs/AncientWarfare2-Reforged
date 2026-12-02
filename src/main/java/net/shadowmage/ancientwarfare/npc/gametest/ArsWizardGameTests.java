package net.shadowmage.ancientwarfare.npc.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.npc.ai.owned.NpcAIRecruitAbility;
import net.shadowmage.ancientwarfare.npc.compat.arsnouveau.ArsWizardAbility;
import net.shadowmage.ancientwarfare.npc.config.AWNPCStatics;
import net.shadowmage.ancientwarfare.npc.entity.NpcCombat;
import net.shadowmage.ancientwarfare.npc.entity.NpcRecruits;
import net.shadowmage.ancientwarfare.npc.gamedata.CapitalRecruit;
import net.shadowmage.ancientwarfare.npc.recruit.RecruitAbilities;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/*
 * The Wizard's Ars Nouveau spell: who gets it, when it attacks, the self-heal, the cooldown from the spell's cost and
 * the glyph lists. Each test succeeds at once without Ars Nouveau (dev run -Pwith_arsnouveau=true runs them). Tests
 * that change the ability's settings set, act and restore inside one call, each in its own batch.
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class ArsWizardGameTests {
	private static final String TEMPLATE = "npc_empty";
	private static final String PROJECTILE = "ars_nouveau:glyph_projectile";
	private static final String HARM = "ars_nouveau:glyph_harm";

	private static void check(boolean condition, String message) {
		if (!condition) {
			throw new GameTestAssertException(message);
		}
	}

	private static boolean noArs(GameTestHelper helper, String name) {
		if (ModList.get().isLoaded("ars_nouveau")) {
			return false;
		}
		AncientWarfare.LOG.info("GameTest {} skipped: no Ars Nouveau", name);
		helper.succeed();
		return true;
	}

	private static void floor(GameTestHelper helper) {
		for (int x = 0; x < 16; x++) {
			for (int z = 0; z < 16; z++) {
				helper.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
			}
		}
	}

	private static ServerPlayer owner(GameTestHelper helper, String name) {
		ServerPlayer p = net.neoforged.neoforge.common.util.FakePlayerFactory.get(helper.getLevel(),
				new com.mojang.authlib.GameProfile(UUID.nameUUIDFromBytes(name.getBytes(StandardCharsets.UTF_8)), name));
		p.getInventory().clearContent();
		p.setGameMode(GameType.SURVIVAL);
		p.getAbilities().instabuild = false;
		return p;
	}

	/* a recruit of this kind placed from its item by the owner at this test position */
	private static NpcCombat place(GameTestHelper helper, ServerPlayer p, String kind, BlockPos at, boolean noAi) {
		Vec3 v = Vec3.atBottomCenterOf(helper.absolutePos(at));
		p.moveTo(v.x, v.y, v.z, 0, 90);
		p.setXRot(90);
		ItemStack item = CapitalRecruit.recruitItem(helper.getLevel(), kind, 1);
		p.setItemInHand(InteractionHand.MAIN_HAND, item);
		item.use(helper.getLevel(), p, InteractionHand.MAIN_HAND);
		List<NpcCombat> found = helper.getLevel().getEntitiesOfClass(NpcCombat.class, new AABB(helper.absolutePos(at)).inflate(1.5),
				n -> n.getOwner() != null && p.getUUID().equals(n.getOwner().getUUID()) && kind.equals(NpcRecruits.activeKind(n)));
		check(found.size() == 1, "the " + kind + " item placed " + found.size() + " NPCs at " + at);
		NpcCombat npc = found.get(0);
		npc.setNoAi(noAi);
		return npc;
	}

	private static Zombie zombie(GameTestHelper helper, BlockPos at) {
		Zombie zombie = EntityType.ZOMBIE.create(helper.getLevel());
		check(zombie != null, "no zombie");
		Vec3 v = Vec3.atBottomCenterOf(helper.absolutePos(at));
		zombie.moveTo(v.x, v.y, v.z, 90, 0);
		zombie.setNoAi(true);
		zombie.setPersistenceRequired();
		//no burning in daylight: only the spell may hurt it
		zombie.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.FIRE_RESISTANCE, 20 * 60, 0, false, false));
		helper.getLevel().addFreshEntity(zombie);
		return zombie;
	}

	private static long spellProjectiles(GameTestHelper helper) {
		return helper.getLevel().getEntities((Entity) null, new AABB(helper.absolutePos(BlockPos.ZERO)).inflate(32),
				e -> "ars_nouveau".equals(BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).getNamespace())
						&& BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).getPath().contains("spell_proj")).size();
	}

	/* the settings back to their defaults and the spells built again */
	private static void restore() {
		AWNPCStatics.wizardArsEnabled = true;
		AWNPCStatics.wizardArsAttackGlyphs = AWNPCStatics.WIZARD_ARS_ATTACK_DEFAULT;
		AWNPCStatics.wizardArsHealGlyphs = AWNPCStatics.WIZARD_ARS_HEAL_DEFAULT;
		AWNPCStatics.wizardArsHealBelow = 0.5D;
		AWNPCStatics.wizardArsCooldownBase = 6;
		AWNPCStatics.wizardArsCooldownPerCost = 1;
		ArsWizardAbility.rebuild();
	}

	// T1: with Ars the Wizard's ability is the Ars one, id "ars"; with the Ars switch off its id is "hex"
	@GameTest(template = TEMPLATE, batch = "arsWizardRegistered")
	public static void arsWizardRegistered(GameTestHelper helper) {
		if (noArs(helper, "arsWizardRegistered")) {
			return;
		}
		try {
			restore();
			check(RecruitAbilities.forKind(NpcRecruits.WIZARD).orElse(null) == ArsWizardAbility.INSTANCE,
					"forKind(wizard) is " + RecruitAbilities.forKind(NpcRecruits.WIZARD).orElse(null) + ", not the Ars ability");
			check("ars".equals(ArsWizardAbility.INSTANCE.id()), "id with Ars on is " + ArsWizardAbility.INSTANCE.id());
			AWNPCStatics.wizardArsEnabled = false;
			check("hex".equals(ArsWizardAbility.INSTANCE.id()), "id with the Ars switch off is " + ArsWizardAbility.INSTANCE.id());
			check(ArsWizardAbility.INSTANCE.cooldownTicks() == net.shadowmage.ancientwarfare.npc.recruit.HexAbility.INSTANCE.cooldownTicks(),
					"cooldown with the Ars switch off is " + ArsWizardAbility.INSTANCE.cooldownTicks() + ", not Hex's");
		}
		finally {
			restore();
		}
		helper.succeed();
	}

	// T2: a placed Wizard with a zombie 10 blocks away in sight casts within two checks, and the zombie is hurt
	@GameTest(template = TEMPLATE, timeoutTicks = 120, batch = "arsWizardAttack")
	public static void arsWizardAttacksAZombieAt10(GameTestHelper helper) {
		if (noArs(helper, "arsWizardAttacksAZombieAt10")) {
			return;
		}
		restore();
		floor(helper);
		NpcCombat wizard = place(helper, owner(helper, "aw_ars_attack"), NpcRecruits.WIZARD, new BlockPos(2, 2, 7), false);
		Zombie zombie = zombie(helper, new BlockPos(12, 2, 7));
		float start = zombie.getHealth();
		wizard.setTarget(zombie);
		long[] firstSpell = {-1};
		long[] arrows = {0};
		helper.onEachTick(() -> {
			if (firstSpell[0] < 0 && spellProjectiles(helper) > 0) {
				firstSpell[0] = helper.getTick();
			}
			arrows[0] += helper.getLevel().getEntitiesOfClass(AbstractArrow.class, new AABB(helper.absolutePos(BlockPos.ZERO)).inflate(24)).size();
		});
		helper.succeedWhen(() -> {
			check(firstSpell[0] >= 0, "no Ars spell projectile yet; last cast \"" + ArsWizardAbility.INSTANCE.lastCast() + "\", zombie health " + zombie.getHealth());
			check(firstSpell[0] <= 2 * NpcAIRecruitAbility.CHECK_TICKS + 2, "the first spell projectile came at tick " + firstSpell[0] + ", later than two checks");
			check(zombie.getHealth() <= start - 2F, "zombie health " + zombie.getHealth() + " of " + start + " after the spell at tick " + firstSpell[0]);
			check(arrows[0] == 0, "arrow ticks seen: " + arrows[0] + " (the hurt may be an arrow's)");
			AncientWarfare.LOG.info("GameTest arsWizardAttacksAZombieAt10: spell at tick {}, zombie {} -> {}, cooldown {}", firstSpell[0], start,
					zombie.getHealth(), wizard.recruitAbilityState().cooldown);
			wizard.discard();
			zombie.discard();
		});
	}

	// T3: no cast at 17 blocks or behind a wall; at 10 in the open it may
	@GameTest(template = TEMPLATE, batch = "arsWizardRange")
	public static void arsWizardRangeAndSight(GameTestHelper helper) {
		if (noArs(helper, "arsWizardRangeAndSight")) {
			return;
		}
		restore();
		floor(helper);
		NpcCombat wizard = place(helper, owner(helper, "aw_ars_range"), NpcRecruits.WIZARD, new BlockPos(0, 2, 2), true);
		Zombie near = zombie(helper, new BlockPos(10, 2, 2));
		Zombie far = zombie(helper, new BlockPos(17, 2, 2));
		ArsWizardAbility a = ArsWizardAbility.INSTANCE;
		check(a.canUse(wizard, near), "no cast at 10 blocks in the open");
		check(!a.canUse(wizard, far), "cast allowed at " + String.format("%.1f", wizard.distanceTo(far)) + " blocks");
		for (int y = 2; y <= 4; y++) {
			for (int z = 0; z <= 4; z++) {
				helper.setBlock(new BlockPos(5, y, z), Blocks.STONE);
			}
		}
		check(!a.canUse(wizard, near), "cast allowed at 10 blocks behind a stone wall");
		wizard.discard();
		near.discard();
		far.discard();
		helper.succeed();
	}

	// T4: no cast while a same-side soldier is within 2 blocks of the zombie
	@GameTest(template = TEMPLATE, batch = "arsWizardAlly")
	public static void arsWizardAllyNearTarget(GameTestHelper helper) {
		if (noArs(helper, "arsWizardAllyNearTarget")) {
			return;
		}
		restore();
		floor(helper);
		ServerPlayer p = owner(helper, "aw_ars_ally");
		NpcCombat wizard = place(helper, p, NpcRecruits.WIZARD, new BlockPos(2, 2, 7), true);
		Zombie zombie = zombie(helper, new BlockPos(12, 2, 7));
		check(ArsWizardAbility.INSTANCE.canUse(wizard, zombie), "no cast before the soldier is placed");
		NpcCombat knight = place(helper, p, NpcRecruits.KNIGHT, new BlockPos(12, 2, 8), true);
		check(!ArsWizardAbility.INSTANCE.canUse(wizard, zombie), "cast allowed with a same-side Knight " + String.format("%.1f", knight.distanceTo(zombie))
				+ " blocks from the zombie");
		wizard.discard();
		knight.discard();
		zombie.discard();
		helper.succeed();
	}

	// T8: below half health the Wizard heals itself; above it attacks; with no heal glyphs it attacks
	@GameTest(template = TEMPLATE, timeoutTicks = 100, batch = "arsWizardHeal")
	public static void arsWizardHealsItselfBelowHalf(GameTestHelper helper) {
		if (noArs(helper, "arsWizardHealsItselfBelowHalf")) {
			return;
		}
		restore();
		floor(helper);
		NpcCombat wizard = place(helper, owner(helper, "aw_ars_heal"), NpcRecruits.WIZARD, new BlockPos(2, 2, 7), true);
		Zombie zombie = zombie(helper, new BlockPos(12, 2, 7));
		ArsWizardAbility a = ArsWizardAbility.INSTANCE;
		float max = wizard.getMaxHealth();
		// 60 %: attack
		wizard.setHealth(max * 0.6F);
		check(a.canUse(wizard, zombie), "no cast at 60 % health");
		a.use(wizard, zombie);
		check("attack".equals(a.lastCast()), "at 60 % health it cast \"" + a.lastCast() + "\", not the attack");
		// empty heal list at 40 %: attack
		try {
			AWNPCStatics.wizardArsHealGlyphs = List.of();
			ArsWizardAbility.rebuild();
			wizard.setHealth(max * 0.4F);
			check(a.canUse(wizard, zombie), "no cast at 40 % health with no heal glyphs");
			a.use(wizard, zombie);
			check("attack".equals(a.lastCast()), "with no heal glyphs at 40 % it cast \"" + a.lastCast() + "\", not the attack");
		}
		finally {
			restore();
		}
		// 40 %: heal, and the health rises
		wizard.setHealth(max * 0.4F);
		float before = wizard.getHealth();
		check(a.canUse(wizard, zombie), "no cast at 40 % health");
		a.use(wizard, zombie);
		check("heal".equals(a.lastCast()), "at 40 % health it cast \"" + a.lastCast() + "\", not the heal");
		helper.succeedWhen(() -> {
			check(wizard.getHealth() > before, "Wizard health " + wizard.getHealth() + " after the heal, was " + before + " of " + max);
			AncientWarfare.LOG.info("GameTest arsWizardHealsItselfBelowHalf: health {} -> {} of {}", before, wizard.getHealth(), max);
			wizard.discard();
			zombie.discard();
		});
	}

	// T9: the cooldown after a cast is 20 x (base + ceil(cost / 10) x per cost): 180 for the attack, 240 for the heal
	@GameTest(template = TEMPLATE, batch = "arsWizardCooldown")
	public static void arsWizardCooldownFromCost(GameTestHelper helper) {
		if (noArs(helper, "arsWizardCooldownFromCost")) {
			return;
		}
		floor(helper);
		NpcCombat wizard = place(helper, owner(helper, "aw_ars_cooldown"), NpcRecruits.WIZARD, new BlockPos(2, 2, 7), true);
		Zombie zombie = zombie(helper, new BlockPos(12, 2, 7));
		ArsWizardAbility a = ArsWizardAbility.INSTANCE;
		try {
			restore();
			check(ArsWizardAbility.spellCost(false) == 25, "attack spell cost " + ArsWizardAbility.spellCost(false) + ", expected 25");
			check(ArsWizardAbility.spellCost(true) == 60, "heal spell cost " + ArsWizardAbility.spellCost(true) + ", expected 60");
			NpcAIRecruitAbility.fire(wizard, a, zombie);
			check("attack".equals(a.lastCast()), "full health cast \"" + a.lastCast() + "\"");
			check(wizard.recruitAbilityState().cooldown == 180, "cooldown after the attack " + wizard.recruitAbilityState().cooldown + ", expected 180");
			wizard.setHealth(wizard.getMaxHealth() * 0.4F);
			NpcAIRecruitAbility.fire(wizard, a, zombie);
			check("heal".equals(a.lastCast()), "40 % health cast \"" + a.lastCast() + "\"");
			check(wizard.recruitAbilityState().cooldown == 240, "cooldown after the heal " + wizard.recruitAbilityState().cooldown + ", expected 240");
			AWNPCStatics.wizardArsCooldownPerCost = 0;
			wizard.setHealth(wizard.getMaxHealth());
			NpcAIRecruitAbility.fire(wizard, a, zombie);
			check(wizard.recruitAbilityState().cooldown == 120, "cooldown with 0 per cost " + wizard.recruitAbilityState().cooldown + ", expected the base 120");
		}
		finally {
			restore();
		}
		wizard.discard();
		zombie.discard();
		helper.succeed();
	}

	// T10 (lists): unknown ids are dropped with one warning each; a list without a cast method first falls back to Hex
	@GameTest(template = TEMPLATE, batch = "arsWizardGlyphs")
	public static void arsWizardGlyphLists(GameTestHelper helper) {
		if (noArs(helper, "arsWizardGlyphLists")) {
			return;
		}
		try {
			restore();
			check(ArsWizardAbility.warnings().isEmpty(), "warnings with the default lists: " + ArsWizardAbility.warnings());
			check(ArsWizardAbility.spellIds(false).equals(List.of(PROJECTILE, HARM)), "default attack spell " + ArsWizardAbility.spellIds(false));
			AWNPCStatics.wizardArsAttackGlyphs = List.of(PROJECTILE, "ars_nouveau:glyph_no_such_glyph", "Not A Glyph!", HARM);
			ArsWizardAbility.rebuild();
			List<String> warnings = ArsWizardAbility.warnings();
			check(warnings.size() == 2, "expected 2 warnings (unknown id, not an id), got " + warnings);
			check(ArsWizardAbility.spellIds(false).equals(List.of(PROJECTILE, HARM)), "attack spell after dropping " + ArsWizardAbility.spellIds(false));
			check("ars".equals(ArsWizardAbility.INSTANCE.id()), "id after dropping two entries " + ArsWizardAbility.INSTANCE.id());
			AWNPCStatics.wizardArsAttackGlyphs = List.of(HARM, PROJECTILE);
			ArsWizardAbility.rebuild();
			check(ArsWizardAbility.spellIds(false).isEmpty(), "attack spell without a cast method first " + ArsWizardAbility.spellIds(false));
			check("hex".equals(ArsWizardAbility.INSTANCE.id()), "id without a cast method first " + ArsWizardAbility.INSTANCE.id());
			check(ArsWizardAbility.warnings().size() == 1, "warnings without a cast method first " + ArsWizardAbility.warnings());
			AWNPCStatics.wizardArsAttackGlyphs = List.of("ars_nouveau:glyph_no_such_glyph");
			ArsWizardAbility.rebuild();
			check("hex".equals(ArsWizardAbility.INSTANCE.id()), "id with no glyph found " + ArsWizardAbility.INSTANCE.id());
		}
		finally {
			restore();
		}
		helper.succeed();
	}

	/* a spell's harm reaches the zombie only through this lane: NoAI Wizard at x 1, friend at x 6, zombie at x 12 */
	// no cast while the Wizard's own Knight stands in the spell's straight line to the zombie; a cast once it steps aside
	@GameTest(template = TEMPLATE, batch = "arsWizardKnightOnLine")
	public static void arsWizardWaitsWhileOwnKnightIsOnTheLine(GameTestHelper helper) {
		if (noArs(helper, "arsWizardWaitsWhileOwnKnightIsOnTheLine")) {
			return;
		}
		restore();
		floor(helper);
		ServerPlayer p = owner(helper, "aw_ars_knight_line");
		NpcCombat wizard = place(helper, p, NpcRecruits.WIZARD, new BlockPos(1, 2, 7), true);
		Zombie zombie = zombie(helper, new BlockPos(12, 2, 7));
		NpcCombat knight = place(helper, p, NpcRecruits.KNIGHT, new BlockPos(6, 2, 7), true);
		check(!ArsWizardAbility.INSTANCE.canUse(wizard, zombie), "cast allowed with the Wizard's own Knight on the line");
		Vec3 aside = Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(6, 2, 11)));
		knight.teleportTo(aside.x, aside.y, aside.z);
		check(ArsWizardAbility.INSTANCE.canUse(wizard, zombie), "no cast after the Knight stepped aside");
		wizard.discard();
		knight.discard();
		zombie.discard();
		helper.succeed();
	}

	private static LivingEntity friendIn(GameTestHelper helper, ServerPlayer p, String what, int z) {
		BlockPos at = new BlockPos(6, 2, z);
		Vec3 v = Vec3.atBottomCenterOf(helper.absolutePos(at));
		LivingEntity e = switch (what) {
			case "knight" -> place(helper, p, NpcRecruits.KNIGHT, at, true);
			case "villager" -> EntityType.VILLAGER.create(helper.getLevel());
			case "iron_golem" -> EntityType.IRON_GOLEM.create(helper.getLevel());
			default -> EntityType.ARMOR_STAND.create(helper.getLevel());
		};
		check(e != null, "no " + what);
		if (!"knight".equals(what)) {
			e.moveTo(v.x, v.y, v.z, 90, 0);
			if (e instanceof net.minecraft.world.entity.Mob mob) {
				mob.setNoAi(true);
				mob.setPersistenceRequired();
			}
			helper.getLevel().addFreshEntity(e);
		}
		return e;
	}

	// T5: a cast whose projectile meets a same-side soldier, a villager, an iron golem or an armour stand hurts none of them
	@GameTest(template = TEMPLATE, timeoutTicks = 100, batch = "arsWizardFriends")
	public static void arsWizardSparesFriendsInTheLine(GameTestHelper helper) {
		if (noArs(helper, "arsWizardSparesFriendsInTheLine")) {
			return;
		}
		restore();
		floor(helper);
		ServerPlayer p = owner(helper, "aw_ars_friends");
		String[] kinds = {"knight", "villager", "iron_golem", "armor_stand"};
		List<LivingEntity> friends = new ArrayList<>();
		Map<LivingEntity, Float> health = new HashMap<>();
		List<Entity> others = new ArrayList<>();
		int stoppedBefore = net.shadowmage.ancientwarfare.npc.compat.arsnouveau.ArsWizardEvents.stopped;
		for (int i = 0; i < kinds.length; i++) {
			int z = 1 + i * 4;
			NpcCombat wizard = place(helper, p, NpcRecruits.WIZARD, new BlockPos(1, 2, z), true);
			LivingEntity friend = friendIn(helper, p, kinds[i], z);
			Zombie zombie = zombie(helper, new BlockPos(12, 2, z));
			friends.add(friend);
			health.put(friend, friend.getHealth());
			others.add(wizard);
			others.add(zombie);
			ArsWizardAbility.INSTANCE.use(wizard, zombie);
			check("attack".equals(ArsWizardAbility.INSTANCE.lastCast()), kinds[i] + " lane: cast \"" + ArsWizardAbility.INSTANCE.lastCast() + "\"");
		}
		helper.runAfterDelay(60, () -> {
			List<String> hurt = new ArrayList<>();
			for (int i = 0; i < kinds.length; i++) {
				LivingEntity f = friends.get(i);
				if (!f.isAlive() || f.getHealth() < health.get(f) || !f.getActiveEffects().isEmpty()) {
					hurt.add(kinds[i] + " alive " + f.isAlive() + " health " + health.get(f) + " -> " + f.getHealth() + " effects " + f.getActiveEffects());
				}
			}
			int stopped = net.shadowmage.ancientwarfare.npc.compat.arsnouveau.ArsWizardEvents.stopped - stoppedBefore;
			check(hurt.isEmpty(), "friends hurt by the Wizard's spell: " + hurt + "; effects stopped " + stopped);
			check(stopped >= kinds.length, "only " + stopped + " spell effects were stopped for " + kinds.length + " friends in the line (did the spells meet them?)");
			AncientWarfare.LOG.info("GameTest arsWizardSparesFriendsInTheLine: effects stopped {}, friends unhurt {}", stopped, List.of(kinds));
			friends.forEach(Entity::discard);
			others.forEach(Entity::discard);
			helper.succeed();
		});
	}

	// T6: the attack spell at a block changes no block, and the effect on the block is stopped
	@GameTest(template = TEMPLATE, timeoutTicks = 100, batch = "arsWizardBlock")
	public static void arsWizardSpellAtABlockChangesNothing(GameTestHelper helper) {
		if (noArs(helper, "arsWizardSpellAtABlockChangesNothing")) {
			return;
		}
		restore();
		floor(helper);
		NpcCombat wizard = place(helper, owner(helper, "aw_ars_block"), NpcRecruits.WIZARD, new BlockPos(1, 2, 7), true);
		Zombie zombie = zombie(helper, new BlockPos(12, 2, 7));
		for (int y = 2; y <= 5; y++) {
			for (int z = 4; z <= 10; z++) {
				helper.setBlock(new BlockPos(7, y, z), Blocks.OAK_PLANKS);
			}
		}
		Map<BlockPos, net.minecraft.world.level.block.state.BlockState> before = new HashMap<>();
		for (BlockPos q : BlockPos.betweenClosed(helper.absolutePos(new BlockPos(0, 1, 0)), helper.absolutePos(new BlockPos(15, 8, 15)))) {
			before.put(q.immutable(), helper.getLevel().getBlockState(q));
		}
		int blockStopsBefore = net.shadowmage.ancientwarfare.npc.compat.arsnouveau.ArsWizardEvents.blockHitsStopped;
		ArsWizardAbility.INSTANCE.use(wizard, zombie);
		helper.runAfterDelay(60, () -> {
			List<String> changed = new ArrayList<>();
			before.forEach((q, state) -> {
				if (helper.getLevel().getBlockState(q) != state && changed.size() < 10) {
					changed.add(q + " " + state + " -> " + helper.getLevel().getBlockState(q));
				}
			});
			int stops = net.shadowmage.ancientwarfare.npc.compat.arsnouveau.ArsWizardEvents.blockHitsStopped - blockStopsBefore;
			check(changed.isEmpty(), "blocks changed: " + changed);
			check(stops >= 1, "no spell effect on a block was stopped (block stops " + stops + ")");
			check(zombie.getHealth() >= zombie.getMaxHealth(), "the zombie behind the wall was hurt: " + zombie.getHealth());
			AncientWarfare.LOG.info("GameTest arsWizardSpellAtABlockChangesNothing: block effects stopped {}, {} blocks unchanged", stops, before.size());
			wizard.discard();
			zombie.discard();
			helper.succeed();
		});
	}

	// T7: after a hit the zombie's attacker is the Wizard; a kill is credited to the Wizard, not to a fake player
	@GameTest(template = TEMPLATE, timeoutTicks = 100, batch = "arsWizardSource")
	public static void arsWizardIsTheAttacker(GameTestHelper helper) {
		if (noArs(helper, "arsWizardIsTheAttacker")) {
			return;
		}
		restore();
		floor(helper);
		ServerPlayer p = owner(helper, "aw_ars_source");
		NpcCombat wizard = place(helper, p, NpcRecruits.WIZARD, new BlockPos(1, 2, 3), true);
		Zombie zombie = zombie(helper, new BlockPos(11, 2, 3));
		NpcCombat killer = place(helper, p, NpcRecruits.WIZARD, new BlockPos(1, 2, 11), true);
		Zombie victim = zombie(helper, new BlockPos(11, 2, 11));
		victim.setHealth(1F);
		float start = zombie.getHealth();
		net.shadowmage.ancientwarfare.npc.compat.arsnouveau.ArsWizardEvents.lastDamageType = "";
		ArsWizardAbility.INSTANCE.use(wizard, zombie);
		ArsWizardAbility.INSTANCE.use(killer, victim);
		helper.succeedWhen(() -> {
			check(zombie.getHealth() < start, "zombie not hit yet: " + zombie.getHealth());
			check(zombie.getLastHurtByMob() == wizard, "zombie lastHurtByMob " + zombie.getLastHurtByMob() + ", not the Wizard");
			check(!victim.isAlive(), "the 1-health zombie is still alive: " + victim.getHealth());
			LivingEntity credit = victim.getKillCredit();
			check(credit == killer, "kill credit " + credit + ", not the Wizard");
			check(!(victim.getLastHurtByMob() instanceof net.minecraft.world.entity.player.Player), "a player hurt the victim last: " + victim.getLastHurtByMob());
			String type = net.shadowmage.ancientwarfare.npc.compat.arsnouveau.ArsWizardEvents.lastDamageType;
			check(type.startsWith("ars_nouveau:"), "the spell's damage type is \"" + type + "\", not Ars's own");
			AncientWarfare.LOG.info("GameTest arsWizardIsTheAttacker: zombie {} -> {}, lastHurtByMob {}, kill credit {}, damage type {}", start, zombie.getHealth(),
					zombie.getLastHurtByMob(), credit, type);
			wizard.discard();
			killer.discard();
			zombie.discard();
		});
	}

	// R10: a spell in flight from a Wizard that is gone by the hit hurts nobody
	@GameTest(template = TEMPLATE, timeoutTicks = 100, batch = "arsWizardGone")
	public static void arsWizardSpellOfAGoneWizardHurtsNobody(GameTestHelper helper) {
		if (noArs(helper, "arsWizardSpellOfAGoneWizardHurtsNobody")) {
			return;
		}
		restore();
		floor(helper);
		NpcCombat wizard = place(helper, owner(helper, "aw_ars_gone"), NpcRecruits.WIZARD, new BlockPos(1, 2, 7), true);
		Zombie zombie = zombie(helper, new BlockPos(13, 2, 7));
		float start = zombie.getHealth();
		int stoppedBefore = net.shadowmage.ancientwarfare.npc.compat.arsnouveau.ArsWizardEvents.stopped;
		ArsWizardAbility.INSTANCE.use(wizard, zombie);
		helper.runAfterDelay(2, wizard::discard);
		helper.runAfterDelay(60, () -> {
			int stopped = net.shadowmage.ancientwarfare.npc.compat.arsnouveau.ArsWizardEvents.stopped - stoppedBefore;
			check(zombie.getHealth() >= start, "the zombie was hurt by a gone Wizard's spell: " + start + " -> " + zombie.getHealth());
			check(stopped >= 1, "no effect was stopped (did the spell reach the zombie?)");
			zombie.discard();
			helper.succeed();
		});
	}

	// T10 (allowed list): glyphs off the list are dropped with one warning each; each allowed glyph is kept
	@GameTest(template = TEMPLATE, batch = "arsWizardAllowed")
	public static void arsWizardAllowedGlyphs(GameTestHelper helper) {
		if (noArs(helper, "arsWizardAllowedGlyphs")) {
			return;
		}
		List<String> refused = List.of("ars_nouveau:glyph_break", "ars_nouveau:glyph_freeze", "ars_nouveau:glyph_gravity", "ars_nouveau:glyph_hex", "ars_nouveau:wololo");
		List<String> effects = List.of("ars_nouveau:glyph_harm", "ars_nouveau:glyph_heal", "ars_nouveau:glyph_wither", "ars_nouveau:glyph_wind_shear");
		List<String> kept = new ArrayList<>();
		List<String> invalid = new ArrayList<>();
		try {
			restore();
			check(ArsWizardAbility.ALLOWED.size() == 18, "allowed list has " + ArsWizardAbility.ALLOWED.size() + " ids");
			List<String> list = new ArrayList<>(List.of(PROJECTILE));
			list.addAll(refused);
			list.add(HARM);
			AWNPCStatics.wizardArsAttackGlyphs = list;
			ArsWizardAbility.rebuild();
			List<String> warnings = ArsWizardAbility.warnings();
			check(warnings.size() == refused.size(), "expected " + refused.size() + " warnings, got " + warnings);
			for (String id : refused) {
				check(warnings.stream().anyMatch(w -> w.contains(id + " is not allowed")), "no 'not allowed' warning for " + id + ": " + warnings);
			}
			check(ArsWizardAbility.spellIds(false).equals(List.of(PROJECTILE, HARM)), "attack spell after refusing " + ArsWizardAbility.spellIds(false));
			for (String id : ArsWizardAbility.ALLOWED.stream().sorted().toList()) {
				List<String> l;
				//the heal glyphs go in the heal spell, which starts with glyph_self (an attack may not heal)
				boolean healList = id.equals("ars_nouveau:glyph_self") || id.equals("ars_nouveau:glyph_heal");
				if (healList) {
					l = List.of("ars_nouveau:glyph_self", "ars_nouveau:glyph_heal");
				}
				else if (id.equals(PROJECTILE)) {
					l = List.of(id, HARM);
				}
				else if (effects.contains(id)) {
					l = List.of(PROJECTILE, id);
				}
				else {
					l = List.of(PROJECTILE, HARM, id);
				}
				restore();
				if (healList) {
					AWNPCStatics.wizardArsHealGlyphs = l;
				}
				else {
					AWNPCStatics.wizardArsAttackGlyphs = l;
				}
				ArsWizardAbility.rebuild();
				List<String> w = ArsWizardAbility.warnings();
				check(w.stream().noneMatch(x -> x.contains("not allowed") || x.contains("no Ars Nouveau glyph")), id + " refused: " + w);
				if (ArsWizardAbility.spellIds(healList).contains(id)) {
					check(w.isEmpty(), id + " kept but warned: " + w);
					kept.add(id);
				}
				else {
					check(w.size() == 1 && w.get(0).contains("not a valid"), id + " in " + l + " neither kept nor an invalid spell: " + w);
					invalid.add(String.join("+", l));
				}
			}
		}
		finally {
			restore();
		}
		AncientWarfare.LOG.info("GameTest arsWizardAllowedGlyphs: kept {} {}, invalid spells (fall back) {}", kept.size(), kept, invalid);
		helper.succeed();
	}

	// T11: without Ars Nouveau the Wizard has Hex, its tooltip says Hex, and the Ars compat never ran (normal run)
	@GameTest(template = TEMPLATE, batch = "arsWizardWithoutArs")
	public static void wizardWithoutArsIsHex(GameTestHelper helper) {
		if (ModList.get().isLoaded("ars_nouveau")) {
			AncientWarfare.LOG.info("GameTest wizardWithoutArsIsHex skipped: Ars Nouveau is loaded");
			helper.succeed();
			return;
		}
		check(RecruitAbilities.forKind(NpcRecruits.WIZARD).orElse(null) == net.shadowmage.ancientwarfare.npc.recruit.HexAbility.INSTANCE,
				"forKind(wizard) without Ars is " + RecruitAbilities.forKind(NpcRecruits.WIZARD).orElse(null));
		List<net.minecraft.network.chat.Component> lines = net.shadowmage.ancientwarfare.npc.item.ItemNpcSpawner.abilityLines(NpcRecruits.WIZARD);
		check(!lines.isEmpty() && lines.get(0).getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents t
				&& t.getArgs().length == 1 && t.getArgs()[0] instanceof net.minecraft.network.chat.Component c
				&& c.getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents n && n.getKey().equals("guistrings.recruit.ability.hex"),
				"Wizard tooltip without Ars " + lines);
		check(!net.shadowmage.ancientwarfare.npc.compat.arsnouveau.ArsNouveauCompat.initialized, "the Ars compat ran without Ars Nouveau");
		helper.succeed();
	}

	// T12: the NPC screen data carries the server's ability id: "ars" with Ars Nouveau, "hex" without
	@GameTest(template = TEMPLATE, batch = "arsWizardScreenId")
	public static void wizardScreenDataCarriesAbilityId(GameTestHelper helper) {
		boolean ars = ModList.get().isLoaded("ars_nouveau");
		if (ars) {
			restore();
		}
		floor(helper);
		NpcCombat wizard = place(helper, owner(helper, "aw_ars_screen"), NpcRecruits.WIZARD, new BlockPos(2, 2, 7), true);
		net.minecraft.nbt.CompoundTag tag = net.shadowmage.ancientwarfare.npc.container.ContainerNpcInventory.abilityData(wizard);
		check(tag != null, "no ability data for a Wizard");
		String expected = ars ? "ars" : "hex";
		check(expected.equals(tag.getString("abilityId")), "abilityId " + tag.getString("abilityId") + ", expected " + expected);
		net.minecraft.network.chat.Component line = RecruitAbilities.screenLine(tag.getString("abilityId"), 0, false);
		check(line != null && line.getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents t
				&& t.getArgs()[0] instanceof net.minecraft.network.chat.Component c
				&& c.getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents n && n.getKey().equals("guistrings.recruit.ability." + expected),
				"screen line from the id " + line);
		wizard.discard();
		helper.succeed();
	}

	// spell shapes: the attack may not be cast on the Wizard or heal; the heal must be cast on the Wizard and may not hurt
	@GameTest(template = TEMPLATE, batch = "arsWizardShapes")
	public static void arsWizardSpellShapes(GameTestHelper helper) {
		if (noArs(helper, "arsWizardSpellShapes")) {
			return;
		}
		String self = "ars_nouveau:glyph_self";
		String heal = "ars_nouveau:glyph_heal";
		List<String> faults = new ArrayList<>();
		try {
			restore();
			check(ArsWizardAbility.warnings().isEmpty() && !ArsWizardAbility.spellIds(false).isEmpty() && !ArsWizardAbility.spellIds(true).isEmpty(),
					"default spells " + ArsWizardAbility.spellIds(false) + " / " + ArsWizardAbility.spellIds(true) + ", warnings " + ArsWizardAbility.warnings());
			// each case on its own, all reported together
			for (List<String> attack : List.of(List.of(self, HARM), List.of(PROJECTILE, heal))) {
				restore();
				AWNPCStatics.wizardArsAttackGlyphs = attack;
				ArsWizardAbility.rebuild();
				if (!ArsWizardAbility.spellIds(false).isEmpty() || !"hex".equals(ArsWizardAbility.INSTANCE.id()) || ArsWizardAbility.warnings().size() != 1) {
					faults.add("attack " + attack + " built " + ArsWizardAbility.spellIds(false) + ", id " + ArsWizardAbility.INSTANCE.id() + ", warnings " + ArsWizardAbility.warnings());
				}
			}
			for (List<String> healList : List.of(List.of(PROJECTILE, heal), List.of(self, HARM))) {
				restore();
				AWNPCStatics.wizardArsHealGlyphs = healList;
				ArsWizardAbility.rebuild();
				if (!ArsWizardAbility.spellIds(true).isEmpty() || ArsWizardAbility.warnings().size() != 1 || !"ars".equals(ArsWizardAbility.INSTANCE.id())) {
					faults.add("heal " + healList + " built " + ArsWizardAbility.spellIds(true) + ", id " + ArsWizardAbility.INSTANCE.id() + ", warnings " + ArsWizardAbility.warnings());
				}
			}
		}
		finally {
			restore();
		}
		check(faults.isEmpty(), "spells of the wrong shape were built: " + faults);
		helper.succeed();
	}

	// a list Ars itself refuses at cast (two cast methods) is switched off at build with one warning: attack falls back to Hex, heal to none
	@GameTest(template = TEMPLATE, batch = "arsWizardArsRefuses")
	public static void arsWizardSpellArsRefuses(GameTestHelper helper) {
		if (noArs(helper, "arsWizardSpellArsRefuses")) {
			return;
		}
		String self = "ars_nouveau:glyph_self";
		String heal = "ars_nouveau:glyph_heal";
		List<String> faults = new ArrayList<>();
		try {
			restore();
			if (!ArsWizardAbility.warnings().isEmpty() || ArsWizardAbility.spellIds(false).isEmpty() || ArsWizardAbility.spellIds(true).isEmpty()
					|| !"ars".equals(ArsWizardAbility.INSTANCE.id())) {
				faults.add("defaults built " + ArsWizardAbility.spellIds(false) + " / " + ArsWizardAbility.spellIds(true) + ", id "
						+ ArsWizardAbility.INSTANCE.id() + ", warnings " + ArsWizardAbility.warnings());
			}
			List<String> attack = List.of(PROJECTILE, HARM, self, HARM);
			restore();
			AWNPCStatics.wizardArsAttackGlyphs = attack;
			ArsWizardAbility.rebuild();
			AncientWarfare.LOG.info("arsWizardSpellArsRefuses: attack {} -> {}, id {}, warnings {}", attack, ArsWizardAbility.spellIds(false),
					ArsWizardAbility.INSTANCE.id(), ArsWizardAbility.warnings());
			if (!ArsWizardAbility.spellIds(false).isEmpty() || !"hex".equals(ArsWizardAbility.INSTANCE.id()) || ArsWizardAbility.warnings().size() != 1) {
				faults.add("attack " + attack + " built " + ArsWizardAbility.spellIds(false) + ", id " + ArsWizardAbility.INSTANCE.id() + ", warnings " + ArsWizardAbility.warnings());
			}
			List<String> healList = List.of(self, heal, self, heal);
			restore();
			AWNPCStatics.wizardArsHealGlyphs = healList;
			ArsWizardAbility.rebuild();
			AncientWarfare.LOG.info("arsWizardSpellArsRefuses: heal {} -> {}, id {}, warnings {}", healList, ArsWizardAbility.spellIds(true),
					ArsWizardAbility.INSTANCE.id(), ArsWizardAbility.warnings());
			if (!ArsWizardAbility.spellIds(true).isEmpty() || !"ars".equals(ArsWizardAbility.INSTANCE.id()) || ArsWizardAbility.warnings().size() != 1) {
				faults.add("heal " + healList + " built " + ArsWizardAbility.spellIds(true) + ", id " + ArsWizardAbility.INSTANCE.id() + ", warnings " + ArsWizardAbility.warnings());
			}
		}
		finally {
			restore();
		}
		check(faults.isEmpty(), "spells Ars refuses were built: " + faults);
		helper.succeed();
	}

	// R7: casting spends no mana and no item: three casts in a row all fly, and the Wizard's gear is unchanged
	@GameTest(template = TEMPLATE, timeoutTicks = 100, batch = "arsWizardNoCost")
	public static void arsWizardSpendsNoManaOrItems(GameTestHelper helper) {
		if (noArs(helper, "arsWizardSpendsNoManaOrItems")) {
			return;
		}
		restore();
		floor(helper);
		ServerPlayer p = owner(helper, "aw_ars_nocost");
		NpcCombat wizard = place(helper, p, NpcRecruits.WIZARD, new BlockPos(1, 2, 7), true);
		Zombie zombie = zombie(helper, new BlockPos(12, 2, 7));
		Map<net.minecraft.world.entity.EquipmentSlot, ItemStack> gear = new HashMap<>();
		for (net.minecraft.world.entity.EquipmentSlot slot : net.minecraft.world.entity.EquipmentSlot.values()) {
			gear.put(slot, wizard.getItemBySlot(slot).copy());
		}
		long before = spellProjectiles(helper);
		for (int i = 0; i < 3; i++) {
			ArsWizardAbility.INSTANCE.use(wizard, zombie);
		}
		helper.runAfterDelay(2, () -> {
			long flying = spellProjectiles(helper) - before;
			check(flying >= 3, "only " + flying + " of 3 casts in a row flew (mana or a cost stopped them?)");
			List<String> changed = new ArrayList<>();
			gear.forEach((slot, was) -> {
				ItemStack now = wizard.getItemBySlot(slot);
				if (!ItemStack.matches(was, now)) {
					changed.add(slot + " " + was + " -> " + now);
				}
			});
			check(changed.isEmpty(), "the Wizard's gear changed: " + changed);
			check(p.getInventory().isEmpty(), "the owner's inventory is not empty: " + p.getInventory().items);
			wizard.discard();
			zombie.discard();
			helper.succeed();
		});
	}
}
