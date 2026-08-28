package app.nimbule.widgets

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.text.TextPaint
import android.text.TextUtils
import androidx.core.content.res.ResourcesCompat
import app.nimbule.R

/**
 * Inter-rendered labels for widgets — HyperOS replaces Glance Text with a rounded system face.
 */
object WidgetType {
    private var regular: Typeface? = null
    private var medium: Typeface? = null

    fun ensureLoaded(context: Context) {
        if (regular == null) {
            regular = ResourcesCompat.getFont(context, R.font.inter_regular) ?: Typeface.SANS_SERIF
            medium = ResourcesCompat.getFont(context, R.font.inter_medium) ?: Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
    }

    fun medium(context: Context): Typeface {
        ensureLoaded(context)
        return medium ?: Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
    }

    fun label(
        context: Context,
        text: String,
        sizePx: Float,
        colorArgb: Int,
        mediumWeight: Boolean,
        maxWidthPx: Int,
        shadowArgb: Int? = null,
        shadowDyPx: Float = 2f,
    ): Bitmap {
        ensureLoaded(context)
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colorArgb
            textSize = sizePx
            typeface = if (mediumWeight) medium else regular
            isFakeBoldText = false
        }
        val ellipsized = TextUtils.ellipsize(
            text,
            paint,
            maxWidthPx.toFloat(),
            TextUtils.TruncateAt.END,
        ).toString()
        val w = paint.measureText(ellipsized).toInt().coerceAtLeast(1).coerceAtMost(maxWidthPx)
        val fm = paint.fontMetrics
        val shadowPad = if (shadowArgb != null) (shadowDyPx + 2f).toInt() else 0
        val h = (fm.descent - fm.ascent + 2 + shadowPad).toInt().coerceAtLeast(1)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val baseline = -fm.ascent
        if (shadowArgb != null) {
            paint.color = shadowArgb
            canvas.drawText(ellipsized, 0f, baseline + shadowDyPx, paint)
            paint.color = colorArgb
        }
        canvas.drawText(ellipsized, 0f, baseline, paint)
        return bmp
    }
}
