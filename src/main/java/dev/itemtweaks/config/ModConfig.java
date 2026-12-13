package dev.itemtweaks.config;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonSyntaxException;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import dev.itemtweaks.ItemTweaks;

public final class ModConfig {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final Path PATH = ClientConfig.DIR.resolve("items.json");
	private static final int[] PALETTE = {
		0x3DDCFF, 0xFFD45A, 0xFF6AD5, 0x7DFF6A, 0xFF8A3D, 0xB388FF, 0xFF5D5D, 0xF4F7FB
	};

	private static final Set<String> noPullOut = new LinkedHashSet<>();
	private static final Set<String> dropProtection = new LinkedHashSet<>();
	private static final Map<String, HighlightStyle> highlights = new LinkedHashMap<>();
	private static final Theme theme = new Theme();
	private static boolean leaveConfirm = true;
	private static boolean armorHud = true;
	private static ArmorHudOptions.Layout armorLayout = ArmorHudOptions.Layout.LIST;
	private static ArmorHudOptions.Readout armorReadout = ArmorHudOptions.Readout.NUMBER;
	private static boolean armorTextBackground = true;
	private static float armorAnchorX;
	private static float armorAnchorY;
	private static int paletteCursor;

	private ModConfig() {
	}

	public static void load() {
		noPullOut.clear();
		dropProtection.clear();
		highlights.clear();
		paletteCursor = 0;
		leaveConfirm = true;
		armorHud = true;
		armorLayout = ArmorHudOptions.Layout.LIST;
		armorReadout = ArmorHudOptions.Readout.NUMBER;
		armorTextBackground = true;
		armorAnchorX = 1.0F;
		armorAnchorY = 1.0F;
		theme.reset();
		ClientConfig.migrate(PATH, "itemtweaks.json");
		if (!Files.exists(PATH)) {
			save();
			return;
		}

		try {
			FileData data = GSON.fromJson(Files.readString(PATH), FileData.class);
			if (data == null) {
				return;
			}
			if (data.noPullOut != null) {
				for (String id : data.noPullOut) {
					remember(noPullOut, id);
				}
			}
			if (data.dropProtection != null) {
				for (String id : data.dropProtection) {
					remember(dropProtection, id);
				}
			}
			if (data.highlights != null) {
				for (Map.Entry<String, ColorData> entry : data.highlights.entrySet()) {
					String id = normalize(entry.getKey());
					if (id == null || entry.getValue() == null) {
						continue;
					}
					HighlightStyle style = new HighlightStyle(parseColor(entry.getValue().color), entry.getValue().opacity);
					style.setShape(HighlightStyle.Shape.from(entry.getValue().shape));
					highlights.put(id, style);
				}
			}
			if (data.leaveConfirm != null) {
				leaveConfirm = data.leaveConfirm;
			}
			if (data.theme != null) {
				theme.read(data.theme.background, data.theme.buttons, data.theme.backgroundColor, data.theme.accentColor, data.theme.buttonColor);
			}
			if (data.armorHud != null) {
				if (data.armorHud.enabled != null) {
					armorHud = data.armorHud.enabled;
				}
				armorLayout = ArmorHudOptions.Layout.from(data.armorHud.layout);
				armorReadout = ArmorHudOptions.Readout.from(data.armorHud.readout);
				if (data.armorHud.textBackground != null) {
					armorTextBackground = data.armorHud.textBackground;
				}
				if (data.armorHud.x != null) {
					armorAnchorX = clamp01(data.armorHud.x);
				}
				if (data.armorHud.y != null) {
					armorAnchorY = clamp01(data.armorHud.y);
				}
			}
		} catch (IOException | JsonSyntaxException exception) {
			ItemTweaks.LOGGER.error("Could not read config/vrxb Visuals/items.json. Starting with an empty list.", exception);
		}
	}

	public static void save() {
		FileData data = new FileData();
		data.noPullOut = new ArrayList<>(noPullOut);
		data.dropProtection = new ArrayList<>(dropProtection);
		data.highlights = new LinkedHashMap<>();
		for (Map.Entry<String, HighlightStyle> entry : highlights.entrySet()) {
			ColorData color = new ColorData();
			color.color = entry.getValue().hex();
			color.opacity = entry.getValue().opacity();
			color.shape = entry.getValue().shape().name().toLowerCase(Locale.ROOT);
			data.highlights.put(entry.getKey(), color);
		}
		data.leaveConfirm = leaveConfirm;
		data.theme = new ThemeData();
		data.theme.background = theme.backgroundName();
		data.theme.buttons = theme.buttonsName();
		data.theme.backgroundColor = theme.backgroundHex();
		data.theme.accentColor = theme.accentHex();
		data.theme.buttonColor = theme.buttonHex();
		data.armorHud = new ArmorHudData();
		data.armorHud.enabled = armorHud;
		data.armorHud.layout = armorLayout.name().toLowerCase(Locale.ROOT);
		data.armorHud.readout = armorReadout.name().toLowerCase(Locale.ROOT);
		data.armorHud.textBackground = armorTextBackground;
		data.armorHud.x = armorAnchorX;
		data.armorHud.y = armorAnchorY;

		try {
			Files.createDirectories(PATH.getParent());
			Path temporary = PATH.resolveSibling("items.json.tmp");
			Files.writeString(temporary, GSON.toJson(data));
			Files.move(temporary, PATH, java.nio.file.StandardCopyOption.REPLACE_EXISTING, java.nio.file.StandardCopyOption.ATOMIC_MOVE);
		} catch (IOException exception) {
			ItemTweaks.LOGGER.error("Could not save config/vrxb Visuals/items.json", exception);
		}
	}

	public static boolean leaveConfirm() {
		return leaveConfirm;
	}

	public static void setLeaveConfirm(boolean enabled) {
		leaveConfirm = enabled;
	}

	public static Theme theme() {
		return theme;
	}

	public static boolean armorHud() {
		return armorHud;
	}

	public static void setArmorHud(boolean enabled) {
		armorHud = enabled;
	}

	public static ArmorHudOptions.Layout armorLayout() {
		return armorLayout;
	}

	public static void setArmorLayout(ArmorHudOptions.Layout layout) {
		armorLayout = layout == null ? ArmorHudOptions.Layout.LIST : layout;
	}

	public static ArmorHudOptions.Readout armorReadout() {
		return armorReadout;
	}

	public static void setArmorReadout(ArmorHudOptions.Readout readout) {
		armorReadout = readout == null ? ArmorHudOptions.Readout.NUMBER : readout;
	}

	public static boolean armorTextBackground() {
		return armorTextBackground;
	}

	public static void setArmorTextBackground(boolean enabled) {
		armorTextBackground = enabled;
	}

	public static float armorAnchorX() {
		return armorAnchorX;
	}

	public static float armorAnchorY() {
		return armorAnchorY;
	}

	public static void setArmorAnchor(float x, float y) {
		armorAnchorX = clamp01(x);
		armorAnchorY = clamp01(y);
	}

	private static float clamp01(float value) {
		if (Float.isNaN(value) || value < 0.0F) {
			return 0.0F;
		}
		if (value > 1.0F) {
			return 1.0F;
		}
		return value;
	}

	public static boolean skipsPullOut(ItemStack stack) {
		return contains(noPullOut, stack);
	}

	public static boolean isDropProtected(ItemStack stack) {
		return contains(dropProtection, stack);
	}

	public static HighlightStyle highlight(ItemStack stack) {
		String id = idOf(stack);
		return id == null ? null : highlights.get(id);
	}

	public static List<String> noPullOutIds() {
		return List.copyOf(noPullOut);
	}

	public static List<String> dropProtectionIds() {
		return List.copyOf(dropProtection);
	}

	public static List<String> highlightIds() {
		return List.copyOf(highlights.keySet());
	}

	public static HighlightStyle style(String id) {
		return highlights.get(id);
	}

	public static boolean togglePullOut(Item item) {
		return toggle(noPullOut, item);
	}

	public static boolean toggleDropProtection(Item item) {
		return toggle(dropProtection, item);
	}

	public static boolean hasPullOut(String id) {
		return noPullOut.contains(id);
	}

	public static boolean hasDropProtection(String id) {
		return dropProtection.contains(id);
	}

	public static boolean hasHighlight(String id) {
		return highlights.containsKey(id);
	}

	public static HighlightStyle addHighlight(Item item) {
		String id = idOf(item);
		HighlightStyle style = highlights.get(id);
		if (style == null) {
			style = new HighlightStyle(PALETTE[paletteCursor % PALETTE.length], HighlightStyle.DEFAULT_OPACITY);
			paletteCursor++;
			highlights.put(id, style);
		}
		return style;
	}

	public static void removeHighlight(String id) {
		highlights.remove(id);
	}

	public static void clearPullOut() {
		noPullOut.clear();
	}

	public static void clearDropProtection() {
		dropProtection.clear();
	}

	public static void clearHighlights() {
		highlights.clear();
	}

	public static int parseColor(String raw) {
		int[] parsed = parseColorAndOpacity(raw);
		return parsed == null ? HighlightStyle.DEFAULT_RGB : parsed[0];
	}

	public static int[] parseColorAndOpacity(String raw) {
		if (raw == null) {
			return null;
		}
		String hex = raw.trim();
		if (hex.startsWith("#")) {
			hex = hex.substring(1);
		}
		if (hex.length() == 3) {
			hex = "" + hex.charAt(0) + hex.charAt(0) + hex.charAt(1) + hex.charAt(1) + hex.charAt(2) + hex.charAt(2);
		}
		try {
			if (hex.length() == 6) {
				return new int[] { Integer.parseInt(hex, 16) & 0xFFFFFF, -1 };
			}
			if (hex.length() == 8) {
				int rgba = (int) Long.parseLong(hex, 16);
				int rgb = (rgba >> 8) & 0xFFFFFF;
				int alpha = rgba & 0xFF;
				return new int[] { rgb, alpha };
			}
		} catch (NumberFormatException exception) {
			return null;
		}
		return null;
	}

	private static boolean toggle(Set<String> set, Item item) {
		String id = idOf(item);
		if (!set.add(id)) {
			set.remove(id);
			return false;
		}
		return true;
	}

	private static boolean contains(Set<String> set, ItemStack stack) {
		String id = idOf(stack);
		return id != null && set.contains(id);
	}

	private static void remember(Set<String> set, String raw) {
		String id = normalize(raw);
		if (id != null) {
			set.add(id);
		}
	}

	private static String normalize(String raw) {
		if (raw == null || raw.isBlank() || !raw.contains(":")) {
			return null;
		}
		try {
			Identifier identifier = Identifier.parse(raw.trim().toLowerCase(Locale.ROOT));
			return identifier.toString();
		} catch (RuntimeException exception) {
			ItemTweaks.LOGGER.warn("Ignoring invalid item id '{}'", raw);
			return null;
		}
	}

	private static String idOf(ItemStack stack) {
		if (stack == null || stack.isEmpty()) {
			return null;
		}
		return idOf(stack.getItem());
	}

	private static String idOf(Item item) {
		Identifier identifier = BuiltInRegistries.ITEM.getKey(item);
		return identifier.toString();
	}

	private static final class FileData {
		int version = 1;
		List<String> noPullOut = new ArrayList<>();
		List<String> dropProtection = new ArrayList<>();
		Map<String, ColorData> highlights = new LinkedHashMap<>();
		Boolean leaveConfirm;
		ThemeData theme;
		ArmorHudData armorHud;
	}

	private static final class ArmorHudData {
		Boolean enabled;
		String layout = "list";
		String readout = "number";
		Boolean textBackground;
		Float x;
		Float y;
	}

	private static final class ThemeData {
		String background = "glass";
		String buttons = "soft";
		String backgroundColor = "#12161DF0";
		String accentColor = "#3DDCFF";
		String buttonColor = "#1C2836FF";
	}

	private static final class ColorData {
		String color = "#3DDCFF";
		float opacity = HighlightStyle.DEFAULT_OPACITY;
		String shape = "solid";
	}
}
