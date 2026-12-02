package net.shadowmage.ancientwarfare.npc.npc_command;

import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.shadowmage.ancientwarfare.core.network.NetworkHandler;
import net.shadowmage.ancientwarfare.core.util.EntityTools;
import net.shadowmage.ancientwarfare.npc.entity.NpcPlayerOwned;
import net.shadowmage.ancientwarfare.npc.item.ItemCommandBaton;
import net.shadowmage.ancientwarfare.npc.network.PacketNpcCommand;

import javax.annotation.Nullable;
import java.util.List;
import java.util.UUID;

public class NpcCommand {
	//TODO refactor to proper individual instances of commands that will not only hold the type, but their logic as well (move that from NPCAIPlayerOwnedFollowCommand)

	public enum CommandType {
		MOVE, ATTACK, //attack click on entity
		ATTACK_AREA, //attack click on block
		GUARD, //attack click on friendly player or npc
		SET_HOME, SET_UPKEEP, CLEAR_HOME, CLEAR_UPKEEP, CLEAR_COMMAND, NONE,
		//appended (the packet sends the ordinal): assign the selected workers to a worksite, or clear it
		ASSIGN_WORKSITE, CLEAR_WORKSITE,
		//appended: the baton's selection follows the player, or stops
		FOLLOW_ME, STOP_FOLLOWING,
		//appended: the selected medics heal the aimed-at target (not persistent: a reload ends it)
		HEAL;

		public boolean isPersistent() {
			return (this == ATTACK || this == GUARD || this == ATTACK_AREA);
		}
	}

	/*
	 * client-side handle command. called from command baton key handler
	 */
	public static void handleCommandClient(CommandType type, HitResult hit) {
		if (hit != null && hit.getType() != HitResult.Type.MISS) {
			if (hit.getType() == HitResult.Type.ENTITY && ((EntityHitResult) hit).getEntity() != null) {
				NetworkHandler.sendToServer(new PacketNpcCommand(type, ((EntityHitResult) hit).getEntity()));
			} else if (hit.getType() == HitResult.Type.BLOCK) {
				NetworkHandler.sendToServer(new PacketNpcCommand(type, ((BlockHitResult) hit).getBlockPos()));
			}
		}
	}

	/*
	 * server side handle command. called from packet triggered from client key input while baton is equipped
	 */
	public static void handleServerCommand(Player player, CommandType type, boolean block, BlockPos pos, int entityID) {
		Command cmd;
		if (block) {
			cmd = new Command(type, pos);
		} else {
			cmd = new Command(type, entityID);
		}
		List<Entity> targets = ItemCommandBaton.getCommandedEntities(player.level(), EntityTools.getItemFromEitherHand(player, ItemCommandBaton.class));
		if (type == CommandType.ASSIGN_WORKSITE || type == CommandType.CLEAR_WORKSITE) {
			handleWorksiteCommand(player, type, pos, targets);
			return;
		}
		if (type == CommandType.FOLLOW_ME || type == CommandType.STOP_FOLLOWING) {
			handleFollowCommand(player, type, targets);
			return;
		}
		if (type == CommandType.HEAL) {
			handleHealCommand(player, cmd, targets);
			return;
		}
		boolean guardSelfRefused = false;
		for (Entity e : targets) {
			//permission is checked again for each command: an NPC that changed owner, or whose owner the player no
			//longer shares a team with, ignores an old baton (as worksite and follow commands already did)
			if (e instanceof NpcPlayerOwned npc && npc.hasCommandPermissions(player.getUUID(), player.getName().getString())) {
				if (cmd.isGuardOf(npc)) {
					//an NPC cannot guard itself (it would stay "held" by the order for ever); its old order stays
					guardSelfRefused = true;
					continue;
				}
				npc.handlePlayerCommand(cmd);
			}
		}
		if (guardSelfRefused) {
			player.sendSystemMessage(net.minecraft.network.chat.Component.translatable("guistrings.npc.baton.guard_self"));
		}
	}

	/*
	 * Assigns the selected workers to the worksite at pos (or clears their assignment) and tells the player in
	 * one chat line what happened. Only NpcWorker can be assigned; other selected NPCs are left alone.
	 */
	public static void handleWorksiteCommand(Player player, CommandType type, BlockPos pos, List<Entity> targets) {
		List<net.shadowmage.ancientwarfare.npc.entity.NpcWorker> workers = new java.util.ArrayList<>();
		for (Entity e : targets) {
			if (e instanceof net.shadowmage.ancientwarfare.npc.entity.NpcWorker worker && worker.hasCommandPermissions(player.getUUID(), player.getName().getString())) {
				workers.add(worker);
			}
		}
		if (workers.isEmpty()) {
			player.sendSystemMessage(net.minecraft.network.chat.Component.translatable("guistrings.npc.baton.no_workers"));
			return;
		}
		if (type == CommandType.CLEAR_WORKSITE) {
			workers.forEach(net.shadowmage.ancientwarfare.npc.entity.NpcWorker::clearAssignedWorksite);
			player.sendSystemMessage(net.minecraft.network.chat.Component.translatable("guistrings.npc.baton.worksite_cleared", workers.size()));
			return;
		}
		java.util.Optional<net.shadowmage.ancientwarfare.core.interfaces.IWorkSite> site = net.shadowmage.ancientwarfare.core.util.WorldTools.getTile(player.level(), pos, net.shadowmage.ancientwarfare.core.interfaces.IWorkSite.class);
		if (site.isEmpty()) {
			player.sendSystemMessage(net.minecraft.network.chat.Component.translatable("guistrings.npc.baton.not_worksite"));
			return;
		}
		int[] counts = new int[net.shadowmage.ancientwarfare.npc.entity.NpcWorker.AssignResult.values().length];
		int outside = 0;
		for (net.shadowmage.ancientwarfare.npc.entity.NpcWorker worker : workers) {
			net.shadowmage.ancientwarfare.npc.entity.NpcWorker.AssignResult result = worker.assignWorksite(pos, site.get());
			counts[result.ordinal()]++;
			if (result.ordinal() <= 1 && worker.isOutsideTownHallRange(pos)) {
				outside++;
			}
		}
		net.minecraft.network.chat.MutableComponent line = net.minecraft.network.chat.Component.translatable("guistrings.npc.baton.assigned",
				counts[0] + counts[1], player.level().getBlockState(pos).getBlock().getName(), pos.getX() + " " + pos.getY() + " " + pos.getZ());
		if (counts[1] > 0) {
			line.append(" ").append(net.minecraft.network.chat.Component.translatable("guistrings.npc.baton.assign_order_first", counts[1]));
		}
		if (counts[2] > 0) {
			line.append(" ").append(net.minecraft.network.chat.Component.translatable("guistrings.npc.baton.assign_cannot", counts[2]));
		}
		if (counts[3] > 0) {
			line.append(" ").append(net.minecraft.network.chat.Component.translatable("guistrings.npc.baton.assign_not_allowed", counts[3]));
		}
		if (outside > 0) {
			line.append(" ").append(net.minecraft.network.chat.Component.translatable("guistrings.npc.baton.assign_outside_town", outside));
		}
		player.sendSystemMessage(line);
	}

	/*
	 * "Follow me" makes every selected NPC of the baton that can follow (it has the
	 * follow goal) and that the player may command follow the player, the same as Toggle Follow on its screen; "Stop
	 * following" ends that for those following this player, and each goes back to what it did before (orders, home).
	 * Nothing selected: a chat line, nothing happens. One chat line with the count.
	 */
	public static void handleFollowCommand(Player player, CommandType type, List<Entity> targets) {
		if (targets.isEmpty()) {
			player.sendSystemMessage(net.minecraft.network.chat.Component.translatable("guistrings.npc.baton.no_selection"));
			return;
		}
		int count = 0;
		for (Entity e : targets) {
			if (!(e instanceof net.shadowmage.ancientwarfare.npc.entity.NpcPlayerOwned npc) || !npc.hasCommandPermissions(player.getUUID(), player.getName().getString()) || !canFollow(npc)) {
				continue;
			}
			if (type == CommandType.FOLLOW_ME) {
				npc.setFollowingEntity(player);
				if (npc.getFollowingEntity() == player) {
					count++;
				}
			} else if (npc.getFollowingEntity() == player) {
				npc.clearFollowingEntity();
				count++;
			}
		}
		player.sendSystemMessage(net.minecraft.network.chat.Component.translatable(type == CommandType.FOLLOW_ME ? "guistrings.npc.baton.now_following" : "guistrings.npc.baton.stopped_following", count));
	}

	/*
	 * "Heal": the selected medics the player may command go and heal the aimed-at target, whatever their Heals all switch
	 * says; other selected NPCs are left alone. A target a medic is hostile towards is refused, with no order. One chat line
	 * when nothing is ordered. Returns how many medics took the order.
	 */
	public static int handleHealCommand(Player player, Command cmd, List<Entity> targets) {
		List<net.shadowmage.ancientwarfare.npc.entity.NpcCombat> medics = new java.util.ArrayList<>();
		for (Entity e : targets) {
			if (e instanceof net.shadowmage.ancientwarfare.npc.entity.NpcCombat npc && npc.isMedic() && npc.hasCommandPermissions(player.getUUID(), player.getName().getString())) {
				medics.add(npc);
			}
		}
		if (medics.isEmpty()) {
			player.sendSystemMessage(net.minecraft.network.chat.Component.translatable("guistrings.npc.baton.no_medics"));
			return 0;
		}
		Entity target = cmd.getEntityTarget(player.level());
		int count = 0;
		for (net.shadowmage.ancientwarfare.npc.entity.NpcCombat medic : medics) {
			if (medic.mayForceHeal(target)) {
				medic.handlePlayerCommand(cmd);
				count++;
			}
		}
		if (count == 0) {
			player.sendSystemMessage(net.minecraft.network.chat.Component.translatable("guistrings.npc.baton.screen.grey.aim_heal"));
		}
		return count;
	}

	private static boolean canFollow(net.shadowmage.ancientwarfare.npc.entity.NpcBase npc) {
		return npc.goalSelector.getAvailableGoals().stream().anyMatch(goal -> goal.getGoal() instanceof net.shadowmage.ancientwarfare.npc.ai.NpcAIFollowPlayer);
	}

	public static class Command {
		public static final Command NONE = new Command(CommandType.NONE, new BlockPos(0, 0, 0));
		private static final String IDMSB_TAG = "idmsb";
		private static final String IDLSB_TAG = "idlsb";

		public CommandType type;
		public BlockPos pos = BlockPos.ZERO;
		private boolean blockTarget;
		private UUID entityUUID;
		private int entityID;
		private Entity entity;

		public Command() {
		}

		public Command(CompoundTag tag) {
			readFromNBT(tag);
		}

		public Command(CommandType type, BlockPos pos) {
			this.type = type;
			this.pos = pos;
			blockTarget = true;
		}

		public Command(CommandType type, int entityID) {
			this.type = type;
			this.entityID = entityID;
			blockTarget = false;
		}

		public Command copy() {
			Command cmd = new Command();
			cmd.type = type;
			cmd.pos = pos;
			cmd.entity = entity;
			cmd.entityID = entityID;
			cmd.entityUUID = entityUUID;
			cmd.blockTarget = blockTarget;
			return cmd;
		}

		public void readFromNBT(CompoundTag tag) {
			type = CommandType.values()[tag.getInt("type")];
			blockTarget = tag.getBoolean("block");
			pos = BlockPos.of(tag.getLong("pos"));
			if (tag.contains(IDMSB_TAG) && tag.contains(IDLSB_TAG)) {
				entityUUID = new UUID(tag.getLong(IDMSB_TAG), tag.getLong(IDLSB_TAG));
			}
			entityID = tag.getInt("entityid");
		}

		public CompoundTag writeToNBT(CompoundTag tag) {
			tag.putInt("type", type.ordinal());
			tag.putBoolean("block", blockTarget);
			tag.putLong("pos", pos.asLong());
			if (entityUUID != null) {
				tag.putLong(IDMSB_TAG, entityUUID.getMostSignificantBits());
				tag.putLong(IDLSB_TAG, entityUUID.getLeastSignificantBits());
			}
			tag.putInt("entityid", entityID);
			return tag;
		}

		/*
		 * should be called by packet prior to passing command into npc processing
		 */
		private void findEntity(Level world) {
			if (blockTarget) {
				return;
			}
			if (entity != null) {
				return;
			}
			if (entityUUID == null) {
				entity = world.getEntity(entityID);
				if (entity != null) {
					entityUUID = entity.getUUID();
				}
			} else {
				entity = world.getPlayerByUUID(entityUUID);
			}
		}

		/* a Guard order whose target is this entity (by its UUID once known, else by its id in this session) */
		public boolean isGuardOf(Entity e) {
			return type == CommandType.GUARD && !blockTarget && (entityUUID != null ? entityUUID.equals(e.getUUID()) : entityID == e.getId());
		}

		/* a Guard order read from a save whose stored target is this UUID (a save keeps only the UUID) */
		public boolean isSavedGuardOf(UUID id) {
			return type == CommandType.GUARD && !blockTarget && id.equals(entityUUID);
		}

		public Entity getEntityTarget(Level world) {
			if (blockTarget) {
				return null;
			}
			if (entity != null) {
				return entity;
			} else {
				findEntity(world);
			}
			return entity;
		}
	}
}
