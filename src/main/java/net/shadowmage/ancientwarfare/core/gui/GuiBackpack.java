package net.shadowmage.ancientwarfare.core.gui;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.shadowmage.ancientwarfare.core.container.ContainerBackpack;
import net.shadowmage.ancientwarfare.core.container.ContainerBase;

public class GuiBackpack extends GuiContainerBase<ContainerBackpack> {

	public GuiBackpack(ContainerBase container) {
		super(container, 192, ((ContainerBackpack) container).guiHeight);
	}

	@Override
	protected net.shadowmage.ancientwarfare.core.gui.theme.Theme.Set themeSet() {
		return net.shadowmage.ancientwarfare.core.gui.theme.Theme.relaid();
	}

	private net.minecraft.world.item.ItemStack held() {
		return player.getItemInHand(getContainer().hand);
	}

	/* the backpack's name (a renamed one is cut to the title room) */
	@Override
	public net.minecraft.network.chat.Component getTitle() {
		return held().getHoverName();
	}

	private int hotbarY() {
		return 30 + 18 * getContainer().rows + 58;
	}

	@Override
	public void initElements() {
		int rows = getContainer().rows;
		addGuiElement(new net.shadowmage.ancientwarfare.core.gui.kit.Painter((graphics, left, top, mx, my) -> {
			net.shadowmage.ancientwarfare.core.gui.kit.Kit.header(graphics, left, top, imageWidth, held(), getTitle());
			net.shadowmage.ancientwarfare.core.gui.kit.Kit.rule(graphics, left + 4, top + 26 + 18 * rows, 184);
			int index = getContainer().backpackSlotIndex;
			if (index >= 0) {
				//the hotbar slot that holds this backpack: shown greyed, it can't move
				net.shadowmage.ancientwarfare.core.gui.kit.Kit.well(graphics, left + 15 + 18 * index, top + hotbarY() - 1, 18, 18);
				net.shadowmage.ancientwarfare.core.gui.kit.Kit.icon(graphics, held(), left + 16 + 18 * index, top + hotbarY(), true);
			}
		}));
		statusStrip = new net.shadowmage.ancientwarfare.core.gui.kit.StatusStrip(1, 108 + 18 * rows, imageWidth - 2)
				.idle(() -> net.shadowmage.ancientwarfare.core.gui.kit.StripText.of(
						net.minecraft.network.chat.Component.translatable("guistrings.backpack.idle", getContainer().slots.size() - getContainer().playerSlots), null));
	}

	@javax.annotation.Nullable
	@Override
	protected net.shadowmage.ancientwarfare.core.gui.kit.StripText elementStrip(int mouseX, int mouseY) {
		int index = getContainer().backpackSlotIndex;
		int x = mouseX - leftPos - 16 - 18 * index;
		int y = mouseY - topPos - hotbarY();
		if (index >= 0 && x >= 0 && x < 16 && y >= 0 && y < 16) {
			return net.shadowmage.ancientwarfare.core.gui.kit.StripText.refused(net.minecraft.network.chat.Component.translatable("guistrings.backpack.s.locked"), null);
		}
		return null;
	}

	@Override
	public void setupElements() {
	}

	@Override
	protected boolean checkHotbarKeyPressed(int keyCode, int scanCode)//this code handles whether to allow the backpack to be moved from its slot via the number keys
	{
		boolean callSuper = true;
		for (int slot = 0; slot < 9; slot++) {
			if (this.minecraft.options.keyHotbarSlots[slot].isActiveAndMatches(InputConstants.getKey(keyCode, scanCode)) && slot == getContainer().backpackSlotIndex) {
				callSuper = false;
			}
		}
		return callSuper && super.checkHotbarKeyPressed(keyCode, scanCode);
	}

	/*
	 * 1.12 routed hotbar keys bound to mouse buttons through checkHotbarKeys as well; in 1.21.1 that path is private,
	 * so the swap with the backpack's own hotbar slot is also refused here.
	 */
	@Override
	protected void slotClicked(Slot slot, int slotId, int mouseButton, ClickType type) {
		if (type == ClickType.SWAP && mouseButton == getContainer().backpackSlotIndex) {
			return;
		}
		super.slotClicked(slot, slotId, mouseButton, type);
	}

}
