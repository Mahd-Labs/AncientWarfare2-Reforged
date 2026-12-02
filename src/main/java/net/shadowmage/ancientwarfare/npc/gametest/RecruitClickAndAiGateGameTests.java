package net.shadowmage.ancientwarfare.npc.gametest;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.core.owner.Owner;
import net.shadowmage.ancientwarfare.npc.config.AWNPCStatics;
import net.shadowmage.ancientwarfare.npc.entity.NpcBase;
import net.shadowmage.ancientwarfare.npc.entity.NpcCombat;
import net.shadowmage.ancientwarfare.npc.entity.NpcRecruits;
import net.shadowmage.ancientwarfare.npc.gamedata.CapitalRecruit;
import net.shadowmage.ancientwarfare.npc.gamedata.RecruitRefusal;
import net.shadowmage.ancientwarfare.npc.recruit.ChallengeAbility;
import net.shadowmage.ancientwarfare.structure.gamedata.StructureEntry;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/*
 * A double click on Recruit buys one recruit (the server ignores a repeat click right after a purchase), and a
 * recruit's ability obeys AW's AI switch like every other NPC goal.
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class RecruitClickAndAiGateGameTests {
	private static final String TEMPLATE = "npc_empty";

	private static void check(boolean condition, String message) {
		if (!condition) {
			throw new GameTestAssertException(message);
		}
	}

	private static void stockForOne(ServerPlayer p) {
		p.getInventory().add(new ItemStack(Items.IRON_AXE));
		p.getInventory().add(new ItemStack(Items.GOLD_INGOT, 4));
		p.getInventory().add(new ItemStack(CapitalRecruitGameTests.food()));
	}

	/* the second click of a double click (same tick, same player and hall) buys nothing; a later click buys again */
	@GameTest(template = TEMPLATE, batch = "capitalRecruit", timeoutTicks = 100)
	public static void recruitDoubleClickBuysOnce(GameTestHelper helper) {
		ServerPlayer owner = CapitalRecruitGameTests.player(helper, "aw_rec_dblclick", GameType.SURVIVAL);
		StructureEntry e = CapitalRecruitGameTests.norska(helper, owner);
		boolean scheduled = false;
		try {
			//a refused click starts no wait
			CapitalRecruit.Result refused = CapitalRecruit.recruitClick(CapitalRecruitGameTests.hall(helper), owner, NpcRecruits.WARBAND);
			check(refused != null && refused.refusal() == RecruitRefusal.ITEMS, "without stock: " + refused);
			stockForOne(owner);
			stockForOne(owner);
			CapitalRecruit.Result first = CapitalRecruit.recruitClick(CapitalRecruitGameTests.hall(helper), owner, NpcRecruits.WARBAND);
			check(first != null && first.refusal() == RecruitRefusal.NONE, "the first click right after a refusal: " + first);
			CapitalRecruit.Result second = CapitalRecruit.recruitClick(CapitalRecruitGameTests.hall(helper), owner, NpcRecruits.WARBAND);
			check(second == null, "the second click of a double click: " + second);
			check(CapitalRecruitGameTests.spawners(owner) == 1 && CapitalRecruitGameTests.count(owner, Items.IRON_AXE) == 1,
					"after a double click: spawners " + CapitalRecruitGameTests.spawners(owner) + ", axes " + CapitalRecruitGameTests.count(owner, Items.IRON_AXE));
			helper.runAfterDelay(CapitalRecruit.REPEAT_TICKS, () -> {
				try {
					CapitalRecruit.Result later = CapitalRecruit.recruitClick(CapitalRecruitGameTests.hall(helper), owner, NpcRecruits.WARBAND);
					check(later != null && later.refusal() == RecruitRefusal.NONE, "a click " + CapitalRecruit.REPEAT_TICKS + " ticks later: " + later);
					check(CapitalRecruitGameTests.spawners(owner) == 2, "spawners after the later click " + CapitalRecruitGameTests.spawners(owner));
					helper.succeed();
				}
				finally {
					CapitalRecruitGameTests.retire(e);
				}
			});
			scheduled = true;
		}
		finally {
			if (!scheduled) {
				CapitalRecruitGameTests.retire(e);
			}
		}
	}

	private static <T extends Entity> T place(GameTestHelper helper, T e, double x, double z, List<Entity> spawned) {
		Vec3 at = helper.absoluteVec(new Vec3(x, 0, z));
		e.moveTo(at.x, at.y, at.z, 0F, 0F);
		helper.getLevel().addFreshEntity(e);
		spawned.add(e);
		return e;
	}

	private static NpcCombat soldier(GameTestHelper helper, String kind, Owner o, double x, double z, List<Entity> spawned) {
		NpcBase made = net.shadowmage.ancientwarfare.gametest.GameTestSupport.createNpcWithStarterGear(helper.getLevel(), "combat", "soldier", "");
		check(made instanceof NpcCombat, "no soldier");
		NpcCombat npc = (NpcCombat) made;
		npc.setOwner(o);
		npc.setRecruitKind(kind);
		npc.setNoAi(true);
		return place(helper, npc, x, z, spawned);
	}

	private static Mob husk(GameTestHelper helper, double x, double z, LivingEntity target, List<Entity> spawned) {
		Mob m = EntityType.HUSK.create(helper.getLevel());
		m.setNoAi(true);
		place(helper, m, x, z, spawned);
		m.setTarget(target);
		return m;
	}

	/* AI switched off on the NPC, or npc_ai_debug_mode: the ability never fires */
	@GameTest(template = TEMPLATE, batch = "recruit_ability_ai_gate")
	public static void abilityObeysTheAiSwitch(GameTestHelper helper) {
		List<Entity> spawned = new ArrayList<>();
		Owner o = Owner.of(UUID.nameUUIDFromBytes("recruit_ai_gate".getBytes(StandardCharsets.UTF_8)), "ra_ai_gate");
		NpcCombat knight = soldier(helper, NpcRecruits.KNIGHT, o, 8.5, 8.5, spawned);
		NpcCombat ally = soldier(helper, "", o, 9.5, 9.5, spawned);
		Mob a = husk(helper, 5.5, 8.5, ally, spawned);
		husk(helper, 11.5, 8.5, ally, spawned);
		knight.setTarget(a);
		boolean debug = AWNPCStatics.npcAIDebugMode;
		try {
			check(knight.recruitAbilityGoal().ready() == ChallengeAbility.INSTANCE, "the Knight does not fire with its AI on");
			knight.setIsAIEnabled(false);
			check(knight.recruitAbilityGoal().ready() == null, "the Knight fires with its AI switched off");
			knight.setIsAIEnabled(true);
			AWNPCStatics.npcAIDebugMode = true;
			check(knight.recruitAbilityGoal().ready() == null, "the Knight fires in npc_ai_debug_mode");
			AWNPCStatics.npcAIDebugMode = false;
			check(knight.recruitAbilityGoal().ready() == ChallengeAbility.INSTANCE, "the Knight does not fire with its AI back on");
		}
		finally {
			AWNPCStatics.npcAIDebugMode = debug;
			knight.setIsAIEnabled(true);
		}
		spawned.forEach(Entity::discard);
		helper.succeed();
	}
}
