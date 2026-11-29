package net.shadowmage.ancientwarfare.npc.gametest;

import net.minecraft.core.NonNullList;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.ByteTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.core.init.AWCoreItems;
import net.shadowmage.ancientwarfare.core.item.ItemResearchNotes;
import net.shadowmage.ancientwarfare.core.research.ResearchGoal;
import net.shadowmage.ancientwarfare.core.util.ItemTools;
import net.shadowmage.ancientwarfare.npc.entity.NpcBase;
import net.shadowmage.ancientwarfare.npc.entity.NpcClasses;
import net.shadowmage.ancientwarfare.npc.init.AWNPCItems;
import net.shadowmage.ancientwarfare.npc.item.ItemNpcSpawner;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;

/*
 * Every NPC spawner gives an empty-handed NPC: crafted, creative or given, and a creative item from an older version
 * that still carries the starter gear mark. Also the research note's tooltip in the creative lists.
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class ClassSpawnGearGameTests {
	private static final String TEMPLATE = "npc_empty";

	private static void check(GameTestHelper helper, boolean condition, String message) {
		if (!condition) {
			helper.fail(message);
		}
	}

	private static String tag(ItemStack spawner, String key) {
		return ItemTools.hasTag(spawner) ? ItemTools.getTag(spawner).getString(key) : "";
	}

	/* what the crafting grid makes of 2 gold + a food bundle + marker (combat: GF/GT) or 1 gold (worker: GF/_T) */
	private static ItemStack craft(ServerLevel level, boolean combat, ItemStack marker) {
		ItemStack gold = new ItemStack(Items.GOLD_INGOT);
		ItemStack food = new ItemStack(AWNPCItems.FOOD_BUNDLE.get());
		NonNullList<ItemStack> grid = NonNullList.of(ItemStack.EMPTY, gold, food, combat ? gold.copy() : ItemStack.EMPTY, marker);
		CraftingInput input = CraftingInput.of(2, 2, grid);
		Optional<RecipeHolder<CraftingRecipe>> found = level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, level);
		return found.map(h -> h.value().assemble(input, level.registryAccess())).orElse(ItemStack.EMPTY);
	}

	/* every creative player-owned spawner item (each class, engineer and researcher, the legacy ones) spawns empty-handed */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE)
	public static void classSpawnCreativeItemsEmptyHanded(GameTestHelper helper) {
		List<String> armed = new ArrayList<>();
		int classed = 0;
		int subItems = 0;
		for (ItemStack stack : ItemNpcSpawner.getSpawnerSubItems()) {
			String type = tag(stack, "npcType");
			String sub = tag(stack, "npcSubtype");
			check(helper, !ItemTools.getTag(stack).contains("starterGear"), "the creative " + type + " " + sub + " carries no starter gear mark");
			NpcBase npc = ItemNpcSpawner.createNpcFromItem(helper.getLevel(), stack);
			check(helper, npc != null, "the creative " + type + " " + sub + " spawns an NPC");
			if (!sub.isEmpty()) {
				subItems++;
			}
			//faction NPCs take their faction's configured gear; that is not a spawner's starter gear
			if (!type.startsWith("faction.") && (!npc.getMainHandItem().isEmpty() || !npc.getOffhandItem().isEmpty())) {
				armed.add(type + " " + sub + ": " + npc.getMainHandItem() + " / " + npc.getOffhandItem());
			}
			if (NpcClasses.isClass(type, sub)) {
				check(helper, sub.equals(npc.getNpcClass()), "the creative " + sub + " is of its class, not " + npc.getNpcClass());
				classed++;
			}
		}
		check(helper, armed.isEmpty(), "creative items spawned armed NPCs: " + armed);
		check(helper, classed > 0 && subItems > classed, "the list has class items and engineer/researcher items: " + classed + " of " + subItems);
		helper.succeed();
	}

	/* a creative item an older version left lying in a world, with the starter gear mark, spawns empty-handed too */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE)
	public static void classSpawnOldMarkedItemEmptyHanded(GameTestHelper helper) {
		String[][] kinds = {{"combat", "soldier"}, {"combat", "archer"}, {"combat", "engineer"}, {"worker", "researcher"}, {"worker", "miner"}};
		for (String[] kind : kinds) {
			ItemStack old = ItemNpcSpawner.getStackForNpcType(kind[0], kind[1]);
			ItemTools.setTagInfo(old, "starterGear", ByteTag.valueOf(true));
			NpcBase npc = ItemNpcSpawner.createNpcFromItem(helper.getLevel(), old);
			check(helper, npc != null && npc.getMainHandItem().isEmpty(), "an old marked " + kind[1] + " item spawned " + (npc == null ? "nothing" : npc.getMainHandItem()));
		}
		NpcBase given = ItemNpcSpawner.createNpcFromItem(helper.getLevel(), ItemNpcSpawner.getStackForNpcType("combat", "engineer"));
		check(helper, given != null && given.getMainHandItem().isEmpty(), "a given engineer spawner spawns empty-handed");
		NpcBase crafted = ItemNpcSpawner.createNpcFromItem(helper.getLevel(), craft(helper.getLevel(), true, new ItemStack(Items.ARROW)));
		check(helper, crafted != null && crafted.getMainHandItem().isEmpty() && "archer".equals(crafted.getNpcClass()), "the crafted archer arrives empty-handed and classed");
		helper.succeed();
	}

	/* the research notes of the creative lists name their research, also before a player is known; a bare note says "No Research" */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE)
	public static void classSpawnResearchNoteTooltip(GameTestHelper helper) {
		Supplier<String> before = ItemResearchNotes.clientPlayerName;
		try {
			ItemResearchNotes.clientPlayerName = () -> null;
			List<String> bad = new ArrayList<>();
			int notes = 0;
			for (ItemStack note : AWCoreItems.RESEARCH_NOTE.get().getSubItems()) {
				notes++;
				String research = tag(note, "researchName");
				List<Component> lines = lines(note);
				if (lines.isEmpty() || !key(lines.get(0)).equals(ResearchGoal.getUnlocalizedName(research))) {
					bad.add(research + ": " + (lines.isEmpty() ? "no lines" : lines.get(0).getString()));
				}
			}
			check(helper, notes > 0, "the creative list has research notes");
			check(helper, bad.isEmpty(), "notes not naming their research: " + bad);
			List<Component> bare = lines(new ItemStack(AWCoreItems.RESEARCH_NOTE.get()));
			check(helper, !bare.isEmpty() && "guistrings.research.no_research".equals(key(bare.get(0))), "a bare note says No Research: " + bare);
			for (Component line : bare) {
				check(helper, !line.getString().contains("corrupt_item"), "a bare note shows no raw text: " + line.getString());
			}
		}
		finally {
			ItemResearchNotes.clientPlayerName = before;
		}
		helper.succeed();
	}

	private static List<Component> lines(ItemStack note) {
		List<Component> lines = new ArrayList<>();
		note.getItem().appendHoverText(note, Item.TooltipContext.EMPTY, lines, TooltipFlag.NORMAL);
		return lines;
	}

	private static String key(Component line) {
		return line.getContents() instanceof TranslatableContents t ? t.getKey() : "";
	}
}
