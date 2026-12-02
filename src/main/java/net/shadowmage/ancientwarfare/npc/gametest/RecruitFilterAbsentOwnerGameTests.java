package net.shadowmage.ancientwarfare.npc.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.npc.config.AWNPCStatics;
import net.shadowmage.ancientwarfare.npc.entity.NpcBase;
import net.shadowmage.ancientwarfare.npc.entity.NpcPlayerOwned;
import net.shadowmage.ancientwarfare.npc.init.AWNPCEntities;
import net.shadowmage.ancientwarfare.npc.recruit.RecruitFilter;
import net.shadowmage.ancientwarfare.npc.registry.TargetOverrides;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;

/* A tamed pet still counts as its owner's side for recruit throws while the owner is not in the level (logged off, other dimension) */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class RecruitFilterAbsentOwnerGameTests {
	private static void check(boolean condition, String message) {
		if (!condition) {
			throw new GameTestAssertException(message);
		}
	}

	private static ServerPlayer player(GameTestHelper helper, String name) {
		return FakePlayerFactory.get(helper.getLevel(),
				new com.mojang.authlib.GameProfile(UUID.nameUUIDFromBytes(name.getBytes(StandardCharsets.UTF_8)), name));
	}

	private static Wolf wolf(GameTestHelper helper, UUID ownerId, BlockPos at) {
		Wolf wolf = EntityType.WOLF.create(helper.getLevel());
		Vec3 v = Vec3.atBottomCenterOf(helper.absolutePos(at));
		wolf.moveTo(v.x, v.y, v.z, 0, 0);
		wolf.setNoAi(true);
		wolf.setTame(true, false);
		wolf.setOwnerUUID(ownerId);
		helper.getLevel().addFreshEntity(wolf);
		return wolf;
	}

	@GameTest(template = "npc_empty", timeoutTicks = 100)
	public static void petOfAnAbsentOwnerIsOwnSide(GameTestHelper helper) {
		//a fake player is never in the level's player list, so the wolf's getOwner() is null as for a logged-off owner
		ServerPlayer owner = player(helper, "aw_absent_owner");
		ServerPlayer stranger = player(helper, "aw_absent_stranger");
		NpcBase created = AWNPCEntities.createNpc(helper.getLevel(), "combat", "soldier", "");
		check(created instanceof NpcPlayerOwned, "no owned soldier");
		NpcPlayerOwned npc = (NpcPlayerOwned) created;
		npc.setOwner(owner);
		Wolf own = wolf(helper, owner.getUUID(), new BlockPos(6, 2, 8));
		Wolf strangers = wolf(helper, stranger.getUUID(), new BlockPos(10, 2, 8));
		try {
			check(helper.getLevel().getPlayerByUUID(owner.getUUID()) == null, "setup: the owner is in the level");
			check(own.getOwner() == null, "setup: the wolf finds its owner");
			RecruitFilter.Side side = RecruitFilter.Side.of(npc);
			check(!RecruitFilter.ownSide(side, strangers), "control: a stranger's wolf counts as own side");
			boolean ownSide = RecruitFilter.ownSide(side, own);
			boolean hits = RecruitFilter.hits(side, own);
			check(ownSide && !hits, "the owner's wolf while the owner is not in the level: ownSide " + ownSide + " (want true), hits " + hits + " (want false)");
		}
		finally {
			npc.discard();
			own.discard();
			strangers.discard();
		}
		helper.succeed();
	}

	/* with wolves on extra_hostile_mobs, a throw's effect still spares the absent owner's own wolf */
	@GameTest(template = "npc_empty", timeoutTicks = 100, batch = "recruitAbsentOwnerHostileWolf")
	public static void hostileListSparesPetOfAnAbsentOwner(GameTestHelper helper) {
		ServerPlayer owner = player(helper, "aw_absent_owner2");
		ServerPlayer stranger = player(helper, "aw_absent_stranger2");
		NpcBase created = AWNPCEntities.createNpc(helper.getLevel(), "combat", "soldier", "");
		check(created instanceof NpcPlayerOwned, "no owned soldier");
		NpcPlayerOwned npc = (NpcPlayerOwned) created;
		npc.setOwner(owner);
		Wolf own = wolf(helper, owner.getUUID(), new BlockPos(6, 2, 8));
		Wolf strangers = wolf(helper, stranger.getUUID(), new BlockPos(10, 2, 8));
		List<String> oldHostile = AWNPCStatics.extraHostileMobs;
		try {
			AWNPCStatics.extraHostileMobs = List.of("minecraft:wolf");
			TargetOverrides.configLoaded();
			check(own.getOwner() == null, "setup: the wolf finds its owner");
			RecruitFilter.Side side = RecruitFilter.Side.of(npc);
			check(RecruitFilter.hits(side, strangers), "control: a stranger's wolf on extra_hostile_mobs is not hit");
			check(!RecruitFilter.hits(side, own), "hits is true for the owner's wolf on extra_hostile_mobs while the owner is not in the level");
		}
		finally {
			AWNPCStatics.extraHostileMobs = oldHostile;
			TargetOverrides.configLoaded();
			npc.discard();
			own.discard();
			strangers.discard();
		}
		helper.succeed();
	}

	/* the owner's own NPCs do not target the owner's pet while the owner is not in the level, even with wolves on extra_hostile_mobs */
	@GameTest(template = "npc_empty", timeoutTicks = 100, batch = "npcAbsentOwnerHostileWolf")
	public static void ownNpcDoesNotTargetPetOfAnAbsentOwner(GameTestHelper helper) {
		ServerPlayer owner = player(helper, "aw_absent_owner3");
		ServerPlayer stranger = player(helper, "aw_absent_stranger3");
		NpcBase created = AWNPCEntities.createNpc(helper.getLevel(), "combat", "soldier", "");
		check(created instanceof NpcPlayerOwned, "no owned soldier");
		NpcPlayerOwned npc = (NpcPlayerOwned) created;
		npc.setOwner(owner);
		Wolf own = wolf(helper, owner.getUUID(), new BlockPos(6, 2, 8));
		Wolf strangers = wolf(helper, stranger.getUUID(), new BlockPos(10, 2, 8));
		List<String> oldHostile = AWNPCStatics.extraHostileMobs;
		try {
			AWNPCStatics.extraHostileMobs = List.of("minecraft:wolf");
			TargetOverrides.configLoaded();
			check(own.getOwner() == null, "setup: the wolf finds its owner");
			check(npc.canTarget(strangers), "control: the soldier cannot target a stranger's wolf");
			check(npc.canBeAttackedBy(strangers), "control: a stranger's wolf counts as friendly to the soldier");
			boolean canTarget = npc.canTarget(own);
			boolean attackable = npc.canBeAttackedBy(own);
			check(!canTarget && !attackable, "the owner's wolf while the owner is not in the level: canTarget " + canTarget
					+ " (want false), canBeAttackedBy " + attackable + " (want false)");
		}
		finally {
			AWNPCStatics.extraHostileMobs = oldHostile;
			TargetOverrides.configLoaded();
			npc.discard();
			own.discard();
			strangers.discard();
		}
		helper.succeed();
	}
}
