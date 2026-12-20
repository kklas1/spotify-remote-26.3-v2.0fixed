package com.example.spotifyremote;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.List;

/** Themeable glass music panel: now playing, song search (YT Music / Spotify) and a colour settings page. */
public class SpotifyScreen extends Screen {
	private static final int W = 300, H = 224, TOP = 8;
	private static final int ROWS = 4, ROW_H = 22;
	private static final long ANIM_NS = 230_000_000L;

	/** {hue, saturation, brightness} */
	private static final float[][] PRESETS = {
		{258, 1f, 1f},       // lavender
		{320, 1f, 1f},       // pink
		{205, 1f, 1f},       // sky
		{155, 0.9f, 0.95f},  // mint
		{20, 0.95f, 1f},     // peach
		{350, 1.05f, 0.95f}, // rose
		{45, 1f, 1f},        // gold
		{0, 0f, 0.95f}       // mono
	};

	private static MusicSearch.Source source = MusicSearch.Source.YTMUSIC;
	private static volatile List<MusicSearch.Result> ytResults = List.of();
	private static volatile List<MusicSearch.Result> spResults = List.of();
	private volatile String note = "";

	private EditBox field;
	private long openAt = 0, closeAt = 0;
	private boolean closing = false, animDone = false;
	private int scroll = 0;
	private boolean settingsOpen = false;
	private int dragging = -1;
	private boolean seekDrag = false;
	private float seekFrac = 0f;

	public SpotifyScreen() {
		super(Component.literal("Music"));
	}

	/** The game keeps running while the panel is open. */
	public boolean isPauseScreen() { return false; }

	/** No blur, no darkening. */
	@Override
	public void extractBackground(GuiGraphicsExtractor ctx, int mouseX, int mouseY, float delta) {}

	@Override
	protected void init() {
		NowPlaying.start();
		String old = field != null ? field.getValue() : "";
		field = new EditBox(this.font, px() + 20, TOP + 102, W - 40, 10, Component.empty());
		field.setBordered(false);
		field.setMaxLength(80);
		field.setHint(Component.literal("Search songs, press Enter"));
		field.setValue(old);
		this.addWidget(field);
		if (openAt == 0) openAt = System.nanoTime();
	}

	@Override
	public void onClose() {
		if (closing) return;
		closing = true;
		closeAt = System.nanoTime();
		Config.save();
	}

	// ------------------------------------------------------------------ geometry
	private int px() { return (this.width - W) / 2; }
	private int tx() { return px() + 80; }
	private int btnX(int i) { return tx() + 64 + i * 32; }
	private int btnY() { return TOP + 52; }
	private int listY() { return TOP + 124; }
	private int gearX() { return px() + W - 26; }
	private int gearY() { return TOP + 8; }

	// settings geometry
	private int sliderX() { return px() + 84; }
	private static final int SLIDER_W = 150;
	private int sliderY(int i) { return TOP + 116 + i * 16; }
	private int swatchX(int i) { return px() + 14 + i * 30; }
	private int swatchY() { return TOP + 94; }
	private int toggleY() { return TOP + 184; }
	private int actionY() { return TOP + 204; }

	private static final int BAR_W = 210;

	private boolean inSeekBar(double mx, double my) { return inRect(mx, my, tx() - 4, TOP + 38, BAR_W + 8, 12); }

	private float fracAt(double mx) { return (float) Math.max(0.0, Math.min(1.0, (mx - tx()) / (double) BAR_W)); }

	private boolean inCircle(double mx, double my, int x, int y, int size) {
		return Math.hypot(mx - (x + size / 2.0), my - (y + size / 2.0)) <= size / 2.0;
	}

	private boolean inRect(double mx, double my, int x, int y, int w, int h) {
		return mx >= x && mx < x + w && my >= y && my < y + h;
	}

	private List<MusicSearch.Result> current() {
		return source == MusicSearch.Source.YTMUSIC ? ytResults : spResults;
	}

	// ------------------------------------------------------------------ rendering
	private static float easeOutBack(float t) {
		float c1 = 1.70158f, c3 = c1 + 1f, u = t - 1f;
		return 1f + c3 * u * u * u + c1 * u * u;
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor ctx, int mouseX, int mouseY, float delta) {
		long now = System.nanoTime();
		float scale, alpha;
		if (!closing) {
			float p = Math.min(1f, (now - openAt) / (float) ANIM_NS);
			scale = 0.6f + 0.4f * easeOutBack(p);
			alpha = Math.min(1f, p * 1.6f);
			animDone = p >= 1f;
		} else {
			float q = Math.min(1f, (now - closeAt) / (float) ANIM_NS);
			if (q >= 1f) { this.minecraft.gui.setScreen(null); return; }
			scale = 1f - 0.18f * q * q;
			alpha = 1f - q;
			animDone = false;
		}

		Glass.alpha = alpha;
		var m = ctx.pose();
		m.pushMatrix();
		m.translate(this.width / 2f, (float) TOP);
		m.scale(scale, scale);
		m.translate(-this.width / 2f, (float) -TOP);
		try {
			drawPanel(ctx, mouseX, mouseY, delta);
		} finally {
			m.popMatrix();
			Glass.alpha = 1f;
		}
	}

	private static String fmt(long ms) {
		long s = Math.max(0, ms / 1000);
		return (s / 60) + ":" + String.format("%02d", s % 60);
	}

	private void drawPanel(GuiGraphicsExtractor ctx, int mx, int my, float delta) {
		int px = px(), py = TOP, tx = tx();
		boolean ready = animDone && !closing;
		NowPlaying.State s = NowPlaying.get();

		Glass.panel(ctx, px, py, W, H, 16);

		// ---- cover
		Glass.rounded(ctx, px + 10, py + 10, 60, 60, 6, 0xCCF3ECFF);
		Images.Tex cover = Images.cover(s);
		if (cover != null) {
			Images.drawSquare(ctx, cover, px + 13, py + 13, 54);
		} else {
			Glass.rounded(ctx, px + 28, py + 28, 24, 24, 12, 0xFFEBDDFF);
		}

		// ---- title / artist
		String title, artist;
		if (!NowPlaying.supported()) {
			title = "Music"; artist = "Song info needs Windows (search still works)";
		} else if (s.active() && !s.title().isEmpty()) {
			title = s.title(); artist = s.artist();
		} else {
			title = "Nothing playing"; artist = "Play something in Spotify or YT Music";
		}
		Glass.text(ctx, font, Glass.trim(font, title, 190), tx, py + 13, Glass.WHITE);
		Glass.text(ctx, font, Glass.trim(font, artist, 190), tx, py + 26, Glass.SOFT);

		// ---- settings gear
		Glass.gear(ctx, gearX(), gearY(), ready && inCircle(mx, my, gearX(), gearY(), 16));

		// ---- progress
		long total = s.endMs();
		long elapsed = s.posMs() + (s.playing() ? System.currentTimeMillis() - s.fetchedAt() : 0);
		elapsed = Math.max(0, Math.min(elapsed, total));
		boolean canSeek = s.active() && total > 0;
		if (seekDrag && canSeek) elapsed = (long) (seekFrac * total); // preview while dragging
		Glass.rounded(ctx, tx, py + 42, BAR_W, 4, 2, 0x55FFFFFF);
		if (canSeek) {
			int fillW = Math.max(4, (int) (BAR_W * (double) elapsed / total));
			Glass.rounded(ctx, tx, py + 42, fillW, 4, 2, 0xFFF3E9FF);
			if (seekDrag || (ready && inSeekBar(mx, my))) {
				int kx = tx + Math.min(BAR_W, fillW);
				Glass.rounded(ctx, kx - 4, py + 40, 8, 8, 4, 0xFFFFFFFF);
			}
			Glass.text(ctx, font, fmt(elapsed), tx, py + 57, Glass.SOFT);
			String tot = fmt(total);
			Glass.text(ctx, font, tot, tx + BAR_W - font.width(tot), py + 57, Glass.SOFT);
		}

		// ---- transport
		int by = btnY();
		for (int i = 0; i < 3; i++) Glass.button(ctx, btnX(i), by, 18, ready && inCircle(mx, my, btnX(i), by, 18));
		int cy = by + 9, c0 = btnX(0) + 9, c1 = btnX(1) + 9, c2 = btnX(2) + 9;
		Glass.fill(ctx, c0 - 5, cy - 3, c0 - 3, cy + 4, 0xFFFFFFFF);
		Glass.triangleLeft(ctx, c0 + 5, cy, 3, 8);
		if (s.active() && s.playing()) {
			Glass.fill(ctx, c1 - 4, cy - 4, c1 - 2, cy + 5, 0xFFFFFFFF);
			Glass.fill(ctx, c1 + 2, cy - 4, c1 + 4, cy + 5, 0xFFFFFFFF);
		} else {
			Glass.triangleRight(ctx, c1 - 3, cy, 4, 8);
		}
		Glass.triangleRight(ctx, c2 - 5, cy, 3, 8);
		Glass.fill(ctx, c2 + 3, cy - 3, c2 + 5, cy + 4, 0xFFFFFFFF);

		if (settingsOpen) {
			drawSettings(ctx, mx, my, ready);
			return;
		}

		// ---- source tabs
		int ty = py + 78;
		boolean yt = source == MusicSearch.Source.YTMUSIC;
		Glass.pill(ctx, px + 10, ty, 64, 16, yt, ready && inRect(mx, my, px + 10, ty, 64, 16));
		Glass.pill(ctx, px + 78, ty, 64, 16, !yt, ready && inRect(mx, my, px + 78, ty, 64, 16));
		Glass.textCentered(ctx, font, "YT Music", px + 42, ty + 4, Glass.WHITE);
		Glass.textCentered(ctx, font, "Spotify", px + 110, ty + 4, Glass.WHITE);

		// ---- search field
		Glass.field(ctx, px + 10, py + 98, W - 20, 18);
		if (Glass.alpha > 0.95f) field.extractRenderState(ctx, mx, my, delta);

		drawResults(ctx, mx, my, ready);

		String n = note;
		if (!n.isEmpty()) Glass.text(ctx, font, Glass.trim(font, n, W - 28), px + 14, py + H - 12, 0xFFE3F0);
	}

	private void drawResults(GuiGraphicsExtractor ctx, int mx, int my, boolean ready) {
		int px = px(), ly = listY();
		List<MusicSearch.Result> list = current();
		if (list.isEmpty()) {
			boolean yt = source == MusicSearch.Source.YTMUSIC;
			Glass.text(ctx, font, "Type a song, press Enter", px + 14, ly + 6, Glass.SOFT);
			Glass.text(ctx, font, yt ? "Click a result: plays quietly in the background"
				: "Click a result: opens Spotify search (Shift = app)", px + 14, ly + 20, Glass.MUTED);
			return;
		}
		scroll = Math.max(0, Math.min(scroll, Math.max(0, list.size() - ROWS)));
		for (int i = 0; i < ROWS; i++) {
			int idx = scroll + i;
			if (idx >= list.size()) break;
			MusicSearch.Result r = list.get(idx);
			int y = ly + i * ROW_H;
			boolean hov = ready && inRect(mx, my, px + 10, y, W - 20, ROW_H - 1);
			if (hov) Glass.rounded(ctx, px + 10, y, W - 20, ROW_H - 1, 8, 0x40FFFFFF);

			Glass.rounded(ctx, px + 13, y + 1, 19, 19, 4, 0xB0F3ECFF);
			Images.Tex t = Images.thumb(r.thumbUrl());
			if (t != null) Images.drawSquare(ctx, t, px + 14, y + 2, 17);

			int durW = r.duration().isEmpty() ? 0 : font.width(r.duration()) + 6;
			int textW = W - 20 - 28 - 10 - durW;
			Glass.text(ctx, font, Glass.trim(font, r.title(), textW), px + 38, y + 3, Glass.WHITE);
			Glass.text(ctx, font, Glass.trim(font, r.artist(), textW), px + 38, y + 12, Glass.SOFT);
			if (durW > 0) Glass.text(ctx, font, r.duration(), px + W - 14 - (durW - 6), y + 7, Glass.MUTED);
		}
	}

	// ------------------------------------------------------------------ settings page
	private float sliderValue(int k) {
		return switch (k) {
			case 0 -> Config.hue / 360f;
			case 1 -> Math.min(1f, Config.sat / 1.3f);
			case 2 -> (Config.bri - 0.4f) / 0.8f;
			default -> (Config.opacity - 0.25f) / 0.75f;
		};
	}

	private void setSlider(int k, float t) {
		t = Math.max(0f, Math.min(1f, t));
		switch (k) {
			case 0 -> Config.hue = t * 360f;
			case 1 -> Config.sat = t * 1.3f;
			case 2 -> Config.bri = 0.4f + 0.8f * t;
			default -> Config.opacity = 0.25f + 0.75f * t;
		}
		Glass.applyTheme();
	}

	private void drawSlider(GuiGraphicsExtractor ctx, int kind, int x, int y, int w, float v) {
		int ty = y + 4;
		float hue = Config.hue / 360f;
		for (int i = 0; i < w; i++) {
			float t = i / (float) (w - 1);
			int rgb, al = 0xFF;
			switch (kind) {
				case 0 -> rgb = Glass.hsb(t, 0.65f, 1f);
				case 1 -> rgb = Glass.hsb(hue, t, 0.95f);
				case 2 -> rgb = Glass.hsb(hue, 0.55f * Math.min(1f, Config.sat), 0.3f + 0.7f * t);
				default -> { rgb = Glass.hsb(hue, 0.5f, 0.95f); al = (int) (40 + 215 * t); }
			}
			int cut = (i < 2 || i >= w - 2) ? 1 : 0;
			Glass.fill(ctx, x + i, ty + cut, x + i + 1, ty + 6 - cut, (al << 24) | rgb);
		}
		int kx = x + Math.round(v * (w - 1));
		Glass.rounded(ctx, kx - 4, ty - 1, 8, 8, 4, 0xFFFFFFFF);
		Glass.rounded(ctx, kx - 2, ty + 1, 4, 4, 2, 0xFF000000 | Glass.hsb(hue, 0.6f, 0.85f));
	}

	private void drawToggle(GuiGraphicsExtractor ctx, int x, int y, int w, String label, boolean on, int mx, int my, boolean ready) {
		Glass.pill(ctx, x, y, w, 16, on, ready && inRect(mx, my, x, y, w, 16));
		Glass.textCentered(ctx, font, label + (on ? ": on" : ": off"), x + w / 2, y + 4, Glass.WHITE);
	}

	private void drawAction(GuiGraphicsExtractor ctx, int x, int y, int w, String label, int mx, int my, boolean ready) {
		Glass.pill(ctx, x, y, w, 16, false, ready && inRect(mx, my, x, y, w, 16));
		Glass.textCentered(ctx, font, label, x + w / 2, y + 4, Glass.WHITE);
	}

	private void drawSettings(GuiGraphicsExtractor ctx, int mx, int my, boolean ready) {
		int px = px(), py = TOP;
		Glass.text(ctx, font, "Theme colors", px + 14, py + 80, Glass.WHITE);

		// presets
		for (int i = 0; i < PRESETS.length; i++) {
			float[] p = PRESETS[i];
			int x = swatchX(i), y = swatchY();
			boolean sel = Math.abs(Config.hue - p[0]) < 1f && Math.abs(Config.sat - p[1]) < 0.03f && Math.abs(Config.bri - p[2]) < 0.03f;
			Glass.rounded(ctx, x - 1, y - 1, 18, 18, 9, sel ? 0xFFFFFFFF : (ready && inCircle(mx, my, x, y, 16) ? 0xCCFFFFFF : 0x66FFFFFF));
			Glass.rounded(ctx, x, y, 16, 16, 8, 0xFF000000 | Glass.hsb(p[0] / 360f, 0.55f * p[1], 0.92f * p[2]));
		}

		// sliders
		String[] names = { "Hue", "Saturation", "Brightness", "Opacity" };
		for (int k = 0; k < 4; k++) {
			int y = sliderY(k);
			Glass.text(ctx, font, names[k], px + 14, y + 3, Glass.SOFT);
			drawSlider(ctx, k, sliderX(), y, SLIDER_W, sliderValue(k));
			String val = k == 0 ? String.valueOf(Math.round(Config.hue))
				: String.valueOf(Math.round((k == 1 ? Config.sat : k == 2 ? Config.bri : Config.opacity) * 100)) + "%";
			Glass.text(ctx, font, val, px + W - 14 - font.width(val), y + 3, Glass.MUTED);
		}

		// toggles
		int ty = toggleY();
		drawToggle(ctx, px + 12, ty, 70, "HUD", Config.hud, mx, my, ready);
		drawToggle(ctx, px + 90, ty, 86, "Sparkles", Config.sparkles, mx, my, ready);
		drawToggle(ctx, px + 184, ty, 104, "Hide browser", Config.hiddenBrowser, mx, my, ready);

		// actions
		int ay = actionY();
		drawAction(ctx, px + 12, ay, 78, "Reset colors", mx, my, ready);
		drawAction(ctx, px + 98, ay, 84, "Open browser", mx, my, ready);
		drawAction(ctx, px + 190, ay, 88, "Close browser", mx, my, ready);
	}

	private boolean settingsClick(double mx, double my) {
		int px = px();
		for (int i = 0; i < PRESETS.length; i++) {
			if (inCircle(mx, my, swatchX(i), swatchY(), 16)) {
				Config.hue = PRESETS[i][0]; Config.sat = PRESETS[i][1]; Config.bri = PRESETS[i][2];
				Glass.applyTheme();
				Config.save();
				return true;
			}
		}
		for (int k = 0; k < 4; k++) {
			if (inRect(mx, my, sliderX() - 4, sliderY(k), SLIDER_W + 8, 14)) {
				dragging = k;
				setSlider(k, (float) ((mx - sliderX()) / (SLIDER_W - 1)));
				return true;
			}
		}
		int ty = toggleY();
		if (inRect(mx, my, px + 12, ty, 70, 16)) { Config.hud = !Config.hud; Config.save(); return true; }
		if (inRect(mx, my, px + 90, ty, 86, 16)) { Config.sparkles = !Config.sparkles; Config.save(); return true; }
		if (inRect(mx, my, px + 184, ty, 104, 16)) { Config.hiddenBrowser = !Config.hiddenBrowser; Config.save(); return true; }

		int ay = actionY();
		if (inRect(mx, my, px + 12, ay, 78, 16)) { Config.resetColors(); return true; }
		if (inRect(mx, my, px + 98, ay, 84, 16)) { BrowserHost.showWindow(); return true; }
		if (inRect(mx, my, px + 190, ay, 88, 16)) { BrowserHost.closeAsync(); return true; }
		return true;
	}

	// ------------------------------------------------------------------ input
	private void runSearch() {
		String q = field.getValue().trim();
		if (q.isEmpty()) return;
		MusicSearch.Source src = source;
		note = "Searching...";
		Thread t = new Thread(() -> {
			try {
				List<MusicSearch.Result> res = MusicSearch.search(src, q);
				if (src == MusicSearch.Source.YTMUSIC) ytResults = res; else spResults = res;
				scroll = 0;
				note = res.isEmpty() ? "No results" : "";
			} catch (Exception e) {
				note = "Search failed: " + e.getMessage();
			}
		}, "SpotifyRemote-Search");
		t.setDaemon(true);
		t.start();
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		SpotifyRemoteClient.LOGGER.info("Panel click: button={} x={} y={} animDone={} closing={}",
			event.button(), event.x(), event.y(), animDone, closing);
		if (closing) return true;
		if (!animDone) animDone = true; // never let a missed render frame swallow clicks
		double mx = event.x(), my = event.y();
		if (!settingsOpen) super.mouseClicked(event, doubleClick); // lets the search box take focus
		// SDL numbers buttons differently from GLFW, so accept 0 or 1 as the main button (ignore wheel/side buttons)
		if (event.button() > 1) return true;
		int px = px(), py = TOP;
		if (!inRect(mx, my, px, py, W, H)) { onClose(); return true; }

		if (inSeekBar(mx, my)) {
			NowPlaying.State st = NowPlaying.get();
			if (st.active() && st.endMs() > 0) { seekDrag = true; seekFrac = fracAt(mx); }
			return true;
		}

		MediaControl.Action[] acts = { MediaControl.Action.PREVIOUS, MediaControl.Action.PLAY_PAUSE, MediaControl.Action.NEXT };
		String[] msgs = { "Previous track", "Play / Pause", "Next track" };
		for (int i = 0; i < 3; i++) {
			if (inCircle(mx, my, btnX(i), btnY(), 18)) {
				SpotifyRemoteClient.act(acts[i], msgs[i]);
				return true;
			}
		}

		if (inCircle(mx, my, gearX(), gearY(), 16)) {
			settingsOpen = !settingsOpen;
			if (settingsOpen) { field.setFocused(false); this.setFocused(null); } else Config.save();
			return true;
		}
		if (settingsOpen) return settingsClick(mx, my);

		int ty = py + 78;
		if (inRect(mx, my, px + 10, ty, 64, 16)) { source = MusicSearch.Source.YTMUSIC; scroll = 0; note = ""; return true; }
		if (inRect(mx, my, px + 78, ty, 64, 16)) { source = MusicSearch.Source.SPOTIFY; scroll = 0; note = ""; return true; }

		List<MusicSearch.Result> list = current();
		for (int i = 0; i < ROWS; i++) {
			int idx = scroll + i;
			if (idx >= list.size()) break;
			if (inRect(mx, my, px + 10, listY() + i * ROW_H, W - 20, ROW_H - 1)) {
				MusicSearch.Result r = list.get(idx);
				try {
					MusicSearch.open(source, r, this.minecraft.hasShiftDown());
					SpotifyRemoteClient.toast(source == MusicSearch.Source.YTMUSIC ? "Playing: " + r.title() : "Opening Spotify...");
				} catch (Exception e) {
					SpotifyRemoteClient.toast("Could not open browser");
				}
				return true;
			}
		}
		return true;
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
		if (seekDrag) {
			seekFrac = fracAt(event.x());
			return true;
		}
		if (dragging >= 0) {
			setSlider(dragging, (float) ((event.x() - sliderX()) / (SLIDER_W - 1)));
			return true;
		}
		return super.mouseDragged(event, dx, dy);
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		if (seekDrag) {
			seekDrag = false;
			NowPlaying.State st = NowPlaying.get();
			if (st.active() && st.endMs() > 0) NowPlaying.seek((long) (seekFrac * st.endMs()));
			return true;
		}
		if (dragging >= 0) {
			dragging = -1;
			Config.save();
			return true;
		}
		return super.mouseReleased(event);
	}

	@Override
	public boolean mouseScrolled(double mx, double my, double hAmount, double vAmount) {
		if (settingsOpen) return true;
		scroll = Math.max(0, Math.min(scroll - (int) Math.signum(vAmount), Math.max(0, current().size() - ROWS)));
		return true;
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (closing) return true;
		int key = event.key();
		if (key == InputConstants.KEY_ESCAPE) { onClose(); return true; }
		boolean typing = !settingsOpen && field.isFocused();
		if (typing && key == InputConstants.KEY_RETURN) {
			runSearch();
			return true;
		}
		if (!typing && SpotifyRemoteClient.openPanel.matches(event)) { onClose(); return true; }
		return super.keyPressed(event);
	}
}
