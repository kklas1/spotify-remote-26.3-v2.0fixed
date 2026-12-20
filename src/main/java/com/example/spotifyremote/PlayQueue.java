package com.example.spotifyremote;

import java.util.ArrayList;
import java.util.List;

/**
 * Play queue for YT Music songs. Main thread only.
 * When a song started from this panel is about to end, the next queued song is played automatically.
 */
public final class PlayQueue {
	private static final List<MusicSearch.Result> ITEMS = new ArrayList<>();
	private static boolean armed = false;   // the song now playing was started from this panel (in the music browser)
	private static long lastAdvance = 0;

	private PlayQueue() {}

	public static List<MusicSearch.Result> items() { return ITEMS; }

	public static void add(MusicSearch.Result r) {
		if (ITEMS.size() < 50) ITEMS.add(r);
	}

	public static void remove(int i) {
		if (i >= 0 && i < ITEMS.size()) ITEMS.remove(i);
	}

	/** Plays a YT Music result right now and lets the queue continue after it. */
	public static void playNow(MusicSearch.Result r) {
		MusicSearch.open(MusicSearch.Source.YTMUSIC, r, false);
		armed = true;
		lastAdvance = System.currentTimeMillis();
	}

	/** Something else (e.g. the Spotify app) is playing now: stop auto-advancing. */
	public static void disarm() { armed = false; }

	public static void tick() {
		if (!armed || ITEMS.isEmpty()) return;
		long now = System.currentTimeMillis();
		if (now - lastAdvance < 15_000) return; // the new song needs a moment to start, and old timing data is stale
		NowPlaying.State s = NowPlaying.get();
		if (!s.active() || !s.playing() || s.endMs() <= 0) return;
		long elapsed = s.posMs() + (now - s.fetchedAt());
		if (elapsed >= s.endMs() - 1500) {
			MusicSearch.Result next = ITEMS.remove(0);
			playNow(next);
			SpotifyRemoteClient.toast("Next: " + next.title());
		}
	}
}
