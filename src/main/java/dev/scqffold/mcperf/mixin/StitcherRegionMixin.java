package dev.scqffold.mcperf.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.scqffold.mcperf.McPerfConfig;
import java.util.List;
import net.minecraft.client.renderer.texture.Stitcher;
import org.jspecify.annotations.Nullable;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Vanilla walks through every filled slot again for each texture. This keeps an upper bound on the
 * free space inside a region, so regions that cannot fit a texture are skipped. The bound is never
 * too small, so every texture still ends up in the same place as in vanilla.
 */
@Mixin(Stitcher.Region.class)
abstract class StitcherRegionMixin {
	@Shadow
	@Nullable
	private List<Stitcher.Region<?>> subSlots;

	@Unique
	private int mcperf$freeWidth;

	@Unique
	private int mcperf$freeHeight;

	@Inject(method = "<init>", at = @At("RETURN"))
	private void mcperf$startEmpty(int originX, int originY, int width, int height, CallbackInfo ci) {
		this.mcperf$freeWidth = width;
		this.mcperf$freeHeight = height;
	}

	// The first reads of width and height in add() are the "does it fit at all" check.
	@ModifyExpressionValue(
			method = "add",
			at = @At(value = "FIELD", target = "Lnet/minecraft/client/renderer/texture/Stitcher$Region;width:I", opcode = Opcodes.GETFIELD, ordinal = 0))
	private int mcperf$limitToFreeWidth(int width) {
		return McPerfConfig.fastStitching ? this.mcperf$freeWidth : width;
	}

	@ModifyExpressionValue(
			method = "add",
			at = @At(value = "FIELD", target = "Lnet/minecraft/client/renderer/texture/Stitcher$Region;height:I", opcode = Opcodes.GETFIELD, ordinal = 0))
	private int mcperf$limitToFreeHeight(int height) {
		return McPerfConfig.fastStitching ? this.mcperf$freeHeight : height;
	}

	@ModifyReturnValue(method = "add", at = @At("RETURN"))
	private boolean mcperf$updateFreeSpace(boolean added) {
		if (added) {
			int freeWidth = 0;
			int freeHeight = 0;
			// Without sub-slots, the texture filled this region exactly.
			if (this.subSlots != null) {
				for (Stitcher.Region<?> subSlot : this.subSlots) {
					StitcherRegionMixin region = (StitcherRegionMixin) (Object) subSlot;
                    assert region != null;
                    freeWidth = Math.max(freeWidth, region.mcperf$freeWidth);
					freeHeight = Math.max(freeHeight, region.mcperf$freeHeight);
				}
			}
			this.mcperf$freeWidth = freeWidth;
			this.mcperf$freeHeight = freeHeight;
		}
		return added;
	}
}
