package net.shadowmage.ancientwarfare.npc.block;

import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.NoteBlockInstrument;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.phys.BlockHitResult;
import net.shadowmage.ancientwarfare.core.tile.ITickableTile;
import net.shadowmage.ancientwarfare.core.util.WorldTools;
import net.shadowmage.ancientwarfare.npc.tile.TileTownHall;

/*
 * Port notes: Material.ROCK -> stone map colour / instrument; isOpaqueCube false -> noOcclusion; the CUTOUT render
 * layer is the "render_type" of the block model json.
 */
public class BlockTownHall extends BlockBaseNPC implements EntityBlock {

	public BlockTownHall() {
		this(baseProperties().mapColor(MapColor.STONE).instrument(NoteBlockInstrument.BASEDRUM).noOcclusion(), "town_hall");
	}

	protected BlockTownHall(net.minecraft.world.level.block.state.BlockBehaviour.Properties properties, String regName) {
		super(properties, regName);
	}

	@Override
	public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
		return new TileTownHall(pos, state);
	}

	@Override
	public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
		return ITickableTile.ticker();
	}

	/*
	 * Inside a faction capital a town hall goes only where the capital is the placer's side's: an unclaimed capital wants
	 * its capital hall claimed first, a claimed one belongs to its claimer's side. Creative players place anywhere.
	 * Server side only; the client places as usual and the server's refusal puts the block back.
	 */
	@Override
	@javax.annotation.Nullable
	public BlockState getStateForPlacement(net.minecraft.world.item.context.BlockPlaceContext context) {
		BlockState state = super.getStateForPlacement(context);
		Level level = context.getLevel();
		Player player = context.getPlayer();
		if (level.isClientSide || player == null || player.isCreative() || state == null) {
			return state;
		}
		java.util.Optional<net.shadowmage.ancientwarfare.npc.xmod.IStructureHooks.CapitalInfo> capital =
				net.shadowmage.ancientwarfare.npc.xmod.NpcXmod.structure().capitalAt(level, context.getClickedPos());
		if (capital.isEmpty() || capital.get().hallPos().isEmpty()) {
			return state; //no capital here, or a capital town whose hall is not placed yet (older towns, halls switched off): as before
		}
		net.shadowmage.ancientwarfare.npc.xmod.IStructureHooks.CapitalInfo c = capital.get();
		if (c.owner().isEmpty()) {
			player.displayClientMessage(net.minecraft.network.chat.Component.translatable("guistrings.capital.claim_first"), true);
			resendHeld(player, context.getHand());
			return null;
		}
		if (sameSide(level, c, player)) {
			return state;
		}
		player.displayClientMessage(net.minecraft.network.chat.Component.translatable("guistrings.capital.taken", c.ownerName()), true);
		resendHeld(player, context.getHand());
		return null;
	}

	/* a refused placement: the client already took the item from its hotbar, so send it the held slot as the server has it */
	static void resendHeld(Player player, net.minecraft.world.InteractionHand hand) {
		if (player instanceof net.minecraft.server.level.ServerPlayer sp && sp.connection != null) {
			int slot = hand == net.minecraft.world.InteractionHand.MAIN_HAND ? sp.getInventory().selected : net.minecraft.world.entity.player.Inventory.SLOT_OFFHAND;
			sp.connection.send(new net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket(-2, 0, slot, sp.getItemInHand(hand).copy()));
		}
	}

	/* the capital's claimer, or one of the claimer's team (the town hall owner's rule, Owner.playerHasCommandPermissions) */
	public static boolean sameSide(Level level, net.shadowmage.ancientwarfare.npc.xmod.IStructureHooks.CapitalInfo c, Player player) {
		return c.owner().isPresent() && (c.owner().get().equals(player.getUUID())
				|| net.shadowmage.ancientwarfare.core.owner.TeamViewerRegistry.areTeamMates(level, c.owner().get(), player.getUUID(), c.ownerName(), player.getGameProfile().getName()));
	}

	/* placed inside a structure the placer's side conquered: the action bar says whether the range covers it */
	@Override
	public void setPlacedBy(Level level, BlockPos pos, BlockState state, @javax.annotation.Nullable net.minecraft.world.entity.LivingEntity placer, net.minecraft.world.item.ItemStack stack) {
		super.setPlacedBy(level, pos, state, placer, stack);
		if (!level.isClientSide && placer instanceof Player player) {
			WorldTools.getTile(level, pos, TileTownHall.class).ifPresent(t -> net.shadowmage.ancientwarfare.npc.gamedata.ScoutReport.hallPlaced(level, pos, t.getRange(), player));
		}
	}

	@Override
	protected InteractionResult useWithoutItem(BlockState state, Level world, BlockPos pos, Player player, BlockHitResult hit) {
		return WorldTools.clickInteractableTileWithHand(world, pos, player, InteractionHand.MAIN_HAND) ? InteractionResult.sidedSuccess(world.isClientSide) : InteractionResult.PASS;
	}

	/*
	 * Lets the block know when one of its neighbor changes. Doesn't know which neighbor changed (coordinates passed are
	 * their own) Args: x, y, z, neighbor Block
	 */
	@Override
	protected void neighborChanged(BlockState state, Level world, BlockPos pos, Block block, BlockPos fromPos, boolean movedByPiston) {
		if (!world.isClientSide) {
			WorldTools.getTile(world, pos, TileTownHall.class).ifPresent(t -> t.alarmActive = world.hasNeighborSignal(pos));
		}
	}
}
