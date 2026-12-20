package com.example.spotifyremote;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Loads the now-playing cover (local image file) and search thumbnails (web) and draws them.
 * Minecraft 26.x replaced the texture / render system, so pictures are decoded with ImageIO, shrunk to a small
 * square and drawn as coloured pixels (no GPU texture needed).
 */
public final class Images {
	/** A square picture: n x n ARGB pixels, plus a cache of the last size it was drawn at. */
	public static final class Tex {
		final int[] px;
		final int n;
		private int cacheSize = -1;
		private int[] cache;

		Tex(int[] px, int n) { this.px = px; this.n = n; }

		/** Box-filtered copy at size x size (cached for the most recent size). */
		int[] at(int size) {
			if (size == cacheSize) return cache;
			int[] out = new int[size * size];
			for (int y = 0; y < size; y++) {
				int sy0 = y * n / size, sy1 = Math.max(sy0 + 1, (y + 1) * n / size);
				for (int x = 0; x < size; x++) {
					int sx0 = x * n / size, sx1 = Math.max(sx0 + 1, (x + 1) * n / size);
					long r = 0, g = 0, b = 0, a = 0;
					int cnt = 0;
					for (int yy = sy0; yy < sy1 && yy < n; yy++) {
						for (int xx = sx0; xx < sx1 && xx < n; xx++) {
							int c = px[yy * n + xx];
							a += (c >>> 24) & 255; r += (c >> 16) & 255; g += (c >> 8) & 255; b += c & 255;
							cnt++;
						}
					}
					if (cnt == 0) cnt = 1;
					// slight posterising so flat areas merge into longer runs (fewer draw calls)
					int rgb = (((int) (r / cnt)) << 16 | ((int) (g / cnt)) << 8 | (int) (b / cnt)) & 0xF8F8F8;
					out[y * size + x] = ((int) (a / cnt) << 24) | rgb;
				}
			}
			cache = out;
			cacheSize = size;
			return out;
		}
	}

	private static final int COVER_N = 54, THUMB_N = 17;

	private static final ExecutorService IO = Executors.newFixedThreadPool(3, r -> {
		Thread t = new Thread(r, "SpotifyRemote-Images");
		t.setDaemon(true);
		return t;
	});

	// now-playing cover
	private static Tex coverTex;
	private static String loadedPath = "";
	private static volatile String loadingPath = "";

	// search thumbnails (touched on the render thread only, except the sets)
	private static final Map<String, Tex> thumbs = new LinkedHashMap<>(16, 0.75f, true) {
		@Override
		protected boolean removeEldestEntry(Map.Entry<String, Tex> e) { return size() > 40; }
	};
	private static final Set<String> loading = ConcurrentHashMap.newKeySet();
	private static final Set<String> failed = new HashSet<>();

	private Images() {}

	public static Tex cover(NowPlaying.State s) {
		if (!s.active()) return null;
		String path = s.coverPath();
		if (!path.isEmpty()) {
			if (path.equals(loadedPath)) {
				if (coverTex != null) return coverTex;
				// the Windows thumbnail could not be decoded: fall through to the online fallback
			} else {
				if (!path.equals(loadingPath)) {
					loadingPath = path; // cleared only when the render thread has finished with this load
					IO.execute(() -> {
						Path p = Path.of(path);
						Tex t = null;
						try {
							t = square(ImageIO.read(new ByteArrayInputStream(Files.readAllBytes(p))), COVER_N);
						} catch (Throwable e) {
							SpotifyRemoteClient.LOGGER.warn("Cover load failed: {}", e.toString());
						}
						Tex loaded = t;
						Minecraft.getInstance().execute(() -> {
							coverTex = loaded;
							loadedPath = path;
							loadingPath = "";
							try { Files.deleteIfExists(p); } catch (Exception ignored) {}
						});
					});
				}
				return null;
			}
		}
		return fallback(s);
	}

	// ---- fallback: no cover from Windows, so look the song up online (iTunes artwork, then YouTube thumbnail)
	private static final Map<String, String> coverUrls = new ConcurrentHashMap<>();
	private static final Set<String> coverAsking = ConcurrentHashMap.newKeySet();

	private static Tex fallback(NowPlaying.State s) {
		if (s.title().isEmpty()) return null;
		String key = s.title() + "|" + s.artist();
		String url = coverUrls.get(key);
		if (url == null) {
			if (coverAsking.add(key)) {
				String title = s.title(), artist = s.artist();
				IO.execute(() -> {
					String u = MusicSearch.coverUrl(title, artist);
					coverUrls.put(key, u);
					SpotifyRemoteClient.LOGGER.info("Fallback cover for '{}': {}", key, u.isEmpty() ? "none found" : u);
				});
			}
			return null;
		}
		return url.isEmpty() ? null : webTex(url, COVER_N);
	}

	/** Returns the thumbnail if it is loaded, otherwise starts loading it and returns null. */
	public static Tex thumb(String url) {
		if (url == null || url.isEmpty()) return null;
		return webTex(url, THUMB_N);
	}

	private static Tex webTex(String url, int n) {
		String key = url + "#" + n;
		Tex t = thumbs.get(key);
		if (t != null) return t;
		if (!failed.contains(key) && loading.add(key)) {
			IO.execute(() -> {
				try {
					Tex tex = square(ImageIO.read(new ByteArrayInputStream(download(url))), n);
					Minecraft.getInstance().execute(() -> {
						thumbs.put(key, tex);
						loading.remove(key);
					});
				} catch (Throwable e) {
					SpotifyRemoteClient.LOGGER.warn("Image failed ({}): {}", url, e.toString());
					Minecraft.getInstance().execute(() -> { failed.add(key); loading.remove(key); });
				}
			});
		}
		return null;
	}

	private static byte[] download(String url) throws Exception {
		HttpURLConnection c = (HttpURLConnection) URI.create(url).toURL().openConnection();
		c.setRequestProperty("User-Agent", "Mozilla/5.0 SpotifyRemote");
		c.setConnectTimeout(8000);
		c.setReadTimeout(10000);
		try (InputStream in = c.getInputStream()) { return in.readAllBytes(); }
	}

	/** Centre-crops to a square and shrinks to n x n (area average). Works for PNG and JPEG. */
	private static Tex square(BufferedImage src, int n) {
		if (src == null) throw new IllegalArgumentException("unsupported image");
		int w = src.getWidth(), h = src.getHeight();
		int side = Math.min(w, h), ox = (w - side) / 2, oy = (h - side) / 2;
		int[] out = new int[n * n];
		for (int y = 0; y < n; y++) {
			int sy0 = oy + y * side / n, sy1 = Math.max(sy0 + 1, oy + (y + 1) * side / n);
			for (int x = 0; x < n; x++) {
				int sx0 = ox + x * side / n, sx1 = Math.max(sx0 + 1, ox + (x + 1) * side / n);
				long a = 0, r = 0, g = 0, b = 0;
				int cnt = 0;
				for (int yy = sy0; yy < sy1 && yy < h; yy++) {
					for (int xx = sx0; xx < sx1 && xx < w; xx++) {
						int c = src.getRGB(xx, yy);
						a += (c >>> 24) & 255; r += (c >> 16) & 255; g += (c >> 8) & 255; b += c & 255;
						cnt++;
					}
				}
				if (cnt == 0) cnt = 1;
				out[y * n + x] = ((int) (a / cnt) << 24) | ((int) (r / cnt) << 16) | ((int) (g / cnt) << 8) | (int) (b / cnt);
			}
		}
		return new Tex(out, n);
	}

	/** Draws the picture into a size x size box (respects Glass.alpha). */
	public static void drawSquare(GuiGraphicsExtractor ctx, Tex t, int x, int y, int size) {
		int al = (int) (255 * Glass.alpha);
		if (al < 4) return;
		int[] px = t.at(size);
		for (int row = 0; row < size; row++) {
			int col = 0;
			while (col < size) {
				int c = px[row * size + col];
				int end = col + 1;
				while (end < size && px[row * size + end] == c) end++;
				int pa = (int) (((c >>> 24) & 255) * (al / 255f));
				if (pa >= 4) ctx.fill(x + col, y + row, x + end, y + row + 1, (pa << 24) | (c & 0xFFFFFF));
				col = end;
			}
		}
	}
}
