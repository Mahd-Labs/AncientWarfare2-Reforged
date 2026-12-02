package net.shadowmage.ancientwarfare.npc.gamedata;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.player.Player;
import net.shadowmage.ancientwarfare.npc.tile.TileCapitalHall;

import javax.annotation.Nullable;
import java.util.Locale;

/*
 * What the Capital tab shows, sent from the server in the compound "capital" (by the Capital view and by the town hall
 * screen of a claimed capital): the town, whether and by whom it is claimed, what a claim would be worth now, the
 * claimer's title, whether conquest counts at all and the unit the town trains ("" for none; the Recruit tab shows only
 * with a unit).
 */
public record CapitalTag(String town, boolean claimed, String owner, int worth, String title, boolean conquestOn, String unit) {
	public static final String KEY = "capital";

	public CapitalTag(String town, boolean claimed, String owner, int worth, String title, boolean conquestOn) {
		this(town, claimed, owner, worth, title, conquestOn, "");
	}

	/* server: the hall's data for this player */
	public static void write(TileCapitalHall hall, @Nullable Player player, CompoundTag into) {
		CompoundTag tag = new CompoundTag();
		tag.putString("town", hall.getCapitalTown());
		tag.putBoolean("claimed", hall.isClaimed());
		tag.putString("owner", hall.isClaimed() ? hall.getOwner().getName() : "");
		//what a claim would give now (0 hides the line): the town's worth and the capital bonus, each while nobody holds it
		tag.putInt("worth", hall.getLevel() == null || hall.getLevel().isClientSide ? 0
				: net.shadowmage.ancientwarfare.npc.xmod.NpcXmod.structure().capitalAt(hall.getLevel(), hall.getBlockPos())
				.map(c -> PopulationCap.capitalWorthNow(hall.getLevel(), c.key(), c.value())).orElse(0));
		tag.putString("title", titleKey(hall.getCapitalTown()));
		tag.putBoolean("conquestOn", PopulationCap.conquestAvailable());
		tag.putString("unit", hall.getLevel() == null || hall.getLevel().isClientSide ? ""
				: CapitalRecruit.kindOf(CapitalRecruit.entryOf(hall).orElse(null), hall));
		into.put(KEY, tag);
	}

	public static CapitalTag read(CompoundTag from) {
		CompoundTag tag = from.getCompound(KEY);
		return new CapitalTag(tag.getString("town"), tag.getBoolean("claimed"), tag.getString("owner"), tag.getInt("worth"), tag.getString("title"), tag.getBoolean("conquestOn"),
				tag.getString("unit"));
	}

	public CompoundTag toTag() {
		CompoundTag tag = new CompoundTag();
		tag.putString("town", town);
		tag.putBoolean("claimed", claimed);
		tag.putString("owner", owner);
		tag.putInt("worth", worth);
		tag.putString("title", title);
		tag.putBoolean("conquestOn", conquestOn);
		tag.putString("unit", unit);
		CompoundTag outer = new CompoundTag();
		outer.put(KEY, tag);
		return outer;
	}

	/* the title a claim of this town gives: by the faction the town's name starts with; empty for an unknown town */
	public static String titleKey(String town) {
		String t = town == null ? "" : town.toLowerCase(Locale.ROOT);
		for (String faction : new String[] {"empire", "norska", "nogg", "sarkonid", "undead"}) {
			if (t.startsWith(faction)) {
				return "guistrings.capital.title." + faction;
			}
		}
		return "";
	}
}
