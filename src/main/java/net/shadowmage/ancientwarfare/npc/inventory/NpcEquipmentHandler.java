package net.shadowmage.ancientwarfare.npc.inventory;

import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.IItemHandlerModifiable;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import net.shadowmage.ancientwarfare.npc.entity.NpcBase;
import net.shadowmage.ancientwarfare.npc.entity.NpcClasses;
import net.shadowmage.ancientwarfare.npc.item.ItemUpkeepOrder;

public class NpcEquipmentHandler implements IItemHandlerModifiable {

	private static final int SIZE_INVENTORY = 8;
	private final NpcBase npc;

	public NpcEquipmentHandler(NpcBase npc) {
		this.npc = npc;
	}

	@Override
	public int getSlots() {
		return SIZE_INVENTORY;
	}

	private int validateSlotIndex(final int slot) {
		if (slot < 0 || slot >= SIZE_INVENTORY) { throw new IllegalArgumentException("Slot " + slot + " not in valid range - [0," + SIZE_INVENTORY + ")"); }
		return slot;
	}

	@Override
	public ItemStack getStackInSlot(int slot) {
		return npc.getItemBySlot(validateSlotIndex(slot));
	}

	@Override
	public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
		if (stack.isEmpty()) {
			return ItemStack.EMPTY;
		}

		validateSlotIndex(slot);
		//the same rule as a click on the slot (SlotItemHandler.mayPlace asks isItemValid)
		if (!isItemValid(slot, stack)) {
			return stack;
		}

		ItemStack existing = npc.getItemBySlot(slot);

		int limit = getStackLimit(slot, stack);

		if (!existing.isEmpty()) {
			if (!ItemStack.isSameItemSameComponents(stack, existing)) {
				return stack;
			}

			limit -= existing.getCount();
		}

		if (limit <= 0) {
			return stack;
		}

		boolean reachedLimit = stack.getCount() > limit;

		if (!simulate) {
			if (existing.isEmpty()) {
				npc.setItemSlot(slot, reachedLimit ? stack.copyWithCount(limit) : stack);
			} else {
				existing.grow(reachedLimit ? limit : stack.getCount());
			}
		}

		return reachedLimit ? stack.copyWithCount(stack.getCount() - limit) : ItemStack.EMPTY;

	}

	private int getStackLimit(final int slot, ItemStack stack) {
		return Math.min(getSlotLimit(slot), stack.getMaxStackSize());
	}

	@Override
	public ItemStack extractItem(int slot, int amount, boolean simulate) {
		if (amount == 0) {
			return ItemStack.EMPTY;
		}

		validateSlotIndex(slot);

		ItemStack existing = npc.getItemBySlot(slot);

		if (existing.isEmpty()) {
			return ItemStack.EMPTY;
		}

		final int toExtract = Math.min(amount, existing.getMaxStackSize());

		if (existing.getCount() <= toExtract) {
			if (!simulate) {
				npc.setItemSlot(slot, ItemStack.EMPTY);
			}

			return existing;
		} else {
			if (!simulate) {
				npc.setItemSlot(slot, existing.copyWithCount(existing.getCount() - toExtract));
			}

			return existing.copyWithCount(toExtract);
		}
	}

	@Override
	public int getSlotLimit(int slot) {
		return slot == NpcBase.UPKEEP_SLOT || slot == NpcBase.ORDER_SLOT || slot > 1 && slot < NpcBase.ORDER_SLOT ? 1 : 64;
	}

	@Override
	public boolean isItemValid(int slot, ItemStack stack) {
		if (slot == NpcBase.UPKEEP_SLOT) {
			return stack.getItem() instanceof ItemUpkeepOrder;
		} else if (slot == NpcBase.ORDER_SLOT) {
			return npc.isValidOrdersStack(stack);
		} else if (slot > 1 && slot < NpcBase.ORDER_SLOT) {
			return npc.getEquipmentSlotForItem(stack) == EquipmentSlot.values()[slot];
		} else if (slot == 0) {
			return mainHandTakes(npc, stack);
		}
		return true;
	}

	/* a classed NPC's main hand takes only its class's gear; a legacy NPC's takes anything (its hand decides its class) */
	public static boolean mainHandTakes(NpcBase npc, ItemStack stack) {
		String npcClass = npc.getNpcClass();
		return npcClass.isEmpty() || NpcClasses.classOf(stack, npc.getNpcType()).equals(npcClass);
	}

	@Override
	public void setStackInSlot(int slot, ItemStack stack) {
		validateSlotIndex(slot);
		if (ItemStack.matches(npc.getItemBySlot(slot), stack)) {
			return;
		}
		npc.setItemSlot(slot, stack);
	}
}
