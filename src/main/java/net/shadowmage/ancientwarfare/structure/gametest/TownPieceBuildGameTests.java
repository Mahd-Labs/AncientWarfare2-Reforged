package net.shadowmage.ancientwarfare.structure.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.core.util.BlockTools;
import net.shadowmage.ancientwarfare.structure.api.TemplateRuleBlock;
import net.shadowmage.ancientwarfare.structure.template.StructureTemplate;
import net.shadowmage.ancientwarfare.structure.template.StructureTemplateManager;
import net.shadowmage.ancientwarfare.structure.template.build.StructureBB;
import net.shadowmage.ancientwarfare.structure.template.build.StructureBuilder;
import net.shadowmage.ancientwarfare.structure.template.plugin.defaultplugins.blockrules.TemplateRuleBlockDoors;
import net.shadowmage.ancientwarfare.structure.tile.SpawnerSettings;
import net.shadowmage.ancientwarfare.structure.tile.TileAdvancedSpawner;
import net.shadowmage.ancientwarfare.vehicle.entity.VehicleBase;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

/*
 * The Empire town pieces put back into the town lists, built alone: every block lands as its template rule says in all
 * four facings (a door as a whole from its upper rule, as 1.12 placed it), the stock barn's gable walls have no holes, its goat spawners name the vanilla goat, and the ballista wall tower places its ballista.
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class TownPieceBuildGameTests {
	private static final Direction[] FACES = {Direction.SOUTH, Direction.WEST, Direction.NORTH, Direction.EAST};
	private static final List<Property<?>> COMPARED = List.of(BlockStateProperties.HORIZONTAL_FACING, BlockStateProperties.FACING,
			BlockStateProperties.HALF, BlockStateProperties.SLAB_TYPE, BlockStateProperties.DOUBLE_BLOCK_HALF, BlockStateProperties.BED_PART,
			BlockStateProperties.AXIS);

	private static void check(boolean condition, String message) {
		if (!condition) {
			throw new GameTestAssertException(message);
		}
	}

	private static StructureTemplate template(String name) {
		return StructureTemplateManager.getTemplate(name).orElseThrow(() -> new GameTestAssertException(name + " is not loaded"));
	}

	private static StructureBuilder build(GameTestHelper helper, StructureTemplate template, Direction face, int dx, int dz) {
		ServerLevel level = helper.getLevel();
		BlockPos origin = helper.absolutePos(BlockPos.ZERO);
		BlockPos hit = new BlockPos(origin.getX() + dx, 100, origin.getZ() + dz);
		StructureBuilder builder = new StructureBuilder(level, template, face, hit);
		StructureBB bb = builder.getBoundingBox();
		for (int x = bb.min.getX() - 2; x <= bb.max.getX() + 2; x++) {
			for (int z = bb.min.getZ() - 2; z <= bb.max.getZ() + 2; z++) {
				level.getChunk(x >> 4, z >> 4);
				for (int y = bb.min.getY() - 2; y < bb.min.getY(); y++) {
					level.setBlock(new BlockPos(x, y, z), Blocks.STONE.defaultBlockState(), 2);
				}
			}
		}
		builder.instantConstruction();
		return builder;
	}

	/* every template position holds the rule's block (and its facing / half / axis), or air where the template has none */
	private static void placesAsTemplate(GameTestHelper helper, String name, int dz) {
		StructureTemplate template = template(name);
		ServerLevel level = helper.getLevel();
		List<String> wrong = new ArrayList<>();
		int total = 0;
		int stairShapes = 0;
		for (int f = 0; f < FACES.length; f++) {
			Direction face = FACES[f];
			StructureBuilder builder = build(helper, template, face, 7000 + f * 64, dz);
			int turns = (face.get2DDataValue() + 2) % 4;
			StructureBB bb = builder.getBoundingBox();
			for (int y = 0; y < template.getSize().getY(); y++) {
				for (int z = 0; z < template.getSize().getZ(); z++) {
					for (int x = 0; x < template.getSize().getX(); x++) {
						BlockPos t = new BlockPos(x, y, z);
						BlockPos world = BlockTools.rotateInArea(t, template.getSize().getX(), template.getSize().getZ(), turns).offset(bb.min);
						Optional<TemplateRuleBlock> rule = template.getRuleAt(t);
						BlockState actual = level.getBlockState(world);
						String problem = null;
						if (rule.isEmpty()) {
							if (!actual.isAir()) {
								problem = "air expected, found " + actual;
							}
						} else if (rule.get() instanceof TemplateRuleBlockDoors && rule.get().getState(0).getValue(DoorBlock.HALF) == DoubleBlockHalf.LOWER) {
							//1.12 placed a door's both halves from its upper rule (the lower rule places nothing): the block is compared, not its state
							Block door = rule.get().getState(0).getBlock();
							if (actual.getBlock() != door) {
								problem = "expected " + door + " (lower half), found " + actual;
							}
						} else {
							BlockState expected = rule.get().getState(turns);
							if (actual.getBlock() instanceof StairBlock && actual != Block.updateFromNeighbourShapes(actual, level, world)) {
								stairShapes++;
							}
							if (expected.getBlock() != actual.getBlock()) {
								problem = "expected " + expected + ", found " + actual;
							} else {
								for (Property<?> p : COMPARED) {
									if (expected.hasProperty(p) && actual.hasProperty(p) && !expected.getValue(p).equals(actual.getValue(p))) {
										problem = "expected " + expected + ", found " + actual;
										break;
									}
								}
							}
						}
						if (problem != null) {
							total++;
							if (wrong.size() < 12) {
								wrong.add(face + " template " + x + "," + y + "," + z + ": " + problem);
							}
						}
					}
				}
			}
		}
		AncientWarfare.LOG.info("GameTest town piece build {}: {} wrong position(s) over 4 facings {}; stairs whose shape differs from what their neighbours give: {}", name, total, wrong, stairShapes);
		check(total == 0, name + ": " + total + " position(s) not as the template says, e.g. " + wrong);
		helper.succeed();
	}

	@GameTest(template = "core_empty", timeoutTicks = 400)
	public static void commanderTowerPlacesAsTemplate(GameTestHelper helper) {
		placesAsTemplate(helper, RestoredTownPiecesGameTests.COMMANDER_TOWER, -7000);
	}

	@GameTest(template = "core_empty", timeoutTicks = 400)
	public static void stockBarnPlacesAsTemplate(GameTestHelper helper) {
		placesAsTemplate(helper, RestoredTownPiecesGameTests.STOCK_BARN, -7200);
	}

	@GameTest(template = "core_empty", timeoutTicks = 400)
	public static void ballistaTowerPlacesAsTemplate(GameTestHelper helper) {
		placesAsTemplate(helper, RestoredTownPiecesGameTests.BALLISTA_TOWER, -7400);
	}

	/* the barn's two gable walls (template z 6 and 16, x 4 to 12) have no hole: every column is solid from the ground (y 1) up to its top block */
	@GameTest(template = "core_empty", timeoutTicks = 400)
	public static void stockBarnGablesHaveNoHoles(GameTestHelper helper) {
		StructureTemplate template = template(RestoredTownPiecesGameTests.STOCK_BARN);
		StructureBuilder builder = build(helper, template, Direction.SOUTH, 7000, -8000);
		int turns = (Direction.SOUTH.get2DDataValue() + 2) % 4;
		StructureBB bb = builder.getBoundingBox();
		List<String> holes = new ArrayList<>();
		for (int z : new int[]{6, 16}) {
			for (int x = 4; x <= 12; x++) {
				int top = 0;
				for (int y = 1; y < template.getSize().getY(); y++) {
					if (template.getRuleAt(new BlockPos(x, y, z)).isPresent()) {
						top = y;
					}
				}
				for (int y = 1; y <= top; y++) {
					BlockPos world = BlockTools.rotateInArea(new BlockPos(x, y, z), template.getSize().getX(), template.getSize().getZ(), turns).offset(bb.min);
					if (helper.getLevel().getBlockState(world).isAir()) {
						holes.add(x + "," + y + "," + z);
					}
				}
			}
		}
		check(holes.isEmpty(), "air in the stock barn's gable walls at template " + holes);
		helper.succeed();
	}

	/* the barn's four goat spawners name the vanilla goat and will spawn one each; no spawner names a mod that is not here */
	@GameTest(template = "core_empty", timeoutTicks = 400)
	public static void stockBarnGoatSpawnersSpawnVanillaGoats(GameTestHelper helper) {
		StructureBuilder builder = build(helper, template(RestoredTownPiecesGameTests.STOCK_BARN), Direction.SOUTH, 7000, -7600);
		StructureBB bb = builder.getBoundingBox();
		Map<String, Integer> ids = new TreeMap<>();
		int goatsThatSpawn = 0;
		for (BlockPos p : BlockPos.betweenClosed(bb.min, bb.max)) {
			if (helper.getLevel().getBlockEntity(p) instanceof TileAdvancedSpawner spawner) {
				for (SpawnerSettings.EntitySpawnGroup group : spawner.getSettings().getSpawnGroups()) {
					for (SpawnerSettings.EntitySpawnSettings e : group.getEntitiesToSpawn()) {
						ResourceLocation id = e.getId();
						ids.merge(id.toString(), 1, Integer::sum);
						if (id.equals(ResourceLocation.withDefaultNamespace("goat")) && e.getSpawnTotal() > 0) {
							goatsThatSpawn++;
						}
					}
				}
			}
		}
		check(goatsThatSpawn == 4, "goat spawners that spawn: " + goatsThatSpawn + ", expected 4; spawner ids " + ids);
		check(ids.keySet().stream().noneMatch(id -> id.startsWith("betteranimalsplus:")), "a spawner still names a mod entity: " + ids);
		helper.succeed();
	}

	/* the ballista wall tower's vehicle rule (a ballista, type 5) puts a ballista into the built tower */
	@GameTest(template = "core_empty", timeoutTicks = 600)
	public static void ballistaTowerPlacesItsBallista(GameTestHelper helper) {
		StructureBuilder builder = build(helper, template(RestoredTownPiecesGameTests.BALLISTA_TOWER), Direction.SOUTH, 7000, -7800);
		StructureBB bb = builder.getBoundingBox();
		AABB box = new AABB(bb.min.getX(), bb.min.getY(), bb.min.getZ(), bb.max.getX() + 1, bb.max.getY() + 1, bb.max.getZ() + 1).inflate(2);
		//entities of chunks that were just loaded are not visible to queries at once
		helper.succeedWhen(() -> {
			List<VehicleBase> vehicles = helper.getLevel().getEntitiesOfClass(VehicleBase.class, box);
			check(!vehicles.isEmpty(), "no vehicle in the built ballista tower " + bb);
			AncientWarfare.LOG.info("GameTest town piece build: ballista tower vehicle {} at {}", vehicles.get(0).vehicleType, vehicles.get(0).blockPosition());
		});
	}
}
