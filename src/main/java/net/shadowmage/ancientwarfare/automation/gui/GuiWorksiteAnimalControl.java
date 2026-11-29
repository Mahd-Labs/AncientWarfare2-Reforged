package net.shadowmage.ancientwarfare.automation.gui;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.shadowmage.ancientwarfare.automation.container.ContainerWorksiteAnimalControl;
import net.shadowmage.ancientwarfare.core.container.ContainerBase;
import net.shadowmage.ancientwarfare.core.gui.GuiContainerBase;
import net.shadowmage.ancientwarfare.core.gui.elements.Stepper;
import net.shadowmage.ancientwarfare.core.gui.kit.Kit;
import net.shadowmage.ancientwarfare.core.gui.kit.Painter;
import net.shadowmage.ancientwarfare.core.gui.kit.StatusStrip;
import net.shadowmage.ancientwarfare.core.gui.kit.StripText;
import net.shadowmage.ancientwarfare.core.gui.kit.Tile;
import net.shadowmage.ancientwarfare.core.gui.theme.Theme;
import org.lwjgl.glfw.GLFW;

import javax.annotation.Nullable;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;

/*
 * The animal farm's Herd tab: the most grown animals of each kind it keeps. Above the
 * number it kills grown ones; the young are never counted. A stepper per kind (1, shift 5, ctrl 0 / 64, wheel 1; above 64
 * by double-clicking the value and typing). Saved on close, as before, and before a tab switch.
 */
public class GuiWorksiteAnimalControl extends GuiContainerBase<ContainerWorksiteAnimalControl> {
	private static final int MAX_BY_CLICKS = 64;
	private Tile[] tabTiles;
	private final Stepper[] steppers = new Stepper[4];
	@Nullable
	private EditBox typing;
	private int typingRow = -1;

	public GuiWorksiteAnimalControl(ContainerBase par1Container) {
		super(par1Container, WorksiteTabs.W, WorksiteTabs.H);
	}

	@Override
	protected Theme.Set themeSet() {
		return Theme.relaid();
	}

	@Override
	public Component getTitle() {
		return getContainer().tileEntity.getBlockState().getBlock().getName();
	}

	private record Kind(String key, ItemStack egg, IntSupplier get, IntConsumer set) {}

	private Kind[] kinds() {
		ContainerWorksiteAnimalControl c = getContainer();
		return new Kind[] {
				new Kind("pigs", new ItemStack(Items.PIG_SPAWN_EGG), () -> c.maxPigs, v -> c.maxPigs = v),
				new Kind("sheep", new ItemStack(Items.SHEEP_SPAWN_EGG), () -> c.maxSheep, v -> c.maxSheep = v),
				new Kind("cows", new ItemStack(Items.COW_SPAWN_EGG), () -> c.maxCows, v -> c.maxCows = v),
				new Kind("chickens", new ItemStack(Items.CHICKEN_SPAWN_EGG), () -> c.maxChickens, v -> c.maxChickens = v)};
	}

	@Override
	public void initElements() {
		addGuiElement(new Painter(this::paint));
		tabTiles = WorksiteTabs.create(player, getContainer().tileEntity, WorksiteTabs.Tab.EXTRA, () -> {
			stopTyping(true);
			getContainer().sendSettingsToServer();
		}, () -> -1);
		for (int i = 0; i < tabTiles.length; i++) {
			addVanillaWidget(tabTiles[i], WorksiteTabs.tabX(i, tabTiles.length), 4);
		}
		Kind[] kinds = kinds();
		for (int i = 0; i < kinds.length; i++) {
			Kind kind = kinds[i];
			int row = i;
			steppers[i] = new Stepper(Component.translatable("guistrings.automation.hd." + kind.key()), 40, 0, MAX_BY_CLICKS, kind.get().getAsInt(), kind.set()::accept)
					.stripMode(14, () -> StripText.of(kind.get().getAsInt() <= 0 ? Component.translatable("guistrings.automation.hd.s.max0")
							: Component.translatable("guistrings.automation.hd.s.max", kind.get().getAsInt()), Component.translatable("guistrings.automation.hd.s.steps")))
					.steps(1, 5).onValueDoubleClicked(() -> startTyping(row))
					.setLimitReasons(null, "guistrings.automation.hd.s.limit");
			addVanillaWidget(steppers[i], 108, 42 + 20 * i);
		}
		statusStrip = new StatusStrip(1, WorksiteTabs.STRIP_Y, imageWidth - 2).idle(() -> StripText.of(
				WorksiteTabs.name(getContainer().tileEntity, WorksiteTabs.Tab.EXTRA, -1), Component.translatable("guistrings.automation.bd.s.saved")));
	}

	@Override
	public void setupElements() {
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTicks) {
		Kind[] kinds = kinds();
		for (int i = 0; i < kinds.length; i++) {
			steppers[i].setValue(kinds[i].get().getAsInt());
			steppers[i].visible = typingRow != i;
		}
		super.render(graphics, mouseX, mouseY, partialTicks);
	}

	private void paint(GuiGraphics graphics, int left, int top, int mouseX, int mouseY) {
		WorksiteTabs.paintHeader(graphics, left, top, getTitle(), WorksiteTabs.selectedTile(getContainer().tileEntity, tabTiles, WorksiteTabs.Tab.EXTRA), tabTiles.length);
		Kit.heading(graphics, Component.translatable("guistrings.automation.hd.heading"), left + 8, top + 30, 176);
		Kind[] kinds = kinds();
		for (int i = 0; i < kinds.length; i++) {
			int y = top + 42 + 20 * i;
			Kit.icon(graphics, kinds[i].egg(), left + 8, y - 1, false);
			Kit.text(graphics, Component.translatable("guistrings.automation.hd." + kinds[i].key()), left + 28, y + 3, 60, Theme.Colour.KIT_BODY.get(), false);
		}
		Kit.text(graphics, Component.translatable("guistrings.automation.hd.hint"), left + 8, top + 126, 176, Theme.Colour.KIT_HINT.get(), false);
	}

	@Nullable
	@Override
	protected StripText elementStrip(int mouseX, int mouseY) {
		return typing != null ? StripText.of(Component.translatable("guistrings.automation.hd.s.type"), null) : null;
	}

	/* double-click on a number: type any value (no upper limit, as before); Enter keeps it, Esc drops it */
	private void startTyping(int row) {
		stopTyping(false);
		typingRow = row;
		typing = new EditBox(font, 0, 0, 40, 14, Component.translatable("guistrings.automation.hd." + kinds()[row].key())) {
			@Override
			public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
				if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) {
					stopTyping(true);
					return true;
				}
				return super.keyPressed(keyCode, scanCode, modifiers);
			}
		};
		typing.setFilter(text -> text.chars().allMatch(Character::isDigit) && text.length() <= 6);
		typing.setValue(String.valueOf(kinds()[row].get().getAsInt()));
		addVanillaWidget(typing, 108 + Stepper.BUTTON, 42 + 20 * row);
		setFocused(typing);
		typing.setFocused(true);
	}

	private void stopTyping(boolean keep) {
		if (typing == null) {
			typingRow = -1;
			return;
		}
		if (keep && typingRow >= 0 && !typing.getValue().isEmpty()) {
			kinds()[typingRow].set().accept(Integer.parseInt(typing.getValue()));
		}
		removeVanillaWidget(typing);
		typing = null;
		typingRow = -1;
	}

	@Override
	public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
		if (typing != null && keyCode == GLFW.GLFW_KEY_ESCAPE) {
			stopTyping(false);
			return true;
		}
		if (tabTiles != null && WorksiteTabs.key(keyCode, modifiers, getContainer().tileEntity, tabTiles, WorksiteTabs.Tab.EXTRA)) {
			return true;
		}
		return super.keyPressed(keyCode, scanCode, modifiers);
	}

	/* E or Esc: saved, and the whole screen closes (the Farm tab is the way back) */
	@Override
	protected boolean onGuiCloseRequested() {
		stopTyping(true);
		getContainer().sendSettingsToServer();
		return super.onGuiCloseRequested();
	}
}
