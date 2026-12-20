package com.example.spotifyremote;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Keyless song search.
 *  - YT Music: scrapes YouTube's public search page (unofficial, may break if YouTube changes it).
 *  - Spotify: Spotify's own search needs a login, so songs are listed from Apple's free iTunes Search API,
 *    and clicking opens Spotify's search for that song.
 */
public final class MusicSearch {
	public enum Source { YTMUSIC, SPOTIFY }

	public record Result(String title, String artist, String duration, String thumbUrl, String id) {}

	private static final String UA =
		"Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Safari/537.36";

	private MusicSearch() {}

	public static List<Result> search(Source source, String q) throws IOException {
		return source == Source.YTMUSIC ? youtube(q) : itunes(q);
	}

	/**
	 * YT Music: plays in the hidden, reused browser window (no new tabs, no focus steal).
	 * Spotify: opens Spotify's search page (you pick the song there), Shift = in the Spotify app.
	 */
	public static void open(Source source, Result r, boolean inApp) {
		if (source == Source.YTMUSIC) {
			BrowserHost.playUrl("https://music.youtube.com/watch?v=" + r.id());
			return;
		}
		String q = (r.title() + " " + r.artist()).trim();
		String uri = (inApp ? "spotify:search:" : "https://open.spotify.com/search/") + encPath(q);
		try { Launcher.open(uri); } catch (IOException e) { throw new RuntimeException(e); }
	}

	/** Finds a cover picture URL for a playing song: iTunes artwork if the title matches, else the first YouTube thumbnail. */
	public static String coverUrl(String title, String artist) {
		String q = (title + " " + artist).trim();
		String t = title.toLowerCase();
		try {
			for (Result r : itunes(q)) {
				String rt = r.title().toLowerCase();
				if (!r.thumbUrl().isEmpty() && (rt.contains(t) || t.contains(rt))) {
					return r.thumbUrl().replace("100x100", "300x300");
				}
			}
		} catch (Exception ignored) {}
		try {
			List<Result> r = youtube(q);
			if (!r.isEmpty()) return r.get(0).thumbUrl();
		} catch (Exception ignored) {}
		return "";
	}

	// ------------------------------------------------------------------ YouTube
	private static List<Result> youtube(String q) throws IOException {
		String url = "https://www.youtube.com/results?search_query=" + enc(q) + "&sp=EgIQAQ%253D%253D";
		String html = get(url, true);
		int i = html.indexOf("ytInitialData = ");
		if (i < 0) throw new IOException("YouTube page format changed");
		int start = html.indexOf('{', i);
		int end = html.indexOf(";</script>", start);
		if (start < 0 || end < 0) throw new IOException("YouTube page format changed");
		JsonElement root = JsonParser.parseString(html.substring(start, end));
		List<JsonObject> renderers = new ArrayList<>();
		collect(root, "videoRenderer", renderers, 8);
		List<Result> out = new ArrayList<>();
		for (JsonObject v : renderers) {
			String id = str(v, "videoId");
			String title = runs(v, "title");
			if (id.isEmpty() || title.isEmpty()) continue;
			String channel = runs(v, "ownerText");
			if (channel.isEmpty()) channel = runs(v, "longBylineText");
			String len = "";
			if (v.has("lengthText") && v.get("lengthText").isJsonObject()) len = str(v.getAsJsonObject("lengthText"), "simpleText");
			out.add(new Result(title, channel, len, "https://i.ytimg.com/vi/" + id + "/mqdefault.jpg", id));
		}
		return out;
	}

	private static void collect(JsonElement e, String key, List<JsonObject> out, int max) {
		if (out.size() >= max || e == null) return;
		if (e.isJsonObject()) {
			JsonObject o = e.getAsJsonObject();
			if (o.has(key) && o.get(key).isJsonObject()) {
				out.add(o.getAsJsonObject(key));
				return;
			}
			for (var en : o.entrySet()) collect(en.getValue(), key, out, max);
		} else if (e.isJsonArray()) {
			for (JsonElement c : e.getAsJsonArray()) collect(c, key, out, max);
		}
	}

	private static String runs(JsonObject o, String key) {
		if (!o.has(key) || !o.get(key).isJsonObject()) return "";
		JsonObject t = o.getAsJsonObject(key);
		if (t.has("runs") && t.get("runs").isJsonArray() && t.getAsJsonArray("runs").size() > 0) {
			return str(t.getAsJsonArray("runs").get(0).getAsJsonObject(), "text");
		}
		return str(t, "simpleText");
	}

	// ------------------------------------------------------------------ iTunes (for the Spotify tab)
	private static List<Result> itunes(String q) throws IOException {
		String body = get("https://itunes.apple.com/search?media=music&entity=song&limit=10&term=" + enc(q), false);
		JsonObject j = JsonParser.parseString(body).getAsJsonObject();
		List<Result> out = new ArrayList<>();
		if (!j.has("results")) return out;
		JsonArray arr = j.getAsJsonArray("results");
		for (JsonElement e : arr) {
			JsonObject o = e.getAsJsonObject();
			String title = str(o, "trackName");
			if (title.isEmpty()) continue;
			long ms = o.has("trackTimeMillis") && !o.get("trackTimeMillis").isJsonNull() ? o.get("trackTimeMillis").getAsLong() : 0;
			long s = ms / 1000;
			String dur = ms > 0 ? (s / 60) + ":" + String.format("%02d", s % 60) : "";
			out.add(new Result(title, str(o, "artistName"), dur, str(o, "artworkUrl100"), str(o, "trackId")));
		}
		return out;
	}

	// ------------------------------------------------------------------ helpers
	private static String str(JsonObject o, String k) {
		return o.has(k) && !o.get(k).isJsonNull() && o.get(k).isJsonPrimitive() ? o.get(k).getAsString() : "";
	}

	private static String enc(String s) { return URLEncoder.encode(s, StandardCharsets.UTF_8); }

	private static String encPath(String s) { return enc(s).replace("+", "%20"); }

	private static String get(String url, boolean browserLike) throws IOException {
		HttpURLConnection c = (HttpURLConnection) URI.create(url).toURL().openConnection();
		c.setConnectTimeout(8000);
		c.setReadTimeout(12000);
		c.setRequestProperty("User-Agent", UA);
		if (browserLike) {
			c.setRequestProperty("Accept-Language", "en-US,en;q=0.9");
			c.setRequestProperty("Cookie", "CONSENT=YES+1");
		}
		int code = c.getResponseCode();
		if (code >= 400) throw new IOException("HTTP " + code);
		try (InputStream in = c.getInputStream()) {
			return new String(in.readAllBytes(), StandardCharsets.UTF_8);
		}
	}
}
