package net.shadowmage.ancientwarfare.structure.template.plugin.defaultplugins.blockrules;

import net.shadowmage.ancientwarfare.core.util.NBTHelper;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.shadowmage.ancientwarfare.core.util.BlockTools;
import net.shadowmage.ancientwarfare.core.util.InventoryTools;
import net.shadowmage.ancientwarfare.core.util.WorldTools;
import net.shadowmage.ancientwarfare.structure.api.IStructureBuilder;
import net.shadowmage.ancientwarfare.structure.tile.ISpecialLootContainer;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static net.shadowmage.ancientwarfare.npc.event.EventHandler.GENERATED_INVENTORY_TAG;

public class TemplateRuleBlockInventory extends TemplateRuleBlockTile {

	private static final String INVENTORY_DATA_TAG = "inventoryData";
	public static final String PLUGIN_NAME = "inventory";
	private static final String SIDED_INVENTORIES_TAG = "sidedInventories";
	private static final String LEGACY_FEATURES_TAG = "legacyFeatures";
	private boolean legacyFeatures;
	private int randomLootLevel;
	private Map<Direction, NonNullList<ItemStack>> inventoryStacks = new HashMap<>();
	/*
	 * Port addition: the inventories of a parsed rule stay NBT until they are needed. Templates are parsed during mod
	 * setup, before the registries item stacks may refer to (enchantments are world data in 1.21) exist.
	 */
	private Map<Direction, CompoundTag> unparsedInventories = new HashMap<>();

	private void resolveInventories() {
		if (unparsedInventories.isEmpty()) {
			return;
		}
		Map<Direction, CompoundTag> unparsed = unparsedInventories;
		unparsedInventories = new HashMap<>();
		unparsed.forEach((side, tag) -> parseInventoryForSide(tag, side));
	}

	public TemplateRuleBlockInventory() {
		super();
	}

	public TemplateRuleBlockInventory(Level world, BlockPos pos, BlockState state, int turns) {
		this(world, pos, state, turns, new Direction[] {null}, false);
	}

	public TemplateRuleBlockInventory(Level world, BlockPos pos, BlockState state, int turns, Direction[] sides, boolean legacyFeatures) {
		super(world, pos, state, turns);
		this.legacyFeatures = legacyFeatures;
		WorldTools.getTile(world, pos, BlockEntity.class)
				.ifPresent(te -> {
					if (te instanceof ISpecialLootContainer && ((ISpecialLootContainer) te).getLootSettings().hasLootToSpawn()) {
						return;
					}

					if (te instanceof net.minecraft.world.level.block.entity.ChestBlockEntity) {
						putInInventoryStacks(null, InventoryTools.getItems(new net.neoforged.neoforge.items.wrapper.InvWrapper((net.minecraft.world.level.block.entity.ChestBlockEntity) te)));
						setLegacyRandomLoot(legacyFeatures, null);
					} else {
						for (Direction side : sides) {
							InventoryTools.getItemHandlerFrom(te, side).ifPresent(itemHandler -> {
								putInInventoryStacks(side, InventoryTools.getItems(itemHandler));
								setLegacyRandomLoot(legacyFeatures, side);
							});
						}
					}
				});
	}

	private void setLegacyRandomLoot(boolean legacyFeatures, Direction side) {
		if (legacyFeatures && side == null && inventoryStacks.get(null).size() == 1) {
			ItemStack keyStack = inventoryStacks.get(null).get(0);
			if (keyStack.getItem() == Items.GOLD_INGOT) {
				this.randomLootLevel = 1;
			} else if (keyStack.getItem() == Items.DIAMOND) {
				this.randomLootLevel = 2;
			} else if (keyStack.getItem() == Items.EMERALD) {
				this.randomLootLevel = 3;
			}
		}
	}

	@Override
	public List<ItemStack> getResources() {
		resolveInventories();
		List<ItemStack> resources = new ArrayList<>(super.getResources());

		for (NonNullList<ItemStack> stacks : inventoryStacks.values()) {
			resources.addAll(stacks);
		}

		return resources;
	}

	@Override
	public void handlePlacement(Level world, int turns, BlockPos pos, IStructureBuilder builder) {
		super.handlePlacement(world, turns, pos, builder);
		resolveInventories();
		if (randomLootLevel > 0) {
			for (Map.Entry<Direction, NonNullList<ItemStack>> inventoryEntry : inventoryStacks.entrySet()) {
				WorldTools.getItemHandlerFromTile(world, pos, inventoryEntry.getKey()).ifPresent(itemHandler -> {
					InventoryTools.emptyInventory(itemHandler);
					InventoryTools.generateLootFor(world, itemHandler, world.random, randomLootLevel);
				});
			}
		} else if (legacyFeatures && inventoryStacks.containsKey(null) && !tag.contains("Items")) {
			WorldTools.getItemHandlerFromTile(world, pos, null)
					.ifPresent(itemHandler -> InventoryTools.insertItems(itemHandler, inventoryStacks.get(null), false));
		}
		if (randomLootLevel == 0 && tag != null && net.shadowmage.ancientwarfare.structure.util.LegacyItemStacks.lootFillOn() && !isSurvival(builder)
				&& world instanceof net.minecraft.server.level.ServerLevel) {
			List<Integer> slots = lootSlots(tag);
			if (!slots.isEmpty()) {
				fillFromLoot(world, pos, builder, slots);
			}
		}
		WorldTools.getTile(world, pos).ifPresent(te -> te.getPersistentData().putBoolean(GENERATED_INVENTORY_TAG, true));
		if (world instanceof net.minecraft.server.level.ServerLevel serverLevel) {
			net.shadowmage.ancientwarfare.structure.event.EventHandler.lockedContainersChanged(serverLevel, pos); //clients already watching learn of it
		}
		BlockTools.notifyBlockUpdate(world, pos);
	}

	/*
	 * Chest slots whose 1.12 item is from a mod that is not installed and has no tier 1 id: when the tile data is upgraded
	 * (first placement) each such stack becomes a marker {Slot, awLootFill, awLootOld: the old stack as text}. At each
	 * placement the markers are taken out of the tile data and the slots are filled from one loot table roll per chest
	 * (content_loot_fill), left empty in a survival build, or given the plain stand-in as before (switch off).
	 */
	private static final String LOOT_FILL_TAG = "awLootFill";
	private static final String LOOT_OLD_TAG = "awLootOld";
	private static final String ITEMS_TAG = "Items";
	private static final java.util.Map<net.shadowmage.ancientwarfare.structure.template.StructureTemplate, String> FACTIONS =
			java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());

	@Override
	protected void upgradeLegacyData() {
		if (legacyDataPending() && randomLootLevel == 0 && tag.contains(ITEMS_TAG, Tag.TAG_LIST) && !tag.contains("lootSettings")) {
			ListTag items = tag.getList(ITEMS_TAG, Tag.TAG_COMPOUND);
			for (int i = 0; i < items.size(); i++) {
				CompoundTag stack = items.getCompound(i);
				if (net.shadowmage.ancientwarfare.structure.util.LegacyItemStacks.lootFillId(stack) != null) {
					CompoundTag marker = new CompoundTag();
					marker.putByte("Slot", stack.getByte("Slot"));
					marker.putBoolean(LOOT_FILL_TAG, true);
					marker.putString(LOOT_OLD_TAG, stack.toString());
					items.set(i, marker);
				}
			}
		}
		super.upgradeLegacyData();
	}

	/* the slots of the markers, in slot order */
	private static List<Integer> lootSlots(CompoundTag data) {
		List<Integer> slots = new ArrayList<>();
		for (Tag t : data.getList(ITEMS_TAG, Tag.TAG_COMPOUND)) {
			CompoundTag entry = (CompoundTag) t;
			if (entry.getBoolean(LOOT_FILL_TAG)) {
				slots.add(entry.getByte("Slot") & 255);
			}
		}
		java.util.Collections.sort(slots);
		return slots;
	}

	private static boolean isSurvival(@Nullable IStructureBuilder builder) {
		return builder instanceof net.shadowmage.ancientwarfare.structure.template.build.StructureBuilderTicked;
	}

	@Override
	public CompoundTag dataForPlacement(@Nullable IStructureBuilder builder) {
		CompoundTag data = super.dataForPlacement(builder);
		if (data == null || lootSlots(data).isEmpty()) {
			return data;
		}
		data = data.copy();
		boolean fill = net.shadowmage.ancientwarfare.structure.util.LegacyItemStacks.lootFillOn();
		ListTag items = data.getList(ITEMS_TAG, Tag.TAG_COMPOUND);
		for (int i = items.size() - 1; i >= 0; i--) {
			CompoundTag entry = items.getCompound(i);
			if (!entry.getBoolean(LOOT_FILL_TAG)) {
				continue;
			}
			CompoundTag standIn = fill ? null : oldStandIn(entry);
			if (standIn == null) {
				items.remove(i); //filled after the tile is loaded, or left empty
			} else {
				standIn.putByte("Slot", entry.getByte("Slot"));
				items.set(i, standIn);
			}
		}
		return data;
	}

	/* the plain stand-in the old stack becomes as before, null when none */
	@Nullable
	private static CompoundTag oldStandIn(CompoundTag marker) {
		try {
			return net.shadowmage.ancientwarfare.structure.util.LegacyItemStacks.upgradeStack(net.minecraft.nbt.TagParser.parseTag(marker.getString(LOOT_OLD_TAG)));
		}
		catch (com.mojang.brigadier.exceptions.CommandSyntaxException e) {
			return null;
		}
	}

	/* one roll per chest, one rolled stack per marker slot in slot order, the rest dropped */
	private static void fillFromLoot(Level world, BlockPos pos, @Nullable IStructureBuilder builder, List<Integer> slots) {
		NonNullList<ItemStack> rolled = InventoryTools.getLootStacks(world, net.minecraft.world.phys.Vec3.atCenterOf(pos), lootSeed(world, builder, pos), lootTable(world, builder));
		WorldTools.getItemHandlerFromTile(world, pos, null).ifPresent(handler -> {
			for (int i = 0; i < slots.size() && i < rolled.size(); i++) {
				int slot = slots.get(i);
				if (slot >= handler.getSlots()) {
					continue;
				}
				if (handler instanceof net.neoforged.neoforge.items.IItemHandlerModifiable modifiable) {
					modifiable.setStackInSlot(slot, rolled.get(i));
				} else {
					handler.insertItem(slot, rolled.get(i), false);
				}
			}
		});
	}

	/* from the world seed, the template, the structure's content origin (the town centre for a town's pieces) and the chest */
	public static long lootSeed(Level world, @Nullable IStructureBuilder builder, BlockPos pos) {
		long key = builder != null ? builder.contentKey("loot_fill")
				: net.shadowmage.ancientwarfare.structure.util.ContentPicker.key(net.shadowmage.ancientwarfare.structure.util.ContentPicker.worldSeed(world), "", BlockPos.ZERO, "loot_fill");
		return it.unimi.dsi.fastutil.HashCommon.mix(key ^ it.unimi.dsi.fastutil.HashCommon.mix(pos.asLong()));
	}

	/*
	 * the faction table (ancientwarfare:chests/<faction>) when the template belongs to a faction and that table is loaded,
	 * else minecraft:chests/simple_dungeon. The faction: the most common factionName of the template's spawners
	 * (ConquestFaction, the same answer as the conquest record).
	 */
	public static net.minecraft.resources.ResourceLocation lootTable(Level world, @Nullable IStructureBuilder builder) {
		if (builder instanceof net.shadowmage.ancientwarfare.structure.template.build.StructureBuilder sb && sb.getTemplate() != null) {
			String faction = FACTIONS.computeIfAbsent(sb.getTemplate(), net.shadowmage.ancientwarfare.structure.util.ConquestFaction::of);
			net.minecraft.resources.ResourceLocation id = net.minecraft.resources.ResourceLocation.tryBuild("ancientwarfare", "chests/" + faction.toLowerCase(java.util.Locale.ROOT));
			if (!faction.isEmpty() && id != null && InventoryTools.lootTableExists(world, id)) {
				return id;
			}
		}
		return net.minecraft.world.level.storage.loot.BuiltInLootTables.SIMPLE_DUNGEON.location();
	}

	/* bind pass: the chest slots a loot roll fills are listed as such (stored 1.12 data and the parsed copy) */
	public void listLootFill(String templateName) {
		if (!net.shadowmage.ancientwarfare.structure.util.LegacyItemStacks.lootFillOn() || randomLootLevel != 0 || tag == null || tag.contains("lootSettings")) {
			return;
		}
		java.util.List<ListTag> lists = new ArrayList<>();
		lists.add(tag.getList(ITEMS_TAG, Tag.TAG_COMPOUND));
		for (CompoundTag side : unparsedInventories.values()) {
			lists.add(side.getCompound(INVENTORY_DATA_TAG).getList("inventoryContents", Tag.TAG_COMPOUND));
		}
		for (ListTag list : lists) {
			for (Tag t : list) {
				String id = net.shadowmage.ancientwarfare.structure.util.LegacyItemStacks.lootFillId((CompoundTag) t);
				if (id != null) {
					net.shadowmage.ancientwarfare.structure.util.ContentReport.INSTANCE.record(net.shadowmage.ancientwarfare.structure.registry.ContentMap.Kind.ITEM, id,
							net.shadowmage.ancientwarfare.structure.util.LegacyItemStacks.LOOT_FILL, templateName);
				}
			}
		}
	}

	@Override
	public boolean shouldReuseRule(Level world, BlockState state, int turns, BlockPos pos) {
		return false;
	}

	@Override
	public void writeRuleData(CompoundTag tag) {
		super.writeRuleData(tag);
		tag.putInt("lootLevel", randomLootLevel);
		tag.putBoolean(LEGACY_FEATURES_TAG, legacyFeatures);
		resolveInventories();

		for (Direction side : inventoryStacks.keySet()) {
			if (side == null) {
				writeInventoryForSide(tag, side);
			} else {
				if (!tag.contains(SIDED_INVENTORIES_TAG)) {
					tag.put(SIDED_INVENTORIES_TAG, new CompoundTag());
				}
				CompoundTag sidedTag = tag.getCompound(SIDED_INVENTORIES_TAG);
				CompoundTag sideTag = new CompoundTag();
				writeInventoryForSide(sideTag, side);
				sidedTag.put(side.getName(), sideTag);
			}
		}
	}

	private void writeInventoryForSide(CompoundTag tag, Direction side) {
		NonNullList<ItemStack> stacks = inventoryStacks.get(side);
		CompoundTag invData = new CompoundTag();
		invData.putInt("length", stacks.size());
		CompoundTag itemTag;
		ListTag list = new ListTag();
		ItemStack stack;
		for (int i = 0; i < stacks.size(); i++) {
			stack = stacks.get(i);
			if (stack.isEmpty()) {
				continue;
			}
			itemTag = NBTHelper.writeItemStack(stack);
			itemTag.putInt("slot", i);
			list.add(itemTag);
		}
		invData.put("inventoryContents", list);
		tag.put(INVENTORY_DATA_TAG, invData);
	}

	@Override
	public java.util.List<CompoundTag> getStoredData() {
		java.util.List<CompoundTag> ret = new java.util.ArrayList<>();
		if (tag != null) {
			ret.add(tag);
		}
		ret.addAll(unparsedInventories.values());
		return ret;
	}

	@Override
	public void parseRule(CompoundTag tag) {
		super.parseRule(tag);
		if (tag.contains(INVENTORY_DATA_TAG)) {
			unparsedInventories.put(null, tag);
		}
		if (tag.contains(SIDED_INVENTORIES_TAG)) {
			CompoundTag sidedTag = tag.getCompound(SIDED_INVENTORIES_TAG);
			for (String key : sidedTag.getAllKeys()) {
				Direction side = Direction.byName(key);
				if (side != null) {
					unparsedInventories.put(side, sidedTag.getCompound(key));
				}
			}
		}
		randomLootLevel = tag.getInt("lootLevel");
		legacyFeatures = !tag.contains(LEGACY_FEATURES_TAG) || tag.getBoolean(LEGACY_FEATURES_TAG);
	}

	private void parseInventoryForSide(CompoundTag tag, Direction side) {
		CompoundTag inventoryTag = tag.getCompound(INVENTORY_DATA_TAG);
		int length = inventoryTag.getInt("length");
		NonNullList<ItemStack> stacks = NonNullList.withSize(length, ItemStack.EMPTY);
		CompoundTag itemTag;
		ListTag list = inventoryTag.getList("inventoryContents", Tag.TAG_COMPOUND);
		int slot;
		ItemStack stack;
		for (int i = 0; i < list.size(); i++) {
			itemTag = list.getCompound(i);
			//port: 1.12 stack NBT of original templates is upgraded; a missing-mod slot a loot roll fills costs nothing
			stack = net.shadowmage.ancientwarfare.structure.util.LegacyItemStacks.readChestSlot(itemTag);
			if (!stack.isEmpty()) {
				slot = itemTag.getInt("slot");
				stacks.set(slot, stack);
			}
		}
		putInInventoryStacks(side, stacks);
	}

	@SuppressWarnings("squid:S1640") //need to use a null key as well which is not supported in EnumMap
	private void putInInventoryStacks(Direction side, NonNullList<ItemStack> stacks) {
		inventoryStacks.put(side, stacks);
	}

	@Override
	public String getPluginName() {
		return PLUGIN_NAME;
	}
}
