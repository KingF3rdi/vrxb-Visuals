package dev.itemtweaks.music;

public record Track(
	State state,
	String message,
	String title,
	String artist,
	String album,
	long durationMs,
	long positionMs,
	long sampledAtMs,
	boolean playing,
	String art
) {
	public enum State {
		STARTING,
		PLAYING,
		IDLE,
		UNAVAILABLE
	}

	public static Track starting() {
		return new Track(State.STARTING, "Looking for music", "", "", "", 0L, 0L, System.currentTimeMillis(), false, "");
	}

	public static Track idle() {
		return new Track(State.IDLE, "", "", "", "", 0L, 0L, System.currentTimeMillis(), false, "");
	}

	public static Track unavailable(String message) {
		return new Track(State.UNAVAILABLE, message, "", "", "", 0L, 0L, System.currentTimeMillis(), false, "");
	}

	public boolean hasSong() {
		return this.state == State.PLAYING && !this.title.isBlank();
	}

	public String key() {
		return this.artist + "\u0000" + this.title;
	}

	public long positionNow() {
		long position = this.positionMs;
		if (this.playing) {
			position += Math.max(0L, System.currentTimeMillis() - this.sampledAtMs);
		}
		if (this.durationMs > 0L) {
			position = Math.min(position, this.durationMs);
		}
		return Math.max(0L, position);
	}
}
