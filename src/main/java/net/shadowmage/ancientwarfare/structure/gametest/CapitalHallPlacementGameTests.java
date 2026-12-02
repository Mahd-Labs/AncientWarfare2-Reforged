package net.shadowmage.ancientwarfare.structure.gametest;

import com.mojang.authlib.GameProfile;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.npc.init.AWNPCBlocks;
import net.shadowmage.ancientwarfare.npc.tile.TileCapitalHall;
import net.shadowmage.ancientwarfare.structure.command.CommandCapital;
import net.shadowmage.ancientwarfare.structure.config.AWStructureStatics;
import net.shadowmage.ancientwarfare.structure.event.CapitalEvents;
import net.shadowmage.ancientwarfare.structure.gamedata.StructureEntry;
import net.shadowmage.ancientwarfare.structure.gamedata.StructureMap;
import net.shadowmage.ancientwarfare.structure.template.StructureTemplate;
import net.shadowmage.ancientwarfare.structure.template.build.StructureBB;
import net.shadowmage.ancientwarfare.structure.template.build.StructureBuilder;
import net.shadowmage.ancientwarfare.structure.template.scan.TemplateScanner;
import net.shadowmage.ancientwarfare.structure.town.CapitalHallPlacer;
import net.shadowmage.ancientwarfare.structure.town.CapitalTable;
import net.shadowmage.ancientwarfare.structure.town.TownBoundingArea;
import net.shadowmage.ancientwarfare.structure.town.TownGenerator;
import net.shadowmage.ancientwarfare.structure.town.TownTemplate;
import net.shadowmage.ancientwarfare.structure.town.TownTemplateManager;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

/*
 * Where the capital hall of a capital town is placed: on the row's spot inside the row's piece, turned as the structure
 * builder turns the piece; else the nearest free cell, the unique building's door, the town centre. Towns generated
 * before get their hall at the centre when a player is inside; a missing hall comes back; /awcapital place sets or
 * moves it; the switch turns all of it off; the entry keeps the hall's position and owner.
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class CapitalHallPlacementGameTests {
	private static final String TEMPLATE = "npc_empty";
	private static final String TOWN = "EmpireWalledCity";

	static void check(boolean condition, String message) {
		if (!condition) {
			throw new GameTestAssertException(message);
		}
	}

	private static String key(Component c) {
		return c.getContents() instanceof TranslatableContents t ? t.getKey() : c.getString();
	}

	/* a stone floor at y 1 over the whole test area */
	static void floor(GameTestHelper helper) {
		for (int x = 0; x < 16; x++) {
			for (int z = 0; z < 16; z++) {
				helper.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
			}
		}
	}

	/* the test area as a capital town entry (y 1 to 10), without a hall */
	private static StructureEntry town(GameTestHelper helper, String name, BlockPos min, BlockPos max) {
		StructureEntry e = new StructureEntry(new StructureBB(min, max), name, 300, min.getX() >> 4, min.getZ() >> 4);
		StructureMap.get(helper.getLevel()).setGeneratedAt(helper.getLevel(), min.getX(), min.getZ(), e, false);
		return e;
	}

	static StructureEntry town(GameTestHelper helper) {
		return town(helper, TOWN, helper.absolutePos(new BlockPos(0, 1, 0)), helper.absolutePos(new BlockPos(15, 10, 15)));
	}

	/* the structure map keeps entries: after the test the entry is no capital and covers no block */
	static void retire(StructureEntry e) {
		e.name = "aw_gametest_former_capital";
		BlockPos gone = new BlockPos(e.getBB().min.getX(), -3000, e.getBB().min.getZ());
		e.getBB().min = gone;
		e.getBB().max = gone;
	}

	static boolean isHall(GameTestHelper helper, BlockPos abs) {
		return helper.getLevel().getBlockState(abs).is(AWNPCBlocks.CAPITAL_HALL.get());
	}

	static int hallsIn(GameTestHelper helper) {
		int n = 0;
		for (BlockPos p : BlockPos.betweenClosed(helper.absolutePos(new BlockPos(0, 1, 0)), helper.absolutePos(new BlockPos(15, 10, 15)))) {
			if (isHall(helper, p)) {
				n++;
			}
		}
		return n;
	}

	/* the hall at abs and the entry agree: block, entry position, town and area */
	static void checkHall(GameTestHelper helper, StructureEntry e, BlockPos abs, String what) {
		check(isHall(helper, abs), what + ": no capital hall at " + abs + " but " + helper.getLevel().getBlockState(abs));
		check(abs.equals(e.getCapitalHallPos()), what + ": the entry's hall position is " + e.getCapitalHallPos() + ", expected " + abs);
		TileCapitalHall t = (TileCapitalHall) helper.getLevel().getBlockEntity(abs);
		check(t != null && t.getCapitalTown().equals(e.getName()), what + ": the tile's town is " + (t == null ? null : t.getCapitalTown()));
		var area = net.shadowmage.ancientwarfare.structure.util.CapitalArea.box(helper.getLevel(), e);
		check(t.getAreaMin().equals(area.min) && t.getAreaMax().equals(area.max), what + ": the tile's area " + t.getAreaMin() + " " + t.getAreaMax() + " is not the capital area " + area.min + " " + area.max);
		check(t.inArea(abs), what + ": the hall is outside its own area");
	}

	static void clearHall(GameTestHelper helper, StructureEntry e) {
		if (e.getCapitalHallPos() != null) {
			helper.getLevel().setBlock(e.getCapitalHallPos(), Blocks.AIR.defaultBlockState(), 3);
		}
		e.setCapitalHallPos(null);
	}

	/*
	 * A 7 x 5 x 9 piece with a marker at piece cell (2,1,6), built by the StructureBuilder facing north, east, south
	 * and west: worldCell gives the marker's world position each time.
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "capitalHallFaces")
	public static void worldCellMatchesBuilderOnAllFaces(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		BlockPos min = helper.absolutePos(new BlockPos(1, 2, 1));
		BlockPos max = min.offset(6, 4, 8);
		for (BlockPos p : BlockPos.betweenClosed(min, max)) {
			level.setBlock(p, Blocks.AIR.defaultBlockState(), 3);
		}
		level.setBlock(min.offset(0, 0, 0), Blocks.STONE_BRICKS.defaultBlockState(), 3); //a block at the piece origin
		level.setBlock(min.offset(2, 1, 6), Blocks.LAPIS_BLOCK.defaultBlockState(), 3);
		StructureTemplate template = TemplateScanner.scan(level, Collections.emptySet(), min, max, min, 0, "aw_gametest_capital_faces");
		check(template.getSize().getX() == 7 && template.getSize().getZ() == 9, "the piece is " + template.getSize());
		for (BlockPos p : BlockPos.betweenClosed(min, max)) {
			level.setBlock(p, Blocks.AIR.defaultBlockState(), 3);
		}
		BlockPos key = helper.absolutePos(new BlockPos(8, 2, 8));
		List<String> results = new ArrayList<>();
		for (Direction face : new Direction[] {Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST}) {
			StructureBuilder builder = new StructureBuilder(level, template, face, key);
			builder.instantConstruction();
			StructureBB bb = builder.getBoundingBox();
			List<BlockPos> markers = new ArrayList<>();
			for (BlockPos p : BlockPos.betweenClosed(bb.min.offset(-2, -2, -2), bb.max.offset(2, 2, 2))) {
				if (level.getBlockState(p).is(Blocks.LAPIS_BLOCK)) {
					markers.add(p.immutable());
				}
			}
			int turns = (face.get2DDataValue() + 2) % 4;
			BlockPos expected = CapitalHallPlacer.worldCell(new BlockPos(2, 1, 6), template.getSize(), turns, bb.min);
			results.add(face + ": marker " + markers + ", worldCell " + expected);
			for (BlockPos p : BlockPos.betweenClosed(bb.min.offset(-2, -2, -2), bb.max.offset(2, 2, 2))) {
				level.setBlock(p, Blocks.AIR.defaultBlockState(), 3);
			}
			check(markers.size() == 1 && markers.get(0).equals(expected), "face " + results.get(results.size() - 1) + " (all: " + results + ")");
		}
		helper.succeed();
	}

	/* a town generator over the test's chunk, for a town template of the pack */
	private static TownGenerator generator(GameTestHelper helper, String template) {
		TownTemplate t = TownTemplateManager.INSTANCE.getTemplate(template).orElseThrow(() -> new GameTestAssertException("town template " + template + " is not loaded"));
		BlockPos at = helper.absolutePos(new BlockPos(7, 2, 7));
		int floorY = helper.absolutePos(new BlockPos(0, 1, 0)).getY();
		return new TownGenerator(helper.getLevel(), new TownBoundingArea(at.getX() >> 4, at.getZ() >> 4, at.getX() >> 4, at.getZ() >> 4, floorY - 3, floorY + 20), t);
	}

	/* the piece of the row, placed so that the row's spot lands on target (no turn) */
	private static TownGenerator.PlacedPiece pieceWithSpotAt(CapitalTable.Row row, BlockPos target, boolean unique) {
		BlockPos bbMin = target.subtract(row.spot());
		return new TownGenerator.PlacedPiece(row.piece(), new StructureBB(bbMin, bbMin.offset(29, 24, 29)), 0, new Vec3i(30, 25, 30), bbMin, Direction.SOUTH, unique);
	}

	/*
	 * The generator's after-buildings call with a queued piece of the row: the hall stands on the row's spot; the entry
	 * has the position; the tile's area is the town box. A town that is no capital (NorskaUnwalledTown) gets none.
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "capitalHallCallback")
	public static void generatorCallbackPlacesOnTheSpot(GameTestHelper helper) {
		floor(helper);
		CapitalTable.Row row = CapitalTable.row(TOWN).orElseThrow();
		BlockPos target = helper.absolutePos(new BlockPos(5, 2, 5));
		StructureEntry plain = null;
		StructureEntry capital = null;
		try {
			TownGenerator norska = generator(helper, "NorskaUnwalledTown");
			BlockPos c = norska.townCentre();
			plain = town(helper, "NorskaUnwalledTown", c.offset(-40, -5, -40), c.offset(40, 20, 40));
			norska.placedPieces.add(pieceWithSpotAt(row, target, true));
			CapitalHallPlacer.placeForTown(norska);
			check(!isHall(helper, target) && plain.getCapitalHallPos() == null, "a town that is no capital got a hall");
			retire(plain);
			plain = null;

			TownGenerator gen = generator(helper, TOWN);
			c = gen.townCentre();
			capital = town(helper, TOWN, c.offset(-40, -5, -40), c.offset(40, 20, 40));
			gen.placedPieces.add(pieceWithSpotAt(row, target, true));
			CapitalHallPlacer.placeForTown(gen);
			checkHall(helper, capital, target, "generated capital");
			check(hallsIn(helper) == 1, "halls in the area: " + hallsIn(helper));
		}
		finally {
			if (plain != null) {
				retire(plain);
			}
			if (capital != null) {
				clearHall(helper, capital);
				retire(capital);
			}
		}
		helper.succeed();
	}

	/* the spot is blocked: the nearest free cell within 4; no piece: beside the unique's door; nothing: the centre */
	//sky access: without it the test area gets a barrier roof, which the centre column's top would find
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, skyAccess = true)
	public static void fallbacksNearSpotDoorCentre(GameTestHelper helper) {
		floor(helper);
		StructureEntry e = town(helper);
		try {
			CapitalTable.Row row = new CapitalTable.Row(TOWN, "aw_gametest_piece", new BlockPos(1, 1, 1), "empire", "", "knight", "empire");
			BlockPos spot = helper.absolutePos(new BlockPos(5, 2, 5));
			helper.getLevel().setBlock(spot, Blocks.STONE.defaultBlockState(), 3);
			CapitalHallPlacer.Result r = CapitalHallPlacer.place(helper.getLevel(), e, row, List.of(pieceWithSpotAt(row, spot, false)));
			check(r.where() == CapitalHallPlacer.Where.NEAR_SPOT && r.pos() != null && !r.pos().equals(spot), "blocked spot: " + r);
			check(Math.max(Math.abs(r.pos().getX() - spot.getX()), Math.abs(r.pos().getZ() - spot.getZ())) <= 4 && spot.getY() - r.pos().getY() <= 1, "blocked spot: too far " + r + " from " + spot);
			check(r.pos().distSqr(spot) <= 1, "blocked spot: not the nearest free cell: " + r);
			checkHall(helper, e, r.pos(), "near the spot");
			clearHall(helper, e);
			helper.getLevel().setBlock(spot, Blocks.AIR.defaultBlockState(), 3);

			BlockPos door = helper.absolutePos(new BlockPos(10, 2, 10));
			TownGenerator.PlacedPiece unique = new TownGenerator.PlacedPiece("aw_gametest_unique", new StructureBB(door, door.offset(3, 3, 3)), 0, new Vec3i(4, 4, 4), door, Direction.SOUTH, true);
			r = CapitalHallPlacer.place(helper.getLevel(), e, row, List.of(unique));
			check(r.where() == CapitalHallPlacer.Where.UNIQUE_DOOR && r.pos() != null, "no piece: " + r);
			check(Math.max(Math.abs(r.pos().getX() - door.getX()), Math.abs(r.pos().getZ() - door.getZ())) <= 4, "no piece: " + r + " not within 4 of the door " + door);
			check(r.pos().getZ() < door.getZ(), "no piece: " + r + " not on the road side (north) of the door " + door);
			checkHall(helper, e, r.pos(), "beside the door");
			clearHall(helper, e);

			r = CapitalHallPlacer.place(helper.getLevel(), e, row, List.of());
			BlockPos centre = helper.absolutePos(new BlockPos(7, 2, 7));
			check(r.where() == CapitalHallPlacer.Where.CENTRE && centre.equals(r.pos()), "no piece, no unique: " + r + ", expected the centre " + centre);
			checkHall(helper, e, r.pos(), "at the centre");
			clearHall(helper, e);
		}
		finally {
			clearHall(helper, e);
			retire(e);
		}
		helper.succeed();
	}

	static FakePlayer fake(GameTestHelper helper, String name, BlockPos rel) {
		FakePlayer p = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.nameUUIDFromBytes(name.getBytes(java.nio.charset.StandardCharsets.UTF_8)), name));
		BlockPos at = helper.absolutePos(rel);
		p.setPos(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
		return p;
	}

	/*
	 * An old capital entry (no hall) and a player inside: nothing before the 100th tick, a hall at the centre on it; a
	 * second player inside does not place a second hall.
	 */
	//sky access: without it the test area gets a barrier roof, which the centre column's top would find
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, skyAccess = true)
	public static void lazyPlacementAtTheCentre(GameTestHelper helper) {
		floor(helper);
		StructureEntry e = town(helper);
		try {
			FakePlayer a = fake(helper, "aw_gt_capital_lazy_a", new BlockPos(3, 2, 3));
			a.tickCount = 99;
			CapitalEvents.onPlayerTick(new PlayerTickEvent.Post(a));
			check(e.getCapitalHallPos() == null && hallsIn(helper) == 0, "placed before the check tick");
			a.tickCount = 100;
			CapitalEvents.onPlayerTick(new PlayerTickEvent.Post(a));
			BlockPos centre = helper.absolutePos(new BlockPos(7, 2, 7));
			checkHall(helper, e, centre, "lazy placement");
			check(!((TileCapitalHall) helper.getLevel().getBlockEntity(centre)).isClaimed() && e.getCapitalOwner() == null, "an unconquered old town's hall came claimed");
			FakePlayer b = fake(helper, "aw_gt_capital_lazy_b", new BlockPos(12, 2, 12));
			b.tickCount = 200;
			CapitalEvents.onPlayerTick(new PlayerTickEvent.Post(b));
			check(hallsIn(helper) == 1 && centre.equals(e.getCapitalHallPos()), "second player: " + hallsIn(helper) + " halls, entry at " + e.getCapitalHallPos());
			FakePlayer outside = fake(helper, "aw_gt_capital_lazy_c", new BlockPos(3, 2, 3));
			outside.setPos(outside.getX() + 40, outside.getY(), outside.getZ());
			check(CapitalEvents.checkAround(helper.getLevel(), outside.getBlockX(), outside.getBlockZ()) == 0, "a player outside the town placed a hall");
		}
		finally {
			clearHall(helper, e);
			retire(e);
		}
		helper.succeed();
	}

	/* a claimed town's hall removed: set again at the same position, with the town's owner */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE)
	public static void missingHallComesBackWithOwner(GameTestHelper helper) {
		floor(helper);
		StructureEntry e = town(helper);
		try {
			UUID owner = UUID.nameUUIDFromBytes("aw_gt_capital_owner".getBytes(java.nio.charset.StandardCharsets.UTF_8));
			e.setCapitalOwner(owner, "CapitalOwner");
			BlockPos at = helper.absolutePos(new BlockPos(6, 2, 9));
			CapitalHallPlacer.putHall(helper.getLevel(), e, at);
			helper.getLevel().setBlock(at, Blocks.AIR.defaultBlockState(), 3);
			check(!isHall(helper, at), "the hall was not removed");
			check(CapitalEvents.checkAround(helper.getLevel(), at.getX(), at.getZ()) == 1, "the missing hall was not set again");
			checkHall(helper, e, at, "set again");
			TileCapitalHall t = (TileCapitalHall) helper.getLevel().getBlockEntity(at);
			check(t.isClaimed() && owner.equals(t.getOwner().getUUID()) && "CapitalOwner".equals(t.getOwner().getName()), "the hall set again has owner " + t.getOwner());
			check(CapitalEvents.checkAround(helper.getLevel(), at.getX(), at.getZ()) == 0 && hallsIn(helper) == 1, "a standing hall was placed again");
		}
		finally {
			clearHall(helper, e);
			retire(e);
		}
		helper.succeed();
	}

	/* /awcapital place: placed, then moved with the owner and the claim kept; outside a capital; no floor; level 2 only */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE)
	public static void commandPlacesAndMoves(GameTestHelper helper) {
		floor(helper);
		StructureEntry e = town(helper);
		ServerLevel level = helper.getLevel();
		try {
			BlockPos first = helper.absolutePos(new BlockPos(4, 2, 4));
			CommandCapital.Outcome o = CommandCapital.placeAt(level, first);
			check(o.ok() && key(o.line()).equals("guistrings.capital.cmd.placed"), "first place: " + o);
			checkHall(helper, e, first, "placed by command");
			UUID owner = UUID.nameUUIDFromBytes("aw_gt_capital_cmd".getBytes(java.nio.charset.StandardCharsets.UTF_8));
			e.setCapitalOwner(owner, "CmdOwner");
			e.setConquered();

			BlockPos second = helper.absolutePos(new BlockPos(11, 2, 9));
			o = CommandCapital.placeAt(level, second);
			check(o.ok() && key(o.line()).equals("guistrings.capital.cmd.moved"), "move: " + o);
			check(!isHall(helper, first), "the old hall still stands");
			checkHall(helper, e, second, "moved by command");
			TileCapitalHall t = (TileCapitalHall) level.getBlockEntity(second);
			check(t.isClaimed() && owner.equals(t.getOwner().getUUID()), "the moved hall's owner is " + t.getOwner());
			check(owner.equals(e.getCapitalOwner()), "moving unclaimed the town");
			check(hallsIn(helper) == 1, "halls after the move: " + hallsIn(helper));

			o = CommandCapital.placeAt(level, helper.absolutePos(new BlockPos(4, 2, 4)).offset(5000, 0, 0));
			check(!o.ok() && key(o.line()).equals("guistrings.capital.cmd.not_capital"), "outside: " + o);
			//above the town box is still the capital (its footprint at any height): refused for want of a floor only
			o = CommandCapital.placeAt(level, helper.absolutePos(new BlockPos(4, 12, 4)));
			check(!o.ok() && key(o.line()).equals("guistrings.capital.cmd.no_spot"), "above the box: " + o);
			o = CommandCapital.placeAt(level, helper.absolutePos(new BlockPos(4, 6, 4)));
			check(!o.ok() && key(o.line()).equals("guistrings.capital.cmd.no_spot"), "no floor: " + o);
			check(second.equals(e.getCapitalHallPos()), "a refused command changed the hall position");

			CommandSourceStack source = level.getServer().createCommandSourceStack().withLevel(level);
			com.mojang.brigadier.tree.CommandNode<CommandSourceStack> node = level.getServer().getCommands().getDispatcher().getRoot().getChild("awcapital");
			check(node != null, "/awcapital is not registered");
			check(!node.canUse(source.withPermission(0)) && !node.canUse(source.withPermission(1)), "/awcapital is open below level 2");
			check(node.canUse(source.withPermission(2)), "/awcapital is refused at level 2");
		}
		finally {
			clearHall(helper, e);
			retire(e);
		}
		helper.succeed();
	}

	/* capital_halls_enabled false: no hall from the generator, none from lazy placement, a missing one stays missing */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "capitalHallsOff")
	public static void switchedOffPlacesNothing(GameTestHelper helper) {
		floor(helper);
		boolean was = AWStructureStatics.capitalHallsEnabled;
		StructureEntry e = null;
		StructureEntry wide = null;
		try {
			AWStructureStatics.capitalHallsEnabled = false;
			e = town(helper);
			FakePlayer a = fake(helper, "aw_gt_capital_off", new BlockPos(3, 2, 3));
			a.tickCount = 100;
			CapitalEvents.onPlayerTick(new PlayerTickEvent.Post(a));
			check(CapitalEvents.checkAround(helper.getLevel(), a.getBlockX(), a.getBlockZ()) == 0 && e.getCapitalHallPos() == null && hallsIn(helper) == 0, "lazy placement while off");
			BlockPos at = helper.absolutePos(new BlockPos(6, 2, 6));
			e.setCapitalHallPos(at);
			check(!CapitalHallPlacer.ensureHall(helper.getLevel(), e) && !isHall(helper, at), "a missing hall was set again while off");
			e.setCapitalHallPos(null);
			retire(e);
			e = null;

			TownGenerator gen = generator(helper, TOWN);
			BlockPos c = gen.townCentre();
			wide = town(helper, TOWN, c.offset(-40, -5, -40), c.offset(40, 20, 40));
			CapitalTable.Row row = CapitalTable.row(TOWN).orElseThrow();
			BlockPos target = helper.absolutePos(new BlockPos(5, 2, 5));
			gen.placedPieces.add(pieceWithSpotAt(row, target, true));
			CapitalHallPlacer.placeForTown(gen);
			check(!isHall(helper, target) && wide.getCapitalHallPos() == null, "the generator placed a hall while off");
		}
		finally {
			AWStructureStatics.capitalHallsEnabled = was;
			if (e != null) {
				clearHall(helper, e);
				retire(e);
			}
			if (wide != null) {
				clearHall(helper, wide);
				retire(wide);
			}
		}
		helper.succeed();
	}

	/* the entry keeps hall position, owner and owner name through save and load; an old entry reads as no hall, unclaimed */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE)
	public static void entryFieldsSaveAndLoad(GameTestHelper helper) {
		BlockPos min = helper.absolutePos(new BlockPos(0, 1, 0));
		StructureEntry old = new StructureEntry(new StructureBB(min, min.offset(15, 9, 15)), TOWN, 300, 1, 2);
		CompoundTag oldTag = new CompoundTag();
		old.writeToNBT(oldTag);
		check(!oldTag.contains("capitalHallPos") && !oldTag.contains("capitalOwner") && !oldTag.contains("capitalOwnerName"), "an entry without hall writes the fields: " + oldTag);
		StructureEntry readOld = new StructureEntry();
		readOld.readFromNBT(oldTag);
		check(readOld.getCapitalHallPos() == null && readOld.getCapitalOwner() == null && readOld.getCapitalOwnerName().isEmpty(), "an old entry reads as having a hall or an owner");

		StructureEntry e = new StructureEntry(new StructureBB(min, min.offset(15, 9, 15)), TOWN, 300, 1, 2);
		UUID owner = UUID.nameUUIDFromBytes("aw_gt_capital_nbt".getBytes(java.nio.charset.StandardCharsets.UTF_8));
		BlockPos hall = min.offset(3, 1, 4);
		e.setCapitalHallPos(hall);
		e.setCapitalOwner(owner, "NbtOwner");
		CompoundTag tag = new CompoundTag();
		e.writeToNBT(tag);
		StructureEntry read = new StructureEntry();
		read.readFromNBT(tag);
		check(hall.equals(read.getCapitalHallPos()) && owner.equals(read.getCapitalOwner()) && "NbtOwner".equals(read.getCapitalOwnerName()),
				"read back: " + read.getCapitalHallPos() + " " + read.getCapitalOwner() + " " + read.getCapitalOwnerName());
		helper.succeed();
	}
}
