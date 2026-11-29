package net.shadowmage.ancientwarfare.structure.util;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;

import javax.annotation.Nullable;

/*
 * Port notes: 1.12 EntityList.createEntityByIDFromName / EntityRegistry lookups.
 */
public class EntityHelper {
	private EntityHelper() {}

	private static final java.util.Map<String, String> RENAMED = new java.util.HashMap<>();

	static {
		RENAMED.put("zombie_pigman", "zombified_piglin");
		RENAMED.put("evocation_illager", "evoker");
		RENAMED.put("vindication_illager", "vindicator");
		RENAMED.put("illusion_illager", "illusioner");
		RENAMED.put("villager_golem", "iron_golem");
		RENAMED.put("snowman", "snow_golem");
		RENAMED.put("ender_crystal", "end_crystal");
		RENAMED.put("evocation_fangs", "evoker_fangs");
		RENAMED.put("xp_orb", "experience_orb");
		RENAMED.put("xp_bottle", "experience_bottle");
		RENAMED.put("fireworks_rocket", "firework_rocket");
		RENAMED.put("commandblock_minecart", "command_block_minecart");
	}

	/*
	 * Port addition: entity ids of original (1.12) templates and spawner settings. The five 1.12 Ancient Warfare mod
	 * ids are folded into "ancientwarfare" (the entity names are unchanged), 1.12 vanilla ids that were renamed are
	 * mapped. Ids that exist are returned as they are.
	 */
	@Nullable
	public static ResourceLocation upgradeId(@Nullable ResourceLocation id) {
		if (id == null) {
			return null;
		}
		ResourceLocation resolved = resolve(id);
		if (resolved != null) {
			return resolved;
		}
		if (id.getNamespace().startsWith("ancientwarfare")) {
			ResourceLocation folded = ResourceLocation.fromNamespaceAndPath("ancientwarfare", id.getPath());
			resolved = resolve(folded);
			return resolved != null ? resolved : folded;
		}
		if (id.getNamespace().equals("minecraft") && RENAMED.containsKey(id.getPath())) {
			return ResourceLocation.withDefaultNamespace(RENAMED.get(id.getPath()));
		}
		return id;
	}

	@Nullable
	public static Entity createEntity(@Nullable ResourceLocation id, Level world) {
		if (id == null) {
			return null;
		}
		id = upgradeId(id);
		return BuiltInRegistries.ENTITY_TYPE.getOptional(id).map(type -> type.create(world)).orElse(null);
	}

	public static ResourceLocation getId(Entity entity) {
		return EntityType.getKey(entity.getType());
	}

	public static boolean exists(@Nullable ResourceLocation id) {
		return id != null && resolve(upgradeId(id)) != null;
	}

	/*
	 * The registered id for an id or a registry alias (NeoForge aliases: 1.0's dotted faction NPC ids), null when
	 * neither is registered. Registry.containsKey does not follow aliases, getOptional does.
	 */
	@Nullable
	public static ResourceLocation resolve(@Nullable ResourceLocation id) {
		if (id == null) {
			return null;
		}
		if (BuiltInRegistries.ENTITY_TYPE.containsKey(id)) {
			return id;
		}
		return BuiltInRegistries.ENTITY_TYPE.getOptional(id).map(BuiltInRegistries.ENTITY_TYPE::getKey).orElse(null);
	}
}
