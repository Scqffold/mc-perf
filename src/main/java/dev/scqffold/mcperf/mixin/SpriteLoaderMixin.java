package dev.scqffold.mcperf.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.scqffold.mcperf.McPerfConfig;
import dev.scqffold.mcperf.log.ReloadLogger;
import dev.scqffold.mcperf.log.ReloadTimers;
import java.util.Collection;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.SpriteLoader;
import net.minecraft.client.renderer.texture.Stitcher;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(SpriteLoader.class)
abstract class SpriteLoaderMixin {
	@Shadow
	@Final
	private Identifier location;

	@WrapOperation(method = "stitch", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/texture/Stitcher;stitch()V"))
	private void mcperf$timeStitch(Stitcher<?> stitcher, Operation<Void> original, @Local(argsOnly = true, name = "sprites") List<SpriteContents> sprites) {
		long start = System.nanoTime();
		original.call(stitcher);
		ReloadLogger.recordStitch(this.location, sprites.size(), System.nanoTime() - start);
		ReloadTimers.record(ReloadTimers.Stage.STITCH, start);
	}

	/**
	 * Generates the mipmaps of an atlas on several threads. Vanilla does it on one, which the whole reload then
	 * waits for. Every sprite only touches its own images. This already runs on a thread of Minecraft's background
	 * pool, so the parallel stream uses that pool too.
	 */
	@WrapOperation(
			method = "lambda$stitch$2",
			at = @At(value = "INVOKE", target = "Ljava/util/Collection;forEach(Ljava/util/function/Consumer;)V"))
	private static <T> void mcperf$generateMipmaps(Collection<T> sprites, Consumer<T> generate, Operation<Void> original) {
		long start = System.nanoTime();
		Consumer<T> timed = ReloadTimers.timed(ReloadTimers.Stage.MIPMAPS, generate);
		if (McPerfConfig.parallelMipmaps) {
			sprites.parallelStream().forEach(timed);
		} else {
			original.call(sprites, timed);
		}
		ReloadLogger.recordMipmaps(System.nanoTime() - start);
	}
}
