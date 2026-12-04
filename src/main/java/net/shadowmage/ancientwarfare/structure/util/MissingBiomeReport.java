package net.shadowmage.ancientwarfare.structure.util;

import net.shadowmage.ancientwarfare.structure.AncientWarfareStructure;

import java.util.Collections;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/*
 * Biome names of templates that do not exist in the running game: substituted by a row or skipped, with the templates
 * that name them. Filled while the templates are registered for world generation (server start, template reload);
 * read by the start-up log line and /awstructure missing.
 */
public class MissingBiomeReport {
	public static final MissingBiomeReport INSTANCE = new MissingBiomeReport();

	public record Entry(BiomeNameResolver.Result result, Set<String> templates) {}

	private final Map<String, Entry> entries = new TreeMap<>();

	public synchronized void clear() {
		entries.clear();
	}

	public synchronized void record(String biomeName, BiomeNameResolver.Result result, String templateName) {
		if (!result.isMissing()) {
			return;
		}
		Entry entry = entries.computeIfAbsent(biomeName.trim().toLowerCase(java.util.Locale.ROOT), k -> new Entry(result, new TreeSet<>()));
		entry.templates().add(templateName);
	}

	public synchronized Entry get(String biomeName) {
		return entries.get(biomeName.trim().toLowerCase(java.util.Locale.ROOT));
	}

	public synchronized Map<String, Entry> entries() {
		return Collections.unmodifiableMap(new TreeMap<>(entries));
	}

	public synchronized int substituted() {
		return (int) entries.values().stream().filter(e -> e.result().source() == BiomeNameResolver.Source.ROW).count();
	}

	public synchronized int skipped() {
		return (int) entries.values().stream().filter(e -> e.result().source() == BiomeNameResolver.Source.SKIPPED).count();
	}

	/*
	 * the one INFO line at server start, null when every biome name exists
	 */
	public synchronized String infoLine() {
		return ContentReport.infoLine(this, new ContentReport());
	}

	/*
	 * the INFO line, and a DEBUG line per missing name with what it became and up to 5 templates
	 */
	public synchronized void log() {
		String modsLine = ModsTemplates.infoLine();
		if (modsLine != null) {
			AncientWarfareStructure.LOG.info(modsLine);
		}
		String line = ContentReport.infoLine(this, ContentReport.INSTANCE);
		if (line == null) {
			return;
		}
		AncientWarfareStructure.LOG.info(line);
		if (AncientWarfareStructure.LOG.isDebugEnabled()) {
			entries.forEach((name, entry) -> AncientWarfareStructure.LOG.debug("Biome \"{}\": {} ({} templates, e.g. {})", name, describe(entry.result()),
					entry.templates().size(), String.join(", ", entry.templates().stream().limit(5).toList())));
			for (net.shadowmage.ancientwarfare.structure.registry.ContentMap.Kind kind : net.shadowmage.ancientwarfare.structure.registry.ContentMap.Kind.values()) {
				ContentReport.INSTANCE.entries(kind).forEach((id, entry) -> AncientWarfareStructure.LOG.debug("{} \"{}\": {} ({} templates, e.g. {})", kind.section, id,
						ContentReport.describe(entry), entry.templates().size(), String.join(", ", entry.templates().stream().limit(5).toList())));
			}
		}
	}

	public static String describe(BiomeNameResolver.Result result) {
		if (result.source() == BiomeNameResolver.Source.SKIPPED) {
			return "skipped, " + result.reason();
		}
		return "substituted by " + String.join(", ", result.ids());
	}
}
