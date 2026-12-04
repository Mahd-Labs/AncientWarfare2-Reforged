package net.shadowmage.ancientwarfare.structure.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.shadowmage.ancientwarfare.structure.gamedata.StructureEntry;
import net.shadowmage.ancientwarfare.structure.gamedata.StructureMap;
import net.shadowmage.ancientwarfare.structure.gamedata.TownMap;
import net.shadowmage.ancientwarfare.structure.template.build.StructureBB;
import net.shadowmage.ancientwarfare.core.gamedata.AWGameData;
import net.shadowmage.ancientwarfare.structure.town.TownBoundingArea;
import net.shadowmage.ancientwarfare.structure.town.TownGenerator;
import net.shadowmage.ancientwarfare.structure.town.TownPlacementValidator;
import net.shadowmage.ancientwarfare.structure.town.TownTemplate;
import net.shadowmage.ancientwarfare.structure.town.TownTemplateManager;
import net.shadowmage.ancientwarfare.structure.town.WorldTownGenerator;

import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;

/*
 * Operator command (permission level 2):
 * - "/awtown list": the town template names;
 * - "/awtown generate <town> [<x> <z>]": generates that town at the place (default: where the operator stands) through
 *   the town generator of world generation (WorldTownGenerator.generateCommanded): the same structure and town entries,
 *   the queued generation with its chunk tickets, terrain preparation, walls, pieces, villagers and, for a capital town,
 *   its capital hall. The area is a square of the template's smallest size, centred on the place, its height from the
 *   ground there and the average of the border as in world generation.
 * Deliberately not checked (the operator chose the place and the town): the biome and dimension lists of the template,
 * the spawn protection range around world spawn (spawn_protection_range), the distance to other towns, the terrain
 * search that grows an area over flat ground, the territory and its remaining cluster value, and the town generation
 * setting. Still refused: an unknown town, a place whose chunk is not loaded, a place without ground (none, or deep
 * water), and an area over or within 25 blocks of a structure or town that is already there (the margin world
 * generation keeps).
 */
public class CommandTown {
	public String getName() {
		return "awtown";
	}

	public void register(CommandDispatcher<CommandSourceStack> dispatcher) {
		dispatcher.register(Commands.literal(getName()).requires(source -> source.hasPermission(2))
				.then(Commands.literal("list").executes(context -> list(context.getSource())))
				.then(Commands.literal("generate").then(Commands.argument("town", StringArgumentType.word())
						.suggests((context, builder) -> SharedSuggestionProvider.suggest(TownTemplateManager.INSTANCE.getTemplates().stream().map(TownTemplate::getTownTypeName), builder))
						.executes(context -> generate(context, BlockPos.containing(context.getSource().getPosition())))
						.then(Commands.argument("x", IntegerArgumentType.integer()).then(Commands.argument("z", IntegerArgumentType.integer())
								.executes(context -> generate(context, new BlockPos(IntegerArgumentType.getInteger(context, "x"), 0, IntegerArgumentType.getInteger(context, "z")))))))));
	}

	private int list(CommandSourceStack source) {
		String names = String.join(", ", TownTemplateManager.INSTANCE.getTemplates().stream().map(TownTemplate::getTownTypeName).sorted().toList());
		source.sendSuccess(() -> Component.translatable("guistrings.town.cmd.list", names), false);
		return 1;
	}

	private int generate(CommandContext<CommandSourceStack> context, BlockPos at) {
		CommandSourceStack source = context.getSource();
		Outcome o = generateAt(source.getLevel(), StringArgumentType.getString(context, "town"), at.getX(), at.getZ(),
				line -> source.sendSuccess(() -> line, true));
		if (o.ok()) {
			source.sendSuccess(o::line, true);
			return 1;
		}
		source.sendFailure(o.line());
		return 0;
	}

	public record Outcome(boolean ok, Component line, @javax.annotation.Nullable TownBoundingArea area) {}

	/* starts the town at x z; finished gets the line said when its last generation step has run */
	public static Outcome generateAt(ServerLevel level, String town, int x, int z, Consumer<Component> finished) {
		Optional<TownTemplate> found = TownTemplateManager.INSTANCE.getTemplate(town);
		if (found.isEmpty()) {
			return new Outcome(false, Component.translatable("guistrings.town.cmd.unknown", town), null);
		}
		if (!level.hasChunk(x >> 4, z >> 4)) {
			return new Outcome(false, Component.translatable("guistrings.town.cmd.not_loaded", x + " " + z), null);
		}
		TownTemplate template = found.get();
		//guaranteed capitals: a commanded town is not placed over a square kept for a region capital (while the key is on):
		//its minSize area around x z (plus the town search's 25-block margin) must not touch a reservation
		int half = template.getMinSize() * 8 + 25;
		StructureBB box = new StructureBB(new BlockPos(x - half, level.getMinBuildHeight(), z - half), new BlockPos(x + half - 1, level.getMaxBuildHeight(), z + half - 1));
		List<TownMap.CapitalReservation> reserved = AWGameData.INSTANCE.getPerWorldData(level, TownMap.class).reservationsIntersecting(box);
		if (!reserved.isEmpty()) {
			StructureBB square = reserved.get(0).box();
			return new Outcome(false, Component.translatable("guistrings.town.cmd.reserved", x + " " + z, reserved.get(0).faction(),
					square.min.getX() + " " + square.min.getZ() + " - " + square.max.getX() + " " + square.max.getZ()), null);
		}
		TownPlacementValidator.CommandArea result = TownPlacementValidator.commandArea(level, x, z, template.getMinSize());
		if (result.area() == null) {
			return new Outcome(false, Component.translatable("guistrings.town.cmd." + result.refusal(), x + " " + z), null);
		}
		TownBoundingArea area = result.area();
		String centre = area.getCenterX() + " " + area.getCenterZ();
		WorldTownGenerator.INSTANCE.generateCommanded(level, area, template, gen -> finished.accept(finishedLine(level, gen, town, centre)));
		return new Outcome(true, Component.translatable("guistrings.town.cmd.started", town, centre, area.getChunkWidth(), area.getChunkLength()), area);
	}

	private static Component finishedLine(ServerLevel level, TownGenerator gen, String town, String centre) {
		Optional<StructureEntry> entry = StructureMap.get(level).getStructureAt(level, gen.townCentre()).filter(e -> e.getName().equals(town));
		BlockPos hall = entry.map(StructureEntry::getCapitalHallPos).orElse(null);
		if (hall == null) {
			return Component.translatable("guistrings.town.cmd.finished", town, centre);
		}
		return Component.translatable("guistrings.town.cmd.finished_hall", town, centre, hall.getX() + " " + hall.getY() + " " + hall.getZ());
	}
}
