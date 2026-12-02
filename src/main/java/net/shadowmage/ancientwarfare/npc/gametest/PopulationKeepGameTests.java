package net.shadowmage.ancientwarfare.npc.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.core.owner.Owner;
import net.shadowmage.ancientwarfare.npc.AncientWarfareNPC;
import net.shadowmage.ancientwarfare.npc.config.AWNPCStatics;
import net.shadowmage.ancientwarfare.npc.entity.NpcBase;
import net.shadowmage.ancientwarfare.npc.entity.NpcPlayerOwned;
import net.shadowmage.ancientwarfare.npc.gamedata.PopulationCap;
import net.shadowmage.ancientwarfare.npc.gamedata.PopulationData;
import net.shadowmage.ancientwarfare.npc.init.AWNPCEntities;

import java.util.UUID;

/*
 * The population count keeps NPCs: by default an unseen NPC is never forgotten (so an unloaded base keeps counting),
 * and an NPC owned by name only counts under its owner's UUID as soon as it joins while that owner is online.
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class PopulationKeepGameTests {
	private static final String TEMPLATE = "npc_empty";

	private static void check(GameTestHelper helper, boolean condition, String message) {
		if (!condition) {
			throw new GameTestAssertException(message);
		}
	}

	/* population_forget_days defaults to 0, and with 0 the self-check keeps an entry however old */
	@GameTest(template = TEMPLATE, timeoutTicks = 20, batch = "populationKeepConfig")
	public static void forgetDaysDefaultNever(GameTestHelper helper) throws ReflectiveOperationException {
		java.lang.reflect.Field f = AWNPCStatics.class.getDeclaredField("populationForgetDaysValue");
		f.setAccessible(true);
		ModConfigSpec.IntValue value = (ModConfigSpec.IntValue) f.get(AncientWarfareNPC.statics);
		check(helper, value.getDefault() == 0, "population_forget_days defaults to " + value.getDefault());
		int days = AWNPCStatics.populationForgetDays;
		UUID id = UUID.randomUUID();
		PopulationData data = PopulationData.get(helper.getLevel());
		try {
			AWNPCStatics.populationForgetDays = 0;
			data.seen(id, "aw_pk_never_owner", -100L * 24000L);
			PopulationCap.selfCheck(helper.getLevel().getServer());
			check(helper, data.contains(id), "with 0 the self-check forgot an old entry");
		}
		finally {
			data.remove(id);
			AWNPCStatics.populationForgetDays = days;
		}
		helper.succeed();
	}

	/* an NPC owned by name only that joins while its owner is online counts under the owner's UUID at once */
	@GameTest(template = TEMPLATE, timeoutTicks = 20, batch = "populationKeep")
	public static void nameOwnedJoinCountsUnderOnlineUuid(GameTestHelper helper) {
		if (net.shadowmage.ancientwarfare.gametest.GameTestSupport.skipMockServerPlayerTestWithEpicFight(helper, "nameOwnedJoinCountsUnderOnlineUuid")) {
			return;
		}
		String name = "aw_pk_named";
		CompoundTag ownerTag = new CompoundTag();
		ownerTag.putString("ownerName", name);
		Owner byName = Owner.deserializeFromNBT(ownerTag); //no UUID, as for an owner set while offline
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
		p.setGameMode(GameType.SURVIVAL);
		try {
			PopulationData data = PopulationData.get(helper.getLevel());
			NpcBase created = AWNPCEntities.createNpc(helper.getLevel(), "worker", "farmer", "");
			if (!(created instanceof NpcPlayerOwned npc)) {
				throw new GameTestAssertException("could not create a worker");
			}
			npc.setOwner(byName);
			npc.setNoAi(true);
			Vec3 pos = Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(8, 2, 8)));
			npc.moveTo(pos.x, pos.y, pos.z, 0, 0);
			helper.getLevel().addFreshEntity(npc);
			check(helper, data.count(p.getUUID().toString()) == 1 && data.count(PopulationData.nameKey(name)) == 0,
					"the name-owned NPC counts under the UUID " + data.count(p.getUUID().toString()) + ", under the name " + data.count(PopulationData.nameKey(name)));
			npc.discard();
		}
		finally {
			server.getPlayerList().remove(p);
		}
		helper.succeed();
	}
}
