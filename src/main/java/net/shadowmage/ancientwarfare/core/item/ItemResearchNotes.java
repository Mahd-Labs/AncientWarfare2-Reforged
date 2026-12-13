package net.shadowmage.ancientwarfare.core.item;

import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.shadowmage.ancientwarfare.core.registry.ResearchRegistry;
import net.shadowmage.ancientwarfare.core.research.ResearchGoal;
import net.shadowmage.ancientwarfare.core.research.ResearchTracker;
import net.shadowmage.ancientwarfare.core.util.ItemTools;

import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.function.Supplier;
import java.util.stream.Collectors;

public class ItemResearchNotes extends ItemBaseCore {
	private static final String RESEARCH_NAME_TAG = "researchName";

	/*
	 * client hook: name of the local player (1.12: Minecraft.getMinecraft().player.getName()), null when there is none.
	 * Used by the tooltip to tell whether the research on the note is already known.
	 */
	public static Supplier<String> clientPlayerName = () -> null;

	public ItemResearchNotes() {
		super("research_note");
	}

	@Override
	public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flagIn) {
		tooltip.addAll(tooltipLines(stack, clientPlayerName.get()));
		//research gates nothing in this version: the same line the research book and the research station show
		tooltip.add(Component.translatable("guistrings.research.no_function").withStyle(net.minecraft.ChatFormatting.GOLD));
	}

	/*
	 * The note's lines: the research's name, then whether it is known and what a use does. A note without a research
	 * (a bare item from a give or another mod's list) says "No Research"; a research id no longer loaded shows the id.
	 * playerName null (no local player yet): the research counts as not known.
	 */
	public static List<Component> tooltipLines(ItemStack stack, String playerName) {
		List<Component> lines = new java.util.ArrayList<>();
		CompoundTag tag = ItemTools.getTag(stack);
		if (!tag.contains(RESEARCH_NAME_TAG)) {
			lines.add(Component.translatable("guistrings.research.no_research"));
			return lines;
		}
		String name = tag.getString(RESEARCH_NAME_TAG);
		boolean known = false;
		if (ResearchRegistry.researchExists(name)) {
			lines.add(Component.translatable(ResearchGoal.getUnlocalizedName(name)));
			known = playerName != null && ResearchTracker.INSTANCE.hasClientPlayerCompleted(playerName, name);
		} else {
			lines.add(Component.literal(name));
		}
		if (known) {
			lines.add(Component.translatable("guistrings.research.known_research"));
			lines.add(Component.translatable("guistrings.research.click_to_add_progress"));
		} else {
			lines.add(Component.translatable("guistrings.research.unknown_research"));
			lines.add(Component.translatable("guistrings.research.click_to_learn"));
		}
		return lines;
	}

	/*
	 * 1.12 getSubItems: one note per research goal, sorted by name (creative tab content)
	 */
	public NonNullList<ItemStack> getSubItems() {
		NonNullList<ItemStack> items = NonNullList.create();
		for (ResearchGoal goal : ResearchRegistry.getAllResearchGoals().stream().sorted(Comparator.comparing(ResearchGoal::getName))
				.collect(Collectors.toCollection(LinkedHashSet::new))) {
			items.add(getNote(goal.getName()));
		}
		return items;
	}

	public ItemStack getNote(String researchName) {
		ItemStack stack = new ItemStack(this);
		ItemTools.setTagInfo(stack, RESEARCH_NAME_TAG, StringTag.valueOf(researchName));
		return stack;
	}

	@Override
	public InteractionResultHolder<ItemStack> use(Level world, Player player, InteractionHand hand) {
		ItemStack stack = player.getItemInHand(hand);
		CompoundTag tag = ItemTools.getTag(stack);
		if (!world.isClientSide && tag.contains(RESEARCH_NAME_TAG)) {
			String name = tag.getString(RESEARCH_NAME_TAG);
			String playerName = player.getGameProfile().getName();
			if (ResearchRegistry.researchExists(name)) {
				boolean known = ResearchTracker.INSTANCE.hasPlayerCompleted(player.level(), playerName, name);
				if (!known) {
					if (ResearchTracker.INSTANCE.addResearchFromNotes(player.level(), playerName, name)) {
						player.sendSystemMessage(Component.translatable("guistrings.research.learned_from_item", Component.translatable(name)));
						stack.shrink(1);
					}
				} else {
					if (ResearchTracker.INSTANCE.addProgressFromNotes(player.level(), playerName, name)) {
						player.sendSystemMessage(Component.translatable("guistrings.research.added_progress", Component.translatable(name)));
						stack.shrink(1);
					}
				}
			}
		}
		return new InteractionResultHolder<>(InteractionResult.SUCCESS, stack);
	}
}
