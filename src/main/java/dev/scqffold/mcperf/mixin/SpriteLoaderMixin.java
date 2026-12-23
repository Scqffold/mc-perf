package dev.scqffold.mcperf.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.scqffold.mcperf.log.ReloadLogger;
import java.util.List;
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
	private void mcperf$timeStitch(Stitcher<?> stitcher, Operation<Void> original, @Local(argsOnly = true) List<SpriteContents> sprites) {
		long start = System.nanoTime();
		original.call(stitcher);
		ReloadLogger.recordStitch(this.location, sprites.size(), System.nanoTime() - start);
	}
}
