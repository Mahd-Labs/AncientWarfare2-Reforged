package net.shadowmage.ancientwarfare.core.owner;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;

import javax.annotation.Nullable;
import java.util.Set;
import java.util.UUID;

public interface ITeamViewer {
	boolean areTeamMates(Level world, UUID player1, UUID player2, String playerName1, String playerName2);

	boolean areFriendly(Level world, UUID player1, @Nullable UUID player2, String playerName1, String playerName2);

	Set<ResourceLocation> getPlayerTeamNames(Level world, UUID playerId, String playerName);

	/* every member of the player's team(s) in this viewer, the player included; empty when in none. Server side only. */
	default Set<UUID> getTeamMembers(Level world, UUID player, String playerName) {
		return Set.of();
	}

	default boolean needsRegularMembershipRecheck() {
		return true;
	}

	String getName();
}
