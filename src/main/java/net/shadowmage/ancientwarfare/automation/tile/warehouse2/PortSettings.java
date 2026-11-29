package net.shadowmage.ancientwarfare.automation.tile.warehouse2;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;
import net.shadowmage.ancientwarfare.core.util.NBTHelper;

import java.util.ArrayList;
import java.util.List;

/* A warehouse port's settings (saved as "settings", version 1; every field has a default). */
public class PortSettings {
	public static final int VERSION = 1;
	public static final int FILTER_SLOTS = 9;

	/* the block shows the mode too (BlockWarehousePort.MODE, "in" / "out" / "both") */
	public enum Mode implements net.minecraft.util.StringRepresentable {
		IN, OUT, BOTH;

		@Override
		public String getSerializedName() {
			return name().toLowerCase(java.util.Locale.ROOT);
		}
	}

	public enum FilterMode {ALLOW, BLOCK}

	/* a new port starts Out only (taking only: placing one does not make the interfaces strict); saved ports keep theirs */
	public static final Mode NEW_PORT_MODE = Mode.OUT;

	public Mode mode = NEW_PORT_MODE;
	public FilterMode filterMode = FilterMode.ALLOW;
	/* up to 9 stacks, count 1; an empty filter lets everything pass */
	public final List<ItemStack> filter = new ArrayList<>();

	public PortSettings() {
		for (int i = 0; i < FILTER_SLOTS; i++) {
			filter.add(ItemStack.EMPTY);
		}
	}

	/* does an item pass the filter (same item and components, wear aside: a used sword in the filter stands for all of its kind) */
	public boolean passes(ItemStack stack) {
		boolean listed = false;
		boolean any = false;
		for (ItemStack f : filter) {
			if (!f.isEmpty()) {
				any = true;
				if (sameIgnoringWear(f, stack)) {
					listed = true;
					break;
				}
			}
		}
		if (!any) {
			return true;
		}
		return filterMode == FilterMode.ALLOW ? listed : !listed;
	}

	/* same item and components apart from the damage component */
	public static boolean sameIgnoringWear(ItemStack a, ItemStack b) {
		if (!ItemStack.isSameItem(a, b)) {
			return false;
		}
		if (ItemStack.isSameItemSameComponents(a, b)) {
			return true;
		}
		return ItemStack.isSameItemSameComponents(unworn(a), unworn(b));
	}

	/* the item without wear (a filter slot is drawn this way); the stack itself when it has none */
	public static ItemStack unworn(ItemStack stack) {
		if (!stack.has(net.minecraft.core.component.DataComponents.DAMAGE)) {
			return stack;
		}
		ItemStack copy = stack.copy();
		copy.remove(net.minecraft.core.component.DataComponents.DAMAGE);
		return copy;
	}

	public CompoundTag save() {
		CompoundTag tag = new CompoundTag();
		tag.putInt("version", VERSION);
		tag.putString("mode", mode.name());
		tag.putString("filterMode", filterMode.name());
		ListTag list = new ListTag();
		for (int i = 0; i < filter.size(); i++) {
			if (!filter.get(i).isEmpty()) {
				CompoundTag e = new CompoundTag();
				e.putInt("index", i);
				e.put("item", NBTHelper.writeItemStack(filter.get(i)));
				list.add(e);
			}
		}
		tag.put("filter", list);
		return tag;
	}

	public void load(CompoundTag tag) {
		//a saved port without a mode was In (the default before new ports started Out)
		mode = parse(Mode.class, tag.getString("mode"), Mode.IN);
		filterMode = parse(FilterMode.class, tag.getString("filterMode"), FilterMode.ALLOW);
		for (int i = 0; i < FILTER_SLOTS; i++) {
			filter.set(i, ItemStack.EMPTY);
		}
		ListTag list = tag.getList("filter", Tag.TAG_COMPOUND);
		for (int i = 0; i < list.size(); i++) {
			CompoundTag e = list.getCompound(i);
			int index = e.getInt("index");
			if (index >= 0 && index < FILTER_SLOTS) {
				filter.set(index, NBTHelper.readItemStack(e.getCompound("item")).copyWithCount(1));
			}
		}
	}

	private static <E extends Enum<E>> E parse(Class<E> type, String name, E fallback) {
		for (E e : type.getEnumConstants()) {
			if (e.name().equals(name)) {
				return e;
			}
		}
		return fallback;
	}
}
