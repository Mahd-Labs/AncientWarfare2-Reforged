package net.shadowmage.ancientwarfare.npc.gametest;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.npc.borders.BorderEdges;

import java.util.List;

/*
 * Border outlines at a low render distance: every edge is cut to the part in front of the camera and within the far
 * distance, so an edge running past the view ends there instead of the whole edge dropping out. Geometry only.
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class BorderEdgesGameTests {
	private static final String TEMPLATE = "core_empty";
	/* the far plane at render distance 4 is 256 blocks; edges are drawn to 0.9 of it */
	private static final double FAR = 256 * 0.9;
	private static final double NEAR = 0.1;
	private static final double EPS = 1e-6;

	private static void check(boolean condition, String message) {
		if (!condition) {
			throw new GameTestAssertException(message);
		}
	}

	private static boolean near(Vec3 a, Vec3 b) {
		return a.distanceToSqr(b) < EPS;
	}

	private static void allDrawable(List<BorderEdges.Segment> segs, Vec3 camera, Vec3 look, String what) {
		for (BorderEdges.Segment s : segs) {
			for (Vec3 p : List.of(s.from(), s.to())) {
				check(p.distanceTo(camera) <= FAR + EPS && p.subtract(camera).dot(look) >= NEAR - EPS, what + ": a kept end is outside the drawable part: " + p);
			}
		}
	}

	/* single edges: inside stays whole, one across the far distance ends on it, one wholly beyond is gone, one passing behind the camera keeps its front */
	@GameTest(template = TEMPLATE)
	public static void edgesAreCutToTheView(GameTestHelper helper) {
		Vec3 cam = new Vec3(0, 64, 0);
		Vec3 look = new Vec3(1, 0, 0);
		BorderEdges.Segment inside = new BorderEdges.Segment(new Vec3(10, 64, -5), new Vec3(10, 64, 5));
		BorderEdges.Segment c = BorderEdges.clip(inside, cam, look, NEAR, FAR);
		check(c != null && near(c.from(), inside.from()) && near(c.to(), inside.to()), "an edge inside the view was changed: " + c);

		BorderEdges.Segment across = new BorderEdges.Segment(new Vec3(100, 64, 0), new Vec3(400, 64, 0));
		c = BorderEdges.clip(across, cam, look, NEAR, FAR);
		check(c != null && near(c.from(), across.from()) && Math.abs(c.to().distanceTo(cam) - FAR) < 1e-4, "an edge across the far distance does not end on it: " + c);

		BorderEdges.Segment beyond = new BorderEdges.Segment(new Vec3(300, 64, -50), new Vec3(300, 64, 50));
		check(BorderEdges.clip(beyond, cam, look, NEAR, FAR) == null, "an edge wholly beyond the far distance is kept");

		BorderEdges.Segment behind = new BorderEdges.Segment(new Vec3(-50, 64, 3), new Vec3(50, 64, 3));
		c = BorderEdges.clip(behind, cam, look, NEAR, FAR);
		check(c != null && Math.abs(c.from().x - NEAR) < 1e-4 && near(c.to(), behind.to()), "an edge passing behind the camera does not start just in front: " + c);

		BorderEdges.Segment allBehind = new BorderEdges.Segment(new Vec3(-50, 64, 3), new Vec3(-10, 64, 3));
		check(BorderEdges.clip(allBehind, cam, look, NEAR, FAR) == null, "an edge wholly behind the camera is kept");
		helper.succeed();
	}

	/*
	 * At render distance 4: a hall's 201-block box seen from 100 blocks outside its near side,
	 * looking across it. The far side lies ~300 away, past the far plane: the side edges are still drawn up to the
	 * far distance (the box's far half no longer drops out whole); the far side itself is not.
	 */
	@GameTest(template = TEMPLATE)
	public static void boxFromOutsideKeepsItsSidesToTheViewDistance(GameTestHelper helper) {
		AABB box = new AABB(-100, 40, -100, 101, 141, 101);
		Vec3 cam = new Vec3(0, 70, -200);
		Vec3 look = new Vec3(0, 0, 1);
		check(BorderEdges.edges(box).size() == 12, "a box has 12 edges");
		List<BorderEdges.Segment> segs = BorderEdges.visible(box, cam, look, NEAR, FAR);
		allDrawable(segs, cam, look, "outside");
		long sides = segs.stream().filter(s -> Math.abs(s.from().x - s.to().x) < EPS && Math.abs(s.from().y - s.to().y) < EPS).count();
		check(sides == 4, "the four edges running away from the camera are not all drawn: " + sides + " of " + segs);
		double reach = segs.stream().mapToDouble(s -> Math.max(s.from().z, s.to().z)).max().orElse(-1e9);
		check(reach > 0, "nothing of the box's far half (z > 0) is drawn; reach z " + reach);
		check(segs.stream().noneMatch(s -> s.from().z > 100 && s.to().z > 100), "an edge of the far side, past the far plane, is drawn");
		helper.succeed();
	}

	/* from high above (400 over the box's top, looking down): nothing lies within the far distance, so nothing is drawn; from 100 above, the top face is */
	@GameTest(template = TEMPLATE)
	public static void boxFromHighAbove(GameTestHelper helper) {
		AABB box = new AABB(-100, 40, -100, 101, 141, 101);
		Vec3 down = new Vec3(0, -1, 0);
		check(BorderEdges.visible(box, new Vec3(0, 541, 0), down, NEAR, FAR).isEmpty(), "edges beyond the far distance from above are drawn");
		Vec3 cam = new Vec3(0, 241, 0);
		List<BorderEdges.Segment> segs = BorderEdges.visible(box, cam, down, NEAR, FAR);
		allDrawable(segs, cam, down, "above");
		long top = segs.stream().filter(s -> Math.abs(s.from().y - 141) < EPS && Math.abs(s.to().y - 141) < EPS).count();
		check(top == 4, "the top face's four edges are not all drawn from 100 above: " + top);
		helper.succeed();
	}
}
