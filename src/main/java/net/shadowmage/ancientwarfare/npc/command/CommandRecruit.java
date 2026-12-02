package net.shadowmage.ancientwarfare.npc.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.shadowmage.ancientwarfare.npc.entity.NpcRecruits;
import net.shadowmage.ancientwarfare.npc.gamedata.CapitalRecruit;

import java.util.Collection;

/*
 * Operator command (permission level 2): "/awrecruit give <targets> <knight|warband|wizard|sapper> [count 1-64]" gives
 * each target the same recruit spawner a capital hall makes, delivered the same way (inventory, else at their feet).
 * Needs no capital, so worlds without capitals have a route.
 */
public class CommandRecruit {
	public String getName() {
		return "awrecruit";
	}

	public void register(CommandDispatcher<CommandSourceStack> dispatcher) {
		dispatcher.register(Commands.literal(getName()).requires(source -> source.hasPermission(2))
				.then(Commands.literal("give")
						.then(Commands.argument("targets", EntityArgument.players())
								.then(Commands.argument("unit", StringArgumentType.word())
										.suggests((c, b) -> SharedSuggestionProvider.suggest(NpcRecruits.KINDS, b))
										.executes(c -> give(c.getSource(), EntityArgument.getPlayers(c, "targets"), StringArgumentType.getString(c, "unit"), 1))
										.then(Commands.argument("count", IntegerArgumentType.integer(1, 64))
												.executes(c -> give(c.getSource(), EntityArgument.getPlayers(c, "targets"), StringArgumentType.getString(c, "unit"),
														IntegerArgumentType.getInteger(c, "count"))))))));
	}

	/*
	 * count recruits of this unit to one player, in as many stacks as the item's stack limit needs, each delivered as the
	 * hall delivers (inventory, else at the feet); returns how many were made and handed over
	 */
	public static int giveTo(ServerPlayer target, String kind, int count) {
		int given = 0;
		while (given < count) {
			ItemStack stack = CapitalRecruit.recruitItem(target.level(), kind, count - given);
			if (stack.isEmpty()) {
				break;
			}
			given += stack.getCount();
			CapitalRecruit.deliver(target, stack);
		}
		return given;
	}

	/* gives count recruits of this unit to each target; 0 and a failure line for an unknown unit */
	public static int give(CommandSourceStack source, Collection<ServerPlayer> targets, String unit, int count) throws CommandSyntaxException {
		String kind = NpcRecruits.parse(unit);
		if (kind.isEmpty()) {
			source.sendFailure(Component.translatable("command.aw.recruit.unknown", unit));
			return 0;
		}
		for (ServerPlayer target : targets) {
			int given = giveTo(target, kind, count);
			Component name = Component.translatable("entity.ancientwarfarenpc.recruit." + kind + ".name");
			source.sendSuccess(() -> Component.translatable("command.aw.recruit.gave", given, name, target.getDisplayName()), true);
		}
		return targets.size();
	}
}
