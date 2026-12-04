package net.shadowmage.ancientwarfare.structure.gametest;

import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.ByteTag;
import net.minecraft.nbt.LongTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.core.util.ItemTools;
import net.shadowmage.ancientwarfare.structure.config.AWStructureStatics;
import net.shadowmage.ancientwarfare.structure.init.AWStructureItems;
import net.shadowmage.ancientwarfare.structure.item.ItemStructureBuilder;
import net.shadowmage.ancientwarfare.structure.item.ItemStructureSettings;
import net.shadowmage.ancientwarfare.structure.template.StructureTemplate;
import net.shadowmage.ancientwarfare.structure.template.StructureTemplateManager;
import net.shadowmage.ancientwarfare.structure.template.build.StructureBB;
import net.shadowmage.ancientwarfare.structure.template.build.StructureBuilderTicked;
import net.shadowmage.ancientwarfare.structure.template.build.StructurePlacementQueue;
import net.shadowmage.ancientwarfare.structure.template.build.validation.StructureValidationType;
import net.shadowmage.ancientwarfare.structure.template.build.validation.StructureValidator;
import net.shadowmage.ancientwarfare.structure.template.build.validation.properties.StructureValidationProperties;
import net.shadowmage.ancientwarfare.structure.template.scan.TemplateScanner;
import net.shadowmage.ancientwarfare.structure.worldgen.WorldStructureGenerator;

import java.util.Collections;
import java.util.UUID;
import java.util.function.Consumer;

/*
 * The player build routes build a template exactly as before the world-gen blend border, slope cut, underfill depth
 * limit and overhead limit: those are for world generation only. Each test builds a scanned hut with both world-gen
 * keys on, on a site world generation would blend, cut or refuse (a bank 12 over the hut's top on its north half, a
 * 14-deep dip under its south-east corner, an uneven ring). Tests 1 to 3 compare a block snapshot of the area before
 * and after; test 4 checks the old preparation's shape.
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class PlayerBuildRoutesGameTests {
	private static final String TEMPLATE = "core_empty";
	private static final int AROUND = 12;
	private static final int BELOW = 18;
	private static final int ABOVE = 24;

	private static void check(GameTestHelper helper, boolean condition, String message) {
		if (!condition) {
			helper.fail(message);
		}
	}

	/* a 5 x 4 x 5 hut (stone brick floor, lapis corner posts) scanned in the test area, ground validation with border 3 */
	private static StructureTemplate hut(GameTestHelper helper, String name) {
		ServerLevel level = helper.getLevel();
		BlockPos min = helper.absolutePos(new BlockPos(2, 2, 2));
		BlockPos max = min.offset(4, 3, 4);
		for (BlockPos p : BlockPos.betweenClosed(min, max)) {
			BlockState state = Blocks.AIR.defaultBlockState();
			boolean corner = (p.getX() == min.getX() || p.getX() == max.getX()) && (p.getZ() == min.getZ() || p.getZ() == max.getZ());
			if (p.getY() == min.getY()) {
				state = Blocks.STONE_BRICKS.defaultBlockState();
			} else if (corner) {
				state = Blocks.LAPIS_BLOCK.defaultBlockState();
			}
			level.setBlock(p, state, 3);
		}
		StructureTemplate template = TemplateScanner.scan(level, Collections.emptySet(), min, max, min.offset(2, 0, 0), 0, name);
		StructureValidator validator = StructureValidationType.GROUND.getValidator();
		validator.setPropertyValue(StructureValidationProperties.BORDER_SIZE, 3);
		validator.setPropertyValue(StructureValidationProperties.MAX_FILL, 20);
		validator.setPropertyValue(StructureValidationProperties.MAX_LEVELING, 0);
		validator.setPropertyValue(StructureValidationProperties.BIOME_WHITE_LIST, false);
		validator.setPropertyValue(StructureValidationProperties.SURVIVAL, true);
		template.setValidationSettings(validator);
		return template;
	}

	/* the build key and box of the hut on a far site, its floor at ground + 1, with the terrain built around it */
	private record Site(ServerLevel level, BlockPos key, Direction face, StructureBB bb) {
		BlockState[] snapshot() {
			BlockState[] ret = new BlockState[volume()];
			int i = 0;
			for (BlockPos p : BlockPos.betweenClosed(lo(), hi())) {
				ret[i++] = level.getBlockState(p);
			}
			return ret;
		}

		BlockPos lo() {
			return bb.min.offset(-AROUND, -BELOW, -AROUND);
		}

		BlockPos hi() {
			return bb.max.offset(AROUND, ABOVE, AROUND);
		}

		int volume() {
			return (hi().getX() - lo().getX() + 1) * (hi().getY() - lo().getY() + 1) * (hi().getZ() - lo().getZ() + 1);
		}

		boolean inBox(BlockPos p) {
			return p.getX() >= bb.min.getX() && p.getX() <= bb.max.getX() && p.getY() >= bb.min.getY() && p.getY() <= bb.max.getY()
					&& p.getZ() >= bb.min.getZ() && p.getZ() <= bb.max.getZ();
		}

		/* null when no block outside the box changed, else the count and the first change */
		String changesOutsideBox(BlockState[] before) {
			int i = 0;
			int count = 0;
			String first = null;
			for (BlockPos p : BlockPos.betweenClosed(lo(), hi())) {
				BlockState now = level.getBlockState(p);
				if (!inBox(p) && now != before[i]) {
					count++;
					if (first == null) {
						first = p.immutable() + " " + before[i].getBlock() + " -> " + now.getBlock();
					}
				}
				i++;
			}
			return count == 0 ? null : count + " blocks outside the box changed, first " + first;
		}

		boolean built() {
			return level.getBlockState(bb.min).is(Blocks.STONE_BRICKS) && level.getBlockState(bb.max).is(Blocks.LAPIS_BLOCK);
		}
	}

	private static Site site(GameTestHelper helper, StructureTemplate template, int index) {
		ServerLevel level = helper.getLevel();
		BlockPos far = helper.absolutePos(BlockPos.ZERO).offset(9300, 0, -9300 - index * 96);
		for (int cx = (far.getX() - 32) >> 4; cx <= (far.getX() + 32) >> 4; cx++) {
			for (int cz = (far.getZ() - 32) >> 4; cz <= (far.getZ() + 32) >> 4; cz++) {
				level.getChunk(cx, cz);
			}
		}
		int ground = 70;
		Direction face = Direction.SOUTH;
		StructureBB probe = new StructureBB(far, face, template.getSize(), template.getOffset());
		BlockPos key = far.offset(0, ground + 1 - probe.min.getY(), 0);
		StructureBB bb = new StructureBB(key, face, template.getSize(), template.getOffset());
		int flat = WorldStructureGenerator.getTargetY(level, far.getX(), far.getZ(), false);
		fill(level, bb.min.getX() - 20, bb.max.getX() + 20, bb.min.getZ() - 20, bb.max.getZ() + 20, flat + 1, ground, Blocks.DIRT.defaultBlockState());
		//the bank: 12 over the top on the north half, the footprint's first two rows and 8 out
		fill(level, bb.min.getX() - 8, bb.max.getX() + 8, bb.min.getZ() - 8, bb.min.getZ() + 1, ground + 1, bb.max.getY() + 12, Blocks.DIRT.defaultBlockState());
		//the dip: 14 deep under the south-east corner and 3 out
		fill(level, bb.max.getX() - 1, bb.max.getX() + 3, bb.max.getZ() - 1, bb.max.getZ() + 3, ground - 13, ground, Blocks.AIR.defaultBlockState());
		//an uneven ring: a 3-high hump on the west ring
		fill(level, bb.min.getX() - 3, bb.min.getX() - 1, bb.min.getZ() + 2, bb.max.getZ(), ground + 1, ground + 3, Blocks.DIRT.defaultBlockState());
		return new Site(level, key, face, bb);
	}

	private static void fill(ServerLevel level, int minX, int maxX, int minZ, int maxZ, int fromY, int toY, BlockState state) {
		for (BlockPos p : BlockPos.betweenClosed(minX, fromY, minZ, maxX, toY, maxZ)) {
			level.setBlock(p, state, 2);
		}
	}

	private static FakePlayer creative(GameTestHelper helper, String name) {
		FakePlayer player = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), name));
		player.setGameMode(GameType.CREATIVE);
		return player;
	}

	/* a builder item holding the template name and locked to the build key (as shift-use on a block does) */
	private static ItemStack builderItem(ItemStructureBuilder item, String template, Site s) {
		ItemStack stack = new ItemStack(item);
		ItemStructureSettings settings = ItemStructureSettings.getSettingsFor(stack);
		settings.setName(template);
		ItemStructureSettings.setSettingsFor(stack, settings);
		ItemTools.setTagInfo(stack, "lockPos", LongTag.valueOf(s.key().asLong()));
		ItemTools.setTagInfo(stack, "lockFacing", ByteTag.valueOf((byte) s.face().get2DDataValue()));
		return stack;
	}

	/* waits until the hut is built and the placement queue is empty, then checks */
	private static void whenBuilt(GameTestHelper helper, Site s, String name, Consumer<Site> then) {
		helper.succeedWhen(() -> {
			if (!s.built() || !StructurePlacementQueue.INSTANCE.isIdle()) {
				throw new net.minecraft.gametest.framework.GameTestAssertException("the hut is not built yet");
			}
			StructureTemplateManager.removeTemplate(name);
			then.accept(s);
		});
	}

	private static void keysOn(GameTestHelper helper) {
		check(helper, AWStructureStatics.structureMinBlendBorder && AWStructureStatics.structureMaxOverhead > 0 && AWStructureStatics.structureMaxUnderfillDepth > 0,
				"the world-gen blend, overhead and underfill keys are not all on");
	}

	/* 1: /awstructure build (CommandStructure build -> StructurePlacementQueue.build of a plain StructureBuilder) */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "player_build_routes", timeoutTicks = 400)
	public static void commandBuildChangesOnlyTheBox(GameTestHelper helper) {
		keysOn(helper);
		String name = "gametest_route_command";
		StructureTemplate template = hut(helper, name);
		StructureTemplateManager.addTemplate(template);
		Site s = site(helper, template, 0);
		BlockState[] before = s.snapshot();
		ServerLevel level = helper.getLevel();
		level.getServer().getCommands().performPrefixedCommand(level.getServer().createCommandSourceStack().withLevel(level).withSuppressedOutput(),
				"awstructure build " + name + " " + s.key().getX() + " " + s.key().getY() + " " + s.key().getZ() + " south");
		whenBuilt(helper, s, name, site -> {
			String changed = site.changesOutsideBox(before);
			if (changed != null) {
				helper.fail("the command build changed terrain outside the template box: " + changed);
			}
		});
	}

	/* 2: the creative structure builder item (ItemStructureBuilder.onKeyAction -> buildStructure -> StructurePlacementQueue.build) */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "player_build_routes", timeoutTicks = 400)
	public static void builderItemChangesOnlyTheBox(GameTestHelper helper) {
		keysOn(helper);
		String name = "gametest_route_item";
		StructureTemplate template = hut(helper, name);
		StructureTemplateManager.addTemplate(template);
		Site s = site(helper, template, 1);
		BlockState[] before = s.snapshot();
		FakePlayer player = creative(helper, "aw_route_item");
		AWStructureItems.STRUCTURE_BUILDER.get().onKeyAction(player, builderItem(AWStructureItems.STRUCTURE_BUILDER.get(), name, s), null);
		whenBuilt(helper, s, name, site -> {
			String changed = site.changesOutsideBox(before);
			if (changed != null) {
				helper.fail("the builder item changed terrain outside the template box: " + changed);
			}
		});
	}

	/* 3: the survival builder block's builder (StructureBuilderTicked.tick: the clear pass, then every build pass, to the end) */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "player_build_routes")
	public static void survivalBuilderChangesOnlyTheBox(GameTestHelper helper) {
		keysOn(helper);
		StructureTemplate template = hut(helper, "gametest_route_ticked");
		Site s = site(helper, template, 2);
		BlockState[] before = s.snapshot();
		StructureBuilderTicked builder = new StructureBuilderTicked(helper.getLevel(), template, s.face(), s.key());
		check(helper, builder.getBoundingBox().min.equals(s.bb().min) && builder.getBoundingBox().max.equals(s.bb().max), "the ticked builder's box is not the site's box");
		for (int i = 0; i < 100000 && !builder.isFinished(); i++) {
			builder.tick();
		}
		check(helper, builder.isFinished() && builder.hasClearedArea(), "the ticked builder did not finish");
		check(helper, s.built(), "the hut was not built");
		String changed = s.changesOutsideBox(before);
		check(helper, changed == null, "the survival builder changed terrain outside the template box: " + changed);
		helper.succeed();
	}

	/*
	 * 4: the creative world-gen builder item (ItemStructureBuilderWorldGen.buildStructure: validator preGeneration, the
	 * build, postGeneration) builds on a site world generation refuses, with the old preparation: the box clear empties
	 * every footprint column up to the bank's top, and the bank beyond the template border is left standing as a wall
	 * where the slope cut would have stepped it down. The old border smoothing picks blocks at random, so two builds of
	 * one site are not compared block for block.
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "player_build_routes", timeoutTicks = 400)
	public static void worldGenBuilderItemKeepsTheOldPreparation(GameTestHelper helper) {
		keysOn(helper);
		String name = "gametest_route_worldgen_item";
		StructureTemplate template = hut(helper, name);
		StructureTemplateManager.addTemplate(template);
		Site s = site(helper, template, 3);
		StructureBB bb = s.bb();
		ServerLevel level = helper.getLevel();
		check(helper, !template.getValidationSettings().validatePlacement(level, s.key().getX(), s.key().getY(), s.key().getZ(), s.face(), template, bb),
				"world generation would place the hut on this site: the test site does not exercise the world-gen limits");
		int bankTop = bb.max.getY() + 12;
		int border = template.getValidationSettings().getBorderSize();
		//the slope cut keeps ring d only up to bb.max.y + 3 + d: rings border + 1 and border + 2 (inside its 5 rings at the default keys) lie under the bank top
		for (int d = border + 1; d <= border + 2; d++) {
			check(helper, bb.max.getY() + 3 + d < bankTop, "ring " + d + " would not be cut below the bank top");
			for (int x = bb.min.getX(); x <= bb.max.getX(); x++) {
				check(helper, level.getBlockState(new BlockPos(x, bankTop, bb.min.getZ() - d)).is(Blocks.DIRT), "the bank is not in place at ring " + d);
			}
		}
		FakePlayer player = creative(helper, "aw_route_worldgen_item");
		ItemStructureBuilder item = AWStructureItems.STRUCTURE_BUILDER_WORLD_GEN.get();
		item.onKeyAction(player, builderItem(item, name, s), null);
		whenBuilt(helper, s, name, site -> {
			//(b) the old box clear: every footprint column is air from above the template's top to the bank's top
			for (int x = bb.min.getX(); x <= bb.max.getX(); x++) {
				for (int z = bb.min.getZ(); z <= bb.max.getZ(); z++) {
					for (int y = bb.max.getY() + 1; y <= bankTop; y++) {
						BlockPos p = new BlockPos(x, y, z);
						if (!level.getBlockState(p).isAir()) {
							helper.fail("the box clear left " + level.getBlockState(p).getBlock() + " over the footprint at " + p);
						}
					}
				}
			}
			//(c) no slope cut: north of the footprint, outside the template border, the bank still stands to its top
			for (int d = border + 1; d <= border + 2; d++) {
				for (int x = bb.min.getX(); x <= bb.max.getX(); x++) {
					for (int y = bb.max.getY() + 4 + d; y <= bankTop; y++) {
						BlockPos p = new BlockPos(x, y, bb.min.getZ() - d);
						if (!level.getBlockState(p).is(Blocks.DIRT)) {
							helper.fail("the bank was cut at ring " + d + ": " + level.getBlockState(p).getBlock() + " at " + p + " (the slope cut ran)");
						}
					}
				}
			}
		});
	}
}
