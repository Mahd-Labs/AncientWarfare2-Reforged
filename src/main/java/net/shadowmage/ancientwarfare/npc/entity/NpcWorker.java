package net.shadowmage.ancientwarfare.npc.entity;

import net.minecraft.world.entity.EntityType;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.InteractGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.HoeItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.shadowmage.ancientwarfare.npc.ai.RestrictOpenDoorGoal;
import net.shadowmage.ancientwarfare.core.interfaces.IWorkSite;
import net.shadowmage.ancientwarfare.core.interfaces.IWorkSite.WorkType;
import net.shadowmage.ancientwarfare.core.interfaces.IWorker;
import net.shadowmage.ancientwarfare.core.item.ItemHammer;
import net.shadowmage.ancientwarfare.core.item.ItemQuill;
import net.shadowmage.ancientwarfare.core.util.WorldTools;
import net.shadowmage.ancientwarfare.npc.ai.NpcAIDoor;
import net.shadowmage.ancientwarfare.npc.ai.NpcAIFleeHostiles;
import net.shadowmage.ancientwarfare.npc.ai.NpcAIFollowPlayer;
import net.shadowmage.ancientwarfare.npc.ai.NpcAIMoveHome;
import net.shadowmage.ancientwarfare.npc.ai.NpcAIWander;
import net.shadowmage.ancientwarfare.npc.ai.owned.NpcAIPlayerOwnedAlarmResponse;
import net.shadowmage.ancientwarfare.npc.ai.owned.NpcAIPlayerOwnedFindWorksite;
import net.shadowmage.ancientwarfare.npc.ai.owned.NpcAIPlayerOwnedFollowCommand;
import net.shadowmage.ancientwarfare.npc.ai.owned.NpcAIPlayerOwnedGetFood;
import net.shadowmage.ancientwarfare.npc.ai.owned.NpcAIPlayerOwnedIdleWhenHungry;
import net.shadowmage.ancientwarfare.npc.ai.owned.NpcAIPlayerOwnedRideHorse;
import net.shadowmage.ancientwarfare.npc.ai.owned.NpcAIPlayerOwnedWork;
import net.shadowmage.ancientwarfare.npc.ai.owned.NpcAIPlayerOwnedWorkRandom;
import net.shadowmage.ancientwarfare.npc.config.AWNPCStatics;
import net.shadowmage.ancientwarfare.npc.item.ItemWorkOrder;
import net.shadowmage.ancientwarfare.npc.orders.WorkOrder;

import javax.annotation.Nonnull;
import java.util.Collection;

public class NpcWorker extends NpcPlayerOwned implements IWorker {

	public BlockPos autoWorkTarget;
	/*
	 * The worksite this worker was assigned to with the command baton, no work order item
	 * needed. Saved as "assignedWorksite"; absent (1.0 saves) = none. Kept through repacking (
	 * written into the spawner item's data) and promotion. A real work order in the order slot comes first; the assignment replaces the automatic search.
	 */
	@javax.annotation.Nullable
	private BlockPos assignedWorksite;
	/* the dimension of the assignment ("assignedWorksiteDim"); absent = this NPC's dimension */
	@javax.annotation.Nullable
	private String assignedWorksiteDim;

	/* the assignment applies only in the dimension it was made in */
	public boolean isAssignmentInThisDimension() {
		return assignedWorksiteDim == null || assignedWorksiteDim.equals(level().dimension().location().toString());
	}

	public enum AssignResult {ASSIGNED, ASSIGNED_ORDER_FIRST, CANNOT_WORK, NOT_ALLOWED}

	@javax.annotation.Nullable
	public BlockPos getAssignedWorksite() {
		return assignedWorksite;
	}

	/* Assign to the worksite at pos, when this worker can work it and answers to its owner */
	public AssignResult assignWorksite(BlockPos pos, net.shadowmage.ancientwarfare.core.interfaces.IWorkSite site) {
		if (site.getOwner() != net.shadowmage.ancientwarfare.core.owner.Owner.EMPTY && !hasCommandPermissions(site.getOwner())) {
			return AssignResult.NOT_ALLOWED;
		}
		if (!canWorkAt(site.getWorkType())) {
			return AssignResult.CANNOT_WORK;
		}
		if (!pos.equals(assignedWorksite)) {
			forgetMoveOrderSpot();
		}
		assignedWorksite = pos.immutable();
		assignedWorksiteDim = level().dimension().location().toString();
		autoWorkTarget = ordersStack.isEmpty() && site.hasWork() ? assignedWorksite : null;
		return ordersStack.isEmpty() ? AssignResult.ASSIGNED : AssignResult.ASSIGNED_ORDER_FIRST;
	}

	/* the assignment travels in the spawner item when the NPC is repacked */
	@Override
	public void writeAdditionalItemData(CompoundTag tag) {
		super.writeAdditionalItemData(tag);
		if (assignedWorksite != null) {
			tag.putLong("assignedWorksite", assignedWorksite.asLong());
			if (assignedWorksiteDim != null) {
				tag.putString("assignedWorksiteDim", assignedWorksiteDim);
			}
		}
	}

	@Override
	public void readAdditionalItemData(CompoundTag tag) {
		super.readAdditionalItemData(tag);
		assignedWorksite = tag.contains("assignedWorksite") ? BlockPos.of(tag.getLong("assignedWorksite")) : null;
		assignedWorksiteDim = tag.contains("assignedWorksiteDim") ? tag.getString("assignedWorksiteDim") : null;
	}

	/* whether pos lies outside the range of this worker's town hall (unknown town hall: false) */
	public boolean isOutsideTownHallRange(BlockPos pos) {
		//a hall that is not loaded counts as reaching everything, as before
		return getTownHall().map(h -> !h.inArea(pos)).orElse(false);
	}

	public void clearAssignedWorksite() {
		if (assignedWorksite != null) {
			forgetMoveOrderSpot();
		}
		if (assignedWorksite != null && assignedWorksite.equals(autoWorkTarget)) {
			autoWorkTarget = null;
		}
		assignedWorksite = null;
		assignedWorksiteDim = null;
	}
	//improvement over 1.12 (config improvements.skip_unreachable_worksites): a worksite given up as unreachable, not saved
	public BlockPos unreachableWorkTarget;
	public int unreachableWorkTargetUntil;
	/* not saved: give-ups in a row at unreachableWorkTarget (the wait grows: 600, 1200, 2400 ticks) */
	public int unreachableWorkStrikes;
	/* not saved: the site assigned by the player that it gets no closer to (it keeps trying; the look-at panel and the
	 * worksite's status say it can't get there); null when it is not stuck */
	public BlockPos assignedCantReach;

	/* a new order or work list: a worksite given up as unreachable is tried again at once */
	@Override
	protected void forgetWorkWaits() {
		unreachableWorkTarget = null;
		unreachableWorkStrikes = 0;
		assignedCantReach = null;
	}
	private NpcAIPlayerOwnedWork workAI;

	/* the work AI (its covered spot in rain), GameTests */
	public NpcAIPlayerOwnedWork getWorkAI() {
		return workAI;
	}
	private NpcAIPlayerOwnedWorkRandom workRandomAI;

	public NpcWorker(EntityType<? extends NpcWorker> type, Level par1World) {
		super(type, par1World);
		this.goalSelector.addGoal(0, new FloatGoal(this));
		this.goalSelector.addGoal(0, new RestrictOpenDoorGoal(this));
		this.goalSelector.addGoal(0, new NpcAIDoor(this, true));
		this.goalSelector.addGoal(0, (horseAI = new NpcAIPlayerOwnedRideHorse(this)));
		this.goalSelector.addGoal(2, new NpcAIFollowPlayer(this));
		this.goalSelector.addGoal(2, new NpcAIPlayerOwnedFollowCommand(this));
		this.goalSelector.addGoal(3, new NpcAIFleeHostiles(this));
		this.goalSelector.addGoal(3, new NpcAIPlayerOwnedAlarmResponse(this));
		this.goalSelector.addGoal(4, new NpcAIPlayerOwnedGetFood(this));
		this.goalSelector.addGoal(5, new NpcAIPlayerOwnedIdleWhenHungry(this));
		//a worker without its tool fetches it from an armoury (beside idle-when-hungry)
		this.goalSelector.addGoal(5, fetchGearAI = new net.shadowmage.ancientwarfare.npc.ai.owned.NpcAIPlayerOwnedFetchGear(this));
		this.goalSelector.addGoal(6, (workAI = new NpcAIPlayerOwnedWork(this)));
		this.goalSelector.addGoal(7, (workRandomAI = new NpcAIPlayerOwnedWorkRandom(this)));
		this.goalSelector.addGoal(8, new NpcAIMoveHome(this, 50F, 3F, 30F, 3F));

		//post-100 -- used by delayed shared tasks (look at random stuff, wander)
		this.goalSelector.addGoal(101, new InteractGoal(this, Player.class, 3.0F, 1.0F));
		this.goalSelector.addGoal(102, new NpcAIWander(this));
		this.goalSelector.addGoal(103, new LookAtPlayerGoal(this, Mob.class, 8.0F));

		this.targetSelector.addGoal(0, new NpcAIPlayerOwnedFindWorksite(this));
	}

	/* the class fixed by the spawner; a legacy worker (no class) is what its tool makes it */
	@Override
	public String getNpcSubType() {
		String npcClass = getNpcClass();
		return npcClass.isEmpty() ? NpcClasses.classOf(getMainHandItem(), getNpcType()) : npcClass;
	}

	public void handleWorksiteBroadcast(IWorkSite site, BlockPos pos) {

	}

	@Override
	public String getNpcType() {
		return "worker";
	}

	@Override
	public float getWorkEffectiveness(WorkType type) {
		if (canWorkAt(type)) {
			float effectiveness = 1.f + this.getLevelingStats().getEffectiveLevel() * 0.05F; //banked + current

			Item item = getMainHandItem().getItem();
			//Port notes: 1.12 ItemTool and ItemHoe branches; both are TieredItem in 1.21 (same efficiency numbers)
			if (item instanceof net.minecraft.world.item.TieredItem) {
				effectiveness += ((net.minecraft.world.item.TieredItem) item).getTier().getSpeed() * 0.05f;
			} else if (item instanceof ItemHammer) {
				effectiveness += ((ItemHammer) item).getMaterial().getSpeed() * 0.05f;
			} else if (item instanceof ItemQuill) {
				effectiveness += ((ItemQuill) item).getMaterial().getSpeed() * 0.05f;
			}
			return effectiveness * (float) NpcTiers.getStepMultiplier(getTier());//exactly 1 for tier 1
		}
		return 0.F;
	}

	@Override
	public boolean shouldSleep() {
		WorkOrder order = WorkOrder.getWorkOrder(ordersStack);
		if (order == null || !order.isNightShift()) {
			return super.shouldSleep();
		}

		return WorldTools.isDaytimeInDimension(level());
	}

	@Override
	public double getWorkRangeSq() {
		return AWNPCStatics.npcActionRange * AWNPCStatics.npcActionRange;
	}

	@Override
	public boolean canWorkAt(WorkType type) {
		return type == getWorkTypeFromEquipment();
	}

	@Override
	public boolean isValidOrdersStack(ItemStack stack) {
		return !stack.isEmpty() && stack.getItem() instanceof ItemWorkOrder;
	}

	protected WorkType getWorkTypeFromEquipment() {
		return workTypeOf(getMainHandItem());
	}

	/* the tool word a worksite of this type needs ("hoe"), or null for a type no worksite asks a tool for */
	@javax.annotation.Nullable
	public static String toolKey(WorkType type) {
		return switch (type) {
			case FARMING -> "guistrings.npc.tool.hoe";
			case FORESTRY -> "guistrings.npc.tool.axe";
			case MINING -> "guistrings.npc.tool.pickaxe";
			case CRAFTING -> "guistrings.npc.tool.hammer";
			default -> null;
		};
	}

	/* the job a main-hand item gives a worker (NONE: an empty hand or no work tool); the screens ask it on the client */
	public static WorkType workTypeOf(ItemStack stack) {
		if (!stack.isEmpty()) {
			if (stack.getItem() instanceof HoeItem) {
				return WorkType.FARMING;
			} else {
				Collection<String> tools = NpcBase.getToolClasses(stack);
				if (tools.contains("axe")) {
					return WorkType.FORESTRY;
				} else if (tools.contains("pickaxe")) {
					return WorkType.MINING;
				} else if (tools.contains("hammer")) {
					return WorkType.CRAFTING;
				} else if (tools.contains("quill")) {
					return WorkType.RESEARCH;
				}
			}
		}
		return WorkType.NONE;
	}

	@Override
	public void onOrdersInventoryChanged() {
		forgetWorkWaits();
		this.workAI.onOrdersChanged();
	}

	@Override
	public void readAdditionalSaveData(CompoundTag tag) {
		super.readAdditionalSaveData(tag);
		if (tag.contains("workAI")) {
			workAI.readFromNBT(tag.getCompound("workAI"));
		}
		if (tag.contains("workRandomAI")) {
			workRandomAI.readFromNBT(tag.getCompound("workRandomAI"));
		}
		assignedWorksite = tag.contains("assignedWorksite") ? BlockPos.of(tag.getLong("assignedWorksite")) : null;
		assignedWorksiteDim = tag.contains("assignedWorksiteDim") ? tag.getString("assignedWorksiteDim") : null;
	}

	@Override
	public void addAdditionalSaveData(CompoundTag tag) {
		super.addAdditionalSaveData(tag);
		tag.put("workAI", workAI.writeToNBT(new CompoundTag()));
		tag.put("workRandomAI", workRandomAI.writeToNBT(new CompoundTag()));
		if (assignedWorksite != null) {
			tag.putLong("assignedWorksite", assignedWorksite.asLong());
			if (assignedWorksiteDim != null) {
				tag.putString("assignedWorksiteDim", assignedWorksiteDim);
			}
		}
	}

}
