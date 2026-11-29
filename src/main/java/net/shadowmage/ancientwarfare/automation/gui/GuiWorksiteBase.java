package net.shadowmage.ancientwarfare.automation.gui;

import net.shadowmage.ancientwarfare.automation.container.ContainerWorksiteBase;
import net.shadowmage.ancientwarfare.automation.tile.worksite.TileWorksiteBoundedInventory;
import net.shadowmage.ancientwarfare.core.block.BlockRotationHandler.RelativeSide;
import net.shadowmage.ancientwarfare.core.container.ContainerBase;
import net.shadowmage.ancientwarfare.core.gui.GuiContainerBase;
import net.shadowmage.ancientwarfare.core.gui.elements.Button;
import net.shadowmage.ancientwarfare.core.gui.elements.Label;
import net.shadowmage.ancientwarfare.core.network.NetworkHandler;

public abstract class GuiWorksiteBase extends GuiContainerBase<ContainerWorksiteBase<TileWorksiteBoundedInventory>> {

	public GuiWorksiteBase(ContainerBase par1Container) {
		super(par1Container, 178, 240);
		this.imageHeight = getContainer().guiHeight + 12 + STATUS_ROW;
		if (tabs()) {
			this.imageWidth = WorksiteTabs.W;
			this.imageHeight = WorksiteTabs.H;
		}
	}

	/* the relaid screens with icon tabs (WorksiteTabs); only the crop farm for now */
	protected boolean tabs() {
		return WorksiteTabs.enabled(getContainer().tileEntity);
	}

	@Override
	protected net.shadowmage.ancientwarfare.core.gui.theme.Theme.Set themeSet() {
		return tabs() ? net.shadowmage.ancientwarfare.core.gui.theme.Theme.relaid() : super.themeSet();
	}

	protected net.shadowmage.ancientwarfare.core.gui.kit.Tile[] tabTiles;

	/* the tab row (the worksite's own tab selected) and the strip, whose idle text is the worksite's status */
	protected void addTabs() {
		tabTiles = WorksiteTabs.create(player, getContainer().tileEntity, WorksiteTabs.Tab.FARM, () -> {}, () -> getContainer().workerCount);
		for (int i = 0; i < tabTiles.length; i++) {
			addVanillaWidget(tabTiles[i], WorksiteTabs.tabX(i, tabTiles.length), 4);
		}
		statusStrip = new net.shadowmage.ancientwarfare.core.gui.kit.StatusStrip(1, WorksiteTabs.STRIP_Y, imageWidth - 2).idle(this::statusStrip).tooltip(this::statusTooltip);
	}

	/* the tabbed screen: the tabs, the strip, and the body drawn from outputHeading() and sections() */
	protected void initTabbed() {
		addGuiElement(new net.shadowmage.ancientwarfare.core.gui.kit.Painter(this::paintTabbed));
		addTabs();
	}

	/*
	 * a group of the worksite's slots under the Output grid, with its heading (headingX, headingW), the picture in its
	 * empty slots (or EMPTY) and its strip text
	 */
	protected record Section(net.neoforged.neoforge.items.IItemHandler handler, int headingX, int headingW, net.minecraft.network.chat.Component heading,
			net.minecraft.world.item.ItemStack[] ghosts, net.shadowmage.ancientwarfare.core.gui.kit.StripText strip) {}

	/* the groups under the Output grid (the crop farm: Seeds, Bone meal); none by default */
	protected java.util.List<Section> sections() {
		return java.util.List.of();
	}

	/* the Output grid's heading (the same on every tabbed worksite) */
	protected net.minecraft.network.chat.Component outputHeading() {
		return net.minecraft.network.chat.Component.translatable("guistrings.automation.cf.output");
	}

	protected net.shadowmage.ancientwarfare.core.gui.kit.StripText outputStrip() {
		return net.shadowmage.ancientwarfare.core.gui.kit.StripText.of("guistrings.automation.cf.s.output", "guistrings.automation.cf.s.output2");
	}

	/* a line under Output where a worksite has no row 2 (the fish farm); null for none */
	@javax.annotation.Nullable
	protected net.minecraft.network.chat.Component row2Hint() {
		return null;
	}

	/* the status line for NO_PLANTABLES (each farm names what it lacks) */
	protected String noPlantablesKey() {
		return "guistrings.automation.st.no_plantables";
	}

	/* a row-2 section from its keys: heading key, the ghost pictures per slot (EMPTY for none), strip keys */
	protected Section section(net.neoforged.neoforge.items.IItemHandler handler, int headingX, int headingW, String headingKey, String strip1, String strip2,
			net.minecraft.world.item.ItemStack... ghosts) {
		return new Section(handler, headingX, headingW, net.minecraft.network.chat.Component.translatable(headingKey), ghosts,
				net.shadowmage.ancientwarfare.core.gui.kit.StripText.of(strip1, strip2));
	}

	protected void paintTabbed(net.minecraft.client.gui.GuiGraphics graphics, int left, int top, int mouseX, int mouseY) {
		WorksiteTabs.paintHeader(graphics, left, top, getTitle(), tabTiles[0], tabTiles.length);
		net.shadowmage.ancientwarfare.core.gui.kit.Kit.heading(graphics, outputHeading(), left + 8, top + 30, 176);
		java.util.List<Section> sections = sections();
		for (Section section : sections) {
			net.shadowmage.ancientwarfare.core.gui.kit.Kit.heading(graphics, section.heading(), left + section.headingX(), top + 100, section.headingW());
		}
		net.shadowmage.ancientwarfare.core.gui.kit.Kit.rule(graphics, left + 4, top + 134, 184);
		for (net.minecraft.world.inventory.Slot slot : getContainer().slots) {
			if (slot.hasItem() || !(slot instanceof net.neoforged.neoforge.items.SlotItemHandler s)) {
				continue;
			}
			for (Section section : sections) {
				net.minecraft.world.item.ItemStack[] ghosts = section.ghosts();
				if (s.getItemHandler() == section.handler() && ghosts.length > 0) {
					net.minecraft.world.item.ItemStack ghost = ghosts[Math.min(s.getSlotIndex(), ghosts.length - 1)];
					if (!ghost.isEmpty()) {
						net.shadowmage.ancientwarfare.core.gui.kit.Kit.icon(graphics, ghost, left + slot.x, top + slot.y, true);
					}
				}
			}
		}
		net.minecraft.network.chat.Component hint = row2Hint();
		if (hint != null) {
			net.shadowmage.ancientwarfare.core.gui.kit.Kit.text(graphics, hint, left + 8, top + 104, 176, net.shadowmage.ancientwarfare.core.gui.theme.Theme.Colour.KIT_HINT.get(), false);
		}
	}

	@javax.annotation.Nullable
	@Override
	protected net.shadowmage.ancientwarfare.core.gui.kit.StripText slotStrip(net.minecraft.world.inventory.Slot slot) {
		if (!tabs() || !(slot instanceof net.neoforged.neoforge.items.SlotItemHandler s)) {
			return null;
		}
		if (s.getItemHandler() == getContainer().tileEntity.mainInventory) {
			return outputStrip();
		}
		for (Section section : sections()) {
			if (s.getItemHandler() == section.handler()) {
				return section.strip();
			}
		}
		return null;
	}

	@Override
	public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
		if (tabTiles != null && WorksiteTabs.key(keyCode, modifiers, getContainer().tileEntity, tabTiles, WorksiteTabs.Tab.FARM)) {
			return true;
		}
		return super.keyPressed(keyCode, scanCode, modifiers);
	}

	/* the status as the strip's idle text: plain when fine, in REFUSE when it is a problem */
	protected net.shadowmage.ancientwarfare.core.gui.kit.StripText statusStrip() {
		net.shadowmage.ancientwarfare.automation.tile.worksite.WorksiteStatus status = getContainer().status;
		net.minecraft.network.chat.Component help = net.minecraft.network.chat.Component.translatable("guistrings.automation.cf.idle_help");
		if (status == net.shadowmage.ancientwarfare.automation.tile.worksite.WorksiteStatus.NONE) {
			return net.shadowmage.ancientwarfare.core.gui.kit.StripText.of(null, help);
		}
		String key = switch (status) {
			case WORKING -> "working";
			case NOTHING_TO_DO -> "nothing_to_do";
			case REDSTONE -> "redstone";
			case NO_POWER -> "no_power";
			case REFUSED -> "refused";
			case NO_PLANTABLES -> noPlantablesKey().substring("guistrings.automation.st.".length());
			case OUTPUT_FULL -> "output_full";
			case RESTING_AFTER_ERROR -> "resting";
			case SKIPPING_FOREIGN -> "skipping";
			case NO_WATER -> "no_water";
			case FINISHED -> "finished";
			case NO_TOOL -> "no_tool";
			default -> null;
		};
		net.minecraft.network.chat.Component line;
		net.shadowmage.ancientwarfare.automation.tile.worksite.ForeignBlockGuard.Notice notice = getContainer().notice;
		if (key == null) {
			line = net.minecraft.network.chat.Component.translatable(status.getTranslationKey());
		} else if (status == net.shadowmage.ancientwarfare.automation.tile.worksite.WorksiteStatus.SKIPPING_FOREIGN && notice != null) {
			//the notice line already reads "skipping <name> (<mod>)": capitalised, not wrapped in "Skipping %s" again
			String text = SkipNoticeText.line(notice);
			line = net.minecraft.network.chat.Component.literal(text.isEmpty() ? text : Character.toUpperCase(text.charAt(0)) + text.substring(1));
		} else if (status == net.shadowmage.ancientwarfare.automation.tile.worksite.WorksiteStatus.NO_TOOL) {
			//"Tool needed: hoe": the word from this block's own work type (a fixed value per worksite, known on the client)
			String tool = net.shadowmage.ancientwarfare.npc.entity.NpcWorker.toolKey(getContainer().tileEntity.getWorkType());
			line = net.minecraft.network.chat.Component.translatable("guistrings.automation.st.no_tool",
					tool == null ? net.minecraft.network.chat.Component.literal("?") : net.minecraft.network.chat.Component.translatable(tool));
		} else {
			line = net.minecraft.network.chat.Component.translatable("guistrings.automation.st." + key);
		}
		//orange by an explicit list: NO_WATER is a problem too (the fish farm stands still)
		boolean problem = switch (status) {
			case NO_POWER, REFUSED, NO_PLANTABLES, OUTPUT_FULL, SKIPPING_FOREIGN, RESTING_AFTER_ERROR, NO_WATER, NO_TOOL, WORKER_CANT_REACH -> true;
			default -> false;
		};
		String helpKey = key == null ? null : switch (key) {
			case "no_power", "refused", "output_full", "resting", "skipping", "no_water", "finished", "no_tool" -> "guistrings.automation.st.help." + key;
			default -> null;
		};
		return new net.shadowmage.ancientwarfare.core.gui.kit.StripText(line, helpKey != null ? net.minecraft.network.chat.Component.translatable(helpKey) : help, problem);
	}

	/* the long explanations of today's status tooltips: a tooltip on the strip itself */
	@javax.annotation.Nullable
	protected java.util.List<net.minecraft.network.chat.Component> statusTooltip() {
		java.util.List<net.minecraft.network.chat.Component> lines = new java.util.ArrayList<>();
		net.shadowmage.ancientwarfare.automation.tile.worksite.WorksiteStatus status = getContainer().status;
		net.shadowmage.ancientwarfare.automation.tile.worksite.ForeignBlockGuard.Notice notice = getContainer().notice;
		if (status == net.shadowmage.ancientwarfare.automation.tile.worksite.WorksiteStatus.SKIPPING_FOREIGN && notice != null) {
			lines.add(net.minecraft.network.chat.Component.literal(SkipNoticeText.tooltip(notice)));
		} else if (status.getTooltipKey() != null) {
			String plantables = net.minecraft.client.resources.language.I18n.get(getContainer().tileEntity.getInventoryNameKey(RelativeSide.FRONT));
			for (String part : net.minecraft.client.resources.language.I18n.get(status.getTooltipKey(), plantables).split("\\\\n")) {
				lines.add(net.minecraft.network.chat.Component.literal(part));
			}
		}
		if (notice != null && status != net.shadowmage.ancientwarfare.automation.tile.worksite.WorksiteStatus.SKIPPING_FOREIGN
				&& status != net.shadowmage.ancientwarfare.automation.tile.worksite.WorksiteStatus.RESTING_AFTER_ERROR) {
			lines.add(net.minecraft.network.chat.Component.translatable("guistrings.automation.status.skipping_foreign.also", SkipNoticeText.line(notice)));
		}
		return lines.isEmpty() ? null : lines;
	}

	/* one row between the player inventory and the buttons for the status line */
	private static final int STATUS_ROW = 12;
	@javax.annotation.Nullable
	private Label statusLabel;

	/* "Status: ..." from the server (ContainerWorksiteBase.status); called from setupElements */
	protected void updateStatusLine() {
		if (statusLabel != null) {
			removeGuiElement(statusLabel);
			statusLabel = null;
		}
		net.shadowmage.ancientwarfare.automation.tile.worksite.WorksiteStatus status = getContainer().status;
		if (status == net.shadowmage.ancientwarfare.automation.tile.worksite.WorksiteStatus.NONE) {
			return;
		}
		net.shadowmage.ancientwarfare.automation.tile.worksite.ForeignBlockGuard.Notice notice = getContainer().notice;
		String tool = net.shadowmage.ancientwarfare.npc.entity.NpcWorker.toolKey(getContainer().tileEntity.getWorkType());
		String value = status == net.shadowmage.ancientwarfare.automation.tile.worksite.WorksiteStatus.SKIPPING_FOREIGN && notice != null ? SkipNoticeText.line(notice)
				: status == net.shadowmage.ancientwarfare.automation.tile.worksite.WorksiteStatus.NO_TOOL ? net.minecraft.client.resources.language.I18n.get(status.getTranslationKey(), tool == null ? "?" : net.minecraft.client.resources.language.I18n.get(tool))
				: net.minecraft.client.resources.language.I18n.get(status.getTranslationKey());
		String text = SkipNoticeText.fit(net.minecraft.client.resources.language.I18n.get("guistrings.automation.status", value), imageWidth - 16);
		statusLabel = Label.literal(8, imageHeight - 8 - 12 - STATUS_ROW + 2, text);
		java.util.List<String> tip = new java.util.ArrayList<>();
		if (status == net.shadowmage.ancientwarfare.automation.tile.worksite.WorksiteStatus.SKIPPING_FOREIGN && notice != null) {
			tip.add(SkipNoticeText.tooltip(notice));
		} else {
			if (status.getTooltipKey() != null) {
				String plantables = net.minecraft.client.resources.language.I18n.get(getContainer().tileEntity.getInventoryNameKey(RelativeSide.FRONT));
				tip.add(net.minecraft.client.resources.language.I18n.get(status.getTooltipKey(), plantables));
			}
			//a more important status outranks the skip notice, which moves to the tooltip
			if (notice != null && status != net.shadowmage.ancientwarfare.automation.tile.worksite.WorksiteStatus.RESTING_AFTER_ERROR) {
				tip.add(net.minecraft.client.resources.language.I18n.get("guistrings.automation.status.skipping_foreign.also", SkipNoticeText.line(notice)));
				tip.add(SkipNoticeText.tooltip(notice));
			}
		}
		if (!tip.isEmpty()) {
			statusLabel.addTooltip(String.join("\\n", tip));
		}
		addGuiElement(statusLabel);
	}

	protected void addLabels() {
		Label label;
		//the Workers tab, top right
		Button workers = new Button(118, 4, 50, 11, "guistrings.automation.workers") {
			@Override
			protected void onPressed() {
				NetworkHandler.INSTANCE.openGui(player, NetworkHandler.GUI_WORKSITE_WORKERS, getContainer().tileEntity.getBlockPos());
			}
		};
		addGuiElement(workers);
		//the inventories carry the same plain names here and on the Sides screen
		TileWorksiteBoundedInventory tile = getContainer().tileEntity;
		if (getContainer().topLabel > 0) {
			label = new Label(8, getContainer().topLabel, tile.getInventoryNameKey(RelativeSide.TOP));
			addGuiElement(label);
		}
		if (getContainer().frontLabel > 0) {
			label = new Label(8, getContainer().frontLabel, tile.getInventoryNameKey(RelativeSide.FRONT));
			addGuiElement(label);
		}
		if (getContainer().bottomLabel > 0) {
			label = new Label(8, getContainer().bottomLabel, tile.getInventoryNameKey(RelativeSide.BOTTOM));
			addGuiElement(label);
		}
		if (getContainer().rearLabel > 0) {
			label = new Label(8, getContainer().rearLabel, "guistrings.inventory.rear");
			addGuiElement(label);
		}
		if (getContainer().leftLabel > 0) {
			label = new Label(8, getContainer().leftLabel, "guistrings.inventory.left");
			addGuiElement(label);
		}
		if (getContainer().rightLabel > 0) {
			label = new Label(8, getContainer().rightLabel, "guistrings.inventory.right");
			addGuiElement(label);
		}
		if (getContainer().playerLabel > 0) {
			label = new Label(8, getContainer().playerLabel, "guistrings.inventory.player");
			addGuiElement(label);
		}
	}

	protected void addSideSelectButton() {
		Button button = new Button(8, imageHeight - 8 - 12, 50, 12, "guistrings.inventory.setsides") {
			@Override
			protected void onPressed() {
				NetworkHandler.INSTANCE.openGui(player, NetworkHandler.GUI_WORKSITE_INVENTORY_SIDE_ADJUST, getContainer().tileEntity.getBlockPos());
			}
		};
		addGuiElement(button);
	}

	protected void addBoundsAdjustButton() {
		Button button = new Button(58, imageHeight - 8 - 12, 50, 12, "guistrings.automation.adjust_bounds") {
			@Override
			protected void onPressed() {
				NetworkHandler.INSTANCE.openGui(player, NetworkHandler.GUI_WORKSITE_BOUNDS, getContainer().tileEntity.getBlockPos());
			}
		};
		addGuiElement(button);
	}

	protected void addAltControlsButton() {
		Button button = new Button(108, imageHeight - 8 - 12, 50, 12, "guistrings.automation.alt_controls") {
			@Override
			protected void onPressed() {
				getContainer().tileEntity.openAltGui(player);
			}
		};
		addGuiElement(button);
	}


	/* on a tabbed worksite: the block's name, the panel title and the narrator's */
	@Override
	public net.minecraft.network.chat.Component getTitle() {
		return tabs() ? getContainer().tileEntity.getBlockState().getBlock().getName() : super.getTitle();
	}
}
