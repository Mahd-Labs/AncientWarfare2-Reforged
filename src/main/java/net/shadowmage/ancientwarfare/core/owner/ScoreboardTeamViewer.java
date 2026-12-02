package net.shadowmage.ancientwarfare.core.owner;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Team;

import javax.annotation.Nullable;
import java.util.Collections;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

public class ScoreboardTeamViewer implements ITeamViewer {
	@Override
	public boolean areTeamMates(Level world, UUID player1, UUID player2, String playerName1, String playerName2) {
		return player1.equals(player2) || isSameTeam(world, playerName1, playerName2);
	}

	@Override
	public boolean areFriendly(Level world, UUID player1, @Nullable UUID player2, String playerName1, String playerName2) {
		return playerName1.equals(playerName2) || player1.equals(player2) || isSameTeam(world, playerName1, playerName2);
	}

	@Override
	public Set<ResourceLocation> getPlayerTeamNames(Level world, UUID playerId, String playerName) {
		PlayerTeam team = world.getScoreboard().getPlayersTeam(playerName);
		if (team == null) {
			return Collections.emptySet();
		}
		//1.12 ResourceLocation lower cased its input; names that still are no valid resource location are skipped
		ResourceLocation teamName = ResourceLocation.tryParse(team.getName().toLowerCase(Locale.ROOT));
		if (teamName == null) {
			//1.12 accepted any team name; characters a resource location cannot hold become '_'
			teamName = ResourceLocation.tryParse(team.getName().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_./-]", "_"));
		}
		return teamName == null ? Collections.emptySet() : Collections.singleton(teamName);
	}

	/*
	 * The members of the player's vanilla team, by name (offline members included: teams are saved with the world). A
	 * name becomes an id through the online players, then NeoForge's UsernameCache (every player that ever joined this
	 * server; never a web lookup). A name neither knows never played here: skipped. Allied teams are not members.
	 */
	@Override
	public Set<UUID> getTeamMembers(Level world, UUID player, String playerName) {
		PlayerTeam team = world.getScoreboard().getPlayersTeam(playerName);
		if (team == null || world.getServer() == null) {
			return Collections.emptySet();
		}
		Set<UUID> ret = new java.util.LinkedHashSet<>();
		ret.add(player);
		java.util.Map<String, UUID> known = null;
		for (String name : team.getPlayers()) {
			net.minecraft.server.level.ServerPlayer online = world.getServer().getPlayerList().getPlayerByName(name);
			if (online != null) {
				ret.add(online.getUUID());
				continue;
			}
			if (known == null) {
				known = new java.util.HashMap<>();
				for (java.util.Map.Entry<UUID, String> e : net.neoforged.neoforge.common.UsernameCache.getMap().entrySet()) {
					known.put(e.getValue().toLowerCase(Locale.ROOT), e.getKey());
				}
			}
			UUID id = known.get(name.toLowerCase(Locale.ROOT));
			if (id != null) {
				ret.add(id);
			}
		}
		return ret;
	}

	@Override
	public String getName() {
		return "minecraft";
	}

	private boolean isSameTeam(Level world, String playerName1, String playerName2) {
		Team team = world.getScoreboard().getPlayersTeam(playerName1);
		return team != null && team.isAlliedTo(world.getScoreboard().getPlayersTeam(playerName2));
	}
}
