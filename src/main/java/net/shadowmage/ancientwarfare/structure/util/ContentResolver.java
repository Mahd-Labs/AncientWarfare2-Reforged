package net.shadowmage.ancientwarfare.structure.util;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.Property;
import net.shadowmage.ancientwarfare.structure.config.AWStructureStatics;
import net.shadowmage.ancientwarfare.structure.registry.ContentMap;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.function.Predicate;

/*
 * Block, item and entity ids of templates: an id that exists is used unchanged. An id that does not exist takes its
 * content_map row's "tier1" id (the same mod's rename or successor) when that exists. Anything else stays as before
 * (air, an empty stack, no entity) and is reported.
 */
public class ContentResolver {
	private ContentResolver() {}

	public enum Source {EXACT, TIER1, TIER2, TIER3, SKIPPED, LOOT}

	public static final String NO_ROW = "no row";
	public static final String TIER1_MISSING = "tier 1 id not installed";
	public static final String ROW_OFF = "row switched off";
	public static final String MAPPING_OFF = "content mapping off";
	public static final String NO_TIER1 = "no tier 1 id";

	public record Result(String id, Source source, String reason) {
		public boolean isMissing() {
			return source != Source.EXACT;
		}
	}

	public static Result resolve(ContentMap.Kind kind, String id, Predicate<String> exists, Map<String, ContentMap.Row> rows, boolean enabled) {
		String name = id.trim().toLowerCase(Locale.ROOT);
		if (exists.test(name)) {
			return new Result(name, Source.EXACT, "");
		}
		if (!enabled) {
			return new Result(name, Source.SKIPPED, MAPPING_OFF);
		}
		ContentMap.Row row = rows.get(name);
		if (row == null) {
			return new Result(name, Source.SKIPPED, NO_ROW);
		}
		if (row.tier1().isEmpty()) {
			return new Result(name, Source.SKIPPED, row.cls().isEmpty() ? ROW_OFF : NO_TIER1);
		}
		if (!exists.test(row.tier1())) {
			return new Result(name, Source.SKIPPED, TIER1_MISSING + " (" + row.tier1() + ")");
		}
		return new Result(row.tier1(), Source.TIER1, "");
	}

	public static Result resolve(ContentMap.Kind kind, String id) {
		return resolve(kind, id, existsIn(kind), ContentMap.rows(kind), AWStructureStatics.contentMappingEnabled);
	}

	public static Predicate<String> existsIn(ContentMap.Kind kind) {
		Registry<?> registry = switch (kind) {
			case BLOCK -> BuiltInRegistries.BLOCK;
			case ITEM -> BuiltInRegistries.ITEM;
			case ENTITY -> BuiltInRegistries.ENTITY_TYPE;
		};
		return name -> {
			ResourceLocation key = ResourceLocation.tryParse(name);
			return key != null && registry.containsKey(key);
		};
	}

	/*
	 * the block's default state with every 1.12 property the block has and whose value it accepts; the others are
	 * dropped and named in dropped (BlockTools.getBlockState throws for them)
	 */
	public static BlockState lenientState(String blockId, Map<String, String> properties, List<String> dropped) {
		Block block = BuiltInRegistries.BLOCK.get(ResourceLocation.parse(blockId));
		BlockState state = block.defaultBlockState();
		StateDefinition<Block, BlockState> definition = block.getStateDefinition();
		for (Map.Entry<String, String> entry : properties.entrySet()) {
			Property<?> property = definition.getProperty(entry.getKey());
			Optional<BlockState> withValue = property == null ? Optional.empty() : withValue(state, property, entry.getValue());
			if (withValue.isPresent()) {
				state = withValue.get();
			} else {
				dropped.add(entry.getKey() + "=" + entry.getValue());
			}
		}
		return state;
	}

	private static <T extends Comparable<T>> Optional<BlockState> withValue(BlockState state, Property<T> property, String value) {
		return property.getValue(value).map(v -> state.setValue(property, v));
	}
}
