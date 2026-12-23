package dev.scqffold.mcperf.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.scqffold.mcperf.McPerfConfig;
import net.minecraft.client.gui.screens.LoadingOverlay;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LoadingOverlay.class)
abstract class LoadingOverlayMixin {
	/**
	 * Starts the fade-out in the past, so that it is already over when the next frame is drawn and vanilla
	 * removes the overlay itself. The value stays above -1, which vanilla uses for "not started".
	 */
	@ModifyExpressionValue(
			method = "tick",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/util/Util;getMillis()J"))
	private long mcperf$skipFadeOut(long now) {
		return McPerfConfig.skipLoadingFade ? Math.max(0L, now - 2L * LoadingOverlay.FADE_OUT_TIME) : now;
	}
}
