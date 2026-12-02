package net.shadowmage.ancientwarfare.npc.entity;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.npc.config.AWNPCStatics;

import java.util.List;
import java.util.Locale;

/*
 * Capital recruits: a player-owned combat NPC may carry a recruit kind (knight, warband, wizard, sapper), saved on the
 * NPC and carried by its spawner item. Each kind is built on one combat class (Knight, Warband, Sapper: soldier;
 * Wizard: archer) and has a combat profile from the config: health x, melee damage x, armour +, speed x, ranged
 * damage x, on top of level and tier, from tier 1. The ranged factor also takes the tier step (arrows have no level
 * or tier scaling of their own); an NPC without an active kind shoots as before.
 * The profile counts only while capital recruits are enabled and the NPC's class is the kind's class. Otherwise (no
 * kind, every NPC saved before kinds existed, the feature off, or a kind on another class) every factor is neutral and
 * no modifier is added: the NPC has its class's numbers. The kind itself is always kept.
 */
public final class NpcRecruits {
	private NpcRecruits() {}

	public static final String KNIGHT = "knight";
	public static final String WARBAND = "warband";
	public static final String WIZARD = "wizard";
	public static final String SAPPER = "sapper";
	public static final List<String> KINDS = List.of(KNIGHT, WARBAND, WIZARD, SAPPER);

	public static final ResourceLocation MODIFIER_ID = ResourceLocation.fromNamespaceAndPath(AncientWarfare.MOD_ID, "recruit_kind");

	public static final int HEALTH = 0, DAMAGE = 1, ARMOUR = 2, SPEED = 3, RANGED = 4;
	private static final List<Double> NEUTRAL = List.of(1.0D, 1.0D, 0.0D, 1.0D, 1.0D);

	/* a saved word as a kind: one of KINDS, or "" for none (missing, empty or "none"); an unknown word is "" */
	public static String parse(String word) {
		if (word == null) {
			return "";
		}
		String w = word.trim().toLowerCase(Locale.ROOT);
		return KINDS.contains(w) ? w : "";
	}

	/* the combat class a kind is built on; "" for no kind */
	public static String baseClass(String kind) {
		return switch (kind == null ? "" : kind) {
			case KNIGHT, WARBAND, SAPPER -> "soldier";
			case WIZARD -> "archer";
			default -> "";
		};
	}

	/* the profile of a kind (five numbers); the neutral profile for "" */
	public static List<Double> profile(String kind) {
		return switch (kind == null ? "" : kind) {
			case KNIGHT -> AWNPCStatics.recruitKnight;
			case WARBAND -> AWNPCStatics.recruitWarband;
			case WIZARD -> AWNPCStatics.recruitWizard;
			case SAPPER -> AWNPCStatics.recruitSapper;
			default -> NEUTRAL;
		};
	}

	/* does this kind fit this NPC's class? A kind on a combat NPC of another class (or a legacy one without class) does not */
	public static boolean fits(NpcBase npc, String kind) {
		return !kind.isEmpty() && npc instanceof NpcPlayerOwned && NpcClasses.COMBAT.equals(npc.getNpcType()) && baseClass(kind).equals(npc.getNpcClass());
	}

	private static final java.util.Set<java.util.UUID> WARNED = java.util.concurrent.ConcurrentHashMap.newKeySet();

	/* true the first time for this NPC (per server run): a kind on the wrong class is logged once, not on every chunk load */
	public static boolean firstWarning(java.util.UUID npc) {
		return WARNED.add(npc);
	}

	/* the kind whose profile applies to this NPC now, else "" */
	public static String activeKind(NpcBase npc) {
		String kind = npc.getRecruitKind();
		return AWNPCStatics.capitalRecruitsEnabled && fits(npc, kind) ? kind : "";
	}

	private static double value(NpcBase npc, int index) {
		return profile(activeKind(npc)).get(index);
	}

	public static double health(NpcBase npc) {
		return value(npc, HEALTH);
	}

	/* melee: the whole hit (the attack damage attribute's total, weapon included), see applyModifiers */
	public static double damage(NpcBase npc) {
		return value(npc, DAMAGE);
	}

	/* the factor on the base damage of the arrows it shoots: the profile's ranged number x the tier step; 1 without an active kind */
	public static double ranged(NpcBase npc) {
		return activeKind(npc).isEmpty() ? 1D : value(npc, RANGED) * NpcTiers.getStepMultiplier(npc.getTier());
	}

	public static double armour(NpcBase npc) {
		return value(npc, ARMOUR);
	}

	public static double speed(NpcBase npc) {
		return value(npc, SPEED);
	}

	/* the ranged factor of any shooter: 1 for anything that is not an NPC with an active kind */
	public static double ranged(net.minecraft.world.entity.LivingEntity shooter) {
		return shooter instanceof NpcBase npc ? ranged(npc) : 1D;
	}

	/*
	 * Armour, speed and melee damage as transient attribute modifiers (not saved; rebuilt from the kind on every load
	 * and change): removed, then added when they change anything. The damage factor is ADD_MULTIPLIED_TOTAL, applied
	 * after the weapon's ADD_VALUE modifier, so it scales the whole melee hit. Mob.doHurtTarget reads that total; with
	 * Epic Fight, MobPatch.attack also hits through Mob.doHurtTarget (our NpcBase override), so it reads the same total.
	 */
	public static void applyModifiers(NpcBase npc) {
		set(npc.getAttribute(Attributes.ARMOR), armour(npc), AttributeModifier.Operation.ADD_VALUE);
		set(npc.getAttribute(Attributes.MOVEMENT_SPEED), speed(npc) - 1D, AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
		set(npc.getAttribute(Attributes.ATTACK_DAMAGE), damage(npc) - 1D, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
	}

	/*
	 * After the recruits config changed at runtime (switch or a profile): every loaded NPC with a kind gets its
	 * numbers again at once (health, damage, armour, speed; arrows read the factor on every shot). Health above the
	 * new maximum is cut to it. Called on the server thread.
	 */
	public static int refreshLoaded(net.minecraft.server.MinecraftServer server) {
		int count = 0;
		for (net.minecraft.server.level.ServerLevel level : server.getAllLevels()) {
			for (net.minecraft.world.entity.Entity entity : level.getAllEntities()) {
				if (entity instanceof NpcBase npc && !npc.getRecruitKind().isEmpty() && npc.isAlive()) {
					refresh(npc);
					count++;
				}
			}
		}
		return count;
	}

	/* one NPC's kind numbers again (as setRecruitKind does) */
	static void refresh(NpcBase npc) {
		npc.getLevelingStats().refreshTierStats();
		if (npc.getHealth() > npc.getMaxHealth()) {
			npc.setHealth(npc.getMaxHealth());
		}
	}

	/*
	 * The config hook: compares the recruit settings with the ones of the last load and, when they differ and a server
	 * runs, refreshes the loaded NPCs on its thread (config reloads arrive on the file watcher's thread).
	 */
	private static Object lastSettings;

	public static void configLoaded() {
		Object now = List.of(AWNPCStatics.capitalRecruitsEnabled, AWNPCStatics.recruitKnight, AWNPCStatics.recruitWarband,
				AWNPCStatics.recruitWizard, AWNPCStatics.recruitSapper);
		boolean changed = lastSettings != null && !lastSettings.equals(now);
		lastSettings = now;
		net.minecraft.server.MinecraftServer server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
		if (changed && server != null) {
			Runnable refresh = () -> {
				int count = refreshLoaded(server);
				net.shadowmage.ancientwarfare.npc.AncientWarfareNPC.LOG.info("Capital recruits config changed: {} loaded recruits refreshed", count);
			};
			if (server.isSameThread()) {
				refresh.run();
			} else {
				server.execute(refresh);
			}
		}
	}

	private static void set(AttributeInstance attribute, double amount, AttributeModifier.Operation op) {
		if (attribute == null) {
			return;
		}
		attribute.removeModifier(MODIFIER_ID);
		if (amount != 0D) {
			attribute.addOrUpdateTransientModifier(new AttributeModifier(MODIFIER_ID, amount, op));
		}
	}
}
