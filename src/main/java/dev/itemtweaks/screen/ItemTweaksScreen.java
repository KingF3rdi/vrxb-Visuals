package dev.itemtweaks.screen;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

import org.lwjgl.glfw.GLFW;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Renderable;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import dev.itemtweaks.config.ArmorHudOptions;
import dev.itemtweaks.config.HighlightStyle;
import dev.itemtweaks.config.ModConfig;
import dev.itemtweaks.config.Theme;
import dev.itemtweaks.feature.ArmorHud;
import dev.itemtweaks.hud.HudEditorScreen;

public final class ItemTweaksScreen extends Screen {
	private static final int ROW = 22;
	private static final int[] SWATCHES = {
		0x3DDCFF, 0xFFD45A, 0xFF6AD5, 0x7DFF6A, 0xFF8A3D, 0xB388FF, 0xFF5D5D, 0xFFFFFF, 0xF4F7FB, 0x1A1A1A
	};

	private final Screen parent;
	private final List<ItemEntry> catalog = new ArrayList<>();
	private final List<ItemEntry> filtered = new ArrayList<>();

	private Page page = Page.PULL_OUT;
	private EditBox search;
	private EditBox hexBox;
	private ValueSlider opacitySlider;
	private Button solidButton;
	private Button glowButton;
	private Button pullTab;
	private Button highlightTab;
	private Button dropTab;
	private Button armorTab;
	private Button leaveTab;
	private Button lookTab;
	private Button clearButton;
	private Button leaveToggle;
	private Button armorToggle;
	private Button layoutList;
	private Button layoutHotbar;
	private Button readoutNumber;
	private Button readoutBar;
	private Button readoutPercent;
	private Button textBackground;
	private Button editHud;
	private Button bgSolid;
	private Button bgGradient;
	private Button bgGlass;
	private Button btnFlat;
	private Button btnOutline;
	private Button btnSoft;
	private Button tonePanel;
	private Button toneAccent;
	private Button toneButton;
	private Tone tone = Tone.PANEL;
	private String editingId;
	private boolean syncingColor;
	private int searchScroll;
	private int selectedScroll;
	private ItemStack tooltipStack;
	private float hue;
	private float saturation = 1.0F;
	private float value = 1.0F;
	private Drag drag = Drag.NONE;

	public ItemTweaksScreen(Screen parent) {
		super(Component.literal("Item Tweaks"));
		this.parent = parent;
		for (Item item : BuiltInRegistries.ITEM) {
			if (item == Items.AIR) {
				continue;
			}
			ItemStack stack = new ItemStack(item);
			Identifier id = BuiltInRegistries.ITEM.getKey(item);
			String name = stack.getHoverName().getString();
			String blob = (name + " " + id).toLowerCase(Locale.ROOT);
			this.catalog.add(new ItemEntry(id.toString(), name, stack, blob));
		}
		this.catalog.sort(Comparator.comparing(entry -> entry.name.toLowerCase(Locale.ROOT)));
		this.filtered.addAll(this.catalog);
	}

	public Screen parent() {
		return this.parent;
	}

	@Override
	protected void init() {
		String typed = this.search == null ? "" : this.search.getValue();
		this.pullTab = this.button(Component.empty(), button -> this.setPage(Page.PULL_OUT));
		this.highlightTab = this.button(Component.empty(), button -> this.setPage(Page.HIGHLIGHT));
		this.dropTab = this.button(Component.empty(), button -> this.setPage(Page.DROP));
		this.armorTab = this.button(Component.literal("Armor"), button -> this.setPage(Page.ARMOR));
		this.leaveTab = this.button(Component.literal("Leave"), button -> this.setPage(Page.LEAVE));
		this.lookTab = this.button(Component.literal("Look"), button -> this.setPage(Page.LOOK));

		this.search = new EditBox(this.font, 0, 0, 20, 20, Component.literal("Search"));
		this.search.setMaxLength(64);
		this.search.setHint(Component.literal("Search name or id"));
		this.search.setValue(typed);
		this.search.setResponder(this::onSearch);
		this.addRenderableWidget(this.search);

		this.clearButton = this.button(Component.literal("Clear"), button -> this.clearPage());
		this.button(Component.literal("Done"), button -> this.minecraft.setScreen(this.parent));

		this.opacitySlider = this.addRenderableWidget(new ValueSlider(0, 0, 20, 18, 0.0, ratio -> Component.literal("Opacity " + Math.round(ratio * 100.0) + "%"), this::onOpacity));
		this.solidButton = this.button(Component.literal("Solid"), button -> this.setShape(HighlightStyle.Shape.SOLID));
		this.glowButton = this.button(Component.literal("Glow"), button -> this.setShape(HighlightStyle.Shape.GLOW));
		this.leaveToggle = this.button(Component.empty(), button -> this.toggleLeave());
		this.armorToggle = this.button(Component.empty(), button -> this.toggleArmor());
		this.layoutList = this.button(Component.literal("List"), button -> ModConfig.setArmorLayout(ArmorHudOptions.Layout.LIST));
		this.layoutHotbar = this.button(Component.literal("Hotbar"), button -> ModConfig.setArmorLayout(ArmorHudOptions.Layout.HOTBAR));
		this.readoutNumber = this.button(Component.literal("Number"), button -> ModConfig.setArmorReadout(ArmorHudOptions.Readout.NUMBER));
		this.readoutBar = this.button(Component.literal("Bar"), button -> ModConfig.setArmorReadout(ArmorHudOptions.Readout.BAR));
		this.readoutPercent = this.button(Component.literal("Percent"), button -> ModConfig.setArmorReadout(ArmorHudOptions.Readout.PERCENT));
		this.textBackground = this.button(Component.empty(), button -> this.toggleTextBackground());
		this.editHud = this.button(Component.literal("Edit HUD"), button -> this.minecraft.setScreen(new HudEditorScreen(this)));
		this.bgSolid = this.button(Component.literal("Solid"), button -> this.setBackground(Theme.Background.SOLID));
		this.bgGradient = this.button(Component.literal("Gradient"), button -> this.setBackground(Theme.Background.GRADIENT));
		this.bgGlass = this.button(Component.literal("Glass"), button -> this.setBackground(Theme.Background.GLASS));
		this.btnFlat = this.button(Component.literal("Flat"), button -> this.setButtons(Theme.Buttons.FLAT));
		this.btnOutline = this.button(Component.literal("Outline"), button -> this.setButtons(Theme.Buttons.OUTLINE));
		this.btnSoft = this.button(Component.literal("Soft"), button -> this.setButtons(Theme.Buttons.SOFT));
		this.tonePanel = this.button(Component.literal("Panel"), button -> this.setTone(Tone.PANEL));
		this.toneAccent = this.button(Component.literal("Accent"), button -> this.setTone(Tone.ACCENT));
		this.toneButton = this.button(Component.literal("Button"), button -> this.setTone(Tone.BUTTON));
		this.hexBox = new EditBox(this.font, 0, 0, 20, 18, Component.literal("Hex"));
		this.hexBox.setMaxLength(9);
		this.hexBox.setHint(Component.literal("#RRGGBBAA"));
		this.hexBox.setResponder(this::onHex);
		this.addRenderableWidget(this.hexBox);

		this.placeWidgets();
		this.refreshTabs();
		this.applyFilter(this.search.getValue());
		this.syncColorWidgets();
		this.setInitialFocus(this.search);
	}

	@Override
	public void removed() {
		ModConfig.save();
		super.removed();
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		int key = event.key();
		if (key == GLFW.GLFW_KEY_ESCAPE) {
			this.minecraft.setScreen(this.parent);
			return true;
		}
		if (this.itemPage() && (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) && this.search.isFocused() && !this.filtered.isEmpty()) {
			this.activate(this.filtered.getFirst(), false);
			return true;
		}
		return super.keyPressed(event);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		if (!this.itemPage()) {
			return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
		}
		Layout layout = this.layout(false);
		if (layout.search.contains(mouseX, mouseY)) {
			this.searchScroll = this.scrollTo(this.searchScroll, scrollY, this.filtered.size(), layout.search.h);
			return true;
		}
		if (layout.selected.contains(mouseX, mouseY)) {
			this.selectedScroll = this.scrollTo(this.selectedScroll, scrollY, this.selectedEntries().size(), layout.selected.h);
			return true;
		}
		return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
		if (super.mouseClicked(event, doubled)) {
			return true;
		}
		double mouseX = event.x();
		double mouseY = event.y();
		int button = event.button();
		if (button != GLFW.GLFW_MOUSE_BUTTON_LEFT && button != GLFW.GLFW_MOUSE_BUTTON_RIGHT) {
			return false;
		}

		Layout layout = this.layout(this.colorOn());
		if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT && this.picking()) {
			if (layout.field.contains(mouseX, mouseY)) {
				this.drag = Drag.FIELD;
				this.pickField(layout, mouseX, mouseY);
				return true;
			}
			if (layout.hue.contains(mouseX, mouseY)) {
				this.drag = Drag.HUE;
				this.pickHue(layout, mouseY);
				return true;
			}
			int swatch = this.swatchAt(layout, mouseX, mouseY);
			if (swatch >= 0) {
				this.applyRgb(SWATCHES[swatch]);
				return true;
			}
		}

		if (!this.itemPage()) {
			return false;
		}

		ItemEntry searchHit = this.rowAt(layout.search, this.filtered, this.searchScroll, mouseX, mouseY);
		if (searchHit != null) {
			this.activate(searchHit, button == GLFW.GLFW_MOUSE_BUTTON_RIGHT);
			return true;
		}

		List<ItemEntry> selected = this.selectedEntries();
		ItemEntry selectedHit = this.rowAt(layout.selected, selected, this.selectedScroll, mouseX, mouseY);
		if (selectedHit != null) {
			boolean remove = button == GLFW.GLFW_MOUSE_BUTTON_RIGHT || mouseX >= layout.selected.x + layout.selected.w - 22;
			if (remove) {
				this.remove(selectedHit.id);
			} else if (this.page == Page.HIGHLIGHT) {
				this.editingId = selectedHit.id;
				this.syncColorWidgets();
			}
			return true;
		}
		return false;
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
		if (this.drag != Drag.NONE && this.picking()) {
			Layout layout = this.layout(true);
			if (this.drag == Drag.FIELD) {
				this.pickField(layout, event.x(), event.y());
			} else {
				this.pickHue(layout, event.y());
			}
			return true;
		}
		return super.mouseDragged(event, dragX, dragY);
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		this.drag = Drag.NONE;
		return super.mouseReleased(event);
	}

	@Override
	public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		ThemePaint.backdrop(graphics, this.width, this.height);
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		this.tooltipStack = null;
		this.renderBackground(graphics, mouseX, mouseY, partialTick);
		Layout layout = this.layout(this.colorOn());
		Rect card = layout.card;

		ThemePaint.card(graphics, card.x, card.y, card.w, card.h);
		graphics.drawString(this.font, "Item Tweaks", card.x + 16, card.y + 12, ThemePaint.ink(), false);
		graphics.drawString(this.font, this.fit(this.page.hint, card.w - 96), card.x + 16, card.y + 24, ThemePaint.muted(), false);
		ThemePaint.panel(graphics, layout.nav.x, layout.nav.y, layout.nav.w, layout.nav.h);
		graphics.drawString(this.font, "Overview", layout.nav.x + 8, layout.nav.y + 7, ThemePaint.muted(), false);

		if (this.itemPage()) {
			this.drawList(graphics, layout.search, "All items", this.filtered, this.searchScroll, mouseX, mouseY, false);
			this.drawList(graphics, layout.selected, this.page.selectedTitle, this.selectedEntries(), this.selectedScroll, mouseX, mouseY, true);
		} else if (this.page == Page.LOOK) {
			this.drawLook(graphics, layout);
		} else if (this.page == Page.ARMOR) {
			this.drawArmor(graphics, layout);
		} else {
			this.drawLeave(graphics, layout);
		}
		if (this.colorOn() && (this.page == Page.LOOK || this.page == Page.HIGHLIGHT)) {
			this.drawColorPanel(graphics, layout);
		}

		for (GuiEventListener child : this.children()) {
			if (child instanceof Renderable renderable) {
				renderable.render(graphics, mouseX, mouseY, partialTick);
			}
		}
		this.drawTabMark(graphics, layout);
		this.drawNavStatus(graphics);
		this.drawShapeMark(graphics);
		this.drawLookMarks(graphics);
		this.drawArmorMarks(graphics);

		if (this.tooltipStack != null) {
			graphics.setTooltipForNextFrame(this.font, this.tooltipStack, mouseX, mouseY);
		}
		graphics.renderDeferredElements();
	}

	private void drawTabMark(GuiGraphics graphics, Layout layout) {
		Button active = switch (this.page) {
			case PULL_OUT -> this.pullTab;
			case HIGHLIGHT -> this.highlightTab;
			case DROP -> this.dropTab;
			case ARMOR -> this.armorTab;
			case LEAVE -> this.leaveTab;
			case LOOK -> this.lookTab;
		};
		this.mark(graphics, active);
	}

	private void drawShapeMark(GuiGraphics graphics) {
		if (this.page != Page.HIGHLIGHT || this.editingId == null) {
			return;
		}
		HighlightStyle style = ModConfig.style(this.editingId);
		if (style == null) {
			return;
		}
		this.mark(graphics, style.glow() ? this.glowButton : this.solidButton);
	}

	private void drawLookMarks(GuiGraphics graphics) {
		if (this.page != Page.LOOK) {
			return;
		}
		Theme theme = ModConfig.theme();
		this.mark(graphics, switch (theme.background()) {
			case SOLID -> this.bgSolid;
			case GRADIENT -> this.bgGradient;
			case GLASS -> this.bgGlass;
		});
		this.mark(graphics, switch (theme.buttons()) {
			case FLAT -> this.btnFlat;
			case OUTLINE -> this.btnOutline;
			case SOFT -> this.btnSoft;
		});
		this.mark(graphics, switch (this.tone) {
			case PANEL -> this.tonePanel;
			case ACCENT -> this.toneAccent;
			case BUTTON -> this.toneButton;
		});
	}

	private void mark(GuiGraphics graphics, Button button) {
		ThemePaint.fill(graphics, button.getX() + 4, button.getY() + 5, 3, Math.max(4, button.getHeight() - 10), 2, ModConfig.theme().accentArgb());
	}

	private void drawNavStatus(GuiGraphics graphics) {
		this.drawStatus(graphics, this.pullTab, Integer.toString(ModConfig.noPullOutIds().size()));
		this.drawStatus(graphics, this.highlightTab, Integer.toString(ModConfig.highlightIds().size()));
		this.drawStatus(graphics, this.dropTab, Integer.toString(ModConfig.dropProtectionIds().size()));
		this.drawStatus(graphics, this.armorTab, ModConfig.armorHud() ? "On" : "Off");
		this.drawStatus(graphics, this.leaveTab, ModConfig.leaveConfirm() ? "On" : "Off");
		String look = ModConfig.theme().backgroundName();
		this.drawStatus(graphics, this.lookTab, Character.toUpperCase(look.charAt(0)) + look.substring(1));
	}

	private void drawStatus(GuiGraphics graphics, Button button, String status) {
		int x = button.getX() + button.getWidth() - 8 - this.font.width(status);
		int y = button.getY() + (button.getHeight() - 8) / 2;
		graphics.drawString(this.font, status, x, y, ThemePaint.muted(), false);
	}

	private void drawList(GuiGraphics graphics, Rect rect, String title, List<ItemEntry> entries, int scroll, int mouseX, int mouseY, boolean selectedList) {
		ThemePaint.panel(graphics, rect.x, rect.y, rect.w, rect.h);
		graphics.drawString(this.font, title, rect.x + 10, rect.y + 7, 0xFFE8EEF4, false);
		String count = Integer.toString(entries.size());
		graphics.drawString(this.font, count, rect.x + rect.w - 8 - this.font.width(count), rect.y + 6, 0xFF8E9AAB, false);

		Rect body = rect.body();
		if (entries.isEmpty()) {
			String empty = selectedList ? "Nothing selected." : "No matches.";
			graphics.drawString(this.font, empty, body.x + 8, body.y + 8, 0xFF8E9AAB, false);
			return;
		}

		graphics.enableScissor(body.x, body.y, body.x + body.w, body.y + body.h);
		int first = Math.max(0, scroll / ROW);
		for (int index = first; index < entries.size(); index++) {
			int y = body.y - (scroll % ROW) + (index - first) * ROW;
			if (y > body.y + body.h) {
				break;
			}
			ItemEntry entry = entries.get(index);
			boolean hover = body.contains(mouseX, mouseY) && mouseY >= y && mouseY < y + ROW;
			boolean chosen = this.isChosen(entry.id);
			boolean editing = entry.id.equals(this.editingId) && this.page == Page.HIGHLIGHT;
			if (editing) {
				ThemePaint.fill(graphics, body.x + 2, y + 1, body.w - 4, ROW - 3, 4, 0x553DDCFF);
			} else if (hover) {
				ThemePaint.fill(graphics, body.x + 2, y + 1, body.w - 4, ROW - 3, 4, 0x332C3A4A);
			}
			if (chosen) {
				int marker = this.page == Page.HIGHLIGHT && ModConfig.style(entry.id) != null
					? 0xFF000000 | ModConfig.style(entry.id).rgb()
					: 0xFF3DDCFF;
				ThemePaint.fill(graphics, body.x + 2, y + 6, 3, ROW - 12, 2, marker);
			}
			graphics.renderItem(entry.stack, body.x + 8, y + 2);
			graphics.drawString(this.font, this.fit(entry.name, body.w - (selectedList ? 54 : 36)), body.x + 28, y + 6, 0xFFF4F7FB, false);
			if (selectedList) {
				graphics.drawString(this.font, "x", body.x + body.w - 14, y + 6, hover ? 0xFFFF8D8D : 0xFF8E9AAB, false);
			}
			if (hover) {
				this.tooltipStack = entry.stack;
			}
		}
		graphics.disableScissor();

		int max = Math.max(0, entries.size() * ROW - body.h);
		if (max > 0) {
			int barH = Math.max(12, body.h * body.h / (entries.size() * ROW));
			int barY = body.y + (int) ((body.h - barH) * (scroll / (float) max));
			ThemePaint.fill(graphics, rect.x + rect.w - 6, barY, 3, barH, 2, 0xFF3DDCFF);
		}
	}

	private void drawColorPanel(GuiGraphics graphics, Layout layout) {
		Rect panel = layout.color;
		ThemePaint.panel(graphics, panel.x, panel.y, panel.w, panel.h);
		graphics.drawString(this.font, "Color", panel.x + 8, panel.y + 6, 0xFFE8EEF4, false);
		if (this.page == Page.HIGHLIGHT && (this.editingId == null || ModConfig.style(this.editingId) == null)) {
			graphics.drawString(this.font, "Select an item to set its color.", panel.x + 48, panel.y + 6, 0xFF8E9AAB, false);
		}

		HighlightStyle style = this.editingId == null ? null : ModConfig.style(this.editingId);
		int hueRgb = hsvToRgb(this.hue, 1.0F, 1.0F) | 0xFF000000;
		for (int i = 0; i < layout.field.w; i++) {
			float amount = layout.field.w == 1 ? 1.0F : i / (float) (layout.field.w - 1);
			int column = lerpRgb(0xFFFFFF, hueRgb, amount);
			graphics.fill(layout.field.x + i, layout.field.y, layout.field.x + i + 1, layout.field.y + layout.field.h, column);
		}
		for (int i = 0; i < layout.field.h; i++) {
			float darkness = layout.field.h == 1 ? 1.0F : i / (float) (layout.field.h - 1);
			int alpha = Math.round(darkness * 255.0F);
			graphics.fill(layout.field.x, layout.field.y + i, layout.field.x + layout.field.w, layout.field.y + i + 1, alpha << 24);
		}
		for (int i = 0; i < layout.hue.h; i++) {
			float hueStep = layout.hue.h == 1 ? 0.0F : i / (float) (layout.hue.h - 1);
			graphics.fill(layout.hue.x, layout.hue.y + i, layout.hue.x + layout.hue.w, layout.hue.y + i + 1, 0xFF000000 | hsvToRgb(hueStep, 1.0F, 1.0F));
		}
		graphics.renderOutline(layout.field.x, layout.field.y, layout.field.w, layout.field.h, 0xFF000000);
		graphics.renderOutline(layout.hue.x, layout.hue.y, layout.hue.w, layout.hue.h, 0xFF000000);

		int currentRgb = this.page == Page.LOOK ? this.toneRgb() : (style == null ? -1 : style.rgb());
		if (currentRgb >= 0) {
			int cx = layout.field.x + Math.round(this.saturation * (layout.field.w - 1));
			int cy = layout.field.y + Math.round((1.0F - this.value) * (layout.field.h - 1));
			graphics.renderOutline(cx - 3, cy - 3, 7, 7, 0xFF000000);
			graphics.renderOutline(cx - 2, cy - 2, 5, 5, 0xFFFFFFFF);
			int hy = layout.hue.y + Math.round(this.hue * (layout.hue.h - 1));
			graphics.fill(layout.hue.x - 2, hy - 1, layout.hue.x + layout.hue.w + 2, hy + 2, 0xFFFFFFFF);

			int preview = this.page == Page.LOOK ? this.toneArgb() : style.argb();
			graphics.fill(layout.preview.x, layout.preview.y, layout.preview.x + layout.preview.w, layout.preview.y + layout.preview.h, preview);
			graphics.renderOutline(layout.preview.x, layout.preview.y, layout.preview.w, layout.preview.h, 0xFFFFFFFF);
		}

		for (int i = 0; i < SWATCHES.length; i++) {
			int x = layout.swatchX + (i % 5) * 14;
			int y = layout.swatchY + (i / 5) * 14;
			if (y + 12 > panel.y + panel.h - 4 || x + 12 > panel.x + panel.w - 4) {
				continue;
			}
			graphics.fill(x, y, x + 12, y + 12, 0xFF000000 | SWATCHES[i]);
			if (currentRgb == SWATCHES[i]) {
				graphics.renderOutline(x - 1, y - 1, 14, 14, 0xFFFFFFFF);
			}
		}
	}

	private void placeWidgets() {
		Layout layout = this.layout(this.colorOn());
		Layout colorLayout = this.layout(true);
		Rect card = layout.card;
		Rect nav = layout.nav;
		Button[] tabs = { this.pullTab, this.highlightTab, this.dropTab, this.armorTab, this.leaveTab, this.lookTab };
		int tabGap = 3;
		int tabH = Math.max(16, Math.min(22, (nav.h - 28 - tabGap * (tabs.length - 1)) / tabs.length));
		for (int i = 0; i < tabs.length; i++) {
			tabs[i].setX(nav.x + 4);
			tabs[i].setY(nav.y + 22 + i * (tabH + tabGap));
			tabs[i].setWidth(Math.max(20, nav.w - 8));
			tabs[i].setHeight(tabH);
		}

		int contentX = nav.x + nav.w + 8;
		int contentW = card.x + card.w - 10 - contentX;
		this.search.setX(contentX);
		this.search.setY(card.y + 42);
		this.search.setWidth(Math.max(40, contentW - 76));
		this.clearButton.setX(contentX + Math.max(40, contentW - 70));
		this.clearButton.setY(card.y + 42);
		this.clearButton.setWidth(70);

		Button done = null;
		for (GuiEventListener child : this.children()) {
			if (child instanceof Button button && button.getMessage().getString().equals("Done")) {
				done = button;
			}
		}
		if (done != null) {
			done.setX(card.x + card.w - 12 - 56);
			done.setY(card.y + 10);
			done.setWidth(56);
			done.setHeight(16);
		}

		int controlsX = colorLayout.hue.x + colorLayout.hue.w + 40;
		int controlsW = Math.max(70, colorLayout.color.x + colorLayout.color.w - 8 - controlsX);
		this.hexBox.setX(controlsX);
		this.hexBox.setY(colorLayout.preview.y);
		this.hexBox.setWidth(Math.min(110, controlsW));
		this.opacitySlider.setX(controlsX);
		this.opacitySlider.setY(colorLayout.preview.y + 24);
		this.opacitySlider.setWidth(controlsW);
		this.opacitySlider.setHeight(18);

		this.glowButton.setWidth(52);
		this.glowButton.setHeight(16);
		this.glowButton.setX(colorLayout.color.x + colorLayout.color.w - 8 - 52);
		this.glowButton.setY(colorLayout.color.y + 4);
		this.solidButton.setWidth(52);
		this.solidButton.setHeight(16);
		this.solidButton.setX(this.glowButton.getX() - 4 - 52);
		this.solidButton.setY(colorLayout.color.y + 4);

		int styleW = Math.max(36, (layout.search.w - 16 - 8) / 3);
		this.placeRow(layout.search.x + 8, layout.search.y + 18, styleW, this.bgSolid, this.bgGradient, this.bgGlass);
		this.placeRow(layout.search.x + 8, layout.search.y + 52, styleW, this.btnFlat, this.btnOutline, this.btnSoft);

		int toneW = Math.max(40, layout.selected.w - 16);
		this.tonePanel.setX(layout.selected.x + 8);
		this.tonePanel.setY(layout.selected.y + 22);
		this.tonePanel.setWidth(toneW);
		this.tonePanel.setHeight(16);
		this.toneAccent.setX(layout.selected.x + 8);
		this.toneAccent.setY(layout.selected.y + 42);
		this.toneAccent.setWidth(toneW);
		this.toneAccent.setHeight(16);
		this.toneButton.setX(layout.selected.x + 8);
		this.toneButton.setY(layout.selected.y + 62);
		this.toneButton.setWidth(toneW);
		this.toneButton.setHeight(16);

		int toggleW = Math.min(180, Math.max(120, card.w - 48));
		this.leaveToggle.setWidth(toggleW);
		this.leaveToggle.setHeight(20);
		this.leaveToggle.setX(card.x + (card.w - toggleW) / 2);
		this.leaveToggle.setY(layout.search.y + 58);

		this.armorToggle.setWidth(Math.min(160, Math.max(96, layout.search.w - 16)));
		this.armorToggle.setHeight(16);
		this.armorToggle.setX(layout.search.x + 8);
		this.armorToggle.setY(layout.search.y + 18);
		int layoutW = Math.max(48, (layout.search.w - 20) / 2);
		this.layoutList.setX(layout.search.x + 8);
		this.layoutList.setY(layout.search.y + 52);
		this.layoutList.setWidth(layoutW);
		this.layoutList.setHeight(16);
		this.layoutHotbar.setX(layout.search.x + 12 + layoutW);
		this.layoutHotbar.setY(layout.search.y + 52);
		this.layoutHotbar.setWidth(layoutW);
		this.layoutHotbar.setHeight(16);
		int readoutW = Math.max(36, (layout.search.w - 16 - 8) / 3);
		this.placeRow(layout.search.x + 8, layout.search.y + 86, readoutW, this.readoutNumber, this.readoutBar, this.readoutPercent);
		int armorW = Math.max(96, layout.search.w - 16);
		this.textBackground.setX(layout.search.x + 8);
		this.textBackground.setY(layout.search.y + 110);
		this.textBackground.setWidth(armorW);
		this.textBackground.setHeight(16);
		this.editHud.setX(layout.search.x + 8);
		this.editHud.setY(layout.search.y + 130);
		this.editHud.setWidth(88);
		this.editHud.setHeight(16);
	}

	private void placeRow(int x, int y, int width, Button first, Button second, Button third) {
		first.setX(x);
		first.setY(y);
		first.setWidth(width);
		first.setHeight(16);
		second.setX(x + width + 4);
		second.setY(y);
		second.setWidth(width);
		second.setHeight(16);
		third.setX(x + (width + 4) * 2);
		third.setY(y);
		third.setWidth(width);
		third.setHeight(16);
	}

	private void pickField(Layout layout, double mouseX, double mouseY) {
		this.saturation = Mth.clamp((float) ((mouseX - layout.field.x) / Math.max(1, layout.field.w - 1)), 0.0F, 1.0F);
		this.value = 1.0F - Mth.clamp((float) ((mouseY - layout.field.y) / Math.max(1, layout.field.h - 1)), 0.0F, 1.0F);
		this.applyRgb(hsvToRgb(this.hue, this.saturation, this.value));
	}

	private void pickHue(Layout layout, double mouseY) {
		this.hue = Mth.clamp((float) ((mouseY - layout.hue.y) / Math.max(1, layout.hue.h - 1)), 0.0F, 1.0F);
		this.applyRgb(hsvToRgb(this.hue, this.saturation, this.value));
	}

	private int swatchAt(Layout layout, double mouseX, double mouseY) {
		Rect panel = layout.color;
		for (int i = 0; i < SWATCHES.length; i++) {
			int x = layout.swatchX + (i % 5) * 14;
			int y = layout.swatchY + (i / 5) * 14;
			if (y + 12 > panel.y + panel.h - 4 || x + 12 > panel.x + panel.w - 4) {
				continue;
			}
			if (mouseX >= x && mouseX < x + 12 && mouseY >= y && mouseY < y + 12) {
				return i;
			}
		}
		return -1;
	}

	private void onSearch(String query) {
		this.searchScroll = 0;
		this.applyFilter(query);
	}

	private void applyFilter(String query) {
		this.filtered.clear();
		String needle = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
		if (needle.isEmpty()) {
			this.filtered.addAll(this.catalog);
			return;
		}
		String[] words = needle.split("\\s+");
		for (ItemEntry entry : this.catalog) {
			boolean match = true;
			for (String word : words) {
				if (!entry.search.contains(word)) {
					match = false;
					break;
				}
			}
			if (match) {
				this.filtered.add(entry);
			}
		}
	}

	private void setPage(Page page) {
		this.page = page;
		this.selectedScroll = 0;
		this.drag = Drag.NONE;
		if (page != Page.HIGHLIGHT) {
			this.editingId = null;
		}
		this.refreshTabs();
		this.placeWidgets();
		this.syncColorWidgets();
	}

	private void refreshTabs() {
		this.pullTab.setMessage(Component.literal(this.tabLabel("Pull-out", ModConfig.noPullOutIds().size())));
		this.highlightTab.setMessage(Component.literal(this.tabLabel("Highlight", ModConfig.highlightIds().size())));
		this.dropTab.setMessage(Component.literal(this.tabLabel("Protect", ModConfig.dropProtectionIds().size())));
		this.armorTab.setMessage(Component.literal("Armor"));
		this.leaveTab.setMessage(Component.literal("Leave"));
		this.lookTab.setMessage(Component.literal("Look"));
		this.leaveToggle.setMessage(Component.literal(ModConfig.leaveConfirm() ? "Leave confirm: On" : "Leave confirm: Off"));
		this.armorToggle.setMessage(Component.literal(ModConfig.armorHud() ? "Armor HUD: On" : "Armor HUD: Off"));
		this.textBackground.setMessage(Component.literal(ModConfig.armorTextBackground() ? "Text background: On" : "Text background: Off"));
	}

	private String tabLabel(String name, int count) {
		return count == 0 ? name : name + " " + count;
	}

	private void activate(ItemEntry entry, boolean remove) {
		if (remove) {
			this.remove(entry.id);
			return;
		}
		Item item = entry.stack.getItem();
		switch (this.page) {
			case PULL_OUT -> {
				if (!ModConfig.hasPullOut(entry.id)) {
					ModConfig.togglePullOut(item);
				}
			}
			case DROP -> {
				if (!ModConfig.hasDropProtection(entry.id)) {
					ModConfig.toggleDropProtection(item);
				}
			}
			case HIGHLIGHT -> {
				ModConfig.addHighlight(item);
				this.editingId = entry.id;
				this.syncColorWidgets();
			}
			case LEAVE, LOOK, ARMOR -> {
			}
		}
		this.refreshTabs();
	}

	private void remove(String id) {
		switch (this.page) {
			case PULL_OUT -> {
				if (ModConfig.hasPullOut(id)) {
					ModConfig.togglePullOut(BuiltInRegistries.ITEM.getValue(Identifier.parse(id)));
				}
			}
			case DROP -> {
				if (ModConfig.hasDropProtection(id)) {
					ModConfig.toggleDropProtection(BuiltInRegistries.ITEM.getValue(Identifier.parse(id)));
				}
			}
			case HIGHLIGHT -> ModConfig.removeHighlight(id);
			case LEAVE, LOOK, ARMOR -> {
			}
		}
		if (id.equals(this.editingId)) {
			this.editingId = null;
			this.syncColorWidgets();
		}
		this.refreshTabs();
	}

	private void clearPage() {
		switch (this.page) {
			case PULL_OUT -> ModConfig.clearPullOut();
			case DROP -> ModConfig.clearDropProtection();
			case HIGHLIGHT -> {
				ModConfig.clearHighlights();
				this.editingId = null;
				this.syncColorWidgets();
			}
			case LEAVE, LOOK, ARMOR -> {
			}
		}
		this.selectedScroll = 0;
		this.refreshTabs();
	}

	private void setShape(HighlightStyle.Shape shape) {
		if (this.editingId == null) {
			return;
		}
		HighlightStyle style = ModConfig.style(this.editingId);
		if (style == null) {
			return;
		}
		style.setShape(shape);
	}

	private void onOpacity(double ratio) {
		if (this.syncingColor) {
			return;
		}
		if (this.page == Page.LOOK) {
			Theme theme = ModConfig.theme();
			if (this.tone == Tone.PANEL) {
				theme.setBackgroundOpacity((float) ratio);
			} else if (this.tone == Tone.BUTTON) {
				theme.setButtonOpacity((float) ratio);
			}
			this.syncingColor = true;
			this.hexBox.setValue(this.themeHex());
			this.syncingColor = false;
			return;
		}
		if (this.editingId == null) {
			return;
		}
		HighlightStyle style = ModConfig.style(this.editingId);
		if (style == null) {
			return;
		}
		style.setOpacity((float) ratio);
		this.syncingColor = true;
		this.hexBox.setValue(style.hex());
		this.syncingColor = false;
	}

	private void onHex(String raw) {
		if (this.syncingColor) {
			return;
		}
		int[] parsed = ModConfig.parseColorAndOpacity(raw);
		if (parsed == null) {
			return;
		}
		if (this.page == Page.LOOK) {
			Theme theme = ModConfig.theme();
			switch (this.tone) {
				case PANEL -> {
					theme.setBackgroundRgb(parsed[0]);
					if (parsed[1] >= 0) {
						theme.setBackgroundOpacity(parsed[1] / 255.0F);
					}
				}
				case ACCENT -> theme.setAccentRgb(parsed[0]);
				case BUTTON -> {
					theme.setButtonRgb(parsed[0]);
					if (parsed[1] >= 0) {
						theme.setButtonOpacity(parsed[1] / 255.0F);
					}
				}
			}
			this.readHsv(this.toneRgb());
			this.syncingColor = true;
			if (this.tone != Tone.ACCENT) {
				this.opacitySlider.setRatio(this.tone == Tone.PANEL ? theme.backgroundOpacity() : theme.buttonOpacity());
			}
			this.syncingColor = false;
			return;
		}
		if (this.editingId == null) {
			return;
		}
		HighlightStyle style = ModConfig.style(this.editingId);
		if (style == null) {
			return;
		}
		style.setRgb(parsed[0]);
		if (parsed[1] >= 0) {
			style.setOpacity(parsed[1] / 255.0F);
		}
		this.readHsv(style.rgb());
		this.syncingColor = true;
		this.opacitySlider.setRatio(style.opacity());
		this.syncingColor = false;
	}

	private void applyRgb(int rgb) {
		if (this.page == Page.LOOK) {
			Theme theme = ModConfig.theme();
			switch (this.tone) {
				case PANEL -> theme.setBackgroundRgb(rgb);
				case ACCENT -> theme.setAccentRgb(rgb);
				case BUTTON -> theme.setButtonRgb(rgb);
			}
			this.syncingColor = true;
			this.hexBox.setValue(this.themeHex());
			this.syncingColor = false;
			return;
		}
		if (this.editingId == null) {
			return;
		}
		HighlightStyle style = ModConfig.style(this.editingId);
		if (style == null) {
			return;
		}
		style.setRgb(rgb);
		this.readHsv(rgb);
		this.syncingColor = true;
		this.hexBox.setValue(style.hex());
		this.syncingColor = false;
	}

	private void syncColorWidgets() {
		boolean items = this.itemPage();
		this.search.visible = items;
		this.clearButton.visible = items;
		boolean look = this.page == Page.LOOK;
		boolean show = this.page == Page.HIGHLIGHT && this.editingId != null && ModConfig.style(this.editingId) != null;
		this.opacitySlider.visible = show || (look && this.tone != Tone.ACCENT);
		this.hexBox.visible = show || look;
		this.solidButton.visible = show;
		this.glowButton.visible = show;
		this.bgSolid.visible = look;
		this.bgGradient.visible = look;
		this.bgGlass.visible = look;
		this.btnFlat.visible = look;
		this.btnOutline.visible = look;
		this.btnSoft.visible = look;
		this.tonePanel.visible = look;
		this.toneAccent.visible = look;
		this.toneButton.visible = look;
		this.leaveToggle.visible = this.page == Page.LEAVE;
		boolean armor = this.page == Page.ARMOR;
		this.armorToggle.visible = armor;
		this.layoutList.visible = armor;
		this.layoutHotbar.visible = armor;
		this.readoutNumber.visible = armor;
		this.readoutBar.visible = armor;
		this.readoutPercent.visible = armor;
		this.textBackground.visible = armor;
		this.editHud.visible = armor;
		if (look) {
			this.readHsv(this.toneRgb());
			this.syncingColor = true;
			this.hexBox.setValue(this.themeHex());
			if (this.tone == Tone.PANEL) {
				this.opacitySlider.setRatio(ModConfig.theme().backgroundOpacity());
			} else if (this.tone == Tone.BUTTON) {
				this.opacitySlider.setRatio(ModConfig.theme().buttonOpacity());
			}
			this.syncingColor = false;
			return;
		}
		if (!show) {
			return;
		}
		HighlightStyle style = ModConfig.style(this.editingId);
		this.readHsv(style.rgb());
		this.syncingColor = true;
		this.opacitySlider.setRatio(style.opacity());
		this.hexBox.setValue(style.hex());
		this.syncingColor = false;
	}

	private void readHsv(int rgb) {
		float[] hsv = rgbToHsv(rgb);
		if (hsv[1] > 0.001F) {
			this.hue = hsv[0];
		}
		this.saturation = hsv[1];
		this.value = hsv[2];
	}

	private List<ItemEntry> selectedEntries() {
		List<String> ids = switch (this.page) {
			case PULL_OUT -> ModConfig.noPullOutIds();
			case HIGHLIGHT -> ModConfig.highlightIds();
			case DROP -> ModConfig.dropProtectionIds();
			case LEAVE, LOOK, ARMOR -> List.of();
		};
		List<ItemEntry> entries = new ArrayList<>();
		for (String id : ids) {
			ItemEntry entry = this.find(id);
			if (entry != null) {
				entries.add(entry);
			}
		}
		return entries;
	}

	private ItemEntry find(String id) {
		for (ItemEntry entry : this.catalog) {
			if (entry.id.equals(id)) {
				return entry;
			}
		}
		return null;
	}

	private boolean isChosen(String id) {
		return switch (this.page) {
			case PULL_OUT -> ModConfig.hasPullOut(id);
			case HIGHLIGHT -> ModConfig.hasHighlight(id);
			case DROP -> ModConfig.hasDropProtection(id);
			case LEAVE, LOOK, ARMOR -> false;
		};
	}

	private ItemEntry rowAt(Rect rect, List<ItemEntry> entries, int scroll, double mouseX, double mouseY) {
		Rect body = rect.body();
		if (!body.contains(mouseX, mouseY) || entries.isEmpty()) {
			return null;
		}
		int index = (int) ((mouseY - body.y + scroll) / ROW);
		if (index < 0 || index >= entries.size()) {
			return null;
		}
		return entries.get(index);
	}

	private int scrollTo(int scroll, double wheel, int count, int viewHeight) {
		int body = Math.max(1, viewHeight - 28);
		int max = Math.max(0, count * ROW - body);
		return Mth.clamp(scroll - (int) Math.signum(wheel) * ROW, 0, max);
	}

	private Layout layout(boolean colorOn) {
		int margin = 12;
		int cardW = Math.min(760, Math.max(280, this.width - margin * 2));
		int cardH = Math.min(480, Math.max(240, this.height - margin * 2));
		int cardX = (this.width - cardW) / 2;
		int cardY = (this.height - cardH) / 2;
		int sideW = Math.min(124, Math.max(104, cardW / 5));
		Rect nav = new Rect(cardX + 12, cardY + 42, sideW, cardH - 54);
		boolean toolbar = this.itemPage();
		int listTop = cardY + 42 + (toolbar ? 28 : 0);
		int footer = 12;
		int available = cardH - (listTop - cardY) - footer;
		int colorH = 0;
		if (colorOn) {
			colorH = Math.min(108, Math.max(84, available / 2));
			if (available - colorH - 8 < 36) {
				colorH = Math.max(72, available - 44);
			}
		}
		int listBottom = cardY + cardH - footer - (colorOn ? colorH + 8 : 0);
		int gap = 8;
		int innerX = nav.x + nav.w + 8;
		int innerW = cardX + cardW - 12 - innerX;
		Rect search;
		Rect selected;
		if (innerW < 430) {
			int half = Math.max(36, (listBottom - listTop - gap) / 2);
			search = new Rect(innerX, listTop, innerW, half);
			selected = new Rect(innerX, listTop + half + gap, innerW, Math.max(32, listBottom - (listTop + half + gap)));
		} else {
			int left = (int) (innerW * 0.58);
			search = new Rect(innerX, listTop, left, Math.max(32, listBottom - listTop));
			selected = new Rect(innerX + left + gap, listTop, innerW - left - gap, Math.max(32, listBottom - listTop));
		}
		Rect color = new Rect(innerX, listBottom + 8, innerW, Math.max(0, colorH));
		int fieldSize = colorOn ? Math.min(72, Math.max(36, color.h - 30)) : 0;
		Rect field = new Rect(color.x + 8, color.y + 20, fieldSize, fieldSize);
		Rect hue = new Rect(field.x + field.w + 6, field.y, 10, fieldSize);
		Rect preview = new Rect(hue.x + hue.w + 8, field.y, 18, 18);
		int swatchX = hue.x + hue.w + 40;
		int swatchY = field.y + 46;
		return new Layout(new Rect(cardX, cardY, cardW, cardH), nav, search, selected, color, field, hue, preview, swatchX, swatchY);
	}

	private String fit(String text, int width) {
		if (this.font.width(text) <= width) {
			return text;
		}
		String ellipsis = "...";
		int budget = width - this.font.width(ellipsis);
		if (budget <= 0) {
			return ellipsis;
		}
		return this.font.plainSubstrByWidth(text, budget) + ellipsis;
	}

	private static int hsvToRgb(float hue, float saturation, float value) {
		float h = (hue % 1.0F) * 6.0F;
		if (h < 0.0F) {
			h += 6.0F;
		}
		int sector = (int) h;
		float fraction = h - sector;
		float p = value * (1.0F - saturation);
		float q = value * (1.0F - fraction * saturation);
		float t = value * (1.0F - (1.0F - fraction) * saturation);
		float red;
		float green;
		float blue;
		switch (sector) {
			case 0 -> {
				red = value;
				green = t;
				blue = p;
			}
			case 1 -> {
				red = q;
				green = value;
				blue = p;
			}
			case 2 -> {
				red = p;
				green = value;
				blue = t;
			}
			case 3 -> {
				red = p;
				green = q;
				blue = value;
			}
			case 4 -> {
				red = t;
				green = p;
				blue = value;
			}
			default -> {
				red = value;
				green = p;
				blue = q;
			}
		}
		return (Math.round(red * 255.0F) << 16) | (Math.round(green * 255.0F) << 8) | Math.round(blue * 255.0F);
	}

	private static float[] rgbToHsv(int rgb) {
		float red = ((rgb >> 16) & 0xFF) / 255.0F;
		float green = ((rgb >> 8) & 0xFF) / 255.0F;
		float blue = (rgb & 0xFF) / 255.0F;
		float max = Math.max(red, Math.max(green, blue));
		float min = Math.min(red, Math.min(green, blue));
		float delta = max - min;
		float hue = 0.0F;
		if (delta > 0.0F) {
			if (max == red) {
				hue = (green - blue) / delta;
			} else if (max == green) {
				hue = (blue - red) / delta + 2.0F;
			} else {
				hue = (red - green) / delta + 4.0F;
			}
			hue /= 6.0F;
			if (hue < 0.0F) {
				hue += 1.0F;
			}
		}
		float saturation = max == 0.0F ? 0.0F : delta / max;
		return new float[] { hue, saturation, max };
	}

	private static int lerpRgb(int from, int to, float amount) {
		int red = Math.round((((from >> 16) & 0xFF) + (((to >> 16) & 0xFF) - ((from >> 16) & 0xFF)) * amount));
		int green = Math.round((((from >> 8) & 0xFF) + (((to >> 8) & 0xFF) - ((from >> 8) & 0xFF)) * amount));
		int blue = Math.round(((from & 0xFF) + ((to & 0xFF) - (from & 0xFF)) * amount));
		return 0xFF000000 | (Mth.clamp(red, 0, 255) << 16) | (Mth.clamp(green, 0, 255) << 8) | Mth.clamp(blue, 0, 255);
	}

	private ThemedButton button(Component message, Button.OnPress onPress) {
		return this.addRenderableWidget(new ThemedButton(0, 0, 20, 20, message, onPress));
	}

	private boolean itemPage() {
		return this.page == Page.PULL_OUT || this.page == Page.HIGHLIGHT || this.page == Page.DROP;
	}

	private boolean colorOn() {
		return this.page == Page.HIGHLIGHT || this.page == Page.LOOK;
	}

	private boolean picking() {
		return this.page == Page.LOOK || (this.page == Page.HIGHLIGHT && this.editingId != null);
	}

	private void drawLook(GuiGraphics graphics, Layout layout) {
		graphics.drawString(this.font, "Background", layout.search.x + 8, layout.search.y + 4, 0xFFE8EEF4, false);
		graphics.drawString(this.font, "Buttons", layout.search.x + 8, layout.search.y + 38, 0xFFE8EEF4, false);
		graphics.drawString(this.font, "Editing", layout.selected.x + 8, layout.selected.y + 6, 0xFFE8EEF4, false);
	}

	private void drawLeave(GuiGraphics graphics, Layout layout) {
		int x = layout.card.x + 16;
		int y = layout.search.y + 8;
		int width = layout.card.w - 32;
		graphics.drawString(this.font, this.fit("Save and quit and Disconnect ask before you leave.", width), x, y, ThemePaint.ink(), false);
		graphics.drawString(this.font, this.fit("Stay returns to the pause menu. Leave disconnects.", width), x, y + 14, ThemePaint.muted(), false);
		graphics.drawString(this.font, this.fit("A kick from the server does not ask.", width), x, y + 28, ThemePaint.muted(), false);
	}

	private void toggleLeave() {
		ModConfig.setLeaveConfirm(!ModConfig.leaveConfirm());
		this.refreshTabs();
	}

	private void toggleArmor() {
		ModConfig.setArmorHud(!ModConfig.armorHud());
		this.refreshTabs();
	}

	private void toggleTextBackground() {
		ModConfig.setArmorTextBackground(!ModConfig.armorTextBackground());
		this.refreshTabs();
	}

	private void drawArmor(GuiGraphics graphics, Layout layout) {
		graphics.drawString(this.font, "Shown", layout.search.x + 8, layout.search.y + 4, 0xFFE8EEF4, false);
		graphics.drawString(this.font, "Layout", layout.search.x + 8, layout.search.y + 38, 0xFFE8EEF4, false);
		graphics.drawString(this.font, "Readout", layout.search.x + 8, layout.search.y + 72, 0xFFE8EEF4, false);
		graphics.drawString(this.font, "Preview", layout.selected.x + 8, layout.selected.y + 6, 0xFFE8EEF4, false);
		ArmorHud.preview(graphics, this.font, layout.selected.x + 8, layout.selected.y + 22);
	}

	private void drawArmorMarks(GuiGraphics graphics) {
		if (this.page != Page.ARMOR) {
			return;
		}
		this.mark(graphics, ModConfig.armorLayout() == ArmorHudOptions.Layout.HOTBAR ? this.layoutHotbar : this.layoutList);
		this.mark(graphics, switch (ModConfig.armorReadout()) {
			case NUMBER -> this.readoutNumber;
			case BAR -> this.readoutBar;
			case PERCENT -> this.readoutPercent;
		});
	}

	private void setBackground(Theme.Background background) {
		ModConfig.theme().setBackground(background);
	}

	private void setButtons(Theme.Buttons buttons) {
		ModConfig.theme().setButtons(buttons);
	}

	private void setTone(Tone tone) {
		this.tone = tone;
		this.syncColorWidgets();
	}

	private int toneRgb() {
		Theme theme = ModConfig.theme();
		return switch (this.tone) {
			case PANEL -> theme.backgroundRgb();
			case ACCENT -> theme.accentRgb();
			case BUTTON -> theme.buttonRgb();
		};
	}

	private int toneArgb() {
		Theme theme = ModConfig.theme();
		return switch (this.tone) {
			case PANEL -> theme.backgroundArgb();
			case ACCENT -> theme.accentArgb();
			case BUTTON -> theme.buttonArgb(1.0F);
		};
	}

	private String themeHex() {
		Theme theme = ModConfig.theme();
		return switch (this.tone) {
			case PANEL -> theme.backgroundHex();
			case ACCENT -> theme.accentHex();
			case BUTTON -> theme.buttonHex();
		};
	}

	private enum Tone {
		PANEL,
		ACCENT,
		BUTTON
	}

	private enum Drag {
		NONE,
		FIELD,
		HUE
	}

	private enum Page {
		PULL_OUT("Stays in your hand. The raise animation is skipped."),
		HIGHLIGHT("Solid color behind the item, in inventories, chests, and the hotbar."),
		DROP("Cannot be dropped with Q, Ctrl+Q, or a click outside."),
		ARMOR("Drag it in Edit HUD. It hides while chat is open."),
		LEAVE("Asks before you disconnect or save and quit."),
		LOOK("Background and buttons for this screen.");

		private final String hint;
		private final String selectedTitle;

		Page(String hint) {
			this.hint = hint;
			this.selectedTitle = switch (this) {
				case PULL_OUT -> "No pull-out";
				case HIGHLIGHT -> "Highlighted";
				case DROP -> "Protected";
				case ARMOR -> "Armor";
				case LEAVE -> "Leave";
				case LOOK -> "Look";
			};
		}
	}

	private record ItemEntry(String id, String name, ItemStack stack, String search) {
	}

	private record Rect(int x, int y, int w, int h) {
		private boolean contains(double mouseX, double mouseY) {
			return mouseX >= this.x && mouseX < this.x + this.w && mouseY >= this.y && mouseY < this.y + this.h;
		}

		private Rect body() {
			return new Rect(this.x + 4, this.y + 22, Math.max(1, this.w - 10), Math.max(1, this.h - 28));
		}
	}

	private record Layout(Rect card, Rect nav, Rect search, Rect selected, Rect color, Rect field, Rect hue, Rect preview, int swatchX, int swatchY) {
	}
}
