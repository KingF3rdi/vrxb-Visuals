package dev.itemtweaks.music;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class Lyrics {
	public static final Lyrics NONE = new Lyrics(List.of(), false);
	private static final Pattern STAMP = Pattern.compile("\\[(\\d{1,3}):(\\d{1,2})(?:[.:](\\d{1,3}))?]");

	private final List<Line> lines;
	private final boolean synced;

	private Lyrics(List<Line> lines, boolean synced) {
		this.lines = lines;
		this.synced = synced;
	}

	public static Lyrics parse(String lrc) {
		if (lrc == null || lrc.isBlank()) {
			return NONE;
		}
		List<Line> lines = new ArrayList<>();
		for (String raw : lrc.split("\\R")) {
			Matcher matcher = STAMP.matcher(raw);
			List<Long> stamps = new ArrayList<>();
			int end = 0;
			while (matcher.find() && matcher.start() == end) {
				long minutes = Long.parseLong(matcher.group(1));
				long seconds = Long.parseLong(matcher.group(2));
				String fraction = matcher.group(3);
				long millis = 0L;
				if (fraction != null) {
					millis = Long.parseLong(fraction);
					if (fraction.length() == 1) {
						millis *= 100L;
					} else if (fraction.length() == 2) {
						millis *= 10L;
					}
				}
				stamps.add(minutes * 60_000L + seconds * 1000L + millis);
				end = matcher.end();
			}
			if (stamps.isEmpty()) {
				continue;
			}
			String text = raw.substring(end).trim();
			for (long stamp : stamps) {
				lines.add(new Line(stamp, text));
			}
		}
		lines.sort((a, b) -> Long.compare(a.timeMs, b.timeMs));
		return lines.isEmpty() ? NONE : new Lyrics(List.copyOf(lines), true);
	}

	public boolean synced() {
		return this.synced;
	}

	public boolean isEmpty() {
		return this.lines.isEmpty();
	}

	/** Index of the line being sung at this position, or -1 before the first line. */
	public int indexAt(long positionMs) {
		int low = 0;
		int high = this.lines.size() - 1;
		int found = -1;
		while (low <= high) {
			int mid = (low + high) >>> 1;
			if (this.lines.get(mid).timeMs <= positionMs) {
				found = mid;
				low = mid + 1;
			} else {
				high = mid - 1;
			}
		}
		return found;
	}

	public Line line(int index) {
		return index < 0 || index >= this.lines.size() ? null : this.lines.get(index);
	}

	/** How far through the line the song is, 0 to 1, spread over the time until the next line. */
	public float progress(int index, long positionMs, long durationMs) {
		Line line = this.line(index);
		if (line == null) {
			return 0.0F;
		}
		Line next = this.line(index + 1);
		long end = next != null ? next.timeMs : (durationMs > line.timeMs ? durationMs : line.timeMs + 4000L);
		long span = Math.max(1L, Math.min(end - line.timeMs, 2500L + line.text.length() * 160L));
		return Math.max(0.0F, Math.min(1.0F, (positionMs - line.timeMs) / (float) span));
	}

	public record Line(long timeMs, String text) {
	}
}
