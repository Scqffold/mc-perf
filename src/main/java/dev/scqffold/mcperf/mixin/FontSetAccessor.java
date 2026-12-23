package dev.scqffold.mcperf.mixin;

import com.mojang.blaze3d.font.GlyphProvider;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.IntList;
import java.util.List;
import java.util.Set;
import net.minecraft.client.gui.font.FontOption;
import net.minecraft.client.gui.font.FontSet;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(FontSet.class)
public interface FontSetAccessor {
	@Invoker("selectProviders")
	List<GlyphProvider> mcperf$selectProviders(List<GlyphProvider.Conditional> providers, Set<FontOption> options);

	@Accessor("glyphsByWidth")
	Int2ObjectMap<IntList> mcperf$getGlyphsByWidth();
}
