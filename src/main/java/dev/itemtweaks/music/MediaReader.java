package dev.itemtweaks.music;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import dev.itemtweaks.ItemTweaks;

/**
 * Reads what the desktop is playing. Windows asks the system media session (Spotify first),
 * Linux asks playerctl, and macOS asks Spotify or Music through AppleScript.
 */
final class MediaReader {
	private static final String OS = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);

	private final Path artDir;
	private volatile Track latest = Track.starting();
	private volatile boolean running;
	private volatile Process process;
	private Thread thread;

	MediaReader(Path artDir) {
		this.artDir = artDir;
	}

	Track latest() {
		return this.latest;
	}

	void start() {
		if (this.running) {
			return;
		}
		this.running = true;
		this.thread = new Thread(this::run, "vrxb media reader");
		this.thread.setDaemon(true);
		this.thread.start();
	}

	void stop() {
		this.running = false;
		Process current = this.process;
		if (current != null) {
			current.destroy();
		}
		if (this.thread != null) {
			this.thread.interrupt();
		}
	}

	private void run() {
		try {
			if (OS.contains("win")) {
				this.runWindows();
			} else if (OS.contains("mac")) {
				this.poll(this::readMac);
			} else {
				this.poll(this::readLinux);
			}
		} catch (InterruptedException exception) {
			Thread.currentThread().interrupt();
		} catch (Throwable throwable) {
			ItemTweaks.LOGGER.warn("Music reader stopped", throwable);
			this.latest = Track.unavailable("Music reader stopped");
		}
	}

	private void runWindows() throws IOException, InterruptedException {
		Path script = this.artDir.resolve("windows_media.ps1");
		try (InputStream in = MediaReader.class.getResourceAsStream("/assets/itemtweaks/media/windows_media.ps1")) {
			if (in == null) {
				this.latest = Track.unavailable("Media script missing");
				return;
			}
			Files.copy(in, script, StandardCopyOption.REPLACE_EXISTING);
		}
		int failures = 0;
		while (this.running) {
			ProcessBuilder builder = new ProcessBuilder(
				"powershell.exe", "-NoProfile", "-NonInteractive", "-WindowStyle", "Hidden", "-ExecutionPolicy", "Bypass",
				"-File", script.toString(), Long.toString(ProcessHandle.current().pid()), this.artDir.toString()
			);
			builder.redirectErrorStream(true);
			Process started;
			try {
				started = builder.start();
			} catch (IOException exception) {
				this.latest = Track.unavailable("PowerShell is not available");
				return;
			}
			this.process = started;
			long startedAt = System.currentTimeMillis();
			try (BufferedReader reader = new BufferedReader(new InputStreamReader(started.getInputStream(), StandardCharsets.UTF_8))) {
				String line;
				while (this.running && (line = reader.readLine()) != null) {
					this.acceptWindows(line.trim());
				}
			}
			started.destroy();
			if (!this.running) {
				return;
			}
			failures = System.currentTimeMillis() - startedAt > 60_000L ? 0 : failures + 1;
			if (failures >= 5) {
				this.latest = Track.unavailable("Windows media controls stopped");
				return;
			}
			Thread.sleep(2000L * failures);
		}
	}

	private void acceptWindows(String line) {
		if (!line.startsWith("{")) {
			return;
		}
		try {
			JsonObject json = JsonParser.parseString(line).getAsJsonObject();
			String state = string(json, "state");
			switch (state) {
				case "idle" -> this.latest = Track.idle();
				case "unavailable" -> this.latest = Track.unavailable(string(json, "message"));
				case "ok" -> {
					long updated = number(json, "updated");
					long now = System.currentTimeMillis();
					if (updated <= 0L || updated > now + 5_000L) {
						updated = now;
					}
					this.latest = new Track(
						Track.State.PLAYING,
						"",
						string(json, "title"),
						string(json, "artist"),
						string(json, "album"),
						number(json, "duration"),
						number(json, "position"),
						updated,
						json.has("playing") && json.get("playing").getAsBoolean(),
						string(json, "art")
					);
				}
				default -> {
				}
			}
		} catch (RuntimeException exception) {
			ItemTweaks.LOGGER.debug("Skipping media line {}", line, exception);
		}
	}

	private void poll(Reader reader) throws InterruptedException {
		while (this.running) {
			try {
				this.latest = reader.read();
			} catch (IOException exception) {
				this.latest = Track.unavailable(exception.getMessage());
			}
			Thread.sleep(700L);
		}
	}

	private Track readLinux() throws IOException, InterruptedException {
		String format = "{{status}}\t{{artist}}\t{{title}}\t{{album}}\t{{mpris:length}}\t{{position}}\t{{mpris:artUrl}}";
		String out;
		try {
			out = this.exec(List.of("playerctl", "-p", "spotify,%any", "metadata", "--format", format));
		} catch (IOException exception) {
			throw new IOException("Install playerctl to show music");
		}
		if (out == null || out.isBlank()) {
			return Track.idle();
		}
		String[] parts = out.split("\t", -1);
		if (parts.length < 6) {
			return Track.idle();
		}
		long now = System.currentTimeMillis();
		return new Track(
			Track.State.PLAYING,
			"",
			parts[2].trim(),
			parts[1].trim(),
			parts[3].trim(),
			parseLong(parts[4]) / 1000L,
			parseLong(parts[5]) / 1000L,
			now,
			parts[0].trim().equalsIgnoreCase("Playing"),
			parts.length > 6 ? parts[6].trim() : ""
		);
	}

	private Track readMac() throws IOException, InterruptedException {
		Track spotify = this.readMacApp("Spotify", "artwork url of t", "duration of t");
		if (spotify.state() != Track.State.IDLE) {
			return spotify;
		}
		return this.readMacApp("Music", "\"\"", "(duration of t) * 1000");
	}

	private Track readMacApp(String app, String artExpression, String durationExpression) throws IOException, InterruptedException {
		String script = "if application \"" + app + "\" is running then\n"
			+ "tell application \"" + app + "\"\n"
			+ "if player state is stopped then return \"idle\"\n"
			+ "set t to current track\n"
			+ "return (player state as string) & tab & (artist of t) & tab & (name of t) & tab & (album of t) & tab & ((" + durationExpression + ") as integer) & tab & ((player position * 1000) as integer) & tab & (" + artExpression + ")\n"
			+ "end tell\n"
			+ "else\n"
			+ "return \"idle\"\n"
			+ "end if";
		String out = this.exec(List.of("osascript", "-e", script));
		if (out == null || out.isBlank() || out.trim().equals("idle")) {
			return Track.idle();
		}
		String[] parts = out.split("\t", -1);
		if (parts.length < 6) {
			return Track.idle();
		}
		return new Track(
			Track.State.PLAYING,
			"",
			parts[2].trim(),
			parts[1].trim(),
			parts[3].trim(),
			parseLong(parts[4]),
			parseLong(parts[5]),
			System.currentTimeMillis(),
			parts[0].trim().equalsIgnoreCase("playing"),
			parts.length > 6 ? parts[6].trim() : ""
		);
	}

	private String exec(List<String> command) throws IOException, InterruptedException {
		ProcessBuilder builder = new ProcessBuilder(command);
		builder.redirectErrorStream(false);
		builder.redirectError(ProcessBuilder.Redirect.DISCARD);
		Process started = builder.start();
		this.process = started;
		byte[] bytes = started.getInputStream().readAllBytes();
		if (!started.waitFor(3, TimeUnit.SECONDS)) {
			started.destroyForcibly();
			return null;
		}
		if (started.exitValue() != 0) {
			return null;
		}
		return new String(bytes, StandardCharsets.UTF_8).strip();
	}

	private static String string(JsonObject json, String key) {
		JsonElement element = json.get(key);
		return element == null || element.isJsonNull() ? "" : element.getAsString();
	}

	private static long number(JsonObject json, String key) {
		JsonElement element = json.get(key);
		if (element == null || element.isJsonNull()) {
			return 0L;
		}
		try {
			return element.getAsLong();
		} catch (RuntimeException exception) {
			return 0L;
		}
	}

	private static long parseLong(String raw) {
		try {
			return (long) Double.parseDouble(raw.trim());
		} catch (NumberFormatException exception) {
			return 0L;
		}
	}

	@FunctionalInterface
	private interface Reader {
		Track read() throws IOException, InterruptedException;
	}
}
