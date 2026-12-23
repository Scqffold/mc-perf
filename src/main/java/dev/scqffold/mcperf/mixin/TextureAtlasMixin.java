package dev.scqffold.mcperf.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.scqffold.mcperf.log.ReloadTimers;
import net.minecraft.client.renderer.texture.SpriteLoader;
import net.minecraft.client.renderer.texture.TextureAtlas;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(TextureAtlas.class)
abstract class TextureAtlasMixin {
	@WrapMethod(method = "upload")
	private void mcperf$timeUpload(SpriteLoader.Preparations preparations, Operation<Void> original) {
		long start = System.nanoTime();
		original.call(preparations);
		ReloadTimers.record(ReloadTimers.Stage.GPU_UPLOAD, start);
	}
}
