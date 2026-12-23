package dev.scqffold.mcperf

import com.mojang.blaze3d.font.GlyphProvider
import it.unimi.dsi.fastutil.ints.Int2ObjectMap
import it.unimi.dsi.fastutil.ints.IntList
import net.minecraft.client.gui.font.FontOption
import java.util.concurrent.ConcurrentHashMap

/**
 * Glyph selections that were worked out on background threads while fonts were loading.
 *
 * A selection is only found again for the same providers in the same order and the same font options.
 * Every reload creates new providers, so a selection can't be used for a later reload by mistake.
 */
object PreparedFonts {
    /** What `FontSet.selectProviders` returns, and the glyphs it sorts by width. */
    class Selection(@JvmField val providers: List<GlyphProvider>, @JvmField val glyphsByWidth: Int2ObjectMap<IntList>)

    private data class Key(val providers: List<GlyphProvider.Conditional>, val options: Set<FontOption>)

    private val selections = ConcurrentHashMap<Key, Selection>()

    @JvmStatic
    fun add(providers: List<GlyphProvider.Conditional>, options: Set<FontOption>, selection: Selection) {
        selections[Key(providers.toList(), options.toSet())] = selection
    }

    @JvmStatic
    fun find(providers: List<GlyphProvider.Conditional>, options: Set<FontOption>): Selection? =
        if (selections.isEmpty()) null else selections[Key(providers, options)]

    /** Lets go of the providers, which are closed by the next reload. */
    @JvmStatic
    fun clear() = selections.clear()
}
