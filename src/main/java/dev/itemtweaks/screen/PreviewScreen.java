package dev.itemtweaks.screen;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;

import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.lwjgl.glfw.GLFW;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;

import dev.itemtweaks.client.ui.Ui;
import dev.itemtweaks.config.ClientConfig;
import dev.itemtweaks.visual.Fx;

/**
 * The wardrobe: cosmetics and effects as icon cards next to your own skin, which you can spin (it keeps turning
 * a little when you let go) and zoom. The model is the real player render with the cosmetics layer, so what you
 * see is what you get in game. Effects play on the model and in the world in front of you.
 */
public final class PreviewScreen extends Screen {
	private static final String[] BACKGROUNDS = {"Clear", "Dark", "Light"};
	private static final int PANEL_W = 196;
	private static final int PAD = 10;
	private static final int GAP = 6;
	private static final int SUBTLE = 0xFF8E93A0;
	private static int tab;
	private static int background = 1;
	private static boolean spin = true;

	private final Screen parent;
	private final List<Hit> hits = new ArrayList<>();
	private final Map<String, Float> hover = new HashMap<>();
	private float yaw = 25.0F;
	private float pitch = -8.0F;
	private float pitchTarget = -8.0F;
	private float yawVelocity;
	private float dragAccum;
	private float zoom = 1.0F;
	private float zoomTarget = 1.0F;
	private float tabSlide = tab;
	private boolean dragging;
	private long lastFrame = System.nanoTime();
	private Fx.Kind played;
	private long playedAt;

	public PreviewScreen(Screen parent) {
		super(Component.literal("Wardrobe"));
		this.parent = parent;
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	private record Hit(int x, int y, int w, int h, Runnable left, Runnable right) {
		boolean contains(double mx, double my) {
			return mx >= this.x && mx < this.x + this.w && my >= this.y && my < this.y + this.h;
		}
	}

	private interface Icon {
		void draw(GuiGraphics graphics, float cx, float cy, int color);
	}

	private record Item(String name, Icon icon, BooleanSupplier on, Runnable toggle, IntSupplier color, IntConsumer setColor) {
	}

	private List<Item> cosmetics() {
		ClientConfig c = ClientConfig.get();
		return List.of(
			new Item("Beanie", PreviewScreen::beanieIcon, () -> c.hat, () -> c.hat = !c.hat, () -> c.hatColor, v -> c.hatColor = v),
			new Item("Scarf", PreviewScreen::scarfIcon, () -> c.scarf, () -> c.scarf = !c.scarf, () -> c.scarfColor, v -> c.scarfColor = v),
			new Item("Crystal wings", PreviewScreen::crystalWingsIcon, () -> c.wings && c.wingStyle == 0, () -> wings(c, 0),
				() -> c.wingsColor, v -> c.wingsColor = v),
			new Item("Bat wings", PreviewScreen::batWingsIcon, () -> c.wings && c.wingStyle == 1, () -> wings(c, 1),
				() -> c.wingsColor, v -> c.wingsColor = v),
			new Item("Halo", PreviewScreen::haloIcon, () -> c.halo, () -> c.halo = !c.halo, () -> c.haloColor, v -> c.haloColor = v),
			new Item("Crystals", PreviewScreen::crystalsIcon, () -> c.crystals, () -> c.crystals = !c.crystals,
				() -> c.crystalsColor, v -> c.crystalsColor = v),
			new Item("Trail", PreviewScreen::trailIcon, () -> c.trail, () -> c.trail = !c.trail, null, null)
		);
	}

	/** Both wing cards share one setting: picking a style turns wings on, picking the worn style again takes them off. */
	private static void wings(ClientConfig c, int style) {
		if (c.wings && c.wingStyle == style) {
			c.wings = false;
		} else {
			c.wings = true;
			c.wingStyle = style;
		}
	}

	// ---- layout ----

	private int panelX() {
		return Math.max(8, this.width / 2 - (PANEL_W + 12 + 300) / 2);
	}

	private int panelY() {
		return Math.max(8, this.height / 2 - 150);
	}

	private int panelH() {
		return Math.min(300, this.height - 16);
	}

	@Override
	public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		if (background == 1) {
			graphics.fillGradient(0, 0, this.width, this.height, 0xE8101218, 0xF0050608);
		} else if (background == 2) {
			graphics.fillGradient(0, 0, this.width, this.height, 0xF0E6E9EF, 0xF0C9CED8);
		}
		// "Clear" draws nothing, so effects playing in the world stay visible (no blur either)
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		long now = System.nanoTime();
		float dt = Mth.clamp((now - this.lastFrame) / 1.0E9F, 0.0F, 0.1F);
		this.lastFrame = now;
		this.animate(dt);
		this.hits.clear();
		super.render(graphics, mouseX, mouseY, partialTick);

		ClientConfig c = ClientConfig.get();
		int accent = 0xFF000000 | c.accent;
		int px = this.panelX();
		int py = this.panelY();
		int ph = this.panelH();
		Ui.surface(graphics, px, py, PANEL_W, ph, 9.0F, Ui.withAlpha(0x101116, Math.round(255 * Math.max(0.85F, HudMenuScreen.menuOpacity()))));
		Ui.text(graphics, Ui.bold("Wardrobe"), px + PAD + 2, py + 10, Ui.TEXT);
		Ui.text(graphics, Ui.caption("Only you can see cosmetics"), px + PAD + 2, py + 22, SUBTLE);
		this.closeButton(graphics, px + PANEL_W - 16, py + 14, mouseX, mouseY);
		this.tabs(graphics, px + PAD, py + 36, PANEL_W - PAD * 2, accent, mouseX, mouseY);
		int top = py + 60;
		if (tab == 0) {
			this.cosmeticCards(graphics, px + PAD, top, py + ph - PAD, accent, mouseX, mouseY);
		} else {
			this.effectCards(graphics, px + PAD, top, accent, mouseX, mouseY);
		}
		this.stage(graphics, px + PANEL_W + 12, py, Math.min(this.width - 8, px + PANEL_W + 12 + 300), py + ph, accent, mouseX, mouseY, partialTick);
	}

	private void animate(float dt) {
		if (this.dragging) {
			// remember how fast the drag was going, so letting go keeps the spin
			this.yawVelocity = Mth.lerp(0.5F, this.yawVelocity, this.dragAccum / Math.max(dt, 1.0E-3F));
			this.dragAccum = 0.0F;
		} else {
			this.yaw += this.yawVelocity * dt;
			this.yawVelocity *= (float) Math.exp(-3.0 * dt);
			if (spin) {
				this.yaw += 24.0F * dt;
			}
		}
		float ease = 1.0F - (float) Math.exp(-14.0 * dt);
		this.zoom = Mth.lerp(ease, this.zoom, this.zoomTarget);
		this.pitch = Mth.lerp(ease, this.pitch, this.pitchTarget);
		this.tabSlide = Mth.lerp(ease, this.tabSlide, tab);
		for (Map.Entry<String, Float> entry : this.hover.entrySet()) {
			entry.setValue(entry.getValue() * (1.0F - ease));
		}
	}

	/** Hover amount 0..1 that eases in and out. */
	private float hovered(String id, boolean over) {
		float value = this.hover.getOrDefault(id, 0.0F);
		if (over) {
			value = Math.min(1.0F, value + 0.25F);
			this.hover.put(id, value);
		}
		return value;
	}

	private static boolean over(int mouseX, int mouseY, int x, int y, int w, int h) {
		return mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h;
	}

	private void closeButton(GuiGraphics graphics, int cx, int cy, int mouseX, int mouseY) {
		boolean over = over(mouseX, mouseY, cx - 6, cy - 6, 12, 12);
		float h = this.hovered("close", over);
		Ui.dot(graphics, cx, cy, 6.0F, Ui.withAlpha(0xFFFFFF, Math.round(30 * h)));
		int color = Ui.mix(SUBTLE, Ui.TEXT, h);
		Ui.stroke(graphics, cx - 2.5F, cy - 2.5F, cx + 2.5F, cy + 2.5F, 0.7F, color);
		Ui.stroke(graphics, cx - 2.5F, cy + 2.5F, cx + 2.5F, cy - 2.5F, 0.7F, color);
		this.hits.add(new Hit(cx - 6, cy - 6, 12, 12, this::onClose, null));
	}

	/** A segmented control whose highlight slides between the two tabs. */
	private void tabs(GuiGraphics graphics, int x, int y, int w, int accent, int mouseX, int mouseY) {
		String[] names = {"Cosmetics", "Effects"};
		int half = w / 2;
		Ui.round(graphics, x, y, w, 16, 8.0F, 0x1FFFFFFF);
		Ui.round(graphics, x + 2 + Math.round(this.tabSlide * half), y + 2, half - 4 + (w % 2), 12, 6.0F, Ui.withAlpha(accent & 0xFFFFFF, 60));
		for (int i = 0; i < names.length; i++) {
			int tx = x + i * half;
			boolean active = tab == i;
			float h = this.hovered("tab" + i, over(mouseX, mouseY, tx, y, half, 16));
			Component label = Ui.medium(names[i]);
			int color = active ? Ui.TEXT : Ui.mix(SUBTLE, Ui.TEXT, h * 0.6F);
			Ui.text(graphics, label, tx + (half - Ui.width(label)) / 2, y + 4, color);
			int index = i;
			this.hits.add(new Hit(tx, y, half, 16, () -> tab = index, null));
		}
	}

	private void cosmeticCards(GuiGraphics graphics, int x, int y, int bottom, int accent, int mouseX, int mouseY) {
		List<Item> items = this.cosmetics();
		int cols = 2;
		int rows = (items.size() + cols - 1) / cols;
		int w = (PANEL_W - PAD * 2 - GAP) / cols;
		int h = Mth.clamp((bottom - y - GAP * (rows - 1)) / rows, 30, 50);
		for (int i = 0; i < items.size(); i++) {
			Item item = items.get(i);
			int cx = x + (i % cols) * (w + GAP);
			int cy = y + (i / cols) * (h + GAP);
			boolean on = item.on().getAsBoolean();
			float hv = this.hovered("c" + i, over(mouseX, mouseY, cx, cy, w, h));
			int tint = item.color() != null ? 0xFF000000 | item.color().getAsInt() : accent;
			Ui.round(graphics, cx, cy, w, h, 7.0F, on ? Ui.mix(0xFF1A1C24, tint, 0.16F + 0.06F * hv) : Ui.mix(0xFF16181F, 0xFF22252E, hv));
			if (on) {
				Ui.outlineRound(graphics, cx, cy, w, h, 7.0F, Ui.withAlpha(tint & 0xFFFFFF, 150));
			}
			// icon well
			int well = h - 12;
			int ix = cx + 6;
			int iy = cy + 6;
			Ui.round(graphics, ix, iy, well, well, 6.0F, on ? Ui.withAlpha(tint & 0xFFFFFF, 40) : 0x14FFFFFF);
			item.icon().draw(graphics, ix + well / 2.0F, iy + well / 2.0F - hv, on ? Ui.mix(tint, 0xFFFFFFFF, 0.25F) : Ui.mix(0xFF5C6070, 0xFFA4A8B4, hv));
			int tx = ix + well + 6;
			int room = cx + w - tx - 4;
			int nameColor = on ? Ui.TEXT : Ui.mix(SUBTLE, Ui.TEXT, hv);
			String name = item.name();
			int space = name.indexOf(' ');
			if (Ui.width(Ui.medium(name)) > room && space > 0) {
				// two short lines read better than one cut-off name
				Ui.text(graphics, Ui.fit(Ui::medium, name.substring(0, space), room), tx, cy + 5, nameColor);
				Ui.text(graphics, Ui.fit(Ui::medium, name.substring(space + 1), room), tx, cy + 15, nameColor);
			} else {
				Ui.text(graphics, Ui.fit(Ui::medium, name, room), tx, cy + 7, nameColor);
			}
			Ui.toggle(graphics, tx, cy + h - 13, on, tint, 1.0F);
			this.hits.add(new Hit(cx, cy, w, h, item.toggle(), null));
			if (item.color() != null) {
				float dx = cx + w - 10.0F;
				float dy = cy + h - 9.5F;
				boolean overDot = over(mouseX, mouseY, Math.round(dx) - 5, Math.round(dy) - 5, 10, 10);
				Ui.dot(graphics, dx, dy, overDot ? 4.5F : 4.0F, 0xFF0B0D12);
				Ui.dot(graphics, dx, dy, overDot ? 3.5F : 3.0F, 0xFF000000 | item.color().getAsInt());
				IntSupplier get = item.color();
				IntConsumer set = item.setColor();
				// added after the card, so the dot wins the click
				this.hits.add(new Hit(Math.round(dx) - 5, Math.round(dy) - 5, 10, 10, () -> set.accept(step(get.getAsInt(), 1)), () -> set.accept(step(get.getAsInt(), -1))));
			}
		}
	}

	private record Effect(String name, Icon icon, Fx.Kind kind, String[] styles, IntSupplier get, IntConsumer set) {
	}

	private void effectCards(GuiGraphics graphics, int x, int y, int accent, int mouseX, int mouseY) {
		ClientConfig c = ClientConfig.get();
		List<Effect> effects = List.of(
			new Effect("Hit", PreviewScreen::hitIcon, Fx.Kind.HIT, Fx.HITS, () -> c.hitEffect, v -> c.hitEffect = v),
			new Effect("Kill", PreviewScreen::killIcon, Fx.Kind.KILL, Fx.KILLS, () -> c.killEffect, v -> c.killEffect = v),
			new Effect("Mace", PreviewScreen::maceIcon, Fx.Kind.MACE, Fx.MACES, () -> c.maceEffect, v -> c.maceEffect = v)
		);
		int w = PANEL_W - PAD * 2;
		int h = 42;
		for (Effect effect : effects) {
			int style = Math.floorMod(effect.get().getAsInt(), effect.styles().length);
			boolean on = style > 0;
			int tint = effect.kind() == Fx.Kind.MACE ? 0xFFFFD45A : 0xFF000000 | c.effectColor;
			float hv = this.hovered("e" + effect.name(), over(mouseX, mouseY, x, y, w, h));
			Ui.round(graphics, x, y, w, h, 7.0F, on ? Ui.mix(0xFF1A1C24, tint, 0.12F + 0.06F * hv) : Ui.mix(0xFF16181F, 0xFF22252E, hv));
			int well = h - 12;
			Ui.round(graphics, x + 6, y + 6, well, well, 6.0F, on ? Ui.withAlpha(tint & 0xFFFFFF, 40) : 0x14FFFFFF);
			effect.icon().draw(graphics, x + 6 + well / 2.0F, y + 6 + well / 2.0F, on ? Ui.mix(tint, 0xFFFFFFFF, 0.25F) : 0xFF5C6070);
			int tx = x + 12 + well;
			Ui.text(graphics, Ui.medium(effect.name()), tx, y + 9, Ui.TEXT);
			Ui.text(graphics, Ui.caption(effect.styles()[style]), tx, y + 23, on ? Ui.mix(tint, 0xFFFFFFFF, 0.35F) : SUBTLE);
			this.hits.add(new Hit(x, y, w, h, () -> this.play(effect.kind()), null));
			// style arrows and play
			int ax = x + w - 58;
			int mid = y + h / 2;
			IntConsumer set = effect.set();
			IntSupplier get = effect.get();
			String[] styles = effect.styles();
			this.arrow(graphics, ax, mid, true, mouseX, mouseY, () -> {
				set.accept(Math.floorMod(get.getAsInt() - 1, styles.length));
				this.play(effect.kind());
			});
			this.arrow(graphics, ax + 16, mid, false, mouseX, mouseY, () -> {
				set.accept(Math.floorMod(get.getAsInt() + 1, styles.length));
				this.play(effect.kind());
			});
			float pv = this.hovered("p" + effect.name(), over(mouseX, mouseY, x + w - 26, mid - 10, 20, 20));
			Ui.dot(graphics, x + w - 16, mid, 8.5F, Ui.mix(Ui.withAlpha(tint & 0xFFFFFF, 70), tint, pv * 0.6F));
			Ui.triangle(graphics, x + w - 18.5F, mid - 4.0F, 8.0F, false, pv > 0.3F ? 0xFF0B0D12 : 0xFFFFFFFF);
			this.hits.add(new Hit(x + w - 26, mid - 10, 20, 20, () -> this.play(effect.kind()), null));
			y += h + GAP;
		}
		// effect color
		y += 4;
		Ui.text(graphics, Ui.medium("Effect color"), x + 2, y, Ui.TEXT);
		y += 14;
		int[] swatches = ClientScreen.SWATCHES;
		float step = (w - 8) / (float) swatches.length;
		for (int i = 0; i < swatches.length; i++) {
			float sx = x + 4 + step * (i + 0.5F);
			boolean selected = swatches[i] == (c.effectColor & 0xFFFFFF);
			boolean overDot = over(mouseX, mouseY, Math.round(sx - 7), y, 14, 14);
			if (selected) {
				Ui.dot(graphics, sx, y + 7, 7.0F, 0xFFFFFFFF);
			}
			Ui.dot(graphics, sx, y + 7, selected ? 5.5F : overDot ? 6.0F : 5.0F, 0xFF000000 | swatches[i]);
			int value = swatches[i];
			this.hits.add(new Hit(Math.round(sx - 7), y, 14, 14, () -> {
				c.effectColor = value;
				this.play(Fx.Kind.HIT);
			}, null));
		}
		Ui.text(graphics, Ui.caption("Click a card to play it. Effects also play in front of you."), x + 2, y + 22, SUBTLE);
	}

	private void arrow(GuiGraphics graphics, int x, int cy, boolean left, int mouseX, int mouseY, Runnable action) {
		float h = this.hovered("a" + x + left, over(mouseX, mouseY, x, cy - 7, 14, 14));
		Ui.round(graphics, x, cy - 7, 14, 14, 7.0F, Ui.withAlpha(0xFFFFFF, Math.round(18 + 30 * h)));
		float back = left ? x + 8.2F : x + 5.8F;
		float tip = left ? x + 5.8F : x + 8.2F;
		Ui.stroke(graphics, back, cy - 2.5F, tip, cy, 0.7F, 0xFFD6D9E0);
		Ui.stroke(graphics, tip, cy, back, cy + 2.5F, 0.7F, 0xFFD6D9E0);
		this.hits.add(new Hit(x, cy - 7, 14, 14, action, null));
	}

	public static void showTab(int value) {
		tab = value;
	}

	public void play(Fx.Kind kind) {
		this.played = kind;
		this.playedAt = System.currentTimeMillis();
		Fx.preview(kind);
	}

	private static int step(int color, int direction) {
		int[] swatches = ClientScreen.SWATCHES;
		for (int i = 0; i < swatches.length; i++) {
			if (swatches[i] == (color & 0xFFFFFF)) {
				return swatches[Math.floorMod(i + direction, swatches.length)];
			}
		}
		return swatches[0];
	}

	// ---- the stage: model, floor, effects, view controls ----

	private int stageX0;
	private int stageX1;

	private void stage(GuiGraphics graphics, int x0, int y0, int x1, int y1, int accent, int mouseX, int mouseY, float partialTick) {
		this.stageX0 = x0;
		this.stageX1 = x1;
		LivingEntity player = this.minecraft.player;
		int cx = (x0 + x1) / 2;
		int cy = (y0 + y1 - 24) / 2;
		float size = Math.min(x1 - x0, y1 - y0 - 24) * 0.27F * this.zoom;
		float feet = cy + 0.96F * size;
		float tilt = 0.18F + Math.abs(Mth.sin(this.pitch * Mth.DEG_TO_RAD)) * 0.8F;
		// a soft round floor shadow
		for (int i = 0; i < 4; i++) {
			float r = size * (0.75F - i * 0.14F);
			Ui.ellipse(graphics, cx, feet, r, r * tilt, 0.0F, 0, background == 2 ? 0x14000000 : 0x1A000000);
		}
		float age = this.played == null ? 1.0F : (System.currentTimeMillis() - this.playedAt) / (this.played == Fx.Kind.KILL ? 1100.0F : 750.0F);
		int color = 0xFFFFFF & (this.played == Fx.Kind.MACE ? 0xFFD45A : ClientConfig.get().effectColor);
		if (age < 1.0F) {
			this.effect(graphics, cx, feet, size, tilt, age, color, 1); // far half, behind the model
		}
		if (player != null) {
			renderModel(graphics, player, x0, y0, x1, y1 - 24, Math.round(size), this.yaw, this.pitch, partialTick,
					this.played == Fx.Kind.HIT && age < 0.3F);
		}
		if (age < 1.0F) {
			this.effect(graphics, cx, feet, size, tilt, age, color, 2); // near half, in front
		}
		Component hint = Ui.caption("Drag to spin, scroll to zoom");
		Ui.text(graphics, hint, cx - Ui.width(hint) / 2, y0 + 4, background == 2 ? 0xFF5C6070 : SUBTLE);

		// view controls
		String[] labels = {spin ? "Spin on" : "Spin off", "Reset", BACKGROUNDS[background]};
		Runnable[] actions = {() -> spin = !spin, () -> {
			this.yawVelocity = 0.0F;
			this.yaw = 25.0F;
			this.pitchTarget = -8.0F;
			this.zoomTarget = 1.0F;
		}, () -> background = (background + 1) % BACKGROUNDS.length};
		int total = 0;
		int[] widths = new int[labels.length];
		for (int i = 0; i < labels.length; i++) {
			widths[i] = Ui.width(Ui.medium(labels[i])) + 16;
			total += widths[i] + (i > 0 ? 4 : 0);
		}
		int bx = cx - total / 2;
		int by = y1 - 18;
		for (int i = 0; i < labels.length; i++) {
			float h = this.hovered("v" + i, over(mouseX, mouseY, bx, by, widths[i], 16));
			boolean active = i == 0 && spin;
			Ui.round(graphics, bx, by, widths[i], 16, 8.0F, active ? Ui.withAlpha(accent & 0xFFFFFF, 70 + Math.round(40 * h))
					: Ui.withAlpha(0x16181F, 200 + Math.round(40 * h)));
			Ui.text(graphics, Ui.medium(labels[i]), bx + 8, by + 4, Ui.mix(0xFFC4C8D2, Ui.TEXT, h));
			this.hits.add(new Hit(bx, by, widths[i], 16, actions[i], null));
			bx += widths[i] + 4;
		}
	}

	/** The selected effect drawn around the model; half picks the far (1) or near (2) side of rings on the floor. */
	private void effect(GuiGraphics graphics, float cx, float feet, float size, float tilt, float age, int rgb, int half) {
		float ease = 1.0F - (1.0F - age) * (1.0F - age);
		int alpha = Math.round(230 * (1.0F - age));
		switch (this.played) {
			case HIT -> {
				float chest = feet - size * 1.3F;
				float r = size * (0.3F + ease * 0.9F);
				Ui.ellipse(graphics, cx, chest, r, r * tilt, 1.2F + 1.5F * (1.0F - age), half, Ui.withAlpha(rgb, alpha));
				Ui.ellipse(graphics, cx, chest, r * 1.15F, r * 1.15F * tilt, 3.5F, half, Ui.withAlpha(rgb, alpha / 4));
				if (half == 2) {
					for (int i = 0; i < 8; i++) {
						float a = i * Mth.TWO_PI / 8.0F + 0.3F;
						float inner = size * (0.25F + ease * 0.5F);
						float outer = size * (0.35F + ease * 0.75F);
						Ui.stroke(graphics, cx + Mth.cos(a) * inner, chest + Mth.sin(a) * inner * 0.8F, cx + Mth.cos(a) * outer,
								chest + Mth.sin(a) * outer * 0.8F, 0.7F, Ui.withAlpha(Ui.mix(rgb, 0xFFFFFF, 0.5F) & 0xFFFFFF, alpha));
					}
				}
			}
			case KILL -> {
				float r = size * (0.5F + ease * 0.9F);
				if (half == 2) {
					float middle = feet - size * 0.9F;
					Ui.ellipse(graphics, cx, middle, r, r, 1.0F + 1.5F * (1.0F - age), 0, Ui.withAlpha(rgb, alpha / 2));
					Ui.ellipse(graphics, cx, middle, r * 0.93F, r * 0.93F, 0.7F, 1, Ui.withAlpha(0xFFFFFF, alpha / 3));
				}
				for (int k = 0; k < 2; k++) {
					float rr = size * (0.4F + Mth.clamp(ease * 1.4F - k * 0.3F, 0.0F, 1.0F) * 1.2F);
					Ui.ellipse(graphics, cx, feet, rr, rr * tilt, 1.5F, half, Ui.withAlpha(rgb, alpha / (k + 1)));
				}
			}
			case MACE -> {
				for (int k = 0; k < 3; k++) {
					float t = Mth.clamp(ease * 1.3F - k * 0.15F, 0.0F, 1.0F);
					float rr = size * (0.3F + t * 1.3F);
					Ui.ellipse(graphics, cx, feet, rr, rr * tilt, 2.5F - k * 0.6F, half, Ui.withAlpha(rgb, Math.round(alpha * (1.0F - k * 0.25F))));
				}
				if (half == 2) {
					for (int i = 0; i < 7; i++) {
						float a = i * Mth.TWO_PI / 7.0F + 0.5F;
						float len = size * (0.45F + 0.5F * ease) * (0.7F + 0.3F * Mth.sin(i * 2.3F));
						Ui.stroke(graphics, cx, feet, cx + Mth.cos(a) * len, feet + Mth.sin(a) * len * tilt, 0.7F, Ui.withAlpha(0x2A2218, alpha));
					}
				}
			}
		}
	}

	/** The real player render with a chosen yaw and pitch (vanilla's inventory version only follows the mouse). */
	private static void renderModel(GuiGraphics graphics, LivingEntity entity, int x0, int y0, int x1, int y1, int size, float yaw, float pitch,
			float partialTick, boolean hurt) {
		EntityRenderer<? super LivingEntity, ?> renderer = net.minecraft.client.Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(entity);
		EntityRenderState state = renderer.createRenderState(entity, partialTick); // live age, so wings and halo animate
		state.lightCoords = 15728880;
		state.shadowPieces.clear();
		state.outlineColor = 0;
		if (state instanceof LivingEntityRenderState living) {
			living.bodyRot = 180.0F + yaw;
			living.yRot = 0.0F;
			living.xRot = 0.0F;
			living.boundingBoxWidth /= living.scale;
			living.boundingBoxHeight /= living.scale;
			living.scale = 1.0F;
			living.hasRedOverlay = hurt;
		}
		Quaternionf camera = new Quaternionf().rotateX(pitch * Mth.DEG_TO_RAD);
		Quaternionf pose = new Quaternionf().rotateZ((float) Math.PI).mul(camera);
		Vector3f offset = new Vector3f(0.0F, state.boundingBoxHeight / 2.0F + 0.0625F, 0.0F);
		graphics.submitEntityRenderState(state, size, offset, pose, camera, x0, y0, x1, y1);
	}

	// ---- input ----

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
		boolean right = event.button() == GLFW.GLFW_MOUSE_BUTTON_RIGHT;
		// last added wins: small controls sit on top of the cards they belong to
		for (int i = this.hits.size() - 1; i >= 0; i--) {
			Hit hit = this.hits.get(i);
			if (hit.contains(event.x(), event.y())) {
				Runnable action = right ? hit.right() : hit.left();
				if (action != null) {
					action.run();
					ClientConfig.save();
					return true;
				}
				if (!right) {
					return true;
				}
			}
		}
		if (event.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT && event.x() >= this.stageX0 && event.x() < this.stageX1) {
			this.dragging = true;
			this.yawVelocity = 0.0F;
			return true;
		}
		return super.mouseClicked(event, doubled);
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent event, double deltaX, double deltaY) {
		if (this.dragging) {
			this.yaw += (float) deltaX * 1.6F;
			this.dragAccum += (float) deltaX * 1.6F;
			this.pitchTarget = Mth.clamp(this.pitchTarget - (float) deltaY * 1.2F, -60.0F, 60.0F);
			this.pitch = this.pitchTarget;
			return true;
		}
		return super.mouseDragged(event, deltaX, deltaY);
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		this.dragging = false;
		return super.mouseReleased(event);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		this.zoomTarget = Mth.clamp(this.zoomTarget + (float) scrollY * 0.12F, 0.5F, 2.2F);
		return true;
	}

	@Override
	public void onClose() {
		ClientConfig.save();
		this.minecraft.setScreen(this.parent);
	}

	// ---- icons, drawn around (cx, cy) in a box about 22 units wide ----

	private static void beanieIcon(GuiGraphics g, float cx, float cy, int color) {
		Ui.ellipse(g, cx, cy + 2.0F, 7.0F, 7.0F, 0.0F, 1, color);
		Ui.round(g, Math.round(cx - 8), Math.round(cy + 1), 16, 4, 2.0F, Ui.mix(color, 0xFF000000, 0.25F));
		Ui.dot(g, cx, cy - 6.0F, 2.3F, Ui.mix(color, 0xFFFFFFFF, 0.4F));
	}

	private static void scarfIcon(GuiGraphics g, float cx, float cy, int color) {
		Ui.ellipse(g, cx, cy - 3.0F, 6.5F, 3.0F, 2.2F, 0, color);
		Ui.round(g, Math.round(cx - 4), Math.round(cy - 1), 3, 9, 1.0F, color);
		Ui.round(g, Math.round(cx), Math.round(cy - 1), 3, 7, 1.0F, Ui.mix(color, 0xFF000000, 0.25F));
	}

	private static void crystalWingsIcon(GuiGraphics g, float cx, float cy, int color) {
		for (int side = -1; side <= 1; side += 2) {
			for (int i = 0; i < 3; i++) {
				float a = -0.7F + i * 0.55F;
				float len = 8.5F - i * 1.5F;
				Ui.stroke(g, cx + side * 1.5F, cy, cx + side * (1.5F + Mth.cos(a) * len), cy + Mth.sin(a) * len, 1.3F, color);
			}
		}
	}

	private static void batWingsIcon(GuiGraphics g, float cx, float cy, int color) {
		for (int side = -1; side <= 1; side += 2) {
			float ex = cx + side * 4.0F;
			float ey = cy - 4.0F;
			Ui.stroke(g, cx + side * 1.0F, cy, ex, ey, 1.0F, color);
			for (int i = 0; i < 3; i++) {
				float tx = cx + side * (9.0F - i * 2.8F);
				float ty = cy - 1.0F + i * 2.8F;
				Ui.stroke(g, ex, ey, tx, ty, 0.7F, color);
				Ui.dot(g, (tx + ex) / 2.0F + side * 0.5F, (ty + ey) / 2.0F + 2.0F, 1.6F, Ui.fade(color, 0.6F));
			}
		}
	}

	private static void haloIcon(GuiGraphics g, float cx, float cy, int color) {
		Ui.ellipse(g, cx, cy - 1.0F, 8.0F, 3.2F, 1.6F, 0, color);
		Ui.dot(g, cx, cy + 5.0F, 2.5F, Ui.fade(color, 0.4F));
	}

	private static void crystalsIcon(GuiGraphics g, float cx, float cy, int color) {
		Ui.diamond(g, cx - 5.0F, cy + 2.0F, 4.0F, 8.0F, color);
		Ui.diamond(g, cx, cy - 3.0F, 5.0F, 10.0F, Ui.mix(color, 0xFFFFFFFF, 0.25F));
		Ui.diamond(g, cx + 5.5F, cy + 2.5F, 4.0F, 7.0F, color);
	}

	private static void trailIcon(GuiGraphics g, float cx, float cy, int color) {
		for (int i = 0; i < 5; i++) {
			Ui.dot(g, cx + 6.0F - i * 3.2F, cy - 4.0F + i * 2.2F, 2.4F - i * 0.35F, Ui.fade(color, 1.0F - i * 0.17F));
		}
	}

	private static void hitIcon(GuiGraphics g, float cx, float cy, int color) {
		Ui.ellipse(g, cx, cy, 4.5F, 4.5F, 1.4F, 0, color);
		for (int i = 0; i < 4; i++) {
			float a = i * Mth.HALF_PI + Mth.PI / 4.0F;
			Ui.stroke(g, cx + Mth.cos(a) * 6.5F, cy + Mth.sin(a) * 6.5F, cx + Mth.cos(a) * 9.0F, cy + Mth.sin(a) * 9.0F, 1.0F, color);
		}
	}

	private static void killIcon(GuiGraphics g, float cx, float cy, int color) {
		Ui.ellipse(g, cx, cy, 8.0F, 8.0F, 1.0F, 0, Ui.fade(color, 0.6F));
		Ui.ellipse(g, cx, cy, 5.0F, 5.0F, 1.4F, 0, color);
		Ui.dot(g, cx, cy, 1.8F, color);
	}

	private static void maceIcon(GuiGraphics g, float cx, float cy, int color) {
		Ui.round(g, Math.round(cx - 1), Math.round(cy - 2), 2, 10, 1.0F, Ui.mix(color, 0xFF000000, 0.3F));
		for (int i = 0; i < 8; i++) {
			float a = i * Mth.TWO_PI / 8.0F;
			Ui.stroke(g, cx, cy - 5.0F, cx + Mth.cos(a) * 6.0F, cy - 5.0F + Mth.sin(a) * 6.0F, 1.0F, color);
		}
		Ui.dot(g, cx, cy - 5.0F, 4.0F, color);
		Ui.ellipse(g, cx, cy + 8.0F, 8.0F, 2.0F, 1.0F, 2, Ui.fade(color, 0.7F));
	}
}
