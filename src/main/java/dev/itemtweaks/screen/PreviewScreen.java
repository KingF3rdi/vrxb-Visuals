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
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.player.AbstractClientPlayer;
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
 * The wardrobe, in three columns: your profile and the categories on the left, your own skin in the middle (spin it,
 * zoom it, it keeps turning a little when you let go) with what you are wearing underneath, and the items of the
 * category as cards on the right. The model is the real player render with the cosmetics layer, so what you see is
 * what you get in game. Effects play on the model and in the world in front of you.
 */
public final class PreviewScreen extends Screen {
	private static final String[] CATEGORIES = {"All", "Head", "Body", "Extras", "Hit", "Kill", "Mace"};
	private static final int FIRST_EFFECT = 4;
	private static final int GAP = 6;
	private static final int SUBTLE = 0xFF8E93A0;
	private static final int CARD = 0xFF181A21;
	private static int category;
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
	private boolean dragging;
	private long lastFrame = System.nanoTime();
	private Fx.Kind played;
	private long playedAt;
	// the stage, for dragging and zooming
	private int stageX0;
	private int stageY0;
	private int stageX1;
	private int stageY1;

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

	/** slot: 1 head, 2 body, 3 extras (the category it shows up in besides "All"). */
	private record Item(String name, int slot, Icon icon, BooleanSupplier on, Runnable toggle, IntSupplier color, IntConsumer setColor) {
	}

	private record Effect(String name, Icon icon, Fx.Kind kind, String[] styles, IntSupplier get, IntConsumer set) {
	}

	private static List<Item> cosmetics() {
		ClientConfig c = ClientConfig.get();
		return List.of(
			new Item("Beanie", 1, PreviewScreen::beanieIcon, () -> c.hat, () -> c.hat = !c.hat, () -> c.hatColor, v -> c.hatColor = v),
			new Item("Halo", 1, PreviewScreen::haloIcon, () -> c.halo, () -> c.halo = !c.halo, () -> c.haloColor, v -> c.haloColor = v),
			new Item("Scarf", 2, PreviewScreen::scarfIcon, () -> c.scarf, () -> c.scarf = !c.scarf, () -> c.scarfColor, v -> c.scarfColor = v),
			new Item("Crystal wings", 2, PreviewScreen::crystalWingsIcon, () -> c.wings && c.wingStyle == 0, () -> wings(c, 0),
				() -> c.wingsColor, v -> c.wingsColor = v),
			new Item("Bat wings", 2, PreviewScreen::batWingsIcon, () -> c.wings && c.wingStyle == 1, () -> wings(c, 1),
				() -> c.wingsColor, v -> c.wingsColor = v),
			new Item("Crystals", 3, PreviewScreen::crystalsIcon, () -> c.crystals, () -> c.crystals = !c.crystals,
				() -> c.crystalsColor, v -> c.crystalsColor = v),
			new Item("Trail", 3, PreviewScreen::trailIcon, () -> c.trail, () -> c.trail = !c.trail, null, null)
		);
	}

	private static List<Item> shown() {
		List<Item> items = new ArrayList<>();
		for (Item item : cosmetics()) {
			if (category == 0 || item.slot() == category) {
				items.add(item);
			}
		}
		return items;
	}

	private static Effect effect() {
		ClientConfig c = ClientConfig.get();
		return switch (category) {
			case 4 -> new Effect("Hit", PreviewScreen::hitIcon, Fx.Kind.HIT, Fx.HITS, () -> c.hitEffect, v -> c.hitEffect = v);
			case 5 -> new Effect("Kill", PreviewScreen::killIcon, Fx.Kind.KILL, Fx.KILLS, () -> c.killEffect, v -> c.killEffect = v);
			default -> new Effect("Mace", PreviewScreen::maceIcon, Fx.Kind.MACE, Fx.MACES, () -> c.maceEffect, v -> c.maceEffect = v);
		};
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

	@Override
	public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		graphics.fillGradient(0, 0, this.width, this.height, 0x99000000, 0xC0000000);
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		long now = System.nanoTime();
		float dt = Mth.clamp((now - this.lastFrame) / 1.0E9F, 0.0F, 0.1F);
		this.lastFrame = now;
		this.animate(dt);
		this.hits.clear();
		super.render(graphics, mouseX, mouseY, partialTick);

		int accent = 0xFF000000 | ClientConfig.get().accent;
		int pw = Math.min(this.width - 16, 540);
		int ph = Math.min(this.height - 16, 300);
		int px = (this.width - pw) / 2;
		int py = (this.height - ph) / 2;
		Ui.surface(graphics, px, py, pw, ph, 10.0F, Ui.withAlpha(0x101116, Math.round(255 * Math.max(0.97F, HudMenuScreen.menuOpacity()))));
		Ui.text(graphics, Ui.bold("Wardrobe"), px + 14, py + 11, Ui.TEXT);
		Component note = Ui.caption("Only you can see cosmetics");
		Ui.text(graphics, note, px + 14 + Ui.width(Ui.bold("Wardrobe")) + 8, py + 13, SUBTLE);
		this.closeButton(graphics, px + pw - 16, py + 15, mouseX, mouseY);

		int top = py + 30;
		int bottom = py + ph - 8;
		int lx = px + 8;
		int lw = 100;
		int rw = Math.min(196, pw * 36 / 100);
		int rx = px + pw - 8 - rw;
		int cx0 = lx + lw + GAP;
		int cx1 = rx - GAP;
		this.left(graphics, lx, top, lw, bottom, accent, mouseX, mouseY);
		this.stage(graphics, cx0, top, cx1, bottom, accent, mouseX, mouseY, partialTick);
		if (category < FIRST_EFFECT) {
			this.cosmeticCards(graphics, rx, top, rw, bottom, accent, mouseX, mouseY);
		} else {
			this.styleCards(graphics, rx, top, rw, bottom, mouseX, mouseY);
		}
	}

	private static void column(GuiGraphics graphics, int x, int y, int w, int h) {
		Ui.round(graphics, x, y, w, h, 8.0F, 0x0CFFFFFF);
		Ui.outlineRound(graphics, x, y, w, h, 8.0F, 0x12FFFFFF);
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

	// ---- left: profile and categories ----

	private void left(GuiGraphics graphics, int x, int y, int w, int bottom, int accent, int mouseX, int mouseY) {
		column(graphics, x, y, w, bottom - y);
		if (this.minecraft.player != null) {
			PlayerFaceRenderer.draw(graphics, this.minecraft.player.getSkin(), x + 7, y + 7, 18);
			Ui.text(graphics, Ui.fit(Ui::medium, this.minecraft.player.getGameProfile().name(), w - 36), x + 30, y + 8, Ui.TEXT);
			Ui.text(graphics, Ui.caption(this.worn() + " worn"), x + 30, y + 18, SUBTLE);
		}
		int row = Mth.clamp((bottom - y - 52) / (CATEGORIES.length + 1), 12, 18);
		int ry = y + 34;
		for (int i = 0; i < CATEGORIES.length; i++) {
			if (i == 0 || i == FIRST_EFFECT) {
				Ui.text(graphics, Ui.caption(i == 0 ? "COSMETICS" : "EFFECTS"), x + 10, ry + (i == 0 ? 0 : 4), 0xFF5C6070);
				ry += i == 0 ? 10 : 14;
			}
			boolean active = category == i;
			float h = this.hovered("cat" + i, over(mouseX, mouseY, x + 4, ry, w - 8, row - 2));
			if (active) {
				Ui.round(graphics, x + 4, ry, w - 8, row - 2, (row - 2) / 2.0F, Ui.withAlpha(accent & 0xFFFFFF, 70));
			} else if (h > 0.02F) {
				Ui.round(graphics, x + 4, ry, w - 8, row - 2, (row - 2) / 2.0F, Ui.withAlpha(0xFFFFFF, Math.round(20 * h)));
			}
			Ui.text(graphics, Ui.medium(CATEGORIES[i]), x + 12, ry + (row - 2 - 8) / 2, active ? Ui.TEXT : Ui.mix(SUBTLE, Ui.TEXT, h));
			if (i >= FIRST_EFFECT) {
				// a small dot when that effect is on
				int value = i == 4 ? ClientConfig.get().hitEffect : i == 5 ? ClientConfig.get().killEffect : ClientConfig.get().maceEffect;
				if (value > 0) {
					Ui.dot(graphics, x + w - 13, ry + (row - 2) / 2.0F, 2.0F, i == 6 ? 0xFFFFD45A : 0xFF000000 | ClientConfig.get().effectColor);
				}
			}
			int index = i;
			this.hits.add(new Hit(x + 4, ry, w - 8, row - 2, () -> {
				category = index;
				if (index >= FIRST_EFFECT) {
					this.play(effect().kind());
				}
			}, null));
			ry += row;
		}
	}

	private int worn() {
		int count = 0;
		for (Item item : cosmetics()) {
			count += item.on().getAsBoolean() ? 1 : 0;
		}
		return count;
	}

	// ---- right: item cards ----

	private void cosmeticCards(GuiGraphics graphics, int x, int y, int w, int bottom, int accent, int mouseX, int mouseY) {
		column(graphics, x, y, w, bottom - y);
		Ui.text(graphics, Ui.caption("Click to wear, again to take off"), x + 8, y + 8, SUBTLE);
		List<Item> items = shown();
		int cols = 2;
		int rows = (items.size() + cols - 1) / cols;
		int gy = y + 22;
		int cw = (w - 16 - GAP) / cols;
		int ch = Mth.clamp((bottom - 8 - gy - GAP * (rows - 1)) / rows, 40, 66);
		for (int i = 0; i < items.size(); i++) {
			Item item = items.get(i);
			int cx = x + 8 + (i % cols) * (cw + GAP);
			int cy = gy + (i / cols) * (ch + GAP);
			boolean on = item.on().getAsBoolean();
			int tint = item.color() != null ? 0xFF000000 | item.color().getAsInt() : accent;
			String status = on ? "Wearing" : "Wear";
			this.card(graphics, "c" + item.name(), cx, cy, cw, ch, on, tint, item.icon(), item.name(), status, mouseX, mouseY);
			this.hits.add(new Hit(cx, cy, cw, ch, item.toggle(), null));
			if (item.color() != null) {
				// the color, click to step through the swatches (right click goes back)
				float dx = cx + cw - 9.0F;
				float dy = cy + 9.0F;
				boolean overDot = over(mouseX, mouseY, Math.round(dx) - 6, Math.round(dy) - 6, 12, 12);
				Ui.dot(graphics, dx, dy, overDot ? 4.5F : 4.0F, 0xFF0B0D12);
				Ui.dot(graphics, dx, dy, overDot ? 3.5F : 3.0F, tint);
				IntSupplier get = item.color();
				IntConsumer set = item.setColor();
				// added after the card, so the dot wins the click
				this.hits.add(new Hit(Math.round(dx) - 6, Math.round(dy) - 6, 12, 12, () -> set.accept(step(get.getAsInt(), 1)),
						() -> set.accept(step(get.getAsInt(), -1))));
			}
		}
	}

	private void styleCards(GuiGraphics graphics, int x, int y, int w, int bottom, int mouseX, int mouseY) {
		column(graphics, x, y, w, bottom - y);
		Ui.text(graphics, Ui.caption("Pick a style, it plays on you"), x + 8, y + 8, SUBTLE);
		ClientConfig c = ClientConfig.get();
		Effect effect = effect();
		String[] styles = effect.styles();
		int selected = Math.floorMod(effect.get().getAsInt(), styles.length);
		int tint = effect.kind() == Fx.Kind.MACE ? 0xFFFFD45A : 0xFF000000 | c.effectColor;
		int cols = 2;
		int rows = (styles.length + cols - 1) / cols;
		int gy = y + 22;
		int swatchY = bottom - 26;
		int cw = (w - 16 - GAP) / cols;
		int ch = Mth.clamp((swatchY - 6 - gy - GAP * (rows - 1)) / rows, 30, 66);
		for (int i = 0; i < styles.length; i++) {
			int cx = x + 8 + (i % cols) * (cw + GAP);
			int cy = gy + (i / cols) * (ch + GAP);
			boolean on = i == selected;
			Icon icon = i == 0 ? null : effect.icon();
			this.card(graphics, "s" + effect.name() + i, cx, cy, cw, ch, on, tint, icon, styles[i], on ? "Selected" : null, mouseX, mouseY);
			int value = i;
			this.hits.add(new Hit(cx, cy, cw, ch, () -> {
				effect.set().accept(value);
				this.play(effect.kind());
			}, null));
		}
		// effect color
		Ui.text(graphics, Ui.caption("Color"), x + 8, swatchY + 4, SUBTLE);
		int[] swatches = ClientScreen.SWATCHES;
		float sx0 = x + 38;
		float step = (x + w - 8 - sx0) / swatches.length;
		for (int i = 0; i < swatches.length; i++) {
			float sx = sx0 + step * (i + 0.5F);
			boolean chosen = swatches[i] == (c.effectColor & 0xFFFFFF);
			boolean overDot = over(mouseX, mouseY, Math.round(sx - 6), swatchY, 12, 16);
			if (chosen) {
				Ui.dot(graphics, sx, swatchY + 8, 6.5F, 0xFFFFFFFF);
			}
			Ui.dot(graphics, sx, swatchY + 8, chosen ? 5.0F : overDot ? 5.5F : 4.5F, 0xFF000000 | swatches[i]);
			int value = swatches[i];
			this.hits.add(new Hit(Math.round(sx - 6), swatchY, 12, 16, () -> {
				c.effectColor = value;
				this.play(effect.kind());
			}, null));
		}
	}

	/** One card: the icon big in the middle, the name under it, and a status line. */
	private void card(GuiGraphics graphics, String id, int x, int y, int w, int h, boolean on, int tint, Icon icon, String name, String status,
			int mouseX, int mouseY) {
		float hv = this.hovered(id, over(mouseX, mouseY, x, y, w, h));
		int fill = on ? Ui.mix(CARD, tint, 0.16F + 0.06F * hv) : Ui.mix(CARD, 0xFF252832, hv);
		Ui.round(graphics, x, y, w, h, 8.0F, fill);
		Ui.outlineRound(graphics, x, y, w, h, 8.0F, on ? Ui.withAlpha(tint & 0xFFFFFF, 170) : Ui.withAlpha(0xFFFFFF, 14 + Math.round(20 * hv)));
		boolean twoLines = status != null;
		int textH = twoLines ? 22 : 12;
		if (icon != null) {
			float scale = Mth.clamp((h - textH - 6) / 22.0F, 0.8F, 1.6F);
			graphics.pose().pushMatrix();
			graphics.pose().translate(x + w / 2.0F, y + (h - textH) / 2.0F + 2.0F - hv);
			graphics.pose().scale(scale, scale);
			icon.draw(graphics, 0.0F, 0.0F, on ? Ui.mix(tint, 0xFFFFFFFF, 0.2F) : Ui.mix(0xFF6A6E7C, 0xFFB4B8C4, hv));
			graphics.pose().popMatrix();
		}
		Component label = Ui.fit(Ui::medium, name, w - 8);
		int ny = icon == null ? y + (h - 8) / 2 - (twoLines ? 5 : 0) : y + h - textH - 1;
		Ui.text(graphics, label, x + (w - Ui.width(label)) / 2, ny, on ? Ui.TEXT : Ui.mix(0xFFC4C8D2, Ui.TEXT, hv));
		if (twoLines) {
			Component line = Ui.caption(status);
			Ui.text(graphics, line, x + (w - Ui.width(line)) / 2, ny + 11, on ? Ui.mix(tint, 0xFFFFFFFF, 0.35F) : SUBTLE);
		}
	}

	private void arrow(GuiGraphics graphics, int x, int cy, boolean left, int mouseX, int mouseY, Runnable action) {
		float h = this.hovered("a" + x + left, over(mouseX, mouseY, x, cy - 9, 18, 18));
		Ui.dot(graphics, x + 9, cy, 9.0F, Ui.withAlpha(0xFFFFFF, Math.round(14 + 26 * h)));
		float back = left ? x + 10.5F : x + 7.5F;
		float tip = left ? x + 7.5F : x + 10.5F;
		Ui.stroke(graphics, back, cy - 3.0F, tip, cy, 0.8F, 0xFFD6D9E0);
		Ui.stroke(graphics, tip, cy, back, cy + 3.0F, 0.8F, 0xFFD6D9E0);
		this.hits.add(new Hit(x, cy - 9, 18, 18, action, null));
	}

	/** A small rounded button; returns its width. */
	private int pill(GuiGraphics graphics, String id, int x, int y, String text, boolean active, int accent, int mouseX, int mouseY, Runnable action) {
		Component label = Ui.medium(text);
		int w = Ui.width(label) + 14;
		float h = this.hovered(id, over(mouseX, mouseY, x, y, w, 14));
		Ui.round(graphics, x, y, w, 14, 7.0F, active ? Ui.withAlpha(accent & 0xFFFFFF, 80 + Math.round(40 * h))
				: Ui.withAlpha(0xFFFFFF, 16 + Math.round(24 * h)));
		Ui.text(graphics, label, x + 7, y + 3, Ui.mix(0xFFC4C8D2, Ui.TEXT, active ? 1.0F : h));
		this.hits.add(new Hit(x, y, w, 14, action, null));
		return w;
	}

	public static void showTab(int value) {
		category = value == 0 ? 0 : FIRST_EFFECT;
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

	// ---- middle: the stage, with the model, the effect, and what you are wearing ----

	private void stage(GuiGraphics graphics, int x0, int y0, int x1, int y1, int accent, int mouseX, int mouseY, float partialTick) {
		column(graphics, x0, y0, x1 - x0, y1 - y0);
		Ui.text(graphics, Ui.medium(CATEGORIES[category]), x0 + 10, y0 + 8, Ui.TEXT);
		// view controls, top right
		int bx = x1 - 8;
		Component reset = Ui.medium("Reset");
		bx -= Ui.width(reset) + 14;
		this.pill(graphics, "reset", bx, y0 + 6, "Reset", false, accent, mouseX, mouseY, () -> {
			this.yawVelocity = 0.0F;
			this.yaw = 25.0F;
			this.pitchTarget = -8.0F;
			this.zoomTarget = 1.0F;
		});
		bx -= Ui.width(Ui.medium("Spin")) + 14 + 4;
		this.pill(graphics, "spin", bx, y0 + 6, "Spin", spin, accent, mouseX, mouseY, () -> spin = !spin);

		int barY = y1 - 36;
		int my0 = y0 + 24;
		int my1 = barY - 12;
		this.stageX0 = x0;
		this.stageY0 = my0;
		this.stageX1 = x1;
		this.stageY1 = barY;
		LivingEntity player = this.minecraft.player;
		int cx = (x0 + x1) / 2;
		int cy = (my0 + my1) / 2;
		float size = Math.min(x1 - x0, my1 - my0) * 0.35F * this.zoom;
		float feet = cy + 0.96F * size;
		float tilt = 0.18F + Math.abs(Mth.sin(this.pitch * Mth.DEG_TO_RAD)) * 0.8F;
		// a soft round floor shadow
		for (int i = 0; i < 4; i++) {
			float r = size * (0.75F - i * 0.14F);
			Ui.ellipse(graphics, cx, feet, r, r * tilt, 0.0F, 0, 0x1A000000);
		}
		float age = this.played == null ? 1.0F : (System.currentTimeMillis() - this.playedAt) / (this.played == Fx.Kind.KILL ? 1100.0F : 750.0F);
		int color = 0xFFFFFF & (this.played == Fx.Kind.MACE ? 0xFFD45A : ClientConfig.get().effectColor);
		graphics.enableScissor(x0 + 1, my0, x1 - 1, barY - 2);
		if (age < 1.0F) {
			this.effect(graphics, cx, feet, size, tilt, age, color, 1); // far half, behind the model
		}
		if (player != null) {
			renderModel(graphics, player, x0, my0, x1, my1, Math.round(size), this.yaw, this.pitch, partialTick,
					this.played == Fx.Kind.HIT && age < 0.3F);
		}
		if (age < 1.0F) {
			this.effect(graphics, cx, feet, size, tilt, age, color, 2); // near half, in front
		}
		graphics.disableScissor();
		this.arrow(graphics, x0 + 8, cy, true, mouseX, mouseY, () -> this.yawVelocity -= 200.0F);
		this.arrow(graphics, x1 - 26, cy, false, mouseX, mouseY, () -> this.yawVelocity += 200.0F);
		Component hint = Ui.caption("Drag to spin, scroll to zoom");
		Ui.text(graphics, hint, cx - Ui.width(hint) / 2, barY - 11, 0xFF5C6070);

		// what you are wearing (or the effect style), and one action
		int bw = x1 - x0 - 16;
		int bx0 = x0 + 8;
		Ui.round(graphics, bx0, barY, bw, 28, 7.0F, 0x40000000);
		Ui.outlineRound(graphics, bx0, barY, bw, 28, 7.0F, 0x12FFFFFF);
		String label;
		String value;
		String button = null;
		Runnable action = null;
		if (category < FIRST_EFFECT) {
			List<String> names = new ArrayList<>();
			List<Item> worn = new ArrayList<>();
			for (Item item : shown()) {
				if (item.on().getAsBoolean()) {
					names.add(item.name());
					worn.add(item);
				}
			}
			label = category == 0 ? "Wearing" : "Wearing on " + CATEGORIES[category].toLowerCase(java.util.Locale.ROOT);
			value = names.isEmpty() ? "Nothing" : String.join(", ", names);
			if (!worn.isEmpty()) {
				button = "Take off";
				action = () -> worn.forEach(item -> item.toggle().run());
			}
		} else {
			Effect effect = effect();
			label = effect.name() + " effect";
			value = effect.styles()[Math.floorMod(effect.get().getAsInt(), effect.styles().length)];
			button = "Play";
			action = () -> this.play(effect.kind());
		}
		int room = bw - 16;
		if (button != null) {
			int w = Ui.width(Ui.medium(button)) + 14;
			room -= w + 6;
			this.pill(graphics, "bar", bx0 + bw - 7 - w, barY + 7, button, category >= FIRST_EFFECT, accent, mouseX, mouseY, action);
		}
		Ui.text(graphics, Ui.caption(label), bx0 + 8, barY + 5, SUBTLE);
		Ui.text(graphics, Ui.fit(Ui::medium, value, room), bx0 + 8, barY + 15, Ui.TEXT);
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
		if (event.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT && event.x() >= this.stageX0 && event.x() < this.stageX1
				&& event.y() >= this.stageY0 && event.y() < this.stageY1) {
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
