package dev.scqffold.mcperf.mixin;

import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import dev.scqffold.mcperf.McPerf;
import dev.scqffold.mcperf.Phase;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Times the steps of Sodium's chunk update. Steps can run inside each other, so each one returns to the phase it
 * interrupted. As in {@link SodiumWorldRendererMixin}, a step that a Sodium version lacks is simply not timed.
 */
@Pseudo
@Mixin(targets = {
    "net.caffeinemc.mods.sodium.client.render.SodiumWorldRenderer",
    "net.caffeinemc.mods.sodium.client.render.chunk.UniformBufferManager",
    "net.caffeinemc.mods.sodium.client.render.chunk.RenderSectionManager",
    "net.caffeinemc.mods.sodium.client.render.chunk.compile.executor.ChunkJobCollector",
    "net.caffeinemc.mods.sodium.client.render.chunk.region.RenderRegionManager",
    "net.caffeinemc.mods.sodium.client.gpu.arena.SharedBufferArena",
    "net.caffeinemc.mods.sodium.client.gpu.arena.SingleOwnerBufferArena",
    "net.caffeinemc.mods.sodium.client.gpu.arena.ArenaAggregator",
}, remap = false)
abstract class SodiumChunkStepsMixin {
    @Inject(method = {
        "processChunkEvents", "prepareFrame", "processGFNIMovement", "prepareRender", "tickVisibleRenders",
        "prepareRenderTrees", "finalizeRenderLists", "cleanupAndFlip", "updateChunks", "processChunkBuilds",
        "awaitCompletion", "uploadResults", "handleResizeUploads",
    }, at = @At("HEAD"), require = 0)
    private void mcperf$beforeStep(CallbackInfo ci, @Share("outerPhase") LocalRef<Phase> outerPhase) {
        outerPhase.set(McPerf.enterPhase(mcperf$phaseOf(ci.getId())));
    }

    @Inject(method = {
        "processChunkEvents", "prepareFrame", "processGFNIMovement", "prepareRender", "tickVisibleRenders",
        "prepareRenderTrees", "finalizeRenderLists", "cleanupAndFlip", "updateChunks", "processChunkBuilds",
        "awaitCompletion", "uploadResults", "handleResizeUploads",
    }, at = @At("RETURN"), require = 0)
    private void mcperf$afterStep(CallbackInfo ci, @Share("outerPhase") LocalRef<Phase> outerPhase) {
        McPerf.enterPhase(outerPhase.get());
    }

    @Inject(method = "getBufferOfSizeAtLeast", at = @At("HEAD"), require = 0)
    private void mcperf$beforeBuffer(CallbackInfoReturnable<?> cir, @Share("outerPhase") LocalRef<Phase> outerPhase) {
        outerPhase.set(McPerf.enterPhase(Phase.CHUNK_BUFFER_CREATE));
    }

    @Inject(method = "getBufferOfSizeAtLeast", at = @At("RETURN"), require = 0)
    private void mcperf$afterBuffer(CallbackInfoReturnable<?> cir, @Share("outerPhase") LocalRef<Phase> outerPhase) {
        McPerf.enterPhase(outerPhase.get());
    }

    @Unique
    private static Phase mcperf$phaseOf(String method) {
        return switch (method) {
            case "processChunkEvents" -> Phase.CHUNK_LOADING;
            case "prepareFrame", "prepareRender" -> Phase.CHUNK_FRAME_SETUP;
            case "processGFNIMovement" -> Phase.CHUNK_SORTING;
            case "tickVisibleRenders" -> Phase.CHUNK_ANIMATIONS;
            case "prepareRenderTrees", "finalizeRenderLists" -> Phase.CHUNK_CULLING;
            case "cleanupAndFlip" -> Phase.CHUNK_CLEANUP;
            case "updateChunks" -> Phase.CHUNK_SCHEDULING;
            case "processChunkBuilds" -> Phase.CHUNK_RESULTS;
            case "awaitCompletion" -> Phase.CHUNK_WAIT;
            case "uploadResults" -> Phase.CHUNK_UPLOAD;
            case "handleResizeUploads" -> Phase.CHUNK_BUFFER_MOVE;
            default -> Phase.CHUNKS;
        };
    }
}
