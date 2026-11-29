package net.shadowmage.ancientwarfare.core.compat.ftbteams;

import net.shadowmage.ancientwarfare.core.compat.ICompat;
import net.shadowmage.ancientwarfare.core.owner.TeamViewerRegistry;

/* optional: with FTB Teams installed its parties and mutual allies count as AW2 teams and friends */
public class FtbTeamsCompat implements ICompat {
	@Override
	public String getModId() {
		return "ftbteams";
	}

	@Override
	public void init() {
		TeamViewerRegistry.registerTeamViewer(new FtbTeamsTeamViewer(new FtbTeamsApiLookup()));
	}
}
