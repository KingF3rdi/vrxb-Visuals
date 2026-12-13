package dev.itemtweaks.music;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.stream.Stream;

import org.lwjgl.stb.STBImage;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

import dev.itemtweaks.ItemTweaks;
import dev.itemtweaks.config.ClientConfig;

/** Now-playing state for the HUD: the track, its synced lyrics, and its cover as a texture. */
public final class Music {
	public static final int ART_SIZE = 128;
	private static final Identifier ART_ID = ItemTweaks.id("music/cover");
	private static final ExecutorService WORKER = Executors.newSingleThreadExecutor(runnable -> {
		Thread thread = new Thread(runnable, "vrxb music lookup");
		thread.setDaemon(true);
		return thread;
	});

	private static MediaReader reader;
	private static Track track = Track.starting();
	private static volatile String trackKey = "";
	private static volatile boolean localArt;
	private static String artLocation = "";
	private static volatile Lyrics lyrics = Lyrics.NONE;
	private static volatile boolean lyricsLoading;
	private static volatile int[] pendingArt;
	private static volatile String pendingArtKey;
	private static boolean hasArt;
	private static DynamicTexture texture;
	private static Path artDir;
	private static long changedAt;
	private static long artAt;

	private Music() {
	}

	public static void tick() {
		boolean wanted = ClientConfig.get().music;
		if (!wanted) {
			if (reader != null) {
				reader.stop();
				reader = null;
				track = Track.starting();
			}
			return;
		}
		if (reader == null) {
			reader = new MediaReader(artDir());
			reader.start();
		}
		Track next = reader.latest();
		track = next;
		if (!next.hasSong()) {
			return;
		}
		String key = next.key();
		if (!key.equals(trackKey)) {
			trackKey = key;
			changedAt = System.currentTimeMillis();
			artLocation = "";
			hasArt = false;
			localArt = false;
			lyrics = Lyrics.NONE;
			lyricsLoading = true;
			Track lookup = next;
			WORKER.execute(() -> {
				Lyrics found = OnlineLookup.lyrics(lookup);
				if (key.equals(trackKey)) {
					lyrics = found;
					lyricsLoading = false;
				}
			});
			if (next.art().isBlank()) {
				loadArt(key, null, lookup);
			}
		}
		if (!next.art().isBlank() && !next.art().equals(artLocation)) {
			artLocation = next.art();
			loadArt(key, next.art(), next);
		}
		uploadPendingArt();
	}

	public static void shutdown() {
		if (reader != null) {
			reader.stop();
		}
	}

	public static Track track() {
		return track;
	}

	public static Lyrics lyrics() {
		return lyrics;
	}

	public static boolean lyricsLoading() {
		return lyricsLoading;
	}

	/** When the current song started showing, for the change animation. */
	public static long changedAt() {
		return changedAt;
	}

	/** When the current cover finished loading, for its fade-in. */
	public static long artAt() {
		return artAt;
	}

	public static Identifier art() {
		return hasArt ? ART_ID : null;
	}

	private static void loadArt(String key, String location, Track lookup) {
		WORKER.execute(() -> {
			byte[] bytes = null;
			try {
				bytes = OnlineLookup.art(location);
			} catch (IOException exception) {
				bytes = null;
			} catch (InterruptedException exception) {
				Thread.currentThread().interrupt();
			}
			if (location != null && !location.startsWith("http") && location.contains("art-")) {
				deleteQuietly(location);
			}
			if (bytes == null && location == null) {
				bytes = OnlineLookup.cover(lookup);
			}
			int[] pixels = bytes == null ? null : decodeSquare(bytes);
			if (pixels != null && location != null) {
				localArt = true;
			} else if (pixels != null && localArt) {
				return;
			}
			if (pixels != null && key.equals(trackKey)) {
				pendingArtKey = key;
				pendingArt = pixels;
			}
		});
	}

	private static void uploadPendingArt() {
		int[] pixels = pendingArt;
		if (pixels == null || !trackKey.equals(pendingArtKey)) {
			return;
		}
		pendingArt = null;
		NativeImage image = new NativeImage(ART_SIZE, ART_SIZE, false);
		for (int y = 0; y < ART_SIZE; y++) {
			for (int x = 0; x < ART_SIZE; x++) {
				image.setPixel(x, y, pixels[y * ART_SIZE + x]);
			}
		}
		Minecraft minecraft = Minecraft.getInstance();
		if (texture == null) {
			texture = new CoverTexture(image);
			minecraft.getTextureManager().register(ART_ID, texture);
		} else {
			texture.setPixels(image);
			texture.upload();
		}
		hasArt = true;
		artAt = System.currentTimeMillis();
	}

	/** Decodes PNG or JPEG and box-filters it to a centered square, so the nearest-filtered texture stays clean. */
	private static int[] decodeSquare(byte[] bytes) {
		ByteBuffer buffer = MemoryUtil.memAlloc(bytes.length);
		try (MemoryStack stack = MemoryStack.stackPush()) {
			buffer.put(bytes).flip();
			IntBuffer w = stack.mallocInt(1);
			IntBuffer h = stack.mallocInt(1);
			IntBuffer channels = stack.mallocInt(1);
			ByteBuffer data = STBImage.stbi_load_from_memory(buffer, w, h, channels, 4);
			if (data == null) {
				return null;
			}
			try {
				int width = w.get(0);
				int height = h.get(0);
				int side = Math.min(width, height);
				int offsetX = (width - side) / 2;
				int offsetY = (height - side) / 2;
				int[] out = new int[ART_SIZE * ART_SIZE];
				for (int y = 0; y < ART_SIZE; y++) {
					int y0 = offsetY + y * side / ART_SIZE;
					int y1 = Math.max(y0 + 1, offsetY + (y + 1) * side / ART_SIZE);
					for (int x = 0; x < ART_SIZE; x++) {
						int x0 = offsetX + x * side / ART_SIZE;
						int x1 = Math.max(x0 + 1, offsetX + (x + 1) * side / ART_SIZE);
						long r = 0;
						long g = 0;
						long b = 0;
						long a = 0;
						int count = 0;
						for (int sy = y0; sy < y1 && sy < height; sy++) {
							for (int sx = x0; sx < x1 && sx < width; sx++) {
								int index = (sy * width + sx) * 4;
								r += data.get(index) & 0xFF;
								g += data.get(index + 1) & 0xFF;
								b += data.get(index + 2) & 0xFF;
								a += data.get(index + 3) & 0xFF;
								count++;
							}
						}
						count = Math.max(1, count);
						out[y * ART_SIZE + x] = (int) (a / count) << 24 | (int) (r / count) << 16 | (int) (g / count) << 8 | (int) (b / count);
					}
				}
				return out;
			} finally {
				STBImage.stbi_image_free(data);
			}
		} catch (RuntimeException exception) {
			return null;
		} finally {
			MemoryUtil.memFree(buffer);
		}
	}

	private static final class CoverTexture extends DynamicTexture {
		private CoverTexture(NativeImage image) {
			super(() -> "vrxb cover art", image);
			this.sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
		}
	}

	private static Path artDir() {
		if (artDir != null) {
			return artDir;
		}
		Path dir = ClientConfig.DIR.resolve("cache");
		try {
			Files.createDirectories(dir);
			try (Stream<Path> old = Files.list(dir)) {
				old.filter(path -> path.getFileName().toString().startsWith("art-")).forEach(path -> deleteQuietly(path.toString()));
			}
		} catch (IOException exception) {
			ItemTweaks.LOGGER.warn("Could not prepare the music cache folder", exception);
		}
		artDir = dir;
		return dir;
	}

	private static void deleteQuietly(String path) {
		try {
			Files.deleteIfExists(Path.of(path));
		} catch (IOException | RuntimeException ignored) {
		}
	}
}
