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

import net.minecraft.client.CameraType;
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
	private Fx.Kind pending;
	private int viewFrames;
	private CameraType previousCamera;
	private boolean previousHideGui;
	private float previousPitch;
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
			new Item("Cape", 2, PreviewScreen::capeIcon, () -> c.cape, () -> c.cape = !c.cape, () -> c.capeColor, v -> c.capeColor = v),
			new Item("Crystal wings", 2, PreviewScreen::crystalWingsIcon, () -> c.wings && c.wingStyle == 0, () -> wings(c, 0),
				() -> c.wingsColor, v -> c.wingsColor = v),
			new Item("Bat wings", 2, PreviewScreen::batWingsIcon, () -> c.wings && c.wingStyle == 1, () -> wings(c, 1),
				() -> c.wingsColor, v -> c.wingsColor = v),
			new Item("Shadow wings", 2, PreviewScreen::shadowWingsIcon, () -> c.wings && c.wingStyle == 2, () -> wings(c, 2),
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
		if (!this.worldView()) {
			graphics.fillGradient(0, 0, this.width, this.height, 0x99000000, 0xC0000000);
		}
	}

	/** Effect tabs show your real body through the middle, seen from the front, so effects play for real on you. */
	private boolean worldView() {
		return category >= FIRST_EFFECT && this.minecraft != null && this.minecraft.player != null;
	}

	private void applyView() {
		var options = this.minecraft.options;
		if (this.worldView() && this.previousCamera == null) {
			this.previousCamera = options.getCameraType();
			this.previousHideGui = options.hideGui;
			this.previousPitch = this.minecraft.player.getXRot();
			options.setCameraType(CameraType.THIRD_PERSON_FRONT);
			options.hideGui = true; // no HUD over your body
			this.minecraft.player.setXRot(0.0F); // straight on, not from below or above
			this.viewFrames = 0;
		} else if (!this.worldView()) {
			this.restoreView();
		}
		this.viewFrames++;
	}

	private void restoreView() {
		if (this.previousCamera != null) {
			this.minecraft.options.setCameraType(this.previousCamera);
			this.minecraft.options.hideGui = this.previousHideGui;
			if (this.minecraft.player != null) {
				this.minecraft.player.setXRot(this.previousPitch);
			}
			this.previousCamera = null;
		}
	}

	@Override
	public void removed() {
		this.restoreView();
		super.removed();
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		long now = System.nanoTime();
		float dt = Mth.clamp((now - this.lastFrame) / 1.0E9F, 0.0F, 0.1F);
		this.lastFrame = now;
		this.animate(dt);
		this.applyView();
		if (this.pending != null && (this.viewFrames > 3 || !this.worldView())) {
			// once the camera has moved round, so the effect faces the right way
			Fx.preview(this.pending);
			this.pending = null;
		}
		this.hits.clear();
		super.render(graphics, mouseX, mouseY, partialTick);

		int accent = 0xFF000000 | ClientConfig.get().accent;
		int pw = Math.min(this.width - 16, 560);
		int ph = Math.min(this.height - 16, 300);
		int px = (this.width - pw) / 2;
		int top = (this.height - ph) / 2;
		int bottom = top + ph;
		// the sides are as wide as each other, so the middle (and your body in the effect tabs) is centered
		int side = Math.min(180, pw * 32 / 100);
		int lx = px;
		int rx = px + pw - side;
		int cx0 = lx + side + GAP;
		int cx1 = rx - GAP;
		this.left(graphics, lx, top, side, bottom, accent, mouseX, mouseY);
		this.stage(graphics, cx0, top, cx1, bottom, accent, mouseX, mouseY, partialTick);
		if (category < FIRST_EFFECT) {
			this.cosmeticCards(graphics, rx, top, side, bottom, accent, mouseX, mouseY);
		} else {
			this.styleCards(graphics, rx, top, side, bottom, mouseX, mouseY);
		}
		this.closeButton(graphics, rx + side - 13, top + 12, mouseX, mouseY);
	}

	private static void column(GuiGraphics graphics, int x, int y, int w, int h) {
		Ui.surface(graphics, x, y, w, h, 10.0F, Ui.withAlpha(0x101116, Math.round(255 * Math.max(0.96F, HudMenuScreen.menuOpacity()))));
		Ui.outlineRound(graphics, x, y, w, h, 10.0F, 0x12FFFFFF);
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
		Ui.text(graphics, Ui.bold("Wardrobe"), x + 10, y + 10, Ui.TEXT);
		Ui.text(graphics, Ui.caption("Only you can see cosmetics"), x + 10, y + 22, SUBTLE);
		int py = y + 36;
		if (this.minecraft.player != null) {
			Ui.round(graphics, x + 4, py, w - 8, 28, 7.0F, 0x10FFFFFF);
			PlayerFaceRenderer.draw(graphics, this.minecraft.player.getSkin(), x + 9, py + 5, 18);
			Ui.text(graphics, Ui.fit(Ui::medium, this.minecraft.player.getGameProfile().name(), w - 40), x + 33, py + 5, Ui.TEXT);
			Ui.text(graphics, Ui.caption(this.worn() + " worn"), x + 33, py + 16, SUBTLE);
		}
		int ry = py + 36;
		int row = Mth.clamp((bottom - ry - 30) / CATEGORIES.length, 12, 18);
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
		Ui.text(graphics, Ui.caption("Click to wear or take off"), x + 10, y + 9, SUBTLE);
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
		Ui.text(graphics, Ui.caption("Pick a style to play it"), x + 10, y + 9, SUBTLE);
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
			Icon icon = i == 0 ? null : styleIcon(effect.kind(), i);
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
		category = Mth.clamp(value, 0, CATEGORIES.length - 1);
	}

	public void play(Fx.Kind kind) {
		this.pending = kind;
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

	// ---- middle: the stage, with your skin (or your real body for effects) and what you are wearing ----

	private void stage(GuiGraphics graphics, int x0, int y0, int x1, int y1, int accent, int mouseX, int mouseY, float partialTick) {
		boolean world = this.worldView();
		int barY = y1 - 36;
		int my0 = y0 + 24;
		int my1 = barY - 12;
		int cx = (x0 + x1) / 2;
		int cy = (my0 + my1) / 2;
		if (world) {
			// a window onto the world: you, seen from the front, with the effect playing on you
			Ui.outlineRound(graphics, x0, y0, x1 - x0, y1 - y0, 10.0F, 0x30FFFFFF);
			Ui.round(graphics, x0 + 6, y0 + 5, Ui.width(Ui.medium(CATEGORIES[category] + " effect")) + 12, 14, 7.0F, 0xB0101116);
			Ui.text(graphics, Ui.medium(CATEGORIES[category] + " effect"), x0 + 12, y0 + 8, Ui.TEXT);
			this.stageX0 = this.stageX1 = 0;
		} else {
			column(graphics, x0, y0, x1 - x0, y1 - y0);
			Ui.text(graphics, Ui.medium(CATEGORIES[category]), x0 + 10, y0 + 8, Ui.TEXT);
			// view controls, top right
			int bx = x1 - 8 - Ui.width(Ui.medium("Reset")) - 14;
			this.pill(graphics, "reset", bx, y0 + 6, "Reset", false, accent, mouseX, mouseY, () -> {
				this.yawVelocity = 0.0F;
				this.yaw = 25.0F;
				this.pitchTarget = -8.0F;
				this.zoomTarget = 1.0F;
			});
			bx -= Ui.width(Ui.medium("Spin")) + 14 + 4;
			this.pill(graphics, "spin", bx, y0 + 6, "Spin", spin, accent, mouseX, mouseY, () -> spin = !spin);
			this.stageX0 = x0;
			this.stageY0 = my0;
			this.stageX1 = x1;
			this.stageY1 = barY;
			float size = Math.min(x1 - x0, my1 - my0) * 0.35F * this.zoom;
			float feet = cy + 0.96F * size;
			float tilt = 0.18F + Math.abs(Mth.sin(this.pitch * Mth.DEG_TO_RAD)) * 0.8F;
			// a soft round floor shadow
			for (int i = 0; i < 4; i++) {
				float r = size * (0.75F - i * 0.14F);
				Ui.ellipse(graphics, cx, feet, r, r * tilt, 0.0F, 0, 0x1A000000);
			}
			if (this.minecraft.player != null) {
				graphics.enableScissor(x0 + 1, my0, x1 - 1, barY - 2);
				renderModel(graphics, this.minecraft.player, x0, my0, x1, my1, Math.round(size), this.yaw, this.pitch, partialTick);
				graphics.disableScissor();
			}
			this.arrow(graphics, x0 + 8, cy, true, mouseX, mouseY, () -> this.yawVelocity -= 200.0F);
			this.arrow(graphics, x1 - 26, cy, false, mouseX, mouseY, () -> this.yawVelocity += 200.0F);
			Component hint = Ui.caption("Drag to spin, scroll to zoom");
			Ui.text(graphics, hint, cx - Ui.width(hint) / 2, barY - 11, 0xFF5C6070);
		}

		// what you are wearing (or the effect style), and one action
		int bw = x1 - x0 - 16;
		int bx0 = x0 + 8;
		Ui.round(graphics, bx0, barY, bw, 28, 7.0F, world ? 0xD0101116 : 0x40000000);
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
			label = "Style";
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

	/** The real player render with a chosen yaw and pitch (vanilla's inventory version only follows the mouse). */
	private static void renderModel(GuiGraphics graphics, LivingEntity entity, int x0, int y0, int x1, int y1, int size, float yaw, float pitch,
			float partialTick) {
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
			living.hasRedOverlay = false;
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

	private static void capeIcon(GuiGraphics g, float cx, float cy, int color) {
		int x = Math.round(cx - 5);
		int y = Math.round(cy - 7);
		Ui.round(g, x - 1, y, 12, 2, 1.0F, Ui.mix(color, 0xFF000000, 0.3F));
		Ui.round(g, x, y + 1, 10, 13, 1.0F, color);
		// checkered gold hem
		for (int i = 0; i < 5; i++) {
			Ui.round(g, x + i * 2, y + 12, 2, 2, 0.0F, (i & 1) == 0 ? 0xFFF2C14E : 0xFF1C1A18);
		}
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

	private static void shadowWingsIcon(GuiGraphics g, float cx, float cy, int color) {
		for (int side = -1; side <= 1; side += 2) {
			for (int i = 0; i < 4; i++) {
				float a = -0.75F + i * 0.45F;
				float len = 10.0F - i * 1.6F;
				float ex = cx + side * (1.5F + Mth.cos(a) * len);
				float ey = cy + Mth.sin(a) * len;
				Ui.stroke(g, cx + side * 1.5F, cy, ex, ey, 2.2F, 0xFF1C1C22);
				Ui.stroke(g, cx + side * (1.5F + Mth.cos(a) * len * 0.25F), cy + Mth.sin(a) * len * 0.25F, cx + side * (1.5F + Mth.cos(a) * len * 0.85F), cy + Mth.sin(a) * len * 0.85F, 0.6F, color);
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

	/** A small picture of each effect style, so the cards tell them apart. */
	private static Icon styleIcon(Fx.Kind kind, int style) {
		return switch (kind) {
			case HIT -> switch (style) {
				case 2 -> (g, cx, cy, c) -> { // spark
					for (int i = 0; i < 8; i++) {
						float a = i * Mth.TWO_PI / 8.0F + 0.2F;
						float len = i % 2 == 0 ? 9.0F : 5.5F;
						Ui.stroke(g, cx + Mth.cos(a) * 2.0F, cy + Mth.sin(a) * 2.0F, cx + Mth.cos(a) * len, cy + Mth.sin(a) * len, 1.0F, c);
					}
					Ui.dot(g, cx, cy, 2.2F, 0xFFFFFFFF);
				};
				case 3 -> (g, cx, cy, c) -> { // shockwave
					Ui.ellipse(g, cx, cy + 2.0F, 10.0F, 3.0F, 1.3F, 0, c);
					Ui.ellipse(g, cx, cy + 2.0F, 6.0F, 1.8F, 1.0F, 0, Ui.fade(c, 0.6F));
					Ui.dot(g, cx, cy - 4.0F, 2.0F, c);
				};
				case 4 -> (g, cx, cy, c) -> { // bloom
					Ui.dot(g, cx, cy, 6.5F, Ui.fade(c, 0.35F));
					Ui.dot(g, cx, cy, 3.5F, Ui.mix(c, 0xFFFFFFFF, 0.6F));
					for (int i = 0; i < 4; i++) {
						float a = i * Mth.HALF_PI + 0.4F;
						Ui.stroke(g, cx - Mth.cos(a) * 10.0F, cy - Mth.sin(a) * 10.0F, cx + Mth.cos(a) * 10.0F, cy + Mth.sin(a) * 10.0F, 0.5F, Ui.fade(c, 0.7F));
					}
				};
				case 5 -> (g, cx, cy, c) -> { // soul
					for (int i = 0; i < 9; i++) {
						float f = i / 8.0F;
						float x = cx + Mth.sin(f * Mth.TWO_PI * 1.2F) * 6.0F * (1.0F - f * 0.4F);
						Ui.dot(g, x, cy + 8.0F - f * 16.0F, 1.0F + f * 1.4F, Ui.fade(Ui.mix(c, 0xFF9FF5FF, 0.6F), 0.4F + f * 0.6F));
					}
				};
				case 6 -> (g, cx, cy, c) -> { // slash
					Ui.ellipse(g, cx - 2.0F, cy + 1.0F, 9.0F, 7.0F, 1.6F, 1, c);
					Ui.ellipse(g, cx + 2.0F, cy - 1.0F, 8.0F, 6.0F, 1.2F, 2, Ui.mix(c, 0xFF6BE4FF, 0.7F));
				};
				case 7 -> (g, cx, cy, c) -> { // ember: red bloom, white ring, orange embers
					Ui.dot(g, cx, cy, 6.5F, 0x59FF3355);
					Ui.dot(g, cx, cy, 3.0F, 0xFFFFD6DE);
					Ui.ellipse(g, cx, cy, 7.5F, 7.5F, 0.8F, 0, 0xCCFFFFFF);
					float[][] embers = {{-9.0F, -5.0F, 1.6F}, {8.0F, -7.0F, 1.2F}, {10.0F, 4.0F, 1.8F}, {-7.0F, 7.0F, 1.3F}, {2.0F, -10.0F, 1.1F}};
					for (float[] e : embers) {
						Ui.dot(g, cx + e[0], cy + e[1], e[2] + 1.2F, 0x40FF7A2E);
						Ui.dot(g, cx + e[0], cy + e[1], e[2], 0xFFFF9A4A);
					}
				};
				default -> (g, cx, cy, c) -> { // ring
					Ui.ellipse(g, cx, cy, 8.0F, 8.0F, 1.6F, 0, c);
					Ui.dot(g, cx, cy, 2.5F, Ui.fade(c, 0.5F));
				};
			};
			case KILL -> switch (style) {
				case 2 -> (g, cx, cy, c) -> { // light beam
					Ui.round(g, Math.round(cx - 2), Math.round(cy - 11), 4, 18, 2.0F, Ui.mix(c, 0xFFFFFFFF, 0.6F));
					Ui.ellipse(g, cx, cy + 8.0F, 9.0F, 2.5F, 1.2F, 0, c);
				};
				case 3 -> (g, cx, cy, c) -> { // shatter
					Ui.diamond(g, cx - 5.0F, cy - 2.0F, 5.0F, 8.0F, c);
					Ui.diamond(g, cx + 4.0F, cy - 5.0F, 4.0F, 6.0F, Ui.mix(c, 0xFF6BE4FF, 0.7F));
					Ui.diamond(g, cx + 3.0F, cy + 5.0F, 5.0F, 7.0F, Ui.fade(c, 0.7F));
				};
				case 4 -> (g, cx, cy, c) -> { // red mist: a red column in a cloud
					Ui.dot(g, cx - 4.0F, cy + 1.0F, 7.0F, 0x40E0343F);
					Ui.dot(g, cx + 5.0F, cy - 2.0F, 6.0F, 0x40E0343F);
					Ui.round(g, Math.round(cx - 3), Math.round(cy - 11), 6, 20, 2.0F, 0x99FF4A5A);
					Ui.round(g, Math.round(cx - 1), Math.round(cy - 11), 2, 20, 1.0F, 0xFFFFD6DE);
				};
				default -> PreviewScreen::killIcon; // liquid glass bubble
			};
			case MACE -> switch (style) {
				case 2 -> (g, cx, cy, c) -> { // crack
					for (int i = 0; i < 5; i++) {
						float a = i * Mth.TWO_PI / 5.0F + 0.3F;
						float mx = cx + Mth.cos(a) * 5.0F;
						float my = cy + Mth.sin(a) * 2.5F + 2.0F;
						Ui.stroke(g, cx, cy + 2.0F, mx, my, 1.0F, c);
						Ui.stroke(g, mx, my, mx + Mth.cos(a + 0.6F) * 5.0F, my + Mth.sin(a + 0.6F) * 2.5F, 0.8F, c);
					}
				};
				case 3 -> (g, cx, cy, c) -> { // gold slam
					Ui.round(g, Math.round(cx - 2), Math.round(cy - 10), 4, 16, 2.0F, c);
					Ui.ellipse(g, cx, cy + 7.0F, 10.0F, 3.0F, 1.3F, 0, c);
				};
				default -> (g, cx, cy, c) -> { // smash
					Ui.ellipse(g, cx, cy + 3.0F, 10.0F, 3.0F, 1.4F, 0, c);
					Ui.ellipse(g, cx, cy + 3.0F, 5.5F, 1.7F, 1.0F, 0, Ui.fade(c, 0.6F));
					Ui.dot(g, cx, cy - 4.0F, 3.0F, c);
				};
			};
		};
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
