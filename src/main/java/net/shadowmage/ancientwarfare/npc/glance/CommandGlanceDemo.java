package net.shadowmage.ancientwarfare.npc.glance;

import com.mojang.brigadier.CommandDispatcher;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.shadowmage.ancientwarfare.automation.init.AWAutomationBlocks;
import net.shadowmage.ancientwarfare.automation.tile.worksite.TileWorksiteBase;
import net.shadowmage.ancientwarfare.npc.entity.NpcBase;
import net.shadowmage.ancientwarfare.npc.entity.NpcWorker;
import net.shadowmage.ancientwarfare.npc.init.AWNPCEntities;

/*
 * UI prototype (ui-explore), for pictures on the accelerated display: "/awglance demo" puts an owned farmer 3 blocks in
 * front of the player and a crop farm (assigned to it) beside it, and turns the player to look at the farmer;
 * "/awglance look npc|site|sky" turns the player to the farmer, the farm or the sky; "/awglance batondemo [empty]" sets
 * up the X command screen pictures (see batonDemo). Permission level 2. With -Daw.glance.keep=true
 * the panel stays up. Not for a release.
 */
public final class CommandGlanceDemo {
	private static NpcWorker demoNpc;
	private static BlockPos demoSite;

	private CommandGlanceDemo() {}

	public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
		dispatcher.register(Commands.literal("awglance").requires(source -> source.hasPermission(2))
				.then(Commands.literal("demo").executes(context -> demo(context.getSource().getPlayerOrException())))
				.then(Commands.literal("batondemo").executes(context -> batonDemo(context.getSource().getPlayerOrException(), true))
						.then(Commands.literal("empty").executes(context -> batonDemo(context.getSource().getPlayerOrException(), false))))
				.then(Commands.literal("look").then(Commands.literal("npc").executes(context -> look(context.getSource().getPlayerOrException(), true)))
						.then(Commands.literal("site").executes(context -> look(context.getSource().getPlayerOrException(), false)))
						.then(Commands.literal("sky").executes(context -> lookSky(context.getSource().getPlayerOrException())))));
	}

	private static int demo(ServerPlayer player) {
		ServerLevel level = player.serverLevel();
		Vec3 ahead = player.getLookAngle().multiply(1, 0, 1).normalize();
		BlockPos base = BlockPos.containing(player.position().add(ahead.scale(3)));
		demoSite = base.offset((int) Math.round(-ahead.z * 3), 0, (int) Math.round(ahead.x * 3));
		level.setBlockAndUpdate(demoSite, AWAutomationBlocks.CROP_FARM.get().defaultBlockState());
		if (level.getBlockEntity(demoSite) instanceof TileWorksiteBase site) {
			site.setOwner(player);
		}
		NpcBase npc = AWNPCEntities.createNpc(level, "worker", "", "");
		if (npc instanceof NpcWorker worker) {
			worker.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_HOE));
			worker.setOwner(player);
			worker.setCustomName(Component.literal("Hilda"));
			worker.setFoodRemaining(worker.getUpkeepAmount() * 2 / 3);
			worker.moveTo(base.getX() + 0.5, base.getY(), base.getZ() + 0.5, 0, 0);
			worker.setHomeAreaAtCurrentPosition();
			worker.setNoAi(true); //stands still for the picture
			level.addFreshEntity(worker);
			if (level.getBlockEntity(demoSite) instanceof TileWorksiteBase site) {
				worker.assignWorksite(demoSite, site);
			}
			demoNpc = worker;
		}
		return look(player, true);
	}

	/*
	 * the X command screen's pictures: a crop farm 6 blocks ahead, four NPCs beside the player (two farmers, a
	 * lumberjack, a soldier), and a baton in the main hand with all four selected (none with "empty"); the player looks
	 * at the farm.
	 */
	private static int batonDemo(ServerPlayer player, boolean select) {
		ServerLevel level = player.serverLevel();
		Vec3 ahead = player.getLookAngle().multiply(1, 0, 1).normalize();
		BlockPos feet = player.blockPosition();
		demoSite = BlockPos.containing(player.position().add(ahead.scale(6)));
		level.setBlockAndUpdate(demoSite, AWAutomationBlocks.CROP_FARM.get().defaultBlockState());
		if (level.getBlockEntity(demoSite) instanceof TileWorksiteBase site) {
			site.setOwner(player);
		}
		java.util.List<NpcBase> npcs = new java.util.ArrayList<>();
		String[][] who = {{"worker", "Hilda"}, {"worker", "Bram"}, {"worker", "Ulf"}, {"combat", "Gerd"}};
		net.minecraft.world.item.Item[] tools = {Items.IRON_HOE, Items.IRON_HOE, Items.IRON_AXE, Items.IRON_SWORD};
		for (int i = 0; i < who.length; i++) {
			NpcBase npc = AWNPCEntities.createNpc(level, who[i][0], "", "");
			if (npc == null) {
				continue;
			}
			npc.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(tools[i]));
			npc.setOwner(player);
			npc.setCustomName(Component.literal(who[i][1]));
			//behind the player, so they do not stand in the view of the farm
			npc.moveTo(feet.getX() + 0.5 - ahead.x * 3 + (i - 1.5) * 1.2 * -ahead.z, feet.getY(), feet.getZ() + 0.5 - ahead.z * 3 + (i - 1.5) * 1.2 * ahead.x, 0, 0);
			npc.setHomeAreaAtCurrentPosition();
			npc.setNoAi(true);
			level.addFreshEntity(npc);
			npcs.add(npc);
		}
		ItemStack baton = new ItemStack(net.shadowmage.ancientwarfare.npc.init.AWNPCItems.IRON_COMMAND_BATON.get());
		if (select) {
			net.shadowmage.ancientwarfare.npc.item.ItemCommandBaton.selectForDemo(baton, npcs);
		}
		net.shadowmage.ancientwarfare.npc.item.ItemCommandBaton.setNewBatonMode(baton); //as if crafted
		player.setItemSlot(EquipmentSlot.MAINHAND, baton);
		return look(player, false);
	}

	private static int lookSky(ServerPlayer player) {
		player.connection.teleport(player.getX(), player.getY(), player.getZ(), player.getYRot(), -80F);
		return 1;
	}

	private static int look(ServerPlayer player, boolean npc) {
		Vec3 at = npc && demoNpc != null ? demoNpc.getEyePosition().subtract(0, 0.4, 0) : demoSite != null ? Vec3.atCenterOf(demoSite) : null;
		if (at == null) {
			return 0;
		}
		player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, at);
		player.connection.teleport(player.getX(), player.getY(), player.getZ(), player.getYRot(), player.getXRot());
		return 1;
	}
}
