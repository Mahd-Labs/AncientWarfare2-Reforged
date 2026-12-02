package net.shadowmage.ancientwarfare.structure.util;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.shadowmage.ancientwarfare.structure.template.StructureTemplate;
import net.shadowmage.ancientwarfare.structure.template.StructureTemplateManager;
import net.shadowmage.ancientwarfare.structure.template.plugin.defaultplugins.blockrules.TemplateRuleBlockTile;

import java.util.Map;
import java.util.TreeMap;

/*
 * The faction of a structure, for the conquest record: the most common faction name among the spawners in its
 * template (each spawned entity's "factionName"). "" when the template is not loaded (custom or removed pack) or names
 * no faction; never an error. Read once at the claim.
 */
public final class ConquestFaction {
	private static final String FACTION_NAME_TAG = "factionName";

	private ConquestFaction() {}

	public static String of(String templateName) {
		try {
			return StructureTemplateManager.getTemplate(templateName).map(ConquestFaction::of).orElse("");
		}
		catch (RuntimeException e) {
			return "";
		}
	}

	public static String of(StructureTemplate template) {
		Map<String, Integer> counts = new TreeMap<>(); //sorted: a tie goes to the first name
		if (template.getBlockRules() != null) {
			for (Object rule : template.getBlockRules().values()) {
				if (rule instanceof TemplateRuleBlockTile<?> tile && tile.tag != null) {
					count(tile.tag, counts);
				}
			}
		}
		String best = "";
		int most = 0;
		for (Map.Entry<String, Integer> e : counts.entrySet()) {
			if (e.getValue() > most) {
				best = e.getKey();
				most = e.getValue();
			}
		}
		return best;
	}

	/* counts every non-empty "factionName" string anywhere in the tile data (the spawner's entity entries) */
	private static void count(Tag tag, Map<String, Integer> counts) {
		if (tag instanceof CompoundTag c) {
			for (String key : c.getAllKeys()) {
				Tag t = c.get(key);
				if (FACTION_NAME_TAG.equals(key) && t != null && t.getId() == Tag.TAG_STRING) {
					String name = t.getAsString();
					if (!name.isEmpty()) {
						counts.merge(name, 1, Integer::sum);
					}
				} else if (t != null) {
					count(t, counts);
				}
			}
		} else if (tag instanceof ListTag list) {
			for (Tag t : list) {
				count(t, counts);
			}
		}
	}
}
