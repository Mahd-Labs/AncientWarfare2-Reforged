package net.shadowmage.ancientwarfare.structure.util;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.shadowmage.ancientwarfare.structure.registry.ContentMap;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;

/*
 * Content mapping P3, entities. An entity of a template whose id does not exist and
 * has no installed tier 1 id takes a stand-in of its row's class: tier 2 (other current mods) before tier 3 (vanilla,
 * only for the safe classes). A candidate stands in only when
 * - it is not on the never list (ghast, giant, wither, ender dragon, warden);
 * - its role group is the old one's (boss, hostile, peaceful: passive, ambient, neutral, misc);
 * - its strength is within 2 of the old one's;
 * - its width and height are at most the old one's.
 * A fact that is not known (old or candidate) does not stop a candidate. Which candidate, and which member of a group,
 * is picked once per class per structure (ContentPicker.key). The stand-in keeps the old entity's name, persistence,
 * NoAI, equipment and tags, and its health up to its own maximum; everything else of the 1.12 data is dropped.
 */
public class ContentEntities {
	private ContentEntities() {}

	public static final Set<String> NEVER = Set.of("minecraft:ghast", "minecraft:giant", "minecraft:wither", "minecraft:ender_dragon", "minecraft:warden");
	public static final int STRENGTH_RANGE = 2;
	private static final Set<String> CARRIED = Set.of("CustomName", "CustomNameVisible", "PersistenceRequired", "NoAI", "HandItems", "ArmorItems", "HandDropChances", "ArmorDropChances", "Tags", "Health");

	public record Removed(String id, String why) {}

	/*
	 * one old entity id bound: tier 1 (tier1 set), tiers 2 and 3 (choice set), or skipped; recorded in the report
	 */
	public record Binding(ContentResolver.Result result, @Nullable String tier1, @Nullable ContentPicker.Choice choice, ContentMap.EntityFacts old) {
		public boolean mapped() {
			return tier1 != null || choice != null;
		}

		/* the id to place in a structure, or null for the old id */
		@Nullable
		public ContentMap.Member member(long key) {
			return choice == null ? null : pick(choice, key, net.shadowmage.ancientwarfare.structure.config.AWStructureStatics.contentModPriority);
		}
	}

	public static Binding bind(String id, String templateName) {
		return bind(id, templateName, ContentResolver.existsIn(ContentMap.Kind.ENTITY));
	}

	/* exists: whether an entity id is registered (the registry; tests add ids of mods the test server does not have) */
	public static Binding bind(String id, String templateName, Predicate<String> exists) {
		String name = id.trim().toLowerCase(java.util.Locale.ROOT);
		ContentResolver.Result result = ContentResolver.resolve(ContentMap.Kind.ENTITY, name, exists, ContentMap.rows(ContentMap.Kind.ENTITY), net.shadowmage.ancientwarfare.structure.config.AWStructureStatics.contentMappingEnabled);
		ContentMap.EntityFacts old = ContentMap.entityFacts(name);
		String tier1 = null;
		ContentPicker.Choice choice = null;
		if (result.source() == ContentResolver.Source.TIER1) {
			tier1 = result.id();
		} else if (result.source() == ContentResolver.Source.SKIPPED && (ContentResolver.NO_TIER1.equals(result.reason()) || result.reason().startsWith(ContentResolver.TIER1_MISSING))) {
			ContentMap.Row row = ContentMap.rows(ContentMap.Kind.ENTITY).get(name);
			ContentMap.BlockClass cls = row == null ? null : ContentMap.entityClasses().get(row.cls());
			if (cls != null) {
				List<Removed> removed = new ArrayList<>();
				choice = choose(name, cls, old, exists, removed);
				String removedText = removed.isEmpty() ? "" : ", refused: " + removed.stream().distinct().map(r -> r.id() + " (" + r.why() + ")").collect(java.util.stream.Collectors.joining(", "));
				if (choice == null) {
					result = new ContentResolver.Result(name, ContentResolver.Source.SKIPPED, ContentPicker.NO_STAND_IN + " (" + cls.name() + removedText + ")");
				} else {
					String ids = choice.candidates().stream().flatMap(c -> c.members().stream()).map(ContentMap.Member::id).collect(java.util.stream.Collectors.joining(" or "));
					result = new ContentResolver.Result(ids, choice.tier() == 2 ? ContentResolver.Source.TIER2 : ContentResolver.Source.TIER3, cls.name() + removedText);
				}
			}
		}
		ContentReport.INSTANCE.record(ContentMap.Kind.ENTITY, name, result, templateName);
		return new Binding(result, tier1, choice, old);
	}

	@Nullable
	public static ContentPicker.Choice choose(String oldId, ContentMap.BlockClass cls, ContentMap.EntityFacts old, Predicate<String> exists, List<Removed> removed) {
		List<ContentMap.Tier> tiers = new ArrayList<>(cls.tiers());
		tiers.sort(Comparator.comparingInt(ContentMap.Tier::tier));
		for (ContentMap.Tier tier : tiers) {
			if (tier.tier() >= 3 && !cls.safeTier3()) {
				continue;
			}
			List<ContentMap.Candidate> installed = new ArrayList<>();
			for (ContentMap.Candidate candidate : tier.candidates()) {
				List<ContentMap.Member> members = new ArrayList<>();
				for (ContentMap.Member member : membersFor(oldId, candidate)) {
					String why = refusal(member, old);
					if (why != null) {
						removed.add(new Removed(member.id(), why));
					} else if (exists.test(member.id())) {
						members.add(member);
					}
				}
				if (!members.isEmpty()) {
					installed.add(new ContentMap.Candidate(candidate.rank(), candidate.mod(), candidate.mode(), members));
				}
			}
			if (!installed.isEmpty()) {
				installed.sort(Comparator.comparingInt(ContentMap.Candidate::rank));
				return new ContentPicker.Choice(cls.name(), tier.tier(), List.copyOf(installed));
			}
		}
		return null;
	}

	/*
	 * entity groups: a member stands for its own old ids ("for"); a member with no "for" stands for every id of the class.
	 * Unlike a block blend, an entity group does not need all its members installed: one is picked per structure.
	 */
	private static List<ContentMap.Member> membersFor(String oldId, ContentMap.Candidate candidate) {
		return candidate.members().stream().filter(m -> m.forIds().isEmpty() || m.forIds().contains(oldId)).toList();
	}

	@Nullable
	static String refusal(ContentMap.Member member, ContentMap.EntityFacts old) {
		return refusal(member, old, net.shadowmage.ancientwarfare.structure.config.AWStructureStatics.contentSizeMargin);
	}

	/* why a member may not stand in for the old creature, or null; margin: content_size_margin */
	@Nullable
	public static String refusal(ContentMap.Member member, ContentMap.EntityFacts old, double margin) {
		ContentMap.EntityFacts facts = member.facts();
		if (NEVER.contains(member.id())) {
			return "never list";
		}
		if (!old.role().isEmpty() && !facts.role().isEmpty() && !group(old.role()).equals(group(facts.role()))) {
			return "role " + facts.role() + " for " + old.role();
		}
		if (old.strength() >= 0 && facts.strength() >= 0 && Math.abs(old.strength() - facts.strength()) > STRENGTH_RANGE) {
			return "strength " + facts.strength() + " for " + old.strength();
		}
		if (old.width() > 0 && facts.width() > 0 && (facts.width() > old.width() + margin + 1e-6 || facts.height() > old.height() + margin + 1e-6)) {
			return "size " + facts.width() + "x" + facts.height() + " over " + old.width() + "x" + old.height();
		}
		return null;
	}

	static String group(String role) {
		return switch (role) {
			case "boss" -> "boss";
			case "hostile" -> "hostile";
			default -> "peaceful";
		};
	}

	public static boolean peaceful(ContentMap.EntityFacts old) {
		return !old.role().isEmpty() && group(old.role()).equals("peaceful");
	}

	/* the member picked for the structure: one per class per structure, a priority mod first */
	public static ContentMap.Member pick(ContentPicker.Choice choice, long key, List<String> priority) {
		String id = ContentPicker.pick(choice, key, net.minecraft.core.BlockPos.ZERO, priority);
		for (ContentMap.Candidate candidate : choice.candidates()) {
			for (ContentMap.Member member : candidate.members()) {
				if (member.id().equals(id)) {
					return member;
				}
			}
		}
		throw new IllegalStateException(id);
	}

	/* the old entity data a stand-in keeps */
	public static CompoundTag carried(CompoundTag old) {
		CompoundTag kept = new CompoundTag();
		for (String key : CARRIED) {
			Tag value = old.get(key);
			if (value != null) {
				kept.put(key, value.copy());
			}
		}
		return kept;
	}

	/* after load: health up to the stand-in's maximum; a stand-in of a peaceful old entity stays where it was put */
	public static void afterLoad(Entity entity, CompoundTag kept, boolean peaceful) {
		if (entity instanceof LivingEntity living && kept.contains("Health")) {
			living.setHealth(Math.min(kept.getFloat("Health"), living.getMaxHealth()));
		}
		if (peaceful && entity instanceof Mob mob) {
			mob.setPersistenceRequired();
		}
	}

	/* fewer spawns from a stronger stand-in: count * old / new strength, rounded down, at least 1 */
	public static int spawnCount(int count, ContentMap.EntityFacts old, ContentMap.EntityFacts now) {
		if (old.strength() <= 0 || now.strength() <= old.strength()) {
			return count;
		}
		return Math.max(1, count * old.strength() / now.strength());
	}
}
