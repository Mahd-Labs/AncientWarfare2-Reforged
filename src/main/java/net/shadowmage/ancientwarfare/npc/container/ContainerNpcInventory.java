package net.shadowmage.ancientwarfare.npc.container;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.SlotItemHandler;
import net.shadowmage.ancientwarfare.npc.entity.NpcBase;
import net.shadowmage.ancientwarfare.npc.inventory.NpcEquipmentHandler;
import net.shadowmage.ancientwarfare.npc.skin.NpcSkinSettings;

public class ContainerNpcInventory extends ContainerNpcBase<NpcBase> implements ISkinSettingsContainer {
	public boolean doNotPursue; //if the npc should not pursue targets away from its position/route
	public boolean isArcher = entity.getNpcSubType().equals("archer");
	public final int guiHeight;
	private String name;
	public NpcSkinSettings skinSettings;
	//improvement (not baseline, config improvements.npc_level_editor): shown read-only; -1 = not shown (1.12 screen)
	public int level = -1;
	public int maxLevel;
	public int tier = 1;//progression redesign, tier groundwork: shown next to the level
	public boolean promotionOffered = false;//the + (Promote) button; decided on the server
	public int banked = 0;//levels already kept from earlier tiers, shown next to the level
	public int experience = 0;//experience in the current level (the bar under the level)
	public int experienceNeeded = -1;//experience for the next level; -1 at the level cap
	public int levelsKept = 0;//levels of the current job kept (banked) when promoting now (tooltip)
	//the relaid screen: why Promote is greyed, the Follow tile, the home line and the worksite icon
	public int promoteAt = -1;
	public boolean isOwner = true;
	public boolean following;
	@javax.annotation.Nullable
	public net.minecraft.core.BlockPos home;
	public boolean homeIsDefault = true;
	public String worksAtBlock = "";
	/* the "Use armoury" switch (owned combat NPCs and workers) and the armoury that serves it now (null: none in range) */
	public boolean useArmoury = true;
	@javax.annotation.Nullable
	public net.minecraft.core.BlockPos armouryAt;
	/* an owned archer's quiver and its capacity (the Combat heading's counter); -1: not an owned archer */
	public int quiver = -1;
	public int quiverCap;
	/* client: a refusal from the server for the screen's strip (taken by the screen) */
	@javax.annotation.Nullable
	public String refusedKey;
	public Object[] refusedArgs = new Object[0];

	public ContainerNpcInventory(Player player, int x, int y, int z) {
		super(player, x);
		NpcEquipmentHandler inventory = new NpcEquipmentHandler(entity);
		//the relaid screen: armour in the left column, hands beside it, then the orders
		addSlotToContainer(new SlotItemHandler(inventory, 0, 28, 24)); //weapon slot
		addSlotToContainer(new SlotItemHandler(inventory, 1, 28, 42));//shield slot
		addSlotToContainer(new SlotItemHandler(inventory, 2, 8, 78));//boots
		addSlotToContainer(new SlotItemHandler(inventory, 3, 8, 60));//legs
		addSlotToContainer(new SlotItemHandler(inventory, 4, 8, 42));//chest
		addSlotToContainer(new SlotItemHandler(inventory, 5, 8, 24));//helm
		addSlotToContainer(new SlotItemHandler(inventory, 6, 28, 82));//work/combat/route orders slot
		addSlotToContainer(new SlotItemHandler(inventory, 7, 28, 64));//upkeep orders slot

		addPlayerSlots(48, 148, 4);
		guiHeight = 228;

		name = entity.hasCustomName() ? entity.getCustomName().getString() : ""; //1.12 getCustomNameTag() returned "" for unnamed npcs
		doNotPursue = entity.getDoNotPursue();
		skinSettings = entity.getSkinSettings();
	}

	/* client: the worksite this worker is assigned to (null: none) and its block's name key */
	@javax.annotation.Nullable
	public net.minecraft.core.BlockPos worksAt;
	public String worksAtNameKey = "";
	/* client: the assigned worksite's WorkType (what tool it needs), or null when unknown (no site, chunk not loaded) */
	@javax.annotation.Nullable
	public net.shadowmage.ancientwarfare.core.interfaces.IWorkSite.WorkType worksAtType;

	/* the WorkType ordinal of the worker's assigned worksite, or -1 when it has none or its chunk is not loaded */
	public static int worksAtTypeOf(net.shadowmage.ancientwarfare.npc.entity.NpcWorker worker) {
		net.minecraft.core.BlockPos at = worker.getAssignedWorksite();
		if (at == null || !worker.isAssignmentInThisDimension() || !worker.level().isLoaded(at)) {
			return -1;
		}
		return worker.level().getBlockEntity(at) instanceof net.shadowmage.ancientwarfare.core.interfaces.IWorkSite site ? site.getWorkType().ordinal() : -1;
	}

	public void requestWorkPointer() {
		CompoundTag tag = new CompoundTag();
		tag.putBoolean("workPointer", true);
		sendDataToServer(tag);
	}

	public void clearWorksite() {
		CompoundTag tag = new CompoundTag();
		tag.putBoolean("clearWorksite", true);
		sendDataToServer(tag);
	}

	public void setUseArmoury(boolean value) {
		CompoundTag tag = new CompoundTag();
		tag.putString("set", "useArmoury");
		tag.putBoolean("value", value);
		useArmoury = value;
		sendDataToServer(tag);
	}

	/* the nearest loaded, linked armoury that serves this NPC now (Use armoury on), or null */
	@javax.annotation.Nullable
	public static net.minecraft.core.BlockPos armouryServing(net.shadowmage.ancientwarfare.npc.entity.NpcPlayerOwned npc) {
		net.minecraft.core.BlockPos nearest = null;
		double best = Double.MAX_VALUE;
		for (net.minecraft.core.BlockPos pos : net.shadowmage.ancientwarfare.automation.armoury.TileArmoury.loadedIn(npc.level())) {
			if (npc.level().isLoaded(pos) && npc.level().getBlockEntity(pos) instanceof net.shadowmage.ancientwarfare.automation.armoury.TileArmoury armoury
					&& armoury.isLinked() && net.shadowmage.ancientwarfare.automation.armoury.ArmouryRules.serves(armoury, npc)) {
				double d = npc.distanceToSqr(pos.getCenter());
				if (d < best) {
					best = d;
					nearest = pos;
				}
			}
		}
		return nearest;
	}

	public void sendChangesToServer() {
		CompoundTag tag = new CompoundTag();
		tag.putBoolean("donotpursue", doNotPursue);
		sendDataToServer(tag);
	}

	public void sendInitData() {
		CompoundTag tag = new CompoundTag();
		tag.putBoolean("donotpursue", doNotPursue);
		if (net.shadowmage.ancientwarfare.npc.config.AWNPCStatics.improvedNpcLevelEditor) {
			tag.putInt("level", entity.getLevelingStats().getLevel());
			tag.putInt("maxLevel", entity.getLevelingStats().getMaxLevel());
			tag.putInt("tier", entity.getTier());
			tag.putInt("banked", entity.getLevelingStats().getBankedLevel());
			tag.putInt("xp", entity.getLevelingStats().getExperience());
			tag.putInt("xpNeeded", entity.getLevelingStats().getExperienceForNextLevel());
		}
		tag.putBoolean("promotionOffered", net.shadowmage.ancientwarfare.npc.entity.NpcTiers.isPromotionOffered(entity) && net.shadowmage.ancientwarfare.npc.entity.NpcTiers.isOwner(entity, player));
		tag.putInt("levelsKept", entity.getLevelingStats().getEffectiveLevel());
		tag.putInt("promoteAt", net.shadowmage.ancientwarfare.npc.config.AWNPCStatics.promotionOfferLevel);
		tag.putBoolean("isOwner", net.shadowmage.ancientwarfare.npc.entity.NpcTiers.isOwner(entity, player));
		tag.putBoolean("following", entity.getFollowingEntity() == player);
		if (entity instanceof net.shadowmage.ancientwarfare.npc.entity.NpcPlayerOwned owned) {
			tag.putBoolean("useArmoury", owned.getUseArmoury());
			net.minecraft.core.BlockPos at = armouryServing(owned);
			if (at != null) {
				tag.putLong("armouryAt", at.asLong());
			}
			if (owned instanceof net.shadowmage.ancientwarfare.npc.entity.NpcCombat archer && net.shadowmage.ancientwarfare.npc.entity.ArcherAmmo.isArcher(archer)) {
				tag.putInt("quiver", archer.getQuiver());
				tag.putInt("quiverCap", archer.getQuiverCapacity());
			}
		}
		//a restriction at 0 0 0 that nobody set (faction NPCs carry one) is no home
		if (entity.hasRestriction() && !(entity.getRestrictCenter().equals(net.minecraft.core.BlockPos.ZERO) && !entity.isHomeSetByPlayer())) {
			tag.putLong("home", entity.getRestrictCenter().asLong());
		}
		tag.putBoolean("homeIsDefault", !entity.isHomeSetByPlayer());
		//the "Works at" line (the block's translation key: a dedicated server has no mod lang files)
		if (entity instanceof net.shadowmage.ancientwarfare.npc.entity.NpcWorker worker && worker.getAssignedWorksite() != null) {
			tag.putLong("worksAt", worker.getAssignedWorksite().asLong());
			//the block name only when its chunk is loaded (no chunk load from a screen opening)
			tag.putString("worksAtName", !worker.isAssignmentInThisDimension() ? "guistrings.npc.works_at_other_dimension" //addition
					: entity.level().isLoaded(worker.getAssignedWorksite()) ? entity.level().getBlockState(worker.getAssignedWorksite()).getBlock().getDescriptionId() : "guistrings.npc.works_at_unloaded");
			//the worksite's block, for its icon (empty when the chunk is not loaded or in another dimension)
			tag.putString("worksAtBlock", worker.isAssignmentInThisDimension() && entity.level().isLoaded(worker.getAssignedWorksite())
					? net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(entity.level().getBlockState(worker.getAssignedWorksite()).getBlock()).toString() : "");
			tag.putInt("worksAtType", worksAtTypeOf(worker)); //which tool the site needs
		} else {
			tag.putBoolean("worksNowhere", true);
		}
		sendDataToClient(tag);
	}

	@Override
	public void handlePacketData(CompoundTag tag) {
		if (tag.contains("customName")) {
			this.name = tag.getString("customName");
		}
		if (player.level().isClientSide && tag.contains("level")) {
			level = tag.getInt("level");
			maxLevel = tag.getInt("maxLevel");
			tier = tag.contains("tier") ? tag.getInt("tier") : 1;
			banked = tag.getInt("banked");
			experience = tag.getInt("xp");
			experienceNeeded = tag.contains("xpNeeded") ? tag.getInt("xpNeeded") : -1;
		}
		if (player.level().isClientSide && (tag.contains("worksAt") || tag.contains("worksNowhere"))) {
			worksAt = tag.contains("worksAt") ? net.minecraft.core.BlockPos.of(tag.getLong("worksAt")) : null;
			worksAtNameKey = tag.getString("worksAtName");
			worksAtBlock = tag.getString("worksAtBlock");
			int type = tag.contains("worksAtType") ? tag.getInt("worksAtType") : -1;
			net.shadowmage.ancientwarfare.core.interfaces.IWorkSite.WorkType[] types = net.shadowmage.ancientwarfare.core.interfaces.IWorkSite.WorkType.values();
			worksAtType = type >= 0 && type < types.length ? types[type] : null;
			refreshGui();
		}
		if (player.level().isClientSide && tag.contains("refused")) {
			refusedKey = tag.getString("refused");
			refusedArgs = tag.contains("refusedArg2") ? new Object[] {tag.getInt("refusedArg"), tag.getInt("refusedArg2")}
					: tag.contains("refusedArg") ? new Object[] {tag.getInt("refusedArg")} : new Object[0];
			if (tag.contains("refusedKeys")) {
				//arguments that are translation keys (a dedicated server has no mod lang files)
				net.minecraft.nbt.ListTag keys = tag.getList("refusedKeys", net.minecraft.nbt.Tag.TAG_STRING);
				refusedArgs = new Object[keys.size()];
				for (int i = 0; i < keys.size(); i++) {
					refusedArgs[i] = Component.translatable(keys.getString(i));
				}
			}
		}
		if (player.level().isClientSide && tag.contains("promotionOffered")) {
			promotionOffered = tag.getBoolean("promotionOffered");
			levelsKept = tag.getInt("levelsKept");
			promoteAt = tag.contains("promoteAt") ? tag.getInt("promoteAt") : -1;
			isOwner = !tag.contains("isOwner") || tag.getBoolean("isOwner");
			following = tag.getBoolean("following");
			useArmoury = !tag.contains("useArmoury") || tag.getBoolean("useArmoury");
			armouryAt = tag.contains("armouryAt") ? net.minecraft.core.BlockPos.of(tag.getLong("armouryAt")) : null;
			quiver = tag.contains("quiver") ? tag.getInt("quiver") : -1;
			quiverCap = tag.getInt("quiverCap");
			home = tag.contains("home") ? net.minecraft.core.BlockPos.of(tag.getLong("home")) : null;
			homeIsDefault = !tag.contains("homeIsDefault") || tag.getBoolean("homeIsDefault");
		}
		if (entity != null && !entity.isRemoved()) {
			if (!player.level().isClientSide && "useArmoury".equals(tag.getString("set"))) {
				//the per-NPC armoury switch: only who may command the NPC (owner or team)
				if (entity instanceof net.shadowmage.ancientwarfare.npc.entity.NpcPlayerOwned owned
						&& (owned instanceof net.shadowmage.ancientwarfare.npc.entity.NpcCombat || owned instanceof net.shadowmage.ancientwarfare.npc.entity.NpcWorker)
						&& entity.hasCommandPermissions(player.getUUID(), player.getName().getString())) {
					owned.setUseArmoury(tag.getBoolean("value"));
				}
				sendInitData();
				return;
			}
			if (!player.level().isClientSide && tag.contains("promote")) {
				//checked here, on the server: owner of the NPC and the offer still valid (NpcTiers.tryPromote)
				if (net.shadowmage.ancientwarfare.npc.entity.NpcTiers.tryPromote(entity, player)) {
					sendInitData();
				} else {
					//the real reason (a second click of a fast double click finds the offer gone, not a stranger), and the
					//screen's state again, as the client's may be stale
					net.shadowmage.ancientwarfare.npc.entity.NpcBase npc = entity;
					CompoundTag refused = new CompoundTag();
					if (!net.shadowmage.ancientwarfare.npc.entity.NpcTiers.isOwner(npc, player)) {
						refused.putString("refused", "guistrings.npc.inv.s.promote_owner");
					} else if (npc.getTier() >= net.shadowmage.ancientwarfare.npc.entity.NpcTiers.MAX_PROMOTION_TIER) {
						refused.putString("refused", "guistrings.npc.inv.s.promote_max");
						refused.putInt("refusedArg", net.shadowmage.ancientwarfare.npc.entity.NpcTiers.MAX_PROMOTION_TIER);
					} else {
						refused.putString("refused", "guistrings.npc.inv.s.promote_level");
						refused.putInt("refusedArg", net.shadowmage.ancientwarfare.npc.config.AWNPCStatics.promotionOfferLevel);
						refused.putInt("refusedArg2", npc.getLevelingStats().getLevel());
					}
					sendDataToClient(refused);
					sendInitData();
				}
				return;
			}
			if (!player.level().isClientSide && tag.contains("workPointer")) {
				//one pointer per worker per player, for those who may command it
				if (entity instanceof net.shadowmage.ancientwarfare.npc.entity.NpcWorker worker && entity.hasCommandPermissions(player.getUUID(), player.getName().getString())) {
					if (net.shadowmage.ancientwarfare.npc.item.ItemWorkPointer.carriesPointerFor(player, worker.getUUID())) {
						player.sendSystemMessage(net.minecraft.network.chat.Component.translatable("guistrings.npc.pointer.already"));
					} else {
						net.minecraft.world.item.ItemStack pointer = net.shadowmage.ancientwarfare.npc.item.ItemWorkPointer.create(worker, player);
						if (!player.getInventory().add(pointer)) {
							player.sendSystemMessage(net.minecraft.network.chat.Component.translatable("guistrings.npc.pointer.no_room"));
						}
					}
				}
				return;
			}
			if (!player.level().isClientSide && tag.contains("clearWorksite")) {
				//the x on the "Works at" line, for those who may command this NPC
				if (entity instanceof net.shadowmage.ancientwarfare.npc.entity.NpcWorker worker && entity.hasCommandPermissions(player.getUUID(), player.getName().getString())) {
					worker.clearAssignedWorksite();
					sendInitData();
				}
				return;
			}
			if (tag.contains("repack")) {
				entity.repackEntity(player);
			} else if (tag.contains("setHome")) {
				entity.setHomeAreaAtCurrentPosition();
				entity.setHomeSetByPlayer(true);
				if (!player.level().isClientSide) {
					sendInitData(); //the home line and the ✘ follow
				}
			} else if (tag.contains("clearHome")) {
				entity.resetToDefaultHome(); //back to the default home (the town hall if known), at once
				if (!player.level().isClientSide) {
					sendInitData();
				}
			} else if (tag.contains("togglefollow")) {
				if (entity.getFollowingEntity() != null && entity.getFollowingEntity().getName().equals(player.getName())) {
					entity.clearFollowingEntity();
				} else { entity.setFollowingEntity(player); }
			}
			if (tag.contains("donotpursue")) {
				doNotPursue = tag.getBoolean("donotpursue");
			}
			if (tag.contains("skinSettings")) {
				skinSettings = NpcSkinSettings.deserializeNBT(tag.getCompound("skinSettings")).minimizeData();
				entity.setSkinSettings(skinSettings);
			}
		}
		refreshGui();
	}

	public void handleNpcNameUpdate(String newName) {
		name = newName;
	}

	@Override
	public void handleNpcSkinUpdate() {
		CompoundTag tag = new CompoundTag();
		tag.put("skinSettings", skinSettings.serializeNBT());
		sendDataToServer(tag);
	}

	@Override
	public void onContainerClosed(Player p_75134_1_) {
		super.onContainerClosed(p_75134_1_);
		entity.setCustomName(name.isEmpty() ? null : Component.literal(name)); //no name stays no name
		entity.setSkinSettings(skinSettings);
		entity.setDoNotPursue(doNotPursue);
	}

	/* the + (Promote) button */
	public void promote() {
		CompoundTag tag = new CompoundTag();
		tag.putBoolean("promote", true);
		sendDataToServer(tag);
	}

	public void setName() {
		CompoundTag tag = new CompoundTag();
		tag.putString("customName", name);
		sendDataToServer(tag);
	}

	@Override
	public NpcSkinSettings getSkinSettings() {
		return skinSettings;
	}

	@Override
	public void setSkinSettings(NpcSkinSettings skinSettings) {
		this.skinSettings = skinSettings;
	}

	/*
	 * A click that would put an item into the main hand and is refused (a classed NPC takes only its class's gear): the
	 * slot keeps refusing it as before; the server tells the screen why.
	 */
	@Override
	public void clicked(int slotId, int button, net.minecraft.world.inventory.ClickType clickType, Player player) {
		if (slotId == 0 && !player.level().isClientSide && entity != null) {
			//a click with the cursor's item, a number key (hotbar 0-8) or the off-hand swap key (40)
			ItemStack offered = clickType == net.minecraft.world.inventory.ClickType.PICKUP ? getCarried()
					: clickType == net.minecraft.world.inventory.ClickType.SWAP && button >= 0 && button < 9 ? player.getInventory().getItem(button)
					: clickType == net.minecraft.world.inventory.ClickType.SWAP && button == 40 ? player.getOffhandItem() : ItemStack.EMPTY;
			CompoundTag refused = offered.isEmpty() ? null : mainHandRefusal(entity, offered);
			if (refused != null) {
				sendDataToClient(refused);
			}
		}
		super.clicked(slotId, button, clickType, player);
	}

	/* why this NPC's main hand refuses stack, as a packet for the screen's strip; null when the hand takes it */
	@javax.annotation.Nullable
	public static CompoundTag mainHandRefusal(NpcBase npc, ItemStack stack) {
		if (NpcEquipmentHandler.mainHandTakes(npc, stack)) {
			return null;
		}
		String npcClass = npc.getNpcClass();
		CompoundTag refused = new CompoundTag();
		refused.putString("refused", "guistrings.npc.inv.s.hand_class");
		net.minecraft.nbt.ListTag keys = new net.minecraft.nbt.ListTag();
		keys.add(net.minecraft.nbt.StringTag.valueOf(net.shadowmage.ancientwarfare.npc.entity.NpcClasses.nameKey(npc.getNpcType(), npcClass)));
		String gear = net.shadowmage.ancientwarfare.npc.entity.NpcClasses.gearKey(npcClass);
		keys.add(net.minecraft.nbt.StringTag.valueOf(gear == null ? "" : gear));
		refused.put("refusedKeys", keys);
		return refused;
	}

	@Override
	public ItemStack transferStackInSlot(Player player, int slotClickedIndex) {
		ItemStack itemstack = ItemStack.EMPTY;
		Slot slot = slots.get(slotClickedIndex);

		if (slot != null && slot.hasItem()) {
			ItemStack slotStack = slot.getItem();
			itemstack = slotStack.copy();
			EquipmentSlot entityequipmentslot = player.getEquipmentSlotForItem(itemstack);

			if (slotClickedIndex < 8) {
				if (!moveItemStackTo(slotStack, 8, 44, true)) {
					return ItemStack.EMPTY;
				}
			} else if (entityequipmentslot.getType() == EquipmentSlot.Type.HUMANOID_ARMOR && !slots.get(2 + entityequipmentslot.getIndex()).hasItem()) {
				int i = 2 + entityequipmentslot.getIndex();

				if (!moveItemStackTo(slotStack, i, i + 1, false)) {
					return ItemStack.EMPTY;
				}
			} else if (entityequipmentslot == EquipmentSlot.MAINHAND && !slots.get(0).hasItem() && !slots.get(1).hasItem()) {
				//a classed NPC's main hand refuses another class's gear: it is not moved to the off hand instead
				CompoundTag refused = mainHandRefusal(entity, slotStack);
				if (refused != null) {
					sendDataToClient(refused);
					return ItemStack.EMPTY;
				}
				if (!moveItemStackTo(slotStack, 0, 2, false)) {
					return ItemStack.EMPTY;
				}
			} else if (entityequipmentslot == EquipmentSlot.OFFHAND && !slots.get(1).hasItem()) {
				if (!moveItemStackTo(slotStack, 1, 2, false)) {
					return ItemStack.EMPTY;
				}
			} else if (!getSlot(6).hasItem() && getSlot(6).mayPlace(slotStack)) {
				if (!moveItemStackTo(slotStack, 6, 7, false)) {
					return ItemStack.EMPTY;
				}
			} else if (!getSlot(7).hasItem() && getSlot(7).mayPlace(slotStack)) {
				if (!moveItemStackTo(slotStack, 7, 8, false)) {
					return ItemStack.EMPTY;
				}
			} else if (slotClickedIndex < 17) {
				if (!moveItemStackTo(slotStack, 17, 44, false)) {
					return ItemStack.EMPTY;
				}
			} else if (slotClickedIndex < 44) {
				if (!moveItemStackTo(slotStack, 8, 17, false)) {
					return ItemStack.EMPTY;
				}
			} else if (!moveItemStackTo(slotStack, 8, 44, false)) {
				return ItemStack.EMPTY;
			}

			if (slotStack.isEmpty()) {
				slot.set(ItemStack.EMPTY);
			} else {
				slot.setChanged();
			}

			if (slotStack.getCount() == itemstack.getCount()) {
				return ItemStack.EMPTY;
			}

			slot.onTake(player, slotStack);
				ItemStack itemstack2 = slotStack;

			if (slotClickedIndex == 0) {
				player.drop(itemstack2, false);
			}
		}
		return itemstack;
	}
}
