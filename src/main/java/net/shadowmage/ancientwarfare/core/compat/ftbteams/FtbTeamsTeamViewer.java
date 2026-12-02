package net.shadowmage.ancientwarfare.core.compat.ftbteams;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.shadowmage.ancientwarfare.core.owner.ITeamViewer;

import javax.annotation.Nullable;
import java.util.Collections;
import java.util.Set;
import java.util.UUID;

/*
 * FTB Teams parties as AW2 teams. Members of the same party are teammates: they command each other's NPCs and use
 * each other's port and armoury. Mutual allies (each one's team lists the other as ally or better) are friends:
 * NPCs leave them alone and they open each other's screens, but they get no command rights. A one-way alliance or a
 * pending invite counts for nothing.
 * This class holds no FTB type; the lookup that asks FTB Teams is loaded only when FTB Teams is installed.
 */
public class FtbTeamsTeamViewer implements ITeamViewer {
	private static final UUID NO_ID = new UUID(0, 0);

	/* what the viewer needs of FTB Teams; tests give a stub */
	public interface Lookup {
		/* false while the server's team manager is not loaded (and always on a client) */
		boolean ready();

		boolean sameTeam(UUID player1, UUID player2);

		/* player1's team gives player2 a rank that counts as allied (see isAllyRank) */
		boolean alliesWith(UUID player1, UUID player2);

		/* the id of the player's party, null when the player is in none */
		@Nullable
		UUID partyId(UUID player);

		/* every member of the player's party (offline ones too), the player included; empty when in none */
		default Set<UUID> partyMembers(UUID player) {
			return Set.of();
		}
	}

	private final Lookup lookup;

	public FtbTeamsTeamViewer(Lookup lookup) {
		this.lookup = lookup;
	}

	/*
	 * FTB Teams rank names that count as an alliance. "invited" is above "ally" in FTB Teams' order, but every outsider
	 * of a free-to-join party is invited, so it does not count.
	 */
	public static boolean isAllyRank(String rankName) {
		return switch (rankName) {
			case "ally", "member", "officer", "owner" -> true;
			default -> false;
		};
	}

	private boolean usable(@Nullable UUID player1, @Nullable UUID player2) {
		//an owner saved while its player was offline has the zero id; FTB Teams knows players by id only
		return player1 != null && player2 != null && !NO_ID.equals(player1) && !NO_ID.equals(player2) && lookup.ready();
	}

	@Override
	public boolean areTeamMates(Level world, UUID player1, UUID player2, String playerName1, String playerName2) {
		return usable(player1, player2) && lookup.sameTeam(player1, player2);
	}

	@Override
	public boolean areFriendly(Level world, UUID player1, @Nullable UUID player2, String playerName1, String playerName2) {
		if (!usable(player1, player2)) {
			return false;
		}
		return lookup.sameTeam(player1, player2) || (lookup.alliesWith(player1, player2) && lookup.alliesWith(player2, player1));
	}

	/* a party shares its faction standings, as FTB parties did in 1.12 */
	@Override
	public Set<ResourceLocation> getPlayerTeamNames(Level world, UUID playerId, String playerName) {
		if (playerId == null || NO_ID.equals(playerId) || !lookup.ready()) {
			return Collections.emptySet();
		}
		UUID party = lookup.partyId(playerId);
		return party == null ? Collections.emptySet() : Collections.singleton(ResourceLocation.fromNamespaceAndPath("ftbteams", party.toString()));
	}

	/* the party's members; allies are not members */
	@Override
	public Set<UUID> getTeamMembers(Level world, UUID player, String playerName) {
		if (player == null || NO_ID.equals(player) || !lookup.ready()) {
			return Collections.emptySet();
		}
		return lookup.partyMembers(player);
	}

	/* parties change without an event to us; standings look again regularly */
	@Override
	public boolean needsRegularMembershipRecheck() {
		return true;
	}

	@Override
	public String getName() {
		return "ftbteams";
	}
}
