package com.example.spotifyremote;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class SpotifyRemoteClient implements ClientModInitializer {
	public static final String MOD_ID = "spotifyremote";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	private static KeyMapping playPause, next, prev, toggleHud, volUp, volDown;
	private static final int KEY_PAGE_UP = 266, KEY_PAGE_DOWN = 267; // default volume keys (rebind in Controls)
	public static KeyMapping openPanel;

	private static volatile String toastText = "";
	private static volatile long toastUntil = 0;

	@Override
	public void onInitializeClient() {
		System.setProperty("java.awt.headless", "true"); // for thumbnail decoding (ImageIO)
		Config.load();

		KeyMapping.Category category = KeyMapping.Category.register(Identifier.fromNamespaceAndPath(MOD_ID, "main"));
		playPause = reg("key.spotifyremote.playpause", InputConstants.KEY_BACKSLASH, category);
		next = reg("key.spotifyremote.next", InputConstants.KEY_RBRACKET, category);
		prev = reg("key.spotifyremote.prev", InputConstants.KEY_LBRACKET, category);
		openPanel = reg("key.spotifyremote.panel", InputConstants.KEY_U, category);
		toggleHud = reg("key.spotifyremote.hud", InputConstants.KEY_H, category);
		volUp = reg("key.spotifyremote.volup", KEY_PAGE_UP, category);
		volDown = reg("key.spotifyremote.voldown", KEY_PAGE_DOWN, category);

		NowPlaying.start();

		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			while (playPause.consumeClick()) act(MediaControl.Action.PLAY_PAUSE, "Play / Pause");
			while (next.consumeClick()) act(MediaControl.Action.NEXT, "Next track");
			while (prev.consumeClick()) act(MediaControl.Action.PREVIOUS, "Previous track");
			while (volUp.consumeClick()) act(MediaControl.Action.VOLUME_UP, "Volume +");
			while (volDown.consumeClick()) act(MediaControl.Action.VOLUME_DOWN, "Volume -");
			PlayQueue.tick();
			while (toggleHud.consumeClick()) {
				Config.hud = !Config.hud;
				Config.save();
				toast("Now-playing HUD: " + (Config.hud ? "on" : "off"));
			}
			while (openPanel.consumeClick()) {
				if (client.gui.screen() == null) client.gui.setScreen(new SpotifyScreen());
			}
		});

		HudElementRegistry.attachElementBefore(VanillaHudElements.CHAT,
			Identifier.fromNamespaceAndPath(MOD_ID, "now_playing"), (graphics, deltaTracker) -> {
				Hud.render(graphics);
				renderToast(graphics);
			});
	}

	private static KeyMapping reg(String id, int key, KeyMapping.Category category) {
		return KeyMappingHelper.registerKeyMapping(new KeyMapping(id, InputConstants.Type.KEYBOARD, key, category));
	}

	public static void toast(String message) {
		toastText = message;
		toastUntil = System.currentTimeMillis() + 1800;
	}

	/** Sends the OS media key: controls Spotify, Spotify Web and YouTube Music alike. */
	public static void act(MediaControl.Action action, String message) {
		toast(message);
		MediaControl.send(action);
	}

	private static void renderToast(GuiGraphicsExtractor ctx) {
		long left = toastUntil - System.currentTimeMillis();
		if (left <= 0) return;
		Minecraft mc = Minecraft.getInstance();
		if (mc.gui.screen() instanceof SpotifyScreen) return;
		String text = toastText;
		int w = mc.font.width(text) + 30, h = 20;
		int x = (ctx.guiWidth() - w) / 2, y = 42;
		Glass.alpha = left < 300 ? left / 300f : 1f;
		Glass.capsule(ctx, x, y, w, h);
		Glass.text(ctx, mc.font, text, x + 15, y + 6, Glass.WHITE);
		Glass.alpha = 1f;
	}
}
