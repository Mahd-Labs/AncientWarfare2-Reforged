package net.shadowmage.ancientwarfare.structure.template.build.validation;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.shadowmage.ancientwarfare.structure.template.build.StructureBB;
import net.shadowmage.ancientwarfare.structure.template.build.validation.border.SmoothingMatrix;
import net.shadowmage.ancientwarfare.structure.template.build.validation.border.points.PointType;
import net.shadowmage.ancientwarfare.structure.template.build.validation.border.points.SmoothingPoint;
import net.shadowmage.ancientwarfare.structure.worldgen.WorldStructureGenerator;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/*
 * World generation, ground structures: the ground height every column around the footprint ends at after the blend
 * border (smoothing matrix) and the slope cut, decided before either writes a block.
 * - Natural ground: the top block with plants, logs and leaves skipped and water counted at its surface. Snow on top
 *   (a snow layer, powder snow under it, any depth of powder snow) is not ground: the first block under it is (a
 *   changed column gets its snow layer back on top when the matrix is applied, so changed and kept columns are
 *   measured alike). The smoothing matrix counts that snow, so its heights in such a column are read that much lower.
 *   A column the plan would raise to exactly the top of its snow stays as it is (the matrix would leave it so); this
 *   is checked again after the step rule and the edge pass until nothing changes.
 * - Fluid rule: a column is never lowered through a block that is a fluid or touches a fluid on a side or above, so
 *   no water or lava is removed or left beside air. A lowering into the outer water level (the smoothing's lake
 *   fill) is stopped at that level.
 * - Step rule: between two neighbouring columns outside the footprint, where either column changes, the final step
 *   is at most max(2, the natural step between them). Where a planned height breaks it, the changed column moves back
 *   toward its natural height until it holds, so a height difference that cannot be stepped down inside the border
 *   is blended less at that side (or not at all), never left as a wall at its outer edge.
 * - Footprint edge: its columns stand at the structure's own top (the highest template block there, or the ground under
 *   the structure) and never move. A pair of an edge column and a ring 1 column is exempt from the step rule: where a
 *   bank is too high (or a dip too deep) to step within the rings, the remainder stands there, against the structure,
 *   never in the open terrain. After the step rule holds everywhere else, each ring 1 column beside the edge that the
 *   blend border levels moves toward the edge as far as its other neighbours allow (the fluid rule still stops a
 *   lowering), so the remainder is as small as the outer rings allow.
 * Only straight neighbours count (x or z apart by one), not diagonal ones.
 * - Water: a column whose natural top is water (its ground read at the surface) is not raised outside the template's
 *   own border; a changed column beside a water column that stays is held to the step rule against its floor (the bank
 *   face is seen through the water), the allowed step taken from the floors. No column is lowered below
 *   the outer water level the smoothing would fill up to (in TerrainPlan.of, after the cut and in the edge pass), so no
 *   column ends with water on top that had none.
 * - Tops: a column the matrix changes gets as its top block its own natural top block when that is a full solid block
 *   (snow block, grass, sand, podzol, stone...), else the biome top block (naturalTopAt for the cut's bare columns).
 * The plan then sets the matrix (each smoothed point to its planned height, or left alone) and gives the cut the
 * height to keep per column.
 */
public final class TerrainPlan {
	static final int MIN_STEP = 2;
	private static final int MAX_SWEEPS = 256;
	private static final int OUTSIDE = Integer.MIN_VALUE;

	private final StructureBB bb;
	private final int minX;
	private final int minZ;
	private final int sizeX;
	private final int sizeZ;
	private final int[] natural;
	private final int[] planned;
	/* footprint edge columns: planned is the structure's top there (fixed), natural the ground before */
	private final boolean[] fixed;
	/* blocks of snow (a snow layer, powder snow) on the natural ground, kept by the cut where the column does not change */
	private final int[] snowDepth;
	/* the blend border levels this column (a smoothing matrix point): it can be moved below the cut or above its ground */
	private final boolean[] levelled;
	/* the outer border point's water level of a levelled column (the smoothing fills water up to it below), else MIN */
	private final int[] waterLevel;
	/* the natural top is water */
	private final boolean[] underWater;
	/* the floor of a water column: the first block under the water that is not a fluid */
	private final int[] waterFloor;
	/* the natural top block when it is a full solid block, else null */
	private final BlockState[] topState;
	/* rings outside the footprint the template's own border covers (water columns there may be raised) */
	private int templateBorder;
	private int rounds;

	private TerrainPlan(StructureBB bb, int reach) {
		this.bb = bb;
		minX = bb.min.getX() - reach;
		minZ = bb.min.getZ() - reach;
		sizeX = bb.getXSize() + 2 * reach;
		sizeZ = bb.getZSize() + 2 * reach;
		natural = new int[sizeX * sizeZ];
		planned = new int[sizeX * sizeZ];
		fixed = new boolean[sizeX * sizeZ];
		snowDepth = new int[sizeX * sizeZ];
		levelled = new boolean[sizeX * sizeZ];
		waterLevel = new int[sizeX * sizeZ];
		java.util.Arrays.fill(waterLevel, Integer.MIN_VALUE);
		underWater = new boolean[sizeX * sizeZ];
		waterFloor = new int[sizeX * sizeZ];
		topState = new BlockState[sizeX * sizeZ];
	}

	/*
	 * matrix: the built (not yet applied) smoothing matrix, or null without a border. cutRings: the slope cut's rings
	 * (0 = no cut outside the footprint), ring d keeps up to bb.max.y + headroom + d.
	 */
	public static TerrainPlan of(Level world, StructureBB bb, SmoothingMatrix matrix, int cutRings, int headroom, java.util.function.IntBinaryOperator footprintTop) {
		return of(world, bb, matrix, cutRings, headroom, footprintTop, 0);
	}

	/* templateBorder: the template's own border size (water columns within it may be raised) */
	public static TerrainPlan of(Level world, StructureBB bb, SmoothingMatrix matrix, int cutRings, int headroom, java.util.function.IntBinaryOperator footprintTop, int templateBorder) {
		List<SmoothingPoint> points = matrix == null ? new ArrayList<>() : new ArrayList<>(matrix.getPointsOfType(PointType.SMOOTHED_BORDER));
		int reach = cutRings;
		for (SmoothingPoint point : points) {
			reach = Math.max(reach, ringOf(bb, point.getWorldPos().getX(), point.getWorldPos().getZ()));
		}
		TerrainPlan plan = new TerrainPlan(bb, reach + 1);
		plan.templateBorder = Math.max(0, templateBorder);
		plan.read(world, footprintTop);
		Map<Integer, SmoothingPoint> byColumn = new HashMap<>();
		for (SmoothingPoint point : points) {
			int i = plan.index(point.getWorldPos().getX(), point.getWorldPos().getZ());
			if (i < 0 || plan.natural[i] == OUTSIDE) {
				continue;
			}
			byColumn.put(i, point);
			plan.levelled[i] = true;
			if (point.getWorldPos().getY() >= plan.natural[i]) { //else the matrix read a lower ground (under an overhang): left alone
				int target = point.getSmoothedPos().getY() - plan.snowDepth[i];
				SmoothingPoint outer = point.getOuterBorderPoint();
				if (outer != null) {
					plan.waterLevel[i] = outer.getWaterLevel();
				}
				if (outer != null && target < plan.natural[i] && target < outer.getWaterLevel()) {
					target = Math.min(plan.natural[i], outer.getWaterLevel());
				}
				plan.planned[i] = target;
			}
		}
		for (int d = 1; d <= cutRings; d++) {
			int keep = bb.max.getY() + headroom + d;
			for (BlockPos column : StructureValidatorGround.ring(bb, d)) {
				int i = plan.index(column.getX(), column.getZ());
				plan.planned[i] = plan.aboveWaterLevel(i, Math.min(plan.planned[i], keep));
			}
		}
		for (int i = 0; i < plan.planned.length; i++) {
			if (plan.underWater[i] && !plan.fixed[i] && plan.planned[i] > plan.natural[i] && plan.ring(i) > plan.templateBorder) {
				plan.planned[i] = plan.natural[i]; //water outside the template's border is not filled in by the blend
			}
		}
		for (int i = 0; i < plan.planned.length; i++) {
			if (plan.natural[i] != OUTSIDE && !plan.fixed[i] && plan.planned[i] < plan.natural[i]) {
				SmoothingPoint point = byColumn.get(i);
				int top = point == null ? plan.natural[i] : Math.max(plan.natural[i], point.getWorldPos().getY());
				plan.planned[i] = Math.max(plan.planned[i], plan.fluidFloor(world, i, top));
			}
		}
		plan.keepUnderSnow();
		for (plan.rounds = 1; plan.rounds <= MAX_SWEEPS; plan.rounds++) {
			plan.relax();
			plan.edgePass(world);
			if (!plan.keepUnderSnow()) {
				break;
			}
		}
		if (plan.rounds > MAX_SWEEPS) {
			plan.relax(); //the last round ended with a snow reset: the step rule once more
		}
		if (matrix != null) {
			byColumn.forEach((i, point) -> {
				if (plan.planned[i] == plan.natural[i]) {
					matrix.keepNatural(point);
				} else {
					point.setSmoothedPos(point.getWorldPos().atY(plan.planned[i]));
					//the column's own natural top when it is a full solid block, else the biome top: never the border state the
					//smoothing picked (it may be water, lava, a snow layer or powder snow, or another column's top)
					point.setBlockAndUpdate(plan.topState[i] != null ? plan.topState[i] : net.shadowmage.ancientwarfare.structure.util.BiomeBlocks.getTopBlock(world.getBiome(point.getWorldPos())));
				}
			});
			for (SmoothingPoint point : points) { //points outside the plan's area (none expected) keep their terrain
				int i = plan.index(point.getWorldPos().getX(), point.getWorldPos().getZ());
				if (i < 0 || plan.natural[i] == OUTSIDE) {
					matrix.keepNatural(point);
				}
			}
		}
		return plan;
	}

	/* the cut keeps a column up to the higher of its ring's height and the planned ground */
	public int keepTo(int x, int z, int ringKeep) {
		int i = index(x, z);
		if (i < 0 || natural[i] == OUTSIDE) {
			return Integer.MAX_VALUE;
		}
		return Math.max(ringKeep, planned[i] + (planned[i] == natural[i] ? snowDepth[i] : 0));
	}

	/* the rounds of step rule, edge pass and snow rule the plan took (MAX_SWEEPS + 1 when it did not settle) */
	public int rounds() {
		return rounds;
	}

	/* the natural top block of a column when it is a full solid block, else null */
	public BlockState naturalTopAt(int x, int z) {
		int i = index(x, z);
		return i < 0 ? null : topState[i];
	}

	/* a planned height below natural raised to the outer water level where the smoothing would fill water up to it */
	private int aboveWaterLevel(int i, int target) {
		return target < natural[i] && target < waterLevel[i] ? Math.min(natural[i], waterLevel[i]) : target;
	}

	private int ring(int i) {
		return ringOf(bb, minX + i / sizeZ, minZ + i % sizeZ);
	}

	/* the planned ground of a column (its natural ground where nothing changes it) */
	public int plannedAt(int x, int z) {
		return planned[index(x, z)];
	}

	public int naturalAt(int x, int z) {
		return natural[index(x, z)];
	}

	static int ringOf(StructureBB bb, int x, int z) {
		int dx = Math.max(0, Math.max(bb.min.getX() - x, x - bb.max.getX()));
		int dz = Math.max(0, Math.max(bb.min.getZ() - z, z - bb.max.getZ()));
		return Math.max(dx, dz);
	}

	private int index(int x, int z) {
		int ix = x - minX;
		int iz = z - minZ;
		return ix < 0 || iz < 0 || ix >= sizeX || iz >= sizeZ ? -1 : ix * sizeZ + iz;
	}

	private void read(Level world, java.util.function.IntBinaryOperator footprintTop) {
		for (int ix = 0; ix < sizeX; ix++) {
			for (int iz = 0; iz < sizeZ; iz++) {
				int x = minX + ix;
				int z = minZ + iz;
				int i = ix * sizeZ + iz;
				if (ringOf(bb, x, z) == 0) {
					boolean edge = x == bb.min.getX() || x == bb.max.getX() || z == bb.min.getZ() || z == bb.max.getZ();
					if (!edge) {
						natural[i] = OUTSIDE; //the footprint inside its edge: the structure's, not the plan's
						planned[i] = OUTSIDE;
						continue;
					}
					//the footprint edge: held against ring 1 at the structure's own top there, never moved
					natural[i] = readNatural(world, i, x, z);
					planned[i] = footprintTop.applyAsInt(x, z);
					fixed[i] = true;
					continue;
				}
				natural[i] = readNatural(world, i, x, z);
				planned[i] = natural[i];
			}
		}
	}

	private int readNatural(Level world, int i, int x, int z) {
		int y = WorldStructureGenerator.getTargetY(world, x, z, false, world.getHeight(Heightmap.Types.WORLD_SURFACE, x, z));
		int top = y;
		while (y > world.getMinBuildHeight() && isSnow(world.getBlockState(new BlockPos(x, y, z)))) {
			y--;
		}
		snowDepth[i] = top - y;
		BlockPos pos = new BlockPos(x, y, z);
		BlockState state = world.getBlockState(pos);
		underWater[i] = state.getFluidState().is(net.minecraft.tags.FluidTags.WATER);
		int floorY = y;
		while (underWater[i] && floorY > world.getMinBuildHeight() && !world.getFluidState(new BlockPos(x, floorY, z)).isEmpty()) {
			floorY--;
		}
		waterFloor[i] = floorY;
		topState[i] = state.getFluidState().isEmpty() && !isSnow(state) && state.isCollisionShapeFullBlock(world, pos) ? state : null;
		return y;
	}

	static boolean isSnow(BlockState state) {
		return state.is(net.minecraft.world.level.block.Blocks.SNOW) || state.is(net.minecraft.world.level.block.Blocks.POWDER_SNOW);
	}

	/*
	 * a changed column planned exactly at the top of its natural snow stays natural: the matrix reads that height as
	 * the column's own and would leave it as it is. True when a column moved
	 */
	private boolean keepUnderSnow() {
		boolean moved = false;
		for (int i = 0; i < planned.length; i++) {
			if (natural[i] != OUTSIDE && snowDepth[i] > 0 && !fixed[i] && planned[i] == natural[i] + snowDepth[i]) {
				planned[i] = natural[i];
				moved = true;
			}
		}
		return moved;
	}

	/* the highest block between planned + 1 and top that is a fluid or touches one on a side or above (planned if none) */
	private int fluidFloor(Level world, int i, int top) {
		int x = minX + i / sizeZ;
		int z = minZ + i % sizeZ;
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		for (int y = top; y > planned[i]; y--) {
			pos.set(x, y, z);
			if (!world.getFluidState(pos).isEmpty()) {
				return y;
			}
			for (Direction direction : Direction.values()) {
				if (direction != Direction.DOWN && !world.getFluidState(pos.relative(direction)).isEmpty()) {
					return y;
				}
			}
		}
		return planned[i];
	}

	/* moves changed columns back toward their natural ground until every pair holds the step rule; all back if it does not settle */
	private void relax() {
		for (int sweep = 0; sweep < MAX_SWEEPS; sweep++) {
			boolean moved = false;
			for (int ix = 0; ix < sizeX; ix++) {
				for (int iz = 0; iz < sizeZ; iz++) {
					int a = ix * sizeZ + iz;
					if (natural[a] == OUTSIDE) {
						continue;
					}
					if (ix + 1 < sizeX) {
						moved |= fixPair(a, a + sizeZ);
					}
					if (iz + 1 < sizeZ) {
						moved |= fixPair(a, a + 1);
					}
				}
			}
			if (!moved) {
				return;
			}
		}
		for (int i = 0; i < planned.length; i++) {
			if (!fixed[i]) {
				planned[i] = natural[i];
			}
		}
	}

	/*
	 * the remainder at the footprint edge: each levelled ring 1 column beside an edge column it is over the step rule
	 * against moves toward that edge column as far as its other straight neighbours allow, until nothing moves
	 */
	private void edgePass(Level world) {
		for (int sweep = 0; sweep < MAX_SWEEPS; sweep++) {
			boolean moved = false;
			for (int i = 0; i < planned.length; i++) {
				if (natural[i] == OUTSIDE || fixed[i] || !levelled[i]) {
					continue;
				}
				int ix = i / sizeZ;
				int iz = i % sizeZ;
				int[] around = {ix > 0 ? i - sizeZ : -1, ix + 1 < sizeX ? i + sizeZ : -1, iz > 0 ? i - 1 : -1, iz + 1 < sizeZ ? i + 1 : -1};
				int low = Integer.MIN_VALUE; //the edge wants the column at least this high
				int high = Integer.MAX_VALUE; //and at most this high
				int floor = Integer.MIN_VALUE; //the other neighbours allow down to this
				int ceiling = Integer.MAX_VALUE; //and up to this
				for (int n : around) {
					if (n < 0 || natural[n] == OUTSIDE) {
						continue;
					}
					if (fixed[n]) {
						int allowed = Math.max(MIN_STEP, Math.abs(natural[i] - natural[n]));
						low = Math.max(low, planned[n] - allowed);
						high = Math.min(high, planned[n] + allowed);
					} else {
						//as fixPair measures it: a water neighbour that stays is seen down to its floor
						int allowed = Math.max(MIN_STEP, Math.abs(ground(i) - ground(n)));
						floor = Math.max(floor, height(n) - allowed);
						ceiling = Math.min(ceiling, height(n) + allowed);
					}
				}
				if (low == Integer.MIN_VALUE) {
					continue; //not beside the edge
				}
				int was = planned[i];
				int target = was;
				if (was > high) {
					//never below the outer water level the smoothing fills up to, never through a fluid
					target = aboveWaterLevel(i, Math.max(high, floor));
					if (target < was) {
						planned[i] = target;
						target = Math.max(target, fluidFloor(world, i, Math.max(was, natural[i])));
					} else {
						target = was;
					}
				} else if (was < low) {
					target = Math.max(was, Math.min(low, ceiling));
					if (underWater[i] && ring(i) > templateBorder && target > natural[i]) {
						target = Math.max(was, natural[i]); //water outside the template's border is not filled in
					}
				}
				//never end exactly on top of the natural snow: the matrix would leave the column as it is, and the snow rule
				//would reset it every round (one block higher if the neighbours allow, else not moved)
				if (snowDepth[i] > 0 && target != was && target == natural[i] + snowDepth[i]) {
					int up = target + 1;
					target = target > was ? (up <= ceiling && up <= high ? up : was) : (up < was ? up : was);
				}
				planned[i] = target;
				moved |= target != was;
			}
			if (!moved) {
				return;
			}
		}
	}

	/* the ground a step is measured to: a water column that stays is seen down to its floor beside a changed column */
	private int height(int i) {
		return underWater[i] && !changed(i) ? waterFloor[i] : planned[i];
	}

	/* the natural ground for the allowed step: a water column's floor */
	private int ground(int i) {
		return underWater[i] ? waterFloor[i] : natural[i];
	}

	private boolean changed(int i) {
		return !fixed[i] && planned[i] != natural[i];
	}

	/*
	 * a pair where neither column changes is left alone, and so is a pair with a footprint edge column (edgePass). Moves
	 * only a changed column, only toward its natural ground; true when something moved
	 */
	private boolean fixPair(int a, int b) {
		if (natural[b] == OUTSIDE || fixed[a] || fixed[b] || !changed(a) && !changed(b)) {
			return false; //an edge pair is left to edgePass
		}
		int allowed = Math.max(MIN_STEP, Math.abs(ground(a) - ground(b)));
		int hi = height(a) >= height(b) ? a : b;
		int lo = hi == a ? b : a;
		int excess = height(hi) - height(lo) - allowed;
		if (excess <= 0) {
			return false;
		}
		boolean moved = false;
		if (!fixed[hi] && planned[hi] > natural[hi]) {
			int down = Math.min(excess, planned[hi] - natural[hi]);
			planned[hi] -= down;
			excess -= down;
			moved = true;
		}
		if (excess > 0 && !fixed[lo] && planned[lo] < natural[lo]) {
			planned[lo] += Math.min(excess, natural[lo] - planned[lo]);
			moved = true;
		}
		return moved;
	}
}
