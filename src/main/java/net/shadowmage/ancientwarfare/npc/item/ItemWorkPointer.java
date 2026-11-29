package net.shadowmage.ancientwarfare.npc.item;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.shadowmage.ancientwarfare.core.interfaces.IWorkSite;
import net.shadowmage.ancientwarfare.core.util.ItemTools;
import net.shadowmage.ancientwarfare.core.util.WorldTools;
import net.shadowmage.ancientwarfare.npc.entity.NpcWorker;
import net.shadowmage.ancientwarfare.npc.npc_command.NpcCommand;

import java.util.List;
import java.util.UUID;

/*
 * A one-use pointer handed out by the "Work pointer" button on a worker's screen.
 * Using it on a worksite assigns that worker there (the same rules and chat line as the baton) and uses the pointer up.
 * Vanish rules, kept simple:
 * - bound to one worker and to the player who took it; anyone else using it gets a chat line and nothing happens;
 * - one per worker per player: the button does not hand out a second while the player carries one for that worker;
 * - it vanishes when dropped (as an item entity it removes itself at once), and after LIFETIME_TICKS (5 minutes) in an
 *   inventory, or when used after that time; it has no recipe.
 */
public class ItemWorkPointer extends ItemBaseNPC {
	public static final int LIFETIME_TICKS = 6000;
	private static final String NPC_TAG = "pointerNpc";
	private static final String PLAYER_TAG = "pointerPlayer";
	private static final String CREATED_TAG = "pointerCreated";
	private static final String NAME_TAG = "pointerNpcName";

	public ItemWorkPointer() {
		super("work_pointer", new Properties().stacksTo(1));
	}

	public static ItemStack create(NpcWorker worker, Player player) {
		ItemStack stack = new ItemStack(net.shadowmage.ancientwarfare.npc.init.AWNPCItems.WORK_POINTER.get());
		CompoundTag tag = new CompoundTag();
		tag.putUUID(NPC_TAG, worker.getUUID());
		tag.putUUID(PLAYER_TAG, player.getUUID());
		tag.putLong(CREATED_TAG, player.level().getGameTime());
		tag.putString(NAME_TAG, worker.getName().getString());
		ItemTools.setTagInfo(stack, "pointer", tag);
		return stack;
	}

	private static CompoundTag data(ItemStack stack) {
		return ItemTools.hasTag(stack) ? ItemTools.getTag(stack).getCompound("pointer") : new CompoundTag();
	}

	/* the button: true when the player already carries a pointer for this worker */
	public static boolean carriesPointerFor(Player player, UUID worker) {
		for (ItemStack stack : player.getInventory().items) {
			if (stack.getItem() instanceof ItemWorkPointer && data(stack).hasUUID(NPC_TAG) && worker.equals(data(stack).getUUID(NPC_TAG))) {
				return true;
			}
		}
		return false;
	}

	private static boolean expired(ItemStack stack, Level level) {
		CompoundTag tag = data(stack);
		return !tag.contains(CREATED_TAG) || level.getGameTime() - tag.getLong(CREATED_TAG) > LIFETIME_TICKS || level.getGameTime() < tag.getLong(CREATED_TAG);
	}

	@Override
	public void inventoryTick(ItemStack stack, Level level, Entity entity, int slot, boolean selected) {
		if (!level.isClientSide && level.getGameTime() % 20 == 0 && expired(stack, level)) {
			stack.setCount(0);
		}
	}

	@Override
	public boolean onEntityItemUpdate(ItemStack stack, ItemEntity entity) {
		if (!entity.level().isClientSide) {
			entity.discard(); //dropped: gone
		}
		return true;
	}

	/*
	 * A worksite block opens its screen on right-click before the held item's useOn
	 * runs, so the pointer has to act in onItemUseFirst (NeoForge: before the block). A plain right-click on a worksite
	 * assigns; on anything else it passes, so the block or the item's normal use happen as usual.
	 */
	@Override
	public InteractionResult onItemUseFirst(ItemStack stack, UseOnContext context) {
		if (WorldTools.getTile(context.getLevel(), context.getClickedPos(), IWorkSite.class).isEmpty()) {
			return InteractionResult.PASS;
		}
		return context.getLevel().isClientSide ? InteractionResult.SUCCESS : useOn(context);
	}

	@Override
	public InteractionResult useOn(UseOnContext context) {
		Player player = context.getPlayer();
		Level level = context.getLevel();
		if (level.isClientSide || player == null) {
			return InteractionResult.SUCCESS;
		}
		ItemStack stack = context.getItemInHand();
		CompoundTag tag = data(stack);
		if (!tag.hasUUID(NPC_TAG) || !tag.hasUUID(PLAYER_TAG)) {
			player.sendSystemMessage(Component.translatable("guistrings.npc.pointer.unbound"));
			return InteractionResult.FAIL;
		}
		if (!player.getUUID().equals(tag.getUUID(PLAYER_TAG))) {
			player.sendSystemMessage(Component.translatable("guistrings.npc.pointer.not_yours"));
			return InteractionResult.FAIL;
		}
		if (expired(stack, level)) {
			stack.setCount(0);
			player.sendSystemMessage(Component.translatable("guistrings.npc.pointer.expired"));
			return InteractionResult.FAIL;
		}
		if (WorldTools.getTile(level, context.getClickedPos(), IWorkSite.class).isEmpty()) {
			player.sendSystemMessage(Component.translatable("guistrings.npc.baton.not_worksite"));
			return InteractionResult.FAIL;
		}
		Entity npc = level instanceof ServerLevel server ? server.getEntity(tag.getUUID(NPC_TAG)) : null;
		if (!(npc instanceof NpcWorker worker)) {
			player.sendSystemMessage(Component.translatable("guistrings.npc.pointer.npc_gone", tag.getString(NAME_TAG)));
			return InteractionResult.FAIL;
		}
		NpcCommand.handleWorksiteCommand(player, NpcCommand.CommandType.ASSIGN_WORKSITE, context.getClickedPos(), List.of(worker));
		if (context.getClickedPos().equals(worker.getAssignedWorksite())) {
			stack.setCount(0); //used up only when it assigned
		}
		return InteractionResult.SUCCESS;
	}

	@Override
	public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, net.minecraft.world.item.TooltipFlag flag) {
		CompoundTag tag = data(stack);
		if (tag.contains(NAME_TAG)) {
			tooltip.add(Component.translatable("guistrings.npc.pointer.tooltip", tag.getString(NAME_TAG)));
		}
	}
}
