package net.shadowmage.ancientwarfare.npc.gametest;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.core.owner.Owner;
import net.shadowmage.ancientwarfare.gametest.GameTestSupport;
import net.shadowmage.ancientwarfare.npc.entity.NpcBase;
import net.shadowmage.ancientwarfare.npc.entity.NpcCombat;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/* A player's commander gives Strength only to NPCs its own owner may command, not to every owner's NPC in range */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class CommanderBuffGameTests {
	private static void check(boolean condition, String message) {
		if (!condition) {
			throw new GameTestAssertException(message);
		}
	}

	private static Owner owner(String name) {
		return Owner.of(UUID.nameUUIDFromBytes(("commander_buff_" + name).getBytes(StandardCharsets.UTF_8)), "cb_" + name);
	}

	private static NpcCombat combat(GameTestHelper helper, String subType, Owner owner, double x, double z, boolean ai, List<Entity> spawned) {
		NpcBase made = GameTestSupport.createNpcWithStarterGear(helper.getLevel(), "combat", subType, "");
		if (!(made instanceof NpcCombat npc)) {
			throw new GameTestAssertException("could not create combat " + subType);
		}
		npc.setOwner(owner);
		npc.setNoAi(!ai);
		npc.setFoodRemaining(6000);
		Vec3 at = helper.absoluteVec(new Vec3(x, 0, z));
		npc.moveTo(at.x, at.y, at.z, 0F, 0F);
		helper.getLevel().addFreshEntity(npc);
		npc.setHomeAreaAtCurrentPosition();
		spawned.add(npc);
		return npc;
	}

	/* the commander's own soldier gets Strength I; another owner's soldier at the same distance never does */
	@GameTest(template = "npc_empty", timeoutTicks = 200, batch = "commanderBuff")
	public static void commanderBuffsOnlyItsOwnersNpcs(GameTestHelper helper) {
		List<Entity> spawned = new ArrayList<>();
		Owner mine = owner("mine");
		combat(helper, "commander", mine, 7.5, 7.5, true, spawned);
		NpcCombat own = combat(helper, "soldier", mine, 4.5, 7.5, false, spawned);
		NpcCombat other = combat(helper, "soldier", owner("other"), 10.5, 7.5, false, spawned);
		boolean[] otherBuffed = {false};
		helper.onEachTick(() -> {
			if (other.hasEffect(MobEffects.DAMAGE_BOOST)) {
				otherBuffed[0] = true;
			}
		});
		helper.succeedWhen(() -> {
			check(!otherBuffed[0], "another owner's soldier 3 blocks from the commander got Strength " + other.getEffect(MobEffects.DAMAGE_BOOST));
			check(own.hasEffect(MobEffects.DAMAGE_BOOST), "the commander's own soldier has no Strength yet");
			check(!other.hasEffect(MobEffects.DAMAGE_BOOST), "another owner's soldier has Strength");
			for (Entity e : spawned) {
				e.discard();
			}
		});
	}
}
