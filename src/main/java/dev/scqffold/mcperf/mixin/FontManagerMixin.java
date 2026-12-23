package dev.scqffold.mcperf.mixin;

import com.google.common.collect.Lists;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.font.GlyphProvider;
import dev.scqffold.mcperf.McPerfConfig;
import dev.scqffold.mcperf.PreparedFonts;
import dev.scqffold.mcperf.log.ReloadTimers;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.gui.font.FontManager;
import net.minecraft.client.gui.font.FontOption;
import net.minecraft.client.gui.font.FontSet;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Vanilla goes through every glyph of every font on the render thread to find out which provider it comes
 * from. This does it right after a font has loaded, on the same background thread, with vanilla's own method.
 */
@Mixin(FontManager.class)
abstract class FontManagerMixin {
	@Shadow
	private static Set<FontOption> getFontOptions(Options options) {
		throw new AssertionError();
	}

	/** Drops what a failed reload may have left behind. */
	@Inject(method = "prepare", at = @At("HEAD"))
	private void mcperf$startReload(CallbackInfoReturnable<CompletableFuture<?>> cir) {
		PreparedFonts.clear();
	}

	@SuppressWarnings("resource")
	@Inject(method = "finalizeProviderLoading", at = @At("TAIL"))
	private void mcperf$prepareSelection(List<GlyphProvider.Conditional> list, GlyphProvider.Conditional fallback, CallbackInfo ci) {
		if (!McPerfConfig.backgroundFonts) return;
		List<GlyphProvider.Conditional> providers = Lists.reverse(list);
		Set<FontOption> options = getFontOptions(Minecraft.getInstance().options);
		// Only selects providers, so it never needs the stitcher. There is nothing to close without one, and close() would fail.
		FontSetAccessor scratch = (FontSetAccessor) new FontSet(null);
		List<GlyphProvider> selected = scratch.mcperf$selectProviders(providers, options);
		PreparedFonts.add(providers, options, new PreparedFonts.Selection(selected, scratch.mcperf$getGlyphsByWidth()));
	}

	@Inject(method = "apply", at = @At("RETURN"))
	private void mcperf$finishReload(CallbackInfo ci) {
		PreparedFonts.clear();
	}

	@WrapMethod(method = "createFontSet")
	private FontSet mcperf$timeFontSetup(
			Identifier id, List<GlyphProvider.Conditional> providers, Set<FontOption> options, Operation<FontSet> original) {
		long start = System.nanoTime();
		FontSet fontSet = original.call(id, providers, options);
		ReloadTimers.record(ReloadTimers.Stage.FONT_SETUP, start);
		return fontSet;
	}
}
