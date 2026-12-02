package net.shadowmage.ancientwarfare.npc.borders;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/*
 * The geometry of a border outline, without client classes: the box's 12 edges, each cut to the part the camera can
 * draw. A part is kept when it lies in front of the camera (at least `near` along the look direction) and within
 * `far` of the camera. The far plane of the view lies at least that far, so every kept part is drawn whole. An edge
 * running past the view distance then ends there, instead of the whole edge (and with it the box's far half)
 * dropping out at a low render distance.
 */
public final class BorderEdges {
	private BorderEdges() {}

	/* a drawable piece of an edge, in world coordinates */
	public record Segment(Vec3 from, Vec3 to) {}

	/* the 12 edges of the box, corner to corner */
	public static List<Segment> edges(AABB b) {
		Vec3[] c = new Vec3[8];
		for (int i = 0; i < 8; i++) {
			c[i] = new Vec3((i & 1) == 0 ? b.minX : b.maxX, (i & 2) == 0 ? b.minY : b.maxY, (i & 4) == 0 ? b.minZ : b.maxZ);
		}
		List<Segment> out = new ArrayList<>(12);
		for (int i = 0; i < 8; i++) {
			for (int bit = 1; bit < 8; bit <<= 1) {
				if ((i & bit) == 0) {
					out.add(new Segment(c[i], c[i | bit]));
				}
			}
		}
		return out;
	}

	/* the box's edges cut to what the camera can draw; edges with nothing drawable are left out */
	public static List<Segment> visible(AABB box, Vec3 camera, Vec3 look, double near, double far) {
		List<Segment> out = new ArrayList<>(12);
		for (Segment s : edges(box)) {
			Segment cut = clip(s, camera, look, near, far);
			if (cut != null) {
				out.add(cut);
			}
		}
		return out;
	}

	/*
	 * The part of the segment that is at least `near` in front of the camera along `look` (a unit vector) and within
	 * `far` of the camera; null when no part is.
	 */
	@Nullable
	public static Segment clip(Segment s, Vec3 camera, Vec3 look, double near, double far) {
		Vec3 a = s.from().subtract(camera);
		Vec3 d = s.to().subtract(s.from());
		double t0 = 0;
		double t1 = 1;
		//in front: (a + t d) . look >= near
		double da = a.dot(look);
		double dd = d.dot(look);
		if (Math.abs(dd) < 1e-12) {
			if (da < near) {
				return null;
			}
		} else {
			double t = (near - da) / dd;
			if (dd > 0) {
				t0 = Math.max(t0, t);
			} else {
				t1 = Math.min(t1, t);
			}
		}
		//within far: |a + t d|^2 <= far^2
		double qa = d.dot(d);
		double qb = 2 * a.dot(d);
		double qc = a.dot(a) - far * far;
		if (qa < 1e-12) {
			if (qc > 0) {
				return null;
			}
		} else {
			double disc = qb * qb - 4 * qa * qc;
			if (disc < 0) {
				return null;
			}
			double root = Math.sqrt(disc);
			t0 = Math.max(t0, (-qb - root) / (2 * qa));
			t1 = Math.min(t1, (-qb + root) / (2 * qa));
		}
		if (t0 > t1) {
			return null;
		}
		return new Segment(s.from().add(d.scale(t0)), s.from().add(d.scale(t1)));
	}
}
