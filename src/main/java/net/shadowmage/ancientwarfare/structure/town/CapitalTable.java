package net.shadowmage.ancientwarfare.structure.town;

import net.minecraft.core.BlockPos;

import java.util.List;
import java.util.Optional;

/*
 * The faction capitals: one row per walled town. piece and spot say where the capital hall stands (the spot in the
 * piece's own coordinates); faction is the faction NPCs' name for the leader check and the conquest record (a second
 * faction where the leader of the hall's piece belongs to another one); path is the tier path the capital opens (read
 * by nothing yet); titleKey ends the title's lang key guistrings.capital.title.<titleKey>.
 */
public final class CapitalTable {
	private CapitalTable() {}

	public record Row(String town, String piece, BlockPos spot, String faction, String extraFaction, String path, String titleKey) {
		/* this NPC faction counts as the town's leader faction */
		public boolean leaderFaction(String npcFaction) {
			return npcFaction != null && (npcFaction.equals(faction) || (!extraFaction.isEmpty() && npcFaction.equals(extraFaction)));
		}
	}

	public static final List<Row> ROWS = List.of(
			new Row("EmpireWalledCity", "EmpireCityGenGovernorsHall", new BlockPos(19, 14, 10), "empire", "", "knight", "empire"),
			new Row("NorskaWalledTown", "NorskaTownGenBloodJarlsHouse", new BlockPos(8, 7, 5), "norska", "", "warband", "norska"),
			new Row("NoggWalledTown", "NoggTownGenUnseenUniversity", new BlockPos(14, 13, 25), "nogg", "wizardly", "wizard", "nogg"),
			new Row("SarkonidWalledTown", "SarkonidTownGenTownHall", new BlockPos(13, 10, 18), "sarkonid", "", "sapper", "sarkonid"),
			new Row("UndeadWalledGraveyard", "UndeadCemetaryCatacombsMain", new BlockPos(15, 5, 25), "undead", "", "", "undead"));

	/* the row of a town (template name), if the town is a capital */
	public static Optional<Row> row(String town) {
		for (Row r : ROWS) {
			if (r.town().equals(town)) {
				return Optional.of(r);
			}
		}
		return Optional.empty();
	}

	/* the tier paths this player's capitals open, from the capital keys the player holds (nothing reads them yet) */
	public static List<String> pathsOf(net.minecraft.world.level.Level level, java.util.UUID player) {
		List<String> ret = new java.util.ArrayList<>();
		for (net.shadowmage.ancientwarfare.npc.gamedata.PopulationData.Claim c : net.shadowmage.ancientwarfare.npc.gamedata.PopulationData.get(level).claims(player)) {
			if (c.key().startsWith(net.shadowmage.ancientwarfare.npc.gamedata.PopulationCap.CAPITAL_PREFIX)) {
				row(c.name()).map(Row::path).filter(p -> !p.isEmpty()).ifPresent(ret::add);
			}
		}
		return ret;
	}
}
