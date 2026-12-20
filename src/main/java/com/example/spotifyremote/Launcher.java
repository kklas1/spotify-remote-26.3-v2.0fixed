package com.example.spotifyremote;

import java.io.IOException;

/** Opens a URL / URI with the operating system's default handler (no Minecraft classes needed). */
public final class Launcher {
	private Launcher() {}

	public static void open(String uri) throws IOException {
		String os = System.getProperty("os.name", "").toLowerCase();
		ProcessBuilder pb;
		if (os.contains("win")) pb = new ProcessBuilder("rundll32", "url.dll,FileProtocolHandler", uri);
		else if (os.contains("mac")) pb = new ProcessBuilder("open", uri);
		else pb = new ProcessBuilder("xdg-open", uri);
		pb.redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start();
	}
}
