package com.nxredux.mobile.moonlight

import com.nxredux.mobile.skin.GlassScreen
import com.nxredux.mobile.skin.SkinChoice
import com.nxredux.mobile.skin.SkinPackManifest
import com.nxredux.mobile.skin.SkinVariant
import kotlin.math.abs

/** The two screens of a phone that opens like a book. */
enum class FoldSide { FRONT, INNER }

/** One of a fold's screens as the app has it, held upright: px, and the density its layouts go by. */
data class FoldScreen(val width: Int, val height: Int, val dpi: Int) {
    fun stored(): String = "$width,$height,$dpi"

    companion object {
        /** A screen read off a display either way up. */
        fun of(w: Int, h: Int, dpi: Int) = FoldScreen(minOf(w, h), maxOf(w, h), dpi)

        fun parse(stored: String?): FoldScreen? {
            val v = stored?.split(",")?.map { it.toIntOrNull() ?: return null } ?: return null
            return if (v.size == 3 && v.all { it > 0 } && v[0] <= v[1]) FoldScreen(v[0], v[1], v[2]) else null
        }
    }
}

/**
 * A place for the picture on a fold: which screen, how it is held, and with or without the controller skin round it. The
 * player chooses one of these; the stream's width and height follow from it ([foldStreamSize]). The front screen is offered
 * upright with the skin (the pad needs the room under the picture) and sideways without (the picture fills it).
 */
enum class FoldPlace(val side: FoldSide, val sideways: Boolean, val skin: Boolean) {
    FRONT_SKIN(FoldSide.FRONT, false, true),
    FRONT_BARE(FoldSide.FRONT, true, false),
    INNER_UPRIGHT_SKIN(FoldSide.INNER, false, true),
    INNER_UPRIGHT_BARE(FoldSide.INNER, false, false),
    INNER_SIDEWAYS_SKIN(FoldSide.INNER, true, true),
    INNER_SIDEWAYS_BARE(FoldSide.INNER, true, false);

    private val held get() = if (sideways) "sideways" else "upright"
    private val round get() = if (skin) "with skin" else "no skin"
    /** Short enough for the skin's lower screen, NOW beside it. */
    val label: String get() = (if (side == FoldSide.FRONT) "Front" else "Inner") + " $held"
    /** In one line, where the size is not said. */
    val summary: String get() = "$label, $round"
    fun detail(size: Pair<Int, Int>): String = "${round.replaceFirstChar { it.uppercase() }} · ${size.first}x${size.second}"

    /** What the settings list calls it: not a size, so it stays this place when the size changes. */
    val id: String get() = ID + name

    companion object {
        private const val ID = "fold:"
        fun of(id: String?): FoldPlace? = entries.firstOrNull { it.id == id }
    }
}

/**
 * The folds whose screens are known from their maker, for a screen this app has not been on yet (front, inner; upright px).
 * Samsung's product data, read on 27 December 2026: SM-F971 (Galaxy Z Fold8) 1972 x 1248 and 1848 x 2448, SM-F976 (Fold8 Ultra)
 * 2520 x 1080 and 2504 x 2256. What the phone itself reports goes before them.
 */
private val KNOWN_FOLDS = mapOf(
    "SM-F971" to (Pair(1248, 1972) to Pair(1848, 2448)),
    "SM-F976" to (Pair(1080, 2520) to Pair(2256, 2504)),
)

private fun knownFold(model: String) = KNOWN_FOLDS.entries.firstOrNull { model.startsWith(it.key) }?.value

/** The screen of a fold ([model]) that measures [s]; null: neither (another display). A known model's by shape, whatever resolution it is set to. */
fun foldSideOf(model: String, s: FoldScreen): FoldSide? {
    val known = knownFold(model) ?: return if (s.width / (s.dpi / 160f) >= TABLET_DP) FoldSide.INNER else FoldSide.FRONT
    fun off(p: Pair<Int, Int>) = abs(s.height.toFloat() / s.width - p.second.toFloat() / p.first)
    val front = off(known.first)
    val inner = off(known.second)
    return if (minOf(front, inner) > SAME_SHAPE) null else if (front < inner) FoldSide.FRONT else FoldSide.INNER
}

/**
 * A fold's screens: those [seen], and for a known [model] the maker's sizes for one not seen yet, at the seen one's density.
 * Empty on any phone that has not shown an inner, tablet-wide screen: a flip phone, or a plain one.
 */
fun foldScreens(model: String, seen: Map<FoldSide, FoldScreen>): Map<FoldSide, FoldScreen> {
    val known = knownFold(model) ?: return if (FoldSide.INNER in seen) seen else emptyMap()
    val dpi = seen.values.firstOrNull()?.dpi ?: return emptyMap()
    return mapOf(
        FoldSide.FRONT to (seen[FoldSide.FRONT] ?: FoldScreen(known.first.first, known.first.second, dpi)),
        FoldSide.INNER to (seen[FoldSide.INNER] ?: FoldScreen(known.second.first, known.second.second, dpi)),
    )
}

/**
 * The stream that fills [place] on [screen] edge to edge: the picture's glass in the skin's own layout for that window
 * ([SkinChoice.placeClosest], as a stream lays it out with the same [foldable], the phone open flat), or the whole screen. Rounded down to even numbers,
 * which video encoders need. Null: no skin layout fits there.
 */
fun foldStreamSize(place: FoldPlace, screen: FoldScreen, pack: SkinPackManifest?, variant: SkinVariant, foldable: Boolean = false): Pair<Int, Int>? {
    val w = if (place.sideways) screen.height else screen.width
    val h = if (place.sideways) screen.width else screen.height
    if (!place.skin) return even(w) to even(h)
    val tablet = screen.width / (screen.dpi / 160f) >= TABLET_DP
    val placed = SkinChoice.placeClosest((pack ?: return null).withWholePanel(), w, h, screen.dpi, tablet, ds = false, picture = 427f to 240f, foldable = foldable, variant = variant) ?: return null
    val glass = (placed.glass(GlassScreen.PICTURE) ?: placed.glasses.firstOrNull() ?: return null).rect
    return even(glass.width.toInt()) to even(glass.height.toInt())
}

private fun even(px: Int) = px / 2 * 2

/** [foldStreamSize] for every place on [screens], in the list's order. */
fun foldSizes(screens: Map<FoldSide, FoldScreen>, pack: SkinPackManifest?, variant: SkinVariant, foldable: Boolean = false): Map<FoldPlace, Pair<Int, Int>> =
    FoldPlace.entries.mapNotNull { p -> screens[p.side]?.let { s -> foldStreamSize(p, s, pack, variant, foldable) }?.let { p to it } }.toMap()

/**
 * The resolution list: a fold's places first ([fold]), then the [standard] sizes and the display's own ([native], left out where
 * the places say the same). [stored]: the width and height the stream uses; [place]: the place it was chosen as. Gives the
 * values and the index in force: the place, else one of just that size (a size stored before places had names), else the size itself.
 */
fun resolutionValues(
    fold: Map<FoldPlace, Pair<Int, Int>>, standard: List<MoonlightValue>, native: List<MoonlightValue>, stored: String, place: FoldPlace?,
): Pair<List<MoonlightValue>, Int> {
    fun text(size: Pair<Int, Int>) = "${size.first}x${size.second}"
    val places = fold.map { (p, size) -> MoonlightValue(p.id, p.label, p.detail(size), p.summary) }
    val base = places + standard + (if (fold.isEmpty()) native else emptyList())
    val now = place?.takeIf { it in fold }?.id ?: base.firstOrNull { it.id == stored }?.id ?: fold.entries.firstOrNull { text(it.value) == stored }?.key?.id ?: stored
    val all = if (base.any { it.id == now }) base else base + MoonlightValue(stored, stored, "Chosen before")
    return all to all.indexOfFirst { it.id == now }
}

private const val TABLET_DP = 600f
private const val SAME_SHAPE = 0.06f
