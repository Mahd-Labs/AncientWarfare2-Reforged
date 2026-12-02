package net.shadowmage.ancientwarfare.npc.compat.arsnouveau;

import com.hollingsworth.arsnouveau.api.ArsNouveauAPI;
import com.hollingsworth.arsnouveau.api.registry.GlyphRegistry;
import com.hollingsworth.arsnouveau.api.spell.AbstractCastMethod;
import com.hollingsworth.arsnouveau.api.spell.AbstractSpellPart;
import com.hollingsworth.arsnouveau.api.spell.EntitySpellResolver;
import com.hollingsworth.arsnouveau.api.spell.Spell;
import com.hollingsworth.arsnouveau.api.spell.SpellContext;
import com.hollingsworth.arsnouveau.api.spell.SpellValidationError;
import com.hollingsworth.arsnouveau.api.spell.wrapped_caster.LivingCaster;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.npc.config.AWNPCStatics;
import net.shadowmage.ancientwarfare.npc.entity.NpcCombat;
import net.shadowmage.ancientwarfare.npc.recruit.HexAbility;
import net.shadowmage.ancientwarfare.npc.recruit.RecruitAbility;
import net.shadowmage.ancientwarfare.npc.recruit.RecruitFilter;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

/*
 * Wizard with Ars Nouveau loaded: casts an Ars spell instead of throwing Hex. At a target within 16 blocks in sight,
 * with no ally within 2 blocks of it, the Wizard turns to the target and casts the attack spell (Ars's own entity
 * caster, no mana taken). Below a share of its health it casts the heal spell on itself instead. The cooldown follows
 * the cost of the spell it cast. The spells are built from the config's glyph lists once per config load; entries that
 * are not a glyph, not on the allowed list or disabled in Ars's config are dropped with one warning each. Without a
 * usable attack spell, or with the Ars switch off, the Wizard behaves exactly as Hex. ArsWizardEvents keeps the spells
 * off friends and blocks.
 */
public final class ArsWizardAbility implements RecruitAbility {
	public static final ArsWizardAbility INSTANCE = new ArsWizardAbility();
	public static final double ATTACK_RANGE = 16D;

	/*
	 * The glyphs a Wizard's spell may use: what hurts or heals living things, and the augments that shape it. Every
	 * other glyph is refused, also those of Ars add-ons except ADDON_ALLOWED: a Wizard's spell never places, breaks,
	 * moves or changes a block, and never summons.
	 */
	public static final Set<String> ALLOWED = Set.of(
			"ars_nouveau:glyph_projectile", "ars_nouveau:glyph_self",
			"ars_nouveau:glyph_harm", "ars_nouveau:glyph_heal", "ars_nouveau:glyph_wither", "ars_nouveau:glyph_wind_shear",
			"ars_nouveau:glyph_accelerate", "ars_nouveau:glyph_decelerate", "ars_nouveau:glyph_amplify", "ars_nouveau:glyph_dampen",
			"ars_nouveau:glyph_aoe", "ars_nouveau:glyph_extend_time", "ars_nouveau:glyph_duration_down", "ars_nouveau:glyph_extract",
			"ars_nouveau:glyph_fortune", "ars_nouveau:glyph_pierce", "ars_nouveau:glyph_randomize", "ars_nouveau:glyph_split");

	/*
	 * Add-on glyphs a Wizard's spell may use, by the add-on's id namespace: each only hurts living things and adds a
	 * harmful effect. Plain id strings, so no add-on class is ever loaded; an id counts only when Ars's glyph registry
	 * has it, so without the add-on it is dropped as an unknown glyph.
	 */
	public static final Map<String, Set<String>> ADDON_ALLOWED = Map.of(
			"ars_elemental", Set.of("ars_elemental:glyph_spark", "ars_elemental:glyph_envenom"));

	/* the id is one of the 18 Ars Nouveau glyphs or an allowed add-on glyph of its own namespace */
	public static boolean isAllowed(ResourceLocation id) {
		return ALLOWED.contains(id.toString()) || ADDON_ALLOWED.getOrDefault(id.getNamespace(), Set.of()).contains(id.toString());
	}

	private static boolean built;
	private static int builtAtLoad = -1;
	private static boolean registryLogged;
	@Nullable
	private static Spell attack;
	@Nullable
	private static Spell heal;
	private static final List<String> WARNINGS = new ArrayList<>();

	/*
	 * the cooldown and kind of the spell cast last. One ability object serves every Wizard, so these hold only the latest
	 * use of any Wizard: right, because the goal reads cooldownTicks straight after use on the same server thread
	 * (NpcAIRecruitAbility.fire). Read them nowhere else.
	 */
	private int lastCooldown = -1;
	private String lastCast = "";

	private ArsWizardAbility() {}

	/* build both spells again on next use (tests, after changing the settings in code) */
	public static synchronized void rebuild() {
		built = false;
		attack = null;
		heal = null;
	}

	private static synchronized void ensureBuilt() {
		if (built && builtAtLoad == AWNPCStatics.wizardArsLoads) {
			return;
		}
		if (!registryLogged) {
			registryLogged = true;
			List<String> refused = GlyphRegistry.getSpellpartMap().keySet().stream().filter(id -> !isAllowed(id)).map(ResourceLocation::toString).sorted().toList();
			AncientWarfare.LOG.info("Ars Nouveau glyphs registered: {}, of them refused for the Wizard: {}", GlyphRegistry.getSpellpartMap().size(), refused.size());
		}
		WARNINGS.clear();
		builtAtLoad = AWNPCStatics.wizardArsLoads;
		attack = buildSpell(AWNPCStatics.wizardArsAttackGlyphs, "attack");
		heal = buildSpell(AWNPCStatics.wizardArsHealGlyphs, "heal");
		built = true;
	}

	/* the spell from these glyph ids in list order, or null when none is left or it is not a usable spell */
	@Nullable
	private static Spell buildSpell(List<String> ids, String which) {
		List<AbstractSpellPart> parts = new ArrayList<>();
		for (String id : ids) {
			ResourceLocation name = id == null ? null : ResourceLocation.tryParse(id.trim());
			if (name == null) {
				warn("Wizard " + which + " spell: \"" + id + "\" is not a glyph id; dropped");
				continue;
			}
			AbstractSpellPart part = GlyphRegistry.getSpellPart(name);
			if (part == null) {
				warn("Wizard " + which + " spell: no Ars Nouveau glyph " + name + "; dropped");
				continue;
			}
			if (!isAllowed(name)) {
				warn("Wizard " + which + " spell: glyph " + name + " is not allowed (a Wizard's spell may only hurt or heal); dropped");
				continue;
			}
			if (!part.isEnabled()) {
				warn("Wizard " + which + " spell: glyph " + name + " is disabled in Ars Nouveau's config; dropped");
				continue;
			}
			parts.add(part);
		}
		if (parts.isEmpty()) {
			return null;
		}
		if (!(parts.get(0) instanceof AbstractCastMethod)) {
			warn("Wizard " + which + " spell: the first glyph " + parts.get(0).getRegistryName() + " is not a cast method; spell off");
			return null;
		}
		String shapeFault = shapeFault(parts, which);
		if (shapeFault != null) {
			warn("Wizard " + which + " spell: " + shapeFault + "; spell off");
			return null;
		}
		//Ars's own casting check (what a cast runs before it fires): Spell.isValid only means "not empty"
		List<SpellValidationError> errors = ArsNouveauAPI.getInstance().getSpellCastingSpellValidator().validate(parts);
		if (!errors.isEmpty()) {
			warn("Wizard " + which + " spell: Ars Nouveau refuses " + ids + ": " + describe(errors.get(0)) + "; spell off");
			return null;
		}
		return new Spell(parts);
	}

	private static final String SELF = "ars_nouveau:glyph_self";
	private static final Set<String> HURTS = Set.of("ars_nouveau:glyph_harm", "ars_nouveau:glyph_wither", "ars_nouveau:glyph_wind_shear",
			"ars_elemental:glyph_spark", "ars_elemental:glyph_envenom");
	private static final String HEALS = "ars_nouveau:glyph_heal";

	/*
	 * the heal is cast on the Wizard itself and may not hurt; the attack is cast at the target and may not heal (a self
	 * cast would hit the Wizard, a heal would heal its foe). null when the spell has the right shape
	 */
	@Nullable
	private static String shapeFault(List<AbstractSpellPart> parts, String which) {
		String first = parts.get(0).getRegistryName().toString();
		List<String> ids = parts.stream().map(p -> p.getRegistryName().toString()).toList();
		if ("heal".equals(which)) {
			if (!SELF.equals(first)) {
				return "the heal must start with " + SELF + ", not " + first;
			}
			for (String id : ids) {
				if (HURTS.contains(id)) {
					return "the heal may not contain " + id;
				}
			}
			return null;
		}
		if (SELF.equals(first)) {
			return "the attack may not start with " + SELF;
		}
		return ids.contains(HEALS) ? "the attack may not contain " + HEALS : null;
	}

	private static String describe(SpellValidationError error) {
		AbstractSpellPart part = error.getSpellPart();
		return error.getClass().getSimpleName() + " at glyph " + error.getPosition() + (part == null ? "" : " (" + part.getRegistryName() + ")")
				+ " \"" + error.makeTextComponentExisting().getString() + "\"";
	}

	private static void warn(String line) {
		WARNINGS.add(line);
		AncientWarfare.LOG.warn(line);
	}

	/* the warnings of the last build (tests) */
	public static synchronized List<String> warnings() {
		ensureBuilt();
		return List.copyOf(WARNINGS);
	}

	/* the glyph ids of the built spell, empty when that spell is off (tests) */
	public static synchronized List<String> spellIds(boolean healSpell) {
		ensureBuilt();
		Spell spell = healSpell ? heal : attack;
		List<String> ids = new ArrayList<>();
		if (spell != null) {
			for (AbstractSpellPart part : spell.recipe()) {
				ids.add(part.getRegistryName().toString());
			}
		}
		return ids;
	}

	/* the built spell's cost, -1 when that spell is off (tests) */
	public static synchronized int spellCost(boolean healSpell) {
		ensureBuilt();
		Spell spell = healSpell ? heal : attack;
		return spell == null ? -1 : spell.getCost();
	}

	/* the Ars spell is in use: the switch is on and the attack spell is usable; else the Wizard is Hex */
	public static synchronized boolean arsActive() {
		ensureBuilt();
		return AWNPCStatics.wizardArsEnabled && attack != null;
	}

	/* 20 x (base + ceil(cost / 10) x per cost) ticks, within the ability cooldown limits */
	public static int cooldownFor(int cost) {
		int seconds = AWNPCStatics.wizardArsCooldownBase + (int) Math.ceil(Math.max(0, cost) / 10D) * AWNPCStatics.wizardArsCooldownPerCost;
		seconds = Math.max(AWNPCStatics.ABILITY_COOLDOWN_MIN, Math.min(AWNPCStatics.ABILITY_COOLDOWN_MAX, seconds));
		return seconds * 20;
	}

	/* the heal is chosen: a heal spell exists and the NPC is below the heal share of its health */
	private static boolean wantsHeal(NpcCombat npc) {
		return heal != null && npc.getHealth() < npc.getMaxHealth() * AWNPCStatics.wizardArsHealBelow;
	}

	/* "attack", "heal" or "hex": what the last use did (tests) */
	public String lastCast() {
		return lastCast;
	}

	@Override
	public String id() {
		return arsActive() ? "ars" : HexAbility.INSTANCE.id();
	}

	@Override
	public boolean enabled() {
		//the Wizard's one switch stays Hex's; the Ars switch only chooses between the two
		return HexAbility.INSTANCE.enabled();
	}

	@Override
	public int cooldownTicks() {
		if (!arsActive()) {
			return HexAbility.INSTANCE.cooldownTicks();
		}
		return lastCooldown >= 0 ? lastCooldown : cooldownFor(spellCost(false));
	}

	@Override
	public double rangedReach() {
		return arsActive() ? ATTACK_RANGE : HexAbility.INSTANCE.rangedReach();
	}

	@Override
	public boolean canUse(NpcCombat npc, LivingEntity target) {
		if (!arsActive()) {
			return HexAbility.INSTANCE.canUse(npc, target);
		}
		if (wantsHeal(npc)) {
			return true;
		}
		if (RecruitFilter.pvpOffFor(target)) {
			return false;
		}
		if (npc.distanceToSqr(target) > ATTACK_RANGE * ATTACK_RANGE) {
			return false;
		}
		if (HexAbility.allyNear(npc, target, HexAbility.ALLY_CLEARANCE)) {
			return false;
		}
		if (!npc.hasLineOfSight(target)) {
			return false;
		}
		//the spell flies straight from the eyes at the target's eyes and stops at the first body: none of its own side there
		//(its mount and the target's count as nothing)
		RecruitFilter.Side side = RecruitFilter.Side.of(npc);
		return !HexAbility.onPath(npc, target, java.util.List.of(npc.getEyePosition(), target.getEyePosition()), e -> RecruitFilter.ownSide(side, e));
	}

	@Override
	public void use(NpcCombat npc, LivingEntity target) {
		if (!arsActive()) {
			lastCast = "hex";
			lastCooldown = -1;
			HexAbility.INSTANCE.use(npc, target);
			return;
		}
		if (npc.level().isClientSide) {
			return;
		}
		boolean healing = wantsHeal(npc);
		Spell spell = healing ? heal : attack;
		if (!healing) {
			npc.getLookControl().setLookAt(target, 30F, 30F);
			npc.lookAt(EntityAnchorArgument.Anchor.EYES, target.getEyePosition());
			npc.setYHeadRot(npc.getYRot());
			npc.setYBodyRot(npc.getYRot());
		}
		lastCast = healing ? "heal" : "attack";
		lastCooldown = cooldownFor(spell.getCost());
		SpellContext context = new SpellContext(npc.level(), spell, npc, new LivingCaster(npc));
		new EntitySpellResolver(context).onCast(ItemStack.EMPTY, npc.level());
	}
}
