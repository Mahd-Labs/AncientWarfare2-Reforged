package net.shadowmage.ancientwarfare.automation.gui;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/*
 * The warehouse control's search, the way storage mods do it: words separated by a space must all match (and), groups
 * separated by | are alternatives (or). A word matches the item's name; "@word" its mod id, "#word" one of its tags,
 * "$word" its tooltip. Case does not matter. An empty search matches everything.
 */
public final class WarehouseSearch {
	private final List<List<String>> groups = new ArrayList<>();

	public WarehouseSearch(String query) {
		for (String group : query.toLowerCase(Locale.ROOT).split("\\|")) {
			List<String> words = new ArrayList<>();
			for (String word : group.trim().split("\\s+")) {
				if (!word.isEmpty() && !word.equals("@") && !word.equals("#") && !word.equals("$")) {
					words.add(word);
				}
			}
			if (!words.isEmpty()) {
				groups.add(words);
			}
		}
	}

	public boolean matchesAll() {
		return groups.isEmpty();
	}

	/* tooltip: the item's tooltip text in lower case (asked for only when a $word needs it) */
	public boolean matches(ItemStack stack, java.util.function.Supplier<String> tooltip) {
		if (groups.isEmpty()) {
			return true;
		}
		for (List<String> words : groups) {
			if (words.stream().allMatch(word -> matchesWord(stack, tooltip, word))) {
				return true;
			}
		}
		return false;
	}

	private static boolean matchesWord(ItemStack stack, java.util.function.Supplier<String> tooltip, String word) {
		char first = word.charAt(0);
		String rest = word.substring(1);
		return switch (first) {
			case '@' -> BuiltInRegistries.ITEM.getKey(stack.getItem()).getNamespace().contains(rest);
			case '#' -> stack.getTags().anyMatch(tag -> tag.location().toString().contains(rest));
			case '$' -> tooltip.get().contains(rest);
			default -> stack.getHoverName().getString().toLowerCase(Locale.ROOT).contains(word);
		};
	}
}
