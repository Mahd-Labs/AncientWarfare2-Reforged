package net.shadowmage.ancientwarfare.npc.entity;

import net.minecraft.resources.ResourceKey;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.items.IItemHandler;
import net.shadowmage.ancientwarfare.core.util.WorldTools;
import net.shadowmage.ancientwarfare.npc.AncientWarfareNPC;
import net.shadowmage.ancientwarfare.npc.ai.AIHelper;
import net.shadowmage.ancientwarfare.npc.ai.owned.NpcAIPlayerOwnedRideHorse;
import net.shadowmage.ancientwarfare.npc.config.AWNPCStatics;
import net.shadowmage.ancientwarfare.npc.entity.faction.NpcFaction;
import net.shadowmage.ancientwarfare.npc.init.AWNPCSounds;
import net.shadowmage.ancientwarfare.npc.npc_command.NpcCommand.Command;
import net.shadowmage.ancientwarfare.npc.npc_command.NpcCommand.CommandType;
import net.shadowmage.ancientwarfare.npc.orders.UpkeepOrder;
import net.shadowmage.ancientwarfare.npc.registry.NpcDefault;
import net.shadowmage.ancientwarfare.npc.registry.NpcDefaultsRegistry;
import net.shadowmage.ancientwarfare.npc.tile.TileTownHall;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.Optional;

@SuppressWarnings({"squid:MaximumInheritanceDepth", "squid:S2160"})
public abstract class NpcPlayerOwned extends NpcBase implements IKeepFood {
	private static final String COMMAND_TAG = "command";
	private static final String TOWN_HALL_TAG = "townHall";
	private static final String UPKEEP_POS_TAG = "upkeepPos";
	public boolean isAlarmed = false;

	private Command playerIssuedCommand = Command.NONE;
	/* the target of the player's last attack order (baton), not saved: a medic that stays near obeys it */
	@javax.annotation.Nullable
	private LivingEntity orderedTarget;

	public boolean isOrderedTarget(@javax.annotation.Nullable LivingEntity target) {
		return target != null && target == orderedTarget && target.isAlive();
	}
	private int foodValueRemaining = 0;

	NpcAIPlayerOwnedRideHorse horseAI;

	private BlockPos townHallPosition;
	private BlockPos upkeepAutoBlock;

	/* the per-NPC "Use armoury" switch: off, no armoury gives, swaps or takes anything for it (absent in a save = on) */
	private boolean useArmoury = true;
	/* the fetch goal's state, not saved: no new trip before this game time (-1: none), and why it waits */
	public long armouryCooldownUntil = -1;
	/* the game time of the last upgrade look or trip (saved; -1: none yet); Upgrades switched on after it looks past the "no stock" wait */
	public long lastUpgradeTick = -1;
	/*
	 * not saved: an equipment slot changed (by any route: the screen, a break, a pickup, the armoury, a command); the next
	 * idle check looks for a fetch and an upgrade at once, past the "no stock" cooldown
	 */
	public boolean gearChanged;
	/* not saved: how many looks a gear change started (checks: a hand-out must cause at most one more) */
	public int gearLooks;
	/* the armoury trip goal, for the hunger goals to ask (null for NPCs without one) */
	@javax.annotation.Nullable
	public net.shadowmage.ancientwarfare.npc.ai.owned.NpcAIPlayerOwnedFetchGear fetchGearAI;
	private static final String LAST_UPGRADE_TAG = "lastUpgradeTick";
	public boolean armouryUnreachable;
	/*
	 * not saved: the cooldown is a wait for stock, and this is the serving warehouses' gear lists when it began
	 * (NpcAIPlayerOwnedFetchGear.stockStamp); a change ends the wait. NO_STOCK_WAIT: the cooldown is no stock wait.
	 */
	public long stockWaitStamp = NO_STOCK_WAIT;
	public static final long NO_STOCK_WAIT = Long.MIN_VALUE;
	/* not saved: when "can't reach" was set (an armoury placed or linked after it clears it) */
	public long armouryUnreachableSince = -1;
	/* not saved: where it stood when marked "can't reach"; carried more than 4 blocks from there (not by its own steps), it tries again */
	@javax.annotation.Nullable
	public BlockPos unreachableFrom;
	/* not saved: how far it was moved since unreachableFrom by anything but its own steps (carried, riding, teleported); its own
	 * wandering does not count. unreachableShiftFrom is the unreachableFrom this sum belongs to, unreachableLastPos last tick's spot */
	private Vec3 unreachableShift = Vec3.ZERO;
	@javax.annotation.Nullable
	private BlockPos unreachableShiftFrom;
	@javax.annotation.Nullable
	private Vec3 unreachableLastPos;
	/* a move of more than this in one tick (squared) is not its own step */
	private static final double OWN_STEP_SQ = 1D;
	/* not saved: "can't reach" marks in a row (the wait grows with them); 0 after a trip that arrived, a gear change, an armoury placed or linked */
	public int unreachableStrikes;
	/* not saved: failed answers of another NPC's armoury turn taken in a row; after a few it tries itself (0 when it tries or gets there) */
	public int turnFailuresCopied;
	/* not saved: the follow-fetch look (FetchGear.followFetchArmoury) */
	public long followFetchNextLook;
	/* not saved: how many follow-fetch stock looks were made (checks: at most one per check interval) */
	public int followFetchLooks;
	/* not saved: how many enemy scans the follow-fetch made (checks: none while no trip would start) */
	public int enemyScans;
	@javax.annotation.Nullable
	public net.minecraft.core.BlockPos followFetchAt;
	/* not saved: where its last Move or Attack-area order sent it (an armoury trip after it comes back there); a new order clears it */
	@javax.annotation.Nullable
	public net.minecraft.core.BlockPos moveOrderSpot;
	private static final String USE_ARMOURY_TAG = "useArmoury";

	public boolean getUseArmoury() {
		return useArmoury;
	}

	public void setUseArmoury(boolean useArmoury) {
		this.useArmoury = useArmoury;
		if (useArmoury) {
			//switched on: it may go at the next check
			armouryCooldownUntil = -1;
			armouryUnreachable = false;
		}
	}

	/* the switch is kept by a repack too: a guard the player equips by hand stays so */
	@Override
	public void writeAdditionalItemData(CompoundTag tag) {
		super.writeAdditionalItemData(tag);
		tag.putBoolean(USE_ARMOURY_TAG, useArmoury);
	}

	@Override
	public void readAdditionalItemData(CompoundTag tag) {
		super.readAdditionalItemData(tag);
		useArmoury = !tag.contains(USE_ARMOURY_TAG) || tag.getBoolean(USE_ARMOURY_TAG);
	}

	public NpcPlayerOwned(EntityType<? extends NpcPlayerOwned> type, Level par1World) {
		super(type, par1World);
		NpcDefault npcDefault = NpcDefaultsRegistry.getOwnedNpcDefault(this);
		npcDefault.applyPathSettings((GroundPathNavigation) getNavigation());
		npcDefault.applyAttributes(this);
		java.util.Arrays.fill(armorDropChances, 1.f);
		java.util.Arrays.fill(handDropChances, 1.f);
	}

	@Override
	public int getMaxFallDistance() {
		return super.getMaxFallDistance() - 1;
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource damageSourceIn) {
		return isFemale() || getSkinSettings().isAlexModel() ? AWNPCSounds.HUMAN_FEMALE_HURT.get() : AWNPCSounds.HUMAN_HURT.get();
	}

	@Override
	protected SoundEvent getDeathSound() {
		return isFemale() || getSkinSettings().isAlexModel() ? AWNPCSounds.HUMAN_FEMALE_DEATH.get() : AWNPCSounds.HUMAN_HURT.get();
	}

	@Override
	public void die(DamageSource source) {
		if (!level().isClientSide) {
			if (horseAI != null) {
				horseAI.onKilled();
			}
			validateTownHallPosition();
			getTownHall().ifPresent(townHall -> townHall.handleNpcDeath(this, source));
		}
		super.die(source);
	}

	@Override
	protected void onRepack() {
		super.onRepack();
		if (horseAI != null) {
			horseAI.onKilled();
		}
	}

	@Override
	public final int getArmorValueOverride() {
		return -1;
	}

	@Override
	public final int getAttackDamageOverride() {
		return -1;
	}

	private void setTownHallPosition(BlockPos pos) {
		townHallPosition = pos;
	}

	@Override
	public Optional<BlockPos> getTownHallPosition() {
		return Optional.ofNullable(townHallPosition);
	}

	/* the town hall bed search stays inside the town hall's range, at most TOWN_HALL_BED_RANGE */
	@Override
	protected int getTownHallBedRange() {
		return getTownHall().map(t -> Math.min(t.getRange(), TOWN_HALL_BED_RANGE)).orElse(TOWN_HALL_BED_RANGE);
	}

	/* the default home sits on a town hall that still stands (loaded and present); unloaded counts as standing */
	private boolean homeIsAStandingTownHall() {
		BlockPos home = getRestrictCenter();
		if (!level().isLoaded(home)) {
			return true;
		}
		Optional<TileTownHall> hall = WorldTools.getTile(level(), home, TileTownHall.class);
		//addition: the hall must still reach this NPC with its range (a repacked NPC placed in another town)
		return hall.isPresent() && hall.get().inArea(getX(), getY(), getZ());
	}

	public Optional<TileTownHall> getTownHall() {
		return getTownHallPosition().flatMap(p -> WorldTools.getTile(level(), p, TileTownHall.class));
	}

	public void handleTownHallBroadcast(BlockPos position) {
		validateTownHallPosition();
		boolean knewTownHall = getTownHallPosition().isPresent();
		Optional<BlockPos> townHallPos = getTownHallPosition();
		if (townHallPos.isPresent()) {
			BlockPos pos = townHallPos.get();
			double curDist = getDistanceSq(pos.getX() + 0.5d, pos.getY(), pos.getZ() + 0.5d);
			double newDist = getDistanceSq(position.getX() + 0.5d, position.getY(), position.getZ() + 0.5d);
			if (newDist < curDist) {
				setTownHallPosition(position);
				if (upkeepAutoBlock == null || upkeepAutoBlock.equals(pos)) {
					setUpkeepAutoPosition(position);
				}
			}
		} else {
			setTownHallPosition(position);
			if (upkeepAutoBlock == null) {
				setUpkeepAutoPosition(position);
			}
		}
		// (un)set alarmed status
		isAlarmed = getTownHall().map(t -> t.alarmActive).orElse(false);
		//a default (never player-set) home moves to the town hall the NPC now knows
		Optional<BlockPos> townHall = getTownHallPosition();
		//the first town hall learned stays the default home until it is gone; a nearer one does not move
		//the home back and forth (the town hall for food still follows the nearest, as in 1.0)
		if (!isHomeSetByPlayer() && usesTownHallAsDefaultHome() && townHall.isPresent() && (!hasRestriction() || !townHall.get().equals(getRestrictCenter()))
				&& (!knewTownHall || !hasRestriction() || !homeIsAStandingTownHall())) {
			restrictTo(townHall.get(), getHomeRange());
			forgetMoveOrderSpot(); //the default home moved
		}
	}

	private void validateTownHallPosition() {
		Optional<BlockPos> townHallPos = getTownHallPosition();
		if (!townHallPos.isPresent()) {
			return;
		}
		BlockPos pos = townHallPos.get();
		if (!level().isLoaded(pos)) {
			return;
		}//cannot validate, unloaded...assume good
		Optional<TileTownHall> te = WorldTools.getTile(level(), pos, TileTownHall.class);
		if (te.isPresent() && hasCommandPermissions(te.get().getOwner())) {
			return;
		}
		setTownHallPosition(null);
	}

	/*
	 * Returns the currently following player-issues command, or null if none
	 */
	public Command getCurrentCommand() {
		return playerIssuedCommand;
	}

	/*
	 * input path from command baton - default implementation for player-owned NPC is to set current command==input command and then let AI do the rest
	 */
	/* workers forget a worksite given up as unreachable (NpcWorker) */
	protected void forgetWorkWaits() {
	}

	@Override
	protected void forgetMoveOrderSpot() {
		moveOrderSpot = null;
	}

	public void handlePlayerCommand(Command cmd) {
		if (cmd.isGuardOf(this)) {
			return; //an NPC cannot guard itself: refused, its old order stays
		}
		//any new order ends the old attack order (an attack order sets it again below), the spot of a finished Move and a
		//Heal order
		orderedTarget = null;
		moveOrderSpot = null;
		forgetHealOrder();
		//a new order is a new place to try from: "can't reach the armoury" ends, and a worksite given up is tried again
		net.shadowmage.ancientwarfare.npc.ai.owned.NpcAIPlayerOwnedFetchGear.clearUnreachable(this);
		forgetWorkWaits();
		if (cmd.type == CommandType.ATTACK) {
			handleAttackCommand(cmd);
			return;
		}
		if (cmd.type == CommandType.HEAL) {
			//kept by the medic's heal goal, not as a standing order
			takeHealOrder(cmd.getEntityTarget(level()));
			setPlayerCommand(Command.NONE);
			return;
		}
		setPlayerCommand(cmd);
	}

	/* a baton Heal order at target: true when this NPC takes it (medics, NpcCombat) */
	protected boolean takeHealOrder(@javax.annotation.Nullable Entity target) {
		return false;
	}

	protected void forgetHealOrder() {
	}

	private void handleAttackCommand(Command cmd) {
		Entity e = cmd.getEntityTarget(level());
		if (e instanceof LivingEntity) {
			LivingEntity elb = (LivingEntity) e;
			if (canTarget(elb))//only attacked allowed targets
			{
				setTarget(elb);
				orderedTarget = elb;
			}
		}
		setPlayerCommand(Command.NONE);
	}

	public void setPlayerCommand(Command cmd) {
		this.playerIssuedCommand = cmd;
	}

	@Override
	public boolean isHostileTowards(Entity entityTarget) {
		if ((entityTarget instanceof NpcPlayerOwned) || (entityTarget instanceof Player)) {
			return !getOwner().isOwnerOrSameTeamOrFriend(entityTarget);
		} else if (entityTarget instanceof NpcFaction) {
			return ((NpcFaction) entityTarget).isHostileTowards(this); // hostility is based on faction standing
		}
		return NpcDefaultsRegistry.getOwnedNpcDefault(this).isTarget(entityTarget) || AIHelper.isAdditionalEntityToTarget(entityTarget);
	}

	@Override
	public boolean canTarget(Entity e) {
		// don't let npcs target their own teams npcs/players
		return !getOwner().isOwnerOrSameTeamOrFriend(e) && e instanceof LivingEntity;
	}

	@Override
	public boolean canBeAttackedBy(Entity e) {
		return !getOwner().isOwnerOrSameTeamOrFriend(e);
	}

	@Override
	public int getFoodRemaining() {
		return foodValueRemaining;
	}

	@Override
	public void setFoodRemaining(int food) {
		this.foodValueRemaining = food;
	}

	@Override
	public Optional<BlockPos> getUpkeepPoint() {
		return UpkeepOrder.getUpkeepOrder(upkeepStack).map(UpkeepOrder::getUpkeepPosition).orElse(Optional.ofNullable(upkeepAutoBlock));
	}

	@Override
	public void setUpkeepAutoPosition(BlockPos pos) {
		if (!java.util.Objects.equals(upkeepAutoBlock, pos)) {
			forgetMoveOrderSpot();
		}
		upkeepAutoBlock = pos;
	}

	@Override
	public Direction getUpkeepBlockSide() {
		return UpkeepOrder.getUpkeepOrder(upkeepStack).map(UpkeepOrder::getUpkeepBlockSide).orElse(Direction.DOWN);
	}

	@Override
	public ResourceKey<Level> getUpkeepDimensionId() {
		return UpkeepOrder.getUpkeepOrder(upkeepStack).map(UpkeepOrder::getUpkeepDimension).orElse(level().dimension());
	}

	@Override
	public int getUpkeepAmount() {
		return UpkeepOrder.getUpkeepOrder(upkeepStack).map(UpkeepOrder::getUpkeepAmount).orElse(AWNPCStatics.npcDefaultUpkeepWithdraw);
	}

	@Override
	protected boolean tryCommand(Player player) {
		if (hasCommandPermissions(player.getUUID(), player.getName().getString())) {
			return super.tryCommand(player);
		}
		//a creative player who is not the owner or on its team may open the screen (to promote for free), nothing more:
		//no follow toggle (sneak), no baton; the screen's other controls check command permission themselves
		if (player.isCreative() && !player.isShiftKeyDown() && net.shadowmage.ancientwarfare.core.util.EntityTools.getItemFromEitherHand(player, net.shadowmage.ancientwarfare.npc.item.ItemCommandBaton.class).isEmpty()) {
			if (!level().isClientSide) {
				net.shadowmage.ancientwarfare.npc.container.ContainerNpcInventory.openedToPromote(() -> {
					openGUI(player);
					return null;
				});
			}
			return true;
		}
		return false;
	}

	@Override
	protected void dropCustomDeathLoot(net.minecraft.server.level.ServerLevel serverLevel, DamageSource source, boolean wasRecentlyHit) {
		for (EquipmentSlot slot : EquipmentSlot.values()) {
			if (slot == EquipmentSlot.BODY) {
				continue;
			}
			ItemStack itemstack = this.getItemBySlot(slot);
			if (!itemstack.isEmpty()) {
				this.spawnAtLocation(itemstack);
			}
			setItemSlot(slot, ItemStack.EMPTY);
		}
		if (!AWNPCStatics.persistOrdersOnDeath) {
			if (!ordersStack.isEmpty()) {
				spawnAtLocation(ordersStack);
			}
			if (!upkeepStack.isEmpty()) {
				spawnAtLocation(upkeepStack);
			}
			ordersStack = ItemStack.EMPTY;
			upkeepStack = ItemStack.EMPTY;
		}
	}

	public boolean withdrawFood(IItemHandler handler) {
		int amount = getUpkeepAmount() - getFoodRemaining();
		if (amount <= 0) {
			return true;
		}
		ItemStack stack;
		int val;
		int eaten = 0;
		for (int slot = 0; slot < handler.getSlots(); slot++) {
			stack = handler.getStackInSlot(slot);
			val = AncientWarfareNPC.statics.getFoodValue(stack);
			if (val <= 0) {
				continue;
			}
			while (eaten < amount && !stack.isEmpty()) {
				/*
				 * Improvement over 1.12 (config improvements.upkeep_counts_only_taken_food): 1.12 tests the stack it read
				 * before extracting. An ItemStackHandler (town hall, most mod inventories) replaces its stack on extraction,
				 * so that test never fails and one food item fills the whole food bar. Counted here: only what was removed.
				 */
				ItemStack taken = handler.extractItem(slot, 1, false);
				if (AWNPCStatics.improvedUpkeepCounting && taken.isEmpty()) {
					break;
				}
				eaten += val;
			}
		}
		setFoodRemaining(getFoodRemaining() + eaten);
		return getFoodRemaining() >= getUpkeepAmount();
	}

	@Override
	protected boolean processInteract(Player player, InteractionHand hand) {
		if (getFoodRemaining() < getUpkeepAmount()) {
			int value = AncientWarfareNPC.statics.getFoodValue(player.getItemInHand(hand));
			if (value > 0) {
				if (!level().isClientSide) {
					player.getItemInHand(hand).shrink(1);
				}
				foodValueRemaining += value;
				return true;
			}
		}
		return super.processInteract(player, hand);
	}

	@Override
	public void aiStep() {
		super.aiStep();
		if (foodValueRemaining > 0 && !isSleeping()) {
			foodValueRemaining--;
		}
		if (!level().isClientSide) {
			checkMovedWhileUnreachable();
		}
	}

	/*
	 * Moved more than 4 blocks from where it could not reach the armoury by something other than its own steps (carried,
	 * riding, teleported): it tries again. Its own wandering and walking home do not count, or every waiting NPC that wanders
	 * would try again every few seconds. Checked here, not in the fetch goal, because another goal (going home) may hold
	 * movement so the fetch goal is not even asked.
	 */
	private void checkMovedWhileUnreachable() {
		if (!armouryUnreachable || unreachableFrom == null) {
			unreachableShiftFrom = null;
			unreachableLastPos = null;
			return;
		}
		Vec3 pos = position();
		if (unreachableShiftFrom != unreachableFrom) {
			unreachableShiftFrom = unreachableFrom;
			unreachableShift = Vec3.ZERO;
			unreachableLastPos = pos;
			return;
		}
		if (unreachableLastPos != null) {
			Vec3 step = pos.subtract(unreachableLastPos);
			if (isPassenger() || step.lengthSqr() > OWN_STEP_SQ) {
				unreachableShift = unreachableShift.add(step);
			}
		}
		unreachableLastPos = pos;
		double moved = net.shadowmage.ancientwarfare.npc.ai.owned.NpcAIPlayerOwnedFetchGear.UNREACHABLE_MOVED;
		if (unreachableShift.lengthSqr() > moved * moved) {
			net.shadowmage.ancientwarfare.npc.ai.owned.NpcAIPlayerOwnedFetchGear.clearUnreachable(this);
		}
	}

	@Override
	public Entity changeDimension(net.minecraft.world.level.portal.DimensionTransition dimensionIn) {
		this.townHallPosition = null;
		this.upkeepAutoBlock = null;
		return super.changeDimension(dimensionIn);
	}

	@Override
	public void readAdditionalSaveData(CompoundTag tag) {
		super.readAdditionalSaveData(tag);
		foodValueRemaining = tag.getInt("foodValue");
		if (tag.contains(COMMAND_TAG)) {
			playerIssuedCommand = new Command(tag.getCompound(COMMAND_TAG));
			if (playerIssuedCommand.isSavedGuardOf(getUUID())) {
				playerIssuedCommand = Command.NONE; //a Guard order on itself (allowed before) is no order
			}
		}
		if (tag.contains(TOWN_HALL_TAG)) {
			townHallPosition = BlockPos.of(tag.getLong(TOWN_HALL_TAG));
		}
		if (tag.contains(UPKEEP_POS_TAG)) {
			upkeepAutoBlock = BlockPos.of(tag.getLong(UPKEEP_POS_TAG));
		}
		useArmoury = !tag.contains(USE_ARMOURY_TAG) || tag.getBoolean(USE_ARMOURY_TAG);
		lastUpgradeTick = tag.contains(LAST_UPGRADE_TAG) ? tag.getLong(LAST_UPGRADE_TAG) : -1;
		onOrdersInventoryChanged();
	}

	@Override
	public void addAdditionalSaveData(CompoundTag tag) {
		super.addAdditionalSaveData(tag);
		tag.putInt("foodValue", foodValueRemaining);
		if (playerIssuedCommand != Command.NONE) {
			tag.put(COMMAND_TAG, playerIssuedCommand.writeToNBT(new CompoundTag()));
		}
		if (townHallPosition != null) {
			tag.putLong(TOWN_HALL_TAG, townHallPosition.asLong());
		}
		if (upkeepAutoBlock != null) {
			tag.putLong(UPKEEP_POS_TAG, upkeepAutoBlock.asLong());
		}
		if (lastUpgradeTick >= 0) {
			tag.putLong(LAST_UPGRADE_TAG, lastUpgradeTick);
		}
		tag.putBoolean(USE_ARMOURY_TAG, useArmoury);
	}

}
