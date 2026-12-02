package net.shadowmage.ancientwarfare.npc.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.core.network.NetworkHandler;
import net.shadowmage.ancientwarfare.npc.container.ContainerNpcInventory;
import net.shadowmage.ancientwarfare.npc.entity.NpcBase;
import net.shadowmage.ancientwarfare.npc.entity.NpcPlayerOwned;
import net.shadowmage.ancientwarfare.npc.init.AWNPCEntities;

import java.util.UUID;

/*
 * A creative player who is not an NPC's owner or on the owner's team can open that NPC's screen and promote it for
 * free; nothing else on the screen works for them (they get no orders, no inventory, no other screens of it). A survival
 * stranger still can't open it.
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class CreativeOpensNpcGameTests {
	private static final String TEMPLATE = "npc_empty";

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

	/* a player that takes packets (screens open through its connection) */
	private static ServerPlayer playerWithConnection(GameTestHelper helper, String name, GameType mode) {
		net.minecraft.server.MinecraftServer server = helper.getLevel().getServer();
		net.minecraft.server.network.CommonListenerCookie cookie = net.minecraft.server.network.CommonListenerCookie.createInitial(
				new com.mojang.authlib.GameProfile(UUID.randomUUID(), name), false);
		ServerPlayer p = new ServerPlayer(server, helper.getLevel(), cookie.gameProfile(), cookie.clientInformation()) {
			@Override
			public boolean isSpectator() {
				return false;
			}
		};
		net.minecraft.network.Connection connection = new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.SERVERBOUND);
		new io.netty.channel.embedded.EmbeddedChannel(connection);
		server.getPlayerList().placeNewPlayer(connection, p, cookie);
		p.setGameMode(mode);
		Vec3 at = Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(7, 2, 8)));
		p.teleportTo(helper.getLevel(), at.x, at.y, at.z, 0, 0);
		return p;
	}

	private static ServerPlayer owner(GameTestHelper helper, String name) {
		return net.neoforged.neoforge.common.util.FakePlayerFactory.get(helper.getLevel(),
				new com.mojang.authlib.GameProfile(UUID.nameUUIDFromBytes(name.getBytes(java.nio.charset.StandardCharsets.UTF_8)), name));
	}

	/* a soldier owned by someone else, at level 10 (Promote offered), holding an iron sword */
	private static NpcPlayerOwned soldier(GameTestHelper helper, ServerPlayer owner) {
		NpcBase created = AWNPCEntities.createNpc(helper.getLevel(), "combat", "soldier", "");
		if (!(created instanceof NpcPlayerOwned npc)) {
			throw new GameTestAssertException("could not create a soldier");
		}
		npc.setOwner(owner);
		npc.setFoodRemaining(6000);
		npc.setNoAi(true);
		Vec3 pos = Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(8, 2, 8)));
		npc.moveTo(pos.x, pos.y, pos.z, 0, 0);
		npc.setHomeAreaAtCurrentPosition();
		helper.getLevel().addFreshEntity(npc);
		npc.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
		npc.getLevelingStats().setLevel(10);
		return npc;
	}

	/*
	 * A right click on the NPC; true when the server opened a screen. The test's connection can't carry NeoForge's
	 * open-screen packet ("may not be sent to the client"), so that refusal, thrown while opening, counts as opened.
	 */
	private static boolean clickOpens(NpcPlayerOwned npc, ServerPlayer player) {
		try {
			InteractionResult r = npc.interact(player, InteractionHand.MAIN_HAND);
			return r.consumesAction() && player.containerMenu instanceof ContainerNpcInventory;
		}
		catch (RuntimeException e) {
			if (String.valueOf(e.getMessage()).contains("advanced_open_screen")) {
				return true;
			}
			throw e;
		}
	}

	/* the NPC screen as a creative stranger's click opens it */
	private static ContainerNpcInventory strangersScreen(NpcPlayerOwned npc, ServerPlayer player) {
		return ContainerNpcInventory.openedToPromote(() -> (ContainerNpcInventory) NetworkHandler.createContainerForTest(NetworkHandler.GUI_NPC_INVENTORY, player, npc.getId(), 0, 0));
	}

	private static void remove(GameTestHelper helper, ServerPlayer p) {
		helper.getLevel().getServer().getPlayerList().remove(p);
	}

	/* 1: a creative stranger opens the screen with a right click and promotes for free */
	@GameTest(template = TEMPLATE, timeoutTicks = 40, batch = "creativeOpensNpc")
	public static void creativeStrangerOpensAndPromotes(GameTestHelper helper) {
		if (net.shadowmage.ancientwarfare.gametest.GameTestSupport.skipMockServerPlayerTestWithEpicFight(helper, "creativeStrangerOpensAndPromotes")) {
			return;
		}
		floor(helper);
		ServerPlayer stranger = playerWithConnection(helper, "aw_cr_open1", GameType.CREATIVE);
		try {
			NpcPlayerOwned npc = soldier(helper, owner(helper, "aw_cr_owner1"));
			stranger.experienceLevel = 0;
			check(helper, clickOpens(npc, stranger), "the creative stranger's click did not open the NPC screen");
			ContainerNpcInventory screen = strangersScreen(npc, stranger);
			CompoundTag promote = new CompoundTag();
			promote.putBoolean("promote", true);
			screen.handlePacketData(promote);
			check(helper, npc.getTier() == 2 && stranger.experienceLevel == 0, "the creative stranger did not promote for free: tier " + npc.getTier());
			check(helper, npc.getFollowingEntity() == null, "opening the screen made it follow the stranger");
		}
		finally {
			remove(helper, stranger);
		}
		helper.succeed();
	}

	/* 2: a survival stranger still can't open the screen */
	@GameTest(template = TEMPLATE, timeoutTicks = 40, batch = "creativeOpensNpc")
	public static void survivalStrangerCannotOpen(GameTestHelper helper) {
		if (net.shadowmage.ancientwarfare.gametest.GameTestSupport.skipMockServerPlayerTestWithEpicFight(helper, "survivalStrangerCannotOpen")) {
			return;
		}
		floor(helper);
		ServerPlayer stranger = playerWithConnection(helper, "aw_cr_open2", GameType.SURVIVAL);
		try {
			NpcPlayerOwned npc = soldier(helper, owner(helper, "aw_cr_owner2"));
			check(helper, !clickOpens(npc, stranger) && stranger.containerMenu == stranger.inventoryMenu, "a survival stranger opened the NPC screen");
		}
		finally {
			remove(helper, stranger);
		}
		helper.succeed();
	}

	/*
	 * 3: on the screen a creative stranger opened, owner-only actions are refused: Use armoury, Set home, Follow, the
	 * NPC's gear slots, the creative controls; the sneak click gives no follow order either
	 */
	@GameTest(template = TEMPLATE, timeoutTicks = 40, batch = "creativeOpensNpc")
	public static void creativeStrangerOwnerOnlyRefused(GameTestHelper helper) {
		if (net.shadowmage.ancientwarfare.gametest.GameTestSupport.skipMockServerPlayerTestWithEpicFight(helper, "creativeStrangerOwnerOnlyRefused")) {
			return;
		}
		floor(helper);
		ServerPlayer stranger = playerWithConnection(helper, "aw_cr_open3", GameType.CREATIVE);
		try {
			NpcPlayerOwned npc = soldier(helper, owner(helper, "aw_cr_owner3"));
			stranger.setShiftKeyDown(true);
			boolean opened = clickOpens(npc, stranger);
			check(helper, npc.getFollowingEntity() == null && !opened, "a sneak click made the NPC follow the stranger or opened the screen");
			stranger.setShiftKeyDown(false);
			ContainerNpcInventory screen = strangersScreen(npc, stranger);
			BlockPos home = npc.getRestrictCenter();
			CompoundTag armoury = new CompoundTag();
			armoury.putString("set", "useArmoury");
			armoury.putBoolean("value", false);
			screen.handlePacketData(armoury);
			check(helper, npc.getUseArmoury(), "the stranger switched Use armoury off");
			npc.moveTo(npc.getX() + 3, npc.getY(), npc.getZ()); //Set home would make this its home
			CompoundTag setHome = new CompoundTag();
			setHome.putBoolean("setHome", true);
			screen.handlePacketData(setHome);
			CompoundTag follow = new CompoundTag();
			follow.putBoolean("togglefollow", true);
			screen.handlePacketData(follow);
			check(helper, npc.getRestrictCenter().equals(home) && npc.getFollowingEntity() == null, "the stranger set a home or a follow order");
			screen.clicked(0, 0, ClickType.PICKUP, stranger);
			check(helper, npc.getMainHandItem().is(Items.IRON_SWORD) && screen.getCarried().isEmpty(), "the stranger took the NPC's sword");
			stranger.containerMenu = screen; //what the open screen would be
			check(helper, !NetworkHandler.INSTANCE.clientMayOpen(stranger, NetworkHandler.GUI_NPC_CREATIVE, npc.getId(), 0, 0), "the stranger may open the NPC's creative controls");
			stranger.containerMenu = stranger.inventoryMenu;
			screen.sendInitData();
			check(helper, screen.lastInitSent != null && screen.lastInitSent.contains("mayCommand") && !screen.lastInitSent.getBoolean("mayCommand"),
					"the screen data does not tell the stranger's screen to grey the owner controls");
		}
		finally {
			remove(helper, stranger);
		}
		helper.succeed();
	}

	/* the German cost label fits the Promote tile with a two-digit cost */
	@GameTest(template = TEMPLATE, timeoutTicks = 20)
	public static void germanPromoteCostLabel(GameTestHelper helper) throws Exception {
		try (java.io.InputStream in = CreativeOpensNpcGameTests.class.getResourceAsStream("/assets/" + AncientWarfare.MOD_ID + "/lang/de_de.json")) {
			check(helper, in != null, "no de_de.json");
			com.google.gson.JsonObject de = com.google.gson.JsonParser.parseReader(new java.io.InputStreamReader(in, java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
			check(helper, "Befördern · %s St.".equals(de.get("guistrings.npc.promote_cost").getAsString()), "DE promote_cost: " + de.get("guistrings.npc.promote_cost"));
		}
		helper.succeed();
	}
}
