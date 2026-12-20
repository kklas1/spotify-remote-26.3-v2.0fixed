package com.example.spotifyremote;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Themeable glass capsules with a soft glow and floating, twinkling sparkles. Respects Glass.alpha. */
public final class Glass {
	public static float alpha = 1f;

	public static final int WHITE = 0xFFFFFF;
	public static int SOFT = 0xEDE4FF;   // secondary text
	public static int MUTED = 0xCDBDF7;  // hint text

	private static int glowC, rim, bodyTop, bodyBot;
	private static int btnRim, btnRimHov, btnTop, btnBot, btnTopHov, btnBotHov;
	private static int pillRimOn, pillTopOn, pillBotOn, pillRimOff, pillTopOff, pillBotOff, pillRimHov, pillTopHov, pillBotHov;
	private static int fieldRim, fieldBg, sparkCore, sparkHalo, holeC;

	static { applyTheme(); }

	private Glass() {}

	private static int argb(int a, int rgb) { return (Math.max(0, Math.min(255, a)) << 24) | (rgb & 0xFFFFFF); }

	/** HSV (h 0..1, s 0..1, v 0..1) to 0xRRGGBB. */
	public static int hsb(float h, float s, float v) {
		s = Math.max(0f, Math.min(1f, s));
		v = Math.max(0f, Math.min(1f, v));
		h = (h - (float) Math.floor(h)) * 6f;
		int i = (int) h;
		float f = h - i, p = v * (1 - s), q = v * (1 - s * f), t = v * (1 - s * (1 - f));
		float r, g, b;
		switch (i % 6) {
			case 0 -> { r = v; g = t; b = p; }
			case 1 -> { r = q; g = v; b = p; }
			case 2 -> { r = p; g = v; b = t; }
			case 3 -> { r = p; g = q; b = v; }
			case 4 -> { r = t; g = p; b = v; }
			default -> { r = v; g = p; b = q; }
		}
		return ((int) (r * 255 + .5f) << 16) | ((int) (g * 255 + .5f) << 8) | (int) (b * 255 + .5f);
	}

	/** Recomputes every colour from the user's hue / saturation / brightness / opacity. */
	public static void applyTheme() {
		float h = Config.hue / 360f, S = Config.sat, B = Config.bri;
		int body = Math.round(255 * Config.opacity);
		int light = hsb(h, 0.18f * S, 1f);

		bodyTop = argb(body, hsb(h, 0.37f * S, 0.96f * B));
		bodyBot = argb(body - 4, hsb(h, 0.63f * S, 0.80f * B));
		rim = argb(0xE6, hsb(h, 0.20f * S, 1f));
		glowC = argb(0x12, hsb(h, 0.50f * S, 1f));

		btnRim = argb(0xB8, light);
		btnRimHov = argb(0xFF, hsb(h, 0.08f * S, 1f));
		btnTop = argb(0xC8, hsb(h, 0.38f * S, 0.94f * B));
		btnBot = argb(0xC8, hsb(h, 0.64f * S, 0.79f * B));
		btnTopHov = argb(0xE8, hsb(h, 0.30f * S, 0.98f * B));
		btnBotHov = argb(0xE8, hsb(h, 0.60f * S, 0.86f * B));

		pillRimOn = argb(0xFF, hsb(h, 0.08f * S, 1f));
		pillTopOn = argb(0xF4, hsb(h, 0.30f * S, 1f));
		pillBotOn = argb(0xF4, hsb(h, 0.56f * S, 0.91f * B));
		pillRimOff = argb(0x90, light);
		pillTopOff = argb(0x80, hsb(h, 0.40f * S, 0.92f * B));
		pillBotOff = argb(0x80, hsb(h, 0.67f * S, 0.74f * B));
		pillRimHov = argb(0xD0, light);
		pillTopHov = argb(0xB0, hsb(h, 0.40f * S, 0.92f * B));
		pillBotHov = argb(0xB0, hsb(h, 0.67f * S, 0.74f * B));

		fieldRim = argb(0x8C, light);
		fieldBg = argb(0x80, hsb(h, 0.85f * S, 0.40f * B));
		holeC = argb(0xFF, hsb(h, 0.63f * S, 0.70f * B));

		sparkCore = hsb(h, 0.10f * S, 1f);
		sparkHalo = hsb(h, 0.55f * S, 1f);
		SOFT = hsb(h, 0.10f * S, 1f);
		MUTED = hsb(h, 0.30f * S, 0.97f);
	}

	public static int a(int argb) {
		int al = (int) (((argb >>> 24) & 0xFF) * alpha);
		return (al << 24) | (argb & 0xFFFFFF);
	}

	private static int lerp(int c1, int c2, float t) {
		int a = (int) (((c1 >>> 24) & 255) * (1 - t) + ((c2 >>> 24) & 255) * t);
		int r = (int) (((c1 >> 16) & 255) * (1 - t) + ((c2 >> 16) & 255) * t);
		int g = (int) (((c1 >> 8) & 255) * (1 - t) + ((c2 >> 8) & 255) * t);
		int b = (int) ((c1 & 255) * (1 - t) + (c2 & 255) * t);
		return (a << 24) | (r << 16) | (g << 8) | b;
	}

	private static int inset(int i, int h, int r) {
		int dy = i < r ? r - i : (i >= h - r ? i - (h - r - 1) : 0);
		if (dy <= 0) return 0;
		double d = dy - 0.5;
		return r - (int) Math.round(Math.sqrt(Math.max(0, r * r - d * d)));
	}

	public static void rounded(GuiGraphicsExtractor ctx, int x, int y, int w, int h, int r, int argb) {
		roundedGrad(ctx, x, y, w, h, r, argb, argb);
	}

	public static void roundedGrad(GuiGraphicsExtractor ctx, int x, int y, int w, int h, int r, int top, int bottom) {
		if (w <= 0 || h <= 0) return;
		r = Math.max(0, Math.min(r, Math.min(w, h) / 2));
		for (int i = 0; i < h; i++) {
			int c = a(lerp(top, bottom, h <= 1 ? 0f : i / (float) (h - 1)));
			if ((c >>> 24) == 0) continue;
			int in = inset(i, h, r);
			ctx.fill(x + in, y + i, x + w - in, y + i + 1, c);
		}
	}

	public static void fill(GuiGraphicsExtractor ctx, int x1, int y1, int x2, int y2, int argb) {
		argb = a(argb);
		if ((argb >>> 24) == 0) return;
		ctx.fill(x1, y1, x2, y2, argb);
	}

	public static void text(GuiGraphicsExtractor ctx, Font tr, String s, int x, int y, int rgb) {
		int al = (int) (255 * alpha);
		if (al < 12) return;
		ctx.text(tr, s, x, y, (al << 24) | (rgb & 0xFFFFFF), true);
	}

	/** Cuts the string so it fits into maxWidth pixels (no ellipsis). */
	public static String trim(Font tr, String s, int maxWidth) {
		if (s == null) return "";
		if (tr.width(s) <= maxWidth) return s;
		int lo = 0, hi = s.length();
		while (lo < hi) {
			int mid = (lo + hi + 1) >>> 1;
			if (tr.width(s.substring(0, mid)) <= maxWidth) lo = mid; else hi = mid - 1;
		}
		return s.substring(0, lo);
	}

	public static void textCentered(GuiGraphicsExtractor ctx, Font tr, String s, int cx, int y, int rgb) {
		text(ctx, tr, s, cx - tr.width(s) / 2, y, rgb);
	}

	// ------------------------------------------------------------------ shapes
	private static void glow(GuiGraphicsExtractor ctx, int x, int y, int w, int h, int r) {
		for (int i = 5; i >= 1; i--) rounded(ctx, x - i, y - i, w + i * 2, h + i * 2, r + i, glowC);
	}

	public static void panel(GuiGraphicsExtractor ctx, int x, int y, int w, int h, int r) {
		glow(ctx, x, y, w, h, r);
		rounded(ctx, x, y, w, h, r, rim);
		roundedGrad(ctx, x + 1, y + 1, w - 2, h - 2, r - 1, bodyTop, bodyBot);
		rounded(ctx, x + 5, y + 2, w - 10, Math.max(4, h / 7), Math.max(2, r - 5), 0x24FFFFFF);
		sparkles(ctx, x, y, w, h);
	}

	public static void capsule(GuiGraphicsExtractor ctx, int x, int y, int w, int h) {
		int r = h / 2;
		glow(ctx, x, y, w, h, r);
		rounded(ctx, x, y, w, h, r, rim);
		roundedGrad(ctx, x + 1, y + 1, w - 2, h - 2, r - 1, bodyTop, bodyBot);
		rounded(ctx, x + 6, y + 2, w - 12, Math.max(3, h / 3), Math.max(2, r - 5), 0x26FFFFFF);
		sparkles(ctx, x, y, w, h);
	}

	public static void button(GuiGraphicsExtractor ctx, int x, int y, int size, boolean hovered) {
		int r = size / 2;
		rounded(ctx, x, y, size, size, r, hovered ? btnRimHov : btnRim);
		roundedGrad(ctx, x + 1, y + 1, size - 2, size - 2, r - 1, hovered ? btnTopHov : btnTop, hovered ? btnBotHov : btnBot);
	}

	public static void pill(GuiGraphicsExtractor ctx, int x, int y, int w, int h, boolean active, boolean hovered) {
		int r = h / 2;
		rounded(ctx, x, y, w, h, r, active ? pillRimOn : (hovered ? pillRimHov : pillRimOff));
		roundedGrad(ctx, x + 1, y + 1, w - 2, h - 2, r - 1,
			active ? pillTopOn : (hovered ? pillTopHov : pillTopOff),
			active ? pillBotOn : (hovered ? pillBotHov : pillBotOff));
	}

	public static void field(GuiGraphicsExtractor ctx, int x, int y, int w, int h) {
		int r = h / 2;
		rounded(ctx, x, y, w, h, r, fieldRim);
		rounded(ctx, x + 1, y + 1, w - 2, h - 2, r - 1, fieldBg);
	}

	/** Small round gear button (16 px). */
	public static void gear(GuiGraphicsExtractor ctx, int x, int y, boolean hovered) {
		button(ctx, x, y, 16, hovered);
		int cx = x + 8, cy = y + 8, w = 0xFFFFFFFF;
		fill(ctx, cx - 1, cy - 6, cx + 1, cy - 4, w);
		fill(ctx, cx - 1, cy + 4, cx + 1, cy + 6, w);
		fill(ctx, cx - 6, cy - 1, cx - 4, cy + 1, w);
		fill(ctx, cx + 4, cy - 1, cx + 6, cy + 1, w);
		fill(ctx, cx - 5, cy - 5, cx - 3, cy - 3, w);
		fill(ctx, cx + 3, cy - 5, cx + 5, cy - 3, w);
		fill(ctx, cx - 5, cy + 3, cx - 3, cy + 5, w);
		fill(ctx, cx + 3, cy + 3, cx + 5, cy + 5, w);
		rounded(ctx, cx - 4, cy - 4, 8, 8, 4, w);
		rounded(ctx, cx - 2, cy - 2, 4, 4, 2, holeC);
	}

	// ------------------------------------------------------------------ animated sparkles
	/** Stars float around the edges and pulse in size, dust motes rise, and one star glides along the top edge. */
	public static void sparkles(GuiGraphicsExtractor ctx, int x, int y, int w, int h) {
		if (!Config.sparkles) return;
		double t = System.currentTimeMillis() / 1000.0;
		boolean big = h > 40;

		int n = big ? 6 : 3;
		for (int i = 0; i < n; i++) {
			double ph = i * 2.1;
			boolean left = (i % 2 == 0);
			double frac = 0.18 + 0.64 * ((i * 0.381966) % 1.0);
			double bx = (left ? x - 9 : x + w + 9) + Math.sin(t * 0.8 + ph) * 3.5 * (left ? -1 : 1);
			double by = y + h * frac + Math.sin(t * 0.6 + ph * 1.3) * (big ? 7 : 3);
			float pulse = (float) (0.5 + 0.5 * Math.sin(t * 2.4 + ph));
			star(ctx, (int) Math.round(bx), (int) Math.round(by), 2 + Math.round(2 * pulse), 0.45f + 0.55f * pulse);
		}

		int dust = big ? 9 : 4;
		for (int i = 0; i < dust; i++) {
			double life = (t * 0.22 + i * 0.173) % 1.0;
			boolean left = i % 2 == 0;
			double dx = left ? x - 4 - ((i * 7) % 9) : x + w + 4 + ((i * 5) % 9);
			dx += Math.sin(t * 1.5 + i) * 2;
			double dy = y + h - life * (h + 6);
			float k = (float) Math.sin(life * Math.PI);
			int al = (int) (230 * k);
			if (al > 8) fill(ctx, (int) Math.round(dx), (int) Math.round(dy), (int) Math.round(dx) + 2, (int) Math.round(dy) + 2, (al << 24) | sparkCore);
		}

		if (big) {
			double f = (t * 0.10) % 1.0;
			float k = (float) Math.sin(f * Math.PI);
			star(ctx, x + 10 + (int) ((w - 20) * f), y - 2, 2 + Math.round(k), 0.3f + 0.7f * k);
		}
	}

	private static void star(GuiGraphicsExtractor ctx, int cx, int cy, int r, float k) {
		int al = Math.max(0, Math.min(255, (int) (255 * k)));
		int core = (al << 24) | sparkCore;
		int halo = ((int) (al * 0.25f) << 24) | sparkHalo;
		fill(ctx, cx - 2, cy - 2, cx + 3, cy + 3, halo);
		fill(ctx, cx - r, cy, cx + r + 1, cy + 1, core);
		fill(ctx, cx, cy - r, cx + 1, cy + r + 1, core);
		fill(ctx, cx - 1, cy - 1, cx + 2, cy + 2, core);
	}

	// ------------------------------------------------------------------ icons
	public static void triangleRight(GuiGraphicsExtractor ctx, int x, int cy, int halfH, int len) {
		for (int dy = -halfH; dy <= halfH; dy++) {
			int w = (int) Math.round(len * (1.0 - Math.abs(dy) / (double) (halfH + 1)));
			fill(ctx, x, cy + dy, x + w, cy + dy + 1, 0xFFFFFFFF);
		}
	}

	public static void triangleLeft(GuiGraphicsExtractor ctx, int xRight, int cy, int halfH, int len) {
		for (int dy = -halfH; dy <= halfH; dy++) {
			int w = (int) Math.round(len * (1.0 - Math.abs(dy) / (double) (halfH + 1)));
			fill(ctx, xRight - w, cy + dy, xRight, cy + dy + 1, 0xFFFFFFFF);
		}
	}
}
