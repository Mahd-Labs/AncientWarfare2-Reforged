package net.shadowmage.ancientwarfare.npc.gametest;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.npc.config.AWNPCStatics;
import net.shadowmage.ancientwarfare.npc.entity.NpcBase;
import net.shadowmage.ancientwarfare.npc.entity.NpcCombat;
import net.shadowmage.ancientwarfare.npc.entity.NpcPlayerOwned;
import net.shadowmage.ancientwarfare.npc.entity.NpcRecruits;
import net.shadowmage.ancientwarfare.npc.glance.GlanceLines;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/*
 * Capital recruits as shown and as switched: the job name a client builds from synced data (look-at panel, NPC
 * screen), the panel's title without a doubled name, the German words, the Warband's factor on the whole melee hit,
 * a live config change reaching NPCs already loaded, and the Wizard's arrow factor over many shots on the owned
 * archers' own shooting path.
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class RecruitShownAndLiveGameTests {
	private static final String TEMPLATE = "npc_empty";

	private static void check(boolean condition, String message) {
		if (!condition) {
			throw new GameTestAssertException(message);
		}
	}

	private static boolean same(double a, double b) {
		return Math.abs(a - b) < 1e-6 * Math.max(1, Math.abs(b));
	}

	private static String key(Component c) {
		return c.getContents() instanceof TranslatableContents t ? t.getKey() : "";
	}

	private static Object[] args(Component c) {
		return c.getContents() instanceof TranslatableContents t ? t.getArgs() : new Object[0];
	}

	private static NpcBase made(GameTestHelper helper, String subType, int tier, String kind, List<Entity> spawned) {
		NpcBase npc = net.shadowmage.ancientwarfare.gametest.GameTestSupport.createNpcWithStarterGear(helper.getLevel(), "combat", subType, "");
		if (npc == null) {
			throw new GameTestAssertException("could not create npc combat " + subType);
		}
		BlockPos at = helper.absolutePos(new BlockPos(1 + spawned.size() % 14, 2, 1 + (spawned.size() / 14) % 14));
		npc.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
		npc.setNoAi(true);
		helper.getLevel().addFreshEntity(npc);
		spawned.add(npc);
		npc.setTier(tier);
		npc.getLevelingStats().setLevel(3);
		npc.setRecruitKind(kind);
		return npc;
	}

	/*
	 * What a client has of an NPC: a new entity of the same type that only received the synced data (as
	 * ClientboundSetEntityDataPacket gives it), nothing loaded from a save and no server-side setter called.
	 */
	private static NpcBase clientView(GameTestHelper helper, NpcBase npc) {
		Entity copy = npc.getType().create(helper.getLevel());
		check(copy instanceof NpcBase, "no copy of " + npc.getType());
		List<SynchedEntityData.DataValue<?>> values = npc.getEntityData().getNonDefaultValues();
		if (values != null) {
			copy.getEntityData().assignValues(values);
		}
		return (NpcBase) copy;
	}

	/* the job name (look-at panel, NPC screen title) is the recruit's on what a client knows of it; other NPCs keep theirs */
	@GameTest(template = TEMPLATE)
	public static void recruitJobNameFromSyncedData(GameTestHelper helper) {
		List<Entity> spawned = new ArrayList<>();
		try {
			for (String kind : NpcRecruits.KINDS) {
				NpcBase npc = made(helper, NpcRecruits.baseClass(kind), 1, kind, spawned);
				String want = "entity.ancientwarfarenpc.recruit." + kind + ".name";
				check(want.equals(npc.getJobNameKey()), kind + ": job name on the server " + npc.getJobNameKey());
				NpcBase seen = clientView(helper, npc);
				check(kind.equals(seen.getRecruitKind()), kind + ": the synced copy has kind '" + seen.getRecruitKind() + "'");
				check(want.equals(seen.getJobNameKey()), kind + ": job name from synced data " + seen.getJobNameKey());
				check(want.equals(key(seen.getName())), kind + ": name from synced data " + key(seen.getName()));
			}
			NpcBase soldier = made(helper, "soldier", 1, "", spawned);
			check("entity.ancientwarfarenpc.combat.soldier.name".equals(clientView(helper, soldier).getJobNameKey()), "a soldier without kind: " + clientView(helper, soldier).getJobNameKey());
			NpcBase knightArcher = made(helper, "archer", 1, NpcRecruits.KNIGHT, spawned);
			check("entity.ancientwarfarenpc.combat.archer.name".equals(clientView(helper, knightArcher).getJobNameKey()), "a knight kind on an archer: " + clientView(helper, knightArcher).getJobNameKey());
			helper.succeed();
		}
		finally {
			spawned.forEach(Entity::discard);
		}
	}

	/*
	 * The look-at panel's first line: without a custom name the job name once (*_plain keys), with one name and job;
	 * a recruit shows its kind there; a stranger gets the same rule.
	 */
	@GameTest(template = TEMPLATE)
	public static void glanceTitleNamesOnce(GameTestHelper helper) {
		if (net.shadowmage.ancientwarfare.gametest.GameTestSupport.skipMockServerPlayerTestWithEpicFight(helper, "glanceTitleNamesOnce")) {
			return;
		}
		List<Entity> spawned = new ArrayList<>();
		ServerPlayer player = helper.makeMockServerPlayerInLevel();
		try {
			NpcBase knight = made(helper, "soldier", 1, NpcRecruits.KNIGHT, spawned);
			knight.setOwner(player);
			NpcBase other = made(helper, "soldier", 1, NpcRecruits.KNIGHT, spawned);
			other.setOwner(new net.shadowmage.ancientwarfare.core.owner.Owner(helper.getLevel(), "aw_glance_other_owner"));
			check(!other.hasCommandPermissions(player.getUUID(), player.getGameProfile().getName()), "the player may command the other owner's NPC");
			NpcPlayerOwned owned = (NpcPlayerOwned) knight;
			Component plain = GlanceLines.titleLine(owned, player);
			check("glance.npc.title_plain".equals(key(plain)), "no custom name: key " + key(plain));
			Object[] a = args(plain);
			check(a.length == 4 && "entity.ancientwarfarenpc.recruit.knight.name".equals(key((Component) a[0])),
					"no custom name: the kind name once, then level, max, tier: " + java.util.Arrays.toString(a));
			check(GlanceLines.build(knight, player, false).lines().get(0).getString().equals(plain.getString()), "build() starts with the title line");
			Component strangerLine = GlanceLines.titleLine((NpcPlayerOwned) other, player);
			check("glance.npc.title_stranger_plain".equals(key(strangerLine)) && args(strangerLine).length == 1, "a stranger, no custom name: " + key(strangerLine) + " " + args(strangerLine).length);
			knight.setCustomName(Component.literal("Steve"));
			Component named = GlanceLines.titleLine(owned, player);
			Object[] b = args(named);
			check("glance.npc.title".equals(key(named)) && b.length == 5 && "Steve".equals(((Component) b[0]).getString())
					&& "entity.ancientwarfarenpc.recruit.knight.name".equals(key((Component) b[1])), "custom name: name and kind: " + key(named) + " " + java.util.Arrays.toString(b));
			other.setCustomName(Component.literal("Steve"));
			Component strangerNamed = GlanceLines.titleLine((NpcPlayerOwned) other, player);
			check("glance.npc.title_stranger".equals(key(strangerNamed)) && args(strangerNamed).length == 2, "a stranger, custom name: " + key(strangerNamed));
			helper.succeed();
		}
		finally {
			helper.getLevel().getServer().getPlayerList().remove(player);
			spawned.forEach(Entity::discard);
		}
	}

	private static JsonObject lang(String name) {
		try (var in = RecruitShownAndLiveGameTests.class.getClassLoader().getResourceAsStream("assets/ancientwarfare/lang/" + name + ".json")) {
			check(in != null, "no lang file " + name);
			return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
		}
		catch (java.io.IOException e) {
			throw new GameTestAssertException("lang file " + name + ": " + e);
		}
	}

	/* German NPC screen and panel words: Stufe / St. for level, Optik for skin; the *_plain title keys in both languages; the unused key gone */
	@GameTest(template = TEMPLATE)
	public static void germanLevelAndSkinWords(GameTestHelper helper) {
		JsonObject de = lang("de_de");
		JsonObject en = lang("en_us");
		String[][] want = {
				{"guistrings.npc.level", "Stufe"},
				{"guistrings.npc.inv.level_heading", "Stufe · Rang %s"},
				{"guistrings.npc.inv.level_line", "Stufe %1$s / %2$s"},
				{"guistrings.npc.inv.s.level", "Stufe %1$s von %2$s in Rang %3$s."},
				{"guistrings.npc.level_info", "Stufe %1$s im Beruf, Erfahrung %2$s"},
				{"guistrings.npc.stepper.level_min", "Stufe 0 ist die niedrigste."},
				{"guistrings.npc.cc.h_level", "Stufe und Rang"},
				{"guistrings.npc.inv.s.exp_max", "Erfahrung %s. Stufengrenze dieses Rangs."},
				{"glance.npc.title", "%s  %s  St. %s/%s  R%s"},
				{"glance.npc.title_kept", "%s  %s  St. %s/%s (+%s behalten)  R%s"},
				{"glance.npc.title_plain", "%s  St. %s/%s  R%s"},
				{"glance.npc.title_kept_plain", "%s  St. %s/%s (+%s behalten)  R%s"},
				{"glance.npc.title_stranger_plain", "%s"},
				{"guistrings.npc.npc_texture", "Optik"},
				{"guistrings.npc.cc.skin", "Optik"},
				{"guistrings.npc.inv.s.skin", "Optik: %s. Klick: andere wählen."},
				{"gui.ancientwarfarenpc.skin_info.default", "Standard-Optik"},
				{"gui.ancientwarfarenpc.skin_selection.select_npc_skin", "Optik wählen"}};
		List<String> wrong = new ArrayList<>();
		for (String[] kv : want) {
			String got = de.has(kv[0]) ? de.get(kv[0]).getAsString() : null;
			if (!kv[1].equals(got)) {
				wrong.add(kv[0] + "=" + got);
			}
		}
		for (String k : List.of("glance.npc.title_plain", "glance.npc.title_kept_plain", "glance.npc.title_stranger_plain")) {
			if (!en.has(k)) {
				wrong.add("en_us lacks " + k);
			}
		}
		if (en.has("guistrings.npc.level_kept_short") || de.has("guistrings.npc.level_kept_short")) {
			wrong.add("guistrings.npc.level_kept_short is still there");
		}
		check(wrong.isEmpty(), "German words / keys: " + wrong);
		helper.succeed();
	}

	/* health lost by a 1000-health husk without armour from one melee hit of this NPC */
	private static float hit(NpcBase npc, Husk target) {
		target.setHealth(target.getMaxHealth());
		target.invulnerableTime = 0;
		target.hurtTime = 0;
		float before = target.getHealth();
		check(npc.doHurtTarget(target), npc.getRecruitKind() + ": the hit did not land");
		return before - target.getHealth();
	}

	/* a Warband's sword hit is a plain soldier's x the profile's damage factor (whole hit, weapon included) */
	@GameTest(template = TEMPLATE, timeoutTicks = 100)
	public static void warbandFactorOnTheWholeHit(GameTestHelper helper) {
		List<Entity> spawned = new ArrayList<>();
		NpcBase soldier = made(helper, "soldier", 1, "", spawned);
		NpcBase warband = made(helper, "soldier", 1, NpcRecruits.WARBAND, spawned);
		for (NpcBase n : List.of(soldier, warband)) {
			n.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
		}
		Husk husk = EntityType.HUSK.create(helper.getLevel());
		BlockPos at = helper.absolutePos(new BlockPos(8, 2, 8));
		husk.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
		husk.setNoAi(true);
		husk.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1000);
		husk.getAttribute(Attributes.ARMOR).setBaseValue(0);
		helper.getLevel().addFreshEntity(husk);
		spawned.add(husk);
		//the sword's modifier is put on in the NPC's next tick (equipment change)
		helper.runAfterDelay(3, () -> {
			try {
				double f = NpcRecruits.profile(NpcRecruits.WARBAND).get(NpcRecruits.DAMAGE);
				double s = soldier.getAttributeValue(Attributes.ATTACK_DAMAGE);
				double w = warband.getAttributeValue(Attributes.ATTACK_DAMAGE);
				check(s > 5, "the soldier's sword is not counted: attack " + s);
				check(same(w, s * f), "Warband attack " + w + ", soldier " + s + " x " + f + " = " + s * f);
				float hs = hit(soldier, husk);
				float hw = hit(warband, husk);
				AncientWarfare.LOG.info("WARBAND_HIT soldier {} warband {} ratio {}", hs, hw, hw / hs);
				check(hs > 5 && Math.abs(hw - hs * f) < 1e-3, "sword hit: Warband " + hw + ", soldier " + hs + " x " + f + " = " + hs * f);
				helper.succeed();
			}
			finally {
				spawned.forEach(Entity::discard);
			}
		});
	}

	private record Numbers(double health, double attack, double armour, double speed) {
		static Numbers of(NpcBase n) {
			return new Numbers(n.getAttributeValue(Attributes.MAX_HEALTH), n.getAttributeValue(Attributes.ATTACK_DAMAGE),
					n.getAttributeValue(Attributes.ARMOR), n.getAttributeValue(Attributes.MOVEMENT_SPEED));
		}

		boolean sameAs(Numbers o) {
			return same(health, o.health) && same(attack, o.attack) && same(armour, o.armour) && same(speed, o.speed);
		}
	}

	/*
	 * A live config change (the switch, then a profile list) reaches the recruits already in the world at once, through
	 * the same hook the config load calls; health above the new maximum is cut to it.
	 */
	@GameTest(template = TEMPLATE, batch = "capital_recruits_live")
	public static void liveRecruitConfigRefreshesLoadedNpcs(GameTestHelper helper) {
		List<Entity> spawned = new ArrayList<>();
		boolean was = AWNPCStatics.capitalRecruitsEnabled;
		List<Double> warbandWas = AWNPCStatics.recruitWarband;
		try {
			NpcRecruits.configLoaded(); //the settings as they are now are the last load's
			List<NpcBase> recruits = new ArrayList<>();
			List<Numbers> plain = new ArrayList<>();
			List<Numbers> profiled = new ArrayList<>();
			for (String kind : NpcRecruits.KINDS) {
				NpcBase twin = made(helper, NpcRecruits.baseClass(kind), 1, "", spawned);
				NpcBase npc = made(helper, NpcRecruits.baseClass(kind), 1, kind, spawned);
				npc.setHealth(npc.getMaxHealth());
				recruits.add(npc);
				plain.add(Numbers.of(twin));
				profiled.add(Numbers.of(npc));
			}
			check(!profiled.get(0).sameAs(plain.get(0)), "the knight has no profile numbers to begin with: " + profiled.get(0));
			AWNPCStatics.capitalRecruitsEnabled = false;
			NpcRecruits.configLoaded();
			for (int i = 0; i < recruits.size(); i++) {
				NpcBase npc = recruits.get(i);
				check(Numbers.of(npc).sameAs(plain.get(i)), npc.getRecruitKind() + " after switching off: " + Numbers.of(npc) + ", its class has " + plain.get(i));
				check(npc.getHealth() <= npc.getMaxHealth(), npc.getRecruitKind() + ": health " + npc.getHealth() + " over max " + npc.getMaxHealth());
				check(NpcRecruits.ranged(npc) == 1D, npc.getRecruitKind() + ": arrow factor " + NpcRecruits.ranged(npc));
			}
			AWNPCStatics.capitalRecruitsEnabled = true;
			NpcRecruits.configLoaded();
			for (int i = 0; i < recruits.size(); i++) {
				NpcBase npc = recruits.get(i);
				check(Numbers.of(npc).sameAs(profiled.get(i)), npc.getRecruitKind() + " after switching on again: " + Numbers.of(npc) + ", should be " + profiled.get(i));
			}
			AWNPCStatics.recruitWarband = List.of(2.0D, 2.0D, 5.0D, 1.5D, 1.0D);
			NpcRecruits.configLoaded();
			NpcBase warband = recruits.get(NpcRecruits.KINDS.indexOf(NpcRecruits.WARBAND));
			Numbers p = plain.get(NpcRecruits.KINDS.indexOf(NpcRecruits.WARBAND));
			Numbers now = Numbers.of(warband);
			check(same(now.health, p.health * 2) && same(now.attack, p.attack * 2) && same(now.armour, p.armour + 5) && same(now.speed, p.speed * 1.5),
					"Warband after its profile changed to 2, 2, 5, 1.5: " + now + ", its class has " + p);
			AWNPCStatics.recruitWarband = warbandWas;
			int refreshed = NpcRecruits.refreshLoaded(helper.getLevel().getServer());
			NpcRecruits.configLoaded();
			check(refreshed >= recruits.size(), "refreshLoaded found " + refreshed + " recruits, " + recruits.size() + " are loaded");
			check(Numbers.of(warband).sameAs(profiled.get(NpcRecruits.KINDS.indexOf(NpcRecruits.WARBAND))), "Warband after its profile went back: " + Numbers.of(warband));
			helper.succeed();
		}
		finally {
			AWNPCStatics.capitalRecruitsEnabled = was;
			AWNPCStatics.recruitWarband = warbandWas;
			NpcRecruits.configLoaded();
			spawned.forEach(Entity::discard);
		}
	}

	/* one shot through the owned archers' own path (NpcCombat.performRangedAttack -> ArcherAmmo.shoot): the arrow's base damage */
	private static double shot(GameTestHelper helper, NpcBase shooter, NpcBase target, Long seed) {
		if (seed != null) {
			shooter.getRandom().setSeed(seed);
		}
		((NpcCombat) shooter).performRangedAttack(target, 1.0F);
		List<AbstractArrow> arrows = helper.getLevel().getEntitiesOfClass(AbstractArrow.class, shooter.getBoundingBox().inflate(4), a -> a.getOwner() == shooter);
		check(arrows.size() == 1, "one arrow from " + shooter.getRecruitKind() + ", found " + arrows.size());
		double d = arrows.get(0).getBaseDamage();
		arrows.forEach(Entity::discard);
		return d;
	}

	/*
	 * Tier 1 Wizard against a tier 1 archer, 200 shots each on the owned archers' path: with the same seed per shot every
	 * Wizard arrow is the archer's x the ranged factor; unseeded, the mean ratio is within 0.06 of the factor.
	 */
	@GameTest(template = TEMPLATE)
	public static void wizardTier1ArrowsOver200Shots(GameTestHelper helper) {
		List<Entity> spawned = new ArrayList<>();
		try {
			NpcBase target = made(helper, "soldier", 1, "", spawned);
			target.moveTo(target.getX() + 8, target.getY(), target.getZ());
			NpcBase archer = made(helper, "archer", 1, "", spawned);
			NpcBase wizard = made(helper, "archer", 1, NpcRecruits.WIZARD, spawned);
			wizard.moveTo(archer.getX(), archer.getY(), archer.getZ());
			double f = NpcRecruits.ranged(wizard);
			check(same(f, NpcRecruits.profile(NpcRecruits.WIZARD).get(NpcRecruits.RANGED)), "tier 1 Wizard factor " + f);
			double seededA = 0, seededW = 0, freeA = 0, freeW = 0;
			double worst = 0;
			//unseeded first: each NPC draws from its own random, so the two series are independent
			archer.getRandom().setSeed(7L);
			wizard.getRandom().setSeed(1_000_003L);
			for (int i = 0; i < 200; i++) {
				freeA += shot(helper, archer, target, null);
				freeW += shot(helper, wizard, target, null);
			}
			for (long i = 0; i < 200; i++) {
				long seed = (i + 1) * 0x9E3779B97F4A7C15L;
				double a = shot(helper, archer, target, seed);
				double w = shot(helper, wizard, target, seed);
				seededA += a;
				seededW += w;
				worst = Math.max(worst, Math.abs(w - a * f));
			}
			AncientWarfare.LOG.info("WIZARD_200 seeded archer mean {} wizard mean {} ratio {} worst {}; unseeded archer mean {} wizard mean {} ratio {}",
					seededA / 200, seededW / 200, seededW / seededA, worst, freeA / 200, freeW / 200, freeW / freeA);
			check(worst < 1e-9, "seeded: a Wizard arrow differs from archer x " + f + " by " + worst);
			check(Math.abs(freeW / freeA - f) < 0.06, "unseeded 200 shots: ratio " + freeW / freeA + ", factor " + f);
			helper.succeed();
		}
		finally {
			spawned.forEach(Entity::discard);
		}
	}
}
