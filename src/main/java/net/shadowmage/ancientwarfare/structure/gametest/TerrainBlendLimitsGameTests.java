package net.shadowmage.ancientwarfare.structure.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.structure.config.AWStructureStatics;
import net.shadowmage.ancientwarfare.structure.gamedata.StructureEntry;
import net.shadowmage.ancientwarfare.structure.gamedata.StructureMap;
import net.shadowmage.ancientwarfare.structure.gamedata.TownEntry;
import net.shadowmage.ancientwarfare.structure.gamedata.TownMap;
import net.shadowmage.ancientwarfare.core.gamedata.AWGameData;
import net.shadowmage.ancientwarfare.structure.template.StructureTemplate;
import net.shadowmage.ancientwarfare.structure.template.build.StructureBB;
import net.shadowmage.ancientwarfare.structure.template.build.validation.StructureValidationType;
import net.shadowmage.ancientwarfare.structure.template.build.validation.StructureValidator;
import net.shadowmage.ancientwarfare.structure.template.build.validation.properties.StructureValidationProperties;
import net.shadowmage.ancientwarfare.structure.worldgen.WorldStructureGenerator;

import java.util.Collections;

/*
 * Limits on the world-gen blend border and slope cut of ground structures: they never leave a step steeper than
 * max(2, the natural step) between neighbouring columns around the footprint, never open a fluid to air, and the
 * overlap check covers everything they reach. Each site is built on a stone plateau in a far chunk.
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class TerrainBlendLimitsGameTests {
	private static final String TEMPLATE = "automation_empty";
	/* columns checked around the footprint: the widest reach (10) and the ring outside it */
	private static final int AROUND = 11;

	private static void check(GameTestHelper helper, boolean condition, String message) {
		if (!condition) {
			helper.fail(message);
		}
	}

	private record Site(ServerLevel level, BlockPos pos, StructureBB bb, StructureTemplate template, StructureValidator validator) {
		int top(int x, int z) {
			return WorldStructureGenerator.getTargetY(level, x, z, false, bb.max.getY() + 60);
		}

		void set(int minX, int maxX, int minZ, int maxZ, int fromY, int toY, BlockState state) {
			for (int x = minX; x <= maxX; x++) {
				for (int z = minZ; z <= maxZ; z++) {
					for (int y = fromY; y <= toY; y++) {
						level.setBlock(new BlockPos(x, y, z), state, 2);
					}
				}
			}
		}

		int[][] tops() {
			int n = bb.getXSize() + 2 * AROUND;
			int m = bb.getZSize() + 2 * AROUND;
			int[][] ret = new int[n][m];
			for (int i = 0; i < n; i++) {
				for (int j = 0; j < m; j++) {
					ret[i][j] = top(bb.min.getX() - AROUND + i, bb.min.getZ() - AROUND + j);
				}
			}
			return ret;
		}

		boolean inFootprint(int i, int j) {
			return i >= AROUND && i < AROUND + bb.getXSize() && j >= AROUND && j < AROUND + bb.getZSize();
		}

		void build() {
			validator.preGenerationWorldGen(level, pos, Direction.NORTH, template, bb);
		}
	}

	/*
	 * a size x size ground template (border 0, height 4, no fill or leveling) whose footprint's min corner is at a far
	 * spot, with its ground (bb.min.y - 1) at groundY; the plateau around it is stone up to plateauY
	 */
	private static Site site(GameTestHelper helper, int index, int size, int groundY, int plateauY) {
		ServerLevel level = helper.getLevel();
		BlockPos far = helper.absolutePos(BlockPos.ZERO).offset(-7900, 0, 7900 + index * 128);
		for (int cx = (far.getX() - 32) >> 4; cx <= (far.getX() + size + 32) >> 4; cx++) {
			for (int cz = (far.getZ() - 32) >> 4; cz <= (far.getZ() + size + 32) >> 4; cz++) {
				level.getChunk(cx, cz);
			}
		}
		int flat = WorldStructureGenerator.getTargetY(level, far.getX(), far.getZ(), false);
		Vec3i dims = new Vec3i(size, 4, size);
		StructureTemplate template = new StructureTemplate("gametest_blend_limits", Collections.emptySet(), dims, Vec3i.ZERO);
		template.setBlockRules(new java.util.HashMap<>());
		template.setTemplateData(new short[size * 4 * size]);
		StructureValidator validator = StructureValidationType.GROUND.getValidator();
		validator.setPropertyValue(StructureValidationProperties.BORDER_SIZE, 0);
		validator.setPropertyValue(StructureValidationProperties.MAX_FILL, 0);
		validator.setPropertyValue(StructureValidationProperties.MAX_LEVELING, 0);
		validator.setPropertyValue(StructureValidationProperties.BIOME_WHITE_LIST, false);
		validator.setPropertyValue(StructureValidationProperties.MIN_GENERATION_HEIGHT, level.getMinBuildHeight());
		validator.setPropertyValue(StructureValidationProperties.MAX_GENERATION_HEIGHT, level.getMaxBuildHeight());
		template.setValidationSettings(validator);
		BlockPos pos = new BlockPos(far.getX(), groundY + 1, far.getZ());
		StructureBB bb = new StructureBB(pos, Direction.NORTH, dims, Vec3i.ZERO);
		check(helper, bb.min.equals(pos), "the footprint starts at " + bb.min + ", not " + pos);
		Site s = new Site(level, pos, bb, template, validator);
		s.set(bb.min.getX() - 24, bb.max.getX() + 24, bb.min.getZ() - 24, bb.max.getZ() + 24, flat + 1, plateauY, Blocks.STONE.defaultBlockState());
		return s;
	}

	/* the worst step between neighbouring columns outside the footprint, where either changed, over max(2, natural step); null when none */
	private static String worstStep(Site s, int[][] before, int[][] after) {
		String worst = null;
		int worstExcess = 0;
		for (int i = 0; i < before.length; i++) {
			for (int j = 0; j < before[0].length; j++) {
				for (int[] d : new int[][] {{1, 0}, {0, 1}}) {
					int i2 = i + d[0];
					int j2 = j + d[1];
					if (i2 >= before.length || j2 >= before[0].length || s.inFootprint(i, j) || s.inFootprint(i2, j2)) {
						continue;
					}
					if (before[i][j] == after[i][j] && before[i2][j2] == after[i2][j2]) {
						continue;
					}
					int allowed = Math.max(2, Math.abs(before[i][j] - before[i2][j2]));
					int step = Math.abs(after[i][j] - after[i2][j2]);
					if (step - allowed > worstExcess) {
						worstExcess = step - allowed;
						int x = s.bb().min.getX() - AROUND + i;
						int z = s.bb().min.getZ() - AROUND + j;
						worst = "step " + step + " (natural " + Math.abs(before[i][j] - before[i2][j2]) + ") between " + x + "," + z + " (y " + before[i][j] + " -> " + after[i][j]
								+ ") and " + (x + d[0]) + "," + (z + d[1]) + " (y " + before[i2][j2] + " -> " + after[i2][j2] + ")";
					}
				}
			}
		}
		return worst;
	}

	/*
	 * a world-gen site seen with NoggTravellingKnight (seed 7, -1743 2080): structure ground at Y 111, natural ground 121
	 * on rings 1-2, 122 on ring 3 and 123 from ring 4 out. There the blend lowered rings 1-3 to 111 and left a 12-high
	 * wall 4 out.
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "terrain_blend_limits")
	public static void sunkenSiteLeavesNoWallAtTheBlendEdge(GameTestHelper helper) {
		check(helper, AWStructureStatics.structureMinBlendBorder && AWStructureStatics.structureMaxOverhead == 8, "the blend and overhead keys are not at their defaults");
		Site s = site(helper, 0, 7, 111, 121);
		StructureBB bb = s.bb();
		s.set(bb.min.getX() - 24, bb.max.getX() + 24, bb.min.getZ() - 24, bb.max.getZ() + 24, 122, 122, Blocks.STONE.defaultBlockState());
		s.set(bb.min.getX() - 2, bb.max.getX() + 2, bb.min.getZ() - 2, bb.max.getZ() + 2, 122, 123, Blocks.AIR.defaultBlockState());
		s.set(bb.min.getX() - 24, bb.max.getX() + 24, bb.min.getZ() - 24, bb.max.getZ() + 24, 123, 123, Blocks.STONE.defaultBlockState());
		s.set(bb.min.getX() - 3, bb.max.getX() + 3, bb.min.getZ() - 3, bb.max.getZ() + 3, 123, 123, Blocks.AIR.defaultBlockState());
		s.set(bb.min.getX() - 2, bb.max.getX() + 2, bb.min.getZ() - 2, bb.max.getZ() + 2, 122, 122, Blocks.AIR.defaultBlockState());
		int midZ = bb.min.getZ() + 3;
		check(helper, s.top(bb.max.getX() + 1, midZ) == 121 && s.top(bb.max.getX() + 3, midZ) == 122 && s.top(bb.max.getX() + 4, midZ) == 123,
				"the plateau is not 121/122/123 on rings 1/3/4: " + s.top(bb.max.getX() + 1, midZ) + " " + s.top(bb.max.getX() + 3, midZ) + " " + s.top(bb.max.getX() + 4, midZ));
		check(helper, s.top(bb.min.getX() + 3, midZ) - bb.max.getY() <= 8, "the footprint is more than 8 under the plateau");
		int[][] before = s.tops();
		s.build();
		int[][] after = s.tops();
		String worst = worstStep(s, before, after);
		check(helper, worst == null, "the blend left a " + worst);
		check(helper, s.top(bb.max.getX() + 1, midZ) < 121, "ring 1 was not blended down at all (" + s.top(bb.max.getX() + 1, midZ) + ")");
		helper.succeed();
	}

	/* a cliff 25 over the structure's ground right beside it: too high to step down in 8 rings, so the blend does less there, never a wall at its edge */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "terrain_blend_limits")
	public static void cliffTooHighToStepIsBlendedLess(GameTestHelper helper) {
		Site s = site(helper, 1, 5, 60, 60);
		StructureBB bb = s.bb();
		s.set(bb.max.getX() + 1, bb.max.getX() + 24, bb.min.getZ() - 24, bb.max.getZ() + 24, 61, 85, Blocks.STONE.defaultBlockState());
		int[][] before = s.tops();
		s.build();
		String worst = worstStep(s, before, s.tops());
		check(helper, worst == null, "the blend left a " + worst);
		helper.succeed();
	}

	/*
	 * a water channel on the top of a step 8 over the structure's ground, on rings 6 to 8 (a world-gen site near
	 * WitchbaneWatchtower had a water source beside air where dirt had been). No fluid block within reach may face air
	 * on a side, and the channel keeps all its water.
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "terrain_blend_limits")
	public static void waterBesideTheBlendKeepsItsBank(GameTestHelper helper) {
		Site s = site(helper, 2, 5, 40, 40);
		StructureBB bb = s.bb();
		int high = 48;
		s.set(bb.max.getX() + 1, bb.max.getX() + 24, bb.min.getZ() - 24, bb.max.getZ() + 24, 41, high, Blocks.STONE.defaultBlockState());
		int[] channelX = {bb.max.getX() + 6, bb.max.getX() + 7, bb.max.getX() + 8};
		for (int x : channelX) {
			s.set(x, x, bb.min.getZ() - 3, bb.max.getZ() + 3, high, high, Blocks.WATER.defaultBlockState());
		}
		s.build();
		String open = null;
		int water = 0;
		for (int x = bb.min.getX() - AROUND; x <= bb.max.getX() + AROUND; x++) {
			for (int z = bb.min.getZ() - AROUND; z <= bb.max.getZ() + AROUND; z++) {
				for (int y = 40; y <= high + 2; y++) {
					BlockPos p = new BlockPos(x, y, z);
					if (s.level().getFluidState(p).isEmpty()) {
						continue;
					}
					if (s.level().getFluidState(p).isSource()) {
						water++;
					}
					for (Direction d : Direction.values()) {
						if (d != Direction.DOWN && s.level().getBlockState(p.relative(d)).isAir() && d != Direction.UP && open == null) {
							open = "fluid at " + p + " faces air at " + p.relative(d);
						}
					}
				}
			}
		}
		check(helper, open == null, open);
		int expected = channelX.length * (bb.getZSize() + 6);
		check(helper, water == expected, "the channel has " + water + " water sources, expected " + expected);
		helper.succeed();
	}

	/* a structure 6 blocks east of a border-0 site: inside the blend's reach, so the site is refused (structure overlap check) */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "terrain_blend_limits")
	public static void neighbourInsideTheBlendReachRefusesTheSite(GameTestHelper helper) {
		Site s = site(helper, 3, 5, 60, 60);
		StructureBB bb = s.bb();
		BlockPos neighbour = new BlockPos(bb.max.getX() + 7, bb.min.getY(), bb.min.getZ());
		StructureEntry entry = new StructureEntry(new StructureBB(neighbour, neighbour.offset(4, 3, 4)), "gametest_blend_neighbour", 0, neighbour.getX() >> 4, neighbour.getZ() >> 4);
		StructureMap.get(s.level()).setGeneratedAt(s.level(), neighbour.getX(), neighbour.getZ(), entry, false);
		check(helper, s.validator().getBorderSize() == 0, "the template has a border");
		check(helper, WorldStructureGenerator.neighbourWithinReach(s.level(), s.pos(), bb, s.template()),
				"a structure 6 blocks from a border-0 site was not seen (the blend border reaches 8, the cut and tree clearing 10)");
		helper.succeed();
	}

	/* a structure entry in the StructureMap at the given box, as world generation writes it */
	private static void addStructure(Site s, BlockPos min, BlockPos max, String name) {
		StructureEntry entry = new StructureEntry(new StructureBB(min, max), name, 0, min.getX() >> 4, min.getZ() >> 4);
		StructureMap.get(s.level()).setGeneratedAt(s.level(), min.getX(), min.getZ(), entry, false);
	}

	/* a structure 6 blocks east and wholly below the site's box (in the valley beside a hill site): seen, the blend would fill over it */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "terrain_blend_limits")
	public static void neighbourBelowTheSiteIsSeen(GameTestHelper helper) {
		Site s = site(helper, 4, 5, 90, 90);
		StructureBB bb = s.bb();
		BlockPos min = new BlockPos(bb.max.getX() + 7, bb.min.getY() - 30, bb.min.getZ());
		addStructure(s, min, min.offset(4, 5, 4), "gametest_blend_below");
		check(helper, min.getY() + 5 < bb.min.getY(), "the neighbour is not wholly below the site");
		check(helper, WorldStructureGenerator.neighbourWithinReach(s.level(), s.pos(), bb, s.template()), "a structure 6 blocks east and 25 below the site was not seen");
		helper.succeed();
	}

	/* a structure 6 blocks east and wholly above the site's box (on the bank, under the cut's cap): seen, the cut would clear it */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "terrain_blend_limits")
	public static void neighbourAboveTheSiteIsSeen(GameTestHelper helper) {
		Site s = site(helper, 5, 5, 60, 60);
		StructureBB bb = s.bb();
		BlockPos min = new BlockPos(bb.max.getX() + 7, bb.max.getY() + 10, bb.min.getZ());
		addStructure(s, min, min.offset(4, 5, 4), "gametest_blend_above");
		check(helper, WorldStructureGenerator.neighbourWithinReach(s.level(), s.pos(), bb, s.template()), "a structure 6 blocks east and 10 above the site was not seen");
		helper.succeed();
	}

	/* a town box (its ground up to 40 over it) 6 blocks east and wholly below a hill site: seen by the town check */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "terrain_blend_limits")
	public static void townBelowAHillSiteIsSeen(GameTestHelper helper) {
		Site s = site(helper, 6, 5, 120, 120);
		StructureBB bb = s.bb();
		BlockPos min = new BlockPos(bb.max.getX() + 7, 60, bb.min.getZ() - 20);
		AWGameData.INSTANCE.getPerWorldData(s.level(), TownMap.class).setGenerated(new TownEntry(new StructureBB(min, min.offset(40, 40, 40)), false));
		check(helper, min.getY() + 40 < bb.min.getY(), "the town box is not wholly below the site");
		check(helper, WorldStructureGenerator.neighbourWithinReach(s.level(), s.pos(), bb, s.template()), "a town 6 blocks east and below a hill site was not seen");
		helper.succeed();
	}

	/*
	 * a water pool on rings 1 to 3 beside a site whose ground is 3 over the pool's surface, template border 0: the pool
	 * lies outside the template's own border, so the blend does not raise or fill it (before, levelTerrain filled the
	 * raised pool columns with the biome's filler). Logs what each column holds after the build.
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "terrain_blend_limits")
	public static void poolOutsideTheTemplateBorderStaysWater(GameTestHelper helper) {
		Site s = site(helper, 7, 5, 60, 57);
		StructureBB bb = s.bb();
		int midZ = bb.min.getZ() + 2;
		s.set(bb.max.getX() + 1, bb.max.getX() + 3, bb.min.getZ() - 1, bb.max.getZ() + 1, 56, 57, Blocks.WATER.defaultBlockState());
		check(helper, s.top(bb.max.getX() + 1, midZ) == 57 && s.level().getBlockState(new BlockPos(bb.max.getX() + 1, 57, midZ)).is(Blocks.WATER), "the pool is not water up to 57");
		s.build();
		StringBuilder seen = new StringBuilder();
		for (int ring = 1; ring <= 3; ring++) {
			int x = bb.max.getX() + ring;
			seen.append("ring ").append(ring).append(": top ").append(s.top(x, midZ)).append(", y56 ").append(s.level().getBlockState(new BlockPos(x, 56, midZ)).getBlock())
					.append(", y57 ").append(s.level().getBlockState(new BlockPos(x, 57, midZ)).getBlock()).append(". ");
		}
		net.shadowmage.ancientwarfare.structure.AncientWarfareStructure.LOG.info("GameTest poolOutsideTheTemplateBorderStaysWater: {}", seen);
		for (int ring = 1; ring <= 3; ring++) {
			int x = bb.max.getX() + ring;
			check(helper, s.level().getBlockState(new BlockPos(x, 56, midZ)).is(Blocks.WATER) && s.level().getBlockState(new BlockPos(x, 57, midZ)).is(Blocks.WATER),
					"the pool on ring " + ring + " was raised or filled: " + seen);
		}
		helper.succeed();
	}

	/*
	 * a solid 7 x 8 x 7 stone template sunk under rising ground (a world-gen site seen with PMMOBSShriekerCircle: natural
	 * top over the structure's top 3 on the footprint, 6, 8, 10, 11, 14, 15 on rings 1 to 6, ring 1 ended 5 below it).
	 * After preparation the footprint edge stands at the structure's top, and every changed ring 1 column keeps the step
	 * rule against it.
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "terrain_blend_limits")
	public static void ringOneKeepsTheStepToTheFootprintEdge(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		BlockPos scanMin = helper.absolutePos(new BlockPos(2, 2, 2));
		BlockPos scanMax = scanMin.offset(6, 7, 6);
		for (BlockPos p : BlockPos.betweenClosed(scanMin, scanMax)) {
			level.setBlock(p, Blocks.STONE.defaultBlockState(), 2);
		}
		StructureTemplate template = net.shadowmage.ancientwarfare.structure.template.scan.TemplateScanner.scan(level, Collections.emptySet(), scanMin, scanMax, scanMin, 0, "gametest_blend_solid");
		for (BlockPos p : BlockPos.betweenClosed(scanMin, scanMax)) {
			level.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
		}
		Site base = site(helper, 8, 7, 140, 140);
		StructureValidator validator = base.validator();
		template.setValidationSettings(validator);
		StructureBB probe = new StructureBB(base.pos(), Direction.NORTH, template.getSize(), template.getOffset());
		BlockPos pos = base.pos().offset(base.bb().min.getX() - probe.min.getX(), base.bb().min.getY() - probe.min.getY(), base.bb().min.getZ() - probe.min.getZ());
		StructureBB bb = new StructureBB(pos, Direction.NORTH, template.getSize(), template.getOffset());
		check(helper, bb.min.equals(base.bb().min) && bb.max.getY() == 148, "the solid template's box is " + bb);
		Site s = new Site(level, pos, bb, template, validator);
		int top = bb.max.getY();
		int[] over = {3, 6, 8, 10, 11, 14, 15, 15, 15, 15, 15, 15};
		for (int ring = 0; ring < over.length; ring++) {
			int r = ring;
			s.set(bb.min.getX() - r, bb.max.getX() + r, bb.min.getZ() - r, bb.max.getZ() + r, 141, top + over[ring], Blocks.STONE.defaultBlockState());
			if (ring + 1 < over.length) {
				s.set(bb.min.getX() - r, bb.max.getX() + r, bb.min.getZ() - r, bb.max.getZ() + r, top + over[ring] + 1, top + over[over.length - 1], Blocks.AIR.defaultBlockState());
			}
		}
		for (int ring = over.length - 1; ring >= 0; ring--) {
			int r = ring;
			s.set(bb.min.getX() - r, bb.max.getX() + r, bb.min.getZ() - r, bb.max.getZ() + r, 141, top + over[ring], Blocks.STONE.defaultBlockState());
			s.set(bb.min.getX() - r, bb.max.getX() + r, bb.min.getZ() - r, bb.max.getZ() + r, top + over[ring] + 1, top + 20, Blocks.AIR.defaultBlockState());
		}
		int midZ = bb.min.getZ() + 3;
		check(helper, s.top(bb.min.getX() + 3, midZ) == top + 3 && s.top(bb.max.getX() + 1, midZ) == top + 6 && s.top(bb.max.getX() + 6, midZ) == top + 15,
				"the slope is not 3/6/15 over the top: " + s.top(bb.min.getX() + 3, midZ) + " " + s.top(bb.max.getX() + 1, midZ) + " " + s.top(bb.max.getX() + 6, midZ));
		int[][] before = s.tops();
		s.build();
		int[][] after = s.tops();
		String worst = null;
		for (int i = 0; i < before.length; i++) {
			for (int j = 0; j < before[0].length; j++) {
				if (!s.inFootprint(i, j)) {
					continue;
				}
				for (int[] d : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
					int i2 = i + d[0];
					int j2 = j + d[1];
					if (s.inFootprint(i2, j2) || before[i2][j2] == after[i2][j2]) {
						continue;
					}
					int allowed = Math.max(2, Math.abs(before[i][j] - before[i2][j2]));
					int step = Math.abs(after[i][j] - after[i2][j2]);
					if (step > allowed && worst == null) {
						worst = "step " + step + " (natural " + Math.abs(before[i][j] - before[i2][j2]) + ") between footprint edge y " + after[i][j] + " and ring 1 y " + after[i2][j2] + " (was " + before[i2][j2] + ")";
					}
				}
			}
		}
		check(helper, after[AROUND + 3][AROUND + 3] == top, "the footprint top is " + after[AROUND + 3][AROUND + 3] + ", not the structure top " + top);
		check(helper, worst == null, "the blend left a " + worst);
		String ringStep = worstStep(s, before, after);
		check(helper, ringStep == null, "the blend left a " + ringStep);
		helper.succeed();
	}

	/*
	 * a pond on rings 4 to 6 east of a site 3 under the ground around it: the blend border is 3, so the pond is its outer
	 * border, and the smoothing picks each smoothed column's top block from the border states. No water may appear
	 * outside the pond, and the pond keeps its sources.
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "terrain_blend_limits")
	public static void pondOnTheOuterBorderIsNotCopied(GameTestHelper helper) {
		Site s = site(helper, 9, 9, 60, 63);
		StructureBB bb = s.bb();
		s.set(bb.min.getX() - 2, bb.max.getX() + 2, bb.min.getZ() - 2, bb.max.getZ() + 2, 61, 63, Blocks.AIR.defaultBlockState());
		s.set(bb.min.getX(), bb.max.getX(), bb.min.getZ(), bb.max.getZ(), 61, 63, Blocks.AIR.defaultBlockState());
		s.set(bb.min.getX() - 2, bb.max.getX() + 2, bb.min.getZ() - 2, bb.max.getZ() + 2, 61, 63, Blocks.STONE.defaultBlockState());
		s.set(bb.min.getX(), bb.max.getX(), bb.min.getZ(), bb.max.getZ(), 61, 63, Blocks.AIR.defaultBlockState());
		int px0 = bb.max.getX() + 4;
		int px1 = bb.max.getX() + 6;
		s.set(px0, px1, bb.min.getZ() - 3, bb.max.getZ() + 3, 62, 63, Blocks.WATER.defaultBlockState());
		check(helper, s.top(bb.max.getX() + 1, bb.min.getZ() + 4) == 63 && s.top(bb.min.getX() + 4, bb.min.getZ() + 4) == 60, "the site is not 3 under the ground around it");
		java.util.Set<BlockPos> pond = new java.util.HashSet<>();
		for (BlockPos p : BlockPos.betweenClosed(px0, 62, bb.min.getZ() - 3, px1, 63, bb.max.getZ() + 3)) {
			pond.add(p.immutable());
		}
		s.build();
		String stray = null;
		int sources = 0;
		for (BlockPos p : BlockPos.betweenClosed(bb.min.getX() - AROUND, 55, bb.min.getZ() - AROUND, bb.max.getX() + AROUND, 70, bb.max.getZ() + AROUND)) {
			if (s.level().getFluidState(p).isEmpty()) {
				continue;
			}
			if (pond.contains(p)) {
				if (s.level().getFluidState(p).isSource()) {
					sources++;
				}
			} else if (stray == null) {
				stray = p.immutable() + " " + s.level().getBlockState(p).getBlock();
			}
		}
		check(helper, stray == null, "water outside the pond after the blend: " + stray);
		check(helper, sources == pond.size(), "the pond has " + sources + " sources, expected " + pond.size());
		helper.succeed();
	}
}
