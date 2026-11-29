package net.shadowmage.ancientwarfare.automation.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.automation.block.BlockWarehouseStorage;
import net.shadowmage.ancientwarfare.automation.init.AWAutomationBlocks;
import net.shadowmage.ancientwarfare.automation.tile.warehouse2.PortSettings;
import net.shadowmage.ancientwarfare.automation.tile.warehouse2.TileWarehouse;
import net.shadowmage.ancientwarfare.automation.tile.warehouse2.TileWarehouseNetworkLink;
import net.shadowmage.ancientwarfare.automation.tile.warehouse2.WarehouseLinkStorage;

import java.util.List;
import java.util.UUID;

/*
 * The warehouse network link without a storage mod loaded: its listing (kinds that pass the filter, true counts, cached
 * until the stock or the settings change), honest insert and extract limited by its mode, nothing while unlinked, no item
 * handler, In making the interfaces strict, owner-team settings, saving and the block's mode marks.
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class NetworkLinkGameTests {
	private static final String TEMPLATE = "automation_empty";
	private static final BlockPos CONTROL = new BlockPos(1, 2, 1);
	private static final BlockPos LINK = new BlockPos(6, 3, 6);

	private static void check(GameTestHelper helper, boolean condition, String message) {
		if (!condition) {
			helper.fail(message);
		}
	}

	private static ServerPlayer player(GameTestHelper helper, String name) {
		return net.neoforged.neoforge.common.util.FakePlayerFactory.get(helper.getLevel(),
				new com.mojang.authlib.GameProfile(UUID.nameUUIDFromBytes(name.getBytes(java.nio.charset.StandardCharsets.UTF_8)), name));
	}

	private static TileWarehouse warehouse(GameTestHelper helper, BlockWarehouseStorage.Size size) {
		helper.setBlock(CONTROL, AWAutomationBlocks.WAREHOUSE_CONTROL.get());
		helper.setBlock(new BlockPos(3, 2, 3), AWAutomationBlocks.WAREHOUSE_STORAGE.get().defaultBlockState().setValue(BlockWarehouseStorage.SIZE, size));
		TileWarehouse warehouse = helper.getBlockEntity(CONTROL);
		warehouse.setBounds(helper.absolutePos(new BlockPos(3, 2, 3)), helper.absolutePos(new BlockPos(8, 2, 8)));
		return warehouse;
	}

	private static TileWarehouseNetworkLink link(GameTestHelper helper) {
		helper.setBlock(LINK, AWAutomationBlocks.WAREHOUSE_NETWORK_LINK.get());
		return helper.getBlockEntity(LINK);
	}

	private static boolean ready(TileWarehouse warehouse, TileWarehouseNetworkLink link) {
		return warehouse.getMaxStorage() > 0 && link.getController().isPresent();
	}

	private static int listed(WarehouseLinkStorage storage, ItemStack kind) {
		for (WarehouseLinkStorage.Entry e : storage.listing()) {
			if (ItemStack.isSameItemSameComponents(e.stack(), kind)) {
				return e.count();
			}
		}
		return 0;
	}

	/* 1 and 2: 640 iron and 3 diamond swords are listed with their counts; Allow [iron] lists only iron and gives no sword */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 200)
	public static void linkListsTrueCountsAndFilters(GameTestHelper helper) {
		TileWarehouse warehouse = warehouse(helper, BlockWarehouseStorage.Size.LARGE);
		TileWarehouseNetworkLink link = link(helper);
		boolean[] done = {false};
		helper.onEachTick(() -> {
			if (done[0] || !ready(warehouse, link)) {
				return;
			}
			done[0] = true;
			for (int i = 0; i < 10; i++) {
				warehouse.tryAdd(new ItemStack(Items.IRON_INGOT, 64));
			}
			warehouse.tryAdd(new ItemStack(Items.DIAMOND_SWORD, 3));
			WarehouseLinkStorage storage = link.storage();
			check(helper, storage.listing().size() == 2, "two kinds listed: " + storage.listing());
			check(helper, listed(storage, new ItemStack(Items.IRON_INGOT)) == 640 && listed(storage, new ItemStack(Items.DIAMOND_SWORD)) == 3,
					"iron 640, swords 3: " + storage.listing());
			link.getSettings().filterMode = PortSettings.FilterMode.ALLOW;
			link.getSettings().filter.set(0, new ItemStack(Items.IRON_INGOT));
			link.onSettingsChanged();
			check(helper, storage.listing().size() == 1 && listed(storage, new ItemStack(Items.IRON_INGOT)) == 640, "Allow [iron]: only iron: " + storage.listing());
			check(helper, storage.extract(new ItemStack(Items.DIAMOND_SWORD), 3, false) == 0 && warehouse.getCountOf(new ItemStack(Items.DIAMOND_SWORD)) == 3,
					"a sword is not given through the filter");
			helper.succeed();
		});
	}

	/* 3 and 4: a new link is Out: no insert, extract simulates and gives 3 swords; In: no extract, insert simulates and adds the same n */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 200)
	public static void linkModeLimitsTheNetwork(GameTestHelper helper) {
		TileWarehouse warehouse = warehouse(helper, BlockWarehouseStorage.Size.LARGE);
		TileWarehouseNetworkLink link = link(helper);
		check(helper, link.getSettings().mode == PortSettings.Mode.OUT, "a new link is Out");
		boolean[] done = {false};
		helper.onEachTick(() -> {
			if (done[0] || !ready(warehouse, link)) {
				return;
			}
			done[0] = true;
			ItemStack sword = new ItemStack(Items.DIAMOND_SWORD);
			ItemStack cobble = new ItemStack(Items.COBBLESTONE);
			warehouse.tryAdd(sword.copyWithCount(3));
			WarehouseLinkStorage storage = link.storage();
			check(helper, storage.insert(cobble, 64, true) == 0 && storage.insert(cobble, 64, false) == 0 && warehouse.getCountOf(cobble) == 0, "Out: nothing goes in");
			check(helper, storage.extract(sword, 3, true) == 3 && warehouse.getCountOf(sword) == 3, "Out: extract simulates 3 and leaves the stock");
			check(helper, storage.extract(sword, 3, false) == 3 && warehouse.getCountOf(sword) == 0, "Out: extract gives 3, none left");
			warehouse.tryAdd(sword.copyWithCount(2));
			link.getSettings().mode = PortSettings.Mode.IN;
			link.onSettingsChanged();
			check(helper, storage.extract(sword, 2, true) == 0 && storage.extract(sword, 2, false) == 0 && warehouse.getCountOf(sword) == 2, "In: nothing comes out");
			long simulated = storage.insert(cobble, 64, true);
			long done64 = storage.insert(cobble, 64, false);
			check(helper, simulated == 64 && done64 == 64 && warehouse.getCountOf(cobble) == 64, "In: insert simulates and adds 64: " + simulated + " / " + done64 + " / " + warehouse.getCountOf(cobble));
			helper.succeed();
		});
	}

	/* 5: near full, an insert's simulate equals what the execute then takes (an honest part) */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 200)
	public static void linkInsertHonestWhenNearlyFull(GameTestHelper helper) {
		TileWarehouse warehouse = warehouse(helper, BlockWarehouseStorage.Size.SMALL);
		TileWarehouseNetworkLink link = link(helper);
		link.getSettings().mode = PortSettings.Mode.IN;
		boolean[] done = {false};
		helper.onEachTick(() -> {
			if (done[0] || !ready(warehouse, link)) {
				return;
			}
			done[0] = true;
			int max = warehouse.getMaxStorage();
			ItemStack dirt = new ItemStack(Items.DIRT);
			int fill = Math.max(0, max - 40);
			while (fill > 0) {
				int n = Math.min(64, fill);
				ItemStack rest = warehouse.tryAdd(dirt.copyWithCount(n));
				fill -= n - rest.getCount();
				if (!rest.isEmpty()) {
					break;
				}
			}
			ItemStack cobble = new ItemStack(Items.COBBLESTONE);
			long simulated = link.storage().insert(cobble, 64, true);
			long taken = link.storage().insert(cobble, 64, false);
			check(helper, simulated == taken && taken < 64 && warehouse.getCountOf(cobble) == taken, "simulate " + simulated + " = execute " + taken + " (room " + max + ")");
			helper.succeed();
		});
	}

	/* 6: two listings with no change are the same list (no rebuild); a take rebuilds it and moved stockVersion */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 200)
	public static void linkListingCachedUntilStockChanges(GameTestHelper helper) {
		TileWarehouse warehouse = warehouse(helper, BlockWarehouseStorage.Size.LARGE);
		TileWarehouseNetworkLink link = link(helper);
		boolean[] done = {false};
		helper.onEachTick(() -> {
			if (done[0] || !ready(warehouse, link)) {
				return;
			}
			done[0] = true;
			warehouse.tryAdd(new ItemStack(Items.IRON_INGOT, 64));
			warehouse.tryAdd(new ItemStack(Items.BREAD, 5));
			WarehouseLinkStorage storage = link.storage();
			List<WarehouseLinkStorage.Entry> first = storage.listing();
			int rebuilds = storage.rebuilds;
			check(helper, storage.listing() == first && storage.rebuilds == rebuilds, "no change: the same list, no rebuild");
			int version = warehouse.stockVersion();
			warehouse.takeOne(new ItemStack(Items.BREAD));
			check(helper, warehouse.stockVersion() != version, "the take moved stockVersion");
			List<WarehouseLinkStorage.Entry> after = storage.listing();
			check(helper, after != first && storage.rebuilds == rebuilds + 1 && listed(storage, new ItemStack(Items.BREAD)) == 4, "the take rebuilt it: bread " + listed(storage, new ItemStack(Items.BREAD)));
			helper.succeed();
		});
	}

	/* 7: unlinked, and after its controller is broken: lists nothing, moves nothing, throws nothing */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 200)
	public static void linkUnlinkedDoesNothing(GameTestHelper helper) {
		TileWarehouseNetworkLink lone = link(helper);
		ItemStack iron = new ItemStack(Items.IRON_INGOT);
		check(helper, lone.storage().listing().isEmpty() && lone.storage().insert(iron, 5, false) == 0 && lone.storage().extract(iron, 5, false) == 0, "unlinked: nothing");
		TileWarehouse warehouse = warehouse(helper, BlockWarehouseStorage.Size.LARGE);
		int[] phase = {0};
		helper.onEachTick(() -> {
			if (phase[0] == 0 && ready(warehouse, lone)) {
				warehouse.tryAdd(iron.copyWithCount(10));
				check(helper, listed(lone.storage(), iron) == 10, "linked: 10 iron listed");
				helper.destroyBlock(CONTROL);
				phase[0] = 1;
				check(helper, lone.storage().listing().isEmpty() && lone.storage().extract(iron, 5, false) == 0 && lone.storage().insert(iron, 5, true) == 0,
						"the controller broken: nothing");
				helper.succeed();
			}
		});
	}

	/* 8: no item handler on any side, and a hopper below a linked Out link with stock takes nothing in 100 ticks */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 300)
	public static void linkHasNoItemHandler(GameTestHelper helper) {
		TileWarehouse warehouse = warehouse(helper, BlockWarehouseStorage.Size.LARGE);
		TileWarehouseNetworkLink link = link(helper);
		helper.setBlock(LINK.below(), Blocks.HOPPER.defaultBlockState().setValue(HopperBlock.FACING, Direction.DOWN));
		long[] start = {-1};
		helper.onEachTick(() -> {
			if (start[0] < 0 && ready(warehouse, link)) {
				warehouse.tryAdd(new ItemStack(Items.IRON_INGOT, 64));
				BlockPos at = helper.absolutePos(LINK);
				check(helper, helper.getLevel().getCapability(Capabilities.ItemHandler.BLOCK, at, null) == null, "no item handler (no side)");
				for (Direction d : Direction.values()) {
					check(helper, helper.getLevel().getCapability(Capabilities.ItemHandler.BLOCK, at, d) == null, "no item handler on " + d);
				}
				start[0] = helper.getTick();
			} else if (start[0] >= 0 && helper.getTick() - start[0] >= 100) {
				HopperBlockEntity hopper = helper.getBlockEntity(LINK.below());
				check(helper, hopper.isEmpty() && warehouse.getCountOf(new ItemStack(Items.IRON_INGOT)) == 64, "the hopper took nothing");
				helper.succeed();
			}
		});
	}

	/* 9 and 10: an In link makes the interfaces strict, Out does not; only the warehouse owner's team changes it */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 200)
	public static void linkInStrictAndOwnerTeamOnly(GameTestHelper helper) {
		TileWarehouse warehouse = warehouse(helper, BlockWarehouseStorage.Size.LARGE);
		TileWarehouseNetworkLink link = link(helper);
		ServerPlayer owner = player(helper, "aw_link_owner");
		ServerPlayer stranger = player(helper, "aw_link_other");
		warehouse.setOwner(owner);
		boolean[] done = {false};
		helper.onEachTick(() -> {
			if (done[0] || !ready(warehouse, link)) {
				return;
			}
			done[0] = true;
			check(helper, !warehouse.hasInPort(), "Out: interfaces not strict");
			BlockPos at = link.getBlockPos();
			owner.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 1.5);
			stranger.moveTo(at.getX() + 1.5, at.getY(), at.getZ() + 0.5);
			CompoundTag in = new CompoundTag();
			in.putString("set", "mode");
			in.putString("value", "IN");
			try {
				net.shadowmage.ancientwarfare.core.network.NetworkHandler.sentForTests = (p, pkt) -> {};
				net.shadowmage.ancientwarfare.automation.container.ContainerWarehousePort theirs = (net.shadowmage.ancientwarfare.automation.container.ContainerWarehousePort)
						net.shadowmage.ancientwarfare.core.network.NetworkHandler.createContainerForTest(net.shadowmage.ancientwarfare.core.network.NetworkHandler.GUI_WAREHOUSE_PORT, stranger, at.getX(), at.getY(), at.getZ());
				check(helper, theirs.isLink, "the screen knows it is a link");
				theirs.handlePacketData(in);
				check(helper, link.getSettings().mode == PortSettings.Mode.OUT && !link.mayChange(stranger), "a stranger's change is refused");
				net.shadowmage.ancientwarfare.automation.container.ContainerWarehousePort mine = (net.shadowmage.ancientwarfare.automation.container.ContainerWarehousePort)
						net.shadowmage.ancientwarfare.core.network.NetworkHandler.createContainerForTest(net.shadowmage.ancientwarfare.core.network.NetworkHandler.GUI_WAREHOUSE_PORT, owner, at.getX(), at.getY(), at.getZ());
				mine.handlePacketData(in);
				check(helper, link.getSettings().mode == PortSettings.Mode.IN, "the owner's change is applied");
			} finally {
				net.shadowmage.ancientwarfare.core.network.NetworkHandler.sentForTests = null;
			}
			check(helper, warehouse.hasInPort(), "In: interfaces strict");
			helper.succeed();
		});
	}

	/* 11: without AE2 or Refined Storage 2 the link knows it has nobody to talk to (the screen's REFUSE line) */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 100)
	public static void linkKnowsNoStorageModLoaded(GameTestHelper helper) {
		check(helper, !TileWarehouseNetworkLink.storageModLoaded(), "neither AE2 nor Refined Storage 2 loaded in this run");
		helper.succeed();
	}

	private static String mode(GameTestHelper helper, BlockPos pos) {
		return helper.getBlockState(pos).getValue(net.shadowmage.ancientwarfare.automation.block.BlockWarehousePort.MODE).getSerializedName();
	}

	/* 12: mode and filter come back from a save, the block shows the mode, and a saved link without a mode loads Out */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 100)
	public static void linkSavedAndReloaded(GameTestHelper helper) {
		TileWarehouseNetworkLink link = link(helper);
		check(helper, "out".equals(mode(helper, LINK)), "a new link shows Out: " + mode(helper, LINK));
		link.getSettings().mode = PortSettings.Mode.BOTH;
		link.getSettings().filterMode = PortSettings.FilterMode.BLOCK;
		link.getSettings().filter.set(2, new ItemStack(Items.COBBLESTONE));
		link.onSettingsChanged();
		check(helper, "both".equals(mode(helper, LINK)), "the block shows Both: " + mode(helper, LINK));
		CompoundTag saved = link.saveWithFullMetadata(helper.getLevel().registryAccess());
		link.getSettings().mode = PortSettings.Mode.OUT;
		link.getSettings().filterMode = PortSettings.FilterMode.ALLOW;
		link.getSettings().filter.set(2, ItemStack.EMPTY);
		link.loadWithComponents(saved, helper.getLevel().registryAccess());
		check(helper, link.getSettings().mode == PortSettings.Mode.BOTH && link.getSettings().filterMode == PortSettings.FilterMode.BLOCK
				&& link.getSettings().filter.get(2).is(Items.COBBLESTONE), "mode and filter came back");
		CompoundTag noMode = saved.copy();
		noMode.getCompound("settings").remove("mode");
		link.loadWithComponents(noMode, helper.getLevel().registryAccess());
		check(helper, link.getSettings().mode == PortSettings.Mode.OUT, "a saved link without a mode is Out: " + link.getSettings().mode);
		helper.succeed();
	}

	/* the link's idle line counts in the singular for one kind, in English and German */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 20)
	public static void linkIdleOneKindSingular(GameTestHelper helper) {
		java.util.Map<String, String> words = new java.util.LinkedHashMap<>();
		for (String lang : List.of("en_us", "de_de")) {
			try (java.io.InputStream in = AncientWarfare.class.getResourceAsStream("/assets/ancientwarfare/lang/" + lang + ".json")) {
				com.google.gson.JsonObject json = com.google.gson.JsonParser.parseReader(new java.io.InputStreamReader(in, java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
				for (int total : new int[] {1, 4}) {
					net.minecraft.network.chat.Component text = net.shadowmage.ancientwarfare.automation.container.ContainerWarehousePort.linkIdleText(total);
					net.minecraft.network.chat.contents.TranslatableContents tc = (net.minecraft.network.chat.contents.TranslatableContents) text.getContents();
					String pattern = json.get(tc.getKey()).getAsString();
					words.put(lang + " " + total, tc.getArgs().length == 0 ? pattern : String.format(pattern, tc.getArgs()));
				}
			} catch (java.io.IOException e) {
				throw new net.minecraft.gametest.framework.GameTestAssertException("lang " + lang + ": " + e);
			}
		}
		check(helper, words.get("en_us 1").equals("Shows 1 kind, true counts."), "EN one: " + words.get("en_us 1"));
		check(helper, words.get("en_us 4").equals("Shows 4 kinds, true counts."), "EN four: " + words.get("en_us 4"));
		check(helper, words.get("de_de 1").equals("Zeigt 1 Art, volle Zahl."), "DE one: " + words.get("de_de 1"));
		check(helper, words.get("de_de 4").equals("Zeigt 4 Arten, volle Zahl."), "DE four: " + words.get("de_de 4"));
		helper.succeed();
	}
}
