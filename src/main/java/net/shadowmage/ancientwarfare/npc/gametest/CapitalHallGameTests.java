package net.shadowmage.ancientwarfare.npc.gametest;

import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.core.container.ContainerBase;
import net.shadowmage.ancientwarfare.core.network.NetworkHandler;
import net.shadowmage.ancientwarfare.core.network.PacketBase;
import net.shadowmage.ancientwarfare.core.owner.Owner;
import net.shadowmage.ancientwarfare.core.util.NBTBuilder;
import net.shadowmage.ancientwarfare.npc.borders.BorderKind;
import net.shadowmage.ancientwarfare.npc.borders.PacketTownBorders;
import net.shadowmage.ancientwarfare.npc.borders.TownBorders;
import net.shadowmage.ancientwarfare.npc.container.ContainerCapitalView;
import net.shadowmage.ancientwarfare.npc.container.ContainerTownHall;
import net.shadowmage.ancientwarfare.npc.entity.NpcBase;
import net.shadowmage.ancientwarfare.npc.entity.NpcWorker;
import net.shadowmage.ancientwarfare.npc.init.AWNPCBlocks;
import net.shadowmage.ancientwarfare.npc.init.AWNPCEntities;
import net.shadowmage.ancientwarfare.npc.tile.TileCapitalHall;
import net.shadowmage.ancientwarfare.npc.tile.TileTownHall;

import java.util.List;
import java.util.Random;
import java.util.UUID;

/*
 * The capital hall: its area is the town's box (not a range), it calls NPCs only once claimed, the claimer's side gets
 * the town hall screen and everyone else the read-only Capital view, it can't be broken, blown up or pushed, and its
 * border is gold or red for everyone. A normal town hall's area answers exactly as before.
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class CapitalHallGameTests {
	private static final String TEMPLATE = "npc_empty";
	private static final BlockPos HALL = new BlockPos(4, 2, 4);

	private static void check(GameTestHelper helper, boolean condition, String message) {
		if (!condition) {
			helper.fail(message);
		}
	}

	private static ServerPlayer player(ServerLevel level, String name) {
		return FakePlayerFactory.get(level, new GameProfile(UUID.nameUUIDFromBytes(name.getBytes()), name));
	}

	private static Owner owner(String name) {
		return Owner.deserializeFromNBT(new NBTBuilder().setString("ownerName", name).setUniqueId("ownerId", UUID.nameUUIDFromBytes(name.getBytes())).build());
	}

	/* a capital hall at HALL whose town box goes from the hall + lo to the hall + hi */
	private static TileCapitalHall capital(GameTestHelper helper, BlockPos lo, BlockPos hi) {
		helper.setBlock(HALL, AWNPCBlocks.CAPITAL_HALL.get());
		TileCapitalHall hall = helper.getBlockEntity(HALL);
		BlockPos at = helper.absolutePos(HALL);
		hall.setCapital("EmpireWalledCity", at.offset(lo), at.offset(hi));
		return hall;
	}

	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE)
	public static void capitalHallAreaIsTheTownBox(GameTestHelper helper) {
		TileCapitalHall hall = capital(helper, new BlockPos(-20, -5, -20), new BlockPos(19, 4, 19));
		BlockPos min = hall.getAreaMin();
		BlockPos max = hall.getAreaMax();
		check(helper, max.getX() - min.getX() + 1 == 40 && max.getY() - min.getY() + 1 == 10 && max.getZ() - min.getZ() + 1 == 40, "the box is 40 x 10 x 40");
		check(helper, hall.getOwner() == Owner.EMPTY && !hall.isClaimed(), "a new capital hall belongs to nobody");
		check(helper, hall.inArea(min) && hall.inArea(max), "both corners are inside");
		for (BlockPos out : List.of(min.offset(-1, 0, 0), min.offset(0, -1, 0), min.offset(0, 0, -1), max.offset(1, 0, 0), max.offset(0, 1, 0), max.offset(0, 0, 1))) {
			check(helper, !hall.inArea(out), "one block outside is outside: " + out);
		}
		check(helper, hall.inArea(max.getX() + 0.99, max.getY() + 0.5, max.getZ() + 0.99) && !hall.inArea(max.getX() + 1.0, max.getY(), max.getZ()), "positions: up to the far side of the last block");
		AABB expect = new AABB(min.getX(), min.getY(), min.getZ(), max.getX() + 1, max.getY() + 1, max.getZ() + 1);
		check(helper, hall.getAreaBox().equals(expect), "getAreaBox is (min, max + 1), got " + hall.getAreaBox());
		hall.setRange(5);
		check(helper, hall.inArea(max), "a range asked for changes nothing on a capital hall");
		helper.succeed();
	}

	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE)
	public static void townHallAreaAnswersAsBefore(GameTestHelper helper) {
		helper.setBlock(HALL, AWNPCBlocks.TOWN_HALL.get());
		TileTownHall hall = helper.getBlockEntity(HALL);
		hall.setRange(100);
		check(helper, hall.getRange() == 100, "the default range 100 is kept, got " + hall.getRange());
		BlockPos th = helper.absolutePos(HALL);
		int r = hall.getRange();
		AABB oldBox = new AABB(th.getX() - r, th.getY() - r / 2, th.getZ() - r, th.getX() + r + 1, th.getY() + r / 2 + 1, th.getZ() + r + 1);
		check(helper, hall.getAreaBox().equals(oldBox), "the broadcast box is the old one, got " + hall.getAreaBox());
		Random random = new Random(1120);
		for (int i = 0; i < 200; i++) {
			//half near the edges of the box, half anywhere around it
			int span = i % 2 == 0 ? 3 : 160;
			int base = i % 2 == 0 ? r : 0;
			BlockPos p = th.offset(sign(random) * base + random.nextInt(2 * span + 1) - span, sign(random) * (base / 2) + random.nextInt(2 * span + 1) - span,
					sign(random) * base + random.nextInt(2 * span + 1) - span);
			//NpcWorker.isOutsideTownHallRange, before
			boolean outsideOld = Math.abs(p.getX() - th.getX()) > r || Math.abs(p.getZ() - th.getZ()) > r || Math.abs(p.getY() - th.getY()) > r / 2;
			//NpcAIPlayerOwnedFindWorksite.findWorkTarget, before
			boolean findOld = Math.abs(p.getX() - th.getX()) <= r && Math.abs(p.getY() - th.getY()) <= r / 2 && Math.abs(p.getZ() - th.getZ()) <= r;
			check(helper, hall.inArea(p) == !outsideOld && hall.inArea(p) == findOld, "block " + p + ": inArea " + hall.inArea(p) + ", old " + findOld);
			double x = p.getX() + random.nextDouble(), y = p.getY() + random.nextDouble(), z = p.getZ() + random.nextDouble();
			//NpcPlayerOwned.homeIsAStandingTownHall, before
			boolean homeOld = Math.abs(x - th.getX()) <= r && Math.abs(z - th.getZ()) <= r && Math.abs(y - th.getY()) <= r / 2D;
			check(helper, hall.inArea(x, y, z) == homeOld, "position " + x + " " + y + " " + z + ": inArea " + hall.inArea(x, y, z) + ", old " + homeOld);
		}
		helper.succeed();
	}

	/* one whole update period of the hall: it calls its NPCs once whatever its own ticks did before */
	private static void broadcastOnce(TileTownHall hall) {
		for (int i = 0; i <= net.shadowmage.ancientwarfare.npc.config.AWNPCStatics.townUpdateFreq; i++) {
			hall.update();
		}
	}

	private static int sign(Random random) {
		return random.nextBoolean() ? 1 : -1;
	}

	private static NpcWorker worker(GameTestHelper helper, ServerPlayer owner, BlockPos absolute) {
		NpcBase created = AWNPCEntities.createNpc(helper.getLevel(), "worker", "miner", "");
		if (!(created instanceof NpcWorker npc)) {
			throw new GameTestAssertException("could not create a worker");
		}
		npc.setOwner(owner);
		npc.setNoAi(true);
		Vec3 at = Vec3.atBottomCenterOf(absolute);
		npc.moveTo(at.x, at.y, at.z, 0, 0);
		helper.getLevel().addFreshEntity(npc);
		return npc;
	}

	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE)
	public static void unclaimedCapitalHallCallsNobody(GameTestHelper helper) {
		TileCapitalHall hall = capital(helper, new BlockPos(-20, -5, -20), new BlockPos(19, 4, 19));
		ServerPlayer someone = player(helper.getLevel(), "GTCapNobody");
		NpcWorker npc = worker(helper, someone, helper.absolutePos(new BlockPos(8, 2, 8)));
		broadcastOnce(hall);
		check(helper, npc.getTownHallPosition().isEmpty(), "an unclaimed capital hall gives no NPC a hall, got " + npc.getTownHallPosition());
		npc.discard();
		helper.succeed();
	}

	/*
	 * Runs then once the chunk's entities are loaded and ticking: the entity data of a force-loaded chunk loads
	 * asynchronously, and until then an entity added there is hidden from entity searches (the hall's broadcast). A
	 * fixed wait was too short under load. Fails after maxTicks.
	 */
	private static void whenEntitiesLoaded(GameTestHelper helper, BlockPos at, int maxTicks, Runnable then) {
		ServerLevel level = helper.getLevel();
		if (level.areEntitiesLoaded(net.minecraft.world.level.ChunkPos.asLong(at.getX() >> 4, at.getZ() >> 4)) && level.isPositionEntityTicking(at)) {
			then.run();
			return;
		}
		if (maxTicks <= 0) {
			helper.fail("the forced chunk's entities did not load in time: loaded " + level.areEntitiesLoaded(net.minecraft.world.level.ChunkPos.asLong(at.getX() >> 4, at.getZ() >> 4))
					+ ", ticking " + level.isPositionEntityTicking(at));
			return;
		}
		helper.runAfterDelay(1, () -> whenEntitiesLoaded(helper, at, maxTicks - 1, then));
	}

	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 300)
	public static void claimedCapitalHallCallsAcrossTheTown(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		TileCapitalHall hall = capital(helper, new BlockPos(-70, -5, -70), new BlockPos(70, 10, 70));
		//a range asked for does not shrink a capital's area (a town hall at range 50 would not reach 60 blocks)
		hall.setRange(50);
		ServerPlayer claimer = player(level, "GTCapClaimer");
		hall.setOwner(owner("GTCapClaimer"));
		BlockPos th = helper.absolutePos(HALL);
		BlockPos far = th.offset(60, 0, 0);
		int cx = far.getX() >> 4, cz = far.getZ() >> 4;
		//only a chunk this test forced itself is released (it may lie in another test's box, forced for that test)
		net.shadowmage.ancientwarfare.gametest.OwnForcedChunks forced = new net.shadowmage.ancientwarfare.gametest.OwnForcedChunks(level);
		forced.force(cx, cz);
		level.getChunk(cx, cz);
		//entities in a chunk forced this tick are not visible to entity searches until its entity data has loaded: wait for it
		whenEntitiesLoaded(helper, far, 200, () -> {
			try {
				NpcWorker npc = worker(helper, claimer, far);
				try {
					check(helper, level.getEntitiesOfClass(NpcWorker.class, new net.minecraft.world.phys.AABB(far).inflate(1)).contains(npc), "the NPC is not visible to entity searches yet");
					broadcastOnce(hall);
					check(helper, npc.getTownHallPosition().filter(th::equals).isPresent(), "the claimer's NPC 60 blocks off inside the town takes the hall, got " + npc.getTownHallPosition()
							+ " (found " + level.getEntitiesOfClass(net.shadowmage.ancientwarfare.npc.entity.NpcPlayerOwned.class, hall.getAreaBox()).size()
							+ ", in box " + hall.getAreaBox().contains(npc.position()) + ", box " + hall.getAreaBox() + ", at " + npc.position()
							+ ", permitted " + npc.hasCommandPermissions(hall.getOwner()) + ", claimed " + hall.isClaimed()
							+ ", removed " + npc.isRemoved() + ", ticking " + level.isPositionEntityTicking(far) + ")");
					check(helper, !npc.isOutsideTownHallRange(th.offset(-65, 0, 65)), "a spot far across the town is inside its hall's area");
				}
				finally {
					npc.discard();
				}
				helper.setBlock(new BlockPos(4, 2, 10), AWNPCBlocks.TOWN_HALL.get());
				TileTownHall normal = helper.getBlockEntity(new BlockPos(4, 2, 10));
				normal.setRange(50);
				check(helper, !normal.inArea(far.getX() + 0.5, far.getY(), far.getZ() + 0.5), "a normal hall at range 50 would not reach that NPC");
			}
			finally {
				forced.releaseAll();
			}
			helper.succeed();
		});
	}

	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE)
	public static void capitalHallScreenByWhoClicks(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		TileCapitalHall hall = capital(helper, new BlockPos(-20, -5, -20), new BlockPos(19, 4, 19));
		ServerPlayer owner = player(level, "GTCapOwner");
		ServerPlayer mate = player(level, "GTCapMate");
		ServerPlayer stranger = player(level, "GTCapStranger");
		check(helper, hall.guiFor(stranger) == NetworkHandler.GUI_NPC_CAPITAL_VIEW && hall.guiFor(owner) == NetworkHandler.GUI_NPC_CAPITAL_VIEW,
				"unclaimed: everyone gets the Capital view (66)");
		Scoreboard scoreboard = level.getScoreboard();
		PlayerTeam team = scoreboard.getPlayerTeam("gt_cap_team");
		if (team == null) {
			team = scoreboard.addPlayerTeam("gt_cap_team");
		}
		scoreboard.addPlayerToTeam("GTCapOwner", team);
		scoreboard.addPlayerToTeam("GTCapMate", team);
		try {
			hall.setOwner(owner("GTCapOwner"));
			check(helper, hall.guiFor(owner) == NetworkHandler.GUI_NPC_TOWN_HALL, "claimed: the owner gets the town hall screen (41), got " + hall.guiFor(owner));
			check(helper, hall.guiFor(mate) == NetworkHandler.GUI_NPC_TOWN_HALL, "claimed: a team mate gets the town hall screen (41), got " + hall.guiFor(mate));
			check(helper, hall.guiFor(stranger) == NetworkHandler.GUI_NPC_CAPITAL_VIEW, "claimed: a stranger gets the Capital view (66), got " + hall.guiFor(stranger));
		}
		finally {
			scoreboard.removePlayerTeam(team);
		}
		helper.succeed();
	}

	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE)
	public static void capitalViewChangesNothing(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		TileCapitalHall hall = capital(helper, new BlockPos(-20, -5, -20), new BlockPos(19, 4, 19));
		hall.setOwner(owner("GTCapViewOwner"));
		hall.name = "Old Name";
		hall.getDeathList().add(new TileTownHall.NpcDeathEntry(new CompoundTag()));
		BlockPos at = helper.absolutePos(HALL);
		ServerPlayer stranger = player(level, "GTCapViewStranger");
		ContainerBase made = NetworkHandler.createContainerForTest(NetworkHandler.GUI_NPC_CAPITAL_VIEW, stranger, at.getX(), at.getY(), at.getZ());
		check(helper, made instanceof ContainerCapitalView, "GUI 66 builds the Capital view, got " + made);
		ContainerCapitalView view = (ContainerCapitalView) made;
		check(helper, view.slots.isEmpty(), "the Capital view has no slots, got " + view.slots.size());
		CompoundTag name = new CompoundTag();
		name.putString("name", "Stolen");
		CompoundTag range = new CompoundTag();
		range.putInt("range", 5);
		CompoundTag clear = new CompoundTag();
		clear.putBoolean("clear", true);
		CompoundTag scout = new CompoundTag();
		scout.putBoolean("scout", true);
		for (CompoundTag tag : List.of(name, range, clear, scout)) {
			view.handlePacketData(tag);
		}
		check(helper, hall.name.equals("Old Name"), "the name is kept, got " + hall.name);
		check(helper, hall.getDeathList().size() == 1, "the death list is kept, got " + hall.getDeathList().size());
		check(helper, hall.inArea(hall.getAreaMax()) && hall.getOwner().getName().equals("GTCapViewOwner"), "area and owner are kept");
		helper.succeed();
	}

	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE)
	public static void capitalTownHallScreenIgnoresRange(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		TileCapitalHall hall = capital(helper, new BlockPos(-20, -5, -20), new BlockPos(19, 4, 19));
		hall.setOwner(owner("GTCapRangeOwner"));
		int before = hall.getRange();
		BlockPos at = helper.absolutePos(HALL);
		ServerPlayer owner = player(level, "GTCapRangeOwner");
		ContainerBase made = NetworkHandler.createContainerForTest(NetworkHandler.GUI_NPC_TOWN_HALL, owner, at.getX(), at.getY(), at.getZ());
		check(helper, made instanceof ContainerTownHall th && th.isCapital(), "GUI 41 on a capital hall is the town hall container, got " + made);
		CompoundTag range = new CompoundTag();
		range.putInt("range", 7);
		((ContainerTownHall) made).handlePacketData(range);
		check(helper, hall.getRange() == before, "the range is ignored: " + before + " -> " + hall.getRange());
		check(helper, hall.inArea(hall.getAreaMin()) && hall.inArea(hall.getAreaMax()), "the area is still the town");
		helper.succeed();
	}

	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE)
	public static void capitalHallCannotBeBrokenBlownOrPushed(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		capital(helper, new BlockPos(-20, -5, -20), new BlockPos(19, 4, 19));
		BlockPos at = helper.absolutePos(HALL);
		BlockState state = level.getBlockState(at);
		ServerPlayer survival = player(level, "GTCapBreaker");
		survival.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
		check(helper, state.getDestroySpeed(level, at) < 0, "hardness is -1, got " + state.getDestroySpeed(level, at));
		check(helper, state.getDestroyProgress(survival, level, at) == 0, "a survival player makes no progress breaking it");
		check(helper, state.getPistonPushReaction() == PushReaction.BLOCK, "a piston can't move it, got " + state.getPistonPushReaction());
		check(helper, AWNPCBlocks.CAPITAL_HALL.get().asItem() == net.minecraft.world.item.Items.AIR, "the capital hall has no item");
		level.explode(null, at.getX() + 0.5, at.getY() + 1.5, at.getZ() + 0.5, 6F, Level.ExplosionInteraction.BLOCK);
		check(helper, level.getBlockState(at).is(AWNPCBlocks.CAPITAL_HALL.get()), "an explosion at the block leaves it");
		helper.succeed();
	}

	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE)
	public static void capitalHallBordersGoldAndRed(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		TileCapitalHall hall = capital(helper, new BlockPos(-20, -5, -20), new BlockPos(19, 4, 19));
		ServerPlayer owner = player(level, "GTCapBordOwner");
		ServerPlayer stranger = player(level, "GTCapBordStranger");
		TownBorders.Border unclaimed = TownBorders.borderFor(hall, stranger);
		check(helper, unclaimed != null && unclaimed.kind() == BorderKind.CAPITAL, "unclaimed: a stranger gets the gold box, got " + unclaimed);
		check(helper, unclaimed.min().equals(hall.getAreaMin()) && unclaimed.max().equals(hall.getAreaMax()), "the box is the town box, got " + unclaimed);
		hall.setOwner(owner("GTCapBordOwner"));
		TownBorders.Border other = TownBorders.borderFor(hall, stranger);
		check(helper, other != null && other.kind() == BorderKind.CAPITAL_OTHER, "claimed by another: the stranger gets the red box, got " + other);
		TownBorders.Border own = TownBorders.borderFor(hall, owner);
		check(helper, own != null && own.kind() == BorderKind.CAPITAL, "the owner gets the gold box, got " + own);

		BlockPos normalAt = new BlockPos(10, 2, 10);
		helper.setBlock(normalAt, AWNPCBlocks.TOWN_HALL.get());
		TileTownHall normal = helper.getBlockEntity(normalAt);
		normal.setOwner(owner("GTCapBordOwner"));
		normal.setRange(40);
		BlockPos n = helper.absolutePos(normalAt);
		TownBorders.Border box = TownBorders.borderFor(normal, owner);
		check(helper, box != null && box.kind() == BorderKind.HALL && box.min().equals(new BlockPos(n.getX() - 40, n.getY() - 20, n.getZ() - 40))
				&& box.max().equals(new BlockPos(n.getX() + 40, n.getY() + 20, n.getZ() + 40)), "a normal hall keeps its range box, got " + box);
		check(helper, TownBorders.borderFor(normal, stranger) == null, "a normal hall shows nothing to a stranger");

		PacketBase packet = new PacketTownBorders(List.of(unclaimed, other, box));
		String problem = PacketBase.roundTripProblem(packet, level.registryAccess());
		check(helper, problem == null, "the borders packet round-trips min, max and kind: " + problem);
		helper.succeed();
	}

	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE)
	public static void capitalHallFoodOnlyForHoppersOnceClaimed(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		TileCapitalHall hall = capital(helper, new BlockPos(-20, -5, -20), new BlockPos(19, 4, 19));
		BlockPos at = helper.absolutePos(HALL);
		check(helper, level.getCapability(Capabilities.ItemHandler.BLOCK, at, null) == null, "unclaimed: no item handler");
		hall.setOwner(owner("GTCapFoodOwner"));
		check(helper, level.getCapability(Capabilities.ItemHandler.BLOCK, at, null) == hall.getInventory(), "claimed: the hall's inventory");
		helper.succeed();
	}
}
