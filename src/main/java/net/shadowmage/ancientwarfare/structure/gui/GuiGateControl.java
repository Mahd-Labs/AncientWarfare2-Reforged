package net.shadowmage.ancientwarfare.structure.gui;

import net.minecraft.network.chat.Component;
import net.shadowmage.ancientwarfare.core.container.ContainerBase;
import net.shadowmage.ancientwarfare.core.gui.GuiContainerBase;
import net.shadowmage.ancientwarfare.core.gui.kit.Kit;
import net.shadowmage.ancientwarfare.core.gui.kit.Painter;
import net.shadowmage.ancientwarfare.core.gui.kit.StatusStrip;
import net.shadowmage.ancientwarfare.core.gui.kit.StripText;
import net.shadowmage.ancientwarfare.core.gui.kit.Tile;
import net.shadowmage.ancientwarfare.core.gui.theme.Theme;
import net.shadowmage.ancientwarfare.structure.container.ContainerGateControl;

/* the gate in the dark set (192 x 68): one tile packs it up, with two clicks */
public class GuiGateControl extends GuiContainerBase<ContainerGateControl> {
	private static final int W = 192;
	private static final int H = 68;
	private static final long CONFIRM_MS = 3000;
	private long confirmUntil;

	public GuiGateControl(ContainerBase container) {
		this(container, W, H);
	}

	public GuiGateControl(ContainerBase container, int imageWidth, int imageHeight) {
		super(container, imageWidth, imageHeight);
	}

	@Override
	protected Theme.Set themeSet() {
		return Theme.relaid();
	}

	@Override
	public Component getTitle() {
		return getContainer().entity.getPickedResult(null).getHoverName();
	}

	private boolean confirming() {
		return net.minecraft.Util.getMillis() < confirmUntil;
	}

	@Override
	public void initElements() {
		addGuiElement(new Painter((graphics, left, top, mx, my) -> Kit.header(graphics, left, top, W, getContainer().entity.getPickedResult(null), getTitle())));
		statusStrip = new StatusStrip(1, 44, W - 2).idle(() -> null);
		Tile pack = new Tile(120, 16, Component.empty(), b -> {
			long now = net.minecraft.Util.getMillis();
			if (now < confirmUntil) {
				confirmUntil = 0;
				getContainer().repackGate();
				closeGui();
			} else {
				confirmUntil = now + CONFIRM_MS;
			}
		}).text(() -> confirming() ? Component.translatable("guistrings.vehicle.pack_sure").withColor(Theme.Colour.KIT_REFUSE.get())
				: Component.translatable("guistrings.gate.pack"))
				.strip(() -> StripText.of(Component.translatable("guistrings.gate.s.pack"), Component.translatable("guistrings.gate.s.pack2")));
		addVanillaWidget(pack, 8, 26);
	}

	@Override
	public void setupElements() {
	}

	/* for the showcase: the first click done, "Sure?" showing */
	public void armForChecks() {
		confirmUntil = net.minecraft.Util.getMillis() + 60000;
	}
}
