package net.shadowmage.ancientwarfare.automation.tile.worksite.fruitfarm;

import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.BonemealableBlock;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.core.util.BlockTools;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/*
 * (GitHub issue 4, part b): fruit that a player picks by right-clicking the block, as Pam's HarvestCraft 2
 * Trees (a CropBlock hanging under leaves, age 0-7, picked by a RightClickBlock event handler) and Mama's Herbs and
 * Harvest (fruit leaves, age 0-2, picked in useWithoutItem) do. The fruit farm only knew the fruit in its registry
 * (cocoa, and 1.12 lists whose block ids no longer exist), so it bone-mealed these and never picked them.
 *
 * Which blocks: one that is in the block tag ancientwarfare:fruit_farm/right_click (pack makers; Pam's and Mama's are
 * listed as optional entries), or, for mods nobody listed, one that has an integer property named "age" at its
 * highest value (CropBlock.isMaxAge for crops) and takes bone meal. ancientwarfare:fruit_farm/never_right_click
 * excludes a block. A block type whose right-click changes nothing and drops nothing (wheat, kelp, bamboo...) is
 * remembered for the session and not clicked again; a click a protection mod cancels is not counted against the type.
 *
 * How: a fake player with an empty hand (the mod's fixed fake player identity, the same UUID as the farm's other block
 * breaks and placements, so claim mods treat it alike; in the farm's own level) fires the
 * same RightClickBlock event a player's click does, then the block's useItemOn / useWithoutItem. The items the block
 * throws into the world next to it are picked up at once, and anything that landed in the fake player's inventory is
 * moved into the farm.
 */
public final class RightClickHarvest {
	public static final TagKey<Block> RIGHT_CLICK = TagKey.create(Registries.BLOCK, ResourceLocation.fromNamespaceAndPath(AncientWarfare.MOD_ID, "fruit_farm/right_click"));
	public static final TagKey<Block> NEVER = TagKey.create(Registries.BLOCK, ResourceLocation.fromNamespaceAndPath(AncientWarfare.MOD_ID, "fruit_farm/never_right_click"));
	private static final GameProfile PROFILE = new GameProfile(UUID.nameUUIDFromBytes("AncientWarfareFakePlayer".getBytes()), "AncientWarfareFakePlayer");
	/* block types whose right-click did nothing; per session */
	private static final Set<Block> NO_EFFECT = ConcurrentHashMap.newKeySet();

	public enum Result {PICKED, NOTHING, REFUSED}

	private RightClickHarvest() {}

	/* ripe fruit that is picked by a right-click (the registry's fruit are asked first by the caller) */
	public static boolean isRipe(BlockState state) {
		if (state.isAir() || state.is(NEVER) || NO_EFFECT.contains(state.getBlock())) {
			return false;
		}
		Optional<IntegerProperty> age = ageProperty(state);
		if (state.is(RIGHT_CLICK)) {
			return age.isEmpty() || isMaxAge(state, age.get());
		}
		//finding fruit by itself can be switched off (server config fruit_farm_auto_detect_right_click)
		return net.shadowmage.ancientwarfare.automation.config.AWAutomationStatics.fruitFarmAutoDetectRightClick
				&& age.isPresent() && state.getBlock() instanceof BonemealableBlock && isMaxAge(state, age.get());
	}

	private static boolean isMaxAge(BlockState state, IntegerProperty age) {
		if (state.getBlock() instanceof CropBlock crop) {
			return crop.isMaxAge(state);
		}
		int max = age.getPossibleValues().stream().mapToInt(Integer::intValue).max().orElse(Integer.MAX_VALUE);
		return state.getValue(age) >= max;
	}

	private static Optional<IntegerProperty> ageProperty(BlockState state) {
		for (Property<?> p : state.getProperties()) {
			if (p instanceof IntegerProperty ip && "age".equals(p.getName())) {
				return Optional.of(ip);
			}
		}
		return Optional.empty();
	}

	/* right-clicks the block once; the picked items go to `picked` (the caller puts them into the farm) */
	public static Result pick(ServerLevel level, BlockPos pos, List<ItemStack> picked) {
		BlockState before = level.getBlockState(pos);
		FakePlayer player = FakePlayerFactory.get(level, PROFILE);
		player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
		player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
		player.getInventory().clearContent();
		Vec3 hitAt = Vec3.atCenterOf(pos);
		player.moveTo(hitAt.x, hitAt.y - 1.5D, hitAt.z, 0, -90);
		BlockHitResult hit = new BlockHitResult(hitAt, Direction.DOWN, pos, false);
		AABB around = new AABB(pos).inflate(1.5D);
		Set<Integer> itemsBefore = new java.util.HashSet<>();
		for (ItemEntity e : level.getEntitiesOfClass(ItemEntity.class, around)) {
			itemsBefore.add(e.getId());
		}

		boolean refused = false;
		try {
			PlayerInteractEvent.RightClickBlock event = CommonHooks.onRightClickBlock(player, InteractionHand.MAIN_HAND, pos, hit);
			if (event.isCanceled() || event.getUseBlock() == TriState.FALSE) {
				refused = true; //a protection mod may deny with useBlock FALSE instead of cancelling
			} else {
				ItemInteractionResult used = before.useItemOn(ItemStack.EMPTY, level, player, InteractionHand.MAIN_HAND, hit);
				if (used == ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION) {
					InteractionResult plain = before.useWithoutItem(level, player, hit);
					refused = plain == InteractionResult.FAIL;
				}
			}
		}
		finally {
			collect(level, player, around, itemsBefore, picked); //also when the block's code threw
		}

		//a click that changed the block but picked nothing counts only if the block is no longer ripe
		boolean changed = level.getBlockState(pos) != before && !isRipe(level.getBlockState(pos));
		if (!picked.isEmpty() || changed) {
			return Result.PICKED;
		}
		if (refused) {
			BlockTools.markRefused(); //a protection mod said no; shown as "blocked" like a refused break or place
			return Result.REFUSED;
		}
		if (!before.is(RIGHT_CLICK) && NO_EFFECT.add(before.getBlock())) {
			AncientWarfare.LOG.debug("Fruit farm: right-clicking {} does nothing; not tried again this session", BuiltInRegistries.BLOCK.getKey(before.getBlock()));
		}
		return Result.NOTHING;
	}

	/* the items the click threw out next to the block, and what landed in the fake player's inventory */
	private static void collect(ServerLevel level, FakePlayer player, AABB around, Set<Integer> itemsBefore, List<ItemStack> picked) {
		for (ItemEntity e : level.getEntitiesOfClass(ItemEntity.class, around)) {
			if (e.isAlive() && !itemsBefore.contains(e.getId()) && !e.getItem().isEmpty()) {
				picked.add(e.getItem().copy());
				e.discard();
			}
		}
		for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
			ItemStack s = player.getInventory().getItem(i);
			if (!s.isEmpty()) {
				picked.add(s.copy());
			}
		}
		player.getInventory().clearContent();
	}
}
