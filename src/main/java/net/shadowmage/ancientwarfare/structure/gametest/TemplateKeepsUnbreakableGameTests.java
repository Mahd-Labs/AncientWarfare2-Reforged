package net.shadowmage.ancientwarfare.structure.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.npc.init.AWNPCBlocks;
import net.shadowmage.ancientwarfare.structure.template.StructureTemplate;
import net.shadowmage.ancientwarfare.structure.template.StructureTemplateManager;
import net.shadowmage.ancientwarfare.structure.template.build.StructureBB;
import net.shadowmage.ancientwarfare.structure.template.build.StructureBuilder;

/*
 * A template built over blocks no player can break (bedrock, a capital hall) leaves them standing: neither a block of
 * the template nor its air replaces them. Other blocks in the way are replaced as before. The builds stand high above
 * the test floor and are removed again.
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class TemplateKeepsUnbreakableGameTests {
	private static final String TEMPLATE = "automation_empty";
	private static final String PACK_TEMPLATE = "EmpireBorderTower";

	private static void check(GameTestHelper helper, boolean condition, String message) {
		if (!condition) {
			helper.fail(message);
		}
	}

	private static void clear(ServerLevel level, StructureBB bb) {
		for (BlockPos p : BlockPos.betweenClosed(bb.min, bb.max)) {
			level.removeBlockEntity(p);
			level.setBlock(p, Blocks.AIR.defaultBlockState(), 2 | 16);
		}
	}

	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 100)
	public static void templateKeepsUnbreakableBlocks(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		StructureTemplate template = StructureTemplateManager.getTemplate(PACK_TEMPLATE).orElse(null);
		check(helper, template != null, "the pack template " + PACK_TEMPLATE + " is not loaded");
		BlockPos posA = helper.absolutePos(new BlockPos(0, 140, 0));
		BlockPos posB = posA.offset(0, 0, 40);
		StructureBuilder a = new StructureBuilder(level, template, Direction.NORTH, posA);
		StructureBuilder b = new StructureBuilder(level, template, Direction.NORTH, posB);
		StructureBB bbA = a.getBoundingBox();
		StructureBB bbB = b.getBoundingBox();
		try {
			//probe: stone everywhere in the build A box, then build: where the stone became air the template places air,
			//where it became another block the template places a block
			for (BlockPos p : BlockPos.betweenClosed(bbA.min, bbA.max)) {
				level.setBlock(p, Blocks.STONE.defaultBlockState(), 2 | 16);
			}
			a.instantConstruction();
			BlockPos airAt = null;
			BlockPos blockAt = null;
			BlockPos blockAt2 = null;
			for (BlockPos p : BlockPos.betweenClosed(bbA.min, bbA.max)) {
				BlockState s = level.getBlockState(p);
				if (airAt == null && s.isAir()) {
					airAt = p.immutable().subtract(bbA.min);
				} else if (!s.isAir() && s.getBlock() != Blocks.STONE && level.getBlockEntity(p) == null) {
					if (blockAt == null) {
						blockAt = p.immutable().subtract(bbA.min);
					} else if (blockAt2 == null) {
						blockAt2 = p.immutable().subtract(bbA.min);
					}
				}
			}
			check(helper, airAt != null && blockAt != null && blockAt2 != null, "the probe found no air or no block positions: " + airAt + " " + blockAt + " " + blockAt2);
			Block expected2 = level.getBlockState(bbA.min.offset(blockAt2)).getBlock();
			//build B over a capital hall where the template places air, bedrock where it places a block, dirt where it places another
			BlockPos hallB = bbB.min.offset(airAt);
			BlockPos bedrockB = bbB.min.offset(blockAt);
			BlockPos dirtB = bbB.min.offset(blockAt2);
			level.setBlock(hallB, AWNPCBlocks.CAPITAL_HALL.get().defaultBlockState(), 2);
			level.setBlock(bedrockB, Blocks.BEDROCK.defaultBlockState(), 2);
			level.setBlock(dirtB, Blocks.DIRT.defaultBlockState(), 2);
			b.instantConstruction();
			check(helper, level.getBlockState(hallB).getBlock() == AWNPCBlocks.CAPITAL_HALL.get(), "the template's air removed the capital hall: " + level.getBlockState(hallB));
			check(helper, level.getBlockState(bedrockB).getBlock() == Blocks.BEDROCK, "the template replaced bedrock: " + level.getBlockState(bedrockB));
			check(helper, level.getBlockState(dirtB).getBlock() == expected2, "an ordinary block was not replaced: " + level.getBlockState(dirtB) + ", expected " + expected2);
			helper.succeed();
		}
		finally {
			clear(level, bbA);
			clear(level, bbB);
		}
	}
}
