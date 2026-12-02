package net.shadowmage.ancientwarfare.npc.recruit;

/*
 * A combat NPC's ability counters. None of them is saved: a loaded NPC starts ready, with no charge running.
 */
public final class RecruitAbilityState {
	/* ticks until the ability may fire again; counted down every server tick */
	public int cooldown;
	/* game time of the goal's next check (it checks every 10 ticks) */
	public long nextCheck;
	/* ticks left of a running Charge; its first hit gets the bonus while chargeHitPending */
	public int chargeTicks;
	public boolean chargeHitPending;
}
