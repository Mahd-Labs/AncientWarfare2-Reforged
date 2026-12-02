package net.shadowmage.ancientwarfare.npc.recruit;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.ExplosionDamageCalculator;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.TntBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.extensions.IBlockExtension;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.npc.block.BlockCapitalHall;
import net.shadowmage.ancientwarfare.npc.borders.TownBorders;
import net.shadowmage.ancientwarfare.npc.xmod.NpcXmod;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/*
 * The satchel charge's explosion rules. Entities: only what RecruitFilter allows for the recorded side is hurt or
 * pushed; everything else gets 0 damage and 0 knockback. Blocks (only when sapper_charge_breaks_blocks is on; the
 * explosion interaction MOB also needs mobGriefing): never a block with a block entity, a capital hall or an
 * unbreakable block, never an explosive block (see explosive), and nothing inside a loaded town hall's area (any owner),
 * a capital or a recorded structure box. One instance per explosion; area answers are kept per position for that explosion.
 */
public class SatchelBlast extends ExplosionDamageCalculator {
	private final RecruitFilter.Side side;
	private final Level level;
	private final boolean breaksBlocks;
	private final Map<BlockPos, Boolean> protectedArea = new HashMap<>();

	public SatchelBlast(RecruitFilter.Side side, Level level, boolean breaksBlocks) {
		this.side = side;
		this.level = level;
		this.breaksBlocks = breaksBlocks;
	}

	@Override
	public boolean shouldDamageEntity(Explosion explosion, Entity entity) {
		return RecruitFilter.hits(side, entity) && super.shouldDamageEntity(explosion, entity);
	}

	@Override
	public float getEntityDamageAmount(Explosion explosion, Entity entity) {
		return RecruitFilter.hits(side, entity) ? super.getEntityDamageAmount(explosion, entity) : 0F;
	}

	@Override
	public float getKnockbackMultiplier(Entity entity) {
		return RecruitFilter.hits(side, entity) ? super.getKnockbackMultiplier(entity) : 0F;
	}

	@Override
	public boolean shouldBlockExplode(Explosion explosion, BlockGetter getter, BlockPos pos, BlockState state, float power) {
		return breaksBlocks && super.shouldBlockExplode(explosion, getter, pos, state, power) && mayBreak(pos, state);
	}

	/* blocks packs add for the satchel to leave standing (empty here; TNT and blocks that react to a blast are spared anyway) */
	public static final TagKey<Block> SPARED = TagKey.create(Registries.BLOCK, ResourceLocation.fromNamespaceAndPath(AncientWarfare.MOD_ID, "satchel_spares"));
	private static final Map<Class<?>, Boolean> REACTS = new ConcurrentHashMap<>();

	/*
	 * A block whose own blast would follow, outside these rules: TNT (it becomes primed TNT), any block whose class reacts
	 * to being blown up (overrides wasExploded or onBlockExploded, as TNT and most other mods' explosives do), and the
	 * satchel_spares tag. The satchel leaves it standing.
	 */
	public static boolean explosive(BlockState state) {
		Block block = state.getBlock();
		return block instanceof TntBlock || state.is(SPARED) || REACTS.computeIfAbsent(block.getClass(), SatchelBlast::reactsToBlast);
	}

	public static boolean reactsToBlast(Class<?> type) {
		try {
			return type.getMethod("wasExploded", Level.class, BlockPos.class, Explosion.class).getDeclaringClass() != Block.class
					|| type.getMethod("onBlockExploded", BlockState.class, Level.class, BlockPos.class, Explosion.class).getDeclaringClass() != IBlockExtension.class;
		}
		catch (NoSuchMethodException | SecurityException e) {
			return true; //unknown: leave it standing
		}
	}

	/* the block rules, cheapest first: the block itself, then the areas */
	public boolean mayBreak(BlockPos pos, BlockState state) {
		if (state.hasBlockEntity() || state.getBlock() instanceof BlockCapitalHall || state.getDestroySpeed(level, pos) < 0F || explosive(state)) {
			return false;
		}
		return !protectedArea.computeIfAbsent(pos.immutable(), p -> TownBorders.inLoadedHallArea(level, p)
				|| NpcXmod.structure().capitalAt(level, p).isPresent() || NpcXmod.structure().getStructureAt(level, p).isPresent());
	}
}
