package net.shadowmage.ancientwarfare.automation.gui;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.shadowmage.ancientwarfare.automation.container.ContainerChunkLoaderDeluxe;
import net.shadowmage.ancientwarfare.core.container.ContainerBase;
import net.shadowmage.ancientwarfare.core.gui.GuiContainerBase;
import net.shadowmage.ancientwarfare.core.gui.kit.Kit;
import net.shadowmage.ancientwarfare.core.gui.kit.Painter;
import net.shadowmage.ancientwarfare.core.gui.kit.StatusStrip;
import net.shadowmage.ancientwarfare.core.gui.kit.StripText;
import net.shadowmage.ancientwarfare.core.gui.kit.Tile;
import net.shadowmage.ancientwarfare.core.gui.theme.Theme;

/* the deluxe chunk loader in the dark set (144 x 140): the 5 x 5 chunks around it, a click keeps one loaded or not */
public class GuiChunkLoaderDeluxe extends GuiContainerBase<ContainerChunkLoaderDeluxe> {
	private static final int W = 144;
	private static final int H = 140;
	private static final int CELL = 18;
	private static final int X0 = 27;
	private static final int Y0 = 26;

	public GuiChunkLoaderDeluxe(ContainerBase container) {
		super(container, W, H);
	}

	@Override
	protected Theme.Set themeSet() {
		return Theme.relaid();
	}

	@Override
	public Component getTitle() {
		return Component.translatable("gui.ancientwarfare.title.chunk_loader_deluxe");
	}

	private int cx() {
		return getContainer().tileEntity.getBlockPos().getX() >> 4;
	}

	private int cz() {
		return getContainer().tileEntity.getBlockPos().getZ() >> 4;
	}

	private boolean kept(ChunkPos pos) {
		return pos.x == cx() && pos.z == cz() || getContainer().ccipSet.contains(pos);
	}

	private int keptCount() {
		int n = 0;
		for (int x = -2; x <= 2; x++) {
			for (int z = -2; z <= 2; z++) {
				if (kept(new ChunkPos(cx() + x, cz() + z))) {
					n++;
				}
			}
		}
		return n;
	}

	@Override
	public void initElements() {
		addGuiElement(new Painter(this::paint));
		statusStrip = new StatusStrip(1, 118, W - 2).idle(() -> StripText.of(Component.translatable("guistrings.chunkloader.count", keptCount(), 25), null));
		for (int x = -2; x <= 2; x++) {
			for (int z = -2; z <= 2; z++) {
				int dx = x;
				int dz = z;
				boolean home = x == 0 && z == 0;
				Tile cell = new Tile(16, 16, Component.empty(), b -> {
					if (!home) {
						getContainer().force(new ChunkPos(cx() + dx, cz() + dz));
					}
				}).selected(() -> kept(new ChunkPos(cx() + dx, cz() + dz))).strip(() -> {
					ChunkPos pos = new ChunkPos(cx() + dx, cz() + dz);
					if (home) {
						return StripText.of(Component.translatable("guistrings.chunkloader.s.home"), null);
					}
					return StripText.of(Component.translatable(kept(pos) ? "guistrings.chunkloader.s.on" : "guistrings.chunkloader.s.off", pos.x, pos.z),
							Component.translatable("guistrings.chunkloader.s.cell2"));
				});
				addVanillaWidget(cell, X0 + CELL * (x + 2), Y0 + CELL * (z + 2));
			}
		}
	}

	@Override
	public void setupElements() {
	}

	private void paint(GuiGraphics graphics, int left, int top, int mouseX, int mouseY) {
		Kit.header(graphics, left, top, W, new ItemStack(getContainer().tileEntity.getBlockState().getBlock().asItem()), getTitle());
		graphics.renderOutline(left + X0 + 2 * CELL, top + Y0 + 2 * CELL, 16, 16, Theme.Colour.KIT_EDGE.get());
	}
}
