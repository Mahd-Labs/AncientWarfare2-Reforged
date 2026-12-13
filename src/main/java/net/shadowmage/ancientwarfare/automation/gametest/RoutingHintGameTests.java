package net.shadowmage.ancientwarfare.automation.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.automation.block.BlockWarehousePort;
import net.shadowmage.ancientwarfare.automation.init.AWAutomationBlocks;
import net.shadowmage.ancientwarfare.automation.tile.warehouse2.PortSettings;
import net.shadowmage.ancientwarfare.npc.orders.RoutingOrder;

import java.util.Objects;

/*
 * The routing order screen's courier hint (RoutingOrder.courierHintKey): an Out only port where the point puts items
 * in, and a face with no item slots, get a hint. A chest, a port set to In, a worksite and a mailbox (face settings not
 * synced to the client) get none.
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class RoutingHintGameTests {
	private static final String TEMPLATE = "automation_empty";
	private static final String PORT_OUT = "guistrings.npc.ro.s.port_out";
	private static final String NO_SLOTS = "guistrings.npc.ro.s.no_slots";

	private static void check(GameTestHelper helper, boolean condition, String message) {
		if (!condition) {
			helper.fail(message);
		}
	}

	/* the hint for a point at rel on the given face; withdraw switches the point to a type that takes items out */
	private static String hint(GameTestHelper helper, BlockPos rel, Direction face, boolean withdraw) {
		RoutingOrder order = new RoutingOrder();
		order.addRoutePoint(face, helper.absolutePos(rel));
		if (withdraw) {
			order.changeRouteType(0, false); //FILL_TARGET_TO -> FILL_COURIER_TO
		}
		return RoutingOrder.courierHintKey(helper.getLevel(), order.get(0));
	}

	@GameTest(template = TEMPLATE, timeoutTicks = 40)
	public static void courierHintsMatchWhatACourierCanDo(GameTestHelper helper) {
		BlockPos chest = new BlockPos(1, 2, 1);
		BlockPos stone = new BlockPos(3, 2, 1);
		BlockPos portOut = new BlockPos(5, 2, 1);
		BlockPos portIn = new BlockPos(7, 2, 1);
		BlockPos farm = new BlockPos(3, 2, 5);
		helper.setBlock(chest, Blocks.CHEST);
		helper.setBlock(stone, Blocks.STONE);
		helper.setBlock(portOut, AWAutomationBlocks.WAREHOUSE_PORT.get().defaultBlockState().setValue(BlockWarehousePort.MODE, PortSettings.Mode.OUT));
		helper.setBlock(portIn, AWAutomationBlocks.WAREHOUSE_PORT.get().defaultBlockState().setValue(BlockWarehousePort.MODE, PortSettings.Mode.IN));
		helper.setBlock(farm, AWAutomationBlocks.CROP_FARM.get());

		check(helper, RoutingOrder.putsItemsIn(RoutingOrder.RouteType.FILL_TARGET_TO) && !RoutingOrder.putsItemsIn(RoutingOrder.RouteType.FILL_COURIER_TO), "setup: route types");
		String h;
		check(helper, (h = hint(helper, chest, Direction.UP, false)) == null, "chest: " + h);
		check(helper, NO_SLOTS.equals(h = hint(helper, stone, Direction.UP, false)), "stone: " + h);
		check(helper, PORT_OUT.equals(h = hint(helper, portOut, Direction.UP, false)), "Out only port, putting in: " + h);
		check(helper, !PORT_OUT.equals(h = hint(helper, portOut, Direction.UP, true)), "Out only port, taking out: " + h);
		check(helper, (h = hint(helper, portIn, Direction.UP, false)) == null, "port set to In: " + h);
		check(helper, (h = hint(helper, farm, Direction.DOWN, false)) == null, "worksite bottom face: " + h);
		check(helper, (h = hint(helper, farm, Direction.DOWN, true)) == null, "worksite bottom face, taking out: " + h);
		check(helper, Objects.equals(hint(helper, new BlockPos(9, 2, 1), Direction.UP, false), NO_SLOTS), "air: no slots");
		//a mailbox keeps its send and receive sides on the server only (a new one: send up, receive down, the other faces
		//none). A client tile cannot know sides set on its screen, so a mailbox gets no face hint on any face, with or
		//without a handler there. The same for a worksite's remapped faces.
		BlockPos mailbox = new BlockPos(5, 2, 5);
		helper.setBlock(mailbox, AWAutomationBlocks.MAILBOX.get());
		net.minecraft.world.level.block.entity.BlockEntity box = helper.getLevel().getBlockEntity(helper.absolutePos(mailbox));
		check(helper, net.shadowmage.ancientwarfare.core.util.InventoryTools.getItemHandlerFrom(box, Direction.UP).isPresent()
				&& net.shadowmage.ancientwarfare.core.util.InventoryTools.getItemHandlerFrom(box, Direction.NORTH).isEmpty(), "setup: a new mailbox has a handler up and none north");
		for (Direction face : Direction.values()) {
			check(helper, (h = hint(helper, mailbox, face, false)) == null, "mailbox " + face + ": " + h);
		}
		//the crop farm faces north, so east is its LEFT face, which reaches no inventory: the server has no handler there
		net.minecraft.world.level.block.entity.BlockEntity farmTile = helper.getLevel().getBlockEntity(helper.absolutePos(farm));
		check(helper, net.shadowmage.ancientwarfare.core.util.InventoryTools.getItemHandlerFrom(farmTile, Direction.EAST).isEmpty(), "setup: the crop farm has no handler east");
		check(helper, (h = hint(helper, farm, Direction.EAST, false)) == null, "worksite side face: " + h);
		helper.succeed();
	}
}
