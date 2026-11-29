package net.shadowmage.ancientwarfare.npc.gui;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.shadowmage.ancientwarfare.core.container.ContainerBase;
import net.shadowmage.ancientwarfare.core.gui.GuiContainerBase;
import net.shadowmage.ancientwarfare.core.gui.elements.Stepper;
import net.shadowmage.ancientwarfare.core.gui.kit.Kit;
import net.shadowmage.ancientwarfare.core.gui.kit.Painter;
import net.shadowmage.ancientwarfare.core.gui.kit.StatusStrip;
import net.shadowmage.ancientwarfare.core.gui.kit.StripText;
import net.shadowmage.ancientwarfare.core.gui.kit.Tile;
import net.shadowmage.ancientwarfare.core.gui.theme.Theme;
import net.shadowmage.ancientwarfare.core.input.InputHandler;
import net.shadowmage.ancientwarfare.npc.container.ContainerUpkeepOrder;
import net.shadowmage.ancientwarfare.npc.init.AWNPCItems;

import javax.annotation.Nullable;
import java.util.Optional;

/*
 * The upkeep order, relaid in the dark set: 256 x 92, no player inventory. The one place the
 * NPC takes its food from (block, name, position), the face it takes it through (click: next, right-click: previous) and
 * how much it takes, in minutes (stored as ticks, 1200 a minute, as before). Changes are sent once, on close, as before.
 */
public class GuiUpkeepOrder extends GuiContainerBase<ContainerUpkeepOrder> {
	private static final int W = 256;
	private static final int H = 92;
	private static final int STRIP_Y = 72;
	private static final int TICKS_PER_MINUTE = 1200;

	private boolean hasChanged = false;
	private Tile side;
	private Stepper food;

	public GuiUpkeepOrder(ContainerBase container) {
		super(container, W, H);
	}

	@Override
	protected Theme.Set themeSet() {
		return Theme.relaid();
	}

	@Override
	public Component getTitle() {
		return new ItemStack(AWNPCItems.UPKEEP_ORDER.get()).getHoverName();
	}

	private Optional<BlockPos> place() {
		return getContainer().upkeepOrder.getUpkeepPosition();
	}

	private Component sideName() {
		Direction dir = getContainer().upkeepOrder.getUpkeepBlockSide();
		return Component.translatable("guistrings.inventory.direction." + (dir == null ? "down" : dir.getName()));
	}

	private int minutes() {
		return getContainer().upkeepOrder.getUpkeepAmount() / TICKS_PER_MINUTE;
	}

	private Component blockName() {
		ItemStack block = getContainer().upkeepBlock;
		return block.isEmpty() ? Component.translatable("guistrings.npc.wo.not_loaded") : block.getHoverName();
	}

	@Override
	public void initElements() {
		addGuiElement(new Painter(this::paint));
		statusStrip = new StatusStrip(1, STRIP_Y, W - 2).idle(() -> StripText.of(Component.translatable(place().isPresent() ? "guistrings.npc.uo.s.block2" : "guistrings.npc.uo.empty"),
				Component.translatable("guistrings.npc.wo.idle2")));
		side = new Tile(60, 16, Component.empty(), b -> {
			//six faces: five steps forward is one back
			for (int i = 0; i < (b == 1 ? 5 : 1); i++) {
				getContainer().upkeepOrder.changeBlockSide();
			}
			hasChanged = true;
		}).text(this::sideName).rightClicks()
				.strip(() -> StripText.of(Component.translatable("guistrings.npc.uo.s.side", sideName()), Component.translatable("guistrings.npc.uo.s.side2")));
		addVanillaWidget(side, 52, 48);
		food = new Stepper(Component.translatable("guistrings.npc.uo.food_for"), 40, 1, 60, minutes(), value -> {
			getContainer().upkeepOrder.setUpkeepAmount(value * TICKS_PER_MINUTE);
			hasChanged = true;
		}).stripMode(16, () -> StripText.of(Component.translatable("guistrings.npc.uo.s.food", minutes()), Component.translatable("guistrings.npc.uo.s.food2")))
				.format(m -> Component.translatable("guistrings.npc.uo.minutes", m).getString());
		addVanillaWidget(food, 172, 48);
	}

	@Override
	public void setupElements() {
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTicks) {
		boolean shown = place().isPresent();
		side.visible = shown;
		side.active = shown;
		food.visible = shown;
		food.active = shown;
		food.setValue(minutes());
		super.render(graphics, mouseX, mouseY, partialTicks);
	}

	private void paint(GuiGraphics graphics, int left, int top, int mouseX, int mouseY) {
		Kit.icon(graphics, new ItemStack(AWNPCItems.UPKEEP_ORDER.get()), left + 4, top + 4, false);
		Kit.title(graphics, getTitle(), left + 24, top + 8, 220, Theme.Colour.KIT_TITLE.get(), false);
		if (place().isEmpty()) {
			graphics.drawString(font, Component.translatable("guistrings.npc.uo.empty"), left + 8, top + 30, Theme.Colour.KIT_BODY.get(), false);
			Kit.text(graphics, Component.translatable("guistrings.npc.uo.empty2", InputHandler.ALT_ITEM_USE_1.getTranslatedKeyMessage()), left + 8, top + 42, 240,
					Theme.Colour.KIT_HINT.get(), false);
			return;
		}
		BlockPos pos = place().get();
		ItemStack block = getContainer().upkeepBlock;
		Kit.icon(graphics, block.isEmpty() ? new ItemStack(AWNPCItems.UPKEEP_ORDER.get()) : block, left + 8, top + 24, block.isEmpty());
		Kit.text(graphics, blockName(), left + 28, top + 28, 108, Theme.Colour.KIT_BODY.get(), false);
		Kit.text(graphics, Component.literal(pos.getX() + " " + pos.getY() + " " + pos.getZ()), left + 140, top + 28, 108, Theme.Colour.KIT_SEC.get(), false);
		graphics.drawString(font, Component.translatable("guistrings.npc.uo.side"), left + 8, top + 52, Theme.Colour.KIT_SEC.get(), false);
		graphics.drawString(font, Component.translatable("guistrings.npc.uo.food_for"), left + 124, top + 52, Theme.Colour.KIT_SEC.get(), false);
	}

	@Nullable
	@Override
	protected StripText elementStrip(int mouseX, int mouseY) {
		int x = mouseX - leftPos;
		int y = mouseY - topPos;
		if (place().isPresent() && x >= 4 && x < 252 && y >= 24 && y < 44) {
			BlockPos pos = place().get();
			return StripText.of(Component.translatable("guistrings.npc.uo.s.block", blockName(), pos.getX() + " " + pos.getY() + " " + pos.getZ()),
					Component.translatable("guistrings.npc.uo.s.block2"));
		}
		return null;
	}

	@Override
	protected boolean onGuiCloseRequested() {
		if (hasChanged) {
			getContainer().onClose();
		}
		return super.onGuiCloseRequested();
	}
}
