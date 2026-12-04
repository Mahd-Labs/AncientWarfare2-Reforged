package net.shadowmage.ancientwarfare.core.registry;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/*
 * Copies of registry stores, for IRegistryDataParser.saveState: put back restores each store's contents in place. A map
 * value that is itself a collection or a map is copied too (one level), because parsers add to such values.
 */
public final class RegistryRollback {
	private RegistryRollback() {}

	public static Runnable save(Object... stores) {
		List<Runnable> restores = new ArrayList<>();
		for (Object store : stores) {
			restores.add(saveOne(store));
		}
		return () -> restores.forEach(Runnable::run);
	}

	@SuppressWarnings({"unchecked", "rawtypes"})
	private static Runnable saveOne(Object store) {
		if (store instanceof Map map) {
			Map copy = new HashMap();
			map.forEach((k, v) -> copy.put(k, copyValue(v)));
			return () -> {
				map.clear();
				copy.forEach((k, v) -> map.put(k, copyValue(v)));
			};
		}
		if (store instanceof Collection collection) {
			List copy = new ArrayList(collection);
			return () -> {
				collection.clear();
				collection.addAll(copy);
			};
		}
		throw new IllegalArgumentException("not a registry store: " + store);
	}

	@SuppressWarnings({"unchecked", "rawtypes"})
	private static Object copyValue(Object value) {
		if (value instanceof java.util.Set set) {
			return new java.util.HashSet(set);
		}
		if (value instanceof List list) {
			return new ArrayList(list);
		}
		if (value instanceof Map map) {
			return new HashMap(map);
		}
		return value;
	}
}
