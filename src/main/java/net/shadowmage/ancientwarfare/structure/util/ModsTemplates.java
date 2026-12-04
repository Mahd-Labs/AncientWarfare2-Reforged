package net.shadowmage.ancientwarfare.structure.util;

import net.shadowmage.ancientwarfare.structure.AncientWarfareStructure;
import net.shadowmage.ancientwarfare.structure.config.AWStructureStatics;
import net.shadowmage.ancientwarfare.structure.registry.ContentMap;
import net.shadowmage.ancientwarfare.structure.template.StructureTemplate;
import net.shadowmage.ancientwarfare.structure.template.StructureTemplateManager;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/*
 * Content mapping P5: a template whose mods= line names a mod that is
 * not loaded is parsed as before but held here instead of being skipped. The bind pass (ContentBinder.bindAll) binds it
 * and admits it only when every id of it that does not exist in the game resolved at tier 1 (same mod) or tier 2
 * (another current mod). One tier 3 (vanilla) stand-in or one id with no stand-in keeps it out, as do a pin "as_today"
 * in content_map.json and content_mapping_enabled = false. Kept-out templates are taken out of the content report, so
 * its counts stay those of the loaded templates.
 */
public class ModsTemplates {
	private ModsTemplates() {}

	public static final String MAPPING_OFF = "content mapping off";
	public static final String PINNED = "pinned as_today";
	private static final int SHOWN_IDS = 3;

	public static final String NAME_TAKEN = "a loaded template has the same name";

	/* source: the template file, read again when the template is admitted (the held copy has no block grid) */
	public record Held(StructureTemplate template, String fileName, List<String> absentMods, @javax.annotation.Nullable java.nio.file.Path source) {}

	private static final ThreadLocal<java.nio.file.Path> SOURCE = new ThreadLocal<>();
	private static final ThreadLocal<Boolean> ADMITTING = ThreadLocal.withInitial(() -> false);
	/* the templates this class added to the loaded ones, removed again at the next bind pass */
	private static final Map<String, StructureTemplate> ADMITTED = new java.util.HashMap<>();

	public static void setSource(@javax.annotation.Nullable java.nio.file.Path file) {
		if (file == null) {
			SOURCE.remove();
		} else {
			SOURCE.set(file);
		}
	}

	public static boolean isAdmitting() {
		return ADMITTING.get();
	}

	/*
	 * the full template of an admitted one, read again from its file
	 */
	@javax.annotation.Nullable
	private static StructureTemplate readFull(Held held) {
		if (held.source() == null) {
			return null;
		}
		ADMITTING.set(true);
		try (java.io.BufferedReader reader = java.nio.file.Files.newBufferedReader(held.source(), java.nio.charset.StandardCharsets.ISO_8859_1)) {
			List<String> lines = reader.lines().filter(l -> !l.startsWith("#")).collect(java.util.stream.Collectors.toList());
			return net.shadowmage.ancientwarfare.structure.template.load.TemplateParser.INSTANCE.parseTemplate(held.fileName(), lines).map(r -> r.getData()).orElse(null);
		}
		catch (java.io.IOException | RuntimeException e) {
			AncientWarfareStructure.LOG.warn("Template {} could not be read again for admission: {}", held.fileName(), e.toString());
			return null;
		}
		finally {
			ADMITTING.remove();
		}
	}

	/* admitted: loaded for world generation and builds; why: the reason a template stayed out, or what it took */
	public record Status(boolean admitted, String why, List<String> absentMods) {}

	private static final List<Held> HELD = Collections.synchronizedList(new ArrayList<>());
	private static final Map<String, Status> STATUS = new TreeMap<>();

	public static void clear() {
		HELD.clear();
		ADMITTED.clear();
		synchronized (STATUS) {
			STATUS.clear();
		}
	}

	public static void hold(StructureTemplate template, String fileName, List<String> absentMods) {
		HELD.add(new Held(template, fileName, List.copyOf(absentMods), SOURCE.get()));
	}

	public static List<Held> held() {
		synchronized (HELD) {
			return List.copyOf(HELD);
		}
	}

	public static Map<String, Status> statuses() {
		synchronized (STATUS) {
			return Collections.unmodifiableMap(new TreeMap<>(STATUS));
		}
	}

	public static Status status(String name) {
		synchronized (STATUS) {
			return STATUS.get(name);
		}
	}

	public static long admittedCount() {
		return statuses().values().stream().filter(Status::admitted).count();
	}

	/*
	 * called by the bind pass after the loaded templates are bound: each held template is bound, then admitted or kept out
	 */
	public static void admitAll() {
		synchronized (STATUS) {
			STATUS.clear();
		}
		//admitted by an earlier bind pass: out again before the check (only that copy, never a loaded template)
		ADMITTED.forEach((name, admitted) -> StructureTemplateManager.getTemplate(name).filter(t -> t == admitted).ifPresent(t -> StructureTemplateManager.removeTemplate(name)));
		ADMITTED.clear();
		for (Held held : held()) {
			StructureTemplate template = held.template();
			String name = template.name;
			//a loaded template of the same name is never replaced (MountainGiant.aws and MountainGiantBopMountains.aws), and
			//its report entries are left alone
			boolean nameTaken = StructureTemplateManager.getTemplate(name).isPresent();
			String keptOut = null;
			if (nameTaken) {
				keptOut = NAME_TAKEN;
			} else if (!AWStructureStatics.contentMappingEnabled) {
				keptOut = MAPPING_OFF;
			} else if (ContentMap.pinnedAsToday(name)) {
				keptOut = PINNED;
			}
			String why;
			List<String> failing = new ArrayList<>();
			if (keptOut == null) {
				ContentBinder.bind(template);
				int mapped = 0;
				Set<String> names = Set.of(name, held.fileName());
				for (ContentMap.Kind kind : ContentMap.Kind.values()) {
					for (Map.Entry<String, ContentReport.Entry> entry : ContentReport.INSTANCE.entries(kind).entrySet()) {
						if (Collections.disjoint(entry.getValue().templates(), names)) {
							continue;
						}
						ContentResolver.Source source = entry.getValue().result().source();
						if (source == ContentResolver.Source.TIER1 || source == ContentResolver.Source.TIER2) {
							mapped++;
						} else if (source != ContentResolver.Source.EXACT) {
							failing.add(kind.name().toLowerCase(java.util.Locale.ROOT) + " " + entry.getKey() + " ("
									+ (source == ContentResolver.Source.TIER3 ? "only a vanilla stand-in" : ContentReport.describe(entry.getValue())) + ")");
						}
					}
				}
				//ids of the absent mods in tile and entity data the content map does not bind (an urn's loot mob, for example)
				Set<String> named = new java.util.TreeSet<>();
				collectAbsentIds(template, held.absentMods(), named);
				for (String id : named) {
					if (!mappedAnywhere(id) && failing.stream().noneMatch(f -> f.contains(" " + id + " ") || f.endsWith(" " + id))) {
						failing.add("data " + id + " (in tile or entity data, not mapped)");
					}
				}
				if (!failing.isEmpty()) {
					keptOut = failing.size() + " ids not at tier 1 or 2: " + String.join(", ", failing.subList(0, Math.min(SHOWN_IDS, failing.size())))
							+ (failing.size() > SHOWN_IDS ? ", ..." : "");
				}
				why = mapped + " ids mapped at tier 1 or 2";
			} else {
				why = keptOut;
			}
			if (keptOut != null) {
				ContentReport.INSTANCE.removeTemplates(nameTaken ? Set.of(held.fileName()) : Set.of(name, held.fileName()));
				AncientWarfareStructure.LOG.debug("Template {} (mods={}) kept out: {}{}", name, String.join(",", held.absentMods()), keptOut,
						failing.size() > SHOWN_IDS ? "; all: " + String.join(", ", failing) : "");
				synchronized (STATUS) {
					STATUS.put(name, new Status(false, keptOut, held.absentMods()));
				}
			} else {
				StructureTemplate full = readFull(held);
				if (full == null) {
					ContentReport.INSTANCE.removeTemplates(Set.of(name, held.fileName()));
					synchronized (STATUS) {
						STATUS.put(name, new Status(false, "could not be read again", held.absentMods()));
					}
					continue;
				}
				ContentBinder.bind(full);
				StructureTemplateManager.addBoundTemplate(full);
				ADMITTED.put(name, full);
				AncientWarfareStructure.LOG.debug("Template {} (mods={}) admitted: {}", name, String.join(",", held.absentMods()), why);
				synchronized (STATUS) {
					STATUS.put(name, new Status(true, why, held.absentMods()));
				}
			}
		}
	}

	private static boolean mappedAnywhere(String id) {
		for (ContentMap.Kind kind : ContentMap.Kind.values()) {
			ContentReport.Entry entry = ContentReport.INSTANCE.get(kind, id);
			if (entry != null && (entry.result().source() == ContentResolver.Source.TIER1 || entry.result().source() == ContentResolver.Source.TIER2)) {
				return true;
			}
		}
		return false;
	}

	private static void collectAbsentIds(StructureTemplate template, List<String> absentMods, Set<String> out) {
		if (template.getBlockRules() != null) {
			for (net.shadowmage.ancientwarfare.structure.api.TemplateRuleBlock rule : template.getBlockRules().values()) {
				if (rule instanceof net.shadowmage.ancientwarfare.structure.template.plugin.defaultplugins.blockrules.TemplateRuleBlockTile<?> tile) {
					for (Object data : tile.getStoredData()) {
						collectStrings((net.minecraft.nbt.Tag) data, absentMods, out);
					}
				}
			}
		}
		if (template.getEntityRules() != null) {
			for (net.shadowmage.ancientwarfare.structure.api.TemplateRuleEntityBase rule : template.getEntityRules().values()) {
				if (rule instanceof net.shadowmage.ancientwarfare.structure.template.plugin.defaultplugins.entityrules.TemplateRuleEntity<?> entityRule && entityRule.getStoredEntityData() != null) {
					collectStrings(entityRule.getStoredEntityData(), absentMods, out);
				}
			}
		}
	}

	private static void collectStrings(net.minecraft.nbt.Tag data, List<String> absentMods, Set<String> out) {
		if (data instanceof net.minecraft.nbt.CompoundTag compound) {
			for (String key : compound.getAllKeys()) {
				collectStrings(compound.get(key), absentMods, out);
			}
		} else if (data instanceof net.minecraft.nbt.ListTag list) {
			list.forEach(element -> collectStrings(element, absentMods, out));
		} else if (data instanceof net.minecraft.nbt.StringTag string) {
			String value = string.getAsString().trim().toLowerCase(java.util.Locale.ROOT);
			int colon = value.indexOf(':');
			if (colon > 0 && value.matches("[a-z0-9_.-]+:[a-z0-9_./-]+") && absentMods.contains(value.substring(0, colon))) {
				out.add(value);
			}
		}
	}

	/*
	 * the one INFO line at start for the mods= templates, null when none was held
	 */
	public static String infoLine() {
		Map<String, Status> all = statuses();
		if (all.isEmpty()) {
			return null;
		}
		long admitted = all.values().stream().filter(Status::admitted).count();
		long pinned = all.values().stream().filter(s -> PINNED.equals(s.why())).count();
		long off = all.values().stream().filter(s -> MAPPING_OFF.equals(s.why())).count();
		long taken = all.values().stream().filter(s -> NAME_TAKEN.equals(s.why())).count();
		long gaps = all.size() - admitted - pinned - off - taken;
		return "Structure templates of absent mods (mods= line): " + admitted + " of " + all.size() + " admitted (all their ids at tier 1 or 2); kept out: "
				+ gaps + " with an id only a vanilla stand-in or nothing fills, " + taken + " whose name a loaded template has, " + pinned + " pinned as_today, " + off + " with content mapping off; see /awstructure missing templates";
	}
}
