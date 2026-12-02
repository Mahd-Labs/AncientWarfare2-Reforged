package net.shadowmage.ancientwarfare.npc.gametest;

import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.structure.gamedata.StructureEntry;
import net.shadowmage.ancientwarfare.structure.gamedata.StructureMap;
import net.shadowmage.ancientwarfare.structure.init.AWStructureBlocks;
import net.shadowmage.ancientwarfare.structure.template.build.StructureBB;
import net.shadowmage.ancientwarfare.structure.tile.TileProtectionFlag;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/*
 * The "You have conquered X" action bar after a flag claim: shown when the claim conquers the structure for the
 * claimer (also on a second flag of a structure the claimer already holds), not when someone else already holds it
 * (then the chat line says it doesn't count; the flag still becomes the claimer's).
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class ConquestActionBarGameTests {
	private static final String TEMPLATE = "npc_empty";
	private static final String CONQUERED = "gui.ancientwarfarestructure.structure_conquered";

	private static void check(boolean condition, String message) {
		if (!condition) {
			throw new GameTestAssertException(message);
		}
	}

	/* a fake player that keeps what it is shown on the action bar */
	private static final class Watching extends FakePlayer {
		final List<Component> actionBar = new ArrayList<>();

		Watching(GameTestHelper helper, String name) {
			super(helper.getLevel(), new GameProfile(UUID.nameUUIDFromBytes(name.getBytes(java.nio.charset.StandardCharsets.UTF_8)), name));
			Vec3 at = Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(7, 2, 8)));
			moveTo(at.x, at.y, at.z, 0, 0);
		}

		@Override
		public void displayClientMessage(Component message, boolean overlay) {
			if (overlay) {
				actionBar.add(message);
			}
		}

		boolean sawConquered() {
			return actionBar.stream().anyMatch(c -> c.getContents() instanceof TranslatableContents t && t.getKey().equals(CONQUERED));
		}
	}

	private static void floor(GameTestHelper helper) {
		for (int x = 0; x < 16; x++) {
			for (int z = 0; z < 16; z++) {
				helper.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
			}
		}
	}

	/* a structure entry over the test area (x 2-13, y 2-6, z 2-13) in the level's structure map */
	private static void entry(GameTestHelper helper, String name, int value) {
		BlockPos min = helper.absolutePos(new BlockPos(2, 2, 2));
		BlockPos max = helper.absolutePos(new BlockPos(13, 6, 13));
		StructureEntry e = new StructureEntry(new StructureBB(min, max), name, value, min.getX() >> 4, min.getZ() >> 4);
		StructureMap.get(helper.getLevel()).setGeneratedAt(helper.getLevel(), min.getX(), min.getZ(), e, false);
	}

	private static TileProtectionFlag flag(GameTestHelper helper, BlockPos rel) {
		helper.setBlock(rel, AWStructureBlocks.PROTECTION_FLAG.get());
		if (!(helper.getBlockEntity(rel) instanceof TileProtectionFlag tile)) {
			throw new GameTestAssertException("no protection flag tile at " + rel);
		}
		return tile;
	}

	@GameTest(template = TEMPLATE, timeoutTicks = 40, batch = "conquestRecord")
	public static void noConqueredActionBarWithoutCredit(GameTestHelper helper) {
		floor(helper);
		Watching first = new Watching(helper, "aw_cqab_first");
		Watching stranger = new Watching(helper, "aw_cqab_stranger");
		entry(helper, "aw_cqab_struct", 120);
		flag(helper, new BlockPos(4, 2, 4)).onActivatedBy(first);
		check(first.sawConquered(), "the first claimer is shown \"You have conquered\", got " + first.actionBar);

		TileProtectionFlag own = flag(helper, new BlockPos(4, 2, 11));
		first.actionBar.clear();
		own.onActivatedBy(first);
		check(own.isPlayerOwned(), "the first claimer's second flag was claimed");
		check(first.sawConquered(), "a second flag of the claimer's own conquest still shows the action bar, got " + first.actionBar);

		TileProtectionFlag second = flag(helper, new BlockPos(11, 2, 11));
		second.onActivatedBy(stranger);
		check(second.isPlayerOwned(), "the stranger's flag was claimed (the flag becomes theirs)");
		check(!stranger.sawConquered(), "no \"You have conquered\" for a structure someone else holds, got " + stranger.actionBar);
		helper.succeed();
	}
}
