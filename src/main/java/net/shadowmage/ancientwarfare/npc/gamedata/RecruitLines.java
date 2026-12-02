package net.shadowmage.ancientwarfare.npc.gamedata;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.shadowmage.ancientwarfare.npc.entity.NpcRecruits;

import java.util.Locale;

/*
 * What the Recruit tab writes, from the server's recruit quote (CapitalRecruit.quote) alone: no client classes, so the
 * server's tests can check every line the screen can show. The screen decides nothing; the server checks again on a click.
 */
public final class RecruitLines {
	private RecruitLines() {}

	/* the Recruit button (panel x, width) and the NPCs line left of it: from x 8 to 2 px before the button */
	public static final int RECRUIT_BUTTON_X = 104, RECRUIT_BUTTON_W = 80;
	public static final int POP_ROOM = RECRUIT_BUTTON_X - 8 - 2;
	/* the button's text room: its width less the tile's padding */
	public static final int BUTTON_TEXT_ROOM = RECRUIT_BUTTON_W - 6;

	/* tabs of the town hall screen: 3 on a normal hall, 4 on a capital, 5 on a capital whose town trains a unit */
	public static int tabCount(boolean capital, String unit) {
		return !capital ? 3 : unit == null || unit.isEmpty() ? 4 : 5;
	}

	/* the refusal in a quote; an unknown or missing name counts as NOT_CAPITAL (the screen then offers nothing) */
	public static RecruitRefusal refusal(CompoundTag quote) {
		try {
			return RecruitRefusal.valueOf(quote.getString("refusal"));
		} catch (IllegalArgumentException e) {
			return RecruitRefusal.NOT_CAPITAL;
		}
	}

	/* the strip line's key for a refusal (READY for NONE); NOT_CAPITAL shares NO_UNIT's text */
	public static String refusalKey(RecruitRefusal refusal) {
		return switch (refusal) {
			case NONE -> "guistrings.recruit.r.ready";
			case NOT_CAPITAL, NO_UNIT -> "guistrings.recruit.r.no_unit";
			default -> "guistrings.recruit.r." + refusal.name().toLowerCase(Locale.ROOT);
		};
	}

	public static Component unitName(String unit) {
		return Component.translatable("entity.ancientwarfarenpc.recruit." + unit + ".name");
	}

	/* "Warband · from a Soldier": one key per class, so each language words its own article and case */
	public static Component heading(String unit) {
		return Component.translatable(headingKey(unit), unitName(unit));
	}

	public static String headingKey(String unit) {
		return "guistrings.recruit.heading." + NpcRecruits.baseClass(unit);
	}

	public static net.minecraft.network.chat.MutableComponent profile(String unit) {
		return Component.translatable("guistrings.recruit.profile." + unit);
	}

	/* the quote holds the side's data (have-counts, payFrom, pop): only for the holder's team */
	public static boolean sideData(CompoundTag quote) {
		return quote.contains("payFrom");
	}

	public static ListTag items(CompoundTag quote) {
		return quote.getList("items", Tag.TAG_COMPOUND);
	}

	/* how many of cost entry i the player is short; 0 without have-counts (not the side's quote) */
	public static int shortOf(CompoundTag item) {
		return item.contains("have") ? Math.max(0, item.getInt("count") - item.getInt("have")) : 0;
	}

	/* the stack an entry shows (EMPTY for an unknown item) */
	public static ItemStack shown(CompoundTag item) {
		ResourceLocation rl = ResourceLocation.tryParse(item.getString("item"));
		if (rl == null || item.getString("item").isEmpty() || !BuiltInRegistries.ITEM.containsKey(rl)) {
			return ItemStack.EMPTY;
		}
		return new ItemStack(BuiltInRegistries.ITEM.get(rl), Math.max(1, Math.min(99, item.getInt("count"))));
	}

	/* "8 Gunpowder": the first entry the player is short of, with the missing count; empty when nothing is short */
	public static Component firstShort(CompoundTag quote) {
		ListTag items = items(quote);
		for (int i = 0; i < items.size(); i++) {
			CompoundTag t = items.getCompound(i);
			int missing = shortOf(t);
			if (missing > 0) {
				ItemStack stack = shown(t);
				Component name = stack.isEmpty() ? Component.literal(t.getString("id")) : stack.getHoverName();
				return Component.literal(missing + " ").append(name);
			}
		}
		return Component.empty();
	}

	/* the strip's line for the quote: the refusal, READY for none */
	public static Component strip(CompoundTag quote) {
		RecruitRefusal r = refusal(quote);
		String key = refusalKey(r);
		return switch (r) {
			case WRONG_UNIT -> Component.translatable(key, unitName(quote.getString("unit")));
			case POP -> Component.translatable(key, quote.getInt("pop"), quote.getInt("cap"));
			case ITEMS -> Component.translatable(key, firstShort(quote));
			default -> Component.translatable(key);
		};
	}

	/*
	 * The tab's status line: a click's result while it shows (resultShowing), else the quote's line; before the first
	 * quote the tab's name. The strip, the hovered button and the hovered Recruit tab all show this line.
	 */
	public static Component statusLine(CompoundTag quote, String result, boolean resultShowing) {
		Component r = resultShowing ? result(result, quote.getString("unit")) : null;
		if (r != null) {
			return r;
		}
		return quote.contains("refusal") ? strip(quote) : Component.translatable("guistrings.recruit.tab");
	}

	/* after a click: "done" / "dropped" from the server's reply, else null */
	@javax.annotation.Nullable
	public static Component result(String result, String unit) {
		return switch (result) {
			case "done" -> Component.translatable("guistrings.recruit.r.done", unitName(unit));
			case "dropped" -> Component.translatable("guistrings.recruit.r.dropped");
			default -> null;
		};
	}

	/* the capital faction whose town trains this unit (its name key guistrings.npc.path_capital.<faction>); "" for none */
	public static String factionOf(String unit) {
		return switch (unit == null ? "" : unit) {
			case NpcRecruits.KNIGHT -> "empire";
			case NpcRecruits.WARBAND -> "norska";
			case NpcRecruits.WIZARD -> "nogg";
			case NpcRecruits.SAPPER -> "sarkonid";
			default -> "";
		};
	}
}
