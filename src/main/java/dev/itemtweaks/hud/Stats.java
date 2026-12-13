package dev.itemtweaks.hud;

import java.util.ArrayDeque;
import java.util.Deque;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;

/** Session length, ping, and server TPS estimated from the time packets the server sends once a second. */
public final class Stats {
	private static final int SAMPLES = 6;
	private static final Deque<long[]> timeSamples = new ArrayDeque<>();
	private static long sessionStart = System.currentTimeMillis();

	private Stats() {
	}

	public static void onJoin() {
		sessionStart = System.currentTimeMillis();
		timeSamples.clear();
	}

	public static void onTimePacket(long gameTime) {
		long now = System.nanoTime();
		long[] last = timeSamples.peekLast();
		if (last != null && gameTime < last[1]) {
			timeSamples.clear();
		}
		timeSamples.addLast(new long[] {now, gameTime});
		while (timeSamples.size() > SAMPLES) {
			timeSamples.removeFirst();
		}
	}

	public static long sessionMillis() {
		return System.currentTimeMillis() - sessionStart;
	}

	/** Returns -1 until two time packets have arrived. */
	public static float tps() {
		long[] first = timeSamples.peekFirst();
		long[] last = timeSamples.peekLast();
		if (first == null || last == null || first == last) {
			return -1.0F;
		}
		double seconds = (last[0] - first[0]) / 1.0E9;
		double sinceLast = (System.nanoTime() - last[0]) / 1.0E9;
		if (seconds <= 0.0) {
			return -1.0F;
		}
		double ticks = last[1] - first[1];
		double tps = ticks / (sinceLast > 2.5 ? seconds + sinceLast : seconds);
		return (float) Math.max(0.0, Math.min(20.0, tps));
	}

	public static int ping() {
		Minecraft minecraft = Minecraft.getInstance();
		ClientPacketListener connection = minecraft.getConnection();
		if (connection == null || minecraft.player == null) {
			return -1;
		}
		PlayerInfo info = connection.getPlayerInfo(minecraft.player.getUUID());
		return info == null ? -1 : info.getLatency();
	}

	public static String duration(long millis) {
		long total = Math.max(0L, millis / 1000L);
		long hours = total / 3600L;
		long minutes = (total % 3600L) / 60L;
		long seconds = total % 60L;
		return hours > 0 ? String.format("%d:%02d:%02d", hours, minutes, seconds) : String.format("%d:%02d", minutes, seconds);
	}
}
