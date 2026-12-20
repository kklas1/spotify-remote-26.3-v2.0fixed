package com.example.spotifyremote;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Small capsule: cover + song title + artist while music is playing. Position and size come from Config. */
public final class Hud {
	private static float fade = 0f;
	private static long last = System.nanoTime();

	/** Where the HUD was last drawn (GUI pixels). The HUD editor uses this for dragging. */
	public static float bx, by, bw, bh;

	private Hud() {}

	public static void render(GuiGraphicsExtractor ctx) {
		long now = System.nanoTime();
		float dt = Math.min(0.1f, (now - last) / 1e9f);
		last = now;

		Minecraft mc = Minecraft.getInstance();
		NowPlaying.State s = NowPlaying.get();
		boolean show = Config.hud && s.active() && s.playing() && !s.title().isEmpty()
			&& !(mc.gui.screen() instanceof SpotifyScreen) && !(mc.gui.screen() instanceof HudEditScreen);
		fade = show ? Math.min(1f, fade + dt * 5f) : Math.max(0f, fade - dt * 5f);
		if (fade <= 0.01f) return;

		draw(ctx, mc, s, s.title(), s.artist(), fade);
	}

	/** Always-visible copy for the HUD editor (uses sample text when nothing is playing). */
	public static void preview(GuiGraphicsExtractor ctx) {
		Minecraft mc = Minecraft.getInstance();
		NowPlaying.State s = NowPlaying.get();
		boolean real = s.active() && !s.title().isEmpty();
		draw(ctx, mc, s, real ? s.title() : "Song title", real ? s.artist() : "Artist name", 1f);
	}

	private static void draw(GuiGraphicsExtractor ctx, Minecraft mc, NowPlaying.State s, String rawTitle, String rawArtist, float alpha) {
		String title = Glass.trim(mc.font, rawTitle, 150);
		String artist = Glass.trim(mc.font, rawArtist, 150);
		int tw = Math.max(mc.font.width(title), mc.font.width(artist));
		int h = 30, w = 8 + 24 + 6 + tw + 16;

		float sc = Config.hudScale;
		float sw = w * sc, sh = h * sc;
		float gw = ctx.guiWidth(), gh = ctx.guiHeight();
		float left = Math.max(2f, Math.min(Config.hudX * gw - sw / 2f, gw - sw - 2f));
		float top = 6f + Config.hudY * Math.max(0f, gh - sh - 12f);
		bx = left; by = top; bw = sw; bh = sh;

		Glass.alpha = alpha;
		var m = ctx.pose();
		m.pushMatrix();
		m.translate(left, top);
		m.scale(sc, sc);
		try {
			Glass.capsule(ctx, 0, 0, w, h);

			// cover in a little frame
			Glass.rounded(ctx, 8, 3, 24, 24, 5, 0xCCF3ECFF);
			Images.Tex cover = Images.cover(s);
			if (cover != null) {
				Images.drawSquare(ctx, cover, 10, 5, 20);
			} else {
				Glass.rounded(ctx, 14, 9, 12, 12, 6, 0xFFEBDDFF);
			}

			Glass.text(ctx, mc.font, title, 38, 5, Glass.WHITE);
			Glass.text(ctx, mc.font, artist, 38, 16, Glass.SOFT);
		} finally {
			m.popMatrix();
			Glass.alpha = 1f;
		}
	}
}
