package com.nxredux.mobile.runner

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import com.nxredux.mobile.skin.SkinPackManifest
import com.nxredux.mobile.ui.pad.SKIN_LABEL_GREY

/** Where a parts picture holds what is printed on the MENU button: NX Redux's mark, which [drawMoon] replaces by this app's. */
internal data class MenuMark(val x: Int, val y: Int, val width: Int, val height: Int)

/** The MENU mark's place in the parts picture [name], or null when that picture holds none. */
internal fun SkinPackManifest.menuMark(name: String): MenuMark? =
    layouts.asSequence().filter { it.parts == name }.flatMap { it.controls }.firstOrNull { it.id == "MENU" && it.markSw > 0 && it.markSh > 0 }
        ?.let { MenuMark(it.markSx, it.markSy, it.markSw, it.markSh) }

/** The mark's place in [parts] (mutable) emptied and a crescent drawn in it, in the grey of the printed words. */
internal fun MenuMark.drawMoon(parts: Bitmap) {
    val canvas = Canvas(parts)
    canvas.drawRect(x.toFloat(), y.toFloat(), (x + width).toFloat(), (y + height).toFloat(), Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR) })
    val d = minOf(width, height).toFloat()
    val left = x + (width - d) / 2f; val top = y + (height - d) / 2f
    val moon = Path().apply {
        addOval(RectF(left, top, left + d, top + d), Path.Direction.CW)
        val bite = d * 0.86f
        op(Path().apply { addOval(RectF(left + d * 0.32f, top - d * 0.06f, left + d * 0.32f + bite, top - d * 0.06f + bite), Path.Direction.CW) }, Path.Op.DIFFERENCE)
    }
    canvas.drawPath(moon, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = SKIN_LABEL_GREY })
}
