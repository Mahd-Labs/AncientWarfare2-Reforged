package net.shadowmage.ancientwarfare.core.compat;

import net.neoforged.fml.ModList;

import java.util.HashSet;
import java.util.Set;

/*
 * Optional integrations that run only when their mod is loaded: the FTB Teams team viewer (core/compat/ftbteams).
 * JEI and Epic Fight hook in through their own entry points.
 */
public class CompatLoader {
	private static Set<ICompat> compats = new HashSet<>();

	public static void registerCompat(ICompat compat) {
		compats.add(compat);
	}

	public static void init() {
		for (ICompat compat : compats) {
			if (ModList.get().isLoaded(compat.getModId())) {
				compat.init();
			}
		}
	}
}
