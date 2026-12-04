package net.shadowmage.ancientwarfare.npc.xmod;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.AABB;

import javax.annotation.Nullable;
import java.util.Optional;

/*
 * Port notes: everything the NPC module asks of the (unported) structure module. NONE behaves like "structure module
 * absent". Every method names the 1.12 code it stands for.
 */
public interface IStructureHooks {
	IStructureHooks NONE = new IStructureHooks() {};

	/*
	 * NpcFaction.despawnEntity: if the entity has CapabilityRespawnData.RESPAWN_DATA_CAPABILITY ->
	 * SpawnerHelper.createSpawner(respawnData, world)
	 */
	default void createRespawnSpawner(Entity entity, Level level) {
	}

	/*
	 * EventHandler.preventHostileSpawnsInStructures:
	 * AWGameData.getPerWorldData(world, StructureMap.class).shouldPreventSpawnAtPos(world, pos)
	 *  || AWGameData.getPerWorldData(world, TownMap.class).shouldPreventSpawnAtPos(world, pos)
	 */
	default boolean shouldPreventSpawnAtPos(Level level, BlockPos pos) {
		return false;
	}

	/* the population cap: structures or towns generate (enable_world_generation and structure or town generation on) */
	default boolean structureGenerationOn() {
		return false;
	}

	/*
	 * EventHandler.onChestClicked / playerDigSpeed:
	 * AWGameData.getPerWorldData(world, StructureMap.class).getStructureAt(world, pos)
	 */
	default Optional<IStructureEntry> getStructureAt(Level level, BlockPos pos) {
		return Optional.empty();
	}

	/* EventHandler.isLockedContainer: te instanceof ISpecialLootContainer */
	default boolean isSpecialLootContainer(BlockEntity te) {
		return false;
	}

	/* EventHandler.shouldBlockSlowDownDigging: block == AWStructureBlocks.ADVANCED_SPAWNER */
	default boolean isAdvancedSpawner(Block block) {
		return false;
	}

	/*
	 * ItemCoin.METALS_TO_BLOCKS: AWStructureBlocks.COIN_STACK_ANCIENT / _GOLD / _SILVER / _COPPER
	 * (metal = "ancient", "gold", "silver", "copper"); null = block not available
	 */
	@Nullable
	default Block getCoinStackBlock(String metal) {
		return null;
	}

	/* ItemCoin.onItemUse: AWStructureSounds.COIN_STACK_INTERACT */
	@Nullable
	default SoundEvent getCoinStackInteractSound() {
		return null;
	}

	/*
	 * AWNPCItems.addFactionBlocks: AWStructureBlocks.PROTECTION_FLAG.addFlagDefinition(new BlockFlag.FlagDefinition(name))
	 * and AWStructureBlocks.DECORATIVE_FLAG.addFlagDefinition(...)
	 */
	default void addFlagDefinition(String factionName) {
	}

	/*
	 * AWNPCItems.addFactionBlocks: if Item.getItemFromBlock(block) instanceof ItemBlockColored ->
	 * ((ItemBlockColored) itemBlock).addCustomItemTag(tag)   (tag already has "unlocalizedNamePart" = "faction")
	 */
	default void addThemedBlockItemTag(Block block, CompoundTag tag) {
	}

	/*
	 * The town hall's structures tab: the structure map's entries near a block column (StructureMap.getEntriesNear with
	 * expandBySize), in the level's dimension. Reads the saved map only, loads no chunk.
	 */
	default java.util.List<StructureInfo> structuresNear(Level level, int x, int z, int chunkRadius) {
		return java.util.List.of();
	}

	/* a town hall placed in a structure: the structure map entry whose box holds the block (StructureMap.getStructureAt) */
	default Optional<StructureInfo> structureInfoAt(Level level, BlockPos pos) {
		return Optional.empty();
	}

	/* the protection flag tile at flagPos has an owner whose team rule (Owner.playerHasCommandPermissions) admits this player */
	default boolean flagOwnerCommands(Level level, BlockPos flagPos, java.util.UUID player, String playerName) {
		return false;
	}

	/*
	 * Any owned protection flag inside the box (min..max, loaded chunks only) whose owner's team rule admits this player:
	 * a structure with several flags is held through whichever flag was claimed, not only the one the map records.
	 */
	default boolean anyFlagCommands(Level level, BlockPos min, BlockPos max, java.util.UUID player, String playerName) {
		return false;
	}

	/*
	 * Faction capitals: the capital town whose box holds pos (the structure map entry at pos, when its name is a row of
	 * the capital table).
	 */
	default Optional<CapitalInfo> capitalAt(Level level, BlockPos pos) {
		return Optional.empty();
	}

	/* the recruit unit a capital town trains (knight, warband, wizard, sapper), "" for none or no capital town */
	default String recruitKindOf(String town) {
		return "";
	}

	/* the Claim button of a capital hall, pressed by this player (CapitalClaim.tryClaim) */
	default ClaimResult claimCapital(net.minecraft.server.level.ServerPlayer player, BlockPos hallPos) {
		return ClaimResult.IGNORED;
	}

	/*
	 * A capital town: its template name, its conquest key (PopulationCap.claimKey of the entry), the entry's value and box,
	 * who claimed it and the claimer's name ("" while unclaimed), and where its hall stands (empty while none is placed).
	 */
	record CapitalInfo(String town, String key, int value, BlockPos min, BlockPos max, Optional<java.util.UUID> owner, String ownerName,
			Optional<BlockPos> hallPos) {
	}

	/*
	 * What a claim press did: claimed, or refused with the two lines for the screen's strip (both null: ignored, nothing
	 * to show).
	 */
	record ClaimResult(boolean claimed, @Nullable net.minecraft.network.chat.Component line1, @Nullable net.minecraft.network.chat.Component line2) {
		public static final ClaimResult IGNORED = new ClaimResult(false, null, null);

		public static ClaimResult refused(net.minecraft.network.chat.Component line1, @Nullable net.minecraft.network.chat.Component line2) {
			return new ClaimResult(false, line1, line2);
		}
	}

	/* a structure map entry as the town hall reads it; flagPos is BlockPos.ZERO for a structure without a flag */
	record StructureInfo(String name, int value, BlockPos flagPos, boolean conquered, BlockPos min, BlockPos max) {
	}

	/* StructureEntry as far as EventHandler needs it */
	interface IStructureEntry {
		/* StructureEntry.getBB().getAABB() */
		AABB getAABB();

		/*
		 * a capital town with its hall, or a structure with a protection flag (saved record, else the loaded chunks)
		 */
		boolean hasProtectionFlag(Level level);

		/*
		 * a capital town with its hall: the hall is not held by the player's side. Any other structure: some flag of it
		 * (its saved flag record) is not claimed by the player or his side. false when there is no flag
		 */
		boolean flagProtectsAgainst(Level level, Player player);

		/* the action bar line for a player the protection keeps out: how to get in */
		net.minecraft.network.chat.Component lockLine(Level level, Player player);
	}
}
