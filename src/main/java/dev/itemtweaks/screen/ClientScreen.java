package dev.itemtweaks.screen;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.DoubleFunction;
import java.util.function.DoubleSupplier;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;
import java.util.function.Supplier;

import org.lwjgl.glfw.GLFW;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

import dev.itemtweaks.client.ui.Ui;
import dev.itemtweaks.config.ClientConfig;
import dev.itemtweaks.config.ModConfig;
import dev.itemtweaks.hud.HudEditorScreen;
import dev.itemtweaks.music.MediaControl;

/** The client menu: every visual module, grouped by category, with switches, colors, and sliders. */
public final class ClientScreen extends ZoomScreen {
	static final int[] SWATCHES = {0x6BE4FF, 0x7CF29A, 0xFFD45A, 0xFF8A3D, 0xE0343F, 0xFF6AD5, 0xB388FF, 0xF5F6FA};
	private static final int SIDEBAR = 104;
	private final Screen parent;
	private Category category;
	private final List<Row> rows = new ArrayList<>();
	private int scroll;
	private Row draggingSlider;

	public ClientScreen(Screen parent) {
		super(Component.literal(ClientConfig.NAME));
		this.parent = parent;
		// opens where you left it, also after a restart
		ClientConfig c = ClientConfig.get();
		this.category = java.util.Arrays.stream(Category.values()).filter(value -> value.name().equals(c.menuCategory)).findFirst().orElse(Category.HUD);
		this.scroll = Math.max(0, c.menuScroll);
	}

	@Override
	protected void init() {
		this.applyZoom();
		this.buildRows();
		this.scroll = Mth.clamp(this.scroll, 0, Math.max(0, this.contentHeight() - this.content().h));
	}

	private void setCategory(Category category) {
		this.category = category;
		this.scroll = 0;
		this.buildRows();
	}

	private void buildRows() {
		ClientConfig c = ClientConfig.get();
		this.rows.clear();
		switch (this.category) {
			case HUD -> {
				this.rows.add(cycle("Look", "Default is solid. Glassy and Liquid add glass shading. Opacity sets how solid the backgrounds are.", () -> c.hudStyle, c::setHudStyle,
					"Default", "Glassy", "Liquid glass"));
				this.rows.add(slider("Glass", () -> c.glassAmount, v -> c.glassAmount = (float) v, ClientScreen::percent));
				this.rows.add(slider("Opacity", () -> c.hudOpacity, v -> c.hudOpacity = (float) v, ClientScreen::percent));
				this.rows.add(slider("Roundness", () -> c.hudRoundness, v -> c.hudRoundness = (float) v, ClientScreen::percent));
				this.rows.add(toggle("FPS", "Frames per second in a pill.", () -> c.fps, v -> c.fps = v));
				this.rows.add(toggle("Ping & TPS", "Your latency and the server's ticks per second.", () -> c.ping, v -> c.ping = v));
				this.rows.add(toggle("Clock & session", "Local time and how long you have been on.", () -> c.clock, v -> c.clock = v));
				this.rows.add(toggle("24-hour clock", "Off shows 12-hour time with AM and PM.", () -> c.clock24h, v -> c.clock24h = v));
				this.rows.add(toggle("Totem counter", "Totems left in your whole inventory.", () -> c.totems, v -> c.totems = v));
				this.rows.add(toggle("Keystrokes", "WASD, mouse buttons with CPS, and space.", () -> c.keystrokes, v -> c.keystrokes = v));
				this.rows.add(toggle("CPS", "Left and right clicks per second.", () -> c.cps, v -> c.cps = v));
				this.rows.add(toggle("Coordinates", "Your block position and the way you face.", () -> c.coords, v -> c.coords = v));
				this.rows.add(toggle("Potion effects", "Active effects with time left.", () -> c.potions, v -> c.potions = v));
				this.rows.add(toggle("Cooldowns", "Pearl, wind charge, shield and chorus fruit.", () -> c.cooldowns, v -> c.cooldowns = v));
				this.rows.add(toggle("Totem pulse", "The counter pops when a totem is used.", () -> c.totemPulse, v -> c.totemPulse = v));
				this.rows.add(toggle("Hide totems at zero", "Hides the counter when you have none left.", () -> c.totemHideZero, v -> c.totemHideZero = v));
				this.rows.add(slider("Totem warning", () -> c.totemWarnAt / 8.0, v -> c.totemWarnAt = (int) Math.round(v * 8), ratio -> Component.literal(Integer.toString((int) Math.round(ratio * 8)))));
				this.rows.add(toggle("Armor HUD", "Worn armor with durability.", ModConfig::armorHud, ModConfig::setArmorHud));
				this.rows.add(cycle("Armor layout", "List stacks the pieces. Hotbar lines them up.", () -> ModConfig.armorLayout().ordinal(), v -> {
					ModConfig.setArmorLayout(dev.itemtweaks.config.ArmorHudOptions.Layout.values()[v]);
					ModConfig.save();
				}, "List", "Hotbar"));
				this.rows.add(cycle("Armor durability", "How the remaining durability is written.", () -> ModConfig.armorReadout().ordinal(), v -> {
					ModConfig.setArmorReadout(dev.itemtweaks.config.ArmorHudOptions.Readout.values()[v]);
					ModConfig.save();
				}, "Number", "Bar", "Percent"));
				this.rows.add(toggle("Armor warning", "Low durability blinks.", () -> c.armorWarn, v -> c.armorWarn = v));
				this.rows.add(toggle("Animations", "Slides, fades, and pulses on the HUD and the target box.", () -> c.animations, v -> c.animations = v));
				this.rows.add(toggle("Menu motion", "The menu panels rise in when it opens.", () -> c.menuAnimations, v -> c.menuAnimations = v));
				this.rows.add(slider("Animation speed", () -> c.animationSpeed, v -> c.animationSpeed = (float) v, ClientScreen::percent));
				this.rows.add(action("Edit HUD layout", "Drag every widget where you want it.", () -> this.minecraft.setScreen(new HudEditorScreen(this))));
			}
			case MUSIC -> {
				this.rows.add(toggle("Now playing", "Shows the song from Spotify or any media app.", () -> c.music, v -> c.music = v));
				this.rows.add(toggle("Idle card", "Shows \"Spotify not open\" when nothing plays.", () -> c.musicIdleCard, v -> c.musicIdleCard = v));
				this.rows.add(toggle("Lyric line", "The current lyric under the card.", () -> c.lyricLine, v -> c.lyricLine = v));
				this.rows.add(toggle("Floating lyrics", "Each line pops up on screen as it is sung.", () -> c.floatingLyrics, v -> c.floatingLyrics = v));
				this.rows.add(cycle("Lyric place", "On screen, pinned where the line started, on the sky, or flat on the floor. Sky and floor stay put when you turn.", () -> c.lyricMode, v -> c.lyricMode = v, "Screen", "Pinned", "Sky", "Floor"));
				this.rows.add(cycle("Lyric font", "Clean is Inter. Bold is Poppins. Pixel is Minecraft.", () -> c.lyricFont, v -> c.lyricFont = v, "Clean", "Bold", "Pixel"));
				this.rows.add(cycle("Lyric words", "How the line fills in.", () -> c.lyricStyle, v -> c.lyricStyle = v, "Sweep", "Word by word", "Words appear"));
				this.rows.add(colors("Lyric color", () -> c.accent, v -> c.accent = v));
				this.rows.add(action("Play / pause", "Also on the card in chat, or bind a key in Controls.", () -> MediaControl.send(MediaControl.Action.PLAY_PAUSE)));
				this.rows.add(action("Next song", "Skips to the next song.", () -> MediaControl.send(MediaControl.Action.NEXT)));
				this.rows.add(action("Previous song", "Goes back a song.", () -> MediaControl.send(MediaControl.Action.PREVIOUS)));
				this.rows.add(note("Synced lyrics come from LRCLIB. On Linux, install playerctl."));
			}
			case NAMETAGS -> {
				this.rows.add(toggle("Custom nametags", "Rounded tags that replace player names.", () -> c.nametags, v -> c.nametags = v));
				this.rows.add(toggle("Totem pops", "The -N from TotemCounter, in that mod's colors.", () -> c.nametagPops, v -> c.nametagPops = v));
				this.rows.add(toggle("Pops on my tag", "Your own count, on your tag in third person.", () -> c.nametagOwnPops, v -> c.nametagOwnPops = v));
				this.rows.add(toggle("Below-name text", "The server's score line under the tag.", () -> c.nametagBelowName, v -> c.nametagBelowName = v));
				this.rows.add(toggle("Own nametag", "See your own tag in third person.", () -> c.nametagOwn, v -> c.nametagOwn = v));
				this.rows.add(toggle("V badge", "Cyan V next to names that run vrxb Visuals.", () -> c.nametagBadge, v -> c.nametagBadge = v));
			}
			case COMBAT -> {
				this.rows.add(toggle("Target box", "A brighter box on whoever you last hit. Off, they keep the normal hitbox.", () -> c.targetBox, v -> c.targetBox = v));
				this.rows.add(colors("Box color", () -> c.targetColor, v -> c.targetColor = v));
				this.rows.add(toggle("Hitboxes", "Glowing boxes on players you can see. Gold burst on a totem pop.", () -> c.hitboxes, v -> c.hitboxes = v));
				this.rows.add(toggle("Eye line", "Red line at eye height, like F3+B.", () -> c.hitboxEyeLine, v -> c.hitboxEyeLine = v));
				this.rows.add(toggle("Look line", "Blue line where they are looking, like F3+B.", () -> c.hitboxLookLine, v -> c.hitboxLookLine = v));
				this.rows.add(toggle("Damage flash", "A light red tint on the box when they take damage.", () -> c.hitboxHurtFlash, v -> c.hitboxHurtFlash = v));
				this.rows.add(slider("Max players", () -> (c.glowLimit - 1) / 31.0, v -> c.glowLimit = 1 + (int) Math.round(v * 31), ratio -> Component.literal(Integer.toString(1 + (int) Math.round(ratio * 31)))));
		this.rows.add(slider("Hitbox thickness", () -> c.hitboxThickness, v -> c.hitboxThickness = (float) v, ClientScreen::percent));
				this.rows.add(slider("Hitbox glow", () -> c.hitboxGlow, v -> c.hitboxGlow = (float) v, ClientScreen::percent));
				this.rows.add(slider("Hitbox line opacity", () -> c.hitboxOpacity, v -> c.hitboxOpacity = (float) v, ClientScreen::percent));
				this.rows.add(slider("Hitbox fill", () -> c.hitboxFill / 0.4, v -> c.hitboxFill = (float) (v * 0.4), ClientScreen::percent));
				this.rows.add(cycle("Hitbox shape", "The whole box or only its corners.", () -> c.hitboxStyle, v -> c.hitboxStyle = v, "Full box", "Corners"));
				this.rows.add(cycle("Hitbox colors", "Your color, a gradient to the second color, or rainbow.", () -> c.hitboxMode, v -> c.hitboxMode = v, "Own color", "Gradient", "Rainbow"));
				this.rows.add(colors("Hitbox second color", () -> c.hitboxSecondary, v -> c.hitboxSecondary = v));
				this.rows.add(colors("Hitbox color", () -> c.hitboxColor, v -> c.hitboxColor = v));
				this.rows.add(toggle("Outlines", "A colored outline around players you can see.", () -> c.outlines, v -> c.outlines = v));
				this.rows.add(toggle("Outline glow", "A soft halo around the outline.", () -> c.outlineGlow, v -> c.outlineGlow = v));
				this.rows.add(slider("Outline thickness", () -> c.outlineThickness, v -> c.outlineThickness = (float) v, ClientScreen::percent));
				this.rows.add(cycle("Glow preset", "A starting point; every slider below still works.", () -> c.glowPreset, ClientScreen::glowPreset, GLOW_PRESETS));
				this.rows.add(toggle("Pure color", "Outline and hitbox lines in one solid color with a glow of the same color, no white highlights.", () -> c.pureGlow, v -> c.pureGlow = v));
				this.rows.add(slider("Outline glow amount", () -> c.outlineGlowAmount, v -> c.outlineGlowAmount = (float) v, ClientScreen::percent));
				this.rows.add(slider("Glow radius", () -> c.glowRadius, v -> c.glowRadius = (float) v, ClientScreen::percent));
				this.rows.add(slider("Outer glow", () -> c.glowOuter, v -> c.glowOuter = (float) v, ClientScreen::percent));
				this.rows.add(slider("Inner glow", () -> c.glowInner, v -> c.glowInner = (float) v, ClientScreen::percent));
				this.rows.add(slider("Outline opacity", () -> c.outlineOpacity, v -> c.outlineOpacity = (float) v, ClientScreen::percent));
				this.rows.add(cycle("Glow quality", "Higher is smoother and costs a little more.", () -> c.glowQuality, v -> c.glowQuality = v, "Low", "Medium", "High"));
				this.rows.add(cycle("Glow colors", "Your outline color, a gradient to the second color, or rainbow.", () -> c.glowMode, v -> c.glowMode = v, "Own color", "Gradient", "Rainbow"));
				this.rows.add(slider("Glow color speed", () -> c.glowSpeed, v -> c.glowSpeed = (float) v, ClientScreen::percent));
				this.rows.add(colors("Glow second color", () -> c.glowSecondary, v -> c.glowSecondary = v));
				this.rows.add(toggle("Mobs too", "Hitboxes and outlines on mobs you can see, not just players.", () -> c.mobsToo, v -> c.mobsToo = v));
				this.rows.add(toggle("Outline health colors", "Green to red as their health drops.", () -> c.outlineHealth, v -> c.outlineHealth = v));
				this.rows.add(colors("Outline color", () -> c.outlineColor, v -> c.outlineColor = v));
				this.rows.add(toggle("Hit marker", "Ticks spring out from the crosshair when you land a hit.", () -> c.hitMarker, v -> c.hitMarker = v));
				this.rows.add(toggle("Damage numbers", "Damage floats up off whoever gets hurt.", () -> c.damageNumbers, v -> c.damageNumbers = v));
				this.rows.add(toggle("Shield status", "Green when ready, blue while blocking, red when disabled.", () -> c.shieldStatus, v -> c.shieldStatus = v));
				this.rows.add(colors("Shield ready", () -> c.shieldReady, v -> c.shieldReady = v));
				this.rows.add(colors("Shield blocking", () -> c.shieldBlocking, v -> c.shieldBlocking = v));
				this.rows.add(colors("Shield disabled", () -> c.shieldDisabled, v -> c.shieldDisabled = v));
				this.rows.add(slider("Shield opacity", () -> c.shieldOpacity, v -> c.shieldOpacity = (float) v, ClientScreen::percent));
				this.rows.add(toggle("Shield glow", "The shield shines in its status color.", () -> c.shieldGlow, v -> c.shieldGlow = v));
				this.rows.add(toggle("Only my shield", "Other players' shields stay plain.", () -> c.shieldOnlyMine, v -> c.shieldOnlyMine = v));
				this.rows.add(cycle("Shield break sound", "Replaces the vanilla break.", () -> c.shieldSound, v -> c.shieldSound = v, dev.itemtweaks.visual.Cue.SHIELDS));
				this.rows.add(cycle("Hit effect", "The burst when you land a hit.", () -> c.hitEffect, v -> c.hitEffect = v, dev.itemtweaks.visual.Fx.HITS));
				this.rows.add(cycle("Kill effect", "What happens where they die.", () -> c.killEffect, v -> c.killEffect = v, dev.itemtweaks.visual.Fx.KILLS));
				this.rows.add(cycle("Mace effect", "The burst on a mace smash.", () -> c.maceEffect, v -> c.maceEffect = v, dev.itemtweaks.visual.Fx.MACES));
				this.rows.add(colors("Effect color", () -> c.effectColor, v -> c.effectColor = v));
				this.rows.add(action("Preview effects", "Plays the effects on your skin.", () -> this.minecraft.setScreen(new PreviewScreen(this))));
				this.rows.add(toggle("Crystal glow", "A glowing outline and a soft light around the core.", () -> c.crystalGlow, v -> c.crystalGlow = v));
				this.rows.add(colors("Crystal color", () -> c.crystalColor, v -> c.crystalColor = v));
				this.rows.add(toggle("Crystal effects", "A white ring of light with rays when a crystal pops.", () -> c.crystalFx, v -> c.crystalFx = v));
				this.rows.add(toggle("No hurt camera", "The view stays still when you take damage.", () -> c.noHurtCam, v -> c.noHurtCam = v));
				this.rows.add(toggle("Low fire", "Fire sits lower so you can see.", () -> c.lowFire, v -> c.lowFire = v));
				this.rows.add(toggle("Low shield", "Your shield sits lower while you block.", () -> c.lowShield, v -> c.lowShield = v));
				this.rows.add(toggle("Clean explosions", "Hides the explosion cloud and smoke puffs from crystals.", () -> c.cleanExplosions, v -> c.cleanExplosions = v));
			}
			case COSMETICS -> {
				this.rows.add(note("Cosmetics are client-side. Press F5 to see them; only you can."));
				this.rows.add(action("Wardrobe", "Try cosmetics and effects on a model you can spin.", () -> this.minecraft.setScreen(new PreviewScreen(this))));
				this.rows.add(toggle("Beanie", "A knitted beanie with a pom-pom.", () -> c.hat, v -> c.hat = v));
				this.rows.add(colors("Beanie color", () -> c.hatColor, v -> c.hatColor = v));
				this.rows.add(toggle("Scarf", "A chunky knit scarf with fringed ends.", () -> c.scarf, v -> c.scarf = v));
				this.rows.add(colors("Scarf color", () -> c.scarfColor, v -> c.scarfColor = v));
				this.rows.add(toggle("Cape", "A cloth cape with a checkered gold trim that swings as you move.", () -> c.cape, v -> c.cape = v));
				this.rows.add(colors("Cape color", () -> c.capeColor, v -> c.capeColor = v));
				this.rows.add(toggle("Wings", "Crystal shards with glowing cores, or bat wings. Hidden while you wear an elytra.", () -> c.wings, v -> c.wings = v));
				this.rows.add(cycle("Wing style", "Crystal, bat, or black plates with red neon lines.", () -> c.wingStyle, v -> c.wingStyle = v, "Crystal", "Bat", "Shadow"));
				this.rows.add(colors("Wing color", () -> c.wingsColor, v -> c.wingsColor = v));
				this.rows.add(toggle("Halo", "A floating ring above your head.", () -> c.halo, v -> c.halo = v));
				this.rows.add(colors("Halo color", () -> c.haloColor, v -> c.haloColor = v));
				this.rows.add(toggle("Floating crystals", "Three crystals circle you, each with a glowing core.", () -> c.crystals, v -> c.crystals = v));
				this.rows.add(colors("Crystal color", () -> c.crystalsColor, v -> c.crystalsColor = v));
				this.rows.add(toggle("Trail", "Sparkles behind you while you move.", () -> c.trail, v -> c.trail = v));
			}
			case WORLD -> {
				this.rows.add(toggle("Time changer", "Your own time of day. The server is not changed.", () -> c.timeChanger, v -> c.timeChanger = v));
				this.rows.add(slider("Time", () -> c.time / 24000.0, v -> c.time = (int) Math.round(v * 23999), ClientScreen::timeLabel));
				this.rows.add(action("Sunset", "The pink sky from the clip.", () -> {
					c.timeChanger = true;
					c.time = 12600;
				}));
				this.rows.add(action("Noon", "Bright midday light.", () -> {
					c.timeChanger = true;
					c.time = 6000;
				}));
				this.rows.add(action("Night", "Stars and the moon.", () -> {
					c.timeChanger = true;
					c.time = 18000;
				}));
			}
			case ITEMS -> {
				this.rows.add(action("Highlighter", "Choose items that get a marker in your inventory.", () -> this.minecraft.setScreen(new ItemPickerScreen(this, ItemPickerScreen.Mode.HIGHLIGHT))));
				this.rows.add(action("No pull-out", "Choose items that skip the raise animation.", () -> this.minecraft.setScreen(new ItemPickerScreen(this, ItemPickerScreen.Mode.PULL_OUT))));
				this.rows.add(action("Drop protection", "Choose items that cannot be dropped.", () -> this.minecraft.setScreen(new ItemPickerScreen(this, ItemPickerScreen.Mode.DROP))));
				this.rows.add(toggle("Leave confirm", "Asks before you disconnect or save and quit.", ModConfig::leaveConfirm, ModConfig::setLeaveConfirm));
				this.rows.add(toggle("Mark dropped items", "Off by default. A mark on items on the ground.", () -> c.markDroppedItems, v -> c.markDroppedItems = v));
				this.rows.add(toggle("Pause skin", "Your skin stands on the pause screen.", () -> c.pauseSkin, v -> c.pauseSkin = v));
				this.rows.add(toggle("Chat stays clear", "HUD modules slide up so chat does not cover them.", () -> c.chatAvoid, v -> c.chatAvoid = v));
			}
			case LOOK -> {
				this.rows.add(slider("UI size", ClientScreen::uiSizeValue, ClientScreen::setUiSize, v -> Component.literal(Math.round((Math.round((0.6 + v) * 20.0) / 20.0) * 100.0) + "%")));
				this.rows.add(slider("Menu opacity", () -> (c.menuOpacity - 20) / 80.0, v -> c.menuOpacity = (int) Math.round(20 + v * 80), v -> Component.literal(Math.round(20 + v * 80) + "%")));
				this.rows.add(note("100% size looks like GUI scale 3, at any GUI scale."));
			}
		}
	}

	static Component percent(double ratio) {
		return Component.literal(Math.round(ratio * 100.0) + "%");
	}

	static Component timeLabel(double ratio) {
		int ticks = (int) Math.round(ratio * 23999);
		int hours = (ticks / 1000 + 6) % 24;
		int minutes = (int) ((ticks % 1000) * 60 / 1000.0);
		return Component.literal(String.format("%02d:%02d", hours, minutes));
	}

	@Override
	protected void renderBackgroundZoomed(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		if (this.minecraft.level == null) {
			this.renderPanorama(graphics, partialTick);
		}
		graphics.fill(0, 0, this.width, this.height, Ui.withAlpha(0x060810, Math.round(0x60 * HudMenuScreen.menuOpacity())));
	}

	@Override
	protected void renderZoomed(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		dev.itemtweaks.hud.HudRenderer.previewLook = this.category == Category.HUD;
		Box card = this.card();
		int accent = 0xFF000000 | ClientConfig.get().accent;
		Font font = this.font;

		Ui.surface(graphics, card.x, card.y, card.w, card.h, 10.0F, Ui.withAlpha(0x0F1016, Math.round(255 * HudMenuScreen.menuOpacity())));
		Ui.round(graphics, card.x + 1, card.y + 1, SIDEBAR, card.h - 2, 9.0F, 0x26000000);
		graphics.nextStratum();

		Component brand = Ui.bold("vrxb");
		Ui.text(graphics, brand, card.x + 12, card.y + 12, accent);
		Ui.text(graphics, Ui.medium("visuals"), card.x + 12 + Ui.width(brand) + 3, card.y + 13, Ui.MUTED);

		int navY = card.y + 36;
		for (Category option : Category.values()) {
			boolean active = option == this.category;
			boolean hot = mouseX >= card.x + 6 && mouseX < card.x + SIDEBAR - 6 && mouseY >= navY && mouseY < navY + 18;
			if (active) {
				Ui.round(graphics, card.x + 6, navY, SIDEBAR - 12, 18, 6.0F, Ui.withAlpha(accent, 0x2E));
			} else if (hot) {
				Ui.round(graphics, card.x + 6, navY, SIDEBAR - 12, 18, 6.0F, 0x14FFFFFF);
			}
			Ui.text(graphics, Ui.medium(option.label), card.x + 16, navY + 5, active ? Ui.TEXT : Ui.MUTED);
			navY += 20;
		}
		boolean switchHot = this.overSwitch(mouseX, mouseY);
		Ui.small(graphics, font, "Modern menu \u203a", card.x + 10, card.y + card.h - 15, 0.7F, switchHot ? accent : 0xFF8C91A0);

		Box content = this.content();
		Ui.text(graphics, Ui.bold(this.category.label), content.x, card.y + 12, Ui.TEXT);
		Ui.small(graphics, font, this.category.blurb, content.x, card.y + 25, 0.7F, Ui.MUTED);
		graphics.nextStratum();

		graphics.enableScissor(content.x - 2, content.y, content.x + content.w + 2, content.y + content.h);
		int y = content.y - this.scroll;
		for (Row row : this.rows) {
			int h = row.height();
			if (y + h >= content.y && y <= content.y + content.h) {
				boolean hot = mouseX >= content.x && mouseX < content.x + content.w && mouseY >= Math.max(y, content.y) && mouseY < Math.min(y + h - 4, content.y + content.h);
				row.render(graphics, font, content.x, y, content.w, hot, mouseX, accent);
			}
			y += h;
		}
		graphics.disableScissor();

		int total = this.contentHeight();
		if (total > content.h) {
			int trackX = content.x + content.w + 4;
			float ratio = content.h / (float) total;
			int thumbH = Math.max(14, Math.round(content.h * ratio));
			int thumbY = content.y + Math.round((content.h - thumbH) * (this.scroll / (float) (total - content.h)));
			Ui.round(graphics, trackX, content.y, 2, content.h, 1.0F, 0x18FFFFFF);
			Ui.round(graphics, trackX, thumbY, 2, thumbH, 1.0F, 0x70FFFFFF);
		}
	}

	@Override
	protected boolean clicked(MouseButtonEvent event, boolean doubled) {
		if (super.clicked(event, doubled)) {
			return true;
		}
		if (event.button() != GLFW.GLFW_MOUSE_BUTTON_LEFT) {
			return false;
		}
		double mouseX = event.x();
		double mouseY = event.y();
		Box card = this.card();
		if (this.overSwitch(mouseX, mouseY)) {
			// remembered: Right Shift opens the modern menu from now on
			ClientConfig.get().classicMenu = false;
			ClientConfig.save();
			this.minecraft.setScreen(new HudMenuScreen(this.parent));
			return true;
		}
		int navY = card.y + 36;
		for (Category option : Category.values()) {
			if (mouseX >= card.x + 6 && mouseX < card.x + SIDEBAR - 6 && mouseY >= navY && mouseY < navY + 18) {
				this.setCategory(option);
				return true;
			}
			navY += 20;
		}
		Box content = this.content();
		if (mouseX < content.x || mouseX >= content.x + content.w || mouseY < content.y || mouseY >= content.y + content.h) {
			return false;
		}
		int y = content.y - this.scroll;
		for (Row row : this.rows) {
			int h = row.height();
			if (mouseY >= y && mouseY < y + h - 4) {
				if (row.click(mouseX, mouseY, content.x, y, content.w)) {
					if (row.kind == Kind.SLIDER) {
						this.draggingSlider = row;
					}
					return true;
				}
				return false;
			}
			y += h;
		}
		return false;
	}

	@Override
	protected boolean dragged(MouseButtonEvent event, double deltaX, double deltaY) {
		if (this.draggingSlider != null) {
			Box content = this.content();
			this.draggingSlider.drag(event.x(), content.x, content.w);
			return true;
		}
		return super.dragged(event, deltaX, deltaY);
	}

	@Override
	protected boolean released(MouseButtonEvent event) {
		commitUiSize();
		this.draggingSlider = null;
		return super.released(event);
	}

	// The UI size slider changes the scale of the very menu it sits in. Applying it mid-drag would move every
	// element (the slider too) away from the mouse, so the value waits until the button is released.
	private static Float pendingUiSize;

	static final String[] GLOW_PRESETS = {"Reference", "Soft glow", "Neon", "Clean competitive", "Minimal", "Pure red"};

	/** radius, inner, outer, intensity, thickness, line opacity, quality; Minimal turns the glow off. */
	public static void glowPresetPublic(int preset) {
		glowPreset(preset);
	}

	static void glowPreset(int preset) {
		ClientConfig c = ClientConfig.get();
		float[][] values = {
			{0.45F, 0.25F, 1.0F, 0.7F, 0.5F, 1.0F, 2},
			{0.75F, 0.1F, 0.8F, 0.5F, 0.25F, 0.7F, 2},
			{0.35F, 0.45F, 1.0F, 1.0F, 0.67F, 1.0F, 2},
			{0.15F, 0.0F, 0.5F, 0.4F, 0.5F, 1.0F, 1},
			{0.2F, 0.0F, 0.0F, 0.0F, 0.34F, 0.85F, 0},
			{0.4F, 0.0F, 1.0F, 1.0F, 0.15F, 1.0F, 2}
		};
		float[] v = values[Mth.clamp(preset, 0, values.length - 1)];
		c.glowPreset = preset;
		c.glowRadius = v[0];
		c.glowInner = v[1];
		c.glowOuter = v[2];
		c.outlineGlowAmount = v[3];
		c.outlineGlow = v[3] > 0.0F;
		c.outlineThickness = v[4];
		c.outlineOpacity = v[5];
		c.glowQuality = (int) v[6];
		c.pureGlow = preset == 5;
		if (preset == 5) {
			// one red for everything: outline, hitbox and glow, thin lines
			c.outlineColor = 0xFF2A2A;
			c.hitboxColor = 0xFF3A2A;
			c.glowMode = 0;
			c.hitboxMode = 0;
			c.outlineHealth = false;
			c.hitboxThickness = 0.25F;
			c.hitboxGlow = 1.0F;
			c.hitboxFill = 0.0F;
			c.hitboxEyeLine = false; // the look in the video: only the box and the look line
		}
	}

	static double uiSizeValue() {
		return ((pendingUiSize != null ? pendingUiSize : ClientConfig.get().uiScale) - 0.6) / 1.0;
	}

	static void setUiSize(double v) {
		pendingUiSize = (float) (Math.round((0.6 + v) * 20.0) / 20.0);
	}

	static void commitUiSize() {
		if (pendingUiSize != null) {
			ClientConfig.get().uiScale = pendingUiSize;
			pendingUiSize = null;
		}
	}

	@Override
	protected boolean scrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		Box content = this.content();
		int max = Math.max(0, this.contentHeight() - content.h);
		this.scroll = Mth.clamp(this.scroll - (int) Math.round(scrollY * 18), 0, max);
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
		ClientConfig.get().menuCategory = this.category.name();
		ClientConfig.get().menuScroll = this.scroll;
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

	private int contentHeight() {
		int total = 0;
		for (Row row : this.rows) {
			total += row.height();
		}
		return total;
	}

	private boolean overSwitch(double mouseX, double mouseY) {
		Box card = this.card();
		return mouseX >= card.x + 6 && mouseX < card.x + SIDEBAR - 6 && mouseY >= card.y + card.h - 19 && mouseY < card.y + card.h - 6;
	}

	private Box card() {
		int w = Math.min(470, this.width - 20);
		int h = Math.min(290, this.height - 20);
		return new Box((this.width - w) / 2, (this.height - h) / 2, w, h);
	}

	private Box content() {
		Box card = this.card();
		int x = card.x + SIDEBAR + 14;
		int y = card.y + 40;
		return new Box(x, y, card.x + card.w - 16 - x, card.y + card.h - 12 - y);
	}

	private static Row toggle(String name, String description, BooleanSupplier getter, Consumer<Boolean> setter) {
		Row row = new Row(Kind.TOGGLE, name, description);
		row.bool = getter;
		row.setBool = setter;
		return row;
	}

	private static Row cycle(String name, String description, IntSupplier getter, IntConsumer setter, String... options) {
		Row row = new Row(Kind.ACTION, name, description);
		row.detail = () -> options[Math.floorMod(getter.getAsInt(), options.length)];
		row.run = () -> setter.accept(Math.floorMod(getter.getAsInt() + 1, options.length));
		return row;
	}

	private static Row action(String name, String description, Runnable run) {
		Row row = new Row(Kind.ACTION, name, description);
		row.run = run;
		return row;
	}

	private static Row colors(String name, IntSupplier getter, IntConsumer setter) {
		Row row = new Row(Kind.COLORS, name, "");
		row.color = getter;
		row.setColor = setter;
		return row;
	}

	private static Row slider(String name, DoubleSupplier getter, java.util.function.DoubleConsumer setter, DoubleFunction<Component> label) {
		Row row = new Row(Kind.SLIDER, name, "");
		row.value = getter;
		row.setValue = setter;
		row.label = label;
		return row;
	}

	private static Row note(String text) {
		return new Row(Kind.NOTE, text, "");
	}

	private enum Kind {
		TOGGLE,
		ACTION,
		COLORS,
		SLIDER,
		NOTE
	}

	private static final class Row {
		final Kind kind;
		final String name;
		final String description;
		BooleanSupplier bool;
		Consumer<Boolean> setBool;
		Runnable run;
		Supplier<String> detail;
		IntSupplier color;
		IntConsumer setColor;
		DoubleSupplier value;
		java.util.function.DoubleConsumer setValue;
		DoubleFunction<Component> label;

		Row(Kind kind, String name, String description) {
			this.kind = kind;
			this.name = name;
			this.description = description;
		}

		int height() {
			return switch (this.kind) {
				case TOGGLE, ACTION -> 32;
				case COLORS, SLIDER -> 26;
				case NOTE -> 18;
			};
		}

		void render(GuiGraphics graphics, Font font, int x, int y, int w, boolean hot, int mouseX, int accent) {
			if (this.kind == Kind.COLORS || this.kind == Kind.SLIDER) {
				// sub-settings sit indented under the module they belong to
				x += 12;
				w -= 12;
			}
			if (this.kind == Kind.NOTE) {
				Ui.small(graphics, font, Ui.fit(font, this.name, Math.round(w / 0.7F)), x + 2, y + 4, 0.7F, 0xFF8C91A0);
				return;
			}
			int h = this.height() - 4;
			Ui.round(graphics, x, y, w, h, 6.0F, hot ? 0x1CFFFFFF : 0x0DFFFFFF);
			switch (this.kind) {
				case TOGGLE -> {
					boolean on = this.bool.getAsBoolean();
					Ui.text(graphics, Ui.medium(this.name), x + 9, y + 6, Ui.TEXT);
					Ui.small(graphics, font, Ui.fit(font, this.description, Math.round((w - 52) / 0.7F)), x + 9, y + 17, 0.7F, Ui.MUTED);
					int sx = x + w - 30;
					int sy = y + (h - 12) / 2;
					Ui.round(graphics, sx, sy, 22, 12, 6.0F, on ? accent : 0x40FFFFFF);
					Ui.dot(graphics, on ? sx + 16 : sx + 6, sy + 6, 4.0F, on ? 0xFF0B0D12 : 0xFFE6E8EE);
				}
				case ACTION -> {
					String value = this.detail == null ? "" : this.detail.get();
					Ui.text(graphics, Ui.medium(this.name), x + 9, y + 6, Ui.TEXT);
					if (!value.isEmpty()) {
						Ui.text(graphics, Ui.medium(value), x + w - 18 - Ui.width(Ui.medium(value)), y + 6, accent);
					}
					Ui.small(graphics, font, Ui.fit(font, this.description, Math.round((w - 40) / 0.7F)), x + 9, y + 17, 0.7F, Ui.MUTED);
					graphics.drawString(font, "\u203a", x + w - 14, y + 10, hot ? accent : Ui.MUTED, false);
				}
				case COLORS -> {
					Ui.text(graphics, Ui.medium(this.name), x + 9, y + 7, Ui.TEXT);
					int current = this.color.getAsInt() & 0xFFFFFF;
					int sx = x + w - 8 - SWATCHES.length * 14;
					for (int i = 0; i < SWATCHES.length; i++) {
						int cx = sx + i * 14;
						if (SWATCHES[i] == current) {
							Ui.outlineRound(graphics, cx - 2, y + 3, 14, 15, 7.0F, 0xFFFFFFFF);
						}
						Ui.round(graphics, cx, y + 5, 10, 11, 5.0F, 0xFF000000 | SWATCHES[i]);
					}
					// left of the presets: any color (the full picker); filled when the color is not a preset
					int px = sx - 18;
					if (java.util.Arrays.stream(SWATCHES).noneMatch(sw -> sw == current)) {
						Ui.outlineRound(graphics, px - 2, y + 3, 14, 15, 7.0F, 0xFFFFFFFF);
						Ui.round(graphics, px, y + 5, 10, 11, 5.0F, 0xFF000000 | current);
					} else {
						graphics.drawString(font, "+", px + 2, y + 7, hot ? accent : Ui.MUTED, false);
					}
				}
				case SLIDER -> {
					Ui.text(graphics, Ui.medium(this.name), x + 9, y + 7, Ui.TEXT);
					String text = this.label.apply(this.value.getAsDouble()).getString();
					int trackX = x + 60;
					int trackW = w - 60 - 14 - font.width("00:00") - 8;
					float ratio = (float) this.value.getAsDouble();
					Ui.round(graphics, trackX, y + 10, trackW, 3, 1.5F, 0x30FFFFFF);
					Ui.round(graphics, trackX, y + 10, Math.round(trackW * ratio), 3, 1.5F, accent);
					Ui.dot(graphics, trackX + trackW * ratio, y + 11.5F, 4.0F, 0xFFF5F6FA);
					graphics.drawString(font, text, x + w - 9 - font.width(text), y + 7, Ui.TEXT, false);
				}
				default -> {
				}
			}
		}

		boolean click(double mouseX, double mouseY, int x, int y, int w) {
			if (this.kind == Kind.COLORS || this.kind == Kind.SLIDER) {
				x += 12;
				w -= 12;
			}
			switch (this.kind) {
				case TOGGLE -> {
					this.setBool.accept(!this.bool.getAsBoolean());
					return true;
				}
				case ACTION -> {
					this.run.run();
					return true;
				}
				case COLORS -> {
					int sx = x + w - 8 - SWATCHES.length * 14;
					if (mouseX >= sx - 20 && mouseX < sx - 4) {
						net.minecraft.client.Minecraft minecraft = net.minecraft.client.Minecraft.getInstance();
						minecraft.setScreen(new ColorPickerScreen(minecraft.screen, this.name, this.color, this.setColor));
						return true;
					}
					for (int i = 0; i < SWATCHES.length; i++) {
						int cx = sx + i * 14;
						if (mouseX >= cx - 2 && mouseX < cx + 12) {
							this.setColor.accept(SWATCHES[i]);
							return true;
						}
					}
					return false;
				}
				case SLIDER -> {
					this.drag(mouseX, x, w);
					return true;
				}
				default -> {
					return false;
				}
			}
		}

		void drag(double mouseX, int x, int w) {
			x += 12;
			w -= 12;
			Font font = net.minecraft.client.Minecraft.getInstance().font;
			int trackX = x + 60;
			int trackW = w - 60 - 14 - font.width("00:00") - 8;
			this.setValue.accept(Mth.clamp((mouseX - trackX) / trackW, 0.0, 1.0));
		}
	}

	private enum Category {
		HUD("HUD", "Glass widgets on your screen."),
		MUSIC("Music", "Now playing and synced lyrics."),
		NAMETAGS("Nametags", "How other players' names look."),
		COMBAT("Combat", "Visuals for fights."),
		COSMETICS("Cosmetics", "Things only you can see on yourself."),
		WORLD("World", "Client-side sky and time."),
		ITEMS("Items", "Item markers, no pull-out, drop protection and the armor HUD."),
		LOOK("Look", "Size and transparency of the HUD and menus.");

		final String label;
		final String blurb;

		Category(String label, String blurb) {
			this.label = label;
			this.blurb = blurb;
		}
	}

	private record Box(int x, int y, int w, int h) {
	}
}
