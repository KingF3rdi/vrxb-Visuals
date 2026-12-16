package dev.itemtweaks.config;

import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.LinkedHashMap;
import java.util.Map;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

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
	public int menuOpacity = 40;
	/** Right Shift opens the classic menu instead of the modern one. Switching menus changes no module settings. */
	public boolean classicMenu = false;

	public boolean fps = true;
	public boolean ping = true;
	public boolean clock = true;
	public boolean clock24h = true;
	public boolean totems = true;
	public boolean keystrokes = false;
	public boolean cps = false;
	public boolean coords = false;
	public boolean potions = true;
	public boolean cooldowns = true;
	public boolean totemPulse = true;
	public int totemWarnAt = 2;
	public boolean totemHideZero = false;
	public boolean armorWarn = true;

	public boolean hudGlass = true;
	/** How solid the HUD backgrounds are, in every style. */
	public float hudOpacity = 0.45F;
	/** 0 solid, 1 frosted glass, 2 liquid glass. */
	public int hudStyle = 2;
	/** Strength of the glass shading (shadow, rim light); 0 is a flat background. */
	public float glassAmount = 0.82F;
	/** Bumped when the meaning of the look settings changes, so old values are migrated once. */
	public int hudLookVersion = 0;

	/** Picks a HUD style with the background and glass that suit it; the sliders fine-tune from there. */
	public void setHudStyle(int style) {
		this.hudStyle = style;
		this.glassAmount = style == 0 ? 0.0F : style == 2 ? 0.82F : 1.0F;
		this.hudOpacity = style == 0 ? 0.95F : 0.45F;
	}
	/** 0 is square, 1 is the round corner each shape was drawn with. */
	public float hudRoundness = 0.7F;
	public boolean chatAvoid = true;

	public boolean music = true;
	public boolean musicIdleCard = true;
	public boolean lyricLine = true;
	public boolean floatingLyrics = true;
	/** 0 screen, 1 pinned where the line started, 2 on the sky. */
	public int lyricMode = 0;
	/** 0 clean (Inter), 1 bold (Poppins), 2 pixel (Minecraft). */
	public int lyricFont = 0;
	/** 0 sweep, 1 word by word highlight, 2 words appear one by one. */
	public int lyricStyle = 1;
	public float lyricSize = 1.0F;

	public boolean nametags = true;
	public boolean nametagPops = true;
	/** Pops on your own tag (third person); off leaves only other players with a count. */
	public boolean nametagOwnPops = false;
	public boolean nametagBelowName = true;
	public boolean nametagOwn = false;
	public boolean nametagBadge = true;

	public boolean targetBox = true;
	public boolean targetHud = true;
	public int targetColor = 0xFF5A36;
	public boolean hitboxes = true;
	public int hitboxColor = 0xFF8A3D;
	public boolean outlines = true;
	public int outlineColor = 0x6BE4FF;
	public boolean outlineHealth = false;
	public boolean outlineGlow = true;
	public float outlineThickness = 0.5F;
	public float outlineGlowAmount = 0.65F;
	/** Glow look, all live: radius 0..1 maps to 4..30 px; quality 0 low, 1 medium, 2 high; mode 0 own color, 1 gradient, 2 rainbow. */
	public float glowRadius = 0.4F;
	public float glowInner = 0.25F;
	public float glowOuter = 1.0F;
	public float outlineOpacity = 1.0F;
	public int glowQuality = 1;
	public int glowMode = 0;
	public int glowSecondary = 0xB388FF;
	public float glowSpeed = 0.4F;
	public int glowPreset = 0;
	/** Outline and hitbox lines in one solid color with a glow of the same color: no white highlights, no inner tint. */
	public boolean pureGlow = true;
	public float hitboxThickness = 0.45F;
	public float hitboxGlow = 0.6F;
	/** 0 full box, 1 corners only; colors 0 own, 1 gradient to the second color, 2 rainbow. */
	public int hitboxStyle = 0;
	public int hitboxMode = 0;
	public int hitboxSecondary = 0xB388FF;
	public float hitboxFill = 0.06F;
	public float hitboxOpacity = 1.0F;
	/** The F3+B extras: red line at eye height, blue line where the entity looks. */
	public boolean hitboxEyeLine = true;
	public boolean hitboxLookLine = true;
	/** A light red tint on a hitbox while that entity takes damage. */
	public boolean hitboxHurtFlash = true;
	public boolean mobsToo = false;
	/** Only the nearest this many players get a hitbox or an outline. */
	public int glowLimit = 10;

	public boolean shieldStatus = true;
	public int shieldReady = 0x7CF29A;
	public int shieldBlocking = 0x6BE4FF;
	public int shieldDisabled = 0xFF4D4D;
	public float shieldOpacity = 0.55F;
	public boolean shieldGlow = true;
	public boolean shieldOnlyMine = false;
	public boolean hitMarker = true;
	public boolean damageNumbers = true;

	public int hitEffect = 1;
	public int killEffect = 1;
	public int maceEffect = 1;
	public int effectColor = 0xFF5A36;

	public boolean crosshair = true;
	public int crosshairStyle = 0;
	public int crosshairColor = 0xFFFFFF;
	public float crosshairSize = 0.5F;
	public float crosshairGap = 0.4F;
	public boolean crosshairOutline = true;
	public boolean crosshairDynamic = true;
	public boolean crosshairTarget = true;
	public boolean crosshairCooldown = true;

	public int shieldSound = 1;
	public float shieldVolume = 0.8F;
	public boolean shieldPopup = true;
	public int hitSound = 0;
	public int killSound = 2;
	public float effectVolume = 0.7F;

	public boolean cleanExplosions = true;
	public boolean noHurtCam = false;
	public boolean lowFire = true;
	public boolean lowShield = true;
	public boolean markDroppedItems = false;
	public boolean pauseSkin = true;

	public boolean animations = true;
	public float animationSpeed = 0.5F;
	public boolean menuAnimations = true;

	public boolean timeChanger = false;
	public int time = 12600;

	public boolean crown = false;
	public int crownColor = 0xFFD45A;
	public int trailStyle = 0;
	public boolean hat = true;
	public int hatColor = 0xE0343F;
	public boolean halo = false;
	public int haloColor = 0xFFE27A;
	public boolean wings = true;
	public int wingsColor = 0xC8202E;
	/** 0 crystal wings, 1 bat wings. */
	public int wingStyle = 0;
	public boolean crystals = false;
	public int crystalsColor = 0xB388FF;
	public boolean trail = false;
	public boolean scarf = false;
	public int scarfColor = 0x3D6BFF;
	/** A cloth cape with a checkered gold trim; it hangs from your shoulders and swings like the vanilla cape. */
	public boolean cape = false;
	public int capeColor = 0xC8102E;
	public boolean crystalGlow = true;
	public int crystalColor = 0xE85CFF;
	/** A glass bubble when a crystal appears near you, a white ring and rays when a crystal-sized explosion goes off. */
	public boolean crystalFx = true;
	public float crystalGlowSize = 1.0F;

	public Map<String, float[]> anchors = new LinkedHashMap<>();
	/** Menu panel id to {x, y, collapsed}. */
	public Map<String, int[]> panels = new LinkedHashMap<>();
	/** Where you left the menus: open settings in the panel menu, and the classic menu's page and scroll. */
	public java.util.List<String> menuExpanded = new java.util.ArrayList<>();
	public String menuCategory = "HUD";
	public int menuScroll = 0;
	/** Bumped when the menu grid changes, so panel spots saved on the old grid are dropped once. */
	public int menuLayout = 0;

	public static ClientConfig get() {
		return current;
	}

	/** Multiplier for animation speed, 0.5x to 2x around the middle of the slider. */
	public float animSpeed() {
		return (float) Math.pow(2.0, (this.animationSpeed - 0.5) * 2.0);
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
			current = readLenient(Files.readString(PATH));
			if (current.anchors == null) {
				current.anchors = new LinkedHashMap<>();
			}
			if (current.panels == null || current.menuLayout < 2) {
				current.panels = new LinkedHashMap<>();
				current.menuLayout = 2;
			}
			current.time = Math.floorMod(current.time, 24000);
			current.hudOpacity = clamp01(current.hudOpacity);
			current.hudStyle = Math.floorMod(current.hudStyle, 3);
			current.glassAmount = clamp01(current.glassAmount);
			current.hudRoundness = clamp01(current.hudRoundness);
			if (current.hudLookVersion < 2) {
				// older builds: opacity only counted for glass styles; keep the look they had
				if (current.hudStyle == 0 && current.glassAmount == 0.0F) {
					current.hudStyle = 2;
					current.glassAmount = 0.82F;
				}
				current.hudOpacity = current.hudStyle == 0 ? 0.95F : current.hudStyle == 2 ? 0.45F : Math.max(0.4F, current.hudOpacity);
			}
			current.hudLookVersion = 2;
			current.lyricSize = Math.max(0.5F, Math.min(1.5F, current.lyricSize));
			if (current.shieldOpacity > 1.0F) {
				current.shieldOpacity /= 100.0F; // older builds stored percent
			}
			current.shieldOpacity = clamp01(current.shieldOpacity);
			current.outlineThickness = clamp01(current.outlineThickness);
			current.outlineGlowAmount = clamp01(current.outlineGlowAmount);
			current.hitboxThickness = clamp01(current.hitboxThickness);
			current.hitboxGlow = clamp01(current.hitboxGlow);
			current.totemWarnAt = Math.max(0, Math.min(8, current.totemWarnAt));
		} catch (IOException | RuntimeException exception) {
			ItemTweaks.LOGGER.error("Could not read config/vrxb Visuals/client.json. Using defaults; the old file is kept as client.json.broken.", exception);
			try {
				Files.copy(PATH, PATH.resolveSibling("client.json.broken"), StandardCopyOption.REPLACE_EXISTING);
			} catch (IOException ignored) {
			}
			current = new ClientConfig();
		}
	}

	/**
	 * Reads field by field, so one value of the wrong type (say a setting that changed from on/off to a list of
	 * styles) keeps its default instead of resetting every setting. Missing values keep their defaults too.
	 */
	private static ClientConfig readLenient(String text) {
		JsonObject json = JsonParser.parseString(text).getAsJsonObject();
		ClientConfig read = new ClientConfig();
		for (Field field : ClientConfig.class.getDeclaredFields()) {
			if (Modifier.isStatic(field.getModifiers()) || !json.has(field.getName())) {
				continue;
			}
			JsonElement value = json.get(field.getName());
			try {
				if (field.getType() == int.class && value.isJsonPrimitive() && value.getAsJsonPrimitive().isBoolean()) {
					field.setInt(read, value.getAsBoolean() ? 1 : 0); // a toggle that became styles: on means the first style
				} else {
					Object parsed = GSON.fromJson(value, field.getGenericType());
					if (parsed != null) {
						field.set(read, parsed);
					}
				}
			} catch (RuntimeException | IllegalAccessException exception) {
				ItemTweaks.LOGGER.warn("Ignoring config value {}: {}", field.getName(), exception.getMessage());
			}
		}
		return read;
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
