package dev.scqffold.mcperf.mixin;

import dev.scqffold.mcperf.McPerf;
import dev.scqffold.mcperf.Phase;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// Sodium is optional and its internals change between versions, so a missing class or method is not an error.
@Pseudo
@Mixin(targets = "net.caffeinemc.mods.sodium.client.render.SodiumWorldRenderer", remap = false)
abstract class SodiumWorldRendererMixin {
    @Unique
    private static final String RECLAIM = "Lnet/caffeinemc/mods/sodium/client/util/NativeBuffer;reclaim(Z)V";

    @Unique
    private Phase mcperf$outerPhase = Phase.OTHER;

    @Inject(method = "setupTerrain", at = @At("HEAD"), require = 0)
    private void mcperf$beforeChunks(CallbackInfo ci) {
        mcperf$outerPhase = McPerf.enterPhase(Phase.CHUNKS);
    }

    @Inject(method = "setupTerrain", at = @At("RETURN"), require = 0)
    private void mcperf$afterChunks(CallbackInfo ci) {
        McPerf.enterPhase(mcperf$outerPhase);
    }

    // Reclaiming can also happen on other threads, but only this call belongs to a frame.
    @Inject(method = "setupTerrain", at = @At(value = "INVOKE", target = RECLAIM), require = 0)
    private void mcperf$beforeOldBuffers(CallbackInfo ci) {
        McPerf.enterPhase(Phase.CHUNK_OLD_BUFFERS);
    }

    @Inject(method = "setupTerrain", at = @At(value = "INVOKE", target = RECLAIM, shift = At.Shift.AFTER), require = 0)
    private void mcperf$afterOldBuffers(CallbackInfo ci) {
        McPerf.enterPhase(Phase.CHUNKS);
    }
}
