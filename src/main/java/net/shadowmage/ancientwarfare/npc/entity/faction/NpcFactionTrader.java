package net.shadowmage.ancientwarfare.npc.entity.faction;

import net.minecraft.world.entity.EntityType;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.InteractGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.shadowmage.ancientwarfare.npc.ai.RestrictOpenDoorGoal;
import net.shadowmage.ancientwarfare.core.network.NetworkHandler;
import net.shadowmage.ancientwarfare.npc.ai.NpcAIDoor;
import net.shadowmage.ancientwarfare.npc.ai.NpcAIFollowPlayer;
import net.shadowmage.ancientwarfare.npc.ai.NpcAIMoveHome;
import net.shadowmage.ancientwarfare.npc.ai.NpcAIWander;
import net.shadowmage.ancientwarfare.npc.item.ItemCommandBaton;
import net.shadowmage.ancientwarfare.npc.trade.FactionTradeList;

public class NpcFactionTrader extends NpcFaction {

	private FactionTradeList tradeList = new FactionTradeList();
	private Player trader;
	private boolean noTradesDespawn = false;
	/*
	 * set once a creative player saved this trader's trades in the setup screen: it stays when its list is empty. Without
	 * it, a trader loaded with an empty list leaves the world (as in 1.12: stray traders whose trades did not load).
	 */
	private boolean keepWithoutTrades = false;
	private static final String KEEP_WITHOUT_TRADES_TAG = "awKeepWithoutTrades";

	@SuppressWarnings("unused")
	public NpcFactionTrader(EntityType<? extends NpcFactionTrader> type, Level world) {
		super(type, world);
		addAI();
	}

	@SuppressWarnings("unused")
	public NpcFactionTrader(EntityType<? extends NpcFactionTrader> type, Level world, String factionName) {
		super(type, world, factionName);
		addAI();
	}

	private void addAI() {
		goalSelector.addGoal(0, new FloatGoal(this));
		goalSelector.addGoal(0, new RestrictOpenDoorGoal(this));
		goalSelector.addGoal(0, new NpcAIDoor(this, true));
		goalSelector.addGoal(1, new NpcAIFollowPlayer(this));
		goalSelector.addGoal(2, new NpcAIMoveHome(this, 50F, 5F, 30F, 5F));

		goalSelector.addGoal(101, new InteractGoal(this, Player.class, 3.0F, 1.0F));
		goalSelector.addGoal(102, new NpcAIWander(this));
		goalSelector.addGoal(103, new LookAtPlayerGoal(this, Mob.class, 8.0F));
	}

	public FactionTradeList getTradeList() {
		return tradeList;
	}

	/* the setup screen saved this trader's trades: an empty list no longer removes it, also after a reload */
	public void keepWithoutTrades() {
		keepWithoutTrades = true;
		noTradesDespawn = false;
	}

	public void startTrade(Player player) {
		trader = player;
	}

	public void closeTrade() {
		trader = null;
	}

	/* the player trading with this trader now, or null */
	@javax.annotation.Nullable
	public Player getCustomer() {
		return trader;
	}

	/*
	 * the stored customer no longer trades here: dead, removed or logged out, in another level, or without this
	 * trader's screen open. A guard: the screen's close normally clears the customer already (also on logout,
	 * where removing the player closes its menu).
	 */
	private boolean customerGone() {
		if (!trader.isAlive() || trader.level() != level()
				|| trader instanceof net.minecraft.server.level.ServerPlayer sp && sp.hasDisconnected()) {
			return true;
		}
		return !(trader.containerMenu instanceof net.shadowmage.ancientwarfare.core.container.ContainerEntityBase<?> open && open.entity == this);
	}

	@Override
	public void tick() {
		super.tick();
		if (!level().isClientSide) {
			if (noTradesDespawn && tradeList.isEmpty()) {
				discard();
			}
			tradeList.tick(level());
		}
	}

	@Override
	protected boolean processInteract(Player player, InteractionHand hand) {
		boolean baton = !player.getItemInHand(hand).isEmpty() && player.getItemInHand(hand).getItem() instanceof ItemCommandBaton;
		if (!baton && isAlive()) {
			if (!player.level().isClientSide) {
				if (trader != null && customerGone()) {
					closeTrade();
				}
				if (trader == null) {
					startTrade(player);
					NetworkHandler.INSTANCE.openGui(player, NetworkHandler.GUI_NPC_FACTION_TRADE_VIEW, getId(), 0, 0);
				} else {
					player.displayClientMessage(net.minecraft.network.chat.Component.translatable("guistrings.trader.busy"), true);
				}
			}
			return true;
		}
		return false;
	}

	@Override
	public String getNpcType() {
		return "trader";
	}

	@Override
	public boolean isHostileTowards(Entity e) {
		return false;
	}

	@Override
	public boolean canTarget(Entity e) {
		return false;
	}

	@Override
	public void readAdditionalSaveData(CompoundTag tag) {
		super.readAdditionalSaveData(tag);
		tradeList.deserializeNBT(tag.getCompound("tradeList"));
		//research has no function in this version: traders from structure templates and from old worlds no longer offer the research book
		tradeList.removeTradesWithOutput(net.shadowmage.ancientwarfare.core.init.AWCoreItems.RESEARCH_BOOK.get());
		//the same for the quills, the researcher's tool
		tradeList.removeTradesWithOutput(net.shadowmage.ancientwarfare.core.init.AWCoreItems.WOODEN_QUILL.get());
		tradeList.removeTradesWithOutput(net.shadowmage.ancientwarfare.core.init.AWCoreItems.STONE_QUILL.get());
		tradeList.removeTradesWithOutput(net.shadowmage.ancientwarfare.core.init.AWCoreItems.IRON_QUILL.get());
		tradeList.removeTradesWithOutput(net.shadowmage.ancientwarfare.core.init.AWCoreItems.GOLD_QUILL.get());
		tradeList.removeTradesWithOutput(net.shadowmage.ancientwarfare.core.init.AWCoreItems.DIAMOND_QUILL.get());
		//the showcase harness creates variants through an NBT load (port-only flag); keep those on stage
		keepWithoutTrades = tag.getBoolean(KEEP_WITHOUT_TRADES_TAG);
		noTradesDespawn = !tag.getBoolean(APPLY_DEFAULTS_TAG) && !keepWithoutTrades;
	}

	@Override
	public void addAdditionalSaveData(CompoundTag tag) {
		super.addAdditionalSaveData(tag);
		tag.put("tradeList", tradeList.serializeNBT());
		if (keepWithoutTrades) {
			tag.putBoolean(KEEP_WITHOUT_TRADES_TAG, true);
		}
	}
}
