package net.shadowmage.ancientwarfare.npc.ai;

import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import com.google.common.base.Predicate;
import net.shadowmage.ancientwarfare.core.owner.TeamViewerRegistry;
import net.shadowmage.ancientwarfare.npc.AncientWarfareNPC;
import net.shadowmage.ancientwarfare.npc.entity.NpcBase;
import net.shadowmage.ancientwarfare.npc.entity.NpcCombat;
import net.shadowmage.ancientwarfare.npc.entity.NpcPlayerOwned;

import javax.annotation.Nullable;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.UUID;

public class NpcAIFleeHostiles extends NpcAI<NpcPlayerOwned> {

	private static final int MAX_STAY_AWAY = 50;
	private static final int MAX_FLEE_RANGE = 16;
	private static final int HEIGHT_CHECK = 7;
	private static final int PURSUE_RANGE = 16 * 16;
	private static final double DISTANCE_FROM_ENTITY = 16;

	@SuppressWarnings({"java:S4738", "Guava"}) //need to use Guava here becuase vanilla code uses it
	private final Predicate<Mob> hostileOrFriendlyCombatNpcSelector;
	private final Comparator<Entity> sorter;
	private Vec3 fleeVector;
	private int stayOutOfSightTimer = 0;
	private int fearLevel = 0; // fear makes NPC's wait/flee for progressively longer periods
	private boolean homeCompromised = false;
	/*
	 * A compromised home sends the NPC to its town hall as a refuge. 1.0 (and 8d47067) ended
	 * the flee as soon as the out-of-sight timer (MAX_STAY_AWAY + fear) ran out, often before the NPC reached the hall,
	 * and the home radius then walked it back towards the threat: back and forth for as long as the threat stayed. Now
	 * the goal keeps going until the NPC is at the hall and holds it there for REFUGE_TICKS after the threat was last
	 * seen; meanwhile the home, wander and work goals (lower priority, same MOVE mutex) cannot pull it back.
	 */
	static final int REFUGE_TICKS = 600;
	public static final int REFUGE_TICKS_PUBLIC = REFUGE_TICKS;
	private BlockPos refuge;
	private int refugeUntil;
	/*
	 * the threat the NPC ran away from while it held the refuge. While it is
	 * still alive and near the refuge, the NPC waits where it ran to instead of walking back into it (
	 * it used to walk back, see the threat again and run off again, for as long as the threat stayed)
	 */
	/*
	 * Threat memory: the threat the NPC last saw is remembered for MEMORY_TICKS after it was last seen (in range and
	 * in sight), or until it dies, is removed or is more than FORGET_RANGE blocks away. Without it, the NPC forgot the
	 * threat the moment sight broke (behind the town hall block, a corner, its own run-away spot) and walked straight
	 * back to the town hall next to it, again and again; with an attacking zombie most couriers died.
	 */
	private final java.util.Map<LivingEntity, Integer> knownThreats = new java.util.HashMap<>(); //threat -> remembered until tick
	private static final int MEMORY_TICKS = 200;
	private static final double FORGET_RANGE_SQ = 32 * 32;
	/* a threat seen this close keeps being remembered, also beyond PURSUE_RANGE (a waiting NPC still watches it) */
	private static final double SEEN_RANGE_SQ = 24 * 24;

	private void remember(@javax.annotation.Nullable LivingEntity threat) {
		if (threat != null && threat.isAlive() && !threat.isRemoved()) {
			if (knownThreats.put(threat, npc.tickCount + MEMORY_TICKS) == null) {
				trace("remember #" + threat.getId());
			}
		}
	}

	/*
	 * the remembered threats (dead, removed, too far or forgotten ones dropped). A threat standing at the NPC's home or
	 * town hall is not forgotten with time, only when it dies, leaves those places or the NPC is FORGET_RANGE away: a
	 * still zombie at the hall, out of sight for 10 seconds, was forgotten and the NPC walked back towards it, saw it,
	 * turned away and came back again
	 */
	private java.util.Set<LivingEntity> knownThreats() {
		knownThreats.entrySet().removeIf(e -> {
			LivingEntity t = e.getKey();
			boolean expired = npc.tickCount >= e.getValue() && !atHomeOrHall(t);
			boolean drop = !t.isAlive() || t.isRemoved() || expired || npc.distanceToSqr(t) >= FORGET_RANGE_SQ;
			if (drop) {
				trace("forget #" + t.getId());
			}
			return drop;
		});
		return knownThreats.keySet();
	}

	private boolean atHomeOrHall(LivingEntity threat) {
		if (npc.hasRestriction() && threat.distanceToSqr(Vec3.atBottomCenterOf(npc.getRestrictCenter())) < DANGER_RANGE_SQ) {
			return true;
		}
		BlockPos hall = npc.getTownHallPosition().orElse(null);
		return hall != null && threat.distanceToSqr(Vec3.atBottomCenterOf(hall)) < DANGER_RANGE_SQ;
	}

	/*
	 * the point to run away from: the remembered threats within PURSUE_RANGE, weighted by closeness (one threat: its
	 * position). With two threats (one at home, one at the hall) the NPC ran away from one straight into the other.
	 */
	private Vec3 dangerPoint(LivingEntity target) {
		double wx = 0, wy = 0, wz = 0, w = 0;
		for (LivingEntity t : knownThreats()) {
			double d = npc.distanceToSqr(t);
			if (d < PURSUE_RANGE) {
				double k = 1D / Math.max(d, 1D);
				wx += t.getX() * k;
				wy += t.getY() * k;
				wz += t.getZ() * k;
				w += k;
			}
		}
		return w == 0 ? target.position() : new Vec3(wx / w, wy / w, wz / w);
	}

	/* a spot within 10 blocks of any remembered threat is no place to run to */
	private boolean spotSafe(Vec3 spot) {
		for (LivingEntity t : knownThreats()) {
			if (t.distanceToSqr(spot) < DANGER_RANGE_SQ) {
				return false;
			}
		}
		return true;
	}

	/*
	 * a new run-away spot must not be nearer to any remembered threat within PURSUE_RANGE than the NPC is now: a spot
	 * away from the weighted danger point could lie towards one of two threats
	 */
	private boolean awayFromAll(Vec3 spot) {
		for (LivingEntity t : knownThreats()) {
			double now = npc.distanceToSqr(t);
			if (now < PURSUE_RANGE && Math.sqrt(t.distanceToSqr(spot)) < Math.sqrt(now) - 1D) {
				return false;
			}
		}
		return true;
	}

	/* the nearest remembered threat, or null */
	@javax.annotation.Nullable
	private LivingEntity nearestKnownThreat() {
		LivingEntity nearest = null;
		for (LivingEntity t : knownThreats()) {
			if (nearest == null || npc.distanceToSqr(t) < npc.distanceToSqr(nearest)) {
				nearest = t;
			}
		}
		return nearest;
	}

	/*
	 * any remembered threat within 10 blocks of the place: no place to go to. A place found threatened stays so until
	 * every remembered threat is at least 14 blocks from it (hysteresis): with one edge, an NPC near that distance from
	 * its hall switched between "to the hall" and "away" every few ticks and stood still.
	 */
	private final java.util.Set<BlockPos> avoidedPlaces = new java.util.HashSet<>();
	private static final double DANGER_RANGE_SQ = 10 * 10;
	private static final double CLEAR_RANGE_SQ = 14 * 14;

	private boolean threatNearPlace(double x, double y, double z) {
		BlockPos place = BlockPos.containing(x, y, z);
		double limit = avoidedPlaces.contains(place) ? CLEAR_RANGE_SQ : DANGER_RANGE_SQ;
		for (LivingEntity t : knownThreats()) {
			if (t.distanceToSqr(x, y, z) < limit) {
				avoidedPlaces.add(place);
				return true;
			}
		}
		avoidedPlaces.remove(place);
		return false;
	}

	private final java.util.Set<LivingEntity> ranFrom = new java.util.HashSet<>(); //every threat run from in this refuge

	private boolean refugeActive() {
		return refuge != null && npc.tickCount < refugeUntil && npc.getTownHallPosition().map(refuge::equals).orElse(false);
	}
	private final LinkedHashSet<NpcCombat> nearbySoldiers = new LinkedHashSet<>();

	/*
	 * A trace of the refuge decisions, set only by the GameTest (null otherwise, no cost): one
	 * line per rescan (candidates with distance and line of sight, the chosen one) and one per change of decision.
	 */
	public static final java.util.List<java.util.function.Consumer<String>> traces = new java.util.concurrent.CopyOnWriteArrayList<>();

	/* GameTests: a trace listener of their own (several tests can trace at the same time); remove it when done */
	public static java.util.function.Consumer<String> addTrace(java.util.function.Consumer<String> listener) {
		traces.add(listener);
		return listener;
	}

	public static void removeTrace(java.util.function.Consumer<String> listener) {
		traces.remove(listener);
	}

	private static boolean tracing() {
		return !traces.isEmpty();
	}
	/* GameTest only (null otherwise): stands in for vanilla's random spot search when it returns non-null */
	public static java.util.function.BiFunction<NpcPlayerOwned, Vec3, Vec3> spotOverrideForTest = null;
	private String lastDecision = "";
	private boolean refugeWasActive;

	private void trace(String line) {
		if (tracing()) {
			String text = "npc " + npc.getId() + " t" + npc.tickCount + " " + line;
			for (java.util.function.Consumer<String> listener : traces) {
				listener.accept(text);
			}
		}
	}

	private void decide(String decision) {
		if (!decision.equals(lastDecision)) {
			lastDecision = decision;
			trace("decision: " + decision);
		}
	}

	private int ticker = 0;
	private static final int TICKER_MAX = 5; // scan for hostiles every 5 ticks

	public NpcAIFleeHostiles(final NpcPlayerOwned npc) {
		super(npc);
		hostileOrFriendlyCombatNpcSelector = selectedEntity -> {
			if (selectedEntity != null && selectedEntity.isAlive()) {
				if (selectedEntity instanceof NpcBase) {
					return isFriendlySoldier(npc, (NpcBase) selectedEntity);
				} else {
					return NpcAIFleeHostiles.this.npc.isHostileTowards(selectedEntity);
				}
			}
			return false;
		};

		sorter = new Sorter(npc);
		setMutexBits(MOVE);
	}

	private boolean isFriendlySoldier(NpcPlayerOwned npc, NpcBase selectedEntity) {
		return selectedEntity.getNpcSubType().equals("soldier") && selectedEntity.hasCommandPermissions(npc.getOwner())
				|| selectedEntity.isHostileTowards(NpcAIFleeHostiles.this.npc);
	}

	@Override
	public boolean canUse() {
		if (!super.canUse()) {
			return false;
		}

		if (stayOutOfSightTimer > 0 || refugeActive() || !knownThreats().isEmpty()) {
			return true; //a remembered threat keeps the goal running (and the memory with it)
		}

		ticker++;
		if (ticker != TICKER_MAX) {
			return false;
		}
		ticker = 0;

		boolean flee = false;
		findNearbyRelevantEntities();
		if (!npc.nearbyHostiles.isEmpty()) {
			Entity nearestHostile = npc.nearbyHostiles.iterator().next();
			if (npc.getTownHallPosition().isPresent() || npc.hasRestriction()) {
				flee = true;
			} else {
				fleeVector = DefaultRandomPos.getPosAway(npc, MAX_FLEE_RANGE, HEIGHT_CHECK, new Vec3(nearestHostile.getX(), nearestHostile.getY(), nearestHostile.getZ()));
				flee = fleeVector != null && nearestHostile.distanceToSqr(fleeVector.x, fleeVector.y, fleeVector.z) >= nearestHostile.distanceToSqr(npc);
			}
			if (flee) {
				stayOutOfSightTimer = MAX_STAY_AWAY + fearLevel;
				if (nearestHostile instanceof LivingEntity) {
					npc.setTarget((LivingEntity) nearestHostile);
					remember((LivingEntity) nearestHostile);
				} else {
					AncientWarfareNPC.LOG.error("Attempted to flee an entity that isn't Mob: '{}', ignoring! Please report this error.", net.minecraft.world.entity.EntityType.getKey(nearestHostile.getType()));
				}
			}
		}
		return flee;
	}

	private void findNearbyRelevantEntities() {
		npc.nearbyHostiles.clear();
		nearbySoldiers.clear();
		List<Mob> nearbyHostilesOrFriendlySoldiers = npc.level().getEntitiesOfClass(Mob.class,
				npc.getBoundingBox().inflate(DISTANCE_FROM_ENTITY, 3.0D, DISTANCE_FROM_ENTITY), hostileOrFriendlyCombatNpcSelector);
		net.shadowmage.ancientwarfare.core.util.CostCounters.entityScan(npc, nearbyHostilesOrFriendlySoldiers.size());
		if (nearbyHostilesOrFriendlySoldiers.isEmpty()) {
			return;
		}

		nearbyHostilesOrFriendlySoldiers.sort(sorter);
		for (Mob entity : nearbyHostilesOrFriendlySoldiers) {
			if (npc.hasLineOfSight(entity)) {
				if (entity instanceof NpcCombat) {
					if (((NpcCombat) entity).getNpcSubType().equals("soldier") && ((NpcCombat) entity).hasCommandPermissions(npc.getOwner())) {
						nearbySoldiers.add((NpcCombat) entity);
					}
				} else if (entity instanceof OwnableEntity && ((OwnableEntity) entity).getOwner() != null) {
					Entity owner = ((OwnableEntity) entity).getOwner();
					if (owner != null && isFriendly(entity.level(), owner.getUUID(), owner.getName().getString())) {
						return;
					}
				} else {
					npc.nearbyHostiles.add(entity);
				}
			}
		}
	}
	// check if  the owner is same or owned by a team member or owned by a friend

	public boolean isFriendly(Level world, UUID ownerId, String ownerName) {
		return TeamViewerRegistry.areFriendly(world, npc.getOwner().getUUID(), ownerId, npc.getOwner().getName(), ownerName);
	}

	@Override
	public void start() {
		npc.addAITask(TASK_GO_HOME);
		npc.addAITask(TASK_FLEE);
		stayOutOfSightTimer = MAX_STAY_AWAY + fearLevel;
		fearLevel += MAX_STAY_AWAY;
	}

	@Override
	public void updateTask() {
		//the path searches this goal starts are counted (a cost check in the GameTests); no effect on what it does
		NpcNavigator navigator = npc.getNavigation() instanceof NpcNavigator n ? n : null;
		int before = navigator == null ? 0 : navigator.pathsCalculated;
		try {
			flee();
		}
		finally {
			if (navigator != null) {
				navigator.fleePathsCalculated += navigator.pathsCalculated - before;
			}
		}
	}

	/* game time of the last update of this goal; read by GameTests only */
	public long lastUpdateTime = -1;

	private void flee() {
		lastUpdateTime = npc.level().getGameTime();
		if (fearLevel > 0) {
			fearLevel--;
		}

		//while it holds the refuge it keeps looking (every TICKER_MAX ticks); a threat that comes
		//to the hall becomes the target, so it is seen below and the NPC keeps away from it
		boolean refugeNow = refugeActive();
		if (refugeWasActive && !refugeNow) {
			trace("refuge ended (" + (npc.tickCount >= refugeUntil ? "ran out" : "town hall changed") + ")");
		}
		refugeWasActive = refugeNow;
		//the rescan runs whenever the goal runs (not only in a refuge): a threat the NPC keeps seeing stays remembered
		if (++ticker >= TICKER_MAX) {
			ticker = 0;
			findNearbyRelevantEntities();
			LivingEntity chosen = null;
			StringBuilder seen = new StringBuilder();
			for (Entity e : npc.nearbyHostiles) { //sorted nearest first; only those in sight were added
				boolean inRange = npc.distanceToSqr(e) < PURSUE_RANGE;
				if (tracing()) {
					seen.append(' ').append(net.minecraft.world.entity.EntityType.getKey(e.getType()).getPath()).append('#').append(e.getId())
							.append(String.format(" %.1fm", Math.sqrt(npc.distanceToSqr(e)))).append(inRange ? "" : " out-of-range");
				}
				if (chosen == null && inRange && e instanceof LivingEntity living) {
					chosen = living;
				}
			}
			if (chosen != null && chosen != npc.getTarget()) {
				//the run-away spot is kept: it is dropped when a remembered threat (this one too) comes within 10 blocks
				//of it. Dropping it on every change of target left the NPC standing until the next pick
				npc.setTarget(chosen);
			}
			//every threat in sight within SEEN_RANGE is remembered (a wider look than the 16-block flee trigger)
			List<Mob> seenNow = npc.level().getEntitiesOfClass(Mob.class, npc.getBoundingBox().inflate(24, 3.0D, 24), hostileOrFriendlyCombatNpcSelector);
			net.shadowmage.ancientwarfare.core.util.CostCounters.entityScan(npc, seenNow.size());
			for (Mob e : seenNow) {
				if (!(e instanceof NpcBase) && npc.distanceToSqr(e) < SEEN_RANGE_SQ && npc.hasLineOfSight(e)) {
					remember(e);
				}
			}
			if (tracing()) trace("rescan:" + (seen.length() == 0 ? " nothing" : seen.toString()) + "; target " + (npc.getTarget() == null ? "none" : "#" + npc.getTarget().getId()));
		}
		//a threat in range and in sight is remembered; a remembered threat counts as near also when sight breaks, so the
		//NPC does not forget it behind a corner and walk back into it
		LivingEntity current = npc.getTarget();
		if (current != null && !current.isRemoved() && npc.distanceToSqr(current) < PURSUE_RANGE && npc.hasLineOfSight(current)) {
			remember(current);
		}
		LivingEntity known = nearestKnownThreat();
		if (known != null && known != current && npc.distanceToSqr(known) < PURSUE_RANGE) {
			npc.setTarget(known); //the nearest remembered threat is near: keep away from it
		}
		boolean threatNear = known != null && npc.distanceToSqr(known) < PURSUE_RANGE;
		if (!threatNear && refugeActive()) {
			ranFrom.removeIf(t -> !t.isAlive() || t.isRemoved());
			if (ranFrom.stream().anyMatch(t -> t.distanceToSqr(refuge.getX() + 0.5D, refuge.getY(), refuge.getZ() + 0.5D) < DANGER_RANGE_SQ)
					|| threatNearPlace(refuge.getX() + 0.5D, refuge.getY(), refuge.getZ() + 0.5D)) {
				//the threat it ran from is still at the refuge: wait here until it leaves or the refuge runs out
				npc.removeAITask(TASK_FLEE);
				decide("wait away from the town hall");
				npc.getNavigation().stop();
				return;
			}
			//at (or on the way to) the town hall with the threat out of reach: go there and wait, no flee flag
			npc.removeAITask(TASK_FLEE);
			double toRefuge = npc.getDistanceSq(refuge);
			if (toRefuge > MIN_RANGE) {
				decide("return to the town hall");
				goTo(refuge, toRefuge);
			} else {
				decide("hold the town hall");
				npc.getNavigation().stop();
			}
			return;
		}
		if (npc.getTarget() == null || npc.getTarget().isRemoved()) {
			npc.setTarget(null);
			stayOutOfSightTimer = 0;
			return;
		}
		npc.addAITask(TASK_FLEE);
		remember(npc.getTarget());

		/*
		 * Where to go: home; the town hall when there is no
		 * home, the threat is at the home or the home cannot be reached; a spot away from the threat when the town hall
		 * is no refuge either. A place with a remembered threat within 10 blocks is no place to go to. Outrunning a
		 * monster that chases the NPC is not tried: no faster running and no path searches beyond these.
		 */
		BlockPos home = npc.hasRestriction() ? npc.getRestrictCenter() : null;
		if (home != null && npc.getDistanceSqFromHome() < MIN_RANGE && !npc.nearbyHostiles.isEmpty()) {
			homeCompromised = true;
			npc.addAITask(TASK_ALARM);
		}
		BlockPos pos = null;
		if (home != null && !homeCompromised && usable(home)) {
			pos = home;
		} else {
			BlockPos hall = npc.getTownHallPosition().orElse(null);
			if (hall != null && usable(hall)) {
				pos = hall;
				if (home != null) {
					refuge = hall; //the town hall is the refuge until REFUGE_TICKS after the threat was last near
					refugeUntil = npc.tickCount + REFUGE_TICKS;
				}
			}
		}
		if (pos != null && npc.getDistanceSq(pos) > MIN_RANGE) {
			if (tracing()) decide("run to " + (pos.equals(home) ? "home" : "the town hall") + " " + pos.toShortString());
			goTo(pos, npc.getDistanceSq(pos));
			net.minecraft.world.level.pathfinder.Path path = npc.getNavigation().getPath();
			//no path, or one that ends short of the place: it cannot be reached for now. A path to the town hall ends
			//next to its block (the block itself is solid), which counts as reaching it; canReach() alone said no, and
			//the NPC ran away instead of going to its hall
			if ((npc.getNavigation().isDone() && path == null) || (path != null && !path.canReach() && (path.getEndNode() == null || path.getEndNode().asBlockPos().distManhattan(pos) > 2))) {
				unreachable.put(pos, npc.tickCount + SPOT_REPICK);
				if (tracing()) trace("cannot reach " + pos.toShortString());
			}
		} else if (pos == null) {
			runAway();
			if (tracing()) decide(fleeVector == null ? "run away: no spot found" : String.format("run away to %.0f %.0f %.0f", fleeVector.x, fleeVector.y, fleeVector.z));
		} else {
			if (tracing()) decide("at " + (pos.equals(home) ? "home" : "the town hall"));
			fleeVector = null;
			npc.getNavigation().stop();
		}

		if (stayOutOfSightTimer > 0) {
			stayOutOfSightTimer--;
		} else {
			announceDistress();
		}
	}

	/* places that could not be reached, until the tick they are tried again */
	private final java.util.Map<BlockPos, Integer> unreachable = new java.util.HashMap<>();

	/* a place to run to: no remembered threat near it, and not found unreachable in the last SPOT_REPICK ticks */
	private boolean usable(BlockPos place) {
		Integer until = unreachable.get(place);
		if (until != null) {
			if (npc.tickCount < until) {
				return false;
			}
			unreachable.remove(place);
		}
		return !threatNearPlace(place.getX() + 0.5D, place.getY(), place.getZ() + 0.5D);
	}

	/*
	 * moves to a place; when the place differs from the last one, the path the NPC was on is dropped at once: it walked
	 * on along its old path (often to the town hall or home, where the threat is) until the retry delay ran out
	 */
	@Nullable
	private BlockPos lastGoal;

	private void goTo(BlockPos pos, double distSq) {
		if (!pos.equals(lastGoal)) {
			lastGoal = pos;
			npc.getNavigation().stop();
			moveRetryDelay = 0;
		}
		moveToPosition(pos, distSq);
	}

	/*
	 * vanilla's random position search keeps a mob inside its home radius; at home that leaves no spot away
	 * from the threat, so the home radius is lifted for the search only (the home itself is not changed)
	 */
	private Vec3 posAwayIgnoringHome(Vec3 threatPos) {
		if (spotOverrideForTest != null) {
			Vec3 forced = spotOverrideForTest.apply(npc, threatPos);
			if (forced != null) {
				return forced;
			}
		}
		if (!npc.hasRestriction()) {
			return DefaultRandomPos.getPosAway(npc, MAX_FLEE_RANGE, HEIGHT_CHECK, threatPos);
		}
		BlockPos home = npc.getRestrictCenter();
		int radius = (int) npc.getRestrictRadius();
		npc.clearRestriction();
		try {
			return DefaultRandomPos.getPosAway(npc, MAX_FLEE_RANGE, HEIGHT_CHECK, threatPos);
		}
		finally {
			npc.restrictTo(home, radius);
		}
	}

	/* a run-away spot is picked again at most this often (the slow timer); each pick costs one or two path searches */
	static final int SPOT_REPICK = 40;
	private static final double MIN_SPOT_DISTANCE_SQ = 4 * 4;
	private int spotPickedAt = -SPOT_REPICK;

	/*
	 * Home and town hall are no refuge: one spot away from the threat, and wait there. A new spot is picked only on the
	 * slow timer, and only when the spot cannot be reached or a remembered threat has come within 10 blocks of it.
	 */
	private void runAway() {
		LivingEntity threat = npc.getTarget();
		if (threat == null) {
			return;
		}
		if (refugeActive()) {
			ranFrom.add(threat); //running from a threat during a refuge; it is not walked back into while it stays there
		}
		boolean timerDone = npc.tickCount - spotPickedAt >= SPOT_REPICK;
		if (fleeVector != null) {
			double toSpot = npc.distanceToSqr(fleeVector.x, fleeVector.y, fleeVector.z);
			//at the spot: within 1.5 blocks, or the path ended within 3 (it used to count 3 blocks short as arrived,
			//and the NPC waited 3 blocks nearer to the threat than the spot)
			boolean arrived = toSpot <= 2.25D || (toSpot <= MIN_RANGE && npc.getNavigation().isDone());
			boolean stuck = !arrived && npc.getNavigation().isDone();
			boolean safe = spotSafe(fleeVector);
			if ((stuck || !safe) && timerDone) {
				if (tracing()) trace(String.format("spot %.0f %.0f %.0f %s: picking another", fleeVector.x, fleeVector.y, fleeVector.z, stuck ? "cannot be reached" : "has a threat near it"));
				fleeVector = null;
			} else if (!safe) {
				npc.getNavigation().stop(); //a threat came near the spot: not towards it; a new one on the slow timer
				return;
			} else if (arrived) {
				npc.getNavigation().stop(); //wait here
				return;
			} else {
				if (!stuck) {
					moveToPosition(fleeVector.x, fleeVector.y, fleeVector.z, toSpot);
				}
				return;
			}
		}
		if (npc.distanceToSqr(threat) >= PURSUE_RANGE) {
			if (refugeActive()) {
				ranFrom.add(threat); //remembered, so the NPC does not walk back into it
			}
			npc.setTarget(null); //far enough: stop running
			return;
		}
		if (!timerDone) {
			return; //no spot found at the last pick: try again on the slow timer
		}
		spotPickedAt = npc.tickCount;
		Vec3 threatPos = dangerPoint(threat);
		Vec3 spot = posAwayIgnoringHome(threatPos);
		//a spot a step or two away is no escape (seen between two zombies: one short step after another)
		if (spot != null && spotSafe(spot) && awayFromAll(spot) && npc.distanceToSqr(spot) >= MIN_SPOT_DISTANCE_SQ) {
			fleeVector = spot;
			if (goToNewSpot()) {
				return;
			}
		}
		//vanilla's random search picks random heights and often finds nothing reachable: the first spot with room to
		//stand straight away from the threat (block checks only), one more path search
		fleeVector = directSpotAway(threatPos);
		if (fleeVector != null && !goToNewSpot()) {
			if (tracing()) trace(String.format("spot %.0f %.0f %.0f cannot be reached", fleeVector.x, fleeVector.y, fleeVector.z));
			fleeVector = null;
		}
	}

	/* goes to the new run-away spot, dropping the old path at once; true when the path reaches it */
	private boolean goToNewSpot() {
		npc.getNavigation().stop();
		moveRetryDelay = 0;
		lastGoal = null;
		moveToPosition(fleeVector.x, fleeVector.y, fleeVector.z, npc.distanceToSqr(fleeVector.x, fleeVector.y, fleeVector.z));
		net.minecraft.world.level.pathfinder.Path p = npc.getNavigation().getPath();
		if (tracing()) trace(String.format("new spot %.0f %.0f %.0f: path %s", fleeVector.x, fleeVector.y, fleeVector.z, p == null ? "none" : p.getNodeCount() + " nodes to " + p.getTarget().toShortString() + (p.canReach() ? "" : " (partial)")));
		return p != null && p.canReach();
	}

	/*
	 * the straight line from the threat through the NPC, then 45 and 90 degrees either side, 12, 8, 6 and 4 blocks
	 * out: the first spot with room to stand (feet and head free, solid below, within 3 blocks up or down) and no
	 * remembered threat near it. Block checks only; whether it can be reached is found by the one path search after.
	 */
	@Nullable
	private Vec3 directSpotAway(Vec3 threatPos) {
		Vec3 away = new Vec3(npc.getX() - threatPos.x, 0, npc.getZ() - threatPos.z);
		if (away.lengthSqr() < 1.0E-4) {
			away = new Vec3(1, 0, 0);
		}
		away = away.normalize();
		for (double angle : new double[] {0, 45, -45, 90, -90}) {
			Vec3 dir = away.yRot((float) Math.toRadians(angle));
			for (int dist : new int[] {12, 8, 6, 4}) {
				BlockPos column = BlockPos.containing(npc.getX() + dir.x * dist, npc.getY(), npc.getZ() + dir.z * dist);
				for (int dy = 3; dy >= -3; dy--) {
					BlockPos feet = column.above(dy);
					if (npc.level().getBlockState(feet).isAir() && npc.level().getBlockState(feet.above()).isAir()
							&& npc.level().getBlockState(feet.below()).isFaceSturdy(npc.level(), feet.below(), net.minecraft.core.Direction.UP)) {
						if (spotSafe(Vec3.atBottomCenterOf(feet)) && awayFromAll(Vec3.atBottomCenterOf(feet))) {
							return Vec3.atBottomCenterOf(feet);
						}
						break; //next to or towards a remembered threat
					}
				}
			}
		}
		return null;
	}

	@Override
	public void stop() {
		if (refuge != null || !lastDecision.isEmpty()) {
			trace("flee goal stopped (refuge cleared)");
		}
		lastDecision = "";
		refugeWasActive = false;
		fleeVector = null;
		npc.getNavigation().stop();
		npc.setTarget(null);
		npc.removeAITask(TASK_GO_HOME + TASK_FLEE + TASK_ALARM);
		homeCompromised = false;
		refuge = null; //a command (follow) that interrupts the flee ends the refuge too
		ranFrom.clear();
		knownThreats.clear();
		avoidedPlaces.clear();
		unreachable.clear();
		lastGoal = null;
	}

	private void announceDistress() {
		for (NpcCombat soldier : nearbySoldiers) {
			soldier.respondToDistress(npc);
		}
	}
}
