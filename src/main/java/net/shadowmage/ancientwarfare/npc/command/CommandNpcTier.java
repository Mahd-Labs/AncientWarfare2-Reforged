package net.shadowmage.ancientwarfare.npc.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.shadowmage.ancientwarfare.npc.entity.NpcBase;
import net.shadowmage.ancientwarfare.npc.entity.NpcTiers;

import java.util.Collection;

/*
 * Progression redesign, tier groundwork (testing aid, not reviewed): "/awnpctier <targets>" tells the tier of each NPC,
 * "/awnpctier <targets> <1-4>" sets it (NpcBase.setTier: levels kept, health and damage follow). Permission level 2.
 */
public class CommandNpcTier {
	public String getName() {
		return "awnpctier";
	}

	public void register(CommandDispatcher<CommandSourceStack> dispatcher) {
		dispatcher.register(Commands.literal(getName()).requires(source -> source.hasPermission(2))
				.then(Commands.argument("targets", EntityArgument.entities())
						.executes(context -> run(context.getSource(), EntityArgument.getEntities(context, "targets"), -1))
						.then(Commands.argument("tier", IntegerArgumentType.integer(NpcTiers.MIN_TIER, NpcTiers.MAX_TIER))
								.executes(context -> run(context.getSource(), EntityArgument.getEntities(context, "targets"), IntegerArgumentType.getInteger(context, "tier"))))));
	}

	private int run(CommandSourceStack source, Collection<? extends Entity> targets, int tier) throws CommandSyntaxException {
		int count = 0;
		for (Entity entity : targets) {
			if (!(entity instanceof NpcBase npc)) {
				source.sendFailure(Component.translatable("command.aw.npctier.not_npc", entity.getDisplayName()));
				continue;
			}
			if (tier > 0) {
				npc.setTier(tier);
			}
			source.sendSuccess(() -> Component.translatable(tier > 0 ? "command.aw.npctier.set" : "command.aw.npctier.get", npc.getDisplayName(), npc.getTier(),
					npc.getLevelingStats().getLevel(), npc.getLevelingStats().getMaxLevel()), tier > 0);
			count++;
		}
		return count;
	}
}
