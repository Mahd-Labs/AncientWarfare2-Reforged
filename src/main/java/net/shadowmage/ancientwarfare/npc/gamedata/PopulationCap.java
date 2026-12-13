package net.shadowmage.ancientwarfare.npc.gamedata;

import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.shadowmage.ancientwarfare.core.owner.TeamViewerRegistry;
import net.shadowmage.ancientwarfare.npc.AncientWarfareNPC;
import net.shadowmage.ancientwarfare.npc.config.AWNPCStatics;
import net.shadowmage.ancientwarfare.npc.entity.NpcBase;
import net.shadowmage.ancientwarfare.npc.entity.NpcPlayerOwned;
import net.shadowmage.ancientwarfare.npc.xmod.NpcXmod;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/*
 * The population cap: how many owned NPCs a player may have before placing a new one is refused. 50 + 50 per
 * conquest, up to 1000 (config section "population"); without structure generation, or with conquest switched off,
 * a fixed cap from the config. Over the cap nothing is removed; only a survival player's spawner placement is refused.
 */
public final class PopulationCap {
	private PopulationCap() {}

	/* the parsed worth lists (conquest_value_steps / conquest_value_worth), same length, steps rising */
	private static int[] steps = {50, 100, 200};
	private static int[] worths = {1, 2, 3};

	/* conquest counts only with conquest on and structures or towns generating */
	public static boolean conquestAvailable() {
		return AWNPCStatics.conquestEnabled && NpcXmod.structure().structureGenerationOn();
	}

	/* the player's conquests: the weighted claims plus what an operator granted */
	public static int conquests(Level level, UUID player) {
		return PopulationData.get(level).conquests(player);
	}

	/*
	 * Server, after a successful flag claim: records the conquest of this structure entry (key) for the claimer and every
	 * member of the claimer's teams (TeamViewerRegistry.getTeamMembers: vanilla team, FTB party; allies and friends are
	 * not members), online or not, in any dimension, each once per key, worth worthOf(value). Online members are told
	 * at once; offline ones when they next log in (announceAway). A structure entry someone already holds counts for
	 * nobody again. Nothing is recorded (and nothing said) when conquest is not available. Returns the ids credited.
	 */
	public static List<UUID> recordClaim(ServerPlayer claimer, String key, int value, String name, String faction, AABB box) {
		return recordClaim(claimer, key, value, name, faction, box, true);
	}

	/* as above; withTeam false records for the claimer alone (a creative claim of a capital that is not clear) */
	public static List<UUID> recordClaim(ServerPlayer claimer, String key, int value, String name, String faction, AABB box, boolean withTeam) {
		List<UUID> credited = new ArrayList<>();
		if (!conquestAvailable()) {
			return credited;
		}
		int worth = worthOf(value);
		if (worth <= 0) {
			claimer.sendSystemMessage(Component.translatable("guistrings.npc.pop.too_small"));
			return credited;
		}
		return recordClaimWorth(claimer, key, worth, name, faction, withTeam);
	}

	/*
	 * The record itself, for a worth already decided (a flag claim's worthOf(value), or a capital's bonus): the claimer
	 * and the team members each once per key, or "counted" / "taken" when someone already holds the key. Nothing is
	 * recorded when conquest is not available.
	 */
	public static List<UUID> recordClaimWorth(ServerPlayer claimer, String key, int worth, String name, String faction) {
		return recordClaimWorth(claimer, key, worth, name, faction, true);
	}

	public static List<UUID> recordClaimWorth(ServerPlayer claimer, String key, int worth, String name, String faction, boolean withTeam) {
		List<UUID> credited = new ArrayList<>();
		if (!conquestAvailable() || worth <= 0) {
			return credited;
		}
		Set<UUID> creditList = new LinkedHashSet<>();
		creditList.add(claimer.getUUID());
		if (withTeam) {
			creditList.addAll(TeamViewerRegistry.getTeamMembers(claimer.level(), claimer.getUUID(), claimer.getGameProfile().getName()));
		}
		PopulationData data = PopulationData.get(claimer.level());
		if (data.anyHolds(key)) {
			//conquered before (another flag of the same entry): it counts again for nobody; who holds it hears so
			for (UUID id : creditList) {
				ServerPlayer p = online(claimer, id);
				if (p != null) {
					p.sendSystemMessage(Component.translatable(data.hasClaim(id, key) ? "guistrings.npc.pop.counted" : "guistrings.npc.pop.taken"));
				}
			}
			return credited;
		}
		int others = 0;
		int offline = 0;
		for (UUID id : creditList) {
			ServerPlayer p = online(claimer, id);
			if (data.hasClaim(id, key)) {
				if (p != null) {
					p.sendSystemMessage(Component.translatable("guistrings.npc.pop.counted"));
				}
				continue;
			}
			int capBefore = capFor(claimer.level(), id);
			data.addClaim(id, new PopulationData.Claim(key, worth, faction, name));
			int cap = capFor(claimer.level(), id);
			credited.add(id);
			if (!id.equals(claimer.getUUID())) {
				others++;
			}
			if (p == null) {
				data.addAway(id, cap - capBefore, !data.lastJoinsTown(id));
				offline++;
				continue;
			}
			if (p != claimer) {
				p.sendSystemMessage(Component.translatable("guistrings.npc.pop.team_claim", claimer.getGameProfile().getName(), ScoutReport.splitName(name)));
			}
			p.sendSystemMessage(claimLine(cap, cap - capBefore, data.conquests(id), worth));
		}
		if (others > 0) {
			claimer.sendSystemMessage(teamCreditedLine(others, offline));
		}
		return credited;
	}

	private static Component claimLine(int cap, int gain, int total, int worth) {
		if (cap >= maxCap() && AWNPCStatics.conquestNpcPerClaim > 0) {
			return Component.translatable("guistrings.npc.pop.claim_max", cap, total);
		} else if (worth == 1) {
			return Component.translatable("guistrings.npc.pop.claim", cap, gain, total);
		}
		return Component.translatable("guistrings.npc.pop.claim_n", cap, gain, total, worth);
	}

	@javax.annotation.Nullable
	private static ServerPlayer online(ServerPlayer claimer, UUID id) {
		if (id.equals(claimer.getUUID())) {
			return claimer;
		}
		return claimer.getServer() == null ? null : claimer.getServer().getPlayerList().getPlayer(id);
	}

	/* the claimer's line on who else was credited, singular for one member */
	public static Component teamCreditedLine(int others, int offline) {
		String one = others == 1 ? "_one" : "";
		return offline > 0 ? Component.translatable("guistrings.npc.pop.team_credited" + one, others, offline)
				: Component.translatable("guistrings.npc.pop.team_credited_all" + one, others);
	}

	/* the login line on what the team conquered while the player was away, singular for one structure */
	public static Component awayLine(int claims) {
		return Component.translatable(claims == 1 ? "guistrings.npc.pop.away_one" : "guistrings.npc.pop.away", claims);
	}

	/* at login: what the team conquered for this player while it was away, once */
	public static void announceAway(ServerPlayer player) {
		PopulationData data = PopulationData.get(player.level());
		int claims = data.awayClaims(player.getUUID());
		int gain = data.awayGain(player.getUUID());
		if (claims <= 0 && gain <= 0) {
			return;
		}
		data.clearAway(player.getUUID());
		//no new structure (only a capital whose town was already this player's): no away line, the cap line still comes
		if (claims > 0) {
			player.sendSystemMessage(awayLine(claims));
		}
		int cap = capFor(player.level(), player.getUUID());
		int total = data.conquests(player.getUUID());
		player.sendSystemMessage(cap >= maxCap() && AWNPCStatics.conquestNpcPerClaim > 0 ? Component.translatable("guistrings.npc.pop.claim_max", cap, total)
				: Component.translatable("guistrings.npc.pop.claim", cap, gain, total));
	}

	/*
	 * Before a flag claim: true when the claim will give this player no credit because another player already holds
	 * this structure entry (recordClaim then says "already conquered by someone else"). False when conquest is off or
	 * the structure is too small: those are said by recordClaim in their own words.
	 */
	public static boolean takenByOther(ServerPlayer claimer, String key, int value) {
		if (!conquestAvailable() || worthOf(value) <= 0) {
			return false;
		}
		PopulationData data = PopulationData.get(claimer.level());
		return data.anyHolds(key) && !data.hasClaim(claimer.getUUID(), key);
	}

	/* the key of a capital's bonus conquest: this prefix and the town's key */
	public static final String CAPITAL_PREFIX = "capital|";

	/*
	 * What a capital claim would give now: the town's worth if nobody holds the town key yet, plus capital_bonus if nobody
	 * holds the capital key yet. 0 when conquest is not available.
	 */
	public static int capitalWorthNow(Level level, String townKey, int value) {
		if (!conquestAvailable()) {
			return 0;
		}
		PopulationData data = PopulationData.get(level);
		int worth = data.anyHolds(townKey) ? 0 : Math.max(0, worthOf(value));
		if (!data.anyHolds(CAPITAL_PREFIX + townKey)) {
			worth += Math.max(0, AWNPCStatics.capitalBonus);
		}
		return worth;
	}

	/* the title lang keys of the capitals this player holds (one per capital key, by the claim's faction), in claim order */
	public static List<String> titlesOf(Level level, UUID player) {
		List<String> ret = new ArrayList<>();
		for (PopulationData.Claim c : PopulationData.get(level).claims(player)) {
			if (c.key().startsWith(CAPITAL_PREFIX) && !c.faction().isEmpty()) {
				ret.add("guistrings.capital.title." + c.faction());
			}
		}
		return ret;
	}

	/* the key of a structure entry: "<dimension id>|<min x>,<min y>,<min z>|<entry name>" */
	public static String claimKey(Level level, int minX, int minY, int minZ, String name) {
		return level.dimension().location() + "|" + minX + "," + minY + "," + minZ + "|" + name;
	}

	public static int capFor(Level level, UUID player) {
		if (!conquestAvailable()) {
			return AWNPCStatics.noConquestNpcCap;
		}
		long cap = (long) AWNPCStatics.townNpcCapBase + (long) AWNPCStatics.conquestNpcPerClaim * conquests(level, player);
		return (int) Math.min(maxCap(), cap);
	}

	/*
	 * The highest range the owner's town halls may be set to. town_hall_max_range is the reach every hall has; with
	 * conquest it grows by conquest_reach_per_claim per conquest up to town_reach_max (a town_hall_max_range above
	 * town_reach_max stays the reach). Without conquest: no_conquest_reach, or town_hall_max_range if that is higher.
	 */
	public static int reachFor(Level level, UUID owner) {
		int base = Math.max(0, AWNPCStatics.townMaxRange);
		if (!conquestAvailable()) {
			return Math.max(base, AWNPCStatics.noConquestReach);
		}
		long grown = (long) base + (long) AWNPCStatics.conquestReachPerClaim * conquests(level, owner);
		return (int) Math.max(base, Math.min(AWNPCStatics.townReachMax, grown));
	}

	/* what the town hall screen says about the reach: 0 fixed by the config, 1 conquests raise it, 2 at its highest */
	public static int reachNote(Level level, UUID owner) {
		int base = Math.max(0, AWNPCStatics.townMaxRange);
		if (!conquestAvailable() || AWNPCStatics.conquestReachPerClaim <= 0 || AWNPCStatics.townReachMax <= base) {
			return 0;
		}
		return reachFor(level, owner) >= AWNPCStatics.townReachMax ? 2 : 1;
	}

	/* town_npc_cap_max, or the base when the max is set lower */
	public static int maxCap() {
		return Math.max(AWNPCStatics.townNpcCapMax, AWNPCStatics.townNpcCapBase);
	}

	public static int countFor(Level level, UUID player) {
		return PopulationData.get(level).count(player.toString());
	}

	/*
	 * Server, from the NPC spawner item: true when this placement is refused (and the player told why): an owned NPC,
	 * a survival player, and the player's count at or over the cap. Creative players are never refused.
	 */
	public static boolean refusesPlacement(Player player, NpcBase npc) {
		if (!(npc instanceof NpcPlayerOwned) || player.getAbilities().instabuild || player.level().isClientSide) {
			return false;
		}
		int count = countFor(player.level(), player.getUUID());
		int cap = capFor(player.level(), player.getUUID());
		if (count < cap) {
			return false;
		}
		player.displayClientMessage(Component.translatable("guistrings.npc.pop.refused", count, cap), true);
		player.sendSystemMessage(Component.translatable("guistrings.npc.pop.refused_chat", count, cap));
		return true;
	}

	/* the worth of a claim on a structure of this value: the worth of the highest step it reaches, 0 below the first */
	public static int worthOf(int value) {
		int worth = 0;
		for (int i = 0; i < steps.length; i++) {
			if (value >= steps[i]) {
				worth = worths[i];
			}
		}
		return worth;
	}

	/* reads the worth lists and checks the caps (config load): bad entries skipped, one warning each problem */
	public static void loadConfig(List<? extends Integer> stepList, List<? extends Integer> worthList) {
		if (AWNPCStatics.townNpcCapMax < AWNPCStatics.townNpcCapBase) {
			AncientWarfareNPC.LOG.warn("population: town_npc_cap_max {} is lower than town_npc_cap_base {}; the base is used as the max",
					AWNPCStatics.townNpcCapMax, AWNPCStatics.townNpcCapBase);
		}
		List<Integer> s = new ArrayList<>();
		boolean bad = false;
		for (Object o : stepList) {
			if (o instanceof Integer i && i >= 0) {
				s.add(i);
			} else {
				bad = true;
			}
		}
		List<Integer> w = new ArrayList<>();
		for (Object o : worthList) {
			if (o instanceof Integer i && i >= 0) {
				w.add(i);
			} else {
				bad = true;
			}
		}
		if (bad) {
			AncientWarfareNPC.LOG.warn("population: entries below 0 in conquest_value_steps or conquest_value_worth were skipped");
		}
		if (s.isEmpty()) {
			s = new ArrayList<>(List.of(50, 100, 200));
			if (w.isEmpty()) {
				w = new ArrayList<>(List.of(1, 2, 3));
			}
		}
		if (s.size() != w.size()) {
			AncientWarfareNPC.LOG.warn("population: conquest_value_steps has {} entries and conquest_value_worth {}; the shorter length is used", s.size(), w.size());
		}
		int n = Math.min(s.size(), w.size());
		//steps sorted rising, each keeping its worth
		List<int[]> pairs = new ArrayList<>();
		for (int i = 0; i < n; i++) {
			pairs.add(new int[] {s.get(i), w.get(i)});
		}
		boolean sorted = true;
		for (int i = 1; i < n; i++) {
			if (pairs.get(i)[0] < pairs.get(i - 1)[0]) {
				sorted = false;
				break;
			}
		}
		if (!sorted) {
			AncientWarfareNPC.LOG.warn("population: conquest_value_steps is not rising; it was sorted");
			pairs.sort((a, b) -> Integer.compare(a[0], b[0]));
		}
		steps = new int[n];
		worths = new int[n];
		for (int i = 0; i < n; i++) {
			steps[i] = pairs.get(i)[0];
			worths[i] = pairs.get(i)[1];
		}
	}

	/* the overworld's game time: the clock of the lastSeen entries */
	public static long now(Level level) {
		MinecraftServer server = level.getServer();
		return server != null ? server.overworld().getGameTime() : level.getGameTime();
	}

	/*
	 * The self-check: refreshes every loaded owned NPC, then drops entries not seen for population_forget_days
	 * (0, the default = never). An NPC that was only unloaded re-adds itself when its chunk loads.
	 */
	public static void selfCheck(MinecraftServer server) {
		ServerLevel overworld = server.overworld();
		PopulationData data = PopulationData.get(overworld);
		long now = overworld.getGameTime();
		for (ServerLevel level : server.getAllLevels()) {
			for (Entity e : level.getAllEntities()) {
				if (e instanceof NpcPlayerOwned npc && !npc.isRemoved()) {
					data.seen(npc.getUUID(), PopulationData.countKey(level, npc.getOwner()), now);
				}
			}
		}
		if (AWNPCStatics.populationForgetDays > 0) {
			data.forgetOlderThan(now, AWNPCStatics.populationForgetDays * 24000L);
		}
	}

	/* drops this owner's entries that are not loaded now and adds the loaded ones; returns how many were loaded */
	public static int recount(MinecraftServer server, String ownerKey) {
		java.util.Set<UUID> loaded = new java.util.HashSet<>();
		for (ServerLevel level : server.getAllLevels()) {
			for (Entity e : level.getAllEntities()) {
				if (e instanceof NpcPlayerOwned npc && !npc.isRemoved() && ownerKey.equals(PopulationData.countKey(level, npc.getOwner()))) {
					loaded.add(npc.getUUID());
				}
			}
		}
		PopulationData.get(server.overworld()).recount(ownerKey, loaded, server.overworld().getGameTime());
		return loaded.size();
	}
}
