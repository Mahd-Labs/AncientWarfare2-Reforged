package net.shadowmage.ancientwarfare.npc.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.TagParser;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.core.network.PacketBase;
import net.shadowmage.ancientwarfare.npc.event.EventHandler;
import net.shadowmage.ancientwarfare.structure.api.TemplateRuleBlock;
import net.shadowmage.ancientwarfare.structure.gamedata.StructureEntry;
import net.shadowmage.ancientwarfare.structure.gamedata.StructureMap;
import net.shadowmage.ancientwarfare.structure.init.AWStructureBlocks;
import net.shadowmage.ancientwarfare.structure.network.PacketLockedContainers;
import net.shadowmage.ancientwarfare.structure.template.StructureTemplate;
import net.shadowmage.ancientwarfare.structure.template.build.StructureBB;
import net.shadowmage.ancientwarfare.structure.template.build.StructureBuilder;
import net.shadowmage.ancientwarfare.structure.template.build.validation.StructureValidationType;
import net.shadowmage.ancientwarfare.structure.template.plugin.defaultplugins.blockrules.TemplateRuleBlockInventory;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

/*
 * Generated containers are locked by a structure's protection, but only the server knew which they are. The server now
 * sends a chunk's generated containers (an optional payload) and the client marks its own block entities, so its dig
 * speed and lock answer match the server's. Also the hostile-faction line of a locked chest comes from the server.
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class LockedContainerSyncGameTests {
	private static final String TEMPLATE = "npc_empty";

	private static void check(boolean condition, String message) {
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

	private static StructureEntry areaEntry(GameTestHelper helper, String name) {
		BlockPos min = helper.absolutePos(new BlockPos(2, 2, 2));
		BlockPos max = helper.absolutePos(new BlockPos(13, 6, 13));
		StructureEntry e = new StructureEntry(new StructureBB(min, max), name, 120, min.getX() >> 4, min.getZ() >> 4);
		StructureMap.get(helper.getLevel()).setGeneratedAt(helper.getLevel(), min.getX(), min.getZ(), e, false);
		return e;
	}

	/* a one-chest template placed by a StructureBuilder at rel, the way a generated structure places its chests */
	private static BlockPos generatedChest(GameTestHelper helper, BlockPos rel, String name) {
		TemplateRuleBlockInventory rule = new TemplateRuleBlockInventory();
		try {
			rule.parseRule(TagParser.parseTag("{blockState:{blockName:\"minecraft:chest\",properties:{facing:\"north\"}},lootLevel:0,legacyFeatures:0b,"
					+ "teData:{Items:[{Slot:0b,id:\"minecraft:bread\",count:1}],id:\"minecraft:chest\"},dataVersion:3955}"));
		}
		catch (com.mojang.brigadier.exceptions.CommandSyntaxException e) {
			throw new IllegalArgumentException(e);
		}
		StructureTemplate template = new StructureTemplate(name, Collections.emptySet(), new Vec3i(1, 1, 1), Vec3i.ZERO);
		rule.ruleNumber = 1;
		Map<Integer, TemplateRuleBlock> rules = new HashMap<>();
		rules.put(1, rule);
		template.setBlockRules(rules);
		template.setEntityRules(new HashMap<>());
		template.setTemplateData(new short[] {1});
		template.setValidationSettings(StructureValidationType.GROUND.getValidator());
		StructureBuilder builder = new StructureBuilder(helper.getLevel(), template, Direction.SOUTH, helper.absolutePos(rel));
		builder.instantConstruction();
		for (BlockPos p : BlockPos.betweenClosed(builder.getBoundingBox().min, builder.getBoundingBox().max)) {
			if (helper.getLevel().getBlockEntity(p) instanceof ChestBlockEntity) {
				return p.immutable();
			}
		}
		throw new GameTestAssertException("no chest placed at " + rel);
	}

	/* the listed positions that lie in this test's area */
	private static long[] inArea(GameTestHelper helper, long[] positions) {
		BlockPos lo = helper.absolutePos(BlockPos.ZERO);
		BlockPos hi = helper.absolutePos(new BlockPos(15, 15, 15));
		return Arrays.stream(positions).filter(l -> {
			BlockPos p = BlockPos.of(l);
			return p.getX() >= Math.min(lo.getX(), hi.getX()) && p.getX() <= Math.max(lo.getX(), hi.getX()) && p.getZ() >= Math.min(lo.getZ(), hi.getZ())
					&& p.getZ() <= Math.max(lo.getZ(), hi.getZ()) && p.getY() >= lo.getY() && p.getY() <= hi.getY();
		}).sorted().toArray();
	}

	private static String list(long[] positions) {
		return Arrays.toString(Arrays.stream(positions).mapToObj(l -> BlockPos.of(l).toShortString()).toArray());
	}

	/*
	 * the chunk's packet lists the generated chest and not a player's chest; a structure placed in a watched chunk queues
	 * the chunk for its watchers; a generated chest replaced later is no longer listed
	 */
	@GameTest(template = TEMPLATE, timeoutTicks = 40, batch = "lockedContainerSync")
	public static void packetListsExactlyTheGeneratedContainers(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		floor(helper);
		BlockPos generated = generatedChest(helper, new BlockPos(5, 2, 5), "gametest_locked_sync_list");
		helper.setBlock(new BlockPos(9, 2, 5), Blocks.CHEST); //a player's chest
		BlockPos playerChest = helper.absolutePos(new BlockPos(9, 2, 5));
		LevelChunk chunk = level.getChunkAt(generated);
		long[] listed = inArea(helper, PacketLockedContainers.of(chunk).getPositions());
		check(Arrays.equals(listed, new long[] {generated.asLong()}), "listed " + list(listed) + ", generated " + generated.toShortString() + ", player chest " + playerChest.toShortString());
		check(PacketBase.isOptional(PacketLockedContainers.class), "the packet is not an optional payload");
		long chunkKey = chunk.getPos().toLong();
		check(net.shadowmage.ancientwarfare.structure.event.EventHandler.pendingLockedChunks(level).contains(chunkKey), "placing the chest queued no update for its chunk");
		java.util.List<PacketLockedContainers> sent = net.shadowmage.ancientwarfare.structure.event.EventHandler.sendChangedLockedContainers(level.getServer().getTickCount() + 1);
		check(sent.stream().anyMatch(p -> p.getChunkX() == chunk.getPos().x && p.getChunkZ() == chunk.getPos().z
				&& Arrays.equals(inArea(helper, p.getPositions()), new long[] {generated.asLong()})), "the queued update for the chunk: " + sent.size() + " packets");
		//the block is replaced: a new block entity without the mark
		level.setBlock(generated, Blocks.AIR.defaultBlockState(), 3);
		level.setBlock(generated, Blocks.CHEST.defaultBlockState(), 3);
		long[] after = inArea(helper, PacketLockedContainers.of(chunk).getPositions());
		check(after.length == 0, "a replaced chest is still listed: " + list(after));
		helper.succeed();
	}

	private static boolean digSlowed(GameTestHelper helper, ProtectionFlagsGameTests.Watching player, BlockPos pos) {
		PlayerEvent.BreakSpeed evt = new PlayerEvent.BreakSpeed(player, helper.getLevel().getBlockState(pos), 1F, pos);
		NeoForge.EVENT_BUS.post(evt);
		return evt.getNewSpeed() < 0.5F;
	}

	/*
	 * a generated chest (not a full block) in a protected structure: the client's block entity has no mark until the
	 * packet comes, so its dig speed differed from the server's. With the packet applied the two agree.
	 */
	@GameTest(template = TEMPLATE, timeoutTicks = 40, batch = "lockedContainerSync")
	public static void clientDigSpeedMatchesTheServer(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		floor(helper);
		areaEntry(helper, "aw_lcs_dig");
		helper.setBlock(new BlockPos(11, 2, 11), AWStructureBlocks.PROTECTION_FLAG.get()); //unclaimed: protects against everyone
		BlockPos chest = generatedChest(helper, new BlockPos(6, 2, 6), "gametest_locked_sync_dig");
		ProtectionFlagsGameTests.Watching player = new ProtectionFlagsGameTests.Watching(helper, "aw_lcs_digger");
		boolean server = digSlowed(helper, player, chest);
		check(server, "setup: the server should slow digging the generated chest");
		//what the server sends for this chunk
		LevelChunk chunk = level.getChunkAt(chest);
		PacketLockedContainers sent = PacketLockedContainers.of(chunk);
		check(Arrays.stream(sent.getPositions()).anyMatch(l -> l == chest.asLong()), "the server's list lacks the chest: " + list(inArea(helper, sent.getPositions())));
		check(PacketBase.roundTripProblem(sent, level.registryAccess()) == null, "packet round trip: " + PacketBase.roundTripProblem(sent, level.registryAccess()));
		//the client's copy of the chunk: its block entities carry no server-only data
		level.getBlockEntity(chest).getPersistentData().remove(EventHandler.GENERATED_INVENTORY_TAG);
		boolean clientBefore = digSlowed(helper, player, chest);
		PacketLockedContainers.apply(level, sent.getChunkX(), sent.getChunkZ(), sent.getPositions());
		boolean clientAfter = digSlowed(helper, player, chest);
		check(!clientBefore && clientAfter == server, "server slowed " + server + ", client before the packet " + clientBefore + ", after " + clientAfter);
		check(Arrays.equals(inArea(helper, PacketLockedContainers.of(chunk).getPositions()), new long[] {chest.asLong()}), "after apply the chunk lists " + list(inArea(helper, PacketLockedContainers.of(chunk).getPositions())));
		helper.succeed();
	}

	/* a hostile faction soldier alive in the structure keeps its generated chest shut: the server says so */
	@GameTest(template = TEMPLATE, timeoutTicks = 60, batch = "lockedContainerSyncNpc")
	public static void hostileSoldierLineComesFromTheServer(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		floor(helper);
		StructureEntry e = areaEntry(helper, "aw_lcs_npc");
		try {
			BlockPos chest = generatedChest(helper, new BlockPos(6, 2, 6), "gametest_locked_sync_npc");
			CapitalClaimGameTests.npc(helper, "faction.soldier", "empire", new BlockPos(10, 2, 10));
			ProtectionFlagsGameTests.Watching player = new ProtectionFlagsGameTests.Watching(helper, "aw_lcs_npc_player");
			PlayerInteractEvent.RightClickBlock evt = new PlayerInteractEvent.RightClickBlock(player, InteractionHand.MAIN_HAND, chest,
					new BlockHitResult(Vec3.atCenterOf(chest), Direction.UP, chest, false));
			NeoForge.EVENT_BUS.post(evt);
			check(evt.isCanceled(), "setup: the chest should stay shut while the soldier lives");
			check(!player.bar.isEmpty(), "the server sent no line for the shut chest");
			net.minecraft.network.chat.Component line = player.bar.get(player.bar.size() - 1);
			check(line.getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents t && t.getKey().equals("gui.ancientwarfarenpc.no_chest_access")
					&& t.getFallback() != null && t.getFallback().startsWith("This inventory belongs to the %s."), "line: " + line);
		}
		finally {
			CapitalClaimGameTests.retire(e);
		}
		helper.succeed();
	}
}
