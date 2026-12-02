package net.shadowmage.ancientwarfare.core.gui;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.shadowmage.ancientwarfare.core.container.ContainerBase;
import net.shadowmage.ancientwarfare.core.gui.elements.GuiElement;
import net.shadowmage.ancientwarfare.core.gui.elements.Tooltip;
import net.shadowmage.ancientwarfare.core.gui.theme.Theme;
import net.shadowmage.ancientwarfare.core.interfaces.IContainerGuiCallback;
import net.shadowmage.ancientwarfare.core.interfaces.ITooltipRenderer;
import net.shadowmage.ancientwarfare.core.interfaces.IWidgetSelection;
import net.shadowmage.ancientwarfare.core.util.RenderTools;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/*
 * Port notes (1.12 GuiContainer -> 1.21.1 AbstractContainerScreen). See core/gui/README.md for the full table.
 *  fields:   xSize/ySize -> imageWidth/imageHeight, guiLeft/guiTop -> leftPos/topPos, mc -> minecraft,
 *            fontRenderer -> font, inventorySlots -> menu (or getContainer())
 *  methods:  initGui -> init, updateScreen -> containerTick, drawScreen -> render,
 *            drawGuiContainerBackgroundLayer -> renderBg, drawGuiContainerForegroundLayer -> renderLabels,
 *            onGuiClosed -> removed, mc.displayGuiScreen(x) -> Minecraft.getInstance().setScreen(x)
 *  input:    handleMouseInput -> mouseClicked / mouseReleased / mouseMoved / mouseScrolled,
 *            handleKeyboardInput -> keyPressed / keyReleased / charTyped. Elements still get one ActivationEvent per
 *            input event. ActivationEvent.key is now a GLFW key code (GLFW.GLFW_KEY_*) instead of an LWJGL2
 *            Keyboard code. Typed characters arrive as a separate KEY_DOWN event with key == GLFW_KEY_UNKNOWN (-1)
 *            and ch set; key presses arrive with ch == 0. ActivationEvent.mw keeps the LWJGL2 scale (120 per notch).
 *  slots:    slot positions are final in 1.21.1. A slot for which ContainerBase.isSlotHidden is true (every slot while
 *            areSlotsHidden() is true) is not drawn, nor its background, and cannot be hovered or clicked (1.12 moved
 *            them off screen).
 */
public abstract class GuiContainerBase<T extends ContainerBase> extends AbstractContainerScreen<ContainerBase> implements IContainerGuiCallback, ITooltipRenderer, IWidgetSelection {

	private GuiElement selectedWidget = null;
	private float partialRenderTick = 0.f;
	private boolean initDone = false;
	private boolean shouldUpdate = false;
	private List<GuiElement> elements = new ArrayList<>();

	private Tooltip elementTooltip;
	private int elementTooltipX;
	private int elementTooltipY;

	private ItemStack tooltipStack = ItemStack.EMPTY;
	private int tooltipX;
	private int tooltipY;

	private ResourceLocation backgroundTexture;

	/* vanilla widgets on this screen, with their place relative to the screen's top left */
	private final List<HostedWidget> hostedWidgets = new ArrayList<>();

	private record HostedWidget(AbstractWidget widget, int x, int y) {}

	/* the relaid screens (core/gui/kit): the status strip; null on the other screens */
	@javax.annotation.Nullable
	protected net.shadowmage.ancientwarfare.core.gui.kit.StatusStrip statusStrip;
	@javax.annotation.Nullable
	private java.util.List<net.minecraft.network.chat.Component> stripTooltip;

	/* a screen with a strip whose old elements keep their tooltips (the worksite Sides tab, unchanged in its texts) */
	protected boolean keepElementTooltips;

	/* the strip text of a slot under the mouse (relaid screens); the item tooltip stays vanilla */
	@javax.annotation.Nullable
	protected net.shadowmage.ancientwarfare.core.gui.kit.StripText slotStrip(Slot slot) {
		return null;
	}

	/* the control the strip speaks for: under the mouse, or with keyboard focus */
	@javax.annotation.Nullable
	protected AbstractWidget stripControl(int mouseX, int mouseY) {
		AbstractWidget focused = null;
		for (HostedWidget hosted : hostedWidgets) {
			AbstractWidget widget = hosted.widget();
			if (!widget.visible || !(widget instanceof net.shadowmage.ancientwarfare.core.gui.kit.StripSource)) {
				continue;
			}
			if (widget.isMouseOver(mouseX, mouseY)) {
				return widget;
			}
			if (widget.isFocused() && net.minecraft.client.Minecraft.getInstance().getLastInputType().isKeyboard()) {
				focused = widget;
			}
		}
		return focused;
	}

	private void renderStrip(GuiGraphics graphics, int mouseX, int mouseY) {
		if (statusStrip == null) {
			return;
		}
		AbstractWidget control = stripControl(mouseX, mouseY);
		net.shadowmage.ancientwarfare.core.gui.kit.StripText text = null;
		Object owner = control;
		if (getFocused() instanceof net.shadowmage.ancientwarfare.core.gui.kit.ValueField typing && typing.isFocused()) {
			//an open typing field: its line, whatever the mouse is over
			text = typing.typingText();
			owner = typing;
		} else if (control != null) {
			text = ((net.shadowmage.ancientwarfare.core.gui.kit.StripSource) control).stripText(mouseX, mouseY);
		} else if (hoveredSlot != null) {
			text = slotStrip(hoveredSlot);
			owner = hoveredSlot;
		} else {
			text = elementStrip(mouseX, mouseY);
		}
		statusStrip.render(graphics, leftPos, topPos, text, owner);
		stripTooltip = control == null && hoveredSlot == null && statusStrip.isOver(mouseX, mouseY, leftPos, topPos) ? statusStrip.tooltipLines() : null;
	}

	/* the strip text of a plain area of the screen under the mouse (a row, a line of text), relaid screens */
	@javax.annotation.Nullable
	protected net.shadowmage.ancientwarfare.core.gui.kit.StripText elementStrip(int mouseX, int mouseY) {
		return null;
	}

	/* the server refused what the control under the mouse asked for: the strip says why for 3 s */
	public void flashRefusal(net.minecraft.network.chat.Component reason) {
		if (statusStrip != null) {
			net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
			double mx = mc.mouseHandler.xpos() * width / mc.getWindow().getScreenWidth();
			double my = mc.mouseHandler.ypos() * height / mc.getWindow().getScreenHeight();
			Object owner = stripControl((int) mx, (int) my);
			statusStrip.flash(reason, owner != null ? owner : hoveredSlot);
		}
	}

	/* checks (showcase GUI pass): the status strip, read only */
	@javax.annotation.Nullable
	public net.shadowmage.ancientwarfare.core.gui.kit.StatusStrip getStatusStripForChecks() {
		return statusStrip;
	}

	protected Player player;

	protected GuiContainerBase(ContainerBase container, int xSize, int ySize) {
		super(container, container.player.getInventory(), Component.empty());
		container.setGui(this);
		this.imageWidth = xSize;
		this.imageHeight = ySize;
		this.player = container.player;
		this.backgroundTexture = GuiElement.backgroundTextureLocation;
	}

	public GuiContainerBase(ContainerBase container) {
		this(container, 256, 240);
	}

	/*
	 * The sprite set this screen draws with (core/gui/theme/Theme). Screens move to the dark set once their layout has
	 * been redone for it.
	 */
	protected Theme.Set themeSet() {
		return Theme.Set.LIGHT;
	}

	/* true for a screen that draws no panel: its labels stay white, over the world */
	protected boolean labelsOverWorld() {
		return false;
	}

	/*
	 * The screen's title, for the narrator (it is not drawn). The lang key is gui.ancientwarfare.title.<name>, where
	 * <name> is the class name without "Gui" in lower case with underscores (GuiNpcInventory: npc_inventory).
	 */
	@Override
	public Component getTitle() {
		return Component.translatable("gui.ancientwarfare.title." + titleName(getClass()));
	}

	public static String titleName(Class<?> type) {
		while (type.isAnonymousClass() && type.getSuperclass() != null) {
			type = type.getSuperclass();
		}
		String name = type.getSimpleName();
		if (name.startsWith("Gui")) {
			name = name.substring(3);
		}
		return name.replaceAll("([a-z0-9])([A-Z])", "$1_$2").toLowerCase(Locale.ROOT);
	}

	/*
	 * Puts a vanilla widget (AbstractWidget) on this screen at x, y relative to the screen's top left. It is drawn,
	 * clicked, focused, typed into and narrated by vanilla's screen code, and follows the screen when it moves.
	 */
	protected <W extends AbstractWidget> W addVanillaWidget(W widget, int x, int y) {
		hostedWidgets.add(new HostedWidget(widget, x, y));
		widget.setPosition(leftPos + x, topPos + y);
		addRenderableWidget(widget);
		return widget;
	}

	/* takes a widget put on with addVanillaWidget off the screen again */
	protected void removeVanillaWidget(AbstractWidget widget) {
		hostedWidgets.removeIf(hosted -> hosted.widget() == widget);
		removeWidget(widget);
	}

	/* checks (showcase GUI pass): the vanilla widgets of this screen, read only */
	/* checks (GUI pass): strip texts the screen shows over parts the parked cursor never hovers (list rows), by name */
	public java.util.Map<String, net.shadowmage.ancientwarfare.core.gui.kit.StripText> extraStripsForChecks() {
		return java.util.Map.of();
	}

	public List<AbstractWidget> getVanillaWidgetsForChecks() {
		List<AbstractWidget> list = new ArrayList<>();
		for (HostedWidget hosted : hostedWidgets) {
			list.add(hosted.widget());
		}
		return list;
	}

	private void placeVanillaWidgets() {
		for (HostedWidget hosted : hostedWidgets) {
			hosted.widget().setPosition(leftPos + hosted.x(), topPos + hosted.y());
		}
	}

	public final void setTexture(String name) {
		this.backgroundTexture = ResourceLocation.parse(name);
	}

	@SuppressWarnings("unchecked")
	public final T getContainer() {
		return (T) this.menu;
	}

	@Override
	public void handleItemStackTooltipRender(ItemStack itemStack, int mouseX, int mouseY) {
		this.tooltipStack = itemStack;
		this.tooltipX = mouseX;
		this.tooltipY = mouseY;
	}

	@Override
	public void handleElementTooltipRender(Tooltip tooltip, int mouseX, int mouseY) {
		this.elementTooltip = tooltip;
		elementTooltipX = mouseX;
		elementTooltipY = mouseY;
	}

	/* checks (showcase GUI pass): the screen's elements, read only */
	public List<GuiElement> getElementsForChecks() {
		return new ArrayList<>(elements);
	}

	protected void clearElements() {
		if (this.selectedWidget != null && this.elements.contains(selectedWidget)) {
			this.selectedWidget = null;
		}
		this.elements.clear();
	}

	protected void addGuiElement(GuiElement element) {
		this.elements.add(element);
	}

	protected void removeGuiElement(GuiElement element) {
		this.elements.remove(element);
	}

	/*
	 * 1.12 handleMouseInput: vanilla handling first, then one event to every element
	 */
	private void dispatchMouseEvent(int type, int button, boolean state, double mouseX, double mouseY, int wheel) {
		ActivationEvent evt = new ActivationEvent(type, button, state, (int) mouseX, (int) mouseY, wheel);
		//iterate over a copy: a listener may add or remove elements while the event is being dispatched
		for (GuiElement element : new ArrayList<>(this.elements)) {
			element.handleMouseInput(evt);
		}
	}

	@Override
	public boolean mouseClicked(double mouseX, double mouseY, int button) {
		super.mouseClicked(mouseX, mouseY, button);
		dispatchMouseEvent(Listener.MOUSE_DOWN, button, true, mouseX, mouseY, 0);
		return true;
	}

	@Override
	public boolean mouseReleased(double mouseX, double mouseY, int button) {
		super.mouseReleased(mouseX, mouseY, button);
		dispatchMouseEvent(Listener.MOUSE_UP, button, false, mouseX, mouseY, 0);
		return true;
	}

	/*
	 * Vanilla's container screen keeps every drag for its slots and never hands it to the widget that took the click
	 * (a scroll bar's thumb). A left click a widget took sets "dragging" (ContainerEventHandler.mouseClicked) and the
	 * slot code was skipped for that click, so that drag goes to the widget; a drag that started on a slot does not
	 * have the flag and stays vanilla's (spreading items).
	 */
	@Override
	public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
		if (button == 0 && isDragging() && getFocused() != null && getFocused().mouseDragged(mouseX, mouseY, button, dragX, dragY)) {
			return true;
		}
		return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
	}

	@Override
	public void mouseMoved(double mouseX, double mouseY) {
		super.mouseMoved(mouseX, mouseY);
		dispatchMouseEvent(Listener.MOUSE_MOVED, -1, false, mouseX, mouseY, 0);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
		int wheel = (int) (scrollY * 120);//LWJGL2 reported 120 per wheel notch, the widgets are written against that
		if (wheel != 0) {
			dispatchMouseEvent(Listener.MOUSE_WHEEL, -1, false, mouseX, mouseY, wheel);
		}
		return true;
	}

	private void dispatchKeyEvent(int type, int key, char ch, boolean state) {
		ActivationEvent evt = new ActivationEvent(type, key, ch, state);
		for (GuiElement element : new ArrayList<>(this.elements)) {
			element.handleKeyboardInput(evt);
		}
	}

	/*
	 * 1.12 handleKeyboardInput + keyTyped
	 */
	@Override
	public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
		//a focused vanilla widget gets the key first; while text is typed into one, the inventory key does not close.
		//Not while an old text field is selected: its keys are its own (a "-" typed there must not step a stepper)
		//Tab leaves a text field and Esc leaves it without closing the screen (a second Esc closes), for the old Text
		//element and a vanilla EditBox alike: otherwise the inventory key typed into the field it seemed to have left
		if (keyCode == GLFW.GLFW_KEY_TAB && selectedWidget != null) {
			onWidgetDeselected(selectedWidget);
		}
		GuiEventListener focused = selectedWidget == null ? getFocused() : null;
		if (focused instanceof EditBox box && !(box instanceof net.shadowmage.ancientwarfare.core.gui.kit.ValueField) && box.canConsumeInput()
				&& (keyCode == GLFW.GLFW_KEY_TAB || keyCode == GLFW.GLFW_KEY_ESCAPE)) {
			if (keyCode == GLFW.GLFW_KEY_TAB) {
				super.keyPressed(keyCode, scanCode, modifiers); //the screen's own Tab order moves the focus on
			}
			if (getFocused() == box) {
				setFocused(null);
			}
			box.setFocused(false);
			return true;
		}
		if (focused != null && keyCode != GLFW.GLFW_KEY_ESCAPE) {
			if (focused.keyPressed(keyCode, scanCode, modifiers) || (focused instanceof EditBox box && box.canConsumeInput())) {
				return true;
			}
		}
		GuiElement field = selectedWidget;
		dispatchKeyEvent(Listener.KEY_DOWN, keyCode, (char) 0, true);
		if (field != null && keyCode == GLFW.GLFW_KEY_ESCAPE) {
			//the old field lets go of the keyboard (also one that is disabled, hidden or inside a composite, which
			//never sees the key); the next Esc closes
			if (selectedWidget != null) {
				onWidgetDeselected(selectedWidget);
			}
			return true;
		}

		if (selectedWidget == null) {
			boolean isExitCommand = keyCode == GLFW.GLFW_KEY_ESCAPE || this.minecraft.options.keyInventory.isActiveAndMatches(InputConstants.getKey(keyCode, scanCode));
			//every Ancient Warfare screen: the inventory key (the binding, not the letter) closes it exactly like Escape,
			//as vanilla container screens do; no screen opts out. A screen that is a dialog of another
			//goes back to it in onGuiCloseRequested. While an old text field is selected (selectedWidget) the key types.
			if (isExitCommand) {
				closeGui();
			} else {
				super.keyPressed(keyCode, scanCode, modifiers);
			}
		}
		return true;
	}

	@Override
	public boolean charTyped(char codePoint, int modifiers) {
		if (selectedWidget == null && getFocused() != null && super.charTyped(codePoint, modifiers)) {
			return true;
		}
		dispatchKeyEvent(Listener.KEY_DOWN, GLFW.GLFW_KEY_UNKNOWN, codePoint, true);
		return true;
	}

	@Override
	public boolean keyReleased(int keyCode, int scanCode, int modifiers) {
		dispatchKeyEvent(Listener.KEY_UP, keyCode, (char) 0, false);
		if (selectedWidget == null) {
			super.keyReleased(keyCode, scanCode, modifiers);
		}
		return true;
	}

	protected final void closeGui() {
		if (onGuiCloseRequested()) {
			Minecraft.getInstance().player.closeContainer();
		}
	}

	/*
	 * over-rideable method for onGuiClosed w/ proper functionality -- (is called before the fucking container disappears)
	 * derived classes can override this to handle custom onClosed functionality (e.g. call container to send data to server/
	 * finalize settings)
	 *
	 * @return true if the GUI should closed -- false if another GUI has been opened/the GUI should not closed
	 */
	protected boolean onGuiCloseRequested() {
		return true;
	}

	/*
	 * A tab that opens its screen through the server (the worksite tabs): the server closes the old menu first, so the
	 * game grabs the mouse and puts the cursor in the window's middle before the new screen opens.
	 * keepCursorForNextScreen() before the switch; the next screen's init puts the cursor back where it was.
	 */
	private static double keptCursorX;
	private static double keptCursorY;
	private static long keptCursorAt;

	public static void keepCursorForNextScreen() {
		Minecraft mc = Minecraft.getInstance();
		keptCursorX = mc.mouseHandler.xpos();
		keptCursorY = mc.mouseHandler.ypos();
		keptCursorAt = net.minecraft.Util.getMillis();
	}

	/*
	 * Done on the new screen's first frame, not in init: Minecraft.setScreen releases the grabbed mouse (to the window's
	 * middle) around init, which undid a restore made there. The game's own idea of the cursor
	 * (MouseHandler.xpos / ypos, what hover uses) is set too: moving the system cursor alone sends no move event, so the
	 * screen went on hovering the middle until the mouse moved.
	 */
	private boolean restoreCursorOnFirstFrame;

	private static void restoreKeptCursor() {
		if (keptCursorAt != 0 && net.minecraft.Util.getMillis() - keptCursorAt < 3000) {
			Minecraft mc = Minecraft.getInstance();
			org.lwjgl.glfw.GLFW.glfwSetCursorPos(mc.getWindow().getWindow(), keptCursorX, keptCursorY);
			try {
				java.lang.reflect.Field x = net.minecraft.client.MouseHandler.class.getDeclaredField("xpos");
				java.lang.reflect.Field y = net.minecraft.client.MouseHandler.class.getDeclaredField("ypos");
				x.setAccessible(true);
				y.setAccessible(true);
				x.setDouble(mc.mouseHandler, keptCursorX);
				y.setDouble(mc.mouseHandler, keptCursorY);
			}
			catch (ReflectiveOperationException | RuntimeException e) {
				//the system cursor is back; the game catches up on the next mouse move
			}
		}
		keptCursorAt = 0;
	}

	@Override
	protected void init() {
		super.init();
		restoreCursorOnFirstFrame = keptCursorAt != 0;
		if (!initDone) {
			initElements();
			initDone = true;
		}
		this.setupElements();
		for (GuiElement element : this.elements) {
			element.updateGuiPosition(leftPos, topPos);
		}
		for (HostedWidget hosted : hostedWidgets) {
			removeWidget(hosted.widget());
			addRenderableWidget(hosted.widget());
		}
		placeVanillaWidgets();
	}

	@Override
	protected void containerTick() {
		if (this.shouldUpdate) {
			menu.setGui(this);
			this.init();
			this.shouldUpdate = false;
		}
		super.containerTick();
	}

	@Override
	protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
		graphics.setColor(1.0F, 1.0F, 1.0F, 1.0F);
		int panelX = width / 2 - imageWidth / 2;
		int panelY = (height / 2) - (imageHeight / 2);
		if (backgroundTexture == GuiElement.backgroundTextureLocation) {
			Theme.blit(graphics, Theme.Sprite.PANEL, panelX, panelY, imageWidth, imageHeight);
		} else if (backgroundTexture != null) {
			RenderTools.renderQuarteredTexture(graphics, backgroundTexture, 256, 256, 0, 0, 256, 240, panelX, panelY, imageWidth, imageHeight);
		}
		for (Slot slot : this.menu.slots) {
			if (!menu.isSlotHidden(slot)) {
				Theme.blit(graphics, Theme.Sprite.SLOT, slot.x - 1 + leftPos, slot.y - 1 + topPos, 18, 18);
			}
		}
	}

	@Override
	protected void renderSlot(GuiGraphics graphics, Slot slot) {
		if (!menu.isSlotHidden(slot)) {
			super.renderSlot(graphics, slot);
		}
	}

	/*
	 * slot hit test used by the vanilla hover / click code; no slot can be hit while the container hides its slots
	 */
	@Override
	protected boolean isHovering(int x, int y, int width, int height, double mouseX, double mouseY) {
		return !menu.isSlotHiddenAt(x, y) && super.isHovering(x, y, width, height, mouseX, mouseY);
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTicks) {
		partialRenderTick = partialTicks;
		if (restoreCursorOnFirstFrame) {
			restoreCursorOnFirstFrame = false;
			restoreKeptCursor();
		}
		Theme.Set before = Theme.begin(themeSet(), labelsOverWorld());
		try {
			placeVanillaWidgets();
			super.render(graphics, mouseX, mouseY, partialTicks);
			renderTooltip(graphics, mouseX, mouseY);
			if (!tooltipStack.isEmpty()) {
				graphics.renderTooltip(font, tooltipStack, tooltipX, tooltipY);
				tooltipStack = ItemStack.EMPTY;
			}
			if (elementTooltip != null) {
				elementTooltip.renderTooltip(graphics, elementTooltipX, elementTooltipY, partialRenderTick);
				elementTooltip = null;
			}
			//the item tooltip of a kit widget that shows items (GhostSlot, ItemGrid)
			for (HostedWidget hosted : hostedWidgets) {
				if (hosted.widget().visible && hosted.widget() instanceof net.shadowmage.ancientwarfare.core.gui.kit.ItemHover hover && !hover.hoveredItem().isEmpty()) {
					graphics.renderTooltip(font, hover.hoveredItem(), mouseX, mouseY);
				}
			}
			if (stripTooltip != null && !stripTooltip.isEmpty()) {
				graphics.renderComponentTooltip(font, stripTooltip, mouseX, mouseY);
				stripTooltip = null;
			}
		}
		finally {
			Theme.end(before);
		}
	}

	/*
	 * 1.12 drawGuiContainerForegroundLayer. The pose is translated to leftPos/topPos by the vanilla screen,
	 * elements render in absolute screen coordinates.
	 */
	@Override
	protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
		graphics.pose().pushPose();
		graphics.pose().translate(-leftPos, -topPos, 0);
		long time = System.currentTimeMillis();
		graphics.setColor(1.f, 1.f, 1.f, 1.f);
		for (GuiElement element : elements) {
			element.render(graphics, mouseX, mouseY, partialRenderTick);
			if (statusStrip == null || keepElementTooltips) {
				//relaid screens have no element tooltips: the strip says it
				element.postRender(mouseX, mouseY, partialRenderTick, time, this);
			}
		}
		renderStrip(graphics, mouseX, mouseY);
		graphics.pose().popPose();
	}

	/*
	 * call this method to enforce a re-initialization of gui at the start of next game tick (not render tick)<br>
	 * setupElements() will then be called<br>
	 * and all elements will have their position updated
	 */
	/*
	 * checks (showcase GUI pass): a screen with client-side tabs visits each tab, as a player's clicks would after the
	 * screen opened, and gives the screen rectangle (x, y, w, h) of every text field it shows there; then goes back
	 */
	public java.util.List<int[]> textFieldsOnEveryTabForChecks() {
		return java.util.List.of();
	}

	@Override
	public void refreshGui() {
		this.shouldUpdate = true;
	}

	/*
	 * Sub-classes should implement this method to add initial gui elements.<br>
	 * Only called a single time, shortly after construction,
	 * but before any rendering or other update methods are called
	 */
	public abstract void initElements();

	/*
	 * sub-classes should implement this method to setup/change any elements that need adjusting when the gui is initialized<br>
	 * any elements that are positioned outside of the gui-window space will need their positions updated by calling element.setPosition(xPos, yPos)
	 * as they reference internal position relative to the guiLeft / guiTop values from this gui (which are passed in and updated directly after setupElements() is called)<br>
	 * Always called at least once, directly after {@link #initElements()}
	 */
	public abstract void setupElements();

	/*
	 * sub-classes should override this method to handle any expected packet data
	 */
	@Override
	public void handlePacketData(CompoundTag data) {

	}

	@Override
	public void onWidgetSelected(GuiElement element) {
		this.selectedWidget = element;
		element.setSelected(true);
		//an old field takes the keyboard: no vanilla widget keeps the focus (and its keys) behind it
		setFocused(null);
	}

	@Override
	public void onWidgetDeselected(GuiElement element) {
		if (selectedWidget == element) {
			selectedWidget = null;
		}
		element.setSelected(false);
	}

	public void onCompositeCleared(List<GuiElement> compositeElements) {
		if (compositeElements.contains(selectedWidget)) {
			selectedWidget = null;
		}
	}

	/*
	 * Action event for gui-widgets.  A single event is sent to all element / listeners for each input event (key up/down, mouse up/down/move/wheel)
	 *
	 * @author Shadowmage
	 */
	public static class ActivationEvent {
		/*
		 * the type of event, one of the Listener constants (KEY_UP, KEY_DOWN, MOUSE_UP, MOUSE_DOWN, MOUSE_WHEEL, MOUSE_MOVED)
		 */
		public final int type;

		/*
		 * what key was pressed? (GLFW key code; GLFW_KEY_UNKNOWN for a typed-character event)
		 */
		public int key;

		/*
		 * the mouse button number.
		 * -1 = none
		 * 0 = LMB
		 * 1 = RMB
		 * 2+= ?
		 */
		public int mButton;
		/*
		 * the state of the button or key.  true for pressed, false for released
		 */
		public boolean state;
		/*
		 * the input char, for keyboard events (0 for a key press without character)
		 */
		public char ch;
		/*
		 * mouse x position
		 */
		public int mx;
		/*
		 * mouse y position
		 */
		public int my;
		/*
		 * mouse-wheel delta movement
		 */
		public int mw;//mousewheel delta movement

		private ActivationEvent(int type, int button, boolean state, int mx, int my, int mw) {
			this.type = type;
			this.mButton = button;
			this.state = state;
			this.mx = mx;
			this.my = my;
			this.mw = mw;
		}

		private ActivationEvent(int type, int key, char character, boolean state) {
			this.type = type;
			this.key = key;
			this.ch = character;
			this.state = state;
		}
	}

	/*
	 * Push a new scissors-test viewport onto the stack.<br>
	 * If this viewport would extend outside of the currently-set viewport, it
	 * will be truncated to fit inside of the existing viewport
	 * (the stack and the truncation are done by GuiGraphics in 1.21.1)
	 */
	public static void pushViewport(GuiGraphics graphics, int x, int y, int w, int h) {
		graphics.enableScissor(x, y, x + w, y + h);
	}

	/*
	 * pop a scissors-test viewport off of the stack
	 */
	public static void popViewport(GuiGraphics graphics) {
		graphics.disableScissor();
	}

}
