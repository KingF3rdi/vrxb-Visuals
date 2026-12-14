package dev.itemtweaks.hud;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Locale;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffectUtil;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import dev.itemtweaks.client.ui.Ui;
import dev.itemtweaks.config.ClientConfig;

/** Keystrokes, CPS, coordinates, potion effects and item cooldowns, in the same glass style as the other widgets. */
final class MoreWidgets {
	static final HudWidget KEYS = new KeysWidget();
	static final HudWidget CPS = new CpsWidget();
	static final HudWidget COORDS = new CoordsWidget();
	static final HudWidget POTIONS = new PotionsWidget();
	static final HudWidget COOLDOWNS = new CooldownsWidget();

	private MoreWidgets() {
	}

	private static int textY(int y, int height) {
		return y + (height - 8) / 2;
	}

	/** Clicks in the last second, per mouse button. Sampled every frame, which is far finer than anyone clicks. */
	static final class Clicks {
		private static final Deque<Long> LEFT = new ArrayDeque<>();
		private static final Deque<Long> RIGHT = new ArrayDeque<>();
		private static boolean leftDown;
		private static boolean rightDown;
		private static long sampledAt;

		static void sample() {
			long now = System.currentTimeMillis();
			if (now == sampledAt) {
				return;
			}
			sampledAt = now;
			Minecraft minecraft = Minecraft.getInstance();
			boolean left = minecraft.screen == null && minecraft.options.keyAttack.isDown();
			boolean right = minecraft.screen == null && minecraft.options.keyUse.isDown();
			if (left && !leftDown) {
				LEFT.addLast(now);
			}
			if (right && !rightDown) {
				RIGHT.addLast(now);
			}
			leftDown = left;
			rightDown = right;
			while (!LEFT.isEmpty() && now - LEFT.peekFirst() > 1000L) {
				LEFT.removeFirst();
			}
			while (!RIGHT.isEmpty() && now - RIGHT.peekFirst() > 1000L) {
				RIGHT.removeFirst();
			}
		}

		static int left() {
			sample();
			return LEFT.size();
		}

		static int right() {
			sample();
			return RIGHT.size();
		}
	}

	private static final class KeysWidget extends HudWidget {
		private static final int KEY = 18;
		private static final int GAP = 2;
		private final float[] glow = new float[7];
		private long lastFrame;

		KeysWidget() {
			super("keys", "Keystrokes");
		}

		@Override
		public boolean enabled() {
			return ClientConfig.get().keystrokes;
		}

		@Override
		public void setEnabled(boolean enabled) {
			ClientConfig.get().keystrokes = enabled;
		}

		@Override
		public int width(boolean preview) {
			return KEY * 3 + GAP * 2;
		}

		@Override
		public int height(boolean preview) {
			return KEY * 3 + GAP * 2 + 10;
		}

		@Override
		public void render(GuiGraphics graphics, int x, int y, boolean preview) {
			Minecraft minecraft = Minecraft.getInstance();
			var o = minecraft.options;
			KeyMapping[] keys = {o.keyUp, o.keyLeft, o.keyDown, o.keyRight, o.keyAttack, o.keyUse, o.keyJump};
			long now = System.currentTimeMillis();
			float dt = this.lastFrame == 0 ? 0.0F : Math.min(0.1F, (now - this.lastFrame) / 1000.0F);
			this.lastFrame = now;
			for (int i = 0; i < keys.length; i++) {
				boolean down = !preview && minecraft.screen == null && keys[i].isDown();
				// eases in fast and out a little slower, the same at any frame rate
				this.glow[i] = down ? Math.min(1.0F, this.glow[i] + dt * 18.0F) : Math.max(0.0F, this.glow[i] - dt * 7.0F);
			}
			int accent = Widgets.accent();
			int w = this.width(preview);
			this.key(graphics, x + KEY + GAP, y, KEY, KEY, "W", 0, accent);
			this.key(graphics, x, y + KEY + GAP, KEY, KEY, "A", 1, accent);
			this.key(graphics, x + KEY + GAP, y + KEY + GAP, KEY, KEY, "S", 2, accent);
			this.key(graphics, x + (KEY + GAP) * 2, y + KEY + GAP, KEY, KEY, "D", 3, accent);
			int half = (w - GAP) / 2;
			int my = y + (KEY + GAP) * 2;
			this.key(graphics, x, my, half, KEY, preview ? "LMB" : Clicks.left() + " CPS", 4, accent);
			this.key(graphics, x + half + GAP, my, w - half - GAP, KEY, preview ? "RMB" : Clicks.right() + " CPS", 5, accent);
			this.key(graphics, x, my + KEY + GAP, w, 8, "", 6, accent);
		}

		private void key(GuiGraphics graphics, int x, int y, int w, int h, String label, int index, int accent) {
			float g = this.glow[index];
			Ui.chip(graphics, x, y, w, h, 4.0F, Ui.mix(Ui.glass(), Ui.withAlpha(accent, 0xC8), g));
			if (!label.isEmpty()) {
				Component text = Ui.medium(label);
				int color = Ui.mix(0xFFF5F6FA, 0xFF0B0D12, g * 0.85F);
				Ui.text(graphics, text, x + (w - Ui.width(text)) / 2, textY(y, h), color);
			}
		}

		@Override
		protected int[] defaultPosition(int guiWidth, int guiHeight, int width, int height) {
			return new int[] {8, guiHeight / 2 - height / 2};
		}
	}

	private static final class CpsWidget extends HudWidget {
		CpsWidget() {
			super("cps", "CPS");
		}

		@Override
		public boolean enabled() {
			return ClientConfig.get().cps;
		}

		@Override
		public void setEnabled(boolean enabled) {
			ClientConfig.get().cps = enabled;
		}

		private static Component label(boolean preview) {
			int left = preview ? 12 : Clicks.left();
			int right = preview ? 4 : Clicks.right();
			return Ui.bold(left + " | " + right + " CPS");
		}

		@Override
		public int width(boolean preview) {
			return Ui.width(label(preview)) + 18;
		}

		@Override
		public int height(boolean preview) {
			return 16;
		}

		@Override
		public void render(GuiGraphics graphics, int x, int y, boolean preview) {
			int w = this.width(preview);
			int h = this.height(preview);
			Ui.chip(graphics, x, y, w, h, h / 2.0F, Ui.glass());
			Ui.text(graphics, label(preview), x + 9, textY(y, h), Ui.TEXT);
		}

		@Override
		protected int[] defaultPosition(int guiWidth, int guiHeight, int width, int height) {
			return new int[] {8, guiHeight / 2 + 48};
		}
	}

	private static final class CoordsWidget extends HudWidget {
		CoordsWidget() {
			super("coords", "Coordinates");
		}

		@Override
		public boolean enabled() {
			return ClientConfig.get().coords;
		}

		@Override
		public void setEnabled(boolean enabled) {
			ClientConfig.get().coords = enabled;
		}

		private static Component label(boolean preview) {
			Minecraft minecraft = Minecraft.getInstance();
			if (preview || minecraft.player == null) {
				return Ui.medium("128  64  -512  N");
			}
			var p = minecraft.player;
			Direction facing = p.getDirection();
			String dir = switch (facing) {
				case NORTH -> "N";
				case SOUTH -> "S";
				case EAST -> "E";
				case WEST -> "W";
				default -> "";
			};
			return Ui.medium(String.format(Locale.ROOT, "%d  %d  %d  %s", Mth.floor(p.getX()), Mth.floor(p.getY()), Mth.floor(p.getZ()), dir));
		}

		@Override
		public int width(boolean preview) {
			return Ui.width(label(preview)) + 18;
		}

		@Override
		public int height(boolean preview) {
			return 16;
		}

		@Override
		public void render(GuiGraphics graphics, int x, int y, boolean preview) {
			int w = this.width(preview);
			int h = this.height(preview);
			Ui.chip(graphics, x, y, w, h, h / 2.0F, Ui.glass());
			Ui.text(graphics, label(preview), x + 9, textY(y, h), Ui.TEXT);
		}

		@Override
		protected int[] defaultPosition(int guiWidth, int guiHeight, int width, int height) {
			return new int[] {8, 70};
		}
	}

	private static final class PotionsWidget extends HudWidget {
		private static final int ROW = 18;
		private static final int W = 92;

		PotionsWidget() {
			super("potions", "Potion effects");
		}

		@Override
		public boolean enabled() {
			return ClientConfig.get().potions;
		}

		@Override
		public void setEnabled(boolean enabled) {
			ClientConfig.get().potions = enabled;
		}

		private static List<MobEffectInstance> effects() {
			Minecraft minecraft = Minecraft.getInstance();
			if (minecraft.player == null) {
				return List.of();
			}
			List<MobEffectInstance> list = new ArrayList<>(minecraft.player.getActiveEffects());
			list.removeIf(effect -> !effect.showIcon());
			list.sort((a, b) -> Integer.compare(b.getDuration(), a.getDuration()));
			return list;
		}

		@Override
		public boolean visible() {
			return !effects().isEmpty();
		}

		@Override
		public int width(boolean preview) {
			return W;
		}

		@Override
		public int height(boolean preview) {
			int n = preview ? 2 : effects().size();
			return Math.max(1, n) * (ROW + 2) - 2;
		}

		@Override
		public void render(GuiGraphics graphics, int x, int y, boolean preview) {
			if (preview) {
				for (int i = 0; i < 2; i++) {
					Ui.chip(graphics, x, y + i * (ROW + 2), W, ROW, 6.0F, Ui.glass());
					Ui.text(graphics, Ui.medium(i == 0 ? "Speed II  1:30" : "Strength  0:45"), x + 24, textY(y + i * (ROW + 2), ROW), Ui.TEXT);
				}
				return;
			}
			Minecraft minecraft = Minecraft.getInstance();
			float tickrate = minecraft.level == null ? 20.0F : minecraft.level.tickRateManager().tickrate();
			int row = 0;
			for (MobEffectInstance effect : effects()) {
				int ry = y + row * (ROW + 2);
				boolean ending = !effect.isInfiniteDuration() && effect.getDuration() < 200;
				Ui.chip(graphics, x, ry, W, ROW, 6.0F, ending ? Ui.mix(Ui.glass(), 0xA0A0242C, 0.5F) : Ui.glass());
				graphics.blitSprite(RenderPipelines.GUI_TEXTURED, Gui.getMobEffectSprite(effect.getEffect()), x + 4, ry + 2, 14, 14);
				int level = effect.getAmplifier() + 1;
				String name = level > 1 ? "Lv " + level : "";
				Component time = MobEffectUtil.formatDuration(effect, 1.0F, tickrate);
				Ui.text(graphics, Ui.medium(time.getString()), x + 22, textY(ry, ROW), ending ? Ui.WARN : Ui.TEXT);
				if (!name.isEmpty()) {
					Component lv = Ui.medium(name);
					Ui.text(graphics, lv, x + W - 6 - Ui.width(lv), textY(ry, ROW), Ui.MUTED);
				}
				row++;
			}
		}

		@Override
		protected int[] defaultPosition(int guiWidth, int guiHeight, int width, int height) {
			return new int[] {guiWidth - width - 8, 70};
		}
	}

	/** Cooldowns you would otherwise read off the hotbar: pearl, wind charge, shield and chorus fruit. */
	private static final class CooldownsWidget extends HudWidget {
		private static final ItemStack[] ITEMS = {
			new ItemStack(Items.ENDER_PEARL), new ItemStack(Items.WIND_CHARGE), new ItemStack(Items.SHIELD), new ItemStack(Items.CHORUS_FRUIT)
		};
		private static final int CELL = 22;

		CooldownsWidget() {
			super("cooldowns", "Cooldowns");
		}

		@Override
		public boolean enabled() {
			return ClientConfig.get().cooldowns;
		}

		@Override
		public void setEnabled(boolean enabled) {
			ClientConfig.get().cooldowns = enabled;
		}

		private static List<ItemStack> active() {
			Minecraft minecraft = Minecraft.getInstance();
			List<ItemStack> list = new ArrayList<>();
			if (minecraft.player == null) {
				return list;
			}
			for (ItemStack stack : ITEMS) {
				if (minecraft.player.getCooldowns().isOnCooldown(stack)) {
					list.add(stack);
				}
			}
			return list;
		}

		@Override
		public boolean visible() {
			return !active().isEmpty();
		}

		@Override
		public int width(boolean preview) {
			int n = preview ? 2 : active().size();
			return Math.max(1, n) * (CELL + 2) - 2;
		}

		@Override
		public int height(boolean preview) {
			return CELL + 4;
		}

		@Override
		public void render(GuiGraphics graphics, int x, int y, boolean preview) {
			Minecraft minecraft = Minecraft.getInstance();
			List<ItemStack> list = preview ? List.of(ITEMS[0], ITEMS[1]) : active();
			float partial = minecraft.getDeltaTracker().getGameTimeDeltaPartialTick(false);
			int accent = Widgets.accent();
			for (int i = 0; i < list.size(); i++) {
				ItemStack stack = list.get(i);
				int cx = x + i * (CELL + 2);
				float left = preview ? 0.6F - i * 0.3F : minecraft.player.getCooldowns().getCooldownPercent(stack, partial);
				Ui.chip(graphics, cx, y, CELL, CELL + 4, 6.0F, Ui.glass());
				graphics.renderItem(stack, cx + 3, y + 2);
				// a bar that empties as the cooldown runs out
				int barW = CELL - 6;
				Ui.round(graphics, cx + 3, y + CELL, barW, 2, 1.0F, 0x40FFFFFF);
				Ui.round(graphics, cx + 3, y + CELL, Math.max(1, Math.round(barW * left)), 2, 1.0F, accent);
			}
		}

		@Override
		protected int[] defaultPosition(int guiWidth, int guiHeight, int width, int height) {
			return new int[] {guiWidth / 2 + 98, guiHeight - 24 - height};
		}
	}
}
