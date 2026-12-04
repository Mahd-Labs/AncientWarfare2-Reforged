package net.shadowmage.ancientwarfare.structure;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.AABB;
import net.shadowmage.ancientwarfare.core.gamedata.AWGameData;
import net.shadowmage.ancientwarfare.core.util.WorldTools;
import net.shadowmage.ancientwarfare.npc.xmod.IStructureHooks;
import net.shadowmage.ancientwarfare.npc.xmod.NpcXmod;
import net.shadowmage.ancientwarfare.structure.block.BlockFlag;
import net.shadowmage.ancientwarfare.structure.gamedata.StructureEntry;
import net.shadowmage.ancientwarfare.structure.gamedata.StructureMap;
import net.shadowmage.ancientwarfare.structure.gamedata.TownMap;
import net.shadowmage.ancientwarfare.structure.init.AWStructureBlocks;
import net.shadowmage.ancientwarfare.structure.init.AWStructureSounds;
import net.shadowmage.ancientwarfare.structure.item.ItemBlockColored;
import net.shadowmage.ancientwarfare.structure.tile.ISpecialLootContainer;
import net.shadowmage.ancientwarfare.structure.tile.TileProtectionFlag;
import net.shadowmage.ancientwarfare.structure.util.CapabilityRespawnData;
import net.shadowmage.ancientwarfare.structure.util.SpawnerHelper;

import javax.annotation.Nullable;
import java.util.Optional;

/*
 * Port notes: the structure side of the cross module hooks: what the NPC module asks of the
 * structure module (npc.xmod.IStructureHooks; every method is the 1.12 code named in the interface javadoc) and the
 * two hooks core left for this module (BlockTools skippable blocks, CommandUtils block export). Installed from
 * AncientWarfareStructure.init.
 */
public final class StructureHooks implements IStructureHooks {
	private StructureHooks() {}

	static void install() {
		NpcXmod.setStructureHooks(new StructureHooks());
		StructureCoreHooks.install();
	}

	@Override
	public void createRespawnSpawner(Entity entity, Level level) {
		if (CapabilityRespawnData.has(entity)) {
			CapabilityRespawnData.get(entity).ifPresent(respawnData -> SpawnerHelper.createSpawner(respawnData, level));
		}
	}

	@Override
	public boolean structureGenerationOn() {
		return net.shadowmage.ancientwarfare.structure.config.AWStructureStatics.enableWorldGen
				&& (net.shadowmage.ancientwarfare.structure.config.AWStructureStatics.enableStructureGeneration
				|| net.shadowmage.ancientwarfare.structure.config.AWStructureStatics.enableTownGeneration);
	}

	@Override
	public boolean shouldPreventSpawnAtPos(Level level, BlockPos pos) {
		if (level.isClientSide) {
			return false;
		}
		return StructureMap.get(level).shouldPreventSpawnAtPos(level, pos)
				|| AWGameData.INSTANCE.getPerWorldData(level, TownMap.class).shouldPreventSpawnAtPos(level, pos);
	}

	@Override
	public Optional<IStructureEntry> getStructureAt(Level level, BlockPos pos) {
		return StructureMap.get(level).getStructureAt(level, pos).map(Entry::new);
	}

	@Override
	public java.util.List<StructureInfo> structuresNear(Level level, int x, int z, int chunkRadius) {
		java.util.List<StructureInfo> ret = new java.util.ArrayList<>();
		for (StructureEntry e : StructureMap.get(level).getEntriesNear(level, x, z, chunkRadius, true, new java.util.LinkedHashSet<>())) {
			ret.add(info(e));
		}
		return ret;
	}

	@Override
	public Optional<StructureInfo> structureInfoAt(Level level, BlockPos pos) {
		return StructureMap.get(level).getStructureAt(level, pos).map(StructureHooks::info);
	}

	@Override
	public boolean flagOwnerCommands(Level level, BlockPos flagPos, java.util.UUID player, String playerName) {
		return WorldTools.getTile(level, flagPos, TileProtectionFlag.class)
				.map(t -> t.getOwner().playerHasCommandPermissions(level, player, playerName)).orElse(false);
	}

	@Override
	public boolean anyFlagCommands(Level level, BlockPos min, BlockPos max, java.util.UUID player, String playerName) {
		for (int cx = min.getX() >> 4; cx <= max.getX() >> 4; cx++) {
			for (int cz = min.getZ() >> 4; cz <= max.getZ() >> 4; cz++) {
				net.minecraft.world.level.chunk.LevelChunk chunk = level.getChunkSource().getChunkNow(cx, cz);
				if (chunk == null) {
					continue;
				}
				for (net.minecraft.world.level.block.entity.BlockEntity te : chunk.getBlockEntities().values()) {
					BlockPos p = te.getBlockPos();
					if (te instanceof TileProtectionFlag flag && flag.isPlayerOwned() && p.getX() >= min.getX() && p.getX() <= max.getX()
							&& p.getY() >= min.getY() && p.getY() <= max.getY() && p.getZ() >= min.getZ() && p.getZ() <= max.getZ()
							&& flag.getOwner().playerHasCommandPermissions(level, player, playerName)) {
						return true;
					}
				}
			}
		}
		return false;
	}

	@Override
	public String recruitKindOf(String town) {
		return net.shadowmage.ancientwarfare.structure.town.CapitalTable.row(town).map(net.shadowmage.ancientwarfare.structure.town.CapitalTable.Row::path).orElse("");
	}

	@Override
	public Optional<CapitalInfo> capitalAt(Level level, BlockPos pos) {
		if (level.isClientSide) {
			return Optional.empty();
		}
		return net.shadowmage.ancientwarfare.structure.util.CapitalClaim.capitalEntryAt(level, pos).map(e -> capitalInfo(level, e));
	}

	@Override
	public ClaimResult claimCapital(net.minecraft.server.level.ServerPlayer player, BlockPos hallPos) {
		return net.shadowmage.ancientwarfare.structure.util.CapitalClaim.tryClaim(player, hallPos);
	}

	/* min and max are the capital area (CapitalArea); the key is made from the entry's own box */
	public static CapitalInfo capitalInfo(Level level, StructureEntry e) {
		BlockPos min = e.getBB().min;
		net.shadowmage.ancientwarfare.structure.template.build.StructureBB area = net.shadowmage.ancientwarfare.structure.util.CapitalArea.box(level, e);
		return new CapitalInfo(e.getName(), net.shadowmage.ancientwarfare.npc.gamedata.PopulationCap.claimKey(level, min.getX(), min.getY(), min.getZ(), e.getName()),
				e.getValue(), area.min, area.max, Optional.ofNullable(e.getCapitalOwner()), e.getCapitalOwnerName(), Optional.ofNullable(e.getCapitalHallPos()));
	}

	private static StructureInfo info(StructureEntry e) {
		return new StructureInfo(e.getName(), e.getValue(), e.getProtectionFlagPos(), e.getConquered(), e.getBB().min, e.getBB().max);
	}

	@Override
	public boolean isSpecialLootContainer(BlockEntity te) {
		return te instanceof ISpecialLootContainer;
	}

	@Override
	public boolean isAdvancedSpawner(Block block) {
		return block == AWStructureBlocks.ADVANCED_SPAWNER.get();
	}

	@Nullable
	@Override
	public Block getCoinStackBlock(String metal) {
		switch (metal) {
			case "ancient":
				return AWStructureBlocks.COIN_STACK_ANCIENT.get();
			case "gold":
				return AWStructureBlocks.COIN_STACK_GOLD.get();
			case "silver":
				return AWStructureBlocks.COIN_STACK_SILVER.get();
			case "copper":
				return AWStructureBlocks.COIN_STACK_COPPER.get();
			default:
				return null;
		}
	}

	@Nullable
	@Override
	public SoundEvent getCoinStackInteractSound() {
		return AWStructureSounds.COIN_STACK_INTERACT.get();
	}

	@Override
	public void addFlagDefinition(String factionName) {
		AWStructureBlocks.PROTECTION_FLAG.get().addFlagDefinition(new BlockFlag.FlagDefinition(factionName));
		AWStructureBlocks.DECORATIVE_FLAG.get().addFlagDefinition(new BlockFlag.FlagDefinition(factionName));
	}

	@Override
	public void addThemedBlockItemTag(Block block, CompoundTag tag) {
		if (block.asItem() instanceof ItemBlockColored) {
			((ItemBlockColored) block.asItem()).addCustomItemTag(tag);
		}
	}

	private static final class Entry implements IStructureEntry {
		private final StructureEntry structure;

		private Entry(StructureEntry structure) {
			this.structure = structure;
		}

		@Override
		public AABB getAABB() {
			return structure.getBB().getAABB();
		}

		@Override
		public boolean hasProtectionFlag(Level level) {
			return hasProtection(level, structure);
		}

		@Override
		public boolean flagProtectsAgainst(Level level, Player player) {
			return protectsAgainst(level, structure, player);
		}

		@Override
		public net.minecraft.network.chat.Component lockLine(Level level, Player player) {
			//English fallbacks: a client without these keys (an older version) shows English instead of the raw key
			if (capitalWithHall(structure)) {
				if (structure.getCapitalOwner() != null) {
					return net.minecraft.network.chat.Component.translatableWithFallback("guistrings.capital.taken", "This capital belongs to %s.", structure.getCapitalOwnerName());
				}
				return net.minecraft.network.chat.Component.translatableWithFallback("gui.ancientwarfarenpc.locked_claim_hall", "Claim this town at its capital hall to open this.");
			}
			return net.minecraft.network.chat.Component.translatableWithFallback("gui.ancientwarfarenpc.locked_claim_flags", "Claim every flag of this place to open this. %s left.",
					flagsLeftFor(level, structure, player));
		}
	}

	/* the structure's flags not claimed by the player or a side friendly to him (record, else the loaded chunks) */
	public static int flagsLeftFor(Level level, StructureEntry e, Player player) {
		int left = 0;
		if (e.hasFlagRecord()) {
			for (net.shadowmage.ancientwarfare.core.owner.Owner owner : e.getFlagOwners()) {
				if (!owner.isOwnerOrSameTeamOrFriend(player)) {
					left++;
				}
			}
			return left;
		}
		for (TileProtectionFlag flag : flagsOf(level, e)) {
			if (flag.shouldProtectAgainst(player)) {
				left++;
			}
		}
		return left;
	}

	/* a capital town with its hall, or a structure with a protection flag (its saved record, else the loaded chunks) */
	public static boolean hasProtection(Level level, StructureEntry e) {
		return capitalWithHall(e) || e.hasFlagRecord() || !flagsOf(level, e).isEmpty();
	}

	/*
	 * Any structure: open to a player when every one of its flags is claimed by him or a side friendly to him (owner,
	 * teammates, allies, friends), by the flags' last known claims (also for flags in unloaded chunks). Only an entry
	 * without a record (a client of an older server, a world from before the record) reads the flags in the loaded chunks.
	 * A capital town with its hall is protected even without flags, and also opens to a player the hall holder is
	 * friendly to (the same check the flags use).
	 */
	public static boolean protectsAgainst(Level level, StructureEntry e, Player player) {
		if (capitalWithHall(e)) {
			java.util.UUID holder = e.getCapitalOwner();
			if (holder != null && net.shadowmage.ancientwarfare.core.owner.Owner.of(holder, e.getCapitalOwnerName()).isOwnerOrSameTeamOrFriend(player)) {
				return false;
			}
			return !allFlagsOpenFor(level, e, player);
		}
		return hasAnyFlag(level, e) && !allFlagsOpenFor(level, e, player);
	}

	private static boolean hasAnyFlag(Level level, StructureEntry e) {
		return e.hasFlagRecord() || !flagsOf(level, e).isEmpty();
	}

	/* at least one flag, and every flag claimed by the player or a side friendly to him */
	private static boolean allFlagsOpenFor(Level level, StructureEntry e, Player player) {
		if (e.hasFlagRecord()) {
			for (net.shadowmage.ancientwarfare.core.owner.Owner owner : e.getFlagOwners()) {
				if (!owner.isOwnerOrSameTeamOrFriend(player)) {
					return false;
				}
			}
			return true;
		}
		java.util.List<TileProtectionFlag> flags = flagsOf(level, e);
		if (flags.isEmpty()) {
			return false;
		}
		for (TileProtectionFlag flag : flags) {
			if (flag.shouldProtectAgainst(player)) {
				return false;
			}
		}
		return true;
	}

	private static boolean capitalWithHall(StructureEntry e) {
		return e.getCapitalHallPos() != null && net.shadowmage.ancientwarfare.structure.town.CapitalTable.row(e.getName()).isPresent();
	}

	/*
	 * The protection flags of a structure in the loaded chunks: inside its box and in no other entry found first there
	 * (a smaller structure inside a bigger box keeps its own flags). Only used when the entry has no flag record.
	 */
	public static java.util.List<TileProtectionFlag> flagsOf(Level level, StructureEntry entry) {
		java.util.List<TileProtectionFlag> flags = new java.util.ArrayList<>();
		BlockPos min = entry.getBB().min;
		BlockPos max = entry.getBB().max;
		StructureMap map = StructureMap.get(level);
		for (int cx = min.getX() >> 4; cx <= max.getX() >> 4; cx++) {
			for (int cz = min.getZ() >> 4; cz <= max.getZ() >> 4; cz++) {
				net.minecraft.world.level.chunk.LevelChunk chunk = level.getChunkSource().getChunkNow(cx, cz);
				if (chunk == null) {
					continue;
				}
				for (BlockEntity te : chunk.getBlockEntities().values()) {
					if (te instanceof TileProtectionFlag flag && !te.isRemoved() && entry.getBB().contains(te.getBlockPos())
							&& map.getStructureAt(level, te.getBlockPos()).map(e -> e == entry).orElse(false)) {
						flags.add(flag);
					}
				}
			}
		}
		return flags;
	}
}
