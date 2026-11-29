package net.shadowmage.ancientwarfare.automation.container;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.shadowmage.ancientwarfare.automation.tile.warehouse2.PortSettings;
import net.shadowmage.ancientwarfare.automation.tile.warehouse2.TileWarehousePort;
import net.shadowmage.ancientwarfare.core.container.ContainerTileBase;
import net.shadowmage.ancientwarfare.core.util.NBTHelper;

/* The port screen: its mode, filter and how many kinds it shows; the player's inventory to pick filter items from. */
public class ContainerWarehousePort extends ContainerTileBase<TileWarehousePort> {
	private static final int SEND_EVERY = 40;
	/* client: what the server sent */
	public final PortSettings settings = new PortSettings();
	public boolean linked;
	public int shown;
	public int total;
	/* client: this player may change the port (the warehouse owner's team) */
	public boolean mayChange;
	/* the block is a network link (the same screen, its own texts); both sides know it from the block entity */
	public final boolean isLink;
	/* client: AE2 or Refined Storage 2 is loaded on the server (a link with neither does nothing) */
	public boolean modLoaded;
	private int ticks;

	/* the link's idle line: "1 kind" in the singular, else "N kinds" */
	public static net.minecraft.network.chat.Component linkIdleText(int total) {
		return total == 1 ? net.minecraft.network.chat.Component.translatable("guistrings.link.s.idle1")
				: net.minecraft.network.chat.Component.translatable("guistrings.link.s.idle", total);
	}

	public ContainerWarehousePort(Player player, int x, int y, int z) {
		super(player, x, y, z);
		isLink = tileEntity instanceof net.shadowmage.ancientwarfare.automation.tile.warehouse2.TileWarehouseNetworkLink;
		addPlayerSlots(16, 138, 4);
	}

	@Override
	public void sendInitData() {
		CompoundTag tag = new CompoundTag();
		tag.put("settings", tileEntity.getSettings().save());
		tag.putBoolean("linked", tileEntity.getController().isPresent());
		int[] counts = tileEntity.shownAndTotal();
		tag.putInt("shown", counts[0]);
		tag.putInt("total", counts[1]);
		tag.putBoolean("mayChange", tileEntity.mayChange(player));
		tag.putBoolean("isLink", isLink);
		tag.putBoolean("modLoaded", net.shadowmage.ancientwarfare.automation.tile.warehouse2.TileWarehouseNetworkLink.storageModLoaded());
		sendDataToClient(tag);
	}

	@Override
	public void detectAndSendChanges() {
		super.detectAndSendChanges();
		if (!player.level().isClientSide && ++ticks % SEND_EVERY == 0) {
			sendInitData();
		}
	}

	@Override
	public ItemStack transferStackInSlot(Player player, int slotClickedIndex) {
		return ItemStack.EMPTY; //the player's slots only: nothing to shift-click into
	}

	/* client: a settings change ({set: "mode" / "filterMode", value} or {set: "filterSlot", index, item}) */
	public void sendSetting(CompoundTag change) {
		if (!mayChange) {
			return;
		}
		applySetting(settings, change);
		sendDataToServer(change);
	}

	/* one change; unknown values and indexes are refused. true: applied */
	public static boolean applySetting(PortSettings settings, CompoundTag change) {
		switch (change.getString("set")) {
			case "mode" -> {
				for (PortSettings.Mode m : PortSettings.Mode.values()) {
					if (m.name().equals(change.getString("value"))) {
						settings.mode = m;
						return true;
					}
				}
				return false;
			}
			case "filterMode" -> {
				for (PortSettings.FilterMode m : PortSettings.FilterMode.values()) {
					if (m.name().equals(change.getString("value"))) {
						settings.filterMode = m;
						return true;
					}
				}
				return false;
			}
			case "filterSlot" -> {
				int index = change.getInt("index");
				if (index < 0 || index >= PortSettings.FILTER_SLOTS) {
					return false;
				}
				ItemStack item = NBTHelper.readItemStack(change.getCompound("item"));
				settings.filter.set(index, item.isEmpty() ? ItemStack.EMPTY : item.copyWithCount(1));
				return true;
			}
			default -> {
				return false;
			}
		}
	}

	@Override
	public void handlePacketData(CompoundTag tag) {
		if (!player.level().isClientSide && tag.contains("set")) {
			//only the warehouse owner's team; the screen gets the port's settings back either way
			if (tileEntity.mayChange(player) && applySetting(tileEntity.getSettings(), tag)) {
				tileEntity.onSettingsChanged();
			}
			sendInitData();
			return;
		}
		if (player.level().isClientSide && tag.contains("settings")) {
			settings.load(tag.getCompound("settings"));
			linked = tag.getBoolean("linked");
			shown = tag.getInt("shown");
			total = tag.getInt("total");
			mayChange = tag.getBoolean("mayChange");
			modLoaded = tag.getBoolean("modLoaded");
			refreshGui();
		}
	}
}
