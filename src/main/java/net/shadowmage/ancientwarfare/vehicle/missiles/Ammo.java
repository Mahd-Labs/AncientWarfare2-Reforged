package net.shadowmage.ancientwarfare.vehicle.missiles;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.shadowmage.ancientwarfare.core.owner.Owner;
import net.shadowmage.ancientwarfare.core.util.BlockTools;
import net.shadowmage.ancientwarfare.npc.entity.NpcBase;
import net.shadowmage.ancientwarfare.vehicle.AncientWarfareVehicles;
import net.shadowmage.ancientwarfare.vehicle.config.AWVehicleStatics;
import net.shadowmage.ancientwarfare.vehicle.entity.VehicleBase;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

/*
 * Port notes: world.newExplosion(entity, x, y, z, power, fire, damagesTerrain) -> level.explode(..., fire,
 * TNT or NONE). igniteBlock / setBlockToLava searched down to y = 1 (the 1.12 world bottom was 0); the port stops
 * one above the level's minimum build height. RayTraceResult -> BlockHitResult in onImpactWorld. Damage sources:
 * see DamageType.
 */
public abstract class Ammo implements IAmmo {
	int entityDamage;
	int vehicleDamage;
	private static final float GRAVITY_FACTOR = 9.81f * 0.05f * 0.05f;
	String configName = "none";
	ResourceLocation modelTexture = ResourceLocation.parse("missingno");
	boolean isRocket = false;
	boolean isArrow = false;
	boolean isPersistent = false;
	boolean isFlaming = false;
	boolean isProximityAmmo = false;
	boolean isCraftable = true;
	boolean isEnabled = true;
	float groundProximity = 0.f;
	float entityProximity = 0.f;
	float ammoWeight = 10;
	float renderScale = 1.f;
	int secondaryAmmoCount = 0;

	private ResourceLocation registryName;

	public Ammo(String regName) {
		registryName = ResourceLocation.fromNamespaceAndPath(AncientWarfareVehicles.MOD_ID, regName);
	}

	@Override
	public ResourceLocation getRegistryName() {
		return registryName;
	}

	@Override
	public void setEntityDamage(int damage) {
		if (damage < 0) {
			damage = 0;
		}
		this.entityDamage = damage;
	}

	@Override
	public void setVehicleDamage(int damage) {
		if (damage < 0) {
			damage = 0;
		}
		this.vehicleDamage = damage;
	}

	@Override
	public String getConfigName() {
		return configName;
	}

	@Override
	public boolean isEnabled() {
		return isEnabled;
	}

	@Override
	public void setEnabled(boolean val) {
		this.isEnabled = val;
	}

	@Override
	public ResourceLocation getModelTexture() {
		return modelTexture;
	}

	@Override
	public boolean isRocket() {
		return isRocket;
	}

	@Override
	public boolean isPersistent() {
		return isPersistent;
	}

	@Override
	public boolean updateAsArrow() {
		return isArrow;
	}

	@Override
	public boolean isAvailableAsItem() {
		return this.isCraftable;
	}

	@Override
	public float getAmmoWeight() {
		return ammoWeight;
	}

	/**
	 * override to implement upgrade-specific ammo use.  this method will be checked before a vehicle will accept ammo into its bay, or fire ammo from its bay
	 */
	@Override
	public boolean isAmmoValidFor(VehicleBase vehicle) {
		return true;
	}

	@Override
	public float getRenderScale() {
		return renderScale;
	}

	@Override
	public float getGravityFactor() {
		return GRAVITY_FACTOR;
	}

	@Override
	public int getEntityDamage() {
		return entityDamage;
	}

	@Override
	public int getVehicleDamage() {
		return vehicleDamage;
	}

	@Override
	public boolean isFlaming() {
		return isFlaming;
	}

	@Override
	public boolean isPenetrating() {
		return false;
	}

	@Override
	public IAmmo getSecondaryAmmoType() {
		return null;
	}

	@Override
	public int getSecondaryAmmoTypeCount() {
		return secondaryAmmoCount;
	}

	@Override
	public boolean hasSecondaryAmmo() {
		return false;
	}

	@Override
	public boolean isProximityAmmo() {
		return isProximityAmmo;
	}

	@Override
	public float entityProximity() {
		return entityProximity;
	}

	@Override
	public float groundProximity() {
		return groundProximity;
	}

	private void breakBlockAndDrop(Level world, BlockPos pos) {
		if (!AWVehicleStatics.generalSettings.shotsDestroysBlocks) {
			return;
		}
		//a hit block of another mod whose drops or removal throw must not end the missile's
		//entity tick (and with it the server); the block is left standing, logged once per block type
		try {
			BlockTools.breakBlockAndDrop(world, pos);
		}
		catch (RuntimeException e) {
			String id = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(world.getBlockState(pos).getBlock()).toString();
			if (BROKEN_BLOCKS_LOGGED.add(id)) {
				net.shadowmage.ancientwarfare.AncientWarfare.LOG.warn("A siege shot could not break {} at {}: the block threw an exception; it is left standing. "
						+ "Reported once per block type.", id, pos.toShortString(), e);
			}
		}
	}

	private static final java.util.Set<String> BROKEN_BLOCKS_LOGGED = java.util.concurrent.ConcurrentHashMap.newKeySet();

	protected void igniteBlock(Level world, int x, int y, int z, int maxSearch) {
		if (!AWVehicleStatics.generalSettings.blockFires) {
			return;
		}
		for (int i = 0; i < maxSearch && y - i >= world.getMinBuildHeight() + 1; i++) {
			BlockPos curPos = new BlockPos(x, y - i, z);
			if (!world.isEmptyBlock(curPos) && world.isEmptyBlock(curPos.above())) {
				world.setBlock(curPos.above(), Blocks.FIRE.defaultBlockState(), 3);
			}
		}
	}

	/*
	 * Friendly fire guard of an NPC crew (allow_friendly_fire off). An empty owner (faction NPCs have
	 * Owner.EMPTY, name "") is never a friend through the owner path. Before, "" equalled "" in
	 * ScoreboardTeamViewer.areFriendly, so a faction crew spared every faction NPC.
	 * - faction crew and faction NPC: the faction's own hostility (NpcFaction.isHostileTowards: never its own faction,
	 *   other factions as factions.json "hostile_towards_factions" says);
	 * - an NPC with no owner and no faction is nobody's friend;
	 * - faction crew and a player or a player-owned NPC: always hit, as before (the empty owner matched no player);
	 * - player-owned crew: the owner path as before, a target without an owner (a faction NPC) is no friend.
	 */
	public static boolean shouldEffectEntity(Level world, Entity entity, MissileBase missile) {
		if (!AWVehicleStatics.generalSettings.allowFriendlyFire && missile.shooterLiving instanceof NpcBase) {
			NpcBase npc = ((NpcBase) missile.shooterLiving);
			if (npc instanceof net.shadowmage.ancientwarfare.npc.entity.faction.NpcFaction crew && entity instanceof net.shadowmage.ancientwarfare.npc.entity.faction.NpcFaction target) {
				return crew.isHostileTowards(target);
			}
			Owner shooterOwner = npc.getOwner();
			if (isEmpty(shooterOwner)) {
				return true;
			}
			if (entity instanceof NpcBase) {
				Owner targetNpcOwner = ((NpcBase) entity).getOwner();
				return isEmpty(targetNpcOwner) || !shooterOwner.isOwnerOrSameTeamOrFriend(world, targetNpcOwner.getUUID(), targetNpcOwner.getName());
			} else if (entity instanceof Player) {
				return !shooterOwner.isOwnerOrSameTeamOrFriend(world, entity.getUUID(), entity.getName().getString());
			}
		}
		return true;
	}

	/* no owner: Owner.EMPTY or an owner without a name (faction NPCs) */
	private static boolean isEmpty(Owner owner) {
		return owner == Owner.EMPTY || owner.getName().isEmpty();
	}

	protected void setBlockToLava(Level world, int x, int y, int z, int maxSearch) {
		if (!AWVehicleStatics.generalSettings.blockFires) {
			return;
		}
		for (int i = 0; i < maxSearch && y - i >= world.getMinBuildHeight() + 1; i++) {
			BlockPos curPos = new BlockPos(x, y - i, z);
			if (!world.isEmptyBlock(curPos)) {
				if (world.isEmptyBlock(curPos.above())) {
					world.setBlock(curPos.above(), Blocks.LAVA.defaultBlockState(), 3);
				}
				break;
			}
		}
	}

	protected void createExplosion(Level world, MissileBase missile, float x, float y, float z, float power) {
		boolean destroyBlocks = AWVehicleStatics.generalSettings.shotsDestroysBlocks;
		boolean fires = AWVehicleStatics.generalSettings.blockFires;

		world.explode(missile, x, y, z, power, fires, destroyBlocks ? Level.ExplosionInteraction.TNT : Level.ExplosionInteraction.NONE);
	}

	protected void spawnGroundBurst(Level world, BlockHitResult hit, float maxVelocity, IAmmo type, int count, float minPitch, Entity shooter) {
		Vec3i dirVec = hit.getDirection().getNormal();
		Vec3 hitVec = hit.getLocation().add(dirVec.getX() * 0.2f, dirVec.getY() * 0.2f, dirVec.getZ() * 0.2f);
		spawnBurst(world, maxVelocity, type, count, minPitch, shooter, hit.getDirection(), (float) hitVec.x, (float) hitVec.y, (float) hitVec.z);
	}

	private void spawnBurst(Level world, float maxVelocity, IAmmo type, int count, float minPitch, Entity shooter, Direction sideHit, float x, float y, float z) {
		world.explode(null, x, y, z, 0.25f, false, Level.ExplosionInteraction.TNT);
		createExplosion(world, null, x, y, z, 1.f);
		float randRange = 90 - minPitch;
		if (type.hasSecondaryAmmo()) {
			count = type.getSecondaryAmmoTypeCount();
			type = type.getSecondaryAmmoType();
		}
		for (int i = 0; i < count; i++) {
			float yaw;
			float pitch;
			float randVelocity;
			float velocity;
			if (sideHit.getAxis().isVertical()) {
				pitch = 90 - (world.random.nextFloat() * randRange);
				yaw = world.random.nextFloat() * 360.f;
				randVelocity = world.random.nextFloat();
				randVelocity = randVelocity < 0.5f ? 0.5f : randVelocity;
				velocity = maxVelocity * randVelocity;
			} else {
				float minYaw = getMinYaw(sideHit);
				float maxYaw = getMaxYaw(sideHit);
				if (minYaw > maxYaw) {
					float tmp = maxYaw;
					maxYaw = minYaw;
					minYaw = tmp;
				}
				float yawRange = maxYaw - minYaw;
				pitch = 90 - (world.random.nextFloat() * randRange);
				yaw = minYaw + (world.random.nextFloat() * yawRange);
				randVelocity = world.random.nextFloat();
				randVelocity = randVelocity < 0.5f ? 0.5f : randVelocity;
				velocity = maxVelocity * randVelocity;
			}
			MissileBase missile = getMissileByType(type, world, x, y, z, yaw, pitch, velocity, shooter);
			world.addFreshEntity(missile);
		}
	}

	private float getMinYaw(Direction side) {
		switch (side) {
			case NORTH://north
				return 360f - 45f;
			case SOUTH://south
				return 180f - 45f;
			case WEST://west
				return 90f - 45f;
			case EAST://east
				return 270f - 45f;
			default:
				return 0;
		}
	}

	private float getMaxYaw(Direction side) {
		switch (side) {
			case NORTH://north
				return 360f + 45f;
			case SOUTH://south
				return 180f + 45f;
			case WEST://west
				return 90f + 45f;
			case EAST://east
				return 270f + 45f;
			default:
				return 0;
		}
	}

	protected void spawnAirBurst(Level world, float x, float y, float z, float maxVelocity, IAmmo type, int count, Entity shooter) {
		spawnBurst(world, maxVelocity, type, count, -90, shooter, Direction.DOWN, x, y, z);
	}

	protected void breakAroundOnLevel(Level world, BlockPos origin, BlockPos center, float maxHardness) {
		affectBlock(world, origin, center, maxHardness);
		affectBlock(world, origin, center.north(), maxHardness);
		affectBlock(world, origin, center.east(), maxHardness);
		affectBlock(world, origin, center.west(), maxHardness);
		affectBlock(world, origin, center.south(), maxHardness);
		affectBlock(world, origin, center.north().east(), maxHardness);
		affectBlock(world, origin, center.east().south(), maxHardness);
		affectBlock(world, origin, center.south().west(), maxHardness);
		affectBlock(world, origin, center.west().north(), maxHardness);
	}

	private void affectBlock(Level world, BlockPos origin, BlockPos pos, float maxHardness) {
		double distanceAdjustedHardness = maxHardness - Math.sqrt(origin.distSqr(pos)) * 15;
		if (distanceAdjustedHardness > 0 && distanceAdjustedHardness > world.getBlockState(pos).getDestroySpeed(world, pos)) {
			breakBlockAndDrop(world, pos);
		}
	}

	private MissileBase getMissileByType(IAmmo type, Level world, float x, float y, float z, float yaw, float pitch, float velocity, Entity shooter) {
		MissileBase missile = new MissileBase(world);
		missile.setShooter(shooter);
		missile.setMissileParams2(type, x, y, z, yaw, pitch, velocity);
		return missile;
	}
}
