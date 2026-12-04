package net.shadowmage.ancientwarfare.structure.town;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.shadowmage.ancientwarfare.core.owner.Owner;
import net.shadowmage.ancientwarfare.core.util.BlockTools;
import net.shadowmage.ancientwarfare.npc.init.AWNPCBlocks;
import net.shadowmage.ancientwarfare.npc.tile.TileCapitalHall;
import net.shadowmage.ancientwarfare.structure.AncientWarfareStructure;
import net.shadowmage.ancientwarfare.structure.config.AWStructureStatics;
import net.shadowmage.ancientwarfare.structure.gamedata.StructureEntry;
import net.shadowmage.ancientwarfare.structure.gamedata.StructureMap;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/*
 * Places the capital hall of a capital town (a town with a row in CapitalTable): beside the town's leader, found in
 * the row's piece as the advanced spawner whose entity is a faction leader of the row's faction (elite leaders first,
 * then plain ones, each nearest the row's spot first), on the nearest free cell within 4 of that spawner; else on the
 * row's spot inside the row's piece, turned with the piece exactly as the structure builder turned it; else the
 * nearest free cell around that spot; else beside the door of the town's unique building; else at the town centre. Saves the hall's position on the
 * town's structure entry, so the town gets one hall.
 */
public final class CapitalHallPlacer {
	private CapitalHallPlacer() {}

	/* how far around the spot / the unique building's door / the centre a free cell is looked for */
	public static final int SPOT_RADIUS = 4;
	public static final int DOOR_RADIUS = 4;
	public static final int CENTRE_RADIUS = 8;
	/* how far around the leader's spawner a free cell is looked for (flat), and how far up and down */
	public static final int LEADER_RADIUS = 4;
	public static final int LEADER_DY = 2;

	public enum Where {LEADER, SPOT, NEAR_SPOT, UNIQUE_DOOR, CENTRE, NONE}

	public record Result(@Nullable BlockPos pos, Where where) {
		static final Result NONE = new Result(null, Where.NONE);
	}

	/* the world cell of a cell given in the piece's own coordinates (same formula as the structure builder) */
	public static BlockPos worldCell(BlockPos pieceCell, Vec3i size, int turns, BlockPos bbMin) {
		return BlockTools.rotateInArea(pieceCell, size.getX(), size.getZ(), turns).offset(bbMin);
	}

	/* called once the town's buildings are built */
	/*
	 * capital towns recorded but not built yet: their entry exists from the start of generation while the walls and
	 * pieces (and their spawners) are still queued; no lazy hall goes there before the town's own placement
	 */
	private static final java.util.Set<StructureEntry> BUILDING = java.util.Collections.newSetFromMap(new java.util.WeakHashMap<>());

	public static void townQueued(StructureEntry entry) {
		if (CapitalTable.row(entry.getName()).isPresent()) {
			BUILDING.add(entry);
		}
	}

	/* the town at this centre column is built (its after-buildings step runs): lazy halls may go there again */
	public static void townBuilt(BlockPos centre) {
		BUILDING.removeIf(e -> e.getBB().min.getX() <= centre.getX() && centre.getX() <= e.getBB().max.getX() && e.getBB().min.getZ() <= centre.getZ() && centre.getZ() <= e.getBB().max.getZ());
	}

	public static void placeForTown(TownGenerator gen) {
		BlockPos centre = gen.townCentre();
		townBuilt(centre);
		if (!AWStructureStatics.capitalHallsEnabled) {
			return;
		}
		String town = gen.template.getTownTypeName();
		Optional<CapitalTable.Row> row = CapitalTable.row(town);
		if (row.isEmpty()) {
			return;
		}
		Level level = gen.world;
		Optional<StructureEntry> entry = StructureMap.get(level).getStructureAt(level, centre).filter(e -> e.getName().equals(town));
		if (entry.isEmpty()) {
			AncientWarfareStructure.LOG.info("Capital hall: no structure entry of {} at {}; placed later when a player enters", town, centre);
			return;
		}
		Result r = place(level, entry.get(), row.get(), gen.placedPieces);
		if (r.where() == Where.LEADER || r.where() == Where.SPOT) {
			AncientWarfareStructure.LOG.info("Capital hall of {} placed at {} ({})", town, r.pos(), r.where());
		} else {
			Optional<TownGenerator.PlacedPiece> unique = gen.placedPieces.stream().filter(TownGenerator.PlacedPiece::unique).findFirst();
			gen.placedPieces.stream().filter(p -> p.template().equals(row.get().piece())).findFirst().ifPresent(p -> {
				BlockPos spot = worldCell(row.get().spot(), p.size(), p.turns(), p.bb().min);
				AncientWarfareStructure.LOG.info("Capital hall of {}: the spot {} was not free: below {}, at {}, above {}", town, spot, level.getBlockState(spot.below()), level.getBlockState(spot), level.getBlockState(spot.above()));
			});
			AncientWarfareStructure.LOG.info("Capital hall of {} placed at {} ({}); {} pieces built, {} among them: {}, unique: {}", town, r.pos(), r.where(), gen.placedPieces.size(),
					row.get().piece(), gen.placedPieces.stream().anyMatch(p -> p.template().equals(row.get().piece())), unique.map(u -> u.template() + " door " + u.door() + " facing " + u.face()).orElse("none"));
		}
	}

	/* places the hall of this capital town from its queued pieces; NONE (nothing placed, lazy placement tries later) */
	public static Result place(Level level, StructureEntry entry, CapitalTable.Row row, List<TownGenerator.PlacedPiece> pieces) {
		Optional<TownGenerator.PlacedPiece> piece = pieces.stream().filter(p -> p.template().equals(row.piece())).findFirst();
		if (piece.isPresent()) {
			TownGenerator.PlacedPiece p = piece.get();
			BlockPos spot = worldCell(row.spot(), p.size(), p.turns(), p.bb().min);
			for (BlockPos leader : leaderSpawners(level, p.bb(), row, spot)) {
				BlockPos near = nearestFree(level, leader, LEADER_RADIUS, aroundLeader(leader), null);
				if (near != null) {
					AncientWarfareStructure.LOG.info("Capital hall of {}: beside the leader spawner at {}", entry.getName(), leader);
					return put(level, entry, near, Where.LEADER);
				}
			}
			if (isFree(level, spot)) {
				return put(level, entry, spot, Where.SPOT);
			}
			BlockPos near = nearestFree(level, spot, SPOT_RADIUS, aroundSpot(spot, SPOT_RADIUS), null);
			if (near != null) {
				return put(level, entry, near, Where.NEAR_SPOT);
			}
		}
		Optional<TownGenerator.PlacedPiece> unique = pieces.stream().filter(TownGenerator.PlacedPiece::unique).findFirst();
		if (unique.isPresent()) {
			BlockPos door = unique.get().door();
			Direction road = unique.get().face().getOpposite();
			List<BlockPos> cells = new ArrayList<>();
			for (int dy = -1; dy <= 2; dy++) {
				for (BlockPos c : BlockPos.betweenClosed(door.offset(-DOOR_RADIUS, dy, -DOOR_RADIUS), door.offset(DOOR_RADIUS, dy, DOOR_RADIUS))) {
					cells.add(c.immutable());
				}
			}
			BlockPos near = nearestFree(level, door, DOOR_RADIUS, cells, road);
			if (near != null) {
				return put(level, entry, near, Where.UNIQUE_DOOR);
			}
		}
		BlockPos centre = centreCell(level, entry);
		if (centre != null) {
			return put(level, entry, centre, Where.CENTRE);
		}
		AncientWarfareStructure.LOG.info("Capital hall of {}: no free cell found; placed later when a player enters", entry.getName());
		return Result.NONE;
	}

	/* the cells around a leader's spawner: LEADER_RADIUS flat, LEADER_DY up and down */
	private static List<BlockPos> aroundLeader(BlockPos spawner) {
		List<BlockPos> cells = new ArrayList<>();
		for (BlockPos c : BlockPos.betweenClosed(spawner.offset(-LEADER_RADIUS, -LEADER_DY, -LEADER_RADIUS), spawner.offset(LEADER_RADIUS, LEADER_DY, LEADER_RADIUS))) {
			cells.add(c.immutable());
		}
		return cells;
	}

	/* 0 for an elite faction leader, 1 for a plain one, -1 for any other entity */
	public static int leaderRank(net.minecraft.resources.ResourceLocation id) {
		net.minecraft.resources.ResourceLocation legacy = net.shadowmage.ancientwarfare.core.entity.AWEntityRegistry.LEGACY_ENTITY_IDS.getOrDefault(id, id);
		String path = legacy.getPath().replace('.', '_');
		return path.equals("faction_leader_elite") ? 0 : path.equals("faction_leader") ? 1 : -1;
	}

	/*
	 * The advanced spawners in box (loaded chunks only) that spawn a faction leader of the row's faction: elite leaders
	 * first, then plain ones, each nearest to spot first.
	 */
	public static List<BlockPos> leaderSpawners(Level level, net.shadowmage.ancientwarfare.structure.template.build.StructureBB box, CapitalTable.Row row, BlockPos spot) {
		List<BlockPos> found = new ArrayList<>();
		java.util.Map<BlockPos, Integer> rank = new java.util.HashMap<>();
		for (int cx = box.min.getX() >> 4; cx <= box.max.getX() >> 4; cx++) {
			for (int cz = box.min.getZ() >> 4; cz <= box.max.getZ() >> 4; cz++) {
				net.minecraft.world.level.chunk.LevelChunk chunk = level.getChunkSource().getChunkNow(cx, cz);
				if (chunk == null) {
					continue;
				}
				for (net.minecraft.world.level.block.entity.BlockEntity te : chunk.getBlockEntities().values()) {
					if (!(te instanceof net.shadowmage.ancientwarfare.structure.tile.TileAdvancedSpawner sp) || !box.contains(te.getBlockPos())) {
						continue;
					}
					int best = -1;
					for (var group : sp.getSettings().getSpawnGroups()) {
						for (var e : group.getEntitiesToSpawn()) {
							int r = leaderRank(e.getId());
							String faction = e.getCustomTag() == null ? "" : e.getCustomTag().getString("factionName");
							if (r >= 0 && row.leaderFaction(faction) && (best < 0 || r < best)) {
								best = r;
							}
						}
					}
					if (best >= 0) {
						BlockPos at = te.getBlockPos().immutable();
						found.add(at);
						rank.put(at, best);
					}
				}
			}
		}
		found.sort(Comparator.<BlockPos>comparingInt(rank::get).thenComparingDouble(p -> p.distSqr(spot)));
		return found;
	}

	/* the spot's own level and one lower */
	private static List<BlockPos> aroundSpot(BlockPos spot, int radius) {
		List<BlockPos> cells = new ArrayList<>();
		for (int dy = 0; dy >= -1; dy--) {
			for (BlockPos c : BlockPos.betweenClosed(spot.offset(-radius, dy, -radius), spot.offset(radius, dy, radius))) {
				cells.add(c.immutable());
			}
		}
		return cells;
	}

	/*
	 * the free cell among cells closest to origin (within radius, measured flat); with roadSide set, cells on that side
	 * of origin come first
	 */
	@Nullable
	private static BlockPos nearestFree(Level level, BlockPos origin, int radius, List<BlockPos> cells, @Nullable Direction roadSide) {
		Comparator<BlockPos> order = Comparator.comparingDouble(c -> c.distSqr(origin));
		if (roadSide != null) {
			order = Comparator.<BlockPos>comparingInt(c -> onSide(origin, c, roadSide) ? 0 : 1).thenComparing(order);
		}
		return cells.stream()
				.filter(c -> Math.max(Math.abs(c.getX() - origin.getX()), Math.abs(c.getZ() - origin.getZ())) <= radius)
				.sorted(order)
				.filter(c -> isFree(level, c))
				.findFirst().orElse(null);
	}

	private static boolean onSide(BlockPos origin, BlockPos c, Direction side) {
		return (c.getX() - origin.getX()) * side.getStepX() + (c.getZ() - origin.getZ()) * side.getStepZ() > 0;
	}

	/*
	 * The town centre: the top of the centre column of the town box (the first cell above its highest solid block), or
	 * the nearest column within CENTRE_RADIUS whose top cell passes the free-cell rule. Null when none does.
	 */
	@Nullable
	public static BlockPos centreCell(Level level, StructureEntry entry) {
		BlockPos min = entry.getBB().min;
		BlockPos max = entry.getBB().max;
		int cx = (min.getX() + max.getX()) >> 1;
		int cz = (min.getZ() + max.getZ()) >> 1;
		List<BlockPos> cells = new ArrayList<>();
		for (int dx = -CENTRE_RADIUS; dx <= CENTRE_RADIUS; dx++) {
			for (int dz = -CENTRE_RADIUS; dz <= CENTRE_RADIUS; dz++) {
				int x = cx + dx;
				int z = cz + dz;
				if (!level.hasChunk(x >> 4, z >> 4)) {
					continue; //never loads a chunk
				}
				cells.add(new BlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z), z));
			}
		}
		BlockPos origin = new BlockPos(cx, 0, cz);
		return cells.stream()
				.sorted(Comparator.comparingDouble(c -> new BlockPos(c.getX(), 0, c.getZ()).distSqr(origin)))
				.filter(c -> isFree(level, c))
				.findFirst().orElse(null);
	}

	/*
	 * The free-cell rule: the cell and the one above are air or replaceable (no fluid, no block entity: never a
	 * spawner's own cell), and the block below is solid (a full top face, or a block that stops movement, like a path).
	 */
	public static boolean isFree(Level level, BlockPos cell) {
		BlockState below = level.getBlockState(cell.below());
		return open(level, cell) && open(level, cell.above()) && (below.isFaceSturdy(level, cell.below(), Direction.UP) || below.blocksMotion());
	}

	private static boolean open(Level level, BlockPos p) {
		BlockState s = level.getBlockState(p);
		return s.canBeReplaced() && s.getFluidState().isEmpty() && level.getBlockEntity(p) == null;
	}

	private static Result put(Level level, StructureEntry entry, BlockPos cell, Where where) {
		putHall(level, entry, cell);
		return new Result(cell, where);
	}

	/*
	 * Sets the hall block at cell, saves the position on the entry, gives its tile the town and the capital area
	 * (CapitalArea: the town box made taller, holding the hall), and the town's owner if the town is claimed.
	 */
	public static void putHall(Level level, StructureEntry entry, BlockPos cell) {
		entry.setCapitalHallPos(cell);
		level.setBlock(cell, AWNPCBlocks.CAPITAL_HALL.get().defaultBlockState(), 3);
		if (level.getBlockEntity(cell) instanceof TileCapitalHall hall) {
			net.shadowmage.ancientwarfare.structure.template.build.StructureBB area = net.shadowmage.ancientwarfare.structure.util.CapitalArea.box(level, entry);
			hall.setCapital(entry.getName(), area.min, area.max);
			hall.setBorderBand(Math.min(entry.getBB().min.getY(), cell.getY()), Math.max(entry.getBB().max.getY(), cell.getY() + 2)); //the hall and its head room
			if (entry.getCapitalOwner() != null) {
				hall.setOwner(Owner.of(entry.getCapitalOwner(), entry.getCapitalOwnerName()));
				level.invalidateCapabilities(cell);
			}
		}
		if (!level.isClientSide) {
			//clients read the hall position and holder from the entry for the chest lock and the dig slow-down
			net.shadowmage.ancientwarfare.core.network.NetworkHandler.sendToAllPlayers(new net.shadowmage.ancientwarfare.structure.network.PacketStructureEntry(
					net.shadowmage.ancientwarfare.structure.gamedata.StructureMap.dim(level), entry.getChunkX(), entry.getChunkZ(), entry));
		}
	}

	/* a standing hall whose saved area is not the town's capital area (saved by an older build) gets the area */
	static void refreshArea(Level level, StructureEntry entry, BlockPos at) {
		if (level.getBlockEntity(at) instanceof TileCapitalHall hall) {
			net.shadowmage.ancientwarfare.structure.template.build.StructureBB area = net.shadowmage.ancientwarfare.structure.util.CapitalArea.box(level, entry);
			int lo = Math.min(entry.getBB().min.getY(), at.getY());
			int hi = Math.max(entry.getBB().max.getY(), at.getY() + 2);
			if (!area.min.equals(hall.getAreaMin()) || !area.max.equals(hall.getAreaMax()) || hall.getBorderMin().getY() != lo || hall.getBorderMax().getY() != hi) {
				hall.setCapital(entry.getName(), area.min, area.max);
				hall.setBorderBand(lo, hi);
			}
		}
	}

	/*
	 * Who an old conquered town's hall comes claimed for: the earliest holder of the town's conquest in the saved data
	 * (the player whose claim counted it); only when nobody holds it, the owner of the town's recorded flag.
	 */
	static Optional<Owner> preClaimHolder(Level level, StructureEntry entry) {
		BlockPos min = entry.getBB().min;
		String key = net.shadowmage.ancientwarfare.npc.gamedata.PopulationCap.claimKey(level, min.getX(), min.getY(), min.getZ(), entry.getName());
		Optional<java.util.UUID> holder = net.shadowmage.ancientwarfare.npc.gamedata.PopulationData.get(level).earliestHolder(key);
		Optional<Owner> flag = flagHolder(level, entry);
		if (holder.isPresent()) {
			return Optional.of(Owner.of(holder.get(), nameOf(level, holder.get(), flag)));
		}
		return flag;
	}

	/* a player's name: online, else the flag owner's name if it is the same player, else the server's caches, else the id */
	private static String nameOf(Level level, java.util.UUID id, Optional<Owner> flag) {
		net.minecraft.server.MinecraftServer server = level.getServer();
		net.minecraft.server.level.ServerPlayer online = server == null ? null : server.getPlayerList().getPlayer(id);
		if (online != null) {
			return online.getGameProfile().getName();
		}
		if (flag.isPresent() && id.equals(flag.get().getUUID()) && flag.get().getName() != null && !flag.get().getName().isEmpty()) {
			return flag.get().getName();
		}
		String cached = net.neoforged.neoforge.common.UsernameCache.getLastKnownUsername(id);
		if (cached != null) {
			return cached;
		}
		if (server != null && server.getProfileCache() != null) {
			Optional<com.mojang.authlib.GameProfile> profile = server.getProfileCache().get(id);
			if (profile.isPresent()) {
				return profile.get().getName();
			}
		}
		return id.toString();
	}

	/*
	 * The owner of the town's recorded protection flag; empty when its chunk is not loaded or the flag has no owner.
	 */
	static Optional<Owner> flagHolder(Level level, StructureEntry entry) {
		BlockPos flagPos = entry.getProtectionFlagPos();
		if (flagPos != null && level.hasChunkAt(flagPos) && level.getBlockEntity(flagPos) instanceof net.shadowmage.ancientwarfare.structure.tile.TileProtectionFlag flag
				&& flag.isPlayerOwned()) {
			return Optional.of(flag.getOwner());
		}
		return Optional.empty();
	}

	/*
	 * Old worlds and halls that went missing: a capital entry without a hall gets one at its centre (old towns don't
	 * know their pieces), claimed for the earliest holder of the town's conquest (else the owner of its recorded flag) when the town was conquered; a hall whose block is
	 * gone is set again with the town's owner at its position when that cell is still free, else at the nearest free
	 * cell within 4 (the entry's hall position moves with it); a block is never overwritten. Only when the
	 * chunk in question is loaded. True when a hall was placed.
	 */
	public static boolean ensureHall(Level level, StructureEntry entry) {
		if (!AWStructureStatics.capitalHallsEnabled || CapitalTable.row(entry.getName()).isEmpty()) {
			return false;
		}
		BlockPos at = entry.getCapitalHallPos();
		if (at == null) {
			if (BUILDING.contains(entry)) {
				return false; //still generating: the town places its own hall when its pieces are built
			}
			BlockPos min = entry.getBB().min;
			BlockPos max = entry.getBB().max;
			if (!level.hasChunk(((min.getX() + max.getX()) >> 1) >> 4, ((min.getZ() + max.getZ()) >> 1) >> 4)) {
				return false;
			}
			BlockPos cell = centreCell(level, entry);
			if (cell == null) {
				return false;
			}
			if (entry.getConquered() && entry.getCapitalOwner() == null) {
				//a town conquered before capitals existed: its hall comes claimed for the earliest holder of the town's
				//conquest, else for the owner of the town's flag (no conquest is recorded by this); while neither is
				//known (nobody holds the conquest, the flag's chunk is not loaded or it has no owner), no hall yet
				Optional<Owner> holder = preClaimHolder(level, entry);
				if (holder.isEmpty()) {
					return false;
				}
				entry.setCapitalOwner(holder.get().getUUID(), holder.get().getName());
			}
			putHall(level, entry, cell);
			AncientWarfareStructure.LOG.info("Capital hall of {} placed at the town centre {}", entry.getName(), cell);
			return true;
		}
		if (!level.hasChunkAt(at)) {
			return false;
		}
		if (level.getBlockState(at).is(AWNPCBlocks.CAPITAL_HALL.get())) {
			refreshArea(level, entry, at);
			return false;
		}
		BlockPos cell = at;
		if (!isFree(level, at)) {
			//something stands where the hall stood: never overwritten; the nearest free cell within 4 (loaded chunks only)
			List<BlockPos> around = aroundSpot(at, SPOT_RADIUS).stream().filter(level::hasChunkAt).toList();
			cell = nearestFree(level, at, SPOT_RADIUS, around, null);
			if (cell == null) {
				return false;
			}
		}
		putHall(level, entry, cell);
		AncientWarfareStructure.LOG.info("Capital hall of {} set again at {}", entry.getName(), cell);
		return true;
	}
}
