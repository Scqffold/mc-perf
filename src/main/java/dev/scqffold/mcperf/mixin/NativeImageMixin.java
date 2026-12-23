package dev.scqffold.mcperf.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.platform.NativeImage;
import dev.scqffold.mcperf.log.ReloadTimers;
import java.nio.ByteBuffer;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(NativeImage.class)
abstract class NativeImageMixin {
	/** The other read methods all end up here. */
	@WrapMethod(method = "read(Ljava/nio/ByteBuffer;)Lcom/mojang/blaze3d/platform/NativeImage;")
	private static NativeImage mcperf$timeDecode(ByteBuffer bytes, Operation<NativeImage> original) {
		if (!ReloadTimers.ENABLED) return original.call(bytes);
		long start = System.nanoTime();
		NativeImage image = original.call(bytes);
		ReloadTimers.record(ReloadTimers.Stage.PNG_DECODE, start);
		return image;
	}
}
