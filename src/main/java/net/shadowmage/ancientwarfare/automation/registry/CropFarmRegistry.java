package net.shadowmage.ancientwarfare.automation.registry;

import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.util.GsonHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.shadowmage.ancientwarfare.automation.tile.worksite.cropfarm.CropBreakOnly;
import net.shadowmage.ancientwarfare.automation.tile.worksite.cropfarm.CropDefault;
import net.shadowmage.ancientwarfare.automation.tile.worksite.cropfarm.CropGourd;
import net.shadowmage.ancientwarfare.automation.tile.worksite.cropfarm.CropKeepBottom;
import net.shadowmage.ancientwarfare.automation.tile.worksite.cropfarm.CropMatureDefined;
import net.shadowmage.ancientwarfare.automation.tile.worksite.cropfarm.CropStem;
import net.shadowmage.ancientwarfare.automation.tile.worksite.cropfarm.CropTall;
import net.shadowmage.ancientwarfare.automation.tile.worksite.cropfarm.ICrop;
import net.shadowmage.ancientwarfare.core.registry.IRegistryDataParser;
import net.shadowmage.ancientwarfare.core.util.parsing.BlockStateMatcher;
import net.shadowmage.ancientwarfare.core.util.parsing.ItemStackMatcher;
import net.shadowmage.ancientwarfare.core.util.parsing.JsonHelper;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class CropFarmRegistry {
	private static final Map<BlockStateMatcher, BlockState> tillableBlocks = new HashMap<>();
	private static final Set<BlockStateMatcher> soilBlocks = new HashSet<>();
	private static final ICrop DEFAULT_CROP = new CropDefault();
	private static List<ICrop> crops = new ArrayList<>();

	static {
		registerCrop(new CropDefault());
		registerCrop(new CropGourd());
		registerCrop(new CropStem());
	}

	public static boolean isTillable(BlockState state) {
		return tillableBlocks.keySet().stream().anyMatch(m -> m.test(state));
	}

	public static BlockState getTilledState(BlockState tillable) {
		return tillableBlocks.entrySet().stream().filter(e -> e.getKey().test(tillable)).map(Map.Entry::getValue).findFirst().orElse(tillable);
	}

	public static boolean isSoil(BlockState state) {
		return soilBlocks.stream().anyMatch(matcher -> matcher.test(state));
	}

	public static void registerCrop(ICrop crop) {
		//adding to start of the list so that the last registered is always the first one processed, allowing for compatibility crops to be processed before default one
		crops.add(0, crop);
	}

	public static ICrop getCrop(BlockState state) {
		return crops.stream().filter(h -> h.matches(state)).findFirst().orElse(DEFAULT_CROP);
	}

	private static final java.util.Set<ICrop> FAILED_CROPS = java.util.Collections.newSetFromMap(new java.util.concurrent.ConcurrentHashMap<>());

	public static ICrop getCrop(ItemStack stack) {
		for (ICrop crop : crops) {
			try {
				if (crop.matches(stack)) {
					return crop;
				}
			}
			catch (RuntimeException e) {
				//an entry that can't judge items (another mod's or a broken file's) is skipped, never fails the caller;
				//said once per entry in the log
				if (FAILED_CROPS.add(crop)) {
					net.shadowmage.ancientwarfare.automation.AncientWarfareAutomation.LOG.warn("Crop farm entry {} could not check the item {} and is skipped for items: {}",
							crop.getClass().getSimpleName(), stack, e.toString());
				}
			}
		}
		return DEFAULT_CROP;
	}

	public static class TillableParser implements IRegistryDataParser {
		@Override
		public String getName() {
			return "tillable_blocks";
		}

		@Override
		public Runnable saveState() {
			return net.shadowmage.ancientwarfare.core.registry.RegistryRollback.save(tillableBlocks, soilBlocks, crops);
		}

		@Override
		public void parse(JsonObject json) {
			JsonArray tillables = GsonHelper.getAsJsonArray(json, "tillable_mapping");

			for (JsonElement t : tillables) {
				JsonObject tillableMapping = GsonHelper.convertToJsonObject(t, "");

				BlockStateMatcher tillableState = JsonHelper.getBlockStateMatcher(tillableMapping, "tillable");
				BlockState tilledState = JsonHelper.getBlockState(tillableMapping, "tilled");

				tillableBlocks.put(tillableState, tilledState);
				soilBlocks.add(JsonHelper.getBlockStateMatcher(tillableMapping, "tilled"));
			}
		}
	}

	public static class CropParser implements IRegistryDataParser {
		@Override
		public String getName() {
			return "crop_blocks";
		}

		@Override
		public Runnable saveState() {
			return net.shadowmage.ancientwarfare.core.registry.RegistryRollback.save(tillableBlocks, soilBlocks, crops);
		}

		@Override
		public void parse(JsonObject json) {
			JsonArray crops = GsonHelper.getAsJsonArray(json, "crops");

			for (JsonElement t : crops) {
				JsonObject crop = GsonHelper.convertToJsonObject(t, "");
				registerCrop(getCrop(crop));
			}
		}

		private static ICrop getCrop(JsonObject crop) {
			BlockStateMatcher stateMatcher = JsonHelper.getBlockStateMatcher(crop, "crop");
			String type = GsonHelper.getAsString(crop, "type");
			JsonObject properties = crop.has("properties") ? GsonHelper.getAsJsonObject(crop, "properties") : new JsonObject();
			switch (type) {
				case "tall":
					return TallParser.parse(stateMatcher, properties);
				case "keep_bottom":
					return KeepBottomParser.parse(stateMatcher);
				case "mature_defined":
					return MatureDefinedParser.parse(stateMatcher, JsonHelper.getBlockState(crop, "crop"), crop);
				case "break_only":
					return BreakOnlyParser.parse(stateMatcher, JsonHelper.getItemStackMatcher(crop, "item"));
				default:
					return DEFAULT_CROP;
			}
		}

		private static class TallParser {
			public static ICrop parse(BlockStateMatcher stateMatcher, JsonObject properties) {
				return new CropTall(stateMatcher, GsonHelper.getAsInt(properties, "height"));
			}
		}

		private static class KeepBottomParser {
			public static ICrop parse(BlockStateMatcher stateMatcher) {
				return new CropKeepBottom(stateMatcher);
			}
		}

		private static class MatureDefinedParser {
			public static ICrop parse(BlockStateMatcher stateMatcher, BlockState state, JsonObject crop) {
				return new CropMatureDefined(stateMatcher, JsonHelper.getPropertyStateMatcher(state, crop, "mature"));
			}
		}

		private static class BreakOnlyParser {
			public static ICrop parse(BlockStateMatcher stateMatcher, ItemStackMatcher stackMatcher) {
				return new CropBreakOnly(stateMatcher, stackMatcher);
			}
		}
	}

	public static class SoilParser implements IRegistryDataParser {

		@Override
		public String getName() {
			return "soil_blocks";
		}

		@Override
		public Runnable saveState() {
			return net.shadowmage.ancientwarfare.core.registry.RegistryRollback.save(tillableBlocks, soilBlocks, crops);
		}

		@Override
		public void parse(JsonObject json) {
			JsonArray plantables = GsonHelper.getAsJsonArray(json, "soils");

			for (JsonElement t : plantables) {
				soilBlocks.add(JsonHelper.getBlockStateMatcher(GsonHelper.convertToJsonObject(t, "")));
			}
		}
	}
}
