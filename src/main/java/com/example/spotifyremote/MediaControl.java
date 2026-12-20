package com.example.spotifyremote;

import com.sun.jna.Library;
import com.sun.jna.Native;

import java.util.Locale;

/** Sends play/pause/next/previous and volume up/down using OS-level controls. No Spotify login or API key needed. */
public final class MediaControl {
	public enum Action { PLAY_PAUSE, NEXT, PREVIOUS, VOLUME_UP, VOLUME_DOWN }

	private static final String OS = System.getProperty("os.name").toLowerCase(Locale.ROOT);

	// Windows media virtual-key codes
	private static final int VK_VOLUME_DOWN = 0xAE;
	private static final int VK_VOLUME_UP = 0xAF;
	private static final int VK_MEDIA_NEXT_TRACK = 0xB0;
	private static final int VK_MEDIA_PREV_TRACK = 0xB1;
	private static final int VK_MEDIA_PLAY_PAUSE = 0xB3;
	private static final int KEYEVENTF_KEYUP = 0x0002;

	private interface User32 extends Library {
		void keybd_event(byte bVk, byte bScan, int dwFlags, long dwExtraInfo);
	}

	private static User32 user32;

	private MediaControl() {}

	public static void send(Action action) {
		// Run off the game thread so Minecraft never stutters.
		Thread t = new Thread(() -> {
			try {
				if (OS.contains("win")) {
					windows(action);
				} else if (OS.contains("mac")) {
					mac(action);
				} else {
					linux(action);
				}
			} catch (Throwable e) {
				SpotifyRemoteClient.LOGGER.error("Could not control music", e);
			}
		}, "SpotifyRemote-Worker");
		t.setDaemon(true);
		t.start();
	}

	private static boolean isVolume(Action a) {
		return a == Action.VOLUME_UP || a == Action.VOLUME_DOWN;
	}

	private static synchronized void windows(Action action) throws Exception {
		int vk = switch (action) {
			case PLAY_PAUSE -> VK_MEDIA_PLAY_PAUSE;
			case NEXT -> VK_MEDIA_NEXT_TRACK;
			case PREVIOUS -> VK_MEDIA_PREV_TRACK;
			case VOLUME_UP -> VK_VOLUME_UP;
			case VOLUME_DOWN -> VK_VOLUME_DOWN;
		};
		int times = isVolume(action) ? 3 : 1; // Windows moves 2% per press, so 3 presses = 6% per step
		try {
			if (user32 == null) user32 = Native.load("user32", User32.class);
			for (int i = 0; i < times; i++) {
				user32.keybd_event((byte) vk, (byte) 0, 0, 0);
				user32.keybd_event((byte) vk, (byte) 0, KEYEVENTF_KEYUP, 0);
			}
			SpotifyRemoteClient.LOGGER.info("Sent media key {} via user32", action);
		} catch (Throwable e) {
			// JNA missing/blocked in this Minecraft build: press the same key through PowerShell instead
			SpotifyRemoteClient.LOGGER.warn("user32 failed ({}), falling back to PowerShell", e.toString());
			int ch = switch (action) {
				case PLAY_PAUSE -> 179;
				case NEXT -> 176;
				case PREVIOUS -> 177;
				case VOLUME_UP -> 175;
				case VOLUME_DOWN -> 174;
			};
			StringBuilder cmd = new StringBuilder("$w = New-Object -ComObject WScript.Shell;");
			for (int i = 0; i < times; i++) cmd.append("$w.SendKeys([char]").append(ch).append(");");
			new ProcessBuilder("powershell.exe", "-NoProfile", "-NonInteractive", "-WindowStyle", "Hidden",
				"-Command", cmd.toString())
				.redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start();
			SpotifyRemoteClient.LOGGER.info("Sent media key {} via PowerShell", action);
		}
	}

	private static void mac(Action action) throws Exception {
		String script = switch (action) {
			case PLAY_PAUSE -> "tell application \"Spotify\" to playpause";
			case NEXT -> "tell application \"Spotify\" to next track";
			case PREVIOUS -> "tell application \"Spotify\" to previous track";
			case VOLUME_UP -> "set volume output volume ((output volume of (get volume settings)) + 6)";
			case VOLUME_DOWN -> "set volume output volume ((output volume of (get volume settings)) - 6)";
		};
		new ProcessBuilder("osascript", "-e", script).start();
	}

	private static void linux(Action action) throws Exception {
		String[] cmd = switch (action) {
			// requires: sudo apt install playerctl
			case PLAY_PAUSE -> new String[] { "playerctl", "-p", "spotify", "play-pause" };
			case NEXT -> new String[] { "playerctl", "-p", "spotify", "next" };
			case PREVIOUS -> new String[] { "playerctl", "-p", "spotify", "previous" };
			case VOLUME_UP -> new String[] { "pactl", "set-sink-volume", "@DEFAULT_SINK@", "+6%" };
			case VOLUME_DOWN -> new String[] { "pactl", "set-sink-volume", "@DEFAULT_SINK@", "-6%" };
		};
		new ProcessBuilder(cmd).start();
	}
}
