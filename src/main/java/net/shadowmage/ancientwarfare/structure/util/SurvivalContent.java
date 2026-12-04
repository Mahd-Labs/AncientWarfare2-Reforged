package net.shadowmage.ancientwarfare.structure.util;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.core.NonNullList;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.shadowmage.ancientwarfare.core.util.InventoryTools;
import net.shadowmage.ancientwarfare.core.util.MathUtils;
import net.shadowmage.ancientwarfare.structure.api.TemplateRuleBlock;
import net.shadowmage.ancientwarfare.structure.config.AWStructureStatics;
import net.shadowmage.ancientwarfare.structure.registry.ContentMap;
import net.shadowmage.ancientwarfare.structure.registry.StructureBlockRegistry;
import net.shadowmage.ancientwarfare.structure.template.StructureTemplate;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/*
 * Content mapping P6: survival builds store their picks. The drafting station picks
 * the stand-in of every tier 2 or 3 class of its template once, when the template is chosen (keyed on the world seed, the
 * template name and the class, with content_mod_priority first: a survival build has no origin yet). The picks go into
 * the station, the structure builder item and the builder's save, so its resource list, the builder's preview and the
 * blocks it places all name the same stand-in, and a pack change during the build does not mix mods: a picked block
 * that no longer exists is left out, a newly installed mod is not taken.
 *
 * The tag: "rules" {rule number: {"class", "key": long, "members": [{"id", "weight"}], "properties"}}. Each rule keeps its
 * own members: old ids of one class can have different stand-ins ("for" members, blend_by_id), and its candidate is
 * taken from its own list with the class's key, as world gen does (ContentPicker.pick per rule). A blend member is
 * chosen per template position, so the station, the preview and the builder agree.
 */
public class SurvivalContent {
	private SurvivalContent() {}

	public static final String TAG = "contentPicks";
	private static final String RULES = "rules";

	/* the picks of a template's tier 2 and 3 rules; an empty tag when it has none */
	public static CompoundTag choose(StructureTemplate template, @Nullable Level level) {
		CompoundTag tag = new CompoundTag();
		CompoundTag rules = new CompoundTag();
		long seed = level == null ? 0L : ContentPicker.worldSeed(level);
		for (Map.Entry<Integer, TemplateRuleBlock> entry : template.getBlockRules().entrySet()) {
			TemplateRuleBlock rule = entry.getValue();
			ContentPicker.Choice choice = rule == null ? null : rule.getContentChoice();
			if (choice == null) {
				continue;
			}
			long key = ContentPicker.key(seed, template.name, BlockPos.ZERO, choice.cls());
			ContentMap.Candidate candidate = ContentPicker.candidate(choice, key, AWStructureStatics.contentModPriority);
			ListTag members = new ListTag();
			for (ContentMap.Member member : candidate.members()) {
				CompoundTag m = new CompoundTag();
				m.putString("id", member.id());
				m.putInt("weight", member.weight());
				members.add(m);
			}
			CompoundTag r = new CompoundTag();
			r.putString("class", choice.cls());
			r.putLong("key", key);
			r.put("members", members);
			CompoundTag properties = new CompoundTag();
			rule.getContentProperties().forEach(properties::putString);
			r.put("properties", properties);
			rules.put(Integer.toString(entry.getKey()), r);
		}
		if (!rules.isEmpty()) {
			tag.put(RULES, rules);
		}
		return tag;
	}

	public static boolean covers(@Nullable CompoundTag picks, int ruleNumber) {
		return picks != null && picks.getCompound(RULES).contains(Integer.toString(ruleNumber));
	}

	/*
	 * the stored stand-in of a rule at a template position (not rotated); null when the rule has no pick or its picked
	 * block is not installed any more
	 */
	@Nullable
	public static BlockState state(@Nullable CompoundTag picks, int ruleNumber, Vec3i templatePos) {
		if (!covers(picks, ruleNumber)) {
			return null;
		}
		CompoundTag rule = picks.getCompound(RULES).getCompound(Integer.toString(ruleNumber));
		ListTag members = rule.getList("members", Tag.TAG_COMPOUND);
		if (members.isEmpty()) {
			return null;
		}
		String id = members.getCompound(0).getString("id");
		if (members.size() > 1) {
			int total = 0;
			for (int i = 0; i < members.size(); i++) {
				total += members.getCompound(i).getInt("weight");
			}
			long roll = Math.floorMod(ContentPicker.mixPublic(rule.getLong("key") ^ ContentPicker.mixPublic(MathUtils.toLong(templatePos))), (long) Math.max(1, total));
			for (int i = 0; i < members.size(); i++) {
				roll -= members.getCompound(i).getInt("weight");
				if (roll < 0) {
					id = members.getCompound(i).getString("id");
					break;
				}
			}
		}
		ResourceLocation key = ResourceLocation.tryParse(id);
		if (key == null || !BuiltInRegistries.BLOCK.containsKey(key)) {
			return null;
		}
		Map<String, String> properties = new HashMap<>();
		CompoundTag props = rule.getCompound("properties");
		props.getAllKeys().forEach(k -> properties.put(k, props.getString(k)));
		return ContentPicker.state(id, properties);
	}

	/* the items the stored stand-ins of a template take, compacted */
	public static List<ItemStack> resources(StructureTemplate template, @Nullable CompoundTag picks) {
		NonNullList<ItemStack> stacks = NonNullList.create();
		if (picks == null || picks.isEmpty()) {
			return stacks;
		}
		Vec3i size = template.getSize();
		for (BlockPos pos : BlockPos.betweenClosed(0, 0, 0, size.getX() - 1, size.getY() - 1, size.getZ() - 1)) {
			template.getRuleAt(pos).ifPresent(rule -> {
				BlockState state = state(picks, rule.ruleNumber, pos);
				if (state != null) {
					StructureBlockRegistry.getItemStackFrom(state).ifPresent(stacks::add);
				}
			});
		}
		return new ArrayList<>(InventoryTools.compactStackList(stacks));
	}
}
