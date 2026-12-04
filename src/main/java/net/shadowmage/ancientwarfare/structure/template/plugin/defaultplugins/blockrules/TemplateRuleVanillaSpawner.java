package net.shadowmage.ancientwarfare.structure.template.plugin.defaultplugins.blockrules;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

import java.util.stream.StreamSupport;

import static net.shadowmage.ancientwarfare.npc.event.EventHandler.NO_SPAWN_PREVENTION_TAG;

public class TemplateRuleVanillaSpawner extends TemplateRuleBlockTile<net.minecraft.world.level.block.entity.SpawnerBlockEntity> {
	public static final String PLUGIN_NAME = "vanillaSpawner";
	private static final String SPAWN_DATA_TAG = "SpawnData";
	private static final String TAGS_TAG = "Tags";

	public TemplateRuleVanillaSpawner(Level world, BlockPos pos, BlockState state, int turns) {
		super(world, pos, state, turns);
		if (tag.contains(SPAWN_DATA_TAG)) {
			CompoundTag compound = tag.getCompound(SPAWN_DATA_TAG);
			compound.put(TAGS_TAG, getTags(compound));
		}
		if (tag.contains("SpawnPotentials")) {
			ListTag spawnPotentials = tag.getList("SpawnPotentials", Tag.TAG_COMPOUND);
			for (Tag tag : spawnPotentials) {
				CompoundTag compound = (CompoundTag) tag;
				compound.put(TAGS_TAG, getTags(compound));
			}
		}
	}

	private ListTag getTags(CompoundTag compound) {
		ListTag tags = compound.contains(TAGS_TAG) ? compound.getList(TAGS_TAG, Tag.TAG_STRING) : new ListTag();
		if (!hasNoSpawnPreventionTag(tags)) {
			tags.add(StringTag.valueOf(NO_SPAWN_PREVENTION_TAG));
		}
		return tags;
	}

	private boolean hasNoSpawnPreventionTag(ListTag tags) {
		return StreamSupport.stream(tags.spliterator(), false).anyMatch(n -> n.getAsString().equals(NO_SPAWN_PREVENTION_TAG));
	}

	public TemplateRuleVanillaSpawner() {
	}

	/*
	 * content mapping: the spawner's mob ids that do not exist take their tier 1 id, or a stand-in of their class (one
	 * per class per structure, the same as the template's entities); a stronger stand-in spawns fewer at a time
	 */
	private final java.util.Map<String, net.shadowmage.ancientwarfare.structure.util.ContentEntities.Binding> mobBindings = new java.util.HashMap<>();

	@Override
	public void bindContent(String templateName) {
		super.bindContent(templateName);
		mobBindings.clear();
		if (tag == null) {
			return;
		}
		java.util.Set<String> ids = new java.util.TreeSet<>();
		collectIds(tag.get(SPAWN_DATA_TAG), ids);
		collectIds(tag.get("SpawnPotentials"), ids);
		for (String id : ids) {
			if (!net.shadowmage.ancientwarfare.structure.util.ContentResolver.existsIn(net.shadowmage.ancientwarfare.structure.registry.ContentMap.Kind.ENTITY).test(id)) {
				net.shadowmage.ancientwarfare.structure.util.ContentEntities.Binding binding = net.shadowmage.ancientwarfare.structure.util.ContentEntities.bind(id, templateName);
				if (binding.mapped()) {
					mobBindings.put(id, binding);
				}
			}
		}
	}

	private static void collectIds(@javax.annotation.Nullable Tag tag, java.util.Set<String> ids) {
		if (tag instanceof CompoundTag compound) {
			for (String key : compound.getAllKeys()) {
				if (key.equals("id") && compound.get(key) instanceof StringTag id) {
					ids.add(id.getAsString().trim().toLowerCase(java.util.Locale.ROOT));
				} else {
					collectIds(compound.get(key), ids);
				}
			}
		} else if (tag instanceof ListTag list) {
			list.forEach(t -> collectIds(t, ids));
		}
	}

	/* the bound mob ids, read only (tests) */
	public java.util.Map<String, net.shadowmage.ancientwarfare.structure.util.ContentEntities.Binding> getMobBindings() {
		return java.util.Collections.unmodifiableMap(mobBindings);
	}

	@Override
	public CompoundTag dataForPlacement(@javax.annotation.Nullable net.shadowmage.ancientwarfare.structure.api.IStructureBuilder builder) {
		if (mobBindings.isEmpty()) {
			return tag;
		}
		CompoundTag data = tag.copy();
		int[] count = {data.contains("SpawnCount") ? data.getShort("SpawnCount") : 4};
		int before = count[0];
		replaceIds(data, builder, count);
		if (data.contains("SpawnCount") || count[0] != before) {
			data.putShort("SpawnCount", (short) count[0]);
			//BaseSpawner.load reads SpawnCount only together with the delays: the vanilla defaults when they are missing
			if (!data.contains("MinSpawnDelay")) {
				data.putShort("MinSpawnDelay", (short) 200);
				data.putShort("MaxSpawnDelay", (short) 800);
			}
		}
		return data;
	}

	private void replaceIds(Tag tag, @javax.annotation.Nullable net.shadowmage.ancientwarfare.structure.api.IStructureBuilder builder, int[] count) {
		if (tag instanceof CompoundTag compound) {
			for (String key : compound.getAllKeys()) {
				if (key.equals("id") && compound.get(key) instanceof StringTag id) {
					net.shadowmage.ancientwarfare.structure.util.ContentEntities.Binding binding = mobBindings.get(id.getAsString().trim().toLowerCase(java.util.Locale.ROOT));
					if (binding == null) {
						continue;
					}
					if (binding.tier1() != null) {
						compound.putString(key, binding.tier1());
					} else {
						long key2 = builder == null ? net.shadowmage.ancientwarfare.structure.util.ContentPicker.key(0L, "", BlockPos.ZERO, binding.choice().cls()) : builder.contentKey(binding.choice().cls());
						net.shadowmage.ancientwarfare.structure.registry.ContentMap.Member member = binding.member(key2);
						compound.putString(key, member.id());
						count[0] = Math.min(count[0], net.shadowmage.ancientwarfare.structure.util.ContentEntities.spawnCount(count[0], binding.old(), member.facts()));
					}
				} else {
					replaceIds(compound.get(key), builder, count);
				}
			}
		} else if (tag instanceof ListTag list) {
			list.forEach(t -> replaceIds(t, builder, count));
		}
	}

	@Override
	public String getPluginName() {
		return PLUGIN_NAME;
	}
}
