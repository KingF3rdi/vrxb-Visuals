package dev.itemtweaks.screen;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;
import java.util.function.DoubleFunction;
import java.util.function.DoubleSupplier;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;
import java.util.function.Supplier;

import org.lwjgl.glfw.GLFW;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

import dev.itemtweaks.client.ui.Ui;
import dev.itemtweaks.config.ArmorHudOptions;
import dev.itemtweaks.config.ClientConfig;
import dev.itemtweaks.config.HighlightStyle;
import dev.itemtweaks.config.ModConfig;
import dev.itemtweaks.hud.HudEditorScreen;
import dev.itemtweaks.hud.Widgets;
import dev.itemtweaks.music.MediaControl;

/**
 * The client menu drawn like the HUD: one floating glass panel per category, a row per module,
 * and settings that fold out under the module. The game and the HUD stay visible behind it.
 */
public final class HudMenuScreen extends ZoomScreen {
	private static final int PANEL_W = 98;
	private static final int HEADER = 18;
	private static final int ROW = 15;
	private static final int PAD = 4;
	private static final int DOCK_H = 20;
	private static final Set<String> EXPANDED = new HashSet<>();

	private final Screen parent;
	private final List<Panel> panels = new ArrayList<>();
	private long openedAt;

	private Panel dragging;
	private int grabX;
	private int grabY;
	private double pressX;
	private double pressY;
	private boolean moved;
	private Slot slider;

	public HudMenuScreen(Screen parent) {
		super(Component.literal(ClientConfig.NAME));
		this.parent = parent;
	}

	@Override
	protected void init() {
		this.applyZoom();
		if (this.openedAt == 0L) {
			this.openedAt = System.currentTimeMillis();
		}
		this.build();
		this.placeDefaults();
	}

	private void build() {
		ClientConfig c = ClientConfig.get();
		this.panels.clear();
		this.panels.add(new Panel("hud", "HUD", List.of(
			group("Look", "Default is solid. Glassy and Liquid raise the glass. Roundness opens the corners up to the shape each widget was drawn with.",
				cycle("Style", () -> c.hudStyle, v -> {
					c.hudStyle = v;
					c.glassAmount = v == 0 ? 0.0F : v == 2 ? 0.75F : 1.0F;
				}, "Default", "Glassy", "Liquid glass"),
				slider("Glass", () -> c.glassAmount, v -> c.glassAmount = (float) v, HudMenuScreen::percent),
				slider("Opacity", () -> c.hudOpacity, v -> c.hudOpacity = (float) v, HudMenuScreen::percent),
				slider("Roundness", () -> c.hudRoundness, v -> c.hudRoundness = (float) v, HudMenuScreen::percent)),
			module("FPS", "Frames per second in a pill.", () -> c.fps, v -> c.fps = v),
			module("Ping & TPS", "Your latency and the server's ticks per second.", () -> c.ping, v -> c.ping = v),
			module("Clock", "Local time and how long you have been on.", () -> c.clock, v -> c.clock = v,
				toggle("24-hour time", () -> c.clock24h, v -> c.clock24h = v)),
			module("Totems", "Totems left in your whole inventory.", () -> c.totems, v -> c.totems = v,
				toggle("Pulse", () -> c.totemPulse, v -> c.totemPulse = v),
				toggle("Hide at zero", () -> c.totemHideZero, v -> c.totemHideZero = v),
				slider("Warn at", () -> c.totemWarnAt / 8.0, v -> c.totemWarnAt = (int) Math.round(v * 8), ratio -> Component.literal(Integer.toString((int) Math.round(ratio * 8))))),
			module("Armor", "Worn armor with durability.", ModConfig::armorHud, ModConfig::setArmorHud,
				cycle("Layout", () -> ModConfig.armorLayout().ordinal(), v -> {
					ModConfig.setArmorLayout(ArmorHudOptions.Layout.values()[v]);
					ModConfig.save();
				}, "List", "Hotbar"),
				cycle("Durability", () -> ModConfig.armorReadout().ordinal(), v -> {
					ModConfig.setArmorReadout(ArmorHudOptions.Readout.values()[v]);
					ModConfig.save();
				}, "Number", "Bar", "Percent"),
				toggle("Warn when low", () -> c.armorWarn, v -> c.armorWarn = v)),
			module("Animations", "Slides, fades, and pulses on the HUD, the menu, and the target box.", () -> c.animations, v -> c.animations = v,
				toggle("Menu motion", () -> c.menuAnimations, v -> c.menuAnimations = v),
				slider("Speed", () -> c.animationSpeed, v -> c.animationSpeed = (float) v, HudMenuScreen::percent)),
			module("Keystrokes", "WASD, mouse buttons with CPS, and space. Keys light up as you press them.", () -> c.keystrokes, v -> c.keystrokes = v),
			module("CPS", "Left and right clicks per second.", () -> c.cps, v -> c.cps = v),
			module("Coordinates", "Your block position and the way you face.", () -> c.coords, v -> c.coords = v),
			module("Potion effects", "Active effects with time left; turns red in the last 10 seconds.", () -> c.potions, v -> c.potions = v),
			module("Cooldowns", "Pearl, wind charge, shield and chorus fruit cooldowns while they run.", () -> c.cooldowns, v -> c.cooldowns = v),
			module("Chat clear", "HUD modules slide up so chat does not cover them.", () -> c.chatAvoid, v -> c.chatAvoid = v),
			action("Edit layout", "Drag every widget where you want it.", () -> this.minecraft.setScreen(new HudEditorScreen(this)))
		)));
		this.panels.add(new Panel("music", "Music", List.of(
			module("Now playing", "The song from Spotify or any media app.", () -> c.music, v -> c.music = v,
				toggle("Idle card", () -> c.musicIdleCard, v -> c.musicIdleCard = v),
				toggle("Lyric line", () -> c.lyricLine, v -> c.lyricLine = v),
				setAction("Play / pause", () -> MediaControl.send(MediaControl.Action.PLAY_PAUSE)),
				setAction("Next song", () -> MediaControl.send(MediaControl.Action.NEXT)),
				setAction("Previous song", () -> MediaControl.send(MediaControl.Action.PREVIOUS))),
			module("Floating lyrics", "Each line pops up on screen as it is sung.", () -> c.floatingLyrics, v -> c.floatingLyrics = v,
				cycle("Place", () -> c.lyricMode, v -> c.lyricMode = v, "Screen", "Pinned", "Sky"),
				cycle("Font", () -> c.lyricFont, v -> c.lyricFont = v, "Clean", "Bold", "Pixel"),
				cycle("Words", () -> c.lyricStyle, v -> c.lyricStyle = v, "Sweep", "Word by word", "Words appear"),
				slider("Size", () -> (c.lyricSize - 0.5) / 1.0, v -> c.lyricSize = (float) (0.5 + v), ratio -> Component.literal(Math.round((0.5 + ratio) * 100) + "%")),
				colors(() -> c.accent, v -> c.accent = v))
		)));
		this.panels.add(new Panel("nametags", "Nametags", List.of(
			module("Nametags", "Rounded tags. Pop numbers come from TotemCounter.", () -> c.nametags, v -> c.nametags = v,
				toggle("Totem pops", () -> c.nametagPops, v -> c.nametagPops = v),
				toggle("Pops on my tag", () -> c.nametagOwnPops, v -> c.nametagOwnPops = v),
				toggle("Below name", () -> c.nametagBelowName, v -> c.nametagBelowName = v),
				toggle("V badge", () -> c.nametagBadge, v -> c.nametagBadge = v)),
			module("Own nametag", "See your own tag in third person.", () -> c.nametagOwn, v -> c.nametagOwn = v)
		)));
		this.panels.add(new Panel("combat", "Combat", List.of(
			module("Target box", "A glowing box on whoever you last hit.", () -> c.targetBox, v -> c.targetBox = v,
				colors(() -> c.targetColor, v -> c.targetColor = v)),
			module("Hitboxes", "Glowing boxes on players you can see. Gold burst on a totem pop.", () -> c.hitboxes, v -> c.hitboxes = v,
				toggle("Mobs too", () -> c.mobsToo, v -> c.mobsToo = v),
				slider("Thickness", () -> c.hitboxThickness, v -> c.hitboxThickness = (float) v, HudMenuScreen::percent),
				slider("Glow", () -> c.hitboxGlow, v -> c.hitboxGlow = (float) v, HudMenuScreen::percent),
				slider("Line opacity", () -> c.hitboxOpacity, v -> c.hitboxOpacity = (float) v, HudMenuScreen::percent),
				slider("Fill", () -> c.hitboxFill / 0.4, v -> c.hitboxFill = (float) (v * 0.4), HudMenuScreen::percent),
				cycle("Shape", () -> c.hitboxStyle, v -> c.hitboxStyle = v, "Full box", "Corners"),
				cycle("Colors", () -> c.hitboxMode, v -> c.hitboxMode = v, "Own color", "Gradient", "Rainbow"),
				colors("Second color", () -> c.hitboxSecondary, v -> c.hitboxSecondary = v),
				colors(() -> c.hitboxColor, v -> c.hitboxColor = v)),
			module("Outlines", "A colored outline around players you can see.", () -> c.outlines, v -> c.outlines = v,
				cycle("Preset", () -> c.glowPreset, ClientScreen::glowPreset, ClientScreen.GLOW_PRESETS),
				toggle("Glow", () -> c.outlineGlow, v -> c.outlineGlow = v),
				slider("Thickness", () -> c.outlineThickness, v -> c.outlineThickness = (float) v, HudMenuScreen::percent),
				slider("Glow amount", () -> c.outlineGlowAmount, v -> c.outlineGlowAmount = (float) v, HudMenuScreen::percent),
				slider("Glow radius", () -> c.glowRadius, v -> c.glowRadius = (float) v, HudMenuScreen::percent),
				slider("Outer glow", () -> c.glowOuter, v -> c.glowOuter = (float) v, HudMenuScreen::percent),
				slider("Inner glow", () -> c.glowInner, v -> c.glowInner = (float) v, HudMenuScreen::percent),
				slider("Line opacity", () -> c.outlineOpacity, v -> c.outlineOpacity = (float) v, HudMenuScreen::percent),
				cycle("Quality", () -> c.glowQuality, v -> c.glowQuality = v, "Low", "Medium", "High"),
				cycle("Colors", () -> c.glowMode, v -> c.glowMode = v, "Own color", "Gradient", "Rainbow"),
				slider("Color speed", () -> c.glowSpeed, v -> c.glowSpeed = (float) v, HudMenuScreen::percent),
				colors("Second color", () -> c.glowSecondary, v -> c.glowSecondary = v),
				toggle("Health colors", () -> c.outlineHealth, v -> c.outlineHealth = v),
				toggle("Mobs too", () -> c.mobsToo, v -> c.mobsToo = v),
				colors(() -> c.outlineColor, v -> c.outlineColor = v)),
			module("Hit marker", "Ticks spring out from the crosshair when you land a hit.", () -> c.hitMarker, v -> c.hitMarker = v),
			module("Damage numbers", "Damage floats up off whoever gets hurt.", () -> c.damageNumbers, v -> c.damageNumbers = v),
			module("Shield status", "Colors a shield green when it is ready, blue while blocking, and red when it is disabled.", () -> c.shieldStatus, v -> c.shieldStatus = v,
				colors("Ready", () -> c.shieldReady, v -> c.shieldReady = v),
				colors("Blocking", () -> c.shieldBlocking, v -> c.shieldBlocking = v),
				colors("Disabled", () -> c.shieldDisabled, v -> c.shieldDisabled = v),
				slider("Opacity", () -> c.shieldOpacity, v -> c.shieldOpacity = (float) v, HudMenuScreen::percent),
				toggle("Glow", () -> c.shieldGlow, v -> c.shieldGlow = v),
				toggle("Only mine", () -> c.shieldOnlyMine, v -> c.shieldOnlyMine = v)),
			group("Shield break", "Replaces the vanilla shield-break sound.",
				cycle("Sound", () -> c.shieldSound, v -> c.shieldSound = v, dev.itemtweaks.visual.Cue.SHIELDS),
				slider("Volume", () -> c.shieldVolume, v -> c.shieldVolume = (float) v, HudMenuScreen::percent)),
			group("Effects", "Hit, kill, and mace bursts. Preview them on your skin.",
				cycle("Hit", () -> c.hitEffect, v -> c.hitEffect = v, dev.itemtweaks.visual.Fx.HITS),
				cycle("Kill", () -> c.killEffect, v -> c.killEffect = v, dev.itemtweaks.visual.Fx.KILLS),
				cycle("Mace", () -> c.maceEffect, v -> c.maceEffect = v, dev.itemtweaks.visual.Fx.MACES),
				cycle("Hit sound", () -> c.hitSound, v -> c.hitSound = v, dev.itemtweaks.visual.Cue.HITS),
				cycle("Kill sound", () -> c.killSound, v -> c.killSound = v, dev.itemtweaks.visual.Cue.KILLS),
				colors(() -> c.effectColor, v -> c.effectColor = v),
				setAction("Preview on your skin", () -> this.minecraft.setScreen(new PreviewScreen(this)))),
			module("Crystal glow", "A glowing outline and a soft light around the core.", () -> c.crystalGlow, v -> c.crystalGlow = v,
				colors(() -> c.crystalColor, v -> c.crystalColor = v),
				slider("Size", () -> (c.crystalGlowSize - 0.4) / 1.6, v -> c.crystalGlowSize = (float) (0.4 + v * 1.6),
					v -> Component.literal(Math.round((0.4 + v * 1.6) * 100) + "%")))
		)));
		this.panels.add(new Panel("cosmetics", "Cosmetics", List.of(
			module("Hat", "A voxel Santa hat. Only you can see cosmetics.", () -> c.hat, v -> c.hat = v,
				colors(() -> c.hatColor, v -> c.hatColor = v)),
			module("Wings", "Crystal shards with glowing cores, or bat wings. Hidden while you wear an elytra.", () -> c.wings, v -> c.wings = v,
				cycle("Style", () -> c.wingStyle, v -> c.wingStyle = v, "Crystal", "Bat"),
				colors(() -> c.wingsColor, v -> c.wingsColor = v)),
			module("Floating crystals", "Three crystals circle you, each with a glowing core.", () -> c.crystals, v -> c.crystals = v,
				colors(() -> c.crystalsColor, v -> c.crystalsColor = v)),
			module("Halo", "A floating ring above your head.", () -> c.halo, v -> c.halo = v,
				colors(() -> c.haloColor, v -> c.haloColor = v)),
			module("Trail", "Sparkles behind you while you move.", () -> c.trail, v -> c.trail = v)
		)));
		this.panels.add(new Panel("look", "Look", List.of(
			module("UI size", "Size of the HUD and menus. 100% looks like GUI scale 3, at any GUI scale.", () -> true, v -> { },
				slider("Size", ClientScreen::uiSizeValue, ClientScreen::setUiSize,
					v -> Component.literal(Math.round((Math.round((0.6 + v) * 20.0) / 20.0) * 100.0) + "%"))),
			module("Menu opacity", "How solid the menu panels are. Lower shows more of the game.", () -> true, v -> { },
				slider("Opacity", () -> (c.menuOpacity - 20) / 80.0, v -> c.menuOpacity = (int) Math.round(20 + v * 80),
					v -> Component.literal(Math.round(20 + v * 80) + "%")))
		)));
		this.panels.add(new Panel("items", "Items", List.of(
			action("No pull-out", "Choose items that skip the raise animation.",
				() -> this.minecraft.setScreen(new ItemPickerScreen(this, ItemPickerScreen.Mode.PULL_OUT))),
			action("Highlighter", "Choose items that get a colored marker in your inventory.",
				() -> this.minecraft.setScreen(new ItemPickerScreen(this, ItemPickerScreen.Mode.HIGHLIGHT))),
			module("Marker look", "Style and opacity of every highlighted item: solid, glow or glass.", () -> true, v -> { },
				slider("Style", () -> markerShape().ordinal() / 2.0,
					v -> setMarkerShape(HighlightStyle.Shape.values()[(int) Math.round(v * 2)]),
					v -> Component.literal(HighlightStyle.Shape.values()[(int) Math.round(v * 2)].name().toLowerCase(java.util.Locale.ROOT))),
				slider("Opacity", () -> markerOpacity(), v -> setMarkerOpacity((float) v),
					v -> Component.literal(Math.round(v * 100) + "%"))),
			action("Drop protection", "Choose items that cannot be dropped.",
				() -> this.minecraft.setScreen(new ItemPickerScreen(this, ItemPickerScreen.Mode.DROP))),
			module("Leave confirm", "Asks before you disconnect or save and quit.", ModConfig::leaveConfirm, ModConfig::setLeaveConfirm),
			module("Mark dropped items", "Off by default. A mark on items on the ground.", () -> c.markDroppedItems, v -> c.markDroppedItems = v)
		)));
		this.panels.add(new Panel("game", "Game", List.of(
			module("No hurt camera", "The view stays still when you take damage.", () -> c.noHurtCam, v -> c.noHurtCam = v),
			module("Low fire", "Fire sits lower so you can see.", () -> c.lowFire, v -> c.lowFire = v),
			module("Low shield", "Your shield sits lower while you block.", () -> c.lowShield, v -> c.lowShield = v),
			module("Clean explosions", "Hides the explosion cloud from crystals.", () -> c.cleanExplosions, v -> c.cleanExplosions = v),
			module("Pause skin", "Your skin stands on the pause screen.", () -> c.pauseSkin, v -> c.pauseSkin = v)
		)));
		this.panels.add(new Panel("world", "World", List.of(
			module("Time changer", "Your own time of day. The server is not changed.", () -> c.timeChanger, v -> c.timeChanger = v,
				slider("Time", () -> c.time / 24000.0, v -> c.time = (int) Math.round(v * 23999), ClientScreen::timeLabel),
				setAction("Sunset", () -> preset(c, 12600)),
				setAction("Noon", () -> preset(c, 6000)),
				setAction("Night", () -> preset(c, 18000)))
		)));
		for (Panel panel : this.panels) {
			int[] saved = c.panels.get(panel.id);
			if (saved != null && saved.length == 3) {
				panel.x = saved[0];
				panel.y = saved[1];
				panel.collapsed = saved[2] != 0;
				panel.placed = true;
			}
		}
	}

	private static void preset(ClientConfig c, int time) {
		c.timeChanger = true;
		c.time = time;
	}

	private void placeDefaults() {
		int x = 8;
		int y = 52;
		int rowHeight = 0;
		for (Panel panel : this.byOrder()) {
			if (x + PANEL_W > this.width - 8) {
				x = 8;
				y += rowHeight + 8;
				rowHeight = 0;
			}
			if (!panel.placed) {
				panel.x = x;
				panel.y = y;
				// pinned from now on: expanding or collapsing another panel never moves this one
				this.remember(panel);
			}
			x += PANEL_W + 6;
			rowHeight = Math.max(rowHeight, panel.baseHeight());
		}
	}

	private void remember(Panel panel) {
		ClientConfig.get().panels.put(panel.id, new int[] {panel.x, panel.y, panel.collapsed ? 1 : 0});
		panel.placed = true;
	}

	private float ease(int index) {
		ClientConfig config = ClientConfig.get();
		if (!config.menuAnimations) {
			return 1.0F;
		}
		float speed = Math.max(0.35F, config.animSpeed());
		long age = (long) ((System.currentTimeMillis() - this.openedAt) * speed) - index * 35L;
		float t = Mth.clamp(age / 220.0F, 0.0F, 1.0F);
		float inv = 1.0F - t;
		return 1.0F - inv * inv * inv;
	}

	@Override
	protected void renderBackgroundZoomed(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		if (this.minecraft.level == null) {
			this.renderPanorama(graphics, partialTick);
		}
		graphics.fill(0, 0, this.width, this.height, Ui.fade(Ui.withAlpha(0x060810, Math.round(0x50 * menuOpacity())), this.ease(0)));
	}

	@Override
	protected void renderZoomed(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		graphics.nextStratum();
		int accent = 0xFF000000 | ClientConfig.get().accent;
		List<Slot> slots = this.layout();
		Slot hovered = this.slotAt(slots, mouseX, mouseY);

		for (int i = 0; i < this.panels.size(); i++) {
			Panel panel = this.panels.get(i);
			float a = this.ease(this.order(panel));
			this.renderPanel(graphics, panel, slots, hovered, 0, a, accent);
			graphics.nextStratum();
		}

		String hint = "Click to toggle  \u2022  Right-click for settings  \u2022  Drag a header to move";
		if (hovered != null && hovered.module != null && hovered.setting == null) {
			hint = hovered.module.description;
		}
		this.renderDock(graphics, mouseX, mouseY, accent, hint);
	}

	private int order(Panel panel) {
		return switch (panel.id) {
			case "hud" -> 0;
			case "music" -> 1;
			case "nametags" -> 2;
			case "combat" -> 3;
			case "cosmetics" -> 4;
			default -> 5;
		};
	}

	private void renderPanel(GuiGraphics graphics, Panel panel, List<Slot> slots, Slot hovered, int lift, float a, int accent) {
		int x = panel.x;
		int y = panel.y + lift;
		int h = panel.height();
		Ui.surface(graphics, x, y, PANEL_W, h, 7.0F, Ui.fade(Ui.withAlpha(0x101116, Math.round(255 * menuOpacity())), a));

		int on = 0;
		int total = 0;
		for (Module module : panel.modules) {
			if (module.on != null) {
				total++;
				if (module.on.getAsBoolean()) {
					on++;
				}
			}
		}
		Ui.round(graphics, x + 7, y + 7, 4, 4, 2.0F, Ui.fade(accent, a));
		Component title = Ui.bold(panel.title);
		Ui.text(graphics, title, x + 15, y + 4, Ui.fade(Ui.TEXT, a));
		String count = total == 0 ? "" : on + "/" + total;
		Component countText = Ui.medium(count);
		int chevronX = x + PANEL_W - 11;
		int countX = chevronX - 7 - Ui.width(countText);
		if (countX >= x + 15 + Ui.width(title) + 6) {
			Ui.text(graphics, countText, countX, y + 5, Ui.fade(Ui.MUTED, a));
		}
		this.chevron(graphics, chevronX, y + 8, panel.collapsed, Ui.fade(Ui.MUTED, a));
		if (panel.collapsed) {
			return;
		}
		Ui.round(graphics, x + 6, y + HEADER - 1, PANEL_W - 12, 1, 0.0F, Ui.fade(0x16FFFFFF, a));

		for (Slot slot : slots) {
			if (slot.panel != panel) {
				continue;
			}
			int sy = slot.y + lift;
			boolean hot = slot == hovered;
			if (slot.setting != null) {
				this.renderSetting(graphics, slot, sy, hot, a, accent);
			} else {
				this.renderModule(graphics, slot, sy, hot, a, accent);
			}
		}
	}

	private void renderModule(GuiGraphics graphics, Slot slot, int y, boolean hot, float a, int accent) {
		Module module = slot.module;
		int x = slot.x;
		int w = slot.w;
		int h = slot.h - 1;
		if (module.on == null) {
			Ui.round(graphics, x, y, w, h, 4.0F, Ui.fade(hot ? 0x1CFFFFFF : 0x0AFFFFFF, a));
			Ui.text(graphics, Ui.medium(module.name), x + 7, y + 3, Ui.fade(Ui.TEXT, a));
			if (module.settings.isEmpty()) {
				Ui.text(graphics, Ui.medium("\u203a"), x + w - 9, y + 3, Ui.fade(hot ? accent : Ui.MUTED, a));
			} else {
				boolean open = EXPANDED.contains(module.key());
				int color = Ui.fade(open ? accent : 0x90FFFFFF, a);
				for (int i = 0; i < 3; i++) {
					Ui.dot(graphics, x + w - 11 + i * 2.5F, y + h / 2.0F, 0.75F, color);
				}
			}
			return;
		}
		boolean enabled = module.on.getAsBoolean();
		if (enabled) {
			Ui.round(graphics, x, y, w, h, 4.0F, Ui.fade(Ui.withAlpha(accent, hot ? 0x40 : 0x2A), a));
			Ui.round(graphics, x + 2, y + 4, 2, h - 8, 1.0F, Ui.fade(accent, a));
		} else if (hot) {
			Ui.round(graphics, x, y, w, h, 4.0F, Ui.fade(0x14FFFFFF, a));
		}
		Ui.text(graphics, Ui.medium(module.name), x + 7, y + 3, Ui.fade(enabled ? Ui.TEXT : Ui.MUTED, a));
		if (!module.settings.isEmpty()) {
			boolean open = EXPANDED.contains(module.key());
			int color = Ui.fade(open ? accent : 0x90FFFFFF, a);
			for (int i = 0; i < 3; i++) {
				Ui.dot(graphics, x + w - 11 + i * 2.5F, y + h / 2.0F, 0.75F, color);
			}
		}
	}

	private void renderSetting(GuiGraphics graphics, Slot slot, int y, boolean hot, float a, int accent) {
		Setting setting = slot.setting;
		int x = slot.x;
		int w = slot.w;
		if (slot.first) {
			Ui.round(graphics, x, y - 1, w, slot.groupHeight + 1, 4.0F, Ui.fade(0xF012141A, a));
		}
		switch (setting.kind) {
			case TOGGLE -> {
				boolean value = setting.bool.getAsBoolean();
				Ui.small(graphics, this.font, setting.name, x + 8, y + 3.5F, 0.72F, Ui.fade(hot ? Ui.TEXT : 0xFFC4C8D2, a));
				int sx = x + w - 20;
				Ui.round(graphics, sx, y + 3, 14, 7, 3.5F, Ui.fade(value ? accent : 0x40FFFFFF, a));
				Ui.dot(graphics, value ? sx + 10.5F : sx + 3.5F, y + 6.5F, 2.5F, Ui.fade(value ? 0xFF0B0D12 : 0xFFE6E8EE, a));
			}
			case ACTION -> {
				String action = setting.valueLabel == null ? setting.name : setting.name + ": " + setting.valueLabel.get();
				Ui.small(graphics, this.font, Ui.fit(this.font, action, Math.round((w - 18) / 0.72F)), x + 8, y + 3.5F, 0.72F, Ui.fade(hot ? accent : 0xFFC4C8D2, a));
				Ui.small(graphics, this.font, "\u203a", x + w - 10, y + 3, 0.8F, Ui.fade(hot ? accent : Ui.MUTED, a));
			}
			case COLORS -> {
				int current = setting.color.getAsInt() & 0xFFFFFF;
				int[] swatches = ClientScreen.SWATCHES;
				int labelW = setting.labelWidth();
				if (labelW > 0) {
					Ui.small(graphics, this.font, setting.name, x + 8, y + 3.5F, 0.72F, Ui.fade(0xFFC4C8D2, a));
				}
				int step = (w - 12 - labelW) / (swatches.length + 1);
				for (int i = 0; i < swatches.length; i++) {
					int cx = x + 6 + labelW + i * step + (step - 7) / 2;
					if (swatches[i] == current) {
						Ui.outlineRound(graphics, cx - 2, y + 1, 11, 11, 5.5F, Ui.fade(0xFFFFFFFF, a));
					}
					Ui.round(graphics, cx, y + 3, 7, 7, 3.5F, Ui.fade(0xFF000000 | swatches[i], a));
				}
				// the last slot opens the full color picker; it shows the color when it is not one of the presets
				int px = x + 6 + labelW + swatches.length * step + (step - 7) / 2;
				boolean custom = java.util.Arrays.stream(swatches).noneMatch(sw -> sw == current);
				if (custom) {
					Ui.outlineRound(graphics, px - 2, y + 1, 11, 11, 5.5F, Ui.fade(0xFFFFFFFF, a));
					Ui.round(graphics, px, y + 3, 7, 7, 3.5F, Ui.fade(0xFF000000 | current, a));
				} else {
					Ui.small(graphics, this.font, "+", px + 1, y + 2.5F, 0.9F, Ui.fade(0xFFC4C8D2, a));
				}
			}
			case SLIDER -> {
				double value = setting.value.getAsDouble();
				Ui.small(graphics, this.font, setting.name, x + 8, y + 3, 0.72F, Ui.fade(0xFFC4C8D2, a));
				String label = setting.label.apply(value).getString();
				Ui.small(graphics, this.font, label, x + w - 8 - this.font.width(label) * 0.72F, y + 3, 0.72F, Ui.fade(Ui.TEXT, a));
				int trackX = x + 8;
				int trackW = w - 16;
				float ratio = (float) Mth.clamp(value, 0.0, 1.0);
				Ui.round(graphics, trackX, y + 12, trackW, 3, 1.5F, Ui.fade(0x30FFFFFF, a));
				Ui.round(graphics, trackX, y + 12, Math.round(trackW * ratio), 3, 1.5F, Ui.fade(accent, a));
				Ui.dot(graphics, trackX + trackW * ratio, y + 13.5F, 3.0F, Ui.fade(0xFFF5F6FA, a));
			}
		}
	}

	private void chevron(GuiGraphics graphics, int cx, int cy, boolean collapsed, int color) {
		for (int i = 0; i < 3; i++) {
			if (collapsed) {
				Ui.round(graphics, cx - 1 + i, cy - 3 + i, 1, 1, 0.0F, color);
				Ui.round(graphics, cx - 1 + i, cy + 3 - i, 1, 1, 0.0F, color);
			} else {
				Ui.round(graphics, cx - 3 + i, cy - 1 + i, 1, 1, 0.0F, color);
				Ui.round(graphics, cx + 3 - i, cy - 1 + i, 1, 1, 0.0F, color);
			}
		}
	}

	private List<DockButton> dockButtons() {
		List<DockButton> buttons = new ArrayList<>();
		buttons.add(new DockButton("Edit HUD", () -> this.minecraft.setScreen(new HudEditorScreen(this))));
		buttons.add(new DockButton("Classic menu", () -> {
			ClientConfig.get().classicMenu = true;
			ClientConfig.save();
			this.minecraft.setScreen(new ClientScreen(this.parent));
		}));
		buttons.add(new DockButton("Reset panels", this::resetPanels));
		Component brand = Ui.bold("vrxb");
		int width = 10 + Ui.width(brand) + 10;
		for (DockButton button : buttons) {
			button.w = Ui.width(Ui.medium(button.label)) + 12;
			width += button.w + 2;
		}
		width += 6;
		int x = (this.width - width) / 2 + 10 + Ui.width(brand) + 10;
		for (DockButton button : buttons) {
			button.x = x;
			x += button.w + 2;
		}
		return buttons;
	}

	private int dockY() {
		return this.height - DOCK_H - 8;
	}

	private void renderDock(GuiGraphics graphics, int mouseX, int mouseY, int accent, String hint) {
		float a = this.ease(3);
		int y = this.dockY();
		List<DockButton> buttons = this.dockButtons();
		Component brand = Ui.bold("vrxb");
		int left = buttons.get(0).x - 10 - Ui.width(brand) - 10;
		DockButton last = buttons.get(buttons.size() - 1);
		int right = last.x + last.w + 6;
		Ui.surface(graphics, left, y, right - left, DOCK_H, DOCK_H / 2.0F, Ui.fade(Ui.withAlpha(0x101116, Math.round(255 * menuOpacity())), a));
		Component hintText = Ui.medium(hint);
		int hintW = Math.min(Ui.width(hintText), this.width - 20);
		int hintX = (this.width - hintW - 16) / 2;
		Ui.surface(graphics, hintX, y - 18, hintW + 16, 14, 7.0F, Ui.fade(Ui.withAlpha(0x101116, Math.round(220 * menuOpacity())), a));
		graphics.nextStratum();
		Ui.text(graphics, brand, left + 10, y + 5, Ui.fade(accent, a));
		Ui.round(graphics, buttons.get(0).x - 6, y + 5, 1, DOCK_H - 10, 0.0F, Ui.fade(0x30FFFFFF, a));
		for (DockButton button : buttons) {
			boolean hot = mouseX >= button.x && mouseX < button.x + button.w && mouseY >= y + 3 && mouseY < y + DOCK_H - 3;
			if (hot) {
				Ui.round(graphics, button.x, y + 3, button.w, DOCK_H - 6, (DOCK_H - 6) / 2.0F, Ui.fade(Ui.withAlpha(accent, 0x30), a));
			}
			Ui.text(graphics, Ui.medium(button.label), button.x + 6, y + 6, Ui.fade(hot ? Ui.TEXT : 0xFFC4C8D2, a));
		}
		Ui.text(graphics, Ui.fit(Ui::medium, hint, this.width - 20), hintX + 8, y - 15, Ui.fade(Ui.MUTED, a));
	}

	private void resetPanels() {
		ClientConfig.get().panels.clear();
		for (Panel panel : this.panels) {
			panel.placed = false;
			panel.collapsed = false;
		}
		this.placeDefaults();
	}

	private List<Panel> byOrder() {
		List<Panel> sorted = new ArrayList<>(this.panels);
		sorted.sort(java.util.Comparator.comparingInt(this::order));
		return sorted;
	}

	private List<Slot> layout() {
		this.placeDefaults();
		List<Slot> slots = new ArrayList<>();
		for (Panel panel : this.panels) {
			panel.x = Mth.clamp(panel.x, 2, Math.max(2, this.width - PANEL_W - 2));
			panel.y = Mth.clamp(panel.y, Math.min(2, this.height - panel.height() - 2), Math.max(2, this.height - HEADER - 2));
			if (panel.collapsed) {
				continue;
			}
			int y = panel.y + HEADER + 2;
			for (Module module : panel.modules) {
				slots.add(new Slot(panel, module, null, panel.x + PAD, y, PANEL_W - PAD * 2, ROW));
				y += ROW;
				if (!module.settings.isEmpty() && EXPANDED.contains(module.key())) {
					int group = 0;
					for (Setting setting : module.settings) {
						group += setting.height();
					}
					boolean first = true;
					for (Setting setting : module.settings) {
						Slot slot = new Slot(panel, module, setting, panel.x + PAD, y, PANEL_W - PAD * 2, setting.height());
						slot.first = first;
						slot.groupHeight = group;
						first = false;
						slots.add(slot);
						y += setting.height();
					}
					y += 2;
				}
			}
		}
		return slots;
	}

	private Slot slotAt(List<Slot> slots, double mouseX, double mouseY) {
		Panel top = this.panelAt(mouseX, mouseY);
		if (top == null) {
			return null;
		}
		for (Slot slot : slots) {
			if (slot.panel == top && mouseX >= slot.x && mouseX < slot.x + slot.w && mouseY >= slot.y && mouseY < slot.y + slot.h) {
				return slot;
			}
		}
		return null;
	}

	private Panel panelAt(double mouseX, double mouseY) {
		for (int i = this.panels.size() - 1; i >= 0; i--) {
			Panel panel = this.panels.get(i);
			if (mouseX >= panel.x && mouseX < panel.x + PANEL_W && mouseY >= panel.y && mouseY < panel.y + panel.height()) {
				return panel;
			}
		}
		return null;
	}

	@Override
	protected boolean clicked(MouseButtonEvent event, boolean doubled) {
		double mouseX = event.x();
		double mouseY = event.y();
		int button = event.button();
		if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
			int y = this.dockY();
			for (DockButton dock : this.dockButtons()) {
				if (mouseX >= dock.x && mouseX < dock.x + dock.w && mouseY >= y + 3 && mouseY < y + DOCK_H - 3) {
					dock.run.run();
					return true;
				}
			}
		}
		Panel panel = this.panelAt(mouseX, mouseY);
		if (panel == null) {
			if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT && Widgets.clickMusic(mouseX, mouseY, this.width, this.height)) {
				return true;
			}
			return super.clicked(event, doubled);
		}
		this.panels.remove(panel);
		this.panels.add(panel);

		if (mouseY < panel.y + HEADER) {
			if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
				this.dragging = panel;
				this.grabX = (int) mouseX - panel.x;
				this.grabY = (int) mouseY - panel.y;
				this.pressX = mouseX;
				this.pressY = mouseY;
				this.moved = false;
			} else if (button == GLFW.GLFW_MOUSE_BUTTON_RIGHT) {
				panel.collapsed = !panel.collapsed;
				this.remember(panel);
			}
			return true;
		}

		Slot slot = this.slotAt(this.layout(), mouseX, mouseY);
		if (slot == null) {
			return true;
		}
		Module module = slot.module;
		if (slot.setting == null) {
			boolean hasSettings = !module.settings.isEmpty();
			boolean onDots = mouseX >= slot.x + slot.w - 14;
			if (button == GLFW.GLFW_MOUSE_BUTTON_RIGHT || (button == GLFW.GLFW_MOUSE_BUTTON_LEFT && hasSettings && onDots)) {
				if (hasSettings && !EXPANDED.remove(module.key())) {
					EXPANDED.add(module.key());
				}
				return true;
			}
			if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
				if (module.on == null) {
					module.action.run();
				} else {
					module.set.accept(!module.on.getAsBoolean());
				}
			}
			return true;
		}
		if (button != GLFW.GLFW_MOUSE_BUTTON_LEFT) {
			return true;
		}
		Setting setting = slot.setting;
		switch (setting.kind) {
			case TOGGLE -> setting.setBool.accept(!setting.bool.getAsBoolean());
			case ACTION -> setting.run.run();
			case COLORS -> {
				int[] swatches = ClientScreen.SWATCHES;
				int labelW = setting.labelWidth();
				int step = (slot.w - 12 - labelW) / (swatches.length + 1);
				int index = (int) Math.floor((mouseX - slot.x - 6 - labelW) / step);
				if (index >= 0 && index < swatches.length) {
					setting.setColor.accept(swatches[index]);
				} else if (index == swatches.length) {
					this.minecraft.setScreen(new ColorPickerScreen(this, setting.name.equals("Color") ? slot.module.name() : setting.name, setting.color, setting.setColor));
				}
			}
			case SLIDER -> {
				this.slider = slot;
				this.dragSlider(mouseX);
			}
		}
		return true;
	}

	private void dragSlider(double mouseX) {
		Slot slot = this.slider;
		int trackX = slot.x + 8;
		int trackW = slot.w - 16;
		slot.setting.setValue.accept(Mth.clamp((mouseX - trackX) / trackW, 0.0, 1.0));
	}

	@Override
	protected boolean dragged(MouseButtonEvent event, double deltaX, double deltaY) {
		if (this.dragging != null) {
			if (Math.abs(event.x() - this.pressX) > 2 || Math.abs(event.y() - this.pressY) > 2) {
				this.moved = true;
			}
			if (this.moved) {
				this.dragging.x = (int) event.x() - this.grabX;
				this.dragging.y = (int) event.y() - this.grabY;
			}
			return true;
		}
		if (this.slider != null) {
			this.slider.x = this.slider.panel.x + PAD;
			this.dragSlider(event.x());
			return true;
		}
		return super.dragged(event, deltaX, deltaY);
	}

	@Override
	protected boolean released(MouseButtonEvent event) {
		ClientScreen.commitUiSize();
		if (this.dragging != null) {
			if (!this.moved && this.pressX >= this.dragging.x + PANEL_W - 20) {
				this.dragging.collapsed = !this.dragging.collapsed;
			}
			this.layout();
			this.remember(this.dragging);
			this.dragging = null;
			return true;
		}
		this.slider = null;
		return super.released(event);
	}

	@Override
	protected boolean scrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		Panel panel = this.panelAt(mouseX, mouseY);
		if (panel == null || panel.collapsed) {
			return super.scrolled(mouseX, mouseY, scrollX, scrollY);
		}
		// only a panel that does not fit on screen scrolls; it moves just far enough to show its top or bottom
		int h = panel.height();
		int y = panel.y + (int) Math.round(scrollY * 15);
		panel.y = Mth.clamp(y, Math.min(panel.y, this.height - h - 2), Math.max(panel.y, 2));
		this.remember(panel);
		return true;
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (event.key() == GLFW.GLFW_KEY_ESCAPE) {
			this.onClose();
			return true;
		}
		return super.keyPressed(event);
	}

	@Override
	public void onClose() {
		this.minecraft.setScreen(this.parent);
	}

	@Override
	public void removed() {
		ClientConfig.save();
		ModConfig.save();
		super.removed();
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	public Screen parent() {
		return this.parent;
	}

	private static Module module(String name, String description, BooleanSupplier on, Consumer<Boolean> set, Setting... settings) {
		return new Module(name, description, on, set, null, List.of(settings));
	}

	private static Module group(String name, String description, Setting... settings) {
		return new Module(name, description, null, null, () -> {
			if (!EXPANDED.remove(name)) {
				EXPANDED.add(name);
			}
		}, List.of(settings));
	}

	private static Module action(String name, String description, Runnable run) {
		return new Module(name, description, null, null, run, List.of());
	}

	private static HighlightStyle.Shape markerShape() {
		List<String> ids = ModConfig.highlightIds();
		return ids.isEmpty() ? HighlightStyle.Shape.GLASS : ModConfig.style(ids.get(0)).shape();
	}

	private static void setMarkerShape(HighlightStyle.Shape shape) {
		for (String id : ModConfig.highlightIds()) {
			ModConfig.style(id).setShape(shape);
		}
		ModConfig.save();
	}

	private static double markerOpacity() {
		List<String> ids = ModConfig.highlightIds();
		return ids.isEmpty() ? HighlightStyle.DEFAULT_OPACITY : ModConfig.style(ids.get(0)).opacity();
	}

	private static void setMarkerOpacity(float opacity) {
		for (String id : ModConfig.highlightIds()) {
			ModConfig.style(id).setOpacity(opacity);
		}
		ModConfig.save();
	}

	static float menuOpacity() {
		return Mth.clamp(ClientConfig.get().menuOpacity / 100.0F, 0.2F, 1.0F);
	}

	private static Setting toggle(String name, BooleanSupplier getter, Consumer<Boolean> setter) {
		Setting setting = new Setting(Kind.TOGGLE, name);
		setting.bool = getter;
		setting.setBool = setter;
		return setting;
	}

	private static Component percent(double ratio) {
		return Component.literal(Math.round(ratio * 100.0) + "%");
	}

	private static Setting cycle(String name, IntSupplier getter, IntConsumer setter, String... options) {
		Setting setting = new Setting(Kind.ACTION, name);
		setting.valueLabel = () -> options[Math.floorMod(getter.getAsInt(), options.length)];
		setting.run = () -> setter.accept(Math.floorMod(getter.getAsInt() + 1, options.length));
		return setting;
	}

	private static Setting setAction(String name, Runnable run) {
		Setting setting = new Setting(Kind.ACTION, name);
		setting.run = run;
		return setting;
	}

	private static Setting colors(IntSupplier getter, IntConsumer setter) {
		return colors("Color", getter, setter);
	}

	private static Setting colors(String name, IntSupplier getter, IntConsumer setter) {
		Setting setting = new Setting(Kind.COLORS, name);
		setting.color = getter;
		setting.setColor = setter;
		return setting;
	}

	private static Setting slider(String name, DoubleSupplier getter, DoubleConsumer setter, DoubleFunction<Component> label) {
		Setting setting = new Setting(Kind.SLIDER, name);
		setting.value = getter;
		setting.setValue = setter;
		setting.label = label;
		return setting;
	}

	private enum Kind {
		TOGGLE,
		ACTION,
		COLORS,
		SLIDER
	}

	private record Module(String name, String description, BooleanSupplier on, Consumer<Boolean> set, Runnable action, List<Setting> settings) {
		String key() {
			return this.name;
		}
	}

	private static final class Setting {
		final Kind kind;
		final String name;
		BooleanSupplier bool;
		Consumer<Boolean> setBool;
		Runnable run;
		Supplier<String> valueLabel;
		IntSupplier color;
		IntConsumer setColor;
		DoubleSupplier value;
		DoubleConsumer setValue;
		DoubleFunction<Component> label;

		Setting(Kind kind, String name) {
			this.kind = kind;
			this.name = name;
		}

		/** Room for the name in front of the swatches; the plain "Color" row has none. */
		int labelWidth() {
			return this.name.equals("Color") ? 0 : 44;
		}

		int height() {
			return switch (this.kind) {
				case SLIDER -> 19;
				case COLORS -> 14;
				default -> 13;
			};
		}
	}

	private static final class Panel {
		final String id;
		final String title;
		final List<Module> modules;
		int x;
		int y;
		boolean collapsed;
		boolean placed;

		Panel(String id, String title, List<Module> modules) {
			this.id = id;
			this.title = title;
			this.modules = modules;
		}

		/** Height with nothing expanded: what the default layout reserves, so it never reflows. */
		int baseHeight() {
			return HEADER + 2 + this.modules.size() * ROW + 4;
		}

		int height() {
			if (this.collapsed) {
				return HEADER;
			}
			int h = HEADER + 2;
			for (Module module : this.modules) {
				h += ROW;
				if (!module.settings.isEmpty() && EXPANDED.contains(module.key())) {
					for (Setting setting : module.settings) {
						h += setting.height();
					}
					h += 2;
				}
			}
			return h + PAD;
		}
	}

	private static final class Slot {
		final Panel panel;
		final Module module;
		final Setting setting;
		int x;
		final int y;
		final int w;
		final int h;
		boolean first;
		int groupHeight;

		Slot(Panel panel, Module module, Setting setting, int x, int y, int w, int h) {
			this.panel = panel;
			this.module = module;
			this.setting = setting;
			this.x = x;
			this.y = y;
			this.w = w;
			this.h = h;
		}
	}

	private static final class DockButton {
		final String label;
		final Runnable run;
		int x;
		int w;

		DockButton(String label, Runnable run) {
			this.label = label;
			this.run = run;
		}
	}
}
