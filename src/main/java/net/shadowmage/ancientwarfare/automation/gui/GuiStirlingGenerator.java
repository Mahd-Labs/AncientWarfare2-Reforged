package net.shadowmage.ancientwarfare.automation.gui;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.SlotItemHandler;
import net.shadowmage.ancientwarfare.automation.container.ContainerStirlingGenerator;
import net.shadowmage.ancientwarfare.core.container.ContainerBase;
import net.shadowmage.ancientwarfare.core.gui.GuiContainerBase;
import net.shadowmage.ancientwarfare.core.gui.kit.Kit;
import net.shadowmage.ancientwarfare.core.gui.kit.Painter;
import net.shadowmage.ancientwarfare.core.gui.kit.StatusStrip;
import net.shadowmage.ancientwarfare.core.gui.kit.StripText;
import net.shadowmage.ancientwarfare.core.gui.theme.Theme;

import javax.annotation.Nullable;
import java.util.Locale;

/* the Stirling generator in the dark set (192 x 196): the fuel slot, how long it still burns, the torque it holds */
public class GuiStirlingGenerator extends GuiContainerBase<ContainerStirlingGenerator> {
	private static final int W = 192;
	private static final int H = 196;

	public GuiStirlingGenerator(ContainerBase container) {
		super(container, W, H);
	}

	@Override
	protected Theme.Set themeSet() {
		return Theme.relaid();
	}

	@Override
	public Component getTitle() {
		return Component.translatable("gui.ancientwarfare.title.stirling_generator"); //the block's own name key has no text
	}

	private boolean cold() {
		return getContainer().burnTime <= 0 && getContainer().getSlot(0).getItem().isEmpty();
	}

	@Override
	public void initElements() {
		addGuiElement(new Painter(this::paint));
		statusStrip = new StatusStrip(1, 172, W - 2).idle(() -> cold() ? StripText.refused(Component.translatable("guistrings.stirling.no_fuel"), null)
				: StripText.of(Component.translatable("guistrings.stirling.idle"), null));
	}

	@Override
	public void setupElements() {
	}

	private void paint(GuiGraphics graphics, int left, int top, int mouseX, int mouseY) {
		ContainerStirlingGenerator c = getContainer();
		Kit.header(graphics, left, top, W, new ItemStack(c.tileEntity.getBlockState().getBlock().asItem()), getTitle());
		Kit.heading(graphics, Component.translatable("guistrings.stirling.fuel"), left + 8, top + 26, 176);
		int sec = Theme.Colour.KIT_SEC.get();
		graphics.fill(left + 40, top + 42, left + 184, top + 48, Theme.Colour.KIT_RULE.get());
		if (c.burnTimeBase > 0 && c.burnTime > 0) {
			graphics.fill(left + 40, top + 42, left + 40 + Math.round(144F * Math.min(1F, (float) c.burnTime / c.burnTimeBase)), top + 48, Theme.Colour.GOOD.get());
			int seconds = c.burnTime / 20;
			Kit.text(graphics, Component.translatable("guistrings.stirling.burning", String.format(Locale.ROOT, "%d:%02d", seconds / 60, seconds % 60)),
					left + 40, top + 52, 144, sec, false);
		} else {
			Kit.text(graphics, Component.translatable("guistrings.stirling.cold"), left + 40, top + 52, 144, sec, false);
		}
		double max = c.tileEntity.getMaxTorque(null);
		graphics.fill(left + 8, top + 66, left + 184, top + 72, Theme.Colour.KIT_RULE.get());
		if (max > 0) {
			graphics.fill(left + 8, top + 66, left + 8 + (int) Math.round(176 * Math.min(1D, c.energy / max)), top + 72, Theme.Colour.GOOD.get());
		}
		Kit.text(graphics, Component.translatable("guistrings.stirling.energy", String.format(Locale.ROOT, "%.2f", c.energy), String.format(Locale.ROOT, "%.2f", max)),
				left + 8, top + 76, 176, sec, false);
		Kit.rule(graphics, left + 4, top + 88, 184);
	}

	@Nullable
	@Override
	protected StripText slotStrip(Slot slot) {
		return slot instanceof SlotItemHandler ? StripText.of("guistrings.stirling.s.fuel", null) : null;
	}
}
