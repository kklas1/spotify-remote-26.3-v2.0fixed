package com.example.spotifyremote;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/** Lets the player drag the now-playing HUD anywhere and resize it with the scroll wheel. */
public class HudEditScreen extends Screen {
	private boolean dragging = false;
	private float offX, offY;

	public HudEditScreen() {
		super(Component.literal("Move HUD"));
	}

	public boolean isPauseScreen() { return false; }

	@Override
	public void extractBackground(GuiGraphicsExtractor ctx, int mouseX, int mouseY, float delta) {}

	private static float clamp(float v, float lo, float hi) { return Math.max(lo, Math.min(hi, v)); }

	@Override
	public void extractRenderState(GuiGraphicsExtractor ctx, int mouseX, int mouseY, float delta) {
		Hud.preview(ctx);

		// outline around the HUD
		int x1 = (int) Hud.bx - 3, y1 = (int) Hud.by - 3;
		int x2 = (int) (Hud.bx + Hud.bw) + 3, y2 = (int) (Hud.by + Hud.bh) + 3;
		int c = 0xCCFFFFFF;
		Glass.fill(ctx, x1, y1, x2, y1 + 1, c);
		Glass.fill(ctx, x1, y2 - 1, x2, y2, c);
		Glass.fill(ctx, x1, y1, x1 + 1, y2, c);
		Glass.fill(ctx, x2 - 1, y1, x2, y2, c);

		// help box
		String l1 = "Drag the HUD to move it  -  scroll to resize";
		String l2 = "R = reset    Enter / Esc = done";
		int w = Math.max(this.font.width(l1), this.font.width(l2)) + 28, h = 38;
		int x = (this.width - w) / 2, y = this.height - 64;
		Glass.panel(ctx, x, y, w, h, 10);
		Glass.textCentered(ctx, this.font, l1, this.width / 2, y + 8, Glass.WHITE);
		Glass.textCentered(ctx, this.font, l2, this.width / 2, y + 21, Glass.SOFT);
	}

	private void done() {
		Config.save();
		this.minecraft.gui.setScreen(new SpotifyScreen());
	}

	@Override
	public void onClose() { done(); }

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		double mx = event.x(), my = event.y();
		if (mx >= Hud.bx && mx < Hud.bx + Hud.bw && my >= Hud.by && my < Hud.by + Hud.bh) {
			dragging = true;
			offX = (float) (mx - Hud.bx);
			offY = (float) (my - Hud.by);
		}
		return true;
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
		if (!dragging) return super.mouseDragged(event, dx, dy);
		float gw = this.width, gh = this.height;
		float left = (float) event.x() - offX, top = (float) event.y() - offY;
		Config.hudX = clamp((left + Hud.bw / 2f) / gw, 0f, 1f);
		Config.hudY = clamp((top - 6f) / Math.max(1f, gh - Hud.bh - 12f), 0f, 1f);
		return true;
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		if (dragging) {
			dragging = false;
			Config.save();
			return true;
		}
		return super.mouseReleased(event);
	}

	@Override
	public boolean mouseScrolled(double mx, double my, double hAmount, double vAmount) {
		Config.hudScale = clamp(Config.hudScale + 0.1f * (float) Math.signum(vAmount), 0.6f, 2f);
		return true;
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		int key = event.key();
		if (key == InputConstants.KEY_ESCAPE || key == InputConstants.KEY_RETURN) { done(); return true; }
		if (key == InputConstants.KEY_R) { Config.resetHud(); return true; }
		return super.keyPressed(event);
	}
}
