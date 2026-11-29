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

		goalSelector.addGoal(10, new NpcAIMoveHome(this, 50F, 5F, 20F, 5F));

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

	@Override
	public void readAdditionalSaveData(CompoundTag tag) {
		super.readAdditionalSaveData(tag);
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
	}

	@Override
	public void readAdditionalItemData(CompoundTag tag) {
		super.readAdditionalItemData(tag);
		quiver = Math.max(0, tag.getInt(QUIVER_TAG));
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
