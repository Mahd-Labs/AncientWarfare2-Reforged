package net.shadowmage.ancientwarfare.automation.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.fml.ModList;
import net.shadowmage.ancientwarfare.automation.tile.worksite.ForeignBlockGuard;

/*
 * CLIENT ONLY. the worksite Status line while a block, animal or loot roll of another mod is skipped
 * because its code threw. The server sends the registry id; the name and the mod's name are looked up here.
 */
final class SkipNoticeText {
	private SkipNoticeText() {}

	/* "skipping Tomato Vine" */
	static String line(ForeignBlockGuard.Notice notice) {
		return switch (notice.kind()) {
			case BLOCK -> I18n.get("guistrings.automation.status.skipping_foreign.block", counted(notice));
			case ENTITY -> I18n.get("guistrings.automation.status.skipping_foreign.entity", counted(notice));
			case OTHER -> I18n.get("guistrings.automation.status.skipping_foreign.other", name(notice));
		};
	}

	/* "Tomato Vine", or "Tomato Vine +2" when more are skipped (the line is short; the tooltip has the rest) */
	private static String counted(ForeignBlockGuard.Notice notice) {
		return notice.count() > 1 ? I18n.get("guistrings.automation.status.skipping_foreign.more", name(notice), notice.count() - 1) : name(notice);
	}

	/* "Tomato Vine (Farmer's Delight) failed in its own code ..." */
	static String tooltip(ForeignBlockGuard.Notice notice) {
		return I18n.get("guistrings.automation.status.skipping_foreign.tooltip", name(notice), modName(notice.id()), notice.count());
	}

	/* cuts the line to the screen width with "..." */
	static String fit(String text, int width) {
		Font font = Minecraft.getInstance().font;
		if (font.width(text) <= width) {
			return text;
		}
		return font.plainSubstrByWidth(text, width - font.width("...")) + "...";
	}

	private static String name(ForeignBlockGuard.Notice notice) {
		ResourceLocation id = ResourceLocation.tryParse(notice.id());
		if (id == null) {
			return notice.id();
		}
		return switch (notice.kind()) {
			case BLOCK -> BuiltInRegistries.BLOCK.getOptional(id).map(b -> b.getName().getString()).orElse(notice.id());
			case ENTITY -> BuiltInRegistries.ENTITY_TYPE.getOptional(id).map(t -> t.getDescription().getString()).orElse(notice.id());
			case OTHER -> id.getPath().endsWith("fishing") ? I18n.get("guistrings.automation.status.skipping_foreign.fishing") : notice.id();
		};
	}

	private static String modName(String id) {
		ResourceLocation rl = ResourceLocation.tryParse(id);
		if (rl == null) {
			return "?";
		}
		return ModList.get().getModContainerById(rl.getNamespace()).map(c -> c.getModInfo().getDisplayName()).orElse(rl.getNamespace());
	}
}
