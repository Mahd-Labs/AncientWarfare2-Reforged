package net.shadowmage.ancientwarfare.structure.util;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.neoforged.neoforge.common.Tags;
import net.shadowmage.ancientwarfare.structure.config.AWStructureStatics;
import net.shadowmage.ancientwarfare.structure.registry.ContentMap;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Predicate;

/*
 * Content mapping for item stacks of templates (P4). An item id that does not exist and has no
 * installed tier 1 id takes a stand-in of its row's item class: the first tier (2: other current mods, 3: vanilla) with
 * an installed candidate that passes the value rule:
 * - the stand-in's value class (junk, common, uncommon, rare, treasure) is at most the old item's (common when the old
 *   item's value is not known);
 * - nothing of value is ever a stand-in: ores, raw metals, ingots, nuggets, gems, storage blocks, enchanted books,
 *   experience, diamond and netherite gear and the rare finds of NEVER;
 * - in an armour slot of an entity only an item worn in that slot.
 * The stand-in is a plain stack of the new item: the old count (up to the new item's stack size), no other data of the
 * old mod (enchantments, damage, names). Items are resolved when the template's stack is first upgraded, which happens
 * once per template rule, so the pick is one per class (a mod of content_mod_priority first, else seeded on the class).
 *
 * A 1.12 spawn egg of an entity that does not exist goes through the entity rows (tier 1, then the entity class with
 * its checks, ContentEntities) and becomes that entity's own spawn egg; without one the stack is dropped.
 */
public class ContentItems {
	private ContentItems() {}

	public static final List<String> VALUES = List.of("junk", "common", "uncommon", "rare", "treasure");
	public static final Set<String> NEVER = Set.of("minecraft:enchanted_book", "minecraft:experience_bottle", "minecraft:totem_of_undying",
			"minecraft:heart_of_the_sea", "minecraft:nether_star", "minecraft:mace", "minecraft:heavy_core", "minecraft:trident", "minecraft:elytra",
			"minecraft:golden_apple", "minecraft:enchanted_golden_apple", "minecraft:ominous_bottle", "minecraft:trial_key", "minecraft:ominous_trial_key",
			"minecraft:echo_shard", "minecraft:nautilus_shell", "minecraft:dragon_egg", "minecraft:beacon");

	/* the item's slot when worn, null for an item that is not armour */
	@Nullable
	public static EquipmentSlot wornSlot(String itemId) {
		ResourceLocation key = ResourceLocation.tryParse(itemId);
		if (key == null || !BuiltInRegistries.ITEM.containsKey(key)) {
			return null;
		}
		Item item = BuiltInRegistries.ITEM.get(key);
		if (item instanceof net.minecraft.world.item.Equipable equipable && equipable.getEquipmentSlot().getType() == EquipmentSlot.Type.HUMANOID_ARMOR) {
			return equipable.getEquipmentSlot();
		}
		return null;
	}

	/* an item of value is never a stand-in */
	public static Predicate<String> valuable() {
		return id -> {
			if (NEVER.contains(id)) {
				return true;
			}
			ResourceLocation key = ResourceLocation.tryParse(id);
			if (key == null || !BuiltInRegistries.ITEM.containsKey(key)) {
				return false;
			}
			if (key.getPath().startsWith("diamond_") || key.getPath().startsWith("netherite_")) {
				return true;
			}
			var holder = BuiltInRegistries.ITEM.get(key).builtInRegistryHolder();
			return holder.is(Tags.Items.ORES) || holder.is(Tags.Items.RAW_MATERIALS) || holder.is(Tags.Items.INGOTS) || holder.is(Tags.Items.NUGGETS)
					|| holder.is(Tags.Items.GEMS) || holder.is(Tags.Items.STORAGE_BLOCKS);
		};
	}

	static int valueRank(String value) {
		return VALUES.indexOf(value.trim().toLowerCase(Locale.ROOT));
	}

	/*
	 * the installed stand-ins of the first tier that has one for the old id; refused members are added to removed
	 * (id and why). slot: the armour slot the stack is worn in, null for anywhere else.
	 */
	@Nullable
	public static ContentPicker.Choice choose(String oldId, ContentMap.BlockClass cls, String oldValue, @Nullable EquipmentSlot slot, Predicate<String> exists,
			Predicate<String> valuable, List<ContentEntities.Removed> removed) {
		List<ContentMap.Tier> tiers = new ArrayList<>(cls.tiers());
		tiers.sort(Comparator.comparingInt(ContentMap.Tier::tier));
		for (ContentMap.Tier tier : tiers) {
			if (tier.tier() >= 3 && !cls.safeTier3()) {
				continue;
			}
			List<ContentMap.Candidate> installed = new ArrayList<>();
			for (ContentMap.Candidate candidate : tier.candidates()) {
				List<ContentMap.Member> members = new ArrayList<>();
				for (ContentMap.Member member : candidate.members()) {
					if (!member.forIds().isEmpty() && !member.forIds().contains(oldId)) {
						continue;
					}
					String why = refusal(member, oldValue, slot, valuable);
					if (why != null) {
						removed.add(new ContentEntities.Removed(member.id(), why));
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

	@Nullable
	static String refusal(ContentMap.Member member, String oldValue, @Nullable EquipmentSlot slot, Predicate<String> valuable) {
		if (valuable.test(member.id())) {
			return "of value";
		}
		//an old item of unknown value counts as common: a stand-in worth more is refused
		String oldName = valueRank(oldValue) >= 0 ? oldValue : "common";
		int old = valueRank(oldName);
		int now = valueRank(member.value());
		if (now > old) {
			return "value " + member.value() + " for " + (oldName.equals(oldValue) ? oldValue : "unknown (common)");
		}
		if (slot != null && wornSlot(member.id()) != slot) {
			return "not worn on " + slot.getName();
		}
		return null;
	}

	/* an old item id resolved: exact, tier 1, a stand-in choice of its class (tiers 2 and 3) or skipped */
	public record Resolution(ContentResolver.Result result, @Nullable ContentPicker.Choice choice) {}

	/*
	 * the same answer for the dry run (bind pass, slot null) and for the stack when it is upgraded; not recorded
	 */
	public static Resolution resolve(String oldId, @Nullable EquipmentSlot slot) {
		String name = oldId.trim().toLowerCase(Locale.ROOT);
		ContentResolver.Result result = ContentResolver.resolve(ContentMap.Kind.ITEM, name);
		if (result.source() != ContentResolver.Source.SKIPPED || !(ContentResolver.NO_TIER1.equals(result.reason()) || result.reason().startsWith(ContentResolver.TIER1_MISSING))) {
			return new Resolution(result, null);
		}
		ContentMap.Row row = ContentMap.rows(ContentMap.Kind.ITEM).get(name);
		ContentMap.BlockClass cls = row == null ? null : ContentMap.itemClasses().get(row.cls());
		if (cls == null) {
			return new Resolution(result, null);
		}
		List<ContentEntities.Removed> removed = new ArrayList<>();
		ContentPicker.Choice choice = choose(name, cls, ContentMap.itemValue(name), slot, ContentResolver.existsIn(ContentMap.Kind.ITEM), valuable(), removed);
		String removedText = removed.isEmpty() ? "" : ", refused: " + removed.stream().distinct().map(r -> r.id() + " (" + r.why() + ")").collect(java.util.stream.Collectors.joining(", "));
		if (choice == null) {
			return new Resolution(new ContentResolver.Result(name, ContentResolver.Source.SKIPPED, ContentPicker.NO_STAND_IN + " (" + cls.name() + removedText + ")"), null);
		}
		String ids = choice.candidates().stream().flatMap(c -> c.members().stream()).map(ContentMap.Member::id).distinct().collect(java.util.stream.Collectors.joining(" or "));
		return new Resolution(new ContentResolver.Result(ids, choice.tier() == 2 ? ContentResolver.Source.TIER2 : ContentResolver.Source.TIER3, cls.name() + removedText), choice);
	}

	/* the stand-in's stack tag (1.21 form) for a choice: one pick per class, a priority mod first */
	public static CompoundTag standIn(ContentPicker.Choice choice, int count) {
		String picked = ContentPicker.pick(choice, ContentPicker.key(0L, "", BlockPos.ZERO, choice.cls()), BlockPos.ZERO, AWStructureStatics.contentModPriority);
		return plainStack(picked, count);
	}

	static CompoundTag plainStack(String itemId, int count) {
		Item item = BuiltInRegistries.ITEM.get(ResourceLocation.parse(itemId));
		CompoundTag tag = new CompoundTag();
		tag.putString("id", itemId);
		tag.putInt("count", Math.max(1, Math.min(count, item.getDefaultMaxStackSize())));
		return tag;
	}

	/*
	 * a 1.12 spawn egg ({id:"minecraft:spawn_egg",tag:{EntityTag:{id:..}}}) of an entity that does not exist: the egg of
	 * the entity it maps to (tier 1 or a stand-in of its class), or an empty tag when there is none (the stack is
	 * dropped). Null when the stack is no such egg (it is upgraded as before).
	 */
	@Nullable
	public static CompoundTag spawnEgg(CompoundTag legacyStack) {
		if (!"minecraft:spawn_egg".equals(legacyStack.getString("id"))) {
			return null;
		}
		CompoundTag entityTag = legacyStack.getCompound("tag").getCompound("EntityTag");
		if (!entityTag.contains("id", Tag.TAG_STRING)) {
			return null;
		}
		ResourceLocation entityId = EntityHelper.upgradeId(ResourceLocation.tryParse(entityTag.getString("id").toLowerCase(Locale.ROOT)));
		if (entityId == null || BuiltInRegistries.ENTITY_TYPE.containsKey(entityId)) {
			return null;
		}
		String template = ContentReport.currentTemplate();
		ContentEntities.Binding binding = ContentEntities.bind(entityId.toString(), template);
		String target = binding.tier1();
		if (target == null && binding.choice() != null) {
			target = binding.member(ContentPicker.key(0L, "", BlockPos.ZERO, binding.choice().cls())).id();
		}
		String egg = target == null ? null : target + "_spawn_egg";
		if (egg == null || !ContentResolver.existsIn(ContentMap.Kind.ITEM).test(egg)) {
			return new CompoundTag();
		}
		return plainStack(egg, legacyStack.getInt("Count"));
	}
}
