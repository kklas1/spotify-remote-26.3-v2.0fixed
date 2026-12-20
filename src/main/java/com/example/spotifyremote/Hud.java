package com.example.spotifyremote;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Small lavender capsule at the top centre: cover + song title + artist while music is playing. */
public final class Hud {
	private static float fade = 0f;
	private static long last = System.nanoTime();

	private Hud() {}

	public static void render(GuiGraphicsExtractor ctx) {
		long now = System.nanoTime();
		float dt = Math.min(0.1f, (now - last) / 1e9f);
		last = now;

		Minecraft mc = Minecraft.getInstance();
		NowPlaying.State s = NowPlaying.get();
		boolean show = Config.hud && s.active() && s.playing() && !s.title().isEmpty()
			&& !(mc.gui.screen() instanceof SpotifyScreen);
		fade = show ? Math.min(1f, fade + dt * 5f) : Math.max(0f, fade - dt * 5f);
		if (fade <= 0.01f) return;

		String title = Glass.trim(mc.font, s.title(), 150);
		String artist = Glass.trim(mc.font, s.artist(), 150);
		int tw = Math.max(mc.font.width(title), mc.font.width(artist));
		int h = 30, w = 8 + 24 + 6 + tw + 16;
		int x = (ctx.guiWidth() - w) / 2, y = 6;

		Glass.alpha = fade;
		Glass.capsule(ctx, x, y, w, h);

		// cover in a little frame
		Glass.rounded(ctx, x + 8, y + 3, 24, 24, 5, 0xCCF3ECFF);
		Images.Tex cover = Images.cover(s);
		if (cover != null) {
			Images.drawSquare(ctx, cover, x + 10, y + 5, 20);
		} else {
			Glass.rounded(ctx, x + 14, y + 9, 12, 12, 6, 0xFFEBDDFF);
		}

		Glass.text(ctx, mc.font, title, x + 38, y + 5, Glass.WHITE);
		Glass.text(ctx, mc.font, artist, x + 38, y + 16, Glass.SOFT);
		Glass.alpha = 1f;
	}
}
