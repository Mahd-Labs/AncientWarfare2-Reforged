package net.shadowmage.ancientwarfare.npc.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.TagParser;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.npc.config.AWNPCStatics;
import net.shadowmage.ancientwarfare.npc.entity.ArcherAmmo;
import net.shadowmage.ancientwarfare.npc.entity.NpcBase;
import net.shadowmage.ancientwarfare.npc.entity.NpcCombat;
import net.shadowmage.ancientwarfare.npc.entity.NpcRecruits;
import net.shadowmage.ancientwarfare.npc.entity.NpcTiers;
import net.shadowmage.ancientwarfare.npc.entity.RangeAttackHelper;
import net.shadowmage.ancientwarfare.npc.item.ItemNpcSpawner;

import java.util.ArrayList;
import java.util.List;

/*
 * Capital recruits, the data part: the saved recruit kind, its combat profile from tier 1 (health, melee damage, arrow
 * damage, armour, speed), NPCs without a kind exactly as before (saves made before kinds existed included), the kind
 * through a save and a spawner item, a kind on another class, and the feature switched off.
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class RecruitKindGameTests {
	private static final String TEMPLATE = "npc_empty";
	private static final double EPS = 1e-6;

	/* an NPC saved by the build before recruit kinds (level 3), with its attribute values then */
	private record OldSave(String npcClass, int tier, double health, double damage, double armour, double speed, float hp, String snbt) {}

	private static final List<OldSave> OLD_SAVES = List.of(
			new OldSave("soldier", 1, 33.0D, 1.15D, 0.0D, 0.32499998807907104D, 30.0F,
					"{AbsorptionAmount:0.0f,Air:300s,ArmorDropChances:[1.0f,1.0f,1.0f,1.0f],ArmorItems:[{},{},{},{}],Brain:{memories:{}},CanPickUpLoot:1b,DeathTime:0s,FallDistance:0.0f,FallFlying:0b,Fire:-1s,HandDropChances:[1.0f,1.0f],HandItems:[{count:1,id:\"minecraft:iron_sword\"},{}],Health:30.0f,HurtByTimestamp:0,HurtTime:0s,Invulnerable:0b,LeftHanded:0b,Motion:[0.0d,0.0d,0.0d],NoAI:1b,OnGround:0b,PersistenceRequired:0b,PortalCooldown:0,Pos:[-1.47858025E7d,-58.0d,-1.13323395E7d],Rotation:[5.8179717f,0.0f],UUID:[I;450414752,-2072230643,-1482518334,1446987432],aiEnabled:1b,armorValueOverride:-1,attackDamageOverride:-1,attributes:[{base:0.32499998807907104d,id:\"minecraft:generic.movement_speed\"},{base:60.0d,id:\"minecraft:generic.follow_range\"},{base:1.15d,id:\"minecraft:generic.attack_damage\"},{base:33.0d,id:\"minecraft:generic.max_health\"}],bedDirection:2b,bedPos:0L,donotpursue:0b,food:0,foodValue:0,foundBed:0b,hasCustomEquipment:0b,healsAll:0b,health:30.0f,home:-4064290352665669690L,homeRange:5,homeSetByPlayer:0b,id:\"ancientwarfare:aw_npc_combat\",isSleeping:0b,levelingStats:{entryList:[{level:3,type:\"combat.soldier\",xp:0}],level:3,xp:0},maxHealth:33.0f,maxHealthOverride:-1,npcClass:\"soldier\",originalHeight:0.0f,originalWidth:0.0f,patrolAI:{atPoint:0b,patrolIndex:0,ticksAtPoint:0},skinSettings:{npcTypeName:\"custom\",skinTypeSelected:\"default\"},tier:1,useArmoury:1b}"),
			new OldSave("soldier", 3, 51.5625D, 1.7968749999999998D, 0.0D, 0.32499998807907104D, 30.0F,
					"{AbsorptionAmount:0.0f,Air:300s,ArmorDropChances:[1.0f,1.0f,1.0f,1.0f],ArmorItems:[{},{},{},{}],Brain:{memories:{}},CanPickUpLoot:1b,DeathTime:0s,FallDistance:0.0f,FallFlying:0b,Fire:-1s,HandDropChances:[1.0f,1.0f],HandItems:[{count:1,id:\"minecraft:iron_sword\"},{}],Health:30.0f,HurtByTimestamp:0,HurtTime:0s,Invulnerable:0b,LeftHanded:0b,Motion:[0.0d,0.0d,0.0d],NoAI:1b,OnGround:0b,PersistenceRequired:0b,PortalCooldown:0,Pos:[-1.47858015E7d,-58.0d,-1.13323395E7d],Rotation:[3.0798333f,0.0f],UUID:[I;1954567077,-799257509,-1181801033,1346978655],aiEnabled:1b,armorValueOverride:-1,attackDamageOverride:-1,attributes:[{base:0.32499998807907104d,id:\"minecraft:generic.movement_speed\"},{base:60.0d,id:\"minecraft:generic.follow_range\"},{base:1.7968749999999998d,id:\"minecraft:generic.attack_damage\"},{base:51.5625d,id:\"minecraft:generic.max_health\"}],bedDirection:2b,bedPos:0L,donotpursue:0b,food:0,foodValue:0,foundBed:0b,hasCustomEquipment:0b,healsAll:0b,health:30.0f,home:-4064290077787762746L,homeRange:5,homeSetByPlayer:0b,id:\"ancientwarfare:aw_npc_combat\",isSleeping:0b,levelingStats:{entryList:[{level:3,type:\"combat.soldier\",xp:0}],level:3,xp:0},maxHealth:51.5625f,maxHealthOverride:-1,npcClass:\"soldier\",originalHeight:0.0f,originalWidth:0.0f,patrolAI:{atPoint:0b,patrolIndex:0,ticksAtPoint:0},skinSettings:{npcTypeName:\"custom\",skinTypeSelected:\"default\"},tier:3,useArmoury:1b}"),
			new OldSave("archer", 1, 33.0D, 1.15D, 0.0D, 0.32499998807907104D, 30.0F,
					"{AbsorptionAmount:0.0f,Air:300s,ArmorDropChances:[1.0f,1.0f,1.0f,1.0f],ArmorItems:[{},{},{},{}],Brain:{memories:{}},CanPickUpLoot:1b,DeathTime:0s,FallDistance:0.0f,FallFlying:0b,Fire:-1s,HandDropChances:[1.0f,1.0f],HandItems:[{count:1,id:\"minecraft:bow\"},{}],Health:30.0f,HurtByTimestamp:0,HurtTime:0s,Invulnerable:0b,LeftHanded:0b,Motion:[0.0d,0.0d,0.0d],NoAI:1b,OnGround:0b,PersistenceRequired:0b,PortalCooldown:0,Pos:[-1.47858005E7d,-58.0d,-1.13323395E7d],Rotation:[5.7566752f,0.0f],UUID:[I;582773405,1637043041,-1559347552,-1207328332],aiEnabled:1b,armorValueOverride:-1,attackDamageOverride:-1,attributes:[{base:0.32499998807907104d,id:\"minecraft:generic.movement_speed\"},{base:60.0d,id:\"minecraft:generic.follow_range\"},{base:1.15d,id:\"minecraft:generic.attack_damage\"},{base:33.0d,id:\"minecraft:generic.max_health\"}],bedDirection:2b,bedPos:0L,donotpursue:0b,food:0,foodValue:0,foundBed:0b,hasCustomEquipment:0b,healsAll:0b,health:30.0f,home:-4064289802909855802L,homeRange:5,homeSetByPlayer:0b,id:\"ancientwarfare:aw_npc_combat\",isSleeping:0b,levelingStats:{entryList:[{level:3,type:\"combat.archer\",xp:0}],level:3,xp:0},maxHealth:33.0f,maxHealthOverride:-1,npcClass:\"archer\",originalHeight:0.0f,originalWidth:0.0f,patrolAI:{atPoint:0b,patrolIndex:0,ticksAtPoint:0},skinSettings:{npcTypeName:\"custom\",skinTypeSelected:\"default\"},tier:1,useArmoury:1b}"),
			new OldSave("archer", 3, 51.5625D, 1.7968749999999998D, 0.0D, 0.32499998807907104D, 30.0F,
					"{AbsorptionAmount:0.0f,Air:300s,ArmorDropChances:[1.0f,1.0f,1.0f,1.0f],ArmorItems:[{},{},{},{}],Brain:{memories:{}},CanPickUpLoot:1b,DeathTime:0s,FallDistance:0.0f,FallFlying:0b,Fire:-1s,HandDropChances:[1.0f,1.0f],HandItems:[{count:1,id:\"minecraft:bow\"},{}],Health:30.0f,HurtByTimestamp:0,HurtTime:0s,Invulnerable:0b,LeftHanded:0b,Motion:[0.0d,0.0d,0.0d],NoAI:1b,OnGround:0b,PersistenceRequired:0b,PortalCooldown:0,Pos:[-1.47857995E7d,-58.0d,-1.13323395E7d],Rotation:[3.443564f,0.0f],UUID:[I;-712167625,800280260,-2073848641,-1641140469],aiEnabled:1b,armorValueOverride:-1,attackDamageOverride:-1,attributes:[{base:0.32499998807907104d,id:\"minecraft:generic.movement_speed\"},{base:60.0d,id:\"minecraft:generic.follow_range\"},{base:1.7968749999999998d,id:\"minecraft:generic.attack_damage\"},{base:51.5625d,id:\"minecraft:generic.max_health\"}],bedDirection:2b,bedPos:0L,donotpursue:0b,food:0,foodValue:0,foundBed:0b,hasCustomEquipment:0b,healsAll:0b,health:30.0f,home:-4064289528031948858L,homeRange:5,homeSetByPlayer:0b,id:\"ancientwarfare:aw_npc_combat\",isSleeping:0b,levelingStats:{entryList:[{level:3,type:\"combat.archer\",xp:0}],level:3,xp:0},maxHealth:51.5625f,maxHealthOverride:-1,npcClass:\"archer\",originalHeight:0.0f,originalWidth:0.0f,patrolAI:{atPoint:0b,patrolIndex:0,ticksAtPoint:0},skinSettings:{npcTypeName:\"custom\",skinTypeSelected:\"default\"},tier:3,useArmoury:1b}"),
			new OldSave("farmer", 1, 23.0D, 1.15D, 0.0D, 0.32499998807907104D, 20.0F,
					"{AbsorptionAmount:0.0f,Air:300s,ArmorDropChances:[1.0f,1.0f,1.0f,1.0f],ArmorItems:[{},{},{},{}],Brain:{memories:{}},CanPickUpLoot:0b,DeathTime:0s,FallDistance:0.0f,FallFlying:0b,Fire:-1s,HandDropChances:[1.0f,1.0f],HandItems:[{count:1,id:\"minecraft:iron_hoe\"},{}],Health:20.0f,HurtByTimestamp:0,HurtTime:0s,Invulnerable:0b,LeftHanded:0b,Motion:[0.0d,0.0d,0.0d],NoAI:1b,OnGround:0b,PersistenceRequired:0b,PortalCooldown:0,Pos:[-1.47857985E7d,-58.0d,-1.13323395E7d],Rotation:[0.7033812f,0.0f],UUID:[I;868870580,-1422179805,-1396293176,1522790853],aiEnabled:1b,armorValueOverride:-1,attackDamageOverride:-1,attributes:[{base:0.32499998807907104d,id:\"minecraft:generic.movement_speed\"},{base:60.0d,id:\"minecraft:generic.follow_range\"},{base:1.15d,id:\"minecraft:generic.attack_damage\"},{base:23.0d,id:\"minecraft:generic.max_health\"}],bedDirection:2b,bedPos:0L,donotpursue:0b,food:0,foodValue:0,foundBed:0b,hasCustomEquipment:0b,health:20.0f,home:-4064289253154041914L,homeRange:5,homeSetByPlayer:0b,id:\"ancientwarfare:aw_npc_worker\",isSleeping:0b,levelingStats:{entryList:[{level:3,type:\"worker.farmer\",xp:0}],level:3,xp:0},maxHealth:23.0f,maxHealthOverride:-1,npcClass:\"farmer\",originalHeight:0.0f,originalWidth:0.0f,skinSettings:{npcTypeName:\"custom\",skinTypeSelected:\"default\"},tier:1,useArmoury:1b,workAI:{ticksAtSite:0,workIndex:0},workRandomAI:{ticksAtSite:0}}"),
			new OldSave("farmer", 3, 35.9375D, 1.7968749999999998D, 0.0D, 0.32499998807907104D, 20.0F,
					"{AbsorptionAmount:0.0f,Air:300s,ArmorDropChances:[1.0f,1.0f,1.0f,1.0f],ArmorItems:[{},{},{},{}],Brain:{memories:{}},CanPickUpLoot:0b,DeathTime:0s,FallDistance:0.0f,FallFlying:0b,Fire:-1s,HandDropChances:[1.0f,1.0f],HandItems:[{count:1,id:\"minecraft:iron_hoe\"},{}],Health:20.0f,HurtByTimestamp:0,HurtTime:0s,Invulnerable:0b,LeftHanded:0b,Motion:[0.0d,0.0d,0.0d],NoAI:1b,OnGround:0b,PersistenceRequired:0b,PortalCooldown:0,Pos:[-1.47857975E7d,-58.0d,-1.13323395E7d],Rotation:[4.668237f,0.0f],UUID:[I;122171129,1200505441,-1145824330,-83762349],aiEnabled:1b,armorValueOverride:-1,attackDamageOverride:-1,attributes:[{base:0.32499998807907104d,id:\"minecraft:generic.movement_speed\"},{base:60.0d,id:\"minecraft:generic.follow_range\"},{base:1.7968749999999998d,id:\"minecraft:generic.attack_damage\"},{base:35.9375d,id:\"minecraft:generic.max_health\"}],bedDirection:2b,bedPos:0L,donotpursue:0b,food:0,foodValue:0,foundBed:0b,hasCustomEquipment:0b,health:20.0f,home:-4064288978276134970L,homeRange:5,homeSetByPlayer:0b,id:\"ancientwarfare:aw_npc_worker\",isSleeping:0b,levelingStats:{entryList:[{level:3,type:\"worker.farmer\",xp:0}],level:3,xp:0},maxHealth:35.9375f,maxHealthOverride:-1,npcClass:\"farmer\",originalHeight:0.0f,originalWidth:0.0f,skinSettings:{npcTypeName:\"custom\",skinTypeSelected:\"default\"},tier:3,useArmoury:1b,workAI:{ticksAtSite:0,workIndex:0},workRandomAI:{ticksAtSite:0}}"));

	private static void check(boolean condition, String message) {
		if (!condition) {
			throw new GameTestAssertException(message);
		}
	}

	private static boolean same(double a, double b) {
		return Math.abs(a - b) < EPS * Math.max(1, Math.abs(b));
	}

	private static NpcBase npc(GameTestHelper helper, String type, String subType, List<Entity> spawned) {
		NpcBase npc = net.shadowmage.ancientwarfare.gametest.GameTestSupport.createNpcWithStarterGear(helper.getLevel(), type, subType, "");
		if (npc == null) {
			throw new GameTestAssertException("could not create npc " + type + " " + subType);
		}
		BlockPos at = helper.absolutePos(new BlockPos(1 + spawned.size() % 14, 2, 1 + (spawned.size() / 14) % 14));
		npc.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
		npc.setNoAi(true);
		helper.getLevel().addFreshEntity(npc);
		spawned.add(npc);
		return npc;
	}

	/* an NPC at this tier, level 3, with this kind ("" none) */
	private static NpcBase made(GameTestHelper helper, String type, String subType, int tier, String kind, List<Entity> spawned) {
		NpcBase npc = npc(helper, type, subType, spawned);
		npc.setTier(tier);
		npc.getLevelingStats().setLevel(3);
		npc.setRecruitKind(kind);
		return npc;
	}

	private static NpcBase load(GameTestHelper helper, CompoundTag tag, List<Entity> spawned) {
		Entity entity = net.minecraft.world.entity.EntityType.create(tag, helper.getLevel()).orElse(null);
		if (!(entity instanceof NpcBase copy)) {
			throw new GameTestAssertException("the NPC could not be loaded back");
		}
		spawned.add(copy);
		return copy;
	}

	private static NpcBase reload(GameTestHelper helper, NpcBase npc, List<Entity> spawned) {
		CompoundTag tag = npc.saveWithoutId(new CompoundTag());
		tag.putString("id", net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(npc.getType()).toString());
		return load(helper, tag, spawned);
	}

	private static double base(NpcBase npc, net.minecraft.core.Holder<net.minecraft.world.entity.ai.attributes.Attribute> a) {
		return npc.getAttribute(a).getBaseValue();
	}

	private static double value(NpcBase npc, net.minecraft.core.Holder<net.minecraft.world.entity.ai.attributes.Attribute> a) {
		return npc.getAttribute(a).getValue();
	}

	private static boolean hasKindModifier(NpcBase npc) {
		for (var a : List.of(Attributes.ARMOR, Attributes.MOVEMENT_SPEED, Attributes.MAX_HEALTH, Attributes.ATTACK_DAMAGE)) {
			AttributeInstance i = npc.getAttribute(a);
			if (i != null && i.getModifier(NpcRecruits.MODIFIER_ID) != null) {
				return true;
			}
		}
		return false;
	}

	/* the same numbers as the twin (health, damage, armour, speed: base and value) */
	private static void sameNumbers(NpcBase npc, NpcBase twin, String what) {
		for (var a : List.of(Attributes.MAX_HEALTH, Attributes.ATTACK_DAMAGE, Attributes.ARMOR, Attributes.MOVEMENT_SPEED)) {
			check(same(base(npc, a), base(twin, a)) && same(value(npc, a), value(twin, a)),
					what + ": " + a.getRegisteredName() + " " + base(npc, a) + "/" + value(npc, a) + ", its class has " + base(twin, a) + "/" + value(twin, a));
		}
		check(!hasKindModifier(npc), what + ": a recruit modifier is on it");
		check(NpcRecruits.ranged(npc) == 1D, what + ": arrow factor " + NpcRecruits.ranged(npc));
	}

	/* the profile's numbers against a twin of the same class, tier and level without a kind */
	private static void profileNumbers(NpcBase npc, NpcBase twin, List<Double> p, String what) {
		double h = p.get(NpcRecruits.HEALTH), d = p.get(NpcRecruits.DAMAGE), a = p.get(NpcRecruits.ARMOUR), sp = p.get(NpcRecruits.SPEED);
		double r = p.get(NpcRecruits.RANGED) * NpcTiers.getStepMultiplier(npc.getTier());
		check(same(base(npc, Attributes.MAX_HEALTH), base(twin, Attributes.MAX_HEALTH) * h),
				what + ": max health " + base(npc, Attributes.MAX_HEALTH) + " should be " + base(twin, Attributes.MAX_HEALTH) + " x " + h);
		//the damage factor is on the whole hit (attribute total, weapon included); the base is the class's
		check(same(base(npc, Attributes.ATTACK_DAMAGE), base(twin, Attributes.ATTACK_DAMAGE)) && same(value(npc, Attributes.ATTACK_DAMAGE), value(twin, Attributes.ATTACK_DAMAGE) * d),
				what + ": attack " + base(npc, Attributes.ATTACK_DAMAGE) + "/" + value(npc, Attributes.ATTACK_DAMAGE) + " should be " + base(twin, Attributes.ATTACK_DAMAGE) + "/" + value(twin, Attributes.ATTACK_DAMAGE) + " x " + d);
		check(same(NpcRecruits.ranged(npc), r), what + ": arrow factor " + NpcRecruits.ranged(npc) + " should be " + r);
		check(same(value(npc, Attributes.ARMOR), value(twin, Attributes.ARMOR) + a),
				what + ": armour " + value(npc, Attributes.ARMOR) + " should be " + value(twin, Attributes.ARMOR) + " + " + a);
		check(same(value(npc, Attributes.MOVEMENT_SPEED), value(twin, Attributes.MOVEMENT_SPEED) * sp),
				what + ": speed " + value(npc, Attributes.MOVEMENT_SPEED) + " should be " + value(twin, Attributes.MOVEMENT_SPEED) + " x " + sp);
	}

	private static void discard(List<Entity> spawned) {
		spawned.forEach(Entity::discard);
	}

	/* NPCs saved before recruit kinds existed load with exactly the numbers they had, no kind and no modifier */
	@GameTest(template = TEMPLATE)
	public static void oldSavesLoadUnchanged(GameTestHelper helper) throws Exception {
		List<Entity> spawned = new ArrayList<>();
		try {
			for (OldSave o : OLD_SAVES) {
				String what = o.npcClass + " tier " + o.tier;
				CompoundTag tag = TagParser.parseTag(o.snbt);
				check(!tag.contains("recruitKind"), what + ": the old save has a kind");
				NpcBase npc = load(helper, tag, spawned);
				check(npc.getRecruitKind().isEmpty() && npc.getTier() == o.tier && o.npcClass.equals(npc.getNpcClass()), what + ": loaded as " + npc.getNpcClass() + " tier " + npc.getTier() + " kind " + npc.getRecruitKind());
				check(same(value(npc, Attributes.MAX_HEALTH), o.health) && same(value(npc, Attributes.ATTACK_DAMAGE), o.damage)
								&& same(value(npc, Attributes.ARMOR), o.armour) && same(value(npc, Attributes.MOVEMENT_SPEED), o.speed) && npc.getHealth() == o.hp,
						what + ": health " + value(npc, Attributes.MAX_HEALTH) + " damage " + value(npc, Attributes.ATTACK_DAMAGE) + " armour " + value(npc, Attributes.ARMOR)
								+ " speed " + value(npc, Attributes.MOVEMENT_SPEED) + " hp " + npc.getHealth() + ", saved with " + o);
				check(!hasKindModifier(npc), what + ": a recruit modifier after the load");
				check(!npc.saveWithoutId(new CompoundTag()).contains("recruitKind"), what + ": saved again with a kind key");
			}
			helper.succeed();
		}
		finally {
			discard(spawned);
		}
	}

	/* each kind's profile at tier 1 and at tier 3, on its class, against a twin without a kind */
	@GameTest(template = TEMPLATE)
	public static void recruitProfilesAtTier1And3(GameTestHelper helper) {
		List<Entity> spawned = new ArrayList<>();
		try {
			check(AWNPCStatics.capitalRecruitsEnabled, "capital recruits are off in the test server");
			for (int tier : new int[]{1, 3}) {
				for (String kind : NpcRecruits.KINDS) {
					String cls = NpcRecruits.baseClass(kind);
					NpcBase twin = made(helper, "combat", cls, tier, "", spawned);
					NpcBase npc = made(helper, "combat", cls, tier, kind, spawned);
					check(kind.equals(npc.getRecruitKind()), kind + ": the kind should be set, is " + npc.getRecruitKind());
					profileNumbers(npc, twin, NpcRecruits.profile(kind), kind + " tier " + tier);
				}
			}
			//the defaults, as decided
			check(NpcRecruits.profile(NpcRecruits.KNIGHT).equals(List.of(1.15D, 1.0D, 4.0D, 1.0D, 1.0D)), "knight " + NpcRecruits.profile(NpcRecruits.KNIGHT));
			check(NpcRecruits.profile(NpcRecruits.WARBAND).equals(List.of(1.0D, 1.15D, 0.0D, 1.10D, 1.0D)), "warband " + NpcRecruits.profile(NpcRecruits.WARBAND));
			check(NpcRecruits.profile(NpcRecruits.WIZARD).equals(List.of(1.0D, 1.0D, 0.0D, 1.05D, 1.20D)), "wizard " + NpcRecruits.profile(NpcRecruits.WIZARD));
			check(NpcRecruits.profile(NpcRecruits.SAPPER).equals(List.of(1.10D, 1.0D, 3.0D, 1.0D, 1.0D)), "sapper " + NpcRecruits.profile(NpcRecruits.SAPPER));
			helper.succeed();
		}
		finally {
			discard(spawned);
		}
	}

	/* the kind survives a save and load and a spawner item, with its numbers (armour and speed are transient) */
	@GameTest(template = TEMPLATE)
	public static void recruitKindSurvivesSaveAndSpawnerItem(GameTestHelper helper) {
		List<Entity> spawned = new ArrayList<>();
		try {
			for (String kind : NpcRecruits.KINDS) {
				NpcBase npc = made(helper, "combat", NpcRecruits.baseClass(kind), 1, kind, spawned);
				CompoundTag tag = npc.saveWithoutId(new CompoundTag());
				check(kind.equals(tag.getString("recruitKind")), kind + ": the save holds \"" + tag.getString("recruitKind") + "\"");
				NpcBase loaded = reload(helper, npc, spawned);
				check(kind.equals(loaded.getRecruitKind()), kind + ": after a load the kind is " + loaded.getRecruitKind());
				sameAs(loaded, npc, kind + " after a load");
				NpcBase unpacked = ItemNpcSpawner.createNpcFromItem(helper.getLevel(), ItemNpcSpawner.getSpawnerItemForNpc(npc));
				check(unpacked != null, kind + ": the spawner item makes no NPC");
				unpacked.moveTo(npc.getX(), npc.getY(), npc.getZ() + 1);
				helper.getLevel().addFreshEntity(unpacked);
				spawned.add(unpacked);
				check(kind.equals(unpacked.getRecruitKind()) && unpacked.getTier() == 1, kind + ": from the spawner item: tier " + unpacked.getTier() + " kind " + unpacked.getRecruitKind());
				sameAs(unpacked, npc, kind + " from the spawner item");
			}
			helper.succeed();
		}
		finally {
			discard(spawned);
		}
	}

	private static void sameAs(NpcBase npc, NpcBase original, String what) {
		for (var a : List.of(Attributes.MAX_HEALTH, Attributes.ATTACK_DAMAGE, Attributes.ARMOR, Attributes.MOVEMENT_SPEED)) {
			check(same(value(npc, a), value(original, a)), what + ": " + a.getRegisteredName() + " " + value(npc, a) + ", was " + value(original, a));
		}
		check(NpcRecruits.ranged(npc) == NpcRecruits.ranged(original), what + ": arrow factor " + NpcRecruits.ranged(npc));
	}

	/* the arrow's base damage of one shot, the random part fixed by the seed */
	private static double arrowDamage(GameTestHelper helper, NpcBase shooter, NpcBase target, boolean helperPath) {
		shooter.getRandom().setSeed(42L);
		if (helperPath) {
			RangeAttackHelper.doRangedAttack(shooter, target, 1.0F, 0F);
		} else {
			ArcherAmmo.shoot((NpcCombat) shooter, target, 1.0F, 0F);
		}
		AABB box = shooter.getBoundingBox().inflate(4);
		List<AbstractArrow> arrows = helper.getLevel().getEntitiesOfClass(AbstractArrow.class, box, a -> a.getOwner() == shooter);
		check(arrows.size() == 1, "one arrow from " + shooter.getRecruitKind() + ", found " + arrows.size());
		double d = arrows.get(0).getBaseDamage();
		arrows.get(0).discard();
		return d;
	}

	/* the Wizard's arrows hit harder by its ranged factor; an archer without kind, and a soldier kind, as before */
	@GameTest(template = TEMPLATE)
	public static void wizardArrowsHitHarder(GameTestHelper helper) {
		List<Entity> spawned = new ArrayList<>();
		try {
			NpcBase target = made(helper, "combat", "soldier", 1, "", spawned);
			target.moveTo(target.getX() + 8, target.getY(), target.getZ());
			NpcBase plain = made(helper, "combat", "archer", 1, "", spawned);
			NpcBase wizard = made(helper, "combat", "archer", 1, NpcRecruits.WIZARD, spawned);
			double f = NpcRecruits.profile(NpcRecruits.WIZARD).get(NpcRecruits.RANGED);
			for (boolean helperPath : new boolean[]{false, true}) {
				String path = helperPath ? "RangeAttackHelper" : "ArcherAmmo";
				wizard.moveTo(plain.getX(), plain.getY(), plain.getZ());
				double p = arrowDamage(helper, plain, target, helperPath);
				double w = arrowDamage(helper, wizard, target, helperPath);
				check(p > 0 && same(w, p * f), path + ": wizard arrow " + w + ", plain " + p + " x " + f);
			}
			NpcBase knightArcher = made(helper, "combat", "archer", 1, NpcRecruits.KNIGHT, spawned);
			knightArcher.moveTo(plain.getX(), plain.getY(), plain.getZ());
			check(same(arrowDamage(helper, knightArcher, target, false), arrowDamage(helper, plain, target, false)), "a knight kind on an archer changed its arrows");
			helper.succeed();
		}
		finally {
			discard(spawned);
		}
	}

	/* a kind on a class it is not built on (or a worker, or a legacy combat NPC without class) is kept and ignored */
	@GameTest(template = TEMPLATE)
	public static void recruitKindOnTheWrongClassIsIgnored(GameTestHelper helper) {
		List<Entity> spawned = new ArrayList<>();
		try {
			String[][] cases = {{"combat", "archer", NpcRecruits.KNIGHT}, {"combat", "soldier", NpcRecruits.WIZARD}, {"combat", "medic", NpcRecruits.SAPPER},
					{"worker", "farmer", NpcRecruits.WARBAND}};
			for (String[] c : cases) {
				for (int tier : new int[]{1, 3}) {
					String what = c[2] + " on a " + c[1] + " tier " + tier;
					NpcBase twin = made(helper, c[0], c[1], tier, "", spawned);
					NpcBase npc = made(helper, c[0], c[1], tier, c[2], spawned);
					check(c[2].equals(npc.getRecruitKind()), what + ": the kind is kept, is " + npc.getRecruitKind());
					sameNumbers(npc, twin, what);
					NpcBase loaded = reload(helper, npc, spawned);
					check(c[2].equals(loaded.getRecruitKind()), what + ": the kind after a load is " + loaded.getRecruitKind());
					sameNumbers(loaded, twin, what + " after a load");
				}
			}
			//a legacy combat NPC (no class: its main hand decides) with a kind
			NpcBase legacy = made(helper, "combat", "soldier", 1, "", spawned);
			NpcBase twin = made(helper, "combat", "soldier", 1, "", spawned);
			legacy.setNpcClass("");
			twin.setNpcClass("");
			legacy.setRecruitKind(NpcRecruits.KNIGHT);
			sameNumbers(legacy, twin, "knight on a legacy combat NPC");
			//an unknown word loads as no kind
			CompoundTag tag = made(helper, "combat", "soldier", 1, "", spawned).saveWithoutId(new CompoundTag());
			tag.putString("id", "ancientwarfare:aw_npc_combat");
			tag.putString("recruitKind", "paladin");
			NpcBase odd = load(helper, tag, spawned);
			check(odd.getRecruitKind().isEmpty() && !hasKindModifier(odd), "an unknown kind loads as none, has " + odd.getRecruitKind());
			//"none" clears a kind and its modifier
			NpcBase sapper = made(helper, "combat", "soldier", 1, NpcRecruits.SAPPER, spawned);
			check(hasKindModifier(sapper), "a sapper has its armour modifier");
			sapper.setRecruitKind("none");
			check(sapper.getRecruitKind().isEmpty() && !hasKindModifier(sapper), "\"none\" clears the kind and its armour");
			helper.succeed();
		}
		finally {
			discard(spawned);
		}
	}

	/* capital_recruits_enabled off: recruits keep their kind and have their class's numbers; on again, the profile is back */
	@GameTest(template = TEMPLATE, batch = "capital_recruits_off")
	public static void recruitsOffGiveClassNumbers(GameTestHelper helper) {
		List<Entity> spawned = new ArrayList<>();
		boolean was = AWNPCStatics.capitalRecruitsEnabled;
		try {
			AWNPCStatics.capitalRecruitsEnabled = false;
			for (String kind : NpcRecruits.KINDS) {
				String cls = NpcRecruits.baseClass(kind);
				NpcBase twin = made(helper, "combat", cls, 3, "", spawned);
				NpcBase npc = made(helper, "combat", cls, 3, kind, spawned);
				check(kind.equals(npc.getRecruitKind()), kind + ": the kind is kept with the feature off");
				sameNumbers(npc, twin, kind + " with recruits off");
				NpcBase loaded = reload(helper, npc, spawned);
				check(kind.equals(loaded.getRecruitKind()), kind + ": the kind after a load with the feature off");
				sameNumbers(loaded, twin, kind + " loaded with recruits off");
				AWNPCStatics.capitalRecruitsEnabled = true;
				NpcBase back = reload(helper, loaded, spawned);
				profileNumbers(back, twin, NpcRecruits.profile(kind), kind + " loaded with recruits on again");
				AWNPCStatics.capitalRecruitsEnabled = false;
			}
			helper.succeed();
		}
		finally {
			AWNPCStatics.capitalRecruitsEnabled = was;
			discard(spawned);
		}
	}

	/*
	 * recruit_profile_* lists: health, damage, ranged 0.1 to 10, armour 0 to 30, speed 0.5 to 2.0 (speed 0.3 is 0.5, 5 is
	 * 2.0, ranged 0 is 0.1); a list of another length (4 or 6 numbers) gives the default
	 */
	@GameTest(template = TEMPLATE)
	public static void recruitProfileListsAreClamped(GameTestHelper helper) {
		List<Double> d = AWNPCStatics.RECRUIT_KNIGHT_DEFAULT;
		check(AWNPCStatics.profileList(List.of(1.0, 2.0, 0.0, 1.0), d, "t").equals(d), "a four-number list gives the default");
		check(AWNPCStatics.profileList(List.of(1.0, 1.0, 1.0, 0.0, 1.0, 1.0), d, "t").equals(d), "a six-number list gives the default");
		check(AWNPCStatics.profileList(null, d, "t").equals(d), "no list gives the default");
		List<Double> low = AWNPCStatics.profileList(List.of(0.0, 0.0, -3.0, 0.3, 0.0), d, "t");
		check(low.equals(List.of(0.1D, 0.1D, 0.0D, 0.5D, 0.1D)), "clamped low (speed 0.3 to 0.5, ranged 0 to 0.1): " + low);
		List<Double> high = AWNPCStatics.profileList(List.of(20.0, 20.0, 50.0, 5.0, 20.0), d, "t");
		check(high.equals(List.of(10.0D, 10.0D, 30.0D, 2.0D, 10.0D)), "clamped high (speed 5 to 2.0): " + high);
		helper.succeed();
	}

	/* a tier 3 Wizard's arrows: plain tier 1 archer x 1.20 x the tier 3 step (1.5625); a plain tier 3 archer as a tier 1 one */
	@GameTest(template = TEMPLATE)
	public static void wizardArrowsScaleWithTier(GameTestHelper helper) {
		List<Entity> spawned = new ArrayList<>();
		try {
			NpcBase target = made(helper, "combat", "soldier", 1, "", spawned);
			target.moveTo(target.getX() + 8, target.getY(), target.getZ());
			NpcBase plain1 = made(helper, "combat", "archer", 1, "", spawned);
			NpcBase plain3 = made(helper, "combat", "archer", 3, "", spawned);
			NpcBase wizard3 = made(helper, "combat", "archer", 3, NpcRecruits.WIZARD, spawned);
			plain3.moveTo(plain1.getX(), plain1.getY(), plain1.getZ());
			wizard3.moveTo(plain1.getX(), plain1.getY(), plain1.getZ());
			double step = NpcTiers.getStepMultiplier(3);
			check(same(step, 1.5625D), "the tier 3 step is " + step);
			double p1 = arrowDamage(helper, plain1, target, false);
			double p3 = arrowDamage(helper, plain3, target, false);
			double w3 = arrowDamage(helper, wizard3, target, false);
			check(same(p3, p1), "a plain tier 3 archer's arrow " + p3 + ", tier 1 " + p1);
			check(same(w3, p1 * 1.20D * step), "a tier 3 wizard's arrow " + w3 + ", should be " + p1 + " x 1.20 x " + step);
			helper.succeed();
		}
		finally {
			discard(spawned);
		}
	}

	/* a recruit on its class is named by its kind (Knight, Warband, Wizard, Sapper); without a kind, or on another class, the class name */
	@GameTest(template = TEMPLATE)
	public static void recruitsAreNamedByKind(GameTestHelper helper) {
		List<Entity> spawned = new ArrayList<>();
		try {
			for (String kind : NpcRecruits.KINDS) {
				NpcBase npc = made(helper, "combat", NpcRecruits.baseClass(kind), 1, kind, spawned);
				String key = ((net.minecraft.network.chat.contents.TranslatableContents) npc.getName().getContents()).getKey();
				check(key.equals("entity.ancientwarfarenpc.recruit." + kind + ".name"), kind + ": named " + key);
			}
			NpcBase soldier = made(helper, "combat", "soldier", 1, "", spawned);
			check(((net.minecraft.network.chat.contents.TranslatableContents) soldier.getName().getContents()).getKey().equals("entity.ancientwarfarenpc.combat.soldier.name"),
					"a soldier is named " + soldier.getName().getString());
			NpcBase wrong = made(helper, "combat", "archer", 1, NpcRecruits.KNIGHT, spawned);
			check(((net.minecraft.network.chat.contents.TranslatableContents) wrong.getName().getContents()).getKey().equals("entity.ancientwarfarenpc.combat.archer.name"),
					"a knight kind on an archer is named " + wrong.getName().getString());
			helper.succeed();
		}
		finally {
			discard(spawned);
		}
	}
}
