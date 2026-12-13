package dev.itemtweaks.config;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.LinkedHashMap;
import java.util.Map;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;

import net.fabricmc.loader.api.FabricLoader;

import dev.itemtweaks.ItemTweaks;

public final class ClientConfig {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	public static final String NAME = "vrxb Visuals";
	public static final Path DIR = FabricLoader.getInstance().getConfigDir().resolve(NAME);
	private static final Path PATH = DIR.resolve("client.json");
	private static ClientConfig current = new ClientConfig();

	public int accent = 0x6BE4FF;
	/** Size of the HUD and menus: 1.0 looks like Minecraft GUI scale 3, at any GUI scale (see Ui.zoom). */
	public float uiScale = 1.0F;
	/** How solid the menu panels are, in percent: lower lets more of the game show through. */
	public int menuOpacity = 60;

	public boolean fps = true;
	public boolean ping = true;
	public boolean clock = true;
	public boolean clock24h = true;
	public boolean totems = true;

	public boolean music = true;
	public boolean musicIdleCard = true;
	public boolean lyricLine = true;
	public boolean floatingLyrics = true;

	public boolean nametags = true;
	public boolean nametagHealth = true;
	public boolean nametagPops = true;
	public boolean nametagBelowName = true;
	public boolean nametagOwn = false;

	public boolean targetBox = true;
	public int targetColor = 0xFF5A36;
	public boolean hitboxes = true;
	public int hitboxColor = 0xFF8A3D;
	public boolean outlines = true;
	public int outlineColor = 0x6BE4FF;
	public boolean outlineHealth = false;
	public boolean mobsToo = false;
	public boolean hitMarker = true;
	public boolean damageNumbers = true;

	public boolean crystalGlow = true;
	public int crystalGlowColor = 0xC77DFF;
	public float crystalGlowSize = 1.0F;

	public boolean killEffect = true;
	public int killEffectColor = 0x6BE4FF;

	public boolean shieldStatus = true;
	public int shieldReadyColor = 0x7CF29A;
	public int shieldBlockingColor = 0x6BE4FF;
	public int shieldDisabledColor = 0xFF5D5D;
	/** Held shield opacity in percent; below 100 you can see through it. */
	public int shieldOpacity = 55;
	public boolean shieldGlow = true;
	public boolean shieldOwnOnly = false;

	public boolean animations = true;

	public boolean timeChanger = false;
	public int time = 12600;

	public boolean hat = true;
	public int hatColor = 0xE0343F;
	public boolean halo = false;
	public int haloColor = 0xFFE27A;
	public boolean wings = true;
	public int wingsColor = 0xC8202E;
	public boolean trail = false;

	public Map<String, float[]> anchors = new LinkedHashMap<>();
	/** Menu panel id to {x, y, collapsed}. */
	public Map<String, int[]> panels = new LinkedHashMap<>();

	public static ClientConfig get() {
		return current;
	}

	static void migrate(Path target, String oldName) {
		Path old = FabricLoader.getInstance().getConfigDir().resolve(oldName);
		if (Files.exists(target) || !Files.exists(old)) {
			return;
		}
		try {
			Files.createDirectories(target.getParent());
			Files.move(old, target);
		} catch (IOException exception) {
			ItemTweaks.LOGGER.warn("Could not move config/{} into config/{}", oldName, NAME, exception);
		}
	}

	public static void load() {
		migrate(PATH, "gust-client.json");
		if (!Files.exists(PATH)) {
			current = new ClientConfig();
			save();
			return;
		}
		try {
			ClientConfig read = GSON.fromJson(Files.readString(PATH), ClientConfig.class);
			current = read == null ? new ClientConfig() : read;
			if (current.anchors == null) {
				current.anchors = new LinkedHashMap<>();
			}
			if (current.panels == null) {
				current.panels = new LinkedHashMap<>();
			}
			current.time = Math.floorMod(current.time, 24000);
		} catch (IOException | JsonParseException exception) {
			ItemTweaks.LOGGER.error("Could not read config/vrxb Visuals/client.json. Using defaults.", exception);
			current = new ClientConfig();
		}
	}

	public static void save() {
		try {
			Files.createDirectories(PATH.getParent());
			Path temporary = PATH.resolveSibling("client.json.tmp");
			Files.writeString(temporary, GSON.toJson(current));
			Files.move(temporary, PATH, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
		} catch (IOException exception) {
			ItemTweaks.LOGGER.error("Could not save config/vrxb Visuals/client.json", exception);
		}
	}

	public float[] anchor(String id, float defaultX, float defaultY) {
		float[] value = this.anchors.get(id);
		if (value == null || value.length != 2) {
			return new float[] {defaultX, defaultY};
		}
		return value;
	}

	public void setAnchor(String id, float x, float y) {
		this.anchors.put(id, new float[] {clamp01(x), clamp01(y)});
	}

	public void resetAnchors() {
		this.anchors.clear();
	}

	private static float clamp01(float value) {
		if (Float.isNaN(value)) {
			return 0.0F;
		}
		return Math.max(0.0F, Math.min(1.0F, value));
	}
}
