package net.shadowmage.ancientwarfare.npc.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;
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

/* Recruit abilities (Hex potion, Sapper satchel, Ars Wizard) spare a mob on the server's ignored_mobs list */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class RecruitFilterIgnoreGameTests {
	private static void check(boolean condition, String message) {
		if (!condition) {
			throw new GameTestAssertException(message);
		}
	}

	private static Mob mob(GameTestHelper helper, EntityType<? extends Mob> type, BlockPos at) {
		Mob mob = type.create(helper.getLevel());
		Vec3 v = Vec3.atBottomCenterOf(helper.absolutePos(at));
		mob.moveTo(v.x, v.y, v.z, 0, 0);
		mob.setNoAi(true);
		helper.getLevel().addFreshEntity(mob);
		return mob;
	}

	/* T13 */
	@GameTest(template = "npc_empty", timeoutTicks = 100, batch = "npcTargetsT13")
	public static void recruitThrowsSpareAnIgnoredMob(GameTestHelper helper) {
		String name = "aw_targets_t13";
		ServerPlayer owner = net.neoforged.neoforge.common.util.FakePlayerFactory.get(helper.getLevel(),
				new com.mojang.authlib.GameProfile(UUID.nameUUIDFromBytes(name.getBytes(StandardCharsets.UTF_8)), name));
		NpcBase created = AWNPCEntities.createNpc(helper.getLevel(), "combat", "soldier", "");
		check(created instanceof NpcPlayerOwned, "no owned soldier");
		NpcPlayerOwned npc = (NpcPlayerOwned) created;
		npc.setOwner(owner);
		Mob zombie = mob(helper, EntityType.ZOMBIE, new BlockPos(9, 2, 7));
		Mob husk = mob(helper, EntityType.HUSK, new BlockPos(9, 2, 11));
		List<String> oldIgnored = AWNPCStatics.ignoredMobs;
		try {
			AWNPCStatics.ignoredMobs = List.of("minecraft:zombie");
			TargetOverrides.configLoaded();
			RecruitFilter.Side side = RecruitFilter.Side.of(npc);
			check(RecruitFilter.hits(side, husk), "control: a recruit's throw does not hit a listed husk");
			check(!RecruitFilter.hits(side, zombie), "a recruit's throw hits a zombie on ignored_mobs");
		}
		finally {
			AWNPCStatics.ignoredMobs = oldIgnored;
			TargetOverrides.configLoaded();
			npc.discard();
			zombie.discard();
			husk.discard();
		}
		helper.succeed();
	}
}
