package net.shadowmage.ancientwarfare.npc.gamedata;

/*
 * Why a capital hall did not make a recruit, in the order the server checks (CapitalRecruit.check); NONE: made.
 * The quote carries the name; the screen maps each value to a line.
 */
public enum RecruitRefusal {
	NONE, OFF, NOT_CAPITAL, UNCLAIMED, NO_UNIT, WRONG_UNIT, SIDE, FAR, POP, ITEMS
}
