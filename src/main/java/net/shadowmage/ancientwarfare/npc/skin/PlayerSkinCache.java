package net.shadowmage.ancientwarfare.npc.skin;

import net.minecraft.resources.ResourceLocation;

import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.function.LongSupplier;

/*
 * Player-name skins ("A player" in the skin screen). The name is whatever the server sent with the NPC's skin settings;
 * each client turns it into that player's skin itself, the way player heads do. This class only keeps the answers:
 * - asked every frame by the renderer, it never blocks: until a name is resolved the NPC keeps the fallback skin;
 * - a name is looked up only after it has been asked for SETTLE_MS without a break, so a name typed letter by letter in
 *   the skin screen does not look up "M", "Ma", "Mah"...;
 * - a name that does not resolve (unknown, no skin data, no network) is asked again only after RETRY_MS, and nothing is
 *   logged here;
 * - the fetch itself is installed by the client (AncientWarfareNPCClient); without one every name stays unresolved.
 */
public final class PlayerSkinCache {
	private PlayerSkinCache() {}

	public static final long SETTLE_MS = 1000;
	public static final long RETRY_MS = 10 * 60 * 1000;
	private static final long GAP_MS = 250;
	private static final int MAX_ENTRIES = 256;
	private static final java.util.regex.Pattern ACCOUNT_NAME = java.util.regex.Pattern.compile("[A-Za-z0-9_]{3,16}");

	public record Skin(ResourceLocation texture, boolean slim) {}

	/* name -> the skin, or empty when the name does not resolve; completes off the render thread */
	public static Function<String, CompletableFuture<Optional<Skin>>> fetcher = name -> CompletableFuture.completedFuture(Optional.empty());

	public static LongSupplier clock = System::currentTimeMillis;

	private enum State {WAITING, LOADING, DONE, FAILED}

	private static final class Entry {
		volatile State state = State.WAITING;
		volatile Skin skin;
		volatile long firstAsked;
		volatile long lastAsked;
		volatile long failedAt;

		Entry(long now) {
			firstAsked = now;
			lastAsked = now;
		}
	}

	private static final Map<String, Entry> entries = new ConcurrentHashMap<>();

	public static Optional<ResourceLocation> texture(String name) {
		Entry entry = ask(name);
		return entry == null || entry.skin == null ? Optional.empty() : Optional.of(entry.skin.texture());
	}

	public static boolean slim(String name) {
		Entry entry = ask(name);
		return entry != null && entry.skin != null && entry.skin.slim();
	}

	public static void clear() {
		entries.clear();
	}

	/* a Minecraft account name: 3 to 16 of a-z, 0-9 and _ */
	public static boolean isAccountName(String name) {
		return name != null && ACCOUNT_NAME.matcher(name).matches();
	}

	private static Entry ask(String name) {
		if (!isAccountName(name)) {
			return null;
		}
		String key = name.toLowerCase(Locale.ROOT);
		long now = clock.getAsLong();
		if (entries.size() >= MAX_ENTRIES && !entries.containsKey(key)) {
			entries.values().removeIf(e -> e.state == State.WAITING || e.state == State.FAILED);
		}
		Entry entry = entries.computeIfAbsent(key, k -> new Entry(now));
		switch (entry.state) {
			case WAITING -> {
				if (now - entry.lastAsked > GAP_MS) {
					entry.firstAsked = now; //asked again after a break: the settle time starts over
				}
				if (now - entry.firstAsked >= SETTLE_MS) {
					start(name, entry);
				}
			}
			case FAILED -> {
				if (now - entry.failedAt >= RETRY_MS) {
					entry.state = State.WAITING;
					entry.firstAsked = now;
				}
			}
			default -> {
			}
		}
		entry.lastAsked = now;
		return entry;
	}

	private static void start(String name, Entry entry) {
		entry.state = State.LOADING;
		CompletableFuture<Optional<Skin>> future;
		try {
			future = fetcher.apply(name);
		}
		catch (RuntimeException e) {
			future = CompletableFuture.completedFuture(Optional.empty());
		}
		future.whenComplete((skin, error) -> {
			if (error == null && skin != null && skin.isPresent()) {
				entry.skin = skin.get();
				entry.state = State.DONE;
			} else {
				entry.failedAt = clock.getAsLong();
				entry.state = State.FAILED;
			}
		});
	}
}
