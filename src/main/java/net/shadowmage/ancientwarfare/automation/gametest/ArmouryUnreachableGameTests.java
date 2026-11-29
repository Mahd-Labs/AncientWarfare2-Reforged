package net.shadowmage.ancientwarfare.automation.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.automation.armoury.TileArmoury;
import net.shadowmage.ancientwarfare.automation.block.BlockWarehouseStorage;
import net.shadowmage.ancientwarfare.automation.init.AWAutomationBlocks;
import net.shadowmage.ancientwarfare.automation.tile.warehouse2.TileWarehouse;
import net.shadowmage.ancientwarfare.npc.entity.NpcBase;
import net.shadowmage.ancientwarfare.npc.entity.NpcPlayerOwned;
import net.shadowmage.ancientwarfare.npc.init.AWNPCEntities;

import java.util.List;
import java.util.UUID;

/*
 * "Can't reach the armoury": a short first wait (10 s, growing to 2 min), ended early by a move of more than 4 blocks or a
 * new order; NPCs that cannot reach one armoury from the same 16 x 16 column take turns trying.
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class ArmouryUnreachableGameTests {
	private static final String TEMPLATE = "automation_empty";
	private static final BlockPos CONTROL = new BlockPos(1, 2, 1);
	private static final BlockPos STORAGE = new BlockPos(3, 2, 3);
	private static final BlockPos ARMOURY = new BlockPos(7, 2, 7);

	private static void check(GameTestHelper helper, boolean condition, String message) {
		if (!condition) {
			helper.fail(message);
		}
	}

	/* a raised stone floor with a rim two blocks high, so nothing walks off it */
	private static void floor(GameTestHelper helper) {
		for (int x = 0; x < 16; x++) {
			for (int z = 0; z < 16; z++) {
				helper.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
				if (x == 0 || x == 15 || z == 0 || z == 15) {
					helper.setBlock(new BlockPos(x, 2, z), Blocks.STONE);
					helper.setBlock(new BlockPos(x, 3, z), Blocks.STONE);
				}
			}
		}
	}

	private static ServerPlayer player(GameTestHelper helper, String name) {
		return net.neoforged.neoforge.common.util.FakePlayerFactory.get(helper.getLevel(),
				new com.mojang.authlib.GameProfile(UUID.nameUUIDFromBytes(name.getBytes(java.nio.charset.StandardCharsets.UTF_8)), name));
	}

	private record Scene(TileWarehouse warehouse, TileArmoury armoury, ServerPlayer owner) {}

	private static Scene scene(GameTestHelper helper, String owner) {
		floor(helper);
		helper.setBlock(CONTROL, AWAutomationBlocks.WAREHOUSE_CONTROL.get());
		helper.setBlock(STORAGE, AWAutomationBlocks.WAREHOUSE_STORAGE.get().defaultBlockState().setValue(BlockWarehouseStorage.SIZE, BlockWarehouseStorage.Size.SMALL));
		helper.setBlock(ARMOURY, AWAutomationBlocks.ARMOURY.get());
		TileWarehouse warehouse = helper.getBlockEntity(CONTROL);
		warehouse.setBounds(helper.absolutePos(new BlockPos(3, 2, 3)), helper.absolutePos(new BlockPos(9, 2, 9)));
		TileArmoury armoury = helper.getBlockEntity(ARMOURY);
		ServerPlayer player = player(helper, owner);
		armoury.setOwner(player);
		warehouse.setOwner(player);
		return new Scene(warehouse, armoury, player);
	}

	private static boolean ready(Scene s) {
		return s.armoury.isLinked() && s.warehouse.getMaxStorage() > 0;
	}

	private static NpcPlayerOwned archer(GameTestHelper helper, ServerPlayer owner, int x, int z) {
		NpcBase created = AWNPCEntities.createNpc(helper.getLevel(), "combat", "archer", "");
		if (!(created instanceof NpcPlayerOwned npc)) {
			throw new GameTestAssertException("could not create an archer");
		}
		npc.setOwner(owner);
		npc.setFoodRemaining(6000);
		Vec3 pos = Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(x, 2, z)));
		npc.moveTo(pos.x, pos.y, pos.z, 0, 0);
		npc.setHomeAreaAtCurrentPosition();
		npc.setHomeSetByPlayer(true);
		helper.getLevel().addFreshEntity(npc);
		return npc;
	}

	/* a stone box around the armoury (it stays reachable to nobody) */
	private static void wall(GameTestHelper helper) {
		for (int x = 5; x <= 9; x++) {
			for (int z = 5; z <= 9; z++) {
				for (int y = 2; y <= 3; y++) {
					if (x != ARMOURY.getX() || z != ARMOURY.getZ() || y != 2) {
						helper.setBlock(new BlockPos(x, y, z), Blocks.STONE);
					}
				}
			}
		}
	}

	private static boolean onTrip(NpcPlayerOwned npc) {
		return npc.goalSelector.getAvailableGoals().stream().anyMatch(g -> g.isRunning() && g.getGoal() instanceof net.shadowmage.ancientwarfare.npc.ai.owned.NpcAIPlayerOwnedFetchGear);
	}

	/* the first "can't reach" wait is 200 ticks (10 s) */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 800)
	public static void unreachableFirstWaitTenSeconds(GameTestHelper helper) {
		Scene s = scene(helper, "aw_unreach1");
		wall(helper);
		NpcPlayerOwned[] archer = {null};
		long[] firstWait = {-1};
		helper.onEachTick(() -> {
			if (archer[0] == null && ready(s)) {
				s.warehouse.tryAdd(new ItemStack(Items.BOW));
				archer[0] = archer(helper, s.owner, 2, 13);
			}
			if (archer[0] != null && firstWait[0] < 0 && archer[0].armouryUnreachable) {
				firstWait[0] = archer[0].armouryCooldownUntil - helper.getLevel().getGameTime();
			}
		});
		helper.succeedWhen(() -> {
			check(helper, firstWait[0] >= 0, "the archer gave up");
			check(helper, firstWait[0] > 0 && firstWait[0] <= 200, "the first wait is 200 ticks: " + firstWait[0]);
		});
	}

	/* carried more than 4 blocks while it waits, it tries again at its next check; a new order ends the wait at once */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 800)
	public static void unreachableEndsOnMoveOrOrder(GameTestHelper helper) {
		Scene s = scene(helper, "aw_unreach2");
		wall(helper);
		NpcPlayerOwned[] archer = {null};
		long[] moved = {-1};
		boolean[] ordered = {false};
		helper.onEachTick(() -> {
			if (archer[0] == null && ready(s)) {
				s.warehouse.tryAdd(new ItemStack(Items.BOW));
				archer[0] = archer(helper, s.owner, 2, 13);
				//every check of this archer looks again at once after the wait ends; a long first wait shows here too
			}
			long now = helper.getLevel().getGameTime();
			if (archer[0] != null && moved[0] < 0 && archer[0].armouryUnreachable) {
				//carried to the floor corner farthest from where it gave up (it may have stopped anywhere along the wall)
				Vec3 to = null;
				for (BlockPos corner : new BlockPos[] {new BlockPos(2, 2, 2), new BlockPos(13, 2, 2), new BlockPos(2, 2, 13), new BlockPos(13, 2, 13)}) {
					Vec3 c = Vec3.atBottomCenterOf(helper.absolutePos(corner));
					if (to == null || c.distanceToSqr(archer[0].position()) > to.distanceToSqr(archer[0].position())) {
						to = c;
					}
				}
				archer[0].teleportTo(to.x, to.y, to.z);
				moved[0] = now;
			}
			if (moved[0] >= 0 && !ordered[0] && now - moved[0] > 5 && now - moved[0] <= 160 && !archer[0].armouryUnreachable) {
				//woken by the move: mark it again by hand and give an order
				archer[0].armouryUnreachable = true;
				archer[0].armouryCooldownUntil = now + 2400;
				archer[0].unreachableStrikes = 3;
				archer[0].handlePlayerCommand(new net.shadowmage.ancientwarfare.npc.npc_command.NpcCommand.Command(net.shadowmage.ancientwarfare.npc.npc_command.NpcCommand.CommandType.MOVE, helper.absolutePos(new BlockPos(3, 2, 12))));
				check(helper, !archer[0].armouryUnreachable && archer[0].unreachableStrikes == 0, "a new order ends the wait and its steps");
				ordered[0] = true;
			}
			if (moved[0] >= 0 && !ordered[0]) {
				check(helper, now - moved[0] <= 160, "still can't reach " + (now - moved[0]) + " ticks after it was carried away");
			}
		});
		helper.succeedWhen(() -> check(helper, ordered[0], "woken by the move, then by the order"));
	}

	/*
	 * Three archers in one 16 x 16 column, the armoury walled in. After their first failed trips (each tries on its own),
	 * they take turns: never more than one on a trip at once, and the others take the trier's answer.
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 1400)
	public static void unreachableTakeTurns(GameTestHelper helper) {
		Scene s = scene(helper, "aw_unreach3");
		wall(helper);
		NpcPlayerOwned[] archers = new NpcPlayerOwned[3];
		boolean[] measuring = {false};
		int[] most = {0};
		helper.onEachTick(() -> {
			if (archers[0] == null && ready(s)) {
				for (int b = 0; b < 3; b++) {
					s.warehouse.tryAdd(new ItemStack(Items.BOW));
				}
				//three spots on the floor south of the wall, in one 16 x 16 column, at least 2 blocks apart (neighbouring cages share a stone) (the column with the
				//most free cells; placed by absolute position, relativePos does not give back the test's own coordinates here)
				java.util.Map<Long, java.util.List<BlockPos>> byColumn = new java.util.HashMap<>();
				for (int x = 2; x <= 13; x++) {
					for (int z = 11; z <= 14; z++) {
						BlockPos abs = helper.absolutePos(new BlockPos(x, 2, z));
						byColumn.computeIfAbsent(net.minecraft.world.level.ChunkPos.asLong(abs), k -> new java.util.ArrayList<>()).add(abs);
					}
				}
				java.util.List<BlockPos> cells = byColumn.values().stream().max(java.util.Comparator.comparingInt(java.util.List::size)).orElseThrow();
				java.util.List<BlockPos> spots = new java.util.ArrayList<>();
				for (BlockPos c : cells) {
					if (spots.size() < 3 && spots.stream().allMatch(o -> Math.max(Math.abs(o.getX() - c.getX()), Math.abs(o.getZ() - c.getZ())) >= 2)) {
						spots.add(c);
					}
				}
				if (spots.size() < 3) {
					throw new GameTestAssertException("no three spots 2 blocks apart in one column: " + spots);
				}
				for (int i = 0; i < 3; i++) {
					//each in a stone cage two blocks high: its paths fail where it stands, so it stays in its column
					for (net.minecraft.core.Direction d : net.minecraft.core.Direction.Plane.HORIZONTAL) {
						helper.getLevel().setBlockAndUpdate(spots.get(i).relative(d), Blocks.STONE.defaultBlockState());
						helper.getLevel().setBlockAndUpdate(spots.get(i).relative(d).above(), Blocks.STONE.defaultBlockState());
					}
					archers[i] = archer(helper, s.owner, 12, 12);
					Vec3 at = Vec3.atBottomCenterOf(spots.get(i));
					archers[i].teleportTo(at.x, at.y, at.z);
					archers[i].setHomeAreaAtCurrentPosition();
				}
			}
			if (archers[0] == null) {
				return;
			}
			boolean allMarked = true;
			int trips = 0;
			for (NpcPlayerOwned a : archers) {
				allMarked &= a.unreachableStrikes >= 1;
				if (onTrip(a)) {
					trips++;
				}
			}
			if (!measuring[0] && allMarked && trips == 0) {
				measuring[0] = true;
			}
			if (measuring[0]) {
				most[0] = Math.max(most[0], trips);
				check(helper, trips <= 1, "after the first round " + trips + " archers are on a trip at once");
			}
		});
		helper.succeedWhen(() -> {
			check(helper, archers[0] != null, "the scene is ready");
			StringBuilder st = new StringBuilder();
			for (NpcPlayerOwned a : archers) {
				st.append(" [strikes ").append(a.unreachableStrikes).append(", trip ").append(onTrip(a)).append(", unreachable ").append(a.armouryUnreachable)
						.append(", wait ").append(a.armouryCooldownUntil - helper.getLevel().getGameTime()).append(", hand ").append(a.getMainHandItem().getItem())
						.append(", column ").append(net.minecraft.world.level.ChunkPos.asLong(a.blockPosition())).append("]");
			}
			check(helper, measuring[0], "all three gave up once:" + st);
			int second = 0;
			for (NpcPlayerOwned a : archers) {
				if (a.unreachableStrikes >= 2) {
					second++;
				}
			}
			check(helper, second == 1, "one archer tried again for all (second strikes: " + second + ")");
			for (NpcPlayerOwned a : archers) {
				check(helper, a.armouryUnreachable && !onTrip(a), "all wait after the trier's answer");
			}
		});
	}

	/*
	 * Its own steps do not wake it: walked more than 4 blocks away in steps of 0.3 a tick (as it wanders or walks home) while
	 * it waits, it still can't reach. Only a move it did not make (carried, teleported) wakes it.
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 800)
	public static void unreachableOwnStepsDoNotWake(GameTestHelper helper) {
		Scene s = scene(helper, "aw_unreach5");
		wall(helper);
		NpcPlayerOwned[] archer = {null};
		Vec3[] target = {null};
		BlockPos[] from = {null};
		long[] arrived = {-1};
		double[] away = {0};
		helper.onEachTick(() -> {
			if (archer[0] == null && ready(s)) {
				s.warehouse.tryAdd(new ItemStack(Items.BOW));
				archer[0] = archer(helper, s.owner, 2, 13);
			}
			if (archer[0] == null || arrived[0] >= 0 && helper.getLevel().getGameTime() - arrived[0] > 20) {
				return;
			}
			NpcPlayerOwned a = archer[0];
			long now = helper.getLevel().getGameTime();
			if (target[0] == null && a.armouryUnreachable && a.unreachableFrom != null) {
				//along the side of the wall it stands beside, to the farther end of the floor (centres 1.5 to 14.5)
				Vec3 origin = Vec3.atLowerCornerOf(helper.absolutePos(BlockPos.ZERO));
				Vec3 rel = a.position().subtract(origin);
				boolean alongZ = rel.x < 5 || rel.x >= 10;
				double along = alongZ ? rel.z : rel.x;
				double to = along - 1.5 > 14.5 - along ? 1.5 : 14.5;
				target[0] = alongZ ? new Vec3(a.getX(), a.getY(), origin.z + to) : new Vec3(origin.x + to, a.getY(), a.getZ());
				from[0] = a.unreachableFrom;
			}
			if (target[0] != null) {
				check(helper, a.armouryUnreachable, "its own steps woke it, " + Math.sqrt(a.blockPosition().distSqr(from[0])) + " blocks from where it gave up");
			}
			if (target[0] != null && arrived[0] < 0) {
				check(helper, now < a.armouryCooldownUntil - 5, "the wait ran out before the walk ended");
				Vec3 left = new Vec3(target[0].x - a.getX(), 0, target[0].z - a.getZ());
				if (left.length() <= 0.3) {
					a.setPos(target[0].x, a.getY(), target[0].z);
					arrived[0] = now;
					away[0] = Math.sqrt(a.blockPosition().distSqr(from[0]));
				} else {
					Vec3 step = left.normalize().scale(0.3);
					a.setPos(a.getX() + step.x, a.getY(), a.getZ() + step.z);
				}
			}
		});
		helper.succeedWhen(() -> {
			check(helper, arrived[0] >= 0 && helper.getLevel().getGameTime() - arrived[0] > 20, "walked away and waited 20 ticks");
			check(helper, away[0] > 4, "walked more than 4 blocks from where it gave up: " + away[0]);
		});
	}

	/*
	 * A wait for stock is no "can't reach": marked "can't reach" with nothing in stock, at the look after that wait ends it
	 * waits for stock without the mark, and a bow put in stock wakes it at its next check.
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 800)
	public static void unreachableEndsInStockWait(GameTestHelper helper) {
		Scene s = scene(helper, "aw_unreach6");
		NpcPlayerOwned[] archer = {null};
		int[] phase = {0};
		long[] stocked = {-1};
		helper.onEachTick(() -> {
			if (archer[0] == null && ready(s)) {
				archer[0] = archer(helper, s.owner, 2, 13);
			}
			if (archer[0] == null) {
				return;
			}
			NpcPlayerOwned a = archer[0];
			long now = helper.getLevel().getGameTime();
			if (phase[0] == 0 && a.stockWaitStamp != NpcPlayerOwned.NO_STOCK_WAIT) {
				//waits for stock (nothing to fetch): mark it "can't reach" by hand for 20 ticks, as a failed trip does
				a.armouryUnreachable = true;
				a.armouryUnreachableSince = now;
				a.armouryCooldownUntil = now + 20;
				a.unreachableStrikes = 1;
				a.unreachableFrom = a.blockPosition();
				a.stockWaitStamp = NpcPlayerOwned.NO_STOCK_WAIT;
				phase[0] = 1;
			} else if (phase[0] == 1 && a.stockWaitStamp != NpcPlayerOwned.NO_STOCK_WAIT) {
				check(helper, !a.armouryUnreachable, "the stock wait after the can't-reach wait still says can't reach");
				s.warehouse.tryAdd(new ItemStack(Items.BOW));
				stocked[0] = now;
				phase[0] = 2;
			}
		});
		helper.succeedWhen(() -> {
			check(helper, stocked[0] >= 0, "waited for stock after the can't-reach wait");
			check(helper, archer[0].getMainHandItem().is(Items.BOW), "the bow put in stock fetched");
		});
	}

	/*
	 * A waiter that could reach does not copy a walled-in trier's failures for ever: its column's turn is answered "failed"
	 * by another NPC before each of its looks (as a walled-in trier that always tries first), yet after taking two such
	 * answers it tries itself, reaches the open armoury and fetches its bow. It stands on the floor cell farthest from a
	 * chunk edge, and the turns of the columns around its own are answered too.
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 1200)
	public static void unreachableWaiterTriesItself(GameTestHelper helper) {
		Scene s = scene(helper, "aw_unreach7");
		NpcPlayerOwned[] archer = {null};
		UUID caged = UUID.nameUUIDFromBytes("aw_unreach7_caged".getBytes(java.nio.charset.StandardCharsets.UTF_8));
		long[] markedAt = {-1};
		long[] linkSeen = {-1};
		boolean[] tried = {false};
		java.util.Set<Long> copied = new java.util.HashSet<>();
		helper.onEachTick(() -> {
			if (linkSeen[0] < 0 && ready(s)) {
				linkSeen[0] = helper.getLevel().getGameTime();
			}
			//the armoury notes a link change on its 100-tick update (game time % 100 == 0); a "can't reach" mark older than
			//that note ends at once ("an armoury was linked since"), so the archer comes (and is marked, in the same tick)
			//only after the first such update after the link was seen
			if (archer[0] == null && linkSeen[0] >= 0 && helper.getLevel().getGameTime() > (linkSeen[0] / 100 + 1) * 100) {
				s.warehouse.tryAdd(new ItemStack(Items.BOW));
				//the floor cell farthest from a chunk edge (by absolute position), so a few steps keep it in its column
				BlockPos spot = null;
				int best = -1;
				for (int x = 2; x <= 13; x++) {
					for (int z = 10; z <= 13; z++) {
						BlockPos abs = helper.absolutePos(new BlockPos(x, 2, z));
						int edge = Math.min(Math.min(abs.getX() & 15, 15 - (abs.getX() & 15)), Math.min(abs.getZ() & 15, 15 - (abs.getZ() & 15)));
						if (edge > best) {
							best = edge;
							spot = new BlockPos(x, 2, z);
						}
					}
				}
				archer[0] = archer(helper, s.owner, spot.getX(), spot.getZ());
			}
			if (archer[0] == null || tried[0]) {
				return;
			}
			NpcPlayerOwned a = archer[0];
			long now = helper.getLevel().getGameTime();
			if (markedAt[0] < 0) {
				//it failed once before (a closed gate, a crowd): it joins its column's turns
				a.armouryUnreachable = true;
				a.armouryUnreachableSince = now;
				a.armouryCooldownUntil = now + 10;
				a.unreachableStrikes = 1;
				a.unreachableFrom = a.blockPosition();
				markedAt[0] = now;
			}
			//its column and the eight around it: it may wander over a chunk edge between two ticks
			net.minecraft.world.level.ChunkPos here = new net.minecraft.world.level.ChunkPos(a.blockPosition());
			List<TileArmoury.Turn> turns = new java.util.ArrayList<>();
			for (int dx = -1; dx <= 1; dx++) {
				for (int dz = -1; dz <= 1; dz++) {
					turns.add(s.armoury.turn(net.minecraft.world.level.ChunkPos.asLong(here.x + dx, here.z + dz)));
				}
			}
			if (turns.stream().anyMatch(t -> a.getUUID().equals(t.trier))) {
				tried[0] = true;
				return;
			}
			if (a.armouryUnreachable && a.armouryUnreachableSince > markedAt[0]) {
				//each wait on the turn marks it again
				copied.add(a.armouryUnreachableSince);
			}
			//the walled-in trier always answers first: a fresh failed answer, not busy
			for (TileArmoury.Turn t : turns) {
				t.trier = caged;
				t.busyUntil = -1;
				t.answeredAt = now;
				t.reached = false;
				t.failedUntil = now + 30;
			}
		});
		helper.succeedWhen(() -> {
			check(helper, !copied.isEmpty(), "took the walled-in trier's answer at least once");
			check(helper, archer[0].getMainHandItem().is(Items.BOW), "tried itself and fetched its bow (failed answers taken: " + copied.size() + ")");
		});
	}
}
