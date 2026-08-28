package app.nimbule.widgets

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.annotation.DrawableRes
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.DrawableCompat

object WidgetIcons {
    fun tinted(context: Context, @DrawableRes resId: Int, colorArgb: Int, sizePx: Int): Bitmap {
        val drawable = requireNotNull(ContextCompat.getDrawable(context, resId)).mutate()
        DrawableCompat.setTint(drawable, colorArgb)
        val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        drawable.setBounds(0, 0, sizePx, sizePx)
        drawable.draw(canvas)
        return bmp
    }
}
