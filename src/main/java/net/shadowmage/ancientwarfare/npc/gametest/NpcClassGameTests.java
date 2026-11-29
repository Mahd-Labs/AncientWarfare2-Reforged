package net.shadowmage.ancientwarfare.npc.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.core.init.AWCoreItems;
import net.shadowmage.ancientwarfare.core.network.NetworkHandler;
import net.shadowmage.ancientwarfare.core.network.PacketGui;
import net.shadowmage.ancientwarfare.core.util.ItemTools;
import net.shadowmage.ancientwarfare.npc.container.ContainerNpcInventory;
import net.shadowmage.ancientwarfare.npc.entity.NpcBase;
import net.shadowmage.ancientwarfare.npc.init.AWNPCEntities;
import net.shadowmage.ancientwarfare.npc.init.AWNPCItems;
import net.shadowmage.ancientwarfare.npc.inventory.NpcEquipmentHandler;
import net.shadowmage.ancientwarfare.npc.item.ItemNpcSpawner;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/*
 * The NPC class fixed by its spawner: the class recipes, the main hand that takes only the class's gear, and the
 * legacy class ("") of older and bare NPCs, whose hand decides what they are.
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class NpcClassGameTests {
	private static final String TEMPLATE = "npc_empty";
	private static final String OWNER = "AwTestOwner";

	private static void check(GameTestHelper helper, boolean condition, String message) {
		if (!condition) {
			helper.fail(message);
		}
	}

	private static void floor(GameTestHelper helper) {
		for (int x = 0; x < 16; x++) {
			for (int z = 0; z < 16; z++) {
				helper.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
			}
		}
	}

	private static <T extends NpcBase> T place(GameTestHelper helper, T npc, int x, int z) {
		Vec3 pos = Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(x, 2, z)));
		npc.moveTo(pos.x, pos.y, pos.z, 0, 0);
		npc.setHomeAreaAtCurrentPosition();
		npc.setHomeSetByPlayer(true);
		npc.setNoAi(true);
		helper.getLevel().addFreshEntity(npc);
		return npc;
	}

	private static NpcBase create(GameTestHelper helper, String type, String subType) {
		NpcBase npc = AWNPCEntities.createNpc(helper.getLevel(), type, subType, "");
		if (npc == null) {
			throw new GameTestAssertException("could not create npc " + type + " " + subType);
		}
		npc.setOwnerName(OWNER);
		npc.setFoodRemaining(6000);
		return npc;
	}

	private static String subtypeTag(ItemStack spawner) {
		return ItemTools.hasTag(spawner) ? ItemTools.getTag(spawner).getString("npcSubtype") : "";
	}

	private static String typeTag(ItemStack spawner) {
		return ItemTools.hasTag(spawner) ? ItemTools.getTag(spawner).getString("npcType") : "";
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

	/* class, combat?, marker: the eight class recipes */
	private static final Object[][] CLASS_RECIPES = {
			{"soldier", true, Items.WOODEN_SWORD}, {"archer", true, Items.ARROW}, {"medic", true, Items.GLASS_BOTTLE},
			{"commander", true, null}, {"farmer", false, Items.WOODEN_HOE}, {"lumberjack", false, Items.WOODEN_AXE},
			{"miner", false, Items.WOODEN_PICKAXE}, {"craftsman", false, null}};

	private static ItemStack marker(Object[] row) {
		if (row[2] != null) {
			return new ItemStack((net.minecraft.world.level.ItemLike) row[2]);
		}
		return "commander".equals(row[0]) ? new ItemStack(net.shadowmage.ancientwarfare.npc.init.AWNPCItems.WOODEN_COMMAND_BATON.get())
				: new ItemStack(AWCoreItems.WOODEN_HAMMER.get());
	}

	/* crafting the Archer recipe gives an archer spawner; it spawns an archer with an empty hand */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE)
	public static void npcClassArcherRecipeSpawnsEmptyHandedArcher(GameTestHelper helper) {
		floor(helper);
		ItemStack spawner = craft(helper.getLevel(), true, new ItemStack(Items.ARROW));
		check(helper, spawner.is(AWNPCItems.NPC_SPAWNER.get()) && "combat".equals(typeTag(spawner)) && "archer".equals(subtypeTag(spawner)),
				"2 gold + food bundle + arrow crafts an archer spawner, got " + spawner + " " + subtypeTag(spawner));
		NpcBase npc = ItemNpcSpawner.createNpcFromItem(helper.getLevel(), spawner);
		check(helper, npc != null, "the archer spawner spawns an NPC");
		place(helper, npc, 4, 4);
		check(helper, npc.getMainHandItem().isEmpty(), "the archer arrives empty-handed");
		check(helper, "archer".equals(npc.getNpcClass()), "its class is archer: '" + npc.getNpcClass() + "'");
		check(helper, "archer".equals(npc.getNpcSubType()), "an empty-handed archer is still an archer: '" + npc.getNpcSubType() + "'");
		helper.succeed();
	}

	/* a classed archer's main hand refuses a sword, by every way in, and takes a bow; the off hand is unchanged */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE)
	public static void npcClassArcherHandTakesOnlyBows(GameTestHelper helper) {
		floor(helper);
		NpcBase archer = place(helper, create(helper, "combat", "archer"), 4, 4);
		NpcEquipmentHandler hand = new NpcEquipmentHandler(archer);
		ItemStack sword = new ItemStack(Items.IRON_SWORD);
		check(helper, !hand.isItemValid(0, sword), "the archer's main hand refuses an iron sword");
		ItemStack back = hand.insertItem(0, sword.copy(), false);
		check(helper, back.getCount() == 1 && back.is(Items.IRON_SWORD) && archer.getMainHandItem().isEmpty(), "insertItem gives the sword back and the hand stays empty");
		check(helper, hand.isItemValid(1, sword), "the off hand still takes anything");
		check(helper, hand.isItemValid(0, new ItemStack(Items.BOW)), "the archer's main hand takes a bow");
		check(helper, hand.insertItem(0, new ItemStack(Items.BOW), false).isEmpty() && archer.getMainHandItem().is(Items.BOW), "a bow goes in");
		helper.succeed();
	}

	/* a miner refuses a hoe and takes a pickaxe; a farmer takes a hoe */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE)
	public static void npcClassWorkersTakeTheirTool(GameTestHelper helper) {
		floor(helper);
		NpcBase miner = place(helper, create(helper, "worker", "miner"), 4, 4);
		NpcBase farmer = place(helper, create(helper, "worker", "farmer"), 8, 4);
		NpcEquipmentHandler minerHand = new NpcEquipmentHandler(miner);
		check(helper, !minerHand.isItemValid(0, new ItemStack(Items.IRON_HOE)), "a miner refuses a hoe");
		check(helper, minerHand.isItemValid(0, new ItemStack(Items.STONE_PICKAXE)), "a miner takes a pickaxe");
		check(helper, new NpcEquipmentHandler(farmer).isItemValid(0, new ItemStack(Items.IRON_HOE)), "a farmer takes a hoe");
		check(helper, "miner".equals(miner.getNpcSubType()) && "farmer".equals(farmer.getNpcSubType()), "empty-handed workers keep their class");
		helper.succeed();
	}

	/* a legacy combat NPC (no class) becomes what it holds, and its hand takes anything */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE)
	public static void npcClassLegacyHandDecides(GameTestHelper helper) {
		floor(helper);
		NpcBase npc = place(helper, create(helper, "combat", ""), 4, 4);
		NpcEquipmentHandler hand = new NpcEquipmentHandler(npc);
		check(helper, npc.getNpcClass().isEmpty(), "a bare Combat NPC has the legacy class");
		check(helper, hand.isItemValid(0, new ItemStack(Items.BOW)) && hand.isItemValid(0, new ItemStack(Items.IRON_SWORD)), "its hand takes a bow and a sword");
		npc.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.BOW));
		check(helper, "archer".equals(npc.getNpcSubType()), "with a bow it is an archer: '" + npc.getNpcSubType() + "'");
		npc.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
		check(helper, "soldier".equals(npc.getNpcSubType()), "with a sword it is a soldier: '" + npc.getNpcSubType() + "'");
		NpcBase worker = place(helper, create(helper, "worker", ""), 8, 4);
		worker.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_HOE));
		check(helper, worker.getNpcClass().isEmpty() && "farmer".equals(worker.getNpcSubType()), "a bare Worker with a hoe is a farmer");
		helper.succeed();
	}

	/* the class survives a save and load, and a repack and respawn */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE)
	public static void npcClassKeptBySaveAndRepack(GameTestHelper helper) {
		floor(helper);
		NpcBase archer = place(helper, create(helper, "combat", "archer"), 4, 4);
		CompoundTag saved = new CompoundTag();
		archer.saveWithoutId(saved);
		check(helper, "archer".equals(saved.getString("npcClass")), "the save has npcClass archer");
		NpcBase loaded = create(helper, "combat", "");
		loaded.load(saved);
		check(helper, "archer".equals(loaded.getNpcClass()) && "archer".equals(loaded.getNpcSubType()), "loaded, it is an archer: '" + loaded.getNpcClass() + "'");

		ItemStack spawner = ItemNpcSpawner.getSpawnerItemForNpc(archer);
		archer.discard();
		NpcBase back = ItemNpcSpawner.createNpcFromItem(helper.getLevel(), spawner);
		check(helper, back != null && "archer".equals(back.getNpcClass()) && back.getMainHandItem().isEmpty(), "repacked and respawned, it is still a classed archer");

		CompoundTag old = new CompoundTag();
		create(helper, "combat", "").saveWithoutId(old);
		old.remove("npcClass");
		NpcBase fromOld = create(helper, "combat", "");
		fromOld.load(old);
		check(helper, fromOld.getNpcClass().isEmpty(), "a save without npcClass loads as legacy");
		helper.succeed();
	}

	/* a legacy NPC holding a bow, repacked (its spawner says "archer"), comes back legacy, not as a classed archer */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE)
	public static void npcClassLegacyRepackStaysLegacy(GameTestHelper helper) {
		floor(helper);
		NpcBase npc = place(helper, create(helper, "combat", ""), 4, 4);
		npc.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.BOW));
		ItemStack spawner = ItemNpcSpawner.getSpawnerItemForNpc(npc);
		check(helper, "archer".equals(subtypeTag(spawner)), "the repacked spawner's subtype word is archer");
		npc.discard();
		NpcBase back = ItemNpcSpawner.createNpcFromItem(helper.getLevel(), spawner);
		check(helper, back != null && back.getNpcClass().isEmpty(), "it comes back legacy: '" + (back == null ? null : back.getNpcClass()) + "'");
		check(helper, back.getMainHandItem().is(Items.BOW) && "archer".equals(back.getNpcSubType()), "with its bow, and an archer by its hand");
		check(helper, new NpcEquipmentHandler(back).isItemValid(0, new ItemStack(Items.IRON_SWORD)), "its hand still takes a sword");
		helper.succeed();
	}

	/* no recipe makes a bare Combat NPC or Worker; the creative list still has both, and they spawn legacy NPCs */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE)
	public static void npcClassNoRecipeForLegacySpawners(GameTestHelper helper) {
		floor(helper);
		ServerLevel level = helper.getLevel();
		List<String> bare = new ArrayList<>();
		for (RecipeHolder<?> holder : level.getRecipeManager().getRecipes()) {
			ItemStack result = holder.value().getResultItem(level.registryAccess());
			String type = typeTag(result);
			if (result.is(AWNPCItems.NPC_SPAWNER.get()) && ("combat".equals(type) || "worker".equals(type)) && subtypeTag(result).isEmpty()) {
				bare.add(holder.id().toString());
			}
		}
		check(helper, bare.isEmpty(), "recipes that make a bare Combat NPC or Worker: " + bare);
		int found = 0;
		for (ItemStack stack : ItemNpcSpawner.getSpawnerSubItems()) {
			String type = typeTag(stack);
			if (("combat".equals(type) || "worker".equals(type)) && subtypeTag(stack).isEmpty()) {
				found++;
				NpcBase npc = ItemNpcSpawner.createNpcFromItem(level, stack);
				check(helper, npc != null && npc.getNpcClass().isEmpty(), "the creative " + type + " spawns a legacy NPC");
			}
		}
		check(helper, found == 2, "the creative list has the bare Combat NPC and Worker: " + found);
		helper.succeed();
	}

	/* a faction archer's subtype comes from its own rule, as before */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE)
	public static void npcClassFactionArcherUnchanged(GameTestHelper helper) {
		floor(helper);
		String faction = net.shadowmage.ancientwarfare.npc.registry.FactionRegistry.getFactionNames().iterator().next();
		NpcBase archer = AWNPCEntities.createNpc(helper.getLevel(), "faction.archer", "", faction);
		check(helper, archer != null, "faction archer created");
		place(helper, archer, 4, 4);
		check(helper, archer.getNpcClass().isEmpty() && archer.getNpcSubType().isEmpty(), "a faction archer has no class and its subtype is '' as before: '" + archer.getNpcSubType() + "'");
		check(helper, new NpcEquipmentHandler(archer).isItemValid(0, new ItemStack(Items.IRON_SWORD)), "its hand takes anything, as before");
		helper.succeed();
	}

	/* a click that would put a sword into an archer's hand is refused, and the server tells the screen why */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "npcClassRefusal")
	public static void npcClassRefusedClickSendsReason(GameTestHelper helper) {
		floor(helper);
		ServerLevel level = helper.getLevel();
		NpcBase archer = place(helper, create(helper, "combat", "archer"), 4, 4);
		ServerPlayer player = net.neoforged.neoforge.common.util.FakePlayerFactory.get(level,
				new com.mojang.authlib.GameProfile(java.util.UUID.nameUUIDFromBytes("aw_npcclass".getBytes(java.nio.charset.StandardCharsets.UTF_8)), "aw_npcclass"));
		player.moveTo(archer.getX() + 1, archer.getY(), archer.getZ());
		List<CompoundTag> sent = new ArrayList<>();
		try {
			NetworkHandler.sentForTests = (p, pkt) -> {
				if (p == player && pkt instanceof PacketGui gui) {
					sent.add(gui.getData());
				}
			};
			ContainerNpcInventory menu = (ContainerNpcInventory) NetworkHandler.createContainerForTest(NetworkHandler.GUI_NPC_INVENTORY, player, archer.getId(), 0, 0);
			menu.setCarried(new ItemStack(Items.IRON_SWORD));
			menu.clicked(0, 0, ClickType.PICKUP, player);
			check(helper, archer.getMainHandItem().isEmpty() && menu.getCarried().is(Items.IRON_SWORD), "the sword stays on the cursor");
			Optional<CompoundTag> refusal = sent.stream().filter(t -> t.contains("refused")).findFirst();
			check(helper, refusal.isPresent() && "guistrings.npc.inv.s.hand_class".equals(refusal.get().getString("refused")),
					"the screen is told guistrings.npc.inv.s.hand_class: " + sent);
			net.minecraft.nbt.ListTag keys = refusal.get().getList("refusedKeys", net.minecraft.nbt.Tag.TAG_STRING);
			check(helper, keys.size() == 2 && "entity.ancientwarfarenpc.combat.archer.name".equals(keys.getString(0)) && "guistrings.npc.gear.bow".equals(keys.getString(1)),
					"with the class name and the gear word: " + keys);
			sent.clear();
			menu.setCarried(new ItemStack(Items.BOW));
			menu.clicked(0, 0, ClickType.PICKUP, player);
			check(helper, archer.getMainHandItem().is(Items.BOW) && sent.stream().noneMatch(t -> t.contains("refused")), "a bow goes in without a refusal");
			menu.setCarried(ItemStack.EMPTY);
		} finally {
			NetworkHandler.sentForTests = null;
		}
		helper.succeed();
	}

	/* the eight class recipes: each marker is different, and each grid crafts its own class (no two recipes share it) */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE)
	public static void npcClassRecipesDistinct(GameTestHelper helper) {
		floor(helper);
		Set<net.minecraft.world.item.Item> markers = new HashSet<>();
		for (Object[] row : CLASS_RECIPES) {
			ItemStack marker = marker(row);
			check(helper, markers.add(marker.getItem()), "the marker " + marker + " is used twice");
			ItemStack spawner = craft(helper.getLevel(), (Boolean) row[1], marker);
			check(helper, row[0].equals(subtypeTag(spawner)) && ((Boolean) row[1] ? "combat" : "worker").equals(typeTag(spawner)),
					row[0] + "'s grid crafts " + typeTag(spawner) + " '" + subtypeTag(spawner) + "'");
		}
		helper.succeed();
	}

	/* a classed NPC picks up only its class's gear from the ground; a legacy one as before */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE)
	public static void npcClassGroundPickupFollowsClass(GameTestHelper helper) {
		floor(helper);
		NpcBase archer = place(helper, create(helper, "combat", "archer"), 4, 4);
		check(helper, !((net.shadowmage.ancientwarfare.npc.entity.NpcCombat) archer).canHoldItem(new ItemStack(Items.IRON_SWORD)), "a classed archer does not take a sword from the ground");
		check(helper, ((net.shadowmage.ancientwarfare.npc.entity.NpcCombat) archer).canHoldItem(new ItemStack(Items.BOW)), "it takes a bow");
		check(helper, ((net.shadowmage.ancientwarfare.npc.entity.NpcCombat) archer).canHoldItem(new ItemStack(Items.IRON_HELMET)), "and armour, as before");
		NpcBase legacy = place(helper, create(helper, "combat", ""), 8, 4);
		check(helper, ((net.shadowmage.ancientwarfare.npc.entity.NpcCombat) legacy).canHoldItem(new ItemStack(Items.IRON_SWORD)), "a legacy combat NPC takes a sword, as before");
		helper.succeed();
	}

	/* the bare Combat NPC and Worker spawner items say they become what they are handed; class spawners do not */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE)
	public static void npcClassLegacySpawnerTooltip(GameTestHelper helper) {
		java.util.function.Function<ItemStack, Boolean> says = stack -> {
			List<net.minecraft.network.chat.Component> lines = new ArrayList<>();
			stack.getItem().appendHoverText(stack, net.minecraft.world.item.Item.TooltipContext.EMPTY, lines, net.minecraft.world.item.TooltipFlag.NORMAL);
			return lines.stream().anyMatch(c -> c.getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents t && "item.ancientwarfare.npc_spawner.legacy".equals(t.getKey()));
		};
		check(helper, says.apply(ItemNpcSpawner.getStackForNpcType("combat", "")) && says.apply(ItemNpcSpawner.getStackForNpcType("worker", "")), "the bare Combat NPC and Worker say it");
		check(helper, !says.apply(ItemNpcSpawner.getStackForNpcType("combat", "archer")) && !says.apply(ItemNpcSpawner.getStackForNpcType("courier", "")), "an archer and a courier do not");
		helper.succeed();
	}

	/* a shift-click of another class's gear onto an empty-handed classed NPC moves nothing (not into the off hand) and says why */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "npcClassShiftClick")
	public static void npcClassShiftClickRefused(GameTestHelper helper) {
		floor(helper);
		ServerLevel level = helper.getLevel();
		NpcBase miner = place(helper, create(helper, "worker", "miner"), 4, 4);
		ServerPlayer player = net.neoforged.neoforge.common.util.FakePlayerFactory.get(level,
				new com.mojang.authlib.GameProfile(java.util.UUID.nameUUIDFromBytes("aw_npcclass2".getBytes(java.nio.charset.StandardCharsets.UTF_8)), "aw_npcclass2"));
		player.moveTo(miner.getX() + 1, miner.getY(), miner.getZ());
		List<CompoundTag> sent = new ArrayList<>();
		try {
			NetworkHandler.sentForTests = (p, pkt) -> {
				if (p == player && pkt instanceof PacketGui gui) {
					sent.add(gui.getData());
				}
			};
			ContainerNpcInventory menu = (ContainerNpcInventory) NetworkHandler.createContainerForTest(NetworkHandler.GUI_NPC_INVENTORY, player, miner.getId(), 0, 0);
			int hoeSlot = -1;
			for (int i = 8; i < menu.slots.size(); i++) {
				if (menu.slots.get(i).container == player.getInventory() && menu.slots.get(i).getContainerSlot() == 0) {
					hoeSlot = i;
				}
			}
			player.getInventory().setItem(0, new ItemStack(Items.IRON_HOE));
			menu.quickMoveStack(player, hoeSlot);
			check(helper, miner.getMainHandItem().isEmpty() && miner.getOffhandItem().isEmpty(), "the hoe is in neither hand: " + miner.getOffhandItem());
			check(helper, player.getInventory().getItem(0).is(Items.IRON_HOE), "it stays with the player");
			check(helper, sent.stream().anyMatch(t -> "guistrings.npc.inv.s.hand_class".equals(t.getString("refused"))), "the screen is told why: " + sent);
			player.getInventory().setItem(0, ItemStack.EMPTY);
		} finally {
			NetworkHandler.sentForTests = null;
		}
		helper.succeed();
	}

	/* a class word that is not a class of the NPC's type (edited data) loads as legacy */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE)
	public static void npcClassBadWordLoadsLegacy(GameTestHelper helper) {
		CompoundTag saved = new CompoundTag();
		create(helper, "worker", "").saveWithoutId(saved);
		saved.putString("npcClass", "archer");
		NpcBase worker = create(helper, "worker", "");
		worker.load(saved);
		check(helper, worker.getNpcClass().isEmpty(), "\"archer\" on a worker loads as legacy: '" + worker.getNpcClass() + "'");
		saved.putString("npcClass", "wizard");
		NpcBase again = create(helper, "worker", "");
		again.load(saved);
		check(helper, again.getNpcClass().isEmpty(), "\"wizard\" loads as legacy");
		saved.putString("npcClass", "miner");
		NpcBase miner = create(helper, "worker", "");
		miner.load(saved);
		check(helper, "miner".equals(miner.getNpcClass()), "\"miner\" on a worker is kept");
		helper.succeed();
	}
}
