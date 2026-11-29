package net.shadowmage.ancientwarfare.npc.gametest;

import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.npc.ai.NpcNavigator;
import net.shadowmage.ancientwarfare.npc.entity.NpcPlayerOwned;
import net.shadowmage.ancientwarfare.npc.init.AWNPCEntities;
import net.shadowmage.ancientwarfare.npc.npc_command.NpcCommand;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

/*
 * Path searches: an NPC searches only on the ground, in water or lava, or riding (as vanilla); a search before it has
 * landed gave nothing and held the NPC back as if the place could not be reached.
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class PathSearchGameTests {
	private static final String TEMPLATE = "npc_empty";

	private static void check(GameTestHelper helper, boolean condition, String message) {
		if (!condition) {
			helper.fail(message);
		}
	}

	/*
	 * A soldier given a Move order in its first tick while it still falls (spawned 5 blocks above the floor) searches no
	 * path in the air, and when it lands the navigator does not hold off that spot as one it could not reach. (A Move
	 * order lasts one tick, so one given in the air is not walked; vanilla gives no path there either.)
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 300)
	public static void pathSearchWaitsUntilLanded(GameTestHelper helper) {
		for (int x = 0; x < 16; x++) {
			for (int z = 0; z < 16; z++) {
				helper.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
			}
		}
		ServerPlayer owner = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.nameUUIDFromBytes("aw_pathland".getBytes(StandardCharsets.UTF_8)), "aw_pathland"));
		NpcPlayerOwned npc = (NpcPlayerOwned) AWNPCEntities.createNpc(helper.getLevel(), "combat", "soldier", "");
		npc.setOwner(owner);
		npc.setFoodRemaining(6000);
		//its home on the floor below, then 5 blocks up
		Vec3 home = Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(3, 2, 3)));
		npc.moveTo(home.x, home.y, home.z, 0, 0);
		npc.setHomeAreaAtCurrentPosition();
		npc.setHomeSetByPlayer(true);
		npc.moveTo(home.x, home.y + 5, home.z, 0, 0);
		helper.getLevel().addFreshEntity(npc);
		BlockPos spot = helper.absolutePos(new BlockPos(11, 2, 11));
		npc.handlePlayerCommand(new NpcCommand.Command(NpcCommand.CommandType.MOVE, spot));
		NpcNavigator navigator = (NpcNavigator) npc.getNavigation();
		boolean[] landed = {false};
		helper.onEachTick(() -> {
			if (!landed[0] && npc.onGround()) {
				landed[0] = true;
			}
			if (!landed[0]) {
				check(helper, navigator.pathsCalculated == 0, "searched " + navigator.pathsCalculated + " paths in the air (tick " + npc.tickCount + ")");
			}
		});
		helper.succeedWhen(() -> {
			check(helper, landed[0], "landed");
			check(helper, !navigator.waitsAfterFailedSearch(spot), "holds off its Move spot after landing, as if it could not reach it");
		});
	}
}
