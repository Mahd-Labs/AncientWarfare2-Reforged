package net.shadowmage.ancientwarfare.structure.util;

import net.shadowmage.ancientwarfare.structure.AncientWarfareStructure;
import net.shadowmage.ancientwarfare.structure.api.TemplateRuleBlock;
import net.shadowmage.ancientwarfare.structure.api.TemplateRuleEntityBase;
import net.shadowmage.ancientwarfare.structure.registry.ContentMap;
import net.shadowmage.ancientwarfare.structure.template.StructureTemplate;
import net.shadowmage.ancientwarfare.structure.template.StructureTemplateManager;
import net.shadowmage.ancientwarfare.structure.template.plugin.defaultplugins.blockrules.TemplateRuleBlockTile;
import net.shadowmage.ancientwarfare.structure.template.plugin.defaultplugins.entityrules.TemplateRuleEntity;

/*
 * The bind pass, once per server start (and after /awstructure reload), before the templates are registered for world
 * generation: every block rule whose block does not exist and every entity rule whose entity does not exist is
 * resolved through the content map (ContentResolver) and reported (ContentReport). Placed structures are blocks in the
 * world and are never touched.
 */
public class ContentBinder {
	private ContentBinder() {}

	private static long lastBindNanos = 0;

	public static long getLastBindNanos() {
		return lastBindNanos;
	}

	public static void bindAll() {
		long start = System.nanoTime();
		ContentReport.INSTANCE.clear(ContentMap.Kind.BLOCK);
		ContentReport.INSTANCE.clear(ContentMap.Kind.ENTITY);
		//items are not cleared: stacks already upgraded (placed once, or read when the templates loaded) are no longer in the
		//rule data, their entries were made when they were read
		for (StructureTemplate template : new java.util.ArrayList<>(StructureTemplateManager.getLoadedTemplates())) {
			if (ModsTemplates.status(template.name) == null || !ModsTemplates.status(template.name).admitted()) {
				bind(template);
			}
		}
		ModsTemplates.admitAll(); //P5: mods= templates of absent mods, bound and admitted or kept out
		lastBindNanos = System.nanoTime() - start;
		AncientWarfareStructure.LOG.debug("Structure content bind pass: {} templates in {} ms", StructureTemplateManager.getLoadedTemplates().size(), lastBindNanos / 1_000_000);
	}

	/*
	 * dry run for items: 1.12 item stacks in a rule's stored data are only upgraded when the rule is first placed (where
	 * LegacyItemStacks applies the same rows and stand-ins, ContentItems; an armour slot may refuse a stand-in listed here). Their ids are listed now, read only, so the start-up line and
	 * /awstructure missing show them. Vanilla and Ancient Warfare ids are left to the data fixers and not listed.
	 */
	private static void listItems(net.minecraft.nbt.Tag data, String templateName) {
		if (data instanceof net.minecraft.nbt.CompoundTag compound) {
			if (compound.contains("id", net.minecraft.nbt.Tag.TAG_STRING) && compound.contains("Count", net.minecraft.nbt.Tag.TAG_ANY_NUMERIC) && !compound.contains("count")) {
				String id = compound.getString("id").toLowerCase(java.util.Locale.ROOT);
				if (!id.startsWith("minecraft:") && !id.startsWith("ancientwarfare") && id.contains(":")) {
					ContentReport.INSTANCE.record(ContentMap.Kind.ITEM, id, ContentItems.resolve(id, null).result(), templateName);
				} else if (id.equals("minecraft:spawn_egg")) {
					ContentItems.spawnEgg(compound); //lists the egg's entity when it does not exist
				}
			}
			for (String key : compound.getAllKeys()) {
				listItems(compound.get(key), templateName);
			}
		} else if (data instanceof net.minecraft.nbt.ListTag list) {
			list.forEach(element -> listItems(element, templateName));
		}
	}

	public static void bind(StructureTemplate template) {
		ContentReport.setCurrentTemplate(template.name);
		try {
			boolean changed = false;
			if (template.getBlockRules() != null) {
				for (TemplateRuleBlock rule : template.getBlockRules().values()) {
					if (rule != null && rule.getMissingBlockName() != null) {
						rule.bindContent(template.name);
						changed = true;
					} else if (rule instanceof TemplateRuleBlockTile<?>) {
						//a tile whose block exists (spawners) may still name mobs that do not: its own bind maps them
						rule.bindContent(template.name);
					}
					if (rule instanceof net.shadowmage.ancientwarfare.structure.template.plugin.defaultplugins.blockrules.TemplateRuleBlockInventory inventory) {
						inventory.listLootFill(template.name); //first: these chest slots are listed as filled from a loot table
					}
					if (rule instanceof TemplateRuleBlockTile<?> tile) {
						for (Object data : tile.getStoredData()) {
							listItems((net.minecraft.nbt.Tag) data, template.name);
						}
					}
				}
			}
			if (template.getEntityRules() != null) {
				for (TemplateRuleEntityBase rule : template.getEntityRules().values()) {
					if (rule instanceof TemplateRuleEntity<?> entityRule) {
						entityRule.bindContent(template.name);
						if (entityRule.getStoredEntityData() != null) {
							listItems(entityRule.getStoredEntityData(), template.name);
						}
					}
				}
			}
			if (changed) {
				template.clearResourceList();
			}
		}
		finally {
			ContentReport.setCurrentTemplate(null);
		}
	}
}
