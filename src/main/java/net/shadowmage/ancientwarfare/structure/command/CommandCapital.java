package net.shadowmage.ancientwarfare.structure.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.shadowmage.ancientwarfare.npc.init.AWNPCBlocks;
import net.shadowmage.ancientwarfare.structure.config.AWStructureStatics;
import net.shadowmage.ancientwarfare.structure.gamedata.StructureEntry;
import net.shadowmage.ancientwarfare.structure.town.CapitalHallPlacer;
import net.shadowmage.ancientwarfare.structure.town.CapitalTable;
import net.shadowmage.ancientwarfare.structure.town.capital.CapitalPlanner;
import net.shadowmage.ancientwarfare.structure.town.capital.CapitalRegionsData;
import net.shadowmage.ancientwarfare.structure.util.CapitalClaim;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/*
 * Operator command (permission level 2): "/awcapital place" sets the capital hall on the cell above the block the
 * operator looks at (within 20 blocks), for the capital town that holds that cell. A town that already has a hall gets
 * it moved: the old block is removed (its food drops) and the new one keeps the town's owner. The claim stays.
 * "/awcapital locate [faction]" answers from the saved region capital plans only: it never starts a plan, loads a chunk
 * or generates terrain. Without a faction it lists the plan of the caller's super-region (all five factions). With one
 * it names that faction's nearest capital in the plans of the caller's super-region and its eight neighbours. It works
 * from the console (the position is then the world spawn). The plans belong to the overworld: from another dimension
 * the command is refused with a line saying so.
 */
public class CommandCapital {
	public static final double REACH = 20;

	public String getName() {
		return "awcapital";
	}

	public void register(CommandDispatcher<CommandSourceStack> dispatcher) {
		dispatcher.register(Commands.literal(getName()).requires(CommandCapital::allowed)
				.then(Commands.literal("place").executes(context -> place(context.getSource())))
				.then(Commands.literal("locate").executes(context -> send(context.getSource(), locate(context.getSource(), null)))
						.then(Commands.argument("faction", StringArgumentType.word())
								.suggests((context, builder) -> SharedSuggestionProvider.suggest(factionNames(), builder))
								.executes(context -> send(context.getSource(), locate(context.getSource(), StringArgumentType.getString(context, "faction")))))));
	}

	private static List<String> factionNames() {
		return CapitalTable.ROWS.stream().map(CapitalTable.Row::faction).toList();
	}

	private static int send(CommandSourceStack source, Locate answer) {
		for (Component line : answer.lines()) {
			if (answer.ok()) {
				source.sendSuccess(() -> line, false);
			} else {
				source.sendFailure(line);
			}
		}
		return answer.ok() ? answer.lines().size() : 0;
	}

	/* the answer of /awcapital locate: its lines, ok false for an unknown faction or the feature off */
	public record Locate(boolean ok, List<Component> lines) {}

	private static final String LOCATE = "guistrings.capital.cmd.locate.";

	/* /awcapital locate for a command source: refused outside the overworld (the plans and their positions are the overworld's) */
	public static Locate locate(CommandSourceStack source, String faction) {
		if (source.getLevel().dimension() != Level.OVERWORLD) {
			return new Locate(false, List.of(Component.translatable(LOCATE + "overworld_only")));
		}
		return locate(source.getServer().overworld(), source.getPosition(), faction);
	}

	/* /awcapital locate from pos (block coordinates of the overworld); faction null lists the caller's super-region */
	public static Locate locate(ServerLevel overworld, Vec3 pos, String faction) {
		if (!AWStructureStatics.capitalRegionsEnabled || !AWStructureStatics.enableTownGeneration) {
			return new Locate(false, List.of(Component.translatable(LOCATE + "off")));
		}
		if (faction != null && !factionNames().contains(faction)) {
			return new Locate(false, List.of(Component.translatable(LOCATE + "unknown_faction", faction, String.join(", ", factionNames()))));
		}
		CapitalRegionsData data = CapitalRegionsData.get(overworld);
		int regionChunks = data.savedRegionChunks() > 0 ? data.savedRegionChunks() : AWStructureStatics.capitalRegionSize; //read only, nothing saved
		int sx = CapitalPlanner.superRegionOf(Math.floorDiv((int) Math.floor(pos.x), 16), regionChunks);
		int sz = CapitalPlanner.superRegionOf(Math.floorDiv((int) Math.floor(pos.z), 16), regionChunks);
		CapitalPlanner.Plan own = data.plan(sx, sz);
		if (faction == null) {
			if (own == null) {
				return new Locate(true, List.of(Component.translatable(LOCATE + "no_plan", sx, sz)));
			}
			List<Component> lines = new ArrayList<>();
			lines.add(Component.translatable(LOCATE + "header", sx, sz));
			for (String name : factionNames()) {
				CapitalPlanner.Entry e = own.of(name);
				lines.add(e == null ? Component.translatable(LOCATE + "none", factionName(name), Component.translatable(LOCATE + "state.failed")) : line(e, pos));
			}
			return new Locate(true, lines);
		}
		CapitalPlanner.Entry nearest = null;
		double best = Double.MAX_VALUE;
		for (int dx = -1; dx <= 1; dx++) {
			for (int dz = -1; dz <= 1; dz++) {
				CapitalPlanner.Plan plan = data.plan(sx + dx, sz + dz);
				CapitalPlanner.Entry e = plan == null ? null : plan.of(faction);
				if (e != null && hasPosition(e.state()) && distance(e, pos) < best) {
					best = distance(e, pos);
					nearest = e;
				}
			}
		}
		if (nearest != null) {
			return new Locate(true, List.of(line(nearest, pos)));
		}
		if (own == null) {
			return new Locate(true, List.of(Component.translatable(LOCATE + "no_plan", sx, sz)));
		}
		CapitalPlanner.Entry e = own.of(faction);
		String state = e == null ? "failed" : e.state().name().toLowerCase(java.util.Locale.ROOT);
		return new Locate(true, List.of(Component.translatable(LOCATE + "none", factionName(faction), Component.translatable(LOCATE + "state." + state))));
	}

	/* the states whose entry holds a capital's centre */
	private static boolean hasPosition(CapitalPlanner.State state) {
		return state == CapitalPlanner.State.PLANNED || state == CapitalPlanner.State.BUILT || state == CapitalPlanner.State.REFUSED || state == CapitalPlanner.State.EXISTING;
	}

	private static double distance(CapitalPlanner.Entry e, Vec3 pos) {
		double dx = e.x() - pos.x;
		double dz = e.z() - pos.z;
		return Math.sqrt(dx * dx + dz * dz);
	}

	private static Component factionName(String faction) {
		return Component.translatable(LOCATE + "faction." + faction);
	}

	private static Component line(CapitalPlanner.Entry e, Vec3 pos) {
		Component state = Component.translatable(LOCATE + "state." + e.state().name().toLowerCase(java.util.Locale.ROOT));
		if (!hasPosition(e.state())) {
			return Component.translatable(LOCATE + "none", factionName(e.faction().name()), state);
		}
		return Component.translatable(LOCATE + "at", factionName(e.faction().name()), e.x(), e.z(), Math.round(distance(e, pos)), state);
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
