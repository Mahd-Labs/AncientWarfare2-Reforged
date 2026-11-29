package net.shadowmage.ancientwarfare.npc.item;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.shadowmage.ancientwarfare.npc.item.ItemCommandBaton.BatonMode;
import net.shadowmage.ancientwarfare.npc.npc_command.NpcCommand.CommandType;

import javax.annotation.Nullable;

/*
 * UI prototype (branch ui-explore, "hold X for a command screen"): which command each baton mode
 * sends for a target, and when the command screen greys a button. Pure functions, shared by the Z key and the screen
 * so the two cannot drift apart. The client only greys; the server still decides everything.
 */
public final class BatonCommands {
	private BatonCommands() {}

	public enum TargetKind {NONE, BLOCK, ENTITY}

	public static TargetKind kindOf(@Nullable HitResult hit) {
		if (hit == null || hit.getType() == HitResult.Type.MISS) {
			return TargetKind.NONE;
		}
		return hit.getType() == HitResult.Type.ENTITY ? TargetKind.ENTITY : TargetKind.BLOCK;
	}

	/* the command the Z key sends for this mode and target, or null when it sends nothing */
	@Nullable
	public static CommandType commandFor(BatonMode mode, TargetKind target) {
		return switch (mode) {
			case CLEAR_COMMAND -> CommandType.CLEAR_COMMAND;
			case ATTACK -> target == TargetKind.NONE ? null : target == TargetKind.ENTITY ? CommandType.ATTACK : CommandType.ATTACK_AREA;
			case MOVE -> target == TargetKind.NONE ? null : target == TargetKind.ENTITY ? CommandType.GUARD : CommandType.MOVE;
			case SET_HOME -> target == TargetKind.BLOCK ? CommandType.SET_HOME : null;
			//they need no aim (the server does not use the target), so they run anywhere, like Follow me
			case CLEAR_HOME -> CommandType.CLEAR_HOME;
			case SET_UPKEEP -> target == TargetKind.BLOCK ? CommandType.SET_UPKEEP : null;
			case CLEAR_UPKEEP -> CommandType.CLEAR_UPKEEP;
			case ASSIGN_WORKSITE -> target == TargetKind.BLOCK ? CommandType.ASSIGN_WORKSITE : null;
			case CLEAR_WORKSITE -> CommandType.CLEAR_WORKSITE;
			case FOLLOW_ME -> CommandType.FOLLOW_ME;
			case STOP_FOLLOWING -> CommandType.STOP_FOLLOWING;
		};
	}

	/* the hit the command is sent with: the player itself for the commands that need no target */
	public static HitResult hitFor(BatonMode mode, @Nullable HitResult hit, Player player) {
		return switch (mode) {
			case CLEAR_COMMAND, FOLLOW_ME, STOP_FOLLOWING, CLEAR_HOME, CLEAR_UPKEEP -> new EntityHitResult(player);
			case CLEAR_WORKSITE -> kindOf(hit) == TargetKind.NONE ? new EntityHitResult(player) : hit;
			default -> hit;
		};
	}

	/* the modes whose command uses what the player aims at (the wheel's top half); the others act anywhere */
	public static boolean needsAim(BatonMode mode) {
		return switch (mode) {
			case ATTACK, MOVE, SET_HOME, SET_UPKEEP, ASSIGN_WORKSITE -> true;
			default -> false;
		};
	}

	/* the aimed-at block is a worksite (the client can see that) */
	public static boolean isWorksite(net.minecraft.world.level.Level level, @Nullable HitResult hit) {
		return hit instanceof net.minecraft.world.phys.BlockHitResult b && hit.getType() == HitResult.Type.BLOCK
				&& level.getBlockEntity(b.getBlockPos()) instanceof net.shadowmage.ancientwarfare.core.interfaces.IWorkSite;
	}

	/*
	 * what a pick in the command wheel sends: the command first when the switch is on "Apply and run" (the aim tiles use
	 * the aim taken when the wheel opened), then always "set baton mode". Null when the pick is not possible: a greyed
	 * tile with the switch on "Apply and run". With the switch on "Apply" nothing is greyed.
	 */
	@Nullable
	public static java.util.List<net.shadowmage.ancientwarfare.core.network.PacketBase> pickPackets(BatonMode mode, boolean pickRuns, @Nullable HitResult hit,
			boolean targetIsWorksite, int selected, Player player) {
		java.util.List<net.shadowmage.ancientwarfare.core.network.PacketBase> packets = new java.util.ArrayList<>();
		if (pickRuns) {
			TargetKind kind = kindOf(hit);
			if (greyReason(mode, kind, targetIsWorksite, selected) != null) {
				return null;
			}
			CommandType c = commandFor(mode, kind);
			HitResult target = hitFor(mode, hit, player);
			if (c != null && target instanceof EntityHitResult e) {
				packets.add(new net.shadowmage.ancientwarfare.npc.network.PacketNpcCommand(c, e.getEntity()));
			} else if (c != null && target instanceof net.minecraft.world.phys.BlockHitResult b) {
				packets.add(new net.shadowmage.ancientwarfare.npc.network.PacketNpcCommand(c, b.getBlockPos()));
			}
		}
		packets.add(new net.shadowmage.ancientwarfare.npc.network.PacketBatonMode(mode));
		return packets;
	}

	/*
	 * the command screen's greying rule: null when the button can be used, else the reason's translation key.
	 * targetIsWorksite: the aimed-at block's block entity is a worksite (the client can see that).
	 */
	@Nullable
	public static String greyReason(BatonMode mode, TargetKind target, boolean targetIsWorksite, int selected) {
		if (selected <= 0) {
			return "guistrings.npc.baton.screen.grey.select_first";
		}
		if (commandFor(mode, target) == null) {
			return switch (mode) {
				case SET_HOME, SET_UPKEEP, ASSIGN_WORKSITE -> target == TargetKind.NONE ? "guistrings.npc.baton.screen.grey.aim_block" : "guistrings.npc.baton.screen.grey.block_only";
				default -> "guistrings.npc.baton.screen.grey.aim_any";
			};
		}
		if (mode == BatonMode.ASSIGN_WORKSITE && !targetIsWorksite) {
			return "guistrings.npc.baton.screen.grey.aim_worksite";
		}
		return null;
	}
}
