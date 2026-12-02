package net.shadowmage.ancientwarfare.npc.gametest;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.core.owner.ITeamViewer;
import net.shadowmage.ancientwarfare.core.owner.TeamViewerRegistry;
import net.shadowmage.ancientwarfare.npc.command.CommandConquest;
import net.shadowmage.ancientwarfare.npc.config.AWNPCStatics;
import net.shadowmage.ancientwarfare.npc.entity.NpcBase;
import net.shadowmage.ancientwarfare.npc.entity.NpcPlayerOwned;
import net.shadowmage.ancientwarfare.npc.gamedata.PopulationCap;
import net.shadowmage.ancientwarfare.npc.gamedata.PopulationData;
import net.shadowmage.ancientwarfare.npc.init.AWNPCEntities;
import net.shadowmage.ancientwarfare.structure.gamedata.StructureEntry;
import net.shadowmage.ancientwarfare.structure.gamedata.StructureMap;
import net.shadowmage.ancientwarfare.structure.init.AWStructureBlocks;
import net.shadowmage.ancientwarfare.structure.template.StructureTemplate;
import net.shadowmage.ancientwarfare.structure.template.build.StructureBB;
import net.shadowmage.ancientwarfare.structure.template.plugin.defaultplugins.blockrules.TemplateRuleBlockTile;
import net.shadowmage.ancientwarfare.structure.tile.TileProtectionFlag;
import net.shadowmage.ancientwarfare.structure.util.ConquestFaction;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/*
 * The conquest record of the population cap: a flag claim counts once per structure entry, worth 1, 2 or 3 by the
 * structure's value, for the claimer and teammates nearby; operators set and add conquests; structure entries keep
 * "conquered" across a save; each conquest keeps the structure's faction and name.
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class ConquestRecordGameTests {
	private static final String TEMPLATE = "npc_empty";

	private static void check(GameTestHelper helper, boolean condition, String message) {
		if (!condition) {
			throw new GameTestAssertException(message);
		}
	}

	private static void floor(GameTestHelper helper) {
		for (int x = 0; x < 16; x++) {
			for (int z = 0; z < 16; z++) {
				helper.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
			}
		}
	}

	private static ServerPlayer fake(GameTestHelper helper, String name) {
		ServerPlayer p = net.neoforged.neoforge.common.util.FakePlayerFactory.get(helper.getLevel(),
				new com.mojang.authlib.GameProfile(UUID.nameUUIDFromBytes(name.getBytes(java.nio.charset.StandardCharsets.UTF_8)), name));
		Vec3 at = Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(7, 2, 8)));
		p.moveTo(at.x, at.y, at.z, 0, 0);
		return p;
	}

	/* a player in the level's player list (teammates are found there) that records its chat lines */
	private record Recording(ServerPlayer player, List<Component> chat) {
		@Nullable
		TranslatableContents last() {
			return chat.isEmpty() ? null : chat.get(chat.size() - 1).getContents() instanceof TranslatableContents t ? t : null;
		}
	}

	private static Recording connected(GameTestHelper helper, String name, BlockPos rel) {
		net.minecraft.server.MinecraftServer server = helper.getLevel().getServer();
		net.minecraft.server.network.CommonListenerCookie cookie = net.minecraft.server.network.CommonListenerCookie.createInitial(
				new com.mojang.authlib.GameProfile(UUID.randomUUID(), name), false);
		List<Component> chat = new ArrayList<>();
		ServerPlayer p = new ServerPlayer(server, helper.getLevel(), cookie.gameProfile(), cookie.clientInformation()) {
			@Override
			public boolean isSpectator() {
				return false;
			}

			@Override
			public void sendSystemMessage(Component message) {
				chat.add(message);
			}
		};
		net.minecraft.network.Connection connection = new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.SERVERBOUND);
		new io.netty.channel.embedded.EmbeddedChannel(connection);
		server.getPlayerList().placeNewPlayer(connection, p, cookie);
		p.setGameMode(GameType.SURVIVAL);
		Vec3 at = Vec3.atBottomCenterOf(helper.absolutePos(rel));
		p.teleportTo(helper.getLevel(), at.x, at.y, at.z, 0, 0);
		chat.clear(); //the join messages
		return new Recording(p, chat);
	}

	private static void remove(GameTestHelper helper, Recording r) {
		helper.getLevel().getServer().getPlayerList().remove(r.player);
	}

	/* a structure entry over the test area (x 2-13, y 2-6, z 2-13) in the level's structure map */
	private static StructureEntry entry(GameTestHelper helper, String name, int value) {
		BlockPos min = helper.absolutePos(new BlockPos(2, 2, 2));
		BlockPos max = helper.absolutePos(new BlockPos(13, 6, 13));
		StructureEntry e = new StructureEntry(new StructureBB(min, max), name, value, min.getX() >> 4, min.getZ() >> 4);
		StructureMap.get(helper.getLevel()).setGeneratedAt(helper.getLevel(), min.getX(), min.getZ(), e, false);
		return e;
	}

	private static TileProtectionFlag flag(GameTestHelper helper, BlockPos rel) {
		helper.setBlock(rel, AWStructureBlocks.PROTECTION_FLAG.get());
		if (!(helper.getBlockEntity(rel) instanceof TileProtectionFlag tile)) {
			throw new GameTestAssertException("no protection flag tile at " + rel);
		}
		return tile;
	}

	private static PopulationData data(GameTestHelper helper) {
		return PopulationData.get(helper.getLevel());
	}

	private static String key(GameTestHelper helper, String name) {
		BlockPos min = helper.absolutePos(new BlockPos(2, 2, 2));
		return PopulationCap.claimKey(helper.getLevel(), min.getX(), min.getY(), min.getZ(), name);
	}

	private static AABB box(GameTestHelper helper) {
		return new AABB(Vec3.atLowerCornerOf(helper.absolutePos(new BlockPos(2, 2, 2))), Vec3.atLowerCornerOf(helper.absolutePos(new BlockPos(13, 6, 13))));
	}

	private static Object arg(TranslatableContents t, int i) {
		return t.getArgs()[i];
	}

	/* 7: a flag claim on an entry worth 1 (value 75) gives 1 conquest; the cap goes 50 -> 100; the entry is conquered */
	@GameTest(template = TEMPLATE, timeoutTicks = 40, batch = "conquestRecord")
	public static void flagClaimCountsOnce(GameTestHelper helper) {
		floor(helper);
		ServerPlayer p = fake(helper, "aw_cq_t7");
		StructureEntry e = entry(helper, "aw_cq_struct7", 75);
		check(helper, PopulationCap.capFor(helper.getLevel(), p.getUUID()) == 50, "the cap before is " + PopulationCap.capFor(helper.getLevel(), p.getUUID()));
		flag(helper, new BlockPos(7, 2, 7)).onActivatedBy(p);
		check(helper, e.getConquered(), "the entry is not conquered after the claim");
		check(helper, data(helper).conquests(p.getUUID()) == 1, "conquests after a claim worth 1: " + data(helper).conquests(p.getUUID()));
		check(helper, PopulationCap.capFor(helper.getLevel(), p.getUUID()) == 100, "the cap after is " + PopulationCap.capFor(helper.getLevel(), p.getUUID()));
		check(helper, data(helper).hasClaim(p.getUUID(), key(helper, "aw_cq_struct7")), "the claim was not stored under the entry's key");
		helper.succeed();
	}

	/* 9: a second flag in the same entry (a town with two flags) adds no second conquest */
	@GameTest(template = TEMPLATE, timeoutTicks = 40, batch = "conquestRecord")
	public static void secondFlagSameEntryNoSecondConquest(GameTestHelper helper) {
		floor(helper);
		ServerPlayer p = fake(helper, "aw_cq_t9");
		entry(helper, "aw_cq_struct9", 120);
		flag(helper, new BlockPos(4, 2, 4)).onActivatedBy(p);
		check(helper, data(helper).conquests(p.getUUID()) == 2, "the first flag (value 120) gave " + data(helper).conquests(p.getUUID()));
		TileProtectionFlag second = flag(helper, new BlockPos(11, 2, 11));
		second.onActivatedBy(p);
		check(helper, second.isPlayerOwned(), "the second flag was not claimed");
		check(helper, data(helper).conquests(p.getUUID()) == 2 && data(helper).claimCount(p.getUUID()) == 1,
				"the second flag counted again: " + data(helper).conquests(p.getUUID()) + " from " + data(helper).claimCount(p.getUUID()) + " claims");
		helper.succeed();
	}

	/* 10: an owned flag moved into another entry and right-clicked adds nothing */
	@GameTest(template = TEMPLATE, timeoutTicks = 40, batch = "conquestRecord")
	public static void ownedFlagMovedAddsNothing(GameTestHelper helper) {
		floor(helper);
		ServerPlayer claimer = fake(helper, "aw_cq_t10");
		ServerPlayer other = fake(helper, "aw_cq_t10b");
		entry(helper, "aw_cq_struct10", 150);
		TileProtectionFlag owned = flag(helper, new BlockPos(7, 2, 7));
		owned.onActivatedBy(claimer);
		CompoundTag carried = owned.saveWithoutMetadata(helper.getLevel().registryAccess());
		//the flag as carried and placed again: the same tile data, owner included
		TileProtectionFlag moved = flag(helper, new BlockPos(9, 2, 9));
		moved.loadWithComponents(carried, helper.getLevel().registryAccess());
		check(helper, moved.isPlayerOwned(), "the moved flag lost its owner");
		int before = data(helper).conquests(claimer.getUUID());
		moved.onActivatedBy(claimer);
		moved.onActivatedBy(other);
		check(helper, data(helper).conquests(claimer.getUUID()) == before && data(helper).conquests(other.getUUID()) == 0,
				"the owned flag counted: claimer " + data(helper).conquests(claimer.getUUID()) + " (before " + before + "), other " + data(helper).conquests(other.getUUID()));
		helper.succeed();
	}

	/* a stranger who claims another flag of an entry someone already holds gets no credit; the flag still becomes theirs */
	@GameTest(template = TEMPLATE, timeoutTicks = 40, batch = "conquestRecord")
	public static void strangerSecondFlagNoCredit(GameTestHelper helper) {
		floor(helper);
		ServerPlayer first = fake(helper, "aw_cq_t9s_a");
		ServerPlayer stranger = fake(helper, "aw_cq_t9s_b");
		entry(helper, "aw_cq_struct9s", 120);
		flag(helper, new BlockPos(4, 2, 4)).onActivatedBy(first);
		check(helper, data(helper).conquests(first.getUUID()) == 2, "the first claim gave " + data(helper).conquests(first.getUUID()));
		TileProtectionFlag second = flag(helper, new BlockPos(11, 2, 11));
		second.onActivatedBy(stranger);
		check(helper, second.isPlayerOwned(), "the stranger's flag was not claimed");
		check(helper, data(helper).conquests(stranger.getUUID()) == 0 && data(helper).claimCount(stranger.getUUID()) == 0,
				"the stranger got credit for a conquered entry: " + data(helper).conquests(stranger.getUUID()));
		helper.succeed();
	}

	/* /awconquest add can't overflow the granted count */
	@GameTest(template = TEMPLATE, timeoutTicks = 20, batch = "conquestRecord")
	public static void addDoesNotOverflow(GameTestHelper helper) {
		ServerPlayer p = fake(helper, "aw_cq_t14o");
		CommandSourceStack source = helper.getLevel().getServer().createCommandSourceStack().withLevel(helper.getLevel()).withSuppressedOutput();
		CommandConquest.changeLine(source, p.getGameProfile(), Integer.MAX_VALUE, false);
		CommandConquest.changeLine(source, p.getGameProfile(), Integer.MAX_VALUE, false);
		check(helper, data(helper).granted(p.getUUID()) == Integer.MAX_VALUE && data(helper).conquests(p.getUUID()) == Integer.MAX_VALUE,
				"after two max adds: granted " + data(helper).granted(p.getUUID()) + ", conquests " + data(helper).conquests(p.getUUID()));
		check(helper, PopulationCap.capFor(helper.getLevel(), p.getUUID()) == 1000, "the cap with max conquests is " + PopulationCap.capFor(helper.getLevel(), p.getUUID()));
		CommandConquest.changeLine(source, p.getGameProfile(), 0, true);
		helper.succeed();
	}

	/* 8: value 30 gives nothing (too small), 150 gives 2 (cap 150, line "counts 2"), 250 gives 3 */
	@GameTest(template = TEMPLATE, timeoutTicks = 40, batch = "conquestRecordPlayers")
	public static void worthByValue(GameTestHelper helper) {
		if (net.shadowmage.ancientwarfare.gametest.GameTestSupport.skipMockServerPlayerTestWithEpicFight(helper, "worthByValue")) {
			return;
		}
		Recording p = connected(helper, "aw_cq_t8", new BlockPos(7, 2, 8));
		try {
			UUID id = p.player.getUUID();
			PopulationCap.recordClaim(p.player, key(helper, "aw_cq_small"), 30, "aw_cq_small", "", box(helper));
			check(helper, data(helper).conquests(id) == 0, "value 30 counted " + data(helper).conquests(id));
			check(helper, p.last() != null && "guistrings.npc.pop.too_small".equals(p.last().getKey()), "no too-small line: " + p.last());
			PopulationCap.recordClaim(p.player, key(helper, "aw_cq_mid"), 150, "aw_cq_mid", "", box(helper));
			check(helper, data(helper).conquests(id) == 2 && PopulationCap.capFor(helper.getLevel(), id) == 150,
					"value 150: " + data(helper).conquests(id) + " conquests, cap " + PopulationCap.capFor(helper.getLevel(), id));
			TranslatableContents line = p.last();
			check(helper, line != null && "guistrings.npc.pop.claim_n".equals(line.getKey()) && "150".equals(String.valueOf(arg(line, 0)))
					&& "100".equals(String.valueOf(arg(line, 1))) && "2".equals(String.valueOf(arg(line, 3))), "the claim line for value 150: " + line);
			PopulationCap.recordClaim(p.player, key(helper, "aw_cq_big"), 250, "aw_cq_big", "", box(helper));
			check(helper, data(helper).conquests(id) == 5, "value 250 did not add 3: " + data(helper).conquests(id));
			PopulationCap.recordClaim(p.player, key(helper, "aw_cq_big"), 250, "aw_cq_big", "", box(helper));
			check(helper, data(helper).conquests(id) == 5 && "guistrings.npc.pop.counted".equals(p.last().getKey()), "the same entry counted twice: " + data(helper).conquests(id));
		}
		finally {
			remove(helper, p);
		}
		helper.succeed();
	}

	/* 11 + 8d: every team member is credited with the same faction and name, near or far (no reach since team credit); a non-teammate is not */
	@GameTest(template = TEMPLATE, timeoutTicks = 40, batch = "conquestRecordPlayers")
	public static void teammatesCreditedAtAnyDistance(GameTestHelper helper) {
		if (net.shadowmage.ancientwarfare.gametest.GameTestSupport.skipMockServerPlayerTestWithEpicFight(helper, "teammatesCreditedAtAnyDistance")) {
			return;
		}
		Recording claimer = connected(helper, "aw_cq_t11c", new BlockPos(7, 2, 8));
		Recording near = connected(helper, "aw_cq_t11n", new BlockPos(13 + 30, 2, 8));
		Recording far = connected(helper, "aw_cq_t11f", new BlockPos(13 + 40, 2, 8));
		Recording stranger = connected(helper, "aw_cq_t11s", new BlockPos(8, 2, 8));
		Set<UUID> team = Set.of(claimer.player.getUUID(), near.player.getUUID(), far.player.getUUID());
		ITeamViewer viewer = new ITeamViewer() {
			@Override
			public boolean areTeamMates(Level world, UUID a, UUID b, String n1, String n2) {
				return team.contains(a) && team.contains(b);
			}

			@Override
			public boolean areFriendly(Level world, UUID a, @Nullable UUID b, String n1, String n2) {
				return areTeamMates(world, a, b, n1, n2);
			}

			@Override
			public Set<ResourceLocation> getPlayerTeamNames(Level world, UUID playerId, String playerName) {
				return Set.of();
			}

			@Override
			public Set<UUID> getTeamMembers(Level world, UUID player, String playerName) {
				return team.contains(player) ? team : Set.of();
			}

			@Override
			public String getName() {
				return "aw_cq_stub";
			}
		};
		TeamViewerRegistry.registerTeamViewer(viewer);
		try {
			String k = key(helper, "aw_cq_struct11");
			List<UUID> credited = PopulationCap.recordClaim(claimer.player, k, 150, "aw_cq_struct11", "norska", box(helper));
			check(helper, credited.contains(claimer.player.getUUID()) && credited.contains(near.player.getUUID()) && credited.contains(far.player.getUUID()),
					"the claimer or a teammate was not credited: " + credited);
			check(helper, !credited.contains(stranger.player.getUUID()), "a stranger was credited");
			PopulationData.Claim mine = data(helper).lastClaims(claimer.player.getUUID(), 1).get(0);
			PopulationData.Claim theirs = data(helper).lastClaims(near.player.getUUID(), 1).get(0);
			check(helper, "norska".equals(mine.faction()) && "aw_cq_struct11".equals(mine.name()) && mine.equals(theirs), "the stored claims: " + mine + " / " + theirs);
			check(helper, data(helper).conquests(far.player.getUUID()) == 2 && data(helper).conquests(stranger.player.getUUID()) == 0, "far teammate or stranger: "
					+ data(helper).conquests(far.player.getUUID()) + " / " + data(helper).conquests(stranger.player.getUUID()));
		}
		finally {
			TeamViewerRegistry.unregisterTeamViewer(viewer);
			remove(helper, claimer);
			remove(helper, near);
			remove(helper, far);
			remove(helper, stranger);
		}
		helper.succeed();
	}

	/* 8d: the faction is the most common spawner faction of the template; a missing template gives "" */
	@GameTest(template = TEMPLATE, timeoutTicks = 20, batch = "conquestRecord")
	public static void factionFromTemplate(GameTestHelper helper) {
		StructureTemplate template = new StructureTemplate("aw_cq_faction_template", Set.of(), new net.minecraft.core.Vec3i(3, 3, 3), new net.minecraft.core.Vec3i(0, 0, 0));
		Map<Integer, net.shadowmage.ancientwarfare.structure.api.TemplateRuleBlock> rules = new HashMap<>();
		rules.put(1, spawnerRule("norska", "norska"));
		rules.put(2, spawnerRule("norska"));
		rules.put(3, spawnerRule("empire", "empire"));
		template.setBlockRules(rules);
		check(helper, "norska".equals(ConquestFaction.of(template)), "the faction is " + ConquestFaction.of(template));
		check(helper, "".equals(ConquestFaction.of("aw_cq_no_such_template")), "a missing template gave a faction");
		helper.succeed();
	}

	/* a tile rule as an advanced spawner saves it: spawn groups with entity entries whose customTag names a faction */
	private static TemplateRuleBlockTile<?> spawnerRule(String... factions) {
		TemplateRuleBlockTile<?> rule = new TemplateRuleBlockTile<>();
		CompoundTag tag = new CompoundTag();
		CompoundTag settings = new CompoundTag();
		ListTag groups = new ListTag();
		CompoundTag group = new CompoundTag();
		ListTag entities = new ListTag();
		for (String f : factions) {
			CompoundTag entity = new CompoundTag();
			CompoundTag custom = new CompoundTag();
			custom.putString("factionName", f);
			entity.put("customTag", custom);
			entities.add(entity);
		}
		group.put("entities", entities);
		groups.add(group);
		settings.put("spawnGroups", groups);
		tag.put("spawnerSettings", settings);
		rule.tag = tag;
		return rule;
	}

	/* 8c: "conquered" round-trips with the entry and the structure map; an entry saved without it loads unconquered */
	@GameTest(template = TEMPLATE, timeoutTicks = 20, batch = "conquestRecord")
	public static void conqueredIsSaved(GameTestHelper helper) {
		StructureEntry e = new StructureEntry(new StructureBB(new BlockPos(0, 0, 0), new BlockPos(5, 5, 5)), "aw_cq_saved", 100, 0, 0);
		e.setConquered();
		CompoundTag t = new CompoundTag();
		e.writeToNBT(t);
		StructureEntry back = new StructureEntry();
		back.readFromNBT(t);
		check(helper, back.getConquered(), "conquered was not saved");
		t.remove("conquered");
		StructureEntry old = new StructureEntry();
		old.readFromNBT(t);
		check(helper, !old.getConquered(), "an entry without the key loads as conquered");
		BlockPos at = helper.absolutePos(new BlockPos(1, 1, 1));
		StructureMap map = new StructureMap("aw_cq_test_map");
		StructureEntry inMap = new StructureEntry(new StructureBB(at, at.offset(4, 4, 4)), "aw_cq_saved2", 100, at.getX() >> 4, at.getZ() >> 4);
		map.setGeneratedAt(helper.getLevel(), at.getX(), at.getZ(), inMap, false);
		inMap.setConquered();
		StructureMap reloaded = new StructureMap("aw_cq_test_map");
		reloaded.readFromNBT(map.writeToNBT(new CompoundTag()));
		check(helper, reloaded.getStructureAt(helper.getLevel(), at.getX() >> 4, at.getZ() >> 4).map(StructureEntry::getConquered).orElse(false),
				"after the map's save and reload the entry is not conquered");
		helper.succeed();
	}

	/* 12: the cap stops at town_npc_cap_max: 25 conquests -> 1000 */
	@GameTest(template = TEMPLATE, timeoutTicks = 20, batch = "conquestRecord")
	public static void capStopsAtMax(GameTestHelper helper) {
		ServerPlayer p = fake(helper, "aw_cq_t12");
		data(helper).setGranted(p.getUUID(), 25);
		check(helper, PopulationCap.capFor(helper.getLevel(), p.getUUID()) == 1000, "25 conquests give a cap of " + PopulationCap.capFor(helper.getLevel(), p.getUUID()));
		data(helper).setGranted(p.getUUID(), 0);
		helper.succeed();
	}

	/* 13 (conquest part): with conquest_enabled=false a claim records nothing */
	@GameTest(template = TEMPLATE, timeoutTicks = 20, batch = "conquestRecordConfig")
	public static void conquestOffRecordsNothing(GameTestHelper helper) {
		ServerPlayer p = fake(helper, "aw_cq_t13");
		boolean enabled = AWNPCStatics.conquestEnabled;
		try {
			AWNPCStatics.conquestEnabled = false;
			List<UUID> credited = PopulationCap.recordClaim(p, key(helper, "aw_cq_struct13"), 150, "aw_cq_struct13", "", box(helper));
			check(helper, credited.isEmpty() && data(helper).conquests(p.getUUID()) == 0 && data(helper).claimCount(p.getUUID()) == 0, "a claim counted with conquest off");
		}
		finally {
			AWNPCStatics.conquestEnabled = enabled;
		}
		helper.succeed();
	}

	/* 8b: with conquest_value_steps=[10] and conquest_value_worth=[1], value 30 gives 1 */
	@GameTest(template = TEMPLATE, timeoutTicks = 20, batch = "conquestRecordConfig2")
	public static void configuredStepsCount(GameTestHelper helper) {
		ServerPlayer p = fake(helper, "aw_cq_t8b");
		try {
			PopulationCap.loadConfig(List.of(10), List.of(1));
			PopulationCap.recordClaim(p, key(helper, "aw_cq_struct8b"), 30, "aw_cq_struct8b", "", box(helper));
			check(helper, data(helper).conquests(p.getUUID()) == 1, "value 30 with steps [10] gave " + data(helper).conquests(p.getUUID()));
		}
		finally {
			PopulationCap.loadConfig(AWNPCStatics.conquestValueSteps, AWNPCStatics.conquestValueWorth);
		}
		helper.succeed();
	}

	/* 14 + 8e: /awconquest set, add, get (with the last entries) and recount change and report the values */
	@GameTest(template = TEMPLATE, timeoutTicks = 40, batch = "conquestRecord")
	public static void operatorCommands(GameTestHelper helper) {
		floor(helper);
		ServerPlayer p = fake(helper, "aw_cq_t14");
		UUID id = p.getUUID();
		com.mojang.authlib.GameProfile profile = p.getGameProfile();
		CommandSourceStack source = helper.getLevel().getServer().createCommandSourceStack().withLevel(helper.getLevel()).withSuppressedOutput();
		data(helper).addClaim(id, new PopulationData.Claim(key(helper, "a"), 2, "norska", "NorskaHall"));
		data(helper).addClaim(id, new PopulationData.Claim(key(helper, "b"), 1, "", "SmallFort"));
		CommandConquest.changeLine(source, profile, 5, true);
		check(helper, data(helper).conquests(id) == 5 && data(helper).granted(id) == 2, "set 5: " + data(helper).conquests(id) + ", granted " + data(helper).granted(id));
		CommandConquest.changeLine(source, profile, -1, false);
		check(helper, data(helper).conquests(id) == 4, "add -1: " + data(helper).conquests(id));
		CommandConquest.changeLine(source, profile, 0, true);
		check(helper, data(helper).conquests(id) == 0 && PopulationCap.capFor(helper.getLevel(), id) == 50, "set 0 with claims present: " + data(helper).conquests(id));
		CommandConquest.changeLine(source, profile, -10, false);
		check(helper, data(helper).conquests(id) == 0, "conquests went below 0: " + data(helper).conquests(id));
		CommandConquest.changeLine(source, profile, 4, true);
		List<Component> lines = CommandConquest.getLines(source, profile);
		TranslatableContents head = (TranslatableContents) lines.get(0).getContents();
		check(helper, "command.aw.conquest.get".equals(head.getKey()) && "4".equals(String.valueOf(arg(head, 1))) && "3".equals(String.valueOf(arg(head, 2)))
				&& "2".equals(String.valueOf(arg(head, 3))) && "1".equals(String.valueOf(arg(head, 4))),
				"the get line's numbers: " + java.util.Arrays.toString(head.getArgs()));
		check(helper, "250".equals(String.valueOf(arg(head, 6))), "the get line's cap: " + arg(head, 6));
		check(helper, lines.size() == 3, "get listed " + (lines.size() - 1) + " entries");
		TranslatableContents first = (TranslatableContents) lines.get(1).getContents();
		check(helper, "command.aw.conquest.entry".equals(first.getKey()) && "NorskaHall".equals(String.valueOf(arg(first, 0))) && "norska".equals(String.valueOf(arg(first, 1)))
				&& "2".equals(String.valueOf(arg(first, 2))), "the entry line: " + java.util.Arrays.toString(first.getArgs()));
		//recount: an entry of the player that is not a loaded NPC is dropped, a loaded NPC is counted
		data(helper).seen(UUID.randomUUID(), id.toString(), 1);
		NpcBase created = AWNPCEntities.createNpc(helper.getLevel(), "worker", "farmer", "");
		if (!(created instanceof NpcPlayerOwned npc)) {
			throw new GameTestAssertException("could not create a worker");
		}
		npc.setOwner(p);
		npc.setNoAi(true);
		Vec3 pos = Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(8, 2, 8)));
		npc.moveTo(pos.x, pos.y, pos.z, 0, 0);
		helper.getLevel().addFreshEntity(npc);
		check(helper, data(helper).count(id.toString()) == 2, "before recount the count is " + data(helper).count(id.toString()));
		CommandConquest.recountLine(source, profile);
		check(helper, data(helper).count(id.toString()) == 1, "after recount the count is " + data(helper).count(id.toString()));
		npc.discard();
		helper.succeed();
	}

	/* 18: the town hall strip lines and the NPC number fit 184 px in English and German at 1000 / 1000 and 19 conquests */
	@GameTest(template = TEMPLATE, timeoutTicks = 20, batch = "conquestRecord")
	public static void townHallTextsFit(GameTestHelper helper) throws Exception {
		List<String> problems = new ArrayList<>();
		for (String code : List.of("en_us", "de_de")) {
			try (java.io.InputStream in = ConquestRecordGameTests.class.getResourceAsStream("/assets/" + AncientWarfare.MOD_ID + "/lang/" + code + ".json")) {
				check(helper, in != null, "no " + code + ".json");
				com.google.gson.JsonObject lang = com.google.gson.JsonParser.parseReader(new java.io.InputStreamReader(in, java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
				Map<String, Object[]> keys = Map.of("guistrings.npc.th.idle", new Object[] {19, 1000, 1000}, "guistrings.npc.th.pop", new Object[] {1000, 1000},
						"guistrings.npc.th.idle_full", new Object[0], "guistrings.npc.th.idle_fixed", new Object[] {1000, 1000}, "guistrings.npc.th.idle2", new Object[0]);
				for (Map.Entry<String, Object[]> k : keys.entrySet()) {
					String text = String.format(lang.get(k.getKey()).getAsString(), k.getValue());
					int w = net.shadowmage.ancientwarfare.core.gametest.ConfigEntryLabelGameTests.width(text);
					if (w > 184) {
						problems.add(code + " " + k.getKey() + " \"" + text + "\" " + w + " px");
					}
				}
			}
		}
		check(helper, problems.isEmpty(), "too wide for 184 px: " + problems);
		helper.succeed();
	}
}
