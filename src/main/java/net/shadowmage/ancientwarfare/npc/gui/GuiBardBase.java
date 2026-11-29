package net.shadowmage.ancientwarfare.npc.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.shadowmage.ancientwarfare.core.container.ContainerBase;
import net.shadowmage.ancientwarfare.core.gui.GuiContainerBase;
import net.shadowmage.ancientwarfare.core.gui.elements.Stepper;
import net.shadowmage.ancientwarfare.core.gui.kit.Kit;
import net.shadowmage.ancientwarfare.core.gui.kit.Painter;
import net.shadowmage.ancientwarfare.core.gui.kit.RowScroll;
import net.shadowmage.ancientwarfare.core.gui.kit.StatusStrip;
import net.shadowmage.ancientwarfare.core.gui.kit.StripText;
import net.shadowmage.ancientwarfare.core.gui.kit.Tile;
import net.shadowmage.ancientwarfare.core.gui.theme.Theme;
import net.shadowmage.ancientwarfare.core.network.NetworkHandler;
import net.shadowmage.ancientwarfare.core.util.SongPlayData;
import net.shadowmage.ancientwarfare.core.util.SongPlayData.SongEntry;
import net.shadowmage.ancientwarfare.npc.entity.NpcBase;
import org.lwjgl.glfw.GLFW;

import javax.annotation.Nullable;
import java.util.IdentityHashMap;
import java.util.Locale;
import java.util.Map;

/*
 * The bard's tunes in the dark set (the player's bard and the creative faction bard): 256 x 240, no inventory.
 * When it plays (greets players, order, the pause between tunes as m:ss), and the tunes: a sound id field checked while
 * typing, ▶ plays it to this player only, ▲ ▼ ✘, length and volume steppers. Saved on close, as before (the screen's own
 * copy goes to the server). No packet or save change: delays stay in ticks underneath.
 */
public abstract class GuiBardBase<C extends ContainerBase> extends GuiContainerBase<C> {
	private static final int W = 256;
	private static final int H = 240;
	private static final int STRIP_Y = 216;
	private static final int LIST_Y = 96;
	private static final int ROW_H = 36;
	private static final int ROWS = 3;
	private static final int MAX_PAUSE_S = 3600;

	private Stepper minPause;
	private Stepper maxPause;
	private RowScroll scroll;
	private final EditBox[] fields = new EditBox[ROWS];
	private final Tile[][] rowTiles = new Tile[ROWS][];
	private final Stepper[] lengths = new Stepper[ROWS];
	private final Stepper[] volumes = new Stepper[ROWS];
	/* what was typed in each tune's field while the screen is open (a bad id is not stored, but stays in its field) */
	private final Map<SongEntry, String> typed = new IdentityHashMap<>();
	private int shownFirst = -1;
	private int shownSize = -1;
	@Nullable
	private EditBox typing;
	private boolean typingMax;

	protected GuiBardBase(ContainerBase container) {
		super(container, W, H);
	}

	protected abstract SongPlayData data();

	protected abstract NpcBase bard();

	protected abstract void sendToServer();

	@Override
	protected Theme.Set themeSet() {
		return Theme.relaid();
	}

	@Override
	public Component getTitle() {
		NpcBase npc = bard();
		if (npc.hasCustomName() && npc.getCustomName() != null) {
			return npc.getCustomName();
		}
		return Component.translatable("entity.ancientwarfarenpc." + npc.getNpcFullType() + ".name");
	}

	@Nullable
	private SongEntry entryAt(int row) {
		int index = scroll.first() + row;
		return index < data().size() ? data().get(index) : null;
	}

	private String text(SongEntry entry) {
		return typed.getOrDefault(entry, entry.name());
	}

	@Nullable
	private static SoundEvent lookup(String text) {
		ResourceLocation id = ResourceLocation.tryParse(text.trim());
		if (id == null || text.isBlank()) {
			return null;
		}
		return BuiltInRegistries.SOUND_EVENT.containsKey(id) ? BuiltInRegistries.SOUND_EVENT.get(id) : null;
	}

	private static String time(int seconds) {
		return String.format(Locale.ROOT, "%d:%02d", seconds / 60, seconds % 60);
	}

	@Override
	public void initElements() {
		addGuiElement(new Painter(this::paint));
		statusStrip = new StatusStrip(1, STRIP_Y, W - 2).idle(() -> StripText.of(Component.translatable("guistrings.npc.th.idle2"), null));
		SongPlayData data = data();
		addVanillaWidget(new Tile(116, 16, Component.empty(), b -> data.setPlayOnPlayerEntry(!data.getPlayOnPlayerEntry()))
				.text(() -> Component.translatable(data.getPlayOnPlayerEntry() ? "guistrings.bard.entry_on" : "guistrings.bard.entry_off"))
				.selected(data::getPlayOnPlayerEntry)
				.strip(() -> StripText.of(Component.translatable("guistrings.bard.s.entry"), null)), 8, 38);
		addVanillaWidget(new Tile(116, 16, Component.empty(), b -> data.setRandom(!data.getIsRandom()))
				.text(() -> Component.translatable(data.getIsRandom() ? "guistrings.bard.order_random" : "guistrings.bard.order_list"))
				.strip(() -> StripText.of(Component.translatable("guistrings.bard.s.order"), null)), 132, 38);
		minPause = new Stepper(Component.translatable("guistrings.bard.pause"), 40, 0, MAX_PAUSE_S, data.getMinDelay() / 20,
				v -> data.setMinDelay(Math.min(v, data.getMaxDelay() / 20) * 20))
				.stripMode(16, this::pauseStrip).steps(1, 10).format(GuiBardBase::time).ctrlTo(0).onValueDoubleClicked(() -> startTyping(false));
		maxPause = new Stepper(Component.translatable("guistrings.bard.pause"), 40, 0, MAX_PAUSE_S, data.getMaxDelay() / 20,
				v -> data.setMaxDelay(Math.max(v, data.getMinDelay() / 20) * 20))
				.stripMode(16, this::pauseStrip).steps(1, 10).format(GuiBardBase::time).ctrlTo(MAX_PAUSE_S).onValueDoubleClicked(() -> startTyping(true));
		addVanillaWidget(minPause, 44, 58);
		addVanillaWidget(maxPause, 128, 58);
		addVanillaWidget(new Tile(52, 16, Component.translatable("guistrings.bard.add"), b -> {
			data.addNewEntry();
			scroll.scrollTo(data.size());
		}).strip(() -> StripText.of(Component.translatable("guistrings.bard.s.add"), null)), 196, 78);
		scroll = new RowScroll(ROWS * ROW_H, ROWS, data::size);
		addVanillaWidget(scroll, 250, LIST_Y);
		for (int r = 0; r < ROWS; r++) {
			int row = r;
			int y = LIST_Y + ROW_H * r;
			Tile play = new Tile(16, 16, Component.literal("▶"), b -> {
				SongEntry e = entryAt(row);
				SoundEvent sound = e == null ? null : lookup(text(e));
				if (sound != null) {
					Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(sound, 1.0F, e.volume() / 100F));
				}
			}).greyed(() -> {
				SongEntry e = entryAt(row);
				return e == null || lookup(text(e)) == null ? Component.translatable("guistrings.bard.s.sound_bad") : null;
			}).strip(() -> StripText.of(Component.translatable("guistrings.bard.s.play"), null));
			Tile up = new Tile(16, 16, Component.literal("▲"), b -> data.decrementEntry(scroll.first() + row))
					.greyed(() -> scroll.first() + row == 0 ? Component.translatable("guistrings.bard.s.up_off") : null)
					.strip(() -> StripText.of(Component.translatable("guistrings.bard.s.up"), null));
			Tile down = new Tile(16, 16, Component.literal("▼"), b -> data.incrementEntry(scroll.first() + row))
					.greyed(() -> scroll.first() + row >= data.size() - 1 ? Component.translatable("guistrings.bard.s.down_off") : null)
					.strip(() -> StripText.of(Component.translatable("guistrings.bard.s.down"), null));
			Tile delete = new Tile(16, 16, Component.literal("✘"), b -> data.deleteEntry(scroll.first() + row))
					.strip(() -> StripText.of(Component.translatable("guistrings.bard.s.delete"), null));
			rowTiles[r] = new Tile[] {play, up, down, delete};
			addVanillaWidget(play, 8, y);
			addVanillaWidget(up, 196, y);
			addVanillaWidget(down, 214, y);
			addVanillaWidget(delete, 232, y);
			EditBox field = new EditBox(font, 0, 0, 164, 14, Component.translatable("guistrings.bard.sound_hint"));
			field.setMaxLength(128);
			field.setHint(Component.translatable("guistrings.bard.sound_hint").withColor(Theme.Colour.KIT_HINT.get()));
			field.setResponder(text -> {
				SongEntry e = entryAt(row);
				if (e != null && !text.equals(text(e))) {
					typed.put(e, text);
					e.setSound(lookup(text)); //an unknown id clears the stored sound, as before
				}
			});
			fields[r] = field;
			addVanillaWidget(field, 28, y + 1);
			lengths[r] = new Stepper(Component.translatable("guistrings.bard.length"), 40, 1, 600, 5, v -> {
				SongEntry e = entryAt(row);
				if (e != null) {
					e.setLength(v);
				}
			}).stripMode(16, () -> {
				SongEntry e = entryAt(row);
				return StripText.of(Component.translatable("guistrings.bard.s.length", e == null ? 0 : Math.round(e.length())), null);
			}).steps(1, 10);
			volumes[r] = new Stepper(Component.translatable("guistrings.bard.volume"), 40, 0, 200, 100, v -> {
				SongEntry e = entryAt(row);
				if (e != null) {
					e.setVolume(v);
				}
			}).stripMode(16, () -> {
				SongEntry e = entryAt(row);
				return StripText.of(Component.translatable("guistrings.bard.s.volume", e == null ? 0 : e.volume()), null);
			}).steps(5, 25);
			addVanillaWidget(lengths[r], 66, y + 19);
			addVanillaWidget(volumes[r], 176, y + 19);
		}
	}

	private StripText pauseStrip() {
		return StripText.of(Component.translatable("guistrings.bard.s.pause", time(data().getMinDelay() / 20), time(data().getMaxDelay() / 20)),
				Component.translatable("guistrings.bard.s.pause2"));
	}

	@Override
	public void setupElements() {
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTicks) {
		SongPlayData data = data();
		minPause.setRange(0, data.getMaxDelay() / 20);
		minPause.setValue(data.getMinDelay() / 20);
		maxPause.setRange(data.getMinDelay() / 20, MAX_PAUSE_S);
		maxPause.setValue(data.getMaxDelay() / 20);
		minPause.visible = typing == null || typingMax;
		maxPause.visible = typing == null || !typingMax;
		boolean refill = scroll.first() != shownFirst || data.size() != shownSize;
		shownFirst = scroll.first();
		shownSize = data.size();
		for (int r = 0; r < ROWS; r++) {
			SongEntry e = entryAt(r);
			boolean shown = e != null;
			for (Tile tile : rowTiles[r]) {
				tile.visible = tile.active = shown;
			}
			fields[r].visible = fields[r].active = shown;
			lengths[r].visible = lengths[r].active = shown;
			volumes[r].visible = volumes[r].active = shown;
			if (shown) {
				if (refill || !fields[r].isFocused() && !fields[r].getValue().equals(text(e))) {
					fields[r].setValue(text(e));
					fields[r].moveCursorToStart(false); //a long id shows its start
				}
				fields[r].setTextColor(lookup(text(e)) == null && !text(e).isEmpty() ? Theme.Colour.KIT_REFUSE.get() : 0xFFE0E0E0);
				lengths[r].setValue(Math.max(1, Math.round(e.length())));
				volumes[r].setValue(e.volume());
			}
		}
		super.render(graphics, mouseX, mouseY, partialTicks);
	}

	private void paint(GuiGraphics graphics, int left, int top, int mouseX, int mouseY) {
		Kit.icon(graphics, net.shadowmage.ancientwarfare.npc.item.ItemNpcSpawner.getSpawnerItemForNpc(bard()), left + 4, top + 3, false);
		Kit.title(graphics, getTitle(), left + 24, top + 8, 224, Theme.Colour.KIT_TITLE.get(), false);
		Kit.rule(graphics, left + 4, top + 22, W - 8);
		int sec = Theme.Colour.KIT_SEC.get();
		Kit.heading(graphics, Component.translatable("guistrings.bard.h_when"), left + 8, top + 26, 240);
		graphics.drawString(font, Component.translatable("guistrings.bard.pause"), left + 8, top + 62, sec, false);
		graphics.drawString(font, Component.translatable("guistrings.bard.to"), left + 112, top + 62, sec, false);
		Kit.heading(graphics, Component.translatable("guistrings.bard.h_tunes"), left + 8, top + 82, 184);
		if (data().size() == 0) {
			graphics.drawString(font, Component.translatable("guistrings.bard.empty"), left + 8, top + LIST_Y + 4, Theme.Colour.KIT_HINT.get(), false);
			return;
		}
		for (int r = 0; r < ROWS; r++) {
			SongEntry e = entryAt(r);
			if (e == null) {
				break;
			}
			int y = top + LIST_Y + ROW_H * r;
			graphics.drawString(font, Component.translatable("guistrings.bard.length"), left + 28, y + 22, sec, false);
			graphics.drawString(font, Component.translatable("guistrings.bard.volume"), left + 136, y + 22, sec, false);
			if (lookup(text(e)) == null && !text(e).isEmpty()) {
				graphics.renderOutline(left + 27, y, 166, 16, Theme.Colour.KIT_REFUSE.get());
			}
		}
	}

	@Nullable
	@Override
	protected StripText elementStrip(int mouseX, int mouseY) {
		if (typing != null) {
			return StripText.of(Component.translatable("guistrings.npc.wo.s.type"), null);
		}
		for (int r = 0; r < ROWS; r++) {
			if (fields[r].visible && fields[r].isMouseOver(mouseX, mouseY)) {
				return fieldStrip(entryAt(r));
			}
		}
		return null;
	}

	private StripText fieldStrip(@Nullable SongEntry e) {
		String text = e == null ? "" : text(e);
		if (!text.isEmpty() && lookup(text) == null) {
			return StripText.refused(Component.translatable("guistrings.bard.s.sound_bad"), Component.translatable("guistrings.bard.s.sound2"));
		}
		if (text.isEmpty()) {
			return StripText.of(Component.translatable("guistrings.bard.s.sound2"), null);
		}
		int room = 248 - Kit.font().width(Component.translatable("guistrings.bard.s.sound", ""));
		return StripText.of(Component.translatable("guistrings.bard.s.sound", Kit.cut(Component.literal(text), room)), Component.translatable("guistrings.bard.s.sound2"));
	}

	/* checks: each shown sound field's strip */
	@Override
	public Map<String, StripText> extraStripsForChecks() {
		Map<String, StripText> strips = new java.util.LinkedHashMap<>();
		for (int r = 0; r < ROWS; r++) {
			SongEntry e = entryAt(r);
			if (e != null) {
				strips.put("Strip sound field " + (r + 1), fieldStrip(e));
			}
		}
		return strips;
	}

	/* for the showcase: type into a tune's sound field */
	public void typeSoundForChecks(int row, String text) {
		SongEntry e = entryAt(row);
		if (e != null) {
			typed.put(e, text);
			e.setSound(lookup(text));
		}
	}

	/* double-click on a pause: an inline field takes m:ss or minutes; Enter keeps it, Esc drops it */
	private void startTyping(boolean max) {
		stopTyping(false);
		typingMax = max;
		typing = new EditBox(font, 0, 0, 40, 14, Component.translatable("guistrings.bard.pause")) {
			@Override
			public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
				if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) {
					stopTyping(true);
					return true;
				}
				return super.keyPressed(keyCode, scanCode, modifiers);
			}
		};
		typing.setFilter(text -> text.chars().allMatch(c -> Character.isDigit(c) || c == ':' || c == '.' || c == ','));
		typing.setMaxLength(9);
		typing.setValue(time((max ? data().getMaxDelay() : data().getMinDelay()) / 20));
		addVanillaWidget(typing, (max ? 128 : 44) + Stepper.BUTTON, 59);
		setFocused(typing);
		typing.setFocused(true);
	}

	private void stopTyping(boolean keep) {
		if (typing == null) {
			return;
		}
		if (keep) {
			int ticks = GuiWorkOrder.parseTicks(typing.getValue());
			if (ticks >= 0) {
				int seconds = Math.min(MAX_PAUSE_S, ticks / 20);
				SongPlayData data = data();
				if (typingMax) {
					data.setMaxDelay(Math.max(seconds, data.getMinDelay() / 20) * 20);
				} else {
					data.setMinDelay(Math.min(seconds, data.getMaxDelay() / 20) * 20);
				}
			}
		}
		removeVanillaWidget(typing);
		typing = null;
	}

	@Override
	public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
		if (typing != null && keyCode == GLFW.GLFW_KEY_ESCAPE) {
			stopTyping(false);
			return true;
		}
		return super.keyPressed(keyCode, scanCode, modifiers);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		int y = (int) mouseY - topPos;
		if (y >= LIST_Y && y < LIST_Y + ROWS * ROW_H && scroll.wheel(scrollY)) {
			return true;
		}
		return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
	}

	@Override
	protected boolean onGuiCloseRequested() {
		stopTyping(true);
		sendToServer();
		NetworkHandler.INSTANCE.openGui(player, NetworkHandler.GUI_NPC_INVENTORY, bard().getId(), 0, 0);
		return false;
	}
}
