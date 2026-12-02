package net.shadowmage.ancientwarfare.npc.container;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.shadowmage.ancientwarfare.core.container.ContainerTileBase;
import net.shadowmage.ancientwarfare.npc.gamedata.CapitalTag;
import net.shadowmage.ancientwarfare.npc.tile.TileCapitalHall;
import net.shadowmage.ancientwarfare.npc.xmod.IStructureHooks;
import net.shadowmage.ancientwarfare.npc.xmod.NpcXmod;

import javax.annotation.Nullable;
import java.util.function.BiFunction;

/*
 * The Capital view: what anyone who is not the claimer's side sees of a capital hall. No slots (neither the hall's nor
 * the player's), and the only thing it takes from the client is a claim: a name, range, clear or structures request
 * through this screen changes nothing on the hall.
 */
public class ContainerCapitalView extends ContainerTileBase<TileCapitalHall> {
	/* server: what a claim press does (the structure module's claim; replaceable for tests) */
	public static BiFunction<net.minecraft.server.level.ServerPlayer, TileCapitalHall, IStructureHooks.ClaimResult> onClaim =
			(player, hall) -> NpcXmod.structure().claimCapital(player, hall.getBlockPos());
	/* the compound with a refusal's two strip lines (component JSON) */
	public static final String REFUSE = "refuse";

	/* client: the last refusal's strip and until when it shows (milliseconds) */
	@Nullable
	public net.shadowmage.ancientwarfare.core.gui.kit.StripText refusal;
	public long refusalUntil;

	/* client: the hall's data, null until received */
	@Nullable
	public CapitalTag data;
	/* the showcase set the data: the server's answer does not replace them */
	public boolean dataForChecks;

	public ContainerCapitalView(Player player, int x, int y, int z) {
		super(player, x, y, z);
	}

	@Override
	public void sendInitData() {
		CompoundTag tag = new CompoundTag();
		CapitalTag.write(tileEntity, player, tag);
		sendDataToClient(tag);
	}

	@Override
	public void handlePacketData(CompoundTag tag) {
		if (player.level().isClientSide) {
			if (tag.contains(CapitalTag.KEY) && !dataForChecks) {
				data = CapitalTag.read(tag);
				refreshGui();
			}
			if (tag.contains(REFUSE)) {
				CompoundTag r = tag.getCompound(REFUSE);
				refusal = net.shadowmage.ancientwarfare.core.gui.kit.StripText.refused(line(r, "line1"), r.contains("line2") ? line(r, "line2") : null);
				refusalUntil = net.minecraft.Util.getMillis() + REFUSAL_MS;
			}
			return;
		}
		if (tag.contains("claim") && player instanceof net.minecraft.server.level.ServerPlayer sp) {
			IStructureHooks.ClaimResult result = onClaim.apply(sp, tileEntity);
			if (result.claimed() && !(sp instanceof net.neoforged.neoforge.common.util.FakePlayer)) {
				//the claimer's side now opens the hall as its town hall
				net.shadowmage.ancientwarfare.core.network.NetworkHandler.INSTANCE.openGui(sp, tileEntity.guiFor(sp), tileEntity.getBlockPos());
				return;
			}
			CompoundTag reply = new CompoundTag();
			CapitalTag.write(tileEntity, player, reply);
			if (result.line1() != null) {
				CompoundTag r = new CompoundTag();
				r.putString("line1", net.minecraft.network.chat.Component.Serializer.toJson(result.line1(), player.registryAccess()));
				if (result.line2() != null) {
					r.putString("line2", net.minecraft.network.chat.Component.Serializer.toJson(result.line2(), player.registryAccess()));
				}
				reply.put(REFUSE, r);
			}
			sendDataToClient(reply);
		}
		//anything else (name, range, clear, structures) is ignored
	}

	/* a refusal stays on the strip this long */
	public static final long REFUSAL_MS = 10000;

	private net.minecraft.network.chat.Component line(CompoundTag r, String key) {
		net.minecraft.network.chat.Component c = net.minecraft.network.chat.Component.Serializer.fromJson(r.getString(key), player.registryAccess());
		return c == null ? net.minecraft.network.chat.Component.empty() : c;
	}

	/* client: the Claim button */
	public void claim() {
		CompoundTag tag = new CompoundTag();
		tag.putBoolean("claim", true);
		sendDataToServer(tag);
	}

	@Override
	public ItemStack transferStackInSlot(Player player, int slotClickedIndex) {
		return ItemStack.EMPTY;
	}
}
