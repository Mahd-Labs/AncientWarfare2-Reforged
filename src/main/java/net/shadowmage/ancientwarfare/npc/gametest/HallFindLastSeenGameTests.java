package net.shadowmage.ancientwarfare.npc.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.core.owner.ITeamViewer;
import net.shadowmage.ancientwarfare.core.owner.Owner;
import net.shadowmage.ancientwarfare.core.owner.TeamViewerRegistry;
import net.shadowmage.ancientwarfare.gametest.GameTestSupport;
import net.shadowmage.ancientwarfare.gametest.OwnForcedChunks;
import net.shadowmage.ancientwarfare.npc.entity.NpcPlayerOwned;
import net.shadowmage.ancientwarfare.npc.gamedata.HallFind;
import net.shadowmage.ancientwarfare.npc.gamedata.PopulationCap;
import net.shadowmage.ancientwarfare.npc.gamedata.PopulationData;
import net.shadowmage.ancientwarfare.npc.init.AWNPCBlocks;
import net.shadowmage.ancientwarfare.npc.tile.TileTownHall;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/*
 * The town hall's NPCs tab for NPCs that are not loaded: an owned NPC that leaves its level other than by death or
 * discard keeps its last position, hall and owner in PopulationData; the hall lists it after the loaded rows as
 * "loaded" false, only for its owner or the owner's teammates (not friends); a dead NPC's entry and row go.
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class HallFindLastSeenGameTests {
	private static final String TEMPLATE = "npc_empty";
	private static final BlockPos HALL = new BlockPos(2, 2, 2);

	private static void check(boolean condition, String message) {
		if (!condition) {
			throw new GameTestAssertException(message);
		}
	}

	private static ServerPlayer player(GameTestHelper helper, String name) {
		ServerPlayer p = net.neoforged.neoforge.common.util.FakePlayerFactory.get(helper.getLevel(),
				new com.mojang.authlib.GameProfile(UUID.nameUUIDFromBytes(name.getBytes(java.nio.charset.StandardCharsets.UTF_8)), name));
		BlockPos at = helper.absolutePos(HALL.east());
		p.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
		return p;
	}

	private static TileTownHall hall(GameTestHelper helper, ServerPlayer owner) {
		for (int x = 0; x < 16; x++) {
			for (int z = 0; z < 16; z++) {
				helper.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
			}
		}
		helper.setBlock(HALL, AWNPCBlocks.TOWN_HALL.get());
		TileTownHall hall = helper.getBlockEntity(HALL);
		hall.setOwner(owner);
		return hall;
	}

	private static int bytes(CompoundTag t) {
		try {
			java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
			net.minecraft.nbt.NbtIo.write(t, new java.io.DataOutputStream(out));
			return out.size();
		} catch (java.io.IOException e) {
			return -1;
		}
	}

	private static String dim(Level level) {
		return level.dimension().location().toString();
	}

	/* the rows of a fresh list answer (a new Asks, so the 20-tick rate never drops it) */
	private static ListTag rows(TileTownHall hall, ServerPlayer asker) {
		CompoundTag reply = HallFind.list(new HallFind.Asks(), hall, asker);
		check(reply != null, "no answer to npcList");
		return reply.getList("npcRows", Tag.TAG_COMPOUND);
	}

	@Nullable
	private static CompoundTag rowOf(ListTag rows, UUID id) {
		for (int i = 0; i < rows.size(); i++) {
			CompoundTag r = rows.getCompound(i);
			if (NbtUtils.loadUUID(r.get("id")).equals(id)) {
				return r;
			}
		}
		return null;
	}

	private static boolean unloadedRow(@Nullable CompoundTag row) {
		return row != null && row.contains("loaded") && !row.getBoolean("loaded");
	}

	/* any forced chunk other than ours within 3 chunks: it would keep ours loaded (entity status FULL reaches 2 chunks out) */
	private static List<String> forcedNear(ServerLevel level, ChunkPos ours) {
		List<String> near = new ArrayList<>();
		for (long c : level.getForcedChunks()) {
			int cx = ChunkPos.getX(c), cz = ChunkPos.getZ(c);
			if ((cx != ours.x || cz != ours.z) && Math.abs(cx - ours.x) <= 3 && Math.abs(cz - ours.z) <= 3) {
				near.add(cx + "," + cz);
			}
		}
		return near;
	}

	private static final int UNLOAD_TIMEOUT = 1200;

	/*
	 * G5: a medic of this hall in a chunk this test forced far from every test box. Releasing the forceload unloads it for real
	 * (getEntity null, leave reason null); its entry then holds its block position and hall, and the list shows it as not
	 * loaded. Forced again, it loads and is a loaded row; killed, its entry and row are gone.
	 */
	@GameTest(template = TEMPLATE, timeoutTicks = UNLOAD_TIMEOUT, batch = "hallFindLastSeenUnload")
	public static void hallFindListsAnUnloadedMedicAtItsLastPosition(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		ServerPlayer owner = player(helper, "aw_lastseen_unload");
		TileTownHall hall = hall(helper, owner);
		BlockPos hallPos = helper.absolutePos(HALL);
		BlockPos base = helper.absolutePos(BlockPos.ZERO);
		ChunkPos far = new ChunkPos(new BlockPos(base.getX() - 4000, 0, base.getZ() - 4000));
		//The GameTest server does not wait between ticks: with little else running it does several ticks per millisecond,
		//so the timeout can pass while world generation 4000 blocks away is still going on. Generate the chunk and the two
		//rings that make it entity-ticking here, on the server thread, before the wait for it starts counting ticks.
		long genStart = System.currentTimeMillis();
		for (int dx = -2; dx <= 2; dx++) {
			for (int dz = -2; dz <= 2; dz++) {
				level.getChunk(far.x + dx, far.z + dz, ChunkStatus.FULL, true);
			}
		}
		System.out.println("LASTSEEN generated the 5 x 5 chunks around " + far + " in " + (System.currentTimeMillis() - genStart) + " ms");
		OwnForcedChunks forced = new OwnForcedChunks(level);
		check(forced.force(far.x, far.z), "the far chunk " + far + " was already forced");
		PopulationData data = PopulationData.get(level);
		int[] phase = {0};
		long[] mark = {level.getGameTime()};
		UUID[] id = {null};
		BlockPos[] lastPos = {null};
		long start = level.getGameTime();
		long wallAt = System.currentTimeMillis();
		//per phase: the tick and the wall time it began, for the messages and the log
		long[] phaseAt = {start, wallAt};
		int[] logged = {0};
		helper.onEachTick(() -> {
			try {
				long now = level.getGameTime();
				if (phase[0] != logged[0]) {
					System.out.println("LASTSEEN phase " + logged[0] + " took " + (now - phaseAt[0]) + " ticks, " + (System.currentTimeMillis() - phaseAt[1]) + " ms");
					logged[0] = phase[0];
					phaseAt[0] = now;
					phaseAt[1] = System.currentTimeMillis();
				}
				//fail with the state just before the framework's bare timeout would
				if (phase[0] < 5 && now - start >= UNLOAD_TIMEOUT - 20) {
					throw new GameTestAssertException("still in phase " + phase[0] + " (0 chunk, 1 loaded row, 2 unload, 3 reload, 4 death) after "
							+ (now - start) + " ticks / " + (System.currentTimeMillis() - wallAt) + " ms, " + (now - phaseAt[0]) + " ticks / "
							+ (System.currentTimeMillis() - phaseAt[1]) + " ms in it; " + unloadState(level, far, forced, id[0], data));
				}
				switch (phase[0]) {
					case 0 -> { //wait for the forced chunk, then place the medic in it
						BlockPos column = far.getMiddleBlockPosition(0);
						if (!level.isPositionEntityTicking(column)) {
							return;
						}
						int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING, column.getX(), column.getZ());
						NpcPlayerOwned medic = (NpcPlayerOwned) GameTestSupport.createNpcWithStarterGear(level, "combat", "medic", "");
						check(medic != null, "no combat.medic");
						medic.setOwner(owner);
						medic.setFoodRemaining(6000);
						medic.setNoAi(true);
						medic.moveTo(column.getX() + 0.5, y, column.getZ() + 0.5, 0, 0);
						medic.handleTownHallBroadcast(hallPos);
						check(level.addFreshEntity(medic), "medic not added");
						id[0] = medic.getUUID();
						phase[0] = 1;
					}
					case 1 -> { //loaded and counted: a loaded row; then release the forceload
						Entity e = level.getEntity(id[0]);
						if (!(e instanceof NpcPlayerOwned medic) || !data.contains(id[0])) {
							return;
						}
						CompoundTag row = rowOf(rows(hall, owner), id[0]);
						check(row != null && !row.contains("loaded"), "loaded medic's row: " + row);
						List<String> near = forcedNear(level, far);
						check(near.isEmpty(), "forced chunks next to ours keep it loaded: " + near);
						lastPos[0] = medic.blockPosition();
						forced.releaseAll();
						mark[0] = now;
						phase[0] = 2;
					}
					case 2 -> { //wait for the real unload
						if (level.getEntity(id[0]) != null) {
							return;
						}
						System.out.println("LASTSEEN unloaded " + (now - mark[0]) + " ticks after the forceload was released");
						CompoundTag entry = data.entryForTests(id[0]);
						check(entry != null, "no entry after the unload");
						check(dim(level).equals(entry.getString("dim")) && entry.getInt("x") == lastPos[0].getX() && entry.getInt("y") == lastPos[0].getY()
								&& entry.getInt("z") == lastPos[0].getZ() && entry.contains("hall") && entry.getLong("hall") == hallPos.asLong(),
								"entry " + entry + " vs medic at " + lastPos[0] + " of hall " + hallPos);
						System.out.println("LASTSEEN entry " + entry + " " + bytes(entry) + " bytes as saved (uncompressed NBT)");
						CompoundTag row = rowOf(rows(hall, owner), id[0]);
						check(unloadedRow(row), "unloaded medic's row: " + row);
						check(row.getInt("x") == lastPos[0].getX() && row.getInt("y") == lastPos[0].getY() && row.getInt("z") == lastPos[0].getZ()
								&& "combat".equals(row.getString("type")) && "medic".equals(row.getString("sub")), "row " + row + " vs " + lastPos[0]);
						check(forced.force(far.x, far.z), "could not force the chunk again");
						mark[0] = now;
						phase[0] = 3;
					}
					case 3 -> { //loaded again: a loaded row only; then kill it
						Entity e = level.getEntity(id[0]);
						if (!(e instanceof NpcPlayerOwned medic)) {
							return;
						}
						ListTag rows = rows(hall, owner);
						int mine = 0;
						for (int i = 0; i < rows.size(); i++) {
							if (NbtUtils.loadUUID(rows.getCompound(i).get("id")).equals(id[0])) {
								mine++;
							}
						}
						CompoundTag row = rowOf(rows, id[0]);
						check(mine == 1 && !row.contains("loaded"), "reloaded medic: " + mine + " rows, " + row);
						medic.kill();
						phase[0] = 4;
					}
					case 4 -> { //dead and removed: entry and row gone
						if (level.getEntity(id[0]) != null) {
							return;
						}
						check(data.entryForTests(id[0]) == null, "entry kept after death: " + data.entryForTests(id[0]));
						check(rowOf(rows(hall, owner), id[0]) == null, "row kept after death");
						forced.releaseAll();
						phase[0] = 5;
						helper.succeed();
					}
					default -> {
					}
				}
			} catch (RuntimeException ex) {
				forced.releaseAll();
				if (id[0] != null) {
					Entity e = level.getEntity(id[0]);
					if (e != null) {
						e.discard();
					}
					data.remove(id[0]);
				}
				throw ex;
			}
		});
	}

	/* the far chunk's and the medic's state, for a failure message */
	private static String unloadState(ServerLevel level, ChunkPos far, OwnForcedChunks forced, @Nullable UUID id, PopulationData data) {
		BlockPos column = far.getMiddleBlockPosition(0);
		return "far chunk " + far + " forced by this test " + forced.owned().contains(far.toLong()) + ", forced " + level.getForcedChunks().contains(far.toLong())
				+ ", entitiesLoaded " + level.areEntitiesLoaded(far.toLong()) + ", entityTicking " + level.isPositionEntityTicking(column)
				+ " [" + level.getChunkSource().getChunkDebugData(far) + "]; forced near " + forcedNear(level, far)
				+ "; medic " + (id == null ? "not placed" : (level.getEntity(id) != null ? "loaded" : "not loaded") + ", counted " + data.contains(id)
				+ ", entry " + data.entryForTests(id));
	}

	/* a stub team: members by id; friends are friendly but not members */
	private static ITeamViewer stub(Set<UUID> members, Set<UUID> friends) {
		return new ITeamViewer() {
			@Override
			public boolean areTeamMates(Level world, UUID a, UUID b, String n1, String n2) {
				return members.contains(a) && members.contains(b);
			}

			@Override
			public boolean areFriendly(Level world, UUID a, @Nullable UUID b, String n1, String n2) {
				return areTeamMates(world, a, b, n1, n2) || (members.contains(a) && friends.contains(b)) || (friends.contains(a) && members.contains(b));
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
				return "aw_lastseen_stub";
			}
		};
	}

	/*
	 * G8: an unloaded NPC of the owner: the owner and a teammate see its row; a friend (who may open the hall, but has no
	 * command rights) and a stranger do not
	 */
	@GameTest(template = TEMPLATE, batch = "hallFindLastSeenAsker")
	public static void hallFindShowsUnloadedNpcsToTeammatesNotFriends(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		ServerPlayer owner = player(helper, "aw_lastseen_owner");
		ServerPlayer mate = player(helper, "aw_lastseen_mate");
		ServerPlayer friend = player(helper, "aw_lastseen_friend");
		ServerPlayer stranger = player(helper, "aw_lastseen_stranger");
		TileTownHall hall = hall(helper, owner);
		BlockPos hallPos = helper.absolutePos(HALL);
		PopulationData data = PopulationData.get(level);
		UUID npc = UUID.nameUUIDFromBytes("aw_lastseen_asker_npc".getBytes(java.nio.charset.StandardCharsets.UTF_8));
		ITeamViewer viewer = stub(Set.of(owner.getUUID(), mate.getUUID()), Set.of(friend.getUUID()));
		TeamViewerRegistry.registerTeamViewer(viewer);
		try {
			long now = PopulationCap.now(level);
			data.seen(npc, PopulationData.ownerKey(new Owner(owner)), now);
			data.left(npc, dim(level), hallPos.offset(300, 0, -40), hallPos, owner.getGameProfile().getName(), "combat", "medic", "", now);
			check(hall.isOwner(friend), "the friend cannot open the hall (the stub's friendship did not take)");
			check(unloadedRow(rowOf(rows(hall, owner), npc)), "the owner does not see the unloaded row");
			check(unloadedRow(rowOf(rows(hall, mate), npc)), "the teammate does not see the unloaded row");
			check(rowOf(rows(hall, friend), npc) == null, "the friend sees the unloaded row");
			check(rowOf(rows(hall, stranger), npc) == null, "a stranger sees the unloaded row");
		} finally {
			TeamViewerRegistry.unregisterTeamViewer(viewer);
			data.remove(npc);
		}
		helper.succeed();
	}

	/*
	 * the save: a last position survives write and read; an entry saved before positions were kept (no "dim") loads, is still
	 * counted and is not listed; an entry of another hall or dimension is not listed
	 */
	@GameTest(template = TEMPLATE)
	public static void hallFindLastSeenSaveFormat(GameTestHelper helper) {
		BlockPos hallPos = new BlockPos(100, 64, -200);
		UUID a = UUID.randomUUID(), old = UUID.randomUUID(), other = UUID.randomUUID();
		PopulationData p = new PopulationData("aw_lastseen_save");
		p.seen(a, "11111111-2222-3333-4444-555555555555", 10);
		p.left(a, "minecraft:overworld", new BlockPos(400, 70, -250), hallPos, "Steve", "combat", "medic", "Sister Hildegard", 20);
		p.seen(other, "11111111-2222-3333-4444-555555555555", 10);
		p.left(other, "minecraft:the_nether", new BlockPos(1, 2, 3), hallPos, "Steve", "combat", "soldier", "", 20);
		CompoundTag saved = p.writeToNBT(new CompoundTag());
		CompoundTag oldEntry = new CompoundTag();
		oldEntry.putUUID("id", old);
		oldEntry.putString("owner", "11111111-2222-3333-4444-555555555555");
		oldEntry.putLong("lastSeen", 5);
		saved.getList("npcs", Tag.TAG_COMPOUND).add(oldEntry);
		PopulationData q = new PopulationData("aw_lastseen_save2");
		q.readFromNBT(saved);
		check(q.count("11111111-2222-3333-4444-555555555555") == 3, "count after load " + q.count("11111111-2222-3333-4444-555555555555"));
		List<PopulationData.LastSeen> here = q.lastSeenOfHall("minecraft:overworld", hallPos);
		check(here.size() == 1 && here.get(0).id().equals(a), "listed: " + here);
		PopulationData.LastSeen s = here.get(0);
		check(s.pos().equals(new BlockPos(400, 70, -250)) && "Steve".equals(s.ownerName()) && "medic".equals(s.sub()) && "Sister Hildegard".equals(s.name())
				&& s.lastSeen() == 20, "read back: " + s);
		check(q.lastSeenOfHall("minecraft:overworld", hallPos.east()).isEmpty(), "listed for another hall");
		System.out.println("LASTSEEN saved entry bytes (uncompressed NBT): with position and name " + bytes(q.entryForTests(a)) + ", old " + bytes(q.entryForTests(old)));
		helper.succeed();
	}
}
