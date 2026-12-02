package net.shadowmage.ancientwarfare.npc.compat.arsnouveau;

import com.hollingsworth.arsnouveau.api.event.EffectResolveEvent;
import com.hollingsworth.arsnouveau.api.event.SpellCastEvent;
import com.hollingsworth.arsnouveau.api.event.SpellDamageEvent;
import com.hollingsworth.arsnouveau.api.event.SpellProjectileHitEvent;
import com.hollingsworth.arsnouveau.api.registry.GlyphRegistry;
import com.hollingsworth.arsnouveau.api.spell.AbstractSpellPart;
import com.hollingsworth.arsnouveau.api.spell.EntitySpellResolver;
import com.hollingsworth.arsnouveau.api.spell.Spell;
import com.hollingsworth.arsnouveau.api.spell.SpellContext;
import com.hollingsworth.arsnouveau.api.spell.wrapped_caster.IWrappedCaster;
import com.hollingsworth.arsnouveau.api.spell.wrapped_caster.LivingCaster;
import com.mojang.authlib.GameProfile;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.npc.entity.NpcCombat;
import net.shadowmage.ancientwarfare.npc.entity.NpcRecruits;
import net.shadowmage.ancientwarfare.npc.gamedata.CapitalRecruit;
import net.shadowmage.ancientwarfare.npc.recruit.RecruitFilter;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/*
 * The trial behind ArsWizardSpikeGameTests: a Wizard casts Ars Nouveau spells through Ars's own entity path
 * (EntitySpellResolver with a LivingCaster) and through a caster of our own, and the events a later ability needs are
 * logged. Each fact gets one line "ars spike S<n> CONFIRMED|REFUTED|NOT REACHED: ...". Test code only.
 */
public final class ArsSpike {
	private static final String TAG = "GameTest ars spike";
	private static final ResourceLocation PROJECTILE = ResourceLocation.fromNamespaceAndPath("ars_nouveau", "glyph_projectile");
	private static final ResourceLocation HARM = ResourceLocation.fromNamespaceAndPath("ars_nouveau", "glyph_harm");
	private static final ResourceLocation SELF = ResourceLocation.fromNamespaceAndPath("ars_nouveau", "glyph_self");
	private static final ResourceLocation HEAL = ResourceLocation.fromNamespaceAndPath("ars_nouveau", "glyph_heal");

	/* the running trial, read by the listeners; null outside it */
	private static Run active;
	private static boolean listening;

	private ArsSpike() {}

	/* a player that counts the chat lines it is sent */
	private static final class CountingPlayer extends FakePlayer {
		int lines;

		CountingPlayer(ServerLevel level, GameProfile profile) {
			super(level, profile);
		}

		@Override
		public void sendSystemMessage(Component message) {
			lines++;
			AncientWarfare.LOG.info("{}: chat line to the owner: {}", TAG, message.getString());
		}

		@Override
		public void sendSystemMessage(Component message, boolean overlay) {
			lines++;
			AncientWarfare.LOG.info("{}: chat line to the owner: {}", TAG, message.getString());
		}
	}

	/* variant B: a caster of our own for an NPC */
	private record NpcCaster(LivingEntity npc) implements IWrappedCaster {
		@Override
		public SpellContext.CasterType getCasterType() {
			return SpellContext.CasterType.LIVING_ENTITY;
		}

		@Override
		public boolean enoughMana(int cost) {
			return true;
		}

		@Override
		public void expendMana(int cost) {}

		@Override
		public Vec3 getPosition() {
			return npc.getEyePosition();
		}

		@Override
		public Direction getFacingDirection() {
			return npc.getDirection();
		}
	}

	private static final class Run {
		NpcCombat wizard;
		NpcCombat soldier;
		Zombie zombie;
		boolean replaceSource;
		boolean filterFriendly;
		boolean cancelProjectileHit;
		final List<String> events = new ArrayList<>();
		final List<String> damageSources = new ArrayList<>();
		final Map<String, String> results = new LinkedHashMap<>();
		int tick;

		void event(String line) {
			if (events.size() < 200) {
				events.add("t" + tick + " " + line);
			}
		}

		void result(String s, String verdict, String line) {
			results.put(s, verdict + ": " + line);
			AncientWarfare.LOG.info("{} {} {}: {}", TAG, s, verdict, line);
		}

		boolean ours(Entity e) {
			return e != null && (e == wizard || e == soldier);
		}
	}

	private static String name(Entity e) {
		return e == null ? "null" : e.getClass().getSimpleName() + "(" + e.getName().getString() + ")";
	}

	private static void listen() {
		if (listening) {
			return;
		}
		listening = true;
		NeoForge.EVENT_BUS.addListener(EventPriority.NORMAL, false, SpellCastEvent.class, e -> {
			Run r = active;
			if (r != null && r.ours(e.getEntity())) {
				r.event("SpellCastEvent caster " + name(e.getEntity()) + " spell " + e.spell.size() + " parts");
			}
		});
		NeoForge.EVENT_BUS.addListener(EventPriority.NORMAL, false, SpellProjectileHitEvent.class, e -> {
			Run r = active;
			if (r == null) {
				return;
			}
			Entity hit = e.getHitResult() instanceof EntityHitResult ehr ? ehr.getEntity() : null;
			r.event("SpellProjectileHitEvent projectile " + e.getEntity().getId() + " hit " + e.getHitResult().getType() + " " + name(hit));
			if (r.cancelProjectileHit && hit == r.soldier) {
				e.setCanceled(true);
				r.event("SpellProjectileHitEvent cancelled on the soldier");
			}
		});
		NeoForge.EVENT_BUS.addListener(EventPriority.NORMAL, false, EffectResolveEvent.Pre.class, e -> {
			Run r = active;
			if (r == null || !r.ours(e.shooter)) {
				return;
			}
			Entity hit = e.rayTraceResult instanceof EntityHitResult ehr ? ehr.getEntity() : null;
			r.event("EffectResolveEvent.Pre shooter " + name(e.shooter) + " effect " + e.resolveEffect.getRegistryName() + " on " + e.rayTraceResult.getType() + " " + name(hit));
			if (r.filterFriendly && e.shooter instanceof NpcCombat npc && hit != null && hit != npc && !RecruitFilter.hits(RecruitFilter.Side.of(npc), hit)) {
				e.setCanceled(true);
				r.event("EffectResolveEvent.Pre cancelled: " + name(hit) + " is spared");
			}
		});
		NeoForge.EVENT_BUS.addListener(EventPriority.NORMAL, false, SpellDamageEvent.Pre.class, e -> {
			Run r = active;
			if (r == null) {
				return;
			}
			DamageSource src = e.damageSource;
			String line = "caster " + name(e.caster) + " target " + name(e.target) + " damage " + e.damage + " source " + src.getMsgId()
					+ " entity " + name(src.getEntity()) + " direct " + name(src.getDirectEntity());
			r.event("SpellDamageEvent.Pre " + line);
			r.damageSources.add(line);
			if (r.replaceSource && e.caster == r.wizard) {
				e.damageSource = r.wizard.damageSources().mobAttack(r.wizard);
				r.event("SpellDamageEvent.Pre source replaced by mobAttack(wizard)");
			}
		});
	}

	private static NpcCombat place(GameTestHelper helper, CountingPlayer p, String kind, BlockPos at) {
		Vec3 v = Vec3.atBottomCenterOf(helper.absolutePos(at));
		p.moveTo(v.x, v.y, v.z, 0, 90);
		p.setXRot(90);
		ItemStack item = CapitalRecruit.recruitItem(helper.getLevel(), kind, 1);
		p.setItemInHand(InteractionHand.MAIN_HAND, item);
		item.use(helper.getLevel(), p, InteractionHand.MAIN_HAND);
		List<NpcCombat> found = helper.getLevel().getEntitiesOfClass(NpcCombat.class, new AABB(helper.absolutePos(at)).inflate(1.5),
				n -> p.getUUID().equals(n.getOwner().getUUID()));
		if (found.size() != 1) {
			throw new net.minecraft.gametest.framework.GameTestAssertException("the " + kind + " item placed " + found.size() + " NPCs at " + at);
		}
		NpcCombat npc = found.get(0);
		npc.setNoAi(true);
		return npc;
	}

	private static void face(LivingEntity caster, Entity target) {
		caster.lookAt(EntityAnchorArgument.Anchor.EYES, target.getEyePosition());
		caster.setYHeadRot(caster.getYRot());
		caster.setYBodyRot(caster.getYRot());
	}

	private static long spellProjectiles(GameTestHelper helper) {
		return helper.getLevel().getEntities((Entity) null, new AABB(helper.absolutePos(BlockPos.ZERO)).inflate(32),
				e -> "ars_nouveau".equals(BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).getNamespace())
						&& BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).getPath().contains("spell_proj")).size();
	}

	/* one cast; true when onCast returned true. Exceptions are recorded, not thrown */
	private static Boolean cast(Run r, LivingEntity caster, IWrappedCaster wrapped, Spell spell, String label) {
		try {
			SpellContext ctx = new SpellContext(caster.level(), spell, caster, wrapped);
			boolean ok = new EntitySpellResolver(ctx).onCast(ItemStack.EMPTY, caster.level());
			r.event(label + " onCast returned " + ok + ", context type " + ctx.getType() + ", caster type " + wrapped.getCasterType());
			return ok;
		} catch (Throwable t) {
			r.event(label + " threw " + t);
			AncientWarfare.LOG.error("{}: {} threw", TAG, label, t);
			return null;
		}
	}

	public static void run(GameTestHelper helper) {
		listen();
		ServerLevel level = helper.getLevel();
		for (int x = 0; x < 16; x++) {
			for (int z = 0; z < 16; z++) {
				helper.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
			}
		}
		String pname = "aw_ars_spike";
		CountingPlayer owner = new CountingPlayer(level, new GameProfile(UUID.nameUUIDFromBytes(pname.getBytes(StandardCharsets.UTF_8)), pname));
		owner.getInventory().clearContent();
		owner.setGameMode(GameType.SURVIVAL);
		owner.getAbilities().instabuild = false;
		Run r = new Run();
		r.wizard = place(helper, owner, NpcRecruits.WIZARD, new BlockPos(2, 2, 7));
		r.soldier = place(helper, owner, NpcRecruits.KNIGHT, new BlockPos(6, 2, 10));
		Zombie zombie = EntityType.ZOMBIE.create(level);
		Vec3 zat = Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(10, 2, 7)));
		zombie.moveTo(zat.x, zat.y, zat.z, 90, 0);
		zombie.setNoAi(true);
		zombie.setPersistenceRequired();
		zombie.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.FIRE_RESISTANCE, 20 * 60, 0, false, false));
		level.addFreshEntity(zombie);
		r.zombie = zombie;
		owner.moveTo(helper.absolutePos(new BlockPos(2, 2, 14)).getCenter());
		int linesAtStart = owner.lines;
		// block snapshot of the test area and 8 around it, after the floor
		BlockPos lo = helper.absolutePos(BlockPos.ZERO).offset(-8, 0, -8);
		BlockPos hi = helper.absolutePos(new BlockPos(15, 10, 15)).offset(8, 0, 8);
		Map<BlockPos, BlockState> before = new HashMap<>();
		for (BlockPos p : BlockPos.betweenClosed(lo, hi)) {
			before.put(p.immutable(), level.getBlockState(p));
		}
		active = r;
		helper.onEachTick(() -> r.tick = (int) helper.getTick());

		// S1: the four glyph ids
		AbstractSpellPart projectile = GlyphRegistry.getSpellPart(PROJECTILE);
		AbstractSpellPart harm = GlyphRegistry.getSpellPart(HARM);
		AbstractSpellPart self = GlyphRegistry.getSpellPart(SELF);
		AbstractSpellPart heal = GlyphRegistry.getSpellPart(HEAL);
		StringBuilder s1 = new StringBuilder();
		boolean allFound = true;
		for (AbstractSpellPart part : new AbstractSpellPart[]{projectile, harm, self, heal}) {
			if (part == null) {
				allFound = false;
				s1.append("null; ");
			} else {
				s1.append(part.getRegistryName()).append(" = ").append(part.getClass().getSimpleName()).append(" cost ").append(part.getCastingCost())
						.append(" enabled ").append(part.isEnabled()).append("; ");
			}
		}
		Spell attack = allFound ? new Spell(projectile, harm) : null;
		Spell healSpell = allFound ? new Spell(self, heal) : null;
		if (allFound) {
			s1.append("Spell(projectile, harm) cost ").append(attack.getCost()).append(" valid ").append(attack.isValid())
					.append("; Spell(self, heal) cost ").append(healSpell.getCost()).append(" valid ").append(healSpell.isValid());
		}
		r.result("S1", allFound ? "CONFIRMED" : "REFUTED", s1.toString());
		// glyph ids for the refused list (R9): every registered id
		AncientWarfare.LOG.info("{}: registered glyph ids {}", TAG, new java.util.TreeSet<>(GlyphRegistry.getSpellpartMap().keySet().stream().map(ResourceLocation::toString).toList()));
		if (!allFound) {
			for (String s : new String[]{"S2", "S3", "S4", "S5", "S6", "S7", "S8", "S9"}) {
				r.result(s, "NOT REACHED", "a glyph id did not resolve");
			}
			active = null;
			helper.fail("ars spike: glyph ids did not resolve: " + s1);
			return;
		}

		float[] hp = new float[4];
		Boolean[] ok = new Boolean[6];
		long[] proj = new long[4];
		// S2 (variant A) at tick 5, checked at 45
		helper.runAtTickTime(5, () -> {
			face(r.wizard, zombie);
			hp[0] = zombie.getHealth();
			LivingCaster caster = new LivingCaster(r.wizard);
			ok[0] = cast(r, r.wizard, caster, attack, "S2 cast A at zombie");
			r.result("S4", caster.getCasterType() == SpellContext.CasterType.LIVING_ENTITY ? "CONFIRMED" : "REFUTED",
					"LivingCaster(wizard).getCasterType() = " + caster.getCasterType());
		});
		helper.runAtTickTime(7, () -> proj[0] = spellProjectiles(helper));
		helper.runAtTickTime(45, () -> {
			boolean hurt = zombie.getHealth() < hp[0];
			r.result("S2", Boolean.TRUE.equals(ok[0]) && proj[0] > 0 && hurt ? "CONFIRMED" : "REFUTED",
					"onCast " + ok[0] + ", spell projectiles 2 ticks later " + proj[0] + ", zombie health " + hp[0] + " -> " + zombie.getHealth());
			r.result("S5a", "INFO", "without listener: damage " + r.damageSources + ", zombie lastHurtByMob " + name(zombie.getLastHurtByMob()));
			r.damageSources.clear();
			zombie.setHealth(zombie.getMaxHealth());
			zombie.setLastHurtByMob(null);
			zombie.invulnerableTime = 0;
		});
		// S3 (variant B) at 50, checked at 90
		helper.runAtTickTime(50, () -> {
			face(r.wizard, zombie);
			hp[1] = zombie.getHealth();
			ok[1] = cast(r, r.wizard, new NpcCaster(r.wizard), attack, "S3 cast B at zombie");
		});
		helper.runAtTickTime(52, () -> proj[1] = spellProjectiles(helper));
		helper.runAtTickTime(90, () -> {
			boolean hurt = zombie.getHealth() < hp[1];
			r.result("S3", Boolean.TRUE.equals(ok[1]) && proj[1] > 0 && hurt ? "CONFIRMED" : "REFUTED",
					"onCast " + ok[1] + ", spell projectiles 2 ticks later " + proj[1] + ", zombie health " + hp[1] + " -> " + zombie.getHealth());
			r.damageSources.clear();
			zombie.setHealth(zombie.getMaxHealth());
			zombie.setLastHurtByMob(null);
			zombie.invulnerableTime = 0;
		});
		// S5 with the replacement at 95, checked at 135
		helper.runAtTickTime(95, () -> {
			r.replaceSource = true;
			face(r.wizard, zombie);
			hp[2] = zombie.getHealth();
			ok[2] = cast(r, r.wizard, new LivingCaster(r.wizard), attack, "S5 cast A at zombie, source replaced");
		});
		helper.runAtTickTime(135, () -> {
			r.replaceSource = false;
			LivingEntity by = zombie.getLastHurtByMob();
			r.result("S5", by == r.wizard && zombie.getHealth() < hp[2] ? "CONFIRMED" : "REFUTED",
					"with the listener: damage " + r.damageSources + ", zombie health " + hp[2] + " -> " + zombie.getHealth() + ", lastHurtByMob " + name(by));
			zombie.setHealth(zombie.getMaxHealth());
		});
		// S6a: friendly fire at the soldier, cancelled on EffectResolveEvent.Pre, at 140, checked at 180
		helper.runAtTickTime(140, () -> {
			r.events.add("---- S6a start");
			r.filterFriendly = true;
			face(r.wizard, r.soldier);
			hp[3] = r.soldier.getHealth();
			ok[3] = cast(r, r.wizard, new LivingCaster(r.wizard), attack, "S6a cast A at the soldier");
		});
		float[] s6b = new float[2];
		helper.runAtTickTime(180, () -> {
			r.filterFriendly = false;
			List<String> order = new ArrayList<>(r.events.subList(r.events.indexOf("---- S6a start"), r.events.size()));
			r.result("S6", Boolean.TRUE.equals(ok[3]) && r.soldier.getHealth() == hp[3] && r.soldier.getActiveEffects().isEmpty() ? "CONFIRMED" : "REFUTED",
					"soldier health " + hp[3] + " -> " + r.soldier.getHealth() + ", effects " + r.soldier.getActiveEffects() + ", events in order " + order);
			// S6b: cancel SpellProjectileHitEvent on the soldier: does the projectile fly on?
			r.events.add("---- S6b start");
			r.cancelProjectileHit = true;
			r.filterFriendly = true;
			face(r.wizard, r.soldier);
			s6b[0] = r.soldier.getHealth();
			cast(r, r.wizard, new LivingCaster(r.wizard), attack, "S6b cast A at the soldier, hit event cancelled");
		});
		List<String> s6bTrack = new ArrayList<>();
		for (int t = 182; t < 220; t += 3) {
			helper.runAtTickTime(t, () -> {
				for (Entity e : helper.getLevel().getEntities((Entity) null, new AABB(helper.absolutePos(BlockPos.ZERO)).inflate(32),
						e -> BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).getPath().contains("spell_proj"))) {
					s6bTrack.add(String.format("t%d %.1f,%.1f,%.1f from soldier", r.tick, e.getX() - r.soldier.getX(), e.getY() - r.soldier.getY(), e.getZ() - r.soldier.getZ()));
				}
			});
		}
		helper.runAtTickTime(220, () -> {
			r.cancelProjectileHit = false;
			r.filterFriendly = false;
			List<String> order = new ArrayList<>(r.events.subList(r.events.indexOf("---- S6b start"), r.events.size()));
			AncientWarfare.LOG.info("{} S6b INFO: SpellProjectileHitEvent cancelled on the soldier: soldier health {} -> {}, projectile track {}, events {}",
					TAG, s6b[0], r.soldier.getHealth(), s6bTrack, order);
		});
		// S7: self-heal below half health at 225, checked at 235
		float[] s7 = new float[1];
		helper.runAtTickTime(225, () -> {
			r.wizard.setHealth(r.wizard.getMaxHealth() * 0.4F);
			s7[0] = r.wizard.getHealth();
			ok[4] = cast(r, r.wizard, new LivingCaster(r.wizard), healSpell, "S7 cast A [self, heal]");
		});
		helper.runAtTickTime(235, () -> {
			r.result("S7", Boolean.TRUE.equals(ok[4]) && r.wizard.getHealth() > s7[0] ? "CONFIRMED" : "REFUTED",
					"onCast " + ok[4] + ", wizard health " + s7[0] + " -> " + r.wizard.getHealth() + " of " + r.wizard.getMaxHealth());
			// S8: no chat line to the owner
			int lines = owner.lines - linesAtStart;
			r.result("S8", lines == 0 ? "CONFIRMED" : "REFUTED", "chat lines to the owning player during the casts: " + lines);
			// S9: no block changed
			List<String> changed = new ArrayList<>();
			for (Map.Entry<BlockPos, BlockState> e : before.entrySet()) {
				BlockState now = level.getBlockState(e.getKey());
				if (now != e.getValue() && changed.size() < 10) {
					changed.add(e.getKey().subtract(helper.absolutePos(BlockPos.ZERO)) + ": " + e.getValue() + " -> " + now);
				}
			}
			r.result("S9", changed.isEmpty() ? "CONFIRMED" : "REFUTED", "blocks changed in the area (" + before.size() + " checked): " + changed);
			AncientWarfare.LOG.info("{}: all events {}", TAG, r.events);
			active = null;
			r.wizard.discard();
			r.soldier.discard();
			zombie.discard();
			boolean pass = r.results.get("S1").startsWith("CONFIRMED")
					&& (r.results.get("S2").startsWith("CONFIRMED") || r.results.get("S3").startsWith("CONFIRMED"))
					&& r.results.get("S4").startsWith("CONFIRMED") && r.results.get("S5").startsWith("CONFIRMED")
					&& r.results.get("S6").startsWith("CONFIRMED") && r.results.get("S7").startsWith("CONFIRMED")
					&& r.results.get("S8").startsWith("CONFIRMED") && r.results.get("S9").startsWith("CONFIRMED");
			AncientWarfare.LOG.info("{}: spike {} {}", TAG, pass ? "PASSES" : "FAILS", r.results);
			if (pass) {
				helper.succeed();
			} else {
				helper.fail("ars spike fails: " + r.results);
			}
		});
	}
}
