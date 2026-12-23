package dev.scqffold.mcperf.mixin;

import dev.scqffold.mcperf.log.PerfLogger;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
abstract class MinecraftMixin {
	@Inject(method = "renderFrame", at = @At("RETURN"))
	private void mcperf$endFrame(CallbackInfo ci) {
		PerfLogger.endFrame();
	}
}
