package net.shadowmage.ancientwarfare.npc.gametest;

import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.core.inventory.ItemHashEntry;
import net.shadowmage.ancientwarfare.core.inventory.ItemQuantityMap;
import net.shadowmage.ancientwarfare.npc.entity.NpcPlayerOwned;
import net.shadowmage.ancientwarfare.npc.init.AWNPCEntities;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/*
 * NPCs spawned together look for gear at different ticks of their 100-tick rhythm; the warehouse's index keys keep
 * their stack and hash and the quantity map behaves as before.
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class CheckSpreadGameTests {
	private static final String TEMPLATE = "npc_empty";

	private static void check(GameTestHelper helper, boolean condition, String message) {
		if (!condition) {
			helper.fail(message);
		}
	}

	/* 50 soldiers added in one tick: their first checks fall in at least 20 different ticks, all within the first 100 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, timeoutTicks = 300)
	public static void checkSpreadFirstChecksApart(GameTestHelper helper) {
		for (int x = 0; x < 16; x++) {
			for (int z = 0; z < 16; z++) {
				helper.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
			}
		}
		ServerPlayer owner = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.nameUUIDFromBytes("aw_spread".getBytes(StandardCharsets.UTF_8)), "aw_spread"));
		List<NpcPlayerOwned> npcs = new ArrayList<>();
		long spawned = helper.getLevel().getGameTime();
		for (int i = 0; i < 50; i++) {
			NpcPlayerOwned npc = (NpcPlayerOwned) AWNPCEntities.createNpc(helper.getLevel(), "combat", "soldier", "");
			npc.setOwner(owner);
			npc.setFoodRemaining(6000);
			Vec3 pos = Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(1 + (i % 7) * 2, 2, 1 + (i / 7) * 2)));
			npc.moveTo(pos.x, pos.y, pos.z, 0, 0);
			npc.setHomeAreaAtCurrentPosition();
			npc.setHomeSetByPlayer(true);
			helper.getLevel().addFreshEntity(npc);
			npcs.add(npc);
		}
		helper.runAfterDelay(160, () -> {
			Set<Long> ticks = new HashSet<>();
			for (NpcPlayerOwned npc : npcs) {
				long at = npc.fetchGearAI == null ? -1 : npc.fetchGearAI.firstCheckAt;
				check(helper, at >= spawned && at <= spawned + 110, "a first check within the first 100 ticks: " + (at - spawned));
				ticks.add(at);
			}
			check(helper, ticks.size() >= 20, "first checks in " + ticks.size() + " different ticks, want 20 or more");
			helper.succeed();
		});
	}

	/* keys keep the stack they were made from (count 1) and their hash; equal stacks give equal keys; the map's counts as before */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE)
	public static void checkSpreadIndexKeys(GameTestHelper helper) {
		ItemStack named = new ItemStack(Items.IRON_SWORD, 1);
		named.set(DataComponents.CUSTOM_NAME, Component.literal("Edge"));
		ItemHashEntry a = new ItemHashEntry(named);
		ItemHashEntry b = new ItemHashEntry(named.copyWithCount(1));
		ItemHashEntry plain = new ItemHashEntry(new ItemStack(Items.IRON_SWORD));
		check(helper, a.equals(b) && a.hashCode() == b.hashCode(), "equal stacks give equal keys");
		check(helper, !a.equals(plain), "another name is another key");
		check(helper, ItemStack.isSameItemSameComponents(a.getItemStack(), named) && a.getItemStack().getCount() == 1, "the key's stack is the one given, count 1");
		check(helper, a.getItemStack() == a.getItemStack(), "the key keeps one stack");
		check(helper, ItemHashEntry.readFromNBT(a.writeToNBT()).equals(a), "a key read back from its tag equals it");
		named.setCount(5);
		named.set(DataComponents.CUSTOM_NAME, Component.literal("Changed"));
		check(helper, a.equals(b) && a.getItemStack().getHoverName().getString().equals("Edge"), "changing the given stack later does not change the key");
		ItemQuantityMap map = new ItemQuantityMap();
		map.addCount(new ItemStack(Items.STONE), 5);
		map.addCount(new ItemStack(Items.STONE), 3);
		check(helper, map.getCount(new ItemStack(Items.STONE)) == 8, "counts add");
		map.decreaseCount(new ItemHashEntry(new ItemStack(Items.STONE)), 2);
		check(helper, map.getCount(new ItemStack(Items.STONE)) == 6, "decrease by key");
		map.decreaseCount(new ItemStack(Items.STONE), 10);
		check(helper, !map.contains(new ItemStack(Items.STONE)) && map.getCount(new ItemStack(Items.STONE)) == 0, "at 0 the kind leaves the map");
		map.decreaseCount(new ItemStack(Items.DIRT), 1);
		check(helper, map.keySet().isEmpty(), "decreasing a kind not held does nothing");
		ItemQuantityMap other = new ItemQuantityMap();
		other.addCount(new ItemStack(Items.STONE), 4);
		map.addAll(other);
		map.addAll(other);
		check(helper, map.getCount(new ItemStack(Items.STONE)) == 8, "addAll merges");
		helper.succeed();
	}
}
