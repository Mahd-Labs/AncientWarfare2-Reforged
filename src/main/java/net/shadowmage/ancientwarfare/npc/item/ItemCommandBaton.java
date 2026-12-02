package net.shadowmage.ancientwarfare.npc.item;

import net.minecraft.world.item.Item;
import net.minecraft.world.phys.EntityHitResult;
import net.shadowmage.ancientwarfare.core.util.ItemTools;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.HitResult;
import com.google.common.collect.ImmutableMap;
import com.google.common.collect.Lists;
import com.google.common.collect.Multimap;
import net.shadowmage.ancientwarfare.core.input.IItemKeyInterface;
import net.shadowmage.ancientwarfare.core.input.IScrollableItem;
import net.shadowmage.ancientwarfare.core.input.InputHandler;
import net.shadowmage.ancientwarfare.core.util.NBTBuilder;
import net.shadowmage.ancientwarfare.core.util.RayTraceUtils;
import net.shadowmage.ancientwarfare.npc.entity.NpcBase;
import net.shadowmage.ancientwarfare.npc.npc_command.NpcCommand;
import net.shadowmage.ancientwarfare.npc.npc_command.NpcCommand.CommandType;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public class ItemCommandBaton extends ItemBaseNPC implements IItemKeyInterface, IScrollableItem {

	private final double attackDamage;
	int range = 120;//TODO set range from config
	private final net.minecraft.world.item.Tier material;

	/*
	 * Port notes: the 1.12 tooltip also wrote a default "mode" tag into the stack (a side effect that is not possible
	 * on the immutable-by-convention 1.21 tooltip stacks); getMode falls back to CLEAR_COMMAND without the tag, which
	 * is what the 1.12 tag resolved to as well. Key names come through the client hook of core's ItemHammer.
	 */
	public ItemCommandBaton(String name, net.minecraft.world.item.Tier material) {
		super(name, new Item.Properties().stacksTo(1).durability(material.getUses()).attributes(weaponAttributes(4 + material.getAttackDamageBonus(), -2.3D)));
		attackDamage = 4 + material.getAttackDamageBonus();
		this.material = material;
	}

	@Override
		public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flagIn) {

		tooltip.add(Component.translatable("guistrings.npc.baton.tt.select"));
		Component keyText = net.shadowmage.ancientwarfare.core.item.ItemHammer.altItemUse1KeyName.get();
		tooltip.add(Component.translatable("guistrings.npc.baton.tt.run", keyText, Component.translatable("guistrings.npc.baton.screen." + getMode(stack).name().toLowerCase(java.util.Locale.ROOT))));
		tooltip.add(Component.translatable("guistrings.npc.baton.tt.scroll"));
		//the command wheel's own key, as bound in Controls (client hook; empty on a server)
		Component wheelKey = wheelKeyName.get();
		if (wheelKey != null) {
			tooltip.add(Component.translatable(net.shadowmage.ancientwarfare.npc.config.AWNPCStatics.batonPickRuns ? "guistrings.npc.baton.tt.wheel_run" : "guistrings.npc.baton.tt.wheel_apply", wheelKey));
		}
	}

	/* client hook: the key bound to the command wheel, for the tooltip */
	public static java.util.function.Supplier<Component> wheelKeyName = () -> null;

	/*
	 * Return the enchantability factor of the item.
	 */
	@Override
	public int getEnchantmentValue() {
		return material.getEnchantmentValue();
	}

	/*
	 * Return whether this item is repairable in an anvil.
	 */
	@Override
	public boolean isValidRepairItem(ItemStack toRepair, ItemStack repair) {
		if (material.getRepairIngredient().test(repair)) { return true; }
		return super.isValidRepairItem(toRepair, repair);
	}

	/*
	 * Raise the damage on the stack.
	 */
	@Override
	public boolean hurtEnemy(ItemStack stack, LivingEntity attacked, LivingEntity wielder) {
		stack.hurtAndBreak(1, wielder, EquipmentSlot.MAINHAND);
		return true;
	}

	@Override
	public boolean mineBlock(ItemStack stack, Level world, BlockState state, BlockPos pos, LivingEntity entityLiving) {
		if (state.getDestroySpeed(world, pos) != 0) {
			stack.hurtAndBreak(2, entityLiving, EquipmentSlot.MAINHAND);
		}
		return true;
	}

	public double getAttackDamage() {
		return attackDamage;
	}

	/* how far the baton aims (the Z key, the command wheel and the line under the crosshair) */
	public int getRange() {
		return range;
	}

	@Override
	public InteractionResultHolder<ItemStack> use(Level world, Player player, InteractionHand hand) {
		ItemStack stack = player.getItemInHand(hand);
		if (world.isClientSide) {
			return new InteractionResultHolder<>(InteractionResult.SUCCESS, stack);
		}
		if (player.isShiftKeyDown()) {
			//TODO openGUI
		} else {
			HitResult pos = RayTraceUtils.getPlayerTarget(player, range, 0);
			if (pos != null && pos.getType() == HitResult.Type.ENTITY && ((EntityHitResult) pos).getEntity() instanceof NpcBase) {
				NpcBase npc = (NpcBase) ((EntityHitResult) pos).getEntity();
				if (npc.hasCommandPermissions(player.getUUID(), player.getName().getString())) {
					onNpcClicked(npc, stack);
				}
			}
		}
		return new InteractionResultHolder<>(InteractionResult.SUCCESS, stack);
	}

	@Override
	public void onKeyAction(Player player, ItemStack stack, ItemAltFunction altFunction) {
		//noop ...or...??
	}

	@Override
	public boolean onKeyActionClient(Player player, ItemStack stack, ItemAltFunction altFunction) {
		if (altFunction == ItemAltFunction.ALT_FUNCTION_1) {
			//the same rules the X command screen uses (BatonCommands), so the two cannot drift apart
			BatonMode mode = getMode(stack);
			HitResult hit = RayTraceUtils.getPlayerTarget(player, range, 0);
			BatonCommands.TargetKind kind = BatonCommands.kindOf(hit);
			String reason = BatonCommands.greyReason(mode, kind, BatonCommands.isWorksite(player.level(), hit), selectedCount(stack), hit);
			CommandType c = BatonCommands.commandFor(mode, kind);
			if (reason != null || c == null) {
				//Z says why it does nothing (it used to stay silent)
				player.displayClientMessage(Component.translatable(reason != null ? reason : "guistrings.npc.baton.screen.grey.aim_any").withStyle(net.minecraft.ChatFormatting.GOLD), true);
			} else {
				NpcCommand.handleCommandClient(c, BatonCommands.hitFor(mode, hit, player));
			}
		}
		//the command wheel has its own key (CommandWheelKey, "Command wheel" in Controls); the baton no longer
		//reacts to alt item function 2, so one press of X never does two things
		return false;
	}

	/* a wheel key bound to the same key as an alt item function takes that key over while the baton is in the
	 * main hand: the baton's own action for it and an off-hand item's action are skipped (one press, one thing) */
	@Override
	public boolean claimsKeyClient(Player player, ItemStack stack, ItemAltFunction altFunction) {
		return player.getMainHandItem() == stack && wheelKeyIs.test(altFunction);
	}

	/* client hook (installed by the client setup): true when the command wheel key is the key of that alt function */
	public static java.util.function.Predicate<ItemAltFunction> wheelKeyIs = f -> false;

	/* opens the command wheel on the client with the target captured at key down (CommandWheelKey calls this) */
	public void openCommandScreenClient(Player player, ItemStack stack, boolean alreadyReleased) {
		openCommandScreen.accept(stack, RayTraceUtils.getPlayerTarget(player, range, 0), alreadyReleased);
	}

	/* client hook (installed by the client setup): opens the command screen; the flag says the key was already let go */
	public static TriConsumer<ItemStack, HitResult, Boolean> openCommandScreen = (stack, hit, released) -> {};

	@FunctionalInterface
	public interface TriConsumer<A, B, C> {
		void accept(A a, B b, C c);
	}

	/* how many NPCs the baton has selected, loaded or not (the command screen's greying uses it) */
	public static int selectedCount(ItemStack stack) {
		return stack.isEmpty() || !(stack.getItem() instanceof ItemCommandBaton) ? 0 : CommandSet.loadFromStack(stack).ids.size();
	}

	/* UI prototype pictures (ui-explore /awglance batondemo): select these NPCs on the stack */
	public static void selectForDemo(ItemStack stack, List<? extends Entity> npcs) {
		CommandSet set = CommandSet.loadFromStack(stack);
		npcs.forEach(e -> set.ids.add(e.getUUID()));
		set.writeToStack(stack);
	}

	/*
	 * UI prototype (ui-explore): a newly crafted baton starts in Move, a harmless mode, instead of Clear Command. The mode
	 * is written into the new stack; a saved baton without a stored mode still reads as Clear Command, as before.
	 */
	public static final BatonMode NEW_BATON_MODE = BatonMode.MOVE;

	@Override
	public void onCraftedBy(ItemStack stack, Level level, Player player) {
		super.onCraftedBy(stack, level, player);
		setNewBatonMode(stack);
	}

	public static void setNewBatonMode(ItemStack stack) {
		if (!ItemTools.hasTag(stack) || !ItemTools.getTag(stack).contains("mode")) {
			ItemTools.setTagInfo(stack, "mode", StringTag.valueOf(NEW_BATON_MODE.getName()));
		}
	}

	public static BatonMode getModeOf(ItemStack stack) {
		return ((ItemCommandBaton) stack.getItem()).getMode(stack);
	}

	private void onNpcClicked(NpcBase npc, ItemStack stack) {
		CommandSet.loadFromStack(stack).onNpcClicked(npc, stack);
	}

	/*
	 * client hook (installed by AncientWarfareNPCClient): every entity the client level knows, 1.12
	 * WorldClient.loadedEntityList. Common code must not name ClientLevel.
	 */
	public static java.util.function.Function<Level, Iterable<Entity>> clientEntities = level -> java.util.Collections.emptyList();

	public static List<Entity> getCommandedEntities(Level world, ItemStack stack) {
		if (stack.isEmpty() || !(stack.getItem() instanceof ItemCommandBaton)) {
			return new ArrayList<>();
		}
		return CommandSet.loadFromStack(stack).getEntities(world);
	}

	@Override
	public boolean onScrollUp(Level world, Player player, ItemStack stack) {
		if (!world.isClientSide) {
			changeMode(getMode(stack).next(), player, stack);
		}
		return true;
	}

	@Override
	public boolean onScrollDown(Level world, Player player, ItemStack stack) {
		if (!world.isClientSide) {
			changeMode(getMode(stack).previous(), player, stack);
		}
		return true;
	}

	/*
	 * relies on NPCs transmitting their unique entity-id to client-side<br>
	 *
	 * @author Shadowmage
	 */
	private static class CommandSet {

		private Set<UUID> ids = new HashSet<>();

		private CommandSet() {
		}

		static CommandSet loadFromStack(ItemStack stack) {
			CommandSet set = new CommandSet();
			//noinspection ConstantConditions
			if (ItemTools.hasTag(stack) && ItemTools.getTag(stack).contains("entityList")) {
				set.readFromNBT(ItemTools.getTag(stack).getCompound("entityList"));
			}
			return set;
		}

		private void writeToStack(ItemStack stack) {
			ItemTools.setTagInfo(stack,"entityList", writeToNBT());
		}

		private void readFromNBT(CompoundTag tag) {
			ListTag entryList = tag.getList("entryList", Tag.TAG_COMPOUND);
			CompoundTag idTag;
			for (int i = 0; i < entryList.size(); i++) {
				idTag = entryList.getCompound(i);
				ids.add(idTag.getUUID("uuid"));
			}
		}

		private CompoundTag writeToNBT() {
			CompoundTag tag = new CompoundTag();
			ListTag entryList = new ListTag();
			CompoundTag idTag;
			for (UUID id : ids) {
				idTag = new CompoundTag();
				idTag.putUUID("uuid", id);
				entryList.add(idTag);
			}
			tag.put("entryList", entryList);

			return tag;
		}

		void onNpcClicked(NpcBase npc, ItemStack stack) {
			if (ids.contains(npc.getUUID())) {
				ids.remove(npc.getUUID());
			} else {
				ids.add(npc.getUUID());
			}
			validateEntities(npc.level());
			writeToStack(stack);
		}

		List<Entity> getEntities(Level world) {
			List<Entity> in = Lists.newArrayList();
			if (world instanceof ServerLevel) {
				ServerLevel worldServer = (ServerLevel) world;
				for (UUID id : ids) {
					Entity e = worldServer.getEntity(id);
					if (e != null) {
						in.add(e);
					}
				}
			} else if (world.isClientSide && !ids.isEmpty()) {
				//1.12 iterated WorldClient.loadedEntityList. The common Level only offers area queries, and an area query
				//walks every section column of its box (EntitySectionStorage.forEachAccessibleNonEmptySection), so a box
				//over the whole world costs millions of lookups per call; the client entry point supplies the entity list
				for (Entity entity : clientEntities.apply(world)) {
					if (ids.contains(entity.getUUID())) {
						in.add(entity);
					}
				}
			}
			return in;
		}

		/*
		 * should be called server side to clear out any old un-findable entity references.<br>
		 * should probably only be called on-right click, as operation may be costly
		 */
		private void validateEntities(Level world) {
			if (world instanceof ServerLevel) {
				ServerLevel worldServer = (ServerLevel) world;
				Iterator<UUID> it = ids.iterator();
				UUID id;
				while (it.hasNext()) {
					id = it.next();
					if (id == null || worldServer.getEntity(id) == null) {
						it.remove();
					}
				}
			}
		}
	}

	/* no chat line: the line under the crosshair shows the mode, and flashes when it changes */
	private void changeMode(BatonMode mode, Player player, ItemStack stack) {
		setMode(stack, mode);
	}

	public static void setMode(ItemStack stack, BatonMode mode) {
		ItemTools.setTagInfo(stack, "mode", StringTag.valueOf(mode.getName()));
	}

	private BatonMode getMode(ItemStack stack) {
		assert ItemTools.getTag(stack) != null;
		return ItemTools.hasTag(stack) ? BatonMode.fromName(ItemTools.getTag(stack).getString("mode")) : BatonMode.CLEAR_COMMAND;
	}

	public enum BatonMode {
		/*
		 * one list in one order, for sneak + scroll and the command wheel's layout: the modes that act on what you aim at,
		 * then those that act anywhere, Clear command last. Batons store the mode by name, so the order is free to change.
		 */
		ATTACK("attack", "guistrings.npc.baton.attack"),
		HEAL("heal", "guistrings.npc.baton.heal"),
		MOVE("move", "guistrings.npc.baton.move"),
		SET_HOME("setHome", "guistrings.npc.baton.set_home"),
		SET_UPKEEP("setUpkeep", "guistrings.npc.baton.set_upkeep"),
		ASSIGN_WORKSITE("assignWorksite", "guistrings.npc.baton.assign_worksite"),
		FOLLOW_ME("followMe", "guistrings.npc.baton.follow_me"),
		STOP_FOLLOWING("stopFollowing", "guistrings.npc.baton.stop_following"),
		CLEAR_HOME("clearHome", "guistrings.npc.baton.clear_home"),
		CLEAR_UPKEEP("clearUpkeep", "guistrings.npc.baton.clear_upkeep"),
		CLEAR_WORKSITE("clearWorksite", "guistrings.npc.baton.clear_worksite"),
		CLEAR_COMMAND("clear", "guistrings.npc.baton.clear");

		private String name;
		final String key;

		BatonMode(String name, String key) {
			this.name = name;
			this.key = key;
		}

		public String getTranslationKey() {
			return key;
		}

		public static BatonMode getDefault() {
			return CLEAR_COMMAND;
		}

		public BatonMode next() {
			int ordinal = ordinal() + 1;
			if (ordinal >= BatonMode.values().length) {
				ordinal = 0;
			}
			return BatonMode.values()[ordinal];
		}

		public BatonMode previous() {
			int ordinal = ordinal() - 1;
			if (ordinal < 0) {
				ordinal = BatonMode.values().length - 1;
			}
			return BatonMode.values()[ordinal];
		}

		private static final ImmutableMap<String, BatonMode> NAME_TO_MODE;

		static {
			ImmutableMap.Builder<String, BatonMode> builder = new ImmutableMap.Builder<>();
			for (BatonMode mode : values()) {
				builder.put(mode.name, mode);
			}
			NAME_TO_MODE = builder.build();
		}

		public static BatonMode fromName(String name) {
			return NAME_TO_MODE.getOrDefault(name, CLEAR_COMMAND);
		}

		@Nullable
		public static BatonMode byName(String name) {
			return NAME_TO_MODE.get(name);
		}

		public String getName() {
			return name;
		}
	}
}
