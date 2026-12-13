package dev.itemtweaks.music;

import java.io.IOException;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import com.sun.jna.Native;
import com.sun.jna.Pointer;
import com.sun.jna.win32.StdCallLibrary;

import dev.itemtweaks.ItemTweaks;

/**
 * Play/pause, next, and previous for whatever is playing. Windows sends the media keys, which
 * Spotify and every system media session answer to; Linux uses playerctl and macOS AppleScript.
 */
public final class MediaControl {
	private static final String OS = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
	private static final ExecutorService WORKER = Executors.newSingleThreadExecutor(runnable -> {
		Thread thread = new Thread(runnable, "vrxb media control");
		thread.setDaemon(true);
		return thread;
	});

	public enum Action {
		PLAY_PAUSE(0xB3, "play-pause", "playpause"),
		NEXT(0xB0, "next", "next track"),
		PREVIOUS(0xB1, "previous", "previous track");

		final int virtualKey;
		final String playerctl;
		final String appleScript;

		Action(int virtualKey, String playerctl, String appleScript) {
			this.virtualKey = virtualKey;
			this.playerctl = playerctl;
			this.appleScript = appleScript;
		}
	}

	private MediaControl() {
	}

	public static void send(Action action) {
		WORKER.execute(() -> {
			try {
				if (OS.contains("win")) {
					pressKey(action.virtualKey);
				} else if (OS.contains("mac")) {
					run(List.of("osascript", "-e",
						"if application \"Spotify\" is running then\n"
							+ "tell application \"Spotify\" to " + action.appleScript + "\n"
							+ "else if application \"Music\" is running then\n"
							+ "tell application \"Music\" to " + action.appleScript + "\n"
							+ "end if"));
				} else {
					run(List.of("playerctl", "-p", "spotify,%any", action.playerctl));
				}
			} catch (IOException | RuntimeException | LinkageError exception) {
				ItemTweaks.LOGGER.warn("Could not send {} to the media player", action, exception);
			} catch (InterruptedException exception) {
				Thread.currentThread().interrupt();
			}
		});
	}

	private static void pressKey(int virtualKey) {
		Keyboard.USER32.keybd_event((byte) virtualKey, (byte) 0, 0, Pointer.NULL);
		Keyboard.USER32.keybd_event((byte) virtualKey, (byte) 0, Keyboard.KEYEVENTF_KEYUP, Pointer.NULL);
	}

	private interface Keyboard extends StdCallLibrary {
		int KEYEVENTF_KEYUP = 0x0002;
		Keyboard USER32 = Native.load("user32", Keyboard.class);

		void keybd_event(byte virtualKey, byte scanCode, int flags, Pointer extraInfo);
	}

	private static void run(List<String> command) throws IOException, InterruptedException {
		Process process = new ProcessBuilder(command).redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start();
		if (!process.waitFor(3, TimeUnit.SECONDS)) {
			process.destroyForcibly();
		}
	}
}
