package net.shadowmage.ancientwarfare.npc.command;

import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.GameProfileArgument;
import net.minecraft.network.chat.Component;
import net.shadowmage.ancientwarfare.npc.gamedata.PopulationCap;
import net.shadowmage.ancientwarfare.npc.gamedata.PopulationData;

import java.util.ArrayList;
import java.util.List;

import java.util.Collection;

/*
 * Operator command for the population cap (permission level 2): "/awconquest get <player>" tells a player's conquests,
 * NPC count against the cap and last 5 claims; "set <player> <n>" makes the conquests n, "add <player> <n>" adds n
 * (may be negative), both through the granted part; "recount <player>" counts that player's loaded NPCs again (NPCs
 * in unloaded chunks are added when their chunks load).
 */
public class CommandConquest {
	public String getName() {
		return "awconquest";
	}

	public void register(CommandDispatcher<CommandSourceStack> dispatcher) {
		dispatcher.register(Commands.literal(getName()).requires(source -> source.hasPermission(2))
				.then(Commands.literal("get").then(Commands.argument("player", GameProfileArgument.gameProfile())
						.executes(context -> get(context.getSource(), GameProfileArgument.getGameProfiles(context, "player")))))
				.then(Commands.literal("set").then(Commands.argument("player", GameProfileArgument.gameProfile())
						.then(Commands.argument("n", IntegerArgumentType.integer(0))
								.executes(context -> change(context.getSource(), GameProfileArgument.getGameProfiles(context, "player"), IntegerArgumentType.getInteger(context, "n"), true)))))
				.then(Commands.literal("add").then(Commands.argument("player", GameProfileArgument.gameProfile())
						.then(Commands.argument("n", IntegerArgumentType.integer())
								.executes(context -> change(context.getSource(), GameProfileArgument.getGameProfiles(context, "player"), IntegerArgumentType.getInteger(context, "n"), false)))))
				.then(Commands.literal("recount").then(Commands.argument("player", GameProfileArgument.gameProfile())
						.executes(context -> recount(context.getSource(), GameProfileArgument.getGameProfiles(context, "player"))))));
	}

	private int get(CommandSourceStack source, Collection<GameProfile> players) throws CommandSyntaxException {
		for (GameProfile p : players) {
			for (Component line : getLines(source, p)) {
				source.sendSuccess(() -> line, false);
			}
		}
		return players.size();
	}

	/* "<player>: 5 conquests (4 from 2 claims, 1 granted), NPCs 87 / 300.", then the last 5 claims "<name> (<faction>, counts N)" */
	public static List<Component> getLines(CommandSourceStack source, GameProfile p) {
		PopulationData data = PopulationData.get(source.getLevel());
		List<Component> lines = new ArrayList<>();
		lines.add(Component.translatable("command.aw.conquest.get", p.getName(), data.conquests(p.getId()), data.claimedWorth(p.getId()), data.claimCount(p.getId()),
				data.granted(p.getId()), PopulationCap.countFor(source.getLevel(), p.getId()), PopulationCap.capFor(source.getLevel(), p.getId())));
		for (PopulationData.Claim c : data.lastClaims(p.getId(), 5)) {
			lines.add(Component.translatable("command.aw.conquest.entry", c.name(), c.faction(), c.worth()));
		}
		for (String title : PopulationCap.titlesOf(source.getLevel(), p.getId())) {
			lines.add(Component.translatable("guistrings.capital.title", Component.translatable(title)));
		}
		return lines;
	}

	private int change(CommandSourceStack source, Collection<GameProfile> players, int n, boolean set) throws CommandSyntaxException {
		for (GameProfile p : players) {
			Component line = changeLine(source, p, n, set);
			source.sendSuccess(() -> line, true);
		}
		return players.size();
	}

	/* set: granted = n - the stored worths (so conquests = n); add: granted += n. Conquests never go below 0. */
	public static Component changeLine(CommandSourceStack source, GameProfile p, int n, boolean set) {
		PopulationData data = PopulationData.get(source.getLevel());
		long granted = set ? (long) n - data.claimedWorth(p.getId()) : (long) data.granted(p.getId()) + n;
		data.setGranted(p.getId(), (int) Math.clamp(granted, Integer.MIN_VALUE, Integer.MAX_VALUE)); //no int overflow
		return Component.translatable("command.aw.conquest.set", p.getName(), data.conquests(p.getId()), PopulationCap.capFor(source.getLevel(), p.getId()));
	}

	private int recount(CommandSourceStack source, Collection<GameProfile> players) throws CommandSyntaxException {
		for (GameProfile p : players) {
			Component line = recountLine(source, p);
			source.sendSuccess(() -> line, true);
		}
		return players.size();
	}

	public static Component recountLine(CommandSourceStack source, GameProfile p) {
		int n = PopulationCap.recount(source.getServer(), p.getId().toString());
		return Component.translatable("command.aw.conquest.recount", n, p.getName());
	}
}
