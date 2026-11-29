package net.shadowmage.ancientwarfare.npc.gamedata;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.shadowmage.ancientwarfare.core.util.NBTHelper;
import net.shadowmage.ancientwarfare.npc.faction.FactionEntry;
import net.shadowmage.ancientwarfare.npc.faction.PlayerFactionEntry;
import net.shadowmage.ancientwarfare.npc.registry.FactionRegistry;

import java.util.HashSet;
import java.util.Set;

public class Team {
	private final ResourceLocation teamName;
	private Set<String> playerMembers = new HashSet<>();

	public FactionEntry getFactionStandings() {
		return factionStandings;
	}

	public void setFactionStandings(FactionEntry factionStandings) {
		this.factionStandings = factionStandings;
	}

	private FactionEntry factionStandings = new FactionEntry();

	public Team(ResourceLocation teamName) {
		this.teamName = teamName;
	}

	public void addMember(String playerName) {
		if (!playerMembers.contains(playerName)) {
			playerMembers.add(playerName);
		}
	}

	/*
	 * A player without a faction entry (it never logged in on this world: a fake player, or the owner of an NPC placed
	 * from elsewhere) joins as a member but changes no standing: the team keeps what it has (a new team the factions'
	 * default standings), and no entry is made for it.
	 */
	public void updateFactionStandings(FactionData factionData, String playerName) {
		PlayerFactionEntry playerEntry = factionData.getEntryFor(playerName);
		if (playerEntry == null) {
			return;
		}
		for (String factionName : FactionRegistry.getFactionNames()) {
			updateFactionStanding(factionName, playerEntry, factionData);
		}
	}

	private void updateFactionStanding(String factionName, PlayerFactionEntry playerEntry, FactionData factionData) {
		int newPlayerStanding = playerEntry.getStandingFor(factionName);
		int newTeamStanding;
		if (playerMembers.size() == 1) {
			newTeamStanding = newPlayerStanding;
		} else {
			int currentTeamStanding = factionStandings.getStandingFor(factionName);
			newTeamStanding = (currentTeamStanding * (playerMembers.size() - 1) + newPlayerStanding) / playerMembers.size();
			updateMembersStanding(factionName, factionData, newTeamStanding - currentTeamStanding, playerEntry.playerName);
		}
		factionStandings.setStandingFor(factionName, newTeamStanding);
	}

	private void updateMembersStanding(String factionName, FactionData factionData, int teamStandingChange, String playerToExclude) {
		for (String playerName : playerMembers) {
			PlayerFactionEntry entry = factionData.getEntryFor(playerName);
			if (!playerName.equals(playerToExclude) && entry != null) { //a member without an entry has no standing to move
				int currentPlayerStanding = entry.getStandingFor(factionName);
				factionData.setStandingFor(playerName, factionName, currentPlayerStanding + (teamStandingChange / playerMembers.size()));
			}
		}
	}

	public void removeMember(String playerName) {
		playerMembers.remove(playerName);
	}

	public boolean isMember(String playerName) {
		return playerMembers.contains(playerName);
	}

	public int getFactionStanding(String factionName) {
		return factionStandings.getStandingFor(factionName);
	}

	public ResourceLocation getName() {
		return teamName;
	}

	public void adjustStandingFor(Level world, FactionData factionData, String factionName, int standingChange, String playerToExclude) {
		factionStandings.adjustStandingFor(factionName, standingChange);
		if (playerMembers.size() > 1) {
			int individualMemberSplit = standingChange / playerMembers.size();
			playerMembers.forEach(playerName -> {
				if (!playerName.equals(playerToExclude)) {
					factionData.adjustStandingFor(world, playerName, factionName, individualMemberSplit);
				}
			});
		}
	}

	public CompoundTag serializeNBT() {
		CompoundTag ret = new CompoundTag();

		ret.putString("teamName", teamName.toString());
		ret.put("playerMembers", NBTHelper.getNBTStringList(playerMembers));
		ret.put("factionStandings", factionStandings.writeToNBT(new CompoundTag()));

		return ret;
	}

	public static Team deserializeNBT(CompoundTag nbt) {
		ResourceLocation teamName = java.util.Objects.requireNonNullElse(net.shadowmage.ancientwarfare.core.util.RegistryTools.parseOrNull(nbt.getString("teamName")), ResourceLocation.fromNamespaceAndPath("minecraft", nbt.getString("teamName").toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z0-9_./-]", "_")));
		Team team = new Team(teamName);
		team.playerMembers = NBTHelper.getStringSet(nbt.getList("playerMembers", Tag.TAG_STRING));
		team.factionStandings = new FactionEntry(nbt.getCompound("factionStandings"));
		return team;
	}

	public Set<String> getMembers() {
		return playerMembers;
	}

	public void setFactionStanding(String factionName, int standing) {
		factionStandings.setStandingFor(factionName, standing);
	}
}
