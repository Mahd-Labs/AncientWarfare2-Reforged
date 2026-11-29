package net.shadowmage.ancientwarfare.npc.ai.owned;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.shadowmage.ancientwarfare.core.interfaces.IBoundedSite;
import net.shadowmage.ancientwarfare.npc.config.AWNPCStatics;
import net.shadowmage.ancientwarfare.npc.entity.NpcBase;

import javax.annotation.Nullable;

/*
 * A covered standing spot from which a worker can work its site in rain.
 * - within the work range: the work AI works a site when npc.getDistanceSq(site) <= npc_action_range^2 (x / z centred,
 *   y not); spots keep a margin of 0.8 blocks inside that (the worker stops within 0.6 of the spot) so the worker does not stand on the edge of the range;
 * - covered: Level.isRainingAt is false at the feet and the head (a block above hides the sky, or the biome has no rain);
 * - standable: no collision at feet and head, no fluid, a sturdy top face below;
 * - not on the work-area side: for a site with work bounds, a spot whose direction from the site points towards the
 *   centre of the work area (positive dot product) or that lies inside the bounds is skipped. Sides and behind are fine.
 * Among the spots left, the one nearest the worker. One search reads at most (2r + 1)^2 x 5 positions (245 at r = 3),
 * done once per site per rain by the work AI, never per tick.
 */
final class ShelterSpots {
	private ShelterSpots() {}

	@Nullable
	static BlockPos find(Level level, BlockPos site, NpcBase npc) {
		int range = Math.max(1, AWNPCStatics.npcActionRange);
		double maxSq = (range - 0.8D) * (range - 0.8D);
		double towardsX = 0, towardsZ = 0;
		IBoundedSite bounded = null;
		if (!level.isLoaded(site)) {
			return null; //never load the site's chunk
		}
		BlockEntity entity = level.getBlockEntity(site);
		if (entity instanceof IBoundedSite b && b.hasWorkBounds() && b.getWorkBoundsMin() != null && b.getWorkBoundsMax() != null) {
			bounded = b;
			towardsX = (b.getWorkBoundsMin().getX() + b.getWorkBoundsMax().getX()) / 2.0D - site.getX();
			towardsZ = (b.getWorkBoundsMin().getZ() + b.getWorkBoundsMax().getZ()) / 2.0D - site.getZ();
		}
		BlockPos best = null;
		double bestDist = Double.MAX_VALUE;
		BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
		for (int dy = -2; dy <= 2; dy++) {
			for (int dx = -range; dx <= range; dx++) {
				for (int dz = -range; dz <= range; dz++) {
					if (dx * dx + dy * dy + dz * dz > maxSq || (dx == 0 && dz == 0)) {
						continue;
					}
					if (dx * towardsX + dz * towardsZ > 0) {
						continue; //on the side facing the work area
					}
					p.set(site.getX() + dx, site.getY() + dy, site.getZ() + dz);
					if (bounded != null && insideBounds(bounded, p)) {
						continue;
					}
					if (!isCoveredStandable(level, p)) {
						continue;
					}
					double dist = npc.getDistanceSq(p);
					if (dist < bestDist) {
						bestDist = dist;
						best = p.immutable();
					}
				}
			}
		}
		return best;
	}

	private static boolean insideBounds(IBoundedSite site, BlockPos p) {
		BlockPos min = site.getWorkBoundsMin(), max = site.getWorkBoundsMax();
		return p.getX() >= Math.min(min.getX(), max.getX()) && p.getX() <= Math.max(min.getX(), max.getX())
				&& p.getZ() >= Math.min(min.getZ(), max.getZ()) && p.getZ() <= Math.max(min.getZ(), max.getZ());
	}

	static boolean isCoveredStandable(Level level, BlockPos p) {
		BlockPos head = p.above(), below = p.below();
		if (!level.isLoaded(p) || !level.isLoaded(head) || !level.isLoaded(below)) {
			return false;
		}
		if (!level.getBlockState(p).getCollisionShape(level, p).isEmpty() || !level.getBlockState(head).getCollisionShape(level, head).isEmpty()) {
			return false;
		}
		if (!level.getFluidState(p).isEmpty() || !level.getFluidState(head).isEmpty()) {
			return false;
		}
		if (!level.getBlockState(below).isFaceSturdy(level, below, Direction.UP)) {
			return false;
		}
		return !level.isRainingAt(p) && !level.isRainingAt(head);
	}
}
