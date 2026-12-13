package net.shadowmage.ancientwarfare.automation.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.automation.tile.torque.TileWaterwheelGenerator;
import net.shadowmage.ancientwarfare.automation.tile.torque.multiblock.TileFlywheelStorage;
import net.shadowmage.ancientwarfare.automation.tile.torque.multiblock.TileWindmillBlade;
import net.shadowmage.ancientwarfare.structure.tile.TileStake;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/*
 * Render boxes of the block entities that draw outside their own block. Only the renderer's box is tested for frustum
 * culling, so a box that is too small makes a windmill, a flywheel stack or a waterwheel vanish while it is still on
 * screen. The renderers return the tile's box (WindmillBladeAnimationRenderer, FlywheelStorageAnimationRenderer, the
 * waterwheel renderer in AncientWarfareAutomationClient). These tests check that box against what the renderers draw:
 * the vertices of the .obj models, placed with the renderers' rules (WindmillBladeRenderer.transformBlades,
 * FlywheelStorageRenderer.getTransformedModels, WaterwheelGeneratorRenderer.transformMovingParts). Turning parts count
 * with their largest distance from the turning axis, so every angle is covered. A horizontal facing turns the model a
 * quarter turn about the block centre (RotatableBlockRenderer.rotateFacing): the depth range counts on both horizontal
 * axes and mirrored.
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class RenderBoxGameTests {
	private static final String MODELS = "/assets/ancientwarfare/models/block/automation/";
	private static final double EPS = 1e-6;

	private static void check(GameTestHelper helper, boolean condition, String message) {
		if (!condition) {
			helper.fail(message);
		}
	}

	/* vertices of each "o"/"g" group of an .obj file */
	private static Map<String, List<double[]>> groups(String file) {
		Map<String, List<double[]>> out = new LinkedHashMap<>();
		String group = "";
		try (InputStream in = RenderBoxGameTests.class.getResourceAsStream(MODELS + file)) {
			if (in == null) {
				throw new IllegalStateException("model not found: " + file);
			}
			BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
			String line;
			while ((line = reader.readLine()) != null) {
				String[] p = line.trim().split("\\s+");
				if ((p[0].equals("o") || p[0].equals("g")) && p.length > 1) {
					group = p[1];
				} else if (p[0].equals("v") && p.length >= 4) {
					out.computeIfAbsent(group, k -> new ArrayList<>()).add(new double[] {Double.parseDouble(p[1]), Double.parseDouble(p[2]), Double.parseDouble(p[3])});
				}
			}
		}
		catch (Exception e) {
			throw new IllegalStateException("cannot read " + file, e);
		}
		return out;
	}

	/* vertices of the groups whose name starts with prefix, as the renderers pick them (removeGroups) */
	private static List<double[]> pick(Map<String, List<double[]>> groups, String prefix, String exceptPrefix) {
		List<double[]> out = new ArrayList<>();
		groups.forEach((name, vs) -> {
			if (name.startsWith(prefix) && (exceptPrefix == null || !name.startsWith(exceptPrefix))) {
				out.addAll(vs);
			}
		});
		if (out.isEmpty()) {
			throw new IllegalStateException("no vertices in groups " + prefix);
		}
		return out;
	}

	/* drawn extents relative to the block's lower corner, min x y z then max x y z */
	private static final class Extent {
		final double[] min = {Double.MAX_VALUE, Double.MAX_VALUE, Double.MAX_VALUE};
		final double[] max = {-Double.MAX_VALUE, -Double.MAX_VALUE, -Double.MAX_VALUE};

		void add(int axis, double lo, double hi) {
			min[axis] = Math.min(min[axis], lo);
			max[axis] = Math.max(max[axis], hi);
		}

		/* a depth range [lo, hi] on a horizontal axis, for every horizontal facing */
		void addHorizontalAnyFacing(double lo, double hi) {
			for (int axis : new int[] {0, 2}) {
				add(axis, lo, hi);
				add(axis, 1 - hi, 1 - lo);
			}
		}

		String describe() {
			return String.format("drawn x %.3f..%.3f y %.3f..%.3f z %.3f..%.3f", min[0], max[0], min[1], max[1], min[2], max[2]);
		}
	}

	/* the box relative to pos holds the drawn extents */
	private static String missing(AABB box, BlockPos pos, Extent e) {
		AABB rel = box.move(-pos.getX(), -pos.getY(), -pos.getZ());
		double[] lo = {rel.minX, rel.minY, rel.minZ};
		double[] hi = {rel.maxX, rel.maxY, rel.maxZ};
		for (int i = 0; i < 3; i++) {
			if (e.min[i] < lo[i] - EPS || e.max[i] > hi[i] + EPS) {
				return e.describe() + ", box " + rel;
			}
		}
		return null;
	}

	/* largest distance of the vertices (y shifted by dy) from the axis through (ca, cb) on axes a and b */
	private static double radius(List<double[]> vs, int a, int b, double ca, double cb, double dy) {
		double r = 0;
		for (double[] v : vs) {
			double va = v[a] + (a == 1 ? dy : 0), vb = v[b] + (b == 1 ? dy : 0);
			r = Math.max(r, Math.hypot(va - ca, vb - cb));
		}
		return r;
	}

	private static double min(List<double[]> vs, int axis) {
		return vs.stream().mapToDouble(v -> v[axis]).min().orElseThrow();
	}

	private static double max(List<double[]> vs, int axis) {
		return vs.stream().mapToDouble(v -> v[axis]).max().orElseThrow();
	}

	/* WindmillBladeRenderer.transformBlades for the control tile in the centre block of a windmill of the given size */
	static Extent windmillDrawn(int size) {
		Map<String, List<double[]>> g = groups("windmill_blade.obj");
		List<double[]> windmillShaft = pick(g, "windmillShaft.", null);
		List<double[]> bladeShaft = pick(g, "bladeShaft.", null);
		List<double[]> blade = pick(g, "blade.", null);
		List<double[]> bladeJoint = pick(g, "bladeJoint.", null);
		int height = (size - 1) / 2;
		double r = Math.max(radius(windmillShaft, 0, 1, 0.5, 0.5, 0.5), radius(bladeShaft, 0, 1, 0.5, 0.5, 0));
		double depthLo = Math.min(min(windmillShaft, 2), min(bladeShaft, 2));
		double depthHi = Math.max(max(windmillShaft, 2), max(bladeShaft, 2));
		for (int k = 1; k < height; k++) {
			r = Math.max(r, radius(blade, 0, 1, 0.5, 0.5, k - 1));
			depthLo = Math.min(depthLo, min(blade, 2));
			depthHi = Math.max(depthHi, max(blade, 2));
			if (k == height - 1) {
				r = Math.max(r, radius(bladeJoint, 0, 1, 0.5, 0.5, k - 1));
				depthLo = Math.min(depthLo, min(bladeJoint, 2));
				depthHi = Math.max(depthHi, max(bladeJoint, 2));
			}
		}
		Extent e = new Extent();
		// the blade plane is vertical: y, and the horizontal axis across the facing
		e.add(1, 0.5 - r, 0.5 + r);
		e.addHorizontalAnyFacing(0.5 - r, 0.5 + r);
		e.addHorizontalAnyFacing(depthLo, depthHi);
		return e;
	}

	/* FlywheelStorageRenderer.getTransformedModels for the control tile (bottom centre), turning and still parts */
	static Extent flywheelDrawn(boolean large, int height) {
		Map<String, List<double[]>> g = groups(large ? "flywheel_large.obj" : "flywheel_small.obj");
		List<double[]> extension = pick(g, "spindle.flywheelExtension.", null);
		List<double[]> spindle = pick(g, "spindle.", "spindle.flywheelExtension.");
		Extent e = new Extent();
		for (int i = 0; i < height; i++) {
			addTurningAboutY(e, spindle, i);
			addStill(e, pick(g, "caseBars.", null), i);
			addStill(e, pick(g, "windowLower.", null), i);
			if (i < height - 1) {
				addTurningAboutY(e, extension, i);
				addStill(e, pick(g, "windowUpper.", null), i);
			}
			if (i == height - 1) {
				addStill(e, pick(g, "shroudUpper.", null), i);
			}
			if (i == 0) {
				addStill(e, pick(g, "shroudLower.", null), i);
			}
		}
		return e;
	}

	private static void addTurningAboutY(Extent e, List<double[]> vs, int dy) {
		double r = radius(vs, 0, 2, 0.5, 0.5, 0);
		e.add(0, 0.5 - r, 0.5 + r);
		e.add(2, 0.5 - r, 0.5 + r);
		e.add(1, min(vs, 1) + dy, max(vs, 1) + dy);
	}

	private static void addStill(Extent e, List<double[]> vs, int dy) {
		e.add(0, min(vs, 0), max(vs, 0));
		e.add(2, min(vs, 2), max(vs, 2));
		e.add(1, min(vs, 1) + dy, max(vs, 1) + dy);
	}

	/* WaterwheelGeneratorRenderer: the base inside the block, the wheel turning about the z axis in front of it */
	static Extent waterwheelDrawn() {
		Map<String, List<double[]>> g = groups("waterwheel_generator.obj");
		List<double[]> wheel = pick(g, "waterwheelBase.waterwheelSpindle.", null);
		// the base and its output gear (the gear turns about the same axis): counted as turning, which holds both
		List<double[]> base = pick(g, "base", null);
		double r = Math.max(radius(wheel, 0, 1, 0.5, 0.5, 0), radius(base, 0, 1, 0.5, 0.5, 0));
		Extent e = new Extent();
		e.add(1, 0.5 - r, 0.5 + r);
		e.addHorizontalAnyFacing(0.5 - r, 0.5 + r);
		e.addHorizontalAnyFacing(Math.min(min(wheel, 2), min(base, 2)), Math.max(max(wheel, 2), max(base, 2)));
		return e;
	}

	@GameTest(template = "automation_empty")
	public static void windmillRenderBoxCoversBlades(GameTestHelper helper) {
		BlockPos pos = new BlockPos(100, 70, -40);
		for (int size : new int[] {5, 7, 9}) {
			String miss = missing(TileWindmillBlade.renderBox(pos, size), pos, windmillDrawn(size));
			check(helper, miss == null, "windmill size " + size + ": " + miss);
		}
		helper.succeed();
	}

	@GameTest(template = "automation_empty")
	public static void flywheelRenderBoxCoversStack(GameTestHelper helper) {
		BlockPos pos = new BlockPos(-7, 64, 12);
		for (boolean large : new boolean[] {false, true}) {
			for (int height = 1; height <= 30; height++) {
				String miss = missing(TileFlywheelStorage.renderBox(pos, height), pos, flywheelDrawn(large, height));
				check(helper, miss == null, "flywheel " + (large ? "large" : "small") + " height " + height + ": " + miss);
			}
		}
		helper.succeed();
	}

	@GameTest(template = "automation_empty")
	public static void waterwheelRenderBoxCoversWheel(GameTestHelper helper) {
		BlockPos pos = new BlockPos(3, -20, 3);
		String miss = missing(TileWaterwheelGenerator.renderBox(pos), pos, waterwheelDrawn());
		check(helper, miss == null, "waterwheel: " + miss);
		helper.succeed();
	}

	/* the stake box has width: a box of zero width is tested as a line and drops out at the screen edge */
	@GameTest(template = "automation_empty")
	public static void stakeRenderBoxHasWidth(GameTestHelper helper) {
		BlockPos pos = new BlockPos(5, 60, 5);
		AABB box = TileStake.renderBox(pos);
		check(helper, box.getXsize() == 1 && box.getYsize() == 3 && box.getZsize() == 1, "stake box " + box + " (want 1x3x1)");
		check(helper, box.contains(pos.getX() + 0.5, pos.getY() + 1.5, pos.getZ() + 0.5), "stake box " + box + " misses the stake");
		helper.succeed();
	}
}
