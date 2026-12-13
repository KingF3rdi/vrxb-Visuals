package dev.itemtweaks.screen;

import org.lwjgl.glfw.GLFW;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Renderable;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.chat.Component;

public final class LeaveConfirmScreen extends Screen {
	private static final int LOCK_TICKS = 20;

	private ThemedButton leaveButton;
	private int lockTicks = LOCK_TICKS;

	public LeaveConfirmScreen() {
		super(Component.literal("Leave this world?"));
	}

	@Override
	protected void init() {
		int center = this.width / 2;
		int y = this.height / 2 + 8;
		this.addRenderableWidget(new ThemedButton(center - 104, y, 96, 20, Component.literal("Stay"), button -> this.stay()));
		this.leaveButton = this.addRenderableWidget(new ThemedButton(center + 8, y, 96, 20, Component.literal("Leave"), button -> this.leave()));
		this.leaveButton.active = this.lockTicks == 0;
		this.refreshLeaveLabel();
	}

	@Override
	public void tick() {
		super.tick();
		if (this.lockTicks > 0) {
			this.lockTicks--;
			this.leaveButton.active = this.lockTicks == 0;
			this.refreshLeaveLabel();
		}
	}

	@Override
	public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent event, boolean doubled) {
		if (this.lockTicks > 0 && this.leaveButton.isMouseOver(event.x(), event.y())) {
			return true;
		}
		return super.mouseClicked(event, doubled);
	}

	@Override
	public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		ThemePaint.backdrop(graphics, this.width, this.height);
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		this.renderBackground(graphics, mouseX, mouseY, partialTick);
		int cardW = Math.min(300, Math.max(220, this.width - 24));
		int cardH = 112;
		int x = (this.width - cardW) / 2;
		int y = (this.height - cardH) / 2;
		ThemePaint.card(graphics, x, y, cardW, cardH);
		String action = this.minecraft.isLocalServer() ? "Save and quit" : "Disconnect";
		graphics.drawCenteredString(this.font, "Leave this world?", this.width / 2, y + 16, ThemePaint.ink());
		String detail = this.lockTicks > 0
			? "Leave unlocks in a moment, so a double-click cannot quit."
			: action + " still needs this click.";
		graphics.drawCenteredString(this.font, detail, this.width / 2, y + 34, ThemePaint.muted());
		for (GuiEventListener child : this.children()) {
			if (child instanceof Renderable renderable) {
				renderable.render(graphics, mouseX, mouseY, partialTick);
			}
		}
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (event.key() == GLFW.GLFW_KEY_ESCAPE) {
			this.stay();
			return true;
		}
		return super.keyPressed(event);
	}

	private void refreshLeaveLabel() {
		if (this.lockTicks <= 0) {
			this.leaveButton.setMessage(Component.literal("Leave"));
			return;
		}
		int seconds = (this.lockTicks + 19) / 20;
		this.leaveButton.setMessage(Component.literal("Leave " + seconds));
	}

	private void stay() {
		this.minecraft.setScreen(new PauseScreen(true));
	}

	private void leave() {
		if (this.lockTicks > 0) {
			return;
		}
		this.minecraft.disconnectFromWorld(ClientLevel.DEFAULT_QUIT_MESSAGE);
	}
}
