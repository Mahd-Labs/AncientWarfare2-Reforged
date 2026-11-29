package net.shadowmage.ancientwarfare.npc.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.shadowmage.ancientwarfare.core.container.ContainerBase;
import net.shadowmage.ancientwarfare.core.gui.GuiContainerBase;
import net.shadowmage.ancientwarfare.core.gui.elements.Stepper;
import net.shadowmage.ancientwarfare.core.gui.elements.Text;
import net.shadowmage.ancientwarfare.core.gui.kit.Kit;
import net.shadowmage.ancientwarfare.core.gui.kit.Painter;
import net.shadowmage.ancientwarfare.core.gui.kit.StatusStrip;
import net.shadowmage.ancientwarfare.core.gui.kit.StripText;
import net.shadowmage.ancientwarfare.core.gui.kit.Tile;
import net.shadowmage.ancientwarfare.core.gui.kit.ValueField;
import net.shadowmage.ancientwarfare.core.gui.theme.Theme;
import net.shadowmage.ancientwarfare.npc.container.ContainerNpcCreativeControls;
import net.shadowmage.ancientwarfare.npc.entity.NpcPlayerOwned;
import net.shadowmage.ancientwarfare.npc.entity.NpcTiers;
import net.shadowmage.ancientwarfare.npc.item.ItemNpcSpawner;
import org.lwjgl.glfw.GLFW;

import javax.annotation.Nullable;

/*
 * The creative controls, relaid in the dark set: 256 x 200, no player inventory,
 * creative players only (as before). Owner and skin; the three overrides as steppers (-1 = Default; double-click to type);
 * the level and tier steppers (applied by the server at once, as before); Wanders and, on faction NPCs, Own
 * equipment. Owner, overrides and wander are sent on close, only the ones that changed.
 * Fields that do nothing for this NPC are greyed with the reason: damage and armour overrides on
 * player-owned NPCs (NpcPlayerOwned always answers -1 for both), the owner on faction NPCs.
 */
public class GuiNpcCreativeControls extends GuiContainerBase<ContainerNpcCreativeControls> {
	private static final int W = 256;
	private static final int H = 200;
	private static final int STRIP_Y = 180;
	private static final int OVERRIDES_Y = 80;
	private static final int[] OVERRIDE_X = {8, 92, 176};
	private static final int[] OVERRIDE_MAX = {1024, 1000, 1000};
	private static final String[] OVERRIDE_KEYS = {"health", "damage", "armor"};

	private Text ownerNameInput;
	private final Stepper[] overrides = new Stepper[3];
	private Stepper levelStepper;
	private Stepper tierStepper;
	@Nullable
	private ValueField typing;
	private int typingIndex = -1;
	private boolean hasChanged = false;

	public GuiNpcCreativeControls(ContainerBase container) {
		super(container, W, H);
	}

	@Override
	protected Theme.Set themeSet() {
		return Theme.relaid();
	}

	private boolean faction() {
		return getContainer().isFactionNpc();
	}

	private Component jobTitle() {
		return Component.translatable("entity.ancientwarfarenpc." + getContainer().entity.getNpcFullType() + ".name");
	}

	@Override
	public Component getTitle() {
		return Component.translatable("guistrings.npc.cc.title", jobTitle());
	}

	private int value(int i) {
		ContainerNpcCreativeControls c = getContainer();
		return i == 0 ? c.maxHealth : i == 1 ? c.attackDamage : c.armorValue;
	}

	private void set(int i, int v) {
		ContainerNpcCreativeControls c = getContainer();
		switch (i) {
			//health 0 is no override on the server too (only > 0 sets one); one value means Default: -1. So "+" from
			//Default goes to the NPC's maximum health now, "−" from 1 back to Default, and a typed 0 saves -1
			case 0 -> c.maxHealth = v != 0 ? v : c.maxHealth < 0 ? currentMaxHealth() : -1;
			case 1 -> c.attackDamage = v;
			default -> c.armorValue = v;
		}
		hasChanged = true;
	}

	/* "+" from Default starts at the NPC's maximum health now, not at 1: one click must not
	 * make it a one-hit kill */
	private int currentMaxHealth() {
		return getContainer().entity == null ? 1 : Math.max(1, net.minecraft.util.Mth.ceil(getContainer().entity.getMaxHealth()));
	}

	/* -1 (and 0 for health) is Default */
	private static String shown(int i, int v) {
		return v < 0 || i == 0 && v == 0 ? Component.translatable("guistrings.npc.cc.default").getString() : String.valueOf(v);
	}

	@Nullable
	private Component overrideOff(int i) {
		return i > 0 && getContainer().entity instanceof NpcPlayerOwned ? Component.translatable("guistrings.npc.cc.s.owned_off") : null;
	}

	@Override
	public void initElements() {
		addGuiElement(new Painter(this::paint));
		statusStrip = new StatusStrip(1, STRIP_Y, W - 2).idle(() -> StripText.of(Component.translatable("guistrings.npc.cc.idle"), null));
		ownerNameInput = new Text(56, 40, 120, "", this) {
			@Override
			public void onTextUpdated(String oldText, String newText) {
				getContainer().ownerName = newText;
				hasChanged = true;
			}
		};
		addGuiElement(ownerNameInput);
		//the skin it has is in the strip (a description does not fit the 40 px tile)
		addVanillaWidget(new Tile(40, 14, Component.empty(), b -> Minecraft.getInstance().setScreen(new GuiSkinSelection(this, getContainer())))
				.text(() -> Component.translatable("guistrings.npc.cc.skin_change"))
				.strip(() -> StripText.of(Component.literal(getContainer().skinSettings.getDescription()), null)), 208, 40);
		for (int i = 0; i < 3; i++) {
			int index = i;
			overrides[i] = new Stepper(Component.translatable("guistrings.npc.cc." + OVERRIDE_KEYS[i]), 44, -1, OVERRIDE_MAX[i], value(i), v -> set(index, v))
					.stripMode(14, () -> StripText.of(Component.translatable("guistrings.npc.cc.s." + OVERRIDE_KEYS[index]), Component.translatable("guistrings.npc.cc.s.steps")))
					.steps(1, 10).ctrlTo(-1).format(v -> shown(index, v)).greyed(() -> overrideOff(index))
					.onValueDoubleClicked(() -> startTyping(index));
			addVanillaWidget(overrides[i], OVERRIDE_X[i], OVERRIDES_Y);
		}
		addVanillaWidget(new Tile(116, 16, Component.empty(), b -> {
			getContainer().wander = !getContainer().wander;
			hasChanged = true;
		}).text(() -> Component.translatable(getContainer().wander ? "guistrings.npc.cc.wander_on" : "guistrings.npc.cc.wander_off")).selected(() -> getContainer().wander)
				.strip(() -> StripText.of(Component.translatable("guistrings.npc.cc.s.wander"), null)), 8, 162);
		if (faction()) {
			addVanillaWidget(new Tile(116, 16, Component.empty(), b -> {
				getContainer().hasCustomEquipment = !getContainer().hasCustomEquipment;
				hasChanged = true;
			}).text(() -> Component.translatable(getContainer().hasCustomEquipment ? "guistrings.npc.cc.equip_on" : "guistrings.npc.cc.equip_off"))
					.selected(() -> getContainer().hasCustomEquipment)
					.strip(() -> StripText.of(Component.translatable("guistrings.npc.cc.s.equip"), Component.translatable("guistrings.npc.cc.s.equip2"))), 128, 162);
		}
	}

	private void startTyping(int index) {
		stopTyping(false);
		int v = value(index);
		typingIndex = index;
		//the field takes the stepper's place while it is typed in
		typing = new ValueField(68, 14, Component.translatable("guistrings.npc.cc." + OVERRIDE_KEYS[index]), v < 0 ? "" : String.valueOf(v), -1, OVERRIDE_MAX[index],
				ValueField::parseInt, false, typed -> set(index, index == 0 && typed == 0 ? -1 : typed), () -> stopTyping(false));
		addVanillaWidget(typing, OVERRIDE_X[index], OVERRIDES_Y);
		setFocused(typing);
		typing.setFocused(true);
	}

	private void stopTyping(boolean keep) {
		ValueField field = typing;
		if (field == null) {
			return;
		}
		typing = null;
		typingIndex = -1;
		if (keep) {
			field.keep();
		}
		removeVanillaWidget(field);
	}

	@Override
	public void setupElements() {
		if (!ownerNameInput.selected()) {
			ownerNameInput.setText(getContainer().ownerName);
		}
		ownerNameInput.setEnabled(!faction());
		setupLevelElements();
	}

	/* the level and tier steppers, once the server's level data is here (improvements.npc_level_editor) */
	private void setupLevelElements() {
		ContainerNpcCreativeControls c = getContainer();
		if (c.level < 0) {
			return;
		}
		if (levelStepper == null) {
			//each click is applied by the server at once and the screen shows its answer
			levelStepper = new Stepper(Component.translatable("guistrings.npc.level"), 28, 0, c.maxLevel, c.level, getContainer()::requestLevel)
					.stripMode(14, () -> StripText.of(Component.translatable("guistrings.npc.level_info", getContainer().level, experience()), null));
			levelStepper.setLimitReasons("guistrings.npc.stepper.level_min", "guistrings.npc.stepper.level_max");
			addVanillaWidget(levelStepper, 44, 116);
			tierStepper = new Stepper(Component.translatable("guistrings.npc.tier_label"), 28, NpcTiers.MIN_TIER, NpcTiers.MAX_TIER, c.tier, getContainer()::requestTier)
					.stripMode(14, () -> StripText.of(Component.translatable("guistrings.npc.cc.s.tier", getContainer().tier, NpcTiers.MAX_TIER),
							getContainer().tier >= NpcTiers.MAX_TIER ? Component.translatable("guistrings.npc.stepper.tier_unreachable") : null));
			tierStepper.setLimitReasons("guistrings.npc.stepper.tier_min", "guistrings.npc.stepper.tier_max");
			addVanillaWidget(tierStepper, 176, 116);
		}
		levelStepper.setRange(0, c.maxLevel);
		levelStepper.setValue(c.level);
		tierStepper.setValue(c.tier);
	}

	private String experience() {
		ContainerNpcCreativeControls c = getContainer();
		return c.levelExperienceNeeded < 0 ? net.minecraft.client.resources.language.I18n.get("guistrings.npc.experience_max", c.levelExperience)
				: c.levelExperience + " / " + c.levelExperienceNeeded;
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTicks) {
		for (int i = 0; i < 3; i++) {
			overrides[i].setValue(value(i));
			overrides[i].visible = i != typingIndex;
		}
		super.render(graphics, mouseX, mouseY, partialTicks);
	}

	private void paint(GuiGraphics graphics, int left, int top, int mouseX, int mouseY) {
		ContainerNpcCreativeControls c = getContainer();
		ItemStack icon = ItemNpcSpawner.getSpawnerItemForNpc(c.entity);
		if (!icon.isEmpty()) {
			Kit.icon(graphics, icon, left + 4, top + 4, false);
		}
		Kit.title(graphics, getTitle(), left + 24, top + 8, 176, Theme.Colour.KIT_TITLE.get(), false);
		int sec = Theme.Colour.KIT_SEC.get();
		Kit.heading(graphics, Component.translatable("guistrings.npc.cc.h_owner"), left + 8, top + 28, 240);
		graphics.drawString(font, Component.translatable("guistrings.npc.cc.owner"), left + 8, top + 43, faction() ? Theme.Colour.KIT_OFF_TXT.get() : sec, false);
		Kit.well(graphics, left + 55, top + 39, 122, 16);
		graphics.drawString(font, Component.translatable("guistrings.npc.cc.skin"), left + 184, top + 43, sec, false);
		Kit.heading(graphics, Component.translatable("guistrings.npc.cc.h_overrides"), left + 8, top + 60, 240);
		for (int i = 0; i < 3; i++) {
			graphics.drawString(font, Component.translatable("guistrings.npc.cc." + OVERRIDE_KEYS[i]), left + OVERRIDE_X[i], top + 70,
					overrideOff(i) != null ? Theme.Colour.KIT_OFF_TXT.get() : sec, false);
		}
		Kit.heading(graphics, Component.translatable("guistrings.npc.cc.h_level"), left + 8, top + 104, 240);
		if (c.level >= 0) {
			graphics.drawString(font, Component.translatable("guistrings.npc.level"), left + 8, top + 119, sec, false);
			graphics.drawString(font, Component.translatable("guistrings.npc.level_range", c.maxLevel), left + 100, top + 119, sec, false);
			graphics.drawString(font, Component.translatable("guistrings.npc.tier_label"), left + 140, top + 119, sec, false);
			Kit.text(graphics, Component.translatable("guistrings.npc.level_info", c.level, experience()), left + 8, top + 133, 240, sec, false);
			String jobKey = "entity.ancientwarfarenpc." + c.levelType + ".name";
			Kit.text(graphics, Component.translatable("guistrings.npc.level_job", net.minecraft.client.resources.language.I18n.exists(jobKey)
					? Component.translatable(jobKey) : Component.literal(c.levelType)), left + 8, top + 143, 240, sec, false);
		}
		Kit.heading(graphics, Component.translatable("guistrings.npc.cc.h_behaviour"), left + 8, top + 152, 240);
	}

	@Nullable
	@Override
	protected StripText elementStrip(int mouseX, int mouseY) {
		int x = mouseX - leftPos;
		int y = mouseY - topPos;
		if (x >= 55 && x < 177 && y >= 39 && y < 55) {
			return faction() ? StripText.refused(Component.translatable("guistrings.npc.cc.s.owner_off"), null)
					: StripText.of(Component.translatable("guistrings.npc.cc.s.owner"), null);
		}
		return null;
	}

	@Override
	public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
		//Esc drops the open value field only while it has the keyboard; with the owner field selected instead, Esc is
		//that field's (it lets go of the keyboard)
		if (typing != null && typing.isFocused() && keyCode == GLFW.GLFW_KEY_ESCAPE) {
			stopTyping(false);
			return true;
		}
		return super.keyPressed(keyCode, scanCode, modifiers);
	}

	/* for the showcase */
	public void typeForChecks(int index) {
		startTyping(index);
	}

	@Override
	protected boolean onGuiCloseRequested() {
		stopTyping(true);
		if (hasChanged) {
			getContainer().sendChangesToServer();
		}
		//back to the NPC's normal screen (whatever that is for the NPC), as before
		getContainer().entity.openGUI(player);
		return false;
	}
}
