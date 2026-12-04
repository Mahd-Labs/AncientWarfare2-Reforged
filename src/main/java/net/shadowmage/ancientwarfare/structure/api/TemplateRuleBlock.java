package net.shadowmage.ancientwarfare.structure.api;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.shadowmage.ancientwarfare.core.util.BlockTools;
import net.shadowmage.ancientwarfare.core.util.NBTHelper;
import net.shadowmage.ancientwarfare.core.util.RenderTools;
import net.shadowmage.ancientwarfare.structure.AncientWarfareStructure;
import net.shadowmage.ancientwarfare.structure.registry.StructureBlockRegistry;

import javax.annotation.Nullable;
import java.util.Collections;
import java.util.List;
import java.util.MissingResourceException;
import java.util.Optional;

public abstract class TemplateRuleBlock extends TemplateRule {
	protected BlockState state;
	private ItemStack cachedStack = null;
	private boolean placeInSurvival = false;

	public TemplateRuleBlock(BlockState state, int turns) {
		this.state = BlockTools.rotateFacing(state, turns);
	}

	public TemplateRuleBlock() {
	}

	public abstract boolean shouldReuseRule(Level world, BlockState state, int turns, BlockPos pos);

	@Override
	public List<ItemStack> getResources() {
		if (state.getBlock() == Blocks.AIR) {
			return Collections.emptyList();
		}

		ItemStack stack = getCachedStack();
		if (!stack.isEmpty()) {
			return Collections.singletonList(stack);
		}

		return Collections.emptyList();
	}

	private ItemStack getCachedStack() {
		cacheStack();
		return cachedStack;
	}

	private void cacheStack() {
		if (cachedStack == null) {
			Optional<ItemStack> stack = getStack();
			placeInSurvival = stack.isPresent();
			cachedStack = stack.orElse(ItemStack.EMPTY);
		}
	}

	protected Optional<ItemStack> getStack() {
		return StructureBlockRegistry.getItemStackFrom(state);
	}

	@Override
	public ItemStack getRemainingStack() {
		return StructureBlockRegistry.getRemainingStackFrom(state);
	}

	@Override
	public boolean placeInSurvival() {
		cacheStack();
		return state.getBlock() != Blocks.AIR && placeInSurvival;
	}

	@Override
	protected String getRuleType() {
		return "rule";
	}

	/*
	 * Port addition: true for a rule parsed from an original 1.12 template (rules written by the port carry a data version)
	 */
	protected boolean legacyData;

	@Override
	public void parseRule(CompoundTag tag) {
		legacyData = !tag.contains(net.shadowmage.ancientwarfare.structure.util.LegacyBlockStates.DATA_VERSION_TAG);
		unresolvedBlockTag = null;
		boundByContentMap = false;
		contentChoice = null;
		CompoundTag blockStateTag = tag.getCompound("blockState");
		try {
			//Port addition: rules of original (1.12) templates have no data version, their block state is upgraded
			CompoundTag source = tag.contains(net.shadowmage.ancientwarfare.structure.util.LegacyBlockStates.DATA_VERSION_TAG) ? blockStateTag : net.shadowmage.ancientwarfare.structure.util.LegacyBlockStates.upgrade(blockStateTag);
			keepIfMissing(source);
			state = NBTHelper.getBlockState(source);
		}
		catch (RuntimeException e) {
			if (unresolvedBlockTag == null) {
				keepIfMissing(blockStateTag);
			}
			//Port notes: 1.12 caught MissingResourceException and warned. The shipped pack names many blocks of 1.12 mods and
			//block states the vanilla data fixers cannot map (invalid resource location): air, logged at debug.
			AncientWarfareStructure.LOG.debug("Unable to find blockstate while parsing structure template thus replacing it with air - {}.", e.getMessage());
			state = Blocks.AIR.defaultBlockState();
		}
	}

	/*
	 * the block data of a rule whose block does not exist in this game, kept so that the bind pass at server start
	 * (ContentBinder) can give it the block of a content_map row; null when the block exists
	 */
	@Nullable
	private CompoundTag unresolvedBlockTag;

	private void keepIfMissing(CompoundTag blockStateTag) {
		String name = blockStateTag.getString("blockName");
		if (!net.shadowmage.ancientwarfare.structure.util.ContentResolver.existsIn(net.shadowmage.ancientwarfare.structure.registry.ContentMap.Kind.BLOCK).test(name.toLowerCase(java.util.Locale.ROOT))) {
			unresolvedBlockTag = blockStateTag.copy();
		}
	}

	private boolean boundByContentMap = false;

	/*
	 * null also when a subclass built the block from its own data after the base parse (1.12 skulls, beds, banners,
	 * signs whose 1.12 block name no longer exists): those are not missing
	 */
	@Nullable
	public String getMissingBlockName() {
		if (unresolvedBlockTag != null && !state.isAir() && !boundByContentMap) {
			unresolvedBlockTag = null;
		}
		return unresolvedBlockTag == null ? null : unresolvedBlockTag.getString("blockName");
	}

	/*
	 * bind pass: a rule whose block does not exist takes its content_map row's block (with the 1.12 properties that block
	 * has), or air as before
	 */
	public void bindContent(String templateName) {
		String name = getMissingBlockName();
		if (name == null) {
			return;
		}
		net.shadowmage.ancientwarfare.structure.util.ContentResolver.Result result = net.shadowmage.ancientwarfare.structure.util.ContentResolver.resolve(net.shadowmage.ancientwarfare.structure.registry.ContentMap.Kind.BLOCK, name);
		java.util.Map<String, String> properties = new java.util.HashMap<>();
		CompoundTag propertiesTag = unresolvedBlockTag.getCompound("properties");
		for (String key : propertiesTag.getAllKeys()) {
			properties.put(key, propertiesTag.getString(key));
		}
		contentChoice = null;
		contentProperties = properties;
		if (result.source() == net.shadowmage.ancientwarfare.structure.util.ContentResolver.Source.SKIPPED && (net.shadowmage.ancientwarfare.structure.util.ContentResolver.NO_TIER1.equals(result.reason()) || result.reason().startsWith(net.shadowmage.ancientwarfare.structure.util.ContentResolver.TIER1_MISSING))) {
			result = bindClass(name, result);
		}
		net.shadowmage.ancientwarfare.structure.util.ContentReport.INSTANCE.record(net.shadowmage.ancientwarfare.structure.registry.ContentMap.Kind.BLOCK, name, result, templateName);
		if (result.source() == net.shadowmage.ancientwarfare.structure.util.ContentResolver.Source.TIER1) {
			List<String> dropped = new java.util.ArrayList<>();
			state = net.shadowmage.ancientwarfare.structure.util.ContentResolver.lenientState(result.id(), properties, dropped);
			boundByContentMap = true;
			net.shadowmage.ancientwarfare.structure.util.ContentReport.INSTANCE.recordDropped(net.shadowmage.ancientwarfare.structure.registry.ContentMap.Kind.BLOCK, name, dropped);
		} else {
			state = Blocks.AIR.defaultBlockState();
			boundByContentMap = false;
		}
		cachedStack = null;
	}

	/*
	 * tiers 2 and 3: the stand-ins of the row's class installed for this old id; the block is picked when the structure
	 * is placed (StructureBuilder, ContentPicker), the rule's own state stays air (previews, survival resources)
	 */
	private net.shadowmage.ancientwarfare.structure.util.ContentResolver.Result bindClass(String name, net.shadowmage.ancientwarfare.structure.util.ContentResolver.Result tier1) {
		net.shadowmage.ancientwarfare.structure.registry.ContentMap.Row row = net.shadowmage.ancientwarfare.structure.registry.ContentMap.rows(net.shadowmage.ancientwarfare.structure.registry.ContentMap.Kind.BLOCK).get(name.toLowerCase(java.util.Locale.ROOT));
		net.shadowmage.ancientwarfare.structure.registry.ContentMap.BlockClass cls = row == null ? null : net.shadowmage.ancientwarfare.structure.registry.ContentMap.blockClasses().get(row.cls());
		if (cls == null) {
			return tier1;
		}
		net.shadowmage.ancientwarfare.structure.util.ContentPicker.Choice choice = net.shadowmage.ancientwarfare.structure.util.ContentPicker.choose(name.toLowerCase(java.util.Locale.ROOT), cls,
				net.shadowmage.ancientwarfare.structure.util.ContentResolver.existsIn(net.shadowmage.ancientwarfare.structure.registry.ContentMap.Kind.BLOCK), net.shadowmage.ancientwarfare.structure.util.ContentPicker.valuable());
		if (choice == null) {
			return new net.shadowmage.ancientwarfare.structure.util.ContentResolver.Result(tier1.id(), net.shadowmage.ancientwarfare.structure.util.ContentResolver.Source.SKIPPED, net.shadowmage.ancientwarfare.structure.util.ContentPicker.NO_STAND_IN + " (" + cls.name() + ")");
		}
		contentChoice = choice;
		String ids = choice.candidates().stream().map(c -> c.members().stream().map(net.shadowmage.ancientwarfare.structure.registry.ContentMap.Member::id).collect(java.util.stream.Collectors.joining("+"))).collect(java.util.stream.Collectors.joining(" or "));
		return new net.shadowmage.ancientwarfare.structure.util.ContentResolver.Result(ids, choice.tier() == 2 ? net.shadowmage.ancientwarfare.structure.util.ContentResolver.Source.TIER2 : net.shadowmage.ancientwarfare.structure.util.ContentResolver.Source.TIER3, cls.name());
	}

	@Nullable
	private net.shadowmage.ancientwarfare.structure.util.ContentPicker.Choice contentChoice;
	private java.util.Map<String, String> contentProperties = java.util.Map.of();

	@Nullable
	public net.shadowmage.ancientwarfare.structure.util.ContentPicker.Choice getContentChoice() {
		return contentChoice;
	}

	/* the 1.12 properties of a tier 2 or 3 rule (copied to its stand-in) */
	public java.util.Map<String, String> getContentProperties() {
		return contentProperties;
	}

	/*
	 * the stand-in block of a tier 2 or 3 rule at a world position of one structure (not rotated)
	 */
	public BlockState pickContentState(long key, BlockPos pos) {
		String id = net.shadowmage.ancientwarfare.structure.util.ContentPicker.pick(contentChoice, key, pos, net.shadowmage.ancientwarfare.structure.config.AWStructureStatics.contentModPriority);
		return net.shadowmage.ancientwarfare.structure.util.ContentPicker.state(id, contentProperties);
	}

	@Override
	public void writeRuleData(CompoundTag tag) {
		tag.put("blockState", NBTHelper.getBlockStateTag(state));
		tag.putInt(net.shadowmage.ancientwarfare.structure.util.LegacyBlockStates.DATA_VERSION_TAG, net.shadowmage.ancientwarfare.structure.util.LegacyBlockStates.currentDataVersion());
	}


	public BlockState getState(int turns) {
		return BlockTools.rotateFacing(state, turns);
	}

	public BlockEntity getTileEntity(int turns) {
		return null;
	}

	@SuppressWarnings("squid:S1172")
	public boolean isDynamicallyRendered(int turns) {
		return false;
	}

}
