package dev.itemtweaks.visual;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;

import dev.itemtweaks.config.ClientConfig;

/** The short sounds for a hit, a kill and a shield break. */
public final class Cue {
	public static final String[] SHIELDS = {"Vanilla", "Anvil", "Bell", "Glass", "Bass", "None"};
	public static final String[] HITS = {"None", "Crit", "Knock", "Strong", "Click"};
	public static final String[] KILLS = {"None", "Level up", "Thunder", "Bell", "Challenge"};
	public static long shieldPopupUntil;

	private Cue() {
	}

	public static boolean isShieldBreak(Identifier id) {
		return id != null && "item.shield.break".equals(id.getPath());
	}

	/** True when the vanilla shield-break sound should be replaced. */
	public static boolean replaceShieldBreak() {
		int sound = ClientConfig.get().shieldSound;
		if (sound <= 0) {
			return false;
		}
		shieldPopupUntil = System.currentTimeMillis() + 700L;
		if (sound < SHIELDS.length - 1) {
			play(shieldEvent(sound), ClientConfig.get().shieldVolume, 1.0F);
		}
		return true;
	}

	public static void hit() {
		SoundEvent event = hitEvent(ClientConfig.get().hitSound);
		if (event != null) {
			play(event, ClientConfig.get().effectVolume, 1.1F);
		}
	}

	public static void kill() {
		SoundEvent event = killEvent(ClientConfig.get().killSound);
		if (event != null) {
			play(event, ClientConfig.get().effectVolume, 1.0F);
		}
	}

	private static void play(SoundEvent event, float volume, float pitch) {
		Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(event, pitch, Math.max(0.05F, volume)));
	}

	private static SoundEvent shieldEvent(int index) {
		return switch (index) {
			case 2 -> SoundEvents.NOTE_BLOCK_BELL.value();
			case 3 -> SoundEvents.GLASS_BREAK;
			case 4 -> SoundEvents.NOTE_BLOCK_BASS.value();
			default -> SoundEvents.ANVIL_LAND;
		};
	}

	private static SoundEvent hitEvent(int index) {
		return switch (index) {
			case 1 -> SoundEvents.PLAYER_ATTACK_CRIT;
			case 2 -> SoundEvents.PLAYER_ATTACK_KNOCKBACK;
			case 3 -> SoundEvents.PLAYER_ATTACK_STRONG;
			case 4 -> SoundEvents.UI_BUTTON_CLICK.value();
			default -> null;
		};
	}

	private static SoundEvent killEvent(int index) {
		return switch (index) {
			case 1 -> SoundEvents.PLAYER_LEVELUP;
			case 2 -> SoundEvents.LIGHTNING_BOLT_THUNDER;
			case 3 -> SoundEvents.NOTE_BLOCK_BELL.value();
			case 4 -> SoundEvents.UI_TOAST_CHALLENGE_COMPLETE;
			default -> null;
		};
	}
}
