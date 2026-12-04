package net.shadowmage.ancientwarfare.structure.util;

import net.shadowmage.ancientwarfare.structure.registry.ContentMap;

import java.util.Collections;
import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/*
 * Block, item and entity ids of templates that do not exist in the running game: what each became (a tier 1 row) or
 * why it was skipped, with the templates that name it. Blocks and entities are filled by the bind pass at server start
 * (ContentBinder). Items are filled where their 1.12 stacks are read: inventories when the templates load, stacks inside
 * tile and entity data when a rule is first placed.
 */
public class ContentReport {
	public static final ContentReport INSTANCE = new ContentReport();
	public static final String AT_PLACEMENT = "(placed structure)";

	public record Entry(ContentResolver.Result result, Set<String> templates, Set<String> droppedProperties) {}

	private final Map<ContentMap.Kind, Map<String, Entry>> entries = new EnumMap<>(ContentMap.Kind.class);
	private static final ThreadLocal<String> CURRENT_TEMPLATE = new ThreadLocal<>();

	public ContentReport() {
		for (ContentMap.Kind kind : ContentMap.Kind.values()) {
			entries.put(kind, new TreeMap<>());
		}
	}

	/*
	 * the template whose rules are read on this thread (template load, bind pass), for the report
	 */
	public static void setCurrentTemplate(String name) {
		if (name == null) {
			CURRENT_TEMPLATE.remove();
		} else {
			CURRENT_TEMPLATE.set(name);
		}
	}

	public static String currentTemplate() {
		String name = CURRENT_TEMPLATE.get();
		return name == null ? AT_PLACEMENT : name;
	}

	public synchronized void clear(ContentMap.Kind kind) {
		entries.get(kind).clear();
	}

	public synchronized void record(ContentMap.Kind kind, String id, ContentResolver.Result result, String templateName) {
		if (!result.isMissing()) {
			return;
		}
		Entry entry = entries.get(kind).computeIfAbsent(id.trim().toLowerCase(Locale.ROOT), k -> new Entry(result, new TreeSet<>(), new TreeSet<>()));
		entry.templates().add(templateName);
	}

	public synchronized void recordDropped(ContentMap.Kind kind, String id, java.util.Collection<String> dropped) {
		Entry entry = entries.get(kind).get(id.trim().toLowerCase(Locale.ROOT));
		if (entry != null) {
			entry.droppedProperties().addAll(dropped);
		}
	}

	/*
	 * takes templates out of every entry (a mods= template kept out, ModsTemplates); entries no template names any more go
	 */
	public synchronized void removeTemplates(Set<String> names) {
		for (Map<String, Entry> byId : entries.values()) {
			byId.values().forEach(entry -> entry.templates().removeAll(names));
			byId.values().removeIf(entry -> entry.templates().isEmpty());
		}
	}

	public synchronized Entry get(ContentMap.Kind kind, String id) {
		return entries.get(kind).get(id.trim().toLowerCase(Locale.ROOT));
	}

	public synchronized Map<String, Entry> entries(ContentMap.Kind kind) {
		return Collections.unmodifiableMap(new TreeMap<>(entries.get(kind)));
	}

	public synchronized int count(ContentMap.Kind kind) {
		return entries.get(kind).size();
	}

	public synchronized int substituted() {
		return (int) entries.values().stream().flatMap(m -> m.values().stream()).filter(e -> e.result().source() != ContentResolver.Source.EXACT && e.result().source() != ContentResolver.Source.SKIPPED).count();
	}

	public synchronized int skipped() {
		return (int) entries.values().stream().flatMap(m -> m.values().stream()).filter(e -> e.result().source() == ContentResolver.Source.SKIPPED).count();
	}

	/*
	 * the one INFO line at server start for biome names and content ids together, null when nothing is missing
	 */
	public static String infoLine(MissingBiomeReport biomes, ContentReport content) {
		int b = content.count(ContentMap.Kind.BLOCK);
		int i = content.count(ContentMap.Kind.ITEM);
		int e = content.count(ContentMap.Kind.ENTITY);
		int n = biomes.entries().size();
		if (n + b + i + e == 0) {
			return null;
		}
		return "Structure templates: " + n + " biome names, " + b + " blocks, " + i + " items and " + e + " entities do not exist in this game; "
				+ (biomes.substituted() + content.substituted()) + " were substituted, " + (biomes.skipped() + content.skipped())
				+ " were skipped; see logs/debug.log or /awstructure missing";
	}

	public static String describe(Entry entry) {
		ContentResolver.Result result = entry.result();
		if (result.source() == ContentResolver.Source.SKIPPED) {
			return "skipped, " + result.reason();
		}
		if (result.source() == ContentResolver.Source.LOOT) {
			return "filled from a loot table roll when the chest is placed (" + result.reason() + ")";
		}
		if (result.source() == ContentResolver.Source.TIER2 || result.source() == ContentResolver.Source.TIER3) {
			return "tier " + (result.source() == ContentResolver.Source.TIER2 ? "2, another mod" : "3, vanilla") + " stand-in of " + result.reason() + ": " + result.id() + " (picked per structure)";
		}
		String ret = "became " + result.id() + " (tier 1, same mod)";
		if (!entry.droppedProperties().isEmpty()) {
			ret += ", properties dropped: " + String.join(", ", entry.droppedProperties());
		}
		return ret;
	}
}
