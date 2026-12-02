package net.shadowmage.ancientwarfare.npc.borders;

import java.util.ArrayList;
import java.util.List;

/*
 * Town borders, what the client keeps (no client classes, so tests on the server can run it): the boxes of the last
 * answer, for which world, and when to ask again. TownBordersClient feeds it the switch, the current world and each
 * answer, and draws borders().
 */
public final class TownBordersView {
	/* ticks between two requests while the switch is on */
	public static final int REQUEST_TICKS = 40;

	private List<TownBorders.Border> borders = new ArrayList<>();
	private Object level;
	private int ticksSinceRequest = REQUEST_TICKS;

	public List<TownBorders.Border> borders() {
		return borders;
	}

	/* the switch was flipped: ask at once when on, forget the boxes when off */
	public void switched(boolean on) {
		ticksSinceRequest = REQUEST_TICKS;
		if (!on) {
			borders = new ArrayList<>();
		}
	}

	/*
	 * One client tick. currentLevel is the client's world (null when not in one). Returns true when a request is to be
	 * sent now: on, in a world, and REQUEST_TICKS since the last (at once after switching on or entering a world).
	 */
	public boolean tick(boolean on, Object currentLevel) {
		if (currentLevel == null) {
			borders = new ArrayList<>();
			level = null; //logged out: keep no reference to the old world
			return false;
		}
		if (!on) {
			borders = new ArrayList<>();
			return false;
		}
		if (currentLevel != level) {
			borders = new ArrayList<>(); //another world or dimension: never draw the old one's boxes
			level = currentLevel;
			ticksSinceRequest = REQUEST_TICKS;
		}
		if (++ticksSinceRequest >= REQUEST_TICKS) {
			ticksSinceRequest = 0;
			return true;
		}
		return false;
	}

	/* an answer arrived: kept when the switch is on and it is for the world it was asked in */
	public void answer(List<TownBorders.Border> answer, boolean on, Object currentLevel) {
		if (on && currentLevel != null && currentLevel == level) {
			borders = new ArrayList<>(answer);
		}
	}
}
