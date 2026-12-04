package net.shadowmage.ancientwarfare.structure.network;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import net.shadowmage.ancientwarfare.core.network.PacketBase;
import net.shadowmage.ancientwarfare.npc.event.EventHandler;

import java.util.Arrays;

/*
 * The generated containers of one chunk (the server's "generatedInventory" mark, set when a structure placed them),
 * all of them: the client puts the same mark on its own block entities at these positions and takes it off every other
 * one of the chunk, so its chest lock and dig slow-down give the server's answer. A block entity replaced later is a
 * new one without the mark. Optional payload: a client without it joins and keeps its own answer.
 */
public class PacketLockedContainers extends PacketBase {
	private int cx;
	private int cz;
	private long[] positions = new long[0];

	public PacketLockedContainers() {}

	public PacketLockedContainers(int cx, int cz, long[] positions) {
		this.cx = cx;
		this.cz = cz;
		this.positions = positions.clone();
	}

	public int getChunkX() {
		return cx;
	}

	public int getChunkZ() {
		return cz;
	}

	public long[] getPositions() {
		return positions.clone();
	}

	@Override
	protected void writeToStream(RegistryFriendlyByteBuf data) {
		data.writeInt(cx);
		data.writeInt(cz);
		data.writeLongArray(positions);
	}

	@Override
	protected void readFromStream(RegistryFriendlyByteBuf data) {
		cx = data.readInt();
		cz = data.readInt();
		positions = data.readLongArray();
	}

	@Override
	protected void execute(Player player) {
		Level level = player.level();
		if (level != null && level.isClientSide) {
			apply(level, cx, cz, positions);
		}
	}

	/* marks exactly the listed block entities of the chunk, unmarks the others; a chunk not loaded here is skipped */
	public static void apply(Level level, int cx, int cz, long[] positions) {
		LevelChunk chunk = level.getChunkSource().getChunkNow(cx, cz);
		if (chunk == null) {
			return;
		}
		long[] sorted = positions.clone();
		Arrays.sort(sorted);
		for (BlockEntity te : chunk.getBlockEntities().values()) {
			boolean marked = Arrays.binarySearch(sorted, te.getBlockPos().asLong()) >= 0;
			if (marked) {
				te.getPersistentData().putBoolean(EventHandler.GENERATED_INVENTORY_TAG, true);
			} else if (isMarked(te)) {
				te.getPersistentData().remove(EventHandler.GENERATED_INVENTORY_TAG);
			}
		}
	}

	/* the marked block entities of a chunk (server), sorted */
	public static long[] markedIn(LevelChunk chunk) {
		return chunk.getBlockEntities().values().stream().filter(PacketLockedContainers::isMarked)
				.mapToLong(te -> te.getBlockPos().asLong()).sorted().toArray();
	}

	/*
	 * the block entity has the mark. Read without getPersistentData, which would add an empty NeoForgeData tag to every
	 * block entity of the chunk (it is saved with them). The field is read through NeoForge's reflection helper, with
	 * getPersistentData as the fallback.
	 */
	private static final java.lang.reflect.Field PERSISTENT_DATA = persistentDataField();

	@javax.annotation.Nullable
	private static java.lang.reflect.Field persistentDataField() {
		try {
			return net.neoforged.fml.util.ObfuscationReflectionHelper.findField(BlockEntity.class, "customPersistentData");
		}
		catch (RuntimeException e) {
			net.shadowmage.ancientwarfare.structure.AncientWarfareStructure.LOG.warn("Block entity data field not found, locked containers are read through getPersistentData: {}", e.toString());
			return null;
		}
	}

	public static boolean isMarked(BlockEntity te) {
		if (PERSISTENT_DATA != null) {
			try {
				net.minecraft.nbt.CompoundTag data = (net.minecraft.nbt.CompoundTag) PERSISTENT_DATA.get(te);
				return data != null && data.getBoolean(EventHandler.GENERATED_INVENTORY_TAG);
			}
			catch (IllegalAccessException e) {
				//fall through
			}
		}
		return te.getPersistentData().getBoolean(EventHandler.GENERATED_INVENTORY_TAG);
	}

	public static PacketLockedContainers of(LevelChunk chunk) {
		return new PacketLockedContainers(chunk.getPos().x, chunk.getPos().z, markedIn(chunk));
	}
}
