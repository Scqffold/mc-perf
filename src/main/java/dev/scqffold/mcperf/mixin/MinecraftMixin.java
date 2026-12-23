package dev.scqffold.mcperf.mixin;

import dev.scqffold.mcperf.McPerf;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
abstract class MinecraftMixin {
    @Inject(method = "runTick", at = @At("HEAD"))
    private void mcperf$onFrameStart(CallbackInfo ci) {
        McPerf.onFrameStart((Minecraft) (Object) this);
    }
}
