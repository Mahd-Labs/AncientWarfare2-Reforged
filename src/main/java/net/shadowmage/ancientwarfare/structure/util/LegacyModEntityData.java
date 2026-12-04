package net.shadowmage.ancientwarfare.structure.util;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;

import java.util.Map;

/*
 * 1.12 entity data of other mods that their current version reads differently, upgraded when a template entity is
 * placed under the current id (content map tier 1). Only what decides how the entity looks.
 *
 * Ice and Fire: the 1.12 dragons store "Variant" as an int, Ice and Fire Community Edition 2.0 reads a string, the
 * colour's registry name (DragonBaseEntity.readAdditionalSaveData: getString("Variant"), DragonColor.getById). The int
 * order is CE's own legacy table, FireDragonEntity / IceDragonEntity.getVariantName(int): 1, 2, 3, anything else
 * the first colour.
 */
public class LegacyModEntityData {
	private LegacyModEntityData() {}

	private static final Map<String, String[]> DRAGON_VARIANTS = Map.of(
			"iceandfire:fire_dragon", new String[] {"red", "green", "bronze", "gray"},
			"iceandfire:ice_dragon", new String[] {"blue", "white", "sapphire", "silver"},
			"iceandfire:lightning_dragon", new String[] {"electric", "amethyst", "copper", "black"});

	/* upgrades data (a copy the caller owns) for the entity placed as placedId */
	public static void upgrade(String placedId, CompoundTag data) {
		String[] variants = DRAGON_VARIANTS.get(placedId);
		if (variants != null && data.contains("Variant", Tag.TAG_ANY_NUMERIC)) {
			int variant = data.getInt("Variant");
			data.putString("Variant", variants[variant >= 1 && variant <= 3 ? variant : 0]);
		}
	}
}
