package net.shadowmage.ancientwarfare.structure.util;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.block.state.properties.Property;
import net.neoforged.neoforge.common.Tags;
import net.shadowmage.ancientwarfare.structure.registry.ContentMap;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

/*
 * Content mapping tiers 2 and 3 for blocks (P2). A block of a template whose id does not exist
 * and has no installed tier 1 id takes a stand-in of its row's class: the first tier (2: other current mods, 3:
 * vanilla) with an installed candidate for that old id. Which tier wins is fixed at the bind pass. Which candidate of
 * the tier, and which member of a blend, is picked when the structure is placed:
 * - one candidate per class per structure, keyed on the world seed, the template name, the structure's origin (a town's
 *   centre for every piece of a town) and the class; a mod of content_mod_priority wins over the seeded pick;
 * - a blend member per block position, with the same key and the position.
 * The same world seed, mods and origin always give the same blocks.
 */
public class ContentPicker {
	private ContentPicker() {}

	public static final String NO_STAND_IN = "no stand-in installed";

	/*
	 * the bound stand-ins of one old block id: its class, the winning tier and that tier's candidates for the id (only
	 * the members that stand for it)
	 */
	public record Choice(String cls, int tier, List<ContentMap.Candidate> candidates) {}

	/*
	 * the shared block properties copied from the old block by name; age is scaled
	 */
	private static final Set<String> COPIED = Set.of("facing", "axis", "half", "waterlogged", "layers");
	/* 1.12 crops (BlockCrops) grow from age 0 to 7 */
	static final int OLD_AGE_MAX = 7;

	@Nullable
	public static Choice choose(String oldId, ContentMap.BlockClass cls, Predicate<String> exists, Predicate<String> valuable) {
		List<ContentMap.Tier> tiers = new ArrayList<>(cls.tiers());
		tiers.sort(Comparator.comparingInt(ContentMap.Tier::tier));
		for (ContentMap.Tier tier : tiers) {
			if (tier.tier() >= 3 && !cls.safeTier3()) {
				continue;
			}
			List<ContentMap.Candidate> installed = new ArrayList<>();
			for (ContentMap.Candidate candidate : tier.candidates()) {
				List<ContentMap.Member> members = membersFor(oldId, candidate);
				if (members.isEmpty() || !members.stream().allMatch(m -> exists.test(m.id()))) {
					continue;
				}
				if (cls.valueRule() && members.stream().anyMatch(m -> valuable.test(m.id()))) {
					continue;
				}
				installed.add(new ContentMap.Candidate(candidate.rank(), candidate.mod(), candidate.mode(), members));
			}
			if (!installed.isEmpty()) {
				installed.sort(Comparator.comparingInt(ContentMap.Candidate::rank));
				return new Choice(cls.name(), tier.tier(), List.copyOf(installed));
			}
		}
		return null;
	}

	private static List<ContentMap.Member> membersFor(String oldId, ContentMap.Candidate candidate) {
		boolean anyFor = candidate.members().stream().anyMatch(m -> !m.forIds().isEmpty());
		if (!anyFor) {
			return candidate.members();
		}
		if ("blend_by_id".equals(candidate.mode())) {
			return candidate.members().stream().filter(m -> m.forIds().contains(oldId)).toList();
		}
		return candidate.members().stream().anyMatch(m -> m.forIds().contains(oldId)) ? candidate.members() : List.of();
	}

	/*
	 * the treasure value rule: an ore or a storage block (gold, iron, raw ore blocks...) is never a stand-in of a class
	 * with the value rule
	 */
	public static Predicate<String> valuable() {
		return id -> {
			ResourceLocation key = ResourceLocation.tryParse(id);
			if (key == null || !BuiltInRegistries.BLOCK.containsKey(key)) {
				return false;
			}
			var holder = BuiltInRegistries.BLOCK.get(key).builtInRegistryHolder();
			return holder.is(Tags.Blocks.ORES) || holder.is(Tags.Blocks.STORAGE_BLOCKS);
		};
	}

	public static long key(long worldSeed, String template, BlockPos origin, String cls) {
		long h = mix(worldSeed);
		h = mix(h ^ template.toLowerCase(Locale.ROOT).hashCode());
		h = mix(h ^ origin.asLong());
		return mix(h ^ cls.hashCode());
	}

	public static long worldSeed(Level world) {
		return world instanceof ServerLevel server ? server.getSeed() : 0L;
	}

	/*
	 * the block id for one position: the structure's candidate (priority mod first, else seeded), then a blend member
	 * by weight, seeded with the position
	 */
	public static String pick(Choice choice, long key, BlockPos pos, List<String> priority) {
		ContentMap.Candidate candidate = candidate(choice, key, priority);
		List<ContentMap.Member> members = candidate.members();
		if (members.size() == 1) {
			return members.get(0).id();
		}
		int total = members.stream().mapToInt(ContentMap.Member::weight).sum();
		long roll = Math.floorMod(mix(key ^ mix(pos.asLong())), (long) total);
		for (ContentMap.Member member : members) {
			roll -= member.weight();
			if (roll < 0) {
				return member.id();
			}
		}
		return members.get(members.size() - 1).id();
	}

	/* the structure's candidate of a class: a mod of content_mod_priority first, else seeded with the key */
	public static ContentMap.Candidate candidate(Choice choice, long key, List<String> priority) {
		ContentMap.Candidate candidate = null;
		for (String mod : priority) {
			for (ContentMap.Candidate c : choice.candidates()) {
				if (c.mod().equalsIgnoreCase(mod.trim())) {
					candidate = c;
					break;
				}
			}
			if (candidate != null) {
				break;
			}
		}
		if (candidate == null) {
			candidate = choice.candidates().get((int) Math.floorMod(mix(key), (long) choice.candidates().size()));
		}
		return candidate;
	}

	static long mixPublic(long z) {
		return mix(z);
	}

	/*
	 * the stand-in's state: facing, axis, half, waterlogged and layers copied when it has them, age scaled from the 1.12
	 * range to its own; other old properties (part, occupied, variant...) are dropped
	 */
	public static BlockState state(String blockId, Map<String, String> oldProperties) {
		Map<String, String> copied = new HashMap<>();
		oldProperties.forEach((k, v) -> {
			if (COPIED.contains(k)) {
				copied.put(k, v);
			}
		});
		BlockState state = ContentResolver.lenientState(blockId, copied, new ArrayList<>());
		//a 1.12 lantern or torch names the side away from its support: facing=down hung from the block above (my
		//reading of the 1.12 torch convention); the stand-in hangs when it can
		if ("down".equals(oldProperties.get("facing")) && state.getBlock().getStateDefinition().getProperty("hanging") instanceof net.minecraft.world.level.block.state.properties.BooleanProperty hanging) {
			state = state.setValue(hanging, true);
		}
		String age = oldProperties.get("age");
		if (age != null) {
			Property<?> property = state.getBlock().getStateDefinition().getProperty("age");
			if (property instanceof IntegerProperty ageProperty) {
				try {
					int max = ageProperty.getPossibleValues().stream().mapToInt(Integer::intValue).max().orElse(0);
					int old = Math.max(0, Math.min(OLD_AGE_MAX, Integer.parseInt(age.trim())));
					state = state.setValue(ageProperty, Math.round(old * max / (float) OLD_AGE_MAX));
				}
				catch (NumberFormatException ignored) {
					//not a number: the stand-in's default age
				}
			}
		}
		return state;
	}

	private static long mix(long z) {
		z += 0x9E3779B97F4A7C15L;
		z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
		z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
		return z ^ (z >>> 31);
	}
}
