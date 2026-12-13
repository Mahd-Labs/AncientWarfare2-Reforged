package net.shadowmage.ancientwarfare.automation.gui;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.items.SlotItemHandler;
import net.shadowmage.ancientwarfare.automation.container.ContainerMailbox;
import net.shadowmage.ancientwarfare.core.block.BlockRotationHandler.RelativeSide;
import net.shadowmage.ancientwarfare.core.block.BlockRotationHandler.RotationType;
import net.shadowmage.ancientwarfare.core.block.Direction;
import net.shadowmage.ancientwarfare.core.container.ContainerBase;
import net.shadowmage.ancientwarfare.core.gui.GuiContainerBase;
import net.shadowmage.ancientwarfare.core.gui.elements.Text;
import net.shadowmage.ancientwarfare.core.gui.kit.Kit;
import net.shadowmage.ancientwarfare.core.gui.kit.Painter;
import net.shadowmage.ancientwarfare.core.gui.kit.RowScroll;
import net.shadowmage.ancientwarfare.core.gui.kit.StatusStrip;
import net.shadowmage.ancientwarfare.core.gui.kit.StripText;
import net.shadowmage.ancientwarfare.core.gui.kit.Tile;
import net.shadowmage.ancientwarfare.core.gui.theme.Theme;
import org.lwjgl.glfw.GLFW;

import javax.annotation.Nullable;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/*
 * The mailbox screen in the dark set: the crop farm frame (192 x 240) with three client-side tabs.
 * - Mail: the 18 received and 18 send slots under headings that name this box and its target, the player's inventory.
 * - Names: a field and "+ Name", Private on/off, and the name list; each row picks this box's name (Is) or its target
 *   (To) at once, or deletes the name for every box (two clicks). The slots are hidden.
 * - Sides: which of the six faces reaches the received or the send slots. The slots are hidden.
 * The separate name and side screens of 1.12 are folded in here. "Auto Output" did nothing and is gone (its saved
 * value is kept). No packet or save change.
 */
public class GuiMailboxInventory extends GuiContainerBase<ContainerMailbox> {
	private static final int W = WorksiteTabs.W;
	private static final int H = WorksiteTabs.H;
	private static final int STRIP_Y = WorksiteTabs.STRIP_Y;
	private static final int TABS = 3;
	private static final int MAIL = 0;
	private static final int NAMES = 1;
	private static final int SIDES = 2;
	private static final long CONFIRM_MS = 3000;
	private static final int LIST_Y = 66;
	private static final int ROW_H = 16;
	private static final int ROWS = 9;
	private static final int NAME_ROOM = 88;
	private static final int SIDE_Y = 46;
	private static final int SIDE_PITCH = 14;
	/* the faces in the worksite Sides tab's order; a mailbox turns four ways but every face can reach its slots */
	private static final RelativeSide[] FACES = {RelativeSide.FRONT, RelativeSide.REAR, RelativeSide.LEFT, RelativeSide.RIGHT, RelativeSide.TOP, RelativeSide.BOTTOM};

	private int tab = MAIL;
	private Tile[] tabs;
	private Text field;
	private Tile add;
	private Tile privateToggle;
	private final Tile[] isTiles = new Tile[ROWS];
	private final Tile[] toTiles = new Tile[ROWS];
	private final Tile[] deleteTiles = new Tile[ROWS];
	private final Tile[] sideTiles = new Tile[FACES.length];
	private RowScroll scroll;
	@Nullable
	private String confirmName;
	private long confirmUntil;

	public GuiMailboxInventory(ContainerBase container) {
		super(container, W, H);
	}

	@Override
	protected Theme.Set themeSet() {
		return Theme.relaid();
	}

	@Override
	public Component getTitle() {
		return getContainer().tileEntity.getBlockState().getBlock().getName();
	}

	/* the names sorted by name, any case (the server's set has no order, so the list jumped around) */
	private List<String> names() {
		List<String> names = getContainer().privateBox ? getContainer().privateBoxNames : getContainer().publicBoxNames;
		if (!names.equals(sortedFrom)) {
			sortedFrom = new java.util.ArrayList<>(names);
			sorted = names.stream().sorted(String.CASE_INSENSITIVE_ORDER.thenComparing(java.util.Comparator.naturalOrder())).toList();
		}
		return sorted;
	}

	private List<String> sortedFrom = List.of();
	private List<String> sorted = List.of();

	@Nullable
	private String nameAt(int row) {
		int index = scroll.first() + row;
		List<String> names = names();
		return index < names.size() ? names.get(index) : null;
	}

	/* the line with the name in it, the name cut so the whole line fits its room (names have no length limit) */
	private static Component withName(String key, String name, int room, boolean bold) {
		Component fixed = Component.translatable(key, "");
		int left = room - Kit.font().width(bold ? Kit.bold(fixed) : fixed);
		Component shown = Component.literal(name);
		return Component.translatable(key, Kit.cut(bold ? Kit.bold(shown) : shown, Math.max(8, left)));
	}

	@Override
	public void initElements() {
		addGuiElement(new Painter(this::paint));
		statusStrip = new StatusStrip(1, STRIP_Y, W - 2).idle(this::idle);
		tabs = new Tile[TABS];
		String[] names = {"guistrings.mailbox.tab.mail", "guistrings.mailbox.tab.names", "guistrings.automation.tab.sides"};
		String[] strips = {"guistrings.mailbox.tab.s.mail", "guistrings.mailbox.tab.s.names", "guistrings.automation.tab.s.sides"};
		ItemStack[] icons = {new ItemStack(getContainer().tileEntity.getBlockState().getBlock().asItem()), new ItemStack(Items.NAME_TAG), new ItemStack(Items.HOPPER)};
		for (int t = 0; t < TABS; t++) {
			int index = t;
			tabs[t] = new Tile(WorksiteTabs.tabWidth(TABS), 20, Component.empty(), b -> select(index))
					.text(() -> Component.translatable(names[index])).icon(icons[index]).iconOnly().selected(() -> tab == index)
					.strip(() -> StripText.of(Component.translatable(strips[index]),
							tab == index ? Component.translatable("guistrings.automation.tab.s.here") : null));
			addVanillaWidget(tabs[t], WorksiteTabs.tabX(t, TABS), 4);
		}

		//Names: the existing old Text in a well, with a hint while it is empty
		field = new Text(9, 31, 110, "", this) {
			@Override
			public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
				super.render(graphics, mouseX, mouseY, partialTick);
				if (getText().isEmpty() && !selected()) {
					graphics.drawString(font, Component.translatable("guistrings.mailbox.name_hint"), renderX + 2, renderY + 2, Theme.Colour.KIT_HINT.get(), false);
				}
			}
		};
		add = new Tile(44, 14, Component.translatable("guistrings.mailbox.add"), b -> {
			String typed = field.getText().trim();
			if (!typed.isEmpty()) {
				getContainer().handleNameAdd(typed);
				field.setText("");
			}
		}).greyed(() -> field.getText().trim().isEmpty() ? Component.translatable("guistrings.mailbox.s.add_off") : null)
				.strip(() -> StripText.of(Component.translatable("guistrings.mailbox.s.add"), null));
		addVanillaWidget(add, 124, 30);
		privateToggle = new Tile(72, 14, Component.empty(), b -> getContainer().handlePrivateBoxToggle(!getContainer().privateBox))
				.text(() -> Component.translatable(getContainer().privateBox ? "guistrings.mailbox.private_on" : "guistrings.mailbox.private_off"))
				.selected(() -> getContainer().privateBox)
				.greyed(() -> getContainer().privateSwitchAllowed ? null : Component.translatable("guistrings.mailbox.s.private_owner"))
				.strip(() -> StripText.of(Component.translatable(getContainer().privateBox ? "guistrings.mailbox.s.private" : "guistrings.mailbox.s.public"),
						Component.translatable("guistrings.mailbox.s.private2")));
		addVanillaWidget(privateToggle, 8, 48);
		for (int r = 0; r < ROWS; r++) {
			int row = r;
			isTiles[r] = new Tile(32, 14, Component.translatable("guistrings.mailbox.as"), b -> {
				String name = nameAt(row);
				if (name != null) {
					getContainer().handleNameSelection(name);
				}
			}).selected(() -> nameAt(row) != null && nameAt(row).equals(getContainer().mailboxName))
					.strip(() -> nameAt(row) == null ? null : StripText.of(withName("guistrings.mailbox.s.is", nameAt(row), 184, false), null));
			toTiles[r] = new Tile(32, 14, Component.translatable("guistrings.mailbox.to"), b -> {
				String name = nameAt(row);
				if (name != null) {
					getContainer().handleTargetSelection(name);
				}
			}).selected(() -> nameAt(row) != null && nameAt(row).equals(getContainer().targetName))
					.strip(() -> nameAt(row) == null ? null : StripText.of(withName("guistrings.mailbox.s.to", nameAt(row), 184, false), null));
			deleteTiles[r] = new Tile(16, 16, Component.empty(), b -> delete(nameAt(row)))
					.text(() -> armed(nameAt(row)) ? Component.literal("✘").withColor(Theme.Colour.KIT_REFUSE.get()) : Component.literal("✘"))
					.strip(() -> nameAt(row) == null ? null : StripText.of(withName("guistrings.mailbox.s.delete", nameAt(row), 184, false),
							Component.translatable("guistrings.mailbox.s.delete2")));
			addVanillaWidget(isTiles[r], 100, LIST_Y + ROW_H * r + 1);
			addVanillaWidget(toTiles[r], 134, LIST_Y + ROW_H * r + 1);
			addVanillaWidget(deleteTiles[r], 168, LIST_Y + ROW_H * r);
		}
		scroll = new RowScroll(ROWS * ROW_H, ROWS, () -> names().size());
		addVanillaWidget(scroll, 186, LIST_Y);

		//Sides: one row per face; Reaches cycles received -> to send -> none (right-click back)
		for (int i = 0; i < FACES.length; i++) {
			RelativeSide face = FACES[i];
			sideTiles[i] = new Tile(56, 12, Component.empty(), b -> cycle(face, b == 1)).rightClicks()
					.text(() -> Component.translatable(reachKey(reaches(face))))
					.strip(() -> StripText.of(Component.translatable("guistrings.mailbox.s.side"), Component.translatable("guistrings.mailbox.s.side2")));
			addVanillaWidget(sideTiles[i], 128, SIDE_Y + SIDE_PITCH * i - 2);
		}
		applyTab();
	}

	private boolean armed(@Nullable String name) {
		return name != null && name.equals(confirmName) && net.minecraft.Util.getMillis() < confirmUntil;
	}

	/* the name goes from the shared list for every box: two clicks */
	private void delete(@Nullable String name) {
		if (name == null) {
			return;
		}
		if (armed(name)) {
			getContainer().handleNameDelete(name);
			deletedForChecks = name;
			confirmName = null;
			confirmUntil = 0;
		} else {
			confirmName = name;
			confirmUntil = net.minecraft.Util.getMillis() + CONFIRM_MS;
		}
	}

	private net.minecraft.core.Direction facing(RelativeSide face) {
		return RelativeSide.getMCSideToAccess(RotationType.FOUR_WAY, getContainer().tileEntity.getPrimaryFacing(), face);
	}

	/* TOP stands for the received slots, BOTTOM for the send slots, NONE for a closed face (as in 1.12) */
	private RelativeSide reaches(RelativeSide face) {
		net.minecraft.core.Direction dir = facing(face);
		if (getContainer().receivedSides.contains(dir)) {
			return RelativeSide.TOP;
		}
		return getContainer().sendSides.contains(dir) ? RelativeSide.BOTTOM : RelativeSide.NONE;
	}

	private static String reachKey(RelativeSide reach) {
		return switch (reach) {
			case TOP -> "guistrings.mailbox.side.received";
			case BOTTOM -> "guistrings.mailbox.side.send";
			default -> "guistrings.inventory.side.none";
		};
	}

	private void cycle(RelativeSide face, boolean back) {
		RelativeSide next = switch (reaches(face)) {
			case TOP -> back ? RelativeSide.NONE : RelativeSide.BOTTOM;
			case BOTTOM -> back ? RelativeSide.TOP : RelativeSide.NONE;
			default -> back ? RelativeSide.BOTTOM : RelativeSide.TOP;
		};
		getContainer().sendSlotChange(face, next);
		getContainer().updateSides(face, next);
	}

	@Nullable
	private StripText idle() {
		return switch (tab) {
			case NAMES -> StripText.of(Component.translatable("guistrings.mailbox.tab.s.names"), null);
			case SIDES -> StripText.of(Component.translatable("guistrings.automation.tab.s.sides"), null);
			default -> mailIdle();
		};
	}

	private StripText mailIdle() {
		String name = getContainer().mailboxName;
		String target = getContainer().targetName;
		if (name == null || name.isEmpty()) {
			return StripText.refused(Component.translatable("guistrings.mailbox.s.send_noname"), null);
		}
		if (target == null || target.isEmpty()) {
			return StripText.refused(Component.translatable("guistrings.mailbox.s.send_none"), null);
		}
		if (!names().contains(target)) {
			return goneStrip(target);
		}
		//each name gets half of what the fixed words leave
		int half = (184 - Kit.font().width(Component.translatable("guistrings.mailbox.idle", "", ""))) / 2;
		return StripText.of(Component.translatable("guistrings.mailbox.idle", Kit.cut(Component.literal(name), Math.max(8, half)),
				Kit.cut(Component.literal(target), Math.max(8, half))), Component.translatable("guistrings.automation.ct.s.saved"));
	}

	private void select(int index) {
		if (tab != index) {
			tab = index;
			confirmName = null;
			confirmUntil = 0;
			applyTab();
		}
	}

	/* Names and Sides hide the mailbox's and the player's slots; the name field is on the Names tab only */
	private void applyTab() {
		if (tab == MAIL) {
			getContainer().addSlots();
		} else {
			getContainer().removeSlots();
		}
		if (tab != NAMES) {
			if (field.selected()) {
				onWidgetDeselected(field);
			}
			removeGuiElement(field);
		} else if (!getElementsForChecks().contains(field)) {
			field.updateGuiPosition(leftPos, topPos); //placed only in init: added later, it kept the window's corner
			addGuiElement(field);
		}
	}

	@Override
	public void setupElements() {
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTicks) {
		boolean names = tab == NAMES;
		add.visible = add.active = names;
		privateToggle.visible = privateToggle.active = names;
		for (int r = 0; r < ROWS; r++) {
			boolean shown = names && nameAt(r) != null;
			isTiles[r].visible = isTiles[r].active = shown;
			toTiles[r].visible = toTiles[r].active = shown;
			deleteTiles[r].visible = deleteTiles[r].active = shown;
		}
		scroll.visible = names;
		for (Tile side : sideTiles) {
			if (side != null) {
				side.visible = side.active = tab == SIDES;
			}
		}
		super.render(graphics, mouseX, mouseY, partialTicks);
	}

	@Override
	public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
		if (keyCode == GLFW.GLFW_KEY_TAB && Screen.hasControlDown()) {
			select((tab + (Screen.hasShiftDown() ? TABS - 1 : 1)) % TABS);
			return true;
		}
		return super.keyPressed(keyCode, scanCode, modifiers);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		int y = (int) mouseY - topPos;
		if (tab == NAMES && y >= LIST_Y && y < LIST_Y + ROWS * ROW_H && scroll.wheel(scrollY)) {
			return true;
		}
		return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
	}

	private void paint(GuiGraphics graphics, int left, int top, int mouseX, int mouseY) {
		WorksiteTabs.paintHeader(graphics, left, top, getTitle(), tabs[tab], TABS);
		switch (tab) {
			case MAIL -> paintMail(graphics, left, top);
			case NAMES -> paintNames(graphics, left, top);
			default -> paintSides(graphics, left, top);
		}
	}

	private void paintMail(GuiGraphics graphics, int left, int top) {
		String name = getContainer().mailboxName;
		String target = getContainer().targetName;
		Component received = name == null || name.isEmpty() ? Component.translatable("guistrings.mailbox.received_none")
				: withName("guistrings.mailbox.received", name, 176, true);
		Component send = target == null || target.isEmpty() ? Component.translatable("guistrings.mailbox.send_none")
				: withName("guistrings.mailbox.send", target, 176, true);
		Kit.heading(graphics, received, left + 8, top + 30, 176);
		Kit.heading(graphics, send, left + 8, top + 82, 176);
		Kit.rule(graphics, left + 4, top + 134, 184);
	}

	private void paintNames(GuiGraphics graphics, int left, int top) {
		Kit.well(graphics, left + 8, top + 30, 112, 14);
		List<String> names = names();
		if (names.isEmpty()) {
			graphics.drawString(font, Component.translatable("guistrings.mailbox.names_empty"), left + 8, top + 70, Theme.Colour.KIT_HINT.get(), false);
			return;
		}
		for (int r = 0; r < ROWS; r++) {
			String name = nameAt(r);
			if (name == null) {
				break;
			}
			Kit.text(graphics, Component.literal(name), left + 8, top + LIST_Y + ROW_H * r + 4, NAME_ROOM, Theme.Colour.KIT_BODY.get(), false);
		}
	}

	private void paintSides(GuiGraphics graphics, int left, int top) {
		int head = Theme.Colour.KIT_HEAD.get();
		Kit.text(graphics, Kit.bold(Component.translatable("guistrings.automation.block_side")), left + 8, top + 34, 64, head, false);
		Kit.text(graphics, Kit.bold(Component.translatable("guistrings.automation.direction")), left + 74, top + 34, 52, head, false);
		Kit.text(graphics, Kit.bold(Component.translatable("guistrings.automation.inventory_accessed")), left + 128, top + 34, 56, head, false);
		for (int i = 0; i < FACES.length; i++) {
			int y = top + SIDE_Y + SIDE_PITCH * i;
			Kit.text(graphics, Component.translatable(FACES[i].getTranslationKey()), left + 8, y, 64, Theme.Colour.KIT_BODY.get(), false);
			Kit.text(graphics, Component.translatable(Direction.getDirectionFor(facing(FACES[i])).getTranslationKey()), left + 74, y, 52,
					Theme.Colour.KIT_SEC.get(), false);
		}
	}

	@Nullable
	@Override
	protected StripText elementStrip(int mouseX, int mouseY) {
		int x = mouseX - leftPos;
		int y = mouseY - topPos;
		if (tab == NAMES && x >= 8 && x < 120 && y >= 30 && y < 44) {
			return StripText.of(Component.translatable("guistrings.mailbox.name_hint"), null);
		}
		if (tab == NAMES && x >= 4 && x < 186 && y >= LIST_Y && y < LIST_Y + ROWS * ROW_H && scroll.scrolls()) {
			return StripText.of(Component.translatable("guistrings.mailbox.tab.s.names"), Component.translatable("guistrings.npc.ord.scroll"));
		}
		return null;
	}

	@Nullable
	@Override
	protected StripText slotStrip(Slot slot) {
		if (!(slot instanceof SlotItemHandler handler)) {
			return null;
		}
		if (handler.getItemHandler() == getContainer().tileEntity.receivedInventory) {
			return StripText.of("guistrings.mailbox.s.received", "guistrings.mailbox.s.slots2");
		}
		return handler.getItemHandler() == getContainer().tileEntity.sendInventory ? sendStrip() : null;
	}

	private StripText sendStrip() {
		String name = getContainer().mailboxName;
		String target = getContainer().targetName;
		if (name == null || name.isEmpty()) {
			return StripText.refused(Component.translatable("guistrings.mailbox.s.send_noname"), null);
		}
		if (target == null || target.isEmpty()) {
			return StripText.refused(Component.translatable("guistrings.mailbox.s.send_none"), null);
		}
		if (!names().contains(target)) {
			return goneStrip(target);
		}
		return StripText.of(withName("guistrings.mailbox.s.send", target, 184, false), Component.translatable("guistrings.mailbox.s.slots2"));
	}

	/* the target name was deleted: the box holds its items until the name is back or another is chosen */
	private static StripText goneStrip(String target) {
		return StripText.refused(withName("guistrings.mailbox.s.send_gone", target, 184, false), Component.translatable("guistrings.mailbox.s.send_gone2"));
	}

	/* checks: on the Mail tab, the strips of a received and a send slot */
	@Override
	public Map<String, StripText> extraStripsForChecks() {
		Map<String, StripText> strips = new LinkedHashMap<>();
		if (tab == MAIL) {
			strips.put("Strip received slot", StripText.of("guistrings.mailbox.s.received", "guistrings.mailbox.s.slots2"));
			strips.put("Strip send slot", sendStrip());
		}
		return strips;
	}

	/* for the showcase */
	public void tabForChecks(int index) {
		select(index);
	}

	@Override
	public List<int[]> textFieldsOnEveryTabForChecks() {
		List<int[]> fields = new java.util.ArrayList<>();
		int now = tab;
		for (int t = 0; t < TABS; t++) {
			select(t);
			for (Object element : getElementsForChecks()) {
				if (element instanceof Text text && text.isVisibleForChecks()) {
					fields.add(text.getBoundsForChecks());
				}
			}
		}
		select(now);
		return fields;
	}

	@Nullable
	private String deletedForChecks;

	/*
	 * checks: on the Names tab, two clicks on the first row's ✘ inside the window send its delete; on the second row, a
	 * first click, the window running out, and a second click arm it again and send nothing. Null when both hold, else
	 * what went wrong.
	 */
	@Nullable
	public String twoClickDeleteProblemForChecks() {
		select(NAMES);
		String first = nameAt(0);
		String second = nameAt(1);
		if (first == null || second == null) {
			return "needs two names, has " + names();
		}
		deletedForChecks = null;
		deleteTiles[0].press(0);
		if (!armed(first) || deletedForChecks != null) {
			return "the first click on the ✘ of " + first + " did not arm it (or deleted at once)";
		}
		deleteTiles[0].press(0);
		if (!first.equals(deletedForChecks) || armed(first)) {
			return "the second click inside the window did not delete " + first + " (sent: " + deletedForChecks + ")";
		}
		deletedForChecks = null;
		deleteTiles[1].press(0);
		confirmUntil = 0; //the window has run out
		deleteTiles[1].press(0);
		if (deletedForChecks != null || !armed(second)) {
			return "a second click after the window did not arm " + second + " again (sent: " + deletedForChecks + ")";
		}
		return null;
	}

	@Override
	protected boolean onGuiCloseRequested() {
		getContainer().addSlots();
		return super.onGuiCloseRequested();
	}
}
