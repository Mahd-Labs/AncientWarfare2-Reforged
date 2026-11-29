package net.shadowmage.ancientwarfare.npc.gui;

import net.shadowmage.ancientwarfare.core.container.ContainerBase;
import net.shadowmage.ancientwarfare.core.util.SongPlayData;
import net.shadowmage.ancientwarfare.npc.container.ContainerNpcBard;
import net.shadowmage.ancientwarfare.npc.entity.NpcBase;

public class GuiNpcBard extends GuiBardBase<ContainerNpcBard> {

	public GuiNpcBard(ContainerBase container) {
		super(container);
	}

	@Override
	protected SongPlayData data() {
		return getContainer().data;
	}

	@Override
	protected NpcBase bard() {
		return getContainer().entity;
	}

	@Override
	protected void sendToServer() {
		getContainer().sendTuneDataToServer();
	}
}
