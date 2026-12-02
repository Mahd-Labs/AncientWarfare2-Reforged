package net.shadowmage.ancientwarfare.npc.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.npc.compat.arsnouveau.ArsWizardAbility;
import net.shadowmage.ancientwarfare.npc.config.AWNPCStatics;
import net.shadowmage.ancientwarfare.npc.entity.NpcCombat;
import net.shadowmage.ancientwarfare.npc.entity.NpcRecruits;
import net.shadowmage.ancientwarfare.npc.gamedata.CapitalRecruit;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

/*
 * The Wizard's Ars spell with Ars Elemental's two allowed glyphs, Spark and Envenom. Tests that need Ars Elemental
 * succeed at once without it (dev run -Pwith_arsnouveau=true -Pwith_arselemental=true runs them); the one for a server
 * with Ars but without Ars Elemental succeeds at once otherwise. Tests that change the ability's settings set, act and
 * restore inside one call, each in its own batch.
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class ArsElementalGlyphGameTests {
	private static final String TEMPLATE = "npc_empty";
	private static final String PROJECTILE = "ars_nouveau:glyph_projectile";
	private static final String HARM = "ars_nouveau:glyph_harm";
	private static final String SELF = "ars_nouveau:glyph_self";
	private static final String HEAL = "ars_nouveau:glyph_heal";
	private static final String SPARK = "ars_elemental:glyph_spark";
	private static final String ENVENOM = "ars_elemental:glyph_envenom";
	private static final List<String> LEFT_OUT = List.of("ars_elemental:glyph_discharge", "ars_elemental:glyph_phantom_grasp",
			"ars_elemental:glyph_cauterize", "ars_elemental:glyph_cavitate", "ars_elemental:glyph_conjure_terrain");

	private static void check(boolean condition, String message) {
		if (!condition) {
			throw new GameTestAssertException(message);
		}
	}

	private static boolean noElemental(GameTestHelper helper, String name) {
		if (ModList.get().isLoaded("ars_nouveau") && ModList.get().isLoaded("ars_elemental")) {
			return false;
		}
		AncientWarfare.LOG.info("GameTest {} skipped: no Ars Nouveau with Ars Elemental", name);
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
	private static NpcCombat place(GameTestHelper helper, ServerPlayer p, String kind, BlockPos at) {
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
		npc.setNoAi(true);
		return npc;
	}

	private static <T extends Mob> T mob(GameTestHelper helper, EntityType<T> type, BlockPos at) {
		T mob = type.create(helper.getLevel());
		check(mob != null, "no " + type);
		Vec3 v = Vec3.atBottomCenterOf(helper.absolutePos(at));
		mob.moveTo(v.x, v.y, v.z, 90, 0);
		mob.setNoAi(true);
		mob.setPersistenceRequired();
		//no burning in daylight: only the spell may hurt it
		mob.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 20 * 60, 0, false, false));
		helper.getLevel().addFreshEntity(mob);
		return mob;
	}

	private static String effects(LivingEntity e) {
		return e.getActiveEffects().stream().map(i -> BuiltInRegistries.MOB_EFFECT.getKey(i.getEffect().value()) + "/" + i.getAmplifier() + "/" + i.getDuration())
				.collect(Collectors.joining(",", "[", "]"));
	}

	/* the harmful effects other than our own fire resistance */
	private static boolean anyOtherEffect(LivingEntity e) {
		return e.getActiveEffects().stream().anyMatch(i -> !i.getEffect().equals(MobEffects.FIRE_RESISTANCE));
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

	private static void attackList(List<String> ids) {
		AWNPCStatics.wizardArsAttackGlyphs = ids;
		ArsWizardAbility.rebuild();
	}

	// T13: Spark and Envenom are kept with no warning; the four left-out add-on glyphs and Conjure Terrain are dropped
	@GameTest(template = TEMPLATE, batch = "arsElementalIds")
	public static void arsElementalSparkAndEnvenomAllowed(GameTestHelper helper) {
		if (noElemental(helper, "arsElementalSparkAndEnvenomAllowed")) {
			return;
		}
		List<String> notAllowed = new ArrayList<>();
		List<String> unknown = new ArrayList<>();
		try {
			restore();
			for (String id : List.of(SPARK, ENVENOM)) {
				attackList(List.of(PROJECTILE, id));
				check(ArsWizardAbility.warnings().isEmpty(), id + " after projectile warned: " + ArsWizardAbility.warnings());
				check(ArsWizardAbility.spellIds(false).equals(List.of(PROJECTILE, id)), id + ": attack spell " + ArsWizardAbility.spellIds(false));
				check("ars".equals(ArsWizardAbility.INSTANCE.id()), id + ": id " + ArsWizardAbility.INSTANCE.id());
			}
			for (String id : LEFT_OUT) {
				attackList(List.of(PROJECTILE, id, HARM));
				List<String> w = ArsWizardAbility.warnings();
				check(w.size() == 1, id + ": expected one warning, got " + w);
				check(ArsWizardAbility.spellIds(false).equals(List.of(PROJECTILE, HARM)), id + ": attack spell " + ArsWizardAbility.spellIds(false));
				if (w.get(0).contains(id + " is not allowed")) {
					notAllowed.add(id);
				}
				else if (w.get(0).contains("no Ars Nouveau glyph " + id)) {
					unknown.add(id);
				}
				else {
					check(false, id + ": unexpected warning " + w);
				}
			}
			//every registered ars_elemental glyph and the two allowed
			check(ArsWizardAbility.ADDON_ALLOWED.size() == 1 && ArsWizardAbility.ADDON_ALLOWED.get("ars_elemental").size() == 2,
					"add-on list " + ArsWizardAbility.ADDON_ALLOWED);
			check(ArsWizardAbility.ALLOWED.size() == 18, "base list has " + ArsWizardAbility.ALLOWED.size() + " ids");
		}
		finally {
			restore();
		}
		check(unknown.isEmpty() || !unknown.contains("ars_elemental:glyph_discharge"), "discharge not registered: is Ars Elemental loaded? " + unknown);
		AncientWarfare.LOG.info("GameTest arsElementalSparkAndEnvenomAllowed: refused as not allowed {}, not registered {}", notAllowed, unknown);
		helper.succeed();
	}

	// the self-heal may not hold Spark or Envenom (a self cast would hit the Wizard)
	@GameTest(template = TEMPLATE, batch = "arsElementalHeal")
	public static void arsElementalHealRefusesSparkAndEnvenom(GameTestHelper helper) {
		if (noElemental(helper, "arsElementalHealRefusesSparkAndEnvenom")) {
			return;
		}
		try {
			restore();
			check(ArsWizardAbility.spellIds(true).equals(List.of(SELF, HEAL)), "default heal " + ArsWizardAbility.spellIds(true));
			for (String id : List.of(SPARK, ENVENOM)) {
				AWNPCStatics.wizardArsHealGlyphs = List.of(SELF, HEAL, id);
				ArsWizardAbility.rebuild();
				List<String> w = ArsWizardAbility.warnings();
				check(ArsWizardAbility.spellIds(true).isEmpty(), "heal with " + id + " was built: " + ArsWizardAbility.spellIds(true));
				check(w.size() == 1 && w.get(0).contains("the heal may not contain " + id), "heal with " + id + ": warnings " + w);
			}
		}
		finally {
			restore();
		}
		helper.succeed();
	}

	// T14: with Ars but without Ars Elemental both ids are dropped as unknown and the spell is built from the rest
	@GameTest(template = TEMPLATE, batch = "arsElementalMissing")
	public static void arsWithoutElementalDropsBoth(GameTestHelper helper) {
		if (!ModList.get().isLoaded("ars_nouveau") || ModList.get().isLoaded("ars_elemental")) {
			AncientWarfare.LOG.info("GameTest arsWithoutElementalDropsBoth skipped: needs Ars Nouveau without Ars Elemental");
			helper.succeed();
			return;
		}
		try {
			restore();
			attackList(List.of(PROJECTILE, SPARK, ENVENOM, HARM));
			List<String> w = ArsWizardAbility.warnings();
			check(w.size() == 2, "expected 2 warnings, got " + w);
			check(w.get(0).contains("no Ars Nouveau glyph " + SPARK) && w.get(1).contains("no Ars Nouveau glyph " + ENVENOM), "warnings " + w);
			check(ArsWizardAbility.spellIds(false).equals(List.of(PROJECTILE, HARM)), "attack spell " + ArsWizardAbility.spellIds(false));
			check("ars".equals(ArsWizardAbility.INSTANCE.id()), "id " + ArsWizardAbility.INSTANCE.id());
		}
		finally {
			restore();
		}
		helper.succeed();
	}

	/*
	 * T15: [projectile, spark] and [projectile, envenom] cast at a zombie with an own Knight in the line leave the Knight
	 * unhurt and without effects; the same spells at a pillager in a free lane hurt or poison it (control)
	 */
	@GameTest(template = TEMPLATE, timeoutTicks = 100, batch = "arsElementalFriend")
	public static void arsElementalSparesAFriendInTheLine(GameTestHelper helper) {
		if (noElemental(helper, "arsElementalSparesAFriendInTheLine")) {
			return;
		}
		floor(helper);
		ServerPlayer p = owner(helper, "aw_ars_elemental_friend");
		List<Entity> all = new ArrayList<>();
		List<String> glyphs = List.of(SPARK, ENVENOM);
		List<NpcCombat> knights = new ArrayList<>();
		List<Mob> controls = new ArrayList<>();
		List<Float> knightHealth = new ArrayList<>();
		List<Float> controlHealth = new ArrayList<>();
		int stoppedBefore = net.shadowmage.ancientwarfare.npc.compat.arsnouveau.ArsWizardEvents.stopped;
		try {
			restore();
			for (int i = 0; i < glyphs.size(); i++) {
				attackList(List.of(PROJECTILE, glyphs.get(i)));
				int z = 1 + i * 7;
				NpcCombat wizard = place(helper, p, NpcRecruits.WIZARD, new BlockPos(1, 2, z));
				NpcCombat knight = place(helper, p, NpcRecruits.KNIGHT, new BlockPos(6, 2, z));
				Mob zombie = mob(helper, EntityType.ZOMBIE, new BlockPos(12, 2, z));
				knights.add(knight);
				knightHealth.add(knight.getHealth());
				all.add(wizard);
				all.add(knight);
				all.add(zombie);
				ArsWizardAbility.INSTANCE.use(wizard, zombie);
				check("attack".equals(ArsWizardAbility.INSTANCE.lastCast()), glyphs.get(i) + " friend lane: cast \"" + ArsWizardAbility.INSTANCE.lastCast() + "\"");
				NpcCombat wizard2 = place(helper, p, NpcRecruits.WIZARD, new BlockPos(1, 2, z + 3));
				Mob pillager = mob(helper, EntityType.PILLAGER, new BlockPos(12, 2, z + 3));
				controls.add(pillager);
				controlHealth.add(pillager.getHealth());
				all.add(wizard2);
				all.add(pillager);
				ArsWizardAbility.INSTANCE.use(wizard2, pillager);
				check("attack".equals(ArsWizardAbility.INSTANCE.lastCast()), glyphs.get(i) + " control lane: cast \"" + ArsWizardAbility.INSTANCE.lastCast() + "\"");
			}
		}
		finally {
			restore();
		}
		helper.runAfterDelay(60, () -> {
			List<String> hurt = new ArrayList<>();
			List<String> control = new ArrayList<>();
			for (int i = 0; i < glyphs.size(); i++) {
				NpcCombat k = knights.get(i);
				if (!k.isAlive() || k.getHealth() < knightHealth.get(i) || anyOtherEffect(k)) {
					hurt.add(glyphs.get(i) + ": Knight health " + knightHealth.get(i) + " -> " + k.getHealth() + " effects " + effects(k));
				}
				Mob c = controls.get(i);
				control.add(glyphs.get(i) + ": pillager health " + controlHealth.get(i) + " -> " + c.getHealth() + " effects " + effects(c));
			}
			int stopped = net.shadowmage.ancientwarfare.npc.compat.arsnouveau.ArsWizardEvents.stopped - stoppedBefore;
			AncientWarfare.LOG.info("GameTest arsElementalSparesAFriendInTheLine: effects stopped {}, controls {}", stopped, control);
			check(hurt.isEmpty(), "own Knight touched by the Wizard's spell: " + hurt + "; effects stopped " + stopped);
			check(stopped >= glyphs.size(), "only " + stopped + " spell effects were stopped for " + glyphs.size() + " Knights in the line");
			Mob sparked = controls.get(0);
			check(sparked.getHealth() < controlHealth.get(0) || anyOtherEffect(sparked), "control: Spark did nothing to the pillager: " + control.get(0));
			check(controls.get(1).hasEffect(MobEffects.POISON) || anyOtherEffect(controls.get(1)), "control: Envenom did nothing to the pillager: " + control.get(1));
			all.forEach(Entity::discard);
			helper.succeed();
		});
	}

	/*
	 * T16 (measuring, no pass or fail): a pillager at 2 health hit twice by [projectile, envenom] (Poison, then Venom on
	 * the second hit). Logs ARSENV lines: health and effects over time, and at death or the end its last attacker, kill
	 * credit and last damage source.
	 */
	@GameTest(template = TEMPLATE, timeoutTicks = 420, batch = "arsElementalEnvenomKill")
	public static void arsElementalEnvenomKillCreditMeasured(GameTestHelper helper) {
		if (noElemental(helper, "arsElementalEnvenomKillCreditMeasured")) {
			return;
		}
		floor(helper);
		ServerPlayer p = owner(helper, "aw_ars_elemental_envenom");
		NpcCombat wizard = place(helper, p, NpcRecruits.WIZARD, new BlockPos(1, 2, 7));
		Mob target = mob(helper, EntityType.PILLAGER, new BlockPos(9, 2, 7));
		target.setHealth(2F);
		Runnable cast = () -> {
			try {
				restore();
				attackList(List.of(PROJECTILE, ENVENOM));
				ArsWizardAbility.INSTANCE.use(wizard, target);
				AncientWarfare.LOG.info("ARSENV t={} cast \"{}\" health {} effects {}", helper.getTick(), ArsWizardAbility.INSTANCE.lastCast(), target.getHealth(), effects(target));
			}
			finally {
				restore();
			}
		};
		cast.run();
		helper.runAfterDelay(40, cast);
		boolean[] reported = {false};
		helper.onEachTick(() -> {
			long t = helper.getTick();
			if (reported[0]) {
				return;
			}
			if (t % 20 == 0) {
				AncientWarfare.LOG.info("ARSENV t={} health {} alive {} effects {}", t, target.getHealth(), target.isAlive(), effects(target));
			}
			if (!target.isAlive() || t >= 400) {
				reported[0] = true;
				DamageSource last = target.getLastDamageSource();
				AncientWarfare.LOG.info("ARSENV t={} END alive {} health {} deathTime {} lastHurtByMob {} killCredit {} lastDamageSource {} (type {}, entity {}, direct {}) effects {}",
						t, target.isAlive(), target.getHealth(), target.deathTime, target.getLastHurtByMob(), target.getKillCredit(),
						last == null ? null : last.getMsgId(), last == null ? null : last.typeHolder().getRegisteredName(),
						last == null ? null : last.getEntity(), last == null ? null : last.getDirectEntity(), effects(target));
				wizard.discard();
				target.discard();
				helper.succeed();
			}
		});
	}
}
