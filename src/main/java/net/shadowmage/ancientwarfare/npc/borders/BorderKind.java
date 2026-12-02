package net.shadowmage.ancientwarfare.npc.borders;

/*
 * What a border box is, and the one place its colour is chosen. Capitals add their kinds here (gold for a capital,
 * red for one that refuses the viewer); the packet carries the kind, the renderer reads the colour from it.
 */
public enum BorderKind {
	/* a town hall the viewer may command */
	HALL(0x60D060),
	/* a capital the viewer's side holds, or one nobody holds yet */
	CAPITAL(0xE0B040),
	/* a capital held by another side */
	CAPITAL_OTHER(0xE05050);

	private final int rgb;

	BorderKind(int rgb) {
		this.rgb = rgb;
	}

	public int rgb() {
		return rgb;
	}

	public static BorderKind byId(int id) {
		BorderKind[] all = values();
		return id >= 0 && id < all.length ? all[id] : HALL;
	}
}
