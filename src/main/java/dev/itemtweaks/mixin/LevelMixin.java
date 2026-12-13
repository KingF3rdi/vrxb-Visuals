package dev.itemtweaks.mixin;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.WritableLevelData;

import dev.itemtweaks.config.ClientConfig;

@Mixin(Level.class)
public abstract class LevelMixin {
	@Shadow
	@Final
	protected WritableLevelData levelData;

	@Inject(method = "getDayTime", at = @At("HEAD"), cancellable = true)
	private void itemtweaks$timeChanger(CallbackInfoReturnable<Long> callback) {
		ClientConfig config = ClientConfig.get();
		if (config.timeChanger && (Object) this instanceof ClientLevel) {
			long day = Math.floorDiv(this.levelData.getDayTime(), 24000L);
			callback.setReturnValue(day * 24000L + config.time);
		}
	}
}
