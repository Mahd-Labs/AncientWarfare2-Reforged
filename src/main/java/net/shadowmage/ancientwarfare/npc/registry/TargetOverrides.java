package net.shadowmage.ancientwarfare.npc.registry;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.neoforged.fml.ModList;
import net.shadowmage.ancientwarfare.core.entity.AWEntityRegistry;
import net.shadowmage.ancientwarfare.npc.AncientWarfareNPC;
import net.shadowmage.ancientwarfare.npc.config.AWNPCStatics;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/*
 * The server's own lists on top of the shipped target lists (ancientwarfare-npc.toml, section npc_targets):
 * extra_hostile_mobs are attacked on sight as if listed, ignored_mobs are never a target on sight and beat every list.
 * Entries are entity ids or #entity type tags. They are parsed on first use after each config load (the entity registry
 * is not safe to read while the config loads) and parsed again after a reload.
 */
public final class TargetOverrides {
	private TargetOverrides() {
	}

	private record Parsed(Set<String> ids, List<TagKey<EntityType<?>>> tags) {
		boolean matches(Entity entity) {
			if (ids.isEmpty() && tags.isEmpty()) {
				return false;
			}
			EntityType<?> type = entity.getType();
			if (AWEntityRegistry.idListContains(ids, BuiltInRegistries.ENTITY_TYPE.getKey(type))) { //old ids too
				return true;
			}
			for (TagKey<EntityType<?>> tag : tags) {
				if (type.is(tag)) {
					return true;
				}
			}
			return false;
		}
	}

	private static volatile Parsed extraHostile;
	private static volatile Parsed ignored;
	/* the warnings of the last parse, for tests */
	private static final List<String> lastWarnings = new ArrayList<>();

	/* counts the config loads, so a loaded NPC can tell that the lists changed (it compares this in its tick) */
	private static volatile int loads = 0;

	/* called after every config load and reload */
	public static synchronized void configLoaded() {
		extraHostile = null;
		ignored = null;
		loads++;
	}

	public static int loads() {
		return loads;
	}

	public static boolean ignored(Entity entity) {
		return parsed(false).matches(entity);
	}

	public static boolean extraHostile(Entity entity) {
		return parsed(true).matches(entity);
	}

	public static synchronized List<String> lastWarnings() {
		return List.copyOf(lastWarnings);
	}

	private static Parsed parsed(boolean extra) {
		Parsed p = extra ? extraHostile : ignored;
		if (p != null) {
			return p;
		}
		synchronized (TargetOverrides.class) {
			if (extraHostile == null || ignored == null) {
				lastWarnings.clear();
				extraHostile = parse("extra_hostile_mobs", AWNPCStatics.extraHostileMobs);
				ignored = parse("ignored_mobs", AWNPCStatics.ignoredMobs);
			}
			return extra ? extraHostile : ignored;
		}
	}

	private static Parsed parse(String key, List<String> entries) {
		Set<String> ids = new HashSet<>();
		List<TagKey<EntityType<?>>> tags = new ArrayList<>();
		for (String raw : entries) {
			String entry = raw.trim();
			boolean tag = entry.startsWith("#");
			ResourceLocation id = ResourceLocation.tryParse(tag ? entry.substring(1) : entry);
			if (id == null || entry.isEmpty() || entry.equals("#")) {
				warn("Config {}: \"{}\" is not an entity id or #tag, skipped", key, raw);
				continue;
			}
			if (tag) {
				tags.add(TagKey.create(Registries.ENTITY_TYPE, id)); //an unknown tag is just empty until a datapack fills it
				continue;
			}
			if (!"minecraft".equals(id.getNamespace()) && !ModList.get().isLoaded(id.getNamespace())) {
				continue; //a mod that is not installed, as the registry files do
			}
			if (!BuiltInRegistries.ENTITY_TYPE.containsKey(id) && !AWEntityRegistry.LEGACY_ENTITY_IDS.containsValue(id)) {
				warn("Config {}: no entity type \"{}\", skipped", key, id);
				continue;
			}
			ids.add(id.toString());
		}
		return new Parsed(Set.copyOf(ids), List.copyOf(tags));
	}

	private static void warn(String format, String key, Object entry) {
		AncientWarfareNPC.LOG.warn(format, key, entry);
		lastWarnings.add(format.replaceFirst("\\{}", java.util.regex.Matcher.quoteReplacement(key)).replaceFirst("\\{}", java.util.regex.Matcher.quoteReplacement(String.valueOf(entry))));
	}
}
