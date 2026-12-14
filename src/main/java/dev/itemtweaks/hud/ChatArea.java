package dev.itemtweaks.hud;

import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.util.Mth;

/**
 * Where chat is on screen right now, so HUD widgets can step out of its way instead of being drawn over.
 * The HUD draws before chat, so this uses the line count from the previous frame.
 */
public final class ChatArea {
	private static final long STALE_NANOS = 250_000_000L;
	private static int lines;
	private static long drawnAt;

	private ChatArea() {
	}

	public static void onLinesDrawn(int count) {
		lines = count;
		drawnAt = System.nanoTime();
	}

	/** {x0, y0, x1, y1} of the chat box in GUI pixels, or null when no chat is showing. */
	public static int[] rect(int guiWidth, int guiHeight) {
		Minecraft minecraft = Minecraft.getInstance();
		boolean open = minecraft.screen instanceof ChatScreen;
		// closed chat still shows recent messages for a few seconds; those count too
		boolean recent = lines > 0 && System.nanoTime() - drawnAt < STALE_NANOS;
		if (!open && !recent) {
			return null;
		}
		int shown = Math.max(lines, 1);
		Options options = minecraft.options;
		double scale = options.chatScale().get();
		int lineHeight = (int) (9.0 * (options.chatLineSpacing().get() + 1.0));
		int width = Mth.ceil(ChatComponent.getWidth(options.chatWidth().get()) / scale);
		int bottom = guiHeight - 40;
		int top = bottom - (int) Math.ceil(shown * lineHeight * scale);
		int right = (int) Math.ceil((width + 12) * scale);
		return new int[] {0, top, right, bottom};
	}

	/** How far up a widget at {x, y, w, h} has to move to clear the chat, or 0. */
	public static int push(int[] chat, int x, int y, int w, int h, int guiWidth, int guiHeight) {
		if (chat == null) {
			return 0;
		}
		boolean open = Minecraft.getInstance().screen instanceof ChatScreen;
		int pad = 3;
		int needed = 0;
		int chatTop = chat[1];
		boolean overChatBox = chat[3] > chatTop && x < chat[2] && x + w > chat[0] && y + h > chatTop - pad && y < chat[3];
		if (overChatBox) {
			needed = Math.min(needed, chatTop - pad - (y + h));
		}
		if (open && y + h > guiHeight - 16) {
			needed = Math.min(needed, guiHeight - 16 - pad - (y + h));
		}
		return Math.max(needed, 2 - y);
	}
}
