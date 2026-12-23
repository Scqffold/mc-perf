package dev.scqffold.mcperf.mixin;

import dev.scqffold.mcperf.McPerf;
import dev.scqffold.mcperf.Phase;
import dev.scqffold.mcperf.log.PerfLogger;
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

    @Inject(method = "runTick", at = @At(value = "INVOKE", target = "Lnet/minecraft/network/PacketProcessor;processQueuedPackets()V"))
    private void mcperf$beforeTasks(CallbackInfo ci) {
        McPerf.enterPhase(Phase.TASKS);
    }

    @Inject(method = "runTick", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Minecraft;runAllTasks()V", shift = At.Shift.AFTER))
    private void mcperf$afterTasks(CallbackInfo ci) {
        McPerf.enterPhase(Phase.OTHER);
    }

    @Inject(method = "tick", at = @At("HEAD"))
    private void mcperf$beforeTick(CallbackInfo ci) {
        McPerf.enterPhase(Phase.TICK);
    }

    @Inject(method = "tick", at = @At("RETURN"))
    private void mcperf$afterTick(CallbackInfo ci) {
        McPerf.enterPhase(Phase.OTHER);
    }

    @Inject(method = "renderFrame", at = @At("HEAD"))
    private void mcperf$beforePrepare(CallbackInfo ci) {
        McPerf.enterPhase(Phase.PREPARE);
    }

    @Inject(method = "renderFrame", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/GameRenderer;render()V"))
    private void mcperf$beforeRender(CallbackInfo ci) {
        McPerf.enterPhase(Phase.RENDER);
    }

    @Inject(method = "renderFrame", at = @At(value = "INVOKE", target = "Lcom/mojang/renderpearl/api/commands/CommandEncoder;submit()V"))
    private void mcperf$beforePresent(CallbackInfo ci) {
        McPerf.enterPhase(Phase.PRESENT);
    }

    @Inject(method = "renderFrame", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/FramerateLimiter;limitDisplayFPS(I)V"))
    private void mcperf$beforeLimit(CallbackInfo ci) {
        McPerf.enterPhase(Phase.FPS_LIMIT);
    }

    @Inject(method = "renderFrame", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/FramerateLimiter;limitDisplayFPS(I)V", shift = At.Shift.AFTER))
    private void mcperf$afterLimit(CallbackInfo ci) {
        McPerf.enterPhase(Phase.OTHER);
    }

    @Inject(method = "renderFrame", at = @At("RETURN"))
    private void mcperf$endFrame(CallbackInfo ci) {
        McPerf.enterPhase(Phase.OTHER);
        PerfLogger.endFrame();
    }
}
