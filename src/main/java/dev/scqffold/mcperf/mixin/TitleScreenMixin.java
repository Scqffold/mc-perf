package dev.scqffold.mcperf.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.scqffold.mcperf.McPerfConfig;
import net.minecraft.client.gui.screens.TitleScreen;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(TitleScreen.class)
abstract class TitleScreenMixin {
	/** Shows the buttons at once after startup, the same way as when returning to the title screen later. */
	@ModifyExpressionValue(
			method = "extractRenderState",
			at = @At(value = "FIELD", target = "Lnet/minecraft/client/gui/screens/TitleScreen;fading:Z", opcode = Opcodes.GETFIELD))
	private boolean mcperf$skipButtonFade(boolean fading) {
		return fading && !McPerfConfig.skipLoadingFade;
	}
}
