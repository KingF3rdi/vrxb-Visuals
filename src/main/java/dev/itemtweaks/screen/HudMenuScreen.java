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
	// one grid for everything: panels 112 wide, 6 apart; rows 16 high; controls end 6 in from the row edge
	private static final int PANEL_W = 112;
	private static final int HEADER = 20;
	private static final int ROW = 16;
	private static final int PAD = 4;
	private static final int GAP = 6;
	private static final int INSET = 6;
	private static final int INDENT = 12;
	private static final int GROUP_GAP = 3;
	private static final int SNAP = 6;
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
			// opens with the same settings folded out as when you left, also after a restart
			EXPANDED.clear();
			EXPANDED.addAll(ClientConfig.get().menuExpanded);
		}
		this.build();
		this.placeDefaults();
	}

	private void build() {
		ClientConfig c = ClientConfig.get();
		this.panels.clear();
		this.panels.add(new Panel("hud", "HUD", List.of(
			group("Look", "The HUD shows while this is open, so you see every change. Opacity: how solid backgrounds are. Glass: shading strength.",
				cycle("Style", () -> c.hudStyle, c::setHudStyle, "Default", "Glassy", "Liquid glass"),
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
				cycle("Place", () -> c.lyricMode, v -> c.lyricMode = v, "Screen", "Pinned", "Sky", "Floor"),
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
			module("Target box", "A brighter box on whoever you last hit. Off, they keep the normal hitbox (turn off Hitboxes for none).",
				() -> c.targetBox, v -> c.targetBox = v,
				colors(() -> c.targetColor, v -> c.targetColor = v)),
			module("Hitboxes", "Glowing boxes on players you can see. Gold burst on a totem pop.", () -> c.hitboxes, v -> c.hitboxes = v,
				toggle("Mobs too", () -> c.mobsToo, v -> c.mobsToo = v),
				toggle("Eye line", () -> c.hitboxEyeLine, v -> c.hitboxEyeLine = v),
				toggle("Look line", () -> c.hitboxLookLine, v -> c.hitboxLookLine = v),
				toggle("Damage flash", () -> c.hitboxHurtFlash, v -> c.hitboxHurtFlash = v),
				slider("Max players", () -> (c.glowLimit - 1) / 31.0, v -> c.glowLimit = 1 + (int) Math.round(v * 31), ratio -> Component.literal(Integer.toString(1 + (int) Math.round(ratio * 31)))),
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
				toggle("Pure color", () -> c.pureGlow, v -> c.pureGlow = v),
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
					v -> Component.literal(Math.round((0.4 + v * 1.6) * 100) + "%")),
				toggle("Pop effect", () -> c.crystalFx, v -> c.crystalFx = v))
		)));
		this.panels.add(new Panel("cosmetics", "Cosmetics", List.of(
			action("Wardrobe", "Try cosmetics and effects on a model you can spin.",
				() -> this.minecraft.setScreen(new PreviewScreen(this))),
			module("Beanie", "A knitted beanie with a pom-pom. Only you can see cosmetics.", () -> c.hat, v -> c.hat = v,
				colors(() -> c.hatColor, v -> c.hatColor = v)),
			module("Scarf", "A chunky knit scarf with fringed ends that swing as you walk.", () -> c.scarf, v -> c.scarf = v,
				colors(() -> c.scarfColor, v -> c.scarfColor = v)),
			module("Cape", "A cloth cape with a checkered gold trim that swings as you move.", () -> c.cape, v -> c.cape = v,
				colors(() -> c.capeColor, v -> c.capeColor = v)),
			module("Wings", "Crystal shards with glowing cores, or bat wings. Hidden while you wear an elytra.", () -> c.wings, v -> c.wings = v,
				cycle("Style", () -> c.wingStyle, v -> c.wingStyle = v, "Crystal", "Bat", "Shadow"),
				colors(() -> c.wingsColor, v -> c.wingsColor = v)),
			module("Floating crystals", "Three crystals circle you, each with a glowing core.", () -> c.crystals, v -> c.crystals = v,
				colors(() -> c.crystalsColor, v -> c.crystalsColor = v)),
			module("Halo", "A floating ring above your head.", () -> c.halo, v -> c.halo = v,
				colors(() -> c.haloColor, v -> c.haloColor = v)),
			module("Trail", "Sparkles behind you while you move.", () -> c.trail, v -> c.trail = v)
		)));
		this.panels.add(new Panel("look", "Look", List.of(
			group("UI size", "Size of the HUD and menus. 100% looks like GUI scale 3, at any GUI scale.",
				slider("Size", ClientScreen::uiSizeValue, ClientScreen::setUiSize,
					v -> Component.literal(Math.round((Math.round((0.6 + v) * 20.0) / 20.0) * 100.0) + "%"))),
			group("Menu opacity", "How solid the menu panels are. Lower shows more of the game.",
				slider("Opacity", () -> (c.menuOpacity - 20) / 80.0, v -> c.menuOpacity = (int) Math.round(20 + v * 80),
					v -> Component.literal(Math.round(20 + v * 80) + "%")))
		)));
		this.panels.add(new Panel("items", "Items", List.of(
			action("No pull-out", "Choose items that skip the raise animation.",
				() -> this.minecraft.setScreen(new ItemPickerScreen(this, ItemPickerScreen.Mode.PULL_OUT))),
			action("Highlighter", "Choose items that get a colored marker in your inventory.",
				() -> this.minecraft.setScreen(new ItemPickerScreen(this, ItemPickerScreen.Mode.HIGHLIGHT))),
			group("Marker look", "Style and opacity of every highlighted item: solid, glow or glass.",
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
			module("Clean explosions", "Hides the explosion cloud and smoke puffs from crystals.", () -> c.cleanExplosions, v -> c.cleanExplosions = v),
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
				y += rowHeight + GAP;
				rowHeight = 0;
			}
			if (!panel.placed) {
				panel.x = x;
				panel.y = y;
				// pinned from now on: expanding or collapsing another panel never moves this one
				this.remember(panel);
			}
			x += PANEL_W + GAP;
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
		dev.itemtweaks.hud.HudRenderer.previewLook = EXPANDED.contains("Look");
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
		Ui.surface(graphics, x, y, PANEL_W, h, 6.0F, Ui.fade(Ui.withAlpha(0x101116, Math.round(255 * menuOpacity())), a));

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
		Component title = Ui.bold(panel.title);
		Ui.text(graphics, title, x + 10, y + 6, Ui.fade(Ui.TEXT, a));
		int chevronX = x + PANEL_W - 11;
		if (total > 0) {
			Component count = Ui.caption(on + "/" + total);
			int countX = chevronX - 8 - Ui.width(count);
			if (countX >= x + 10 + Ui.width(title) + 6) {
				Ui.text(graphics, count, countX, y + 7, Ui.fade(SUBTLE, a));
			}
		}
		Ui.chevron(graphics, chevronX, y + 10, !panel.collapsed, Ui.fade(SUBTLE, a));
		if (panel.collapsed) {
			return;
		}
		Ui.round(graphics, x + 8, y + HEADER - 1, PANEL_W - 16, 1, 0.0F, Ui.fade(0x14FFFFFF, a));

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

	private static final int SUBTLE = 0xFF8E93A0;
	private static final int LABEL = 0xFFB9BEC9;

	private void renderModule(GuiGraphics graphics, Slot slot, int y, boolean hot, float a, int accent) {
		Module module = slot.module;
		int x = slot.x;
		int w = slot.w;
		boolean toggle = module.on != null;
		boolean enabled = toggle && module.on.getAsBoolean();
		boolean open = !module.settings.isEmpty() && EXPANDED.contains(module.key());
		if (hot || open) {
			Ui.round(graphics, x, y, w, ROW, 4.0F, Ui.fade(hot ? 0x14FFFFFF : 0x0AFFFFFF, a));
		}
		Ui.text(graphics, Ui.medium(module.name), x + INSET, y + 4, Ui.fade(!toggle || enabled ? Ui.TEXT : SUBTLE, a));
		int right = x + w - INSET;
		if (toggle) {
			Ui.toggle(graphics, right - 12, y + 4, enabled, accent, a);
			right -= 18;
		}
		if (!module.settings.isEmpty() || !toggle) {
			boolean down = open;
			Ui.chevron(graphics, right - 2, y + 8, down, Ui.fade(open || (hot && !toggle) ? accent : SUBTLE, a));
		}
	}

	private void renderSetting(GuiGraphics graphics, Slot slot, int y, boolean hot, float a, int accent) {
		Setting setting = slot.setting;
		int x = slot.x;
		int w = slot.w;
		int left = x + INDENT;
		int right = x + w - INSET;
		if (slot.first) {
			Ui.round(graphics, x + INSET, y + 1, 1, slot.groupHeight - 2, 0.0F, Ui.fade(Ui.withAlpha(accent, 0x60), a));
		}
		int label = Ui.fade(hot ? Ui.TEXT : LABEL, a);
		switch (setting.kind) {
			case TOGGLE -> {
				Ui.text(graphics, Ui.fit(Ui::caption, setting.name, right - 16 - left), left, y + 4, label);
				Ui.toggle(graphics, right - 12, y + 4, setting.bool.getAsBoolean(), accent, a);
			}
			case ACTION -> {
				if (setting.valueLabel == null) {
					Ui.text(graphics, Ui.fit(Ui::caption, setting.name, right - 8 - left), left, y + 4, Ui.fade(hot ? accent : LABEL, a));
					Ui.chevron(graphics, right - 2, y + 7.5F, false, Ui.fade(hot ? accent : SUBTLE, a));
				} else {
					Component value = Ui.caption(setting.valueLabel.get());
					int valueW = Ui.width(value);
					Ui.text(graphics, Ui.fit(Ui::caption, setting.name, right - valueW - 6 - left), left, y + 4, label);
					Ui.text(graphics, value, right - valueW, y + 4, Ui.fade(hot ? accent : Ui.TEXT, a));
				}
			}
			case COLORS -> {
				Ui.text(graphics, Ui.caption(setting.name), left, y + 3, label);
				int current = setting.color.getAsInt() & 0xFFFFFF;
				int[] swatches = ClientScreen.SWATCHES;
				float step = (right - left) / (float) (swatches.length + 1);
				int sy = y + 13;
				for (int i = 0; i <= swatches.length; i++) {
					int cx = Math.round(left + i * step + (step - 7) / 2.0F);
					boolean custom = i == swatches.length;
					boolean isCustomColor = java.util.Arrays.stream(swatches).noneMatch(sw -> sw == current);
					if (custom && !isCustomColor) {
						// the last slot opens the full color picker
						Ui.outlineRound(graphics, cx, sy, 7, 7, 3.5F, Ui.fade(0x80FFFFFF, a));
						Ui.round(graphics, cx + 3, sy + 2, 1, 3, 0.0F, Ui.fade(0xC0FFFFFF, a));
						Ui.round(graphics, cx + 2, sy + 3, 3, 1, 0.0F, Ui.fade(0xC0FFFFFF, a));
						continue;
					}
					int color = custom ? current : swatches[i];
					if (color == current) {
						Ui.outlineRound(graphics, cx - 2, sy - 2, 11, 11, 5.5F, Ui.fade(0xFFFFFFFF, a));
					}
					Ui.round(graphics, cx, sy, 7, 7, 3.5F, Ui.fade(0xFF000000 | color, a));
				}
			}
			case SLIDER -> {
				double value = setting.value.getAsDouble();
				Component valueText = Ui.caption(setting.label.apply(value).getString());
				int valueW = Ui.width(valueText);
				Ui.text(graphics, Ui.fit(Ui::caption, setting.name, right - valueW - 6 - left), left, y + 3, label);
				Ui.text(graphics, valueText, right - valueW, y + 3, Ui.fade(Ui.TEXT, a));
				int trackW = right - left;
				float ratio = (float) Mth.clamp(value, 0.0, 1.0);
				Ui.round(graphics, left, y + 15, trackW, 2, 1.0F, Ui.fade(0x2EFFFFFF, a));
				Ui.round(graphics, left, y + 15, Math.round(trackW * ratio), 2, 1.0F, Ui.fade(accent, a));
				Ui.dot(graphics, left + trackW * ratio, y + 16, hot ? 3.5F : 3.0F, Ui.fade(0xFFF5F6FA, a));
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
					y += GROUP_GAP;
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
			// the chevron sits left of the switch; give it a 12-wide target
			int chevronX = slot.x + slot.w - INSET - 20;
			boolean onChevron = module.on != null && mouseX >= chevronX - 6 && mouseX < chevronX + 6;
			if (button == GLFW.GLFW_MOUSE_BUTTON_RIGHT || (button == GLFW.GLFW_MOUSE_BUTTON_LEFT && hasSettings && onChevron)) {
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
		Setting setting = slot.setting;
		if (button != GLFW.GLFW_MOUSE_BUTTON_LEFT) {
			if (button == GLFW.GLFW_MOUSE_BUTTON_RIGHT && setting.back != null) {
				setting.back.run();
			}
			return true;
		}
		switch (setting.kind) {
			case TOGGLE -> setting.setBool.accept(!setting.bool.getAsBoolean());
			case ACTION -> setting.run.run();
			case COLORS -> {
				// same cells as renderSetting: the swatch row under the label, from the indent to the inset
				int[] swatches = ClientScreen.SWATCHES;
				int left = slot.x + INDENT;
				float step = (slot.w - INDENT - INSET) / (float) (swatches.length + 1);
				int index = (int) Math.floor((mouseX - left) / step);
				if (mouseY < slot.y + 10) {
					return true;
				}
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
		int trackX = slot.x + INDENT;
		int trackW = slot.w - INDENT - INSET;
		slot.setting.setValue.accept(Mth.clamp((mouseX - trackX) / trackW, 0.0, 1.0));
	}

	@Override
	protected boolean dragged(MouseButtonEvent event, double deltaX, double deltaY) {
		if (this.dragging != null) {
			if (Math.abs(event.x() - this.pressX) > 2 || Math.abs(event.y() - this.pressY) > 2) {
				this.moved = true;
			}
			if (this.moved) {
				this.snap(this.dragging, (int) event.x() - this.grabX, (int) event.y() - this.grabY);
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

	/** Moves a dragged panel, snapping to the screen margin and to other panels' edges on the GAP grid. */
	private void snap(Panel panel, int x, int y) {
		int bestX = SNAP;
		int bestY = SNAP;
		int snappedX = x;
		int snappedY = y;
		List<int[]> xs = new ArrayList<>();
		List<int[]> ys = new ArrayList<>();
		xs.add(new int[] {8});
		xs.add(new int[] {this.width - 8 - PANEL_W});
		ys.add(new int[] {8});
		for (Panel other : this.panels) {
			if (other == panel) {
				continue;
			}
			xs.add(new int[] {other.x, other.x + PANEL_W + GAP, other.x - PANEL_W - GAP});
			ys.add(new int[] {other.y, other.y + other.height() + GAP});
		}
		for (int[] options : xs) {
			for (int option : options) {
				if (Math.abs(option - x) < bestX) {
					bestX = Math.abs(option - x);
					snappedX = option;
				}
			}
		}
		for (int[] options : ys) {
			for (int option : options) {
				if (Math.abs(option - y) < bestY) {
					bestY = Math.abs(option - y);
					snappedY = option;
				}
			}
		}
		panel.x = snappedX;
		panel.y = snappedY;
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
		dev.itemtweaks.hud.HudRenderer.previewLook = false;
		ClientConfig.get().menuExpanded = new ArrayList<>(EXPANDED);
		ClientConfig.save();
		ModConfig.save();
		super.removed();
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	/** For the screenshot harness: opens these modules' settings. */
	public static void expand(String... names) {
		ClientConfig.get().menuExpanded = new ArrayList<>(List.of(names));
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
		// solid while the HUD is shown behind the menu for the look preview, so it does not show through the panels
		if (dev.itemtweaks.hud.HudRenderer.previewLook) {
			return 1.0F;
		}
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
		setting.back = () -> setter.accept(Math.floorMod(getter.getAsInt() - 1, options.length));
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
		Runnable back;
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

		int height() {
			return switch (this.kind) {
				case SLIDER -> 22;
				case COLORS -> 23;
				default -> 14;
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
					h += GROUP_GAP;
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
