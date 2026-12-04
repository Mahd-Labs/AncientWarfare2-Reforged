package net.shadowmage.ancientwarfare.core.registry;

import com.google.gson.JsonObject;

public interface IRegistryDataParser {
	String getName();

	void parse(JsonObject json);

	/*
	 * Saves what parse() changes, before an owner's override file (config/ancientwarfare/registry) is parsed. When that
	 * file fails halfway, the loader runs the returned restore and loads the built-in file instead. null: this parser
	 * cannot put a half-read file back, so the registry stays as far as the override got and the built-in file is not
	 * loaded (the log says so).
	 */
	@javax.annotation.Nullable
	default Runnable saveState() {
		return null;
	}
}
