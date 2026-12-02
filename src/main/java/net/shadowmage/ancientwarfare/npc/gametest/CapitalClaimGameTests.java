package net.shadowmage.ancientwarfare.npc.gametest;

import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.core.owner.ITeamViewer;
import net.shadowmage.ancientwarfare.core.owner.TeamViewerRegistry;
import net.shadowmage.ancientwarfare.npc.command.CommandConquest;
import net.shadowmage.ancientwarfare.npc.config.AWNPCStatics;
import net.shadowmage.ancientwarfare.npc.entity.faction.NpcFaction;
import net.shadowmage.ancientwarfare.npc.gamedata.PopulationCap;
import net.shadowmage.ancientwarfare.npc.gamedata.PopulationData;
import net.shadowmage.ancientwarfare.npc.init.AWNPCBlocks;
import net.shadowmage.ancientwarfare.npc.tile.TileCapitalHall;
import net.shadowmage.ancientwarfare.npc.xmod.IStructureHooks.ClaimResult;
import net.shadowmage.ancientwarfare.npc.xmod.NpcXmod;
import net.shadowmage.ancientwarfare.structure.gamedata.StructureEntry;
import net.shadowmage.ancientwarfare.structure.gamedata.StructureMap;
import net.shadowmage.ancientwarfare.structure.init.AWStructureBlocks;
import net.shadowmage.ancientwarfare.structure.template.build.StructureBB;
import net.shadowmage.ancientwarfare.structure.tile.SpawnerSettings;
import net.shadowmage.ancientwarfare.structure.tile.TileAdvancedSpawner;
import net.shadowmage.ancientwarfare.structure.tile.TileProtectionFlag;
import net.shadowmage.ancientwarfare.structure.util.CapitalClaim;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/*
 * Claiming a faction capital at its capital hall: a survival player claims only a loaded, clear town (a hostile NPC
 * glows, the town's leader is named, a hostile spawner is marked); a creative player claims at once. The claim makes
 * the hall the claimer's, marks the town claimed and conquered, and counts the town's conquest plus the capital bonus
 * for the claimer and the team, with a title. Inside a capital a normal town hall and a protection flag follow the claim.
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class CapitalClaimGameTests {
	private static final String TEMPLATE = "npc_empty";
	static final BlockPos HALL = new BlockPos(4, 2, 4);
	private static final BlockPos STAND = new BlockPos(6, 2, 6);
	private static final String TOWN = "EmpireWalledCity";
	/* a walled town's value: worth 3 */
	private static final int VALUE = 300;

	static void check(boolean condition, String message) {
		if (!condition) {
			throw new GameTestAssertException(message);
		}
	}

	static UUID id(String name) {
		return UUID.nameUUIDFromBytes(name.getBytes(java.nio.charset.StandardCharsets.UTF_8));
	}

	static String key(Component c) {
		return c.getContents() instanceof TranslatableContents t ? t.getKey() : c.getString();
	}

	/* a player in the server's player list that records its chat lines and its action bar */
	record Rec(ServerPlayer player, List<Component> chat, List<Component> bar) {
		List<String> chatKeys() {
			return chat.stream().map(CapitalClaimGameTests::key).toList();
		}

		List<String> barKeys() {
			return bar.stream().map(CapitalClaimGameTests::key).toList();
		}
	}

	static Rec connected(GameTestHelper helper, String name, GameType mode) {
		MinecraftServer server = helper.getLevel().getServer();
		net.minecraft.server.network.CommonListenerCookie cookie = net.minecraft.server.network.CommonListenerCookie.createInitial(new GameProfile(id(name), name), false);
		List<Component> chat = new ArrayList<>();
		List<Component> bar = new ArrayList<>();
		ServerPlayer p = new ServerPlayer(server, helper.getLevel(), cookie.gameProfile(), cookie.clientInformation()) {
			@Override
			public boolean isSpectator() {
				return false;
			}

			@Override
			public void sendSystemMessage(Component message, boolean overlay) {
				(overlay ? bar : chat).add(message);
			}
		};
		net.minecraft.network.Connection connection = new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.SERVERBOUND);
		new io.netty.channel.embedded.EmbeddedChannel(connection);
		server.getPlayerList().placeNewPlayer(connection, p, cookie);
		p.setGameMode(mode);
		BlockPos at = helper.absolutePos(STAND);
		p.teleportTo(helper.getLevel(), at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
		p.getInventory().clearContent();
		chat.clear();
		bar.clear();
		return new Rec(p, chat, bar);
	}

	static void remove(GameTestHelper helper, Rec... recs) {
		for (Rec r : recs) {
			if (r != null) {
				helper.getLevel().getServer().getPlayerList().remove(r.player);
			}
		}
	}

	/* the test area as a capital town: its structure entry (whole test area, or up to farMax) and its hall at HALL */
	static StructureEntry town(GameTestHelper helper, @Nullable BlockPos farMax) {
		BlockPos min = helper.absolutePos(new BlockPos(0, 1, 0));
		BlockPos max = farMax != null ? farMax : helper.absolutePos(new BlockPos(15, 10, 15));
		StructureEntry e = new StructureEntry(new StructureBB(min, max), TOWN, VALUE, min.getX() >> 4, min.getZ() >> 4);
		StructureMap.get(helper.getLevel()).setGeneratedAt(helper.getLevel(), min.getX(), min.getZ(), e, false);
		helper.setBlock(HALL, AWNPCBlocks.CAPITAL_HALL.get());
		TileCapitalHall hall = helper.getBlockEntity(HALL);
		hall.setCapital(TOWN, min, max);
		e.setCapitalHallPos(helper.absolutePos(HALL)); //the town's own hall, as generation records it
		return e;
	}

	/*
	 * After the test the entry is no capital and covers no block any more: the structure map keeps entries, and other
	 * tests may later use the same spot.
	 */
	static void retire(StructureEntry e) {
		e.name = "aw_gametest_former_capital";
		BlockPos gone = new BlockPos(e.getBB().min.getX(), -3000, e.getBB().min.getZ());
		e.getBB().min = gone;
		e.getBB().max = gone;
	}

	static String townKey(GameTestHelper helper, StructureEntry e) {
		BlockPos min = e.getBB().min;
		return PopulationCap.claimKey(helper.getLevel(), min.getX(), min.getY(), min.getZ(), e.getName());
	}

	static TileCapitalHall hall(GameTestHelper helper) {
		return helper.getBlockEntity(HALL);
	}

	static ClaimResult press(GameTestHelper helper, Rec r) {
		return CapitalClaim.tryClaim(r.player, helper.absolutePos(HALL));
	}

	/* a faction NPC of this type and faction standing still at rel */
	static NpcFaction npc(GameTestHelper helper, String type, String faction, BlockPos rel) {
		Entity e = BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.fromNamespaceAndPath(AncientWarfare.MOD_ID, type)).create(helper.getLevel());
		check(e instanceof NpcFaction, "no faction NPC for " + type + ": " + e);
		NpcFaction npc = (NpcFaction) e;
		npc.setFactionNameAndDefaults(faction);
		BlockPos at = helper.absolutePos(rel);
		npc.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
		npc.setNoAi(true);
		helper.getLevel().addFreshEntity(npc);
		return npc;
	}

	static void spawner(GameTestHelper helper, BlockPos rel, String entityId) {
		helper.setBlock(rel, AWStructureBlocks.ADVANCED_SPAWNER.get());
		TileAdvancedSpawner tile = helper.getBlockEntity(rel);
		SpawnerSettings settings = new SpawnerSettings();
		CompoundTag tag = new CompoundTag();
		SpawnerSettings.getDefaultSettings().writeToNBT(tag);
		settings.readFromNBT(tag);
		settings.getSpawnGroups().clear();
		SpawnerSettings.EntitySpawnGroup group = new SpawnerSettings.EntitySpawnGroup(settings);
		SpawnerSettings.EntitySpawnSettings entity = new SpawnerSettings.EntitySpawnSettings(group);
		entity.setEntityToSpawn(ResourceLocation.parse(entityId));
		CompoundTag custom = new CompoundTag();
		custom.putString("factionName", "empire"); //as the town templates' spawners carry it
		entity.setCustomSpawnTag(custom);
		group.addSpawnSetting(entity);
		settings.addSpawnGroup(group);
		tile.setSettings(settings);
	}

	private static Object[] args(Component c) {
		return c.getContents() instanceof TranslatableContents t ? t.getArgs() : new Object[0];
	}

	/* 1: a survival claim with a hostile NPC in the town is refused; that NPC glows; the hall stays unclaimed */
	@GameTest(template = TEMPLATE, timeoutTicks = 40, batch = "capitalClaim")
	public static void hostileNpcRefusesAndGlows(GameTestHelper helper) {
		if (net.shadowmage.ancientwarfare.gametest.GameTestSupport.skipMockServerPlayerTestWithEpicFight(helper, "hostileNpcRefusesAndGlows")) {
			return;
		}
		StructureEntry e = town(helper, null);
		Rec a = connected(helper, "aw_cc_1", GameType.SURVIVAL);
		try {
			NpcFaction soldier = npc(helper, "faction.soldier", "empire", new BlockPos(12, 2, 12));
			ClaimResult r = press(helper, a);
			check(!r.claimed() && r.line1() != null && key(r.line1()).equals("guistrings.capital.enemies"), "refused with enemies: " + r);
			check(Integer.valueOf(1).equals(args(r.line1())[0]), "one enemy left: " + Arrays.toString(args(r.line1())));
			check(r.line2() != null && key(r.line2()).equals("guistrings.capital.glow2"), "line 2 glow2: " + r.line2());
			check(a.barKeys().equals(List.of("guistrings.capital.enemies")), "action bar: " + a.barKeys());
			check(soldier.hasEffect(MobEffects.GLOWING), "the soldier glows");
			check(!hall(helper).isClaimed() && e.getCapitalOwner() == null && !e.getConquered(), "still unclaimed");
		}
		finally {
			retire(e);
			remove(helper, a);
		}
		helper.succeed();
	}

	/* 2: the town's leader and 3 nearer soldiers: the leader is named (custom name, else "the leader") and glows */
	@GameTest(template = TEMPLATE, timeoutTicks = 40, batch = "capitalClaim")
	public static void leaderIsNamedAndGlows(GameTestHelper helper) {
		if (net.shadowmage.ancientwarfare.gametest.GameTestSupport.skipMockServerPlayerTestWithEpicFight(helper, "leaderIsNamedAndGlows")) {
			return;
		}
		StructureEntry e = town(helper, null);
		Rec a = connected(helper, "aw_cc_2", GameType.SURVIVAL);
		try {
			List<NpcFaction> soldiers = List.of(npc(helper, "faction.soldier", "empire", new BlockPos(7, 2, 7)), npc(helper, "faction.soldier", "empire", new BlockPos(8, 2, 6)),
					npc(helper, "faction.soldier", "empire", new BlockPos(6, 2, 8)));
			NpcFaction leader = npc(helper, "faction.leader.elite", "empire", new BlockPos(14, 2, 14));
			//another faction's leader nearer than the town's leader is not the town's leader
			NpcFaction stranger = npc(helper, "faction.leader", "norska", new BlockPos(9, 2, 9));
			ClaimResult r = press(helper, a);
			check(!r.claimed() && r.line1() != null && key(r.line1()).equals("guistrings.capital.boss"), "refused with boss: " + r);
			Object who = args(r.line1())[0];
			check(who instanceof Component c && key(c).equals("guistrings.capital.leader"), "unnamed leader is 'the leader': " + who);
			check(leader.hasEffect(MobEffects.GLOWING), "the leader glows");
			check(soldiers.stream().noneMatch(s -> s.hasEffect(MobEffects.GLOWING)) && !stranger.hasEffect(MobEffects.GLOWING), "only the leader glows");
			//with a custom name, after the wait
			leader.setCustomName(Component.literal("Lord Testwick"));
			hall(helper).lastClaimTry = Long.MIN_VALUE / 2;
			CapitalClaim.forgetPress(a.player.getUUID());
			ClaimResult named = press(helper, a);
			Object who2 = args(named.line1())[0];
			check(who2 instanceof Component c2 && c2.getString().equals("Lord Testwick"), "named leader: " + who2);
			check(!hall(helper).isClaimed(), "still unclaimed");
		}
		finally {
			retire(e);
			remove(helper, a);
		}
		helper.succeed();
	}

	/* 3: a hostile advanced spawner and no NPCs: refused with the spawner lines */
	@GameTest(template = TEMPLATE, timeoutTicks = 40, batch = "capitalClaim")
	public static void hostileSpawnerRefuses(GameTestHelper helper) {
		if (net.shadowmage.ancientwarfare.gametest.GameTestSupport.skipMockServerPlayerTestWithEpicFight(helper, "hostileSpawnerRefuses")) {
			return;
		}
		StructureEntry e = town(helper, null);
		Rec a = connected(helper, "aw_cc_3", GameType.SURVIVAL);
		try {
			spawner(helper, new BlockPos(12, 2, 2), AncientWarfare.MOD_ID + ":faction.soldier");
			ClaimResult r = press(helper, a);
			check(!r.claimed() && r.line1() != null && key(r.line1()).equals("guistrings.capital.spawner") && r.line2() != null
					&& key(r.line2()).equals("guistrings.capital.spawner2"), "refused with spawner: " + r);
			check(a.barKeys().equals(List.of("guistrings.capital.spawner")), "action bar: " + a.barKeys());
			check(!hall(helper).isClaimed(), "claimed with a hostile spawner left");
			//a spawner of something harmless counts for nothing
			spawner(helper, new BlockPos(12, 2, 2), "minecraft:pig");
			hall(helper).lastClaimTry = Long.MIN_VALUE / 2;
			CapitalClaim.forgetPress(a.player.getUUID());
			check(press(helper, a).claimed(), "a pig spawner refused the claim");
		}
		finally {
			retire(e);
			remove(helper, a);
		}
		helper.succeed();
	}

	/* 4: one chunk of the town not loaded: no_load */
	@GameTest(template = TEMPLATE, timeoutTicks = 40, batch = "capitalClaimFarBox")
	public static void unloadedChunkRefuses(GameTestHelper helper) {
		if (net.shadowmage.ancientwarfare.gametest.GameTestSupport.skipMockServerPlayerTestWithEpicFight(helper, "unloadedChunkRefuses")) {
			return;
		}
		BlockPos far = helper.absolutePos(new BlockPos(15, 10, 15)).offset(4000, 0, 0);
		check(!helper.getLevel().hasChunk(far.getX() >> 4, far.getZ() >> 4), "the far chunk is loaded already");
		StructureEntry e = town(helper, far);
		Rec a = connected(helper, "aw_cc_4", GameType.SURVIVAL);
		try {
			ClaimResult r = press(helper, a);
			check(!r.claimed() && r.line1() != null && key(r.line1()).equals("guistrings.capital.no_load"), "refused with no_load: " + r);
			check(!hall(helper).isClaimed(), "claimed with a chunk not loaded");
		}
		finally {
			retire(e);
			remove(helper, a);
		}
		helper.succeed();
	}

	/* 5: a clear town: claimed; tile, entry owner and name, conquered; town key worth 3, capital key 1, conquests +4, title */
	@GameTest(template = TEMPLATE, timeoutTicks = 40, batch = "capitalClaimPlayers")
	public static void clearTownIsClaimed(GameTestHelper helper) {
		if (net.shadowmage.ancientwarfare.gametest.GameTestSupport.skipMockServerPlayerTestWithEpicFight(helper, "clearTownIsClaimed")) {
			return;
		}
		StructureEntry e = town(helper, null);
		Rec a = connected(helper, "aw_cc_5", GameType.SURVIVAL);
		try {
			check(PopulationCap.conquestAvailable(), "conquest is not available in the test server");
			PopulationData data = PopulationData.get(helper.getLevel());
			int before = data.conquests(a.player.getUUID());
			String k = townKey(helper, e);
			//the Capital tab says what the claim would give
			CompoundTag tag = new CompoundTag();
			net.shadowmage.ancientwarfare.npc.gamedata.CapitalTag.write(hall(helper), a.player, tag);
			check(net.shadowmage.ancientwarfare.npc.gamedata.CapitalTag.read(tag).worth() == 4, "the tab's worth before: " + net.shadowmage.ancientwarfare.npc.gamedata.CapitalTag.read(tag).worth());
			ClaimResult r = press(helper, a);
			check(r.claimed(), "a clear town was not claimed: " + r);
			check(hall(helper).isClaimed() && hall(helper).getOwner().getUUID().equals(a.player.getUUID()), "the tile's owner");
			check(a.player.getUUID().equals(e.getCapitalOwner()) && "aw_cc_5".equals(e.getCapitalOwnerName()) && e.getConquered(), "the entry: owner " + e.getCapitalOwner() + " / " + e.getCapitalOwnerName() + " conquered " + e.getConquered());
			check(data.hasClaim(a.player.getUUID(), k) && data.hasClaim(a.player.getUUID(), PopulationCap.CAPITAL_PREFIX + k), "both keys held");
			List<PopulationData.Claim> claims = data.claims(a.player.getUUID());
			check(claims.stream().anyMatch(c -> c.key().equals(k) && c.worth() == 3 && c.faction().equals("empire") && c.name().equals(TOWN)), "town key worth 3: " + claims);
			check(claims.stream().anyMatch(c -> c.key().equals(PopulationCap.CAPITAL_PREFIX + k) && c.worth() == 1), "capital key worth 1: " + claims);
			check(data.conquests(a.player.getUUID()) == before + 4, "conquests +4: " + before + " -> " + data.conquests(a.player.getUUID()));
			List<String> heard = a.chatKeys();
			check(heard.get(0).equals("guistrings.capital.chat.claimed") && a.chat.get(0).getSiblings().isEmpty(), "first the claimed line without (creative): " + heard);
			check(heard.get(heard.size() - 1).equals("guistrings.capital.chat.title"), "last the title: " + heard);
			Object title = args(a.chat.get(a.chat.size() - 1))[0];
			check(title instanceof Component t && key(t).equals("guistrings.capital.title.empire"), "the Empire title: " + title);
			//a second press on a claimed hall is ignored
			check(press(helper, a) == ClaimResult.IGNORED, "a claimed hall took a second claim");
			tag = new CompoundTag();
			net.shadowmage.ancientwarfare.npc.gamedata.CapitalTag.write(hall(helper), a.player, tag);
			check(net.shadowmage.ancientwarfare.npc.gamedata.CapitalTag.read(tag).worth() == 0, "the tab's worth after the claim");
		}
		finally {
			retire(e);
			remove(helper, a);
		}
		helper.succeed();
	}

	/* 6: the town key already held by the claimer through a flag: the town "counted", the bonus +1 */
	@GameTest(template = TEMPLATE, timeoutTicks = 40, batch = "capitalClaimPlayers")
	public static void townCountedBeforeGivesBonusOnly(GameTestHelper helper) {
		if (net.shadowmage.ancientwarfare.gametest.GameTestSupport.skipMockServerPlayerTestWithEpicFight(helper, "townCountedBeforeGivesBonusOnly")) {
			return;
		}
		StructureEntry e = town(helper, null);
		Rec a = connected(helper, "aw_cc_6", GameType.SURVIVAL);
		try {
			PopulationData data = PopulationData.get(helper.getLevel());
			String k = townKey(helper, e);
			data.addClaim(a.player.getUUID(), new PopulationData.Claim(k, 3, "empire", TOWN));
			int before = data.conquests(a.player.getUUID());
			check(press(helper, a).claimed(), "not claimed");
			check(a.chatKeys().contains("guistrings.npc.pop.counted"), "the town says counted: " + a.chatKeys());
			check(data.conquests(a.player.getUUID()) == before + 1, "only the bonus: " + before + " -> " + data.conquests(a.player.getUUID()));
		}
		finally {
			retire(e);
			remove(helper, a);
		}
		helper.succeed();
	}

	/* 7: claimer plus an offline teammate: both get both keys, the teammate hears at login; an ally gets nothing */
	@GameTest(template = TEMPLATE, timeoutTicks = 60, batch = "capitalClaimPlayers")
	public static void teamCreditedAllyNot(GameTestHelper helper) {
		if (net.shadowmage.ancientwarfare.gametest.GameTestSupport.skipMockServerPlayerTestWithEpicFight(helper, "teamCreditedAllyNot")) {
			return;
		}
		StructureEntry e = town(helper, null);
		Rec a = connected(helper, "aw_cc_7a", GameType.SURVIVAL);
		UUID b = id("aw_cc_7b");
		UUID ally = id("aw_cc_7ally");
		Set<UUID> members = new HashSet<>(Set.of(a.player.getUUID(), b));
		ITeamViewer viewer = stub(members, Set.of(ally));
		TeamViewerRegistry.registerTeamViewer(viewer);
		Rec bOnline = null;
		try {
			PopulationData data = PopulationData.get(helper.getLevel());
			String k = townKey(helper, e);
			check(press(helper, a).claimed(), "not claimed");
			for (UUID m : List.of(a.player.getUUID(), b)) {
				check(data.hasClaim(m, k) && data.hasClaim(m, PopulationCap.CAPITAL_PREFIX + k) && data.conquests(m) == 4, m + " holds " + data.conquests(m));
			}
			check(!data.hasClaim(ally, k) && !data.hasClaim(ally, PopulationCap.CAPITAL_PREFIX + k) && data.conquests(ally) == 0, "the ally was credited");
			check(data.awayClaims(b) == 1, "one capital claim is one structure for the away line: " + data.awayClaims(b));
			bOnline = connected(helper, "aw_cc_7b", GameType.SURVIVAL);
			//the login lines came before connected() cleared the list: the notice is cleared once said
			check(data.awayClaims(b) == 0, "the away notice was not given at login");
		}
		finally {
			TeamViewerRegistry.unregisterTeamViewer(viewer);
			retire(e);
			remove(helper, a, bOnline);
		}
		helper.succeed();
	}

	static ITeamViewer stub(Set<UUID> members, Set<UUID> friends) {
		return new ITeamViewer() {
			@Override
			public boolean areTeamMates(Level world, UUID p1, UUID p2, String n1, String n2) {
				return members.contains(p1) && members.contains(p2);
			}

			@Override
			public boolean areFriendly(Level world, UUID p1, @Nullable UUID p2, String n1, String n2) {
				return areTeamMates(world, p1, p2, n1, n2) || (members.contains(p1) && friends.contains(p2)) || (friends.contains(p1) && members.contains(p2));
			}

			@Override
			public Set<ResourceLocation> getPlayerTeamNames(Level world, UUID playerId, String playerName) {
				return Set.of();
			}

			@Override
			public Set<UUID> getTeamMembers(Level world, UUID player, String playerName) {
				return members.contains(player) ? Set.copyOf(members) : Set.of();
			}

			@Override
			public String getName() {
				return "aw_cc_stub";
			}
		};
	}

	/* 8: a creative player in an uncleared town: claimed, the line ends with " (creative)", the record counts */
	@GameTest(template = TEMPLATE, timeoutTicks = 40, batch = "capitalClaimPlayers")
	public static void creativeClaimsUnclearedTown(GameTestHelper helper) {
		if (net.shadowmage.ancientwarfare.gametest.GameTestSupport.skipMockServerPlayerTestWithEpicFight(helper, "creativeClaimsUnclearedTown")) {
			return;
		}
		StructureEntry e = town(helper, null);
		Rec a = connected(helper, "aw_cc_8", GameType.CREATIVE);
		try {
			npc(helper, "faction.leader", "empire", new BlockPos(12, 2, 12));
			spawner(helper, new BlockPos(2, 2, 12), AncientWarfare.MOD_ID + ":faction.soldier");
			PopulationData data = PopulationData.get(helper.getLevel());
			int before = data.conquests(a.player.getUUID());
			check(press(helper, a).claimed(), "a creative player did not claim");
			Component line = a.chat.get(0);
			check(key(line).equals("guistrings.capital.chat.claimed") && line.getSiblings().size() == 1 && key(line.getSiblings().get(0)).equals("guistrings.capital.chat.creative"),
					"claimed (creative): " + a.chatKeys() + " " + line.getSiblings());
			check(data.conquests(a.player.getUUID()) == before + 4, "creative claim counts: " + before + " -> " + data.conquests(a.player.getUUID()));
		}
		finally {
			retire(e);
			remove(helper, a);
		}
		helper.succeed();
	}

	/* 9: two presses within 40 ticks: the second gets "wait"; after 40 ticks a press is looked at again */
	@GameTest(template = TEMPLATE, timeoutTicks = 100, batch = "capitalClaim")
	public static void secondPressWaits(GameTestHelper helper) {
		if (net.shadowmage.ancientwarfare.gametest.GameTestSupport.skipMockServerPlayerTestWithEpicFight(helper, "secondPressWaits")) {
			return;
		}
		StructureEntry e = town(helper, null);
		Rec a = connected(helper, "aw_cc_9", GameType.SURVIVAL);
		npc(helper, "faction.soldier", "empire", new BlockPos(12, 2, 12));
		ClaimResult first = press(helper, a);
		ClaimResult second = press(helper, a);
		try {
			check(first.line1() != null && key(first.line1()).equals("guistrings.capital.enemies"), "first: " + first);
			check(!second.claimed() && second.line1() != null && key(second.line1()).equals("guistrings.capital.wait"), "second: " + second);
		}
		catch (RuntimeException ex) {
			retire(e);
			remove(helper, a);
			throw ex;
		}
		helper.runAfterDelay(CapitalClaim.WAIT_TICKS + 1, () -> {
			try {
				ClaimResult third = press(helper, a);
				check(third.line1() != null && key(third.line1()).equals("guistrings.capital.enemies"), "after the wait: " + third);
			}
			finally {
				retire(e);
				remove(helper, a);
			}
			helper.succeed();
		});
	}

	/* 10: conquest off: the claim works, nothing is recorded */
	@GameTest(template = TEMPLATE, timeoutTicks = 40, batch = "capitalClaimConquestOff")
	public static void conquestOffClaimsWithoutRecord(GameTestHelper helper) {
		if (net.shadowmage.ancientwarfare.gametest.GameTestSupport.skipMockServerPlayerTestWithEpicFight(helper, "conquestOffClaimsWithoutRecord")) {
			return;
		}
		StructureEntry e = town(helper, null);
		Rec a = connected(helper, "aw_cc_10", GameType.SURVIVAL);
		boolean was = AWNPCStatics.conquestEnabled;
		try {
			AWNPCStatics.conquestEnabled = false;
			PopulationData data = PopulationData.get(helper.getLevel());
			check(press(helper, a).claimed() && hall(helper).isClaimed(), "not claimed with conquest off");
			check(data.claims(a.player.getUUID()).isEmpty() && data.conquests(a.player.getUUID()) == 0, "recorded with conquest off");
			check(a.chatKeys().equals(List.of("guistrings.capital.chat.claimed")), "only the claimed line: " + a.chatKeys());
		}
		finally {
			AWNPCStatics.conquestEnabled = was;
			retire(e);
			remove(helper, a);
		}
		helper.succeed();
	}

	/* the town hall item used by r on the floor block below rel: placed or not, and what is left in the hand */
	static boolean place(GameTestHelper helper, Rec r, BlockPos rel) {
		helper.setBlock(rel.below(), Blocks.STONE);
		helper.setBlock(rel, Blocks.AIR);
		r.player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(AWNPCBlocks.TOWN_HALL_ITEM.get(), 2));
		BlockPos floor = helper.absolutePos(rel.below());
		BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(floor).add(0, 0.5, 0), Direction.UP, floor, false);
		r.player.getMainHandItem().useOn(new UseOnContext(r.player, InteractionHand.MAIN_HAND, hit));
		return helper.getBlockState(rel).getBlock() == AWNPCBlocks.TOWN_HALL.get();
	}

	/* 11: normal town halls in a capital: not before the claim (item kept), yes for the claimer's team, no for others, yes in creative */
	@GameTest(template = TEMPLATE, timeoutTicks = 60, batch = "capitalClaimPlayers")
	public static void townHallPlacementFollowsTheClaim(GameTestHelper helper) {
		if (net.shadowmage.ancientwarfare.gametest.GameTestSupport.skipMockServerPlayerTestWithEpicFight(helper, "townHallPlacementFollowsTheClaim")) {
			return;
		}
		StructureEntry e = town(helper, null);
		Rec owner = connected(helper, "aw_cc_11o", GameType.SURVIVAL);
		Rec mate = connected(helper, "aw_cc_11m", GameType.SURVIVAL);
		Rec other = connected(helper, "aw_cc_11x", GameType.SURVIVAL);
		Rec creative = connected(helper, "aw_cc_11c", GameType.CREATIVE);
		Set<UUID> members = new HashSet<>(Set.of(owner.player.getUUID(), mate.player.getUUID()));
		ITeamViewer viewer = stub(members, Set.of());
		TeamViewerRegistry.registerTeamViewer(viewer);
		try {
			BlockPos spot = new BlockPos(10, 3, 10);
			check(!place(helper, owner, spot), "placed in an unclaimed capital");
			check(owner.player.getMainHandItem().getCount() == 2, "the item was used up: " + owner.player.getMainHandItem());
			check(owner.barKeys().contains("guistrings.capital.claim_first"), "claim_first: " + owner.barKeys());
			check(place(helper, creative, spot), "a creative player could not place");
			check(press(helper, owner).claimed(), "not claimed");
			check(place(helper, mate, spot), "the claimer's teammate could not place");
			check(mate.player.getMainHandItem().getCount() == 1, "the teammate's item: " + mate.player.getMainHandItem());
			check(!place(helper, other, spot) && other.player.getMainHandItem().getCount() == 2, "another player placed in the claimed capital");
			Component taken = other.bar.stream().filter(c -> key(c).equals("guistrings.capital.taken")).findFirst().orElse(null);
			check(taken != null && "aw_cc_11o".equals(String.valueOf(args(taken)[0])), "taken names the owner: " + other.barKeys());
			//outside any capital: as before
			retire(e);
			check(place(helper, other, new BlockPos(12, 3, 4)), "a hall outside a capital was refused");
		}
		finally {
			TeamViewerRegistry.unregisterTeamViewer(viewer);
			retire(e);
			remove(helper, owner, mate, other, creative);
		}
		helper.succeed();
	}

	/* 12: a flag inside an unclaimed capital: claim_first; after the side's claim the flag takes the owner without a check or record */
	@GameTest(template = TEMPLATE, timeoutTicks = 60, batch = "capitalClaimPlayers")
	public static void flagInsideCapitalFollowsTheClaim(GameTestHelper helper) {
		if (net.shadowmage.ancientwarfare.gametest.GameTestSupport.skipMockServerPlayerTestWithEpicFight(helper, "flagInsideCapitalFollowsTheClaim")) {
			return;
		}
		StructureEntry e = town(helper, null);
		Rec owner = connected(helper, "aw_cc_12o", GameType.SURVIVAL);
		Rec other = connected(helper, "aw_cc_12x", GameType.SURVIVAL);
		try {
			BlockPos flagRel = new BlockPos(9, 2, 4);
			helper.setBlock(flagRel, AWStructureBlocks.PROTECTION_FLAG.get());
			TileProtectionFlag flag = helper.getBlockEntity(flagRel);
			flag.onActivatedBy(owner.player);
			check(!flag.isPlayerOwned() && owner.barKeys().equals(List.of("guistrings.capital.claim_first")), "unclaimed: " + owner.barKeys());
			check(press(helper, owner).claimed(), "not claimed");
			PopulationData data = PopulationData.get(helper.getLevel());
			int claimsBefore = data.claims(owner.player.getUUID()).size();
			//a hostile NPC in the town: the flag still follows the claim (no clear check)
			npc(helper, "faction.soldier", "empire", new BlockPos(12, 2, 12));
			flag.onActivatedBy(other.player);
			check(!flag.isPlayerOwned() && other.barKeys().contains("guistrings.capital.taken"), "another side: " + other.barKeys());
			flag.onActivatedBy(owner.player);
			check(flag.isPlayerOwned() && flag.getOwner().getUUID().equals(owner.player.getUUID()), "the claimer's side takes the flag");
			check(data.claims(owner.player.getUUID()).size() == claimsBefore, "the flag recorded a conquest");
		}
		finally {
			retire(e);
			remove(helper, owner, other);
		}
		helper.succeed();
	}

	/* 14: /awconquest get lists the title of a capital held */
	@GameTest(template = TEMPLATE, timeoutTicks = 40, batch = "capitalClaimPlayers")
	public static void conquestGetShowsTitle(GameTestHelper helper) {
		if (net.shadowmage.ancientwarfare.gametest.GameTestSupport.skipMockServerPlayerTestWithEpicFight(helper, "conquestGetShowsTitle")) {
			return;
		}
		StructureEntry e = town(helper, null);
		Rec a = connected(helper, "aw_cc_14", GameType.SURVIVAL);
		try {
			check(press(helper, a).claimed(), "not claimed");
			check(PopulationCap.titlesOf(helper.getLevel(), a.player.getUUID()).equals(List.of("guistrings.capital.title.empire")), "titles: " + PopulationCap.titlesOf(helper.getLevel(), a.player.getUUID()));
			check(net.shadowmage.ancientwarfare.structure.town.CapitalTable.pathsOf(helper.getLevel(), a.player.getUUID()).equals(List.of("knight")), "paths");
			List<Component> lines = CommandConquest.getLines(helper.getLevel().getServer().createCommandSourceStack().withLevel(helper.getLevel()), a.player.getGameProfile());
			Component last = lines.get(lines.size() - 1);
			check(key(last).equals("guistrings.capital.title") && args(last)[0] instanceof Component t && key(t).equals("guistrings.capital.title.empire"), "the title line: " + lines);
		}
		finally {
			retire(e);
			remove(helper, a);
		}
		helper.succeed();
	}

	/* the hooks: capitalAt finds the town by any block in it, with key, value and owner; outside or a non-capital: none */
	@GameTest(template = TEMPLATE, timeoutTicks = 20, batch = "capitalClaim")
	public static void capitalAtReadsTheEntry(GameTestHelper helper) {
		StructureEntry e = town(helper, null);
		try {
			var c = NpcXmod.structure().capitalAt(helper.getLevel(), helper.absolutePos(new BlockPos(14, 5, 1)));
			check(c.isPresent() && c.get().town().equals(TOWN) && c.get().value() == VALUE && c.get().key().equals(townKey(helper, e)) && c.get().owner().isEmpty(), "capitalAt: " + c);
			//a capital is its town's footprint at any height (towers, catacombs); one block beside the footprint is not
			check(NpcXmod.structure().capitalAt(helper.getLevel(), helper.absolutePos(new BlockPos(14, 12, 1))).isPresent(), "above the town box, inside the footprint");
			check(NpcXmod.structure().capitalAt(helper.getLevel(), helper.absolutePos(new BlockPos(14, -30, 1))).isPresent(), "below the town box, inside the footprint");
			check(!NpcXmod.structure().capitalAt(helper.getLevel(), helper.absolutePos(new BlockPos(16, 5, 1))).map(x -> x.key().equals(townKey(helper, e))).orElse(false), "beside the footprint");
			e.setCapitalOwner(id("aw_cc_h"), "aw_cc_h");
			check(NpcXmod.structure().capitalAt(helper.getLevel(), helper.absolutePos(HALL)).flatMap(x -> x.owner()).map(id("aw_cc_h")::equals).orElse(false), "owner");
			//saved and loaded: the new fields; an old entry without them reads as no hall and unclaimed
			e.setCapitalHallPos(helper.absolutePos(HALL));
			CompoundTag tag = new CompoundTag();
			e.writeToNBT(tag);
			StructureEntry back = new StructureEntry();
			back.readFromNBT(tag);
			check(id("aw_cc_h").equals(back.getCapitalOwner()) && "aw_cc_h".equals(back.getCapitalOwnerName()) && helper.absolutePos(HALL).equals(back.getCapitalHallPos()), "save and load");
			tag.remove("capitalOwner");
			tag.remove("capitalOwnerName");
			tag.remove("capitalHallPos");
			StructureEntry old = new StructureEntry();
			old.readFromNBT(tag);
			check(old.getCapitalOwner() == null && old.getCapitalHallPos() == null && old.getCapitalOwnerName().isEmpty(), "an old entry");
			retire(e);
			check(NpcXmod.structure().capitalAt(helper.getLevel(), helper.absolutePos(HALL)).isEmpty(), "a town not in the table is no capital");
		}
		finally {
			retire(e);
		}
		helper.succeed();
	}

	/* review hardening: no entity destroys the hall; a saved or set town box is cut to 1024 blocks per axis */
	@GameTest(template = TEMPLATE, timeoutTicks = 20, batch = "capitalClaim")
	public static void capitalHallGuards(GameTestHelper helper) {
		helper.setBlock(HALL, AWNPCBlocks.CAPITAL_HALL.get());
		TileCapitalHall hall = hall(helper);
		BlockPos at = helper.absolutePos(HALL);
		Entity pig = net.minecraft.world.entity.EntityType.PIG.create(helper.getLevel());
		check(!helper.getBlockState(HALL).canEntityDestroy(helper.getLevel(), at, pig), "an entity may destroy the hall");
		hall.setCapital(TOWN, at.offset(-3000, -10, -20), at.offset(3000, 10, 20));
		check(hall.getAreaMax().getX() - hall.getAreaMin().getX() + 1 == TileCapitalHall.MAX_SIDE && hall.getAreaMax().getZ() - hall.getAreaMin().getZ() == 40,
				"box cut to 1024: " + hall.getAreaMin() + " " + hall.getAreaMax());
		CompoundTag tag = new CompoundTag();
		tag.putLong("areaMin", at.offset(0, 0, -5000).asLong());
		tag.putLong("areaMax", at.offset(4, 4, 5000).asLong());
		hall.readFromNBT(tag);
		check(hall.getAreaMax().getZ() - hall.getAreaMin().getZ() + 1 == TileCapitalHall.MAX_SIDE && hall.getAreaMax().getX() - hall.getAreaMin().getX() == 4, "a saved box is cut too");
		helper.succeed();
	}

	/* one player pressing two halls within 40 ticks: the second waits too (the wait is per player as well as per hall) */
	@GameTest(template = TEMPLATE, timeoutTicks = 40, batch = "capitalClaim")
	public static void samePlayerWaitsAcrossHalls(GameTestHelper helper) {
		if (net.shadowmage.ancientwarfare.gametest.GameTestSupport.skipMockServerPlayerTestWithEpicFight(helper, "samePlayerWaitsAcrossHalls")) {
			return;
		}
		StructureEntry e = town(helper, null);
		BlockPos second = new BlockPos(8, 2, 4);
		helper.setBlock(second, AWNPCBlocks.CAPITAL_HALL.get());
		((TileCapitalHall) helper.getBlockEntity(second)).setCapital(TOWN, e.getBB().min, e.getBB().max);
		Rec a = connected(helper, "aw_cc_15", GameType.SURVIVAL);
		Rec b = connected(helper, "aw_cc_15b", GameType.SURVIVAL);
		try {
			npc(helper, "faction.soldier", "empire", new BlockPos(12, 2, 12));
			ClaimResult first = press(helper, a);
			check(first.line1() != null && key(first.line1()).equals("guistrings.capital.enemies"), "first: " + first);
			ClaimResult other = CapitalClaim.tryClaim(a.player, helper.absolutePos(second));
			check(other.line1() != null && key(other.line1()).equals("guistrings.capital.wait"), "the same player at the other hall: " + other);
			e.setCapitalHallPos(helper.absolutePos(second)); //only the town's own hall is looked at: make the second one it
			ClaimResult byB = CapitalClaim.tryClaim(b.player, helper.absolutePos(second));
			check(byB.line1() != null && key(byB.line1()).equals("guistrings.capital.enemies"), "another player at the other hall is looked at: " + byB);
		}
		finally {
			retire(e);
			remove(helper, a, b);
		}
		helper.succeed();
	}
}
