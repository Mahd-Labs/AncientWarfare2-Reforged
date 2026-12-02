package net.shadowmage.ancientwarfare.core.owner;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;

import javax.annotation.Nullable;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

public class TeamViewerRegistry {
	private TeamViewerRegistry() {}

	private static final Set<ITeamViewer> teamViewers = new HashSet<>();

	static {
		teamViewers.add(new ScoreboardTeamViewer());
	}

	public static void registerTeamViewer(ITeamViewer teamViewer) {
		teamViewers.add(teamViewer);
	}

	/* for tests that register a stub viewer for a while */
	public static void unregisterTeamViewer(ITeamViewer teamViewer) {
		teamViewers.remove(teamViewer);
	}

	public static boolean areTeamMates(Level world, UUID player1, UUID player2, String playerName1, String playerName2) {
		for (ITeamViewer teamViewer : teamViewers) {
			if (teamViewer.areTeamMates(world, player1, player2, playerName1, playerName2)) {
				return true;
			}
		}
		return false;
	}

	/* the members of the player's teams over all viewers (allies and friends are not members), the player included */
	public static Set<UUID> getTeamMembers(Level world, UUID player, String playerName) {
		Set<UUID> ret = new java.util.LinkedHashSet<>();
		ret.add(player);
		for (ITeamViewer teamViewer : teamViewers) {
			ret.addAll(teamViewer.getTeamMembers(world, player, playerName));
		}
		return ret;
	}

	public static boolean areFriendly(Level world, UUID player1, @Nullable UUID player2, String playerName1, String playerName2) {
		for (ITeamViewer teamViewer : teamViewers) {
			if (teamViewer.areFriendly(world, player1, player2, playerName1, playerName2)) {
				return true;
			}
		}
		return false;
	}

	public static Set<ResourceLocation> getPlayerTeamNames(Level world, UUID playerUUID, String playerName) {
		Set<ResourceLocation> ret = new HashSet<>();
		teamViewers.forEach(v -> ret.addAll(v.getPlayerTeamNames(world, playerUUID, playerName)));

		return ret;
	}

	public static Set<String> getRegularlyCheckedViewerNames() {
		Set<String> ret = new HashSet<>();
		for (ITeamViewer teamViewer : teamViewers) {
			if (teamViewer.needsRegularMembershipRecheck()) {
				ret.add(teamViewer.getName());
			}
		}
		return ret;
	}

	public static Set<ResourceLocation> getRegularlyCheckedPlayerTeamNames(Level world, UUID playerUUID, String playerName) {
		Set<ResourceLocation> ret = new HashSet<>();
		for (ITeamViewer teamViewer : teamViewers) {
			if (teamViewer.needsRegularMembershipRecheck()) {
				ret.addAll(teamViewer.getPlayerTeamNames(world, playerUUID, playerName));
			}
		}
		return ret;
	}
}
