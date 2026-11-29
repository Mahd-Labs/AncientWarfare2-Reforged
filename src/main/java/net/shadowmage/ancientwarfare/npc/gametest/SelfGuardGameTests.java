package net.shadowmage.ancientwarfare.npc.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.npc.entity.NpcBase;
import net.shadowmage.ancientwarfare.npc.entity.NpcPlayerOwned;
import net.shadowmage.ancientwarfare.npc.init.AWNPCEntities;
import net.shadowmage.ancientwarfare.npc.npc_command.NpcCommand;

import java.util.List;

/*
 * An NPC cannot guard itself: the baton's Guard aimed at a selected NPC is refused for that NPC (its old order stays;
 * the other selected NPCs guard it), and a self-guard order read from a save is no order.
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class SelfGuardGameTests {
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

	private static NpcPlayerOwned soldier(GameTestHelper helper, String owner, int x, int z) {
		NpcBase created = AWNPCEntities.createNpc(helper.getLevel(), "combat", "soldier", "");
		if (!(created instanceof NpcPlayerOwned npc)) {
			throw new GameTestAssertException("could not create a soldier");
		}
		npc.setOwnerName(owner);
		npc.setFoodRemaining(6000);
		Vec3 pos = Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(x, 2, z)));
		npc.moveTo(pos.x, pos.y, pos.z, 0, 0);
		npc.setNoAi(true);
		helper.getLevel().addFreshEntity(npc);
		return npc;
	}

	/* the baton's Guard aimed at selected soldier A: A keeps its Move order, B (also selected) guards A */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "selfGuardBaton")
	public static void selfGuardRefusedByBaton(GameTestHelper helper) {
		if (net.shadowmage.ancientwarfare.gametest.GameTestSupport.skipMockServerPlayerTestWithEpicFight(helper, "selfGuardRefusedByBaton")) {
			return;
		}
		floor(helper);
		ServerPlayer player = helper.makeMockServerPlayerInLevel();
		String name = player.getGameProfile().getName();
		NpcPlayerOwned a = soldier(helper, name, 4, 4);
		NpcPlayerOwned b = soldier(helper, name, 8, 4);
		try {
			BlockPos spot = helper.absolutePos(new BlockPos(6, 2, 10));
			a.handlePlayerCommand(new NpcCommand.Command(NpcCommand.CommandType.MOVE, spot));
			ItemStack baton = new ItemStack(net.shadowmage.ancientwarfare.npc.init.AWNPCItems.WOODEN_COMMAND_BATON.get());
			net.shadowmage.ancientwarfare.npc.item.ItemCommandBaton.selectForDemo(baton, List.of(a, b));
			player.setItemInHand(InteractionHand.MAIN_HAND, baton);
			NpcCommand.handleServerCommand(player, NpcCommand.CommandType.GUARD, false, BlockPos.ZERO, a.getId());
			check(helper, a.getCurrentCommand().type == NpcCommand.CommandType.MOVE, "A took a Guard order on itself: " + a.getCurrentCommand().type);
			check(helper, b.getCurrentCommand().type == NpcCommand.CommandType.GUARD && b.getCurrentCommand().getEntityTarget(helper.getLevel()) == a, "B guards A");
			//the same through the NPC itself (any other caller)
			a.handlePlayerCommand(new NpcCommand.Command(NpcCommand.CommandType.GUARD, a.getId()));
			check(helper, a.getCurrentCommand().type == NpcCommand.CommandType.MOVE, "handlePlayerCommand took a Guard order on itself");
		}
		finally {
			a.discard();
			b.discard();
			helper.getLevel().getServer().getPlayerList().remove(player);
		}
		helper.succeed();
	}

	/* a save with a Guard order on the NPC itself (as the baton allowed before) loads with no order */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE)
	public static void selfGuardFromSaveIsNoOrder(GameTestHelper helper) {
		floor(helper);
		NpcPlayerOwned a = soldier(helper, "aw_selfguard2", 4, 4);
		NpcCommand.Command guardSelf = new NpcCommand.Command(NpcCommand.CommandType.GUARD, a.getId());
		check(helper, guardSelf.getEntityTarget(helper.getLevel()) == a, "the order's target is the soldier"); //also fills its UUID, as a running order does
		CompoundTag tag = a.saveWithoutId(new CompoundTag());
		tag.put("command", guardSelf.writeToNBT(new CompoundTag()));
		NpcPlayerOwned loaded = (NpcPlayerOwned) AWNPCEntities.createNpc(helper.getLevel(), "combat", "soldier", "");
		loaded.load(tag);
		check(helper, loaded.getUUID().equals(a.getUUID()), "the copy has the soldier's UUID");
		check(helper, loaded.getCurrentCommand().type == NpcCommand.CommandType.NONE, "a self-guard order from a save is no order: " + loaded.getCurrentCommand().type);
		//a Guard order on another entity is kept
		NpcPlayerOwned b = soldier(helper, "aw_selfguard2", 8, 4);
		NpcCommand.Command guardOther = new NpcCommand.Command(NpcCommand.CommandType.GUARD, b.getId());
		guardOther.getEntityTarget(helper.getLevel());
		CompoundTag tag2 = a.saveWithoutId(new CompoundTag());
		tag2.put("command", guardOther.writeToNBT(new CompoundTag()));
		NpcPlayerOwned loaded2 = (NpcPlayerOwned) AWNPCEntities.createNpc(helper.getLevel(), "combat", "soldier", "");
		loaded2.load(tag2);
		check(helper, loaded2.getCurrentCommand().type == NpcCommand.CommandType.GUARD, "a Guard order on another NPC is kept: " + loaded2.getCurrentCommand().type);
		helper.succeed();
	}
}
