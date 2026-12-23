package dev.scqffold.mcperf.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.scqffold.mcperf.McPerf;
import java.lang.ref.Reference;
import java.lang.ref.ReferenceQueue;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Sodium tracks every chunk buffer until the garbage collector finds it, even if the buffer was freed long before. A
 * full collection can find a great many at once, and Sodium stops tracking all of them within one frame.
 */
@Pseudo
@Mixin(targets = "net.caffeinemc.mods.sodium.client.util.NativeBuffer", remap = false)
abstract class SodiumNativeBufferMixin {
    @WrapOperation(
        method = "reclaim",
        at = @At(value = "INVOKE", target = "Ljava/lang/ref/ReferenceQueue;poll()Ljava/lang/ref/Reference;"),
        require = 0
    )
    private static Reference<?> mcperf$spreadCleanup(
        ReferenceQueue<?> queue,
        Operation<Reference<?>> poll,
        @Local(argsOnly = true) boolean outOfMemory
    ) {
        // When memory has run out, any thread may be here and needs everything back at once.
        return outOfMemory ? poll.call(queue) : McPerf.nextBufferToClean(() -> poll.call(queue));
    }
}
