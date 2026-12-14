package dev.itemtweaks.screen;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import dev.itemtweaks.client.ui.Ui;
import dev.itemtweaks.config.ClientConfig;
import dev.itemtweaks.config.HighlightStyle;
import dev.itemtweaks.config.ModConfig;

/**
 * Picks the items one Items module applies to: one glass panel over the menu with a search field and a grid of
 * every item. Click adds or removes an item; right-click on a highlighted item gives it the next color.
 */
public final class ItemPickerScreen extends ZoomScreen {
	public enum Mode {
		PULL_OUT("No pull-out", "Click items that should skip the raise animation."),
		HIGHLIGHT("Highlighter", "Click items to highlight. Right-click one to change its color."),
		DROP("Drop protection", "Click items that must not be dropped.");

		final String title;
		final String help;

		Mode(String title, String help) {
			this.title = title;
			this.help = help;
		}
	}

	private static final int[] COLORS = {0x6BE4FF, 0x7CF29A, 0xFFD45A, 0xFF5D5D, 0xC77DFF, 0xFF8A3D, 0xF5F6FA};
	private static final int CELL = 20;
	private static final int PAD = 10;

	private record Entry(String id, ItemStack stack, String search) {
	}

	private final Screen parent;
	private final Mode mode;
	private final List<Entry> all = new ArrayList<>();
	private final List<Entry> shown = new ArrayList<>();
	private EditBox search;
	private int scroll;
	private int px;
	private int py;
	private int pw;
	private int ph;
	private int cols;
	private int rows;

	public ItemPickerScreen(Screen parent, Mode mode) {
		super(Component.literal(mode.title));
		this.parent = parent;
		this.mode = mode;
		for (Item item : BuiltInRegistries.ITEM) {
			if (item == Items.AIR) {
				continue;
			}
			ItemStack stack = new ItemStack(item);
			Identifier id = BuiltInRegistries.ITEM.getKey(item);
			this.all.add(new Entry(id.toString(), stack, (stack.getHoverName().getString() + " " + id).toLowerCase(Locale.ROOT)));
		}
		// chosen items first, then by name
		this.all.sort(Comparator.comparing((Entry e) -> !this.chosen(e.id)).thenComparing(e -> e.stack.getHoverName().getString().toLowerCase(Locale.ROOT)));
	}

	@Override
	protected void init() {
		this.applyZoom();
		this.pw = Math.min(this.width - 40, 22 * CELL + PAD * 2);
		this.ph = Math.min(this.height - 40, 260);
		this.px = (this.width - this.pw) / 2;
		this.py = (this.height - this.ph) / 2;
		this.cols = Math.max(1, (this.pw - PAD * 2) / CELL);
		this.rows = Math.max(1, (this.ph - 62 - PAD) / CELL);
		String query = this.search == null ? "" : this.search.getValue();
		this.search = new EditBox(this.font, this.px + PAD, this.py + 30, this.pw - PAD * 2, 16, Component.literal("Search"));
		this.search.setHint(Component.literal("Search name or id"));
		this.search.setBordered(false);
		this.search.setValue(query);
		this.search.setResponder(this::filter);
		this.addRenderableWidget(this.search);
		this.setInitialFocus(this.search);
		this.filter(query);
	}

	private void filter(String query) {
		this.scroll = 0;
		this.shown.clear();
		String[] words = query.trim().toLowerCase(Locale.ROOT).split("\\s+");
		for (Entry entry : this.all) {
			boolean match = true;
			for (String word : words) {
				if (!word.isEmpty() && !entry.search.contains(word)) {
					match = false;
					break;
				}
			}
			if (match) {
				this.shown.add(entry);
			}
		}
	}

	private boolean chosen(String id) {
		return switch (this.mode) {
			case PULL_OUT -> ModConfig.hasPullOut(id);
			case HIGHLIGHT -> ModConfig.hasHighlight(id);
			case DROP -> ModConfig.hasDropProtection(id);
		};
	}

	private int count() {
		return switch (this.mode) {
			case PULL_OUT -> ModConfig.noPullOutIds().size();
			case HIGHLIGHT -> ModConfig.highlightIds().size();
			case DROP -> ModConfig.dropProtectionIds().size();
		};
	}

	@Override
	protected void renderBackgroundZoomed(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		graphics.fill(0, 0, this.width, this.height, 0x66060810);
	}

	@Override
	protected void renderZoomed(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		super.renderZoomed(graphics, mouseX, mouseY, partialTick);
		int accent = 0xFF000000 | ClientConfig.get().accent;
		Ui.surface(graphics, this.px, this.py, this.pw, this.ph, 9.0F, 0xF0101116);
		Ui.text(graphics, Ui.bold(this.mode.title), this.px + PAD, this.py + 9, Ui.TEXT);
		Component chosen = Ui.medium(this.count() + " chosen");
		Ui.text(graphics, chosen, this.px + this.pw - PAD - Ui.width(chosen), this.py + 9, Ui.MUTED);
		Ui.round(graphics, this.px + PAD - 4, this.py + 26, this.pw - PAD * 2 + 8, 16, 5.0F, 0x22FFFFFF);
		this.search.render(graphics, mouseX, mouseY, partialTick);

		int top = this.py + 50;
		Entry hovered = null;
		for (int i = 0; i < this.cols * this.rows; i++) {
			int index = this.scroll * this.cols + i;
			if (index >= this.shown.size()) {
				break;
			}
			Entry entry = this.shown.get(index);
			int x = this.px + PAD + (i % this.cols) * CELL;
			int y = top + (i / this.cols) * CELL;
			boolean on = this.chosen(entry.id);
			boolean hot = mouseX >= x && mouseX < x + CELL && mouseY >= y && mouseY < y + CELL;
			if (on) {
				int ring = this.mode == Mode.HIGHLIGHT ? 0xFF000000 | ModConfig.style(entry.id).rgb() : accent;
				Ui.round(graphics, x, y, CELL - 2, CELL - 2, 5.0F, Ui.withAlpha(ring, 0x55));
				Ui.outlineRound(graphics, x, y, CELL - 2, CELL - 2, 5.0F, ring);
			} else if (hot) {
				Ui.round(graphics, x, y, CELL - 2, CELL - 2, 5.0F, 0x26FFFFFF);
			}
			graphics.renderItem(entry.stack, x + 1, y + 1);
			if (hot) {
				hovered = entry;
			}
		}
		String footer = hovered != null ? hovered.stack.getHoverName().getString() : this.mode.help;
		Ui.small(graphics, this.font, Ui.fit(this.font, footer, this.pw - PAD * 2), this.px + PAD, this.py + this.ph - 12, 0.8F, Ui.MUTED);
	}

	@Override
	protected boolean clicked(MouseButtonEvent event, boolean doubled) {
		int top = this.py + 50;
		double mx = event.x();
		double my = event.y();
		if (mx >= this.px + PAD && my >= top && mx < this.px + PAD + this.cols * CELL && my < top + this.rows * CELL) {
			int index = this.scroll * this.cols + (int) ((my - top) / CELL) * this.cols + (int) ((mx - this.px - PAD) / CELL);
			if (index < this.shown.size()) {
				this.click(this.shown.get(index), event.button() == 1);
				return true;
			}
		}
		if (mx < this.px || mx > this.px + this.pw || my < this.py || my > this.py + this.ph) {
			this.onClose();
			return true;
		}
		return super.clicked(event, doubled);
	}

	private void click(Entry entry, boolean right) {
		Item item = entry.stack.getItem();
		boolean on = this.chosen(entry.id);
		switch (this.mode) {
			case PULL_OUT -> ModConfig.togglePullOut(item);
			case DROP -> ModConfig.toggleDropProtection(item);
			case HIGHLIGHT -> {
				if (right && on) {
					HighlightStyle style = ModConfig.style(entry.id);
					int next = 0;
					for (int i = 0; i < COLORS.length; i++) {
						if ((COLORS[i] & 0xFFFFFF) == (style.rgb() & 0xFFFFFF)) {
							next = (i + 1) % COLORS.length;
						}
					}
					style.setRgb(COLORS[next]);
				} else if (on) {
					ModConfig.removeHighlight(entry.id);
				} else {
					ModConfig.addHighlight(item);
				}
			}
		}
		ModConfig.save();
	}

	@Override
	protected boolean scrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		int maxScroll = Math.max(0, (this.shown.size() + this.cols - 1) / this.cols - this.rows);
		this.scroll = Math.max(0, Math.min(maxScroll, this.scroll - (int) Math.signum(scrollY)));
		return true;
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (event.key() == 256) {
			this.onClose();
			return true;
		}
		return super.keyPressed(event);
	}

	@Override
	public void onClose() {
		ModConfig.save();
		this.minecraft.setScreen(this.parent);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
