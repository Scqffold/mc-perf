package dev.scqffold.mcperf.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.scqffold.mcperf.McPerf;
import dev.scqffold.mcperf.McPerfConfig;
import it.unimi.dsi.fastutil.objects.Reference2ReferenceMap;
import it.unimi.dsi.fastutil.objects.Reference2ReferenceOpenHashMap;
import java.lang.ref.Reference;
import java.lang.ref.ReferenceQueue;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/**
 * Sodium tracks every chunk buffer until the garbage collector finds it, even if the buffer was freed long before. A
 * full collection can find a great many at once, and Sodium stops tracking all of them within one frame.
 */
@Pseudo
@Mixin(targets = "net.caffeinemc.mods.sodium.client.util.NativeBuffer", remap = false)
abstract class SodiumNativeBufferMixin {
	/** About 270,000 were seen while playing with ZGC. Room for this many takes 8 MB. */
	@Unique
	private static final int MCPERF$EXPECTED_BUFFERS = 390_000;

	/**
	 * The map of tracked buffers would otherwise shrink during a large cleanup and grow again afterwards. Each time, it
	 * moves every entry at once, which can take over 10 ms. A map never shrinks below the size it was created with.
	 * Off by default, because few buffers pile up with Java's default garbage collector.
	 */
	@ModifyArg(
		method = "<clinit>",
		at = @At(value = "INVOKE", target = "Lit/unimi/dsi/fastutil/objects/Reference2ReferenceMaps;synchronize(Lit/unimi/dsi/fastutil/objects/Reference2ReferenceMap;)Lit/unimi/dsi/fastutil/objects/Reference2ReferenceMap;"),
		require = 0
	)
	private static Reference2ReferenceMap<?, ?> mcperf$presizeTrackedBuffers(Reference2ReferenceMap<?, ?> original) {
		return McPerfConfig.largeBufferMap ? new Reference2ReferenceOpenHashMap<>(MCPERF$EXPECTED_BUFFERS) : original;
	}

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
