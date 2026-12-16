package dev.itemtweaks.hud;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import dev.itemtweaks.client.ui.Ui;
import dev.itemtweaks.config.ClientConfig;
import dev.itemtweaks.config.ModConfig;
import dev.itemtweaks.feature.ArmorHud;
import dev.itemtweaks.music.Lyrics;
import dev.itemtweaks.music.MediaControl;
import dev.itemtweaks.music.Music;
import dev.itemtweaks.music.Track;
import dev.itemtweaks.screen.HudMenuScreen;

public final class Widgets {
	private static final DateTimeFormatter CLOCK_24 = DateTimeFormatter.ofPattern("HH:mm");
	private static final DateTimeFormatter CLOCK_12 = DateTimeFormatter.ofPattern("h:mm a", Locale.ROOT);
	private static final int PILL = 16;

	public static final HudWidget FPS = new FpsWidget();
	public static final HudWidget PING = new PingWidget();
	public static final HudWidget CLOCK = new ClockWidget();
	public static final HudWidget TOTEMS = new TotemWidget();
	public static final HudWidget MUSIC = new MusicWidget();
	public static final HudWidget ARMOR = new ArmorWidget();
	public static final List<HudWidget> ALL = List.of(FPS, PING, CLOCK, MUSIC, TOTEMS, ARMOR,
		MoreWidgets.KEYS, MoreWidgets.CPS, MoreWidgets.COORDS, MoreWidgets.POTIONS, MoreWidgets.COOLDOWNS);

	private Widgets() {
	}

	private static Font font() {
		return Minecraft.getInstance().font;
	}

	private static int textY(int y, int height) {
		return y + (height - 8) / 2;
	}

	private static final class FpsWidget extends HudWidget {
		FpsWidget() {
			super("fps", "FPS");
		}

		@Override
		public boolean enabled() {
			return ClientConfig.get().fps;
		}

		@Override
		public void setEnabled(boolean enabled) {
			ClientConfig.get().fps = enabled;
		}

		private Component value() {
			return Ui.bold(Integer.toString(Minecraft.getInstance().getFps()));
		}

		@Override
		public int width(boolean preview) {
			return 8 + 10 + 5 + Math.max(Ui.width(Ui.bold("000")), Ui.width(this.value())) + 4 + Ui.width(Ui.medium("FPS")) + 9;
		}

		@Override
		public int height(boolean preview) {
			return PILL;
		}

		@Override
		public void render(GuiGraphics graphics, int x, int y, boolean preview) {
			int w = this.width(preview);
			Ui.chip(graphics, x, y, w, PILL, PILL / 2.0F, Ui.glass());
			Ui.heartbeat(graphics, x + 8, y + 4, Ui.TEXT);
			Component value = this.value();
			int vx = x + 8 + 10 + 5;
			int vw = Math.max(Ui.width(Ui.bold("000")), Ui.width(value));
			Ui.text(graphics, value, vx + vw - Ui.width(value), textY(y, PILL), Ui.TEXT);
			Ui.text(graphics, Ui.medium("FPS"), vx + vw + 4, textY(y, PILL), Ui.MUTED);
		}

		@Override
		protected int[] defaultPosition(int guiWidth, int guiHeight, int width, int height) {
			return new int[] {6, 6};
		}
	}

	private static final class PingWidget extends HudWidget {
		PingWidget() {
			super("ping", "Ping & TPS");
		}

		@Override
		public boolean enabled() {
			return ClientConfig.get().ping;
		}

		@Override
		public void setEnabled(boolean enabled) {
			ClientConfig.get().ping = enabled;
		}

		private static String pingText() {
			int ping = Stats.ping();
			return ping < 0 ? "--" : Integer.toString(ping);
		}

		private static String tpsText() {
			float tps = Stats.tps();
			return tps < 0.0F ? "--" : String.format(Locale.ROOT, "%.1f", tps);
		}

		@Override
		public int width(boolean preview) {
			int ping = Math.max(Ui.width(Ui.bold(pingText())), Ui.width(Ui.bold("00")));
			int tps = Math.max(Ui.width(Ui.bold(tpsText())), Ui.width(Ui.bold("20.0")));
			return 8 + 7 + 6 + ping + 3 + Ui.width(Ui.medium("ms")) + 7 + 1 + 7 + tps + 3 + Ui.width(Ui.medium("TPS")) + 9;
		}

		@Override
		public int height(boolean preview) {
			return PILL;
		}

		@Override
		public void render(GuiGraphics graphics, int x, int y, boolean preview) {
			int w = this.width(preview);
			Ui.chip(graphics, x, y, w, PILL, PILL / 2.0F, Ui.glass());
			int ping = Stats.ping();
			int pingColor = ping < 0 || ping < 80 ? Ui.GOOD : ping < 150 ? Ui.WARN : Ui.BAD;
			int bars = ping < 0 ? 4 : ping < 80 ? 4 : ping < 150 ? 3 : ping < 250 ? 2 : 1;
			Ui.signal(graphics, x + 8, y + 4, bars, Ui.TEXT, 0x50FFFFFF);
			int cursor = x + 8 + 7 + 6;
			Component pingValue = Ui.bold(pingText());
			int pingW = Math.max(Ui.width(pingValue), Ui.width(Ui.bold("00")));
			Ui.text(graphics, pingValue, cursor + pingW - Ui.width(pingValue), textY(y, PILL), pingColor);
			cursor += pingW + 3;
			Ui.text(graphics, Ui.medium("ms"), cursor, textY(y, PILL), Ui.MUTED);
			cursor += Ui.width(Ui.medium("ms")) + 7;
			Ui.round(graphics, cursor, y + 4, 1, PILL - 8, 0.0F, 0x40FFFFFF);
			cursor += 1 + 7;
			float tps = Stats.tps();
			int tpsColor = tps < 0.0F || tps >= 18.5F ? Ui.GOOD : tps >= 14.0F ? Ui.WARN : Ui.BAD;
			Component tpsValue = Ui.bold(tpsText());
			int tpsW = Math.max(Ui.width(tpsValue), Ui.width(Ui.bold("20.0")));
			Ui.text(graphics, tpsValue, cursor + tpsW - Ui.width(tpsValue), textY(y, PILL), tpsColor);
			Ui.text(graphics, Ui.medium("TPS"), cursor + tpsW + 3, textY(y, PILL), Ui.MUTED);
		}

		@Override
		protected int[] defaultPosition(int guiWidth, int guiHeight, int width, int height) {
			return new int[] {6, 6 + PILL + 6};
		}
	}

	private static final class ClockWidget extends HudWidget {
		ClockWidget() {
			super("clock", "Clock & session");
		}

		@Override
		public boolean enabled() {
			return ClientConfig.get().clock;
		}

		@Override
		public void setEnabled(boolean enabled) {
			ClientConfig.get().clock = enabled;
		}

		private static String time() {
			return LocalTime.now().format(ClientConfig.get().clock24h ? CLOCK_24 : CLOCK_12);
		}

		@Override
		public int width(boolean preview) {
			int clock = Math.max(Ui.width(Ui.bold(time())), Ui.width(Ui.bold("00:00")));
			int session = Math.max(Ui.width(Ui.bold(Stats.duration(Stats.sessionMillis()))), Ui.width(Ui.bold("0:00")));
			return 10 + 8 + 5 + clock + 9 + 1 + 9 + 8 + 5 + Ui.width(Ui.medium("Session")) + 5 + session + 11;
		}

		@Override
		public int height(boolean preview) {
			return PILL + 2;
		}

		@Override
		public void render(GuiGraphics graphics, int x, int y, boolean preview) {
			int h = this.height(preview);
			int w = this.width(preview);
			Ui.chip(graphics, x, y, w, h, h / 2.0F, Ui.glass());
			int iconY = y + (h - 8) / 2;
			int cursor = x + 10;
			Ui.clockIcon(graphics, cursor, iconY, Ui.TEXT);
			cursor += 8 + 5;
			Component clock = Ui.bold(time());
			Ui.text(graphics, clock, cursor, textY(y, h), Ui.TEXT);
			cursor += Math.max(Ui.width(clock), Ui.width(Ui.bold("00:00"))) + 9;
			Ui.round(graphics, cursor, y + 4, 1, h - 8, 0.0F, 0x40FFFFFF);
			cursor += 1 + 9;
			Ui.clockIcon(graphics, cursor, iconY, Ui.MUTED);
			cursor += 8 + 5;
			Ui.text(graphics, Ui.medium("Session"), cursor, textY(y, h), Ui.MUTED);
			cursor += Ui.width(Ui.medium("Session")) + 5;
			Ui.text(graphics, Ui.bold(Stats.duration(Stats.sessionMillis())), cursor, textY(y, h), Ui.TEXT);
		}

		@Override
		protected int[] defaultPosition(int guiWidth, int guiHeight, int width, int height) {
			return new int[] {(guiWidth - width) / 2, 4};
		}
	}

	private static final class TotemWidget extends HudWidget {
		private static final ItemStack TOTEM = new ItemStack(Items.TOTEM_OF_UNDYING);

		TotemWidget() {
			super("totems", "Totem counter");
		}

		@Override
		public boolean enabled() {
			return ClientConfig.get().totems;
		}

		@Override
		public void setEnabled(boolean enabled) {
			ClientConfig.get().totems = enabled;
		}

		@Override
		public boolean visible() {
			return !ClientConfig.get().totemHideZero || count(false) > 0;
		}

		private static int count(boolean preview) {
			Minecraft minecraft = Minecraft.getInstance();
			if (minecraft.player == null) {
				return preview ? 16 : 0;
			}
			Inventory inventory = minecraft.player.getInventory();
			int total = 0;
			for (int i = 0; i < inventory.getContainerSize(); i++) {
				ItemStack stack = inventory.getItem(i);
				if (stack.is(Items.TOTEM_OF_UNDYING)) {
					total += stack.getCount();
				}
			}
			return total;
		}

		@Override
		public int width(boolean preview) {
			return 5 + 12 + 4 + Math.max(Ui.width(Ui.bold("00")), Ui.width(Ui.bold(Integer.toString(count(preview))))) + 8;
		}

		@Override
		public int height(boolean preview) {
			return 16;
		}

		private static int lastCount = -1;
		private static long changedAt;
		private static boolean dropped;

		@Override
		public void render(GuiGraphics graphics, int x, int y, boolean preview) {
			int w = this.width(preview);
			int h = this.height(preview);
			int count = count(preview);
			long now = System.currentTimeMillis();
			if (!preview && count != lastCount) {
				if (lastCount >= 0) {
					changedAt = now;
					dropped = count < lastCount;
				}
				lastCount = count;
			}
			ClientConfig config = ClientConfig.get();
			float pulse = animated() && config.totemPulse ? 1.0F - progress(now - changedAt, 320.0F) : 0.0F;
			float cx = x + w / 2.0F;
			float cy = y + h / 2.0F;
			graphics.pose().pushMatrix();
			graphics.pose().translate(cx, cy);
			graphics.pose().scale(1.0F + pulse * pulse * 0.18F);
			graphics.pose().translate(-cx, -cy);
			boolean low = count <= config.totemWarnAt;
			// a small dark pill above the hotbar: totem, then how many are left
			int base = 0xD810121A;
			int surface = dropped ? Ui.mix(base, 0xF0A0242C, pulse) : base;
			if (low && count > 0 && animated()) {
				float blink = Mth.sin(now / 160.0F) * 0.5F + 0.5F;
				surface = Ui.mix(surface, 0xE0A0242C, blink * 0.5F);
			}
			Ui.round(graphics, x, y, w, h, h / 2.0F, surface);
			graphics.pose().pushMatrix();
			graphics.pose().translate(x + 5, y + 2);
			graphics.pose().scale(0.75F, 0.75F);
			graphics.renderItem(TOTEM, 0, 0);
			graphics.pose().popMatrix();
			int color = count == 0 ? Ui.BAD : low ? Ui.WARN : Ui.TEXT;
			Ui.text(graphics, Ui.bold(Integer.toString(count)), x + 5 + 12 + 4, textY(y, h), color);
			graphics.pose().popMatrix();
		}

		@Override
		protected int[] defaultPosition(int guiWidth, int guiHeight, int width, int height) {
			return new int[] {(guiWidth - width) / 2, guiHeight - 62 - height};
		}
	}

	private static final class MusicWidget extends HudWidget {
		private static final int W = 164;
		private static final int CARD = 52;
		private static final int LINE = 12;
		private static int lineIndex = -1;
		private static long lineAt;

		MusicWidget() {
			super("music", "Now playing");
		}

		@Override
		public boolean enabled() {
			return ClientConfig.get().music;
		}

		@Override
		public void setEnabled(boolean enabled) {
			ClientConfig.get().music = enabled;
		}

		@Override
		public boolean visible() {
			Track track = Music.track();
			return track.hasSong() || ClientConfig.get().musicIdleCard;
		}

		private static boolean showLine(boolean preview) {
			return ClientConfig.get().lyricLine && (preview || Music.track().hasSong());
		}

		@Override
		public int width(boolean preview) {
			return W;
		}

		@Override
		public int height(boolean preview) {
			return CARD + (showLine(preview) ? 2 + LINE : 0);
		}

		@Override
		public void render(GuiGraphics graphics, int x, int y, boolean preview) {
			Track track = Music.track();
			boolean sample = preview && !track.hasSong();
			Font font = font();
			panel(graphics, x, y, W, CARD, 6.0F);

			int ax = x + 6;
			int ay = y + 6;
			int art = CARD - 12;
			long now = System.currentTimeMillis();
			Identifier cover = track.hasSong() ? Music.art() : null;
			float coverIn = cover == null ? 0.0F : animated() ? progress(now - Music.artAt(), 300.0F) : 1.0F;
			if (coverIn < 1.0F) {
				Ui.round(graphics, ax, ay, art, art, 3.0F, 0xFF22222A);
				int noteColor = track.hasSong() || sample ? 0xFF6A6A78 : 0xFF1ED760;
				graphics.drawCenteredString(font, "\u266b", ax + art / 2, ay + art / 2 - 4, Ui.fade(noteColor, 1.0F - coverIn));
			}
			if (cover != null) {
				graphics.nextStratum();
				graphics.blit(RenderPipelines.GUI_TEXTURED, cover, ax, ay, 0.0F, 0.0F, art, art, art, art, Ui.fade(0xFFFFFFFF, coverIn));
			}
			Ui.outlineRound(graphics, ax, ay, art, art, 3.0F, 0x1EFFFFFF);

			int tx = x + 6 + art + 7;
			int tw = x + W - 7 - tx;
			String title;
			String artist;
			String album;
			long position;
			long duration;
			boolean playing;
			String caption = "NOW PLAYING";
			if (track.hasSong()) {
				title = track.title();
				artist = track.artist();
				album = track.album();
				position = track.positionNow();
				duration = track.durationMs();
				playing = track.playing();
				if (!playing) {
					caption = "PAUSED";
				}
			} else if (sample) {
				title = "Me, Myself & I";
				artist = "G-Eazy";
				album = "When It's Dark Out";
				duration = 251_000L;
				position = 236_000L;
				playing = true;
			} else {
				this.renderIdle(graphics, font, track, tx, y, tw);
				if (showLine(preview)) {
					this.renderLine(graphics, font, x, y + CARD + 2, preview);
				}
				return;
			}

			Ui.small(graphics, font, caption, tx, y + 6, 0.6F, Ui.MUTED);
			if (controlsShown() && track.hasSong()) {
				this.controls(graphics, x, y, playing);
			} else if (playing) {
				this.equalizer(graphics, x + W - 15, y + 5);
			}
			float enter = track.hasSong() && animated() ? progress(now - Music.changedAt(), 380.0F) : 1.0F;
			enter = 1.0F - (1.0F - enter) * (1.0F - enter) * (1.0F - enter);
			int slide = Math.round((1.0F - enter) * 8.0F);
			Ui.text(graphics, Ui.fit(Ui::bold, title, tw - 2), tx + slide, y + 11, Ui.fade(Ui.TEXT, enter));
			Ui.text(graphics, Ui.fit(Ui::medium, artist, tw), tx + slide, y + 21, Ui.fade(0xFFDADAE2, enter));
			Ui.small(graphics, font, Ui.fit(font, album, Math.round(tw / 0.65F)), tx + slide, y + 31.5F, 0.65F, Ui.fade(Ui.MUTED, enter));
			float ratio = duration > 0 ? position / (float) duration : 0.0F;
			Ui.bar(graphics, tx, y + 39, tw, ratio, 0x38FFFFFF, 0xFFF5F6FA);
			Ui.dot(graphics, tx + tw * Mth.clamp(ratio, 0.0F, 1.0F), y + 40, 2.0F, 0xFFFFFFFF);
			String elapsed = Stats.duration(position);
			String total = duration > 0 ? Stats.duration(duration) : "--:--";
			Ui.small(graphics, font, elapsed, tx, y + 43.5F, 0.55F, Ui.MUTED);
			Ui.small(graphics, font, total, tx + tw - font.width(total) * 0.55F, y + 43.5F, 0.55F, Ui.MUTED);

			if (showLine(preview)) {
				this.renderLine(graphics, font, x, y + CARD + 2, preview);
			}
		}

		private void renderIdle(GuiGraphics graphics, Font font, Track track, int tx, int y, int tw) {
			String caption;
			String title;
			String detail;
			switch (track.state()) {
				case STARTING -> {
					caption = "MUSIC";
					title = "Looking for music";
					detail = "Play a song to see it here";
				}
				case UNAVAILABLE -> {
					caption = "MUSIC";
					title = "Music unavailable";
					detail = track.message().isBlank() ? "No media player found" : track.message();
				}
				default -> {
					caption = "SPOTIFY";
					title = "Spotify not open";
					detail = "Start the Spotify app";
				}
			}
			Ui.small(graphics, font, caption, tx, y + 9, 0.6F, Ui.MUTED);
			Ui.text(graphics, Ui.fit(Ui::bold, title, tw), tx, y + 16, Ui.TEXT);
			Ui.small(graphics, font, Ui.fit(font, detail, Math.round(tw / 0.75F)), tx, y + 29, 0.75F, Ui.MUTED);
		}

		private void renderLine(GuiGraphics graphics, Font font, int x, int y, boolean preview) {
			panel(graphics, x, y, W, LINE, 4.0F);
			Track track = Music.track();
			Lyrics lyrics = Music.lyrics();
			int center = x + W / 2;
			int textY = y + 3;
			if (!track.hasSong()) {
				LyricText.karaoke(graphics, font, Ui::bold, "Ba-ba-ba-da-ba", center, y + 2, 0.55F, 0xFFFFFFFF, TODO);
				return;
			}
			if (lyrics.isEmpty()) {
				String note = Music.lyricsLoading() ? "Finding lyrics..." : "No synced lyrics for this song";
				Component line = Ui.caption(note);
				graphics.drawString(font, line, center - Ui.width(line) / 2, textY, Ui.MUTED, false);
				return;
			}
			long position = track.positionNow();
			int index = lyrics.indexAt(position);
			Lyrics.Line current = lyrics.line(index);
			String text = current == null || current.text().isBlank() ? "\u266a" : current.text();
			float progress = current == null ? 0.0F : lyrics.progress(index, position, track.durationMs());
			// current line bold and white (the sung part) over dim grey, the lines around it small and faded at the sides
			int currentW = Ui.width(Ui.bold(text));
			if (currentW > W - 12) {
				text = Ui.fit(Ui::bold, text, W - 12).getString();
				currentW = Ui.width(Ui.bold(text));
			}
			long now = System.currentTimeMillis();
			if (index != lineIndex) {
				lineIndex = index;
				lineAt = now;
			}
			float enter = animated() ? progress(now - lineAt, 220.0F) : 1.0F;
			int rise = Math.round((1.0F - enter) * 4.0F);
			LyricText.karaoke(graphics, font, Ui::bold, text, center, y + 2 + rise, progress, Ui.fade(0xFFFFFFFF, enter), Ui.fade(TODO, enter));
			int side = (W - currentW) / 2 - 10;
			if (side > 16) {
				Lyrics.Line previous = lyrics.line(index - 1);
				Lyrics.Line next = lyrics.line(index + 1);
				if (previous != null && !previous.text().isBlank()) {
					Component tail = Ui.caption(tail(previous.text(), side));
					graphics.drawString(font, tail, center - currentW / 2 - 6 - Ui.width(tail), textY, 0x80A4A8B4, false);
				}
				if (next != null && !next.text().isBlank()) {
					graphics.drawString(font, Ui.fit(Ui::caption, next.text(), side), center + currentW / 2 + 6, textY, 0x80A4A8B4, false);
				}
			}
		}

		private static final int TODO = 0xFF8E92A0;

		/** The end of the text that fits in width (caption font), led by dots when cut. */
		private static String tail(String text, int width) {
			if (Ui.width(Ui.caption(text)) <= width) {
				return text;
			}
			int start = 0;
			while (start < text.length() && Ui.width(Ui.caption("..." + text.substring(start).stripLeading())) > width) {
				start++;
			}
			return "..." + text.substring(start).stripLeading();
		}

		/** A clean dark card: soft shadow, a slightly lighter top and a fine border, no rim light. */
		private static void panel(GuiGraphics graphics, int x, int y, int width, int height, float radius) {
			int bg = Ui.glass(0x0C0C10);
			if ((bg >>> 24) > 0) {
				// the glassy styles go through chip like every other widget, so the Style switch reaches the card too
				if (dev.itemtweaks.config.ClientConfig.get().hudStyle == 0) {
					Ui.surface(graphics, x, y, width, height, radius, bg);
				} else {
					Ui.chip(graphics, x, y, width, height, radius, bg);
				}
			}
			graphics.nextStratum();
		}

		private static int[] controlRect(int cardX, int cardY, int index) {
			return new int[] {cardX + W - 7 - 33 + index * 11, cardY + 2, 9, 9};
		}

		private void controls(GuiGraphics graphics, int x, int y, boolean playing) {
			Minecraft minecraft = Minecraft.getInstance();
			double mouseX = minecraft.mouseHandler.xpos() * minecraft.getWindow().getGuiScaledWidth() / minecraft.getWindow().getScreenWidth();
			double mouseY = minecraft.mouseHandler.ypos() * minecraft.getWindow().getGuiScaledHeight() / minecraft.getWindow().getScreenHeight();
			for (int i = 0; i < 3; i++) {
				int[] r = controlRect(x, y, i);
				boolean hot = mouseX >= r[0] && mouseX < r[0] + r[2] && mouseY >= r[1] && mouseY < r[1] + r[3];
				int color = hot ? accent() : 0xFFE6E8EE;
				Ui.round(graphics, r[0], r[1], r[2], r[3], 4.5F, hot ? Ui.withAlpha(accent(), 0x30) : 0x1AFFFFFF);
				int bx = r[0];
				int by = r[1];
				switch (i) {
					case 0 -> {
						Ui.round(graphics, bx + 2, by + 2, 1, 5, 0.0F, color);
						Ui.triangle(graphics, bx + 3.2F, by + 2.0F, 5.0F, true, color);
					}
					case 1 -> {
						if (playing) {
							Ui.round(graphics, bx + 3, by + 2, 1, 5, 0.0F, color);
							Ui.round(graphics, bx + 5, by + 2, 1, 5, 0.0F, color);
						} else {
							Ui.triangle(graphics, bx + 3.0F, by + 1.8F, 5.4F, false, color);
						}
					}
					default -> {
						Ui.triangle(graphics, bx + 2.0F, by + 2.0F, 5.0F, false, color);
						Ui.round(graphics, bx + 6, by + 2, 1, 5, 0.0F, color);
					}
				}
			}
		}

		/** Handles a click on the play controls; true when one was hit. */
		boolean click(double mouseX, double mouseY, int guiWidth, int guiHeight) {
			if (!this.enabled() || !Music.track().hasSong()) {
				return false;
			}
			int[] p = this.shown(guiWidth, guiHeight);
			MediaControl.Action[] actions = {MediaControl.Action.PREVIOUS, MediaControl.Action.PLAY_PAUSE, MediaControl.Action.NEXT};
			for (int i = 0; i < 3; i++) {
				int[] r = controlRect(p[0], p[1], i);
				if (mouseX >= r[0] - 1 && mouseX < r[0] + r[2] + 1 && mouseY >= r[1] - 1 && mouseY < r[1] + r[3] + 1) {
					MediaControl.send(actions[i]);
					return true;
				}
			}
			return false;
		}

		private void equalizer(GuiGraphics graphics, int x, int y) {
			long now = System.currentTimeMillis();
			for (int i = 0; i < 4; i++) {
				float wave = (Mth.sin(now / 140.0F + i * 1.7F) * 0.5F + 0.5F) * (Mth.sin(now / 310.0F + i) * 0.35F + 0.65F);
				int h = 1 + Math.round(wave * 4);
				Ui.round(graphics, x + i * 2, y + 5 - h, 1, h, 0.0F, 0xFFF5F6FA);
			}
		}

		@Override
		protected int[] defaultPosition(int guiWidth, int guiHeight, int width, int height) {
			return new int[] {6, guiHeight - height - 60};
		}
	}

	private static final class ArmorWidget extends HudWidget {
		ArmorWidget() {
			super("armor", "Armor");
		}

		@Override
		public boolean enabled() {
			return ModConfig.armorHud();
		}

		@Override
		public void setEnabled(boolean enabled) {
			ModConfig.setArmorHud(enabled);
		}

		private static ItemStack[] slots() {
			return ArmorHud.editorSlots(Minecraft.getInstance().player);
		}

		private static boolean keepEmpty(ItemStack[] slots) {
			return ArmorHud.keepEmpty() || slots == ArmorHud.editorSlots(null);
		}

		@Override
		public int width(boolean preview) {
			ItemStack[] slots = slots();
			return ArmorHud.box(font(), 1000, 1000, slots, keepEmpty(slots)).width();
		}

		@Override
		public int height(boolean preview) {
			ItemStack[] slots = slots();
			return ArmorHud.box(font(), 1000, 1000, slots, keepEmpty(slots)).height();
		}

		@Override
		public int[] position(int guiWidth, int guiHeight, boolean preview) {
			ItemStack[] slots = slots();
			ArmorHud.Box box = ArmorHud.box(font(), guiWidth, guiHeight, slots, keepEmpty(slots));
			return new int[] {box.x(), box.y()};
		}

		@Override
		public void place(int x, int y, int guiWidth, int guiHeight, boolean preview) {
			ModConfig.setArmorAnchor(
				ArmorHud.pixelToAnchor(x, guiWidth, this.width(preview)),
				ArmorHud.pixelToAnchor(y, guiHeight, this.height(preview))
			);
		}

		@Override
		public void reset() {
			ModConfig.setArmorAnchor(1.0F, 1.0F);
		}

		@Override
		public void render(GuiGraphics graphics, int x, int y, boolean preview) {
			ItemStack[] slots = slots();
			ArmorHud.paint(graphics, font(), x, y, slots, keepEmpty(slots));
		}

		@Override
		protected int[] defaultPosition(int guiWidth, int guiHeight, int width, int height) {
			return new int[] {4, 4};
		}
	}

	/** Play controls show on the music card while the mouse is free: in chat and in the client menu. */
	static boolean controlsShown() {
		Screen screen = Minecraft.getInstance().screen;
		return screen instanceof ChatScreen || screen instanceof HudMenuScreen;
	}

	public static boolean clickMusic(double mouseX, double mouseY, int guiWidth, int guiHeight) {
		return ((MusicWidget) MUSIC).click(mouseX, mouseY, guiWidth, guiHeight);
	}

	static boolean animated() {
		return ClientConfig.get().animations;
	}

	/** 0 to 1 over {@code millis}, sped up or slowed down by the animation speed setting. */
	static float progress(long age, float millis) {
		return Mth.clamp(age * ClientConfig.get().animSpeed() / millis, 0.0F, 1.0F);
	}

	static int accent() {
		return 0xFF000000 | ClientConfig.get().accent;
	}
}
