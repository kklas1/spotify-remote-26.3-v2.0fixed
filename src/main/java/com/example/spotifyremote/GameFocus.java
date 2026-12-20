package com.example.spotifyremote;

import net.minecraft.client.Minecraft;

import java.lang.reflect.Method;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/** Brings the Minecraft window back to the front if something (e.g. a browser) stole focus. */
public final class GameFocus {
	private static final ScheduledExecutorService EX = Executors.newSingleThreadScheduledExecutor(r -> {
		Thread t = new Thread(r, "SpotifyRemote-Focus");
		t.setDaemon(true);
		return t;
	});

	private GameFocus() {}

	public static void restoreSoon() {
		for (long delay : new long[] { 500, 1500 }) {
			EX.schedule(() -> {
				Minecraft mc = Minecraft.getInstance();
				mc.execute(() -> raise(mc.getWindow().handle()));
			}, delay, TimeUnit.MILLISECONDS);
		}
	}

	/** Minecraft 26.3 uses SDL (via LWJGL) instead of GLFW: SDL_RaiseWindow(window). Looked up by reflection. */
	private static void raise(long window) {
		try {
			Method m = Class.forName("org.lwjgl.sdl.SDLVideo").getMethod("SDL_RaiseWindow", long.class);
			m.invoke(null, window);
		} catch (Throwable e) {
			SpotifyRemoteClient.LOGGER.debug("Could not raise window: {}", e.toString());
		}
	}
}
