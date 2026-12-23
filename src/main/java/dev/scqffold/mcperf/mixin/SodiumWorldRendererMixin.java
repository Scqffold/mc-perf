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
    private Phase mcperf$outerPhase = Phase.OTHER;

    @Inject(method = "setupTerrain", at = @At("HEAD"), require = 0)
    private void mcperf$beforeChunks(CallbackInfo ci) {
        mcperf$outerPhase = McPerf.enterPhase(Phase.CHUNKS);
    }

    @Inject(method = "setupTerrain", at = @At("RETURN"), require = 0)
    private void mcperf$afterChunks(CallbackInfo ci) {
        McPerf.enterPhase(mcperf$outerPhase);
    }
}
