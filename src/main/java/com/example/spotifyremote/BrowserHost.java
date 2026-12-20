package com.example.spotifyremote;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * Plays songs in ONE dedicated, minimised Chrome/Edge window (own profile, remote-debugging port).
 * Every new song replaces the previous tab, so tabs never pile up and the window never steals focus.
 * The browser closes itself after 10 minutes without music and when the game exits.
 */
public final class BrowserHost {
	private static final int PORT = 9333;
	private static final String BASE = "http://127.0.0.1:" + PORT;
	private static final long IDLE_MS = 10 * 60 * 1000L;

	private static final ExecutorService EX = Executors.newSingleThreadExecutor(r -> daemon(r, "SpotifyRemote-Browser"));
	private static final ScheduledExecutorService WATCH = Executors.newSingleThreadScheduledExecutor(r -> daemon(r, "SpotifyRemote-Watch"));

	private static Process proc;
	private static final Set<String> owned = new HashSet<>();
	private static boolean adopted, watching, hooked;
	private static volatile long lastPlaying = System.currentTimeMillis();

	private BrowserHost() {}

	private static Thread daemon(Runnable r, String name) {
		Thread t = new Thread(r, name);
		t.setDaemon(true);
		return t;
	}

	/** Plays a URL (YouTube Music watch link) without opening a new tab or taking focus. */
	public static void playUrl(String url) {
		EX.execute(() -> {
			try {
				if (Config.hiddenBrowser && findBrowser() != null) {
					openHidden(url);
				} else {
					Launcher.open(url);
				}
				GameFocus.restoreSoon();
			} catch (Exception e) {
				SpotifyRemoteClient.LOGGER.warn("Browser error: {}", e.toString());
				SpotifyRemoteClient.toast("Browser error: " + e.getMessage());
			}
		});
	}

	/** Shows a normal window of the music browser (for logging in to YouTube Music). */
	public static void showWindow() {
		EX.execute(() -> {
			try {
				Path exe = findBrowser();
				if (exe == null) { SpotifyRemoteClient.toast("Chrome/Edge not found"); return; }
				synchronized (BrowserHost.class) { ensureRunning(); }
				new ProcessBuilder(exe.toString(), "--user-data-dir=" + profileDir(), "--new-window", "https://music.youtube.com")
					.redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start();
			} catch (Exception e) {
				SpotifyRemoteClient.toast("Browser error: " + e.getMessage());
			}
		});
	}

	public static void closeAsync() {
		EX.execute(BrowserHost::close);
		SpotifyRemoteClient.toast("Music browser closed");
	}

	// ------------------------------------------------------------------ internals
	private static synchronized void openHidden(String url) throws Exception {
		ensureRunning();
		List<String> old = new ArrayList<>(owned);
		owned.clear();
		String json = http("PUT", BASE + "/json/new?" + url, 4000);
		String id = JsonParser.parseString(json).getAsJsonObject().get("id").getAsString();
		owned.add(id);
		for (String o : old) {
			try { http("GET", BASE + "/json/close/" + o, 2000); } catch (IOException ignored) {}
		}
	}

	private static void ensureRunning() throws Exception {
		if (alive()) {
			if (!adopted) { adoptPages(); adopted = true; }
			startWatch();
			return;
		}
		Path exe = findBrowser();
		if (exe == null) throw new IOException("Chrome/Edge not found");
		Path profile = profileDir();
		Files.createDirectories(profile);
		ProcessBuilder pb = new ProcessBuilder(exe.toString(),
			"--user-data-dir=" + profile,
			"--remote-debugging-port=" + PORT,
			"--remote-allow-origins=*",
			"--autoplay-policy=no-user-gesture-required",
			"--start-minimized",
			"--no-first-run", "--no-default-browser-check",
			"--disable-extensions", "--disable-sync", "--disable-background-networking",
			"--disable-features=Translate",
			"about:blank");
		pb.redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD);
		proc = pb.start();
		if (!hooked) {
			hooked = true;
			Runtime.getRuntime().addShutdownHook(new Thread(BrowserHost::close));
		}
		for (int i = 0; i < 40 && !alive(); i++) Thread.sleep(250);
		if (!alive()) throw new IOException("Browser did not start");
		adoptPages();
		adopted = true;
		startWatch();
	}

	private static void adoptPages() {
		owned.clear();
		try {
			JsonArray arr = JsonParser.parseString(http("GET", BASE + "/json/list", 2000)).getAsJsonArray();
			for (JsonElement e : arr) {
				JsonObject o = e.getAsJsonObject();
				if (o.has("type") && "page".equals(o.get("type").getAsString())) owned.add(o.get("id").getAsString());
			}
		} catch (Exception ignored) {}
	}

	private static void startWatch() {
		if (watching) return;
		watching = true;
		lastPlaying = System.currentTimeMillis();
		WATCH.scheduleWithFixedDelay(() -> {
			long now = System.currentTimeMillis();
			if (NowPlaying.get().playing()) lastPlaying = now;
			else if (proc != null && proc.isAlive() && now - lastPlaying > IDLE_MS) close();
		}, 30, 30, TimeUnit.SECONDS);
	}

	public static synchronized void close() {
		owned.clear();
		adopted = false;
		if (proc != null) {
			proc.descendants().forEach(ProcessHandle::destroy);
			proc.destroy();
			proc = null;
		}
	}

	private static boolean alive() {
		try {
			http("GET", BASE + "/json/version", 600);
			return true;
		} catch (Exception e) {
			return false;
		}
	}

	private static Path profileDir() {
		return FabricLoader.getInstance().getGameDir().resolve("spotifyremote-browser");
	}

	private static Path findBrowser() {
		List<String> c = new ArrayList<>();
		String pf = System.getenv("ProgramFiles"), pf86 = System.getenv("ProgramFiles(x86)"), local = System.getenv("LOCALAPPDATA");
		if (pf != null) { c.add(pf + "\\Google\\Chrome\\Application\\chrome.exe"); c.add(pf + "\\Microsoft\\Edge\\Application\\msedge.exe"); }
		if (pf86 != null) { c.add(pf86 + "\\Google\\Chrome\\Application\\chrome.exe"); c.add(pf86 + "\\Microsoft\\Edge\\Application\\msedge.exe"); }
		if (local != null) c.add(local + "\\Google\\Chrome\\Application\\chrome.exe");
		for (String s : c) {
			Path p = Path.of(s);
			if (Files.exists(p)) return p;
		}
		return null;
	}

	private static String http(String method, String url, int timeoutMs) throws IOException {
		HttpURLConnection c = (HttpURLConnection) URI.create(url).toURL().openConnection();
		c.setRequestMethod(method);
		c.setConnectTimeout(timeoutMs);
		c.setReadTimeout(timeoutMs);
		if (method.equals("PUT")) {
			c.setDoOutput(true);
			c.setFixedLengthStreamingMode(0);
			c.getOutputStream().close();
		}
		int code = c.getResponseCode();
		if (code >= 400) throw new IOException("HTTP " + code);
		try (InputStream in = c.getInputStream()) {
			return new String(in.readAllBytes(), StandardCharsets.UTF_8);
		}
	}
}
