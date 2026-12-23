package dev.scqffold.mcperf.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.scqffold.mcperf.log.ReloadTimers;
import net.minecraft.client.renderer.texture.ReloadableTexture;
import net.minecraft.client.renderer.texture.TextureContents;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(ReloadableTexture.class)
abstract class ReloadableTextureMixin {
	@WrapMethod(method = "apply")
	private void mcperf$timeUpload(TextureContents contents, Operation<Void> original) {
		long start = System.nanoTime();
		original.call(contents);
		ReloadTimers.record(ReloadTimers.Stage.GPU_UPLOAD, start);
	}
}
