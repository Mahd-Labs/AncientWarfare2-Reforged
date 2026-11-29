package net.shadowmage.ancientwarfare.automation.tile.worksite;

/*
 * Why a worksite is (for example a crop farm blocked by an FTB Chunks claim)
 * or is not working, one plain line on its screen. Set where TileWorksiteBase.update and the worksites already decide;
 * no extra scans. Saved nowhere: a reloaded worksite works it out again within a few ticks.
 */
public enum WorksiteStatus {
	NONE(false),
	WORKING(false),
	NOTHING_TO_DO(false),
	REDSTONE(false),
	NO_POWER(true),
	REFUSED(true),
	NO_PLANTABLES(true),
	OUTPUT_FULL(true),
	NO_WATER(false),
	FINISHED(false),
	/* another mod's block, animal or loot threw; the worksite skips it and works on (low priority) */
	SKIPPING_FOREIGN(true),
	/* the catch-all in TileWorksiteBase.update fired; the worksite rests 1 min, doubling up to 5 min if it fails again */
	RESTING_AFTER_ERROR(true),
	/* workers are near or assigned, but none holds the tool this site needs (appended: the status is synced by ordinal) */
	NO_TOOL(true),
	/* a worker gave this site up as unreachable for a while (appended: synced by ordinal) */
	WORKER_CANT_REACH(true);

	private final boolean hasTooltip;

	WorksiteStatus(boolean hasTooltip) {
		this.hasTooltip = hasTooltip;
	}

	public String getTranslationKey() {
		return "guistrings.automation.status." + name().toLowerCase(java.util.Locale.ROOT);
	}

	public String getTooltipKey() {
		return hasTooltip ? getTranslationKey() + ".tooltip" : null;
	}

	public static WorksiteStatus byOrdinal(int ordinal) {
		return ordinal >= 0 && ordinal < values().length ? values()[ordinal] : NONE;
	}
}
