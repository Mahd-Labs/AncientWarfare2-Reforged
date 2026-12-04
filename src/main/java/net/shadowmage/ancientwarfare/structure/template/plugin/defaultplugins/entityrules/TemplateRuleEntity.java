package net.shadowmage.ancientwarfare.structure.template.plugin.defaultplugins.entityrules;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.shadowmage.ancientwarfare.core.util.BlockTools;
import net.shadowmage.ancientwarfare.structure.AncientWarfareStructure;
import net.shadowmage.ancientwarfare.structure.api.IStructureBuilder;
import net.shadowmage.ancientwarfare.structure.api.TemplateRuleEntityBase;

import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.Optional;

import static net.shadowmage.ancientwarfare.npc.event.EventHandler.NO_SPAWN_PREVENTION_TAG;

public class TemplateRuleEntity<T extends Entity> extends TemplateRuleEntityBase {
	public static final String PLUGIN_NAME = "entity";
	private CompoundTag tag;

	public ResourceLocation registryName;
	public float xOffset;
	public float zOffset;
	public float yOffset;
	public float rotation;

	public TemplateRuleEntity() {
		super();
	}

	public TemplateRuleEntity(Level world, T entity, int turns, int x, int y, int z) {
		super();

		registryName = net.shadowmage.ancientwarfare.structure.util.EntityHelper.getId(entity);

		rotation = (entity.getYRot() + 90.f * turns) % 360.f;
		float x1 = (float) (entity.getX() % 1.d);
		float z1 = (float) (entity.getZ() % 1.d);
		if (x1 < 0) {
			x1++;
		}
		if (z1 < 0) {
			z1++;
		}
		xOffset = BlockTools.rotateFloatX(x1, z1, turns);
		zOffset = BlockTools.rotateFloatZ(x1, z1, turns);
		yOffset = (float) (entity.getY() % 1d);

		tag = entity.saveWithoutId(new CompoundTag());
		tag.remove("UUIDMost");
		tag.remove("UUIDLeast");
	}

	@Override
	public void handlePlacement(Level world, int turns, BlockPos pos, IStructureBuilder builder) {
		createEntity(world, turns, pos, builder).ifPresent(world::addFreshEntity);
	}

	//Port addition: 1.12 item stacks / uuids / custom names of original templates are upgraded on first use (see TemplateRuleBlockTile)
	private boolean legacyDataUpgraded = true;

	private Optional<T> createEntity(Level world, int turns, BlockPos pos, @javax.annotation.Nullable IStructureBuilder builder) {
		if (!legacyDataUpgraded && tag != null) {
			net.shadowmage.ancientwarfare.structure.util.LegacyItemStacks.upgradeNbt(tag);
		}
		legacyDataUpgraded = true;
		//noinspection unchecked
		net.shadowmage.ancientwarfare.structure.registry.ContentMap.Member standIn = binding == null ? null : binding.member(builder == null ? net.shadowmage.ancientwarfare.structure.util.ContentPicker.key(0L, "", BlockPos.ZERO, binding.choice().cls()) : builder.contentKey(binding.choice().cls()));
		T e = (T) net.shadowmage.ancientwarfare.structure.util.EntityHelper.createEntity(standIn == null ? getBoundEntityId() : ResourceLocation.parse(standIn.id()), world);
		if (e == null) {
			AncientWarfareStructure.LOG.debug("Could not create entity for name: {} Entity skipped during structure creation.", registryName);
			return Optional.empty();
		}
		ResourceLocation placedId = standIn == null ? net.shadowmage.ancientwarfare.structure.util.EntityHelper.upgradeId(getBoundEntityId()) : ResourceLocation.parse(standIn.id());
		CompoundTag entityNBT = placementData(placedId, pos, turns);
		if (standIn != null) {
			//content mapping tiers 2 and 3: a fresh stand-in with the old name, persistence, NoAI, equipment and health
			entityNBT = net.shadowmage.ancientwarfare.structure.util.ContentEntities.carried(entityNBT);
		}
		removeNonExistentAttributes(e, entityNBT);

		e.load(entityNBT);
		if (standIn != null) {
			net.shadowmage.ancientwarfare.structure.util.ContentEntities.afterLoad(e, entityNBT, net.shadowmage.ancientwarfare.structure.util.ContentEntities.peaceful(binding.old()));
		}
		updateEntityOnPlacement(turns, pos, e);
		addNoSpawnPreventionTag(e);
		return Optional.of(e);
	}

	private void removeNonExistentAttributes(T e, CompoundTag entityNBT) {
		if (e instanceof LivingEntity) {
			LivingEntity living = (LivingEntity) e;
			ListTag attributes = entityNBT.getList("Attributes", Tag.TAG_COMPOUND);
			Iterator<Tag> it = attributes.iterator();
			while(it.hasNext()) {
				Tag nbt = it.next();
				if (nbt.getId() == Tag.TAG_COMPOUND) {
					CompoundTag attribute = (CompoundTag) nbt;
					if (!net.minecraft.core.registries.BuiltInRegistries.ATTRIBUTE.getHolder(net.minecraft.resources.ResourceLocation.tryParse(attribute.getString("Name") == null ? "" : attribute.getString("Name").toLowerCase(java.util.Locale.ROOT))).map(h -> living.getAttributes().hasAttribute(h)).orElse(false)) {
						it.remove();
					}
				}
			}
		}
	}

	private void addNoSpawnPreventionTag(T e) {
		if (e instanceof Enemy) {
			e.getTags().add(NO_SPAWN_PREVENTION_TAG);
		}
	}

	/*
	 * the data loaded into the entity placed as placedId: the rule's data, with the 1.12 data of other mods that their
	 * current version reads differently upgraded (a copy then: the rule's own data stays as stored)
	 */
	public CompoundTag placementData(ResourceLocation placedId, BlockPos pos, int turns) {
		CompoundTag data = getEntityNBT(pos, turns);
		if (data != null && !placedId.equals(registryName)) {
			data = data.copy();
			net.shadowmage.ancientwarfare.structure.util.LegacyModEntityData.upgrade(placedId.toString(), data);
		}
		return data;
	}

	@SuppressWarnings("unused") //parameters used in overrides
	protected CompoundTag getEntityNBT(BlockPos pos, int turns) {
		return tag;
	}

	protected void updateEntityOnPlacement(int turns, BlockPos pos, T e) {
		e.absMoveTo(pos.getX() + BlockTools.rotateFloatX(xOffset, zOffset, turns), pos.getY() + yOffset,
				pos.getZ() + BlockTools.rotateFloatZ(xOffset, zOffset, turns), (rotation + 90.f * turns) % 360.f, 0);
	}

	@Override
	public void writeRuleData(CompoundTag tag) {
		super.writeRuleData(tag);
		tag.putString("mobID", registryName.toString());
		tag.putFloat("xOffset", xOffset);
		tag.putFloat("yOffset", yOffset);
		tag.putFloat("zOffset", zOffset);
		tag.putFloat("rotation", rotation);
		tag.put("entityData", this.tag);
	}

	@Override
	public void parseRule(CompoundTag tag) {
		super.parseRule(tag);
		registryName = ResourceLocation.parse(tag.getString("mobID"));
		boundName = null;
		binding = null;
		xOffset = tag.getFloat("xOffset");
		yOffset = tag.getFloat("yOffset");
		zOffset = tag.getFloat("zOffset");
		rotation = tag.getFloat("rotation");
		this.tag = tag.getCompound("entityData");
		legacyDataUpgraded = !isLegacyData();
	}

	/* the entity placed for this rule: the rule's own id, or the id of its content_map row (bind pass) */
	private ResourceLocation boundName;

	/* the rule's stored entity data, read only (the bind pass lists the item ids in it) */
	public CompoundTag getStoredEntityData() {
		return tag;
	}

	public ResourceLocation getBoundEntityId() {
		return boundName == null ? registryName : boundName;
	}

	public void bindContent(String templateName) {
		if (registryName == null) {
			return;
		}
		net.shadowmage.ancientwarfare.structure.util.ContentEntities.Binding bound = net.shadowmage.ancientwarfare.structure.util.ContentEntities.bind(registryName.toString(), templateName);
		boundName = bound.tier1() == null ? null : ResourceLocation.parse(bound.tier1());
		binding = bound.choice() == null ? null : bound;
	}

	/* tiers 2 and 3: the stand-ins of the old id's class, one picked per structure at placement */
	@javax.annotation.Nullable
	private net.shadowmage.ancientwarfare.structure.util.ContentEntities.Binding binding;

	@javax.annotation.Nullable
	public net.shadowmage.ancientwarfare.structure.util.ContentEntities.Binding getContentBinding() {
		return binding;
	}

	@Override
	public String getPluginName() {
		return PLUGIN_NAME;
	}

	@Override
	public boolean shouldPlaceOnBuildPass(Level world, int turns, BlockPos pos, int buildPass) {
		return buildPass == 3;
	}

	@Override
	public List<ItemStack> getResources() {
		return Collections.emptyList();
	}
}
