package dev.itemtweaks.screen;

import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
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
 * Try effects and cosmetics on your own skin. The model is the real player render (cosmetics layer included), so
 * what you see is what you get in game. Drag to turn it, scroll to zoom. Effects play in the world in front of
 * you; the "Clear" background leaves the world visible for that.
 */
public final class PreviewScreen extends Screen {
	private static final String[] BACKGROUNDS = {"Clear", "Dark", "Light"};
	private static final int PANEL_W = 176;
	private static int tab;
	private static int background;

	private final Screen parent;
	private float yaw = 25.0F;
	private float pitch = -8.0F;
	private float zoom = 1.0F;
	private boolean spin;
	private boolean dragging;

	public PreviewScreen(Screen parent) {
		super(Component.literal("Preview"));
		this.parent = parent;
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	protected void init() {
		ClientConfig c = ClientConfig.get();
		int x = this.panelX() + 10;
		int y = this.panelY() + 34;
		this.addRenderableWidget(new ThemedButton(x, y, 76, 16, Component.literal("Effects"), b -> this.setTab(0)));
		this.addRenderableWidget(new ThemedButton(x + 80, y, 76, 16, Component.literal("Cosmetics"), b -> this.setTab(1)));
		y += 24;
		if (tab == 0) {
			y = this.cycle(x, y, "Hit", Fx.HITS, () -> c.hitEffect, v -> c.hitEffect = v, Fx.Kind.HIT);
			y = this.cycle(x, y, "Kill", Fx.KILLS, () -> c.killEffect, v -> c.killEffect = v, Fx.Kind.KILL);
			y = this.cycle(x, y, "Mace", Fx.MACES, () -> c.maceEffect, v -> c.maceEffect = v, Fx.Kind.MACE);
			this.addRenderableWidget(new ThemedButton(x, y, 156, 18, Component.literal("Next effect color"), b -> {
				c.effectColor = next(c.effectColor);
				Fx.preview(Fx.Kind.HIT);
			}));
		} else {
			y = this.toggle(x, y, "Hat", () -> c.hat, v -> c.hat = v, () -> c.hatColor = next(c.hatColor));
			y = this.toggle(x, y, "Wings", () -> c.wings, v -> c.wings = v, () -> c.wingsColor = next(c.wingsColor));
			y = this.toggle(x, y, "Halo", () -> c.halo, v -> c.halo = v, () -> c.haloColor = next(c.haloColor));
			y = this.toggle(x, y, "Crystals", () -> c.crystals, v -> c.crystals = v, () -> c.crystalsColor = next(c.crystalsColor));
			y = this.toggle(x, y, "Bat wings", () -> c.wingStyle == 1, v -> c.wingStyle = v ? 1 : 0, null);
			this.toggle(x, y, "Trail", () -> c.trail, v -> c.trail = v, null);
		}
		int by = this.panelY() + this.panelH() - 26;
		this.addRenderableWidget(new ThemedButton(x, by - 22, 76, 18, Component.literal(this.spin ? "Spin: on" : "Spin: off"), b -> {
			this.spin = !this.spin;
			b.setMessage(Component.literal(this.spin ? "Spin: on" : "Spin: off"));
		}));
		this.addRenderableWidget(new ThemedButton(x + 80, by - 22, 76, 18, Component.literal("Reset view"), b -> {
			this.yaw = 25.0F;
			this.pitch = -8.0F;
			this.zoom = 1.0F;
		}));
		this.addRenderableWidget(new ThemedButton(x, by, 76, 18, Component.literal("Bg: " + BACKGROUNDS[background]), b -> {
			background = (background + 1) % BACKGROUNDS.length;
			b.setMessage(Component.literal("Bg: " + BACKGROUNDS[background]));
		}));
		this.addRenderableWidget(new ThemedButton(x + 80, by, 76, 18, Component.literal("Done"), b -> this.onClose()));
	}

	private void setTab(int value) {
		tab = value;
		this.rebuildWidgets();
	}

	/** One style row: click cycles to the next style and plays it right away. */
	private int cycle(int x, int y, String name, String[] styles, IntSupplier get, IntConsumer set, Fx.Kind kind) {
		this.addRenderableWidget(new ThemedButton(x, y, 116, 18, Component.literal(name + ": " + styles[Math.floorMod(get.getAsInt(), styles.length)]), b -> {
			set.accept(Math.floorMod(get.getAsInt() + 1, styles.length));
			b.setMessage(Component.literal(name + ": " + styles[get.getAsInt()]));
			Fx.preview(kind);
		}));
		this.addRenderableWidget(new ThemedButton(x + 120, y, 36, 18, Component.literal("Play"), b -> Fx.preview(kind)));
		return y + 22;
	}

	private int toggle(int x, int y, String name, BooleanSupplier get, Consumer<Boolean> set, Runnable recolor) {
		int w = recolor == null ? 156 : 110;
		this.addRenderableWidget(new ThemedButton(x, y, w, 18, Component.literal(name + (get.getAsBoolean() ? ": on" : ": off")), b -> {
			set.accept(!get.getAsBoolean());
			b.setMessage(Component.literal(name + (get.getAsBoolean() ? ": on" : ": off")));
		}));
		if (recolor != null) {
			this.addRenderableWidget(new ThemedButton(x + 114, y, 42, 18, Component.literal("Color"), b -> recolor.run()));
		}
		return y + 22;
	}

	private static int next(int color) {
		int[] swatches = ClientScreen.SWATCHES;
		for (int i = 0; i < swatches.length; i++) {
			if (swatches[i] == (color & 0xFFFFFF)) {
				return swatches[(i + 1) % swatches.length];
			}
		}
		return swatches[0];
	}

	private int panelX() {
		return Math.max(8, this.width / 2 - 230);
	}

	private int panelY() {
		return Math.max(8, this.height / 2 - 120);
	}

	private int panelH() {
		return Math.min(240, this.height - 16);
	}

	@Override
	public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		if (background == 1) {
			graphics.fill(0, 0, this.width, this.height, 0xE00A0B10);
		} else if (background == 2) {
			graphics.fill(0, 0, this.width, this.height, 0xF0D9DCE3);
		}
		// "Clear" draws nothing, so effects playing in the world stay visible (no blur either)
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		ClientConfig c = ClientConfig.get();
		int px = this.panelX();
		int py = this.panelY();
		Ui.surface(graphics, px, py, PANEL_W, this.panelH(), 9.0F, Ui.withAlpha(0x101116, Math.round(255 * HudMenuScreen.menuOpacity())));
		Ui.text(graphics, Ui.bold("Preview"), px + 12, py + 10, 0xFF000000 | c.accent);
		Ui.small(graphics, this.font, "Drag to turn, scroll to zoom", px + 12, py + 22, 0.7F, Ui.MUTED);
		super.render(graphics, mouseX, mouseY, partialTick);

		LivingEntity player = this.minecraft.player;
		if (player == null) {
			return;
		}
		if (this.spin && !this.dragging) {
			this.yaw += 2.0F * this.minecraft.getDeltaTracker().getRealtimeDeltaTicks();
		}
		int x0 = px + PANEL_W + 20;
		int x1 = Math.min(this.width - 8, x0 + 280);
		int y0 = py;
		int y1 = py + this.panelH();
		int size = Math.round(Math.min(x1 - x0, y1 - y0) * 0.27F * this.zoom);
		renderModel(graphics, player, x0, y0, x1, y1, size, this.yaw, this.pitch, partialTick);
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
		}
		Quaternionf camera = new Quaternionf().rotateX(pitch * Mth.DEG_TO_RAD);
		Quaternionf pose = new Quaternionf().rotateZ((float) Math.PI).mul(camera);
		Vector3f offset = new Vector3f(0.0F, state.boundingBoxHeight / 2.0F + 0.0625F, 0.0F);
		graphics.submitEntityRenderState(state, size, offset, pose, camera, x0, y0, x1, y1);
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
		if (super.mouseClicked(event, doubled)) {
			return true;
		}
		if (event.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT && event.x() > this.panelX() + PANEL_W) {
			this.dragging = true;
			return true;
		}
		return false;
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent event, double deltaX, double deltaY) {
		if (this.dragging) {
			this.yaw += (float) deltaX * 1.6F;
			this.pitch = Mth.clamp(this.pitch - (float) deltaY * 1.2F, -60.0F, 60.0F);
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
		this.zoom = Mth.clamp(this.zoom + (float) scrollY * 0.1F, 0.5F, 2.2F);
		return true;
	}

	@Override
	public void onClose() {
		ClientConfig.save();
		this.minecraft.setScreen(this.parent);
	}
}
