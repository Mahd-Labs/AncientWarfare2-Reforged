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
			case HEAL -> target == TargetKind.ENTITY ? CommandType.HEAL : null;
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
			case ATTACK, HEAL, MOVE, SET_HOME, SET_UPKEEP, ASSIGN_WORKSITE -> true;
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
			if (greyReason(mode, kind, targetIsWorksite, selected, hit) != null) {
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

	/* who of the selection a Heal order reaches: the medics; the other NPCs are left out (the preview names them) */
	public record HealSplit(int medics, java.util.List<net.shadowmage.ancientwarfare.npc.entity.NpcBase> leftOut) {}

	public static HealSplit healSplit(java.util.List<? extends net.minecraft.world.entity.Entity> selected) {
		int medics = 0;
		java.util.List<net.shadowmage.ancientwarfare.npc.entity.NpcBase> leftOut = new java.util.ArrayList<>();
		for (net.minecraft.world.entity.Entity e : selected) {
			if (e instanceof net.shadowmage.ancientwarfare.npc.entity.NpcCombat m && m.isMedic()) {
				medics++;
			} else if (e instanceof net.shadowmage.ancientwarfare.npc.entity.NpcBase npc) {
				leftOut.add(npc);
			}
		}
		return new HealSplit(medics, leftOut);
	}

	public static final String AIM_HEAL = "guistrings.npc.baton.screen.grey.aim_heal";

	/*
	 * Heal aimed at a creature: the client greys what it can tell is hostile (something that isn't alive, a monster);
	 * the server checks each medic's own hostility test and refuses the rest.
	 */
	@Nullable
	public static String healGreyReason(@Nullable HitResult hit) {
		if (!(hit instanceof EntityHitResult e) || !(e.getEntity() instanceof net.minecraft.world.entity.LivingEntity living) || !living.isAlive()
				|| living instanceof net.minecraft.world.entity.monster.Enemy) {
			return AIM_HEAL;
		}
		return null;
	}

	/* shown instead of a preview when a Guard would order no NPC: the one aimed at is the only one selected */
	public static final String GUARD_SELF = "guistrings.npc.baton.guard_self";

	/*
	 * How many selected NPCs the previews say a command reaches. A Guard aimed at an NPC that is itself selected leaves
	 * that NPC out (the server refuses it: an NPC cannot guard itself), so it counts the others only; 0 means the Guard
	 * would order nobody and GUARD_SELF is shown. Every other command counts the whole selection.
	 */
	public static int previewCount(BatonMode mode, TargetKind target, int selectedCount, boolean targetSelected) {
		if (targetSelected && commandFor(mode, target) == CommandType.GUARD) {
			return Math.max(0, selectedCount - 1);
		}
		return selectedCount;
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
				case HEAL -> AIM_HEAL;
				default -> "guistrings.npc.baton.screen.grey.aim_any";
			};
		}
		if (mode == BatonMode.ASSIGN_WORKSITE && !targetIsWorksite) {
			return "guistrings.npc.baton.screen.grey.aim_worksite";
		}
		return null;
	}

	/* the same, and Heal aimed at a creature greys what the client can tell is hostile (healGreyReason) */
	@Nullable
	public static String greyReason(BatonMode mode, TargetKind target, boolean targetIsWorksite, int selected, @Nullable HitResult hit) {
		String reason = greyReason(mode, target, targetIsWorksite, selected);
		if (reason == null && mode == BatonMode.HEAL) {
			return healGreyReason(hit);
		}
		return reason;
	}
}
