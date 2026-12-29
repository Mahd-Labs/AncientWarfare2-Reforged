package net.shadowmage.ancientwarfare.structure.template.build.validation;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.shadowmage.ancientwarfare.core.util.BlockTools;
import net.shadowmage.ancientwarfare.structure.api.TemplateRuleBlock;
import net.shadowmage.ancientwarfare.structure.config.AWStructureStatics;
import net.shadowmage.ancientwarfare.structure.template.StructureTemplate;
import net.shadowmage.ancientwarfare.structure.template.build.StructureBB;
import net.shadowmage.ancientwarfare.structure.template.build.validation.border.SmoothingMatrix;
import net.shadowmage.ancientwarfare.structure.template.build.validation.border.SmoothingMatrixBuilder;
import net.shadowmage.ancientwarfare.structure.worldgen.WorldGenDetailedLogHelper;
import net.shadowmage.ancientwarfare.structure.worldgen.WorldStructureGenerator;
import net.shadowmage.ancientwarfare.structure.worldgen.stats.PlacementRejectionReason;
import net.shadowmage.ancientwarfare.structure.worldgen.stats.WorldGenStatistics;

import java.util.Optional;

import static net.shadowmage.ancientwarfare.structure.template.build.validation.properties.StructureValidationProperties.MAX_GENERATION_HEIGHT;
import static net.shadowmage.ancientwarfare.structure.template.build.validation.properties.StructureValidationProperties.MIN_GENERATION_HEIGHT;

public class StructureValidatorGround extends StructureValidator {
	StructureValidatorGround() {
		super(StructureValidationType.GROUND);
	}

	@Override
	public boolean shouldIncludeForSelection(Level world, BlockGetter terrain, int x, int y, int z, Direction face, StructureTemplate template) {
		BlockState state = terrain.getBlockState(new BlockPos(x, y - 1, z));
		Block block = state.getBlock();
		if (!AWStructureStatics.isValidTargetBlock(state)) {
			//noinspection ConstantConditions
			WorldGenDetailedLogHelper.log("Rejecting due to target block mismatch of: {} at: {},{},{}", () -> BuiltInRegistries.BLOCK.getKey(block).toString(), () -> x, () -> y, () -> z);
			return false;
		}
		return true;
	}

	@Override
	public boolean readsBorderRingOnly() {
		return true; //validatePlacement is validateBorderBlocks (plus height checks without world access)
	}

	@Override
	public boolean validatePlacement(Level world, BlockGetter terrain, int x, int y, int z, Direction face, StructureTemplate template, StructureBB bb) {
		if (y - template.offset.getY() <= world.getMinBuildHeight()) { //1.12: <= 0
			WorldGenStatistics.addStructurePlacementRejection(template.name, PlacementRejectionReason.TOO_SHALLOW_GROUND);
			WorldGenDetailedLogHelper.log("Ground isn't deep enough for the structure \"{}\" required: {}, found: {}", () -> template.name, () -> Math.abs(bb.min.getY()), () -> y);
			return false;
		}

		if (y < getMinGenerationHeight() || y > getMaxGenerationHeight()) {
			WorldGenStatistics.addStructurePlacementRejection(template.name, PlacementRejectionReason.NOT_WITHIN_Y_LIMIT);
			WorldGenDetailedLogHelper.log("Structure \"{}\" isn't within required Y level bounds of min {} and max {}", () -> template.name, this::getMinGenerationHeight, this::getMaxGenerationHeight);
			return false;
		}

		int minY = getMinY(template, bb);
		int maxY = getMaxY(template, bb);
		boolean ret = validateBorderBlocks(world, terrain, bb, minY, maxY, false);
		if (!ret) {
			WorldGenStatistics.addStructurePlacementRejection(template.name, PlacementRejectionReason.INVALID_BORDER_HEIGHT_OR_BIOME);
			return false;
		}
		if (!isPreserveBlocks()) {
			Optional<PlacementRejectionReason> refused = sampledColumnsWithinLimits(world, terrain, x, z, bb, AWStructureStatics.structureMaxUnderfillDepth, AWStructureStatics.structureMaxOverhead);
			if (refused.isPresent()) {
				WorldGenStatistics.addStructurePlacementRejection(template.name, refused.get());
				return false;
			}
		}
		return true;
	}

	private static final int UNDERFILL_SAMPLE_STEP = 4;

	/*
	 * world generation only (validatePlacement): false when underFill would fill more than maxDepth blocks below a sampled
	 * footprint column. 0 = no limit. The depth runs from bb.min.y - 1 down to the getTargetY scan's ground without
	 * skipping water: a column that ends in water counts from its top water block, so a shore or harbour site is not
	 * refused because the sea is deep (underFill itself still fills down to the floor).
	 * Sampled columns: the footprint column nearest the spawn column (x, z), then the footprint on a 4-block grid plus its
	 * last row and column, each kept only in a chunk that is already there: a chunk the border ring reads (prepared for
	 * the attempt), the attempt's own chunk (holds the spawn column), or a chunk the server has loaded. No chunk is
	 * loaded or generated here. The nearest column is the spawn column itself when it lies in the footprint, and then it
	 * is always sampled. Otherwise (spawn column just outside, in a chunk not loaded) a site can keep no sample, and the
	 * check then passes as before the limit existed.
	 * The same scan of each sampled column also gives the overhead: its ground (trees and plants skipped, water counts at
	 * its surface) above bb.max.y. More than maxOverhead refuses the site (structure_max_overhead, 0 = no limit), as the
	 * slope cut of preGeneration only reaches that high.
	 */
	Optional<PlacementRejectionReason> sampledColumnsWithinLimits(Level world, BlockGetter terrain, int spawnX, int spawnZ, StructureBB bb, int maxDepth, int maxOverhead) {
		if (maxDepth <= 0 && maxOverhead <= 0) {
			return Optional.empty();
		}
		int border = Math.max(0, getBorderSize());
		int ringMinCx = (bb.min.getX() - border) >> 4;
		int ringMaxCx = (bb.max.getX() + border) >> 4;
		int ringMinCz = (bb.min.getZ() - border) >> 4;
		int ringMaxCz = (bb.max.getZ() + border) >> 4;
		java.util.List<int[]> columns = new java.util.ArrayList<>();
		columns.add(new int[] {Math.clamp(spawnX, bb.min.getX(), bb.max.getX()), Math.clamp(spawnZ, bb.min.getZ(), bb.max.getZ())});
		for (int x : samples(bb.min.getX(), bb.max.getX())) {
			for (int z : samples(bb.min.getZ(), bb.max.getZ())) {
				columns.add(new int[] {x, z});
			}
		}
		for (int[] column : columns) {
			int x = column[0];
			int z = column[1];
			int cx = x >> 4;
			int cz = z >> 4;
			boolean ringChunk = cx == ringMinCx || cx == ringMaxCx || cz == ringMinCz || cz == ringMaxCz;
			boolean spawnChunk = cx == spawnX >> 4 && cz == spawnZ >> 4;
			if (!ringChunk && !spawnChunk && world.getChunkSource().getChunkNow(cx, cz) == null) {
				continue; //a chunk that is not there yet: never loaded or generated for this check
			}
			int ground = WorldStructureGenerator.getTargetY(terrain, x, z, false);
			int depth = bb.min.getY() - 1 - ground;
			if (maxDepth > 0 && depth > maxDepth) {
				WorldGenDetailedLogHelper.log("Rejected for underfill depth {} (limit {}) at: x {} y {} z {}", () -> depth, () -> maxDepth, () -> x, () -> ground, () -> z);
				return Optional.of(PlacementRejectionReason.UNDERFILL_TOO_DEEP);
			}
			int overhead = ground - bb.max.getY();
			if (maxOverhead > 0 && overhead > maxOverhead) {
				WorldGenDetailedLogHelper.log("Rejected for overhead {} (limit {}) at: x {} y {} z {}", () -> overhead, () -> maxOverhead, () -> x, () -> ground, () -> z);
				return Optional.of(PlacementRejectionReason.OVERHEAD_TOO_HIGH);
			}
		}
		return Optional.empty();
	}

	private static int[] samples(int min, int max) {
		int count = (max - min) / UNDERFILL_SAMPLE_STEP + 1;
		boolean lastOnGrid = (max - min) % UNDERFILL_SAMPLE_STEP == 0;
		int[] ret = new int[lastOnGrid ? count : count + 1];
		for (int i = 0; i < count; i++) {
			ret[i] = min + i * UNDERFILL_SAMPLE_STEP;
		}
		ret[ret.length - 1] = max;
		return ret;
	}

	private int getMaxGenerationHeight() {
		return getPropertyValue(MAX_GENERATION_HEIGHT);
	}

	private int getMinGenerationHeight() {
		return getPropertyValue(MIN_GENERATION_HEIGHT);
	}

	@Override
	public void preGeneration(Level world, BlockPos pos, Direction face, StructureTemplate template, StructureBB bb) {
		preGeneration(world, face, template, bb, false);
	}

	@Override
	public void preGenerationWorldGen(Level world, BlockPos pos, Direction face, StructureTemplate template, StructureBB bb) {
		preGeneration(world, face, template, bb, true);
	}

	/*
	 * worldGen: the blend border and the slope cut, both held to the terrain plan. Commands, the drafting station and
	 * builders keep the template border and the box clear, and so does world generation with both new keys off.
	 */
	private void preGeneration(Level world, Direction face, StructureTemplate template, StructureBB bb, boolean worldGen) {
		if (isPreserveBlocks()) {
			return;
		}
		if (!worldGen || !blendOrCutOn()) {
			smoothoutBorder(world, bb, face, template, getBorderSize());
			clearAboveBB(world, template, bb);
			prePlacementUnderfill(world, bb);
			return;
		}
		int border = blendBorder(world, bb, template);
		int turns = (face.get2DDataValue() + 2) % 4;
		SmoothingMatrix matrix = border > 0 ? new SmoothingMatrixBuilder(world, bb, border, bb.min.getY() + template.getOffset().getY() - 1,
				p -> getStateFromTemplate(template, bb, turns, p)).build() : null;
		TerrainPlan plan = TerrainPlan.of(world, bb, matrix, cutRings(), CUT_HEADROOM, (x, z) -> templateTop(template, bb, turns, x, z), getBorderSize());
		if (matrix != null) {
			matrix.apply(world, pos -> handleClearAction(world, pos, template, bb));
		}
		if (AWStructureStatics.structureMaxOverhead > 0) {
			slopeCutPositions(template, bb, plan).forEach(p -> handleCutAction(world, p, () -> handleClearAction(world, p, template, bb)));
			retopCutColumns(world, bb, plan);
		} else {
			clearAboveBB(world, template, bb);
		}
		prePlacementUnderfill(world, bb);
	}

	private boolean blendOrCutOn() {
		return AWStructureStatics.structureMinBlendBorder || AWStructureStatics.structureMaxOverhead > 0;
	}

	/*
	 * world generation: how far outside the footprint preparing the site changes blocks. With the blend border or the
	 * slope cut on: the template border, the blend border (up to MAX_BLEND_BORDER), the cut rings (cutRings) and the tree
	 * clearing (CLEAR_TREE_MAX_BORDER_DISTANCE), whichever is largest. With both off: the template border, as before.
	 */
	@Override
	public int getWorldGenReach() {
		int border = Math.max(0, getBorderSize());
		return isPreserveBlocks() || !blendOrCutOn() ? border : Math.max(border, Math.max(CLEAR_TREE_MAX_BORDER_DISTANCE, Math.max(MAX_BLEND_BORDER, cutRings())));
	}

	@Override
	public boolean worldGenReachIsFullHeight() {
		return !isPreserveBlocks() && blendOrCutOn();
	}

	@Override
	public int getWorldGenTownReach() {
		return isPreserveBlocks() || !blendOrCutOn() ? 0 : getWorldGenReach();
	}

	/*
	 * the slope cut's rings outside the footprint (structure_max_overhead > 0): MAX_CUT_RINGS, at most the build's chunk
	 * margin (StructureBuilderWorldGen: the template border or 10) less one, so the cut and the plan's read of the ring
	 * outside it (and of the fluid beside that ring) stay in the chunks the budgeted build holds and in the reach the
	 * overlap checks cover (getWorldGenReach)
	 */
	int cutRings() {
		int margin = Math.max(Math.max(0, getBorderSize()), CLEAR_TREE_MAX_BORDER_DISTANCE);
		return AWStructureStatics.structureMaxOverhead > 0 ? Math.max(0, Math.min(MAX_CUT_RINGS, margin - 1)) : 0;
	}

	//budgeted placement: preGeneration above as resumable steps (same order: smoothing, clearing above, underfill)
	@Override
	public net.shadowmage.ancientwarfare.structure.template.build.ResumableSteps preGenerationSteps(Level world, BlockPos pos, Direction face, StructureTemplate template, StructureBB bb) {
		net.shadowmage.ancientwarfare.structure.template.build.ResumableSteps steps = new net.shadowmage.ancientwarfare.structure.template.build.ResumableSteps();
		if (!isPreserveBlocks()) {
			int turns = (face.get2DDataValue() + 2) % 4;
			//only world generation's budgeted build calls this: the blend border is measured when the step runs
			boolean planned = blendOrCutOn();
			int[] borderSize = new int[1];
			SmoothingMatrix[] matrix = new SmoothingMatrix[1];
			TerrainPlan[] plan = new TerrainPlan[1];
			TreeClearing trees = new TreeClearing(world, bb);
			steps.withPending(trees);
			steps.then(() -> borderSize[0] = planned ? blendBorder(world, bb, template) : getBorderSize());
			steps.thenSteps(() -> borderSize[0] > 0 ? SmoothingMatrixBuilder.buildSteps(world, bb, borderSize[0], bb.min.getY() + template.getOffset().getY() - 1,
					p -> getStateFromTemplate(template, bb, turns, p), m -> matrix[0] = m) : new net.shadowmage.ancientwarfare.structure.template.build.ResumableSteps());
			if (planned) {
				steps.then(() -> plan[0] = TerrainPlan.of(world, bb, matrix[0], cutRings(), CUT_HEADROOM, (x, z) -> templateTop(template, bb, turns, x, z), getBorderSize()));
			}
			steps.thenSteps(() -> matrix[0] != null ? matrix[0].applySteps(world, p -> clearOrQueueTree(world, p, template, bb, trees), trees) : new net.shadowmage.ancientwarfare.structure.template.build.ResumableSteps());
			if (planned && AWStructureStatics.structureMaxOverhead > 0) {
				steps.thenEach(() -> slopeCutPositions(template, bb, plan[0]), p -> () -> handleCutAction(world, p, () -> clearOrQueueTree(world, p, template, bb, trees)), 32);
				steps.then(() -> retopCutColumns(world, bb, plan[0]));
			} else {
				steps.thenEach(() -> BlockTools.getAllInBoxTopDown(bb.min.offset(0, bb.max.getY() - bb.min.getY() + 1, 0), bb.max.offset(0, 50 + getMaxLeveling(), 0)),
						p -> () -> clearOrQueueTree(world, p, template, bb, trees), 32);
			}
			steps.thenList(() -> prePlacementUnderfillUnits(world, bb), 1);
		}
		return steps;
	}

	@Override
	public net.shadowmage.ancientwarfare.structure.template.build.ResumableSteps postGenerationSteps(Level world, BlockPos origin, StructureBB bb, StructureTemplate template) {
		return new net.shadowmage.ancientwarfare.structure.template.build.ResumableSteps().thenList(() -> world.getBiome(origin.above()).value().coldEnoughToSnow(origin.above())
				? WorldStructureGenerator.sprinkleSnowUnits(world, bb, getBorderSize()) : java.util.Collections.emptyList(), 4);
	}

	private void smoothoutBorder(Level world, StructureBB bb, Direction face, StructureTemplate template, int borderSize) {
		int turns = (face.get2DDataValue() + 2) % 4;

		if (borderSize > 0) {
			new SmoothingMatrixBuilder(world, bb, borderSize, bb.min.getY() + template.getOffset().getY() - 1,
					p -> getStateFromTemplate(template, bb, turns, p)).build()
					.apply(world, pos -> handleClearAction(world, pos, template, bb));
		}
	}

	/* the highest y in the column (x, z) of bb where the template places a block that is not air, else the ground under bb */
	private int templateTop(StructureTemplate template, StructureBB bb, int turns, int x, int z) {
		int xSize = turns % 2 == 0 ? template.getSize().getX() : template.getSize().getZ();
		int zSize = turns % 2 == 0 ? template.getSize().getZ() : template.getSize().getX();
		for (int y = bb.max.getY(); y >= bb.min.getY(); y--) {
			Optional<TemplateRuleBlock> rule = template.getRuleAt(BlockTools.rotateInArea(new BlockPos(x - bb.min.getX(), y - bb.min.getY(), z - bb.min.getZ()), xSize, zSize, -turns));
			if (rule.isPresent() && !rule.get().getState(turns).isAir()) {
				return y;
			}
		}
		return bb.min.getY() - 1;
	}

	private BlockState getStateFromTemplate(StructureTemplate template, StructureBB bb, int turns, BlockPos pos) {
		int xSize = turns % 2 == 0 ? template.getSize().getX() : template.getSize().getZ();
		int zSize = turns % 2 == 0 ? template.getSize().getZ() : template.getSize().getX();

		Optional<TemplateRuleBlock> rule = template.getRuleAt(BlockTools.rotateInArea(pos.offset(-bb.min.getX(), -bb.min.getY(), -bb.min.getZ()), xSize, zSize, -turns));
		return rule.map(r -> r.getState(turns)).orElse(Blocks.DIRT.defaultBlockState());
	}

	static final int MIN_BLEND_BORDER = 3;
	static final int MAX_BLEND_BORDER = 8;
	static final int CUT_HEADROOM = 3;
	static final int MAX_CUT_RINGS = 8;

	/*
	 * world generation: the smoothing border. With structure_min_blend_border on, at least MIN_BLEND_BORDER and as wide as
	 * the largest height difference between the structure's ground (bb.min.y + offset.y - 1) and the ground of the ring
	 * just outside the footprint, up to MAX_BLEND_BORDER. A template's own larger border wins. The ring lies inside the
	 * build's chunk margin (StructureBuilderWorldGen, 10 blocks or the template border).
	 */
	int blendBorder(Level world, StructureBB bb, StructureTemplate template) {
		int own = Math.max(0, getBorderSize());
		if (!AWStructureStatics.structureMinBlendBorder) {
			return own;
		}
		int groundY = bb.min.getY() + template.getOffset().getY() - 1;
		if (groundY <= 0) {
			return own; //the smoothing matrix reads a y of 0 as "not set" (from 1.12): a test site at y -61 was smoothed up to y 0
		}
		int diff = 0;
		for (BlockPos column : ring(bb, 1)) {
			diff = Math.max(diff, Math.abs(WorldStructureGenerator.getTargetY(world, column.getX(), column.getZ(), true) - groundY));
		}
		return Math.max(own, Math.min(MAX_BLEND_BORDER, Math.max(MIN_BLEND_BORDER, diff)));
	}

	/* the columns (y 0) at distance d outside the footprint (d 0: the footprint itself) */
	static java.util.List<BlockPos> ring(StructureBB bb, int d) {
		java.util.List<BlockPos> ret = new java.util.ArrayList<>();
		int minX = bb.min.getX() - d;
		int maxX = bb.max.getX() + d;
		int minZ = bb.min.getZ() - d;
		int maxZ = bb.max.getZ() + d;
		for (int x = minX; x <= maxX; x++) {
			for (int z = minZ; z <= maxZ; z++) {
				if (d == 0 || x == minX || x == maxX || z == minZ || z == maxZ) {
					ret.add(new BlockPos(x, 0, z));
				}
			}
		}
		return ret;
	}

	/*
	 * world generation (structure_max_overhead > 0): the slope cut instead of the box. Over the footprint everything from
	 * bb.max.y + 1 up to the old cap (bb.max.y + 50 + maxLeveling) is cleared. On ring d outside (1 to cutRings) the
	 * terrain is kept up to bb.max.y + 3 + d and cleared above, so the cut rises one block per block outward instead of a
	 * sheer wall. Validation refused sites with more than structure_max_overhead above the footprint, so the rings reach
	 * the top of the allowed terrain. Positions top-down, like the box clear.
	 */
	java.util.List<BlockPos> slopeCutPositions(StructureTemplate template, StructureBB bb, TerrainPlan plan) {
		int rings = cutRings();
		int cap = bb.max.getY() + 50 + getMaxLeveling();
		java.util.List<BlockPos> ret = new java.util.ArrayList<>();
		for (int y = cap; y > bb.max.getY(); y--) {
			for (int d = 0; d <= rings; d++) {
				int ringKeep = d == 0 ? bb.max.getY() : bb.max.getY() + CUT_HEADROOM + d;
				if (y <= ringKeep) {
					continue;
				}
				for (BlockPos column : ring(bb, d)) {
					if (d == 0 || y > plan.keepTo(column.getX(), column.getZ(), ringKeep)) {
						ret.add(column.atY(y));
					}
				}
			}
		}
		return ret;
	}

	/*
	 * after the slope cut: a cut ring column that now ends on dirt under open sky gets its natural top block (when that
	 * was a full solid block other than dirt) or else the biome top block
	 */
	private void retopCutColumns(Level world, StructureBB bb, TerrainPlan plan) {
		for (int d = 1; d <= cutRings(); d++) {
			for (BlockPos column : ring(bb, d)) {
				int y = WorldStructureGenerator.getTargetY(world, column.getX(), column.getZ(), false);
				BlockPos top = column.atY(y);
				if (!world.getBlockState(top).is(Blocks.DIRT) || !world.getBlockState(top.above()).isAir()) {
					continue;
				}
				BlockState natural = plan.naturalTopAt(column.getX(), column.getZ());
				if (natural == null || !natural.is(Blocks.DIRT)) {
					world.setBlock(top, natural != null ? natural : net.shadowmage.ancientwarfare.structure.util.BiomeBlocks.getTopBlock(world.getBiome(top)), 2);
				}
			}
		}
	}

	/* a cut block that touches a fluid stays as a dam: no water or lava is opened into the cut */
	private void handleCutAction(Level world, BlockPos pos, Runnable clear) {
		BlockState state = world.getBlockState(pos);
		if (state.isAir()) {
			return;
		}
		if (!state.getFluidState().isEmpty()) {
			return;
		}
		for (Direction direction : Direction.values()) {
			if (direction != Direction.DOWN && !world.getFluidState(pos.relative(direction)).isEmpty()) {
				return;
			}
		}
		clear.run();
	}

	/* budgeted placement: handleClearAction, but the tree of a log is left to trees (cleared before the next unit) */
	private void clearOrQueueTree(Level world, BlockPos pos, StructureTemplate template, StructureBB bb, TreeClearing trees) {
		if (world.getBlockState(pos).is(net.minecraft.tags.BlockTags.LOGS)) {
			trees.add(pos);
		} else {
			handleClearAction(world, pos, template, bb);
		}
	}

	private void clearAboveBB(Level world, StructureTemplate template, StructureBB bb) {
		BlockTools.getAllInBoxTopDown(bb.min.offset(0, bb.max.getY() - bb.min.getY() + 1, 0), bb.max.offset(0, 50 + getMaxLeveling(), 0)).forEach(pos -> handleClearAction(world, pos, template, bb));
	}

	@Override
	public void postGeneration(Level world, BlockPos origin, StructureBB bb, StructureTemplate template) {
		if (world.getBiome(origin.above()).value().coldEnoughToSnow(origin.above())) {
			WorldStructureGenerator.sprinkleSnow(world, bb, getBorderSize());
		}
	}
}
