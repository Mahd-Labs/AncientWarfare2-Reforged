package net.shadowmage.ancientwarfare.npc.entity;

import net.minecraft.world.entity.EntityType;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.InteractGoal;
import net.minecraft.world.entity.monster.RangedAttackMob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.shadowmage.ancientwarfare.npc.ai.RestrictOpenDoorGoal;
import com.google.common.base.Predicate;
import net.shadowmage.ancientwarfare.npc.ai.NpcAIAttackMeleeLongRange;
import net.shadowmage.ancientwarfare.npc.ai.NpcAIAttackNearest;
import net.shadowmage.ancientwarfare.npc.ai.NpcAIDistressResponse;
import net.shadowmage.ancientwarfare.npc.ai.NpcAIDoor;
import net.shadowmage.ancientwarfare.npc.ai.NpcAIFollowPlayer;
import net.shadowmage.ancientwarfare.npc.ai.NpcAIHurt;
import net.shadowmage.ancientwarfare.npc.ai.NpcAIMedicBase;
import net.shadowmage.ancientwarfare.npc.ai.NpcAIMoveHome;
import net.shadowmage.ancientwarfare.npc.ai.NpcAIWander;
import net.shadowmage.ancientwarfare.npc.ai.NpcAIWatchClosest;
import net.shadowmage.ancientwarfare.npc.ai.owned.NpcAIOwnerHurtByTarget;
import net.shadowmage.ancientwarfare.npc.ai.owned.NpcAIOwnerHurtTarget;
import net.shadowmage.ancientwarfare.npc.ai.owned.NpcAIPlayerOwnedAlarmResponse;
import net.shadowmage.ancientwarfare.npc.ai.owned.NpcAIPlayerOwnedAttackRanged;
import net.shadowmage.ancientwarfare.npc.ai.owned.NpcAIPlayerOwnedCommander;
import net.shadowmage.ancientwarfare.npc.ai.owned.NpcAIPlayerOwnedFollowCommand;
import net.shadowmage.ancientwarfare.npc.ai.owned.NpcAIPlayerOwnedGetFood;
import net.shadowmage.ancientwarfare.npc.ai.owned.NpcAIPlayerOwnedIdleWhenHungry;
import net.shadowmage.ancientwarfare.npc.ai.owned.NpcAIPlayerOwnedPatrol;
import net.shadowmage.ancientwarfare.npc.ai.owned.NpcAIPlayerOwnedRideHorse;
import net.shadowmage.ancientwarfare.npc.config.AWNPCStatics;
import net.shadowmage.ancientwarfare.npc.item.ItemCombatOrder;
import net.shadowmage.ancientwarfare.npc.item.ItemCommandBaton;


@SuppressWarnings({"squid:MaximumInheritanceDepth", "squid:S2160"})
public class NpcCombat extends NpcPlayerOwned implements RangedAttackMob {
	private static final String PATROL_AI_TAG = "patrolAI";
	private final NpcAIAttackMeleeLongRange meleeAI;
	private final Goal arrowAI;
	private final NpcAIPlayerOwnedPatrol patrolAI;

	private NpcBase distressedTarget;
	private static final String QUIVER_TAG = "quiver";
	/* plain arrows carried (archers; filled at an armoury); may stay above the capacity after a lower tier is set */
	private int quiver;
	/* the delay the ranged goal sets after the last shot (35 for a real arrow, the config's for a free one) */
	private int lastShotDelay = ArcherAmmo.ARROW_SHOT_DELAY;
	/* a capital recruit's ability: the goal, its counters (not saved) and the home range goal Charge reads */
	private final net.shadowmage.ancientwarfare.npc.ai.owned.NpcAIRecruitAbility abilityAI;
	private final net.shadowmage.ancientwarfare.npc.recruit.RecruitAbilityState abilityState = new net.shadowmage.ancientwarfare.npc.recruit.RecruitAbilityState();
	private final NpcAIMoveHome moveHomeAI;

	@SuppressWarnings("squid:S4738")
	public NpcCombat(EntityType<? extends NpcCombat> type, Level par1World) {
		super(type, par1World);
		meleeAI = new NpcAIAttackMeleeLongRange(this);
		arrowAI = new NpcAIPlayerOwnedAttackRanged(this);
		horseAI = new NpcAIPlayerOwnedRideHorse(this);
		patrolAI = new NpcAIPlayerOwnedPatrol(this);

		//noinspection Guava
		Predicate<Entity> selector = this::isHostileTowards;

		goalSelector.addGoal(0, new FloatGoal(this));
		goalSelector.addGoal(0, new RestrictOpenDoorGoal(this));
		goalSelector.addGoal(0, new NpcAIDoor(this, true));
		goalSelector.addGoal(0, horseAI);
		goalSelector.addGoal(1, new NpcAIPlayerOwnedFollowCommand(this));
		goalSelector.addGoal(2, new NpcAIPlayerOwnedGetFood(this));
		goalSelector.addGoal(3, new NpcAIPlayerOwnedIdleWhenHungry(this));

		//3==NpcAIShieldBlock
		goalSelector.addGoal(5, new NpcAIFollowPlayer(this));
		goalSelector.addGoal(6, new NpcAIPlayerOwnedAlarmResponse(this));

		//6--empty....
		//7==combat task, inserted from onweaponinventoryupdated
		NpcAIMedicBase<NpcCombat> medicAI = new NpcAIMedicBase<>(this);
		if (net.shadowmage.ancientwarfare.npc.config.AWNPCStatics.improvedMedicStaysNear) {
			//improvement (config improvements.medic_stays_near): healing comes before the combat task (melee / ranged,
			//added at 4 in onWeaponInventoryChanged), and the medic stays near where it stood; 1.12 had the heal goal at 8
			goalSelector.addGoal(3, medicAI);
			goalSelector.addGoal(3, new net.shadowmage.ancientwarfare.npc.ai.NpcAIMedicStayNear(this, medicAI));
		} else {
			goalSelector.addGoal(8, medicAI);
		}
		//an idle NPC fetches gear for its empty slots from an armoury (the free priority 7)
		goalSelector.addGoal(7, fetchGearAI = new net.shadowmage.ancientwarfare.npc.ai.owned.NpcAIPlayerOwnedFetchGear(this));
		goalSelector.addGoal(8, new NpcAIDistressResponse(this));
		goalSelector.addGoal(9, patrolAI);

		goalSelector.addGoal(10, moveHomeAI = new NpcAIMoveHome(this, 50F, 5F, 20F, 5F));
		//a recruit's ability: beside the melee and ranged goals, with no flags (it blocks nothing, nothing blocks it)
		goalSelector.addGoal(net.shadowmage.ancientwarfare.npc.ai.owned.NpcAIRecruitAbility.PRIORITY,
				abilityAI = new net.shadowmage.ancientwarfare.npc.ai.owned.NpcAIRecruitAbility(this));

		//post-100 -- used by delayed shared tasks (look at random stuff, wander)
		goalSelector.addGoal(101, new InteractGoal(this, Player.class, 3.0F, 1.0F));
		goalSelector.addGoal(102, new NpcAIWander(this));
		goalSelector.addGoal(103, new NpcAIWatchClosest(this, Mob.class, 8.0F));

		targetSelector.addGoal(0, new NpcAIPlayerOwnedCommander(this));
		targetSelector.addGoal(1, new NpcAIOwnerHurtByTarget(this));
		targetSelector.addGoal(2, new NpcAIOwnerHurtTarget(this));
		targetSelector.addGoal(3, new NpcAIHurt(this));
		//a medic that stays near (improvements.medic_stays_near) picks only enemies within 6 blocks by itself
		targetSelector.addGoal(4, new NpcAIAttackNearest(this, e -> selector.test(e)
				&& !(net.shadowmage.ancientwarfare.npc.config.AWNPCStatics.improvedMedicStaysNear && "medic".equals(getNpcSubType()) && distanceToSqr(e) > 6 * 6)));

		setCanPickUpLoot(true);
	}

	@Override
	public boolean canHoldItem(ItemStack stack) {
		//picked up from the ground: a classed NPC's main hand holds only its class's gear, as for every other way in
		if (!getNpcClass().isEmpty() && getEquipmentSlotForItem(stack) == net.minecraft.world.entity.EquipmentSlot.MAINHAND
				&& !NpcClasses.classOf(stack, getNpcType()).equals(getNpcClass())) {
			return false;
		}
		return getMainHandItem().isEmpty() || getMainHandItem().getItem() == stack.getItem();
	}

	@Override
	public boolean isValidOrdersStack(ItemStack stack) {
		return !stack.isEmpty() && stack.getItem() instanceof ItemCombatOrder;
	}

	@Override
	public void onOrdersInventoryChanged() {
		patrolAI.onOrdersInventoryChanged();
	}

	@Override
	public void onWeaponInventoryChanged() {
		super.onWeaponInventoryChanged();
		if (!level().isClientSide) {
			goalSelector.removeGoal(arrowAI);
			goalSelector.removeGoal(meleeAI);
			ItemStack stack = getMainHandItem();
			if (isBow(stack.getItem())) {
				goalSelector.addGoal(4, arrowAI);
			} else {
				goalSelector.addGoal(4, meleeAI);
			}
			meleeAI.setAttackReachFromWeapon(getMainHandItem());
		}
	}

	public net.shadowmage.ancientwarfare.npc.recruit.RecruitAbilityState recruitAbilityState() {
		return abilityState;
	}

	public net.shadowmage.ancientwarfare.npc.ai.owned.NpcAIRecruitAbility recruitAbilityGoal() {
		return abilityAI;
	}

	/* the target is within the range the home goal keeps this NPC in (day or night); no home: anywhere */
	public boolean withinHomeRange(Entity target) {
		if (!hasRestriction()) {
			return true;
		}
		net.minecraft.core.BlockPos c = getRestrictCenter();
		double range = moveHomeAI.homeRange();
		return target.distanceToSqr(c.getX() + 0.5D, c.getY(), c.getZ() + 0.5D) <= range * range;
	}

	@Override
	public NpcAIAttackMeleeLongRange meleeAttackGoal() {
		return isBow(getMainHandItem().getItem()) ? null : meleeAI;
	}

	@Override
	public void aiStep() {
		super.aiStep();
		if (!level().isClientSide) {
			if (abilityState.cooldown > 0) {
				abilityState.cooldown--;
			}
			net.shadowmage.ancientwarfare.npc.recruit.ChargeAbility.tick(this);
		}
	}

	@Override
	public boolean doHurtTarget(Entity target) {
		return net.shadowmage.ancientwarfare.npc.recruit.ChargeAbility.swing(this, target, super::doHurtTarget);
	}

	@Override
	public void die(net.minecraft.world.damagesource.DamageSource source) {
		net.shadowmage.ancientwarfare.npc.recruit.ChargeAbility.end(this);
		super.die(source);
	}

	@Override
	protected boolean canAttackFlying() {
		return isBow(getMainHandItem().getItem());
	}

	@Override
	public boolean worksInRain() {
		return true;
	}

	@Override
	public boolean isPassive() {
		return false;
	}

	@Override
	public boolean shouldSleep() {
		return false;
	}

	/* the class fixed by the spawner; a legacy NPC (no class) is what its main hand makes it */
	@Override
	public String getNpcSubType() {
		String npcClass = getNpcClass();
		return npcClass.isEmpty() ? NpcClasses.classOf(getMainHandItem(), getNpcType()) : npcClass;
	}

	@Override
	public String getNpcType() {
		return "combat";
	}

	/*
	 * A medic's "Heals all" switch (its screen): off (the default, also for medics saved before it existed) it heals
	 * players and NPCs only; on it also heals the other creatures it is not hostile towards (animals, pets, golems).
	 */
	private static final String HEALS_ALL_TAG = "healsAll";
	private boolean healsAll = false;
	/* the target of a baton Heal order (not saved: a reload ends it); it is healed whatever the switch says */
	@javax.annotation.Nullable
	private LivingEntity forcedHealTarget;

	public boolean healsAll() {
		return healsAll;
	}

	public void setHealsAll(boolean value) {
		healsAll = value;
	}

	public boolean isMedic() {
		return "medic".equals(getNpcSubType());
	}

	/* a baton Heal order: only a medic, and only at a living thing it is not hostile towards (hurt or not) */
	public boolean mayForceHeal(@javax.annotation.Nullable Entity target) {
		return isMedic() && target instanceof LivingEntity living && living.isAlive() && !isHostileTowards(living);
	}

	@Override
	protected boolean takeHealOrder(@javax.annotation.Nullable Entity target) {
		if (!mayForceHeal(target)) {
			return false;
		}
		forcedHealTarget = (LivingEntity) target;
		return true;
	}

	@Override
	protected void forgetHealOrder() {
		forcedHealTarget = null;
	}

	/* the Heal order's target while it still needs healing here; an order that is done (full health, dead, gone, another
	   dimension) ends */
	@javax.annotation.Nullable
	public LivingEntity forcedHealTarget() {
		LivingEntity t = forcedHealTarget;
		if (t != null && (!t.isAlive() || t.isRemoved() || t.level() != level() || t.getHealth() >= t.getMaxHealth())) {
			forcedHealTarget = null;
			return null;
		}
		return t;
	}

	@Override
	public void readAdditionalSaveData(CompoundTag tag) {
		super.readAdditionalSaveData(tag);
		healsAll = tag.getBoolean(HEALS_ALL_TAG); //absent: off
		onWeaponInventoryChanged();
		onOffhandInventoryChanged();
		if (tag.contains(PATROL_AI_TAG)) {
			patrolAI.readFromNBT(tag.getCompound(PATROL_AI_TAG));
		}
		quiver = Math.max(0, tag.getInt(QUIVER_TAG)); //absent: 0
	}

	@Override
	public void addAdditionalSaveData(CompoundTag tag) {
		super.addAdditionalSaveData(tag);
		tag.putBoolean(HEALS_ALL_TAG, healsAll);
		tag.put(PATROL_AI_TAG, patrolAI.writeToNBT(new CompoundTag()));
		if (quiver > 0) {
			tag.putInt(QUIVER_TAG, quiver);
		}
	}

	/* a repack keeps the quiver (the spawner item stores the NPC) */
	@Override
	public void writeAdditionalItemData(CompoundTag tag) {
		super.writeAdditionalItemData(tag);
		if (quiver > 0) {
			tag.putInt(QUIVER_TAG, quiver);
		}
		tag.putBoolean(HEALS_ALL_TAG, healsAll); //a repack keeps a medic's Heals all switch
	}

	@Override
	public void readAdditionalItemData(CompoundTag tag) {
		super.readAdditionalItemData(tag);
		quiver = Math.max(0, tag.getInt(QUIVER_TAG));
		healsAll = tag.getBoolean(HEALS_ALL_TAG); //absent (an item from before the switch): off
	}

	public int getQuiver() {
		return quiver;
	}

	public void setQuiver(int quiver) {
		this.quiver = Math.max(0, quiver);
	}

	public int getQuiverCapacity() {
		return ArcherAmmo.capacity(getTier());
	}

	public int getLastShotDelay() {
		return lastShotDelay;
	}

	/* the quiver drops as plain arrows (stacks of 64) with the equipment */
	@Override
	protected void dropCustomDeathLoot(net.minecraft.server.level.ServerLevel serverLevel, net.minecraft.world.damagesource.DamageSource source, boolean wasRecentlyHit) {
		super.dropCustomDeathLoot(serverLevel, source, wasRecentlyHit);
		while (quiver > 0) {
			int n = Math.min(quiver, 64);
			spawnAtLocation(new ItemStack(net.minecraft.world.item.Items.ARROW, n));
			quiver -= n;
		}
	}

	@Override
	public void performRangedAttack(LivingEntity target, float force) {
		// minimum inaccuracy = 3.0f, slowly reaches 0 (or close to it) as the NPC reaches max level
		float inaccuracy = 3.0f - ((float) Math.sqrt(getLevelingStats().getBaseLevel()) / (float) Math.sqrt(AWNPCStatics.maxNpcCombatLevel) * 3.0f);
		lastShotDelay = ArcherAmmo.delayAfter(ArcherAmmo.shoot(this, target, force, inaccuracy));
	}

	public void respondToDistress(NpcBase source) {
		// TODO: Target prioritizing or something...?
		distressedTarget = source;
	}

	public NpcBase getDistressedTarget() {
		return distressedTarget;
	}

	public void clearDistress() {
		distressedTarget = null;
	}
}
