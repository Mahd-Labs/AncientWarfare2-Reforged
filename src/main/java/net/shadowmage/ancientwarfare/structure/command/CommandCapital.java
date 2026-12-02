package net.shadowmage.ancientwarfare.structure.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.shadowmage.ancientwarfare.npc.init.AWNPCBlocks;
import net.shadowmage.ancientwarfare.structure.gamedata.StructureEntry;
import net.shadowmage.ancientwarfare.structure.town.CapitalHallPlacer;
import net.shadowmage.ancientwarfare.structure.util.CapitalClaim;

import java.util.Optional;

/*
 * Operator command (permission level 2): "/awcapital place" sets the capital hall on the cell above the block the
 * operator looks at (within 20 blocks), for the capital town that holds that cell. A town that already has a hall gets
 * it moved: the old block is removed (its food drops) and the new one keeps the town's owner. The claim stays.
 */
public class CommandCapital {
	public static final double REACH = 20;

	public String getName() {
		return "awcapital";
	}

	public void register(CommandDispatcher<CommandSourceStack> dispatcher) {
		dispatcher.register(Commands.literal(getName()).requires(CommandCapital::allowed)
				.then(Commands.literal("place").executes(context -> place(context.getSource()))));
	}

	public static boolean allowed(CommandSourceStack source) {
		return source.hasPermission(2);
	}

	private int place(CommandSourceStack source) throws CommandSyntaxException {
		ServerPlayer player = source.getPlayerOrException();
		HitResult hit = player.pick(REACH, 0, false);
		if (!(hit instanceof BlockHitResult block) || hit.getType() != HitResult.Type.BLOCK) {
			source.sendFailure(Component.translatable("guistrings.capital.cmd.no_spot"));
			return 0;
		}
		Outcome o = placeAt(source.getLevel(), block.getBlockPos().above());
		if (o.ok()) {
			source.sendSuccess(o::line, true);
			return 1;
		}
		source.sendFailure(o.line());
		return 0;
	}

	public record Outcome(boolean ok, Component line) {}

	/* the hall of the capital town holding cell, placed (or moved) to cell */
	public static Outcome placeAt(Level level, BlockPos cell) {
		Optional<StructureEntry> found = CapitalClaim.capitalEntryAt(level, cell);
		if (found.isEmpty()) {
			return new Outcome(false, Component.translatable("guistrings.capital.cmd.not_capital"));
		}
		if (!CapitalHallPlacer.isFree(level, cell)) {
			return new Outcome(false, Component.translatable("guistrings.capital.cmd.no_spot"));
		}
		StructureEntry entry = found.get();
		BlockPos old = entry.getCapitalHallPos();
		boolean moved = false;
		//the old hall's chunk is loaded for the check (an operator's command): no hall is left behind in an unloaded chunk
		if (old != null && level.getChunkAt(old).getBlockState(old).is(AWNPCBlocks.CAPITAL_HALL.get())) {
			level.setBlock(old, Blocks.AIR.defaultBlockState(), 3); //the hall's food drops
			moved = true;
		}
		CapitalHallPlacer.putHall(level, entry, cell);
		Component town = Component.translatable("guistrings.capital.town." + entry.getName());
		String at = cell.getX() + " " + cell.getY() + " " + cell.getZ();
		return new Outcome(true, Component.translatable(moved ? "guistrings.capital.cmd.moved" : "guistrings.capital.cmd.placed", town, at));
	}
}
