package dev.scqffold.mcperf.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.font.GlyphProvider;
import dev.scqffold.mcperf.PreparedFonts;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.IntList;
import java.util.List;
import java.util.Set;
import net.minecraft.client.gui.font.FontOption;
import net.minecraft.client.gui.font.FontSet;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(FontSet.class)
abstract class FontSetMixin {
	@Shadow
	@Final
	private Int2ObjectMap<IntList> glyphsByWidth;

	/** Uses the selection made while the font was loading, if there is one. */
	@WrapMethod(method = "selectProviders")
	private List<GlyphProvider> mcperf$usePrepared(
			List<GlyphProvider.Conditional> providers, Set<FontOption> options, Operation<List<GlyphProvider>> original) {
		PreparedFonts.Selection prepared = PreparedFonts.find(providers, options);
		if (prepared == null) return original.call(providers, options);
		this.glyphsByWidth.putAll(prepared.glyphsByWidth);
		return prepared.providers;
	}
}
