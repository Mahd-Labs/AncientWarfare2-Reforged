package net.shadowmage.ancientwarfare.structure.template.plugin.defaultplugins.blockrules;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Tuple;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.shadowmage.ancientwarfare.core.block.BlockRotationHandler;
import net.shadowmage.ancientwarfare.core.util.WorldTools;
import net.shadowmage.ancientwarfare.structure.AncientWarfareStructure;
import net.shadowmage.ancientwarfare.structure.api.IStructureBuilder;

import javax.annotation.Nullable;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.util.Arrays;
import java.util.Optional;

public class TemplateRuleBlockTile<T extends BlockEntity> extends TemplateRuleVanillaBlocks {
	private static final String FACING_TAG = "facing";
	public static final String PLUGIN_NAME = "blockTile";
	public CompoundTag tag;
	public Direction facing = null;


	public TemplateRuleBlockTile(Level world, BlockPos pos, BlockState state, int turns) {
		super(world, pos, state, turns);
		WorldTools.getTile(world, pos).ifPresent(t -> {
			tag = t.saveWithFullMetadata(world.registryAccess());
			tag.remove("x");
			tag.remove("y");
			tag.remove("z");
			if (t instanceof BlockRotationHandler.IRotatableTile) {
				facing = rotateFacing(turns, ((BlockRotationHandler.IRotatableTile) t).getPrimaryFacing());
			}
		});

	}

	private Direction rotateFacing(int turns, Direction o) {
		if (o.getAxis() != Direction.Axis.Y) {
			for (int i = 0; i < turns; i++) {
				o = o.getClockWise();
			}
		}
		return o;
	}

	public TemplateRuleBlockTile() {
		super();
	}

	/*
	 * Port addition: 1.12 item stacks / uuids / custom names in the tile data of original templates are upgraded the
	 * first time the rule is placed (not while the templates are parsed: the data fixers are slow)
	 */
	private boolean legacyDataUpgraded = true;

	/* Port addition: for subclasses that convert the 1.12 tile data themselves */
	protected void markTileDataUpgraded() {
		legacyDataUpgraded = true;
	}

	/* the rule's stored tile data, read only (the bind pass lists the item ids in it) */
	public java.util.List<CompoundTag> getStoredData() {
		return tag == null ? new java.util.ArrayList<>() : new java.util.ArrayList<>(java.util.List.of(tag));
	}

	/* the stored tile data is 1.12 data still to be upgraded at the first placement */
	protected boolean legacyDataPending() {
		return !legacyDataUpgraded && tag != null;
	}

	protected void upgradeLegacyData() {
		if (!legacyDataUpgraded && tag != null) {
			net.shadowmage.ancientwarfare.structure.util.LegacyItemStacks.upgradeNbt(tag);
		}
		legacyDataUpgraded = true;
	}

	@Override
	public void handlePlacement(Level world, int turns, BlockPos pos, IStructureBuilder builder) {
		upgradeLegacyData();
		super.handlePlacement(world, turns, pos, builder);
		CompoundTag tag = dataForPlacement(builder);
		WorldTools.getTile(world, pos).ifPresent(te -> {
			@SuppressWarnings("unchecked") T t = (T) te;
			tag.putInt("x", pos.getX());
			tag.putInt("y", pos.getY());
			tag.putInt("z", pos.getZ());
			try {
				t.loadWithComponents(tag, world.registryAccess());
				rotateTe(t, turns);
				//Port addition: 1.12 showed values the tile holds (variant, burning, transparent) through getActualState;
				//the block state is brought in step with the tile data just loaded
				BlockState current = world.getBlockState(pos);
				if (current.getBlock() instanceof net.shadowmage.ancientwarfare.structure.block.BlockBaseStructure structureBlock) {
					BlockState actual = structureBlock.getActualState(current, world, pos);
					if (actual != current) {
						world.setBlock(pos, actual, 2);
					}
				}
			}
			catch (Exception e) {
				AncientWarfareStructure.LOG.error("Error loading tile entity data from template for {}: ", t.getClass(), e);
			}
		});
	}

	/*
	 * the tile data loaded at placement; a subclass may give a changed copy (spawners: content mapping). An AW advanced
	 * spawner's entries whose mob does not exist take their bound id: tier 1 with the entry's own data (1.12 data of
	 * the mod upgraded, LegacyModEntityData), or a stand-in (one per class per structure) with the carried data only and
	 * fewer spawns when it is stronger. Entries with nothing bound stay as they are (SpawnerSettings: zombie or none).
	 */
	public CompoundTag dataForPlacement(@javax.annotation.Nullable IStructureBuilder builder) {
		if (spawnerBindings.isEmpty() || this.tag == null) {
			return this.tag;
		}
		CompoundTag data = this.tag.copy();
		forEachSpawnerEntry(data, entry -> {
			net.shadowmage.ancientwarfare.structure.util.ContentEntities.Binding binding = spawnerBindings.get(spawnerEntryId(entry));
			if (binding == null) {
				return;
			}
			CompoundTag custom = entry.getCompound(SPAWNER_CUSTOM_TAG);
			if (binding.tier1() != null) {
				entry.putString(SPAWNER_ENTITY_ID, binding.tier1());
				net.shadowmage.ancientwarfare.structure.util.LegacyModEntityData.upgrade(binding.tier1(), custom);
			} else {
				long key = builder == null ? net.shadowmage.ancientwarfare.structure.util.ContentPicker.key(0L, "", BlockPos.ZERO, binding.choice().cls()) : builder.contentKey(binding.choice().cls());
				net.shadowmage.ancientwarfare.structure.registry.ContentMap.Member member = binding.member(key);
				entry.putString(SPAWNER_ENTITY_ID, member.id());
				custom = net.shadowmage.ancientwarfare.structure.util.ContentEntities.carried(custom);
				for (String count : new String[] {"minToSpawn", "maxToSpawn"}) {
					if (entry.contains(count)) {
						entry.putInt(count, net.shadowmage.ancientwarfare.structure.util.ContentEntities.spawnCount(entry.getInt(count), binding.old(), member.facts()));
					}
				}
			}
			if (entry.contains(SPAWNER_CUSTOM_TAG)) {
				entry.put(SPAWNER_CUSTOM_TAG, custom);
			}
		});
		return data;
	}

	private static final String SPAWNER_ENTITY_ID = "entityId";
	private static final String SPAWNER_CUSTOM_TAG = "customTag";
	private final java.util.Map<String, net.shadowmage.ancientwarfare.structure.util.ContentEntities.Binding> spawnerBindings = new java.util.HashMap<>();

	/* the entries of an AW advanced spawner: spawnerSettings / spawnGroups / settingsList */
	private static void forEachSpawnerEntry(CompoundTag data, java.util.function.Consumer<CompoundTag> action) {
		if (!data.contains("spawnerSettings", net.minecraft.nbt.Tag.TAG_COMPOUND)) {
			return;
		}
		for (net.minecraft.nbt.Tag group : data.getCompound("spawnerSettings").getList("spawnGroups", net.minecraft.nbt.Tag.TAG_COMPOUND)) {
			for (net.minecraft.nbt.Tag entry : ((CompoundTag) group).getList("settingsList", net.minecraft.nbt.Tag.TAG_COMPOUND)) {
				action.accept((CompoundTag) entry);
			}
		}
	}

	/* the id SpawnerSettings would use for an entry (1.12 ids and aliases upgraded), lower case */
	private static String spawnerEntryId(CompoundTag entry) {
		net.minecraft.resources.ResourceLocation id = net.shadowmage.ancientwarfare.core.util.RegistryTools.parseOrNull(entry.getString(SPAWNER_ENTITY_ID));
		id = net.shadowmage.ancientwarfare.structure.util.EntityHelper.upgradeId(id);
		return id == null ? "" : id.toString().toLowerCase(java.util.Locale.ROOT);
	}

	@Override
	public void bindContent(String templateName) {
		super.bindContent(templateName);
		bindSpawnerContent(templateName, net.shadowmage.ancientwarfare.structure.util.ContentResolver.existsIn(net.shadowmage.ancientwarfare.structure.registry.ContentMap.Kind.ENTITY));
	}

	/* bind pass for AW advanced spawner entries; exists: whether an entity id is registered (tests add ids) */
	public void bindSpawnerContent(String templateName, java.util.function.Predicate<String> exists) {
		spawnerBindings.clear();
		if (this.tag == null) {
			return;
		}
		java.util.Set<String> ids = new java.util.TreeSet<>();
		forEachSpawnerEntry(this.tag, entry -> ids.add(spawnerEntryId(entry)));
		for (String id : ids) {
			if (id.isEmpty() || exists.test(id) || net.shadowmage.ancientwarfare.structure.util.EntityHelper.exists(net.minecraft.resources.ResourceLocation.tryParse(id))) {
				continue;
			}
			net.shadowmage.ancientwarfare.structure.util.ContentEntities.Binding binding = net.shadowmage.ancientwarfare.structure.util.ContentEntities.bind(id, templateName, exists);
			if (binding.mapped()) {
				spawnerBindings.put(id, binding);
			}
		}
	}

	@Override
	public boolean shouldReuseRule(Level world, BlockState state, int turns, BlockPos pos) {
		return false;
	}

	@Override
	public void writeRuleData(CompoundTag tag) {
		super.writeRuleData(tag);
		tag.put("teData", this.tag);
		if (facing != null) {
			tag.putString(FACING_TAG, facing.getName());
		}
	}

	@Override
	public void parseRule(CompoundTag tag) {
		super.parseRule(tag);
		this.tag = tag.getCompound("teData");
		legacyDataUpgraded = !legacyData;
		if (tag.contains(FACING_TAG)) {
			facing = Direction.byName(tag.getString(FACING_TAG));
		}
		//Port addition: 1.12 BlockChair took its facing from the tile (getActualState), the block state saved in
		//1.12 templates always says north. The facing is a block state property now: take it from the rule's facing
		//(the tile's primary facing). Other 1.12 tiles with a primary facing either had it in the metadata too or keep
		//the block state in step themselves (worksites).
		if (legacyData && facing != null && facing.getAxis().isHorizontal() && state.getBlock() instanceof net.shadowmage.ancientwarfare.structure.block.BlockChair
				&& state.hasProperty(net.shadowmage.ancientwarfare.core.render.property.CoreProperties.FACING)) {
			state = state.setValue(net.shadowmage.ancientwarfare.core.render.property.CoreProperties.FACING, facing);
		}
	}

	@Override
	public String getPluginName() {
		return PLUGIN_NAME;
	}





	@SuppressWarnings("squid:S1172") // parameters supposed to be used by overriding methods
	protected void rotateTe(T te, int turns) {
		if (facing != null && te instanceof BlockRotationHandler.IRotatableTile) {
			((BlockRotationHandler.IRotatableTile) te).setPrimaryFacing(rotateFacing(turns, facing));
		}
	}

}
