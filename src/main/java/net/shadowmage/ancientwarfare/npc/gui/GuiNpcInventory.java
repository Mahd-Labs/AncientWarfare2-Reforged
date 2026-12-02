package net.shadowmage.ancientwarfare.npc.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.shadowmage.ancientwarfare.core.container.ContainerBase;
import net.shadowmage.ancientwarfare.core.gui.GuiContainerBase;
import net.shadowmage.ancientwarfare.core.gui.elements.Text;
import net.shadowmage.ancientwarfare.core.gui.kit.Kit;
import net.shadowmage.ancientwarfare.core.gui.kit.Painter;
import net.shadowmage.ancientwarfare.core.gui.kit.StatusStrip;
import net.shadowmage.ancientwarfare.core.gui.kit.StripText;
import net.shadowmage.ancientwarfare.core.gui.kit.Tile;
import net.shadowmage.ancientwarfare.core.gui.theme.Theme;
import net.shadowmage.ancientwarfare.core.network.NetworkHandler;
import net.shadowmage.ancientwarfare.npc.container.ContainerNpcInventory;
import net.shadowmage.ancientwarfare.npc.entity.ArcherAmmo;
import net.shadowmage.ancientwarfare.npc.entity.NpcBase;
import net.shadowmage.ancientwarfare.npc.entity.NpcBard;
import net.shadowmage.ancientwarfare.npc.entity.NpcClasses;
import net.shadowmage.ancientwarfare.npc.entity.NpcCombat;
import net.shadowmage.ancientwarfare.npc.entity.NpcCourier;
import net.shadowmage.ancientwarfare.npc.entity.NpcPlayerOwned;
import net.shadowmage.ancientwarfare.npc.entity.NpcTiers;
import net.shadowmage.ancientwarfare.npc.entity.NpcTrader;
import net.shadowmage.ancientwarfare.npc.entity.NpcWorker;
import net.shadowmage.ancientwarfare.core.interfaces.IWorkSite.WorkType;
import net.shadowmage.ancientwarfare.npc.init.AWNPCItems;
import net.shadowmage.ancientwarfare.npc.item.ItemNpcSpawner;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/*
 * The NPC inventory, relaid in the dark set: panel 256 x 228.
 * - Header: name field, the job title (the subtype's name, read every frame from the equipment), Skin.
 * - Left: armour and hands, then the upkeep and work / combat / routing order slots; empty slots show a greyed picture.
 * - Middle: level, tier, experience and Promote (owned NPCs); then Work (workers) or Combat (archers: Stand ground).
 * - Right: the commands, top-down, only those that apply.
 * - The status strip says what the control or slot under the mouse does; idle: health and home.
 * Same container, slots and packets as before; the slots only moved (ContainerNpcInventory).
 */
public class GuiNpcInventory extends GuiContainerBase<ContainerNpcInventory> {
	private static final int W = 256;
	private static final int H = 228;
	private static final int INFO_X = 52;
	private static final int INFO_W = 108;
	private static final int CMD_X = 164;
	private static final int CMD_W = 84;
	/* Repack beside the Creative icon tile (16 wide at CREATIVE_X) */
	private static final int REPACK_W = 66;
	private static final int CREATIVE_X = 232;
	private static final int STRIP_Y = 124;

	private Text nameInput;
	@Nullable
	private Tile promote;
	@Nullable
	private Tile standGround;
	private Tile healsAll;
	@Nullable
	private Tile unassign;
	@Nullable
	private Tile resetHome;
	private Tile skin;

	public GuiNpcInventory(ContainerBase container) {
		super(container);
		this.imageWidth = W;
		this.imageHeight = H;
	}

	@Override
	protected Theme.Set themeSet() {
		return Theme.relaid();
	}

	private NpcBase npc() {
		return getContainer().entity;
	}

	@Override
	public void initElements() {
		addGuiElement(new Painter(this::paint));
		nameInput = new Text(8, 4, 96, (npc().hasCustomName() ? npc().getCustomName().getString() : ""), this) {
			@Override
			public void onTextUpdated(String oldText, String newText) {
				getContainer().handleNpcNameUpdate(newText);
			}

			//Enter leaves the field, so "Enter, Esc" closes the screen (Esc leaves a field before it closes)
			@Override
			protected void onEnterPressed() {
				setSelected(false);
				GuiNpcInventory.this.onWidgetDeselected(this);
			}
		};
		addGuiElement(nameInput);

		skin = new Tile(40, 14, Component.translatable("guistrings.npc.npc_texture"), b -> Minecraft.getInstance().setScreen(new GuiSkinSelection(this, getContainer())))
				.greyed(this::notYours)
				.strip(() -> StripText.of(Component.translatable("guistrings.npc.inv.s.skin", Component.translatable(getContainer().skinSettings.getDescription())), null));
		addVanillaWidget(skin, 208, 4);

		statusStrip = new StatusStrip(1, STRIP_Y, W - 2).idle(this::idleStrip);

		//middle column: Promote (owned NPCs, when the server sends the level)
		if (npc() instanceof NpcPlayerOwned) {
			promote = new Tile(INFO_W, 16, Component.translatable("guistrings.npc.promote"), b -> getContainer().promote())
					.icon(new ItemStack(Items.EXPERIENCE_BOTTLE))
					.text(this::promoteLabel)
					.greyed(this::promoteGreyedReason, this::promoteGreyedLine2)
					.strip(this::promoteStrip);
			addVanillaWidget(promote, INFO_X, 66);
		}
		if (getContainer().isArcher) {
			standGround = new Tile(INFO_W, 16, Component.empty(), b -> getContainer().doNotPursue = !getContainer().doNotPursue)
					.text(() -> Component.translatable(getContainer().doNotPursue ? "guistrings.npc.inv.stand_ground_on" : "guistrings.npc.inv.stand_ground_off"))
					.selected(() -> getContainer().doNotPursue)
					.greyed(this::notYours)
					.strip(() -> StripText.of(getContainer().doNotPursue ? "guistrings.npc.inv.s.stand_on" : "guistrings.npc.inv.s.stand_off", "guistrings.npc.inv.s.stand2"));
			addVanillaWidget(standGround, INFO_X, 98);
		}
		if (getContainer().isOwnedMedic) {
			//the same place as an archer's Stand ground (a medic is never an archer)
			healsAll = new Tile(INFO_W, 16, Component.empty(), b -> getContainer().setHealsAll(!getContainer().healsAll))
					.text(() -> Component.translatable(getContainer().healsAll ? "guistrings.npc.inv.heal_all_on" : "guistrings.npc.inv.heal_all_off"))
					.selected(() -> getContainer().healsAll)
					.strip(() -> StripText.of(getContainer().healsAll ? "guistrings.npc.inv.s.heal_all_on" : "guistrings.npc.inv.s.heal_all_off", "guistrings.npc.inv.s.stand2"));
			addVanillaWidget(healsAll, INFO_X, 98);
		}
		if (npc() instanceof NpcWorker) {
			unassign = new Tile(16, 16, Component.literal("✘"), b -> getContainer().clearWorksite())
					.greyed(this::notYours)
					.strip(() -> StripText.of(Component.translatable("guistrings.npc.inv.s.unassign"), null));
			addVanillaWidget(unassign, 144, 98);
		}

		//the command column: only the commands that apply, top-down, no gaps
		List<Tile> commands = new ArrayList<>();
		commands.add(new Tile(CMD_W, 16, Component.empty(), b -> {
			getContainer().togglefollow();
			closeGui();
		}).icon(new ItemStack(Items.LEAD))
				.text(() -> Component.translatable(getContainer().following ? "guistrings.npc.inv.following" : "guistrings.npc.inv.follow"))
				.selected(() -> getContainer().following)
				.greyed(this::notYours)
				.strip(() -> StripText.of(getContainer().following ? "guistrings.npc.inv.s.unfollow" : "guistrings.npc.inv.s.follow", "guistrings.npc.inv.s.follow2")));
		Tile setHome = new Tile(68, 16, Component.translatable("guistrings.npc.inv.set_home"), b -> getContainer().setHome())
				.icon(new ItemStack(Items.OAK_DOOR))
				.greyed(this::notYours)
				.strip(() -> StripText.of("guistrings.npc.inv.s.set_home", "guistrings.npc.inv.s.set_home2"));
		commands.add(setHome);
		if (npc() instanceof NpcWorker) {
			commands.add(new Tile(CMD_W, 16, Component.translatable("guistrings.npc.inv.pointer"), b -> getContainer().requestWorkPointer())
					.icon(new ItemStack(AWNPCItems.WORK_POINTER.get()))
					.greyed(this::notYours)
					.strip(() -> StripText.of("guistrings.npc.inv.s.pointer", "guistrings.npc.inv.s.pointer2")));
		} else if (npc().hasAltGui()) {
			boolean bard = npc() instanceof NpcBard || npc() instanceof net.shadowmage.ancientwarfare.npc.entity.faction.NpcFactionBard;
			commands.add(new Tile(CMD_W, 16, Component.translatable(bard ? "guistrings.npc.inv.tunes" : "guistrings.npc.inv.trades"), b -> npc().openAltGui(player))
					.icon(new ItemStack(bard ? AWNPCItems.BARD_INSTRUMENT.get() : AWNPCItems.TRADE_ORDER.get()))
					.greyed(this::notYours)
					.strip(() -> StripText.of(bard ? "guistrings.npc.inv.s.tunes" : "guistrings.npc.inv.s.trades", null)));
		}
		//the server's repack_creative_only (ServerRules), not this client's config
		Tile repack = null;
		if (!net.shadowmage.ancientwarfare.core.network.ServerRules.repackCreativeOnly() || player.isCreative()) {
			repack = new Tile(REPACK_W, 16, Component.translatable("guistrings.npc.repack"), b -> {
				getContainer().repack();
				closeGui();
			}).icon(ItemNpcSpawner.getSpawnerItemForNpc(npc()))
					.greyed(this::notYours)
					.strip(() -> StripText.of("guistrings.npc.inv.s.repack", "guistrings.npc.inv.s.repack2"));
			commands.add(repack);
		}
		//Creative: an icon tile beside Repack, in the same row
		Tile creative = null;
		if (player.isCreative()) {
			creative = new Tile(16, 16, Component.translatable("guistrings.npc.inv.creative"),
					b -> NetworkHandler.INSTANCE.openGui(player, NetworkHandler.GUI_NPC_CREATIVE, npc().getId(), 0, 0))
					.icon(new ItemStack(Items.COMMAND_BLOCK)).iconOnly()
					.greyed(this::notYours)
					.strip(() -> StripText.of("guistrings.npc.inv.s.creative", null));
		}
		//Use armoury (owned combat NPCs and workers: the NPCs an armoury can serve), the last row
		if (npc() instanceof NpcPlayerOwned && (npc() instanceof NpcCombat || npc() instanceof NpcWorker)) {
			commands.add(new Tile(CMD_W, 16, Component.empty(), b -> getContainer().setUseArmoury(!getContainer().useArmoury))
					.text(() -> Component.translatable(getContainer().useArmoury ? "guistrings.npc.inv.armoury_on" : "guistrings.npc.inv.armoury_off"))
					.selected(() -> getContainer().useArmoury)
					.greyed(this::notYours)
					.strip(() -> StripText.of(getContainer().useArmoury ? "guistrings.npc.inv.s.armoury_on" : "guistrings.npc.inv.s.armoury_off", "guistrings.npc.inv.s.armoury2")));
		}
		int y = 24;
		for (Tile tile : commands) {
			addVanillaWidget(tile, CMD_X, y);
			if (tile == repack && creative != null) {
				addVanillaWidget(creative, CREATIVE_X, y);
			}
			if (tile == setHome) {
				resetHome = new Tile(14, 16, Component.literal("✘"), b -> getContainer().clearHome())
						.greyed(() -> notYours() != null ? notYours() : getContainer().homeIsDefault ? Component.translatable("guistrings.npc.inv.s.reset_home_off") : null)
						.strip(() -> StripText.of("guistrings.npc.inv.s.reset_home", "guistrings.npc.inv.s.reset_home2"));
				addVanillaWidget(resetHome, 234, y);
			}
			y += 20;
		}
	}

	@Override
	public void setupElements() {
		nameInput.setText((npc().hasCustomName() ? npc().getCustomName().getString() : ""));
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTicks) {
		//what shows depends on what the server sent since the screen opened
		boolean leveled = getContainer().level >= 0;
		if (promote != null) {
			promote.visible = leveled;
		}
		if (unassign != null) {
			unassign.visible = getContainer().worksAt != null;
		}
		if (getContainer().refusedKey != null) {
			flashRefusal(Component.translatable(getContainer().refusedKey, getContainer().refusedArgs));
			getContainer().refusedKey = null;
		}
		super.render(graphics, mouseX, mouseY, partialTicks);
	}

	/* the Promote tile: "Promote", "Promote · 5 lv" or "Promote · free" (creative), as the server quoted the cost */
	private Component promoteLabel() {
		ContainerNpcInventory c = getContainer();
		if (c.promotionOffered && c.promoteCreative) {
			return Component.translatable("guistrings.npc.promote_creative");
		}
		if (!c.isOwner || c.promoteFree || c.promoteLevels <= 0) {
			return Component.translatable("guistrings.npc.promote");
		}
		return Component.translatable("guistrings.npc.promote_cost", c.promoteLevels);
	}

	/* a control only its owner or team may use, on a screen a creative stranger opened to promote */
	@Nullable
	private Component notYours() {
		return getContainer().mayCommand ? null : Component.translatable("guistrings.npc.inv.s.not_yours");
	}

	/* checks (showcase): the Promote tile, or null when this NPC has none */
	@Nullable
	public Tile promoteTileForChecks() {
		return promote;
	}

	private StripText promoteStrip() {
		ContainerNpcInventory c = getContainer();
		Component kept = Component.translatable("guistrings.npc.inv.s.promote2", c.levelsKept);
		if (c.promoteCreative) {
			return StripText.of(Component.translatable("guistrings.npc.inv.s.promote_creative", c.tier + 1), kept);
		}
		if (c.promoteFree) {
			return StripText.of(Component.translatable("guistrings.npc.inv.s.promote", c.tier + 1), kept);
		}
		if (c.promoteItems.isEmpty()) {
			return StripText.of(Component.translatable("guistrings.npc.inv.s.promote_pay_xp", c.tier + 1, c.promoteLevels), kept);
		}
		return StripText.of(Component.translatable("guistrings.npc.inv.s.promote_pay", c.promoteLevels, ContainerNpcInventory.itemList(c.promoteItems)),
				Component.translatable(c.promoteFromWarehouse ? "guistrings.npc.inv.s.promote_from_both" : "guistrings.npc.inv.s.promote_from_inv"));
	}

	@Nullable
	private Component promoteGreyedLine2() {
		ContainerNpcInventory c = getContainer();
		if (!c.promotionOffered) {
			return null;
		}
		return switch (c.promoteRefusal) {
			case "XP" -> Component.translatable("guistrings.npc.inv.s.promote_xp2");
			case "ITEMS" -> Component.translatable(c.promoteFromWarehouse ? "guistrings.npc.inv.s.promote_items2" : "guistrings.npc.inv.s.promote_items2_inv");
			default -> null;
		};
	}

	@Nullable
	private Component promoteGreyedReason() {
		ContainerNpcInventory c = getContainer();
		if (c.promotionOffered) {
			//offered, but the cost can't be paid now (XP before items)
			if ("XP".equals(c.promoteRefusal)) {
				return Component.translatable("guistrings.npc.inv.s.promote_xp", c.promoteLevels, c.promotePlayerLevels);
			}
			if ("ITEMS".equals(c.promoteRefusal)) {
				return Component.translatable("guistrings.npc.inv.s.promote_items", ContainerNpcInventory.itemList(c.promoteMissing));
			}
			return null;
		}
		//a creative player may promote any NPC: after a free promotion the level is the reason, not ownership
		if (!c.isOwner && !c.promoteCreative) {
			return Component.translatable("guistrings.npc.inv.s.promote_owner");
		}
		if (c.tier >= NpcTiers.MAX_PROMOTION_TIER) {
			return Component.translatable("guistrings.npc.inv.s.promote_max", c.tier);
		}
		return Component.translatable("guistrings.npc.inv.s.promote_level", Math.max(c.promoteAt, 0), c.level);
	}

	/* the fixed drawing: title, rules, headings, the level and work lines, the empty-slot pictures */
	private void paint(GuiGraphics graphics, int left, int top, int mouseX, int mouseY) {
		ContainerNpcInventory c = getContainer();
		//job title: the subtype's name, read every frame (it follows the tool or weapon)
		Kit.title(graphics, jobTitle(), left + 108, top + 7, 96, Theme.Colour.KIT_TITLE.get(), false);
		Kit.rule(graphics, left + 4, top + 20, 248);
		paintEmptySlots(graphics, left, top);
		if (c.level >= 0) {
			Kit.heading(graphics, Component.translatable("guistrings.npc.inv.level_heading", c.tier), left + INFO_X, top + 24, INFO_W);
			graphics.drawString(font, Kit.bold(Component.translatable("guistrings.npc.inv.level_line", c.level, c.maxLevel)), left + INFO_X, top + 36, Theme.Colour.KIT_TXT.get(), Kit.dark());
			if (c.banked > 0) {
				Kit.textRight(graphics, Component.translatable("guistrings.npc.inv.earlier", c.banked), left + INFO_X + INFO_W, top + 36, Theme.Colour.KIT_SEC.get(), false);
			}
			int needed = c.experienceNeeded;
			float progress = needed <= 0 ? 1F : Math.min(1F, c.experience / (float) needed);
			graphics.fill(left + INFO_X, top + 48, left + INFO_X + INFO_W, top + 52, Theme.Colour.KIT_RULE.get());
			graphics.fill(left + INFO_X, top + 48, left + INFO_X + Math.round(INFO_W * progress), top + 52, Theme.Colour.GOOD.get());
			Component exp = needed < 0 ? Component.translatable("guistrings.npc.inv.exp_cap", c.tier) : Component.translatable("guistrings.npc.inv.exp", c.experience, needed);
			Kit.text(graphics, exp, left + INFO_X, top + 55, INFO_W, Theme.Colour.KIT_HINT.get(), false);
		}
		if (npc() instanceof NpcWorker) {
			Kit.heading(graphics, Component.translatable("guistrings.npc.inv.section_work"), left + INFO_X, top + 86, INFO_W);
			if (c.worksAt == null && handType() == WorkType.NONE) {
				//a crafted worker starts with empty hands and does nothing until it holds a tool
				Kit.text(graphics, Component.translatable("guistrings.npc.inv.no_tool"), left + INFO_X, top + 102, INFO_W, Theme.Colour.KIT_REFUSE.get(), false);
			} else if (c.worksAt == null) {
				Kit.text(graphics, Component.translatable("guistrings.npc.inv.no_worksite"), left + INFO_X, top + 102, INFO_W, Theme.Colour.KIT_HINT.get(), false);
			} else {
				ItemStack icon = worksiteIcon();
				boolean far = icon.isEmpty();
				Kit.icon(graphics, far ? new ItemStack(AWNPCItems.WORK_ORDER.get()) : icon, left + INFO_X, top + 98, far);
				Component name = far ? farName() : Component.translatable(c.worksAtNameKey);
				Kit.text(graphics, name, left + 72, top + 102, 68, far ? Theme.Colour.KIT_HINT.get() : Theme.Colour.KIT_BODY.get(), false);
			}
		} else if (c.isArcher) {
			Kit.heading(graphics, Component.translatable("guistrings.npc.inv.section_combat"), left + INFO_X, top + 86, INFO_W);
			if (c.quiver >= 0) {
				//the arrows: the quiver, else the off hand's arrows, else "0 / cap" when an armoury serves it, else "free"
				Component count = arrowCount();
				Component shown = Component.literal(Kit.cut(count, ARROWS_ROOM));
				Kit.textRight(graphics, shown, left + INFO_X + INFO_W, top + 86, arrowCase() == ArrowCase.OUT ? Theme.Colour.KIT_REFUSE.get() : Theme.Colour.KIT_SEC.get(), false);
			}
		}
	}

	/* room for the arrow counter right of the Combat heading */
	private static final int ARROWS_ROOM = 62;

	private enum ArrowCase {QUIVER, HAND, OUT, FREE}

	private ArrowCase arrowCase() {
		ContainerNpcInventory c = getContainer();
		if (c.quiver > 0) {
			return ArrowCase.QUIVER;
		}
		if (ArcherAmmo.isArrow(npc().getOffhandItem())) {
			return ArrowCase.HAND;
		}
		return c.useArmoury && c.armouryAt != null ? ArrowCase.OUT : ArrowCase.FREE;
	}

	private Component arrowCount() {
		ContainerNpcInventory c = getContainer();
		return switch (arrowCase()) {
			case QUIVER, OUT -> Component.translatable("guistrings.npc.inv.quiver", c.quiver, c.quiverCap);
			case HAND -> Component.literal(String.valueOf(npc().getOffhandItem().getCount()));
			case FREE -> Component.translatable("guistrings.npc.inv.arrows_free");
		};
	}

	private StripText arrowStrip() {
		ContainerNpcInventory c = getContainer();
		return switch (arrowCase()) {
			case QUIVER -> StripText.of(Component.translatable("guistrings.npc.inv.s.quiver", c.quiver, c.quiverCap), Component.translatable("guistrings.npc.inv.s.quiver2"));
			case HAND -> StripText.of(Component.translatable("guistrings.npc.inv.s.hand_arrows", npc().getOffhandItem().getCount()), Component.translatable("guistrings.npc.inv.s.hand_arrows2"));
			case OUT -> StripText.refused(Component.translatable("guistrings.npc.inv.s.arrows_out"), Component.translatable("guistrings.npc.inv.s.free"));
			case FREE -> StripText.of(Component.translatable("guistrings.npc.inv.s.free"), Component.translatable("guistrings.npc.inv.s.free2"));
		};
	}

	/* the recruit's name ("Knight"), the subtype's ("Farmer") or the type's ("Worker"): the panel title and the narrator's */
	private Component jobTitle() {
		return Component.translatable(npc().getJobNameKey());
	}

	@Override
	public Component getTitle() {
		return jobTitle();
	}

	private Component farName() {
		String key = getContainer().worksAtNameKey;
		return "guistrings.npc.works_at_other_dimension".equals(key) ? Component.translatable(key) : Component.translatable("guistrings.npc.inv.far_away");
	}

	private ItemStack worksiteIcon() {
		String id = getContainer().worksAtBlock;
		ResourceLocation key = id.isEmpty() ? null : ResourceLocation.tryParse(id);
		return key == null ? ItemStack.EMPTY : new ItemStack(BuiltInRegistries.BLOCK.get(key).asItem());
	}

	/* greyed pictures in the empty equipment and order slots (container slots 0 to 7) */
	private void paintEmptySlots(GuiGraphics graphics, int left, int top) {
		for (int i = 0; i < 8 && i < getContainer().slots.size(); i++) {
			Slot slot = getContainer().slots.get(i);
			if (!slot.hasItem()) {
				Kit.icon(graphics, ghost(i), left + slot.x, top + slot.y, true);
			}
		}
	}

	private ItemStack ghost(int slot) {
		boolean combat = npc() instanceof NpcCombat;
		return switch (slot) {
			case 0 -> new ItemStack(combat ? Items.IRON_SWORD : Items.IRON_PICKAXE);
			case 1 -> new ItemStack(AWNPCItems.WOODEN_SHIELD.get());
			case 2 -> new ItemStack(Items.IRON_BOOTS);
			case 3 -> new ItemStack(Items.IRON_LEGGINGS);
			case 4 -> new ItemStack(Items.IRON_CHESTPLATE);
			case 5 -> new ItemStack(Items.IRON_HELMET);
			case 6 -> new ItemStack(npc() instanceof NpcWorker ? AWNPCItems.WORK_ORDER.get() : combat ? AWNPCItems.COMBAT_ORDER.get()
					: npc() instanceof NpcCourier ? AWNPCItems.ROUTING_ORDER.get() : AWNPCItems.WORK_ORDER.get());
			default -> new ItemStack(AWNPCItems.UPKEEP_ORDER.get());
		};
	}

	private StripText idleStrip() {
		BlockPos home = getContainer().home;
		Component where = home == null ? Component.translatable("guistrings.npc.inv.idle_nohome")
				: Component.translatable("guistrings.npc.inv.idle_home", home.getX() + " " + home.getY() + " " + home.getZ());
		//the server's view of the ability (its config, not this client's)
		Component line2 = net.shadowmage.ancientwarfare.npc.recruit.RecruitAbilities.screenLine(getContainer().abilityId, getContainer().abilityTicks, getContainer().abilityOff);
		return StripText.of(Component.translatable("guistrings.npc.inv.idle", net.shadowmage.ancientwarfare.npc.entity.NpcBase.shownHealth(npc().getHealth()), net.shadowmage.ancientwarfare.npc.entity.NpcBase.shownHealth(npc().getMaxHealth()), where),
				line2 != null ? line2 : Component.translatable("guistrings.npc.inv.idle_help"));
	}

	@Nullable
	@Override
	protected StripText slotStrip(Slot slot) {
		int index = getContainer().slots.indexOf(slot);
		if (index < 0 || index >= 8) {
			return null;
		}
		boolean combat = npc() instanceof NpcCombat;
		String key = switch (index) {
			case 0 -> combat ? "guistrings.npc.inv.s.weapon" : "guistrings.npc.inv.s.tool";
			case 1 -> combat ? "guistrings.npc.inv.s.shield" : "guistrings.npc.inv.s.offhand";
			case 2 -> "guistrings.npc.inv.s.boots";
			case 3 -> "guistrings.npc.inv.s.legs";
			case 4 -> "guistrings.npc.inv.s.chest";
			case 5 -> "guistrings.npc.inv.s.helmet";
			case 6 -> npc() instanceof NpcWorker ? "guistrings.npc.inv.s.work_order" : combat ? "guistrings.npc.inv.s.combat_order"
					: npc() instanceof NpcCourier ? "guistrings.npc.inv.s.routing_order" : "guistrings.npc.inv.s.order";
			default -> "guistrings.npc.inv.s.upkeep";
		};
		if (index == 1 && getContainer().isArcher && getContainer().quiver >= 0) {
			//an owned archer's off hand holds arrows, never a shield
			return StripText.of("guistrings.npc.inv.s.offhand_arrows", "guistrings.npc.inv.s.offhand_arrows2");
		}
		if (index == 0 && combat && npc().getNpcClass().isEmpty()) {
			//legacy: the hand decides
			Component line2 = armouryLine2(false);
			return StripText.of(Component.translatable("guistrings.npc.inv.s.weapon"), line2 != null ? line2 : Component.translatable("guistrings.npc.inv.s.hand_legacy2"));
		}
		if (index == 0 && (combat || npc() instanceof NpcWorker) && !npc().getNpcClass().isEmpty()) {
			//classed: the hand takes its class's gear only
			String npcClass = npc().getNpcClass();
			String gear = NpcClasses.gearKey(npcClass);
			Component line2 = armouryLine2(true);
			return StripText.of(Component.translatable("guistrings.npc.inv.s.hand_class", Component.translatable(NpcClasses.nameKey(npc().getNpcType(), npcClass)),
					gear == null ? Component.empty() : Component.translatable(gear)), line2 != null ? line2 : Component.translatable("guistrings.npc.inv.s.hand_class2"));
		}
		if (index == 0 && npc() instanceof NpcWorker && slot.getItem().isEmpty()) {
			return StripText.of("guistrings.npc.inv.s.tools", "guistrings.npc.inv.s.tools2"); //which tool does which work
		}
		return StripText.of(key, "guistrings.npc.inv.s.slot2");
	}

	/*
	 * The main-hand slot's line 2 from the armoury: Use armoury off, gear by hand; served by an armoury, where it refills;
	 * a classed NPC with none in range, says so. null: the class line stays (a legacy NPC no armoury serves).
	 */
	@Nullable
	private Component armouryLine2(boolean classed) {
		if (!(npc() instanceof NpcPlayerOwned)) {
			return null;
		}
		ContainerNpcInventory c = getContainer();
		if (!c.useArmoury) {
			return Component.translatable("guistrings.npc.inv.s.hand_own2");
		}
		if (c.armouryAt != null) {
			return Component.translatable("guistrings.npc.inv.s.hand_armoury2", c.armouryAt.getX() + " " + c.armouryAt.getY() + " " + c.armouryAt.getZ());
		}
		return classed ? Component.translatable("guistrings.npc.inv.s.hand_noarmoury2") : null;
	}

	/* the job the worker's main hand gives it now (read every frame: it follows the hand) */
	private WorkType handType() {
		return NpcWorker.workTypeOf(npc().getMainHandItem());
	}

	@Nullable
	@Override
	protected StripText elementStrip(int mouseX, int mouseY) {
		int x = mouseX - leftPos;
		int y = mouseY - topPos;
		ContainerNpcInventory c = getContainer();
		if (in(x, y, 8, 4, 96, 14)) {
			return StripText.of("guistrings.npc.inv.s.name", "guistrings.npc.inv.s.name2");
		}
		if (c.level >= 0 && in(x, y, INFO_X, 36, INFO_W, 9)) {
			return StripText.of(Component.translatable("guistrings.npc.inv.s.level", c.level, c.maxLevel, c.tier),
					c.banked > 0 ? Component.translatable("guistrings.npc.inv.s.level_earlier", c.banked) : null);
		}
		if (c.level >= 0 && in(x, y, INFO_X, 46, INFO_W, 18)) {
			return StripText.of(c.experienceNeeded < 0 ? Component.translatable("guistrings.npc.inv.s.exp_max", c.experience)
					: Component.translatable("guistrings.npc.experience_bar", c.experience, c.experienceNeeded), null);
		}
		if (c.isArcher && c.quiver >= 0 && in(x, y, INFO_X + INFO_W - ARROWS_ROOM, 84, ARROWS_ROOM, 12)) {
			return arrowStrip();
		}
		if (npc() instanceof NpcWorker && in(x, y, INFO_X, 98, 92, 16)) {
			BlockPos pos = c.worksAt;
			if (pos == null && handType() == WorkType.NONE) {
				return StripText.of(Component.translatable("guistrings.npc.inv.s.tools"), Component.translatable("guistrings.npc.inv.s.tools2"));
			}
			WorkType needed = c.worksAtType;
			if (pos != null && needed != null && NpcWorker.toolKey(needed) != null && handType() != needed && !worksiteIcon().isEmpty()) {
				//its site needs another tool than the one in its hand (or the hand is empty)
				return StripText.refused(Component.translatable("guistrings.npc.inv.s.site_tool", Component.translatable(c.worksAtNameKey), Component.translatable(NpcWorker.toolKey(needed))),
						Component.translatable(needed == WorkType.FARMING || needed == WorkType.FORESTRY ? "guistrings.npc.inv.s.tools" : "guistrings.npc.inv.s.tools2"));
			}
			if (pos == null) {
				return StripText.of(Component.translatable("guistrings.npc.inv.s.no_worksite"), null);
			}
			String at = pos.getX() + " " + pos.getY() + " " + pos.getZ();
			return worksiteIcon().isEmpty() ? StripText.of(Component.translatable("guistrings.npc.inv.s.works_far", at), null)
					: StripText.of(Component.translatable("guistrings.npc.inv.s.works_at", Component.translatable(c.worksAtNameKey), at),
					Component.translatable("guistrings.npc.inv.s.works_at2"));
		}
		return null;
	}

	private static boolean in(int x, int y, int rx, int ry, int rw, int rh) {
		return x >= rx && x < rx + rw && y >= ry && y < ry + rh;
	}

	@Override
	protected boolean onGuiCloseRequested() {
		getContainer().sendChangesToServer();
		getContainer().setName();
		return super.onGuiCloseRequested();
	}
}
