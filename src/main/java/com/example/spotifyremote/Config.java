package com.example.spotifyremote;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;

import java.nio.file.Files;
import java.nio.file.Path;

/** User settings, saved to config/spotifyremote.json. */
public final class Config {
	public static float hue = 258f;      // 0..360
	public static float sat = 1f;        // 0..1.3
	public static float bri = 1f;        // 0.4..1.2
	public static float opacity = 0.78f; // 0.25..1
	public static boolean hud = true;
	public static boolean sparkles = true;
	public static boolean hiddenBrowser = true;
	public static float hudX = 0.5f;     // HUD centre, 0..1 of screen width
	public static float hudY = 0f;       // HUD top, 0..1 of free screen height
	public static float hudScale = 1f;   // 0.6..2

	private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("spotifyremote.json");

	private Config() {}

	public static void load() {
		try {
			if (Files.exists(FILE)) {
				JsonObject j = JsonParser.parseString(Files.readString(FILE)).getAsJsonObject();
				hue = f(j, "hue", hue);
				sat = f(j, "sat", sat);
				bri = f(j, "bri", bri);
				opacity = f(j, "opacity", opacity);
				hud = b(j, "hud", hud);
				sparkles = b(j, "sparkles", sparkles);
				hiddenBrowser = b(j, "hiddenBrowser", hiddenBrowser);
				hudX = Math.max(0f, Math.min(1f, f(j, "hudX", hudX)));
				hudY = Math.max(0f, Math.min(1f, f(j, "hudY", hudY)));
				hudScale = Math.max(0.6f, Math.min(2f, f(j, "hudScale", hudScale)));
			}
		} catch (Exception e) {
			SpotifyRemoteClient.LOGGER.warn("Config load failed: {}", e.toString());
		}
		Glass.applyTheme();
	}

	public static void save() {
		try {
			JsonObject j = new JsonObject();
			j.addProperty("hue", hue);
			j.addProperty("sat", sat);
			j.addProperty("bri", bri);
			j.addProperty("opacity", opacity);
			j.addProperty("hud", hud);
			j.addProperty("sparkles", sparkles);
			j.addProperty("hiddenBrowser", hiddenBrowser);
			j.addProperty("hudX", hudX);
			j.addProperty("hudY", hudY);
			j.addProperty("hudScale", hudScale);
			Files.writeString(FILE, j.toString());
		} catch (Exception e) {
			SpotifyRemoteClient.LOGGER.warn("Config save failed: {}", e.toString());
		}
	}

	public static void resetColors() {
		hue = 258f; sat = 1f; bri = 1f; opacity = 0.78f;
		Glass.applyTheme();
		save();
	}

	public static void resetHud() {
		hudX = 0.5f; hudY = 0f; hudScale = 1f;
		save();
	}

	private static float f(JsonObject j, String k, float d) {
		return j.has(k) && !j.get(k).isJsonNull() ? j.get(k).getAsFloat() : d;
	}

	private static boolean b(JsonObject j, String k, boolean d) {
		return j.has(k) && !j.get(k).isJsonNull() ? j.get(k).getAsBoolean() : d;
	}
}
