package net.shadowmage.ancientwarfare.npc.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.shadowmage.ancientwarfare.core.gui.GuiContainerBase;
import net.shadowmage.ancientwarfare.core.gui.GuiSelectFromList;
import net.shadowmage.ancientwarfare.core.gui.kit.Kit;
import net.shadowmage.ancientwarfare.core.gui.kit.Painter;
import net.shadowmage.ancientwarfare.core.gui.kit.StatusStrip;
import net.shadowmage.ancientwarfare.core.gui.kit.StripText;
import net.shadowmage.ancientwarfare.core.gui.kit.Tile;
import net.shadowmage.ancientwarfare.core.gui.theme.Theme;
import net.shadowmage.ancientwarfare.npc.container.ContainerNpcBase;
import net.shadowmage.ancientwarfare.npc.container.ISkinSettingsContainer;
import net.shadowmage.ancientwarfare.npc.entity.NpcBase;
import net.shadowmage.ancientwarfare.npc.item.ItemNpcSpawner;
import net.shadowmage.ancientwarfare.npc.skin.NpcSkinManager;
import net.shadowmage.ancientwarfare.npc.skin.NpcSkinSettings;
import net.shadowmage.ancientwarfare.npc.skin.NpcSkinSettings.SkinType;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.List;
import java.util.stream.Collectors;

/*
 * The NPC's skin in the dark set (256 x 204, no slots): where the skin comes from (Default / A player / An NPC type) as
 * radio tiles, the chosen source's controls under them, Slim arms for every source but Default, and the NPC's preview on
 * the right (it turns with the mouse, as before). The settings are this screen's copy, sent when it closes, as before.
 */
public class GuiSkinSelection extends GuiContainerBase {
	private static final int W = 256;
	private static final int H = 204;
	private final GuiContainerBase<? extends ContainerNpcBase<NpcBase>> parent;
	private final NpcSkinSettings skinSettings;
	private final ISkinSettingsContainer skinSettingsContainer;
	private int mouseX;
	private int mouseY;
	private int playerSkinUpdateCooldown = 0;
	private boolean updatePlayerSkin = false;
	private EditBox name;
	private Tile type;
	private Tile random;
	private Tile skin;
	/* Slim arms at its three places (hosted widgets are placed every frame, so one tile cannot move): 114, 132, 150 */
	private final Tile[] alex = new Tile[3];

	public GuiSkinSelection(GuiContainerBase<? extends ContainerNpcBase<NpcBase>> parent, ISkinSettingsContainer skinSettingsContainer) {
		//1.12 ran this screen on a throw-away slot-less ContainerBase. A container cannot be created outside of the menu registry
		//in 1.21.1, so it runs on the parent container with its slots hidden (restored when returning to the parent).
		super(parent.getContainer(), W, H);
		parent.getContainer().removeSlots();
		this.parent = parent;
		this.skinSettings = skinSettingsContainer.getSkinSettings();
		this.skinSettingsContainer = skinSettingsContainer;
	}

	@Override
	protected Theme.Set themeSet() {
		return Theme.relaid();
	}

	@Override
	public Component getTitle() {
		return Component.translatable("gui.ancientwarfare.title.skin_selection");
	}

	private NpcBase npc() {
		return parent.getContainer().entity;
	}

	private static String skinName(ResourceLocation rl) {
		return rl == null ? "" : rl.toString().replace("ancientwarfare:skin_pack/", "").replace(".png", "");
	}

	/* a name from the skin packs (up to 53 letters) cut to a tile's room, so the tile itself never cuts */
	private static Component cut(String text) {
		return Component.literal(Kit.cut(Component.literal(text), 112));
	}

	@Override
	public void initElements() {
		addGuiElement(new Painter(this::paint));
		statusStrip = new StatusStrip(1, 180, W - 2).idle(() -> StripText.of(Component.translatable("guistrings.npc.th.idle2"), null)); //sent on close
		String[][] sources = {{"default", "s.default"}, {"player", "s.player"}, {"npc_type", "s.npc_type"}};
		for (int i = 0; i < 3; i++) {
			SkinType kind = SkinType.values()[i];
			String[] keys = sources[i];
			addVanillaWidget(new Tile(76, 16, Component.translatable("guistrings.skin." + keys[0]), b -> {
				skinSettings.setSkinType(kind);
				if (kind == SkinType.PLAYER) {
					updatePlayerSkin = true;
				}
			}).selected(() -> skinSettings.getSkinType() == kind)
					.strip(() -> StripText.of(Component.translatable("guistrings.skin." + keys[1]), null)), 8, 38 + 18 * i);
		}
		name = new EditBox(font, 0, 0, 120, 14, Component.translatable("guistrings.skin.player_hint"));
		name.setMaxLength(32);
		name.setValue(skinSettings.getPlayerName());
		name.setHint(Component.translatable("guistrings.skin.player_hint").withColor(Theme.Colour.KIT_HINT.get()));
		name.setResponder(text -> {
			if (!text.equals(skinSettings.getPlayerName())) {
				skinSettings.setPlayerName(text);
				updatePlayerSkin = true;
			}
		});
		addVanillaWidget(name, 8, 96);
		type = new Tile(120, 16, Component.empty(), b -> Minecraft.getInstance().setScreen(new GuiSelectFromList<>(GuiSkinSelection.this,
				skinSettings.getNpcTypeName(), s -> s, () -> NpcSkinManager.getSkinTypes().stream().sorted().collect(Collectors.toList()), s -> {
			skinSettings.setNpcTypeName(s);
			skinSettings.resetNpcTypeSkin();
		}))).text(() -> skinSettings.getNpcTypeName().isEmpty() ? Component.translatable("guistrings.skin.type_none")
				: cut(skinSettings.getNpcTypeName()))
				.strip(() -> StripText.of(Component.translatable("guistrings.skin.s.type"), null));
		addVanillaWidget(type, 8, 96);
		random = new Tile(104, 16, Component.empty(), b -> skinSettings.setRandom(!skinSettings.isRandom()))
				.text(() -> Component.translatable(skinSettings.isRandom() ? "guistrings.skin.random_on" : "guistrings.skin.random_off"))
				.selected(skinSettings::isRandom)
				.strip(() -> StripText.of(Component.translatable("guistrings.skin.s.random"), null));
		addVanillaWidget(random, 8, 114);
		skin = new Tile(120, 16, Component.empty(), b -> Minecraft.getInstance().setScreen(new GuiSelectFromList<>(GuiSkinSelection.this,
				skinSettings.getNpcTypeSkin().orElse(null), GuiSkinSelection::skinName,
				() -> NpcSkinManager.getTypeSkins(skinSettings.getNpcTypeName()).stream().sorted().collect(Collectors.toList()), skinSettings::setNpcTypeSkin)))
				.text(() -> skinSettings.getNpcTypeSkin().map(rl -> cut(skinName(rl)))
						.orElse(Component.translatable("guistrings.skin.skin_none")))
				.strip(() -> StripText.of(Component.translatable("guistrings.skin.s.skin"), null));
		addVanillaWidget(skin, 8, 132);
		for (int i = 0; i < alex.length; i++) {
			alex[i] = new Tile(104, 16, Component.empty(), b -> skinSettings.setAlexModel(!skinSettings.isAlexModel()))
					.text(() -> Component.translatable(skinSettings.isAlexModel() ? "guistrings.skin.alex_on" : "guistrings.skin.alex_off"))
					.selected(skinSettings::isAlexModel)
					.strip(() -> StripText.of(Component.translatable("guistrings.skin.s.alex"), null));
			addVanillaWidget(alex[i], 8, 114 + 18 * i);
		}
	}

	@Override
	public void setupElements() {
	}

	@Override
	protected void init() {
		super.init();
		layout();
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTicks) {
		this.mouseX = mouseX;
		this.mouseY = mouseY;
		layout();
		super.render(graphics, mouseX, mouseY, partialTicks);
	}

	/* the chosen source's controls under the tiles; Slim arms moves up when the skin tile is hidden */
	private void layout() {
		SkinType kind = skinSettings.getSkinType();
		boolean npcType = kind == SkinType.NPC_TYPE;
		boolean skinShown = npcType && !skinSettings.getNpcTypeName().isEmpty() && !skinSettings.isRandom();
		name.visible = name.active = kind == SkinType.PLAYER;
		type.visible = type.active = npcType;
		random.visible = random.active = npcType;
		skin.visible = skin.active = skinShown;
		int at = kind == SkinType.DEFAULT ? -1 : kind == SkinType.PLAYER ? 0 : skinShown ? 2 : 1;
		for (int i = 0; i < alex.length; i++) {
			alex[i].visible = alex[i].active = i == at;
		}
	}

	private void paint(GuiGraphics graphics, int left, int top, int mx, int my) {
		Kit.header(graphics, left, top, W, ItemNpcSpawner.getSpawnerItemForNpc(npc()), getTitle());
		Kit.heading(graphics, Component.translatable("guistrings.skin.h_source"), left + 8, top + 26, 124);
	}

	@Override
	protected void renderBg(GuiGraphics graphics, float partialTicks, int mx, int my) {
		super.renderBg(graphics, partialTicks, mx, my);
		processPlayerSkinUpdate();
		Kit.well(graphics, leftPos + 140, topPos + 26, 108, 150);
		int posX = leftPos + 194;
		int posY = topPos + 166;
		drawEntityOnScreen(graphics, posX, posY, 60, posX - mouseX, posY - 90 - mouseY, npc());
	}

	private void processPlayerSkinUpdate() {
		if (playerSkinUpdateCooldown > 0) {
			playerSkinUpdateCooldown--;
			return;
		}
		if (!updatePlayerSkin) {
			return;
		}
		updatePlayerSkin = false;
		skinSettingsContainer.handleNpcSkinUpdate();
		playerSkinUpdateCooldown = 40;
	}

	/* for the showcase */
	public void sourceForChecks(SkinType kind) {
		skinSettings.setSkinType(kind);
	}

	/* for the showcase: an NPC type by name (a skin pack's names run to 53 letters) */
	public void typeNameForChecks(String typeName) {
		skinSettings.setSkinType(SkinType.NPC_TYPE);
		skinSettings.setRandom(false);
		skinSettings.setNpcTypeName(typeName);
	}

	/*
	 * 1.12 copy of GuiInventory.drawEntityOnScreen (entity feet at posX / posY). The 1.21.1 equivalent of that vanilla method is
	 * InventoryScreen.renderEntityInInventory, called here with no extra translation so the feet stay at posX / posY.
	 */
	public static void drawEntityOnScreen(GuiGraphics graphics, int posX, int posY, int scale, float mouseX, float mouseY, LivingEntity ent) {
		float angleX = (float) Math.atan((double) (mouseX / 40.0F));
		float angleY = (float) Math.atan((double) (mouseY / 40.0F));
		Quaternionf pose = new Quaternionf().rotateZ((float) Math.PI);
		Quaternionf cameraOrientation = new Quaternionf().rotateX(angleY * 20.0F * (float) (Math.PI / 180.0));
		pose.mul(cameraOrientation);
		float f = ent.yBodyRot;
		float f1 = ent.getYRot();
		float f2 = ent.getXRot();
		float f3 = ent.yHeadRotO;
		float f4 = ent.yHeadRot;
		ent.yBodyRot = 180.0F + angleX * 20.0F;
		ent.setYRot(180.0F + angleX * 40.0F);
		ent.setXRot(-angleY * 20.0F);
		ent.yHeadRot = ent.getYRot();
		ent.yHeadRotO = ent.getYRot();
		InventoryScreen.renderEntityInInventory(graphics, posX, posY, scale, new Vector3f(), pose, cameraOrientation, ent);
		ent.yBodyRot = f;
		ent.setYRot(f1);
		ent.setXRot(f2);
		ent.yHeadRotO = f3;
		ent.yHeadRot = f4;
	}

	/*
	 * Enter confirms the player name and leaves the field. Esc leaves a text field before it closes a screen, so after
	 * typing a name "Enter, Esc" took a second Esc to close; now Enter is the first of those two.
	 */
	@Override
	public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
		if ((keyCode == org.lwjgl.glfw.GLFW.GLFW_KEY_ENTER || keyCode == org.lwjgl.glfw.GLFW.GLFW_KEY_KP_ENTER) && name != null && name.isFocused()) {
			name.setFocused(false);
			if (getFocused() == name) {
				setFocused(null);
			}
			return true;
		}
		return super.keyPressed(keyCode, scanCode, modifiers);
	}

	@Override
	protected boolean onGuiCloseRequested() {
		skinSettingsContainer.setSkinSettings(skinSettings);
		skinSettingsContainer.handleNpcSkinUpdate();
		parent.getContainer().addSlots();
		parent.refreshGui();
		Minecraft.getInstance().setScreen(parent);
		return false;
	}
}
