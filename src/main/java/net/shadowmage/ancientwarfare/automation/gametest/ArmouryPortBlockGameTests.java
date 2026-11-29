package net.shadowmage.ancientwarfare.automation.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.automation.init.AWAutomationBlocks;
import net.shadowmage.ancientwarfare.automation.tile.warehouse2.PortSettings;
import net.shadowmage.ancientwarfare.automation.tile.warehouse2.TileWarehousePort;

import java.util.UUID;

/*
 * The armoury's and the warehouse port's blocks: the armoury faces the player who places it; the port shows its mode
 * (In / Out / Both) and follows its setting; both load from a save made before the blocks had these properties.
 * Properties are looked up by name, so a block without one fails the check instead of the build.
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class ArmouryPortBlockGameTests {
	private static final String TEMPLATE = "automation_empty";

	private static void check(GameTestHelper helper, boolean condition, String message) {
		if (!condition) {
			helper.fail(message);
		}
	}

	private static String value(BlockState state, String property) {
		Property<?> p = state.getBlock().getStateDefinition().getProperty(property);
		return p == null ? null : state.getValue(p).toString().toLowerCase(java.util.Locale.ROOT);
	}

	/* a block state as an older save holds it: the block's name and no properties */
	private static BlockState oldState(GameTestHelper helper, String name) {
		CompoundTag tag = new CompoundTag();
		tag.putString("Name", AncientWarfare.MOD_ID + ":" + name);
		return NbtUtils.readBlockState(helper.getLevel().holderLookup(Registries.BLOCK), tag);
	}

	private static ServerPlayer placer(GameTestHelper helper, float yaw) {
		ServerPlayer player = net.neoforged.neoforge.common.util.FakePlayerFactory.get(helper.getLevel(),
				new com.mojang.authlib.GameProfile(UUID.nameUUIDFromBytes("aw_blockplacer".getBytes(java.nio.charset.StandardCharsets.UTF_8)), "aw_blockplacer"));
		Vec3 at = Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(7, 2, 7)));
		player.moveTo(at.x, at.y, at.z, yaw, 0);
		return player;
	}

	/* 1: the armoury placed from its item faces the player who placed it, in each of the four directions */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 100)
	public static void armouryFacesThePlacer(GameTestHelper helper) {
		for (int x = 0; x < 16; x++) {
			for (int z = 0; z < 16; z++) {
				helper.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
			}
		}
		float[] yaws = {0F, 90F, 180F, 270F};
		for (int i = 0; i < yaws.length; i++) {
			ServerPlayer player = placer(helper, yaws[i]);
			Direction looks = player.getDirection();
			BlockPos floor = helper.absolutePos(new BlockPos(2 + i * 3, 1, 3));
			ItemStack stack = new ItemStack(AWAutomationBlocks.ARMOURY_ITEM.get());
			player.setItemInHand(InteractionHand.MAIN_HAND, stack);
			stack.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(floor).add(0, 0.5, 0), Direction.UP, floor, false)));
			BlockState placed = helper.getLevel().getBlockState(floor.above());
			check(helper, placed.is(AWAutomationBlocks.ARMOURY.get()), "an armoury was placed for yaw " + yaws[i] + ": " + placed);
			String facing = value(placed, "facing");
			check(helper, looks.getOpposite().getSerializedName().equals(facing), "the front faces the placer looking " + looks + ": facing " + facing);
		}
		helper.succeed();
	}

	/* 2: an armoury from an older save (no facing in the block state) loads facing north, with its block entity */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 100)
	public static void armouryFromAnOlderSaveLoads(GameTestHelper helper) {
		BlockState old = oldState(helper, "armoury");
		check(helper, old.is(AWAutomationBlocks.ARMOURY.get()), "the old state is an armoury: " + old);
		check(helper, "north".equals(value(old, "facing")), "an old armoury faces north: " + value(old, "facing"));
		BlockPos pos = new BlockPos(4, 2, 4);
		helper.setBlock(pos, old);
		BlockEntity tile = helper.getLevel().getBlockEntity(helper.absolutePos(pos));
		check(helper, tile instanceof net.shadowmage.ancientwarfare.automation.armoury.TileArmoury, "the armoury's block entity is there: " + tile);
		CompoundTag saved = tile.saveWithFullMetadata(helper.getLevel().registryAccess());
		tile.loadWithComponents(saved, helper.getLevel().registryAccess());
		helper.runAfterDelay(5, () -> {
			check(helper, "north".equals(value(helper.getBlockState(pos), "facing")), "still facing north after ticks");
			helper.succeed();
		});
	}

	/* 3: a port from an older save (no mode in the block state) shows its saved mode after its first tick */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 100)
	public static void portFromAnOlderSaveShowsItsMode(GameTestHelper helper) {
		BlockState old = oldState(helper, "warehouse_port");
		check(helper, old.is(AWAutomationBlocks.WAREHOUSE_PORT.get()), "the old state is a port: " + old);
		BlockPos pos = new BlockPos(4, 2, 4);
		helper.setBlock(pos, old);
		TileWarehousePort port = helper.getBlockEntity(pos);
		//its saved data: an In port (the block's default is "out", as a new port's)
		port.getSettings().mode = PortSettings.Mode.IN;
		CompoundTag saved = port.saveWithFullMetadata(helper.getLevel().registryAccess());
		port.getSettings().mode = PortSettings.Mode.OUT;
		port.loadWithComponents(saved, helper.getLevel().registryAccess());
		check(helper, port.getSettings().mode == PortSettings.Mode.IN, "the saved mode loaded");
		helper.runAfterDelay(5, () -> {
			check(helper, "in".equals(value(helper.getBlockState(pos), "mode")), "the block shows the saved mode: " + value(helper.getBlockState(pos), "mode"));
			check(helper, port.getSettings().mode == PortSettings.Mode.IN, "the setting stayed In");
			helper.succeed();
		});
	}

	/* 4: the block follows the port's setting when it changes; a new port shows Out; a port placed with a mode in its state takes that mode */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 100)
	public static void portBlockFollowsItsMode(GameTestHelper helper) {
		BlockPos pos = new BlockPos(4, 2, 4);
		helper.setBlock(pos, AWAutomationBlocks.WAREHOUSE_PORT.get());
		check(helper, "out".equals(value(helper.getBlockState(pos), "mode")), "a new port shows Out: " + value(helper.getBlockState(pos), "mode"));
		BlockPos placed = new BlockPos(6, 2, 4);
		BlockState out = helper.getLevel().getBlockState(helper.absolutePos(pos));
		Property<?> mode = out.getBlock().getStateDefinition().getProperty("mode");
		if (mode != null) {
			helper.setBlock(placed, withValue(out, mode, "in"));
		}
		helper.runAfterDelay(3, () -> {
			TileWarehousePort port = helper.getBlockEntity(pos);
			port.getSettings().mode = PortSettings.Mode.BOTH;
			port.onSettingsChanged();
			check(helper, "both".equals(value(helper.getBlockState(pos), "mode")), "the block shows Both: " + value(helper.getBlockState(pos), "mode"));
			port.getSettings().mode = PortSettings.Mode.OUT;
			port.onSettingsChanged();
			check(helper, "out".equals(value(helper.getBlockState(pos), "mode")), "the block shows Out: " + value(helper.getBlockState(pos), "mode"));
			TileWarehousePort other = helper.getBlockEntity(placed);
			check(helper, mode != null && other.getSettings().mode == PortSettings.Mode.IN, "a port placed as In took In: " + other.getSettings().mode);
			helper.succeed();
		});
	}

	private static <T extends Comparable<T>> BlockState withValue(BlockState state, Property<T> property, String name) {
		return property.getValue(name).map(v -> state.setValue(property, v)).orElse(state);
	}
}
