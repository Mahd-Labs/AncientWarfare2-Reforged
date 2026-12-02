package net.shadowmage.ancientwarfare.core.compat.ftbteams;

import dev.ftb.mods.ftbteams.api.FTBTeamsAPI;
import dev.ftb.mods.ftbteams.api.Team;

import javax.annotation.Nullable;
import java.util.UUID;

/* the lookup through FTB Teams' API; only loaded when FTB Teams is installed */
class FtbTeamsApiLookup implements FtbTeamsTeamViewer.Lookup {
	@Override
	public boolean ready() {
		FTBTeamsAPI.API api = FTBTeamsAPI.api();
		return api != null && api.isManagerLoaded();
	}

	@Override
	public boolean sameTeam(UUID player1, UUID player2) {
		return FTBTeamsAPI.api().getManager().arePlayersInSameTeam(player1, player2);
	}

	@Override
	public boolean alliesWith(UUID player1, UUID player2) {
		return FTBTeamsAPI.api().getManager().getTeamForPlayerID(player1)
				.map(team -> FtbTeamsTeamViewer.isAllyRank(team.getRankForPlayer(player2).getSerializedName()))
				.orElse(false);
	}

	@Override
	public java.util.Set<UUID> partyMembers(UUID player) {
		return FTBTeamsAPI.api().getManager().getTeamForPlayerID(player).filter(Team::isPartyTeam)
				.map(team -> (java.util.Set<UUID>) new java.util.HashSet<>(team.getMembers())).orElse(java.util.Set.of());
	}

	@Nullable
	@Override
	public UUID partyId(UUID player) {
		return FTBTeamsAPI.api().getManager().getTeamForPlayerID(player).filter(Team::isPartyTeam).map(Team::getId).orElse(null);
	}
}
