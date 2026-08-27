package app.nimbule.ui

import android.app.WallpaperManager
import android.content.Context
import android.graphics.BitmapFactory
import app.nimbule.R

object NimbuleWallpaper {
    fun applySoftAbstract(context: Context): Boolean {
        return try {
            val bmp = BitmapFactory.decodeResource(context.resources, R.drawable.nimbule_wallpaper)
                ?: return false
            WallpaperManager.getInstance(context).setBitmap(bmp)
            true
        } catch (_: Exception) {
            false
        }
    }
}
